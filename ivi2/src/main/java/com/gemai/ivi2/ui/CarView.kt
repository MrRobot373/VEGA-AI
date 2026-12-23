package com.gemai.ivi2.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.content.res.ResourcesCompat
import com.gemai.gemcar.CarState
import com.gemai.gemcar.HeadlightMode
import com.gemai.gemcar.WindowPos
import com.gemai.ivi2.R
import com.gemai.ivi2.core.Shot
import com.gemai.ivi2.core.Tab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

/** The car's pictures (assets/look), decoded once in the background and kept on the graphics chip. */
object Pics {
    private val got = mutableStateMapOf<String, ImageBitmap>()
    private val test = android.os.Build.FINGERPRINT.contains("robolectric")
    fun get(n: String): ImageBitmap? = got[n]
    private fun decode(c: Context, n: String): ImageBitmap? = runCatching {
        c.assets.open("look/$n.webp").use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { if (!test) inPreferredConfig = Bitmap.Config.HARDWARE })!!.asImageBitmap() }
    }.getOrNull()
    fun loadNow(c: Context, names: List<String>) = names.forEach { n -> if (n !in got) decode(c, n)?.let { got[n] = it } }
    suspend fun load(c: Context, names: List<String>) = names.forEach { n -> if (n !in got) withContext(Dispatchers.IO) { decode(c, n) }?.let { got[n] = it } }

    val FIRST = listOf("hero", "wr", "wl", "top", "rear", "front", "cabin", "seat")
    val ALL = FIRST + listOf("wr_FL", "wr_RL", "wl_FR", "wl_RR", "top_dFL", "top_dFR", "top_dRL", "top_dRR", "top_boot", "top_roof", "rear_boot", "front_low", "front_high", "front_fog", "front_hazard", "cabin_mood", "seat_glow", "seat_glow_p", "air_face", "air_feet", "air_ws")
}

/** Where a moving part sits in its picture, and how many steps it was drawn in. */
private class Strip(val x: Int, val y: Int, val x1: Int, val y1: Int, val n: Int)
private val STRIPS = mapOf(
    // In the picture files F/R is front/rear and L/R the side of the seat the model was built with: L is the driver, on the right.
    "wr_FL" to Strip(315, 155, 790, 401, 10), "wr_RL" to Strip(15, 149, 344, 356, 10), "wl_FR" to Strip(80, 155, 554, 401, 10), "wl_RR" to Strip(526, 149, 854, 356, 10),
    "top_dFL" to Strip(460, 157, 674, 338, 6), "top_dRL" to Strip(460, 338, 645, 478, 6), "top_dFR" to Strip(180, 158, 394, 338, 6), "top_dRR" to Strip(209, 338, 394, 478, 6),
    "top_boot" to Strip(339, 452, 515, 587, 4), "top_roof" to Strip(353, 260, 501, 427, 5), "rear_boot" to Strip(26, 98, 395, 414, 6),
)

/** Where every moving part is now; it follows the car's state at the pace of a real motor. */
private class Motion {
    val win = FloatArray(4); val door = FloatArray(4)
    var boot = 0f; var roof = 0f; var low = 0f; var high = 0f; var fog = 0f; var mood = 0f; var air = 0f; var seatD = 0f; var seatP = 0f; var fade = 1f; var wipe = 0f
    val rgb = floatArrayOf(255f, 150f, 70f)
    var shot: Shot? = null; var prev: Shot? = null
    var frame by mutableIntStateOf(0)
    var time = 0f
    private var busy = false
    private fun to(now: Float, want: Float, dt: Float, speed: Float): Float { val d = want - now; if (abs(d) < .002f) return want; busy = true; return now + sign(d) * minOf(abs(d), speed * dt) }

    fun step(s: Look, dt: Float): Boolean {
        busy = false; time += dt
        val c = s.car
        WindowPos.entries.forEachIndexed { i, p -> win[i] = to(win[i], c.windows.of(p), dt, if (s.dragging == p) 6f else .62f); door[i] = to(door[i], if (c.body.doorOpen(p)) 1f else 0f, dt, 1.1f) }
        boot = to(boot, if (c.body.trunkOpen) 1f else 0f, dt, .85f)
        roof = to(roof, if (c.body.sunroofOpen) 1f else 0f, dt, .7f)
        val h = c.lights
        low = to(low, if (h.headlights == HeadlightMode.ON || h.highBeam) 1f else if (h.headlights == HeadlightMode.AUTO) .55f else if (h.headlights == HeadlightMode.PARKING) .3f else 0f, dt, 4f)
        high = to(high, if (h.highBeam) 1f else 0f, dt, 4f); fog = to(fog, if (s.fog) 1f else 0f, dt, 4f)
        mood = to(mood, if (c.mood.on) s.moodLevel else 0f, dt, 2.4f)
        air = to(air, if (s.tab == Tab.CLIMATE && c.climate.on) 1f else 0f, dt, 2.5f)
        seatD = to(seatD, (c.comfort.ventDriver - c.comfort.heatDriver).toFloat(), dt, 6f); seatP = to(seatP, (c.comfort.ventPassenger - c.comfort.heatPassenger).toFloat(), dt, 6f)
        if (c.mood.on) for (i in 0..2) { val w = (c.mood.rgb shr (16 - 8 * i) and 255).toFloat(); if (abs(rgb[i] - w) > 1f) busy = true; rgb[i] += (w - rgb[i]) * minOf(1f, dt * 7f) }
        if (shot != s.shot) { prev = shot; shot = s.shot; fade = if (prev == null) 1f else 0f }
        fade = to(fade, 1f, dt, 2.6f)
        frame++
        return busy || shot == Shot.CABIN && air > .01f || shot == Shot.FRONT && c.lights.hazard
    }
}

/** What the picture shows. */
data class Look(val shot: Shot, val tab: Tab, val car: CarState, val fog: Boolean, val moodLevel: Float, val dragging: WindowPos?, val time: String)

@Composable
fun CarView(look: Look, modifier: Modifier = Modifier, still: Boolean = false) {
    val ctx = LocalContext.current
    val mo = remember { Motion() }
    if (still) remember { Pics.loadNow(ctx, Pics.ALL) }
    else LaunchedEffect(Unit) { Pics.load(ctx, Pics.FIRST); Pics.load(ctx, Pics.ALL) }
    val font = remember { ResourcesCompat.getFont(ctx, R.font.geist_light) }
    val ink = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font } }
    // Only the parts that move restart the loop; a new temperature alone just repaints.
    if (still) { repeat(200) { mo.step(look, .05f) } }
    else LaunchedEffect(look.shot, look.tab == Tab.CLIMATE, look.car.windows, look.car.body, look.car.lights, look.car.mood, look.car.comfort, look.car.climate, look.fog, look.moodLevel) {
        var last = 0L; var more = true
        while (more) withFrameNanos { t -> more = mo.step(look, if (last == 0L) .016f else ((t - last) / 1e9f).coerceAtMost(.05f)); last = t }
    }
    Canvas(modifier) {
        mo.frame
        // 720 of the picture's pixels fill the height; the right side fades to dark under the panel.
        val k = size.height / 720f
        withTransform({ scale(k, k, Offset.Zero) }) {
            drawRect(C.ink, size = Size(size.width / k, 720f))
            val f = mo.fade * mo.fade * (3 - 2 * mo.fade)
            val p = mo.prev
            if (p != null && mo.fade < 1f) { scene(mo, p, look, 1f, ink); scene(mo, mo.shot ?: look.shot, look, f, ink) } else scene(mo, mo.shot ?: look.shot, look, 1f, ink)
        }
    }
}

private val FULL = IntSize(1280, 720)
private fun DrawScope.pic(n: String, a: Float) { Pics.get(n)?.let { drawImage(it, dstSize = FULL, alpha = a, filterQuality = FilterQuality.Low) } }

/** A part [v] (0..1) of the way along its steps, blended between the two nearest. */
private fun DrawScope.strip(n: String, v: Float, a: Float) {
    val s = STRIPS[n] ?: return; if (v <= .001f) return
    val im = Pics.get(n) ?: return
    val f = v * s.n; val i = floor(f).toInt(); val rest = f - i; val w = s.x1 - s.x; val h = s.y1 - s.y
    fun put(step: Int, o: Float) { if (step >= 1 && o > 0f) drawImage(im, IntOffset(0, (step - 1) * h), IntSize(w, h), IntOffset(s.x, s.y), IntSize(w, h), alpha = a * o) }
    put(i, 1f); if (rest > .001f) put(minOf(i + 1, s.n), rest)
}

/** A picture of light alone, added to the scene, in the lamp's colour. */
private fun DrawScope.light(n: String, o: Float, tint: Color? = null) {
    if (o <= .004f) return
    Pics.get(n)?.let { drawImage(it, dstSize = FULL, alpha = o.coerceAtMost(1f), blendMode = BlendMode.Screen, colorFilter = tint?.let { c -> ColorFilter.tint(c, BlendMode.Modulate) }) }
}

/** Colours the seat's cushions: takes away light where the mask is bright, so the leather's folds stay. */
private fun DrawScope.stain(n: String, o: Float, r: Int, g: Int, b: Int) {
    if (o <= .01f) return
    val k = o.coerceAtMost(1f); fun m(v: Int) = -(255 - v) / 255f * k
    Pics.get(n)?.let { drawImage(it, dstSize = FULL, blendMode = BlendMode.Multiply, colorFilter = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(m(r), 0f, 0f, 0f, 255f, 0f, m(g), 0f, 0f, 255f, 0f, 0f, m(b), 0f, 255f, 0f, 0f, 0f, 0f, 255f)))) }
}

private fun DrawScope.scene(mo: Motion, s: Shot, look: Look, a: Float, ink: Paint) {
    val c = look.car
    fun win(p: WindowPos) = mo.win[p.ordinal]
    fun door(p: WindowPos) = mo.door[p.ordinal]
    when (s) {
        Shot.HERO -> pic("hero", a)
        Shot.WR -> { pic("wr", a); strip("wr_FL", win(WindowPos.FRONT_LEFT), a); strip("wr_RL", win(WindowPos.REAR_RIGHT), a) }
        Shot.WL -> { pic("wl", a); strip("wl_FR", win(WindowPos.FRONT_RIGHT), a); strip("wl_RR", win(WindowPos.REAR_LEFT), a) }
        Shot.TOP -> { pic("top", a); strip("top_boot", mo.boot, a); strip("top_dRL", door(WindowPos.REAR_RIGHT), a); strip("top_dRR", door(WindowPos.REAR_LEFT), a); strip("top_dFL", door(WindowPos.FRONT_LEFT), a); strip("top_dFR", door(WindowPos.FRONT_RIGHT), a); strip("top_roof", mo.roof, a) }
        Shot.REAR -> { pic("rear", a); strip("rear_boot", mo.boot, a) }
        Shot.FRONT -> { pic("front", a); light("front_low", mo.low * a); light("front_high", mo.high * a); light("front_fog", mo.fog * a); if (c.lights.hazard && mo.time % 1f < .5f) light("front_hazard", a) }
        Shot.CABIN -> {
            pic("cabin", a)
            // The car's own screens in the picture show the real time and the temperature that is set.
            val t = degrees(c.climate.driverTemp)
            drawIntoCanvas { cv ->
                fun put(t: String, x: Float, y: Float, size: Float, color: Long, turn: Float) { ink.textSize = size; ink.color = color.toInt(); ink.alpha = (255 * a).roundToInt(); cv.nativeCanvas.run { save(); translate(x, y); rotate(turn); drawText(t, 0f, size * .35f, ink); restore() } }
                put(look.time, 117f, 361f, 11f, 0xFFE4E8EC, -2f); put(t, 121f, 430f, 25f, 0xFFE4E8EC, -2f); put(t, 584f, 387f, 16f, 0xFF8D959D, 0f)
            }
            light("cabin_mood", mo.mood * 1.25f * a, Color(mo.rgb[0] / 255f, mo.rgb[1] / 255f, mo.rgb[2] / 255f))
            air(mo, look, a)
        }
        Shot.SEAT, Shot.SEATP -> {
            val other = s == Shot.SEATP
            fun amount(x: Float) = if (abs(x) < .02f) 0f else minOf(1f, abs(x) * 4) * (.12f + .76f * minOf(1f, abs(x) / 3f + if (x > 0) .17f else 0f))
            val near = if (other) mo.seatP else mo.seatD; val far = if (other) mo.seatD else mo.seatP
            fun body() {
                pic("seat", a)
                if (a >= .99f || a > .5f) { tone("seat_glow", near, amount(near) * a); tone("seat_glow_p", far, amount(far) * a) }
            }
            if (!other) body()
            else {
                drawRect(C.ink, size = Size(1280f, 720f), alpha = a)
                withTransform({ translate(836f, 0f); scale(-1f, 1f, Offset.Zero) }) { body() }
                drawRect(Brush.horizontalGradient(0f to Color(0x000B0C0D), 1f to C.ink, startX = 610f, endX = 836f), Offset(610f, 0f), Size(670f, 720f), alpha = a)
            }
        }
    }
}
private fun DrawScope.tone(n: String, level: Float, o: Float) = if (level > 0) stain(n, o, 70, 150, 255) else stain(n, o, 255, 96, 28)

private const val AIR = 16
/** Soft streams from the real vents to where the air is sent: blue when cooling, orange when heating. */
private fun DrawScope.air(mo: Motion, look: Look, a: Float) {
    if (mo.air <= .01f) return
    val c = look.car.climate; val f = look.car.comfort
    val tint = if (c.driverTemp <= 23f) Color(0xFF7DC3FF) else if (c.driverTemp >= 25f) Color(0xFFFF965F) else Color(0xFFDCE4EC)
    val fan = if (f.auto) 2 else c.fan
    val at = mo.time * (.16f + .19f * fan) % 1f * AIR; val i = at.toInt() % AIR; val rest = at - at.toInt()
    val o = (.78f + .12f * fan) * mo.air * a
    fun put(n: String) { Pics.get(n)?.let { im -> for ((step, part) in listOf(i to 1f - rest, (i + 1) % AIR to rest)) drawImage(im, IntOffset(0, step * 180), IntSize(320, 180), IntOffset.Zero, FULL, alpha = (o * part).coerceIn(0f, 1f), blendMode = BlendMode.Screen, colorFilter = ColorFilter.tint(tint, BlendMode.Modulate), filterQuality = FilterQuality.Medium) } }
    if (f.airFace) put("air_face"); if (f.airFeet) put("air_feet"); if (f.airWindshield || c.frontDefrost) put("air_ws")
}

/** 22 or 22.5, with its degree sign. */
fun degrees(t: Float) = (if (t % 1f == 0f) "${t.toInt()}" else "$t") + "°"
