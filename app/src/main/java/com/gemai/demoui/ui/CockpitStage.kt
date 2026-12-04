package com.gemai.demoui.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.min
import kotlin.math.roundToInt

const val CANVAS_W = 1920
const val CANVAS_H = 1200
const val VIZ_NORMAL = 580f
const val VIZ_FULL = 1920f
const val STAGE_H = 1080f
const val DOCK_H = 120f

/** Places a child in design pixels on the 1920×1200 cockpit. */
fun Modifier.at(x: Float, y: Float, w: Float, h: Float): Modifier =
    this.offset(x.dp, y.dp).size(w.dp, h.dp)

/**
 * Draws children in a 1920×1200 pixel space (1dp = 1 design pixel), then scales
 * that canvas uniformly so the cockpit keeps its proportions on any IVI display.
 */
@Composable
fun CockpitStage(content: @Composable BoxScope.() -> Unit) {
    val design = Density(density = 1f, fontScale = 1f)
    Layout(
        content = {
            CompositionLocalProvider(LocalDensity provides design) {
                Box(Modifier.size(CANVAS_W.dp, CANVAS_H.dp), content = content)
            }
        },
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(Constraints.fixed(CANVAS_W, CANVAS_H))
        val scale = min(constraints.maxWidth / CANVAS_W.toFloat(), constraints.maxHeight / CANVAS_H.toFloat())
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.placeRelativeWithLayer(
                x = ((constraints.maxWidth - CANVAS_W * scale) / 2f).roundToInt(),
                y = ((constraints.maxHeight - CANVAS_H * scale) / 2f).roundToInt(),
            ) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}
