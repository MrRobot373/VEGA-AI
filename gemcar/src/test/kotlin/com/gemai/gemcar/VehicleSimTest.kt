package com.gemai.gemcar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleSimTest {
    private val car = VehicleSim()
    private val s get() = car.state.value

    @Test fun startsLockedAndParked() {
        assertTrue(s.body.locked); assertTrue(s.parked)
    }

    @Test fun openingLockedDoorsUnlocksFirst() {
        assertEquals(Outcome.Done, car.setDoorsOpen(true))
        assertFalse(s.body.locked); assertTrue(s.body.doorsOpen)
    }

    @Test fun lockingShutsTheDoorsAndCountsAnEvent() {
        car.setDoorsOpen(true)
        val before = s.body.lockEvents
        car.setLocked(true)
        assertFalse(s.body.doorsOpen); assertEquals(before + 1, s.body.lockEvents)
    }

    @Test fun nothingOpensWhileDriving() {
        car.drive(Gear.D, 40)
        assertTrue(car.setDoorsOpen(true) is Outcome.Refused)
        assertTrue(car.setTrunkOpen(true) is Outcome.Refused)
        assertTrue(car.setFrunkOpen(true) is Outcome.Refused)
        assertTrue(car.setChargePortOpen(true) is Outcome.Refused)
        assertFalse(s.body.doorsOpen || s.body.trunkOpen || s.body.frunkOpen || s.body.chargePortOpen)
        // Closing is always allowed.
        assertEquals(Outcome.Done, car.setTrunkOpen(false))
    }

    @Test fun drivingOffLocksTheCar() {
        car.setLocked(false)
        car.drive(Gear.D, 5)
        assertTrue(s.body.locked)
    }

    @Test fun temperatureIsRoundedAndLimited() {
        car.setTemperature(Zone.DRIVER, 22.3f); assertEquals(22.5f, s.climate.driverTemp)
        car.setTemperature(Zone.PASSENGER, 40f); assertEquals(Climate.TEMP_MAX, s.climate.passengerTemp)
        car.setTemperature(Zone.PASSENGER, 3f); assertEquals(Climate.TEMP_MIN, s.climate.passengerTemp)
    }

    @Test fun fanTurnsClimateOn() {
        car.setClimateOn(false); car.setFan(9)
        assertTrue(s.climate.on); assertEquals(Climate.FAN_MAX, s.climate.fan)
    }

    @Test fun seatsStayInTheirTravel() {
        car.setSeat(Zone.DRIVER, position = 5f, recline = -1f)
        assertEquals(Seats.POSITION_MAX, s.seats.driverPosition)
        assertEquals(Seats.RECLINE_MIN, s.seats.driverRecline)
        car.setSeat(Zone.PASSENGER, recline = .2f)
        assertEquals(0f, s.seats.passengerPosition); assertEquals(.2f, s.seats.passengerRecline)
        car.resetSeats(); assertEquals(Seats(), s.seats)
    }

    @Test fun moodLightKeepsItsColour() {
        car.setMoodLight(true, 0x123456); car.setMoodLight(false); car.setMoodLight(true)
        assertEquals(MoodLight(true, 0x123456), s.mood)
        car.setMoodLight(true, 0xFFABCDEF.toInt())
        assertEquals(0xABCDEF, s.mood.rgb)
    }
}
