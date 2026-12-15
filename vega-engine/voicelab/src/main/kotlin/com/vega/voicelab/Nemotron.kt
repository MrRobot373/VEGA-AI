package com.vega.voicelab

import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

/**
 * NVIDIA Nemotron 3.5 ASR streaming 0.6B (multilingual incl. Hindi and English, 560 ms chunks), via sherpa-onnx.
 * Streaming: audio is decoded on a worker thread *while* the driver speaks. What matters on the head unit is
 * [Session.finish]'s wait: the time from the end of speech to the final text. If the CPU cannot keep up, it grows.
 */
class Nemotron(dir: File, threads: Int) {
    companion object {
        val FILES = listOf("tokens.txt", "decoder.int8.onnx", "joiner.int8.onnx", "encoder.int8.onnx")
        const val URL = "https://huggingface.co/csukuangfj2/sherpa-onnx-nemotron-3.5-asr-streaming-0.6b-560ms-int8-2026-06-11/resolve/main/"
        fun present(dir: File) = FILES.all { File(dir, it).length() > 0 }
    }

    private val rec = OnlineRecognizer(null, OnlineRecognizerConfig(
        featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80, dither = 0f),
        modelConfig = OnlineModelConfig(
            transducer = OnlineTransducerModelConfig(encoder = File(dir, "encoder.int8.onnx").path, decoder = File(dir, "decoder.int8.onnx").path,
                joiner = File(dir, "joiner.int8.onnx").path),
            tokens = File(dir, "tokens.txt").path, numThreads = threads, debug = false, provider = "cpu", modelType = "nemo_transducer"),
        endpointConfig = EndpointConfig(), enableEndpoint = false, decodingMethod = "greedy_search",
    ))

    fun release() = rec.release()

    inner class Session {
        private val q = LinkedBlockingQueue<FloatArray>()
        private val end = FloatArray(0)
        @Volatile var computeMs = 0L; private set
        private var text = ""
        private val worker = thread(name = "nemotron") {
            val s = rec.createStream(""); s.setOption("language", "auto")
            while (true) {
                val chunk = q.take()
                val t = System.nanoTime()
                if (chunk === end) {
                    s.acceptWaveform(FloatArray(16000), 16000)   // 1 s of padding flushes the last chunk
                    s.inputFinished()
                }else s.acceptWaveform(chunk, 16000)
                while (rec.isReady(s)) rec.decode(s)
                computeMs += (System.nanoTime() - t) / 1_000_000
                if (chunk === end) { text = rec.getResult(s).text.trim(); s.release(); break }
            }
        }
        fun feed(chunk: FloatArray) { q.put(chunk) }
        /** Ends the utterance; returns the text and the wait after end of speech in ms. */
        fun finish(): Engine.Heard { val t = System.nanoTime(); q.put(end); worker.join(); return Engine.Heard(text, (System.nanoTime() - t) / 1_000_000) }
    }

    /** Whole clip at once (speed test): ms = total compute. */
    fun transcribe(pcm: FloatArray): Engine.Heard {
        val t = System.nanoTime(); val s = Session(); s.feed(pcm); val h = s.finish()
        return Engine.Heard(h.text, (System.nanoTime() - t) / 1_000_000)
    }
}
