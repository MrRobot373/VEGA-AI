package com.gemai.ivi2

import android.app.Application
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gemai.gemcar.CarState
import com.gemai.gemcar.Gear
import com.gemai.gemcar.HeadlightMode
import com.gemai.gemcar.WindowPos
import com.gemai.gemcar.WiperMode
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.Garage
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Shot
import com.gemai.ivi2.core.Tab
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** A whole visit in the petrol car and the same visit in the electric one: said, done, shown and answered. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class WholeCarTest {
    private lateinit var ivi: Ivi
    private val c: CarState get() = ivi.m.vehicle.state.value
    private val log = StringBuilder(); private var n = 0; private var bad = 0
    private fun settle() = repeat(4) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(200, TimeUnit.MILLISECONDS) }
    private fun start(kind: Garage.Kind) { Ivi.forget(); Calls.live.clear(); ivi = Ivi.get(ApplicationProvider.getApplicationContext<Application>()); ivi.visible = true; settle(); ivi.fit(fresh = true) { ivi.garage.kind = kind }; settle(); log.append("\n== ${kind.title}\n") }
    private fun say(s: String, tab: Tab? = null, shot: Shot? = null, ok: (String) -> Boolean) {
        ivi.touched(); ivi.m.voice.stop(); ivi.open(Tab.PHONE); ivi.m.voice.handle(s); settle(); val r = ivi.m.voice.reply; val t = r?.text.orEmpty(); n++
        val why = listOfNotNull("result".takeIf { !ok(r?.en.orEmpty()) }, "screen ${ivi.tab}".takeIf { tab != null && ivi.tab != tab }, "picture ${ivi.shot}".takeIf { shot != null && ivi.shot != shot })
        if (why.isNotEmpty()) bad++; log.append("${if (why.isEmpty()) "ok  " else "BAD "} $s → $t  [${r?.intent}] ${why.joinToString()}\n")
    }

    /** What both cars have. */
    private fun both() {
        say("could you lower my window halfway", Tab.CAR, Shot.WR) { c.windows.of(WindowPos.FRONT_LEFT) in .45f..0.55f }
        say("saari khidkiyan band kar do", Tab.CAR) { with(c.windows) { maxOf(fl, fr, rl, rr) } == 0f }
        say("पीछे की दोनों खिड़कियाँ खोलो", Tab.CAR) { c.windows.rl == 1f && c.windows.rr == 1f }
        say("close every window", Tab.CAR) { with(c.windows) { maxOf(fl, fr, rl, rr) } == 0f }
        say("open the passenger door", Tab.CAR, Shot.TOP) { WindowPos.FRONT_RIGHT in c.body.openDoors }
        say("darwaza band karo", Tab.CAR) { c.body.openDoors.isEmpty() }
        say("lock the car") { c.body.locked }; say("गाड़ी अनलॉक करो") { !c.body.locked }; say("lock kar do gaadi") { c.body.locked }
        say("dikki kholo", Tab.CAR, Shot.REAR) { c.body.trunkOpen }; say("shut the boot", Tab.CAR) { !c.body.trunkOpen }
        say("open up the sunroof", Tab.CAR, Shot.TOP) { c.body.sunroofOpen }; say("सनरूफ बंद करो", Tab.CAR) { !c.body.sunroofOpen }
        say("open the glovebox", Tab.CAR, Shot.GLOVE) { ivi.m.flag("glovebox") }; say("glovebox band karo", Tab.CAR) { !ivi.m.flag("glovebox") }
        say("fold the mirrors in", Tab.CAR) { ivi.m.flag("foldMirrors") }; say("mirrors wapas kholo", Tab.CAR) { !ivi.m.flag("foldMirrors") }
        say("turn the wipers on high", Tab.CAR, Shot.WIPE) { c.wipers.mode == WiperMode.HIGH }; say("वाइपर बंद करो", Tab.CAR) { c.wipers.mode == WiperMode.OFF }
        say("make it 23 degrees", Tab.CLIMATE) { c.climate.driverTemp == 23f }; say("thoda thanda karo", Tab.CLIMATE) { c.climate.driverTemp < 23f }
        say("passenger side 25 degree kar do", Tab.CLIMATE) { c.climate.passengerTemp == 25f && c.climate.driverTemp < 23f }
        say("fan full speed", Tab.CLIMATE) { c.climate.fan == 3 }; say("clear the windscreen", Tab.CLIMATE) { c.climate.frontDefrost }; say("front defrost off", Tab.CLIMATE) { !c.climate.frontDefrost }
        say("switch the AC off", Tab.CLIMATE) { !c.climate.ac || !c.climate.on }; say("एसी चालू करो", Tab.CLIMATE) { c.climate.ac && c.climate.on }
        say("warm up my seat", Tab.SEATS) { c.comfort.heatDriver > 0 }; say("meri seat ki heating band karo", Tab.SEATS) { c.comfort.heatDriver == 0 }
        say("cool the passenger seat", Tab.SEATS) { c.comfort.ventPassenger > 0 }; say("turn off seat ventilation", Tab.SEATS) { c.comfort.ventPassenger == 0 }
        say("heated steering wheel on") { c.comfort.steeringHeat }; say("स्टीयरिंग हीटिंग बंद करो") { !c.comfort.steeringHeat }
        say("headlight jalao", Tab.LIGHTS, Shot.FRONT) { c.lights.headlights == HeadlightMode.ON }; say("high beam please", Tab.LIGHTS) { c.lights.highBeam }; say("low beam", Tab.LIGHTS) { !c.lights.highBeam }
        say("front fog lights on", Tab.LIGHTS, Shot.FRONT) { ivi.frontFog }; say("fog lights band karo", Tab.LIGHTS) { !ivi.frontFog }
        say("put the hazard lights on", Tab.LIGHTS) { c.lights.hazard }; say("हैज़र्ड बंद करो", Tab.LIGHTS) { !c.lights.hazard }
        say("make the ambient light purple", Tab.LIGHTS) { c.mood.on && (c.mood.rgb and 0xFF) > 0x90 }; say("mood light off", Tab.LIGHTS) { !c.mood.on }
        say("child lock lagao") { c.childLock }; say("child lock off") { !c.childLock }
        say("how much air is in the tyres") { "bar" in it || "tyre" in it.lowercase() }
        say("kya gaadi lock hai") { it.isNotBlank() }; say("are any windows open") { "closed" in it || "No" in it }
        for ((q, a) in listOf("how do I change a flat tyre" to "hazard", "mera tyre puncture ho gaya" to "hazard", "how do I change the wiper blades" to "clip", "wiper blade kaise badle" to "clip", "how do I connect my phone" to "Bluetooth", "how do I clean the seats" to "damp cloth", "can I use a car wash" to "Car wash",
            "gaadi ki top speed kya hai" to "km/h", "how much luggage fits in the boot" to "400", "डिक्की में कितना सामान आता है" to "400", "how do I open the bonnet by hand" to "lever", "can I drive in heavy rain" to "300", "what should the tyre pressure be" to "2.9", "how do I fit a child seat" to "ISOFIX", "how do I jump start the car" to "booster")) say(q) { a in it }
        say("open the door and turn on the AC") { c.body.doorsOpen || it.contains("Which") }; say("close all the doors") { !c.body.doorsOpen }; say("open the door") { "Which" in it }; say("the rear left one") { c.body.openDoors == setOf(WindowPos.REAR_LEFT) }; say("sab darwaze band kar do") { !c.body.doorsOpen }
        // On the road the car keeps its doors shut, and says why.
        ivi.m.vehicle.accept(c.copy(gear = Gear.D, speedKmh = 60)); settle()
        say("open the boot") { !c.body.trunkOpen }; say("दरवाज़ा खोलो") { !c.body.doorsOpen }; say("open my window a little") { c.windows.of(WindowPos.FRONT_LEFT) > 0f }; say("close it") { with(c.windows) { maxOf(fl, fr, rl, rr) } == 0f }
        ivi.m.vehicle.accept(c.copy(gear = Gear.P, speedKmh = 0)); settle()
    }

    @Test fun `a petrol car from the first word to the last`() {
        start(Garage.Kind.PETROL); val v = ivi.m.vehicle; v.setBattery(50f); both()
        say("pop the bonnet", Tab.CAR, Shot.BONNET) { c.body.bonnetOpen }; say("bonnet band karo", Tab.CAR) { !c.body.bonnetOpen }
        say("open the petrol cap", Tab.CAR, Shot.FUEL) { c.body.fuelFlapOpen }; say("फ्यूल फ्लैप बंद करो", Tab.CAR) { !c.body.fuelFlapOpen }
        say("petrol kitna bacha hai") { "50" in it || "25" in it }; say("how far can I go on this tank") { "337" in it || "338" in it }
        say("what fuel does it take") { "petrol" in it.lowercase() }; say("how big is the fuel tank") { "50" in it }
        say("petrol is 104 rupees a litre") { ivi.fuelPrice == 104f }
        say("open the charge port") { "doesn't have" in it }; say("charging shuru karo") { !c.energy.charging && ("petrol" in it.lowercase() || "doesn't" in it) }; say("open the front boot") { !c.body.frunkOpen }
        say("the engine is overheating") { "coolant" in it }; say("petrol kaise bhare") { "octane" in it }; say("can I charge it at home") { "never needs charging" in it }; say("what happens if I run out of petrol") { "five litres" in it }
        say("is this an electric car") { "petrol" in it }; say("what engine oil should I use") { Regex("\\d").containsMatchIn(it) }
        say("what is the battery range") { "km" in it || "kilomet" in it }
        done("petrol")
    }

    @Test fun `an electric car from the first word to the last`() {
        start(Garage.Kind.ELECTRIC); val v = ivi.m.vehicle; v.setBattery(50f); both()
        say("open the front boot", Tab.CAR, Shot.BONNET) { c.body.frunkOpen }; say("front boot band karo", Tab.CAR) { !c.body.frunkOpen }; say("pop the bonnet", Tab.CAR, Shot.BONNET) { c.body.frunkOpen }; say("बोनट बंद करो", Tab.CAR) { !c.body.frunkOpen }
        say("charging port kholo", Tab.CAR, Shot.FUEL) { c.body.chargePortOpen }; say("close the charging flap", Tab.CAR) { !c.body.chargePortOpen }
        say("battery kitni hai") { "50" in it }; say("how far can I go") { "220" in it }; say("start charging") { !c.energy.charging && ("port" in it || "plug" in it.lowercase() || "cable" in it) }
        v.connect(fast = false); settle(); say("is it charging") { "harging" in it }; say("charging kab poori hogi") { "hour" in it || "minute" in it }
        say("only charge up to 80 percent") { c.energy.chargeLimit == 80 }; say("use 10 amps for charging") { c.energy.amps == 10 }; say("चार्जिंग रोको") { !c.energy.charging }; say("charge again") { c.energy.charging }
        say("raat 11 baje charging shuru karna") { c.energy.startAt == 1380 }; say("forget the charging timer") { c.energy.startAt == null }
        say("I leave at 7 in the morning, have the car ready") { c.energy.readyAt == 420 }; say("electricity costs 9 rupees per unit") { ivi.unitPrice == 9f }; say("charging ka kharcha kitna hoga") { "rupee" in it }
        v.disconnect(); settle(); say("turn on one pedal driving") { c.energy.regen == 3 }; say("set regen to low") { c.energy.regen == 1 }; say("turn the power outlet on") { c.energy.powerOut }; say("power outlet band karo") { !c.energy.powerOut }
        say("rear right seat heating on", Tab.SEATS) { c.comfort.heatRear[2] > 0 }; say("rear seat heating off", Tab.SEATS) { c.comfort.heatRear.all { h -> h == 0 } }
        say("how much petrol is left") { "50" in it || "electric" in it }; say("open the fuel flap") { !c.body.fuelFlapOpen }; say("which engine oil does it need") { "no engine" in it }
        say("the car is overheating") { "shade" in it }; say("how do I refuel") { "electric" in it }; say("ghar pe charge kaise kare") { "16 ampere" in it }; say("what if the battery runs empty") { "flatbed" in it }; say("is the front boot open") { "front boot is closed" in it }
        say("is this an electric car") { "electric" in it }; say("how long does fast charging take") { "21" in it || "minute" in it || "min" in it }; say("what connector does it use") { "CCS" in it }
        v.setBattery(5f); settle(); say("battery low hai kya") { "5" in it }
        done("electric")
    }

    private fun done(car: String) { File("build/whole-$car.txt").writeText("$n said, $bad wrong\n$log"); assertTrue("$bad of $n went wrong\n" + log.lines().filter { it.startsWith("BAD") }.joinToString("\n"), bad == 0) }
}
