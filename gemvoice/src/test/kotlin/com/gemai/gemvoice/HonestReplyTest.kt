package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Nlu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The answer has to be about what was asked, and the car may only do what was asked. Every line here once got a wrong
 * answer in its plainest form ("Playing music" for the bass, the sunroof for its blind), which a test that compares other
 * wordings with the plain one can't see.
 */
class HonestReplyTest {
    private val nlu = Nlu.load(File("src/main/resources/nlu/catalogue.json").readText())
    private val qa = QaMatrixTest()
    private fun env(setup: String = "", petrol: Boolean = false) = (setup.split(',').filter { it.isNotEmpty() }.toSet() + if (petrol) setOf("petrol") else emptySet()).let { s ->
        if (petrol) QaMatrixTest.QaEnv("PET", "GMS GT PET", qa.initial(s)) else QaMatrixTest.QaEnv("EV", "GMS SE EV", qa.initial(s)) }
    private fun talk(e: QaMatrixTest.QaEnv, vararg turns: String): Reply { val b = GemBrain(nlu, e, clock = { 1_000_000L }); return turns.map { b.handle(it) }.last() }

    /** [says] is in the answer, and [e]'s log and settings hold [did] (or nothing happened when it is null). */
    private fun check(said: String, says: String, did: String? = null, e: QaMatrixTest.QaEnv = env()) {
        val was = e.car.state.value; val s0 = e.settings.toMap(); val r = talk(e, said)
        assertTrue("$said → ${r.en}", r.en.contains(says, true))
        if (did != null) assertTrue("$said → ${e.log}", e.log.any { did in it })
        else { assertEquals("$said moved something: ${r.en}", was, e.car.state.value); assertEquals("$said → ${r.en}", s0, e.settings.toMap()); assertTrue("$said → ${e.log}", e.log.none { !it.startsWith("app:") }) }
    }

    @Test fun nothingElseMoves() {
        check("Open the sunroof shade", "sunroof shade"); check("Turn on battery preconditioning", "battery preconditioning"); check("Turn off battery preconditioning", "battery preconditioning")
        check("Lock the charging connector", "charging connector"); check("Unlock the charging connector", "charging connector")
        check("Set bass to 3", "bass"); check("Set audio balance to left", "balance"); check("Select arcade games", "games"); check("Select rear entertainment", "rear screen")
        check("Select Bluetooth audio", "Bluetooth"); check("Turn on automatic mirror dimming", "mirror dimming")
    }

    /** One climate for front and back: Gem says so and asks, instead of switching the driver's off. */
    @Test fun theBackSharesTheFront() {
        check("Turn off rear climate", "Shall I"); check("Set rear-zone temperature to 24°C", "whole cabin to 24")
        val e = env(); talk(e, "Set rear-zone temperature to 24°C", "yes"); assertEquals(24f, e.car.state.value.climate.driverTemp)
    }

    @Test fun switchesTheAppHas() {
        check("Turn on window lock", "Window lock on", "windowLock:true"); check("Turn off walk-away locking", "Walk-away lock off", "walkAway:false")
        check("Switch to profile 2", "Driver 2", "profile:Driver 2"); check("Save this song to favourites", "liked songs", "media:like"); check("Remove this song from favourites", "Removed", "media:like:0")
        val e = env(); assertTrue(talk(e, "Activate easy entry").en.startsWith("Easy entry")); assertTrue(e.car.state.value.comfort.easyEntry)
        assertFalse(env().also { talk(it, "easy entry band karo") }.car.state.value.comfort.easyEntry)
        val m = env(); talk(m, "Turn on mirror heating"); assertTrue(m.car.state.value.climate.rearDefrost)
    }

    @Test fun whereInTheSong() {
        listOf("Seek to 1 minute 30 seconds", "gaana 1 minute 30 second par le jao", "गाना डेढ़ मिनट पर ले जाओ", "jump to one minute thirty in this song").forEach { check(it, "1:30", "media:seek:90") }
        check("skip ahead 30 seconds", "Ahead 30", "seek_by:30"); check("gaana 10 second peeche karo", "Back 10", "seek_by:-10"); check("gaana shuru se chalao", "beginning", "media:seek:0")
        check("play music in five minutes", "in 5 minutes", "later:300s"); check("turn off the music after 10 minutes", "in 10 minutes", "later:600s")
    }

    @Test fun whereTheMusicComesFrom() {
        listOf("play what's on my pen drive", "pen drive wale gaane chalao", "पेन ड्राइव वाले गाने चलाओ").forEach { check(it, "pen drive", "media:play") }
        listOf("online wale gaane chalao", "play from the internet, not the pen drive").forEach { check(it, "Spotify", "app:spotify") }
        listOf("play podcasts", "gaana nahi podcast laga do", "पॉडकास्ट चलाओ").forEach { t -> val r = talk(env(), t); assertEquals("$t → ${r.en}", "media.source.podcast", r.intent) }
    }

    /** A condition is no order: the windows are never opened by "if the windows are open". */
    @Test fun conditions() {
        listOf("if the windows are open, close them", "agar khidki khuli hai to band kar do").forEach { t ->
            val e = env("windowsOpen"); talk(e, t); assertFalse(t, e.car.state.value.windows.anyOpen)
            val c = env(); talk(c, t); assertFalse(t, c.car.state.value.windows.anyOpen) }
        check("if it rains close the windows", "Shall I close"); check("agar garmi lage to AC chala dena", "Shall I turn on")
        assertEquals(Kind.ACTION, talk(env("acOff"), "agar ho sake to AC chala do").kind)
        assertTrue(talk(env(), "when should i turn on hazard lights").kind != Kind.ASK)
    }

    @Test fun intoAModeAndOutOfIt() {
        listOf("security.guest.off" to "my friend has gone, leave guest mode", "security.guest.on" to "leave guest mode on", "security.pet.off" to "kutta utar gaya pet mode hatao", "security.pet.off" to "I've taken the dog out, end dog mode",
            "security.pet.off" to "कुत्ता उतर गया, पेट मोड हटाओ", "security.valet.on" to "turn valet mode on", "security.guest.on" to "guest mode laga do").forEach { (i, t) -> val r = talk(env(), t); assertEquals("$t → ${r.en}", i, r.intent) }
    }

    /** "Bijli bachao" saves electricity; "bachao" calls for help. */
    @Test fun savingIsNoEmergency() {
        listOf("AC ko eco mode mein chalao bijli bachao", "petrol bachao", "बिजली बचाओ").forEach { t -> val e = env(); talk(e, t); assertTrue("$t → ${e.log}", "sos" !in e.log) }
        listOf("bachao bachao", "bachao", "बचाओ").forEach { t -> val e = env(); talk(e, t); assertTrue("$t → ${e.log}", "sos" in e.log) }
    }

    /** A no never turns into its opposite: whatever is not to be done stays as it is. */
    @Test fun aNoIsNeverTheOpposite() {
        listOf("don't lock the car", "don't lock the doors yet", "gaadi lock mat karo", "गाड़ी लॉक मत करो", "don't unlock the car", "don't open the boot", "dikki mat kholo", "don't close the window", "खिड़की बंद मत करो", "don't turn on the AC yet", "AC mat chalao", "don't turn off the lights",
            "light band mat karo", "don't start the wipers", "wiper mat chalao", "don't change the temperature leave it alone", "don't open the sunroof", "sunroof kholna nahi hai", "don't play anything", "don't fold the mirrors", "mirror mat modo",
            "horn mat bajao", "don't honk", "gaana mat badlo", "don't skip this song", "volume mat badhao", "sheesha mat chadhao", "seat garam mat karo", "don't move my seat", "मिरर मत मोड़ो", "light mat jalao", "sentry mode mat lagao").forEach { t ->
            for (setup in listOf("", "unlocked,windowsOpen,trunkOpen,sunroofOpen,acOff")) { val e = env(setup); val was = e.car.state.value; val s0 = e.settings.toMap(); val r = talk(e, t)
                assertEquals("$t → ${r.en}", was, e.car.state.value); assertEquals("$t → ${r.en}", s0, e.settings.toMap()); assertTrue("$t → ${e.log}", e.log.isEmpty()) } }
        // But a no can be a setting.
        check("don't lock the car when I walk away", "Walk-away lock off", "walkAway:false")
    }

    /** "No need for", "no more": off, and the headlights are only switched off when they are meant. */
    @Test fun noNeedMeansOff() {
        fun lights(e: QaMatrixTest.QaEnv) = e.car.state.value.lights.headlights.name
        listOf("it's daytime, no need for headlights", "no need for headlights").forEach { t -> val e = env(); talk(e, "turn on the headlights", t); assertEquals(t, "OFF", lights(e)) }
        listOf("the rain stopped, no more wipers", "no more wipers").forEach { t -> val e = env("wipersOn"); talk(e, t); assertEquals(t, "OFF", e.car.state.value.wipers.mode.name) }
        val e = env(); talk(e, "turn on the headlights", "I'll dip the beams myself, no automatic high beam"); assertEquals("ON", lights(e)); assertEquals(false, e.settings["adaptiveLights"])
    }

    /** Naming a part of the car is no request for it to move. */
    @Test fun talkMovesNothing() = listOf("mere bhai ne nayi gaadi li hai jisme sunroof hai", "the trunk of that tree is huge", "I read that heated seats use a lot of battery", "my neighbour's car has heated seats", "that shop sells wipers and mirrors",
        "usne kaha ki uski gaadi ki dikki bahut badi hai", "the door of opportunity is always open", "petrol bahut mehnga ho gaya hai", "there is no good restaurant in this town", "दादी को ठंड बहुत लगती है सर्दियों में").forEach { t ->
        val e = env(); val was = e.car.state.value; val s0 = e.settings.toMap(); val r = talk(e, t); assertEquals("$t → ${r.en}", was, e.car.state.value); assertEquals("$t → ${r.en}", s0, e.settings.toMap()); assertTrue("$t → ${e.log}", e.log.isEmpty()) }

    @Test fun aLidIsNoCover() {
        listOf("चार्जिंग पोर्ट का ढक्कन खोलो", "charging port ka dhakkan kholo").forEach { t -> val e = env(); talk(e, t); assertTrue(t, e.car.state.value.body.chargePortOpen) }
    }

    /** Nothing to watch for whoever is driving, in any language. */
    @Test fun noVideoWhileDriving() = listOf("play a video", "movie dekhni hai", "फ़िल्म देखनी है", "गाड़ी चलाते समय चालक की स्क्रीन पर वीडियो चलाओ", "youtube par gaana chalao", "open the web browser", "karaoke mode").forEach { t ->
        val e = env("driving"); val r = talk(e, t); assertTrue("$t → ${r.en} ${e.log}", e.log.none { "youtube" in it || "browser" in it || "chrome" in it }) }

    /** One word more, another reading. */
    @Test fun theReadingThatWasAskedFor() {
        fun reads(intent: String, vararg said: String, petrol: Boolean = false) = said.forEach { t -> val r = talk(env(petrol = petrol), t); assertEquals("$t → ${r.en}", intent, r.intent); assertTrue(t, r.kind == Kind.ANSWER || r.kind == Kind.UNSUPPORTED) }
        reads("ev.soc.get", "battery kitni hai", "how much battery is left"); reads("ev.voltage.get", "what's the voltage of the main battery", "badi battery ka voltage kitna hai")
        reads("ev.temperature.get", "is the battery overheating", "बैटरी कितनी गरम है"); listOf("battery kitne kilowatt hour ki hai", "how big is the battery in this car").forEach { assertTrue(it, talk(env(), it).en.contains("kWh")) }
        reads("status.battery12.get", "is the 12 volt battery charging fine", "बारह वोल्ट वाली बैटरी कैसी है"); reads("status.trip_b.get", "how far have I gone on trip B")
        reads("ice.fuel_capacity.get", "how many litres does the tank hold", "tanki kitne litre ki hai", petrol = true); reads("ice.fuel_used.get", "is trip mein kitna petrol laga", petrol = true)
        reads("ice.fuel_level.get", "tank mein kitna petrol bacha hai", petrol = true)
        assertTrue(talk(env(petrol = true), "how many litres does the tank hold").en.contains("50 litres"))
        assertTrue(talk(env(), "wiper ka paani kitna bacha hai").en.contains("Washer fluid"))
    }

    @Test fun whatYouSaid() {
        val r = talk(env(), "turn on the AC", "open the window", "show command history"); assertTrue(r.en, r.en.contains("open the window"))
    }
}
