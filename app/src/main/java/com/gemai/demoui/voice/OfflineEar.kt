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
import com.gemai.gemvoice.GemBrain
import com.gemai.gemvoice.Wake
import com.gemai.gemvoice.nlu.AsrRepair
import com.gemai.gemvoice.nlu.DevaEnglish
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.sqrt

/**
 * Gem's offline ear: no network, nothing leaves the car.
 *
 * - **Silero VAD** hears where speech starts and ends. With loud fan noise a loudness threshold cut 38 of 45 test
 *   sentences short; this gets 44 of 45 right.
 * - **AI4Bharat IndicConformer** (Hindi, 137 MB, MIT) hears every command first. It writes everything in Devanagari;
 *   English in it is turned back into English by [DevaEnglish]. When what it wrote is clearly a command, that is that.
 * - Otherwise two more listen to the same words, side by side, while Gem waits out the pause:
 *   **Udgam Labs Shruti** (54 MB, Apache 2.0) for Hindi and English in one sentence: on 212 recordings of people talking
 *   that way it got 11.5% of the letters wrong, IndicConformer 15.5%. **NVIDIA Parakeet 110M** (136 MB, CC BY 4.0) for
 *   English: of short sentences by 74 Indian speakers it wrote 66% without a mistake, Whisper tiny.en 37%.
 *   Gem then weighs what makes sense and what they agree on, and asks when they don't.
 * - Before it asks, Parakeet listens a second time, with silence around the words. Of short commands by real speakers it
 *   had right 73% of those it wrote the same way twice, and 16% of the others: the same twice is believed.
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
    /** The two that are asked when the first isn't sure; each has its own thread, so they work side by side. */
    private class Second(val name: String, val ear: OfflineRecognizer) { val thread = Executors.newSingleThreadExecutor { r -> Thread(r, "gem-ear-$name").apply { isDaemon = true } } }
    @Volatile private var mixed: Second? = null
    @Volatile private var english: Second? = null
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
        /** The same when several recognisers listened: one list of readings for each of them; [steady]: those that wrote the same twice. */
        fun weigh(ears: List<List<String>>, steady: Set<Int> = emptySet()): GemBrain.Choice
        /** Too little was said for one recogniser to be sure of it. */
        fun tooShortToBeSure(text: String): Boolean
    }

    /**
     * The words, and where the time went (ms): speaking, waiting for the end, IndicConformer, and waiting for the other
     * two. [alone]: the recognisers disagree, so Gem had better ask.
     */
    data class Heard(val text: String, val speechMs: Long, val waitMs: Long, val hindiMs: Long, val othersMs: Long, val ear: String, val alternatives: List<String> = emptyList(),
        val pcm: FloatArray? = null, val alone: Boolean = false)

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
                mixed = second("Shruti") { OfflineRecognizer(am, shruti(threads, feat)) }
                // About 240 MB in use: left out on head units with 4 GB or less.
                val mem = android.app.ActivityManager.MemoryInfo().also { (ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(it) }
                if (mem.totalMem > ROOMY) english = second("Parakeet") { OfflineRecognizer(am, parakeet(threads, feat)) }
            } catch (t: Throwable) {
                if (!ready) failed = t.message ?: t.javaClass.simpleName
                Log.w(TAG, "offline ear failed to load", t)
            }
            onDone(ready)
        }, "gem-ear-load").apply { priority = Thread.MIN_PRIORITY }.start()
    }

    /** One of the two extra ears, warmed up; null when it won't load (Gem then manages without it). */
    private fun second(name: String, make: () -> OfflineRecognizer): Second? =
        runCatching { Second(name, make()).also { decode(it.ear, FloatArray(RATE)) } }.onFailure { Log.w(TAG, "$name failed to load", it) }.getOrNull()

    /** What the other two make of [pcm], under way on their own threads: Shruti's words, then Parakeet's (blank from one that isn't there). */
    private inner class Asked(val pcm: FloatArray) {
        @Volatile private var dropped = false
        private val work: List<Future<String>?> = listOf(mixed, english).map { s -> s?.run { thread.submit(Callable { if (dropped) "" else decode(ear, pcm) }) } }
        /** Parakeet once more, with silence around the words, straight after the first time: ready by the time Gem would answer. */
        private val again: Future<String>? = english?.takeIf { pcm.size <= SHORT }?.run { thread.submit(Callable { if (dropped) "" else decode(ear, FloatArray(pcm.size + 2 * HUSH).also { System.arraycopy(pcm, 0, it, HUSH, pcm.size) }) }) }
        val any get() = work.any { it != null }
        private val finished get() = work.count { it?.isDone != false } + if (again?.isDone == true) 1 else 0
        val done get() = work.all { it?.isDone != false }
        /** The ears that wrote the same both times ([wait]: until that is known). */
        fun steady(wait: Boolean): Set<Int> {
            val r = again ?: return emptySet()
            if (!wait && !r.isDone) return emptySet()
            val second = runCatching { r.get() }.getOrNull().orEmpty()
            return if (GemBrain.sameWords(answers().getOrElse(1) { "" }, second)) setOf(2) else emptySet()
        }
        private var seen = work.count { it == null }
        /** Has another one finished since the last look? */
        fun news(): Boolean = (finished > seen).also { if (it) seen = finished }
        /** They went on talking: what hasn't been started needn't be. */
        fun drop() { dropped = true }
        /** Shruti's words, then Parakeet's: blank from one that isn't there or isn't done. */
        fun answers(): List<String> = work.map { f -> if (f?.isDone == true) runCatching { f.get() }.getOrNull().orEmpty() else "" }
        /** Has one of those that are done heard the same command as the first ear, clearly enough to act on? */
        fun settled(judge: Judge, first: List<String>, strip: (String) -> String = { it }, whole: (String) -> Boolean): Boolean {
            val ears = listOf(first) + answers().map { readings(strip(it)) }
            if (first.isEmpty() || ears.drop(1).all { it.isEmpty() }) return false
            var c = judge.weigh(ears)
            if (c.alone) steady(wait = false).takeIf { it.isNotEmpty() }?.let { c = judge.weigh(ears, it) }
            val t = ears.getOrNull(c.ear)?.getOrNull(c.reading).orEmpty()
            return !c.alone && judge.sense(t) >= SURE && whole(t)
        }
    }

    /** One recogniser's words as they stand, after the English behind them when they are English in Hindi letters. */
    private fun readings(t: String): List<String> = listOf(DevaEnglish.bundled?.english(AsrRepair.fix(t)).orEmpty(), t).filter { it.isNotBlank() }

    /** Listens for one command and writes it down. Blocking: call from a background thread. Null: nobody spoke. */
    fun hear(judge: Judge): Heard? {
        if (!ready) return null
        running = false                 // a wait for "Hey Gem" gives up the microphone
        turn.lock()
        try {
            var early: Pair<String, Int>? = null; var asked: Asked? = null; var hindiMs = 0L
            fun hindi(pcm: FloatArray): String { val t = SystemClock.elapsedRealtime(); return decode(hindi!!, pcm).also { hindiMs += SystemClock.elapsedRealtime() - t } }
            val clip = record(MAX_SEC, END_MS, GIVE_UP_MS, enough = {
                // Still quiet, and another ear has just finished: if it heard the same whole command, there is nothing left to wait for.
                val o = asked; val e = early
                o != null && e != null && o.news() && o.settled(judge, readings(e.first)) { t -> Endpoint.evaluate(t, Endpoint.STABLE_MS) { judge.understood(it) } == Endpoint.Decision.COMMIT }
            }) { soFar ->
                // A pause: if what was said is already a whole command, stop here. If not, ask the other two meanwhile.
                asked?.drop(); asked = null
                val t = hindi(soFar); early = t to soFar.size
                val eng = DevaEnglish.bundled?.english(AsrRepair.fix(t))
                when {
                    eng == null && !judge.tooShortToBeSure(t) && Endpoint.evaluate(t, Endpoint.STABLE_MS) { judge.understood(it) } == Endpoint.Decision.COMMIT && judge.sense(t) >= SURE -> 0
                    else -> { asked = Asked(soFar); if (Endpoint.unfinished(eng ?: t)) THINKING_MS else END_MS }
                }
            } ?: return null
            val hi = early?.takeIf { it.second == clip.pcm.size }?.first ?: hindi(clip.pcm)
            return settle(judge, hi, clip, hindiMs, asked)
        } finally { turn.unlock() }
    }

    /**
     * The words to act on: the first ear's when they are clearly a command in Hindi. English it only spells by ear, so there
     * another one must have heard the same (which halves the wrong actions); the first to agree settles it.
     */
    private fun settle(judge: Judge, hi: String, clip: Clip, hindiMs: Long, asked: Asked? = null, strip: (String) -> String = { it }): Heard {
        val first = readings(hi)
        fun name(reading: Int) = if (first.size > 1 && reading == 0) "IndicConformer (English)" else "IndicConformer"
        val i = if (first.isEmpty()) 0 else judge.pick(first)
        var text = first.getOrElse(i) { "" }; var ear = name(i); var othersMs = 0L; var options = first; var alone = false
        if (text.isBlank() || first.size > 1 && i == 0 || judge.sense(text) < SURE || judge.tooShortToBeSure(text)) {
            val t = SystemClock.elapsedRealtime()
            val o = asked?.takeIf { it.pcm.size == clip.pcm.size } ?: Asked(clip.pcm).also { asked?.drop() }
            if (o.any) {
                while (!o.settled(judge, first, strip) { true } && !o.done) { while (!o.news() && !o.done) Thread.sleep(8) }
                val ears = listOf(first) + o.answers().map { readings(strip(it)) }
                var c = judge.weigh(ears)
                if (c.alone) o.steady(wait = true).takeIf { it.isNotEmpty() }?.let { c = judge.weigh(ears, it) }
                val chosen = ears.getOrNull(c.ear)?.getOrNull(c.reading).orEmpty()
                if (chosen.isNotBlank()) { text = chosen; ear = when (c.ear) { 1 -> "Shruti"; 2 -> "Parakeet"; else -> name(c.reading) } }
                options = ears.flatten(); alone = c.alone
            }
            othersMs = SystemClock.elapsedRealtime() - t
        }
        return Heard(text, clip.pcm.size * 1000L / RATE, clip.waitMs, hindiMs, othersMs, ear, options, clip.pcm, alone)
    }

    /**
     * Waits for "Hey Gem" (blocking, until [stop]). Only speech is looked at, and of a long stretch (music, a
     * conversation) only the first two seconds, so an idle cabin costs next to nothing. Returns what was said after the
     * name (no words when nothing was), or null when stopped.
     */
    fun waitForName(judge: Judge): Heard? {
        if (!ready || !turn.tryLock()) return null
        try {
            waiting = true
            // A command waiting for the microphone always goes first.
            fun open() = waiting && !turn.hasQueuedThreads()
            while (open()) {
                val clip = record(MAX_SEC, 450, Int.MAX_VALUE, keepOpen = { open() }) { 450 } ?: return null
                if (!open()) return null
                val t = SystemClock.elapsedRealtime()
                val start = decode(hindi!!, if (clip.pcm.size > NAME_SAMPLES) clip.pcm.copyOf(NAME_SAMPLES) else clip.pcm)
                if (Wake.after(start) == null) continue
                val all = if (clip.pcm.size > NAME_SAMPLES) decode(hindi!!, clip.pcm) else start
                val rest = Wake.after(all) ?: Wake.after(start)!!
                // The command in the same breath gets the same three ears as one said on its own.
                return if (rest.isBlank()) Heard("", 0, clip.waitMs, 0, 0, "IndicConformer") else settle(judge, rest, clip, SystemClock.elapsedRealtime() - t, strip = Wake::command)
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
     * buffer keeps recording meanwhile. [enough] is asked all through the pause and may end it sooner.
     */
    @SuppressLint("MissingPermission")
    private fun record(maxSec: Int, quietMs: Int, giveUpMs: Int, keepOpen: () -> Boolean = { running }, enough: () -> Boolean = { false }, wait: (FloatArray) -> Int): Clip? {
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
                if (quiet >= PAUSE_MS && asked == lastSpeech && enough()) break
            }
        } finally { runCatching { rec.stop() }; runCatching { ns?.release() }; rec.release(); level = 0f }
        if (!heard || !running) return null
        val end = minOf(n, lastSpeech + TAIL)
        return Clip(out.copyOf(end), (n - lastSpeech) * 1000L / RATE)
    }

    fun release() { stop(); Thread({ turn.lock(); try { ready = false; hindi?.release(); listOfNotNull(mixed, english).forEach { s -> s.thread.submit { s.ear.release() }; s.thread.shutdown() }; vad?.release(); hindi = null; mixed = null; english = null; vad = null } finally { turn.unlock() } }, "gem-ear-release").start() }

    companion object {
        const val TAG = "GemEar"
        private fun shruti(threads: Int, feat: FeatureConfig) = OfflineRecognizerConfig(featConfig = feat, modelConfig = OfflineModelConfig(
            moonshine = OfflineMoonshineModelConfig(preprocessor = "ear/mix/preprocess.onnx", encoder = "ear/mix/encode.onnx", uncachedDecoder = "ear/mix/uncached_decode.onnx", cachedDecoder = "ear/mix/cached_decode.onnx"),
            tokens = "ear/mix/tokens.txt", numThreads = threads, debug = false, provider = "cpu"))
        private fun parakeet(threads: Int, feat: FeatureConfig) = OfflineRecognizerConfig(featConfig = feat, modelConfig = OfflineModelConfig(
            transducer = OfflineTransducerModelConfig(encoder = "ear/en/encoder.int8.onnx", decoder = "ear/en/decoder.int8.onnx", joiner = "ear/en/joiner.int8.onnx"),
            tokens = "ear/en/tokens.txt", modelType = "nemo_transducer", numThreads = threads, debug = false, provider = "cpu"))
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
        private const val HUSH = 6400             // 400 ms
        private const val SHORT = 80000           // 5 s: longer than that, listening twice takes too long
        /** Sense above which the first ear's reading is clear enough not to wait for the other two. */
        private const val SURE = 0.8
        /** Memory a head unit needs for all three (4 GB units report a little under 4). */
        private const val ROOMY = 5_000_000_000L
    }
}
