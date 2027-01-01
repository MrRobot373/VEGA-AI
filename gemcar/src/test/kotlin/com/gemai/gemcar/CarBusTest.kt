package com.gemai.gemcar

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The conversation with a car on its maker's bus. The messages here are made up: a real list isn't part of the source. */
class CarBusTest {
    private val bus = CarBus("""
        M	111	16	5	4660	20	1	-
        M	222	8	11	291	200	0	-
        M	333	8	0	0	0	0	FFFF000000000000
        M	444	8	0	0	200	0	-
        S	spd	111	32	10	0	0.5	0	1023	0
        S	lock	222	16	2	0	1	0	3	0
        S	left	222	20	2	0	1	0	3	1000
        S	right	222	22	2	0	1	0	3	1000
        S	temp	333	0	8	0	0.5	14	-	0
        S	win	444	24	3	0	1	0	7	0
        S	hot	111	48	2	0	1	0	3	0
        R	Speed	spd	-
        R	Locked	lock	0:1,1:0
        R	TurnSignal	left*1+right*2	0:0,1:1,2:2,3:0
        R	TempDriver	temp	15..32:=
        R	WindowDriver	win	0:0,1:20@1-30,2:60@31-99,3:100
        W	222	24	2	Locked	0:0,1:1
        W	222	26	2	TurnSignal	1:1,*:0
        W	333	0	8	TempDriver	*2-28
        P	444	32	3	WindowDriver
        A	ENGINE_HOT	hot	1:1,*:0
        X	Sunroof	WiperMode
    """.trimIndent().replace(Regex(" +"), ""))
    private var t = 10_000L; private var car = BusCar(); private val out = ArrayList<BusFrame>(); private var n = 0
    private val talk = BusTalk(bus, { car }, { car = it }, { out += it }, fuel = { true }, clock = { t })

    private fun frame(id: Int, vararg bits: Triple<Int, Int, Long>, count: Int = n++): BusFrame { val m = bus.messages.getValue(id); val d = ByteArray(m.size); bits.forEach { (s, l, v) -> CarBus.put(d, s, l, v) }; CarBus.protect(d, m, count); return BusFrame(id, false, m.fd, d) }
    private fun hear(f: BusFrame) { talk.here(); talk.heard(f) }
    private fun wait(ms: Int) { repeat(ms / 100) { t += 100; talk.here(); talk.tick() } }
    private fun sent(id: Int) = out.filter { it.id == id }

    @Test fun `the checksums are the published ones`() {
        // "123456789" gives 0x29B1 and 0x4B with the two polynomials (CRC-16/CCITT-FALSE, CRC-8/SAE-J1850); the data ID is the last, or first, two bytes here.
        val a = ByteArray(2) + "1234567".toByteArray(); assertEquals(0x29B1, CarBus.sum(a, CarBus.Message(1, 9, 5, 0x3938, 0, false, null)))
        val b = ByteArray(1) + "3456789".toByteArray(); assertEquals(0x4B, CarBus.sum(b, CarBus.Message(1, 8, 11, 0x3231, 0, false, null)))
    }
    @Test fun `packets survive the network`() {
        val l = listOf(BusFrame(0x123, false, false, byteArrayOf(1, 2, 3)), BusFrame(0x18FE02A0, true, false, ByteArray(8) { it.toByte() }), BusFrame(0x7DF, false, true, ByteArray(64) { (it * 3).toByte() }))
        val p = BusPacket.write(7, l); val back = ArrayList<BusFrame>(); assertTrue(BusPacket.read(p, p.size) { back += it })
        assertEquals(l.map { listOf(it.id, it.long, it.fd, it.data.toList()) }, back.map { listOf(it.id, it.long, it.fd, it.data.toList()) })
        assertFalse(BusPacket.read(p, p.size - 1) {}); assertFalse(BusPacket.read(byteArrayOf(9, 9, 9, 9, 9), 5) {})
    }
    @Test fun `what the car says is on the screen`() {
        hear(frame(0x111, Triple(32, 10, 146), Triple(48, 2, 1))); hear(frame(0x222, Triple(16, 2, 1), Triple(22, 2, 1))); hear(frame(0x333, Triple(0, 8, 15))); hear(frame(0x444, Triple(24, 3, 2))); wait(100)
        assertEquals(73, car.car.speedKmh); assertFalse(car.car.body.locked); assertEquals(Turn.RIGHT, car.car.lights.turn); assertEquals(21.5f, car.car.climate.driverTemp); assertEquals(.6f, car.car.windows.fl)
        assertEquals(setOf(CarAlert.ENGINE_HOT), car.car.alerts); assertEquals("Engine too hot", car.car.warnings.first())
        // A blinking lamp that stays dark is off.
        hear(frame(0x222, Triple(16, 2, 1))); wait(1200); assertEquals(Turn.OFF, car.car.lights.turn)
    }
    @Test fun `damaged, repeated and impossible messages are not believed`() {
        hear(frame(0x111, Triple(32, 10, 100), count = 5)); wait(100); assertEquals(50, car.car.speedKmh)
        hear(frame(0x111, Triple(32, 10, 200), count = 6).also { it.data[9] = 1 }); wait(100); assertEquals(50, car.car.speedKmh); assertEquals(1, talk.damaged)
        hear(frame(0x111, Triple(32, 10, 240), count = 5)); wait(100); assertEquals(50, car.car.speedKmh)
        hear(frame(0x111, Triple(32, 10, 1023), count = 7)); wait(100); assertEquals(50, car.car.speedKmh)
    }
    @Test fun `a change on the screen is asked for once, again when nothing happens, and then the car is right`() {
        hear(frame(0x222, Triple(20, 2, 0))); wait(300); assertTrue(car.car.body.locked)
        car = car.copy(car = car.car.copy(body = car.car.body.copy(locked = false))); talk.changed()
        assertEquals(1, sent(0x222).size); sent(0x222)[0].let { assertTrue(CarBus.fine(it.data, bus.messages.getValue(0x222))); assertEquals(0L, CarBus.raw(it.data, 24, 2)) }
        hear(frame(0x222)); wait(400); assertFalse("still waiting", car.car.body.locked)
        repeat(50) { hear(frame(0x222)); wait(100) }; assertEquals(3, sent(0x222).size); assertTrue(car.car.body.locked)
    }
    @Test fun `when the car follows nothing is repeated`() {
        hear(frame(0x333, Triple(0, 8, 15))); wait(300)
        car = car.copy(car = car.car.copy(climate = car.car.climate.copy(driverTemp = 24f))); talk.changed(); sent(0x333).single().let { assertEquals(20L, CarBus.raw(it.data, 0, 8)); assertEquals("the rest asks for nothing", -1, it.data[1].toInt()) }
        hear(frame(0x333, Triple(0, 8, 20))); wait(3000); assertEquals(1, sent(0x333).size); assertEquals(24f, car.car.climate.driverTemp)
    }
    @Test fun `a window goes in steps of ten or the whole way`() {
        hear(frame(0x444)); wait(300)
        fun window(v: Float) { out.clear(); car = car.copy(car = car.car.copy(windows = car.car.windows.copy(fl = v))); talk.changed() }
        window(.3f); assertEquals(listOf(2L, 2L, 2L), sent(0x444).map { CarBus.raw(it.data, 32, 3) })
        hear(frame(0x444, Triple(24, 3, 1))); wait(900); assertEquals(.3f, car.car.windows.fl)
        window(1f); assertEquals(listOf(4L), sent(0x444).map { CarBus.raw(it.data, 32, 3) }); hear(frame(0x444, Triple(24, 3, 3))); wait(900)
        window(0f); assertEquals(listOf(3L), sent(0x444).map { CarBus.raw(it.data, 32, 3) })
    }
    @Test fun `what the list has no command for travels in our own message`() {
        hear(frame(0x222)); wait(300); car = car.copy(car = car.car.copy(body = car.car.body.copy(sunroofOpen = true))); talk.changed()
        val f = out.single { it.long }; assertEquals(0x18FE02C0, f.id); assertArrayEquals(CanMap.payload(CanMap.message(0x2C0)!!, car), IntArray(6) { f.data[it].toInt() and 255 })
    }
    @Test fun `becoming another car asks for nothing`() { hear(frame(0x333, Triple(0, 8, 15))); wait(300); car = BusCar(CarState(climate = Climate(driverTemp = 18f))); talk.adopt(); talk.changed(); wait(200); assertTrue(sent(0x333).isEmpty()); assertEquals(21.5f, car.car.climate.driverTemp) }
    @Test fun `silence is noticed`() { hear(frame(0x111, Triple(48, 2, 1))); wait(200); assertTrue(talk.linked); t += 4000; talk.tick(); assertFalse(talk.linked); assertTrue(car.car.alerts.isEmpty()) }
}
