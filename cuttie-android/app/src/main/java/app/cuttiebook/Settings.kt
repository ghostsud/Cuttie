package app.cuttiebook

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/* ==========================================================
   Menu de configurações — mesma estrutura do app web aprovado:
   Conta · Aparência · Idiomas · Voz · Cores · Dados · Sobre
   ========================================================== */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(state: AppState, onClose: () -> Unit) {
    val p = LocalPal.current
    val cfg = LocalConfiguration.current
    var panel by remember { mutableStateOf("hub") }
    var pickerTarget by remember { mutableStateOf<String?>(null) }
    val bodyHeight = (cfg.screenHeightDp * 0.74f).dp

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (panel != "hub") {
                Text(
                    "‹",
                    fontSize = 24.sp,
                    color = p.ink,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { panel = "hub" }
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                )
                Spacer(Modifier.width(2.dp))
            }
            Text(
                when (panel) {
                    "colors" -> state.t("card_colors")
                    "data" -> state.t("data")
                    else -> state.t("settings")
                },
                fontFamily = Hand,
                fontSize = 23.sp,
                color = p.ink,
                modifier = Modifier.weight(1f)
            )
            RoundIcon(onClick = onClose) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = state.t("close"),
                    tint = p.ink,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Column(
            Modifier
                .fillMaxWidth()
                .height(bodyHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 6.dp, bottom = 26.dp)
        ) {
            when (panel) {
                "colors" -> ColorsPanel(state)
                "data" -> DataPanel(state)
                else -> HubPanel(
                    state = state,
                    onColors = { panel = "colors" },
                    onData = { panel = "data" },
                    onPickLang = { pickerTarget = it }
                )
            }
        }
    }

    val alvo = pickerTarget
    if (alvo != null) {
        LangPicker(
            state = state,
            allowAuto = false,
            current = if (alvo == "ui") state.uiLang else state.target,
            onPick = { lang ->
                if (alvo == "ui") state.uiLang = lang else state.target = lang
                state.touch()
                pickerTarget = null
            },
            onClose = { pickerTarget = null }
        )
    }
}

@Composable
fun HubPanel(
    state: AppState,
    onColors: () -> Unit,
    onData: () -> Unit,
    onPickLang: (String) -> Unit
) {
    val p = LocalPal.current
    val langs = state.langs()
    val paletaNome = state.t("palette_" + state.palette)

    SectionTitle(state.t("account"))
    AccountBlock(state)

    SectionTitle(state.t("appearance"))
    SegRow(
        options = listOf(
            state.t("theme_light") to (state.theme == "light"),
            state.t("theme_dark") to (state.theme == "dark"),
            state.t("theme_system") to (state.theme == "system")
        )
    ) { idx ->
        state.theme = listOf("light", "dark", "system")[idx]
        state.touch()
    }
    Spacer(Modifier.height(8.dp))
    OptGroup {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(state.t("compact"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.ink)
                Text(state.t("compact_desc"), fontSize = 11.5.sp, color = p.ink3)
            }
            Switch(
                checked = state.compact,
                onCheckedChange = { state.compact = it; state.touch() },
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
        OptRow(state.t("ui_lang"), state.t("ui_lang_desc")) {
            SelectPill(
                label = I18n.langName(state.uiLang),
                flagCode = state.uiLang
            ) { onPickLang("ui") }
        }
        Divider(p)
        OptRow(state.t("card_translation"), state.t("target_desc")) {
            Column {
                SelectPill(
                    label = I18n.langName(state.target),
                    flagCode = state.target
                ) { onPickLang("target") }
                Spacer(Modifier.height(10.dp))
                RowBtn(state.t("retranslate_all"), fill = true) { state.translatePending() }
            }
        }
    }

    SectionTitle(state.t("voice"))
    OptGroup {
        OptRow(state.t("voice_type"), state.t("voice_type_desc")) {
            Column {
                SegRow(
                    options = listOf(
                        state.t("voice_auto") to (state.gender == "auto"),
                        state.t("voice_female") to (state.gender == "f"),
                        state.t("voice_male") to (state.gender == "m")
                    )
                ) { idx ->
                    state.gender = listOf("auto", "f", "m")[idx]
                    state.touch()
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    state.t("voice_now") + ": " + when (state.gender) {
                        "f" -> state.t("voice_female")
                        "m" -> state.t("voice_male")
                        else -> state.t("voice_auto")
                    },
                    fontSize = 11.sp,
                    color = p.ink3
                )
            }
        }
        Divider(p)
        OptRow(state.t("speed"), state.t("voice_desc")) {
            SegRow(
                options = listOf(
                    state.t("voice_slow") to (state.rate < 0.9f),
                    state.t("voice_normal") to (state.rate in 0.9f..1.1f),
                    state.t("voice_fast") to (state.rate > 1.1f)
                )
            ) { idx ->
                state.rate = listOf(0.6f, 1f, 1.45f)[idx]
                state.touch()
            }
        }
    }

    Spacer(Modifier.height(16.dp))
    HubRow(
        title = state.t("card_colors"),
        desc = paletaNome + " · " + langs.size + " " + state.t("languages").lowercase(Locale.ROOT),
        onClick = onColors
    )
    HubRow(
        title = state.t("data"),
        desc = state.cards.size.toString() + " " + state.t("cards"),
        onClick = onData
    )

    SectionTitle(state.t("about"))
    AboutBlock(state)
}

/* ---------------- Conta ---------------- */

@Composable
fun AccountBlock(state: AppState) {
    val p = LocalPal.current
    OptGroup {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(p.innerChip2),
                contentAlignment = Alignment.Center
            ) { Text("☁", fontSize = 15.sp, color = p.ink3) }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(state.t("cloud_off_title"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.ink)
                Text(state.t("cloud_off_desc"), fontSize = 11.5.sp, color = p.ink3)
                Spacer(Modifier.height(2.dp))
                Text(state.t("sync_native_note"), fontSize = 11.sp, color = p.ink3)
            }
        }
    }
}

/* ---------------- Sobre ---------------- */

@Composable
fun AboutBlock(state: AppState) {
    val p = LocalPal.current
    OptGroup {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFF3A3)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("C", fontFamily = Hand, fontSize = 26.sp, color = Color(0xFF2C2A26))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Cuttie", fontFamily = Hand, fontSize = 22.sp, color = p.ink)
                    Text(state.t("about_version"), fontSize = 11.5.sp, color = p.ink3)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(state.t("about_intro"), fontSize = 12.5.sp, lineHeight = 18.sp, color = p.ink2)
            Spacer(Modifier.height(6.dp))
            Text(
                "Communication · Understanding · Translation · Tracking · Interactivity · Education",
                fontSize = 8.sp,
                lineHeight = 12.sp,
                letterSpacing = 0.3.sp,
                color = p.ink3
            )
            Spacer(Modifier.height(10.dp))
            Text(state.t("about_bullets"), fontSize = 12.sp, lineHeight = 19.sp, color = p.ink2)
        }
    }
}

/* ---------------- Cores ---------------- */

@Composable
fun ColorsPanel(state: AppState) {
    val p = LocalPal.current
    var picking by remember { mutableStateOf<String?>(null) }
    val langs = state.langs()
    val colors = langColors(langs, state.palette, state.colorOverrides)
    val nomes = listOf("classic", "pastel", "vivid", "earth", "cool")

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        nomes.chunked(2).forEach { par ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                par.forEach { nome ->
                    PaletteCard(
                        name = state.t("palette_" + nome),
                        colors = poolOf(nome),
                        selected = state.palette == nome,
                        modifier = Modifier.weight(1f)
                    ) {
                        state.palette = nome
                        state.colorOverrides.clear()
                        state.touch()
                    }
                }
                if (par.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    Text(state.t("colors_desc"), fontSize = 11.5.sp, lineHeight = 17.sp, color = p.ink3)

    if (langs.isEmpty()) {
        Spacer(Modifier.height(10.dp))
        Text(state.t("colors_hint"), fontSize = 11.5.sp, color = p.ink3)
    }
    langs.forEach { code ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Flag(code)
            Spacer(Modifier.width(9.dp))
            Text(
                I18n.langName(code),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = p.ink,
                modifier = Modifier.weight(1f)
            )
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

    if (langs.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        RowBtn(state.t("colors_auto"), fill = true) {
            state.colorOverrides.clear()
            state.touch()
        }
    }

    val alvo = picking
    if (alvo != null) {
        val pool = poolOf(state.palette)
        AlertDialog(
            onDismissRequest = { picking = null },
            title = { Text(state.t("pick_color"), fontFamily = Hand, fontSize = 21.sp) },
            text = {
                Column {
                    pool.chunked(5).forEach { linha ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 5.dp)
                        ) {
                            linha.forEach { c ->
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(c)
                                        .border(1.5.dp, p.emptyBorder, RoundedCornerShape(10.dp))
                                        .clickable {
                                            state.colorOverrides[alvo] = hexOf(c)
                                            state.touch()
                                            picking = null
                                        }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = null }) { Text(state.t("close")) } }
        )
    }
}

@Composable
fun PaletteCard(
    name: String,
    colors: List<Color>,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalPal.current
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) p.innerChip2 else Color.Transparent)
            .border(1.5.dp, if (selected) p.btnBg else p.emptyBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 9.dp)
    ) {
        Text(name, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (selected) p.ink else p.ink2)
        Spacer(Modifier.height(6.dp))
        Row {
            colors.take(5).forEach { c ->
                Box(
                    Modifier
                        .padding(end = 2.dp)
                        .size(8.dp, 15.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(c)
                )
            }
        }
    }
}

/* ---------------- Dados ---------------- */

@Composable
fun DataPanel(state: AppState) {
    val p = LocalPal.current
    val ctx = LocalContext.current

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

    var confirmWipe by remember { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(state.t("cards_saved"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.ink)
            Text(state.t("cards_saved_desc"), fontSize = 11.5.sp, color = p.ink3)
        }
        Text(
            state.cards.size.toString(),
            fontFamily = Hand,
            fontSize = 22.sp,
            color = p.ink
        )
    }

    Spacer(Modifier.height(8.dp))
    RowBtn(state.t("export"), fill = true) { exportLauncher.launch("cuttie-cartoes.json") }
    Spacer(Modifier.height(8.dp))
    RowBtn(state.t("import"), fill = true) {
        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }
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
}

/* ==========================================================
   Peças do menu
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
        options.forEachIndexed { idx, par ->
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (par.second) p.segOn else Color.Transparent)
                    .clickable { onPick(idx) }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    par.first,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (par.second) p.ink else p.ink2,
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

/** linha de opção: título, descrição e o controle embaixo (igual .optrow do app web) */
@Composable
fun OptRow(title: String, desc: String?, content: @Composable () -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp)) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.ink)
        if (desc != null) {
            Spacer(Modifier.height(2.dp))
            Text(desc, fontSize = 11.5.sp, lineHeight = 16.sp, color = p.ink3)
        }
        Spacer(Modifier.height(10.dp))
        content()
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
        Text("›", fontSize = 18.sp, color = p.ink3)
    }
}

@Composable
fun RowBtn(text: String, fill: Boolean = false, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(
        (if (fill) Modifier.fillMaxWidth() else Modifier)
            .clip(RoundedCornerShape(12.dp))
            .background(p.innerChip2)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = p.ink, textAlign = TextAlign.Center)
    }
}

/* reexportado para o LangPicker das configurações */
@Composable
fun SettingsLangPicker(
    state: AppState,
    allowAuto: Boolean,
    current: String,
    onPick: (String) -> Unit,
    onClose: () -> Unit
) = LangPicker(state, allowAuto, current, onPick, onClose)
