package com.gemai.demoui.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser

private fun circle(cx: Float, cy: Float, r: Float) =
    "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0Z"

/** NavigationIcon.tsx: 24-unit stroked glyphs (stroke 1.7, round caps). */
private val strokes: Map<String, String> = mapOf(
    "search" to circle(10.5f, 10.5f, 6.5f) + "m16 16 5 5",
    "close" to "m6 6 12 12M18 6 6 18",
    "back" to "m14 5-7 7 7 7M7 12h14",
    "home" to "m3 11 9-8 9 8M5 10v11h14V10M9 21v-8h6v8",
    "work" to "M6 7h12a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2ZM8 7V3h8v4M4 12h16M10 12v3h4v-3",
    "park" to "m12 2-6 7h3l-5 7h7v6h2v-6h7l-5-7h3Z",
    "shopping" to "M5 8h14l2 13H3ZM8 9V6a4 4 0 0 1 8 0v3",
    "culture" to "m3 8 9-5 9 5ZM3 21h18M5 18v-7m7 7v-7m7 7v-7",
    "coffee" to "M4 8h12v7a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5ZM16 9h2a3 3 0 0 1 0 6h-2M7 2v3m5-3v3",
    "charging" to "m14 2-9 12h6l-1 8 9-12h-6Z",
    "pin" to "M19 10c0 6-7 12-7 12S5 16 5 10a7 7 0 0 1 14 0Z" + circle(12f, 10f, 2.5f),
    "arrow" to "m5 13 7-10 7 10-7-3ZM12 10v12",
    "locate" to circle(12f, 12f, 6f) + "M12 1v4m0 14v4M1 12h4m14 0h4",
    "check" to "m5 12 5 5L20 6",
    "left" to "M15 21V9a3 3 0 0 0-3-3H3m5-5L3 6l5 5",
    "right" to "M9 21V9a3 3 0 0 1 3-3h9m-5-5 5 5-5 5",
    "straight" to "M12 22V2M5 9l7-7 7 7",
    "arrival" to "M5 22V3c5-5 9 5 14 0v10c-5 5-9-5-14 0",
    "pause" to "M8 5v14M16 5v14",
)
private val fills: Map<String, String> = mapOf(
    "locate" to circle(12f, 12f, 2f),
    "play" to "m8 4 12 8-12 8Z",
)
private val cache = HashMap<String, Path>()
private fun path(d: String): Path = cache.getOrPut(d) { PathParser().parsePathString(d).toPath() }

fun DrawScope.navGlyph(name: String, size: Float, color: Color, at: Offset = Offset.Zero, alpha: Float = 1f) {
    val k = size / 24f
    translateBy(at) {
        scale(k, k, pivot = Offset.Zero) {
            strokes[name]?.let {
                drawPath(path(it), color, alpha, Stroke(width = if (name == "pause") 4f else 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            fills[name]?.let { drawPath(path(it), color, alpha, Fill) }
        }
    }
}

private inline fun DrawScope.translateBy(o: Offset, block: DrawScope.() -> Unit) {
    drawContext.transform.translate(o.x, o.y)
    block()
    drawContext.transform.translate(-o.x, -o.y)
}

@Composable
fun NavIcon(name: String, x: Number, y: Number, size: Number, color: Color, alpha: Float = 1f, modifier: Modifier = Modifier) {
    Canvas(Modifier.at(x, y, size, size).then(modifier)) { navGlyph(name, size.toFloat(), color, alpha = alpha) }
}
