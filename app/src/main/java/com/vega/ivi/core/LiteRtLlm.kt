package com.vega.ivi.core

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.InputData
import com.google.ai.edge.litertlm.ResponseCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.SessionConfig
import com.vega.ivi.assistant.llm.LocalLlm
import com.vega.ivi.assistant.llm.QwenChat
import com.vega.ivi.assistant.llm.StreamLimiter
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Where the on-device model lives and what state it is in (shown in Settings → Troubleshooting). */
sealed interface LlmStatus {
    data object NotInstalled : LlmStatus
    data class Loading(val name: String) : LlmStatus
    data class Ready(val name: String, val loadMs: Long) : LlmStatus
    data class Failed(val name: String, val reason: String) : LlmStatus
}

/**
 * Qwen3 0.6B (or another Qwen-format .litertlm) through Google LiteRT-LM on the CPU. Constructing it loads the model:
 * do that off the main thread. [complete] blocks for the reply (about 1–3 s on a desktop CPU; measure on the unit).
 * Uses a raw Session with the chat template written out: LiteRT-LM 0.16's Conversation API sent this model an empty
 * prompt (docs/llm/README.md).
 */
class LiteRtLlm(file: File, cacheDir: File) : LocalLlm, AutoCloseable {
    override val name: String = file.nameWithoutExtension
    private val engine = Engine(EngineConfig(modelPath = file.absolutePath, backend = Backend.CPU(), cacheDir = cacheDir.absolutePath))
        .also { it.initialize() }

    override fun complete(system: String, user: String, examples: List<Pair<String, String>>): String {
        val limiter = StreamLimiter()
        val done = CountDownLatch(1)
        engine.createSession(SessionConfig(SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0, seed = 1))).use { s ->
            s.generateContentStream(listOf(InputData.Text(QwenChat.format(system, user, examples))), object : ResponseCallback {
                override fun onNext(response: String) { if (!limiter.accept(response)) { s.cancelProcess(); done.countDown() } }
                override fun onDone() = done.countDown()
                override fun onError(throwable: Throwable) = done.countDown()
            })
            done.await(10, TimeUnit.SECONDS)
        }
        return limiter.text
    }

    override fun close() = engine.close()

    companion object {
        /** Models are installed by the owner (scripts/install_llm_model.sh), never bundled in the APK (600 MB). */
        fun dir(ctx: Context) = File(ctx.filesDir, "models/llm")
        fun find(ctx: Context): File? = dir(ctx).listFiles { f -> f.isFile && f.extension == "litertlm" }?.maxByOrNull { it.length() }
    }
}
