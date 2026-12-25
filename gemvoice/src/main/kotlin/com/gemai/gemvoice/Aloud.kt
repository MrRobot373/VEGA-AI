package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Lang
import java.time.LocalDateTime

/** How Gem's words are spoken: units and signs as people say them, and times and places in Hindi inside a Hindi sentence. */
object Aloud {
    private val EN = listOf(" | " to ": ", "km/h" to "kilometres per hour", " kWh" to " kilowatt hours", " kW" to " kilowatts", " Nm" to " newton metres", " mm" to " millimetres", "°C" to " degrees", "A/C" to "AC", " × " to " by ")
    private val HI = listOf(" | " to ": ", "km/h" to "किलोमीटर प्रति घंटा", " kWh" to " किलोवाट घंटे", " kW" to " किलोवाट", " Nm" to " न्यूटन मीटर", " mm" to " मिलीमीटर", "°C" to " डिग्री", "A/C" to "एसी", " × " to " गुणा ", " km" to " किलोमीटर", " kg" to " किलो")
    fun aloud(text: String, lang: Lang): String {
        var t = text
        for ((a, b) in if (lang == Lang.HI) HI else EN) t = if (a[0] == ' ' && a.length > 1 && a.last().isLetter()) t.replace(Regex(Regex.escape(a) + "(?![A-Za-z/])"), b) else t.replace(a, b)
        return t.replace("  ", " ")
    }

    /** "कल सुबह 7 बजे", "आज शाम 6:30 बजे", "शुक्रवार सुबह 9 बजे". */
    fun timeHi(t: LocalDateTime, now: LocalDateTime): String {
        val part = when (t.hour) { in 4..11 -> "सुबह"; in 12..15 -> "दोपहर"; in 16..19 -> "शाम"; else -> "रात" }
        val h = (t.hour % 12).let { if (it == 0) 12 else it }; val clock = if (t.minute == 0) "$h" else "$h:%02d".format(java.util.Locale.US, t.minute)
        val day = when (t.toLocalDate()) { now.toLocalDate() -> "आज"; now.toLocalDate().plusDays(1) -> "कल"
            else -> DAYS[t.dayOfWeek.value - 1] + if (t.isAfter(now.plusDays(6))) ", ${t.dayOfMonth} ${MONTHS[t.monthValue - 1]}" else "" }
        return "$day $part $clock बजे"
    }
    private val DAYS = listOf("सोमवार", "मंगलवार", "बुधवार", "गुरुवार", "शुक्रवार", "शनिवार", "रविवार")
    private val MONTHS = listOf("जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून", "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर")

    /** Kinds of places by their Hindi name; a name of its own (a café, a mall) stays as it is. */
    fun placeHi(q: String): String = PLACES[q.trim().lowercase()] ?: q
    private val PLACES = mapOf("cng station" to "सीएनजी पंप", "petrol pump" to "पेट्रोल पंप", "fuel station" to "पेट्रोल पंप", "temple" to "मंदिर", "mandir" to "मंदिर", "masjid" to "मस्जिद", "aspatal" to "अस्पताल", "dawai ki dukaan" to "दवा की दुकान", "hawai adda" to "हवाई अड्डा", "mosque" to "मस्जिद", "church" to "चर्च", "gurudwara" to "गुरुद्वारा", "atm" to "एटीएम", "bank" to "बैंक",
        "hospital" to "अस्पताल", "clinic" to "क्लिनिक", "doctor" to "डॉक्टर", "pharmacy" to "दवा की दुकान", "medical store" to "दवा की दुकान", "hotel" to "होटल", "restaurant" to "रेस्टोरेंट", "dhaba" to "ढाबा", "cafe" to "कैफ़े", "coffee shop" to "कॉफ़ी शॉप",
        "car service center" to "सर्विस सेंटर", "service center" to "सर्विस सेंटर", "service centre" to "सर्विस सेंटर", "mechanic" to "मैकेनिक", "garage" to "गैराज", "tyre shop" to "टायर की दुकान", "car wash" to "कार वॉश", "police station" to "पुलिस स्टेशन",
        "school" to "स्कूल", "park" to "पार्क", "mall" to "मॉल", "shopping mall" to "मॉल", "supermarket" to "सुपरमार्केट", "grocery store" to "किराने की दुकान", "toilet" to "शौचालय", "washroom" to "शौचालय", "public toilet" to "शौचालय", "railway station" to "रेलवे स्टेशन",
        "bus stop" to "बस स्टॉप", "bus stand" to "बस स्टैंड", "airport" to "हवाई अड्डा", "metro station" to "मेट्रो स्टेशन", "gym" to "जिम", "cinema" to "सिनेमाघर", "parking" to "पार्किंग")
}
