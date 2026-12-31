package com.gemai.gemcar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CanTest {
    private var n = 0
    private val count = { n++ }

    @Test fun `a control becomes one message and back`() {
        val a = BusCar(); val b = BusCar(CarState(windows = Windows(fl = .7f)))
        val f = CanMap.changes(a, b, count).single()
        assertEquals("2A0#460000000000", f.toString().take(16)); assertTrue(f.ok)
        assertEquals(b, CanMap.apply(a, f))
        assertEquals("Driver window 70%", CanMap.describe(f, a))
        assertEquals(f, CanFrame.parse(f.toString()))
    }

    /** Everything the voice and the panels can change on the car survives the trip over the bus. */
    @Test fun `the whole car survives the trip`() {
        val s = BusCar(CarState(
            body = Body(frunkOpen = true, chargePortOpen = true, locked = false, openDoors = setOf(WindowPos.FRONT_LEFT, WindowPos.REAR_RIGHT), trunkOpen = true, sunroofOpen = true, bonnetOpen = true, fuelFlapOpen = true),
            climate = Climate(on = true, driverTemp = 19.5f, passengerTemp = 24f, fan = 3, ac = false, recirculate = true, frontDefrost = true, rearDefrost = true),
            seats = Seats(.5f, 0f, -1f, 0f), mood = MoodLight(true, 0x4D9DFF), windows = Windows(.7f, 0f, 1f, .05f), wipers = Wipers(WiperMode.HIGH, 3),
            lights = Lights(true, HeadlightMode.ON, true, Turn.LEFT), childLock = true,
            comfort = Comfort(heatRear = listOf(1, 0, 3), heatPassenger = 3, ventDriver = 2, steeringHeat = true, auto = true, maxAc = true, airFace = false, airFeet = true, airWindshield = true, passengerBelted = false, rearBelted = listOf(true, false, true), occupied = listOf(true, true, false, true, false), rider = Rider.PET),
            weather = Weather(2, .8f, .25f), trip = Trip(42_000f, 3600f, 2400f, 96), tyres = Tyres(2.4f, 2.5f, 1.8f, 2.52f),
            energy = Energy(charging = true, chargeLimit = 80, chargeKw = Energy.AC_KW), gear = Gear.D, speedKmh = 62, outsideTemp = 31.5f), setOf("rearFog", "foldMirrors", "glovebox", "domeLights"))
        val got = CanMap.report(s, count).fold(BusCar()) { c, f -> CanMap.apply(c, f)!! }
        for (m in CanMap.messages) assertEquals(m.name, CanMap.payload(m, s).toList(), CanMap.payload(m, got).toList())
        val (c, on) = s; val g = got.car
        assertEquals(c.climate, g.climate); assertEquals(c.lights, g.lights); assertEquals(c.mood, g.mood); assertEquals(c.windows, g.windows); assertEquals(c.body.openDoors, g.body.openDoors)
        assertEquals(on, got.on); assertEquals(c.body, g.body); assertEquals(c.comfort.heatRear, g.comfort.heatRear); assertEquals(80, g.energy.chargeLimit); assertTrue(g.energy.charging); assertEquals(Gear.D, g.gear); assertEquals(62, g.speedKmh); assertEquals(31.5f, g.outsideTemp)
        assertEquals(c.trip, g.trip); assertEquals(c.weather, g.weather); assertEquals(c.comfort.occupied, g.comfort.occupied); assertEquals(c.comfort.belted, g.comfort.belted); assertEquals(Rider.PET, g.comfort.rider); assertEquals(1.8f, g.tyres.rl, .01f)
        assertTrue("nothing left to send", CanMap.changes(s, got, count).isEmpty())
    }

    @Test fun `a damaged or unknown message changes nothing`() {
        val f = CanMap.report(BusCar(), count).first()
        assertNull(CanMap.apply(BusCar(), CanFrame(f.id, f.data.copyOf().also { it[0] = it[0] xor 1 })))
        assertNull(CanMap.apply(BusCar(), CanFrame.of(0x7FF, intArrayOf(1), 0)))
        assertNull(CanFrame.parse("2A0#01")); assertNull(CanFrame.parse("hello"))
    }

    @Test fun `the list for CAN tools holds every message once each way`() {
        val d = CanMap.dbc()
        val ids = d.lines().filter { it.startsWith("BO_") }.map { it.split(' ')[1] }
        assertEquals("one each way, driving only from the car, and both here-I-ams", CanMap.messages.size * 2 - CanMap.messages.count { it.fromCar } + 2, ids.size); assertEquals(ids.size, ids.toSet().size)
        assertTrue(" SG_ TempDriver : 0|8@1+ (0.5,0.0) [0.0|127.5] \"C\" CAR" in d)
        assertTrue("VAL_ 544 Headlights 3 \"on\" 2 \"auto\" 1 \"parking\" 0 \"off\" ;" in d)
        for (m in CanMap.messages) { val bits = m.signals.map { it.at to it.bit }; assertEquals(m.name + " has overlapping signals", bits.size, bits.toSet().size) }
    }

    @Test fun `the laptop car uses the same list`() {
        val f = java.io.File("../laptopcar/can-table.json"); val dbc = java.io.File("../laptopcar/gem-car.dbc")
        if (System.getProperty("writeTable") == "yes" || System.getenv("WRITE_CAN_TABLE") == "yes") { f.parentFile.mkdirs(); f.writeText(CanMap.json()); dbc.writeText(CanMap.dbc()) }
        assertEquals("run the tests with WRITE_CAN_TABLE=yes after changing the list", CanMap.json(), f.readText()); assertEquals(CanMap.dbc(), dbc.readText())
    }
}

/** The two adapter languages. The expected bytes follow the published sources of the adapters' firmware (slcan.c, gs_usb.h). */
class CanUsbTest {
    private val f = CanFrame.of(0x2A0, intArrayOf(70, 0, 100, 5), 9)
    private fun hex(b: ByteArray) = b.joinToString("") { "%02X".format(it) }

    @Test fun `slcan there and back, in any pieces and with answers in between`() {
        assertEquals("t2A0846006405000009B8\r", String(Slcan.encode(f)))
        assertTrue("an empty line would repeat the last message", Slcan.open.none { it.size < 2 || it.first() == 13.toByte() })
        val all = "\r".toByteArray() + Slcan.encode(f) + 7 + "z\r".toByteArray() + "V1013\r".toByteArray() + Slcan.encode(f).dropLast(1).toByteArray() + "1A2B\r".toByteArray() + "t2A08460064\r".toByteArray() + "T000002A0100\r".toByteArray() + Slcan.encode(f)
        for (size in listOf(1, 3, 20, 64, 500)) { val r = Slcan.Reader(); assertEquals("pieces of $size", listOf(f, f, f), all.toList().chunked(size).flatMap { r.feed(it.toByteArray()) }) }
    }

    @Test fun `candleLight there and back`() {
        val b = Candle.encode(f, 3)
        assertEquals("03000000A002000008000000" + "46006405000009B8", hex(b))
        assertNull("our own message coming back", Candle.decode(b))
        val rx = b.copyOf().also { for (i in 0..3) it[i] = -1 }
        assertEquals(f, Candle.decode(rx)); assertEquals("with a time stamp", f, Candle.decode(rx + byteArrayOf(1, 2, 3, 4)))
        assertNull(Candle.decode(rx.copyOf(12))); val err = rx.copyOf().also { it[7] = 0x20 }; assertNull(Candle.decode(err)); assertTrue(Candle.isError(err, 20)); assertTrue(!Candle.isError(rx, 20))
    }

    @Test fun `every chip gets exactly 500 kbit a second`() {
        fun limits(clock: Int, t1: Int, t2: Int, jump: Int, div: Int) = java.nio.ByteBuffer.allocate(40).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply { for (x in listOf(0, clock, 1, t1, 1, t2, jump, 1, div, 1)) putInt(x) }.array()
        for ((clock, l) in listOf(48_000_000 to limits(48_000_000, 16, 8, 4, 1024), 48_000_000 to limits(48_000_000, 256, 128, 128, 512), 170_000_000 to limits(170_000_000, 256, 128, 128, 512), 160_000_000 to limits(160_000_000, 256, 128, 128, 512), 80_000_000 to limits(80_000_000, 256, 128, 128, 512), 170_000_000 to limits(170_000_000, 16, 8, 4, 1024))) {
            val t = java.nio.ByteBuffer.wrap(Candle.timing(l)!!).order(java.nio.ByteOrder.LITTLE_ENDIAN).let { b -> IntArray(5) { b.int } }
            val parts = 1 + t[0] + t[1] + t[2]
            assertEquals(500_000L * t[4] * parts, clock.toLong()); assertEquals("sample point", .875, (1.0 + t[0] + t[1]) / parts, .03)
            println("TIMING " + hex(Candle.timing(l)!!) + hex(java.nio.ByteBuffer.allocate(4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(clock).array()))
        }
        assertNull(Candle.timing(limits(1_000_000, 16, 8, 4, 1024)))
    }

    @Test fun `only CAN adapters are taken`() {
        assertEquals(CanUsb.CANDLE, CanUsb.of(0x1D50, 0x606F, "canable2 gs_usb", false)); assertEquals(CanUsb.SLCAN, CanUsb.of(0x16D0, 0x117E, "CANable2 b158aa7", true))
        assertEquals(CanUsb.SLCAN, CanUsb.of(0x0483, 0x5740, "USB2CAN", true))
        for (n in listOf("STM32 Virtual ComPort", "Barcode Scanner", "Quectel EG25 modem", "GNSS receiver", "", "American Megatrends")) assertNull(n, CanUsb.of(0x0483, 0x5740, n, true))
    }
}

/** The screen's half of the conversation, against a small car that behaves. */
class CanTalkTest {
    private var time = 0L; private var car = BusCar(); private val out = mutableListOf<CanFrame>(); private var n = 0
    private lateinit var talk: CanTalk
    private fun make() { talk = CanTalk({ car }, { car = it; talk.changed() }, { out += it }, { intArrayOf(2, 77) }, { time }) }
    private fun alive(needs: Boolean = false, heard: Int = 77) = talk.heard(CanFrame.of(0x500, intArrayOf(if (needs) 1 else 0, heard), n++))
    private fun report(id: Int, s: BusCar) = talk.heard(CanFrame.of(id + 0x400, CanMap.payload(CanMap.message(id)!!, s), n++))
    private fun windows(v: Float) = BusCar(car.car.copy(windows = Windows(fl = v)))
    private fun sent() = out.filter { it.id != CanMap.ALIVE }.also { out.clear() }

    @Test fun `a change goes out once and an old report doesn't undo it`() {
        make(); alive(); talk.tick(); out.clear()
        val before = car; car = windows(.7f); talk.changed(); talk.changed()
        assertEquals(listOf(0x2A0), sent().map { it.id })
        time += 50; report(0x2A0, before); assertEquals(.7f, car.car.windows.fl)
        time += 50; report(0x2A0, car); time += 5000; alive(); talk.tick(); assertTrue(sent().isEmpty())
        // Later the car itself closes the window: the screen follows and sends nothing back.
        report(0x2A0, before); assertEquals(0f, car.car.windows.fl); assertTrue(sent().isEmpty())
    }

    @Test fun `an old report that arrives before the change is out doesn't undo it`() {
        make(); alive(); talk.tick(); out.clear()
        val before = car; car = windows(1f).copy(on = setOf("rearFog"))
        report(0x220, before); report(0x2A0, before)
        assertEquals(1f, car.car.windows.fl); assertEquals(setOf("rearFog"), car.on); assertEquals(setOf(0x2A0, 0x220), sent().map { it.id }.toSet())
    }

    @Test fun `without an answer it asks again, then believes the car`() {
        make(); alive(); talk.tick(); out.clear()
        val before = car; car = windows(1f); talk.changed(); assertEquals(1, sent().size)
        repeat(28) { time += 100; alive(); report(0x2A0, before); talk.tick() }
        assertEquals("repeated twice", 2, sent().size); assertEquals(1f, car.car.windows.fl)
        time += 400; alive(); report(0x2A0, before); assertEquals("the car won't do it", 0f, car.car.windows.fl); assertTrue(sent().isEmpty())
    }

    @Test fun `a car that asks gets everything, and a silent one is noticed`() {
        make(); car = windows(.3f).copy(on = setOf("foldMirrors")); talk.changed(); out.clear(); assertTrue(!talk.linked)
        alive(needs = true); val all = sent(); assertEquals(CanMap.messages.count { !it.fromCar }, all.size)
        assertEquals(car, all.fold(BusCar()) { c, f -> CanMap.apply(c, f)!! }); assertTrue(talk.linked)
        alive(needs = true); assertTrue("not twice in a row", sent().isEmpty())
        time += 3000; assertTrue(!talk.linked)
    }

    /** The other app had the adapter until now: the car still reports what that one wanted. */
    @Test fun `reports meant for another screen don't count`() {
        make(); val other = windows(1f)
        alive(heard = 5); report(0x2A0, other); assertEquals(0f, car.car.windows.fl); assertTrue(talk.linked)
        alive(needs = true); assertEquals("ours", 0, sent().first { it.id == 0x2A0 }.data[0]); report(0x2A0, other); assertEquals("an old report on its way", 0f, car.car.windows.fl)
        report(0x2A0, car); report(0x2A0, other); assertEquals("now the car means us", 1f, car.car.windows.fl)
    }

    @Test fun `a real car that knows nothing of this is believed after a moment`() {
        make(); val real = windows(.4f); report(0x2A0, real); assertEquals(0f, car.car.windows.fl)
        repeat(26) { time += 100; report(0x2A0, real) }; assertEquals(.4f, car.car.windows.fl); assertTrue(sent().isEmpty())
    }

    @Test fun `it says who it is, and a new connection starts afresh`() {
        make(); talk.tick(); assertEquals(listOf(2, 77), out.single().data.take(2)); alive(); assertTrue(talk.linked)
        car = windows(.5f); talk.restart(); assertTrue(!talk.linked); talk.changed(); out.clear(); talk.tick(); assertEquals(CanMap.ALIVE, out.single().id)
        out.clear(); alive(needs = true); assertEquals(.5f, sent().fold(BusCar()) { c, f -> CanMap.apply(c, f)!! }.car.windows.fl)
    }

    @Test fun `how the car drives reaches the screen and is never sent`() {
        make(); alive(); report(0x210, BusCar(CarState(gear = Gear.D, speedKmh = 48)))
        assertEquals(48, car.car.speedKmh); assertEquals(Gear.D, car.car.gear); talk.changed(); assertTrue(sent().isEmpty())
        assertTrue(!talk.heard(CanFrame(0x6A0, IntArray(8) { 9 }))); assertTrue(!talk.heard(CanFrame.of(0x123, intArrayOf(1), 0)))
    }
}
