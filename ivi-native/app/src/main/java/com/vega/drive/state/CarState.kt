package com.vega.drive.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

enum class Gear { P, R, N, D }
enum class Headlights { OFF, PARKING, ON, AUTO }
enum class Airflow { FACE, FEET, FACE_FEET, WINDSHIELD }
enum class Appearance { DARK, LIGHT, AUTO }
enum class DriveMode { COMFORT, STANDARD, SPORT }
enum class Panel { NONE, CONTROLS, CLIMATE, MUSIC, PHONE, NAV, APPS, ENERGY, CALENDAR, CAMERA, WEATHER, MANUAL }
enum class Seat(val label: String) { DRIVER("Driver"), PASSENGER("Passenger"), REAR_LEFT("Rear left"), REAR_RIGHT("Rear right") }

class SeatPosition {
    var slide by mutableFloatStateOf(0.35f)    // 0 = fully back, 1 = fully forward
    var recline by mutableFloatStateOf(0.3f)   // 0 = upright, 1 = reclined
    var height by mutableFloatStateOf(0.4f)
    var headrest by mutableFloatStateOf(0.3f)
    var lumbar by mutableFloatStateOf(0.5f)
}

/** Paint options offered in Controls -> Display. Linear RGB for the 3D material, sRGB for the UI swatch. */
enum class Paint(val label: String, val swatch: Long, val r: Float, val g: Float, val b: Float) {
    PEARL("Pearl white", 0xFFE8EAED, 0.80f, 0.82f, 0.84f),
    MIDNIGHT("Midnight", 0xFF2A2D33, 0.022f, 0.025f, 0.031f),
    SILVER("Quicksilver", 0xFF9AA0A8, 0.32f, 0.35f, 0.39f),
    OCEAN("Ocean blue", 0xFF1F4E8C, 0.014f, 0.075f, 0.26f),
    RED("Ember red", 0xFF9E1B22, 0.34f, 0.012f, 0.016f),
}

/**
 * Everything the cockpit shows, as Compose state. A demo: no vehicle bus, every control changes this object and the
 * simulator. The same object would be fed by the car's Vehicle HAL in a production build.
 */
class CarState {
    // drive + energy
    var gear by mutableStateOf(Gear.P)
    var speedKmh by mutableFloatStateOf(0f)
    var battery by mutableFloatStateOf(78f)        // percent
    var chargeLimit by mutableIntStateOf(90)
    var charging by mutableStateOf(false)
    var odometerKm by mutableFloatStateOf(12_486f)
    var tripKm by mutableFloatStateOf(0f)
    var tripKwh by mutableFloatStateOf(0f)
    val rangeKm: Int get() = (battery * 4.4f).roundToInt()

    // body
    var locked by mutableStateOf(true)
    var frunkOpen by mutableStateOf(false)
    var trunkOpen by mutableStateOf(false)
    var portOpen by mutableStateOf(false)
    var mirrorsFolded by mutableStateOf(false)
    var windowsVented by mutableStateOf(false)
    var childLock by mutableStateOf(true)
    var walkAwayLock by mutableStateOf(true)

    // lights
    var headlights by mutableStateOf(Headlights.AUTO)
    var fogLights by mutableStateOf(false)
    var ambient by mutableStateOf(true)
    var ambientColor by mutableIntStateOf(0)   // index into the ambient palette
    var ambientBrightness by mutableFloatStateOf(0.6f)

    // climate
    var climateOn by mutableStateOf(true)
    var autoClimate by mutableStateOf(true)
    var driverTemp by mutableFloatStateOf(22f)
    var passengerTemp by mutableFloatStateOf(22f)
    var syncTemps by mutableStateOf(true)
    var fan by mutableIntStateOf(4)                // 1..10
    var airflow by mutableStateOf(Airflow.FACE)
    var ac by mutableStateOf(true)
    var recirculate by mutableStateOf(false)
    var frontDefrost by mutableStateOf(false)
    var rearDefrost by mutableStateOf(false)
    val seatHeat = mutableStateListOf(0, 0, 0, 0)       // per Seat.ordinal, 0..3
    val seatVent = mutableStateListOf(0, 0, 0, 0)       // ventilated (cooled) seats, 0..3
    var wheelHeat by mutableStateOf(false)
    var cabinTemp by mutableFloatStateOf(31f)
    var outsideTemp by mutableFloatStateOf(31f)
    var cabinProtection by mutableStateOf(true)

    // seats
    val driverSeat = SeatPosition()
    val passengerSeat = SeatPosition().apply { slide = 0.45f; recline = 0.25f }
    var easyEntry by mutableStateOf(true)

    // driving
    var driveMode by mutableStateOf(DriveMode.STANDARD)
    var steering by mutableStateOf(DriveMode.STANDARD)
    var regenHigh by mutableStateOf(true)
    var hold by mutableStateOf(true)
    var laneKeep by mutableStateOf(true)
    var collisionWarning by mutableStateOf(true)
    var speedWarning by mutableStateOf(true)
    var adaptiveCruise by mutableStateOf(false)
    var guardMode by mutableStateOf(false)
    var dashcam by mutableStateOf(true)

    // display
    var appearance by mutableStateOf(Appearance.DARK)
    var brightness by mutableFloatStateOf(0.8f)
    var clock24h by mutableStateOf(false)
    var paint by mutableStateOf(Paint.PEARL)
    var profile by mutableStateOf("Aarav")

    // audio
    var volume by mutableIntStateOf(6)          // 0..11
    var muted by mutableStateOf(false)

    // ui
    var panel by mutableStateOf(Panel.NONE)
    var toast by mutableStateOf<String?>(null)

    val tires = mutableStateListOf(2.45f, 2.45f, 2.40f, 2.38f)   // bar: FL FR RL RR

    fun open(p: Panel) { panel = if (panel == p) Panel.NONE else p }
    fun say(msg: String) { toast = msg }

    fun changeDriverTemp(t: Float) {
        driverTemp = t.clampTemp(); if (syncTemps) passengerTemp = driverTemp
        climateOn = true
    }
    fun changePassengerTemp(t: Float) { passengerTemp = t.clampTemp(); syncTemps = false; climateOn = true }

    fun toggleFrunk() {
        if (speedKmh > 3f) { say("Stop the car to open the front trunk"); return }
        frunkOpen = !frunkOpen; say(if (frunkOpen) "Front trunk open" else "Front trunk closed")
    }
    fun toggleTrunk() {
        if (speedKmh > 3f) { say("Stop the car to open the trunk"); return }
        trunkOpen = !trunkOpen; say(if (trunkOpen) "Trunk open" else "Trunk closed")
    }
    fun togglePort() { portOpen = !portOpen; if (!portOpen) charging = false; say(if (portOpen) "Charge port open" else "Charge port closed") }
    fun toggleLock() { locked = !locked; say(if (locked) "Car locked" else "Car unlocked") }

    fun startCharging() {
        if (!portOpen) portOpen = true
        if (battery >= chargeLimit) { say("Already at the charge limit"); return }
        charging = true; say("Charging started")
    }

    companion object {
        const val MIN_TEMP = 16f
        const val MAX_TEMP = 30f
        private fun Float.clampTemp() = (this * 2).roundToInt().div(2f).coerceIn(MIN_TEMP, MAX_TEMP)
    }
}
