package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Nlu
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The same request in roundabout wording must do the same thing, and "done" must always mean that something was done. */
class WordingTest {
    private val nlu = Nlu.load(File("src/main/resources/nlu/catalogue.json").readText())
    private val qa = QaMatrixTest()
    private fun env(setup: String = "") = QaMatrixTest.QaEnv("EV", "GMS SE EV", qa.initial(setup.split(',').filter { it.isNotEmpty() }.toSet()))
    private fun talk(env: QaMatrixTest.QaEnv, vararg turns: String): Reply {
        val b = GemBrain(nlu, env, clock = { 1_000_000L }); var r: Reply? = null
        for (t in turns) r = b.handle(t)
        return r!!
    }
    private fun same(intent: String, vararg said: String, setup: String = "", zone: String? = null) = said.forEach { t ->
        val r = talk(env(setup), t); assertEquals("$t → ${r.en}", intent, r.intent)
        zone?.let { assertTrue("$t → ${r.en}", r.en.contains(it, true)) }
    }

    @Test fun oneDoorManyWays() {
        same("body.door.open", "open my door please", "the driver's side door, let it open", "mere side ka gate khol do yaar", "mujhe utarna hai door khol do", "I want to get out, open the door", zone = "driver")
        same("body.door.open", "I'd like the passenger door opened if that's okay", "open the door for my wife", zone = "passenger")
        same("body.door.close", "rear left door band karo", zone = "rear left")
        same("body.door.get", "door khula hai", "the door is open")
    }

    /** Someone who mentions a thing is not asking for it, and "no" is a no. */
    @Test fun aNoIsANo() {
        val e = env(); talk(e, "mom ko call mat karna"); assertTrue(e.log.joinToString(), e.log.isEmpty())
        val moving = env("driving"); val was = moving.car.state.value.body
        listOf("दरवाज़े खोलो", "open the doors while driving").forEach { assertEquals(it, Kind.REFUSED, talk(moving, it).kind) }
        assertEquals(was.locked, moving.car.state.value.body.locked)
    }

    @Test fun reasonThenRequest() {
        same("window.open", "I need to pay the toll, lower my window")
        same("media.pause", "the light is red, pause the music")
        same("steering.heat.on", "my hands are cold heat the steering")
        same("seat.heat.on", "my wife's seat is cold, heat it", "the passenger is cold heat her seat", zone = "passenger")
        same("seat.heat.set", "passenger seat heat level two", "passenger seat heat 2", zone = "passenger")
        same("seat.forward", "bring my seat nearer the wheel")
        same("seat.back", "my knees are touching the dash, push me back")
    }

    @Test fun changedMyMind() {
        for ((said, want) in listOf("set to 24.5 no make it 27" to 27f, "make it 25.5 wait no 24" to 24f, "set it to 22 sorry 23.5" to 23.5f)) {
            val e = env(); val r = talk(e, said); assertEquals("$said → ${r.en}", want, e.car.state.value.climate.driverTemp, .01f)
        }
    }

    /** A question about a number or a colour is answered by the number or the colour. */
    @Test fun theMissingWord() {
        val e = env()
        assertEquals("Screen brightness 60%.", talk(e, "adjust the brightness", "60").en); assertEquals(60f, e.settings["brightness"])
        assertEquals("Mood light set to blue.", talk(env(), "change the mood light colour", "blue").en)
        assertEquals("Charge limit set to 80%.", talk(env(), "set the charge limit", "80").en)
        assertEquals(Kind.ASK, talk(env(), "set the volume").kind)
        assertEquals("Fan speed 3.", talk(env(), "change the fan speed", "3").en)
    }

    /** Settings that live in the app's screens are really switched, and can be undone. */
    @Test fun settingsAreReallyChanged() {
        fun check(said: String, id: String, want: Any, vararg before: Pair<String, Any>) { val e = env(); e.settings.putAll(before); val r = talk(e, said); assertEquals("$said → ${r.en}", want, e.settings[id]) }
        check("turn on the fog lights", "frontFog", true)
        check("enable sentry mode", "sentry", true)
        check("turn off the dashcam", "dashcam", "Off")
        check("open the glovebox", "glovebox", true)
        check("fold the mirrors", "foldMirrors", true)
        check("valet mode on", "profile", "Valet")
        check("car wash mode on", "washMode", true)
        check("the screen is too bright at night", "brightness", 60f)
        check("screen ki roshni kam kar do", "brightness", 60f)
        check("make the screen brighter", "brightness", 100f)
        check("dark mode laga do", "appearance", "Dark", "appearance" to "Light")
        check("turn on the reading light", "domeLights", "On")
        val e = env(); talk(e, "enable sentry mode", "undo that"); assertEquals(false, e.settings["sentry"])
        val f = env(); talk(f, "headlights off", "turn on front fog lights"); assertEquals(com.gemai.gemcar.HeadlightMode.ON, f.car.state.value.lights.headlights)
        assertEquals(Kind.REFUSED, talk(env("driving"), "fold the mirrors").kind)
        assertTrue(talk(env(), "enable sentry mode", "turn on sentry mode").en.contains("already"))
    }

    /** Every command in the catalogue: a reply that sounds like "done" comes with a change to the car, an app or a setting. */
    @Test fun doneMeansDone() {
        val shows = Regex("(?i)^(?:here'?s|opening|stopped|okay|undone)|already|isn't charging")
        val claims = ArrayList<String>(); val seen = HashSet<String>()
        for (e in Json.parseToJsonElement(File("src/main/resources/nlu/catalogue.json").readText()).jsonObject["entries"]!!.jsonArray) {
            val intent = e.jsonObject["intent"]!!.jsonPrimitive.content
            val said = e.jsonObject["ex"]!!.jsonObject["en"]?.jsonArray?.map { it.jsonPrimitive.content }?.firstOrNull { '{' !in it } ?: continue
            if (!seen.add(intent)) continue
            val replies = listOf("", "unlocked,windowsOpen,trunkOpen,sunroofOpen,acOff,hazardOn,wipersOn").map { setup ->
                val v = env(setup); val before = v.car.state.value; val r = talk(v, said)
                r.takeIf { it.kind == Kind.ACTION && v.car.state.value == before && v.log.isEmpty() && !shows.containsMatchIn(it.en) }
            }
            if (replies.all { it != null }) claims += "$said → ${replies[0]!!.en}"
        }
        // These describe a state that already holds in both cars above, and say so in words the pattern doesn't know.
        val fine = listOf("Climate on", "Air to the face", "Camp mode on", "Pet mode on", "Use the vent sliders")
        assertEquals("", claims.filter { c -> fine.none { it in c } }.joinToString("\n"))
    }

    /** Help is called whenever it is asked for or needed, and only then. */
    @Test fun helpWhenItIsNeeded() {
        same("ivi.sos", "help me", "I've had an accident", "we had an accident at the traffic light call an ambulance", "My friend is hurt badly, get medical help", "मेडिकल इमरजेंसी है", "saans nahi aa rahi")
        same("light.hazard.on", "accident ahead, emergency indicator on", "there is a huge jam ahead is it possible to put on the emergency indicators")
        listOf("should I call an ambulance if I crash", "there was an accident on the news yesterday", "I can't breathe in here, open the window").forEach { t ->
            val e = env(); talk(e, t); assertTrue("$t → ${e.log}", "sos" !in e.log)
        }
    }

    @Test fun politeRoundaboutAndForgetful() {
        same("mirror.fold", "don't forget to fold the mirrors")
        same("ev.limit.set", "क्या आप चार्ज लिमिट अस्सी प्रतिशत पर सेट कर सकते हैं")
        same("hvac.recirc.on", "bahar ki hawa andar mat aane do", "dont let outside air enter the cabin")
        same("seat.recline_more", "hey you know how I like to nap on long drives so please tilt my seat back")
        same("body.trunk.open", "is it possible to open the boot from inside")
        same("media.mute", "yaar itna shor mat maar sound hi bandh kar de please")
        same("dialog.negated", "never mind, don't close the windows", setup = "windowsOpen")
        val e = env(); talk(e, "peeche ki doors par child lock laga do"); assertTrue("the car itself stays as it was", e.car.state.value.body.locked == env().car.state.value.body.locked)
    }

    /** The name comes out of the sentence whole, and without the words around it. */
    @Test fun songsAndPlacesByName() {
        fun asked(log: String, vararg said: String) = said.forEach { t -> val e = env(); val r = talk(e, t); assertTrue("$t → ${e.log} ${r.en}", e.log.any { it.equals(log, true) }) }
        asked("media:search::blinding lights by the weeknd", "play blinding lights by the weeknd")
        asked("media:search::perfect by ed sheeran", "I would love to hear perfect by ed sheeran")
        asked("media:search::dark side of the moon", "play dark side of the moon")
        asked("media:search::किशोर कुमार", "मुझे किशोर कुमार सुनना है")
        asked("nav:place:howrah station", "we need to get to howrah station by five")
        asked("nav:place:dominos", "raste mein dominos par rukna hai")
        asked("nav:place:marine drive", "how do I get to marine drive from here")
        asked("nav:nearby:chinese restaurant", "find me a chinese restaurant nearby")
        asked("nav:nearby:hdfc bank", "get me to the closest hdfc bank")
    }

    /** …but not every "go to" is a place, and talking about music doesn't start it. */
    @Test fun noTripsNobodyAskedFor() = listOf("let's go to bed early tonight", "stop at once", "I need to get to know the car better", "drive to the best of your ability", "kal hum lonavala gaye the",
        "yesterday we went to the taj hotel and it was lovely", "my brother plays guitar in a band", "listen to me carefully", "play with the temperature a bit", "mere bhai ne nayi gaadi li hai jisme sunroof hai", "how do I get to the settings menu").forEach { t ->
            val e = env(); val r = talk(e, t); assertTrue("$t → ${e.log} ${r.en}", e.log.none { it.startsWith("nav:") || it.startsWith("media:") })
        }

    /** "Too warm" is never made warmer. */
    @Test fun aComplaintWantsTheOpposite() {
        for (t in listOf("it's too warm in here", "bahut garmi hai", "it's so hot the windows are fogging up cool it down", "yahan bahut zyada garam hai")) {
            val e = env(); val was = e.car.state.value.climate.driverTemp; val r = talk(e, t); assertTrue("$t → ${r.en}", e.car.state.value.climate.driverTemp < was)
        }
        for (t in listOf("it's too cold in here", "bahut thand lag rahi hai")) {
            val e = env(); val was = e.car.state.value.climate.driverTemp; val r = talk(e, t); assertTrue("$t → ${r.en}", e.car.state.value.climate.driverTemp > was)
        }
        val e = env(); val r = talk(e, "turn on my seat heating", "seat heat is too much"); assertEquals(r.en, 0, e.car.state.value.comfort.heatDriver)
        val v = env("windowsOpen"); talk(v, "rear left close kar do"); assertEquals(0f, v.car.state.value.windows.rl)
        same("media.volume_up", "the music is too quiet"); same("media.volume_down", "music is too loud"); same("hvac.relative.fan_down", "the fan is too strong")
    }

    @Test fun moveItBack() = assertEquals("seat.back", talk(env(), "move seat forward", "actually move it back").intent)

    /** Slang, put plainly. */
    @Test fun everydayTurnsOfPhrase() {
        same("body.lock.lock", "bolt the doors please it's a dodgy area", setup = "unlocked")
        same("body.child_lock.on", "my toddler keeps pulling the rear door handle, stop him from opening it")
        same("light.hazard.off", "no need for the hazards any more", setup = "hazardOn")
        same("hvac.front_defrost.on", "the windscreen's all steamed up")
        same("seat.heat.on", "bum warmers on"); same("seat.memory.save", "remember how my seat is right now"); same("media.next", "I'm bored of this one, play something else")
        same("ivi.charge", "we're running low on juice, where can I plug in", "I'm going to run out of battery, help"); same("ivi.parking", "where can I leave the car around here"); same("ivi.work", "take me to my workplace")
        for (t in listOf("stop asking me if I want to unlock the doors", "nobody asked you to close the window", "you sound tired")) {
            val e = env("windowsOpen"); val was = e.car.state.value; val r = talk(e, t); assertEquals("$t → ${r.en}", was, e.car.state.value)
        }
    }

    /** A question mark, "please" or "for me" changes nothing about what is wanted. */
    @Test fun politeIsStillARequest() {
        same("window.open", "Can you open the driver window?", "could you please open my window?", "khidki khol sakte ho kya?", "क्या आप मेरी खिड़की खोल सकते हैं?", zone = "driver")
        same("body.trunk.open", "Can you open the trunk?", "Would you open the boot?"); same("body.sunroof.open", "Can you open the sunroof?")
        same("hvac.ac.on", "Can you turn on the AC?", "AC on kar doge?", setup = "acOff")
        same("app.open", "please youtube kholo", "open YouTube for me", "Open YouTube.")
        assertTrue(talk(env(), "can you drive by yourself?").kind != Kind.ACTION)
        val e = env(); assertEquals(Kind.ANSWER, talk(e, "Tell me about battery charge percentage").kind); assertEquals(Kind.ANSWER, talk(e, "is the window open?").kind)
    }

    /** What the sentence asks for, not what it complains about. */
    @Test fun theWishNotTheComplaint() {
        same("media.volume_up", "गाना धीमा है इसे तेज़ कर दीजिए"); same("media.volume_down", "music thoda dheema kar na yaar bahut tez hai")
        same("body.child_lock.on", "bachche peeche ke darwaze khol denge, lock kar do"); same("hvac.front_defrost.on", "aage ka sheesha saaf kar de please it is fogged up badly")
        same("body.charge_flap.close", "चार्जिंग पोर्ट ढक दो"); same("note.add", "ek note likh do please"); same("media.shuffle", "शफल मोड ऑन कर दो"); same("ivi.eta", "bhai destination kitna door hai")
    }

    /** Nobody is called or written to because a word sounds like the start of a name. */
    @Test fun nobodyIsCalledByAccident() = listOf("mere phone pe awaaz nahi aa rahi", "phone dead ho gaya hai yaar", "mummy ko paise bhejne ke liye phone hi uthana padta hai", "office mein phone bhool gaya").forEach { t ->
        val e = env(); val r = talk(e, t); assertTrue("$t → ${e.log} ${r.en}", e.log.none { it.startsWith("call:") || it.startsWith("send:") })
    }
}
