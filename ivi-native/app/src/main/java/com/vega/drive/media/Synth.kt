package com.vega.drive.media

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Makes the demo tracks audible without shipping any music: each track's seed picks a key, a chord progression and a
 * groove, and this plays it live (pads, bass, arpeggio, soft drums). Runs on its own thread; [set] is thread-safe.
 */
class Synth {
    private val rate = 32_000
    @Volatile private var seed = 0
    @Volatile private var bpm = 96
    @Volatile private var playing = false
    @Volatile private var gain = 0.5f
    @Volatile private var startAt = 0L      // sample index to restart from after a seek or track change
    @Volatile private var changed = false
    @Volatile private var alive = true
    private var thread: Thread? = null

    fun set(seed: Int, bpm: Int, playing: Boolean, volume: Float, positionSeconds: Int) {
        if (seed != this.seed || bpm != this.bpm) { this.seed = seed; this.bpm = bpm; startAt = positionSeconds.toLong() * rate; changed = true }
        this.playing = playing
        this.gain = volume
        if (playing && thread == null) start()
    }

    fun release() { alive = false; thread?.interrupt(); thread = null }

    private fun start() {
        thread = Thread({ run() }, "drive-synth").apply { priority = Thread.MAX_PRIORITY; isDaemon = true; start() }
    }

    private fun run() {
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(minBuf, 4096 * 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return
        val buf = ShortArray(1024)
        var t = 0L
        var song = Song(seed, bpm)
        var level = 0f
        try {
            track.play()
            while (alive) {
                if (changed) { changed = false; song = Song(seed, bpm); t = startAt }
                val target = if (playing) gain else 0f
                if (!playing && level < 0.0005f) {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) { track.pause(); track.flush() }
                    Thread.sleep(40); continue
                }
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
                for (i in buf.indices) {
                    level += (target - level) * 0.0008f
                    val s = song.sample(t++, rate) * level
                    buf[i] = (tanh(s * 1.4) * 0.85 * Short.MAX_VALUE).toInt().toShort()
                }
                track.write(buf, 0, buf.size)
            }
        } catch (_: InterruptedException) {
        } finally {
            runCatching { track.stop() }; track.release()
        }
    }

    /** The music for one seed. Pure function of the sample index, so seeking is free. */
    private class Song(seed: Int, bpm: Int) {
        private val rnd = java.util.Random(seed.toLong())
        private val root = 45 + rnd.nextInt(8)                       // A2..E3
        private val minor = rnd.nextBoolean()
        private val progression: IntArray = (if (minor) listOf(intArrayOf(0, 8, 3, 10), intArrayOf(0, 5, 8, 7), intArrayOf(0, 10, 8, 10))
            else listOf(intArrayOf(0, 7, 9, 5), intArrayOf(9, 5, 0, 7), intArrayOf(0, 5, 7, 5)))[rnd.nextInt(3)]
        private val arpPattern = IntArray(8) { rnd.nextInt(4) }
        private val beat = 60.0 / bpm
        private val swing = rnd.nextFloat() * 0.08

        private fun hz(midi: Int) = 440.0 * 2.0.pow((midi - 69) / 12.0)

        private fun chord(bar: Long): IntArray {
            val deg = progression[(bar % 4).toInt()]
            val third = if (minor) (if (deg in intArrayOf(0, 5, 7)) 3 else 4) else (if (deg in intArrayOf(0, 5, 7)) 4 else 3)
            val r = root + deg
            return intArrayOf(r, r + third, r + 7, r + 12)
        }

        fun sample(n: Long, rate: Int): Double {
            val time = n.toDouble() / rate
            val beats = time / beat
            val bar = (beats / 4).toLong()
            val inBeat = beats - kotlin.math.floor(beats)
            val beatIdx = (beats.toLong() % 4).toInt()
            val c = chord(bar)
            var s = 0.0
            // pads: chord tones an octave up, slow swell per bar
            val barPos = (beats / 4) - bar
            val padEnv = (1 - exp(-barPos * 6)) * (0.75 + 0.25 * sin(2 * PI * barPos))
            for (k in 0 until 3) {
                val f = hz(c[k] + 12)
                s += 0.045 * padEnv * (sin(2 * PI * f * time) + 0.3 * sin(4 * PI * f * time + 0.5))
            }
            // bass on beats 1 and 3, plus a pickup on the "and" of 4
            val bassHit = beatIdx == 0 || beatIdx == 2 || (beatIdx == 3 && inBeat > 0.5)
            if (bassHit) {
                val tb = if (beatIdx == 3) (inBeat - 0.5) * beat else inBeat * beat
                val f = hz(c[0] - 12)
                s += 0.2 * exp(-tb * 3.2) * (sin(2 * PI * f * time) + 0.25 * sin(4 * PI * f * time))
            }
            // arpeggio in eighths
            val eighth = beats * 2
            val e = (eighth - kotlin.math.floor(eighth)) * beat / 2
            val note = c[arpPattern[(eighth.toLong() % 8).toInt()]] + 24
            s += 0.05 * exp(-e * 7) * sin(2 * PI * hz(note) * time)
            // kick on 1 and 3
            if (beatIdx == 0 || beatIdx == 2) {
                val tk = inBeat * beat
                val f = 45 + 80 * exp(-tk * 30)
                s += 0.32 * exp(-tk * 9) * sin(2 * PI * f * tk)
            }
            // hat on the off-beats (with a little swing)
            val off = inBeat - (0.5 + swing)
            if (off in 0.0..0.1) {
                val noise = (((n * 1103515245L + 12345L) shr 16) and 0x7fff) / 16384.0 - 1.0
                s += 0.035 * exp(-off * beat * 60) * noise
            }
            return s
        }
    }
}
