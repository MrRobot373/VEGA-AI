package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Text

/**
 * "Open the window when it stops raining", "AC band karna jab gaadi thandi ho jaye": something to do, and the moment it is
 * meant for. Gem can't watch for such a moment, so the thing must not be done now either.
 */
internal object Moments {
    class Split(val command: String, val moment: String)

    private fun re(p: String) = Regex(Text.pattern(p), RegexOption.IGNORE_CASE)

    private val TAIL = re("^(?:please )?(.+?),? (?:when(?:ever)?|once|as soon as|the moment|if|in case|until|till|jab(?! tak\\b)|jaise hi|agar|जब(?! तक)|जैसे ही|अगर) (.+)$")
    /** "Baarish ruke to khidki kholna": the moment first, without "when". */
    private val HEAD = re("^(.+? (?:ruke|ruk jaye|ruk jaaye|ho|hoye|jaye|jaaye|jae|aaye|aae|aye|lage|pade|mile|pahunche|pahunch jaye|khule|hui|hua|aayi|aaya|" +
        "रुके|रुक जाए|रुक जाये|हो|जाए|जाये|आए|आये|लगे|पड़े|मिले|पहुँचे|पहुंचे|खुले|हुई|हुआ|आई|आया)) (?:to|toh|तो) (.+)$")
    /** Manners, or how the thing itself is now ("if it's open", "if you can"): not a moment to wait for. */
    private val NOT_ONE = re("^(?:please|more|again|only|now|and|for|in|every|a|so|to|yaar|na|bhai)\\b|\\b(?:you|possible|sak[ae]\\w*|sakt[ei]|sako|mind|okay|ok|theek|thik|man|mann|time|zaroorat|zarurat|need(?:ed)?|necessary|required)\\b|" +
        "सक|संभव|ज़रूरत|जरूरत|ठीक|मन |^(?:(?:it|they|that|those|these|the \\w+)(?:'s|'re| is| are) )?(?:still |already )?(?:open|on|off|closed|shut|running|khul[iae]|band|chalu|खुल[ीाे]|बंद|चालू)(?: (?:ho|hai|hain|हो|है|हैं))?$")
    private val SOMEBODY = re("^(?:i|we|he|she|they|you|my|what|which|who|how|why|where|does|do|did|is|are|maine|humne|usne|main|hum|remind|tell|wake|मैंने|हमने|उसने|मैं|हम)\\b")

    fun split(said: String): Split? {
        val f = Text.fold(said).trim().trimEnd('.', '!', '?', '।')
        if (f.split(' ').size !in 4..18 || SOMEBODY.containsMatchIn(f)) return null
        HEAD.find(f)?.let { m -> return Split(m.groupValues[2].trim(), m.groupValues[1].trim()).takeUnless { NOT_ONE.containsMatchIn(it.moment) || it.command.split(' ').size < 2 } }
        val m = TAIL.find(f) ?: return null
        return Split(m.groupValues[1].trim(), m.groupValues[2].trim()).takeUnless { NOT_ONE.containsMatchIn(it.moment) }
    }

    private val IS = "(?:open|on|off|closed|shut|running|khul[iae]|chalu|chaalu|band|खुल[ीाे]|चालू|बंद|ऑन|ऑफ)"
    private val STATE_LAST = re("^(?:please )?(.+?),? (?:if|agar|अगर) (?:it|they|that|those|these|the \\w+)(?:'s|'re| is| are) (?:still |already )?$IS$|^(?:please )?(.+?),? (?:if|when|whenever) (?:you can|you could|you get (?:a|the) (?:chance|moment|minute)|you have (?:a|the) (?:moment|minute|time)|possible|it'?s possible|you don'?t mind|it'?s okay|that'?s okay)$")
    private val STATE_FIRST = re("^(?:please |zara |प्लीज |जरा )*(?:agar |अगर |if )?((?:the |my |meri |mera )?\\S+(?: \\S+)?) (?:abhi |अभी )?$IS (?:hai|hain|ho|hon|है|हैं|हो|हों) (?:to|toh|तो) (.+)$")
    private val BARE = re("^(?:it |use |ise |isko |usko |उसे |इसे )?(?:band|bandh|off|on|chalu|close|khol\\w*|बंद|चालू|खोल|ऑफ|ऑन)\\b.*$|^(?:बंद|चालू|खोल|ऑफ|ऑन).*$")
    /** "Close the windows if they're open", "AC on hai to band karo", "open the window when you can": simply the command. */
    fun simply(said: String): String? { val f = Text.fold(said).trim().trimEnd('.', '!', '?', '।')
        STATE_LAST.find(f)?.let { m -> return m.groupValues.drop(1).first { it.isNotEmpty() }.takeIf { it.split(' ').size >= 2 && !SOMEBODY.containsMatchIn(it) } }
        return STATE_FIRST.find(f)?.takeIf { BARE.containsMatchIn(it.groupValues[2]) }?.let { "${it.groupValues[1]} ${it.groupValues[2].replace(re("^(?:it|use|ise|isko|usko|उसे|इसे) "), "")}" } }

    private val CABIN_LIGHT = re("^(?!.*(?:\\b(?:mood|ambient|rear|back|pich\\w*|peech\\w*|blue|red|green|purple|pink|orange|yellow|white|colou?r|rang|neel\\w*|laal|har[aei]|dim\\w*|bright\\w*|tez|kam|percent|glow)\\b|मूड|एम्बिएंट|पिछल|पीछे|नील|लाल|हर[ाीे]|रंग|तेज़|कम|\\d)).*(?:\\bcabin (?:ki |wali )?(?:lights?|batti|lamps?)\\b|(?:केबिन|कैबिन) (?:की |वाली )?(?:लाइट|बत्ती))")
    private val DARKER = re("\\b(?:off|band|bujha\\w*|kill)\\b|बंद|बुझा|ऑफ")
    /** The lamp to see by, not the coloured strips: true for on, false for off, null when it isn't about it. */
    fun cabinLight(said: String): Boolean? { val f = Text.fold(said); return if (!CABIN_LIGHT.containsMatchIn(f) || !saysToDo(f) && !re("जला|jala").containsMatchIn(f) || re("\\b(?:and|aur|then|phir)\\b|और|फिर").containsMatchIn(f)) null else !DARKER.containsMatchIn(f) }

    private val LIGHTS = re("^(?!.*(?:cabin|mood|andar|केबिन|मूड|अंदर)).*(?:\\b(?:head ?)?(?:lights?|batti)\\b|लाइट|बत्ती)")
    /** "Lights on" of some kind, meant for when it gets dark. */
    fun lights(command: String) = LIGHTS.containsMatchIn(Text.fold(command)) && !re("\\b(?:off|band|bujha\\w*)\\b|बंद|बुझा").containsMatchIn(Text.fold(command))
    private val DOING = re("\\b(?:turn|switch|open|close|start|stop|set|put|play|pause|make|on|off|band|chalu|chala\\w*|kar\\w*|khol\\w*|laga\\w*)\\b|बंद|चालू|कर|चला|लगा|खोल|ऑन|ऑफ")
    fun saysToDo(command: String) = DOING.containsMatchIn(Text.fold(command))

    /** "If you can", "if it's on": nothing to wait for. */
    fun onlyManners(moment: String) = NOT_ONE.containsMatchIn(moment.trim())

    private val ENDS = re("\\b(?:stop\\w*|ruk\\w*|over|band|tham\\w*|not|no)\\b|रुक|थम|बंद")
    private val RAIN = re("\\b(?:rain\\w*|ba+rish\\w*)\\b|बारिश")
    private val DARK = re("\\b(?:dark|night|sunset|andhera|raat|shaam)\\b|अंधेरा|अँधेरा|रात|शाम")
    fun rain(moment: String) = RAIN.containsMatchIn(moment) && !ENDS.containsMatchIn(moment)
    fun dark(moment: String) = DARK.containsMatchIn(moment) && !ENDS.containsMatchIn(moment)

    // ---- things said plainly that no list of commands holds

    private val DARK_INSIDE = re("\\b(?:dark|gloomy) (?:in here|inside|in the (?:car|cabin))\\b|\\b(?:can'?t|cannot|can not|hard to) see (?:anything |a thing |much )?(?:in here|inside)\\b|" +
        "\\bandhera (?:hai |ho gaya |bahut )?(?:andar|yaha+n|gaadi mein|car mein)\\b|\\b(?:andar|yaha+n|gaadi mein|car mein) (?:\\w+ )?andhera\\b|(?:अंदर|यहाँ|यहां|गाड़ी में|गाडी में|कार में) (?:\\S+ )?(?:अंधेरा|अँधेरा)|(?:अंधेरा|अँधेरा) (?:है |हो गया )?(?:अंदर|यहाँ|यहां)")
    private val SAID_NOT = re("\\b(?:not|isn'?t|nahi|nahin|like|love|movie|film|room|house|ghar|outside|bahar)\\b|नहीं|घर|बाहर|कमरे")
    fun darkInside(said: String): Boolean = Text.fold(said).let { DARK_INSIDE.containsMatchIn(it) && !SAID_NOT.containsMatchIn(it) }

    private val CLOSE_ALL = re("\\b(?:close|shut) (?:everything|all of (?:it|them)|it all)\\b|\\bsab(?: ?kuch)? (?:band|bandh)\\b|\\bband(?:h)? (?:kar\\w*|kar do) sab\\b|सब(?: कुछ|कुछ)? बंद|बंद (?:करो|कर दो) सब")
    /** "It started raining, close everything", "close everything". */
    fun closeEverything(said: String): Boolean { val f = Text.fold(said); return CLOSE_ALL.containsMatchIn(f) && (RAIN.containsMatchIn(f) || re("\\b(?:close|shut) everything\\b").containsMatchIn(f)) && !re("\\b(?:don'?t|do not|mat|nahi)\\b|मत|नहीं|\\b(?:apps?|screen|tabs?|pages?)\\b|ऐप|स्क्रीन").containsMatchIn(f) }

    /** "Light chalo" is how "chalao" comes out in a hurry (and from a recogniser); nobody drives to Light. */
    private val GO = re("^(?:please |gem )?(lights?|batti|wipers?|heater|headlights?|लाइट|लाइटें|बत्ती|वाइपर|हीटर|हेडलाइट) (?:chalo|chalao na|चलो)(?: na| yaar| please| ना| यार)?$")
    fun started(said: String): String? = GO.find(Text.fold(said).trim().trimEnd('.', '!', '।'))?.groupValues?.get(1)?.let { w -> if (w.any { it.code > 0x900 }) "$w चालू करो" else "$w chalu karo" }

    private val UNIT = re("\\b(?:wi-?fi|wi fi|hot ?spot|mobile data|a(?:ir|ero)plane mode|flight mode)\\b|वाई-?फाई|वाई-?फ़ाई|वाई फाई|वाई फ़ाई|हॉटस्पॉट|मोबाइल डेटा")
    private val SWITCH = re("\\b(?:on|off|chalu|chaalu|band|enable|disable|connect|disconnect|start|stop|jod\\w*)\\b|चालू|बंद|ऑन|ऑफ|कनेक्ट|जोड़")
    /** The unit's own radio settings, which no app may switch: how the driver calls it, or null. */
    fun unitSetting(said: String): String? { val f = Text.fold(said); val m = UNIT.find(f) ?: return null
        if (!SWITCH.containsMatchIn(f) || f.split(' ').size > 8 || SOMEBODY.containsMatchIn(f)) return null
        return when { m.value.contains("spot") || "हॉट" in m.value -> "the hotspot"; "data" in m.value || "डेटा" in m.value -> "mobile data"; "mode" in m.value -> "airplane mode"; else -> "Wi-Fi" } }

    private val SHURU = re("^(?:please |gem |zara |प्लीज |जरा )?(ac|a/c|air conditioner|air conditioning|fan|heater|wipers?|(?:head)?lights?|music|gaana|defogger|एसी|ए सी|पंखा|फैन|हीटर|वाइपर|लाइट|हेडलाइट|म्यूजिक|गाना) (?:shuru|shuroo|start|शुरू|स्टार्ट) (?:kar\\S*|कर\\S*)(?: (?:do|dena|dijiye|दो|देना|दीजिए))?$")
    /** "AC shuru kar do": switch it on, whatever the thing. */
    fun shuru(said: String): String? = SHURU.find(Text.fold(said).trim().trimEnd('.', '!', '।'))?.groupValues?.get(1)?.let { w -> if (w.any { it.code > 0x900 }) "$w चालू करो" else "$w chalu karo" }

    private val PERCENT = re("^(?!.*(?:\\b(?:limit|set|charge to|tak)\\b|\\d|सेट|लिमिट)).*(?:\\bbattery\\b.*\\b(?:percent\\w*|level|kitni)\\b|बैटरी.*(?:प्रतिशत|परसेंट|लेवल|कितनी))"); private val LOW_VOLT = re("(?:\\b(?:low|kam)[ -]volt\\w*|कम वोल्ट\\S*).*(?:\\bbattery\\b|बैटरी)|\\b12[ -]?v(?:olt)?\\b.*\\bbattery\\b")
    private val FIND_SONG = re("^(?:please |zara |प्लीज |जरा )?(\\S+(?: \\S+){0,3}) (?:khojo|खोजो|खोज दो|सर्च करो|सर्च कर दो)(?: ज\\S*रा| please| प्लीज)?$"); private val PLACEY = re("\\b(?:pump|station|hospital|atm|hotel|restaurant|parking|charger|temple|mandir|road|nagar|mall|cafe|dukaan|map)\\b|पंप|स्टेशन|अस्पताल|एटीएम|होटल|रेस्टोरेंट|पार्किंग|चार्जर|मंदिर|रास्ता|नगर|मॉल|कैफ|दुकान|मैप|सेंटर")
    private val STOP_AT = re("^(?:please |zara |प्लीज |जरा )?(.+?) (?:ko|को) (?:(?:beech|bich|raste|बीच|रास्ते) (?:ka|mein|me|का|में) )?(?:padav|padaav|stop|पडाव|स्टॉप) (?:bana\\w*|jod\\w*|laga\\w*|बना\\S*|जोड\\S*|लगा\\S*)(?: .*)?$")
    private val JUST_YES = re("^(?:haan|haanji|ji haan|हाँ|हां|जी हाँ|जी हां)[, ]+(?:kar do|karo|कर दो|करो|कर दीजिए)(?: (?:zara|please|जरा|प्लीज))?$")
    private val RAISE = re("^(?:please |zara |प्लीज |जरा )?(?:शीशा|शीशे|खिडकी|खिडकियां|sheesha|sheeshe|khidki|khidkiyan) (?:चढा|chadha)\\S*(?: (?:दो|देना|दीजिए|do|dena|dijiye))?(?: (?:जरा|zara|please|प्लीज))?$")
    /** Whole sentences with one meaning that the lists miss, mostly Hindi. */
    fun plainer(said: String): com.gemai.gemvoice.nlu.Parse? { val f = Text.fold(said).trim().trimEnd('.', '!', '।', '?')
        fun p(i: String, vararg s: Pair<String, String>) = com.gemai.gemvoice.nlu.Parse(i, slots = mapOf(*s))
        if (LOW_VOLT.containsMatchIn(f)) return p("status.battery12.get")
        if (PERCENT.containsMatchIn(f)) return p("ev.soc.get")
        if (RAISE.matches(f)) return p("window.close").copy(zone = "all")
        if (JUST_YES.matches(f)) return p("dialog.confirm_yes")
        STOP_AT.find(f)?.let { return p("ivi.add_stop", "place" to it.groupValues[1]) }
        FIND_SONG.find(f)?.groupValues?.get(1)?.takeIf { !PLACEY.containsMatchIn(it) && !it.startsWith("gaana") && !it.startsWith("गाना") }?.let { return p("media.content.search", "query" to it) }
        return null }
    private val MY_LIST = re("^(?:please |zara |प्लीज |जरा )?(?:meri|mera|my|मेरी|मेरा) (\\S+(?: \\S+){0,3}?)(?: (?:playlist|प्लेलिस्ट))? (?:chala\\w*|baja\\w*|play karo|laga do|चला\\S*|बजा\\S*|लगा दो)(?: (?:do|दो|zara|जरा|please|प्लीज))*$")
    fun myList(said: String): String? = MY_LIST.find(Text.fold(said).trim().trimEnd('.', '!', '।'))?.groupValues?.get(1)?.takeUnless { re("^(?:gaadi|gadi|car|phone|awaaz|seat|light|batti|गाडी|कार|फोन|आवाज|सीट|लाइट|बत्ती|बात)\\b.*$|^(?:गाडी|कार|फोन|आवाज|सीट|लाइट|बत्ती|बात)$").containsMatchIn(it) }

    private val MANY = Regex(Text.pattern("\\b(?:multi[- ]?colou?r\\w*|many colou?rs|all (?:the )?colou?rs|rainbow|flowing|changing colou?rs?|colou?r (?:changing|cycle|flow)|rang ?birang\\w*|saare rang|sare rang|alag alag rang)\\b|मल्टी ?कलर|रंग[- ]?बिरंगी|रंग[- ]?बिरंगा|सारे रंग|अलग[- ]अलग रंग|इंद्रधनुष"), RegexOption.IGNORE_CASE)
    private val MOOD = Regex(Text.pattern("\\b(?:mood|ambient|cabin|interior|dashboard|door) ?(?:light\\w*|lamp\\w*|colou?rs?)\\b|(?:मूड|एम्बिएंट|केबिन) ?लाइट"), RegexOption.IGNORE_CASE)
    private val NOT_NOW = Regex(Text.pattern("\\b(?:off|stop|band|bandh|don'?t|no more|mat|hatao)\\b|बंद|मत|हटा"), RegexOption.IGNORE_CASE)
    /** "Make the mood light multicolour": all the colours, wandering. */
    fun manyColours(raw: String, after: Boolean = false): Boolean = Text.fold(raw).let { MANY.containsMatchIn(it) && (MOOD.containsMatchIn(it) || after && it.trim().split(' ').size <= 6) && !NOT_NOW.containsMatchIn(it) }

    private val ONCE = re("\\b(?:once|ek baar)\\b|एक बार"); private val WIPE = re("\\b(?:wipe|saaf|pochh?\\w*|poncho)\\b|साफ|पोंछ|पोछ"); private val GLASS = re("\\b(?:glass|wind ?(?:screen|shield)|sheesha|sheeshe|wipers?)\\b|शीश|विंडस्क्रीन|विंडशील्ड|वाइपर")
    /** "Sheesha ek baar saaf karo": one wipe, no water. */
    fun wipeOnce(said: String) = Text.fold(said).let { ONCE.containsMatchIn(it) && WIPE.containsMatchIn(it) && GLASS.containsMatchIn(it) && !re("\\b(?:wash|water|paani|pani|dho\\w*|rear|back|pich\\w*|peeche)\\b|धो|पानी|पीछे|पिछल").containsMatchIn(it) }

    private val SIMULATE = re("^(?:please |can you |could you )*(?:simulate|demonstrate|reset (?:the |all )?simulated)\\b|^(?:please |zara )*\\S.* (?:simulate|demo) (?:karo|dikhao|chalao|kar do)$|सिमुलेट|सिमुलेशन")
    /** The presenter's tests: a driver's words don't start them. */
    fun simulation(said: String) = SIMULATE.containsMatchIn(Text.fold(said).trim().trimEnd('.', '!', '।'))

    private val TYRE_LIGHT = re("\\b(?:tyre|tire|tpms)s?\\b.*\\b(?:light|lamp|symbol|sign|icon|warning|batti)\\b.*\\b(?:mean\\w*|matlab)\\b|\\b(?:mean\\w*|matlab)\\b.*\\b(?:tyre|tire|tpms)s?\\b.*\\b(?:light|lamp|symbol|sign|icon|warning|batti)\\b|टायर.*(?:लाइट|बत्ती|निशान).*मतलब")
    fun tyreLight(said: String) = TYRE_LIGHT.containsMatchIn(Text.fold(said))
}
