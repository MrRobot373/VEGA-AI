package com.gemai.voicetest

import android.content.Context
import android.os.SystemClock
import com.gemai.demoui.voice.OfflineEar
import com.gemai.gemvoice.Wake
import com.gemai.gemvoice.nlu.AsrRepair
import com.gemai.gemvoice.nlu.DevaEnglish
import org.json.JSONArray
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** One TinyASR model on its own thread, kept on the fast cores. */
class Tiny(model: File, vad: File, private val lang: String) {
    private val thread = Executors.newSingleThreadExecutor { r -> Thread(r, "tiny-$lang") }
    private val handle: Long = thread.submit(Callable { val big = pin(); open(model.path, vad.path, if (big in 1..2) 1 else 2) }).get()
    /** The words, and how long it took (ms). */
    fun hear(pcm: FloatArray) = thread.submit(Callable {
        val t = SystemClock.elapsedRealtime()
        val x = FloatArray(pcm.size + 2 * HUSH).also { pcm.copyInto(it, HUSH) }
        val text = String(words(handle, x, lang), Charsets.UTF_8).lines().filter { it.isNotBlank() }.flatMap { l -> JSONArray(l).let { a -> List(a.length()) { a.getJSONObject(it).getString("text").trim() } } }.joinToString(" ")
        text to SystemClock.elapsedRealtime() - t
    })!!
    companion object {
        init { System.loadLibrary("tinyjni") }
        private const val HUSH = 8000   // half a second of silence around the words
        @JvmStatic private external fun pin(): Int
        @JvmStatic private external fun open(model: String, vad: String, threads: Int): Long
        @JvmStatic private external fun words(handle: Long, pcm: FloatArray, lang: String): ByteArray
    }
}

/** What one setup made of a recording; [woke]: whether it heard "Hey Gem" (null when that wasn't said). */
data class Result(val hearing: Hearing, val ms: Long, val woke: Boolean?, val parts: Map<String, String>)

/** Both setups: Gem's listening as it ships, and TinyASR (Hindi and English) with Shruti. */
class Ears(private val ctx: Context, private val checker: Checker) {
    val ear = OfflineEar(ctx)
    private lateinit var hi: Tiny; private lateinit var en: Tiny
    private val judge = object : OfflineEar.Judge {
        override fun understood(text: String) = checker.scale.confident(text)
        override fun sense(text: String) = checker.scale.sense(text)
        override fun pick(heard: List<String>) = checker.scale.pick(heard)
        override fun weigh(ears: List<List<String>>, steady: Set<Int>) = checker.scale.weigh(ears, steady)
        override fun tooShortToBeSure(text: String) = checker.scale.tooShortToBeSure(text)
    }

    /** Blocking. Null when everything is ready, otherwise what went wrong. */
    fun load(): String? {
        val done = java.util.concurrent.LinkedBlockingQueue<Boolean>(); ear.load { done.put(it) }
        if (!done.take()) return ear.failed ?: "Gem's listening did not load"
        return runCatching {
            val d = File(ctx.filesDir, "tiny").apply { mkdirs() }
            // The library reads its models from files.
            fun file(n: String) = File(d, n).also { f -> val size = ctx.assets.openFd2(n); if (f.length() != size) { val p = File(d, "$n.part"); ctx.assets.open("tiny/$n").use { i -> p.outputStream().use { i.copyTo(it) } }; p.renameTo(f) } }
            val vad = file("silero_vad.onnx"); hi = Tiny(file("hi-mr-ur.tzf"), vad, "hi"); en = Tiny(file("en-ru-uk.tzf"), vad, "en")
            hi.hear(FloatArray(16000)).get(); en.hear(FloatArray(16000)).get()
        }.exceptionOrNull()?.let { "TinyASR did not load: ${it.message}" }
    }
    /** The length of a packed asset (compressed ones have no file descriptor). */
    private fun android.content.res.AssetManager.openFd2(n: String): Long = open("tiny/$n").use { i -> val b = ByteArray(1 shl 16); var t = 0L; while (true) { val k = i.read(b); if (k < 0) break; t += k }; t }

    fun now(t: OfflineEar.Take, wake: Boolean): Result {
        val at = SystemClock.elapsedRealtime(); val h = ear.read(t.pcm, t.clean, judge, wake)
        return Result(Hearing(h?.text.orEmpty(), h?.alternatives.orEmpty(), h?.alone == true), SystemClock.elapsedRealtime() - at, if (wake) h != null else null, mapOf("ear" to h?.ear.orEmpty(), "all" to h?.alternatives.orEmpty().joinToString(" / ")))
    }

    fun tiny(t: OfflineEar.Take, wake: Boolean): Result {
        val at = SystemClock.elapsedRealtime(); val a = hi.hear(t.pcm); val b = en.hear(t.pcm); val shruti = ear.shruti(t.pcm)
        val (h, hms) = a.get(); val (e, ems) = b.get()
        val woke = if (wake) Wake.after(h) != null || Wake.after(e) != null else null
        fun strip(x: String) = if (wake) Wake.command(x) else x
        val ears = listOf(h, shruti, e).map { readings(strip(it)) }
        val c = checker.scale.weigh(ears)
        return Result(Hearing(ears.getOrNull(c.ear)?.getOrNull(c.reading).orEmpty(), ears.flatten(), c.alone), SystemClock.elapsedRealtime() - at, woke,
            mapOf("hi" to h, "en" to e, "shruti" to shruti, "hiMs" to "$hms", "enMs" to "$ems"))
    }
    /** As Gem does it: the English behind words written in Hindi letters, and the words as they stand. */
    private fun readings(t: String): List<String> = listOf(DevaEnglish.bundled?.english(AsrRepair.fix(t)).orEmpty(), t).filter { it.isNotBlank() }
}
