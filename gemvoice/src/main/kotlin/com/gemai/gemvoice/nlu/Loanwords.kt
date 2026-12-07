package com.gemai.gemvoice.nlu

/**
 * English words as a Hindi speech recogniser writes them ("ओपन द ड्राइवर डोर" = "open the driver door").
 * When the recogniser is set to Hindi and the driver speaks English, every word comes back in Devanagari; without this
 * table most such sentences were not understood. Only words that are not also common Hindi words are listed
 * (no "इस" = is / "this", no "आम").
 */
object Loanwords {
    private val RAW = mapOf(
        "open" to "ओपन", "close" to "क्लोज|क्लोस", "door" to "डोर", "doors" to "डोर्स", "window" to "विंडो|विन्डो",
        "windows" to "विंडोज|विंडोस|विन्डोज", "turn" to "टर्न", "on" to "ऑन", "off" to "ऑफ|ऑफ़", "the" to "द|दि", "all" to "ऑल",
        "to" to "टू", "play" to "प्ले", "music" to "म्यूजिक|म्युजिक|मयूजिक", "song" to "सॉन्ग|सांग", "set" to "सेट",
        "temperature" to "टेम्परेचर|टेंपरेचर|टेम्प्रेचर", "increase" to "इंक्रीज|इनक्रीज", "decrease" to "डिक्रीज",
        "volume" to "वॉल्यूम|वॉल्युम|वोल्यूम|वाल्यूम", "light" to "लाइट", "lights" to "लाइट्स", "navigate" to "नेविगेट",
        "railway" to "रेलवे", "station" to "स्टेशन", "what" to "व्हाट|वॉट", "time" to "टाइम", "seat" to "सीट", "driver" to "ड्राइवर",
        "passenger" to "पैसेंजर", "front" to "फ्रंट", "rear" to "रियर", "back" to "बैक", "left" to "लेफ्ट", "right" to "राइट",
        "down" to "डाउन", "fan" to "फैन", "speed" to "स्पीड", "sunroof" to "सनरूफ", "trunk" to "ट्रंक", "boot" to "बूट",
        "mirror" to "मिरर", "mirrors" to "मिरर्स", "fold" to "फोल्ड", "heater" to "हीटर", "start" to "स्टार्ट", "stop" to "स्टॉप",
        "pause" to "पॉज", "next" to "नेक्स्ट", "previous" to "प्रीवियस", "message" to "मैसेज", "send" to "सेंड", "home" to "होम",
        "office" to "ऑफिस", "please" to "प्लीज", "car" to "कार", "lock" to "लॉक", "unlock" to "अनलॉक", "ambient" to "एम्बिएंट",
        "blue" to "ब्लू", "red" to "रेड", "green" to "ग्रीन", "white" to "व्हाइट", "mode" to "मोड", "sport" to "स्पोर्ट",
        "battery" to "बैटरी", "range" to "रेंज", "charging" to "चार्जिंग", "wiper" to "वाइपर", "wipers" to "वाइपर्स",
        "headlights" to "हेडलाइट्स", "hazard" to "हैजर्ड", "glovebox" to "ग्लवबॉक्स|ग्लोवबॉक्स", "degree" to "डिग्री",
        "degrees" to "डिग्रीज", "my" to "माय|माई", "your" to "योर", "it" to "इट", "up" to "अप", "make" to "मेक",
        "cooler" to "कूलर", "warmer" to "वॉर्मर", "hello" to "हेलो|हैलो", "thank" to "थैंक", "you" to "यू", "how" to "हाउ",
        "are" to "आर", "where" to "व्हेयर", "show" to "शो", "go" to "गो", "take" to "टेक", "me" to "मी", "nearest" to "नियरेस्ट",
        "petrol" to "पेट्रोल", "pump" to "पंप", "fuel" to "फ्यूल", "level" to "लेवल", "air" to "एयर", "conditioning" to "कंडीशनिंग",
        "with" to "विद", "that" to "दैट", "way" to "वे", "and" to "एंड",
        "brake" to "ब्रेक", "brakes" to "ब्रेक्स", "fluid" to "फ्लूइड|फ्लुइड|फ्लूड", "tyre" to "टायर", "tyres" to "टायर्स", "pressure" to "प्रेशर",
        "pad" to "पैड", "pads" to "पैड्स", "oil" to "ऑयल|आयल|ऑइल", "engine" to "इंजन", "service" to "सर्विस", "torque" to "टॉर्क",
        "capacity" to "कैपेसिटी", "coolant" to "कूलेंट", "disc" to "डिस्क", "wheel" to "व्हील", "change" to "चेंज", "warning" to "वार्निंग",
        "steering" to "स्टीयरिंग|स्टेयरिंग", "alignment" to "अलाइनमेंट", "suspension" to "सस्पेंशन", "filter" to "फिल्टर", "clutch" to "क्लच",
        "gear" to "गियर", "airbag" to "एयरबैग", "spare" to "स्पेयर", "puncture" to "पंक्चर", "jack" to "जैक", "warranty" to "वारंटी",
        "charger" to "चार्जर", "fast" to "फास्ट", "motor" to "मोटर", "jump" to "जंप", "towing" to "टोइंग", "manual" to "मैनुअल",
    )
    private val TABLE: Map<String, String> = buildMap {
        for ((en, deva) in RAW) for (d in deva.split('|')) put(Text.fold(d), en)
    }

    /**
     * Replaces English loanwords written in Devanagari with the English word. Returns the new text and whether the
     * sentence was really English (most of its Devanagari words were loanwords), so Gem can reply in English.
     */
    fun toLatin(folded: String): Pair<String, Boolean> {
        if (!Text.hasDevanagari(folded)) return folded to false
        var deva = 0; var hits = 0
        val out = folded.split(' ').joinToString(" ") { w ->
            if (!Text.hasDevanagari(w)) w else { deva++; TABLE[w]?.also { hits++ } ?: w }
        }
        return out to (hits >= 2 && hits * 10 >= deva * 6)
    }
}
