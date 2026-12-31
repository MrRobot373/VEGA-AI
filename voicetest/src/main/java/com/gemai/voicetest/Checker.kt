package com.gemai.voicetest

import com.gemai.gemcar.CarState
import com.gemai.gemcar.Gear
import com.gemai.gemcar.GemCar
import com.gemai.gemcar.VehicleSim
import com.gemai.gemvoice.*
import com.gemai.gemvoice.nlu.*
import java.time.LocalDateTime

/** What was heard, judged by what Gem would do with it: the same as with the sentence typed in, or not. */
enum class Verdict { RIGHT, ASKED, WRONG, MISSED }

data class Sentence(val id: String, val lang: String, val feature: String, val car: String, val text: String, val wake: Boolean = false, val core: Boolean = false) {
    /** Without the "Hey Gem" in front. */
    val command: String get() = if (wake) text.substringAfter(", ") else text
}

/** The words of one setup: which reading was chosen, what else was heard, and whether the recognisers disagreed. */
data class Hearing(val text: String, val also: List<String>, val alone: Boolean)

class Checker(private val manualText: (String) -> String) {
    private val nlu = Nlu.load(GemBrain::class.java.getResourceAsStream("/nlu/catalogue.json")!!.bufferedReader().readText())
    private val manuals = HashMap<String, ManualIndex>()
    private class Did(val reply: Reply, val state: CarState, val log: List<String>, val moved: Boolean)

    private fun env(car: String): Env {
        val (power, code) = when (car) { "PETROL" -> "ICE" to "GMS SE PET"; "HYBRID" -> "HEV" to "GMS SV HEV"; else -> "EV" to "GMS SE EV" }
        var s = CarState()
        if (car == "DRIVING") s = s.copy(gear = Gear.D, speedKmh = 50)
        if (car == "LOWBATTERY") s = s.copy(energy = s.energy.copy(batteryPct = 12f))
        return Env(power, code, manuals.getOrPut(code) { ManualIndex(ManualIndex.parse(manualText(code.lowercase().replace(' ', '-')))) }, s)
    }
    private fun run(car: String, set: (GemBrain) -> String): Did {
        val e = env(car); val before = e.car.state.value; val b = GemBrain(nlu, e, clock = { 1_000_000L })
        val r = b.handle(set(b)); val after = e.car.state.value
        return Did(r, after, e.log.toList(), after != before || e.log.isNotEmpty())
    }

    /** For weighing one recogniser against another, as Gem does it. */
    val scale = GemBrain(nlu, env("EV"), clock = { 1_000_000L })

    /** What Gem does with [h], next to what it does with the sentence itself. Its answer comes second. */
    fun check(s: Sentence, h: Hearing): Pair<Verdict, String> {
        val want = run(s.car) { s.command }
        if (h.text.isBlank()) return (if (s.feature == NOT_FOR_GEM) Verdict.RIGHT else Verdict.MISSED) to ""
        val got = run(s.car) { b -> b.unsureHearing = true; b.loneHearing = h.alone; b.alsoHeard = h.also; h.text }
        val said = got.reply.en
        if (s.feature == NOT_FOR_GEM && !want.moved) return when { got.moved -> Verdict.WRONG; got.reply.kind == Kind.ASK && want.reply.kind != Kind.ASK -> Verdict.ASKED; else -> Verdict.RIGHT } to said
        val same = (got.reply.intent == want.reply.intent || want.moved || got.reply.en == want.reply.en) && got.state == want.state && sameLog(want.log, got.log) && when {
            // An answer from the manual, or none at all: the words have to be right as well.
            want.moved -> true
            want.reply.needsAi || want.reply.kind == Kind.UNKNOWN || want.reply.intent.isBlank() || want.reply.intent == "unknown" -> alike(s.command, h.text) >= .75
            want.reply.tier == Tier.MANUAL -> got.reply.en == want.reply.en
            else -> true
        }
        return when {
            same && (got.reply.kind == Kind.ASK) == (want.reply.kind == Kind.ASK) -> Verdict.RIGHT
            got.moved -> Verdict.WRONG
            got.reply.kind == Kind.ASK -> Verdict.ASKED
            else -> Verdict.MISSED
        } to said
    }

    /** The same things asked of the apps; what is free text (a song, a place, a message) has to sound the same. */
    private fun sameLog(a: List<String>, b: List<String>) = a.size == b.size && a.zip(b).all { (x, y) ->
        x == y || x.substringBefore(':') == y.substringBefore(':') && x.substringBefore(':') in FREE && x.filter(Char::isDigit) == y.filter(Char::isDigit) && alike(x.substringAfter(':'), y.substringAfter(':')) >= .75
    }

    companion object {
        const val NOT_FOR_GEM = "Not for Gem"
        private val FREE = setOf("media", "nav", "send", "note", "remind", "later", "app")
        /** 0..1: how much two sentences sound the same, in either script. */
        fun alike(a: String, b: String): Double {
            val x = sound(a); val y = sound(b); val n = maxOf(x.length, y.length); if (n == 0) return 1.0
            var row = IntArray(y.length + 1) { it }
            for (i in 1..x.length) { val next = IntArray(y.length + 1); next[0] = i; for (j in 1..y.length) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (x[i - 1] == y[j - 1]) 0 else 1); row = next }
            return 1.0 - row[y.length].toDouble() / n
        }
        private val SOUNDS = listOf("aa" to "a", "ee" to "i", "ii" to "i", "oo" to "u", "uu" to "u", "ou" to "u", "au" to "o", "ai" to "e", "chh" to "ch", "sh" to "s", "ph" to "f", "th" to "t", "dh" to "d", "kh" to "k", "gh" to "g",
            "bh" to "b", "jh" to "j", "ck" to "k", "w" to "v", "z" to "j", "q" to "k", "x" to "ks", "y" to "i", "m" to "n")
        /** The short "a" inside a Hindi word that is written but not said. */
        private val INNER_A = Regex("([aeiou][bcdfghjklmnpqrstvwyz]{1,2})a((?:[bcdfghjklmnpqrstvwyz]|[bcdgjkpt]h|sh)[aeiou])")
        private fun sound(t: String): String = Text.fold(t).replace(Regex("[^\\p{L}\\p{M}\\p{N} ]"), " ").split(' ').filter { it.isNotBlank() }.joinToString("") { w ->
            val en = Loanwords.english(w); var k = en ?: if (Text.hasDevanagari(w)) INNER_A.replace(Text.translit(w)) { it.groupValues[1] + it.groupValues[2] } else w
            for ((p, q) in SOUNDS) k = k.replace(p, q)
            k = k.replace(Regex("(.)\\1+"), "$1"); if (k.length > 3 && k.endsWith("a")) k.dropLast(1) else k
        }
    }

    /** A parked test car with a phone, apps and settings that write down what they were asked. The same as in the typed tests. */
    private class Env(override val powertrain: String, override val vehicleCode: String, override val manual: ManualIndex, initial: CarState) : BrainEnv {
        override val car: GemCar = VehicleSim(initial)
        private val features = setOf("frunk", "trunk", "charge_port", "sunroof", "child_lock", "seat_heat_front_levels", "seat_heat_rear_levels", "seat_vent_front_levels", "steering_heat", "mood_light", "front_fog", "rear_fog", "sentry", "dashcam", "charging_card")
        override fun has(feature: String) = feature in features
        override val tankLitres get() = if (powertrain == "EV") 0 else 50
        val log = mutableListOf<String>()
        private var vol = 50
        private var inCall = false
        override fun media(action: String, value: Int?, query: String?): Boolean { log += "media:$action:${value ?: ""}:${query ?: ""}"; if (action == "volume" && value != null) vol = value; return true }
        override fun volume() = vol
        private val settings = mutableMapOf<String, Any>("sentry" to false, "dashcam" to "Auto", "securityAlarm" to true, "frontFog" to false, "rearFog" to false, "adaptiveLights" to true, "headlightExit" to true, "domeLights" to "Auto",
            "glovebox" to false, "foldMirrors" to false, "washMode" to false, "windowLock" to false, "walkAway" to true, "appearance" to "Dark", "brightness" to 80f, "profile" to "Driver")
        override fun setting(id: String): Any? = settings[id]
        override fun changeSetting(id: String, value: Any): Boolean { log += "set:$id:$value"; settings[id] = value; return true }
        override fun nowPlaying() = "Under Mount Fuji by Eason Chan"
        override fun navigate(kind: String, query: String?): Boolean { log += "nav:$kind:${query ?: ""}"; return true }
        override fun openApp(name: String): Boolean { log += "app:$name"; return name.lowercase() in setOf("notes", "music", "settings", "phone", "messages", "manual", "maps", "youtube", "spotify") }
        private val people = listOf("Mom", "Priya Mehta", "Rahul Verma", "Aarav Sharma")
        override fun contact(spoken: String): String? {
            PeopleNames.find(spoken, people)?.let { return it }
            val k = spoken.lowercase().replace(Regex("\\b(ko|se|ka|ki|to|the)\\b"), "").trim(); if (k.isBlank()) return null
            return people.firstOrNull { p -> p.lowercase() == k || p.lowercase().split(' ').any { it == k } || p.lowercase().startsWith(k) }
        }
        override fun contactLike(spoken: String) = PeopleNames.near(spoken, people)
        override fun call(name: String): Boolean { log += "call:$name"; inCall = true; return true }
        override fun dial(number: String): Boolean { log += "dial:$number"; return true }
        override fun hangUp(): Boolean = inCall.also { if (it) log += "hangup"; inCall = false }
        override fun sendMessage(name: String, body: String, app: String?): String { log += "send:$name:$body"; return app ?: "sms" }
        override fun messages(app: String?) = listOf("Priya Mehta" to "Running 10 minutes late", "Rahul Verma" to "Call me when free")
        override fun agenda() = listOf("Design review at 3:00 PM", "Dinner with Priya at 8:00 PM")
        override fun sos(): Boolean { log += "sos"; return true }
        override fun cancelSos(): Boolean { log += "sos:cancel"; return true }
        override fun later(delayMs: Long, command: String): Boolean { log += "later:${delayMs / 1000}s:$command"; return true }
        override fun addReminder(text: String, at: LocalDateTime?): Boolean { log += "remind:$text@${at ?: ""}"; return true }
        override fun addNote(text: String): Boolean { log += "note:$text"; return true }
        override fun now(): LocalDateTime = LocalDateTime.of(2026, 12, 7, 18, 30)
    }
}
