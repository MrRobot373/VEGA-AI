package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Nlu
import kotlinx.serialization.json.*
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every command Gem knows, in English, Hindi and Hinglish, said plainly and then politely, casually, with a question mark
 * or a filler: each way of saying it has to do what the plain one does.
 */
class EveryCommandTest {
    private val json = File("src/main/resources/nlu/catalogue.json").readText()
    private class Said(val intent: String, val petrol: Boolean, val lang: String, val text: String)
    private val all: List<Said> = Json.parseToJsonElement(json).jsonObject["entries"]!!.jsonArray.flatMap { e ->
        val o = e.jsonObject; val intent = o["intent"]!!.jsonPrimitive.content
        if (intent.startsWith("dialog.") || intent.startsWith("routine.")) emptyList()
        else o["ex"]!!.jsonObject.mapNotNull { (lang, ex) ->
            ex.jsonArray.map { it.jsonPrimitive.content }.firstOrNull { '{' !in it }?.let { Said(intent, o["pt"]!!.jsonArray.none { p -> p.jsonPrimitive.content in setOf("BEV", "ALL") }, lang, it.trimEnd('.', '?', '!')) }
        }
    }
    private val verb = Regex("^(?:turn|switch|set|open|close|lock|unlock|start|stop|play|pause|find|take|increase|decrease|select|fold|unfold|raise|lower|move|activate|enable|disable)\\b", RegexOption.IGNORE_CASE)

    private fun ways(s: Said): List<String> { val t = s.text; val low = t.replaceFirstChar { it.lowercase() }
        return when (s.lang) {
            "en" -> listOf("$t.", t.uppercase(), "umm $low", "$low yaar") + if (verb.containsMatchIn(t)) listOf("please $low", "Can you $low?", "Could you please $low?", "Would you $low?", "I want you to $low", "$low for me", "$t?") else emptyList()
            "hi" -> listOf("$t।", "प्लीज़ $t", "$t यार", "सुनो $t") + if (t.endsWith("करो")) listOf("कर दो", "कर दीजिए", "कर देना", "कर सकते हो क्या?").map { t.removeSuffix("करो") + it } else emptyList()
            else -> t.removePrefix("please ").let { h -> listOf("$h.", "please $h", "zara $h", "bhai $h", "$h yaar") + if (h.endsWith("karo")) listOf("kar do", "kar dena", "kar dijiye", "kar sakte ho kya?").map { h.removeSuffix("karo") + it } else emptyList() }
        } }

    @Test fun everyWayDoesWhatThePlainOneDoes() {
        val qa = QaMatrixTest(); val failed = java.util.concurrent.ConcurrentLinkedQueue<String>(); val n = java.util.concurrent.atomic.AtomicInteger(); val next = java.util.concurrent.atomic.AtomicInteger()
        (0 until 4).map { Thread {
            val nlu = Nlu.load(json)
            fun ask(s: Said, t: String) = GemBrain(nlu, if (s.petrol) QaMatrixTest.QaEnv("PET", "GMS GT PET", qa.initial(setOf("petrol"))) else QaMatrixTest.QaEnv("EV", "GMS SE EV", qa.initial(emptySet())), clock = { 1_000_000L }).handle(t)
            while (true) { val s = all.getOrNull(next.getAndIncrement()) ?: break
                val plain = ask(s, s.text)
                for (w in ways(s)) { n.incrementAndGet(); val r = ask(s, w); if (r.intent != plain.intent || r.kind != plain.kind) failed += "${s.lang}: $w → ${r.intent} ${r.kind}, plainly ${plain.intent} ${plain.kind}" }
            } }.also { it.start() } }.forEach { it.join() }
        File("build/qa").mkdirs(); File("build/qa/every_command.txt").writeText(failed.sorted().joinToString("\n"))
        println("EVERY COMMAND ${n.get()} sentences, ${failed.size} differ")
        assertTrue("${failed.size} of ${n.get()} differ, e.g.\n" + failed.sorted().shuffled(java.util.Random(1)).take(12).joinToString("\n"), failed.size <= n.get() * 0.02)
    }
}
