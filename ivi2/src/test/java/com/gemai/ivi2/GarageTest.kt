package com.gemai.ivi2

import androidx.test.core.app.ApplicationProvider
import com.gemai.gemcar.CanMap
import com.gemai.gemcar.CarState
import com.gemai.gemcar.Gear
import com.gemai.gemcar.WindowPos
import com.gemai.gemcar.Zone
import com.gemai.gemvoice.Kind
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.Garage
import com.gemai.ivi2.core.Garage.Kind.ELECTRIC
import com.gemai.ivi2.core.Garage.Kind.PETROL
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Shot
import com.gemai.ivi2.core.Tab
import com.gemai.ivi2.core.Watch
import com.gemai.ivi2.ui.Pics
import com.gemai.ivi2.ui.charging
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** One app, two cars, and every client's own list of options: buttons, Gem, warnings and the manual follow it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class GarageTest {
    private lateinit var ivi: Ivi
    private val g get() = ivi.garage
    private val car: CarState get() = ivi.m.vehicle.state.value
    private fun say(text: String): String { ivi.m.voice.stop(); ivi.m.voice.handle(text); repeat(4) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(200, TimeUnit.MILLISECONDS) }; return ivi.m.voice.reply!!.en }
    private fun unit() { Ivi.forget(); Calls.live.clear(); ivi = Ivi.get(ApplicationProvider.getApplicationContext()); ivi.visible = true; ShadowLooper.idleMainLooper(400, TimeUnit.MILLISECONDS) }
    private fun electric() = ivi.fit(fresh = true) { g.kind = ELECTRIC }
    private fun manual() = ivi.m.manual.joinToString("\n") { it.title + "\n" + it.body }

    @Before fun start() = unit()

    @Test fun `it starts as the petrol car and changes over and back`() {
        assertEquals(PETROL, g.kind); assertFalse(ivi.m.spec.electric); assertTrue(car.energy.fuel); assertTrue("petrol" in say("is this car petrol or electric"))
        electric(); assertTrue(ivi.m.spec.electric); assertFalse(car.energy.fuel); assertEquals("GMS SE EV", ivi.m.profile.name); assertEquals(Shot.HERO, ivi.shot)
        assertTrue("electric" in say("is this car petrol or electric")); assertEquals(440, car.energy.fullRangeKm); assertEquals(60f, car.energy.kwh)
        assertTrue("the laptop car knows it", ivi.m.vehicleId in CanMap.CARS)
        // Switched off and on again: still the electric one.
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS); unit(); assertEquals(ELECTRIC, g.kind); assertTrue(ivi.m.spec.electric)
        ivi.fit(fresh = true) { g.kind = PETROL }; assertFalse(ivi.m.spec.electric); assertTrue("petrol" in say("is this car petrol or electric"))
    }

    @Test fun `each car opens what it has`() {
        say("open the bonnet"); assertTrue(car.body.bonnetOpen); assertEquals(Tab.CAR to Shot.BONNET, ivi.tab to ivi.shot); say("open the fuel flap"); assertTrue(car.body.fuelFlapOpen); assertEquals(Ivi.CarPage.ENERGY, ivi.carPage)
        assertTrue(say("open the charge port").contains("doesn't have"))
        electric(); assertFalse("a new car stands closed", car.body.bonnetOpen || car.body.fuelFlapOpen)
        assertTrue("front boot" in say("open the bonnet")); assertTrue(car.body.frunkOpen); assertFalse(car.body.bonnetOpen); assertEquals(Shot.BONNET, ivi.shot); say("close the front boot"); assertFalse(car.body.frunkOpen)
        say("open the charge port"); assertTrue(car.body.chargePortOpen); assertEquals(Tab.CAR to Shot.FUEL, ivi.tab to ivi.shot); assertEquals(Ivi.CarPage.ENERGY, ivi.carPage)
        assertTrue("charge port" in say("open the fuel flap"))
    }

    @Test fun `charging from the cable to the last percent`() {
        electric(); val v = ivi.m.vehicle; v.setBattery(40f); assertEquals("Not plugged in", charging(car.energy))
        v.connect(fast = false); assertTrue(charging(car.energy), charging(car.energy).startsWith("Charging at 11 kW, 2 h 4")); assertEquals(Shot.PACK, ivi.energyShot())
        say("charge to 60 percent"); assertEquals(60, car.energy.chargeLimit); var min = 0; while (car.energy.charging && min < 600) { v.tick(60f); min++ }; assertEquals(60f, car.energy.batteryPct, .01f); assertTrue("$min minutes", min in 55..75); assertEquals("Charged to 60%", charging(car.energy))
        assertTrue("Unplug" in (v.drive(Gear.D, 20) as com.gemai.gemcar.Outcome.Refused).reason); v.disconnect(); assertFalse(car.body.chargePortOpen); v.setBattery(30f)
        say("charge at 11 at night"); v.connect(fast = false); assertEquals("Plugged in, starts at 11 PM", charging(car.energy)); assertFalse(car.energy.charging)
    }

    @Test fun `what a client leaves out is gone everywhere`() {
        electric()
        for (o in listOf("sunroof", "glovebox", "fold_mirrors", "steering_heat", "front_fog", "power_out", "regen", "timer", "boot")) ivi.fit { g.put(o, false) }
        for (q in listOf("open the sunroof", "open the glovebox", "fold the mirrors", "turn on the heated steering wheel", "turn on the front fog lights", "open the boot")) { val a = say(q); assertTrue("$q → $a", "doesn't have" in a || "no " in a); assertEquals(q, Kind.UNSUPPORTED, ivi.m.voice.reply!!.kind) }
        assertFalse(car.body.sunroofOpen || car.body.trunkOpen || car.comfort.steeringHeat || ivi.frontFog || ivi.m.flag("glovebox") || ivi.m.flag("foldMirrors"))
        val book = manual(); for (w in listOf("Sunroof", "Front fog lights", "Steering wheel heating", "Power from the car", "One pedal", "Charge later")) assertFalse("$w is still in the manual", w in book)
        assertFalse("{" in book || "}" in book)
        ivi.fit { g.put("sunroof", true) }; say("open the sunroof"); assertTrue(car.body.sunroofOpen); assertTrue("Sunroof" in manual())
        assertTrue(g.changed); ivi.fit { g.reset() }; assertFalse(g.changed); say("open the boot"); assertTrue(car.body.trunkOpen)
    }

    @Test fun `every option of both cars goes off and on again, one by one and all at once`() {
        for (k in Garage.Kind.entries) { ivi.fit(fresh = true) { g.kind = k }; val mine = Garage.OPTIONS.filter { it.only == null || it.only == k }
            for (o in mine) { val was = g.has(o.id); ivi.fit { g.put(o.id, !was) }; assertEquals("${k.title} ${o.id}", !was, g.has(o.id)); ivi.fit { g.put(o.id, was) }; assertEquals(was, g.has(o.id)) }
            ivi.fit { mine.forEach { g.put(it.id, false) } }; assertTrue(mine.none { g.has(it.id) }); assertFalse("{" in manual()); assertTrue(say("how much range is left"), "km" in say("how much range is left") || "kilomet" in say("how much range is left"))
            for (f in Garage.FIGURES) assertEquals(f.id, f.start, g.figure(f.id)); ivi.fit { g.reset() } }
    }

    @Test fun `taking an option away switches it off`() {
        val m = ivi.m; m.changeSetting("glovebox", true); m.changeSetting("foldMirrors", true); ivi.setFog(true, true); m.setSeatVent(Zone.DRIVER, 2); m.setMoodColours(0xFF0000, 0x00FF00, false); m.vehicle.setTemperature(Zone.PASSENGER, 26f)
        for (o in listOf("glovebox", "fold_mirrors", "front_fog", "seat_vent", "mood_two", "zones")) ivi.fit { g.put(o, false) }
        assertFalse(m.flag("glovebox") || m.flag("foldMirrors") || ivi.frontFog); assertEquals(0, car.comfort.ventDriver); assertEquals(null, car.mood.doors); assertEquals(car.climate.driverTemp, car.climate.passengerTemp)
        m.driverTemp = 24f; assertEquals("one temperature for both", 24f, car.climate.passengerTemp); assertFalse(ivi.zonesApart)
    }

    @Test fun `name and figures reach Gem and the manual`() {
        electric(); ivi.fit { g.name = "GMS City EV" }; ivi.fit { g.put("kwh", 40) }; ivi.fit { g.put("range", 300) }
        assertEquals("GMS City EV", ivi.m.profile.name); assertTrue(say("what is my range"), "300 km" in say("what is my range")); val book = manual(); assertTrue("40 kWh usable" in book && "up to 300 km" in book && "GMS City EV" in book); assertFalse("GMS SE EV" in book)
        ivi.fit(fresh = true) { g.kind = PETROL }; assertEquals("the petrol car keeps its own name", "GMS SE PET", ivi.m.profile.name); ivi.fit { g.put("tank", 60) }; assertTrue("Fuel tank | 60 L" in manual()); assertTrue("60 litres" in say("what is the fuel tank capacity"))
        ivi.fit(fresh = true) { g.kind = ELECTRIC }; assertEquals("GMS City EV", ivi.m.profile.name)
    }

    @Test fun `both manuals speak of this screen`() {
        for (k in Garage.Kind.entries) { ivi.fit(fresh = true) { g.kind = k }; val book = manual(); assertTrue(ivi.m.manual.size > 40)
            for (w in listOf("Settings,", "bottom bar", "cabin view", "car view", "front trunk", "{", "demo")) assertFalse("$w in the ${k.title} manual", w in book)
            assertTrue(say("how do I open the bonnet").isNotBlank()) }
    }

    @Test fun `Gem speaks up about the battery, the route and the end of charging, and not about sensors that aren't there`() {
        val eyes = { Watch.Eyes({ true }, { null }, { 200 }) }; val ev = CarState(gear = Gear.D, speedKmh = 40); fun CarState.at(p: Float, fuel: Boolean = false) = copy(energy = energy.copy(batteryPct = p, fuel = fuel))
        fun told(c: CarState, km: Int? = null) = eyes().let { e -> var s: Watch.Sight? = null; for (t in 0L..8000L step 500) s = s ?: e.see(c, t, km); s }
        assertTrue("find a charger" in told(ev.at(12f))!!.en); assertTrue("petrol pump" in told(ev.at(12f, true))!!.en); assertEquals(null, told(ev.at(50f)))
        assertTrue("300 kilometres to go" in told(ev.at(50f), 300)!!.en); assertEquals("enough for it", null, told(ev.at(50f), 100))
        assertTrue("finished" in told(CarState(energy = ev.energy.copy(batteryPct = 90f, plugged = true)))!!.en)
        assertTrue("front boot is still open" in told(ev.at(80f).copy(body = ev.body.copy(frunkOpen = true)))!!.en)
        ivi.fit { g.put("tpms", false); g.put("belts", false) }; assertFalse(ivi.watch.eyes.let { Watch.What.TYRE in ivi.watch.offered() || Watch.What.BELT in ivi.watch.offered() }); assertFalse("a petrol car isn't charged", Watch.What.CHARGED in ivi.watch.offered())
    }

    @Test fun `warnings name what is low`() {
        ivi.m.vehicle.setBattery(8f); assertTrue(car.warnings.toString(), "Fuel very low" in car.warnings); electric(); ivi.m.vehicle.setBattery(8f); assertTrue("Battery very low" in car.warnings)
    }

    @Test fun `every picture of both cars is in the app`() {
        val app = ivi.app; for (fuel in listOf(true, false)) { Pics.loadNow(app, Pics.all(fuel)); for (n in Pics.all(fuel)) assertNotNull("look/$n.webp", Pics.get(n)) }; Pics.forget(Pics.own(false))
    }

    @Test fun `the back seats warm when they can`() {
        assertFalse(g.has("rear_heat")); electric(); assertTrue(g.has("rear_heat")); say("rear left seat heating on"); assertTrue(car.comfort.heatRear.toString(), car.comfort.heatRear[0] > 0); assertEquals(Tab.SEATS to Shot.BELTS, ivi.tab to ivi.shot); assertTrue(ivi.rearSeats)
        ivi.fit { g.put("rear_heat", false) }; assertEquals(listOf(0, 0, 0), car.comfort.heatRear); assertFalse(ivi.rearSeats)
    }

    @Test fun `prices stay and are used`() {
        electric(); ivi.m.vehicle.setBattery(40f); say("electricity is 8 rupees a unit"); assertEquals(8f, ivi.unitPrice); assertTrue("264 rupees" in say("how much will charging cost")); unit(); assertEquals(8f, ivi.unitPrice)
    }

    @Suppress("unused") private val places = WindowPos.entries
}
