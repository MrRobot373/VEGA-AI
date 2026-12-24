package com.gemai.demoui.can

import android.hardware.usb.UsbConfiguration
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbRequest
import com.gemai.gemcar.BusCar
import com.gemai.gemcar.CanFrame
import com.gemai.gemcar.CanMap
import com.gemai.gemcar.Candle
import com.gemai.gemcar.Slcan
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowUsbDeviceConnection
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

// A USB port with an adapter in it and a car on the other end of the wires, for the tests of both apps.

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

/** The car: takes every control, reports it back, and says it is there. */
class BenchCar(val port: AdapterPort, val candle: Boolean) {
    @Volatile var state = BusCar(); @Volatile var needs = true; @Volatile var on = true; @Volatile var speed: String? = null
    val got = CopyOnWriteArrayList<CanFrame>(); private var n = 0; private var visit = 0
    private fun say(f: CanFrame) { port.packets += if (candle) Candle.encode(f, -1) else Slcan.encode(f) }
    fun alive() = say(CanFrame.of(0x500, intArrayOf(if (needs) 1 else 0, visit), n++))
    fun report(id: Int) = say(CanFrame.of(id + CanMap.REPORT, CanMap.payload(CanMap.message(id)!!, state), n++))
    private fun take(f: CanFrame) { got += f; if (f.id == CanMap.ALIVE) { visit = f.data[1]; return }; state = CanMap.apply(state, f) ?: return; report(f.id); if (f.id == CanMap.messages.last { !it.fromCar }.id) needs = false }
    init {
        Thread {
            val lines = Slcan.Reader(); val block = ArrayList<Byte>(); val text = StringBuilder()
            try { while (on) { val b = port.written.poll(200, TimeUnit.MILLISECONDS) ?: run { if (!needs) alive(); null } ?: continue; val k = b.size
                if (candle) { for (i in 0 until k) { block += b[i]; if (block.size == 20) { Candle.decode(block.toByteArray().also { for (j in 0..3) it[j] = -1 })?.let(::take); block.clear() } } }
                else { if (speed == null) { text.append(String(b, 0, k)); if ("O\r" in text) speed = text.toString() }; lines.feed(b, k).forEach(::take) } } } catch (_: Exception) { }
        }.apply { isDaemon = true }.start()
    }
}


/** An adapter as Android lists it. */
fun adapter(vendor: Int, product: Int, name: String, serial: Boolean): UsbDevice {
    fun bulk(a: Int) = UsbEndpoint::class.java.getConstructor(Int::class.java, Int::class.java, Int::class.java, Int::class.java).newInstance(a, 2, 64, 0)
    fun part(id: Int, cls: Int, vararg e: UsbEndpoint) = UsbInterface::class.java.getConstructor(Int::class.java, Int::class.java, String::class.java, Int::class.java, Int::class.java, Int::class.java).newInstance(id, 0, null, cls, 0, 0).also { i -> UsbInterface::class.java.getMethod("setEndpoints", Array<android.os.Parcelable>::class.java).invoke(i, arrayOf<android.os.Parcelable>(*e)) }
    val parts = if (serial) arrayOf<android.os.Parcelable>(part(0, 2), part(1, 10, bulk(0x81), bulk(1))) else arrayOf<android.os.Parcelable>(part(0, 255, bulk(0x81), bulk(2)))
    val conf = UsbConfiguration::class.java.getConstructor(Int::class.java, String::class.java, Int::class.java, Int::class.java).newInstance(1, null, 0, 50)
    UsbConfiguration::class.java.getMethod("setInterfaces", Array<android.os.Parcelable>::class.java).invoke(conf, parts)
    val b = Class.forName("android.hardware.usb.UsbDevice\$Builder").constructors.first { it.parameterCount == 16 }.newInstance("/dev/bus/usb/001/00$product", vendor, product, 0, 0, 0, "maker", name, "1", arrayOf(conf), "7", false, false, false, false, false)
    val build = b.javaClass.methods.first { it.name == "build" }; val reader = build.parameterTypes[0]
    return build.invoke(b, java.lang.reflect.Proxy.newProxyInstance(reader.classLoader, arrayOf(reader)) { _, _, _ -> "7" }) as UsbDevice
}
