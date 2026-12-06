package com.gemai.demoui.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.style.TextAlign
import com.gemai.demoui.model.Cockpit
import com.gemai.gemcar.WindowPos
import kotlin.math.PI
import kotlin.math.sin

private val Warm = Color(0xFFFF5A3C)
private val Cool = Color(0xFF6CC8FF)
private val Bad = Color(0xFFFF4D4D)

/** A repeating 0..1 clock; frozen under screenshot tests (infinite animations never go idle). */
@Composable
private fun phase(m: Cockpit): Float {
    if (m.system.fixed) return .3f
    val t = rememberInfiniteTransition(label = "cabin")
    val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart), label = "p")
    return v
}

private val cabFrames = intArrayOf(
    com.gemai.demoui.R.drawable.cab_top_000, com.gemai.demoui.R.drawable.cab_top_001, com.gemai.demoui.R.drawable.cab_top_010, com.gemai.demoui.R.drawable.cab_top_011,
    com.gemai.demoui.R.drawable.cab_top_100, com.gemai.demoui.R.drawable.cab_top_101, com.gemai.demoui.R.drawable.cab_top_110, com.gemai.demoui.R.drawable.cab_top_111,
)

// Points on the rendered cabin (470 × 756 box): seat cushions, door edges, charge port.
private val seatX = floatArrayOf(182f, 290f, 180f, 236f, 292f)
private val seatY = floatArrayOf(344f, 344f, 452f, 452f, 452f)
private const val DOOR_L = 114f
private const val DOOR_R = 356f
private const val REAR_DOOR_Y = 462f
private val PORT = Offset(106f, 592f)
private val Line = Color(0xE6FFFFFF)

/**
 * The cabin from above, rendered from the car's 3D model with the roof removed and soft studio light,
 * like the car's own seat screen. Over it only thin controls: heat on every seat, ventilation on the
 * front two, a belt warning on a seated passenger who is not buckled, and the child locks. Tapping
 * the frunk, trunk, a window or the charge port moves it; the lids and the port cover are part of
 * the render (one frame per combination) and crossfade.
 */
@Composable
fun CabinView(m: Cockpit) {
    val ph = phase(m)
    val c = m.car
    val heat = listOf(c.comfort.heatDriver, c.comfort.heatPassenger) + c.comfort.heatRear
    val frame = (if (c.body.frunkOpen) 4 else 0) or (if (c.body.trunkOpen) 2 else 0) or (if (c.body.chargePortOpen) 1 else 0)
    // Fade and settle in when the view opens.
    val enter = remember { androidx.compose.animation.core.Animatable(if (m.system.fixed) 1f else 0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(520, easing = EaseOut)) }

    Box(Modifier.fillMaxSize().graphicsLayer { alpha = enter.value; val s = .96f + .04f * enter.value; scaleX = s; scaleY = s }) {
        // The render is drawn larger than its box; a layer scale keeps taps lined up with the picture.
        Abs(725, 300, 470, 756, Modifier.graphicsLayer { scaleX = 1.2f; scaleY = 1.2f; translationY = -34f.dpx.toPx() }) {
            androidx.compose.animation.Crossfade(frame, animationSpec = tween(600, easing = EaseOut), label = "cab") { k -> Img(cabFrames[k], 0, 0, 470, 756) }
            // Seat controls, sitting on the cushions.
            for (i in 0..4) {
                val front = i < 2
                HeatIcon(seatX[i] - (if (front) 40f else 17f), seatY[i] - 20f, heat[i]) { val n = (heat[i] + 1) % 4; if (front) m.setSeatHeat0(i, n) else m.setRearHeat(i - 2, n) }
                if (front) {
                    val v = if (i == 0) c.comfort.ventDriver else c.comfort.ventPassenger
                    VentIcon(seatX[i] + 6f, seatY[i] - 20f, v) { m.setSeatVent0(i, (v + 1) % 4) }
                }
                if (c.comfort.occupied[i] && !c.comfort.belted[i]) BeltIcon(seatX[i] - 12f, seatY[i] + 30f, ph) { m.toggleBelt(i) }
            }
            // Tap zones: windows cycle closed → half → open; lids and port toggle.
            val wp = listOf(WindowPos.FRONT_LEFT, WindowPos.FRONT_RIGHT, WindowPos.REAR_LEFT, WindowPos.REAR_RIGHT)
            val win = listOf(c.windows.fl, c.windows.fr, c.windows.rl, c.windows.rr)
            for (i in 0..3) {
                val x = if (i % 2 == 0) DOOR_L - 30f else DOOR_R - 14f
                val y = if (i < 2) 300f else 420f
                Abs(x, y, 44, 100, Modifier.tap { m.setWindow(wp[i], if (win[i] < .25f) .5f else if (win[i] < .75f) 1f else 0f) })
            }
            Abs(140, 90, 190, 150, Modifier.tap { m.frunkOpen = !m.frunkOpen })
            Abs(140, 560, 190, 140, Modifier.tap { m.trunkOpen = !m.trunkOpen })
            Abs(PORT.x - 30, PORT.y - 30, 60, 60, Modifier.tap { m.chargeOpen = !m.chargeOpen })
            // Child-lock buttons beside the rear doors, joined to them by a hairline.
            ChildLockButton(-170f, REAR_DOOR_Y - 34f, c.childLock, left = true) { m.setChildLock(!c.childLock) }
            ChildLockButton(470f + 82f, REAR_DOOR_Y - 34f, c.childLock, left = false) { m.setChildLock(!c.childLock) }
        }
        Chip("Easy Entry", c.comfort.easyEntry, 78, 250) { m.setEasyEntry(!c.comfort.easyEntry) }
        Chip("Steering wheel heat", c.comfort.steeringHeat, 78, 312) { m.setSteeringHeat(!c.comfort.steeringHeat) }
    }
}

@Composable
private fun ChildLockButton(x: Float, y: Float, on: Boolean, left: Boolean, onClick: () -> Unit) {
    val tint by animateColorAsState(if (on) Color.White else Color(0x99FFFFFF), tween(300), label = "cl")
    val bg by animateColorAsState(if (on) Color(0x2EFFFFFF) else Color(0x14FFFFFF), tween(300), label = "clb")
    // Hairline from the button to the rear door, ending in a small dot on the door.
    val bx0 = if (left) x + 88f else DOOR_R
    val bx1 = if (left) DOOR_L else x
    Canvas(Modifier.at(minOf(bx0, bx1) - 4f, y + 30f, kotlin.math.abs(bx1 - bx0) + 8f, 8f)) {
        val a = if (left) 4f else size.width - 4f
        val b = if (left) size.width - 4f else 4f
        drawLine(Color(0x59FFFFFF), Offset(a, 4f), Offset(b, 4f), 1.2f)
        drawCircle(Color(0xCCFFFFFF), 3f, Offset(b, 4f))
    }
    Box(Modifier.at(x, y, 88, 68).clip(RoundedCornerShape(16f.dpx)).background(bg).press { onClick() })
    Canvas(Modifier.at(x, y, 88, 68)) {
        val st = Stroke(2f, cap = StrokeCap.Round)
        // A small figure and a padlock, drawn in thin strokes.
        drawCircle(tint, 4.5f, Offset(34f, 17f), style = st)
        drawRoundRect(tint, Offset(28f, 25f), Size(12f, 18f), CornerRadius(5f), style = st)
        drawRoundRect(tint, Offset(46f, 31f), Size(14f, 12f), CornerRadius(2.5f), style = st)
        drawArc(tint, 180f, 180f, false, Offset(48.5f, 24f), Size(9f, 14f), style = st)
        if (!on) drawLine(tint, Offset(24f, 48f), Offset(64f, 12f), 2f, StrokeCap.Round)
    }
    Txt(if (on) "Child lock on" else "Child lock off", x - 16, y + 76, ts(14f, Color(0x80FFFFFF), lineHeight = 18f, align = TextAlign.Center), w = 120)
}

@Composable
private fun Chip(label: String, on: Boolean, x: Number, y: Number, onClick: () -> Unit) {
    Box(Modifier.at(x, y, 300, 52).clip(RoundedCornerShape(26f.dpx)).background(if (on) css("#ffffff30") else css("#ffffff10")).press { onClick() }, contentAlignment = Alignment.Center) {
        BasicText(label, style = ts(18f, if (on) Color.White else Color(0xB3FFFFFF), weight = if (on) 500 else 400, lineHeight = 24f), softWrap = false)
    }
}

// ------------------------------------------------------------------ icons

/** Lerps each of three lines from white to [lit] as the animated level passes it. */
private fun lineColor(level: Float, k: Int, lit: Color): Color = androidx.compose.ui.graphics.lerp(Line, lit, (level - k).coerceIn(0f, 1f))

/** Three thin heat waves; as many turn red as the heat level, fading smoothly between levels. */
@Composable
private fun HeatIcon(x: Float, y: Float, level: Int, onClick: () -> Unit) {
    val lv by animateFloatAsState(level.toFloat(), tween(380, easing = EaseOut), label = "heat")
    Box(Modifier.at(x - 8, y - 8, 46, 52).clip(RoundedCornerShape(12f.dpx)).press { onClick() })
    Canvas(Modifier.at(x, y, 30, 36)) {
        for (k in 0..2) {
            val cx = 5f + k * 10f
            val path = Path().apply {
                moveTo(cx, 34f)
                cubicTo(cx - 4.5f, 27f, cx + 4.5f, 20f, cx, 13f)
                cubicTo(cx - 3.5f, 8f, cx + 2.5f, 4f, cx, 1f)
            }
            drawPath(path, lineColor(lv, k, Warm), style = Stroke(2.2f, cap = StrokeCap.Round))
        }
    }
}

/** Three thin upward arrows; as many turn blue as the ventilation level. */
@Composable
private fun VentIcon(x: Float, y: Float, level: Int, onClick: () -> Unit) {
    val lv by animateFloatAsState(level.toFloat(), tween(380, easing = EaseOut), label = "vent")
    Box(Modifier.at(x - 8, y - 8, 46, 52).clip(RoundedCornerShape(12f.dpx)).press { onClick() })
    Canvas(Modifier.at(x, y, 30, 36)) {
        for (k in 0..2) {
            val cx = 5f + k * 10f
            val p = Path().apply { moveTo(cx, 34f); lineTo(cx, 4f); moveTo(cx - 3.5f, 9f); lineTo(cx, 3f); lineTo(cx + 3.5f, 9f) }
            drawPath(p, lineColor(lv, k, Cool), style = Stroke(2.2f, cap = StrokeCap.Round))
        }
    }
}

/** A thin red belt mark, shown only for a seated passenger who is not buckled. Tap to buckle. */
@Composable
private fun BeltIcon(x: Float, y: Float, ph: Float, onClick: () -> Unit) {
    val a = .6f + .4f * sin(ph * 2 * PI.toFloat())
    Box(Modifier.at(x - 8, y - 8, 40, 40).press { onClick() })
    Canvas(Modifier.at(x, y, 24, 24)) {
        val col = Bad.copy(alpha = a)
        drawCircle(col, 11f, style = Stroke(1.6f))
        drawLine(col, Offset(7f, 5.5f), Offset(16.5f, 17.5f), 2f, StrokeCap.Round)
        drawRoundRect(col, Offset(13f, 14f), Size(6f, 5f), CornerRadius(1.5f))
    }
}
