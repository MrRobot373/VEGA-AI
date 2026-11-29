package com.vega.ivi.assistant.llm

import com.vega.ivi.voice.nlu.Lang
import com.vega.ivi.voice.nlu.Nlu
import com.vega.ivi.voice.nlu.Parse

/** What the on-device model decided for something the command engine could not place. */
sealed interface LlmDecision {
    /** The driver wants one of the offered commands. */
    data class Command(val parse: Parse) : LlmDecision
    /** Chat or a general question: say this. */
    data class Answer(val text: String) : LlmDecision
    /** Nothing usable came back (empty, timeout, model missing). */
    data object Unsure : LlmDecision
}

/**
 * Qwen chat format, written out. LiteRT-LM 0.16's Conversation API sent this model an empty user turn (every answer
 * was the same canned apology), so both the app and the eval drive a raw Session with this text. The empty think
 * block switches Qwen3's reasoning off, which keeps replies short and fast.
 */
object QwenChat {
    /** [examples] are earlier (user, assistant) turns shown to the model as worked examples. */
    fun format(system: String, user: String, examples: List<Pair<String, String>> = emptyList()): String = buildString {
        if (system.isNotBlank()) append("<|im_start|>system\n").append(system).append("<|im_end|>\n")
        for ((u, a) in examples) {
            append("<|im_start|>user\n").append(u).append("<|im_end|>\n")
            append("<|im_start|>assistant\n<think>\n\n</think>\n\n").append(a).append("<|im_end|>\n")
        }
        append("<|im_start|>user\n").append(user).append("<|im_end|>\n")
        append("<|im_start|>assistant\n<think>\n\n</think>\n\n")
    }
}

/**
 * Stops generation early: a character budget, a time budget, and a guard against the degenerate loops small models fall
 * into (measured: one Hindi reply repeated a single word for 300 s). Feed it streamed pieces; stop when it returns false.
 */
class StreamLimiter(private val maxChars: Int = 360, private val timeoutMs: Long = 6_000, private val now: () -> Long = System::currentTimeMillis) {
    private val start = now()
    private val sb = StringBuilder()
    val text: String get() = sb.toString()
    var stoppedEarly = false; private set

    fun accept(piece: String): Boolean {
        sb.append(piece)
        val stop = sb.length >= maxChars || now() - start > timeoutMs || looping() || "<|im_end|>" in sb
        if (stop) stoppedEarly = true
        return !stop
    }

    private fun looping(): Boolean {
        val words = sb.split(' ', '\n').filter { it.isNotBlank() }.takeLast(8)
        return words.size == 8 && words.toSet().size <= 2
    }
}

/** A text-in, text-out on-device model. Implementations: LiteRT-LM on Android, the same engine on the JVM for evals. */
interface LocalLlm {
    val name: String
    /** One independent request: [system] instruction, worked [examples], then [user] → the model's reply. */
    fun complete(system: String, user: String, examples: List<Pair<String, String>> = emptyList()): String
}

/**
 * Prompting for a small model (Qwen3 0.6B class). Measured on the real model: asking it to "pick a command letter OR
 * answer" in one prompt made it pick unrelated commands for plain questions. So each call has one simple job:
 *  - CHOOSE: the command engine had a weak guess. The model sees the closest commands as a lettered list and replies
 *    with one letter or NONE (worked examples included). It never invents commands.
 *  - ANSWER: nothing matched (chat, a question). The model just replies in one or two sentences, no command list.
 * Whatever it picks still goes through VEGA's "Did you mean …?" confirmation and the simulator's safety checks.
 */
class LlmRouter(private val nlu: Nlu, private val maxCandidates: Int = 5) {

    data class Prompt(val system: String, val user: String, val examples: List<Pair<String, String>>, val candidates: List<Parse>)

    fun choosePrompt(text: String): Prompt {
        val cands = nlu.candidates(text, maxCandidates)
        val list = cands.mapIndexed { i, p -> "${LETTERS[i]}) ${nlu.describe(p, Lang.EN)}" }.joinToString("\n")
        val system = "You match what a car driver said to one car command. Reply with only the letter of the command that " +
            "does what the driver wants, or NONE if no command fits. Do not explain."
        return Prompt(system, "Commands:\n$list\nDriver said: $text", CHOOSE_EXAMPLES, cands)
    }

    fun answerPrompt(text: String, lang: Lang): Prompt {
        val language = if (lang == Lang.HI) "Hindi (Devanagari script)" else "English"
        val system = "You are VEGA, the friendly voice assistant in a car. Reply to the driver in one or two short " +
            "sentences in $language. Be warm and helpful. If you are not sure of a fact, say you are not sure. " +
            "You cannot see the road or change anything in the car in this reply."
        return Prompt(system, text, emptyList(), emptyList())
    }

    fun decideChoice(raw: String, prompt: Prompt): LlmDecision {
        val t = clean(raw).uppercase()
        if (t.startsWith("NONE")) return LlmDecision.Unsure
        val m = Regex("^(?:CMD\\s*)?([A-H])(?:\\b|\\))").find(t) ?: return LlmDecision.Unsure
        return prompt.candidates.getOrNull(LETTERS.indexOf(m.groupValues[1]))?.let { LlmDecision.Command(it) } ?: LlmDecision.Unsure
    }

    fun decideAnswer(raw: String): LlmDecision {
        val t = clean(raw)
        if (t.length < 2 || Regex("^(?:CMD\\b|[A-H]\\)?$|NONE)").containsMatchIn(t)) return LlmDecision.Unsure
        val cut = if (t.length > MAX_ANSWER_CHARS) t.take(MAX_ANSWER_CHARS).substringBeforeLast(' ') + "…" else t
        return LlmDecision.Answer(cut)
    }

    /**
     * [weakGuess]: the command engine produced a low-confidence or tied car command → try CHOOSE first;
     * anything else (or NONE) → ANSWER.
     */
    fun ask(llm: LocalLlm, text: String, lang: Lang, weakGuess: Boolean): LlmDecision = runCatching {
        if (weakGuess) {
            val p = choosePrompt(text)
            if (p.candidates.isNotEmpty()) {
                val d = decideChoice(llm.complete(p.system, p.user, p.examples), p)
                if (d is LlmDecision.Command) return@runCatching d
            }
        }
        val a = answerPrompt(text, lang)
        decideAnswer(llm.complete(a.system, a.user, a.examples))
    }.getOrElse { LlmDecision.Unsure }

    companion object {
        private const val LETTERS = "ABCDEFGH"
        private const val MAX_ANSWER_CHARS = 240

        private val CHOOSE_EXAMPLES = listOf(
            "Commands:\nA) turn on the seat heater\nB) set the temperature to 22 degrees\nC) open the sunroof\nDriver said: my seat is freezing" to "A",
            "Commands:\nA) close all windows\nB) open the glovebox\nC) play music\nDriver said: who is the prime minister of India" to "NONE",
            "Commands:\nA) decrease the volume\nB) increase the fan speed\nC) turn off the radio\nDriver said: gaana bahut tez hai" to "A",
        )

        /** Drops Qwen thinking blocks, chat-format leftovers, markdown and stray quotes. */
        fun clean(raw: String): String = raw
            .replace(Regex("(?s)<think>.*?</think>"), "")
            .replace(Regex("(?s)<think>.*"), "")
            .replace(Regex("<\\|im_end\\|>.*", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("[*_#`]+"), "")
            .lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
            .trim().trim('"')
    }
}
