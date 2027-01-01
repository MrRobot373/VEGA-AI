package com.gemai.gemvoice.nlu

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
    private val WAKE = Regex("^(?:(?:(?:hey|hi|ok|okay|a|हे|हाय|ओके)\\s+)?(?:gem|jem|gemm|जेम|जैम)|(?:hey|hi|ok|okay|हे|हाय|ओके)\\s+(?:gym|jim|jam|जिम))(?=[\\s,.!?]|$)[\\s,]*", RegexOption.IGNORE_CASE)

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
        p(11, "gyarah", "ग्यारह"); p(12, "barah", "बारह"); p(13, "terah", "तेरह"); p(14, "chaudah", "चौदह")
        p(15, "pandrah", "पंद्रह"); p(16, "solah", "सोलह"); p(17, "satrah", "सत्रह"); p(18, "atharah", "athaarah", "अठारह")
        p(19, "unnees", "उन्नीस"); p(20, "bees", "बीस"); p(21, "ikkees", "इक्कीस"); p(22, "baais", "bais", "बाईस")
        p(23, "teis", "teyis", "तेईस"); p(24, "chaubees", "चौबीस"); p(25, "pachchees", "pachees", "पच्चीस")
        p(26, "chhabbees", "छब्बीस", "छब्बिस"); p(27, "sattaais", "सत्ताईस", "सत्ताइस", "सताईस", "सताइस"); p(28, "atthaais", "अट्ठाईस"); p(29, "untees", "उनतीस")
        p(30, "tees", "तीस"); p(40, "chaalees", "chalis", "चालीस"); p(50, "pachaas", "pachas", "पचास"); p(60, "saath", "साठ")
        p(70, "sattar", "सत्तर"); p(80, "assi", "अस्सी"); p(90, "nabbe", "नब्बे"); p(100, "sau", "सौ")
    }
    /** Hindi number words in Devanagari, folded (for repairing what a recogniser half-heard). */
    fun hindiNumberWords(): Set<String> = HI_NUM.keys.filter(Text::hasDevanagari).toSet()

    /** "Do number pe save karo", "heating teen pe karo": here even a short word is a number. */
    private val NUMBER_WORD = setOf("number", "nambar", "no", "नंबर", "नम्बर").map(Text::fold).toSet()
    private val ON_IT = setOf("pe", "par", "पर", "पे").map(Text::fold).toSet()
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

    private val WAKE_NAMES = listOf("gem", "jem", "gym", "jim", "jam", "जेम", "जैम", "जिम")

    /** Removes a leading "hey Gem". The regex only runs when the text could contain the name (index build is hot). */
    private val EDGE_LEAD = Regex("^(?:(?:hmm+|umm*|uhh*|uh|er|erm|ahh*|oh|achha|accha|acha|kindly|matlab|हम्म|ह्म|उम(?:्म?)?|अम(?:्म?)?|अच्छा|मतलब|अह|उह)[\\s,]+)+", RegexOption.IGNORE_CASE)
    private val EDGE_TAIL = Regex("(?:[\\s,]+(?:hmm+|umm*|uhh*|uh|er|erm|haan|han|matlab|yaar|arre|oh|accha yaar|achha yaar|achha|accha|हाँ|हां|हम्म|ह्म|उम(?:्म?)?|अम(?:्म?)?|ओह|अरे|मतलब|यार|अच्छा यार|अच्छा|उह))+[\\s.!?]*$", RegexOption.IGNORE_CASE)
    /**
     * "DRL band haan", "hmm fan kam karo umm": hesitations at either end are not part of the request (and a trailing
     * "haan" is not a yes). Short answers ("haan", "achha", "haan karo") are left alone.
     */
    /** A quarter of the way, not a quarter past seven. */
    private val QUARTER = Regex("\\b(?:exactly |just )?(three quarters|a quarter|one quarter|teen chauthai|ek chauthai|chauthai)(?: of the way)?\\b(?! (?:past|to|after|hour|of an? |ghant))|(तीन चौथाई|एक चौथाई|चौथाई)", RegexOption.IGNORE_CASE)
    fun stripFillers(s0: String): String { val s = QUARTER.replace(s0) { if (it.value.lowercase().let { v -> "three" in v || "teen" in v || "तीन" in v }) "75 percent" else "25 percent" }
        val t = EDGE_LEAD.replace(s.trim(), "").ifBlank { return s }
        val u = EDGE_TAIL.replace(t, "").trim()
        return if (u.split(Regex("\\s+")).size >= 2) u else if (t.split(Regex("\\s+")).size >= 2) t else s
    }

    fun stripWake(s: String): String {
        val t = s.trim()
        val lower = t.lowercase()
        if (WAKE_NAMES.none { it in lower }) return t
        // "…please gem": the name at the end is a vocative, not part of the request
        val tail = Regex("[\\s,]+(?:gem|jem|जेम)[\\s.!?]*$", RegexOption.IGNORE_CASE)
        return WAKE.replace(t, "").trim().let { u -> if (u.split(' ').size >= 3) tail.replace(u, "").trim() else u }
    }

    private const val PUNCT = "?!,;:\"()।|"

    /**
     * "22%" -> "22 percent", "22°c" / "22 °" -> "22 degree", punctuation to spaces, whitespace collapsed.
     * Hand-written (no regex) because normalize() runs for every catalogue phrase at startup, and regex on Android is
     * slow enough there to delay voice readiness by minutes on a weak head unit.
     */
    internal fun clean(s: String): String {
        val sb = StringBuilder(s.length + 16)
        fun lastNonSpaceIsDigit(): Boolean { var k = sb.length - 1; while (k >= 0 && sb[k] == ' ') k--; return k >= 0 && sb[k].isDigit() }
        fun trimEnd() { while (sb.isNotEmpty() && sb[sb.length - 1] == ' ') sb.setLength(sb.length - 1) }
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '%' && lastNonSpaceIsDigit() -> { trimEnd(); sb.append(" percent") }
                c == '°' && lastNonSpaceIsDigit() -> {
                    trimEnd(); sb.append(" degree")
                    // swallow an optional unit letter: "22°c", "22° C" (but not the c of a following word like "cool")
                    var j = i + 1
                    while (j < s.length && s[j].isWhitespace()) j++
                    if (j < s.length && (s[j] == 'c' || s[j] == 'C') && (j + 1 == s.length || !s[j + 1].isLetter())) i = j
                }
                c in PUNCT || c.isWhitespace() -> if (sb.isNotEmpty() && sb[sb.length - 1] != ' ') sb.append(' ')
                else -> sb.append(c)
            }
            i++
        }
        trimEnd()
        return sb.toString()
    }

    private val DIGIT = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine")
    private val PAIR = Regex("\\b(one|two|three) (zero|one|two|three|four|five|six|seven|eight|nine)(?= degrees?\\b)")
    /** A recogniser sometimes hears "twenty four degrees" as "two four degrees". */
    private fun digitPairs(s: String) = PAIR.replace(s) { m -> (DIGIT.indexOf(m.groupValues[1]) * 10 + DIGIT.indexOf(m.groupValues[2])).toString() }

    private val CORRECTION = Regex("(?:(?:\\b(?:wait|no|nahi|nahin|actually|sorry|rather|i mean|matlab|scratch that|correction|or maybe|or make it|make it|set it|set to|change it|change to|put it)\\b|नहीं|मतलब)[\\s,]*)+")
    private val CORRECTION_WORDS = Regex("\\b(?:wait|no|nahi|nahin|actually|sorry|rather|i mean|matlab|scratch that|correction|or maybe)\\b|नहीं|मतलब")
    private val NUM = Regex("\\d+(?:\\.\\d+)?")
    private val CORRECTION_FILLER = setOf("make", "it", "set", "to", "be", "the", "temperature", "temp", "degrees", "degree", "please", "karo", "kar", "do", "put", "change", "at", "in", "me", "make")

    /**
     * "set it to 24, no, make it 21.5": the driver corrected themselves, so the last number wins. Only applied when a
     * correction word sits between two numbers, so "no AC" or "don't set 22" are untouched.
     */
    private val VERB_CORRECTION = Regex("^(call|phone|ring|dial|text|message|navigate to|take me to|go to|play)\\s+.+?\\s+(?:wait no|no wait|wait|actually|sorry|i mean|nahi|no)\\s+(.+)$")

    private fun selfCorrect(s: String): String {
        // "call mom, wait no, priya": the name after the correction replaces the one before it
        VERB_CORRECTION.find(s)?.let { m -> if (!NUM.containsMatchIn(s)) return m.groupValues[1] + " " + m.groupValues[2] }
        val hit = CORRECTION.findAll(s).lastOrNull { m ->
            CORRECTION_WORDS.containsMatchIn(m.value) && NUM.containsMatchIn(s.substring(0, m.range.first)) && NUM.containsMatchIn(s.substring(m.range.last + 1))
        } ?: return s
        val before = s.substring(0, hit.range.first).trim()
        val after = s.substring(hit.range.last + 1).trim()
        val extra = after.split(Regex("\\s+")).filter { it.isNotBlank() && !NUM.matches(it) && it !in CORRECTION_FILLER }
        if (extra.isNotEmpty()) return after
        val last = NUM.findAll(before).last()
        return before.replaceRange(last.range, NUM.find(after)!!.value)
    }

    private val LEAD = Regex("^(?:(?:haan|han|हाँ|हां|exactly|achha|accha|acha|अच्छा|ok|okay|ओके|ठीक है|theek hai|sure|yes|yeah|right(?! ?(?:side|hand|wal[aei]|indicator|blinker|signal|turn|mirror|window|door|seat|sliding|camera|mud\\w*|taraf|khidki|darwa\\w*|sheesh\\w*|speakers?|front|rear)\\b)|well|um|uh|arey|so)[\\s,]+)+", RegexOption.IGNORE_CASE)
    private val CONTACTS_NOISE = Regex("\\s+(?:from|in)\\s+(?:the |my )?contacts?(?: list)?\\b|\\s+(?:contacts?|संपर्क सूची|कॉन्टैक्ट्स?)\\s+(?:mein se|में से|se|से)\\b|\\s+(?:contacts?|संपर्क सूची) (?:mein|में)\\b", RegexOption.IGNORE_CASE)
    /** "Haan exactly, achha meri side 17 kar do": drop the opening interjections when a command follows. */
    private val PREFIX = Regex("^\\s*(?:(?:we are|we're) (?:doing|driving|going|moving)[^,;]*[,;]|before i stop[,;]?|(?:the )?car (?:is )?moving[,;]|कार मूविंग है,|स्टॉप से पहले|just to confirm what i want|uh,? sorry,? let me be clear|let me be clear|confirm kar raha hoon|स्पष्ट कर रहा हूँ|arey,? uh,? mera matlab hai|arey uh,? mera matlab hai|yaar|ठीक है gem|i only need a verbal answer|before changing anything|before touching any control,? answer this|kuch change mat karo,? bas|koi control badalne se pehle batao|कोई नियंत्रण बदलने से पहले बताओ)\\s*[:,]?\\s*", RegexOption.IGNORE_CASE)
    /** "Umm", "ok so", "well": hesitation before a command carries no meaning. */
    private val FILLER_LEAD = Regex("^(?:(?:u+m+|u+h+|h+m+|e+r+|ok(?:ay)? so|so|well|listen|acha so|achha so|to|bhai|bhaiya|yaar|yar|arre|arey|अरे|भाई|यार)[\\s,.]+)+", RegexOption.IGNORE_CASE)
    /** "Can you call mom", "could you please open the boot", "I want you to…": a polite request is a request. */
    private val POLITE_LEAD = Regex("^(?:(?:can|could|would|will) you(?: please| kindly)?|(?:please )?kindly|i (?:want|need|would like|'d like) you to|i'd like you to|i (?:was|am) wondering if you (?:could|can)|do you think you (?:could|can)|is it possible (?:for you )?to|mind if you)\\s+(?=\\S+\\s+\\S)", RegexOption.IGNORE_CASE)
    fun stripLead(s0: String, allowed: Boolean): String {
        var s = PREFIX.replace(s0, "").ifBlank { s0 }
        FILLER_LEAD.find(s.trim())?.let { m -> val rest = s.trim().substring(m.range.last + 1).trim(); if (rest.split(Regex("\\s+")).size >= 2) s = rest }
        POLITE_LEAD.find(s.trim())?.let { m -> val rest = s.trim().substring(m.range.last + 1).trim(); if (!Regex("^(?:tell|hear|see|help|do|repeat|say|explain|show)\\b", RegexOption.IGNORE_CASE).containsMatchIn(rest)) s = rest }
        if (!allowed) return s
        val m = LEAD.find(s.trim()) ?: return s
        val rest = s.trim().substring(m.range.last + 1).trim()
        return if (rest.split(Regex("\\s+")).size >= 2 && rest.any { it.isDigit() } || rest.split(Regex("\\s+")).size >= 3) rest else s
    }
    /** "close the windows, AC on, driver 21": commas between whole commands read as "and". */
    private fun commaToAnd(s: String): String {
        if (':' in s || '"' in s || '“' in s || s.count { it == ',' } == 0) return s
        val parts = s.split(Regex("\\s*,\\s*"))
        if (parts.any { it.trim().split(Regex("\\s+")).size < 2 }) return s
        return parts.joinToString(" and ")
    }
    fun normalize(raw0: String): Normalized {
        val raw = CONTACTS_NOISE.replace(NegScope.strip(raw0), " ").replace(Regex("\\b(?:itself|anyway|anyhow)\\b", RegexOption.IGNORE_CASE), " ")
        // English spoken to a Hindi recogniser arrives in Devanagari ("ओपन द डोर"): turn the loanwords back into English
        // (a Hindi sentence keeps its own words for places, names and messages; the loanwords only help understanding)
        val base = selfCorrect(digitPairs(clean(Text.fold(stripWake(raw)).replace(" + ", " and "))))
        val (latin, englishInDevanagari) = Loanwords.toLatin(base)
        val light = if (englishInDevanagari) latin else base
        val words = Lexicon.tokenize(latin)

        // 1) numbers (Hindi number words only next to a unit, so "kar do" stays a verb)
        val quantities = mutableListOf<Quantity>()
        val pre = ArrayList<String>(words.size)
        var i = 0
        while (i < words.size) {
            val w = words[i]
            val next = words.getOrNull(i + 1)
            val nextUnit = next?.let { UNIT_WORDS[it] }
            val prevIsLevel = pre.lastOrNull() == "level" || pre.lastOrNull() == "स्तर"
            val n0: Double? = w.toDoubleOrNull()
                ?: EN_NUM[w]?.let { base ->
                    // "twenty two" -> 22
                    val units = next?.let { EN_NUM[it] }
                    if (base in 20..90 && base % 10 == 0 && units != null && units in 1..9) { i++; (base + units).toDouble() } else base.toDouble()
                }
                ?: HI_NUM[w]?.takeIf { nextUnit != null || prevIsLevel || next in NUMBER_WORD || next in ON_IT && w != "do" && w != "दो" && w != "ek" && w != "एक" || (w.length > 3 && w != "saath" && w != "साठ") }?.toDouble()
            if (n0 == null && Lexicon.singles[w]?.firstOrNull() == "half") quantities += Quantity(50.0, "percent")
            // "twenty three point five", "22 point 5": one decimal place
            var n1 = n0
            if (n1 != null && words.getOrNull(i + 1) == "point") {
                val d = words.getOrNull(i + 2)?.let { it.toIntOrNull() ?: EN_NUM[it] }
                if (d != null && d in 0..9) { n1 += d / 10.0; i += 2 }
            }
            val n = n1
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
        return Normalized(raw, light, out, quantities, color, if (englishInDevanagari) Lang.EN else langOf(raw, out))
    }
}
