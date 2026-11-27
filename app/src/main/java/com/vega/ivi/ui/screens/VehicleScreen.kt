package com.vega.ivi.ui.screens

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
import androidx.compose.material.icons.filled.AirlineSeatReclineExtra
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.EvStation
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Weekend
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Window
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vega.ivi.core.VegaController
import com.vega.ivi.ui.Badge
import com.vega.ivi.ui.Chip
import com.vega.ivi.ui.ColorDot
import com.vega.ivi.ui.ControlTile
import com.vega.ivi.ui.Empty
import com.vega.ivi.ui.KeyValue
import com.vega.ivi.ui.Panel
import com.vega.ivi.ui.SectionTitle
import com.vega.ivi.ui.SliderRow
import com.vega.ivi.ui.Stepper
import com.vega.ivi.ui.ToggleRow
import com.vega.ivi.ui.theme.V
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

private val TABS = listOf("quick" to "Quick", "access" to "Doors & access", "windows" to "Windows & mirrors", "lights" to "Lights & wipers",
    "seats" to "Seats", "climate" to "Climate", "ambient" to "Ambient", "modes" to "Modes & security", "cameras" to "Parking", "service" to "Service")

/** Vehicle controls (Tesla "Controls"-style): left tab rail + content. Every control dispatches the same typed command as voice. */
@Composable
fun VehicleScreen(vm: VegaController, tab: String, onTab: (String) -> Unit) {
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(230.dp).fillMaxHeight().background(V.c.surface).padding(top = 20.dp, start = 12.dp, end = 12.dp)) {
            Text("Vehicle", color = V.c.text, fontSize = 24.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 12.dp, bottom = 12.dp))
            TABS.forEach { (id, label) ->
                Text(label, color = if (tab == id) V.c.accent else V.c.text, fontSize = 16.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (tab == id) V.c.raised else Color.Transparent)
                        .clickable { onTab(id) }.padding(horizontal = 12.dp, vertical = 14.dp))
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 28.dp, end = 80.dp, top = 18.dp, bottom = 40.dp)) {
            when (tab) {
                "access" -> AccessTab(vm); "windows" -> WindowsTab(vm); "lights" -> LightsTab(vm); "seats" -> SeatsTab(vm)
                "climate" -> ClimateTab(vm); "ambient" -> AmbientTab(vm); "modes" -> ModesTab(vm); "cameras" -> CamerasTab(vm)
                "service" -> ServiceTab(vm); else -> QuickTab(vm)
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
private fun Tiles(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
private val TW = Modifier.width(170.dp)

@Composable
private fun QuickTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    SectionTitle("Quick controls")
    Tiles {
        ControlTile(if (s.locked) "Locked" else "Unlocked", if (s.locked) Icons.Default.Lock else Icons.Default.LockOpen, !s.locked, TW) { vm.run(if (s.locked) "body.lock.unlock" else "body.lock.lock", "all") }
        ControlTile("Headlights", Icons.Default.Highlight, s.lights.head == HeadLights.LOW || s.lights.head == HeadLights.HIGH, TW, s.lights.head.name.lowercase()) {
            vm.run(if (s.lights.head == HeadLights.LOW || s.lights.head == HeadLights.HIGH) "light.headlights.off" else "light.headlights.on") }
        ControlTile("Hazards", Icons.Default.Flare, s.lights.hazard, TW) { vm.run(if (s.lights.hazard) "light.hazard.off" else "light.hazard.on") }
        ControlTile("Fold mirrors", Icons.Default.DirectionsCar, s.mirrorsFolded.target > 0, TW, enabled = p.has(Feature.POWER_FOLD_MIRRORS)) { vm.run(if (s.mirrorsFolded.target > 0) "mirror.unfold" else "mirror.fold", "both") }
        ControlTile("Glovebox", Icons.Default.Work, s.glovebox.target > 0, TW) { vm.run(if (s.glovebox.target > 0) "body.glovebox.close" else "body.glovebox.open") }
        ControlTile("Child lock", Icons.Default.Security, s.childLock, TW) { vm.run(if (s.childLock) "body.child_lock.off" else "body.child_lock.on") }
        ControlTile("Window lock", Icons.Default.Window, s.windowLock, TW) { vm.run(if (s.windowLock) "body.window_lock.off" else "body.window_lock.on") }
        if (p.has(Feature.SUNROOF)) ControlTile("Sunroof", Icons.Default.WbSunny, s.sunroof.target > 0, TW, "${(s.sunroof.pos * 100).roundToInt()}%") { vm.run(if (s.sunroof.target > 0) "body.sunroof.close" else "body.sunroof.open") }
        ControlTile("Wipers", Icons.Default.WaterDrop, s.wipers.front != WiperMode.OFF, TW, s.wipers.front.name.lowercase()) { vm.run(if (s.wipers.front == WiperMode.OFF) "wiper.front.auto" else "wiper.front.off") }
        ControlTile("Light show", Icons.Default.Lightbulb, false, TW) { vm.run("light.light_show.on") }
    }
    SectionTitle("Drive (simulator)")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Chip("Park", s.parked) { vm.run("sim.park") }
        Chip("Drive 40 km/h", !s.parked) { vm.run("sim.speed", q = 40.0) }
        Chip("Drive 80 km/h", s.drive.speedKmh > 60) { vm.run("sim.speed", q = 80.0) }
    }
    Text("Driving is simulated so you can show safety interlocks (doors and boot won't open while moving).", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun AccessTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    val driver = if (p.steering == SteeringSide.RHD) "fr" else "fl"
    fun label(k: String) = when (k) { driver -> "Driver door"; "fl", "fr" -> "Passenger door"; "rl" -> "Rear left door"; else -> "Rear right door" }
    fun zone(k: String) = when (k) { driver -> "driver"; "fl", "fr" -> "front_passenger"; "rl" -> "rear_left"; else -> "rear_right" }
    SectionTitle("Doors")
    Tiles {
        listOf("fl", "fr", "rl", "rr").take(if (p.doors >= 4) 4 else 2).forEach { k ->
            val d = s.doors.getValue(k)
            ControlTile(label(k), Icons.Default.DoorFront, d.target > 0, TW, if (d.moving) "moving…" else if (d.isOpen) "open" else if (s.doorLocks[k] == true) "locked" else "closed") {
                vm.run(if (d.target > 0) "body.door.close" else "body.door.open", zone(k)) }
        }
        ControlTile("All doors", Icons.Default.DoorFront, s.doors.values.all { it.target > 0 }, TW) { vm.run(if (s.doors.values.all { it.target > 0 }) "body.door.close" else "body.door.open", "all") }
    }
    Text("Manual doors are animated as a simulation; no real actuator is driven.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    SectionTitle("Access")
    Tiles {
        ControlTile(if (p.powertrain == Powertrain.BEV) "Frunk" else "Bonnet", Icons.Default.DirectionsCar, s.hood.target > 0, TW) {
            vm.run(if (p.powertrain == Powertrain.BEV) (if (s.hood.target > 0) "body.frunk.close" else "body.frunk.open") else (if (s.hood.target > 0) "body.hood.close" else "body.hood.open")) }
        ControlTile("Boot", Icons.Default.DirectionsCar, s.trunk.target > 0, TW, if (p.has(Feature.POWER_TAILGATE)) "powered" else "manual") { vm.run(if (s.trunk.target > 0) "body.trunk.close" else "body.trunk.open") }
        if (p.powertrain.liquidFuel) ControlTile("Fuel lid", Icons.Default.LocalGasStation, s.fuelFlap.target > 0, TW) { vm.run(if (s.fuelFlap.target > 0) "body.fuel_flap.close" else "body.fuel_flap.open") }
        if (p.powertrain.hasCng) ControlTile("CNG flap", Icons.Default.LocalGasStation, s.cngFlap.target > 0, TW) { vm.run(if (s.cngFlap.target > 0) "cng.fill_flap.close" else "cng.fill_flap.open") }
        if (p.powertrain.plugIn) ControlTile("Charge port", Icons.Default.EvStation, s.chargeFlap.target > 0, TW) { vm.run(if (s.chargeFlap.target > 0) "body.charge_flap.close" else "body.charge_flap.open") }
        ControlTile("Glovebox", Icons.Default.Work, s.glovebox.target > 0, TW) { vm.run(if (s.glovebox.target > 0) "body.glovebox.close" else "body.glovebox.open") }
        if (p.has(Feature.SUNROOF)) ControlTile("Sunshade", Icons.Default.WbSunny, s.sunshade.target > 0, TW) { vm.run(if (s.sunshade.target > 0) "body.sunshade.close" else "body.sunshade.open") }
    }
    if (p.has(Feature.SUNROOF)) {
        SectionTitle("Sunroof")
        SliderRow("Opening", s.sunroof.target * 100, 0f..100f, "${(s.sunroof.target * 100).roundToInt()}%") { vm.run("body.sunroof.open", q = it.toDouble(), unit = "percent") }
    }
}

@Composable
private fun WindowsTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    val driver = if (p.steering == SteeringSide.RHD) "fr" else "fl"
    SectionTitle("Windows (0 = closed, 100 = fully open)")
    listOf("fl", "fr", "rl", "rr").forEach { k ->
        val w = s.windows.getValue(k)
        val zone = when (k) { driver -> "driver"; "fl", "fr" -> "front_passenger"; "rl" -> "rear_left"; else -> "rear_right" }
        SliderRow(zone.replace('_', ' ').replaceFirstChar { it.uppercase() } + if (w.moving) " · moving" else "", w.target * 100, 0f..100f, "${(w.pos * 100).roundToInt()}%") {
            vm.run("window.set", zone, it.toDouble(), "percent") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
        Chip("Open all", false) { vm.run("window.open", "all") }
        Chip("Vent all", false) { vm.run("window.vent", "all") }
        Chip("Close all", false) { vm.run("window.close", "all") }
    }
    SectionTitle("Mirrors")
    ToggleRow("Folded", s.mirrorsFolded.target > 0, if (p.has(Feature.POWER_FOLD_MIRRORS)) "Power fold" else "Manual fold (not controllable)", enabled = p.has(Feature.POWER_FOLD_MIRRORS)) { vm.run(if (it) "mirror.fold" else "mirror.unfold", "both") }
    ToggleRow("Mirror heating", s.mirrorHeat) { vm.run(if (it) "mirror.heat.on" else "mirror.heat.off") }
}

@Composable
private fun LightsTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    SectionTitle("Headlights")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        HeadLights.entries.forEach { h ->
            Chip(h.name.lowercase().replaceFirstChar { it.uppercase() }, s.lights.head == h) {
                vm.run(when (h) { HeadLights.OFF -> "light.headlights.off"; HeadLights.AUTO -> "light.auto_headlights.on"; HeadLights.LOW -> "light.low_beam.on"; HeadLights.HIGH -> "light.high_beam.on" })
            }
        }
    }
    ToggleRow("Daytime running lights", s.lights.drl) { vm.run(if (it) "light.drl.on" else "light.drl.off") }
    ToggleRow("Front fog lamps", s.lights.fogFront) { vm.run(if (it) "light.front_fog.on" else "light.front_fog.off") }
    ToggleRow("Rear fog lamp", s.lights.fogRear) { vm.run(if (it) "light.rear_fog.on" else "light.rear_fog.off") }
    ToggleRow("Hazard lights", s.lights.hazard) { vm.run(if (it) "light.hazard.on" else "light.hazard.off") }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Chip("◀ Left indicator", s.lights.left) { vm.run(if (s.lights.left) "light.left_indicator.off" else "light.left_indicator.on") }
        Chip("Right indicator ▶", s.lights.right) { vm.run(if (s.lights.right) "light.right_indicator.off" else "light.right_indicator.on") }
        Chip("Flash", false) { vm.run("body.flash") }
    }
    SectionTitle("Front wipers")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WiperMode.entries.forEach { m -> Chip(m.name.lowercase().replaceFirstChar { it.uppercase() }, s.wipers.front == m) { vm.run("wiper.front.${if (m == WiperMode.OFF) "off" else m.name.lowercase()}") } }
        Chip("Wash", false) { vm.run("washer.front.spray") }
    }
    if (p.has(Feature.REAR_WIPER)) ToggleRow("Rear wiper", s.wipers.rear) { vm.run(if (it) "wiper.rear.on" else "wiper.rear.off") }
}

@Composable
private fun SeatsTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    listOf("driver" to "Driver seat", "passenger" to "Passenger seat").forEach { (k, title) ->
        val seat = s.seats.getValue(k)
        SectionTitle(title)
        Panel(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Column(Modifier.weight(1f)) {
                    SliderRow("Forward / back", seat.slide, 0f..100f, "${seat.slide.roundToInt()}%") { vm.run("seat.slide.set", k, it.toDouble(), "percent") }
                    SliderRow("Height", seat.height, 0f..100f, "${seat.height.roundToInt()}%") { vm.run("seat.height.set", k, it.toDouble(), "percent") }
                    SliderRow("Backrest recline", seat.recline, 0f..100f, "${seat.recline.roundToInt()}%") { vm.run("seat.recline.set", k, it.toDouble(), "percent") }
                }
                Column(Modifier.weight(1f)) {
                    SliderRow("Lumbar support", seat.lumbar, 0f..100f, "${seat.lumbar.roundToInt()}%") { vm.run("seat.lumbar.set", k, it.toDouble(), "percent") }
                    SliderRow("Headrest", seat.headrest, 0f..100f, "${seat.headrest.roundToInt()}%") { vm.run("seat.headrest.set", k, it.toDouble(), "percent") }
                    SeatDiagram(seat.slide, seat.height, seat.recline)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Heat", color = V.c.text2, fontSize = 15.sp)
                (0..3).forEach { l -> Chip(if (l == 0) "Off" else "$l", seat.heat == l) { vm.run(if (l == 0) "seat.heat.off" else "seat.heat.set", k, l.toDouble()) } }
                if (p.has(Feature.SEAT_VENT)) {
                    Spacer(Modifier.width(16.dp)); Text("Vent", color = V.c.text2, fontSize = 15.sp)
                    (0..3).forEach { l -> Chip(if (l == 0) "Off" else "$l", seat.vent == l) { vm.run(if (l == 0) "seat.vent.off" else "seat.vent.set", k, l.toDouble()) } }
                }
                if (p.has(Feature.SEAT_MASSAGE)) { Spacer(Modifier.width(16.dp)); Chip("Massage", seat.massage) { vm.run(if (seat.massage) "seat.massage.off" else "seat.massage.on", k) } }
            }
        }
    }
    SectionTitle("Comfort")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Chip("Easy entry", false) { vm.run("seat.memory.easy_entry") }
        Chip("Save position", false) { vm.run("seat.memory.save") }
        Chip("Restore position", false) { vm.run("seat.memory.recall") }
        if (p.has(Feature.HEATED_STEERING)) Chip("Heated steering", s.steeringHeat > 0) { vm.run(if (s.steeringHeat > 0) "steering.heat.off" else "steering.heat.on") }
        Chip("Fold rear seats", s.seats.getValue("rear_left").folded) { vm.run(if (s.seats.getValue("rear_left").folded) "seat.unfold" else "seat.fold", "rear_all") }
    }
}

/** 2D side view of the seat (the reference GLB has no seat nodes, so seat motion is shown here, not on the 3D car). */
@Composable
private fun SeatDiagram(slide: Float, height: Float, recline: Float) {
    val c = V.c
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(120.dp).padding(top = 8.dp)) {
        val baseX = size.width * 0.25f + slide / 100f * size.width * 0.35f
        val baseY = size.height * 0.75f - height / 100f * size.height * 0.2f
        drawLine(c.line, androidx.compose.ui.geometry.Offset(0f, size.height * 0.9f), androidx.compose.ui.geometry.Offset(size.width, size.height * 0.9f), 4f)
        drawRoundRect(c.accent, androidx.compose.ui.geometry.Offset(baseX, baseY), androidx.compose.ui.geometry.Size(size.width * 0.28f, 18f), androidx.compose.ui.geometry.CornerRadius(8f))
        val angle = Math.toRadians((100 + recline * 0.35).toDouble())
        val len = size.height * 0.6f
        drawLine(c.accent, androidx.compose.ui.geometry.Offset(baseX + 6f, baseY), androidx.compose.ui.geometry.Offset(baseX + 6f + (len * kotlin.math.cos(angle)).toFloat(), baseY - (len * kotlin.math.sin(angle)).toFloat()), 18f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

@Composable
fun ClimateTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    val h = s.hvac
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionTitle("Climate")
        Spacer(Modifier.width(16.dp))
        Text("Inside ${"%.1f".format(h.cabinTemp)}°C · Outside ${h.outsideTemp.roundToInt()}°C", color = V.c.text2, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    }
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Driver", color = V.c.text2, fontSize = 13.sp)
                Stepper("%.1f°".format(h.tempDriver), { vm.run("hvac.temp.set", "driver", (h.tempDriver - 0.5).coerceAtLeast(Hvac.MIN_T), "degree") }, { vm.run("hvac.temp.set", "driver", (h.tempDriver + 0.5).coerceAtMost(Hvac.MAX_T), "degree") }, big = true)
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Fan", color = V.c.text2, fontSize = 13.sp)
                Stepper(if (h.auto) "Auto" else "${h.fan}", { vm.run("hvac.relative.fan_down") }, { vm.run("hvac.relative.fan_up") })
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Passenger" + if (h.sync) " · synced" else "", color = V.c.text2, fontSize = 13.sp)
                Stepper("%.1f°".format(h.tempPassenger), { vm.run("hvac.temp.set", "passenger", (h.tempPassenger - 0.5).coerceAtLeast(Hvac.MIN_T), "degree") }, { vm.run("hvac.temp.set", "passenger", (h.tempPassenger + 0.5).coerceAtMost(Hvac.MAX_T), "degree") }, big = true)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Tiles {
        ControlTile("Climate", Icons.Default.PowerSettingsNew, h.power, TW) { vm.run(if (h.power) "hvac.climate.off" else "hvac.climate.on") }
        ControlTile("A/C", Icons.Default.AcUnit, h.ac, TW) { vm.run(if (h.ac) "hvac.ac.off" else "hvac.ac.on") }
        ControlTile("Auto", Icons.Default.Autorenew, h.auto, TW) { vm.run(if (h.auto) "hvac.auto.off" else "hvac.auto.on") }
        ControlTile("Sync", Icons.Default.Autorenew, h.sync, TW) { vm.run(if (h.sync) "hvac.sync.off" else "hvac.sync.on") }
        ControlTile("Recirculate", Icons.Default.Air, h.recirc, TW) { vm.run(if (h.recirc) "hvac.recirc.off" else "hvac.recirc.on") }
        ControlTile("Front defrost", Icons.Default.Window, h.defrostFront, TW) { vm.run(if (h.defrostFront) "hvac.front_defrost.off" else "hvac.front_defrost.on") }
        ControlTile("Rear defrost", Icons.Default.Window, h.defrostRear, TW) { vm.run(if (h.defrostRear) "hvac.rear_defrost.off" else "hvac.rear_defrost.on") }
        ControlTile("Heater", Icons.Default.LocalFireDepartment, h.power && !h.ac && h.tempDriver >= 26, TW) { vm.run(if (h.tempDriver >= 26 && !h.ac) "hvac.heater.off" else "hvac.heater.on") }
        if (p.has(Feature.AIR_PURIFIER)) ControlTile("Purifier", Icons.Default.Air, h.purifier, TW) { vm.run(if (h.purifier) "hvac.air_purifier.off" else "hvac.air_purifier.on") }
        if (p.has(Feature.REAR_CLIMATE)) ControlTile("Rear climate", Icons.Default.Weekend, h.rearOn, TW) { vm.run(if (h.rearOn) "hvac.rear_climate.off" else "hvac.rear_climate.on") }
        ControlTile("Eco", Icons.Default.Spa, h.eco, TW) { vm.run(if (h.eco) "hvac.eco_climate.off" else "hvac.eco_climate.on") }
    }
    SectionTitle("Airflow")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(Airflow.FACE to "face", Airflow.FEET to "feet", Airflow.FACE_FEET to "mixed", Airflow.WINDSHIELD to "glass").forEach { (a, k) ->
            Chip(a.name.lowercase().replace("_", " + ").replaceFirstChar { it.uppercase() }, h.airflow == a) { vm.run("hvac.mode.$k") }
        }
        Chip("Max cool", false) { vm.run("hvac.mode.max_cool") }
        Chip("Max heat", false) { vm.run("hvac.mode.max_heat") }
    }
    AirflowGraphic(h.power, h.fan, h.airflow, h.tempDriver < h.cabinTemp)
}

@Composable
private fun AirflowGraphic(on: Boolean, fan: Int, flow: Airflow, cooling: Boolean) {
    val col = if (cooling) Color(0xFF64B6D9) else Color(0xFFE6AD52)
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(90.dp).padding(top = 10.dp)) {
        if (!on) return@Canvas
        val rows = when (flow) { Airflow.FACE -> listOf(0.3f); Airflow.FEET -> listOf(0.8f); Airflow.FACE_FEET -> listOf(0.3f, 0.8f); Airflow.WINDSHIELD -> listOf(0.1f) }
        rows.forEach { y -> repeat(1 + fan) { i ->
            val x0 = size.width * 0.1f + i * size.width * 0.1f
            drawLine(col.copy(alpha = 0.25f + 0.08f * fan), androidx.compose.ui.geometry.Offset(x0, size.height * y), androidx.compose.ui.geometry.Offset(x0 + size.width * 0.06f, size.height * y), 6f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        } }
    }
}

@Composable
private fun AmbientTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    if (!p.has(Feature.AMBIENT)) { Empty("No ambient lighting", "This vehicle profile has no ambient lighting. Enable it in Master Studio."); return }
    val a = s.ambient
    SectionTitle("Ambient lighting")
    ToggleRow("Ambient lights", a.on) { vm.run(if (it) "cabin.light.ambient.on" else "cabin.light.ambient.off") }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(vertical = 10.dp)) {
        listOf("#3D7BFF", "#2EC4D6", "#2ECC71", "#FFB000", "#FF3B3B", "#FF6FA8", "#9B59B6", "#F5F5F0").forEach { hex ->
            ColorDot(Color(android.graphics.Color.parseColor(hex)), a.color.equals(hex, true)) { vm.run("cabin.color.ambient.set", color = hex) }
        }
    }
    SliderRow("Brightness", a.brightness.toFloat(), 0f..100f, "${a.brightness}%") { vm.run("cabin.brightness.ambient.set", q = it.toDouble(), unit = "percent") }
    SectionTitle("Themes")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("ocean", "sunset", "relax").forEach { t -> Chip(t.replaceFirstChar { it.uppercase() }, a.theme.equals(t, true)) { vm.run("cabin.theme.$t") } }
    }
    Box(Modifier.padding(top = 18.dp).fillMaxWidth().height(70.dp).clip(RoundedCornerShape(14.dp))
        .background(if (a.on) Color(android.graphics.Color.parseColor(a.color)).copy(alpha = a.brightness / 100f * 0.8f) else V.c.raised), contentAlignment = Alignment.Center) {
        Text(if (a.on) "Cabin preview" else "Ambient off", color = V.c.text, fontSize = 14.sp)
    }
}

@Composable
private fun ModesTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val m = s.modes
    SectionTitle("Modes")
    Tiles {
        ControlTile("Sentry", Icons.Default.Visibility, m.sentry, TW, "simulated") { vm.run(if (m.sentry) "security.sentry.off" else "security.sentry.on") }
        ControlTile("Camp", Icons.Default.Weekend, m.camp, TW) { vm.run(if (m.camp) "security.camp.off" else "security.camp.on") }
        ControlTile("Pet", Icons.Default.Pets, m.pet, TW) { vm.run(if (m.pet) "security.pet.off" else "security.pet.on") }
        ControlTile("Car wash", Icons.Default.WaterDrop, m.carWash, TW) { vm.run(if (m.carWash) "security.carwash.off" else "security.carwash.on") }
        ControlTile("Valet", Icons.Default.Security, m.valet, TW) { vm.run(if (m.valet) "security.valet.off" else "security.valet.on") }
        ControlTile("Keep climate", Icons.Default.AcUnit, m.keepClimate, TW) { vm.run(if (m.keepClimate) "security.keep_climate.off" else "security.keep_climate.on") }
        ControlTile("Dashcam", Icons.Default.CameraAlt, m.dashcam, TW) { vm.run(if (m.dashcam) "security.dashcam.off" else "security.dashcam.on") }
        ControlTile("Alarm", Icons.Default.Security, m.alarm, TW) { vm.run(if (m.alarm) "security.alarm.off" else "security.alarm.on") }
    }
    Text("Modes run on the simulated vehicle. Pet and camp modes are demonstrations, not a safety guarantee.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun CamerasTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    SectionTitle("Parking view")
    Panel(Modifier.fillMaxWidth()) {
        Badge("NO CAMERA FEED CONNECTED", V.c.warning)
        Spacer(Modifier.height(10.dp))
        Text("Camera views need the vehicle's camera feed through an OEM integration. This demo shows simulated parking-sensor distances instead.", color = V.c.text2, fontSize = 14.sp)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("Front" to 1.8, "Rear" to if (s.drive.gear == com.vega.ivi.vehicle.Gear.R) 0.6 else 2.4, "Left" to 0.9, "Right" to 1.1).forEach { (k, d) ->
                Column(Modifier.clip(RoundedCornerShape(12.dp)).background(V.c.raised).padding(16.dp)) {
                    Text(k, color = V.c.text2, fontSize = 13.sp)
                    Text("${"%.1f".format(d)} m", color = if (d < 1.0) V.c.warning else V.c.text, fontSize = 26.sp, fontWeight = FontWeight.Light)
                }
            }
        }
    }
}

@Composable
private fun ServiceTab(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    SectionTitle("Vehicle")
    Panel(Modifier.fillMaxWidth()) {
        KeyValue("Profile", "${p.name} (${p.client})")
        KeyValue("Powertrain", p.powertrain.label)
        KeyValue("Body", p.body.label)
        KeyValue("Steering", if (p.steering == SteeringSide.RHD) "Right-hand drive" else "Left-hand drive")
        KeyValue("Odometer", "${s.drive.odometerKm.roundToInt()} km")
        KeyValue("Trip A / B", "${"%.1f".format(s.drive.tripAKm)} / ${"%.1f".format(s.drive.tripBKm)} km")
        KeyValue("Next service (demo schedule)", "in ${(15000 - s.drive.odometerKm % 15000).roundToInt()} km")
        KeyValue("Data source", "VEGA simulator · values marked demo")
    }
    SectionTitle("Tyre pressure")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("fl" to "Front left", "fr" to "Front right", "rl" to "Rear left", "rr" to "Rear right").forEach { (k, l) ->
            val b = s.tpmsBar.getValue(k)
            Column(Modifier.clip(RoundedCornerShape(12.dp)).background(V.c.raised).padding(16.dp)) {
                Text(l, color = V.c.text2, fontSize = 13.sp)
                Text("$b bar", color = if (b < 2.0) V.c.warning else V.c.text, fontSize = 24.sp, fontWeight = FontWeight.Light)
            }
        }
    }
    SectionTitle("Warnings")
    if (s.faults.isEmpty()) Text("No active warnings.", color = V.c.ok, fontSize = 15.sp)
    else s.faults.forEach { Text("• $it", color = V.c.warning, fontSize = 15.sp) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp)) {
        Chip("Reset trip A", false) { vm.run("trip.reset.a") }
        Chip("Reset trip B", false) { vm.run("trip.reset.b") }
    }
}
