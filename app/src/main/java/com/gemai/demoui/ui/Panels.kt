package com.gemai.demoui.ui

import kotlin.math.roundToInt
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.res.imageResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gemai.demoui.R
import com.gemai.demoui.model.Cockpit
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------- shared

private val panelShape = RoundedCornerShape(topStart = 24f.dpx, topEnd = 24f.dpx)

/** `transform:translate3d(0,100%,0)` ↔ 0 over --duration-normal (200 ms ease-out). */
@Composable
internal fun drawerProgress(open: Boolean): Float {
    val t by animateFloatAsState(if (open) 1f else 0f, tween(200, easing = EaseOut), label = "drawer")
    return t
}

/** The CSS `border-top:1px` of a drawer with 24 px top radii (tapers to nothing round the corners). */
private fun DrawScope.topBorder(color: Color) {
    val w = size.width
    val r = 24f
    val p = Path().apply {
        moveTo(0f, r); arcTo(androidx.compose.ui.geometry.Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false)
        lineTo(w - r, 0f); arcTo(androidx.compose.ui.geometry.Rect(w - 2 * r, 0f, w, 2 * r), 270f, 90f, false)
    }
    translate(0f, .5f) { drawPath(p, color, style = Stroke(1f)) }
}

private val pathCache = HashMap<String, Path>()
internal fun svg(d: String) = pathCache.getOrPut(d) { PathParser().parsePathString(d).toPath() }

/** A 24-unit SVG path stroked into a [size] px box (round caps and joins). */
private fun DrawScope.glyph(d: String, size: Float, color: Color, width: Float, at: Offset = Offset.Zero, rotation: Float = 0f) {
    translate(at.x, at.y) {
        rotate(rotation, Offset(size / 2, size / 2)) {
            scale(size / 24f, size / 24f, Offset.Zero) {
                drawPath(svg(d), color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** Outside clicks close the drawer without reaching what is behind, except for the dock shortcuts listed in [holes]. */
@Composable
fun PanelDismiss(m: Cockpit) {
    val climate = m.climateOpen
    val seat = m.seatOpen
    if (!climate && !seat) return
    val close = { if (climate) m.climateOpen = false else m.seatOpen = false }
    // data-dock-control: vehicle, driverSeat, driverTemperature, passengerTemperature, passengerSeat (+ fan for seats).
    val holes = buildList {
        add(84f to 132f); add(528f to 576f); add(656f to 884f); add(1034f to 1262f); add(1342f to 1390f)
        if (seat) add(909f to 1009f)
    }.sortedBy { it.first }
    Abs(0, 0, 1920, 210, Modifier.tap(close))
    var from = 0f
    for ((a, b) in holes) {
        if (a > from) Abs(from, 1080, a - from, 120, Modifier.tap(close))
        from = b
    }
    Abs(from, 1080, 1920 - from, 120, Modifier.tap(close))
}

// ---------------------------------------------------------------- ClimatePanel.tsx

private fun tempLabel(v: Float) = if (v % 1f == 0f) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)

@Composable
fun ClimatePanel(m: Cockpit) {
    val t = drawerProgress(m.climateOpen)
    if (t <= 0f) return
    Box(Modifier.at(0, 0, 1920, 1080).clip(RoundedCornerShape(0))) {
        Box(Modifier.at(0, 0, 1920, 1080).graphicsLayer { translationY = 870f * (1f - t) }) {
            Box(Modifier.at(0, 210, 1920, 870).clip(panelShape).background(css("#08090b")).drawBehind { topBorder(css("#ffffff12")) })
            // .climate-cabin: radial wash + the cabin render (fan level, A/C tint, power).
            val variant = when {
                !m.climatePowered -> R.drawable.cabin_off
                m.acOn -> listOf(R.drawable.cabin_c1, R.drawable.cabin_c2, R.drawable.cabin_c3)[(m.fanLevel - 1).coerceIn(0, 2)]
                else -> listOf(R.drawable.cabin_h1, R.drawable.cabin_h2, R.drawable.cabin_h3)[(m.fanLevel - 1).coerceIn(0, 2)]
            }
            Crossfade(variant, Modifier.at(0, 305, 1920, 520), animationSpec = tween(300), label = "cabin") { res ->
                Img(res, 0, 0, 1920, 520)
            }
            MoodGlow(m)
            ClimateHeader(m)
            for (side in 0..1) Vent(m, side)
            for (side in 0..1) ClimateZone(m, side)
            ClimateLevels(m)
            ClimateOptions(m)
            MoodLight(m)
        }
    }
}

@Composable
private fun ClimateHeader(m: Cockpit) {
    Txt("Climate", 70, 246.2, ts(28f, weight = 500, lineHeight = 33.6f, tabular = true))
    Txt("Front", 209.1, 250.6, ts(19f, css("#dddfe4"), 500, 22.8f, tabular = true))
    Abs(209.1, 281.4, 47.1, 2, Modifier.background(css("#d7dce2")))
    val small = ts(17f, css("#7e8590"), lineHeight = 20.4f, tabular = true)
    val b = ts(20f, css("#b3b9c1"), lineHeight = 24f, tabular = true)
    Txt("Inside", 1481, 252.8, small)
    Txt("24°", 1541, 251, b)
    Abs(1598.1, 255, 1, 16, Modifier.background(css("#ffffff20")))
    Txt("Outside", 1621.1, 252.8, small)
    Txt("17°", 1694.9, 251, b)
    Abs(1782, 237, 68, 52, Modifier.clip(RoundedCornerShape(10f.dpx)).press(pressed = .94f) { m.climateOpen = false }) {
        Canvas(Modifier.at(20, 12, 28, 28)) { glyph("m5 8 7 7 7-7", 28f, css("#a4aab4"), 1.6f) }
    }
}

/** .climate-vent: drag to aim the airflow; the focus ring shows while held. */
@Composable
private fun Vent(m: Cockpit, side: Int) {
    var held by remember { mutableStateOf(false) }
    val x = if (side == 0) 288f else 1152f
    val ring by animateFloatAsState(if (held) .85f else 0f, tween(200), label = "vent")
    Abs(x, 487, 480, 249.6, Modifier.pointerInput(m.climatePowered) {
        if (!m.climatePowered) return@pointerInput
        fun aim(o: Offset) {
            m.ventX[side] = (o.x / size.width * 2 - 1).coerceIn(-1f, 1f)
            m.ventY[side] = (1 - o.y / size.height * 2).coerceIn(-1f, 1f)
        }
        awaitEachGesture {
            val down = awaitFirstDown(); held = true; aim(down.position); down.consume()
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) break
                aim(c.position); c.consume()
            }
            held = false
        }
    }) {
        if (ring > 0f) Canvas(Modifier.at(0, 0, 480, 249.6).graphicsLayer { alpha = ring }) {
            val c = Offset(size.width * (.5f + m.ventX[side] * .25f), size.height * (.5f - m.ventY[side] * .25f))
            drawCircle(css("#cedbe71a"), 33f, c)
            drawCircle(css("#d3e4f188"), 23.5f, c, style = Stroke(1f))
            drawCircle(css("#d6e3ed"), 2f, c)
        }
    }
}

@Composable
private fun ClimateZone(m: Cockpit, side: Int) {
    val x = if (side == 0) 245f else 1325f
    val value = if (side == 0) m.driverTemp else m.passengerTemp
    val set: (Float) -> Unit = { if (side == 0) m.driverTemp = it else m.passengerTemp = it }
    val sign = ts(28f, css("#abb5c1"), 300, 33.6f, align = TextAlign.Center, tabular = true)
    Abs(x, 871, 60, 60, Modifier.press(value > 15f, .94f, .25f) { set((value - .5f).coerceAtLeast(15f)) }.clip(CircleShape).background(css("#14171c"))) {
        Txt("−", 0, 13.2, sign, w = 60)
    }
    Abs(x + 290, 871, 60, 60, Modifier.press(value < 28f, .94f, .25f) { set((value + .5f).coerceAtMost(28f)) }.clip(CircleShape).background(css("#14171c"))) {
        Txt("＋", 0, 13.2, sign, w = 60)
    }
    // <output>20<sup>°</sup></output>: 62/300, line-height 1.1, centred in 162 px.
    Row(Modifier.at(x + 94, 866.9, 162, 68.2), horizontalArrangement = Arrangement.Center) {
        val big = ts(62f, css("#edf0f3"), 300, 68.2f, spacing = -2f)
        BasicText(tempLabel(value), Modifier.cssShift(big), style = big, softWrap = false)
        Spacer(Modifier.width(4.dp))
        BasicText("°", Modifier.graphicsLayer { translationY = 19.3f }, style = ts(29f, css("#a1acb9"), 300, 29f * INTER_CONTENT, spacing = -2f), softWrap = false)
    }
}

@Composable
private fun ClimateLevels(m: Cockpit) {
    Abs(730, 866.5, 460, 69, Modifier.clip(RoundedCornerShape(18f.dpx)).background(css("#11151a")).border(1.dp, css("#ffffff09"), RoundedCornerShape(18f.dpx)))
    listOf("LOW", "MED", "HIGH").forEachIndexed { i, label ->
        val on = m.climatePowered && m.fanLevel == i + 1
        val fg = if (on) css("#202830") else css("#85909e")
        val shape = RoundedCornerShape(13f.dpx)
        Abs(736 + i * 151.333f, 872.5, 145.333, 57, Modifier.press(pressed = .94f) { m.fanLevel = i + 1; m.climatePowered = true }
            .then(if (on) Modifier.boxShadow(shape, css("#0003"), dy = 2f, blur = 7f) else Modifier)
            .clip(shape).then(if (on) Modifier.background(css("#c2cbd5")).boxShadow(shape, css("#fff4"), dy = 1f, inset = true) else Modifier)) {
            Row(Modifier.at(0, 0, 145.333, 57), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.at(0, 0, 15, 18)) {
                    for (bar in 0..2) {
                        val h = listOf(8f, 13f, 18f)[bar]
                        drawRoundRect(fg, Offset(bar * 6f, 18f - h), Size(3f, h), CornerRadius(2f), alpha = if (bar <= i) .85f else .2f)
                    }
                }
                Spacer(Modifier.width(13.dp))
                BasicText(label, style = ts(20f, fg, lineHeight = 24f, tabular = true), softWrap = false)
            }
        }
    }
}

@Composable
private fun ClimateOptions(m: Cockpit) {
    val options = listOf(
        Triple("Climate", m.climatePowered) { m.climatePowered = !m.climatePowered },
        Triple("A/C", m.acOn) { m.acOn = !m.acOn },
        Triple("Recirculate", m.recirculate) { m.recirculate = !m.recirculate },
    )
    options.forEachIndexed { i, (label, on, click) ->
        val bar by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "opt")
        Abs(736 + i * 151.333f, 987, 145.333, 56, Modifier.press(pressed = .94f, onClick = click)) {
            Txt(label, 0, 8, ts(20f, if (on) css("#cad5df") else css("#687482"), lineHeight = 24f, align = TextAlign.Center, tabular = true), w = 145.333)
            Abs(61.667, 49, 22, 2, Modifier.graphicsLayer { alpha = bar }.clip(RoundedCornerShape(2f.dpx)).background(css("#a6bdcf")))
        }
    }
}

// ---------------------------------------------------------------- SeatPanel.tsx

private val POSITION_LIMIT = -1f..1f
private val RECLINE_LIMIT = -.16f..0.48f
private val HEIGHT_LIMIT = -1f..1f

/** Screen anchors the seat scene projects for the default poses (from the prototype at 1920×1200). */
private class SeatAnchors(
    val hinge: Offset, val radius: Float, val angle: Float,
    val railX: Float, val guideTop: Float, val frontX: Float, val frontY: Float,
    val positionHit: FloatArray, val reclineHit: FloatArray,
    /** Rail for the seat's up/down travel, at the outer edge beside the side view. */
    val heightX: Float = 0f, val heightTop: Float = 520f,
)

private val seatAnchors = listOf(
    SeatAnchors(Offset(276.45f, 749.35f), 318.43f, -18.31f, 933.9f, 677.6f, 744.6f, 791.6f,
        floatArrayOf(629.4f, 409.5f, 295.8f, 477.4f), floatArrayOf(142.2f, 474.9f, 261f, 281.2f), heightX = 58f),
    SeatAnchors(Offset(1643.55f, 749.35f), 318.43f, 18.31f, 1003.5f, 687.5f, 1165f, 801.5f,
        floatArrayOf(994.8f, 409.5f, 295.8f, 477.4f), floatArrayOf(1516.8f, 474.9f, 261f, 281.2f), heightX = 1862f),
)

/** A point of the 200-unit orbit SVG, rotated about the hinge like `.seat-back-orbit`. */
private fun SeatAnchors.orbit(u: Float, v: Float): Offset {
    val k = radius / 100f
    val x = (u - 100f) * k
    val y = (v - 100f) * k
    val a = Math.toRadians(angle.toDouble())
    return hinge + Offset((x * cos(a) - y * sin(a)).toFloat(), (x * sin(a) + y * cos(a)).toFloat())
}

private const val ARROW = "m7 14 5-5 5 5"
private const val UP = 0f
private const val DOWN = 180f
private const val LEFT = -90f
private const val RIGHT = 90f

private class SeatUi {
    var active by mutableStateOf<Pair<Int, String>?>(null)
    var motion by mutableStateOf<Pair<Int, String>?>(null)
    var flashJob: Job? = null
}

private val seatLeft = arrayOf(arrayOf(intArrayOf(R.drawable.seat_l_0_0_0, R.drawable.seat_l_0_0_1, R.drawable.seat_l_0_0_2, R.drawable.seat_l_0_0_3, R.drawable.seat_l_0_0_4), intArrayOf(R.drawable.seat_l_0_1_0, R.drawable.seat_l_0_1_1, R.drawable.seat_l_0_1_2, R.drawable.seat_l_0_1_3, R.drawable.seat_l_0_1_4), intArrayOf(R.drawable.seat_l_0_2_0, R.drawable.seat_l_0_2_1, R.drawable.seat_l_0_2_2, R.drawable.seat_l_0_2_3, R.drawable.seat_l_0_2_4), intArrayOf(R.drawable.seat_l_0_3_0, R.drawable.seat_l_0_3_1, R.drawable.seat_l_0_3_2, R.drawable.seat_l_0_3_3, R.drawable.seat_l_0_3_4), intArrayOf(R.drawable.seat_l_0_4_0, R.drawable.seat_l_0_4_1, R.drawable.seat_l_0_4_2, R.drawable.seat_l_0_4_3, R.drawable.seat_l_0_4_4), intArrayOf(R.drawable.seat_l_0_5_0, R.drawable.seat_l_0_5_1, R.drawable.seat_l_0_5_2, R.drawable.seat_l_0_5_3, R.drawable.seat_l_0_5_4), intArrayOf(R.drawable.seat_l_0_6_0, R.drawable.seat_l_0_6_1, R.drawable.seat_l_0_6_2, R.drawable.seat_l_0_6_3, R.drawable.seat_l_0_6_4)), arrayOf(intArrayOf(R.drawable.seat_l_1_0_0, R.drawable.seat_l_1_0_1, R.drawable.seat_l_1_0_2, R.drawable.seat_l_1_0_3, R.drawable.seat_l_1_0_4), intArrayOf(R.drawable.seat_l_1_1_0, R.drawable.seat_l_1_1_1, R.drawable.seat_l_1_1_2, R.drawable.seat_l_1_1_3, R.drawable.seat_l_1_1_4), intArrayOf(R.drawable.seat_l_1_2_0, R.drawable.seat_l_1_2_1, R.drawable.seat_l_1_2_2, R.drawable.seat_l_1_2_3, R.drawable.seat_l_1_2_4), intArrayOf(R.drawable.seat_l_1_3_0, R.drawable.seat_l_1_3_1, R.drawable.seat_l_1_3_2, R.drawable.seat_l_1_3_3, R.drawable.seat_l_1_3_4), intArrayOf(R.drawable.seat_l_1_4_0, R.drawable.seat_l_1_4_1, R.drawable.seat_l_1_4_2, R.drawable.seat_l_1_4_3, R.drawable.seat_l_1_4_4), intArrayOf(R.drawable.seat_l_1_5_0, R.drawable.seat_l_1_5_1, R.drawable.seat_l_1_5_2, R.drawable.seat_l_1_5_3, R.drawable.seat_l_1_5_4), intArrayOf(R.drawable.seat_l_1_6_0, R.drawable.seat_l_1_6_1, R.drawable.seat_l_1_6_2, R.drawable.seat_l_1_6_3, R.drawable.seat_l_1_6_4)), arrayOf(intArrayOf(R.drawable.seat_l_2_0_0, R.drawable.seat_l_2_0_1, R.drawable.seat_l_2_0_2, R.drawable.seat_l_2_0_3, R.drawable.seat_l_2_0_4), intArrayOf(R.drawable.seat_l_2_1_0, R.drawable.seat_l_2_1_1, R.drawable.seat_l_2_1_2, R.drawable.seat_l_2_1_3, R.drawable.seat_l_2_1_4), intArrayOf(R.drawable.seat_l_2_2_0, R.drawable.seat_l_2_2_1, R.drawable.seat_l_2_2_2, R.drawable.seat_l_2_2_3, R.drawable.seat_l_2_2_4), intArrayOf(R.drawable.seat_l_2_3_0, R.drawable.seat_l_2_3_1, R.drawable.seat_l_2_3_2, R.drawable.seat_l_2_3_3, R.drawable.seat_l_2_3_4), intArrayOf(R.drawable.seat_l_2_4_0, R.drawable.seat_l_2_4_1, R.drawable.seat_l_2_4_2, R.drawable.seat_l_2_4_3, R.drawable.seat_l_2_4_4), intArrayOf(R.drawable.seat_l_2_5_0, R.drawable.seat_l_2_5_1, R.drawable.seat_l_2_5_2, R.drawable.seat_l_2_5_3, R.drawable.seat_l_2_5_4), intArrayOf(R.drawable.seat_l_2_6_0, R.drawable.seat_l_2_6_1, R.drawable.seat_l_2_6_2, R.drawable.seat_l_2_6_3, R.drawable.seat_l_2_6_4)), arrayOf(intArrayOf(R.drawable.seat_l_3_0_0, R.drawable.seat_l_3_0_1, R.drawable.seat_l_3_0_2, R.drawable.seat_l_3_0_3, R.drawable.seat_l_3_0_4), intArrayOf(R.drawable.seat_l_3_1_0, R.drawable.seat_l_3_1_1, R.drawable.seat_l_3_1_2, R.drawable.seat_l_3_1_3, R.drawable.seat_l_3_1_4), intArrayOf(R.drawable.seat_l_3_2_0, R.drawable.seat_l_3_2_1, R.drawable.seat_l_3_2_2, R.drawable.seat_l_3_2_3, R.drawable.seat_l_3_2_4), intArrayOf(R.drawable.seat_l_3_3_0, R.drawable.seat_l_3_3_1, R.drawable.seat_l_3_3_2, R.drawable.seat_l_3_3_3, R.drawable.seat_l_3_3_4), intArrayOf(R.drawable.seat_l_3_4_0, R.drawable.seat_l_3_4_1, R.drawable.seat_l_3_4_2, R.drawable.seat_l_3_4_3, R.drawable.seat_l_3_4_4), intArrayOf(R.drawable.seat_l_3_5_0, R.drawable.seat_l_3_5_1, R.drawable.seat_l_3_5_2, R.drawable.seat_l_3_5_3, R.drawable.seat_l_3_5_4), intArrayOf(R.drawable.seat_l_3_6_0, R.drawable.seat_l_3_6_1, R.drawable.seat_l_3_6_2, R.drawable.seat_l_3_6_3, R.drawable.seat_l_3_6_4)), arrayOf(intArrayOf(R.drawable.seat_l_4_0_0, R.drawable.seat_l_4_0_1, R.drawable.seat_l_4_0_2, R.drawable.seat_l_4_0_3, R.drawable.seat_l_4_0_4), intArrayOf(R.drawable.seat_l_4_1_0, R.drawable.seat_l_4_1_1, R.drawable.seat_l_4_1_2, R.drawable.seat_l_4_1_3, R.drawable.seat_l_4_1_4), intArrayOf(R.drawable.seat_l_4_2_0, R.drawable.seat_l_4_2_1, R.drawable.seat_l_4_2_2, R.drawable.seat_l_4_2_3, R.drawable.seat_l_4_2_4), intArrayOf(R.drawable.seat_l_4_3_0, R.drawable.seat_l_4_3_1, R.drawable.seat_l_4_3_2, R.drawable.seat_l_4_3_3, R.drawable.seat_l_4_3_4), intArrayOf(R.drawable.seat_l_4_4_0, R.drawable.seat_l_4_4_1, R.drawable.seat_l_4_4_2, R.drawable.seat_l_4_4_3, R.drawable.seat_l_4_4_4), intArrayOf(R.drawable.seat_l_4_5_0, R.drawable.seat_l_4_5_1, R.drawable.seat_l_4_5_2, R.drawable.seat_l_4_5_3, R.drawable.seat_l_4_5_4), intArrayOf(R.drawable.seat_l_4_6_0, R.drawable.seat_l_4_6_1, R.drawable.seat_l_4_6_2, R.drawable.seat_l_4_6_3, R.drawable.seat_l_4_6_4)))
private val seatRight = arrayOf(arrayOf(intArrayOf(R.drawable.seat_r_0_0_0, R.drawable.seat_r_0_0_1, R.drawable.seat_r_0_0_2, R.drawable.seat_r_0_0_3, R.drawable.seat_r_0_0_4), intArrayOf(R.drawable.seat_r_0_1_0, R.drawable.seat_r_0_1_1, R.drawable.seat_r_0_1_2, R.drawable.seat_r_0_1_3, R.drawable.seat_r_0_1_4), intArrayOf(R.drawable.seat_r_0_2_0, R.drawable.seat_r_0_2_1, R.drawable.seat_r_0_2_2, R.drawable.seat_r_0_2_3, R.drawable.seat_r_0_2_4), intArrayOf(R.drawable.seat_r_0_3_0, R.drawable.seat_r_0_3_1, R.drawable.seat_r_0_3_2, R.drawable.seat_r_0_3_3, R.drawable.seat_r_0_3_4), intArrayOf(R.drawable.seat_r_0_4_0, R.drawable.seat_r_0_4_1, R.drawable.seat_r_0_4_2, R.drawable.seat_r_0_4_3, R.drawable.seat_r_0_4_4), intArrayOf(R.drawable.seat_r_0_5_0, R.drawable.seat_r_0_5_1, R.drawable.seat_r_0_5_2, R.drawable.seat_r_0_5_3, R.drawable.seat_r_0_5_4), intArrayOf(R.drawable.seat_r_0_6_0, R.drawable.seat_r_0_6_1, R.drawable.seat_r_0_6_2, R.drawable.seat_r_0_6_3, R.drawable.seat_r_0_6_4)), arrayOf(intArrayOf(R.drawable.seat_r_1_0_0, R.drawable.seat_r_1_0_1, R.drawable.seat_r_1_0_2, R.drawable.seat_r_1_0_3, R.drawable.seat_r_1_0_4), intArrayOf(R.drawable.seat_r_1_1_0, R.drawable.seat_r_1_1_1, R.drawable.seat_r_1_1_2, R.drawable.seat_r_1_1_3, R.drawable.seat_r_1_1_4), intArrayOf(R.drawable.seat_r_1_2_0, R.drawable.seat_r_1_2_1, R.drawable.seat_r_1_2_2, R.drawable.seat_r_1_2_3, R.drawable.seat_r_1_2_4), intArrayOf(R.drawable.seat_r_1_3_0, R.drawable.seat_r_1_3_1, R.drawable.seat_r_1_3_2, R.drawable.seat_r_1_3_3, R.drawable.seat_r_1_3_4), intArrayOf(R.drawable.seat_r_1_4_0, R.drawable.seat_r_1_4_1, R.drawable.seat_r_1_4_2, R.drawable.seat_r_1_4_3, R.drawable.seat_r_1_4_4), intArrayOf(R.drawable.seat_r_1_5_0, R.drawable.seat_r_1_5_1, R.drawable.seat_r_1_5_2, R.drawable.seat_r_1_5_3, R.drawable.seat_r_1_5_4), intArrayOf(R.drawable.seat_r_1_6_0, R.drawable.seat_r_1_6_1, R.drawable.seat_r_1_6_2, R.drawable.seat_r_1_6_3, R.drawable.seat_r_1_6_4)), arrayOf(intArrayOf(R.drawable.seat_r_2_0_0, R.drawable.seat_r_2_0_1, R.drawable.seat_r_2_0_2, R.drawable.seat_r_2_0_3, R.drawable.seat_r_2_0_4), intArrayOf(R.drawable.seat_r_2_1_0, R.drawable.seat_r_2_1_1, R.drawable.seat_r_2_1_2, R.drawable.seat_r_2_1_3, R.drawable.seat_r_2_1_4), intArrayOf(R.drawable.seat_r_2_2_0, R.drawable.seat_r_2_2_1, R.drawable.seat_r_2_2_2, R.drawable.seat_r_2_2_3, R.drawable.seat_r_2_2_4), intArrayOf(R.drawable.seat_r_2_3_0, R.drawable.seat_r_2_3_1, R.drawable.seat_r_2_3_2, R.drawable.seat_r_2_3_3, R.drawable.seat_r_2_3_4), intArrayOf(R.drawable.seat_r_2_4_0, R.drawable.seat_r_2_4_1, R.drawable.seat_r_2_4_2, R.drawable.seat_r_2_4_3, R.drawable.seat_r_2_4_4), intArrayOf(R.drawable.seat_r_2_5_0, R.drawable.seat_r_2_5_1, R.drawable.seat_r_2_5_2, R.drawable.seat_r_2_5_3, R.drawable.seat_r_2_5_4), intArrayOf(R.drawable.seat_r_2_6_0, R.drawable.seat_r_2_6_1, R.drawable.seat_r_2_6_2, R.drawable.seat_r_2_6_3, R.drawable.seat_r_2_6_4)), arrayOf(intArrayOf(R.drawable.seat_r_3_0_0, R.drawable.seat_r_3_0_1, R.drawable.seat_r_3_0_2, R.drawable.seat_r_3_0_3, R.drawable.seat_r_3_0_4), intArrayOf(R.drawable.seat_r_3_1_0, R.drawable.seat_r_3_1_1, R.drawable.seat_r_3_1_2, R.drawable.seat_r_3_1_3, R.drawable.seat_r_3_1_4), intArrayOf(R.drawable.seat_r_3_2_0, R.drawable.seat_r_3_2_1, R.drawable.seat_r_3_2_2, R.drawable.seat_r_3_2_3, R.drawable.seat_r_3_2_4), intArrayOf(R.drawable.seat_r_3_3_0, R.drawable.seat_r_3_3_1, R.drawable.seat_r_3_3_2, R.drawable.seat_r_3_3_3, R.drawable.seat_r_3_3_4), intArrayOf(R.drawable.seat_r_3_4_0, R.drawable.seat_r_3_4_1, R.drawable.seat_r_3_4_2, R.drawable.seat_r_3_4_3, R.drawable.seat_r_3_4_4), intArrayOf(R.drawable.seat_r_3_5_0, R.drawable.seat_r_3_5_1, R.drawable.seat_r_3_5_2, R.drawable.seat_r_3_5_3, R.drawable.seat_r_3_5_4), intArrayOf(R.drawable.seat_r_3_6_0, R.drawable.seat_r_3_6_1, R.drawable.seat_r_3_6_2, R.drawable.seat_r_3_6_3, R.drawable.seat_r_3_6_4)), arrayOf(intArrayOf(R.drawable.seat_r_4_0_0, R.drawable.seat_r_4_0_1, R.drawable.seat_r_4_0_2, R.drawable.seat_r_4_0_3, R.drawable.seat_r_4_0_4), intArrayOf(R.drawable.seat_r_4_1_0, R.drawable.seat_r_4_1_1, R.drawable.seat_r_4_1_2, R.drawable.seat_r_4_1_3, R.drawable.seat_r_4_1_4), intArrayOf(R.drawable.seat_r_4_2_0, R.drawable.seat_r_4_2_1, R.drawable.seat_r_4_2_2, R.drawable.seat_r_4_2_3, R.drawable.seat_r_4_2_4), intArrayOf(R.drawable.seat_r_4_3_0, R.drawable.seat_r_4_3_1, R.drawable.seat_r_4_3_2, R.drawable.seat_r_4_3_3, R.drawable.seat_r_4_3_4), intArrayOf(R.drawable.seat_r_4_4_0, R.drawable.seat_r_4_4_1, R.drawable.seat_r_4_4_2, R.drawable.seat_r_4_4_3, R.drawable.seat_r_4_4_4), intArrayOf(R.drawable.seat_r_4_5_0, R.drawable.seat_r_4_5_1, R.drawable.seat_r_4_5_2, R.drawable.seat_r_4_5_3, R.drawable.seat_r_4_5_4), intArrayOf(R.drawable.seat_r_4_6_0, R.drawable.seat_r_4_6_1, R.drawable.seat_r_4_6_2, R.drawable.seat_r_4_6_3, R.drawable.seat_r_4_6_4)))

@Composable
fun SeatPanel(m: Cockpit) {
    val t = drawerProgress(m.seatOpen)
    if (t <= 0f) return
    val ui = remember { SeatUi() }
    val scope = rememberCoroutineScope()
    fun adjust(side: Int, axis: String, value: Float) {
        m.selectedSeat = side
        when (axis) { "position" -> m.seatPosition[side] = value.coerceIn(POSITION_LIMIT); "recline" -> m.seatRecline[side] = value.coerceIn(RECLINE_LIMIT); else -> m.seatHeight[side] = value.coerceIn(HEIGHT_LIMIT) }
        ui.motion = side to axis
        ui.flashJob?.cancel()
        ui.flashJob = scope.launch { delay(650); ui.motion = null }
    }
    fun pose(side: Int, axis: String) = when (axis) { "position" -> m.seatPosition[side]; "recline" -> m.seatRecline[side]; else -> m.seatHeight[side] }

    Box(Modifier.at(0, 0, 1920, 1080).clip(RoundedCornerShape(0))) {
        Box(Modifier.at(0, 0, 1920, 1080).graphicsLayer { translationY = 870f * (1f - t) }) {
            Box(Modifier.at(0, 210, 1920, 870).clip(panelShape).background(
                cssRadial(.5f, .65f, 0f to css("#161b21"), .44f to css("#0b0e12"), .76f to css("#08090b")),
            ).drawBehind { topBorder(css("#ffffff13")) }) {
                // The prototype's seat scene, rendered per pose: 5 heights x 7 fore/aft x 5 recline steps for each seat.
                for (side in 0..1) {
                    val i = (((m.seatPosition[side] + 1f) / 2f) * 6f).roundToInt().coerceIn(0, 6)
                    val j = (((m.seatRecline[side] + .16f) / .64f) * 4f).roundToInt().coerceIn(0, 4)
                    val h = (((m.seatHeight[side] + 1f) / 2f) * 4f).roundToInt().coerceIn(0, 4)
                    androidx.compose.animation.Crossfade((h * 7 + i) * 5 + j, animationSpec = androidx.compose.animation.core.tween(140), label = "seat$side") { k ->
                        Img((if (side == 0) seatLeft else seatRight)[k / 35][k / 5 % 7][k % 5], if (side == 0) 0 else 960, 0, 960, 870)
                    }
                }
            }
            Abs(928, 237, 64, 4, Modifier.clip(RoundedCornerShape(8f.dpx)).background(css("#41464e")))
            SeatAction(1727) { m.seatPosition[0] = 0f; m.seatPosition[1] = 0f; m.seatRecline[0] = 0f; m.seatRecline[1] = 0f; m.seatHeight[0] = 0f; m.seatHeight[1] = 0f; adjust(m.selectedSeat, "recline", 0f) }
            SeatAction(1805, close = true) { m.seatOpen = false }
            for (side in 0..1) SeatControls(m, ui, side, m.seatOpen, ::adjust, ::pose)
        }
    }
}

@Composable
private fun SeatAction(x: Int, close: Boolean = false, onClick: () -> Unit) {
    var down by remember { mutableStateOf(false) }
    Abs(x, 237, 60, 60, Modifier.clip(CircleShape)
        .background(if (down) css("#beddf425") else css("#ffffff05"))
        .border(1.dp, css("#ffffff0a"), CircleShape)
        .pointerInput(Unit) {
            awaitEachGesture {
                val d = awaitFirstDown(); down = true; d.consume()
                var up = false
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == d.id } ?: break
                    if (!c.pressed) { up = c.position.x in 0f..size.width.toFloat() && c.position.y in 0f..size.height.toFloat(); break }
                }
                down = false
                if (up) onClick()
            }
        }) {
        val color = if (down) css("#e5f3ff") else css("#a7b1bc")
        if (close) Canvas(Modifier.at(14, 14, 32, 32)) { glyph(ARROW, 32f, color, 1.8f, rotation = DOWN) }
        else Canvas(Modifier.at(15, 15, 30, 30)) { glyph("M4 10a8 8 0 1 1 2 8M4 4v6h6", 30f, color, 1.5f) }
    }
}

@Composable
private fun SeatControls(
    m: Cockpit, ui: SeatUi, side: Int, open: Boolean,
    adjust: (Int, String, Float) -> Unit, pose: (Int, String) -> Float,
) {
    val a = seatAnchors[side]
    val selected = m.selectedSeat == side
    fun guided(axis: String) = ui.active == (side to axis) || ui.motion == (side to axis)
    fun guideColor(axis: String) = when { guided(axis) -> css("#bcdcf6"); selected -> css("#8da8bf"); else -> css("#8293a3") }
    fun guideStrong(axis: String) = when { guided(axis) -> css("#eff8ff"); selected -> css("#d3e6f7"); else -> css("#c7d3de") }

    // Invitation pulse on the selected seat's handles: 1.4 s ease-out, twice, when the drawer opens.
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(open, selected) {
        if (open && selected) repeat(2) { pulse.snapTo(0f); pulse.animateTo(1f, tween(1400, easing = EaseOut)) }
    }

    val position = m.seatPosition[side]
    val positionHandle = Offset(a.railX, a.guideTop + 228f * (.5f + position * .26f))
    val heightHandle = Offset(a.heightX, a.heightTop + 228f * (.5f - m.seatHeight[side] * .26f))
    val reclineHandle = a.orbit(100f, 0f)

    // Drawn guides: orbit arc, tether, pivot, leader, rail.
    Canvas(Modifier.at(0, 0, 1920, 1080)) {
        val rc = guideColor("recline")
        val topLeft = a.hinge - Offset(a.radius, a.radius)
        val arc = Size(a.radius * 2, a.radius * 2)
        drawArc(css("#afcfe7"), -108f + a.angle, 36f, false, topLeft, arc, alpha = .06f, style = Stroke(7f))
        drawArc(rc, -108f + a.angle, 36f, false, topLeft, arc, alpha = .7f, style = Stroke(1.5f))
        drawLine(rc, a.orbit(100f, 17f), a.orbit(100f, 88f), 1f, alpha = if (guided("recline")) .55f else .24f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 6f)))
        drawCircle(guideStrong("recline"), 1.6f * a.radius / 100f, a.hinge, alpha = .55f)

        // .seat-position-leader: dashed 1px from the seat front to the rail, with a dot at the seat end.
        val (l, r) = if (side == 0) a.frontX to a.railX else a.railX to a.frontX
        drawLine(css("#98b1c24d"), Offset(l, a.frontY + .5f), Offset(r, a.frontY + .5f), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 3f)))
        val dot = Offset(if (side == 0) a.frontX - .5f else a.frontX + .5f, a.frontY - .5f)
        drawCircle(css("#abcce50a"), 6.5f, dot)
        drawCircle(css("#b8c9d7aa"), 2.5f, dot)

        // .seat-rail: 1 × 174 px, faded ends, opacity .6, five ticks.
        val pc = guideColor("position")
        val top = a.guideTop + 27f
        drawRect(Brush.verticalGradient(0f to Color.Transparent, .12f to pc, .88f to pc, 1f to Color.Transparent, startY = top, endY = top + 174f),
            Offset(a.railX, top), Size(1f, 174f), alpha = .6f)
        for (i in 0..4) drawRect(pc, Offset(a.railX - 3f, top + 16.9f + i * 34.8f), Size(7f, 1f), alpha = .6f)

        // Height rail: the same 1 x 174 px guide, at the outer edge beside the side view.
        val hc = guideColor("height")
        val ht = a.heightTop + 27f
        drawRect(Brush.verticalGradient(0f to Color.Transparent, .12f to hc, .88f to hc, 1f to Color.Transparent, startY = ht, endY = ht + 174f),
            Offset(a.heightX, ht), Size(1f, 174f), alpha = .6f)
        for (i in 0..4) drawRect(hc, Offset(a.heightX - 3f, ht + 16.9f + i * 34.8f), Size(7f, 1f), alpha = .6f)
    }

    // Hit areas on the model (drag the seat body fore/aft, the backrest to recline).
    DragArea(a.positionHit, ui, side, "position", adjust, pose)
    DragArea(a.reclineHit, ui, side, "recline", adjust, pose)

    // Orbit steps and handle.
    val sign = if (side == 0) 1f else -1f
    val reclineStart = a.orbit(69.1f, 4.9f)
    val reclineEnd = a.orbit(130.9f, 4.9f)
    StepButton(reclineStart, LEFT, side, "recline", .06f * sign, ui, adjust, pose, guideStrong("recline"))
    StepButton(reclineEnd, RIGHT, side, "recline", -.06f * sign, ui, adjust, pose, guideStrong("recline"))
    Handle(reclineHandle, side, "recline", ui, adjust, pose, if (selected) pulse.value else 1f)

    StepButton(Offset(a.railX + .5f, a.guideTop), UP, side, "position", -.16f, ui, adjust, pose, guideStrong("position"))
    StepButton(Offset(a.railX + .5f, a.guideTop + 228f), DOWN, side, "position", .16f, ui, adjust, pose, guideStrong("position"))
    Handle(Offset(positionHandle.x + .5f, positionHandle.y), side, "position", ui, adjust, pose, if (selected) pulse.value else 1f)

    StepButton(Offset(a.heightX + .5f, a.heightTop), UP, side, "height", .25f, ui, adjust, pose, guideStrong("height"))
    StepButton(Offset(a.heightX + .5f, a.heightTop + 228f), DOWN, side, "height", -.25f, ui, adjust, pose, guideStrong("height"))
    Handle(Offset(heightHandle.x + .5f, heightHandle.y), side, "height", ui, adjust, pose, if (selected) pulse.value else 1f)
}

private fun Modifier.seatDrag(
    ui: SeatUi, side: Int, axis: String,
    adjust: (Int, String, Float) -> Unit, pose: (Int, String) -> Float,
): Modifier = pointerInput(side, axis) {
    awaitEachGesture {
        val down = awaitFirstDown(); down.consume()
        val initial = pose(side, axis)
        ui.active = side to axis
        adjust(side, axis, initial)
        while (true) {
            val e = awaitPointerEvent()
            val c = e.changes.firstOrNull { it.id == down.id } ?: break
            if (!c.pressed) break
            val d = c.position - down.position
            // Relative to .seat-stage (1740 × 654).
            val delta = when (axis) { "recline" -> d.x / 1740f * (if (side == 0) -5.4f else 5.4f); "height" -> -d.y / 654f * 7.2f; else -> d.y / 654f * 7.2f }
            adjust(side, axis, initial + delta); c.consume()
        }
        ui.active = null
    }
}

@Composable
private fun DragArea(r: FloatArray, ui: SeatUi, side: Int, axis: String, adjust: (Int, String, Float) -> Unit, pose: (Int, String) -> Float) {
    Abs(r[0], r[1], r[2], r[3], Modifier.seatDrag(ui, side, axis, adjust, pose))
}

@Composable
private fun StepButton(
    center: Offset, rotation: Float, side: Int, axis: String, amount: Float, ui: SeatUi,
    adjust: (Int, String, Float) -> Unit, pose: (Int, String) -> Float, color: Color,
) {
    val limit = when (axis) { "position" -> POSITION_LIMIT; "recline" -> RECLINE_LIMIT; else -> HEIGHT_LIMIT }
    val value = pose(side, axis)
    val enabled = if (amount > 0) value < limit.endInclusive else value > limit.start
    var down by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Abs(center.x - 26f, center.y - 26f, 52, 52, Modifier
        .graphicsLayer { alpha = if (enabled) 1f else .25f }
        .clip(CircleShape)
        .then(if (down) Modifier.background(css("#45637e")).border(1.dp, css("#d7ebff"), CircleShape) else Modifier)
        .pointerInput(enabled, amount) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume()
                down = true; ui.active = side to axis
                var held = false
                val repeat = scope.launch {
                    delay(300); held = true
                    adjust(side, axis, pose(side, axis) + amount)
                    while (true) { delay(55); adjust(side, axis, pose(side, axis) + amount * .4f) }
                }
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == d.id } ?: break
                    if (!c.pressed) break
                }
                repeat.cancel()
                down = false; ui.active = null
                if (!held) adjust(side, axis, pose(side, axis) + amount)
            }
        }) {
        Canvas(Modifier.at(10, 10, 32, 32)) { glyph(ARROW, 32f, if (down) Color.White else color, 1.8f, rotation = rotation) }
    }
}

@Composable
private fun Handle(
    center: Offset, side: Int, axis: String, ui: SeatUi,
    adjust: (Int, String, Float) -> Unit, pose: (Int, String) -> Float, pulse: Float,
) {
    val on = ui.active == (side to axis)
    // 24 px knob plus the 12 px ::before touch margin.
    Abs(center.x - 24f, center.y - 24f, 48, 48, Modifier.seatDrag(ui, side, axis, adjust, pose)) {
        Canvas(Modifier.at(0, 0, 48, 48)) {
            val c = Offset(24f, 24f)
            // box-shadow: 0 0 0 2.5px #0a10177a, 0 1.5px 7px #0007 (outside the 24 px knob)
            shadowCircle(c, 12f, css("#0007"), dy = 1.5f, blur = 7f)
            if (on) {
                drawCircle(css("#9dcced28"), 20f, c)
                drawCircle(css("#a3d8ff18"), 15f, c)
            } else drawCircle(css("#0a10177a"), 14.5f, c)
            val (g0, g1) = if (on) css("#59758c") to css("#293d50") else css("#323d48") to css("#17212b")
            drawCircle(Brush.linearGradient(listOf(g0, g1), Offset(24f - 7f, 24f - 10f), Offset(24f + 7f, 24f + 10f)), 12f, c)
            drawCircle(if (on) css("#d9ecff") else css("#a4b8ca80"), 11.6f, c, style = Stroke(.75f))
            if (pulse < 1f) {
                val s = .85f + (1.6f - .85f) * pulse
                drawCircle(css("#afdcff66"), 16f * s, c, alpha = .65f * (1f - pulse), style = Stroke(.5f))
            }
        }
    }
}



// ---------------------------------------------------------------- Mood light

private val moodColors = listOf(css("#5aa9ff"), css("#3fd6d0"), css("#6bd66f"), css("#ffb347"), css("#a78bfa"), css("#ff7aa8"))

/** The cabin's trim lights, tinted: the prototype's lit strip rendered once and coloured here. */
@Composable
private fun MoodGlow(m: Cockpit) {
    val alpha by animateFloatAsState(if (m.moodOn) 1f else 0f, tween(400), label = "mood")
    val color by androidx.compose.animation.animateColorAsState(moodColors[m.moodColor], tween(300), label = "moodColor")
    if (alpha <= 0f) return
    val img = androidx.compose.ui.graphics.ImageBitmap.imageResource(R.drawable.cabin_mood)
    Canvas(Modifier.at(0, 305, 1920, 520)) {
        drawImage(img, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()), alpha = alpha,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(color, androidx.compose.ui.graphics.BlendMode.Modulate),
            blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
    }
}

/** Label plus colour swatches in the right zone, in the same quiet style as the A/C options. */
@Composable
private fun MoodLight(m: Cockpit) {
    val on = m.moodOn
    val bar by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "moodBar")
    Abs(1325, 987, 120, 56, Modifier.press(pressed = .94f) { m.toggleMood() }) {
        Txt("Mood light", 0, 8, ts(20f, if (on) css("#cad5df") else css("#687482"), lineHeight = 24f, tabular = true), w = 120)
        Abs(0, 49, 22, 2, Modifier.graphicsLayer { alpha = bar }.clip(RoundedCornerShape(2f.dpx)).background(css("#a6bdcf")))
    }
    moodColors.forEachIndexed { i, c ->
        val selected = on && m.moodColor == i
        Abs(1455 + i * 36, 1002, 26, 26, Modifier.press(pressed = .9f) {
            if (selected) m.toggleMood() else { m.moodColor = i; if (!m.moodOn) m.toggleMood() }
        }.clip(CircleShape).background(c.copy(alpha = if (on) 1f else .45f))
            .border(if (selected) 2.dp else 1.dp, if (selected) css("#f1f5f9") else css("#ffffff22"), CircleShape))
    }
}
