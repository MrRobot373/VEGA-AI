package com.vega.ivi.voice

import com.vega.ivi.voice.nlu.Nlu
import com.vega.ivi.voice.nlu.Parse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The product owner's demo sentences (and Hindi/Hinglish equivalents) must parse exactly. */
class DemoUtteranceTest {
    private val nlu = Nlu.load(File("src/main/assets/nlu/catalogue.json").readText())

    private data class Case(val text: String, val intent: String, val zone: String? = null, val slots: Map<String, String> = emptyMap(), val needsZone: Boolean = false)

    private val cases = listOf(
        Case("Hey Vega, call Yash", "ivi.call", slots = mapOf("contact" to "yash")),
        Case("यश को कॉल करो", "ivi.call", slots = mapOf("contact" to "यश")),
        Case("yash ko phone lagao", "ivi.call", slots = mapOf("contact" to "yash")),
        Case("Hey Vega, message Yash that I am on my way", "ivi.send", slots = mapOf("contact" to "yash", "body" to "i am on my way")),
        Case("send a whatsapp to rahul saying i will be late", "ivi.send", slots = mapOf("contact" to "rahul", "body" to "i will be late", "app" to "whatsapp")),
        Case("यश को मैसेज भेजो कि मैं रास्ते में हूँ", "ivi.send", slots = mapOf("contact" to "यश", "body" to "मैं रास्ते में हूँ")),
        Case("yash ko telegram pe message bhejo ki main pahunch gaya", "ivi.send", slots = mapOf("contact" to "yash", "app" to "telegram", "body" to "main pahunch gaya")),
        Case("Open the maps from my location to railway station", "ivi.destination", slots = mapOf("place" to "railway station")),
        Case("रेलवे स्टेशन का रास्ता दिखाओ", "ivi.destination", slots = mapOf("place" to "रेलवे स्टेशन")),
        Case("mujhe airport jana hai", "ivi.destination", slots = mapOf("place" to "airport")),
        Case("take me home", "ivi.home"),
        Case("What is the notification? Read it", "ivi.read"),
        Case("notification padh ke sunao", "ivi.read"),
        Case("क्या मैसेज आया है", "ivi.read"),
        Case("Play Hanuman Chalisa on YouTube", "media.provider.play", slots = mapOf("provider" to "youtube", "query" to "hanuman chalisa")),
        Case("youtube par hanuman chalisa chalao", "media.provider.play", slots = mapOf("provider" to "youtube", "query" to "hanuman chalisa")),
        Case("Play Badshah song on Spotify", "media.provider.play", slots = mapOf("provider" to "spotify", "query" to "badshah")),
        Case("spotify pe badshah ke gaane bajao", "media.provider.play", slots = mapOf("provider" to "spotify", "query" to "badshah", "kind" to "artist")),
        Case("Play music locally on Mohammed Rafi", "media.local.play", slots = mapOf("provider" to "local", "query" to "mohammed rafi")),
        Case("mohammed rafi ke gaane local chalao", "media.local.play", slots = mapOf("query" to "mohammed rafi")),
        Case("Adjust my seat", "dialog.ask_seat", zone = "driver"),
        Case("Adjust driver seat", "dialog.ask_seat", zone = "driver"),
        Case("passenger seat theek karo", "dialog.ask_seat", zone = "passenger"),
        Case("driver ki seat aage karo", "seat.forward", zone = "driver"),
        Case("hi", "assistant.greet"),
        Case("hello vega", "assistant.greet"),
        Case("namaste", "assistant.greet"),
        Case("kaise ho", "assistant.howareyou"),
        Case("open the driver door", "body.door.open", zone = "driver"),
        Case("open the door", "body.door.open", needsZone = true),
        Case("dikki kholo", "body.trunk.open"),
        Case("glove box kholo", "body.glovebox.open"),
        Case("fuel cap kholo", "body.fuel_flap.open"),
        Case("sunroof band karo", "body.sunroof.close"),
        Case("lock the car", "body.lock.lock", zone = "all"),
        Case("saare darwaze lock karo", "body.lock.lock", zone = "all"),
        Case("fold the mirrors", "mirror.fold", zone = "both"),
        Case("AC 22 degree pe set karo", "hvac.temp.set", zone = "all"),
        Case("fan speed badhao", "hvac.relative.fan_up"),
        Case("ambient light blue karo", "cabin.color.ambient.set"),
        Case("turn on privacy mode", "security.privacy.on"),
        Case("mujhe thand lag rahi hai", "comfort.cold"),
        Case("open youtube", "app.open", slots = mapOf("app" to "youtube")),
        Case("kitne baje hain", "assistant.time"),
        Case("pause the music", "media.pause"),
        Case("agla gaana chalao", "media.next"),
        Case("driver window aadha kholo", "window.set", zone = "driver"),
    )

    @Test
    fun demoSentences() {
        val failures = mutableListOf<String>()
        for (c in cases) {
            val p: Parse = nlu.parse(c.text)
            val ok = p.intent == c.intent && (c.zone == null || p.zone == c.zone) && p.needsZone == c.needsZone &&
                c.slots.all { (k, v) -> p.slots[k]?.lowercase() == v }
            if (!ok) failures += "'${c.text}' -> ${p.intent} zone=${p.zone} needsZone=${p.needsZone} slots=${p.slots} conf=${"%.2f".format(p.confidence)}"
        }
        failures.forEach { println("FAIL $it") }
        assertTrue("${failures.size} demo sentence(s) failed:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun compoundCommand() {
        val p = nlu.parse("close all windows and turn on the AC")
        assertTrue(p.isCompound)
        assertEquals(listOf("window.close", "hvac.ac.on"), p.parts.map { it.intent })
        assertEquals("all", p.parts[0].zone)
    }

    @Test
    fun hindiQuantities() {
        val p = nlu.parse("तापमान बाईस डिग्री कर दो")
        assertEquals("hvac.temp.set", p.intent)
        assertEquals(22.0, p.quantities.first().value, 0.0)
    }
}
