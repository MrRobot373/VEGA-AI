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
import com.gemai.gemvoice.VoiceGate
import com.gemai.gemvoice.Wake
import com.gemai.gemvoice.nlu.AsrRepair
import com.gemai.gemvoice.nlu.DevaEnglish
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserGtcrnModelConfig
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OnlineSpeechDenoiser
import com.k2fsa.sherpa.onnx.OnlineSpeechDenoiserConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.sqrt

/**
 * Gem's listening as it was up to version 1.8, kept as it was to compare with (Gem now listens with TinyASR).
 *
 * Gem's offline ear: no network, nothing leaves the car.
 *
 * - **Silero VAD** hears where speech starts and ends, in sound that **GTCRN** (0.5 MB, MIT) has cleaned of the car's noise
 *   first. With the noise of moving cars 4 dB below the voice it otherwise missed 80 of 150 commands altogether and cut
 *   46 short; now it misses none and cuts 14. The recognisers still get the sound as it was: cleaning costs them words.
 * - **AI4Bharat IndicConformer** (Hindi, 137 MB, MIT) hears every command first. It writes everything in Devanagari;
 *   English in it is turned back into English by [DevaEnglish]. When what it wrote is clearly a command, that is that.
 * - Otherwise two more listen to the same words, side by side, while Gem waits out the pause:
 *   **Udgam Labs Shruti** (54 MB, Apache 2.0) for Hindi and English in one sentence: on 212 recordings of people talking
 *   that way it got 11.5% of the letters wrong, IndicConformer 15.5%. **NVIDIA Parakeet 110M** (136 MB, CC BY 4.0) for
 *   English: of short sentences by 74 Indian speakers it wrote 66% without a mistake, Whisper tiny.en 37%.
 *   Gem then weighs what makes sense and what they agree on, and asks when they don't.
 * - Before it asks, Parakeet listens a second time, with silence around the words and, in a noisy car, half the noise. Of
 *   short commands by real speakers it had right 73% of those it wrote the same way twice, and 16% of the others: the same
 *   twice is believed, and what it wrote differently counts as one more guess.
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
    /** Takes the car's noise out, so that the VAD hears the voice; null when it won't load (the VAD then gets the sound as it is). */
    private var cleaner: OnlineSpeechDenoiser? = null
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
                cleaner = runCatching { cleaner(am) }.onFailure { Log.w(TAG, "the noise remover failed to load", it) }.getOrNull()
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

    /** The noise remover; null on a unit too slow for it, where it would fall behind the microphone. */
    private fun cleaner(am: android.content.res.AssetManager): OnlineSpeechDenoiser? {
        val c = OnlineSpeechDenoiser(am, OnlineSpeechDenoiserConfig(OfflineSpeechDenoiserModelConfig(gtcrn = OfflineSpeechDenoiserGtcrnModelConfig("ear/clean.onnx"), numThreads = 1, debug = false, provider = "cpu")))
        // The best of four tries at half a second: the recognisers may be loading at the same time.
        val ms = (0 until 4).minOf { val t = SystemClock.elapsedRealtime(); c.run(FloatArray(RATE / 2), RATE); SystemClock.elapsedRealtime() - t }
        Log.i(TAG, "noise remover: $ms ms for half a second of sound")
        if (ms > 250) { c.release(); return null }
        c.reset(); return c
    }

    /** What the other two make of [pcm], under way on their own threads: Shruti's words, then Parakeet's (blank from one that isn't there). */
    private inner class Asked(val clip: Clip) {
        val pcm get() = clip.pcm
        @Volatile private var dropped = false
        private val work: List<Future<String>?> = listOf(mixed, english).map { s -> s?.run { thread.submit(Callable { if (dropped) "" else decode(ear, clip.pcm) }) } }
        /** Parakeet once more, with less noise and silence around the words, straight after the first time: ready by the time Gem would answer. */
        private val again: Future<String>? = english?.takeIf { clip.pcm.size <= SHORT }?.run { thread.submit(Callable { if (dropped) "" else decode(ear, clip.softened()) }) }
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
        /** All readings, one list for each ear; [twice]: with what Parakeet wrote the second time, where that differs. */
        fun ears(first: List<String>, strip: (String) -> String, twice: Boolean): List<List<String>> {
            val l = listOf(first) + answers().map { readings(strip(it)) }
            val more = if (twice) again?.takeIf { it.isDone }?.let { f -> runCatching { f.get() }.getOrNull() }.orEmpty() else ""
            return if (more.isBlank() || GemBrain.sameWords(more, answers().last())) l else l.dropLast(1) + listOf(l.last() + readings(strip(more)))
        }
        /** Has one of those that are done heard the same command as the first ear, clearly enough to act on? */
        fun settled(judge: Judge, first: List<String>, strip: (String) -> String = { it }, whole: (String) -> Boolean): Boolean {
            var ears = ears(first, strip, twice = false)
            if (first.isEmpty() || ears.drop(1).all { it.isEmpty() }) return false
            var c = judge.weigh(ears)
            if (c.alone && again?.isDone == true) { ears = ears(first, strip, twice = true); c = judge.weigh(ears, steady(wait = false)) }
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
                val t = hindi(soFar.pcm); early = t to soFar.pcm.size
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
            val o = asked?.takeIf { it.pcm.size == clip.pcm.size } ?: Asked(clip).also { asked?.drop() }
            if (o.any) {
                while (!o.settled(judge, first, strip) { true } && !o.done) { while (!o.news() && !o.done) Thread.sleep(8) }
                var ears = o.ears(first, strip, twice = false)
                var c = judge.weigh(ears)
                if (c.alone) { val same = o.steady(wait = true); ears = o.ears(first, strip, twice = true); c = judge.weigh(ears, same) }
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
                val clip = record(MAX_SEC, 450, Int.MAX_VALUE, keepOpen = { open() }, idle = true) { 450 } ?: return null
                if (!open()) return null
                return called(clip, judge) ?: continue
            }
            return null
        } finally { waiting = false; turn.unlock() }
    }
    @Volatile private var waiting = false

    /** What came after "Hey Gem" in this recording, or null when it doesn't begin with the name. */
    private fun called(clip: Clip, judge: Judge): Heard? {
        val t = SystemClock.elapsedRealtime()
        val begin = if (clip.pcm.size > NAME_SAMPLES) Clip(clip.pcm.copyOf(NAME_SAMPLES), 0, clip.clean?.copyOf(NAME_SAMPLES)) else clip
        var start = decode(hindi!!, begin.pcm)
        // Almost the name: once more, with silence around it and half the noise.
        if (Wake.after(start) == null && Wake.nearly(start)) decode(hindi!!, begin.softened()).takeIf { Wake.after(it) != null }?.let { start = it }
        if (Wake.after(start) == null) return null
        val all = if (clip.pcm.size > NAME_SAMPLES) decode(hindi!!, clip.pcm) else start
        val rest = Wake.after(all) ?: Wake.after(start)!!
        // The command in the same breath gets the same three ears as one said on its own.
        return if (rest.isBlank()) Heard("", 0, clip.waitMs, 0, 0, "IndicConformer", pcm = clip.pcm) else settle(judge, rest, clip, SystemClock.elapsedRealtime() - t, strip = Wake::command)
    }

    // The listening test (voicetest) records first and asks afterwards.

    /** One recorded sentence. */
    class Take(val pcm: FloatArray, val clean: FloatArray?)
    /** Records one sentence without acting on it: until [quietMs] of silence, or null when nobody spoke for [giveUpMs]. */
    fun take(quietMs: Int, giveUpMs: Int): Take? { turn.lock(); try { return record(MAX_SEC, quietMs, giveUpMs) { quietMs }?.let { Take(it.pcm, it.clean) } } finally { turn.unlock() } }
    /** The words Gem would act on, found just as for a command; [name]: said to a Gem that waits for "Hey Gem" (null: it stays asleep). */
    fun read(pcm: FloatArray, clean: FloatArray?, judge: Judge, name: Boolean): Heard? {
        val clip = Clip(pcm, 0, clean); if (name) return called(clip, judge)
        val t = SystemClock.elapsedRealtime(); val hi = decode(hindi!!, pcm)
        return settle(judge, hi, clip, SystemClock.elapsedRealtime() - t)
    }
    /** Shruti's words alone. */
    fun shruti(pcm: FloatArray): String = mixed?.run { thread.submit(Callable { decode(ear, pcm) }).get() }.orEmpty()

    fun stop() { running = false; waiting = false }

    private fun decode(r: OfflineRecognizer, pcm: FloatArray): String {
        val s = r.createStream()
        try { s.acceptWaveform(pcm, RATE); r.decode(s); return r.getResult(s).text.trim() } finally { s.release() }
    }

    /** What was said, as it sounded and cleaned of noise ([clean] is the same moment, sample for sample). */
    private class Clip(val pcm: FloatArray, val waitMs: Long, val clean: FloatArray? = null) {
        /** The engine, the road or the fan can be heard in it. */
        val noisy: Boolean by lazy { clean != null && VoiceGate.voiceAboveNoise(pcm, clean) < VoiceGate.NOISY }
        /** Between two stretches of silence; in a noisy car half as it was and half cleaned. */
        fun softened(): FloatArray = FloatArray(pcm.size + 2 * HUSH).also { o -> for (i in pcm.indices) o[HUSH + i] = if (clean == null || !noisy) pcm[i] else (pcm[i] + clean[i]) / 2 }
    }

    /** The last [CAPACITY] samples, found by how many came before them since the start. */
    private class Tape { val s = FloatArray(CAPACITY); var n = 0L
        fun add(x: FloatArray, k: Int = x.size) { for (i in 0 until k) { s[(n % CAPACITY).toInt()] = x[i]; n++ } }
        /** Samples [from] up to [to]; silence where there are none (yet). */
        fun cut(from: Long, to: Long) = FloatArray((to - from).toInt()) { i -> val p = from + i; if (p < n && p >= n - CAPACITY) s[(p % CAPACITY).toInt()] else 0f }
    }

    /**
     * Records until [quietMs] after the last speech (or [maxSec]). At each pause of [PAUSE_MS], [wait] is asked once how
     * long a silence ends the command, given the words so far (0: they are complete, stop now); the microphone's own
     * buffer keeps recording meanwhile. [enough] is asked all through the pause and may end it sooner. [idle]: nobody has
     * asked for anything yet, so noise remover and VAD sleep until something could be a voice.
     */
    @SuppressLint("MissingPermission")
    private fun record(maxSec: Int, quietMs: Int, giveUpMs: Int, keepOpen: () -> Boolean = { running }, idle: Boolean = false, enough: () -> Boolean = { false }, wait: (Clip) -> Int): Clip? {
        val v = vad ?: return null
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        fun open(src: Int) = AudioRecord(src, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE * 2 * 2))   // 2 s
        var rec = open(MediaRecorder.AudioSource.VOICE_RECOGNITION)
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); rec = open(MediaRecorder.AudioSource.MIC) }   // some head units only offer the plain microphone
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return null }
        val ns = if (NoiseSuppressor.isAvailable()) runCatching { NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = false } }.getOrNull() else null   // the recogniser prefers the raw sound
        val raw = Tape(); val clean = Tape(); val gate = if (idle) VoiceGate() else null; var awake = !idle
        val buf = ShortArray(WINDOW); val win = FloatArray(WINDOW); val due = FloatArray(WINDOW)
        var start = -1L; var lastSpeech = 0L; var asked = -1L; var ends = quietMs; var shown = 0L
        /** Cleans what was recorded and shows it to the VAD in whole windows; [shown] is how far that has come (the cleaner holds back some 30 ms). */
        fun look(x: FloatArray) {
            val c = cleaner
            if (c == null) clean.add(x) else c.run(x, RATE).samples.let { clean.add(it) }
            while (clean.n - shown >= WINDOW) {
                var e = 0.0; for (i in 0 until WINDOW) { due[i] = clean.s[((shown + i) % CAPACITY).toInt()]; e += due[i] * due[i] }
                shown += WINDOW; level = (sqrt(e / WINDOW) * 12).toFloat().coerceIn(0f, 1f)
                v.acceptWaveform(due.copyOf()); while (!v.empty()) v.pop()
            }
        }
        fun clip(until: Long) = Clip(raw.cut(start, until), 0, if (cleaner == null) null else clean.cut(start, until))
        cleaner?.reset(); v.reset(); v.clear(); running = true; rec.startRecording()
        try {
            while (running && keepOpen()) {
                val k = rec.read(buf, 0, WINDOW); if (k <= 0) { if (k < 0) return null; continue }
                for (i in 0 until k) win[i] = buf[i] / 32768f
                if (k < WINDOW) win.fill(0f, k)
                raw.add(win, k)
                if (gate != null && start < 0) {
                    val could = gate.voice(win)
                    if (!could) { awake = false; level = 0f; continue }
                    if (!awake) {
                        // Something: listen, starting a little before it so that the noise remover has settled when the word comes.
                        awake = true; cleaner?.reset(); v.reset(); v.clear()
                        val from = maxOf(0L, raw.n - RUN_UP); clean.n = from; shown = from
                        look(raw.cut(from, raw.n - k))
                    }
                }
                look(if (k == WINDOW) win.copyOf() else win.copyOf(k))
                val speech = v.isSpeechDetected()
                if (start < 0) {
                    if (speech) start = maxOf(0L, shown - WINDOW - PREROLL)
                    else { if (raw.n * 1000 / RATE >= giveUpMs) return null; continue }
                }
                if (speech) lastSpeech = shown
                val quiet = ((shown - lastSpeech) * 1000 / RATE).toInt()
                if (raw.n - start >= maxSec * RATE || quiet >= ends) break
                if (quiet >= PAUSE_MS && asked != lastSpeech) { asked = lastSpeech; ends = wait(clip(minOf(raw.n, lastSpeech + TAIL))); if (ends == 0) break }
                if (quiet >= PAUSE_MS && asked == lastSpeech && enough()) break
            }
        } finally { runCatching { rec.stop() }; runCatching { ns?.release() }; rec.release(); level = 0f }
        if (start < 0 || !running) return null
        val c = clip(minOf(raw.n, lastSpeech + TAIL))
        return Clip(c.pcm, (raw.n - lastSpeech) * 1000L / RATE, c.clean)
    }

    fun release() { stop(); Thread({ turn.lock(); try { ready = false; hindi?.release(); listOfNotNull(mixed, english).forEach { s -> s.thread.submit { s.ear.release() }; s.thread.shutdown() }; vad?.release(); cleaner?.release(); cleaner = null; hindi = null; mixed = null; english = null; vad = null } finally { turn.unlock() } }, "gem-ear-release").start() }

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
        private const val RUN_UP = 12800          // 800 ms for the noise remover to get used to the noise
        private const val CAPACITY = 14 * 16000   // the longest command and what comes around it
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
