package com.gemai.ivi2

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.webkit.WebView
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gemai.demoui.platform.Contact
import com.gemai.gemcar.WindowPos
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Maps
import com.gemai.ivi2.core.Shot
import com.gemai.ivi2.core.Tab
import com.gemai.ivi2.core.Tube
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowWebView
import org.robolectric.util.ReflectionHelpers
import java.util.concurrent.TimeUnit

/** From the words to what happens: the whole way through Gem, on a unit with a SIM, Google Maps and YouTube's player. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class SpokenTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private lateinit var ivi: Ivi

    @Before fun unit() {
        Ivi.forget(); Calls.live.clear()
        ivi = Ivi.get(app); ivi.visible = true
        ReflectionHelpers.callInstanceMethod<Any>(ivi.m, "setContacts", ReflectionHelpers.ClassParameter.from(List::class.java, listOf(Contact("Mummy", "+91 98000 00001", true), Contact("Priya Mehta", "+91 98000 00002"))))
        val t = app.getSystemService(TelecomManager::class.java); val line = PhoneAccountHandle(ComponentName("sim", "sim"), "1")
        shadowOf(t).setDefaultDialerPackage(app.packageName)
        shadowOf(app).grantPermissions(android.Manifest.permission.READ_PHONE_STATE, android.Manifest.permission.CALL_PHONE)
        t.registerPhoneAccount(PhoneAccount.builder(line, "SIM").setCapabilities(PhoneAccount.CAPABILITY_CALL_PROVIDER).build())
        ReflectionHelpers.callInstanceMethod<Any>(t, "enablePhoneAccount", ReflectionHelpers.ClassParameter.from(PhoneAccountHandle::class.java, line), ReflectionHelpers.ClassParameter.from(Boolean::class.javaPrimitiveType, true))
        ShadowWebView.setCurrentWebViewPackage(PackageInfo().apply { packageName = "com.google.android.webview" })
        shadowOf(app.packageManager).run {
            installPackage(PackageInfo().apply { packageName = Maps.PKG })
            @Suppress("DEPRECATION") addResolveInfoForIntent(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("google.navigation:q=x")), ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = Maps.PKG; name = "Maps" } })
        }
    }

    private fun say(text: String) { ivi.m.voice.handle(text); repeat(3) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(200, TimeUnit.MILLISECONDS) } }

    @Test fun `call mummy places a real call`() {
        say("Mummy ko call karo")
        assertEquals("+919800000001", shadowOf(app.getSystemService(TelecomManager::class.java)).lastOutgoingCall.address.schemeSpecificPart)
        assertEquals(Tab.PHONE, ivi.tab)
    }

    @Test fun `turn on youtube and play hanuman chalisa`() {
        say("turn on YouTube and play Hanuman Chalisa")
        assertEquals("Hanuman Chalisa", ivi.tube.query); assertEquals(Tube.State.SEARCHING, ivi.tube.state); assertEquals(Tab.MEDIA, ivi.tab)
        assertNull("nothing left this screen", shadowOf(app).nextStartedActivity)
    }

    @Test fun `take me to a place starts google maps`() {
        say("take me to Pune Airport")
        val i = shadowOf(app).nextStartedActivity
        assertEquals(Maps.PKG, i.`package`); assertTrue(i.dataString!!, i.dataString!!.startsWith("google.navigation:q=Pune%20Airport", ignoreCase = true))
        assertEquals(Tab.MAP, ivi.tab)
    }

    @Test fun `home is asked for before it is known`() {
        say("take me home")
        assertTrue(ivi.m.voice.reply!!.en, "home" in ivi.m.voice.reply!!.en && "save" in ivi.m.voice.reply!!.en.lowercase()); assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test fun `without any recogniser the microphone says so and lets go`() {
        shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        ivi.m.voice.start(); ivi.m.voice.tap()
        repeat(60) { if (ivi.m.voice.phase == com.gemai.demoui.voice.VoicePhase.LISTENING) { Thread.sleep(100); ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS) } }
        assertEquals("never stuck on Listening", com.gemai.demoui.voice.VoicePhase.IDLE, ivi.m.voice.phase)
        assertTrue(ivi.m.voice.lastError.orEmpty(), "can't hear" in ivi.m.voice.lastError.orEmpty())
    }

    @Test fun `the car moves and shows it`() {
        say("open my window to 70%"); assertEquals(.7f, ivi.m.car.windows.of(WindowPos.FRONT_LEFT), .001f); assertEquals(Tab.CAR to Shot.WR, ivi.tab to ivi.shot)
        say("एसी 19 पर करो"); assertEquals(19f, ivi.m.driverTemp); assertEquals(Tab.CLIMATE to Shot.CABIN, ivi.tab to ivi.shot)
        say("open the left windows"); assertTrue(ivi.m.car.windows.fr > 0 && ivi.m.car.windows.rl > 0); assertEquals(Tab.CAR to Shot.WL, ivi.tab to ivi.shot)
        say("turn on high beam"); assertTrue(ivi.m.car.lights.highBeam); assertEquals(Tab.LIGHTS, ivi.tab)
        say("open the sunroof"); assertTrue(ivi.m.car.body.sunroofOpen); assertEquals(Shot.TOP, ivi.shot)
    }

    private fun went(): String = generateSequence { shadowOf(app).nextStartedActivity }.mapNotNull { it.dataString }.lastOrNull().orEmpty()

    @Test fun trafficAndTollsAreRealMaps() {
        went(); say("show traffic"); assertTrue("layer=traffic" in went())
        say("navigate to Jaipur"); assertTrue("avoid" !in went()); say("avoid toll roads"); assertTrue(went().endsWith("&avoid=t")); assertEquals("Jaipur", ivi.maps.goingTo)
    }

    @Test fun theCarsModesAreNotGems() {
        say("show current drive mode"); assertEquals("status.drive_mode.get", ivi.m.voice.reply?.intent)
        say("आप किस मोड में हो"); assertTrue(ivi.m.voice.reply!!.text, "मोड में हूँ" in ivi.m.voice.reply!!.text)
        say("cancel navigation"); assertEquals("There's no route running.", ivi.m.voice.reply?.en)
    }

    /** What Gem says it did can be seen: the right page, the right part of it, the right picture. */
    @Test fun `every spoken change shows where it belongs`() {
        fun at(said: String, tab: Tab, shot: Shot, more: () -> Boolean = { true }) { ivi.touched(); ivi.open(Tab.PHONE); say(said); assertEquals(said, tab to shot, ivi.tab to ivi.shot); assertTrue(said, more()) }
        at("open the rear left door", Tab.CAR, Shot.TOP) { ivi.carPage == Ivi.CarPage.DOORS && ivi.m.doorOpen(WindowPos.REAR_LEFT) }
        at("close all doors", Tab.CAR, Shot.TOP) { !ivi.m.car.body.doorsOpen }
        at("open my window", Tab.CAR, Shot.WR) { ivi.carPage == Ivi.CarPage.WINDOWS }
        say("close all windows")
        at("wipers on low", Tab.CAR, Shot.WIPE) { ivi.carPage == Ivi.CarPage.WINDOWS }
        at("wipers on low", Tab.CAR, Shot.WIPE)
        say("wipers off")
        at("fold the mirrors", Tab.CAR, Shot.FRONT) { ivi.carPage == Ivi.CarPage.MORE && ivi.m.flag("foldMirrors") }
        at("turn on the cabin light", Tab.LIGHTS, Shot.CABIN) { ivi.lightsInside && ivi.cabinLight }
        at("turn on parking lights", Tab.LIGHTS, Shot.FRONT) { !ivi.lightsInside }
        at("find my car", Tab.CAR, Shot.FRONT) { ivi.flashing }
        at("show the car from above", Tab.CAR, Shot.TOP)
        at("set the passenger side to 24 degrees", Tab.CLIMATE, Shot.CABIN) { ivi.zonesApart && ivi.m.passengerTemp == 24f }
        ivi.touched(); say("set screen brightness to 50%"); assertEquals(Tab.SETTINGS to "screen", ivi.tab to ivi.page)
        ivi.touched(); say("show tyre pressure"); assertEquals(Tab.STATUS, ivi.tab)
    }
}
