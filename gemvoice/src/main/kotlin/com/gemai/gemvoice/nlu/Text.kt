package com.gemai.gemvoice.nlu

/** Script folding, Devanagari→Roman transliteration and fuzzy-match helpers. Pure Kotlin. */
object Text {
    /** A pattern to be matched against [fold]ed text, which has no dots below the letters (ड़ → ड): the pattern loses them too. */
    fun pattern(re: String): String = re.replace("\u093c?", "").replace("\u093c", "").replace('\u095c', '\u0921').replace('\u095d', '\u0922').replace('\u095b', '\u091c').replace('\u095e', '\u092b').replace('\u0901', '\u0902')

    private const val NUKTA = '़'

    // Precomposed nukta letters U+0958..U+095F map to their base consonant.
    private val NUKTA_BASE = mapOf(
        'क़' to 'क', 'ख़' to 'ख', 'ग़' to 'ग', 'ज़' to 'ज',
        'ड़' to 'ड', 'ढ़' to 'ढ', 'फ़' to 'फ', 'य़' to 'य',
    )

    fun isDevanagari(c: Char) = c in 'ऀ'..'ॿ'
    fun hasDevanagari(s: String) = s.any { isDevanagari(it) }

    /** Lower-case, fold nukta/chandrabindu variants, Devanagari digits and zero-width joiners. */
    fun fold(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input.lowercase()) {
            when {
                ch == NUKTA || ch == '‌' || ch == '‍' -> Unit
                ch in NUKTA_BASE -> sb.append(NUKTA_BASE.getValue(ch))
                ch == 'ँ' -> sb.append('ं') // chandrabindu -> anusvara
                ch in '०'..'९' -> sb.append('0' + (ch - '०'))
                ch == '’' || ch == '‘' -> sb.append('\'')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Find [folded] (a fragment of the folded, lower-cased text) inside [original] and return the original spelling,
     * so dictated message bodies keep the user's exact characters (case, nukta, chandrabindu).
     */
    fun recover(folded: String, original: String): String {
        if (folded.isBlank()) return folded
        val sb = StringBuilder()
        for (ch in folded) {
            when {
                ch == ' ' -> sb.append("[\\s,;:.!?।]+")
                ch == '\u0902' -> sb.append("[\u0902\u0901]")
                NUKTA_BASE.containsValue(ch) -> {
                    val pre = NUKTA_BASE.entries.filter { it.value == ch }.joinToString("") { it.key.toString() }
                    sb.append("(?:").append(Regex.escape(ch.toString())).append("\u093C?|[").append(pre).append("])")
                }
                else -> sb.append(Regex.escape(ch.toString())).append("[\u093C\u200C\u200D]*")
            }
        }
        return Regex(sb.toString(), RegexOption.IGNORE_CASE).find(original)?.value?.trim() ?: folded
    }

    private val CONS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "f", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'ळ' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
    )
    private val VOWELS = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo",
        'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o", 'ऍ' to "e",
    )
    private val MATRAS = mapOf(
        'ा' to "aa", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo", 'ृ' to "ri",
        'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॉ' to "o", 'ॅ' to "e",
    )
    private const val VIRAMA = '्'

    /** Rule-based Devanagari → Roman with word-final schwa deletion. Non-Devanagari chars pass through. */
    fun translit(word: String): String {
        val w = fold(word)
        val sb = StringBuilder()
        var i = 0
        while (i < w.length) {
            val c = w[i]
            val cons = CONS[c]
            when {
                cons != null -> {
                    sb.append(cons)
                    val next = w.getOrNull(i + 1)
                    when {
                        next != null && MATRAS.containsKey(next) -> { sb.append(MATRAS.getValue(next)); i++ }
                        next == VIRAMA -> i++
                        else -> sb.append('a')
                    }
                }
                VOWELS.containsKey(c) -> sb.append(VOWELS.getValue(c))
                c == 'ं' -> sb.append('n')
                c == 'ः' -> sb.append('h')
                MATRAS.containsKey(c) -> sb.append(MATRAS.getValue(c))
                else -> sb.append(c)
            }
            i++
        }
        var out = sb.toString()
        // Schwa deletion: drop an inherent final 'a' after a consonant ("yasha" -> "yash").
        if (out.length > 2 && out.endsWith("a") && !out.endsWith("aa") && isDevanagari(w.last()) && CONS.containsKey(w.last())) {
            out = out.dropLast(1)
        }
        return out
    }

    /**
     * Hindi the way people type it: "सामने की बत्ती जला दो" → "saamne ki batti jala do". The short "a" that nobody says inside a
     * word goes ("saamane"), and long vowels at the end are written short.
     */
    fun hinglish(text: String): String = text.split(' ').joinToString(" ") { w -> if (!hasDevanagari(w)) w else TYPED[fold(w)] ?: run {
        var t = translit(w)
        t = INNER_A.replace(t) { it.groupValues[1] + it.groupValues[2] }
        if (t.length > 2) t = t.replace(Regex("aa$"), "a").replace(Regex("ee$"), "i").replace(Regex("oo$"), "u").replace("aaeen", "ain").replace("aaee", "ai").replace("aao", "ao").replace("aa(?=[dtnlrk][aeiou])".toRegex(), "aa").replace("chchh", "cch")
        t }.let { if (it.startsWith("vaal")) "w" + it.drop(1).replace("aa", "a") else it } }
    /** Words that people don't type the way they are spelled. */
    private val TYPED: Map<String, String> by lazy { ("तेज़ tez तेज tez चार्ज charge अच्छा accha अच्छी acchi अच्छे acche वही wahi वो woh वह woh यह yeh ये ye फ़ोन phone फोन phone करें karein में mein मैं main नहीं nahi हूँ hoon हूं hoon हैं hain सब्जी sabzi सब्ज़ी sabzi " +
        "आवाज़ awaaz आवाज awaaz ज्यादा zyada ज़्यादा zyada दरवाज़ा darwaza दरवाजा darwaza दरवाज़े darwaze दरवाजे darwaze खिड़की khidki खिड़कियाँ khidkiyan शीशा sheesha शीशे sheeshe गाना gaana गाने gaane डैशबोर्ड dashboard गरम garam गर्म garam ठंडा thanda ठंडी thandi थोड़ा thoda थोड़ी thodi " +
        "गाड़ी gaadi गाड़ी gaadi बड़ा bada छोटा chhota बारिश baarish हवा hawa आगे aage पीछे peeche ऊपर upar नीचे neeche बंद band चालू chalu ज़रा zara जरा zara क्यों kyun क्यूँ kyun कौन kaun और aur क्या kya जगाओ jagao कम kam").split(' ').chunked(2).associate { fold(it[0]) to it[1] } }
    private val INNER_A = Regex("([aeiou][bcdfghjklmnpqrstvwyz]{1,2})a((?:[bcdfghjklmnpqrstvwyz]|[bcdgjkpt]h|sh)[aeiou])")

    /** Coarse phonetic key used to compare names across scripts and spellings. */
    fun phoneticKey(s: String): String {
        var t = (if (hasDevanagari(s)) s.split(' ').joinToString(" ") { translit(it) } else s).lowercase()
        t = t.replace(Regex("[^a-z ]"), "")
        val pairs = listOf(
            "chh" to "ch", "aa" to "a", "ee" to "i", "ii" to "i", "oo" to "u", "ou" to "u",
            "ph" to "f", "w" to "v", "z" to "j", "q" to "k", "ck" to "k", "sh" to "s",
            "th" to "t", "dh" to "d", "bh" to "b", "kh" to "k", "gh" to "g", "jh" to "j", "y" to "i",
        )
        for ((a, b) in pairs) t = t.replace(a, b)
        t = t.replace(Regex("(.)\\1+"), "$1")
        return t.split(' ').filter { it.isNotBlank() }.joinToString(" ") { it.trimEnd('h').trimEnd('a').ifEmpty { it } }
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    /** Similarity in [0,1] between two names after phonetic folding. */
    fun nameSimilarity(a: String, b: String): Double {
        val ka = phoneticKey(a); val kb = phoneticKey(b)
        if (ka.isEmpty() || kb.isEmpty()) return 0.0
        if (ka == kb) return 1.0
        val d = levenshtein(ka, kb)
        return 1.0 - d.toDouble() / maxOf(ka.length, kb.length)
    }
}
