package com.gemai.demoui.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** Gem's own voice from the loudspeaker is not an interruption; somebody else's is. */
class EchoGuardTest {
    /** Something like speech: syllables of many tones, stronger where a vowel would have them, and pauses. */
    private fun voice(seed: Long, sec: Double, pitch: Double): FloatArray {
        val r = Random(seed); val n = (sec * 16000).toInt(); val o = FloatArray(n); var i = 0; var turn = 0.0
        while (i < n) {
            val len = (1600 + r.nextInt(2600)).coerceAtMost(n - i); val rest = if (r.nextInt(4) == 0) 1600 else 300; val p = pitch * (.9 + r.nextDouble() * .25)
            val f = listOf(300.0 + r.nextInt(500) to 200.0, 900.0 + r.nextInt(1500) to 320.0, 2400.0 + r.nextInt(900) to 700.0)
            val tones = DoubleArray(48) { 160.0 + r.nextInt(5600) }; val loud = tones.map { x -> .06 + f.withIndex().sumOf { (k, a) -> val d = (x - a.first) / a.second; (1.0 - .3 * k) / (1 + d * d) } }
            for (k in 0 until len) { turn += p / 16000; var s = 0.0; for (h in tones.indices) s += loud[h] * sin(2 * PI * tones[h] * (i + k) / 16000 + h); o[i + k] = (s * .06 * (1 + .6 * sin(2 * PI * turn)) * sin(PI * k / len)).toFloat() }
            i += len + rest
        }
        return o
    }
    private fun room(x: FloatArray, late: Int, seed: Long): FloatArray {
        val r = Random(seed); val h = FloatArray(700) { if (it == 20) 1f else if (it < 20) 0f else (r.nextGaussian() * .1 * exp(-it / 260.0)).toFloat() }
        val o = FloatArray(x.size + late + h.size); for (j in h.indices) if (h[j] != 0f) for (i in x.indices) o[i + j + late] += x[i] * h[j]; return o
    }
    private fun level(x: FloatArray, to: Double): FloatArray { val e = sqrt(x.sumOf { (it * it).toDouble() } / x.size); return FloatArray(x.size) { (x[it] * to / e).toFloat() } }
    private fun energy(v: FloatArray) = v.sumOf { (it * it).toDouble() }
    private fun shorts(x: FloatArray) = ShortArray(x.size) { (x[it] * 20000).coerceIn(-32000f, 32000f).toInt().toShort() }

    /** The sample at which the guard noticed somebody, or -1. */
    private fun run(g: EchoGuard, gem: FloatArray, mic: FloatArray, seed: Long): Int {
        g.reset(); val s = shorts(gem); var i = 0
        while (i < s.size) { val k = minOf(3000, s.size - i); g.own(s.copyOfRange(i, i + k), k, 16000); i += k }
        g.begin(); val r = Random(seed); var at = 0
        while (at + 512 <= mic.size) { if (g.hear(FloatArray(512) { mic[at + it] + (r.nextGaussian() * .004).toFloat() })) return at + 512; at += 512 }
        return -1
    }

    @Test fun `Gem alone goes on, the driver stops it`() {
        var caught = 0; var wrong = 0; var late = 0
        for (cabin in 0L until 4L) {
            val g = EchoGuard(); val delay = 1500 + (cabin * 900).toInt()
            for (i in 0L until 4L) { val gem = voice(cabin * 10 + i, 6.0, 205.0); if (run(g, gem, level(room(gem, delay, cabin), .05), i) >= 0) wrong++ }
            for (i in 0L until 4L) {
                val gem = voice(cabin * 10 + i + 5, 6.0, 205.0); val m = level(room(gem, delay, cabin), .05); val from = 36_000 + (i * 3000).toInt()
                val me = level(room(voice(900 + i + cabin * 7, 2.0, 118.0), 0, 77), .10); for (k in me.indices) if (from + k < m.size) m[from + k] += me[k]
                when (run(g, gem, m, i)) { in 0 until from -> wrong++; in from until from + 12_800 -> caught++; -1 -> Unit; else -> late++ }
            }
        }
        assertEquals("stopped for nothing", 0, wrong); assertTrue("noticed $caught of 16, $late late", caught >= 12)
    }

    @Test fun `Gem's part is taken out of what was said`() {
        val g = EchoGuard(); for (i in 0L until 3L) { val gem = voice(i, 6.0, 205.0); run(g, gem, level(room(gem, 2400, 3), .05), i) }
        val gem = voice(8, 6.0, 205.0); val m = level(room(gem, 2400, 3), .05); g.reset(); val s = shorts(gem); g.own(s, s.size, 16000); g.begin(); g.hear(m, 80_128)
        val x = m.copyOfRange(80_128 - 12_800, 80_128); val y = g.without(x)
        assertEquals(x.size, y.size); assertTrue("from ${energy(x)} to ${energy(y)}", energy(y) < energy(x) * .35)
    }

    @Test fun `without the speech engine's sound nothing is claimed`() {
        val g = EchoGuard(); g.reset(); g.begin(); val v = voice(5, 5.0, 120.0); var i = 0
        while (i + 512 <= v.size) { assertFalse(g.hear(v.copyOfRange(i, i + 512))); i += 512 }
    }

    @Test fun `back and forth through the transform`() {
        val r = Random(1); val a = FloatArray(512) { r.nextFloat() - .5f }; val re = a.copyOf(); val im = FloatArray(512)
        EchoGuard.fft(re, im, false); EchoGuard.fft(re, im, true); for (i in a.indices) assertEquals(a[i], re[i], 1e-4f)
    }

    @Test fun `what makes Gem quiet, and what is only its echo`() {
        for (s in listOf("stop", "Gem stop", "bas", "bas karo", "chup", "ruko", "बस करो", "that's enough", "okay stop", "wait")) assertTrue(s, EchoGuard.wantsQuiet(s))
        for (s in listOf("stop the music", "bas ek baar chalao", "wait for me at home", "open the window", "stop navigation")) assertFalse(s, EchoGuard.wantsQuiet(s))
        val r = "Your fuel is at 45 percent, enough for about 310 kilometres."
        assertTrue(EchoGuard.ownWords("fuel is at 45 percent enough", r)); assertFalse(EchoGuard.ownWords("open the driver window", r)); assertFalse("too few words to tell", EchoGuard.ownWords("about fuel", r))
    }

    @Test fun `goes on from the sentence it was in`() {
        val t = "The tank is half full. That is enough for 310 kilometres. Shall I look for a pump?"
        assertEquals(t, EchoGuard.rest(t, 5)); assertEquals("That is enough for 310 kilometres. Shall I look for a pump?", EchoGuard.rest(t, 30)); assertEquals("Shall I look for a pump?", EchoGuard.rest(t, 70)); assertEquals("", EchoGuard.rest("", 4))
    }
}
