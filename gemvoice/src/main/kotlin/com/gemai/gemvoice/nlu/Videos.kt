package com.gemai.gemvoice.nlu

/**
 * "Turn on YouTube and play Hanuman Chalisa" is one wish, not two: open the app *and* play it there. Said in one breath,
 * the app and the title are put back together ("play Hanuman Chalisa on YouTube") before anything else reads the sentence.
 */
object Videos {
    private val o = setOf(RegexOption.IGNORE_CASE)
    private const val APP = "youtube music|yt music|you ?tube|spotify|jio ?saavn|saavn|amazon music|prime music|wynk(?: music)?"
    private const val APP_HI = "यूट्यूब म्यूजिक|यूट्यूब|यू ट्यूब|स्पॉटिफाई|स्पोटिफाई|जियो ?सावन"
    private const val LEAD = "(?:(?:hey|please|can you|could you|will you|would you|gem|just|ok|okay|yaar|bhai|zara|i want you to|i want to|let's)[ ,]+)*"

    /** Turn on YouTube and play … */
    private val OPEN_THEN = Regex("^$LEAD(?:turn on|switch on|open up|open|start|launch|put on|go to|bring up|pull up)\\s+(?:the |my )?($APP)(?: app)?\\s*(?:[,.]\\s*)?(?:and then|and|then|&|to)?\\s*(?:please\\s+)?(?:play|put on|search for|search|find|look for|look up|show me|show|stream|start playing)\\s+(?:me\\s+)?(.+)$", o)
    /** YouTube kholo aur … chalao */
    private val KHOLO = Regex("^$LEAD($APP|$APP_HI)(?: app| ऐप)?(?: ko| को)?\\s+(?:khol(?:o|kar| kar| ke|ke| do| do na)?|chalu kar(?:o|ke| do| ke)?|chaalu kar(?:o|ke| do)|on kar(?:o|ke| do)?|open kar(?:o|ke| do)?|start kar(?:o|ke| do)?|laga(?:o|kar| do)|chala(?:o|kar| do)|खोलो|खोल दो|खोलकर|खोल कर|खोल के|चालू करो|चालू कर दो|चालू करके|ऑन करो|ऑन कर दो|लगाओ|लगा दो|चलाओ|चला दो)\\s*,?\\s*(?:(?:aur|or|and|phir|fir|uspe|us pe|us par|usme|usmein|और|फिर|उसपे|उस पर|उसमें|उस में)\\s+)*(.+?)\\s+($DO)$", o)
    private const val DO = "chalao|chala do|chalado|chala dena|lagao|laga do|lagado|laga dena|bajao|baja do|bajado|sunao|suna do|play karo|play kar do|play|search karo|search kar do|dhoondho|dhundo|dhundho|dikhao|dikha do|चलाओ|चला दो|लगाओ|लगा दो|बजाओ|बजा दो|सुनाओ|सुना दो|प्ले करो|सर्च करो|ढूंढो|ढूँढो|दिखाओ|दिखा दो"
    /** Search … on YouTube, show me … on YouTube */
    private val FIND_ON = Regex("^$LEAD(?:search for|search|find|look for|look up|show me|show|watch|see|stream)\\s+(?:me\\s+)?(.+?)\\s+(?:on|in|from)\\s+($APP)$", o)
    private val SEARCH_APP = Regex("^$LEAD(?:search|check)\\s+($APP)\\s+for\\s+(.+)$", o)
    /** YouTube par … search karo */
    private val PAR_FIND = Regex("^$LEAD($APP|$APP_HI)\\s+(?:par|pe|mein|me|पर|पे|में)\\s+(.+?)\\s+(?:search karo|search kar do|dhoondho|dhundo|dhundho|dikhao|dikha do|सर्च करो|ढूंढो|ढूँढो|दिखाओ|दिखा दो)$", o)
    private val PE_LAST = Regex("^$LEAD(.+?)\\s+(?:$DO)\\s+($APP|$APP_HI)\\s+(?:par|pe|पर|पे)$", o)
    /** Play the video of …, play … video, … ka video chalao */
    private val VIDEO_OF = Regex("^$LEAD(?:play|show me|show|put on)\\s+(?:me\\s+)?(?:the |a )?(?:music |song )?videos?\\s+(?:of|for|by|from)\\s+(.+)$", o)
    private val X_VIDEO = Regex("^$LEAD(?:play|show me|put on)\\s+(?:me\\s+)?(.+?)\\s+(?:music |song )?videos?$", o)
    private val KA_VIDEO = Regex("^$LEAD(.+?)\\s+(?:ka|ke|ki|wala|का|के|की|वाला)\\s+(?:video|videos|वीडियो|विडियो)\\s+(?:$DO)$", o)

    /** A car word where the title should be: two separate wishes after all ("open YouTube and turn on the AC"). */
    private val CAR = Regex("^(?:the |my |मेरी |meri )?(?:ac|a/c|air ?con\\w*|fan|heater|wipers?|lights?|headlights?|windows?|doors?|sunroof|boot|navigation|radio|volume|seat\\w*|(?:rear |reverse |front |back )?camera|dash ?cam|एसी|पंखा|लाइट|खिड़की|दरवाज़ा|दरवाजा)\\b", o)
    /** "Play the video", "play next video": about the one that is on, not a title. */
    private val THIS_ONE = Regex("^(?:the|a|an|this|that|next|previous|last|first|second|third|my|some|any|another|same|it|wo|woh|yeh|ye|agla|pichla|ek|वो|ये|यह|अगला|पिछला)$", o)
    private val TAIL = Regex("[ ,.!?।]+(?:please|now|na|yaar|for me|प्लीज़|प्लीज)?[ ,.!?।]*$", o)

    private fun title(q: String): String? = q.trim(' ', ',', '.', '!', '?', '।', '"', '\'').let { TAIL.replace("$it ", "") }.trim().takeIf { it.length > 1 && !CAR.containsMatchIn(it) && !THIS_ONE.matches(it) }

    /** Turn on YouTube: the app, not a song by that name. */
    private val JUST_OPEN = Regex("^$LEAD(?:turn on|switch on|start|launch|put on|bring up|pull up)\\s+(?:the |my )?($APP)(?: app)?$", o)
    /** … and close my window: a second wish after the title. */
    private val AND_THEN = Regex("^(.+?)\\s*,?\\s+(?:and|then|and then)\\s+((?:open|close|shut|turn|switch|set|call|navigate|take me|lock|unlock|increase|decrease|make|roll|lower|raise|remind|send|message)\\s.+)$", o)

    /** The same wish as one plain sentence, or [text] unchanged. */
    fun plain(text: String): String {
        val t = text.trim().trimEnd('.', '!', '?', '।').replace(Regex("\\s+"), " ")
        fun en(q: String, app: String) = title(q)?.let { "play $it on ${app.lowercase()}" }
        fun hi(q: String, app: String) = title(q)?.let { if (app.any { c -> c in '\u0900'..'\u097F' } || it.any { c -> c in '\u0900'..'\u097F' }) "$app पर $it चलाओ" else "$app par $it chalao" }
        JUST_OPEN.matchEntire(t)?.let { m -> return "open ${m.groupValues[1].lowercase()}" }
        OPEN_THEN.matchEntire(t)?.let { m ->
            val more = AND_THEN.matchEntire(m.groupValues[2])
            en(more?.groupValues?.get(1) ?: m.groupValues[2], m.groupValues[1])?.let { return if (more != null) "$it and ${more.groupValues[2]}" else it }
        }
        KHOLO.matchEntire(t)?.let { m -> hi(m.groupValues[2], m.groupValues[1])?.let { return it } }
        SEARCH_APP.matchEntire(t)?.let { m -> en(m.groupValues[2], m.groupValues[1])?.let { return it } }
        FIND_ON.matchEntire(t)?.let { m -> en(m.groupValues[1], m.groupValues[2])?.let { return it } }
        PAR_FIND.matchEntire(t)?.let { m -> hi(m.groupValues[2], m.groupValues[1])?.let { return it } }
        PE_LAST.matchEntire(t)?.let { m -> hi(m.groupValues[1], m.groupValues[2])?.let { return it } }
        VIDEO_OF.matchEntire(t)?.let { m -> en(m.groupValues[1].replace(Regex("\\s+on\\s+you ?tube$", o), ""), "youtube")?.let { return it } }
        KA_VIDEO.matchEntire(t)?.let { m -> hi(m.groupValues[1].replace(Regex("^(?:you ?tube|यूट्यूब) (?:par|pe|पर|पे) ", o), ""), if (m.groupValues[1].any { c -> c in '\u0900'..'\u097F' }) "यूट्यूब" else "youtube")?.let { return it } }
        X_VIDEO.matchEntire(t)?.let { m -> en(m.groupValues[1].replace(Regex("\\s+on\\s+you ?tube$", o), ""), "youtube")?.let { return it } }
        return text
    }
}
