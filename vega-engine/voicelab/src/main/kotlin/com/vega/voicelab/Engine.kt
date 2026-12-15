package com.vega.voicelab

import android.content.Context
import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.vega.engine.nlu.IntentModel
import com.vega.engine.nlu.TextNorm
import com.vega.engine.nlu.Tokenizer
import com.vega.engine.voice.Nlu
import com.vega.engine.voice.SoundIndex
import com.vega.engine.voice.Transliterator
import com.vega.engine.voice.VoiceContext
import com.vega.engine.voice.VoiceDecoder
import java.io.File

/** Everything the lab runs, with a timer around each stage. All calls are blocking: run them off the main thread. */
class Engine(private val ctx: Context, val threads: Int) {
    private val assets: AssetManager = ctx.assets
    val loadMs = LinkedHashMap<String, Long>()

    private fun <T> timed(name: String, f: () -> T): T { val t = System.nanoTime(); val r = f(); loadMs[name] = (System.nanoTime() - t) / 1_000_000; return r }

    val labels: List<String> = timed("labels") { Regex("\"([^\"]+)\"").findAll(assets.open("nlu/labels.json").bufferedReader().readText()).map { it.groupValues[1] }.toList() }
    private val tokenizer = timed("tokenizer") { Tokenizer.fromTsv(assets.open("nlu/vocab.tsv").bufferedReader().lineSequence()) }
    private val nluModel: IntentModel = timed("nlu model") { assets.open("nlu/vega_nlu.f32.bin").use { IntentModel(it) } }
    private val indic: OfflineRecognizer = timed("IndicConformer") {
        OfflineRecognizer(assets, OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80, dither = 0f),
            modelConfig = OfflineModelConfig(nemo = OfflineNemoEncDecCtcModelConfig(model = "indic/model.int8.onnx"),
                tokens = "indic/tokens.txt", numThreads = threads, debug = false, provider = "cpu"),
        ))
    }
    private val pool = timed("sound pool") { SoundIndex.fromTsv(assets.open("voice/sound_pool.tsv").bufferedReader().lineSequence()) }
    private val translit = timed("lexicon") { Transliterator.fromTsv(assets.open("voice/lexicon.tsv").bufferedReader().lineSequence(),
        assets.open("voice/english_keys.txt").bufferedReader().readLines().asSequence()) }

    /** Whisper in two sizes: tiny.en (103 MB, the light English ear) and small (375 MB). English only. */
    class WhisperSize(val name: String, val label: String, val repo: String) {
        val files get() = listOf("$name-tokens.txt", "$name-encoder.int8.onnx", "$name-decoder.int8.onnx")
    }
    val tinySize = WhisperSize("tiny.en", "Whisper tiny.en", "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny.en/resolve/main/")
    val smallSize = WhisperSize("small", "Whisper small", "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main/")
    private val whispers = HashMap<String, OfflineRecognizer>()
    val whisperDir = File(ctx.getExternalFilesDir(null), "whisper")
    /** tiny.en ships inside the app (assets/whisper/); other sizes are downloaded into [whisperDir]. */
    private fun bundled(w: WhisperSize) = runCatching { assets.list("whisper")?.toSet() ?: emptySet() }.getOrDefault(emptySet()).containsAll(w.files)
    fun hasFiles(w: WhisperSize) = bundled(w) || w.files.all { File(whisperDir, it).length() > 0 }
    fun loaded(w: WhisperSize) = whispers.containsKey(w.name)
    val hasWhisperFiles get() = hasFiles(smallSize)
    val whisperLoaded get() = loaded(smallSize)

    fun loadWhisper(w: WhisperSize = smallSize) {
        if (loaded(w) || !hasFiles(w)) return
        val inApp = bundled(w)
        fun path(f: String) = if (inApp) "whisper/$f" else File(whisperDir, f).path
        whispers[w.name] = timed(w.label) {
            OfflineRecognizer(if (inApp) assets else null, OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80, dither = 0f),
                modelConfig = OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(encoder = path("${w.name}-encoder.int8.onnx"),
                        decoder = path("${w.name}-decoder.int8.onnx"), language = "en", task = "transcribe"),
                    tokens = path("${w.name}-tokens.txt"), numThreads = threads, debug = false, provider = "cpu"),
            ))
        }
    }

    /** Frees a Whisper size (two big models at once is what made the head unit slow). */
    fun unloadWhisper(w: WhisperSize) { whispers.remove(w.name)?.release() }

    // ---- Nemotron 3.5 streaming (optional, downloaded) ----
    val nemotronDir = File(ctx.getExternalFilesDir(null), "nemotron")
    val hasNemotronFiles get() = Nemotron.present(nemotronDir)
    var nemotron: Nemotron? = null; private set
    fun loadNemotron() { if (nemotron == null && hasNemotronFiles) nemotron = timed("Nemotron 3.5") { Nemotron(nemotronDir, threads) } }

    enum class Ear(val label: String) { INDIC("IndicConformer"), NEMOTRON("Nemotron 3.5"), WHISPER_TINY("Whisper tiny.en"), WHISPER("Whisper small"), NONE("none") }

    fun available(e: Ear) = when (e) {
        Ear.INDIC, Ear.NONE -> true; Ear.WHISPER -> loaded(smallSize); Ear.WHISPER_TINY -> loaded(tinySize); Ear.NEMOTRON -> nemotron != null
    }

    /** [streamed]: a Nemotron result already decoded while recording. */
    fun hear(e: Ear, pcm: FloatArray, streamed: Heard?): Heard? = when (e) {
        Ear.INDIC -> recogniseIndic(pcm)
        Ear.WHISPER -> recogniseWhisper(pcm, smallSize)
        Ear.WHISPER_TINY -> recogniseWhisper(pcm, tinySize)
        Ear.NEMOTRON -> streamed ?: nemotron?.transcribe(pcm)
        Ear.NONE -> null
    }

    data class Heard(val text: String, val ms: Long)

    /** Run the English second ear only if at least this share of the heard words are English. */
    var englishGate = 0.3

    fun recogniseIndic(pcm: FloatArray): Heard = recognise(indic, pcm)
    fun recogniseWhisper(pcm: FloatArray, w: WhisperSize = smallSize): Heard? = whispers[w.name]?.let { recognise(it, pcm) }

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
        val ids = intArrayOf(tokenizer.bosId) + tokenizer.encode(TextNorm.normalize(text)).take(nluModel.maxLen - 1)
        val p = nluModel.probabilities(ids)
        nluMs += (System.nanoTime() - t) / 1_000_000
        p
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
        // Whisper is our English ear: only worth its ~1.5 s when the command sounds English.
        val worth = (second != Ear.WHISPER && second != Ear.WHISPER_TINY) || translit.englishShare(a.text) >= englishGate
        val d = decoder.decide(a.text, if (worth && second != Ear.NONE && second != first && available(second)) ({ hear(second, pcm, streamed).also { b = it }?.text }) else null, context)
        val decideMs = (System.nanoTime() - td) / 1_000_000 - (b?.ms ?: 0)
        return Result(pcm.size / 16000f, first, a, second, b, d, labels[i] to p[i], decideMs, nluMs, (System.nanoTime() - t0) / 1_000_000)
    }

    fun confirm(heard: String, action: String) = decoder.confirm(heard, action)

    fun englishShare(text: String) = translit.englishShare(text)
}
