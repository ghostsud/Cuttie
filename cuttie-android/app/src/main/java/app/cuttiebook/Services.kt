package app.cuttiebook

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale

/* ==========================================================
   Tradução no próprio aparelho (ML Kit) — grátis e offline
   depois que o modelo do idioma é baixado uma vez.
   ========================================================== */

class TranslationEngine {

    private val clients = HashMap<String, Translator>()
    private val idClient = LanguageIdentification.getClient()

    /** detecta o idioma de um texto; devolve código tipo "pt", "en"… */
    fun detect(text: String, onResult: (String) -> Unit) {
        idClient.identifyLanguage(text)
            .addOnSuccessListener { code -> onResult(if (code == "und") "en" else code) }
            .addOnFailureListener { onResult("en") }
    }

    private fun clientFor(from: String, to: String): Translator? {
        val src = TranslateLanguage.fromLanguageTag(from)
        val dst = TranslateLanguage.fromLanguageTag(to)
        if (src == null || dst == null) return null
        val key = "$src>$dst"
        return clients.getOrPut(key) {
            val opts = TranslatorOptions.Builder()
                .setSourceLanguage(src)
                .setTargetLanguage(dst)
                .build()
            Translation.getClient(opts)
        }
    }

    fun translate(
        text: String,
        from: String,
        to: String,
        onOk: (String) -> Unit,
        onErr: (String) -> Unit
    ) {
        if (text.isBlank()) { onOk(""); return }
        if (from == to) { onOk(text); return }

        val client = clientFor(from, to)
        if (client == null) { onErr("unsupported"); return }

        val conditions = DownloadConditions.Builder().build()
        client.downloadModelIfNeeded(conditions)
            .addOnSuccessListener {
                client.translate(text)
                    .addOnSuccessListener { out -> onOk(out.trim()) }
                    .addOnFailureListener { e -> onErr(e.message ?: "translate") }
            }
            .addOnFailureListener { e -> onErr(e.message ?: "download") }
    }

    fun close() {
        clients.values.forEach { runCatching { it.close() } }
        clients.clear()
        runCatching { idClient.close() }
    }
}

/* ==========================================================
   Pronúncia com a voz nativa do Android (TextToSpeech)
   ========================================================== */

class SpeechEngine(context: Context) {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pendingAction: (() -> Unit)? = null
    private val appContext = context.applicationContext

    fun init() {
        if (tts != null) return
        tts = TextToSpeech(appContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                runCatching { tts?.setSpeechRate(1f) }
                val pendente = pendingAction
                pendingAction = null
                pendente?.invoke()
            }
        }
    }

    /** fala o texto no idioma indicado, com a velocidade e o timbre escolhidos */
    fun speak(text: String, langCode: String, rate: Float, gender: String,
              onMissingVoice: () -> Unit = {}) {
        if (tts == null) init()
        if (!ready) {
            // o motor ainda está inicializando: guarda o pedido (a chamada acima vai executá-lo)
            pendingAction = { doSpeak(tts, text, langCode, rate, gender, onMissingVoice) }
            return
        }
        doSpeak(tts, text, langCode, rate, gender, onMissingVoice)
    }

    private fun doSpeak(engine: TextToSpeech?, text: String, langCode: String,
                        rate: Float, gender: String, onMissingVoice: () -> Unit) {
        if (engine == null) { onMissingVoice(); return }
        val locale = safeLocale(langCode)
        val res = runCatching { engine.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            onMissingVoice()
            return
        }
        applyVoice(engine, locale, gender)
        runCatching { engine.setSpeechRate(rate) }
        runCatching { engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "cuttie") }
    }

    private fun safeLocale(code: String): Locale {
        val loc = try { Locale.forLanguageTag(code) } catch (e: Exception) { Locale.US }
        return if (loc.language.isNullOrBlank()) Locale.US else loc
    }

    /** tenta achar uma voz do timbre pedido; se não houver, ajusta o tom */
    private fun applyVoice(engine: TextToSpeech, locale: Locale, gender: String) {
        if (gender == "auto") {
            runCatching { engine.voice = engine.defaultVoice }
            runCatching { engine.setPitch(1f) }
            return
        }
        val voices: Set<Voice> = runCatching { engine.voices ?: emptySet() }.getOrDefault(emptySet())
        val sameLang = voices.filter { it.locale.language == locale.language }
        val femaleHints = listOf("female", "f-", "#f", "_f", "woman", "fem")
        val maleHints = listOf("male", "m-", "#m", "_m", "man", "mas")
        val wanted = if (gender == "f") femaleHints else maleHints
        val unwanted = if (gender == "f") maleHints else femaleHints
        val chosen = sameLang.firstOrNull { v ->
            val n = v.name.lowercase(Locale.ROOT)
            wanted.any { n.contains(it) } && unwanted.none { n.contains(it) }
        }
        if (chosen != null) {
            runCatching { engine.voice = chosen; engine.setPitch(1f) }
        } else {
            runCatching { engine.setPitch(if (gender == "f") 1.18f else 0.82f) }
        }
    }

    fun stop() { runCatching { tts?.stop() } }

    fun shutdown() { runCatching { tts?.stop(); tts?.shutdown() }; tts = null; ready = false }
}
