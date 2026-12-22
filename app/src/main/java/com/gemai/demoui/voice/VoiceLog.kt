package com.gemai.demoui.voice

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * What Gem heard, did and how long it took, so it can be improved from real drives.
 *
 * Off until someone switches it on in the presenter panel, and it never leaves the head unit by itself: the files sit in
 * the app's own folder (Android/data/…/files/voice) until they are copied off with tools/voice_log.py or cleared.
 * Each command is one line of voice.jsonl; commands heard by the offline ear also keep their sound (16 kHz WAV).
 */
class VoiceLog(context: Context) {
    private val prefs = context.getSharedPreferences("gem_voice", 0)
    private val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "voice")
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "gem-voice-log").apply { priority = Thread.MIN_PRIORITY } }

    var on: Boolean
        get() = prefs.getBoolean("log", false)
        set(v) { prefs.edit().putBoolean("log", v).apply() }

    /** Times go to the system log for everyone; the words and the sound are kept only while the log is [on]. */
    fun add(line: JSONObject, heard: String, alternatives: List<String>, reply: String, pcm: FloatArray?) {
        Log.i("GemPerf", line.toString())
        if (!on) return
        val at = System.currentTimeMillis()
        worker.execute {
            runCatching {
                dir.mkdirs()
                if (pcm != null) { File(dir, "$at.wav").writeBytes(wav(pcm)); line.put("sound", "$at.wav") }
                line.put("at", at).put("heard", heard).put("alternatives", JSONArray(alternatives)).put("reply", reply)
                File(dir, "voice.jsonl").appendText(line.toString() + "\n")
                trim()
            }.onFailure { Log.w("GemPerf", "voice log not written", it) }
        }
    }

    /** How much is kept, for the presenter panel. */
    fun summary(): String {
        val f = dir.listFiles().orEmpty()
        return "${f.count { it.extension == "wav" }} recordings, ${f.sumOf { it.length() } / 1_000_000} MB"
    }

    fun clear() = worker.execute { dir.listFiles()?.forEach { it.delete() } }

    /** Keeps the folder under 200 MB (about 1,500 commands) by dropping the oldest recordings. */
    private fun trim() {
        val sounds = dir.listFiles { f -> f.extension == "wav" }?.sortedBy { it.name } ?: return
        var total = sounds.sumOf { it.length() }
        for (f in sounds) { if (total <= LIMIT) return; total -= f.length(); f.delete() }
    }

    private fun wav(pcm: FloatArray): ByteArray {
        val b = java.nio.ByteBuffer.allocate(44 + pcm.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + pcm.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(16000).putInt(32000).putShort(2).putShort(16).put("data".toByteArray()).putInt(pcm.size * 2)
        for (x in pcm) b.putShort((x * 32767).toInt().coerceIn(-32768, 32767).toShort())
        return b.array()
    }

    private companion object { const val LIMIT = 200_000_000L }
}
