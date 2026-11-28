package com.vega.ivi.vehicle

import com.vega.ivi.voice.nlu.Quantity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Workbook validation scenarios (T-numbers) against the simulator. */
@OptIn(ExperimentalCoroutinesApi::class)
class SimulatorTest {
    private val bev = SeedProfiles.list.first { it.powertrain == Powertrain.BEV }
    private val petrol = SeedProfiles.list.first { it.powertrain == Powertrain.PETROL }
    private val diesel = SeedProfiles.list.first { it.powertrain == Powertrain.DIESEL }
    private val cng = SeedProfiles.list.first { it.powertrain == Powertrain.CNG }

    private fun TestScope.sim(p: VehicleProfile) = VehicleSimulator(backgroundScope, p)

    @Test fun doorCompletesOnlyAfterMotion() = runTest { // T01 feedback rule
        val s = sim(bev)
        val events = mutableListOf<SimEvent>()
        backgroundScope.launch { s.events.toList(events) }
        val o = s.dispatch(VehicleCommand("body.door.open", "front_passenger"))
        assertEquals(Status.STARTED, o.status)
        advanceTimeBy(300)
        assertTrue(events.isEmpty())
        assertTrue(s.state.value.doors.getValue("fl").pos in 0.01f..0.99f) // RHD: passenger is front-left
        advanceTimeBy(1500)
        assertEquals(1f, s.state.value.doors.getValue("fl").pos)
        assertTrue(events.any { it is SimEvent.MotionDone && it.key == "door.fl" })
        assertEquals(0f, s.state.value.doors.getValue("fr").pos) // driver door untouched
    }

    @Test fun allDoorsOpenIndependently() = runTest { // T02
        val s = sim(bev)
        s.dispatch(VehicleCommand("body.door.open", "all"))
        advanceTimeBy(2000)
        assertTrue(s.state.value.doors.values.all { it.pos == 1f })
    }

    @Test fun windowRelative() = runTest { // T03
        val s = sim(bev)
        s.dispatch(VehicleCommand("window.set", "driver", listOf(Quantity(30.0, "percent"))))
        advanceTimeBy(4000)
        s.dispatch(VehicleCommand("window.relative", "driver", listOf(Quantity(20.0, "percent"))))
        advanceTimeBy(4000)
        assertEquals(0.5f, s.state.value.windows.getValue("fr").pos, 0.001f)
        assertEquals(0f, s.state.value.windows.getValue("fl").pos)
    }

    @Test fun climateConvergesGradually() = runTest { // T05
        val s = sim(bev)
        s.dispatch(VehicleCommand("hvac.ac.on"))
        s.dispatch(VehicleCommand("hvac.temp.set", "all", listOf(Quantity(22.0, "degree"))))
        val start = s.state.value.hvac.cabinTemp
        advanceTimeBy(1100) // slow physics steps at 1 Hz
        val after1s = s.state.value.hvac.cabinTemp
        assertTrue(after1s < start && after1s > 22.5)
        advanceTimeBy(120_000)
        assertEquals(22.0, s.state.value.hvac.cabinTemp, 0.6)
    }

    @Test fun idleCarStopsPublishingStates() = runTest { // perf: an idle car must not redraw the cockpit
        val s = sim(bev)
        s.dispatch(VehicleCommand("hvac.ac.on"))
        s.dispatch(VehicleCommand("hvac.temp.set", "all", listOf(Quantity(22.0, "degree"))))
        advanceTimeBy(600_000) // cabin settles on the set point
        assertEquals(22.0, s.state.value.hvac.cabinTemp, 0.0)
        val updates = mutableListOf<VehicleState>()
        backgroundScope.launch { s.state.toList(updates) }
        advanceTimeBy(10_000)
        assertEquals(1, updates.size) // only the current value; no new states while nothing moves
    }

    @Test fun ambientColourPreservesBrightness() = runTest { // T06
        val s = sim(bev)
        s.dispatch(VehicleCommand("cabin.brightness.ambient.set", quantities = listOf(Quantity(35.0, "percent"))))
        s.dispatch(VehicleCommand("cabin.color.ambient.set", color = "#3D7BFF"))
        assertEquals("#3D7BFF", s.state.value.ambient.color)
        assertEquals(35, s.state.value.ambient.brightness)
    }

    @Test fun wrongPowertrainRejected() = runTest { // T10
        val s = sim(petrol)
        val o = s.dispatch(VehicleCommand("body.charge_flap.open"))
        assertEquals(Status.UNSUPPORTED, o.status)
        assertEquals(0f, s.state.value.chargeFlap.target)
    }

    @Test fun adBlueOnlyOnDieselWithScr() = runTest { // D02
        assertEquals(Status.UNSUPPORTED, sim(petrol).dispatch(VehicleCommand("diesel.def.get")).status)
        assertEquals(Status.DONE, sim(diesel).dispatch(VehicleCommand("diesel.def.get")).status)
    }

    @Test fun cngQuantityAndPressureSeparate() = runTest { // D03
        val s = sim(cng)
        assertTrue(s.dispatch(VehicleCommand("cng.quantity.get")).en.contains("kilograms"))
        assertTrue(s.dispatch(VehicleCommand("cng.pressure.get")).en.contains("bar"))
        assertEquals(Status.UNSUPPORTED, sim(bev).dispatch(VehicleCommand("cng.fill_flap.open")).status)
    }

    @Test fun movingVehicleBlocksDoors() = runTest { // T16
        val s = sim(bev)
        s.dispatch(VehicleCommand("sim.speed", quantities = listOf(Quantity(40.0, "kmh"))))
        val o = s.dispatch(VehicleCommand("body.door.open", "all"))
        assertEquals(Status.REJECTED, o.status)
        advanceTimeBy(2000)
        assertTrue(s.state.value.doors.values.all { it.pos == 0f })
    }

    @Test fun outOfRangeWindowRejected() = runTest { // T30
        val o = sim(bev).dispatch(VehicleCommand("window.set", "driver", listOf(Quantity(150.0, "percent"))))
        assertEquals(Status.REJECTED, o.status)
    }

    @Test fun lockRefusedWithOpenDoor() = runTest {
        val s = sim(bev)
        s.dispatch(VehicleCommand("body.door.open", "driver"))
        advanceTimeBy(2000)
        assertEquals(Status.REJECTED, s.dispatch(VehicleCommand("body.lock.lock", "all")).status)
    }

    @Test fun chargingStopsAtLimit() = runTest { // T09
        val s = sim(bev)
        s.dispatch(VehicleCommand("ev.limit.set", quantities = listOf(Quantity(83.0, "percent"))))
        s.dispatch(VehicleCommand("ev.charging.on"))
        advanceTimeBy(60_000)
        assertEquals(83.0, s.state.value.energy.socPct, 0.01)
        assertTrue(!s.state.value.energy.charging)
    }

    @Test fun unknownReadingIsUnavailableNotZero() = runTest { // T23
        val o = sim(petrol).dispatch(VehicleCommand("ice.oil_pressure.get"))
        assertEquals(Status.UNSUPPORTED, o.status)
    }
}
