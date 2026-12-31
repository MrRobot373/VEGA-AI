package com.gemai.ivi2

import android.app.Application
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gemai.gemcar.*
import com.gemai.gemcar.Turn
import com.gemai.ivi2.core.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** One sentence, many things; and what happens around getting in and leaving. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class ScenesTest {
    private lateinit var ivi: Ivi
    private val c get() = ivi.m.vehicle.state.value
    private fun idle(ms: Long = 200) = repeat(3) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS) }
    @Before fun unit() { Ivi.forget(); Calls.live.clear(); ivi = Ivi.get(ApplicationProvider.getApplicationContext<Application>()); ivi.visible = true; ivi.m.vehicle.setOccupied(0, true) }
    private fun say(t: String) { ivi.m.voice.handle(t); idle() }
    private val reply get() = ivi.m.voice.reply!!

    @Test fun `bonnet, fuel flap, glovebox and turn signals by voice, each in its picture`() {
        say("open the bonnet"); assertTrue(reply.en, c.body.bonnetOpen); assertEquals(Shot.BONNET, ivi.shot); say("is the bonnet open"); assertEquals("The bonnet is open.", reply.en); say("close the bonnet"); assertFalse(c.body.bonnetOpen)
        say("petrol ka dhakkan kholo"); assertTrue(reply.en, c.body.fuelFlapOpen); assertEquals(Shot.FUEL, ivi.shot); say("close the fuel flap"); assertFalse(c.body.fuelFlapOpen)
        say("open the glovebox"); assertEquals(Shot.GLOVE, ivi.shot); assertTrue(ivi.m.flag("glovebox")); say("fold the mirrors"); assertEquals(Shot.FRONT, ivi.shot); assertTrue(ivi.m.flag("foldMirrors"))
        say("turn on the left indicator"); assertEquals(reply.en, Turn.LEFT, c.lights.turn); say("right indicator on"); assertEquals(Turn.RIGHT, c.lights.turn); say("turn off the right indicator"); assertEquals(Turn.OFF, c.lights.turn)
        ivi.m.vehicle.roll(Gear.D, 30); say("open the bonnet"); assertFalse(c.body.bonnetOpen); assertTrue(reply.en, "Park" in reply.en)
    }
    @Test fun `twenty minutes of sleep and back again`() {
        val v = ivi.m.vehicle; v.setWindow(null, 1f); v.setTemperature(Zone.DRIVER, 21f); ivi.m.syncCar(); val before = c
        say("I want to sleep for 20 minutes"); assertTrue(reply.en, "20 minutes" in reply.en); assertNotNull(ivi.scenes.nap); assertFalse(c.windows.anyOpen); assertTrue(c.body.locked); assertTrue(c.climate.on); assertFalse("fresh air", c.climate.recirculate)
        assertTrue(c.seats.driverRecline > .4f); assertTrue(ivi.moodLevel < .2f); assertEquals(Scenes.Play.NAP, ivi.scenes.play)
        say("I'm awake"); assertNull(ivi.scenes.nap); assertTrue(reply.en, "rested" in reply.en); assertEquals(before.seats, c.seats); assertEquals(21f, c.climate.driverTemp); idle(2000); assertNull(ivi.scenes.play)
        ivi.m.vehicle.roll(Gear.D, 50); say("I want to sleep for 20 minutes"); assertNull(ivi.scenes.nap); assertTrue(reply.en, "road" in reply.en)
    }
    @Test fun `the nap ends by itself`() { say("wake me up in 10 seconds"); assertNotNull(ivi.scenes.nap); val n = ivi.scenes.nap!!; val real = System.currentTimeMillis(); while (System.currentTimeMillis() < n.until + 300 && System.currentTimeMillis() - real < 14_000) { Thread.sleep(200); idle(100) }; idle(1000); assertNull(ivi.scenes.nap); assertTrue(c.seats.driverRecline < .2f) }
    @Test fun `ready to go says what is still open`() {
        val v = ivi.m.vehicle; v.setTrunkOpen(true); v.setSeat(Zone.DRIVER, null, .45f); ivi.m.changeSetting("foldMirrors", true); say("let's go"); assertFalse(c.body.trunkOpen); assertFalse(ivi.m.flag("foldMirrors")); assertTrue(reply.en, "closed" in reply.en && "seat" in reply.en && "mirrors" in reply.en)
        v.setTyres(Tyres(rl = 1.7f)); say("chalo chalte hain"); assertTrue(reply.hi, "टायर" in reply.hi); assertEquals(com.gemai.gemvoice.nlu.Lang.HI, reply.lang)
    }
    @Test fun `the trip, only when somebody asks`() {
        say("trip summary"); assertTrue(reply.en, "haven't driven" in reply.en); ivi.m.vehicle.setTrip(Trip(42_000f, 3900f, 3900f, 96)); say("how was my drive")
        assertTrue(reply.en, reply.en.startsWith("You've driven 42 kilometres in 1 hour 5 minutes. That's 39 kilometres an hour on average, 96 at the fastest.")); say("how long have I been driving"); assertTrue(reply.en, "1 hour 5 minutes" in reply.en)
    }
    @Test fun `locking the empty car says goodbye and unlocking welcomes`() {
        val v = ivi.m.vehicle; val was = c; v.accept(c.copy(body = c.body.copy(locked = false))); val open = c; v.accept(c.copy(body = c.body.copy(locked = true), comfort = c.comfort.copy(occupied = List(5) { false }))); ivi.scenes.moved(open, c)
        assertEquals(Scenes.Play.LEAVE, ivi.scenes.play); assertTrue(ivi.scenes.title.startsWith("Goodbye")); idle(800); assertTrue("the mirrors fold", ivi.m.flag("foldMirrors")); idle(4000); assertTrue(ivi.scenes.asleep)
        val away = c; v.accept(c.copy(body = c.body.copy(locked = false))); ivi.scenes.moved(away, c); assertEquals(Scenes.Play.ARRIVE, ivi.scenes.play); idle(3000); assertNull(ivi.scenes.play); assertFalse(ivi.m.flag("foldMirrors")); assertNotNull(was)
    }
    @Test fun `the light show runs and leaves everything as it was`() {
        val before = c.lights to c.mood; say("start the light show"); assertEquals(Scenes.Play.SHOW, ivi.scenes.play); Thread.sleep(700); idle(400); say("stop"); assertNull(ivi.scenes.play); assertEquals(before.first, c.lights); assertEquals(before.second.on, c.mood.on)
        ivi.m.vehicle.roll(Gear.D, 40); say("light show"); assertNull(ivi.scenes.play); assertTrue(reply.en, "parked" in reply.en)
    }
    @Test fun `quiet for a sleeping child, and back`() { ivi.m.setVol(50); val f = c.climate.fan; say("the baby is sleeping"); assertTrue(ivi.m.volume <= 12); assertEquals(1, c.climate.fan); say("baccha uth gaya"); assertEquals(50, ivi.m.volume); assertEquals(f, c.climate.fan) }
    @Test fun `Gem asks, and a yes closes the window`() {
        val v = ivi.m.vehicle; v.setWindow(WindowPos.FRONT_RIGHT, 1f); v.setWeather(Weather(2)); ivi.m.syncCar()
        repeat(8) { ivi.watch.look(); idle(200) }; assertTrue(reply.en, "raining" in reply.en); assertEquals(2, reply.choices.size); say("haan"); assertFalse(c.windows.anyOpen); assertTrue(reply.en, "dry" in reply.en)
        ivi.m.voice.stop(); v.setWeather(Weather(0, .9f, .9f)); idle(3000); repeat(12) { ivi.watch.look(); idle(300) }; assertTrue(reply.en, "misting" in reply.en); ivi.m.voice.choose(0); idle(); assertTrue(c.climate.frontDefrost && c.climate.rearDefrost)
        v.setWeather(Weather()); ivi.watch.look(); assertFalse("off again once it is clear", c.climate.frontDefrost || c.climate.rearDefrost)
    }
}
