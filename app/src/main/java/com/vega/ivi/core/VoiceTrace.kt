package com.vega.ivi.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Timing of one voice turn, stage by stage (idea from the COS40005 reference's per-turn routing logs): where does the
 * time go between pressing the mic / saying "Hey Vega" and VEGA finishing its reply? Each turn has an id; debug builds
 * log a one-line summary (tag VegaTurn) and Settings → Troubleshooting shows the last one.
 */
class VoiceTrace(private val clock: () -> Long, private val log: (String) -> Unit = {}) {
    data class Turn(val id: Int, val source: String, val marks: MutableList<Pair<String, Long>> = mutableListOf(), var notes: MutableList<String> = mutableListOf())

    private var count = 0
    private var current: Turn? = null
    private val _last = MutableStateFlow("No voice turn yet")
    val last: StateFlow<String> = _last.asStateFlow()

    /** [source]: "mic", "wake", "typed". Starting a new turn closes an unfinished one. */
    fun start(source: String) {
        current?.let { finish() }
        current = Turn(++count, source).also { it.marks += "start" to clock() }
    }

    /** Stages used: heard (final transcript), understood (command engine), model (on-device AI), replied, speaking, spoken. */
    fun mark(stage: String) { current?.marks?.add(stage to clock()) }
    fun note(text: String) { current?.notes?.add(text) }

    fun finish() {
        val t = current ?: return
        current = null
        val s = summary(t)
        _last.value = s
        log(s)
    }

    companion object {
        fun summary(t: Turn): String {
            val parts = t.marks.zipWithNext { (_, a), (stage, b) -> "$stage +${b - a} ms" }
            val total = t.marks.last().second - t.marks.first().second
            return "Turn ${t.id} (${t.source}): ${parts.joinToString(" · ")} · total $total ms" +
                if (t.notes.isEmpty()) "" else " [${t.notes.joinToString(", ")}]"
        }
    }
}
