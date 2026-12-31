package com.gemai.gemvoice.nlu

/**
 * Multilingual vocabulary. Each line is `canonical = variant | variant | multi word variant`.
 * English, Hindi (Devanagari) and Hinglish (Roman Hindi) variants collapse to one canonical token so the three
 * languages share intent evidence. An empty canonical side means "filler, drop it". A canonical side with two
 * words expands to two tokens. Variants are folded with [Text.fold] before use.
 */
object Lexicon {
    private val RAW = """
        on = open | opened | opening | opens | kholo | khol | kholdo | khole | kholna | kholiye | khulvao | ughado | खोलो | खोल | खोलें | खोलना | खोलिए | on | chalu | chaalu | चालू | start | shuru | शुरू | enable | activate | activated | jalao | jala | जलाओ | lagao | लगाओ | chalao | chalaao | चलाओ | turn on | switch on | power on | turn it on | on karo | on kar do | chalu karo | chalu kar do | start karo | शुरू करो | चालू करो
        off = close | closed | closing | shut | off | band | bandh | बंद | बन्द | disable | deactivate | bujhao | बुझाओ | turn off | switch off | turn it off | power off | band karo | band kar do | off karo | off kar do | बंद करो | बंद कर दो
        lock = lock | locked | locking | lok | लॉक | taala | tala | ताला | tala lagao | taala lagao | ताला लगाओ | secure
        unlock = unlock | unlocked | unlocking | अनलॉक | tala kholo | taala kholo | ताला खोलो
        increase = increase | badhao | badha | बढ़ाओ | बढ़ा | बढ़ाने | zyada | jyada | ज़्यादा | ज्यादा | more | tez | तेज़ | तेज | boost | higher | louder
        decrease = decrease | reduce | kam | कम | ghatao | घटाओ | less | dheema | dheemi | धीमा | धीमी | slower | softer | quieter
        up = up | upar | ऊपर | raise | lift
        down = down | neeche | niche | नीचे | lower
        front = front | forward | forwards | aage | aagey | आगे | ahead
        rear = rear | back | backward | backwards | peeche | piche | pichhe | पीछे | pichli | pichhli | पिछली
        left = left | baayan | bayan | baayein | baayi | bayi | baaye | बायाँ | बायां | बाईं | बाएँ | बाएं | बाई | बाएं
        right = right | daayan | dayan | daayein | daayi | dayi | daaye | दायाँ | दायां | दाईं | दाएँ | दाएं | दाई
        all = all | every | everything | sab | sabhi | saare | sare | saari | sari | सभी | सारे | सारी | सब | both | dono | दोनों | चारों | charon
        driver = driver | drivers | ड्राइवर | chalak | चालक | driver side
        passenger = passenger | passengers | passey | passe | यात्री | yatri | co driver | codriver | co-driver
        my = my | mine | mera | meri | mere | मेरा | मेरी | मेरे
        door = door | doors | darwaza | darwaaza | darwaze | darwaje | दरवाजा | दरवाजे | दरवाजों
        window = window | windows | windoo | windo | विंडो | khidki | khidkiyan | khidkiyaan | खिडकी | खिडकियां | खिडकियाँ | खिडकियों | sheesha | shisha | शीशा
        glass = glass | shisha | sheesha | शीशा | शीशे
        mirror = mirror | mirrors | मिरर | orvm | side mirror | side mirrors
        trunk = trunk | rear luggage access | luggage access | rear luggage lid | luggage lid | rear luggage | luggage compartment | peeche samaan | boot | dicky | dikki | diggi | dickey | डिक्की | डिग्गी | rear trunk
        tailgate = tailgate | टेलगेट
        frunk = frunk | front trunk | front storage compartment | front storage lid | front storage | front luggage | front boot
        hood = bonnet | बोनट | hood
        fuel = fuel | ईंधन | indhan
        petrol = petrol | पेट्रोल | gasoline
        diesel = diesel | डीजल
        cng = cng | सीएनजी | gas cylinder
        flap = flap | lid | cap | dhakkan | ढक्कन | port | पोर्ट | फ्लैप | flaap
        charge = charge | charging | चार्ज | चार्जिंग | charger
        glovebox = glovebox | glove box | glove compartment | ग्लव बॉक्स | ग्लवबॉक्स | dashboard box
        sunroof = sunroof | सनरूफ | सुनरूफ | सन रूफ | moonroof | panoramic roof
        roof = roof | छत | chhat
        seat = seat | seats | सीट | सीटें | seet
        steering = steering | स्टीयरिंग | steering wheel
        ac = ac | a c | एसी | ए सी | aircon | air conditioner | air conditioning | a/c
        heat = heat | heating | heater | heated | हीटिंग | हीटर | garmi | गर्मी
        cool = cool | cooling | cooler | colder | thanda | thandi | ठंडा | ठंडी | ठंडक
        warm = warm | warmer | garam | गर्म | गरम
        fan = fan | fans | blower | pankha | पंखा | पंखे | pankhe | ब्लोअर | ब्लोवर
        temperature = temperature | temp | तापमान | taapmaan | tapman
        degree = degree | degrees | डिग्री | digri | celsius | °c | °
        percent = percent | percentage | प्रतिशत | pratishat | %
        level = level | स्तर
        light = light | lights | लाइट | lite | batti | बत्ती | lamp | lamps
        ambient = ambient | मूड | mood | ambience
        headlight = headlight | headlights | headlamp | headlamps | हेडलाइट
        hazard = hazard | hazards | हैजर्ड
        indicator = indicator | indicators | blinker | इंडिकेटर | turn signal
        wiper = wiper | wipers | वाइपर
        music = music | song | songs | gaana | gana | gaane | gane | गाना | गाने | संगीत | sangeet
        volume = volume | awaaz | aawaz | awaz | आवाज
        show = show | dikhao | dikhaao | दिखाओ | display | dikha
        tell = tell | batao | bataao | बताओ | bata | बता | what | whats | kya | क्या | how | kitna | kitni | कितना | कितनी
        status = status | स्थिति | sthiti | state
        set = set | सेट | rakh | rakho | रखो
        change = change | badlo | बदलो | adjust | theek | ठीक | modify
        on = select | choose | chuno | चुनो | selected
        next = next | agla | agli | अगला | अगली | skip
        previous = previous | pichla | pichli | पिछला | पिछली | last song | pichhla
        again = again | phir se | फिर से | dobara | दोबारा | phir | फिर
        washer = washer | wash | spray | dho | धो | chhidko | छिडको | पानी | pani | washer fluid
        wipe = wipe | single wipe | ek baar saaf | एक बार साफ | saaf | साफ
        horn = honk | beep | hoot
        flash = flash | blink | फ्लैश
        find = find | locate | dhundo | dhoondo | ढूंढो | ढूँढो | search | where | kahan | कहां | कहाँ | khojo | खोजो
        nearby = nearby | nearest | near | paas | पास | najdiki | नजदीकी | sabse paas | close by | around
        station = station | stations | pump | pumps | पंप | स्टेशन
        remaining = remaining | is left | left over | bacha | bachi | बचा | बची | baaki | बाकी
        tripa = trip a | ट्रिप ए
        tripb = trip b | ट्रिप बी
        reset = reset | clear | zero | शून्य | रीसेट | wipe out
        demo = demo | demonstrate | demonstration | simulate | simulation | प्रदर्शन | सिमुलेशन
        range = how far | kitna door | kitni door | kitna dur | kitni dur | कितनी दूर | कितना दूर | how many kilometres | how many kilometers | kitne kilometre
        source = running on | chal rahi | चल रही | which fuel | kaunsa fuel | kaunse fuel | kis ईंधन | fuel source | कौन सा ईंधन
        fill = fill | filler | bharne | भरने | refill
        play = bajao | bajaao | बजाओ | sound
        assistant = gem | जेम | assistant | gem voice | जेम की
        cng = gas | गैस | cng gas | सीएनजी गैस
        glass = windshield | windscreen | front glass
        unlock = lock kholo | lock khol do | lock open | release the lock | ताला खोलो | लॉक खोलो
        stop = stop | ruko | roko | रोको | रोक | रुक | रुको
        cancel = cancel | radd | रद्द
        yes = yes | haan | han | हाँ | हां | okay | ok | sure | go ahead | theek hai | ठीक है
        no = no | nahi | nahin | नहीं | नही | mat | मत | don't | dont
        navigate = navigate | navigation | नेविगेशन | rasta | raasta | रास्ता | route | directions | direction
        call = call | कॉल | phone | फोन | dial
        message = message | messages | msg | मैसेज | संदेश | sandesh | text | sms
        read = read | padho | पढ़ो | पढो | padhkar | sunao | सुनाओ
        home = home | ghar | घर
        office = office | work | ऑफिस | daftar
        battery = battery | बैटरी
        range = range | रेंज
        speed = speed | गति | gati | raftaar
        backrest = backrest | recline | reclined | पीठ | peeth
        massage = massage | मालिश | maalish
        ventilation = ventilation | ventilated | vent | वेंटिलेशन
        defrost = defrost | defog | defogger | demist | डीफ्रॉस्ट
        recirculation = recirculation | recirc | recirculate | पुनर्चक्रण
        little = little | bit | thoda | thodi | थोड़ा | थोड़ी | थोडा | थोडी | slightly
        half = half | halfway | aadha | adha | आधा | आधी
        full = full | fully | pura | poora | पूरा | पूरी
        privacy = privacy | प्राइवेसी | private | निजी
        notification = notification | notifications | नोटिफिकेशन | alert | alerts
        theme = theme | थीम
        dark = dark | डार्क | night
        tyre = tyre | tyres | tire | tires | टायर | टायरों
        pressure = pressure | दबाव | dabav | dabaav | प्रेशर
        engine = engine | इंजन
        horn = horn | हॉर्न
        and = and | aur | और | then | also
        = please | kindly | the | a | an | to | of | for | can | could | would | you | will | it | its | is | are | am | be | me | i | in | karo | kar | kare | karein | karna | karne | kariye | kijiye | dijiye | dena | de | do it | zara | jara | ज़रा | जरा | ji | जी | ko | ka | ki | ke | se | par | pe | mein | me | wala | wali | wale | वाला | वाली | वाले | की | का | के | को | से | पर | में | कर | करो | करें | दीजिए | दो | hai | है | hain | हैं | now | abhi | अभी | just | hey | हे | jarasa | ye | yeh | यह | ये | wo | woh | वह | that | this | some
    """.trimIndent()

    /** Colours resolved to a hex palette (Settings may restrict). */
    val COLORS: Map<String, String> = buildMap {
        fun add(hex: String, vararg names: String) { names.forEach { this[Text.fold(it)] = hex } }
        add("#3D7BFF", "blue", "neela", "neeli", "nila", "नीला", "नीली", "नीले", "निला")
        add("#FF3B3B", "red", "laal", "lal", "लाल")
        add("#2ECC71", "green", "hara", "hari", "हरा", "हरी")
        add("#9B59B6", "purple", "violet", "baingani", "jamuni", "बैंगनी", "जामुनी")
        add("#F5F5F0", "white", "safed", "सफेद", "सफ़ेद")
        add("#FFB000", "amber", "orange", "narangi", "नारंगी")
        add("#FF6FA8", "pink", "gulabi", "गुलाबी")
        add("#FFE14D", "yellow", "peela", "peeli", "पीला", "पीली")
        add("#2EC4D6", "cyan", "teal", "aasmani", "आसमानी")
    }

    /** Words that make an utterance Hindi/Hinglish for response-language selection. */
    val HINGLISH_MARKERS = setOf(
        "karo", "kar", "kholo", "band", "chalu", "chalao", "bajao", "dikhao", "batao", "ko", "ka", "ki", "ke", "mein",
        "hai", "hain", "kya", "kaise", "mujhe", "mera", "meri", "aur", "thoda", "saari", "saare", "sab", "wala", "wali",
        "lagao", "sunao", "padho", "bhejo", "haan", "nahi", "zara", "gaana", "gaane", "rasta", "ghar", "chalo", "kitna",
        "kitne", "namaste", "shukriya", "dhanyavaad", "bolo", "kaun", "tum", "aap", "baje", "aaj", "jana", "le", "pe", "par",
        "badhao", "badha", "ghatao", "ghata", "dhundo", "dhoondo", "dhundho", "dhoondho", "uthao", "utha", "kaat", "kaato", "kato", "hatao", "hata", "chadhao", "chadha", "utaro", "kitni", "kab", "kahan", "kahaan", "kaisa", "kaisi",
        "kyun", "kyu", "kyon", "rakho", "rakh", "jodo", "jalao", "jala", "bujhao", "bujha", "modo", "ghumao", "roko", "dena", "dijiye", "deejiye", "gaadi", "khidki", "khidkiyan", "darwaza", "sheesha", "sheeshe", "peeche", "aage", "upar",
        "neeche", "bahut", "thodi", "khol", "dabao", "saaf", "chahiye", "raha", "rahi", "gaya", "gayi", "abhi", "yeh", "bhi", "wale", "bandh", "nikalo", "lagado", "dila", "dilana", "gaana", "awaaz", "awaz",
    )

    val singles = HashMap<String, List<String>>()
    /** first token → phrases (token list → replacement), longest first. */
    val phrases = HashMap<String, MutableList<Pair<List<String>, List<String>>>>()

    init {
        for (line in RAW.lines()) {
            if (line.isBlank() || !line.contains('=')) continue
            val canon = line.substringBefore('=').trim()
            val repl = if (canon.isEmpty()) emptyList() else canon.split(' ').filter { it.isNotBlank() }
            for (v in line.substringAfter('=').split('|')) {
                val toks = tokenize(Text.fold(v.trim()))
                if (toks.isEmpty()) continue
                if (toks.size == 1) singles.putIfAbsent(toks[0], repl)
                else phrases.getOrPut(toks[0]) { mutableListOf() }.add(toks to repl)
            }
        }
        phrases.values.forEach { l -> l.sortByDescending { it.first.size } }
    }

    /**
     * Splits into runs of letters, combining marks, digits and ° % / ' . (same result as the regex
     * `[\p{L}\p{M}\p{N}°%/'.]+`, trimmed of '.' and '\''). Hand-written because the catalogue index tokenizes thousands
     * of phrases at startup, and on Android each regex match allocates a native ICU matcher: that took minutes.
     */
    fun tokenize(s: String): List<String> {
        val out = ArrayList<String>()
        var start = -1
        var i = 0
        while (i <= s.length) {
            val cp = if (i < s.length) s.codePointAt(i) else -1
            val inToken = cp >= 0 && isTokenChar(cp)
            if (inToken && start < 0) start = i
            if (!inToken && start >= 0) {
                val t = s.substring(start, i).trim('.', '\'')
                if (t.isNotEmpty()) out += t
                start = -1
            }
            i += if (cp >= 0) Character.charCount(cp) else 1
        }
        return out
    }

    private fun isTokenChar(cp: Int): Boolean = when (Character.getType(cp).toByte()) {
        Character.UPPERCASE_LETTER, Character.LOWERCASE_LETTER, Character.TITLECASE_LETTER, Character.MODIFIER_LETTER,
        Character.OTHER_LETTER, Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.COMBINING_SPACING_MARK,
        Character.DECIMAL_DIGIT_NUMBER, Character.LETTER_NUMBER, Character.OTHER_NUMBER -> true
        else -> cp == '°'.code || cp == '%'.code || cp == '/'.code || cp == '\''.code || cp == '.'.code
    }
}
