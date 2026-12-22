package com.gemai.gemvoice.nlu

/**
 * One spelling for a word however it was written: "चढ़ाओ", "chadhao" and "chadhaao" all become "cadao".
 *
 * Typed Hinglish, a Hindi recogniser and an English recogniser write the same word in different scripts and with
 * different vowels; the intent model looks at this form, so what it learned from one helps with the others.
 */
object Roman {
    private val CONS = HashMap<Char, String>().apply {
        fun p(r: String, s: String) = s.forEach { put(it, r) }
        p("k", "कख"); p("g", "गघ"); p("c", "चछ"); p("j", "जझ"); p("t", "टठतथ"); p("d", "डढदध"); p("n", "णनञङ")
        p("p", "प"); p("f", "फ"); p("b", "बभ"); p("m", "म"); p("y", "य"); p("r", "र"); p("l", "लळ"); p("v", "व"); p("s", "सशष"); p("h", "ह")
    }
    private val VOWEL = HashMap<Char, String>().apply {
        fun p(r: String, s: String) = s.forEach { put(it, r) }
        p("a", "अआा"); p("i", "इईिी"); p("u", "उऊुू"); p("e", "एऐेै"); p("o", "ओऔोौऑॉ"); p("ri", "ऋृ")
    }
    private const val HALANT = '्'

    fun canon(word: String): String = if (Text.hasDevanagari(word)) squeeze(deva(Text.fold(word))) else latin(word)

    private fun deva(w: String): String {
        // letters as (consonant, vowel) units; "" = the vowel is the unwritten "a"
        val c = ArrayList<String>(); val v = ArrayList<String?>()
        for (ch in w) when {
            CONS[ch] != null -> { c += CONS.getValue(ch); v += "" }
            ch == HALANT -> if (v.isNotEmpty()) v[v.lastIndex] = null
            ch == 'ं' || ch == 'ँ' -> { c += "n"; v += null }
            VOWEL[ch] != null -> if (v.isNotEmpty() && v.last() == "" && ch !in "अआइईउऊएऐओऔऑऋ") v[v.lastIndex] = VOWEL.getValue(ch) else { c += ""; v += VOWEL.getValue(ch) }
        }
        // The unwritten "a" is silent at the end of a word and between two spoken syllables (खोलना = kholna).
        for (i in v.indices.reversed()) if (v[i] == "") {
            val last = i == v.lastIndex
            val between = i > 0 && !v[i - 1].isNullOrEmpty() && i < v.lastIndex && !v[i + 1].isNullOrEmpty() && c[i + 1].isNotEmpty()
            v[i] = if ((last && i > 0) || between) null else "a"
        }
        return buildString { for (i in c.indices) { append(c[i]); append(v[i] ?: "") } }
    }

    private fun latin(word: String): String {
        var w = word.lowercase().filter { it in 'a'..'z' }
        if (w.isEmpty()) return ""
        for ((a, b) in STEPS) w = w.replace(a, b)
        if (w.length > 2 && w.endsWith("y")) w = w.dropLast(1) + "i"
        return squeeze(w)
    }
    private val STEPS = listOf("tion" to "san", "ck" to "k", "ph" to "f", "sh" to "s", "chh" to "c", "ch" to "c", "kh" to "k", "gh" to "g", "th" to "t", "dh" to "d", "bh" to "b", "jh" to "j",
        "w" to "v", "z" to "j", "x" to "ks", "q" to "k", "aa" to "a", "ee" to "i", "ii" to "i", "oo" to "u", "uu" to "u", "ai" to "e", "ay" to "e", "au" to "o", "ou" to "o")

    private fun squeeze(w: String): String = buildString { for (ch in w) if (isEmpty() || last() != ch) append(ch) }
}
