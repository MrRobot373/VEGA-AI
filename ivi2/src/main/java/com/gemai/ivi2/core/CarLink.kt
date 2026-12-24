package com.gemai.ivi2.core

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.hardware.usb.UsbRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import com.gemai.gemcar.BusCar
import com.gemai.gemcar.CanFrame
import com.gemai.gemcar.CanMap
import com.gemai.gemcar.CanTalk
import com.gemai.gemcar.CanUsb
import com.gemai.gemcar.Candle
import com.gemai.gemcar.Slcan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * The car on the CAN bus, through a USB-CAN adapter plugged into this unit. Everything the panels and Gem change goes
 * out as CAN messages, and what the car reports comes back onto the screen. Without an adapter the messages are still
 * made and listed (Settings, CAN bus), so they can be read before any wire is connected.
 */
class CarLink(private val ivi: Ivi) {
    enum class State { OFF, ASK, FAILED, ON, LINKED }
    /** One message for the list on the screen. */
    class Line(val at: Long, val out: Boolean, val id: String, val data: String, val words: String)

    var state by mutableStateOf(State.OFF); private set
    var adapter by mutableStateOf(""); private set
    val lines = mutableStateListOf<Line>()
    val words: String get() = when (state) {
        State.OFF -> "No adapter plugged in"
        State.ASK -> "Tap to allow the adapter"
        State.FAILED -> "The adapter doesn't answer. Unplug it and plug it in again"
        State.ON -> "Adapter ready, no car answers yet"
        State.LINKED -> "Car connected"
    }

    private val m get() = ivi.m
    private var wire: Wire? = null
    private var opening = false
    private var asked: String? = null
    /** The bus as the list knows it, to say what a message changes. */
    private var listed = BusCar()
    private val talk by lazy { CanTalk(::here, ::take, ::put) }

    private fun here() = BusCar(m.vehicle.state.value, CanMap.SWITCHES.filterTo(HashSet()) { m.flag(it) })

    /** The car says it is like this: its controls and how it drives, on our screen at once. */
    private fun take(b: BusCar) {
        val was = m.vehicle.state.value
        m.vehicle.accept(b.car); m.syncCar()
        for (id in CanMap.SWITCHES) if (m.flag(id) != id in b.on) m.changeSetting(id, id in b.on)
        ivi.carChanged(was)
    }

    private fun put(f: CanFrame) { list(f, true); wire?.send(f) }

    private fun got(f: CanFrame) {
        val before = listed
        if (talk.heard(f) && CanMap.message(f.id) != null && CanMap.payload(CanMap.message(f.id)!!, before).toList() != f.data.take(6)) list(f, false)
        follow()
    }

    private fun list(f: CanFrame, out: Boolean) {
        if (CanMap.message(f.id) == null) return
        val (id, data) = f.toString().split('#')
        lines.add(0, Line(System.currentTimeMillis(), out, id, data.chunked(2).joinToString(" "), CanMap.describe(f, listed).replace(": no change", ": the same again")))
        while (lines.size > 60) lines.removeAt(lines.lastIndex)
        listed = CanMap.apply(listed, f) ?: listed
    }

    private fun follow() {
        val s = when { wire != null -> if (talk.linked) State.LINKED else State.ON; else -> return }
        if (s == state) return
        if (s == State.LINKED) ivi.tell("The car is connected") else if (state == State.LINKED) ivi.tell("The car stopped answering")
        state = s
    }

    fun start(scope: CoroutineScope) {
        listed = here(); talk
        val seen = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                @Suppress("DEPRECATION") val d = i.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                if (i.action == UsbManager.ACTION_USB_DEVICE_DETACHED) { if (d?.deviceName == asked) asked = null; if (d != null && d.deviceName == wire?.name) lost(wire) } else look()
            }
        }
        runCatching { ContextCompat.registerReceiver(ivi.app, seen, IntentFilter(ALLOWED).apply { addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED); addAction(UsbManager.ACTION_USB_DEVICE_DETACHED) }, ContextCompat.RECEIVER_EXPORTED) }
        scope.launch { m.vehicle.state.collect { talk.changed() } }
        scope.launch { snapshotFlow { CanMap.SWITCHES.map(m::flag) }.collect { talk.changed() } }
        scope.launch { var n = 0; while (isActive) { if (n++ % 12 == 0) look(); talk.tick(); follow(); delay(250) } }
    }

    /** Looks for an adapter and opens it. Android asks the driver once whether this app may use it. */
    fun look(ask: Boolean = false) {
        if (wire != null || opening) return
        val usb = ivi.app.getSystemService(UsbManager::class.java) ?: return
        val (d, kind) = runCatching { usb.deviceList.values.toList() }.getOrDefault(emptyList()).firstNotNullOfOrNull { d -> kind(d)?.let { d to it } } ?: run { state = State.OFF; adapter = ""; return }
        adapter = d.productName?.trim()?.take(28)?.ifBlank { null } ?: "USB-CAN adapter"
        if (!usb.hasPermission(d)) {
            state = State.ASK
            if (ask || asked != d.deviceName) { asked = d.deviceName; runCatching { usb.requestPermission(d, PendingIntent.getBroadcast(ivi.app, 7, Intent(ALLOWED).setPackage(ivi.app.packageName), PendingIntent.FLAG_IMMUTABLE)) } }
            return
        }
        opening = true
        ivi.io {
            val w = runCatching { Wire(usb, d, kind, { f -> ivi.ui { got(f) } }, { w -> ivi.ui { lost(w) } }) }.getOrNull()
            ivi.ui { opening = false; wire = w; if (w == null) state = State.FAILED else { w.run(); follow() } }
        }
    }

    private fun lost(w: Wire?) {
        if (w == null || w !== wire) return
        w.close(); wire = null
        if (state == State.LINKED) ivi.tell("The CAN adapter was unplugged")
        state = State.OFF; adapter = ""
    }

    companion object {
        private const val ALLOWED = "com.gemai.ivi2.CAN_ALLOWED"
        const val SPEED = "500 kbit/s"
        internal fun kind(d: UsbDevice): CanUsb? {
            val parts = (0 until d.interfaceCount).map(d::getInterface)
            return CanUsb.of(d.vendorId, d.productId, d.productName.orEmpty() + " " + d.manufacturerName.orEmpty(), parts.any { it.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA })
        }
    }
}

/** An open adapter: one thread reads, one writes. Throws when the adapter can't be opened. */
private class Wire(usb: UsbManager, d: UsbDevice, private val kind: CanUsb, private val got: (CanFrame) -> Unit, private val gone: (Wire) -> Unit) {
    val name: String = d.deviceName
    private val parts = (0 until d.interfaceCount).map(d::getInterface)
    private fun UsbInterface.bulk(dir: Int): UsbEndpoint? = (0 until endpointCount).map(::getEndpoint).firstOrNull { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK && it.direction == dir }
    private val part = parts.firstOrNull { it.bulk(UsbConstants.USB_DIR_IN) != null && it.bulk(UsbConstants.USB_DIR_OUT) != null } ?: throw IOException("no data lines")
    private val from = part.bulk(UsbConstants.USB_DIR_IN)!!
    private val to = part.bulk(UsbConstants.USB_DIR_OUT)!!
    private val line: UsbDeviceConnection = usb.openDevice(d) ?: throw IOException("not opened")
    private val queue = LinkedBlockingQueue<CanFrame>(256)
    @Volatile private var open = true
    private var echo = 0

    init { try { if (kind == CanUsb.SLCAN) serial() else candle() } catch (e: Exception) { runCatching { line.close() }; throw e } }

    private fun claim(p: UsbInterface) { if (!line.claimInterface(p, true)) throw IOException("in use") }

    private fun serial() {
        val control = parts.firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_COMM }
        if (control != null) line.claimInterface(control, true)
        claim(part)
        // Speed and "computer is ready" mean nothing to these adapters, but some copies wait for them.
        val c = control?.id ?: 0
        line.controlTransfer(0x21, 0x20, 0, c, byteArrayOf(0, 0xC2.toByte(), 1, 0, 0, 0, 8), 7, 300)
        line.controlTransfer(0x21, 0x22, 3, c, null, 0, 300)
        for (b in Slcan.open) { if (line.bulkTransfer(to, b, b.size, 500) != b.size) throw IOException("no answer"); Thread.sleep(20) }
    }

    private fun candle() {
        claim(part)
        fun tell(what: Int, value: Int, b: ByteArray) { if (line.controlTransfer(0x41, what, value, part.id, b, b.size, 500) != b.size) throw IOException("set-up $what refused") }
        tell(Candle.HOST_FORMAT, 1, Candle.hostFormat)
        val limits = ByteArray(Candle.LIMITS_SIZE)
        if (line.controlTransfer(0xC1, Candle.BT_CONST, 0, part.id, limits, limits.size, 500) != limits.size) throw IOException("no limits")
        val timing = Candle.timing(limits) ?: throw IOException("no 500 kbit/s")
        runCatching { tell(Candle.MODE, 0, Candle.reset) }
        tell(Candle.BIT_TIMING, 0, timing)
        tell(Candle.MODE, 0, Candle.start)
    }

    fun send(f: CanFrame) { if (!queue.offer(f)) { queue.poll(); queue.offer(f) } }

    fun run() {
        Thread({ write() }, "can-out").apply { isDaemon = true }.start()
        Thread({ read() }, "can-in").apply { isDaemon = true }.start()
    }

    private fun write() {
        while (open) {
            val f = try { queue.poll(500, TimeUnit.MILLISECONDS) } catch (_: InterruptedException) { null } ?: continue
            val b = if (kind == CanUsb.SLCAN) Slcan.encode(f) else Candle.encode(f, echo++ % 10)
            // With nobody on the other end of the wires the adapter fills up and refuses: that message is dropped.
            // Everything is sent again when a car appears.
            if (open) runCatching { line.bulkTransfer(to, b, b.size, 200) }
            Thread.sleep(2) // the slcan firmware has room for eight packets
        }
    }

    private fun read() {
        val lines = Slcan.Reader(); val buffer = ByteBuffer.allocate(maxOf(Candle.PACKET, from.maxPacketSize)); val bytes = ByteArray(buffer.capacity())
        val ask = UsbRequest()
        try {
            if (!ask.initialize(line, from)) return
            while (open) {
                buffer.clear()
                if (!ask.queue(buffer)) break
                // Waiting this way loses nothing; a read with a time limit can drop a message that arrives as it ends.
                var done: UsbRequest? = null; var waiting = true
                while (open && waiting) try { done = line.requestWait(500); waiting = false } catch (_: TimeoutException) { }
                if (!open || done == null) break
                val n = buffer.position(); buffer.flip(); buffer.get(bytes, 0, n)
                if (kind == CanUsb.SLCAN) lines.feed(bytes, n).forEach(got) else Candle.decode(bytes, n)?.let(got)
            }
        } catch (_: Exception) { } finally { runCatching { ask.close() }; if (open) gone(this) }
    }

    fun close() {
        if (!open) return
        open = false
        runCatching { if (kind == CanUsb.SLCAN) line.bulkTransfer(to, Slcan.close, Slcan.close.size, 100) else line.controlTransfer(0x41, Candle.MODE, 0, part.id, Candle.reset, Candle.reset.size, 100) }
        runCatching { line.releaseInterface(part) }; runCatching { line.close() }
    }
}
