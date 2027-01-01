package com.gemai.gemvoice

import com.gemai.gemcar.CarState
import com.gemai.gemcar.Energy
import com.gemai.gemcar.Powertrain
import com.gemai.gemcar.VehicleSim
import com.gemai.gemcar.VehicleSpec
import com.gemai.gemvoice.nlu.Lang
import com.gemai.gemvoice.nlu.Nlu
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Everything a driver may want from an electric car, in the words people use for it. */
class ElectricCarTest {
    private val nlu = Nlu.load(File("src/main/resources/nlu/catalogue.json").readText())
    private val parts = listOf("charge_timer", "departure", "charge_amps", "battery_warming", "power_out", "regen_levels", "dc_charging")
    private inner class Env(val inner: QaMatrixTest.QaEnv, val km: Int?, val gone: Set<String>) : BrainEnv by inner {
        override val rightHandDrive get() = true
        override val routeKm get() = km
        override fun without(option: String) = option in gone
        override fun has(feature: String) = feature !in gone && (feature in parts || inner.has(feature))
    }
    private fun env(set: (VehicleSim) -> Unit = {}, km: Int? = null, gone: Set<String> = emptySet(), petrol: Boolean = false): Env {
        val e = QaMatrixTest.QaEnv(if (petrol) "PET" else "EV", if (petrol) "GMS SE PET" else "GMS SE EV", CarState()); val v = e.car as VehicleSim
        v.configure(VehicleSpec("x", "GMS SE EV", if (petrol) Powertrain.PET else Powertrain.EV, 440, VehicleSpec.DEFAULT.features + parts.associateWith { it !in gone }, 60f, 11f, 170f)); v.setBattery(40f); set(v); return Env(e, km, gone)
    }
    private fun talk(e: Env, vararg said: String): Reply { val b = GemBrain(nlu, e, clock = { 1_000_000L }); return said.map { b.handle(it) }.last() }
    private fun says(what: String, answer: String, first: Boolean) = assertTrue("\"$what\" is not in: $answer", if (first) answer.startsWith(what) else what in answer)
    private val Env.now get() = car.state.value.energy
    private fun Reply.words() = if (lang == Lang.EN) en else en + " / " + hi

    @Test fun timers() {
        for ((said, at) in listOf("schedule charging at 11 pm" to 1380, "start charging at 11" to 1380, "set charging start time to 1:30 am" to 90, "charging raat ko 12 baje shuru karna" to 0, "charge the car at night" to 1380, "raat ko charge karna" to 1380, "चार्जिंग रात 11 बजे शुरू करो" to 1380)) {
            val e = env(); val r = talk(e, said); assertEquals("$said → ${r.words()}", at, e.now.startAt) }
        val e = env({ it.setChargeStart(1380) }); talk(e, "cancel the charging timer"); assertEquals(null, e.now.startAt)
        val f = env(); assertTrue(talk(f, "set the charging start time").expectReply); val g = env(); talk(g, "set the charging start time", "11 pm"); assertEquals(1380, g.now.startAt)
    }

    @Test fun readyWhenYouLeave() {
        for ((said, at) in listOf("I leave at 7 tomorrow" to 420, "have the car cool by 8" to 480, "set departure time to 7 AM" to 420, "keep the cabin cool by 6 pm" to 1080, "gaadi subah 8 baje tak thandi rakhna" to 480, "kal subah 7 baje nikalna hai" to 420, "गाड़ी सुबह 9 बजे तक तैयार रखना" to 540)) {
            val e = env(); val r = talk(e, said); assertEquals("$said → ${r.words()}", at, e.now.readyAt) }
        val e = env(); talk(e, "remind me to leave at 7"); assertEquals("a reminder is not a departure", null, e.now.readyAt)
    }

    @Test fun charging() {
        says("open the charge port", talk(env(), "start charging").en, false)
        val open = env(); talk(open, "start charging", "yes"); assertTrue(open.car.state.value.body.chargePortOpen)
        val e = env({ it.connect(fast = true) }); assertTrue("charges at once", e.now.charging && e.now.chargeKw > 100f)
        says("170 kW", talk(e, "how fast is it charging").en, false); says("minutes", talk(e, "when will it be full").en, false)
        says("stop charging", talk(e, "unlock the charging cable").en, false); talk(e, "stop charging"); assertFalse(e.now.charging)
        talk(e, "unlock the charging cable"); assertFalse(e.now.cableLocked)
        val a = env({ it.connect(fast = false) }); talk(a, "charging current 10 amps"); assertEquals(10, a.now.amps); assertEquals(6.9f, a.now.chargeKw, .1f)
        says("16", talk(env(), "charging current 32 amps").en, false)
        val p = env(); talk(p, "precondition the battery"); assertTrue(p.now.warming)
    }

    @Test fun powerAndPedal() {
        val e = env(); talk(e, "power my laptop from the car"); assertTrue(e.now.powerOut); talk(e, "V2L off karo"); assertFalse(e.now.powerOut)
        for ((said, l) in listOf("turn on one pedal driving" to 3, "one pedal driving off" to 2, "set regen to high" to 3, "regen kam karo" to 1, "regenerative braking low" to 1, "set regen to normal" to 2, "वन पेडल चालू करो" to 3)) {
            val r = env(); val s = talk(r, said); assertEquals("$said → ${s.words()}", l, r.now.regen) }
        val d = env({ it.accept(it.state.value.copy(gear = com.gemai.gemcar.Gear.D, speedKmh = 40)) }); assertEquals(Kind.REFUSED, talk(d, "turn on one pedal driving").kind); assertEquals(2, d.now.regen)
        val q = env(); talk(q, "what is regenerative braking"); assertEquals(2, q.now.regen)
    }

    @Test fun whatItCosts() {
        val e = env(); says("Tell me once", talk(e, "how much did charging cost").en, false)
        says("33 units", talk(e, "electricity is 8 rupees a unit").en, false); says("264 rupees", talk(e, "charging cost dikhao").en, false)
    }

    @Test fun willItLast() {
        says("Yes", talk(env(km = 60), "will the battery last until Pune").en, true); says("Yes", talk(env(km = 60), "can I reach there without charging").en, true)
        says("Just about", talk(env(km = 165), "is the charge enough to reach Pune").en, true); says("No", talk(env(km = 300), "can I reach Pune without charging").en, true)
        val far = env(km = 300); talk(far, "can I reach Pune without charging", "yes"); assertTrue(far.inner.log.toString(), far.inner.log.any { "nav:charge" in it })
        val ask = env(); val r = talk(ask, "can I reach Pune without charging"); assertTrue(r.en, r.en.contains("route to Pune")); talk(ask, "can I reach Pune without charging", "yes"); assertTrue(ask.inner.log.any { "nav:place" in it && "pune" in it.lowercase() })
        says("हाँ", talk(env(km = 60), "kya battery se Pune pahunch jaayenge").hi, true); says("Yes", talk(env(km = 60, petrol = true), "is the petrol enough to reach Pune").en, true)
        assertFalse("a person, not a place", talk(env(), "can i reach priya").intent == "ev.reach")
    }

    @Test fun whatItIs() {
        for (q in listOf("is this car electric", "is it petrol or electric", "ye gaadi petrol hai ya electric", "क्या ये गाड़ी इलेक्ट्रिक है")) { assertTrue(q, talk(env(), q).en.contains("electric")); assertTrue(q, talk(env(petrol = true), q).en.contains("petrol")) }
        for (q in listOf("when is the next oil change", "engine ka oil check karo", "is the engine oil low")) assertTrue("$q → ${talk(env(), q).en}", Regex("no engine", RegexOption.IGNORE_CASE).containsMatchIn(talk(env(), q).en))
        assertFalse(talk(env(petrol = true), "when is the next oil change").en.contains("no engine"))
        says("28 degrees", talk(env(), "battery temperature").en, false); says("front boot", talk(env(), "open the bonnet").en, false)
    }

    /** What the client didn't order is not there, however it is asked for. */
    @Test fun leftOut() {
        val e = env(gone = setOf("power_out", "charge_timer", "regen_levels", "glovebox", "fold_mirrors", "sunroof", "dc_charging"))
        for (q in listOf("open the glovebox", "fold the mirrors", "open the sunroof")) { val r = talk(e, q); assertEquals("$q → ${r.en}", Kind.UNSUPPORTED, r.kind); assertTrue(r.en, r.en.contains("doesn't have")) }
        talk(e, "schedule charging at 11 pm"); talk(e, "turn on one pedal driving"); talk(e, "power my laptop from the car"); assertEquals(null, e.now.startAt); assertEquals(2, e.now.regen); assertFalse(e.now.powerOut)
        says("No", talk(e, "does this car have fast charging").en, true)
    }

    @Test fun theChargingCurve() {
        val s = VehicleSim(); s.configure(VehicleSpec("x", "GMS SE EV", Powertrain.EV, 440, VehicleSpec.DEFAULT.features + parts.associateWith { true }, 60f, 11f, 170f)); s.setBattery(10f); s.connect(fast = true)
        assertTrue("10 to 80 % in about half an hour: ${s.state.value.energy.minutesTo(80)}", s.state.value.energy.minutesTo(80) in 15..35)
        var min = 0; while (s.state.value.energy.charging && min < 200) { s.tick(60f); min++ }; assertEquals(90f, s.state.value.energy.batteryPct, .01f); assertTrue("$min", min in 20..45)
        // The timer: nothing until the hour, then it charges.
        var now = 22 * 60; s.minute = { now }; s.disconnect(); s.setBattery(30f); s.setChargeStart(23 * 60); s.connect(fast = false); s.tick(1f); assertFalse(s.state.value.energy.charging)
        now = 23 * 60; s.tick(1f); assertTrue(s.state.value.energy.charging); assertEquals(11f, s.state.value.energy.chargeKw, .01f)
        // Ready to leave: twenty minutes before, the air comes on.
        s.setClimateOn(false); now = 6 * 60; s.tick(1f); s.setDeparture(7 * 60); now = 6 * 60 + 40; s.tick(1f); assertTrue(s.state.value.climate.on)
        assertEquals("6:40 AM", Energy.clock(400)); assertEquals("12:05 AM", Energy.clock(5)); assertEquals("12:00 PM", Energy.clock(720))
    }

    // ---------------------------------------------------------------- the AI mode

    private fun msg(text: String) = kotlinx.serialization.json.buildJsonObject { put("role", kotlinx.serialization.json.JsonPrimitive("assistant")); put("content", kotlinx.serialization.json.JsonPrimitive(text)) }
    private fun call(tool: String, args: String) = kotlinx.serialization.json.Json.parseToJsonElement("""{"role":"assistant","content":"","tool_calls":[{"id":"1","type":"function","function":{"name":"$tool","arguments":${kotlinx.serialization.json.JsonPrimitive(args)}}}]}""") as kotlinx.serialization.json.JsonObject
    private fun tools(t: kotlinx.serialization.json.JsonArray) = t.map { it.toString().substringAfter("\"name\":\"").substringBefore('"') }

    @Test fun theModelPlansTheCharging() {
        for ((request, check) in listOf<Pair<String, (Energy) -> Boolean>>("charge at 11 pm" to { it.startAt == 1380 }, "be ready by 7 am" to { it.readyAt == 420 }, "charge to 80 percent" to { it.chargeLimit == 80 }, "set the charging current to 10 ampere" to { it.amps == 10 }, "turn on one pedal driving" to { it.regen == 3 })) {
            val e = env(); val b = GemBrain(nlu, e, clock = { 1_000_000L }); val turns = ArrayDeque(listOf(call("car_energy", """{"request":"$request"}"""), msg("Done."))); var offered = emptyList<String>()
            val r = GemAssistant(b) { GemAgent(b, e, ToolChat { _, t -> if (offered.isEmpty()) offered = tools(t); turns.removeFirst() }) }.also { it.mode = GemMode.AI }.respond("please sort out my car for tonight")
            assertTrue("car_energy" in offered); assertTrue("$request → ${e.now}", check(e.now)); assertEquals(Kind.ACTION, r.kind) }
        val e = env(); val b = GemBrain(nlu, e, clock = { 1_000_000L }); assertTrue("kilomet" in b.energyTalk("will the battery last until Pune").en); assertEquals(Kind.UNKNOWN, b.energyTalk("open the boot").kind); assertFalse(e.car.state.value.body.trunkOpen)
    }

    @Test fun theModelKnowsWhichCarItSitsIn() {
        val p = env(petrol = true); val b = GemBrain(nlu, p, clock = { 1_000_000L }); var offered = emptyList<String>(); var told = ""
        GemAssistant(b) { GemAgent(b, p, ToolChat { m, t -> offered = tools(t); told = m.toString(); msg("Hello.") }) }.also { it.mode = GemMode.AI }.respond("please sort out my car for tonight"); assertFalse("car_energy" in offered); assertFalse("built without" in told)
        val g = env(gone = setOf("glovebox", "front_fog")); val c = GemBrain(nlu, g, clock = { 1_000_000L })
        GemAssistant(c) { GemAgent(c, g, ToolChat { m, _ -> told = m.toString(); msg("Hello.") }) }.also { it.mode = GemMode.AI }.respond("please sort out my car for tonight"); assertTrue("This car was built without: an electric glovebox" in told); assertTrue("the real figures, so that it needn't guess", "Battery 40%, range 176 km" in told)
        assertEquals(Kind.UNSUPPORTED, c.runIntent("body.glovebox.open", null, null, null, null).kind)
    }

    @Test fun theListOfControlsFollowsTheCar() {
        val one = env(petrol = true); val two = env(); var now: BrainEnv = one
        val b = GemBrain(nlu, object : BrainEnv by two { override val powertrain: String get() = now.powertrain }, clock = { 1_000_000L })
        fun list() = b.carIntents.map { it.first }
        val petrol = list(); assertTrue(petrol.none { it.startsWith("ev.charg") }); now = two; val electric = list(); assertTrue(electric.any { it.startsWith("ev.") }); assertFalse(petrol == electric); now = one; assertEquals(petrol, list())
    }
}
