package app.cuttiebook

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/* ==========================================================
   Modelo de dados
   ========================================================== */

data class Card(
    val id: String,
    val kind: String,          // "frase" | "palavra"
    val text: String,
    var translation: String,
    val lang: String,          // idioma original (código: pt, en, fr…)
    val target: String,        // idioma da tradução
    val ts: Long,
    var updatedAt: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("kind", kind); put("text", text); put("translation", translation)
        put("lang", lang); put("target", target); put("ts", ts); put("updatedAt", updatedAt)
    }

    companion object {
        fun new(kind: String, text: String, lang: String, target: String) = Card(
            id = UUID.randomUUID().toString(),
            kind = kind,
            text = text.trim(),
            translation = "",
            lang = lang,
            target = target,
            ts = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        fun fromJson(o: JSONObject) = Card(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            kind = if (o.optString("kind", "frase") == "palavra") "palavra" else "frase",
            text = o.optString("text", ""),
            translation = o.optString("translation", ""),
            lang = o.optString("lang", "pt"),
            target = o.optString("target", "pt"),
            ts = o.optLong("ts", System.currentTimeMillis()),
            updatedAt = o.optLong("updatedAt", o.optLong("ts", System.currentTimeMillis()))
        )
    }
}

class Prefs {
    var theme: String = "system"      // light | dark | system
    var compact: Boolean = false
    var uiLang: String = "pt"
    var target: String = "pt"
    var rate: Float = 1f
    var gender: String = "auto"       // auto | f | m
    var palette: String = "classic"   // classic | pastel | vivid | earth | cool
    val colors = mutableMapOf<String, String>()

    fun toJson(): JSONObject = JSONObject().apply {
        put("theme", theme); put("compact", compact); put("uiLang", uiLang)
        put("target", target); put("rate", rate.toDouble()); put("gender", gender)
        put("palette", palette)
        put("colors", JSONObject(colors as Map<*, *>))
    }

    companion object {
        fun fromJson(o: JSONObject): Prefs = Prefs().apply {
            theme = o.optString("theme", "system")
            compact = o.optBoolean("compact", false)
            uiLang = o.optString("uiLang", "pt")
            target = o.optString("target", "pt")
            rate = o.optDouble("rate", 1.0).toFloat()
            gender = o.optString("gender", "auto")
            palette = o.optString("palette", "classic")
            val c = o.optJSONObject("colors")
            if (c != null) c.keys().forEach { k -> colors[k] = c.optString(k) }
        }
    }
}

/* ==========================================================
   Armazenamento local (arquivos JSON no próprio aparelho)
   ========================================================== */

class Store(ctx: Context) {
    private val cardsFile = File(ctx.filesDir, "cards.json")
    private val prefsFile = File(ctx.filesDir, "prefs.json")

    fun loadCards(): MutableList<Card> = try {
        if (!cardsFile.exists()) mutableListOf()
        else {
            val arr = JSONArray(cardsFile.readText())
            val list = ArrayList<Card>(arr.length())
            for (i in 0 until arr.length()) list.add(Card.fromJson(arr.getJSONObject(i)))
            list.sortByDescending { it.ts }
            list
        }
    } catch (e: Exception) {
        mutableListOf()
    }

    fun saveCards(cards: List<Card>) {
        try {
            val arr = JSONArray()
            cards.forEach { arr.put(it.toJson()) }
            cardsFile.writeText(arr.toString())
        } catch (_: Exception) { }
    }

    fun loadPrefs(): Prefs = try {
        if (!prefsFile.exists()) Prefs() else Prefs.fromJson(JSONObject(prefsFile.readText()))
    } catch (e: Exception) { Prefs() }

    fun savePrefs(p: Prefs) {
        try { prefsFile.writeText(p.toJson().toString()) } catch (_: Exception) { }
    }

    fun exportText(cards: List<Card>): String {
        val arr = JSONArray()
        cards.forEach { arr.put(it.toJson()) }
        return arr.toString(2)
    }

    /** aceita o backup exportado pelo app web e por este app */
    fun parseImport(raw: String): List<Card> {
        val out = ArrayList<Card>()
        val txt = raw.trim()
        if (txt.startsWith("[")) {
            val arr = JSONArray(txt)
            for (i in 0 until arr.length()) out.add(Card.fromJson(arr.getJSONObject(i)))
        } else {
            val o = JSONObject(txt)
            val arr = o.optJSONArray("cards") ?: JSONArray()
            for (i in 0 until arr.length()) out.add(Card.fromJson(arr.getJSONObject(i)))
        }
        return out
    }
}
