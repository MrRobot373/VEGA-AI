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
    private val PLAY_VERB = Regex("\\b(?:play|chalao|chalaao|bajao|bajaao|lagao|sunao|start|put on)\\b|चलाओ|बजाओ|लगाओ|सुनाओ|प्ले", opt)
    private val VEHICLE_WORDS = setOf("ac", "fan", "wiper", "light", "heat", "seat", "door", "window", "headlight", "hazard",
        "indicator", "defrost", "ambient", "sunroof", "trunk", "climate", "horn", "engine", "charge", "massage", "ventilation", "washer", "cng", "petrol", "diesel", "demo")

    fun match(n: Normalized): Parse? {
        val s = TRAILING_POLITE.replace(n.light, "").ifBlank { n.light }
        return smallTalk(s) ?: comfort(s) ?: shareLocation(s) ?: recentCalls(s) ?: readNotifications(s) ?: reply(s) ?: sendMessage(s) ?: call(s)
            ?: nearby(s) ?: routeQuestion(s) ?: navigate(s) ?: mediaMode(s) ?: play(n) ?: openApp(s)
    }

    /** "… dikhao zara", "… karo please", "… bhejo yaar": a trailing politeness word must not stop a rule matching. */
    private val TRAILING_POLITE = Regex("(?:\\s+(?:zara|jara|ज़रा|जरा|please|plz|pls|yaar|yar|यार|na|ना))+$", RegexOption.IGNORE_CASE)

    // ---------------------------------------------------------------- small talk
    private const val GW = "(?:hi|hii|hello|helo|hey|hey there|namaste|namaskar|नमस्ते|नमस्कार|हेलो|हैलो|हाय|good (?:morning|afternoon|evening)|सुप्रभात|suprabhat)"
    private val GREET = r("$GW(?: $GW)*(?: gem| जेम| ji| जी| there)?(?: kaise ho| कैसे हो| कैसी हो| how are you)?")
    private val HOWRU = r("(?:how are you|how are you doing|how is it going|how's it going|kaise ho|kaisi ho|kya haal hai|kya hal hai|कैसे हो|कैसी हो|तुम कैसी हो|तुम कैसे हो|क्या हाल है|aap kaise ho|aap kaisi ho)(?: gem)?")
    private val WHO = r("(?:who are you|what is your name|what's your name|whats your name|tum kaun ho|aap kaun ho|tumhara naam kya hai|aapka naam kya hai|तुम कौन हो|आप कौन हो|तुम्हारा नाम क्या है|आपका नाम क्या है|introduce yourself)")
    private val THANKS = r("(?:thank you|thanks|thanks a lot|thank you so much|thank you gem|thanks gem|shukriya|dhanyavaad|dhanyavad|धन्यवाद|शुक्रिया|थैंक यू|thank you very much)(?: gem| ji| जी)?")
    private val TIME = r("(?:what(?:'s| is) the time|what time is it|tell me the time|time kya hai|time kya hua hai|kitne baje hain|kitne baje|कितने बजे हैं|कितने बजे|समय क्या हुआ है|टाइम क्या है)")
    private val DATE = r("(?:what(?:'s| is) (?:the date|today's date|todays date)|which day is it(?: today)?|what day is it(?: today)?|aaj kya date hai|aaj kaunsa din hai|aaj kaun sa din hai|आज कौन सी तारीख है|आज कौन सा दिन है|आज क्या तारीख है)")
    private val JOKE = r("(?:tell me a joke|say something funny|(?:ek )?joke sunao|kuch funny bolo|एक चुटकुला सुनाओ|चुटकुला सुनाओ|कुछ मजेदार सुनाओ|joke batao)")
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
    private fun comfort(s: String): Parse? = when {
        TEMP_Q.matches(s) -> Parse("hvac.actual_temp.get")
        GEAR_Q.matches(s) -> Parse("status.gear.get")
        SPEED_Q.matches(s) -> Parse("status.speed.get")
        ODO_Q.matches(s) -> Parse("status.odometer.get")
        DARK.containsMatchIn(s) -> Parse("light.headlights.on")
        RESTROOM.containsMatchIn(s) -> Parse("ivi.nearby", slots = mapOf("place" to "restroom"))
        WHERE.matches(s) -> Parse("ivi.where")
        WEATHER.containsMatchIn(s) && !Regex("\\b(?:remind|note|message|tell|send)\\b", opt).containsMatchIn(s) -> Parse("assistant.weather")
        HEATER.matches(s) -> Parse("hvac.heater.on")
        STOP_ONLY.matches(s) || NEVER_MIND.matches(s) -> Parse("assistant.cancel")
        HELP_ONLY.matches(s) -> Parse("dialog.ask_help")
        REAR_DEMIST.containsMatchIn(s) -> Parse("hvac.rear_defrost.on")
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
    private val READ3 = Regex("^(?:what(?:'s| is| are)|any|do i have|check)(?: the| my| new| any)* ?(?:latest |new |unread )?(?:notification|notifications|message|messages)\\b", opt)
    private fun readNotifications(s: String): Parse? {
        if (SEND_WORD.containsMatchIn(s)) return null
        if (READ1.containsMatchIn(s) || READ2.containsMatchIn(s) || READ3.containsMatchIn(s)) {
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
    private val SEND = listOf(
        r("(?:please )?(?:send |write )?(?:an? |a new )?$MSGW(?: message)?(?: (?:to|for))? $NAME (?:that|saying|ki|कि|and say|bolo ki) $ANY"),
        r("(?:please )?(?:send |write )?(?:an? )?$MSGW(?: message)?(?: on (?:whatsapp|telegram))?(?: (?:to|for))? ($W) $ANY"),
        r("(?:please )?tell $NAME (?:that )?$ANY"),
        r("(?:please )?send $ANY to $NAME(?: on (?:whatsapp|telegram|sms))?"),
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
        for ((i, re) in SEND.withIndex()) {
            val m = re.matchEntire(s) ?: continue
            var (name, body) = if (i == 3) m.groupValues[2] to m.groupValues[1] else m.groupValues[1] to m.groupValues[2]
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

    private val NOT_A_NAME = setOf("the", "a", "uthao", "उठाओ", "cut", "end", "back", "reject", "kaat", "काटो", "my", "me", "him",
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
        for (re in REPLY.drop(1)) re.matchEntire(s)?.let { m -> val b = m.groupValues[1].trim(); if (b.isNotBlank() && !b.startsWith("to ")) return Parse("ivi.reply", slots = mapOf("body" to b)) }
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
    private fun nearby(s: String): Parse? {
        for (re in NEARBY) {
            val m = re.matchEntire(s) ?: continue
            val what = m.groupValues[1].trim().replace(Regex("^(?:an?|the|some|nearest|nearby|closest) ", opt), "").trim()
            if (what.isBlank() || what.contains('{')) continue
            return placeKind(what) ?: Parse("ivi.nearby", slots = mapOf("place" to what))
        }
        return null
    }
    /** Charger, fuel, food and parking have their own map searches. */
    private fun placeKind(place: String): Parse? {
        val p = place.lowercase().replace(Regex("^(?:the |a |an )?(?:nearest |nearby |closest )?"), "").trim()
        return when {
            Regex("^(?:petrol (?:pump|station)|gas station|fuel(?: station| pump)?|filling station|diesel pump|cng (?:pump|station)|पेट्रोल पंप)s?$", opt).matches(p) -> Parse("ivi.fuel")
            Regex("^(?:ev )?(?:charger|charging (?:station|point)|charge point|supercharger|fast charger)s?$", opt).matches(p) -> Parse("ivi.charge")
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
    private fun call(s: String): Parse? {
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
        r("(?:(?:i (?:want|wanna|would like|need|have) to|i'd like to|let's|lets|can we|can you|we need to|we have to) )?(?:please )?(?:navigate|navigation|directions|route|drive|take me|take us|go|get me|get us|guide me|show me the way|show the way|show me directions|show directions)(?: me| us)? (?:to|towards|till|for) $PLACE"),
        r("(?:please )?navigate $PLACE"),
        r("(?:please )?(?:from )?(?:my |the )?(?:current )?location (?:to|se|से) $PLACE(?: (?:tak|तक))?(?: (?:ka|का) (?:rasta|raasta|रास्ता|route))?(?: (?:dikhao|दिखाओ|batao|बताओ))?"),
        r("(?:mujhe |मुझे )?$PLACE (?:jana hai|जाना है|le chalo|ले चलो|chalo|चलो|navigate karo|navigate|नेविगेट करो|tak le chalo|तक ले चलो|pahuncha do|पहुंचा दो)"),
        r("$PLACE (?:ka|का|ki|की|tak ka|तक का|tak|तक) (?:rasta|raasta|रास्ता|route|direction|directions|naksha|नक्शा) (?:dikhao|दिखाओ|batao|बताओ|chahiye|चाहिए|kholo|खोलो)?"),
    )
    private fun navigate(s: String): Parse? {
        for (re in NAV) {
            val m = re.matchEntire(s) ?: continue
            var place = m.groupValues[1].trim().replace(Regex("^(?:please |zara |jara |the )+", opt), "").trim()
            place = place.replace(Regex("^(?:my |the )?(?:current )?location (?:to|se|से) ", opt), "")
            place = place.replace(Regex("\\s+(?:using|on|via|in|with|par|pe|से) (?:the )?(?:google )?(?:maps?|navigation|gps)(?: app)?$", opt), "").trim()
            if (place.isBlank() || place.contains('{')) continue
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

    // ---------------------------------------------------------------- media
    private fun play(n: Normalized): Parse? {
        val s = n.light
        val full = Text.fold(n.raw).lowercase().replace(Regex("[?!.,]"), " ").replace(Regex("\\s+"), " ").trim()
        if (!PLAY_VERB.containsMatchIn(s)) return null
        val provider = PROVIDERS.firstOrNull { it.first.containsMatchIn(s) }?.second
        if (provider == null && n.tokens.any { it in VEHICLE_WORDS }) return null
        if (provider == null && !STRONG_PLAY.containsMatchIn(s) && !MUSIC_WORD.containsMatchIn(s)) return null
        if (n.tokens.any { it in setOf("next", "previous", "pause", "resume", "again") }) return null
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
        if (kind == "liked") q = "liked songs"
        if (kind == "podcast" && q.isBlank()) q = "podcasts"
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
    private fun cleanQuery(raw: String): String {
        var w = raw.replace(Regex("[?!.,]"), " ").split(Regex("\\s+")).filter { it.isNotBlank() }.toMutableList()
        while (w.isNotEmpty() && (w.first().lowercase() in EDGE_FILLER || w.first().lowercase() in LEAD_ONLY)) w.removeAt(0)
        while (w.isNotEmpty() && w.last().lowercase() in EDGE_FILLER) w.removeAt(w.size - 1)
        // "arijit ke gaane" / "songs by arijit" already lost their edges; drop a joint left in the middle ("arijit ke romantic gaane" stays).
        return w.joinToString(" ")
    }

    // ---------------------------------------------------------------- apps
    private val OPEN1 = Regex("^(?:please )?(?:open|launch|start|show|go to|switch to)(?: the)? ($APP_ALT)(?: app| application)?$", opt)
    private val OPEN2 = Regex("^($APP_ALT)(?: app| ऐप)? (?:kholo|खोलो|open karo|open kar do|open|chalao|चलाओ|dikhao|दिखाओ|start karo|launch karo)$", opt)
    private fun openApp(s: String): Parse? {
        val m = OPEN1.matchEntire(s) ?: OPEN2.matchEntire(s) ?: return null
        val app = APPS[m.groupValues[1].lowercase()] ?: return null
        return Parse("app.open", slots = mapOf("app" to app))
    }
}
