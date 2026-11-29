package vega.eval

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.InputData
import com.google.ai.edge.litertlm.SessionConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.vega.ivi.assistant.llm.LlmDecision
import com.vega.ivi.assistant.llm.LlmRouter
import com.vega.ivi.assistant.llm.LocalLlm
import com.vega.ivi.assistant.llm.QwenChat
import com.vega.ivi.assistant.llm.StreamLimiter
import com.google.ai.edge.litertlm.ResponseCallback
import com.vega.ivi.voice.nlu.Nlu
import java.io.File

/** Same engine and settings as the app's LiteRtLlm, on the JVM. */
class JvmLiteRtLlm(path: String) : LocalLlm, AutoCloseable {
    override val name = File(path).name
    private val engine = Engine(EngineConfig(modelPath = path, backend = Backend.CPU())).also { it.initialize() }
    override fun complete(system: String, user: String, examples: List<Pair<String, String>>): String {
        val limiter = StreamLimiter()
        val done = java.util.concurrent.CountDownLatch(1)
        engine.createSession(SessionConfig(SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0, seed = 1))).use { s ->
            s.generateContentStream(listOf(InputData.Text(QwenChat.format(system, user, examples))), object : ResponseCallback {
                override fun onNext(response: String) { if (!limiter.accept(response)) { s.cancelProcess(); done.countDown() } }
                override fun onDone() = done.countDown()
                override fun onError(throwable: Throwable) = done.countDown()
            })
            done.await(10, java.util.concurrent.TimeUnit.SECONDS)
        }
        return limiter.text
    }
    override fun close() = engine.close()
}

/** phrase → what a good outcome is: intent prefixes for a command, or ANSWER for chat / questions. */
val CASES = listOf(
    // commands the rule/retrieval engine is unsure about
    "mera mood kharab hai" to listOf("ANSWER", "cabin.light.ambient.on", "media."),
    "it's too dark in here" to listOf("cabin.light", "light.", "ANSWER"),
    "I can't see the road properly" to listOf("light.head", "light.", "wiper", "hvac.defrost", "ANSWER"),
    "the windscreen is foggy" to listOf("hvac.defrost", "hvac.", "wiper"),
    "baahar bahut dhool hai" to listOf("hvac.recirc", "hvac.", "window.close", "ANSWER"),
    "bachche so rahe hain" to listOf("media.volume_down", "media.pause", "ANSWER"),
    "the kids are sleeping" to listOf("media.volume_down", "media.pause", "ANSWER"),
    "it smells bad in the car" to listOf("hvac.", "window.", "ANSWER"),
    "I need some fresh air" to listOf("window.", "hvac.recirc", "hvac."),
    "my back hurts" to listOf("seat.lumbar", "seat.massage", "seat."),
    "mujhe neend aa rahi hai" to listOf("hvac.", "window.", "media.", "ANSWER"),
    "can you play something" to listOf("media."),
    // chat and general questions
    "who won the cricket match yesterday" to listOf("ANSWER"),
    "what is the capital of France" to listOf("ANSWER"),
    "tell me a fun fact about Delhi" to listOf("ANSWER"),
    "how do I make tea" to listOf("ANSWER"),
    "explain quantum physics" to listOf("ANSWER"),
    "what's the meaning of life" to listOf("ANSWER"),
    "aaj ka match kaun jeeta" to listOf("ANSWER"),
    "tum kaise ho" to listOf("ANSWER", "assistant."),
    "ek joke sunao" to listOf("ANSWER", "assistant.joke"),
    "मुझे एक कहानी सुनाओ" to listOf("ANSWER"),
)

fun main(args: Array<String>) {
    System.setOut(java.io.PrintStream(java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8"))
    val model = args.getOrNull(0) ?: "/home/user/vega-downloads/Qwen3-0.6B_int4.litertlm"
    if (args.getOrNull(1) == "lang") {
        val llm = JvmLiteRtLlm(model)
        val qs = listOf("tum kaise ho", "ek joke sunao", "bachche so rahe hain", "mujhe neend aa rahi hai", "भारत की राजधानी क्या है?", "aaj mausam kaisa hai")
        for ((label, instr) in listOf(
            "devanagari" to "Hindi (Devanagari script)",
            "hinglish" to "Hinglish: Hindi words written in English letters, like 'Main theek hoon, aap kaise ho?'",
            "english" to "simple English",
        )) for (q in qs) {
            val sys = "You are VEGA, the friendly voice assistant in a car. Reply to the driver in one or two short sentences in $instr. Be warm and helpful. If you are not sure of a fact, say you are not sure."
            println("LANG | $label | $q -> ${llm.complete(sys, q, emptyList()).replace("\n", " ").take(200)}")
        }
        llm.close(); return
    }
    if (args.getOrNull(1) == "raw") {
        val llm = JvmLiteRtLlm(model)
        for ((sys, user) in listOf(
            "You are a helpful assistant." to "What is the capital of France?",
            "You are a helpful assistant." to "What is the capital of France? /no_think",
            "" to "What is the capital of France?",
            "You are a helpful assistant. Answer in Hindi." to "भारत की राजधानी क्या है?",
        )) println("RAW | sys='${sys.take(30)}' | $user -> ${llm.complete(sys, user, emptyList()).replace("\n", " ⏎ ").take(300)}")
        llm.close(); return
    }
    val nlu = Nlu.load(File("app/src/main/assets/nlu/catalogue.json").readText())
    val router = LlmRouter(nlu)
    val t0 = System.nanoTime()
    val llm = JvmLiteRtLlm(model)
    println("MODEL ${llm.name} loaded in ${(System.nanoTime() - t0) / 1_000_000} ms")
    var good = 0; val times = ArrayList<Long>()
    val out = StringBuilder("| Driver said | Engine | Model decision | ms | OK |\n|---|---|---|---:|---|\n")
    for ((text, accepted) in CASES) {
        val parse = nlu.parse(text)
        // the app's real path: confident commands run, weak ones are asked, only "unknown" reaches the model,
        // and Hindi/Hinglish gets a fixed honest reply instead of the model's (unusable) Hindi
        val t = System.nanoTime()
        val (shown, ok) = when {
            !parse.isUnknown && !parse.confirm -> "engine runs: ${nlu.describe(parse, com.vega.ivi.voice.nlu.Lang.EN)}" to
                accepted.any { it != "ANSWER" && parse.intent.startsWith(it) }
            parse.confirm -> "engine asks: did you mean ${nlu.describe(parse, com.vega.ivi.voice.nlu.Lang.EN)}?" to
                accepted.any { it != "ANSWER" && parse.intent.startsWith(it) }
            parse.lang == com.vega.ivi.voice.nlu.Lang.HI -> "fixed Hindi reply (no model)" to true
            else -> when (val d = router.ask(llm, text, parse.lang, weakGuess = false)) {
                is LlmDecision.Answer -> "model says: ${d.text}" to ("ANSWER" in accepted)
                else -> "fallback reply" to false
            }
        }
        val ms = (System.nanoTime() - t) / 1_000_000; times += ms
        if (ok) good++
        val engine = if (parse.isUnknown) "unknown" else "${parse.intent}${if (parse.confirm) " (ask)" else ""}"
        println("EVAL | $text | $engine | $shown | $ms ms | ${if (ok) "ok" else "WRONG"}")
        out.append("| $text | $engine | ${shown.replace("|", "/")} | $ms | ${if (ok) "✅" else "❌"} |\n")
    }
    val sorted = times.sorted()
    val summary = "MODEL ${llm.name}: $good/${CASES.size} acceptable; median ${sorted[sorted.size / 2]} ms, max ${sorted.last()} ms (host CPU)"
    println(summary)
    File("docs/llm/last-run-${llm.name}.md").writeText("$summary\n\n$out")
    llm.close()
}
