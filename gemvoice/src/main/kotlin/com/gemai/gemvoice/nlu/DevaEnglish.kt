package com.gemai.gemvoice.nlu

import kotlin.math.abs
import kotlin.math.ln

/**
 * English that a Hindi recogniser wrote down by ear, back into English:
 * "प्लीज़ ओपन अ ब्राउज़र विंडो" → "please open a browser window".
 *
 * Every English word Gem knows has its spoken form in Devanagari (from the CMU pronouncing dictionary). A word that was
 * heard is matched against them by sound, and a small word-pair model picks the reading that makes a sentence, with
 * everyday Hindi words competing. Built by qa/build_deva_en.py; plain Kotlin, a few milliseconds per sentence.
 */
class DevaEnglish private constructor(
    private val words: Array<String>, private val forms: Array<Array<CharArray>>, private val uni: IntArray,
    private val bi: Map<Long, Int>, private val hindi: Map<String, Int>, private val start: Int,
) {
    private val index = words.withIndex().associate { it.value to it.index }
    private val total = uni.sum().toDouble()
    private val hindiTotal = hindi.values.sum().toDouble()
    private class Cand(val word: Int, val d: Float)
    private val cache = object : LinkedHashMap<String, List<Cand>>(256, 0.75f, true) { override fun removeEldestEntry(e: Map.Entry<String, List<Cand>>?) = size > 600 }

    private fun candidates(w: String): List<Cand> = synchronized(cache) {
        cache.getOrPut(w) {
            val a = w.toCharArray()
            val mx = 0.35f + 0.22f * w.count { it != HALANT }
            val out = ArrayList<Cand>()
            for (k in words.indices) {
                var best = 99f
                for (f in forms[k]) if (abs(f.size - a.size) <= 4) best = minOf(best, distance(a, f, mx))
                if (best <= mx) out += Cand(k, best)
            }
            out.sortedBy { it.d }.take(12)
        }
    }

    private fun lp(prev: Int, w: Int): Double {
        val u = (uni[w] + 0.3) / (total + 1500)
        val cp = if (prev >= 0) uni[prev] else 0
        return ln(if (cp > 0) 0.6 * (bi[key(prev, w)] ?: 0) / cp + 0.4 * u else u)
    }

    private class Path(val score: Double, val last: Int, val english: Boolean, val text: List<String>, val n: Int)

    private fun decode(tokens: List<String>, hindiBonus: Double): Path {
        var beam = listOf(Path(0.0, start, true, emptyList(), 0))
        for (t in tokens) {
            val deva = Text.hasDevanagari(t)
            // "और" is Hindi for "and"; it only sounds like "or".
            val cs = if (t == AUR) listOfNotNull(index["and"]?.let { Cand(it, 0f) }) else if (deva) candidates(t) else index[t]?.let { listOf(Cand(it, 0f)) }.orEmpty()
            val h = ln(((hindi[t] ?: 0) + 0.15) / (hindiTotal + 3000))
            val next = ArrayList<Path>()
            for (p in beam) {
                for (c in cs) next += Path(p.score + lp(p.last, c.word) - EDIT * c.d - if (p.english) 0.0 else SWITCH, c.word, true, p.text + words[c.word], p.n + 1)
                next += Path(p.score + h + hindiBonus - if (p.english) SWITCH else 0.0, -1, !deva, p.text + t, p.n + if (deva) 0 else 1)
            }
            val seen = HashSet<Int>()
            beam = next.sortedByDescending { it.score }.filter { seen.add(it.last) }.take(BEAM)
        }
        return beam.first()
    }

    /** Every spoken form, as written: real words, so a repair must not turn "पावर" (power) into "वाइपर" (wiper). */
    fun isForm(w: String): Boolean = soft(w).let { it in formSet || (hindi[it] ?: 0) >= 3 }
    private val formSet: Set<String> by lazy { forms.flatMap { f -> f.map { String(it) } }.toHashSet() }

    /** An English word Gem has met. */
    fun knows(w: String) = w in index

    /** The English sentence behind [text], or null when it isn't (mostly) English. */
    fun english(text: String): String? {
        if (!Text.hasDevanagari(text)) return null
        val tokens = text.split(' ').map { soft(it.trim(',', '।', '.', '!', '?')) }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        val first = decode(tokens, 0.5)
        if (first.n < tokens.size * SHARE) return null
        val best = if (first.n < tokens.size) decode(tokens, -9.0) else first
        return best.text.filter { !Text.hasDevanagari(it) }.joinToString(" ").takeIf { it.isNotBlank() }
    }

    /**
     * English with a name in it ("Play हनुमान चालीसा on YouTube", "पुट लता मंगेशकर ऑन"): the words that are English in English, the name
     * as it is spelled in Latin letters; null when something else in the sentence is Hindi. Read word for word as English the
     * name would be lost ("play human on youtube").
     */
    fun withName(text: String, hindiWord: (String, Boolean) -> Boolean): String? {
        val w = text.split(' ').filter { it.isNotBlank() }; if (w.size !in 2..10 || w.none(Text::hasDevanagari)) return null
        var english = 0; var names = 0; val latin = w.count { !Text.hasDevanagari(it) }; val sure = latin >= 2 || latin == 1 && w.size <= 3 && !Text.hasDevanagari(w[0])
        val out = w.map { x -> if (!Text.hasDevanagari(x)) { english++; x } else { val t = soft(x)
            if (hindiWord(Text.fold(x), sure)) return null
            val c = candidates(t).firstOrNull()?.takeIf { if (sure) it.d <= 0.05f && words[it.word] !in NAMELIKE else it.d <= 0.3f || it.d <= 0.8f && t.length >= 7 }
            if (c != null) { english++; words[c.word] } else if (!sure && (hindi[t] ?: 0) >= 3) return null else { names++; Text.hinglish(x).replace("aa", "a").replace("ee", "i").replace("oo", "u") } } }
        return out.joinToString(" ").takeIf { names in (if (sure) 0 else 1)..4 && english * 2 >= w.size - 1 && english > 0 }
    }

    companion object {
        private val AUR = soft("और")
        private val NAMELIKE = setOf("human", "pre", "pee", "ma", "john", "mom")
        private const val HALANT = '्'
        private const val SWITCH = 2.0; private const val EDIT = 3.4; private const val SHARE = 0.6; private const val BEAM = 14
        private fun key(a: Int, b: Int) = a.toLong() shl 20 or b.toLong()

        /** Long and short vowels, ए/ऐ and ओ/औ/ऑ are written interchangeably for English sounds. */
        fun soft(s: String): String = buildString {
            for (ch in Text.fold(s)) append(when (ch) { 'ऑ', 'औ' -> 'ओ'; 'ॉ', 'ौ' -> 'ो'; 'ई' -> 'इ'; 'ी' -> 'ि'; 'ऊ' -> 'उ'; 'ू' -> 'ु'; 'ऐ' -> 'ए'; 'ै' -> 'े'; else -> ch })
        }

        private const val VOWELS = "अआाइिउुएेओोृ"
        private val INDEP = mapOf('आ' to 'ा', 'इ' to 'ि', 'उ' to 'ु', 'ए' to 'े', 'ओ' to 'ो')
        private val PLAIN = mapOf('ख' to 'क', 'घ' to 'ग', 'छ' to 'च', 'झ' to 'ज', 'ठ' to 'ट', 'ढ' to 'ड', 'थ' to 'ट', 'ध' to 'ड', 'भ' to 'ब', 'फ' to 'प', 'त' to 'ट', 'द' to 'ड',
            'श' to 'स', 'ष' to 'स', 'ण' to 'न', 'ं' to 'न', 'व' to 'ब')
        private val GROUP: Map<Char, Int> = listOf("कखगघ", "चछजझ", "टठडढतथदध", "पफबभव", "सशष", "नणंमङञ", "रल").flatMapIndexed { i, g -> g.map { it to i } }.toMap()
        private fun sub(a: Char, b: Char): Float = when {
            a == b || INDEP[a] == b || INDEP[b] == a -> 0f
            (PLAIN[a] ?: a) == (PLAIN[b] ?: b) -> 0.25f
            a in VOWELS && b in VOWELS -> 0.5f
            GROUP[a] != null && GROUP[a] == GROUP[b] -> 0.5f
            else -> 1.2f
        }
        private fun ins(c: Char) = if (c == HALANT) 0f else if (c in VOWELS) 0.45f else 1f

        internal fun distance(a: CharArray, b: CharArray, mx: Float): Float {
            var p = FloatArray(b.size + 1); var d = FloatArray(b.size + 1)
            for (j in b.indices) p[j + 1] = p[j] + ins(b[j])
            for (ca in a) {
                val ia = ins(ca); d[0] = p[0] + ia; var low = d[0]
                for (j in b.indices) { val x = minOf(p[j + 1] + ia, d[j] + ins(b[j]), p[j] + sub(ca, b[j])); d[j + 1] = x; if (x < low) low = x }
                if (low > mx) return 99f
                val t = p; p = d; d = t
            }
            return p[b.size]
        }

        /** Loaded on first use (about 100 KB); null when the file isn't bundled. */
        val bundled: DevaEnglish? by lazy { DevaEnglish::class.java.getResourceAsStream("/nlu/deva_en.tsv")?.bufferedReader()?.use { load(it.lineSequence()) } }

        /** Lines: `w word count form|form`, `b word word count`, `h hindi-word count` (tab separated, words before pairs). */
        fun load(lines: Sequence<String>): DevaEnglish {
            val ws = ArrayList<String>(); val fs = ArrayList<Array<CharArray>>(); val us = ArrayList<Int>()
            val bi = HashMap<Long, Int>(); val hi = HashMap<String, Int>(); val id = HashMap<String, Int>()
            for (l in lines) {
                val c = l.split('\t')
                when (c[0]) {
                    "w" -> { id[c[1]] = ws.size; ws += c[1]; us += c[2].toInt(); fs += c[3].split('|').filter { it.isNotEmpty() }.map { it.toCharArray() }.toTypedArray() }
                    "b" -> bi[key(id.getValue(c[1]), id.getValue(c[2]))] = c[3].toInt()
                    "h" -> hi[c[1]] = c[2].toInt()
                }
            }
            return DevaEnglish(ws.toTypedArray(), fs.toTypedArray(), us.toIntArray(), bi, hi, id["<s>"] ?: -1)
        }
    }
}
