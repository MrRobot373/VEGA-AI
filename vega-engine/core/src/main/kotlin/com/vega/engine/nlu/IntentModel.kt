package com.vega.engine.nlu

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * The NLU model in plain Kotlin: same maths as `IntentModel` in `vega-engine/nlu/train.py` (pre-norm transformer,
 * mean pooling, intent head). No native runtime needed, so it cannot clash with the speech engine's ONNX Runtime.
 * Weights: `vega_nlu.f32.bin` written by `nlu/export_kotlin.py`. Parity-tested against PyTorch (`NluModelTest`).
 */
class IntentModel(input: InputStream) {
    val vocab: Int; val dim: Int; val layers: Int; val heads: Int; val labels: Int; val maxLen: Int
    private val tok: FloatArray; private val pos: FloatArray
    private val blocks: List<Block>
    private val normW: FloatArray; private val normB: FloatArray; private val headW: FloatArray; private val headB: FloatArray

    private class Block(
        val ln1w: FloatArray, val ln1b: FloatArray, val qkvW: FloatArray, val qkvB: FloatArray, val projW: FloatArray, val projB: FloatArray,
        val ln2w: FloatArray, val ln2b: FloatArray, val ff1W: FloatArray, val ff1B: FloatArray, val ff2W: FloatArray, val ff2B: FloatArray,
    )

    init {
        val bytes = input.readBytes()
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(String(bytes, 0, 4) == "VNLU") { "not a Vega NLU weight file" }
        b.position(4)
        vocab = b.int; dim = b.int; layers = b.int; heads = b.int; labels = b.int; maxLen = b.int
        val f = b.asFloatBuffer()
        fun take(n: Int) = FloatArray(n).also { f.get(it) }
        val d = dim
        tok = take(vocab * d); pos = take(maxLen * d)
        blocks = List(layers) {
            Block(take(d), take(d), take(3 * d * d), take(3 * d), take(d * d), take(d), take(d), take(d),
                take(3 * d * d), take(3 * d), take(d * 3 * d), take(d))
        }
        normW = take(d); normB = take(d); headW = take(labels * d); headB = take(labels)
    }

    /** [ids]: token ids including the leading <s>, at most [maxLen]. Returns probabilities per label. */
    fun probabilities(ids: IntArray): FloatArray {
        val t = minOf(ids.size, maxLen); val d = dim
        val x = FloatArray(t * d)
        for (i in 0 until t) for (j in 0 until d) x[i * d + j] = tok[ids[i] * d + j] + pos[i * d + j]
        val h = FloatArray(t * d); val qkv = FloatArray(t * 3 * d); val y = FloatArray(t * d)
        val ff = FloatArray(t * 3 * d); val o = FloatArray(t * d)
        val hd = d / heads; val scale = 1f / sqrt(hd.toFloat()); val att = FloatArray(t)
        for (blk in blocks) {
            layerNorm(x, h, t, blk.ln1w, blk.ln1b)
            linear(h, t, d, blk.qkvW, blk.qkvB, 3 * d, qkv)
            // attention per head; qkv row layout: [q (heads*hd) | k | v]
            for (hh in 0 until heads) for (i in 0 until t) {
                var mx = Float.NEGATIVE_INFINITY
                for (j in 0 until t) {
                    var s = 0f
                    val qi = i * 3 * d + hh * hd; val kj = j * 3 * d + d + hh * hd
                    for (c in 0 until hd) s += qkv[qi + c] * qkv[kj + c]
                    s *= scale; att[j] = s; if (s > mx) mx = s
                }
                var sum = 0f
                for (j in 0 until t) { att[j] = exp(att[j] - mx); sum += att[j] }
                for (c in 0 until hd) {
                    var acc = 0f
                    for (j in 0 until t) acc += att[j] * qkv[j * 3 * d + 2 * d + hh * hd + c]
                    y[i * d + hh * hd + c] = acc / sum
                }
            }
            linear(y, t, d, blk.projW, blk.projB, d, o)
            for (k in x.indices) x[k] += o[k]
            layerNorm(x, h, t, blk.ln2w, blk.ln2b)
            linear(h, t, d, blk.ff1W, blk.ff1B, 3 * d, ff)
            for (k in ff.indices) ff[k] = gelu(ff[k])
            linear(ff, t, 3 * d, blk.ff2W, blk.ff2B, d, o)
            for (k in x.indices) x[k] += o[k]
        }
        layerNorm(x, h, t, normW, normB)
        val pooled = FloatArray(d)
        for (i in 0 until t) for (j in 0 until d) pooled[j] += h[i * d + j]
        for (j in 0 until d) pooled[j] /= t
        val logits = FloatArray(labels)
        linear(pooled, 1, d, headW, headB, labels, logits)
        val mx = logits.max(); var sum = 0f
        for (k in logits.indices) { logits[k] = exp(logits[k] - mx); sum += logits[k] }
        for (k in logits.indices) logits[k] /= sum
        return logits
    }

    /** out[r, o] = in[r, :] · W[o, :] + b[o]  (PyTorch Linear layout: W is [outDim, inDim]). */
    private fun linear(inp: FloatArray, rows: Int, inDim: Int, w: FloatArray, b: FloatArray, outDim: Int, out: FloatArray) {
        for (r in 0 until rows) {
            val ib = r * inDim
            for (oc in 0 until outDim) {
                var s = b[oc]; val wb = oc * inDim
                for (k in 0 until inDim) s += inp[ib + k] * w[wb + k]
                out[r * outDim + oc] = s
            }
        }
    }

    private fun layerNorm(inp: FloatArray, out: FloatArray, rows: Int, w: FloatArray, b: FloatArray) {
        val d = dim
        for (r in 0 until rows) {
            var mean = 0f; for (j in 0 until d) mean += inp[r * d + j]; mean /= d
            var v = 0f; for (j in 0 until d) { val z = inp[r * d + j] - mean; v += z * z }; v /= d
            val inv = 1f / sqrt(v + 1e-5f)
            for (j in 0 until d) out[r * d + j] = (inp[r * d + j] - mean) * inv * w[j] + b[j]
        }
    }

    private fun gelu(x: Float): Float = (0.5 * x * (1.0 + erf(x / 1.4142135623730951))).toFloat()

    /** erf with fractional error below 1.2e-7 (Numerical Recipes `erfcc`). */
    private fun erf(x: Double): Double {
        val z = kotlin.math.abs(x); val t = 1.0 / (1.0 + 0.5 * z)
        val erfc = t * exp(-z * z - 1.26551223 + t * (1.00002368 + t * (0.37409196 + t * (0.09678418 + t * (-0.18628806 +
            t * (0.27886807 + t * (-1.13520398 + t * (1.48851587 + t * (-0.82215223 + t * 0.17087277)))))))))
        return if (x >= 0) 1.0 - erfc else erfc - 1.0
    }
}
