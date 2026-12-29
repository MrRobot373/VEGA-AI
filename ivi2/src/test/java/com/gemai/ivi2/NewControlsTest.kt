package com.gemai.ivi2

import android.view.ViewGroup
import android.webkit.WebView
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import com.gemai.gemcar.HeadlightMode
import com.gemai.gemcar.Seats
import com.gemai.gemcar.WiperMode
import com.gemai.gemcar.Zone
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Music
import com.gemai.ivi2.core.Shot
import com.gemai.ivi2.core.Tab
import com.gemai.ivi2.core.Tube
import com.gemai.ivi2.ui.WiperScene
import com.gemai.ivi2.ui.keyIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowWebView
import java.util.concurrent.TimeUnit

/** Wipers, seats, fog lamps, mood colours, the offline music library and the key for Gem AI. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class NewControlsTest {
    private lateinit var ivi: Ivi
    private fun say(text: String) { ivi.m.voice.handle(text); repeat(4) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(200, TimeUnit.MILLISECONDS) } }
    private val reply get() = ivi.m.voice.reply!!.en

    @Before fun unit() { Ivi.forget(); Calls.live.clear(); ivi = Ivi.get(ApplicationProvider.getApplicationContext()); ivi.visible = true
        for (i in 0 until 100) { ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); if (ivi.m.hasLocalMusic) break; Thread.sleep(20) } }

    @Test fun `wipers show themselves, also by voice`() {
        say("turn on the wipers"); assertEquals(Tab.CAR to Shot.WIPE, ivi.tab to ivi.shot)
        ivi.open(Tab.CLIMATE); say("wash the windscreen"); assertEquals(Shot.WIPE, ivi.shot)
    }

    @Test fun `every wiper setting moves in its own way and a wash ends by itself`() {
        fun moving(mode: WiperMode, wash: Int, seconds: Float, w: WiperScene = WiperScene().also { it.step(WiperMode.OFF, 0, 0, .01f) }): Boolean { var m = false; repeat((seconds * 60).toInt()) { m = w.step(mode, wash, 0, 1 / 60f) }; return m }
        assertFalse(moving(WiperMode.OFF, 0, 1f)); for (m in listOf(WiperMode.AUTO, WiperMode.LOW, WiperMode.HIGH)) assertTrue(m.name, moving(m, 0, 20f))
        val w = WiperScene(); w.step(WiperMode.OFF, 0, 0, .01f)
        assertTrue("washing", moving(WiperMode.OFF, 1, 3f, w)); assertFalse("dry and parked again", moving(WiperMode.OFF, 1, 15f, w))
    }

    @Test fun `front and rear fog lamps are two things and need the low beams`() {
        val m = ivi.m; m.setHeadlights(HeadlightMode.OFF)
        ivi.setFog(true, true); assertTrue(ivi.frontFog); assertFalse(ivi.rearFog); assertEquals(Shot.FRONT, ivi.shot); assertEquals(HeadlightMode.ON, m.car.lights.headlights)
        ivi.setFog(false, true); assertTrue(ivi.rearFog); assertEquals(Shot.REAR, ivi.shot)
        ivi.setFog(true, false); assertFalse(ivi.frontFog); assertTrue(ivi.rearFog)
        say("turn off the headlights"); assertFalse("no fog lamp without headlights", ivi.rearFog)
    }

    @Test fun `seats go up and down, forward and back, and lean, by hand and by voice`() {
        val m = ivi.m; assertTrue(m.has("seat_height"))
        say("move the driver seat up"); assertTrue(m.car.seats.driverHeight > Seats.HEIGHT_START); assertEquals(Tab.SEATS to Shot.SIDE, ivi.tab to ivi.shot)
        say("set front passenger seat height to 50%"); assertEquals(.5f, m.car.seats.passengerHeight, .001f); assertEquals(Shot.SIDEP to Zone.PASSENGER, ivi.shot to ivi.seat)
        say("ड्राइवर की सीट नीचे करो"); assertEquals(Seats.HEIGHT_START, m.car.seats.driverHeight, .001f)
        m.setSeat(0, recline = 9f); assertEquals(Seats.RECLINE_MAX, m.car.seats.driverRecline, .001f)
    }

    @Test fun `heated steering shows on the climate page`() { say("turn on steering wheel heating"); assertEquals(Tab.CLIMATE to Shot.CABIN, ivi.tab to ivi.shot); assertTrue(ivi.m.car.comfort.steeringHeat) }

    @Test fun `one, two or flowing mood colours`() {
        val m = ivi.m
        say("set ambient lighting colour to blue"); assertNull(m.car.mood.doors); val blue = m.car.mood.rgb
        say("set door lighting colour to red"); assertEquals(blue, m.car.mood.rgb); assertTrue(m.car.mood.doors != null && m.car.mood.doors != blue)
        say("make the mood light multicolour"); assertTrue(reply, m.car.mood.flow)
        m.toggleMood(); m.toggleMood(); assertTrue("off and on again keeps the colours", m.car.mood.flow)
        say("set ambient lighting colour to blue"); assertFalse(m.car.mood.flow); assertNull(m.car.mood.doors)
        say("set ambient lighting brightness to 50%"); assertEquals(.5f, ivi.moodLevel, .001f)
    }

    // ---- music without internet

    @Test fun `songs come with the app, each with its file and cover`() {
        val a = ivi.app.assets; assertTrue(ivi.music.included.size >= 10)
        for (t in ivi.music.included) { assertTrue(t.title, a.open(t.asset!!).use { it.available() } > 500_000); a.open(t.asset!!.replace(".ogg", ".webp")).close(); assertTrue(t.durationMs > 60_000) }
        assertEquals(3, ivi.music.albums.size)
    }

    @Test fun `playing on with the screen off is allowed to the app`() {
        val p = ivi.app.packageManager.getPackageInfo(ivi.app.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions!!
        assertTrue(android.Manifest.permission.WAKE_LOCK in p)
    }

    @Test fun `an album plays to its end, shuffled every song has one turn, and repeat has three states`() {
        val m = ivi.m; val mu = ivi.music; mu.page = Music.Page.ALBUMS; mu.inside = mu.albums.first().name; val l = mu.shown; assertTrue(l.size in 2 until m.library.size)
        mu.play(l[0]); assertEquals(l[0], m.songIndex); m.skip(1); assertEquals(l[1], m.songIndex); m.skip(-1); m.skip(-1); assertEquals("round to the last of the album", l.last(), m.songIndex)
        m.repeatAll = false; assertNull(m.songAt(1)); m.repeatAll = true; assertEquals(l.first(), m.songAt(1))
        mu.mode("shuffle", true); val heard = (l.indices).map { m.songIndex.also { m.skip(1) } }; assertEquals(l.toSet(), heard.toSet())
        m.repeatOne = false; m.repeatAll = true; mu.nextRepeat(); assertTrue(m.repeatOne); mu.nextRepeat(); assertFalse(m.repeatOne || m.repeatAll); mu.nextRepeat(); assertTrue(m.repeatAll && !m.repeatOne)
    }

    @Test fun `search and liked songs`() {
        val mu = ivi.music; mu.query = "naseem"; assertEquals(1, mu.shown.size); mu.like(mu.shown[0]); mu.query = ""; mu.page = Music.Page.LIKED; assertEquals(1, mu.shown.size)
        assertTrue("kept for the next start", "Naseem" in ivi.text("liked"))
        assertEquals("", ivi.play("indian moods", null, "song").on); assertTrue(ivi.m.library[ivi.m.songIndex].local!!.album == "Indian moods")
    }

    // ---- YouTube's picture

    @Test fun `the player has a height of its own, and says when no picture comes`() {
        ShadowWebView.setCurrentWebViewPackage(PackageInfo().apply { packageName = "com.google.android.webview" })
        val t = ivi.tube; t.pretend(listOf(Tube.Video("abcdefghijk", "A song", "Someone", "3:00")), 0)
        val p: WebView = t.player; assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, p.layoutParams.height); assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, p.layoutParams.width)
        t.seen(1280, 720, 60, 443); assertFalse(t.noPicture); repeat(3) { t.seen(1280, 720, 90, 0) }; assertTrue(t.noPicture); t.seen(1280, 720, 120, 443); assertFalse(t.noPicture)
    }

    @Test fun `a key is found in what was pasted or read from a file`() {
        val k = "nvapi-" + "x1Y_".repeat(15); assertEquals(k, keyIn("  key = $k \n")); assertEquals(k, keyIn("My key:\r\n$k\r\nkeep it safe")); assertNull(keyIn("no key here"))
    }

    @Test fun `the page for Gem AI is where the no-key answer sends the driver`() { say("switch to AI mode"); assertTrue(reply, "Settings, Gem AI" in reply) }
}
