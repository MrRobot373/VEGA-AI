package com.gemai.demoui.voice

import android.content.Context
import android.os.SystemClock
import org.json.JSONArray
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.abs
import kotlin.math.sqrt

/** One TinyASR model (Apache 2.0, about 40 MB) on its own thread, kept on the fast cores. Throws where the library isn't there (32 bit). */
class Tiny(model: File, vad: File, private val lang: String) {
    private val thread = Executors.newSingleThreadExecutor { r -> Thread(r, "tiny-$lang").apply { isDaemon = true } }
    private var handle: Long = thread.submit(Callable { val big = pin(); open(model.path, vad.path, if (big in 1..2) 1 else 2) }).get()

    /** The words, and how long it took (ms). [hint]: words to expect, separated by full stops, and how strongly. */
    fun hear(pcm: FloatArray, hint: String = "", weight: Float = 0f): Future<Pair<String, Long>> = thread.submit(Callable {
        val t = SystemClock.elapsedRealtime()
        val x = FloatArray(pcm.size + 2 * HUSH).also { pcm.copyInto(it, HUSH) }
        val out = if (handle == 0L) ByteArray(0) else words(handle, x, lang, hint.toByteArray() + 0, weight)
        String(out, Charsets.UTF_8).lines().filter { it.isNotBlank() }.flatMap { l -> JSONArray(l).let { a -> List(a.length()) { a.getJSONObject(it).getString("text").trim() } } }.joinToString(" ") to SystemClock.elapsedRealtime() - t
    })
    fun release() { thread.submit { val h = handle; handle = 0; if (h != 0L) close(h) }; thread.shutdown() }

    companion object {
        init { System.loadLibrary("tinyjni") }
        private const val HUSH = 8000   // half a second of silence around the words
        @JvmStatic private external fun pin(): Int
        @JvmStatic private external fun open(model: String, vad: String, threads: Int): Long
        @JvmStatic private external fun words(handle: Long, pcm: FloatArray, lang: String, hint: ByteArray, weight: Float): ByteArray
        @JvmStatic private external fun close(handle: Long)

        /** The library reads its models from files: unpacks [asset] once, and again when an update brings another. */
        fun file(ctx: Context, asset: String): File {
            val f = File(File(ctx.noBackupFilesDir, "ear").apply { mkdirs() }, asset.substringAfterLast('/')); val size = ctx.assets.openFd(asset).use { it.length }
            if (f.length() != size) { val p = File(f.path + ".part"); ctx.assets.open(asset).use { i -> p.outputStream().use { i.copyTo(it) } }; check(p.length() == size && p.renameTo(f)) { "could not unpack $asset" } }
            return f
        }
    }
}

/** Sound as loud as the recognisers know it. The head unit's microphone is quiet: ordinary speech peaked at 7% of full scale. */
internal fun loud(pcm: FloatArray): FloatArray {
    val n = pcm.size / 400; if (n == 0) return pcm
    val e = FloatArray(n) { w -> var s = 0.0; for (i in w * 400 until (w + 1) * 400) s += pcm[i] * pcm[i]; sqrt(s / 400).toFloat() }.also { it.sort() }
    val g = minOf(.12f / maxOf(e[((n - 1) * .92f).toInt()], 1e-5f), .95f / maxOf(pcm.maxOf { abs(it) }, 1e-5f), 30f)
    return FloatArray(pcm.size) { pcm[it] * g }
}
