package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Nlu
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Several recognisers heard the same command: which words Gem acts on, and when it asks instead. */
class EarsTest {
    private val nlu = Nlu.load(File("src/main/resources/nlu/catalogue.json").readText())
    private var env = QaMatrixTest.QaEnv("EV", "GMS SE EV", QaMatrixTest().initial(emptySet()))
    private fun brain() = GemBrain(nlu, env, clock = { 1_000_000L })

    /** As the app does it: weigh the ears, then hand Gem the chosen words. */
    private fun hear(b: GemBrain, vararg ears: List<String>): Reply {
        val c = b.weigh(ears.toList())
        b.unsureHearing = true; b.loneHearing = c.alone; b.alsoHeard = ears.toList().flatten()
        return b.handle(ears[c.ear][c.reading])
    }

    @Test fun twoThatAgreeBeatOneThatDoesNot() {
        val r = hear(brain(), listOf("वन्डो नीचे", "वन्डो नीचे"), listOf("sunroof खोल दो"), listOf("Sunroof cold do"))
        assertEquals("body.sunroof.open", r.intent); assertEquals(Kind.ACTION, r.kind)
    }

    @Test fun silenceInOneEarIsNoDisagreement() {
        val c = brain().weigh(listOf(listOf("turn on the headlights", "टर्न ऑन द हेडलाइट्स"), emptyList(), listOf("")))
        assertEquals(0, c.ear); assertFalse(c.alone)
        val none = brain().weigh(listOf(emptyList(), emptyList(), emptyList()))
        assertFalse(none.alone)
    }

    /** What opens the car, written by one ear only, is asked about, and done on a yes (see MomentsTest for the harmless rest). */
    @Test fun aloneAndDoubtfulIsAsked() {
        val b = brain(); b.unsureHearing = true; b.loneHearing = true
        val r = b.handle("open the boot")
        assertEquals(Kind.ASK, r.kind); assertTrue(env.log.isEmpty())
        b.unsureHearing = false; b.loneHearing = false
        assertEquals("body.trunk.open", b.handle("yes").intent)
    }

    /** ... but a question, or a screen, needs no permission. */
    @Test fun aloneButHarmlessIsAnswered() {
        val b = brain(); b.unsureHearing = true; b.loneHearing = true
        assertEquals(Kind.ANSWER, b.handle("what is my tyre pressure").kind)
    }

    /** All agree on the call; the name is taken from the ear that writes English best. */
    @Test fun namesComeFromTheEarThatWritesThemBest() {
        val c = brain().weigh(listOf(listOf("navigate to connect place", "नेविगेट टू कनॉट प्लेस"), listOf("navigate to conot place"), listOf("Navigate to Connaught Place.")))
        assertEquals(2, c.ear)
        val m = brain().weigh(listOf(listOf("कनॉट प्लेस ले चलो"), listOf("connaught place ले चलो"), listOf("Connaught place lay chalo")))
        assertEquals(1, m.ear)
    }

    /** While Gem waits for an answer, the first ear's words stand. */
    @Test fun anAnswerIsNotSecondGuessed() {
        val b = brain(); b.handle("send a message to Rahul")
        assertEquals(0, b.weigh(listOf(listOf("मैं दस मिनट में आ रहा हूँ"), listOf("मैं ten minute में आ रहा हूँ"), listOf("Open the window"))).ear)
    }

    /** Misheard, but the guess is good: ask, don't give up. Typed nonsense still gets an honest "not sure". */
    @Test fun aWeakGuessIsOfferedWhenHeard() {
        val said = "ब्लोअर की स्पीड चर पे"
        val b = brain(); b.unsureHearing = true; b.alsoHeard = listOf("blower की speed चार पे", said)
        assertNotEquals(Kind.UNKNOWN, b.handle(said).kind)
        assertNotEquals(Kind.ACTION, brain().handle("blib blob frum").kind)
    }

    /** "Hey Gem, turn on the AC" in one breath: the other ears spell the name their own way. */
    @Test fun theNameIsTakenOffHoweverItWasSpelled() {
        for (h in listOf("Hey Jim, turn on the AC.", "hey gem turn on the AC", "Hey, Gem. Turn on the AC", "he jame turn on the AC", "A gem turn on the AC", "हे जेम turn on the AC"))
            assertEquals(h, "turn on the ac", Wake.command(h).lowercase().trim('.', ' '))
        for (h in listOf("turn on the AC", "open the window", "a little warmer please", "hi, how are you", "गाना लगाओ")) assertEquals(h, Wake.command(h))
    }

    /** "Umm" is no part of a place's name, however the ear spells it. */
    @Test fun hesitationIsNotPartOfTheRequest() {
        for (t in listOf("अम्म घर पहुँचा दो", "अम घर पहुँचा दो", "उम घर पहुँचा दो", "umm घर पहुँचा दो", "घर पहुँचा दो अम्म")) {
            env = QaMatrixTest.QaEnv("EV", "GMS SE EV", QaMatrixTest().initial(emptySet()))
            assertEquals(t, "ivi.home", brain().handle(t).intent)
        }
    }
}
