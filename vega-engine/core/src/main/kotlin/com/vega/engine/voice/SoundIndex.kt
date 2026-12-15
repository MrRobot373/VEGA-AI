package com.vega.engine.voice

import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Finds the known command sentences that *sound* closest to what the recogniser heard (idea 1).
 *
 * Text is folded to a rough phonetic key (long/short vowels, aspiration, nukta and halant merged), then compared by
 * TF-IDF over character 2- to 4-grams of each word. Same maths as `vega-engine/voice/decoder.py`; the parity test
 * checks both give the same neighbours.
 */
object PhoneticKey {
    private val FOLD = listOf(
        "़" to "", "ँ" to "ं", "ी" to "ि", "ू" to "ु", "ै" to "े", "ौ" to "ो", "ॉ" to "ो", "्" to "", "ई" to "इ", "ऊ" to "उ",
        "ऐ" to "ए", "औ" to "ओ", "ऑ" to "ओ", "ढ" to "ड", "ध" to "द", "ठ" to "ट", "थ" to "त", "भ" to "ब", "घ" to "ग",
        "ख" to "क", "छ" to "च", "झ" to "ज", "फ" to "प", "व" to "ब", "श" to "स", "ष" to "स", "ण" to "न", "ं" to "न",
    )
    private val NOT_DEVANAGARI = Regex("[^\\u0900-\\u097F ]")

    fun of(devanagari: String): String {
        var t = devanagari
        for ((a, b) in FOLD) t = t.replace(a, b)
        return t.replace(NOT_DEVANAGARI, " ").split(' ').filter { it.isNotEmpty() }.joinToString(" ")
    }

    fun grams(key: String, lo: Int = 2, hi: Int = 4): Map<String, Int> {
        val out = HashMap<String, Int>()
        for (word in key.split(' ')) {
            if (word.isEmpty()) continue
            val w = " $word "
            for (n in lo..hi) for (i in 0..w.length - n) out.merge(w.substring(i, i + n), 1, Int::plus)
        }
        return out
    }
}

class SoundIndex private constructor(
    val keys: List<String>,
    val actions: List<String>,
    private val weights: FloatArray,
    private val df: Map<String, Int>,
    private val postings: Map<String, Pair<IntArray, FloatArray>>,
) {
    val size get() = keys.size

    data class Hit(val key: String, val action: String, val similarity: Double, val weight: Float)

    fun search(devanagari: String, k: Int = 10, exclude: (String) -> Boolean = { false }): List<Hit> {
        val q = vector(PhoneticKey.grams(PhoneticKey.of(devanagari)))
        val acc = HashMap<Int, Double>()
        for ((g, x) in q) {
            val (ids, vals) = postings[g] ?: continue
            for (j in ids.indices) acc.merge(ids[j], x * vals[j], Double::plus)
        }
        val out = ArrayList<Hit>(k)
        for ((i, s) in acc.entries.sortedByDescending { it.value }) {
            if (exclude(keys[i])) continue
            out += Hit(keys[i], actions[i], s, weights[i])
            if (out.size == k) break
        }
        return out
    }

    private fun idf(g: String): Double = ln((1.0 + size) / (1.0 + (df[g] ?: 0))) + 1.0

    private fun vector(tf: Map<String, Int>): Map<String, Double> {
        val v = HashMap<String, Double>()
        for ((g, c) in tf) if (g in df) v[g] = (1 + ln(c.toDouble())) * idf(g)
        val norm = sqrt(v.values.sumOf { it * it }).takeIf { it > 0 } ?: 1.0
        for (g in v.keys) v[g] = v.getValue(g) / norm
        return v
    }

    companion object {
        /** [items]: (Devanagari text, action, weight). Duplicate (key, action) pairs keep the highest weight. */
        fun build(items: Iterable<Triple<String, String, Float>>): SoundIndex {
            val uniq = LinkedHashMap<Pair<String, String>, Float>()
            for ((text, action, w) in items) {
                val key = PhoneticKey.of(text)
                if (key.isEmpty()) continue
                val id = key to action
                uniq[id] = maxOf(uniq[id] ?: 0f, w)
            }
            val keys = uniq.keys.map { it.first }; val actions = uniq.keys.map { it.second }
            val weights = uniq.values.toFloatArray()
            val tfs = keys.map { PhoneticKey.grams(it) }
            val df = HashMap<String, Int>()
            for (tf in tfs) for (g in tf.keys) df.merge(g, 1, Int::plus)
            val proto = SoundIndex(keys, actions, weights, df, emptyMap())
            val ids = HashMap<String, MutableList<Int>>(); val vals = HashMap<String, MutableList<Float>>()
            tfs.forEachIndexed { i, tf ->
                for ((g, x) in proto.vector(tf)) {
                    ids.getOrPut(g) { ArrayList() }.add(i); vals.getOrPut(g) { ArrayList() }.add(x.toFloat())
                }
            }
            val post = ids.mapValues { (g, l) -> l.toIntArray() to vals.getValue(g).toFloatArray() }
            return SoundIndex(keys, actions, weights, df, post)
        }

        /** Reads the shipped pool: one `devanagari<TAB>action` per line. */
        fun fromTsv(lines: Sequence<String>): SoundIndex = build(
            lines.filter { '\t' in it && !it.startsWith("#") }.map { val (t, a) = it.split('\t', limit = 2); Triple(t, a.trim(), 1f) }.asIterable(),
        )
    }
}
