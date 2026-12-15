package com.vega.engine.voice

/**
 * Roman script (English or chat-style Hindi) to Devanagari, so Whisper's text can be matched by sound against the pool.
 *
 * Words from the shipped lexicon (`lexicon.tsv`, made by `vega-engine/nlu/translit.py` from the English
 * pronunciation dictionary) are looked up; any other word is spelled with chat-Hindi rules (same rules as
 * translit.py's `hindi()`).
 */
class Transliterator(private val lexicon: Map<String, String>, englishDevanagari: Set<String> = emptySet()) : ToDevanagari {

    /** Phonetic keys of English words as written in Devanagari ("ओपन", "डोर"), to tell whether a heard command sounds English. */
    private val englishKeys: Set<String> = englishDevanagari.mapTo(HashSet()) { PhoneticKey.of(it) }

    /** Share of the words in [devanagari] that are English words (0..1). */
    fun englishShare(devanagari: String): Double {
        val w = PhoneticKey.of(devanagari).split(' ').filter { it.isNotEmpty() }
        return if (w.isEmpty()) 0.0 else w.count { it in englishKeys }.toDouble() / w.size
    }

    override fun convert(text: String): String =
        Regex("[A-Za-z']+|\\d+").findAll(text).joinToString(" ") { m ->
            val w = m.value.lowercase()
            if (w[0].isDigit()) w else lexicon[w] ?: hindi(w)
        }

    companion object {
        /** `roman<TAB>devanagari[<TAB>en|hi]` per line. */
        /** [englishKeys]: phonetic keys of English words (`english_keys.txt`); if null, the lexicon's "en" flags are used. */
        fun fromTsv(lines: Sequence<String>, englishKeys: Sequence<String>? = null): Transliterator {
            val lex = HashMap<String, String>(); val en = HashSet<String>()
            for (l in lines) {
                if ('\t' !in l) continue
                val p = l.split('\t'); lex[p[0]] = p[1].trim()
                if (p.getOrNull(2)?.trim() == "en") en += p[1].trim()
            }
            return Transliterator(lex, englishKeys?.map { it.trim() }?.filter { it.isNotEmpty() }?.toHashSet() ?: en)
        }

        private val CONS = linkedMapOf(
            "kh" to "ख", "gh" to "घ", "chh" to "छ", "ch" to "च", "jh" to "झ", "th" to "थ", "dh" to "ध", "ph" to "फ",
            "bh" to "भ", "sh" to "श", "k" to "क", "g" to "ग", "j" to "ज", "t" to "त", "d" to "द", "n" to "न",
            "p" to "प", "b" to "ब", "m" to "म", "y" to "य", "r" to "र", "l" to "ल", "v" to "व", "s" to "स", "h" to "ह", "f" to "फ",
        )
        // (independent vowel, sign after a consonant); "a" after a consonant is the inherent vowel.
        private val VOW = linkedMapOf(
            "aa" to ("आ" to "ा"), "ai" to ("ऐ" to "ै"), "au" to ("औ" to "ौ"), "ii" to ("ई" to "ी"), "uu" to ("ऊ" to "ू"),
            "a" to ("अ" to ""), "i" to ("इ" to "ि"), "u" to ("उ" to "ु"), "e" to ("ए" to "े"), "o" to ("ओ" to "ो"),
            "A" to ("आ" to "ा"), "I" to ("ई" to "ी"),
        )

        /** Chat-style Hindi word to Devanagari: "neeche" -> नीचे, "karna" -> करना, "band" -> बंद. */
        fun hindi(word: String): String {
            var w = word.lowercase().replace("ee", "ii").replace("oo", "uu").replace('w', 'v').replace('z', 'j').replace('q', 'k')
                .replace("x", "ks").replace(Regex("c(?!h)"), "k")
            if (w.length >= 2 && w.endsWith("a")) w = w.dropLast(1) + "A"
            if (w.endsWith("i") && !w.endsWith("ii")) w = w.dropLast(1) + "I"
            val out = StringBuilder()
            var i = 0
            var afterConsonant = false
            while (i < w.length) {
                val c = CONS.keys.firstOrNull { w.startsWith(it, i) }
                if (c != null) {
                    if (afterConsonant) out.append('्')
                    out.append(CONS.getValue(c)); afterConsonant = true; i += c.length; continue
                }
                val v = VOW.keys.firstOrNull { w.startsWith(it, i) }
                if (v != null) {
                    val (ind, sign) = VOW.getValue(v)
                    out.append(if (afterConsonant) sign else ind); afterConsonant = false; i += v.length; continue
                }
                i++ // unknown letter: skip
            }
            var d = out.toString()
            d = d.replace(Regex("न्(?=[क-ह])"), "ं")            // band -> बंद
            d = d.replace(Regex("्(?![रयव])"), "")               // rakhna -> रखना
            return d.trimEnd('्')
        }
    }
}
