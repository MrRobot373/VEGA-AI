package com.vega.ivi.vehicle

import com.vega.ivi.voice.nlu.CatEntry
import com.vega.ivi.voice.nlu.Quantity
import com.vega.ivi.voice.nlu.SteeringSide
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Typed command shared by touch, voice, routines and tests. */
data class VehicleCommand(
    val intent: String,
    val zone: String? = null,
    val quantities: List<Quantity> = emptyList(),
    val color: String? = null,
    val entry: CatEntry? = null,
    val source: String = "touch",
)

enum class Status { DONE, STARTED, REJECTED, UNSUPPORTED, NEEDS_INFO, NOT_HANDLED }

/** Bilingual, user-facing result. [focus] asks the 3D view to frame a component; [route] opens a screen. */
data class Outcome(val status: Status, val en: String, val hi: String, val focus: String? = null, val route: String? = null) {
    val ok get() = status == Status.DONE || status == Status.STARTED
}

sealed interface SimEvent {
    /** An actuator reached its requested position. Spoken/shown only after this arrives. */
    data class MotionDone(val key: String, val en: String, val hi: String) : SimEvent
}

/**
 * Deterministic vehicle simulator (the default and only adapter in the demo). All state changes come from here;
 * UI and renderer read [state]. Motions advance on a fixed 50 ms tick, independent of rendering.
 */
class VehicleSimulator(private val scope: CoroutineScope, initial: VehicleProfile) {
    var profile: VehicleProfile = initial
        private set
    private val _state = MutableStateFlow(initialState(initial))
    val state: StateFlow<VehicleState> = _state.asStateFlow()
    private val _events = MutableSharedFlow<SimEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<SimEvent> = _events
    private val pendingDone = HashMap<String, Pair<String, String>>()

    private val durations = mapOf(
        "door" to 1100L, "hood" to 1400L, "trunk" to 2200L, "window" to 3000L, "glovebox" to 800L, "flap" to 700L,
        "sunroof" to 4000L, "sunshade" to 3000L, "mirrors" to 1200L,
    )

    init {
        scope.launch {
            while (isActive) { delay(TICK_MS); tick(TICK_MS) }
        }
    }

    fun activate(p: VehicleProfile) {
        profile = p
        pendingDone.clear()
        _state.value = initialState(p)
    }

    private fun initialState(p: VehicleProfile) = VehicleState(
        energy = Energy(fuelSource = if (p.powertrain == Powertrain.CNG) FuelSource.CNG else FuelSource.PETROL),
        ambient = Ambient(on = p.has(Feature.AMBIENT), color = p.accentHex),
    )

    // ------------------------------------------------------------------ physical mapping
    private fun driverFront() = if (profile.steering == SteeringSide.RHD) "fr" else "fl"
    private fun passengerFront() = if (profile.steering == SteeringSide.RHD) "fl" else "fr"

    /** Map a semantic zone to physical positions (fl, fr, rl, rr). */
    fun physical(zone: String?): List<String> = when (zone) {
        "driver" -> listOf(driverFront())
        "front_passenger", "passenger" -> listOf(passengerFront())
        "rear_left", "rl" -> listOf("rl")
        "rear_right", "rr" -> listOf("rr")
        "fl", "fr" -> listOf(zone)
        "left" -> listOf("fl", "rl")
        "right" -> listOf("fr", "rr")
        "all", "both" -> VehicleState.PHYS
        "rear_all" -> listOf("rl", "rr")
        else -> emptyList()
    }.filter { profile.doors >= 4 || it.startsWith("f") }

    private fun doorName(p: String, hi: Boolean): String {
        val driver = p == driverFront()
        return when {
            hi && driver -> "ड्राइवर का दरवाज़ा"; hi && p == passengerFront() -> "पैसेंजर का दरवाज़ा"
            hi && p == "rl" -> "पीछे बायाँ दरवाज़ा"; hi -> "पीछे दायाँ दरवाज़ा"
            driver -> "driver door"; p == passengerFront() -> "front passenger door"
            p == "rl" -> "rear left door"; else -> "rear right door"
        }
    }
    private fun windowName(p: String, hi: Boolean) = doorName(p, hi).replace("दरवाज़ा", "खिड़की").replace("door", "window")

    // ------------------------------------------------------------------ tick
    private fun step(p: Panel, dtMs: Long, durMs: Long): Panel {
        if (!p.moving) return p
        val d = dtMs.toFloat() / durMs
        val np = if (p.pos < p.target) minOf(p.target, p.pos + d) else maxOf(p.target, p.pos - d)
        return p.copy(pos = np)
    }

    private fun slowTick(start: VehicleState, dt: Long): VehicleState {
        var s = start
        // climate: cabin temperature approaches the set point at a fan-dependent rate (not an instant jump)
        val h = s.hvac
        val target = if (h.power) (h.tempDriver + h.tempPassenger) / 2 else h.outsideTemp
        val rate = if (h.power) 0.004 * (1 + h.fan) else 0.002
        val step = h.cabinTemp + (target - h.cabinTemp) * (1 - Math.pow(1 - rate, dt / 50.0))
        val cabin = if (kotlin.math.abs(target - step) < 0.05) target else step
        if (cabin != h.cabinTemp) s = s.copy(hvac = h.copy(cabinTemp = cabin))
        // charging
        val e = s.energy
        if (e.charging) {
            val soc = (e.socPct + 0.01 * e.chargeAmps / 16.0 * (dt / 50.0)).coerceAtMost(e.chargeLimitPct.toDouble())
            s = s.copy(energy = e.copy(socPct = soc, charging = soc < e.chargeLimitPct))
        }
        // driving consumption + odometer (scenario only)
        if (s.drive.speedKmh > 0.5) {
            val km = s.drive.speedKmh * dt / 3_600_000.0
            val d = s.drive
            s = s.copy(drive = d.copy(odometerKm = d.odometerKm + km, tripAKm = d.tripAKm + km, tripBKm = d.tripBKm + km))
            val en = s.energy
            s = s.copy(energy = en.copy(
                socPct = if (profile.powertrain.hasHvBattery) (en.socPct - km * 0.18).coerceAtLeast(0.0) else en.socPct,
                fuelPct = if (profile.powertrain.liquidFuel && profile.powertrain != Powertrain.CNG) (en.fuelPct - km * 0.18).coerceAtLeast(0.0) else en.fuelPct,
                cngPct = if (profile.powertrain == Powertrain.CNG) (en.cngPct - km * 0.25).coerceAtLeast(0.0) else en.cngPct,
            ))
        }
        return s
    }

    private var slowMs = 0L

    private fun anyMoving(s: VehicleState) =
        s.doors.values.any { it.moving } || s.windows.values.any { it.moving } || s.hood.moving || s.trunk.moving ||
            s.glovebox.moving || s.fuelFlap.moving || s.chargeFlap.moving || s.cngFlap.moving || s.sunroof.moving ||
            s.sunshade.moving || s.mirrorsFolded.moving

    private fun tick(dt: Long) {
        val before = _state.value
        slowMs += dt
        // Idle fast path: nothing in motion and no slow step due -> no allocation, no state comparison.
        if (slowMs < SLOW_TICK_MS && pendingDone.isEmpty() && !anyMoving(before)) return
        var s = before
        if (anyMoving(before)) s = s.copy(
            doors = s.doors.mapValues { step(it.value, dt, durations.getValue("door")) },
            windows = s.windows.mapValues { step(it.value, dt, durations.getValue("window")) },
            hood = step(s.hood, dt, durations.getValue("hood")), trunk = step(s.trunk, dt, durations.getValue("trunk")),
            glovebox = step(s.glovebox, dt, durations.getValue("glovebox")),
            fuelFlap = step(s.fuelFlap, dt, durations.getValue("flap")), chargeFlap = step(s.chargeFlap, dt, durations.getValue("flap")),
            cngFlap = step(s.cngFlap, dt, durations.getValue("flap")),
            sunroof = step(s.sunroof, dt, durations.getValue("sunroof")), sunshade = step(s.sunshade, dt, durations.getValue("sunshade")),
            mirrorsFolded = step(s.mirrorsFolded, dt, durations.getValue("mirrors")),
        )
        // Slow physics (cabin temperature, charging, driving) runs at 1 Hz and settles exactly, so an idle car stops
        // publishing new states: a value that only crept towards its target kept the whole cockpit redrawing 20×/s.
        if (slowMs >= SLOW_TICK_MS) { s = slowTick(s, slowMs); slowMs = 0 }
        if (s != before) _state.value = s
        // completion events
        if (pendingDone.isNotEmpty()) {
            val done = pendingDone.keys.filter { k -> panelOf(s, k)?.moving == false }
            for (k in done) pendingDone.remove(k)?.let { (en, hi) -> _events.tryEmit(SimEvent.MotionDone(k, en, hi)) }
        }
    }

    private fun panelOf(s: VehicleState, key: String): Panel? = when {
        key.startsWith("door.") -> s.doors[key.removePrefix("door.")]
        key.startsWith("window.") -> s.windows[key.removePrefix("window.")]
        key == "hood" -> s.hood; key == "trunk" -> s.trunk; key == "glovebox" -> s.glovebox
        key == "fuelFlap" -> s.fuelFlap; key == "chargeFlap" -> s.chargeFlap; key == "cngFlap" -> s.cngFlap
        key == "sunroof" -> s.sunroof; key == "sunshade" -> s.sunshade; key == "mirrors" -> s.mirrorsFolded
        else -> null
    }

    // ------------------------------------------------------------------ helpers
    private fun done(en: String, hi: String, focus: String? = null, route: String? = null) = Outcome(Status.DONE, en, hi, focus, route)
    private fun started(en: String, hi: String, focus: String? = null) = Outcome(Status.STARTED, en, hi, focus)
    private fun unsupported(en: String, hi: String) = Outcome(Status.UNSUPPORTED, en, hi)
    private fun rejected(en: String, hi: String) = Outcome(Status.REJECTED, en, hi)
    private fun needs(en: String, hi: String) = Outcome(Status.NEEDS_INFO, en, hi)
    private val notHandled = Outcome(Status.NOT_HANDLED, "", "")
    private fun movingBlock(what: String, whatHi: String) =
        if (!_state.value.parked) rejected("I can't move the $what while the car is moving.", "गाड़ी चलते समय $whatHi नहीं हिला सकती।") else null
    private fun set(f: (VehicleState) -> VehicleState) = _state.update(f)
    private fun pct(q: List<Quantity>): Double? = q.firstOrNull { it.unit == "percent" || it.unit == null }?.value
    private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else String.format(Locale.US, "%.1f", d)

    private fun movePanel(key: String, target: Float, en: String, hi: String, enDone: String, hiDone: String,
                          sel: (VehicleState) -> Panel, put: (VehicleState, Panel) -> VehicleState, focus: String?): Outcome {
        val cur = sel(_state.value)
        if (cur.target == target && !cur.moving) return done(enDone, hiDone, focus)
        set { put(it, sel(it).to(target)) }
        pendingDone[key] = enDone to hiDone
        return started(en, hi, focus)
    }

    // ------------------------------------------------------------------ dispatch
    fun dispatch(cmd: VehicleCommand): Outcome {
        val pt = profile.powertrain
        cmd.entry?.let { e ->
            if (e.pt.isNotEmpty() && "ALL" !in e.pt && pt.tag !in e.pt) {
                return unsupported("${profile.name} is a ${pt.label} vehicle, so that function isn't available.",
                    "${profile.name} एक ${pt.label} गाड़ी है, इसलिए यह फ़ंक्शन उपलब्ध नहीं है।")
            }
        }
        val i = cmd.intent
        return when {
            i.startsWith("body.") || i.startsWith("cng.fill_flap") -> body(cmd)
            i.startsWith("window.") -> windows(cmd)
            i.startsWith("mirror.") -> mirrors(cmd)
            i.startsWith("light.") || i.startsWith("wiper.") || i.startsWith("washer.") -> lightsWipers(cmd)
            i.startsWith("cabin.") -> cabin(cmd)
            i.startsWith("hvac.") -> hvac(cmd)
            i.startsWith("seat.") || i.startsWith("steering.") -> seats(cmd)
            i.startsWith("ev.") || i.startsWith("ice.") || i.startsWith("diesel.") || i.startsWith("hybrid.") || i.startsWith("cng.") -> energy(cmd)
            i.startsWith("status.") || i.startsWith("trip.") -> status(cmd)
            i.startsWith("security.") -> security(cmd)
            i.startsWith("sim.") -> scenario(cmd)
            i.startsWith("comfort.") -> comfort(cmd)
            else -> notHandled
        }.let { if (it.status == Status.NOT_HANDLED) generic(cmd) else it }
    }

    // ---------------------------------------------------------------- body & access
    private fun body(c: VehicleCommand): Outcome {
        val i = c.intent
        val open = i.endsWith(".open"); val close = i.endsWith(".close")
        val t = if (open) 1f else 0f
        fun openWord(hi: Boolean) = if (hi) (if (open) "खोल रही हूँ" else "बंद कर रही हूँ") else (if (open) "Opening" else "Closing")
        fun doneWord(hi: Boolean) = if (hi) (if (open) "खुल गया" else "बंद हो गया") else (if (open) "is open" else "is closed")
        when {
            i == "body.door.open" || i == "body.door.close" -> {
                movingBlock("doors", "दरवाज़े")?.let { if (open) return it }
                val targets = physical(c.zone)
                if (targets.isEmpty()) return needs("Which door?", "कौन सा दरवाज़ा?")
                val s = _state.value
                if (open && s.doorLocks.filterKeys { it in targets }.values.any { it }) {
                    set { st -> st.copy(doorLocks = st.doorLocks.mapValues { (k, v) -> if (k in targets) false else v }) }
                }
                for (p in targets) {
                    set { st -> st.copy(doors = st.doors + (p to st.doors.getValue(p).to(t))) }
                    pendingDone["door.$p"] = "${doorName(p, false).cap()} ${doneWord(false)}." to "${doorName(p, true)} ${doneWord(true)}।"
                }
                val en = if (targets.size == 4) "${openWord(false)} all doors" else "${openWord(false)} the ${targets.joinToString(" and ") { doorName(it, false) }}"
                val hi = if (targets.size == 4) "सभी दरवाज़े ${openWord(true)}" else "${targets.joinToString(" और ") { doorName(it, true) }} ${openWord(true)}"
                return started("$en (simulated).", "$hi।", if (targets.size == 1) "door.${targets[0]}" else "home")
            }
            i == "body.lock.lock" || i == "body.lock.unlock" -> {
                val lock = i.endsWith(".lock")
                val targets = physical(c.zone ?: "all").ifEmpty { VehicleState.PHYS }
                if (lock && _state.value.doors.filterKeys { it in targets }.values.any { it.isOpen }) {
                    return rejected("A door is open. Close it first, then I'll lock.", "एक दरवाज़ा खुला है। पहले उसे बंद करें।")
                }
                set { st -> st.copy(doorLocks = st.doorLocks.mapValues { (k, v) -> if (k in targets) lock else v }) }
                val all = targets.size == 4
                return done(
                    if (lock) (if (all) "Car locked." else "${doorName(targets[0], false).cap()} locked.") else (if (all) "Car unlocked." else "${doorName(targets[0], false).cap()} unlocked."),
                    if (lock) (if (all) "गाड़ी लॉक कर दी।" else "${doorName(targets[0], true)} लॉक कर दिया।") else (if (all) "गाड़ी अनलॉक कर दी।" else "${doorName(targets[0], true)} अनलॉक कर दिया।"),
                    "home")
            }
            i == "body.trunk.open" || i == "body.trunk.close" -> {
                movingBlock("tailgate", "डिक्की")?.let { if (open) return it }
                val powered = profile.has(Feature.POWER_TAILGATE)
                val note = if (powered) "" else " (manual tailgate, shown as a simulation)"
                return movePanel("trunk", t, "${openWord(false)} the boot$note.", "डिक्की ${openWord(true)}।",
                    "Boot ${doneWord(false)}.", "डिक्की ${doneWord(true)}।", { it.trunk }, { s, p -> s.copy(trunk = p) }, "trunk")
            }
            i == "body.frunk.open" || i == "body.frunk.close" -> {
                if (!profile.has(Feature.FRUNK)) return unsupported("This vehicle doesn't have a front trunk.", "इस गाड़ी में फ्रंक नहीं है।")
                movingBlock("front trunk", "फ्रंक")?.let { if (open) return it }
                return movePanel("hood", t, "${openWord(false)} the front trunk.", "फ्रंक ${openWord(true)}।",
                    "Front trunk ${doneWord(false)}.", "फ्रंक ${doneWord(true)}।", { it.hood }, { s, p -> s.copy(hood = p) }, "hood")
            }
            i == "body.hood.open" || i == "body.hood.close" -> {
                movingBlock("bonnet", "बोनट")?.let { if (open) return it }
                return movePanel("hood", t, "${if (open) "Releasing" else "Closing"} the bonnet (simulated).", "बोनट ${openWord(true)}।",
                    "Bonnet ${doneWord(false)}.", "बोनट ${doneWord(true)}।", { it.hood }, { s, p -> s.copy(hood = p) }, "hood")
            }
            i.startsWith("body.fuel_flap.") -> {
                if (!profile.powertrain.liquidFuel) return unsupported("This is an electric vehicle, there is no fuel lid.", "यह इलेक्ट्रिक गाड़ी है, इसमें फ्यूल ढक्कन नहीं है।")
                return movePanel("fuelFlap", t, "${openWord(false)} the fuel lid.", "फ्यूल ढक्कन ${openWord(true)}।",
                    "Fuel lid ${doneWord(false)}.", "फ्यूल ढक्कन ${doneWord(true)}।", { it.fuelFlap }, { s, p -> s.copy(fuelFlap = p) }, "home")
            }
            i.startsWith("body.charge_flap.") -> {
                if (!profile.powertrain.plugIn) return unsupported("This vehicle has no charging port.", "इस गाड़ी में चार्जिंग पोर्ट नहीं है।")
                return movePanel("chargeFlap", t, "${openWord(false)} the charge port.", "चार्जिंग पोर्ट ${openWord(true)}।",
                    "Charge port ${doneWord(false)}.", "चार्जिंग पोर्ट ${doneWord(true)}।", { it.chargeFlap }, { s, p -> s.copy(chargeFlap = p) }, "rear")
            }
            i.startsWith("cng.fill_flap.") -> {
                if (!profile.powertrain.hasCng) return unsupported("This vehicle doesn't run on CNG.", "यह गाड़ी सीएनजी पर नहीं चलती।")
                return movePanel("cngFlap", t, "${openWord(false)} the CNG fill flap.", "सीएनजी ढक्कन ${openWord(true)}।",
                    "CNG fill flap ${doneWord(false)}.", "सीएनजी ढक्कन ${doneWord(true)}।", { it.cngFlap }, { s, p -> s.copy(cngFlap = p) }, "home")
            }
            i.startsWith("body.glovebox.") -> movePanel("glovebox", t, "${openWord(false)} the glovebox.", "ग्लवबॉक्स ${openWord(true)}।",
                "Glovebox ${doneWord(false)}.", "ग्लवबॉक्स ${doneWord(true)}।", { it.glovebox }, { s, p -> s.copy(glovebox = p) }, null).let { return it }
            i.startsWith("body.sunroof.") -> {
                if (!profile.has(Feature.SUNROOF)) return unsupported("This vehicle doesn't have a sunroof.", "इस गाड़ी में सनरूफ नहीं है।")
                val target = pct(c.quantities)?.let { (it / 100).toFloat() } ?: t
                return movePanel("sunroof", target, "${openWord(false)} the sunroof.", "सनरूफ ${openWord(true)}।",
                    "Sunroof ${doneWord(false)}.", "सनरूफ ${doneWord(true)}।", { it.sunroof }, { s, p -> s.copy(sunroof = p) }, "top")
            }
            i.startsWith("body.sunshade.") -> {
                if (!profile.has(Feature.SUNROOF)) return unsupported("This vehicle doesn't have a sunshade.", "इस गाड़ी में सनशेड नहीं है।")
                return movePanel("sunshade", t, "${openWord(false)} the sunshade.", "सनशेड ${openWord(true)}।",
                    "Sunshade ${doneWord(false)}.", "सनशेड ${doneWord(true)}।", { it.sunshade }, { s, p -> s.copy(sunshade = p) }, "top")
            }
            i.startsWith("body.sliding_") -> if (profile.body != BodyType.MPV) return unsupported("This vehicle has no sliding doors.", "इस गाड़ी में स्लाइडिंग दरवाज़े नहीं हैं।")
            i.startsWith("body.tailgate_lower") -> return unsupported("This vehicle has no drop-down tailgate.", "इस गाड़ी में यह टेलगेट नहीं है।")
            i.startsWith("body.child_lock.") -> { set { it.copy(childLock = i.endsWith(".on")) }
                return done(if (i.endsWith(".on")) "Child locks on for the rear doors." else "Child locks off.", if (i.endsWith(".on")) "पीछे के दरवाज़ों पर चाइल्ड लॉक चालू।" else "चाइल्ड लॉक बंद।") }
            i.startsWith("body.window_lock.") -> { set { it.copy(windowLock = i.endsWith(".on")) }
                return done(if (i.endsWith(".on")) "Passenger window switches locked." else "Window lock off.", if (i.endsWith(".on")) "विंडो लॉक चालू।" else "विंडो लॉक बंद।") }
            i == "body.door.get" || i == "body.lock.get" || i == "body.trunk.get" -> {
                val s = _state.value
                val open = s.doors.filterValues { it.isOpen }.keys
                val en = buildString {
                    append(if (s.locked) "The car is locked. " else "The car is unlocked. ")
                    append(if (open.isEmpty()) "All doors are closed" else "Open: ${open.joinToString { doorName(it, false) }}")
                    append(if (s.trunk.isOpen) ", and the boot is open." else ".")
                }
                val hi = buildString {
                    append(if (s.locked) "गाड़ी लॉक है। " else "गाड़ी अनलॉक है। ")
                    append(if (open.isEmpty()) "सभी दरवाज़े बंद हैं" else "खुले: ${open.joinToString { doorName(it, true) }}")
                    append(if (s.trunk.isOpen) ", और डिक्की खुली है।" else "।")
                }
                return done(en, hi, "home")
            }
            i == "body.horn" -> return done("Horn sounded (simulated).", "हॉर्न बजाया (सिमुलेशन)।")
            i == "body.flash" || i == "body.locate" -> {
                scope.launch { repeat(3) { set { s -> s.copy(lights = s.lights.copy(hazard = true)) }; delay(500); set { s -> s.copy(lights = s.lights.copy(hazard = false)) }; delay(300) } }
                return done("Flashing the lights.", "लाइट फ्लैश कर रही हूँ।", "lights")
            }
        }
        return notHandled
    }

    // ---------------------------------------------------------------- windows & mirrors
    private fun windows(c: VehicleCommand): Outcome {
        val i = c.intent
        if (i == "window.status.get") {
            val open = _state.value.windows.filterValues { it.isOpen }
            return done(if (open.isEmpty()) "All windows are closed." else open.entries.joinToString(". ") { "${windowName(it.key, false).cap()} ${(it.value.pos * 100).roundToInt()}% open" } + ".",
                if (open.isEmpty()) "सभी खिड़कियाँ बंद हैं।" else open.entries.joinToString("। ") { "${windowName(it.key, true)} ${(it.value.pos * 100).roundToInt()}% खुली" } + "।")
        }
        val targets = physical(c.zone)
        if (targets.isEmpty()) return needs("Which window?", "कौन सी खिड़की?")
        val s = _state.value
        val q = pct(c.quantities)
        val target: (String) -> Float = { p ->
            val cur = s.windows.getValue(p).pos
            when {
                i.endsWith(".open") || i == "window.lower" -> 1f
                i.endsWith(".close") || i == "window.raise" -> 0f
                i == "window.vent" -> 0.15f
                i == "window.stop" -> cur
                i == "window.relative" -> (cur + ((q ?: 20.0) / 100).toFloat()).coerceIn(0f, 1f)
                i.endsWith(".set") -> ((q ?: 50.0) / 100).toFloat()
                else -> cur
            }
        }
        if (i.endsWith(".set") && q != null && (q < 0 || q > 100)) return rejected("Window position must be between 0 and 100 percent.", "खिड़की 0 से 100 प्रतिशत के बीच ही हो सकती है।")
        for (p in targets) {
            val tv = target(p)
            set { st -> st.copy(windows = st.windows + (p to if (i == "window.stop") Panel(st.windows.getValue(p).pos, st.windows.getValue(p).pos) else st.windows.getValue(p).to(tv))) }
            val pctTxt = (tv * 100).roundToInt()
            pendingDone["window.$p"] = when (pctTxt) {
                0 -> "${windowName(p, false).cap()} is closed." to "${windowName(p, true)} बंद हो गई।"
                100 -> "${windowName(p, false).cap()} is fully open." to "${windowName(p, true)} पूरी खुल गई।"
                else -> "${windowName(p, false).cap()} is $pctTxt% open." to "${windowName(p, true)} $pctTxt% खुली है।"
            }
        }
        val names = if (targets.size == 4) "all windows" else targets.joinToString(" and ") { windowName(it, false) }
        val namesHi = if (targets.size == 4) "सभी खिड़कियाँ" else targets.joinToString(" और ") { windowName(it, true) }
        val tv = target(targets[0])
        return when {
            i == "window.stop" -> done("Stopped.", "रोक दिया।")
            tv == 0f -> started("Closing $names.", "$namesHi बंद कर रही हूँ।")
            tv == 1f -> started("Opening $names.", "$namesHi खोल रही हूँ।")
            else -> started("Moving $names to ${(tv * 100).roundToInt()}%.", "$namesHi ${(tv * 100).roundToInt()}% पर कर रही हूँ।")
        }
    }

    private fun mirrors(c: VehicleCommand): Outcome {
        val i = c.intent
        return when {
            i == "mirror.fold" || i == "mirror.unfold" -> {
                if (!profile.has(Feature.POWER_FOLD_MIRRORS)) return unsupported("This vehicle's mirrors fold manually.", "इस गाड़ी के मिरर हाथ से मुड़ते हैं।")
                val fold = i == "mirror.fold"
                movePanel("mirrors", if (fold) 1f else 0f, if (fold) "Folding the mirrors." else "Unfolding the mirrors.", if (fold) "मिरर मोड़ रही हूँ।" else "मिरर खोल रही हूँ।",
                    if (fold) "Mirrors folded." else "Mirrors unfolded.", if (fold) "मिरर मुड़ गए।" else "मिरर खुल गए।", { it.mirrorsFolded }, { s, p -> s.copy(mirrorsFolded = p) }, "home")
            }
            i.startsWith("mirror.heat.") -> { set { it.copy(mirrorHeat = i.endsWith(".on")) }
                done(if (i.endsWith(".on")) "Mirror heating on." else "Mirror heating off.", if (i.endsWith(".on")) "मिरर हीटिंग चालू।" else "मिरर हीटिंग बंद।") }
            i == "mirror.status.get" -> done(if (_state.value.mirrorsFolded.isOpen) "Mirrors are folded." else "Mirrors are unfolded.", if (_state.value.mirrorsFolded.isOpen) "मिरर मुड़े हुए हैं।" else "मिरर खुले हैं।")
            else -> notHandled
        }
    }

    // ---------------------------------------------------------------- lights & wipers
    private fun lightsWipers(c: VehicleCommand): Outcome {
        val i = c.intent
        val on = i.endsWith(".on")
        fun lights(f: (Lights) -> Lights) = set { it.copy(lights = f(it.lights)) }
        fun wipers(f: (Wipers) -> Wipers) = set { it.copy(wipers = f(it.wipers)) }
        return when {
            i == "light.headlights.on" || i == "light.low_beam.on" -> { lights { it.copy(head = HeadLights.LOW) }; done("Headlights on.", "हेडलाइट चालू।", "lights") }
            i == "light.headlights.off" || i == "light.low_beam.off" -> { lights { it.copy(head = HeadLights.OFF) }; done("Headlights off.", "हेडलाइट बंद।", "lights") }
            i == "light.high_beam.on" -> { lights { it.copy(head = HeadLights.HIGH) }; done("High beam on.", "हाई बीम चालू।", "lights") }
            i == "light.high_beam.off" -> { lights { it.copy(head = HeadLights.LOW) }; done("High beam off.", "हाई बीम बंद।", "lights") }
            i.startsWith("light.auto_headlights.") -> { lights { it.copy(head = if (on) HeadLights.AUTO else HeadLights.LOW) }; done(if (on) "Auto headlights on." else "Auto headlights off.", if (on) "ऑटो हेडलाइट चालू।" else "ऑटो हेडलाइट बंद।", "lights") }
            i.startsWith("light.drl.") -> { lights { it.copy(drl = on) }; done(if (on) "Daytime running lights on." else "Daytime running lights off.", if (on) "डीआरएल चालू।" else "डीआरएल बंद।", "lights") }
            i.startsWith("light.front_fog.") -> { lights { it.copy(fogFront = on) }; done(if (on) "Front fog lamps on." else "Front fog lamps off.", if (on) "आगे की फॉग लाइट चालू।" else "आगे की फॉग लाइट बंद।", "lights") }
            i.startsWith("light.rear_fog.") -> { lights { it.copy(fogRear = on) }; done(if (on) "Rear fog lamp on." else "Rear fog lamp off.", if (on) "पीछे की फॉग लाइट चालू।" else "पीछे की फॉग लाइट बंद।", "rear") }
            i.startsWith("light.hazard.") -> { lights { it.copy(hazard = on) }; done(if (on) "Hazard lights on." else "Hazard lights off.", if (on) "हैज़र्ड लाइट चालू।" else "हैज़र्ड लाइट बंद।", "lights") }
            i.startsWith("light.left_indicator.") -> { lights { it.copy(left = on, right = false) }; done(if (on) "Left indicator on." else "Left indicator off.", if (on) "बायाँ इंडिकेटर चालू।" else "बायाँ इंडिकेटर बंद।", "lights") }
            i.startsWith("light.right_indicator.") -> { lights { it.copy(right = on, left = false) }; done(if (on) "Right indicator on." else "Right indicator off.", if (on) "दायाँ इंडिकेटर चालू।" else "दायाँ इंडिकेटर बंद।", "lights") }
            i.startsWith("light.auto_high.") -> { lights { it.copy(autoHigh = on) }; done(if (on) "Auto high beam on." else "Auto high beam off.", if (on) "ऑटो हाई बीम चालू।" else "ऑटो हाई बीम बंद।", "lights") }
            i == "light.light_show.on" -> {
                if (!_state.value.parked) return rejected("Light show runs only when parked.", "लाइट शो सिर्फ़ पार्क में चलता है।")
                scope.launch {
                    repeat(6) { k -> lights { it.copy(head = if (k % 2 == 0) HeadLights.HIGH else HeadLights.OFF, left = k % 2 == 0, right = k % 2 == 1) }; delay(420) }
                    lights { it.copy(head = HeadLights.AUTO, left = false, right = false) }
                }
                done("Starting the light show.", "लाइट शो शुरू।", "lights")
            }
            i == "light.status.get" -> { val l = _state.value.lights
                done("Headlights ${l.head.name.lowercase()}, hazards ${if (l.hazard) "on" else "off"}.", "हेडलाइट ${l.head.name.lowercase()}, हैज़र्ड ${if (l.hazard) "चालू" else "बंद"}।", "lights") }
            i.startsWith("wiper.rear.") || i == "washer.rear.spray" -> {
                if (!profile.has(Feature.REAR_WIPER)) return unsupported("This vehicle has no rear wiper.", "इस गाड़ी में पीछे का वाइपर नहीं है।")
                val active = !(i.endsWith(".off"))
                wipers { it.copy(rear = active && !i.endsWith(".single") && i != "washer.rear.spray") }
                done(if (active) "Rear wiper ${i.substringAfterLast('.').replace("_", " ")}." else "Rear wiper off.", if (active) "पीछे का वाइपर चालू।" else "पीछे का वाइपर बंद।", "rear")
            }
            i.startsWith("wiper.front.") -> {
                val mode = when (i.substringAfterLast('.')) {
                    "on", "low" -> WiperMode.LOW; "high" -> WiperMode.HIGH; "intermittent" -> WiperMode.INTERMITTENT
                    "auto" -> WiperMode.AUTO; "off" -> WiperMode.OFF; else -> null
                }
                if (mode == null) {
                    wipers { it.copy(front = WiperMode.LOW) }
                    scope.launch { delay(1600); wipers { it.copy(front = WiperMode.OFF) } }
                    return done("Single wipe.", "एक बार वाइप किया।")
                }
                wipers { it.copy(front = mode) }
                val en = if (mode == WiperMode.OFF) "Wipers off, parked." else "Front wipers ${mode.name.lowercase()}."
                val hi = if (mode == WiperMode.OFF) "वाइपर बंद।" else "आगे के वाइपर ${when (mode) { WiperMode.HIGH -> "तेज़"; WiperMode.LOW -> "धीमे"; WiperMode.AUTO -> "ऑटो"; else -> "रुक-रुक कर" }} मोड में।"
                done(en, hi)
            }
            i == "washer.front.spray" -> {
                wipers { it.copy(front = WiperMode.LOW) }
                scope.launch { delay(2500); wipers { it.copy(front = WiperMode.OFF) } }
                done("Washing the windscreen.", "शीशे पर पानी छिड़क रही हूँ।")
            }
            i == "wiper.interval.set" -> done("Wiper interval set.", "वाइपर इंटरवल सेट।")
            else -> notHandled
        }
    }

    // ---------------------------------------------------------------- cabin lighting
    private val THEMES = mapOf("ocean" to "#2EC4D6", "sunset" to "#FF7A45", "relax" to "#9B59B6")
    private fun cabin(c: VehicleCommand): Outcome {
        val i = c.intent
        if (!profile.has(Feature.AMBIENT) && (i.contains("ambient") || i.contains(".theme.") || i.contains("color") || i.contains("brightness"))) {
            return unsupported("This vehicle doesn't have ambient lighting.", "इस गाड़ी में एम्बिएंट लाइट नहीं है।")
        }
        fun amb(f: (Ambient) -> Ambient) = set { it.copy(ambient = f(it.ambient)) }
        return when {
            i == "cabin.light.ambient.on" -> { amb { it.copy(on = true) }; done("Ambient lighting on.", "एम्बिएंट लाइट चालू।") }
            i == "cabin.light.ambient.off" -> { amb { it.copy(on = false) }; done("Ambient lighting off.", "एम्बिएंट लाइट बंद।") }
            i.startsWith("cabin.color.") -> {
                val col = c.color ?: return needs("Which colour would you like?", "कौन सा रंग चाहिए?")
                amb { it.copy(on = true, color = col, theme = "Custom") }
                done("Ambient lighting set to ${colorName(col, false)}.", "एम्बिएंट लाइट ${colorName(col, true)} कर दी।")
            }
            i.startsWith("cabin.brightness.") -> {
                val b = pct(c.quantities)?.roundToInt()?.coerceIn(0, 100) ?: return needs("What brightness, in percent?", "कितनी ब्राइटनेस, प्रतिशत में?")
                amb { it.copy(on = true, brightness = b) }
                done("Ambient brightness $b%.", "एम्बिएंट ब्राइटनेस $b%।")
            }
            i.startsWith("cabin.theme.") -> {
                val name = i.substringAfterLast('.')
                val col = THEMES[name] ?: _state.value.ambient.color
                amb { it.copy(on = true, color = col, theme = name.cap()) }
                done("${name.cap()} lighting theme on.", "${name.cap()} लाइटिंग थीम चालू।")
            }
            i.startsWith("cabin.light.") -> {
                val zone = i.removePrefix("cabin.light.").substringBefore('.').replace('_', ' ')
                val on = i.endsWith(".on")
                set { it.copy(generic = it.generic + ("cabin.light.$zone" to on.toString())) }
                done("${zone.cap()} lights ${if (on) "on" else "off"}.", "$zone लाइट ${if (on) "चालू" else "बंद"}।")
            }
            else -> notHandled
        }
    }

    fun colorName(hex: String, hi: Boolean): String = when (hex.uppercase()) {
        "#3D7BFF" -> if (hi) "नीली" else "blue"; "#FF3B3B" -> if (hi) "लाल" else "red"; "#2ECC71" -> if (hi) "हरी" else "green"
        "#9B59B6" -> if (hi) "बैंगनी" else "purple"; "#F5F5F0" -> if (hi) "सफ़ेद" else "white"; "#FFB000" -> if (hi) "नारंगी" else "amber"
        "#FF6FA8" -> if (hi) "गुलाबी" else "pink"; "#FFE14D" -> if (hi) "पीली" else "yellow"; "#2EC4D6" -> if (hi) "आसमानी" else "cyan"
        else -> hex
    }

    // ---------------------------------------------------------------- climate
    private fun hvac(c: VehicleCommand): Outcome {
        val i = c.intent
        val on = i.endsWith(".on")
        fun h(f: (Hvac) -> Hvac) = set { it.copy(hvac = f(it.hvac)) }
        val cur = _state.value.hvac
        val q = c.quantities.firstOrNull()?.value
        fun clampT(t: Double) = t.coerceIn(Hvac.MIN_T, Hvac.MAX_T)
        return when {
            i.startsWith("hvac.ac.") -> { h { it.copy(ac = on, power = it.power || on) }; done(if (on) "AC on." else "AC off.", if (on) "एसी चालू।" else "एसी बंद।") }
            i.startsWith("hvac.climate.") -> { h { it.copy(power = on) }; done(if (on) "Climate on." else "Climate off.", if (on) "क्लाइमेट चालू।" else "क्लाइमेट बंद।") }
            i.startsWith("hvac.heater.") -> {
                h { if (on) it.copy(power = true, ac = false, tempDriver = clampT(maxOf(it.tempDriver, 26.0)), tempPassenger = clampT(maxOf(it.tempPassenger, 26.0))) else it.copy(tempDriver = 22.0, tempPassenger = 22.0) }
                done(if (on) "Heater on, set to 26 degrees." else "Heater off.", if (on) "हीटर चालू, 26 डिग्री पर।" else "हीटर बंद।")
            }
            i.startsWith("hvac.auto.") -> { h { it.copy(auto = on, power = true) }; done(if (on) "Auto climate on." else "Auto climate off.", if (on) "ऑटो क्लाइमेट चालू।" else "ऑटो क्लाइमेट बंद।") }
            i.startsWith("hvac.sync.") -> { h { it.copy(sync = on, tempPassenger = if (on) it.tempDriver else it.tempPassenger) }; done(if (on) "Temperatures synced." else "Sync off.", if (on) "तापमान सिंक कर दिया।" else "सिंक बंद।") }
            i.startsWith("hvac.recirc.") -> { h { it.copy(recirc = on) }; done(if (on) "Recirculation on." else "Fresh air mode.", if (on) "रीसर्कुलेशन चालू।" else "बाहर की ताज़ी हवा।") }
            i.startsWith("hvac.front_defrost.") -> { h { it.copy(defrostFront = on, power = true, airflow = if (on) Airflow.WINDSHIELD else Airflow.FACE) }; done(if (on) "Front defrost on." else "Front defrost off.", if (on) "आगे का डीफ्रॉस्ट चालू।" else "आगे का डीफ्रॉस्ट बंद।") }
            i.startsWith("hvac.rear_defrost.") -> { h { it.copy(defrostRear = on) }; done(if (on) "Rear defrost on." else "Rear defrost off.", if (on) "पीछे का डीफ्रॉस्ट चालू।" else "पीछे का डीफ्रॉस्ट बंद।") }
            i.startsWith("hvac.air_purifier.") -> {
                if (!profile.has(Feature.AIR_PURIFIER)) return unsupported("This vehicle has no air purifier.", "इस गाड़ी में एयर प्यूरीफायर नहीं है।")
                h { it.copy(purifier = on) }; done(if (on) "Air purifier on." else "Air purifier off.", if (on) "एयर प्यूरीफायर चालू।" else "एयर प्यूरीफायर बंद।")
            }
            i.startsWith("hvac.rear_climate.") -> {
                if (!profile.has(Feature.REAR_CLIMATE)) return unsupported("This vehicle has no rear climate zone.", "इस गाड़ी में पीछे का क्लाइमेट ज़ोन नहीं है।")
                h { it.copy(rearOn = on) }; done(if (on) "Rear climate on." else "Rear climate off.", if (on) "पीछे का क्लाइमेट चालू।" else "पीछे का क्लाइमेट बंद।")
            }
            i.startsWith("hvac.eco_climate.") -> { h { it.copy(eco = on) }; done(if (on) "Eco climate on." else "Eco climate off.", if (on) "इको क्लाइमेट चालू।" else "इको क्लाइमेट बंद।") }
            i.startsWith("hvac.precondition.") -> { h { it.copy(power = on) }; done(if (on) "Preconditioning the cabin." else "Preconditioning off.", if (on) "केबिन को पहले से तैयार कर रही हूँ।" else "प्रीकंडीशनिंग बंद।") }
            i == "hvac.temp.set" -> {
                val t = q ?: return needs("What temperature would you like?", "कितना तापमान रखूँ?")
                val tc = if (t > 40) (t - 32) * 5 / 9 else t
                if (tc < Hvac.MIN_T || tc > Hvac.MAX_T) return rejected("I can set between ${Hvac.MIN_T.toInt()} and ${Hvac.MAX_T.toInt()} degrees.", "तापमान ${Hvac.MIN_T.toInt()} से ${Hvac.MAX_T.toInt()} डिग्री के बीच ही हो सकता है।")
                when (c.zone) {
                    "driver" -> h { it.copy(power = true, tempDriver = tc, tempPassenger = if (it.sync) tc else it.tempPassenger) }
                    "passenger" -> h { it.copy(power = true, tempPassenger = tc, sync = false) }
                    "rear" -> h { it.copy(rearOn = true, tempRear = tc) }
                    else -> h { it.copy(power = true, tempDriver = tc, tempPassenger = tc) }
                }
                done("Temperature set to ${fmt(tc)} degrees.", "तापमान ${fmt(tc)} डिग्री कर दिया।")
            }
            i == "hvac.fan.set" -> {
                val f = q?.roundToInt() ?: return needs("Which fan level, 1 to ${Hvac.MAX_FAN}?", "पंखा कौन से लेवल पर, 1 से ${Hvac.MAX_FAN}?")
                if (f < 0 || f > Hvac.MAX_FAN) return rejected("Fan levels go from 1 to ${Hvac.MAX_FAN}.", "पंखे के लेवल 1 से ${Hvac.MAX_FAN} तक हैं।")
                h { it.copy(power = true, fan = f, auto = false) }; done("Fan set to $f.", "पंखा लेवल $f पर।")
            }
            i.startsWith("hvac.mode.") -> {
                val m = i.substringAfterLast('.')
                h {
                    when (m) {
                        "face" -> it.copy(airflow = Airflow.FACE); "feet" -> it.copy(airflow = Airflow.FEET); "glass" -> it.copy(airflow = Airflow.WINDSHIELD)
                        "mixed" -> it.copy(airflow = Airflow.FACE_FEET); "fresh" -> it.copy(recirc = false)
                        "max_cool" -> it.copy(power = true, ac = true, tempDriver = Hvac.MIN_T, tempPassenger = Hvac.MIN_T, fan = Hvac.MAX_FAN, recirc = true)
                        "max_heat" -> it.copy(power = true, ac = false, tempDriver = Hvac.MAX_T, tempPassenger = Hvac.MAX_T, fan = Hvac.MAX_FAN)
                        else -> it
                    }
                }
                done("Climate: ${m.replace('_', ' ')}.", "क्लाइमेट: ${m.replace('_', ' ')}।")
            }
            i == "hvac.relative.cooler" || i == "hvac.relative.warmer" -> {
                val d = (q ?: 2.0) * (if (i.endsWith("cooler")) -1 else 1)
                val nt = clampT(cur.tempDriver + d)
                h { it.copy(power = true, tempDriver = nt, tempPassenger = clampT(it.tempPassenger + d)) }
                done("Set to ${fmt(nt)} degrees.", "तापमान ${fmt(nt)} डिग्री कर दिया।")
            }
            i == "hvac.relative.fan_up" || i == "hvac.relative.fan_down" -> {
                val nf = (cur.fan + if (i.endsWith("up")) 1 else -1).coerceIn(1, Hvac.MAX_FAN)
                h { it.copy(power = true, fan = nf, auto = false) }; done("Fan $nf.", "पंखा लेवल $nf।")
            }
            i == "hvac.actual_temp.get" -> done("It's ${fmt(Math.round(cur.cabinTemp * 10) / 10.0)} degrees inside, set to ${fmt(cur.tempDriver)}.", "अंदर ${fmt(Math.round(cur.cabinTemp * 10) / 10.0)} डिग्री है, सेट ${fmt(cur.tempDriver)} पर है।")
            i == "hvac.outside_temp.get" -> done("It's ${fmt(cur.outsideTemp)} degrees outside.", "बाहर ${fmt(cur.outsideTemp)} डिग्री है।")
            i == "hvac.fan.get" -> done("Fan is at level ${cur.fan}.", "पंखा लेवल ${cur.fan} पर है।")
            i == "hvac.air_quality.get" -> if (profile.has(Feature.AIR_PURIFIER)) done("Cabin air quality is good, PM2.5 at 18 (simulated sensor).", "केबिन की हवा अच्छी है, PM2.5 18 (सिमुलेटेड सेंसर)।") else unsupported("This vehicle has no air-quality sensor.", "इस गाड़ी में एयर क्वालिटी सेंसर नहीं है।")
            i == "hvac.humidity.get" -> done("Cabin humidity is 48 percent (simulated).", "केबिन में नमी 48 प्रतिशत है (सिमुलेशन)।")
            i == "hvac.filter.get" -> unsupported("Cabin filter life isn't reported by this vehicle profile.", "इस प्रोफ़ाइल में फ़िल्टर की जानकारी उपलब्ध नहीं है।")
            else -> notHandled
        }
    }

    // ---------------------------------------------------------------- seats & steering
    private fun seatKey(zone: String?): String? = when (zone) {
        "driver" -> "driver"; "passenger", "front_passenger" -> "passenger"; "rear_left" -> "rear_left"; "rear_right" -> "rear_right"
        else -> null
    }
    private fun seatName(k: String, hi: Boolean) = when (k) {
        "driver" -> if (hi) "ड्राइवर सीट" else "driver seat"; "passenger" -> if (hi) "पैसेंजर सीट" else "passenger seat"
        "rear_left" -> if (hi) "पीछे बाईं सीट" else "rear left seat"; else -> if (hi) "पीछे दाईं सीट" else "rear right seat"
    }

    private fun seats(c: VehicleCommand): Outcome {
        val i = c.intent
        val on = i.endsWith(".on")
        if (i.startsWith("steering.")) {
            return when {
                i.startsWith("steering.heat.") -> {
                    if (!profile.has(Feature.HEATED_STEERING)) return unsupported("This vehicle doesn't have a heated steering wheel.", "इस गाड़ी में हीटेड स्टीयरिंग नहीं है।")
                    set { it.copy(steeringHeat = if (on) 2 else 0) }; done(if (on) "Steering wheel heating on." else "Steering wheel heating off.", if (on) "स्टीयरिंग हीटिंग चालू।" else "स्टीयरिंग हीटिंग बंद।")
                }
                else -> done("Steering column adjusted (simulated).", "स्टीयरिंग एडजस्ट कर दिया (सिमुलेशन)।")
            }
        }
        if (i == "seat.memory.save" || i == "seat.memory.recall" || i == "seat.memory.easy_entry" || i == "seat.memory.stop") {
            return when (i) {
                "seat.memory.save" -> done("Saved your seat position to this profile.", "आपकी सीट पोज़िशन प्रोफ़ाइल में सेव कर दी।")
                "seat.memory.recall" -> { set { it.copy(seats = it.seats + ("driver" to Seat())) }; done("Restored your saved seat position.", "सेव की हुई सीट पोज़िशन लगा दी।") }
                "seat.memory.easy_entry" -> { set { s -> s.copy(seats = s.seats + ("driver" to s.seats.getValue("driver").copy(slide = 5f, height = 10f))) }; done("Easy entry: seat moved back.", "ईज़ी एंट्री: सीट पीछे कर दी।") }
                else -> done("Seat movement stopped.", "सीट रोक दी।")
            }
        }
        val key = seatKey(c.zone) ?: when {
            i.startsWith("seat.fold") || i.startsWith("seat.unfold") -> null
            else -> return needs("Which seat, driver or passenger?", "कौन सी सीट, ड्राइवर या पैसेंजर?")
        }
        if (i == "seat.fold" || i == "seat.unfold") {
            if (!_state.value.parked) return rejected("Rear seats fold only when parked.", "पीछे की सीटें सिर्फ़ पार्क में मोड़ी जा सकती हैं।")
            val keys = when (c.zone) { "rear_left" -> listOf("rear_left"); "rear_right" -> listOf("rear_right"); else -> listOf("rear_left", "rear_right") }
            set { s -> s.copy(seats = s.seats.mapValues { (k, v) -> if (k in keys) v.copy(folded = i == "seat.fold") else v }) }
            return done(if (i == "seat.fold") "Rear seats folded." else "Rear seats up.", if (i == "seat.fold") "पीछे की सीटें मोड़ दीं।" else "पीछे की सीटें खड़ी कर दीं।")
        }
        val k = key!!
        if (k.startsWith("rear") && (i.contains(".heat.") && !profile.has(Feature.REAR_SEAT_HEAT) || i.contains(".vent.") || i.contains(".massage."))) {
            return unsupported("The ${seatName(k, false)} doesn't have that function.", "${seatName(k, true)} में यह सुविधा नहीं है।")
        }
        if (i.contains(".vent.") && !profile.has(Feature.SEAT_VENT)) return unsupported("This vehicle doesn't have ventilated seats.", "इस गाड़ी में वेंटिलेटेड सीट नहीं है।")
        if (i.contains(".massage.") && !profile.has(Feature.SEAT_MASSAGE)) return unsupported("This vehicle doesn't have massage seats.", "इस गाड़ी में मसाज सीट नहीं है।")
        val q = c.quantities.firstOrNull()?.value
        val seat = _state.value.seats.getValue(k)
        fun upd(f: (Seat) -> Seat) = set { s -> s.copy(seats = s.seats + (k to f(s.seats.getValue(k)))) }
        val n = seatName(k, false); val nh = seatName(k, true)
        val step = 15f
        return when (i) {
            "seat.forward" -> { if (k == "driver") movingBlock("seat", "सीट")?.let { return it }; upd { it.copy(slide = (it.slide + step).coerceAtMost(100f)) }; done("Moved the $n forward.", "$nh आगे कर दी।", "home") }
            "seat.back" -> { if (k == "driver") movingBlock("seat", "सीट")?.let { return it }; upd { it.copy(slide = (it.slide - step).coerceAtLeast(0f)) }; done("Moved the $n back.", "$nh पीछे कर दी।", "home") }
            "seat.raise" -> { upd { it.copy(height = (it.height + step).coerceAtMost(100f)) }; done("Raised the $n.", "$nh ऊपर कर दी।") }
            "seat.lower" -> { upd { it.copy(height = (it.height - step).coerceAtLeast(0f)) }; done("Lowered the $n.", "$nh नीचे कर दी।") }
            "seat.recline_more" -> { upd { it.copy(recline = (it.recline + step).coerceAtMost(100f)) }; done("Reclined the $n.", "$nh की पीठ पीछे कर दी।") }
            "seat.upright" -> { upd { it.copy(recline = (it.recline - step).coerceAtLeast(0f)) }; done("Made the $n more upright.", "$nh सीधी कर दी।") }
            "seat.slide.set", "seat.height.set", "seat.recline.set", "seat.tilt.set", "seat.lumbar.set", "seat.headrest.set" -> {
                val v = (q ?: return needs("To what percent?", "कितने प्रतिशत पर?")).toFloat().coerceIn(0f, 100f)
                val axis = i.removePrefix("seat.").substringBefore('.')
                upd { when (axis) { "slide" -> it.copy(slide = v); "height" -> it.copy(height = v); "recline" -> it.copy(recline = v); "tilt" -> it.copy(tilt = v); "lumbar" -> it.copy(lumbar = v); else -> it.copy(headrest = v) } }
                done("$n $axis set to ${v.roundToInt()}%.".cap(), "$nh का $axis ${v.roundToInt()}% कर दिया।")
            }
            "seat.heat.on", "seat.heat.off", "seat.heat.set" -> {
                val lvl = if (i.endsWith(".off")) 0 else (q?.roundToInt() ?: 2).coerceIn(1, 3)
                upd { it.copy(heat = lvl) }
                done(if (lvl == 0) "${n.cap()} heating off." else "${n.cap()} heating level $lvl.", if (lvl == 0) "$nh हीटिंग बंद।" else "$nh हीटिंग लेवल $lvl।")
            }
            "seat.vent.on", "seat.vent.off", "seat.vent.set" -> {
                val lvl = if (i.endsWith(".off")) 0 else (q?.roundToInt() ?: 2).coerceIn(1, 3)
                upd { it.copy(vent = lvl) }
                done(if (lvl == 0) "${n.cap()} ventilation off." else "${n.cap()} ventilation level $lvl.", if (lvl == 0) "$nh वेंटिलेशन बंद।" else "$nh वेंटिलेशन लेवल $lvl।")
            }
            "seat.massage.on", "seat.massage.off" -> { upd { it.copy(massage = on) }; done(if (on) "${n.cap()} massage on." else "${n.cap()} massage off.", if (on) "$nh मसाज चालू।" else "$nh मसाज बंद।") }
            else -> { if (seat.slide >= 0) notHandled else notHandled }
        }
    }

    // ---------------------------------------------------------------- energy (powertrain specific)
    private fun energy(c: VehicleCommand): Outcome {
        val i = c.intent
        val p = profile; val pt = p.powertrain; val e = _state.value.energy
        fun en(f: (Energy) -> Energy) = set { it.copy(energy = f(it.energy)) }
        val evRange = { (p.ratedRangeKm * e.socPct / 100).roundToInt() }
        val fuelRange = { ((p.tankL ?: 40.0) * e.fuelPct / 100 * 15).roundToInt() }
        val cngRange = { ((p.cngKg ?: 10.0) * e.cngPct / 100 * 24).roundToInt() }
        return when {
            i == "ev.soc.get" -> if (!pt.hasHvBattery) unsupported("This vehicle has no high-voltage battery.", "इस गाड़ी में हाई-वोल्टेज बैटरी नहीं है।")
                else done("Battery is at ${e.socPct.roundToInt()} percent.", "बैटरी ${e.socPct.roundToInt()} प्रतिशत है।", route = "energy")
            i == "ev.range.get" -> if (!pt.hasHvBattery) unsupported("This vehicle has no electric range.", "इस गाड़ी में इलेक्ट्रिक रेंज नहीं है।")
                else if (pt == Powertrain.BEV) done("About ${evRange()} kilometres of range left (estimate).", "लगभग ${evRange()} किलोमीटर रेंज बची है (अनुमान)।", route = "energy")
                else done("About ${(e.socPct / 100 * (p.batteryKwh ?: 2.0) * 5.5).roundToInt()} kilometres on electric power (estimate).", "बिजली पर लगभग ${(e.socPct / 100 * (p.batteryKwh ?: 2.0) * 5.5).roundToInt()} किलोमीटर (अनुमान)।", route = "energy")
            i == "ev.charging.on" || i == "ev.charging.off" -> {
                if (!pt.plugIn) return unsupported("This vehicle can't be plugged in to charge.", "इस गाड़ी को प्लग से चार्ज नहीं किया जा सकता।")
                val on = i.endsWith(".on")
                if (on && !e.plugged) { en { it.copy(plugged = true) }; set { it.copy(chargeFlap = it.chargeFlap.to(1f)) } }
                en { it.copy(charging = on && it.socPct < it.chargeLimitPct) }
                done(if (on) "Charging started (simulated charger), limit ${e.chargeLimitPct}%." else "Charging stopped.", if (on) "चार्जिंग शुरू (सिमुलेटेड चार्जर), लिमिट ${e.chargeLimitPct}%।" else "चार्जिंग बंद।", "rear", "energy")
            }
            i == "ev.limit.set" -> {
                if (!pt.plugIn) return unsupported("This vehicle can't be plugged in to charge.", "इस गाड़ी को प्लग से चार्ज नहीं किया जा सकता।")
                val l = c.quantities.firstOrNull()?.value?.roundToInt() ?: return needs("What charge limit, in percent?", "चार्ज लिमिट कितने प्रतिशत?")
                if (l !in 50..100) return rejected("Charge limit must be between 50 and 100 percent.", "चार्ज लिमिट 50 से 100 प्रतिशत के बीच होनी चाहिए।")
                en { it.copy(chargeLimitPct = l) }; done("Charge limit set to $l percent.", "चार्ज लिमिट $l प्रतिशत कर दी।", route = "energy")
            }
            i == "ev.amps.set" -> { val a = c.quantities.firstOrNull()?.value?.roundToInt()?.coerceIn(6, 32) ?: 16; en { it.copy(chargeAmps = a) }; done("Charging current set to $a amps.", "चार्जिंग करंट $a एम्पियर।") }
            i == "ev.charging.get" || i == "ev.connector.get" -> if (!pt.plugIn) unsupported("This vehicle has no charging port.", "इस गाड़ी में चार्जिंग पोर्ट नहीं है।")
                else done(if (e.charging) "Charging at ${e.chargeAmps} amps, ${e.socPct.roundToInt()}% now." else if (e.plugged) "Plugged in, not charging." else "Not plugged in.", if (e.charging) "चार्ज हो रही है, अभी ${e.socPct.roundToInt()}%।" else if (e.plugged) "प्लग लगा है, चार्ज नहीं हो रही।" else "चार्जर नहीं लगा है।", route = "energy")
            i == "ev.12v.get" -> done("The 12-volt battery is at ${e.lvBatteryV} volts.", "12 वोल्ट बैटरी ${e.lvBatteryV} वोल्ट पर है।")
            i.startsWith("ev.view.") || i.startsWith("hybrid.view.") || i.startsWith("ice.view.") -> done("Opening the energy view.", "एनर्जी व्यू खोल रही हूँ।", route = "energy")
            i == "ice.fuel_level.get" || i == "ice.petrol_level.get" || i == "ice.diesel_level.get" -> {
                if (!pt.liquidFuel) return unsupported("This is an electric vehicle, it doesn't use fuel.", "यह इलेक्ट्रिक गाड़ी है, इसमें फ्यूल नहीं लगता।")
                if (i == "ice.diesel_level.get" && pt != Powertrain.DIESEL) return unsupported("This vehicle runs on ${pt.fuelName.lowercase()}, not diesel.", "यह गाड़ी ${pt.fuelName} पर चलती है, डीज़ल पर नहीं।")
                done("${pt.fuelName} tank is ${e.fuelPct.roundToInt()} percent full, about ${fuelRange()} kilometres.", "${pt.fuelName} टैंक ${e.fuelPct.roundToInt()} प्रतिशत भरा है, लगभग ${fuelRange()} किलोमीटर।", route = "energy")
            }
            i == "ice.fuel_range.get" -> if (!pt.liquidFuel) unsupported("No fuel range on an electric vehicle.", "इलेक्ट्रिक गाड़ी में फ्यूल रेंज नहीं होती।")
                else done("About ${fuelRange()} kilometres on ${pt.fuelName.lowercase()} (estimate).", "${pt.fuelName} पर लगभग ${fuelRange()} किलोमीटर (अनुमान)।", route = "energy")
            i == "ice.fuel_type.get" -> done("This vehicle runs on ${if (pt == Powertrain.CNG) "CNG and petrol" else pt.fuelName.lowercase()}.", "यह गाड़ी ${if (pt == Powertrain.CNG) "सीएनजी और पेट्रोल" else pt.fuelName} पर चलती है।")
            i == "ice.engine_start" || i == "ice.remote_start" -> {
                if (!pt.hasEngine) return unsupported("Electric vehicles have no engine to start.", "इलेक्ट्रिक गाड़ी में इंजन नहीं होता।")
                set { it.copy(generic = it.generic + ("ice.engine" to "on")) }
                done("Engine started in the simulator only. Remote start is never sent to a real vehicle.", "इंजन सिर्फ़ सिमुलेशन में स्टार्ट किया।")
            }
            i == "ice.engine_stop" || i == "ice.remote_stop" -> { set { it.copy(generic = it.generic + ("ice.engine" to "off")) }; done("Engine stopped (simulated).", "इंजन बंद (सिमुलेशन)।") }
            i == "ice.rpm.get" -> if (!pt.hasEngine) unsupported("Electric vehicles have no engine rpm.", "इलेक्ट्रिक गाड़ी में आरपीएम नहीं होता।")
                else { val rpm = if (_state.value.drive.speedKmh > 1) (900 + _state.value.drive.speedKmh * 28).roundToInt() else if (_state.value.generic["ice.engine"] == "on") 780 else 0; done("Engine speed is $rpm rpm.", "इंजन $rpm आरपीएम पर है।") }
            i == "diesel.def.get" || i == "diesel.def_range.get" -> if (!p.has(Feature.ADBLUE)) unsupported("This vehicle doesn't use AdBlue.", "इस गाड़ी में एडब्लू नहीं लगता।")
                else done("AdBlue is at ${e.adbluePct.roundToInt()} percent, about ${(e.adbluePct * 90).roundToInt()} kilometres.", "एडब्लू ${e.adbluePct.roundToInt()} प्रतिशत है, लगभग ${(e.adbluePct * 90).roundToInt()} किलोमीटर।", route = "energy")
            i.startsWith("diesel.dpf") -> if (!p.has(Feature.DPF)) unsupported("This vehicle has no diesel particulate filter.", "इस गाड़ी में डीपीएफ नहीं है।")
                else if (i == "diesel.dpf_demo") done("Showing a DPF regeneration demonstration. No regeneration is requested from the vehicle.", "डीपीएफ रीजनरेशन का डेमो दिखा रही हूँ।", route = "energy")
                else done("DPF soot load is ${e.dpfSootPct.roundToInt()} percent, normal.", "डीपीएफ सूट लोड ${e.dpfSootPct.roundToInt()} प्रतिशत है, सामान्य।", route = "energy")
            i.startsWith("hybrid.mode.") && !i.endsWith(".get") -> {
                if (!(pt == Powertrain.HEV || pt == Powertrain.PHEV)) return unsupported("This isn't a hybrid vehicle.", "यह हाइब्रिड गाड़ी नहीं है।")
                val m = HybridMode.valueOf(i.substringAfterLast('.').uppercase())
                if (m == HybridMode.EV && e.socPct < 20) return rejected("Battery is too low for EV-only mode.", "ईवी मोड के लिए बैटरी बहुत कम है।")
                en { it.copy(hybridMode = m) }; done("${m.name.lowercase().cap()} mode selected.", "${m.name} मोड चुन लिया।", route = "energy")
            }
            i == "hybrid.mode.get" -> if (!(pt == Powertrain.HEV || pt == Powertrain.PHEV)) unsupported("This isn't a hybrid vehicle.", "यह हाइब्रिड गाड़ी नहीं है।")
                else done("Hybrid mode is ${e.hybridMode.name.lowercase()}.", "हाइब्रिड मोड ${e.hybridMode.name} है।", route = "energy")
            i == "cng.quantity.get" -> done("CNG is at ${e.cngPct.roundToInt()} percent, about ${((p.cngKg ?: 10.0) * e.cngPct / 100).let { fmt(Math.round(it * 10) / 10.0) }} kilograms.", "सीएनजी ${e.cngPct.roundToInt()} प्रतिशत है, लगभग ${((p.cngKg ?: 10.0) * e.cngPct / 100).let { fmt(Math.round(it * 10) / 10.0) }} किलो।", route = "energy")
            i == "cng.pressure.get" -> done("Cylinder pressure is ${e.cngBar.roundToInt()} bar.", "सिलेंडर प्रेशर ${e.cngBar.roundToInt()} बार है।", route = "energy")
            i == "cng.range.get" -> done("About ${cngRange()} kilometres on CNG (estimate).", "सीएनजी पर लगभग ${cngRange()} किलोमीटर (अनुमान)।", route = "energy")
            i == "cng.source.get" -> done("Running on ${if (e.fuelSource == FuelSource.CNG) "CNG" else "petrol"}.", "अभी ${if (e.fuelSource == FuelSource.CNG) "सीएनजी" else "पेट्रोल"} पर चल रही है।", route = "energy")
            i == "cng.source.cng" || i == "cng.source.petrol" -> {
                val src = if (i.endsWith("cng")) FuelSource.CNG else FuelSource.PETROL
                en { it.copy(fuelSource = src) }
                done("Switched to ${if (src == FuelSource.CNG) "CNG" else "petrol"} (simulated).", "${if (src == FuelSource.CNG) "सीएनजी" else "पेट्रोल"} पर बदल दिया (सिमुलेशन)।", route = "energy")
            }
            else -> notHandled
        }
    }

    // ---------------------------------------------------------------- status
    private fun status(c: VehicleCommand): Outcome {
        val i = c.intent
        val s = _state.value
        return when (i) {
            "status.speed.get" -> done("You're doing ${s.drive.speedKmh.roundToInt()} kilometres per hour.", "गति ${s.drive.speedKmh.roundToInt()} किलोमीटर प्रति घंटा है।")
            "status.odometer.get" -> done("The odometer reads ${s.drive.odometerKm.roundToInt()} kilometres.", "ओडोमीटर ${s.drive.odometerKm.roundToInt()} किलोमीटर है।")
            "status.trip_a.get" -> done("Trip A is ${fmt(Math.round(s.drive.tripAKm * 10) / 10.0)} kilometres.", "ट्रिप ए ${fmt(Math.round(s.drive.tripAKm * 10) / 10.0)} किलोमीटर है।")
            "status.trip_b.get" -> done("Trip B is ${fmt(Math.round(s.drive.tripBKm * 10) / 10.0)} kilometres.", "ट्रिप बी ${fmt(Math.round(s.drive.tripBKm * 10) / 10.0)} किलोमीटर है।")
            "trip.reset.a" -> { set { it.copy(drive = it.drive.copy(tripAKm = 0.0)) }; done("Trip A reset.", "ट्रिप ए रीसेट कर दिया।") }
            "trip.reset.b" -> { set { it.copy(drive = it.drive.copy(tripBKm = 0.0)) }; done("Trip B reset.", "ट्रिप बी रीसेट कर दिया।") }
            "status.gear.get" -> done("The car is in ${s.drive.gear}.", "गाड़ी ${s.drive.gear} में है।")
            "status.tpms.get" -> {
                val z = c.zone
                if (z != null && z != "all") s.tpmsBar[z]?.let { return done("${z.uppercase()} tyre is at $it bar.", "${z.uppercase()} टायर $it बार पर है।") }
                done("Tyres: front left ${s.tpmsBar["fl"]}, front right ${s.tpmsBar["fr"]}, rear left ${s.tpmsBar["rl"]}, rear right ${s.tpmsBar["rr"]} bar.", "टायर प्रेशर: आगे बायाँ ${s.tpmsBar["fl"]}, आगे दायाँ ${s.tpmsBar["fr"]}, पीछे बायाँ ${s.tpmsBar["rl"]}, पीछे दायाँ ${s.tpmsBar["rr"]} बार।")
            }
            "status.warnings.get", "status.dtc.get", "status.health.get" -> if (s.faults.isEmpty()) done("No active warnings. All systems normal.", "कोई चेतावनी नहीं। सब सामान्य है।")
                else done("Active warnings: ${s.faults.joinToString()}.", "चेतावनियाँ: ${s.faults.joinToString()}।")
            "status.software.get", "status.ota.get" -> done("VEGA demo software 0.5. No vehicle update pending (simulated).", "वेगा डेमो सॉफ़्टवेयर 0.5। कोई अपडेट बाकी नहीं।")
            "status.service_due.get" -> done("Next service in about ${(15000 - s.drive.odometerKm % 15000).roundToInt()} kilometres (demo schedule).", "अगली सर्विस लगभग ${(15000 - s.drive.odometerKm % 15000).roundToInt()} किलोमीटर बाद (डेमो शेड्यूल)।")
            else -> notHandled
        }
    }

    // ---------------------------------------------------------------- security & modes
    private fun security(c: VehicleCommand): Outcome {
        val i = c.intent
        val on = i.endsWith(".on")
        fun m(f: (Modes) -> Modes) = set { it.copy(modes = f(it.modes)) }
        val name = i.removePrefix("security.").substringBefore('.')
        val (en, hi) = when (name) {
            "sentry" -> "Sentry mode" to "सेंट्री मोड"; "dashcam" -> "Dashcam" to "डैशकैम"; "valet" -> "Valet mode" to "वैले मोड"
            "carwash" -> "Car wash mode" to "कार वॉश मोड"; "camp" -> "Camp mode" to "कैंप मोड"; "pet" -> "Pet mode" to "पेट मोड"
            "keep_climate" -> "Keep climate" to "क्लाइमेट ऑन मोड"; "privacy" -> "Privacy mode" to "प्राइवेसी मोड"; "guest" -> "Guest mode" to "गेस्ट मोड"
            "alarm" -> "Alarm" to "अलार्म"; else -> return notHandled
        }
        if (name == "carwash" && on) { set { it.copy(windows = it.windows.mapValues { w -> w.value.to(0f) }, mirrorsFolded = it.mirrorsFolded.to(1f), wipers = Wipers()) } }
        if ((name == "camp" || name == "pet" || name == "keep_climate") && on) set { it.copy(hvac = it.hvac.copy(power = true)) }
        m { when (name) {
            "sentry" -> it.copy(sentry = on); "dashcam" -> it.copy(dashcam = on); "valet" -> it.copy(valet = on); "carwash" -> it.copy(carWash = on)
            "camp" -> it.copy(camp = on); "pet" -> it.copy(pet = on); "keep_climate" -> it.copy(keepClimate = on); "privacy" -> it.copy(privacy = on)
            "guest" -> it.copy(guest = on); else -> it.copy(alarm = on)
        } }
        val note = if (name == "pet" && on) " Climate stays on. This is a simulation, never leave a pet unattended." else ""
        return done("$en ${if (on) "on" else "off"}.$note", "$hi ${if (on) "चालू" else "बंद"}।")
    }

    // ---------------------------------------------------------------- scenario / fault injection (simulation only)
    private fun scenario(c: VehicleCommand): Outcome {
        val i = c.intent
        fun d(f: (Drive) -> Drive) = set { it.copy(drive = f(it.drive)) }
        return when (i) {
            "sim.park" -> { d { it.copy(gear = Gear.P, speedKmh = 0.0) }; done("Simulator: parked.", "सिमुलेटर: पार्क।") }
            "sim.moving", "sim.accel" -> { d { it.copy(gear = Gear.D, speedKmh = 40.0) }; done("Simulator: driving at 40 km/h. Only the simulated vehicle moves.", "सिमुलेटर: 40 की गति से चल रही है।") }
            "sim.speed" -> { val v = c.quantities.firstOrNull()?.value ?: 40.0; d { it.copy(gear = if (v > 0) Gear.D else Gear.P, speedKmh = v) }; done("Simulator speed ${v.roundToInt()} km/h.", "सिमुलेटर गति ${v.roundToInt()}।") }
            "sim.brake" -> { d { it.copy(speedKmh = 0.0) }; done("Simulator: stopped.", "सिमुलेटर: रुक गई।") }
            "sim.low_soc" -> { set { it.copy(energy = it.energy.copy(socPct = 8.0, fuelPct = 6.0, cngPct = 5.0)) }; done("Simulator: low energy injected.", "सिमुलेटर: कम एनर्जी।") }
            "sim.low_fuel" -> { set { it.copy(energy = it.energy.copy(fuelPct = 6.0, cngPct = 5.0)) }; done("Simulator: low fuel injected.", "सिमुलेटर: कम फ्यूल।") }
            "sim.tpms" -> { set { it.copy(tpmsBar = it.tpmsBar + ("rl" to 1.7), faults = it.faults + "Low tyre pressure rear left") }; done("Simulator: low tyre pressure injected.", "सिमुलेटर: कम टायर प्रेशर।") }
            "sim.overheat" -> { set { it.copy(faults = it.faults + "High coolant temperature") }; done("Simulator: overheat warning injected.", "सिमुलेटर: ओवरहीट चेतावनी।") }
            "sim.clear_faults" -> { set { it.copy(faults = emptySet(), tpmsBar = mapOf("fl" to 2.4, "fr" to 2.4, "rl" to 2.3, "rr" to 2.4)) }; done("Simulator faults cleared.", "सिमुलेटर फॉल्ट साफ़।") }
            "sim.reset_vehicle" -> { activate(profile); done("Simulator reset.", "सिमुलेटर रीसेट।") }
            else -> done("Simulation scenario '${i.removePrefix("sim.")}' acknowledged (virtual only).", "सिमुलेशन '${i.removePrefix("sim.")}' (सिर्फ़ वर्चुअल)।")
        }
    }

    private fun comfort(c: VehicleCommand): Outcome = when (c.intent) {
        "comfort.cold" -> needs("I can make the cabin warmer${if (true) " or turn on seat heating" else ""}. Which would you like?", "मैं केबिन गर्म कर सकती हूँ या सीट हीटिंग चालू कर सकती हूँ। क्या करूँ?")
        else -> needs("I can make the cabin cooler or turn on the seat ventilation. Which would you like?", "मैं केबिन ठंडा कर सकती हूँ या सीट वेंटिलेशन चालू कर सकती हूँ। क्या करूँ?")
    }

    /** Long-tail catalogue intents: honest simulated toggles/values, unavailable for unknown readings. */
    private fun generic(c: VehicleCommand): Outcome {
        val i = c.intent
        val label = i.split('.').drop(1).filter { it !in setOf("on", "off", "set", "get") }.joinToString(" ").replace('_', ' ')
        return when {
            i.endsWith(".on") || i.endsWith(".off") -> {
                val on = i.endsWith(".on")
                set { it.copy(generic = it.generic + (i.substringBeforeLast('.') to on.toString())) }
                done("${label.cap()} ${if (on) "on" else "off"} (simulated).", "$label ${if (on) "चालू" else "बंद"} (सिमुलेशन)।")
            }
            i.endsWith(".set") -> {
                val v = c.quantities.firstOrNull()?.let { fmt(it.value) + (it.unit?.let { u -> " $u" } ?: "") } ?: return needs("What value?", "कितना?")
                set { it.copy(generic = it.generic + (i.removeSuffix(".set") to v)) }
                done("${label.cap()} set to $v (simulated).", "$label $v कर दिया (सिमुलेशन)।")
            }
            i.endsWith(".get") -> {
                val stored = _state.value.generic[i.removeSuffix(".get")]
                if (stored != null) done("${label.cap()}: $stored.", "$label: $stored।")
                else unsupported("${label.cap()} isn't reported by this vehicle profile.", "$label की जानकारी इस गाड़ी में उपलब्ध नहीं है।")
            }
            else -> Outcome(Status.NOT_HANDLED, "", "")
        }
    }

    /** Snapshot for the 3D renderer (physical positions; actual state, not targets). */
    fun rendererSnapshot(s: VehicleState): Map<String, Any> = mapOf(
        "doors" to s.doors.mapValues { it.value.target },
        "hood" to s.hood.target, "trunk" to s.trunk.target,
        "speedKmh" to s.drive.speedKmh,
        "lights" to mapOf("head" to s.lights.head.name.lowercase(), "drl" to s.lights.drl, "left" to s.lights.left,
            "right" to s.lights.right, "hazard" to s.lights.hazard, "brake" to (s.drive.gear != Gear.P && s.drive.speedKmh < 0.5),
            "reverse" to (s.drive.gear == Gear.R)),
        "paint" to profile.paintHex,
    )

    companion object {
        const val TICK_MS = 50L
        const val SLOW_TICK_MS = 1000L
        private fun String.cap() = replaceFirstChar { it.uppercase() }
        fun approx(a: Double, b: Double) = abs(a - b) < 1e-6
    }
    private fun String.cap() = replaceFirstChar { it.uppercase() }
}
