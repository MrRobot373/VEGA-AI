package com.gemai.gemvoice.nlu

import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Gem's language model for commands: a small multilingual text encoder that already knew English, Hindi and Hinglish
 * before it was taught Gem's commands, so it can place wording nobody wrote down ("it's a bit nippy in here", "dikki
 * laga do"). [IntentModel] knows the words it was trained on; this one knows what words mean. [Nlu] uses both.
 *
 * Plain Kotlin, no native library: the loops are written so that both Android's compiler and the JVM turn them into
 * vector instructions. Trained by qa/train_encoder.py, which also writes the file format read here (big-endian):
 * "GEN1", layers, width, heads, inner width, pieces, positions, classes; class names; pieces with their scores; then the
 * weights. Matrices are one byte per weight with one scale per row, vectors are floats.
 */
class Encoder private constructor(
    val classes: List<String>,
    private val h: Int,
    private val heads: Int,
    private val ffn: Int,
    private val positions: Int,
    private val pieces: HashMap<String, Int>,
    private val score: FloatArray,
    private val longest: Int,
    private val words: ByteArray,
    private val wordScale: FloatArray,
    private val place: Array<FloatArray>,
    private val firstNorm: Norm,
    private val layers: Array<Layer>,
    private val head: Dense,
) {
    /** One row per input, so a product adds rows: the form that vectorises without reordering sums. */
    private class Dense(val w: Array<FloatArray>, val b: FloatArray)
    private class Norm(val g: FloatArray, val b: FloatArray)
    private class Layer(val q: Dense, val k: Dense, val v: Dense, val o: Dense, val n1: Norm, val up: Dense, val down: Dense, val n2: Norm)

    private val cache = object : LinkedHashMap<String, FloatArray>(64, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, FloatArray>) = size > 48
    }

    /** The probability of every class for what was said. */
    fun probabilities(text: String): FloatArray {
        val t = clean(text)
        synchronized(cache) { cache[t]?.let { return it } }
        val p = run(ids(t))
        synchronized(cache) { cache[t] = p }
        return p
    }

    // ------------------------------------------------------------------ words to pieces
    private val memo = HashMap<String, IntArray>()
    private fun ids(clean: String): IntArray {
        val out = ArrayList<Int>()
        out += score.size                      // start
        for (w in clean.split(' ')) if (w.isNotEmpty()) for (i in synchronized(memo) { if (memo.size > 4000) memo.clear(); memo.getOrPut(w) { split(w) } }) out += i
        while (out.size > positions - 1) out.removeAt(out.size - 1)
        out += score.size + 1                  // end
        return out.toIntArray()
    }

    /** The best-scoring way to write a word with the known pieces. */
    private fun split(word: String): IntArray {
        val x = "\u2581$word"; val n = x.length
        val best = FloatArray(n + 1) { -1e18f }; best[0] = 0f
        val from = IntArray(n + 1); val piece = IntArray(n + 1) { -1 }
        for (i in 0 until n) {
            if (best[i] <= -1e17f) continue
            for (j in i + 1..minOf(n, i + longest)) {
                val k = pieces[x.substring(i, j)] ?: continue
                val s = best[i] + score[k]
                if (s > best[j]) { best[j] = s; from[j] = i; piece[j] = k }
            }
            if (best[i] - 100f > best[i + 1]) { best[i + 1] = best[i] - 100f; from[i + 1] = i; piece[i + 1] = -1 }
        }
        val out = ArrayList<Int>(); var j = n
        while (j > 0) { if (piece[j] >= 0) out += piece[j]; j = from[j] }
        return out.asReversed().toIntArray()
    }

    // ------------------------------------------------------------------ the network
    private fun run(ids: IntArray): FloatArray {
        val n = ids.size
        fun rows(width: Int) = Array(n) { FloatArray(width) }
        val x = Array(n) { t -> val r = ids[t] * h; val s = wordScale[ids[t]]; FloatArray(h) { words[r + it] * s + place[t][it] } }
        for (row in x) norm(row, firstNorm)
        val q = rows(h); val k = rows(h); val v = rows(h); val y = rows(h); val wide = rows(ffn)
        val d = h / heads; val by = (1 / sqrt(d.toDouble())).toFloat(); val a = FloatArray(n)
        for (l in layers) {
            times(l.q, x, q); times(l.k, x, k); times(l.v, x, v)
            val mix = rows(h)
            for (e in 0 until heads) for (t in 0 until n) {
                var top = -1e30f; val mine = q[t]
                for (u in 0 until n) { a[u] = dot(mine, k[u], e * d, d) * by; if (a[u] > top) top = a[u] }
                var sum = 0f
                for (u in 0 until n) { a[u] = exp(a[u] - top); sum += a[u] }
                for (u in 0 until n) add(mix[t], v[u], e * d, d, a[u] / sum)
            }
            times(l.o, mix, y)
            for (t in 0 until n) { add(x[t], y[t], 0, h, 1f); norm(x[t], l.n1) }
            times(l.up, x, wide)
            for (row in wide) for (i in row.indices) row[i] = gelu(row[i])
            times(l.down, wide, y)
            for (t in 0 until n) { add(x[t], y[t], 0, h, 1f); norm(x[t], l.n2) }
        }
        val mean = FloatArray(h)
        for (row in x) add(mean, row, 0, h, 1f / n)
        val z = FloatArray(classes.size); times(head, arrayOf(mean), arrayOf(z))
        val top = z.max(); var sum = 0f
        for (i in z.indices) { z[i] = exp(z[i] - top); sum += z[i] }
        for (i in z.indices) z[i] /= sum
        return z
    }

    /** All tokens share each group of rows while it is in the cache: the weights are read from memory once per sentence. */
    private fun times(m: Dense, x: Array<FloatArray>, y: Array<FloatArray>) {
        for (row in y) System.arraycopy(m.b, 0, row, 0, row.size)
        val w = m.w; var i = 0
        while (i + 3 < w.size) {
            for (t in x.indices) { val r = x[t]; add4(y[t], w[i], w[i + 1], w[i + 2], w[i + 3], r[i], r[i + 1], r[i + 2], r[i + 3]) }
            i += 4
        }
        while (i < w.size) { for (t in x.indices) add(y[t], w[i], 0, y[t].size, x[t][i]); i++ }
    }
    private fun add4(y: FloatArray, w0: FloatArray, w1: FloatArray, w2: FloatArray, w3: FloatArray, a: Float, b: Float, c: Float, d: Float) {
        for (j in 0 until y.size) y[j] += a * w0[j] + b * w1[j] + c * w2[j] + d * w3[j]
    }
    private fun add(y: FloatArray, w: FloatArray, from: Int, n: Int, a: Float) { for (j in from until from + n) y[j] += a * w[j] }
    private fun dot(p: FloatArray, q: FloatArray, from: Int, n: Int): Float { var s = 0f; for (j in from until from + n) s += p[j] * q[j]; return s }
    private fun norm(x: FloatArray, m: Norm) {
        var s = 0f; var q = 0f
        for (e in x) s += e
        s /= x.size
        for (e in x) q += (e - s) * (e - s)
        val r = (1 / sqrt(q / x.size + 1e-12)).toFloat(); val g = m.g; val b = m.b
        for (j in 0 until x.size) x[j] = (x[j] - s) * r * g[j] + b[j]
    }

    companion object {
        private const val STEP = 256f
        /** GELU from a table: exact to about six digits, and much cheaper than computing it. */
        private val GELU = FloatArray(16 * 256 + 2) { i -> val x = i / 256.0 - 8; (x * phi(x)).toFloat() }
        private fun phi(x: Double): Double {
            val t = 1 / (1 + 0.3275911 * kotlin.math.abs(x) / sqrt(2.0))
            val e = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-x * x / 2)
            return if (x >= 0) 0.5 * (1 + e) else 0.5 * (1 - e)
        }
        private fun gelu(x: Float): Float {
            if (x >= 8f) return x
            if (x <= -8f) return 0f
            val p = (x + 8f) * STEP; val i = p.toInt(); val f = p - i
            return GELU[i] + (GELU[i + 1] - GELU[i]) * f
        }

        /** What the model reads: small letters, digits and Hindi letters, nothing else (as in qa/train_encoder.py). */
        fun clean(text: String): String {
            val b = StringBuilder(); var gap = false
            for (c0 in text.lowercase()) {
                val c = if (c0 == '\u2019' || c0 == '\u2018') '\'' else c0
                if (c in 'a'..'z' || c in '0'..'9' || c == '\'' || c in '\u0900'..'\u0963' || c in '\u0966'..'\u097f') { if (gap && b.isNotEmpty()) b.append(' '); gap = false; b.append(c) } else gap = true
            }
            return b.toString()
        }

        fun load(input: InputStream): Encoder = DataInputStream(input.buffered(1 shl 16)).use { d ->
            require(String(ByteArray(4).also(d::readFully)) == "GEN1") { "not an encoder file" }
            val n = d.readInt(); val h = d.readInt(); val heads = d.readInt(); val ffn = d.readInt(); val vocab = d.readInt(); val pos = d.readInt(); val k = d.readInt()
            val classes = List(k) { d.readUTF() }
            val pieces = HashMap<String, Int>(vocab * 2); var longest = 1
            val score = FloatArray(vocab) { i -> val p = d.readUTF(); pieces[p] = i; longest = maxOf(longest, p.length); d.readFloat() }
            fun floats(c: Int): FloatArray { val b = ByteArray(c * 4); d.readFully(b); val f = java.nio.ByteBuffer.wrap(b).asFloatBuffer(); return FloatArray(c).also { f.get(it) } }
            fun matrix(rows: Int, cols: Int): Array<FloatArray> {
                val s = floats(rows); val b = ByteArray(rows * cols); d.readFully(b)
                return Array(rows) { r -> FloatArray(cols) { b[r * cols + it] * s[r] } }
            }
            fun dense(i: Int, o: Int) = Dense(matrix(i, o), floats(o))
            fun norm() = Norm(floats(h), floats(h))
            val wordScale = floats(vocab + 2); val words = ByteArray((vocab + 2) * h).also(d::readFully)
            val place = matrix(pos, h); val first = norm()
            val layers = Array(n) { Layer(dense(h, h), dense(h, h), dense(h, h), dense(h, h), norm(), dense(h, ffn), dense(ffn, h), norm()) }
            Encoder(classes, h, heads, ffn, pos, pieces, score, longest, words, wordScale, place, first, layers, dense(h, k))
        }
    }
}
