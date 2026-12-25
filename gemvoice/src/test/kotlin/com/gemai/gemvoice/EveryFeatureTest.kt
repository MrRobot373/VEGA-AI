package com.gemai.gemvoice

import com.gemai.gemcar.CarState
import com.gemai.gemvoice.nlu.Lang
import com.gemai.gemvoice.nlu.Nlu
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

/** Every command of the catalogue, by its first example, in English, Hindi and Hinglish: what it does is the same, and what Gem says fits the language. */
class EveryFeatureTest {
    private class Run(val id: String, val want: String, val lang: String, val text: String, val r: Reply, val did: String)
    private val fill = mapOf("song" to "Kesariya", "artist" to "Arijit Singh", "album" to "Rockstar", "playlist" to "road trip", "contact" to "Priya", "place" to "Connaught Place", "message" to "I am late", "name" to "Rahul", "task" to "buy milk", "time" to "7 am",
        "गाना" to "केसरिया", "कलाकार" to "अरिजीत सिंह", "एल्बम" to "रॉकस्टार", "प्लेलिस्ट" to "रोड ट्रिप", "संपर्क" to "प्रिया", "स्थान" to "जयपुर", "संदेश" to "मैं लेट हूँ", "नाम" to "राहुल", "काम" to "दूध लेना", "समय" to "सुबह 7 बजे")

    private val runs: List<Run> by lazy {
        val json = File("src/main/resources/nlu/catalogue.json").readText(); val qa = QaMatrixTest()
        class J(val e: JsonObject, val lang: String, val text: String)
        val jobs = Json.parseToJsonElement(json).jsonObject["entries"]!!.jsonArray.map { it.jsonObject }.flatMap { e -> e["ex"]!!.jsonObject.flatMap { (l, x) -> x.jsonArray.take(1).map { t -> J(e, l, Regex("\\{([^}]+)\\}").replace(t.jsonPrimitive.content) { m -> if ("seek" in e["intent"]!!.jsonPrimitive.content) "1:30" else fill[m.groupValues[1]] ?: "5" }) } } }
        val out = arrayOfNulls<Run>(jobs.size); val next = java.util.concurrent.atomic.AtomicInteger()
        (0 until 4).map { Thread { val nlu = Nlu.load(json)
            while (true) { val k = next.getAndIncrement(); val j = jobs.getOrNull(k) ?: break; val pt = j.e["pt"]!!.jsonArray.map { it.jsonPrimitive.content }; val petrol = "BEV" !in pt && "ALL" !in pt
                val env = QaMatrixTest.QaEnv(if (petrol) "PET" else "EV", if (petrol) "GMS SE PET" else "GMS SE EV", qa.initial(emptySet()))
                val r = GemBrain(nlu, env, clock = { 1_000_000L }).handle(j.text); val s: CarState = env.car.state.value
                out[k] = Run(j.e["id"]!!.jsonPrimitive.content, j.e["intent"]!!.jsonPrimitive.content, j.lang, j.text, r, r.kind.name + s.toString().replace(Regex("Events=\\d+"), "") + env.log.map { it.substringBefore(':') + if (it.startsWith("set:")) it.substringAfter(':') else "" }) } }.also { it.start() } }.forEach { it.join() }
        out.filterNotNull()
    }
    private fun none(what: String, bad: List<Run>, allowed: Int = 0) = assertTrue("$what: ${bad.size}, e.g.\n" + bad.take(12).joinToString("\n") { "${it.want} | ${it.text} → ${it.r.kind} ${it.r.text}" }, bad.size <= allowed)

    @Test fun answersInTheLanguageAsked() {
        val deva = Regex("[\\u0900-\\u097F]")
        none("Hindi asked, English answered", runs.filter { it.lang != "en" && !deva.containsMatchIn(it.r.text) && it.want != "assistant.thanks" && it.want != "assistant.bye" })
        none("English asked, Hindi answered", runs.filter { it.lang == "en" && deva.containsMatchIn(it.r.text) })
        // Names, titles and messages keep their letters; words of Gem's own don't.
        val own = Regex("\\b(?:on|off|auto|open|closed|for|tomorrow|at|the|is|to|station|valet|guest|shift|park)\\b", RegexOption.IGNORE_CASE)
        none("English words in a Hindi answer", runs.filter { r -> r.lang == "hi" && own.containsMatchIn(r.r.text) && listOf("media.", "ivi.", "app.").none { r.want.startsWith(it) } })
    }

    @Test fun saysNothingInternal() = none("internal words", runs.filter { Regex("\\b[a-z_]+\\.[a-z_]+\\.?[a-z_]*\\b(?!\\d)|[{}]|\\bnull\\b").containsMatchIn(it.r.text) || it.r.text.isBlank() || it.r.text.length > 260 })

    @Test fun alreadySoNamesTheThing() {
        none("only \"already so\"", runs.filter { it.r.text == "यह पहले से ही ऐसा है।" || it.r.text == "That's already done." })
        val b = brain(FakeEnv()); assertEquals("चाइल्ड लॉक पहले से बंद है।", b.handle("चाइल्ड लॉक बंद करो").hi)
    }

    @Test fun everythingIsUnderstood() = none("not understood", runs.filter { it.r.kind == Kind.UNKNOWN }, 1)

    @Test fun theThreeLanguagesDoTheSame() {
        // These examples name different numbers, colours or apps, or mean another glass.
        val differ = setOf("hvac.temp.set", "cabin.color.ambient.set", "window.set", "app.open", "wiper.rear.single", "washer.rear.spray", "ice.instant_economy.get", "routine.followup", "routine.timer", "window.lower")
        val bad = runs.filter { it.want !in differ && !it.want.startsWith("sim.") && !it.want.startsWith("dialog.") && !it.want.startsWith("assistant.") }.groupBy { it.id }.values.filter { l -> l.map { it.did }.distinct().size > 1 }.map { l -> l.groupBy { it.did }.values.minBy { it.size }.first() }
        none("does something else in one language", bad)
    }

    // ---- as it is spoken

    @Test fun unitsAsPeopleSayThem() {
        assertEquals("80 kilometres per hour, 60 kilowatt hours, AC at 22 degrees", Aloud.aloud("80 km/h, 60 kWh, A/C at 22°C", Lang.EN))
        assertEquals("80 किलोमीटर प्रति घंटा, 60 किलोवाट घंटे", Aloud.aloud("80 km/h, 60 kWh", Lang.HI))
        none("a sign no voice can read", runs.filter { Regex("[|{}<>#*°]|\\bkWh\\b|\\bkm/h\\b|A/C").containsMatchIn(Aloud.aloud(it.r.text, it.r.lang)) })
    }

    @Test fun hindiTimes() {
        val now = LocalDateTime.of(2026, 12, 7, 18, 30)
        assertEquals("कल सुबह 7 बजे", Aloud.timeHi(now.plusDays(1).withHour(7).withMinute(0), now))
        assertEquals("आज रात 8:30 बजे", Aloud.timeHi(now.withHour(20), now))
        assertEquals("शुक्रवार सुबह 9 बजे", Aloud.timeHi(LocalDateTime.of(2026, 12, 11, 9, 0), now))
    }

    // ---- an open question doesn't swallow what comes next

    @Test fun aCommandComesBeforeAnOpenQuestion() {
        for (q in listOf("tell me about the tyres", "what does the manual say", "call someone", "navigate")) {
            val env = AppsEnv(); val b = brain(env); b.handle(q)
            assertEquals("after \"$q\"", "window.open", b.handle("open the window").intent); assertEquals(1f, env.car.state.value.windows.fl)
        }
        val b = brain(AppsEnv()); b.handle("tell me about the tyres"); assertEquals("manual.answer", b.handle("tyre pressure").intent)
    }

    @Test fun aLittleIsALittleAndLaterIsLater() {
        val env = FakeEnv(); brain(env).handle("सभी खिड़कियाँ थोड़ी खोलो"); assertEquals(.1f, env.car.state.value.windows.rr)
        val r = brain(object : BrainEnv by FakeEnv() { override fun later(delayMs: Long, command: String) = true }).handle("दस सेकंड बाद केबिन लाइट बंद करो")
        assertEquals("routine.timer", r.intent)
        val none = object : BrainEnv by FakeEnv() { override fun navigate(kind: String, query: String?) = false }
        assertEquals("There's no route running.", brain(none).handle("cancel navigation").en)
    }
}
