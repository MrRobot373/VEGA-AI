package com.vega.voicelab

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.vega.engine.nlu.TextNorm
import com.vega.engine.nlu.Tokenizer
import com.vega.engine.voice.Nlu
import com.vega.engine.voice.SoundIndex
import com.vega.engine.voice.Transliterator
import com.vega.engine.voice.VoiceContext
import com.vega.engine.voice.VoiceDecoder
import java.io.File
import java.nio.LongBuffer
import kotlin.math.exp

/** Everything the lab runs, with a timer around each stage. All calls are blocking: run them off the main thread. */
class Engine(private val ctx: Context, val threads: Int) {
    private val assets: AssetManager = ctx.assets
    val loadMs = LinkedHashMap<String, Long>()

    private fun <T> timed(name: String, f: () -> T): T { val t = System.nanoTime(); val r = f(); loadMs[name] = (System.nanoTime() - t) / 1_000_000; return r }

    val labels: List<String> = timed("labels") { Regex("\"([^\"]+)\"").findAll(assets.open("nlu/labels.json").bufferedReader().readText()).map { it.groupValues[1] }.toList() }
    private val tokenizer = timed("tokenizer") { Tokenizer.fromTsv(assets.open("nlu/vocab.tsv").bufferedReader().lineSequence()) }
    private val env = OrtEnvironment.getEnvironment()
    private val nluSession: OrtSession = timed("nlu model") {
        val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(1) }
        env.createSession(assets.open("nlu/vega_nlu.int8.onnx").readBytes(), opts)
    }
    private val indic: OfflineRecognizer = timed("IndicConformer") {
        OfflineRecognizer(assets, OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80, dither = 0f),
            modelConfig = OfflineModelConfig(nemo = OfflineNemoEncDecCtcModelConfig(model = "indic/model.int8.onnx"),
                tokens = "indic/tokens.txt", numThreads = threads, debug = false, provider = "cpu"),
        ))
    }
    private val pool = timed("sound pool") { SoundIndex.fromTsv(assets.open("voice/sound_pool.tsv").bufferedReader().lineSequence()) }
    private val translit = timed("lexicon") { Transliterator.fromTsv(assets.open("voice/lexicon.tsv").bufferedReader().lineSequence()) }

    private var whisper: OfflineRecognizer? = null
    val whisperDir = File(ctx.getExternalFilesDir(null), "whisper")
    val hasWhisperFiles get() = File(whisperDir, "small-encoder.int8.onnx").exists() && File(whisperDir, "small-decoder.int8.onnx").exists() && File(whisperDir, "small-tokens.txt").exists()
    val whisperLoaded get() = whisper != null

    fun loadWhisper() {
        if (whisper != null || !hasWhisperFiles) return
        whisper = timed("Whisper small") {
            OfflineRecognizer(null, OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80, dither = 0f),
                modelConfig = OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(encoder = File(whisperDir, "small-encoder.int8.onnx").path,
                        decoder = File(whisperDir, "small-decoder.int8.onnx").path, language = "", task = "transcribe"),
                    tokens = File(whisperDir, "small-tokens.txt").path, numThreads = threads, debug = false, provider = "cpu"),
            ))
        }
    }

    fun unloadWhisper() { whisper?.release(); whisper = null }

    // ---- Nemotron 3.5 streaming (optional, downloaded) ----
    val nemotronDir = File(ctx.getExternalFilesDir(null), "nemotron")
    val hasNemotronFiles get() = Nemotron.present(nemotronDir)
    var nemotron: Nemotron? = null; private set
    fun loadNemotron() { if (nemotron == null && hasNemotronFiles) nemotron = timed("Nemotron 3.5") { Nemotron(nemotronDir, threads) } }

    enum class Ear(val label: String) { INDIC("IndicConformer"), NEMOTRON("Nemotron 3.5"), WHISPER("Whisper small"), NONE("none") }

    fun available(e: Ear) = when (e) { Ear.INDIC, Ear.NONE -> true; Ear.WHISPER -> whisper != null; Ear.NEMOTRON -> nemotron != null }

    /** [streamed]: a Nemotron result already decoded while recording. */
    fun hear(e: Ear, pcm: FloatArray, streamed: Heard?): Heard? = when (e) {
        Ear.INDIC -> recogniseIndic(pcm)
        Ear.WHISPER -> recogniseWhisper(pcm)
        Ear.NEMOTRON -> streamed ?: nemotron?.transcribe(pcm)
        Ear.NONE -> null
    }

    data class Heard(val text: String, val ms: Long)

    fun recogniseIndic(pcm: FloatArray): Heard = recognise(indic, pcm)
    fun recogniseWhisper(pcm: FloatArray): Heard? = whisper?.let { recognise(it, pcm) }

    private fun recognise(r: OfflineRecognizer, pcm: FloatArray): Heard {
        val t = System.nanoTime()
        val s = r.createStream()
        s.acceptWaveform(pcm, 16000); r.decode(s)
        val text = r.getResult(s).text.trim(); s.release()
        return Heard(text, (System.nanoTime() - t) / 1_000_000)
    }

    var nluMs = 0L; private set

    val nlu = Nlu { text ->
        val t = System.nanoTime()
        val ids = longArrayOf(tokenizer.bosId.toLong()) + tokenizer.encode(TextNorm.normalize(text)).take(31).map { it.toLong() }
        val shape = longArrayOf(1, ids.size.toLong())
        val out = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape).use { a ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(ids.size) { 1 }), shape).use { m ->
                nluSession.run(mapOf("input_ids" to a, "attention_mask" to m)).use { res ->
                    @Suppress("UNCHECKED_CAST") (res[0].value as Array<FloatArray>)[0]
                }
            }
        }
        val mx = out.max(); val e = FloatArray(out.size) { exp((out[it] - mx).toDouble()).toFloat() }; val sum = e.sum()
        nluMs += (System.nanoTime() - t) / 1_000_000
        FloatArray(e.size) { e[it] / sum }
    }

    val decoder = VoiceDecoder(labels, nlu, pool, translit)

    data class Result(
        val audioSec: Float, val first: Ear, val indic: Heard, val second: Ear, val whisper: Heard?, val decision: VoiceDecoder.Decision,
        val nluOnlyTop: Pair<String, Float>, val decideMs: Long, val nluMs: Long, val totalMs: Long,
    )

    /** One spoken command, end to end. [useWhisper]: allow the second ear when the first is unsure. */
    fun run(pcm: FloatArray, first: Ear, second: Ear, context: VoiceContext?, streamed: Heard? = null): Result {
        val t0 = System.nanoTime()
        val a = hear(first, pcm, streamed)!!
        val p = nlu.probabilities(a.text); val i = p.indices.maxBy { p[it] }
        var b: Heard? = null
        nluMs = 0
        val td = System.nanoTime()
        val d = decoder.decide(a.text, if (second != Ear.NONE && second != first && available(second)) ({ hear(second, pcm, streamed).also { b = it }?.text }) else null, context)
        val decideMs = (System.nanoTime() - td) / 1_000_000 - (b?.ms ?: 0)
        return Result(pcm.size / 16000f, first, a, second, b, d, labels[i] to p[i], decideMs, nluMs, (System.nanoTime() - t0) / 1_000_000)
    }

    fun confirm(heard: String, action: String) = decoder.confirm(heard, action)
}
