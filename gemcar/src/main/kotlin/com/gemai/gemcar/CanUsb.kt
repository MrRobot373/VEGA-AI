package com.gemai.gemcar

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The two languages of open USB-CAN adapters. The same board (CANable and its many copies) speaks one or the other,
 * depending on the firmware it was sold with; both are supported so either works as it comes.
 */
enum class CanUsb(val label: String) { SLCAN("slcan"), CANDLE("candleLight");
    companion object {
        /** The USB identities these firmwares use. Only these: a head unit has other serial devices inside that must be left alone. */
        private val CANDLES = setOf(0x1D50 to 0x606F, 0x1209 to 0x2323, 0x1CD2 to 0x606F, 0x16D0 to 0x10B8)
        private val SLCANS = setOf(0x16D0 to 0x117E, 0xAD50 to 0x60C4)
        private val CAN_NAME = Regex("(?i)\\bcan|canable|slcan|usb.?2?.?can")
        /** Which language a device speaks, or null when it is no CAN adapter. [serial]: it has a serial-port data interface. */
        fun of(vendor: Int, product: Int, name: String, serial: Boolean): CanUsb? = when {
            vendor to product in CANDLES -> CANDLE
            vendor to product in SLCANS -> SLCAN
            serial && CAN_NAME.containsMatchIn(name) -> SLCAN
            else -> null
        }
    }
}

/** Text lines over a serial port: "t2A084600000000000350" + carriage return. */
object Slcan {
    /** Closes, sets 500 kbit/s and opens. Never an empty line: the original firmware repeats its last message on one. */
    val open: List<ByteArray> = listOf("C\r", "S6\r", "O\r").map { it.toByteArray() }
    val close: ByteArray = "C\r".toByteArray()
    fun encode(f: CanFrame): ByteArray = ("t%03X8".format(f.id) + f.data.joinToString("") { "%02X".format(it) } + "\r").toByteArray()

    /** Collects bytes until lines are complete; answers, time stamps and anything unknown are skipped. */
    class Reader {
        private val line = StringBuilder()
        fun feed(b: ByteArray, n: Int = b.size): List<CanFrame> = buildList {
            for (i in 0 until n) when (val c = (b[i].toInt() and 255).toChar()) {
                '\r', '\u0007', '\n' -> { read(line)?.let(::add); line.clear() }
                else -> if (line.length < 160) line.append(c)
            }
        }
        private fun read(l: CharSequence): CanFrame? {
            if (l.length < 21 || l[0] != 't' || l[4] != '8') return null
            val id = l.substring(1, 4).toIntOrNull(16) ?: return null
            return CanFrame(id, IntArray(8) { l.substring(5 + it * 2, 7 + it * 2).toIntOrNull(16) ?: return null })
        }
    }
}

/** candleLight (gs_usb): a few set-up requests, then one 20-byte block per message. Everything is little-endian. */
object Candle {
    const val HOST_FORMAT = 0; const val BIT_TIMING = 1; const val MODE = 2; const val BT_CONST = 4
    const val LIMITS_SIZE = 40
    /** Read into a packet of this size: a block with a time stamp still fits. */
    const val PACKET = 64
    private fun ints(vararg v: Int): ByteArray = ByteBuffer.allocate(v.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { v.forEach(::putInt) }.array()
    val hostFormat = ints(0x0000BEEF)
    val start = ints(1, 0)
    val reset = ints(0, 0)

    /**
     * The speed setting for this adapter's clock: [limits] is its answer to [BT_CONST]. Chips differ (48, 80, 160,
     * 170 MHz), so the divider is searched: exactly [bitrate], sampled as close to 87.5 % of the bit as it can.
     */
    fun timing(limits: ByteArray, bitrate: Int = 500_000): ByteArray? {
        if (limits.size < LIMITS_SIZE) return null
        val l = ByteBuffer.wrap(limits).order(ByteOrder.LITTLE_ENDIAN).let { b -> IntArray(10) { b.int } }
        val clock = l[1]; val (min1, max1, min2, max2) = l.slice(2..5); val maxJump = l[6]; val inc = l[9].coerceAtLeast(1)
        var best: ByteArray? = null; var worst = Double.MAX_VALUE
        var div = l[7].coerceAtLeast(1)
        while (div <= l[8] && clock / div >= bitrate) {
            if (clock % (div.toLong() * bitrate) == 0L) {
                val parts = (clock / (div.toLong() * bitrate)).toInt()
                val second = Math.round(parts * .125f).coerceIn(min2, max2); val first = parts - 1 - second
                if (first in min1..max1) {
                    val off = Math.abs((1.0 + first) / parts - .875)
                    if (off < worst - 1e-9) { worst = off; best = ints(first / 2, first - first / 2, second, (second / 2).coerceIn(1, maxJump), div) }
                }
            }
            div += inc
        }
        return best
    }

    fun encode(f: CanFrame, echo: Int): ByteArray = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN).putInt(echo).putInt(f.id).put(8).put(0).put(0).put(0).apply { f.data.forEach { put(it.toByte()) } }.array()

    /** A message from the wire; null for our own message coming back, errors and formats this car doesn't use. */
    fun decode(b: ByteArray, n: Int = b.size): CanFrame? {
        if (n < 20) return null
        val p = ByteBuffer.wrap(b, 0, n).order(ByteOrder.LITTLE_ENDIAN)
        if (p.int != -1) return null
        val id = p.int; val length = p.get().toInt(); p.get(); val flags = p.get().toInt()
        if (id !in 0..0x7FF || length != 8 || flags and 2 != 0) return null
        p.position(12)
        return CanFrame(id, IntArray(8) { p.get().toInt() and 255 })
    }
    /** An error block: with nobody else on the wire, every message we send ends in one. */
    fun isError(b: ByteArray, n: Int): Boolean = n >= 8 && b[7].toInt() and 0x20 != 0
}
