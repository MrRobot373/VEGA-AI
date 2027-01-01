package com.gemai.gemvoice

import com.gemai.gemcar.HeadlightMode
import com.gemai.gemcar.WindowPos
import com.gemai.gemvoice.nlu.Nlu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Several wishes in one sentence: each is done, nothing is left out in silence, and one wish stays one. */
class SeveralTest {
    private val nlu by lazy { Nlu.load(File("src/main/resources/nlu/catalogue.json").readText()) }
    private fun brain(kind: String) = QaMatrixTest.QaEnv(kind, if (kind == "EV") "GMS SE EV" else "GMS SE PET", QaMatrixTest().initial(emptySet())).let { it to GemBrain(nlu, it, clock = { 1_000_000L }) }
    private val ev by lazy { brain("EV") }; private val env get() = ev.first; private val b get() = ev.second; private val car get() = env.car.state.value
    private fun say(t: String): Reply { b.reset(); return b.handle(t) }

    /** Made once from sentences whose effect on the car was checked one by one. */
    @Test fun mergedSentencesAreCutTheSameWay() {
        val rows = File("src/test/resources/qa/merged_sentences.tsv").readLines().drop(1).map { it.split('\t') }; val both = mapOf("E" to b, "P" to brain("PET").second)
        val wrong = rows.mapNotNull { (k, t, want) -> val p = both.getValue(k).apply { reset() }.planOf(t)?.does?.joinToString(" | ") { it.first } ?: "-"; if (p == want) null else "$t: $p, was $want" }
        assertTrue("${wrong.size} of ${rows.size} changed, e.g.\n" + wrong.take(12).joinToString("\n"), wrong.isEmpty())
    }
    @Test fun nothingIsLeftOut() {
        say("close all the windows, turn the headlights on and set the temperature to 23"); assertEquals(HeadlightMode.ON, car.lights.headlights); assertEquals(23f, car.climate.driverTemp)
        say("open my window lock the car close the boot"); assertTrue(car.body.locked)
        say("हैज़र्ड लाइट चालू करो और एसी बंद कर दो"); assertTrue(car.lights.hazard); assertFalse(car.climate.ac && car.climate.on)
        say("wiper aur light dono band kar do").let { assertEquals(it.en, HeadlightMode.OFF, car.lights.headlights) }
        assertTrue(say("open the boot and flibber the gronk").en, "gronk" in say("open the boot and flibber the gronk").en)
    }
    @Test fun whatWasNamedBeforeIsMeantAgain() {
        say("open my window halfway and the passenger's all the way"); assertEquals(.5f, car.windows.fl); assertEquals(1f, car.windows.fr)
        say("set my side to 21 and hers to 25"); assertEquals(21f, car.climate.driverTemp); assertEquals(25f, car.climate.passengerTemp)
        say("open all the windows but not the rear left one"); assertEquals(0f, car.windows.of(WindowPos.REAR_LEFT)); assertEquals(1f, car.windows.fr)
        assertTrue(say("turn the AC on and turn it off after 20 minutes").en, "20 minutes" in say("turn the AC on and turn it off after 20 minutes").en)
    }
    @Test fun oneSideAndAQuarter() {
        say("set the temperature to 22"); say("meri side thodi thandi aur unki side thodi garam kar do"); assertEquals(21f, car.climate.driverTemp); assertEquals(23f, car.climate.passengerTemp)
        say("close all the windows"); say("open every window exactly a quarter except mine which should be shut"); assertEquals(0f, car.windows.fl); assertEquals(.25f, car.windows.fr); assertEquals(.25f, car.windows.of(WindowPos.REAR_LEFT))
        val before = car.climate; for (t in listOf("set both sides to the average of 20 and 26", "दोनों तरफ़ का तापमान बीस और छब्बीस के बीच का कर दो")) { assertEquals(t, Kind.ASK, say(t).kind); assertEquals(before, car.climate); b.reset(); assertFalse(t, b.localFirst(t) || b.knowsBest(t)) }
    }
    @Test fun aCorrectionTakesBackOnlyTheLastThing() { say("close all the windows and close the sunroof"); say("open my window, sorry, the sunroof"); assertTrue(car.body.sunroofOpen); assertEquals(0f, car.windows.fl) }
    @Test fun oneWishStaysOne() { for (t in listOf("play rock and roll", "turn on automatic high beam", "Open the window by 20%", "open YouTube and play Hanuman Chalisa", "message Mummy that I will lock the door and come", "मेरे भाई ने नई गाड़ी ली है जिसमें सनरूफ है", "what is the difference between auto and recirculation",
        "air on my face and my feet", "chehre aur pairon pe hawa chahiye", "both front seats are cold, heat them up", "the steering wheel is too warm, switch the heating off", "I'll do the high beam myself, auto off", "koi cable na nikale, lock karo", "शाम छह बजे का रिमाइंडर लगाओ, प्रिया को कॉल", "abhi aata hoon, climate band mat karna", "accident ahead, emergency indicator on", "कार कितने किलोमीटर और चलेगी", "in black and white, of course")) { b.reset(); assertNull(t, b.planOf(t)) } }
    /** With an AI connection the clear parts run at once and only the rest is asked for; without one nothing is lost. */
    @Test fun onlyTheUnclearPartGoesToTheModel() {
        val asked = ArrayList<String>(); var there = true
        val gem = GemAssistant(b) { GemAgent(b, env, ToolChat { m, _ -> asked += m.last().toString(); if (there) kotlinx.serialization.json.buildJsonObject { put("role", kotlinx.serialization.json.JsonPrimitive("assistant")); put("content", kotlinx.serialization.json.JsonPrimitive("The gronk is a mystery to me.")) } else null }) }
        for (mode in listOf(GemMode.HYBRID, GemMode.AI)) {
            gem.reset(); asked.clear(); gem.mode = mode; say("close the boot and close the sunroof"); gem.reset()
            val r = gem.respond("open the boot and flibber the gronk"); assertTrue(car.body.trunkOpen); assertEquals("Opening the boot. The gronk is a mystery to me.", r.en); assertTrue(asked.toString(), asked.size == 1 && "flibber the gronk" in asked[0] && "boot" !in asked[0])
            asked.clear(); gem.respond("open the sunroof, turn the headlights on and set the temperature to 22"); assertTrue("all clear: no waiting for the network", asked.isEmpty()); assertTrue(car.body.sunroofOpen); assertEquals(22f, car.climate.driverTemp)
        }
        there = false; gem.reset(); say("close the boot"); val r = gem.respond("open the boot and flibber the gronk"); assertTrue(car.body.trunkOpen); assertTrue(r.en, "I didn't get" in r.en)
    }
    @Test fun tenPercentIsNotFullBlast() { say("set the volume to 10 percent"); assertEquals(10, env.volume()); say("volume 10"); assertEquals(10, env.volume()); say("volume 5"); assertEquals(50, env.volume()) }
}
