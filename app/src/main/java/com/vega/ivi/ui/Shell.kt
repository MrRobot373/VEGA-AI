package com.vega.ivi.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EvStation
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vega.ivi.assistant.Card
import com.vega.ivi.comms.NotificationHub
import com.vega.ivi.core.VegaController
import com.vega.ivi.media.AudioSource
import com.vega.ivi.ui.screens.AppsScreen
import com.vega.ivi.ui.screens.AssistantScreen
import com.vega.ivi.ui.screens.CalendarScreen
import com.vega.ivi.ui.screens.EnergyScreen
import com.vega.ivi.ui.screens.MessagesScreen
import com.vega.ivi.ui.screens.MusicScreen
import com.vega.ivi.ui.screens.PhoneScreen
import com.vega.ivi.ui.screens.RadioScreen
import com.vega.ivi.ui.screens.SettingsScreen
import com.vega.ivi.ui.screens.StudioScreen
import com.vega.ivi.ui.screens.VehicleScreen
import com.vega.ivi.ui.theme.V
import com.vega.ivi.vehicle.Gear
import com.vega.ivi.vehicle.Hvac
import com.vega.ivi.vehicle.Powertrain
import com.vega.ivi.vehicle.VehicleCommand
import com.vega.ivi.voice.MicState
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun VegaRoot(vm: VegaController) {
    var route by remember { mutableStateOf<String?>(null) }
    var focus by remember { mutableStateOf<String?>(null) }
    val ui by vm.ui.collectAsState()
    LaunchedEffect(ui) {
        ui?.let { r ->
            r.route?.let { route = if (it == "home") null else it }
            r.focus?.let { focus = it + "#" + r.id }
        }
    }
    Box(Modifier.fillMaxSize().background(V.c.bg)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val paneWidth = (maxWidth * 0.34f).coerceIn(340.dp, 640.dp)
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    VehiclePane(vm, focus?.substringBefore('#'), Modifier.width(paneWidth).fillMaxHeight()) { route = it }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        MapStage(vm, Modifier.fillMaxSize())
                        StatusOverlay(vm, Modifier.align(Alignment.TopEnd)) { route = it }
                        AppPanelHost(vm, route, onRoute = { route = it }, onClose = { route = null })
                    }
                }
                Dock(vm, route) { r -> route = if (route == r) null else r }
            }
        }
        AssistantSheet(vm, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
        CardOverlay(vm, Modifier.align(Alignment.TopCenter).padding(top = 24.dp))
        val toast by vm.toast.collectAsState()
        AnimatedVisibility(toast != null, enter = slideInVertically() + fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp)) {
            Text(toast ?: "", color = V.c.text, fontSize = 15.sp, modifier = Modifier.widthIn(max = 720.dp).clip(RoundedCornerShape(14.dp)).background(V.c.raised).padding(horizontal = 20.dp, vertical = 14.dp))
        }
    }
}

// ------------------------------------------------------------------ vehicle pane (left)
@Composable
fun VehiclePane(vm: VegaController, focus: String?, modifier: Modifier, openRoute: (String) -> Unit) {
    val s by vm.sim.state.collectAsState()
    val studio by vm.store.studio.collectAsState()
    val user by vm.store.user.collectAsState()
    val p = vm.sim.profile
    Column(modifier.background(V.c.bg).padding(start = 24.dp, end = 12.dp, top = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Gear.entries.forEach { g ->
                Text(g.name, color = if (s.drive.gear == g) V.c.text else V.c.text3, fontSize = 20.sp,
                    fontWeight = if (s.drive.gear == g) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(end = 14.dp))
            }
            Fill()
            Badge(if (s.parked) "SIMULATED · PARKED" else "SIMULATED · DRIVING", if (s.parked) V.c.text2 else V.c.warning)
        }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 6.dp)) {
            Text("${s.drive.speedKmh.roundToInt()}", color = V.c.text, fontSize = 64.sp, fontWeight = FontWeight.Light)
            Text(" km/h", color = V.c.text2, fontSize = 16.sp, modifier = Modifier.padding(bottom = 14.dp))
            Fill()
            EnergyReadout(vm, Modifier.padding(bottom = 10.dp)) { openRoute("energy") }
        }
        Text("${studio.brandName} · ${p.name} · ${p.body.label}", color = V.c.text2, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Car3DView(p, s, vm.sim::rendererSnapshot, focus, V.c.dark, Modifier.fillMaxSize())
            val open = buildList {
                s.doors.filterValues { it.isOpen }.keys.forEach { add("Door ${it.uppercase()}") }
                if (s.trunk.isOpen) add("Boot"); if (s.hood.isOpen) add(if (p.powertrain == Powertrain.BEV) "Frunk" else "Bonnet")
                s.windows.filterValues { it.isOpen }.forEach { (k, v) -> add("Window ${k.uppercase()} ${(v.pos * 100).roundToInt()}%") }
                if (s.sunroof.isOpen) add("Sunroof ${(s.sunroof.pos * 100).roundToInt()}%"); if (s.glovebox.isOpen) add("Glovebox")
                if (s.fuelFlap.isOpen) add("Fuel lid"); if (s.chargeFlap.isOpen) add("Charge port"); if (s.cngFlap.isOpen) add("CNG flap")
                if (s.mirrorsFolded.isOpen) add("Mirrors folded")
            }
            Column(Modifier.align(Alignment.TopStart).padding(top = 8.dp)) {
                if (!s.locked) Badge("UNLOCKED", V.c.warning, Modifier.padding(bottom = 4.dp))
                open.take(6).forEach { Badge(it.uppercase(), V.c.accent, Modifier.padding(bottom = 4.dp)) }
                s.faults.forEach { Badge(it.uppercase(), V.c.error, Modifier.padding(bottom = 4.dp)) }
            }
        }
        // quick controls (Tesla-style row under the car)
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            fun cmd(i: String, z: String? = null) = vm.sim.dispatch(VehicleCommand(i, z)).let { o -> o.focus?.let { vm.request(focus = it) }; if (!o.ok) vm.toast(o.en) }
            QuickButton(if (s.locked) Icons.Default.Lock else Icons.Default.LockOpen, if (s.locked) "Locked" else "Unlocked", !s.locked) { cmd(if (s.locked) "body.lock.unlock" else "body.lock.lock", "all") }
            QuickButton(Icons.Default.DirectionsCar, if (p.powertrain == Powertrain.BEV) "Frunk" else "Bonnet", s.hood.target > 0) {
                cmd(if (p.powertrain == Powertrain.BEV) (if (s.hood.target > 0) "body.frunk.close" else "body.frunk.open") else (if (s.hood.target > 0) "body.hood.close" else "body.hood.open"))
            }
            QuickButton(Icons.Default.DirectionsCar, "Boot", s.trunk.target > 0) { cmd(if (s.trunk.target > 0) "body.trunk.close" else "body.trunk.open") }
            if (p.powertrain.plugIn) QuickButton(Icons.Default.EvStation, "Charge port", s.chargeFlap.target > 0) { cmd(if (s.chargeFlap.target > 0) "body.charge_flap.close" else "body.charge_flap.open") }
            if (p.powertrain.liquidFuel) QuickButton(Icons.Default.LocalGasStation, if (p.powertrain == Powertrain.CNG) "Fuel / CNG" else "Fuel lid", s.fuelFlap.target > 0 || s.cngFlap.target > 0) {
                if (p.powertrain == Powertrain.CNG) cmd(if (s.cngFlap.target > 0) "cng.fill_flap.close" else "cng.fill_flap.open")
                else cmd(if (s.fuelFlap.target > 0) "body.fuel_flap.close" else "body.fuel_flap.open")
            }
        }
        if (user.reducedMotion) Spacer(Modifier.height(0.dp))
    }
}

@Composable
private fun QuickButton(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(if (active) V.c.accent.copy(alpha = 0.18f) else V.c.raised), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = if (active) V.c.accent else V.c.text, modifier = Modifier.size(26.dp))
        }
        Text(label, color = V.c.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun EnergyReadout(vm: VegaController, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    val pt = p.powertrain
    val (pct, label) = when (pt) {
        Powertrain.BEV -> s.energy.socPct to "${(p.ratedRangeKm * s.energy.socPct / 100).roundToInt()} km"
        Powertrain.CNG -> s.energy.cngPct to "CNG ${s.energy.cngPct.roundToInt()}% · Petrol ${s.energy.fuelPct.roundToInt()}%"
        else -> s.energy.fuelPct to "${((p.tankL ?: 40.0) * s.energy.fuelPct / 100 * 15).roundToInt()} km"
    }
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (pt == Powertrain.BEV) Icons.Default.BatteryChargingFull else Icons.Default.LocalGasStation, null, tint = if (pct < 15) V.c.error else V.c.text2, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Box(Modifier.width(90.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(V.c.raised)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth((pct / 100).toFloat().coerceIn(0f, 1f)).background(if (pct < 15) V.c.error else if (s.energy.charging) V.c.ok else V.c.text2))
            }
            Spacer(Modifier.width(8.dp))
            Text("${pct.roundToInt()}%", color = V.c.text, fontSize = 18.sp)
        }
        Text(label + if (pt.hasHvBattery && pt != Powertrain.BEV) " · EV ${s.energy.socPct.roundToInt()}%" else "", color = V.c.text2, fontSize = 13.sp)
    }
}

// ------------------------------------------------------------------ status overlay on the map
@Composable
fun StatusOverlay(vm: VegaController, modifier: Modifier, openRoute: (String) -> Unit) {
    val user by vm.store.user.collectAsState()
    val s by vm.sim.state.collectAsState()
    val notes by NotificationHub.items.collectAsState()
    val mic by vm.speechIn.state.collectAsState()
    val time by produceState(LocalTime.now()) { while (true) { value = LocalTime.now(); delay(5_000) } }
    val online by produceState(true, vm) { while (true) { value = isOnline(vm.context); delay(5_000) } }
    Row(modifier.padding(top = 16.dp, end = 20.dp).clip(RoundedCornerShape(14.dp)).background(V.c.surface.copy(alpha = 0.94f)).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (user.privacyMode) Icon(Icons.Default.VisibilityOff, "Privacy mode on", tint = V.c.accent, modifier = Modifier.size(20.dp))
        Icon(if (mic == MicState.NO_PERMISSION || mic == MicState.UNAVAILABLE) Icons.Default.MicOff else Icons.Default.Mic,
            "Microphone", tint = if (mic == MicState.LISTENING) V.c.accent else V.c.text3, modifier = Modifier.size(20.dp))
        Icon(if (online) Icons.Default.Wifi else Icons.Default.WifiOff, if (online) "Online" else "Offline", tint = if (online) V.c.text2 else V.c.warning, modifier = Modifier.size(20.dp))
        Box(Modifier.clickable { openRoute("messages") }) {
            Icon(Icons.Default.Notifications, "Notifications", tint = V.c.text2, modifier = Modifier.size(22.dp))
            val n = notes.count { !it.read }
            if (n > 0) Text("$n", color = V.c.onAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).clip(CircleShape).background(V.c.accent).padding(horizontal = 5.dp))
        }
        Text("${s.hvac.outsideTemp.roundToInt()}°C", color = V.c.text2, fontSize = 15.sp)
        Text(time.format(DateTimeFormatter.ofPattern(if (user.use24h) "HH:mm" else "h:mm a", Locale.ENGLISH)), color = V.c.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
    }
}

fun isOnline(ctx: android.content.Context): Boolean {
    val cm = ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

// ------------------------------------------------------------------ dock
@Composable
fun Dock(vm: VegaController, route: String?, open: (String) -> Unit) {
    val s by vm.sim.state.collectAsState()
    val now by vm.player.now.collectAsState()
    val mic by vm.speechIn.state.collectAsState()
    val level by vm.speechIn.level.collectAsState()
    Row(Modifier.fillMaxWidth().height(88.dp).background(V.c.surface).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        DockIcon(Icons.Default.DirectionsCar, "Vehicle", route?.startsWith("vehicle") == true) { open("vehicle/quick") }
        TempControl(s.hvac.tempDriver, s.hvac.power, { d -> vm.sim.dispatch(VehicleCommand("hvac.temp.set", "driver", listOf(com.vega.ivi.voice.nlu.Quantity((s.hvac.tempDriver + d).coerceIn(Hvac.MIN_T, Hvac.MAX_T), "degree")))) }) { open("vehicle/climate") }
        Spacer(Modifier.width(10.dp))
        DockIcon(Icons.Default.Call, "Phone", route == "phone") { open("phone") }
        DockIcon(Icons.Default.Message, "Messages", route == "messages") { open("messages") }
        DockIcon(Icons.Default.MusicNote, "Music", route == "music") { open("music") }
        DockIcon(Icons.Default.Radio, "Radio", route == "radio") { open("radio") }
        DockIcon(Icons.Default.CalendarMonth, "Calendar", route == "calendar") { open("calendar") }
        DockIcon(Icons.Default.Apps, "Apps", route == "apps") { open("apps") }
        Fill()
        // VEGA mic: real recogniser RMS drives the ring
        val listening = mic == MicState.LISTENING
        Box(Modifier.size(64.dp).clip(CircleShape)
            .background(if (listening) Brush.radialGradient(listOf(V.c.accent.copy(alpha = 0.25f + level * 0.6f), V.c.accent.copy(alpha = 0.1f))) else SolidColor(V.c.raised))
            .clickable(role = Role.Button) { if (listening) vm.stopVoice() else vm.listen() }, contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Mic, "Talk to VEGA", tint = if (listening) V.c.accent else V.c.text, modifier = Modifier.size(30.dp))
        }
        Fill()
        if (now.source != AudioSource.NONE) {
            Column(Modifier.widthIn(max = 220.dp).clickable { open(if (now.source == AudioSource.RADIO) "radio" else "music") }) {
                Text(now.title, color = V.c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(now.subtitle, color = V.c.text2, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RoundIcon(if (now.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play/pause", { vm.player.toggle() }, size = 44.dp)
            Spacer(Modifier.width(6.dp))
            RoundIcon(Icons.Default.SkipNext, "Next", { vm.player.next() }, size = 44.dp)
            Spacer(Modifier.width(14.dp))
        }
        RoundIcon(Icons.Default.VolumeDown, "Volume down", { vm.player.adjustVolume(false) }, size = 44.dp)
        Spacer(Modifier.width(6.dp))
        RoundIcon(Icons.Default.VolumeUp, "Volume up", { vm.player.adjustVolume(true) }, size = 44.dp)
        Spacer(Modifier.width(14.dp))
        TempControl(s.hvac.tempPassenger, s.hvac.power, { d -> vm.sim.dispatch(VehicleCommand("hvac.temp.set", "passenger", listOf(com.vega.ivi.voice.nlu.Quantity((s.hvac.tempPassenger + d).coerceIn(Hvac.MIN_T, Hvac.MAX_T), "degree")))) }) { open("vehicle/climate") }
        DockIcon(Icons.Default.Settings, "Settings", route == "settings") { open("settings") }
    }
}

@Composable
private fun DockIcon(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)).background(if (active) V.c.raised else Color.Transparent).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = if (active) V.c.accent else V.c.text, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun TempControl(t: Double, on: Boolean, step: (Double) -> Unit, open: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.ChevronLeft, "Cooler", tint = V.c.text2, modifier = Modifier.size(40.dp).clip(CircleShape).clickable { step(-0.5) })
        Text(if (on) "%.1f°".format(t) else "Off", color = if (on) V.c.text else V.c.text3, fontSize = 22.sp, modifier = Modifier.clickable(onClick = open).padding(horizontal = 4.dp))
        Icon(Icons.Default.ChevronRight, "Warmer", tint = V.c.text2, modifier = Modifier.size(40.dp).clip(CircleShape).clickable { step(0.5) })
    }
}

// ------------------------------------------------------------------ app panel host
@Composable
private fun AppPanelHost(vm: VegaController, route: String?, onRoute: (String) -> Unit, onClose: () -> Unit) {
    AnimatedVisibility(route != null, enter = slideInHorizontally { it / 3 } + fadeIn(), exit = slideOutHorizontally { it / 3 } + fadeOut(),
        modifier = Modifier.fillMaxSize()) {
        AppPanel(vm, route ?: "", onRoute = onRoute, onClose = onClose)
    }
}

@Composable
fun AppPanel(vm: VegaController, route: String, onRoute: (String) -> Unit, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 12.dp).clip(RoundedCornerShape(20.dp)).background(V.c.bg)) {
        when {
            route.startsWith("vehicle") -> VehicleScreen(vm, route.substringAfter('/', "quick")) { onRoute("vehicle/$it") }
            route == "energy" -> EnergyScreen(vm)
            route == "phone" -> PhoneScreen(vm)
            route == "messages" -> MessagesScreen(vm)
            route == "music" -> MusicScreen(vm)
            route == "radio" -> RadioScreen(vm)
            route == "calendar" -> CalendarScreen(vm)
            route == "apps" -> AppsScreen(vm, onRoute)
            route == "settings" -> SettingsScreen(vm, onRoute)
            route == "studio" -> StudioScreen(vm)
            route == "assistant" -> AssistantScreen(vm)
            else -> Empty("Not available", route)
        }
        RoundIcon(Icons.Default.Close, "Close", onClose, size = 48.dp, modifier = Modifier.align(Alignment.TopEnd).padding(14.dp))
    }
}

// ------------------------------------------------------------------ assistant sheet
@Composable
fun AssistantSheet(vm: VegaController, modifier: Modifier) {
    val open by vm.sheetOpen.collectAsState()
    val chat by vm.chat.collectAsState()
    val mic by vm.speechIn.state.collectAsState()
    val partial by vm.speechIn.partial.collectAsState()
    val level by vm.speechIn.level.collectAsState()
    var typed by remember { mutableStateOf("") }
    AnimatedVisibility(open, enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut(), modifier = modifier) {
        Column(Modifier.width(760.dp).clip(RoundedCornerShape(22.dp)).background(V.c.surface).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("VEGA", color = V.c.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Spacer(Modifier.width(12.dp))
                Text(when (mic) {
                    MicState.LISTENING -> "Listening…"; MicState.WAKE_LISTENING -> "Say \"Hey VEGA\""; MicState.PROCESSING -> "Thinking…"
                    MicState.SPEAKING -> "Speaking"; MicState.NO_PERMISSION -> "Microphone permission needed"; MicState.UNAVAILABLE -> "Speech recognition unavailable; type below"
                    MicState.IDLE -> "Tap the mic or type"
                }, color = V.c.text2, fontSize = 14.sp)
                Fill()
                Waveform(if (mic == MicState.LISTENING) level else 0f)
                Spacer(Modifier.width(10.dp))
                RoundIcon(Icons.Default.Close, "Close assistant", { vm.openSheet(false) }, size = 40.dp)
            }
            val listState = rememberLazyListState()
            LaunchedEffect(chat.size) { if (chat.isNotEmpty()) listState.animateScrollToItem(chat.size - 1) }
            LazyColumn(Modifier.fillMaxWidth().height(210.dp).padding(vertical = 10.dp), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(chat) { l ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (l.fromUser) Arrangement.End else Arrangement.Start) {
                        Text(l.text, color = if (l.fromUser) V.c.onAccent else if (l.status == com.vega.ivi.vehicle.Status.REJECTED || l.status == com.vega.ivi.vehicle.Status.UNSUPPORTED) V.c.warning else V.c.text,
                            fontSize = 16.sp, modifier = Modifier.widthIn(max = 560.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (l.fromUser) V.c.accent else V.c.raised).padding(horizontal = 14.dp, vertical = 10.dp))
                    }
                }
                if (mic == MicState.LISTENING && partial.isNotBlank()) item { Text(partial, color = V.c.text2, fontSize = 16.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.End) }
            }
            Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(V.c.raised).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (typed.isEmpty()) Text("Type a command in English, हिंदी or Hinglish", color = V.c.text3, fontSize = 15.sp)
                    BasicTextField(typed, { typed = it }, singleLine = true, textStyle = TextStyle(color = V.c.text, fontSize = 16.sp), cursorBrush = SolidColor(V.c.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { vm.onUserText(typed, false); typed = "" }), modifier = Modifier.fillMaxWidth())
                }
                RoundIcon(Icons.AutoMirrored.Filled.Send, "Send", { vm.onUserText(typed, false); typed = "" }, size = 42.dp, bg = Color.Transparent, tint = V.c.accent)
                RoundIcon(Icons.Default.Mic, "Speak", { vm.listen() }, size = 42.dp, bg = Color.Transparent, tint = if (mic == MicState.LISTENING) V.c.accent else V.c.text)
            }
        }
    }
}

@Composable
private fun Waveform(level: Float) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        val shape = listOf(0.35f, 0.7f, 1f, 0.7f, 0.35f)
        shape.forEach { k -> Box(Modifier.width(4.dp).height((6 + 26 * level * k).dp).clip(RoundedCornerShape(2.dp)).background(if (level > 0.02f) V.c.accent else V.c.text3)) }
    }
}

// ------------------------------------------------------------------ cards
@Composable
fun CardOverlay(vm: VegaController, modifier: Modifier) {
    val card by vm.card.collectAsState()
    val c = card ?: return
    Column(modifier.width(560.dp).clip(RoundedCornerShape(18.dp)).background(V.c.raised).padding(20.dp)) {
        when (c) {
            is Card.CallCountdown -> {
                var left by remember(c) { mutableStateOf(c.seconds) }
                LaunchedEffect(c) { while (left > 0) { delay(1000); left-- } }
                Text("Calling ${c.contact.name}", color = V.c.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                Text(c.contact.number + if (c.contact.demo) " · demo contact" else "", color = V.c.text2, fontSize = 15.sp)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Chip("Cancel", false) { vm.dismissCard() }
                    Chip(if (left > 0) "Call now ($left)" else "Calling…", true) { vm.placeCall(c.contact); vm.dismissCard() }
                }
            }
            is Card.MessagePreview -> {
                Text("${c.app.label} → ${c.contact.name}", color = V.c.text2, fontSize = 14.sp)
                Text("\"${c.body}\"", color = V.c.text, fontSize = 20.sp, modifier = Modifier.padding(vertical = 10.dp))
                Text("VEGA opens ${c.app.label} with this text; the message is sent only when you tap send there.", color = V.c.text3, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Chip("Cancel", false) { vm.dismissCard() }
                    Chip("Open in ${c.app.label}", true) { vm.onCardConfirmed() }
                }
            }
            is Card.ContactChoice -> {
                Text("Which contact?", color = V.c.text, fontSize = 20.sp)
                c.candidates.forEachIndexed { i, ct ->
                    Text("${i + 1}. ${ct.name}  ${ct.number}", color = V.c.text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable { vm.dismissCard(); vm.onUserText(ct.name, false) }.padding(vertical = 10.dp))
                }
                Chip("Cancel", false) { vm.dismissCard() }
            }
        }
    }
}
