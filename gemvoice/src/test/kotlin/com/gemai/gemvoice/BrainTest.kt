package com.gemai.gemvoice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The conversations the client demo relies on. Each pair: what is said, words the reply must contain. */
class BrainTest {
    private fun check(b: GemBrain, said: String, vararg must: String): Reply {
        val r = b.handle(said)
        must.forEach { assertTrue("\"$said\" → \"${r.text}\" should contain \"$it\"", r.text.contains(it, ignoreCase = true)) }
        return r
    }

    @Test fun evConversation() {
        val env = FakeEnv(); val b = brain(env)
        check(b, "set the temperature to 22", "22")
        check(b, "and the passenger side to 24", "Passenger", "24")
        assertEquals(24f, env.car.state.value.climate.passengerTemp)
        check(b, "is the car locked", "locked"); assertTrue(env.car.state.value.body.locked)
        // Windows work from inside while the doors stay locked.
        check(b, "open the driver window", "driver"); assertEquals(1f, env.car.state.value.windows.fl); assertTrue(env.car.state.value.body.locked)
        check(b, "driver seat heat 2", "level 2"); assertEquals(2, env.car.state.value.comfort.heatDriver)
        check(b, "open the boot", "boot"); check(b, "undo", "Undone"); assertFalse(env.car.state.value.body.trunkOpen)
        check(b, "close the windows and turn on the AC", "Closing the windows", "A/C on")
        check(b, "open the fuel door", "charge port"); check(b, "yes", "Charge port open")
        check(b, "volume up", "Volume 60")
        check(b, "find a petrol pump", "charger")
    }

    @Test fun singleDoors() {
        val env = FakeEnv(); val b = brain(env)
        val body = { env.car.state.value.body }
        check(b, "open the driver door", "driver's door"); assertEquals(setOf(com.gemai.gemcar.WindowPos.FRONT_LEFT), body().openDoors)
        check(b, "open the rear right door", "rear right door"); assertEquals(2, body().openDoors.size)
        check(b, "which doors are open", "driver's door", "rear right door")
        check(b, "close the driver door", "Closing the driver's door"); assertEquals(setOf(com.gemai.gemcar.WindowPos.REAR_RIGHT), body().openDoors)
        check(b, "undo", "Undone"); assertEquals(2, body().openDoors.size)
        check(b, "close all doors", "Closing the doors"); assertFalse(body().doorsOpen)
        check(b, "open the door", "Which door")
        check(b, "passenger", "passenger door"); assertEquals(setOf(com.gemai.gemcar.WindowPos.FRONT_RIGHT), body().openDoors)
        check(b, "पीछे बायाँ दरवाज़ा खोलो"); assertTrue(body().doorOpen(com.gemai.gemcar.WindowPos.REAR_LEFT))
    }

    @Test fun technicalAnswers() {
        val b = brain()
        check(b, "what brake fluid does my car need", "DOT 4")
        check(b, "how often should I change the brake fluid", "2 years")
        check(b, "brake pad minimum thickness", "2.0 mm")
        check(b, "and the rear", "Rear disc", "18")
        check(b, "what is the wheel nut torque", "175 Nm")
        check(b, "what tyre pressure should I use", "2.9")
        check(b, "my brakes are squealing", "squeal")
        check(b, "steering wheel shakes when braking", "runout")
        check(b, "how long does fast charging take", "27 min")
        check(b, "what is the battery capacity", "60.0 kWh")
        check(b, "how much can it tow", "1000 kg")
        check(b, "wading depth", "300 mm")
        check(b, "ब्रेक फ्लूइड कौन सा है", "DOT 4")
        check(b, "engine oil kab change karna hai", "इलेक्ट्रिक")
    }

    @Test fun liveState() {
        val b = brain()
        check(b, "what's my tyre pressure", "front left", "rear right")
        check(b, "how much range do I have", "km")
        check(b, "gaadi ka battery kitna hai", "%")
        check(b, "is any window open", "closed")
    }

    @Test fun unknownGoesToAi() {
        val r = brain().handle("what is the meaning of life")
        assertTrue(r.needsAi); assertTrue(r.aiContext!!.contains("GMS SE EV"))
    }

    @Test fun petrolCar() {
        val env = FakeEnv("PET", "GMS GT PET").apply { features -= setOf("frunk", "charge_port") }
        val b = brain(env)
        check(b, "what engine oil does it need", "0W-20")
        check(b, "what is the oil capacity", "5.7")
        check(b, "open the frunk", "doesn't have")
        check(b, "what gearbox does it have", "dual-clutch")
        check(b, "how do I use launch control", "launch")
        check(b, "how much petrol is left", "Fuel is at")
        check(b, "what's the fuel level", "Fuel is at")
        check(b, "what is my range", "Fuel is at")
        check(b, "kitna petrol bacha hai", "फ्यूल")
        check(b, "what fuel does it take", "RON")
    }

    private class PhoneEnv : BrainEnv by FakeEnv() {
        val people = listOf("Mom", "Priya Mehta", "Rahul Verma")
        val log = mutableListOf<String>()
        var ringing = false; var inCall = false; var sosStarted = false
        override fun contact(spoken: String) = people.firstOrNull { it.lowercase().startsWith(spoken.lowercase().removeSuffix(" ko").trim()) }
        override fun call(name: String): Boolean { log += "call:$name"; inCall = true; return true }
        override fun answerCall() = ringing.also { if (it) { ringing = false; inCall = true } }
        override fun hangUp() = inCall.also { inCall = false }
        override fun sendMessage(name: String, body: String, app: String?): String { log += "send:$name:$body"; return app ?: "sms" }
        override fun messages(app: String?) = listOf("Priya Mehta" to "Running 10 minutes late")
        override fun agenda() = listOf("Design review at 3:00 PM")
        override fun sos(): Boolean { sosStarted = true; return true }
    }

    @Test fun phoneAndMessages() {
        val env = PhoneEnv(); val b = brain(env)
        check(b, "call mom", "Calling Mom"); assertEquals("call:Mom", env.log.last())
        check(b, "end the call", "ended")
        check(b, "call", "Who should I call")
        check(b, "Rahul", "Calling Rahul Verma")
        env.ringing = true
        check(b, "answer the call", "Answering")
        check(b, "send a message to priya saying I'm on my way", "Sent to Priya Mehta")
        assertTrue(env.log.last().startsWith("send:Priya Mehta:"))
        check(b, "send a whatsapp to rahul", "What should I tell Rahul Verma")
        check(b, "reaching in five minutes", "Sent to Rahul Verma")
        assertEquals("send:Rahul Verma:reaching in five minutes", env.log.last())
        check(b, "read my messages", "Priya Mehta says", "late")
        check(b, "what's on my calendar", "Design review")
        check(b, "call zorro", "couldn't find")
        check(b, "mom ko call karo", "Mom")
        assertEquals("call:Mom", env.log.last())
        check(b, "priya ko message bhejo ki main aa raha hoon", "Priya Mehta")
        assertTrue(env.log.last(), env.log.last().startsWith("send:Priya Mehta:"))
    }

    @Test fun sosOnlyWhenMeant() {
        val env = PhoneEnv(); val b = brain(env)
        check(b, "what is the emergency brake", "")
        assertFalse(env.sosStarted)
        check(b, "how do I turn on the hazard lights", "")
        assertFalse(env.sosStarted)
        check(b, "SOS", "SOS"); assertTrue(env.sosStarted)
        val e2 = PhoneEnv(); check(brain(e2), "help me", "SOS"); assertTrue(e2.sosStarted)
        val e3 = PhoneEnv(); check(brain(e3), "accident ho gaya", "SOS"); assertTrue(e3.sosStarted)
    }

    @Test fun noPhoneHere() {
        val b = brain()
        check(b, "call mom", "couldn't find")
    }
}
