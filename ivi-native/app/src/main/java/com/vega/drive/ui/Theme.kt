package com.vega.drive.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.vega.drive.R

@Immutable
data class Palette(
    val dark: Boolean,
    val bg: Color, val panel: Color, val card: Color, val cardHi: Color, val line: Color,
    val text: Color, val dim: Color, val faint: Color,
    val accent: Color, val onAccent: Color, val green: Color, val red: Color, val amber: Color, val heat: Color, val cold: Color,
    val scrim: Color,
)

val DarkPalette = Palette(
    dark = true,
    bg = Color(0xFF0D0E11), panel = Color(0xFF141619), card = Color(0xFF1C1F24), cardHi = Color(0xFF262A30), line = Color(0xFF2E3238),
    text = Color(0xFFEEF0F3), dim = Color(0xFFA0A7B1), faint = Color(0xFF6B727C),
    accent = Color(0xFF3E8BFF), onAccent = Color.White, green = Color(0xFF35C77C), red = Color(0xFFFF4D4F), amber = Color(0xFFFFB020),
    heat = Color(0xFFFF7A2F), cold = Color(0xFF4AA8FF), scrim = Color(0x99000000),
)

val LightPalette = Palette(
    dark = false,
    bg = Color(0xFFE9EBEE), panel = Color(0xFFF4F5F7), card = Color(0xFFFFFFFF), cardHi = Color(0xFFE4E7EB), line = Color(0xFFD5D9DF),
    text = Color(0xFF15171A), dim = Color(0xFF59606A), faint = Color(0xFF8C939C),
    accent = Color(0xFF1F6FEB), onAccent = Color.White, green = Color(0xFF1E9E5A), red = Color(0xFFE5393B), amber = Color(0xFFD48A00),
    heat = Color(0xFFE8601C), cold = Color(0xFF1E88E5), scrim = Color(0x66000000),
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }

val Inter = FontFamily(
    Font(R.font.inter_300, FontWeight.Light),
    Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold),
)

object T {
    val c: Palette @Composable get() = LocalPalette.current
}

fun style(size: TextUnit, weight: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified) =
    TextStyle(fontFamily = Inter, fontSize = size, fontWeight = weight, color = color, letterSpacing = 0.sp)

@Composable
fun DriveTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPalette provides if (dark) DarkPalette else LightPalette, content = content)
}
