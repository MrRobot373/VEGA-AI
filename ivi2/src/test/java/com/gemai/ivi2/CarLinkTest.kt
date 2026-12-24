package com.gemai.ivi2

import android.app.Application
import android.content.Intent
import android.hardware.usb.UsbConfiguration
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.hardware.usb.UsbRequest
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gemai.gemcar.BusCar
import com.gemai.gemcar.CanFrame
import com.gemai.gemcar.CanMap
import com.gemai.gemcar.Candle
import com.gemai.gemcar.CarState
import com.gemai.gemcar.Gear
import com.gemai.gemcar.HeadlightMode
import com.gemai.gemcar.Slcan
import com.gemai.gemcar.WindowPos
import com.gemai.gemcar.Windows
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.CarLink
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Shot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowUsbDeviceConnection
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Android's side of an open adapter: remembers the set-up requests and answers the one that asks for the chip's limits. */
@Implements(UsbDeviceConnection::class)
class AdapterPort : ShadowUsbDeviceConnection() {
    init { last = this }
    val requests = CopyOnWriteArrayList<String>()
    override fun controlTransfer(type: Int, request: Int, value: Int, index: Int, buffer: ByteArray?, length: Int, timeout: Int): Int {
        if (type == 0xC1 && request == Candle.BT_CONST) ByteBuffer.wrap(buffer!!).order(ByteOrder.LITTLE_ENDIAN).apply { for (x in listOf(0, 170_000_000, 1, 256, 1, 128, 128, 1, 512, 1)) putInt(x) }
        requests += "%02X %d %d %d ".format(type, request, value, index) + buffer.orEmpty().take(length).joinToString("") { "%02X".format(it) }
        return length
    }
    private fun ByteArray?.orEmpty() = this ?: ByteArray(0)
    /** Packets on their way to the unit. As on a real port, each one ends the read that waits for it, however short it is. */
    val packets = LinkedBlockingQueue<ByteArray>()
    val written = LinkedBlockingQueue<ByteArray>()
    override fun bulkTransfer(e: UsbEndpoint, b: ByteArray, length: Int, timeout: Int): Int { written += b.copyOf(length); return length }
    override fun requestWait(timeout: Long): UsbRequest {
        val r = PortRead.last!!; val p = packets.poll(timeout, TimeUnit.MILLISECONDS) ?: throw TimeoutException()
        r.into!!.put(p); return r.real
    }
    companion object { @Volatile var last: AdapterPort? = null }
}

@Implements(UsbRequest::class)
class PortRead {
    @RealObject lateinit var real: UsbRequest
    var into: ByteBuffer? = null
    init { last = this }
    @Implementation fun initialize(c: UsbDeviceConnection, e: UsbEndpoint) = e.address == 0x81
    @Implementation fun queue(b: ByteBuffer): Boolean { into = b; return true }
    @Implementation fun close() {}
    companion object { @Volatile var last: PortRead? = null }
}

/** An adapter in this unit's USB port, and a well-behaved car on the other end of the wires. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi", shadows = [AdapterPort::class, PortRead::class])
class CarLinkTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val usb get() = app.getSystemService(UsbManager::class.java)
    private lateinit var ivi: Ivi

    /** The car: takes every control, reports it back, and says it is there. */
    private class Car(val port: AdapterPort, val candle: Boolean) {
        @Volatile var state = BusCar(); @Volatile var needs = true; @Volatile var on = true; @Volatile var speed: String? = null
        val got = CopyOnWriteArrayList<CanFrame>(); private var n = 0
        private fun say(f: CanFrame) { port.packets += if (candle) Candle.encode(f, -1) else Slcan.encode(f) }
        fun alive() = say(CanFrame.of(0x500, intArrayOf(if (needs) 1 else 0), n++))
        fun report(id: Int) = say(CanFrame.of(id + CanMap.REPORT, CanMap.payload(CanMap.message(id)!!, state), n++))
        private fun take(f: CanFrame) { got += f; if (f.id == CanMap.ALIVE) return; state = CanMap.apply(state, f) ?: return; report(f.id); if (f.id == CanMap.messages.last { !it.fromCar }.id) needs = false }
        init {
            Thread {
                val lines = Slcan.Reader(); val block = ArrayList<Byte>(); val text = StringBuilder()
                try { while (on) { val b = port.written.poll(200, TimeUnit.MILLISECONDS) ?: run { if (!needs) alive(); null } ?: continue; val k = b.size
                    if (candle) { for (i in 0 until k) { block += b[i]; if (block.size == 20) { Candle.decode(block.toByteArray().also { for (j in 0..3) it[j] = -1 })?.let(::take); block.clear() } } }
                    else { if (speed == null) { text.append(String(b, 0, k)); if ("O\r" in text) speed = text.toString() }; lines.feed(b, k).forEach(::take) } } } catch (_: Exception) { }
            }.apply { isDaemon = true }.start()
        }
    }

    private fun device(vendor: Int, product: Int, name: String, serial: Boolean): UsbDevice {
        fun bulk(a: Int) = UsbEndpoint::class.java.getConstructor(Int::class.java, Int::class.java, Int::class.java, Int::class.java).newInstance(a, 2, 64, 0)
        fun part(id: Int, cls: Int, vararg e: UsbEndpoint) = UsbInterface::class.java.getConstructor(Int::class.java, Int::class.java, String::class.java, Int::class.java, Int::class.java, Int::class.java).newInstance(id, 0, null, cls, 0, 0).also { i -> UsbInterface::class.java.getMethod("setEndpoints", Array<android.os.Parcelable>::class.java).invoke(i, arrayOf<android.os.Parcelable>(*e)) }
        val parts = if (serial) arrayOf<android.os.Parcelable>(part(0, 2), part(1, 10, bulk(0x81), bulk(1))) else arrayOf<android.os.Parcelable>(part(0, 255, bulk(0x81), bulk(2)))
        val conf = UsbConfiguration::class.java.getConstructor(Int::class.java, String::class.java, Int::class.java, Int::class.java).newInstance(1, null, 0, 50)
        UsbConfiguration::class.java.getMethod("setInterfaces", Array<android.os.Parcelable>::class.java).invoke(conf, parts)
        val b = Class.forName("android.hardware.usb.UsbDevice\$Builder").constructors.first { it.parameterCount == 16 }.newInstance("/dev/bus/usb/001/00$product", vendor, product, 0, 0, 0, "maker", name, "1", arrayOf(conf), "7", false, false, false, false, false)
        val build = b.javaClass.methods.first { it.name == "build" }; val reader = build.parameterTypes[0]
        return build.invoke(b, java.lang.reflect.Proxy.newProxyInstance(reader.classLoader, arrayOf(reader)) { _, _, _ -> "7" }) as UsbDevice
    }

    private fun soon(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 6000
        while (System.currentTimeMillis() < end) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(25, TimeUnit.MILLISECONDS); if (ok()) return; Thread.sleep(20) }
        assertTrue("$what (adapter ${ivi.link.state}, set-up ${AdapterPort.last?.requests}, list ${ivi.link.lines.take(4).map { it.id + " " + it.words }})", ok())
    }

    @Before fun unit() { AdapterPort.last = null; Ivi.forget(); Calls.live.clear(); ivi = Ivi.get(app); ivi.visible = true; ivi.link.start(scope) }
    @After fun off() { car?.on = false; scope.cancel() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var car: Car? = null
    private fun plug(candle: Boolean, allowed: Boolean = true): Car {
        shadowOf(usb).addOrUpdateUsbDevice(if (candle) device(0x1D50, 0x606F, "canable2 gs_usb", false) else device(0x16D0, 0x117E, "CANable2 b158aa7", true), allowed)
        ivi.link.look(); soon("opened") { AdapterPort.last != null }
        return Car(AdapterPort.last!!, candle).also { car = it }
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
        val d = device(0x1D50, 0x606F, "canable2 gs_usb", false)
        shadowOf(usb).addOrUpdateUsbDevice(d, false); ivi.link.look(); assertEquals(CarLink.State.ASK, ivi.link.state)
        shadowOf(usb).addOrUpdateUsbDevice(d, true); ivi.link.look(); soon("ready") { ivi.link.state == CarLink.State.ON }
        shadowOf(usb).removeUsbDevice(d); app.sendBroadcast(Intent(UsbManager.ACTION_USB_DEVICE_DETACHED).putExtra(UsbManager.EXTRA_DEVICE, d)); soon("gone") { ivi.link.state == CarLink.State.OFF }
    }

    @Test fun `without an adapter the messages can still be read`() {
        say("open the driver window to 30 percent"); soon("listed") { ivi.link.lines.any { it.id == "2A0" } }
        val l = ivi.link.lines.first { it.id == "2A0" }; assertEquals("1E 00 00 00 00 00", l.data.take(17)); assertEquals("Driver window 30%", l.words); assertTrue(l.out)
        shadowOf(usb).addOrUpdateUsbDevice(device(0x0483, 0x5740, "STM32 Virtual ComPort", true), true); ivi.link.look(); assertEquals("other serial devices are left alone", CarLink.State.OFF, ivi.link.state)
    }
}
