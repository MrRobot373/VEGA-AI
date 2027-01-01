package com.gemai.gemcar

/**
 * The messages of the car's own CAN bus, as its maker lists them: which bits of which message say what, and how to ask
 * for a change. The list itself is a file ([FILE]) that comes with the car and isn't part of the source; without it the
 * app knows only its own sample messages ([CanMap]).
 */
class CarBus(text: String) {
    class Message(val id: Int, val size: Int, val profile: Int, val dataId: Int, val every: Int, val fd: Boolean, val nothing: ByteArray?)
    class Source(val key: String, val id: Int, val start: Int, val length: Int, val signed: Boolean, val factor: Double, val offset: Double, val error: Long?, val hold: Int) {
        fun raw(d: ByteArray) = CarBus.raw(d, start, length, signed)
        fun of(d: ByteArray): Double? = raw(d).let { if (error != null && it == error) null else it * factor + offset }
    }
    /** "a:b,c..d:e,20@1-30,*:0": what a number means. */
    class Rule(text: String) {
        private class Case(val from: Double, val to: Double, val gives: Double?, val keep: ClosedFloatingPointRange<Double>?)
        private val times: Double; private val plus: Double; private val cases: List<Case>; private val other: Double?
        init {
            val m = Regex("^\\*([0-9.]+)(-?[0-9.]+)$").matchEntire(text)
            times = m?.groupValues?.get(1)?.toDouble() ?: 1.0; plus = m?.groupValues?.get(2)?.toDouble() ?: 0.0
            val parts = if (m != null || text == "-") emptyList() else text.split(',').map { it.split(':') }
            other = parts.firstOrNull { it[0] == "*" }?.get(1)?.toDouble()
            cases = parts.filter { it[0] != "*" }.map { (a, b) -> val (x, y) = if (".." in a) a.split("..").map(String::toDouble) else listOf(a.toDouble(), a.toDouble()); val k = b.split('@')
                Case(x - .001, y + .001, k[0].toDoubleOrNull(), k.getOrNull(1)?.split('-')?.map(String::toDouble)?.let { (p, q) -> p..q }) }
        }
        /** [own]: what the screen shows now; kept where the car says it only roughly. Null: the number means nothing. */
        fun of(v: Double, own: Double = Double.NaN): Double? {
            if (cases.isEmpty() && other == null) return v * times + plus
            val c = cases.firstOrNull { v in it.from..it.to } ?: return other
            return if (c.keep != null && own in c.keep) own else c.gives ?: v
        }
    }
    class Read(val name: String, val from: List<Pair<String, Int>>, val rule: Rule, val flags: Map<String, String>)
    class Write(val id: Int, val start: Int, val length: Int, val from: List<Pair<String, Int>>, val rule: Rule)
    class Step(val id: Int, val start: Int, val length: Int, val name: String)
    class Warn(val alert: CarAlert, val source: String, val rule: Rule)

    val messages: Map<Int, Message>; val sources: Map<String, Source>; val reads: List<Read>; val writes: List<Write>; val steps: List<Step>; val warns: List<Warn>
    /** Controls the maker's list has no command for: they travel in our own messages. */
    val extra: Set<String>
    /** What the maker's list says only roughly or only once: our own messages say it exactly, when the car sends them. */
    val exact: Set<String>

    init {
        val rows = text.lineSequence().filter { it.isNotBlank() && it[0] != '#' }.map { it.split('\t') }.groupBy { it[0] }
        fun of(k: String) = rows[k].orEmpty()
        fun terms(s: String) = s.split('+').map { t -> t.split('*').let { it[0] to (it.getOrNull(1)?.toInt() ?: 1) } }
        messages = of("M").associate { r -> r[1].toInt(16) to Message(r[1].toInt(16), r[2].toInt(), r[3].toInt(), r[4].toInt(), r[5].toInt(), r[6] == "1", r[7].takeIf { it != "-" }?.chunked(2)?.map { it.toInt(16).toByte() }?.toByteArray()) }
        sources = of("S").associate { r -> r[1] to Source(r[1], r[2].toInt(16), r[3].toInt(), r[4].toInt(), r[5] == "1", r[6].toDouble(), r[7].toDouble(), r[8].toLongOrNull(), r[9].toInt()) }
        reads = of("R").map { r -> Read(r[1], terms(r[2]), Rule(r[3]), r.getOrElse(4) { "" }.split(' ').filter { it.isNotBlank() }.associate { f -> f.substringBefore('=') to f.substringAfter('=', "") }) }
        writes = of("W").map { r -> Write(r[1].toInt(16), r[2].toInt(), r[3].toInt(), terms(r[4]), Rule(r[5])) }
        steps = of("P").map { r -> Step(r[1].toInt(16), r[2].toInt(), r[3].toInt(), r[4]) }
        warns = of("A").mapNotNull { r -> CarAlert.entries.firstOrNull { it.name == r[1] }?.let { Warn(it, r[2], Rule(r[3])) } }
        extra = of("X").flatMap { it.drop(1) }.toSet(); exact = of("E").flatMap { it.drop(1) }.toSet()
    }

    companion object {
        const val FILE = "car-bus.tsv"
        /** Our own messages on the maker's bus have long numbers, so they can't meet the maker's: [CanMap]'s layout, this much higher. */
        const val OWN = 0x18FE0000
        fun raw(d: ByteArray, start: Int, length: Int, signed: Boolean = false): Long {
            var v = 0L
            for (i in 0 until length) { val b = start + i; if (b shr 3 < d.size) v = v or ((d[b shr 3].toLong() shr (b and 7) and 1) shl i) }
            return if (signed && length < 64 && v shr (length - 1) and 1 == 1L) v - (1L shl length) else v
        }
        fun put(d: ByteArray, start: Int, length: Int, v: Long) { for (i in 0 until length) { val b = start + i; val bit = 1 shl (b and 7); d[b shr 3] = (if (v shr i and 1 == 1L) d[b shr 3].toInt() or bit else d[b shr 3].toInt() and bit.inv()).toByte() } }
        private fun crc(c0: Int, b: Int, bits: Int, poly: Int): Int { var c = c0 xor ((b and 255) shl (bits - 8)); repeat(8) { c = if (c shr (bits - 1) and 1 == 1) (c shl 1) xor poly else c shl 1 }; return c and ((1 shl bits) - 1) }
        /** The two checksums cars use (AUTOSAR profiles 5 and 11). */
        fun sum(d: ByteArray, m: Message): Int = if (m.profile == 5) { var c = 0xFFFF; for (i in 2 until d.size) c = crc(c, d[i].toInt(), 16, 0x1021); crc(crc(c, m.dataId, 16, 0x1021), m.dataId shr 8, 16, 0x1021) }
            else { var c = crc(crc(0xFF, m.dataId, 8, 0x1D), m.dataId shr 8, 8, 0x1D); for (i in 1 until d.size) c = crc(c, d[i].toInt(), 8, 0x1D); c xor 0xFF }
        fun fine(d: ByteArray, m: Message): Boolean = d.size == m.size && (m.profile == 0 || sum(d, m) == if (m.profile == 5) (d[0].toInt() and 255) or ((d[1].toInt() and 255) shl 8) else d[0].toInt() and 255)
        fun count(d: ByteArray, m: Message): Int = when (m.profile) { 5 -> d[2].toInt() and 255; 11 -> d[1].toInt() and 255 shr 4; else -> -1 }
        fun protect(d: ByteArray, m: Message, count: Int) {
            if (m.profile == 5) { d[2] = count.toByte(); val c = sum(d, m); d[0] = c.toByte(); d[1] = (c shr 8).toByte() }
            else if (m.profile == 11) { d[1] = (d[1].toInt() and 15 or (count % 15 shl 4)).toByte(); d[0] = sum(d, m).toByte() }
        }
    }
}

/** One message on a bus with long numbers and long data. */
class BusFrame(val id: Int, val long: Boolean, val fd: Boolean, val data: ByteArray)

/** Several messages in one network packet (the format of the open tool "cannelloni"). */
object BusPacket {
    fun write(number: Int, l: List<BusFrame>): ByteArray {
        val o = java.io.ByteArrayOutputStream(); o.write(2); o.write(0); o.write(number and 255); o.write(l.size shr 8); o.write(l.size)
        for (f in l) { val i = if (f.long) f.id or (1 shl 31) else f.id; for (s in 24 downTo 0 step 8) o.write(i ushr s and 255); o.write(if (f.fd) f.data.size or 128 else f.data.size); if (f.fd) o.write(1); o.write(f.data) }
        return o.toByteArray()
    }
    /** Calls [take] for each message. False: not ours, or damaged. */
    fun read(p: ByteArray, size: Int, take: (BusFrame) -> Unit): Boolean {
        fun u(i: Int) = p[i].toInt() and 255
        if (size < 5 || u(0) != 2 || u(1) != 0) return false
        var i = 5
        repeat(u(3) shl 8 or u(4)) {
            if (i + 5 > size) return false
            val id = u(i) shl 24 or (u(i + 1) shl 16) or (u(i + 2) shl 8) or u(i + 3); var n = u(i + 4); i += 5
            val fd = n and 128 != 0; n = n and 127; if (fd) i++
            if (n > (if (fd) 64 else 8) || i + n > size) return false
            val long = id < 0; take(BusFrame(id and if (long) 0x1FFFFFFF else 0x7FF, long, fd, p.copyOfRange(i, i + n))); i += n
        }
        return true
    }
}

/**
 * The conversation with a car on its maker's bus. [heard] may come from any thread, thousands of times a second; it only
 * checks and keeps the newest of each message. [tick], ten times a second, turns them into the car on the screen. What is
 * changed on the screen is asked for once; if the car doesn't follow it is asked again, and after that the car is right.
 */
class BusTalk(private val bus: CarBus, private val now: () -> BusCar, private val take: (BusCar) -> Unit, private val put: (BusFrame) -> Unit,
              private val fuel: () -> Boolean = { now().car.energy.fuel }, private val note: (Note) -> Unit = {}, private val clock: () -> Long = System::currentTimeMillis) {
    /** For the list on the screen: a message and what it changed. */
    class Note(val out: Boolean, val id: Int, val data: ByteArray, val words: String)
    private class Last(var data: ByteArray, var at: Long, var count: Int)
    private class Wait(var at: Long, var tries: Int, val from: Float)

    private val last = HashMap<Int, Last>(); private val seen = HashMap<String, Long>(); private val own = HashMap<Int, Last>()
    private val waits = HashMap<String, Wait>(); private val sent = HashMap<Int, Int>()
    private val watched = bus.sources.values.filter { it.hold > 0 }.groupBy { it.id }
    private var told = now(); private var heardAt = NEVER; private var since = NEVER; private var vin = ByteArray(0); private var askedAt = NEVER; private var n = 0
    private val signals = CanMap.messages.flatMap { m -> m.signals.map { it.name to (m to it) } }.toMap()

    /** Something came from the car in the last moments, if only "I am here". */
    val linked: Boolean get() = clock() - heardAt < SILENT
    /** The car's number as its diagnosis gives it, once it has answered. */
    var number: String? = null; private set
    var damaged = 0; private set

    fun restart() = synchronized(this) { last.clear(); seen.clear(); own.clear(); waits.clear(); heardAt = NEVER; since = NEVER; number = null; vin = ByteArray(0); askedAt = NEVER; told = now() }
    /** The screen has become another car: how that one starts out is no wish, the car on the bus knows better. */
    fun adopt() = synchronized(this) { waits.clear(); told = now() }
    fun here() { heardAt = clock() }

    fun heard(f: BusFrame): Unit = synchronized(this) {
        val t = clock()
        if (!f.long && f.id == ANSWER) return diagnosis(f.data)
        if (f.long) {
            // A parked car's diagnosis sleeps, but our own "I am here" says which car it is.
            if (f.id == CarBus.OWN + CanMap.REPORT + CanMap.ALIVE && f.data.size == 8) {
                val ev = CanMap.CARS.getOrNull(f.data[2].toInt())?.contains("-ev") == true
                if (number?.let { it.startsWith("GMSBEV") || it.startsWith("GMSFCEV") } != ev) { number = if (ev) "GMSBEV" else "GMSPTR"; askedAt = NEVER }
                return
            }
            val id = f.id - CarBus.OWN - CanMap.REPORT; if (CanMap.message(id)?.id != id || f.data.size != 8) return
            if ((0..6).sumOf { f.data[it].toInt() and 255 } and 255 != f.data[7].toInt() and 255) { damaged++; return }
            own[id] = Last(f.data, t, 0); return
        }
        val m = bus.messages[f.id] ?: return
        if (!CarBus.fine(f.data, m)) { damaged++; return }
        val c = CarBus.count(f.data, m); val l = last[f.id]
        // The same count again is the same message again, not news.
        if (l != null && c >= 0 && c == l.count) return
        watched[f.id]?.forEach { s -> if (s.raw(f.data) == 1L) seen[s.key] = t }
        if (l == null) last[f.id] = Last(f.data, t, c) else { l.data = f.data; l.at = t; l.count = c }
    }

    /** "What is your number?" comes back in three parts. */
    private fun diagnosis(d: ByteArray) {
        if (d.size < 8) return
        when (d[0].toInt() and 255 shr 4) {
            1 -> if (d[2].toInt() and 255 == 0x62) { vin = d.copyOfRange(5, 8); put(BusFrame(ASK, false, false, byteArrayOf(0x30, 0, 0, 0, 0, 0, 0, 0))) }
            2 -> { vin += d.copyOfRange(1, 8); if (vin.size >= 17) { number = String(vin, 0, 17, Charsets.US_ASCII).takeIf { s -> s.all { it.isLetterOrDigit() } }; vin = ByteArray(0) } }
        }
    }

    private fun old(m: CarBus.Message, l: Last, t: Long) = m.every > 0 && t - l.at > maxOf(1000L, 5L * m.every)
    private fun value(key: String, t: Long): Double? {
        val s = bus.sources[key] ?: return null; val l = last[s.id] ?: return null; val m = bus.messages.getValue(s.id)
        if (old(m, l, t)) return null
        return if (s.hold > 0) if (t - (seen[key] ?: NEVER) < s.hold) 1.0 else 0.0 else s.of(l.data)
    }
    private fun raw(x: CanMap.Signal, v: Float) = Math.round((v - x.offset) / x.scale).coerceIn(0, x.max)

    /** Call after anything on the screen's car changed; it asks the car for nothing when no control differs. */
    fun changed(): Unit = synchronized(this) {
        val s = now(); val before = told; told = s; if (!linked) return
        val names = CanMap.messages.filter { !it.fromCar }.flatMap { m -> m.signals.filter { raw(it, it.get(s)) != raw(it, it.get(before)) } }
        if (names.isEmpty()) return
        val t = clock(); names.forEach { waits[it.name] = Wait(t, 1, it.get(before)) }
        ask(names.map { it.name }.toSet())
    }

    private fun ask(names: Set<String>) {
        val done = HashSet<String>(); val other = HashSet<String>()
        fun v(n: String) = signals.getValue(n).second.get(told)
        for ((id, l) in bus.writes.filter { it.from.any { f -> f.first in names } }.groupBy { it.id }) {
            val m = bus.messages.getValue(id); val d = m.nothing?.copyOf() ?: last[id]?.data?.copyOf()
            // Such a message starts from the car's last one; a car that sleeps has sent none, so ours goes instead.
            if (d == null) { other += l.flatMap { it.from.map { f -> f.first } }; continue }
            // A message the car sends too carries everything in it each time, so all of ours go along.
            for (w in if (m.nothing != null) l else bus.writes.filter { it.id == id }) w.rule.of(w.from.sumOf { (n, k) -> v(n).toDouble() * k })?.let { CarBus.put(d, w.start, w.length, Math.round(it)) }
            send(m, d, l.flatMap { it.from.map { f -> f.first } }.filter { it in names }); done += l.flatMap { it.from.map { f -> f.first } }
        }
        for ((id, l) in bus.steps.filter { it.name in names }.groupBy { it.id }) {
            val m = bus.messages.getValue(id); val base = last[id]?.data; if (base == null) { other += l.map { it.name }; continue }
            // Whole way: one command. In between: one step of ten percent after the other, from where the glass is.
            val plan = l.associateWith { s -> val to = Math.round(v(s.name)); val from = Math.round(reported(s.name) ?: waits[s.name]?.from ?: 0f); when { to <= 0 -> listOf(3); to >= 100 -> listOf(4); else -> Math.round((to - from) / 10f).let { k -> List(Math.abs(k)) { if (k > 0) 2 else 1 } } } }
            for (k in 0 until plan.values.maxOf { it.size }) { val d = base.copyOf(); bus.steps.filter { it.id == id }.forEach { CarBus.put(d, it.start, it.length, 0) }; for ((s, c) in plan) c.getOrNull(k)?.let { CarBus.put(d, s.start, s.length, it.toLong()) }
                bus.writes.filter { it.id == id }.forEach { w -> w.rule.of(w.from.sumOf { (n, q) -> v(n).toDouble() * q })?.let { CarBus.put(d, w.start, w.length, Math.round(it)) } }
                send(m, d, if (k == 0) l.map { it.name } else emptyList()) }
            done += l.map { it.name }
        }
        val ours = names.filter { (it !in done || it in EXACT_TOO) && (it in bus.extra || it in EXACT_TOO || it in other) }
        for (m in ours.map { signals.getValue(it).first }.toSet()) {
            val f = CanFrame.of(m.id, CanMap.payload(m, told), n++); val d = ByteArray(8) { f.data[it].toByte() }
            put(BusFrame(CarBus.OWN + m.id, true, false, d)); note(Note(true, CarBus.OWN + m.id, d, words(m.signals.map { it.name }.filter { it in ours }, told)))
        }
    }
    private fun send(m: CarBus.Message, d: ByteArray, names: List<String>) {
        val c = ((sent[m.id] ?: last[m.id]?.count ?: 0) + 1).let { if (m.profile == 11) it % 15 else it and 255 }; sent[m.id] = c
        CarBus.protect(d, m, c); put(BusFrame(m.id, false, m.fd, d)); if (names.isNotEmpty()) note(Note(true, m.id, d, words(names, told)))
    }
    private fun words(names: List<String>, s: BusCar) = names.distinct().joinToString(", ") { n -> signals.getValue(n).second.let { x -> "${x.label} ${x.words.getOrNull(x.get(s).toInt()) ?: "%.1f".format(java.util.Locale.US, x.get(s)).removeSuffix(".0") + when (x.unit) { "" -> ""; "C" -> "°C"; "%" -> "%"; else -> " ${x.unit}" }}" } }

    /** What our own messages say about [name], if this car sends them. */
    private fun reported(name: String): Float? { val (m, x) = signals[name] ?: return null; val d = own[m.id]?.takeIf { clock() - it.at < SILENT }?.data ?: return null; val b = d[x.at].toInt() and 255; return (if (x.bit >= 0) b shr x.bit and 1 else b.coerceAtMost(x.max)) * x.scale + x.offset }

    /** Call ten times a second. */
    fun tick(): Unit = synchronized(this) {
        val t = clock(); if (!linked) { since = NEVER; clear(); return }
        if (since == NEVER) since = t
        if ((number?.length ?: 0) < 17 && last.isNotEmpty() && t - askedAt > 3000) { askedAt = t; put(BusFrame(ASK, false, false, byteArrayOf(3, 0x22, 0xF1.toByte(), 0x90.toByte(), 0, 0, 0, 0))) }
        // First what the screen has changed a moment ago, or this older news would undo it.
        changed()
        var s = now(); val before = s; val again = HashSet<String>(); val moved = HashMap<Int, ArrayList<String>>()
        fun hear(name: String, v: Float, id: Int) {
            val (_, x) = signals[name] ?: return; val has = raw(x, x.get(s)); val says = raw(x, v)
            val w = waits[name]
            if (has == says) { if (w != null && t - w.at > 250) waits.remove(name); return }
            if (w != null) {
                if (bus.steps.any { it.name == name } && Math.abs(x.get(s) - v) <= 5f && t - w.at > 250) waits.remove(name)
                else if (t - w.at < 500L * w.tries) return
                else if (w.tries < 3) { w.tries++; w.at = t; again += name; return } else waits.remove(name)
            }
            s = x.set(s, v); moved.getOrPut(id) { ArrayList() } += name
        }
        val electric = !fuel()
        for (r in bus.reads) {
            if ("fuel" in r.flags && electric || "electric" in r.flags && !electric) continue
            if (r.name in bus.exact && reported(r.name) != null) continue
            val parts = r.from.map { (k, w) -> (value(k, t) ?: return@map null) * w }; if (parts.any { it == null }) continue
            var v = parts.sumOf { it!! }; val id = bus.sources.getValue(r.from[0].first).id
            r.flags["mph"]?.let { if (value(it, t) == 1.0) v *= 1.609344 }
            r.flags["kpa"]?.let { v = when (value(it, t)) { 1.0 -> v / 100; 2.0 -> v; else -> v * .06894757 } }
            val x = signals[r.name]?.second
            val y = r.rule.of(v, x?.get(s)?.toDouble() ?: Double.NaN)?.let { a -> r.flags["max"]?.toDouble()?.let { minOf(a, it) } ?: a }?.toFloat() ?: continue
            when (r.name) {
                "CabinTemp" -> if (Math.abs(s.car.cabinTemp - y) >= .5f) s = s.copy(car = s.car.copy(cabinTemp = y))
                "RangeKm" -> { val p = s.car.energy.batteryPct; if (p >= 3f && Math.abs(s.car.energy.rangeKm - y) >= 3) s = s.copy(car = s.car.copy(energy = s.car.energy.copy(fullRangeKm = Math.round(y / p * 100)))) }
                "Fuel" -> if (Math.abs(s.car.energy.batteryPct - y) >= .2f) s = s.copy(car = s.car.copy(energy = s.car.energy.copy(batteryPct = y)))
                "Ignition" -> {}
                else -> hear(r.name, y, id)
            }
        }
        val doc = bus.reads.filter { r -> r.name !in bus.exact && r.from.all { value(it.first, t) != null } && !("fuel" in r.flags && electric) && !("electric" in r.flags && !electric) }.mapTo(HashSet()) { it.name }
        // What the maker's messages don't say, or don't say while the car sleeps, our own may.
        for (n in signals.keys) if (n !in doc) { if (n !in LOCAL) reported(n)?.let { hear(n, if (n.startsWith("Temp")) it.coerceAtMost(Climate.TEMP_MAX) else it, CarBus.OWN + CanMap.REPORT + signals.getValue(n).first.id) } }
        // Which tyre is low is the car's to say: it knows its own tyres.
        if (s.car.tyres.lowAt != LOW_HERE && value("tfl", t) != null) s = s.copy(car = s.car.copy(tyres = s.car.tyres.copy(lowAt = LOW_HERE)))
        val alerts = bus.warns.filter { w -> value(w.source, t)?.let { w.rule.of(it) } == 1.0 }.mapTo(java.util.TreeSet()) { it.alert }
        // Woken up and driving, but the number that matters has stopped coming.
        if (t - since > 3000 && value("ign", t) == 1.0) { if (value("spd", t) == null) alerts += CarAlert.NO_SPEED; if (value(if (electric) "soc" else "fuel", t) == null) alerts += CarAlert.NO_LEVEL }
        if (alerts != s.car.alerts) s = s.copy(car = s.car.copy(alerts = alerts.toSet()))
        if (s != before) { told = s; take(s); for ((id, l) in moved) if (l.any { it !in BUSY }) note(Note(false, id, if (id > 0x7FF) own[id - CarBus.OWN - CanMap.REPORT]?.data ?: ByteArray(0) else last[id]?.data ?: ByteArray(0), words(l, s))) }
        if (again.isNotEmpty()) ask(again)
    }
    private fun clear() { val s = now(); if (s.car.alerts.isNotEmpty() || s.car.tyres.lowAt == LOW_HERE) { val c = s.copy(car = s.car.copy(alerts = emptySet(), tyres = s.car.tyres.copy(lowAt = Tyres.LOW_BAR))); told = c; take(c) } }

    companion object {
        const val SILENT = 3000L; private const val NEVER = Long.MIN_VALUE / 2; private const val ASK = 0x7DF; private const val ANSWER = 0x7E8; private const val LOW_HERE = 1.8f
        /** The maker's command for these says less than the screen wants ("on", not "automatic"; no start at all): ours goes along. */
        private val EXACT_TOO = setOf("Headlights", "AirFace", "AirFeet", "AirWindscreen")
        /** The screen counts these itself while it drives. */
        private val LOCAL = setOf("TripKm", "TripTime", "SinceBreak", "TopSpeed")
        /** Moving all the time; not worth a line in the list. */
        private val BUSY = setOf("Speed", "Outside", "BatteryTemp", "ChargePower", "TyreFrontLeft", "TyreFrontRight", "TyreRearLeft", "TyreRearRight", "MistFront", "MistRear", "WindowDriver", "WindowPassenger", "WindowRearLeft", "WindowRearRight")
    }
}
