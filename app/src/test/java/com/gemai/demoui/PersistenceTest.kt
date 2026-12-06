package com.gemai.demoui

import android.app.Application
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gemai.demoui.model.Cockpit
import com.gemai.demoui.model.CockpitStore
import com.gemai.demoui.platform.DeviceCaps
import com.gemai.gemcar.CarState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PersistenceTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    private fun settle() { repeat(3) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS) } }

    @Test fun stateSurvivesARestart() {
        val first = Cockpit(app)
        first.driverTemp = 23.5f
        first.setSeat(0, position = .6f, recline = .3f)
        first.changeSetting("doorsLocked", false)
        first.changeSetting("headlights", "On")
        first.moodRgb = 0x2E9F5B; first.moodOn = true
        first.setVol(30)
        first.profileName = "Asha"
        settle()

        val second = Cockpit(app)
        assertEquals(23.5f, second.driverTemp)
        assertEquals(.6f, second.seatPosition[0]); assertEquals(.3f, second.seatRecline[0])
        assertFalse(second.locked)
        assertEquals("On", second.pref("headlights"))
        assertTrue(second.moodOn); assertEquals(0x2E9F5B, second.moodRgb)
        assertEquals(30, second.volume)
        assertEquals("Asha", second.profileName)
    }

    @Test fun damagedDataFallsBackToDefaults() {
        assertEquals(CarState(), CockpitStore.carFromJson(JSONObject("""{"climate":"oops","seats":[9,"x"]}""")).copy(seats = CarState().seats))
        val c = CockpitStore.carFromJson(JSONObject("""{"seats":[9,-5,0,0]}"""))
        assertEquals(1f, c.seats.driverPosition); assertEquals(-.16f, c.seats.driverRecline)
        assertEquals(emptyMap<String, Any>(), CockpitStore.prefsFromJson(JSONObject("""{"notASetting":1}""")))
        assertEquals(mapOf("brightness" to 55f), CockpitStore.prefsFromJson(JSONObject("""{"brightness":55}""")))
    }

    @Test fun deviceCapsAreDetected() {
        val caps = DeviceCaps.detect(app)
        assertTrue(caps.androidVersion >= 9)
        assertTrue(caps.screenWidthPx > 0 && caps.screenHeightPx > 0)
        assertTrue(caps.tier in "ABC")
        assertTrue(caps.summary().startsWith("Android"))
    }
}
