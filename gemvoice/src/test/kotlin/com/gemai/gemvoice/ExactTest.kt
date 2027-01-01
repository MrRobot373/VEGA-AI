package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Nlu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** What people say for every feature of the car, in English, Hindi and Hinglish, and that it stays understood. */
class ExactTest {
    private val nlu by lazy { Nlu.load(File("src/main/resources/nlu/catalogue.json").readText()) }
    private val env by lazy { QaMatrixTest.QaEnv("EV", "GMS SE EV", QaMatrixTest().initial(emptySet())) }
    private val b by lazy { GemBrain(nlu, env, clock = { 1_000_000L }) }
    private val car get() = env.car.state.value

    private fun meaning(t: String): Pair<String, String> {
        val e = Exact.read(t); val s = if (e == null) Said.plain(t) else null
        return (if (e != null) "E" else if (s != null) "S" else "-") to (e?.joinToString(" + ") { p -> p.intent + (p.zone?.let { ":$it" } ?: "") + (p.quantities.firstOrNull()?.let { "=" + it.value } ?: "") + (p.color?.let { "/$it" } ?: "") } ?: s ?: "")
    }

    /** 7,500 sentences, 18 for each of 419 things one can ask for. Those that are left to the other readers must not be taken by these two. */
    @Test fun everydaySentencesKeepTheirMeaning() {
        val wrong = File("src/test/resources/qa/everyday_sentences.tsv").readLines().drop(1).map { it.split('\t') }.filter { (_, t, how, what) -> meaning(t) != how to what }
        assertTrue("${wrong.size} changed, e.g.\n" + wrong.take(12).joinToString("\n") { "${it[1]}: ${meaning(it[1])}, was ${it[3]}" }, wrong.isEmpty())
    }

    @Test fun levelsOfTheAirConditioning() {
        for ((t, f) in listOf("AC on low" to 1, "एसी मीडियम पर कर दो" to 2, "AC ko high kar do" to 3, "AC kam speed pe chalao" to 1)) { b.reset(); val before = car.climate.driverTemp; b.handle(t); assertTrue(t, car.climate.on && car.climate.ac); assertEquals(t, f, car.climate.fan); assertEquals(t, before, car.climate.driverTemp) }
        b.handle("AC 20 pe aur fan 3 pe kar do"); assertEquals(20f, car.climate.driverTemp); assertEquals(3, car.climate.fan)
        b.handle("driver 21 aur passenger 25"); assertEquals(21f, car.climate.driverTemp); assertEquals(25f, car.climate.passengerTemp)
        b.handle("make it 3 degrees warmer").let { assertEquals(it.en, 24f, car.climate.driverTemp) }
        b.handle("पंखा बंद कर दो"); assertFalse(car.climate.on)
    }
    @Test fun onlyTheWindowsThatWereMeant() {
        fun open() = car.windows.run { listOf(fl, fr, rl, rr).map { it > 0f } }
        b.handle("आगे की दोनों खिड़कियाँ खोलो"); assertEquals(listOf(true, true, false, false), open())
        b.handle("saari windows band karo"); b.handle("meri window chhod ke sab kholo"); assertEquals(listOf(false, true, true, true), open())
        b.handle("close all the windows"); assertEquals(listOf(false, false, false, false), open())
        b.handle("open my window"); b.handle("meri window thodi band kar do"); assertTrue(car.windows.fl in .5f..0.9f)
    }
    /** "आगे" (in front) has "आग" (fire) in it. */
    @Test fun inFrontIsNoFire() { for (t in listOf("गाड़ी आगे से दिखाना", "गाड़ी आगे करो", "कार आगे से कैसी दिखती है")) assertNotEquals(t, "ivi.sos", b.handle(t).intent); assertEquals("ivi.sos", b.handle("गाड़ी में आग लग गई").intent) }
    @Test fun whatCallsOffTheCallForHelp() {
        for (t in listOf("cancel karo", "ruko, call mat karo", "main theek hoon, cancel karo", "रद्द करो", "मैं ठीक हूँ, कैंसिल करो", "I'm fine, cancel it", "no no, it was a mistake", "नहीं नहीं, ग़लती से दब गया", "band karo")) assertTrue(t, Said.callsOff(t))
        for (t in listOf("he's not breathing", "please hurry", "jaldi karo", "help me", "वो साँस नहीं ले रहा", "I'm not fine", "main theek nahi hoon", "call an ambulance", "ambulance bulao")) assertFalse(t, Said.callsOff(t))
    }
    /** Told, asked or refused: nothing for these two. */
    @Test fun storiesAreNoCommands() {
        for (t in listOf("my AC was on high all day yesterday", "AC band mat karo", "don't open the window", "why is the fan so loud", "मेरे दोस्त की गाड़ी में सनरूफ है", "the door was open when I came", "chand kitni door hai", "no, the passenger window", "dikki mein kitni jagah thi us gaadi mein yaar pata nahi")) assertNull(t, Exact.read(t))
        for (t in listOf("क्या सारी खिड़कियाँ बंद हैं", "kya saari windows band hain", "क्या दरवाज़े लॉक हैं", "are all the windows closed?", "all doors closed?", "is the AC on high", "क्या एसी हाई पर है")) assertNull(t, Exact.read(t))
        assertEquals("the same sound, two meanings", listOf("aage: front, not forward", "kya: _, not q"), Words.alike.filter { "क्या" !in it })
        b.handle("close the boot"); b.handle("डिक्की में कितने बैग आ जाएँगे"); assertFalse(car.body.trunkOpen)
    }
    /** One part after the other, all of them. */
    @Test fun severalThingsAtOnce() { b.handle("open all the windows"); b.handle("saare sheeshe upar karo, headlight off karo aur lock kar do"); assertEquals(0f, car.windows.fl); assertTrue(car.body.locked); assertEquals(com.gemai.gemcar.HeadlightMode.OFF, car.lights.headlights) }
}
