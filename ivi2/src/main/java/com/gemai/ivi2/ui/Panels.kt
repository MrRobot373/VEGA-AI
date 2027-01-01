package com.gemai.ivi2.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gemai.demoui.platform.Notifications
import com.gemai.gemcar.Climate
import com.gemai.gemcar.HeadlightMode
import com.gemai.gemcar.Seats
import com.gemai.gemcar.WindowPos
import com.gemai.gemcar.WiperMode
import com.gemai.gemcar.Zone
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Shot
import com.gemai.ivi2.core.Tab
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** True in the panel that floats over another app: typing then happens on this app's own screen. */
val LocalOver = compositionLocalOf { false }

/** The rounded dark panel beside the driver, with whatever belongs to the open tab. A ringing phone and SOS come first. */
@Composable
fun Panel(ivi: Ivi, modifier: Modifier = Modifier) = Column(modifier.width(348.dp).height(552.dp).clip(RoundedCornerShape(26.dp)).background(C.panel).then(if (LocalOver.current) Modifier.border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(26.dp)) else Modifier).padding(22.dp), Arrangement.spacedBy(if (ivi.tab == Tab.LIGHTS || ivi.tab == Tab.SEATS || ivi.tab == Tab.CLIMATE || ivi.tab == Tab.MEDIA && ivi.now.from == com.gemai.ivi2.core.From.LOCAL) 12.dp else 16.dp)) {
    val call = Calls.main
    when {
        ivi.m.sosAt != null || ivi.m.sosSent != null -> SosPanel(ivi)
        Calls.ringing != null -> RingingPanel(ivi, Calls.ringing!!)
        ivi.typing != null && !LocalOver.current -> TypingPanel(ivi, ivi.typing!!)
        ivi.tab == Tab.PHONE && call != null -> CallPanel(ivi, call)
        ivi.people.valet && ivi.tab in Ivi.PRIVATE -> ValetPanel(ivi)
        else -> when (ivi.tab) {
            Tab.CAR -> CarPanel(ivi); Tab.CLIMATE -> ClimatePanel(ivi); Tab.SEATS -> SeatsPanel(ivi); Tab.LIGHTS -> LightsPanel(ivi)
            Tab.MEDIA -> if (ivi.radioOpen) RadioPanel(ivi) else MediaPanel(ivi); Tab.MAP -> MapPanel(ivi); Tab.PHONE -> PhonePanel(ivi); Tab.APPS -> AppsPanel(ivi)
            Tab.MESSAGES -> MessagesPanel(ivi); Tab.NOTES -> NotesPanel(ivi); Tab.MANUAL -> ManualPanel(ivi); Tab.STATUS -> StatusPanel(ivi); Tab.SETTINGS -> SettingsPanel(ivi); Tab.WEB -> WebPanel(ivi)
        }
    }
}

/** Content that may be taller than the panel; the lower edge fades while there is more. */
@Composable
fun ColumnScope.Scroll(gap: Int = 16, content: @Composable ColumnScope.() -> Unit) {
    val s = rememberScrollState()
    Column(Modifier.weight(1f).fillMaxWidth().drawWithContent {
        drawContent()
        if (s.value < s.maxValue) drawRect(Brush.verticalGradient(listOf(C.panel.copy(alpha = 0f), C.panel), startY = size.height - 22.dp.toPx(), endY = size.height))
        if (s.value > 0) drawRect(Brush.verticalGradient(listOf(C.panel, C.panel.copy(alpha = 0f)), startY = 0f, endY = 28.dp.toPx()), size = size.copy(height = 28.dp.toPx()))
    }.verticalScroll(s), Arrangement.spacedBy(gap.dp), content = content)
}
@Composable fun Two(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit, gap: Int = 10) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap.dp)) { a(Modifier.weight(1f)); b(Modifier.weight(1f)) }

// ====================================================================== car

val WindowPos.label get() = when (this) { WindowPos.FRONT_LEFT -> "Driver"; WindowPos.FRONT_RIGHT -> "Passenger"; WindowPos.REAR_LEFT -> "Rear left"; WindowPos.REAR_RIGHT -> "Rear right" }
/** As seen from the seats of a right-hand-drive car: the passenger is on the left. */
private val PLACES = listOf(WindowPos.FRONT_RIGHT to WindowPos.FRONT_LEFT, WindowPos.REAR_LEFT to WindowPos.REAR_RIGHT)
private fun side(p: WindowPos) = if (p == WindowPos.FRONT_LEFT || p == WindowPos.REAR_RIGHT) Shot.WR else Shot.WL

@Composable
private fun ColumnScope.CarPanel(ivi: Ivi) {
    val m = ivi.m; val c = m.car
    val g = ivi.garage
    Tabs(Ivi.CarPage.entries.map { if (it == Ivi.CarPage.ENERGY && g.electric) "Charge" else it.title }, ivi.carPage.ordinal, small = true) { ivi.touched(); val p = Ivi.CarPage.entries[it]; ivi.carPage = p; ivi.shot = if (p == Ivi.CarPage.DOORS && !c.body.trunkOpen) Shot.TOP else if (p == Ivi.CarPage.ENERGY) ivi.energyShot() else ivi.carShot() }
    when (ivi.carPage) {
        Ivi.CarPage.WINDOWS -> {
            val open = c.windows.anyOpen
            Head("Windows") { Pill(if (open) "Close all" else "Open all") { ivi.touched(); m.setWindow(null, if (open) 0f else 1f); ivi.shot = if (ivi.shot == Shot.WL) Shot.WL else Shot.WR } }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { for ((l, r) in PLACES) Two({ Pane(ivi, l, it) }, { Pane(ivi, r, it) }) }
            Head("Wipers") { Pill("Wash") { ivi.touched(); ivi.shot = Shot.WIPE; m.wash() } }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for (w in WiperMode.entries) Word(w.name.lowercase().replaceFirstChar(Char::uppercase), c.wipers.mode == w, Modifier.weight(1f), 54.dp) { ivi.touched(); ivi.shot = Shot.WIPE; m.setWipers(w) } }
        }
        Ivi.CarPage.DOORS -> {
            Head("Doors") { Pill(if (c.body.locked) "Locked" else "Unlocked") { ivi.touched(); m.toggleLock() } }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { for ((l, r) in PLACES) Two({ Door(ivi, l, it) }, { Door(ivi, r, it) }) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (g.has("boot")) State("Boot", if (c.body.trunkOpen) "Open" else "Closed", c.body.trunkOpen, Modifier.fillMaxWidth(), 56.dp) { ivi.touched(); ivi.shot = Shot.REAR; m.trunkOpen = !m.trunkOpen }
                if (m.has("sunroof")) State("Sunroof", if (c.body.sunroofOpen) "Open" else "Closed", c.body.sunroofOpen, Modifier.fillMaxWidth(), 56.dp) { ivi.touched(); ivi.shot = Shot.TOP; m.sunroofOpen = !m.sunroofOpen }
                if (g.has("child_lock")) State("Child lock", if (c.childLock) "On" else "Off", c.childLock, Modifier.fillMaxWidth(), 56.dp) { ivi.touched(); m.setChildLock(!c.childLock) }
            }
        }
        Ivi.CarPage.ENERGY -> EnergyPage(ivi)
        Ivi.CarPage.MORE -> Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            @Composable fun row(name: String, id: String, yes: String = "On", no: String = "Off", act: (Boolean) -> Unit = { m.changeSetting(id, it) }) { val on = m.flag(id); State(name, if (on) yes else no, on, Modifier.fillMaxWidth(), 50.dp) { ivi.touched(); act(!on) } }
            if (g.has("fold_mirrors")) row("Mirrors", "foldMirrors", "Folded", "Unfolded") { if (it && c.speedKmh > 0) ivi.tell("The mirrors stay out while you drive") else { ivi.shot = Shot.FRONT; m.changeSetting("foldMirrors", it) } }
            // Whatever of these the car has, two beside each other.
            val parts = ArrayList<@Composable (Modifier) -> Unit>()
            if (g.has("bonnet")) { if (g.electric) parts += { Part("Front boot", c.body.frunkOpen, it) { ivi.touched(); if (ivi.shut("front boot")) { ivi.shot = Shot.BONNET; m.act2(m.vehicle.setFrunkOpen(!c.body.frunkOpen)) } } }
                else parts += { Part("Bonnet", c.body.bonnetOpen, it) { ivi.touched(); if (ivi.shut("bonnet")) { ivi.shot = Shot.BONNET; m.act2(m.vehicle.setBonnetOpen(!c.body.bonnetOpen)) } } } }
            if (g.electric) parts += { Part("Charge port", c.body.chargePortOpen, it) { ivi.touched(); if (ivi.shut("charge port")) { ivi.shot = Shot.FUEL; m.act2(m.vehicle.setChargePortOpen(!c.body.chargePortOpen)) } } }
            else if (g.has("fuel_flap")) parts += { Part("Fuel flap", c.body.fuelFlapOpen, it) { ivi.touched(); if (ivi.shut("fuel flap")) { ivi.shot = Shot.FUEL; m.act2(m.vehicle.setFuelFlapOpen(!c.body.fuelFlapOpen)) } } }
            if (g.has("glovebox")) parts += { Part("Glovebox", m.flag("glovebox"), it) { ivi.touched(); ivi.shot = Shot.GLOVE; m.changeSetting("glovebox", !m.flag("glovebox")) } }
            parts += { val on = m.flag("washMode"); Part("Car wash", on, it, "Ready", "Off") { ivi.touched(); ivi.carWash(!on) } }
            for (p in parts.chunked(2)) if (p.size == 2) Two(p[0], p[1], 9) else p[0](Modifier.fillMaxWidth())
            row("Rear window switches", "windowLock", "Locked", "Working")
            row("Lock when I walk away", "walkAway")
            if (g.has("alarm")) row("Alarm", "securityAlarm")
            State("Find my car", if (ivi.flashing) "Flashing" else "Flash the lights", ivi.flashing, Modifier.fillMaxWidth(), 50.dp) { ivi.touched(); ivi.flash() }
        }
    }
}
/** Something with a name and, under it, how it is. */
@Composable internal fun Part(name: String, on: Boolean, modifier: Modifier, yes: String = "Open", no: String = "Closed", act: () -> Unit) = Key(act, on, modifier, 62.dp, label = name) { a, b -> Column { T(name, 17f, a); T(if (on) yes else no, 15f, b) } }
/** The parts of a page, side by side at its top. */
@Composable fun Tabs(names: List<String>, now: Int, small: Boolean = false, pick: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(if (small) 6.dp else 8.dp)) { names.forEachIndexed { i, n -> Word(n, i == now, Modifier.weight(if (small) 1f + n.length * .1f else 1f), 46.dp, size = if (small) 15.5f else 17f, weight = 500) { pick(i) } } }

/** One window: the dark part is the glass. Drag it up or down like the real one. */
@Composable
private fun Pane(ivi: Ivi, p: WindowPos, modifier: Modifier) {
    val v = ivi.m.car.windows.of(p)
    val set by rememberUpdatedState { y: Float -> ivi.dragging = p; ivi.shot = side(p); val n = (y.coerceIn(0f, 1f) * 20).roundToInt() / 20f; if (n != ivi.m.car.windows.of(p)) ivi.m.setWindow(p, n) }
    Box(modifier.height(98.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF0A0B0C)).semantics { contentDescription = "${p.label} window ${(v * 100).roundToInt()} percent open" }.pointerInput(p) {
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume(); ivi.touched(); set(d.position.y / size.height)
            while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; set(c.position.y / size.height); c.consume() }
            ivi.dragging = null
        }
    }) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(1f - v).background(Color(0xFF30353A)))
        T(p.label, 16f, modifier = Modifier.offset(14.dp, 10.dp))
        T(if (v > 0) "${(v * 100).roundToInt()}%" else "Closed", 25f, weight = if (v > 0) 500 else 300, modifier = Modifier.align(Alignment.BottomStart).offset(14.dp, (-8).dp))
    }
}
@Composable private fun Door(ivi: Ivi, p: WindowPos, modifier: Modifier) = Key({ ivi.touched(); ivi.shot = Shot.TOP; ivi.m.toggleDoor(p) }, ivi.m.doorOpen(p), modifier, 68.dp, label = "${p.label} door") { a, b -> Column { T(p.label, 17f, a); T(if (ivi.m.doorOpen(p)) "Open" else "Closed", 15f, b) } }

// ====================================================================== climate

@Composable
private fun ColumnScope.ClimatePanel(ivi: Ivi) {
    val m = ivi.m; val c = m.car.climate; val f = m.car.comfort
    fun act(b: () -> Unit) { ivi.touched(); ivi.shot = Shot.CABIN; b() }
    Head("Climate") { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (ivi.garage.has("zones")) Pill("2 zones", ivi.zonesApart) { act { if (ivi.zonesApart) { ivi.twoZones = false; m.passengerTemp = m.driverTemp } else ivi.twoZones = true } }
        Pill("Auto", f.auto) { act { m.setClimateAuto(!f.auto) } }
    } }
    if (ivi.zonesApart) Two({ Zoned(ivi, "Passenger", c.passengerTemp, c.on, it) { d -> act { ivi.warmer(Zone.PASSENGER, d) } } }, { Zoned(ivi, "Driver", c.driverTemp, c.on, it) { d -> act { ivi.warmer(Zone.DRIVER, d) } } }, 14)
    else Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Round("minus", "Cooler") { act { ivi.warmer(-.5f) } }
        val t = c.driverTemp
        T(degrees(t), if (t % 1f == 0f) 88f else 68f, if (!c.on) C.t3 else if (t <= 20f) C.cool else if (t >= 26f) C.warm else C.t, 300, line = 1f, tight = true, align = TextAlign.Center, modifier = Modifier.weight(1f).height(88.dp).padding(top = if (t % 1f == 0f) 0.dp else 10.dp))
        Round("plus", "Warmer") { act { ivi.warmer(.5f) } }
    }
    val level = if (!c.on) 0 else c.fan
    Line("Fan", if (level == 0) "Off" else if (f.auto) "Auto" else "$level")
    Bar(level, Climate.FAN_MAX, Color(0xFFE6EAED), steps = false, label = "Fan") { v -> act { if (v == 0) m.climatePowered = false else m.fanLevel = v } }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Word("Face", f.airFace, Modifier.weight(1f), 50.dp) { act { m.setAirflow(!f.airFace, f.airFeet, f.airWindshield) } }
        Word("Feet", f.airFeet, Modifier.weight(1f), 50.dp) { act { m.setAirflow(f.airFace, !f.airFeet, f.airWindshield) } }
        Word("Windscreen", f.airWindshield, Modifier.weight(1f), 50.dp, size = 15f) { act { m.setAirflow(f.airFace, f.airFeet, !f.airWindshield) } }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Word("AC", c.ac && c.on, Modifier.weight(1f), 50.dp) { act { m.acOn = !(c.ac && c.on); if (!c.on) m.climatePowered = true } }
        Word("Recirculate", c.recirculate, Modifier.weight(1f), 50.dp, size = 15f) { act { m.recirculate = !c.recirculate } }
        Word("Rear glass", c.rearDefrost, Modifier.weight(1f), 50.dp, size = 15f) { act { m.rearDefrost = !c.rearDefrost } }
    }
    Two({ Word("Cool fast", f.maxAc, it, 50.dp) { act { m.setMaxAc(!f.maxAc) } } }, { Word("Clear glass", c.frontDefrost, it, 50.dp) { act { val on = !c.frontDefrost; m.frontDefrost = on; m.rearDefrost = on } } })
    if (m.has("steering_heat")) State("Heated steering", if (f.steeringHeat) "On" else "Off", f.steeringHeat, Modifier.fillMaxWidth(), 50.dp) { act { m.setSteeringHeat(!f.steeringHeat) } }
}

/** One side's temperature, with its own two buttons. */
@Composable private fun Zoned(ivi: Ivi, name: String, t: Float, on: Boolean, modifier: Modifier, by: (Float) -> Unit) = Column(modifier.height(88.dp), Arrangement.SpaceBetween) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(name, 15f, C.t2); T(degrees(t), 29f, if (!on) C.t3 else if (t <= 20f) C.cool else if (t >= 26f) C.warm else C.t, 400, line = 1.1f, even = true) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for ((i, d) in listOf("minus" to -.5f, "plus" to .5f)) Key({ by(d) }, modifier = Modifier.weight(1f), height = 46.dp, label = "$name ${if (d < 0) "cooler" else "warmer"}") { a, _ -> Box(Modifier.weight(1f), Alignment.Center) { Icon(i, a, 21.dp) } } }
}

// ====================================================================== seats

@Composable
private fun ColumnScope.SeatsPanel(ivi: Ivi) {
    val m = ivi.m; val f = m.car.comfort; val z = ivi.seat; val i = z.ordinal; val s = m.car.seats
    val g = ivi.garage; val rear = g.has("rear_heat"); val heat = m.spec.level("seat_heat_front_levels").coerceIn(0, 3); val vent = m.spec.level("seat_vent_front_levels").coerceIn(0, 3)
    val name = if (z == Zone.DRIVER) "Driver" else "Passenger"
    fun warm(b: () -> Unit) { ivi.touched(); ivi.shot = if (z == Zone.DRIVER) Shot.SEAT else Shot.SEATP; b() }
    fun move(b: () -> Unit) { ivi.touched(); ivi.shot = if (z == Zone.DRIVER) Shot.SIDE else Shot.SIDEP; b() }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for ((w, n) in listOf(Zone.PASSENGER to "Passenger", Zone.DRIVER to "Driver")) Word(n, z == w && !ivi.rearSeats, Modifier.weight(1f), 46.dp, size = if (rear) 16f else 17f, weight = 500) { ivi.touched(); ivi.rearSeats = false; ivi.seat = w; val side = ivi.shot == Shot.SIDE || ivi.shot == Shot.SIDEP; ivi.shot = if (w == Zone.DRIVER) (if (side) Shot.SIDE else Shot.SEAT) else if (side) Shot.SIDEP else Shot.SEATP }
        if (rear) Word("Rear", ivi.rearSeats, Modifier.weight(.8f), 46.dp, size = 16f, weight = 500) { ivi.touched(); ivi.rearSeats = true; ivi.shot = Shot.BELTS } }
    if (rear && ivi.rearSeats) {
        for ((k, n) in listOf("Rear left", "Rear middle", "Rear right").withIndex()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { val l = f.heatRear[k]; Line(n, if (l > 0) "Heat $l" else "Off"); Bar(l, 3, C.warm, label = "$n seat heating") { x -> ivi.touched(); ivi.shot = Shot.BELTS; m.act2(m.vehicle.setRearSeatHeat(k, x)) } }
        T("It switches itself off after 30 minutes at the highest step.", 15f, C.t3, lines = 3, line = 1.35f)
        return
    }
    if (heat > 0 && vent == 0) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Line("Heat", if (f.heat(z) > 0) "${f.heat(z)}" else "Off"); Bar(f.heat(z), heat, C.warm, label = "$name seat heating") { v -> warm { m.setSeatHeat(z, v) } } }
    if (vent > 0 && heat == 0) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Line("Cool", if (f.vent(z) > 0) "${f.vent(z)}" else "Off"); Bar(f.vent(z), vent, C.cool, label = "$name seat cooling") { v -> warm { m.setSeatVent(z, v) } } }
    if (vent > 0 && heat > 0) Two({ Column(it, Arrangement.spacedBy(8.dp)) { Line("Cool", if (f.vent(z) > 0) "${f.vent(z)}" else "Off"); Bar(f.vent(z), vent, C.cool, label = "$name seat cooling") { v -> warm { if (v > 0) m.setSeatHeat(z, 0); m.setSeatVent(z, v) } } } },
        { Column(it, Arrangement.spacedBy(8.dp)) { Line("Heat", if (f.heat(z) > 0) "${f.heat(z)}" else "Off"); Bar(f.heat(z), heat, C.warm, label = "$name seat heating") { v -> warm { if (v > 0) m.setSeatVent(z, 0); m.setSeatHeat(z, v) } } } }, 20)
    // Held down, the motor runs on, like the switch at the side of a real seat.
    Nudge("Forward and back", "${((s.position(z) + 1) * 50).roundToInt()}%", "arrow-left", "arrow-right", "back", "forward", { move { m.setSeat(i, position = m.seatPosition[i] - .06f) } }) { move { m.setSeat(i, position = m.seatPosition[i] + .06f) } }
    if (m.has("seat_height")) Nudge("Up and down", "${(s.height(z) * 100).roundToInt()}%", "arrow-down", "arrow-up", "down", "up", { move { m.setSeatHeight(i, m.car.seats.height(z) - .06f) } }) { move { m.setSeatHeight(i, m.car.seats.height(z) + .06f) } }
    Nudge("Backrest", "${Math.toDegrees(s.recline(z).toDouble()).roundToInt()}°", "rotate-ccw", "rotate-cw", "recline", "upright", { move { m.setSeat(i, recline = (m.seatRecline[i] + .0262f).coerceAtMost(Seats.RECLINE_MAX)) } }) { move { m.setSeat(i, recline = (m.seatRecline[i] - .0262f).coerceAtLeast(Seats.RECLINE_MIN)) } }
    Word("Back to the middle", modifier = Modifier.fillMaxWidth(), height = 46.dp) { move { m.setSeat(i, 0f, 0f); m.setSeatHeight(i, Seats.HEIGHT_START) } }
}
/** Moves something one way or the other: a step at a tap, on and on while held. */
@Composable private fun Nudge(name: String, now: String, back: String, on: String, backWord: String, onWord: String, a: () -> Unit, b: () -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
    Line(name, now)
    Two({ Hold(back, "$name, $backWord", it, a) }, { Hold(on, "$name, $onWord", it, b) }, 8)
}
@Composable
private fun Hold(icon: String, label: String, modifier: Modifier, act: () -> Unit) {
    val go by rememberUpdatedState(act); val scope = rememberCoroutineScope(); var down by remember { mutableStateOf(false) }
    Box(modifier.height(46.dp).clip(RoundedCornerShape(16.dp)).background(if (down) C.on else C.key).semantics { contentDescription = label; onClick { go(); true } }.pointerInput(Unit) {
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume(); down = true; go()
            val run = scope.launch { delay(320); while (true) { go(); delay(90) } }
            try { while (true) { val e = awaitPointerEvent(); if (e.changes.none { it.id == d.id && it.pressed }) break } } finally { run.cancel(); down = false }
        }
    }, Alignment.Center) { Icon(icon, if (down) C.onInk else C.t, 21.dp) }
}

// ====================================================================== lights

private val MOODS = listOf("Amber" to 0xFF9A4D, "White" to 0xFFF0DC, "Green" to 0x5BE38A, "Blue" to 0x4D9DFF, "Violet" to 0xA07BFF, "Pink" to 0xFF5FA8)
private val WHEEL = (0..12).map { Color.hsv(it * 30f % 360f, .74f, 1f) }

@Composable
private fun ColumnScope.LightsPanel(ivi: Ivi) {
    val m = ivi.m; val l = m.car.lights
    fun lamp(b: () -> Unit) { ivi.touched(); ivi.shot = Shot.FRONT; b() }
    fun mood(b: () -> Unit) { ivi.touched(); ivi.shot = Shot.CABIN; b() }
    Tabs(listOf("Outside", "Inside"), if (ivi.lightsInside) 1 else 0) { ivi.touched(); ivi.lightsInside = it == 1; ivi.shot = if (it == 1) Shot.CABIN else Shot.FRONT }
    if (!ivi.lightsInside) {
    Head("Headlights")
        fun set(h: HeadlightMode, high: Boolean) = lamp { m.act2(m.vehicle.setHighBeam(high)); if (!high) m.setHeadlights(h) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        // Without headlights no fog lamps, front or rear.
        Word("Off", l.headlights == HeadlightMode.OFF && !l.highBeam, Modifier.weight(1f), 50.dp) { set(HeadlightMode.OFF, false); if (ivi.frontFog) m.changeSetting("frontFog", false); if (ivi.rearFog) m.changeSetting("rearFog", false) }
        Word("Parking", l.headlights == HeadlightMode.PARKING && !l.highBeam, Modifier.weight(1f), 50.dp) { set(HeadlightMode.PARKING, false); if (ivi.frontFog) m.changeSetting("frontFog", false); if (ivi.rearFog) m.changeSetting("rearFog", false) }
        Word("Auto", l.headlights == HeadlightMode.AUTO && !l.highBeam, Modifier.weight(1f), 50.dp) { set(HeadlightMode.AUTO, false) }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Word("Low", l.headlights == HeadlightMode.ON && !l.highBeam, Modifier.weight(1f), 50.dp) { set(HeadlightMode.ON, false) }
        Word("High", l.highBeam, Modifier.weight(1f), 50.dp) { set(HeadlightMode.ON, true) }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        if (m.has("front_fog")) Word("Front fog", ivi.frontFog, Modifier.weight(1f), 50.dp, size = 15f) { ivi.touched(); ivi.setFog(true, !ivi.frontFog) }
        if (m.has("rear_fog")) Word("Rear fog", ivi.rearFog, Modifier.weight(1f), 50.dp, size = 15f) { ivi.touched(); ivi.setFog(false, !ivi.rearFog) }
        Word("Hazard", l.hazard, Modifier.weight(1f), 50.dp, size = 15f) { lamp { m.toggleHazard() } }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for ((n, d) in listOf("Turn left" to com.gemai.gemcar.Turn.LEFT, "Turn right" to com.gemai.gemcar.Turn.RIGHT)) Word(n, l.turn == d, Modifier.weight(1f), 50.dp, size = 15f) { lamp { m.act2(m.vehicle.setTurn(if (l.turn == d) com.gemai.gemcar.Turn.OFF else d)) } } }
    @Composable fun auto(name: String, id: String, x: Modifier, yes: String, no: String) { val on = m.flag(id); Part(name, on, x, yes, no) { lamp { m.changeSetting(id, !on) } } }
    val high = ivi.garage.has("auto_high"); val home = ivi.garage.has("way_home")
    if (high && home) Two({ auto("High beam", "adaptiveLights", it, "Automatic", "By hand") }, { auto("Way home", "headlightExit", it, "Lit", "Dark") }, 8)
    else if (high) auto("High beam", "adaptiveLights", Modifier.fillMaxWidth(), "Automatic", "By hand") else if (home) auto("Way home", "headlightExit", Modifier.fillMaxWidth(), "Lit", "Dark")
    Word("Light show", false, Modifier.fillMaxWidth(), 50.dp) { ivi.touched(); if (m.car.parked) ivi.scenes.show() else ivi.tell("The light show is for when we're parked") }
    return
    }
    Head("Cabin light")
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for (v in listOf("Off", "Auto", "On")) Word(v, (m.pref("domeLights") ?: "Auto") == v, Modifier.weight(1f), 46.dp) { mood { m.changeSetting("domeLights", v) } } }
    if (!ivi.garage.has("mood")) return
    val mo = m.car.mood; val two = mo.doors != null && !mo.flow; val doors = two && ivi.moodDoors
    val now = if (doors) mo.doors!! else mo.rgb
    fun paint(rgb: Int) = mood { if (two) m.setMoodColours(if (doors) mo.rgb else rgb, if (doors) rgb else mo.doors, false) else m.setMoodColours(rgb, null, false) }
    Head("Mood light") { Pill(if (mo.on) "On" else "Off", mo.on) { mood { m.toggleMood() } } }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Word("One", mo.on && !two && !mo.flow, Modifier.weight(1f), 46.dp) { mood { m.setMoodColours(mo.rgb, null, false) } }
        if (ivi.garage.has("mood_two")) Word("Two", mo.on && two, Modifier.weight(1f), 46.dp) { mood { ivi.moodDoors = true; m.setMoodColours(mo.rgb, mo.doors ?: other(mo.rgb), false) } }
        Word("Flowing", mo.on && mo.flow, Modifier.weight(1f), 46.dp) { mood { m.setMoodColours(mo.rgb, mo.doors, true) } }
    }
    if (two) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for ((n, d) in listOf("Dashboard" to false, "Doors" to true)) Word(n, false, Modifier.weight(1f).border(2.dp, if (doors == d) C.on else Color.Transparent, RoundedCornerShape(16.dp)), 40.dp, color = Color(0xFF000000 or (if (d) mo.doors!! else mo.rgb).toLong())) { mood { ivi.moodDoors = d } } }
    else Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        for ((n, rgb) in MOODS) Box(Modifier.size(42.dp).border(2.dp, if (mo.on && !mo.flow && now == rgb) C.on else Color.Transparent, CircleShape).semantics { contentDescription = n }.tap { paint(rgb) }.padding(5.dp).clip(CircleShape).background(Color(0xFF000000 or rgb.toLong())))
    }
    Hue(now, mo.flow) { paint(it) }
    val v = (ivi.moodLevel * 10).roundToInt()
    Line("Brightness", "${v * 10}%")
    Bar(v, 10, steps = false, height = 38.dp, label = "Mood light brightness", min = 1) { x -> mood { ivi.moodLevel = x / 10f; if (!mo.on) m.toggleMood() } }
}
/** A colour that goes with [rgb], for the doors until the driver picks one: a third of the circle further. */
private fun other(rgb: Int): Int { val h = FloatArray(3); android.graphics.Color.colorToHSV(rgb or (255 shl 24), h); return android.graphics.Color.HSVToColor(floatArrayOf((h[0] + 160f) % 360f, h[1].coerceAtLeast(.6f), 1f)) and 0xFFFFFF }

/** Every colour there is: slide or tap. */
@Composable
private fun Hue(now: Int, off: Boolean, pick: (Int) -> Unit) {
    val set by rememberUpdatedState(pick); val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(now or (255 shl 24), it) }
    Box(Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(15.dp)).background(Brush.horizontalGradient(WHEEL)).semantics { contentDescription = "Mood light colour" }.pointerInput(Unit) {
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume(); var last = -1
            fun at(x: Float) { val h = ((x / size.width).coerceIn(0f, .999f) * 60).toInt(); if (h != last) { last = h; set(android.graphics.Color.HSVToColor(floatArrayOf(h * 6f, .74f, 1f)) and 0xFFFFFF) } }
            at(d.position.x)
            while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; at(c.position.x); c.consume() }
        }
    }.drawWithContent {
        drawContent()
        if (!off && hsv[1] > .2f) { val x = hsv[0] / 360f * size.width; drawRoundRect(Color.White, androidx.compose.ui.geometry.Offset((x - 4.dp.toPx()).coerceIn(4f, size.width - 12.dp.toPx()), 5.dp.toPx()), androidx.compose.ui.geometry.Size(8.dp.toPx(), size.height - 10.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())) }
    })
}

// ====================================================================== SOS

@Composable
private fun ColumnScope.SosPanel(ivi: Ivi) {
    val m = ivi.m; val at = m.sosAt
    if (at != null) {
        val left = (5 - (ivi.clock - at) / 1000).coerceIn(0, 5)
        Head("Emergency SOS")
        Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
            T("$left", 128f, C.end, 300, line = 1f)
            Spacer(Modifier.height(18.dp))
            T("Calling ${m.emergencyNumber}" + (m.emergencyContact.takeIf { it.isNotBlank() }?.let { " and sending $it your location" } ?: ""), 18f, C.t2, lines = 3, align = TextAlign.Center)
        }
        Word("Cancel", true, Modifier.fillMaxWidth(), 64.dp, size = 19f, weight = 500) { m.cancelSos() }
    } else {
        Head("Emergency SOS")
        Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center) { T(m.sosSent.orEmpty().replace(" · ", "\n"), 20f, lines = 8, line = 1.45f) }
        Word("Done", true, Modifier.fillMaxWidth(), 64.dp, size = 19f, weight = 500) { m.cancelSos() }
    }
}
