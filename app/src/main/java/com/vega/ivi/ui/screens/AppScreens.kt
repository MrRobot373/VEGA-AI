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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.vega.ivi.ui.Button
import com.vega.ivi.ui.Divider
import com.vega.ivi.ui.Empty
import com.vega.ivi.ui.KeyValue
import com.vega.ivi.ui.ListRow
import com.vega.ivi.ui.RoundIcon
import com.vega.ivi.ui.ScreenTitle
import com.vega.ivi.ui.Section
import com.vega.ivi.ui.Segmented
import com.vega.ivi.ui.Stepper
import com.vega.ivi.ui.Tag
import com.vega.ivi.ui.VSlider
import com.vega.ivi.ui.press
import com.vega.ivi.ui.theme.Inter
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

private val PAD = Modifier.padding(start = 32.dp, end = 80.dp, top = 28.dp)

@Composable
fun SearchField(value: String, hint: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    Row(modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(V.c.surface).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Search, null, tint = V.c.text3, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = V.c.text3, fontSize = 15.sp)
            BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(color = V.c.text, fontSize = 15.sp, fontFamily = Inter), cursorBrush = SolidColor(V.c.accent), modifier = Modifier.fillMaxWidth())
        }
    }
}

// ------------------------------------------------------------------ energy
@Composable
fun EnergyScreen(vm: VegaController) {
    val s by vm.sim.state.collectAsState()
    val p = vm.sim.profile
    val pt = p.powertrain
    val e = s.energy
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(PAD)) {
        ScreenTitle("Energy", "${p.name} · ${pt.label}")
        Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (pt.hasHvBattery) Gauge(Modifier.weight(1f), "Battery", e.socPct, if (pt == Powertrain.BEV) "${(p.ratedRangeKm * e.socPct / 100).roundToInt()} km estimated range" else "Hybrid battery · ${p.batteryKwh} kWh", e.charging)
            if (pt.liquidFuel) Gauge(Modifier.weight(1f), pt.fuelName, e.fuelPct, "${((p.tankL ?: 40.0) * e.fuelPct / 100).roundToInt()} of ${p.tankL?.roundToInt()} L · about ${((p.tankL ?: 40.0) * e.fuelPct / 100 * 15).roundToInt()} km")
            if (pt.hasCng) Gauge(Modifier.weight(1f), "CNG", e.cngPct, "${"%.1f".format((p.cngKg ?: 10.0) * e.cngPct / 100)} kg · ${e.cngBar.roundToInt()} bar · about ${((p.cngKg ?: 10.0) * e.cngPct / 100 * 24).roundToInt()} km")
        }
        if (pt.plugIn) {
            Section("Charging") { Button(if (e.charging) "Stop charging" else "Start charging", primary = !e.charging) { vm.sim.dispatch(VehicleCommand(if (e.charging) "ev.charging.off" else "ev.charging.on")) } }
            Text(if (e.charging) "Charging at ${e.chargeAmps} A (simulated charger)" else if (e.plugged) "Plugged in, not charging" else "Not plugged in", color = V.c.text2, fontSize = 15.sp)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Charge limit", color = V.c.text, fontSize = 15.sp, modifier = Modifier.width(140.dp))
                Segmented(listOf(70 to "70%", 80 to "80%", 90 to "90%", 100 to "100%"), e.chargeLimitPct, Modifier.width(420.dp)) {
                    vm.sim.dispatch(VehicleCommand("ev.limit.set", quantities = listOf(Quantity(it.toDouble(), "percent"))))
                }
            }
        }
        if (pt == Powertrain.HEV || pt == Powertrain.PHEV) {
            Section("Drive mode")
            Segmented(listOf("auto" to "Auto", "ev" to "EV", "hybrid" to "Hybrid", "hold" to "Hold", "charge" to "Charge"), e.hybridMode.name.lowercase()) {
                vm.sim.dispatch(VehicleCommand("hybrid.mode.$it")).let { o -> if (!o.ok) vm.toast(o.en) }
            }
        }
        if (pt.hasCng) {
            Section("Fuel source")
            Segmented(listOf("cng" to "CNG", "petrol" to "Petrol"), e.fuelSource.name.lowercase(), Modifier.width(320.dp)) { vm.sim.dispatch(VehicleCommand("cng.source.$it")) }
        }
        if (p.has(Feature.ADBLUE) || p.has(Feature.DPF)) {
            Section("Diesel aftertreatment")
            if (p.has(Feature.ADBLUE)) { KeyValue("AdBlue", "${e.adbluePct.roundToInt()}% · about ${(e.adbluePct * 90).roundToInt()} km"); Divider() }
            if (p.has(Feature.DPF)) KeyValue("Particulate filter load", "${e.dpfSootPct.roundToInt()}% · normal")
        }
        Section("Energy flow")
        EnergyFlow(pt, s.drive.speedKmh > 0.5, e.charging)
        Spacer(Modifier.height(10.dp))
        KeyValue("12 V battery", "${e.lvBatteryV} V")
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun Gauge(modifier: Modifier, title: String, pct: Double, sub: String, charging: Boolean = false) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(V.c.surface).padding(22.dp)) {
        Text(title, color = V.c.text2, fontSize = 14.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${pct.roundToInt()}", color = V.c.text, fontSize = 56.sp, fontWeight = FontWeight.Light, letterSpacing = (-1.5).sp)
            Text("%", color = V.c.text2, fontSize = 20.sp, modifier = Modifier.padding(bottom = 12.dp, start = 2.dp))
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(V.c.raised)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((pct / 100).toFloat().coerceIn(0f, 1f)).clip(RoundedCornerShape(4.dp))
                .background(if (pct < 15) V.c.error else if (charging) V.c.ok else V.c.text))
        }
        Text(sub, color = V.c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun EnergyFlow(pt: Powertrain, moving: Boolean, charging: Boolean) {
    val nodes = buildList { if (pt.hasEngine) add("Engine"); if (pt.hasHvBattery) add("Battery"); if (pt.hasHvBattery) add("Motor"); add("Wheels") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        nodes.forEachIndexed { i, n ->
            Text(n, color = V.c.text, fontSize = 15.sp, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(V.c.surface).padding(horizontal = 18.dp, vertical = 12.dp))
            if (i < nodes.lastIndex) Box(Modifier.width(44.dp).height(2.dp).background(if (moving || (charging && n == "Battery")) V.c.accent else V.c.line))
        }
    }
    Text(if (moving) "Energy is flowing to the wheels." else if (charging) "Charging from the simulated charger." else "Parked. No energy flow.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
}

// ------------------------------------------------------------------ phone
@Composable
fun PhoneScreen(vm: VegaController) {
    val user by vm.store.user.collectAsState()
    var number by remember { mutableStateOf("") }
    var q by remember { mutableStateOf("") }
    val contacts = remember(user.showDemoContacts) { vm.contactsBook.all(user.showDemoContacts) }
    val shown = if (q.isBlank()) contacts else contacts.filter { it.name.contains(q, true) || it.number.contains(q) }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).then(PAD)) {
            ScreenTitle("Phone", if (vm.contactsBook.hasPermission()) null else "Contacts permission not granted. Showing demo contacts.")
            SearchField(q, "Search contacts", Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp)) { q = it }
            LazyColumn {
                items(shown) { c ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { vm.onUserText("call ${c.name}", false) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(V.c.raised), contentAlignment = Alignment.Center) { Text(c.name.take(1), color = V.c.text, fontSize = 17.sp) }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) { Text(c.name, color = V.c.text, fontSize = 16.sp); Text(c.number + if (c.demo) "  ·  demo" else "", color = V.c.text2, fontSize = 13.sp) }
                        RoundIcon(Icons.AutoMirrored.Filled.Message, "Message ${c.name}", { vm.onUserText("message ${c.name}", false) }, size = 44.dp, bg = Color.Transparent, tint = V.c.text2)
                        RoundIcon(Icons.Default.Call, "Call ${c.name}", { vm.onUserText("call ${c.name}", false) }, size = 44.dp, bg = Color.Transparent, tint = V.c.ok)
                    }
                }
            }
        }
        Column(Modifier.width(380.dp).fillMaxHeight().background(V.c.surface).padding(top = 80.dp, start = 32.dp, end = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(number.ifEmpty { " " }, color = V.c.text, fontSize = 32.sp, fontWeight = FontWeight.Light, modifier = Modifier.height(52.dp))
            listOf("123", "456", "789", "*0#").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    row.forEach { d -> Box(Modifier.size(72.dp).clip(CircleShape).background(V.c.raised).press({ number += d }), contentAlignment = Alignment.Center) { Text("$d", color = V.c.text, fontSize = 28.sp, fontWeight = FontWeight.Light) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Spacer(Modifier.size(52.dp))
                RoundIcon(Icons.Default.Call, "Call", { if (number.isNotBlank()) vm.providers.call(number, direct = true) }, size = 72.dp, bg = V.c.ok, tint = Color.White)
                RoundIcon(Icons.AutoMirrored.Filled.Backspace, "Delete", { number = number.dropLast(1) }, size = 52.dp, bg = Color.Transparent, tint = V.c.text2)
            }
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
    Column(Modifier.fillMaxSize().then(PAD)) {
        ScreenTitle("Messages")
        Row(Modifier.padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button("Read aloud", primary = true) { vm.onUserText("read my notifications", true) }
            Segmented(listOf(false to "Read messages", true to "Privacy: sender only"), user.privacyMode, Modifier.width(400.dp)) { v -> vm.store.updateUser { it.copy(privacyMode = v) } }
            Button("WhatsApp") { if (!vm.providers.launchFirst(Providers.Pkg.WHATSAPP)) vm.toast("WhatsApp isn't installed on this head unit.") }
            Button("Telegram") { if (!vm.providers.launchFirst(Providers.Pkg.TELEGRAM)) vm.toast("Telegram isn't installed on this head unit.") }
        }
        if (!access) ListRow("Allow VEGA to read message notifications", sub = "Needed to read WhatsApp, Telegram and SMS aloud. Nothing leaves the device.") {
            Button("Allow", primary = true) { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        if (items.isEmpty()) Empty("No new messages", "New WhatsApp, Telegram and SMS notifications appear here.")
        LazyColumn { items(items) { n -> MessageRow(n, user.privacyMode); Divider() } }
    }
}

@Composable
private fun MessageRow(n: VegaNotification, privacy: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(if (n.read) Color.Transparent else V.c.accent))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(n.sender, color = V.c.text, fontSize = 16.sp, fontWeight = if (n.read) FontWeight.Normal else FontWeight.Medium)
                Text("  ·  ${n.appLabel}${if (n.demo) " (demo)" else ""}", color = V.c.text3, fontSize = 13.sp)
            }
            Text(if (privacy) "Hidden in privacy mode" else n.text, color = V.c.text2, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Text(java.time.Instant.ofEpochMilli(n.time).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)), color = V.c.text3, fontSize = 13.sp)
    }
}

// ------------------------------------------------------------------ music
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
        Column(Modifier.weight(1f).then(PAD)) {
            ScreenTitle("Music")
            Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Segmented(listOf("library" to "On this car (${tracks.size})", "add" to "Add music"), tab, Modifier.width(380.dp)) { tab = it }
                Button("Spotify") { if (!vm.providers.launchFirst(Providers.Pkg.SPOTIFY)) vm.toast("Spotify isn't installed on this head unit.") }
                Button("YouTube Music") { if (!vm.providers.launchFirst(Providers.Pkg.YT_MUSIC)) vm.toast("YouTube Music isn't installed on this head unit.") }
            }
            if (tab == "library") {
                SearchField(filter, "Search songs or artists", Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp)) { filter = it }
                val shown = if (filter.isBlank()) tracks else vm.library.search(filter)
                if (shown.isEmpty()) Empty(if (tracks.isEmpty()) "No songs on this car yet" else "No matches",
                    if (tracks.isEmpty()) "Add music from a link, from your phone over Wi-Fi, or from a USB drive." else "Try another name.")
                LazyColumn {
                    items(shown.size) { i ->
                        val t = shown[i]
                        val playing = now.title == t.title
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.player.playTracks(shown, i) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(V.c.raised), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.MusicNote, null, tint = if (playing) V.c.accent else V.c.text3, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t.title, color = if (playing) V.c.accent else V.c.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.artist, color = V.c.text2, fontSize = 13.sp, maxLines = 1)
                            }
                            if (t.durationMs > 0) Text("%d:%02d".format(t.durationMs / 60000, t.durationMs / 1000 % 60), color = V.c.text3, fontSize = 13.sp)
                        }
                    }
                }
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Section("From a link you have rights to")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(V.c.surface).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                            if (url.isEmpty()) Text("https://…/song.mp3", color = V.c.text3, fontSize = 15.sp)
                            BasicTextField(url, { url = it }, singleLine = true, textStyle = TextStyle(color = V.c.text, fontSize = 15.sp, fontFamily = Inter), cursorBrush = SolidColor(V.c.accent), modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.width(10.dp))
                        Button("Download", primary = true) { if (url.isNotBlank()) { vm.downloader.downloadUrl(url.trim()); url = "" } }
                    }
                    Section("From your phone or laptop over Wi-Fi")
                    if (server == null) Button("Start Wi-Fi transfer") { vm.downloader.startWifiTransfer() }
                    else Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(V.c.surface).padding(20.dp)) {
                        Text("On a device on the same Wi-Fi, open", color = V.c.text2, fontSize = 14.sp)
                        Text(server ?: "", color = V.c.text, fontSize = 30.sp, fontWeight = FontWeight.Light, modifier = Modifier.padding(vertical = 8.dp))
                        Button("Stop") { vm.downloader.stopWifiTransfer() }
                    }
                    Section("From a USB drive or storage")
                    Button("Choose files") { picker.launch(arrayOf("audio/*")) }
                    if (downloads.isNotEmpty()) Section("Transfers")
                    downloads.forEach { d ->
                        ListRow(d.name, sub = if (d.state == "failed") "Failed: ${d.error}" else if (d.state == "done") "Added to library" else "${d.state.replaceFirstChar { it.uppercase() }} · ${(d.progress * 100).roundToInt()}%")
                        Divider()
                    }
                    Text("Downloading from YouTube or Spotify isn't supported; their terms don't allow it.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(vertical = 20.dp))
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
    val c = V.c
    Column(Modifier.width(380.dp).fillMaxHeight().background(V.c.surface).padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(220.dp).clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(c.raised, c.accent.copy(alpha = 0.35f)))), contentAlignment = Alignment.Center) {
            Icon(if (now.source == AudioSource.RADIO) Icons.Default.Radio else Icons.Default.MusicNote, null, tint = c.text.copy(alpha = 0.8f), modifier = Modifier.size(72.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text(now.title.ifBlank { "Nothing playing" }, color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(now.subtitle.ifBlank { " " }, color = c.text2, fontSize = 15.sp, maxLines = 1)
        Spacer(Modifier.height(16.dp))
        VSlider(if (now.durationMs > 0) now.positionMs.toFloat() / now.durationMs else 0f, 0f..1f) { if (now.durationMs > 0) vm.player.seek((it * now.durationMs).toLong()) }
        now.error?.let { Text("Playback error: $it", color = c.error, fontSize = 13.sp) }
        if (now.buffering) Text("Buffering…", color = c.text2, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp)) {
            RoundIcon(Icons.Default.SkipPrevious, "Previous", { vm.player.previous() }, size = 56.dp, bg = Color.Transparent)
            RoundIcon(if (now.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", { vm.player.toggle() }, size = 72.dp, bg = c.text, tint = c.bg)
            RoundIcon(Icons.Default.SkipNext, "Next", { vm.player.next() }, size = 56.dp, bg = Color.Transparent)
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
    var cat by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { if (stations.isEmpty()) vm.radio.load() }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).then(PAD)) {
            ScreenTitle("Radio", "Live internet radio")
            Segmented(listOf<Pair<String?, String>>(null to "Popular", "mirchi" to "Mirchi", "bollywood" to "Bollywood", "devotional" to "Devotional", "news" to "News"), cat,
                Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp)) { cat = it; scope.launch { vm.radio.load(it) } }
            when (status) {
                "loading" -> Text("Loading stations…", color = V.c.text2, fontSize = 15.sp, modifier = Modifier.padding(vertical = 20.dp))
                "offline" -> Empty("Radio needs an internet connection", "Connect the head unit to Wi-Fi or mobile data. A broadcast FM tuner needs an OEM hardware integration.")
                "empty" -> Empty("No stations found", "Try another category.")
            }
            LazyVerticalGrid(GridCells.Adaptive(250.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(stations) { st ->
                    val playing = now.source == AudioSource.RADIO && now.title == st.name
                    Row(Modifier.clip(RoundedCornerShape(16.dp)).background(if (playing) V.c.accentSoft else V.c.surface)
                        .press({ vm.player.playStream(st.url_resolved.ifBlank { st.url }, st.name, st.tags.split(',').take(2).joinToString(" · ")) }).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Radio, null, tint = if (playing) V.c.accent else V.c.text3, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(st.name.trim(), color = if (playing) V.c.accent else V.c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOf(st.codec, if (st.bitrate > 0) "${st.bitrate} kbps" else "").filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Stream" }, color = V.c.text3, fontSize = 12.sp)
                        }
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
    var hour by remember { mutableIntStateOf(LocalDateTime.now().plusHours(1).hour) }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).then(PAD)) {
            ScreenTitle("Calendar", LocalDateTime.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)))
            val upcoming = events.filter { it.startTime.isAfter(LocalDateTime.now().minusHours(2)) }
            if (upcoming.isEmpty()) Empty("Nothing scheduled", "Add an event, or say \"remind me\".")
            LazyColumn(Modifier.padding(top = 12.dp)) { items(upcoming) { e -> EventRow(e) { vm.calendarStore.remove(e.id) }; Divider() } }
        }
        Column(Modifier.width(380.dp).fillMaxHeight().background(V.c.surface).padding(top = 80.dp, start = 28.dp, end = 28.dp)) {
            Text("New event", color = V.c.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(V.c.raised).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (title.isEmpty()) Text("Title", color = V.c.text3, fontSize = 15.sp)
                BasicTextField(title, { title = it }, singleLine = true, textStyle = TextStyle(color = V.c.text, fontSize = 15.sp, fontFamily = Inter), cursorBrush = SolidColor(V.c.accent), modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(16.dp))
            Stepper(LocalDateTime.now().withHour(hour).withMinute(0).format(DateTimeFormatter.ofPattern("h a", Locale.ENGLISH)), { hour = (hour + 23) % 24 }, { hour = (hour + 1) % 24 })
            Spacer(Modifier.height(20.dp))
            Button("Add for today", Modifier.fillMaxWidth(), primary = true) {
                if (title.isNotBlank()) { vm.calendarStore.add(CalEvent(System.currentTimeMillis(), title.trim(), LocalDateTime.now().withHour(hour).withMinute(0).withSecond(0).withNano(0).toString())); title = "" }
            }
        }
    }
}

@Composable
private fun EventRow(e: CalEvent, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(120.dp)) {
            Text(e.startTime.format(CalendarStore.TIME), color = V.c.text, fontSize = 17.sp)
            Text(e.startTime.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)), color = V.c.text3, fontSize = 13.sp)
        }
        Box(Modifier.width(3.dp).height(40.dp).clip(RoundedCornerShape(2.dp)).background(V.c.accent))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title + if (e.demo) "  ·  demo" else "", color = V.c.text, fontSize = 16.sp)
            if (e.location.isNotBlank()) Text(e.location, color = V.c.text2, fontSize = 13.sp)
        }
        RoundIcon(Icons.Outlined.Delete, "Delete", onDelete, size = 44.dp, bg = Color.Transparent, tint = V.c.text3)
    }
}

// ------------------------------------------------------------------ launcher
@Composable
fun AppsScreen(vm: VegaController, open: (String) -> Unit) {
    val apps = remember { vm.providers.launcherApps() }
    val vegaApps = listOf<Triple<String, ImageVector, String>>(
        Triple("Vehicle", Icons.Default.DirectionsCar, "vehicle/controls"), Triple("Climate", Icons.Default.Thermostat, "vehicle/climate"),
        Triple("Energy", Icons.Default.BatteryChargingFull, "energy"), Triple("Phone", Icons.Default.Call, "phone"), Triple("Messages", Icons.AutoMirrored.Filled.Message, "messages"),
        Triple("Music", Icons.Default.MusicNote, "music"), Triple("Radio", Icons.Default.Radio, "radio"), Triple("Calendar", Icons.Default.CalendarMonth, "calendar"),
        Triple("Settings", Icons.Outlined.Settings, "settings"),
    )
    LazyVerticalGrid(GridCells.Adaptive(128.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 32.dp, end = 80.dp, top = 28.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) { ScreenTitle("Apps") }
        item(span = { GridItemSpan(maxLineSpan) }) { Section("VEGA") }
        items(vegaApps) { (label, icon, route) -> AppTile(label, { open(route) }) { Icon(icon, null, tint = V.c.text, modifier = Modifier.size(32.dp)) } }
        if (apps.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Section("Installed on this head unit") }
        items(apps) { a ->
            AppTile(a.label, { vm.providers.launch(a.packageName) }) {
                val bmp = remember(a.packageName) { runCatching { a.icon?.toBitmap(112, 112)?.asImageBitmap() }.getOrNull() }
                if (bmp != null) Image(bmp, null, Modifier.size(52.dp)) else Icon(Icons.Default.Search, null, tint = V.c.text2)
            }
        }
    }
}

@Composable
private fun AppTile(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(Modifier.press(onClick).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(76.dp).clip(RoundedCornerShape(22.dp)).background(V.c.surface), contentAlignment = Alignment.Center) { icon() }
        Text(label, color = V.c.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp))
    }
}

// ------------------------------------------------------------------ assistant history + command explorer
@Composable
fun AssistantScreen(vm: VegaController) {
    val chat by vm.chat.collectAsState()
    var q by remember { mutableStateOf("") }
    val matches = remember(q) { if (q.length < 2) emptyList() else vm.nlu.entries.filter { e -> e.id.contains(q, true) || e.intent.contains(q, true) || e.ex.values.flatten().any { it.contains(q, true) } }.take(60) }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).then(PAD)) {
            ScreenTitle("VEGA", "This session's conversation")
            LazyColumn(Modifier.weight(1f).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(chat) { l ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (l.fromUser) Arrangement.End else Arrangement.Start) {
                        Text(l.text, color = if (l.fromUser) V.c.onAccent else V.c.text, fontSize = 16.sp, modifier = Modifier.clip(RoundedCornerShape(18.dp))
                            .background(if (l.fromUser) V.c.accent else V.c.surface).padding(horizontal = 16.dp, vertical = 11.dp))
                    }
                }
            }
            Row(Modifier.padding(vertical = 18.dp)) { Button("Clear conversation") { vm.clearChat() } }
        }
        Column(Modifier.width(500.dp).fillMaxHeight().background(V.c.surface).padding(top = 80.dp, start = 28.dp, end = 28.dp)) {
            Text("Command explorer", color = V.c.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Text("${vm.nlu.entries.size} commands in English, हिंदी and Hinglish", color = V.c.text2, fontSize = 13.sp)
            SearchField(q, "Search by ID, intent or phrase", Modifier.fillMaxWidth().padding(vertical = 14.dp)) { q = it }
            LazyColumn {
                items(matches) { e ->
                    val applicable = e.pt.isEmpty() || "ALL" in e.pt || vm.sim.profile.powertrain.tag in e.pt
                    Column(Modifier.fillMaxWidth().clickable { vm.onUserText(e.ex["en"]?.firstOrNull()?.replace(Regex("\\{[^}]*\\}"), "Yash") ?: "", false) }.padding(vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(e.id, color = V.c.accent, fontSize = 13.sp); Spacer(Modifier.width(8.dp)); Text(e.intent, color = V.c.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            if (!applicable) Tag("Not on ${vm.sim.profile.powertrain.tag}")
                        }
                        e.ex.values.flatten().take(3).forEach { Text(it, color = V.c.text2, fontSize = 13.sp) }
                    }
                    Divider()
                }
            }
        }
    }
}
