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

// Points on the rendered cabin (470 × 756 box): seat cushions, door edges, charge port. One layout per car.
internal class CabLayout(
    /** Cabin renders by frame bits (frunk 4, trunk 2, port 1); a car's frame is `bits and mask`. */
    val frames: IntArray, val mask: Int,
    val seatX: FloatArray, val seatY: FloatArray,
    val doorL: Float, val doorR: Float, val port: Offset,
) {
    val rearDoorY = seatY[2] + 10f
    val glassL = doorL + 10f
    val glassR = doorR - 9f
    private val k = (seatY[2] - seatY[0]) / 108f
    val glassTop = floatArrayOf(seatY[0] - 56f * k, seatY[0] - 56f * k, seatY[2] - 48f * k, seatY[2] - 48f * k)
    val glassLen = floatArrayOf(104f * k, 104f * k, 90f * k, 90f * k)
    val roofX = doorL + 38f
    val roofW = doorR - doorL - 76f
    val roofTop = seatY[0] - 88f
    fun frame(bits: Int) = frames[(bits and mask).let { b -> if (frames.size == 8) b else if ((b and 2) != 0) 1 else 0 }]

    companion object {
        private fun seats(fl: Float, fr: Float, fy: Float, ry: Float) = floatArrayOf(fl, fr, fl, (fl + fr) / 2f, fr) to floatArrayOf(fy, fy, ry, ry, ry)
        private fun car(t0: Int, t2: Int, fl: Float, fr: Float, fy: Float, ry: Float, dl: Float, dr: Float, port: Offset) =
            seats(fl, fr, fy, ry).let { (x, y) -> CabLayout(intArrayOf(t0, t2), 2, x, y, dl, dr, port) }
        val EV = CabLayout(cabFrames, 7, floatArrayOf(182f, 290f, 180f, 236f, 292f), floatArrayOf(344f, 344f, 452f, 452f, 452f), 114f, 356f, Offset(100f, 592f))
        private val cars = mapOf(
            "gms-gt-pet" to car(com.gemai.demoui.R.drawable.veh_gt_pet_cab_0, com.gemai.demoui.R.drawable.veh_gt_pet_cab_2, 188f, 279f, 361f, 472f, 134f, 333f, Offset(120f, 560f)),
            "gms-ht-pet" to car(com.gemai.demoui.R.drawable.veh_ht_pet_cab_0, com.gemai.demoui.R.drawable.veh_ht_pet_cab_2, 184f, 282f, 388f, 503f, 124f, 346f, Offset(110f, 590f)),
            "gms-se-pet" to car(com.gemai.demoui.R.drawable.veh_se_pet_cab_0, com.gemai.demoui.R.drawable.veh_se_pet_cab_2, 191f, 277f, 358f, 476f, 130f, 333f, Offset(118f, 570f)),
            "gms-sv-ev" to car(com.gemai.demoui.R.drawable.veh_sv_ev_cab_0, com.gemai.demoui.R.drawable.veh_sv_ev_cab_2, 181f, 276f, 381f, 493f, 127f, 336f, Offset(117f, 250f)),
            "gms-sv-hev" to car(com.gemai.demoui.R.drawable.veh_sv_hev_cab_0, com.gemai.demoui.R.drawable.veh_sv_hev_cab_2, 185f, 280f, 385f, 505f, 134f, 336f, Offset(124f, 590f)),
        )
        fun of(vehicleId: String) = cars[vehicleId] ?: EV
    }
}

private val Ok = Color(0xFF5AD67D)
private val Amber = Color(0xFFFFB347)
private val Glass = Color(0xFFBFD9F2)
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
    val L = CabLayout.of(m.vehicleId)
    val seatX = L.seatX; val seatY = L.seatY
    val heat = listOf(c.comfort.heatDriver, c.comfort.heatPassenger) + c.comfort.heatRear
    val frame = (if (c.body.frunkOpen) 4 else 0) or (if (c.body.trunkOpen) 2 else 0) or (if (c.body.chargePortOpen) 1 else 0)
    val roof by animateFloatAsState(if (c.body.sunroofOpen) 1f else 0f, tween(900, easing = EaseOut), label = "roof")
    val win = listOf(c.windows.fl, c.windows.fr, c.windows.rl, c.windows.rr).mapIndexed { i, v -> animateFloatAsState(v, tween(700, easing = EaseOut), label = "w$i").value }
    val mood by animateFloatAsState(if (c.mood.on) 1f else 0f, tween(600), label = "mood")
    val moodCol by animateColorAsState(Color(0xFF000000.toInt() or (c.mood.rgb and 0xFFFFFF)), tween(600), label = "moodc")
    // Fade and settle in when the view opens.
    val enter = remember { androidx.compose.animation.core.Animatable(if (m.system.fixed) 1f else 0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(520, easing = EaseOut)) }

    Box(Modifier.fillMaxSize().graphicsLayer { alpha = enter.value; val s = .96f + .04f * enter.value; scaleX = s; scaleY = s }) {
        // The render is drawn larger than its box; a layer scale keeps taps lined up with the picture.
        Abs(725, 300, 470, 756, Modifier.graphicsLayer { scaleX = 1.2f; scaleY = 1.2f; translationY = -34f.dpx.toPx() }) {
            androidx.compose.animation.Crossfade(L.frame(frame), animationSpec = tween(600, easing = EaseOut), label = "cab") { k -> Img(k, 0, 0, 470, 756) }
            // Light, glass and cable over the render, under the controls.
            Canvas(Modifier.at(0, 0, 470, 756)) {
                if (mood > 0f) drawMood(L, moodCol, mood)
                if (m.has("sunroof")) drawRoof(L, roof)
                drawGlass(L, win)
                if (m.has("charge_port")) drawChargePort(L, c.body.chargePortOpen, c.energy.plugged, c.energy.charging, ph)
            }
            // Window position, on the glass while it is down.
            for (i in 0..3) if (win[i] > .02f) {
                val x = if (i % 2 == 0) L.glassL else L.glassR
                val gy = L.glassTop[i] + L.glassLen[i] * (1f - win[i])
                Box(Modifier.at(x - 24f, gy - 11f, 48, 22).clip(RoundedCornerShape(11f.dpx)).background(Color(0xCC1A1C20)), contentAlignment = Alignment.Center) {
                    BasicText("${(win[i] * 100).toInt()}%", style = ts(13f, Color.White, weight = 500, lineHeight = 16f), softWrap = false)
                }
            }
            // Seat controls, sitting on the cushions.
            for (i in 0..4) {
                val front = i < 2
                if (m.has(if (front) "seat_heat_front_levels" else "seat_heat_rear_levels"))
                    HeatIcon(seatX[i] - (if (front) 40f else 17f), seatY[i] - 20f, heat[i]) { val n = (heat[i] + 1) % 4; if (front) m.setSeatHeat0(i, n) else m.setRearHeat(i - 2, n) }
                if (front && m.has("seat_vent_front_levels")) {
                    val v = if (i == 0) c.comfort.ventDriver else c.comfort.ventPassenger
                    VentIcon(seatX[i] + 6f, seatY[i] - 20f, v) { m.setSeatVent0(i, (v + 1) % 4) }
                }
                if (c.comfort.occupied[i]) BeltIcon(seatX[i] - 12f, seatY[i] + 30f, c.comfort.belted[i], ph) { m.toggleBelt(i) }
            }
            // Tap zones: windows cycle closed → half → open; lids and port toggle.
            val wp = listOf(WindowPos.FRONT_LEFT, WindowPos.FRONT_RIGHT, WindowPos.REAR_LEFT, WindowPos.REAR_RIGHT)
            val win = listOf(c.windows.fl, c.windows.fr, c.windows.rl, c.windows.rr)
            for (i in 0..3) {
                val x = if (i % 2 == 0) L.doorL - 30f else L.doorR - 14f
                val y = if (i < 2) seatY[0] - 44f else seatY[2] - 32f
                Abs(x, y, 44, 100, Modifier.tap { m.setWindow(wp[i], if (win[i] < .25f) .5f else if (win[i] < .75f) 1f else 0f) })
            }
            if (m.has("sunroof")) Abs(L.roofX, L.roofTop - 6f, L.roofW, 40, Modifier.tap { m.sunroofOpen = !m.sunroofOpen })
            if (m.has("frunk")) Abs(140, 90, 190, 150, Modifier.tap { m.frunkOpen = !m.frunkOpen })
            if (m.has("trunk")) Abs(140, seatY[2] + 108f, 190, 140, Modifier.tap { m.trunkOpen = !m.trunkOpen })
            if (m.has("charge_port")) Abs(L.port.x - 30, L.port.y - 30, 60, 60, Modifier.tap { m.chargeOpen = !m.chargeOpen })
            // Child-lock buttons beside the rear doors, joined to them by a hairline.
            ChildLockButton(L, -170f, L.rearDoorY - 34f, c.childLock, left = true) { m.setChildLock(!c.childLock) }
            ChildLockButton(L, 470f + 82f, L.rearDoorY - 34f, c.childLock, left = false) { m.setChildLock(!c.childLock) }
        }
        Chip("Easy Entry", c.comfort.easyEntry, 78, 250) { m.setEasyEntry(!c.comfort.easyEntry) }
        if (m.has("steering_heat")) Chip("Steering wheel heat", c.comfort.steeringHeat, 78, 312) { m.setSteeringHeat(!c.comfort.steeringHeat) }
    }
}

@Composable
private fun ChildLockButton(L: CabLayout, x: Float, y: Float, on: Boolean, left: Boolean, onClick: () -> Unit) {
    val tint by animateColorAsState(if (on) Color.White else Color(0x99FFFFFF), tween(300), label = "cl")
    val bg by animateColorAsState(if (on) Color(0x2EFFFFFF) else Color(0x14FFFFFF), tween(300), label = "clb")
    // Hairline from the button to the rear door, ending in a small dot on the door.
    val bx0 = if (left) x + 88f else L.doorR
    val bx1 = if (left) L.doorL else x
    Canvas(Modifier.at(minOf(bx0, bx1) - 4f, y + 30f, kotlin.math.abs(bx1 - bx0) + 8f, 8f)) {
        val a = if (left) 4f else size.width - 4f
        val b = if (left) size.width - 4f else 4f
        drawLine(Color(0x59FFFFFF), Offset(a, 4f), Offset(b + (if (left) -9f else 9f), 4f), 1.2f)
    }
    // A small padlock on the rear door itself: shackle closed when locked.
    val doorX = if (left) L.doorL else L.doorR
    Canvas(Modifier.at(doorX - 9f, y + 21f, 18, 22)) {
        drawRoundRect(Color(0xE61A1C20), Offset(1f, 8f), Size(16f, 13f), CornerRadius(3.5f))
        drawRoundRect(tint, Offset(1f, 8f), Size(16f, 13f), CornerRadius(3.5f), style = Stroke(1.6f))
        val lift = if (on) 0f else 3.5f
        drawArc(tint, 180f, if (on) 180f else 150f, false, Offset(4.5f, 1f - lift), Size(9f, 13f), style = Stroke(1.6f, cap = StrokeCap.Round))
        drawCircle(tint, 1.6f, Offset(9f, 14.5f))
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

/** A thin belt mark on every occupied seat: quiet white when buckled, pulsing red when not. Tap to toggle. */
@Composable
private fun BeltIcon(x: Float, y: Float, fastened: Boolean, ph: Float, onClick: () -> Unit) {
    val base by animateColorAsState(if (fastened) Color(0x8C3A3E44) else Bad, tween(300), label = "belt")
    val a = if (fastened) 1f else .6f + .4f * sin(ph * 2 * PI.toFloat())
    Box(Modifier.at(x - 8, y - 8, 40, 40).press { onClick() })
    Canvas(Modifier.at(x, y, 24, 24)) {
        val col = base.copy(alpha = base.alpha * a)
        drawCircle(col, 11f, style = Stroke(1.6f))
        drawLine(col, Offset(7f, 5.5f), Offset(16.5f, 17.5f), 2f, StrokeCap.Round)
        drawRoundRect(col, Offset(13f, 14f), Size(6f, 5f), CornerRadius(1.5f))
    }
}

// ------------------------------------------------------------------ drawing

/** Ambient light: thin soft lines along the dash and the door trims in the mood colour. */
private fun DrawScope.drawMood(L: CabLayout, col: Color, k: Float) {
    val y0 = L.seatY[0] - 50f; val y1 = L.seatY[2] + 40f; val xl = L.doorL + 26f; val xr = L.doorR - 25f
    val lines = listOf(Offset(xl + 12f, y0) to Offset(xr - 13f, y0), Offset(xl, y0 + 6f) to Offset(xl, y1), Offset(xr, y0 + 6f) to Offset(xr, y1))
    for ((a, b) in lines) {
        drawLine(col.copy(alpha = .10f * k), a, b, 12f, StrokeCap.Round)
        drawLine(col.copy(alpha = .18f * k), a, b, 5f, StrokeCap.Round)
        drawLine(col.copy(alpha = .75f * k), a, b, 1.2f, StrokeCap.Round)
    }
}

/** The glass roof panel over the front seats; it slides rearward as it opens. */
private fun DrawScope.drawRoof(L: CabLayout, open: Float) {
    val x = L.roofX; val w = L.roofW; val h = 86f
    val top = L.roofTop + h * open
    drawRoundRect(Brush.verticalGradient(listOf(Glass.copy(alpha = .16f), Glass.copy(alpha = .06f)), startY = top, endY = top + h), Offset(x, top), Size(w, h), CornerRadius(14f))
    drawRoundRect(Color(0x40FFFFFF), Offset(x, top), Size(w, h), CornerRadius(14f), style = Stroke(1.2f))
    // A faint diagonal sheen.
    drawLine(Color(0x1FFFFFFF), Offset(x + 20f, top + h - 8f), Offset(x + 70f, top + 8f), 10f, StrokeCap.Round)
    if (open > .01f) drawRoundRect(Color(0x26FFFFFF), Offset(x + 6f, L.roofTop), Size(w - 12f, 2f), CornerRadius(1f))
}

/** Each side window as a thin strip of glass on the door; the glass shortens as the window goes down. */
private fun DrawScope.drawGlass(L: CabLayout, win: List<Float>) {
    val glassTop = L.glassTop; val glassLen = L.glassLen
    for (i in 0..3) {
        val x = (if (i % 2 == 0) L.glassL else L.glassR) - 2.5f
        drawRoundRect(Color(0x33000000), Offset(x, glassTop[i]), Size(5f, glassLen[i]), CornerRadius(2.5f))
        val g = glassLen[i] * (1f - win[i])
        if (g > 1f) drawRoundRect(Brush.verticalGradient(listOf(Glass.copy(alpha = .85f), Glass.copy(alpha = .55f)), startY = glassTop[i], endY = glassTop[i] + g), Offset(x, glassTop[i]), Size(5f, g), CornerRadius(2.5f))
    }
}

/** A soft glow at the open port (green while charging, amber when plugged in) and the charging cable. */
private fun DrawScope.drawChargePort(L: CabLayout, open: Boolean, plugged: Boolean, charging: Boolean, ph: Float) {
    val PORT = L.port
    if (open || plugged) {
        val glow = if (charging) Ok else if (plugged) Amber else Glass
        val a = if (charging) .38f + .22f * sin(ph * 2 * PI.toFloat()) else .3f
        drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = a), Color.Transparent), PORT, 34f), 34f, PORT, blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
    }
    if (!plugged) return
    val end = Offset(PORT.x - 130f, PORT.y + 120f)
    val cable = Path().apply { moveTo(PORT.x - 6f, PORT.y + 2f); cubicTo(PORT.x - 60f, PORT.y + 4f, PORT.x - 70f, PORT.y + 70f, end.x, end.y) }
    drawPath(cable, Color(0xFF0E0F11), style = Stroke(9f, cap = StrokeCap.Round))
    drawPath(cable, Color(0xFF3A3E44), style = Stroke(5f, cap = StrokeCap.Round))
    drawPath(cable, Color(0x40FFFFFF), style = Stroke(1.2f, cap = StrokeCap.Round))
    // Connector head.
    drawRoundRect(Color(0xFF2A2D32), Offset(PORT.x - 16f, PORT.y - 6f), Size(16f, 12f), CornerRadius(4f))
    drawRoundRect(Color(0x55FFFFFF), Offset(PORT.x - 16f, PORT.y - 6f), Size(16f, 12f), CornerRadius(4f), style = Stroke(1f))
    if (charging) {
        // Energy moving along the cable toward the car.
        val t = 1f - ph
        val pt = cubic(Offset(PORT.x - 6f, PORT.y + 2f), Offset(PORT.x - 60f, PORT.y + 4f), Offset(PORT.x - 70f, PORT.y + 70f), end, t)
        drawCircle(Brush.radialGradient(listOf(Ok.copy(alpha = .9f), Color.Transparent), pt, 9f), 9f, pt)
    }
}

private fun cubic(a: Offset, b: Offset, c: Offset, d: Offset, t: Float): Offset {
    val u = 1f - t
    return a * (u * u * u) + b * (3 * u * u * t) + c * (3 * u * t * t) + d * (t * t * t)
}
