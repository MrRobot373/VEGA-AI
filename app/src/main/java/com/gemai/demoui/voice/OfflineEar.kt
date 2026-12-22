package com.gemai.demoui.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import android.os.SystemClock
import android.util.Log
import com.gemai.gemvoice.Endpoint
import com.gemai.gemvoice.Wake
import com.gemai.gemvoice.nlu.AsrRepair
import com.gemai.gemvoice.nlu.DevaEnglish
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import kotlin.math.sqrt

/**
 * Gem's offline ear: no network, nothing leaves the car.
 *
 * - **Silero VAD** hears where speech starts and ends. With loud fan noise a loudness threshold cut 38 of 45 test
 *   sentences short; this gets 44 of 45 right.
 * - **AI4Bharat IndicConformer** (Hindi, 137 MB, MIT) writes everything in Devanagari. English in it is turned back into
 *   English by [DevaEnglish], and Gem picks the reading that makes sense.
 * - **Whisper tiny.en** (103 MB, MIT) is asked only when neither reading makes enough sense.
 *
 * The first pause is transcribed straight away: a command that is already complete is answered without waiting out the
 * rest of the silence, and one that has clearly only paused ("AC ka temperature ...") gets longer. Google's online recogniser stays the default while the car is online.
 */
class OfflineEar(context: Context) {
    private val ctx = context.applicationContext
    @Volatile var ready = false; private set
    @Volatile var failed: String? = null; private set
    @Volatile var level = 0f; private set
    @Volatile private var running = false
    private var hindi: OfflineRecognizer? = null
    private var english: OfflineRecognizer? = null
    private var vad: Vad? = null
    /** One user of the microphone and the recognisers at a time (a command, or the wait for "Hey Gem"). */
    private val turn = java.util.concurrent.locks.ReentrantLock()

    /** What Gem does with a transcript (set by the controller; called on the listening thread). */
    interface Judge {
        /** Gem can act on this as it stands. */
        fun understood(text: String): Boolean
        /** How much sense it makes, 0 to 1. */
        fun sense(text: String): Double
        /** Which of these readings of the same speech to use. */
        fun pick(heard: List<String>): Int
    }

    /** The words, and where the time went (ms): speaking, waiting for the end, IndicConformer, Whisper. */
    data class Heard(val text: String, val speechMs: Long, val waitMs: Long, val hindiMs: Long, val englishMs: Long, val ear: String, val alternatives: List<String> = emptyList(), val pcm: FloatArray? = null)

    /** True when the files were bundled into this build (fetch_ear.sh ran). */
    val bundled: Boolean by lazy {
        runCatching { ctx.assets.list("ear/hi")?.contains("model.int8.onnx") == true && ctx.assets.list("ear")?.contains("silero_vad.onnx") == true }.getOrDefault(false)
    }

    /** Loads everything on a background thread (a second or two); [onDone] runs on that thread. */
    fun load(threads: Int = 2, onDone: (Boolean) -> Unit = {}) {
        if (ready || !bundled) { onDone(ready); return }
        Thread({
            try {
                val am = ctx.assets
                val feat = FeatureConfig(sampleRate = RATE, featureDim = 80, dither = 0f)
                hindi = OfflineRecognizer(am, OfflineRecognizerConfig(featConfig = feat,
                    modelConfig = OfflineModelConfig(nemo = OfflineNemoEncDecCtcModelConfig(model = "ear/hi/model.int8.onnx"),
                        tokens = "ear/hi/tokens.txt", numThreads = threads, debug = false, provider = "cpu")))
                vad = Vad(am, VadModelConfig(sileroVadModelConfig = SileroVadModelConfig(model = "ear/silero_vad.onnx", threshold = 0.5f,
                    minSilenceDuration = 0.1f, minSpeechDuration = 0.15f, windowSize = WINDOW), sampleRate = RATE, numThreads = 1, provider = "cpu"))
                // The English reader's word list, so the first command doesn't pay for loading it.
                DevaEnglish.bundled?.english("ओपन द विंडो")
                // The first decode is the slow one (memory, caches): do it now, on silence.
                decode(hindi!!, FloatArray(RATE))
                ready = true
                english = OfflineRecognizer(am, OfflineRecognizerConfig(featConfig = feat,
                    modelConfig = OfflineModelConfig(whisper = OfflineWhisperModelConfig(encoder = "ear/en/tiny.en-encoder.int8.onnx",
                        decoder = "ear/en/tiny.en-decoder.int8.onnx", language = "en", task = "transcribe"),
                        tokens = "ear/en/tiny.en-tokens.txt", numThreads = threads, debug = false, provider = "cpu")))
            } catch (t: Throwable) {
                if (!ready) failed = t.message ?: t.javaClass.simpleName
                Log.w(TAG, "offline ear failed to load", t)
            }
            onDone(ready)
        }, "gem-ear-load").apply { priority = Thread.MIN_PRIORITY }.start()
    }

    /** Listens for one command and writes it down. Blocking: call from a background thread. Null: nobody spoke. */
    fun hear(judge: Judge): Heard? {
        if (!ready) return null
        running = false                 // a wait for "Hey Gem" gives up the microphone
        turn.lock()
        try {
            var early: Pair<String, Int>? = null; var hindiMs = 0L
            fun hindi(pcm: FloatArray): String { val t = SystemClock.elapsedRealtime(); return decode(hindi!!, pcm).also { hindiMs += SystemClock.elapsedRealtime() - t } }
            val clip = record(MAX_SEC, END_MS, GIVE_UP_MS) { soFar ->
                // A pause: if what was said is already a whole command, stop here.
                val t = hindi(soFar); early = t to soFar.size
                val eng = DevaEnglish.bundled?.english(AsrRepair.fix(t))
                when {
                    Endpoint.evaluate(eng ?: t, Endpoint.STABLE_MS) { judge.understood(it) } == Endpoint.Decision.COMMIT && judge.sense(eng ?: t) >= CLEAR -> 0
                    Endpoint.unfinished(eng ?: t) -> THINKING_MS
                    else -> END_MS
                }
            } ?: return null
            val hi = early?.takeIf { it.second == clip.pcm.size }?.first ?: hindi(clip.pcm)
            // Two readings of the same sounds: as Hindi, and as English spelled out in Hindi letters.
            val eng = DevaEnglish.bundled?.english(AsrRepair.fix(hi)).orEmpty()
            var options = listOf(eng, hi).filter { it.isNotBlank() }
            var text = if (options.isEmpty()) "" else options[judge.pick(options)]
            var ear = if (text == eng && eng.isNotEmpty()) "IndicConformer (English)" else "IndicConformer"
            var englishMs = 0L
            val w = english
            if (w != null && (text.isBlank() || judge.sense(text) < CLEAR)) {
                val t = SystemClock.elapsedRealtime()
                val en = decode(w, clip.pcm).takeUnless { NOT_SPEECH.matches(it) }.orEmpty()
                englishMs = SystemClock.elapsedRealtime() - t
                if (en.isNotBlank()) {
                    options = options + en
                    options[judge.pick(options)].let { if (it == en) { text = en; ear = "Whisper tiny.en" } }
                }
            }
            return Heard(text, clip.pcm.size * 1000L / RATE, clip.waitMs, hindiMs, englishMs, ear, options, clip.pcm)
        } finally { turn.unlock() }
    }

    /**
     * Waits for "Hey Gem" (blocking, until [stop]). Only speech is looked at, and of a long stretch (music, a
     * conversation) only the first two seconds, so an idle cabin costs next to nothing. Returns what was said after the
     * name, blank when nothing was, or null when stopped.
     */
    fun waitForName(judge: Judge): String? {
        if (!ready || !turn.tryLock()) return null
        try {
            waiting = true
            // A command waiting for the microphone always goes first.
            fun open() = waiting && !turn.hasQueuedThreads()
            while (open()) {
                val clip = record(MAX_SEC, 450, Int.MAX_VALUE, keepOpen = { open() }) { 450 } ?: return null
                if (!open()) return null
                val start = decode(hindi!!, if (clip.pcm.size > NAME_SAMPLES) clip.pcm.copyOf(NAME_SAMPLES) else clip.pcm)
                if (Wake.after(start) == null) continue
                val all = if (clip.pcm.size > NAME_SAMPLES) decode(hindi!!, clip.pcm) else start
                val rest = Wake.after(all) ?: Wake.after(start)!!
                val eng = DevaEnglish.bundled?.english(AsrRepair.fix(rest)).orEmpty()
                val options = listOf(eng, rest).filter { it.isNotBlank() }
                return if (options.isEmpty()) "" else options[judge.pick(options)]
            }
            return null
        } finally { waiting = false; turn.unlock() }
    }
    @Volatile private var waiting = false

    fun stop() { running = false; waiting = false }

    private fun decode(r: OfflineRecognizer, pcm: FloatArray): String {
        val s = r.createStream()
        try { s.acceptWaveform(pcm, RATE); r.decode(s); return r.getResult(s).text.trim() } finally { s.release() }
    }

    private class Clip(val pcm: FloatArray, val waitMs: Long)

    /**
     * Records until [quietMs] after the last speech (or [maxSec]). At each pause of [PAUSE_MS], [wait] is asked once how
     * long a silence ends the command, given the words so far (0: they are complete, stop now); the microphone's own
     * buffer keeps recording meanwhile.
     */
    @SuppressLint("MissingPermission")
    private fun record(maxSec: Int, quietMs: Int, giveUpMs: Int, keepOpen: () -> Boolean = { running }, wait: (FloatArray) -> Int): Clip? {
        val v = vad ?: return null
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        fun open(src: Int) = AudioRecord(src, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE * 2 * 2))   // 2 s
        var rec = open(MediaRecorder.AudioSource.VOICE_RECOGNITION)
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); rec = open(MediaRecorder.AudioSource.MIC) }   // some head units only offer the plain microphone
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return null }
        val ns = if (NoiseSuppressor.isAvailable()) runCatching { NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = false } }.getOrNull() else null   // the recogniser prefers the raw sound
        val ring = FloatArray(PREROLL); var ringN = 0
        val out = FloatArray(maxSec * RATE); var n = 0
        val buf = ShortArray(WINDOW); val win = FloatArray(WINDOW)
        var heard = false; var lastSpeech = 0; var asked = -1; var total = 0L; var ends = quietMs
        v.reset(); v.clear(); running = true; rec.startRecording()
        try {
            while (running && keepOpen()) {
                val k = rec.read(buf, 0, WINDOW); if (k <= 0) { if (k < 0) return null; continue }
                var e = 0.0; for (i in 0 until k) { win[i] = buf[i] / 32768f; e += win[i] * win[i] }
                total += k; level = (sqrt(e / k) * 12).toFloat().coerceIn(0f, 1f)
                if (k == WINDOW) v.acceptWaveform(win)
                val speech = v.isSpeechDetected(); while (!v.empty()) v.pop()
                if (!heard) {
                    if (speech) { heard = true; val m = minOf(ringN, PREROLL); for (i in 0 until m) out[i] = ring[(ringN - m + i) % PREROLL]; n = m }
                    else { for (i in 0 until k) ring[(ringN + i) % PREROLL] = win[i]; ringN += k; if (ringN > PREROLL * 1000) ringN = PREROLL + ringN % PREROLL
                        if (total * 1000 / RATE >= giveUpMs) return null; continue }
                }
                val room = minOf(k, out.size - n); System.arraycopy(win, 0, out, n, room); n += room
                if (speech) lastSpeech = n
                val quiet = (n - lastSpeech) * 1000 / RATE
                if (n >= out.size || quiet >= ends) break
                if (quiet >= PAUSE_MS && asked != lastSpeech) { asked = lastSpeech; ends = wait(out.copyOf(minOf(n, lastSpeech + TAIL))); if (ends == 0) break }
            }
        } finally { runCatching { rec.stop() }; runCatching { ns?.release() }; rec.release(); level = 0f }
        if (!heard || !running) return null
        val end = minOf(n, lastSpeech + TAIL)
        return Clip(out.copyOf(end), (n - lastSpeech) * 1000L / RATE)
    }

    fun release() { stop(); Thread({ turn.lock(); try { ready = false; hindi?.release(); english?.release(); vad?.release(); hindi = null; english = null; vad = null } finally { turn.unlock() } }, "gem-ear-release").start() }

    companion object {
        const val TAG = "GemEar"
        private const val RATE = 16000
        private const val WINDOW = 512
        private const val MAX_SEC = 12
        /** Silence that ends a command, the shorter pause at which Gem checks whether it is complete, and giving up on silence. */
        private const val END_MS = 800
        /** The silence allowed in the middle of a sentence, while the driver looks for the word or at the road. */
        private const val THINKING_MS = 1600
        private const val PAUSE_MS = 320
        private const val GIVE_UP_MS = 6000
        private const val PREROLL = 4800          // 300 ms before speech was noticed
        private const val TAIL = 3200             // 200 ms after it ended
        private const val NAME_SAMPLES = 35200    // 2.2 s
        /** Sense above which a reading is clear enough not to ask the second ear. */
        private const val CLEAR = 0.6
        /** Whisper's way of saying it heard no words. */
        private val NOT_SPEECH = Regex("^\\W*(?:\\[.*]|\\(.*\\)|you|thank you\\.?|thanks for watching.*|bye\\.?)?\\W*$", RegexOption.IGNORE_CASE)
    }
}
