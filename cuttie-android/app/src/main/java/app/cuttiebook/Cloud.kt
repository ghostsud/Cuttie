package app.cuttiebook

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

/* ==========================================================
   Conta e sincronização — mesmo projeto Firebase do app web
   (cuttie-e6c4b), mesmos documentos:
     users/{uid}/cards/{id}      → um documento por cartão
     users/{uid}/meta/state      → { deleted: [ids], updatedAt }
   Assim os cartões do APK e do PWA são os mesmos.
   ========================================================== */

object CloudCfg {
    const val API_KEY = "AIzaSyCReab2Vmk_QIL_ut1Pc31AnyvOARjfZz4"
    const val PROJECT_ID = "cuttie-e6c4b"
    const val DB_ID = "(default)"

    /* Para o botão "Entrar com Google" funcionar, coloque aqui o
       "Client ID" da credencial do tipo Web do projeto (Google Cloud →
       APIs e serviços → Credenciais) e cadastre o SHA-1 do app no Firebase. */
    const val WEB_CLIENT_ID = ""
}

data class CloudUser(val uid: String, val name: String, val email: String, val photo: String)

class Cloud(private val ctx: Context) {

    var user by mutableStateOf<CloudUser?>(null)
        private set
    var status by mutableStateOf("off")      // off | idle | syncing | synced | error
        private set
    var error by mutableStateOf("")
        private set
    var lastSync by mutableStateOf(0L)
        private set

    private var idToken: String? = null
    private var refreshToken: String? = null
    private val main = Handler(Looper.getMainLooper())
    private val sessionFile = File(ctx.filesDir, "session.json")
    private val tombFile = File(ctx.filesDir, "tombstones.json")

    fun enabled(): Boolean = CloudCfg.API_KEY.isNotBlank() && CloudCfg.PROJECT_ID.isNotBlank()

    /* ---------------- lápides (cartões apagados) ---------------- */

    fun tombstones(): MutableList<String> = try {
        if (!tombFile.exists()) mutableListOf()
        else {
            val arr = JSONArray(tombFile.readText())
            val out = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) out.add(arr.getString(i))
            out
        }
    } catch (e: Exception) { mutableListOf() }

    private fun saveTombstones(list: List<String>) {
        try {
            val arr = JSONArray()
            list.takeLast(500).forEach { arr.put(it) }
            tombFile.writeText(arr.toString())
        } catch (e: Exception) { }
    }

    fun addTombstone(id: String) {
        val t = tombstones()
        t.add(id)
        saveTombstones(t)
    }

    fun addTombstones(ids: List<String>) {
        val t = tombstones()
        ids.forEach { t.add(it) }
        saveTombstones(t)
    }

    /* ---------------- sessão ---------------- */

    fun restore() {
        if (!enabled()) return
        try {
            if (!sessionFile.exists()) { status = "idle"; return }
            val o = JSONObject(sessionFile.readText())
            refreshToken = o.optString("refresh", "").ifBlank { null }
            val uid = o.optString("uid", "")
            val name = o.optString("name", "")
            val email = o.optString("email", "")
            val photo = o.optString("photo", "")
            if (refreshToken == null || uid.isBlank()) { status = "idle"; return }
            user = CloudUser(uid, name, email, photo)
            status = "idle"
            refreshIdToken { ok -> if (ok) main.post { status = "idle" } }
        } catch (e: Exception) {
            status = "idle"
        }
    }

    private fun saveSession(u: CloudUser) {
        try {
            val o = JSONObject()
            o.put("refresh", refreshToken ?: "")
            o.put("uid", u.uid)
            o.put("name", u.name)
            o.put("email", u.email)
            o.put("photo", u.photo)
            sessionFile.writeText(o.toString())
        } catch (e: Exception) { }
    }

    fun signOut() {
        user = null
        idToken = null
        refreshToken = null
        status = "idle"
        error = ""
        runCatching { sessionFile.delete() }
    }

    /* ---------------- HTTP ---------------- */

    private fun request(
        url: String,
        method: String = "GET",
        body: String? = null,
        bearer: String? = null,
        form: Boolean = false
    ): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection)
            conn.requestMethod = method
            conn.connectTimeout = 20000
            conn.readTimeout = 30000
            conn.setRequestProperty("Accept", "application/json")
            if (bearer != null) conn.setRequestProperty("Authorization", "Bearer $bearer")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty(
                    "Content-Type",
                    if (form) "application/x-www-form-urlencoded" else "application/json; charset=utf-8"
                )
                val w = OutputStreamWriter(conn.outputStream, "UTF-8")
                w.write(body)
                w.flush()
                w.close()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { s ->
                BufferedReader(InputStreamReader(s, "UTF-8")).use { it.readText() }
            } ?: ""
            Pair(code, text)
        } catch (e: Exception) {
            Pair(-1, e.message ?: "network")
        } finally {
            try { conn?.disconnect() } catch (e: Exception) { }
        }
    }

    private fun friendly(raw: String): String {
        return try {
            val o = JSONObject(raw)
            val e = o.optJSONObject("error")
            val msg = e?.optString("message", "") ?: ""
            when {
                msg.contains("EMAIL_NOT_FOUND") -> "email_not_found"
                msg.contains("INVALID_PASSWORD") || msg.contains("INVALID_LOGIN_CREDENTIALS") -> "wrong_password"
                msg.contains("EMAIL_EXISTS") -> "email_exists"
                msg.contains("WEAK_PASSWORD") -> "weak_password"
                msg.contains("INVALID_EMAIL") -> "invalid_email"
                msg.contains("PERMISSION_DENIED") -> "permission_denied"
                msg.contains("TOKEN_EXPIRED") -> "token_expired"
                msg.isNotBlank() -> msg
                else -> "generic"
            }
        } catch (e: Exception) { "generic" }
    }

    /* ---------------- login ---------------- */

    private fun adopt(idTok: String, refTok: String, uid: String, name: String, email: String, photo: String) {
        idToken = idTok
        refreshToken = refTok
        val u = CloudUser(uid, name, email, photo)
        user = u
        status = "idle"
        error = ""
        saveSession(u)
    }

    fun signInEmail(email: String, password: String, onDone: (String?) -> Unit) {
        thread {
            val body = JSONObject()
                .put("email", email.trim())
                .put("password", password)
                .put("returnSecureToken", true)
                .toString()
            val (code, text) = request(
                "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=${CloudCfg.API_KEY}",
                "POST", body
            )
            main.post {
                if (code == 200) {
                    try {
                        val o = JSONObject(text)
                        adopt(
                            o.getString("idToken"), o.getString("refreshToken"),
                            o.getString("localId"), o.optString("displayName", ""),
                            o.optString("email", email), ""
                        )
                        onDone(null)
                    } catch (e: Exception) { onDone("generic") }
                } else onDone(friendly(text))
            }
        }
    }

    fun signUpEmail(email: String, password: String, onDone: (String?) -> Unit) {
        thread {
            val body = JSONObject()
                .put("email", email.trim())
                .put("password", password)
                .put("returnSecureToken", true)
                .toString()
            val (code, text) = request(
                "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${CloudCfg.API_KEY}",
                "POST", body
            )
            main.post {
                if (code == 200) {
                    try {
                        val o = JSONObject(text)
                        adopt(
                            o.getString("idToken"), o.getString("refreshToken"),
                            o.getString("localId"), "", o.optString("email", email), ""
                        )
                        onDone(null)
                    } catch (e: Exception) { onDone("generic") }
                } else onDone(friendly(text))
            }
        }
    }

    /** recebe o idToken do Google e troca por uma sessão do Firebase */
    fun signInGoogle(googleIdToken: String, onDone: (String?) -> Unit) {
        thread {
            val postBody = "id_token=" + URLEncoder.encode(googleIdToken, "UTF-8") + "&providerId=google.com"
            val body = JSONObject()
                .put("postBody", postBody)
                .put("requestUri", "http://localhost")
                .put("returnIdToken", true)
                .put("returnSecureToken", true)
                .toString()
            val (code, text) = request(
                "https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=${CloudCfg.API_KEY}",
                "POST", body
            )
            main.post {
                if (code == 200) {
                    try {
                        val o = JSONObject(text)
                        val name = o.optString("displayName", "")
                        val email = o.optString("email", "")
                        val photo = o.optString("photoUrl", "")
                        adopt(o.getString("idToken"), o.getString("refreshToken"), o.getString("localId"), name, email, photo)
                        onDone(null)
                    } catch (e: Exception) { onDone("generic") }
                } else onDone(friendly(text))
            }
        }
    }

    private fun refreshIdToken(onDone: (Boolean) -> Unit) {
        val refresh = refreshToken ?: run { onDone(false); return }
        thread {
            val form = "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(refresh, "UTF-8")
            val (code, text) = request(
                "https://securetoken.googleapis.com/v1/token?key=${CloudCfg.API_KEY}",
                "POST", form, form = true
            )
            main.post {
                if (code == 200) {
                    try {
                        val o = JSONObject(text)
                        idToken = o.getString("id_token")
                        refreshToken = o.optString("refresh_token", refresh)
                        user?.let { saveSession(it) }
                        onDone(true)
                    } catch (e: Exception) { onDone(false) }
                } else onDone(false)
            }
        }
    }

    /* ---------------- Firestore (REST) ---------------- */

    private fun baseUrl(): String =
        "https://firestore.googleapis.com/v1/projects/${CloudCfg.PROJECT_ID}/databases/${CloudCfg.DB_ID}/documents"

    private fun docName(uid: String, rest: String): String =
        "projects/${CloudCfg.PROJECT_ID}/databases/${CloudCfg.DB_ID}/documents/users/$uid/$rest"

    private fun str(v: String) = JSONObject().put("stringValue", v)
    private fun num(v: Long) = JSONObject().put("integerValue", v.toString())

    private fun cardFields(c: Card): JSONObject = JSONObject().apply {
        put("id", str(c.id))
        put("kind", str(c.kind))
        put("text", str(c.text))
        put("translation", str(c.translation))
        put("lang", str(c.lang))
        put("target", str(c.target))
        put("ts", num(c.ts))
        put("updatedAt", num(c.updatedAt))
    }

    private fun valueOf(fields: JSONObject, key: String): String {
        val v = fields.optJSONObject(key) ?: return ""
        return when {
            v.has("stringValue") -> v.optString("stringValue", "")
            v.has("integerValue") -> v.optString("integerValue", "0")
            v.has("doubleValue") -> v.optDouble("doubleValue", 0.0).toLong().toString()
            else -> ""
        }
    }

    private fun cardFrom(fields: JSONObject): Card? {
        val id = valueOf(fields, "id").ifBlank { return null }
        val text = valueOf(fields, "text")
        if (text.isBlank()) return null
        val ts = valueOf(fields, "ts").toLongOrNull() ?: 0L
        val upd = valueOf(fields, "updatedAt").toLongOrNull() ?: ts
        return Card(
            id = id,
            kind = if (valueOf(fields, "kind") == "palavra") "palavra" else "frase",
            text = text,
            translation = valueOf(fields, "translation"),
            lang = valueOf(fields, "lang").ifBlank { "pt" },
            target = valueOf(fields, "target").ifBlank { "pt" },
            ts = ts,
            updatedAt = upd
        )
    }

    /** fusão igual ao mergeCards do app web: maior updatedAt vence; lápide apaga */
    fun merge(local: List<Card>, cloud: List<Card>, tombstones: List<String>): List<Card> {
        val tomb = tombstones.filter { it.isNotBlank() }.toHashSet()
        val byId = LinkedHashMap<String, Card>()
        (cloud + local).forEach { c ->
            if (c.id.isBlank() || tomb.contains(c.id)) return@forEach
            val prev = byId[c.id]
            if (prev == null || c.updatedAt >= prev.updatedAt) byId[c.id] = c
        }
        return byId.values.sortedByDescending { it.ts }
    }

    /**
     * Puxa da nuvem, funde com o local e devolve o resultado.
     * Quem chama grava o resultado no aparelho (e depois chamamos [push]).
     */
    fun pull(local: List<Card>, onResult: (List<Card>?, String?) -> Unit) {
        val u = user ?: run { onResult(null, "no_user"); return }
        val token = idToken ?: run { onResult(null, "no_token"); return }
        main.post { status = "syncing"; error = "" }
        thread {
            val url = "${baseUrl()}/users/${u.uid}/cards?pageSize=1000"
            val (code, text) = request(url, "GET", bearer = token)
            if (code == 401) {
                refreshIdToken { ok ->
                    if (!ok) main.post { status = "error"; error = "token_expired"; onResult(null, "token_expired") }
                    else pull(local, onResult)
                }
                return@thread
            }
            if (code != 200) {
                val msg = friendly(text)
                main.post { status = "error"; error = msg; onResult(null, msg) }
                return@thread
            }
            val cloudCards = ArrayList<Card>()
            try {
                val arr = JSONObject(text).optJSONArray("documents")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val fields = arr.getJSONObject(i).optJSONObject("fields") ?: continue
                        cardFrom(fields)?.let { cloudCards.add(it) }
                    }
                }
            } catch (e: Exception) { }

            // lápides do servidor
            val metaTomb = ArrayList<String>()
            val (mcode, mtext) = request("${baseUrl()}/users/${u.uid}/meta/state", "GET", bearer = token)
            if (mcode == 200) {
                try {
                    val fields = JSONObject(mtext).optJSONObject("fields")
                    val deleted = fields?.optJSONObject("deleted")?.optJSONObject("arrayValue")?.optJSONArray("values")
                    if (deleted != null) for (i in 0 until deleted.length()) {
                        val v = deleted.getJSONObject(i).optString("stringValue", "")
                        if (v.isNotBlank()) metaTomb.add(v)
                    }
                } catch (e: Exception) { }
            }

            val todasLapides = tombstones() + metaTomb
            val merged = merge(local, cloudCards, todasLapides)
            main.post {
                status = "synced"
                lastSync = System.currentTimeMillis()
                error = ""
                onResult(merged, null)
            }
        }
    }

    /** envia para a nuvem os cartões locais e as lápides */
    fun push(cards: List<Card>, onDone: (String?) -> Unit) {
        val u = user ?: run { onDone("no_user"); return }
        val token = idToken ?: run { onDone("no_token"); return }
        main.post { status = "syncing" }
        thread {
            val writes = JSONArray()
            cards.forEach { c ->
                writes.put(JSONObject().put(
                    "update",
                    JSONObject()
                        .put("name", docName(u.uid, "cards/${c.id}"))
                        .put("fields", cardFields(c))
                ))
            }
            // metadados com as lápides
            val tomb = tombstones().takeLast(500)
            val values = JSONArray()
            tomb.forEach { values.put(str(it)) }
            writes.put(JSONObject().put(
                "update",
                JSONObject()
                    .put("name", docName(u.uid, "meta/state"))
                    .put("fields", JSONObject()
                        .put("deleted", JSONObject().put("arrayValue", JSONObject().put("values", values)))
                        .put("updatedAt", num(System.currentTimeMillis())))
            ))
            // apaga na nuvem os cartões que têm lápide
            tomb.forEach { id ->
                writes.put(JSONObject().put("delete", docName(u.uid, "cards/$id")))
            }
            val body = JSONObject().put("writes", writes).toString()
            val (code, text) = request("${baseUrl()}:commit", "POST", body, token)
            main.post {
                if (code in 200..299) {
                    status = "synced"
                    lastSync = System.currentTimeMillis()
                    error = ""
                    onDone(null)
                } else if (code == 401) {
                    refreshIdToken { ok ->
                        if (!ok) { status = "error"; error = "token_expired"; onDone("token_expired") }
                        else push(cards, onDone)
                    }
                } else {
                    val msg = friendly(text)
                    status = "error"
                    error = msg
                    onDone(msg)
                }
            }
        }
    }
}
