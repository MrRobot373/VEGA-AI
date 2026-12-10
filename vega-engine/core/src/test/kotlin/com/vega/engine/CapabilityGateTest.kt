package com.vega.engine

import com.vega.engine.CapabilityGate.Decision
import com.vega.engine.CapabilityGate.Result
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CapabilityGateTest {
    private val cat = CapabilityCatalogue.bundled()
    private fun gate(vararg on: Pair<String, Boolean>) = CapabilityGate(cat, CarCapabilities(switches = on.toMap()))

    @Test fun `bundled file is consistent`() {
        assertTrue(cat.switches.size > 50)
        cat.catalogue.values.forEach { assertTrue(it.action in cat.actions, "unknown action ${it.action}") }
        cat.switches.flatMap { it.blocks }.forEach { assertTrue(it.action in cat.actions, "unknown action ${it.action}") }
        assertEquals(cat.switches.size, cat.switches.map { it.id }.toSet().size)
    }

    @Test fun `missing feature is refused in the driver's language`() {
        val r = gate("seats.heat_front" to false).check("seat.heat", mapOf("seat" to "driver", "state" to "on"))
        assertIs<Result.Unsupported>(r)
        assertEquals("Is gaadi mein aage ki heated seat nahi hai.", r.reply(Lang.HINGLISH))
        assertEquals("This car doesn't have heated front seats.", r.reply(Lang.EN))
    }

    @Test fun `feature that exists runs`() {
        val r = gate("seats.heat_front" to true).check("seat.heat", mapOf("seat" to "driver", "state" to "on"))
        assertIs<Result.Allowed>(r)
    }

    @Test fun `only seat that moves is chosen when the driver doesn't say which`() {
        val r = gate("seats.driver_power" to true, "seats.passenger_power" to false).check("seat.move", mapOf("direction" to "forward"))
        assertIs<Result.Allowed>(r)
        assertEquals("driver", r.slots["seat"])
    }

    @Test fun `no powered seats means seat move is refused even without a seat named`() {
        val r = gate("seats.driver_power" to false, "seats.passenger_power" to false).check("seat.move", mapOf("direction" to "forward"))
        assertIs<Result.Unsupported>(r)
    }

    @Test fun `both seats powered leaves the choice to the dialogue`() {
        val r = gate("seats.driver_power" to true, "seats.passenger_power" to true).check("seat.move", mapOf("direction" to "back"))
        assertIs<Result.Allowed>(r)
        assertFalse("seat" in r.slots)
    }

    @Test fun `manual rear windows still open the front ones with a note`() {
        val g = gate("windows.rear_power" to false)
        val all = g.check("win.set", mapOf("pos" to "all", "state" to "open"))
        assertIs<Result.Allowed>(all)
        assertEquals(1, all.notes.size)
        assertIs<Result.Unsupported>(g.check("win.set", mapOf("pos" to "rear_left", "state" to "open")))
    }

    @Test fun `temperature outside the car's range is clamped and explained`() {
        val g = CapabilityGate(cat, CarCapabilities().withRange("climate.temp_range", 18, 28))
        val r = g.check("hvac.temp.set", mapOf("value" to "16"))
        assertIs<Result.Allowed>(r)
        assertEquals("18", r.slots["value"])
        assertTrue(r.notes.single().en.contains("18 to 28"))
    }

    @Test fun `single zone car still sets the cabin temperature`() {
        val r = gate("climate.dual_zone" to false, "climate.rear_zone" to false).check("hvac.temp.set", mapOf("value" to "22"))
        assertIs<Result.Allowed>(r)
    }

    @Test fun `catalogue command names are checked too`() {
        val g = gate("windows.sunroof" to false)
        assertIs<Result.Unsupported>(g.checkCatalogue("body.sunroof.open"))
        assertIs<Result.Allowed>(g.checkCatalogue("hvac.ac.on"))
    }

    @Test fun `unsure model only offers what the car can do`() {
        val d = gate("seats.heat_front" to false).decide(listOf(
            CapabilityGate.Candidate("seat.heat", 0.5f), CapabilityGate.Candidate("hvac.temp.adjust", 0.35f)),
            mapOf("seat" to "driver"))
        assertIs<Decision.Confirm>(d)
        assertEquals("hvac.temp.adjust", d.allowed.action)
    }

    @Test fun `sure model asking for a missing feature is refused, not redirected`() {
        val d = gate("seats.heat_front" to false).decide(listOf(
            CapabilityGate.Candidate("seat.heat", 0.92f), CapabilityGate.Candidate("hvac.temp.adjust", 0.05f)),
            mapOf("seat" to "driver"))
        assertIs<Decision.Refuse>(d)
    }

    @Test fun `actions outside the catalogue pass through`() {
        assertIs<Result.Allowed>(gate().check("none"))
    }
}

class InstallerPinTest {
    @Test fun `hash verifies only the right pin`() {
        val h = InstallerPin.hash("4826")
        assertTrue(h.startsWith("pbkdf2$"))
        assertTrue(InstallerPin.verify("4826", h))
        assertFalse(InstallerPin.verify("4827", h))
        assertFalse(InstallerPin.needsUpgrade(h))
    }

    @Test fun `old VEGA studio pins still work once`() {
        val legacy = "6a9b2bfba64b0bb2c0b3e1b80e9c4a8c" // not a real hash: must fail
        assertFalse(InstallerPin.verify("1234", legacy))
        val real = java.security.MessageDigest.getInstance("SHA-256").digest("vega-studio:1234".toByteArray())
            .joinToString("") { "%02x".format(it) }
        assertTrue(InstallerPin.verify("1234", real))
        assertTrue(InstallerPin.needsUpgrade(real))
    }

    @Test fun `five wrong tries lock the menu`() {
        var t = 0L
        val a = PinAttempts { t }
        repeat(4) { a.record(false) }
        assertEquals(0, a.waitMs())
        a.record(false)
        assertEquals(30_000, a.waitMs())
        t += 30_000
        assertEquals(0, a.waitMs())
        a.record(true)
        a.record(false)
        assertEquals(0, a.waitMs())
    }
}
