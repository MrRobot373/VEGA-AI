package com.gemai.demoui.apps

import android.content.Context

data class ManualTopic(val title: String, val body: String)

/** Reads the car manual from assets/manual.txt ("# Title" starts a topic) and searches it offline. */
object ManualStore {
    fun parse(text: String): List<ManualTopic> {
        val out = mutableListOf<ManualTopic>()
        var title: String? = null
        val body = StringBuilder()
        fun flush() { title?.let { out.add(ManualTopic(it, body.toString().trim())) }; body.clear() }
        for (line in text.lines()) {
            if (line.startsWith("# ")) { flush(); title = line.removePrefix("# ").trim() } else if (title != null) body.appendLine(line)
        }
        flush()
        return out
    }

    fun load(ctx: Context): List<ManualTopic> =
        runCatching { parse(ctx.assets.open("manual.txt").bufferedReader().readText()) }.getOrDefault(emptyList())

    /** Every word of [query] must appear in the title or text; title matches come first. */
    fun search(all: List<ManualTopic>, query: String): List<ManualTopic> {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return all
        return all.mapNotNull { t ->
            val hay = (t.title + " " + t.body).lowercase()
            if (words.all { it in hay }) t to (if (words.all { it in t.title.lowercase() }) 0 else 1) else null
        }.sortedBy { it.second }.map { it.first }
    }
}
