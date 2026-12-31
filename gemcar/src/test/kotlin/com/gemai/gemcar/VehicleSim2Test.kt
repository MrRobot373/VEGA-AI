package com.gemai.gemcar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleSim2Test {
    private val car = VehicleSim()
    private val s get() = car.state.value
    private fun refused(o: Outcome) = o is Outcome.Refused

    @Test fun windowsWorkFromInsideAndCloseOnLock() {
        // Like most cars, the windows work from inside while the doors are locked.
        assertEquals(Outcome.Done, car.setWindow(WindowPos.FRONT_LEFT, 1f))
        car.setLocked(false)
        assertEquals(Outcome.Done, car.setWindow(null, .5f))
        assertEquals(.5f, s.windows.rr, 0f)
        car.setLocked(true)
        assertFalse(s.windows.anyOpen)
    }

    @Test fun chargingNeedsPortAndCableAndStopsAtTheLimit() {
        assertTrue(refused(car.setCharging(true)))
        car.setChargePortOpen(true)
        assertEquals(Outcome.Done, car.plug(true))
        assertTrue(refused(car.setChargePortOpen(false)))
        car.setBattery(89.9f); car.setChargeLimit(90)
        assertEquals(Outcome.Done, car.setCharging(true))
        car.tick(600f)
        assertEquals(90f, s.energy.batteryPct, 0f)
        assertFalse(s.energy.charging)
    }

    @Test fun singleDoorsOpenOnTheirOwn() {
        assertEquals(Outcome.Done, car.setDoorOpen(WindowPos.FRONT_LEFT, true))
        assertFalse(s.body.locked)
        assertTrue(s.body.doorOpen(WindowPos.FRONT_LEFT)); assertFalse(s.body.doorOpen(WindowPos.REAR_RIGHT))
        car.setDoorOpen(WindowPos.REAR_RIGHT, true)
        assertEquals(setOf(WindowPos.FRONT_LEFT, WindowPos.REAR_RIGHT), s.body.openDoors)
        car.setDoorOpen(WindowPos.FRONT_LEFT, false)
        assertEquals(setOf(WindowPos.REAR_RIGHT), s.body.openDoors)
        assertTrue(refused(car.drive(Gear.D, 10)))
        car.setLocked(true)
        assertFalse(s.body.doorsOpen)
        car.drive(Gear.D, 20)
        assertTrue(refused(car.setDoorOpen(WindowPos.REAR_LEFT, true)))
        assertFalse(s.body.doorsOpen)
    }

    @Test fun chargeLimitRoundsToFive() {
        car.setChargeLimit(83); assertEquals(85, s.energy.chargeLimit)
        car.setChargeLimit(10); assertEquals(50, s.energy.chargeLimit)
    }

    @Test fun cannotDriveOffWithDoorsOpenOrPluggedIn() {
        car.setDoorsOpen(true)
        assertTrue(refused(car.drive(Gear.D, 10)))
        car.setDoorsOpen(false)
        car.setChargePortOpen(true); car.plug(true)
        assertTrue(refused(car.drive(Gear.D, 10)))
        car.plug(false)
        assertEquals(Outcome.Done, car.drive(Gear.D, 30))
        assertEquals(Gear.D, s.gear)
    }

    @Test fun drivingUsesBatteryAndWarnsWhenLow() {
        car.setBattery(21f)
        car.drive(Gear.D, 100)
        car.tick(3600f)
        assertTrue(s.energy.batteryPct < 21f - 20f)
        assertTrue("Battery low" in s.warnings || "Battery very low" in s.warnings)
    }

    @Test fun `bonnet, fuel flap and turn signals only where the car can move them`() {
        val v = VehicleSim(); assertTrue(refused(v.setBonnetOpen(true))); assertTrue(refused(v.setFuelFlapOpen(true))); assertTrue(refused(v.setTurn(Turn.LEFT)))
        v.extras = setOf("bonnet", "fuel_flap", "turn")
        assertEquals(Outcome.Done, v.setFuelFlapOpen(true)); assertFalse("an open flap means an unlocked car", v.state.value.body.locked)
        assertEquals(Outcome.Done, v.setBonnetOpen(true)); v.setLocked(true); assertFalse(v.state.value.body.fuelFlapOpen); assertTrue("a bonnet falls shut only by hand", v.state.value.body.bonnetOpen)
        v.roll(Gear.D, 30); assertTrue("Bonnet open" in v.state.value.warnings); v.setBonnetOpen(false); assertTrue(refused(v.setBonnetOpen(true))); assertTrue(refused(v.setFuelFlapOpen(true)))
        assertEquals(Outcome.Done, v.setTurn(Turn.RIGHT)); assertEquals(Turn.RIGHT, v.state.value.lights.turn)
    }

    @Test fun `glass clears with the defroster and mists up in the rain`() {
        val v = VehicleSim(); v.setAc(false); v.setWeather(Weather(0, 1f, 1f)); repeat(10) { v.tick(1f) }
        assertEquals("nothing clears it by itself", 1f, v.state.value.weather.fogFront, .001f)
        v.setFrontDefrost(true); repeat(10) { v.tick(1f) }; assertEquals(.55f, v.state.value.weather.fogFront, .02f); assertEquals(1f, v.state.value.weather.fogRear, .001f)
        v.setRearDefrost(true); repeat(30) { v.tick(1f) }; assertEquals(0f, v.state.value.weather.fogFront, 0f); assertEquals(0f, v.state.value.weather.fogRear, 0f)
        v.setFrontDefrost(false); v.setRearDefrost(false); v.setWeather(Weather(3)); repeat(30) { v.tick(1f) }; assertTrue(v.state.value.weather.fogFront > .4f)
        v.setFrontDefrost(true); repeat(30) { v.tick(1f, measured = true) }; assertTrue("a car on the bus says it itself", v.state.value.weather.fogFront > .4f)
    }

    @Test fun `a trip counts until the car is left`() {
        val v = VehicleSim(); v.drive(Gear.D, 72); repeat(100) { v.tick(1f) }; var t = v.state.value.trip
        assertEquals(2f, t.km, .01f); assertEquals(72, t.averageKmh); assertEquals(72, t.topKmh); assertEquals(100f, t.sinceBreak, .1f)
        v.drive(Gear.P, 0); repeat(60) { v.tick(1f) }; assertEquals("a short stop is no break", 100f, v.state.value.trip.sinceBreak, .1f)
        v.tick(600f); assertEquals(0f, v.state.value.trip.sinceBreak, 0f); assertEquals("the trip goes on", 2f, v.state.value.trip.km, .01f)
        v.setLocked(true); assertEquals("still there to ask about", 2f, v.state.value.trip.km, .01f); v.drive(Gear.D, 36); v.tick(10f); t = v.state.value.trip
        assertEquals(.1f, t.km, .001f); assertEquals(36, t.topKmh)
    }

    @Test fun warningsForBeltAndTyres() {
        car.drive(Gear.D, 20); car.setBelt(false, true)
        assertTrue("Fasten seat belt" in s.warnings)
        car.setTyres(Tyres(2.9f, 2.9f, 2.0f, 2.9f))
        assertTrue("Low tyre pressure" in s.warnings)
    }

    @Test fun seatMemorySaveAndRecall() {
        assertTrue(refused(car.recallSeatMemory(1)))
        car.setSeat(Zone.DRIVER, .6f, .3f); car.saveSeatMemory(1)
        car.setSeat(Zone.DRIVER, -.5f, 0f)
        car.recallSeatMemory(1)
        assertEquals(.6f, s.seats.driverPosition, 0f)
        car.drive(Gear.D, 30)
        assertTrue(refused(car.recallSeatMemory(1)))
    }

    @Test fun maxAcAndSyncAndAuto() {
        car.setMaxAc(true)
        assertEquals(Climate.TEMP_MIN, s.climate.driverTemp, 0f); assertEquals(3, s.climate.fan)
        car.setFan(2); assertFalse(s.comfort.maxAc.and(s.comfort.auto))
        car.setTempSync(true); car.setTemperature(Zone.DRIVER, 24f)
        assertEquals(24f, s.climate.passengerTemp, 0f)
        assertTrue(refused(car.setAirflow(false, false, false)))
    }

    @Test fun washerAndHighBeam() {
        car.setWasherFluid(0)
        assertTrue(refused(car.washWindshield()))
        car.setHeadlights(HeadlightMode.OFF); car.setHighBeam(true)
        assertEquals(HeadlightMode.ON, s.lights.headlights); assertTrue(s.lights.highBeam)
        car.setHeadlights(HeadlightMode.PARKING); assertFalse(s.lights.highBeam)
    }

    @Test fun cabinDriftsTowardTheSetting() {
        car.setTemperature(Zone.DRIVER, 24f); car.setTemperature(Zone.PASSENGER, 24f)
        val before = s.cabinTemp
        car.tick(120f)
        assertTrue(s.cabinTemp > before && s.cabinTemp < 24f)
    }

    @Test fun rearHeatAndOccupantBelts() {
        car.setRearSeatHeat(1, 2); assertEquals(listOf(0, 2, 0), s.comfort.heatRear)
        assertTrue(refused(car.setRearSeatHeat(3, 1)))
        car.drive(Gear.D, 20)
        car.setOccupied(3, true); car.setSeatBelt(3, false)
        assertTrue("Fasten seat belt" in s.warnings)
        car.setSeatBelt(3, true)
        assertFalse("Fasten seat belt" in s.warnings)
        car.setOccupied(4, false); car.setSeatBelt(4, false)
        assertFalse("Fasten seat belt" in s.warnings)
    }

    @Test fun `a measured battery only stops at its limit`() {
        val v = VehicleSim(); v.setChargePortOpen(true); v.plug(true); v.setBattery(60f); v.setChargeLimit(65); v.setCharging(true)
        v.tick(600f, measured = true); assertEquals(60f, v.state.value.energy.batteryPct); assertTrue(v.state.value.energy.charging)
        v.setBattery(65.2f); v.tick(1f, measured = true); assertTrue(!v.state.value.energy.charging)
    }
}
