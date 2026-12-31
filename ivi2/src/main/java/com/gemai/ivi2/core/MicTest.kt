package com.gemai.ivi2.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gemai.demoui.voice.Mic
import com.gemai.demoui.voice.MicCheck
import kotlinx.coroutines.Job

/** The microphone check: every way this unit can record, the same lines through each, and the best one kept. About a minute. */
class MicTest(private val ivi: Ivi) {
    /** Which reading is on (null: none), of [steps]. */
    var at by mutableStateOf<Int?>(null); private set
    var note by mutableStateOf(""); private set
    var scores by mutableStateOf(emptyList<MicCheck.Score>()); private set
    val steps: List<Pair<Mic, String>> = MicCheck.LINES.flatMap { l -> Mic.entries.map { it to l } }
    val line get() = at?.let { steps[it].second }.orEmpty()
    private var job: Job? = null
    /** For tests: what one reading gives. */
    internal var hear: suspend (Mic, String) -> MicCheck.Trial? = { m, l -> ivi.m.voice.trial(m, l) }

    fun start() {
        job?.cancel(); scores = emptyList(); note = ""; at = 0
        job = ivi.run {
            val got = ArrayList<MicCheck.Trial>(); val silent = HashMap<Mic, Int>(); var i = 0
            while (i < steps.size) { val (mic, line) = steps[i]
                if ((silent[mic] ?: 0) >= 2) { i++; continue }                       // this unit doesn't record that way
                at = i; val t = hear(mic, line)
                if (t == null) { silent.merge(mic, 1, Int::plus); note = "I didn't hear that. Once more, please."; if (silent.values.sum() > 8) break; continue }
                note = ""; got += t; i++
            }
            val now = ivi.m.voice.mic; val best = MicCheck.best(got, now); scores = MicCheck.scores(got)
            if (scores.none { it.heard >= .3 }) finish("I couldn't hear you well enough to compare. Nothing was changed.")
            else { ivi.m.voice.mic = best; ivi.keep("micCheck", scores.joinToString(", ") { "${it.mic.title} ${Math.round(it.heard * 100)}% ${Math.round(it.above)} dB" }); finish(if (best == now) "\"${best.title}\" stays: nothing else was clearly better." else "\"${best.title}\" hears you best here. Gem uses it from now on.") }
        }
    }
    fun use(m: Mic) { ivi.m.voice.mic = m; note = "Gem listens with \"${m.title}\" now." }
    fun stop() { job?.cancel(); if (at != null) finish("") }
    private fun finish(words: String) { at = null; note = words; ivi.m.voice.sampled() }
}
