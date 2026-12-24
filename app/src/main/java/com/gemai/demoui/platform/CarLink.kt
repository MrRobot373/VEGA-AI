package com.gemai.demoui.platform

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.hardware.usb.UsbRequest
import android.os.SystemClock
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
import com.gemai.gemcar.CarState
import com.gemai.gemcar.Candle
import com.gemai.gemcar.Slcan
import com.gemai.demoui.model.Cockpit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * The car on the CAN bus, through a USB-CAN adapter plugged into this unit. Everything the screens and Gem change goes
 * out as CAN messages, and what the car reports comes back onto the screen. Without an adapter the messages are still
 * made and listed (Settings, CAN bus), so they can be read before any wire is connected.
 *
 * Both Gem apps can be installed on one unit, and there is one adapter. The app the driver sees has it: that one asks
 * for it, the other lets go and waits until its own screen is back (see [Said]).
 */
class CarLink(private val m: Cockpit, private val tell: (String) -> Unit = {}, private val moved: (CarState) -> Unit = {}) {
    enum class State { OFF, ASK, FAILED, TAKEN, ON, LINKED }
    /** One message for the list on the screen. */
    class Line(val at: Long, val out: Boolean, val id: String, val data: String, val words: String)

    var state by mutableStateOf(State.OFF); private set
    var adapter by mutableStateOf(""); private set
    val lines = mutableStateListOf<Line>()
    val linked: Boolean get() = state == State.LINKED
    val words: String get() = when (state) {
        State.OFF -> "No adapter plugged in"
        State.ASK -> "Tap to allow the adapter"
        State.FAILED -> "The adapter doesn't answer. Unplug it and plug it in again"
        State.TAKEN -> "The other Gem app has the adapter. Tap to use it here"
        State.ON -> "Adapter ready, no car answers yet"
        State.LINKED -> "Car connected"
    }
    val hint: String get() = if (adapter.isEmpty()) "Plug a USB-CAN adapter into this unit" else "$adapter, $SPEED"

    /** This app's screen is the one the driver sees. */
    var inFront = false
        set(v) { field = v; if (v && running != null) { yielded = false; look() } }

    private val app: Context get() = m.getApplication()
    private var running: CoroutineScope? = null
    private val jobs = mutableListOf<Job>()
    private var wire: Wire? = null
    private var opening = false
    private var asked: String? = null
    private var yielded = false
    private var pluggedAt = 0L
    /** Another number after every opening, so the car notices a different screen. */
    private var visit = 0
    /** The bus as the list knows it, to say what a message changes. */
    private var listed = BusCar()
    private val talk by lazy { CanTalk(::here, ::take, ::put, { intArrayOf(if (m.shell?.rightHandDrive == true) 0 else 2, visit, CanMap.CARS.indexOf(m.vehicleId).coerceAtLeast(0)) }) }

    private fun on(id: String) = m.pref(id).let { it == true || it == "On" }
    private fun here() = BusCar(m.vehicle.state.value, CanMap.SWITCHES.filterTo(HashSet(), ::on))

    /** The car says it is like this: its controls and how it drives, on our screen at once. */
    private fun take(b: BusCar) {
        val was = m.vehicle.state.value
        m.vehicle.accept(b.car); m.syncCar()
        for (id in CanMap.SWITCHES) if (on(id) != id in b.on) m.changeSetting(id, if (m.pref(id) is String) (if (id in b.on) "On" else "Off") else id in b.on)
        moved(was)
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
        if (s == State.LINKED) tell("The car is connected") else if (state == State.LINKED) tell("The car stopped answering")
        state = s
    }

    private val seen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            @Suppress("DEPRECATION") val d = i.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
            when (i.action) {
                UsbManager.ACTION_USB_DEVICE_DETACHED -> { if (d?.deviceName == asked) asked = null; if (d != null && d.deviceName == wire?.name) lost(wire) else if (yielded) { yielded = false; look() } }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> { pluggedAt = SystemClock.elapsedRealtime(); look() }
                SHARE -> heard(i)
                else -> look()
            }
        }
    }

    fun start(scope: CoroutineScope) {
        if (running != null) return
        running = scope; listed = here(); talk.restart()
        runCatching { ContextCompat.registerReceiver(app, seen, IntentFilter(allowed()).apply { addAction(SHARE); addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED); addAction(UsbManager.ACTION_USB_DEVICE_DETACHED) }, ContextCompat.RECEIVER_EXPORTED) }
        jobs += scope.launch { m.vehicle.state.collect { talk.changed() } }
        jobs += scope.launch { snapshotFlow { CanMap.SWITCHES.map(::on) }.collect { talk.changed() } }
        jobs += scope.launch { var n = 0; while (isActive) { if (n++ % 12 == 0) look(); talk.tick(); follow(); delay(250) } }
    }

    fun stop() {
        if (running == null) return
        jobs.forEach { it.cancel() }; jobs.clear(); running = null
        runCatching { app.unregisterReceiver(seen) }
        val had = wire != null; wire?.let { w -> wire = null; Thread { w.close() }.start() }
        state = State.OFF; adapter = ""
        if (had) say(Said.FREE)
    }

    private fun allowed() = app.packageName + ".CAN_ALLOWED"
    private fun ui(block: () -> Unit) { running?.launch(Dispatchers.Main) { block() } }

    /** Looks for an adapter and opens it. Android asks the driver once whether this app may use it. [ask]: the driver tapped. */
    fun look(ask: Boolean = false) {
        val scope = running ?: return
        if (ask) yielded = false
        if (wire != null || opening) return
        val usb = app.getSystemService(UsbManager::class.java) ?: return
        val (d, kind) = runCatching { usb.deviceList.values.toList() }.getOrDefault(emptyList()).firstNotNullOfOrNull { d -> kind(d)?.let { d to it } } ?: run { state = State.OFF; adapter = ""; yielded = false; return }
        adapter = d.productName?.trim()?.take(28)?.ifBlank { null } ?: "USB-CAN adapter"
        if (yielded) { state = State.TAKEN; return }
        // Just plugged in while another app is in front: if that is the other Gem app, it goes first.
        if (!inFront && !ask && SystemClock.elapsedRealtime() - pluggedAt < 1500) return
        if (!usb.hasPermission(d)) {
            state = State.ASK
            if (ask || inFront && asked != d.deviceName) { asked = d.deviceName; runCatching { usb.requestPermission(d, PendingIntent.getBroadcast(app, 7, Intent(allowed()).setPackage(app.packageName), PendingIntent.FLAG_IMMUTABLE)) } }
            return
        }
        opening = true
        val shared = other() != null
        scope.launch {
            // Ask the other Gem app first and give it a moment to let go, or to say that it is the one in front.
            if (shared) { say(Said.WANT); delay(350) }
            if (yielded) { opening = false; state = State.TAKEN; return@launch }
            val w = withContext(Dispatchers.IO) { runCatching { Wire(usb, d, kind, { f -> ui { got(f) } }, { w -> ui { lost(w) } }) }.getOrNull() }
            opening = false
            when {
                w == null -> state = State.FAILED
                yielded || running == null -> { withContext(Dispatchers.IO) { w.close() }; if (yielded) state = State.TAKEN }
                else -> { wire = w; visit = (1..255).filter { it != visit }.random(); talk.restart(); w.run(); follow() }
            }
        }
    }

    private fun lost(w: Wire?) {
        if (w == null || w !== wire) return
        w.close(); wire = null
        if (state == State.LINKED && !yielded) tell("The CAN adapter was unplugged")
        state = State.OFF; adapter = ""
    }

    // ------------------------------------------------------------------ one adapter, two Gem apps

    /** WANT: "I'd like the adapter". MINE: "I keep it". FREE: "I'm done with it". */
    private enum class Said { WANT, MINE, FREE }

    /** The other Gem app, when it is installed and signed like this one. */
    private fun other(): String? = APPS.firstOrNull { it != app.packageName && app.packageManager.checkSignatures(app.packageName, it) == PackageManager.SIGNATURE_MATCH }

    private fun say(what: Said) {
        val to = other() ?: return
        // Android itself vouches for who made a PendingIntent, so no other app can pose as Gem here.
        val me = PendingIntent.getBroadcast(app, 8, Intent(SHARE).setPackage(app.packageName), PendingIntent.FLAG_IMMUTABLE)
        runCatching { app.sendBroadcast(Intent(SHARE).setPackage(to).putExtra("what", what.name).putExtra("front", inFront).putExtra("by", me)) }
    }

    private fun heard(i: Intent) {
        @Suppress("DEPRECATION") val by = i.getParcelableExtra<PendingIntent>("by")?.creatorPackage
        if (by == null || by != other()) return
        when (i.getStringExtra("what")) {
            Said.WANT.name -> if (i.getBooleanExtra("front", false)) letGo() else if (inFront || wire != null) say(Said.MINE)
            Said.MINE.name -> if (!inFront) letGo()
            Said.FREE.name -> if (yielded) { yielded = false; look() }
        }
    }

    private fun letGo() {
        yielded = true
        val w = wire
        if (w != null) { wire = null; running?.launch(Dispatchers.IO) { w.close() } }
        if (w != null || state != State.OFF) state = State.TAKEN
    }

    companion object {
        private const val SHARE = "com.gemai.CAN_ADAPTER"
        private val APPS = listOf("com.gemai.demoui", "com.gemai.ivi2")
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
