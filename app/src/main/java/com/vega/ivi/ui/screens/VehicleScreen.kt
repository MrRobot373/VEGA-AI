package com.vega.ivi.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EvStation
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Weekend
import androidx.compose.material.icons.filled.Window
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.outlined.AirlineSeatReclineNormal
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vega.ivi.core.VegaController
import com.vega.ivi.ui.Button
import com.vega.ivi.ui.ColorDot
import com.vega.ivi.ui.Divider
import com.vega.ivi.ui.Empty
import com.vega.ivi.ui.IconToggle
import com.vega.ivi.ui.KeyValue
import com.vega.ivi.ui.ListRow
import com.vega.ivi.ui.ScreenTitle
import com.vega.ivi.ui.Section
import com.vega.ivi.ui.Segmented
import com.vega.ivi.ui.SliderRow
import com.vega.ivi.ui.Stepper
import com.vega.ivi.ui.Tag
import com.vega.ivi.ui.ToggleRow
import com.vega.ivi.ui.VSlider
import com.vega.ivi.ui.WebScene
import com.vega.ivi.ui.theme.V
import com.vega.ivi.ui.toJson
import com.vega.ivi.vehicle.Airflow
import com.vega.ivi.vehicle.Feature
import com.vega.ivi.vehicle.HeadLights
import com.vega.ivi.vehicle.Hvac
import com.vega.ivi.vehicle.Powertrain
import com.vega.ivi.vehicle.VehicleCommand
import com.vega.ivi.vehicle.WiperMode
import com.vega.ivi.voice.nlu.Quantity
import com.vega.ivi.voice.nlu.SteeringSide
import kotlin.math.roundToInt

private data class Tab(val id: String, val label: String, val icon: ImageVector)
private val TABS = listOf(
    Tab("controls", "Controls", Icons.Outlined.Tune), Tab("climate", "Climate", Icons.Outlined.Thermostat),
    Tab("seats", "Seats", Icons.Outlined.AirlineSeatReclineNormal), Tab("lights", "Lights", Icons.Outlined.Lightbulb),
    Tab("locks", "Locks", Icons.Outlined.Lock), Tab("ambient", "Ambient", Icons.Filled.Palette),
    Tab("modes", "Modes", Icons.Outlined.DirectionsCar), Tab("parking", "Parking", Icons.Outlined.Videocam), Tab("service", "Service", Icons.Outlined.Build),
)

/** Vehicle controls: icon rail + content. Every control dispatches the same typed command as voice. */
@Composable
fun VehicleScreen(vm: VegaController, tab: String, onTab: (String) -> Unit) {
    val current = TABS.firstOrNull { it.id == tab }?.id ?: "controls"
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(220.dp).fillMaxHeight().padding(top = 26.dp, start = 14.dp, end = 10.dp)) {
            Text("Vehicle", color = V.c.text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 14.dp, bottom = 16.dp))
            TABS.forEach { t ->
                val sel = t.id == current
                val bg by animateColorAsState(if (sel) V.c.surface else Color.Transparent, tween(180), label = "tab")
                Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable { onTab(t.id) }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(t.icon, null, tint = if (sel) V.c.text else V.c.text2, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(t.label, color = if (sel) V.c.text else V.c.text2, fontSize = 16.sp, fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal)
                }
            }
        }
        AnimatedContent(current, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "vtab", modifier = Modifier.weight(1f).fillMaxHeight()) { t ->
            when (t) {
                "climate" -> ClimateTab(vm)
                "seats" -> SeatsTab(vm)
                else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 76.dp, top = 26.dp, bottom = 40.dp)) {
                    when (t) {
                        "lights" -> LightsTab(vm); "locks" -> LocksTab(vm); "ambient" -> AmbientTab(vm); "modes" -> ModesTab(vm)
                        "parking" -> ParkingTab(vm); "service" -> ServiceTab(vm); else -> ControlsTab(vm)
                    }
                }
            }
        }
    }
}

private fun VegaController.run(i: String, zone: String? = null, q: Double? = null, unit: String? = null, color: String? = null) {
    val o = sim.dispatch(VehicleCommand(i, zone, q?.let { listOf(Quantity(it, unit)) } ?: emptyList(), color))
    o.focus?.let { request(focus = it) }
    if (!o.ok) toast(o.en)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Toggles(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) { content() }

private fun pct(f: Float) = "${(f * 100).roundToInt()}%"

// ---------------------------------------------------------------- controls
@Composable
private fun ControlsTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    ScreenTitle("Controls")
    Section("Access")
    Toggles {
        IconToggle(if (s.locked) Icons.Default.Lock else Icons.Default.LockOpen, if (s.locked) "Locked" else "Unlocked", !s.locked) { vm.run(if (s.locked) "body.lock.unlock" else "body.lock.lock", "all") }
        val frunk = p.has(Feature.FRUNK)
        IconToggle(Icons.Default.DirectionsCar, if (frunk) "Frunk" else "Bonnet", s.hood.target > 0, sub = if (s.hood.isOpen) "Open" else "Closed") {
            vm.run(if (frunk) (if (s.hood.target > 0) "body.frunk.close" else "body.frunk.open") else (if (s.hood.target > 0) "body.hood.close" else "body.hood.open")) }
        IconToggle(Icons.Default.DirectionsCar, "Trunk", s.trunk.target > 0, sub = if (s.trunk.isOpen) "Open" else "Closed") { vm.run(if (s.trunk.target > 0) "body.trunk.close" else "body.trunk.open") }
        if (p.powertrain.plugIn) IconToggle(Icons.Default.EvStation, "Charge port", s.chargeFlap.target > 0) { vm.run(if (s.chargeFlap.target > 0) "body.charge_flap.close" else "body.charge_flap.open") }
        if (p.powertrain.liquidFuel) IconToggle(Icons.Default.LocalGasStation, "Fuel lid", s.fuelFlap.target > 0) { vm.run(if (s.fuelFlap.target > 0) "body.fuel_flap.close" else "body.fuel_flap.open") }
        if (p.powertrain.hasCng) IconToggle(Icons.Default.LocalGasStation, "CNG flap", s.cngFlap.target > 0) { vm.run(if (s.cngFlap.target > 0) "cng.fill_flap.close" else "cng.fill_flap.open") }
        IconToggle(Icons.Default.Work, "Glovebox", s.glovebox.target > 0) { vm.run(if (s.glovebox.target > 0) "body.glovebox.close" else "body.glovebox.open") }
        IconToggle(Icons.Default.DirectionsCar, "Fold mirrors", s.mirrorsFolded.target > 0, enabled = p.has(Feature.POWER_FOLD_MIRRORS)) { vm.run(if (s.mirrorsFolded.target > 0) "mirror.unfold" else "mirror.fold", "both") }
        if (p.has(Feature.SUNROOF)) IconToggle(Icons.Default.WbSunny, "Sunroof", s.sunroof.target > 0, sub = pct(s.sunroof.pos)) { vm.run(if (s.sunroof.target > 0) "body.sunroof.close" else "body.sunroof.open") }
    }
    Section("Windows") {
        Segmented(listOf("close" to "Close all", "vent" to "Vent", "open" to "Open all"), null, Modifier.width(360.dp)) { vm.run("window.$it", "all") }
    }
    val driver = if (p.steering == SteeringSide.RHD) "fr" else "fl"
    listOf("fl", "fr", "rl", "rr").forEach { k ->
        val w = s.windows.getValue(k)
        val zone = when (k) { driver -> "driver"; "fl", "fr" -> "front_passenger"; "rl" -> "rear_left"; else -> "rear_right" }
        val name = when (zone) { "driver" -> "Driver"; "front_passenger" -> "Passenger"; "rear_left" -> "Rear left"; else -> "Rear right" }
        SliderRow(name, w.target * 100, 0f..100f, if (w.moving) "Moving · ${pct(w.pos)}" else if (w.pos < 0.01f) "Closed" else pct(w.pos)) { vm.run("window.set", zone, it.toDouble(), "percent") }
    }
    Section("Simulation")
    Segmented(listOf(0.0 to "Parked", 40.0 to "Drive 40 km/h", 80.0 to "Drive 80 km/h"), if (s.parked) 0.0 else if (s.drive.speedKmh > 60) 80.0 else 40.0, Modifier.width(480.dp)) {
        if (it == 0.0) vm.run("sim.park") else vm.run("sim.speed", q = it)
    }
    Text("Driving is simulated so the safety interlocks can be shown: doors and the trunk stay shut while moving.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
}

// ---------------------------------------------------------------- climate (cabin airflow scene)
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClimateTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    val h = s.hvac
    val dark = V.c.dark
    val state = remember(h, s.seats, p.steering, dark) {
        mapOf("hvac" to mapOf("power" to h.power, "ac" to h.ac, "fan" to if (h.power) h.fan else 0, "airflow" to h.airflow.name, "tempDriver" to h.tempDriver,
            "tempPassenger" to h.tempPassenger, "cabinTemp" to h.cabinTemp, "defrostFront" to h.defrostFront, "defrostRear" to h.defrostRear, "rearOn" to h.rearOn),
            "seats" to s.seats.mapValues { mapOf("heat" to it.value.heat, "vent" to it.value.vent) },
            "steering" to p.steering.name, "theme" to if (dark) "dark" else "light").toJson()
    }
    fun temp(zone: String, t: Double) = vm.run("hvac.temp.set", zone, t.coerceIn(Hvac.MIN_T, Hvac.MAX_T), "degree")
    Row(Modifier.fillMaxSize().padding(top = 26.dp, bottom = 18.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 24.dp)) {
            ScreenTitle("Climate", "Inside ${"%.1f".format(h.cabinTemp)}°  ·  Outside ${h.outsideTemp.roundToInt()}°")
            Box(Modifier.weight(1f).fillMaxWidth()) {
                WebScene("cabin.html", state, Modifier.fillMaxSize()) { msg ->
                    if (!msg.contains("\"seatHeat\"")) return@WebScene
                    val seat = Regex("\"seat\":\"(\\w+)\"").find(msg)?.groupValues?.get(1) ?: return@WebScene
                    val lvl = s.seats[seat]?.heat ?: 0
                    if (seat.startsWith("rear") && !p.has(Feature.REAR_SEAT_HEAT)) { vm.toast("Rear seat heating isn't fitted on ${p.name}."); return@WebScene }
                    vm.run(if (lvl >= 3) "seat.heat.off" else "seat.heat.set", seat, (lvl + 1).toDouble())
                }
            }
            Text("Tap a seat to heat it. Drag across the cabin to aim the air.", color = V.c.text3, fontSize = 13.sp)
        }
        Column(Modifier.width(470.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 76.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                Text(if (h.power) "On" else "Off", color = V.c.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                com.vega.ivi.ui.VSwitch(h.power) { vm.run(if (it) "hvac.climate.on" else "hvac.climate.off") }
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Stepper("%.1f°".format(h.tempDriver), { temp("driver", h.tempDriver - 0.5) }, { temp("driver", h.tempDriver + 0.5) }, big = true, sub = "Driver")
            }
            Row(Modifier.fillMaxWidth()) {
                Stepper("%.1f°".format(h.tempPassenger), { temp("passenger", h.tempPassenger - 0.5) }, { temp("passenger", h.tempPassenger + 0.5) }, big = true, sub = if (h.sync) "Passenger · synced" else "Passenger")
            }
            Spacer(Modifier.height(10.dp))
            Row { Text("Fan", color = V.c.text, fontSize = 15.sp, modifier = Modifier.weight(1f)); Text(if (h.auto) "Auto · ${h.fan}" else "${h.fan}", color = V.c.text2, fontSize = 15.sp) }
            VSlider(h.fan.toFloat(), 1f..Hvac.MAX_FAN.toFloat()) { vm.run("hvac.fan.set", q = it.roundToInt().toDouble()) }
            Spacer(Modifier.height(10.dp))
            Segmented(listOf(Airflow.FACE to "Face", Airflow.FACE_FEET to "Both", Airflow.FEET to "Feet", Airflow.WINDSHIELD to "Screen"), h.airflow) {
                vm.run(when (it) { Airflow.FACE -> "hvac.mode.face"; Airflow.FEET -> "hvac.mode.feet"; Airflow.FACE_FEET -> "hvac.mode.mixed"; Airflow.WINDSHIELD -> "hvac.mode.glass" })
            }
            Spacer(Modifier.height(16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallToggle(Icons.Default.AcUnit, "A/C", h.ac) { vm.run(if (h.ac) "hvac.ac.off" else "hvac.ac.on") }
                SmallToggle(Icons.Default.Autorenew, "Auto", h.auto) { vm.run(if (h.auto) "hvac.auto.off" else "hvac.auto.on") }
                SmallToggle(Icons.Default.ToggleOn, "Sync", h.sync) { vm.run(if (h.sync) "hvac.sync.off" else "hvac.sync.on") }
                SmallToggle(Icons.Default.Air, "Recirculate", h.recirc) { vm.run(if (h.recirc) "hvac.recirc.off" else "hvac.recirc.on") }
                SmallToggle(Icons.Default.Window, "Front defrost", h.defrostFront) { vm.run(if (h.defrostFront) "hvac.front_defrost.off" else "hvac.front_defrost.on") }
                SmallToggle(Icons.Default.Window, "Rear defrost", h.defrostRear) { vm.run(if (h.defrostRear) "hvac.rear_defrost.off" else "hvac.rear_defrost.on") }
                if (p.has(Feature.AIR_PURIFIER)) SmallToggle(Icons.Default.Spa, "Purifier", h.purifier) { vm.run(if (h.purifier) "hvac.air_purifier.off" else "hvac.air_purifier.on") }
                if (p.has(Feature.REAR_CLIMATE)) SmallToggle(Icons.Default.Weekend, "Rear climate", h.rearOn) { vm.run(if (h.rearOn) "hvac.rear_climate.off" else "hvac.rear_climate.on") }
            }
        }
    }
}

@Composable
private fun SmallToggle(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (active) V.c.accentSoft else Color.Transparent, tween(200), label = "st")
    Row(Modifier.height(48.dp).clip(RoundedCornerShape(12.dp)).background(if (active) bg else V.c.surface).clickable(onClick = onClick).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (active) V.c.accent else V.c.text2, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = if (active) V.c.accent else V.c.text, fontSize = 14.sp)
    }
}

// ---------------------------------------------------------------- seats (3D seat)
@Composable
private fun SeatsTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    var which by remember { mutableStateOf("driver") }
    val seat = s.seats.getValue(which)
    val state = remember(seat) {
        mapOf("seat" to mapOf("slide" to seat.slide, "height" to seat.height, "recline" to seat.recline, "tilt" to seat.tilt, "lumbar" to seat.lumbar,
            "headrest" to seat.headrest, "heat" to seat.heat, "vent" to seat.vent, "massage" to seat.massage)).toJson()
    }
    Row(Modifier.fillMaxSize().padding(top = 22.dp, bottom = 16.dp)) {
        Column(Modifier.weight(1.1f).fillMaxHeight().padding(start = 24.dp)) {
            ScreenTitle("Seats")
            Segmented(listOf("driver" to "Driver", "passenger" to "Passenger"), which, Modifier.width(320.dp).padding(top = 14.dp)) { which = it }
            WebScene("seat.html", state, Modifier.weight(1f).fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button("Easy entry") { vm.run("seat.memory.easy_entry") }
                Button("Save position") { vm.run("seat.memory.save") }
                Button("Restore") { vm.run("seat.memory.recall") }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 76.dp, top = 54.dp)) {
            SliderRow("Forward / back", seat.slide, 0f..100f, "${seat.slide.roundToInt()}%") { vm.run("seat.slide.set", which, it.toDouble(), "percent") }
            SliderRow("Height", seat.height, 0f..100f, "${seat.height.roundToInt()}%") { vm.run("seat.height.set", which, it.toDouble(), "percent") }
            SliderRow("Backrest", seat.recline, 0f..100f, "${seat.recline.roundToInt()}%") { vm.run("seat.recline.set", which, it.toDouble(), "percent") }
            SliderRow("Cushion tilt", seat.tilt, 0f..100f, "${seat.tilt.roundToInt()}%") { vm.run("seat.tilt.set", which, it.toDouble(), "percent") }
            SliderRow("Lumbar", seat.lumbar, 0f..100f, "${seat.lumbar.roundToInt()}%") { vm.run("seat.lumbar.set", which, it.toDouble(), "percent") }
            SliderRow("Headrest", seat.headrest, 0f..100f, "${seat.headrest.roundToInt()}%") { vm.run("seat.headrest.set", which, it.toDouble(), "percent") }
            Section("Heating")
            Segmented(listOf(0 to "Off", 1 to "1", 2 to "2", 3 to "3"), seat.heat) { vm.run(if (it == 0) "seat.heat.off" else "seat.heat.set", which, it.toDouble()) }
            if (p.has(Feature.SEAT_VENT)) {
                Section("Ventilation")
                Segmented(listOf(0 to "Off", 1 to "1", 2 to "2", 3 to "3"), seat.vent) { vm.run(if (it == 0) "seat.vent.off" else "seat.vent.set", which, it.toDouble()) }
            }
            if (p.has(Feature.SEAT_MASSAGE)) ToggleRow("Massage", seat.massage) { vm.run(if (it) "seat.massage.on" else "seat.massage.off", which) }
            if (p.has(Feature.HEATED_STEERING)) ToggleRow("Heated steering wheel", s.steeringHeat > 0) { vm.run(if (it) "steering.heat.on" else "steering.heat.off") }
            ToggleRow("Rear seats folded", s.seats.getValue("rear_left").folded) { vm.run(if (it) "seat.fold" else "seat.unfold", "rear_all") }
        }
    }
}

// ---------------------------------------------------------------- lights
@Composable
private fun LightsTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    ScreenTitle("Lights")
    Section("Headlights")
    Segmented(listOf(HeadLights.OFF to "Off", HeadLights.AUTO to "Auto", HeadLights.LOW to "On", HeadLights.HIGH to "High beam"), s.lights.head, Modifier.width(520.dp)) { h ->
        vm.run(when (h) { HeadLights.OFF -> "light.headlights.off"; HeadLights.AUTO -> "light.auto_headlights.on"; HeadLights.LOW -> "light.low_beam.on"; HeadLights.HIGH -> "light.high_beam.on" })
    }
    Spacer(Modifier.height(8.dp))
    ToggleRow("Daytime running lights", s.lights.drl) { vm.run(if (it) "light.drl.on" else "light.drl.off") }
    Divider()
    ToggleRow("Front fog lights", s.lights.fogFront) { vm.run(if (it) "light.front_fog.on" else "light.front_fog.off") }
    Divider()
    ToggleRow("Rear fog light", s.lights.fogRear) { vm.run(if (it) "light.rear_fog.on" else "light.rear_fog.off") }
    Divider()
    ToggleRow("Hazard lights", s.lights.hazard) { vm.run(if (it) "light.hazard.on" else "light.hazard.off") }
    Section("Indicators")
    Segmented(listOf("left" to "Left", "off" to "Off", "right" to "Right"), if (s.lights.left) "left" else if (s.lights.right) "right" else "off", Modifier.width(420.dp)) {
        when (it) { "left" -> vm.run("light.left_indicator.on"); "right" -> vm.run("light.right_indicator.on"); else -> { vm.run("light.left_indicator.off"); vm.run("light.right_indicator.off") } }
    }
    Section("Wipers") { Button("Wash") { vm.run("washer.front.spray") } }
    Segmented(WiperMode.entries.map { it to it.name.lowercase().replaceFirstChar { c -> c.uppercase() }.replace("Intermittent", "Interval") }, s.wipers.front) {
        vm.run("wiper.front.${if (it == WiperMode.OFF) "off" else it.name.lowercase()}")
    }
    if (p.has(Feature.REAR_WIPER)) ToggleRow("Rear wiper", s.wipers.rear) { vm.run(if (it) "wiper.rear.on" else "wiper.rear.off") }
    Section("Show")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button("Flash lights", icon = Icons.Default.Flare) { vm.run("body.flash") }
        Button("Light show", icon = Icons.Default.Lightbulb) { vm.run("light.light_show.on") }
    }
}

// ---------------------------------------------------------------- locks
@Composable
private fun LocksTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    val driver = if (p.steering == SteeringSide.RHD) "fr" else "fl"
    ScreenTitle("Locks & doors")
    Section("Doors") { Button(if (s.locked) "Unlock all" else "Lock all", primary = true) { vm.run(if (s.locked) "body.lock.unlock" else "body.lock.lock", "all") } }
    listOf("fl", "fr", "rl", "rr").take(if (p.doors >= 4) 4 else 2).forEach { k ->
        val d = s.doors.getValue(k)
        val zone = when (k) { driver -> "driver"; "fl", "fr" -> "front_passenger"; "rl" -> "rear_left"; else -> "rear_right" }
        val name = when (zone) { "driver" -> "Driver door"; "front_passenger" -> "Passenger door"; "rear_left" -> "Rear left door"; else -> "Rear right door" }
        ListRow(name, sub = (if (d.moving) "Moving" else if (d.isOpen) "Open" else "Closed") + " · " + (if (s.doorLocks[k] == true) "locked" else "unlocked")) {
            Button(if (d.target > 0) "Close" else "Open") { vm.run(if (d.target > 0) "body.door.close" else "body.door.open", zone) }
        }
        Divider()
    }
    Text("Manual doors are animated as a simulation. No real actuator is driven.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
    Section("Safety")
    ToggleRow("Child lock (rear doors)", s.childLock) { vm.run(if (it) "body.child_lock.on" else "body.child_lock.off") }
    Divider()
    ToggleRow("Lock passenger windows", s.windowLock) { vm.run(if (it) "body.window_lock.on" else "body.window_lock.off") }
}

// ---------------------------------------------------------------- ambient
@Composable
private fun AmbientTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    ScreenTitle("Ambient lighting")
    if (!p.has(Feature.AMBIENT)) { Empty("No ambient lighting", "${p.name} isn't fitted with ambient lighting. It can be enabled in Master Studio."); return }
    val a = s.ambient
    val col = runCatching { Color(android.graphics.Color.parseColor(a.color)) }.getOrDefault(V.c.accent)
    Box(Modifier.padding(top = 18.dp).fillMaxWidth().height(110.dp).clip(RoundedCornerShape(18.dp)).background(V.c.surface)) {
        Box(Modifier.fillMaxWidth().height(4.dp).align(Alignment.BottomCenter).background(if (a.on) col.copy(alpha = 0.3f + a.brightness / 140f) else V.c.raised))
        Text(if (a.on) "${a.theme} · ${a.brightness}%" else "Off", color = V.c.text2, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
    }
    ToggleRow("Ambient lights", a.on) { vm.run(if (it) "cabin.light.ambient.on" else "cabin.light.ambient.off") }
    Section("Colour")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("#3D7BFF", "#2EC4D6", "#2ECC71", "#FFB000", "#FF3B3B", "#FF6FA8", "#9B59B6", "#F5F5F0").forEach { hex ->
            ColorDot(Color(android.graphics.Color.parseColor(hex)), a.color.equals(hex, true)) { vm.run("cabin.color.ambient.set", color = hex) }
        }
    }
    SliderRow("Brightness", a.brightness.toFloat(), 0f..100f, "${a.brightness}%") { vm.run("cabin.brightness.ambient.set", q = it.toDouble(), unit = "percent") }
    Section("Themes")
    Segmented(listOf("ocean" to "Ocean", "sunset" to "Sunset", "relax" to "Relax"), a.theme.lowercase(), Modifier.width(420.dp)) { vm.run("cabin.theme.$it") }
}

// ---------------------------------------------------------------- modes
@Composable
private fun ModesTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val m = s.modes
    ScreenTitle("Modes")
    Section("Comfort")
    Toggles {
        IconToggle(Icons.Default.Weekend, "Camp", m.camp) { vm.run(if (m.camp) "security.camp.off" else "security.camp.on") }
        IconToggle(Icons.Default.Pets, "Pet", m.pet) { vm.run(if (m.pet) "security.pet.off" else "security.pet.on") }
        IconToggle(Icons.Default.AcUnit, "Keep climate", m.keepClimate) { vm.run(if (m.keepClimate) "security.keep_climate.off" else "security.keep_climate.on") }
        IconToggle(Icons.Default.WaterDrop, "Car wash", m.carWash) { vm.run(if (m.carWash) "security.carwash.off" else "security.carwash.on") }
    }
    Section("Security")
    Toggles {
        IconToggle(Icons.Default.Visibility, "Sentry", m.sentry) { vm.run(if (m.sentry) "security.sentry.off" else "security.sentry.on") }
        IconToggle(Icons.Default.Sensors, "Dashcam", m.dashcam) { vm.run(if (m.dashcam) "security.dashcam.off" else "security.dashcam.on") }
        IconToggle(Icons.Default.Security, "Valet", m.valet) { vm.run(if (m.valet) "security.valet.off" else "security.valet.on") }
        IconToggle(Icons.Default.Highlight, "Alarm", m.alarm) { vm.run(if (m.alarm) "security.alarm.off" else "security.alarm.on") }
    }
    Text("Modes run on the simulated vehicle. Pet and camp mode are demonstrations, not a safety guarantee.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 18.dp))
}

// ---------------------------------------------------------------- parking
@Composable
private fun ParkingTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    ScreenTitle("Parking", "No camera feed is connected in this demo. Sensor distances are simulated.")
    Section("Sensors")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("Front" to 1.8, "Rear" to if (s.drive.gear == com.vega.ivi.vehicle.Gear.R) 0.6 else 2.4, "Left" to 0.9, "Right" to 1.1).forEach { (k, d) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(V.c.surface).padding(18.dp)) {
                Text(k, color = V.c.text2, fontSize = 13.sp)
                Text("${"%.1f".format(d)} m", color = if (d < 1.0) V.c.warning else V.c.text, fontSize = 30.sp, fontWeight = FontWeight.Light)
            }
        }
    }
}

// ---------------------------------------------------------------- service
@Composable
private fun ServiceTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    ScreenTitle("Service")
    Section("Vehicle")
    KeyValue("Model", p.name); Divider()
    KeyValue("Powertrain", p.powertrain.label); Divider()
    KeyValue("Body", p.body.label); Divider()
    KeyValue("Steering", if (p.steering == SteeringSide.RHD) "Right-hand drive" else "Left-hand drive"); Divider()
    KeyValue("Odometer", "${s.drive.odometerKm.roundToInt()} km"); Divider()
    KeyValue("Next service", "in ${(15000 - s.drive.odometerKm % 15000).roundToInt()} km  ·  demo schedule")
    Section("Tyres")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("fl" to "Front left", "fr" to "Front right", "rl" to "Rear left", "rr" to "Rear right").forEach { (k, l) ->
            val b = s.tpmsBar.getValue(k)
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(V.c.surface).padding(18.dp)) {
                Text(l, color = V.c.text2, fontSize = 13.sp)
                Text("$b bar", color = if (b < 2.0) V.c.warning else V.c.text, fontSize = 26.sp, fontWeight = FontWeight.Light)
            }
        }
    }
    Section("Trips")
    ListRow("Trip A", sub = "${"%.1f".format(s.drive.tripAKm)} km") { Button("Reset") { vm.run("trip.reset.a") } }
    Divider()
    ListRow("Trip B", sub = "${"%.1f".format(s.drive.tripBKm)} km") { Button("Reset") { vm.run("trip.reset.b") } }
    Section("Warnings")
    if (s.faults.isEmpty()) Text("No active warnings", color = V.c.text2, fontSize = 15.sp) else s.faults.forEach { Tag(it, V.c.warning, Modifier.padding(bottom = 6.dp)) }
}
