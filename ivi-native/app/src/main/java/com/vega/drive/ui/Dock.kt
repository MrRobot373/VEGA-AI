package com.vega.drive.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vega.drive.state.CarState
import com.vega.drive.state.Panel
import com.vega.drive.state.Seat
import java.util.Locale

/**
 * Bottom bar, always visible. Right-hand drive: the driver's temperature and seat heater sit on the right,
 * nearest the driver; the passenger's on the left.
 */
@Composable
fun Dock(car: CarState, modifier: Modifier = Modifier, onVolume: () -> Unit) {
    val context = LocalContext.current
    Row(
        modifier.fillMaxWidth().height(96.dp).background(T.c.bg).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockIcon(Icons.Rounded.DirectionsCar, "Car", car.panel == Panel.CONTROLS) { car.open(Panel.CONTROLS) }
        Spacer(Modifier.width(18.dp))
        SeatHeat(car, Seat.PASSENGER)
        TempControl(car, false)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DockIcon(Icons.Rounded.Phone, "Phone", car.panel == Panel.PHONE, Color(0xFF35C77C)) { car.open(Panel.PHONE) }
            DockIcon(Icons.Rounded.MusicNote, "Music", car.panel == Panel.MUSIC, Color(0xFFFF5A79)) { car.open(Panel.MUSIC) }
            DockIcon(Icons.Rounded.Navigation, "Navigate", car.panel == Panel.NAV, Color(0xFF3E8BFF)) { car.open(Panel.NAV) }
            DockIcon(Icons.Rounded.Videocam, "Camera", car.panel == Panel.CAMERA, Color(0xFF8E99A6)) { car.open(Panel.CAMERA) }
            DockIcon(Icons.Rounded.Apps, "Apps", car.panel == Panel.APPS, Color(0xFFB388FF)) { car.open(Panel.APPS) }
            DockIcon(Icons.Rounded.Mic, "VEGA voice", false, Color(0xFF16B8A6)) {
                // hand over to the VEGA voice assistant app when it is installed on the head unit
                val launch = context.packageManager.getLaunchIntentForPackage("com.vega.ivi")
                if (launch != null) context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) else car.say("Install the VEGA voice app to talk to your car")
            }
        }
        Spacer(Modifier.weight(1f))
        TempControl(car, true)
        SeatHeat(car, Seat.DRIVER)
        Spacer(Modifier.width(18.dp))
        Volume(car, onVolume)
    }
}

@Composable
private fun DockIcon(icon: ImageVector, label: String, active: Boolean, tint: Color? = null, onClick: () -> Unit) {
    Box(
        Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(if (active) T.c.cardHi else Color.Transparent).press(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (tint != null) Box(Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)).background(tint), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = Color.White, modifier = Modifier.size(28.dp))
        } else Icon(icon, label, tint = T.c.text, modifier = Modifier.size(34.dp))
    }
}

@Composable
private fun TempControl(car: CarState, driver: Boolean) {
    val t = if (driver) car.driverTemp else car.passengerTemp
    fun set(v: Float) = if (driver) car.changeDriverTemp(v) else car.changePassengerTemp(v)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.ChevronLeft, "Cooler", tint = T.c.dim, modifier = Modifier.size(52.dp).press { set(t - 0.5f) })
        Column(Modifier.width(92.dp).press { car.open(Panel.CLIMATE) }, horizontalAlignment = Alignment.CenterHorizontally) {
            if (car.climateOn) Label(String.format(Locale.US, "%.1f°", t), 28, FontWeight.Medium)
            else Label("Off", 26, FontWeight.Medium, T.c.faint)
            Label(if (driver) "Driver" else "Passenger", 12, color = T.c.faint)
        }
        Icon(Icons.Rounded.ChevronRight, "Warmer", tint = T.c.dim, modifier = Modifier.size(52.dp).press { set(t + 0.5f) })
    }
}

@Composable
fun SeatHeat(car: CarState, seat: Seat, size: Int = 58) {
    val level = car.seatHeat[seat.ordinal]
    Column(
        Modifier.size(size.dp).clip(RoundedCornerShape(14.dp)).press {
            car.seatHeat[seat.ordinal] = (level + 1) % 4
            if (car.seatHeat[seat.ordinal] > 0) car.seatVent[seat.ordinal] = 0
        },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.EventSeat, "${seat.label} seat heater", tint = if (level > 0) T.c.heat else T.c.dim, modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(4.dp))
        LevelDots(level, color = T.c.heat)
    }
}

@Composable
private fun Volume(car: CarState, onVolume: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.ChevronLeft, "Volume down", tint = T.c.dim, modifier = Modifier.size(48.dp).press { car.volume = (car.volume - 1).coerceAtLeast(0); car.muted = false; onVolume() })
        Icon(
            if (car.muted || car.volume == 0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, "Mute",
            tint = T.c.text, modifier = Modifier.size(34.dp).press { car.muted = !car.muted; onVolume() },
        )
        Icon(Icons.Rounded.ChevronRight, "Volume up", tint = T.c.dim, modifier = Modifier.size(48.dp).press { car.volume = (car.volume + 1).coerceAtMost(11); car.muted = false; onVolume() })
    }
}

