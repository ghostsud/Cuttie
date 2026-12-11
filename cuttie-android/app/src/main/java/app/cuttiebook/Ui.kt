package app.cuttiebook

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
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

    fun say(card: Card) {
        speech.speak(card.text, card.lang, prefs.rate, prefs.gender) {
            toast(t("voice_missing"))
        }
    }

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

    // observa o "rev": Prefs é classe mutável, isso força a recomposição
    state.rev.let { }

    val systemDark = isSystemInDarkTheme()
    var composerOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Card?>(null) }

    CuttieTheme(state.prefs.theme, systemDark) {
        val p = LocalPal.current
        Column(Modifier.fillMaxSize().background(p.desk).systemBarsPadding()) {
            AppBar(state, onSettings = { settingsOpen = true })
            Filters(state)
            Box(Modifier.weight(1f)) {
                ListArea(state, onEdit = { editing = it }, onAdd = { composerOpen = true })
            }
            TabBar(
                state = state,
                onKind = { k -> state.kind = k; state.filter = "all" },
                onAdd = { composerOpen = true }
            )
        }

        if (composerOpen) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { composerOpen = false },
                sheetState = sheetState,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = p.desk,
                contentColor = p.ink,
                dragHandle = { Grab() }
            ) {
                ComposerSheet(state, onDone = { composerOpen = false })
            }
        }

        if (settingsOpen) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { settingsOpen = false },
                sheetState = sheetState,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = p.desk,
                contentColor = p.ink,
                dragHandle = { Grab() }
            ) {
                SettingsSheet(state, onClose = { settingsOpen = false })
            }
        }

        editing?.let { card ->
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { editing = null },
                sheetState = sheetState,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = p.desk,
                contentColor = p.ink,
                dragHandle = { Grab() }
            ) {
                EditSheet(state, card, onClose = { editing = null })
            }
        }
    }
}

/* ==========================================================
   Peças pequenas
   ========================================================== */

@Composable
fun Grab() {
    val p = LocalPal.current
    Box(
        Modifier
            .padding(top = 2.dp, bottom = 12.dp)
            .width(42.dp)
            .height(5.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(p.grab)
    )
}

@Composable
fun Flag(code: String, small: Boolean = false) {
    val p = LocalPal.current
    val res = flagRes(code)
    val w = if (small) 16.dp else 18.dp
    val h = if (small) 12.dp else 13.5.dp
    if (res != null) {
        Image(
            painter = painterResource(res),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(w, h)
                .clip(RoundedCornerShape(2.5.dp))
                .border(0.5.dp, p.line, RoundedCornerShape(2.5.dp))
        )
    } else {
        Box(
            Modifier
                .size(w, h)
                .clip(RoundedCornerShape(2.5.dp))
                .background(p.innerChip)
        )
    }
}

/** ícone de alto-falante desenhado (mesmo desenho do app web) */
@Composable
fun SpeakIcon(color: Color, size: Int = 15) {
    Canvas(Modifier.size(size.dp)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.08f, h * 0.36f)
            lineTo(w * 0.28f, h * 0.36f)
            lineTo(w * 0.56f, h * 0.12f)
            lineTo(w * 0.56f, h * 0.88f)
            lineTo(w * 0.28f, h * 0.64f)
            lineTo(w * 0.08f, h * 0.64f)
            close()
        }
        drawPath(path, color)
        drawArc(
            color = color,
            startAngle = -52f,
            sweepAngle = 104f,
            useCenter = false,
            topLeft = Offset(w * 0.52f, h * 0.26f),
            size = Size(w * 0.34f, h * 0.48f),
            style = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        )
        drawArc(
            color = color,
            startAngle = -50f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = Offset(w * 0.62f, h * 0.14f),
            size = Size(w * 0.34f, h * 0.72f),
            style = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun DashedRule(color: Color, thickness: Int = 2, dash: Float = 6f, gap: Float = 5f) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(thickness.dp)
    ) {
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = size.height,
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(dash, gap), 0f)
        )
    }
}

/* ==========================================================
   Barra superior: logo + Cuttie + interruptor de tema + engrenagem
   ========================================================== */

@Composable
fun AppBar(state: AppState, onSettings: () -> Unit) {
    val p = LocalPal.current
    val dark = pal(state.prefs.theme, isSystemInDarkTheme()).dark
    Column(
        Modifier
            .fillMaxWidth()
            .background(p.desk)
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.ic_avatar),
                    contentDescription = null,
                    modifier = Modifier.size(46.dp).clip(CircleShape)
                )
                Spacer(Modifier.width(11.dp))
                Text(
                    "Cuttie",
                    fontFamily = Hand,
                    fontSize = 33.sp,
                    lineHeight = 30.sp,
                    color = p.ink,
                    modifier = Modifier.weight(1f)
                )
                ThemeSwitch(dark) {
                    state.prefs.theme = if (dark) "light" else "dark"
                    state.touch()
                }
                Spacer(Modifier.width(8.dp))
                RoundIcon(onClick = onSettings) {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = state.t("settings"),
                        tint = p.ink,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Communication · Understanding · Translation · Tracking · Interactivity · Education",
                fontSize = 9.sp,
                lineHeight = 13.sp,
                letterSpacing = 0.35.sp,
                fontWeight = FontWeight.Bold,
                color = p.ink3,
                modifier = Modifier.padding(start = 57.dp)
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
    }
}

@Composable
fun ThemeSwitch(dark: Boolean, onToggle: () -> Unit) {
    val p = LocalPal.current
    Box(
        Modifier
            .size(47.dp, 27.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(p.surface)
            .border(1.dp, p.line, RoundedCornerShape(20.dp))
            .clickable { onToggle() }
    ) {
        Box(
            Modifier
                .offset(x = if (dark) 20.dp else 2.dp, y = 2.dp)
                .size(21.dp)
                .clip(CircleShape)
                .background(p.btnBg)
        )
    }
}

@Composable
fun RoundIcon(onClick: () -> Unit, content: @Composable () -> Unit) {
    val p = LocalPal.current
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(p.surface)
            .border(1.dp, p.line, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { content() }
}

/* ==========================================================
   Chips de idioma
   ========================================================== */

@Composable
fun Filters(state: AppState) {
    val p = LocalPal.current
    val colors = langColors(state.langs(), state.prefs.palette, state.prefs.colors)
    val langs = state.langs()
    Column(Modifier.fillMaxWidth().background(p.desk)) {
        LazyRow(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 9.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            item {
                Chip(
                    label = state.t("all_langs"),
                    flagCode = null,
                    selected = state.filter == "all",
                    dot = null
                ) { state.filter = "all" }
            }
            items(langs) { code ->
                Chip(
                    label = I18n.langName(code),
                    flagCode = code,
                    selected = state.filter == code,
                    dot = colors[code]
                ) { state.filter = if (state.filter == code) "all" else code }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
    }
}

@Composable
fun Chip(
    label: String,
    flagCode: String?,
    selected: Boolean,
    dot: Color?,
    onClick: () -> Unit
) {
    val p = LocalPal.current
    Row(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) p.btnBg else p.chipBg)
            .border(1.dp, if (selected) p.btnBg else p.line, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(start = 8.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (flagCode != null) {
            Flag(flagCode)
            Spacer(Modifier.width(6.dp))
        } else if (dot != null) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) p.btnInk else p.ink2
        )
    }
}

/* ==========================================================
   Lista e cartões
   ========================================================== */

@Composable
fun ListArea(state: AppState, onEdit: (Card) -> Unit, onAdd: () -> Unit) {
    val p = LocalPal.current
    val items = state.visible()
    val colors = langColors(state.langs(), state.prefs.palette, state.prefs.colors)
    val compact = state.prefs.compact

    if (items.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("🗒", fontSize = 40.sp)
            Spacer(Modifier.height(10.dp))
            Text(
                state.t(if (state.kind == "palavra") "empty_word" else "empty_phrase"),
                textAlign = TextAlign.Center,
                fontSize = 13.5.sp,
                lineHeight = 21.sp,
                color = p.ink3
            )
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = state.t(if (state.kind == "palavra") "new_word" else "new_phrase"),
                onClick = onAdd,
                modifier = Modifier.width(220.dp)
            )
        }
        return
    }

    val grouped = items.groupBy { it.lang }.toSortedMap()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp, end = 16.dp, top = 0.dp, bottom = 96.dp
        ),
        verticalArrangement = Arrangement.spacedBy(if (state.kind == "palavra") 11.dp else 13.dp)
    ) {
        grouped.forEach { (lang, list) ->
            item(key = "h-" + lang) {
                GroupHeader(lang, list.size)
            }
            if (compact) {
                val rows = list.chunked(2)
                items(rows, key = { row -> "r-" + row.joinToString("-") { it.id } }) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                        row.forEach { card ->
                            Box(Modifier.weight(1f)) {
                                NoteCard(state, card, colors[card.lang] ?: Color(0xFFFFF3A3), true, onEdit)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                items(list, key = { it.id }) { card ->
                    NoteCard(state, card, colors[card.lang] ?: Color(0xFFFFF3A3), false, onEdit)
                }
            }
        }
    }
}

@Composable
fun GroupHeader(lang: String, count: Int) {
    val p = LocalPal.current
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Flag(lang, small = true)
            Spacer(Modifier.width(6.dp))
            Text(
                I18n.langName(lang).uppercase(Locale.ROOT),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = p.ink3
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f).height(1.dp).background(p.line))
        Spacer(Modifier.width(8.dp))
        Text("$count", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = p.ink3)
    }
}

@Composable
fun NoteCard(
    state: AppState,
    card: Card,
    color: Color,
    compact: Boolean,
    onEdit: (Card) -> Unit
) {
    val p = LocalPal.current
    val bg = if (p.dark) lerp(color, Color.Black, 0.12f) else color
    val angle = remember(card.id) {
        val h = card.id.hashCode()
        ((h % 5 + 5) % 5 - 2) * 0.4f
    }

    Box(Modifier.fillMaxWidth().rotate(angle)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(bg)
                .clickable { onEdit(card) }
                .padding(start = 14.dp, end = 14.dp, top = 15.dp, bottom = 12.dp)
        ) {
            Text(
                card.text,
                fontFamily = Hand,
                fontSize = if (compact) 16.5.sp else 19.sp,
                lineHeight = if (compact) 21.sp else 24.sp,
                color = CardInk,
                modifier = Modifier.padding(end = if (compact) 0.dp else 42.dp)
            )
            Spacer(Modifier.height(9.dp))
            DashedRule(CardLine, thickness = 2, dash = 6f, gap = 5f)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = 1.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(CardChip)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        card.target.uppercase(Locale.ROOT),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        color = CardInk2
                    )
                }
                Spacer(Modifier.width(6.dp))
                if (card.translation.isBlank()) {
                    Text(
                        state.t("pending"),
                        fontSize = if (compact) 11.sp else 12.sp,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        color = Color(0xFF8B7A44),
                        modifier = Modifier.weight(1f).clickable { state.retry(card) }
                    )
                } else {
                    Text(
                        card.translation,
                        fontSize = if (compact) 12.sp else 13.5.sp,
                        lineHeight = if (compact) 16.sp else 19.sp,
                        color = CardInk2,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // botão de ouvir
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(11.dp)
                .size(33.dp)
                .clip(CircleShape)
                .background(SpeakBg)
                .border(1.5.dp, SpeakBorder, CircleShape)
                .clickable { state.say(card) },
            contentAlignment = Alignment.Center
        ) {
            SpeakIcon(SpeakInk, if (compact) 13 else 15)
        }

        // dobra do post-it (canto inferior direito)
        if (!compact) {
            Canvas(Modifier.align(Alignment.BottomEnd).size(15.dp)) {
                val path = Path().apply {
                    moveTo(size.width, 0f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path, Color(0x17000000))
            }
        }
    }
}

/* ==========================================================
   Barra inferior: Frases · + · Palavras
   ========================================================== */

@Composable
fun TabBar(state: AppState, onKind: (String) -> Unit, onAdd: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(p.navBg.copy(alpha = 0.98f))
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavBtn(
                    label = state.t("tab_phrases"),
                    count = state.cards.count { it.kind == "frase" },
                    selected = state.kind == "frase",
                    modifier = Modifier.weight(1f)
                ) { onKind("frase") }
                Spacer(Modifier.width(74.dp))
                NavBtn(
                    label = state.t("tab_words"),
                    count = state.cards.count { it.kind == "palavra" },
                    selected = state.kind == "palavra",
                    modifier = Modifier.weight(1f)
                ) { onKind("palavra") }
            }
        }
        // FAB sobreposto no centro
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-34).dp)
                .size(58.dp)
                .clip(CircleShape)
                .background(p.btnBg)
                .clickable { onAdd() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Add,
                contentDescription = state.t("new_phrase"),
                tint = p.btnInk,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
fun NavBtn(
    label: String,
    count: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalPal.current
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) p.innerChip2 else Color.Transparent)
            .clickable { onClick() }
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) p.ink else p.ink3
            )
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selected) p.innerChip3 else p.innerChip)
                    .padding(horizontal = 5.dp)
            ) {
                Text("$count", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (selected) p.ink else p.ink3)
            }
        }
    }
}

/* ==========================================================
   Botões padrão
   ========================================================== */

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(if (enabled) p.btnBg else p.btnBg.copy(alpha = 0.6f))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 20.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.btnInk)
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(if (danger) p.dangerBg else p.innerChip2)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (danger) p.dangerInk else p.ink,
            textAlign = TextAlign.Center
        )
    }
}

/* ==========================================================
   Folha: criar cartão
   ========================================================== */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposerSheet(state: AppState, onDone: () -> Unit) {
    val p = LocalPal.current
    var text by remember { mutableStateOf("") }
    var langSel by remember { mutableStateOf("auto") }
    var pickerOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 18.dp)) {
        Text(
            state.t(if (state.kind == "palavra") "new_word" else "new_phrase"),
            fontFamily = Hand,
            fontSize = 23.sp,
            color = p.ink
        )
        Spacer(Modifier.height(12.dp))

        Box {
            if (text.isEmpty()) {
                Text(
                    state.t(if (state.kind == "palavra") "hint_word" else "hint_phrase"),
                    fontSize = 14.sp,
                    color = p.ink3
                )
            }
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                textStyle = TextStyle(
                    fontFamily = Hand,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    color = if (p.dark) p.ink else CardInk
                ),
                cursorBrush = SolidColor(p.ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            )
        }
        DashedRule(if (p.dark) Color(0x3DFFFFFF) else Color(0x29000000), thickness = 2)
        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                state.t("language").uppercase(Locale.ROOT),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = p.ink3
            )
            Spacer(Modifier.width(10.dp))
            SelectPill(
                label = if (langSel == "auto") state.t("auto") else I18n.langName(langSel),
                flagCode = if (langSel == "auto") null else langSel
            ) { pickerOpen = true }
        }

        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = state.t("create"),
            modifier = Modifier.fillMaxWidth()
        ) {
            state.add(state.kind, text, langSel)
            onDone()
        }
        Spacer(Modifier.height(6.dp))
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

@Composable
fun SelectPill(label: String, flagCode: String?, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(p.surface)
            .border(1.dp, p.line, RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (flagCode != null) {
            Flag(flagCode, small = true)
            Spacer(Modifier.width(6.dp))
        }
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.ink)
        Spacer(Modifier.width(6.dp))
        Text("▾", fontSize = 11.sp, color = p.ink3)
    }
}

/* ==========================================================
   Folha: editar cartão
   ========================================================== */

@Composable
fun EditSheet(state: AppState, card: Card, onClose: () -> Unit) {
    val p = LocalPal.current
    var text by remember { mutableStateOf(card.text) }
    var trans by remember { mutableStateOf(card.translation) }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(state.t("edit_title"), fontFamily = Hand, fontSize = 23.sp, color = p.ink, modifier = Modifier.weight(1f))
            RoundIcon(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = state.t("close"), tint = p.ink, modifier = Modifier.size(15.dp))
            }
        }
        Spacer(Modifier.height(12.dp))

        Text(
            state.t("original").uppercase(Locale.ROOT),
            fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = p.ink3
        )
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(p.surface)
                .border(1.dp, p.line, RoundedCornerShape(12.dp))
                .padding(11.dp)
        ) {
            BasicTextField(
                value = text, onValueChange = { text = it },
                textStyle = TextStyle(
                    fontFamily = Hand, fontSize = 18.sp, lineHeight = 23.sp,
                    color = if (p.dark) p.ink else CardInk
                ),
                cursorBrush = SolidColor(p.ink),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(12.dp))

        Text(
            state.t("translation_in").uppercase(Locale.ROOT) + " · " + I18n.langName(card.target),
            fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = p.ink3
        )
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(p.surface)
                .border(1.dp, p.line, RoundedCornerShape(12.dp))
                .padding(11.dp)
        ) {
            BasicTextField(
                value = trans, onValueChange = { trans = it },
                textStyle = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, color = p.ink),
                cursorBrush = SolidColor(p.ink),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Flag(card.lang, small = true)
            Spacer(Modifier.width(6.dp))
            Text(I18n.langName(card.lang), fontSize = 11.5.sp, color = p.ink3)
        }

        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton(state.t("delete"), modifier = Modifier.weight(1f), danger = true) { confirmDelete = true }
            GhostButton(state.t("cancel"), modifier = Modifier.weight(1f)) { onClose() }
            PrimaryButton(state.t("save"), modifier = Modifier.weight(1.2f)) {
                state.saveEdit(card, text, trans)
                onClose()
            }
        }
        Spacer(Modifier.height(6.dp))
    }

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
   Folha: configurações (com sub-tela de cores)
   ========================================================== */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(state: AppState, onClose: () -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    var view by remember { mutableStateOf("main") }
    var pickerTarget by remember { mutableStateOf<String?>(null) }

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

    Column(Modifier.fillMaxWidth()) {
        // cabeçalho fixo
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (view != "main") {
                Text(
                    "‹",
                    fontSize = 22.sp,
                    color = p.ink,
                    modifier = Modifier.clip(CircleShape).clickable { view = "main" }.padding(horizontal = 8.dp)
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                if (view == "colors") state.t("colors") else state.t("settings"),
                fontFamily = Hand, fontSize = 23.sp, color = p.ink,
                modifier = Modifier.weight(1f)
            )
            RoundIcon(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = state.t("close"), tint = p.ink, modifier = Modifier.size(15.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))

        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 24.dp)
        ) {
            if (view == "main") {
                SectionTitle(state.t("appearance"))
                SegRow(
                    options = listOf(
                        state.t("theme_light") to (state.prefs.theme == "light"),
                        state.t("theme_dark") to (state.prefs.theme == "dark"),
                        state.t("theme_system") to (state.prefs.theme == "system")
                    )
                ) { idx ->
                    state.prefs.theme = listOf("light", "dark", "system")[idx]
                    state.touch()
                }

                Spacer(Modifier.height(8.dp))
                OptGroup {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(state.t("compact"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.ink)
                            Text(state.t("compact_hint"), fontSize = 11.5.sp, color = p.ink3)
                        }
                        Switch(
                            checked = state.prefs.compact,
                            onCheckedChange = { state.prefs.compact = it; state.touch() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = p.btnInk,
                                checkedTrackColor = p.btnBg,
                                uncheckedThumbColor = p.surface,
                                uncheckedTrackColor = p.innerChip
                            )
                        )
                    }
                }

                SectionTitle(state.t("languages"))
                OptGroup {
                    ValueRow(state.t("ui_lang"), I18n.langName(state.prefs.uiLang)) { pickerTarget = "ui" }
                    Divider(p)
                    ValueRow(state.t("card_translation"), I18n.langName(state.prefs.target)) { pickerTarget = "target" }
                }

                SectionTitle(state.t("voice"))
                SegRow(
                    options = listOf(
                        state.t("slow") to (state.prefs.rate < 0.9f),
                        state.t("normal") to (state.prefs.rate in 0.9f..1.1f),
                        state.t("fast") to (state.prefs.rate > 1.1f)
                    )
                ) { idx ->
                    state.prefs.rate = listOf(0.65f, 1f, 1.45f)[idx]
                    state.touch()
                }
                Spacer(Modifier.height(6.dp))
                SegRow(
                    options = listOf(
                        state.t("auto") to (state.prefs.gender == "auto"),
                        state.t("feminine") to (state.prefs.gender == "f"),
                        state.t("masculine") to (state.prefs.gender == "m")
                    )
                ) { idx ->
                    state.prefs.gender = listOf("auto", "f", "m")[idx]
                    state.touch()
                }

                SectionTitle(state.t("colors"))
                HubRow(
                    title = state.t("colors"),
                    desc = state.t("colors_hint"),
                    onClick = { view = "colors" }
                )

                SectionTitle(state.t("data"))
                Text(
                    "${state.cards.size} " + state.t("cards"),
                    fontSize = 11.5.sp, color = p.ink3, modifier = Modifier.padding(bottom = 8.dp)
                )
                HubRow(state.t("export"), null) { exportLauncher.launch("cuttie-cartoes.json") }
                HubRow(state.t("import"), null) {
                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
                HubRow(state.t("translate_all"), null) { state.translatePending() }

                var confirmWipe by remember { mutableStateOf(false) }
                Spacer(Modifier.height(8.dp))
                GhostButton(state.t("wipe"), modifier = Modifier.fillMaxWidth(), danger = true) { confirmWipe = true }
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
                Text("Cuttie · " + state.t("version") + " 1.1.0", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = p.ink)
                Spacer(Modifier.height(3.dp))
                Text(state.t("offline"), fontSize = 11.5.sp, color = p.ink3)
                Spacer(Modifier.height(6.dp))
                Text(state.t("about_body"), fontSize = 12.sp, lineHeight = 17.sp, color = p.ink2)
                Spacer(Modifier.height(6.dp))
                Text(state.t("about_meaning"), fontSize = 8.sp, letterSpacing = 0.4.sp, color = p.ink3)
            } else {
                ColorsView(state)
            }
        }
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
fun ColorsView(state: AppState) {
    val p = LocalPal.current
    var picking by remember { mutableStateOf<String?>(null) }
    Text(
        state.t("palette"),
        fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp,
        color = p.ink3, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp)
    )
    val nomes = listOf("classic", "pastel", "vivid", "earth", "cool")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        nomes.chunked(2).forEach { par ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                par.forEach { nome ->
                    PaletteCard(
                        name = state.t("palette_" + nome),
                        colors = poolOf(nome),
                        selected = state.prefs.palette == nome,
                        modifier = Modifier.weight(1f)
                    ) {
                        state.prefs.palette = nome
                        state.prefs.colors.clear()
                        state.touch()
                    }
                }
                if (par.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }

    val langs = state.langs()
    val colors = langColors(langs, state.prefs.palette, state.prefs.colors)
    Text(
        state.t("colors").uppercase(Locale.ROOT),
        fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp,
        color = p.ink3, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp)
    )
    if (langs.isEmpty()) {
        Text(state.t("colors_hint"), fontSize = 11.5.sp, color = p.ink3, modifier = Modifier.padding(top = 6.dp))
    }
    langs.forEach { code ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Flag(code)
            Spacer(Modifier.width(9.dp))
            Text(I18n.langName(code), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.ink, modifier = Modifier.weight(1f))
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors[code] ?: Color.White)
                    .border(1.5.dp, p.emptyBorder, RoundedCornerShape(10.dp))
                    .clickable { picking = code }
            )
        }
    }

    val alvo = picking
    if (alvo != null) {
        val pool = poolOf(state.prefs.palette)
        AlertDialog(
            onDismissRequest = { picking = null },
            title = { Text(state.t("pick_color")) },
            text = {
                Column {
                    pool.chunked(5).forEach { linha ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 5.dp)) {
                            linha.forEach { c ->
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(c)
                                        .border(1.5.dp, p.emptyBorder, RoundedCornerShape(10.dp))
                                        .clickable {
                                            state.prefs.colors[alvo] = hexOf(c)
                                            state.touch()
                                            picking = null
                                        }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { picking = null }) { Text(state.t("close")) }
            }
        )
    }
}

@Composable
fun PaletteCard(name: String, colors: List<Color>, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) p.innerChip2 else Color.Transparent)
            .border(1.5.dp, if (selected) p.btnBg else p.emptyBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 9.dp)
    ) {
        Text(
            name,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) p.ink else p.ink2
        )
        Spacer(Modifier.height(6.dp))
        Row {
            colors.take(5).forEach { c ->
                Box(Modifier.padding(end = 2.dp).size(8.dp, 15.dp).clip(RoundedCornerShape(2.dp)).background(c))
            }
        }
    }
}

/* ==========================================================
   Componentes de configurações
   ========================================================== */

@Composable
fun SectionTitle(text: String) {
    val p = LocalPal.current
    Text(
        text.uppercase(Locale.ROOT),
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.1.sp,
        color = p.ink3,
        modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)
    )
}

@Composable
fun SegRow(options: List<Pair<String, Boolean>>, onPick: (Int) -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(p.innerChip2)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { idx, (label, selected) ->
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (selected) p.segOn else Color.Transparent)
                    .clickable { onPick(idx) }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) p.ink else p.ink2,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun OptGroup(content: @Composable () -> Unit) {
    val p = LocalPal.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(p.surface)
            .border(1.dp, p.line, RoundedCornerShape(16.dp))
    ) { content() }
}

@Composable
fun Divider(p: Pal) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
}

@Composable
fun ValueRow(label: String, value: String, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.ink, modifier = Modifier.weight(1f))
        Text(value, fontSize = 12.5.sp, color = p.ink3)
        Spacer(Modifier.width(6.dp))
        Text("›", fontSize = 16.sp, color = p.ink3)
    }
}

@Composable
fun HubRow(title: String, desc: String?, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(p.surface)
            .border(1.dp, p.line, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = p.ink)
            if (desc != null) Text(desc, fontSize = 11.5.sp, color = p.ink3)
        }
        Icon(
            Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = p.ink3,
            modifier = Modifier.size(18.dp)
        )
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
    val p = LocalPal.current
    val all = I18n.LANG_NAMES.keys.sortedBy { I18n.langName(it) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(state.t("language"), fontFamily = Hand, fontSize = 21.sp) },
        text = {
            LazyColumn(Modifier.height(320.dp)) {
                if (allowAuto) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick("auto") }.padding(vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                state.t("auto"),
                                fontSize = 14.sp,
                                fontWeight = if (current == "auto") FontWeight.Bold else FontWeight.Normal,
                                color = p.ink
                            )
                        }
                    }
                }
                items(all) { code ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(code) }.padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Flag(code, small = true)
                        Spacer(Modifier.width(9.dp))
                        Text(
                            I18n.langName(code),
                            fontSize = 14.sp,
                            fontWeight = if (current == code) FontWeight.Bold else FontWeight.Normal,
                            color = p.ink
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(state.t("close")) } }
    )
}
