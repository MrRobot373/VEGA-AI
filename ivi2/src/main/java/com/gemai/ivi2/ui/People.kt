package com.gemai.ivi2.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gemai.demoui.voice.Mic
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.People
import com.gemai.ivi2.core.Tab
import com.gemai.ivi2.core.Welcome

@Composable internal fun Back(title: String, onBack: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Round("arrow-left", "Back", 38.dp, glyph = 18.dp, onClick = onBack); T(title, 22f, weight = 500) }

/** Who drives: the people of this car, a guest, or the valet. */
@Composable
fun ColumnScope.PeoplePage(ivi: Ivi) {
    val p = ivi.people
    Back("Profiles") { ivi.page = "" }
    Scroll(8) {
        if (p.all.isEmpty()) T("Add yourself, and the car remembers your seat, temperature, lights and music. With your voice saved, \"Hey Gem, hi\" is enough.", 16f, C.t2, lines = 5, line = 1.35f)
        for (x in p.all) Item(x.name, if (x.voice != null) "Knows your voice" else "Voice not saved yet", "user", p.current == x.name, 62.dp,
            trail = { Round("notebook-pen", "Change ${x.name}", 46.dp, Color.Transparent, if (p.current == x.name) C.onSoft else C.t2, 20.dp) { ivi.page = "person:${x.name}" } }) { ivi.touched(); if (!p.use(x.name)) ivi.type("pin") }
        if (p.all.size < 6) Item("Add a person", icon = "plus", height = 56.dp) { ivi.type("person") }
        State("Guest", if (p.current == People.GUEST) "On" else "Nothing is remembered", p.current == People.GUEST, Modifier.fillMaxWidth(), 56.dp) { ivi.touched(); if (p.current == People.GUEST) p.back() else if (!p.use(People.GUEST)) ivi.type("pin") }
        State("Valet", if (p.valet) "On" else "Hides what is private", p.valet, Modifier.fillMaxWidth(), 56.dp) { ivi.touched(); if (!p.valet) p.use(People.VALET) else if (!p.back()) ivi.type("pin") }
        Item("Valet PIN", if (ivi.text("valetPin").isBlank()) "None yet" else "Set", "key-round", height = 58.dp, subLines = 2) { ivi.type("newPin") }
        Item("Welcome", if (ivi.option("welcome", true)) "\"Welcome to ${ivi.brand}\"" else "Off", "sparkles", height = 58.dp) { ivi.page = "welcome" }
    }
}

@Composable
fun ColumnScope.PersonPage(ivi: Ivi, name: String) {
    val p = ivi.people; val x = p.find(name)
    if (x == null) { LaunchedEffect(Unit) { ivi.page = "people" }; return }
    var sure by remember(name) { mutableStateOf(false) }
    Back(x.name) { ivi.page = "people" }
    T("Seat, temperature, seat heating, mood light, volume and what you listened to are kept as you change them, while this profile is on.", 16f, C.t2, lines = 5, line = 1.35f)
    Item(if (x.voice == null) "Save my voice" else "Save my voice again", "Five lines to read, about a minute", "mic", height = 62.dp, subLines = 2) { ivi.touched(); ivi.page = "voice:${x.name}" }
    if (x.voice != null) Item("Forget my voice", icon = "mic-off", height = 56.dp) { ivi.touched(); p.forgetVoice(x.name) }
    Switch(ivi, "myMusic", true, "Go on with my music")
    Spacer(Modifier.weight(1f))
    Word(if (sure) "Tap again to remove ${x.name}" else "Remove this person", modifier = Modifier.fillMaxWidth()) { if (sure) { p.remove(x.name); ivi.page = "people" } else sure = true }
}

/** Five lines to read aloud. The sound itself is not kept, only the numbers that describe the voice. */
@Composable
fun ColumnScope.VoicePage(ivi: Ivi, name: String) {
    val p = ivi.people; val n = p.line
    Back("$name's voice") { p.cancelLearning(); ivi.page = "person:$name" }
    if (n == null) {
        T(p.lineNote.ifBlank { "Sit where you drive, with the fan low. Gem shows five lines, one after the other. Read each one aloud, the way you normally talk." }, 18f, if (p.lineNote.isBlank()) C.t2 else C.t, lines = 6, line = 1.35f)
        T("The sound isn't kept, only what makes your voice yours, encrypted on this unit.", 15f, C.t3, lines = 3, line = 1.3f)
        Spacer(Modifier.weight(1f))
        if (!ivi.micAllowed()) T("Allow the microphone in Settings first.", 16f, C.warm)
        val done = p.find(name)?.voice != null && p.lineNote.startsWith("Saved")
        Word(if (done) "Done" else "Start", true, Modifier.fillMaxWidth(), 64.dp, size = 19f, weight = 500) { if (done) { p.cancelLearning(); ivi.page = "people" } else if (ivi.micAllowed()) p.learn(name) }
        return
    }
    T("Line ${n + 1} of ${People.LINES.size}", 16f, C.t2)
    T(People.LINES[n], 26f, lines = 6, line = 1.35f)
    if (p.lineNote.isNotBlank()) T(p.lineNote, 16f, C.warm, lines = 2)
    Spacer(Modifier.weight(1f))
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(C.key)) { Box(Modifier.fillMaxHeight().fillMaxWidth(ivi.m.voice.level.coerceIn(0f, 1f)).background(C.on)) }
    Word("Stop", modifier = Modifier.fillMaxWidth()) { p.cancelLearning() }
}

/** The microphone check: one line at a time, with the noise of a drive around it. */
@Composable
fun ColumnScope.MicPage(ivi: Ivi) {
    val t = ivi.micTest; val n = t.at; val v = ivi.m.voice
    Back("Microphone") { t.stop(); ivi.page = "" }
    if (n != null) {
        T("Reading ${n + 1} of ${t.steps.size}", 16f, C.t2)
        T(t.line, 27f, lines = 5, line = 1.35f)
        T(t.note.ifBlank { "Read it aloud. The same line comes several times, each through another setting." }, 16f, if (t.note.isBlank()) C.t2 else C.warm, lines = 3, line = 1.3f)
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(C.key)) { Box(Modifier.fillMaxHeight().fillMaxWidth(v.level.coerceIn(0f, 1f)).background(C.on)) }
        Word("Stop", modifier = Modifier.fillMaxWidth()) { t.stop() }
        return
    }
    T(t.note.ifBlank { "Turn the fan on, sit where you drive, and read ${t.steps.size} short lines. Gem keeps the setting that hears you best." }, 16f, if (t.note.isBlank()) C.t2 else C.t, lines = 4, line = 1.3f)
    Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        for (m in Mic.entries) { val s = t.scores.firstOrNull { it.mic == m }; State(m.title, if (s != null) "${Math.round(s.heard * 100)}% heard" else if (v.mic == m) "In use" else "", v.mic == m, Modifier.fillMaxWidth(), 46.dp) { ivi.touched(); t.use(m) } }
    }
    if (!ivi.micAllowed()) T("Allow the microphone in Settings first.", 16f, C.warm)
    Word(if (t.scores.isEmpty()) "Start" else "Check again", true, Modifier.fillMaxWidth(), 60.dp, size = 18f, weight = 500) { if (ivi.micAllowed()) t.start() }
}

@Composable
fun ColumnScope.WelcomePage(ivi: Ivi) {
    Back("Welcome") { ivi.page = "people" }
    Switch(ivi, "welcome", true, "Greet me when I get in")
    Switch(ivi, "welcomeCar", true, "The car wakes up with me")
    Item("Name on the car", ivi.brand, "car-front", height = 60.dp) { ivi.type("brand") }
    T("Gem says good morning, afternoon or evening, wishes you well on festivals, and tells you when the fuel is low or something is next in your calendar. When it doesn't know yet who you are, it listens for a moment: say hi.", 16f, C.t2, lines = 8, line = 1.35f)
    Spacer(Modifier.weight(1f))
    Word("Try it", true, Modifier.fillMaxWidth(), 60.dp, size = 18f, weight = 500) { ivi.greet(now = true) }
}

/** In place of what is private while somebody else has the keys. */
@Composable
fun ColumnScope.ValetPanel(ivi: Ivi) {
    Head("Valet mode")
    Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) { Icon("lock", C.t2, 44.dp); Spacer(Modifier.height(16.dp)); T("Calls, messages, notes, settings and the browser are hidden until the owner is back.", 17f, C.t2, lines = 5, line = 1.35f, align = TextAlign.Center) }
    Word("Leave valet mode", true, Modifier.fillMaxWidth(), 60.dp, size = 18f, weight = 500) { ivi.touched(); if (!ivi.people.back()) ivi.type("pin") }
}

/** The first seconds in the car: the greeting over the whole screen. */
@Composable
fun WelcomeView(ivi: Ivi) {
    val w = ivi.welcome; var last by remember { mutableStateOf<Welcome.Words?>(null) }; if (w != null) last = w
    val a by animateFloatAsState(if (w != null) 1f else 0f, tween(700), label = "welcome")
    val x = last ?: return; if (a <= 0f) return
    Box(Modifier.fillMaxSize().alpha(a).background(Brush.radialGradient(listOf(Color(0xFF1B2126), Color(0xFF07080A)), radius = 1100f)).tap("Close the greeting") { ivi.welcomed() }, Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { T(x.top, 30f, C.t2, 300); Spacer(Modifier.height(14.dp)); T(x.main, 76f, C.t, 300, line = 1.15f, tight = true, align = TextAlign.Center, lines = 2) }
    }
}
