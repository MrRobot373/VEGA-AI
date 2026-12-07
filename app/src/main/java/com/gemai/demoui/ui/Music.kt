package com.gemai.demoui.ui

import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import com.gemai.demoui.R
import com.gemai.demoui.model.Cockpit
import com.gemai.demoui.model.clock

@Composable
private fun EnterUp(distance: Float, millis: Int, content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(millis, easing = EaseOut)) }
    Box(Modifier.graphicsLayer { alpha = a.value; translationY = distance * (1 - a.value) }) { content() }
}

@Composable
private fun Header(title: String, onClose: () -> Unit) {
    // The subtitle is baseline-aligned to the title, so both move by the title's baseline fix.
    var fix by remember { mutableFloatStateOf(0f) }
    val titleStyle = ts(24f)
    Row(Modifier.pos(24, 29.6).drawWithContent { translate(0f, fix) { this@drawWithContent.drawContent() } }) {
        BasicText(title, Modifier.alignByBaseline(), style = titleStyle, softWrap = false, onTextLayout = { fix = cssBaseline(titleStyle) - it.firstBaseline })
        // The JSX has a space before <small>: a tabular 24 px space (550/2048 em) plus its 14 px margin.
        Spacer(Modifier.requiredWidth((14f + 24f * 550f / 2048f).dpx))
        BasicText(LocalTrackSource.current, Modifier.alignByBaseline(), style = ts(14f, css("#959ba5")), softWrap = false)
    }
    Abs(476, 24, 40, 40, Modifier.clip(CircleShape).press(.95f, onClick = onClose)) {
        Txt("×", 0, 2, ts(30f, lineHeight = 36f, align = TextAlign.Center), w = 40)
    }
}

val LocalTrackSource = androidx.compose.runtime.staticCompositionLocalOf { "Demo playback · No audio" }

/** Cover art for the current track (index null) or a song in the library; a coloured tile when there is none. */
@Composable
fun TrackArt(m: Cockpit, index: Int?, x: Number, y: Number, w: Number, h: Number, modifier: Modifier = Modifier) {
    val t = m.track
    if (index == null && t.art != null) {
        androidx.compose.foundation.Image(t.art, null, Modifier.at(x, y, w, h).then(modifier), contentScale = ContentScale.Crop); return
    }
    val i = index ?: m.songIndex
    val s = m.library.getOrNull(i)
    if (!(index == null && t.external) && s?.local == null && i in songCovers.indices) { Img(songCovers[i], x, y, w, h, modifier, scale = ContentScale.Crop); return }
    val c = Color(if (index == null) t.color else s?.color ?: 0xFF5A6E8C)
    Box(Modifier.at(x, y, w, h).then(modifier).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(c, c.copy(alpha = .45f)))), contentAlignment = androidx.compose.ui.Alignment.Center) {
        BasicText("♪", style = ts((w.toFloat() * .38f), Color(0xCCFFFFFF), lineHeight = w.toFloat() * .45f), softWrap = false)
    }
}

/** MusicPlayer.tsx's in-sidebar drawer ("player" and "search" panels). */
@Composable
fun MusicOverlay(m: Cockpit, left: Float) {
    val panel = m.musicPanel ?: return
    if (m.musicOpen) return
    val st = LocalStage.current
    Abs(0, 0, st.w, st.stageH, Modifier.background(css("#080b1066")).tap { m.musicPanel = null })
    val song = m.track
    val shape = RoundedCornerShape(20f.dpx)
    if (panel == "search") {
        EnterUp(18f, 220) {
            Abs(left + 20, 862 + st.dy, 540, 178, Modifier.boxShadow(shape, css("#0008"), dy = 20f, blur = 70f).background(css("#22252b"), shape).tap { }) {
                Header("Search music") { m.musicPanel = null }
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                Abs(24, 90, 492, 64, Modifier.background(css("#ffffff09"), RoundedCornerShape(10f.dpx))) {
                    Txt("⌕", 14, 14, ts(30f, lineHeight = 36f, tabular = true))
                    BasicTextField(m.musicQuery, { m.musicQuery = it }, Modifier.at(42.8, 21.2, if (m.musicQuery.isEmpty()) 435.2 else 383.2, 21.6).focusRequester(focus),
                        textStyle = ts(18f), singleLine = true, cursorBrush = SolidColor(Color.White),
                        decorationBox = { inner -> Box { if (m.musicQuery.isEmpty()) BasicText("Search songs or artists", style = ts(18f, css("#ffffff8c"))); inner() } })
                    if (m.musicQuery.isNotEmpty()) Abs(438, 12, 40, 40, Modifier.clip(CircleShape).press(.95f) { m.musicQuery = "" }) {
                        Txt("×", 0, 2, ts(30f, lineHeight = 36f, align = TextAlign.Center), w = 40)
                    }
                }
            }
        }
        return
    }
    EnterUp(18f, 220) {
        Abs(left + 20, 231.6 + st.dy, 540, 808.4, Modifier.boxShadow(shape, css("#0008"), dy = 20f, blur = 70f).background(css("#22252b"), shape).tap { }) {
            androidx.compose.runtime.CompositionLocalProvider(LocalTrackSource provides song.source) { Header("Now playing") { m.musicPanel = null } }
            Abs(24, 82, 492, 334.8, Modifier.clip(RoundedCornerShape(14f.dpx))
                .background(cssRadial(1f, 0f, 0f to Color(song.color).copy(alpha = .4f), .8f to Color.Transparent))) {
                TrackArt(m, null, 151, 22, 190, 190, Modifier.boxShadow(RoundedCornerShape(8f.dpx), css("#0004"), dy = 12f, blur = 30f).clip(RoundedCornerShape(8f.dpx)))
                Equalizer(song.playing, 234, 226)
                Txt(song.title, 0, 252, ts(26f, weight = 500, align = TextAlign.Center), w = 492)
                Txt(song.artist, 0, 291.2, ts(18f, css("#bcc1c9"), align = TextAlign.Center), w = 492)
                val fav = !song.external && m.songIndex in m.favorites
                if (!song.external) Abs(429.2, 256, 50.8, 56.8, Modifier.press(.95f) { m.toggleFavorite() }) {
                    Txt(if (fav) "♥" else "♡", 0, 8, ts(34f, if (fav) css("#f19aab") else Color.White, lineHeight = 40.8f, align = TextAlign.Center, tabular = true), w = 50.8)
                }
            }
            Abs(24, 440.8, 492, 100) { NowPlayingBar(m) }
            Txt(clock(m.elapsed), 24, 450.8, ts(14f, css("#a3aab6")))
            Txt(clock(song.duration), 0, 450.8, ts(14f, css("#a3aab6"), align = TextAlign.End), w = 516)
            Txt("Up next", 24, 564.8, ts(18f))
            Txt("${m.library.size} songs", 0, 564.8, ts(15f, css("#969da8"), lineHeight = 18f, align = TextAlign.End), w = 516)
            Abs(24, 598.4, 492, 186, Modifier.clip(RoundedCornerShape(0)).verticalScroll(rememberScrollState())) {
                Box(Modifier.requiredHeight((m.library.size * 62f).dpx).requiredWidth(492f.dpx)) {
                    m.library.forEachIndexed { i, s ->
                        val cur = i == m.songIndex && !song.external
                        val dim = if (cur) css("#e5edf7") else css("#a4aab5")
                        Abs(0, i * 62, 492, 62, Modifier.clip(RoundedCornerShape(9f.dpx)).background(if (cur) css("#ffffff10") else Color.Transparent).press(.95f) { m.selectSong(i) }) {
                            Txt(if (cur && song.playing) "♫" else (i + 1).toString().padStart(2, '0'), 12, 22, ts(15f, dim, lineHeight = 18f, align = TextAlign.Center, tabular = true), w = 24)
                            Txt(s.title, 54, 9.8, ts(18f, css("#edf0f4")), w = 374.8, maxLines = 1)
                            Txt(s.artist, 54, 35.4, ts(14f, css("#a4aab5")), w = 374.8, maxLines = 1)
                            Txt((if (i in m.favorites) "♥ " else "") + clock(s.duration.toFloat()), 0, 22, ts(15f, dim, lineHeight = 18f, align = TextAlign.End), w = 480)
                        }
                    }
                }
            }
        }
    }
}

/** The NowPlaying controls inside the expanded player (no track row). */
@Composable
private fun NowPlayingBar(m: Cockpit) {
    val song = m.track
    val p = (song.elapsed / song.duration).coerceIn(0f, 1f)
    Abs(0, 0, 492, 3, Modifier.background(Tok.Divider))
    Abs(0, 0, 492 * p, 3, Modifier.background(Tok.White, RoundedCornerShape(2f.dpx)))
    Abs(0, -9, 492, 21, Modifier.seekBar(492f) { m.seekTo(it * song.duration) })
    val xs = listOf(20, 121, 222, 323, 424)
    Abs(xs[0], 30, 48, 64, Modifier.press { m.skip(-1) }) { Img(R.drawable.ctl_previous, 0, 8, 48, 48) }
    Abs(xs[1], 30, 48, 64, Modifier.press { m.playPause() }) { if (song.playing) Img(R.drawable.ctl_pause, 0, 8, 48, 48) else PlaySymbol(17f, 20f) }
    Abs(xs[2], 30, 48, 64, Modifier.press { m.skip(1) }) { Img(R.drawable.ctl_next, 0, 8, 48, 48) }
    Abs(xs[3], 30, 48, 64, Modifier.press { m.musicPanel = "search" }) { Img(R.drawable.ctl_search, 0, 8, 48, 48) }
    Abs(xs[4], 30, 48, 64, Modifier.press { m.musicPanel = null }) { Img(R.drawable.ctl_collapse, 0, 8, 48, 48) }
}

/** `.music-equalizer`: four 3 px bars bouncing 5 → 18 px. */
@Composable
private fun Equalizer(playing: Boolean, x: Number, y: Number) {
    val t = rememberInfiniteTransition(label = "eq")
    val delays = listOf(0, 400, 200, 600)
    Abs(x, y, 24, 18) {
        delays.forEachIndexed { i, d ->
            val h = if (playing) t.animateFloat(5f, 18f, InfiniteRepeatableSpec(tween(750, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse, StartOffset(d)), label = "b$i").value else 5f
            Abs(i * 7, 18 - h, 3, h, Modifier.background(css("#d9e4f2"), RoundedCornerShape(2f.dpx)))
        }
    }
}

/** DockMusicPanel.tsx inside the dock music host (580, 70, 1340×1010). */
@Composable
fun DockMusic(m: Cockpit) {
    if (!m.musicOpen) return
    val st = LocalStage.current
    Abs(580, 70, st.mapW, st.stageH - 70, Modifier.clip(RoundedCornerShape(0)).background(css("#090c1144")).tap { m.musicOpen = false }) {
        // The 1340-wide sheet stays centred in the map zone and on the bottom edge.
        Box(Modifier.pos((st.mapW - 1340f) / 2f, st.dy)) { EnterUp(44f, 220) {
            val shape = RoundedCornerShape(24f.dpx)
            val song = m.track
            Abs(32, 254.4, 1276, 731.6, Modifier.boxShadow(shape, css("#0008"), dy = 22f, blur = 65f).background(css("#1d2128"), shape).tap { }) {
                Row(Modifier.pos(36, 36)) {
                    BasicText("Music", Modifier.alignByBaseline(), style = ts(30f), softWrap = false)
                    Spacer(Modifier.requiredWidth(18f.dpx))
                    BasicText(song.source.takeUnless { it.startsWith("Demo") } ?: "Your library", Modifier.alignByBaseline(), style = ts(18f, css("#8993a1")), softWrap = false)
                }
                Abs(1196, 32, 44, 44, Modifier.clip(CircleShape).background(css("#ffffff0a")).press(.95f) { m.musicOpen = false }) {
                    Txt("×", 0, 2.8, ts(32f, align = TextAlign.Center, tabular = true), w = 44)
                }
                TrackArt(m, null, 71, 104, 330, 330, Modifier.clip(RoundedCornerShape(14f.dpx)))
                Txt(song.title, 36, 465.8, ts(26f, weight = 500, lineHeight = 32.5f), w = 355.3, maxLines = 1)
                Txt(song.artist, 36, 506.3, ts(20f, css("#9fa9b7")), w = 355.3)
                val fav = !song.external && m.songIndex in m.favorites
                if (!song.external) Abs(403.3, 478.8, 32.7, 38.4, Modifier.press(.95f) { m.toggleFavorite() }) {
                    Txt(if (fav) "♥" else "♡", 0, 0, ts(32f, if (fav) css("#f0a1ac") else Color.White, align = TextAlign.Center, tabular = true), w = 32.7)
                }
                // native range input (accent #d6e0ed)
                val p = (song.elapsed / song.duration).coerceIn(0f, 1f)
                Abs(36, 562, 400, 5, Modifier.clip(RoundedCornerShape(3f.dpx)).background(css("#ffffff2e"))) { Abs(0, 0, 400 * p, 5, Modifier.background(css("#d6e0ed"))) }
                Abs(36 + (400 - 16) * p, 556.5, 16, 16, Modifier.background(css("#d6e0ed"), CircleShape))
                Abs(36, 550, 400, 29, Modifier.seekBar(400f) { m.seekTo((it * song.duration).toInt().toFloat()) })
                Txt(clock(song.elapsed), 36, 581, ts(15f, css("#9ba5b3"), lineHeight = 18f))
                Txt(clock(song.duration), 0, 581, ts(15f, css("#9ba5b3"), lineHeight = 18f, align = TextAlign.End), w = 436)
                Abs(110, 625, 52, 52, Modifier.press { m.skip(-1) }) { Img(R.drawable.ctl_previous, 8, 8, 36, 36) }
                Abs(204, 619, 64, 64, Modifier.clip(CircleShape).background(css("#ffffff12")).press { m.playPause() }) {
                    if (song.playing) Img(R.drawable.ctl_pause, 13, 13, 38, 38) else PlaySymbol(25f, 20f)
                }
                Abs(310, 625, 52, 52, Modifier.press { m.skip(1) }) { Img(R.drawable.ctl_next, 8, 8, 36, 36) }
                Txt("Up next", 488, 104, ts(23f, weight = 500, lineHeight = 27.6f))
                Txt("${m.library.size} songs", 0, 107.6, ts(17f, css("#83909f"), lineHeight = 20.4f, align = TextAlign.End), w = 1240)
                Abs(488, 149.6, 752, 560, Modifier.clip(RoundedCornerShape(0)).verticalScroll(rememberScrollState())) { Box(Modifier.requiredHeight((m.library.size * 110f).dpx).requiredWidth(752f.dpx)) {
                m.library.forEachIndexed { i, s ->
                    val sel = i == m.songIndex && !song.external
                    Abs(0, i * 110, 752, 102, Modifier.clip(RoundedCornerShape(14f.dpx)).background(if (sel) css("#c4d6ee12") else Color.Transparent).press(.97f) { m.selectSong(i) }) {
                        TrackArt(m, i, 17, 17, 68, 68, Modifier.clip(RoundedCornerShape(8f.dpx)))
                        Txt(s.title, 103, 23.5, ts(22f, lineHeight = 28.6f), w = 570, maxLines = 1)
                        Txt(s.artist, 103, 58.1, ts(17f, css("#96a1b1"), lineHeight = 20.4f), w = 570)
                        Txt(if (sel && m.playing) "♫" else clock(s.duration.toFloat()), 691, 40.8, ts(17f, css("#a9b5c4"), lineHeight = 20.4f, align = TextAlign.End, tabular = true), w = 44)
                    }
                }
                } }
            }
        } }
    }
}
