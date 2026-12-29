package com.gemai.ivi2.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Music
import com.gemai.ivi2.core.Setup

/** The library of "My music", beside the panel that plays it: songs, albums, artists, the liked ones, and a search. */
@Composable
fun MyMusic(ivi: Ivi, modifier: Modifier = Modifier) = Column(modifier.size(788.dp, 612.dp), Arrangement.spacedBy(14.dp)) {
    val mu = ivi.music; val m = ivi.m; val inside = mu.inside
    Row(Modifier.fillMaxWidth().height(50.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        for (p in Music.Page.entries) Pill(p.title, mu.page == p && mu.query.isBlank()) { ivi.touched(); mu.page = p; mu.inside = null; mu.query = "" }
        Row(Modifier.weight(1f).padding(start = 8.dp).height(44.dp).clip(RoundedCornerShape(22.dp)).background(C.key).padding(horizontal = 15.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icon("search", C.t2, 19.dp)
            Box(Modifier.weight(1f)) {
                if (mu.query.isEmpty()) T("Search your music", 16f, C.t3)
                BasicTextField(mu.query, { ivi.touched(); mu.query = it }, Modifier.fillMaxWidth().semantics { contentDescription = "Search your music" }, textStyle = fieldStyle(16f), singleLine = true, cursorBrush = SolidColor(C.on))
            }
            if (mu.query.isNotEmpty()) Box(Modifier.size(28.dp).tap("Clear") { mu.query = "" }, Alignment.Center) { Icon("x", C.t2, 16.dp) }
        }
        Round("x", "Close my music", 44.dp, glyph = 19.dp) { ivi.touched(); mu.open = false }
    }
    val groups = if (mu.query.isBlank() && inside == null) when (mu.page) { Music.Page.ALBUMS -> mu.albums; Music.Page.ARTISTS -> mu.artists; else -> null } else null
    if (groups != null) {
        LazyVerticalGrid(GridCells.Fixed(4), Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(groups, key = { it.name }) { g ->
                Column(Modifier.clip(RoundedCornerShape(18.dp)).background(C.panel).tap(g.name) { ivi.touched(); mu.inside = g.name }.padding(10.dp), Arrangement.spacedBy(3.dp)) {
                    Cover(m.library[g.songs.first()].local?.let(mu::art), 166.dp, 140.dp, radius = 12.dp)
                    Spacer(Modifier.height(4.dp)); T(g.name, 16f, weight = 500); T(g.sub, 14f, C.t2)
                }
            }
        }
        return@Column
    }
    val list = mu.shown
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        if (inside != null) Round("arrow-left", "All ${mu.page.title.lowercase()}", 38.dp, glyph = 18.dp) { ivi.touched(); mu.inside = null }
        T(inside ?: if (mu.query.isNotBlank()) "Found" else mu.page.title, 22f, weight = 500); T(if (list.size == 1) "1 song" else "${list.size} songs", 16f, C.t2, modifier = Modifier.weight(1f))
        if (list.isNotEmpty()) { Pill("Shuffle") { mu.shuffleShown() }; Pill("Play all", true) { mu.mode("shuffle", false); mu.play(list.first()) } }
    }
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { T(if (mu.query.isNotBlank()) "Nothing called \"${mu.query.trim()}\"" else if (mu.page == Music.Page.LIKED) "Tap the heart beside a song and it is kept here" else "No songs on this unit yet", 18f, C.t2, lines = 2) }
        return@Column
    }
    val state = rememberLazyListState()
    LaunchedEffect(mu.page, inside) { val at = list.indexOf(m.songIndex); state.scrollToItem(if (at > 4 && mu.current != null) at - 2 else 0) }
    LazyColumn(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)), state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(list, key = { m.library[it].local!!.id }) { i -> SongRow(ivi, i) }
        if (!m.localMusic.allowed() && mu.query.isBlank() && inside == null) item { Item("Your own songs", "Allow music on this unit, and the songs on it and on a USB stick are listed here too", "folder", height = 60.dp, subLines = 2) { ivi.askFor(Setup.Need.BASICS) } }
    }
}

@Composable
private fun SongRow(ivi: Ivi, i: Int) {
    val mu = ivi.music; val m = ivi.m; val t = m.library[i].local ?: return; val on = mu.current != null && m.songIndex == i
    Row(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp)).background(if (on) C.key2 else C.panel).tap("Play ${t.title}") { if (on) { ivi.touched(); m.playMusic(!m.playing) } else mu.play(i) }.padding(horizontal = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(contentAlignment = Alignment.Center) {
            Cover(mu.art(t), 46.dp, 46.dp, radius = 10.dp)
            if (on) Box(Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)), Alignment.Center) { Icon(if (m.playing) "pause" else "play", C.t, 20.dp) }
        }
        Column(Modifier.weight(1f)) { T(t.title, 17f, weight = if (on) 500 else 400); T(t.artist, 14.5f, C.t2) }
        T(t.album, 15f, C.t3, modifier = Modifier.width(170.dp))
        T(clockOf(t.durationMs / 1000f), 15f, C.t2, even = true)
        Heart(mu.liked(i), 42) { ivi.touched(); mu.like(i) }
    }
}
@Composable
fun Heart(on: Boolean, size: Int, onTap: () -> Unit) = Box(Modifier.size(size.dp).clip(CircleShape).semantics { contentDescription = if (on) "Liked" else "Like" }.tap(onClick = onTap), Alignment.Center) { Icon("heart", if (on) C.end else C.t2, (size * .5f).dp, if (on) 2.4f else 1.6f) }

/** What plays from "My music": cover, name, time, and every control a car's player has. */
@Composable
fun ColumnScope.NowMine(ivi: Ivi) {
    val mu = ivi.music; val m = ivi.m; val n = ivi.now
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Cover(n.art, 90.dp, 90.dp, radius = 16.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { T(n.title, 20f, weight = 500, lines = 2, line = 1.2f); T(n.artist, 15f, C.t2); mu.current?.album?.takeIf { it.isNotBlank() }?.let { T(it, 14f, C.t3) } }
    }
    Progress(ivi, n)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Round("skip-back", "Previous", 60.dp) { ivi.touched(); if (n.pos > 5) ivi.seek(0f) else m.skip(-1) }
        Round(if (n.playing) "pause" else "play", if (n.playing) "Pause" else "Play", 68.dp, C.on, C.onInk, 27.dp) { ivi.playPause() }
        Round("skip-forward", "Next", 60.dp) { ivi.touched(); m.skip(1) }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Small("shuffle", if (m.shuffle) "Shuffle is on" else "Shuffle", m.shuffle, Modifier.weight(1f)) { ivi.touched(); mu.mode("shuffle", !m.shuffle) }
        Small(if (m.repeatOne) "repeat-1" else "repeat", if (m.repeatOne) "Repeats this song" else if (m.repeatAll) "Repeats all" else "Repeat is off", m.repeatOne || m.repeatAll, Modifier.weight(1f)) { ivi.touched(); mu.nextRepeat() }
        Small("heart", if (mu.liked(m.songIndex)) "Liked" else "Like", mu.liked(m.songIndex), Modifier.weight(1f)) { ivi.touched(); mu.like(m.songIndex) }
    }
    m.songAt(1)?.takeIf { it != m.songIndex }?.let { i -> T("Next: ${m.library[i].title}", 15f, C.t2, modifier = Modifier.fillMaxWidth()) }
    Spacer(Modifier.weight(1f))
    Two({ Word(if (mu.open) "Hide list" else "All songs", modifier = it, height = 42.dp) { ivi.touched(); if (!ivi.visible) ivi.front(com.gemai.ivi2.core.Tab.MEDIA); mu.open = !mu.open } }, { Word("YouTube", modifier = it, height = 42.dp) { ivi.touched(); mu.open = false; ivi.type("tube") } })
    Volume(ivi)
}
@Composable private fun Small(icon: String, label: String, on: Boolean, modifier: Modifier, onTap: () -> Unit) = Key(onTap, on, modifier, 42.dp, label = label) { a, _ -> Spacer(Modifier.weight(1f)); Icon(icon, a, 20.dp); Spacer(Modifier.weight(1f)) }
