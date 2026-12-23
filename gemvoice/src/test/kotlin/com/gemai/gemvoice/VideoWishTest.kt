package com.gemai.gemvoice

import com.gemai.gemcar.WindowPos
import com.gemai.gemvoice.nlu.Nlu
import com.gemai.gemvoice.nlu.Videos
import org.junit.Assert.assertEquals
import org.junit.Test

/** "Turn on YouTube and play …" is one wish; and which windows "left" means depends on where the driver sits. */
class VideoWishTest {
    private val nlu = Nlu.load(GemBrain::class.java.getResourceAsStream("/nlu/catalogue.json")!!.bufferedReader().readText())

    private val asked = listOf(
        "turn on YouTube and play Hanuman Chalisa" to "play:Hanuman Chalisa:youtube:song",
        "open youtube and play hanuman chalisa" to "play:hanuman chalisa:youtube:song",
        "start youtube then play kesariya" to "play:kesariya:youtube:song",
        "youtube kholo aur hanuman chalisa chalao" to "play:hanuman chalisa:youtube:song",
        "youtube chalu karo aur hanuman chalisa lagao" to "play:hanuman chalisa:youtube:song",
        "यूट्यूब खोलो और हनुमान चालीसा चलाओ" to "play:हनुमान चालीसा:youtube:song",
        "यूट्यूब चालू करके अरिजीत सिंह के गाने लगाओ" to "play:अरिजीत सिंह के गाने:youtube:song",
        "hanuman chalisa chalao youtube pe" to "play:hanuman chalisa:youtube:song",
        "hey can you put on youtube and play some old hindi songs" to "play:old hindi songs:youtube:song",
        "open youtube and search for aaj tak live" to "play:aaj tak live:youtube:song",
        "search arijit singh on youtube" to "play:arijit singh:youtube:song",
        "youtube par arijit singh search karo" to "play:arijit singh:youtube:song",
        "show me cricket highlights on youtube" to "play:cricket highlights:youtube:song",
        "play the video of hanuman chalisa" to "play:hanuman chalisa:youtube:song",
        "hanuman chalisa ka video chalao" to "play:hanuman chalisa:youtube:song",
        "open spotify and play kesariya" to "play:kesariya:spotify:song",
        "turn on youtube" to "open:youtube",
        "open youtube and turn on the ac" to "open:youtube",
        "turn on youtube and play hanuman chalisa and close my window" to "play:hanuman chalisa:youtube:song",
        "pause the video" to "media:pause::",
        "next video" to "media:next::",
    )

    @Test fun `one breath one wish`() = assertEquals("", asked.mapNotNull { (said, want) ->
        val env = AppsEnv(); val r = GemBrain(nlu, env).handle(said)
        if (env.log == listOf(want)) null else "$said -> ${env.log} [${r.intent}] ${r.en}"
    }.joinToString("\n"))

    @Test fun `everything else is left as it was said`() {
        for (t in listOf("open the window", "play kesariya", "show me the rear camera", "open the boot and play music", "यूट्यूब", "play the video", "play next video")) assertEquals(t, Videos.plain(t))
    }

    private val sides = listOf(
        "open the left window" to setOf(WindowPos.FRONT_RIGHT),
        "open the right window" to setOf(WindowPos.FRONT_LEFT),
        "open the front left window" to setOf(WindowPos.FRONT_RIGHT),
        "open the left windows" to setOf(WindowPos.FRONT_RIGHT, WindowPos.REAR_LEFT),
        "open all windows on the right side" to setOf(WindowPos.FRONT_LEFT, WindowPos.REAR_RIGHT),
        "बाईं तरफ की खिड़कियां खोलो" to setOf(WindowPos.FRONT_RIGHT, WindowPos.REAR_LEFT),
        "open the rear left window" to setOf(WindowPos.REAR_LEFT),
        "open my window" to setOf(WindowPos.FRONT_LEFT),
        "open all the windows" to WindowPos.entries.toSet(),
    )

    @Test fun `left is the passenger when the driver sits on the right`() = assertEquals("", sides.mapNotNull { (said, want) ->
        val base = AppsEnv(); val env = object : BrainEnv by base { override val rightHandDrive get() = true }
        val r = GemBrain(nlu, env).handle(said)
        val open = WindowPos.entries.filter { base.car.state.value.windows.of(it) > 0f }.toSet()
        if (open == want) null else "$said -> $open ${r.en}"
    }.joinToString("\n"))

    @Test fun `left is the driver when the driver sits on the left`() {
        val env = AppsEnv(); GemBrain(nlu, env).handle("open the left windows")
        assertEquals(setOf(WindowPos.FRONT_LEFT, WindowPos.REAR_LEFT), WindowPos.entries.filter { env.car.state.value.windows.of(it) > 0f }.toSet())
    }

    @Test fun `one door by its side`() {
        val base = AppsEnv(); val env = object : BrainEnv by base { override val rightHandDrive get() = true }
        GemBrain(nlu, env).handle("open the left door")
        assertEquals(setOf(WindowPos.FRONT_RIGHT), base.car.state.value.body.openDoors)
    }
}
