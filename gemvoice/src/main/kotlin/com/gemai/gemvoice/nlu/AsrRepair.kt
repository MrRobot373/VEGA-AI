package com.gemai.gemvoice.nlu

/**
 * Repairs what an offline Hindi speech recogniser half-heard, before Gem reads it.
 *
 * The recogniser writes English car words in Devanagari and often slips a sound: "संरूभ" for सनरूफ (sunroof),
 * "वई पर" for वाइपर, "अनवॉक" for अनलॉक, "सताईस" for सत्ताईस, "ए सी" for एसी. A word Gem already knows is never
 * touched; an unknown word becomes the car word or number it sounds like, only when exactly one is that close.
 */
object AsrRepair {
    /** Folded Devanagari form → the form Gem's rules and tables read. */
    private val targets: Map<String, String> by lazy {
        buildMap {
            for (f in Loanwords.devanagariForms()) put(f, f)
            for (f in Normalizer.hindiNumberWords()) put(f, f)
            for (f in EXTRA) put(Text.fold(f), Text.fold(f))
        }
    }
    private val keyed: List<Pair<String, String>> by lazy {
        targets.keys.map { Sound.deva(it) to it }.filter { it.first.length >= 3 }
    }
    @Volatile private var learned: Set<String> = emptySet()
    private val known: Set<String> by lazy {
        buildSet {
            addAll(targets.keys); addAll(COMMON.map(Text::fold))
            Lexicon.singles.keys.filter(Text::hasDevanagari).forEach(::add)
            Lexicon.phrases.values.forEach { l -> l.forEach { (toks, _) -> toks.filter(Text::hasDevanagari).forEach(::add) } }
            // Everyday Hindi (FLEURS transcripts, CC BY 4.0): real words a recogniser wrote correctly.
            AsrRepair::class.java.getResourceAsStream("/nlu/hi_words.txt")?.bufferedReader()?.useLines { l -> l.forEach { add(Text.fold(it.trim())) } }
        }
    }

    /** Words the catalogue uses: they are real words, never "repaired". */
    fun learn(words: Collection<String>) { learned = words.map(Text::fold).filter(Text::hasDevanagari).toSet() }

    private fun isKnown(w: String) = w in known || w in learned || DevaEnglish.bundled?.isForm(w) == true

    private fun nearest(key: String): String? {
        var best: String? = null; var bestD = Int.MAX_VALUE; var tie = false
        for ((k, form) in keyed) {
            if (!Sound.close(key, k)) continue
            val d = Sound.distance(key, k)
            if (d < bestD) { best = form; bestD = d; tie = false } else if (d == bestD && form != best && Loanwords.english(form) != Loanwords.english(best)) tie = true
        }
        return if (tie) null else best
    }

    /** Off only for measuring what the repair is worth. */
    @Volatile var enabled = true

    /**
     * "गाने चलो", "pankha chalo", "wiper chalo": the short second vowel of चलाओ (run it) is the first thing to go in a noisy
     * car, and what is left means "let's go". Nobody drives to a song or a fan. A message keeps its words.
     */
    private val RUNS_NOT_GOES = Regex("(?<=^|\\s)((?:गान[ेा]|गीत|भजन|सॉन्ग|सोंग|म्यूज़?िक|संगीत|रेडियो|एफ ?एम|पॉडकास्ट|प्लेलिस्ट|पंख[ाे]|फैन|ए ?सी|हीटर|ब्लोअर|वाइपर|मसाज|डिफॉगर|डीफॉगर)(?: को)?) (?:चलो|चलाे|चलो ना)(?=\\s*(?:ना|न|प्लीज़?|प्लीस|यार|भाई|अब|ज़?रा|जल्दी|[.!।])*\\s*$)")
    private val RUNS_NOT_GOES_LATIN = Regex("(?<=^|\\s)((?:gaan[ae]|gan[ae]|geet|bhajan|songs?|music|radio|fm|podcast|playlist|pankh[ae]|fan|a ?c|heater|blower|wipers?|massage|defogger)(?: ko)?) chalo(?=\\s*(?:na|please|plz|yaar|yar|bhai|ab|zara|jaldi|[.!])*\\s*$)", RegexOption.IGNORE_CASE)
    private val SOMEONES_WORDS = Regex("\\b(?:message|msg|sms|whatsapp|text|bolo|bol do|likho|note|yaad|remind)\\b|मैसेज|मेसेज|संदेश|बोलो|बोल दो|कह दो|लिखो|नोट|याद|रिमाइंड", RegexOption.IGNORE_CASE)
    private val PLEASE = Regex("(?<=^|\\s)(?:प्लीस|प्लिस|पलीज़?|प्लिज़?)(?=\\s|$)")
    private val USB = Regex("(?<=^|\\s)यू ?एस ?बी(?=\\s|$)")
    private fun runs(t: String): String = if (SOMEONES_WORDS.containsMatchIn(t)) t else RUNS_NOT_GOES_LATIN.replace(RUNS_NOT_GOES.replace(PLEASE.replace(USB.replace(t, "यूएसबी"), "प्लीज़"), "$1 चलाओ"), "$1 chalao")

    /** A song that is to be saved is a song to be played: "गाना बचाओ" must never be a cry for help. */
    private val PLAYS_NOT_SAVES = Regex("(?<=^|\\s)((?:गान[ेाोे]|गीत|भजन|सॉन्ग|सोंग|संगीत|म्यूज़?िक|प्लेलिस्ट|रेडियो|gaan[aeo]|gan[ae]|geet|bhajan|songs?|music|playlist|radio)(?: को)?) (बचाओ|बचा दो|बचाना|bachao|bacha do)(?=\\s|[.!।]|$)", RegexOption.IGNORE_CASE)
    /** What a recogniser makes of a few car words again and again. Only where the words around leave no doubt. */
    private val MISHEARD = listOf(
        Regex("(?<=^|\\s)(?:हज़?ार|नज़?ार)(?= (?:चालू|बंद|ऑन|ऑफ|लाइट|लगा|जला|on|off))") to "हैजर्ड",
        Regex("\\bfog ?(?:lat|late|let|lite|lied|lide|lad)\\b", RegexOption.IGNORE_CASE) to "fog light",
        Regex("(?<=^|\\s)(?:फॉग|फ़ॉग|फोग|बॉक|बॉग) ?(?:लेट|लाइड|लेड|लाईट)(?=\\s|$)") to "फॉग लाइट",
        Regex("(?<= (?:चालू|बंद|ऑन|ऑफ|कम|तेज|तेज़)) करोड़(?=\\s*$)") to " करो",
        Regex("(?<= )भ[जज़]ो(?=\\s|$)") to "भेजो", Regex("(?<=(?:गाना|गाने|गीत|भजन)) चला$") to " चलाओ", Regex("शुभरात्रि") to "शुभ रात्रि", Regex("(?<=^|\\s)बाई (?=(?:वाली |तरफ |साइड )?(?:खिड़की|विंडो|दरवाज|सीट))") to "बाईं ",
        // "Set" and "seat", "rear" and "rare", "lock" and "log" are one word to an English ear in a car.
        Regex("\\b(?:cannot|can not|connot|canot|cannaught) place\\b", RegexOption.IGNORE_CASE) to "Connaught Place",
        Regex("^player (?=\\S+ )", RegexOption.IGNORE_CASE) to "play ",
        Regex("^(?:seat|sit|site|said|saint) (?=(?:the|a|an|my|reminder|alarm|passenger|driver|temperature|volume|fan|ac|navigation) )", RegexOption.IGNORE_CASE) to "set ", Regex("\\brare (?=windows?|doors?|seats?|lights?|fog|wipers?|camera|defrost\\w*|glass|left|right|window)", RegexOption.IGNORE_CASE) to "rear ",
        Regex("\\bsweet (?=warm|heat|cool|vent)", RegexOption.IGNORE_CASE) to "seat ", Regex("\\blog (?=(?:the |my )?(?:cars?|doors?)\\b)", RegexOption.IGNORE_CASE) to "lock ", Regex("(?<=connected to (?:the|a) )charter\\b", RegexOption.IGNORE_CASE) to "charger",
        Regex("\\b(?:lo|lu|lou|law) beams?\\b", RegexOption.IGNORE_CASE) to "low beam", Regex("\\btoy (?=hook)", RegexOption.IGNORE_CASE) to "towing ",
        Regex("(?<=(?:साइड|तापमान|टेम्परेचर|एसी|वॉल्यूम|आवाज|आवाज़|पंखा|सीट) \\d{1,3}) करोड़(?: रुपये| रुपए)?$") to " करो", Regex("(?<=^|\\s)खाना (?=सुनाई|बजा|चला|रोक|बंद|बदल)") to "गाना ", Regex("(?<=^|\\s)चर्च (?=पे |पर |हो )") to "चार्ज ",
        Regex("(?<=^|\\s)node (?=बना|लिख)", RegexOption.IGNORE_CASE) to "नोट ", Regex("(?<=और )tech (?=कर)", RegexOption.IGNORE_CASE) to "तेज़ ",
        Regex("\\bchildlock\\b", RegexOption.IGNORE_CASE) to "child lock", Regex("\\bcharge point (?=खुल|बंद|खोल|khul|khol|band|open|close)", RegexOption.IGNORE_CASE) to "charge port ",
        Regex("\\b(?:til|tel|tale|tell) ?gate\\b", RegexOption.IGNORE_CASE) to "tailgate", Regex("\\bvipers?\\b", RegexOption.IGNORE_CASE) to "wipers")
    private val STOPS_ENGLISH = Regex("[;?!]+|\\.+(?=\\s|$)|(?<=\\p{L}):(?=\\s)")
    private val STOPS = Regex("[,;?!।]+|\\.+(?=\\s|$)|(?<=\\p{L}):(?=\\s)")

    private val ONES_IN = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine"); private val TENS_IN = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
    private val ONES = ONES_IN.joinToString("|")
    private val TENS_ONES = Regex("\\b(twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)-($ONES)\\b", RegexOption.IGNORE_CASE)
    private val TENS_TO = Regex("(?<=\\b(?:to|at|set) )(twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)[- ](?:to|too)(?=\\s*(?:degrees?|percent|%)?$)", RegexOption.IGNORE_CASE)

    private fun tens(w: String) = 20 + 10 * TENS_IN.indexOf(w.lowercase())

    /** A sentence written twice, with or without a scrap in between, once: "Will you marry me 168 will you marry me". */
    private fun once(t: String): String {
        val w = t.split(' '); val l = w.map(String::lowercase)
        for (n in w.size / 2 downTo 3) if (l.take(n) == l.takeLast(n) && w.size - 2 * n <= 2) return w.take(n).joinToString(" ")
        return t
    }

    /**
     * What the recogniser wrote ([heard]) as Gem may read it: the English behind it when it is English in Hindi letters or
     * has a name in it, the words as they stand, and Hindi as people type it, which Gem knows many more phrasings of.
     */
    fun readings(written: String): List<String> {
        val u = words(written); val t = Loanwords.oneScript(u); if (t.isBlank()) return emptyList()
        if (!Text.hasDevanagari(t)) return listOf(t)
        val e = DevaEnglish.bundled; val f = fix(t)
        // A recogniser that writes both scripts has said which words are Hindi: only a sentence all in Hindi letters may be English.
        val mixed = u.split(' ').any { w -> w.length > 1 && w.all { it in 'a'..'z' || it in 'A'..'Z' || it in "',.?" } }
        val hindi = t.split(' ').all { Text.fold(it) in SMALL_WORDS }   // "हाँ", "नहीं करो": nothing English about it
        val name = e?.withName(u) { w, sure -> w in SMALL_WORDS || !sure && w in learned }   // the catalogue's words include singers' names
        return listOfNotNull(name ?: if (mixed || hindi) null else e?.english(f), t, if (name == null) typed(t) else null).filter { it.isNotBlank() }.distinct()
    }

    /** A Hindi sentence in Latin letters, as people type it. */
    fun typed(t: String): String = Text.hinglish(Loanwords.toLatin(Text.fold(fix(t))).first)

    private val SMALL_WORDS by lazy { COMMON.plus("ले चलो चलें चलिए चलना चल जाना जाओ जाना ढूंढो ढूँढो ढूंढ खोजो भेजो भेज पूछो बोलो मिलाओ मत पास वहां यहां कौन कौनसा कौनसी अपना अपनी अपने उसे उसको इसे इसको अच्छा अच्छी नया नई".split(' ')).map(Text::fold).toSet() - Text.fold("माँ") - Text.fold("मां") - Text.fold("पापा") - Text.fold("भाई") }

    /** The words of a recogniser that runs on the unit as Gem reads them best: without its punctuation, in one script, the known slips put right. */
    fun heard(text: String): String = Loanwords.oneScript(words(text))
    private fun words(text: String): String {
        // Commas stay in English, where they part a reason from a request ("turn on the light, I dropped my keys").
        var t = (if (Text.hasDevanagari(text)) STOPS else STOPS_ENGLISH).replace(text, " ").replace(Regex("[\\s,]+$"), "").replace(Regex("\\s+,"), ",").replace(Regex("\\s+"), " ").trim()
        for ((r, w) in MISHEARD) t = r.replace(t, w)
        t = Misheard.right(t)
        t = once(TENS_TO.replace(TENS_ONES.replace(t) { m -> "${tens(m.groupValues[1]) + 1 + ONES_IN.indexOf(m.groupValues[2].lowercase())}" }) { m -> "${tens(m.groupValues[1]) + 2}" })
        return t
    }

    fun fix(text0: String): String {
        val text = if (enabled) runs(PLAYS_NOT_SAVES.replace(text0.replace("बायीं", "बाईं").replace("दायीं", "दाईं")) { m -> m.groupValues[1] + if (Text.hasDevanagari(m.groupValues[2])) " बजाओ" else " bajao" }) else text0
        if (!enabled || !Text.hasDevanagari(text)) return text
        // Only repaired words change; everything else (case, punctuation, a message's own words) stays as said.
        val w = PASSENGER_SIDE.replace(text.trim(), "$1पैसेंजर $2").split(Regex("\\s+")).toMutableList()
        fun core(s: String) = Text.fold(s).trim(',', '।', '.', '!', '?', '"', '\'')
        val before = w.toList()
        // "ए सी", "ए स" → एसी; "ऐसी"/"इसी" next to a climate word: the A/C.
        var j = 0
        while (j < w.size - 1) { if (core(w[j]) == "ए" && core(w[j + 1]) in setOf("सी", "स")) { w[j] = "एसी"; w.removeAt(j + 1) }; j++ }
        val padded = " " + w.joinToString(" ") { core(it) } + " "
        if (CLIMATE_NEAR.containsMatchIn(padded)) for (k in w.indices) if (core(w[k]) in setOf("ऐसी", "इसी", "एसि", "ऐसि")) w[k] = "एसी"
        var i = 0
        while (i < w.size) {
            val a = core(w[i])
            if (!Text.hasDevanagari(a) || isKnown(a)) {
                // "वई पर", "बाई पर" → वाइपर: two short pieces that together sound exactly like one car word.
                val b = w.getOrNull(i + 1)?.let(::core)
                if (b != null && Text.hasDevanagari(a) && Text.hasDevanagari(b) && a.length <= 4 && b.length <= 3 && !isKnown(a + b)) {
                    val k = Sound.deva(a) + Sound.deva(b)
                    val hit = keyed.filter { Loanwords.english(it.second) in MERGE_OK && it.first.length >= 4 && Sound.distance(k, it.first) <= 1 }.minByOrNull { Sound.distance(k, it.first) }
                    if (hit != null && (!isKnown(a) || a in LOOSE_PIECES)) { w[i] = hit.second; w.removeAt(i + 1) }
                }
                i++; continue
            }
            val k = Sound.deva(a)
            // A Hindi verb or plural ending ("लगाएं", "दिलाना", "करानी") is Hindi, not a misheard English word.
            if (k.length >= 4 && !HINDI_ENDING.containsMatchIn(a)) nearest(k)?.let { w[i] = it }
            i++
        }
        return if (w == before) text else w.joinToString(" ")
    }

    /** "एसमज़र साइड", "सोंसर साइड", "एसंज़र वली": the start of "passenger" is often lost. */
    private val PASSENGER_SIDE = Regex("(^|\\s)(?!पैसें)\\S{0,4}(?:ं|म|न|ां)(?:ज|ज़|ज\\u093c)र्?व?\\s+((?:साइड|साइट|साइक|सीट|विंडो|विंदो|विंदू|खिड़की|वाली|वली|वाला|वला)(?=\\s|$))")
    private val HINDI_ENDING = Regex("(?:ाएं|ाएँ|ाओ|ाना|ानी|ाने|ेगा|ेगी|ेंगे|िए|िये|ियां|ियों|ाइए|ाइये|ता|ती|ते|ें|ों|कर)$")
    /** Car words that a recogniser tends to split in two. */
    private val MERGE_OK = setOf("wiper", "wipers", "sunroof", "unlock", "headlights", "hazard", "music", "message", "defrost", "temperature")
    private val LOOSE_PIECES = setOf("बाई", "वाई", "वई", "वय", "सन", "हेड", "हे")
    private val CLIMATE_NEAR = Regex(" (?:चालू|बंद|ऑन|ऑफ|तापमान|टेम्परेचर|गर्म|गरम|ठंडा|ठंडी|डिग्री|कूलिंग|चलाओ|चला दो|तेज|धीमा) ")
    /** Spellings the tables do not list but a recogniser writes. */
    private val EXTRA = listOf("हेडलाइट", "हैजार्ड", "रीसर्कुलेशन", "म्यूजिक", "पार्किंग", "बैटरी", "डिक्की", "प्रतिशत", "स्टीयरिंग", "वॉशर", "फिल्टर")
    /** Everyday Hindi a recogniser writes correctly and that must stay as it is. */
    private val COMMON = listOf(
        "है", "हैं", "था", "थी", "हो", "का", "की", "के", "को", "में", "से", "पर", "और", "या", "नहीं", "ना", "भी", "तो", "ही", "कर", "करो", "करें",
        "करना", "करनी", "कर दो", "दो", "दीजिए", "दीजिये", "दें", "दे", "लो", "लगा", "लगाओ", "लगा दो", "रहा", "रही", "रहे", "गया", "गई", "गयी",
        "मुझे", "मेरा", "मेरी", "मेरे", "हम", "आप", "तुम", "यह", "ये", "वह", "वो", "क्या", "कब", "कहां", "कहाँ", "कैसे", "कितना", "कितनी",
        "कितने", "बहुत", "थोड़ा", "थोडा", "जरा", "अभी", "आज", "कल", "फिर", "वापस", "बाद", "पहले", "साथ", "लिए", "वाली", "वाला", "वाले", "सारी",
        "सारे", "सब", "बताओ", "बता", "दिखाओ", "खोलो", "खोल", "बंद", "चालू", "ठंड", "गर्मी", "गाना", "गाने", "घर", "रास्ता", "बात", "चाहिए",
        "हां", "हाँ", "जी", "धन्यवाद", "शुक्रिया", "माँ", "मां", "पापा", "भाई", "गाड़ी", "गाडी", "खिड़की", "खिडकी", "दरवाजा", "दरवाज़े", "सीट",
        "बाईं", "दाईं", "बाएं", "दाएं", "आगे", "पीछे", "पिछली", "ऊपर", "नीचे", "तेज", "धीरे", "रोक", "रोको", "चलाओ", "बजाओ", "सुनाओ",
    )
}
