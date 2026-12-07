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

    @Test fun realManualAnswersWorkshopQuestions() {
        val t = ManualStore.parse(java.io.File("src/main/assets/vehicles/gms-se-ev/manual.txt").readText())
        assertTrue(t.size > 40)
        assertEquals("Brake pads and discs", ManualStore.search(t, "brake pad minimum thickness").first().title)
        assertEquals("Brake fluid", ManualStore.search(t, "breaks fluid").first().title)
        assertEquals("Wheels, tyres and pressures", ManualStore.search(t, "wheel nut torque").first().title)
        assertTrue(ManualStore.search(t, "tire pressure").first().title.contains("yre"))
    }

    @Test fun everyCarHasAManualAndProfile() {
        val cars = java.io.File("src/main/assets/vehicles").listFiles()!!.filter { it.isDirectory }
        assertEquals(6, cars.size)
        for (dir in cars) {
            val t = ManualStore.parse(java.io.File(dir, "manual.txt").readText())
            assertTrue("${dir.name} manual", t.size > 10)
            val p = java.io.File(dir, "profile.json").readText()
            assertTrue("${dir.name} name", Regex("\"name\":\\s*\"GMS ").containsMatchIn(p))
            assertTrue("${dir.name} credit", p.contains("\"source\": \"https://sketchfab.com/models/"))
        }
    }
}
