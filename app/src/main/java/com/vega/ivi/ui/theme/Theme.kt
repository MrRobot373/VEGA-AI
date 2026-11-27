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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.vega.ivi.core.ThemeMode

/** Design tokens from the VEGA spec: graphite surfaces, one restrained accent, semantic status colours. */
@Immutable
data class VegaColors(
    val bg: Color, val surface: Color, val raised: Color, val line: Color,
    val text: Color, val text2: Color, val text3: Color,
    val accent: Color, val onAccent: Color, val warning: Color, val error: Color, val ok: Color,
    val mapScrim: Color, val dark: Boolean,
)

val DarkTokens = VegaColors(
    bg = Color(0xFF101216), surface = Color(0xFF181C21), raised = Color(0xFF232830), line = Color(0xFF2C323B),
    text = Color(0xFFF1F3F5), text2 = Color(0xFFADB5BD), text3 = Color(0xFF7C858E),
    accent = Color(0xFF64B6D9), onAccent = Color(0xFF0B1A21), warning = Color(0xFFE6AD52), error = Color(0xFFE56B70), ok = Color(0xFF5FC48D),
    mapScrim = Color(0xCC101216), dark = true,
)
val LightTokens = VegaColors(
    bg = Color(0xFFF1F3F5), surface = Color(0xFFFFFFFF), raised = Color(0xFFE9ECEF), line = Color(0xFFDDE1E5),
    text = Color(0xFF20242A), text2 = Color(0xFF5B636B), text3 = Color(0xFF8A929A),
    accent = Color(0xFF1F7FA8), onAccent = Color(0xFFFFFFFF), warning = Color(0xFFB7791F), error = Color(0xFFC53A40), ok = Color(0xFF2E8B57),
    mapScrim = Color(0xCCF1F3F5), dark = false,
)

val LocalVega = staticCompositionLocalOf { DarkTokens }

object V {
    val c: VegaColors @Composable get() = LocalVega.current
}

private val VegaType = Typography(
    displayLarge = TextStyle(fontSize = 64.sp, fontWeight = FontWeight.Light, letterSpacing = (-1).sp),
    displayMedium = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Light),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Medium),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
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
        MaterialTheme(colorScheme = scheme, typography = VegaType, content = content)
    }
}
