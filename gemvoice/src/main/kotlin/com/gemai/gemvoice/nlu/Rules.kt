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
        return smallTalk(s) ?: comfort(s) ?: readNotifications(s) ?: sendMessage(s) ?: call(s) ?: navigate(s)
            ?: play(n) ?: openApp(s)
    }

    /** "… dikhao zara", "… karo please", "… bhejo yaar": a trailing politeness word must not stop a rule matching. */
    private val TRAILING_POLITE = Regex("(?:\\s+(?:zara|jara|ज़रा|जरा|please|plz|pls|yaar|yar|यार|na|ना))+$", RegexOption.IGNORE_CASE)

    // ---------------------------------------------------------------- small talk
    private const val GW = "(?:hi|hii|hello|helo|hey|hey there|namaste|namaskar|नमस्ते|नमस्कार|हेलो|हैलो|हाय|good (?:morning|afternoon|evening|night)|सुप्रभात|suprabhat)"
    private val GREET = r("$GW(?: $GW)*(?: gem| जेम| ji| जी| there)?(?: kaise ho| कैसे हो| कैसी हो| how are you)?")
    private val HOWRU = r("(?:how are you|how are you doing|how is it going|how's it going|kaise ho|kaisi ho|kya haal hai|kya hal hai|कैसे हो|कैसी हो|तुम कैसी हो|तुम कैसे हो|क्या हाल है|aap kaise ho|aap kaisi ho)(?: gem)?")
    private val WHO = r("(?:who are you|what is your name|what's your name|whats your name|tum kaun ho|aap kaun ho|tumhara naam kya hai|aapka naam kya hai|तुम कौन हो|आप कौन हो|तुम्हारा नाम क्या है|आपका नाम क्या है|introduce yourself)")
    private val THANKS = r("(?:thank you|thanks|thanks a lot|thank you so much|thank you gem|thanks gem|shukriya|dhanyavaad|dhanyavad|धन्यवाद|शुक्रिया|थैंक यू|thank you very much)(?: gem| ji| जी)?")
    private val TIME = r("(?:what(?:'s| is) the time|what time is it|tell me the time|time kya hai|time kya hua hai|kitne baje hain|kitne baje|कितने बजे हैं|कितने बजे|समय क्या हुआ है|टाइम क्या है)")
    private val DATE = r("(?:what(?:'s| is) (?:the date|today's date|todays date)|which day is it(?: today)?|what day is it(?: today)?|aaj kya date hai|aaj kaunsa din hai|aaj kaun sa din hai|आज कौन सी तारीख है|आज कौन सा दिन है|आज क्या तारीख है)")
    private val JOKE = r("(?:tell me a joke|say something funny|(?:ek )?joke sunao|kuch funny bolo|एक चुटकुला सुनाओ|चुटकुला सुनाओ|कुछ मजेदार सुनाओ|joke batao)")
    private val BYE = r("(?:bye|goodbye|good bye|bye gem|bye bye|chalo bye|alvida|अलविदा|बाय|बाय जेम|see you)")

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

    private val COLD = Regex("\\b(?:i am|i'm|im|i feel|feeling)\\b.*\\b(?:cold|chilly|freezing)\\b|(?:mujhe |मुझे )?(?:thand|thandi|ठंड|सर्दी|sardi) (?:lag rahi|lag raha|लग रही|लग रहा)", opt)
    private val HOT = Regex("\\b(?:i am|i'm|im|i feel|feeling)\\b.*\\b(?:hot|warm|sweating)\\b|(?:mujhe |मुझे )?(?:garmi|गर्मी|गरमी) (?:lag rahi|lag raha|लग रही|लग रहा|ho rahi|हो रही)", opt)
    private fun comfort(s: String): Parse? = when {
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
        "answer", "karo", "kar", "do", "please", "dikhao", "batao", "history", "log", "logs", "waiting", "hold", "mute", "to", "for", "on")
    private val CALL_CONTROL = Regex("\\b(?:reject|kaat|uthao|answer|hang ?up|end|cut|decline|mute|hold)\\b|उठाओ|काटो|काट", opt)
    private fun cleanName(raw: String): String? {
        val n = raw.trim().removePrefix("please ").removePrefix("to ").removeSuffix(" please").trim()
        if (n.isEmpty() || n in NOT_A_NAME || n.split(' ').any { it in NOT_A_NAME }) return null
        if (n.contains('{')) return null
        return n
    }

    // ---------------------------------------------------------------- calls
    private val CALL = listOf(
        r("(?:please )?(?:call|dial|phone|ring|make a call to|place a call to|कॉल करो|कॉल)(?: up)? $NAME(?: (?:on|par|pe|पर) (whatsapp|telegram|mobile|phone|व्हाट्सएप|टेलीग्राम))?(?: please| now)?"),
        r("$NAME (?:ko|को) (?:(whatsapp|telegram|व्हाट्सएप|टेलीग्राम) (?:par |pe |पर )?)?(?:call|कॉल|phone|फोन)(?: (?:karo|करो|lagao|लगाओ|kar do|कर दो|milao|मिलाओ|लगाइए|lagaiye|kijiye|कीजिए))?"),
    )
    private fun call(s: String): Parse? {
        if (CALL_CONTROL.containsMatchIn(s)) return null
        for (re in CALL) {
            val m = re.matchEntire(s) ?: continue
            val name = cleanName(m.groupValues[1]) ?: continue
            val app = m.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { if (it.contains("whats") || it.contains("व्हाट्स")) "whatsapp" else if (it == "telegram" || it == "टेलीग्राम") "telegram" else null }
            return Parse("ivi.call", slots = buildMap { put("contact", name); app?.let { put("app", it) } })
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
            if (place.isBlank() || place.contains('{')) continue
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
        if (!PLAY_VERB.containsMatchIn(s)) return null
        val provider = PROVIDERS.firstOrNull { it.first.containsMatchIn(s) }?.second
        if (provider == null && n.tokens.any { it in VEHICLE_WORDS }) return null
        if (provider == null && !STRONG_PLAY.containsMatchIn(s) && !MUSIC_WORD.containsMatchIn(s)) return null
        if (n.tokens.any { it in setOf("next", "previous", "pause", "resume", "again") }) return null
        var q = s
        PROVIDERS.forEach { (re, _) -> q = re.replace(q, " ") }
        q = PLAY_VERB.replace(q, " ")
        val kind = when {
            Regex("\\balbum\\b|एल्बम", opt).containsMatchIn(q) -> "album"
            Regex("\\bplaylist\\b|प्लेलिस्ट", opt).containsMatchIn(q) -> "playlist"
            Regex("\\b(?:songs?|music|gaane|gane|tracks) (?:by|of)\\b|\\b(?:ke|ki|का|के|की) (?:songs?|gaane|gane|गाने|गाना|gaana)\\b|\\bby\\b", opt).containsMatchIn(q) -> "artist"
            else -> "song"
        }
        val fillers = "(?:on|in|par|pe|पर|से|from|at|songs? by|songs? of|music by|music of|music|songs?|song|gaane|gaana|gane|gana|गाने|गाना|संगीत|by|of|ke|ki|ka|के|की|का|some|a|the|please|karo|kar do|करो|कर दो|do|album|playlist|my|meri|मेरी|mera|मेरा|tracks?|app|ऐप|zara|jara|ji|now|abhi)"
        q = q.replace(Regex("\\b$fillers\\b", opt), " ").replace(Regex("(?<=\\s|^)(?:पर|से|के|की|का|करो|गाने|गाना|संगीत|मेरी|मेरा|ऐप|जरा|जी|अभी|दो|कर)(?=\\s|$)"), " ")
            .replace(Regex("\\s+"), " ").trim()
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

    // ---------------------------------------------------------------- apps
    private val OPEN1 = Regex("^(?:please )?(?:open|launch|start|show|go to|switch to)(?: the)? ($APP_ALT)(?: app| application)?$", opt)
    private val OPEN2 = Regex("^($APP_ALT)(?: app| ऐप)? (?:kholo|खोलो|open karo|open kar do|open|chalao|चलाओ|dikhao|दिखाओ|start karo|launch karo)$", opt)
    private fun openApp(s: String): Parse? {
        val m = OPEN1.matchEntire(s) ?: OPEN2.matchEntire(s) ?: return null
        val app = APPS[m.groupValues[1].lowercase()] ?: return null
        return Parse("app.open", slots = mapOf("app" to app))
    }
}
