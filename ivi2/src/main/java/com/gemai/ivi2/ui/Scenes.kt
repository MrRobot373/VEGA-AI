package com.gemai.ivi2.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gemai.demoui.voice.VoicePhase
import com.gemai.gemcar.CarState
import com.gemai.gemcar.Gear
import com.gemai.gemcar.Rider
import com.gemai.gemcar.Trip
import com.gemai.gemcar.Turn
import com.gemai.gemcar.Tyres
import com.gemai.gemcar.Weather
import com.gemai.gemcar.WindowPos
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Scenes
import com.gemai.ivi2.core.Shot
import com.gemai.ivi2.core.Watch
import kotlinx.coroutines.delay

/** Getting in, leaving, a nap, a light show: the picture has the screen to itself, with a few words beside it. A touch ends it. */
@Composable
fun BoxScope.SceneView(ivi: Ivi) {
    val s = ivi.scenes; val play = s.play ?: return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(play) { while (true) { now = System.currentTimeMillis(); delay(500) } }
    Box(Modifier.fillMaxSize().tap("Back to the car") { ivi.touched(); s.stop() })
    var words by remember { mutableStateOf("" to "") }; if (s.title.isNotEmpty()) words = s.title to s.line
    val a by animateFloatAsState(if (s.title.isNotEmpty()) 1f else 0f, tween(900), label = "words")
    if (a > 0f) Column(Modifier.align(Alignment.CenterEnd).width(560.dp).padding(end = 60.dp).alpha(a), Arrangement.spacedBy(12.dp)) {
        if (play == Scenes.Play.ARRIVE) { T(words.second, 28f, C.t2, 300, lines = 2); T(words.first, 60f, C.t, 300, lines = 3, line = 1.12f, tight = true) }
        else { T(words.first, 60f, C.t, 300, lines = 3, line = 1.12f, tight = true); T(words.second, 28f, C.t2, 300) }
    }
    val nap = s.nap
    val b by animateFloatAsState(if (play == Scenes.Play.NAP && nap != null || play == Scenes.Play.LEAVE && s.title.isEmpty()) 1f else 0f, tween(2400), label = "clock")
    if (b > 0f) Column(Modifier.align(Alignment.CenterEnd).width(520.dp).padding(end = 60.dp).alpha(b), Arrangement.spacedBy(14.dp)) {
        T(java.text.SimpleDateFormat("h:mm", java.util.Locale.ENGLISH).format(java.util.Date(now)), 118f, Color(0xFFB9C0C6), 300, line = 1f, tight = true, even = true)
        if (nap != null) {
            val left = ((nap.until - now) / 1000).coerceAtLeast(0).toInt()
            T(if (left <= 90) "Waking you in $left seconds" else "Waking you in ${Scenes.length(left).first}", 22f, C.t2)
            Spacer(Modifier.height(10.dp)); Row { Pill("Wake me now") { ivi.touched(); s.stop() } }
        } else T("Locked", 22f, C.t3)
    }
}

/** While somebody talks with Gem its light sits on their side of the car: the driver's is the right, here in India. */
@Composable
fun BoxScope.VoiceLight(ivi: Ivi) {
    val v = ivi.m.voice; val on = v.visible && (v.phase == VoicePhase.LISTENING || v.phase == VoicePhase.THINKING || v.phase == VoicePhase.SPEAKING)
    val a by animateFloatAsState(if (on) 1f else 0f, tween(320), label = "light"); if (a <= 0f) return
    val x by animateFloatAsState(when (ivi.speaker) { Ivi.Side.DRIVER -> 1f; Ivi.Side.PASSENGER -> 0f; null -> .5f }, tween(420), label = "side")
    val loud by animateFloatAsState(if (v.phase == VoicePhase.LISTENING) v.level else if (v.phase == VoicePhase.SPEAKING) .45f + .25f * ((v.wordTick % 2)) else .2f, tween(120), label = "loud")
    Canvas(Modifier.fillMaxSize()) {
        val c = Offset(size.width * x, size.height * (if (x < .02f || x > .98f) .55f else 1f)); val r = size.height * (.42f + .16f * loud)
        drawCircle(Brush.radialGradient(0f to Color(0xFF9CCBFF).copy(alpha = .36f * a), .35f to Color(0xFF6FA9FF).copy(alpha = .17f * a), 1f to Color(0x006FA9FF), center = c, radius = r), r, c)
    }
}

// ---------------------------------------------------------------- settings: what Gem says by itself

@Composable
fun ColumnScope.WatchPage(ivi: Ivi) {
    Back("Gem speaks first") { ivi.page = "" }
    val on = ivi.option("watch", true)
    Scroll(8) {
        Switch(ivi, "watch", true, "Speak up by itself")
        if (on) {
            for (w in ivi.watch.offered()) { val id = "watch." + w.name; val yes = ivi.option(id, true); Item(w.title, w.hint, if (yes) "check" else null, height = 58.dp, subLines = 2) { ivi.touched(); ivi.keep(id, !yes) } }
            Line("Tell me above", "${ivi.limit} km/h")
            Bar((ivi.limit - 40) / 10, 10, steps = false, height = 46.dp, label = "Speed to mention", min = 0) { ivi.touched(); ivi.limit = 40 + it * 10 }
        }
        Head("Around the car", Modifier.padding(top = 10.dp))
        Switch(ivi, "autoMirrors", true, "Fold mirrors when locked")
        Switch(ivi, "bargeIn", true, "Let me interrupt Gem")
        Switch(ivi, "voiceSide", true, "Light on the speaker's side")
        Item("Try it without the laptop", "Rain, speed, belts, tyres and more", "sparkles", height = 58.dp, subLines = 2) { ivi.touched(); ivi.page = "try" }
    }
}

/** The car of a presentation: what the laptop car sends over the bus can be set here by hand as well. */
@Composable
fun ColumnScope.TryPage(ivi: Ivi) {
    val m = ivi.m; val v = m.vehicle; val c = m.car
    fun set(b: (CarState) -> CarState) { ivi.touched(); v.accept(b(v.state.value)); m.syncCar() }
    @Composable fun choice(title: String, vararg o: Triple<String, Boolean, (CarState) -> CarState>) { Line(title); Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for ((n, on, act) in o) Word(n, on, Modifier.weight(1f), 46.dp, size = 15f) { set(act) } } }
    Back("Try the car") { ivi.page = "watch" }
    if (ivi.link.linked) { T("The laptop car is connected: use its own controls, they come here over the CAN bus.", 16f, C.t2, lines = 4, line = 1.35f); return }
    fun roll(k: Int): (CarState) -> CarState = { s -> s.copy(gear = if (k > 0) Gear.D else Gear.P, speedKmh = k, body = if (k > 0) s.body.copy(locked = true) else s.body) }
    Scroll(9) {
        choice("Speed", Triple("Parked", c.speedKmh == 0, roll(0)), Triple("40", c.speedKmh == 40, roll(40)), Triple("80", c.speedKmh == 80, roll(80)), Triple("120", c.speedKmh == 120, roll(120)))
        val e = c.energy
        choice(if (e.fuel) "Fuel" else "Battery", *listOf(12, 40, 80, 100).map { p -> Triple("$p%", e.batteryPct.toInt() == p) { s: CarState -> s.copy(energy = s.energy.copy(batteryPct = p.toFloat())) } }.toTypedArray())
        if (!e.fuel) {
            Line("Charging cable", if (!e.plugged) "Out" else if (e.fast) "Fast charger" else "Wall box")
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                fun plug(b: () -> com.gemai.gemcar.Outcome) { ivi.touched(); if (c.speedKmh > 0) v.accept(roll(0)(v.state.value)); m.act2(b()); m.syncCar() }
                Word("Unplug", !e.plugged, Modifier.weight(1f), 46.dp, size = 15f) { plug { v.disconnect() } }; Word("Wall box", e.plugged && !e.fast, Modifier.weight(1f), 46.dp, size = 15f) { plug { v.connect(false) } }
                if (ivi.garage.has("dc")) Word("Fast", e.plugged && e.fast, Modifier.weight(1f), 46.dp, size = 15f) { plug { v.connect(true) } }
            }
        }
        val f = c.comfort
        choice("Belts", Triple("Everyone", !f.unbeltedOccupants) { s -> s.copy(comfort = s.comfort.copy(driverBelted = true, passengerBelted = true, rearBelted = listOf(true, true, true))) }, Triple("Driver open", !f.driverBelted) { s -> s.copy(comfort = s.comfort.copy(driverBelted = false)) },
            Triple("Rear open", f.occupied[2] && !f.rearBelted[0]) { s -> s.copy(comfort = s.comfort.copy(occupied = listOf(true, true, true, false, false), rearBelted = listOf(false, true, true))) })
        choice("Rain", *listOf("None", "Light", "Steady", "Heavy").mapIndexed { i, n -> Triple(n, c.weather.rain == i) { s: CarState -> s.copy(weather = s.weather.copy(rain = i)) } }.toTypedArray())
        choice("Glass", Triple("Clear", c.weather.fogFront < .05f && c.weather.fogRear < .05f) { s -> s.copy(weather = s.weather.copy(fogFront = 0f, fogRear = 0f)) }, Triple("Misted", c.weather.fogFront > .5f) { s -> s.copy(weather = s.weather.copy(fogFront = 1f, fogRear = 1f), climate = s.climate.copy(frontDefrost = false, rearDefrost = false)) })
        choice("Tyres", Triple("Fine", !c.tyres.low) { s -> s.copy(tyres = Tyres()) }, Triple("Rear left low", c.tyres.rl < Tyres.LOW_BAR) { s -> s.copy(tyres = Tyres(rl = 1.8f)) })
        choice("On the road for", Triple("A moment", c.trip.sinceBreak < 7200f) { s -> s.copy(trip = Trip(2400f, 360f, 360f, 52)) }, Triple("Two hours", c.trip.sinceBreak >= 7200f) { s -> s.copy(trip = Trip(128_000f, 7260f, 7260f, 98)) })
        choice("Turn signal", Triple("Left", c.lights.turn == Turn.LEFT) { s -> s.copy(lights = s.lights.copy(turn = Turn.LEFT)) }, Triple("Off", c.lights.turn == Turn.OFF) { s -> s.copy(lights = s.lights.copy(turn = Turn.OFF)) }, Triple("Right", c.lights.turn == Turn.RIGHT) { s -> s.copy(lights = s.lights.copy(turn = Turn.RIGHT)) })
        Line("With the key")
        fun key(lock: Boolean, rider: Rider) = set { s -> s.copy(gear = Gear.P, speedKmh = 0, body = s.body.copy(locked = lock, openDoors = emptySet(), lockEvents = s.body.lockEvents + 1), comfort = s.comfort.copy(occupied = listOf(!lock, false, false, false, false), rider = rider)) }
        Two({ Word("Get in", modifier = it, height = 46.dp, size = 15f) { key(false, Rider.NONE) } }, { Word("Lock and leave", modifier = it, height = 46.dp, size = 15f) { key(true, Rider.NONE) } })
        Two({ Word("Leave a child", modifier = it, height = 46.dp, size = 15f) { key(true, Rider.CHILD) } }, { Word("Leave a pet", modifier = it, height = 46.dp, size = 15f) { key(true, Rider.PET) } })
        Two({ Word("Open the boot", c.body.trunkOpen, it, 46.dp, size = 15f) { set { s -> s.copy(body = s.body.copy(trunkOpen = !s.body.trunkOpen)) } } }, { Word("Open a door", c.body.doorsOpen, it, 46.dp, size = 15f) { set { s -> s.copy(body = s.body.copy(locked = false, openDoors = if (s.body.doorsOpen) emptySet() else setOf(WindowPos.REAR_LEFT))) } } })
    }
}
