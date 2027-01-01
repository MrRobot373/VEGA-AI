package com.gemai.ivi2.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gemai.demoui.platform.Integrations
import com.gemai.ivi2.core.From
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Maps
import com.gemai.ivi2.core.Now
import com.gemai.ivi2.core.Setup
import com.gemai.ivi2.core.Tab
import com.gemai.ivi2.core.Tube

fun clockOf(s: Float): String { val t = s.toInt().coerceAtLeast(0); return if (t >= 3600) "%d:%02d:%02d".format(t / 3600, t / 60 % 60, t % 60) else "%d:%02d".format(t / 60, t % 60) }

@Composable
fun Cover(art: ImageBitmap?, w: Dp, h: Dp, icon: String = "music", radius: Dp = 13.dp) = Box(Modifier.size(w, h).clip(RoundedCornerShape(radius)).background(Color(0xFF2B2F33)), Alignment.Center) {
    if (art != null) Image(art, null, Modifier.size(w, h), contentScale = ContentScale.Crop) else Icon(icon, C.t2, (h * .42f))
}

@Composable
fun ColumnScope.MediaPanel(ivi: Ivi) {
    val n = ivi.now; val tube = ivi.tube
    val searching = tube.state in setOf(Tube.State.SEARCHING, Tube.State.RESULTS, Tube.State.NOTHING, Tube.State.OFFLINE, Tube.State.FAILED, Tube.State.STOPPED)
    Head(if (searching) "YouTube" else n.source.ifEmpty { "Media" }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (tube.state != Tube.State.OFF) {
                if (tube.onScreen && !LocalOver.current) Round("maximize", "Larger picture", 38.dp, glyph = 18.dp) { ivi.touched(); ivi.wide = true }
                // The same video in YouTube's own app, for a unit whose built-in player shows no picture.
                if (tube.onScreen && ivi.tubeApp) Round("external-link", "Open in the YouTube app", 38.dp, glyph = 18.dp) { ivi.touched(); tube.inApp() }
                Round("x", "Close YouTube", 38.dp, glyph = 18.dp) { ivi.touched(); tube.close(); ivi.wide = false }
            }
        }
    }
    if (searching) {
        Item(tube.query, icon = "search", height = 50.dp) { ivi.type("tube") }
        when (tube.state) {
            Tube.State.SEARCHING -> Empty("Searching YouTube")
            Tube.State.OFFLINE -> Empty("No internet connection, so YouTube can't open", "Try again") { tube.search(tube.query, true) }
            Tube.State.FAILED -> Empty("This video can't be shown outside YouTube", "Search again") { ivi.type("tube") }
            Tube.State.STOPPED -> Empty("YouTube stopped working", "Try again") { tube.search(tube.query, true) }
            Tube.State.NOTHING -> Empty("Nothing came back from YouTube", "Try again") { tube.search(tube.query, true) }
            else -> Results(ivi)
        }
        return
    }
    if (tube.noPicture && tube.onScreen) T("This unit isn't showing the picture. The arrow above opens the video in the YouTube app.", 15f, C.warm, lines = 3, line = 1.3f)
    if (n.from == From.LOCAL) { NowMine(ivi); return }
    if (n.from == From.NONE) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (ivi.m.hasLocalMusic) Item("My music", ivi.m.library.size.let { if (it == 1) "1 song" else "$it songs" } + ", no internet needed", "music", height = 62.dp) { ivi.touched(); if (!ivi.visible) ivi.front(Tab.MEDIA); ivi.music.open = true }
            Item("Search YouTube", icon = "search", height = 56.dp) { ivi.type("tube") }
            Item("FM radio", if (ivi.radio.on) com.gemai.ivi2.core.Radio.text(ivi.radio.mhz) else "", "radio", height = 56.dp) { ivi.touched(); ivi.radioOpen = true }
            Chips(listOf("Bhajan", "Old Hindi songs", "News live", "Lo-fi", "Kids' rhymes")) { ivi.touched(); ivi.front(Tab.MEDIA); tube.search(it, false) }
        }
        Spacer(Modifier.weight(1f))
        Sources(ivi, own = false)
        Volume(ivi)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { T(n.title, 23f, weight = 500, lines = 2, line = 1.22f); if (n.artist.isNotBlank()) T(n.artist, 16f, C.t2) }
    Progress(ivi, n)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        Round("skip-back", "Previous") { ivi.touched(); ivi.media("previous", null, null) }
        Round(if (n.playing) "pause" else "play", if (n.playing) "Pause" else "Play", 72.dp, C.on, C.onInk, 28.dp) { ivi.playPause() }
        Round("skip-forward", "Next") { ivi.touched(); if (ivi.media("next", null, null) == false) ivi.tell("That was the last one") }
    }
    if (n.from == From.TUBE) { if (tube.results.size > 1) Results(ivi) else { Spacer(Modifier.weight(1f)); Volume(ivi) } }
    else { Spacer(Modifier.weight(1f)); Sources(ivi, compact = true); Volume(ivi) }
}

/** How far it is, and a finger's height to change it. */
@Composable
fun Progress(ivi: Ivi, n: Now) {
    val tube = ivi.tube
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val part = if (n.length > 0) (n.pos / n.length).coerceIn(0f, 1f) else 0f
        // A thin line to look at, a finger's height to touch.
        Box(Modifier.fillMaxWidth().height(24.dp).pointerInput(n.length) { detectTapGestures { ivi.touched(); if (n.length > 0) ivi.seek(it.x / size.width * n.length) } }, Alignment.CenterStart) {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x2EFFFFFF))) { Box(Modifier.fillMaxHeight().fillMaxWidth(part).background(C.on)) }
        }
        Line(clockOf(n.pos), if (n.length > 0) clockOf(n.length) else if (n.from == From.TUBE && tube.current?.length.isNullOrBlank() && n.playing) "Live" else "")
    }
}

@Composable
private fun ColumnScope.Results(ivi: Ivi) = LazyColumn(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    itemsIndexed(ivi.tube.results, key = { _, v -> v.id }) { i, v ->
        val on = i == ivi.tube.index
        Key({ ivi.touched(); if (LocalOverNow.over) ivi.front(Tab.MEDIA); ivi.tube.play(i) }, on, Modifier.fillMaxWidth(), 70.dp, pad = 8.dp) { a, b ->
            Cover(ivi.tube.covers[v.id], 88.dp, 54.dp, "youtube", 10.dp); Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) { T(v.title, 15f, a, lines = 2, line = 1.2f); T(listOf(v.length, v.by).filter { it.isNotBlank() }.joinToString("  "), 13.5f, b) }
        }
    }
}
/** Whether a tap came from the floating panel; read at the moment of the tap. */
object LocalOverNow { val over: Boolean get() = Ivi.current?.visible == false }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(words: List<String>, onTap: (String) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (w in words) Pill(w) { onTap(w) } }

/** YouTube, the unit's own songs, and the music apps that are really installed. */
@Composable
private fun Sources(ivi: Ivi, compact: Boolean = false, own: Boolean = true) {
    val m = ivi.m
    val list = buildList<Pair<String, () -> Unit>> {
        if (own) add("YouTube" to { ivi.youtube(null); if (ivi.tube.state == Tube.State.OFF) ivi.type("tube") })
        if (own) add("FM radio" to { ivi.radioOpen = true })
        if (own && m.hasLocalMusic) add("My music" to { ivi.tube.close(); if (!ivi.visible) ivi.front(Tab.MEDIA); ivi.music.open = true })
        m.appList.filter { a -> a.installed && a.pkg != null && (Integrations.MUSIC_APPS.values.any { it.second == a.pkg && a.id != "youtube" } || Regex("\\b(radio|fm|bluetooth music|bt music)\\b", RegexOption.IGNORE_CASE).containsMatchIn(a.label)) }
            .forEach { a -> add(a.label to { ivi.launchApp(a); Unit }) }
    }.take(if (compact) 2 else 4)
    for (r in list.chunked(2)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { for ((n, go) in r) Word(n, modifier = Modifier.weight(1f)) { ivi.touched(); go() } }
}

@Composable
fun Volume(ivi: Ivi) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Icon("volume-2", C.t2, 22.dp)
    Box(Modifier.weight(1f)) { Bar((ivi.m.volume / 5f + .5f).toInt(), 20, steps = false, height = 40.dp, label = "Volume") { ivi.touched(); ivi.m.setVol(it * 5) } }
}

// ====================================================================== map

@Composable
fun ColumnScope.MapPanel(ivi: Ivi) {
    val maps = ivi.maps; val t = maps.turn
    if (t != null) {
        Head(maps.goingTo?.replaceFirstChar(Char::uppercase) ?: "On the way") { if (t.stop != null) Pill("End") { ivi.touched(); maps.stop() } }
        Key({ ivi.touched(); maps.open() }, true, Modifier.fillMaxWidth(), 104.dp, 20.dp) { a, b ->
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(C.onInk), Alignment.Center) { if (t.arrow != null) Image(t.arrow, null, Modifier.size(46.dp)) else Icon("navigation", C.t, 34.dp) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { T(t.main, 25f, a, 500); if (t.road.isNotBlank()) T(t.road, 16f, b, lines = 2) }
        }
        if (t.minutes.isNotBlank()) T(t.minutes, 50f, weight = 300, line = 1f, tight = true)
        T(listOf(t.distance, t.arrival.takeIf { it.isNotBlank() }?.let { "arrive $it" }.orEmpty()).filter { it.isNotBlank() }.joinToString(", "), 17f, C.t2)
        Spacer(Modifier.weight(1f))
        Item("Somewhere else", icon = "search", height = 56.dp) { ivi.type("place") }
        if (ivi.visible) Word("Show the map", modifier = Modifier.fillMaxWidth()) { ivi.touched(); maps.open() }
        return
    }
    Head("Where to?") { if (ivi.visible && maps.installed) Pill("Show map") { ivi.touched(); maps.open() } }
    if (!maps.installed) Item("Get Google Maps", "It isn't on this unit yet", "external-link") { ivi.touched(); ivi.m.appList.firstOrNull { it.id == "maps" }?.let { ivi.m.apps.openStore(it) } }
    Item("Search for a place", icon = "search", height = 56.dp) { ivi.type("place") }
    Scroll(8) {
        fun go(b: () -> Boolean) { ivi.touched(); if (!b()) ivi.tell("No maps app on this unit yet") }
        Item("Home", maps.home.ifBlank { "Tap to save the address" }, "house", trail = if (maps.home.isBlank()) null else ({ Round("x", "Change home", 38.dp, Color.Transparent, C.t2, 18.dp) { ivi.type("home") } })) { if (maps.home.isBlank()) ivi.type("home") else go { maps.go(maps.home) } }
        Item("Office", maps.office.ifBlank { "Tap to save the address" }, "briefcase", trail = if (maps.office.isBlank()) null else ({ Round("x", "Change office", 38.dp, Color.Transparent, C.t2, 18.dp) { ivi.type("office") } })) { if (maps.office.isBlank()) ivi.type("office") else go { maps.go(maps.office) } }
        for (e in ivi.m.events.filter { it.location.isNotBlank() }.take(2)) Item(e.title, e.location, "clock") { go { maps.go(e.location) } }
        T("Nearby", 16f, C.t2, modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for ((n, q) in listOf(if (ivi.garage.electric) "Charging" to Ivi.CHARGERS else "Petrol" to "petrol pump", "Food" to "restaurants", "Parking" to "parking")) Word(n, modifier = Modifier.weight(1f)) { go { maps.nearby(q) } } }
    }
}
