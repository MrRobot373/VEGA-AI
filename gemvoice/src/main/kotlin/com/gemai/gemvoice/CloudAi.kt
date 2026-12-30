package com.gemai.gemvoice

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.HttpURLConnection
import java.net.URL

/** Something that can answer a question Gem's own layers could not. Returns null when it can't (offline, no key, error). */
interface AiAnswerer {
    val tier: Tier
    fun answer(system: String, context: String, history: List<Pair<String, String>>, question: String): String?
}

/** A chat model Gem can use, as shown in the management screen. */
data class AiModel(val id: String, val label: String)

/**
 * A chat model behind an OpenAI-compatible endpoint (NVIDIA's API by default). The key is supplied by the app at call
 * time from its encrypted store; it is never part of the code. Models are tried in order, so a slow or failing first
 * choice falls back to the next.
 */
class CloudAi(
    private val baseUrl: String = NVIDIA_URL,
    private val models: () -> List<String>,
    private val key: () -> String?,
    private val timeoutMs: Int = 9000,
) : AiAnswerer {
    override val tier = Tier.CLOUD_AI

    /** The model that answered last, and how long it took (for the management screen). */
    @Volatile var lastModel: String? = null; private set
    @Volatile var lastMillis: Long = 0; private set
    @Volatile var lastError: String? = null; private set

    override fun answer(system: String, context: String, history: List<Pair<String, String>>, question: String): String? {
        val k = key()?.trim().orEmpty()
        if (k.isEmpty()) { lastError = "No API key"; return null }
        for (model in models()) {
            val t0 = System.currentTimeMillis()
            val text = runCatching { call(k, model, system, context, history, question) }
                .onFailure { lastError = it.message ?: it.javaClass.simpleName }.getOrNull()
            if (!text.isNullOrBlank()) {
                lastModel = model; lastMillis = System.currentTimeMillis() - t0; lastError = null
                return text
            }
        }
        return null
    }

    /**
     * One chat round with tools (OpenAI-compatible function calling). Returns the assistant message object, which holds
     * either "content" or "tool_calls"; null when every model failed.
     */
    fun chat(messages: kotlinx.serialization.json.JsonArray, tools: kotlinx.serialization.json.JsonArray?, maxTokens: Int = 400, timeout: Int = 5000): JsonObject? {
        val k = key()?.trim().orEmpty()
        if (k.isEmpty()) { lastError = "No API key"; return null }
        val all = models()
        for (model in all) {
            val t0 = System.currentTimeMillis()
            val body = buildJsonObject {
                put("model", model); put("temperature", 0.2); put("max_tokens", maxTokens)
                putJsonObject("chat_template_kwargs") { put("enable_thinking", false) }
                put("messages", messages)
                if (!tools.isNullOrEmpty()) { put("tools", tools); put("tool_choice", "auto") }
            }
            fun once() = runCatching { post(k, body, timeout) }.onFailure { lastError = it.message ?: it.javaClass.simpleName }.getOrNull()
            // Withdrawn by the provider: not asked again for a while, the next one answers at once.
            if (System.nanoTime() / 1_000_000 < (gone[model] ?: Long.MIN_VALUE)) continue
            // "Too many requests" and a hiccup of the service are often over in a second: worth one more try before a lesser model answers.
            val msg = once() ?: if (model == all.first() && lastError?.let { it.startsWith("HTTP 429") || it.startsWith("HTTP 50") } == true) { Thread.sleep(if (lastError!!.startsWith("HTTP 429")) 900 else 200); once() } else null
            if (msg == null && lastError?.let { it.startsWith("HTTP 404") || it.startsWith("HTTP 410") } == true) gone[model] = System.nanoTime() / 1_000_000 + 600_000
            if (msg != null) { lastModel = model; lastMillis = System.currentTimeMillis() - t0; lastError = null; return if (model == all.first()) msg else JsonObject(msg + (BACKUP to kotlinx.serialization.json.JsonPrimitive(true))) }
        }
        return null
    }

    /** Models the provider says it no longer has, and until when they are left alone. */
    private val gone = java.util.concurrent.ConcurrentHashMap<String, Long>()
    @Volatile private var warmedAt = Long.MIN_VALUE / 2
    /**
     * Opens the encrypted connection while the driver is still talking, so the question itself doesn't wait for it. The
     * connection is then kept and used again. Blocking; nothing is asked or sent but the greeting.
     */
    fun warm() {
        val now = System.nanoTime() / 1_000_000; if (now - warmedAt < 45_000) return
        warmedAt = now
        runCatching {
            val c = URL(baseUrl.trimEnd('/') + "/models").openConnection() as HttpURLConnection
            c.connectTimeout = 4000; c.readTimeout = 4000
            (if (c.responseCode in 200..299) c.inputStream else c.errorStream)?.use { i -> val b = ByteArray(8192); while (i.read(b) >= 0) Unit }
        }
    }

    private fun post(key: String, body: JsonObject, timeout: Int): JsonObject? {
        val c = URL(baseUrl.trimEnd('/') + "/chat/completions").openConnection() as HttpURLConnection
        var kept = false
        try {
            c.requestMethod = "POST"; c.doOutput = true
            c.connectTimeout = timeout; c.readTimeout = timeout
            c.setRequestProperty("Authorization", "Bearer $key")
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            if (code !in 200..299) error("HTTP $code " + runCatching { c.errorStream?.bufferedReader()?.readText()?.take(200) }.getOrNull().orEmpty())
            val json = Json.parseToJsonElement(c.inputStream.bufferedReader().use { it.readText() }.also { kept = true }).jsonObject
            return json["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message") as? JsonObject
        } finally { if (!kept) c.disconnect() }
    }

    private fun call(key: String, model: String, system: String, context: String, history: List<Pair<String, String>>, question: String): String? {
        val body = buildJsonObject {
            put("model", model)
            put("temperature", 0.3)
            put("max_tokens", 260)
            // Spoken answers need to come at once: no hidden reasoning before the reply.
            putJsonObject("chat_template_kwargs") { put("enable_thinking", false) }
            putJsonArray("messages") {
                addJsonObject { put("role", "system"); put("content", if (context.isBlank()) system else "$system\n\nFacts:\n$context") }
                for ((u, a) in history.takeLast(4)) {
                    addJsonObject { put("role", "user"); put("content", u) }
                    addJsonObject { put("role", "assistant"); put("content", a) }
                }
                addJsonObject { put("role", "user"); put("content", question) }
            }
        }
        val c = URL(baseUrl.trimEnd('/') + "/chat/completions").openConnection() as HttpURLConnection
        var kept = false
        try {
            c.requestMethod = "POST"; c.doOutput = true
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.setRequestProperty("Authorization", "Bearer $key")
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            if (code !in 200..299) error("HTTP $code")
            val json = Json.parseToJsonElement(c.inputStream.bufferedReader().use { it.readText() }.also { kept = true }).jsonObject
            val msg = json["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message") as? JsonObject ?: return null
            return clean(msg["content"]?.jsonPrimitive?.contentOrNull)
        } finally { if (!kept) c.disconnect() }
    }

    companion object {
        /** Marks a message of the backup model: fine for working the car, not to be trusted with facts. */
        const val BACKUP = "gem_backup"
        const val NVIDIA_URL = "https://integrate.api.nvidia.com/v1"
        val NVIDIA_MODELS = listOf(
            AiModel("nvidia/nemotron-3-ultra-550b-a55b", "Nemotron Ultra · best for Gem: the largest, about 1 s"),
            AiModel("nvidia/nemotron-3.5-lightning-30b-a3b", "Nemotron Lightning · smaller, the first to step in"),
            AiModel("nvidia/nemotron-3-nano-omni-30b-a3b-reasoning", "Nemotron Nano · small and quick, the second to step in"),
        )

        /** Drops any reasoning block and markdown a model adds despite the instructions. */
        fun clean(s: String?): String? = s
            ?.replace(Regex("(?s)<think>.*?</think>"), "")
            ?.replace(Regex("[*_#`]+"), "")
            ?.replace(Regex("\\s*\\n\\s*-\\s+"), " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }
}
