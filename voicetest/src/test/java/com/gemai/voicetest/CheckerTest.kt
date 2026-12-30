package com.gemai.voicetest

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CheckerTest {
    private val c = Checker { File("../app/src/main/assets/vehicles/$it/manual.txt").readText() }
    private fun s(text: String, feature: String = "Climate", wake: Boolean = false) = Sentence("x", "English", feature, "EV", text, wake)
    private fun v(s: Sentence, heard: String) = c.check(s, Hearing(heard, listOf(heard), false)).first

    @Test fun `the same words are right`() { assertEquals(Verdict.RIGHT, v(s("set the temperature to 22"), "Set the temperature to 22.")) }
    @Test fun `other words for the same thing are right`() { assertEquals(Verdict.RIGHT, v(s("AC 22 par karo"), "एसी 22 पर करो")) }
    @Test fun `another number is wrong`() { assertEquals(Verdict.WRONG, v(s("set the temperature to 22"), "set the temperature to 27")) }
    @Test fun `another window is wrong`() { assertEquals(Verdict.WRONG, v(s("open the driver window", "Windows and doors"), "open the passenger window")) }
    @Test fun `nothing heard is missed`() { assertEquals(Verdict.MISSED, v(s("open the boot"), "")) }
    @Test fun `a song has to sound right`() {
        assertEquals(Verdict.RIGHT, v(s("play kishore kumar", "Music"), "play किशोर कुमार"))
        assertNotEquals(Verdict.RIGHT, v(s("play arijit singh", "Music"), "play idlits"))
    }
    @Test fun `talk that is not for Gem should do nothing`() {
        val t = s("I closed the shop early on Sunday", Checker.NOT_FOR_GEM)
        assertEquals(Verdict.RIGHT, v(t, "I closed the shop early on Sunday")); assertEquals(Verdict.WRONG, v(t, "open the boot"))
    }
    @Test fun `gibberish is not a right answer to a question Gem would pass on`() { assertNotEquals(Verdict.RIGHT, v(s("who won the cricket world cup in 1983", "Talk and questions"), "bubble wrap over the hill")) }
    @Test fun `the name in front is not part of the command`() { assertEquals(Verdict.RIGHT, v(s("Hey Gem, open the boot", "Windows and doors", true), "open the boot")) }

    @Test fun `every sentence is right when heard perfectly`() {
        val all = Session.sentences(File("src/main/assets/sentences.json").readText()).values.flatten().flatten().distinctBy { it.text }
        val bad = all.filter { v(it, it.command) != Verdict.RIGHT }
        if (bad.isNotEmpty()) File("build/leave_out_more.txt").writeText(bad.joinToString("") { it.command + "\n" })
        println("BAD ${bad.size} of ${all.size}: " + bad.joinToString("\n") { "${it.id} ${it.text} -> ${c.check(it, Hearing(it.command, listOf(it.command), false))}" })
        assertEquals(bad.joinToString("\n") { it.command }, 0, bad.size)
    }
}
