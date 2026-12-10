package com.vega.ivi.vehicle

import com.vega.engine.CapabilityGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarSetupTest {
    private val hatch = SeedProfiles.list.first { it.id == "demo-petrol-hatch" }
    private val suv = SeedProfiles.list.first { it.id == "demo-bev-suv" }

    @Test fun equipmentChipsDriveLinkedSwitches() {
        assertFalse(CarSetup.isOn(hatch, "windows.sunroof"))
        assertTrue(CarSetup.isOn(suv, "windows.sunroof"))
        val withRoof = CarSetup.set(hatch, "windows.sunroof", true)
        assertTrue(withRoof.has(Feature.SUNROOF))
    }

    @Test fun untouchedSwitchesStayOnInVega() {
        assertTrue(CarSetup.isOn(hatch, "seats.driver_power"))
        val fixed = CarSetup.set(hatch, "seats.driver_power", false)
        assertFalse(CarSetup.isOn(fixed, "seats.driver_power"))
        assertTrue(CarSetup.check(hatch, "seat.driver.forward", null) is CapabilityGate.Result.Allowed)
        assertTrue(CarSetup.check(fixed, "seat.driver.forward", null) is CapabilityGate.Result.Unsupported)
    }

    @Test fun powertrainDecidesItsSwitches() {
        assertFalse(CarSetup.isOn(hatch, "powertrain.ev"))
        assertTrue(CarSetup.isOn(suv, "powertrain.ev"))
        assertEquals(hatch, CarSetup.set(hatch, "powertrain.ev", true))
    }

    @Test fun commandsForMissingEquipmentAreRefused() {
        val r = CarSetup.check(hatch, "body.sunroof.open", null)
        assertTrue(r is CapabilityGate.Result.Unsupported)
        assertTrue(CarSetup.check(suv, "body.sunroof.open", null) is CapabilityGate.Result.Allowed)
        assertNull(CarSetup.check(suv, "no.such.command", null))
    }
}
