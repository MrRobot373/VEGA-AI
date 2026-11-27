package com.vega.ivi.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.vega.ivi.apps.Providers
import com.vega.ivi.comms.NotificationHub
import com.vega.ivi.comms.VegaNotification
import com.vega.ivi.core.CalEvent
import com.vega.ivi.core.CalendarStore
import com.vega.ivi.core.VegaController
import com.vega.ivi.media.AudioSource
import com.vega.ivi.ui.Badge
import com.vega.ivi.ui.Chip
import com.vega.ivi.ui.Empty
import com.vega.ivi.ui.Fill
import com.vega.ivi.ui.KeyValue
import com.vega.ivi.ui.Panel
import com.vega.ivi.ui.RoundIcon
import com.vega.ivi.ui.SectionTitle
import com.vega.ivi.ui.theme.V
import com.vega.ivi.vehicle.Feature
import com.vega.ivi.vehicle.Powertrain
import com.vega.ivi.vehicle.VehicleCommand
import com.vega.ivi.voice.nlu.Quantity
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ScreenHeader(title: String, sub: String? = null) {
    Column(Modifier.padding(start = 28.dp, top = 22.dp, bottom = 8.dp, end = 80.dp)) {
        Text(title, color = V.c.text, fontSize = 26.sp, fontWeight = FontWeight.Medium)
        if (sub != null) Text(sub, color = V.c.text2, fontSize = 14.sp)
    }
}

// ------------------------------------------------------------------ energy
@Composable
fun EnergyScreen(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    val pt = p.powertrain
    val e = s.energy
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Energy", "${p.name} · ${pt.label} · simulated values")
        Column(Modifier.padding(horizontal = 28.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (pt.hasHvBattery) Gauge(Modifier.weight(1f), "Battery", e.socPct, if (pt == Powertrain.BEV) "${(p.ratedRangeKm * e.socPct / 100).roundToInt()} km range" else "Hybrid battery ${p.batteryKwh} kWh")
                if (pt.liquidFuel) Gauge(Modifier.weight(1f), pt.fuelName, e.fuelPct, "${((p.tankL ?: 40.0) * e.fuelPct / 100).roundToInt()} L of ${p.tankL?.roundToInt()} L · ~${((p.tankL ?: 40.0) * e.fuelPct / 100 * 15).roundToInt()} km")
                if (pt.hasCng) Gauge(Modifier.weight(1f), "CNG", e.cngPct, "${"%.1f".format((p.cngKg ?: 10.0) * e.cngPct / 100)} kg · ${e.cngBar.roundToInt()} bar · ~${((p.cngKg ?: 10.0) * e.cngPct / 100 * 24).roundToInt()} km")
            }
            if (pt.plugIn) {
                SectionTitle("Charging")
                Panel(Modifier.fillMaxWidth()) {
                    KeyValue("Status", if (e.charging) "Charging at ${e.chargeAmps} A" else if (e.plugged) "Plugged in" else "Not plugged in")
                    KeyValue("Charge limit", "${e.chargeLimitPct}%")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(70, 80, 90, 100).forEach { l -> Chip("$l%", e.chargeLimitPct == l) { vm.sim.dispatch(VehicleCommand("ev.limit.set", quantities = listOf(Quantity(l.toDouble(), "percent")))) } }
                        Spacer(Modifier.width(16.dp))
                        Chip(if (e.charging) "Stop charging" else "Start charging", e.charging) { vm.sim.dispatch(VehicleCommand(if (e.charging) "ev.charging.off" else "ev.charging.on")) }
                    }
                }
            }
            if (pt == Powertrain.HEV || pt == Powertrain.PHEV) {
                SectionTitle("Hybrid mode")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("auto", "ev", "hybrid", "hold", "charge", "eco").forEach { m -> Chip(m.uppercase(), e.hybridMode.name.equals(m, true)) { vm.sim.dispatch(VehicleCommand("hybrid.mode.$m")).let { if (!it.ok) vm.toast(it.en) } } }
                }
            }
            if (pt.hasCng) {
                SectionTitle("Fuel source")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("CNG", e.fuelSource.name == "CNG") { vm.sim.dispatch(VehicleCommand("cng.source.cng")) }
                    Chip("Petrol", e.fuelSource.name == "PETROL") { vm.sim.dispatch(VehicleCommand("cng.source.petrol")) }
                }
            }
            if (p.has(Feature.ADBLUE) || p.has(Feature.DPF)) {
                SectionTitle("Diesel aftertreatment")
                Panel(Modifier.fillMaxWidth()) {
                    if (p.has(Feature.ADBLUE)) KeyValue("AdBlue", "${e.adbluePct.roundToInt()}% · ~${(e.adbluePct * 90).roundToInt()} km")
                    if (p.has(Feature.DPF)) KeyValue("DPF soot load", "${e.dpfSootPct.roundToInt()}% (read-only)")
                }
            }
            SectionTitle("Energy flow")
            EnergyFlow(pt, s.drive.speedKmh > 0.5, e.charging)
            KeyValue("12 V battery", "${e.lvBatteryV} V")
        }
    }
}

@Composable
private fun Gauge(modifier: Modifier, title: String, pct: Double, sub: String) {
    Panel(modifier) {
        Text(title, color = V.c.text2, fontSize = 14.sp)
        Text("${pct.roundToInt()}%", color = V.c.text, fontSize = 44.sp, fontWeight = FontWeight.Light)
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(V.c.raised)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((pct / 100).toFloat().coerceIn(0f, 1f)).background(if (pct < 15) V.c.error else V.c.accent))
        }
        Text(sub, color = V.c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun EnergyFlow(pt: Powertrain, moving: Boolean, charging: Boolean) {
    val nodes = buildList {
        if (pt.hasEngine) add("Engine"); if (pt.hasHvBattery) add("Battery"); if (pt.hasHvBattery) add("Motor"); add("Wheels")
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
        nodes.forEachIndexed { i, n ->
            Text(n, color = V.c.text, fontSize = 15.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(V.c.raised).padding(horizontal = 16.dp, vertical = 12.dp))
            if (i < nodes.lastIndex) Text(if (moving) "  ⟶  " else if (charging && n == "Battery") "  ⟵  " else "  ·  ", color = if (moving || charging) V.c.accent else V.c.text3, fontSize = 18.sp)
        }
    }
    Text(if (moving) "Simulated drive: energy flows to the wheels." else if (charging) "Charging from the simulated charger." else "Parked: no energy flow.", color = V.c.text3, fontSize = 13.sp)
}

// ------------------------------------------------------------------ phone
@Composable
fun PhoneScreen(vm: VegaController) {
    val user by vm.store.user.collectAsState()
    var number by remember { mutableStateOf("") }
    val contacts = remember(user.showDemoContacts) { vm.contactsBook.all(user.showDemoContacts) }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f)) {
            ScreenHeader("Phone", if (vm.contactsBook.hasPermission()) "Contacts from this device" else "Contacts permission not granted · showing demo contacts")
            LazyColumn(Modifier.padding(horizontal = 20.dp)) {
                items(contacts) { c ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.onUserText("call ${c.name}", false) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(V.c.raised), contentAlignment = Alignment.Center) { Text(c.name.take(1), color = V.c.text, fontSize = 18.sp) }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) { Text(c.name, color = V.c.text, fontSize = 17.sp); Text(c.number, color = V.c.text2, fontSize = 13.sp) }
                        if (c.demo) Badge("DEMO", V.c.text2)
                        Spacer(Modifier.width(12.dp))
                        RoundIcon(Icons.Default.Message, "Message", { vm.onUserText("message ${c.name}", false) }, size = 44.dp)
                        Spacer(Modifier.width(8.dp))
                        RoundIcon(Icons.Default.Call, "Call", { vm.onUserText("call ${c.name}", false) }, size = 44.dp, tint = V.c.ok)
                    }
                }
            }
        }
        Column(Modifier.width(360.dp).fillMaxHeight().background(V.c.surface).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(40.dp))
            Text(number.ifEmpty { " " }, color = V.c.text, fontSize = 30.sp, fontWeight = FontWeight.Light, modifier = Modifier.height(48.dp))
            listOf("123", "456", "789", "*0#").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    row.forEach { d -> Box(Modifier.size(68.dp).clip(CircleShape).background(V.c.raised).clickable { number += d }, contentAlignment = Alignment.Center) { Text("$d", color = V.c.text, fontSize = 26.sp) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                RoundIcon(Icons.Default.Call, "Call", { if (number.isNotBlank()) vm.providers.call(number, direct = true) }, size = 68.dp, bg = V.c.ok, tint = Color.White)
                RoundIcon(Icons.Default.Backspace, "Delete", { number = number.dropLast(1) }, size = 52.dp)
            }
            Text("Calls go through this device's phone service (SIM or paired phone).", color = V.c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp))
        }
    }
}

// ------------------------------------------------------------------ messages
@Composable
fun MessagesScreen(vm: VegaController) {
    val items by NotificationHub.items.collectAsState()
    val user by vm.store.user.collectAsState()
    val ctx = LocalContext.current
    val access = NotificationHub.isListenerEnabled(ctx)
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Messages", if (user.privacyMode) "Privacy mode is on: VEGA reads only the sender" else "VEGA can read these aloud: say \"read my messages\"")
        Row(Modifier.padding(horizontal = 28.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Chip("Read aloud", false) { vm.onUserText("read my notifications", true) }
            Chip(if (user.privacyMode) "Privacy mode: on" else "Privacy mode: off", user.privacyMode) { vm.store.updateUser { it.copy(privacyMode = !it.privacyMode) } }
            listOf("WhatsApp" to Providers.Pkg.WHATSAPP, "Telegram" to Providers.Pkg.TELEGRAM).forEach { (l, p) ->
                Chip("Open $l", false) { if (!vm.providers.launchFirst(p)) vm.toast("$l isn't installed on this head unit.") }
            }
            if (!access) Chip("Allow notification access", true) { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        if (items.isEmpty()) Empty("No messages", if (access) "New WhatsApp, Telegram and SMS notifications appear here." else "Grant notification access so VEGA can read incoming messages. Nothing leaves the device.")
        LazyColumn(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            items(items) { n -> MessageRow(n, user.privacyMode) }
        }
    }
}

@Composable
private fun MessageRow(n: VegaNotification, privacy: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(V.c.surface).padding(16.dp)) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(n.sender, color = V.c.text, fontSize = 17.sp, fontWeight = if (n.read) FontWeight.Normal else FontWeight.SemiBold)
                Spacer(Modifier.width(10.dp)); Badge(n.appLabel.uppercase(), V.c.accent)
                if (n.demo) { Spacer(Modifier.width(6.dp)); Badge("DEMO", V.c.text2) }
            }
            Text(if (privacy) "Message hidden (privacy mode)" else n.text, color = V.c.text2, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(java.time.Instant.ofEpochMilli(n.time).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)), color = V.c.text3, fontSize = 13.sp)
    }
}

// ------------------------------------------------------------------ music (local library + downloader)
@Composable
fun MusicScreen(vm: VegaController) {
    val tracks by vm.library.tracks.collectAsState()
    val now by vm.player.now.collectAsState()
    val downloads by vm.downloader.items.collectAsState()
    val server by vm.downloader.serverUrl.collectAsState()
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("library") }
    var url by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) vm.downloader.importUris(uris) }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f)) {
            ScreenHeader("Music", "Songs saved on this head unit · plays offline")
            Row(Modifier.padding(horizontal = 28.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip("Library (${tracks.size})", tab == "library") { tab = "library" }
                Chip("Add music", tab == "add") { tab = "add" }
                Chip("Spotify", false) { if (!vm.providers.launchFirst(Providers.Pkg.SPOTIFY)) vm.toast("Spotify isn't installed on this head unit.") }
                Chip("YouTube Music", false) { if (!vm.providers.launchFirst(Providers.Pkg.YT_MUSIC)) vm.toast("YouTube Music isn't installed on this head unit.") }
            }
            if (tab == "library") {
                Row(Modifier.padding(horizontal = 28.dp, vertical = 12.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(V.c.surface).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (filter.isEmpty()) Text("Search songs or artists", color = V.c.text3, fontSize = 15.sp)
                        BasicTextField(filter, { filter = it }, singleLine = true, textStyle = TextStyle(color = V.c.text, fontSize = 15.sp), cursorBrush = SolidColor(V.c.accent), modifier = Modifier.fillMaxWidth())
                    }
                }
                val shown = if (filter.isBlank()) tracks else vm.library.search(filter)
                if (shown.isEmpty()) Empty(if (tracks.isEmpty()) "No downloaded songs yet" else "No matches", if (tracks.isEmpty()) "Use Add music to download from a link, send from your phone over Wi-Fi, or import from USB." else "Try another name.")
                LazyColumn(Modifier.padding(horizontal = 20.dp)) {
                    items(shown.size) { i ->
                        val t = shown[i]
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.player.playTracks(shown, i) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.MusicNote, null, tint = if (now.title == t.title) V.c.accent else V.c.text2)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) { Text(t.title, color = V.c.text, fontSize = 16.sp, maxLines = 1); Text(t.artist, color = V.c.text2, fontSize = 13.sp, maxLines = 1) }
                            if (t.durationMs > 0) Text("%d:%02d".format(t.durationMs / 60000, t.durationMs / 1000 % 60), color = V.c.text3, fontSize = 13.sp)
                        }
                    }
                }
            } else {
                Column(Modifier.padding(horizontal = 28.dp).verticalScroll(rememberScrollState())) {
                    SectionTitle("Download from a link you have rights to")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(12.dp)).background(V.c.surface).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                            if (url.isEmpty()) Text("https://…/song.mp3", color = V.c.text3, fontSize = 15.sp)
                            BasicTextField(url, { url = it }, singleLine = true, textStyle = TextStyle(color = V.c.text, fontSize = 15.sp), cursorBrush = SolidColor(V.c.accent), modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.width(10.dp))
                        Chip("Download", true) { if (url.isNotBlank()) { vm.downloader.downloadUrl(url.trim()); url = "" } }
                    }
                    SectionTitle("Send from phone or laptop over Wi-Fi")
                    if (server == null) Chip("Start Wi-Fi transfer", false) { vm.downloader.startWifiTransfer() }
                    else Panel(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Wifi, null, tint = V.c.accent); Spacer(Modifier.width(10.dp)); Text("Open on a device on the same Wi-Fi:", color = V.c.text2, fontSize = 14.sp) }
                        Text(server ?: "", color = V.c.text, fontSize = 26.sp, fontWeight = FontWeight.Light, modifier = Modifier.padding(vertical = 8.dp))
                        Chip("Stop", false) { vm.downloader.stopWifiTransfer() }
                    }
                    SectionTitle("Import from USB or device storage")
                    Chip("Choose files", false) { picker.launch(arrayOf("audio/*")) }
                    SectionTitle("Transfers")
                    if (downloads.isEmpty()) Text("Nothing yet.", color = V.c.text3, fontSize = 14.sp)
                    downloads.forEach { d ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Download, null, tint = V.c.text2)
                            Spacer(Modifier.width(10.dp))
                            Text(d.name, color = V.c.text, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (d.state == "failed") "Failed: ${d.error}" else if (d.state == "done") "Added" else "${d.state} ${(d.progress * 100).roundToInt()}%",
                                color = if (d.state == "failed") V.c.error else if (d.state == "done") V.c.ok else V.c.text2, fontSize = 13.sp)
                        }
                    }
                    Text("Downloading from YouTube or Spotify is not supported: their terms don't allow it.", color = V.c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp))
                }
            }
        }
        NowPlayingPanel(vm)
    }
    LaunchedEffect(Unit) { scope.launch { vm.library.scan() } }
}

@Composable
private fun NowPlayingPanel(vm: VegaController) {
    val now by vm.player.now.collectAsState()
    Column(Modifier.width(340.dp).fillMaxHeight().background(V.c.surface).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(200.dp).clip(RoundedCornerShape(20.dp)).background(V.c.raised), contentAlignment = Alignment.Center) {
            Icon(if (now.source == AudioSource.RADIO) Icons.Default.Radio else Icons.Default.MusicNote, null, tint = V.c.accent, modifier = Modifier.size(80.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(now.title.ifBlank { "Nothing playing" }, color = V.c.text, fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 2)
        Text(now.subtitle, color = V.c.text2, fontSize = 14.sp, maxLines = 1)
        if (now.durationMs > 0) {
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(V.c.raised)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth((now.positionMs.toFloat() / now.durationMs).coerceIn(0f, 1f)).background(V.c.accent))
            }
        }
        now.error?.let { Text("Playback error: $it", color = V.c.error, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
        if (now.buffering) Text("Buffering…", color = V.c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 18.dp)) {
            RoundIcon(Icons.Default.SkipPrevious, "Previous", { vm.player.previous() }, size = 52.dp)
            RoundIcon(if (now.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play/pause", { vm.player.toggle() }, size = 68.dp, bg = V.c.accent, tint = V.c.onAccent)
            RoundIcon(Icons.Default.SkipNext, "Next", { vm.player.next() }, size = 52.dp)
        }
    }
}

// ------------------------------------------------------------------ radio
@Composable
fun RadioScreen(vm: VegaController) {
    val stations by vm.radio.stations.collectAsState()
    val status by vm.radio.status.collectAsState()
    val now by vm.player.now.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { if (stations.isEmpty()) vm.radio.load() }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f)) {
            ScreenHeader("Radio", "Live internet radio (Radio Browser directory) · needs network")
            Row(Modifier.padding(horizontal = 28.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(null to "Popular", "mirchi" to "Mirchi", "bollywood" to "Bollywood", "devotional" to "Devotional", "news" to "News").forEach { (q, l) ->
                    Chip(l, false) { scope.launch { vm.radio.load(q) } }
                }
            }
            when (status) {
                "loading" -> Text("Loading stations…", color = V.c.text2, fontSize = 15.sp, modifier = Modifier.padding(28.dp))
                "offline" -> Empty("Radio needs internet", "Connect the head unit to Wi-Fi or mobile data. A broadcast FM tuner needs an OEM hardware integration.")
                "empty" -> Empty("No stations found", "Try another search.")
            }
            LazyVerticalGrid(GridCells.Adaptive(240.dp), Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(stations) { st ->
                    val playing = now.source == AudioSource.RADIO && now.title == st.name
                    Column(Modifier.clip(RoundedCornerShape(14.dp)).background(if (playing) V.c.accent.copy(alpha = 0.16f) else V.c.surface)
                        .clickable { vm.player.playStream(st.url_resolved.ifBlank { st.url }, st.name, st.tags.split(',').take(2).joinToString(" · ")) }.padding(16.dp)) {
                        Text(st.name.trim(), color = V.c.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(st.codec, if (st.bitrate > 0) "${st.bitrate} kbps" else "").filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Stream" }, color = V.c.text2, fontSize = 12.sp)
                    }
                }
            }
        }
        NowPlayingPanel(vm)
    }
}

// ------------------------------------------------------------------ calendar
@Composable
fun CalendarScreen(vm: VegaController) {
    val events by vm.calendarStore.events.collectAsState()
    var title by remember { mutableStateOf("") }
    var hour by remember { mutableStateOf(LocalDateTime.now().plusHours(1).hour) }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f)) {
            ScreenHeader("Calendar", "Local calendar on this head unit · works offline")
            val upcoming = events.filter { it.startTime.isAfter(LocalDateTime.now().minusHours(2)) }
            if (upcoming.isEmpty()) Empty("Nothing scheduled", "Add an event on the right, or say \"remind me\".")
            LazyColumn(Modifier.padding(horizontal = 20.dp)) {
                items(upcoming) { e -> EventRow(e) { vm.calendarStore.remove(e.id) } }
            }
        }
        Column(Modifier.width(360.dp).fillMaxHeight().background(V.c.surface).padding(24.dp)) {
            Text("New event", color = V.c.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(V.c.raised).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (title.isEmpty()) Text("Title", color = V.c.text3, fontSize = 15.sp)
                BasicTextField(title, { title = it }, singleLine = true, textStyle = TextStyle(color = V.c.text, fontSize = 15.sp), cursorBrush = SolidColor(V.c.accent), modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(14.dp))
            com.vega.ivi.ui.Stepper(LocalDateTime.now().withHour(hour).withMinute(0).format(DateTimeFormatter.ofPattern("h a", Locale.ENGLISH)), { hour = (hour + 23) % 24 }, { hour = (hour + 1) % 24 })
            Spacer(Modifier.height(18.dp))
            Chip("Add for today", true) {
                if (title.isNotBlank()) { vm.calendarStore.add(CalEvent(System.currentTimeMillis(), title.trim(), LocalDateTime.now().withHour(hour).withMinute(0).withSecond(0).withNano(0).toString())); title = "" }
            }
        }
    }
}

@Composable
private fun EventRow(e: CalEvent, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(V.c.surface).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(110.dp)) {
            Text(e.startTime.format(CalendarStore.TIME), color = V.c.accent, fontSize = 17.sp)
            Text(e.startTime.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)), color = V.c.text3, fontSize = 12.sp)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text(e.title, color = V.c.text, fontSize = 17.sp); if (e.demo) { Spacer(Modifier.width(8.dp)); Badge("DEMO", V.c.text2) } }
            if (e.location.isNotBlank()) Text(e.location, color = V.c.text2, fontSize = 13.sp)
        }
        RoundIcon(Icons.Default.Delete, "Delete", onDelete, size = 40.dp)
    }
}

// ------------------------------------------------------------------ app launcher
@Composable
fun AppsScreen(vm: VegaController, open: (String) -> Unit) {
    val ctx = LocalContext.current
    val apps = remember { vm.providers.launcherApps() }
    val vegaApps = listOf<Triple<String, ImageVector, String>>(
        Triple("Vehicle", Icons.Default.DirectionsCar, "vehicle/quick"), Triple("Climate", Icons.Default.DirectionsCar, "vehicle/climate"),
        Triple("Energy", Icons.Default.BatteryChargingFull, "energy"), Triple("Phone", Icons.Default.Call, "phone"), Triple("Messages", Icons.Default.Message, "messages"),
        Triple("Music", Icons.Default.MusicNote, "music"), Triple("Radio", Icons.Default.Radio, "radio"), Triple("Calendar", Icons.Default.CalendarMonth, "calendar"),
        Triple("Settings", Icons.Default.Settings, "settings"),
    )
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Apps", "VEGA apps and the apps installed on this head unit")
        LazyVerticalGrid(GridCells.Adaptive(130.dp), Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(vegaApps) { (label, icon, route) -> AppTile(label, { open(route) }) { Icon(icon, null, tint = V.c.accent, modifier = Modifier.size(40.dp)) } }
            items(apps) { a ->
                AppTile(a.label, { vm.providers.launch(a.packageName) }) {
                    val bmp = remember(a.packageName) { runCatching { a.icon?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull() }
                    if (bmp != null) Image(bmp, null, Modifier.size(48.dp)) else Icon(Icons.Default.Add, null, tint = V.c.text2)
                }
            }
        }
    }
}

@Composable
private fun AppTile(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)).background(V.c.surface), contentAlignment = Alignment.Center) { icon() }
        Text(label, color = V.c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp))
    }
}

// ------------------------------------------------------------------ assistant history + command explorer
@Composable
fun AssistantScreen(vm: VegaController) {
    val chat by vm.chat.collectAsState()
    var q by remember { mutableStateOf("") }
    val matches = remember(q) { if (q.length < 2) emptyList() else vm.nlu.entries.filter { e -> e.id.contains(q, true) || e.intent.contains(q, true) || e.ex.values.flatten().any { it.contains(q, true) } }.take(60) }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f)) {
            ScreenHeader("VEGA", "Conversation history (this session only)")
            LazyColumn(Modifier.padding(horizontal = 24.dp)) {
                items(chat) { l -> Text((if (l.fromUser) "You: " else "VEGA: ") + l.text, color = if (l.fromUser) V.c.text else V.c.text2, fontSize = 15.sp, modifier = Modifier.padding(vertical = 4.dp)) }
            }
            Row(Modifier.padding(24.dp)) { Chip("Clear history", false) { vm.clearChat() } }
        }
        Column(Modifier.width(520.dp).fillMaxHeight().background(V.c.surface).padding(20.dp)) {
            Text("Command explorer", color = V.c.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Text("${vm.nlu.entries.size} catalogue entries (VG IDs) · English, हिंदी, Hinglish", color = V.c.text2, fontSize = 13.sp)
            Box(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(V.c.raised).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (q.isEmpty()) Text("Search by ID, intent or phrase", color = V.c.text3, fontSize = 15.sp)
                BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = V.c.text, fontSize = 15.sp), cursorBrush = SolidColor(V.c.accent), modifier = Modifier.fillMaxWidth())
            }
            LazyColumn {
                items(matches) { e ->
                    val applicable = e.pt.isEmpty() || "ALL" in e.pt || vm.sim.profile.powertrain.tag in e.pt
                    Column(Modifier.fillMaxWidth().clickable { vm.onUserText(e.ex["en"]?.firstOrNull()?.replace(Regex("\\{[^}]*\\}"), "Yash") ?: "", false) }.padding(vertical = 8.dp)) {
                        Row { Text(e.id, color = V.c.accent, fontSize = 13.sp); Spacer(Modifier.width(8.dp)); Text(e.intent, color = V.c.text, fontSize = 13.sp); Fill(); if (!applicable) Badge("N/A FOR ${vm.sim.profile.powertrain.tag.uppercase()}", V.c.text3) }
                        e.ex.values.flatten().take(3).forEach { Text(it, color = V.c.text2, fontSize = 13.sp) }
                    }
                }
            }
        }
    }
}
