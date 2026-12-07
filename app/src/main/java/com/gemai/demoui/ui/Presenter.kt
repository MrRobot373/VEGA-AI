package com.gemai.demoui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.gemai.demoui.model.Cockpit
import com.gemai.gemcar.Gear
import com.gemai.gemcar.Tyres

/**
 * Hidden demo controls (long-press the gear letter). They set what a real car would measure:
 * gear and speed, battery, charger, tyres, seat belt, outside temperature, washer fluid.
 */
@Composable
fun PresenterPanel(m: Cockpit) {
    if (!m.presenterOpen) return
    val st = LocalStage.current
    val v = m.vehicle
    val c = m.car
    Abs(0, 0, st.w, st.h, Modifier.background(css("#000000aa")).tap { m.presenterOpen = false })
    Abs((st.w - 1000) / 2, (st.stageH - 800) / 2, 1000, 800, Modifier.background(css("#1b1d20"), RoundedCornerShape(24f.dpx)).tap { }) {
        Txt("Presenter controls", 40, 28, ts(30f, weight = 500, lineHeight = 36f))
        Txt("Hidden from clients. Long-press the gear letter to open.", 40, 70, ts(17f, Color(0x80FFFFFF), lineHeight = 22f))
        var row = 0
        @Composable fun line(label: String, vararg items: Pair<String, () -> Unit>) {
            val y = 120 + row * 80; row++
            Txt(label, 40, y + 14, ts(20f, Color(0xB3FFFFFF), lineHeight = 26f))
            var x = 250f
            for ((t, f) in items) {
                Box(Modifier.at(x, y, 120, 54).clip(RoundedCornerShape(14f.dpx)).background(css("#ffffff1c")).press { f() }, contentAlignment = Alignment.Center) {
                    BasicText(t, style = ts(18f, lineHeight = 24f), softWrap = false)
                }
                x += 132f
            }
        }
        fun drive(g: Gear, s: Int) { v.drive(g, s).also { m.act2(it) } }
        line("Gear", "P" to { drive(Gear.P, 0) }, "R" to { drive(Gear.R, 5) }, "N" to { drive(Gear.N, 0) }, "D" to { drive(Gear.D, c.speedKmh.coerceAtLeast(30)) })
        line("Speed", "−10" to { if (!c.parked) drive(c.gear, (c.speedKmh - 10).coerceAtLeast(0)) }, "+10" to { if (!c.parked) drive(c.gear, c.speedKmh + 10) }, "Stop" to { drive(Gear.P, 0) })
        line("Battery", "100%" to { v.setBattery(100f) }, "50%" to { v.setBattery(50f) }, "19%" to { v.setBattery(19f) }, "8%" to { v.setBattery(8f) })
        line("Charger", "Plug in" to { m.act2(v.plug(true)) }, "Unplug" to { m.act2(v.plug(false)) })
        line("Tyres", "Normal" to { v.setTyres(Tyres()) }, "Rear low" to { v.setTyres(Tyres(2.97f, 3.03f, 2.1f, 3.03f)) })
        line("Seat belt", "Fasten" to { v.setBelt(true, true) }, "Unfasten" to { v.setBelt(false, true) })
        line("Outside", "10 °C" to { v.setOutsideTemp(10f) }, "17 °C" to { v.setOutsideTemp(17f) }, "38 °C" to { v.setOutsideTemp(38f) })
        line("Washer", "Refill" to { v.setWasherFluid(100) }, "Empty" to { v.setWasherFluid(0) })
        line("Hey Gem", "Off" to { m.voice.switchHandsFree(false) }, "On" to { m.voice.switchHandsFree(true) })
        Txt(if (m.voice.handsFree) "Hands-free on: Gem listens for \"Hey Gem\" (Google may beep)." else "Hands-free off: tap Ask Gem to talk.",
            530, 120 + 8 * 80 + 14, ts(17f, Color(0x80FFFFFF), lineHeight = 22f), w = 440)
    }
}
