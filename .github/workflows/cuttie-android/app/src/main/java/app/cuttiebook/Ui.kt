package app.cuttiebook

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/* ==========================================================
   Estado do app
   ========================================================== */

class AppState(val ctx: Context) {
    val store = Store(ctx)
    val engine = TranslationEngine()
    val speech = SpeechEngine(ctx)

    var cards by mutableStateOf<List<Card>>(emptyList())
    var prefs by mutableStateOf(Prefs())
    var rev by mutableStateOf(0)
    var kind by mutableStateOf("frase")
    var filter by mutableStateOf("all")

    fun t(key: String) = I18n.t(prefs.uiLang, key)
    fun t(key: String, n: Int) = I18n.t(prefs.uiLang, key, n)
    fun toast(msg: String) { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }

    fun load() {
        cards = store.loadCards()
        prefs = store.loadPrefs()
    }

    fun persist() {
        store.saveCards(cards)
        store.savePrefs(prefs)
        rev++
    }

    fun touch() {
        store.savePrefs(prefs)
        rev++
    }

    fun langs(): List<String> = cards.map { it.lang }.distinct().sorted()

    fun visible(): List<Card> {
        val base = cards.filter { it.kind == kind }
        return if (filter == "all") base else base.filter { it.lang == filter }
    }

    /* ---------- criar ---------- */

    fun add(kindOf: String, text: String, langSel: String) {
        if (text.isBlank()) { toast(t("empty_phrase")); return }
        if (langSel == "auto") {
            engine.detect(text) { code -> insert(kindOf, text, normalize(code)) }
        } else {
            insert(kindOf, text, langSel)
        }
    }

    private fun insert(kindOf: String, text: String, lang: String) {
        val card = Card.new(kindOf, text, lang, prefs.target)
        cards = (listOf(card) + cards).sortedByDescending { it.ts }
        persist()
        translateCard(card)
    }

    /* ---------- traduzir ---------- */

    fun translateCard(card: Card) {
        val to = prefs.target
        if (card.lang == to) {
            cards = cards.map { if (it.id == card.id) it.copy(translation = it.text) else it }
            persist()
            return
        }
        engine.translate(card.text, card.lang, to, onOk = { out ->
            cards = cards.map {
                if (it.id == card.id) it.copy(translation = out, updatedAt = System.currentTimeMillis()) else it
            }
            persist()
        }, onErr = {
            toast("ML Kit: " + t("pending"))
        })
    }

    fun retry(card: Card) = translateCard(card)

    fun translatePending() {
        cards.filter { it.translation.isBlank() }.forEach { translateCard(it) }
    }

    /* ---------- editar / apagar ---------- */

    fun saveEdit(card: Card, newText: String, newTranslation: String) {
        cards = cards.map {
            if (it.id == card.id) it.copy(
                text = newText.trim(),
                translation = newTranslation.trim(),
                updatedAt = System.currentTimeMillis()
            ) else it
        }
        persist()
    }

    fun delete(card: Card) {
        cards = cards.filter { it.id != card.id }
        persist()
    }

    fun wipe() {
        cards = emptyList()
        persist()
        toast(t("wipe_done"))
    }

    /* ---------- voz ---------- */

    fun say(card: Card) {
        speech.speak(card.text, card.lang, prefs.rate, prefs.gender) {
            toast(t("voice_missing"))
        }
    }

    /* ---------- dados ---------- */

    fun exportText(): String = store.exportText(cards)

    fun importText(raw: String) {
        try {
            val incoming = store.parseImport(raw)
            if (incoming.isEmpty()) { toast(t("nothing_import")); return }
            val byId = LinkedHashMap<String, Card>()
            (cards + incoming).forEach { c ->
                val prev = byId[c.id]
                if (prev == null || c.updatedAt >= prev.updatedAt) byId[c.id] = c
            }
            cards = byId.values.sortedByDescending { it.ts }
            persist()
            toast(t("imported", incoming.size))
        } catch (e: Exception) {
            toast(t("invalid_file"))
        }
    }

    private fun normalize(code: String): String {
        val c = code.lowercase(Locale.ROOT)
        return when {
            c.startsWith("pt") -> "pt"
            c.startsWith("zh") -> "zh"
            c == "iw" -> "he"
            c.length > 2 -> c.substring(0, 2)
            else -> c
        }
    }
}

/* ==========================================================
   App
   ========================================================== */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CuttieApp() {
    val ctx = LocalContext.current
    val state = remember { AppState(ctx) }
    LaunchedEffect(Unit) { state.load(); state.speech.init() }
    DisposableEffect(Unit) {
        onDispose { state.engine.close(); state.speech.shutdown() }
    }

    var composerOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Card?>(null) }

    // observa o "rev": Prefs é uma classe mutável, isso força a recomposição
    state.rev.let { }

    CuttieTheme(state.prefs.theme) {
        MainScreen(
            state = state,
            onAdd = { composerOpen = true },
            onSettings = { settingsOpen = true },
            onEdit = { editing = it }
        )

        if (composerOpen) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(onDismissRequest = { composerOpen = false }, sheetState = sheetState) {
                ComposerContent(state, onDone = { composerOpen = false })
            }
        }

        if (settingsOpen) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(onDismissRequest = { settingsOpen = false }, sheetState = sheetState) {
                SettingsContent(state, onClose = { settingsOpen = false })
            }
        }

        editing?.let { card ->
            EditDialog(state, card, onClose = { editing = null })
        }
    }
}

/* ==========================================================
   Tela principal
   ========================================================== */

@Composable
fun MainScreen(
    state: AppState,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onEdit: (Card) -> Unit
) {
    val c = MaterialTheme.colorScheme
    val colors = langColors(state.langs(), state.prefs.colors)
    val items = state.visible()

    Box(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {

            /* cabeçalho */
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Cuttie",
                    fontFamily = FontFamily.Cursive,
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp,
                    color = c.onBackground
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "⚙",
                    fontSize = 22.sp,
                    color = c.onBackground,
                    modifier = Modifier.clip(CircleShape).clickable { onSettings() }.padding(10.dp)
                )
            }

            Text(
                "Communication · Understanding · Translation · Tracking · Interactivity · Education",
                fontSize = 8.sp,
                letterSpacing = 0.6.sp,
                color = c.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            Spacer(Modifier.height(10.dp))

            /* abas frases / palavras */
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TabPill(
                    label = state.t("tab_phrases"),
                    count = state.cards.count { it.kind == "frase" },
                    selected = state.kind == "frase",
                    modifier = Modifier.weight(1f)
                ) { state.kind = "frase"; state.filter = "all" }
                TabPill(
                    label = state.t("tab_words"),
                    count = state.cards.count { it.kind == "palavra" },
                    selected = state.kind == "palavra",
                    modifier = Modifier.weight(1f)
                ) { state.kind = "palavra"; state.filter = "all" }
            }

            /* filtros por idioma */
            val langs = state.langs()
            if (langs.size > 1) {
                LazyRow(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        LangChip(
                            text = state.t("all_langs"),
                            selected = state.filter == "all",
                            color = c.primary
                        ) { state.filter = "all" }
                    }
                    items(langs) { code ->
                        LangChip(
                            text = I18n.flag(code) + " " + I18n.langName(code),
                            selected = state.filter == code,
                            color = colors[code] ?: c.primary
                        ) { state.filter = if (state.filter == code) "all" else code }
                    }
                }
            }

            /* lista */
            if (items.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        state.t(if (state.kind == "palavra") "empty_word" else "empty_phrase"),
                        textAlign = TextAlign.Center,
                        color = c.onSurfaceVariant,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onAdd) {
                        Text(state.t(if (state.kind == "palavra") "new_word" else "new_phrase"))
                    }
                }
            } else {
                val grouped = items.groupBy { it.lang }.toSortedMap()
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp, end = 16.dp, top = 4.dp, bottom = 110.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    grouped.forEach { (lang, list) ->
                        item(key = "h-$lang") {
                            GroupHeader(lang, list.size)
                        }
                        val chunk = if (state.prefs.compact) 2 else 1
                        items(list.chunked(chunk), key = { row -> row.joinToString("-") { it.id } }) { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { card ->
                                    Box(Modifier.weight(1f)) {
                                        NoteCard(
                                            state = state,
                                            card = card,
                                            color = colors[card.lang] ?: Color(0xFFFDE68A),
                                            compact = state.prefs.compact,
                                            onEdit = onEdit
                                        )
                                    }
                                }
                                if (row.size == 1 && chunk == 2) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        /* botão + */
        Button(
            onClick = onAdd,
            shape = CircleShape,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp).height(62.dp).width(62.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
        ) {
            Text("+", fontSize = 30.sp, fontWeight = FontWeight.Light)
        }
    }
}

@Composable
fun TabPill(label: String, count: Int, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable { onClick() },
        color = if (selected) c.primary else Color.Transparent,
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            Modifier.padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = if (selected) c.onPrimary else c.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "$count",
                fontSize = 11.sp,
                color = if (selected) c.onPrimary.copy(alpha = .8f) else c.onSurfaceVariant
            )
        }
    }
}

@Composable
fun LangChip(text: String, selected: Boolean, color: Color, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { onClick() },
        color = if (selected) color else c.surfaceVariant,
        shape = RoundedCornerShape(20.dp)
    ) {
        Text(
            text,
            Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) CardInk else c.onSurfaceVariant
        )
    }
}

@Composable
fun GroupHeader(lang: String, count: Int) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(I18n.flag(lang), fontSize = 15.sp)
        Spacer(Modifier.width(8.dp))
        Text(
            I18n.langName(lang).uppercase(Locale.ROOT),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = c.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(c.surfaceVariant))
        Spacer(Modifier.width(10.dp))
        Text("$count", fontSize = 11.sp, color = c.onSurfaceVariant)
    }
}

@Composable
fun NoteCard(state: AppState, card: Card, color: Color, compact: Boolean, onEdit: (Card) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(color)
            .clickable { onEdit(card) }
            .padding(12.dp)
    ) {
        Text(
            card.text,
            fontFamily = FontFamily.Cursive,
            fontSize = if (compact) 17.sp else 20.sp,
            lineHeight = if (compact) 21.sp else 25.sp,
            color = CardInk
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val trans = card.translation
            if (trans.isBlank()) {
                Text(
                    state.t("pending"),
                    fontSize = 10.sp,
                    color = CardInk.copy(alpha = .6f),
                    modifier = Modifier.weight(1f).clickable { state.retry(card) }
                )
            } else {
                Text(
                    trans,
                    fontSize = if (compact) 11.sp else 12.sp,
                    lineHeight = if (compact) 14.sp else 16.sp,
                    color = CardInk.copy(alpha = .85f),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                "🔊",
                fontSize = 15.sp,
                modifier = Modifier.clip(CircleShape).clickable { state.say(card) }.padding(4.dp)
            )
        }
    }
}

/* ==========================================================
   Criar cartão
   ========================================================== */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposerContent(state: AppState, onDone: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var text by remember { mutableStateOf("") }
    var langSel by remember { mutableStateOf("auto") }
    var pickerOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
        Text(
            state.t(if (state.kind == "palavra") "new_word" else "new_phrase"),
            fontFamily = FontFamily.Cursive,
            fontSize = 24.sp,
            color = c.onSurface
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text(state.t(if (state.kind == "palavra") "hint_word" else "hint_phrase")) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            textStyle = androidx.compose.ui.text.TextStyle(
                fontFamily = FontFamily.Cursive,
                fontSize = 19.sp,
                color = c.onSurface
            )
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(state.t("language").uppercase(Locale.ROOT), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = c.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            OutlinedButton(onClick = { pickerOpen = true }) {
                Text(if (langSel == "auto") "auto (" + state.t("auto").lowercase(Locale.ROOT) + ")" else I18n.flag(langSel) + " " + I18n.langName(langSel))
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { state.add(state.kind, text, langSel); onDone() },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)
        ) {
            Text(state.t("create"), fontWeight = FontWeight.Bold)
        }
    }

    if (pickerOpen) {
        LangPicker(
            state = state,
            allowAuto = true,
            current = langSel,
            onPick = { langSel = it; pickerOpen = false },
            onClose = { pickerOpen = false }
        )
    }
}

/* ==========================================================
   Editar cartão
   ========================================================== */

@Composable
fun EditDialog(state: AppState, card: Card, onClose: () -> Unit) {
    var text by remember { mutableStateOf(card.text) }
    var trans by remember { mutableStateOf(card.translation) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(state.t("edit_title")) },
        text = {
            Column {
                Text(state.t("original").uppercase(Locale.ROOT), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Text(
                    state.t("translation_in").uppercase(Locale.ROOT) + " · " + I18n.langName(card.target),
                    fontSize = 9.sp, fontWeight = FontWeight.Bold
                )
                OutlinedTextField(value = trans, onValueChange = { trans = it }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Text(I18n.flag(card.lang) + " " + I18n.langName(card.lang), fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = { state.saveEdit(card, text, trans); onClose() }) {
                Text(state.t("save"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { confirmDelete = true }) {
                    Text(state.t("delete"), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onClose) { Text(state.t("cancel")) }
            }
        }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(state.t("delete_ask")) },
            confirmButton = {
                TextButton(onClick = { state.delete(card); confirmDelete = false; onClose() }) {
                    Text(state.t("delete"))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(state.t("cancel")) }
            }
        )
    }
}

/* ==========================================================
   Configurações
   ========================================================== */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(state: AppState, onClose: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    var pickerTarget by remember { mutableStateOf<String?>(null) }   // "ui" | "target" | null

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(state.exportText()) }
                state.toast(state.t("exported", state.cards.size))
            }.onFailure { state.toast(state.t("invalid_file")) }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                state.importText(raw)
            }.onFailure { state.toast(state.t("invalid_file")) }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 30.dp)
    ) {
        Text(state.t("settings"), fontFamily = FontFamily.Cursive, fontSize = 24.sp, color = c.onSurface)

        SectionTitle(state.t("appearance"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SegButton(state.t("theme_light"), state.prefs.theme == "light", Modifier.weight(1f)) {
                state.prefs.theme = "light"; state.touch()
            }
            SegButton(state.t("theme_dark"), state.prefs.theme == "dark", Modifier.weight(1f)) {
                state.prefs.theme = "dark"; state.touch()
            }
            SegButton(state.t("theme_system"), state.prefs.theme == "system", Modifier.weight(1f)) {
                state.prefs.theme = "system"; state.touch()
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(state.t("compact"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(state.t("compact_hint"), fontSize = 11.sp, color = c.onSurfaceVariant)
            }
            Switch(checked = state.prefs.compact, onCheckedChange = {
                state.prefs.compact = it; state.touch()
            })
        }

        SectionTitle(state.t("languages"))
        ValueRow(state.t("ui_lang"), I18n.langName(state.prefs.uiLang)) { pickerTarget = "ui" }
        ValueRow(state.t("card_translation"), I18n.langName(state.prefs.target)) { pickerTarget = "target" }

        SectionTitle(state.t("voice"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SegButton(state.t("slow"), state.prefs.rate < 0.9f, Modifier.weight(1f)) {
                state.prefs.rate = 0.65f; state.touch()
            }
            SegButton(state.t("normal"), state.prefs.rate in 0.9f..1.1f, Modifier.weight(1f)) {
                state.prefs.rate = 1f; state.touch()
            }
            SegButton(state.t("fast"), state.prefs.rate > 1.1f, Modifier.weight(1f)) {
                state.prefs.rate = 1.45f; state.touch()
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SegButton(state.t("auto"), state.prefs.gender == "auto", Modifier.weight(1f)) {
                state.prefs.gender = "auto"; state.touch()
            }
            SegButton(state.t("feminine"), state.prefs.gender == "f", Modifier.weight(1f)) {
                state.prefs.gender = "f"; state.touch()
            }
            SegButton(state.t("masculine"), state.prefs.gender == "m", Modifier.weight(1f)) {
                state.prefs.gender = "m"; state.touch()
            }
        }

        SectionTitle(state.t("data"))
        Text("${state.cards.size} " + state.t("cards"), fontSize = 12.sp, color = c.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { exportLauncher.launch("cuttie-cartoes.json") }, modifier = Modifier.fillMaxWidth()) {
            Text(state.t("export"))
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
            Text(state.t("import"))
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = { state.translatePending() }, modifier = Modifier.fillMaxWidth()) {
            Text(state.t("translate_all"))
        }
        Spacer(Modifier.height(6.dp))
        var confirmWipe by remember { mutableStateOf(false) }
        OutlinedButton(
            onClick = { confirmWipe = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = c.error)
        ) { Text(state.t("wipe")) }

        if (confirmWipe) {
            AlertDialog(
                onDismissRequest = { confirmWipe = false },
                title = { Text(state.t("wipe_ask")) },
                confirmButton = {
                    TextButton(onClick = { state.wipe(); confirmWipe = false }) { Text(state.t("delete")) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmWipe = false }) { Text(state.t("cancel")) }
                }
            )
        }

        SectionTitle(state.t("about"))
        Text("Cuttie · " + state.t("version") + " 1.0.0", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(state.t("offline"), fontSize = 11.sp, color = c.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Text(state.t("about_body"), fontSize = 12.sp, color = c.onSurfaceVariant, lineHeight = 17.sp)
        Spacer(Modifier.height(6.dp))
        Text(state.t("about_meaning"), fontSize = 8.sp, color = c.onSurfaceVariant, letterSpacing = 0.4.sp)

        Spacer(Modifier.height(16.dp))
        Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(state.t("close")) }
    }

    val target = pickerTarget
    if (target != null) {
        LangPicker(
            state = state,
            allowAuto = false,
            current = if (target == "ui") state.prefs.uiLang else state.prefs.target,
            onPick = { lang ->
                if (target == "ui") state.prefs.uiLang = lang else state.prefs.target = lang
                state.touch()
                pickerTarget = null
            },
            onClose = { pickerTarget = null }
        )
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text.uppercase(Locale.ROOT),
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
    )
}

@Composable
fun SegButton(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).clickable { onClick() },
        color = if (selected) c.primary else c.surfaceVariant,
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(
            label,
            Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            color = if (selected) c.onPrimary else c.onSurfaceVariant
        )
    }
}

@Composable
fun ValueRow(label: String, value: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, c.surfaceVariant, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(value, fontSize = 12.sp, color = c.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text("›", fontSize = 16.sp, color = c.onSurfaceVariant)
    }
}

/* ==========================================================
   Escolher idioma
   ========================================================== */

@Composable
fun LangPicker(
    state: AppState,
    allowAuto: Boolean,
    current: String,
    onPick: (String) -> Unit,
    onClose: () -> Unit
) {
    val all = I18n.LANG_NAMES.keys.sortedBy { I18n.langName(it) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(state.t("language")) },
        text = {
            LazyColumn(Modifier.height(320.dp)) {
                if (allowAuto) {
                    item {
                        Text(
                            "auto",
                            Modifier.fillMaxWidth().clickable { onPick("auto") }.padding(12.dp),
                            fontWeight = if (current == "auto") FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
                items(all) { code ->
                    Text(
                        I18n.flag(code) + "   " + I18n.langName(code),
                        Modifier.fillMaxWidth().clickable { onPick(code) }.padding(12.dp),
                        fontWeight = if (current == code) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(state.t("close")) } }
    )
}
