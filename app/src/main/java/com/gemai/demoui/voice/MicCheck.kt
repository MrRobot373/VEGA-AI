package com.gemai.demoui.voice

import android.media.MediaRecorder

/**
 * The ways Android can record. They differ in what the unit's own chip does to the sound first: nothing, or taking noise and
 * echo out. Which one a head unit does best only that head unit can tell, so [MicCheck] tries them.
 */
enum class Mic(val source: Int, val title: String, val about: String) {
    VOICE(MediaRecorder.AudioSource.VOICE_RECOGNITION, "Voice", "Meant for assistants, usually untouched"),
    CALL(MediaRecorder.AudioSource.VOICE_COMMUNICATION, "Phone call", "With the unit's own noise and echo removal"),
    PLAIN(MediaRecorder.AudioSource.MIC, "Plain", "As the unit records everything"),
    CAMERA(MediaRecorder.AudioSource.CAMCORDER, "Video", "Meant for sound from further away"),
    RAW(MediaRecorder.AudioSource.UNPROCESSED, "Raw", "Straight from the microphone"),
}

/** Reading the same lines through each [Mic], and choosing. Pure, so that it can be tested without a microphone. */
object MicCheck {
    /** English and Hindi, made of words that noise likes to eat. */
    val LINES = listOf("Set the temperature to twenty two", "पीछे की खिड़की आधी खोलो", "Turn on the passenger seat heating")
    /** One line read once: how much of it was heard (0..1), and how far the voice stood above the noise (dB). */
    data class Trial(val mic: Mic, val heard: Double, val above: Double, val text: String = "")
    data class Score(val mic: Mic, val heard: Double, val above: Double, val lines: Int)

    fun scores(t: List<Trial>): List<Score> = Mic.entries.mapNotNull { m -> t.filter { it.mic == m }.takeIf { it.isNotEmpty() }?.let { l -> Score(m, l.map { it.heard }.average(), l.map { it.above }.average(), l.size) } }

    /**
     * The one to use. A few lines are a small test, so [now] stays unless another is clearly better: a tenth more of the words,
     * or as many with the voice 6 dB further above the noise.
     */
    fun best(t: List<Trial>, now: Mic): Mic {
        val s = scores(t); val own = s.firstOrNull { it.mic == now } ?: return s.maxByOrNull { it.heard }?.takeIf { it.heard >= .5 }?.mic ?: now
        val top = s.filter { it.mic != now }.maxByOrNull { it.heard + it.above.coerceIn(-10.0, 30.0) / 200 } ?: return now
        return if (top.heard >= own.heard + .1 || top.heard >= own.heard - .02 && top.above >= own.above + 6) top.mic else now
    }
}
