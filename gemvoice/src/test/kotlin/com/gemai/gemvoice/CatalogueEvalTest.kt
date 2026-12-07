package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Nlu
import com.gemai.gemvoice.nlu.Parse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Runs every catalogue example phrase (EN / HI / Hinglish) through the NLU with that exact phrase hidden from the
 * retrieval index (leave-one-out), so the score measures generalisation from the sibling phrases rather than recall
 * of the test phrase itself. Writes build/reports/nlu/catalogue-eval.md.
 */
class CatalogueEvalTest {
    private val fills = mapOf(
        "{contact}" to "Yash", "{song}" to "Hanuman Chalisa", "{artist}" to "Badshah", "{album}" to "Aashiqui 2",
        "{playlist}" to "workout", "{place}" to "railway station", "{message}" to "I am on my way", "{task}" to "buy milk",
        "{time}" to "7 pm", "{name}" to "Rahul",
        "{समय}" to "शाम 7 बजे", "{काम}" to "दूध लेना", "{कलाकार}" to "बादशाह", "{स्थान}" to "रेलवे स्टेशन", "{नाम}" to "राहुल",
        "{एल्बम}" to "आशिकी 2", "{प्लेलिस्ट}" to "वर्कआउट", "{संदेश}" to "मैं रास्ते में हूँ", "{संपर्क}" to "यश", "{गाना}" to "हनुमान चालीसा",
    )
    /** Phrases the workbook itself assigns to more than one entry (front vs rear wiper/washer); either answer is valid. */
    private val collisions = mapOf(
        "VG-0136" to "wiper.rear.single", "VG-0144" to "wiper.front.single",
        "VG-0137" to "washer.rear.spray", "VG-0145" to "washer.front.spray",
    )
    private fun fill(p: String) = fills.entries.fold(p) { acc, (k, v) -> acc.replace(k, v) }

    private val askFamily = mapOf(
        "dialog.ask_door" to listOf("body.door.", "body.lock."),
        "dialog.ask_window" to listOf("window."),
        "dialog.ask_seat" to listOf("seat."),
    )

    private fun correct(id: String, phrase: String, expIntent: String, expZone: String?, p: Parse): Boolean {
        if (collisionPhrases.contains(phrase) && p.intent == collisions[id]) return true
        if (expIntent.startsWith("routine.") && p.isCompound) return true
        askFamily[expIntent]?.let { fam -> return p.needsZone && fam.any { p.intent.startsWith(it) } || p.intent == expIntent }
        return p.intent == expIntent && (expZone == null || p.zone == expZone)
    }

    private val collisionPhrases = setOf("single wipe karo", "glass par spray karo", "शीशा एक बार साफ करो", "शीशा धो दो")

    @Test
    fun catalogueLeaveOneOut() {
        val nlu = Nlu.load(File("src/main/resources/nlu/catalogue.json").readText())
        data class Row(val id: String, val domain: String, val lang: String, val phrase: String, val exp: String, val zone: String?, val got: Parse, val ok: Boolean)
        val rows = ArrayList<Row>()
        for (e in nlu.entries) for ((lang, list) in e.ex) for (ph in list) {
            val p = nlu.parseExcluding(e.id, ph, fill(ph))
            rows += Row(e.id, e.domain, lang, ph, e.intent, e.zone, p, correct(e.id, ph, e.intent, e.zone, p))
        }
        val total = rows.size; val ok = rows.count { it.ok }
        val sb = StringBuilder("# NLU catalogue evaluation (leave-one-out)\n\n")
        sb.append("Overall: **$ok / $total = ${"%.1f".format(100.0 * ok / total)}%**\n\n| Language | Correct | Total | % |\n|---|---:|---:|---:|\n")
        rows.groupBy { it.lang }.toSortedMap().forEach { (l, r) -> val c = r.count { it.ok }; sb.append("| $l | $c | ${r.size} | ${"%.1f".format(100.0 * c / r.size)} |\n") }
        sb.append("\n| Domain | Correct | Total | % |\n|---|---:|---:|---:|\n")
        rows.groupBy { it.domain }.toSortedMap().forEach { (d, r) -> val c = r.count { it.ok }; sb.append("| $d | $c | ${r.size} | ${"%.1f".format(100.0 * c / r.size)} |\n") }
        sb.append("\n## Failures\n\n| ID | Lang | Phrase | Expected | Got | Conf |\n|---|---|---|---|---|---:|\n")
        rows.filter { !it.ok }.forEach { r ->
            val got = if (r.got.isCompound) "compound(${r.got.parts.joinToString { it.intent }})" else "${r.got.intent}${r.got.zone?.let { "@$it" } ?: ""}${if (r.got.needsZone) "?zone" else ""}"
            sb.append("| ${r.id} | ${r.lang} | ${r.phrase.replace("|", "/")} | ${r.exp}${r.zone?.let { "@$it" } ?: ""} | $got | ${"%.2f".format(r.got.confidence)} |\n")
        }
        val out = File("build/reports/nlu/catalogue-eval.md"); out.parentFile.mkdirs(); out.writeText(sb.toString())
        println("NLU catalogue leave-one-out: $ok/$total = ${"%.1f".format(100.0 * ok / total)}%")
        rows.groupBy { it.lang }.forEach { (l, r) -> println("  $l: ${r.count { it.ok }}/${r.size}") }
        assertTrue("accuracy regression", ok.toDouble() / total >= MIN_ACCURACY)
    }

    companion object { const val MIN_ACCURACY = 0.97 }
}
