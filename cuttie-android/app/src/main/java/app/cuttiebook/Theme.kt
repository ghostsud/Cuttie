package app.cuttiebook

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/* ==========================================================
   Tokens copiados do CSS do app web aprovado (:root e [data-theme=dark])
   ========================================================== */

data class Pal(
    val dark: Boolean,
    val desk: Color,        // --desk  fundo creme
    val paper: Color,       // --paper
    val ink: Color,         // --ink
    val ink2: Color,        // --ink-2
    val ink3: Color,        // --ink-3
    val line: Color,        // --line
    val surface: Color,     // --surface
    val chipBg: Color,      // --chip-bg
    val btnBg: Color,       // --btn-bg
    val btnInk: Color,      // --btn-ink
    val navBg: Color,       // --nav-bg
    val innerChip: Color,   // --inner-chip
    val innerChip2: Color,  // --inner-chip-2
    val innerChip3: Color,  // --inner-chip-3
    val segOn: Color,       // --seg-on
    val dangerBg: Color,    // --danger-bg
    val dangerInk: Color,   // --danger-ink
    val emptyBorder: Color, // --empty-border
    val grab: Color,        // --grab
    val scrim: Color        // --scrim
)

val PalLight = Pal(
    dark = false,
    desk = Color(0xFFFBF7EC),
    paper = Color(0xFFFFFDF6),
    ink = Color(0xFF2C2A26),
    ink2 = Color(0xFF6D6658),
    ink3 = Color(0xFF9A9280),
    line = Color(0x16000000),
    surface = Color(0xFFFFFFFF),
    chipBg = Color(0xFFFFFFFF),
    btnBg = Color(0xFF2C2A26),
    btnInk = Color(0xFFFFF6DA),
    navBg = Color(0xFFFFFDF6),
    innerChip = Color(0x14000000),
    innerChip2 = Color(0x0E000000),
    innerChip3 = Color(0x1A000000),
    segOn = Color(0xFFFFFFFF),
    dangerBg = Color(0xFFFBE3E0),
    dangerInk = Color(0xFFA3342A),
    emptyBorder = Color(0x24000000),
    grab = Color(0x29000000),
    scrim = Color(0x6B201D18)
)

val PalDark = Pal(
    dark = true,
    desk = Color(0xFF171613),
    paper = Color(0xFF211F1B),
    ink = Color(0xFFF4EFE3),
    ink2 = Color(0xFFC6BFAE),
    ink3 = Color(0xFF8F8878),
    line = Color(0x1CFFFFFF),
    surface = Color(0xFF262420),
    chipBg = Color(0xFF262420),
    btnBg = Color(0xFFF4EFE3),
    btnInk = Color(0xFF1A1815),
    navBg = Color(0xFF191815),
    innerChip = Color(0x1AFFFFFF),
    innerChip2 = Color(0x12FFFFFF),
    innerChip3 = Color(0x24FFFFFF),
    segOn = Color(0xFF3D3831),
    dangerBg = Color(0xFF3A2320),
    dangerInk = Color(0xFFFFB0A3),
    emptyBorder = Color(0x26FFFFFF),
    grab = Color(0x33FFFFFF),
    scrim = Color(0x9E000000)
)

val LocalPal = staticCompositionLocalOf { PalLight }

/* texto dentro dos post-its: escuro nos dois temas */
val CardInk = Color(0xFF1E1E1B)
val CardInk2 = Color(0xFF3A3A34)
val CardLine = Color(0x2E000000)   // rgba(0,0,0,.18)
val CardChip = Color(0x16000000)   // rgba(0,0,0,.085)
val SpeakBg = Color(0x9EFFFFFF)    // rgba(255,255,255,.62)
val SpeakInk = Color(0xFF2B2B28)
val SpeakBorder = Color(0x21000000)

/* fonte manuscrita: a mesma Patrick Hand embutida no PWA (OFL) */
val Hand = FontFamily(Font(R.font.patrick_hand, FontWeight.Normal))

fun pal(pref: String, systemDark: Boolean): Pal = when (pref) {
    "dark" -> PalDark
    "light" -> PalLight
    else -> if (systemDark) PalDark else PalLight
}

@Composable
fun CuttieTheme(themePref: String, systemDark: Boolean, content: @Composable () -> Unit) {
    val p = pal(themePref, systemDark)
    val scheme = if (p.dark) darkColorScheme(
        primary = p.btnBg, onPrimary = p.btnInk,
        background = p.desk, onBackground = p.ink,
        surface = p.surface, onSurface = p.ink,
        surfaceVariant = p.innerChip2, onSurfaceVariant = p.ink3,
        error = p.dangerInk, onError = p.dangerBg
    ) else lightColorScheme(
        primary = p.btnBg, onPrimary = p.btnInk,
        background = p.desk, onBackground = p.ink,
        surface = p.surface, onSurface = p.ink,
        surfaceVariant = p.innerChip2, onSurfaceVariant = p.ink3,
        error = p.dangerInk, onError = p.dangerBg
    )
    CompositionLocalProvider(LocalPal provides p) {
        MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
    }
}

/* ==========================================================
   Paletas dos post-its (as 5 do app web, 10 cores cada)
   ========================================================== */

val PALETTES: Map<String, List<Color>> = mapOf(
    "classic" to listOf(
        Color(0xFFFFF3A3), Color(0xFFCFE8FF), Color(0xFFFFD2E0), Color(0xFFD6F2C5),
        Color(0xFFE3D8FF), Color(0xFFFFD9B0), Color(0xFFC8F1E8), Color(0xFFF6DCFF),
        Color(0xFFFFC9C9), Color(0xFFE8F0B8)
    ),
    "pastel" to listOf(
        Color(0xFFFFE6EF), Color(0xFFDBEEFF), Color(0xFFE8E2FF), Color(0xFFD9F6E4),
        Color(0xFFFFF2CC), Color(0xFFFFE8D6), Color(0xFFD6F4F6), Color(0xFFF4E3FA),
        Color(0xFFFFDEDE), Color(0xFFEEF3C9)
    ),
    "vivid" to listOf(
        Color(0xFFFFE066), Color(0xFF8AD8FF), Color(0xFFFFA5CD), Color(0xFFA9F0A6),
        Color(0xFFC3AAFF), Color(0xFFFFB573), Color(0xFF7FE9D5), Color(0xFFF2A6FF),
        Color(0xFFFF9B9B), Color(0xFFDCF26E)
    ),
    "earth" to listOf(
        Color(0xFFF5E6C8), Color(0xFFE0D3BB), Color(0xFFD3E2D0), Color(0xFFEAD6C1),
        Color(0xFFECDCC0), Color(0xFFDCCBB5), Color(0xFFCFE0CD), Color(0xFFF2E3CD),
        Color(0xFFE8D2C2), Color(0xFFE0DCC6)
    ),
    "cool" to listOf(
        Color(0xFFD3E9FF), Color(0xFFDDE8F8), Color(0xFFD9F1EC), Color(0xFFE2E7FF),
        Color(0xFFD2EFF6), Color(0xFFE0E7EC), Color(0xFFD8EFE2), Color(0xFFE6E0FF),
        Color(0xFFD8EEF8), Color(0xFFE0F0EA)
    )
)

fun poolOf(name: String): List<Color> = PALETTES[name] ?: PALETTES["classic"]!!

fun hexOf(c: Color): String {
    val r = Math.round(c.red * 255f)
    val g = Math.round(c.green * 255f)
    val b = Math.round(c.blue * 255f)
    return java.lang.String.format(java.util.Locale.US, "#%02x%02x%02x", r, g, b)
}

fun colorFromHex(hex: String): Color? = try {
    val s = hex.trim().removePrefix("#")
    when (s.length) {
        6 -> Color((0xFF000000L or s.toLong(16)).toInt())
        8 -> {
            // CSS: #rrggbbaa
            val r = s.substring(0, 2).toLong(16)
            val g = s.substring(2, 4).toLong(16)
            val b = s.substring(4, 6).toLong(16)
            val a = s.substring(6, 8).toLong(16)
            Color(((a shl 24) or (r shl 16) or (g shl 8) or b).toInt())
        }
        else -> null
    }
} catch (e: Exception) { null }

/** uma cor diferente por idioma, estável e persistida (igual ao app web) */
fun langColors(langs: List<String>, paletteName: String, custom: Map<String, String>): Map<String, Color> {
    val pool = poolOf(paletteName)
    val out = LinkedHashMap<String, Color>()
    val usadas = HashSet<Color>()
    langs.sorted().forEach { code ->
        val salva = custom[code]?.let { colorFromHex(it) }
        if (salva != null) {
            out[code] = salva
            usadas.add(salva)
        } else {
            val livre = pool.firstOrNull { !usadas.contains(it) } ?: pool[0]
            out[code] = livre
            usadas.add(livre)
        }
    }
    return out
}

/* ==========================================================
   Bandeirinhas (mesmos SVGs do app web, recortados 18x13.5)
   ========================================================== */

private val FLAG_RES: Map<String, Int> = mapOf(
    "pt" to R.drawable.flag_br, "en" to R.drawable.flag_us, "es" to R.drawable.flag_es,
    "fr" to R.drawable.flag_fr, "it" to R.drawable.flag_it, "de" to R.drawable.flag_de,
    "ja" to R.drawable.flag_jp, "ko" to R.drawable.flag_kr, "zh" to R.drawable.flag_cn,
    "ru" to R.drawable.flag_ru, "ar" to R.drawable.flag_sa, "hi" to R.drawable.flag_in,
    "nl" to R.drawable.flag_nl, "pl" to R.drawable.flag_pl, "tr" to R.drawable.flag_tr,
    "sv" to R.drawable.flag_se, "uk" to R.drawable.flag_ua, "el" to R.drawable.flag_gr,
    "he" to R.drawable.flag_il, "th" to R.drawable.flag_th, "vi" to R.drawable.flag_vn,
    "id" to R.drawable.flag_id, "fi" to R.drawable.flag_fi, "da" to R.drawable.flag_dk,
    "no" to R.drawable.flag_no, "cs" to R.drawable.flag_cz, "ro" to R.drawable.flag_ro,
    "hu" to R.drawable.flag_hu, "bg" to R.drawable.flag_bg, "fa" to R.drawable.flag_ir
)

fun flagRes(code: String): Int? = FLAG_RES[code.lowercase()]
