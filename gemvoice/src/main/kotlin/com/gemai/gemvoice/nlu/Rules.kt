package com.gemai.gemvoice.nlu

/**
 * High-precision grammars for intents that carry free text (contact, message body, place, song) or that must never
 * be confused by retrieval. Patterns run on [Normalized.light] (folded, wake word removed). Devanagari in patterns is
 * written without nukta because the input is folded the same way.
 */
object Rules {
    private const val W = "[\\p{L}\\p{M}\\p{N}'.-]+"
    private const val NAME = "($W(?: $W){0,2}?)"
    private const val ANY = "(.+?)"
    private val opt = RegexOption.IGNORE_CASE
    private fun r(p: String) = Regex("^$p$", opt)

    private val APPS = linkedMapOf(
        "youtube music" to "ytmusic", "yt music" to "ytmusic", "यूट्यूब म्यूजिक" to "ytmusic",
        "youtube" to "youtube", "you tube" to "youtube", "यूट्यूब" to "youtube",
        "spotify" to "spotify", "स्पॉटिफाई" to "spotify", "स्पोटिफाई" to "spotify",
        "google maps" to "maps", "maps" to "maps", "map" to "maps", "मैप" to "maps", "मैप्स" to "maps", "navigation" to "maps",
        "whatsapp" to "whatsapp", "व्हाट्सएप" to "whatsapp", "व्हाट्सऐप" to "whatsapp",
        "telegram" to "telegram", "टेलीग्राम" to "telegram",
        "phone" to "phone", "dialer" to "phone", "contacts" to "phone", "फोन" to "phone",
        "messages" to "messages", "मैसेज" to "messages",
        "music" to "music", "music player" to "music", "म्यूजिक" to "music",
        "radio" to "radio", "fm" to "radio", "रेडियो" to "radio",
        "calendar" to "calendar", "कैलेंडर" to "calendar",
        "settings" to "settings", "सेटिंग्स" to "settings", "setting" to "settings",
        "climate" to "climate", "hvac" to "climate", "controls" to "controls", "car controls" to "controls",
        "car settings" to "controls", "vehicle" to "controls", "apps" to "apps", "app drawer" to "apps",
        "energy" to "energy", "netflix" to "netflix", "browser" to "browser", "chrome" to "browser",
    )
    private val APP_ALT = APPS.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }

    private val PROVIDERS = listOf(
        Regex("\\b(?:youtube music|yt music)\\b|यूट्यूब म्यूजिक", opt) to "ytmusic",
        Regex("\\b(?:youtube|you tube)\\b|यूट्यूब", opt) to "youtube",
        Regex("\\bspotify\\b|स्पॉटिफाई|स्पोटिफाई", opt) to "spotify",
        Regex("\\b(?:jio ?saavn|saavn)\\b|जियो ?सावन", opt) to "jiosaavn",
        Regex("\\b(?:amazon music|prime music)\\b", opt) to "amazonmusic",
        Regex("\\bwynk(?: music)?\\b", opt) to "wynk",
        Regex("\\b(?:locally|local|offline|downloaded|download|my library|from my phone|from storage)\\b|लोकल|ऑफलाइन|डाउनलोड", opt) to "local",
        Regex("\\b(?:radio|fm)\\b|रेडियो", opt) to "radio",
    )
    private val STRONG_PLAY = Regex("\\b(?:play|bajao|bajaao|sunao|put on)\\b|बजाओ|सुनाओ|प्ले", opt)
    private val MUSIC_WORD = Regex("\\b(?:songs?|music|gaane|gaana|gane|gana|bhajan|track|album|playlist|chalisa|aarti)\\b|गाने|गाना|संगीत|भजन|चालीसा|आरती", opt)
    private val PLAY_VERB = Regex("\\b(?:play|chalao|chalaao|bajao|bajaao|lagao|sunao|start|put on|stick on|chuck on|whack on|pop on|get some|baja do|bajado|bajaa do|laga do|lagado|chala do|chalado|suna do|sunado)\\b|चलाओ|बजाओ|लगाओ|सुनाओ|प्ले|बजा दो|लगा दो|चला दो|सुना दो", opt)
    private val VEHICLE_WORDS = setOf("ac", "fan", "wiper", "light", "heat", "seat", "door", "window", "headlight", "hazard",
        "indicator", "defrost", "ambient", "sunroof", "trunk", "climate", "horn", "engine", "charge", "massage", "ventilation", "washer", "cng", "petrol", "diesel", "demo")

    /**
     * Complaints that name a part but ask for its opposite ("the seat is too hot" wants ventilation, not heat): these run
     * before the command grammar, which would otherwise act on the part's name.
     */
    private val SEAT_TOO_HOT = Regex("\\b(?:seat|seats|सीट)\\b.*\\b(?:too hot|so hot|very hot|burning|garam|garm|sweaty|tapp?|pighal\\S*)\\b(?!.*\\b(?:karo|kar|kardo|kijiye|chahiye|on)\\b)|(?:सीट).*(?:(?:गरम|गर्म)(?! कर)|पिघल)|\\b(?:my )?(?:back|bum|butt) is (?:sweating|sweaty|too hot)\\b|\\b(?:peeth|पीठ)\\b.*(?:paseena|पसीना)", opt)
    private val SEAT_COLD = Regex("\\b(?:peeth|पीठ|kamar|कमर)\\b.*\\b(?:thandi|thanda|ठंडी|ठंडा)\\b|(?:पीठ|कमर).*(?:ठंडी|ठंडा)|\\b(?:my )?(?:back|bum|butt) (?:is|feels) (?:so |very |really )?(?:cold|freezing|chilly)\\b|\\bseat (?:is|feels) (?:so |very |really |ice )?(?:cold|freezing|chilly)\\b|\\b(?:my )?back (?:is )?(?:paining|hurting|aching|sore)\\b|\\bback ?pain\\b|(?:कमर|पीठ) (?:में )?दर्द|\\b(?:kamar|peeth) (?:mein |me )?dard\\b", opt)
    private val WHEEL_COLD = Regex("\\b(?:steering|wheel)\\b.*\\b(?:ice cold|so cold|too cold|very cold|freezing|cold|thanda|ठंडा)\\b|(?:my )?hands are (?:so |very |really )?(?:cold|freezing)\\b|(?:स्टीयरिंग).*(?:ठंडा)", opt)
    private val SHIVER = Regex("\\b(?:shivering|shiver|shaking from the cold|teeth are chattering|kaanp raha|kaanp rahi|kanp raha|kanp rahi|thithur)\\b|काँप|कांप|ठिठुर|\\bfreezing\\b(?! point)", opt)
    private val COOL_IT = Regex("^(?:thoda |zara |aur )?(?:thanda|thandak|ठंडा|ठंडक) (?:kar do|karo|kardo|करो|कर दो)$", opt)
    /** "No music please", "I don't want the AC", "AC nahi chahiye" as a plain "turn off …", or null. */
    fun unwanted(n: Normalized): String? {
        val m = NO_THING.matchEntire(n.light) ?: THING_NAHI.matchEntire(n.light) ?: return null
        val thing = m.groupValues[1]
        return if (Regex("music|songs?|radio|ga+na|गाना|म्यू").containsMatchIn(thing)) "stop the music" else "turn off the $thing"
    }
    private const val THING = "(ac|a c|air con(?:ditioning|ditioner)?|fan|blower|heat(?:er|ing)?|(?:driver |passenger )?seat (?:heat(?:er|ing)?|cooling|ventilation|massage)|massage|" +
        "steering (?:wheel )?heat(?:er|ing)?|music|songs?|radio|wipers?|(?:mood |ambient |cabin |fog |hazard )?lights?|headlights?|high beams?|hazards?|defrost(?:er)?|ga+na|pankha|एसी|पंखा|गाना|म्यूज़िक|म्यूजिक|हीटर|लाइट)"
    private val NO_THING = Regex("^(?:no(?: more)?|(?:i|we) (?:don'?t|don t|do not) (?:want|need)(?: the| any| more| this)?|(?:there'?s |there is )?no need (?:for|of)(?: the| any| more)?) $THING(?: on| now| right now| anymore| today| please| thanks| thank you)*$", opt)
    private val THING_NAHI = Regex("^(?:mujhe |hame |hamein |humein |मुझे |हमें )?$THING(?: abhi| अभी)? (?:ki (?:zaroorat|zarurat|jarurat|jaroorat) nahi(?:n)?(?: hai| ab| abhi)?|की (?:ज़रूरत|जरूरत) नहीं(?: है)?|(?:nahi|nahin|नहीं|नही) (?:chahiye|chahie|chaiye|चाहिए|चाहिये))$", opt)

    /** Said about the song playing now: on to the next one, and certainly not into the favourites. */
    private val DISLIKE = Regex("\\b(?:don'?t|don t|do not|didn'?t|never) (?:really |even )?(?:like|love|want) (?:this|that) (?:song|track|music)\\b|\\b(?:hate|dislike|can'?t stand|sick of|change) (?:this|that) (?:song|track|music)\\b|" +
        "(?:\\bthis|\\byeh?|\\byah|ये|यह) (?:song|track|ga+na|गाना|सॉन्ग) (?:(?:is |mujhe |मुझे |bilkul )*(?:a[ch]+a|pasand|good|अच्छा|पसंद) (?:nahi|nahin|नहीं|नही)|(?:is |bahut |बहुत )*(?:not good|bad|awful|boring|bakwa+s|beka+r|terrible|बकवास|बेकार|बोरिंग))", opt)
    private val RAIN_OVER = Regex("^(?:(?:oh|look|good|okay|finally|i think|looks like|seems like) )*(?:(?:the )?rain(?:'s| has| is)?(?: finally)? (?:stopped|over|gone)|it(?:'s| s| has)?(?: finally)? stopped raining|" +
        "(?:baa?rish|बारिश) (?:ruk ga(?:yi|i)|band ho ga(?:yi|i)|khatam|tham ga(?:yi|i)|रुक गई|रुक गयी|बंद हो गई|थम गई|खत्म)(?: hai| है| ho ga(?:yi|i))?)(?: now)?$", opt)
    private val ROAD_DARK = Regex("(?:\\b(?:road|highway|raa?sta|sadak)\\b|सड़क|रोड|रास्ता).*(?:\\bdark\\b|\\bandhera\\b|अंधेरा|अँधेरा)", opt)
    private val TOO_QUIET = Regex("^(?:(?:it'?s |it is |it s )?(?:way |far |so |a bit )?too quiet(?: in here| here)?(?: (?:please )?(?:put|play) (?:something|some music|a song)(?: on)?)?|(?:please )?put (?:something|some music|some songs|a song) on|(?:please )?put on something|(?:mujhe |मुझे )?(?:ga+na|gaane|music|गाना|गाने|म्यूज़िक|म्यूजिक) (?:chahiye|chahie|sunna hai|चाहिए|सुनना है))$", opt)
    private val FIND_CHARGER = Regex("(?:low|kam|khatam|empty|down|कम|खत्म|ख़त्म)\\b.*(?:(?:\\bcharger|\\bcharging station|\\bcharge point|चार्जर|चार्जिंग स्टेशन) (?:dikhao|dikha do|dhoo?n?dh?o|batao|le chalo|kahan hai|दिखाओ|दिखा दो|ढूंढो|ढूँढो|बताओ|ले चलो|कहाँ है|कहां है)|\\b(?:find|show|take|get|need)\\b.*\\b(?:charger|charging station|charge point))$", opt)
    private val KIDS = Regex("\\b(?:kids?|child|children|baby|bach?ch?e|bach?ch?on)\\b|बच्चे|बच्चों", opt)
    private val LOCK_REAR = Regex("\\block\\b.*\\b(?:rear|back) doors?\\b|(?:pee?che|pichh?l[aei]|पीछे|पिछल[ाीे]).*(?:door|darwaz|दरवाज़|दरवाज|gate|गेट).*(?:\\block\\b|(?<!अन)लॉक)", opt)
    /** "Make sure the back doors can't be opened from inside". */
    private val FROM_INSIDE = Regex("(?:rear|back) doors?.*(?:can'?t|cannot|can not|don'?t|won'?t|not) (?:be )?open\\w*.*inside|(?:pee?che|pichh?l[aei]|पीछे|पिछल[ाीे]).*(?:door|darwaz|दरवाज|gate|गेट).*(?:andar|अंदर) se.*(?:na|nahi|nahin|ना|न|नहीं) (?:khul|khol|खुल|खोल)", opt)
    private val MASSAGE = Regex("massag|maalish|malish|vibrat|मसाज|मालिश|वाइब्रे", opt)
    private val WARMING = Regex("garmahat|गर्माहट|\\bheat(?:er|ing)?\\b|हीट", opt)
    /** "Don't let the outside air in", "bahar ki hawa mat aane do", "no outside air": keep the cabin's own air. */
    private val NO_OUTSIDE = Regex("\\b(?:don'?t|don t|do not|stop|block|cut|shut|close|no|not|never|keep)\\b(?: \\S+){0,3} (?:outside|outdoor|fresh) air\\b(?!.*\\bon\\b)|\\b(?:outside|fresh) air(?: intake)? (?:off|band|bandh|rok\\w*|out)\\b|\\bband (?:karo|kar do|kardo) (?:the )?(?:outside|fresh) air|\\b(?:bahar|baahar) (?:ki|ka|wali) (?:hawa|air|dhool|smell|badboo)(?: \\S+){0,2} (?:mat|nahi|nahin|na|band|rok\\w*)\\b|बाहर (?:की|वाली) (?:हवा|धूल|बदबू)(?: \\S+){0,2} (?:मत|नहीं|न|बंद|रोक\\S*)", opt)

    /** "Don't charge past 80", "charge it only till 70", "80 percent pe charging rok dena": a limit, not a refusal. */
    private val CAP = Regex("\\b(?:don'?t|don t|do not|never)(?: let it)? charge (?:it |the car |the battery )?(?:past|beyond|over|above|more than|after)\\b|\\b(?:charge|charging) (?:it |the car |the battery )?(?:only )?(?:till|until|up ?to|to)(?: only)? \\S+|" +
        "\\b(?:\\d+|[a-z]+) (?:percent|per cent|%|pratishat)? ?(?:pe|par|tak|ke baad) (?:hi )?(?:charging |charge )?(?:rok|band|stop|charge)|\\bstop (?:the )?charging (?:at|when it (?:hits|reaches|gets to))\\b|(?:प्रतिशत|परसेंट) (?:पर|तक|पे) (?:ही )?(?:चार्ज|चार्जिंग|रोक|बंद)", opt)
    fun isCap(f: String): Boolean = CAP.containsMatchIn(f) && Regex("charg|चार्ज", opt).containsMatchIn(f) && Regex("\\d|percent|per cent|%|प्रतिशत|परसेंट|seventy|eighty|ninety|sixty|fifty|sattar|assi|nabbe").containsMatchIn(f)
    private val NAV_DROP = Regex("\\b(?:forget|drop|ditch|lose|cancel|stop|end|quit|(?:don'?t|don t|do not) need)(?: about)? (?:the |my |any |these |this |that )?(?:directions?|navigation|nav|route|guidance|trip guidance)\\b", opt)
    fun keepsAirOut(f: String): Boolean = NO_OUTSIDE.containsMatchIn(f)
    fun isNavDrop(f: String): Boolean = NAV_DROP.containsMatchIn(f)

    // ---------------------------------------------------------------- where the music comes from, and where in the song
    private const val PLAYS = "\\b(?:play|put on|listen|hear|switch|select|use|change|move|chala\\w*|baja\\w*|laga\\w*|suna\\w*|sunn?[aieo]\\w*|music|songs?|audio|gaan[aei]|gan[ae])\\b|चला|बजा|लगा|सुन|गान|म्यूज़िक|म्यूजिक|ऑडियो"
    private val PLAYS_IT = Regex(PLAYS, opt)
    private val STICK = Regex("\\b(?:pen ?drive|usb(?: stick| drive)?|thumb ?drive|flash ?drive|memory (?:stick|card))\\b|पेन ?ड्राइव|यूएसबी", opt)
    private val ONLINE = Regex("\\b(?:online (?:wal[aei] )?(?:music|songs?|gaan[aei]|gan[ae])|(?:music|songs?|gaan[aei]|gan[ae]) online|(?:from|over|off) the (?:internet|net|web)|(?:internet|net) (?:se|wal[aei]))\\b|ऑनलाइन (?:वाल[ाेी] )?(?:गान|म्यूज़?िक)|इंटरनेट (?:से|वाल[ाेी])", opt)
    private val PODCAST = Regex("\\bpodcasts?\\b|पॉडकास्ट", opt)
    /** What may stand around "podcast" without naming one. */
    private val NO_TITLE = Regex("\\b(?:i|i'?d|feel|like|love|want|to|hear|listen|play|put|on|start|select|switch|a|an|the|some|any|my|instead|of|not|rather|than|music|songs?|gaan[aei]|gan[ae]|nahi|nahin|mat|ab|abhi|please|now|me|for|let'?s|can|we|you|do|de|dijiye|chala\\w*|baja\\w*|laga\\w*|suna\\w*|sunn?[aieo]\\w*|hai|mujhe|koi|ek|kuch|zara|bhai|yaar|to|activate|over|in|car|while|drive|driving|podcasts?|ki|jagah|ke|badle)\\b|पॉडकास्ट|गान[ाेी]|नहीं|चला\\S*|बजा\\S*|लगा\\S*|सुना\\S*|सुनन?[ाीे]|दो|है|मुझे|कोई|एक|कुछ|अब|की|के|जगह|बदले|दीजिए|म्यूज़?िक", opt)
    /** "Play what's on my pen drive", "online wale gaane chalao", "gaana nahi, podcast laga do": the source, not a song title. */
    fun source(said: String): Parse? {
        val s = Text.fold(said).lowercase().replace(Regex("[?!.,]"), " ").replace(Regex("\\s+"), " ").trim()
        if (!PLAYS_IT.containsMatchIn(s) || Regex("\\bcharg|चार्ज").containsMatchIn(s)) return null
        // "From the internet, not the pen drive": what is turned down doesn't count.
        val x = s.replace(Regex("\\b(?:not|instead of|rather than) (?:the |my |from |from the )*(?:pen ?drive|usb|internet|online|bluetooth|podcasts?)\\b|\\b(?:pen ?drive|usb|internet|online|bluetooth|podcasts?) (?:se |wal[aei] )?(?:nahi|nahin|mat)\\b"), " ")
        return when {
            Regex("\\bbluetooth\\b|ब्लूटूथ", opt).containsMatchIn(x) && !Regex("\\b(?:connect|pair|disconnect|jod\\w*|headphones?|settings?|turn|on|off)\\b|कनेक्ट|जोड़|पेयर", opt).containsMatchIn(x) -> Parse("media.source.bluetooth")
            STICK.containsMatchIn(x) -> Parse("media.source.usb")
            ONLINE.containsMatchIn(x) && !Regex("\\b(?:by|called|named)\\b").containsMatchIn(x) -> Parse("media.source.stream")
            PODCAST.containsMatchIn(x) && NO_TITLE.replace(x, " ").isBlank() -> Parse("media.source.podcast")
            else -> null
        }
    }
    private const val SPAN = "(?:\\S+ )?(?:\\d+|[a-z]+|[\\u0900-\\u097f]+)(?: |:)?(?:minutes?|mins?|minat|seconds?|secs?|मिनट|सेकंड|सेकेंड|\\d{2}\\b)"
    private val POINT = Regex("\\b(?:to|at|from) $SPAN|$SPAN(?: (?:aur |and )?\\S+(?: (?:seconds?|secs?|सेकंड|सेकेंड))?)? (?:mark|par|pe|pr|se|पर|पे|से)(?!\\S)", opt)
    private val STEP = Regex("$SPAN (?:aage|forward|ahead|back\\w*|peeche|आगे|पीछे)(?!\\S)|\\b(?:skip|jump|go|move|fast)(?: ?forward| ahead| back(?:wards?)?)?(?: by)? $SPAN|\\b(?:rewind|forward)\\b.*$SPAN", opt)
    private val SONG = Regex("\\b(?:song|track|music|gaan[aei]|gan[ae]|podcast|audio)\\b|गान|म्यूज़?िक|ट्रैक|पॉडकास्ट", opt)
    private val SEEKS = Regex("\\b(?:seek|scrub|rewind|fast ?forward|(?:jump|skip|go|move)(?: straight| ahead| back| forward)* (?:to|by|\\d))\\b|\\bskip (?:ahead|forward|back)\\b", opt)
    /** "Gaana 1 minute 30 second par le jao", "jump to one minute thirty in this song": a point in the song, not a timer. */
    fun seek(said: String): Parse? {
        val s = Text.fold(said).lowercase().replace(Regex("[?!.,]"), " ").replace(Regex("\\s+"), " ").trim()
        if (!SONG.containsMatchIn(s) && !SEEKS.containsMatchIn(s) || Regex("\\b(?:pause|mute|volume|remind|timer|alarm|later|baad|band|off|route|navigation|station|exit)\\b|बाद|बंद").containsMatchIn(s)) return null
        if (Regex("\\b(?:start|shuru|beginning|shuruaat)\\w*\\b (?:se|over)|\\bfrom the (?:start|beginning|top)\\b|शुरू से|शुरुआत से").containsMatchIn(s) && SONG.containsMatchIn(s)) return Parse("media.content.seek", slots = mapOf("at" to "0"))
        val v = Moments.seconds(said) ?: return null
        if (STEP.containsMatchIn(s) && !Regex("\\b(?:to|at)\\b|(?: par| pe| पर)(?: |$)").containsMatchIn(s))
            return Parse("media.content.seek", slots = mapOf("by" to "${if (Regex("\\b(?:back\\w*|peeche|rewind)\\b|पीछे").containsMatchIn(s)) -v else v}"))
        return if (POINT.containsMatchIn(s)) Parse("media.content.seek", slots = mapOf("at" to "$v")) else null
    }

    private val ADD_STOP = listOf(
        Regex("^(?:please )?(?:add|put|include|insert) (?:a (?:quick )?stop (?:at|for|in) )?(.+?) (?:as|to|in|into|on) (?:a |an |my |the |our )?(?:extra |next |quick )?(?:stop(?:over)?|route|way|trip|journey)$", opt),
        Regex("^(?:zara |please )?(.+?) (?:ko |को )?(?:(?:ek |एक )?(?:stop|stopover|स्टॉप) (?:mein |me |par |ki tarah |में |पर )?|(?:raste|route|रास्ते|रूट) (?:mein |me |में ))(?:bhi |भी )?(?:add|jod\\w*|daal\\w*|dal\\w*|laga\\w*|जोड़\\S*|जोड\\S*|डाल\\S*|ऐड|एड).*$", opt),
        Regex("^(?:raste|route|रास्ते|रूट) (?:mein|me|में) (?:ek stop |एक स्टॉप )?(.+?) (?:ko |को )?(?:bhi |भी )?(?:add|jod\\w*|daal\\w*|dal\\w*|जोड़\\S*|जोड\\S*|डाल\\S*).*$", opt))
    fun addStop(said: String): Parse? {
        val s = Text.fold(said).replace(Regex("[?!.,]"), " ").replace(Regex("\\s+"), " ").trim()
        for (re in ADD_STOP) { val x = re.matchEntire(s)?.groupValues?.get(1)?.trim() ?: continue
            if (x.isBlank() || x.split(' ').size > 5 || Names.noPlace(x) || Regex("^(?:a|an|one|ek|another|aur|और|एक|this|that|it|ye|yeh|wo|यह|वह|(?:a |one |ek )?(?:stop|note|reminder|song).*)$", opt).matches(x)) continue
            return Parse("ivi.add_stop", slots = mapOf("place" to Names.tidy(x))) }
        return null
    }

    /** Everyday wishes that name the thing without naming the command. */
    private val WISHES = listOf(
        "\\b(?:park\\w*|reversing)\\b.{0,24}\\b(?:distances?|gap|how (?:close|far|near)|kitna (?:paas|door|gap)|kitni (?:jagah|door))\\b|पार्क.{0,20}(?:गैप|कितना पास|कितनी जगह|कितनी दूर)" to "camera.view.parking",
        "^(?!.*(?:\\b(?:rok\\w*|band|stop|off)\\b|रोक|बंद)).*\\b(?:prepare|ready|warm up|heat up|pre ?heat)\\b.{0,12}\\bbattery\\b|^(?!.*\\b(?:rok\\w*|band|stop|off)\\b).*\\bbattery (?:ko )?(?:taiyaa?r|garam|warm|ready)\\b|^(?!.*(?:रोक|बंद)).*बैटरी (?:को )?(?:तैयार|गरम|गर्म)" to "ev.precondition.on",
        "\\b(?:rear|back|peeche ki|peeche wali|pichhli) (?:screen|display|tv)\\b|(?:पीछे|पिछली) (?:की |वाली )?स्क्रीन" to "media.app.rear_screen",
        "\\b(?:lower back|lumbar|kamar)\\b.*\\b(?:support|seat|percent)\\b|\\bseat\\b.*\\b(?:lower back|lumbar|kamar)\\b|कमर.*(?:सपोर्ट|सीट)" to "seat.lumbar.set",
        "\\b(?:screen|display|theme|background)\\b.*\\b(?:make it (?:black|dark)|kaal[aie]|black kar\\w*|dark kar\\w*)\\b|\\b(?:black|dark) (?:background|backgrounds|mode|theme)\\b|(?:स्क्रीन|डिस्प्ले).*(?:काल[ाी]|डार्क)" to "ui.dark",
        "\\b(?:screen|display|theme|background)\\b.*\\b(?:make it (?:white|light|bright)|safed|white kar\\w*)\\b|\\b(?:white|light) (?:screen|background|display|mode)\\b|(?:स्क्रीन|डिस्प्ले).*सफ़?ेद" to "ui.light",
        "\\b(?:the )?wash is (?:over|done|finished)\\b|\\b(?:gaadi|gadi|car) (?:dhul ga\\w+|dhul chuk\\w*|is washed)\\b|गाड़ी धुल (?:गई|गयी|चुकी)" to "security.carwash.off",
        "\\b(?:clean|purify|freshen) (?:up )?the (?:cabin |inside )?air\\b|\\bhawa (?:ko )?(?:saaf|saf|clean) (?:kar\\w*|do)\\b|\\bair smells\\b.*\\bclean\\b|हवा (?:को )?साफ़? कर" to "hvac.air_purifier.on",
        "\\b(?:silencer|exhaust)\\b.*\\b(?:view|picture|model|show|look|dikha\\w*)\\b|\\b(?:show|view|look at|see)\\b.*\\b(?:silencer|exhaust)\\b|(?:साइलेंसर|एग्जॉस्ट).*(?:व्यू|दिखा)" to "ice.view.exhaust_view",
        "\\b(?:power|energy|bijli|electricity)\\b.{0,20}\\b(?:moving|flowing|going|flow|kaise ja|kahan ja|kidhar ja)\\w*\\b|\\bbattery se motor\\b|बैटरी से मोटर|(?:बिजली|पावर).{0,10}(?:कहाँ|कहां|कैसे|किधर) जा" to "ev.view.energy_flow",
        "\\b(?:sunset|evening sun\\w*|evening light|shaam (?:ke|ki|jais\\w*)(?: \\w+)* (?:light|suraj))\\b|\\bsuraj jais\\w* light\\b|(?:शाम|सूरज|सनसेट).{0,16}लाइट" to "cabin.theme.sunset",
        "\\b(?:calm\\w*|relax\\w*|sooth\\w*|shaant|shant|sukoon)\\b.{0,20}\\b(?:lights?|lighting|theme)\\b|(?:शांत|सुकून|रिलैक्स).{0,16}लाइट" to "cabin.theme.relax",
        "\\b(?:sea|ocean|samundar|samudra)\\b.{0,24}\\b(?:lights?|theme|feel)\\b|(?:समुद्र|समंदर|ओशन).{0,16}(?:लाइट|थीम)" to "cabin.theme.ocean",
        "\\b(?:lights?|lighting|theme|colou?rs?)\\b.{0,24}\\b(?:i (?:made|set up|created|chose)|(?:maine|khud|meri) (?:khud )?(?:banay\\w*|set k\\w*))\\b|\\bmeri banay\\w* (?:hui )?(?:light|theme)\\b|(?:मेरी|मैंने|खुद) (?:खुद )?बनाई.{0,10}(?:लाइट|थीम)|(?:लाइट|थीम).{0,16}(?:मैंने|खुद) (?:खुद )?बनाई" to "cabin.theme.custom",
        "\\b(?:run|power|chala\\w*|use)\\b.{0,30}\\b(?:fridge|kettle|laptop|tv|drill|grinder|cooler|heater|camping)\\b.{0,24}\\b(?:car|gaadi|gadi)\\b|\\b(?:car|gaadi|gadi) se (?:fridge|kettle|laptop|tv|drill|bijli|bahar)\\b|गाड़ी से (?:फ्रिज|लैपटॉप|टीवी|केतली|बिजली)" to "ev.v2l.on",
        "\\b(?:charg\\w*)\\b.{0,20}\\b(?:at night|overnight|off ?peak|when (?:power|electricity) is cheap)\\b|\\braat (?:ko|mein|me)\\b.{0,24}\\bcharg\\w*|रात (?:को|में).{0,20}चार्ज" to "ev.schedule.on",
        "\\bseat (?:ko )?(?:thod[ai] )?(?:uthao|utha do|utha dijiye)\\b|सीट (?:को )?(?:थोड़ी )?उठा" to "seat.raise",
        "\\b(?:seat|gadd[ae]|cushion)\\b.*\\b(?:gadd[ae]|cushion|base)\\b.*\\b(?:degrees?|tilt|jhuka\\w*)\\b|(?:गद्द[ाे]).*(?:डिग्री|झुका)" to "seat.tilt.set",
        "\\b(?:take me|le chalo)\\b.*\\b(?:service|repair) (?:the |my )?(?:car|gaadi)\\b" to "ivi.service",
        "^(?:so |hey |gem )?are you (?:a |an |really |actually )*(?:robot|human|person|real|ai|machine|computer|bot|alive)\\b" to "assistant.identity",
        "\\b(?:push|move|slide|put|scoot) me (?:further |a (?:bit|little) )?back\\b" to "seat.back", "\\b(?:push|move|slide|bring|scoot) me (?:a (?:bit|little) )?(?:forward|closer|nearer|up front)\\b" to "seat.forward",
        "\\bcharging (?:ka |ki |wala )?(?:schedule|timer|time table)\\b.*\\b(?:hata\\w*|band|bandh|cancel|off|remove|delete|clear)\\b|\\b(?:cancel|remove|delete|clear|turn off|stop) (?:the |my )?(?:charging schedule|scheduled charging|charging timer)\\b|चार्जिंग (?:का |की )?(?:शेड्यूल|टाइमर).*(?:हटा|बंद|कैंसल|रद्द)" to "ev.schedule.off",
        "\\bba(?:c+h+)+[aeo]n? ke liye (?:\\w+ )?lock\\b(?! ?screen)|\\block\\b.{0,20}\\bfor (?:the |my )?(?:kids|children|child|baby)\\b|बच्चों के लिए (?:\\S+ )?लॉक" to "body.child_lock.on",
        "\\b(?:want to|wanna|like to|let'?s|feel like|let me|can we|can i)\\b.{0,14}\\bwatch(?:ing)? (?:a |an |the |some )?(?:\\w+ )?(?:movies?|films?|videos?|shows?|series)\\b|\\b(?:movie|film|picture|video|web series|serial) (?:dekhn[aei] (?:hai|he|chahiye|thi)|dekhte hai\\w*|dekhein|laga (?:do|de|dijiye)|chala (?:do|de|dijiye))\\b|(?:मूवी|फ़?िल्म|वीडियो) (?:देखन[ाीे] (?:है|चाहिए)|देखते हैं|लगा दो|चला दो)" to "media.app.video",
        "\\bplay (?:a |an |some |the )?(?:video |computer |car )?games?\\b|\\bgames? (?:khel\\w*|chala\\w*|laga\\w*|khol\\w*)\\b|गेम (?:खेल|चला|लगा|खोल)" to "media.app.arcade",
        "\\b(?:into|entering|going (?:in|through|to|into)|about to (?:enter|go into)|at|andar|mein ja rah\\w*|ja rah\\w*|karwan\\w*) (?:a |the )?.{0,12}\\bcar ?wash\\b(?!.*\\b(?:find|nearest|where)\\b)|\\bcar ?wash (?:mein |me |ke (?:andar|liye) )?(?:ja rah\\w*|jaa rah\\w*|jaane wal\\w*|karwan\\w*)\\b" to "security.carwash.on",
        "\\b(?:out of|left|leaving|done with|finished|through) (?:with )?(?:a |the )?car ?wash\\b|\\bcar ?wash (?:is )?(?:over|done|finished|ho gay[ai]|khatam|se (?:bahar|nikal)\\w*)\\b" to "security.carwash.off",
        "\\b(?:head|sir|sar|hair) (?:is |is almost |almost |keeps )?(?:touch\\w*|hit\\w*|brush\\w*|against|lag|chhat|roof)\\b.{0,24}\\b(?:down|lower|neeche|niche|kam)\\b" to "seat.lower",
        "\\b(?:lift|raise|pump|jack|bring) me up\\b|\\b(?:see|look) over the (?:steering |bonnet|hood|wheel|dash)\\w*" to "seat.raise",
        "\\bseat\\b.{0,20}\\b(?:the way (?:i|it)|like (?:i had it|before)|my usual|how i like|jais[aei] (?:mujhe|main|pehle|hamesha))\\b" to "seat.memory.recall",
        "\\b(?:where|kahan|kaha|kidhar)\\b.{0,40}\\b(?:servic\\w*|repair\\w*|theek kar\\w*)\\b|\\b(?:servic\\w*|repair)\\b.{0,16}\\b(?:kahan|kaha|kidhar)\\b|सर्विस(?:िंग)? कहाँ|सर्विस(?:िंग)? कहां|कहाँ.{0,20}(?:सर्विस|ठीक करव)" to "ivi.service",
    ).map { (r, i) -> Regex(Text.pattern(r), opt) to i }
    /** Said with a "no" or a "forget" in it, and still a wish. */
    private val WISHES_WITH_NO = listOf(
        "\\b(?:private|personal|niji)\\b.{0,24}\\b(?:mat dikha\\w*|chhupa\\w*|chupa\\w*|hide|hidden)\\b|\\b(?:hide|don'?t show|do not show|cover)\\b.{0,16}\\b(?:private|personal|my messages|my stuff)\\b|(?:प्राइवेट|निजी|पर्सनल).{0,20}(?:मत दिखा|छुपा|छिपा)" to "security.privacy.on",
        "\\b(?:forget|forgot) to lock\\b.*\\b(?:do it|lock it|yourself|when|whenever)\\b|\\block karna bhool\\w*.*\\b(?:jaate|jaane|khud|lock)\\b|लॉक करना भूल.*(?:जाते|जाने|खुद|लॉक)" to "body.walkaway_lock.on",
    ).map { (r, i) -> Regex(Text.pattern(r), opt) to i }
    private val READ_LIGHT = Regex(Text.pattern("\\b(?:read|reading|padhn\\w*|padh\\w*)\\b.*\\b(?:lights?|lamp)\\b.*\\b(?:on|jala\\w*|chalu|laga\\w*)\\b|\\b(?:light|lamp)\\b.{0,20}\\bto read\\b|पढ़न.*लाइट.*(?:जला|चालू|लगा)"), opt)
    private fun wishes(said: String): Parse? { val s = Text.fold(said).lowercase().replace(Regex("[?!.,;।]"), " ").replace(Regex("\\s+"), " ").trim()
        WISHES_WITH_NO.firstOrNull { it.first.containsMatchIn(s) }?.let { return Parse(it.second) }
        if (READ_LIGHT.containsMatchIn(s) && !Regex("\\b(?:off|band|bujha\\w*|don'?t|mat)\\b|बंद|बुझा|मत").containsMatchIn(s)) return Parse(if (Sense.theirs(s)) "cabin.light.pass_read.on" else "cabin.light.driver_read.on")
        if (Regex("\\b(?:don'?t|do not|not|mat|nahi|kal|yesterday|last|remind|note|save|saved|yaad)\\b|मत|नहीं|याद|कल").containsMatchIn(s)) return null
        val to = WISHES.firstOrNull { it.first.containsMatchIn(s) }?.second ?: return null
        // The full command says which seat, which flow or which reading; the catalogue knows those better.
        if (to.startsWith("seat.") && Regex("\\b(?:driver|passenger)\\b|ड्राइवर|पैसेंजर|यात्री").containsMatchIn(s) || Regex("\\bhybrid\\b|हाइब्रिड|\\btemperature\\b|तापमान").containsMatchIn(s)) return null
        return Parse(to) }
    /** "Har 5 second mein wiper chalao": how often, not when. */
    private val EVERY = Regex("\\b(?:every|each|har) (?:\\S+ )?(?:\\d+|\\w+) (?:seconds?|secs?)\\b|हर \\S+ (?:सेकंड|सेकेंड)", opt)
    private val NOW_AND_THEN = Regex("\\b(?:once in a while|(?:every )?now and then|now and again|occasionally|from time to time|ruk[ -]?ruk)\\b|रुक[ -]?रुक", opt)
    private val WIPER = Regex("\\bwip(?:e|er|ers|ing)\\b|वाइपर", opt)
    fun early(n: Normalized): Parse? {
        if (EVERY.containsMatchIn(n.raw) && WIPER.containsMatchIn(n.raw)) return Parse("wiper.interval.set")
        if (NOW_AND_THEN.containsMatchIn(n.raw) && WIPER.containsMatchIn(n.raw)) return Parse(if (Sense.behind(n.raw)) "wiper.rear.intermittent" else "wiper.front.intermittent")
        wishes(n.raw)?.let { return it }
        source(n.raw)?.let { return it }; seek(n.raw)?.let { return it }; addStop(n.raw)?.let { return it }
        val s = TRAILING_POLITE.replace(n.light, "").ifBlank { n.light }
        if (Regex("\\b(?:what|how|why|kya|kyun|kaise)\\b|क्या|क्यों|कैसे").containsMatchIn(s)) return null
        val massage = MASSAGE.containsMatchIn(s)
        return when {
            KIDS.containsMatchIn(s) && LOCK_REAR.containsMatchIn(s) || FROM_INSIDE.containsMatchIn(s) -> Parse("body.child_lock.on")
            NO_OUTSIDE.containsMatchIn(s) -> Parse("hvac.recirc.on")
            Regex("\\bseat\\b.* (?:to|towards?) (?:the )?(?:rear|back)(?: side)?\\b", opt).containsMatchIn(s) && !Regex("\\b(?:rear|back) seat|normal|before|usual|saved", opt).containsMatchIn(s) -> Parse("seat.back", zone = if (Regex("passenger", opt).containsMatchIn(s)) "passenger" else "driver")
            massage && (SEAT_COLD.containsMatchIn(s) || SEAT_TOO_HOT.containsMatchIn(s)) -> null
            SEAT_TOO_HOT.containsMatchIn(s) && !WARMING.containsMatchIn(s) && !Regex("\\b(?:rear|back seat|peeche|pichl\\w*)\\b|पीछे|पिछल", opt).containsMatchIn(s) -> Parse("seat.vent.on", zone = "driver")
            WHEEL_COLD.containsMatchIn(s) -> Parse("steering.heat.on")
            SEAT_COLD.containsMatchIn(s) -> Parse("seat.heat.on", zone = if (Regex("\\b(?:passenger|her|his)\\b", opt).containsMatchIn(s)) "passenger" else "driver")
            Regex("\\bmake it (?:\\S+ )?(?:freezing|ice cold|icy|chilly|cold|cool)\\b", opt).containsMatchIn(s) && n.quantities.isEmpty() -> Parse("hvac.relative.cooler")
            // "Feet are freezing, send the air down", "make it 25, I'm freezing": the request says more than the complaint.
            // "It's freezing, blast the heat as high as it goes" says exactly what it wants.
            SHIVER.containsMatchIn(s) && !Regex("\\b(?:blast|full|max\\w*|as high as|poor[ai]|all the way)\\b|पूर[ाी]|फुल", opt).containsMatchIn(s) && n.quantities.isEmpty() && !Regex("\\b(?:air|hawa|window|feet|foot|soles|toes|seat|steering)\\b|हवा|पैर|खिड़की", opt).containsMatchIn(s) -> Parse("comfort.cold")
            COOL_IT.matches(s) -> Parse("hvac.relative.cooler")
            DISLIKE.containsMatchIn(s) && s.length < 60 -> Parse("media.next")
            RAIN_OVER.matches(s) -> Parse("wiper.front.off")
            ROAD_DARK.containsMatchIn(s) -> Parse("light.auto_high.on")
            TOO_QUIET.matches(s) -> Parse("media.play")
            FIND_CHARGER.containsMatchIn(s) -> Parse("ivi.charge")
            isCap(s) && n.quantities.isNotEmpty() -> Parse("ev.limit.set")
            Regex("^(?:please )?(?:send|put|let)(?: it| this| them| him| her| the call| that)?(?: go)? (?:to|on) voice ?mail$", opt).matches(s) -> Parse("ivi.reject")
            Regex("^(?:please )?(?:end|finish|close|stop) (?:this|the|my) (?:conversation|phone call|call)(?: now| please)?$", opt).matches(s) -> Parse("ivi.hangup")
            Regex("^(?:please )?(?:pump|crank) it up$", opt).matches(s) -> Parse("media.volume_up")
            Regex("\\b(?:petrol|diesel|cng|fuel|tel) (?:bharwana|bharana|dalwana|bharwa lete|bharwa le|dalwa le|lena|bharwao)\\b|(?:पेट्रोल|डीज़ल|डीजल|सीएनजी|तेल) (?:भरवाना|भराना|डलवाना|भरवा)", opt).containsMatchIn(s) -> Parse("ivi.fuel")
            isNavDrop(s) && s.split(' ').size <= 12 -> Parse("ivi.stop")
            else -> null
        }
    }

    fun match(n: Normalized): Parse? {
        val s = TRAILING_POLITE.replace(n.light, "").ifBlank { n.light }
        // "Call someone", "text a contact": the who comes next.
        if (Regex("^(?:please )?(?:call|phone|ring|dial|make a call to) (?:a contact|someone|somebody|a friend|anyone|my contact)(?: for me| please)?$|^(?:kisi ko|किसी को) (?:call|phone|कॉल|फोन) (?:karo|करो|kar do|कर दो)$", opt).matches(s)) return Parse("ivi.call")
        if (Regex("^(?:please )?(?:text|message|msg|whatsapp|send a (?:message|text) to) (?:a contact|someone|somebody|a friend|anyone)$|^(?:send a (?:message|text))$|^(?:kisi ko|किसी को) (?:message|मैसेज) (?:bhejo|भेजो|karo|करो)$", opt).matches(s)) return Parse("ivi.send")
        if (Regex("^(?:(?:call|phone|कॉल|फोन|फ़ोन) (?:lift|utha|uthao|utha lo|utha do|receive|pick|उठाओ|उठा लो|उठा दो|रिसीव)(?: (?:karo|kar do|करो|कर दो|lo|लो))?|(?:pick up|answer|receive|take)(?: the| this)? (?:call|phone))$", opt).matches(s)) return Parse("ivi.answer")
        if (Regex("^(?:(?:call|phone|कॉल|फोन|फ़ोन) (?:khatam|khatm|khtm|kaat|kat|cut|band|end|खत्म|ख़त्म|काट|काटो|बंद)(?: (?:karo|kar do|do|करो|कर दो|दो|dijiye|कीजिए))?|cut it|cut the (?:call|phone)|end it|end the call now|kaat do|काट दो|disconnect(?: (?:it|the call))?)$", opt).matches(s)) return Parse("ivi.hangup")
        // ASR stutter: "open open the settings app app".
        if (Regex("\\b(\\S+) \\1\\b").containsMatchIn(s) && !Regex("\\b(?:bye|no|help|hello|hi)\\b").containsMatchIn(s)) {
            val d = s.replace(Regex("\\b(\\S+)( \\1\\b)+"), "$1")
            if (d != s) return match(Normalizer.normalize(d))
        }
        if (Regex("^(?:skip|no|don'?t need|dont need|not now)(?: the)? (?:navigation|nav|directions|route)(?: (?:for now|now|today|please|thanks))*$", opt).matches(s)) return Parse("dialog.confirm_no")
        if (Regex("^(?:eta|time|how long)(?: to| for| till) (?:home|ghar|work|office|the office|there|destination)$|(?:पहुंचने|पहुँचने|pahunchne) (?:में|mein|me) (?:कितने|कितना|kitne|kitna|kitni) (?:मिनट|समय|टाइम|minute|time|der)|(?:कितनी|kitni) (?:देर|der) (?:लगेगी|lagegi)", opt).containsMatchIn(s)) return Parse("ivi.eta")
        if (Regex("(?:^|\\b)(?:current position|current location|my position|where am i|where are we)\\b|(?:मैं|मेरे पास|हम) (?:कहां|कहाँ) (?:हूं|हूँ|हैं)|(?:main|mai|hum) (?:kahan|kaha) (?:hoon|hu|hain)", opt).containsMatchIn(s) && !Regex("\\b(?:send|share|bhej|tell (?:mom|dad|\\w+ )|to \\w+$)|भेज", opt).containsMatchIn(s.replace("tell me", ""))) return Parse("ivi.where")
        // "what do I have this afternoon", "आज का शेड्यूल बताओ", "who am I having dinner with": the calendar.
        if (!TO_SOMEONE.containsMatchIn(s)) if (Regex("\\b(?:what(?:'s| is| do i have)?(?: i have)? (?:planned|on|coming up|scheduled)|what do i have|planned today|plan(?:s)? (?:for )?(?:today|tonight|aaj)|(?:aaj|aaj raat|kal)(?: ka| ki)? (?:plan|schedule|program)|plan aaj|my (?:schedule|agenda|plans)|anything (?:important|planned|on) (?:today|tonight|tomorrow)|coming up today|having dinner with|dinner with whom|meeting kab|kya plan hai)\\b|शेड्यूल|कार्यक्रम|(?:डिनर|मीटिंग) (?:किसके|किस) |आज का प्लान|आज क्या है", opt).containsMatchIn(s) && !Regex("\\b(?:radio|music|song|ac|climate|seat|window)\\b", opt).containsMatchIn(s)) return Parse("ivi.calendar")
        if (Regex("^what(?:'s| is) (?:at|on at) \\d{1,2}(?::\\d{2})? ?(?:am|pm|a m|p m|o'clock)?$", opt).matches(s)) return Parse("ivi.calendar")
        if (Regex("^(?:cancel|cancel the|don't open the|dont open the) (?:frunk|front trunk|trunk|boot|dikki|sunroof|bonnet|hood|charge port|charge flap)$", opt).matches(s)) return Parse("dialog.negated")
        if (Regex("^(?:(?:gaadi|gadi|car) ki |गाड़ी की )?(?:gati|गति|स्पीड|speed)(?: (?:kya|क्या|kitni|कितनी))(?: (?:hai|है))?$", opt).matches(s)) return Parse("status.speed.get")
        if (Regex("^(?:please )?(?:be quiet|quiet please|stop talking|chup|chup raho|chup ho jao|चुप रहो|चुप हो जाओ|shut up)(?: (?:gem|please|now))*$", opt).matches(s)) return Parse("assistant.stop_speaking")
        if (Regex("\\b(?:i love (?:this|my|the) car|love this car|great car|nice car|you(?:'re| are) (?:great|awesome|the best|amazing)|good job|well done|shabash|बढ़िया)\\b", opt).containsMatchIn(s)) return Parse("assistant.thanks")
        if (Regex("\\b(?:do you|can you) (?:speak|understand|talk in) (?:hindi|english)\\b|(?:hindi|हिंदी) (?:aati|आती|samajh|समझ)", opt).containsMatchIn(s)) return Parse("assistant.identity")
        if (Regex("^(?:(?:gem|जेम) )?(?:आप|tum|aap|तुम) (?:मेरी|meri) (?:मदद|madad|help) (?:कर सकते|कर सकती|kar sakte|kar sakti)", opt).containsMatchIn(s) || Regex("^can you help me(?: please)?$", opt).matches(s)) return Parse("assistant.help")
        if (Regex("(?:badbu|badboo|बदबू|smell|smoke|dhool|dust|धूल|pollution)", opt).containsMatchIn(s) && Regex("\\b(?:outside|bahar|बाहर|road|traffic|truck|aa rahi|coming in|andar aa)\\b|आ रही", opt).containsMatchIn(s)) return Parse("hvac.recirc.on")
        if (Regex("\\b(?:stress|stressed|tension|anxious|tired of traffic|frustrated)\\b|तनाव|परेशान", opt).containsMatchIn(s) && !Regex("\\b(?:what|kya hai|meaning)\\b", opt).containsMatchIn(s)) return Parse("media.content.search", slots = mapOf("query" to "calm music", "kind" to "song"))
        return smallTalk(s) ?: comfort(s) ?: shareLocation(s) ?: recentCalls(s) ?: readNotifications(s) ?: reply(s) ?: sendMessage(s) ?: call(s)
            ?: nearby(s) ?: routeQuestion(s) ?: navigate(s) ?: mediaMode(s) ?: moodMusic(s) ?: play(n) ?: openApp(s)
    }

    /** "… dikhao zara", "… karo please", "… bhejo yaar": a trailing politeness word must not stop a rule matching. */
    private val TRAILING_POLITE = Regex("(?:\\s+(?:zara|jara|ज़रा|जरा|please|plz|pls|yaar|yar|यार|na|ना|thanks|thank you|thankyou|shukriya|धन्यवाद))+$", RegexOption.IGNORE_CASE)

    // ---------------------------------------------------------------- small talk
    private const val GW = "(?:hi|hii|hello|helo|hey|hey there|namaste|namaskar|नमस्ते|नमस्कार|हेलो|हैलो|हाय|good (?:morning|afternoon|evening)|सुप्रभात|suprabhat)"
    private val GREET = r("$GW(?: $GW)*(?: gem| जेम| ji| जी| there)?(?: kaise ho| कैसे हो| कैसी हो| how are you)?")
    private val HOWRU = r("(?:how are you|how are you doing|how is it going|how's it going|kaise ho|kaisi ho|kya haal hai|kya hal hai|कैसे हो|कैसी हो|तुम कैसी हो|तुम कैसे हो|क्या हाल है|aap kaise ho|aap kaisi ho)(?: gem)?")
    private val WHO = r("(?:who are you|what is your name|what's your name|whats your name|tum kaun ho|aap kaun ho|tumhara naam kya hai|aapka naam kya hai|तुम कौन हो|आप कौन हो|तुम्हारा नाम क्या है|आपका नाम क्या है|introduce yourself)")
    private val THANKS = r("(?:thank you|thanks|thanks a lot|thank you so much|thank you gem|thanks gem|shukriya|dhanyavaad|dhanyavad|धन्यवाद|शुक्रिया|थैंक यू|thank you very much)(?: gem| ji| जी)?")
    private val TIME = r("(?:what(?:'s| is) the time|what time is it|tell me the time|time kya hai|time kya hua hai|kitne baje hain|kitne baje|कितने बजे हैं|कितने बजे|समय क्या हुआ है|टाइम क्या है)")
    private val DATE = r("(?:what(?:'s| is) (?:the date|today's date|todays date)|which day is it(?: today)?|what day is it(?: today)?|aaj kya date hai|aaj kaunsa din hai|aaj kaun sa din hai|आज कौन सी तारीख है|आज कौन सा दिन है|आज क्या तारीख है)")
    private val JOKE = r("(?:tell me a joke|say something funny|(?:ek )?joke sunao|kuch funny bolo|एक चुटकुला सुनाओ|चुटकुला सुनाओ|कुछ (?:मजेदार|मज़ेदार|फनी) (?:सुनाओ|बताओ|सुना दो)|kuch (?:maz[ae]+dar|mazedaar) (?:sunao|batao)|joke batao)")
    private val BYE = r("(?:good ?night|shubh ratri|शुभ रात्रि|bye|goodbye|good bye|bye gem|bye bye|chalo bye|alvida|अलविदा|बाय|बाय जेम|see you)")

    private fun smallTalk(s: String): Parse? = when {
        GREET.matches(s) -> Parse("assistant.greet")
        HOWRU.matches(s) -> Parse("assistant.howareyou")
        WHO.matches(s) -> Parse("assistant.identity")
        THANKS.matches(s) -> Parse("assistant.thanks")
        TIME.matches(s) -> Parse("assistant.time")
        DATE.matches(s) -> Parse("assistant.date")
        JOKE.matches(s) -> Parse("assistant.joke")
        BYE.matches(s) -> Parse("assistant.bye")
        else -> null
    }

    private val COLD = Regex("^(?:it's|it is|its|it feels|feels)(?: so| very| too| really| quite| a bit| freezing)? (?:cold|chilly|freezing)(?: in here| inside| in the car)?$|^(?:bahut |बहुत )?(?:thand|ठंड) (?:hai|है)$|\\b(?:i am|i'm|im|i feel|feeling)\\b.*\\b(?:cold|chilly|freezing)\\b|(?:mujhe |मुझे )?(?:thand|thandi|ठंड|सर्दी|sardi) (?:lag rahi|lag raha|लग रही|लग रहा)", opt)
    private val STUFFY = Regex("^(?:it's|it is|its|it feels|feels)(?: so| very| too| really| quite| a bit| a little)? (?:stuffy|humid|muggy|suffocating)(?: in here| inside| in the car)?$|(?:ghutan|घुटन) (?:ho rahi|हो रही|lag rahi|लग रही)", opt)
    private val HOT = Regex("^(?:it's|it is|its|it feels|feels)(?: so| very| too| really| quite| a bit| boiling)? (?:hot|warm|boiling)(?: in here| inside| in the car)?$|^(?:bahut |बहुत )?(?:garmi|गर्मी|गरमी) (?:hai|है)$|\\b(?:i am|i'm|im|i feel|feeling)\\b.*\\b(?:hot|warm|sweating)\\b|(?:mujhe |मुझे )?(?:garmi|गर्मी|गरमी) (?:lag rahi|lag raha|लग रही|लग रहा|ho rahi|हो रही)", opt)
    private val TIRED = Regex("^(?:i am|i'm|im|i feel|feeling|getting)(?: so| very| really| a bit| a little)? (?:tired|sleepy|drowsy|exhausted)\\b|^(?:mujhe |मुझे )?(?:neend|नींद) (?:aa rahi|आ रही)|^(?:i can't|i cannot|cant) keep my eyes open|^(?:main |मैं )?thak (?:gaya|gayi) (?:hoon|hu|hun)|^(?:मैं )?थक (?:गया|गई) (?:हूँ|हूं)", opt)
    private val NEED_STOP = Regex("^(?:i (?:need|want)|i'd like|i would like|let's get|get me)(?: a| some| an)? (coffee|tea|chai|restroom|toilet|washroom|bathroom|break|rest stop|atm|pharmacy|medicine|hospital|doctor)(?: please| now)?$|^(coffee|chai|tea|toilet|washroom) (?:chahiye|चाहिए|peena hai|jana hai)$", opt)
    private val EVERYTHING_OFF = Regex("^(?:please )?(?:turn|switch|shut) (?:off )?(?:everything|it all|all of it)(?: off)?$|^(?:sab|sab kuch|सब|सब कुछ) (?:band|बंद) (?:karo|kar do|करो|कर दो)$", opt)
    private val NOT_NOW = Regex("^(?:not now|later|maybe later|no thanks|no thank you|nothing|nothing else|that's all|thats all|that's it|abhi nahi|abhi nahin|अभी नहीं|baad mein|बाद में|kuch nahi|कुछ नहीं|bas|बस)$", opt)
    // Everyday phrasings for controls the catalogue has, said the way drivers say them.
    private val REAR_DEMIST = Regex("^(?:please )?(?:clear|defog|demist|defrost|unfog)(?: up)? (?:the |my )?(?:rear|back) (?:window|windscreen|windshield|glass)$|^i (?:can't|cannot|cant) see (?:out (?:of )?)?(?:the |my )?(?:rear|back)(?: window| windscreen| windshield)?$|^(?:the )?(?:rear|back) (?:window|windscreen|windshield|glass) is (?:all )?(?:fogg(?:ed|y)|misted|steamed)(?: up)?$|^(?:peeche|पीछे) (?:ka |wala |का |वाला )?(?:sheesha|शीशा) (?:saaf|साफ) (?:karo|करो)$", opt)
    private val FRONT_DEMIST = Regex("^i (?:can't|cannot|cant) see (?:out (?:of )?)?(?:the |my )?(?:front|windscreen|windshield|front window)?$|^(?:the )?(?:windscreen|windshield|front window|glass) is (?:all )?(?:fogg(?:ed|y)|misted|steamed)(?: up)?$|^(?:sheesha|शीशा) (?:dhundhla|dhundla|धुंधला) (?:ho gaya|हो गया)", opt)
    private val AIR_FEET = Regex("^(?:please )?(?:put|blow|send|point|direct|move)(?: the)? (?:heat|heater|air|warm air|airflow|vents?) (?:on|to|at|towards) (?:my |the )?(?:feet|legs|footwell|floor)$|^(?:air|heat) (?:to|on) (?:my |the )?feet$|(?:pairon|pairo|पैरों) (?:par|pe|ki taraf|पर|की तरफ़) (?:hawa|हवा)", opt)
    private val AIR_FACE = Regex("^(?:please )?(?:put|blow|send|point|direct|move)(?: the)? (?:air|cold air|cool air|airflow|vents?|ac) (?:on|to|at|towards) (?:my |the )?(?:face|chest|body|upper body)$|^air (?:to|on) (?:my )?face$|(?:chehre|chehra|चेहरे) (?:par|pe|ki taraf|पर|की तरफ़) (?:hawa|हवा)", opt)
    private val SYNC_ON = Regex("^(?:please )?(?:sync|synchroni[sz]e|link|match)(?: up)? (?:the |both )?(?:temperatures?|temps?|climate|sides|zones)(?: on)?$|^(?:same|one) temperature (?:for|on) (?:both sides|everyone|all)$|^(?:turn |switch )?(?:on )?(?:temperature |climate )?sync(?: on)?$", opt)
    private val SYNC_OFF = Regex("^(?:please )?(?:unsync|un-sync|unlink|separate)(?: the)? (?:temperatures?|temps?|climate|sides|zones)$|^(?:turn |switch )?(?:off )?(?:temperature |climate )?sync off$", opt)
    private val CHARGE_STOP = Regex("^(?:please )?(?:stop|end|pause|cancel|halt)(?: the)? charging(?: now)?$|^(?:charging|चार्जिंग) (?:band|rok|roko|बंद|रोको|रोक) (?:karo|kar do|do|करो|कर दो|दो)?$|^(?:charging|चार्जिंग) (?:roko|रोको)$", opt)
    private val MORE_COOL = Regex("^(?:please )?(?:crank|turn|pump|bump)(?: up)? (?:the )?(?:ac|a/c|a c|air ?con|air conditioning|aircon|cooling)(?: up)?(?: more)?$|^(?:more|stronger) (?:ac|a/c|cooling|cold air)$|^(?:ac|एसी) (?:tez|तेज़|तेज|badhao|बढ़ाओ) (?:karo|kar do|करो|कर दो)?$", opt)
    private val HEALTH = Regex("^(?:how(?:'s| is) (?:the|my) (?:car|vehicle)(?: doing)?|is (?:the car|my car|everything) (?:ok|okay|fine|alright|all right|good)|(?:car|vehicle) (?:status|health|report|check|condition)|(?:gaadi|gadi|गाड़ी) (?:theek|thik|ठीक) (?:hai|है)|(?:gaadi|gadi|गाड़ी) (?:ka |का )?(?:haal|हाल|status|स्टेटस)(?: kya hai| क्या है| batao| बताओ)?)$", opt)
    private val RECLINE = Regex("^(?:please )?recline (?:the |my )?(?:seat|backrest)(?: a (?:little|bit))?(?: back)?$|^(?:seat|सीट) (?:peeche|पीछे) (?:jhukao|jhuka do|झुकाओ|झुका दो)$", opt)
    private val NEVER_MIND = Regex("^(?:forget it|cancel that|cancel it|leave it|drop it|skip it|no need|rehne do|rehane do|rahne do|chhodo|chodo|chhod do|chod do|jaane do|jane do|koi baat nahi|रहने दो|छोड़ो|छोड़ दो|जाने दो|कोई बात नहीं)$", opt)
    private val STOP_ONLY = Regex("^(?:stop|stop it|stop talking|be quiet|quiet|shut up|enough|ruko|ruk jao|chup|chup raho|bas karo|रुको|रुक जाओ|चुप|चुप रहो|बस करो)$", opt)
    private val HELP_ONLY = Regex("^(?:help|i need help|i need some help|need help|can you help me|could you help me|help karo|madad chahiye|मदद चाहिए)$", opt)
    private val CAPABILITIES = Regex("^(?:what (?:all |else )?can you do(?: for me)?|what are you (?:able to do|capable of)|what (?:all )?do you do|what can i (?:ask|say)(?: you)?|tum kya kya kar sakti ho|tum kya kar sakti ho|aap kya kya kar sakti ho|तुम क्या क्या कर सकती हो|आप क्या कर सकती हैं)$", opt)
    private val KEEP_PLAYING = Regex("^(?:keep|continue|carry on|go on) (?:playing|the music|the song)$|^(?:chalne do|bajne do|chalta rehne do|चलने दो|बजने दो)$", opt)
    private val MAX_AC = Regex("^(?:max|maximum|full|full blast) (?:ac|a/c|a c|cooling|cool)(?: please| now)?$|^(?:ac|a/c|एसी) (?:max|full|फुल|मैक्स)(?: pe| par| पर)?(?: karo| kar do| करो| कर दो)?$", opt)
    private val SLEEPY = Regex("\\bmy eyes (?:are )?(?:getting |feel |feeling )?(?:heavy|closing|tired)\\b|\\b(?:nodding off|dozing off|falling asleep|about to fall asleep)\\b|(?:aankhein|aankhe|आँखें|आंखें) (?:band ho rahi|बंद हो रही|bhaari|भारी)", opt)
    private val TEMP_Q = Regex("^(?:what(?:'s| is) the|how's the|whats the) (?:temperature|temp)(?: (?:inside|in here|in the car|in the cabin|now|right now))?$|^(?:andar|अंदर) (?:ka )?(?:temperature|तापमान|टेम्परेचर) (?:kya|kitna|क्या|कितना) (?:hai|है)$", opt)
    private val GEAR_Q = Regex("^(?:what|which) gear (?:am i|are we|is it|is the car) in$|^what(?:'s| is) (?:the|my) (?:current )?gear$", opt)
    private val SPEED_Q = Regex("^how fast (?:am i|are we) (?:going|driving)$|^what(?:'s| is) (?:my|our|the) (?:current )?speed$|^(?:speed|स्पीड) (?:kya|kitni|क्या|कितनी) (?:hai|है)$", opt)
    private val ODO_Q = Regex("^what(?:'s| is| does) (?:my |the )?(?:odometer|odo|mileage)(?: reading| say)?$|^how many (?:km|kilometres|kilometers|miles) (?:has (?:the|my) car|have i) (?:done|driven|covered)$|^(?:odometer|odo) reading$", opt)
    private val DARK = Regex("^it(?:'s| is) (?:getting |so |very |too )?dark(?: outside| out| now)?$|^(?:andhera|अंधेरा) (?:ho gaya|ho raha|हो गया|हो रहा)", opt)
    private val RESTROOM = Regex("^i (?:need|have|want) to (?:pee|go to the (?:toilet|bathroom|restroom|washroom))$|^(?:nature calls|i need a (?:loo|toilet break))$|^(?:susu|bathroom) (?:aayi|lagi|jana hai)", opt)
    private val WHERE = Regex("^where am i(?: now| right now)?$|^where are we(?: now)?$|^what(?:'s| is) my (?:current )?location$|^(?:main|hum) kahan (?:hoon|hain|hu)$|^मैं कहाँ हूँ$", opt)
    private val WEATHER = Regex("\\b(?:weather|forecast|going to rain|will it rain)\\b|(?:mausam|मौसम)", opt)
    private val HEATER = Regex("^(?:please )?(?:turn|switch) on the heat(?:er|ing)$|^(?:heater|heating) on$|^(?:heater|हीटर) (?:chalu|on|चालू) (?:karo|kar do|करो|कर दो)$", opt)
    private val MISTY = Regex("\\b(?:fogg(?:ed|y)|misty|misted|blurry|steamed up|fog|mist|bhaap|bhap|dhundh|dhund|dhundhla|dhundla)\\b(?! light| lamp| lights| lamps)|can'?t see (?:anything )?(?:out|through)|cannot see (?:anything )?(?:out|through)|(?:भाप|धुंध|धुंधला)", opt)
    private val GLASS = Regex("\\b(?:glass|window|windows|windshield|windscreen|screen|shisha|sheesha|seesha|kaanch|kanch|can'?t see|cannot see)\\b|शीशा|शीशे|कांच|काँच|विंडो|खिड़की|खिडकी", opt)
    private val REAR_WORD = Regex("\\b(?:rear|back|previous|pichli|pichhli|piche|peeche|pichhe|peechhe)\\b|पिछली|पीछे|पिछला", opt)
    private val FUEL_Q = Regex("\\b(?:fuel|petrol|diesel|tank)\\b.*\\b(?:kitna|kitne|kitni|how much|litres?|liters?|bacha|bachi|left|remaining)\\b|\\b(?:how much|kitna|kitne) (?:litres? of )?(?:fuel|petrol|diesel)\\b|(?:पेट्रोल|फ्यूल|डीजल|टंकी).*(?:कितना|कितने|कितनी|बचा|बची|लीटर)", opt)
    private val HEAVY_FOG = Regex("^(?:there(?:'s| is) )?(?:very |so |really )?(?:heavy|thick|dense|a lot of|lots of|bahut|bohot|बहुत) (?:fog|kohra|dhundh|कोहरा|धुंध)(?: (?:outside|ahead|on the road|today|hai|है))?$|^(?:it(?:'s| is) )?(?:very |so )?foggy(?: outside| out there| today)?$|^(?:bahut|bohot|बहुत) (?:kohra|dhundh|कोहरा|धुंध) (?:hai|है)$", opt)
    private val SPEED_Q2 = Regex("\\b(?:how fast|what speed|which speed)\\b(?! (?:can|should|does|is the limit|limit))|\\b(?:my|our|current|car ki|gaadi ki) speed\\b(?! limit)|\\b(?:kitni|kitne) (?:speed|tez|tezi)\\b|\\bspeed (?:kitni|kya)\\b|(?:कितनी|कितने) (?:स्पीड|तेज़|तेज)|स्पीड (?:कितनी|क्या)|रफ्तार", opt)
    private val ETA_Q = Regex("\\b(?:eta|arrival time|time to (?:reach|arrive|destination))\\b(?! (?:to|with|bhej|send))|\\bwhen (?:will|do|would) (?:we|i) (?:reach|arrive|get there)\\b|\\bhow (?:long|much time|much longer)(?: (?:will it take|is left|till|until|more|to go|left))+\\b(?! (?:to|for) (?:charge|charging))|\\b(?:kitna|kitni) (?:time|der|samay) (?:lagega|lagegi|aur|bacha|baaki)\\b|\\bkab (?:tak )?(?:pahunchenge|pahuchenge|pohchenge|pahunch jayenge)\\b|(?:कितना|कितनी) (?:समय|टाइम|देर) (?:लगेगा|लगेगी|और|बचा|बाकी)|कब (?:तक )?पहुंचेंगे", opt)
    private val NAV_STOP = Regex("^(?:please )?(?:stop|end|cancel|exit|close|quit|band karo|band kar do|बंद करो|बंद कर दो) (?:the )?(?:nav|navigation|route|routing|directions|guidance|navigation band|नेविगेशन)(?: (?:please|now|karo|kar do|करो))?$|^(?:navigation|nav|नेविगेशन|route) (?:band|stop|cancel|off|बंद)(?: (?:karo|kar do|करो|कर दो|please))?$", opt)
    private val DIM = Regex("^(?:please )?(?:dim|dip|lower)(?: the| my)? (?:lights|headlights|head lights|beam|beams|high beam|brights)(?: please| now)?$|^(?:lights|headlights) (?:dim|low|dip)(?: (?:karo|kar do|please))?$|^low beam(?: on| please)?$", opt)
    private val LIGHT_AUTO = Regex("^(?:the )?(?:lights?|headlights?|head lights?|लाइट|लाइट्स|हेडलाइट) (?:ko |को )?(?:auto|automatic|ऑटो)(?: (?:mode|मोड))?(?: (?:pe|par|पर|mein|में|me))?(?: (?:karo|kar do|rakho|daal do|करो|कर दो|रखो|please))?$|^(?:put|set|turn|switch) (?:the )?(?:head)?lights? (?:to|on|in) auto(?:matic)?(?: mode)?$|^auto (?:head)?lights?(?: on)?$", opt)
    private val QUIET = Regex("^(?:please )?(?:make it|keep it) (?:quiet|silent)(?: please)?$|^(?:quiet|silence) please$|^(?:mute (?:it|this|everything)|silence (?:it|this|the music))$|^(?:awaaz|aawaz|आवाज़|आवाज) band (?:karo|kar do)$", opt)
    private val WHERE2 = Regex("\\b(?:tell me|show me|what(?:'s| is)) (?:my|our|the) (?:current |exact |present )?location\\b(?! to)|\\bi (?:don't|do not|dont) know where (?:i am|we are)\\b|\\b(?:where|which place|which area) (?:am i|are we)(?: right now| now| exactly)?$|\\b(?:hum|main|mai) (?:abhi )?kahan (?:hain|hoon|hu|pe hain|par hain)\\b|(?:मैं|हम) (?:अभी )?कहाँ (?:हूँ|हैं|हूं)", opt)
    private fun comfort(s: String): Parse? = when {
        TEMP_Q.matches(s) -> Parse("hvac.actual_temp.get")
        GEAR_Q.matches(s) -> Parse("status.gear.get")
        SPEED_Q.matches(s) || SPEED_Q2.containsMatchIn(s) -> Parse("status.speed.get")
        ETA_Q.containsMatchIn(s) -> Parse("ivi.eta")
        FUEL_Q.containsMatchIn(s) -> Parse("ice.fuel_level.get")
        HEAVY_FOG.matches(s) -> Parse("light.front_fog.on")
        NAV_STOP.matches(s) -> Parse("ivi.stop")
        DIM.matches(s) -> Parse("light.low_beam.on")
        LIGHT_AUTO.matches(s) -> Parse("light.auto_headlights.on")
        QUIET.matches(s) -> Parse("media.mute")
        WHERE2.containsMatchIn(s) -> Parse("ivi.where")
        ODO_Q.matches(s) -> Parse("status.odometer.get")
        DARK.containsMatchIn(s) -> Parse("light.headlights.on")
        RESTROOM.containsMatchIn(s) -> Parse("ivi.nearby", slots = mapOf("place" to "restroom"))
        WHERE.matches(s) -> Parse("ivi.where")
        WEATHER.containsMatchIn(s) && !Regex("\\b(?:remind|note|message|tell|send)\\b", opt).containsMatchIn(s) -> Parse("assistant.weather")
        HEATER.matches(s) -> Parse("hvac.heater.on")
        STOP_ONLY.matches(s) || NEVER_MIND.matches(s) -> Parse("assistant.cancel")
        HELP_ONLY.matches(s) -> Parse("dialog.ask_help")
        CAPABILITIES.matches(s) -> Parse("assistant.help")
        KEEP_PLAYING.matches(s) -> Parse("media.resume")
        MAX_AC.matches(s) -> Parse("hvac.mode.max_cool")
        REAR_DEMIST.containsMatchIn(s) || MISTY.containsMatchIn(s) && GLASS.containsMatchIn(s) && REAR_WORD.containsMatchIn(s) -> Parse("hvac.rear_defrost.on")
        MISTY.containsMatchIn(s) && GLASS.containsMatchIn(s) && !Regex("\\b(?:what|how|why|kya|kyun)\\b|क्या|क्यों", opt).containsMatchIn(s) -> Parse("hvac.front_defrost.on")
        FRONT_DEMIST.containsMatchIn(s) -> Parse("hvac.front_defrost.on")
        AIR_FEET.containsMatchIn(s) -> Parse("hvac.mode.feet")
        AIR_FACE.containsMatchIn(s) -> Parse("hvac.mode.face")
        SYNC_OFF.matches(s) -> Parse("hvac.sync.off")
        SYNC_ON.matches(s) -> Parse("hvac.sync.on")
        CHARGE_STOP.matches(s) -> Parse("ev.charging.off")
        MORE_COOL.matches(s) -> Parse("hvac.relative.cooler")
        HEALTH.matches(s) -> Parse("status.health.get")
        RECLINE.matches(s) -> Parse("seat.recline_more", zone = "driver")
        SLEEPY.containsMatchIn(s) -> Parse("comfort.tired")
        TIRED.containsMatchIn(s) -> Parse("comfort.tired")
        STUFFY.containsMatchIn(s) -> Parse("hvac.mode.fresh")
        NOT_NOW.matches(s) -> Parse("dialog.confirm_no")
        EVERYTHING_OFF.matches(s) -> Parse("dialog.ask_off")
        NEED_STOP.matchEntire(s) != null -> NEED_STOP.matchEntire(s)!!.groupValues.drop(1).first { it.isNotBlank() }.lowercase().let { w ->
            Parse("ivi.nearby", slots = mapOf("place" to when (w) { "chai", "tea" -> "tea"; "toilet", "washroom", "bathroom" -> "restroom"; "break" -> "rest stop"; "medicine" -> "pharmacy"; "doctor" -> "hospital"; else -> w })) }
        COLD.containsMatchIn(s) -> Parse("comfort.cold")
        HOT.containsMatchIn(s) -> Parse("comfort.hot")
        else -> null
    }

    // ---------------------------------------------------------------- messages
    private val SEND_WORD = Regex("\\b(?:send|bhejo|bhej|likho|write|reply|tell)\\b|भेजो|भेज|लिखो", opt)
    private val READ1 = Regex("\\b(?:read|padho|padh|sunao)\\b.*\\b(?:notification|notifications|message|messages|msg|whatsapp|telegram|sms)\\b|(?:पढ़ो|पढो|पढ़|सुनाओ).*(?:नोटिफिकेशन|मैसेज|संदेश)|(?:नोटिफिकेशन|मैसेज|संदेश).*(?:पढ़ो|पढो|पढ़|सुनाओ|क्या|आया)", opt)
    private val READ2 = Regex("\\b(?:notification|notifications|message|messages|msg)\\b.*\\b(?:read|padho|padh|sunao|kya|aaya|aya|hai)\\b", opt)
    private val READ4 = Regex("^(?:who|kisne|किसने) (?:has |just )?(?:messaged|texted|sent me|wrote to|message kiya|msg kiya|मैसेज किया|मैसेज भेजा)", opt)
    private val READ3 = Regex("^(?:what(?:'s| is| are)|any|do i have|check)(?: the| my| new| any)* ?(?:latest |new |unread )?(?:notification|notifications|message|messages)\\b", opt)
    /** "Rahul ko message karo gaadi aa gayi hai": one to send, though it ends like "message aaya hai". */
    private val TO_SOMEBODY = Regex("\\b(?!mujhe\\b)\\S+ ko (?:ek |whatsapp (?:pe |par )?|telegram (?:pe |par )?|sms )*(?:message|messages|msg)\\b(?! (?:padh|read|sunao))|\\bko (?:message|msg) (?:kar|bhej|likh|de)\\w*|(?:को) (?:एक |व्हाट्सएप (?:पर )?|टेलीग्राम (?:पर )?)*(?:मैसेज|संदेश) (?:कर|भेज|लिख|दे)", opt)
    private fun readNotifications(s: String): Parse? {
        if (TO_SOMEBODY.containsMatchIn(s)) return null
        if (SEND_WORD.containsMatchIn(s)) return null
        if (READ1.containsMatchIn(s) || READ2.containsMatchIn(s) || READ3.containsMatchIn(s) || READ4.containsMatchIn(s)) {
            val app = when {
                Regex("whatsapp|व्हाट्सएप", opt).containsMatchIn(s) -> "whatsapp"
                Regex("telegram|टेलीग्राम", opt).containsMatchIn(s) -> "telegram"
                else -> null
            }
            return Parse("ivi.read", slots = buildMap { app?.let { put("app", it) } })
        }
        return null
    }

    private const val MSGW = "(?:whatsapp|telegram|sms|text|message|msg|मैसेज|संदेश|व्हाट्सएप|टेलीग्राम)"
    private val TO_SOMEONE = Regex("^(?:please )?(?:ping|shoot|drop|text|tell|message|whatsapp|send|let|note|remind)\\b|\\b(?:ko|को) (?:bolo|bata|message|text|bhej|bol)", opt)
    /** The words come before the person. */
    private val SEND_TO = r("(?:please )?send $ANY to $NAME(?: on (?:whatsapp|telegram|sms))?")
    private val SEND = listOf(
        r("(?:please )?(?:send |write )?(?:an? |a new )?$MSGW(?: message)?(?: (?:to|for))? $NAME (?:that|saying|ki|कि|and say|bolo ki) $ANY"),
        r("(?:please )?(?:send |write )?(?:an? )?$MSGW(?: message)?(?: on (?:whatsapp|telegram))?(?: (?:to|for))? ($W) $ANY"),
        r("(?:please )?(?:tell|ping|let) $NAME (?:know )?(?:that )?$ANY"),
        r("(?:please )?(?:drop|shoot|give|send) $NAME (?:a|an) (?:quick )?(?:message|text|line|msg|sms)(?: that| saying)? $ANY"),
        SEND_TO,
        r("(?:please )?send ($W) (?!(?:a|an|the|my|me|location|message|msg|text|money)\\b)$ANY"),
        r("$NAME (?:ko|को) (?:(?:whatsapp|telegram|sms|व्हाट्सएप|टेलीग्राम) (?:par |pe |पर )?)?(?:$MSGW )?(?:bhejo|भेजो|karo|करो|kar do|कर दो|likho|लिखो)? ?(?:ki|कि) $ANY"),
        r("$NAME (?:ko|को) $ANY (?:ka |का )?(?:message|msg|text|मैसेज) (?:bhejo|भेजो|karo|करो|bhej do|भेज दो|bhejna|भेजना)"),
        r("$NAME (?:ko|को) $ANY (?:bhejo|भेजो|bol do|बोल दो|keh do|कह दो|message karo|मैसेज करो)"),
        r("$NAME (?:ko|को) (?:(?:whatsapp|telegram|sms|व्हाट्सएप|टेलीग्राम) (?:par |pe |पर )?)?$MSGW (?:bhejna|bhejo|karna|karo|likhna|likho|bhej do|kar do|भेजना|भेजो|करना|करो|लिखना|लिखो|भेज दो|कर दो) $ANY"),
        r("(?:please )?(?:send |write )?(?:an? )?$MSGW(?: message)? $NAME (?:exactly this|this exactly|the following|exactly|this message|the words|the text) $ANY"),
        r("$NAME (?:ko|को) (?:bolo|bol do|batao|bata do|keh do|बोलो|बोल दो|बताओ|कह दो) (?:ki |कि )?$ANY"),
    )
    private val SEND_NO_BODY = listOf(
        r("(?:please )?(?:send |write )?(?:an? )?$MSGW(?: message)?(?: (?:to|for))? $NAME"),
        r("$NAME (?:ko|को) (?:(?:whatsapp|telegram|व्हाट्सएप|टेलीग्राम) (?:par |pe |पर )?)?(?:$MSGW) ?(?:bhejo|भेजो|karo|करो|kar do|कर दो)?"),
    )
    private val EMPTY_BODY = Regex("(?:an? |the )?(?:new )?(?:whatsapp |telegram |text )?(?:message|msg|text|sms|whatsapp|telegram)(?: message)?|मैसेज|संदेश", opt)
    private fun sendMessage(s: String): Parse? {
        val app = when {
            Regex("whatsapp|व्हाट्सएप|व्हाट्सऐप", opt).containsMatchIn(s) -> "whatsapp"
            Regex("telegram|टेलीग्राम", opt).containsMatchIn(s) -> "telegram"
            Regex("\\bsms\\b|\\btext\\b", opt).containsMatchIn(s) -> "sms"
            else -> null
        }
        for (re in SEND) {
            val m = re.matchEntire(s) ?: continue
            var (name, body) = if (re === SEND_TO) m.groupValues[2] to m.groupValues[1] else m.groupValues[1] to m.groupValues[2]
            name = cleanName(name) ?: continue
            body = body.replace(Regex("\\s*(?:on|par|pe|पर) (?:whatsapp|telegram|व्हाट्सएप|टेलीग्राम)\\b", opt), "")
                .replace(Regex("^(?:on|par|pe) (?:whatsapp|telegram) ", opt), "").trim()
                .replace(Regex("^(?:that|saying|ki|कि|and say|to say) ", opt), "").trim()
            if (body.isBlank() || EMPTY_BODY.matches(body)) continue
            return Parse("ivi.send", slots = buildMap { put("contact", name); put("body", body); app?.let { put("app", it) } })
        }
        for (re in SEND_NO_BODY) {
            val m = re.matchEntire(s) ?: continue
            val name = cleanName(m.groupValues[1]) ?: continue
            return Parse("ivi.send", slots = buildMap { put("contact", name); app?.let { put("app", it) } })
        }
        return null
    }

    private val NOT_A_NAME = setOf("some", "more", "all", "air", "cold", "hot", "warm", "cool", "fresh", "water", "music", "the", "a", "uthao", "उठाओ", "cut", "end", "back", "reject", "kaat", "काटो", "my", "me", "him",
        "her", "it", "this", "that", "latest", "last", "message", "messages", "call", "phone", "notification", "notifications",
        "answer", "karo", "kar", "do", "please", "dikhao", "batao", "history", "log", "logs", "waiting", "hold", "mute", "to", "for", "on", "par", "pe", "पर", "in")
    private val CALL_CONTROL = Regex("\\b(?:reject|kaat|uthao|answer|hang ?up|end|cut|decline|mute|hold)\\b|उठाओ|काटो|काट", opt)
    private fun cleanName(raw: String): String? {
        val n = raw.trim().removePrefix("please ").removePrefix("to ").removeSuffix(" please").trim()
            .replace(Regex("^(?:on |in )?(?:whatsapp|telegram|sms|व्हाट्सएप|टेलीग्राम)? ?(?:par|pe|पर|on) ", opt), "").trim()
        if (n.isEmpty() || n in NOT_A_NAME || n.split(' ').any { it in NOT_A_NAME }) return null
        if (n.contains('{')) return null
        return n
    }


    // ---------------------------------------------------------------- reply, location, call log
    private val REPLY = listOf(
        r("(?:please )?reply (?:to )?$NAME (?:saying|that|with|ki|कि) $ANY"),
        r("(?:please )?reply (?:saying |that |with |ki |कि )?$ANY"),
        r("(?:jawab|जवाब|reply) (?:do|दो|bhejo|भेजो|karo|करो) (?:ki |कि )?$ANY"),
    )
    private fun reply(s: String): Parse? {
        REPLY[0].matchEntire(s)?.let { m -> cleanName(m.groupValues[1])?.let { return Parse("ivi.send", slots = mapOf("contact" to it, "body" to m.groupValues[2].trim())) } }
        for (re in REPLY.drop(1)) re.matchEntire(s)?.let { m -> val b = m.groupValues[1].trim().trimEnd('.')
            // "Reply with": the rest was not heard, so there is nothing to send yet.
            if (b in setOf("with", "saying", "that", "back", "to", "by")) return Parse("ivi.reply")
            if (b.isNotBlank() && !b.startsWith("to ")) return Parse("ivi.reply", slots = mapOf("body" to b)) }
        return null
    }

    private val SHARE = listOf(
        r("(?:please )?(?:share|send) (?:my |our |the )?(?:live |current )?(location|eta|arrival time|position)(?: (?:with|to) $NAME)?(?: (?:on|via) (whatsapp|telegram|sms))?"),
        r("(?:please )?(?:send|tell|share with) $NAME (?:my |our |the )?(?:live |current )?(location|eta|arrival time|position)"),
        r("(?:please )?(?:let|tell) $NAME (?:know )?(?:when|what time) (?:i'll|i will|we'll|we will) (?:reach|arrive|be there)"),
        r("$NAME (?:ko|को) (?:meri |मेरी |apni |अपनी )?(location|लोकेशन|eta) (?:bhejo|भेजो|share karo|शेयर करो|bhej do|भेज दो)"),
    )
    private fun shareLocation(s: String): Parse? {
        for ((i, re) in SHARE.withIndex()) {
            val m = re.matchEntire(s) ?: continue
            val g = m.groupValues
            val (what, who) = when (i) { 0 -> g[1] to g[2]; 2 -> "eta" to g[1]; else -> g[2] to g[1] }
            val eta = what.contains("eta") || what.contains("arrival") || i == 2
            val app = if (i == 0) m.groupValues.getOrNull(3)?.takeIf { it.isNotBlank() } else null
            return Parse("ivi.share_location", slots = buildMap { cleanName(who)?.let { put("contact", it) }; if (eta) put("eta", "true"); app?.let { put("app", it) } })
        }
        return null
    }

    private val WHO_CALLED = r("(?:who (?:called|rang)(?: me)?(?: just now| recently| last)?|who was (?:that|on the phone|calling)|(?:show |any |read )?(?:my )?(?:missed calls?|recent calls|call log|call history)|kisne call kiya(?: tha)?|किसने कॉल किया(?: था)?|मिस्ड कॉल)")
    private val CALL_BACK = r("(?:please )?(?:call (?:them|him|her) back|call back|ring (?:them |him |her )?back|return (?:the|that|the last|my last) (?:missed )?call|redial|call the last number|dial the last number|call the last (?:person|caller|number)|wapas call karo|वापस कॉल करो|call back karo|कॉल बैक करो)")
    private val ETA = r("(?:what(?:'s| is) (?:my|the|our) (?:eta|arrival time)|eta|when (?:will|do) (?:we|i) (?:reach|arrive|get there)|how (?:much )?(?:long|time) (?:until|till|before) (?:we|i) (?:reach|arrive|get there)|kitni der (?:mein|me) pahunch(?:enge|unga|ungi)|कितनी देर में पहुँचेंगे|कितनी देर में पहुंचेंगे|kab tak pahunchenge|कब तक पहुँचेंगे)")
    private val CHANGE_SONG = r("(?:change (?:the |this )?(?:song|track|music)|another song|different song|song badlo|gaana badlo|gana badlo|gaana change karo|song change karo|dusra gaana|doosra gaana|गाना बदलो|दूसरा गाना|सॉन्ग बदलो)(?: (?:chalao|lagao|bajao|please))?")
    private fun recentCalls(s: String): Parse? = when {
        ETA.matches(s) -> Parse("ivi.eta")
        CHANGE_SONG.matches(s) -> Parse("media.next")
        WHO_CALLED.matches(s) -> Parse("ivi.recent_calls")
        CALL_BACK.matches(s) -> Parse("ivi.call_back")
        else -> null
    }

    // ---------------------------------------------------------------- maps search
    private val NEARBY = listOf(
        r("(?:please )?(?:find|search for|search|show(?: me)?|look for|locate|where(?:'s| is)(?: the| a)?|any)(?: an?| the| some)? (?:nearest |nearby |closest |good )?$PLACE (?:near ?by|near me|around here|around me|close by|nearby|on (?:google )?maps?)"),
        r("(?:please )?(?:find|search for|search|show(?: me)?|look for|locate)(?: an?| the| some)? (?:nearest|nearby|closest) $PLACE(?: on (?:google )?maps?)?"),
        r("(?:please )?(?:search|find|look up)(?: for)? $PLACE on (?:google )?maps?"),
        r("(?:where(?:'s| is) the )?(?:nearest|closest) $PLACE"),
        r("$PLACE (?:near me|nearby|near by|around here|around me|close by|close to me)"),
        r("(?:paas mein|aas paas|aaspaas|nazdeek|nazdiki|नज़दीक|नजदीक|पास में|आसपास)(?: (?:ka|ki|koi|कोई|का|की))? $PLACE (?:dikhao|दिखाओ|dhundo|ढूंढो|ढूँढो|batao|बताओ)"),
    )
    /** Kinds of place, in every language, with the word the map understands. */
    private val KINDS = linkedMapOf(
        "hospital" to "hospitals?|emergency room|nursing home|aspatal|haspatal|अस्पताल|हॉस्पिटल|हस्पताल", "clinic" to "clinics?|doctor|daktar|क्लिनिक|डॉक्टर",
        "pharmacy" to "pharmac(?:y|ies)|chemist(?: shop)?|medical (?:store|shop)|dawai ki dukaan|dawa ki dukaan|dawakhana|फार्मेसी|मेडिकल (?:स्टोर|शॉप)|केमिस्ट|दवाई? की दुकान",
        "toilet" to "toilets?|washrooms?|restrooms?|bathrooms?|loo|susu|shauchalay|वॉशरूम|वाशरूम|टॉयलेट|शौचालय|बाथरूम", "ATM" to "atms?|cash machine|एटीएम", "bank" to "banks?|बैंक", "police station" to "police (?:station|chowki)|thana|पुलिस (?:स्टेशन|चौकी)|थाना",
        "mechanic" to "mechanics?|garage|puncture (?:shop|wala|waala)|tyre shop|मैकेनिक|गैरेज|पंचर (?:वाला|की दुकान)", "supermarket" to "supermarkets?|grocery (?:store|shop)|kirana(?: store)?|सुपरमार्केट|किराना(?: स्टोर)?", "temple" to "temples?|mandir|मंदिर", "mosque" to "mosque|masjid|मस्जिद", "church" to "church|चर्च", "gurudwara" to "gurud?wara|गुरुद्वारा")
    /** These have a name of their own near you, so "take me to the mall" is a destination; only "nearby" makes them a search. */
    private val PLACES = linkedMapOf("hotel" to "hotels?|होटल", "mall" to "malls?|मॉल", "park" to "parks?|पार्क", "airport" to "airport|एयरपोर्ट|हवाई अड्डा", "metro station" to "metro(?: station)?|मेट्रो(?: स्टेशन)?", "railway station" to "railway station|रेलवे स्टेशन")
    private val NEAR = Regex("\\b(?:near(?:by|est)?|close(?:st| by)|around here|paas (?:mein|me|ka|ki|wala|wali)|aas ?paas|nazdeek\\w*)\\b|पास|नज़दीक|नजदीक|आसपास", opt)
    private val ROUTE = Regex("\\b(?:rasta|raasta|route|directions?|navigate|navigation|way to)\\b|रास्ता|रूट|नेविगेट", opt)
    private val SEEK = Regex("\\b(?:near(?:by|est)?|close(?:st| by)|around(?: here)?|find|search|locate|looking for|look for|need (?:a|an|the|to find|to go)|take me to (?:a|an|the)|where(?:'s| is| can i find)?|paas (?:mein|me|ka|ki|wala|wali)|aas ?paas|nazdeek\\w*|dhoondh?\\w*|dhundh?\\w*|kahan|kidhar|jaana|jana|chahiye|le chalo|dikhao|batao)\\b|पास|नज़दीक|नजदीक|आसपास|ढूंढ|ढूँढ|कहाँ|कहां|किधर|जाना|चाहिए|ले चलो|दिखाओ|बताओ|खोजो", opt)
    private fun kind(s: String): Parse? {
        if (s.split(' ').size > 12 || !SEEK.containsMatchIn(s) || Regex("\\b(?:call|message|text|remind|note|play|did|was|were|went|gaya|gayi|gaye|tha|thi|insurance|appointment)\\b|याद|नोट|कॉल|गया|गई|था|थी", opt).containsMatchIn(s)) return null
        if (ROUTE.containsMatchIn(s)) return null
        for ((place, words) in if (NEAR.containsMatchIn(s)) KINDS + PLACES else KINDS) if (Regex("(?:^|\\s)(?:$words)(?=\\s|$)", opt).containsMatchIn(s)) return Parse("ivi.nearby", slots = mapOf("place" to place))
        return null
    }

    private fun nearby(s: String): Parse? {
        for (re in NEARBY) {
            val m = re.matchEntire(s) ?: continue
            val what = m.groupValues[1].trim().replace(Regex("^(?:an?|the|some|nearest|nearby|closest) ", opt), "").trim()
            if (what.isBlank() || what.contains('{')) continue
            return placeKind(what) ?: Parse("ivi.nearby", slots = mapOf("place" to what))
        }
        return kind(s)
    }
    /** Charger, fuel, food and parking have their own map searches. */
    internal fun placeKind(place: String): Parse? {
        val p = place.lowercase().replace(Regex("^(?:the |a |an )?(?:nearest |nearby |closest )?"), "").trim()
        return when {
            Regex("^(?:petrol (?:pump|station)|gas station|fuel(?: station| pump)?|filling station|diesel pump|cng (?:pump|station)|पेट्रोल पंप)s?$", opt).matches(p) -> Parse("ivi.fuel")
            Regex("^(?:ev )?(?:charger|charging (?:station|point)|charge point|supercharger|fast charger)s?$", opt).matches(p) -> Parse("ivi.charge")
            Regex("^(?:चार्जिंग|चार्ज|charging)(?: \\S+)?$|^चार्जर$").matches(p) -> Parse("ivi.charge")
            Regex("^(?:पेट्रोल पंप|पेट्रोल स्टेशन)$").matches(p) -> Parse("ivi.fuel")
            Regex("^(?:parking(?: lot| spot| space)?|car park)s?$", opt).matches(p) -> Parse("ivi.parking")
            Regex("^(?:restaurants?|food|places to eat|somewhere to eat|dhaba|dhabas|khana|खाना)$", opt).matches(p) -> Parse("ivi.food")
            else -> null
        }
    }

    private val ROUTE_Q = listOf(
        r("(?:how far(?: away)? is|how far is it to|how long (?:will it take |does it take |is the drive )?to (?:reach|get to|drive to)|distance to|how much time to (?:reach|get to)|what's the distance to|what is the distance to) $PLACE(?: from here)?"),
        r("$PLACE (?:kitni door hai|kitna door hai|kitni dur hai|kitna dur hai|कितनी दूर है|कितना दूर है|pahunchne mein kitna time|पहुँचने में कितना समय)(?: lagega| लगेगा)?"),
    )
    private fun routeQuestion(s: String): Parse? {
        for (re in ROUTE_Q) {
            val m = re.matchEntire(s) ?: continue
            val place = m.groupValues[1].trim().replace(Regex("^(?:the |my )", opt), "")
            if (place.isBlank() || place in setOf("it", "that", "there", "home", "work")) {
                if (place == "home") return Parse("ivi.eta", slots = mapOf("place" to "home"))
                continue
            }
            return Parse("ivi.route", slots = mapOf("place" to place))
        }
        return null
    }

    // ---------------------------------------------------------------- shuffle, repeat, like
    private val SHUFFLE = Regex("^(?:please )?(?:(?:turn|switch|put) (on|off) (?:the )?shuffle|shuffle (on|off|karo|kar do|it|the (?:songs|playlist|music)|my (?:songs|music|playlist)|songs|music|play)?|(?:stop|disable) shuffl(?:e|ing)|play (?:on |in )?shuffle|शफल(?: करो| चालू| बंद)?)$", opt)
    private val REPEAT = Regex("^(?:please )?(?:(?:turn|switch|put) (on|off) (?:the )?repeat|repeat (on|off)|repeat (?:this|the|that) (?:song|track)(?: again)?|(?:loop|play) (?:this|the|that) (?:song|track) (?:on (?:repeat|loop)|again|on a loop)|(?:stop|disable) repeat(?:ing)?|(?:put|keep) (?:it|this|this song|the song) on (?:repeat|loop)|ye gaana (?:repeat|dobara) (?:karo|chalao)|ये गाना (?:दोबारा|रिपीट) (?:करो|चलाओ)|play it again)$", opt)
    private val LIKE = Regex("^(?:please )?(?:like|love|heart|save) (?:this|the|that) (?:song|track)|i (?:like|love) this (?:song|track)(?: save it)?|add (?:this|the|that)(?: song| track)? to (?:my )?(?:liked songs|likes|favourites|favorites|library)|(?:this|ye) (?:song|gaana) (?:like|save) karo|ये गाना (?:लाइक|सेव) करो$", opt)
    private fun mediaMode(s: String): Parse? {
        SHUFFLE.matchEntire(s)?.let { m -> val off = Regex("\\b(off|stop|disable|बंद)\\b|बंद", opt).containsMatchIn(s); return Parse("media.shuffle", slots = mapOf("on" to (!off).toString())) }
        REPEAT.matchEntire(s)?.let { val off = Regex("\\b(off|stop|disable)\\b", opt).containsMatchIn(s); return Parse("media.repeat", slots = mapOf("on" to (!off).toString())) }
        if (LIKE.containsMatchIn(s) && s.length < 60) return Parse("media.like")
        return null
    }

    // ---------------------------------------------------------------- calls
    private val CALL = listOf(
        r("(?:please )?(?:call|dial|phone|ring|make a call to|place a call to|कॉल करो|कॉल)(?: up)? $NAME(?: (?:on|par|pe|पर) (whatsapp|telegram|mobile|phone|व्हाट्सएप|टेलीग्राम))?(?: please| now)?"),
        r("(?:please )?(?:make |start |do )?(?:an? )?(whatsapp|telegram|video|व्हाट्सएप|टेलीग्राम|वीडियो)(?: video| voice)? (?:call|कॉल)(?: (?:to|with))? $NAME(?: (?:on|par|pe|पर) (?:whatsapp|telegram|व्हाट्सएप|टेलीग्राम))?"),
        r("(?:please )?(?:video call|वीडियो कॉल) $NAME(?: (?:on|par|pe|पर) (whatsapp|telegram|व्हाट्सएप|टेलीग्राम))?"),
        r("$NAME (?:ko|को) (?:(whatsapp|telegram|video|व्हाट्सएप|टेलीग्राम|वीडियो) (?:par |pe |पर )?)?(?:video )?(?:call|कॉल|phone|फोन)(?: (?:karo|करो|lagao|लगाओ|kar do|कर दो|milao|मिलाओ|लगाइए|lagaiye|kijiye|कीजिए))?"),
    )
    /** "I need to talk to Mom", "मुझे माँ से बात करनी है", "राहुल को call करनी है": a call by what the driver wants. */
    private val TALK = listOf(
        r("(?:i (?:want|need|would like|have) to |let me |i wanna |i gotta )?(?:talk|speak) (?:to|with) $NAME(?: (?:please|now|urgently|right now))?"),
        r("(?:please )?(?:connect me (?:to|with)|put me through to|get me) $NAME(?: on the phone)?"),
        r("(?:mujhe |मुझे )?$NAME (?:se|से) (?:baat|बात) (?:karni|karna|karao|karwao|karwa do|करनी|करना|कराओ|करवाओ|करवा दो)(?: (?:hai|है))?(?: (?:mujhe|मुझे))?(?: (?:urgently|abhi|अभी|jaldi|जल्दी))?"),
        r("(?:mujhe |मुझे )?$NAME (?:ko|को) (?:call|कॉल|phone|फोन) (?:karna|karni|करना|करनी) (?:hai|है)(?: (?:mujhe|मुझे))?(?: (?:urgently|abhi|अभी|jaldi|जल्दी))?"),
    )
    private fun call(s: String): Parse? {
        if (!CALL_CONTROL.containsMatchIn(s)) for (re in TALK) {
            val m = re.matchEntire(s) ?: continue
            val person = cleanName(m.groupValues[1].replace(Regex("^(?:mujhe|मुझे) ", opt), "")) ?: continue
            return Parse("ivi.call", slots = mapOf("contact" to person))
        }
        if (CALL_CONTROL.containsMatchIn(s)) return null
        for (re in CALL) {
            val m = re.matchEntire(s) ?: continue
            val name = cleanName(m.groupValues[1]) ?: continue
            // the first pattern names the app before the person ("whatsapp call to rahul")
            val (who, how) = if (m.groupValues.size > 2 && re === CALL[1]) m.groupValues[2] to m.groupValues[1] else name to m.groupValues.getOrNull(2).orEmpty()
            val person = cleanName(who) ?: continue
            val video = Regex("video|वीडियो", opt).containsMatchIn(s)
            val app = when {
                how.contains("whats") || how.contains("व्हाट्स") || Regex("whatsapp|व्हाट्सएप", opt).containsMatchIn(s) -> "whatsapp"
                how == "telegram" || how == "टेलीग्राम" || Regex("telegram|टेलीग्राम", opt).containsMatchIn(s) -> "telegram"
                video -> "whatsapp"
                else -> null
            }
            val number = person.replace(Regex("[\\s-]"), "").takeIf { it.matches(Regex("\\+?\\d{3,15}")) }
            return Parse("ivi.call", slots = buildMap { put("contact", number ?: person); app?.let { put("app", it) }; if (video) put("video", "true") })
        }
        return null
    }

    // ---------------------------------------------------------------- navigation
    private const val PLACE = "(.+?)"
    private val NAV = listOf(
        r("(?:please )?(?:open |show )?(?:the )?(?:google )?(?:maps?|navigation)(?: and)?(?: navigate| directions| route)?(?: from (?:my |the )?(?:current )?location)? (?:to|for|till|towards) $PLACE"),
        r("(?:(?:i (?:want|wanna|would like|need|have) to|i'd like to|let's|lets|can we|can you|we need to|we have to) )?(?:please )?(?:navigate|navigation|directions|route|drive|plot a course|plot a route|set a course|set course|chart a course|take me|take us|go|get me|get us|guide me|show me the way|show the way|show me directions|show directions)(?: me| us)? (?:to|towards|till|for) $PLACE"),
        r("(?:please )?navigate $PLACE"),
        r("(?:please )?(?:from )?(?:my |the )?(?:current )?location (?:to|se|से) $PLACE(?: (?:tak|तक))?(?: (?:ka|का) (?:rasta|raasta|रास्ता|route))?(?: (?:dikhao|दिखाओ|batao|बताओ))?"),
        r("(?:mujhe |मुझे )?$PLACE (?:jana hai|जाना है|le chalo|ले चलो|chalo|चलो|navigate karo|navigate|नेविगेट करो|tak le chalo|तक ले चलो|pahuncha do|पहुंचा दो)"),
        r("$PLACE (?:ka|का|ki|की|tak ka|तक का|tak|तक) (?:rasta|raasta|रास्ता|route|direction|directions|naksha|नक्शा) (?:dikhao|दिखाओ|batao|बताओ|chahiye|चाहिए|kholo|खोलो)?"),
    )
    private fun navigate(s: String): Parse? {
        // "jaipur nav", "lucknow ka rasta", "hyderabad directions please", "मुंबई हवाई अड्डा चलें"
        Regex("^(?:please )?(.{2,40}?) (?:nav|navigation|directions|direction|ka rasta|ka raasta|ka route|का रास्ता|का रूट|chalen|chalein|chalo|चलें|चलो|le chalo|ले चलो)(?: (?:please|batao|bataiye|dikhao|बताओ|दिखाओ|chahiye|चाहिए))?$", opt).matchEntire(s)?.let { m ->
            val place = cleanPlace(m.groupValues[1].trim())
            if (place.isNotBlank() && place.split(' ').size <= 4 && !Regex("\\b(?:aage|peeche|age|piche|seedha|left|right|back|ghoom|wapas|chalte|chal|kahin|jaldi|abhi|the car|car|gaadi)\\b|आगे|पीछे|सीधा|वापस", opt).containsMatchIn(place)) {
                placeKind(place)?.let { return it }
                return when (place.lowercase()) {
                    // "प्लीज़ चलो": let's go, but where to?
                    in NOWHERE -> Parse("ivi.destination")
                    "home", "ghar", "घर", "mere ghar", "मेरे घर" -> Parse("ivi.home")
                    "work", "office", "daftar", "ऑफिस", "दफ्तर", "वर्क" -> Parse("ivi.work")
                    else -> Parse("ivi.destination", slots = mapOf("place" to cleanPlace(place)))
                }
            }
        }
        for (re in NAV) {
            val m = re.matchEntire(s) ?: continue
            var place = m.groupValues[1].trim().replace(Regex("^(?:please |zara |jara |the )+", opt), "").trim()
            place = place.replace(Regex("^(?:my |the )?(?:current )?location (?:to|se|से) ", opt), "")
            place = place.replace(Regex("\\s+(?:using|on|via|in|with|par|pe|से) (?:the )?(?:google )?(?:maps?|navigation|gps)(?: app)?$", opt), "").trim()
            place = cleanPlace(place)
            if (place.isBlank() || place.contains('{') || Names.noPlace(place)) continue
            // "navigate to where": no place was said.
            if (place.lowercase() in setOf("where", "somewhere", "there", "it", "kahin", "kahan", "कहीं", "कहां")) return Parse("ivi.destination")
            placeKind(place)?.let { return it }
            val lower = place.lowercase()
            return when (lower) {
                "home", "my home", "ghar", "घर", "mere ghar", "मेरे घर" -> Parse("ivi.home")
                "work", "office", "my office", "daftar", "ऑफिस", "दफ्तर" -> Parse("ivi.work")
                else -> Parse("ivi.destination", slots = mapOf("place" to place))
            }
        }
        return null
    }

    private val NOWHERE = "please plz haan han ok okay theek hai thik hai yaar bhai arre are accha achha ab zara jaldi abhi प्लीज प्लीज़ प्लीस हाँ हां ओके यार भाई अरे अच्छा अब ज़रा जरा जल्दी अभी बस ठीक है".split(' ').toSet() + setOf("theek hai", "thik hai", "ठीक है", "जल्दी से", "jaldi se")
    /** "kisi achhe hotel" → "hotel"; "नेविगेशन एयरपोर्ट पर" → "एयरपोर्ट"; "नजदीक चार्जिंग स्टेशन" → "चार्जिंग स्टेशन". */
    private fun cleanPlace(p0: String): String = p0.replace(Regex("^(?:(?:mujhe|mujhko|humein|hame|hum|ab|chalo|zara|please|मुझे|मुझको|हमें|हम|अब|चलो|ज़रा|जरा|प्लीज)\\s+)+", opt), "").replace(Regex("^(?:नेविगेशन|नैविगेशन|navigation|nav)\\s+", opt), "")
        .replace(Regex("^(?:kisi |koi |ek |a |an |some |any )?(?:achhe|achha|acchi|achhi|accha|acha|good|nice|nearest|nearby|nazdeeki|najdeek|nazdeek|paas ke?|पास के?|नजदीक|नज़दीक|नजदीकी|निकटतम|किसी|कोई|अच्छे|अच्छा)\\s+", opt), "")
        .replace(Regex("^(?:kisi |koi |किसी |कोई )", opt), "")
        .replace(Regex("\\s+(?:par|pe|पर|tak|तक)$", opt), "").trim()

    // ---------------------------------------------------------------- media
    private val MOOD = Regex("\\b(chill|chilled|relaxing|relaxed|calm|soothing|soft|slow|upbeat|energetic|peppy|party|dance|romantic|sad|happy|workout|devotional|lofi|lo-fi|road trip)\\b", opt)
    private val WANT_MUSIC = Regex("\\b(?:i (?:need|want|would like|'d like)|let'?s have|give me|put on|play|chahiye|laga do|lagao|baja do|bajao|chala do|chalao|sunao|suna do)\\b.*\\b(?:music|songs?|gaana|gaane|gana|tunes|something to listen to|kuch sunna)\\b|\\b(?:music|songs?|gaana|gaane|tunes)\\b.*\\b(?:chahiye|please|laga do|lagao|baja do|bajao|chala do|chalao)\\b|^(?:i'?m|i am|bahut|बहुत) (?:so |very )?(?:bored|bore ho raha|bore ho rahi|बोर हो रहा|बोर हो रही)\\b.*\\b(?:put|play|something|kuch|music|gaana)|(?:कुछ )?(?:गाना|गाने|म्यूजिक|संगीत) (?:लगा दो|बजा दो|चला दो|लगाओ|बजाओ|चलाओ|सुनाओ)", opt)
    private val SOMETHING_MOOD = Regex("^(?:i (?:want|need) |give me |play )?(?:something|kuch)(?: \\w+)?(?: (?:to listen to|sunne ko|sunna hai))?$", opt)
    /** "I need some music while driving", "kuch chill gaana baja do", "I want something chill to listen to". */
    private fun moodMusic(s0: String): Parse? {
        val s = s0.replace(Regex("\\s+(?:while (?:i(?:'m| am)? )?driv(?:e|ing)|for the (?:drive|road|ride|journey)|in the car|on the way|raste (?:mein|me)|please)\\b", opt), "").trim()
        val mood = MOOD.find(s)?.groupValues?.get(1)?.lowercase()
        val wants = WANT_MUSIC.containsMatchIn(s) || mood != null && (SOMETHING_MOOD.containsMatchIn(s) || Regex("\\b(?:music|songs?|gaana|gaane|listen|sunna|sunne)\\b|गाना|गाने", opt).containsMatchIn(s))
        if (!wants || Regex("\\b(?:by|of|ka|ki|ke)\\b|\\bnext|previous|pause|stop\\b", opt).containsMatchIn(s) && mood == null) return null
        // A named song or artist is the play rule's job; only a mood or nothing at all is handled here.
        val rest = s.replace(Regex("\\b(?:i|need|want|would|like|'d|some|any|something|kuch|to|listen|music|songs?|gaana|gaane|gana|tunes|play|put|on|please|chahiye|laga|lagao|baja|bajao|chala|chalao|do|sunao|suna|give|me|let'?s|have|bored|so|very|am|i'm|bahut|bore|ho|raha|rahi|hai|yaar|bhai|sunna|sunne|ko|the|a)\\b", opt), " ")
            .replace(Regex("गाना|गाने|म्यूजिक|संगीत|लगा|बजा|चला|सुना|दो|कुछ|बहुत|बोर|हो|रहा|रही|है|लगाओ|बजाओ|चलाओ|सुनाओ", opt), " ").replace(MOOD, " ").trim()
        if (rest.isNotBlank()) return null
        return if (mood != null) Parse("media.content.search", slots = mapOf("query" to "$mood music", "kind" to "song")) else Parse("media.play")
    }

    private fun play(n: Normalized): Parse? {
        val s = n.light
        val full = Text.fold(n.raw).lowercase().replace(Regex("[?!.,]"), " ").replace(Regex("\\s+"), " ").trim()
        if (!PLAY_VERB.containsMatchIn(s) || Regex("\\bplay(?:ing)? (?:around )?with (?:the|my|it)\\b").containsMatchIn(full)) return null
        val provider = PROVIDERS.firstOrNull { it.first.containsMatchIn(s) }?.second
        if (provider == null && n.tokens.any { it in VEHICLE_WORDS }) return null
        if (provider == null && !STRONG_PLAY.containsMatchIn(s) && !MUSIC_WORD.containsMatchIn(s)) return null
        if (n.tokens.any { it in setOf("next", "previous", "pause", "resume", "again") }) return null
        if (Regex("\\b(?:don'?t|do not|not|never|mat)(?: \\S+)? (?:play|start|put on)\\b|\\b(?:play|chalao|bajao) mat\\b|मत (?:चला|बजा|लगा)", opt).containsMatchIn(full)) return null
        if (Regex("\\bjokes?\\b|चुटकुला", opt).containsMatchIn(full)) return Parse("assistant.joke")
        if (Regex("\\bfrom where (?:it|we|i)\\b|\\bwhere (?:it|we|i) (?:was|were|left|stopped)|\\bleft off\\b|\\b(?:jo|jahan|jaha|wahi+n?)\\b.*\\b(?:ruk\\w*|band hu\\w*|chho+d\\w*|chhut\\w*)\\b|(?:जो|जहाँ|जहां|वहीं).*(?:रुक|बंद हु|छूट|छोड़)", opt).containsMatchIn(full)) return Parse("media.resume")
        var q = if (PLAY_VERB.containsMatchIn(full)) full else s
        PROVIDERS.forEach { (re, _) -> q = re.replace(q, " ") }
        q = PLAY_VERB.replace(q, " ")
        val kind = when {
            Regex("\\bpodcasts?\\b|पॉडकास्ट", opt).containsMatchIn(q) -> "podcast"
            Regex("\\b(?:liked|favourite|favorite|saved) (?:songs?|music|tracks)\\b|\\bmy (?:favourites|favorites)\\b", opt).containsMatchIn(q) -> "liked"
            Regex("\\balbum\\b|एल्बम", opt).containsMatchIn(q) -> "album"
            Regex("\\bplaylist\\b|प्लेलिस्ट", opt).containsMatchIn(q) -> "playlist"
            Regex("\\b(?:songs?|music|gaane|gane|tracks) (?:by|of)\\b|\\b(?:ke|ki|का|के|की) (?:songs?|gaane|gane|गाने|गाना|gaana)\\b|\\bby\\b", opt).containsMatchIn(q) -> "artist"
            else -> "song"
        }
        q = cleanQuery(q)
        LOUDNESS.matchEntire(q)?.let { return Parse(if (it.groupValues[1].isNotEmpty()) "media.volume_down" else "media.volume_up") }
        if (kind == "liked") q = "liked songs"
        // YouTube searches by words: "old hindi" alone finds something else than "old hindi songs".
        else if (provider == "youtube" && q.isNotBlank() && Regex("\\b(?:songs?|gaane|gaana|gane|gana)\\b|गाने|गाना", opt).containsMatchIn(full) && !Regex("\\bsongs?\\b|गाने", opt).containsMatchIn(q)) q += if (q.any { it in '\u0900'..'\u097F' }) " के गाने" else " songs"
        if (kind == "podcast") q = q.replace(Regex("^(?:about|on|ke baare (?:mein|me)) | (?:ke|par) (?:baare (?:mein|me))?$", opt), "").trim().ifBlank { "podcasts" }
        val slots = buildMap {
            provider?.let { put("provider", it) }
            if (q.isNotBlank() && !q.contains('{')) put("query", q)
            put("kind", kind)
        }
        val intent = when {
            provider == "local" -> "media.local.play"
            provider == "radio" -> "media.source.fm"
            provider != null -> "media.provider.play"
            q.isBlank() -> return null // "play music" -> retrieval (media.play)
            kind == "artist" -> "media.content.artist"
            kind == "album" -> "media.content.album"
            kind == "playlist" -> "media.content.playlist"
            else -> "media.content.song"
        }
        return Parse(intent, slots = slots)
    }

    /** Filler words around a title; words inside it stay ("shape of you", "the night we met"). */
    private val EDGE_FILLER = setOf("on", "in", "par", "pe", "पर", "से", "from", "at", "music", "songs", "song", "gaane", "gaana", "gane", "gana", "गाने", "गाना", "संगीत",
        "by", "of", "ke", "ki", "ka", "के", "की", "का", "some", "a", "an", "the", "please", "karo", "kar", "करो", "कर", "do", "दो", "album", "playlist", "podcast", "podcasts", "my", "meri", "मेरी",
        "mera", "मेरा", "track", "tracks", "app", "ऐप", "zara", "jara", "ज़रा", "जरा", "ji", "जी", "now", "abhi", "अभी", "mujhe", "मुझे", "using", "via", "with",
        "and", "few", "any", "something", "kuch", "कुछ", "koi", "कोई", "wala", "wale", "वाला", "वाले", "chahiye", "चाहिए", "sunna", "sunni", "सुनना", "hai", "है", "radio", "station", "channel")
    private val LEAD_ONLY = setOf("can", "could", "would", "will", "you", "u", "me", "for", "hey", "gem", "ok", "okay", "just")
    /** "Thoda dheema bajao", "loud bajao": how, not what. */
    private val LOUDNESS = Regex("(?:(?:thoda|thodi|zara|bahut|a bit|a little|थोड़ा|ज़रा|ga+na|music|songs?|गाना|isko|ise|it|इसे|इसको)\\s+)*(?:(dheem[ae]|dheere|dhire|halk[ae]|softly|quietly|quieter|slow|धीमा|धीमे|धीरे|हल्का)|(?:tez|loud|louder|zor se|jor se|तेज़|तेज|ज़ोर से|जोर से))(?:\\s+(?:se|से|awaaz mein|volume pe))?", opt)
    /** Said about the request, not the music: "jaldi music chalao" is not a song called Jaldi. */
    private val HURRY = Regex("^(?:(?:jaldi|jaldi se|fatafat|quickly|abhi|bas|ab|bhai|yaar|arre|arey|chalo|phir|wapas|zara|जल्दी|जल्दी से|अभी|बस|अब|भाई|यार|अरे|चलो|ज़रा)\\s+)+", opt)
    private fun cleanQuery(raw0: String): String {
        val raw = HURRY.replace(raw0.trim(), "")
        var w = raw.replace(Regex("[?!.,]"), " ").split(Regex("\\s+")).filter { it.isNotBlank() }.toMutableList()
        while (w.isNotEmpty() && (w.first().lowercase() in EDGE_FILLER || w.first().lowercase() in LEAD_ONLY)) w.removeAt(0)
        while (w.isNotEmpty() && w.last().lowercase() in EDGE_FILLER) w.removeAt(w.size - 1)
        // "arijit ke gaane" / "songs by arijit" already lost their edges; drop a joint left in the middle ("arijit ke romantic gaane" stays).
        return w.joinToString(" ")
    }

    // ---------------------------------------------------------------- apps
    private val OPEN1 = Regex("^(?:please )?(?:open|launch|start|show|go to|switch to)(?: the)? ($APP_ALT)(?: app| application)?$", opt)
    private val OPEN2 = Regex("^($APP_ALT)(?: app| ऐप)? (?:kholo|खोलो|open karo|open kar do|open|chalao|चलाओ|dikhao|दिखाओ|start karo|launch karo)$", opt)
    /** The app a sentence names, wherever it stands ("zara YouTube khol do na"). */
    fun appIn(text: String): String? = Regex("(?<![\\p{L}\\p{M}])($APP_ALT)(?![\\p{L}\\p{M}])", opt).find(text)?.let { APPS[it.groupValues[1].lowercase()] }
    private fun openApp(s: String): Parse? {
        val m = OPEN1.matchEntire(s) ?: OPEN2.matchEntire(s) ?: return null
        val app = APPS[m.groupValues[1].lowercase()] ?: return null
        return Parse("app.open", slots = mapOf("app" to app))
    }
}
