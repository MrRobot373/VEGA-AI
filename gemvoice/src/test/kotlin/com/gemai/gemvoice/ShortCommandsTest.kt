package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * Two or three words are all a recogniser has to go on. When the English one writes the same again with silence around the
 * sound, it is believed though the two Hindi ones heard nonsense; when it doesn't, Gem asks as before.
 */
class ShortCommandsTest {
    private val nlu = Nlu.load(File("src/main/resources/nlu/catalogue.json").readText())
    private lateinit var env: QaMatrixTest.QaEnv
    private fun brain(): GemBrain { env = QaMatrixTest.QaEnv("EV", "GMS SE EV", QaMatrixTest().initial(emptySet())); return GemBrain(nlu, env, clock = { 1_000_000L }).also { it.unsureHearing = true } }
    private fun read(x: String) = listOf(if (Text.hasDevanagari(x)) DevaEnglish.bundled!!.english(AsrRepair.fix(x)).orEmpty() else "", x).filter { it.isNotBlank() }
    /** What three ears wrote, as the app puts it to Gem. */
    private fun hear(b: GemBrain, steady: Set<Int>, vararg ears: String): Reply { val l = ears.map(::read); val c = b.weigh(l, steady); b.loneHearing = c.alone; b.alsoHeard = l.flatten(); return b.handle(l[c.ear][c.reading]) }

    /** Heard so from real speakers: the first two ears make nothing of it, the third has every word. */
    private val heard = listOf(
        Triple("टनलों लाइटिंग", "tern of light in", "Turn off lighting.") to "cabin.light.ambient.off",
        Triple("डिज़ेबल शफ़ल", "the able shuffle", "Disable shuffle.") to "media.shuffle",
        Triple("स्लो द वालू स्पीकर", "slo the value speaker", "Slow the volume speaker.") to "media.volume_down")

    @Test fun theSameTwiceIsBelieved() { for ((e, i) in heard) { val r = hear(brain(), setOf(2), e.first, e.second, e.third); assertEquals("${e.third}: ${r.en}", i, r.intent); assertNotEquals(e.third, Kind.ASK, r.kind) } }
    @Test fun onceIsAskedAbout() { for ((e, _) in heard.filter { it.second != "media.shuffle" }) { val r = hear(brain(), emptySet(), e.first, e.second, e.third); assertTrue("${e.third}: ${r.en}", r.kind == Kind.ASK || r.kind == Kind.UNKNOWN) } }
    /** What moves (a seat, a door) keeps its own question, however clearly it was heard. */
    @Test fun movingPartsAreStillAskedAbout() { val r = hear(brain(), setOf(2), "गो वर्ड प्लीज़", "go for word please", "Go forward, please."); assertEquals(r.en, Kind.ASK, r.kind) }
    /** Hindi stays the Hindi ear's, however steadily the English one writes its idea of it. */
    @Test fun hindiIsNotTurnedIntoEnglish() {
        for ((h, s, e, i) in listOf(listOf("ड्राइवर की खिड़की खोलो", "driver की खिड़की खोलो", "Driver Kik Kikolo.", "window.open"), listOf("एसी बंद कर दो", "ac बंद कर दो", "Easy bend cardo.", "hvac.ac.off"), listOf("गाना बदलो", "गाना बदलो", "Ghana but low.", "media.next")))
            assertEquals(h, i, hear(brain(), setOf(2), h, s, e).intent)
    }
    @Test fun oneWordIsNotEnoughToBeSure() {
        val b = brain(); for (t in listOf("सताईस", "सायन", "फलो")) assertTrue(t, b.tooShortToBeSure(t))
        for (t in listOf("हाँ", "नहीं", "रुको", "yes", "stop", "Hey Gem, cancel", "एसी बंद करो", "ब्लोअर बंद")) assertFalse(t, b.tooShortToBeSure(t))
    }
    /** The English ear ends every sentence with a full stop; the time before it still counts. */
    @Test fun aFullStopDoesNotLoseTheTime() {
        for ((t, at) in listOf("Set a reminder for my meeting at eight PM." to "2026-12-07T20:00", "Set reminder for meeting at three PM tomorrow." to "2026-12-08T15:00", "Remind me at 9 p.m. to call Mom." to "2026-12-07T21:00", "Remind me on Friday at 4 PM to see the dentist." to "2026-12-11T16:00")) {
            val b = brain(); b.handle(t); assertTrue("$t ${env.log}", env.log.any { it.startsWith("remind:") && it.endsWith(at) && "omorrow" !in it }) }
    }
    /** "Reply with ...", and the rest was lost: nothing is sent, Gem asks what to say. */
    @Test fun halfAReplyIsNotSent() { for (t in listOf("Reply with.", "reply with", "Reply saying")) { val b = brain(); val r = b.handle(t); assertTrue("$t ${env.log}", env.log.isEmpty()); assertEquals(t, Kind.ASK, r.kind) } }
    /** Calls and messages are asked about, however steadily they were heard. */
    @Test fun whatReachesOthersIsAskedAbout() { val r = hear(brain(), setOf(2), "यही भैया", "य पिया", "Call Priya."); assertTrue(r.en, r.kind == Kind.ASK && env.log.isEmpty()) }
    @Test fun sameWordsWhateverTheFullStops() { assertTrue(GemBrain.sameWords("Go forward, please.", "go forward please")); assertFalse(GemBrain.sameWords("Play tunes.", "Play twice.")); assertFalse(GemBrain.sameWords("", "")); assertTrue(GemBrain.sameWords("गाना बदलो।", "गाना बदलो")) }
    /** The question says what was heard, and never one of the programme's own names. */
    @Test fun theQuestionSaysWhatWasHeard() {
        val b = brain(); b.loneHearing = true; assertEquals("Did you say \"Play pop\"?", b.handle("Play pop.").en); b.loneHearing = false; b.handle("yes"); assertTrue(env.log.toString(), env.log.any { it.contains("pop", true) })
        for (t in listOf("repeat this song", "shuffle the songs", "go to sleep", "I'm sleepy", "open my music", "call Priya", "take me to India Gate")) { val x = brain(); x.loneHearing = true; val r = x.handle(t); if (r.kind == Kind.ASK) assertFalse("$t: ${r.en}", Regex("[a-z]\\.[a-z]").containsMatchIn(r.en)) }
    }
}
