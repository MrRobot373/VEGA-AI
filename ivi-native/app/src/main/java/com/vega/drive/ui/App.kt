package com.vega.drive.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vega.drive.map.MapCamera
import com.vega.drive.media.MediaState
import com.vega.drive.media.Synth
import com.vega.drive.state.Appearance
import com.vega.drive.state.CarState
import com.vega.drive.state.NavState
import com.vega.drive.state.Panel
import com.vega.drive.state.Simulator
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.PI

/** Everything the app holds; created once per activity. */
class Cockpit(val car: CarState = CarState(), val nav: NavState = NavState(), val media: MediaState = MediaState()) {
    val camera = MapCamera().apply { center = nav.position }
    val simulator = Simulator(car, nav, media)
}

@Composable
fun DriveApp(cockpit: Cockpit, synth: Synth?, clock: () -> LocalTime = { LocalTime.now() }, animate: Boolean = true) {
    val car = cockpit.car; val nav = cockpit.nav; val media = cockpit.media; val camera = cockpit.camera
    var now by remember { mutableStateOf(clock().withSecond(0).withNano(0)) }
    val dark = when (car.appearance) {
        Appearance.DARK -> true
        Appearance.LIGHT -> false
        Appearance.AUTO -> now.hour < 7 || now.hour >= 19
    }

    if (animate) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(1000)
                cockpit.simulator.second()
                val t = clock().withSecond(0).withNano(0); if (t != now) now = t
            }
        }
        // driving: per frame while a route is active
        LaunchedEffect(nav.navigating) {
            if (!nav.navigating) {
                camera.rotation = 0f; camera.anchorY = 0.5f
                while (car.speedKmh > 0f) { delay(16); cockpit.simulator.frame(0.016f) }
                return@LaunchedEffect
            }
            camera.follow = true; camera.zoom = 0.9f; car.panel = Panel.NONE
            var last = 0L
            while (nav.navigating) {
                withFrameNanos { t ->
                    val dt = if (last == 0L) 0.016f else ((t - last) / 1e9f).coerceIn(0f, 0.1f)
                    last = t
                    cockpit.simulator.frame(dt)
                    if (camera.follow) {
                        camera.center = nav.position
                        val target = (PI / 2).toFloat() - nav.heading
                        var d = target - camera.rotation
                        while (d > PI) d -= (2 * PI).toFloat(); while (d < -PI) d += (2 * PI).toFloat()
                        camera.rotation += d * (1 - kotlin.math.exp(-dt * 3f))
                        camera.anchorY += (0.7f - camera.anchorY) * (1 - kotlin.math.exp(-dt * 3f))
                    }
                }
            }
        }
        // follow the car when parked too (after re-centre)
        LaunchedEffect(Unit) { snapshotFlow { camera.follow to nav.position }.collect { (f, p) -> if (f && !nav.navigating) camera.center = p } }
        // synth follows the media state and the volume
        LaunchedEffect(synth) {
            if (synth == null) return@LaunchedEffect
            snapshotFlow { listOf(media.seed, media.playing, car.volume, car.muted, media.source) }.collect {
                val bpm = if (media.source == com.vega.drive.media.Source.LIBRARY) media.track.bpm else 90 + media.station * 6
                synth.set(media.seed, bpm, media.playing, if (car.muted) 0f else (car.volume / 11f).let { v -> v * v * 0.9f }, media.position)
            }
        }
        LaunchedEffect(car.toast) { if (car.toast != null) { delay(2400); car.toast = null } }
    }

    DriveTheme(dark) {
        DesignCanvas(T.c.bg) {
            var volumeShown by remember { mutableIntStateOf(0) }
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    CarPanel(car, nav, media, Modifier.width(640.dp).fillMaxHeight())
                    Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(bottomStart = 0.dp))) {
                        MapArea(car, nav, camera, now, Modifier.fillMaxSize())
                        Panels(cockpit, now)
                    }
                }
                Dock(car) { volumeShown++ }
            }
            Toast(car.toast, Modifier.align(Alignment.TopCenter).padding(top = 22.dp))
            VolumePopup(car, volumeShown, animate, Modifier.align(Alignment.BottomEnd).padding(bottom = 110.dp, end = 24.dp))
        }
    }
}

@Composable
private fun Panels(cockpit: Cockpit, now: LocalTime) {
    val car = cockpit.car
    val panel = car.panel
    // Navigation search slides in from the left and leaves the map visible.
    AnimatedVisibility(panel == Panel.NAV, enter = slideInHorizontally(tween(260)) { -it } + fadeIn(), exit = slideOutHorizontally(tween(200)) { -it } + fadeOut()) {
        Box(Modifier.fillMaxHeight().width(500.dp).padding(14.dp).shadow(20.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(T.c.panel)) {
            NavPanel(car, cockpit.nav, cockpit.camera, Modifier.fillMaxSize())
        }
    }
    var shown by remember { mutableStateOf(Panel.NONE) }
    if (panel != Panel.NONE && panel != Panel.NAV) shown = panel
    AnimatedVisibility(
        panel != Panel.NONE && panel != Panel.NAV,
        enter = slideInVertically(tween(280)) { it / 3 } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(200)) { it / 4 } + fadeOut(tween(160)),
    ) {
        Box(Modifier.fillMaxSize().padding(14.dp).shadow(24.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).background(T.c.panel)) {
            when (shown) {
                Panel.CONTROLS -> ControlsPanel(car)
                Panel.CLIMATE -> ClimatePanel(car)
                Panel.MUSIC -> MusicPanel(cockpit.media)
                Panel.PHONE -> PhonePanel(car)
                Panel.APPS -> AppsPanel(car)
                Panel.ENERGY -> EnergyPanel(car)
                Panel.CALENDAR -> CalendarPanel(car, cockpit, now)
                Panel.CAMERA -> CameraPanel(car)
                Panel.WEATHER -> WeatherPanel(car, now)
                Panel.MANUAL -> ManualPanel()
                else -> {}
            }
            CloseButton(Modifier.align(Alignment.TopEnd).padding(16.dp)) { car.panel = Panel.NONE }
        }
    }
}

@Composable
fun CloseButton(modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(48.dp).clip(CircleShape).background(T.c.cardHi).press(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Close, "Close", tint = T.c.text, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun Toast(text: String?, modifier: Modifier) {
    var last by remember { mutableStateOf("") }
    if (text != null) last = text
    AnimatedVisibility(text != null, modifier, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
        Box(Modifier.shadow(16.dp, CircleShape).clip(CircleShape).background(T.c.cardHi).padding(horizontal = 26.dp, vertical = 14.dp)) {
            Label(last, 18, FontWeight.Medium)
        }
    }
}

@Composable
private fun VolumePopup(car: CarState, trigger: Int, animate: Boolean, modifier: Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(trigger) { if (trigger > 0) { visible = true; if (animate) { delay(1800); visible = false } } }
    AnimatedVisibility(visible, modifier, enter = fadeIn(), exit = fadeOut()) {
        Card(Modifier.width(320.dp)) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(if (car.muted) "Muted" else "Volume", 16, color = T.c.dim, modifier = Modifier.width(80.dp))
                Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(T.c.line)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(if (car.muted) 0f else car.volume / 11f).background(if (car.muted) Color.Transparent else T.c.text))
                }
                Label(if (car.muted) "–" else "${car.volume}", 16, FontWeight.SemiBold, modifier = Modifier.padding(start = 14.dp))
            }
        }
    }
}
