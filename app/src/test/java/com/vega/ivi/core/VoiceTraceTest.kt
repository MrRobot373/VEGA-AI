package com.vega.ivi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTraceTest {
    @Test fun summarisesStagesOfATurn() {
        var t = 1_000L
        val logged = mutableListOf<String>()
        val tr = VoiceTrace({ t }, { logged += it })
        tr.start("mic"); t += 1800; tr.mark("heard"); tr.note("ended early by words")
        t += 4; tr.mark("understood"); t += 2; tr.mark("replied"); t += 2100; tr.mark("spoken"); tr.finish()
        assertEquals("Turn 1 (mic): heard +1800 ms · understood +4 ms · replied +2 ms · spoken +2100 ms · total 3906 ms [ended early by words]", tr.last.value)
        assertEquals(1, logged.size)
        tr.start("typed"); tr.start("wake") // an unfinished turn is closed by the next one
        assertTrue(tr.last.value.startsWith("Turn 2 (typed)"))
    }
}
