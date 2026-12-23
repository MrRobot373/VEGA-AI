package com.gemai.gemvoice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import java.util.Random

/** The cheap check that lets the noise remover sleep while nobody speaks: quiet in steady noise, awake as soon as there is a voice. */
class VoiceGateTest {
    private val rate = 16000

    /** A car on the road: loud rumble below 150 Hz and a weaker, steady hiss from the vents. */
    private fun car(seconds: Double, seed: Long, hiss: Double = .004): FloatArray {
        val r = Random(seed); var a = 0.0; var b = 0.0
        return FloatArray((seconds * rate).toInt()) { a += .03 * (r.nextGaussian() - a); b += .03 * (a - b); (b * .6 + r.nextGaussian() * hiss).toFloat() }
    }

    /** Something like a voice: a 140 Hz buzz with its overtones up to 2.5 kHz, in syllables of a fifth of a second. */
    private fun voice(into: FloatArray, from: Double, seconds: Double, loud: Double) {
        val o = (from * rate).toInt()
        for (i in 0 until (seconds * rate).toInt()) { val t = i / rate.toDouble(); var s = 0.0; for (h in 1..18) s += sin(2 * PI * 140 * h * t) / h; into[o + i] += (s * loud * (.55 + .45 * sin(2 * PI * 5 * t))).toFloat() }
    }

    private fun awake(x: FloatArray, g: VoiceGate = VoiceGate()) = (0 until x.size / 512).map { g.voice(x.copyOfRange(it * 512, it * 512 + 512)) }

    @Test fun `sleeps through a steady cabin`() {
        for (seed in 1L..5L) { val on = awake(car(20.0, seed)).drop(10); assertTrue("awake ${on.count { it }} of ${on.size}", on.count { it } < on.size / 10) }
    }

    @Test fun `wakes within a tenth of a second and stays for the words`() {
        for (seed in 1L..5L) {
            val x = car(8.0, seed); voice(x, 4.0, 1.5, .02); val on = awake(x); val at = 4 * rate / 512
            assertTrue("not awake after a tenth of a second", on.subList(at, at + 4).any { it })
            assertTrue("asleep in the middle of the words", on.subList(at + 4, at + 46).all { it })
            assertFalse("still awake long after", on.last())
        }
    }

    @Test fun `hears a voice in a silent car and right at the start`() {
        val x = FloatArray(3 * rate); voice(x, .3, 1.0, .01); assertTrue(awake(x).subList(9, 16).any { it })
    }

    @Test fun `gets used to a fan that is turned up`() {
        val x = car(6.0, 1) + car(14.0, 2, hiss = .02); val on = awake(x); val at = 6 * rate / 512
        assertTrue(on.subList(at, at + 6).any { it }); assertTrue("the louder fan keeps it awake", on.drop(at + 90).count { it } < 45)
    }

    @Test fun `starts afresh after a reset`() { val g = VoiceGate(); awake(car(3.0, 3), g); g.reset(); assertFalse(awake(FloatArray(rate), g).any { it }) }

    @Test fun `tells a quiet car from a noisy one`() {
        val quiet = FloatArray(2 * rate); voice(quiet, .3, 1.4, .02); val r = Random(1); val hum = FloatArray(quiet.size) { quiet[it] + (r.nextGaussian() * .0004).toFloat() }
        val road = car(2.0, 4, hiss = .02); for (i in road.indices) road[i] += quiet[i]
        assertTrue(VoiceGate.voiceAboveNoise(hum, quiet) > VoiceGate.NOISY + 5); assertTrue(VoiceGate.voiceAboveNoise(road, quiet) < VoiceGate.NOISY)
        // Rumble alone doesn't count: the recognisers don't mind it.
        val rumble = car(2.0, 5, hiss = 0.0); for (i in rumble.indices) rumble[i] = rumble[i] / 4 + quiet[i]
        assertTrue(VoiceGate.voiceAboveNoise(rumble, quiet) > VoiceGate.NOISY)
    }
}
