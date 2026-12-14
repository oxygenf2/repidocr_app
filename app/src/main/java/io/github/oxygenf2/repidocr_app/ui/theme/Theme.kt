package io.github.oxygenf2.repidocr_app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import io.github.oxygenf2.repidocr_app.data.ThemeMode

// Field Notes tokens (docs/visual-design-spec.md section 3).
// Paper (light) / Graphite (dark); citron is the action surface, annotation
// blue is for image annotations and supporting controls.
private val PaperBackground = Color(0xFFF5F4EE)
private val PaperSurface = Color(0xFFFFFEF9)
private val PaperSoft = Color(0xFFEAEAE0)
private val PaperInk = Color(0xFF22271E)
private val PaperMuted = Color(0xFF626956)
private val PaperLine = Color(0xFFD3D6C8)
private val PaperBlue = Color(0xFF304BCB)
private val PaperBlueSoft = Color(0xFFE8EBFF)
private val PaperError = Color(0xFFAB3B2B)
private val PaperSuccess = Color(0xFF24693E)
private val PaperViewer = Color(0xFFE5E6DC)

private val GraphiteBackground = Color(0xFF181B17)
private val GraphiteSurface = Color(0xFF22261F)
private val GraphiteSoft = Color(0xFF2B3027)
private val GraphiteInk = Color(0xFFF2F3E9)
private val GraphiteMuted = Color(0xFFADB5A1)
private val GraphiteLine = Color(0xFF41483A)
private val GraphiteBlue = Color(0xFFADBAFF)
private val GraphiteBlueSoft = Color(0xFF30394D)
private val GraphiteError = Color(0xFFFFB09C)
private val GraphiteSuccess = Color(0xFF9BDBAF)
private val GraphiteViewer = Color(0xFF10130F)

// Citron is identical in both themes (filled surface + dark ink text).
val Citron = Color(0xFFDFFF70)
val OnCitron = Color(0xFF242B18)

/** Colors beyond the Material 3 set used by the Field Notes layout. */
data class FieldColors(
    val soft: Color,
    val line: Color,
    val blue: Color,
    val blueSoft: Color,
    val success: Color,
    val viewer: Color,
    val citron: Color = Citron,
    val onCitron: Color = OnCitron,
)

val LocalFieldColors = staticCompositionLocalOf {
    FieldColors(PaperSoft, PaperLine, PaperBlue, PaperBlueSoft, PaperSuccess, PaperViewer)
}

val fieldColors: FieldColors
    @Composable get() = LocalFieldColors.current

private fun paperScheme(): ColorScheme = lightColorScheme(
    background = PaperBackground,
    onBackground = PaperInk,
    surface = PaperSurface,
    onSurface = PaperInk,
    surfaceVariant = PaperSoft,
    onSurfaceVariant = PaperMuted,
    primary = Citron,
    onPrimary = OnCitron,
    secondary = PaperBlue,
    onSecondary = Color.White,
    secondaryContainer = PaperBlueSoft,
    onSecondaryContainer = PaperBlue,
    error = PaperError,
    outline = PaperLine,
    outlineVariant = PaperLine,
)

private fun graphiteScheme(): ColorScheme = darkColorScheme(
    background = GraphiteBackground,
    onBackground = GraphiteInk,
    surface = GraphiteSurface,
    onSurface = GraphiteInk,
    surfaceVariant = GraphiteSoft,
    onSurfaceVariant = GraphiteMuted,
    primary = Citron,
    onPrimary = OnCitron,
    secondary = GraphiteBlue,
    onSecondary = Color(0xFF181B17),
    secondaryContainer = GraphiteBlueSoft,
    onSecondaryContainer = GraphiteBlue,
    error = GraphiteError,
    outline = GraphiteLine,
    outlineVariant = GraphiteLine,
)

@Composable
fun resolveSystemMode(): ThemeMode =
    if (isSystemInDarkTheme()) ThemeMode.DARK else ThemeMode.LIGHT

@Composable
fun FieldNotesTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val dark = themeMode == ThemeMode.DARK
    val scheme = if (dark) graphiteScheme() else paperScheme()
    val field = if (dark) {
        FieldColors(GraphiteSoft, GraphiteLine, GraphiteBlue, GraphiteBlueSoft, GraphiteSuccess, GraphiteViewer)
    } else {
        FieldColors(PaperSoft, PaperLine, PaperBlue, PaperBlueSoft, PaperSuccess, PaperViewer)
    }
    CompositionLocalProvider(LocalFieldColors provides field) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
