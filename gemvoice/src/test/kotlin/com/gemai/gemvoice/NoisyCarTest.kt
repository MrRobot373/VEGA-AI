package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Nlu
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** What the recognisers write in a noisy car, and what Gem must (not) make of it. */
class NoisyCarTest {
    private val nlu = Nlu.load(File("src/main/resources/nlu/catalogue.json").readText())
    private lateinit var env: QaMatrixTest.QaEnv
    private fun hear(t: String, lone: Boolean = false, climate: Boolean = true): Reply {
        env = QaMatrixTest.QaEnv("EV", "GMS SE EV", QaMatrixTest().initial(emptySet())); if (!climate) env.car.setClimateOn(false)
        return GemBrain(nlu, env, clock = { 1_000_000L }).also { it.unsureHearing = true; it.loneHearing = lone; it.alsoHeard = listOf(t) }.handle(t)
    }

    /** चलाओ (run it) loses its second vowel and becomes चलो (let's go): nobody drives to a song or a fan. */
    @Test fun whatRunsIsNotAPlace() {
        for ((t, i) in listOf("गाने चलो" to "media.play", "गाना चलो प्लीज़" to "media.play", "gaane chalo" to "media.play", "music chalo yaar" to "media.play", "एसी चलो" to "hvac.ac.on", "वाइपर चलो" to "wiper.front.on", "wiper chalo" to "wiper.front.on",
            "पंखा चलो" to "hvac.fan.set", "pankha chalo" to "hvac.fan.set", "यू एस बी से गाने चलो" to "media.source.usb")) assertEquals(t, i, hear(t).intent)
    }
    @Test fun placesAreStillPlaces() {
        for ((t, i) in listOf("घर चलो" to "ivi.home", "हिंजवडी चलो" to "ivi.destination", "एयरपोर्ट चलो" to "ivi.destination", "रेडियो कॉलोनी चलो" to "ivi.destination", "marine drive chalo" to "ivi.destination", "office chalo" to "ivi.work")) { val r = hear(t); assertEquals(t, i, r.intent); assertNotEquals(t, Kind.ASK, r.kind) }
    }
    @Test fun letsGoWithoutAPlaceAsksWhereTo() { for (t in listOf("प्लीज़ चलो", "प्लीस चलो", "please chalo", "यार चलो")) { val r = hear(t); assertEquals(t, Kind.ASK, r.kind); assertTrue(t, env.log.isEmpty()) } }

    /** A word that only resembles अनलॉक does not open the car; the word itself does. */
    @Test fun theCarIsNotUnlockedOnAGuess() {
        for (t in listOf("पी जी आई अलॉक", "फ अलोक", "अलॉक से एे")) { val r = hear(t); assertEquals("$t: ${r.en}", Kind.ASK, r.kind) }
        for (t in listOf("कार अनलॉक करो", "गाड़ी अनलॉक कर दो", "unlock the car", "gaadi unlock karo")) assertEquals(t, Kind.ACTION, hear(t).kind)
    }
    /** One recogniser heard a word that could be a place, the others something else: a question, not a route. */
    @Test fun aLonePlaceIsAskedAbout() {
        for (t in listOf("marina", "westyc का", "बृहत चलोआ")) { val r = hear(t, lone = true); assertEquals("$t: ${r.en}", Kind.ASK, r.kind); assertTrue(t, env.log.isEmpty()) }
        assertEquals("Did you say to go to Marina?", hear("marina", lone = true).en); assertEquals("ivi.destination", hear("marina").intent)
    }
    @Test fun theFanGoesOn() {
        for (t in listOf("पंखा चलाओ", "पंखा चालू करो", "pankha chala do", "fan chalao", "fan on karo", "turn on the fan", "switch the fan on", "ब्लोअर चलाओ", "blower on")) {
            val r = hear(t, climate = false); assertEquals(t, "hvac.fan.set", r.intent); assertTrue("$t: ${r.en}", env.car.state.value.climate.let { it.on && it.fan > 0 }); assertTrue(t, "already" in hear(t).en)
        }
        assertEquals("hvac.relative.fan_up", hear("पंखा तेज़ चलाओ").intent); assertEquals("seat.vent.on", hear("seat fan on").intent); assertEquals("hvac.fan.get", hear("क्या पंखा चल रहा है").intent)
    }
    /** The name as the recogniser wrote it over road and fan noise, and what must not wake Gem. */
    @Test fun theNameInNoise() {
        for ((t, rest) in listOf("हेई जैम ओपन द विंडर" to "ओपन द विंडर", "हेजैम" to "", "हेजन थर्न ऑन सी" to "थर्न ऑन सी", "ह जीम गाना बजाओ" to "गाना बजाओ", "हई जेम गाना बचाऊ" to "गाना बचाऊ", "हैे जीम खिड़की खोलो" to "खिड़की खोलो", "एे जेम खिड़की खोलो" to "खिड़की खोलो",
            "हे जेम एसी चालू करो" to "एसी चालू करो")) assertEquals(t, rest, Wake.after(t))
        for (t in listOf("हजम हो गया खाना", "हाँ जी बोलिए", "है जो भी हो", "हम जाम में हैं", "ये जानते हैं", "हर जगह भीड़ है", "एक जन आया था", "भेजें", "पेजी", "है क्या", "हाई जंप", "आज जन्मदिन है")) assertNull(t, Wake.after(t))
        for (t in listOf("हाई जिंक गाना बजाओ", "हैे जे", "हृजे")) assertTrue(t, Wake.nearly(t)); for (t in listOf("मुझे घर जाना है", "क्या हाल है", "गाड़ी में बैठो")) assertFalse(t, Wake.nearly(t))
    }
    @Test fun speakLouderIsForGem() { for (t in listOf("can you speak louder", "Can you speak louder?", "Can I speak louder?", "speak up please", "could you talk a bit louder?")) assertTrue(t, hear(t).intent in setOf("media.volume_up", "ui.voice.louder")) }
}
