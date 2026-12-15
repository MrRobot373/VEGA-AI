package com.vega.voicelab

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Push-to-talk recorder: 16 kHz mono. Stops on [stop], after [maxSec], or after 1 s of quiet once speech was heard. */
class Recorder(private val source: Int = MediaRecorder.AudioSource.VOICE_RECOGNITION) {
    @Volatile private var running = false
    @Volatile var level = 0f; private set
    @Volatile var usedSource = ""; private set

    @SuppressLint("MissingPermission")
    fun record(maxSec: Float = 8f, autoStop: Boolean = true, onChunk: ((FloatArray) -> Unit)? = null): FloatArray {
        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        var rec = AudioRecord(source, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 3200) * 2)
        if (rec.state != AudioRecord.STATE_INITIALIZED) {      // some head units only offer the plain microphone source
            rec.release()
            rec = AudioRecord(MediaRecorder.AudioSource.MIC, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 3200) * 2)
            usedSource = "MIC"
        } else usedSource = if (source == MediaRecorder.AudioSource.VOICE_RECOGNITION) "VOICE_RECOGNITION" else "MIC"
        val out = ArrayList<Short>(16000 * 8); val buf = ShortArray(1600)   // 100 ms
        var heardSpeech = false; var quiet = 0; var noise = 0.0; var blocks = 0
        running = true; rec.startRecording()
        try {
            while (running && out.size < maxSec * 16000) {
                val n = rec.read(buf, 0, buf.size); if (n <= 0) continue
                var e = 0.0; for (i in 0 until n) { out += buf[i]; e += buf[i] * buf[i].toDouble() }
                onChunk?.invoke(FloatArray(n) { buf[it] / 32768f })
                val rms = sqrt(e / n) / 32768.0; level = rms.toFloat(); blocks++
                if (blocks <= 3) { noise = maxOf(noise, rms); continue }         // first 300 ms: learn the background level
                val speech = rms > maxOf(0.012, noise * 2.5)
                if (speech) { heardSpeech = true; quiet = 0 } else if (heardSpeech) quiet++
                if (autoStop && heardSpeech && quiet >= 10) break
            }
        } finally { rec.stop(); rec.release(); running = false; level = 0f }
        return FloatArray(out.size) { out[it] / 32768f }
    }

    fun stop() { running = false }
}

object Wav {
    fun write(f: File, pcm: FloatArray) {
        f.parentFile?.mkdirs()
        val data = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (x in pcm) data.putShort((x.coerceIn(-1f, 1f) * 32767).toInt().toShort())
        RandomAccessFile(f, "rw").use { r ->
            r.setLength(0)
            val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()).putInt(36 + pcm.size * 2).put("WAVE".toByteArray()).put("fmt ".toByteArray())
                .putInt(16).putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
                .put("data".toByteArray()).putInt(pcm.size * 2)
            r.write(h.array()); r.write(data.array())
        }
    }

    /** Reads 16-bit mono 16 kHz WAV (the bench files). */
    fun read(bytes: ByteArray): FloatArray {
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var p = 12
        while (p + 8 <= bytes.size) {
            val id = String(bytes, p, 4); val len = b.getInt(p + 4)
            if (id == "data") { val n = minOf(len, bytes.size - p - 8) / 2; return FloatArray(n) { b.getShort(p + 8 + it * 2) / 32768f } }
            p += 8 + len
        }
        return FloatArray(0)
    }
}
