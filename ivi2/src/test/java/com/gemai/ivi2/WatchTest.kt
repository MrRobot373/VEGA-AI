package com.gemai.ivi2

import com.gemai.gemcar.*
import com.gemai.ivi2.core.Garage
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Shot
import com.gemai.ivi2.core.Talk
import com.gemai.ivi2.core.Watch
import com.gemai.ivi2.core.Watch.Act
import com.gemai.ivi2.core.Watch.What
import org.junit.Assert.*
import org.junit.Test

/** When Gem speaks by itself, what it says, and when it keeps quiet. */
class WatchTest {
    private var name: String? = "Priya"; private var limit = 100; private var off = setOf<What>(); private var t = 1_000_000L
    private val eyes = Watch.Eyes({ it !in off }, { name }, { limit })
    private val calm = CarState(gear = Gear.D, speedKmh = 40)
    /** The car stays like this for [ms]; everything Gem says meanwhile. */
    private fun stay(c: CarState, ms: Long): List<Watch.Sight> { val out = ArrayList<Watch.Sight>(); val end = t + ms; while (t < end) { eyes.see(c, t)?.let { eyes.said(it, t); out += it }; t += 350 }; return out }
    private fun CarState.f(b: Comfort.() -> Comfort) = copy(comfort = comfort.b())

    @Test fun `nothing to say about a car that is fine`() { assertTrue(stay(calm, 600_000).isEmpty()); assertTrue(stay(CarState(), 60_000).isEmpty()) }

    @Test fun `the belt, by name, again after a while, and thanks once`() {
        val open = calm.f { copy(driverBelted = false) }
        assertTrue("not while parked", stay(CarState().f { copy(driverBelted = false) }, 20_000).isEmpty())
        val a = stay(open, 200_000); assertEquals(3, a.size); assertEquals("Priya, please put on your seat belt.", a[0].en); assertEquals("Priya, कृपया सीट बेल्ट लगा लीजिए।", a[0].hi); assertTrue("still" in a[1].en); assertTrue(a.all { it.shot == Shot.BELTS && it.act == null })
        val b = stay(calm, 30_000); assertEquals(listOf("Thank you, Priya."), b.map { it.en })
        name = null; assertEquals("Please put on your seat belt.", stay(open, 5000).single().en)
    }
    @Test fun `belts of the others`() {
        assertTrue("front passenger" in stay(calm.f { copy(occupied = listOf(true, true, false, false, false), passengerBelted = false) }, 5000).single().en)
        stay(calm, 10_000); assertEquals("The seat belt at the rear left is open. Please buckle up.", stay(calm.f { copy(occupied = listOf(true, false, true, false, false), rearBelted = listOf(false, true, true)) }, 5000).single().en)
        stay(calm, 10_000); assertEquals("Two seat belts are open: driver and rear right. Please buckle up.", stay(calm.f { copy(occupied = listOf(true, false, false, false, true), driverBelted = false, rearBelted = listOf(true, true, false)) }, 5000).single().en)
        stay(calm, 10_000); assertTrue("an empty seat needs none", stay(calm.f { copy(passengerBelted = false) }, 60_000).isEmpty())
    }
    @Test fun `a door or the boot when driving off`() {
        val boot = CarState(body = Body(trunkOpen = true, locked = false)); assertTrue(stay(boot, 60_000).isEmpty())
        val s = stay(boot.copy(gear = Gear.D), 3000).single(); assertEquals("The boot is still open. Shall I close it?", s.en); assertEquals("डिक्की अभी खुली है। बंद कर दूँ?", s.hi); assertEquals(Act.CLOSE_OPEN, s.act); assertEquals(Shot.REAR, s.shot)
        stay(calm, 10_000); assertEquals("The rear left door and the boot are still open. Shall I close them?", stay(calm.copy(body = Body(trunkOpen = true, openDoors = setOf(WindowPos.REAR_LEFT))), 3000).single().en)
        stay(calm, 10_000); assertEquals(Shot.BONNET, stay(calm.copy(body = Body(bonnetOpen = true)), 3000).single().shot)
    }
    @Test fun `rain and an open window, once a no is a no until the next rain`() {
        val wet = calm.copy(weather = Weather(2), windows = Windows(fr = .5f)); assertTrue(stay(calm.copy(windows = Windows(fr = .5f)), 10_000).isEmpty())
        val s = stay(wet, 3000).single(); assertEquals("It's raining and the front passenger's window is open. Shall I close it?", s.en); assertEquals("बारिश हो रही है और आगे के यात्री की खिड़की खुली है। बंद कर दूँ?", s.hi); assertEquals(Shot.WL, s.shot)
        eyes.no(What.RAIN); assertTrue(stay(wet, 600_000).isEmpty()); stay(calm, 10_000); assertEquals(1, stay(wet, 3000).size)
        stay(calm, 10_000); assertTrue("the sunroof and the windows" in stay(calm.copy(weather = Weather(1), windows = Windows(1f, 1f), body = Body(sunroofOpen = true)), 3000).single().en)
    }
    @Test fun `misted glass, not while it is being cleared`() {
        val m = calm.copy(weather = Weather(fogFront = .6f, fogRear = .6f)); assertEquals("The windscreen is misting up. Shall I clear it?", stay(m, 4000).single().en)
        stay(calm, 10_000); assertTrue(stay(m.copy(climate = Climate(frontDefrost = true, rearDefrost = true)), 60_000).isEmpty())
        assertTrue("rear window" in stay(calm.copy(weather = Weather(fogRear = .8f)), 4000).single().en); assertTrue("a little mist", stay(calm.copy(weather = Weather(fogFront = .2f)), 60_000).isEmpty())
    }
    @Test fun `what the car itself reports, the gravest first and each once`() {
        val s = stay(calm.copy(alerts = setOf(CarAlert.ABS, CarAlert.ENGINE_HOT, CarAlert.OBSTACLE)), 60_000); assertEquals(listOf(CarAlert.ENGINE_HOT, CarAlert.ABS), s.map { it.alert }); assertEquals("The engine is too hot. Please stop somewhere safe and switch it off.", s[0].en)
        stay(calm, 3000); assertEquals("it is back", 1, stay(calm.copy(alerts = setOf(CarAlert.ENGINE_HOT)), 9000).size)
        assertEquals(Watch.Act.TEA, stay(calm.copy(alerts = setOf(CarAlert.TIRED)), 5000).single().act); assertEquals("Engine too hot", calm.copy(alerts = setOf(CarAlert.ENGINE_HOT)).warnings.first())
    }
    @Test fun `the car's number says what kind of car it is`() { assertEquals(listOf(Garage.Kind.ELECTRIC, Garage.Kind.PETROL, null), listOf("GMSBEV00000000001", "GMSPTR00000000001", "MAB123").map { Ivi.kindOf(it) }) }
    @Test fun `which tyre, and how low`() {
        val s = stay(calm.copy(tyres = Tyres(rl = 1.8f)), 5000).single(); assertEquals("The rear left tyre is low, at 1.8 bar. Shall I find a tyre shop nearby?", s.en); assertEquals("पीछे के बाएँ टायर में हवा कम है, 1.8 बार। पास में टायर की दुकान ढूँढूँ?", s.hi)
        assertTrue("26 psi" in Watch.Eyes({ true }, { null }, { 100 }, { true }).let { e -> e.see(calm.copy(tyres = Tyres(fr = 1.8f)), 0); e.see(calm.copy(tyres = Tyres(fr = 1.8f)), 3000)!!.en })
    }
    @Test fun `too fast for the speed that was chosen`() {
        assertTrue(stay(calm.copy(speedKmh = 101), 60_000).isEmpty()); assertTrue("a short burst", stay(calm.copy(speedKmh = 112), 1500).isEmpty()); stay(calm, 1000)
        val a = stay(calm.copy(speedKmh = 112), 20_000); assertEquals("You're above 100, Priya. A little slower, please.", a.single().en)
        assertTrue("just under it and over again", stay(calm.copy(speedKmh = 99), 3000).isEmpty() && stay(calm.copy(speedKmh = 104), 5000).isEmpty())
        limit = 60; stay(calm, 60_000); assertTrue("above 60" in stay(calm.copy(speedKmh = 80), 5000).single().en)
    }
    @Test fun `a tea after two hours, and each hour after`() {
        assertTrue(stay(calm.copy(trip = Trip(1f, 7000f, 7000f)), 10_000).isEmpty())
        val s = stay(calm.copy(trip = Trip(1f, 7300f, 7300f)), 10_000).single(); assertTrue(s.en, "two hours" in s.en); assertTrue("दो घंटे" in s.hi); assertEquals(Act.TEA, s.act)
    }
    @Test fun `somebody left in the back`() {
        fun left(r: Rider, lock: Boolean = true, driver: Boolean = false) = CarState(body = Body(locked = lock)).f { copy(rider = r, occupied = listOf(driver, false, false, false, false)) }
        assertTrue("the driver is still here", stay(left(Rider.CHILD, driver = true), 30_000).isEmpty()); assertTrue("and not away yet", stay(left(Rider.CHILD, lock = false), 30_000).isEmpty())
        val a = stay(left(Rider.CHILD), 2000) + stay(left(Rider.CHILD, lock = false), 40_000); assertTrue("goes on although Gem has unlocked the car", a.size >= 3); assertTrue(a[0].en.startsWith("Wait!"))
        assertTrue("the driver is back", stay(left(Rider.CHILD, lock = false, driver = true), 60_000).isEmpty())
        assertEquals("a pet once", 1, stay(left(Rider.PET), 60_000).size)
        off = setOf(What.LEFT); stay(CarState(), 10_000); assertTrue(stay(left(Rider.CHILD), 60_000).isEmpty())
    }
    @Test fun `the most urgent first, one after the other`() {
        val all = calm.f { copy(driverBelted = false) }.copy(speedKmh = 130, tyres = Tyres(fl = 1.5f), weather = Weather(3, .9f), windows = Windows(1f), body = Body(trunkOpen = true))
        assertEquals(listOf(What.OPEN, What.BELT, What.MIST, What.RAIN, What.TYRE, What.SPEED), stay(all, 6000).map { it.what })
    }

    @Test fun `yes, no, and something else`() {
        for (y in listOf("yes", "Yes please", "haan", "haan band kar do", "ok close it", "हाँ", "हां कर दो", "बंद कर दो", "go ahead", "sure", "theek hai", "kar do", "Hey Gem yes")) assertEquals(y, true, Watch.heard(y, Act.CLOSE_GLASS))
        for (n in listOf("no", "nahi", "नहीं", "no leave it", "mat karo", "not now", "rehne do", "abhi nahi")) assertEquals(n, false, Watch.heard(n, Act.CLOSE_GLASS))
        for (o in listOf("play some music", "what's the weather like in Indore today", "open the sunroof", "AC chalu karo", "call mom")) assertNull(o, Watch.heard(o, Act.CLOSE_GLASS))
        assertEquals(true, Watch.heard("find one", Act.TYRE_SHOP)); assertEquals(true, Watch.heard("chai peete hain", Act.TEA)); assertEquals(true, Watch.heard("saaf kar do", Act.DEMIST))
    }

    // ---- what is said to the scenes
    @Test fun `a nap, and for how long`() {
        for ((said, s) in listOf("I want to sleep for 20 minutes" to 1200, "let me take a nap for half an hour" to 1800, "wake me up in 15 minutes" to 900, "mujhe 20 minute sona hai" to 1200, "main aadha ghanta so jaun" to 1800, "I need to rest for an hour" to 3600, "power nap" to null, "मुझे बीस मिनट सोना है" to 1200, "thodi der sone do" to null,
            "20 minute baad jaga dena" to 1200, "I want to sleep" to null, "mujhe jhapki leni hai" to null, "do ghante sona hai mujhe" to 7200)) { val n = Talk.napOf(said); assertNotNull(said, n); assertEquals(said, s, n!!.seconds) }
        for (o in listOf("mujhe neend aa rahi hai", "I'm feeling sleepy", "the baby is sleeping", "play a sleep song", "remind me in 20 minutes to call mom", "sona ka bhav kya hai", "I couldn't sleep last night", "turn off the AC in 20 minutes", "find a hotel to sleep", "set the temperature to 24")) assertNull(o, Talk.napOf(o))
    }
    @Test fun `show, leaving, ready, a sleeping child, the trip`() {
        fun yes(r: Regex, vararg s: String) = s.forEach { assertTrue(it, r.containsMatchIn(Talk.plain(it))) }
        fun no(r: Regex, vararg s: String) = s.forEach { assertFalse(it, r.containsMatchIn(Talk.plain(it))) }
        yes(Talk.SHOW, "start the light show", "light show chalao", "लाइट शो दिखाओ", "party mode", "make the car dance"); no(Talk.SHOW, "show me the lights", "turn on the lights", "show the dance video")
        yes(Talk.LEAVING, "I'm leaving", "okay lock the car bye", "main ja raha hoon", "मैं जा रही हूँ", "goodbye, lock the car"); no(Talk.LEAVING, "main ghar ja raha hoon", "bye", "lock the car", "I'm going to Indore", "main delhi ja raha hoon")
        for (s in listOf("let's go", "I'm ready to drive", "chalo chalte hain", "चलो चलते हैं", "ok let's go gem", "get ready to go")) assertTrue(s, Talk.READY.matches(Talk.plain(s))); for (s in listOf("let's go to Bhopal", "chalo", "are you ready", "Delhi chalo")) assertFalse(s, Talk.READY.matches(Talk.plain(s)))
        yes(Talk.BABY, "the baby is sleeping", "baccha so raha hai", "बच्चे सो गए", "my son fell asleep"); no(Talk.BABY, "play a baby song", "call my son"); yes(Talk.BABY_UP, "the baby is awake", "baccha uth gaya", "बच्चा जाग गया")
        yes(Talk.TRIP, "trip summary", "how was my drive", "how far did we drive", "safar kaisa raha", "aaj kitna chale", "कितने किलोमीटर चले", "summary of this trip", "kitne kilometer chalaya"); no(Talk.TRIP, "plan a trip to Goa", "how far is Mumbai", "play road trip songs", "kitna baja hai", "AC kitna chalega")
        yes(Talk.SINCE, "how long have I been driving", "kitni der se gaadi chala raha hoon", "कितनी देर से चला रहा हूँ")
    }
}
