package com.gemai.demoui.voice

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Tells the driver's voice from Gem's own while Gem is speaking, so that Gem can be interrupted.
 *
 * Android hands over the sound of Gem's sentence as it goes to the loudspeaker ([own]). From it and from what the
 * microphone hears ([hear]) this learns, band by band, how loud Gem arrives at the microphone and how late; whatever is
 * clearly more than that, over many bands and for a quarter of a second, is somebody else.
 *
 * Measured with real recordings of two readers in simulated cabins (engine noise 6 to 24 dB below the voice): a driver as
 * loud as Gem at the microphone was noticed 128 times in 160, after 0.28 s; twice as loud 152 in 160. In 36 minutes of
 * Gem talking it stopped twice for nothing. Of 169 sentences said over Gem 95 were then understood and done right; of
 * the same sentences without Gem talking, 111.
 */
class EchoGuard {
    private val lock = Any()
    // What Gem says, at 16 kHz, from the moment its sound starts.
    private var ref = FloatArray(RATE * 8); private var refN = 0; private val refBands = ArrayList<FloatArray>()
    // Where the microphone is, counted from the same moment.
    private val mic = FloatArray(W); private var have = 0; private var t = 0
    private val M = ArrayList<FloatArray>()
    /** How much of each of Gem's last [K] moments arrives in each band, and how late the first of them comes. Kept from sentence to sentence. */
    private var h: Array<FloatArray>? = null; private var delay = -1; private var known = 0
    private val noise = FloatArray(B); private val recent = FloatArray(8); private var run = 0
    @Volatile var started = false; private set
    /** Other sound the guard doesn't know about (music) is on: it takes more to be sure. */
    @Volatile var strict = false

    /** A new sentence of Gem's; what is known about the cabin stays. */
    fun reset() = synchronized(lock) { refN = 0; refBands.clear(); have = 0; t = 0; M.clear(); run = 0; recent.fill(0f); started = false; noise.fill(0f) }
    /** The volume changed: Gem sounds different from now on. */
    fun louder() = synchronized(lock) { known = min(known, WARM - 20) }

    /** The next piece of Gem's sentence, as the speech engine made it. */
    fun own(pcm: ShortArray, n: Int, rate: Int, channels: Int = 1) = synchronized(lock) {
        val step = rate.toDouble() / RATE; val frames = n / channels; val out = (frames / step).toInt()
        if (refN + out > ref.size) ref = ref.copyOf(max(ref.size * 2, refN + out + RATE)).also { if (it.size > RATE * 90) return@synchronized }
        for (i in 0 until out) { // the mean of what falls into one sample: enough of a filter to compare loudness
            val a = (i * step).toInt(); val b = max(a + 1, min(frames, ((i + 1) * step).toInt())); var s = 0f; for (j in a until min(b, frames)) s += pcm[j * channels]; ref[refN + i] = s / (b - a) / 32768f }
        refN += out
        while ((refBands.size * H) + W <= refN) refBands += bands(ref, refBands.size * H)
    }
    /** Gem's sound begins now. */
    fun begin() = synchronized(lock) { have = 0; t = 0; M.clear(); run = 0; recent.fill(0f); started = true }

    /** The microphone's next samples; true when somebody other than Gem speaks. */
    fun hear(x: FloatArray, n: Int = x.size): Boolean = synchronized(lock) {
        if (!started) return false
        var hit = false; var i = 0
        while (i < n) { val k = min(n - i, W - have); System.arraycopy(x, i, mic, have, k); have += k; i += k
            if (have == W) { if (frame(bands(mic, 0))) hit = true; System.arraycopy(mic, H, mic, 0, W - H); have = W - H } }
        hit
    }

    private fun past(u: Int, k: Int): FloatArray? = refBands.getOrNull(u - delay + 1 - k)
    private fun frame(m: FloatArray): Boolean {
        M += m; val u = t++
        if (delay < 0 || known < 150 && (u == 60 || u == 110)) {
            if (u < 60 || u % 10 != 0) return false
            val (c, d) = lag(); if (c < .45f) return false
            if (d != delay) { delay = d; h = Array(B) { FloatArray(K) { 1e-4f } }; known = 0; for (b in 0 until B) if (noise[b] == 0f) noise[b] = M.minOf { it[b] }; for (v in 10 until u) fit(M[v], v) }
        }
        val h = h ?: return false; var sum = 0f
        for (b in 0 until B) {
            noise[b] = if (noise[b] == 0f) max(m[b], 1e-7f) else min(noise[b] * 1.01f + 1e-9f, max(m[b], 1e-7f))
            var p = 0f; for (k in 0 until K) p += h[b][k] * (past(u, k)?.get(b) ?: 0f)
            val e = 10f * log10(m[b] / (p * 1.6f + noise[b] * 3f + 1e-7f)); sum += ((e - 2f) / 9f).coerceIn(0f, 1f)
        }
        recent[u % recent.size] = sum / B; val a = recent.sum() / min(recent.size, u + 1); val need = if (strict) .42f else NEED
        if (a < need * .8f) fit(m, u)
        run = if (known > WARM && a > need) run + 1 else 0
        return run == HOLD
    }
    private fun fit(m: FloatArray, u: Int) {
        val h = h ?: return; var all = 0f; for (k in 0 until K) past(u, k)?.let { all += it.sum() }; if (all < .05f) return
        for (b in 0 until B) {
            var p = 0f; var q = 1e-3f; for (k in 0 until K) { val x = past(u, k)?.get(b) ?: 0f; p += h[b][k] * x; q += x * x }
            val e = (m[b] - p - noise[b]).coerceIn(-p, 3 * p + if (known < 40) m[b] else 0f); val s = (if (known < 60) .30f else .06f) * e / q
            for (k in 0 until K) h[b][k] = max(0f, h[b][k] + s * (past(u, k)?.get(b) ?: 0f))
        }
        known++
    }
    /** How many moments later the microphone hears what Gem says, and how sure that is (as a correlation). */
    private fun lag(): Pair<Float, Int> {
        val a = FloatArray(M.size) { ln(M[it].average().toFloat() + 1e-2f) }; val b = FloatArray(refBands.size) { ln(refBands[it].average().toFloat() + 1e-2f) }; var best = -9f; var at = 0
        for (d in 0 until 30) {
            val n = min(a.size - d, b.size); if (n < 30) break
            var ma = 0f; var mb = 0f; for (i in 0 until n) { ma += a[d + i]; mb += b[i] }; ma /= n; mb /= n
            var ab = 0f; var aa = 1e-9f; var bb = 1e-9f; for (i in 0 until n) { val x = a[d + i] - ma; val y = b[i] - mb; ab += x * y; aa += x * x; bb += y * y }
            val c = ab / sqrt(aa * bb); if (c > best) { best = c; at = d }
        }
        return best to at
    }

    /** The last [n] samples the microphone gave ([x]), with Gem's part of them turned down as far as it is known. */
    fun without(x: FloatArray): FloatArray = synchronized(lock) {
        val h = h ?: return x; val out = FloatArray(x.size); val frames = (x.size - W) / H + 1; if (frames < 1) return x
        val first = t - frames; val re = FloatArray(W); val im = FloatArray(W)
        for (f in 0 until frames) {
            for (i in 0 until W) { re[i] = x[f * H + i] * WIN[i]; im[i] = 0f }
            fft(re, im, false)
            for (b in 0 until B) {
                var p = 0f; for (k in 0 until K) p += h[b][k] * (past(first + f, k)?.get(b) ?: 0f)
                var m = 1e-9f; for (j in EDGE[b][0] until EDGE[b][1]) m += re[j] * re[j] + im[j] * im[j]; m /= EDGE[b][1] - EDGE[b][0]
                val g = sqrt(max(.02f, 1f - 1.5f * p / m)); for (j in EDGE[b][0] until EDGE[b][1]) { re[j] *= g; im[j] *= g; re[W - j] *= g; im[W - j] *= g }
            }
            fft(re, im, true); for (i in 0 until W) out[f * H + i] += re[i]
        }
        // The very ends are covered by one window only: as they were.
        for (i in 0 until H) { out[i] = x[i] * (1f - WIN[i]) + out[i]; val j = (frames - 1) * H + W - 1 - i; out[j] = x[j] * (1f - WIN[i]) + out[j] }
        for (i in (frames - 1) * H + W until x.size) out[i] = x[i]
        out
    }

    internal companion object {
        const val RATE = 16000; const val W = 512; const val H = 256; const val B = 24; const val K = 9
        const val NEED = .32f; const val HOLD = 9; const val WARM = 80
        private val WIN = FloatArray(W) { (.5 - .5 * cos(2 * PI * it / W)).toFloat() }
        private val EDGE: Array<IntArray> = run {
            fun bin(f: Double) = (0 until W / 2).first { it * RATE.toDouble() / W >= f }
            val e = DoubleArray(B + 1) { 180.0 * (6200.0 / 180.0).pow(it / B.toDouble()) }
            Array(B) { val a = bin(e[it]); intArrayOf(a, max(a + 1, bin(e[it + 1]))) } }
        private val COS = FloatArray(W / 2) { cos(2 * PI * it / W).toFloat() }; private val SIN = FloatArray(W / 2) { sin(2 * PI * it / W).toFloat() }
        private fun bands(x: FloatArray, at: Int): FloatArray {
            val re = FloatArray(W) { x[at + it] * WIN[it] }; val im = FloatArray(W); fft(re, im, false)
            return FloatArray(B) { b -> var s = 0f; for (j in EDGE[b][0] until EDGE[b][1]) s += re[j] * re[j] + im[j] * im[j]; s / (EDGE[b][1] - EDGE[b][0]) }
        }
        fun fft(re: FloatArray, im: FloatArray, back: Boolean) {
            val n = re.size; var j = 0
            for (i in 1 until n) { var bit = n shr 1; while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }; j = j or bit; if (i < j) { val a = re[i]; re[i] = re[j]; re[j] = a; val b = im[i]; im[i] = im[j]; im[j] = b } }
            var len = 2
            while (len <= n) { val half = len / 2; val step = n / len
                for (i in 0 until n step len) for (k in 0 until half) { val c = COS[k * step]; val s = if (back) SIN[k * step] else -SIN[k * step]; val a = i + k; val b = a + half; val x = re[b] * c - im[b] * s; val y = re[b] * s + im[b] * c; re[b] = re[a] - x; im[b] = im[a] - y; re[a] += x; im[a] += y }
                len *= 2 }
            if (back) for (i in 0 until n) { re[i] /= n; im[i] /= n }
        }

        /** Words that only want Gem to be quiet. */
        private val HUSH = Regex("^(?:(?:hey |ok |okay )?(?:gem |jem |जेम )?)?(?:please )?(?:stop(?: it| talking| please| now)?|quiet|be quiet|shut up|enough|that'?s enough|wait|hold on|never ?mind|skip(?: it)?|cancel|bas(?: karo| kar| kar do| ho gaya)?|chup(?: karo| ho ja\\w*| raho)?|ruko|ruk ja\\w*|rehne do|thik hai bas|" +
            "बस(?: करो| कर दो)?|चुप(?: करो| हो जाओ| रहो)?|रुको|रुक जाओ|रहने दो)[.!]*$", RegexOption.IGNORE_CASE)
        fun wantsQuiet(said: String) = HUSH.matches(said.trim())
        /** Words that are Gem's own, heard back from the loudspeaker: most of them are in the sentence it was saying. */
        fun ownWords(said: String, sentence: String): Boolean {
            fun w(t: String) = t.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.length > 1 }
            val a = w(said); if (a.size < 3) return false; val b = w(sentence).toSet(); return a.count { it in b } >= a.size * .7
        }
        /** The rest of [text] from the sentence that was being said when Gem had come to letter [at]. */
        fun rest(text: String, at: Int): String { val i = at.coerceIn(0, text.length); val cut = Regex("[.!?।]\\s+").findAll(text).map { it.range.last + 1 }.lastOrNull { it <= i } ?: 0; return text.substring(cut).trim() }
    }
}
