package com.gemai.ivi2.ui

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gemai.demoui.apps.ManualStore
import com.gemai.demoui.platform.AppEntry
import com.gemai.demoui.platform.Note
import com.gemai.demoui.platform.Notifications
import com.gemai.demoui.platform.CarLink
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Setup
import com.gemai.ivi2.core.Tab
import com.gemai.ivi2.core.UnitPhone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ====================================================================== all apps

private val OURS = listOf(Triple(Tab.MESSAGES, "message-square", "Messages"), Triple(Tab.WEB, "globe", "Browser"), Triple(Tab.STATUS, "gauge", "Car status"), Triple(Tab.NOTES, "notebook-pen", "Notes"), Triple(Tab.MANUAL, "book-open", "Car manual"), Triple(Tab.SETTINGS, "settings", "Settings"))
private val icons = HashMap<String, ImageBitmap?>()

@Composable
fun ColumnScope.AppsPanel(ivi: Ivi) {
    LaunchedEffect(Unit) { ivi.m.refreshApps() }
    Head("Apps")
    val apps = ivi.m.appList.filter { it.installed && it.pkg != null }
    LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(OURS, key = { it.third }) { (t, i, n) -> Tile(n, { ivi.open(t) }) { Icon(i, C.t, 28.dp) } }
        item(key = "Energy") { Tile(if (ivi.garage.electric) "Charging" else "Fuel", { ivi.openEnergy() }) { Icon(if (ivi.garage.electric) "zap" else "fuel", C.t, 28.dp) } }
        item(key = "Profiles") { Tile("Profiles", { ivi.open(Tab.SETTINGS); ivi.page = "people" }) { Icon("users", C.t, 28.dp) } }
        item(key = "FM radio") { Tile("FM radio", { ivi.open(Tab.MEDIA); ivi.radioOpen = true }) { Icon("radio", C.t, 28.dp) } }
        item(key = "Gem AI") { Tile("Gem AI", { ivi.open(Tab.SETTINGS); ivi.page = "ai" }) { Icon("sparkles", C.t, 28.dp) } }
        if (ivi.m.hasLocalMusic) item(key = "My music") { Tile("My music", { ivi.open(Tab.MEDIA); if (!ivi.visible) ivi.front(Tab.MEDIA); ivi.music.open = true }) { Icon("disc-3", C.t, 28.dp) } }
        items(apps, key = { it.pkg!! }) { a -> Tile(a.label, { ivi.touched(); if (!ivi.launchApp(a)) ivi.tell("${a.label} didn't open") }) { AppIcon(ivi, a) } }
    }
}
@Composable private fun Tile(name: String, onClick: () -> Unit, icon: @Composable () -> Unit) = Key(onClick, height = 92.dp, pad = 4.dp, label = name) { _, b ->
    Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) { Box(Modifier.size(40.dp), Alignment.Center) { icon() }; T(name, 13.5f, b, align = TextAlign.Center) }
}
@Composable
fun AppIcon(ivi: Ivi, a: AppEntry, size: Int = 40) {
    var im by remember(a.pkg) { mutableStateOf(icons[a.pkg!!]) }
    LaunchedEffect(a.pkg) { if (im == null) { im = withContext(Dispatchers.IO) { ivi.m.apps.icon(a, 96) }; icons[a.pkg!!] = im } }
    im?.let { Image(it, null, Modifier.size(size.dp)) } ?: Box(Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF33383D)))
}

// ====================================================================== messages

@Composable
fun ColumnScope.MessagesPanel(ivi: Ivi) {
    val all = Notifications.list
    val who = ivi.thread
    if (!Notifications.connected && all.isEmpty()) { Head("Messages"); Empty("Allow Gem IVI to read notifications, and messages from WhatsApp, Telegram and SMS show here.", "Allow") { ivi.front(Tab.SETTINGS); ivi.askFor(Setup.Need.NOTES) }; return }
    val mine = all.filter { who == null || com.gemai.demoui.platform.Contacts.similar(it.title, who) }
    Head(who ?: "Messages") { if (who != null) Pill("All") { ivi.touched(); ivi.thread = null } else if (all.any { it.kind != Note.Kind.CALL }) Pill("Clear") { ivi.touched(); Notifications.clearAll() } }
    if (mine.isEmpty()) { Empty(if (who == null) "No new messages" else "Nothing new from $who"); if (who != null) Word("Write to $who", modifier = Modifier.fillMaxWidth()) { ivi.m.voice.dictate(who) }; return }
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(mine, key = { it.key }) { n ->
            val open = who != null || mine.size == 1
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.key).tap { ivi.touched(); if (n.kind == Note.Kind.MESSAGE && who == null) ivi.thread = n.title else Notifications.open(n) }.padding(14.dp, 11.dp), Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { T(n.title, 17f, weight = 500, modifier = Modifier.weight(1f)); T(ago(n.time), 14f, C.t3) }
                T(n.text, 16f, C.t2, lines = if (open) 10 else 2, line = 1.3f)
                if (n.app.isNotBlank()) T(n.app, 13.5f, C.t3)
            }
        }
    }
    if (who != null) Two({ Word("Read aloud", modifier = it) { val n = mine.first(); ivi.m.voice.announce("${n.title} says: ${n.text}", "${n.title}: ${n.text}") } }, { Word("Reply", true, it, weight = 500) { ivi.m.voice.dictate(mine.first().title) } })
}

// ====================================================================== notes and reminders

@Composable
fun ColumnScope.NotesPanel(ivi: Ivi) {
    val m = ivi.m
    Head("Notes") { Pill("Add") { ivi.type("note") } }
    if (m.notes.isEmpty() && m.reminders.isEmpty()) { Empty("Say \"note: buy milk\" or \"remind me at six to call Priya\""); return }
    Scroll(8) {
        for (r in m.reminders.toList()) Item(r.text, (if (r.done) "Done, " else "") + ago(r.due).let { if (it.contains(':')) it else "$it, " + java.text.SimpleDateFormat("h:mm a", java.util.Locale.ENGLISH).format(java.util.Date(r.due)).lowercase() }, "bell", trail = { Round("x", "Delete", 38.dp, Color.Transparent, C.t2, 18.dp) { ivi.touched(); m.deleteReminder(r.id) } })
        for (n in m.notes.toList()) Item(n.text, ago(n.time), "notebook-pen", trail = { Round("x", "Delete", 38.dp, Color.Transparent, C.t2, 18.dp) { ivi.touched(); m.deleteNote(n.id) } })
    }
}

// ====================================================================== the car's manual

@Composable
fun ColumnScope.ManualPanel(ivi: Ivi) {
    val all = ivi.m.manual
    var open by remember(ivi.manualQuery) { mutableStateOf(if (ivi.manualQuery.isBlank()) null else ManualStore.search(all, ivi.manualQuery).firstOrNull() ?: all.firstOrNull { it.title == ivi.manualQuery }) }
    val t = open
    if (t == null) {
        Head("Car manual")
        Item("Search the manual", icon = "search", height = 50.dp) { ivi.type("manual") }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { items(all, key = { it.title }) { x -> Item(x.title, height = 50.dp) { ivi.touched(); open = x } } }
        return
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 38.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Round("arrow-left", "All topics", 38.dp, glyph = 18.dp) { ivi.touched(); if (ivi.manualQuery.isNotBlank()) ivi.manualQuery = "" else open = null }; T(t.title, 20f, weight = 500, lines = 2, modifier = Modifier.weight(1f)) }
    Scroll(9) {
        for (l in t.body.lines().map { it.trim() }.filter { it.isNotEmpty() }) when {
            l.startsWith("## ") -> T(l.drop(3), 17f, weight = 500, lines = 3, modifier = Modifier.padding(top = 6.dp))
            " | " in l -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { T(l.substringBefore(" | "), 15.5f, C.t2, lines = 3, modifier = Modifier.weight(1f)); T(l.substringAfter(" | ").replace(" | ", ", "), 15.5f, lines = 4, align = TextAlign.End, modifier = Modifier.weight(1.1f)) }
            else -> T(l.removePrefix("- "), 16f, if (l.startsWith("WARNING")) C.warm else C.t, lines = 14, line = 1.42f)
        }
    }
}

// ====================================================================== status of the car

@Composable
fun ColumnScope.StatusPanel(ivi: Ivi) {
    val m = ivi.m; val c = m.car
    Head("Car status")
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { T("${c.energy.rangeKm} km", 50f, weight = 300, line = 1f, tight = true); T("${c.energy.batteryPct.toInt()}% ${if (c.energy.fuel) "fuel" else "battery"}", 16f, C.t2) }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(C.key)) { Box(Modifier.fillMaxWidth(c.energy.batteryPct / 100f).height(6.dp).background(if (c.energy.batteryPct <= 15) C.warm else C.on)) }
    }
    Scroll(8) {
        val tr = c.trip
        if (tr.metres >= 100) Two({ Fact("This trip", if (tr.km < 10) "%.1f km".format(java.util.Locale.US, tr.km) else "${Math.round(tr.km)} km", false, it) }, { Fact("Driving time", (tr.seconds / 60).toInt().let { x -> if (x >= 60) "${x / 60} h ${x % 60} min" else "$x min" }, false, it) })
        if (tr.metres >= 100) Two({ Fact("Average speed", "${tr.averageKmh} km/h", false, it) }, { Fact("Fastest", "${tr.topKmh} km/h", false, it) })
        for (w in c.warnings) Item(w, icon = "triangle-alert", height = 52.dp)
        if (c.warnings.isEmpty()) Item("No warnings", icon = "check", height = 52.dp)
        if (!c.energy.fuel) Item(charging(c.energy), "Battery ${degrees(Math.round(c.energy.batteryTemp).toFloat())}, ${"%.0f".format(java.util.Locale.US, c.energy.kwhNow)} kWh left", "zap", height = 56.dp) { ivi.touched(); ivi.openEnergy() }
        if (ivi.garage.has("tpms")) { T("Tyres, ${if (m.pref("pressureUnit") == "PSI") "psi" else "bar"}", 16f, C.t2, modifier = Modifier.padding(top = 6.dp))
        fun p(v: Float) = if (m.pref("pressureUnit") == "PSI") "${Math.round(v * 14.5038f)}" else "%.1f".format(java.util.Locale.US, v)
        val low = c.tyres.lowAt
        for ((l, r) in listOf(("Front left" to c.tyres.fl) to ("Front right" to c.tyres.fr), ("Rear left" to c.tyres.rl) to ("Rear right" to c.tyres.rr)))
            Two({ Fact(l.first, p(l.second), l.second < low, it) }, { Fact(r.first, p(r.second), r.second < low, it) }) }
        Two({ Fact("Outside", degrees(c.outsideTemp.toInt().toFloat()), false, it) }, { Fact("Inside", degrees(Math.round(c.cabinTemp).toFloat()), false, it) })
        Two({ Fact("Gear", if (com.gemai.gemcar.CarAlert.NO_SPEED in c.alerts) "${c.gear}, – km/h" else if (c.speedKmh > 0) "${c.gear}, ${c.speedKmh} km/h" else "${c.gear}", false, it) }, { Fact("Parking brake", if (c.gear == com.gemai.gemcar.Gear.P) "On" else "Off", false, it) })
        Two({ Fact("Distance driven", "12,480 km", false, it) }, { Fact("Trip A", "132 km", false, it) })
        if (!ivi.garage.has("belts")) Fact("Washer fluid", "${c.wipers.fluidPct}%", c.wipers.fluidPct <= 10, Modifier.fillMaxWidth()) else Two({ Fact("Washer fluid", "${c.wipers.fluidPct}%", c.wipers.fluidPct <= 10, it) }, { Fact("Seat belts", if (c.comfort.unbeltedOccupants) "Open" else "Fastened", c.comfort.unbeltedOccupants, it) })
    }
}
@Composable internal fun Fact(name: String, value: String, bad: Boolean, modifier: Modifier) = Column(modifier.clip(RoundedCornerShape(16.dp)).background(C.key).padding(14.dp, 10.dp), Arrangement.spacedBy(2.dp)) { T(name, 15f, C.t2); T(value, 21f, if (bad) C.warm else C.t) }

// ====================================================================== settings and set-up

@Composable
fun ColumnScope.SettingsPanel(ivi: Ivi) {
    val su = ivi.setup; su.checked
    val act = LocalContext.current as? Activity
    val missing = su.missing()
    var credits by remember { mutableStateOf(false) }
    if (credits) { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Round("arrow-left", "Back", 38.dp, glyph = 18.dp) { credits = false }; T("Credits", 22f, weight = 500) }; Scroll(12) { for (l in CREDITS) T(l, 15.5f, C.t2, lines = 8, line = 1.4f) }; return }
    if (ivi.busOpen) { BusPage(ivi); return }
    if (ivi.page == "phone") { PairedPage(ivi); return }
    if (ivi.page == "check") { CheckPage(ivi); return }
    if (ivi.page == "ai") { GemAiPage(ivi); return }
    if (ivi.page == "screen") { ScreenPage(ivi); return }
    if (ivi.page == "mic") { MicPage(ivi); return }
    if (ivi.page == "people") { PeoplePage(ivi); return }
    if (ivi.page == "watch") { WatchPage(ivi); return }
    if (ivi.page == "try") { TryPage(ivi); return }
    if (ivi.page == "welcome") { WelcomePage(ivi); return }
    if (ivi.page == "car") { ThisCarPage(ivi); return }
    if (ivi.page.startsWith("person:")) { PersonPage(ivi, ivi.page.substringAfter(':')); return }
    if (ivi.page.startsWith("voice:")) { VoicePage(ivi, ivi.page.substringAfter(':')); return }
    Head(if (missing.isNotEmpty()) "Set up this unit" else "Settings")
    if (missing.isNotEmpty()) T("Android asks you to allow each of these once. After that calls, maps and messages all stay in this look.", 16f, C.t2, lines = 4, line = 1.35f)
    Scroll(8) {
        if (missing.isNotEmpty()) Word("Allow everything", true, Modifier.fillMaxWidth(), 60.dp, size = 18f, weight = 500) { act?.let(su::runAll) ?: ivi.front(Tab.SETTINGS) }
        if (su.blocked && act != null) Item("Did Android block it?", "Tap here, then the three dots, then \"Allow restricted settings\", and try again", "triangle-alert", height = 58.dp, subLines = 3) { su.appInfo(act) }
        for (n in Setup.Need.entries.filter(su::applies)) { val done = su.done(n); if (missing.isEmpty() || n.must) Item(n.title, if (done) "Allowed" else n.why, if (done) "check" else if (n.must) "circle-alert" else null, height = 58.dp, subLines = 2) { if (act != null) su.ask(act, n) else ivi.askFor(n) } }
        Head("Gem", Modifier.padding(top = 10.dp))
        val ai = ivi.m.voice.aiSettings
        Item("Gem AI", ai.mode.label + if (ai.mode == com.gemai.gemvoice.GemMode.OFFLINE) ", no internet used" else if (ai.hasKey) ", key saved" else ", needs an API key", "sparkles", height = 58.dp, subLines = 2) { ivi.page = "ai" }
        Item("Profiles", ivi.people.current ?: if (ivi.people.all.isEmpty()) "Nobody added yet" else "Who's driving?", "users", height = 58.dp) { ivi.page = "people" }
        Item("Gem speaks first", if (ivi.option("watch", true)) "Belts, doors, rain, tyres, speed" else "Off", "bell", height = 58.dp, subLines = 2) { ivi.page = "watch" }
        Switch(ivi, "heyGem", true, "Listen for \"Hey Gem\"")
        Item("Microphone", if (ivi.words("micCheck").isBlank()) "Find the best setting for this unit" else "Set to \"${ivi.m.voice.mic.title}\"", "mic", height = 58.dp, subLines = 2) { ivi.page = "mic" }
        Head("Screen", Modifier.padding(top = 10.dp))
        Item("Brightness", if (ivi.m.pref("autoBrightness") == false) "${m0(ivi).toInt()}%" else "As the unit has it", "sun", height = 58.dp) { ivi.page = "screen" }
        Switch(ivi, "rail", true, "Rail over other apps")
        Switch(ivi, "startWithCar", false, "Open when the unit starts")
        Head("This unit", Modifier.padding(top = 10.dp))
        Item("Check this unit", "What works here and what is missing", "gauge", height = 58.dp, subLines = 2) { ivi.page = "check" }
        Item("Paired phone", if (UnitPhone.takes || UnitPhone.dials) "Its calls show in this look" else "Calls of a phone on the unit's Bluetooth", if (UnitPhone.takes && UnitPhone.dials) "check" else "phone", height = 58.dp, subLines = 2) { ivi.page = "phone" }
        Head("Car", Modifier.padding(top = 10.dp))
        Item("This car", "${ivi.garage.name}, ${ivi.garage.kind.title.lowercase()}. Name, figures and options", if (ivi.garage.electric) "zap" else "fuel", height = 58.dp, subLines = 2) { ivi.page = "car" }
        Item("CAN bus", ivi.link.words, if (ivi.link.state == CarLink.State.LINKED) "check" else "car-front", height = 58.dp, subLines = 2) { ivi.busOpen = true; ivi.link.look(ask = true) }
        Head("Emergency", Modifier.padding(top = 10.dp))
        Item("Number", ivi.m.emergencyNumber, height = 54.dp) { ivi.type("sosNumber") }
        Item("Person to message", ivi.m.emergencyContact.ifBlank { "Nobody yet" }, height = 54.dp) { ivi.type("sosContact") }
        Item("Credits", height = 54.dp) { credits = true }
    }
}
@Composable private fun ColumnScope.ScreenPage(ivi: Ivi) {
    val own = ivi.m.pref("autoBrightness") == false; val v = (m0(ivi) / 10f).toInt().coerceIn(1, 10)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Round("arrow-left", "Back", 38.dp, glyph = 18.dp) { ivi.page = "" }; T("Screen", 22f, weight = 500) }
    Line("Brightness", if (own) "${v * 10}%" else "As the unit has it")
    Bar(v, 10, steps = false, height = 56.dp, label = "Screen brightness", min = 1) { ivi.touched(); ivi.m.changeSetting("brightness", it * 10f) }
    State("Let the unit decide", if (own) "Off" else "On", !own, Modifier.fillMaxWidth(), 56.dp) { ivi.touched(); ivi.m.changeSetting("autoBrightness", own) }
}
private fun m0(ivi: Ivi) = (ivi.m.pref("brightness") as? Number)?.toFloat() ?: 80f
@Composable fun Switch(ivi: Ivi, id: String, default: Boolean, name: String) { val on = ivi.option(id, default); State(name, if (on) "On" else "Off", on, Modifier.fillMaxWidth(), 54.dp) { ivi.keep(id, !on) } }

/** The messages between this screen and the car, newest first. */
@Composable
private fun ColumnScope.BusPage(ivi: Ivi) {
    val l = ivi.link
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Round("arrow-left", "Back", 38.dp, glyph = 18.dp) { ivi.busOpen = false }; T("CAN bus", 22f, weight = 500) }
    Item(l.words, l.hint, if (l.state == CarLink.State.LINKED) "check" else if (l.state in listOf(CarLink.State.FAILED, CarLink.State.ASK, CarLink.State.TAKEN)) "circle-alert" else null, height = 58.dp, subLines = 2) { l.look(ask = true) }
    if (l.hasBus) State("Car over the network", if (l.network) "On" else "Off", l.network, Modifier.fillMaxWidth(), 54.dp) { ivi.touched(); l.network = !l.network }
    if (l.lines.isEmpty()) T("Change something in the car and its message appears here, also without an adapter.", 16f, C.t2, lines = 3, line = 1.35f)
    Scroll(12) {
        for (x in l.lines) Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T("${x.id}  ${x.data}", 15.5f, even = true); T(if (x.out) "sent" else "car", 15f, if (x.out) C.t3 else C.answer) }
            T(x.words, 15f, C.t2, lines = 2)
        }
    }
}

private val CREDITS = listOf(
    "Who is speaking: 3D-Speaker CAM++ (Apache License 2.0), trained on VoxCeleb.",
    "Car model by geyges on Sketchfab, free standard licence.",
    "Icons from Lucide, ISC licence.",
    "Geist and Anek Devanagari typefaces, SIL Open Font Licence.",
    "Speech recognition runs on this unit with TinyASR (Apache 2.0) and, behind it, sherpa-onnx (Apache 2.0) with AI4Bharat IndicConformer (MIT); noise removal by GTCRN (MIT); voice detection by Silero (MIT).",
    "Songs that come with the app: \"Indore\", \"Vadodora\" and \"Vadodora Chill Mix\" by Kevin MacLeod (incompetech.com), licensed under Creative Commons Attribution 4.0, creativecommons.org/licenses/by/4.0; volume evened out and files made smaller.",
    "\"Mangala\" sung by Veena Kinhal, and from FreePD: \"River Meditation\" by Jason Shaw, \"Meditating Beat\" and \"Connecting Rainbows\" by Kevin MacLeod, \"Be Chillin\" and \"Nomadic Sunset\" by Alexander Nakarada, \"A Waltz for Naseem\" by dogsounds, \"Romantic Inspiration\"; all given to the public domain (CC0).",
    "The light show's music was made for this app.",
    "Videos play in YouTube's own player and belong to their owners. Maps and guidance by Google Maps.",
)

// ====================================================================== typing

private class Ask(val title: String, val hint: String, val tips: (String) -> List<Pair<String, String>>, val done: (String) -> Unit)

/** One big field with the keyboard under it, and suggestions while you type. */
@Composable
fun ColumnScope.TypingPanel(ivi: Ivi, what: String) {
    val m = ivi.m
    fun people(q: String) = m.contacts.filter { c -> q.isBlank() || c.name.split(' ').any { it.startsWith(q, true) } || c.name.startsWith(q, true) || q.any(Char::isDigit) && q.filter(Char::isDigit) in c.number.filter(Char::isDigit) }.take(8).map { it.name to it.number }
    val a = when (what) {
        "tube" -> Ask("YouTube", "Song, video or channel", { emptyList() }) { ivi.front(Tab.MEDIA); ivi.tube.search(it, play = false) }
        "place" -> Ask("Where to?", "Place or address", { emptyList() }) { if (!ivi.maps.go(it)) ivi.tell("No maps app on this unit yet") }
        "home" -> Ask("Home", "Address of your home", { emptyList() }) { ivi.maps.home = it }
        "office" -> Ask("Office", "Address of your office", { emptyList() }) { ivi.maps.office = it }
        "contact" -> Ask("Call", "Name or number", ::people) { t -> val c = m.contacts.firstOrNull { it.name == t } ?: people(t).firstOrNull()?.let { p -> m.contacts.first { it.name == p.first } }; if (c != null) ivi.call(c.name, c.number) else if (t.count(Char::isDigit) >= 3) ivi.call(t, t) }
        "manual" -> Ask("Car manual", "For example tyre pressure", { q -> if (q.length < 3) emptyList() else ManualStore.search(m.manual, q).take(6).map { it.title to "" } }) { ivi.manualQuery = it }
        "aiKey" -> Ask("API key", "Starts with nvapi-", { emptyList() }) { t -> val k = keyIn(t); if (k == null) ivi.tell("That doesn't look like a key") else runCatching { m.voice.aiSettings.saveKey(k) }.onSuccess { ivi.tell("The key is saved") }.onFailure { ivi.tell("This unit could not store the key") } }
        "web" -> Ask("Browser", "Search or address", { emptyList() }) { if (!ivi.web.go(it)) ivi.tell("Pages can't open on this unit") }
        "person" -> Ask("New person", "First name", { emptyList() }) { n -> if (ivi.people.add(n)) { ivi.tab = com.gemai.ivi2.core.Tab.SETTINGS; ivi.page = "person:" + ivi.people.current } else ivi.tell("That name is taken or can't be used") }
        "brand" -> Ask("Name on the car", "Gem", { emptyList() }) { ivi.keep("brand", it.take(18)) }
        "pin" -> Ask("Valet PIN", "4 to 8 digits", { emptyList() }) { if (!ivi.people.pin(it)) ivi.tell("That's not the PIN") }
        "newPin" -> Ask("New valet PIN", "4 to 8 digits", { emptyList() }) { t -> if (ivi.people.valet) ivi.tell("Leave valet mode first") else if (t == "0") ivi.people.setPin("") else if (t.length in 4..8 && t.all(Char::isDigit)) { ivi.people.setPin(t); ivi.tell("The PIN is set") } else ivi.tell("Use 4 to 8 digits, or 0 for none") }
        "carName" -> Ask("Name of the car", ivi.garage.kind.code, { emptyList() }) { n -> ivi.fit { ivi.garage.name = n } }
        "unitPrice" -> Ask("Electricity, ₹ a unit", "For example 8", { emptyList() }) { t -> t.replace(',', '.').toFloatOrNull()?.takeIf { it in 1f..100f }?.let { ivi.keep("unitPrice", it) } ?: ivi.tell("Write a number, for example 8.5") }
        "fuelPrice" -> Ask("Petrol, ₹ a litre", "For example 105", { emptyList() }) { t -> t.replace(',', '.').toFloatOrNull()?.takeIf { it in 20f..400f }?.let { ivi.keep("fuelPrice", it) } ?: ivi.tell("Write a number, for example 105") }
        "sosNumber" -> Ask("Emergency number", "112", { emptyList() }) { m.emergencyNumber = it }
        "sosContact" -> Ask("Person to message", "Name from contacts", ::people) { m.emergencyContact = it }
        else -> Ask("Note", "Write a note", { emptyList() }) { m.addNote(it) }
    }
    var v by remember(what) { val s = when (what) { "tube" -> ivi.tube.query; "web" -> ivi.web.asked; "brand" -> ivi.brand; "home" -> ivi.maps.home; "office" -> ivi.maps.office; "carName" -> ivi.garage.name; "unitPrice" -> ivi.unitPrice?.let(::money) ?: ""; "fuelPrice" -> ivi.fuelPrice?.let(::money) ?: ""; else -> "" }; mutableStateOf(TextFieldValue(s, TextRange(0, s.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(what) { delay(80); runCatching { focus.requestFocus() } }
    fun finish(t: String) { ivi.typing = null; if (t.isNotBlank()) a.done(t.trim()) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Round("x", "Cancel", 38.dp, glyph = 18.dp) { ivi.typing = null }; T(a.title, 22f, weight = 500, modifier = Modifier.weight(1f)); if (v.text.isNotBlank()) Pill("Done", true) { finish(v.text) } }
    Box(Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(16.dp)).background(C.key).padding(16.dp, 17.dp)) {
        if (v.text.isEmpty()) T(a.hint, 18f, C.t3)
        BasicTextField(v, { v = it }, Modifier.fillMaxWidth().focusRequester(focus), textStyle = fieldStyle(), singleLine = true, cursorBrush = SolidColor(C.on), visualTransformation = if (what == "aiKey" || what == "pin" || what == "newPin") androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = what != "aiKey", keyboardType = if (what == "aiKey" || what == "pin" || what == "newPin") androidx.compose.ui.text.input.KeyboardType.Password else if (what == "unitPrice" || what == "fuelPrice") androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Text), keyboardActions = KeyboardActions(onDone = { finish(v.text) }))
    }
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { items(a.tips(v.text.trim()), key = { it.first }) { (t, s) -> Item(t, s, height = 54.dp) { finish(t) } } }
}
