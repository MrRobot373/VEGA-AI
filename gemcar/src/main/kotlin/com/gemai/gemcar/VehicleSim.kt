package com.gemai.gemcar

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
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
    /** The car being simulated; see [configure]. */
    var spec: VehicleSpec = VehicleSpec.DEFAULT; private set

    /**
     * Becomes another car: openings it lacks are shut, a fuel car is unplugged, and the range follows its
     * battery or tank. With [fresh] the car also starts parked, locked and full, as delivered.
     */
    fun configure(next: VehicleSpec, fresh: Boolean = false) {
        spec = next
        flow.update { s ->
            val b = if (fresh) Body() else s.body
            val e = (if (fresh) Energy() else s.energy).copy(fullRangeKm = next.fullRangeKm)
            s.copy(
                body = b.copy(frunkOpen = b.frunkOpen && next.has("frunk"), trunkOpen = b.trunkOpen && next.has("trunk"),
                    chargePortOpen = b.chargePortOpen && next.has("charge_port"), sunroofOpen = b.sunroofOpen && next.has("sunroof")),
                energy = if (next.has("charge_port")) e else e.copy(plugged = false, charging = false, chargeKw = 0f),
                gear = if (fresh) Gear.P else s.gear, speedKmh = if (fresh) 0 else s.speedKmh,
                comfort = s.comfort.copy(
                    ventDriver = if (next.has("seat_vent_front_levels")) s.comfort.ventDriver else 0,
                    ventPassenger = if (next.has("seat_vent_front_levels")) s.comfort.ventPassenger else 0,
                    heatRear = if (next.has("seat_heat_rear_levels")) s.comfort.heatRear else s.comfort.heatRear.map { 0 },
                ),
                mood = if (next.has("mood_light")) s.mood else s.mood.copy(on = false),
            )
        }
    }

    /** What this look of the app can also move, on top of the car's own list ("bonnet", "fuel_flap", "turn"). */
    var extras: Set<String> = emptySet()
    fun has(feature: String) = spec.has(feature) || feature in extras

    private fun lacks(what: String): Outcome = refuse("This ${spec.name} has no $what")
    override val state: StateFlow<CarState> = flow
    private val bus = MutableSharedFlow<CarEvent>(extraBufferCapacity = 32)
    override val events: SharedFlow<CarEvent> = bus
    private fun refuse(reason: String): Outcome { bus.tryEmit(CarEvent.REFUSED); return Outcome.Refused(reason) }

    private val now get() = flow.value

    private inline fun body(change: (Body) -> Body): Outcome { flow.update { it.copy(body = change(it.body)) }; return Outcome.Done }
    private inline fun climate(change: (Climate) -> Climate): Outcome { flow.update { it.copy(climate = change(it.climate)) }; return Outcome.Done }

    private fun needsPark(opening: Boolean, what: String): Outcome? =
        if (opening && !now.parked) Outcome.Refused("Shift to Park to open the $what").also { bus.tryEmit(CarEvent.REFUSED) } else null

    /** A real or simulated car on the bus reports itself: that is how it is, whatever the rules here would have allowed. */
    fun accept(s: CarState) { flow.value = s }

    // ---- Body
    override fun setLocked(locked: Boolean): Outcome {
        // Locking from the screen or by voice also closes windows and sunroof, like comfort-close.
        if (locked) flow.update { it.copy(windows = Windows(), body = it.body.copy(sunroofOpen = false, fuelFlapOpen = false), trip = if (it.parked && it.trip.seconds > 0f) it.trip.copy(sinceBreak = Trip.BREAK_TAKEN) else it.trip) }
        bus.tryEmit(if (locked) CarEvent.LOCKED else CarEvent.UNLOCKED)
        return body { it.copy(locked = locked, openDoors = if (locked) emptySet() else it.openDoors, lockEvents = it.lockEvents + 1) }
    }

    override fun setDoorsOpen(open: Boolean): Outcome {
        needsPark(open, "doors")?.let { return it }
        if (open && now.body.locked) setLocked(false)
        return body { it.copy(openDoors = if (open) WindowPos.entries.toSet() else emptySet()) }
    }

    override fun setDoorOpen(door: WindowPos, open: Boolean): Outcome {
        needsPark(open, "door")?.let { return it }
        if (open && now.body.locked) setLocked(false)
        return body { it.copy(openDoors = if (open) it.openDoors + door else it.openDoors - door) }
    }

    override fun setFrunkOpen(open: Boolean) = if (open && !spec.has("frunk")) lacks("front trunk") else needsPark(open, "front trunk") ?: body { it.copy(frunkOpen = open) }
    override fun setTrunkOpen(open: Boolean) = if (open && !spec.has("trunk")) lacks("powered trunk") else needsPark(open, "trunk") ?: body { it.copy(trunkOpen = open) }
    override fun setChargePortOpen(open: Boolean): Outcome {
        if (open && !spec.has("charge_port")) return lacks("charge port")
        needsPark(open, "charge port")?.let { return it }
        if (!open && now.energy.plugged) return refuse("Unplug the charger first")
        return body { it.copy(chargePortOpen = open) }
    }
    override fun setSunroofOpen(open: Boolean) = if (open && !spec.has("sunroof")) lacks("sunroof") else body { it.copy(sunroofOpen = open) }
    override fun setBonnetOpen(open: Boolean): Outcome =
        if (!has("bonnet")) super.setBonnetOpen(open) else needsPark(open, "bonnet") ?: body { it.copy(bonnetOpen = open) }
    override fun setFuelFlapOpen(open: Boolean): Outcome {
        if (!has("fuel_flap")) return super.setFuelFlapOpen(open)
        needsPark(open, "fuel flap")?.let { return it }
        if (open && now.body.locked) setLocked(false)
        return body { it.copy(fuelFlapOpen = open) }
    }

    // ---- Climate
    override fun setClimateOn(on: Boolean) = climate { it.copy(on = on) }

    override fun setTemperature(zone: Zone, celsius: Float): Outcome {
        val t = ((celsius * 2).roundToInt() / 2f).coerceIn(Climate.TEMP_MIN, Climate.TEMP_MAX)
        val sync = now.comfort.tempSync
        return climate { if (sync) it.copy(driverTemp = t, passengerTemp = t) else if (zone == Zone.DRIVER) it.copy(driverTemp = t) else it.copy(passengerTemp = t) }
    }

    override fun setFan(level: Int): Outcome {
        flow.update { it.copy(comfort = it.comfort.copy(auto = false, maxAc = false), climate = it.climate.copy(fan = level.coerceIn(1, Climate.FAN_MAX), on = true)) }
        return Outcome.Done
    }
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

    override fun setSeatHeight(seat: Zone, height: Float): Outcome {
        if (!spec.has("seat_height")) return lacks("seat height adjustment")
        val h = height.coerceIn(0f, 1f)
        flow.update { s -> s.copy(seats = if (seat == Zone.DRIVER) s.seats.copy(driverHeight = h) else s.seats.copy(passengerHeight = h)) }
        return Outcome.Done
    }

    override fun resetSeats(): Outcome { flow.update { it.copy(seats = Seats()) }; return Outcome.Done }

    // ---- Lighting
    override fun setMoodLight(on: Boolean, rgb: Int?): Outcome {
        if (on && !spec.has("mood_light")) return lacks("ambient lighting")
        // One new colour is for the whole cabin; switching on or off keeps the colours as they were.
        flow.update { s -> s.copy(mood = if (rgb == null) s.mood.copy(on = on) else MoodLight(on, rgb and 0xFFFFFF)) }
        return Outcome.Done
    }

    override fun setMoodColours(rgb: Int, doors: Int?, flow: Boolean): Outcome {
        if (!spec.has("mood_light")) return lacks("ambient lighting")
        this.flow.update { s -> s.copy(mood = MoodLight(true, rgb and 0xFFFFFF, doors?.and(0xFFFFFF), flow)) }
        return Outcome.Done
    }

    override fun setHazard(on: Boolean) = lights { it.copy(hazard = on) }
    override fun setTurn(turn: Turn): Outcome = if (!has("turn")) super.setTurn(turn) else lights { it.copy(turn = turn) }
    override fun setHeadlights(mode: HeadlightMode) = lights { it.copy(headlights = mode, highBeam = it.highBeam && (mode == HeadlightMode.AUTO || mode == HeadlightMode.ON)) }
    override fun setHighBeam(on: Boolean) = lights { it.copy(highBeam = on, headlights = if (on && it.headlights != HeadlightMode.AUTO) HeadlightMode.ON else it.headlights) }
    private inline fun lights(change: (Lights) -> Lights): Outcome { flow.update { it.copy(lights = change(it.lights)) }; return Outcome.Done }

    // ---- Windows and wipers
    override fun setWindow(which: WindowPos?, open: Float): Outcome {
        val v = open.coerceIn(0f, 1f)
        // Windows work from inside whether or not the doors are locked, as in most cars.
        flow.update { s -> s.copy(windows = if (which == null) Windows(v, v, v, v) else s.windows.with(which, v)) }
        return Outcome.Done
    }

    override fun setWipers(mode: WiperMode): Outcome { flow.update { it.copy(wipers = it.wipers.copy(mode = mode)) }; return Outcome.Done }

    override fun washWindshield(): Outcome {
        if (now.wipers.fluidPct <= 0) return refuse("Washer fluid is empty")
        flow.update { it.copy(wipers = it.wipers.copy(washEvents = it.wipers.washEvents + 1, fluidPct = (it.wipers.fluidPct - 1).coerceAtLeast(0))) }
        return Outcome.Done
    }

    override fun wipeOnce(): Outcome { flow.update { it.copy(wipers = it.wipers.copy(wipeEvents = it.wipers.wipeEvents + 1)) }; return Outcome.Done }

    override fun setChildLock(on: Boolean): Outcome { flow.update { it.copy(childLock = on) }; return Outcome.Done }

    // ---- Charging
    override fun setChargeLimit(percent: Int): Outcome {
        if (!spec.has("charge_limit")) return lacks("charge limit")
        val p = ((percent + 2) / 5 * 5).coerceIn(50, 100)
        flow.update { it.copy(energy = it.energy.copy(chargeLimit = p)) }
        return Outcome.Done
    }

    override fun setCharging(on: Boolean): Outcome {
        val e = now.energy
        if (on && !spec.has("charge_port")) return lacks("charge port")
        if (on) {
            if (!now.body.chargePortOpen) return refuse("Open the charge port first")
            if (!e.plugged) return refuse("Plug in the charger first")
            if (e.batteryPct >= e.chargeLimit) return refuse("Battery is already at the ${e.chargeLimit}% limit")
        }
        flow.update { it.copy(energy = e.copy(charging = on, chargeKw = if (on) Energy.AC_KW else 0f)) }
        if (on) bus.tryEmit(CarEvent.CHARGE_STARTED)
        return Outcome.Done
    }

    // ---- Comfort
    private inline fun comfort(change: (Comfort) -> Comfort): Outcome { flow.update { it.copy(comfort = change(it.comfort)) }; return Outcome.Done }

    override fun setSeatHeat(seat: Zone, level: Int): Outcome {
        if (level > 0 && !spec.has("seat_heat_front_levels")) return lacks("seat heating")
        val l = level.coerceIn(0, spec.level("seat_heat_front_levels").coerceIn(1, 3))
        return comfort { if (seat == Zone.DRIVER) it.copy(heatDriver = l) else it.copy(heatPassenger = l) }
    }
    override fun setSeatVentilation(seat: Zone, level: Int): Outcome {
        if (level > 0 && !spec.has("seat_vent_front_levels")) return lacks("seat ventilation")
        val l = level.coerceIn(0, spec.level("seat_vent_front_levels").coerceIn(1, 3))
        return comfort { if (seat == Zone.DRIVER) it.copy(ventDriver = l) else it.copy(ventPassenger = l) }
    }
    override fun setRearSeatHeat(index: Int, level: Int): Outcome {
        if (index !in 0..2) return refuse("Rear seats are 1 to 3")
        if (level > 0 && !spec.has("seat_heat_rear_levels")) return lacks("rear seat heating")
        val l = level.coerceIn(0, spec.level("seat_heat_rear_levels").coerceIn(1, 3))
        return comfort { it.copy(heatRear = it.heatRear.toMutableList().also { h -> h[index] = l }) }
    }
    override fun setSteeringHeat(on: Boolean) = if (on && !spec.has("steering_heat")) lacks("heated steering wheel") else comfort { it.copy(steeringHeat = on) }

    override fun saveSeatMemory(slot: Int): Outcome {
        if (!spec.has("seat_memory_slots")) return lacks("seat memory")
        if (slot !in 0 until spec.level("seat_memory_slots").coerceIn(1, 3)) return refuse("Memory slots are 1 to ${spec.level("seat_memory_slots").coerceIn(1, 3)}")
        val pose = now.seats.driverPosition to now.seats.driverRecline
        return comfort { it.copy(memory = it.memory.toMutableList().also { m -> m[slot] = pose }) }
    }

    override fun recallSeatMemory(slot: Int): Outcome {
        val pose = now.comfort.memory.getOrNull(slot) ?: return refuse("Memory ${slot + 1} is empty")
        if (!now.parked) return refuse("Park to move the seat")
        return setSeat(Zone.DRIVER, pose.first, pose.second)
    }

    override fun setEasyEntry(on: Boolean) = if (on && !spec.has("easy_entry")) lacks("easy entry") else comfort { it.copy(easyEntry = on) }

    override fun setClimateAuto(on: Boolean): Outcome {
        flow.update { it.copy(comfort = it.comfort.copy(auto = on, maxAc = it.comfort.maxAc && !on), climate = if (on) it.climate.copy(on = true, ac = true) else it.climate) }
        return Outcome.Done
    }

    override fun setMaxAc(on: Boolean): Outcome {
        flow.update { s ->
            if (on) s.copy(comfort = s.comfort.copy(maxAc = true, auto = false), climate = s.climate.copy(on = true, ac = true, fan = Climate.FAN_MAX, driverTemp = Climate.TEMP_MIN, passengerTemp = Climate.TEMP_MIN))
            else s.copy(comfort = s.comfort.copy(maxAc = false))
        }
        return Outcome.Done
    }

    override fun setAirflow(face: Boolean, feet: Boolean, windshield: Boolean) =
        if (!face && !feet && !windshield) refuse("Choose at least one air direction")
        else comfort { it.copy(airFace = face, airFeet = feet, airWindshield = windshield) }

    override fun setTempSync(on: Boolean): Outcome {
        flow.update { s -> s.copy(comfort = s.comfort.copy(tempSync = on), climate = if (on) s.climate.copy(passengerTemp = s.climate.driverTemp) else s.climate) }
        return Outcome.Done
    }

    // ---- Simulation only (the presenter panel and tests drive these)
    fun drive(gear: Gear, speedKmh: Int): Outcome {
        val b = now.body
        if (now.parked && gear != Gear.P) {
            if (b.doorsOpen) return refuse("Close the doors before driving")
            if (b.frunkOpen || b.trunkOpen) return refuse("Close the trunk before driving")
            if (now.energy.plugged) return refuse("Unplug the charger before driving")
        }
        flow.update { s ->
            val moving = gear != Gear.P || speedKmh > 0
            // Shifting out of Park locks the car, as most cars do by default.
            val body = if (moving && s.parked) s.body.copy(locked = true, lockEvents = s.body.lockEvents + if (s.body.locked) 0 else 1) else s.body
            s.copy(gear = gear, speedKmh = if (gear == Gear.P) 0 else speedKmh.coerceAtLeast(0), body = body).started(s)
        }
        if (now.warnings.isNotEmpty() && !now.parked) bus.tryEmit(CarEvent.WARNING)
        return Outcome.Done
    }

    /** Presenter and test controls: things a real car measures rather than being told. */
    fun setBattery(pct: Float) { flow.update { it.copy(energy = it.energy.copy(batteryPct = pct.coerceIn(0f, 100f))) } }
    fun setTyres(t: Tyres) { flow.update { it.copy(tyres = t) } }
    fun setWeather(w: Weather) { flow.update { it.copy(weather = w) } }
    fun setTrip(t: Trip) { flow.update { it.copy(trip = t) } }
    fun setRider(r: Rider) { flow.update { it.copy(comfort = it.comfort.copy(rider = r)) } }
    /** For showing what happens when somebody drives off with a door open: no rule stops it here. */
    fun roll(gear: Gear, speedKmh: Int) { flow.update { it.copy(gear = gear, speedKmh = if (gear == Gear.P) 0 else speedKmh.coerceAtLeast(0)).started(it) } }
    /** Driving off after the car had been left (locked in P) begins a new trip. */
    private fun CarState.started(before: CarState) = if (before.parked && !parked && before.trip.sinceBreak == Trip.BREAK_TAKEN) copy(trip = Trip()) else this
    private var still = 0f
    /** Glass mists up in the rain and clears with warm or dry air on it; the trip counts on. */
    private fun around(s: CarState, dt: Float): CarState {
        val c = s.climate; val w = s.weather
        val front = when { c.frontDefrost || c.on && s.comfort.airWindshield -> -.045f; c.on && c.ac && !c.recirculate -> -.008f; w.rain > 0 && !s.windows.anyOpen -> .006f * w.rain; else -> 0f }
        val rear = when { c.rearDefrost -> -.04f; w.rain > 0 && !s.windows.anyOpen && !(c.on && c.ac) -> .005f * w.rain; else -> 0f }
        still = if (s.speedKmh > 0) 0f else still + dt
        val t = s.trip
        return s.copy(
            weather = w.copy(fogFront = (w.fogFront + front * dt).coerceIn(0f, 1f), fogRear = (w.fogRear + rear * dt).coerceIn(0f, 1f)),
            trip = when {
                s.speedKmh > 0 -> t.copy(metres = t.metres + s.speedKmh / 3.6f * dt, seconds = t.seconds + dt, sinceBreak = maxOf(0f, t.sinceBreak) + dt, topKmh = maxOf(t.topKmh, s.speedKmh))
                s.gear != Gear.P -> t.copy(seconds = t.seconds + dt)
                still >= Trip.BREAK && t.sinceBreak > 0f -> t.copy(sinceBreak = 0f)
                else -> t
            })
    }
    fun setOutsideTemp(c: Float) { flow.update { it.copy(outsideTemp = c) } }
    fun setBelt(driver: Boolean, passenger: Boolean) { flow.update { it.copy(comfort = it.comfort.copy(driverBelted = driver, passengerBelted = passenger)) } }
    /** [seat]: 0 driver, 1 passenger, 2..4 rear left, middle, right. */
    fun setOccupied(seat: Int, occupied: Boolean) { flow.update { s -> s.copy(comfort = s.comfort.copy(occupied = s.comfort.occupied.toMutableList().also { if (seat in it.indices) it[seat] = occupied })) } }
    fun setSeatBelt(seat: Int, fastened: Boolean) {
        flow.update { s ->
            val c = s.comfort
            s.copy(comfort = when (seat) { 0 -> c.copy(driverBelted = fastened); 1 -> c.copy(passengerBelted = fastened); else -> c.copy(rearBelted = c.rearBelted.toMutableList().also { if (seat - 2 in it.indices) it[seat - 2] = fastened }) })
        }
    }
    fun setWasherFluid(pct: Int) { flow.update { it.copy(wipers = it.wipers.copy(fluidPct = pct.coerceIn(0, 100))) } }

    /** Plugs or unplugs a charging cable; the port must be open to plug in. */
    fun plug(plugged: Boolean): Outcome {
        if (plugged && !spec.has("charge_port")) return lacks("charge port")
        if (plugged && !now.body.chargePortOpen) return refuse("Open the charge port first")
        flow.update { it.copy(energy = it.energy.copy(plugged = plugged, charging = it.energy.charging && plugged, chargeKw = if (plugged) it.energy.chargeKw else 0f)) }
        bus.tryEmit(if (plugged) CarEvent.PLUGGED else CarEvent.UNPLUGGED)
        return Outcome.Done
    }

    /**
     * Advances the simulation by [seconds]: battery use or charging, and the cabin drifting toward its setting.
     * [measured]: a car on the bus tells the battery level, so only the charge limit is watched here.
     */
    fun tick(seconds: Float, measured: Boolean = false) {
        val s = now
        var pct = s.energy.batteryPct
        var charging = s.energy.charging
        var kw = s.energy.chargeKw
        if (s.climate.on && !measured) pct -= 0.0004f * seconds
        if (charging) {
            // ~11 kW into a ~75 kWh pack.
            if (!measured) pct += s.energy.chargeKw / 75f * seconds / 36f
            if (pct >= s.energy.chargeLimit) { pct = s.energy.chargeLimit.toFloat(); charging = false; kw = 0f; bus.tryEmit(CarEvent.CHARGE_DONE) }
        } else if (s.speedKmh > 0 && !measured) {
            pct -= s.speedKmh * seconds / 3600f / s.energy.kmPerPct
        }
        val target = if (s.climate.on) (s.climate.driverTemp + s.climate.passengerTemp) / 2f else s.outsideTemp
        val cabin = s.cabinTemp + (target - s.cabinTemp) * (1f - kotlin.math.exp(-seconds / 90f))
        val wasLow = s.energy.batteryPct > 20f
        flow.update { val n = it.copy(energy = it.energy.copy(batteryPct = pct.coerceIn(0f, 100f), charging = charging, chargeKw = kw), cabinTemp = cabin); if (measured || seconds <= 0f) n else around(n, seconds) }
        if (wasLow && pct <= 20f) bus.tryEmit(CarEvent.WARNING)
    }

    /** Restores a saved state (for example after an app restart). */
    fun restore(saved: CarState) { flow.value = saved }
}
