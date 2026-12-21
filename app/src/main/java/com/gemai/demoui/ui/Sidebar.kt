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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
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

val songCovers = listOf(R.drawable.art_album_cover, R.drawable.art_sunny_day, R.drawable.art_the_meaning_of_travel, R.drawable.art_brightest_star_in_the_night_sky, R.drawable.art_sunset_boulevard)

/** Sidebar.tsx — the B zone. [viz] is the animated width (580…1920). */
@Composable
fun Sidebar(m: Cockpit, viz: Float) {
    val st = LocalStage.current
    val moveLeft = if (viz > 580) (viz - 580) / 2 else 0f
    val progress = (viz - 580) / (st.w - 580)
    val bottomCenter = progress * ((st.w - 940) / 2f)
    // The cards at the bottom stay on the bottom edge when the screen is taller.
    val top = 60 + 149 + 26 + 630 + 15 + st.dy

    Abs(0, 0, viz, st.stageH, Modifier.clip(RoundedCornerShape(0)).background(Tok.Sidebar)) {
        VehicleModel(m, viz, progress)
        // TopInfoIcons (tireWarning = false, headlights on)
        Img(R.drawable.ctl_headlights, 512, 12, 48, 48)
        Box(Modifier.pos(moveLeft, 60)) {
            val c = m.car
            Box(Modifier.at(0, 0, 580, 149).pointerInput(Unit) { detectTapGestures(onLongPress = { m.presenterOpen = true }) })
            SpeedCard(c.gear.name[0], c.speedKmh, c.energy.batteryPct.toInt(), if (c.speedKmh > 0) c.speedKmh / 200f else 0f, fuel = !m.spec.electric)
        }

        // NowPlaying / TirePressure carousel
        val slide by animateFloatAsState(-m.cardIndex * 580f, tween(600, easing = EaseOut), label = "card")
        val deck = buildList<@Composable () -> Unit> {
            add { NowPlaying(m) }
            add { TirePressure(m) }
            if (m.has("charging_card")) add { ChargingCard(m) }
            if (m.events.isNotEmpty()) add { CalendarCard(m) }
        }
        Abs(bottomCenter, top, 580, 160, Modifier.clip(RoundedCornerShape(0))) {
            Box(Modifier.graphicsLayer { translationX = slide }) {
                deck.forEachIndexed { i, card -> Abs(20 + i * 580, 0, 540, 160) { card() } }
            }
        }
        if (progress > 0f) {
            Abs(600 + bottomCenter, top, 340, 160, Modifier.alpha(progress)) {
                NavigateCard(onNavigate = { m.openNavigation("search") }, onHome = { m.openNavigation("home") }, onWork = { m.openNavigation("work") })
            }
        }
        val cards = deck.size
        if (m.cardIndex >= cards) m.cardIndex = 0
        for (i in 0 until cards) {
            Abs(276 - (cards - 2) * 10 + i * 20 + bottomCenter, 1044 + st.dy, 8, 24, Modifier.tap { m.cardIndex = i }) {
                val c by androidx.compose.animation.animateColorAsState(if (m.cardIndex == i) Tok.White else Tok.DotInactive, tween(300, easing = EaseOut), label = "dot")
                Abs(0, 8, 8, 8, Modifier.background(c, CircleShape))
            }
        }
        MusicOverlay(m, bottomCenter)
    }
}

@Composable
fun SpeedCard(gear: Char = 'P', speed: Int = 0, battery: Int = 100, power: Float = 0f, fuel: Boolean = false) {
    Box(Modifier.at(0, 0, 580, 149)) {
        Txt(if (gear == 'P') "P" else "$speed", 0, -10, ts(110f, lineHeight = 120f, align = TextAlign.Center), w = 580)
        if (gear != 'P') Txt("km/h", 250, 99, ts(16f, Tok.Muted, align = TextAlign.Center), w = 80)
        listOf('P', 'R', 'N', 'D').forEachIndexed { i, g ->
            Txt("$g", 20 + i * 27, 108, ts(20f, if (g == gear) Tok.White else Tok.Muted, lineHeight = 24f), w = 27)
        }
        Txt("$battery%", 380, 108, ts(20f, Tok.Muted, lineHeight = 24f, align = TextAlign.End), w = 102)
        if (fuel) {
            // Fuel pump and a slim gauge in place of the battery.
            androidx.compose.foundation.Canvas(Modifier.at(492, 106, 24, 26)) {
                val k = size.width / 24f
                val st = androidx.compose.ui.graphics.drawscope.Stroke(1.8f * k)
                drawRoundRect(Tok.Muted, Offset(2f * k, 2f * k), androidx.compose.ui.geometry.Size(12f * k, 21f * k), androidx.compose.ui.geometry.CornerRadius(2f * k), style = st)
                drawRect(Tok.Muted, Offset(5f * k, 5.5f * k), androidx.compose.ui.geometry.Size(6f * k, 5f * k))
                val hose = androidx.compose.ui.graphics.Path().apply {
                    moveTo(14f * k, 9f * k); lineTo(18f * k, 9f * k); lineTo(19.5f * k, 11f * k); lineTo(19.5f * k, 19f * k)
                    quadraticBezierTo(19.5f * k, 21f * k, 21f * k, 21f * k); quadraticBezierTo(22.5f * k, 21f * k, 22.5f * k, 19f * k); lineTo(22.5f * k, 7f * k); lineTo(19.5f * k, 4f * k)
                }
                drawPath(hose, Tok.Muted, style = st)
            }
            Abs(522, 117, 38, 6, Modifier.clip(RoundedCornerShape(3f.dpx)).background(Tok.Muted.copy(alpha = .35f)))
            Abs(522, 117, 38f * battery / 100f, 6, Modifier.clip(RoundedCornerShape(3f.dpx)).background(if (battery <= 15) css("#f0a040") else Tok.White))
        } else {
            Abs(496, 110, 60, 20, Modifier.border(2f.dpx, Tok.Muted, RoundedCornerShape(1f.dpx)))
            Abs(498, 112, 56f * battery / 100f, 16, Modifier.background(Tok.Green))
            Abs(556, 116, 3, 8, Modifier.background(Tok.Muted))
        }
        Abs(20, 145, 540, 2, Modifier.background(Tok.Muted))
        val p = power.coerceIn(-1f, 1f)
        Abs(20 + 540 * (0.5f + p * 0.46f) - 20.5f, 143, 41, 6, Modifier.background(Tok.Green, RoundedCornerShape(3f.dpx)))
    }
}

@Composable
fun NowPlaying(m: Cockpit, expandedPlayer: Boolean = false, onExpand: () -> Unit = { m.musicPanel = "player" }) {
    val song = m.track
    val progress = (song.elapsed / song.duration).coerceIn(0f, 1f)
    Box(Modifier.at(0, 0, 540, if (expandedPlayer) 100 else 160).let { if (expandedPlayer) it else it.clip(RoundedCornerShape(10f.dpx)).background(Tok.NavTree) }) {
        val y0 = if (expandedPlayer) -79f else 0f
        if (!expandedPlayer) {
            Abs(0, 0, 540, 79, Modifier.tap(onExpand))
            TrackArt(m, null, 0, 0, 84, 79)
            Txt(song.title, 98, 13.5, ts(20f, lineHeight = 28f), w = 422, maxLines = 1)
            Txt(song.artist, 98, 41.5, ts(16f, lineHeight = 24f), w = 422, maxLines = 1)
        }
        Abs(0, 79 + y0, 540, 3, Modifier.background(Tok.Divider))
        Abs(0, 79 + y0, 540 * progress, 3, Modifier.background(Tok.White, RoundedCornerShape(2f.dpx)))
        Abs(0, 70 + y0, 540, 21, Modifier.seekBar(540f) { m.seekTo(it * song.duration) })
        val by = if (expandedPlayer) 24f + (100 - 24 - 64) / 2f else 79 + 8.5f
        val xs = listOf(20f, 133f, 246f, 359f, 472f)
        Abs(xs[0], by, 48, 64, Modifier.press { m.skip(-1) }) { Img(R.drawable.ctl_previous, 0, 8, 48, 48) }
        Abs(xs[1], by, 48, 64, Modifier.press { m.playPause() }) {
            if (song.playing) Img(R.drawable.ctl_pause, 0, 8, 48, 48) else PlaySymbol(17f, 20f)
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
fun TirePressure(m: Cockpit) {
    Box(Modifier.at(0, 0, 540, 160).clip(RoundedCornerShape(10f.dpx)).background(Tok.NavTree)) {
        Txt("Tire pressure", 14, 11, ts(16f, lineHeight = 22f))
        Txt("Recommended\nFront : 42 psi\nRear : 42 psi", 14, 89, ts(13f, Tok.Secondary, lineHeight = 19f))
        Img(R.drawable.veh_tire_car, 305, 18, 58, 124)
        val t = m.car.tyres
        fun psi(bar: Float) = kotlin.math.round(bar * 14.5038f).toInt()
        listOf(Triple(250, 36, psi(t.fl)), Triple(372, 36, psi(t.fr)), Triple(250, 105, psi(t.rl)), Triple(372, 105, psi(t.rr))).forEach { (x, y, v) ->
            BasicText(buildAnnotatedString {
                append("$v ")
                withStyle(SpanStyle(color = Tok.Secondary)) { append("psi") }
            }, Modifier.pos(x, y), style = ts(16f, lineHeight = 22f), softWrap = false)
        }
    }
}

/** The next entries from the tablet's calendar; tapping one with a place hands it to the maps app. */
@Composable
fun CalendarCard(m: Cockpit) {
    val fmt = remember { java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()) }
    fun day(t: Long): String {
        val c = java.util.Calendar.getInstance(); val today = c.get(java.util.Calendar.DAY_OF_YEAR)
        c.timeInMillis = t
        return when (c.get(java.util.Calendar.DAY_OF_YEAR) - today) { 0 -> "Today"; 1 -> "Tomorrow"; else -> java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(java.util.Date(t)) }
    }
    Box(Modifier.at(0, 0, 540, 160).clip(RoundedCornerShape(10f.dpx)).background(Tok.NavTree)) {
        Txt("Calendar", 14, 11, ts(16f, lineHeight = 22f))
        m.events.take(2).forEachIndexed { i, e ->
            val y = 44 + i * 56
            Abs(14, y, 512, 50, Modifier.press(pressed = .97f) { if (e.location.isNotBlank()) m.openInMaps(e.location) }) {
                Abs(0, 4, 4, 42, Modifier.background(if (i == 0) Tok.SwitchOn else Tok.Secondary, RoundedCornerShape(2f.dpx)))
                Txt(e.title, 16, 2, ts(17f, lineHeight = 22f), w = 330, maxLines = 1)
                Txt(day(e.begin) + " · " + fmt.format(java.util.Date(e.begin)) + if (e.location.isNotBlank()) " · " + e.location else "", 16, 26, ts(13f, Tok.Secondary, lineHeight = 19f), w = 480, maxLines = 1)
                if (e.location.isNotBlank()) Txt("Go ›", 420, 2, ts(15f, css("#7fb0ff"), lineHeight = 22f, align = androidx.compose.ui.text.style.TextAlign.End), w = 90)
            }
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

private val carTop = intArrayOf(R.drawable.car_top_0, R.drawable.car_top_1, R.drawable.car_top_2, R.drawable.car_top_3, R.drawable.car_top_4, R.drawable.car_top_5, R.drawable.car_top_6, R.drawable.car_top_7, R.drawable.car_top_8, R.drawable.car_top_9, R.drawable.car_top_10, R.drawable.car_top_11, R.drawable.car_top_12, R.drawable.car_top_13, R.drawable.car_top_14, R.drawable.car_top_15, R.drawable.car_top_16, R.drawable.car_top_17, R.drawable.car_top_18, R.drawable.car_top_19, R.drawable.car_top_20, R.drawable.car_top_21, R.drawable.car_top_22, R.drawable.car_top_23, R.drawable.car_top_24, R.drawable.car_top_25, R.drawable.car_top_26, R.drawable.car_top_27, R.drawable.car_top_28, R.drawable.car_top_29, R.drawable.car_top_30, R.drawable.car_top_31)
private val carSide = intArrayOf(R.drawable.car_side_0, R.drawable.car_side_1, R.drawable.car_side_2, R.drawable.car_side_3, R.drawable.car_side_4, R.drawable.car_side_5, R.drawable.car_side_6, R.drawable.car_side_7, R.drawable.car_side_8, R.drawable.car_side_9, R.drawable.car_side_10, R.drawable.car_side_11, R.drawable.car_side_12, R.drawable.car_side_13, R.drawable.car_side_14, R.drawable.car_side_15, R.drawable.car_side_16, R.drawable.car_side_17, R.drawable.car_side_18, R.drawable.car_side_19, R.drawable.car_side_20, R.drawable.car_side_21, R.drawable.car_side_22, R.drawable.car_side_23, R.drawable.car_side_24, R.drawable.car_side_25, R.drawable.car_side_26, R.drawable.car_side_27, R.drawable.car_side_28, R.drawable.car_side_29, R.drawable.car_side_30, R.drawable.car_side_31)

/** [mask][callout*6 + (compact left, top, side leader, expanded left, top, leader)] measured from the prototype scene. */
internal val calloutTable = arrayOf(
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 583.8f, 114.0f, 997.7f, 396.4f, 104.4f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 37.6f, 1043.6f, 471.4f, 120.0f, 110.0f, 505.0f, 38.7f, 958.6f, 489.4f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 745.9f, 114.0f, 1217.3f, 480.3f, 120.0f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 441.4f, 114.0f, 561.8f, 529.5f, 120.0f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
    floatArrayOf(470.0f, 440.8f, 114.0f, 638.7f, 343.2f, 51.2f, 470.0f, 715.8f, 114.0f, 1195.1f, 356.7f, 64.7f, 110.0f, 722.6f, 48.7f, 1311.8f, 490.3f, 120.0f, 110.0f, 580.0f, 10.6f, 1086.3f, 468.6f, 120.0f, 110.0f, 505.0f, 32.9f, 960.0f, 489.1f, 120.0f, 470.0f, 651.3f, 114.0f, 1108.7f, 394.0f, 102.0f),
)

private val calloutLabels = arrayOf("Close" to "Open", "Close" to "Open", "Close" to "Open", "Close" to "Open", "Lock" to "Unlock", "Close" to "Open")

/**
 * The 3D vehicle (B zone). The live car ([LiveCar]) is the prototype's studio scene rendered in real time: drag to
 * turn it, tap a door, lid or the roof to open it, each with its own label. Until it is ready (or where it can't run)
 * the stills stand in: one render of the same scene per frunk / trunk / charge port / doors / sunroof state.
 */
@Composable
fun VehicleModel(m: Cockpit, viz: Float, progress: Float) {
    val appCtx = androidx.compose.ui.platform.LocalContext.current
    val liveOk = remember { LiveCar.available(appCtx) }
    var ready by remember { mutableStateOf(false) }
    // Label positions change every frame the car moves; only the labels read them, so only they relayout.
    val anchors = remember { mutableStateOf(emptyMap<String, LiveCar.Anchor>()) }
    val rotating = remember { mutableStateOf(false) }
    var car by remember { mutableStateOf<LiveCar?>(null) }
    if (liveOk) LiveVehicle(m, viz, progress, { ready = it }, { anchors.value = it }, { rotating.value = it }) { car = it }
    val stills by animateFloatAsState(if (ready) 0f else 1f, tween(450), label = "stills")
    if (stills > 0f) Box(Modifier.fillMaxSize().alpha(stills)) { StillVehicle(m, viz, progress, labels = !ready) }
    ExteriorFx(m, viz, progress)
    if (ready) LiveCalloutsLayer(m, viz, progress, anchors, rotating, car)
}

/** The labels hide while a finger turns the car and come back where the parts end up. */
@Composable
private fun LiveCalloutsLayer(m: Cockpit, viz: Float, progress: Float, anchors: androidx.compose.runtime.State<Map<String, LiveCar.Anchor>>, rotating: androidx.compose.runtime.State<Boolean>, car: LiveCar?) {
    val shown by animateFloatAsState(if (rotating.value) 0f else 1f, tween(if (rotating.value) 120 else 260), label = "labels")
    if (shown <= 0.01f) return
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown }) { LiveCallouts(m, viz, progress, anchors.value, car) }
}

@Composable
private fun StillVehicle(m: Cockpit, viz: Float, progress: Float, labels: Boolean) {
    val art = VehicleArtSet.of(m.vehicleId)
    val mask = ((if (m.frunkOpen) 1 else 0) or (if (m.trunkOpen) 2 else 0) or (if (m.chargeOpen) 4 else 0) or
        (if (m.doorsOpen) 8 else 0) or (if (m.sunroofOpen) 16 else 0)) and (art?.parts ?: 31)
    val tops = art?.top ?: carTop
    val sides = art?.side ?: carSide
    val table = art?.callouts ?: calloutTable
    // The car renders are 1080 high; on a taller screen they stay centred in the extra height.
    val lift = LocalStage.current.dy / 2f
    androidx.compose.animation.Crossfade(m.vehicleId to mask, animationSpec = tween(450), label = "cargo") { (_, k) ->
        Box(Modifier.fillMaxSize()) {
            if (progress < 1f) Img(tops[k], (viz - 580) / 2, lift, 580, 1080, alpha = 1f - progress)
            if (progress > 0f) Img(sides[k], (viz - 1920) / 2, lift, 1920, 1080, alpha = progress)
        }
    }
    LockFlash(m, viz, progress, art)
    if (!labels) return

    val interactive = progress >= 0.9999f
    val open = booleanArrayOf(m.frunkOpen, m.trunkOpen, m.chargeOpen, m.doorsOpen, !m.locked, m.sunroofOpen)
    val toggles: List<() -> Unit> = listOf(
        { m.frunkOpen = !m.frunkOpen }, { m.trunkOpen = !m.trunkOpen }, { m.chargeOpen = !m.chargeOpen },
        { m.toggleDoors() }, { m.toggleLock() }, { m.sunroofOpen = !m.sunroofOpen },
    )
    val shown = booleanArrayOf(m.has("frunk"), m.has("trunk"), m.has("charge_port"), true, true, m.has("sunroof"))
    for (i in 0..5) {
        if (!shown[i]) continue
        val pos = table[mask]
        CargoCallout(
            if (open[i]) calloutLabels[i].first else calloutLabels[i].second,
            pos.copyOfRange(i * 6, i * 6 + 6), progress, right = i == 2 || i == 3 || i == 4,
        ) { if (progress <= 0f || interactive) toggles[i]() }
    }
}

private val doorOf = mapOf(
    "door_fl" to com.gemai.gemcar.WindowPos.FRONT_LEFT, "door_fr" to com.gemai.gemcar.WindowPos.FRONT_RIGHT,
    "door_rl" to com.gemai.gemcar.WindowPos.REAR_LEFT, "door_rr" to com.gemai.gemcar.WindowPos.REAR_RIGHT,
)

/** Opens or closes a live-car part by its animation name. */
private fun togglePart(m: Cockpit, part: String) {
    when (part) {
        "hood" -> m.frunkOpen = !m.frunkOpen
        "trunk" -> m.trunkOpen = !m.trunkOpen
        "charge" -> m.chargeOpen = !m.chargeOpen
        "sunroof" -> m.sunroofOpen = !m.sunroofOpen
        else -> doorOf[part]?.let { m.toggleDoor(it) }
    }
}

/** The Filament view, a full stage wide and centred on the sidebar like the prototype's canvas. */
@Composable
private fun LiveVehicle(m: Cockpit, viz: Float, progress: Float, onReady: (Boolean) -> Unit, onAnchors: (Map<String, LiveCar.Anchor>) -> Unit, onRotating: (Boolean) -> Unit, onCar: (LiveCar?) -> Unit) {
    val st = LocalStage.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val car = remember { try { LiveCar(ctx) } catch (t: Throwable) { android.util.Log.w(LiveCar.TAG, "3D failed", t); null } }
    androidx.compose.runtime.DisposableEffect(car) { onCar(car); onDispose { onCar(null); car?.destroy() } }
    if (car == null) return
    val readyNow = androidx.compose.runtime.rememberUpdatedState(onReady)
    val anchorsNow = androidx.compose.runtime.rememberUpdatedState(onAnchors)
    androidx.compose.runtime.SideEffect {
        car.onReady = { readyNow.value(it) }
        car.onAnchors = { anchorsNow.value(it) }
        car.stageW = st.w; car.stageH = st.stageH; car.lift = st.dy / 2f
        car.progress = progress
        car.setTargets(mapOf(
            "hood" to m.frunkOpen, "trunk" to m.trunkOpen, "charge" to m.chargeOpen, "sunroof" to m.sunroofOpen,
        ) + doorOf.mapValues { (_, d) -> m.doorOpen(d) })
    }
    LaunchedEffect(m.vehicleId) { onReady(false); car.load(m.vehicleId) }
    val firstPulse = remember { m.lockPulse }
    LaunchedEffect(m.lockPulse) { if (m.lockPulse != firstPulse) car.flash() }
    val p by androidx.compose.runtime.rememberUpdatedState(progress)
    val rotatingNow = androidx.compose.runtime.rememberUpdatedState(onRotating)
    Abs((viz - st.w) / 2f, 0, st.w, st.stageH, Modifier.pointerInput(car) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (p < 0.9999f) return@awaitEachGesture
            val slop = 6f * density
            var moved = false
            var last = down.position
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed) break
                if (!moved && (ch.position - down.position).getDistance() > slop) { moved = true; rotatingNow.value(true) }
                if (moved) {
                    car.dragBy((ch.position.x - last.x) / size.width, (ch.position.y - last.y) / size.height)
                    ch.consume()
                }
                last = ch.position
            }
            if (moved) { car.dragEnd(); rotatingNow.value(false) } else car.pick(down.position.x, down.position.y) { togglePart(m, it) }
        }
    }) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { c -> android.view.TextureView(c).also { car.attach(it) } },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** The live car's labels: each rides its part's anchor; doors get one each in the open view. */
@Composable
private fun LiveCallouts(m: Cockpit, viz: Float, progress: Float, anchors: Map<String, LiveCar.Anchor>, car: LiveCar?) {
    val st = LocalStage.current
    val dx = (viz - st.w) / 2f
    val interactive = progress >= 0.9999f
    fun can(i: () -> Unit): () -> Unit = { if (progress <= 0f || interactive) i() }
    class L(val a: LiveCar.Anchor, val text: String, val compactX: Float?, val alpha: Float, val toggle: () -> Unit) { var y = a.y; var extra = 0f }
    val ls = mutableListOf<L>()
    fun label(part: String, text: String, compactX: Float?, alpha: Float, toggle: () -> Unit) {
        val a = anchors[part] ?: return
        val fade = if (compactX == null) alpha * a.facing else alpha
        if (fade > 0.01f) ls += L(a, text, compactX, fade, toggle)
    }
    fun oc(open: Boolean) = if (open) "Close" else "Open"
    if (m.has("frunk")) label("hood", oc(m.frunkOpen), 470f, 1f) { m.frunkOpen = !m.frunkOpen }
    if (m.has("trunk")) label("trunk", oc(m.trunkOpen), 470f, 1f) { m.trunkOpen = !m.trunkOpen }
    if (m.has("charge_port")) label("charge", oc(m.chargeOpen), 110f, 1f) { m.chargeOpen = !m.chargeOpen }
    if (m.has("sunroof") && car?.has("sunroof") == true) label("sunroof", oc(m.sunroofOpen), 470f, 1f) { m.sunroofOpen = !m.sunroofOpen }
    // Compact: one label for all doors. Open view: one per door, on the side that faces the camera.
    if (progress < 1f) label("door_fl", oc(m.doorsOpen), 110f, 1f - progress) { m.toggleDoors() }
    if (progress > 0f) for ((part, d) in doorOf) label(part, oc(m.doorOpen(d)), null, progress) { m.toggleDoor(d) }
    // The lock sits beside the car in the compact view; the open view keeps the lid and door labels clear of it
    // (the status bar's lock icon stays).
    if (progress < 1f) label("lock", if (m.locked) "Unlock" else "Lock", 110f, 1f - progress) { m.toggleLock() }
    // Beside the car (compact view) labels in one column keep a readable gap; the gap eases out as the view opens.
    for (col in ls.filter { it.compactX != null }.groupBy { it.compactX }.values) {
        var last = Float.NEGATIVE_INFINITY
        for (l in col.sortedBy { it.a.y }) { val y = kotlin.math.max(l.a.y, last + 64f); l.y = l.a.y + (y - l.a.y) * (1 - progress); last = y }
    }
    // In the open view a label that would cover another one rises on a longer leader.
    val placed = mutableListOf<Pair<Float, Float>>() // label centre x, label top
    for (l in ls.sortedBy { it.a.y - it.a.line }) {
        fun top() = l.a.y - (l.a.line + l.extra) - 62
        while (placed.any { (x, t) -> kotlin.math.abs(x - l.a.x) < 110 && kotlin.math.abs(t - top()) < 36 } && l.extra < 76) l.extra += 38
        placed += l.a.x to top()
    }
    for (l in ls) LiveCallout(l.text, l.a.x + dx, l.y, l.a.line + l.extra * progress, l.compactX ?: (l.a.x + dx), progress, l.alpha, can(l.toggle))
}

/** The prototype's `.vehicle-cargo-callout`: a label over a vertical leader (open view) or a side leader (compact). */
@Composable
private fun LiveCallout(label: String, x: Float, y: Float, line: Float, compactX: Float, progress: Float, alpha: Float, toggle: () -> Unit) {
    val left = compactX * (1 - progress) + x * progress
    val bottom = y + 31 * (1 - progress)
    val leader = line * progress
    val top = bottom - leader - 62
    if (leader > 0.5f) {
        Abs(left - 0.5f, top + 62, 1, leader, Modifier.alpha(alpha * progress).background(Brush.verticalGradient(listOf(Color(0x94E8EEF6), Color(0x2EE8EEF6)))))
        Abs(left - 2.5f, top + 62 + leader - 3, 5, 5, Modifier.alpha(alpha * progress).background(Color(0xB3EBF0F8), CircleShape))
    }
    val side = kotlin.math.max(0f, kotlin.math.abs(compactX - x) * (1 - progress) - 66)
    if (progress < 1f && side > 0.5f) {
        val right = x > compactX
        val sx = if (right) left + 66 else left - 66 - side
        val grad = if (right) listOf(Color(0x94E8EEF6), Color(0x40E8EEF6)) else listOf(Color(0x40E8EEF6), Color(0x94E8EEF6))
        Abs(sx, top + 31, side, 1, Modifier.alpha(alpha * (1 - progress)).background(Brush.horizontalGradient(grad)))
        Abs(if (right) sx + side - 3 else sx - 2, top + 29, 5, 5, Modifier.alpha(alpha * (1 - progress)).background(Color(0xB3EBF0F8), CircleShape))
    }
    Abs(left - 66, top, 132, 62, Modifier.alpha(alpha).tap(toggle)) {
        Txt(label, 0, 16, ts(20f, Color(0xFFF1F2F4), lineHeight = 30f, align = TextAlign.Center).copy(shadow = Shadow(Color(0x8C000000), Offset(0f, 1f), 5f)), w = 132)
    }
}

@Composable
private fun CargoCallout(label: String, p: FloatArray, progress: Float, right: Boolean, toggle: () -> Unit) {
    val spec = tween<Float>(500)
    val cl by animateFloatAsState(p[0], spec, label = "cl"); val ct by animateFloatAsState(p[1], spec, label = "ct")
    val cs by animateFloatAsState(p[2], spec, label = "cs"); val el by animateFloatAsState(p[3], spec, label = "el")
    val et by animateFloatAsState(p[4], spec, label = "et"); val eld by animateFloatAsState(p[5], spec, label = "eld")
    val ax = cl * (1 - progress) + el * progress
    val ay = ct * (1 - progress) + et * progress
    val leader = eld * progress
    val top = ay - 62 - leader + LocalStage.current.dy / 2f
    // vertical leader with its end dot
    if (leader > 0.5f) {
        Abs(ax - 0.5f, top + 62, 1, leader, Modifier.alpha(progress).background(Brush.verticalGradient(listOf(Color(0x94E8EEF6), Color(0x2EE8EEF6)))))
        Abs(ax - 2.5f, top + 62 + leader - 3, 5, 5, Modifier.alpha(progress).background(Color(0xB3EBF0F8), CircleShape))
    }
    if (progress < 1f) {
        val sx = if (right) ax + 66 else ax - 66 - cs
        val grad = if (right) listOf(Color(0x94E8EEF6), Color(0x40E8EEF6)) else listOf(Color(0x40E8EEF6), Color(0x94E8EEF6))
        Abs(sx, top + 31, cs, 1, Modifier.alpha(1 - progress).background(Brush.horizontalGradient(grad)))
        Abs(if (right) sx + cs - 3 else sx - 2, top + 29, 5, 5, Modifier.alpha(1 - progress).background(Color(0xB3EBF0F8), CircleShape))
    }
    Abs(ax - 66, top, 132, 62, Modifier.tap(toggle)) {
        Txt(label, 0, 16, ts(20f, Color(0xFFF1F2F4), lineHeight = 30f, align = TextAlign.Center).copy(shadow = Shadow(Color(0x8C000000), Offset(0f, 1f), 5f)), w = 132)
    }
}

/** Lock / unlock cue: the head and tail lights blink twice (additive overlay of the prototype's lit lamps). */
@Composable
private fun LockFlash(m: Cockpit, viz: Float, progress: Float, art: CarArt?) {
    val amount = remember { androidx.compose.animation.core.Animatable(0f) }
    val first = remember { m.lockPulse }
    LaunchedEffect(m.lockPulse) {
        if (m.lockPulse == first) return@LaunchedEffect
        repeat(2) { amount.animateTo(1f, tween(120)); amount.animateTo(0f, tween(180)) }
    }
    val a = amount.value
    if (a <= 0f) return
    val top = ImageBitmap.imageResource(art?.topFlash ?: R.drawable.car_top_flash)
    val side = ImageBitmap.imageResource(art?.sideFlash ?: R.drawable.car_side_flash)
    @Composable fun overlay(img: ImageBitmap, x: Float, w: Int, alpha: Float) {
        Abs(x, LocalStage.current.dy / 2f, w, 1080) {
            Canvas(Modifier.fillMaxSize()) {
                drawImage(img, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()), alpha = alpha, blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
            }
        }
    }
    if (progress < 1f) overlay(top, (viz - 580) / 2, 580, a * (1f - progress))
    if (progress > 0f) overlay(side, (viz - 1920) / 2, 1920, a * progress)
}
