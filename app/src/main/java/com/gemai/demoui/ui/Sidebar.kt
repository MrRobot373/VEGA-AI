package com.gemai.demoui.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.text.BasicText
import com.gemai.demoui.R
import com.gemai.demoui.model.Cockpit
import com.gemai.demoui.model.songs

val songCovers = listOf(R.drawable.art_album_cover, R.drawable.art_sunny_day, R.drawable.art_the_meaning_of_travel, R.drawable.art_brightest_star_in_the_night_sky, R.drawable.art_sunset_boulevard)

/** Sidebar.tsx — the B zone. [viz] is the animated width (580…1920). */
@Composable
fun Sidebar(m: Cockpit, viz: Float) {
    val moveLeft = if (viz > 580) (viz - 580) / 2 else 0f
    val progress = (viz - 580) / (1920 - 580)
    val bottomCenter = progress * ((1920 - 940) / 2f)
    val top = 60 + 149 + 26 + 630 + 15

    Abs(0, 0, viz, 1080, Modifier.clip(RoundedCornerShape(0)).background(Tok.Sidebar)) {
        VehicleModel(m, viz, progress)
        // TopInfoIcons (tireWarning = false, headlights on)
        Img(R.drawable.ctl_headlights, 512, 12, 48, 48)
        Box(Modifier.pos(moveLeft, 60)) { SpeedCard() }

        // NowPlaying / TirePressure carousel
        val slide by animateFloatAsState(-m.cardIndex * 580f, tween(600, easing = EaseOut), label = "card")
        Abs(bottomCenter, top, 580, 160, Modifier.clip(RoundedCornerShape(0))) {
            Box(Modifier.graphicsLayer { translationX = slide }) {
                Abs(20, 0, 540, 160) { NowPlaying(m) }
                Abs(600, 0, 540, 160) { TirePressure() }
            }
        }
        if (progress > 0f) {
            Abs(600 + bottomCenter, top, 340, 160, Modifier.alpha(progress)) {
                NavigateCard(onNavigate = { m.openNavigation("search") }, onHome = { m.openNavigation("home") }, onWork = { m.openNavigation("work") })
            }
        }
        for (i in 0..1) {
            Abs(276 + i * 20 + bottomCenter, 1044, 8, 24, Modifier.tap { m.cardIndex = i }) {
                val c by androidx.compose.animation.animateColorAsState(if (m.cardIndex == i) Tok.White else Tok.DotInactive, tween(300, easing = EaseOut), label = "dot")
                Abs(0, 8, 8, 8, Modifier.background(c, CircleShape))
            }
        }
        MusicOverlay(m, bottomCenter)
    }
}

@Composable
fun SpeedCard(gear: Char = 'P', speed: Int = 0, battery: Int = 100, power: Float = 0f) {
    Box(Modifier.at(0, 0, 580, 149)) {
        Txt(if (gear == 'P') "P" else "$speed", 0, -10, ts(110f, lineHeight = 120f, align = TextAlign.Center), w = 580)
        if (gear != 'P') Txt("km/h", 250, 99, ts(16f, Tok.Muted, align = TextAlign.Center), w = 80)
        listOf('P', 'R', 'N', 'D').forEachIndexed { i, g ->
            Txt("$g", 20 + i * 27, 108, ts(20f, if (g == gear) Tok.White else Tok.Muted, lineHeight = 24f), w = 27)
        }
        Txt("$battery%", 380, 108, ts(20f, Tok.Muted, lineHeight = 24f, align = TextAlign.End), w = 102)
        Abs(496, 110, 60, 20, Modifier.border(2f.dpx, Tok.Muted, RoundedCornerShape(1f.dpx)))
        Abs(498, 112, 56f * battery / 100f, 16, Modifier.background(Tok.Green))
        Abs(556, 116, 3, 8, Modifier.background(Tok.Muted))
        Abs(20, 145, 540, 2, Modifier.background(Tok.Muted))
        val p = power.coerceIn(-1f, 1f)
        Abs(20 + 540 * (0.5f + p * 0.46f) - 20.5f, 143, 41, 6, Modifier.background(Tok.Green, RoundedCornerShape(3f.dpx)))
    }
}

@Composable
fun NowPlaying(m: Cockpit, expandedPlayer: Boolean = false, onExpand: () -> Unit = { m.musicPanel = "player" }) {
    val song = songs[m.songIndex]
    val progress = (m.elapsed / song.duration).coerceIn(0f, 1f)
    Box(Modifier.at(0, 0, 540, if (expandedPlayer) 100 else 160).let { if (expandedPlayer) it else it.clip(RoundedCornerShape(10f.dpx)).background(Tok.NavTree) }) {
        val y0 = if (expandedPlayer) -79f else 0f
        if (!expandedPlayer) {
            Abs(0, 0, 540, 79, Modifier.tap(onExpand))
            Img(songCovers[m.songIndex], 0, 0, 84, 79, scale = ContentScale.Crop)
            Txt(song.title, 98, 13.5, ts(20f, lineHeight = 28f), w = 422, maxLines = 1)
            Txt(song.artist, 98, 41.5, ts(16f, lineHeight = 24f), w = 422, maxLines = 1)
        }
        Abs(0, 79 + y0, 540, 3, Modifier.background(Tok.Divider))
        Abs(0, 79 + y0, 540 * progress, 3, Modifier.background(Tok.White, RoundedCornerShape(2f.dpx)))
        Abs(0, 70 + y0, 540, 21, Modifier.seekBar(540f) { m.elapsed = it * song.duration })
        val by = if (expandedPlayer) 24f + (100 - 24 - 64) / 2f else 79 + 8.5f
        val xs = listOf(20f, 133f, 246f, 359f, 472f)
        Abs(xs[0], by, 48, 64, Modifier.press { m.skip(-1) }) { Img(R.drawable.ctl_previous, 0, 8, 48, 48) }
        Abs(xs[1], by, 48, 64, Modifier.press { m.playing = !m.playing }) {
            if (m.playing) Img(R.drawable.ctl_pause, 0, 8, 48, 48) else PlaySymbol(17f, 20f)
        }
        Abs(xs[2], by, 48, 64, Modifier.press { m.skip(1) }) { Img(R.drawable.ctl_next, 0, 8, 48, 48) }
        Abs(xs[3], by, 48, 64, Modifier.press { m.musicPanel = "search" }) { Img(R.drawable.ctl_search, 0, 8, 48, 48) }
        Abs(xs[4], by, 48, 64, Modifier.press(onClick = onExpand)) { Img(R.drawable.ctl_collapse, 0, 8, 48, 48) }
    }
}

/** `.play-symbol`: an 18×24 white triangle. */
@Composable
fun PlaySymbol(x: Float, y: Float, color: Color = Tok.White) {
    Canvas(Modifier.at(x, y, 18, 24)) {
        drawPath(Path().apply { moveTo(0f, 0f); lineTo(18f, 12f); lineTo(0f, 24f); close() }, color)
    }
}

@Composable
fun TirePressure() {
    Box(Modifier.at(0, 0, 540, 160).clip(RoundedCornerShape(10f.dpx)).background(Tok.NavTree)) {
        Txt("Tire pressure", 14, 11, ts(16f, lineHeight = 22f))
        Txt("Recommended\nFront : 42 psi\nRear : 42 psi", 14, 89, ts(13f, Tok.Secondary, lineHeight = 19f))
        Img(R.drawable.veh_tire_car, 305, 18, 58, 124)
        listOf(Triple(250, 36, 43), Triple(372, 36, 44), Triple(250, 105, 44), Triple(372, 105, 44)).forEach { (x, y, v) ->
            BasicText(buildAnnotatedString {
                append("$v ")
                withStyle(SpanStyle(color = Tok.Secondary)) { append("psi") }
            }, Modifier.pos(x, y), style = ts(16f, lineHeight = 22f), softWrap = false)
        }
    }
}

@Composable
fun NavigateCard(onNavigate: () -> Unit, onHome: () -> Unit, onWork: () -> Unit) {
    Box(Modifier.at(0, 0, 340, 160).clip(RoundedCornerShape(10f.dpx)).background(Tok.NavTree)) {
        Abs(0, 0, 340, 82, Modifier.press(pressed = 0.96f, onClick = onNavigate)) {
            NavIcon("search", 26, 28.5, 25, Tok.White, alpha = .85f)
            Txt("Navigate", 69, 29, ts(20f, lineHeight = 24f))
            Img(R.drawable.ctl_chevron_right, 296, 32, 18, 18, alpha = .85f)
        }
        Abs(18, 82, 304, 1, Modifier.background(Color(0x1FFFFFFF)))
        Abs(0, 83, 169.5, 77, Modifier.press(pressed = 0.96f, onClick = onHome)) {
            NavIcon("home", 36.4, 27.5, 22, Tok.White, alpha = .85f)
            Txt("Home", 71.4, 25.3, ts(22f, lineHeight = 26.4f))
        }
        Abs(169.5, 108.5, 1, 26, Modifier.background(Color(0x1FFFFFFF)))
        Abs(170.5, 83, 169.5, 77, Modifier.press(pressed = 0.96f, onClick = onWork)) {
            NavIcon("work", 40, 27.5, 22, Tok.White, alpha = .85f)
            Txt("Work", 75, 25.3, ts(22f, lineHeight = 26.4f))
        }
    }
}

private val carTop = intArrayOf(R.drawable.car_top_0, R.drawable.car_top_1, R.drawable.car_top_2, R.drawable.car_top_3, R.drawable.car_top_4, R.drawable.car_top_5, R.drawable.car_top_6, R.drawable.car_top_7)
private val carSide = intArrayOf(R.drawable.car_side_0, R.drawable.car_side_1, R.drawable.car_side_2, R.drawable.car_side_3, R.drawable.car_side_4, R.drawable.car_side_5, R.drawable.car_side_6, R.drawable.car_side_7)

/** The 3D vehicle (B zone). Fixed views use the prototype's own renders. */
@Composable
fun VehicleModel(m: Cockpit, viz: Float, progress: Float) {
    // One render of the prototype's own 3D scene per frunk/trunk/charge-port combination, cross-faded.
    val mask = (if (m.frunkOpen) 1 else 0) or (if (m.trunkOpen) 2 else 0) or (if (m.chargeOpen) 4 else 0)
    androidx.compose.animation.Crossfade(mask, animationSpec = androidx.compose.animation.core.tween(450), label = "cargo") { k ->
        Box(androidx.compose.ui.Modifier.fillMaxSize()) {
            if (progress < 1f) Img(carTop[k], (viz - 580) / 2, 0, 580, 1080, alpha = 1f - progress)
            if (progress > 0f) Img(carSide[k], (viz - 1920) / 2, 0, 1920, 1080, alpha = progress)
        }
    }

    val interactive = progress >= 0.9999f
    data class Callout(val label: String, val open: Boolean, val cx: Float, val cy: Float, val ex: Float, val ey: Float, val side: Float, val right: Boolean, val toggle: () -> Unit)
    val list = listOf(
        Callout(" frunk", m.frunkOpen, 470f, 441.4f, 561.8f, 529.5f, 114f, false) { m.frunkOpen = !m.frunkOpen },
        Callout(" trunk", m.trunkOpen, 470f, 745.9f, 1217.3f, 480.3f, 114f, false) { m.trunkOpen = !m.trunkOpen },
        Callout(" charge port", m.chargeOpen, 110f, 722.6f, 1311.8f, 490.3f, 48.7f, true) { m.chargeOpen = !m.chargeOpen },
    )
    val shift = (viz - 580) / 2 * 0 // callouts are in canvas space, which starts at x = 0
    for (c in list) {
        val ax = c.cx * (1 - progress) + c.ex * progress + shift
        val ay = c.cy * (1 - progress) + c.ey * progress
        val leader = 120f * progress
        val top = ay - 62 - leader
        // vertical leader with its end dot
        if (leader > 0.5f) {
            Abs(ax - 0.5f, top + 62, 1, leader, Modifier.alpha(progress).background(Brush.verticalGradient(listOf(Color(0x94E8EEF6), Color(0x2EE8EEF6)))))
            Abs(ax - 2.5f, top + 62 + leader - 3, 5, 5, Modifier.alpha(progress).background(Color(0xB3EBF0F8), CircleShape))
        }
        if (progress < 1f) {
            val sx = if (c.right) ax + 66 else ax - 66 - c.side
            val grad = if (c.right) listOf(Color(0x94E8EEF6), Color(0x40E8EEF6)) else listOf(Color(0x40E8EEF6), Color(0x94E8EEF6))
            Abs(sx, top + 31, c.side, 1, Modifier.alpha(1 - progress).background(Brush.horizontalGradient(grad)))
            Abs(if (c.right) sx + c.side - 3 else sx - 2, top + 29, 5, 5, Modifier.alpha(1 - progress).background(Color(0xB3EBF0F8), CircleShape))
        }
        Abs(ax - 66, top, 132, 62, Modifier.tap { if (progress <= 0f || interactive) c.toggle() }) {
            Txt(if (c.open) "Close" else "Open", 0, 16, ts(20f, Color(0xFFF1F2F4), lineHeight = 30f, align = TextAlign.Center).copy(shadow = Shadow(Color(0x8C000000), Offset(0f, 1f), 5f)), w = 132)
        }
    }
}
