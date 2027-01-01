package com.gemai.gemcar

/** One message on the car's bus: an 11-bit number and eight bytes. Byte 7 counts 0..15, byte 8 is the sum of the others. */
class CanFrame(val id: Int, val data: IntArray) {
    val counter get() = data[6]
    val ok get() = data.size == 8 && data[7] == (0..6).sumOf { data[it] } and 255
    /** "2A0#0146000000000350", the way CAN tools write it. */
    override fun toString() = "%03X#".format(id) + data.joinToString("") { "%02X".format(it) }
    override fun equals(other: Any?) = other is CanFrame && id == other.id && data.contentEquals(other.data)
    override fun hashCode() = id * 31 + data.contentHashCode()

    companion object {
        fun of(id: Int, payload: IntArray, counter: Int): CanFrame {
            val d = IntArray(8); for (i in 0 until minOf(6, payload.size)) d[i] = payload[i] and 255
            d[6] = counter and 15; d[7] = (0..6).sumOf { d[it] } and 255
            return CanFrame(id, d)
        }
        fun parse(text: String): CanFrame? {
            val m = Regex("^([0-9A-Fa-f]{3})#([0-9A-Fa-f]{16})$").matchEntire(text.trim()) ?: return null
            return CanFrame(m.groupValues[1].toInt(16), IntArray(8) { m.groupValues[2].substring(it * 2, it * 2 + 2).toInt(16) })
        }
    }
}

/** What travels on the bus: the car, and the switches the screens keep next to it ([CanMap.SWITCHES] that are on). */
data class BusCar(val car: CarState = CarState(), val on: Set<String> = emptySet())

/**
 * How this car's controls look on the bus. The screen sends a control's message when it should change (its number as
 * listed), and the car reports the same layout back [REPORT] higher, once a second and at every change. The numbers are
 * our own samples until the car maker gives theirs: they are written only here, and [dbc] makes the list for CAN tools.
 */
object CanMap {
    /** One value inside a message: [at] is its byte, [bits] and [bit] for flags that share one. */
    class Signal(val name: String, val at: Int, val unit: String = "", val scale: Float = 1f, val offset: Float = 0f, val max: Int = 255, val bit: Int = -1, val words: List<String> = emptyList(), val get: (BusCar) -> Float, val set: (BusCar, Float) -> BusCar) {
        /** "Driver window", for people. */
        val label: String = WHO.matchEntire(name)?.let { (it.groupValues[2] + " " + (THING[it.groupValues[1]] ?: it.groupValues[1])).replace(BUMP, " ") }?.lowercase()?.replaceFirstChar { it.uppercase() } ?: LABELS[name] ?: name
    }
    /** [fromCar]: only the car says this (how it drives); the screen never asks for it. */
    class Message(val id: Int, val name: String, val signals: List<Signal>, val fromCar: Boolean = false)

    const val REPORT = 0x400
    /**
     * "I am here", once a second from both sides. The car sets bit 0 of its first byte when it doesn't know its state yet.
     * The screen sets bit 1 when its driver sits on the left, and its second byte is another number after every start, so
     * the car notices that a different screen has taken over; the car's second byte repeats that number. The screen's third
     * byte is the car it shows, a number from [CARS].
     */
    const val ALIVE = 0x100
    /** The GMS cars by their number on the bus. New ones go to the end. "b": the electric car with the body of the SE PET, as Gem IVI shows it. */
    val CARS = listOf("gms-se-pet", "gms-se-ev", "gms-gt-pet", "gms-ht-pet", "gms-sv-ev", "gms-sv-hev", "gms-se-ev-b")
    /** Switches the screens keep next to the car (settings by these names). */
    val SWITCHES = setOf("frontFog", "rearFog", "foldMirrors", "windowLock", "glovebox", "domeLights")
    private val WHO = Regex("(Window|Door|Temp|Heat|Cool|Slide|Backrest|Height|Seated|Belt)(Driver|Passenger|RearLeft|RearRight|RearMiddle)"); private val BUMP = Regex("(?<=[a-z])(?=[A-Z])")
    private val THING = mapOf("Temp" to "temperature", "Heat" to "seat heat", "Cool" to "seat cooling", "Slide" to "seat position", "Height" to "seat height", "Seated" to "seat", "Belt" to "belt")
    private val LABELS = mapOf("MoodTwo" to "Second mood colour", "MoodFlow" to "Flowing mood colours", "MoodDoorsRed" to "Door light red", "MoodDoorsGreen" to "Door light green", "MoodDoorsBlue" to "Door light blue",
        "Locked" to "Car", "CableLocked" to "Charging cable", "BatteryWarming" to "Battery warming", "PowerOut" to "Power outlet", "ChargeStart" to "Charging starts", "ReadyAt" to "Ready to leave", "ChargeCurrent" to "Charging current", "Regen" to "Energy recovery", "PluggedIn" to "Charger", "ChargePower" to "Charging power", "BatteryTemp" to "Battery temperature", "OutletPower" to "Power given away", "ChildLock" to "Child lock", "ClimateOn" to "Climate", "AC" to "A/C", "Recirculate" to "Recirculation", "Auto" to "Auto climate", "MaxAC" to "Max A/C", "DefrostFront" to "Front defrost", "DefrostRear" to "Rear defrost",
        "AirFace" to "Air to the face", "AirFeet" to "Air to the feet", "AirWindscreen" to "Air to the windscreen", "HeatWheel" to "Steering wheel heat", "HighBeam" to "High beam", "Hazard" to "Hazard lights", "FogFront" to "Front fog lights", "FogRear" to "Rear fog light",
        "MirrorsFolded" to "Mirrors", "WindowLock" to "Rear window switches locked", "DomeLight" to "Cabin light", "Frunk" to "Front boot", "ChargePort" to "Charge port", "HeatRearMiddle" to "Rear middle seat heat", "TurnSignal" to "Turn signals", "FuelFlap" to "Fuel flap", "TripKm" to "This trip", "TripTime" to "Driving time", "SinceBreak" to "Since the last break", "TopSpeed" to "Top speed", "Rider" to "Left in the back",
        "MistFront" to "Mist on the windscreen", "MistRear" to "Mist on the rear window", "TyreFrontLeft" to "Front left tyre", "TyreFrontRight" to "Front right tyre", "TyreRearLeft" to "Rear left tyre", "TyreRearRight" to "Rear right tyre", "ChargeLimit" to "Charge limit", "Fuel" to "Fuel or battery", "MoodOn" to "Mood light", "MoodRed" to "Red", "MoodGreen" to "Green", "MoodBlue" to "Blue", "WiperMode" to "Wipers", "Washes" to "Screen washes", "Wipes" to "Single wipes")
    private fun b(v: Boolean) = if (v) 1f else 0f
    private fun value(name: String, at: Int, unit: String = "", scale: Float = 1f, offset: Float = 0f, max: Int = 255, words: List<String> = emptyList(), get: (CarState) -> Float, set: (CarState, Float) -> CarState) = Signal(name, at, unit, scale, offset, max, words = words, get = { get(it.car) }, set = { s, v -> s.copy(car = set(s.car, v)) })
    /** A time of the day in steps of ten minutes; 255: none. */
    private fun clock(name: String, at: Int, get: (CarState) -> Int?, set: (CarState, Int?) -> CarState) = value(name, at, OF_DAY, 10f, get = { (get(it) ?: NEVER).toFloat() }, set = { s, v -> v.toInt().let { x -> val had = get(s); if (x >= 1440) set(s, null) else if (had != null && Math.round(had / 10f) == x / 10) s else set(s, x) } })
    private const val OF_DAY = "min of day"; private const val NEVER = 2550
    private val ON = listOf("off", "on"); private val OPEN = listOf("closed", "open"); private val LOCKED = listOf("unlocked", "locked")
    private fun flag(name: String, at: Int, bit: Int, get: (CarState) -> Boolean, words: List<String>, set: (CarState, Boolean) -> CarState) = Signal(name, at, bit = bit, max = 1, words = words, get = { b(get(it.car)) }, set = { s, v -> s.copy(car = set(s.car, v > 0f)) })
    private fun flag(name: String, at: Int, bit: Int, get: (CarState) -> Boolean, set: (CarState, Boolean) -> CarState) = flag(name, at, bit, get, ON, set)
    private fun switch(name: String, at: Int, bit: Int, id: String, words: List<String> = ON) = Signal(name, at, bit = bit, max = 1, words = words, get = { b(id in it.on) }, set = { s, v -> s.copy(on = if (v > 0f) s.on + id else s.on - id) })
    private fun air(s: CarState, f: (Weather) -> Weather) = s.copy(weather = f(s.weather)); private fun trip(s: CarState, f: (Trip) -> Trip) = s.copy(trip = f(s.trip)); private fun tyres(s: CarState, f: (Tyres) -> Tyres) = s.copy(tyres = f(s.tyres))
    private fun List<Boolean>.with(i: Int, v: Boolean) = toMutableList().also { it[i] = v }
    private val SEATS = listOf("Driver", "Passenger", "RearLeft", "RearMiddle", "RearRight")
    private fun belt(s: CarState, i: Int, v: Boolean) = s.comfort.let { c -> s.copy(comfort = when (i) { 0 -> c.copy(driverBelted = v); 1 -> c.copy(passengerBelted = v); else -> c.copy(rearBelted = c.rearBelted.with(i - 2, v)) }) }
    private fun door(s: CarState, p: WindowPos, open: Boolean) = s.copy(body = s.body.copy(openDoors = if (open) s.body.openDoors + p else s.body.openDoors - p))
    private val NAMES = mapOf(WindowPos.FRONT_LEFT to "Driver", WindowPos.FRONT_RIGHT to "Passenger", WindowPos.REAR_LEFT to "RearLeft", WindowPos.REAR_RIGHT to "RearRight")

    /** Only counts while MoodTwo is set: without it the doors have the dashboard's colour, and nothing is changed here. */
    private fun doorColour(name: String, at: Int, shift: Int) = value(name, at, get = { ((it.mood.doors ?: 0) shr shift and 255).toFloat() },
        set = { s, v -> s.mood.doors?.let { d -> s.copy(mood = s.mood.copy(doors = d and (255 shl shift).inv() or (v.toInt() shl shift))) } ?: s })

    val messages = listOf(
        Message(0x2A0, "Windows", WindowPos.entries.map { p -> value("Window${NAMES[p]}", p.ordinal, "%", get = { it.windows.of(p) * 100 }, max = 100, set = { s, v -> s.copy(windows = s.windows.with(p, v / 100)) }) }),
        Message(0x2B0, "Doors", WindowPos.entries.map { p -> flag("Door${NAMES[p]}", 0, p.ordinal, { it.body.doorOpen(p) }, OPEN, { s, v -> door(s, p, v) }) }),
        Message(0x2B4, "Lock", listOf(flag("Locked", 0, 0, { it.body.locked }, LOCKED, { s, v -> s.copy(body = s.body.copy(locked = v)) }), flag("ChildLock", 0, 1, { it.childLock }, { s, v -> s.copy(childLock = v) }), switch("WindowLock", 0, 2, "windowLock"))),
        Message(0x2C0, "Openings", listOf(flag("Boot", 0, 0, { it.body.trunkOpen }, OPEN, { s, v -> s.copy(body = s.body.copy(trunkOpen = v)) }), flag("Sunroof", 0, 1, { it.body.sunroofOpen }, OPEN, { s, v -> s.copy(body = s.body.copy(sunroofOpen = v)) }),
            flag("Frunk", 0, 2, { it.body.frunkOpen }, OPEN, { s, v -> s.copy(body = s.body.copy(frunkOpen = v)) }), flag("ChargePort", 0, 3, { it.body.chargePortOpen }, OPEN, { s, v -> s.copy(body = s.body.copy(chargePortOpen = v)) }), switch("Glovebox", 0, 4, "glovebox", OPEN),
            flag("Bonnet", 0, 5, { it.body.bonnetOpen }, OPEN, { s, v -> s.copy(body = s.body.copy(bonnetOpen = v)) }), flag("FuelFlap", 0, 6, { it.body.fuelFlapOpen }, OPEN, { s, v -> s.copy(body = s.body.copy(fuelFlapOpen = v)) }))),
        Message(0x2E0, "Charging", listOf(
            value("ChargeLimit", 0, "%", max = 100, get = { it.energy.chargeLimit.toFloat() }, set = { s, v -> s.copy(energy = s.energy.copy(chargeLimit = v.toInt())) }),
            flag("Charging", 1, 0, { it.energy.charging }, { s, v -> if (v == s.energy.charging) s else s.copy(energy = s.energy.copy(charging = v, chargeKw = if (v) s.energy.powerAt(s.energy.batteryPct) else 0f)) }),
            flag("CableLocked", 1, 1, { it.energy.cableLocked }, LOCKED, { s, v -> s.copy(energy = s.energy.copy(cableLocked = v)) }),
            flag("BatteryWarming", 1, 2, { it.energy.warming }, { s, v -> s.copy(energy = s.energy.copy(warming = v)) }), flag("PowerOut", 1, 3, { it.energy.powerOut }, { s, v -> s.copy(energy = s.energy.copy(powerOut = v)) }),
            clock("ChargeStart", 2, { it.energy.startAt }, { s, v -> s.copy(energy = s.energy.copy(startAt = v)) }), clock("ReadyAt", 3, { it.energy.readyAt }, { s, v -> s.copy(energy = s.energy.copy(readyAt = v)) }),
            value("ChargeCurrent", 4, "A", max = 32, get = { it.energy.amps.toFloat() }, set = { s, v -> s.copy(energy = s.energy.copy(amps = v.toInt().coerceIn(Energy.AMPS_MIN, Energy.AMPS_MAX))) }),
            value("Regen", 5, max = 3, words = listOf("off", "low", "normal", "one pedal"), get = { it.energy.regen.toFloat() }, set = { s, v -> s.copy(energy = s.energy.copy(regen = v.toInt().coerceIn(1, 3))) }))),
        Message(0x310, "Climate", listOf(
            value("TempDriver", 0, "C", .5f, get = { it.climate.driverTemp }, set = { s, v -> s.copy(climate = s.climate.copy(driverTemp = v)) }),
            value("TempPassenger", 1, "C", .5f, get = { it.climate.passengerTemp }, set = { s, v -> s.copy(climate = s.climate.copy(passengerTemp = v)) }),
            value("Fan", 2, max = Climate.FAN_MAX, get = { it.climate.fan.toFloat() }, set = { s, v -> s.copy(climate = s.climate.copy(fan = v.toInt())) }),
            flag("ClimateOn", 3, 0, { it.climate.on }, { s, v -> s.copy(climate = s.climate.copy(on = v)) }), flag("AC", 3, 1, { it.climate.ac }, { s, v -> s.copy(climate = s.climate.copy(ac = v)) }),
            flag("Recirculate", 3, 2, { it.climate.recirculate }, { s, v -> s.copy(climate = s.climate.copy(recirculate = v)) }), flag("Auto", 3, 3, { it.comfort.auto }, { s, v -> s.copy(comfort = s.comfort.copy(auto = v)) }),
            flag("DefrostFront", 3, 4, { it.climate.frontDefrost }, { s, v -> s.copy(climate = s.climate.copy(frontDefrost = v)) }), flag("DefrostRear", 3, 5, { it.climate.rearDefrost }, { s, v -> s.copy(climate = s.climate.copy(rearDefrost = v)) }),
            flag("MaxAC", 3, 6, { it.comfort.maxAc }, { s, v -> s.copy(comfort = s.comfort.copy(maxAc = v)) }),
            flag("AirFace", 4, 0, { it.comfort.airFace }, { s, v -> s.copy(comfort = s.comfort.copy(airFace = v)) }), flag("AirFeet", 4, 1, { it.comfort.airFeet }, { s, v -> s.copy(comfort = s.comfort.copy(airFeet = v)) }),
            flag("AirWindscreen", 4, 2, { it.comfort.airWindshield }, { s, v -> s.copy(comfort = s.comfort.copy(airWindshield = v)) }))),
        Message(0x350, "Seats", listOf(
            value("HeatDriver", 0, max = 3, get = { it.comfort.heatDriver.toFloat() }, set = { s, v -> s.copy(comfort = s.comfort.copy(heatDriver = v.toInt())) }),
            value("HeatPassenger", 1, max = 3, get = { it.comfort.heatPassenger.toFloat() }, set = { s, v -> s.copy(comfort = s.comfort.copy(heatPassenger = v.toInt())) }),
            value("CoolDriver", 2, max = 3, get = { it.comfort.ventDriver.toFloat() }, set = { s, v -> s.copy(comfort = s.comfort.copy(ventDriver = v.toInt())) }),
            value("CoolPassenger", 3, max = 3, get = { it.comfort.ventPassenger.toFloat() }, set = { s, v -> s.copy(comfort = s.comfort.copy(ventPassenger = v.toInt())) }),
            flag("HeatWheel", 4, 0, { it.comfort.steeringHeat }, { s, v -> s.copy(comfort = s.comfort.copy(steeringHeat = v)) }))),
        Message(0x358, "RearSeats", listOf("HeatRearLeft", "HeatRearMiddle", "HeatRearRight").mapIndexed { i, n -> value(n, i, max = 3, get = { it.comfort.heatRear[i].toFloat() }, set = { s, v -> s.copy(comfort = s.comfort.copy(heatRear = s.comfort.heatRear.toMutableList().also { it[i] = v.toInt() })) }) }),
        Message(0x354, "SeatPosition", listOf(
            value("SlideDriver", 0, "%", get = { (it.seats.driverPosition + 1) * 50 }, max = 100, set = { s, v -> s.copy(seats = s.seats.copy(driverPosition = v / 50 - 1)) }),
            value("SlidePassenger", 1, "%", get = { (it.seats.passengerPosition + 1) * 50 }, max = 100, set = { s, v -> s.copy(seats = s.seats.copy(passengerPosition = v / 50 - 1)) }),
            value("BackrestDriver", 2, "deg", get = { Math.toDegrees(it.seats.driverRecline.toDouble()).toFloat() }, offset = -40f, set = { s, v -> s.copy(seats = s.seats.copy(driverRecline = Math.toRadians(v.toDouble()).toFloat())) }),
            value("BackrestPassenger", 3, "deg", get = { Math.toDegrees(it.seats.passengerRecline.toDouble()).toFloat() }, offset = -40f, set = { s, v -> s.copy(seats = s.seats.copy(passengerRecline = Math.toRadians(v.toDouble()).toFloat())) }),
            value("HeightDriver", 4, "%", max = 100, get = { it.seats.driverHeight * 100 }, set = { s, v -> s.copy(seats = s.seats.copy(driverHeight = v / 100)) }),
            value("HeightPassenger", 5, "%", max = 100, get = { it.seats.passengerHeight * 100 }, set = { s, v -> s.copy(seats = s.seats.copy(passengerHeight = v / 100)) }))),
        Message(0x220, "Lights", listOf(
            value("Headlights", 0, max = 3, words = listOf("off", "parking", "auto", "on"), get = { it.lights.headlights.ordinal.toFloat() }, set = { s, v -> s.copy(lights = s.lights.copy(headlights = HeadlightMode.entries[v.toInt().coerceIn(0, 3)])) }),
            flag("HighBeam", 1, 0, { it.lights.highBeam }, { s, v -> s.copy(lights = s.lights.copy(highBeam = v)) }), flag("Hazard", 1, 1, { it.lights.hazard }, { s, v -> s.copy(lights = s.lights.copy(hazard = v)) }),
            switch("FogFront", 1, 2, "frontFog"), switch("FogRear", 1, 3, "rearFog"), switch("DomeLight", 1, 4, "domeLights"),
            value("TurnSignal", 2, max = 2, words = Turn.entries.map { it.name.lowercase() }, get = { it.lights.turn.ordinal.toFloat() }, set = { s, v -> s.copy(lights = s.lights.copy(turn = Turn.entries[v.toInt().coerceIn(0, 2)])) }))),
        Message(0x2D0, "Mirrors", listOf(switch("MirrorsFolded", 0, 0, "foldMirrors", listOf("unfolded", "folded")))),
        Message(0x230, "MoodLight", listOf(
            flag("MoodOn", 0, 0, { it.mood.on }, { s, v -> s.copy(mood = s.mood.copy(on = v)) }),
            value("MoodRed", 1, get = { (it.mood.rgb shr 16 and 255).toFloat() }, set = { s, v -> s.copy(mood = s.mood.copy(rgb = s.mood.rgb and 0x00FFFF or (v.toInt() shl 16))) }),
            value("MoodGreen", 2, get = { (it.mood.rgb shr 8 and 255).toFloat() }, set = { s, v -> s.copy(mood = s.mood.copy(rgb = s.mood.rgb and 0xFF00FF or (v.toInt() shl 8))) }),
            value("MoodBlue", 3, get = { (it.mood.rgb and 255).toFloat() }, set = { s, v -> s.copy(mood = s.mood.copy(rgb = s.mood.rgb and 0xFFFF00 or v.toInt())) }),
            // Another colour for the doors, and colours that wander by themselves.
            flag("MoodTwo", 0, 1, { it.mood.doors != null }, { s, v -> s.copy(mood = s.mood.copy(doors = if (v) s.mood.doors ?: s.mood.rgb else null)) }),
            flag("MoodFlow", 0, 2, { it.mood.flow }, { s, v -> s.copy(mood = s.mood.copy(flow = v)) }))),
        Message(0x234, "MoodDoors", listOf(doorColour("MoodDoorsRed", 0, 16), doorColour("MoodDoorsGreen", 1, 8), doorColour("MoodDoorsBlue", 2, 0))),
        Message(0x240, "Wipers", listOf(
            value("WiperMode", 0, max = 3, words = listOf("off", "auto", "slow", "fast"), get = { it.wipers.mode.ordinal.toFloat() }, set = { s, v -> s.copy(wipers = s.wipers.copy(mode = WiperMode.entries[v.toInt().coerceIn(0, 3)])) }),
            value("Washes", 1, get = { (it.wipers.washEvents and 255).toFloat() }, set = { s, v -> s.copy(wipers = s.wipers.copy(washEvents = v.toInt())) }),
            value("Wipes", 2, get = { (it.wipers.wipeEvents and 255).toFloat() }, set = { s, v -> s.copy(wipers = s.wipers.copy(wipeEvents = v.toInt())) }))),
        Message(0x210, "Driving", fromCar = true, signals = listOf(
            value("Gear", 0, max = 3, words = Gear.entries.map { it.name }, get = { it.gear.ordinal.toFloat() }, set = { s, v -> s.copy(gear = Gear.entries[v.toInt().coerceIn(0, 3)]) }),
            value("Speed", 1, "km/h", get = { it.speedKmh.toFloat() }, set = { s, v -> s.copy(speedKmh = v.toInt()) }),
            value("Outside", 2, "C", .5f, -40f, get = { it.outsideTemp }, set = { s, v -> s.copy(outsideTemp = v) }),
            value("Fuel", 3, "%", max = 100, get = { it.energy.batteryPct }, set = { s, v -> s.copy(energy = s.energy.copy(batteryPct = v)) }))),
        Message(0x21A, "Battery", fromCar = true, signals = listOf(
            value("PluggedIn", 0, max = 2, words = listOf("not plugged in", "wall box", "fast charger"), get = { if (!it.energy.plugged) 0f else if (it.energy.fast) 2f else 1f }, set = { s, v -> s.copy(energy = s.energy.copy(plugged = v > 0f, fast = v > 1f)) }),
            value("ChargePower", 1, "kW", get = { it.energy.chargeKw }, set = { s, v -> if (Math.round(s.energy.chargeKw) == v.toInt()) s else s.copy(energy = s.energy.copy(chargeKw = v)) }),
            value("BatteryTemp", 2, "C", .5f, -40f, get = { it.energy.batteryTemp }, set = { s, v -> s.copy(energy = s.energy.copy(batteryTemp = v)) }),
            value("OutletPower", 3, "kW", .05f, get = { it.energy.outKw }, set = { s, v -> s.copy(energy = s.energy.copy(outKw = v)) }))),
        // What only the car's sensors know.
        Message(0x212, "Trip", fromCar = true, signals = listOf(
            value("TripKm", 0, "km", get = { it.trip.km }, set = { s, v -> trip(s) { it.copy(metres = v * 1000f) } }),
            value("TripTime", 1, "min", 2f, get = { it.trip.seconds / 60f }, set = { s, v -> trip(s) { it.copy(seconds = v * 60f) } }),
            value("SinceBreak", 2, "min", 2f, get = { it.trip.sinceBreak.coerceAtLeast(0f) / 60f }, set = { s, v -> trip(s) { it.copy(sinceBreak = v * 60f) } }),
            value("TopSpeed", 3, "km/h", get = { it.trip.topKmh.toFloat() }, set = { s, v -> trip(s) { it.copy(topKmh = v.toInt()) } }))),
        Message(0x214, "Seated", fromCar = true, signals =
            SEATS.mapIndexed { i, n -> flag("Seated$n", 0, i, { it.comfort.occupied[i] }, listOf("empty", "taken")) { s, v -> s.copy(comfort = s.comfort.copy(occupied = s.comfort.occupied.with(i, v))) } } +
            SEATS.mapIndexed { i, n -> flag("Belt$n", 1, i, { it.comfort.belted[i] }, listOf("open", "fastened")) { s, v -> belt(s, i, v) } } +
            value("Rider", 2, max = 2, words = Rider.entries.map { it.name.lowercase() }, get = { it.comfort.rider.ordinal.toFloat() }, set = { s, v -> s.copy(comfort = s.comfort.copy(rider = Rider.entries[v.toInt().coerceIn(0, 2)])) })),
        Message(0x216, "Weather", fromCar = true, signals = listOf(
            value("Rain", 0, max = Weather.RAIN_MAX, words = listOf("none", "light", "steady", "heavy"), get = { it.weather.rain.toFloat() }, set = { s, v -> air(s) { it.copy(rain = v.toInt()) } }),
            value("MistFront", 1, "%", max = 100, get = { it.weather.fogFront * 100 }, set = { s, v -> air(s) { it.copy(fogFront = v / 100) } }),
            value("MistRear", 2, "%", max = 100, get = { it.weather.fogRear * 100 }, set = { s, v -> air(s) { it.copy(fogRear = v / 100) } }))),
        Message(0x218, "Tyres", fromCar = true, signals = listOf(
            value("TyreFrontLeft", 0, "bar", .02f, get = { it.tyres.fl }, set = { s, v -> tyres(s) { it.copy(fl = v) } }), value("TyreFrontRight", 1, "bar", .02f, get = { it.tyres.fr }, set = { s, v -> tyres(s) { it.copy(fr = v) } }),
            value("TyreRearLeft", 2, "bar", .02f, get = { it.tyres.rl }, set = { s, v -> tyres(s) { it.copy(rl = v) } }), value("TyreRearRight", 3, "bar", .02f, get = { it.tyres.rr }, set = { s, v -> tyres(s) { it.copy(rr = v) } }))),
    )
    private val byId = messages.associateBy { it.id }
    /** The message [id] belongs to, as a control or as a report. */
    fun message(id: Int): Message? = byId[if (id >= REPORT) id - REPORT else id]

    /** The six payload bytes of [m] for a car in state [s]. */
    fun payload(m: Message, s: BusCar): IntArray {
        val d = IntArray(6)
        for (x in m.signals) {
            val raw = Math.round((x.get(s) - x.offset) / x.scale).coerceIn(0, x.max)
            if (x.bit >= 0) d[x.at] = d[x.at] or (raw shl x.bit) else d[x.at] = raw
        }
        return d
    }

    /** The messages that turn a car in state [a] into [b]: one for every group of controls that differs. */
    fun changes(a: BusCar, b: BusCar, counter: () -> Int): List<CanFrame> = messages.filter { !it.fromCar }.mapNotNull { m -> payload(m, b).let { if (it.contentEquals(payload(m, a))) null else CanFrame.of(m.id, it, counter()) } }

    /** Every control at once, for a car that has just come onto the bus and asks. */
    fun all(s: BusCar, counter: () -> Int): List<CanFrame> = messages.filter { !it.fromCar }.map { CanFrame.of(it.id, payload(it, s), counter()) }

    /** Everything the car says about itself, as it repeats it once a second. */
    fun report(s: BusCar, counter: () -> Int): List<CanFrame> = messages.map { CanFrame.of(it.id + REPORT, payload(it, s), counter()) }

    /** [s] after [f] arrived, whether it is a control or a report; null when the message is unknown or damaged. */
    fun apply(s: BusCar, f: CanFrame): BusCar? {
        if (!f.ok) return null
        val m = message(f.id) ?: return null
        return m.signals.fold(s) { c, x -> x.set(c, (if (x.bit >= 0) f.data[x.at] shr x.bit and 1 else f.data[x.at].coerceAtMost(x.max)) * x.scale + x.offset) }
    }

    /** What a message says, for people: "Windows: WindowDriver 70 %". Only what differs from [before]. */
    fun describe(f: CanFrame, before: BusCar): String {
        if (f.id == ALIVE || f.id == ALIVE + REPORT) return if (f.id == ALIVE) "The screen is here" else if (f.data[0] and 1 == 1) "The car is here and asks for its settings" else "The car is here"
        val m = message(f.id) ?: return "Unknown message"
        val after = apply(before, f) ?: return m.name + ": damaged message"
        val said = m.signals.filter { Math.round((it.get(before) - it.offset) / it.scale) != Math.round((it.get(after) - it.offset) / it.scale) }
        fun value(x: Signal): String { val v = x.get(after); return if (x.unit == OF_DAY) (if (v >= 1440f) "off" else Energy.clock(v.toInt())) else x.words.getOrNull(v.toInt()) ?: ("%.1f".format(java.util.Locale.US, v).removeSuffix(".0") + when (x.unit) { "" -> ""; "%" -> "%"; "C" -> "°C"; "deg" -> "°"; else -> " " + x.unit }) }
        return if (said.isEmpty()) m.name + ": no change" else said.joinToString(", ") { it.label + " " + value(it) }.replaceFirstChar { it.uppercase() }
    }

    /** The same table as a DBC file, the list CAN tools (and car makers) read. */
    fun dbc(): String = buildString {
        append("VERSION \"1\"\n\nBU_: SCREEN CAR\n\n")
        for ((from, plus) in listOf("SCREEN" to 0, "CAR" to REPORT)) append("BO_ ${ALIVE + plus} Alive${if (plus > 0) "Report" else ""}: 8 $from\n" + (if (plus > 0) " SG_ NeedsState : 0|1@1+ (1,0) [0|1] \"\" SCREEN\n SG_ StartHeard : 8|8@1+ (1,0) [0|255] \"\" SCREEN\n" else " SG_ DriverLeft : 1|1@1+ (1,0) [0|1] \"\" CAR\n SG_ Start : 8|8@1+ (1,0) [0|255] \"\" CAR\n SG_ Car : 16|8@1+ (1,0) [0|255] \"\" CAR\n") + "\n")
        for ((from, plus) in listOf("SCREEN" to 0, "CAR" to REPORT)) for (m in messages) {
            if (m.fromCar && plus == 0) continue
            append("BO_ ${m.id + plus} ${m.name}${if (plus > 0) "Report" else ""}: 8 $from\n")
            for (x in m.signals) append(" SG_ ${x.name} : ${x.at * 8 + maxOf(0, x.bit)}|${if (x.bit >= 0) 1 else 8}@1+ (${x.scale.toDouble()},${x.offset.toDouble()}) [${x.offset.toDouble()}|${(x.max * x.scale + x.offset).toDouble()}] \"${x.unit}\" ${if (plus > 0) "SCREEN" else "CAR"}\n")
            append(" SG_ Counter : 48|4@1+ (1,0) [0|15] \"\" Vector__XXX\n SG_ Checksum : 56|8@1+ (1,0) [0|255] \"\" Vector__XXX\n\n")
        }
        append("VAL_ $ALIVE Car ${CARS.withIndex().reversed().joinToString(" ") { "${it.index} \"${it.value.uppercase().replace('-', ' ')}\"" }} ;\n")
        for (plus in listOf(0, REPORT)) for (m in messages) if (!(m.fromCar && plus == 0)) for (x in m.signals) if (x.words.isNotEmpty()) append("VAL_ ${m.id + plus} ${x.name} ${x.words.withIndex().reversed().joinToString(" ") { "${it.index} \"${it.value}\"" }} ;\n")
    }

    /** The same table for the laptop car's page (laptopcar/can-table.json; a test keeps the two equal). */
    fun json(): String = messages.joinToString(",\n", "{\"report\":$REPORT,\"alive\":$ALIVE,\"cars\":[${CARS.joinToString(",") { "\"$it\"" }}],\"messages\":[\n", "\n]}\n") { m ->
        "{\"id\":${m.id},\"name\":\"${m.name}\",\"fromCar\":${m.fromCar},\"signals\":[" + m.signals.joinToString(",") { x -> "{\"name\":\"${x.name}\",\"at\":${x.at},\"bit\":${x.bit},\"max\":${x.max},\"scale\":${x.scale},\"offset\":${x.offset},\"unit\":\"${x.unit}\",\"label\":\"${x.label}\",\"words\":[${x.words.joinToString(",") { "\"$it\"" }}]}" } + "]}"
    }
}
