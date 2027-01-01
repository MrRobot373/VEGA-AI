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
    fun classify(n: Normalized): Guess = rank(n, 2).let { r -> Guess(r[0].first, r[0].second, r.getOrNull(1)?.first, r.getOrNull(1)?.second ?: 0.0) }

    /** The [k] most likely classes with their probabilities, best first. */
    fun rank(n: Normalized, k: Int): List<Pair<String, Double>> {
        synchronized(known) { known[n.raw] }?.let { if (it.size >= k) return it.take(k) }
        val e = probabilities(n); runs++
        val r = e.indices.sortedByDescending { e[it] }.take(maxOf(k, 8)).map { classes[it] to e[it] }
        synchronized(known) { known[n.raw] = r }
        return r.take(k)
    }
    /** One turn asks about the same sentence, and the parts it is made of, several times; working it out is the slow part. */
    private val known = object : LinkedHashMap<String, List<Pair<String, Double>>>(64, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, List<Pair<String, Double>>>) = size > 48 }
    /** How often the answer had to be worked out. */
    @Volatile internal var runs = 0; private set

    /**
     * The second opinion: a model that knows what words mean, not only which ones it has seen ([Encoder]). The two are
     * wrong about different sentences, so their answers are multiplied: together they are right more often, and sure far
     * more often, than either alone. Null while it isn't bundled or loaded; this model then decides by itself.
     */
    @Volatile var partner: Encoder? = null
        set(value) { field = value; synchronized(known) { known.clear() }; match = value?.let { e -> val at = e.classes.withIndex().associate { (i, c) -> c to i }; IntArray(classes.size) { at[classes[it]] ?: -1 } } }
    @Volatile private var match: IntArray? = null

    private fun probabilities(n: Normalized): DoubleArray {
        val e = alone(n)
        val p = partner ?: return e
        val at = match ?: return e
        val q = p.probabilities(n.raw)
        var sum = 0.0
        for (i in e.indices) { e[i] = sqrt((e[i] + 1e-6) * ((if (at[i] >= 0) q[at[i]] else 0f) + 1e-6)); sum += e[i] }
        for (i in e.indices) e[i] /= sum
        return e
    }

    private fun alone(n: Normalized): DoubleArray {
        val f = features(n).map { Math.floorMod(hash(it), dim) }.distinct()
        val s = bias.copyOf()
        if (f.isNotEmpty()) {
            val v = (scale / sqrt(f.size.toDouble())).toFloat()
            for (k in f) for (j in start[k] until start[k + 1]) s[cls[j].toInt()] += w[j] * v
        }
        val max = s.max()
        var sum = 0.0
        val e = DoubleArray(s.size) { exp((s[it] - max).toDouble()).also { x -> sum += x } }
        for (i in e.indices) e[i] /= sum
        return e
    }

    companion object {
        const val MANUAL = "_manual"
        const val CHATTER = "_chatter"
        const val OUT_OF_SCOPE = "_oos"
        /** An answer or correction that only makes sense in a running conversation ("the second one", "no, the left"). */
        const val CONTEXT = "_context"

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
            // The words as said, in one spelling for every script ([Roman]): whole words, their pairs, and letter groups.
            var prev = ""
            for (word in Loanwords.toLatin(n.light).first.split(' ')) {
                if (word.isEmpty() || word.any { it.isDigit() }) continue
                val r = Roman.canon(word)
                if (r.isEmpty()) continue
                out += "r:$r"
                if (prev.isNotEmpty()) out += "q:${prev}_$r"
                prev = r
                val g = "<$r>"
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
