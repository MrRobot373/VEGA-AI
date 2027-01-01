package com.gemai.gemvoice

import com.gemai.gemcar.HeadlightMode
import com.gemai.gemcar.WiperMode
import com.gemai.gemvoice.nlu.Lang
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the end-to-end run of 24 December found: each of these did, or said, the wrong thing. */
class MomentsTest {
    private fun car(env: FakeEnv) = env.car.state.value
    private fun open(env: FakeEnv) = car(env).windows.run { listOf(fl, fr, rl, rr) }

    @Test fun nothingOpensForAMomentThatHasNotCome() {
        for (s in listOf("open the window when it stops raining", "khidki kholo jab gaadi ruke", "बारिश रुके तो खिड़की खोल देना", "unlock the doors when I come back", "open the boot as soon as we stop", "jab gaadi ruke to darwaza kholna")) {
            val env = FakeEnv(); val was = car(env); val r = brain(env).handle(s)
            assertEquals(s, was.windows, car(env).windows); assertEquals(s, was.body.trunkOpen, car(env).body.trunkOpen); assertTrue(s, car(env).body.locked)
            assertEquals(s + ": " + r.en, "routine.conditional", r.intent)
        }
    }

    @Test fun otherThingsAreOfferedForNow() {
        for (s in listOf("AC band karna jab gaadi thandi ho jaye", "turn off the ac once the cabin is cool")) {
            val env = FakeEnv(); val b = brain(env); val r = b.handle(s)
            assertEquals(s, Kind.ASK, r.kind); assertTrue(s, car(env).climate.ac)
            b.handle("yes"); assertFalse(s, car(env).climate.ac)
        }
    }

    @Test fun theCarWatchesForRainAndDark() {
        val env = FakeEnv(); val b = brain(env); env.car.setHeadlights(HeadlightMode.OFF)
        b.handle("turn on the wipers when it rains"); assertEquals(WiperMode.AUTO, car(env).wipers.mode)
        b.handle("जब अंधेरा हो जाए तो लाइट जला देना"); assertEquals(HeadlightMode.AUTO, car(env).lights.headlights)
    }

    @Test fun mannersAndHowItIsNowAreNoMoment() {
        for (s in listOf("open the window if you can", "open the window when you can", "ho sake to khidki kholo")) { val env = FakeEnv(); brain(env).handle(s); assertEquals(s, 1f, car(env).windows.fl) }
        for (s in listOf("close the windows if they are open", "अगर खिड़कियाँ खुली हैं तो बंद करो")) { val env = FakeEnv(); env.car.setWindow(null, 1f); brain(env).handle(s); assertEquals(s, listOf(0f, 0f, 0f, 0f), open(env)) }
        // "Band karo" is about the A/C just named, not about whatever was used last.
        val env = FakeEnv(); val b = brain(env); b.handle("open the sunroof"); b.handle("AC on hai to band karo")
        assertTrue(car(env).body.sunroofOpen); assertFalse(car(env).climate.ac)
    }

    @Test fun theNextWindowGoesTheWayItIsSaid() {
        val env = FakeEnv(); val b = brain(env)
        b.handle("open the driver window"); b.handle("now close it"); b.handle("and open the passenger one")
        assertEquals(listOf(0f, 1f, 0f, 0f), open(env))
        b.handle("ab ise band karo"); b.handle("aur driver wali kholo"); assertEquals(listOf(1f, 0f, 0f, 0f), open(env))
    }

    @Test fun frontAndRearAreTwoWindowsAndAreCalledThat() {
        val env = FakeEnv(); val b = brain(env)
        assertTrue(b.handle("पीछे की खिड़कियां आधी खोलो").hi.startsWith("पीछे की खिड़कियाँ")); assertEquals(listOf(0f, 0f, .5f, .5f), open(env))
        b.handle("close all the windows"); b.handle("open the front windows"); assertEquals(listOf(1f, 1f, 0f, 0f), open(env))
        b.handle("aage ki khidkiyan band karo"); assertEquals(listOf(0f, 0f, 0f, 0f), open(env))
    }

    @Test fun rainClosesWhateverIsOpen() {
        for (s in listOf("it started raining, close everything", "barish shuru ho gayi sab band kar do", "close everything", "please shut everything")) {
            val env = FakeEnv(); env.car.setLocked(false); env.car.setWindow(null, 1f); env.car.setTrunkOpen(true); env.car.setDoorsOpen(true)
            brain(env).handle(s); assertEquals(s, listOf(0f, 0f, 0f, 0f), open(env)); assertFalse(s, car(env).body.trunkOpen); assertFalse(s, car(env).body.doorsOpen)
        }
    }

    @Test fun theLampToSeeBy() {
        for (s in listOf("turn on the cabin light", "केबिन की लाइट जलाओ", "it's dark in here", "andhera hai andar", "यहाँ बहुत अंधेरा है")) assertEquals(s, "cabin.light.roof.on", brain(FakeEnv()).handle(s).intent)
        for (s in listOf("cabin lights blue", "turn on the mood light")) assertFalse(s, "roof" in brain(FakeEnv()).handle(s).intent)
        for (s in listOf("the movie was dark inside", "it is not dark in here")) assertFalse(s, "roof" in brain(FakeEnv()).handle(s).intent)
    }

    @Test fun nobodyDrivesToLight() {
        for (s in listOf("लाइट चलो", "light chalo", "batti chalo")) assertEquals(s, "light.headlights.on", brain(FakeEnv()).handle(s).intent)
        assertEquals("ivi.destination", brain(FakeEnv()).handle("दिल्ली चलो").intent)
    }

    @Test fun saysWhatItCannotSwitch() {
        for (s in listOf("turn on wifi", "wifi on karo", "वाईफाई चालू करो")) brain(FakeEnv()).handle(s).let { assertEquals(s, Kind.UNSUPPORTED, it.kind); assertTrue(s, "Wi-Fi" in it.en) }
        assertTrue(brain(FakeEnv()).handle("what does the tyre pressure light mean").en.startsWith("It comes on when a tyre is low"))
    }

    @Test fun hindiRefusalsAreHindi() {
        val env = FakeEnv(); (env.car as com.gemai.gemcar.VehicleSim).drive(com.gemai.gemcar.Gear.D, 40)
        val r = brain(env).handle("डिक्की खोलो"); assertEquals(Kind.REFUSED, r.kind); assertFalse(r.hi, Regex("[A-Za-z]{2}").containsMatchIn(r.hi))
        assertEquals("गाड़ी पहले से लॉक है।", brain(FakeEnv()).handle("गाड़ी लॉक करो").hi)
    }

    @Test fun aBadlyHeardTimerIsAQuestion() {
        val b = brain(FakeEnv()).also { it.unsureHearing = true }
        assertEquals(Kind.ASK, b.handle("there defrost create the screen in one minute").kind)
    }

    @Test fun aClearCommandHeardByOneEarIsDone() {
        fun heard(s: String) = FakeEnv().let { env -> brain(env).also { it.unsureHearing = true; it.loneHearing = true }.handle(s) }
        for (s in listOf("Turn the wipers on.", "Lock the car.", "defrost the windscreen", "रीसर्कुलेशन चालू करो")) assertEquals(s, Kind.ACTION, heard(s).kind)
        for (s in listOf("open the boot", "unlock the car", "open all the windows", "call Mummy")) assertEquals(s, Kind.ASK, heard(s).kind)
    }

    // ---- the AI may not promise or claim what no tool did

    @Test fun claimsAndPromisesAreRecognised() {
        for (s in listOf("Sure, I'll open the window once the rain eases off.", "khidki khol deti hoon. Saare window khulte hain. Kya aur chahiye?", "मैं पीछे की सीटों पर एसी की ठंडक थोड़ी कम कर देता हूँ।", "Done, all windows are closing."))
            assertTrue(s, GemAgent.claims(s))
        for (s in listOf("I can't wait for the rain to stop. Would you like me to open the window now?", "Got it, I won't touch the windows.", "Which door would you like me to open?", "I can't do that while the car is moving.", "Jaipur is the capital of Rajasthan.", "मैं यह नहीं कर सकती।", "कौन सी लाइट जलाऊँ?"))
            assertFalse(s, GemAgent.claims(s))
    }

    @Test fun momentsNeverReachTheModel() {
        var asked = 0; val b = brain(object : BrainEnv by FakeEnv() { override fun later(delayMs: Long, command: String) = true })
        val agent = GemAgent(b, FakeEnv(), ToolChat { _, _ -> asked++; buildJsonObject { put("role", "assistant"); put("content", "Sure, I'll do it later.") } })
        val gem = GemAssistant(b) { agent }; gem.mode = GemMode.AI
        for (s in listOf("open the window when it stops raining", "turn off the AC in five minutes", "turn on wifi")) { gem.respond(s); assertEquals(s, 0, asked) }
        gem.respond("what is the capital of Rajasthan"); assertTrue(asked > 0)
    }

    private fun said(text: String, backup: Boolean = false) = buildJsonObject { put("role", "assistant"); put("content", text); if (backup) put(CloudAi.BACKUP, true) }
    private fun called(args: String) = kotlinx.serialization.json.Json.parseToJsonElement("""{"role":"assistant","content":"","tool_calls":[{"id":"1","type":"function","function":{"name":"car_control","arguments":${JsonPrimitive(args)}}}]}""") as JsonObject

    @Test fun theBackupModelWorksTheCarButStatesNoFacts() {
        val env = FakeEnv(); val b = brain(env); val gem = GemAssistant(b) { GemAgent(b, env, ToolChat { _, _ -> said("Sri Lanka won the 2011 World Cup.", backup = true) }) }; gem.mode = GemMode.AI
        assertFalse("Sri Lanka" in gem.respond("who won the cricket world cup in 2011").en)
        val me = GemAssistant(b) { GemAgent(b, env, ToolChat { _, _ -> said("मैं नेमोट्रॉन हूँ, एक भाषा मॉडल।") }) }; me.mode = GemMode.AI
        assertFalse("नेमोट्रॉन" in me.respond("तुम कौन हो").text)
    }

    @Test fun aClearCommandDoesNotHangOnTheNetwork() {
        val env = FakeEnv(); val b = brain(env); var asked = 0
        val gem = GemAssistant(b) { GemAgent(b, env, ToolChat { _, _ -> asked++; Thread.sleep(9000); null }) }; gem.mode = GemMode.AI
        val t = System.nanoTime(); gem.respond("open the sunroof"); val ms = (System.nanoTime() - t) / 1_000_000
        assertTrue("$ms ms", ms < 6000); assertTrue(car(env).body.sunroofOpen)
        val t2 = System.nanoTime(); gem.respond("close the sunroof"); assertTrue((System.nanoTime() - t2) / 1_000_000 < 1000); assertFalse(car(env).body.sunroofOpen); assertEquals(1, asked)
        // What is understood word by word never goes over the network.
        gem.respond("open the driver window"); assertEquals(1f, car(env).windows.fl); assertEquals(1, asked)
    }

    @Test fun theDriversWordsSayWhichWindow() {
        val env = FakeEnv(); val b = brain(env); val turns = ArrayDeque(listOf(called("""{"intent":"window.set","zone":"all","value":30,"unit":"percent"}"""), said("Done.")))
        GemAssistant(b) { GemAgent(b, env, ToolChat { _, _ -> turns.removeFirst() }) }.also { it.mode = GemMode.AI }.respond("and open the passenger one too")
        assertEquals(listOf(0f, .3f, 0f, 0f), open(env))
    }
}
