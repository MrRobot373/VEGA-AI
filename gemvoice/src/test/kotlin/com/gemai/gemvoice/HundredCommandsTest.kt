package com.gemai.gemvoice

import com.gemai.gemcar.*
import com.gemai.gemvoice.nlu.*
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * One hundred commands across every feature, each checked against what it must do: the car's state, what went to the
 * phone, music or map, and what Gem says. qa/hundred.tsv: the commands before it, the command, the checks (all must
 * hold), and in words what should happen. The checks were written before the first run.
 */
class HundredCommandsTest {
    class Row(val n: Int, val feature: String, val lang: String, val car: String, val setup: String, val say: String, val check: String, val want: String)
    class Result(val row: Row, val reply: Reply?, val asked: Reply?, val failed: List<String>, val log: List<String>, val changed: String)

    private val nlu = Nlu.load(File("src/main/resources/nlu/catalogue.json").readText())
    val rows = File("src/test/resources/qa/hundred.tsv").readLines().drop(1).map { it.split('\t') }.map { Row(it[0].toInt(), it[1], it[2], it[3], it[4], it[5], it[6], it[7]) }

    /** Runs one row. [hear]: picks the words from what several recognisers wrote, instead of the typed ones. */
    fun run(r: Row, hear: ((GemBrain) -> String)? = null): Result {
        val (power, code) = when (r.car) { "PETROL" -> "ICE" to "GMS SE PET"; "HYBRID" -> "HEV" to "GMS SV HEV"; else -> "EV" to "GMS SE EV" }
        val env = QaMatrixTest.QaEnv(power, code, QaMatrixTest().initial(if (r.car == "DRIVING") setOf("driving") else emptySet())); val b = GemBrain(nlu, env, clock = { 1_000_000L })
        r.setup.split(">>").filter { it.isNotBlank() }.forEach { b.handle(it.trim()) }
        env.log.clear(); val before = flat(env.car.state.value); val set0 = env.settings.toMap(); val vol0 = env.vol
        val words = hear?.invoke(b) ?: r.say
        var reply: Reply? = if (words.isBlank()) null else b.handle(words); var asked: Reply? = null
        // Heard by one ear only, Gem asks first; the driver says yes.
        if (hear != null && reply?.kind == Kind.ASK && reply.intent == "dialog.confirm") { asked = reply; b.unsureHearing = false; b.loneHearing = false; b.alsoHeard = emptyList(); reply = b.handle("yes") }
        val after = flat(env.car.state.value)
        fun value(k: String): String? = when { k == "vol" -> env.vol.toString(); k.startsWith("set.") -> env.settings[k.removePrefix("set.")].toString(); else -> after[k] }
        fun holds(c: String): Boolean {
            if (c == "still") return before == after && set0 == env.settings && env.log.isEmpty() && vol0 == env.vol
            val m = Regex("([\\w.]+?)(!=|=|~|<|>)(.*)").matchEntire(c)!!; val (k, op, x) = m.destructured
            if (k == "say") return Regex(x, RegexOption.IGNORE_CASE).containsMatchIn(reply?.en.orEmpty())
            if (k == "log") return env.log.any { Regex(if (x.startsWith("milk")) Regex.escape(x) else x, RegexOption.IGNORE_CASE).containsMatchIn(it) }
            if (k == "kind") return reply?.kind?.name == x
            val v = value(k) ?: return false; val a = v.toDoubleOrNull(); val y = x.toDoubleOrNull()
            return when (op) { "~" -> x in v; "<" -> a!! < y!!; ">" -> a!! > y!!; "=" -> if (a != null && y != null) Math.abs(a - y) < 0.011 else v.equals(x, true); else -> if (a != null && y != null) Math.abs(a - y) > 0.001 else !v.equals(x, true) }
        }
        val changed = after.filter { (k, v) -> before[k] != v && !k.endsWith("Events") }.map { "${it.key}: ${before[it.key]} → ${it.value}" } + env.settings.filter { set0[it.key] != it.value }.map { "${it.key}: ${set0[it.key]} → ${it.value}" } + (if (vol0 != env.vol) listOf("volume: $vol0 → ${env.vol}") else emptyList())
        return Result(r, reply, asked, r.check.split(" ; ").filterNot(::holds), env.log.toList(), changed.joinToString("; "))
    }

    private fun flat(o: Any?, p: String = "", out: MutableMap<String, String> = linkedMapOf()): Map<String, String> {
        if (o == null || !o.javaClass.name.startsWith("com.gemai.gemcar") || o is Enum<*>) { out[p] = o.toString(); return out }
        for (m in o.javaClass.methods) if (m.parameterCount == 0 && m.declaringClass != Any::class.java && m.name.startsWith("get") && m.name.length > 3 && !m.name.contains("Companion") && m.name != "getClass" && m.name != "getWarnings" && m.name != "getBelted")
            flat(runCatching { m.invoke(o) }.getOrNull(), (if (p.isEmpty()) "" else "$p.") + m.name.substring(3).replaceFirstChar { it.lowercase() }, out)
        return out
    }

    @Test fun everyFeatureDoesWhatWasAsked() {
        val out = rows.map { run(it) }
        File("build/qa").mkdirs(); File("build/qa/hundred_results.tsv").writeText(out.joinToString("\n") { line(it, it.row.say) } + "\n")
        val bad = out.filter { it.failed.isNotEmpty() }
        println("QA hundred commands: ${out.size - bad.size} / ${out.size}")
        assertTrue(bad.joinToString("\n") { "${it.row.n} ${it.row.say}: wanted ${it.row.want}; failed ${it.failed}; ${it.reply?.intent} \"${it.reply?.en}\" ${it.log} ${it.changed}" }, bad.isEmpty())
    }
    fun line(r: Result, heard: String) = listOf(r.row.n, r.row.feature, r.row.lang, r.row.car, r.row.setup, r.row.say, heard, r.row.want, r.reply?.intent ?: "-", r.reply?.kind ?: "-", (r.asked?.let { "(asked first: ${it.en}) " } ?: "") + r.reply?.en.orEmpty().replace('\n', ' '), r.reply?.hi.orEmpty().replace('\n', ' '),
        r.changed, r.log.joinToString("; "), if (r.failed.isEmpty()) "PASS" else "FAIL: " + r.failed.joinToString(" & ")).joinToString("\t")

    // ------------------------------------------------------------------ what the hundred brought to light
    private lateinit var env: QaMatrixTest.QaEnv
    private fun brain(): GemBrain { env = QaMatrixTest.QaEnv("EV", "GMS SE EV", QaMatrixTest().initial(emptySet())); return GemBrain(nlu, env, clock = { 1_000_000L }) }

    /** To stop the children is to lock, never to unlock. */
    @Test fun childrenAndTheRearWindows() {
        for (t in listOf("stop the kids opening the windows", "prevent my kids from opening the rear windows", "don't let the children play with the windows", "bachchon ko khidki kholne mat do", "बच्चों को खिड़की खोलने मत दो"))
            assertTrue(t, brain().handle(t).intent == "body.window_lock.on" && env.settings["windowLock"] == true)
        for (t in listOf("stop the kids from opening the doors", "bachchon ko darwaza kholne mat do")) { brain().handle(t); assertTrue(t, env.car.state.value.childLock) }
        assertTrue(brain().handle("let the kids use the window buttons again").intent == "body.window_lock.off")
    }
    @Test fun aNameAfterPutOnIsMusicAndAThingIsNot() {
        for ((t, x) in listOf("put on some Shreya Ghoshal" to "shreya", "put on some jazz" to "jazz")) { brain().handle(t); assertTrue("$t ${env.log}", env.log.any { it.contains(x, true) }) }
        brain().handle("put on some lights"); assertTrue(env.log.none { it.startsWith("media") })
    }
    @Test fun moreBassIsNotLouder() { for (t in listOf("more bass", "bass badhao", "बेस बढ़ाओ", "turn the bass down a little")) { val r = brain().handle(t); assertTrue(t, r.intent == "media.bass.set" && env.vol == 50) }
        brain().handle("play all about that bass"); assertTrue(env.log.any { it.startsWith("media") }) }
    /** Half heard: asked for, not made up. Clearly said, 5 degrees is as cold as it goes. */
    @Test fun aLostNumberIsAskedFor() {
        val b = brain(); b.unsureHearing = true; assertTrue(b.handle("set it to 2 degrees").kind == Kind.ASK && env.car.state.value.climate.driverTemp == 20f); b.handle("22"); assertTrue(env.car.state.value.climate.driverTemp == 22f)
        brain().handle("make it 5 degrees"); assertTrue(env.car.state.value.climate.driverTemp == 15f)
        val w = brain(); assertTrue(w.handle("set the passenger window to तीस परसि").kind == Kind.ASK && !env.car.state.value.windows.anyOpen); w.handle("30"); assertTrue(env.car.state.value.windows.fr == .3f)
        val r = brain(); assertTrue(r.handle("remind me to pick up milk at pm").kind == Kind.ASK && env.log.isEmpty()); r.handle("7 pm"); assertTrue(env.log.toString(), env.log.any { it.contains("milk@") && it.contains("T19:00") })
    }
    /** "डिस्प्ले" has "प्ले" in it, and is no song. */
    @Test fun theDisplayIsNoSong() { brain().handle("स्विच द डिस्प्ले टू लाइक मॉक"); assertTrue(env.log.toString(), env.log.none { it.startsWith("media") }) }
    @Test fun halfAPassengerIsStillThePassenger() { for (t in listOf("एसमज़र साइड का टेमप्रेचर चौबीस करो", "sonsor side ka temperature 24 karo")) { brain().handle(t); val c = env.car.state.value.climate; assertTrue("$t $c", c.passengerTemp == 24f && c.driverTemp == 20f) } }
}
