package com.gemai.gemvoice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** The AI tier: a model's suggestions pass through the command engine; the live check runs only when switched on. */
class AiTierTest {
    private fun ask(b: GemBrain, ai: AiAnswerer, said: String): Reply {
        val r = b.handle(said)
        if (!r.needsAi) return r
        val a = ai.answer(b.aiPrompt(r.lang), r.aiContext.orEmpty(), b.history.toList(), said) ?: return r
        return b.aiReply(a, r, ai.tier)
    }

    private class Scripted(val text: String) : AiAnswerer {
        override val tier = Tier.CLOUD_AI
        override fun answer(system: String, context: String, history: List<Pair<String, String>>, question: String) = text
    }

    @Test fun suggestedActionRunsThroughTheRules() {
        val env = FakeEnv(); val b = brain(env)
        val r = ask(b, Scripted("Let me warm you up.\nACTION: driver seat heat 2"), "my grandmother is visiting next week")
        assertEquals(2, env.car.state.value.comfort.heatDriver)
        assertEquals(Kind.ACTION, r.kind); assertEquals(Tier.CLOUD_AI, r.tier)
        assertTrue(r.text, r.text.startsWith("Let me warm you up.") && "2" in r.text)
        assertFalse("ACTION" in r.text)
    }

    @Test fun modelCannotUnlockOrDrive() {
        val env = FakeEnv(); val b = brain(env)
        val r = ask(b, Scripted("Sure.\nACTION: unlock the car\nACTION: open the boot"), "tell me something nice")
        assertTrue(env.car.state.value.body.locked)
        assertFalse(env.car.state.value.body.trunkOpen)
        assertEquals(Kind.ANSWER, r.kind); assertEquals("Sure.", r.text)
    }

    @Test fun noKeyMeansNoCall() {
        assertNull(CloudAi(models = { listOf("x") }, key = { "" }).answer("s", "", emptyList(), "q"))
    }

    @Test fun cleansMarkdownAndThinking() {
        assertEquals("Hello there.", CloudAi.clean("<think>hmm</think>**Hello** there."))
    }

    /** Real calls to NVIDIA. Run with GEM_LIVE_AI=1 (the key comes from the network proxy, never from code). */
    @Test fun liveNemotron() {
        assumeTrue(System.getenv("GEM_LIVE_AI") == "1")
        val ai = CloudAi(models = { CloudAi.NVIDIA_MODELS.map { it.id } }, key = { "proxy-injected" })
        val out = StringBuilder("# Gem AI tier, live\n\n")
        for (said in listOf(
            "why does my range drop so much in winter",
            "can you suggest a good way to keep kids busy on a long drive",
            "मुझे गर्मी लग रही है",
            "what is the difference between AC and DC charging for my car",
            "tell me a joke",
            "is it bad to charge to 100 percent every day",
            "brake fluid kyun badalna padta hai",
            "I'm feeling really cold",
        )) {
            val env = FakeEnv(); val b = brain(env)
            val t = System.currentTimeMillis()
            val r = ask(b, ai, said)
            out.append("**$said**  \n${r.text}  \n_${r.tier} · ${r.kind} · ${System.currentTimeMillis() - t} ms · ${ai.lastModel ?: ai.lastError}_\n\n")
        }
        File("build/reports").mkdirs(); File("build/reports/ai-live.md").writeText(out.toString())
        println(out)
    }
}
