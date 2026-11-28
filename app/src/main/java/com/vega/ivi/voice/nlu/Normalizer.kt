package com.vega.ivi.voice.nlu

/** A number found in the utterance with the unit that followed it (if any). */
data class Quantity(val value: Double, val unit: String?)

/** Result of normalisation: canonical tokens for matching plus extracted values. */
data class Normalized(
    val raw: String,
    /** Folded, wake-word-free, punctuation-light text used by free-text patterns. */
    val light: String,
    /** Canonical tokens (fillers removed, numbers → #num, colours → #color). */
    val tokens: List<String>,
    val quantities: List<Quantity>,
    val color: String?,
    val lang: Lang,
)

enum class Lang { EN, HI }

object Normalizer {
    // Compiled once: normalize() runs for every catalogue phrase when the index is built.
    private val PERCENT = Regex("(\\d)\\s*%")
    private val DEGREE = Regex("(\\d)\\s*°\\s*c?")
    private val PUNCT = Regex("[?!,;:\"()।|]+")
    private val SPACES = Regex("\\s+")

    private val WAKE = Regex("^(?:(?:hey|hi|ok|okay|हे|हाय|ओके)\\s+)?(?:vega|veega|wega|vegaa|वेगा|वीगा|वेगा)\\b[\\s,]*", RegexOption.IGNORE_CASE)

    private val EN_NUM = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14,
        "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20,
        "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
        "hundred" to 100,
    )
    private val HI_NUM: Map<String, Int> = buildMap {
        fun p(n: Int, vararg w: String) = w.forEach { put(Text.fold(it), n) }
        p(1, "ek", "एक"); p(2, "do", "दो"); p(3, "teen", "तीन"); p(4, "char", "chaar", "चार"); p(5, "paanch", "panch", "पांच", "पाँच")
        p(6, "chhe", "chah", "छह", "छः"); p(7, "saat", "सात"); p(8, "aath", "आठ"); p(9, "nau", "नौ"); p(10, "das", "दस")
        p(15, "pandrah", "पंद्रह"); p(16, "solah", "सोलह"); p(17, "satrah", "सत्रह"); p(18, "atharah", "athaarah", "अठारह")
        p(19, "unnees", "उन्नीस"); p(20, "bees", "बीस"); p(21, "ikkees", "इक्कीस"); p(22, "baais", "bais", "बाईस")
        p(23, "teis", "teyis", "तेईस"); p(24, "chaubees", "चौबीस"); p(25, "pachchees", "pachees", "पच्चीस")
        p(26, "chhabbees", "छब्बीस"); p(27, "sattaais", "सत्ताईस"); p(28, "atthaais", "अट्ठाईस"); p(29, "untees", "उनतीस")
        p(30, "tees", "तीस"); p(40, "chaalees", "chalis", "चालीस"); p(50, "pachaas", "pachas", "पचास"); p(60, "saath", "साठ")
        p(70, "sattar", "सत्तर"); p(80, "assi", "अस्सी"); p(90, "nabbe", "नब्बे"); p(100, "sau", "सौ")
    }
    private val UNIT_WORDS: Map<String, String> = buildMap {
        fun p(u: String, vararg w: String) = w.forEach { put(Text.fold(it), u) }
        p("degree", "degree", "degrees", "डिग्री", "digri", "°", "°c", "celsius")
        p("percent", "percent", "percentage", "%", "प्रतिशत", "pratishat")
        p("level", "level", "स्तर")
        p("kmh", "km/h", "kmph", "kilometre", "kilometer", "km", "किलोमीटर")
        p("second", "second", "seconds", "sec", "सेकंड")
        p("minute", "minute", "minutes", "min", "मिनट")
        p("mhz", "mhz")
        p("amp", "amp", "amps", "ampere")
    }

    fun langOf(raw: String, tokens: List<String>): Lang {
        if (Text.hasDevanagari(raw)) return Lang.HI
        val words = Lexicon.tokenize(Text.fold(raw))
        return if (words.any { it in Lexicon.HINGLISH_MARKERS }) Lang.HI else Lang.EN
    }

    fun stripWake(s: String): String = WAKE.replace(s.trim(), "").trim()

    fun normalize(raw: String): Normalized {
        var light = Text.fold(stripWake(raw))
        light = light.replace(PERCENT, "$1 percent")
            .replace(DEGREE, "$1 degree")
            .replace(PUNCT, " ")
            .replace(SPACES, " ").trim()
        val words = Lexicon.tokenize(light)

        // 1) numbers (Hindi number words only next to a unit, so "kar do" stays a verb)
        val quantities = mutableListOf<Quantity>()
        val pre = ArrayList<String>(words.size)
        var i = 0
        while (i < words.size) {
            val w = words[i]
            val next = words.getOrNull(i + 1)
            val nextUnit = next?.let { UNIT_WORDS[it] }
            val prevIsLevel = pre.lastOrNull() == "level" || pre.lastOrNull() == "स्तर"
            val n: Double? = w.toDoubleOrNull()
                ?: EN_NUM[w]?.let { base ->
                    // "twenty two" -> 22
                    val units = next?.let { EN_NUM[it] }
                    if (base in 20..90 && base % 10 == 0 && units != null && units in 1..9) { i++; (base + units).toDouble() } else base.toDouble()
                }
                ?: HI_NUM[w]?.takeIf { nextUnit != null || prevIsLevel || (w.length > 3 && w != "saath" && w != "साठ") }?.toDouble()
            if (n == null && Lexicon.singles[w]?.firstOrNull() == "half") quantities += Quantity(50.0, "percent")
            if (n != null) {
                val unit = words.getOrNull(i + 1)?.let { UNIT_WORDS[it] }
                quantities += Quantity(n, unit)
                pre += "#num"
            } else pre += w
            i++
        }

        // 2) phrases + single-token canonicalisation
        val out = ArrayList<String>()
        var color: String? = null
        i = 0
        while (i < pre.size) {
            val w = pre[i]
            val cand = Lexicon.phrases[w]?.firstOrNull { (p, _) ->
                i + p.size <= pre.size && p.indices.all { pre[i + it] == p[it] }
            }
            if (cand != null) { out += cand.second; i += cand.first.size; continue }
            val c = Lexicon.COLORS[w]
            if (c != null) { color = color ?: c; out += "#color"; i++; continue }
            val s = Lexicon.singles[w]
            when {
                s != null -> out += s
                w == "#num" -> out += w
                Text.hasDevanagari(w) -> out += Text.translit(w).let { Lexicon.singles[it]?.firstOrNull() ?: it }
                else -> out += w
            }
            i++
        }
        return Normalized(raw, light, out, quantities, color, langOf(raw, out))
    }
}
