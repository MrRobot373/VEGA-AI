package com.vega.ivi.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vega.ivi.BuildConfig
import com.vega.ivi.apps.Providers
import com.vega.ivi.comms.NotificationHub
import com.vega.ivi.comms.VegaNotification
import com.vega.ivi.core.MessagingApp
import com.vega.ivi.core.MusicApp
import com.vega.ivi.core.NavApp
import com.vega.ivi.core.SettingsStore
import com.vega.ivi.core.ThemeMode
import com.vega.ivi.core.VegaController
import com.vega.ivi.core.VoiceLang
import com.vega.ivi.ui.Badge
import com.vega.ivi.ui.Chip
import com.vega.ivi.ui.ColorDot
import com.vega.ivi.ui.KeyValue
import com.vega.ivi.ui.Panel
import com.vega.ivi.ui.SectionTitle
import com.vega.ivi.ui.SliderRow
import com.vega.ivi.ui.ToggleRow
import com.vega.ivi.ui.isOnline
import com.vega.ivi.ui.theme.V
import com.vega.ivi.vehicle.BodyType
import com.vega.ivi.vehicle.Feature
import com.vega.ivi.vehicle.Powertrain
import com.vega.ivi.vehicle.VehicleCommand
import com.vega.ivi.vehicle.VehicleProfile
import com.vega.ivi.voice.nlu.SteeringSide
import java.io.File
import kotlinx.coroutines.launch

private val SECTIONS = listOf("display" to "Display", "vega" to "VEGA assistant", "apps" to "App preferences", "places" to "Places & location",
    "permissions" to "Permissions", "troubleshoot" to "Troubleshooting", "about" to "About")

@Composable
private fun TextInput(value: String, hint: String, onChange: (String) -> Unit, password: Boolean = false, number: Boolean = false) {
    Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(V.c.raised).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Text(hint, color = V.c.text3, fontSize = 15.sp)
        BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(color = V.c.text, fontSize = 15.sp), cursorBrush = SolidColor(V.c.accent),
            visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.NumberPassword else KeyboardType.Text), modifier = Modifier.fillMaxWidth())
    }
}

/** Customer-facing System Settings. Vehicle configuration for clients lives in the PIN-protected Master Studio. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: VegaController, open: (String) -> Unit) {
    var section by remember { mutableStateOf("display") }
    val u by vm.store.user.collectAsState()
    val ctx = LocalContext.current
    fun upd(f: (com.vega.ivi.core.UserSettings) -> com.vega.ivi.core.UserSettings) = vm.store.updateUser(f)
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.RECORD_AUDIO] == true) { vm.micPermission = true; vm.startWakeLoop() }
    }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(250.dp).fillMaxHeight().background(V.c.surface).padding(top = 20.dp, start = 12.dp, end = 12.dp)) {
            Text("Settings", color = V.c.text, fontSize = 24.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 12.dp, bottom = 12.dp))
            SECTIONS.forEach { (id, l) ->
                Text(l, color = if (section == id) V.c.accent else V.c.text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (section == id) V.c.raised else Color.Transparent).clickable { section = id }.padding(horizontal = 12.dp, vertical = 14.dp))
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 28.dp, end = 80.dp, top = 18.dp, bottom = 40.dp)) {
            when (section) {
                "display" -> {
                    SectionTitle("Theme")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { ThemeMode.entries.forEach { t -> Chip(t.name.lowercase().replaceFirstChar { it.uppercase() }, u.theme == t) { upd { it.copy(theme = t) } } } }
                    SectionTitle("Clock")
                    ToggleRow("24-hour time", u.use24h) { v -> upd { it.copy(use24h = v) } }
                    SectionTitle("Accessibility")
                    ToggleRow("Reduce motion", u.reducedMotion, "Fewer camera moves in the 3D view") { v -> upd { it.copy(reducedMotion = v) } }
                }
                "vega" -> {
                    SectionTitle("Language")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { VoiceLang.entries.forEach { l -> Chip(l.label, u.voiceLang == l) { upd { it.copy(voiceLang = l) } } } }
                    Text("Auto listens in Hindi + English and replies in the language you spoke.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    SectionTitle("Listening")
                    ToggleRow("\"Hey VEGA\" wake word", u.wakeWord, "Keeps the microphone open for the wake phrase while VEGA is on screen") { v -> upd { it.copy(wakeWord = v) }; if (v) vm.startWakeLoop() else vm.stopVoice() }
                    ToggleRow("Speak replies", u.speakReplies) { v -> upd { it.copy(speakReplies = v) } }
                    SliderRow("Speaking speed", u.speechRate, 0.6f..1.6f, "%.1fx".format(u.speechRate)) { v -> upd { it.copy(speechRate = v) } }
                    SectionTitle("Messages")
                    ToggleRow("Privacy mode", u.privacyMode, "Read only who sent a message, not what it says") { v -> upd { it.copy(privacyMode = v) } }
                    ToggleRow("Announce new messages", u.announceMessages) { v -> upd { it.copy(announceMessages = v) } }
                    ToggleRow("Confirm before sending messages", u.confirmBeforeMessage) { v -> upd { it.copy(confirmBeforeMessage = v) } }
                    ToggleRow("Countdown before calling", u.confirmBeforeCall, "4-second cancel window") { v -> upd { it.copy(confirmBeforeCall = v) } }
                    SectionTitle("Understanding")
                    ToggleRow("\"My seat\" means the driver seat", u.myMeansDriver) { v -> upd { it.copy(myMeansDriver = v) } }
                    TextInput(u.driverName, "Your name (VEGA greets you with it)", { v -> upd { it.copy(driverName = v) } })
                }
                "apps" -> {
                    SectionTitle("When I say \"play …\" without naming an app, use")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { MusicApp.entries.forEach { a -> Chip(a.label + installedMark(vm, a), u.musicApp == a) { upd { it.copy(musicApp = a) } } } }
                    SectionTitle("Default messaging app")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { MessagingApp.entries.forEach { a -> Chip(a.label, u.messagingApp == a) { upd { it.copy(messagingApp = a) } } } }
                    SectionTitle("Navigation")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { NavApp.entries.forEach { a -> Chip(a.label, u.navApp == a) { upd { it.copy(navApp = a) } } } }
                    SectionTitle("Installed on this head unit")
                    listOf("YouTube" to Providers.Pkg.YOUTUBE, "YouTube Music" to Providers.Pkg.YT_MUSIC, "Spotify" to Providers.Pkg.SPOTIFY, "Google Maps" to Providers.Pkg.MAPS,
                        "WhatsApp" to Providers.Pkg.WHATSAPP, "Telegram" to Providers.Pkg.TELEGRAM, "Netflix" to Providers.Pkg.NETFLIX).forEach { (l, p) ->
                        KeyValue(l, if (vm.providers.firstInstalled(p) != null) "Installed" else "Not installed")
                    }
                    SectionTitle("Contacts")
                    ToggleRow("Show demo contacts", u.showDemoContacts, "Fictional contacts for presentations (no real calls)") { v -> upd { it.copy(showDemoContacts = v) } }
                }
                "places" -> {
                    SectionTitle("Saved places")
                    TextInput(u.homeAddress, "Home address", { v -> upd { it.copy(homeAddress = v) } }); Spacer(Modifier.height(10.dp))
                    TextInput(u.workAddress, "Work address", { v -> upd { it.copy(workAddress = v) } })
                    SectionTitle("Map start point when location is unavailable")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("New Delhi" to (28.6315 to 77.2167), "Mumbai" to (19.0760 to 72.8777), "Bengaluru" to (12.9716 to 77.5946), "Pune" to (18.5204 to 73.8567), "Ahmedabad" to (23.0225 to 72.5714)).forEach { (n, ll) ->
                            Chip(n, u.demoLat == ll.first) { upd { it.copy(demoLat = ll.first, demoLon = ll.second) } }
                        }
                    }
                    Text("Real GPS is used when location permission is granted.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
                "permissions" -> {
                    SectionTitle("Permissions")
                    fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
                    val media = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
                    listOf("Microphone" to Manifest.permission.RECORD_AUDIO, "Contacts" to Manifest.permission.READ_CONTACTS, "Phone calls" to Manifest.permission.CALL_PHONE,
                        "Location" to Manifest.permission.ACCESS_FINE_LOCATION, "Music files" to media).forEach { (l, p) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(l, color = V.c.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            if (has(p)) Badge("ALLOWED", V.c.ok) else Chip("Allow", false) { perms.launch(arrayOf(p)) }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Notification access (read messages)", color = V.c.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        if (NotificationHub.isListenerEnabled(ctx)) Badge("ALLOWED", V.c.ok)
                        else Chip("Open settings", false) { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                    Chip("Allow all", true) { perms.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, media)) }
                }
                "troubleshoot" -> {
                    SectionTitle("Diagnostics")
                    Panel(Modifier.fillMaxWidth()) {
                        KeyValue("Speech recognition", if (vm.speechIn.available) "Available (${u.voiceLang.tag})" else "Not available on this device")
                        KeyValue("Hindi voice output", if (vm.speechOut.hindiAvailable) "Installed" else "Not installed (English voice used)")
                        KeyValue("Internet", if (isOnline(ctx)) "Connected" else "Offline")
                        KeyValue("Local songs", "${vm.library.tracks.value.size}")
                        KeyValue("Voice catalogue", "${vm.nlu.entries.size} commands")
                    }
                    SectionTitle("Tests")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Chip("Test English voice", false) { vm.speechOut.speak("Hello, I am VEGA. Voice output is working.", com.vega.ivi.voice.nlu.Lang.EN) }
                        Chip("Test Hindi voice", false) { vm.speechOut.speak("नमस्ते, मैं वेगा हूँ।", com.vega.ivi.voice.nlu.Lang.HI) }
                        Chip("Test microphone", false) { vm.listen() }
                    }
                    SectionTitle("Reset")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Chip("Clear conversation", false) { vm.clearChat() }
                        Chip("Reset settings", false) { vm.store.resetUser(); vm.toast("Settings reset.") }
                        Chip("Rescan music", false) { vm.toast("Rescanning music…"); vm.scope.launch { vm.library.scan() } }
                    }
                }
                else -> {
                    SectionTitle("About")
                    Panel(Modifier.fillMaxWidth()) {
                        KeyValue("Product", "VEGA in-vehicle experience (demo)")
                        KeyValue("Version", BuildConfig.VERSION_NAME)
                        KeyValue("Vehicle data", "Simulated. No real vehicle is controlled.")
                        KeyValue("Maps", "© OpenStreetMap contributors, OpenFreeMap, OSRM, Photon")
                        KeyValue("3D engine", "three.js (MIT), bundled locally")
                    }
                    SectionTitle("For integrators")
                    Chip("Open Master Studio", false) { open("studio") }
                    Text("Master Studio configures client vehicles and is protected by a PIN.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

private fun installedMark(vm: VegaController, a: MusicApp): String {
    val p = when (a) { MusicApp.SPOTIFY -> Providers.Pkg.SPOTIFY; MusicApp.YT_MUSIC -> Providers.Pkg.YT_MUSIC; MusicApp.YOUTUBE -> Providers.Pkg.YOUTUBE; MusicApp.LOCAL -> return "" }
    return if (vm.providers.firstInstalled(p) != null) "" else " (not installed)"
}


// ------------------------------------------------------------------ Master Studio
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(vm: VegaController) {
    val studio by vm.store.studio.collectAsState()
    var unlocked by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    if (!unlocked) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("Master Studio", color = V.c.text, fontSize = 28.sp, fontWeight = FontWeight.Medium)
            Text(if (studio.pinHash == null) "Create a PIN to protect vehicle configuration" else "Enter the integrator PIN", color = V.c.text2, fontSize = 15.sp, modifier = Modifier.padding(bottom = 18.dp))
            Column(Modifier.width(320.dp)) {
                TextInput(pin, "PIN (4–8 digits)", { pin = it.filter(Char::isDigit).take(8) }, password = true, number = true)
                if (studio.pinHash == null) { Spacer(Modifier.height(10.dp)); TextInput(pin2, "Repeat PIN", { pin2 = it.filter(Char::isDigit).take(8) }, password = true, number = true) }
                Spacer(Modifier.height(14.dp))
                Chip(if (studio.pinHash == null) "Create PIN" else "Unlock", true) {
                    if (studio.pinHash == null) {
                        if (pin.length >= 4 && pin == pin2) { vm.store.updateStudio { it.copy(pinHash = SettingsStore.hashPin(pin)) }; unlocked = true } else vm.toast("PINs must match and have at least 4 digits.")
                    } else if (SettingsStore.hashPin(pin) == studio.pinHash) unlocked = true else { vm.toast("Wrong PIN."); pin = "" }
                }
            }
            if (!vm.sim.state.value.parked) Text("Studio changes are only allowed while parked.", color = V.c.warning, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
        }
        return
    }
    StudioContent(vm)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioContent(vm: VegaController) {
    val studio by vm.store.studio.collectAsState()
    val ctx = LocalContext.current
    var editingId by remember { mutableStateOf(studio.activeId) }
    val p = studio.profiles.firstOrNull { it.id == editingId } ?: studio.active
    var counter by remember { mutableIntStateOf(0) }
    fun save(np: VehicleProfile) {
        vm.store.updateStudio { s -> s.copy(profiles = s.profiles.map { if (it.id == np.id) np else it }) }
        if (np.id == studio.activeId) vm.activateProfile(np)
    }
    val glbPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val dir = File(ctx.filesDir, "models").apply { mkdirs() }
            val tmp = File(dir, "staging.glb")
            ctx.contentResolver.openInputStream(uri)!!.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            val head = tmp.inputStream().use { s -> ByteArray(12).also { s.read(it) } }
            require(head[0] == 'g'.code.toByte() && head[1] == 'l'.code.toByte() && head[2] == 'T'.code.toByte() && head[3] == 'F'.code.toByte()) { "Not a GLB file" }
            require(tmp.length() < 120L * 1024 * 1024) { "Model larger than 120 MB" }
            tmp.renameTo(File(dir, "vehicle.glb"))
            save(p.copy(model = "imported"))
            vm.toast("Model imported. Bindings use the reference node names (door_lf_dummy, bonnet_dummy, …).")
        }.onFailure { vm.toast("Import rejected: ${it.message}") }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(vm.store.exportStudio().toByteArray()) } }.onSuccess { vm.toast("Configuration exported (PIN not included).") }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.mapCatching { vm.store.importStudio(it).getOrThrow() }
            .onSuccess { vm.activateProfile(vm.store.studio.value.active); vm.toast("Configuration imported.") }.onFailure { vm.toast("Import failed: ${it.message}") }
    }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(300.dp).fillMaxHeight().background(V.c.surface).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("Master Studio", color = V.c.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Text("Client vehicle profiles", color = V.c.text2, fontSize = 13.sp, modifier = Modifier.padding(bottom = 12.dp))
            studio.profiles.forEach { vp ->
                Column(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(if (vp.id == editingId) V.c.raised else Color.Transparent).clickable { editingId = vp.id }.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(vp.name, color = V.c.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        if (vp.id == studio.activeId) Badge("ACTIVE", V.c.ok)
                    }
                    Text("${vp.client} · ${vp.powertrain.tag} · ${vp.body.label}", color = V.c.text2, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            Chip("Duplicate selected", false) {
                counter++
                val np = p.copy(id = "custom-${System.currentTimeMillis()}", name = p.name + " copy", client = "New client")
                vm.store.updateStudio { it.copy(profiles = it.profiles + np) }; editingId = np.id
            }
            Spacer(Modifier.height(8.dp))
            if (p.id != studio.activeId) Chip("Delete selected", false) { vm.store.updateStudio { s -> s.copy(profiles = s.profiles.filter { it.id != p.id }) }; editingId = studio.activeId }
            SectionTitle("Package")
            Chip("Export configuration", false) { exportLauncher.launch("vega-vehicles.json") }
            Spacer(Modifier.height(8.dp))
            Chip("Import configuration", false) { importLauncher.launch(arrayOf("application/json", "text/plain")) }
        }
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 28.dp, end = 80.dp, top = 18.dp, bottom = 40.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, color = V.c.text, fontSize = 26.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (p.id != studio.activeId) Chip("Activate on this head unit", true) { vm.activateProfile(p) }
            }
            SectionTitle("Identity")
            TextInput(p.name, "Vehicle name", { save(p.copy(name = it)) }); Spacer(Modifier.height(8.dp))
            TextInput(p.client, "Client", { save(p.copy(client = it)) }); Spacer(Modifier.height(8.dp))
            TextInput(studio.brandName, "Brand shown in the cockpit", { v -> vm.store.updateStudio { it.copy(brandName = v) } })
            SectionTitle("Powertrain")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Powertrain.entries.forEach { pt -> Chip(pt.label, p.powertrain == pt) {
                    save(p.copy(powertrain = pt, batteryKwh = if (pt.hasHvBattery) p.batteryKwh ?: (if (pt == Powertrain.BEV) 60.0 else if (pt == Powertrain.PHEV) 18.0 else 1.6) else null,
                        tankL = if (pt.liquidFuel) p.tankL ?: 45.0 else null, cngKg = if (pt.hasCng) p.cngKg ?: 12.0 else null,
                        features = if (pt == Powertrain.DIESEL) p.features + Feature.ADBLUE + Feature.DPF else p.features - Feature.ADBLUE - Feature.DPF))
                } }
            }
            SectionTitle("Body type")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { BodyType.entries.forEach { b -> Chip(b.label, p.body == b) { save(p.copy(body = b)) } } }
            SectionTitle("Layout")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip("Right-hand drive", p.steering == SteeringSide.RHD) { save(p.copy(steering = SteeringSide.RHD)) }
                Chip("Left-hand drive", p.steering == SteeringSide.LHD) { save(p.copy(steering = SteeringSide.LHD)) }
                Spacer(Modifier.width(16.dp))
                Chip("2 doors", p.doors == 2) { save(p.copy(doors = 2)) }; Chip("4 doors", p.doors == 4) { save(p.copy(doors = 4)) }
                Spacer(Modifier.width(16.dp))
                listOf(4, 5, 7).forEach { n -> Chip("$n seats", p.seats == n) { save(p.copy(seats = n)) } }
            }
            SectionTitle("Equipment")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Feature.entries.forEach { f -> Chip(f.label, p.has(f)) { save(p.copy(features = if (p.has(f)) p.features - f else p.features + f)) } }
            }
            SectionTitle("Specifications (demo values)")
            SliderRow("Rated range", p.ratedRangeKm.toFloat(), 150f..1200f, "${p.ratedRangeKm} km") { save(p.copy(ratedRangeKm = it.toInt())) }
            if (p.powertrain.hasHvBattery) SliderRow("Battery", (p.batteryKwh ?: 1.0).toFloat(), 1f..120f, "${"%.1f".format(p.batteryKwh)} kWh") { save(p.copy(batteryKwh = it.toDouble())) }
            if (p.powertrain.liquidFuel) SliderRow("Fuel tank", (p.tankL ?: 40.0).toFloat(), 20f..90f, "${p.tankL?.toInt()} L") { save(p.copy(tankL = it.toDouble())) }
            if (p.powertrain.hasCng) SliderRow("CNG capacity", (p.cngKg ?: 10.0).toFloat(), 5f..25f, "${"%.1f".format(p.cngKg)} kg") { save(p.copy(cngKg = it.toDouble())) }
            SectionTitle("3D model")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip("Reference GLB", p.model == "reference") { save(p.copy(model = "reference")) }
                Chip("Imported GLB", p.model == "imported") { save(p.copy(model = "imported")) }
                Chip("Neutral placeholder", p.model == "placeholder") { save(p.copy(model = "placeholder")) }
                Chip("Import GLB…", false) { glbPicker.launch(arrayOf("model/gltf-binary", "application/octet-stream", "*/*")) }
            }
            Text("Animated parts are bound by node name. Parts a model doesn't have (e.g. windows, seats) are shown as 2D indicators instead.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 12.dp)) {
                listOf("#2C4A6B", "#8D949C", "#B23A3A", "#E8E8E3", "#1F2E26", "#3A3F44", "#6E7B85", "#C9A227").forEach { hex ->
                    ColorDot(Color(android.graphics.Color.parseColor(hex)), p.paintHex.equals(hex, true)) { save(p.copy(paintHex = hex)) }
                }
            }
            SectionTitle("Demo tools (simulation only)")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip("Demo WhatsApp from Yash", false) { NotificationHub.post(VegaNotification("demo-${System.nanoTime()}", "com.whatsapp", "WhatsApp (demo)", "Yash", "Reached the station, where are you?", System.currentTimeMillis(), demo = true)) }
                Chip("Demo Telegram from Priya", false) { NotificationHub.post(VegaNotification("demo-${System.nanoTime()}", "org.telegram.messenger", "Telegram (demo)", "Priya", "Meeting moved to 4 pm.", System.currentTimeMillis(), demo = true)) }
                listOf("Low energy" to "sim.low_soc", "Low tyre pressure" to "sim.tpms", "Overheat warning" to "sim.overheat", "Clear faults" to "sim.clear_faults", "Reset vehicle" to "sim.reset_vehicle").forEach { (l, i) ->
                    Chip(l, false) { vm.sim.dispatch(VehicleCommand(i)) }
                }
            }
            Text("Demo messages are labelled \"demo\" everywhere and are never sent anywhere.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
