package com.vega.engine.voice

import kotlin.math.max
import kotlin.math.pow

/** What the NLU model gives: a probability per action, in the order of [actions]. */
fun interface Nlu { fun probabilities(text: String): FloatArray }

/** Turns Roman-script text (Whisper's English) into Devanagari so it can be matched by sound. */
fun interface ToDevanagari { fun convert(text: String): String }

/** What is on screen and what the car is doing right now (idea 5). */
data class VoiceContext(
    val screen: Screen = Screen.NONE,
    val callIncoming: Boolean = false,
    val navigationActive: Boolean? = null,
    val choicesShown: Boolean = false,
    val questionAsked: Boolean = false,
) {
    enum class Screen(internal val prefixes: List<String>) {
        NONE(emptyList()),
        MEDIA(listOf("media.", "volume.")),
        NAVIGATION(listOf("nav.")),
        CLIMATE(listOf("hvac.", "seat.heat", "seat.vent", "steering.heat")),
        PHONE(listOf("call.", "contact.", "msg.")),
    }
}

/**
 * Voice decoder: from what the recogniser(s) heard to one of three outcomes (ideas 1-5).
 *
 *  - [Decision.Kind.ACT]       sure enough: run [Decision.actions] first entry (still through the capability gate).
 *  - [Decision.Kind.SHOW_TOP3] show the 3 options; the driver taps or says 1, 2 or 3, then call [confirm].
 *  - [Decision.Kind.ASK_AGAIN] say "sorry, say that again".
 *
 * Same logic and default numbers as `vega-engine/voice/decoder.py`, measured in `vega-engine/docs/voice-decoder-report.md`.
 */
class VoiceDecoder(
    private val actions: List<String>,
    private val nlu: Nlu,
    private val pool: SoundIndex,
    private val toDevanagari: ToDevanagari,
    private val mix: Double = 0.5,
    private val secondEarBelow: Double = 0.6,
    private val actAt: Double = 0.8,
    private val showAt: Double = 0.15,
    private val screenBoost: Double = 1.6,
    private val stateBoost: Double = 1.8,
) {
    data class Decision(val kind: Kind, val actions: List<String>, val scores: List<Double>, val usedSecondEar: Boolean) {
        enum class Kind { ACT, SHOW_TOP3, ASK_AGAIN }
    }

    private val index = actions.withIndex().associate { it.value to it.index }
    private val ownerItems = ArrayList<Triple<String, String, Float>>()
    private var owner: SoundIndex? = null

    /**
     * [heard]: the first recogniser's text (IndicConformer, Devanagari).
     * [secondEar]: runs the second recogniser (Whisper) only when called, i.e. only when the first pass is unsure.
     */
    fun decide(heard: String, secondEar: (() -> String?)? = null, context: VoiceContext? = null, exclude: (String) -> Boolean = { false }): Decision {
        var s = score(heard, exclude)
        var used = false
        if (secondEar != null && s.max() < secondEarBelow) {
            val other = secondEar()
            if (!other.isNullOrBlank()) {
                val sb = score(other, exclude)
                s = DoubleArray(s.size) { (s[it] + sb[it]) / 2 }; used = true
            }
        }
        if (context != null) {
            val p = prior(context)
            for (i in s.indices) s[i] *= p[i]
            val t = s.sum(); for (i in s.indices) s[i] /= t
        }
        val order = s.indices.sortedByDescending { s[it] }.take(3)
        val top = order.map { s[it] }
        val kind = when {
            top[0] >= actAt -> Decision.Kind.ACT
            top[0] >= showAt -> Decision.Kind.SHOW_TOP3
            else -> Decision.Kind.ASK_AGAIN
        }
        return Decision(kind, order.map { actions[it] }, top, used)
    }

    /** Owner memory (idea 4): after the driver confirms or picks an option, remember how their command sounded. */
    fun confirm(heard: String, action: String) {
        ownerItems += Triple(dev(heard), action, 1f)
        owner = SoundIndex.build(ownerItems)
    }

    fun score(text: String, exclude: (String) -> Boolean = { false }): DoubleArray {
        val p = nlu.probabilities(text).map { it.toDouble() }.toDoubleArray()
        val d = dev(text)
        owner?.let { o ->
            val hits = o.search(d, k = 5).filter { it.similarity >= 0.75 }
            vote(hits)?.let { v -> return DoubleArray(p.size) { 0.25 * p[it] + 0.75 * v[it] } }
        }
        val v = vote(pool.search(d, exclude = exclude)) ?: return p
        return DoubleArray(p.size) { (1 - mix) * p[it] + mix * v[it] }
    }

    private fun vote(hits: List<SoundIndex.Hit>, power: Double = 4.0): DoubleArray? {
        val v = DoubleArray(actions.size)
        for (h in hits) index[h.action]?.let { v[it] += h.weight * h.similarity.pow(power) }
        val t = v.sum()
        return if (t > 0) DoubleArray(v.size) { v[it] / t } else null
    }

    private fun prior(c: VoiceContext): DoubleArray = DoubleArray(actions.size) { i ->
        val a = actions[i]
        var p = 1.0
        if (c.screen.prefixes.any { a.startsWith(it) }) p *= screenBoost
        if (a.startsWith("call.control") && c.callIncoming) p *= stateBoost
        if (a == "nav.stop" && c.navigationActive == false) p /= stateBoost
        if (a == "nav.select" && !c.choicesShown) p /= stateBoost
        if ((a == "media.select" || a == "contact.select") && !c.choicesShown) p /= stateBoost
        if (a == "dialog.answer" && !c.questionAsked) p /= stateBoost
        max(p, 1e-9)
    }

    private fun dev(t: String) = if (t.any { it in 'ऀ'..'ॿ' }) t else toDevanagari.convert(t)
}
