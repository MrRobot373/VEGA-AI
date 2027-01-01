package com.gemai.ivi2.core

import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay

/** What Gem says when somebody gets in: the time of day, the occasion, and the name on the car. */
object Welcome {
    class Words(val top: String, val main: String, val en: String, val hi: String)
    fun time(t: LocalTime): Pair<String, String> = when (t.hour) { in 5..11 -> "Good morning" to "सुप्रभात"; in 12..16 -> "Good afternoon" to "नमस्कार"; else -> "Good evening" to "शुभ संध्या" }

    private val EVERY_YEAR = mapOf(MonthDay.of(1, 1) to ("Happy New Year" to "नया साल मुबारक हो"), MonthDay.of(1, 26) to ("Happy Republic Day" to "गणतंत्र दिवस की शुभकामनाएँ"), MonthDay.of(8, 15) to ("Happy Independence Day" to "स्वतंत्रता दिवस की शुभकामनाएँ"),
        MonthDay.of(12, 25) to ("Merry Christmas" to "क्रिसमस की शुभकामनाएँ"))
    /** Festivals that follow the moon, for the years ahead. */
    private val BY_THE_MOON = mapOf(LocalDate.of(2027, 3, 22) to ("Happy Holi" to "होली की शुभकामनाएँ"), LocalDate.of(2027, 10, 29) to ("Happy Diwali" to "दिवाली की शुभकामनाएँ"), LocalDate.of(2028, 3, 11) to ("Happy Holi" to "होली की शुभकामनाएँ"), LocalDate.of(2028, 10, 17) to ("Happy Diwali" to "दिवाली की शुभकामनाएँ"))
    fun occasion(d: LocalDate): Pair<String, String>? = BY_THE_MOON[d] ?: EVERY_YEAR[MonthDay.from(d)]

    /** [name]: who it is, when that is known. [low]: tank or battery ([ev]) is nearly empty. [first]: today's next appointment, worded. */
    fun words(brand: String, name: String?, day: LocalDate, t: LocalTime, low: Boolean = false, first: String? = null, ev: Boolean = false): Words {
        val (e, h) = occasion(day) ?: time(t); val b = brand.ifBlank { "Gem" }
        val more = if (low) (if (ev) " The battery is low." else " The fuel is low.") else if (first != null) " Next: $first." else ""
        val moreHi = if (low) (if (ev) " बैटरी कम है।" else " पेट्रोल कम है।") else ""
        return Words(e + (name?.let { ", $it" } ?: ""), "Welcome to $b", "$e${name?.let { ", $it" } ?: ""}. Welcome to $b.$more", "$h${name?.let { " $it" } ?: ""}। $b में आपका स्वागत है।$moreHi")
    }
}
