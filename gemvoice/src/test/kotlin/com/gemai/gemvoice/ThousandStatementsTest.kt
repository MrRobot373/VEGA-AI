package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.*
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A thousand statements: commands for every feature, questions, conversation, danger, and talk that is not for Gem.
 * qa/thousand.tsv says for each what must have happened; that was written before the first run, and no sentence in it was
 * in the training data or an older test. Clauses are joined by " ; " (all must hold), " OR " inside a clause.
 */
class ThousandStatementsTest {
    private val nlu = Nlu.load(File("src/main/resources/nlu/catalogue.json").readText())

    @Test fun aThousandStatements() = score("thousand", "thousand statements", FLOOR)
    /** Written after the thousand had been worked through, and scored once before anything was changed for it: 227 of 249. */
    @Test fun theCheckOnIt() = score("thousand_check", "thousand check", 244)

    /** Ten kinds of mistake the thousand had in common, each in new words; the second half was scored once: 97 of 100, 48 before. */
    @Test fun lookAlikes() = score("lookalikes", "look-alikes", 193)
    @Test fun aMessageThatEndsInHaiIsSent() {
        for (t in listOf("rahul ko message karo gaadi aa gayi hai", "rahul ko keh do gaadi ready hai", "राहुल को मैसेज करो कि गाड़ी आ गई है")) org.junit.Assert.assertTrue(t, run(listOf("1", "", "", "EV", "", t, "log~send:Rahul Verma", ""))[7] == "ivi.send")
        for (t in listOf("koi naya message hai", "message aaya hai kya", "कोई मैसेज आया है क्या")) org.junit.Assert.assertTrue(t, run(listOf("1", "", "", "EV", "", t, "log!~send", ""))[7] == "ivi.read")
    }

    private fun score(file: String, name: String, floor: Int) {
        val out = File("src/test/resources/qa/$file.tsv").readLines().drop(1).filter { it.isNotBlank() }.map { it.split('\t') }.map(::run)
        File("build/qa").mkdirs(); File("build/qa/${file}_results.tsv").writeText(out.joinToString("\n") { it.joinToString("\t") } + "\n")
        val right = out.count { it.last() == "PASS" }
        println("QA $name: $right / ${out.size}")
        assertTrue("$right of ${out.size}", right >= floor)
    }

    internal fun run(c: List<String>): List<String> {
        val (car, setup, say) = listOf(c[3], c[4], c[5]); val check = c[6]
        val (power, code) = when (car) { "PETROL" -> "ICE" to "GMS SE PET"; "HYBRID" -> "HEV" to "GMS SV HEV"; else -> "EV" to "GMS SE EV" }
        val env = QaMatrixTest.QaEnv(power, code, QaMatrixTest().initial(when (car) { "DRIVING" -> setOf("driving"); "LOWBATTERY" -> setOf("lowBattery"); else -> emptySet() }))
        val b = GemBrain(nlu, env, clock = { 1_000_000L })
        setup.split(">>").filter { it.isNotBlank() }.forEach { b.handle(it.trim()) }
        env.log.clear(); val before = flat(env.car.state.value); val set0 = env.settings.toMap(); val vol0 = env.vol
        val r = b.handle(say); val after = flat(env.car.state.value)
        fun holds(x: String): Boolean {
            if (x == "still") return before == after && set0 == env.settings && env.log.isEmpty() && vol0 == env.vol
            val (k, op, y) = Regex("([\\w.]+?)(!=|!~|<=|=|~|<|>)(.*)").matchEntire(x)!!.destructured
            fun has(v: String) = Regex(y, RegexOption.IGNORE_CASE).containsMatchIn(v)
            if (k == "log") return if (op == "!~") env.log.none(::has) else env.log.any(::has)
            val v = when { k == "say" -> r.en; k == "kind" -> r.kind.name; k == "intent" -> r.intent; k == "vol" -> env.vol.toString(); k.startsWith("set.") -> env.settings[k.removePrefix("set.")].toString(); else -> after[k] ?: return false }
            val a = v.toDoubleOrNull(); val n = y.toDoubleOrNull(); val same = if (a != null && n != null) Math.abs(a - n) < 0.011 else v.equals(y, true)
            return when (op) { "~" -> has(v); "!~" -> !has(v); "=" -> same; "!=" -> !same; "<" -> a!! < n!!; "<=" -> a!! <= n!!; else -> a!! > n!! }
        }
        val failed = check.split(" ; ").filterNot { clause -> clause.split(" OR ").any(::holds) }
        val changed = after.filter { (k, v) -> before[k] != v && !k.endsWith("Events") }.map { "${it.key}: ${before[it.key]} → ${it.value}" } + env.settings.filter { set0[it.key] != it.value }.map { "${it.key}: ${set0[it.key]} → ${it.value}" } + (if (vol0 != env.vol) listOf("volume: $vol0 → ${env.vol}") else emptyList())
        return c.take(6) + listOf(c[7], r.intent, r.kind.name, r.en.replace('\n', ' '), r.hi.replace('\n', ' '), changed.joinToString("; "), env.log.joinToString("; "), if (failed.isEmpty()) "PASS" else "FAIL: " + failed.joinToString(" & "))
    }

    private fun flat(o: Any?, p: String = "", out: MutableMap<String, String> = linkedMapOf()): Map<String, String> {
        if (o == null || !o.javaClass.name.startsWith("com.gemai.gemcar") || o is Enum<*>) { out[p] = o.toString(); return out }
        for (m in o.javaClass.methods) if (m.parameterCount == 0 && m.declaringClass != Any::class.java && m.name.startsWith("get") && m.name.length > 3 && !m.name.contains("Companion") && m.name != "getClass" && m.name != "getWarnings" && m.name != "getBelted")
            flat(runCatching { m.invoke(o) }.getOrNull(), (if (p.isEmpty()) "" else "$p.") + m.name.substring(3).replaceFirstChar { it.lowercase() }, out)
        return out
    }

    private companion object { const val FLOOR = 990 }

    /** The names on the phone are in English letters, the Hindi recogniser writes Hindi ones. */
    @Test fun namesInEitherScript() {
        val phone = listOf("Mom", "Priya Mehta", "Rahul Verma", "Aarav Sharma", "Mahesh Kumar", "Didi", "Shreya", "Vikram Singh")
        for ((said, who) in listOf("राहुल" to "Rahul Verma", "राहुल को" to "Rahul Verma", "प्रिया" to "Priya Mehta", "आरव" to "Aarav Sharma", "महेश" to "Mahesh Kumar", "विक्रम" to "Vikram Singh", "श्रेया" to "Shreya", "प्रिया मेहता" to "Priya Mehta",
            "mummy" to "Mom", "maa" to "Mom", "मम्मी" to "Mom", "माँ" to "Mom", "my mother" to "Mom", "दीदी" to "Didi", "sister" to "Didi", "कहूल" to "Rahul Verma")) org.junit.Assert.assertEquals(said, who, PeopleNames.find(said, phone))
        // Nobody of that name: not the next best one ("ma" is not Mahesh, "papa" is not on this phone).
        for (said in listOf("papa", "पापा", "ma'am", "रोहित", "सुरेश", "सिमरन", "the", "को", "")) org.junit.Assert.assertNull(said, PeopleNames.find(said, phone))
    }
}
