package app.cuttiebook

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DeskLight = Color(0xFFFBF7EC)
val SurfaceLight = Color(0xFFFFFDF6)
val InkLight = Color(0xFF2A2622)
val Ink3Light = Color(0xFF8B8272)
val LineLight = Color(0xFFE6DECD)

val DeskDark = Color(0xFF171613)
val SurfaceDark = Color(0xFF211F1B)
val InkDark = Color(0xFFF2EDE1)
val Ink3Dark = Color(0xFF9A9284)
val LineDark = Color(0xFF35322B)

val AccentLight = Color(0xFF2E2A25)
val AccentDark = Color(0xFFEDE6D6)

private val LightScheme = lightColorScheme(
    primary = AccentLight,
    onPrimary = Color(0xFFFFFDF6),
    background = DeskLight,
    onBackground = InkLight,
    surface = SurfaceLight,
    onSurface = InkLight,
    surfaceVariant = Color(0xFFF3ECDC),
    onSurfaceVariant = Ink3Light
)

private val DarkScheme = darkColorScheme(
    primary = AccentDark,
    onPrimary = Color(0xFF171613),
    background = DeskDark,
    onBackground = InkDark,
    surface = SurfaceDark,
    onSurface = InkDark,
    surfaceVariant = Color(0xFF2B2823),
    onSurfaceVariant = Ink3Dark
)

@Composable
fun CuttieTheme(pref: String, content: @Composable () -> Unit) {
    val dark = when (pref) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = Typography(),
        content = content
    )
}

/* ---------- paleta dos post-its (uma cor diferente por idioma) ---------- */

private val Pastel = listOf(
    Color(0xFFFDE68A), // amarelo
    Color(0xFFFBCFE8), // rosa
    Color(0xFFBFDBFE), // azul
    Color(0xFFBBF7D0), // verde
    Color(0xFFFED7AA), // laranja
    Color(0xFFDDD6FE), // lilás
    Color(0xFFA7F3D0), // menta
    Color(0xFFFECACA), // vermelho claro
    Color(0xFFFEF08A), // limão
    Color(0xFFC7D2FE), // azul-lavanda
    Color(0xFFF5D0FE), // orquídea
    Color(0xFFD9F99D)  // pistache
)

val CardInk = Color(0xFF2A2622)

/** cor estável e sem repetição para cada idioma */
fun langColors(langs: List<String>, custom: Map<String, String>): Map<String, Color> {
    val out = LinkedHashMap<String, Color>()
    var i = 0
    langs.sorted().forEach { code ->
        val c = custom[code]
        if (c != null && c.length == 7 && c.startsWith("#")) {
            out[code] = runCatching { Color(android.graphics.Color.parseColor(c)) }.getOrDefault(Pastel[0])
        } else {
            out[code] = Pastel[i % Pastel.size]
            i++
        }
    }
    return out
}
