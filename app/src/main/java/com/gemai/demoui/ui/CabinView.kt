package com.gemai.demoui.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
private val Ok = Color(0xFF5AD67D)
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

// Points on the rendered cabin (470 × 756 box): seat centres, windows, charge port.
private val seatX = floatArrayOf(172f, 296f, 172f, 236f, 298f)
private val seatY = floatArrayOf(338f, 338f, 462f, 462f, 462f)
private const val WIN_L = 120f
private const val WIN_R = 338f
private val winTop = floatArrayOf(252f, 252f, 415f, 415f)
private val winLen = floatArrayOf(150f, 150f, 120f, 120f)
private val PORT = Offset(113f, 642f)

/**
 * The cabin from above, rendered from the car's 3D model with the roof removed, like the car's own
 * seat screen. Over it: heat on every seat, ventilation on the front two, belts on whoever is seated,
 * the windows with how far they are open, the glass roof, child locks and the charging cable. The
 * frunk, trunk and charge-port cover are part of the render (one frame per combination).
 */
@Composable
fun CabinView(m: Cockpit) {
    val ph = phase(m)
    val c = m.car
    val roof by animateFloatAsState(if (c.body.sunroofOpen) 1f else 0f, tween(700, easing = EaseOut), label = "roof")
    val win = listOf(c.windows.fl, c.windows.fr, c.windows.rl, c.windows.rr).mapIndexed { i, v -> animateFloatAsState(v, tween(450, easing = EaseOut), label = "w$i").value }
    val heat = listOf(c.comfort.heatDriver, c.comfort.heatPassenger) + c.comfort.heatRear
    val frame = (if (c.body.frunkOpen) 4 else 0) or (if (c.body.trunkOpen) 2 else 0) or (if (c.body.chargePortOpen) 1 else 0)

    Abs(725, 300, 470, 756) {
        // Warm and cool glows under the seats, then the car, then glass and cable on top.
        Canvas(Modifier.at(0, 0, 470, 756)) {
            if (c.mood.on) {
                val mc = Color(0xFF000000.toInt() or (c.mood.rgb and 0xFFFFFF))
                drawRoundRect(Brush.radialGradient(listOf(mc.copy(alpha = .30f), Color.Transparent), Offset(235f, 390f), 240f), Offset(110f, 230f), Size(250f, 330f), CornerRadius(40f))
            }
        }
        androidx.compose.animation.Crossfade(frame, animationSpec = tween(450), label = "cab") { k -> Img(cabFrames[k], 0, 0, 470, 756) }
        Canvas(Modifier.at(0, 0, 470, 756)) {
            for (i in 0..4) {
                val ctr = Offset(seatX[i], seatY[i])
                if (heat[i] > 0) drawCircle(Brush.radialGradient(listOf(Warm.copy(alpha = .16f * heat[i]), Color.Transparent), ctr, 70f), 70f, ctr, blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
            }
            for (i in 0..1) {
                val v = if (i == 0) c.comfort.ventDriver else c.comfort.ventPassenger
                if (v > 0) {
                    val ctr = Offset(seatX[i], seatY[i])
                    drawCircle(Brush.radialGradient(listOf(Cool.copy(alpha = .14f * v), Color.Transparent), ctr, 70f), 70f, ctr, blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
                    for (k in 0 until 3) {
                        val t = (ph + k / 3f) % 1f
                        val x = seatX[i] - 22f + k * 22f
                        drawLine(Cool.copy(alpha = (1f - t) * .9f), Offset(x, seatY[i] + 40f - t * 60f), Offset(x, seatY[i] + 24f - t * 60f), 4f, StrokeCap.Round)
                    }
                }
            }
            if (c.comfort.steeringHeat) {
                val w = Offset(172f, 284f)
                drawCircle(Warm.copy(alpha = .55f + .3f * sin(ph * 2 * PI.toFloat())), 24f, w, style = Stroke(5f))
            }
            drawRoof(roof)
            drawWindows(win)
            drawChargeCable(c.energy.plugged, c.energy.charging, c.body.chargePortOpen, ph)
        }
        // Controls on each seat.
        for (i in 0..4) {
            val front = i < 2
            HeatIcon(seatX[i] - (if (front) 37f else 17f), seatY[i] - 24f, heat[i], ph) { val n = (heat[i] + 1) % 4; if (front) m.setSeatHeat0(i, n) else m.setRearHeat(i - 2, n) }
            if (front) {
                val v = if (i == 0) c.comfort.ventDriver else c.comfort.ventPassenger
                VentIcon(seatX[i] + 3f, seatY[i] - 24f, v) { m.setSeatVent0(i, (v + 1) % 4) }
            }
            if (c.comfort.occupied[i]) BeltIcon(seatX[i] - 14f, seatY[i] + 22f, c.comfort.belted[i], ph) { m.toggleBelt(i) }
        }
        // Windows: tap to cycle closed → half → open; the percentage sits next to the glass.
        val wp = listOf(WindowPos.FRONT_LEFT, WindowPos.FRONT_RIGHT, WindowPos.REAR_LEFT, WindowPos.REAR_RIGHT)
        for (i in 0..3) {
            val x = if (i % 2 == 0) WIN_L else WIN_R
            Abs(x - 20, winTop[i], 52, winLen[i], Modifier.tap { m.setWindow(wp[i], if (win[i] < .25f) .5f else if (win[i] < .75f) 1f else 0f) })
            if (win[i] > .01f) Txt("${(win[i] * 100).toInt()}%", if (i % 2 == 0) x - 64 else x + 22, winTop[i] + winLen[i] / 2 - 10, ts(16f, Color.White, weight = 500, lineHeight = 20f, align = if (i % 2 == 0) TextAlign.End else TextAlign.Start), w = 52)
        }
        Abs(150, 232, 170, 40, Modifier.tap { m.sunroofOpen = !m.sunroofOpen })
        Abs(130, 40, 210, 150, Modifier.tap { m.frunkOpen = !m.frunkOpen })
        Abs(130, 600, 210, 140, Modifier.tap { m.trunkOpen = !m.trunkOpen })
        Abs(PORT.x - 40, PORT.y - 30, 60, 60, Modifier.tap { m.chargeOpen = !m.chargeOpen })
        Txt(if (c.body.frunkOpen) "Front trunk open" else "Front trunk", 0, -22, ts(16f, Color(0x99FFFFFF), lineHeight = 20f, align = TextAlign.Center), w = 470)
        Txt(if (c.body.trunkOpen) "Trunk open" else "Trunk", 0, 744, ts(16f, Color(0x99FFFFFF), lineHeight = 20f, align = TextAlign.Center), w = 470)
        Txt(if (c.body.sunroofOpen) "Roof open" else "Roof", 360, 222, ts(16f, Color(0x99FFFFFF), lineHeight = 20f), w = 120)
        // Child-lock buttons beside the rear doors, as on the car's own screen.
        ChildLockButton(-150f, 500f, c.childLock, left = true) { m.setChildLock(!c.childLock) }
        ChildLockButton(470f + 62f, 500f, c.childLock, left = false) { m.setChildLock(!c.childLock) }
    }
    Chip("Easy Entry", c.comfort.easyEntry, 78, 250) { m.setEasyEntry(!c.comfort.easyEntry) }
    Chip("Steering wheel heat", c.comfort.steeringHeat, 78, 312) { m.setSteeringHeat(!c.comfort.steeringHeat) }
    Txt("Tap a seat's icons to change heat or ventilation. Tap a window, the roof, a lid or the charge port to move it.", 1440, 440, ts(17f, Color(0x80FFFFFF), lineHeight = 24f), w = 400)
}

@Composable
private fun ChildLockButton(x: Float, y: Float, on: Boolean, left: Boolean, onClick: () -> Unit) {
    // Leader line to the rear door.
    val lineX = if (left) x + 88f else WIN_R + 22f
    val lineW = if (left) WIN_L - 22f - lineX else x - lineX
    Abs(lineX, y + 31, lineW, 2, Modifier.background(Color(0x66FFFFFF)))
    Box(Modifier.at(x, y, 88, 64).clip(RoundedCornerShape(14f.dpx)).background(if (on) css("#ffffff30") else css("#ffffff12")).press { onClick() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.at(0, 0, 88, 64)) {
            val col = if (on) Color.White else Color(0xB3FFFFFF)
            // A child figure with a small padlock.
            drawCircle(col, 6f, Offset(36f, 18f))
            drawRoundRect(col, Offset(28f, 27f), Size(16f, 20f), CornerRadius(6f))
            drawRoundRect(col, Offset(48f, 34f), Size(14f, 12f), CornerRadius(2f))
            drawArc(col, 180f, 180f, false, Offset(50f, 27f), Size(10f, 12f), style = Stroke(2.5f))
        }
    }
    Txt(if (on) "On" else "Off", x, y + 68, ts(14f, Color(0x80FFFFFF), lineHeight = 18f, align = TextAlign.Center), w = 88)
}

@Composable
private fun Chip(label: String, on: Boolean, x: Number, y: Number, onClick: () -> Unit) {
    Box(Modifier.at(x, y, 300, 52).clip(RoundedCornerShape(26f.dpx)).background(if (on) css("#ffffff30") else css("#ffffff10")).press { onClick() }, contentAlignment = Alignment.Center) {
        BasicText(label, style = ts(18f, if (on) Color.White else Color(0xB3FFFFFF), weight = if (on) 500 else 400, lineHeight = 24f), softWrap = false)
    }
}

// ------------------------------------------------------------------ drawing

private fun DrawScope.drawRoof(open: Float) {
    // The glass roof over the front seats slides rearward when opened.
    val x = 140f; val w = 190f; val y0 = 262f; val h = 170f
    val top = y0 + h * .85f * open
    val bottom = y0 + h + 30f * open
    drawRoundRect(Brush.verticalGradient(listOf(Color(0x149FC4E6), Color(0x0A9FC4E6)), startY = top, endY = bottom), Offset(x, top), Size(w, bottom - top), CornerRadius(22f))
    drawRoundRect(Color(0x30FFFFFF), Offset(x, top), Size(w, bottom - top), CornerRadius(22f), style = Stroke(1.5f))
}

private fun DrawScope.drawWindows(win: List<Float>) {
    for (i in 0..3) {
        val x = (if (i % 2 == 0) WIN_L else WIN_R) - 6f
        val g = winLen[i] * (1f - win[i])
        drawRoundRect(Color(0x55000000), Offset(x, winTop[i]), Size(12f, winLen[i]), CornerRadius(6f))
        if (g > 1f) drawRoundRect(Brush.verticalGradient(listOf(Color(0xCC9FC4E6), Color(0x889FC4E6)), startY = winTop[i], endY = winTop[i] + g), Offset(x, winTop[i]), Size(12f, g), CornerRadius(6f))
        if (win[i] > .01f) drawRoundRect(Cool, Offset(x - 2f, winTop[i] + g - 1.5f), Size(16f, 3f), CornerRadius(2f))
    }
}

private fun DrawScope.drawChargeCable(plugged: Boolean, charging: Boolean, open: Boolean, ph: Float) {
    if (open) {
        val glow = if (charging) Ok else if (plugged) Color(0xFFFFB347) else Cool
        val a = if (charging) .4f + .3f * sin(ph * 2 * PI.toFloat()) else .35f
        drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = a), Color.Transparent), PORT, 40f), 40f, PORT, blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
    }
    if (!plugged) return
    val cable = Path().apply { moveTo(PORT.x, PORT.y); cubicTo(PORT.x - 50f, PORT.y + 10f, PORT.x - 90f, PORT.y + 50f, PORT.x - 150f, PORT.y + 96f) }
    drawPath(cable, Color(0xFF111214), style = Stroke(12f, cap = StrokeCap.Round))
    drawPath(cable, Color(0xFF3B3F45), style = Stroke(7f, cap = StrokeCap.Round))
    if (charging) {
        val t = 1f - ph
        val p = Offset(PORT.x - 150f + 150f * t, PORT.y + 96f - 96f * t)
        drawCircle(Brush.radialGradient(listOf(Ok, Color.Transparent), p, 10f), 10f, p)
    }
}

// ------------------------------------------------------------------ icons

/** Three wavy lines; as many glow red as the heat level. Active lines drift upward. */
@Composable
private fun HeatIcon(x: Float, y: Float, level: Int, ph: Float, onClick: () -> Unit) {
    Box(Modifier.at(x - 8, y - 8, 50, 56).clip(RoundedCornerShape(10f.dpx)).press { onClick() })
    Canvas(Modifier.at(x, y, 34, 40)) {
        for (k in 0..2) {
            val lit = k < level
            val col = if (lit) Warm else Color(0xE6FFFFFF)
            val drift = if (lit) ph * 10f else 0f
            val alpha = if (lit) .55f + .45f * sin((ph + k * .2f) * 2 * PI.toFloat()) else 1f
            val path = Path().apply {
                val cx = 5f + k * 12f
                moveTo(cx, 36f - drift % 10f * 0f)
                cubicTo(cx - 5f, 28f, cx + 5f, 20f, cx, 12f)
                cubicTo(cx - 3f, 7f, cx + 3f, 3f, cx, 0f - 0f)
            }
            translate(0f, -drift * .35f) { drawPath(path, col.copy(alpha = alpha), style = Stroke(3.4f, cap = StrokeCap.Round)) }
        }
    }
}

@Composable
private fun VentIcon(x: Float, y: Float, level: Int, onClick: () -> Unit) {
    Box(Modifier.at(x - 8, y - 8, 50, 56).clip(RoundedCornerShape(10f.dpx)).press { onClick() })
    Canvas(Modifier.at(x, y, 34, 40)) {
        for (k in 0..2) {
            val lit = k < level
            val col = if (lit) Cool else Color(0xE6FFFFFF)
            val p = Path().apply { moveTo(4f + k * 12f, 30f); lineTo(4f + k * 12f, 6f); moveTo(0f + k * 12f, 12f); lineTo(4f + k * 12f, 6f); lineTo(8f + k * 12f, 12f) }
            drawPath(p, col, style = Stroke(3f, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun BeltIcon(x: Float, y: Float, fastened: Boolean, ph: Float, onClick: () -> Unit) {
    val col = if (fastened) Ok else Bad.copy(alpha = .55f + .45f * sin(ph * 2 * PI.toFloat()))
    Box(Modifier.at(x - 6, y - 6, 40, 40).press { onClick() })
    Canvas(Modifier.at(x, y, 28, 28)) {
        drawCircle(col.copy(alpha = .22f), 14f)
        drawLine(col, Offset(7f, 5f), Offset(21f, 23f), 3.4f, StrokeCap.Round)
        drawRoundRect(col, Offset(15f, 15f), Size(9f, 7f), CornerRadius(2f))
    }
}
