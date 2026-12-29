package com.gemai.ivi2.ui

import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.gemai.gemcar.WiperMode
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The windscreen from outside, with moving wipers. Each blade was drawn once and turns on the plane of the glass, seen
 * through the picture's own camera, so it moves at any speed without a film of pictures. Rain lands on the glass and a
 * blade takes away exactly the drops it passes.
 *
 * Off: parked. Auto: light rain, a wipe now and then. Low: steady. High: hard rain, fast. Wash: two jets, then three wipes.
 */
internal class WiperScene {
    /** [h] turns a place on the glass (metres from the blade's own axle, along and across the parked blade) into the picture. */
    private class Blade(val h: FloatArray, val reach: Float, val near: Float, val top: Float, val x: Int, val y: Int, val file: String) {
        val to = Matrix().apply { setValues(h) }
        val back = Matrix().apply { to.invert(this) }
        fun at(along: Float, angle: Float): Offset {
            val u = along * cos(angle); val v = along * sin(angle); val w = h[6] * u + h[7] * v + h[8]
            return Offset((h[0] * u + h[1] * v + h[2]) / w, (h[3] * u + h[4] * v + h[5]) / w)
        }
        private val p = FloatArray(2)
        /** Distance from the axle and angle of a place in the picture. */
        fun polar(x: Float, y: Float): Pair<Float, Float> { p[0] = x; p[1] = y; back.mapPoints(p); return hypot(p[0], p[1]) to atan2(p[1], p[0]) }
        private val turn = Matrix(); private val whole = Matrix()
        /** The blade was drawn at [DRAWN]; this turns the picture of it to [angle]. */
        fun turned(angle: Float): Matrix { turn.setRotate(Math.toDegrees((angle - DRAWN).toDouble()).toFloat()); whole.set(back); whole.postConcat(turn); whole.postConcat(to); return whole }
    }
    private val blades = listOf(
        Blade(floatArrayOf(631.84008f, -246.73166f, 528.43834f, -117.54128f, -360.00151f, 568.08253f, .14974f, .18392f, 1f), .8666f, .3662f, 1.38f, 521, 221, "wipe_a"),
        Blade(floatArrayOf(706.44048f, -101.22155f, 198.86669f, -34.07193f, -396.98099f, 551.0473f, .10928f, .22433f, 1f), .8370f, .2052f, 1.22f, 185, 242, "wipe_b"),
    )
    private val glass = listOf(118f to 188f, 733f to 143f, 801f to 220f, 867f to 298f, 923f to 374f, 955f to 424f, 887f to 450f, 787f to 475f, 579f to 502f, 361f to 527f, 154f to 527f, 122f to 502f, 115f to 440f, 115f to 300f)
    private val pane = Path().apply { glass.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }
    private fun onGlass(x: Float, y: Float): Boolean { var c = false; var j = glass.lastIndex; for (i in glass.indices) { val (xi, yi) = glass[i]; val (xj, yj) = glass[j]; if (yi > y != yj > y && x < (xj - xi) * (y - yi) / (yj - yi) + xi) c = !c; j = i }; return c }

    private inner class Drop(r: Random) {
        val x: Float; val y: Float; val size: Float; val tall: Float
        val far = FloatArray(2); val turn = FloatArray(2)
        /** 0: not there; grows to 1 as it lands. [wait]: seconds of rain until it lands (again). */
        var a = 0f; var wait = r.nextFloat() * 2f
        init {
            var px: Float; var py: Float
            do { px = r.nextFloat() * 850 + 112; py = r.nextFloat() * 392 + 140 } while (!onGlass(px, py) || !onGlass(px - 8, py - 8) || !onGlass(px + 8, py + 8))
            x = px; y = py; val near = .55f + .75f * (y - 140) / 390f
            size = near * (1.8f + r.nextFloat() * r.nextFloat() * 6.6f); tall = 1f + r.nextFloat() * .45f
            blades.forEachIndexed { i, b -> val (d, t) = b.polar(x, y); far[i] = d; turn[i] = t }
        }
    }
    private val random = Random(7)
    private val drops = List(300) { Drop(random) }

    /** Where the blades are in their turn there and back, 0..1. */
    private var phase = 0f
    private var rest = 0f
    private var owed = 0
    private var washes = -1; private var wipes = -1
    private var spray = 0f; private var film = 0f; private var cleared = 0f
    private var rain = 0f
    private var clock = 0f
    private var lift = 0f

    /** One moment further. True while anything still moves. */
    fun step(mode: WiperMode, washEvents: Int, wipeEvents: Int, dt: Float): Boolean {
        clock += dt
        if (washes < 0) { washes = washEvents; wipes = wipeEvents }
        if (washEvents != washes) { washes = washEvents; spray = SPRAY; owed = 3; film = max(film, .01f) }
        if (wipeEvents != wipes) { wipes = wipeEvents; owed = max(owed, 1) }
        val want = when (mode) { WiperMode.OFF -> 0f; WiperMode.AUTO -> .34f; WiperMode.LOW -> .55f; WiperMode.HIGH -> 1f }
        rain += (want - rain) * min(1f, dt * 1.2f); if (rain < .004f && want == 0f) rain = 0f
        if (spray > 0f) { spray = max(0f, spray - dt); film = min(1f, film + dt * 1.7f); if (spray > .25f) cleared = 0f }

        val always = mode == WiperMode.LOW || mode == WiperMode.HIGH
        val was = lift
        // The jets first, then the blades. A wipe that has begun is always finished.
        val go = phase > 0f || owed > 0 && spray < SPRAY - .45f || always && spray == 0f || mode == WiperMode.AUTO && rest <= 0f && spray == 0f
        if (go) {
            phase += dt / if (mode == WiperMode.HIGH) .82f else 1.42f
            if (phase >= 1f) { if (owed > 0) owed--; phase = if (always || owed > 0) phase - 1f else 0f; rest = if (mode == WiperMode.AUTO) 2.3f else 0f }
        } else rest -= dt
        lift = (1f - cos(phase * 2 * PI.toFloat())) / 2f
        cleared = max(cleared, lift); if (cleared > .97f && spray == 0f) film = max(0f, film - dt * 2.2f)

        val wet = max(rain, if (spray > 0f) 1.6f else 0f)
        for (d in drops) {
            if (d.a > 0f) {
                for ((i, b) in blades.withIndex()) if (d.far[i] in b.near..b.reach + .012f) { val lo = min(was, lift) * b.top - .015f; val hi = max(was, lift) * b.top + .015f; if (was != lift && d.turn[i] in lo..hi) { d.a = 0f; d.wait = .15f + random.nextFloat() * 1.9f } }
                if (wet > 0f && d.a > 0f && d.a < 1f) d.a = min(1f, d.a + dt * 6f)
                // Dry weather: what the blades don't reach dries off.
                if (wet == 0f) { d.a -= dt * .3f; if (d.a <= 0f) { d.a = 0f; d.wait = random.nextFloat() * 2f } }
            } else if (wet > 0f) { d.wait -= dt * wet; if (d.wait <= 0f) d.a = .05f }
        }
        return go || rain > 0f || spray > 0f || film > 0f || mode != WiperMode.OFF || drops.any { it.a > 0f }
    }

    fun DrawScope.draw(a: Float) {
        // Wet and white after the jets, until a blade has passed.
        if (film > 0f) {
            val swept = Path()
            for (b in blades) {
                val t = cleared * b.top; if (t < .02f) continue; val n = 14
                for (k in 0..n) { val p = b.at(b.reach, t * k / n); if (k == 0) swept.moveTo(p.x, p.y) else swept.lineTo(p.x, p.y) }
                for (k in n downTo 0) { val p = b.at(b.near * .92f, t * k / n); swept.lineTo(p.x, p.y) }
                swept.close()
            }
            clipPath(pane) { clipPath(swept, ClipOp.Difference) { drawRect(Brush.verticalGradient(listOf(Color(0x40DCEBF5), Color(0x8CDCEBF5)), 180f, 527f), Offset(110f, 140f), Size(860f, 392f), alpha = film * a) } }
        }
        for (d in drops) if (d.a > 0f) {
            val o = d.a * a; val w = d.size * (.6f + .4f * d.a); val h = w * d.tall
            drawOval(Color(0xFF05080A), Offset(d.x - w, d.y - h + .8f), Size(2 * w, 2 * h), alpha = .34f * o)
            drawOval(Color(0xFFBFD3E0), Offset(d.x - w, d.y - h), Size(2 * w, 2 * h), alpha = .30f * o)
            drawOval(Color(0xFFE9F3FA), Offset(d.x - w * .72f, d.y + h * .18f), Size(1.44f * w, h * .66f), alpha = .30f * o)
            drawCircle(Color.White, w * .24f, Offset(d.x - w * .34f, d.y - h * .42f), alpha = .85f * o)
        }
        if (spray > 0f) jets(a)
        drawIntoCanvas { c ->
            val n = c.nativeCanvas; ink.alpha = (255 * a).toInt()
            for (b in blades) Pics.get(b.file)?.let { im -> n.save(); n.concat(b.turned(lift * b.top)); n.drawBitmap(im.asAndroidBitmap(), b.x.toFloat(), b.y.toFloat(), ink); n.restore() }
        }
        Pics.get("wipe_hood")?.let { drawImage(it, Offset(26f, 421f), alpha = a) }
        // The rain itself, falling between the camera and the car.
        if (rain > .05f) for (i in 0 until (54 * rain).toInt()) {
            val z = .5f + (i * 37 % 100) / 200f; val t = (clock * (1.5f + z) + i * .377f) % 1f; val x = (i * 211 % 1240) + 40f - 60 * t; val y = -60f + 820 * t; val l = 46f * z
            drawLine(Color.White, Offset(x, y), Offset(x - l * .08f, y + l), 1.3f * z, StrokeCap.Round, alpha = .13f * a * min(1f, rain * 1.5f))
        }
    }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** Two nozzles behind the bonnet's edge: each a flat fan of fine water that breaks up on the glass. */
    private fun DrawScope.jets(a: Float) {
        val on = min(1f, min((SPRAY - spray) / .16f, spray / .22f)) * a
        for ((nozzle, width) in JETS) {
            for (k in 0 until 9) {
                val f = (k - 4) / 4f; val shake = sin(clock * 23f + k * 1.7f); val end = Offset(nozzle.x + f * width, nozzle.y - 218f + 34f * f * f + 7f * shake); val mid = Offset(nozzle.x + f * width * .42f, nozzle.y - 128f)
                val p = Path().apply { moveTo(nozzle.x + f * 5, nozzle.y); quadraticTo(mid.x, mid.y, end.x, end.y) }
                drawPath(p, Brush.linearGradient(listOf(Color(0xD9F3FAFF), Color(0x80E9F5FC), Color(0x00E4F1FA)), nozzle, end), alpha = (.62f + .2f * shake) * on, style = Stroke(1.5f, cap = StrokeCap.Round))
            }
            val fan = Path().apply { moveTo(nozzle.x - 4, nozzle.y); lineTo(nozzle.x - width * .95f, nozzle.y - 190f); quadraticTo(nozzle.x, nozzle.y - 262f, nozzle.x + width * .95f, nozzle.y - 190f); lineTo(nozzle.x + 4, nozzle.y); close() }
            drawPath(fan, Brush.radialGradient(listOf(Color(0x70EAF5FC), Color(0x2EEAF5FC), Color(0x00EAF5FC)), nozzle, 262f), alpha = on)
        }
    }

    private companion object {
        const val DRAWN = .75f
        const val SPRAY = 1.25f
        val JETS = listOf(Offset(286f, 545f) to 104f, Offset(640f, 506f) to 112f)
    }
}
