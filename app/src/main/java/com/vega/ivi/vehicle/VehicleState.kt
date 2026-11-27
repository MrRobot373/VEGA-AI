package com.vega.ivi.vehicle

/** A moving part: [pos] is the actual (simulated) position 0..1, [target] the requested one. */
data class Panel(val pos: Float = 0f, val target: Float = 0f) {
    val moving get() = pos != target
    val isOpen get() = pos > 0.02f
    fun to(t: Float) = copy(target = t.coerceIn(0f, 1f))
}

enum class HeadLights { OFF, AUTO, LOW, HIGH }
enum class WiperMode { OFF, AUTO, INTERMITTENT, LOW, HIGH }
enum class Airflow { FACE, FEET, FACE_FEET, WINDSHIELD }
enum class Gear { P, R, N, D }
enum class HybridMode { AUTO, EV, HYBRID, HOLD, CHARGE, ECO }
enum class FuelSource { PETROL, CNG }

data class Lights(
    val head: HeadLights = HeadLights.AUTO, val drl: Boolean = true, val fogFront: Boolean = false, val fogRear: Boolean = false,
    val left: Boolean = false, val right: Boolean = false, val hazard: Boolean = false, val autoHigh: Boolean = false,
)

data class Wipers(val front: WiperMode = WiperMode.OFF, val rear: Boolean = false)

data class Hvac(
    val power: Boolean = true, val ac: Boolean = true, val auto: Boolean = true, val sync: Boolean = true,
    val recirc: Boolean = false, val defrostFront: Boolean = false, val defrostRear: Boolean = false,
    val tempDriver: Double = 22.0, val tempPassenger: Double = 22.0, val tempRear: Double = 22.0,
    val fan: Int = 3, val airflow: Airflow = Airflow.FACE, val purifier: Boolean = false, val eco: Boolean = false,
    val rearOn: Boolean = false, val cabinTemp: Double = 29.0, val outsideTemp: Double = 31.0,
) {
    companion object { const val MIN_T = 16.0; const val MAX_T = 28.0; const val MAX_FAN = 7 }
}

/** Seat axes are 0..100 (% of travel). Heat/vent 0..3. */
data class Seat(
    val slide: Float = 50f, val height: Float = 40f, val recline: Float = 30f, val tilt: Float = 50f,
    val lumbar: Float = 30f, val headrest: Float = 50f, val heat: Int = 0, val vent: Int = 0,
    val massage: Boolean = false, val folded: Boolean = false,
)

data class Ambient(val on: Boolean = true, val color: String = "#64B6D9", val brightness: Int = 60, val theme: String = "Custom")

data class Energy(
    val socPct: Double = 82.0, val fuelPct: Double = 64.0, val cngPct: Double = 71.0, val cngBar: Double = 142.0,
    val charging: Boolean = false, val chargeLimitPct: Int = 90, val chargeAmps: Int = 16, val plugged: Boolean = false,
    val hybridMode: HybridMode = HybridMode.AUTO, val fuelSource: FuelSource = FuelSource.CNG,
    val adbluePct: Double = 58.0, val dpfSootPct: Double = 23.0, val lvBatteryV: Double = 12.6, val regenLevel: String = "Standard",
)

data class Drive(val gear: Gear = Gear.P, val speedKmh: Double = 0.0, val odometerKm: Double = 12_480.0,
                 val tripAKm: Double = 182.4, val tripBKm: Double = 1_204.9)

data class Modes(
    val sentry: Boolean = false, val dashcam: Boolean = true, val valet: Boolean = false, val camp: Boolean = false,
    val pet: Boolean = false, val carWash: Boolean = false, val privacy: Boolean = false, val guest: Boolean = false,
    val alarm: Boolean = true, val keepClimate: Boolean = false,
)

data class VehicleState(
    /** Physical door positions keyed fl, fr, rl, rr. */
    val doors: Map<String, Panel> = PHYS.associateWith { Panel() },
    val windows: Map<String, Panel> = PHYS.associateWith { Panel() },
    val doorLocks: Map<String, Boolean> = PHYS.associateWith { true },
    val hood: Panel = Panel(), val trunk: Panel = Panel(), val glovebox: Panel = Panel(),
    val fuelFlap: Panel = Panel(), val chargeFlap: Panel = Panel(), val cngFlap: Panel = Panel(),
    val sunroof: Panel = Panel(), val sunshade: Panel = Panel(), val mirrorsFolded: Panel = Panel(),
    val childLock: Boolean = true, val windowLock: Boolean = false, val mirrorHeat: Boolean = false,
    val lights: Lights = Lights(), val wipers: Wipers = Wipers(), val hvac: Hvac = Hvac(),
    val seats: Map<String, Seat> = mapOf("driver" to Seat(), "passenger" to Seat(), "rear_left" to Seat(), "rear_right" to Seat()),
    val steeringHeat: Int = 0, val ambient: Ambient = Ambient(), val energy: Energy = Energy(), val drive: Drive = Drive(),
    val modes: Modes = Modes(), val tpmsBar: Map<String, Double> = mapOf("fl" to 2.4, "fr" to 2.4, "rl" to 2.3, "rr" to 2.4),
    /** Long-tail catalogue signals (simulated on/off/value) keyed by canonical intent stem. */
    val generic: Map<String, String> = emptyMap(),
    val faults: Set<String> = emptySet(),
) {
    val locked get() = doorLocks.values.all { it }
    val parked get() = drive.gear == Gear.P && drive.speedKmh < 0.5
    val anyMotion get() = doors.values.any { it.moving } || windows.values.any { it.moving } || listOf(hood, trunk, glovebox,
        fuelFlap, chargeFlap, cngFlap, sunroof, sunshade, mirrorsFolded).any { it.moving }

    companion object { val PHYS = listOf("fl", "fr", "rl", "rr") }
}
