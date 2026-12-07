package com.gemai.demoui.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import com.gemai.demoui.R
import com.gemai.demoui.model.Cockpit

/** StatusBar.tsx (A zone), drawn at x = 580. */
@Composable
fun StatusBar(expanded: Boolean, locked: Boolean = true, clock: String = "10:21 PM", hazard: Boolean = false, fixed: Boolean = true) {
    val zoneW = LocalStage.current.mapW
    val fade by animateFloatAsState(if (expanded) 0f else 1f, tween(500, easing = EaseOut), label = "sb")
    val left by animateFloatAsState(if (expanded) 800f else 20f, tween(500, easing = EaseOut), label = "sbl")
    Abs(580, 0, zoneW, 70) {
        Abs(0, 0, zoneW, 70, Modifier.alpha(fade).background(Brush.verticalGradient(listOf(Color(0xCC000000), Color(0x00000000)))))
        if (locked) Img(R.drawable.ic_lock, left, 10, 48, 48)
        else Canvas(Modifier.at(left, 10, 48, 48)) {
            // The same 52-unit padlock with its shackle lifted off the body.
            scale(48f / 52f, 48f / 52f, Offset.Zero) {
                drawPath(svg("M17.0156 23.3967H34.0312C35.2059 23.3967 36.1582 24.3491 36.1582 25.5237V38.2854C36.1582 39.4601 35.206 40.4124 34.0312 40.4124H17.0156C15.8409 40.4123 14.8887 39.4601 14.8887 38.2854V25.5237C14.8888 24.3491 15.841 23.3967 17.0156 23.3967Z"), Color.White)
                drawPath(svg("M18.61 21.8V17.6a6.9 6.9 0 0 1 13.8 0V14"), Color.White, style = Stroke(3.19f))
            }
        }
        Img(R.drawable.ic_bluetooth, left + 60, 10, 48, 48)
        Img(R.drawable.ic_cell_signal, left + 120, 10, 48, 48)
        if (hazard) HazardIcon(left + 180, fixed)
        Box(Modifier.at(0, 22, zoneW - 50, 25), contentAlignment = Alignment.CenterEnd) {
            Row(horizontalArrangement = Arrangement.spacedBy(50f.dpx), verticalAlignment = Alignment.CenterVertically) {
                BasicText("17 °C", style = ts(20f, lineHeight = 24f), softWrap = false)
                BasicText(clock, style = ts(20f, lineHeight = 24f), softWrap = false)
            }
        }
    }
}

/** The vehicle-view drag handle between B and C. */
@Composable
fun Handle(viz: Float, onClick: () -> Unit) {
    val s = LocalStage.current.stageH
    Abs(viz - 24, 0, 24, s, Modifier.tap(onClick)) {
        Abs(8, (s - 120) / 2, 8, 120, Modifier.background(Tok.HandleIdle, RoundedCornerShape(50)))
    }
}

private val dockActiveBg = css("#c5d8ee12")

/** A dock control: `.dock-controls .dashboard-button` with the active halo and bar. */
@Composable
private fun DockSlot(
    x: Number, y: Number, w: Number, h: Number,
    active: Boolean, warm: Boolean = false, halo: Boolean = true,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val a by animateFloatAsState(if (active) 1f else 0f, tween(180), label = "halo")
    Abs(x, y, w, h) {
        if (halo && a > 0f) Abs(-12, -12, w.toFloat() + 24, h.toFloat() + 24, Modifier.alpha(a).background(dockActiveBg, RoundedCornerShape(18f.dpx)))
        content()
        if (active) Abs((w.toFloat() - 18) / 2, h.toFloat() + 14 - 3, 18, 3, Modifier.background(if (warm) css("#efa15f") else css("#b9cbdd"), RoundedCornerShape(3f.dpx)))
    }
}

@Composable
private fun Modifier.dockPress(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed && enabled) .91f else 1f, tween(140), label = "dp")
    return this
        .graphicsLayer { scaleX = s; scaleY = s; alpha = if (enabled) 1f else .3f }
        .background(if (pressed) css("#ffffff16") else Color.Transparent, RoundedCornerShape(12f.dpx))
        .clickable(source, null, enabled = enabled, onClick = onClick)
}

@Composable
private fun DockIcon(@DrawableRes res: Int, x: Int, active: Boolean, warm: Boolean = false, onClick: () -> Unit) {
    DockSlot(x, 36, 48, 48, active, warm) {
        Box(Modifier.at(0, 0, 48, 48).dockPress(onClick = onClick)) {
            Img(res, 0, 0, 48, 48, tint = if (active && warm) css("#efa15f") else null)
        }
    }
}

private fun tempText(v: Float) = if (v % 1f == 0f) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)

@Composable
private fun TemperatureControl(x: Int, value: Float, active: Boolean, onChange: (Float) -> Unit, onOpen: () -> Unit) {
    DockSlot(x, 22, 228, 76, active, halo = false) {
        Box(Modifier.at(0, 0, 32, 76).dockPress(value > 15f) { onChange((value - .5f).coerceAtLeast(15f)) }) {
            Img(R.drawable.ctl_chevron_right, 4, 26, 24, 24, rotate = 180f)
        }
        Box(Modifier.at(56, 0, 116, 76).dockPress(onClick = onOpen)) {
            BasicText(buildAnnotatedString {
                append(tempText(value))
                withStyle(SpanStyle(color = Tok.Muted)) { append("°") }
            }, Modifier.at(0, 10, 116, 56).cssShift(ts(50f, lineHeight = 56f)), style = ts(50f, weight = 300, lineHeight = 56f, spacing = -1.5f, align = TextAlign.Center), softWrap = false)
        }
        Box(Modifier.at(196, 0, 32, 76).dockPress(value < 28f) { onChange((value + .5f).coerceAtMost(28f)) }) {
            Img(R.drawable.ctl_chevron_right, 4, 26, 24, 24)
        }
    }
}

/** ControlBar.tsx (D zone), 1920×120 at y = 1080. */
@Composable
fun ControlBar(m: Cockpit) {
    val st = LocalStage.current
    Abs(0, st.stageH, st.w, 120, Modifier.background(Tok.ControlBar)) {
      Box(Modifier.pos(st.dx, 0)) {
        DockIcon(R.drawable.ic_model3_icon, 84, m.settingsOpen) { m.toggleSettings() }
        DockIcon(R.drawable.ic_defrost, 232, m.frontDefrost, warm = true) { m.toggleFrontDefrost() }
        DockIcon(R.drawable.ic_heater, 380, m.rearDefrost, warm = true) { m.toggleRearDefrost() }
        DockIcon(R.drawable.ic_seat1, 528, m.seatOpen && m.selectedSeat == 0) { m.openSeat(0) }
        TemperatureControl(656, m.driverTemp, m.climateOpen, { m.driverTemp = it }) { m.temperatureClick() }
        DockSlot(909, 22.5, 100, 75, m.climateOpen) {
            Box(Modifier.at(0, 0, 100, 75).dockPress { m.fanClick() }) {
                Img(R.drawable.ctl_fan, 26, 0, 48, 48)
                Txt(if (m.climatePowered) "${m.fanLevel} · MANUAL" else "0 · OFF", 0, 55, ts(15f, lineHeight = 20f, align = TextAlign.Center), w = 100)
            }
        }
        TemperatureControl(1034, m.passengerTemp, m.climateOpen, { m.passengerTemp = it }) { m.temperatureClick() }
        DockIcon(R.drawable.ic_seat2, 1342, m.seatOpen && m.selectedSeat == 1) { m.openSeat(1) }
        DockIcon(R.drawable.ic_music, 1490, m.musicOpen) { m.musicClick() }
        DockIcon(if (m.appToastOpen) R.drawable.ic_app_open else R.drawable.ic_app_close, 1638, m.appToastOpen) { m.toggleAppToast() }
        // VolumeControl
        val v = m.volume
        val speaker = when { v == 0 -> R.drawable.ctl_speaker_muted; v <= 33 -> R.drawable.ctl_speaker_low; v <= 70 -> R.drawable.ctl_speaker_medium; else -> R.drawable.ctl_speaker_high }
        Abs(1786, 4, 50, 112) {
            Box(Modifier.at(0, 0, 50, 30).dockPress(v < 100) { m.setVol(v + 5) }) { Img(R.drawable.ctl_chevron_up, 13, 3, 24, 24) }
            Box(Modifier.at(0, 30, 50, 52).dockPress { m.volumeOpen = !m.volumeOpen }) { Img(speaker, 1, 3, 48, 46.08) }
            Box(Modifier.at(0, 82, 50, 30).dockPress(v > 0) { m.setVol(v - 5) }) { Img(R.drawable.ctl_chevron_down, 13, 3, 24, 24) }
        }
        RecentSlot(m)
      }
    }
}

/** Overlays that belong to the dock: the feedback toast and the volume popover. */
@Composable
fun DockOverlays(m: Cockpit) {
    val st = LocalStage.current
    // The toast fades and rises in, and fades out with its last text.
    val last = remember { arrayOfNulls<String>(1) }
    m.feedback?.let { last[0] = it }
    val ta by androidx.compose.animation.core.animateFloatAsState(if (m.feedback != null) 1f else 0f, androidx.compose.animation.core.tween(220), label = "toast")
    if (ta > 0f) (m.feedback ?: last[0])?.let { text ->
        Box(Modifier.at(0, st.stageH - 74 + (1f - ta) * 14f, st.w, 56.4).graphicsLayer { alpha = ta }, contentAlignment = Alignment.Center) {
            BasicText(text, Modifier.boxShadow(RoundedCornerShape(14f.dpx), css("#0005"), dy = 8f, blur = 24f)
                .background(css("#252a30f2"), RoundedCornerShape(14f.dpx))
                .padding2(25f, 15f), style = ts(22f, css("#e6e9ed"), tabular = true), softWrap = false)
        }
    }
    if (m.volumeOpen) {
        Abs(0, 0, st.w, st.h, Modifier.tap { m.volumeOpen = false })
        val v = m.volume
        val speaker = when { v == 0 -> R.drawable.ctl_speaker_muted; v <= 33 -> R.drawable.ctl_speaker_low; v <= 70 -> R.drawable.ctl_speaker_medium; else -> R.drawable.ctl_speaker_high }
        Abs(1500 + st.dx, 933.6 + st.dy, 360, 132.4, Modifier.boxShadow(RoundedCornerShape(20f.dpx), css("#0006"), dy = 16f, blur = 40f).background(css("#252930"), RoundedCornerShape(20f.dpx)).tap { }) {
            Txt("Volume", 24, 24, ts(22f, css("#e4e8ee")))
            Txt("$v%", 0, 25, ts(20f, css("#a9b5c4"), align = TextAlign.End), w = 336)
            Box(Modifier.at(24, 72.4, 36, 36).press { m.toggleMute() }) { Img(speaker, 3, 3.6, 30, 28.8) }
            val track = 360 - 48 - 36 - 20f
            Abs(80, 87.4, track, 6, Modifier.clip(RoundedCornerShape(6f.dpx)).background(css("#464c55"))) {
                Abs(0, 0, track * v / 100f, 6, Modifier.background(css("#d1d9e4")))
            }
            Abs(80 + (track - 22) * v / 100f, 79.4, 22, 22, Modifier.boxShadow(CircleShape, css("#0005"), dy = 2f, blur = 8f).background(css("#edf1f6"), CircleShape))
            Abs(80, 72.4, track, 36, Modifier.seekBar(track) { m.setVol(kotlin.math.round(it * 100).toInt()) })
        }
    }
}

fun Modifier.padding2(h: Float, v: Float) = this.padding(horizontal = h.dpx, vertical = v.dpx)

/** The hazard triangle in the status bar; it blinks with the lights. */
@Composable
private fun HazardIcon(x: Float, fixed: Boolean) {
    val blink = if (fixed) 1f else {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "hz")
        val v by t.animateFloat(1f, 0.25f, androidx.compose.animation.core.infiniteRepeatable(tween(500), androidx.compose.animation.core.RepeatMode.Reverse), label = "hv")
        v
    }
    Canvas(Modifier.at(x, 10, 48, 48).alpha(blink)) {
        val p = androidx.compose.ui.graphics.Path().apply { moveTo(24f, 9f); lineTo(42f, 40f); lineTo(6f, 40f); close() }
        drawPath(p, Color(0xFFFFB02E), style = Stroke(4f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawLine(Color(0xFFFFB02E), Offset(24f, 20f), Offset(24f, 30f), 3.5f, androidx.compose.ui.graphics.StrokeCap.Round)
        drawCircle(Color(0xFFFFB02E), 2f, Offset(24f, 35f))
    }
}
