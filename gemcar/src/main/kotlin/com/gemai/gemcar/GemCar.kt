package com.gemai.gemcar

import kotlinx.coroutines.flow.StateFlow

/**
 * Everything Gem (voice) and the cockpit screens may read or change on the car.
 *
 * The screens and the voice assistant both call these actions, so a tap and a spoken
 * command change the same state and the screen always shows what really happened.
 * Today the only implementation is [VehicleSim]; on a real car this interface is
 * implemented on top of the vehicle's own signals instead.
 *
 * Every action returns an [Outcome]: [Outcome.Done] when the car did it, or
 * [Outcome.Refused] with a reason the UI or Gem can show or say.
 */
interface GemCar {
    val state: StateFlow<CarState>

    // Body
    fun setLocked(locked: Boolean): Outcome
    fun setDoorsOpen(open: Boolean): Outcome
    fun setFrunkOpen(open: Boolean): Outcome
    fun setTrunkOpen(open: Boolean): Outcome
    fun setChargePortOpen(open: Boolean): Outcome
    fun setSunroofOpen(open: Boolean): Outcome

    // Climate
    fun setClimateOn(on: Boolean): Outcome
    /** Sets one zone, in °C, rounded to 0.5 and limited to [Climate.TEMP_MIN]..[Climate.TEMP_MAX]. */
    fun setTemperature(zone: Zone, celsius: Float): Outcome
    /** 1..[Climate.FAN_MAX]; also turns climate on. */
    fun setFan(level: Int): Outcome
    fun setAc(on: Boolean): Outcome
    fun setRecirculate(on: Boolean): Outcome
    fun setFrontDefrost(on: Boolean): Outcome
    fun setRearDefrost(on: Boolean): Outcome

    // Seats (driver and front passenger only; rear seats are fixed)
    /** Either value may be null to leave it unchanged; values are limited to the seat's travel. */
    fun setSeat(seat: Zone, position: Float? = null, recline: Float? = null): Outcome
    fun resetSeats(): Outcome

    // Lighting
    /** [rgb] is any colour as 0xRRGGBB (the alpha byte is ignored); null keeps the current colour. */
    fun setMoodLight(on: Boolean, rgb: Int? = null): Outcome
}

enum class Zone { DRIVER, PASSENGER }

enum class Gear { P, R, N, D }

sealed interface Outcome {
    data object Done : Outcome
    data class Refused(val reason: String) : Outcome
}

data class CarState(
    val gear: Gear = Gear.P,
    val speedKmh: Int = 0,
    val body: Body = Body(),
    val climate: Climate = Climate(),
    val seats: Seats = Seats(),
    val mood: MoodLight = MoodLight(),
) {
    val parked: Boolean get() = gear == Gear.P && speedKmh == 0
}

data class Body(
    val locked: Boolean = true,
    val doorsOpen: Boolean = false,
    val frunkOpen: Boolean = false,
    val trunkOpen: Boolean = false,
    val chargePortOpen: Boolean = false,
    val sunroofOpen: Boolean = false,
    /** Bumped on every lock or unlock so the screen can flash the lights. */
    val lockEvents: Int = 0,
)

data class Climate(
    val on: Boolean = true,
    val driverTemp: Float = 20f,
    val passengerTemp: Float = 20f,
    val fan: Int = 2,
    val ac: Boolean = true,
    val recirculate: Boolean = false,
    val frontDefrost: Boolean = false,
    val rearDefrost: Boolean = false,
) {
    companion object {
        const val TEMP_MIN = 15f
        const val TEMP_MAX = 28f
        const val FAN_MAX = 3
    }
}

/**
 * Front seat poses, as the cockpit's seat scene draws them.
 * position: −1 fully back … +1 fully forward. recline: backrest angle in radians, [RECLINE_MIN]..[RECLINE_MAX].
 */
data class Seats(
    val driverPosition: Float = 0f,
    val driverRecline: Float = 0f,
    val passengerPosition: Float = 0f,
    val passengerRecline: Float = 0f,
) {
    fun position(z: Zone) = if (z == Zone.DRIVER) driverPosition else passengerPosition
    fun recline(z: Zone) = if (z == Zone.DRIVER) driverRecline else passengerRecline

    companion object {
        const val POSITION_MIN = -1f
        const val POSITION_MAX = 1f
        const val RECLINE_MIN = -.16f
        const val RECLINE_MAX = .48f
    }
}

data class MoodLight(val on: Boolean = false, val rgb: Int = PRESETS[0]) {
    companion object {
        /** Quick picks shown next to the colour wheel (blue, teal, green, amber, violet, pink). */
        val PRESETS = listOf(0x5AA9FF, 0x3FD6D0, 0x6BD66F, 0xFFB347, 0xA78BFA, 0xFF7AA8)
    }
}
