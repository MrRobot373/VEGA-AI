package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Normalizer

/**
 * Picks who answers each utterance, by [mode]:
 *  - OFFLINE: Gem's built-in engine ([GemBrain]) only.
 *  - HYBRID: commands the engine is sure of run at once on the tablet; everything else goes to the AI agent.
 *  - AI: the AI agent answers everything except emergencies and questions the engine itself just asked.
 * When the AI can't be reached, the built-in engine answers, so Gem never goes silent. Blocking: call off the main thread.
 */
class GemAssistant(val brain: GemBrain, private val actions: ActionThread = ActionThread.Direct, private val agent: () -> GemAgent?) {
    @Volatile var mode: GemMode = GemMode.HYBRID
    /** Who answered the last turn: "engine", "ai" or "engine (AI unreachable)". */
    @Volatile var lastSource: String = "engine"; private set

    fun respond(text: String): Reply {
        val a = agent().takeIf { mode != GemMode.OFFLINE }
        if (a == null) { lastSource = "engine"; return offline(text) }
        val local = brain.localFirst(text)
        if (mode == GemMode.HYBRID && local || mode == GemMode.AI && mustStayLocal(text)) {
            val r = actions.run { brain.handle(text) }
            if (!r.needsAi && r.kind != Kind.UNKNOWN) { a.remember(text, r); lastSource = "engine"; return r }
            // the engine started but couldn't finish: the model takes over the same words
            a.respond(text, r.lang)?.let { lastSource = "ai"; return it }
            lastSource = "engine (AI unreachable)"; return settle(r)
        }
        val lang = Normalizer.normalize(Normalizer.stripWake(text)).lang
        a.respond(text, lang)?.let { lastSource = "ai"; return it }
        lastSource = "engine (AI unreachable)"
        return offline(text)
    }

    /** Emergencies and answers to the engine's own questions never wait for the network. */
    private fun mustStayLocal(text: String): Boolean = brain.hasPending || brain.isEmergency(text)

    private fun offline(text: String): Reply = settle(actions.run { brain.handle(text) })

    /** A reply that wanted the AI, said without it. */
    private fun settle(r: Reply): Reply {
        if (!r.needsAi) return r
        if (r.kind != Kind.UNKNOWN) return r.copy(needsAi = false)
        return r.copy(needsAi = false,
            en = "I'm not sure about that one. I can control the car, answer questions from the manual, play music, navigate, call or message.",
            hi = "इसका जवाब मेरे पास नहीं है। मैं गाड़ी कंट्रोल कर सकती हूँ, मैनुअल से जवाब दे सकती हूँ, म्यूज़िक, नेविगेशन, कॉल या मैसेज कर सकती हूँ।")
    }

    fun reset() { brain.reset(); agent()?.reset() }
}
