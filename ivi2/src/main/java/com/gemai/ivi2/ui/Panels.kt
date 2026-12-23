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
import kotlin.math.roundToInt

/** True in the panel that floats over another app: typing then happens on this app's own screen. */
val LocalOver = compositionLocalOf { false }

/** The rounded dark panel beside the driver, with whatever belongs to the open tab. A ringing phone and SOS come first. */
@Composable
fun Panel(ivi: Ivi, modifier: Modifier = Modifier) = Column(modifier.width(348.dp).height(552.dp).clip(RoundedCornerShape(26.dp)).background(C.panel).then(if (LocalOver.current) Modifier.border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(26.dp)) else Modifier).padding(22.dp), Arrangement.spacedBy(16.dp)) {
    val call = Calls.main
    when {
        ivi.m.sosAt != null || ivi.m.sosSent != null -> SosPanel(ivi)
        Calls.ringing != null -> RingingPanel(ivi, Calls.ringing!!)
        ivi.typing != null && !LocalOver.current -> TypingPanel(ivi, ivi.typing!!)
        ivi.tab == Tab.PHONE && call != null -> CallPanel(ivi, call)
        else -> when (ivi.tab) {
            Tab.CAR -> CarPanel(ivi); Tab.CLIMATE -> ClimatePanel(ivi); Tab.SEATS -> SeatsPanel(ivi); Tab.LIGHTS -> LightsPanel(ivi)
            Tab.MEDIA -> MediaPanel(ivi); Tab.MAP -> MapPanel(ivi); Tab.PHONE -> PhonePanel(ivi); Tab.APPS -> AppsPanel(ivi)
            Tab.MESSAGES -> MessagesPanel(ivi); Tab.NOTES -> NotesPanel(ivi); Tab.MANUAL -> ManualPanel(ivi); Tab.STATUS -> StatusPanel(ivi); Tab.SETTINGS -> SettingsPanel(ivi)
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
    Scroll(13) {
        val open = c.windows.anyOpen
        Head("Windows") { Pill(if (open) "Close all" else "Open all") { ivi.touched(); m.setWindow(null, if (open) 0f else 1f); ivi.shot = if (ivi.shot == Shot.WL) Shot.WL else Shot.WR } }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { for ((l, r) in PLACES) Two({ Pane(ivi, l, it) }, { Pane(ivi, r, it) }) }
        Head("Doors") { Pill(if (c.body.locked) "Locked" else "Unlocked") { ivi.touched(); m.toggleLock(); if (ivi.shot != Shot.TOP) ivi.shot = ivi.carShot() } }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { for ((l, r) in PLACES) Two({ Door(ivi, l, it) }, { Door(ivi, r, it) }) }
        State("Boot", if (c.body.trunkOpen) "Open" else "Closed", c.body.trunkOpen, Modifier.fillMaxWidth()) { ivi.touched(); ivi.shot = Shot.REAR; m.trunkOpen = !m.trunkOpen }
        if (m.has("sunroof")) State("Sunroof", if (c.body.sunroofOpen) "Open" else "Closed", c.body.sunroofOpen, Modifier.fillMaxWidth()) { ivi.touched(); ivi.shot = Shot.TOP; m.sunroofOpen = !m.sunroofOpen }
        State("Child lock", if (c.childLock) "On" else "Off", c.childLock, Modifier.fillMaxWidth()) { ivi.touched(); m.setChildLock(!c.childLock) }
        Head("Wipers", Modifier.padding(top = 4.dp)) { Pill("Wash") { ivi.touched(); m.wash() } }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for (w in WiperMode.entries) Word(w.name.lowercase().replaceFirstChar(Char::uppercase), c.wipers.mode == w, Modifier.weight(1f)) { ivi.touched(); m.setWipers(w) } }
    }
}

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
@Composable private fun Door(ivi: Ivi, p: WindowPos, modifier: Modifier) = Key({ ivi.touched(); ivi.shot = Shot.TOP; ivi.m.toggleDoor(p) }, ivi.m.doorOpen(p), modifier, 46.dp, label = "${p.label} door") { a, _ -> T(p.label, 17f, a) }

// ====================================================================== climate

@Composable
private fun ColumnScope.ClimatePanel(ivi: Ivi) {
    val m = ivi.m; val c = m.car.climate; val f = m.car.comfort
    fun act(b: () -> Unit) { ivi.touched(); ivi.shot = Shot.CABIN; b() }
    Head("Climate") { Pill("Auto", f.auto) { act { m.setClimateAuto(!f.auto) } } }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Round("minus", "Cooler") { act { ivi.warmer(-.5f) } }
        val t = c.driverTemp
        T(degrees(t), if (t % 1f == 0f) 88f else 68f, if (!c.on) C.t3 else if (t <= 20f) C.cool else if (t >= 26f) C.warm else C.t, 300, line = 1f, tight = true, align = TextAlign.Center, modifier = Modifier.weight(1f).height(88.dp).padding(top = if (t % 1f == 0f) 0.dp else 10.dp))
        Round("plus", "Warmer") { act { ivi.warmer(.5f) } }
    }
    val level = if (!c.on) 0 else c.fan
    Line("Fan", if (level == 0) "Off" else if (f.auto) "Auto" else "$level")
    Bar(level, Climate.FAN_MAX, Color(0xFFE6EAED), steps = false, label = "Fan") { v -> act { if (v == 0) m.climatePowered = false else m.fanLevel = v } }
    T("Air to", 16f, C.t2)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Word("Face", f.airFace, Modifier.weight(1f)) { act { m.setAirflow(!f.airFace, f.airFeet, f.airWindshield) } }
        Word("Feet", f.airFeet, Modifier.weight(1f)) { act { m.setAirflow(f.airFace, !f.airFeet, f.airWindshield) } }
        Word("Windscreen", f.airWindshield, Modifier.weight(1f), size = 15f) { act { m.setAirflow(f.airFace, f.airFeet, !f.airWindshield) } }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Word("AC", c.ac && c.on, Modifier.weight(1f)) { act { m.acOn = !(c.ac && c.on); if (!c.on) m.climatePowered = true } }
        Word("Recirculate", c.recirculate, Modifier.weight(1f), size = 15f) { act { m.recirculate = !c.recirculate } }
        Word("Rear glass", c.rearDefrost, Modifier.weight(1f), size = 15f) { act { m.rearDefrost = !c.rearDefrost } }
    }
    Two({ Word("Cool fast", f.maxAc, it) { act { m.setMaxAc(!f.maxAc) } } }, { Word("Clear glass", c.frontDefrost, it) { act { val on = !c.frontDefrost; m.frontDefrost = on; m.rearDefrost = on } } })
}

// ====================================================================== seats

@Composable
private fun ColumnScope.SeatsPanel(ivi: Ivi) {
    val m = ivi.m; val f = m.car.comfort
    val heat = m.spec.level("seat_heat_front_levels").coerceIn(1, 3); val vent = m.spec.level("seat_vent_front_levels").coerceIn(0, 3)
    Scroll {
        for ((z, name, shot) in listOf(Triple(Zone.DRIVER, "Driver", Shot.SEAT), Triple(Zone.PASSENGER, "Passenger", Shot.SEATP))) {
            Head(name)
            fun act(b: () -> Unit) { ivi.touched(); ivi.shot = shot; b() }
            if (vent > 0) Two({ Column(it, Arrangement.spacedBy(8.dp)) { Line("Cool", if (f.vent(z) > 0) "${f.vent(z)}" else "Off"); Bar(f.vent(z), vent, C.cool, label = "$name seat cooling") { v -> act { if (v > 0) m.setSeatHeat(z, 0); m.setSeatVent(z, v) } } } },
                { Column(it, Arrangement.spacedBy(8.dp)) { Line("Heat", if (f.heat(z) > 0) "${f.heat(z)}" else "Off"); Bar(f.heat(z), heat, C.warm, label = "$name seat heating") { v -> act { if (v > 0) m.setSeatVent(z, 0); m.setSeatHeat(z, v) } } } }, 20)
            Two({ Nudge("Seat", "arrow-left", "arrow-right", it, { act { m.setSeat(z.ordinal, position = m.seatPosition[z.ordinal] - .25f) } }) { act { m.setSeat(z.ordinal, position = m.seatPosition[z.ordinal] + .25f) } } },
                { Nudge("Backrest", "rotate-ccw", "rotate-cw", it, { act { m.setSeat(z.ordinal, recline = (m.seatRecline[z.ordinal] + .08f).coerceAtMost(Seats.RECLINE_MAX)) } }) { act { m.setSeat(z.ordinal, recline = (m.seatRecline[z.ordinal] - .08f).coerceAtLeast(Seats.RECLINE_MIN)) } } }, 20)
            if (z == Zone.DRIVER) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x12FFFFFF)))
        }
        if (m.has("steering_heat")) State("Heated steering", if (f.steeringHeat) "On" else "Off", f.steeringHeat, Modifier.fillMaxWidth(), 56.dp) { ivi.touched(); m.setSteeringHeat(!f.steeringHeat) }
    }
}
/** Moves something a step one way or the other. */
@Composable private fun Nudge(name: String, back: String, on: String, modifier: Modifier, a: () -> Unit, b: () -> Unit) = Column(modifier, Arrangement.spacedBy(8.dp)) {
    T(name, 16f, C.t2)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp)) { Key(a, modifier = Modifier.weight(1f), height = 46.dp, label = "$name back") { c, _ -> Spacer(Modifier.weight(1f)); Icon(back, c, 20.dp); Spacer(Modifier.weight(1f)) }; Key(b, modifier = Modifier.weight(1f), height = 46.dp, label = "$name forward") { c, _ -> Spacer(Modifier.weight(1f)); Icon(on, c, 20.dp); Spacer(Modifier.weight(1f)) } }
}

// ====================================================================== lights

private val MOODS = listOf("Amber" to 0xFF9A4D, "White" to 0xFFF0DC, "Blue" to 0x4D9DFF, "Teal" to 0x38D6C4, "Violet" to 0xA07BFF, "Red" to 0xFF4D4D)

@Composable
private fun ColumnScope.LightsPanel(ivi: Ivi) {
    val m = ivi.m; val l = m.car.lights
    fun lamp(b: () -> Unit) { ivi.touched(); ivi.shot = Shot.FRONT; b() }
    fun mood(b: () -> Unit) { ivi.touched(); ivi.shot = Shot.CABIN; b() }
    Head("Headlights")
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        fun set(h: HeadlightMode, high: Boolean) = lamp { m.act2(m.vehicle.setHighBeam(high)); if (!high) m.setHeadlights(h) }
        Word("Off", l.headlights == HeadlightMode.OFF && !l.highBeam, Modifier.weight(1f)) { set(HeadlightMode.OFF, false); m.changeSetting("frontFog", false) }
        Word("Auto", l.headlights == HeadlightMode.AUTO && !l.highBeam, Modifier.weight(1f)) { set(HeadlightMode.AUTO, false) }
        Word("Low", l.headlights == HeadlightMode.ON && !l.highBeam, Modifier.weight(1f)) { set(HeadlightMode.ON, false) }
        Word("High", l.highBeam, Modifier.weight(1f)) { set(HeadlightMode.ON, true) }
    }
    Two({ State("Fog", if (ivi.fog) "On" else "Off", ivi.fog, it, 56.dp) { lamp { val on = !ivi.fog; m.changeSetting("frontFog", on); m.changeSetting("rearFog", on) } } },
        { State("Hazard", if (l.hazard) "On" else "Off", l.hazard, it, 56.dp) { lamp { m.toggleHazard() } } })
    val mo = m.car.mood
    Head("Mood light", Modifier.padding(top = 14.dp)) { Pill(if (mo.on) "On" else "Off", mo.on) { mood { m.toggleMood() } } }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        for ((n, rgb) in MOODS) Box(Modifier.size(44.dp).border(2.dp, if (mo.on && mo.rgb == rgb) C.on else Color.Transparent, CircleShape).padding(5.dp).clip(CircleShape).background(Color(0xFF000000 or rgb.toLong())).semantics { contentDescription = n }.tap { mood { m.moodRgb = rgb; if (!mo.on) m.toggleMood() } })
    }
    val v = (ivi.moodLevel * 10).roundToInt()
    Line("Brightness", "${v * 10}%")
    Bar(v, 10, steps = false, label = "Mood light brightness", min = 1) { x -> mood { ivi.moodLevel = x / 10f; if (!mo.on) m.toggleMood() } }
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
