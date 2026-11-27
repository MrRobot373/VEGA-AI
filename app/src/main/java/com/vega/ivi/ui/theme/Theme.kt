package com.vega.ivi.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.vega.ivi.R
import com.vega.ivi.core.ThemeMode

/** Inter (SIL OFL), bundled. Devanagari falls back to the system Noto font. */
val Inter = FontFamily(
    Font(R.font.inter_300, FontWeight.Light), Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_500, FontWeight.Medium), Font(R.font.inter_600, FontWeight.SemiBold),
)

/**
 * Design tokens. One accent, used only for "on" and selection. Surfaces are separated by tone, not borders.
 */
@Immutable
data class VegaColors(
    val bg: Color, val pane: Color, val surface: Color, val raised: Color, val line: Color,
    val text: Color, val text2: Color, val text3: Color,
    val accent: Color, val accentSoft: Color, val onAccent: Color,
    val warning: Color, val error: Color, val ok: Color, val scrim: Color, val dark: Boolean,
)

val DarkTokens = VegaColors(
    bg = Color(0xFF0D0E10), pane = Color(0xFF111215), surface = Color(0xFF17191C), raised = Color(0xFF202327), line = Color(0xFF26292D),
    text = Color(0xFFECEDEF), text2 = Color(0xFF9EA3AA), text3 = Color(0xFF6A7077),
    accent = Color(0xFF4C9BE8), accentSoft = Color(0x264C9BE8), onAccent = Color(0xFFFFFFFF),
    warning = Color(0xFFE2A33B), error = Color(0xFFE5484D), ok = Color(0xFF4CB782), scrim = Color(0x99000000), dark = true,
)
val LightTokens = VegaColors(
    bg = Color(0xFFEDEEF0), pane = Color(0xFFF4F5F6), surface = Color(0xFFFFFFFF), raised = Color(0xFFF0F1F3), line = Color(0xFFE2E4E7),
    text = Color(0xFF16181B), text2 = Color(0xFF5D636A), text3 = Color(0xFF959BA2),
    accent = Color(0xFF2F7BD9), accentSoft = Color(0x1F2F7BD9), onAccent = Color(0xFFFFFFFF),
    warning = Color(0xFFB7791F), error = Color(0xFFD13438), ok = Color(0xFF2E8B57), scrim = Color(0x66000000), dark = false,
)

val LocalVega = staticCompositionLocalOf { DarkTokens }

object V {
    val c: VegaColors @Composable get() = LocalVega.current
}

private fun t(size: Int, w: FontWeight = FontWeight.Normal, ls: Double = 0.0) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, fontWeight = w, letterSpacing = ls.sp)

private val VegaType = Typography(
    displayLarge = t(72, FontWeight.Light, -2.0), displayMedium = t(44, FontWeight.Light, -1.0),
    headlineMedium = t(26, FontWeight.Medium, -0.3), titleLarge = t(20, FontWeight.Medium, -0.2), titleMedium = t(17, FontWeight.Medium),
    bodyLarge = t(16), bodyMedium = t(14), bodySmall = t(13), labelLarge = t(14, FontWeight.Medium), labelMedium = t(12, FontWeight.Medium),
)

@Composable
fun VegaTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.DARK -> true; ThemeMode.LIGHT -> false; ThemeMode.AUTO -> isSystemInDarkTheme() }
    val t = if (dark) DarkTokens else LightTokens
    val scheme = if (dark) darkColorScheme(primary = t.accent, onPrimary = t.onAccent, background = t.bg, surface = t.surface,
        onSurface = t.text, onBackground = t.text, surfaceVariant = t.raised, outline = t.line, error = t.error)
    else lightColorScheme(primary = t.accent, onPrimary = t.onAccent, background = t.bg, surface = t.surface,
        onSurface = t.text, onBackground = t.text, surfaceVariant = t.raised, outline = t.line, error = t.error)
    CompositionLocalProvider(LocalVega provides t) {
        MaterialTheme(colorScheme = scheme, typography = VegaType) {
            androidx.compose.material3.ProvideTextStyle(TextStyle(fontFamily = Inter, color = t.text), content)
        }
    }
}
