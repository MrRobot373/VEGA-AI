package com.gemai.gemvoice

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin

/**
 * Might somebody be speaking? A very cheap look at each 32 ms of sound, to decide whether the noise remover and the speech
 * detector need to run at all while Gem waits for its name.
 *
 * In a moving car 99% of the noise is rumble below 150 Hz, where a voice has nothing. That part is filtered away; what is
 * left is compared with the quietest it has been over the last second and a half. In recordings from inside cars this is
 * awake 5% of the time while nobody speaks, and it noticed every one of 120 commands, 4 to 10 dB above the noise.
 */
class VoiceGate(private val up: Double = 3.0, private val hold: Int = 30) {
    private val b0: Double; private val b1: Double; private val b2: Double; private val a1: Double; private val a2: Double
    init { val w = 2 * PI * 350 / 16000; val a = sin(w) / 2 / 0.7071; val c = cos(w); b0 = (1 + c) / 2 / (1 + a); b1 = -(1 + c) / (1 + a); b2 = b0; a1 = -2 * c / (1 + a); a2 = (1 - a) / (1 + a) }
    private val z = DoubleArray(4)
    private val levels = DoubleArray(MEMORY); private var n = 0
    private var awake = 0

    /** One window of sound (512 samples at 16 kHz). True from the first sign of a voice until about a second after the last. */
    fun voice(win: FloatArray): Boolean {
        var e = 0.0
        for (s in win) {
            var v = s.toDouble()
            for (k in 0..2 step 2) { val o = b0 * v + z[k]; z[k] = b1 * v - a1 * o + z[k + 1]; z[k + 1] = b2 * v - a2 * o; v = o }
            e += v * v
        }
        val level = 10 * log10(e / win.size + 1e-10); val before = if (n == 0) level else levels[(n - 1) % MEMORY]
        levels[n % MEMORY] = level; n++
        if (n >= 4 && (level + before) / 2 > floor() + up) awake = hold else if (awake > 0) awake--
        return awake > 0
    }

    /** The quieter end of the last second and a half, over three windows at a time so that one odd click doesn't set it. */
    private fun floor(): Double {
        val m = minOf(n, MEMORY); fun at(i: Int) = levels[(n - m + i) % MEMORY]
        val l = DoubleArray(m) { i -> val from = maxOf(0, i - 2); var s = 0.0; for (j in from..i) s += at(j); s / (i - from + 1) }
        l.sort(); return l[m / 5]
    }

    fun reset() { z.fill(0.0); n = 0; awake = 0 }

    companion object {
        private const val MEMORY = 50
        /** [voiceAboveNoise] below this is a car with the engine, the road or the fan to be heard; 19 of 20 clips fall on the right side. */
        const val NOISY = 2.0

        /**
         * By how many decibels the voice stands above what the noise remover took out of [raw], leaving out the rumble that
         * no recogniser minds: some 16 in a quiet room, -3 on the road, -9 with the fan at full speed as well.
         */
        fun voiceAboveNoise(raw: FloatArray, clean: FloatArray): Double {
            var voice = 1e-9; var noise = 1e-9; var a = 0.0; var b = 0.0; var a0 = 0.0; var b0 = 0.0
            for (i in raw.indices) {
                val v = clean[i].toDouble(); val n = raw[i] - v
                a = HIGH * (a + v - a0); a0 = v; b = HIGH * (b + n - b0); b0 = n
                voice += a * a; noise += b * b
            }
            return 10 * log10(voice / noise)
        }
        private const val HIGH = 0.879   // a first-order high-pass at 350 Hz
    }
}
