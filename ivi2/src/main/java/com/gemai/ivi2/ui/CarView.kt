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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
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
import com.gemai.gemcar.Seats
import com.gemai.gemcar.WindowPos
import com.gemai.gemcar.Zone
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

    /** Another car: its own pictures come, those of the one before go. */
    fun forget(names: List<String>) = names.forEach { got.remove(it) }

    private val PETROL = listOf("hero", "front", "rear", "bonnet", "bonnet_open", "flap", "flap_open")
    private val ELECTRIC = listOf("hero_ev", "front_ev", "rear_ev", "frunk", "frunk_open", "port", "port_open", "port_plug", "port_light", "pack", "pack_case", "pack_fill")
    fun own(fuel: Boolean) = if (fuel) PETROL else ELECTRIC
    fun first(fuel: Boolean) = own(fuel).take(3) + FIRST
    fun all(fuel: Boolean) = own(fuel).take(3) + FIRST + own(fuel).drop(3) + BOTH
    private val FIRST = listOf("wr", "wl", "top", "cabin", "seat")
    private val BOTH = listOf("wr_FL", "wr_RL", "wl_FR", "wl_RR", "top_dFL", "top_dFR", "top_dRL", "top_dRR", "top_boot", "top_roof", "rear_boot", "front_drl", "front_low", "front_high", "front_fog", "front_hazard", "rear_fog", "cabin_mood", "cabin_wheel", "wipe", "wipe_a", "wipe_b", "wipe_hood", "side", "side_back", "side_base", "sidep", "sidep_back", "sidep_base", "seat_glow", "seat_glow_p", "air_face", "air_feet", "air_ws", "glove", "glove_open", "mirD", "mirP", "belts", "belt_D", "belt_P", "belt_RL", "belt_RM", "belt_RR", "rear_tail", "rear_turn_L", "rear_turn_R", "mist_cabin", "mist_rear", "mist_wipe")
}

/** Where a moving part sits in its picture, how many steps it was drawn in, in how many columns, and how finely ([k]: its pixels to the picture's). */
private class Strip(val x: Int, val y: Int, val x1: Int, val y1: Int, val n: Int, val cols: Int = 1, val k: Float = 1f)
private val STRIPS = mapOf(
    // In the picture files F/R is front/rear and L/R the side of the seat the model was built with: L is the driver, on the right.
    "wr_FL" to Strip(315, 155, 790, 401, 10), "wr_RL" to Strip(15, 149, 344, 356, 10), "wl_FR" to Strip(80, 155, 554, 401, 10), "wl_RR" to Strip(526, 149, 854, 356, 10),
    "top_dFL" to Strip(460, 157, 674, 338, 6), "top_dRL" to Strip(460, 338, 645, 478, 6), "top_dFR" to Strip(180, 158, 394, 338, 6), "top_dRR" to Strip(209, 338, 394, 478, 6),
    "bonnet_open" to Strip(50, 16, 876, 656, 10, 2), "flap_open" to Strip(330, 240, 700, 470, 10), "frunk_open" to Strip(50, 16, 876, 656, 10, 2), "port_open" to Strip(330, 240, 700, 470, 10), "port_plug" to Strip(330, 240, 760, 720, 8, 4), "pack_fill" to Strip(180, 270, 810, 575, 10, 2), "glove_open" to Strip(130, 170, 740, 560, 10, 2), "mirD" to Strip(140, 186, 268, 262, 8), "mirP" to Strip(590, 176, 680, 236, 8),
    "mist_cabin" to Strip(0, 0, 930, 288, 10, k = .5f), "mist_rear" to Strip(170, 205, 426, 282, 10), "mist_wipe" to Strip(114, 140, 958, 532, 10, k = .5f),
    "top_boot" to Strip(339, 452, 515, 587, 4), "top_roof" to Strip(353, 260, 501, 427, 5), "rear_boot" to Strip(26, 98, 395, 414, 6),
)

/** Where every moving part is now; it follows the car's state at the pace of a real motor. */
private class Motion {
    val win = FloatArray(4); val door = FloatArray(4)
    var boot = 0f; var roof = 0f; var small = 0f; var low = 0f; var high = 0f; var fog = 0f; var rearFog = 0f; var wheel = 0f; var mood = 0f; var air = 0f; var seatD = 0f; var seatP = 0f; var fade = 1f; var wipe = 0f; var dome = 0f; var flash = false
    var plug = 0f; var charge = 0f; var level = -1f; var power = 0f; val port = floatArrayOf(255f, 255f, 255f); var pack = 0f
    var bonnet = 0f; var flap = 0f; var glove = 0f; var mirrors = 0f; var mistF = 0f; var mistR = 0f; var rain = 0f; var turnL = 0f; var turnR = 0f; var tail = 0f; var night = 0f; var moodBy = -1f; var shift = 0f
    /** How far each belt is across its seat, and how red a seat is whose belt is missing. */
    val belt = FloatArray(5); val alarm = FloatArray(5); var rider = 0f
    private var course: com.gemai.ivi2.core.Course? = null; private var courseAt = 0f; private val lamps = com.gemai.ivi2.core.Lamps()
    val rgb = floatArrayOf(255f, 150f, 70f); val doors = floatArrayOf(255f, 150f, 70f); var flow = 0f
    /** The two front seats: fore and aft, backrest, height. NaN until the first look at the car: a seat doesn't travel when its picture opens. */
    val slide = FloatArray(2) { Float.NaN }; val lean = FloatArray(2) { Float.NaN }; val rise = FloatArray(2) { Float.NaN }
    val wipers = WiperScene()
    var shot: Shot? = null; var prev: Shot? = null
    var frame by mutableIntStateOf(0)
    /** One finished picture instead of a film (for tests): nothing asks for the next frame. */
    var still = false
    var time = 0f
    private var busy = false
    private fun to(now: Float, want: Float, dt: Float, speed: Float): Float { val d = want - now; if (abs(d) < .002f) return want; busy = true; return now + sign(d) * minOf(abs(d), speed * dt) }

    fun step(s: Look, dt: Float): Boolean {
        busy = false; time += dt
        val c = s.car
        WindowPos.entries.forEachIndexed { i, p -> win[i] = to(win[i], c.windows.of(p), dt, if (s.dragging == p) 6f else .62f); door[i] = to(door[i], if (c.body.doorOpen(p)) 1f else 0f, dt, 1.1f) }
        boot = to(boot, if (c.body.trunkOpen) 1f else 0f, dt, .85f)
        roof = to(roof, if (c.body.sunroofOpen) 1f else 0f, dt, .7f)
        bonnet = to(bonnet, if (c.body.bonnetOpen || c.body.frunkOpen) 1f else 0f, dt, .55f)
        // The lid opens before the plug comes, and shuts after it has gone.
        val e = c.energy; flap = to(flap, if (c.body.fuelFlapOpen || c.body.chargePortOpen || e.plugged || plug > .01f) 1f else 0f, dt, 1.1f); plug = to(plug, if (e.plugged && flap > .98f) 1f else 0f, dt, .8f)
        charge = to(charge, if (e.charging) 1f else 0f, dt, 1.4f); level = if (level < 0f) e.batteryPct / 100f else to(level, e.batteryPct / 100f, dt, .35f)
        power = to(power, if (e.charging) 1f else if (c.speedKmh > 0) -1f else 0f, dt, 1.6f)
        if (!e.fuel) { val w = if (e.charging) GREEN else if (e.plugged && e.batteryPct >= e.chargeLimit - .05f) GREEN else if (e.plugged) BLUE else WHITE; for (i in 0..2) { val d = w[i] - port[i]; if (abs(d) > 1f) busy = true; port[i] += d * minOf(1f, dt * 6f) } }
 glove = to(glove, if (s.glovebox) 1f else 0f, dt, .95f); mirrors = to(mirrors, if (s.mirrorsFolded) 1f else 0f, dt, .62f)
        mistF = to(mistF, c.weather.fogFront, dt, .5f); mistR = to(mistR, c.weather.fogRear, dt, .5f); rain = to(rain, c.weather.rain / 3f, dt, .5f)
        // A lamp that blinks like one: quickly up, a little slower down.
        val phase = time % .82f; val blink = if (phase < .42f) (phase / .05f).coerceAtMost(1f) else (1f - (phase - .42f) / .10f).coerceAtLeast(0f)
        val both = c.lights.hazard || s.flashing; turnL = if (both || c.lights.turn == com.gemai.gemcar.Turn.LEFT) blink else 0f; turnR = if (both || c.lights.turn == com.gemai.gemcar.Turn.RIGHT) blink else 0f
        for (i in 0..4) { val sits = c.comfort.occupied[i]; belt[i] = to(belt[i], if (sits && c.comfort.belted[i]) 1f else 0f, dt, 1.5f); alarm[i] = to(alarm[i], if (sits && !c.comfort.belted[i]) 1f else 0f, dt, 3f) }
        rider = to(rider, if (c.comfort.rider != com.gemai.gemcar.Rider.NONE) 1f else 0f, dt, 2f)
        val h = c.lights
        // Auto in daylight: only the running lights, like parking lights. The low beams are what "On" means.
        small = to(small, if (h.headlights != HeadlightMode.OFF || h.highBeam) 1f else 0f, dt, 4f)
        low = to(low, if (h.headlights == HeadlightMode.ON || h.highBeam) 1f else 0f, dt, 4f)
        high = to(high, if (h.highBeam) 1f else 0f, dt, 4f); fog = to(fog, if (s.fog) 1f else 0f, dt, 4f); rearFog = to(rearFog, if (s.rearFog) 1f else 0f, dt, 4f)
        dome = to(dome, if (s.cabinLight) 1f else 0f, dt, 2.2f); flash = s.flashing
        wheel = to(wheel, if (c.comfort.steeringHeat) 1f else 0f, dt, 1.6f)
        for (z in Zone.entries) { val i = z.ordinal
            fun go(a: FloatArray, want: Float, speed: Float) { a[i] = if (a[i].isNaN()) want else to(a[i], want, dt, speed) }
            go(slide, c.seats.position(z), .85f); go(lean, c.seats.recline(z), .22f); go(rise, c.seats.height(z), .6f)
        }
        mood = to(mood, if (c.mood.on) s.moodLevel else 0f, dt, 2.4f)
        air = to(air, if (s.tab == Tab.CLIMATE && c.climate.on) 1f else 0f, dt, 2.5f)
        seatD = to(seatD, (c.comfort.ventDriver - c.comfort.heatDriver).toFloat(), dt, 6f); seatP = to(seatP, (c.comfort.ventPassenger - c.comfort.heatPassenger).toFloat(), dt, 6f)
        if (c.mood.on) for (i in 0..2) for ((now, want) in listOf(rgb to c.mood.rgb, doors to (c.mood.doors ?: c.mood.rgb))) { val w = (want shr (16 - 8 * i) and 255).toFloat(); if (abs(now[i] - w) > 1f) busy = true; now[i] += (w - now[i]) * minOf(1f, dt * 7f) }
        flow = to(flow, if (c.mood.flow) 1f else 0f, dt, 1.4f)
        if (shot != s.shot) { prev = shot; shot = s.shot; fade = if (prev == null) 1f else 0f }
        fade = to(fade, 1f, dt, 2.6f)
        val co = s.course
        if (co !== course) { course = co; courseAt = 0f }
        if (co != null) {
            courseAt += dt; lamps.run { night = 0f; drl = 0f; low = 0f; high = 0f; fog = 0f; left = 0f; right = 0f; tail = 0f; mood = -1f }; co.at(courseAt, lamps)
            night = lamps.night; small = lamps.drl; low = lamps.low; high = lamps.high; fog = lamps.fog; turnL = lamps.left; turnR = lamps.right; tail = lamps.tail; moodBy = lamps.mood; busy = true
        } else { night = to(night, 0f, dt, 1.6f); tail = to(tail, 0f, dt, 1.6f); moodBy = -1f }
        shift = to(shift, if (s.centred && s.shot != Shot.CABIN) 1f else 0f, dt, 1.1f)
        if (!still) frame++
        if (shot == Shot.WIPE && wipers.step(if (c.wipers.mode == com.gemai.gemcar.WiperMode.AUTO && c.weather.rain > 1) (if (c.weather.rain > 2) com.gemai.gemcar.WiperMode.HIGH else com.gemai.gemcar.WiperMode.LOW) else c.wipers.mode, c.wipers.washEvents, c.wipers.wipeEvents, dt)) busy = true
        if (shot == Shot.CABIN && c.mood.on && c.mood.flow || shot == Shot.CABIN && wheel > .01f) busy = true
        return busy || shot == Shot.PACK && !c.energy.fuel && (c.energy.charging || c.speedKmh > 0 || c.energy.powerOut) || shot == Shot.FUEL && c.energy.charging || shot == Shot.CABIN && air > .01f || (shot == Shot.FRONT || shot == Shot.REAR) && (both || c.lights.turn != com.gemai.gemcar.Turn.OFF) || rain > .01f && shot in OUTSIDE || shot == Shot.BELTS && (alarm.any { it > .01f } || rider > .01f) || shot == Shot.TOP && c.tyres.low
    }
}

/** What the picture shows. */
data class Look(val shot: Shot, val tab: Tab, val car: CarState, val fog: Boolean, val rearFog: Boolean, val moodLevel: Float, val dragging: WindowPos?, val time: String, val cabinLight: Boolean = false, val flashing: Boolean = false,
    val mirrorsFolded: Boolean = false, val glovebox: Boolean = false, val course: com.gemai.ivi2.core.Course? = null, val psi: Boolean = false, val centred: Boolean = false)
private val OUTSIDE = setOf(Shot.HERO, Shot.WR, Shot.WL, Shot.FRONT, Shot.REAR, Shot.WIPE, Shot.BONNET, Shot.FUEL)

@Composable
fun CarView(look: Look, modifier: Modifier = Modifier, still: Boolean = false) {
    val ctx = LocalContext.current
    val mo = remember { Motion() }
    val fuel = look.car.energy.fuel
    if (still) remember(fuel) { Pics.loadNow(ctx, Pics.all(fuel)) }
    else LaunchedEffect(fuel) { Pics.load(ctx, Pics.first(fuel)); Pics.load(ctx, Pics.all(fuel)); Pics.forget(Pics.own(!fuel)) }
    val font = remember { ResourcesCompat.getFont(ctx, R.font.geist_light) }
    val ink = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font } }
    // Only the parts that move restart the loop; a new temperature alone just repaints.
    if (still) { mo.still = true; repeat(200) { mo.step(look, .05f) } }
    else LaunchedEffect(look.shot, look.tab == Tab.CLIMATE, look.car.windows, look.car.body, look.car.lights, look.car.mood, look.car.comfort, look.car.climate, look.car.seats, look.car.wipers, look.fog, look.rearFog, look.moodLevel, look.car.weather, look.mirrorsFolded, look.glovebox, look.course, look.centred, look.car.tyres, look.cabinLight, look.flashing, look.car.energy, look.car.speedKmh > 0) {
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
            fun wet(s: Shot, o: Float) { if (mo.rain > .01f && s in OUTSIDE) rain(mo, o) }
            // With the whole screen to itself the car stands nearer its middle.
            withTransform({ translate(210f * mo.shift * mo.shift * (3 - 2 * mo.shift), 0f) }) { if (p != null && mo.fade < 1f) { scene(mo, p, look, 1f, ink); scene(mo, mo.shot ?: look.shot, look, f, ink) } else scene(mo, mo.shot ?: look.shot, look, 1f, ink) }
            wet(mo.shot ?: look.shot, f); if (p != null && mo.fade < 1f) wet(p, 1f - f)
        }
    }
}

private val FULL = IntSize(1280, 720)
private fun DrawScope.pic(n: String, a: Float) { Pics.get(n)?.let { drawImage(it, dstSize = FULL, alpha = a, filterQuality = FilterQuality.Low) } }

/** A part [v] (0..1) of the way along its steps, blended between the two nearest. */
private fun DrawScope.strip(n: String, v: Float, a: Float) {
    val s = STRIPS[n] ?: return; if (v <= .001f) return
    val im = Pics.get(n) ?: return
    val f = v * s.n; val i = floor(f).toInt(); val rest = f - i; val w = s.x1 - s.x; val h = s.y1 - s.y; val sw = (w * s.k).toInt(); val sh = (h * s.k).toInt()
    fun put(step: Int, o: Float) { if (step >= 1 && o > 0f) drawImage(im, IntOffset((step - 1) % s.cols * sw, (step - 1) / s.cols * sh), IntSize(sw, sh), IntOffset(s.x, s.y), IntSize(w, h), alpha = a * o) }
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
    val c = look.car; val ev = !c.energy.fuel
    fun win(p: WindowPos) = mo.win[p.ordinal]
    fun door(p: WindowPos) = mo.door[p.ordinal]
    when (s) {
        Shot.HERO -> pic(if (ev) "hero_ev" else "hero", a)
        Shot.WR -> { pic("wr", a); strip("wr_FL", win(WindowPos.FRONT_LEFT), a); strip("wr_RL", win(WindowPos.REAR_RIGHT), a) }
        Shot.WL -> { pic("wl", a); strip("wl_FR", win(WindowPos.FRONT_RIGHT), a); strip("wl_RR", win(WindowPos.REAR_LEFT), a) }
        Shot.TOP -> { pic("top", a); strip("top_boot", mo.boot, a); strip("top_dRL", door(WindowPos.REAR_RIGHT), a); strip("top_dRR", door(WindowPos.REAR_LEFT), a); strip("top_dFL", door(WindowPos.FRONT_LEFT), a); strip("top_dFR", door(WindowPos.FRONT_RIGHT), a); strip("top_roof", mo.roof, a); if (c.tyres.low) tyre(mo, c, look.psi, a, ink) }
        Shot.REAR -> { pic(if (ev) "rear_ev" else "rear", a); strip("mist_rear", mo.mistR, a); strip("rear_boot", mo.boot, a); dark(mo, a); light("rear_tail", mo.tail * a); light("rear_fog", mo.rearFog * a); light("rear_turn_L", mo.turnL * a); light("rear_turn_R", mo.turnR * a) }
        Shot.BONNET -> { pic(if (ev) "frunk" else "bonnet", a); strip(if (ev) "frunk_open" else "bonnet_open", mo.bonnet, a) }
        Shot.FUEL -> if (!ev) { pic("flap", a); strip("flap_open", mo.flap, a) } else {
            pic("port", a); strip("port_open", mo.flap, a); strip("port_plug", mo.plug, a)
            // The ring around the socket: white when it's open, blue with a cable that waits, green and breathing while it charges.
            val breath = if (c.energy.charging) .62f + .38f * kotlin.math.sin(mo.time * 2.4f) else .85f
            if (mo.flap > .5f) light("port_light", (mo.flap - .5f) * 2f * breath * a, Color(mo.port[0] / 255f, mo.port[1] / 255f, mo.port[2] / 255f))
        }
        Shot.PACK -> if (ev) pack(mo, c, a) else { pic("flap", a); strip("flap_open", mo.flap, a) }
        Shot.GLOVE -> { pic("glove", a); strip("glove_open", mo.glove, a) }
        Shot.BELTS -> belts(mo, c, a, ink)
        Shot.FRONT -> {
            pic(if (ev) "front_ev" else "front", a); strip("mirD", mo.mirrors, a); strip("mirP", mo.mirrors, a); dark(mo, a)
            
            // The light strips turn amber on the side that blinks, as well as the lamp at the corner.
            half("front_drl", mo.small * (1f - mo.turnR) * a, 0, 682); half("front_drl", mo.small * (1f - mo.turnL) * a, 682, 1280)
            half("front_drl", mo.turnR * a, 0, 682, AMBER); half("front_drl", mo.turnL * a, 682, 1280, AMBER)
            light("front_low", mo.low * a); light("front_high", mo.high * a); light("front_fog", mo.fog * a)
            // The driver's side of the car is on the left here: a picture of both lamps, half of it for each.
            half("front_hazard", mo.turnR * a, 0, 600); half("front_hazard", mo.turnL * a, 600, 1280)
        }
        Shot.CABIN -> {
            pic("cabin", a); strip("mist_cabin", mo.mistF, a)
            // The lamp in the roof: the whole cabin brighter and a little warm, most of all from above.
            if (mo.dome > .01f) { Pics.get("cabin")?.let { drawImage(it, dstSize = FULL, alpha = .85f * mo.dome * a, blendMode = BlendMode.Plus, colorFilter = ColorFilter.tint(Color(0xFFFFE6C4), BlendMode.Modulate)) }
                drawRect(Brush.radialGradient(listOf(Color(0x40FFE3BC), Color(0x00FFE3BC)), Offset(470f, -40f), 620f), size = Size(1280f, 720f), alpha = mo.dome * a, blendMode = BlendMode.Plus) }
            // The car's own screens in the picture show the real time and the temperature that is set.
            val t = degrees(c.climate.driverTemp)
            drawIntoCanvas { cv ->
                fun put(t: String, x: Float, y: Float, size: Float, color: Long, turn: Float) { ink.textSize = size; ink.color = color.toInt(); ink.alpha = (255 * a).roundToInt(); cv.nativeCanvas.run { save(); translate(x, y); rotate(turn); drawText(t, 0f, size * .35f, ink); restore() } }
                put(look.time, 117f, 361f, 11f, 0xFFE4E8EC, -2f); put(t, 121f, 430f, 25f, 0xFFE4E8EC, -2f); put(t, 584f, 387f, 16f, 0xFF8D959D, 0f)
            }
            dark(mo, a)
            if (mo.wheel > .01f) { val glow = mo.wheel * (.80f + .12f * kotlin.math.sin(mo.time * 2.1f)); stain("cabin_wheel", glow * .95f * a, 255, 104, 34); light("cabin_wheel", glow * .20f * a, Color(0xFFFF7A2E)) }
            mood(mo, a)
            air(mo, look, a)
        }
        Shot.WIPE -> { pic("wipe", a); strip("mist_wipe", mo.mistF, a); with(mo.wipers) { draw(a) } }
        Shot.SIDE -> side(mo, Zone.DRIVER, a)
        Shot.SIDEP -> side(mo, Zone.PASSENGER, a)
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
/** The studio's lamps go down; only the car's own light is left. */
private fun DrawScope.dark(mo: Motion, a: Float) { if (mo.night > .004f) drawRect(Color(0xFF040506), Offset(-400f, 0f), Size(2200f, 720f), alpha = mo.night.coerceAtMost(1f) * a) }
/** One side of a light picture. */
private val AMBER = Color(0xFFFF8A1E)
private fun DrawScope.half(n: String, o: Float, x0: Int, x1: Int, tint: Color? = null) { if (o > .004f) Pics.get(n)?.let { val k = it.width / 1280f; drawImage(it, IntOffset((x0 * k).toInt(), 0), IntSize(((x1 - x0) * k).toInt(), it.height), IntOffset(x0, 0), IntSize(x1 - x0, 720), alpha = o.coerceAtMost(1f), blendMode = BlendMode.Screen, colorFilter = tint?.let { c -> ColorFilter.tint(c, BlendMode.Modulate) }) } }

/** Falling rain, denser the harder it comes down. */
private fun DrawScope.rain(mo: Motion, a: Float) {
    val n = (40 + 170 * mo.rain).toInt()
    for (i in 0 until n) {
        val h = i * 0x9E3779B1.toInt() xor (i shl 13); val u = (h ushr 8 and 1023) / 1023f; val far = (h ushr 20 and 255) / 255f; val speed = 900f + 700f * far
        val y = (mo.time * speed + (h and 1023) * 1.7f) % 900f - 90f; val x = u * 1060f - y * .10f; val l = 16f + 26f * far
        drawLine(Color(0xFFC4D2DE), Offset(x, y), Offset(x - l * .10f, y + l), .8f + far * .9f, alpha = (.10f + .22f * far) * minOf(1f, mo.rain * 3f) * a)
    }
}

private class Seat(val mask: String, val outer: Float, val inner: Float, val shoulder: Float, val buckle: Float, val lap: Float, val mid: Offset)
/** The five places in the picture from above; the front is at the top, so the driver sits on the right. */
private val PLACES = listOf(Seat("belt_D", 657f, 511f, 316f, 214f, 226f, Offset(587f, 178f)), Seat("belt_P", 245f, 391f, 316f, 214f, 226f, Offset(315f, 178f)),
    Seat("belt_RL", 246f, 384f, 606f, 536f, 545f, Offset(315f, 496f)), Seat("belt_RM", 408f, 494f, 604f, 540f, 547f, Offset(451f, 520f)), Seat("belt_RR", 656f, 518f, 606f, 536f, 545f, Offset(587f, 496f)))
private val STRAP = androidx.compose.ui.graphics.PathMeasure()
private fun DrawScope.belts(mo: Motion, c: CarState, a: Float, ink: Paint) {
    pic("belts", a)
    val pulse = .74f + .26f * kotlin.math.sin(mo.time * 5f)
    PLACES.forEachIndexed { i, s ->
        if (mo.alarm[i] > .01f) { stain(s.mask, mo.alarm[i] * pulse * a, 255, 46, 38); light(s.mask, mo.alarm[i] * pulse * .22f * a, Color(0xFFFF2A20)) }
        // Warm back seats glow, more with every step.
        if (i >= 2 && c.comfort.heatRear[i - 2] > 0) stain(s.mask, (.22f + .22f * c.comfort.heatRear[i - 2]) * a, 255, 112, 40)
        if (i == 2 && mo.rider > .01f) { stain(s.mask, mo.rider * pulse * a, 255, 150, 40); light(s.mask, mo.rider * pulse * .2f * a, Color(0xFFFF9A30)) }
        if (mo.belt[i] > .01f) {
            val path = androidx.compose.ui.graphics.Path().apply { moveTo(s.outer, s.shoulder); quadraticTo((s.outer + s.inner) / 2 + (s.outer - s.inner) * .10f, (s.shoulder + s.buckle) / 2 + 12f, s.inner, s.buckle); quadraticTo((s.outer + s.inner) / 2, s.buckle - 16f, s.outer, s.lap) }
            STRAP.setPath(path, false); val part = androidx.compose.ui.graphics.Path(); STRAP.getSegment(0f, STRAP.length * mo.belt[i], part, true)
            for ((w, col) in listOf(15f to 0x66000000L, 11.5f to 0xFF1F2225L, 9f to 0xFF3A3F44L, 1.2f to 0xFF565D64L)) drawPath(part, Color(col), a, androidx.compose.ui.graphics.drawscope.Stroke(w, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            if (mo.belt[i] > .55f) { drawRoundRect(Color(0xFF17191B), Offset(s.inner - 9f, s.buckle - 10f), Size(18f, 24f), androidx.compose.ui.geometry.CornerRadius(5f), alpha = a); drawRoundRect(Color(0xFFD23A2E), Offset(s.inner - 5.5f, s.buckle - 6f), Size(11f, 7f), androidx.compose.ui.geometry.CornerRadius(2f), alpha = a) }
        }
        val word = if (mo.alarm[i] > .5f) "Belt open" else if (i == 2 && mo.rider > .5f) (if (c.comfort.rider == com.gemai.gemcar.Rider.PET) "Pet" else "Child") else null
        if (word != null) label(word, s.mid, if (mo.alarm[i] > .5f) 0xFFB3261E else 0xFFB26A00, a, ink)
    }
}
/** A word on a coloured ground, in the middle of [at]. */
private fun DrawScope.label(t: String, at: Offset, color: Long, a: Float, ink: Paint) {
    ink.textSize = 19f; val w = ink.measureText(t) + 26f
    drawRoundRect(Color(color), Offset(at.x - w / 2, at.y - 17f), Size(w, 34f), androidx.compose.ui.geometry.CornerRadius(17f), alpha = a)
    drawIntoCanvas { cv -> ink.color = 0xFFFFFFFF.toInt(); ink.alpha = (255 * a).roundToInt(); cv.nativeCanvas.drawText(t, at.x - w / 2 + 13f, at.y + 6.5f, ink) }
}
/** Which tyre is low, on the car seen from above. */
private fun DrawScope.tyre(mo: Motion, c: CarState, psi: Boolean, a: Float, ink: Paint) {
    val pulse = .7f + .3f * kotlin.math.sin(mo.time * 4f)
    for ((v, x, y) in listOf(Triple(c.tyres.fl, 341f, 176f), Triple(c.tyres.fr, 515f, 176f), Triple(c.tyres.rl, 339f, 468f), Triple(c.tyres.rr, 517f, 468f))) if (v < com.gemai.gemcar.Tyres.LOW_BAR) {
        val left = x < 428f
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFF4A3C), Color(0x55FF4A3C), Color(0x00FF4A3C)), Offset(x, y), 74f), 74f, Offset(x, y), alpha = pulse * a, blendMode = BlendMode.Screen)
        label(if (psi) "${(v * 14.5038f).roundToInt()} psi" else "%.1f bar".format(java.util.Locale.US, v), Offset(if (left) x - 86f else x + 86f, y), 0xFFB3261E, a, ink)
    }
}

/** The light strips in their colours: the dashboard's on the left of the picture, the doors' on the right, or all of them wandering. */
private fun DrawScope.mood(mo: Motion, a: Float) {
    val o = (if (mo.moodBy >= 0f) mo.moodBy * maxOf(mo.mood, .8f) else mo.mood) * 1.25f * a; if (o <= .004f) return
    val im = Pics.get("cabin_mood") ?: return
    fun c(v: FloatArray) = Color(v[0] / 255f, v[1] / 255f, v[2] / 255f)
    val one = c(mo.rgb); val two = c(mo.doors)
    if (mo.flow <= 0f && one == two) { light("cabin_mood", o, one); return }
    val f = mo.flow
    val stops = (0..8).map { i -> val x = i / 8f; val still = if (x < .52f) one else if (x > .60f) two else lerp(one, two, (x - .52f) / .08f)
        x to if (f <= 0f) still else lerp(still, Color.hsv((mo.time * 14f + x * 210f) % 360f, .72f, 1f), f) }
    drawIntoCanvas { cv ->
        cv.saveLayer(Rect(0f, 0f, 1280f, 720f), androidx.compose.ui.graphics.Paint().apply { blendMode = BlendMode.Screen; alpha = o.coerceAtMost(1f) })
        drawImage(im, dstSize = FULL); drawRect(Brush.horizontalGradient(*stops.toTypedArray(), startX = 0f, endX = 1280f), size = Size(1280f, 720f), blendMode = BlendMode.Modulate)
        cv.restore()
    }
}

/**
 * A front seat from the side, its door taken away. The car, the backrest and the cushion are separate pictures: the seat
 * slides, rises and leans the way its motors move it. Front is on the right for both seats.
 */
private fun DrawScope.side(mo: Motion, z: Zone, a: Float) {
    val i = z.ordinal; val n = if (z == Zone.DRIVER) "side" else "sidep"
    drawRect(C.ink, size = Size(1280f, 720f), alpha = a)
    // A little to the left: at its foremost the seat still ends before the panel.
    withTransform({ translate(-46f, 0f) }) { seat(mo, i, n, a) }
}
private fun DrawScope.seat(mo: Motion, i: Int, n: String, a: Float) {
    pic(n, a)
    val x = mo.slide[i] * 74f; val up = (mo.rise[i] - Seats.HEIGHT_START) * 58f
    // The lifting arms between the rail on the floor and the cushion.
    for (at in listOf(486f, 690f)) { val foot = Offset(at + x - 26f, 632f); drawLine(Color(0xFF24272A), foot, Offset(at + x + 8f, 596f - up), 13f, StrokeCap.Round, alpha = a); drawLine(Color(0xFF4A4F54), foot, Offset(at + x + 8f, 596f - up), 5f, StrokeCap.Round, alpha = a) }
    withTransform({ translate(x, -up) }) {
        withTransform({ rotate(-Math.toDegrees(mo.lean[i].toDouble()).toFloat(), HINGE) }) { pic("${n}_back", a) }
        pic("${n}_base", a)
    }
}
private val GREEN = floatArrayOf(60f, 230f, 128f); private val BLUE = floatArrayOf(70f, 150f, 255f); private val WHITE = floatArrayOf(255f, 255f, 255f)

/** The electric car with its battery showing through: as full as it is, and which way the current runs. */
private fun DrawScope.pack(mo: Motion, c: CarState, a: Float) {
    pic("pack", a); pic("pack_case", .86f * a)
    val e = c.energy; val breath = if (e.charging) .86f + .14f * kotlin.math.sin(mo.time * 2.4f) else 1f
    val tint = when { e.charging -> Color(0xFF3FE585); e.batteryPct <= 15f -> Color(0xFFFF8A3C); else -> Color(0xFF9AD4FF) }
    glow("pack_fill", mo.level.coerceIn(0f, 1f), .92f * breath * a, tint)
    if (e.charging && mo.power > .02f) flow(CHARGE, mo.time, mo.power * a, Color(0xFF7DFFB0))
    else if (c.speedKmh > 0 && mo.power < -.02f) flow(DRIVE, mo.time * (.6f + c.speedKmh / 90f), -mo.power * a, Color(0xFFA8DCFF))
    if (e.powerOut) flow(OUTLET, mo.time * .7f, a, Color(0xFFFFD27A))
}
/** Drops of light running along a cable. */
private fun DrawScope.flow(p: FloatArray, t: Float, a: Float, col: Color) {
    val n = p.size / 2
    for (k in 0 until 7) {
        val x = ((t * .42f + k / 7f) % 1f) * (n - 1); val i = x.toInt().coerceAtMost(n - 2); val r = x - i
        val at = Offset(p[i * 2] + (p[i * 2 + 2] - p[i * 2]) * r, p[i * 2 + 1] + (p[i * 2 + 3] - p[i * 2 + 1]) * r); val edge = minOf(1f, x / 3f, (n - 1 - x) / 3f)
        drawCircle(Brush.radialGradient(listOf(col, col.copy(alpha = .35f), Color(0x00000000)), at, 15f), 15f, at, alpha = edge * a, blendMode = BlendMode.Screen); drawCircle(Color.White, 3f, at, alpha = edge * a)
    }
}
/** A strip of light alone (see [strip]), added to the picture in one colour. */
private fun DrawScope.glow(n: String, v: Float, a: Float, tint: Color) {
    val s = STRIPS[n] ?: return; val im = Pics.get(n) ?: return; if (v <= .001f || a <= .004f) return
    val f = v * s.n; val i = floor(f).toInt(); val rest = f - i; val w = s.x1 - s.x; val h = s.y1 - s.y; val filter = ColorFilter.tint(tint, BlendMode.Modulate)
    fun put(step: Int, o: Float) { if (step >= 1 && o > 0f) drawImage(im, IntOffset((step - 1) % s.cols * w, (step - 1) / s.cols * h), IntSize(w, h), IntOffset(s.x, s.y), IntSize(w, h), alpha = (a * o).coerceIn(0f, 1f), blendMode = BlendMode.Lighten, colorFilter = filter) }
    // The lighter of both counts: cells that are lit in this step and the next don't dim in between.
    put(i, 1f); if (rest > .001f) put(minOf(i + 1, s.n), rest) }
/** Where the cables run in the picture: from the charge port to the battery, from the battery to the motor, and to the outlet in the boot. */
private val CHARGE = floatArrayOf(394.1f, 151f, 388.3f, 155.6f, 382.2f, 160.7f, 373.6f, 169.4f, 362.6f, 181.8f, 351.3f, 193.8f, 339.6f, 203.2f, 328.2f, 211.8f, 319.5f, 221.2f, 312.6f, 231.4f, 309.4f, 240.8f, 312.6f, 247f, 319.2f, 253f, 323.4f, 264.6f, 325.8f, 281.9f, 327.9f, 298.5f, 329.6f, 311.9f, 331.5f, 323.1f, 336f, 331.3f, 343.1f, 336.2f, 350.7f, 340.7f)
private val DRIVE = floatArrayOf(350.7f, 340.7f, 343.2f, 337f, 335.8f, 333.3f, 328.6f, 328.3f, 321.7f, 320.7f, 314.9f, 311.6f, 308.4f, 303.1f, 302.1f, 295.4f, 296.1f, 288.2f, 290.4f, 283.3f, 285.5f, 282.2f, 280.9f, 283.3f, 276.4f, 284.4f)
private val OUTLET = floatArrayOf(350.7f, 340.7f, 336f, 331.3f, 329.6f, 311.9f, 325.8f, 281.9f, 319.2f, 253f, 309.4f, 240.8f, 300f, 230f, 288f, 218f, 272f, 206f)
private val HINGE = Offset(400.9f, 536.8f)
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
