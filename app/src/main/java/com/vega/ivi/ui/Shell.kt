package com.vega.ivi.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.vega.ivi.vehicle.Status
import com.vega.ivi.vehicle.VehicleCommand
import com.vega.ivi.voice.MicState
import com.vega.ivi.voice.nlu.Quantity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun VegaRoot(vm: VegaController) {
    // The cockpit is designed for a wide head unit (1920×720). On a smaller screen, such as a phone in landscape, draw
    // everything smaller so the layout still has at least MIN_CANVAS to work with, instead of clipping panels.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = minOf(1f, maxWidth / MIN_CANVAS_W, maxHeight / MIN_CANVAS_H)
        val d = androidx.compose.ui.platform.LocalDensity.current
        CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * scale, d.fontScale)) {
            Cockpit(vm)
        }
    }
}

private val MIN_CANVAS_W = 1280.dp
private val MIN_CANVAS_H = 560.dp

@Composable
private fun Cockpit(vm: VegaController) {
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
            val paneWidth = (maxWidth * 0.36f).coerceIn(360.dp, 700.dp)
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    VehiclePane(vm, focus?.substringBefore('#'), Modifier.width(paneWidth).fillMaxHeight())
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        MapStage(vm, Modifier.fillMaxSize())
                        TopStatus(vm, Modifier.align(Alignment.TopEnd))
                        AppSheet(vm, route, onRoute = { route = it }, onClose = { route = null })
                        AssistantBar(vm, Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp))
                    }
                }
                BottomBar(vm, route) { r -> route = if (route == r) null else r }
            }
        }
        CardOverlay(vm, Modifier.align(Alignment.TopCenter).padding(top = 20.dp))
        val toast by vm.toast.collectAsState()
        AnimatedVisibility(toast != null, enter = slideInVertically { -it } + fadeIn(), exit = fadeOut(tween(250)), modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp)) {
            Text(toast ?: "", color = V.c.text, fontSize = 15.sp, modifier = Modifier.widthIn(max = 680.dp).shadow(12.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp)).background(V.c.surface).padding(horizontal = 22.dp, vertical = 14.dp))
        }
    }
}

// ------------------------------------------------------------------ vehicle pane
@Composable
fun VehiclePane(vm: VegaController, focus: String?, modifier: Modifier) {
    val s by vm.sim.state.collectAsState()
    val user by vm.store.user.collectAsState()
    val p = vm.sim.profile
    val dark = V.c.dark
    val accentHex = String.format("#%06X", 0xFFFFFF and android.graphics.Color.argb(255, (V.c.accent.red * 255).toInt(), (V.c.accent.green * 255).toInt(), (V.c.accent.blue * 255).toInt()))
    Column(modifier.background(V.c.pane).padding(start = 28.dp, end = 20.dp, top = 22.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Gear.entries.forEach { g ->
                val on = s.drive.gear == g
                Text(g.name, color = if (on) V.c.text else V.c.text3, fontSize = 17.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.padding(end = 14.dp))
            }
            Fill()
            EnergyReadout(vm) { vm.request(route = "energy") }
        }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 2.dp)) {
            Text("${s.drive.speedKmh.roundToInt()}", color = V.c.text, fontSize = 64.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp)
            Text("km/h", color = V.c.text2, fontSize = 15.sp, modifier = Modifier.padding(start = 6.dp, bottom = 14.dp))
        }
        Text(if (s.parked) "${p.name} · Parked" else "${p.name} · Driving (simulated)", color = V.c.text3, fontSize = 13.sp)
        val front = if (p.has(com.vega.ivi.vehicle.Feature.FRUNK)) "Frunk" else "Bonnet"
        val port = when { p.powertrain.plugIn -> "Charge port"; p.powertrain.hasCng -> "CNG flap"; else -> "Fuel lid" }
        val portOpen = when { p.powertrain.plugIn -> s.chargeFlap.target > 0; p.powertrain.hasCng -> s.cngFlap.target > 0; else -> s.fuelFlap.target > 0 }
        val state = remember(s, p, dark, accentHex) {
            (vm.sim.rendererSnapshot(s) + mapOf(
                "theme" to if (dark) "dark" else "light", "accent" to accentHex,
                "labels" to mapOf("front" to front, "frontOpen" to (s.hood.target > 0), "rear" to "Trunk", "rearOpen" to (s.trunk.target > 0),
                    "port" to port, "portOpen" to portOpen, "locked" to s.locked),
            )).toJson()
        }
        val model = remember(p.id, p.model) { ModelSource.spec(vm.context, p) }
        WebScene("index.html", state, Modifier.weight(1f).fillMaxWidth(), focus = focus, model = model) { msg ->
            val id = Regex("\"id\":\"(\\w+)\"").find(msg)?.groupValues?.get(1) ?: return@WebScene
            if (!msg.contains("\"hotspot\"")) return@WebScene
            val cmd = when (id) {
                "front" -> if (p.has(com.vega.ivi.vehicle.Feature.FRUNK)) (if (s.hood.target > 0) "body.frunk.close" else "body.frunk.open") else (if (s.hood.target > 0) "body.hood.close" else "body.hood.open")
                "rear" -> if (s.trunk.target > 0) "body.trunk.close" else "body.trunk.open"
                "port" -> when { p.powertrain.plugIn -> if (portOpen) "body.charge_flap.close" else "body.charge_flap.open"; p.powertrain.hasCng -> if (portOpen) "cng.fill_flap.close" else "cng.fill_flap.open"; else -> if (portOpen) "body.fuel_flap.close" else "body.fuel_flap.open" }
                "lock" -> if (s.locked) "body.lock.unlock" else "body.lock.lock"
                else -> return@WebScene
            }
            val o = vm.sim.dispatch(VehicleCommand(cmd, if (id == "lock") "all" else null, source = "touch"))
            if (!o.ok) vm.toast(o.en)
        }
        val notes = buildList {
            s.doors.filterValues { it.isOpen }.keys.forEach { add("Door ${it.uppercase()} open") }
            s.windows.filterValues { it.isOpen }.forEach { (k, v) -> add("Window ${k.uppercase()} ${(v.pos * 100).roundToInt()}%") }
            if (s.sunroof.isOpen) add("Sunroof open"); if (s.glovebox.isOpen) add("Glovebox open"); if (s.mirrorsFolded.isOpen) add("Mirrors folded")
        }
        if (s.faults.isNotEmpty()) Text(s.faults.joinToString(" · "), color = V.c.warning, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(notes.joinToString(" · ").ifEmpty { " " }, color = V.c.text2, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (user.reducedMotion) Spacer(Modifier.height(0.dp))
    }
}

@Composable
fun EnergyReadout(vm: VegaController, onClick: () -> Unit) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    val pt = p.powertrain
    val pct = when (pt) { Powertrain.BEV -> s.energy.socPct; Powertrain.CNG -> s.energy.cngPct; else -> s.energy.fuelPct }
    val range = when (pt) {
        Powertrain.BEV -> (p.ratedRangeKm * s.energy.socPct / 100).roundToInt()
        Powertrain.CNG -> ((p.cngKg ?: 10.0) * s.energy.cngPct / 100 * 24).roundToInt()
        else -> ((p.tankL ?: 40.0) * s.energy.fuelPct / 100 * 15).roundToInt()
    }
    Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$range km", color = V.c.text, fontSize = 15.sp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.width(34.dp).height(15.dp).border(1.5.dp, V.c.text2, RoundedCornerShape(4.dp)).padding(2.dp)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((pct / 100).toFloat().coerceIn(0.04f, 1f)).clip(RoundedCornerShape(2.dp))
                .background(if (pct < 15) V.c.error else if (s.energy.charging) V.c.ok else V.c.text))
        }
        Box(Modifier.width(2.dp).height(6.dp).background(V.c.text2))
    }
}

// ------------------------------------------------------------------ status over the map
@Composable
fun TopStatus(vm: VegaController, modifier: Modifier) {
    val user by vm.store.user.collectAsState()
    val s by vm.sim.state.collectAsState()
    val mic by vm.speechIn.state.collectAsState()
    val time by produceState(LocalTime.now().withSecond(0).withNano(0)) { while (true) { value = LocalTime.now().withSecond(0).withNano(0); delay(5_000) } }
    // Binder call to the connectivity service: off the main thread, a busy system_server must not freeze the UI.
    val online by produceState(true, vm) { while (true) { value = withContext(Dispatchers.IO) { isOnline(vm.context) }; delay(5_000) } }
    Row(modifier.padding(top = 18.dp, end = 22.dp).clip(RoundedCornerShape(14.dp)).background(V.c.surface.copy(alpha = 0.92f)).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (user.privacyMode) Icon(Icons.Default.VisibilityOff, "Privacy mode on", tint = V.c.text2, modifier = Modifier.size(18.dp))
        if (mic == MicState.NO_PERMISSION || mic == MicState.UNAVAILABLE) Icon(Icons.Default.MicOff, "Microphone unavailable", tint = V.c.warning, modifier = Modifier.size(18.dp))
        if (!online) Icon(Icons.Default.WifiOff, "Offline", tint = V.c.warning, modifier = Modifier.size(18.dp))
        Text("${s.hvac.outsideTemp.roundToInt()}°", color = V.c.text2, fontSize = 15.sp)
        Text(time.format(DateTimeFormatter.ofPattern(if (user.use24h) "HH:mm" else "h:mm a", Locale.ENGLISH)), color = V.c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

fun isOnline(ctx: android.content.Context): Boolean {
    val cm = ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

// ------------------------------------------------------------------ bottom bar
@Composable
fun BottomBar(vm: VegaController, route: String?, open: (String) -> Unit) {
    val s by vm.sim.state.collectAsState()
    val now by vm.player.now.collectAsState()
    val notes by NotificationHub.items.collectAsState()
    fun setTemp(zone: String, t: Double) = vm.sim.dispatch(VehicleCommand("hvac.temp.set", zone, listOf(Quantity(t.coerceIn(Hvac.MIN_T, Hvac.MAX_T), "degree"))))
    Row(Modifier.fillMaxWidth().height(80.dp).background(V.c.surface).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        BarIcon(Icons.Default.DirectionsCar, "Vehicle", route?.startsWith("vehicle") == true) { open("vehicle/controls") }
        Spacer(Modifier.width(18.dp))
        TempControl(s.hvac.tempDriver, s.hvac.power, { setTemp("driver", s.hvac.tempDriver + it) }) { open("vehicle/climate") }
        Fill()
        BarIcon(Icons.Default.Call, "Phone", route == "phone") { open("phone") }
        BarIcon(Icons.AutoMirrored.Filled.Message, "Messages", route == "messages", badge = notes.count { !it.read }) { open("messages") }
        BarIcon(Icons.Default.MusicNote, "Music", route == "music") { open("music") }
        BarIcon(Icons.Default.Radio, "Radio", route == "radio") { open("radio") }
        BarIcon(Icons.Default.CalendarMonth, "Calendar", route == "calendar") { open("calendar") }
        BarIcon(Icons.Default.Apps, "Apps", route == "apps") { open("apps") }
        Spacer(Modifier.width(12.dp))
        MicButton(vm)
        Fill()
        if (now.source != AudioSource.NONE) {
            Column(Modifier.widthIn(max = 180.dp).clickable { open(if (now.source == AudioSource.RADIO) "radio" else "music") }) {
                Text(now.title, color = V.c.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(now.subtitle, color = V.c.text2, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RoundIcon(if (now.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", { vm.player.toggle() }, size = 44.dp, bg = Color.Transparent)
            RoundIcon(Icons.Default.SkipNext, "Next", { vm.player.next() }, size = 44.dp, bg = Color.Transparent)
            Spacer(Modifier.width(10.dp))
        }
        Icon(Icons.Default.KeyboardArrowLeft, "Volume down", tint = V.c.text2, modifier = Modifier.size(40.dp).clip(CircleShape).clickable { vm.player.adjustVolume(false) }.padding(8.dp))
        Icon(Icons.AutoMirrored.Filled.VolumeUp, "Volume", tint = V.c.text, modifier = Modifier.size(26.dp))
        Icon(Icons.Default.KeyboardArrowRight, "Volume up", tint = V.c.text2, modifier = Modifier.size(40.dp).clip(CircleShape).clickable { vm.player.adjustVolume(true) }.padding(8.dp))
        Spacer(Modifier.width(18.dp))
        TempControl(s.hvac.tempPassenger, s.hvac.power, { setTemp("passenger", s.hvac.tempPassenger + it) }) { open("vehicle/climate") }
        Spacer(Modifier.width(10.dp))
        BarIcon(Icons.Outlined.Settings, "Settings", route == "settings") { open("settings") }
    }
}

@Composable
private fun BarIcon(icon: ImageVector, label: String, active: Boolean, badge: Int = 0, onClick: () -> Unit) {
    val tint by animateColorAsState(if (active) V.c.accent else V.c.text, tween(200), label = "bar")
    Box(Modifier.size(width = 60.dp, height = 64.dp).press(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(28.dp))
        if (badge > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp).size(9.dp).clip(CircleShape).background(V.c.accent))
        val dot by animateFloatAsState(if (active) 1f else 0f, tween(200), label = "dot")
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(4.dp).alpha(dot).clip(CircleShape).background(V.c.accent))
    }
}

@Composable
private fun MicButton(vm: VegaController) {
    val mic by vm.speechIn.state.collectAsState()
    val level by vm.speechIn.level.collectAsState()
    val listening = mic == MicState.LISTENING
    val scale by animateFloatAsState(if (listening) 1f + level * 0.18f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "mic")
    val bg by animateColorAsState(if (listening) V.c.accent else V.c.raised, tween(200), label = "micbg")
    Box(Modifier.size(56.dp).scale(scale).clip(CircleShape).background(bg).press({ if (listening) vm.stopVoice() else vm.listen() }), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Mic, "Talk to VEGA", tint = if (listening) V.c.onAccent else V.c.text, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun TempControl(t: Double, on: Boolean, step: (Double) -> Unit, open: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.KeyboardArrowLeft, "Cooler", tint = V.c.text2, modifier = Modifier.size(40.dp).clip(CircleShape).clickable { step(-0.5) }.padding(8.dp))
        Text(if (on) "%.1f°".format(t) else "Off", color = if (on) V.c.text else V.c.text3, fontSize = 22.sp, fontWeight = FontWeight.Light,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = open).padding(horizontal = 4.dp))
        Icon(Icons.Default.KeyboardArrowRight, "Warmer", tint = V.c.text2, modifier = Modifier.size(40.dp).clip(CircleShape).clickable { step(0.5) }.padding(8.dp))
    }
}

// ------------------------------------------------------------------ app sheet
@Composable
private fun AppSheet(vm: VegaController, route: String?, onRoute: (String) -> Unit, onClose: () -> Unit) {
    AnimatedVisibility(route != null, enter = slideInVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { it / 6 } + fadeIn(tween(180)),
        exit = slideOutVertically(tween(200)) { it / 8 } + fadeOut(tween(160)), modifier = Modifier.fillMaxSize()) {
        var last by remember { mutableStateOf(route ?: "") }
        if (route != null) last = route
        Box(Modifier.fillMaxSize().padding(14.dp).shadow(24.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).background(V.c.pane)) {
            AnimatedContent(last.substringBefore('/'), transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "app") { key ->
                Box(Modifier.fillMaxSize()) {
                    when (key) {
                        "vehicle" -> VehicleScreen(vm, last.substringAfter('/', "controls")) { onRoute("vehicle/$it") }
                        "energy" -> EnergyScreen(vm)
                        "phone" -> PhoneScreen(vm)
                        "messages" -> MessagesScreen(vm)
                        "music" -> MusicScreen(vm)
                        "radio" -> RadioScreen(vm)
                        "calendar" -> CalendarScreen(vm)
                        "apps" -> AppsScreen(vm, onRoute)
                        "settings" -> SettingsScreen(vm, onRoute)
                        "studio" -> StudioScreen(vm)
                        "assistant" -> AssistantScreen(vm)
                        else -> Empty("Not available", key)
                    }
                }
            }
            RoundIcon(Icons.Default.Close, "Close", onClose, size = 44.dp, bg = V.c.raised, modifier = Modifier.align(Alignment.TopEnd).padding(16.dp))
        }
    }
}

// ------------------------------------------------------------------ assistant
@Composable
fun AssistantBar(vm: VegaController, modifier: Modifier) {
    val open by vm.sheetOpen.collectAsState()
    val chat by vm.chat.collectAsState()
    val mic by vm.speechIn.state.collectAsState()
    val partial by vm.speechIn.partial.collectAsState()
    val level by vm.speechIn.level.collectAsState()
    var typing by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    AnimatedVisibility(open, enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
        exit = slideOutVertically(tween(220)) { it } + fadeOut(), modifier = modifier) {
        Column(Modifier.width(680.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // last exchange
            val lastUser = chat.lastOrNull { it.fromUser }
            val lastReplies = chat.takeLastWhile { !it.fromUser }.takeLast(2)
            if (lastUser != null || lastReplies.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().shadow(18.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(V.c.surface).padding(horizontal = 24.dp, vertical = 18.dp)) {
                    lastUser?.let { Text(it.text, color = V.c.text2, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    AnimatedContent(lastReplies.joinToString("\n") { it.text }, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "reply") { txt ->
                        val warn = lastReplies.any { it.status == Status.REJECTED || it.status == Status.UNSUPPORTED }
                        Text(txt, color = if (warn) V.c.warning else V.c.text, fontSize = 19.sp, lineHeight = 26.sp, modifier = Modifier.padding(top = if (lastUser != null) 8.dp else 0.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            // bar
            Row(Modifier.fillMaxWidth().height(64.dp).shadow(18.dp, RoundedCornerShape(32.dp)).clip(RoundedCornerShape(32.dp)).background(V.c.surface).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Orb(mic == MicState.LISTENING, level) { if (mic == MicState.LISTENING) vm.stopVoice() else vm.listen() }
                Spacer(Modifier.width(14.dp))
                Box(Modifier.weight(1f)) {
                    if (typing) {
                        if (typed.isEmpty()) Text("Type in English, हिंदी or Hinglish", color = V.c.text3, fontSize = 16.sp)
                        BasicTextField(typed, { typed = it }, singleLine = true, textStyle = TextStyle(color = V.c.text, fontSize = 16.sp, fontFamily = com.vega.ivi.ui.theme.Inter),
                            cursorBrush = SolidColor(V.c.accent), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { vm.onUserText(typed, false); typed = "" }), modifier = Modifier.fillMaxWidth())
                    } else {
                        val hint = when (mic) {
                            MicState.LISTENING -> partial.ifBlank { "Listening…" }
                            MicState.PROCESSING -> "…"
                            MicState.SPEAKING -> "VEGA"
                            MicState.WAKE_LISTENING -> "Say \"Hey VEGA\""
                            MicState.NO_PERMISSION -> "Allow the microphone in Settings › Permissions"
                            MicState.UNAVAILABLE -> "Speech recognition isn't available here. Type instead."
                            MicState.IDLE -> "Tap to speak"
                        }
                        Text(hint, color = if (mic == MicState.LISTENING && partial.isNotBlank()) V.c.text else V.c.text2, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (typing && typed.isNotBlank()) RoundIcon(Icons.AutoMirrored.Filled.Send, "Send", { vm.onUserText(typed, false); typed = "" }, size = 44.dp, bg = Color.Transparent, tint = V.c.accent)
                RoundIcon(Icons.Default.Keyboard, "Type", { typing = !typing }, size = 44.dp, bg = Color.Transparent, tint = if (typing) V.c.accent else V.c.text2)
                RoundIcon(Icons.Default.History, "History", { vm.request(route = "assistant") }, size = 44.dp, bg = Color.Transparent, tint = V.c.text2)
                RoundIcon(Icons.Default.Close, "Close", { typing = false; vm.openSheet(false) }, size = 44.dp, bg = Color.Transparent, tint = V.c.text2)
            }
        }
    }
}

/** Listening orb: size and glow follow the recogniser's real microphone level. */
@Composable
private fun Orb(listening: Boolean, level: Float, onClick: () -> Unit) {
    val s by animateFloatAsState(if (listening) 1f + level * 0.35f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "orb")
    val bg by animateColorAsState(if (listening) V.c.accent else V.c.raised, tween(200), label = "orbbg")
    Box(Modifier.size(44.dp).press(onClick), contentAlignment = Alignment.Center) {
        if (listening) Box(Modifier.size(44.dp).scale(s).clip(CircleShape).background(V.c.accent.copy(alpha = 0.25f)))
        Box(Modifier.size(36.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Mic, "Speak", tint = if (listening) V.c.onAccent else V.c.text, modifier = Modifier.size(20.dp))
        }
    }
}

// ------------------------------------------------------------------ cards
@Composable
fun CardOverlay(vm: VegaController, modifier: Modifier) {
    val card by vm.card.collectAsState()
    AnimatedVisibility(card != null, enter = slideInVertically { -it } + fadeIn(), exit = fadeOut(tween(200)), modifier = modifier) {
        val c = card ?: return@AnimatedVisibility
        Column(Modifier.width(540.dp).shadow(24.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(V.c.surface).padding(24.dp)) {
            when (c) {
                is Card.CallCountdown -> {
                    var left by remember(c) { mutableStateOf(c.seconds) }
                    LaunchedEffect(c) { while (left > 0) { delay(1000); left-- } }
                    Text(c.via?.let { "${it.label} call" } ?: "Calling", color = V.c.text2, fontSize = 14.sp)
                    Text(c.contact.name, color = V.c.text, fontSize = 28.sp, fontWeight = FontWeight.Medium)
                    Text(c.contact.number + if (c.contact.demo) "  ·  demo contact" else "", color = V.c.text2, fontSize = 15.sp)
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button("Cancel", Modifier.weight(1f)) { vm.dismissCard() }
                        Button(if (left > 0) "Call now · $left" else "Calling…", Modifier.weight(1f), primary = true, icon = Icons.Default.Call) { vm.placeCall(c.contact, c.via); vm.dismissCard() }
                    }
                }
                is Card.MessagePreview -> {
                    Text("${c.app.label} to ${c.contact.name}", color = V.c.text2, fontSize = 14.sp)
                    Text(c.body, color = V.c.text, fontSize = 22.sp, modifier = Modifier.padding(vertical = 10.dp))
                    Text("Opens ${c.app.label} with this text. It's sent when you tap send there.", color = V.c.text3, fontSize = 13.sp)
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button("Cancel", Modifier.weight(1f)) { vm.dismissCard() }
                        Button("Open ${c.app.label}", Modifier.weight(1f), primary = true) { vm.onCardConfirmed() }
                    }
                }
                is Card.ContactChoice -> {
                    Text("Which contact?", color = V.c.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    c.candidates.forEach { ct ->
                        ListRow(ct.name, sub = ct.number, onClick = { vm.hideCard(); vm.onUserText(ct.name, false) })
                        Divider()
                    }
                    Spacer(Modifier.height(12.dp))
                    Button("Cancel") { vm.dismissCard() }
                }
            }
        }
    }
}
