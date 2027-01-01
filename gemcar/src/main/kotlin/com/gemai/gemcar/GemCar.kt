package com.gemai.gemcar

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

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
    /** One-off things worth a chime or a spoken note (lock, charge started, a warning, a refusal). */
    val events: SharedFlow<CarEvent>

    /**
     * The driver is talking to the assistant ([on]) or has finished: a car with a real blower should drop its fan a step
     * or two meanwhile (fan noise costs far more understanding than road noise). The simulated car has nothing to quieten.
     */
    fun hush(on: Boolean) {}

    // Body
    fun setLocked(locked: Boolean): Outcome
    /** Opens or closes all four doors. */
    fun setDoorsOpen(open: Boolean): Outcome
    /** Opens or closes one door; [door] uses the same four places as the windows. */
    fun setDoorOpen(door: WindowPos, open: Boolean): Outcome
    fun setFrunkOpen(open: Boolean): Outcome
    fun setTrunkOpen(open: Boolean): Outcome
    fun setChargePortOpen(open: Boolean): Outcome
    fun setSunroofOpen(open: Boolean): Outcome
    /** The bonnet, where the car can release it by itself. */
    fun setBonnetOpen(open: Boolean): Outcome = Outcome.Refused("This car's bonnet has its own lever")
    fun setFuelFlapOpen(open: Boolean): Outcome = Outcome.Refused("This car's fuel flap opens by hand")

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
    /** 0 (lowest) .. 1 (highest). */
    fun setSeatHeight(seat: Zone, height: Float): Outcome = Outcome.Refused("This car has no seat height adjustment")
    fun resetSeats(): Outcome

    // Lighting
    /** [rgb] is any colour as 0xRRGGBB (the alpha byte is ignored); null keeps the current colour. */
    fun setMoodLight(on: Boolean, rgb: Int? = null): Outcome
    /** Several colours: [doors] is the colour of the doors when it differs from the dashboard's [rgb]; [flow]: the colours change slowly by themselves. */
    fun setMoodColours(rgb: Int, doors: Int?, flow: Boolean = false): Outcome = setMoodLight(true, rgb)
    fun setHazard(on: Boolean): Outcome
    /** The turn signals of one side; [Turn.OFF] ends them. */
    fun setTurn(turn: Turn): Outcome = Outcome.Refused("This car's turn signals stay on their lever")
    fun setHeadlights(mode: HeadlightMode): Outcome
    fun setHighBeam(on: Boolean): Outcome

    // Windows and wipers
    /** [open] is 0 (closed) .. 1 (fully open). [which] null moves all four. */
    fun setWindow(which: WindowPos?, open: Float): Outcome
    fun setWipers(mode: WiperMode): Outcome
    /** One squirt of washer fluid with a wipe. */
    fun washWindshield(): Outcome
    /** One wipe without washer fluid. */
    fun wipeOnce(): Outcome
    /** Rear doors can only be opened from outside and rear windows are locked from the rear. */
    fun setChildLock(on: Boolean): Outcome

    // Charging
    fun setChargeLimit(percent: Int): Outcome
    /** Starts or stops charging; needs the port open and a cable plugged in. */
    fun setCharging(on: Boolean): Outcome
    /** Charging starts by itself at this minute of the day (0..1439) once the cable is in; null: as soon as it is. */
    fun setChargeStart(minute: Int?): Outcome = Outcome.Refused("This car has no charging timer")
    /** The car is ready to go at this minute of the day: cabin and battery at temperature. */
    fun setDeparture(minute: Int?): Outcome = Outcome.Refused("This car has no departure timer")
    /** The most the car draws from a wall box, in ampere, [Energy.AMPS_MIN]..[Energy.AMPS_MAX]. */
    fun setChargeAmps(amps: Int): Outcome = Outcome.Refused("This car's charging current can't be set")
    /** Brings the battery to the temperature at which it charges fastest. */
    fun setBatteryWarming(on: Boolean): Outcome = Outcome.Refused("This car can't warm its battery by hand")
    /** Mains power out of the car, for a laptop or a lamp. */
    fun setPowerOut(on: Boolean): Outcome = Outcome.Refused("This car has no power outlet")
    /** How strongly the car slows and recovers energy when the foot leaves the pedal: 1 low, 2 normal, 3 one pedal. */
    fun setRegen(level: Int): Outcome = Outcome.Refused("This car's energy recovery can't be set")
    fun setCableLocked(locked: Boolean): Outcome = Outcome.Refused("This car's cable lock can't be moved from here")

    // Comfort
    fun setSeatHeat(seat: Zone, level: Int): Outcome
    fun setSeatVentilation(seat: Zone, level: Int): Outcome
    fun setSteeringHeat(on: Boolean): Outcome
    /** Rear seats: 0 left, 1 middle, 2 right. */
    fun setRearSeatHeat(index: Int, level: Int): Outcome
    /** Stores the driver's seat pose in slot 0..2. */
    fun saveSeatMemory(slot: Int): Outcome
    fun recallSeatMemory(slot: Int): Outcome
    fun setEasyEntry(on: Boolean): Outcome
    fun setClimateAuto(on: Boolean): Outcome
    fun setMaxAc(on: Boolean): Outcome
    fun setAirflow(face: Boolean, feet: Boolean, windshield: Boolean): Outcome
    fun setTempSync(on: Boolean): Outcome
}

enum class HeadlightMode { OFF, PARKING, AUTO, ON }
enum class Turn { OFF, LEFT, RIGHT }
enum class WiperMode { OFF, AUTO, LOW, HIGH }
/** The four corners of the cabin, for windows and doors (front left is the driver's side). */
enum class WindowPos { FRONT_LEFT, FRONT_RIGHT, REAR_LEFT, REAR_RIGHT }

enum class CarEvent { LOCKED, UNLOCKED, CHARGE_STARTED, CHARGE_DONE, WARNING, REFUSED, PLUGGED, UNPLUGGED, PREPARING }

data class Windows(val fl: Float = 0f, val fr: Float = 0f, val rl: Float = 0f, val rr: Float = 0f) {
    fun of(p: WindowPos) = when (p) { WindowPos.FRONT_LEFT -> fl; WindowPos.FRONT_RIGHT -> fr; WindowPos.REAR_LEFT -> rl; WindowPos.REAR_RIGHT -> rr }
    fun with(p: WindowPos, v: Float) = when (p) { WindowPos.FRONT_LEFT -> copy(fl = v); WindowPos.FRONT_RIGHT -> copy(fr = v); WindowPos.REAR_LEFT -> copy(rl = v); WindowPos.REAR_RIGHT -> copy(rr = v) }
    val anyOpen get() = fl > 0f || fr > 0f || rl > 0f || rr > 0f
}

data class Lights(val hazard: Boolean = false, val headlights: HeadlightMode = HeadlightMode.AUTO, val highBeam: Boolean = false, val turn: Turn = Turn.OFF)

/** What the car's sensors see outside and on the glass. */
data class Weather(
    /** 0 dry .. 3 pouring. */
    val rain: Int = 0,
    /** How misted the windscreen and the rear window are, 0 (clear) .. 1. */
    val fogFront: Float = 0f, val fogRear: Float = 0f,
) {
    companion object { const val RAIN_MAX = 3; /** From here on the driver can't see well any more. */ const val FOGGED = .35f }
}

/** Since the car was last left: how far, how long, and how long without a break. */
data class Trip(val metres: Float = 0f, val seconds: Float = 0f, val sinceBreak: Float = 0f, val topKmh: Int = 0) {
    val km get() = metres / 1000f
    val averageKmh: Int get() = if (seconds < 30f) 0 else (metres / seconds * 3.6f).roundToInt()
    companion object { /** Standing this long is a break. */ const val BREAK = 600f; /** The car was locked and left: the next drive is a new trip. */ const val BREAK_TAKEN = -1f }
}

/** Who a car with a cabin sensor finds in the back when everyone else has left. */
enum class Rider { NONE, CHILD, PET }

data class Wipers(val mode: WiperMode = WiperMode.OFF, val washEvents: Int = 0, val wipeEvents: Int = 0, val fluidPct: Int = 80)

data class Energy(
    val batteryPct: Float = 100f,
    val plugged: Boolean = false,
    val charging: Boolean = false,
    val chargeLimit: Int = 90,
    /** kW going into the battery while charging. */
    val chargeKw: Float = 0f,
    /** Range on a full battery (or, for a fuel car, a full tank: [batteryPct] is then the fuel level). */
    val fullRangeKm: Int = 440,
    /** The car burns fuel: [batteryPct] is how full its tank is. */
    val fuel: Boolean = false,
    /** The usable battery, and the most it takes from a wall box and from a fast charger. */
    val kwh: Float = 75f, val acKw: Float = AC_KW, val dcKw: Float = 150f,
    /** The cable comes from a fast charger. */
    val fast: Boolean = false,
    val amps: Int = AMPS_MAX,
    val batteryTemp: Float = 28f,
    /** Minutes of the day; see [GemCar.setChargeStart] and [GemCar.setDeparture]. */
    val startAt: Int? = null, val readyAt: Int? = null,
    val warming: Boolean = false,
    val powerOut: Boolean = false,
    /** What is being drawn from the outlet, in kW. */
    val outKw: Float = 0f,
    val regen: Int = 2,
    val cableLocked: Boolean = true,
) {
    /** What flows into the battery at [pct]: a fast charger slows down as it fills, and in the cold. */
    fun powerAt(pct: Float): Float = if (!fast) minOf(acKw, AC_KW_PER_AMP * amps) else {
        val full = when { pct < 40f -> 1f; pct < 80f -> 1f - (pct - 40f) / 40f * .7f; else -> .3f - (pct - 80f) / 20f * .22f }
        dcKw * full * ((batteryTemp + 12f) / 32f).coerceIn(.35f, 1f)
    }
    /** How long it takes to [limit], in minutes; 0 when it is there. */
    fun minutesTo(limit: Int = chargeLimit): Int { var m = 0f; var p = batteryPct; while (p < limit) { val s = minOf(1f, limit - p); m += s / 100f * kwh / powerAt(p) * 60f; p += s }; return Math.round(m) }
    /** What is in the battery now. */
    val kwhNow: Float get() = kwh * batteryPct / 100f
    /** Estimated range at a typical mixed-driving consumption. */
    val rangeKm: Int get() = (batteryPct * fullRangeKm / 100f).toInt()
    val kmPerPct: Float get() = fullRangeKm / 100f
    companion object { const val AC_KW = 11f; const val KM_PER_PCT = 4.4f; const val AMPS_MIN = 6; const val AMPS_MAX = 16
        /** Three phases at 230 V. */ const val AC_KW_PER_AMP = .6875f
        /** The day's minute as people say it: "6:30 AM". */
        fun clock(minute: Int): String { val h = minute / 60 % 24; return "${(h + 11) % 12 + 1}:${(minute % 60).toString().padStart(2, '0')} ${if (h < 12) "AM" else "PM"}" } }
}

/** Tyre pressures in bar. */
data class Tyres(val fl: Float = 2.97f, val fr: Float = 3.03f, val rl: Float = 3.03f, val rr: Float = 3.03f) {
    val lowest get() = minOf(fl, fr, rl, rr)
    val low get() = lowest < LOW_BAR
    companion object { const val LOW_BAR = 2.4f }
}

data class Comfort(
    val heatDriver: Int = 0, val heatPassenger: Int = 0,
    val ventDriver: Int = 0, val ventPassenger: Int = 0,
    val steeringHeat: Boolean = false,
    val easyEntry: Boolean = true,
    /** Three driver-seat memories as (position, recline); null when empty. */
    val memory: List<Pair<Float, Float>?> = listOf(null, null, null),
    val auto: Boolean = false,
    val maxAc: Boolean = false,
    val airFace: Boolean = true, val airFeet: Boolean = false, val airWindshield: Boolean = false,
    val tempSync: Boolean = false,
    val driverBelted: Boolean = true, val passengerBelted: Boolean = true,
    val heatRear: List<Int> = listOf(0, 0, 0),
    val rearBelted: List<Boolean> = listOf(true, true, true),
    /** Who is sitting where: driver, passenger, rear left, middle, right (set by the presenter or sensors). */
    val occupied: List<Boolean> = listOf(true, false, false, false, false),
    /** A child or an animal in the back, as the cabin sensor sees it. */
    val rider: Rider = Rider.NONE,
) {
    /** Belt state in seat order driver, passenger, rear L/M/R. */
    val belted: List<Boolean> get() = listOf(driverBelted, passengerBelted) + rearBelted
    val unbeltedOccupants: Boolean get() = occupied.indices.any { occupied[it] && !belted[it] }
    fun heat(z: Zone) = if (z == Zone.DRIVER) heatDriver else heatPassenger
    fun vent(z: Zone) = if (z == Zone.DRIVER) ventDriver else ventPassenger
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
    val windows: Windows = Windows(),
    val wipers: Wipers = Wipers(),
    val lights: Lights = Lights(),
    val childLock: Boolean = false,
    val energy: Energy = Energy(),
    val tyres: Tyres = Tyres(),
    val comfort: Comfort = Comfort(),
    val weather: Weather = Weather(),
    val trip: Trip = Trip(),
    val outsideTemp: Float = 17f,
    val cabinTemp: Float = 20f,
) {
    val parked: Boolean get() = gear == Gear.P && speedKmh == 0

    /** Things the driver should know about, most urgent first. */
    val warnings: List<String> get() = buildList {
        if (!parked && (body.doorsOpen)) add("Door open")
        if (!parked && (body.frunkOpen || body.trunkOpen)) add("Trunk open")
        if (!parked && body.bonnetOpen) add("Bonnet open")
        if (!parked && comfort.unbeltedOccupants) add("Fasten seat belt")
        val low = if (energy.fuel) "Fuel" else "Battery"
        if (energy.batteryPct <= 10f) add("$low very low") else if (energy.batteryPct <= 20f) add("$low low")
        if (tyres.low) add("Low tyre pressure")
        if (wipers.fluidPct <= 10) add("Washer fluid low")
    }
}

data class Body(
    val locked: Boolean = true,
    /** The doors standing open, each one on its own. */
    val openDoors: Set<WindowPos> = emptySet(),
    val frunkOpen: Boolean = false,
    val trunkOpen: Boolean = false,
    val chargePortOpen: Boolean = false,
    val sunroofOpen: Boolean = false,
    val bonnetOpen: Boolean = false,
    val fuelFlapOpen: Boolean = false,
    /** Bumped on every lock or unlock so the screen can flash the lights. */
    val lockEvents: Int = 0,
) {
    /** At least one door is open. */
    val doorsOpen: Boolean get() = openDoors.isNotEmpty()
    fun doorOpen(door: WindowPos): Boolean = door in openDoors
}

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
    /** Cushion height, 0 (lowest) .. 1 (highest). */
    val driverHeight: Float = HEIGHT_START,
    val passengerHeight: Float = HEIGHT_START,
) {
    fun height(z: Zone) = if (z == Zone.DRIVER) driverHeight else passengerHeight
    fun position(z: Zone) = if (z == Zone.DRIVER) driverPosition else passengerPosition
    fun recline(z: Zone) = if (z == Zone.DRIVER) driverRecline else passengerRecline

    companion object {
        const val POSITION_MIN = -1f
        const val POSITION_MAX = 1f
        const val RECLINE_MIN = -.16f
        const val RECLINE_MAX = .48f
        const val HEIGHT_START = .3f
    }
}

data class MoodLight(
    val on: Boolean = false,
    /** The dashboard's colour, and the doors' too unless [doors] says otherwise. */
    val rgb: Int = PRESETS[0],
    val doors: Int? = null,
    /** The colours wander slowly through the whole circle. */
    val flow: Boolean = false,
) {
    companion object {
        /** Quick picks shown next to the colour wheel (blue, teal, green, amber, violet, pink). */
        val PRESETS = listOf(0x5AA9FF, 0x3FD6D0, 0x6BD66F, 0xFFB347, 0xA78BFA, 0xFF7AA8)
    }
}
