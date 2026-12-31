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
import com.gemai.gemvoice.VoiceGate
import com.gemai.gemvoice.Wake
import com.gemai.gemvoice.nlu.AsrRepair
import com.gemai.gemvoice.nlu.DevaEnglish
import com.gemai.gemvoice.nlu.Text
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserGtcrnModelConfig
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserModelConfig
import com.k2fsa.sherpa.onnx.OnlineSpeechDenoiser
import com.k2fsa.sherpa.onnx.OnlineSpeechDenoiserConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import kotlin.math.sqrt

/**
 * Gem's offline ear: no network, nothing leaves the car.
 *
 * - **Silero VAD** hears where speech starts and ends, in sound that **GTCRN** (0.5 MB, MIT) has cleaned of the car's noise
 *   first. With the noise of moving cars 4 dB below the voice it otherwise missed 80 of 150 commands altogether and cut
 *   46 short; now it misses none and cuts 14. The recognisers still get the sound as it was: cleaning costs them words.
 * - **TinyASR** (43 MB and 37 MB, Apache 2.0) writes the words down: its Hindi model hears every command, with the car's own
 *   words as a hint ([CAR]); when what it wrote has no Hindi in it, its English model listens instead. On 396 commands two
 *   people read out on the head unit itself, 132 of them with the fan and the road in the microphone, Gem then did the
 *   right thing 86% of the time, 83% without the rules in AsrRepair that were written from these recordings; before TinyASR 57%.
 * - "**Hey Gem**" is the English model's: 19 of 24 calls, before 8, and none of 1,096 other sentences.
 * - **AI4Bharat IndicConformer** (Hindi, 137 MB, MIT) steps in when TinyASR wrote nothing, and on 32 bit units.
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
    @Volatile private var hi: Tiny? = null
    @Volatile private var en: Tiny? = null
    private var vad: Vad? = null
    /** Takes the car's noise out, so that the VAD hears the voice; null when it won't load (the VAD then gets the sound as it is). */
    private var cleaner: OnlineSpeechDenoiser? = null
    /** How the microphone is opened; what [MicCheck] found best on this unit is kept. */
    private val kept = ctx.getSharedPreferences("gem_ear", Context.MODE_PRIVATE)
    @Volatile var mic: Mic = Mic.entries.firstOrNull { it.name == kept.getString("mic", null) } ?: Mic.VOICE
        set(v) { field = v; kept.edit().putString("mic", v.name).apply() }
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
        /** Too little was said for one recogniser to be sure of it. */
        fun tooShortToBeSure(text: String): Boolean
    }

    /** The words, and where the time went (ms): speaking, waiting for the end, recognising. [alone]: only the second-best ear heard anything, so Gem had better ask. */
    data class Heard(val text: String, val speechMs: Long, val waitMs: Long, val readMs: Long, val ear: String, val alternatives: List<String> = emptyList(),
        val pcm: FloatArray? = null, val alone: Boolean = false, val noisy: Boolean = false)

    /** True when the files were bundled into this build (fetch_ear.sh ran). */
    val bundled: Boolean by lazy {
        runCatching { ctx.assets.list("ear/hi")?.contains("model.int8.onnx") == true && ctx.assets.list("ear")?.contains("silero_vad.bin") == true }.getOrDefault(false)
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
                vad = Vad(am, VadModelConfig(sileroVadModelConfig = SileroVadModelConfig(model = "ear/silero_vad.bin", threshold = 0.5f,
                    minSilenceDuration = 0.1f, minSpeechDuration = 0.15f, windowSize = WINDOW), sampleRate = RATE, numThreads = 1, provider = "cpu"))
                cleaner = runCatching { cleaner(am) }.onFailure { Log.w(TAG, "the noise remover failed to load", it) }.getOrNull()
                // The English reader's word list, so the first command doesn't pay for loading it.
                DevaEnglish.bundled?.english("ओपन द विंडो")
                // The first decode is the slow one (memory, caches): do it now, on silence.
                decode(hindi!!, FloatArray(RATE))
                runCatching {
                    val vad = Tiny.file(ctx, "ear/tiny/vad.bin")
                    val h = Tiny(Tiny.file(ctx, "ear/tiny/hi.tzf"), vad, "hi"); val e = Tiny(Tiny.file(ctx, "ear/tiny/en.tzf"), vad, "en")
                    h.hear(FloatArray(RATE), CAR, HINT).get(); e.hear(FloatArray(RATE), CAR, HINT).get(); hi = h; en = e
                }.onFailure { Log.w(TAG, "TinyASR failed to load; IndicConformer listens alone", it) }
                ready = true
            } catch (t: Throwable) {
                if (!ready) failed = t.message ?: t.javaClass.simpleName
                Log.w(TAG, "offline ear failed to load", t)
            }
            onDone(ready)
        }, "gem-ear-load").apply { priority = Thread.MIN_PRIORITY }.start()
    }

    /** The noise remover; null on a unit too slow for it, where it would fall behind the microphone. */
    private fun cleaner(am: android.content.res.AssetManager): OnlineSpeechDenoiser? {
        val c = OnlineSpeechDenoiser(am, OnlineSpeechDenoiserConfig(OfflineSpeechDenoiserModelConfig(gtcrn = OfflineSpeechDenoiserGtcrnModelConfig("ear/clean.onnx"), numThreads = 1, debug = false, provider = "cpu")))
        // The best of four tries at half a second: the recognisers may be loading at the same time.
        val ms = (0 until 4).minOf { val t = SystemClock.elapsedRealtime(); c.run(FloatArray(RATE / 2), RATE); SystemClock.elapsedRealtime() - t }
        Log.i(TAG, "noise remover: $ms ms for half a second of sound")
        if (ms > 250) { c.release(); return null }
        c.reset(); return c
    }

    /** What one listening gave: the words as written, whose they are, and whether only the fallback heard any. */
    private class Read(val text: String, val ear: String, val alone: Boolean = false)

    /** Writes down what is said in [pcm]: Hindi and mixed sentences by one model, English ones by the other. */
    private fun read(pcm: FloatArray): Read {
        val h = hi; val e = en
        if (h == null || e == null) return Read(decode(hindi!!, pcm), "IndicConformer")
        val x = loud(pcm)
        val a = h.hear(x, CAR, HINT).get().first
        if (Text.hasDevanagari(a)) return Read(a, "TinyASR Hindi")
        val b = e.hear(x, CAR, HINT).get().first
        return if (b.isNotBlank()) Read(b, "TinyASR English") else if (a.isNotBlank()) Read(a, "TinyASR Hindi") else Read(decode(hindi!!, pcm), "IndicConformer", alone = true)
    }

    /** The reading Gem would act on, and how much sense it makes. */
    private fun best(judge: Judge, text: String, strip: (String) -> String = { it }): Pair<String, Double> = AsrRepair.readings(strip(text)).let { l -> if (l.isEmpty()) "" to 0.0 else l[judge.pick(l)].let { it to judge.sense(it) } }

    /**
     * Listens, and once more with half the noise taken out when the first time made no sense: worth one command in a hundred,
     * where Gem would only have asked again. The second hearing counts when it is much clearer, not when it is just different.
     */
    private fun listen(clip: Clip, judge: Judge, strip: (String) -> String = { it }): Read {
        val r = read(clip.pcm); if (hi == null || clip.clean == null || clip.pcm.size > SHORT) return r
        val (t, sense) = best(judge, r.text, strip); if (sense >= UNCLEAR) return r
        val again = read(clip.half()); val (_, better) = best(judge, again.text, strip)
        return if (again.text.isNotBlank() && (t.isBlank() || better >= SURE && better > sense + .2)) again else r
    }

    /** Listens for one command and writes it down. Blocking: call from a background thread. Null: nobody spoke. */
    fun hear(judge: Judge): Heard? {
        if (!ready) return null
        running = false                 // a wait for "Hey Gem" gives up the microphone
        turn.lock()
        try {
            var early: Pair<Read, Int>? = null; var ms = 0L
            fun hearIt(c: Clip): Read { val t = SystemClock.elapsedRealtime(); return listen(c, judge).also { ms += SystemClock.elapsedRealtime() - t } }
            val clip = record(MAX_SEC, END_MS, GIVE_UP_MS) { soFar ->
                // A pause: if what was said is already a whole command, stop here.
                val r = hearIt(soFar); early = r to soFar.pcm.size
                val t = best(judge, r.text).first
                when {
                    t.isNotBlank() && !r.alone && !judge.tooShortToBeSure(t) && Endpoint.evaluate(t, Endpoint.STABLE_MS) { judge.understood(it) } == Endpoint.Decision.COMMIT && judge.sense(t) >= SURE -> 0
                    Endpoint.unfinished(t) -> THINKING_MS
                    else -> END_MS
                }
            } ?: return null
            val r = early?.takeIf { it.second == clip.pcm.size }?.first ?: hearIt(clip)
            return settle(judge, r, clip, ms)
        } finally { turn.unlock() }
    }

    /** The words to act on: as they were written, or the English behind Hindi letters. */
    private fun settle(judge: Judge, r: Read, clip: Clip, ms: Long, strip: (String) -> String = { it }): Heard {
        val l = AsrRepair.readings(strip(r.text)); val text = if (l.isEmpty()) "" else l.getOrElse(judge.pick(l)) { l[0] }
        return Heard(text, clip.pcm.size * 1000L / RATE, clip.waitMs, ms, r.ear, l, clip.pcm, r.alone, clip.noisy)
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
        fun heard(text: String) = settle(judge, Read(text, "IndicConformer"), clip, SystemClock.elapsedRealtime() - t, Wake::command)
        fun nameOnly(ear: String) = Heard("", 0, clip.waitMs, 0, ear, pcm = clip.pcm)
        val e = en
        if (e != null) {
            val rest = Wake.named(e.hear(loud(begin.pcm), CAR, HINT).get().first) ?: return null
            // The command in the same breath is heard like one said on its own.
            if (rest.isBlank() && begin === clip) return nameOnly("TinyASR English")
            return settle(judge, listen(clip, judge, Wake::command), clip, SystemClock.elapsedRealtime() - t, Wake::command)
        }
        var start = decode(hindi!!, begin.pcm)
        // Almost the name: once more, with silence around it and half the noise.
        if (Wake.after(start) == null && Wake.nearly(start)) decode(hindi!!, begin.softened()).takeIf { Wake.after(it) != null }?.let { start = it }
        if (Wake.after(start) == null) return null
        val all = if (begin !== clip) decode(hindi!!, clip.pcm) else start
        val rest = Wake.after(all) ?: Wake.after(start)!!
        return if (rest.isBlank()) nameOnly("IndicConformer") else heard(all)
    }

    /**
     * Listens while Gem speaks (blocking, until [stop]). When the driver speaks up, [spoke] is called at once, so that Gem
     * falls silent, and what they say is heard to its end. Null when nobody did.
     */
    fun interruption(guard: EchoGuard, judge: Judge, spoke: () -> Unit): Heard? {
        if (!ready || !turn.tryLock()) return null
        try {
            waiting = true
            val clip = record(MAX_SEC, END_MS, Int.MAX_VALUE, keepOpen = { waiting && !turn.hasQueuedThreads() }, through = if (android.media.audiofx.AcousticEchoCanceler.isAvailable()) Mic.CALL else mic, guard = guard, spoke = spoke) { END_MS } ?: return null
            val t = SystemClock.elapsedRealtime(); return settle(judge, listen(clip, judge), clip, SystemClock.elapsedRealtime() - t)
        } finally { waiting = false; turn.unlock() }
    }

    /** One recorded sentence. */
    class Take(val pcm: FloatArray, val clean: FloatArray?)
    /** Records one sentence without acting on it: until [quietMs] of silence, or null when nobody spoke for [giveUpMs]. */
    fun take(quietMs: Int, giveUpMs: Int, through: Mic = mic): Take? { turn.lock(); try { return record(MAX_SEC, quietMs, giveUpMs, through = through) { quietMs }?.let { Take(it.pcm, it.clean) } } finally { turn.unlock() } }
    /** Just the words in a recording. */
    fun words(pcm: FloatArray): String = if (ready) read(pcm).text else ""
    /** The words in a recording, found just as for a command; [name]: said to a Gem that waits for "Hey Gem" (null: it stays asleep). For tests. */
    fun read(pcm: FloatArray, judge: Judge, name: Boolean, clean: FloatArray? = null): Heard? {
        val clip = Clip(pcm, 0, clean); if (name) return called(clip, judge)
        val t = SystemClock.elapsedRealtime(); val r = listen(clip, judge); return settle(judge, r, clip, SystemClock.elapsedRealtime() - t)
    }

    fun stop() { running = false; waiting = false }

    private fun decode(r: OfflineRecognizer, pcm: FloatArray): String {
        val s = r.createStream()
        try { s.acceptWaveform(pcm, RATE); r.decode(s); return r.getResult(s).text.trim() } finally { s.release() }
    }

    /** What was said, as it sounded and cleaned of noise ([clean] is the same moment, sample for sample). */
    private class Clip(val pcm: FloatArray, val waitMs: Long, val clean: FloatArray? = null) {
        /** The engine, the road or the fan can be heard in it. */
        val noisy: Boolean by lazy { clean != null && VoiceGate.voiceAboveNoise(pcm, clean) < VoiceGate.NOISY }
        /** With half of the noise taken out: all of it would cost words. */
        fun half(): FloatArray = clean?.let { c -> FloatArray(pcm.size) { (pcm[it] + c[it]) / 2 } } ?: pcm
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
     * buffer keeps recording meanwhile. [idle]: nobody has
     * asked for anything yet, so noise remover and VAD sleep until something could be a voice.
     */
    @SuppressLint("MissingPermission")
    private fun record(maxSec: Int, quietMs: Int, giveUpMs: Int, keepOpen: () -> Boolean = { running }, idle: Boolean = false, through: Mic = mic, guard: EchoGuard? = null, spoke: () -> Unit = {}, wait: (Clip) -> Int): Clip? {
        val v = vad ?: return null
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        fun open(src: Int) = AudioRecord(src, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE * 2 * 2))   // 2 s
        var rec = open(through.source)
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); rec = open(MediaRecorder.AudioSource.MIC) }   // some head units only offer the plain microphone
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return null }
        // The recognisers prefer the sound as it is, unless this unit was found to be better at taking the noise out.
        val ns = if (through != Mic.CALL && NoiseSuppressor.isAvailable()) runCatching { NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = false } }.getOrNull() else null
        val raw = Tape(); val clean = Tape(); val gate = if (idle) VoiceGate() else null; var awake = !idle
        val buf = ShortArray(WINDOW); val win = FloatArray(WINDOW); val due = FloatArray(WINDOW)
        var since = -1L; var start = -1L; var lastSpeech = 0L; var asked = -1L; var ends = quietMs; var shown = 0L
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
                if (guard != null && start < 0) {
                    if (since < 0) { if (guard.hear(win, k)) { since = maxOf(0L, raw.n - BARGED); spoke() }; continue }
                    // Gem takes a moment to fall silent; until then its part is taken out of the sound.
                    guard.hear(win, k); if (raw.n - since < BARGED + FALLING) continue
                    val said = guard.without(raw.cut(since, raw.n)); raw.n = since; raw.add(said); start = since; clean.n = since; shown = since; lastSpeech = raw.n
                    cleaner?.reset(); v.reset(); v.clear(); look(said); lastSpeech = shown; continue
                }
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
            }
        } finally { runCatching { rec.stop() }; runCatching { ns?.release() }; rec.release(); level = 0f }
        if (start < 0 || !running) return null
        val c = clip(minOf(raw.n, lastSpeech + TAIL))
        return Clip(c.pcm, (raw.n - lastSpeech) * 1000L / RATE, c.clean)
    }

    fun release() { stop(); Thread({ turn.lock(); try { ready = false; hindi?.release(); hi?.release(); en?.release(); vad?.release(); cleaner?.release(); cleaner = null; hindi = null; hi = null; en = null; vad = null } finally { turn.unlock() } }, "gem-ear-release").start() }

    companion object {
        const val TAG = "GemEar"
        /** Words the recogniser should expect: the car's, not a list of commands. More of a push than this and it hears them everywhere. */
        internal const val CAR = "एसी. टेम्परेचर. तापमान. खिड़की. खिड़कियाँ. शीशा. सनरूफ. डिक्की. बोनट. बूट. दरवाज़ा. लॉक. अनलॉक. वाइपर. हेडलाइट. फॉग लाइट. हाई बीम. हैज़र्ड. पार्किंग लाइट. मूड लाइट. एम्बिएंट लाइट. सीट. हीटिंग. वेंटिलेशन. स्टीयरिंग. डिफ्रॉस्ट. पंखा. टायर प्रेशर. बैटरी. चार्जिंग. पेट्रोल पंप. गाना. आवाज़. वॉल्यूम. मैसेज. कॉल. नोट. रिमाइंडर. AC. temperature. window. sunroof. boot. bonnet. wiper. headlights. fog lights. high beam. hazard. mood light. ambient light. seat heating. ventilation. defrost. fan. tyre pressure. battery. charging. charge port. frunk. trunk. volume. message. note. reminder. Hey Gem. हे जेम."
        internal const val HINT = 1.5f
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
        /** What was said before Gem noticed it, and how long its own voice takes to end. */
        private const val BARGED = 9728; private const val FALLING = 4096
        private const val RUN_UP = 12800          // 800 ms for the noise remover to get used to the noise
        private const val CAPACITY = 14 * 16000   // the longest command and what comes around it
        private const val TAIL = 3200             // 200 ms after it ended
        private const val NAME_SAMPLES = 35200    // 2.2 s
        private const val HUSH = 6400             // 400 ms
        private const val SHORT = 96000           // 6 s: longer than that, listening twice takes too long
        /** Sense below which it is worth listening once more. */
        private const val UNCLEAR = 0.5
        /** Sense above which a command is clear enough not to wait for the rest of the silence. */
        private const val SURE = 0.8
    }
}
