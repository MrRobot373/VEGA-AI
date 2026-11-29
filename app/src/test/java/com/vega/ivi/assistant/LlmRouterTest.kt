package com.vega.ivi.assistant

import com.vega.ivi.assistant.llm.LlmDecision
import com.vega.ivi.assistant.llm.LlmRouter
import com.vega.ivi.assistant.llm.QwenChat
import com.vega.ivi.assistant.llm.StreamLimiter
import com.vega.ivi.voice.nlu.Lang
import com.vega.ivi.voice.nlu.Nlu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LlmRouterTest {
    private val nlu = Nlu.load(File("src/main/assets/nlu/catalogue.json").readText())
    private val router = LlmRouter(nlu)

    @Test fun limiterStopsLoopsAndLongAnswers() {
        val loop = StreamLimiter()
        var go = true
        repeat(40) { if (go) go = loop.accept(" बरामर") }
        assertFalse("a word repeated over and over is cut off", go)
        assertTrue(loop.stoppedEarly)
        val long = StreamLimiter(maxChars = 50)
        assertFalse(long.accept("x".repeat(60)))
        var t = 0L
        val slow = StreamLimiter(timeoutMs = 100, now = { t })
        assertTrue(slow.accept("ok"))
        t = 200
        assertFalse(slow.accept(" more"))
    }

    @Test fun cleansThinkingAndMarkup() {
        assertEquals("Paris is the capital.", LlmRouter.clean("<think>\n\n</think>\n\n**Paris** is the capital.<|im_end|>junk"))
        assertTrue(router.decideAnswer("CMD B") is LlmDecision.Unsure)
        assertTrue(router.decideAnswer("NONE") is LlmDecision.Unsure)
        assertTrue(router.decideAnswer("") is LlmDecision.Unsure)
        val long = router.decideAnswer("word ".repeat(100)) as LlmDecision.Answer
        assertTrue(long.text.length <= 241 && long.text.endsWith("…"))
    }

    @Test fun choosePicksOnlyOfferedCommands() {
        val p = router.choosePrompt("mera mood kharab hai")
        assertTrue(p.candidates.isNotEmpty())
        assertTrue(router.decideChoice("A", p) is LlmDecision.Command)
        assertTrue("letter beyond the list", router.decideChoice("H", p) is LlmDecision.Unsure)
        assertTrue(router.decideChoice("NONE", p) is LlmDecision.Unsure)
    }

    @Test fun qwenTemplateTurnsThinkingOff() {
        val t = QwenChat.format("sys", "hi", listOf("q" to "a"))
        assertTrue(t.startsWith("<|im_start|>system\nsys<|im_end|>"))
        assertTrue(t.endsWith("<|im_start|>assistant\n<think>\n\n</think>\n\n"))
        assertTrue(t.contains("<|im_start|>user\nq<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\na<|im_end|>"))
        assertEquals(Lang.EN, nlu.parse("explain quantum physics").lang)
    }
}
