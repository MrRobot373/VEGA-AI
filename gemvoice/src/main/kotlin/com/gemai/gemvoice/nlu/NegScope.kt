package com.gemai.gemvoice.nlu

/**
 * "Open the windows, don't touch the AC" asks for one thing and rules out another. A negative clause beside a positive
 * one is dropped before the sentence is understood, so the refusal is not mistaken for "don't do it". A correction
 * ("Mummy, no, call Priya") keeps what comes after the correction. Quoted text is left alone.
 */
object NegScope {
    private val NEG = Regex("(?<![\\p{L}\\p{M}])(?:mat|don't|dont|do not|never|nahi|nahin|not|no|without|na karna)(?![\\p{L}\\p{M}])|मत|नहीं|नही")
    private val CORRW = Regex("(?<![\\p{L}\\p{M}])(?:actually|instead|wait)(?![\\p{L}\\p{M}])")
    private val CANC = Regex("(?<![\\p{L}\\p{M}])cancel(?![\\p{L}\\p{M}])|कैंसल|रद्द")
    private val NUMCORR = Regex("\\d\\s*(?:nahi|nahin|no|not|नहीं|नही)\\s*\\d")
    private val NEG_START = Regex("^(?:nahi|nahin|no|nope|नहीं|नही|actually|wait|instead)(?![\\p{L}\\p{M}])[\\s,]*(?:nahi|nahin|no|नहीं|नही)?[\\s,]*")
    private val NEG_END = Regex("(?:nahi|nahin|not|नहीं|नही|mat|मत)\\s*$")
    private val SPLIT = Regex("(?<=[,;।.!?])\\s+|\\s*[,;।]\\s*|\\s+(?:but|lekin|magar|बट|लेकिन)\\s+")
    private val FILLER = setOf("yaar", "gem", "jem", "hey", "ok", "okay", "uh", "um", "arey", "are", "sorry", "please", "just", "to", "confirm", "what", "i", "want", "ठीक", "है", "जेम", "यार", "अरे", "so", "and", "भाई", "bhai")
    private val QUOTE = Regex("[\"“”]([^\"“”]*)[\"“”]")

    fun strip(text: String): String {
        val lowered = text.lowercase()
        if (!NEG.containsMatchIn(lowered) && !CORRW.containsMatchIn(lowered) && !CANC.containsMatchIn(lowered)) return text
        // a message or note body after a colon is the user's own words
        val colon = text.indexOf(':')
        val head = if (colon in 0..120) text.substring(0, colon) else text
        val body = if (colon in 0..120) text.substring(colon) else ""
        val quotes = ArrayList<String>()
        val masked = QUOTE.replace(head) { quotes += it.value; "§${quotes.size - 1}§" }
        val clauses = masked.split(SPLIT).map { it.trim() }.filter { it.isNotEmpty() }
        if (clauses.size < 2) return text
        var kept = clauses
        // a correction: what follows "no / nahi" replaces what came before
        val corr = kept.indexOfLast { NEG_START.containsMatchIn(it.lowercase()) && NEG_START.replace(it.lowercase(), "").isNotBlank() }
        if (corr > 0) kept = listOf(NEG_START.replace(kept[corr], "").let { if (it.isBlank()) kept[corr] else restoreCase(kept[corr], it) }) + kept.drop(corr + 1)
        kept = kept.filterNot { c -> val l = c.lowercase(); if (NUMCORR.containsMatchIn(l)) return@filterNot false; (NEG.containsMatchIn(l) || CANC.containsMatchIn(l)) && !NEG_START.containsMatchIn(l) || NEG_END.containsMatchIn(l) }
        val words = kept.joinToString(" ").split(Regex("\\s+")).filter { it.isNotBlank() && it.lowercase() !in FILLER }
        if (kept.size == clauses.size || words.size < 2) return text
        var out = kept.joinToString(", ").replace(Regex("\\s+instead\\b", RegexOption.IGNORE_CASE), "")
        out = Regex("§(\\d+)§").replace(out) { quotes[it.groupValues[1].toInt()] }
        return out + body
    }

    private fun restoreCase(orig: String, lowered: String): String = orig.takeLast(lowered.length)
}
