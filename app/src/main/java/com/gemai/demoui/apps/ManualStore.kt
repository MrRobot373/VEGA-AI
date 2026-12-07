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

    /** Common spellings people type that the manual words differently; either form matches. */
    private val aliases = mapOf(
        "breaks" to "brake", "break" to "brake", "braking" to "brake", "tire" to "tyre", "tires" to "tyre",
        "trunk" to "boot", "hood" to "bonnet", "ac" to "a/c", "aircon" to "climate", "gearbox" to "transmission",
        "petrol" to "fuel", "gas" to "fuel", "lug" to "wheel", "rotor" to "disc", "rotors" to "disc",
        "disk" to "disc", "disks" to "disc", "milage" to "consumption", "mileage" to "consumption",
    )

    private fun forms(w: String): List<String> {
        val base = if (w.length > 4 && w.endsWith("s") && !w.endsWith("ss")) w.dropLast(1) else w
        return listOfNotNull(base, aliases[w])
    }

    /** Every word of [query] (or its usual alternative) must appear in the topic. Topics are ranked by
     *  matches in the title, then in sub-headings and table labels, then by how often the words occur. */
    fun search(all: List<ManualTopic>, query: String): List<ManualTopic> {
        val words = query.lowercase().split(Regex("[^\\p{L}\\p{N}/]+")).filter { it.isNotBlank() }.map { forms(it) }
        if (words.isEmpty()) return all
        return all.mapNotNull { t ->
            val title = t.title.lowercase()
            val body = t.body.lowercase()
            if (!words.all { f -> f.any { it in title || it in body } }) return@mapNotNull null
            val heads = body.lines().filter { it.startsWith("## ") || it.contains(" | ") }.joinToString(" ") { it.substringBefore(" | ") }
            val score = words.sumOf { f ->
                f.maxOf { w -> (if (w in title) 100 else 0) + (if (w in heads) 20 else 0) + body.split(w).size.minus(1).coerceAtMost(15) }
            }
            t to score
        }.sortedByDescending { it.second }.map { it.first }
    }
}
