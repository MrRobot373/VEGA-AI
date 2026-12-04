package com.gemai.demoui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gemai.demoui.CabinViewModel
import com.gemai.demoui.model.Overlay

@Composable
fun DockBar(model: CabinViewModel, modifier: Modifier = Modifier) {
    val state = model.state
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        state.message?.let { message ->
            Text(
                message,
                color = Color(0xFFE6E9ED),
                fontSize = 22.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-56).dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xF2252A30))
                    .padding(horizontal = 25.dp, vertical = 15.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            DockIcon(state.overlay == Overlay.Settings, { model.open(Overlay.Settings) }) { CarGlyph() }
            Gap(100)
            DockIcon(state.frontDefrost, model::toggleFrontDefrost, warm = state.frontDefrost) { DefrostGlyph() }
            Gap(100)
            DockIcon(state.rearDefrost, model::toggleRearDefrost, warm = state.rearDefrost) { HeatGlyph() }
            Gap(100)
            DockIcon(state.overlay == Overlay.DriverSeat, { model.open(Overlay.DriverSeat) }) { SeatGlyph(true) }
            Gap(80)
            TempControl(state.driverTemp, { model.setDriverTemp(state.driverTemp - 0.5f) }, { model.setDriverTemp(state.driverTemp + 0.5f) }) {
                model.open(Overlay.Climate)
            }
            Gap(25)
            FanControl(if (state.climateOn) state.fanLevel else 0, if (state.climateOn) "MANUAL" else "OFF") { model.open(Overlay.Climate) }
            Gap(25)
            TempControl(state.passengerTemp, { model.setPassengerTemp(state.passengerTemp - 0.5f) }, { model.setPassengerTemp(state.passengerTemp + 0.5f) }) {
                model.open(Overlay.Climate)
            }
            Gap(80)
            DockIcon(state.overlay == Overlay.PassengerSeat, { model.open(Overlay.PassengerSeat) }) { SeatGlyph(false) }
            Gap(100)
            DockIcon(state.overlay == Overlay.Music, { model.open(Overlay.Music) }) { MusicGlyph() }
            Gap(100)
            DockIcon(state.overlay == Overlay.Apps, { model.open(Overlay.Apps) }) { AppsGlyph(state.overlay == Overlay.Apps) }
            Gap(100)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                VolumeControl(state.volume, { model.setVolume(state.volume + 5) }, { model.setVolume(state.volume - 5) }, model::toggleVolumePanel)
                if (state.volumeOpen) {
                    Column(
                        Modifier.offset(y = (-150).dp).width(280.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF252930)).padding(16.dp),
                    ) {
                        Text("Volume  ${state.volume}%", color = Color.White, fontSize = 18.sp)
                        androidx.compose.material3.Slider(
                            value = state.volume.toFloat(),
                            onValueChange = { model.setVolume(it.toInt()) },
                            valueRange = 0f..100f,
                        )
                        Text(if (state.volume == 0) "Unmute" else "Mute", color = Color.White, modifier = Modifier.clickable {
                            model.setVolume(if (state.volume == 0) 65 else 0)
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun Gap(px: Int) = Spacer(Modifier.width(px.dp))

@Composable
private fun DockIcon(active: Boolean, onClick: () -> Unit, warm: Boolean = false, icon: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) { icon() }
        Box(
            Modifier
                .paddingBar()
                .size(18.dp, 3.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (!active) Color.Transparent else if (warm) Color(0xFFEFA15F) else Color(0xFFB9CBDD)),
        )
    }
}

@Composable
private fun TempControl(value: Float, down: () -> Unit, up: () -> Unit, open: () -> Unit) {
    Row(Modifier.size(228.dp, 76.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp, 76.dp).clickable(onClick = down), contentAlignment = Alignment.Center) {
            Text("‹", color = Color.White, fontSize = 28.sp)
        }
        Spacer(Modifier.width(24.dp))
        Text(
            trim(value),
            color = Color.White,
            fontSize = 50.sp,
            fontWeight = FontWeight.Light,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(116.dp).clickable(onClick = open),
        )
        Spacer(Modifier.width(24.dp))
        Box(Modifier.size(32.dp, 76.dp).clickable(onClick = up), contentAlignment = Alignment.Center) {
            Text("›", color = Color.White, fontSize = 28.sp)
        }
    }
}

@Composable
private fun FanControl(level: Int, mode: String, onClick: () -> Unit) {
    Column(
        Modifier.size(100.dp, 75.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        FanGlyph(level)
        Spacer(Modifier.size(1.dp, 7.dp))
        Text(if (level == 0) mode else "$level · $mode", color = Color.White, fontSize = 15.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun VolumeControl(value: Int, up: () -> Unit, down: () -> Unit, open: () -> Unit) {
    Column(Modifier.size(50.dp, 112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(50.dp, 30.dp).clickable(onClick = up), contentAlignment = Alignment.Center) {
            Text("⌃", color = Color.White, fontSize = 18.sp)
        }
        Box(Modifier.size(50.dp, 52.dp).clickable(onClick = open), contentAlignment = Alignment.Center) {
            Text(if (value == 0) "mute" else "$value", color = Color.White, fontSize = 14.sp)
        }
        Box(Modifier.size(50.dp, 30.dp).clickable(onClick = down), contentAlignment = Alignment.Center) {
            Text("⌄", color = Color.White, fontSize = 18.sp)
        }
    }
}

private fun trim(value: Float): String = if (value % 1f == 0f) "${value.toInt()}°" else "%.1f°".format(value)

private fun Modifier.paddingBar(): Modifier = this.padding(top = 6.dp)
