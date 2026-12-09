package com.gemai.gemvoice.nlu

import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Gem's trained intent classifier: a sparse linear model over words, word pairs and letter groups of what was said.
 *
 * The rules and the command grammar know the exact ways of saying things; this model knows the long tail ("I can't see
 * out the back", "seat bahut garam ho rahi hai", "spare tyre kahan rakha hai"). It was trained on tens of thousands of
 * varied sentences in English, Hinglish and Hindi, and runs on the device in well under a millisecond with no network.
 * Besides the commands it knows three non-command classes: a question for the car manual ([MANUAL]), talk that isn't
 * meant for Gem ([CHATTER]) and requests no car can do ([OUT_OF_SCOPE]).
 *
 * File format (big-endian): "GIM2", class count, class names, feature dimension, weight scale, biases, weight count, then
 * the weights as compressed columns: per feature the number of non-zero classes (u16), then all class indexes (i16),
 * then all int8 weights.
 */
class IntentModel private constructor(
    val classes: List<String>,
    private val dim: Int,
    private val scale: Float,
    private val bias: FloatArray,
    private val start: IntArray,
    private val cls: ShortArray,
    private val w: ByteArray,
) {
    data class Guess(val label: String, val p: Double, val second: String?, val p2: Double)

    /** The most likely class for [n] and how sure the model is. */
    fun classify(n: Normalized): Guess {
        val f = features(n).map { Math.floorMod(hash(it), dim) }.distinct()
        val s = bias.copyOf()
        if (f.isNotEmpty()) {
            val v = (scale / sqrt(f.size.toDouble())).toFloat()
            for (k in f) for (j in start[k] until start[k + 1]) s[cls[j].toInt()] += w[j] * v
        }
        val max = s.max()
        var sum = 0.0
        val e = DoubleArray(s.size) { exp((s[it] - max).toDouble()).also { x -> sum += x } }
        var b = 0; var b2 = -1
        for (i in e.indices) if (e[i] > e[b]) b = i
        for (i in e.indices) if (i != b && (b2 < 0 || e[i] > e[b2])) b2 = i
        return Guess(classes[b], e[b] / sum, b2.takeIf { it >= 0 }?.let { classes[it] }, if (b2 >= 0) e[b2] / sum else 0.0)
    }

    companion object {
        const val MANUAL = "_manual"
        const val CHATTER = "_chatter"
        const val OUT_OF_SCOPE = "_oos"

        fun load(input: InputStream): IntentModel {
            val bytes = input.readBytes()
            val d = DataInputStream(bytes.inputStream())
            val magic = ByteArray(4).also { d.readFully(it) }
            require(String(magic) == "GIM2") { "not an intent model" }
            val n = d.readInt()
            val classes = List(n) { d.readUTF() }
            val dim = d.readInt()
            val scale = d.readFloat()
            val bias = FloatArray(n) { d.readFloat() }
            val nnz = d.readInt()
            // the three arrays are read in bulk: a weak head unit loads the model in a few tens of milliseconds
            val buf = java.nio.ByteBuffer.wrap(bytes, bytes.size - d.available(), d.available())
            val counts = ShortArray(dim).also { buf.asShortBuffer().get(it); buf.position(buf.position() + dim * 2) }
            val cls = ShortArray(nnz).also { buf.asShortBuffer().get(it); buf.position(buf.position() + nnz * 2) }
            val w = ByteArray(nnz).also { buf.get(it) }
            val start = IntArray(dim + 1)
            for (k in 0 until dim) start[k + 1] = start[k] + (counts[k].toInt() and 0xffff)
            return IntentModel(classes, dim, scale, bias, start, cls, w)
        }

        /**
         * What the model looks at: the canonical tokens and their pairs (so "AC band karo" and "turn off the AC" share
         * features), and letter groups of the words as said (so spelling variants and recogniser slips still match).
         */
        fun features(n: Normalized): List<String> {
            val out = ArrayList<String>(64)
            val t = n.tokens
            for (x in t) out += "w:$x"
            for (i in 0 until t.size - 1) out += "b:${t[i]}_${t[i + 1]}"
            if (t.isNotEmpty()) { out += "s:${t.first()}"; out += "e:${t.last()}" }
            val latin = Loanwords.toLatin(n.light).first
            for (word in latin.split(' ')) {
                if (word.isEmpty() || word.any { it.isDigit() }) continue
                val g = "<$word>"
                for (len in 3..4) for (i in 0..g.length - len) out += "c:" + g.substring(i, i + len)
            }
            return out
        }

        /** FNV-1a over the UTF-16 code units (the training script uses the same function). */
        fun hash(s: String): Int {
            var h = 0x811c9dc5.toInt()
            for (ch in s) { h = h xor ch.code; h *= 0x01000193 }
            return h
        }
    }
}
