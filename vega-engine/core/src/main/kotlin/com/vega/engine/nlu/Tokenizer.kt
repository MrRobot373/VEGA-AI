package com.vega.engine.nlu

import java.text.Normalizer

/**
 * SentencePiece unigram encoder (the NLU's tokenizer), so the device needs no native SentencePiece library.
 * Reads `vocab.tsv` (piece, score, type) exported from `vega_nlu.model`. Parity-tested against Python's sentencepiece.
 */
class Tokenizer(pieces: List<Triple<String, Float, Int>>) {
    private val id = HashMap<String, Int>()
    private val score = FloatArray(pieces.size)
    private val maxLen: Int
    val unkId: Int
    val bosId: Int
    private val unkScore: Float

    init {
        var unk = 0; var bos = -1; var minScore = 0f; var ml = 1
        pieces.forEachIndexed { i, (p, s, type) ->
            score[i] = s
            when (type) {
                1, 4 -> { id[p] = i; ml = maxOf(ml, p.length); if (type == 1) minScore = minOf(minScore, s) }   // normal, user-defined
                2 -> unk = i
                3 -> if (p == "<s>") bos = i
            }
        }
        unkId = unk; bosId = bos; maxLen = ml; unkScore = minScore - 10f
    }

    fun encode(normalized: String): IntArray {
        if (normalized.isEmpty()) return IntArray(0)
        val text = "▁" + Normalizer.normalize(normalized, Normalizer.Form.NFKC).trim().split(' ').filter { it.isNotEmpty() }.joinToString("▁")
        val n = text.length
        val best = FloatArray(n + 1) { Float.NEGATIVE_INFINITY }; best[0] = 0f
        val from = IntArray(n + 1); val piece = IntArray(n + 1)
        for (i in 0 until n) {
            if (best[i] == Float.NEGATIVE_INFINITY) continue
            var matched = false
            for (len in 1..minOf(maxLen, n - i)) {
                val pid = id[text.substring(i, i + len)] ?: continue
                matched = true
                val s = best[i] + score[pid]
                if (s > best[i + len]) { best[i + len] = s; from[i + len] = i; piece[i + len] = pid }
            }
            if (!matched || id[text.substring(i, i + 1)] == null) {   // unknown character: a 1-char unk node
                val s = best[i] + unkScore
                if (s > best[i + 1]) { best[i + 1] = s; from[i + 1] = i; piece[i + 1] = unkId }
            }
        }
        val out = ArrayList<Int>(); var j = n
        while (j > 0) { out += piece[j]; j = from[j] }
        out.reverse()
        val merged = ArrayList<Int>(out.size)                      // consecutive unknowns become one <unk>
        for (t in out) if (!(t == unkId && merged.lastOrNull() == unkId)) merged += t
        return merged.toIntArray()
    }

    companion object {
        fun fromTsv(lines: Sequence<String>) = Tokenizer(lines.filter { it.isNotBlank() }.map {
            val p = it.split('\t'); Triple(p[0], p[1].toFloat(), p[2].toInt())
        }.toList())
    }
}
