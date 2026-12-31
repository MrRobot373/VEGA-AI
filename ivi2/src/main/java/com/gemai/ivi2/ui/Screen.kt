package com.gemai.ivi2.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.gemai.demoui.platform.Note
import com.gemai.demoui.platform.Notifications
import com.gemai.demoui.voice.VoicePhase
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.CallPhase
import com.gemai.ivi2.core.From
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Shot
import com.gemai.ivi2.core.Tab
import kotlinx.coroutines.delay

val RAIL = listOf(Triple(Tab.CAR, "car-front", "Car"), Triple(Tab.CLIMATE, "fan", "Climate"), Triple(Tab.SEATS, "armchair", "Seats"), Triple(Tab.LIGHTS, "lightbulb", "Lights"), Triple(Tab.MEDIA, "music", "Media"), Triple(Tab.MAP, "navigation", "Map"), Triple(Tab.PHONE, "phone", "Phone"))

/** This look's own full screen: the car, the panel beside the driver, the rail. */
@Composable
fun Screen(ivi: Ivi, still: Boolean = false, cover: Boolean = false) = Stage(Modifier.background(C.ink)) {
    val m = ivi.m
    val video = ivi.tab == Tab.MEDIA && ivi.tube.onScreen
    CarView(Look(ivi.shot, ivi.tab, m.car, ivi.frontFog, ivi.rearFog, ivi.moodLevel, ivi.dragging, m.system.clock.substringBefore(' '), ivi.cabinLight, ivi.flashing, m.flag("foldMirrors"), m.flag("glovebox"), ivi.scenes.course, m.pref("pressureUnit") == "PSI", ivi.scenes.play == com.gemai.ivi2.core.Scenes.Play.SHOW), Modifier.fillMaxSize(), still)
    Shade()
    val dark by animateFloatAsState(if (video || ivi.tab == Tab.MEDIA && (ivi.music.open && !ivi.radioOpen) || ivi.tab == Tab.WEB && ivi.web.open) 1f else 0f, tween(350), label = "dark")
    if (dark > 0f) Box(Modifier.fillMaxSize().alpha(dark).background(C.ink))
    val library = ivi.tab == Tab.MEDIA && ivi.music.open && !ivi.radioOpen && !video; val page = ivi.tab == Tab.WEB && ivi.web.open
    val full = video && ivi.wide || page && ivi.webWide
    val alone = ivi.scenes.play != null; val chrome by animateFloatAsState(if (alone) 0f else 1f, tween(if (alone) 350 else 900), label = "chrome")
    if (!alone && !cover) VoiceLight(ivi)
    if (!full && (chrome > 0f || !alone)) Box(Modifier.fillMaxSize().alpha(if (still && !alone) 1f else chrome)) {
        Top(ivi)
        if (library) MyMusic(ivi, Modifier.offset(22.dp, 84.dp)) else if (!page) Dock(ivi, Modifier.align(Alignment.BottomStart).offset(40.dp, (-28).dp))
        Panel(ivi, Modifier.align(Alignment.TopEnd).offset((-104).dp, 84.dp))
    }
    if (!still && !cover) Video(ivi, video)
    if (!cover) WebPage(ivi)
    if (chrome > 0f || !alone) Rail(ivi, Modifier.align(Alignment.TopEnd).alpha(if (still && !alone) 1f else chrome))
    if (!cover) SceneView(ivi)
    if (!cover) WelcomeView(ivi)
    // Gem's words stay readable over a scene.
    if (alone && !cover) wordsOf(ivi)?.let { w -> Box(Modifier.offset(40.dp, 20.dp).width(770.dp)) { Words(ivi, w) } }
}

/** YouTube's player: beside the panel, over the panel's place when widened, or small while another screen is open. */
@Composable
private fun BoxScope.Video(ivi: Ivi, main: Boolean) {
    val tube = ivi.tube
    if (!tube.onScreen) return
    val small = !main
    if (small && !tube.playing) return
    val w by animateDpAsState(if (small) 356.dp else if (ivi.wide) 1152.dp else 788.dp, tween(320), label = "w")
    val x by animateDpAsState(if (small) 40.dp else if (ivi.wide) 22.dp else 22.dp, tween(320), label = "x")
    val y by animateDpAsState(if (small) 420.dp else if (ivi.wide) 36.dp else 84.dp, tween(320), label = "y")
    // Square corners: a rounded cut-out makes some graphics chips draw the page without its video.
    Box(Modifier.offset(x, y).size(w, w * 9 / 16)) {
        androidx.compose.runtime.key(ivi.starts, tube.made) { AndroidView({ tube.detached() }, Modifier.fillMaxSize()) }
        if (small) Box(Modifier.fillMaxSize().tap("Show the video") { ivi.open(Tab.MEDIA) })
    }
}

/** Time and temperature; while Gem listens or answers, its words take their place. */
@Composable
private fun BoxScope.Top(ivi: Ivi) {
    val m = ivi.m; val words = wordsOf(ivi)
    val busy by animateFloatAsState(if (words != null || banner(ivi) != null) 1f else 0f, tween(220), label = "words")
    Row(Modifier.offset(40.dp, 26.dp).alpha(1f - busy), Arrangement.spacedBy(16.dp), Alignment.Bottom) {
        T(m.system.clock.substringBefore(' '), 22f, weight = 500); T("${m.car.outsideTemp.toInt()}° outside", 18f, C.t2)
        Signals(ivi)
    }
    Box(Modifier.offset(40.dp, 20.dp).width(770.dp)) { if (words != null) Words(ivi, words) else banner(ivi)?.let { Banner(ivi, it) } }
    // Whose car it is right now; a tap opens the profiles.
    val who = ivi.people.current
    Row(Modifier.align(Alignment.TopEnd).offset((-104).dp, 20.dp).height(46.dp).tap("Profiles") { ivi.open(Tab.SETTINGS); ivi.page = "people" }.padding(horizontal = 8.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        if (who != null || ivi.people.all.isNotEmpty()) { Icon("user", C.t2, 18.dp); T(who ?: "Who's driving?", 18f, C.t) }
        T(if (m.car.body.locked) "Locked" else "Unlocked", 18f, C.t2)
    }
}

/** The two green arrows of the turn signals, as behind every steering wheel. */
@Composable
private fun Signals(ivi: Ivi) {
    val l = ivi.m.car.lights; val left = l.hazard || l.turn == com.gemai.gemcar.Turn.LEFT; val right = l.hazard || l.turn == com.gemai.gemcar.Turn.RIGHT; if (!left && !right) return
    var on by remember { mutableStateOf(true) }; LaunchedEffect(left, right) { on = true; while (true) { delay(410); on = !on } }
    Row(Modifier.alpha(if (on) 1f else .15f), Arrangement.spacedBy(10.dp)) { if (left) Icon("arrow-left", C.answer, 24.dp); if (right) Icon("arrow-right", C.answer, 24.dp) }
}

data class Said(val heard: String, val answer: String, val listening: Boolean, val choices: List<String>)
/** What Gem is hearing or saying right now, or a line from the screen itself. */
fun wordsOf(ivi: Ivi): Said? {
    val v = ivi.m.voice
    if (v.visible) {
        val r = v.reply
        val answer = if (v.phase == VoicePhase.LISTENING || v.phase == VoicePhase.THINKING) "" else v.lastError ?: r?.let { it.text }.orEmpty()
        if (v.heard.isNotBlank() || answer.isNotBlank() || v.phase == VoicePhase.LISTENING) return Said(v.heard, answer, v.phase == VoicePhase.LISTENING, r?.choices?.map { if (r.lang == com.gemai.gemvoice.nlu.Lang.HI) it.hi else it.en }.orEmpty())
    }
    (ivi.notice ?: ivi.m.feedback)?.let { return Said("", it, false, emptyList()) }
    return null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Words(ivi: Ivi, s: Said) = Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
    if (s.heard.isNotBlank()) T(s.heard, 27f, lines = 2) else if (s.listening) T("Listening", 27f, C.t2)
    if (s.answer.isNotBlank()) T(s.answer, if (s.heard.isBlank()) 22f else 18f, if (s.heard.isBlank()) C.t else C.t2, lines = 3, line = 1.35f)
    if (s.choices.isNotEmpty() && !s.listening) FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { s.choices.forEachIndexed { i, c -> Pill(c, fill = Color(0xF02B2F33)) { ivi.m.voice.choose(i) } } }
}

// ---------------------------------------------------------------- a message that just came in

fun banner(ivi: Ivi): Note? = Notifications.incoming?.takeIf { it.kind == Note.Kind.MESSAGE }

@Composable
fun Banner(ivi: Ivi, n: Note) {
    LaunchedEffect(n.key, n.text) { delay(9000); if (Notifications.incoming?.key == n.key) Notifications.incoming = null }
    Row(Modifier.widthIn(max = 760.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xF21C1F21)).padding(14.dp, 11.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Face(n.title, 44)
        Column(Modifier.weight(1f, fill = false)) { T(n.title + "  ·  " + n.app, 15f, C.t2); T(n.text, 19f, lines = 2) }
        Pill("Read") { Notifications.incoming = null; ivi.m.voice.announce("${n.title} says: ${n.text}", "${n.title}: ${n.text}") }
        Pill("Reply", true) { Notifications.incoming = null; ivi.m.voice.dictate(n.title) }
    }
}

// ---------------------------------------------------------------- bottom left: what is playing, and the temperature

@Composable
private fun Dock(ivi: Ivi, modifier: Modifier) = Row(modifier.width(752.dp).height(56.dp), Arrangement.spacedBy(15.dp), Alignment.CenterVertically) {
    val n = ivi.now
    Row(Modifier.weight(1f).tap("Media") { ivi.open(Tab.MEDIA) }, Arrangement.spacedBy(15.dp), Alignment.CenterVertically) {
        Cover(n.art, 56.dp, 56.dp, if (n.from == From.TUBE) "youtube" else "music")
        if (n.from == From.NONE) Column { T("Play something", 17f); T("Say \"play old songs\"", 15f, C.t2) }
        else Column { T(n.title, 17f); T(n.source + if (n.playing) "" else ", paused", 15f, C.t2) }
    }
    if (n.from != From.NONE) Round(if (n.playing) "pause" else "play", if (n.playing) "Pause" else "Play", 50.dp, Color.Transparent) { ivi.playPause() }
    val t = ivi.m.car.climate.driverTemp
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Round("minus", "Cooler", 50.dp, Color.Transparent) { ivi.warmer(-.5f) }
        T(degrees(t), 27f, weight = 300, align = TextAlign.Center, modifier = Modifier.width(76.dp))
        Round("plus", "Warmer", 50.dp, Color.Transparent) { ivi.warmer(.5f) }
    }
}

// ---------------------------------------------------------------- the rail

@Composable
fun Rail(ivi: Ivi, modifier: Modifier = Modifier, over: Boolean = false) = Box(modifier.width(104.dp).height(720.dp)) {
    val open = !over || ivi.panelOpen
    Box(Modifier.offset(20.dp, 14.dp).size(64.dp, 58.dp)) { val on = open && ivi.tab !in RAIL.map { it.first }
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(if (on) C.on else Color.Transparent).semantics { contentDescription = "Apps" }.tap("Apps") { ivi.open(Tab.APPS) }, Alignment.Center) { Icon("layout-grid", if (on) C.onInk else C.t2, 26.dp) } }
    val live = Calls.main
    Column(Modifier.offset(20.dp, 84.dp).size(64.dp, 552.dp), Arrangement.SpaceBetween) {
        for ((t, icon, name) in RAIL) {
            val on = open && ivi.tab == t && Calls.ringing == null && ivi.m.sosAt == null
            val call = t == Tab.PHONE && live != null && live.phase != CallPhase.ENDED
            Column(Modifier.size(64.dp, 72.dp).clip(RoundedCornerShape(20.dp)).background(if (call) (if (live!!.phase == CallPhase.RINGING) C.answer else if (on) C.on else C.answer) else if (on) C.on else Color.Transparent)
                .semantics { contentDescription = name }.tap(name) { ivi.open(t) }, Arrangement.spacedBy(5.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                val ink = if (call && !(on && live!!.phase != CallPhase.RINGING)) Color.White else if (on) C.onInk else C.t2
                Icon(icon, ink, 26.dp)
                T(if (call && live!!.phase == CallPhase.TALKING && live.since > 0) timer(live.since, maxOf(ivi.clock, live.since)) else name, 13.5f, ink, even = call)
            }
        }
    }
    Mic(ivi, Modifier.offset(20.dp, 648.dp))
}

@Composable
private fun Mic(ivi: Ivi, modifier: Modifier) {
    val v = ivi.m.voice
    val on = v.phase == VoicePhase.LISTENING
    val s by animateFloatAsState(if (on) 1f + v.level * .22f else 1f, tween(90), label = "mic")
    Box(modifier.size(64.dp), Alignment.Center) {
        if (on) Box(Modifier.size(60.dp).scale(s).clip(CircleShape).background(Color(0x33FFFFFF)))
        Box(Modifier.size(52.dp).clip(CircleShape).background(if (on) C.on else C.key).semantics { contentDescription = "Talk to Gem" }.tap("Talk to Gem") { v.tap() }, Alignment.Center) { Icon(if (v.micOn) "mic" else "mic-off", if (on) C.onInk else C.t, 23.dp) }
    }
}
