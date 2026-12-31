package com.gemai.ivi2.core

import com.gemai.gemvoice.nlu.Lang
import com.gemai.gemvoice.nlu.Normalizer
import com.gemai.gemvoice.nlu.Text

/** What is said to this screen's own features: who is driving, the radio, the web. Pure words in, meaning out. */
object Talk {
    private fun re(s: String) = Regex(Text.pattern(s), RegexOption.IGNORE_CASE)
    fun plain(said: String): String = Text.fold(Normalizer.stripWake(said)).replace(Regex("[,!?।]"), " ").replace(Regex("\\.(?=\\s|$)"), " ").replace(Regex("\\s+"), " ").trim()
    fun lang(said: String): Lang = Normalizer.langOf(Normalizer.stripWake(said), emptyList())

    // ---- people
    val HELLO = re("(?:(?:hi+|hello+|hey+|hii+|namaste|namaskar|नमस्ते|नमस्कार|हाय|हैलो|हेलो|good (?:morning|afternoon|evening)|गुड मॉर्निंग|सुप्रभात)(?: (?:gem|jem|जेम|there))?|(?:it'?s me|its me|main (?:hoon|hu|hun|aa ?gaya|aa ?gayi)|मैं हूँ|मैं आ गया|मैं आ गई|i'?m (?:here|back)))+")
    val WHO_AM_I = re("\\bwho am i(?: now| today| gem)?$|\\bdo you (?:know|recogni[sz]e) me\\b|\\bguess who\\b|\\b(?:main|mai|mein) (?:kaun|kon) (?:hoon|hun|hu)\\b|\\bmujhe (?:pehchan|pahchan)\\w*|मैं कौन हूँ|मुझे पहचान")
    val SAVE_VOICE = re("\\b(?:save|learn|remember|set|add|train|register)\\b.*\\bmy voice\\b|\\bmeri (?:awaaz|awaz|aawaz|voice)\\b.*\\b(?:save|yaad|seekh|set|pehchan)\\w*|मेरी (?:आवाज़|वॉइस).*(?:सेव|याद|सीख|सेट)")
    private val AM = re("^(?:hi |hello |hey )?(?:i am|i'?m|this is|it'?s|its|my name is|mera naam|मेरा नाम|main|मैं) ([\\p{L}\\p{M}]{2,20})(?: (?:hai|hoon|hun|hu|here|है|हूँ|speaking|bol raha hoon|bol rahi hoon|बोल रहा हूँ|बोल रही हूँ))?$")
    private val SWITCH = re("(?:switch|change|go|load|use|set)(?: it)?(?: back)?(?: to)? (?:the )?(?:profile (?:of |to )?)?([\\p{L}\\p{M}]{2,20})(?:'?s)?(?: (?:profile|settings?))$|^([\\p{L}\\p{M}]{2,20}) (?:ki|ka|की|का) (?:profile|settings?|प्रोफ़ाइल|सेटिंग्स?)(?: .*)?$")
    private val NOT_A_NAME = setOf("the", "my", "a", "me", "not", "very", "so", "too", "hot", "cold", "tired", "hungry", "bored", "fine", "good", "ok", "okay", "back", "here", "home", "late", "lost", "sleepy", "thirsty", "raining", "dark", "sure", "done", "ready", "sorry", "happy", "sad", "sick", "driving", "going", "feeling", "guest", "valet", "gaadi", "car", "meri", "apni", "thak", "ghar", "kaun", "kon", "loud", "freezing", "that", "this", "it", "kahan", "kaha", "yahan", "freezing", "boiling", "starving", "dizzy", "busy", "alone", "कहां", "कहाँ", "यहां", "मेरी", "अपनी", "गाडी", "कौन", "थक", "घर", "music", "display", "sound", "sport", "eco", "driver")
    fun isIntroduction(t: String) = re("\\b(?:my name is|mera naam)\\b|मेरा नाम").containsMatchIn(t)
    /** The name somebody gives as their own, or whose profile they want. */
    fun name(t: String): String? = (AM.find(t)?.groupValues?.get(1) ?: SWITCH.find(t)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() })?.takeIf { it.lowercase() !in NOT_A_NAME }?.replaceFirstChar(Char::uppercase)
    fun aboutMe(said: String): Boolean = plain(said).let { t -> HELLO.matches(t) || WHO_AM_I.containsMatchIn(t) || name(t) != null || VALET_OFF.containsMatchIn(t) }
    val VALET_OFF = re("\\bvalet\\b.*\\b(?:off|end|stop|exit|leave|band|bandh|hatao)\\b|\\b(?:turn off|end|stop|exit|leave|deactivate)\\b.*\\bvalet\\b|वैले.*(?:बंद|हटा)")
    val PRIVATE = re("\\b(?:messages?|sms|whatsapp|telegram|contacts?|recent calls?|call (?:history|log)|calendar|appointments?|notes?|reminders?|take me home|go home|navigate home|ghar (?:chalo|le chalo)|sandesh)\\b|मैसेज|संदेश|कॉन्टैक्ट|कैलेंडर|नोट|रिमाइंडर|घर चलो|घर ले चलो|\\bcall (?!112|100|108|police|ambulance)\\w+|\\bko (?:call|phone|message)\\b|को (?:कॉल|फोन|मैसेज)")

    // ---- scenes: a nap, a light show, leaving, setting off, how the trip was
    private val NAP = re("\\b(?:i (?:want|need|have|would like|wanna) to|i'?d like to|i(?:'?m| am) going to|let me|can i|i'?ll) (?:just )?(?:sleep|nap|rest|lie down|close my eyes|(?:take|have|get) (?:a |some )?(?:\\w+ )?(?:nap|rest|sleep))\\b|\\b(?:take|have) a (?:\\w+ )?nap\\b|\\b(?:power|quick|short) nap\\b|\\b(?:nap|sleep) (?:mode|time)\\b|\\bwake me(?: up)? (?:in|after)\\b|" +
        "\\b(?:mujhe|muje|mereko|main|mai|mein|hum|humein|thod[ai]|zara|minute?|minat|ghant[ae])\\b.*\\b(?:sona|sona[ai]? (?:hai|chaht\\w+)|sone (?:do|jao|ja)|so (?:jaun?|jau|leta|leti|lun?|loon)|jhapki|aaram (?:karna|kar)|let ?na)\\b|\\bjhapki\\b|\\b(?:baad|mein|me) (?:mujhe )?(?:utha|jaga) (?:dena|do|dijiye)\\b|" +
        "(?:मुझे|मैं|थोड़ी|ज़रा|मिनट|घंटे|घंटा).*(?:सोना|सोने (?:दो|जा)|सो (?:जाऊँ|जाऊं|लूँ|लूं|लेता|लेती)|झपकी|आराम करना)|झपकी|(?:बाद|में) (?:मुझे )?(?:उठा|जगा) (?:देना|दो|दीजिए)")
    private val NOT_NAP = re("\\b(?:not|don'?t|can'?t|couldn'?t|never|didn'?t|nahi+n?|mat|baby|baccha|bachcha|hotel|yesterday|last night|remind|song|gaana|play|neend nahi|sona (?:ka|ki|gold)|gold|price|bhav|rate)\\b|नहीं|मत|बच्च|गाना|भाव|गोल्ड|याद दिला")
    private val HALF = re("\\b(?:half an hour|aadh[ae] ghant[ae]|half hour)\\b|आधे? घंटे|आधा घंटा"); private val HOUR = re("\\b(?:an|one|ek) (?:hour|ghant[ae])\\b|एक घंटे?|एक घंटा"); private val MORE = re("\\b(?:dedh|ded) ghant[ae]\\b|डेढ़? घंटे|डेढ़ घंटा")
    private val SOME_HOURS = re("(?:^|\\s)(\\d|two|three|do|teen|दो|तीन) (?:hours?|ghant\\w+|घंट\\S*)"); private val FEW = mapOf("two" to 2, "do" to 2, "दो" to 2, "three" to 3, "teen" to 3, "तीन" to 3)
    private val HOURS = re("\\b(?:hours?|ghant[ae]|ghanto)\\b|घंट")
    /** How long somebody wants to sleep, in seconds; null when nobody does, [Nap.seconds] null when no time was said. */
    class Nap(val seconds: Int?)
    fun napOf(said: String): Nap? {
        val t = plain(said); if (!NAP.containsMatchIn(t) || NOT_NAP.containsMatchIn(t) || t.split(' ').size > 16) return null
        val q = Normalizer.normalize(t).quantities
        val s = when { MORE.containsMatchIn(t) -> 5400; HALF.containsMatchIn(t) -> 1800; HOUR.containsMatchIn(t) -> 3600
            // "Do ghante": a number, and hours after it.
            SOME_HOURS.containsMatchIn(t) -> SOME_HOURS.find(t)!!.groupValues[1].let { FEW[it.lowercase()] ?: it.toInt() } * 3600
            q.size == 1 && q[0].unit == null && HOURS.containsMatchIn(t) -> (q[0].value * 3600).toInt()
            else -> q.sumOf { x -> when (x.unit) { "minute" -> x.value * 60; "hour" -> x.value * 3600; "second" -> x.value; else -> 0.0 } }.toInt().takeIf { it > 0 } ?: q.firstOrNull { it.unit == null }?.let { (it.value * 60).toInt() } }
        return Nap(s?.coerceIn(5, 10_800))
    }
    val AWAKE = re("\\b(?:i'?m|i am) (?:awake|up)\\b|\\bwake (?:me|up)\\b|\\b(?:uth|jaag|jag) (?:gay[ai]|gaya)\\b|\\bgood morning\\b|उठ ग|जाग ग|\\bwake me now\\b")
    val STOP = re("(?:please |ok |okay )?(?:stop|enough|cancel|quit|end)(?: it| this| that| now| please| the show| the light show)*|bas(?: karo| kar| ho gaya)?|ruk(?:o| jao)|band (?:karo|kar do)|बस(?: करो)?|रुको|रुक जाओ|बंद (?:करो|कर दो)")
    val STOPS = re("\\b(?:stop|off|end|cancel|band|bandh|roko)\\b|बंद|रोको")
    val SHOW = re("\\blights? ?show\\b|\\bdisco (?:lights?|mode)\\b|\\bparty (?:mode|lights?)\\b|\\b(?:make|let) (?:the |your )?(?:lights?|car) dance\\b|\\b(?:dancing|dance) (?:with )?(?:the )?lights?\\b|\\blights? (?:nacha\\w*|ko nacha\\w*|dance)\\b|\\bgaa?di (?:ko )?nacha\\w*\\b|लाइट ?शो|डिस्को|पार्टी (?:मोड|लाइट)|लाइट.*नचा")
    val LEAVING = re("^(?:ok |okay |bye |gem )*(?:i'?m|i am|we'?re|we are) (?:leaving|off now|going now|getting out|done here|heading (?:out|in(?:side)?))\\b|^(?:ok |okay )?(?:lock (?:up|the car|it|everything)(?: and| up)?,? (?:bye|goodbye|good night|see you)|(?:bye|goodbye|good night|see you)(?: gem)?,?(?: and)? lock (?:up|the car|it|everything))\\b|" +
        "^(?:accha |achha |ok |chalo )?(?:main|mai|mein|hum) (?:ab )?(?:ja rah[aei]|chalt[aei]|nikal rah[aei]|utar rah[aei]) (?:hoon|hu|hun|hain|hai)(?: bye)?$|^(?:अच्छा |चलो )?(?:मैं|हम) (?:अब )?(?:जा रह[ाेी]|चलत[ाेी]|निकल रह[ाेी]|उतर रह[ाेी]) (?:हूँ|हूं|हैं)$")
    val READY = re("(?:ok |okay |alright |all right |gem |so )*(?:let'?s (?:go|drive|roll|get going|move|start driving)|(?:i'?m|i am|we'?re|we are) ready(?: to (?:go|drive|leave))?|ready to (?:go|drive|leave)|get (?:the car )?ready(?: to (?:go|drive))?|chalo (?:chalte|nikalte) hain|chalo chale(?:in|n)|(?:chalte|nikalte) hain|gaa?di (?:ko )?tai?yaa?r (?:karo|kar do))(?: now| please| gem)*|(?:चलो )?(?:चलते|निकलते) हैं|चलो चलें|गाड़ी तैयार (?:करो|कर दो)")
    private const val KID = "(?:baby|child|kid|kids|children|son|daughter|little one|bach?cha|bachha|bach?che|baccho?n|beta|beti|munna|guddu)"
    val BABY = re("\\b$KID\\b.*\\b(?:asleep|sleeping|napping|so (?:rah[aei]|gay[aei]))\\b|(?:बच्चा|बच्चे|बेटा|बेटी|मुन्ना|बेबी).*सो (?:रह[ाेी]|गय[ाे]|गई|गए)"); val BABY_UP = re("\\b$KID\\b.*\\b(?:awake|woke up|is up|(?:uth|jaag|jag) gay[aei])\\b|(?:बच्चा|बच्चे|बेटा|बेटी|मुन्ना|बेबी).*(?:उठ|जाग) ग")
    val TRIP = re("\\btrip (?:summary|report|details?|info|kais[ai])\\b|\\b(?:how was|how did|summari[sz]e|sum up|tell me about)\\b.*\\b(?:my|our|the|this|today'?s) (?:drive|trip|journey|ride)\\b|\\bhow (?:far|much|many (?:km|kilomet\\w+)) (?:did|have|had) (?:i|we) (?:drive|driven|drove|travel\\w*|gone|covered?)\\b|\\bsummary of (?:my|our|the|this) (?:drive|trip|journey)\\b|" +
        "\\b(?:safar|trip|drive|journey) (?:kais[ai] (?:rah[ai]|th[ai]|hui|hua)|ka (?:hisaab|hisab|summary|report))\\b|\\bkitn[aei] (?:door |dur |kilomet\\w+ |km )?(?:chale|chalay[ai]|chali|drive (?:kiya|ki))\\b(?! (?:karo|do))|ट्रिप (?:समरी|कैसी|रिपोर्ट)|सफ़?र कैसा|कितने? (?:दूर |किलोमीटर )?(?:चले|चलाई|चलाया|चली)")
    val SINCE = re("\\bhow long (?:have|had) (?:i|we) been (?:driving|on the road)\\b|\\b(?:i|we) (?:have )?(?:driven|drove|been driving) (?:for )?how long\\b|\\bkitni der se (?:gaa?di )?(?:chala|chal|drive)\\w*|कितनी देर से (?:गाड़ी )?(?:चला|चल|ड्राइव)")

    // ---- radio
    sealed interface Radio { data class Tune(val mhz: Float) : Radio; data class Station(val name: String) : Radio; data object On : Radio; data object Off : Radio; data object Next : Radio; data object Previous : Radio; data object Save : Radio }
    private val FM = re("\\b(?:fm|f m|radio|mega ?hertz|mhz|station)\\b|रेडियो|एफ ?एम|स्टेशन|मेगाहर्ट्ज")
    private val NUMBER = re("\\b(8[7-9]|9\\d|10[0-8])(?: ?(?:\\.|point|dot|पॉइंट|पॉइन्ट|दशमलव) ?| )(\\d)\\b|\\b(8[7-9]|9\\d|10[0-8])\\b")
    private val UP = re("\\b(?:next|agla|agli|aage)\\b|अगला|अगली|अगले"); private val DOWN = re("\\b(?:previous|last|pichhla|pichla|pichhli|pichli)\\b|पिछला|पिछली")
    private val OFF = re("\\b(?:off|stop|band|bandh|close)\\b|बंद"); private val STAR = re("\\b(?:save|store|remember|favou?rite|add)\\b|सेव|याद")
    fun radio(said: String, stations: List<Pair<String, Float>>): Radio? {
        val t = plain(said).replace("a i r", "air")
        stations.firstOrNull { (n, _) -> val k = Text.fold(n).lowercase(); k.length > 3 && k in t }?.let { return if (OFF.containsMatchIn(t)) Radio.Off else Radio.Station(it.first) }
        if (!FM.containsMatchIn(t)) return null
        if (re("\\b(?:petrol|police|gas|railway|train|metro|charging|cng|fuel|bus|service|nearest|nahi|don'?t)\\b|पेट्रोल|पुलिस|रेलवे|मेट्रो|मत").containsMatchIn(t)) return null
        val words = Normalizer.normalize(t).quantities.map { it.value.toFloat() }
        val m = NUMBER.find(t); val mhz = m?.let { if (it.groupValues[1].isNotEmpty()) "${it.groupValues[1]}.${it.groupValues[2]}".toFloat() else it.groupValues[3].toFloat() } ?: words.firstOrNull { it in 87.5f..108f }
            ?: words.zipWithNext().firstOrNull { (a, b) -> a in 87f..108f && a % 1f == 0f && b in 0f..9f && b % 1f == 0f }?.let { (a, b) -> a + b / 10f }
        return when { OFF.containsMatchIn(t) -> Radio.Off; mhz != null && mhz in 87.5f..108f -> Radio.Tune(mhz); STAR.containsMatchIn(t) && re("station|स्टेशन|channel|this|yeh|ye|यह").containsMatchIn(t) -> Radio.Save
            UP.containsMatchIn(t) -> Radio.Next; DOWN.containsMatchIn(t) -> Radio.Previous
            re("^(?:please |zara |ज़रा )?(?:(?:turn|switch|put) on|open|start|play|tune)?(?: the| some)? ?(?:fm|radio|f m)(?: radio)?(?: (?:on|karo|kar do|chalao|chala do|chalu karo|chalu kar do|lagao|laga do|kholo|khol do|bajao|baja do|please|zara))*$|^(?:ज़रा )?(?:रेडियो|एफ ?एम)(?: रेडियो)?(?: (?:चालू|चलाओ|चला|लगाओ|लगा|खोलो|बजाओ|ऑन|करो|कर|दो))*$").matches(t) -> Radio.On
            else -> null }
    }

    // ---- web
    sealed interface Web { data class Search(val what: String) : Web; data class Site(val address: String) : Web; data object Open : Web; data object Close : Web; data object Back : Web; data object Forward : Web; data object Reload : Web; data object Down : Web; data object Up : Web }
    private val SITE = Regex("\\b((?:www\\.)?[a-z0-9-]{2,}(?:\\.[a-z0-9-]{2,})*\\.(?:com|in|org|net|co|gov|edu|info|news|io|tv))\\b", RegexOption.IGNORE_CASE)
    private const val NET = "(?:the )?(?:web|internet|net|google|browser|online)"
    private val FIND = listOf(
        re("^(?:please |can you |could you )?(?:search|look|find)(?: up)?(?: (?:on |in )?$NET)(?: for| about)? (.+)$"), re("^(?:please |can you |could you )?(?:search|look up|find|look for)(?: for)? (.+?) (?:(?:on|in|from) $NET|online)$"), re("^(?:please )?google (?!maps?\\b|kholo\\b|chalao\\b|assistant\\b|pe\\b|par\\b|par\\b|map\\b)(.+?)(?: karo| kar do)?$"),
        re("^(?:please |zara )?(?:web|internet|net|google|browser)(?: (?:pe|par|per|mein|me))? (.+?) (?:search|dhoondh?o|dhundh?o|dekho|khojo|find|dhoondh? do|search karo|search kar do)(?: karo| kar do| do)?$"), re("^(.+?) (?:ko )?(?:web|internet|net|google)(?: (?:pe|par|per|mein|me))? (?:search|dhoondh?o|dhundh?o|dekho|khojo|karo)(?: karo| kar do| do)?$"),
        re("^(?:ज़रा )?(?:वेब|इंटरनेट|नेट|गूगल)(?: (?:पर|पे|में))? (.+?) (?:सर्च|ढूँढो|ढूंढो|खोजो|देखो)(?: (?:करो|कर दो|दो))?$"), re("^(.+?) (?:को )?(?:वेब|इंटरनेट|नेट|गूगल)(?: (?:पर|पे|में))? (?:सर्च|ढूँढो|ढूंढो|खोजो|देखो|करो)(?: (?:करो|कर दो|दो))?$"))
    private val BROWSER = re("\\b(?:web ?browser|browser|internet browser)\\b|ब्राउज़र|^(?:open|show)(?: me)?(?: the)? (?:web|internet|google)$|^(?:google|internet) (?:kholo|khol do|open karo)$|^(?:गूगल|इंटरनेट) (?:खोलो|खोल दो)$")
    /** [open]: the browser is on the screen, so "go back" and "scroll down" are about it. */
    fun web(said: String, open: Boolean): Web? {
        val t = plain(said).replace(Regex(" ?\\bdot (?=com|in|org|net|co|gov|info)\\b"), ".")
        if (re("\\bmaps?\\b|मैप|youtube|यूट्यूब").containsMatchIn(t) && !SITE.containsMatchIn(t)) return null
        for (f in FIND) f.find(t)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() && !BROWSER.matches(it) }?.let { return Web.Search(it) }
        SITE.find(t)?.let { return Web.Site(it.groupValues[1].lowercase()) }
        if (BROWSER.containsMatchIn(t)) return if (OFF.containsMatchIn(t) || re("\\b(?:close|exit|hatao)\\b|हटा").containsMatchIn(t)) Web.Close else Web.Open
        if (!open) return null
        return when { re("^(?:please )?(?:go )?back(?: karo)?$|\\bprevious page\\b|\\bpeeche (?:jao|chalo)\\b|\\bwapas\\b|पीछे जाओ|वापस|पिछला पेज").containsMatchIn(t) -> Web.Back; re("^(?:go )?forward$|\\bnext page\\b|अगला पेज").containsMatchIn(t) -> Web.Forward
            re("\\b(?:reload|refresh)\\b|रीलोड|रिफ्रेश").containsMatchIn(t) -> Web.Reload; re("\\bscroll up\\b|\\bpage up\\b|\\bupar (?:karo|jao|scroll)\\b|ऊपर (?:करो|जाओ|स्क्रॉल)").containsMatchIn(t) -> Web.Up
            re("\\bscroll(?: down)?\\b|\\bpage down\\b|\\b(?:neeche|niche) (?:karo|jao|scroll)\\b|नीचे (?:करो|जाओ|स्क्रॉल)|स्क्रॉल").containsMatchIn(t) -> Web.Down; re("^(?:close|band karo|बंद करो|close (?:it|this|the page|page))$").matches(t) -> Web.Close; else -> null }
    }
}
