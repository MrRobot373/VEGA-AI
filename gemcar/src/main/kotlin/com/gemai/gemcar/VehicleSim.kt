package com.gemai.gemcar

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

/**
 * A simulated car that follows the same rules a real one does:
 * openings stay shut while the car is moving, opening a locked door unlocks it first,
 * and locking shuts the doors.
 */
class VehicleSim(initial: CarState = CarState()) : GemCar {
    private val flow = MutableStateFlow(initial)
    override val state: StateFlow<CarState> = flow

    private val now get() = flow.value

    private inline fun body(change: (Body) -> Body): Outcome { flow.update { it.copy(body = change(it.body)) }; return Outcome.Done }
    private inline fun climate(change: (Climate) -> Climate): Outcome { flow.update { it.copy(climate = change(it.climate)) }; return Outcome.Done }

    private fun needsPark(opening: Boolean, what: String): Outcome? =
        if (opening && !now.parked) Outcome.Refused("Shift to Park to open the $what") else null

    // ---- Body
    override fun setLocked(locked: Boolean) = body {
        it.copy(locked = locked, doorsOpen = if (locked) false else it.doorsOpen, lockEvents = it.lockEvents + 1)
    }

    override fun setDoorsOpen(open: Boolean): Outcome {
        needsPark(open, "doors")?.let { return it }
        if (open && now.body.locked) setLocked(false)
        return body { it.copy(doorsOpen = open) }
    }

    override fun setFrunkOpen(open: Boolean) = needsPark(open, "front trunk") ?: body { it.copy(frunkOpen = open) }
    override fun setTrunkOpen(open: Boolean) = needsPark(open, "trunk") ?: body { it.copy(trunkOpen = open) }
    override fun setChargePortOpen(open: Boolean) = needsPark(open, "charge port") ?: body { it.copy(chargePortOpen = open) }
    override fun setSunroofOpen(open: Boolean) = body { it.copy(sunroofOpen = open) }

    // ---- Climate
    override fun setClimateOn(on: Boolean) = climate { it.copy(on = on) }

    override fun setTemperature(zone: Zone, celsius: Float): Outcome {
        val t = ((celsius * 2).roundToInt() / 2f).coerceIn(Climate.TEMP_MIN, Climate.TEMP_MAX)
        return climate { if (zone == Zone.DRIVER) it.copy(driverTemp = t) else it.copy(passengerTemp = t) }
    }

    override fun setFan(level: Int) = climate { it.copy(fan = level.coerceIn(1, Climate.FAN_MAX), on = true) }
    override fun setAc(on: Boolean) = climate { it.copy(ac = on) }
    override fun setRecirculate(on: Boolean) = climate { it.copy(recirculate = on) }
    override fun setFrontDefrost(on: Boolean) = climate { it.copy(frontDefrost = on) }
    override fun setRearDefrost(on: Boolean) = climate { it.copy(rearDefrost = on) }

    // ---- Seats
    override fun setSeat(seat: Zone, position: Float?, recline: Float?): Outcome {
        flow.update { s ->
            val p = (position ?: s.seats.position(seat)).coerceIn(Seats.POSITION_MIN, Seats.POSITION_MAX)
            val r = (recline ?: s.seats.recline(seat)).coerceIn(Seats.RECLINE_MIN, Seats.RECLINE_MAX)
            s.copy(seats = if (seat == Zone.DRIVER) s.seats.copy(driverPosition = p, driverRecline = r)
                           else s.seats.copy(passengerPosition = p, passengerRecline = r))
        }
        return Outcome.Done
    }

    override fun resetSeats(): Outcome { flow.update { it.copy(seats = Seats()) }; return Outcome.Done }

    // ---- Lighting
    override fun setMoodLight(on: Boolean, colorIndex: Int?): Outcome {
        flow.update { s -> s.copy(mood = MoodLight(on, (colorIndex ?: s.mood.colorIndex).coerceIn(0, MoodLight.COLORS - 1))) }
        return Outcome.Done
    }

    // ---- Simulation only (the presenter panel and tests drive these)
    fun drive(gear: Gear, speedKmh: Int) {
        flow.update { s ->
            val moving = gear != Gear.P || speedKmh > 0
            // Shifting out of Park locks the car, as most cars do by default.
            val b = if (moving && s.parked) s.body.copy(locked = true, lockEvents = s.body.lockEvents + if (s.body.locked) 0 else 1) else s.body
            s.copy(gear = gear, speedKmh = if (gear == Gear.P) 0 else speedKmh.coerceAtLeast(0), body = b)
        }
    }

    /** Restores a saved state (for example after an app restart). */
    fun restore(saved: CarState) { flow.value = saved }
}
