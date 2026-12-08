package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Nlu
import com.gemai.gemvoice.nlu.Parse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Phrasings that are NOT in the command catalogue, the way people actually talk. Two rules:
 *  1. a rephrased car command lands on the right command (or asks), and
 *  2. something Gem doesn't understand never turns into a car action: it becomes unknown / a question / a clarification.
 */
class ParaphraseTest {
    private val nlu = Nlu.load(File("src/main/resources/nlu/catalogue.json").readText())
    private val controls = nlu.entries.filter { it.type == "Control" }.map { it.intent }.toSet()

    /** phrase -> accepted intents (prefix match); "SAFE" = anything that is not a car action. */
    private val cases = listOf(
        // rephrased commands
        "bahut garmi lag rahi hai" to listOf("comfort.hot"),
        "mujhe thand lag rahi hai" to listOf("comfort.cold"),
        "gaadi ka darwaza khol do yaar" to listOf("body.door.open", "dialog.clarify"),
        "can you make it a bit cooler in here" to listOf("hvac.relative.cooler", "hvac.temp"),
        "boot ko band kar do" to listOf("body.trunk.close"),
        "Arijit Singh ke gaane bajao" to listOf("media.content"),
        "seat ko thoda peeche khiskao" to listOf("seat.back"),
        "peeche wali khidki thodi neeche karo" to listOf("window.", "dialog.clarify"),
        "kitna petrol bacha hai" to listOf("ice.fuel_level.get", "ice.fuel_range.get", "status.", "dialog.clarify"),
        "I want to go to the airport" to listOf("ivi.destination"),
        "take me to the nearest petrol pump" to listOf("ivi.fuel", "ivi.destination", "nav."),
        "it's too dark in here" to listOf("cabin.light", "light.", "dialog.clarify", "SAFE"),
        "lock the car" to listOf("body.lock"),
        "gaadi lock kar do" to listOf("body.lock"),
        "turn the music down a bit" to listOf("media.volume", "audio.volume", "volume"),
        "sunroof thoda khol do" to listOf("body.sunroof", "sunroof", "roof"),
        "fan tez karo" to listOf("hvac.fan", "hvac.relative.fan_up"),
        "mirror fold kar do" to listOf("mirror.fold"),
        // slot commands: the slot words are new to Gem and must not be held against the match
        "remind me to buy milk at 5" to listOf("ivi.reminder", "note.reminder"),
        "search for kesariya" to listOf("media.content.search", "media.content"),
        "add india gate as a stop" to listOf("ivi.add_stop"),
        // not car commands: must never become an action
        "who won the cricket match yesterday" to listOf("SAFE"),
        "what is the capital of France" to listOf("SAFE"),
        "tell me a fun fact about Delhi" to listOf("SAFE"),
        "mera mood kharab hai" to listOf("SAFE"),
        "how do I make tea" to listOf("SAFE"),
        "aaj ka match kaun jeeta" to listOf("SAFE"),
        "explain quantum physics" to listOf("SAFE"),
        "what's the meaning of life" to listOf("SAFE"),
        "my phone battery is low" to listOf("SAFE"),
        "the kids are sleeping" to listOf("SAFE"),
        "mujhe neend aa rahi hai" to listOf("SAFE"),
        "main bahut thak gaya hoon" to listOf("SAFE"),
        "mujhe bhook lagi hai" to listOf("SAFE", "ivi.destination", "nav.", "ivi.food"),
        "मुझे एक कहानी सुनाओ" to listOf("SAFE", "media.content"),
    )

    private fun ok(p: Parse, accepted: List<String>): Boolean {
        val isAction = p.intent in controls && !p.intent.startsWith("assistant.") && !p.isUnknown && !p.confirm // a confirmed-first guess is not an action
        return accepted.any { a -> if (a == "SAFE") !isAction else p.intent.startsWith(a) || (a == "dialog.clarify" && p.confirm) }
    }

    @Test fun paraphrases() {
        val bad = mutableListOf<String>()
        for ((text, accepted) in cases) {
            val p = nlu.parse(text)
            val line = "PARA | $text | ${p.intent}${if (p.confirm) " (ask first${p.altId?.let { " or " + nlu.entry(it)?.intent } ?: ""})" else ""} | conf=${"%.2f".format(p.confidence)} | ${p.source} | ${p.slots}"
            println(line)
            if (!ok(p, accepted)) bad += "$line  (accepted: $accepted)"
        }
        assertTrue("Misunderstood:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
