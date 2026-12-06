package com.gemai.demoui

import com.gemai.demoui.apps.ManualStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualTest {
    private val text = "# Charging\nOpen the charge port.\n# Seats\nMove the seat forward. Charging is not needed.\n# Wipers\nUse the washer."

    @Test fun parsesTopics() {
        val t = ManualStore.parse(text)
        assertEquals(listOf("Charging", "Seats", "Wipers"), t.map { it.title })
        assertEquals("Open the charge port.", t[0].body)
    }

    @Test fun searchNeedsEveryWordAndRanksTitlesFirst() {
        val t = ManualStore.parse(text)
        assertEquals(listOf("Charging", "Seats"), ManualStore.search(t, "charging").map { it.title })
        assertEquals(listOf("Seats"), ManualStore.search(t, "seat forward").map { it.title })
        assertTrue(ManualStore.search(t, "tyre").isEmpty())
        assertEquals(3, ManualStore.search(t, "  ").size)
    }
}
