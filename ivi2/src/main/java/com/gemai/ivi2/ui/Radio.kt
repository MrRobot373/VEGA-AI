package com.gemai.ivi2.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gemai.demoui.platform.GemAccess
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Radio
import com.gemai.ivi2.core.Setup
import com.gemai.ivi2.core.UnitPhone

/** The FM radio: the frequency, the band to slide along, and the driver's stations. */
@Composable
fun ColumnScope.RadioPanel(ivi: Ivi) {
    val r = ivi.radio; var choosing by remember { mutableStateOf(false) }
    var sliding by remember { mutableStateOf<Float?>(null) }
    val f = sliding ?: r.mhz; val name = r.nameOf(f)
    Head("FM radio") { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (r.on) Pill("Off") { ivi.touched(); r.off() }; Round("x", "Close the radio page", 38.dp, glyph = 18.dp) { ivi.touched(); ivi.radioOpen = false; choosing = false } } }
    if (r.pkg == null || choosing) {
        T("The radio belongs to this unit's own app. Which one is it?", 16f, C.t2, lines = 2, line = 1.3f)
        Scroll(8) { for (a in ivi.m.appList.filter { it.installed && it.pkg != null && it.pkg != ivi.app.packageName }.sortedByDescending { Radio.looksLike(it.label, it.pkg!!) }) Item(a.label, height = 54.dp, lead = { AppIcon(ivi, a, 34) }) { ivi.touched(); ivi.keep("radioApp", a.pkg!!); choosing = false } }
        return
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Round("skip-back", "Previous station", 54.dp) { ivi.touched(); r.step(-1) }
        T(Radio.text(f), 58f, weight = 300, line = 1f, tight = true, even = true)
        Round("skip-forward", "Next station", 54.dp) { ivi.touched(); r.step(1) }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        T(when (r.state) { Radio.State.TUNING -> "Tuning"; Radio.State.NEARLY -> "The nearest station"; Radio.State.OPENED -> if (UnitPhone.reach == null) "Opened in the unit's app" else "Set it in the unit's app"; Radio.State.NO_APP -> "The radio app didn't open"; Radio.State.ON -> name ?: "On"; Radio.State.OFF -> name ?: "Off" }, 16f, C.t2, modifier = Modifier.weight(1f))
        Round("star", if (name != null) "Remove this station" else "Save this station", 44.dp, if (name != null) C.on else C.key, if (name != null) C.onInk else C.t, 19.dp) { ivi.touched(); if (name != null) r.unstar(r.mhz) else r.star() }
    }
    val end by rememberUpdatedState { v: Float -> sliding = null; r.tune(v) }
    Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(15.dp)).background(C.key).semantics { contentDescription = "Frequency ${Radio.text(f)}" }.pointerInput(Unit) {
        awaitEachGesture { val d = awaitFirstDown(); d.consume(); ivi.touched(); val at = { x: Float -> Radio.round(Radio.LOW + (x / size.width).coerceIn(0f, 1f) * (Radio.HIGH - Radio.LOW)) }; var v = at(d.position.x); sliding = v
            while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; v = at(c.position.x); sliding = v; c.consume() }; end(v) }
    }) { Box(Modifier.offset(x = (296 * (f - Radio.LOW) / (Radio.HIGH - Radio.LOW)).dp).width(8.dp).fillMaxHeight().background(C.on)) }
    Scroll(8) {
        if (UnitPhone.reach == null) Item("Let Gem turn the radio", "Needs your permission", "circle-alert", height = 58.dp) { ivi.askFor(Setup.Need.SEND) }
        for (row in r.stations.toList().chunked(2)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            for ((n, m) in row) Key({ ivi.touched(); r.tune(m) }, r.on && kotlin.math.abs(r.mhz - m) < .05f, Modifier.weight(1f), 56.dp, label = "$n ${Radio.text(m)}") { a, b -> androidx.compose.foundation.layout.Column { T(n, 15.5f, a); T(Radio.text(m), 14f, b, even = true) } }
            if (row.size == 1) Box(Modifier.weight(1f))
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Word("Open the app", modifier = Modifier.weight(1f), height = 46.dp) { ivi.touched(); r.show() }; Word("Change app", modifier = Modifier.weight(1f), height = 46.dp) { ivi.touched(); choosing = true } }
}
