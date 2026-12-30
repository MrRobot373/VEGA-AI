package com.gemai.voicetest

import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Recordings: 16 kHz, 16 bit, one channel. */
object Sound {
    private const val RATE = 16000
    fun write(f: File, pcm: FloatArray) {
        val b = ByteBuffer.allocate(44 + pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + pcm.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(pcm.size * 2)
        for (x in pcm) b.putShort((x * 32768f).toInt().coerceIn(-32768, 32767).toShort())
        val t = File(f.path + ".part"); t.writeBytes(b.array()); if (!t.renameTo(f)) { f.delete(); t.renameTo(f) }
    }
    fun read(f: File): FloatArray { val s = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN).apply { position(44) }.asShortBuffer(); return FloatArray(s.remaining()) { s.get(it) / 32768f } }
    /** For sending: FLAC, which loses nothing and takes about half; the WAV itself where the unit can't make it. */
    fun packed(id: String, wav: File): Pair<String, ByteArray> = runCatching { "$id.flac" to flac(wav.readBytes().let { it.copyOfRange(44, it.size) }) }.getOrElse { "$id.wav" to wav.readBytes() }

    private fun flac(pcm: ByteArray): ByteArray {
        val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_FLAC, RATE, 1).apply { setInteger(MediaFormat.KEY_FLAC_COMPRESSION_LEVEL, 5); setInteger(MediaFormat.KEY_BIT_RATE, 0) }
        val c = MediaCodec.createByCodecName(MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.first { it.isEncoder && MediaFormat.MIMETYPE_AUDIO_FLAC in it.supportedTypes.map(String::lowercase) }.name)
        try {
            c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); c.start()
            val out = ByteArrayOutputStream(); val info = MediaCodec.BufferInfo(); var at = 0; var ended = false; var idle = 0
            while (true) {
                if (!ended) c.dequeueInputBuffer(10_000).takeIf { it >= 0 }?.let { i ->
                    val b = c.getInputBuffer(i)!!; val n = minOf(b.capacity() and 1.inv(), pcm.size - at); b.put(pcm, at, n)
                    ended = at + n >= pcm.size; c.queueInputBuffer(i, 0, n, at / 2 * 1_000_000L / RATE, if (ended) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0); at += n
                }
                val o = c.dequeueOutputBuffer(info, 10_000)
                if (o >= 0) { idle = 0
                    val b = ByteArray(info.size); c.getOutputBuffer(o)!!.apply { position(info.offset); get(b) }; out.write(b); c.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                } else if (o == MediaCodec.INFO_TRY_AGAIN_LATER && ++idle > 300) error("the encoder stopped")
            }
            val b = out.toByteArray(); check(b.size > 42 && String(b, 0, 4, Charsets.US_ASCII) == "fLaC")
            // The encoder leaves the length out, and some programs then refuse the file: 32 bits at the end of the first block.
            val n = pcm.size / 2; for (i in 0..3) b[22 + i] = (n shr (24 - 8 * i)).toByte()
            return b
        } finally { runCatching { c.stop() }; c.release() }
    }
}
