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
        "headlights" to "हेडलाइट्स", "hazard" to "हैजर्ड|हैजार्ड|हैज़र्ड|हैज़ार्ड|हजार्ड", "glovebox" to "ग्लवबॉक्स|ग्लोवबॉक्स", "degree" to "डिग्री",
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
        "hazards" to "हैजर्ड्स|हैजार्ड्स", "heat" to "हीट", "heating" to "हीटिंग", "cool" to "कूल", "single" to "सिंगल", "wipe" to "वाइप",
        "frunk" to "फ्रंक", "dipstick" to "डिपस्टिक", "washer" to "वॉशर|वाशर", "windshield" to "विंडशील्ड|विंडशिल्ड", "windscreen" to "विंडस्क्रीन",
        "auto" to "ऑटो|आटो", "fog" to "फॉग|फ़ॉग", "beam" to "बीम", "high" to "हाई", "defrost" to "डीफ्रॉस्ट|डिफ्रॉस्ट",
        "demister" to "डिमिस्टर", "fresh" to "फ्रेश", "recirculation" to "रीसर्कुलेशन", "ventilation" to "वेंटिलेशन", "vent" to "वेंट",
        "child" to "चाइल्ड", "parking" to "पार्किंग", "camera" to "कैमरा", "sentry" to "सेंट्री", "navigation" to "नेविगेशन",
        "location" to "लोकेशन", "restaurant" to "रेस्टोरेंट|रेस्टोरेन्ट", "hospital" to "हॉस्पिटल|अस्पताल", "mute" to "म्यूट", "unmute" to "अनम्यूट",
        "skip" to "स्किप", "shuffle" to "शफल", "repeat" to "रिपीट", "call" to "कॉल", "reminder" to "रिमाइंडर", "note" to "नोट",
        "cabin" to "कैबिन|केबिन", "ac" to "एसी|ए सी", "max" to "मैक्स", "minimum" to "मिनिमम", "maximum" to "मैक्सिमम", "full" to "फुल",
        "half" to "हाफ", "percent" to "परसेंट|प्रतिशत", "mood" to "मूड", "ambient" to "एंबिएंट", "theme" to "थीम", "colour" to "कलर",
        "bulb" to "बल्ब", "indicator" to "इंडिकेटर", "horn" to "हॉर्न", "fuse" to "फ्यूज", "box" to "बॉक्स", "kit" to "किट", "sticker" to "स्टिकर",
        "check" to "चेक", "tread" to "ट्रेड", "blade" to "ब्लेड", "adblue" to "एडब्लू|एडब्लूई", "jumper" to "जंपर",
        "charger" to "चार्जर", "directions" to "डायरेक्शंस|डायरेक्शन्स|डायरेक्शन", "port" to "पोर्ट", "fast" to "फास्ट", "motor" to "मोटर", "jump" to "जंप", "towing" to "टोइंग", "manual" to "मैनुअल",
    )
    /** Every Devanagari spelling in the table, folded. */
    fun devanagariForms(): Set<String> = TABLE.keys
    /** The English word a Devanagari spelling stands for. */
    fun english(form: String?): String? = form?.let { TABLE[Text.fold(it)] }

    private val TABLE: Map<String, String> = buildMap {
        for ((en, deva) in RAW) for (d in deva.split('|')) put(Text.fold(d), en)
    }

    private val DEVA: Map<String, String> by lazy { buildMap { for ((en, d) in RAW) if (en !in LATIN_ONLY) putIfAbsent(en, d.substringBefore('|')); put("charge", "चार्ज"); put("phone", "फोन"); put("dashboard", "डैशबोर्ड"); put("ac", "एसी"); put("late", "लेट"); put("airport", "एयरपोर्ट"); put("gate", "गेट"); put("port", "पोर्ट") } }
    private val LATIN_ONLY = setOf("the", "to", "it", "my", "your", "you", "are", "how", "that", "and", "with", "me", "go", "way")
    /** A Hindi sentence with English words in English letters ("पीछे की seat गरम करो"), in one script: "पीछे की सीट गरम करो". An English sentence stays. */
    fun oneScript(text: String): String {
        val w = text.split(' '); val hindi = w.count(Text::hasDevanagari); if (hindi == 0 || hindi * 2 < w.size - w.count { x -> x.any(Char::isDigit) }) return text
        return w.joinToString(" ") { x -> if (Text.hasDevanagari(x)) x else DEVA[x.lowercase()] ?: x }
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
