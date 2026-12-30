package com.gemai.voicetest

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gemai.demoui.voice.OfflineEar
import org.json.JSONObject
import java.io.File
import java.util.concurrent.LinkedBlockingDeque
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread

/** One judged recording. */
data class Row(val s: Sentence, val reader: Int, val place: Int, val seconds: Double, val now: Side, val tiny: Side, val json: JSONObject)
data class Side(val text: String, val verdict: Verdict, val ms: Long, val woke: Boolean?, val answer: String)

/** Who has read what, what was heard, and the files it is kept in: a recording and its result are saved as soon as they exist. */
class Session(private val ctx: Context) {
    companion object {
        /** The four parts everyone reads, with where the microphone is. */
        val PLACES = listOf("30 cm, quiet", "60 cm, quiet", "30 cm, noise", "60 cm, noise")
        const val QUIET_MS = 900
        /** Recordings in place of the microphone, for trying the app where there is none. */
        internal var feed: ((Sentence) -> OfflineEar.Take?)? = null
        private const val GIVE_UP_MS = 7000
        private const val PART_BYTES = 24L shl 20
        fun sentences(json: String): Map<Int, List<List<Sentence>>> = JSONObject(json).let { o -> o.keys().asSequence().associate { r ->
            r.toInt() to o.getJSONArray(r).let { b -> List(b.length()) { p -> b.getJSONArray(p).let { l -> List(l.length()) { i -> l.getJSONObject(i).run {
                Sentence(getString("id"), getString("lang"), getString("feature"), getString("car"), getString("text"), optBoolean("wake"), optBoolean("core")) } } } } }
        } }
    }
    private val dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "test").apply { mkdirs() }
    private val log = File(dir, "results.jsonl")
    val lists = sentences(ctx.assets.open("sentences.json").bufferedReader().readText())
    private val byId = lists.values.flatten().flatten().associateBy { it.id }

    private val checker = Checker { ctx.assets.open("vehicles/$it/manual.txt").bufferedReader().readText() }
    private val ears = Ears(ctx, checker)
    val level: Float get() = ears.ear.level

    /** Judged, by sentence id; the latest reading counts. */
    val rows = mutableStateMapOf<String, Row>()
    /** Recorded and saved, whether judged yet or not. */
    val recorded = mutableStateListOf<String>()
    var loading by mutableStateOf(true); private set
    var problem by mutableStateOf<String?>(null); private set
    var waiting by mutableIntStateOf(0); private set
    var last by mutableStateOf<Row?>(null); private set

    var reader by mutableIntStateOf(0)
    var place by mutableIntStateOf(0)
    /** The sentence on the screen; null when nothing is being read. */
    var current by mutableStateOf<Sentence?>(null); private set
    var missed by mutableStateOf(false); private set
    var saved by mutableStateOf<String?>(null)
    var saving by mutableStateOf(false); private set
    @Volatile private var reading = 0
    @Volatile private var jump: Sentence? = null
    private val skipped = HashSet<String>()

    private class Job(val s: Sentence, val take: OfflineEar.Take)
    private val jobs = LinkedBlockingDeque<Job>()

    init {
        if (log.exists()) log.forEachLine { l -> runCatching { row(JSONObject(l)) }.getOrNull()?.let { rows[it.s.id] = it } }
        for (id in byId.keys) if (wav(id).exists()) recorded += id
        thread(name = "judge") {
            problem = runCatching { ears.load() }.getOrElse { it.message ?: it.toString() }; loading = false
            if (problem != null) return@thread
            // Recorded, but the app was closed before they were judged.
            byId.values.filter { wav(it.id).exists() && it.id !in rows }.forEach { s -> runCatching { jobs.put(Job(s, OfflineEar.Take(Sound.read(wav(s.id)), null))) } }; waiting = jobs.size
            while (true) { val j = jobs.take(); runCatching { judge(j) }.onFailure { android.util.Log.e("VoiceTest", j.s.id, it) }; waiting = jobs.size }
        }
    }
    private fun wav(id: String) = File(dir, "$id.wav")
    fun done(r: Int, p: Int) = lists[r]?.getOrNull(p)?.count { it.id in recorded } ?: 0

    private fun judge(j: Job) {
        val a = ears.now(j.take, j.s.wake); val b = ears.tiny(j.take, j.s.wake)
        val (va, sa) = checker.check(j.s, a.hearing); val (vb, sb) = checker.check(j.s, b.hearing)
        val o = JSONObject().put("id", j.s.id).put("reader", j.s.id[1].digitToInt()).put("place", j.s.id[2] - 'A').put("lang", j.s.lang).put("feature", j.s.feature).put("wake", j.s.wake).put("said", j.s.text).put("seconds", j.take.pcm.size / 16000.0)
            .put("missedFirst", misses.remove(j.s.id) ?: 0).put("at", System.currentTimeMillis())
        for ((k, x, v) in listOf(Triple("now", a, va to sa), Triple("tiny", b, vb to sb))) o.put(k, JSONObject().put("text", x.hearing.text).put("verdict", v.first.name).put("answer", v.second).put("ms", x.ms).put("alone", x.hearing.alone)
            .put("alike", Checker.alike(j.s.command, x.hearing.text)).apply { x.woke?.let { put("woke", it) }; x.parts.forEach { (n, t) -> put(n, t) } })
        log.appendText(o.toString() + "\n"); val r = row(o)!!; rows[j.s.id] = r; last = r
    }
    private fun row(o: JSONObject): Row? {
        val s = byId[o.getString("id")]?.takeIf { it.text == o.getString("said") } ?: return null
        fun side(k: String) = o.getJSONObject(k).run { Side(getString("text"), Verdict.valueOf(getString("verdict")), getLong("ms"), if (has("woke")) getBoolean("woke") else null, optString("answer")) }
        return Row(s, o.getInt("reader"), o.getInt("place"), o.getDouble("seconds"), side("now"), side("tiny"), o)
    }
    private val misses = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** Shows one sentence after the other and records it, until [stop] or the part is finished. */
    fun start() {
        val list = lists[reader]?.get(place) ?: return; val me = ++reading; missed = false; last = null; skipped.clear()
        fun next() = jump?.also { jump = null } ?: list.firstOrNull { it.id !in recorded && it.id !in skipped }
        current = next() ?: return
        thread(name = "read") {
            while (reading == me) {
                val s = current ?: break
                val t = feed?.invoke(s) ?: ears.ear.take(QUIET_MS, GIVE_UP_MS)
                if (reading != me) break
                if (jump != null || s.id in skipped) { current = next(); missed = false; continue }
                if (t == null) { missed = true; misses.merge(s.id, 1, Int::plus); Thread.sleep(150); continue }
                missed = false; Sound.write(wav(s.id), t.pcm); if (s.id !in recorded) recorded += s.id
                previous = s; jobs.put(Job(s, t)); waiting = jobs.size
                current = next()
                Thread.sleep(250)
            }
            if (reading == me) current = null
        }
    }
    var previous by mutableStateOf<Sentence?>(null); private set
    fun skip() { current?.let { skipped += it.id }; ears.ear.stop() }
    /** The one before again: misread, or somebody talked over it. */
    fun again() { jump = previous ?: return; ears.ear.stop() }
    fun stop() { reading++; current = null; ears.ear.stop() }
    /** Reads this part from the beginning again; its recordings are replaced one by one. */
    fun clear(r: Int, p: Int) { val ids = lists[r]!![p].map { it.id }; ids.forEach { wav(it).delete(); rows.remove(it) }; recorded.removeAll(ids.toSet()); log.writeText(rows.values.joinToString("") { it.json.toString() + "\n" }) }

    /** Everything as files in Download/GemVoiceTest: one table for Excel, and the recordings in zips small enough to send. */
    fun export() {
        if (saving) return
        saving = true; saved = null
        thread(name = "save") {
            saved = runCatching {
                val all = rows.values.sortedBy { it.s.id }; val stamp = java.text.SimpleDateFormat("MMdd-HHmm", java.util.Locale.US).format(java.util.Date()); var files = 1
                put("results-$stamp.csv", "text/csv") { o -> o.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())); o.write(table(all).toByteArray()) }
                for (r in lists.keys) {
                    val ids = lists[r]!!.flatten().map { it.id }.filter { wav(it).exists() }; if (ids.isEmpty()) continue
                    val it = ids.iterator(); var part = 1
                    while (it.hasNext()) { files++
                        put("recordings-$stamp-reader$r-part${part++}.zip", "application/zip") { o -> ZipOutputStream(o).use { z ->
                            var size = 0L
                            z.setMethod(ZipOutputStream.DEFLATED); z.putNextEntry(ZipEntry("results.jsonl")); z.write(all.filter { x -> x.reader == r }.joinToString("") { x -> x.json.toString() + "\n" }.toByteArray()); z.closeEntry()
                            while (it.hasNext() && size < PART_BYTES - (1 shl 20)) {
                                val id = it.next(); val (name, b) = Sound.packed(id, wav(id)); size += b.size
                                z.putNextEntry(ZipEntry(name).apply { method = ZipEntry.STORED; this.size = b.size.toLong(); compressedSize = this.size; crc = CRC32().run { update(b); value } }); z.write(b); z.closeEntry()
                            }
                        } }
                    }
                }
                "Saved $files files in Download/GemVoiceTest"
            }.getOrElse { "Could not save: ${it.message}" }
            saving = false
        }
    }
    private fun put(name: String, type: String, write: (java.io.OutputStream) -> Unit) {
        val v = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, type); put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/GemVoiceTest"); put(MediaStore.Downloads.IS_PENDING, 1) }
        val u = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: error("no Download folder")
        ctx.contentResolver.openOutputStream(u)!!.use(write)
        ctx.contentResolver.update(u, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
    }
    private fun table(all: List<Row>): String {
        fun q(x: Any?) = "\"" + x.toString().replace("\"", "\"\"") + "\""
        val head = listOf("Id", "Reader", "Situation", "Language", "Feature", "Sentence", "Hey Gem said", "Seconds spoken", "Not heard at first", "Gem now: heard", "Gem now: result", "Gem now: answer", "Gem now: ms", "Gem now: woke up",
            "TinyASR: heard", "TinyASR: result", "TinyASR: answer", "TinyASR: ms", "TinyASR: woke up", "TinyASR Hindi alone", "TinyASR Hindi ms", "TinyASR English alone", "TinyASR English ms", "Shruti alone", "Unit")
        return (listOf(head) + all.map { r -> val t = r.json.getJSONObject("tiny"); listOf(r.s.id, r.reader, PLACES[r.place], r.s.lang, r.s.feature, r.s.text, if (r.s.wake) "yes" else "", "%.1f".format(java.util.Locale.US, r.seconds), r.json.optInt("missedFirst"),
            r.now.text, word(r.now.verdict), r.now.answer, r.now.ms, yes(r.now.woke), r.tiny.text, word(r.tiny.verdict), r.tiny.answer, r.tiny.ms, yes(r.tiny.woke), t.optString("hi"), t.optString("hiMs"), t.optString("en"), t.optString("enMs"), t.optString("shruti"), Build.MODEL) })
            .joinToString("\r\n") { l -> l.joinToString(",") { q(it) } } + "\r\n"
    }
    private fun yes(b: Boolean?) = when (b) { null -> ""; true -> "yes"; else -> "no" }
}

fun word(v: Verdict) = when (v) { Verdict.RIGHT -> "right"; Verdict.ASKED -> "asked back"; Verdict.WRONG -> "wrong action"; Verdict.MISSED -> "not understood" }
