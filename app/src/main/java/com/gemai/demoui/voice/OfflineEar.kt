package com.gemai.demoui.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.gemai.gemvoice.nlu.Loanwords
import com.gemai.gemvoice.nlu.Text
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import kotlin.math.sqrt

/**
 * Gem's offline ear: no network, nothing leaves the car.
 *
 * Two recognisers, measured on 656 real recordings and on a head unit (Vega Voice Lab):
 * - **AI4Bharat IndicConformer** (Hindi, 137 MB, MIT): writes Hindi, Hinglish and English as Devanagari; Gem's
 *   [com.gemai.gemvoice.nlu.AsrRepair] and loanword table read it. About 0.3 s per command on the head unit.
 * - **Whisper tiny.en** (103 MB, MIT): the "second ear" for English, asked only when IndicConformer's words are
 *   English or Gem doesn't understand them. About 0.5 s more, only on those turns.
 *
 * On the 656 recordings, choosing between the two this way made Gem do what the person said 54% of the time,
 * against 36% for IndicConformer alone and 40% for Whisper alone. Google's online recogniser stays the default when
 * the car is online; this ear answers when it isn't (or when chosen in settings).
 */
class OfflineEar(context: Context) {
    private val ctx = context.applicationContext
    @Volatile var ready = false; private set
    @Volatile var failed: String? = null; private set
    @Volatile var level = 0f; private set
    @Volatile private var running = false
    private var hindi: OfflineRecognizer? = null
    private var english: OfflineRecognizer? = null
    /** Per-turn timings for the voice log: record, IndicConformer, Whisper (0 when not asked). */
    data class Heard(val text: String, val recordMs: Long, val hindiMs: Long, val englishMs: Long, val ear: String)

    /** True when the files were bundled into this build (fetch_ear.sh ran). */
    val bundled: Boolean by lazy {
        runCatching { ctx.assets.list("ear/hi")?.contains("model.int8.onnx") == true && ctx.assets.list("ear/en")?.contains("tiny.en-decoder.int8.onnx") == true }.getOrDefault(false)
    }

    /** Loads both recognisers on a background thread (about 1-2 s); [onDone] runs on that thread. */
    fun load(threads: Int = 2, onDone: (Boolean) -> Unit = {}) {
        if (ready || !bundled) { onDone(ready); return }
        Thread({
            try {
                val am = ctx.assets
                hindi = OfflineRecognizer(am, OfflineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80, dither = 0f),
                    modelConfig = OfflineModelConfig(nemo = OfflineNemoEncDecCtcModelConfig(model = "ear/hi/model.int8.onnx"),
                        tokens = "ear/hi/tokens.txt", numThreads = threads, debug = false, provider = "cpu"),
                ))
                english = OfflineRecognizer(am, OfflineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80, dither = 0f),
                    modelConfig = OfflineModelConfig(
                        whisper = OfflineWhisperModelConfig(encoder = "ear/en/tiny.en-encoder.int8.onnx", decoder = "ear/en/tiny.en-decoder.int8.onnx",
                            language = "en", task = "transcribe"),
                        tokens = "ear/en/tiny.en-tokens.txt", numThreads = threads, debug = false, provider = "cpu"),
                ))
                ready = true
            } catch (t: Throwable) {
                failed = t.message ?: t.javaClass.simpleName
                Log.w(TAG, "offline ear failed to load", t)
            }
            onDone(ready)
        }, "gem-ear-load").apply { priority = Thread.MIN_PRIORITY }.start()
    }

    /**
     * Records one command (16 kHz mono) until the speaker has been quiet for [quietMs] after speaking, or [maxSec],
     * then transcribes it. Blocking: call from a background thread. [understood] tells whether Gem can act on a text.
     */
    @SuppressLint("MissingPermission")
    fun hear(understood: (String) -> Boolean, maxSec: Float = 8f, quietMs: Int = 800, giveUpMs: Int = 5000): Heard? {
        if (!ready) return null
        val t0 = System.nanoTime()
        val pcm = record(maxSec, quietMs, giveUpMs) ?: return null
        val recordMs = (System.nanoTime() - t0) / 1_000_000
        val h0 = System.nanoTime()
        val hi = decode(hindi!!, pcm)
        val hindiMs = (System.nanoTime() - h0) / 1_000_000
        // English words in Devanagari ("ओपन द विंडो"), or words Gem can't place: ask the English ear too.
        val englishLike = hi.isNotBlank() && Loanwords.toLatin(Text.fold(hi)).second
        val hiOk = hi.isNotBlank() && understood(hi)
        if (hiOk && !englishLike) return Heard(hi, recordMs, hindiMs, 0, "IndicConformer")
        val e0 = System.nanoTime()
        val en = english?.let { decode(it, pcm) }.orEmpty().trim()
        val englishMs = (System.nanoTime() - e0) / 1_000_000
        val enOk = en.isNotBlank() && !NOT_SPEECH.matches(en) && understood(en)
        val pick = when { enOk && (!hiOk || englishLike) -> en; hi.isNotBlank() -> hi; else -> en.takeUnless { NOT_SPEECH.matches(it) }.orEmpty() }
        return Heard(pick, recordMs, hindiMs, englishMs, if (pick == en && pick.isNotEmpty()) "Whisper tiny.en" else "IndicConformer")
    }

    fun stop() { running = false }

    private fun decode(r: OfflineRecognizer, pcm: FloatArray): String {
        val s = r.createStream()
        try { s.acceptWaveform(pcm, 16000); r.decode(s); return r.getResult(s).text.trim() } finally { s.release() }
    }

    /** The lab's recorder: learns the cabin's noise in the first 300 ms, then waits for speech and for it to end. */
    @SuppressLint("MissingPermission")
    private fun record(maxSec: Float, quietMs: Int, giveUpMs: Int): FloatArray? {
        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        var rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 3200) * 2)
        if (rec.state != AudioRecord.STATE_INITIALIZED) {      // some head units only offer the plain microphone
            rec.release()
            rec = AudioRecord(MediaRecorder.AudioSource.MIC, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 3200) * 2)
            if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return null }
        }
        val out = ShortArray((maxSec * 16000).toInt()); var n = 0
        val buf = ShortArray(1600)   // 100 ms
        var heard = false; var quiet = 0; var noise = 0.0; var blocks = 0; var speechStart = -1
        running = true; rec.startRecording()
        try {
            while (running && n < out.size) {
                val k = rec.read(buf, 0, minOf(buf.size, out.size - n)); if (k <= 0) continue
                var e = 0.0; for (i in 0 until k) { out[n + i] = buf[i]; e += buf[i] * buf[i].toDouble() }
                n += k
                val rms = sqrt(e / k) / 32768.0; level = (rms * 12).toFloat().coerceIn(0f, 1f); blocks++
                if (blocks <= 3) { noise = maxOf(noise, rms); continue }
                val speech = rms > maxOf(0.012, noise * 2.5)
                if (speech) { if (!heard) speechStart = maxOf(0, n - 4800); heard = true; quiet = 0 } else if (heard) quiet++
                if (heard && quiet * 100 >= quietMs) break
                if (!heard && blocks * 100 >= giveUpMs) break
            }
        } finally { runCatching { rec.stop() }; rec.release(); running = false; level = 0f }
        if (!heard) return null
        // Keep 300 ms before the speech began; drop the trailing silence the end detector waited through.
        val end = maxOf(speechStart + 1, n - maxOf(0, quiet - 2) * 1600)
        return FloatArray(end - speechStart) { out[speechStart + it] / 32768f }
    }

    fun release() { hindi?.release(); english?.release(); hindi = null; english = null; ready = false }

    companion object {
        const val TAG = "GemEar"
        /** Whisper's way of saying it heard no words. */
        private val NOT_SPEECH = Regex("^\\W*(?:\\[.*]|\\(.*\\)|you|thank you\\.?|bye\\.?)?\\W*$", RegexOption.IGNORE_CASE)
    }
}
