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
        val local = brain.localFirst(text) || brain.knowsBest(text)
        if (mode == GemMode.HYBRID && local || mode == GemMode.AI && mustStayLocal(text)) {
            val r = actions.run { brain.handle(text) }
            if (!r.needsAi && r.kind != Kind.UNKNOWN) { a.remember(text, r); lastSource = "engine"; return r }
            // the engine started but couldn't finish: the model takes over the same words
            a.respond(text, r.lang)?.let { lastSource = "ai"; return it }
            lastSource = "engine (AI unreachable)"; return settle(r)
        }
        val lang = Normalizer.normalize(Normalizer.stripWake(text)).lang
        // A clear command doesn't hang on the network: a few seconds for the model, none when it has just failed.
        if (!local || clock() - failedAt > REST) {
            (if (local) a.respond(text, lang, PATIENCE) else a.respond(text, lang))?.let { lastSource = "ai"; failedAt = Long.MIN_VALUE / 2; return it }
            failedAt = clock()
        }
        lastSource = "engine (AI unreachable)"
        return offline(text).let { if (it.kind != Kind.UNKNOWN && "AI mode" !in it.en) it else it.copy(en = "I can't look that up right now. Ask me again in a minute.", hi = "यह मैं अभी नहीं देख पा रही। एक मिनट बाद फिर पूछिए।") }
    }

    /** Emergencies and answers to the engine's own questions never wait for the network; delays and "when it rains" are the engine's too. */
    private fun mustStayLocal(text: String): Boolean = brain.hasPending || brain.isEmergency(text) || brain.knowsBest(text)

    private fun offline(text: String): Reply = settle(actions.run { brain.handle(text) })

    /** A reply that wanted the AI, said without it. */
    private fun settle(r: Reply): Reply {
        if (!r.needsAi) return r
        return r.copy(needsAi = false)
    }

    private var failedAt = Long.MIN_VALUE / 2
    private fun clock() = System.nanoTime() / 1_000_000

    fun reset() { brain.reset(); agent()?.reset() }

    companion object {
        /** How long a command Gem can do itself waits for the model, and how long the model is left alone after failing, ms. */
        internal const val PATIENCE = 4000L
        internal const val REST = 20_000L
    }
}
