package com.gemai.demoui

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.hardware.usb.UsbManager
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gemai.demoui.can.AdapterPort
import com.gemai.demoui.can.BenchCar
import com.gemai.demoui.can.PortRead
import com.gemai.demoui.can.adapter
import com.gemai.demoui.model.Cockpit
import com.gemai.demoui.platform.CarLink.State
import com.gemai.gemcar.CanMap
import com.gemai.gemcar.WindowPos
import com.gemai.gemcar.Windows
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

/** The primary app on the CAN bus: its own controls, and sharing the one adapter with the second app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [AdapterPort::class, PortRead::class])
class CanAdapterTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var m: Cockpit
    private var car: BenchCar? = null

    @Before fun unit() { AdapterPort.last = null; m = Cockpit(app); m.link.start(scope); m.link.inFront = true }
    @After fun off() { car?.on = false; m.link.stop(); scope.cancel() }

    private fun soon(what: String, ok: () -> Boolean) {
        val end = System.nanoTime() + 6_000_000_000
        while (System.nanoTime() < end) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(25, TimeUnit.MILLISECONDS); if (ok()) return; Thread.sleep(20) }
        assertTrue("$what (${m.link.state}, ${m.link.lines.take(4).map { it.id + " " + it.words }})", ok())
    }
    private fun say(t: String) { m.voice.handle(t); ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS) }
    private fun plug(allowed: Boolean = true) { shadowOf(app.getSystemService(UsbManager::class.java)).addOrUpdateUsbDevice(adapter(0x1D50, 0x606F, "canable2 gs_usb", false), allowed); m.link.look() }
    private fun connected(): BenchCar {
        plug(); soon("ready") { m.link.state == State.ON }
        return BenchCar(AdapterPort.last!!, true).also { c -> car = c; c.alive(); soon("connected") { m.link.linked && !c.needs } }
    }

    @Test fun `every control of the electric car reaches the bus`() {
        assertEquals("gms-se-ev", m.vehicleId)
        val c = connected()
        soon("it says that it is here") { c.got.any { it.id == 0x100 } }
        assertEquals("the driver sits on the left here", 2, c.got.first { it.id == 0x100 }.data[0]); assertTrue(c.got.first { it.id == 0x100 }.data[1] > 0)
        say("open the left windows"); soon("driver and rear left") { c.state.car.windows == Windows(fl = 1f, rl = 1f) }
        say("open the front trunk"); soon("front boot") { c.state.car.body.frunkOpen }
        say("open the charge port"); soon("charge port") { c.state.car.body.chargePortOpen }
        say("rear left seat heating on"); soon("rear seat") { c.state.car.comfort.heatRear[0] > 0 }
        say("turn on the rear fog lights"); soon("fog") { "rearFog" in c.state.on }
        say("open the glovebox"); soon("glovebox") { "glovebox" in c.state.on }
        m.changeSetting("domeLights", "On"); soon("cabin light") { "domeLights" in c.state.on }
        m.setChargeLimit(80); soon("charge limit") { c.state.car.energy.chargeLimit == 80 }
        m.changeSetting("windowLock", true); soon("window lock") { "windowLock" in c.state.on }
    }

    @Test fun `what happens at the car shows on this screen`() {
        val c = connected()
        c.state = c.state.copy(car = c.state.car.copy(body = c.state.car.body.copy(locked = false, openDoors = setOf(WindowPos.REAR_RIGHT)), energy = c.state.car.energy.copy(batteryPct = 63f)), on = c.state.on + "domeLights")
        for (id in listOf(0x2B4, 0x2B0, 0x220, 0x210)) c.report(id)
        soon("door") { m.car.body.openDoors == setOf(WindowPos.REAR_RIGHT) }; soon("light and battery") { m.pref("domeLights") == "On" && Math.round(m.car.energy.batteryPct) == 63 }
        c.state = c.state.copy(on = c.state.on - "domeLights"); c.report(0x220); soon("light off") { m.pref("domeLights") == "Off" }
    }

    @Test fun `the car hears which GMS car is selected`() {
        val c = connected(); fun shown() = c.got.last { it.id == CanMap.ALIVE }.data[2]
        soon("the electric car") { c.got.any { it.id == CanMap.ALIVE } && CanMap.CARS[shown()] == "gms-se-ev" }
        assertEquals("every car of this app has a number, and Gem IVI's electric one", m.vehicleIds.toSet() + "gms-se-ev-b", CanMap.CARS.toSet())
        for (id in m.vehicleIds) { m.switchVehicle(id); soon(id) { CanMap.CARS[shown()] == id } }
        say("open the boot"); soon("and still obeys") { c.state.car.body.trunkOpen }
    }

    /** The second Gem app, as far as this one can tell: installed, signed alike, and sending what [what] says. */
    private fun second(sameKey: Boolean = true) = Signature("aa").let { key ->
        @Suppress("DEPRECATION") fun pkg(name: String, s: Signature) = shadowOf(app.packageManager).installPackage(PackageInfo().apply { packageName = name; signatures = arrayOf(s) })
        @Suppress("DEPRECATION") shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).signatures = arrayOf(key)
        pkg("com.gemai.ivi2", if (sameKey) key else Signature("bb"))
    }
    private fun hear(what: String, front: Boolean, from: String = "com.gemai.ivi2") {
        val by = PendingIntent.getBroadcast(app, from.hashCode(), Intent("x$from"), PendingIntent.FLAG_IMMUTABLE); shadowOf(by).setCreatorPackage(from)
        app.sendBroadcast(Intent("com.gemai.CAN_ADAPTER").putExtra("what", what).putExtra("front", front).putExtra("by", by)); ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
    }
    private fun said() = shadowOf(app).broadcastIntents.filter { it.`package` == "com.gemai.ivi2" }.map { it.getStringExtra("what") + if (it.getBooleanExtra("front", false)) " front" else "" }

    @Test fun `the app in front has the adapter`() {
        second(); connected(); assertEquals(listOf("WANT front"), said())
        m.link.inFront = false
        hear("WANT", front = false); assertTrue("a request from the background is turned down", m.link.linked); assertEquals("MINE", said().last())
        hear("WANT", front = true); assertEquals("the driver opened the other app", State.TAKEN, m.link.state)
        repeat(30) { ShadowLooper.idleMainLooper(250, TimeUnit.MILLISECONDS) }; assertEquals("and it stays there", State.TAKEN, m.link.state)
        m.link.inFront = true; soon("back on this screen") { m.link.state == State.ON }; assertEquals("WANT front", said().last())
        m.link.inFront = false; hear("WANT", front = true); assertEquals(State.TAKEN, m.link.state)
        hear("FREE", front = false); soon("the other app was closed") { m.link.state == State.ON }
    }

    @Test fun `in the background it gives way before it opens anything`() {
        second(); m.link.inFront = false
        plug(); hear("MINE", front = false); soon("left alone") { m.link.state == State.TAKEN }; assertEquals("never opened", null, AdapterPort.last)
        m.link.look(ask = true); soon("a tap takes it") { m.link.state == State.ON }
    }

    @Test fun `strangers can't take the adapter away`() {
        second(); connected(); m.link.inFront = false
        hear("WANT", front = true, from = "com.example.other"); assertTrue(m.link.linked)
        second(sameKey = false); hear("WANT", front = true); assertTrue("not signed like this app", m.link.linked)
    }

    @Test fun `Android opens this app for an adapter`() {
        val i = Intent(UsbManager.ACTION_USB_DEVICE_ATTACHED).setPackage(app.packageName)
        assertEquals(MainActivity::class.java.name, app.packageManager.queryIntentActivities(i, 0).single().activityInfo.name)
        plug(allowed = false); assertEquals(State.ASK, m.link.state)
    }
}
