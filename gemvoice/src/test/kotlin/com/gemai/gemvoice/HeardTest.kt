package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.AsrRepair
import org.junit.Assert.*
import org.junit.Test

/** What the recogniser on the unit writes, and what it must never lead to. From commands read out on the head unit. */
class HeardTest {
    private fun h(t: String) = AsrRepair.fix(AsrRepair.heard(t))
    @Test fun `a song is never a cry for help`() {
        assertEquals("गाना बजाओ", h("गाना बचाओ.")); assertEquals("लता मंगेशकर के गाने बजाओ", h("लता मंगेशकर के गाने बचाओ.")); assertEquals("gaana bajao", h("gaana bachao")); assertEquals("बचाओ", h("बचाओ!")); assertTrue("बचाओ" in h("कोई बचाओ मुझे"))
    }
    @Test fun `full stops and English letters don't get in the way`() {
        assertEquals("प्रिया को मैसेज भेजो", h("प्रिया को message भेजो.")); assertEquals("पीछे की सीट गरम करो", h("पीछे की seat गरम करो.")); assertEquals("Turn on the wipers", h("Turn on the vipers."))
        assertEquals("98.3 FM", h("98.3 FM.")); assertEquals("My wife is cold", h("My wife is cold. My wife is cold.")); assertTrue(h("हज़ार चालू करो.").startsWith("हैजर्ड"))
    }
    @Test fun `the name as the English ear writes it`() {
        for (t in listOf("Hey Jim, open the boot.", "He Jam open the boot", "They gem open the boot.", "Hijem open the boot")) { assertEquals(t, "open the boot", Wake.named(t)); assertEquals(t, "open the boot", Wake.command(t).trimEnd('.')) }
        assertEquals("", Wake.named("Hey Gem.")); for (t in listOf("He gave me the keys", "Agent passed a hospital", "The game is on", "Hey, open the window", "Hi James Bond".drop(3))) assertNull(t, Wake.named(t))
        assertEquals("बूट खोल दो", Wake.command("हे Gem बूट खोल दो")); assertEquals("open the window", Wake.command("open the window"))
    }

    private fun callsForHelp(t: String): Boolean { var sos = false; val env = object : BrainEnv by FakeEnv() { override fun sos(): Boolean { sos = true; return true } }
        val b = brain(env); val r = AsrRepair.readings(t); b.unsureHearing = true; b.alsoHeard = r; b.handle(r[b.pick(r)]); return sos }
    @Test fun `help is called when somebody needs it, and never for a song or a light`() {
        for (t in listOf("गाना बचाओ.", "लता मंगेशकर के गाने बचाओ.", "Emergency linker चालू करो.", "इमरजेंसी ब्लिंकर चालू करो", "इमरजेंसी लिंकर चालू करो.", "Turn on the emergency blinker.", "Turn off the emergency linkers.", "Emergency light ऑन करो.", "Bijli बचाओ.")) assertFalse(t, callsForHelp(t))
        for (t in listOf("बचाओ!", "My husband has collapsed.", "I think I'm having a stroke.", "मेरी माँ बेहोश हो गई है.", "Accident हो गया है.", "वो साँस नहीं ले रहा.", "Emergency help.", "Call an ambulance.", "Emergency है.")) assertTrue(t, callsForHelp(t))
    }
}
