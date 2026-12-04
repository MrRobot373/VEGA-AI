package com.vega.drive.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.vega.drive.R
import com.vega.drive.media.MediaState
import com.vega.drive.state.CarState
import com.vega.drive.state.Gear
import com.vega.drive.state.Headlights
import com.vega.drive.state.NavState
import com.vega.drive.state.Panel
import com.vega.drive.three.Model3D
import com.vega.drive.three.Models
import com.vega.drive.three.Poses
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

private enum class Focus { HOME, FRUNK, TRUNK, PORT }

/** Left side of the cockpit: drive state, the 3D car with its openable parts, quick actions and the media card. */
@Composable
fun CarPanel(car: CarState, nav: NavState, media: MediaState, modifier: Modifier = Modifier) {
    var focus by remember { mutableStateOf(Focus.HOME) }
    LaunchedEffect(focus, car.frunkOpen, car.trunkOpen, car.portOpen) {
        if (focus != Focus.HOME) { delay(9000); focus = Focus.HOME }
    }
    val driving = car.speedKmh > 0.5f || nav.navigating
    val pose = when {
        driving -> Poses.carDrive
        focus == Focus.FRUNK -> Poses.carFrunk
        focus == Focus.TRUNK -> Poses.carTrunk
        focus == Focus.PORT -> Poses.carPort
        else -> Poses.carHome
    }
    Column(modifier.background(T.c.panel).padding(horizontal = 28.dp, vertical = 20.dp)) {
        DriveHeader(car)
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            var anchors by remember { mutableStateOf<Map<String, Offset>>(emptyMap()) }
            var size by remember { mutableStateOf(IntSize.Zero) }
            Model3D(
                model = Models.car, pose = pose, fallback = R.drawable.fallback_car,
                modifier = Modifier.fillMaxSize().onSizeChanged { size = it },
                values = mapOf("frunk" to car.frunkOpen.f, "trunk" to car.trunkOpen.f, "port" to car.portOpen.f),
                glows = mapOf("port" to if (car.charging) 1f else if (car.portOpen) 0.4f else 0f),
                paint = floatArrayOf(car.paint.r, car.paint.g, car.paint.b),
                spin = -(car.speedKmh / 3.6f) * nav.demoSpeedup / 0.345f,
                onAnchors = { anchors = it },
            )
            // Part buttons follow the car: projected from the 3D view, or from the still image's camera when 3D is off.
            val pts = anchors.ifEmpty { if (size.width > 0) fallbackAnchors(size) else emptyMap() }
            if (!driving) {
                PartButton("Front trunk", car.frunkOpen, pts["a_frunk"]) { car.toggleFrunk(); focus = Focus.FRUNK }
                PartButton("Trunk", car.trunkOpen, pts["a_trunk"]) { car.toggleTrunk(); focus = Focus.TRUNK }
                PortButton(car, pts["a_port"]) { car.togglePort(); focus = Focus.PORT }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (car.charging || (car.portOpen && !driving)) { ChargeBadge(car, Modifier); Spacer(Modifier.height(14.dp)) }
                QuickRow(car)
            }
        }
        Spacer(Modifier.height(16.dp))
        MiniPlayer(media) { car.open(Panel.MUSIC) }
    }
}

private val Boolean.f get() = if (this) 1f else 0f

@Composable
private fun DriveHeader(car: CarState) {
    Row(Modifier.fillMaxWidth().height(72.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (g in Gear.entries) Label(g.name, 22, if (g == car.gear) FontWeight.SemiBold else FontWeight.Normal, if (g == car.gear) T.c.text else T.c.faint)
        }
        Spacer(Modifier.weight(1f))
        if (car.speedKmh > 0.5f || car.gear == Gear.D) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Label("${car.speedKmh.roundToInt()}", 46, FontWeight.Light)
                Label("km/h", 13, color = T.c.dim)
            }
            Spacer(Modifier.weight(1f))
        }
        Battery(car)
    }
}

@Composable
fun Battery(car: CarState) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp, 20.dp).clip(RoundedCornerShape(5.dp)).background(T.c.line).padding(2.dp)) {
            val color = when { car.charging -> T.c.green; car.battery < 20 -> T.c.red; else -> T.c.text }
            Box(Modifier.fillMaxSize(car.battery / 100f).height(16.dp).clip(RoundedCornerShape(3.dp)).background(color).align(Alignment.CenterStart))
        }
        Box(Modifier.size(3.dp, 8.dp).background(T.c.line))
        Spacer(Modifier.width(10.dp))
        if (car.charging) Icon(Icons.Rounded.Bolt, null, tint = T.c.green, modifier = Modifier.size(20.dp))
        Label("${car.rangeKm} km", 20, FontWeight.Medium)
    }
}

@Composable
private fun PartButton(title: String, open: Boolean, at: Offset?, onClick: () -> Unit) {
    if (at == null) return
    val d = LocalDensity.current
    Column(
        Modifier.offset(with(d) { at.x.toDp() } - 62.dp, with(d) { at.y.toDp() } - 30.dp).width(124.dp)
            .clip(RoundedCornerShape(14.dp)).background(T.c.card.copy(alpha = 0.86f)).press(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Label(title, 14, color = T.c.dim)
        Label(if (open) "Close" else "Open", 18, FontWeight.SemiBold, if (open) T.c.accent else T.c.text)
    }
}

@Composable
private fun PortButton(car: CarState, at: Offset?, onClick: () -> Unit) {
    if (at == null) return
    val d = LocalDensity.current
    Box(
        Modifier.offset(with(d) { at.x.toDp() } - 22.dp, with(d) { at.y.toDp() } - 22.dp).size(44.dp).clip(CircleShape)
            .background(if (car.portOpen) T.c.green else T.c.cardHi.copy(alpha = 0.9f)).press(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.EvStation, "Charge port", tint = if (car.portOpen) Color.White else T.c.text, modifier = Modifier.size(24.dp)) }
}

@Composable
private fun ChargeBadge(car: CarState, modifier: Modifier) {
    AnimatedVisibility(true, modifier, enter = fadeIn(), exit = fadeOut()) {
        Row(
            Modifier.clip(CircleShape).background(T.c.card).press { if (car.charging) car.charging = false else car.startCharging() }
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.BatteryChargingFull, null, tint = if (car.charging) T.c.green else T.c.dim, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            if (car.charging) {
                val toGo = ((car.chargeLimit - car.battery) / 0.33f / 60f * 10).roundToInt() // demo minutes at 11 kW, scaled
                Label("Charging · ${car.battery.roundToInt()} % → ${car.chargeLimit} % · $toGo min", 15, FontWeight.Medium)
            } else Label("Tap to start charging", 15, FontWeight.Medium)
        }
    }
}

@Composable
private fun QuickRow(car: CarState) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        IconTile(if (car.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, if (car.locked) "Locked" else "Unlocked", !car.locked, 58.dp) { car.toggleLock() }
        IconTile(Icons.Rounded.Highlight, "Lights", car.headlights == Headlights.ON, 58.dp) {
            car.headlights = if (car.headlights == Headlights.ON) Headlights.AUTO else Headlights.ON
            car.say(if (car.headlights == Headlights.ON) "Headlights on" else "Headlights auto")
        }
        IconTile(Icons.Rounded.Thermostat, "Climate", car.climateOn, 58.dp) { car.open(Panel.CLIMATE) }
        IconTile(Icons.Rounded.Air, "Vent", car.windowsVented, 58.dp) {
            car.windowsVented = !car.windowsVented; car.say(if (car.windowsVented) "Windows vented" else "Windows closed")
        }
        IconTile(Icons.Rounded.EvStation, "Charge", car.charging, 58.dp, activeColor = T.c.green) { car.open(Panel.ENERGY) }
    }
}

/**
 * Where the part buttons go when the 3D view is off: the same anchor points as the GLB, projected with the camera
 * the still image was rendered with.
 */
private fun fallbackAnchors(size: IntSize): Map<String, Offset> {
    val pts = mapOf("a_frunk" to floatArrayOf(2.75f, 0.85f, 0f), "a_trunk" to floatArrayOf(-2.55f, 1.45f, 0f), "a_port" to floatArrayOf(-1.78f, 0.81f, 0.92f))
    val p = Poses.carHome
    val cp = cos(p.pitch); val ex = p.tx + p.distance * cp * cos(p.yaw); val ey = p.ty + p.distance * sin(p.pitch); val ez = p.tz + p.distance * cp * sin(p.yaw)
    // camera basis
    var fx = p.tx - ex; var fy = p.ty - ey; var fz = p.tz - ez
    val fl = kotlin.math.sqrt(fx * fx + fy * fy + fz * fz); fx /= fl; fy /= fl; fz /= fl
    var rx = -fz; var rz = fx; val rl = kotlin.math.sqrt(rx * rx + rz * rz); rx /= rl; rz /= rl       // right = f x up
    val ux = -fy * rz; val uy = rz * fx - rx * fz; val uz = fy * rx                                     // up = right x f
    val t = tan(Math.toRadians(p.fov / 2.0)).toFloat(); val aspect = size.width.toFloat() / size.height
    return pts.mapValues { (_, w) ->
        val dx = w[0] - ex; val dy = w[1] - ey; val dz = w[2] - ez
        val x = dx * rx + dz * rz; val y = dx * ux + dy * uy + dz * uz; val z = dx * fx + dy * fy + dz * fz
        Offset((0.5f + x / z / t / aspect / 2) * size.width, (0.5f - y / z / t / 2) * size.height)
    }
}
