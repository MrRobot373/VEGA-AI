package com.gemai.demoui.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gemai.demoui.CabinViewModel
import com.gemai.demoui.model.Field
import com.gemai.demoui.model.Overlay
import com.gemai.demoui.model.playlist
import com.gemai.demoui.model.settingsPages

@Composable
fun ClimatePanel(model: CabinViewModel, modifier: Modifier = Modifier) {
    val state = model.state
    Column(modifier.clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color(GemColors.Panel)).padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Climate", color = Color.White, fontSize = 26.sp)
            Spacer(Modifier.width(16.dp))
            Text("Front", color = Color(0x88FFFFFF), fontSize = 18.sp)
            Spacer(Modifier.weight(1f))
            Text("Inside ${state.insideTemp}°    Outside ${state.outsideTemp}°", color = Color(0xAAFFFFFF), fontSize = 16.sp)
            Spacer(Modifier.width(16.dp))
            Text("⌄", color = Color.White, fontSize = 28.sp, modifier = Modifier.clickable { model.closeOverlay() }.padding(8.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(horizontal = 40.dp)) {
                val w = size.width
                val h = size.height
                val cabin = Path().apply {
                    moveTo(w * 0.08f, h * 0.75f)
                    lineTo(w * 0.22f, h * 0.28f)
                    lineTo(w * 0.78f, h * 0.28f)
                    lineTo(w * 0.92f, h * 0.75f)
                    close()
                }
                drawPath(cabin, Color(0xFF1C242C))
                drawCircle(if (state.climateOn) Color(0x5539C6FF) else Color(0x22FFFFFF), w * 0.08f, Offset(w * 0.32f, h * 0.42f))
                drawCircle(if (state.climateOn) Color(0x5539C6FF) else Color(0x22FFFFFF), w * 0.08f, Offset(w * 0.68f, h * 0.42f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                VentPad("Driver vent", state.driverVentX, state.driverVentY, state.climateOn) { x, y -> model.setVent(true, x, y) }
                VentPad("Passenger vent", state.passengerVentX, state.passengerVentY, state.climateOn) { x, y -> model.setVent(false, x, y) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            TempStepper("Driver", state.driverTemp, { model.setDriverTemp(state.driverTemp - 0.5f) }, { model.setDriverTemp(state.driverTemp + 0.5f) })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("LOW", "MED", "HIGH").forEachIndexed { index, label ->
                    val on = state.climateOn && state.fanLevel == index + 1
                    Text(
                        label,
                        color = if (on) Color.Black else Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (on) Color.White else Color(0x22FFFFFF))
                            .clickable { model.setFan(index + 1) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
            TempStepper("Passenger", state.passengerTemp, { model.setPassengerTemp(state.passengerTemp - 0.5f) }, { model.setPassengerTemp(state.passengerTemp + 0.5f) })
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Climate", state.climateOn) { model.toggleClimate() }
            Pill("A/C", state.acOn) { model.toggleAc() }
            Pill("Recirculate", state.recirculate) { model.toggleRecirculate() }
        }
    }
}

@Composable
private fun TempStepper(label: String, value: Float, down: () -> Unit, up: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color(0x88FFFFFF), fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("−", color = Color.White, fontSize = 28.sp, modifier = Modifier.clickable(onClick = down).padding(8.dp))
            Text("${trimTemp(value)}°", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Light)
            Text("+", color = Color.White, fontSize = 28.sp, modifier = Modifier.clickable(onClick = up).padding(8.dp))
        }
    }
}

@Composable
fun SeatPanel(model: CabinViewModel, driver: Boolean, modifier: Modifier = Modifier) {
    val state = model.state
    val position = if (driver) state.driverSeatPos else state.passengerSeatPos
    val recline = if (driver) state.driverRecline else state.passengerRecline
    Column(modifier.clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color(GemColors.Panel)).padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (driver) "Driver seat" else "Passenger seat", color = Color.White, fontSize = 26.sp)
            Spacer(Modifier.weight(1f))
            Text(if (driver) "Passenger" else "Driver", color = Color(0xFFB9CBDD), modifier = Modifier.clickable {
                model.open(if (driver) Overlay.PassengerSeat else Overlay.DriverSeat)
            }.padding(8.dp))
            Text("⌄", color = Color.White, fontSize = 28.sp, modifier = Modifier.clickable { model.closeOverlay() }.padding(8.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(280.dp, 220.dp)) {
                val w = size.width
                val h = size.height
                val shift = (position - 0.5f) * w * 0.25f
                val lean = (recline - 0.3f) * 28f
                val seat = Path().apply {
                    moveTo(w * 0.35f + shift, h * 0.25f)
                    lineTo(w * 0.55f + shift + lean, h * 0.25f)
                    lineTo(w * 0.62f + shift + lean, h * 0.62f)
                    lineTo(w * 0.78f + shift, h * 0.78f)
                    lineTo(w * 0.28f + shift, h * 0.78f)
                    lineTo(w * 0.35f + shift, h * 0.62f)
                    close()
                }
                drawPath(seat, Color(0xFFD5DDE6))
            }
        }
        Text("Reset", color = Color(0xFFB9CBDD), modifier = Modifier.clickable { model.resetSeats() })
        Text("Position  ${"%.2f".format(position)}", color = Color(0xAAFFFFFF))
        Slider(value = position, onValueChange = { model.setSeat(driver, position = it) }, valueRange = -1f..1f)
        Text("Recline  ${"%.2f".format(recline)}", color = Color(0xAAFFFFFF))
        Slider(value = recline, onValueChange = { model.setSeat(driver, recline = it) }, valueRange = -0.16f..0.48f)
    }
}

@Composable
fun MusicPanel(model: CabinViewModel, modifier: Modifier = Modifier) {
    val state = model.state
    val track = playlist[state.trackIndex]
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF22252B)).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (state.musicSearch) "Search music" else "Now playing", color = Color.White, fontSize = 24.sp)
            Text("  Demo playback", color = Color(0xFF959BA5), fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Text(if (state.musicSearch) "Player" else "Search", color = Color(0xFFB9CBDD), modifier = Modifier.clickable { model.toggleMusicSearch() }.padding(8.dp))
            Text("✕", color = Color.White, fontSize = 22.sp, modifier = Modifier.clickable { model.closeOverlay() }.padding(8.dp))
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(96.dp).clip(RoundedCornerShape(10.dp)).background(Color(track.color)))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, color = Color.White, fontSize = 24.sp)
                Text(track.artist, color = Color(0xFFBCC1C9), fontSize = 16.sp)
            }
            val liked = state.trackIndex in state.favorites
            Text(if (liked) "♥" else "♡", color = if (liked) Color(0xFFF19AAB) else Color.White, fontSize = 28.sp, modifier = Modifier.clickable { model.toggleFavorite() })
        }
        Slider(value = state.progress, onValueChange = model::seek)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Text("⏮", color = Color.White, fontSize = 28.sp, modifier = Modifier.clickable { model.skip(-1) }.padding(12.dp))
            Text(if (state.playing) "⏸" else "▶", color = Color.White, fontSize = 32.sp, modifier = Modifier.clickable { model.togglePlay() }.padding(12.dp))
            Text("⏭", color = Color.White, fontSize = 28.sp, modifier = Modifier.clickable { model.skip(1) }.padding(12.dp))
        }
        Text(if (state.musicSearch) "Search music" else "Up next", color = Color(0xFF959BA5), fontSize = 14.sp)
        if (state.musicSearch) {
            androidx.compose.foundation.text.BasicTextField(
                value = state.musicQuery,
                onValueChange = model::setMusicQuery,
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 18.sp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                decorationBox = { inner ->
                    Box {
                        if (state.musicQuery.isEmpty()) Text("Search songs or artists", color = Color(0x66FFFFFF))
                        inner()
                    }
                },
            )
        }
        model.matchingTracks().forEach { (index, item) ->
            val liked = index in state.favorites
            Row(
                Modifier.fillMaxWidth().clickable { model.playTrack(index) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (index == state.trackIndex && state.playing) "♫" else "${index + 1}", color = Color(0x88FFFFFF), modifier = Modifier.width(28.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, color = if (index == state.trackIndex) Color.White else Color(0xFFD0D5DD), fontSize = 16.sp)
                    Text(item.artist, color = Color(0x88FFFFFF), fontSize = 13.sp)
                }
                Text("${if (liked) "♥ " else ""}${item.seconds / 60}:${(item.seconds % 60).toString().padStart(2, '0')}", color = Color(0xFFA4AAB5), fontSize = 14.sp)
            }
        }
        if (model.matchingTracks().isEmpty()) Text("No songs found", color = Color(0xFFD1D5DD))
    }
}

@Composable
fun AppsPanel(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val apps = listOf("Phone", "Camera", "Calendar", "Energy", "Dashcam", "Browser", "Theater", "Toybox")
    Column(modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xE6000000)).padding(24.dp)) {
        Row {
            Text("Apps", color = Color.White, fontSize = 22.sp)
            Spacer(Modifier.weight(1f))
            Text("✕", color = Color.White, modifier = Modifier.clickable(onClick = onClose))
        }
        Spacer(Modifier.height(16.dp))
        apps.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { name ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(10.dp)) {
                        Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF2A313A)), contentAlignment = Alignment.Center) {
                            Text(name.take(1), color = Color.White, fontSize = 24.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(name, color = Color(0xCCFFFFFF), fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsPanel(model: CabinViewModel, modifier: Modifier = Modifier) {
    val state = model.state
    val page = settingsPages[state.settingsPage]
    Row(modifier.background(Color(GemColors.Panel))) {
        Column(Modifier.width(220.dp).fillMaxHeight().background(Color(0xFF101114)).padding(12.dp)) {
            Text("GEM", color = Color.White, fontSize = 22.sp, modifier = Modifier.padding(12.dp))
            settingsPages.forEachIndexed { index, item ->
                Text(
                    item.name,
                    color = if (index == state.settingsPage) Color.Black else Color.White,
                    fontSize = 16.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (index == state.settingsPage) Color(0xFFD5DDE6) else Color.Transparent)
                        .clickable { model.selectSettings(index) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                )
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text(page.name, color = Color.White, fontSize = 28.sp)
            Text(page.blurb, color = Color(0x88FFFFFF), fontSize = 15.sp)
            Spacer(Modifier.height(12.dp))
            page.sections.forEach { section ->
                Text(section.title, color = Color(0xFFB7C0CA), fontSize = 14.sp, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                section.fields.forEach { field ->
                    val enabled = when (field) {
                        is Field.Toggle -> field.requires?.let { state.prefs[it] == "true" } ?: true
                        is Field.Range -> field.requires?.let { state.prefs[it] == "true" } ?: true
                        else -> true
                    }
                    SettingRow(field, state.prefs[field.id], enabled, model)
                }
            }
        }
    }
}

@Composable
private fun SettingRow(field: Field, value: String?, enabled: Boolean, model: CabinViewModel) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(field.label, color = if (enabled) Color.White else Color(0x66FFFFFF), fontSize = 18.sp)
                val detail = when (field) {
                    is Field.Toggle -> field.detail
                    is Field.Choice -> field.detail
                    is Field.Range -> field.detail
                    is Field.Action -> field.detail
                }
                if (detail.isNotBlank()) Text(detail, color = Color(0x77FFFFFF), fontSize = 13.sp)
            }
            when (field) {
                is Field.Toggle -> Switch(
                    checked = value == "true",
                    onCheckedChange = { if (enabled) model.setPref(field.id, it.toString()) },
                    enabled = enabled,
                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFAEBBC8), checkedThumbColor = Color.White),
                )
                is Field.Choice -> Text(
                    value ?: field.initial,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x22FFFFFF))
                        .clickable(enabled = enabled) { model.cycleChoice(field.id, field.options) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
                is Field.Action -> Text(
                    "Open",
                    color = Color.White,
                    modifier = Modifier.clickable { model.action(field.id, field.label) }.padding(8.dp),
                )
                is Field.Range -> Unit
            }
        }
        if (field is Field.Range) {
            val number = value?.toFloatOrNull() ?: field.initial
            Slider(
                value = number,
                onValueChange = { if (enabled) model.setPref(field.id, it.toString()) },
                valueRange = field.min..field.max,
                enabled = enabled,
            )
            Text("${number.toInt()} ${field.unit}", color = Color(0x99FFFFFF), fontSize = 13.sp)
        }
    }
}

@Composable
private fun Pill(label: String, on: Boolean, click: () -> Unit) {
    Text(
        label,
        color = if (on) Color.Black else Color.White,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (on) Color.White else Color(0x22FFFFFF))
            .clickable(onClick = click)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

private fun trimTemp(value: Float): String = if (value % 1f == 0f) value.toInt().toString() else "%.1f".format(value)

@Composable
fun SettingsActionDialog(model: CabinViewModel, modifier: Modifier = Modifier) {
    val id = model.state.dialogId ?: return
    val title = id.replace(Regex("([A-Z])"), " $1").replaceFirstChar { it.uppercase() }
    var pin by androidx.compose.runtime.remember(id) { androidx.compose.runtime.mutableStateOf("") }
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF1D2128)).padding(24.dp),
    ) {
        Row {
            Text(if (model.state.poweredOff) "Power off · Demo" else title, color = Color.White, fontSize = 24.sp)
            Spacer(Modifier.weight(1f))
            Text("✕", color = Color.White, modifier = Modifier.clickable { model.closeDialog() })
        }
        Spacer(Modifier.height(16.dp))
        when (id) {
            "mirrors", "steering", "headlightAim" -> Text(
                when (id) {
                    "mirrors" -> "Select a mirror, then the arrows stand in for the scroll wheel. This demo saves the position."
                    "steering" -> "Up and down change height. Left and right change reach."
                    else -> "Use the arrows to adjust the headlight aim."
                },
                color = Color(0xCCFFFFFF),
            )
            "drivePin", "glovePin" -> {
                Text("Enter a 4-digit PIN. This demo does not lock a real vehicle.", color = Color(0xCCFFFFFF))
                Text(pin.ifEmpty { "____" }, color = Color.White, fontSize = 32.sp, modifier = Modifier.padding(vertical = 12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (0..9).forEach { digit ->
                        Text("$digit", color = Color.White, modifier = Modifier.clickable { if (pin.length < 4) pin += digit }.padding(6.dp))
                    }
                }
            }
            "powerOff" -> Text("Power can be turned off while parked. This demo shows the flow. Wake returns to the cockpit.", color = Color(0xCCFFFFFF))
            "washMode" -> Text("Car Wash Mode closes windows, locks the charge port, and pauses automatic wipers. Demonstration only.", color = Color(0xCCFFFFFF))
            "towing" -> Text("Tow Mode prepares the vehicle for a flatbed. This prototype does not operate a vehicle.", color = Color(0xCCFFFFFF))
            "cameraCalibration" -> Text("Camera calibration completes while driving. This demo clears the previous calibration.", color = Color(0xCCFFFFFF))
            "cleanScreen" -> Text("The display would dim and other controls pause. Exit returns to settings.", color = Color(0xCCFFFFFF))
            "resetSettings" -> Text("Restore vehicle settings to their defaults.", color = Color(0xCCFFFFFF))
            "manual" -> Text("Owner's manual is part of the original demo. No external page is opened from the car display.", color = Color(0xCCFFFFFF))
            "maintenance" -> Text("Maintenance guidance lists tires, service, and upcoming checks for this demo vehicle.", color = Color(0xCCFFFFFF))
            else -> Text("This control follows the prototype flow and stays on this screen.", color = Color(0xCCFFFFFF))
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Close", color = Color.White, modifier = Modifier.clickable { model.closeDialog() }.padding(12.dp))
            if (id !in setOf("manual", "maintenance")) {
                val ready = id !in setOf("drivePin", "glovePin") || pin.length == 4
                Text(
                    when (id) {
                        "powerOff" -> if (model.state.poweredOff) "Wake" else "Power off"
                        "resetSettings" -> "Reset"
                        else -> "Save"
                    },
                    color = if (ready) Color.Black else Color(0x66FFFFFF),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (ready) Color.White else Color(0x22FFFFFF))
                        .clickable(enabled = ready) {
                            if (id == "powerOff" && !model.state.poweredOff) model.setPoweredOff()
                            else if (id == "resetSettings") model.action("resetSettings", "Reset")
                            else model.confirmDialog(
                                when (id) {
                                    "powerOff" -> "Vehicle awake · Demo"
                                    "drivePin", "glovePin" -> "PIN setup complete · Demo"
                                    "washMode", "towing" -> "$title updated · Demo"
                                    "cameraCalibration" -> "Calibration: waiting for a drive · Demo"
                                    else -> "$title saved · Demo"
                                },
                            )
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun VentPad(label: String, x: Float, y: Float, enabled: Boolean, onChange: (Float, Float) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color(0x88FFFFFF), fontSize = 13.sp)
        Box(
            Modifier.size(140.dp, 90.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1C242C))
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures { change, _ ->
                        val nx = ((change.position.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                        val ny = (1f - (change.position.y / size.height) * 2f).coerceIn(-1f, 1f)
                        onChange(nx, ny)
                    }
                },
        ) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .offset(x = (x * 28).dp, y = (-y * 18).dp)
                    .size(18.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (enabled) Color(0xFF39C6FF) else Color(0x55FFFFFF)),
            )
        }
    }
}
