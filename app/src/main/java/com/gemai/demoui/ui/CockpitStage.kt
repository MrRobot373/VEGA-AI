package com.gemai.demoui.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** The design the prototype was drawn for: 1920 × 1200 (16:10). */
const val CANVAS_W = 1920
const val CANVAS_H = 1200
const val VIZ_NORMAL = 580f
const val DOCK_H = 120f

/**
 * The size of the design space on this screen, in design pixels (1 px = 1dp inside the stage).
 *
 * The cockpit is drawn at the prototype's own size and scale, then the space grows to fill the screen:
 * a wider screen adds width (the map and the drawers' backgrounds take it, centred content stays centred),
 * a taller one adds height (everything anchored to the bottom moves down). On a 16:10 screen the extra is
 * zero and nothing moves, so the exact replica is untouched.
 */
class StageSize(val w: Float, val h: Float) {
    /** Extra width on each side of the 1920-wide content. */
    val dx: Float = floor(((w - CANVAS_W) / 2f).coerceAtLeast(0f))
    /** Extra height above the bottom-anchored content. */
    val dy: Float = floor((h - CANVAS_H).coerceAtLeast(0f))
    /** Height of everything above the dock (1080 on the prototype). */
    val stageH: Float get() = h - DOCK_H
    /** Width of the map zone when the sidebar is collapsed (1340 on the prototype). */
    val mapW: Float get() = w - VIZ_NORMAL
    /** Width of the sidebar when it is expanded over the whole screen. */
    val vizFull: Float get() = w
}

val LocalStage = compositionLocalOf { StageSize(CANVAS_W.toFloat(), CANVAS_H.toFloat()) }

/** The design size for a screen of [widthPx] × [heightPx]; the scale that maps design pixels to screen pixels. */
fun stageFor(widthPx: Float, heightPx: Float): Pair<StageSize, Float> {
    val aspect = widthPx / heightPx
    val scale = if (aspect >= CANVAS_W / CANVAS_H.toFloat()) heightPx / CANVAS_H else widthPx / CANVAS_W
    return StageSize(widthPx / scale, heightPx / scale) to scale
}

/** Draws children in the stage's design space and scales it uniformly to the screen. */
@Composable
fun CockpitStage(content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val (stage, scale) = stageFor(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val design = Density(density = 1f, fontScale = 1f)
        Layout(
            content = {
                CompositionLocalProvider(LocalDensity provides design, LocalStage provides stage) {
                    Box(Modifier.size(stage.w.dp, stage.h.dp), content = content)
                }
            },
        ) { measurables, c ->
            val placeable = measurables.first().measure(Constraints.fixed(ceil(stage.w).toInt(), ceil(stage.h).toInt()))
            layout(c.maxWidth, c.maxHeight) {
                placeable.placeRelativeWithLayer(
                    x = ((c.maxWidth - stage.w * scale) / 2f).roundToInt(),
                    y = ((c.maxHeight - stage.h * scale) / 2f).roundToInt(),
                ) {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
        }
    }
}
