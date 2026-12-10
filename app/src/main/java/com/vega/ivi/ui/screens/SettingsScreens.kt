package com.vega.ivi.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vega.engine.InstallerPin
import com.vega.engine.PinAttempts
import com.vega.ivi.BuildConfig
import com.vega.ivi.apps.Providers
import com.vega.ivi.comms.NotificationHub
import com.vega.ivi.comms.VegaNotification
import com.vega.ivi.core.MessagingApp
import com.vega.ivi.core.MusicApp
import com.vega.ivi.core.NavApp
import com.vega.ivi.core.SettingsStore
import com.vega.ivi.core.ThemeMode
import com.vega.ivi.core.UserSettings
import com.vega.ivi.core.VegaController
import com.vega.ivi.core.VoiceLang
import com.vega.ivi.ui.Button
import com.vega.ivi.ui.Chip
import com.vega.ivi.ui.ColorDot
import com.vega.ivi.ui.Divider
import com.vega.ivi.ui.KeyValue
import com.vega.ivi.ui.ListRow
import com.vega.ivi.ui.ScreenTitle
import com.vega.ivi.ui.Section
import com.vega.ivi.ui.Segmented
import com.vega.ivi.ui.SliderRow
import com.vega.ivi.ui.Tag
import com.vega.ivi.ui.ToggleRow
import com.vega.ivi.ui.isOnline
import com.vega.ivi.ui.theme.Inter
import com.vega.ivi.ui.theme.V
import com.vega.ivi.vehicle.BodyType
import com.vega.ivi.vehicle.CarSetup
import com.vega.ivi.vehicle.Feature
import com.vega.ivi.vehicle.Powertrain
import com.vega.ivi.vehicle.VehicleCommand
import com.vega.ivi.vehicle.VehicleProfile
import com.vega.ivi.voice.nlu.SteeringSide
import kotlinx.coroutines.launch
import java.io.File

@Composable
private fun TextInput(value: String, hint: String, onChange: (String) -> Unit, password: Boolean = false, number: Boolean = false, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(V.c.surface).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Text(hint, color = V.c.text3, fontSize = 15.sp)
        BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(color = V.c.text, fontSize = 15.sp, fontFamily = Inter), cursorBrush = SolidColor(V.c.accent),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.NumberPassword else KeyboardType.Text), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Rail(title: String, items: List<Triple<String, String, ImageVector>>, selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.width(240.dp).fillMaxHeight().padding(top = 26.dp, start = 14.dp, end = 10.dp)) {
        Text(title, color = V.c.text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 14.dp, bottom = 16.dp))
        items.forEach { (id, label, icon) ->
            val sel = id == selected
            val bg by animateColorAsState(if (sel) V.c.surface else Color.Transparent, tween(180), label = "rail")
            Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable { onSelect(id) }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = if (sel) V.c.text else V.c.text2, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Text(label, color = if (sel) V.c.text else V.c.text2, fontSize = 16.sp, fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal)
            }
        }
    }
}

private val SECTIONS = listOf(
    Triple("display", "Display", Icons.Outlined.Palette), Triple("vega", "VEGA assistant", Icons.Outlined.Mic),
    Triple("apps", "Apps", Icons.Outlined.Apps), Triple("places", "Places", Icons.Outlined.Place),
    Triple("permissions", "Permissions", Icons.Outlined.Security), Triple("troubleshoot", "Troubleshooting", Icons.Outlined.Build),
    Triple("about", "About", Icons.Outlined.Info),
)

/** Customer-facing System Settings. Client vehicle configuration lives in the PIN-protected Master Studio. */
@Composable
fun SettingsScreen(vm: VegaController, open: (String) -> Unit) {
    var section by remember { mutableStateOf("display") }
    val u by vm.store.user.collectAsState()
    val ctx = LocalContext.current
    fun upd(f: (UserSettings) -> UserSettings) = vm.store.updateUser(f)
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.RECORD_AUDIO] == true) { vm.micPermission = true; vm.startWakeLoop() }
    }
    Row(Modifier.fillMaxSize()) {
        Rail("Settings", SECTIONS, section) { section = it }
        AnimatedContent(section, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "settings", modifier = Modifier.weight(1f).fillMaxHeight()) { sec ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 80.dp, top = 26.dp, bottom = 40.dp)) {
                when (sec) {
                    "display" -> {
                        ScreenTitle("Display")
                        Section("Appearance")
                        Segmented(listOf(ThemeMode.DARK to "Dark", ThemeMode.LIGHT to "Light", ThemeMode.AUTO to "Automatic"), u.theme, Modifier.width(420.dp)) { t -> upd { it.copy(theme = t) } }
                        Section("Clock")
                        Segmented(listOf(false to "12-hour", true to "24-hour"), u.use24h, Modifier.width(300.dp)) { v -> upd { it.copy(use24h = v) } }
                        Section("Accessibility")
                        ToggleRow("Reduce motion", u.reducedMotion, "Fewer camera movements in the 3D views") { v -> upd { it.copy(reducedMotion = v) } }
                    }
                    "vega" -> {
                        ScreenTitle("VEGA assistant")
                        Section("Language")
                        Segmented(listOf(VoiceLang.AUTO to "Hindi + English", VoiceLang.HI to "Hindi", VoiceLang.EN to "English"), u.voiceLang, Modifier.width(480.dp)) { l -> upd { it.copy(voiceLang = l) } }
                        Text("Auto listens in Indian English, which also catches Hinglish; choose Hindi if you mostly speak pure Hindi. VEGA replies in the language you speak.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                        Section("Listening")
                        ToggleRow("\"Hey VEGA\" (experimental)", u.wakeWord, "Keeps Google speech listening in a loop: most phones beep every few seconds. The mic button or steering-wheel button is more reliable.") { v -> upd { it.copy(wakeWord = v) }; if (v) vm.startWakeLoop() else vm.stopVoice() }
                        Divider()
                        ToggleRow("Spoken replies", u.speakReplies) { v -> upd { it.copy(speakReplies = v) } }
                        SliderRow("Speaking rate", u.speechRate, 0.6f..1.6f, "%.1f×".format(u.speechRate)) { v -> upd { it.copy(speechRate = v) } }
                        Section("Steering-wheel button")
                        val learning by vm.learningVoiceKey.collectAsState()
                        KeyValue("Voice button", if (learning) "Press the steering-wheel voice button now…" else com.vega.ivi.voice.VoiceKey.name(u.voiceKeyCode)); Divider()
                        KeyValue("Works while other apps are open", if (com.vega.ivi.voice.VoiceKey.serviceEnabled(ctx)) "On" else "Off (needs Android accessibility setting)")
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                            Button(if (learning) "Cancel" else "Learn button", primary = !learning) { vm.learnVoiceKey(!learning) }
                            if (u.voiceKeyCode != 0) Button("Use standard key") { vm.resetVoiceKey() }
                            Button("Accessibility settings") { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                        Section("Messages")
                        ToggleRow("Privacy mode", u.privacyMode, "Say who sent a message, not what it says") { v -> upd { it.copy(privacyMode = v) } }
                        Divider()
                        ToggleRow("Announce new messages", u.announceMessages) { v -> upd { it.copy(announceMessages = v) } }
                        Divider()
                        ToggleRow("Confirm before sending", u.confirmBeforeMessage) { v -> upd { it.copy(confirmBeforeMessage = v) } }
                        Divider()
                        ToggleRow("Countdown before calling", u.confirmBeforeCall, "4 seconds to cancel") { v -> upd { it.copy(confirmBeforeCall = v) } }
                        Section("Understanding")
                        ToggleRow("\"My seat\" means the driver's seat", u.myMeansDriver) { v -> upd { it.copy(myMeansDriver = v) } }
                        Spacer(Modifier.height(10.dp))
                        TextInput(u.driverName.takeIf { it != "Driver" } ?: "", "Your name, used in greetings", { v -> upd { it.copy(driverName = v.ifBlank { "Driver" }) } })
                    }
                    "apps" -> {
                        ScreenTitle("Apps")
                        Section("Music: when no app is named")
                        Segmented(MusicApp.entries.map { it to it.label.replace(" (local)", "") }, u.musicApp) { a -> upd { it.copy(musicApp = a) } }
                        Section("Messaging")
                        Segmented(MessagingApp.entries.map { it to it.label }, u.messagingApp, Modifier.width(420.dp)) { a -> upd { it.copy(messagingApp = a) } }
                        Section("Navigation")
                        Segmented(listOf(NavApp.GOOGLE_MAPS to "Google Maps", NavApp.IN_APP to "VEGA map"), u.navApp, Modifier.width(380.dp)) { a -> upd { it.copy(navApp = a) } }
                        Section("On this head unit")
                        listOf("YouTube" to Providers.Pkg.YOUTUBE, "YouTube Music" to Providers.Pkg.YT_MUSIC, "Spotify" to Providers.Pkg.SPOTIFY, "Google Maps" to Providers.Pkg.MAPS,
                            "WhatsApp" to Providers.Pkg.WHATSAPP, "Telegram" to Providers.Pkg.TELEGRAM, "Netflix" to Providers.Pkg.NETFLIX).forEach { (l, p) ->
                            KeyValue(l, if (vm.providers.firstInstalled(p) != null) "Installed" else "Not installed"); Divider()
                        }
                        Section("Contacts")
                        ToggleRow("Show demo contacts", u.showDemoContacts, "Fictional contacts for presentations. They never place real calls.") { v -> upd { it.copy(showDemoContacts = v) } }
                    }
                    "places" -> {
                        ScreenTitle("Places")
                        Section("Saved places")
                        TextInput(u.homeAddress, "Home address", { v -> upd { it.copy(homeAddress = v) } }); Spacer(Modifier.height(10.dp))
                        TextInput(u.workAddress, "Work address", { v -> upd { it.copy(workAddress = v) } })
                        Section("Map start point without GPS")
                        val cities = listOf("New Delhi" to (28.6315 to 77.2167), "Mumbai" to (19.0760 to 72.8777), "Bengaluru" to (12.9716 to 77.5946), "Pune" to (18.5204 to 73.8567), "Ahmedabad" to (23.0225 to 72.5714))
                        Segmented(cities.map { it.second.first to it.first }, u.demoLat) { lat -> val ll = cities.first { it.second.first == lat }.second; upd { it.copy(demoLat = ll.first, demoLon = ll.second) } }
                        Text("Real GPS is used whenever location permission is granted.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                    "permissions" -> {
                        ScreenTitle("Permissions")
                        Section("Android permissions") { Button("Allow all", primary = true) {
                            perms.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION, if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE)) } }
                        fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
                        val media = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
                        listOf("Microphone" to Manifest.permission.RECORD_AUDIO, "Contacts" to Manifest.permission.READ_CONTACTS, "Phone calls" to Manifest.permission.CALL_PHONE,
                            "Location" to Manifest.permission.ACCESS_FINE_LOCATION, "Music files" to media).forEach { (l, p) ->
                            ListRow(l) { if (has(p)) Text("Allowed", color = V.c.text2, fontSize = 15.sp) else Button("Allow") { perms.launch(arrayOf(p)) } }
                            Divider()
                        }
                        ListRow("Message notifications", sub = "Lets VEGA read WhatsApp, Telegram and SMS aloud") {
                            if (NotificationHub.isListenerEnabled(ctx)) Text("Allowed", color = V.c.text2, fontSize = 15.sp)
                            else Button("Open settings") { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                    }
                    "troubleshoot" -> {
                        ScreenTitle("Troubleshooting")
                        Section("Status")
                        KeyValue("Speech recognition", if (vm.speechIn.available) "Available · ${u.voiceLang.tag}" else "Not available on this device"); Divider()
                        KeyValue("Hindi voice", if (vm.speechOut.hindiAvailable) "Installed" else "Not installed, using English"); Divider()
                        val langs by vm.speechIn.languages.collectAsState()
                        LaunchedEffect(Unit) { vm.speechIn.checkLanguages() }
                        KeyValue("Hindi recognition", when {
                            !vm.speechIn.available -> "No recogniser"
                            langs == null -> "Not reported by this recogniser"
                            langs!!.onDevice.any { it.startsWith("hi") } -> "Supported · works offline"
                            langs!!.supported.any { it.startsWith("hi") } -> "Supported · may need internet"
                            else -> "Not offered: Hindi commands won't be heard"
                        }); Divider()
                        KeyValue("Internet", if (isOnline(ctx)) "Connected" else "Offline"); Divider()
                        KeyValue("Songs on this car", "${vm.library.tracks.value.size}"); Divider()
                        KeyValue("Voice commands", "${vm.nlu.entries.size}"); Divider()
                        val llm by vm.llmStatus.collectAsState()
                        KeyValue("On-device AI (English chat)", when (val l = llm) {
                            com.vega.ivi.core.LlmStatus.NotInstalled -> "Not installed"
                            is com.vega.ivi.core.LlmStatus.Loading -> "Loading ${l.name}…"
                            is com.vega.ivi.core.LlmStatus.Ready -> "${l.name} · ready"
                            is com.vega.ivi.core.LlmStatus.Failed -> "${l.name} · failed: ${l.reason.take(60)}"
                        }); Divider()
                        val turn by vm.trace.last.collectAsState()
                        KeyValue("Last voice turn", turn)
                        Section("Tests")
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button("English voice") { vm.speechOut.speak("Hello, I am VEGA. Voice output is working.", com.vega.ivi.voice.nlu.Lang.EN) }
                            Button("Hindi voice") { vm.speechOut.speak("नमस्ते, मैं वेगा हूँ।", com.vega.ivi.voice.nlu.Lang.HI) }
                            Button("Microphone") { vm.listen() }
                        }
                        Section("Reset")
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button("Clear conversation") { vm.clearChat() }
                            Button("Rescan music") { vm.scope.launch { vm.library.scan() }; vm.toast("Rescanning music") }
                            Button("Reset settings") { vm.store.resetUser(); vm.toast("Settings reset") }
                        }
                    }
                    else -> {
                        ScreenTitle("About")
                        Section("This system")
                        KeyValue("Product", "VEGA in-vehicle experience"); Divider()
                        KeyValue("Version", BuildConfig.VERSION_NAME); Divider()
                        KeyValue("Vehicle data", "Simulated. No real vehicle is controlled."); Divider()
                        KeyValue("Map data", "© OpenStreetMap contributors"); Divider()
                        KeyValue("Typeface", "Inter, SIL Open Font License")
                        Section("For integrators")
                        ListRow("Master Studio", sub = "Configure client vehicles. Protected by a PIN.", onClick = { open("studio") }) { Button("Open") { open("studio") } }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Master Studio
/** Wrong-PIN lockout shared by every visit to the Studio while the app runs. */
private object StudioPin { val attempts = PinAttempts() }

@Composable
fun StudioScreen(vm: VegaController) {
    val studio by vm.store.studio.collectAsState()
    var unlocked by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    if (!unlocked) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("Master Studio", color = V.c.text, fontSize = 28.sp, fontWeight = FontWeight.Medium)
            Text(if (studio.pinHash == null) "Create a PIN to protect vehicle configuration" else "Enter the integrator PIN", color = V.c.text2, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp, bottom = 22.dp))
            Column(Modifier.width(340.dp)) {
                TextInput(pin, "PIN, 4 to 8 digits", { pin = it.filter(Char::isDigit).take(8) }, password = true, number = true)
                if (studio.pinHash == null) { Spacer(Modifier.height(10.dp)); TextInput(pin2, "Repeat PIN", { pin2 = it.filter(Char::isDigit).take(8) }, password = true, number = true) }
                Spacer(Modifier.height(16.dp))
                Button(if (studio.pinHash == null) "Create PIN" else "Unlock", Modifier.fillMaxWidth(), primary = true) {
                    val stored = studio.pinHash
                    if (stored == null) {
                        if (InstallerPin.isValid(pin) && pin == pin2) { vm.store.updateStudio { it.copy(pinHash = InstallerPin.hash(pin)) }; unlocked = true } else vm.toast("The PINs must match and have 4 to 8 digits.")
                    } else {
                        val wait = StudioPin.attempts.waitMs()
                        if (wait > 0) vm.toast("Too many wrong PINs. Try again in ${(wait + 999) / 1000} s.")
                        else if (InstallerPin.verify(pin, stored)) {
                            StudioPin.attempts.record(true)
                            if (InstallerPin.needsUpgrade(stored)) vm.store.updateStudio { it.copy(pinHash = InstallerPin.hash(pin)) }
                            unlocked = true
                        } else { StudioPin.attempts.record(false); vm.toast("Wrong PIN"); pin = "" }
                    }
                }
            }
            if (!vm.sim.state.value.parked) Text("Studio changes are only allowed while parked.", color = V.c.warning, fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp))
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
    fun save(np: VehicleProfile) {
        vm.store.updateStudio { s -> s.copy(profiles = s.profiles.map { if (it.id == np.id) np else it }) }
        if (np.id == studio.activeId) vm.activateProfile(np)
    }
    val glbPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val dir = File(ctx.filesDir, "models").apply { mkdirs() }
            val tmp = File(dir, "staging.glb")
            ctx.contentResolver.openInputStream(uri)!!.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            val head = tmp.inputStream().use { s -> ByteArray(4).also { s.read(it) } }
            require(String(head) == "glTF") { "Not a GLB file" }
            require(tmp.length() < 120L * 1024 * 1024) { "Model larger than 120 MB" }
            tmp.renameTo(File(dir, "vehicle.glb"))
            save(p.copy(model = "imported"))
            vm.toast("Model imported. Moving parts bind by node name (door_lf_dummy, bonnet_dummy, …).")
        }.onFailure { vm.toast("Import rejected: ${it.message}") }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(vm.store.exportStudio().toByteArray()) } }.onSuccess { vm.toast("Configuration exported (PIN not included)") }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.mapCatching { vm.store.importStudio(it).getOrThrow() }
            .onSuccess { vm.activateProfile(vm.store.studio.value.active); vm.toast("Configuration imported") }.onFailure { vm.toast("Import failed: ${it.message}") }
    }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(300.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 26.dp, start = 20.dp, end = 12.dp)) {
            Text("Master Studio", color = V.c.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Text("Client vehicles", color = V.c.text2, fontSize = 13.sp, modifier = Modifier.padding(bottom = 14.dp))
            studio.profiles.forEach { vp ->
                val sel = vp.id == editingId
                val bg by animateColorAsState(if (sel) V.c.surface else Color.Transparent, tween(180), label = "prof")
                Column(Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(14.dp)).background(bg).clickable { editingId = vp.id }.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(vp.name, color = V.c.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        if (vp.id == studio.activeId) Tag("Active", V.c.ok)
                    }
                    Text("${vp.client} · ${vp.powertrain.tag} · ${vp.body.label}", color = V.c.text2, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Button("New from selected", Modifier.fillMaxWidth()) {
                val np = p.copy(id = "custom-${System.currentTimeMillis()}", name = p.name + " copy", client = "New client")
                vm.store.updateStudio { it.copy(profiles = it.profiles + np) }; editingId = np.id
            }
            if (p.id != studio.activeId) { Spacer(Modifier.height(8.dp)); Button("Delete selected", Modifier.fillMaxWidth()) { vm.store.updateStudio { s -> s.copy(profiles = s.profiles.filter { it.id != p.id }) }; editingId = studio.activeId } }
            Spacer(Modifier.height(8.dp))
            Button("Export", Modifier.fillMaxWidth()) { exportLauncher.launch("vega-vehicles.json") }
            Spacer(Modifier.height(8.dp))
            Button("Import", Modifier.fillMaxWidth()) { importLauncher.launch(arrayOf("application/json", "text/plain")) }
        }
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 80.dp, top = 26.dp, bottom = 40.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle(p.name, "${p.client} · ${p.provenance} values", Modifier.weight(1f))
                if (p.id != studio.activeId) Button("Activate", primary = true) { vm.activateProfile(p) }
            }
            Section("Identity")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextInput(p.name, "Vehicle name", { save(p.copy(name = it)) }, modifier = Modifier.weight(1f))
                TextInput(p.client, "Client", { save(p.copy(client = it)) }, modifier = Modifier.weight(1f))
                TextInput(studio.brandName, "Brand", { v -> vm.store.updateStudio { it.copy(brandName = v) } }, modifier = Modifier.weight(1f))
            }
            Section("Powertrain")
            Segmented(Powertrain.entries.map { it to it.tag }, p.powertrain) { pt ->
                save(p.copy(powertrain = pt, batteryKwh = if (pt.hasHvBattery) p.batteryKwh ?: (if (pt == Powertrain.BEV) 60.0 else if (pt == Powertrain.PHEV) 18.0 else 1.6) else null,
                    tankL = if (pt.liquidFuel) p.tankL ?: 45.0 else null, cngKg = if (pt.hasCng) p.cngKg ?: 12.0 else null,
                    features = if (pt == Powertrain.DIESEL) p.features + Feature.ADBLUE + Feature.DPF else p.features - Feature.ADBLUE - Feature.DPF))
            }
            Section("Body")
            Segmented(BodyType.entries.map { it to it.label.substringBefore(" /").substringBefore(" (") }, p.body) { save(p.copy(body = it)) }
            Section("Layout")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Segmented(listOf(SteeringSide.RHD to "Right-hand drive", SteeringSide.LHD to "Left-hand drive"), p.steering, Modifier.weight(1.4f)) { save(p.copy(steering = it)) }
                Segmented(listOf(2 to "2 doors", 4 to "4 doors"), p.doors, Modifier.weight(1f)) { save(p.copy(doors = it)) }
                Segmented(listOf(4 to "4", 5 to "5", 7 to "7 seats"), p.seats, Modifier.weight(1f)) { save(p.copy(seats = it)) }
            }
            Section("Equipment")
            Text("Switch off what this car doesn't have. Voice commands for switched-off equipment are refused politely instead of tried.",
                color = V.c.text2, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
            val caps = CarSetup.capabilities(p)
            CarSetup.catalogue.groups.forEach { g ->
                Text(g.group, color = V.c.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    g.items.forEach { sw ->
                        val on = caps.isOn(CarSetup.catalogue, sw.id)
                        val name = sw.label.en.removePrefix("a ").removePrefix("an ").replaceFirstChar(Char::uppercase)
                        if (CarSetup.fromPowertrain(sw.id)) Chip("$name · set by powertrain", on) { vm.toast("Change the powertrain above to change this.") }
                        else Chip(name, on) { save(CarSetup.set(p, sw.id, !on)) }
                    }
                }
                g.ranges.forEach { r ->
                    val cur = caps.range(CarSetup.catalogue, r.id) ?: (r.default[0]..r.default[1])
                    val lim = r.default[0].toFloat()..r.default[1].toFloat()
                    val name = r.label.en.replaceFirstChar(Char::uppercase)
                    SliderRow("$name, lowest", cur.first.toFloat(), lim, "${cur.first}") { save(CarSetup.setRange(p, r.id, it.toInt(), cur.last)) }
                    SliderRow("$name, highest", cur.last.toFloat(), lim, "${cur.last}") { save(CarSetup.setRange(p, r.id, cur.first, it.toInt())) }
                }
            }
            val unlinked = Feature.entries.filter { f -> CarSetup.catalogue.switches.none { it.vega == f.name } }
            if (unlinked.isNotEmpty()) {
                Text("Other equipment", color = V.c.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    unlinked.forEach { f -> Chip(f.label, p.has(f)) { save(p.copy(features = if (p.has(f)) p.features - f else p.features + f)) } }
                }
            }
            Section("Specifications")
            SliderRow("Rated range", p.ratedRangeKm.toFloat(), 150f..1200f, "${p.ratedRangeKm} km") { save(p.copy(ratedRangeKm = it.toInt())) }
            if (p.powertrain.hasHvBattery) SliderRow("Battery", (p.batteryKwh ?: 1.0).toFloat(), 1f..120f, "${"%.1f".format(p.batteryKwh)} kWh") { save(p.copy(batteryKwh = it.toDouble())) }
            if (p.powertrain.liquidFuel) SliderRow("Fuel tank", (p.tankL ?: 40.0).toFloat(), 20f..90f, "${p.tankL?.toInt()} L") { save(p.copy(tankL = it.toDouble())) }
            if (p.powertrain.hasCng) SliderRow("CNG capacity", (p.cngKg ?: 10.0).toFloat(), 5f..25f, "${"%.1f".format(p.cngKg)} kg") { save(p.copy(cngKg = it.toDouble())) }
            Section("3D model") { Button("Import GLB") { glbPicker.launch(arrayOf("model/gltf-binary", "application/octet-stream", "*/*")) } }
            Segmented(listOf("reference" to "Reference model", "imported" to "Imported model", "placeholder" to "Neutral placeholder"), p.model) { save(p.copy(model = it)) }
            Text("Parts a model doesn't have as separate nodes, such as windows or seats, are shown in the seat and climate views instead.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            Section("Paint")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("#2C4A6B", "#8D949C", "#B23A3A", "#E8E8E3", "#1F2E26", "#3A3F44", "#6E7B85", "#C9A227").forEach { hex ->
                    ColorDot(Color(android.graphics.Color.parseColor(hex)), p.paintHex.equals(hex, true)) { save(p.copy(paintHex = hex)) }
                }
            }
            Section("Demo tools (simulation only)")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button("WhatsApp from Yash") { NotificationHub.post(VegaNotification("demo-${System.nanoTime()}", "com.whatsapp", "WhatsApp", "Yash", "Reached the station, where are you?", System.currentTimeMillis(), demo = true)) }
                Button("Telegram from Priya") { NotificationHub.post(VegaNotification("demo-${System.nanoTime()}", "org.telegram.messenger", "Telegram", "Priya", "Meeting moved to 4 pm.", System.currentTimeMillis(), demo = true)) }
                listOf("Low energy" to "sim.low_soc", "Low tyre pressure" to "sim.tpms", "Overheat" to "sim.overheat", "Clear faults" to "sim.clear_faults", "Reset vehicle" to "sim.reset_vehicle").forEach { (l, i) ->
                    Button(l) { vm.sim.dispatch(VehicleCommand(i)) }
                }
            }
            Text("Demo messages are marked as demo everywhere and are never sent.", color = V.c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
