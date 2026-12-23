package com.gemai.ivi2

import android.app.Application
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gemai.ivi2.core.CallPhase
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.Frame
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.LiveCall
import com.gemai.ivi2.core.Tab
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWindowManagerImpl

/** The rail, the panel and calls over another app: the windows open, carry the right things, and go away. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class FrameTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private lateinit var ivi: Ivi

    private fun settle() { repeat(3) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper() } }
    /** Where our windows are: (right or left edge, top, width, height). */
    private fun windows(): Set<List<Int>> {
        val w = Shadow.extract<ShadowWindowManagerImpl>(app.getSystemService(WindowManager::class.java)).views
        return w.filter { (it.layoutParams as WindowManager.LayoutParams).title == "Gem IVI" }.map { v: View -> (v.layoutParams as WindowManager.LayoutParams).let { listOf(it.x, it.y, it.width, it.height) } }.toSet()
    }

    @Before fun fresh() {
        Ivi.forget(); Calls.live.clear(); com.gemai.demoui.platform.Notifications.incoming = null
        ShadowSettings.setCanDrawOverlays(true)
        ivi = Ivi.get(app); ivi.visible = true
        Frame(ivi).watch(MainScope()); settle()
    }
    @org.junit.After fun leave() { ivi.keep("rail", true); ivi.visible = true; settle() }
    private val rail = listOf(0, 0, 104, 720); private val panel = listOf(104, 84, 348, 552)

    @Test fun `the rail follows over other apps and leaves with them`() {
        assertEquals("nothing floats over our own screen", emptySet<Any>(), windows())
        ivi.visible = false; settle(); assertEquals(setOf(rail), windows())
        ivi.open(Tab.CLIMATE); settle(); assertEquals(setOf(rail, panel), windows())
        ivi.open(Tab.CLIMATE); settle(); assertEquals("the same button closes it", setOf(rail), windows())
        ivi.railHidden = true; settle(); assertTrue(windows().single()[2] == 40)
        ivi.visible = true; settle(); assertEquals(emptySet<Any>(), windows())
    }

    @Test fun `a call opens over any app, also with the rail tucked away or switched off`() {
        ivi.visible = false; ivi.railHidden = true; ivi.keep("rail", false); settle(); assertEquals(emptySet<Any>(), windows())
        val c = LiveCall("a", "Mummy", "9800000001", CallPhase.RINGING)
        Calls.live.add(c); ivi.ringing(c); settle(); assertEquals(setOf(rail, panel), windows())
        Calls.live.clear(); ivi.callsOver(); settle(); assertEquals(emptySet<Any>(), windows())
    }
}
