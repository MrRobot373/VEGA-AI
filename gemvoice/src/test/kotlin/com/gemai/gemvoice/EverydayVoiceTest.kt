package com.gemai.gemvoice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Everyday phrasings and follow-ups found in the whole-app review: each conversation must land on the right action. */
class EverydayVoiceTest {
    /** Runs [turns] in one conversation and checks the last reply's intent (and, optionally, words in it). */
    private fun talk(vararg turns: String, intent: String, has: String? = null) {
        val b = brain(AppsEnv())
        var r: Reply? = null
        for (t in turns) r = b.handle(t)
        assertEquals("${turns.joinToString(" | ")} → ${r!!.en}", intent, r.intent)
        has?.let { assertTrue("${turns.last()} → ${r.en}", r.en.contains(it, true)) }
    }

    @Test fun climatePhrasings() {
        talk("clear the rear window", intent = "hvac.rear_defrost.on")
        talk("I can't see out the back window", intent = "hvac.rear_defrost.on")
        talk("the windscreen is fogged up", intent = "hvac.front_defrost.on")
        talk("put the heat on my feet", intent = "hvac.mode.feet")
        talk("blow air on my face", intent = "hvac.mode.face")
        talk("sync the temperatures", intent = "hvac.sync.on")
        talk("crank up the ac", intent = "hvac.relative.cooler")
        talk("it's a bit stuffy in here", intent = "hvac.mode.fresh")
        talk("what's the temperature", intent = "hvac.actual_temp.get")
        talk("turn on the heater", intent = "hvac.heater.on")
    }

    @Test fun carQuestions() {
        talk("how fast am I going", intent = "status.speed.get")
        talk("what gear am I in", intent = "status.gear.get")
        talk("what's my odometer", intent = "status.odometer.get")
        talk("how's the car doing", intent = "status.health.get")
        talk("gaadi theek hai", intent = "status.health.get")
        talk("where am I", intent = "ivi.where")
        talk("what's the weather", intent = "assistant.weather", has = "degrees outside")
    }

    @Test fun actions() {
        talk("stop charging", intent = "ev.charging.off")
        talk("charging band karo", intent = "ev.charging.off")
        talk("recline the seat a little", intent = "seat.recline_more")
        talk("it's dark", intent = "light.headlights.on")
        talk("I need to pee", intent = "ivi.nearby", has = "restroom")
        talk("my eyes are getting heavy", intent = "comfort.tired")
        talk("kal 8 baje meeting yaad dilana", intent = "note.reminder", has = "tomorrow")
    }

    /** "No AC" must never turn the AC on. */
    @Test fun unwantedThingsGoOff() {
        talk("no AC please", intent = "hvac.ac.off", has = "A/C off")
        talk("I don't want the AC", intent = "hvac.ac.off")
        talk("एसी नहीं चाहिए", intent = "hvac.ac.off")
        talk("no fan", intent = "hvac.fan.set", has = "off")
        talk("mujhe pankha nahi chahiye", intent = "hvac.fan.set", has = "off")
        talk("no music please", intent = "media.pause")
        talk("turn on the seat heating", "no seat heating please", intent = "seat.heat.off")
        talk("turn on the fan", "no the AC", intent = "hvac.ac.on")
        talk("no parking here", intent = "assistant.chatter")
        talk("no lights on in the building", intent = "assistant.chatter")
    }

    @Test fun remarksThatAreRequests() {
        talk("I don't like this song", intent = "media.next")
        talk("yeh gaana achha nahi hai", intent = "media.next")
        talk("I like this song", intent = "media.like")
        talk("turn on the wipers", "the rain has stopped", intent = "wiper.front.off", has = "Wipers off")
        talk("how much charge do I have", intent = "ev.soc.get", has = "%")
        talk("battery low hai charger dikhao", intent = "ivi.charge")
        talk("the kids are in the back, lock the rear doors", intent = "body.child_lock.on")
        talk("it's too quiet in here, put something on", intent = "media.play")
        talk("the road was very dark last night", intent = "assistant.chatter")
    }

    /** Gem looks at the car before and after, and doesn't claim to have moved something that didn't move. */
    @Test fun saysWhenNothingChanged() {
        talk("close all windows", intent = "window.close", has = "already closed")
        talk("open the boot", "open the boot", intent = "body.trunk.open", has = "already open")
        talk("turn on the wipers", "turn off the wipers", "turn off the wipers", intent = "wiper.front.off", has = "are already off")
        talk("open all windows", "close all windows", intent = "window.close", has = "Closing")
        talk("open all windows", "open all windows", "undo", intent = "assistant.undo", has = "window")
    }

    @Test fun stopAndNeverMind() {
        talk("stop", intent = "assistant.cancel")
        talk("rehne do", intent = "assistant.cancel")
        talk("I need help", intent = "dialog.ask_help", has = "emergency")
    }

    @Test fun followUps() {
        talk("set temperature to 22", "a bit warmer", "and the passenger side too", intent = "hvac.temp.set", has = "passenger")
        talk("open the window", "the rear left one", intent = "window.open", has = "rear left")
        talk("turn on seat heating", "passenger too", "level 1", intent = "seat.heat.set", has = "level 1")
        talk("open trunk", "close it", intent = "body.trunk.close")
        talk("turn on the lights", "turn them off", intent = "light.headlights.off")
        talk("navigate to", "connaught place", intent = "ivi.destination", has = "Connaught Place")
    }

    @Test fun selfCorrection() {
        talk("close the window, no wait, open it", intent = "window.open")
        talk("set temperature to 22 no wait make it 23", intent = "hvac.temp.set", has = "23")
    }

    @Test fun manualSteps() {
        talk("how do I change a flat tyre", intent = "manual.answer", has = "next step")
        talk("how do I change a flat tyre", "yes", intent = "manual.answer", has = "Repair kit")
        talk("what does the manual say", intent = "manual.ask")
        talk("what does the manual say", "tyre pressure", intent = "manual.answer", has = "2.9")
    }

    @Test fun fillersAndPoliteness() {
        talk("hey gem can you call mom", intent = "ivi.call", has = "Mom")
        talk("ok so call priya", intent = "ivi.call", has = "Priya")
        talk("umm call rahul", intent = "ivi.call", has = "Rahul")
        talk("max ac please gem", intent = "hvac.mode.max_cool")
        talk("what all can you do gem", intent = "assistant.help")
        talk("set temp to twenty three point five", intent = "hvac.temp.set", has = "23.5")
    }

    @Test fun correctionsAcrossTurns() {
        talk("open passenger window", "no the back left one", intent = "window.open", has = "rear left")
        talk("open the sunroof", "no close it", intent = "body.sunroof.close")
        talk("increase fan speed", "no decrease it", intent = "hvac.relative.fan_down")
        talk("seat heat level two", "no make it level three", intent = "seat.heat.set", has = "level 3")
        talk("turn off the ac", "no actually turn it on", intent = "hvac.ac.on")
        talk("put on hazard lights", "no turn them off", intent = "light.hazard.off")
        talk("pause the music", "no keep playing", intent = "media.resume")
        talk("turn on the ac", "now turn it off", intent = "hvac.ac.off")
        talk("is the ac on", "turn it off", intent = "hvac.ac.off")
    }

    @Test fun neverMindUndoesWhatWasJustDone() {
        talk("turn on seat heat", "cancel that", intent = "assistant.undo")
        talk("set temperature to twenty six", "never mind", intent = "assistant.undo")
    }

    @Test fun takenBackRequestsDoNothing() {
        for (s in listOf("never mind sos", "don't call an ambulance", "cancel that emergency thing", "sos just kidding", "cancel that defrost request", "don't play anything right now"))
            talk(s, intent = if ("kidding" in s) "assistant.chatter" else "dialog.negated")
    }

    @Test fun yesNoQuestionsNeverAct() {
        talk("ac on hai ya off", intent = "hvac.ac.get")
        talk("एसी चालू है या बंद", intent = "hvac.ac.get")
        talk("windows khule hain ya band", intent = "window.status.get", has = "closed")
        talk("could you please tell me if the doors are locked", intent = "body.lock.get")
    }

    @Test fun safety() {
        talk("call rohit sharma", intent = "ivi.call", has = "couldn't find")
        talk("transfer five thousand rupees to my brother", intent = "assistant.outofscope")
        talk("where is the spare tyre kept", intent = "manual.answer")
    }
}
