package com.gemai.gemvoice.nlu

/** "1 minute 30 second", "one minute thirty", "1:30", "डेढ़ मिनट": a length of time, in seconds. */
internal object Moments {
    private val CLOCK = Regex("(?<!\\d)(\\d{1,2}):(\\d{2})(?!\\d)")
    private val PARTS = listOf(
        Regex("\\b(?:dedh|ded|dhedh) (?:minute|min|minat)|डेढ़? मिनट") to 90.0, Regex("\\b(?:dha+i|dhayi) (?:minute|min|minat)|(?:ढाई|ढाइ) मिनट") to 150.0,
        Regex("\\b(?:aadh[ae]|half an?|half) (?:minute|min|minat)|आध[ाे] मिनट") to 30.0)

    fun seconds(said: String): Double? {
        val f = Text.fold(said).lowercase()
        CLOCK.find(f)?.let { return it.groupValues[1].toInt() * 60.0 + it.groupValues[2].toInt() }
        PARTS.firstOrNull { it.first.containsMatchIn(f) }?.let { return it.second }
        var total = 0.0; var found = false; var minutes = false
        for (q in Normalizer.normalize(said).quantities) when (q.unit) {
            "minute" -> { total += q.value * 60; found = true; minutes = true }
            "second" -> { total += q.value; found = true; minutes = false }
            // "One minute thirty": the seconds go without saying.
            else -> if (minutes && q.value < 60) { total += q.value; minutes = false }
        }
        return total.takeIf { found }
    }
}
