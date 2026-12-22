package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Nlu
import kotlinx.serialization.json.*
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The commands that are asked for less often, said the way people talk ("my head is touching the roof, bring me down"): one
 * English, one Hinglish and one Hindi sentence each. Right means the same as the plain command does or answers; a question
 * back counts as not right, even a sensible one. "fixed" sentences were used while improving Gem. The "fresh" ones are a random
 * draw of 120 commands, written before the model they first met was trained: at that first meeting 70% were right and 6% did
 * something else (51% and 15% before the improvement). They have been worked on since, so they are no longer fresh.
 */
class EverydayWordingTest {
    private class Row(val set: String, val command: String, val lang: String, val said: String)

    @Test fun lessCommonCommandsInEverydayWords() {
        val json = File("src/main/resources/nlu/catalogue.json").readText(); val qa = QaMatrixTest()
        val catalogue = Json.parseToJsonElement(json).jsonObject["entries"]!!.jsonArray.map { it.jsonObject }.groupBy { it["intent"]!!.jsonPrimitive.content }
        val rows = File("src/test/resources/qa/everyday.tsv").readLines().drop(1).filter { it.isNotBlank() }.map { l -> l.split('\t').let { Row(it[0], it[1], it[2], it[3]) } }
        val verdicts = arrayOfNulls<String>(rows.size); val replies = arrayOfNulls<String>(rows.size); val next = java.util.concurrent.atomic.AtomicInteger()
        (0 until 4).map { Thread {
            val nlu = Nlu.load(json)
            while (true) { val k = next.getAndIncrement(); val row = rows.getOrNull(k) ?: break; val entries = catalogue.getValue(row.command)
                val petrol = entries[0]["pt"]!!.jsonArray.none { it.jsonPrimitive.content in setOf("BEV", "ALL") }
                fun ask(t: String): Triple<Reply, Boolean, String> {
                    val v = if (petrol) QaMatrixTest.QaEnv("PET", "GMS GT PET", qa.initial(setOf("petrol"))) else QaMatrixTest.QaEnv("EV", "GMS SE EV", qa.initial(emptySet()))
                    val was = v.car.state.value; val s0 = v.settings.toMap(); val r = GemBrain(nlu, v, clock = { 1_000_000L }).handle(t)
                    return Triple(r, v.car.state.value != was || v.settings != s0 || v.log.isNotEmpty(), "${v.log}${v.settings.toSortedMap()}${v.car.state.value}")
                }
                // The plain command may name another colour or number than the sentence does.
                fun same(x: String) = x.lowercase().replace(Regex("\\b(?:red|green|blue|purple|orange|white|yellow|pink)\\b|[\\d.]+"), "#")
                val plain = entries.mapNotNull { e -> e["ex"]!!.jsonObject["en"]!!.jsonArray.map { it.jsonPrimitive.content }.firstOrNull { '{' !in it } }.map { ask(it) }
                val (r, changed, state) = ask(row.said)
                val right = r.intent == row.command && r.kind != Kind.ASK || plain.any { (p, pc, ps) -> r.intent == p.intent && r.kind == p.kind || r.kind == p.kind && same(r.en) == same(p.en) || changed && pc && state == ps }
                verdicts[k] = if (right) "right" else if (changed) "WRONG ACTION" else if (r.kind == Kind.ASK) "asked" else if (r.kind == Kind.UNKNOWN || r.intent == "assistant.chatter") "didn't know" else "other reply"
                replies[k] = "${r.intent}\t${r.en}"
            } }.also { it.start() } }.forEach { it.join() }
        File("build/qa").mkdirs(); File("build/qa/everyday_results.tsv").writeText("set\tcommand\tlang\tsaid\tresult\tintent\treply\n" + rows.indices.joinToString("\n") { "${rows[it].set}\t${rows[it].command}\t${rows[it].lang}\t${rows[it].said}\t${verdicts[it]}\t${replies[it]}" })
        for (set in listOf("fixed", "fresh")) { val i = rows.indices.filter { rows[it].set == set }; println("QA everyday $set: ${i.count { verdicts[it] == "right" }} / ${i.size}"); println("QA everyday $set wrong action: ${i.count { verdicts[it] == "WRONG ACTION" }} / ${i.size}") }
        val right = verdicts.count { it == "right" }; val wrong = verdicts.count { it == "WRONG ACTION" }
        assertTrue("$right of ${rows.size} right", right >= rows.size * 0.85); assertTrue("$wrong of ${rows.size} did something else", wrong <= rows.size * 0.02)
    }
}
