package com.gemai.ivi2

import android.app.Application
import android.content.Intent
import android.hardware.usb.UsbManager
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gemai.demoui.can.AdapterPort
import com.gemai.demoui.can.BenchCar
import com.gemai.demoui.can.PortRead
import com.gemai.demoui.can.adapter
import com.gemai.demoui.platform.CarLink
import com.gemai.gemcar.Gear
import com.gemai.gemcar.HeadlightMode
import com.gemai.gemcar.WindowPos
import com.gemai.gemcar.Windows
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Shot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** An adapter in this unit's USB port, and a well-behaved car on the other end of the wires. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi", shadows = [AdapterPort::class, PortRead::class])
class CarLinkTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val usb get() = app.getSystemService(UsbManager::class.java)
    private lateinit var ivi: Ivi

    private fun soon(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 6000
        while (System.currentTimeMillis() < end) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(25, TimeUnit.MILLISECONDS); if (ok()) return; Thread.sleep(20) }
        assertTrue("$what (adapter ${ivi.link.state}, set-up ${AdapterPort.last?.requests}, list ${ivi.link.lines.take(4).map { it.id + " " + it.words }})", ok())
    }

    @Before fun unit() { AdapterPort.last = null; Ivi.forget(); Calls.live.clear(); ivi = Ivi.get(app); ivi.visible = true; ivi.link.start(scope) }
    @After fun off() { car?.on = false; scope.cancel() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var car: BenchCar? = null
    private fun plug(candle: Boolean, allowed: Boolean = true): BenchCar {
        shadowOf(usb).addOrUpdateUsbDevice(if (candle) adapter(0x1D50, 0x606F, "canable2 gs_usb", false) else adapter(0x16D0, 0x117E, "CANable2 b158aa7", true), allowed)
        ivi.link.look(); soon("opened") { AdapterPort.last != null }
        return BenchCar(AdapterPort.last!!, candle).also { car = it }
    }
    private fun say(t: String) { ivi.m.voice.handle(t); ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS) }

    private fun drive(candle: Boolean) {
        ivi.m.vehicle.setWindow(WindowPos.REAR_LEFT, .4f)
        val c = plug(candle); soon("adapter ready") { ivi.link.state == CarLink.State.ON }
        c.alive(); soon("the car got everything") { ivi.link.state == CarLink.State.LINKED && !c.needs }
        assertEquals("the car now stands like the screen", .4f, c.state.car.windows.rl); assertEquals(ivi.m.vehicle.state.value.climate, c.state.car.climate)
        c.got.clear()
        say("open the left windows"); soon("left windows") { c.state.car.windows == Windows(fr = 1f, rl = 1f) }
        say("turn on the headlights"); soon("lights") { c.state.car.lights.headlights == HeadlightMode.ON }
        say("rear fog light on karo"); soon("fog") { "rearFog" in c.state.on }
        say("open the boot"); soon("boot") { c.state.car.body.trunkOpen }
        assertTrue("nothing repeated needlessly: ${c.got}", c.got.count { it.id == 0x2C0 } == 1)
        // By hand at the car: its door opens, and the screen shows it.
        c.state = c.state.copy(car = c.state.car.copy(body = c.state.car.body.copy(locked = false, openDoors = setOf(WindowPos.FRONT_LEFT)))); c.report(0x2B4); c.report(0x2B0)
        soon("the screen follows the car") { ivi.m.vehicle.state.value.body.openDoors == setOf(WindowPos.FRONT_LEFT) && !ivi.m.vehicle.state.value.body.locked }
        assertEquals(Shot.TOP, ivi.shot); assertEquals("2B0", c.run { ivi.link.lines.first().id.replace("6B0", "2B0") })
        c.state = c.state.copy(car = c.state.car.copy(gear = Gear.D, speedKmh = 40)); c.report(0x210); soon("driving") { ivi.m.car.speedKmh == 40 }
    }

    @Test fun `slcan adapter, voice to car and back`() { drive(false); assertEquals("C\rS6\rO\r", car!!.speed) }

    @Test fun `candleLight adapter, voice to car and back`() {
        drive(true)
        val r = AdapterPort.last!!.requests
        assertEquals(listOf("41 0 1 0 EFBE0000", "C1 4 0 0", "41 2 0 0 0000000000000000", "41 1 0 0", "41 2 0 0 0100000000000000"), listOf(r[0], r[1].take(8), r[2], r[3].take(8), r[4]))
    }

    @Test fun `asks once, and an unplugged adapter is noticed`() {
        val d = adapter(0x1D50, 0x606F, "canable2 gs_usb", false)
        shadowOf(usb).addOrUpdateUsbDevice(d, false); ivi.link.look(); assertEquals(CarLink.State.ASK, ivi.link.state)
        shadowOf(usb).addOrUpdateUsbDevice(d, true); ivi.link.look(); soon("ready") { ivi.link.state == CarLink.State.ON }
        shadowOf(usb).removeUsbDevice(d); app.sendBroadcast(Intent(UsbManager.ACTION_USB_DEVICE_DETACHED).putExtra(UsbManager.EXTRA_DEVICE, d)); soon("gone") { ivi.link.state == CarLink.State.OFF }
    }

    @Test fun `without an adapter the messages can still be read`() {
        say("open the driver window to 30 percent"); soon("listed") { ivi.link.lines.any { it.id == "2A0" } }
        val l = ivi.link.lines.first { it.id == "2A0" }; assertEquals("1E 00 00 00 00 00", l.data.take(17)); assertEquals("Driver window 30%", l.words); assertTrue(l.out)
        shadowOf(usb).addOrUpdateUsbDevice(adapter(0x0483, 0x5740, "STM32 Virtual ComPort", true), true); ivi.link.look(); assertEquals("other serial devices are left alone", CarLink.State.OFF, ivi.link.state)
    }
}
