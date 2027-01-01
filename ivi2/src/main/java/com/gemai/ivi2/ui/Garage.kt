package com.gemai.ivi2.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gemai.gemcar.Energy
import com.gemai.gemvoice.Volts
import com.gemai.ivi2.core.Garage
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Shot
import java.util.Locale
import kotlin.math.roundToInt

// ====================================================================== charge or fuel

/** How full the car is: a bar with the charge limit marked on it. */
@Composable
private fun Level(e: Energy) = Box(Modifier.fillMaxWidth().height(14.dp).semantics { contentDescription = "${e.batteryPct.roundToInt()} percent" }) {
    Box(Modifier.fillMaxWidth().fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(C.key)) { Box(Modifier.fillMaxHeight().fillMaxWidth(e.batteryPct / 100f).background(if (e.charging) C.answer else if (e.batteryPct <= 15) C.warm else C.on)) }
    if (!e.fuel && e.chargeLimit < 100) Box(Modifier.offset(x = (304 * e.chargeLimit / 100f).dp).width(3.dp).fillMaxHeight().background(C.panel))
}
@Composable
private fun Range(e: Energy, right: String) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { T("${e.rangeKm} km", 50f, weight = 300, line = 1f, tight = true); Column(horizontalAlignment = Alignment.End) { T("${e.batteryPct.roundToInt()}%", 21f, weight = 500); T(right, 15f, C.t2) } }
    Level(e)
}
/** A choice with its value between two round buttons. */
@Composable
private fun Step(name: String, value: String, down: () -> Unit, up: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    T(name, 17f, modifier = Modifier.weight(1f)); Round("minus", "$name, less", 42.dp, glyph = 18.dp, onClick = down); T(value, 17f, weight = 500, align = TextAlign.Center, even = true, modifier = Modifier.width(78.dp)); Round("plus", "$name, more", 42.dp, glyph = 18.dp, onClick = up)
}

/** What the car says about charging, in one line. */
fun charging(e: Energy): String = when {
    e.charging -> "Charging at ${if (e.chargeKw < 10) "%.1f".format(Locale.US, e.chargeKw) else "${e.chargeKw.roundToInt()}"} kW, ${Volts.length(e.minutesTo().coerceAtLeast(1)).first.replace(" minutes", " min").replace(" hours", " h").replace(" hour", " h")} to ${e.chargeLimit}%"
    e.plugged && e.batteryPct >= e.chargeLimit - .05f -> "Charged to ${e.batteryPct.roundToInt()}%"
    e.plugged && e.startAt != null -> "Plugged in, starts at ${Volts.en(e.startAt!!)}"
    e.plugged -> "Plugged in, not charging"
    e.powerOut -> "Giving ${"%.1f".format(Locale.US, e.outKw)} kW to the outlet"
    else -> "Not plugged in"
}

@Composable
fun ColumnScope.EnergyPage(ivi: Ivi) { if (ivi.garage.electric) ChargePage(ivi) else FuelPage(ivi) }

@Composable
private fun ColumnScope.ChargePage(ivi: Ivi) {
    val m = ivi.m; val v = m.vehicle; val c = m.car; val e = c.energy; val g = ivi.garage
    fun act(shot: Shot? = null, b: () -> Unit) { ivi.touched(); b(); ivi.shot = shot ?: ivi.energyShot() }
    Range(e, "${"%.0f".format(Locale.US, e.kwhNow)} of ${e.kwh.roundToInt()} kWh")
    T(charging(e), 16f, if (e.charging) C.answer else C.t2, modifier = Modifier.padding(top = 0.dp))
    Two({ Part("Charge port", c.body.chargePortOpen, it) { if (ivi.shut("charge port")) act(Shot.FUEL) { m.act2(v.setChargePortOpen(!c.body.chargePortOpen)) } } },
        { Part("Charging", e.charging, it, "Stop", if (e.plugged) "Start" else "No cable") { if (!e.plugged) { ivi.touched(); ivi.tell(if (c.body.chargePortOpen) "Plug the cable in, charging starts by itself" else "Open the charge port and plug the cable in") } else act { m.act2(v.setCharging(!e.charging)) } } }, 9)
    Scroll(12) {
        Line("Charge up to", "${e.chargeLimit}%")
        Bar((e.chargeLimit - 50) / 5, 10, steps = false, height = 40.dp, label = "Charge limit") { x -> act { m.setChargeLimit(50 + x * 5) } }
        if (g.has("timer")) {
            State("Charge later", e.startAt?.let(Volts::en) ?: "Off", e.startAt != null, Modifier.fillMaxWidth(), 50.dp) { act { m.act2(v.setChargeStart(if (e.startAt == null) 23 * 60 else null)) } }
            e.startAt?.let { at -> Step("Starts at", Volts.en(at), { act { m.act2(v.setChargeStart(at - 30)) } }) { act { m.act2(v.setChargeStart(at + 30)) } } }
        }
        if (g.has("departure")) {
            State("Ready when I leave", e.readyAt?.let(Volts::en) ?: "Off", e.readyAt != null, Modifier.fillMaxWidth(), 50.dp) { act { m.act2(v.setDeparture(if (e.readyAt == null) 8 * 60 else null)) } }
            e.readyAt?.let { at -> Step("I leave at", Volts.en(at), { act { m.act2(v.setDeparture(at - 10)) } }) { act { m.act2(v.setDeparture(at + 10)) } } }
        }
        if (g.has("amps")) { Line("Current at a wall box", "${e.amps} A"); Bar(e.amps - Energy.AMPS_MIN, Energy.AMPS_MAX - Energy.AMPS_MIN, steps = false, height = 40.dp, label = "Charging current") { x -> act { m.act2(v.setChargeAmps(x + Energy.AMPS_MIN)) } } }
        if (g.has("warming")) State("Prepare battery", if (e.warming) "Warming" else "Off", e.warming, Modifier.fillMaxWidth(), 50.dp) { act { m.act2(v.setBatteryWarming(!e.warming)) } }
        if (g.has("power_out")) State("Power outlet", if (e.powerOut) "On" else "Off", e.powerOut, Modifier.fillMaxWidth(), 50.dp) { act { m.act2(v.setPowerOut(!e.powerOut)) } }
        if (g.has("regen")) {
            Line("When I lift my foot")
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for ((i, n) in listOf("Low", "Normal", "One pedal").withIndex()) Word(n, e.regen == i + 1, Modifier.weight(1f), 50.dp, size = 15f) { if (c.speedKmh > 0) { ivi.touched(); ivi.tell("Change this when we're standing") } else act { m.act2(v.setRegen(i + 1)) } } }
        }
        val price = ivi.unitPrice
        Two({ Fact("Battery", degrees(e.batteryTemp.roundToInt().toFloat()), e.batteryTemp > 45, it) }, { Fact("Per 100 km", "%.0f kWh".format(Locale.US, e.kwh * 100f / e.fullRangeKm), false, it) })
        Item("Price of electricity", if (price == null) "Tap to set it, then Gem knows the cost" else "₹${money(price)} a unit, ₹${Volts.perKm(e, price)} a kilometre", height = 58.dp, subLines = 2) { ivi.type("unitPrice") }
        Item("Find a charger", icon = "navigation", height = 54.dp) { ivi.touched(); if (!ivi.maps.nearby(Ivi.CHARGERS)) ivi.tell("No maps app on this unit yet") }
    }
}
internal fun money(v: Float) = if (v % 1f == 0f) "${v.toInt()}" else "%.1f".format(Locale.US, v)

@Composable
private fun ColumnScope.FuelPage(ivi: Ivi) {
    val m = ivi.m; val c = m.car; val e = c.energy; val g = ivi.garage; val tank = g.figure("tank"); val per100 = tank * 100f / e.fullRangeKm; val price = ivi.fuelPrice
    Range(e, "${(tank * e.batteryPct / 100f).roundToInt()} of $tank litres")
    Two({ if (g.has("fuel_flap")) Part("Fuel flap", c.body.fuelFlapOpen, it) { ivi.touched(); if (ivi.shut("fuel flap")) { ivi.shot = Shot.FUEL; m.act2(m.vehicle.setFuelFlapOpen(!c.body.fuelFlapOpen)) } } else Fact("Fuel flap", "By hand", false, it) },
        { Part("Petrol pump", false, it, no = "Find one nearby") { ivi.touched(); if (!ivi.maps.nearby("petrol pump")) ivi.tell("No maps app on this unit yet") } }, 9)
    Scroll(9) {
        Two({ Fact("Average", "%.1f km/l".format(Locale.US, 100f / per100), false, it) }, { Fact("Used this trip", "%.1f l".format(Locale.US, c.trip.km * per100 / 100f), false, it) })
        Two({ Fact("Fuel", "Petrol, E20", false, it) }, { Fact("Octane", "91 or more", false, it) })
        Item("Price of petrol", if (price == null) "Tap to set it, then you see the cost" else "₹${money(price)} a litre, ₹${(price * tank).roundToInt()} a full tank", height = 58.dp, subLines = 2) { ivi.type("fuelPrice") }
        if (price != null) Two({ Fact("To fill it now", "₹${(price * tank * (100 - e.batteryPct) / 100f).roundToInt()}", false, it) }, { Fact("A kilometre", "₹%.1f".format(Locale.US, price * per100 / 100f), false, it) })
    }
}

// ====================================================================== the car this unit is in

/** Which car this is and what it has: chosen once when the unit is fitted, or for the client who is looking at it. */
@Composable
fun ColumnScope.ThisCarPage(ivi: Ivi) {
    val g = ivi.garage
    Back("This car") { ivi.page = "" }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for (k in Garage.Kind.entries) Key({ ivi.touched(); if (g.kind != k) ivi.fit(fresh = true) { g.kind = k } }, g.kind == k, Modifier.weight(1f), 66.dp, label = k.title) { a, b -> Column { T(k.title, 18f, a, 500); T(g.nameOf(k), 14f, b) } } }
    Scroll(8) {
        Item("Name", g.name, height = 58.dp) { ivi.type("carName") }
        for (f in g.figures()) { val x = g.figure(f.id); Step(f.name, "$x ${if (f.unit == "litres") "l" else f.unit}", { ivi.touched(); ivi.fit { g.put(f.id, x - f.step) } }) { ivi.touched(); ivi.fit { g.put(f.id, x + f.step) } } }
        for ((group, list) in g.options()) {
            Head(group, Modifier.padding(top = 8.dp)) { val on = list.count { g.has(it.id) }; T("$on of ${list.size}", 15f, C.t3) }
            for (o in list) { val on = g.has(o.id); Item(o.name, o.hint, height = 54.dp, subLines = 2, trail = { T(if (on) "Fitted" else "Not fitted", 15f, if (on) C.answer else C.t3) }) { ivi.touched(); ivi.fit { g.put(o.id, !on) } } }
        }
        if (g.changed) Item("As from the factory", "All options and figures of this car", "rotate-ccw", height = 58.dp) { ivi.touched(); ivi.fit { g.reset() } }
        T("Buttons, Gem's answers, warnings and the manual follow these choices. The other car keeps its own.", 14.5f, C.t3, lines = 4, line = 1.35f, modifier = Modifier.padding(top = 4.dp))
    }
}
