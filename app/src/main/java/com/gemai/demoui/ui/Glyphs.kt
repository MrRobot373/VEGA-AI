package com.gemai.demoui.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Accent colour for an app's line icon; most are white, a few carry their brand colour. */
fun appAccent(id: String): Color = when (id) {
    "spotify", "whatsapp" -> Color(0xFF3DDC84)
    "youtube", "ytmusic" -> Color(0xFFFF4E45)
    "telegram" -> Color(0xFF4FB3F6)
    "maps" -> Color(0xFF5AA9FF)
    "phone", "messages" -> Color(0xFF5AD67D)
    else -> Color(0xFFE7E9ED)
}

/**
 * Thin line icons drawn in code, used when an app has no icon of its own (built-in screens, apps not
 * installed) so every tile in the tray shares one clean style. Drawn on a 48 × 48 grid.
 */
@Composable
fun AppGlyph(id: String, size: Float, color: Color = appAccent(id)) {
    Canvas(Modifier.size(size.dpx)) {
        val k = this.size.width / 48f
        val st = Stroke(2.6f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun o(x: Float, y: Float) = Offset(x * k, y * k)
        fun sz(w: Float, h: Float) = Size(w * k, h * k)
        fun path(b: Path.() -> Unit) = drawPath(Path().apply(b), color, style = st)
        fun P(b: Path.() -> Unit) = Path().apply(b)
        when (id) {
            "maps" -> {
                path { moveTo(24f * k, 42f * k); cubicTo(14f * k, 30f * k, 11f * k, 24f * k, 11f * k, 19f * k); cubicTo(11f * k, 11f * k, 17f * k, 6f * k, 24f * k, 6f * k); cubicTo(31f * k, 6f * k, 37f * k, 11f * k, 37f * k, 19f * k); cubicTo(37f * k, 24f * k, 34f * k, 30f * k, 24f * k, 42f * k); close() }
                drawCircle(color, 5f * k, o(24f, 19f), style = st)
            }
            "search" -> { drawCircle(color, 12f * k, o(21f, 21f), style = st); drawLine(color, o(30f, 30f), o(40f, 40f), st.width, StrokeCap.Round) }
            "calendar" -> {
                drawRoundRect(color, o(8f, 11f), sz(32f, 29f), CornerRadius(5f * k), style = st)
                drawLine(color, o(8f, 19f), o(40f, 19f), st.width); drawLine(color, o(16f, 7f), o(16f, 14f), st.width, StrokeCap.Round); drawLine(color, o(32f, 7f), o(32f, 14f), st.width, StrokeCap.Round)
                for (r in 0..1) for (c in 0..2) drawCircle(color, 1.6f * k, o(16f + c * 8f, 26f + r * 7f))
            }
            "notes" -> {
                drawRoundRect(color, o(11f, 7f), sz(26f, 34f), CornerRadius(4f * k), style = st)
                for (i in 0..2) drawLine(color, o(17f, 17f + i * 7f), o(if (i == 2) 26f else 31f, 17f + i * 7f), st.width, StrokeCap.Round)
            }
            "manual" -> {
                path { moveTo(24f * k, 12f * k); cubicTo(19f * k, 9f * k, 13f * k, 8f * k, 7f * k, 9f * k); lineTo(7f * k, 37f * k); cubicTo(13f * k, 36f * k, 19f * k, 37f * k, 24f * k, 40f * k); cubicTo(29f * k, 37f * k, 35f * k, 36f * k, 41f * k, 37f * k); lineTo(41f * k, 9f * k); cubicTo(35f * k, 8f * k, 29f * k, 9f * k, 24f * k, 12f * k); close() }
                drawLine(color, o(24f, 12f), o(24f, 40f), st.width)
            }
            "settings" -> {
                drawCircle(color, 6f * k, o(24f, 24f), style = st)
                for (i in 0 until 8) rotate(i * 45f, o(24f, 24f)) { drawLine(color, o(24f, 7f), o(24f, 12f), st.width * 1.5f, StrokeCap.Round) }
                drawCircle(color, 12.5f * k, o(24f, 24f), style = st)
            }
            "phone" -> path {
                moveTo(14f * k, 7f * k); lineTo(19f * k, 7f * k); lineTo(22f * k, 15f * k); lineTo(18f * k, 19f * k)
                cubicTo(20f * k, 24f * k, 24f * k, 28f * k, 29f * k, 30f * k); lineTo(33f * k, 26f * k); lineTo(41f * k, 29f * k); lineTo(41f * k, 34f * k)
                cubicTo(41f * k, 38f * k, 38f * k, 41f * k, 34f * k, 41f * k); cubicTo(20f * k, 40f * k, 8f * k, 28f * k, 7f * k, 14f * k); cubicTo(7f * k, 10f * k, 10f * k, 7f * k, 14f * k, 7f * k); close()
            }
            "messages" -> {
                path { moveTo(12f * k, 9f * k); lineTo(36f * k, 9f * k); cubicTo(39f * k, 9f * k, 41f * k, 11f * k, 41f * k, 14f * k); lineTo(41f * k, 29f * k); cubicTo(41f * k, 32f * k, 39f * k, 34f * k, 36f * k, 34f * k); lineTo(20f * k, 34f * k); lineTo(12f * k, 41f * k); lineTo(12f * k, 34f * k); cubicTo(9f * k, 34f * k, 7f * k, 32f * k, 7f * k, 29f * k); lineTo(7f * k, 14f * k); cubicTo(7f * k, 11f * k, 9f * k, 9f * k, 12f * k, 9f * k); close() }
                for (i in 0..2) drawCircle(color, 1.8f * k, o(16f + i * 8f, 21.5f))
            }
            "whatsapp" -> {
                drawArc(color, 120f, 300f, false, o(8f, 8f), sz(32f, 32f), style = st)
                path { moveTo(13f * k, 34f * k); lineTo(9f * k, 41f * k); lineTo(17f * k, 38f * k) }
                path { moveTo(18f * k, 17f * k); cubicTo(18f * k, 24f * k, 24f * k, 30f * k, 31f * k, 30f * k) }
            }
            "telegram" -> path { moveTo(6f * k, 23f * k); lineTo(41f * k, 9f * k); lineTo(35f * k, 39f * k); lineTo(22f * k, 30f * k); lineTo(18f * k, 37f * k); lineTo(18f * k, 28f * k); lineTo(35f * k, 15f * k); lineTo(15f * k, 26f * k); close() }
            "spotify" -> {
                drawCircle(color, 17f * k, o(24f, 24f), style = st)
                for (i in 0..2) drawArc(color, 200f, 140f, false, o(13f + i * 2f, 17f + i * 6f), sz(22f - i * 4f, 12f - i * 2f), style = st)
            }
            "ytmusic" -> {
                drawCircle(color, 17f * k, o(24f, 24f), style = st); drawCircle(color, 9f * k, o(24f, 24f), style = st)
                drawPath(P { moveTo(22f * k, 20.5f * k); lineTo(28f * k, 24f * k); lineTo(22f * k, 27.5f * k); close() }, color)
            }
            "youtube" -> {
                drawRoundRect(color, o(6f, 12f), sz(36f, 25f), CornerRadius(8f * k), style = st)
                drawPath(P { moveTo(20f * k, 18f * k); lineTo(30f * k, 24.5f * k); lineTo(20f * k, 31f * k); close() }, color)
            }
            "music" -> {
                drawLine(color, o(19f, 34f), o(19f, 10f), st.width, StrokeCap.Round); drawLine(color, o(19f, 10f), o(38f, 7f), st.width, StrokeCap.Round); drawLine(color, o(38f, 7f), o(38f, 31f), st.width, StrokeCap.Round)
                drawCircle(color, 5f * k, o(14f, 35f), style = st); drawCircle(color, 5f * k, o(33f, 32f), style = st)
            }
            else -> {
                for (r in 0..1) for (c in 0..1) drawRoundRect(color, o(9f + c * 17f, 9f + r * 17f), sz(13f, 13f), CornerRadius(3.5f * k), style = st)
            }
        }
    }
}

/** Line icons for settings pages that have no prototype artwork, matching its 50 × 50 white style. */
fun DrawScope.navGlyph(page: String, color: Color) {
    val k = size.width / 50f
    val st = Stroke(2.6f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun o(x: Float, y: Float) = Offset(x * k, y * k)
    when (page) {
        "Windows" -> {
            // A side window with the glass half down.
            val p = Path().apply { moveTo(10f * k, 36f * k); lineTo(10f * k, 22f * k); lineTo(22f * k, 12f * k); lineTo(40f * k, 12f * k); lineTo(40f * k, 36f * k); close() }
            drawPath(p, color, style = st)
            drawLine(color, o(14f, 27f), o(36f, 27f), st.width, StrokeCap.Round)
            drawLine(color, o(25f, 31f), o(25f, 41f), st.width * .8f, StrokeCap.Round); drawLine(color, o(21f, 37f), o(25f, 41f), st.width * .8f, StrokeCap.Round); drawLine(color, o(29f, 37f), o(25f, 41f), st.width * .8f, StrokeCap.Round)
        }
        "Energy" -> {
            val p = Path().apply { moveTo(28f * k, 6f * k); lineTo(13f * k, 28f * k); lineTo(24f * k, 28f * k); lineTo(21f * k, 44f * k); lineTo(37f * k, 21f * k); lineTo(26f * k, 21f * k); close() }
            drawPath(p, color, style = st)
        }
        "Monitor" -> {
            // A gauge with a needle.
            drawArc(color, 150f, 240f, false, o(8f, 9f), Size(34f * k, 34f * k), style = st)
            val a = (-50.0) * PI / 180
            drawLine(color, o(25f, 26f), Offset((25f + 11f * sin(a).toFloat()) * k, (26f - 11f * cos(a).toFloat()) * k), st.width, StrokeCap.Round)
            drawCircle(color, 2.4f * k, o(25f, 26f))
        }
        "CAN bus" -> {
            // Two wires with a box on each end.
            drawRoundRect(color, o(7f, 15f), Size(11f * k, 20f * k), CornerRadius(3f * k), style = st)
            drawRoundRect(color, o(32f, 15f), Size(11f * k, 20f * k), CornerRadius(3f * k), style = st)
            drawLine(color, o(18f, 21f), o(32f, 21f), st.width, StrokeCap.Round); drawLine(color, o(18f, 29f), o(32f, 29f), st.width, StrokeCap.Round)
        }
    }
}
