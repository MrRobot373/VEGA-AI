package com.gemai.ivi2

import androidx.test.core.app.ApplicationProvider
import com.gemai.demoui.platform.Contacts
import com.gemai.gemcar.HeadlightMode
import com.gemai.gemcar.WindowPos
import com.gemai.gemcar.Zone
import com.gemai.gemvoice.Kind
import com.gemai.gemvoice.Reply
import com.gemai.ivi2.core.CallPhase
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.From
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.LiveCall
import com.gemai.ivi2.core.Maps
import com.gemai.ivi2.core.Shot
import com.gemai.ivi2.core.Tab
import com.gemai.ivi2.core.Tube
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The second look's own rules: what shows when, calls, videos and maps. The commands themselves are tested in :gemvoice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class IviTest {
    private lateinit var ivi: Ivi
    @Before fun fresh() { Ivi.forget(); Calls.live.clear(); ivi = Ivi.get(ApplicationProvider.getApplicationContext()); ivi.visible = true }

    /** What the voice does: hear, act on the car, answer. */
    private fun said(text: String = "", r: Reply = Reply("ok", "ok", kind = Kind.ACTION), act: () -> Unit) { ivi.intercept(text); act(); ivi.m.syncCar(); ivi.show(r) }

    @Test fun `the picture follows whatever a command moved`() {
        val v = ivi.m.vehicle
        fun check(tab: Tab, shot: Shot, act: () -> Unit) { said(act = act); assertEquals(tab to shot, ivi.tab to ivi.shot) }
        check(Tab.CAR, Shot.WR) { v.setWindow(WindowPos.FRONT_LEFT, .7f) }          // the driver sits on the right
        check(Tab.CAR, Shot.WL) { v.setWindow(WindowPos.FRONT_RIGHT, .5f) }
        check(Tab.CAR, Shot.WL) { v.setWindow(WindowPos.REAR_LEFT, 1f) }
        check(Tab.CAR, Shot.TOP) { v.setDoorOpen(WindowPos.FRONT_LEFT, true) }
        check(Tab.CAR, Shot.REAR) { v.setTrunkOpen(true) }
        check(Tab.CAR, Shot.TOP) { v.setSunroofOpen(true) }
        check(Tab.LIGHTS, Shot.FRONT) { v.setHeadlights(HeadlightMode.ON) }
        check(Tab.LIGHTS, Shot.CABIN) { v.setMoodLight(true, 0x4D9DFF) }
        check(Tab.CLIMATE, Shot.CABIN) { v.setTemperature(Zone.DRIVER, 19f) }
        check(Tab.SEATS, Shot.SEAT) { v.setSeatVentilation(Zone.DRIVER, 2) }
        check(Tab.SEATS, Shot.SEATP) { v.setSeatHeat(Zone.PASSENGER, 1) }
    }

    @Test fun `an answer opens its own screen`() {
        said(r = Reply("a", "a", screen = "manual:Tyre pressure")) {}
        assertEquals(Tab.MANUAL, ivi.tab); assertEquals("Tyre pressure", ivi.manualQuery)
        said(r = Reply("a", "a", screen = "messages:Priya")) {}
        assertEquals(Tab.MESSAGES, ivi.tab); assertEquals("Priya", ivi.thread)
        said(r = Reply("a", "a", screen = "stay")) {}
        assertEquals("nothing moves for a plain answer", Tab.MESSAGES, ivi.tab)
    }

    @Test fun `a touch keeps the screen where the driver put it`() {
        ivi.open(Tab.CLIMATE)
        said { ivi.m.vehicle.setWindow(null, 1f) }
        assertEquals(Tab.CAR, ivi.tab)
        ivi.open(Tab.SEATS); ivi.settle(0)
        assertEquals(Tab.SEATS, ivi.tab)
    }

    @Test fun `yes and no are about the ringing phone`() {
        fun ring() { Calls.live.clear(); Calls.live.add(LiveCall("x", "Mummy", "1", CallPhase.RINGING)) }
        for (w in listOf("yes", "haan utha lo", "हाँ", "pick up", "ok answer")) { ring(); assertEquals(w, "ivi.answer", ivi.intercept(w)?.intent) }
        for (w in listOf("no", "nahi", "kaat do", "नहीं", "decline it", "don't answer")) { ring(); assertEquals(w, "ivi.reject", ivi.intercept(w)?.intent) }
        ring(); assertNull("a command is still a command", ivi.intercept("open the window"))
        Calls.live.clear(); assertNull("nothing rings", ivi.intercept("yes"))
    }

    @Test fun `nobody and nothing is invented`() {
        assertTrue(Contacts.demo.isEmpty()); assertTrue(ivi.m.contacts.isEmpty())
        assertEquals(From.NONE, ivi.now.from); assertNull(ivi.nowPlaying())
        assertFalse("no phone line in this unit", ivi.call("Mummy", "98000"))
        assertNotNull(ivi.notice)
        assertNull(ivi.eta())
        assertFalse("home is unknown until it is saved", ivi.navigate("home", null))
        assertFalse(ivi.navigate("stop", null))
    }

    @Test fun `youtube by voice`() {
        val list = (1..4).map { Tube.Video("abcdefghij$it", "Song $it", "Channel", "4:0$it") }
        assertNull(ivi.intercept("close youtube"))
        ivi.tube.pretend(list, 0)
        assertEquals(From.TUBE, ivi.now.from); assertEquals("Song 1 by Channel", ivi.nowPlaying())
        assertNull("only what is about the video", ivi.intercept("close the window"))
        ivi.intercept("play the third one"); assertEquals(2, ivi.tube.index)
        ivi.intercept("doosra wala chalao"); assertEquals(1, ivi.tube.index)
        assertNotNull(ivi.intercept("youtube band karo")); assertEquals(Tube.State.OFF, ivi.tube.state)
    }

    @Test fun `the results page is read as it is`() {
        val raw = "\"[[\\\"AETFvQonfV8\\\",\\\"श्री हनुमान चालीसा\\\",\\\"T-Series\\\",\\\"9:42\\\"],[\\\"bad\\\",\\\"x\\\",\\\"\\\",\\\"\\\"]]\""
        assertEquals(listOf(Tube.Video("AETFvQonfV8", "श्री हनुमान चालीसा", "T-Series", "9:42")), Tube.parse(raw))
        assertTrue(Tube.parse("null").isEmpty()); assertTrue(Tube.parse(null).isEmpty()); assertTrue(Tube.parse("\"oops\"").isEmpty())
    }

    @Test fun `the next turn is found however maps words it`() {
        Maps.parse("250 m · Turn left", "Dhole Patil Road", "4 min · 1.2 km · 7:46 pm", "")!!.let { assertEquals("250 m", it.main); assertEquals("Turn left Dhole Patil Road", it.road); assertEquals("4 min", it.minutes); assertEquals("1.2 km", it.distance); assertEquals("7:46 pm", it.arrival) }
        Maps.parse("1.4 km - NH 48", "1 hr 12 min · 58 km · 10:05 ETA", "", "")!!.let { assertEquals("1.4 km", it.main); assertEquals("NH 48", it.road); assertEquals("1 hr 12 min", it.minutes); assertEquals("58 km", it.distance); assertEquals("10:05", it.arrival) }
        assertNull(Maps.parse("", "", "", ""))
    }

    @Test fun `places are kept`() {
        ivi.maps.home = "Baner Road, Pune"
        Ivi.forget(); assertEquals("Baner Road, Pune", Ivi.get(ApplicationProvider.getApplicationContext()).maps.home)
    }
}
