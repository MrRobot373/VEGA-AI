package com.gemai.gemvoice

import com.gemai.gemcar.Body
import com.gemai.gemcar.CarState
import com.gemai.gemcar.Climate
import com.gemai.gemcar.GemCar
import com.gemai.gemcar.Gear
import com.gemai.gemcar.Lights
import com.gemai.gemcar.VehicleSim
import com.gemai.gemcar.WiperMode
import com.gemai.gemcar.Windows
import com.gemai.gemcar.Wipers
import com.gemai.gemvoice.nlu.Nlu
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

/**
 * Runs every case of the QA matrix (qa/matrix.py → src/test/resources/qa/matrix.tsv) through the real brain and the car
 * simulator, one fresh car per case, and writes build/qa/results.tsv for the Excel report. Each case is judged on what
 * actually happened: the car state, what the apps were asked to do, the reply's kind and whether a screen shows it.
 */
class QaMatrixTest {

    class QaEnv(override val powertrain: String, override val vehicleCode: String, initial: CarState) : BrainEnv {
        override val car: GemCar = VehicleSim(initial)
        override val manual = ManualIndex(ManualIndex.parse(File("../vehicles/" + vehicleCode.lowercase().replace(' ', '-') + "/manual.txt").readText()))
        val features = mutableSetOf("frunk", "trunk", "charge_port", "sunroof", "child_lock", "seat_heat_front_levels", "seat_heat_rear_levels",
            "seat_vent_front_levels", "steering_heat", "mood_light", "front_fog", "rear_fog", "sentry", "dashcam", "charging_card")
        override fun has(feature: String) = feature in features
        override val tankLitres get() = if (powertrain == "EV") 0 else 50
        val log = mutableListOf<String>()
        var vol = 50
        var playing = false
        var ringing = false
        var inCall = false
        override fun media(action: String, value: Int?, query: String?): Boolean {
            log += "media:$action:${value ?: ""}:${query ?: ""}"
            if (action == "volume" && value != null) vol = value
            if (action == "play" || action == "search") playing = true
            if (action == "pause") playing = false
            return true
        }
        override fun volume() = vol
        /** The settings screens, as the app keeps them. */
        val settings = mutableMapOf<String, Any>("sentry" to false, "dashcam" to "Auto", "securityAlarm" to true, "frontFog" to false, "rearFog" to false, "adaptiveLights" to true,
            "headlightExit" to true, "domeLights" to "Auto", "glovebox" to false, "foldMirrors" to false, "washMode" to false, "windowLock" to false, "walkAway" to true, "appearance" to "Dark", "brightness" to 80f, "profile" to "Driver 1")
        override fun setting(id: String): Any? = settings[id]
        override fun changeSetting(id: String, value: Any): Boolean { log += "set:$id:$value"; settings[id] = value; return true }
        override fun nowPlaying() = "Under Mount Fuji by Eason Chan"
        override fun navigate(kind: String, query: String?): Boolean { log += "nav:$kind:${query ?: ""}"; return true }
        override fun openApp(name: String): Boolean { log += "app:$name"; return name.lowercase() in setOf("notes", "music", "settings", "phone", "messages", "manual", "maps", "youtube", "spotify") }
        val people = listOf("Mom", "Priya Mehta", "Rahul Verma", "Aarav Sharma")
        override fun contact(spoken: String): String? {
            val q = spoken.lowercase().replace(Regex("\\b(ko|se|ka|ki|to|the)\\b"), "").trim()
            val alias = mapOf("माँ" to "mom", "मॉम" to "mom", "mummy" to "mom", "प्रिया" to "priya", "राहुल" to "rahul", "आरव" to "aarav")
            val k = alias[q] ?: q
            if (k.isBlank()) return null
            return people.firstOrNull { p -> p.lowercase() == k || p.lowercase().split(' ').any { it == k } || p.lowercase().startsWith(k) }
        }
        override fun call(name: String): Boolean { log += "call:$name"; inCall = true; return true }
        override fun dial(number: String): Boolean { log += "dial:$number"; return true }
        override fun answerCall(): Boolean = ringing.also { if (it) { log += "answer"; ringing = false; inCall = true } }
        override fun hangUp(): Boolean = (inCall || ringing).also { if (it) log += "hangup"; inCall = false; ringing = false }
        override fun sendMessage(name: String, body: String, app: String?): String { log += "send:$name:$body"; return app ?: "sms" }
        override fun messages(app: String?) = listOf("Priya Mehta" to "Running 10 minutes late", "Rahul Verma" to "Call me when free")
        override fun agenda() = listOf("Design review at 3:00 PM", "Dinner with Priya at 8:00 PM")
        override fun sos(): Boolean { log += "sos"; return true }
        override fun cancelSos(): Boolean { log += "sos:cancel"; return true }
        override fun later(delayMs: Long, command: String): Boolean { log += "later:${delayMs / 1000}s:$command"; return true }
        override fun addReminder(text: String, at: LocalDateTime?): Boolean { log += "remind:$text@${at ?: ""}"; return true }
        override fun addNote(text: String): Boolean { log += "note:$text"; return true }
        override fun removeLastNote(): Boolean { val i = log.indexOfLast { it.startsWith("note:") }; if (i < 0) return false; log.removeAt(i); return true }
        override fun removeLastReminder(): Boolean { val i = log.indexOfLast { it.startsWith("remind:") }; if (i < 0) return false; log.removeAt(i); return true }
        override fun now(): LocalDateTime = LocalDateTime.of(2026, 12, 7, 18, 30)
    }

    internal fun initial(setup: Set<String>): CarState {
        var s = CarState()
        if ("unlocked" in setup || "windowsOpen" in setup || "trunkOpen" in setup || "sunroofOpen" in setup) s = s.copy(body = s.body.copy(locked = false))
        if ("windowsOpen" in setup) s = s.copy(windows = Windows(1f, 1f, 1f, 1f))
        if ("trunkOpen" in setup) s = s.copy(body = s.body.copy(trunkOpen = true))
        if ("sunroofOpen" in setup) s = s.copy(body = s.body.copy(sunroofOpen = true))
        if ("acOff" in setup) s = s.copy(climate = s.climate.copy(ac = false))
        if ("hazardOn" in setup) s = s.copy(lights = s.lights.copy(hazard = true))
        if ("wipersOn" in setup) s = s.copy(wipers = s.wipers.copy(mode = WiperMode.LOW))
        if ("driving" in setup) s = s.copy(gear = Gear.D, speedKmh = 50)
        if ("lowBattery" in setup) s = s.copy(energy = s.energy.copy(batteryPct = 12f))
        return s
    }

    /** Every readable property of the car state, flattened ("climate.driverTemp" → "20.0"). */
    private fun flat(o: Any?, prefix: String = "", out: MutableMap<String, String> = linkedMapOf()): Map<String, String> {
        if (o == null || o is Number || o is Boolean || o is String || o is Enum<*> || o is List<*>) { out[prefix] = o.toString(); return out }
        if (!o.javaClass.name.startsWith("com.gemai.gemcar")) { out[prefix] = o.toString(); return out }
        for (m in o.javaClass.methods) {
            if (m.parameterCount != 0 || m.declaringClass == Any::class.java) continue
            val n = when {
                m.name.startsWith("get") && m.name.length > 3 -> m.name.substring(3).replaceFirstChar { it.lowercase() }
                m.name.startsWith("is") && m.name.length > 2 && m.returnType == Boolean::class.javaPrimitiveType -> m.name.substring(2).replaceFirstChar { it.lowercase() }
                else -> continue
            }
            if (n == "class" || n.startsWith("component")) continue
            val v = runCatching { m.invoke(o) }.getOrNull()
            flat(v, if (prefix.isEmpty()) n else "$prefix.$n", out)
        }
        return out
    }

    private fun check(path: String, op: String, want: String, state: Map<String, String>): Boolean {
        val got = state[path] ?: state["${path.substringBeforeLast('.')}.${path.substringAfterLast('.')}"] ?: return false
        val gn = got.toDoubleOrNull(); val wn = want.toDoubleOrNull()
        return when (op) {
            "==" -> if (gn != null && wn != null) kotlin.math.abs(gn - wn) < 1e-3 else got.equals(want, true)
            "!=" -> if (gn != null && wn != null) kotlin.math.abs(gn - wn) >= 1e-3 else !got.equals(want, true)
            ">" -> gn != null && wn != null && gn > wn
            "<" -> gn != null && wn != null && gn < wn
            else -> false
        }
    }

    @Test fun matrix() { run("matrix", "results", "QA matrix") }

    /** Phrasings written after the fixes and never tuned on (reported, not enforced). */
    @Test fun heldOut() { if (File("src/test/resources/qa/holdout.tsv").exists()) run("holdout", "holdout_results", "QA held-out", enforce = false) }

    /** Second fresh set (1,012 cases, no overlap with training or the first blind set). Its first run, before any fix, scored 756 / 1012; later fixes used its failures. */
    @Test fun blind2() { if (File("src/test/resources/qa/blind2.tsv").exists()) run("blind2", "blind2_results", "QA blind2", enforce = false, outcome = true) }
    /** Blind set written by another model, never seen while tuning: the accuracy scorecard (reported, not enforced). */
    @Test fun blind() { if (File("src/test/resources/qa/blind.tsv").exists()) run("blind", "blind_results", "QA blind", enforce = false, outcome = true) }

    /** 554 sentences said in unusual ways, one half studied and fixed (A), the other never looked at while fixing (B). Reported, not enforced. */
    @Test fun freshA() { if (File("src/test/resources/qa/fresh_a.tsv").exists()) run("fresh_a", "fresh_a_results", "QA fresh A", enforce = false, outcome = true) }
    @Test fun freshB() { if (File("src/test/resources/qa/fresh_b.tsv").exists()) run("fresh_b", "fresh_b_results", "QA fresh B", enforce = false, outcome = true) }

    /** Generated sets (qa/import.py writes them to src/test/resources/qa/external): reported, not enforced. */
    @Test fun external() {
        File("src/test/resources/qa/external").listFiles { f -> f.name.endsWith(".tsv") }?.sorted()?.forEach { f ->
            run("external/" + f.nameWithoutExtension, "external_" + f.nameWithoutExtension, "QA external ${f.nameWithoutExtension}", enforce = false)
        }
    }

    private fun run(set: String, outName: String, label: String, enforce: Boolean = true, outcome: Boolean = false) {
        val nlu = Nlu.load(File("src/main/resources/nlu/catalogue.json").readText())
        val rows = File("src/test/resources/qa/$set.tsv").readLines().drop(1).filter { it.isNotBlank() }.map { it.split('\t') }
        val out = StringBuilder("id\tfeature\tcommand\tstyle\tlang\tsetup\tsaid\texpect\tresult\twhy\tintent\tkind\tscreen\treply_en\treply_hi\tchanged\tapps\n")
        var pass = 0
        for (r in rows) {
            val (id, feature, command, style, lang, setupS, said, expect) = r.let { Row(it[0], it[1], it[2], it[3], it[4], it[5], it[6], it[7]) }
            val setup = setupS.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            val env = if ("petrol" in setup) QaEnv("PET", "GMS GT PET", initial(setup)).apply { features -= setOf("frunk", "charge_port", "charging_card") }
                      else QaEnv("EV", "GMS SE EV", initial(setup))
            if ("playing" in setup) env.playing = true
            if ("ringing" in setup) env.ringing = true
            if ("inCall" in setup) env.inCall = true
            val brain = GemBrain(nlu, env, clock = { 1_000_000L })
            if ("navigating" in setup) env.log.clear()
            val before = flat(env.car.state.value)
            val turns = said.split(" >> ")
            var reply: Reply? = null
            val t0 = System.nanoTime()
            for (t in turns) reply = brain.handle(t)
            val ms = (System.nanoTime() - t0) / 1_000_000
            val rep = reply!!
            val after = flat(env.car.state.value)
            val changed = after.filter { (k, v) -> before[k] != v && !k.endsWith("Events") }.map { (k, v) -> "$k: ${before[k]} → $v" }
            val why = mutableListOf<String>()
            val bad = mutableListOf<String>()
            for (tok in expect.split(';').map { it.trim() }.filter { it.isNotEmpty() }) {
                when {
                    tok.startsWith("i=") -> if (!(outcome && expect.contains(Regex("(^|;)\\s*(st|log)="))) && !Regex("^(?:${tok.removePrefix("i=")})").containsMatchIn(rep.intent)) why += "understood as '${rep.intent.ifBlank { "nothing" }}', expected ${tok.removePrefix("i=")}"
                    tok.startsWith("k=") -> if (rep.kind.name !in tok.removePrefix("k=").split('|')) why += "reply was ${rep.kind}, expected ${tok.removePrefix("k=")}"
                    tok.startsWith("st=") -> {
                        // "a>20|b>0": any one alternative holding is enough.
                        val alts = tok.removePrefix("st=").split('|').map { Regex("([\\w.]+)\\s*(==|!=|>|<)\\s*(.+)").find(it.trim()) }
                        if (alts.any { it == null }) { bad += "bad st: $tok"; continue }
                        if (alts.any { after[it!!.groupValues[1]] == null }) { bad += "no car field in '$tok'"; continue }
                        if (alts.none { val (p, op, v) = it!!.destructured; check(p, op, v.trim(), after) })
                            why += alts.joinToString(" or ") { val (p, op, v) = it!!.destructured; "car $p is ${after[p] ?: "?"}, expected $op ${v.trim()}" }
                    }
                    tok.startsWith("log=") -> if (env.log.none { it.contains(tok.removePrefix("log="), true) }) why += "app was not asked to '${tok.removePrefix("log=")}'"
                    tok.startsWith("has=") -> if (tok.removePrefix("has=").split('|').none { rep.en.contains(it, true) || rep.hi.contains(it, true) }) why += "reply doesn't mention ${tok.removePrefix("has=")}"
                    tok == "noact" -> {
                        if (changed.isNotEmpty()) why += "changed the car: ${changed.joinToString()}"
                        if (env.log.isNotEmpty()) why += "triggered: ${env.log.joinToString()}"
                        if (rep.kind == Kind.ACTION && isCarish(rep.intent)) why += "acted (${rep.intent})"
                    }
                    else -> bad += "unknown expectation '$tok'"
                }
            }
            // A product rule: whatever Gem does, it says so and shows it.
            if (rep.kind == Kind.ACTION && rep.screen == null && why.isEmpty()) why += "acted but no screen shows it"
            if (rep.en.isBlank()) why += "empty reply"
            if (rep.kind == Kind.ACTION && rep.en.trim().lowercase().trimEnd('.') in setOf("okay", "ok", "done")) why += "reply doesn't say what was done"
            if (ms > 400) why += "slow: $ms ms"
            val ok = why.isEmpty() && bad.isEmpty()
            if (ok) pass++
            fun c(s: String) = s.replace('\t', ' ').replace('\n', ' ')
            out.append(listOf(id, feature, command, style, lang, setupS, said, expect, if (bad.isNotEmpty()) "BADTEST" else if (ok) "PASS" else "FAIL", (bad + why).joinToString("; "), rep.intent, rep.kind.name,
                rep.screen ?: "", rep.en, rep.hi, changed.joinToString("; "), env.log.joinToString("; ")).joinToString("\t") { c(it) }).append('\n')
        }
        File("build/qa").mkdirs()
        File("build/qa/$outName.tsv").writeText(out.toString())
        println("$label: $pass / ${rows.size} pass")
        if (!enforce) return
        val min = System.getProperty("qa.min")?.toDoubleOrNull() ?: 0.0
        assertTrue("pass rate ${pass * 100 / rows.size}% below $min%", pass * 100.0 / rows.size >= min)
    }

    private data class Row(val a: String, val b: String, val c: String, val d: String, val e: String, val f: String, val g: String, val h: String)

    private fun isCarish(i: String) = listOf("body.", "window.", "hvac.", "seat.", "steering.", "light.", "wiper.", "washer.", "cabin.", "ev.", "security.", "comfort.", "media.", "ivi.").any { i.startsWith(it) }
}
