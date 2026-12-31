package com.gemai.gemvoice.nlu

/**
 * What the recogniser on the unit makes of car words when the fan is on: "meeting" for heating, "Y पर" for वाइपर. Collected from
 * commands two people read out on the head unit, heard again under the unit's own noise. Every entry needs words around it
 * that leave no doubt: a meeting of a seat is its heating, a meeting on Tuesday stays one.
 */
internal object Misheard {
    private val opt = RegexOption.IGNORE_CASE
    /** Whole words, in either script. */
    private fun w(re: String) = Regex("(?<=^|\\s)(?:$re)(?=\\s|$)", opt)
    private const val DO = "कर|करो|चालू|ऑन|लगा|लगाओ|on|kar|karo|chalu"
    private const val ONOFF = "चालू|बंद|ऑन|ऑफ|शुरू|जला|जलाओ|जला दो"
    private val TABLE: List<Pair<Regex, String>> = listOf(
        // seats
        Regex("(?<=(?:सीट|seat|स्टीयरिंग|steering|व्हील|wheel) (?:की |का |के )?)(?:meeting|मीटिंग|लिटिंग|फील्डिंग|फीडिंग|हिटिंग|hitting|feeding|kitting|eating|ईटिंग)(?=\\s|$)", opt) to "हीटिंग",
        w("(?:seed|sweet|sheet|sit)(?= (?:का|की|को|position|हीट|हीटर|गरम|गर्म|पीछे|आगे|heating|heater))") to "सीट", Regex("(?<=की |का |को )(?:sheet|seed|sweet)(?= (?:गरम|गर्म|ठंड|heat))", opt) to "सीट",
        Regex("(?<=(?:सीट|स्टीयरिंग|दोनों|केबिन|गाड़ी) )(?:धर्म|गर्ल्स|कर्म|गर्व|गर्भ)(?= कर)") to "गर्म", Regex("(?<=सीट )(?:beat|bed|बीट|बैड)(?= (?:लगा|बांध|पहन|नहीं))", opt) to "बेल्ट",
        // wipers
        w("(?:Y|वाई|वाय|पाए|वाइ|why)(?: |-)?(?:पर|per)(?= (?:$ONOFF|चला|चलाओ|चला दो|तेज|तेज़|फुल|फास्ट|धीमे|रोक))") to "वाइपर",
        // lights
        Regex("(?<=^|\\s)(?:फॉर्म|फार्म|फोम|फॉम|फोन|form|farm)(?= (?:लाइट|light))", opt) to "फॉग", Regex("(?<=रंग की |rang ki )(?:बूट|मूव|वुड|मूल|boot|move|wood|good)(?= (?:लाइट|light))", opt) to "मूड",
        Regex("(?<=(?:की|के|वाली|का) )(?:live|लाइव|लाईव)(?= (?:$ONOFF))", opt) to "लाइट", Regex("\\breading (?:land|line|lamb|limb|limp|lam)\\b", opt) to "reading lamp", w("(?:स्वीन|स्क्वीन|स्कीन|स्वीट|स्प्रिंग)(?= की (?:रोशनी|ब्राइटनेस|चमक|लाइट))") to "स्क्रीन",
        // windows and doors
        w("(?:आदि|आदी)(?= (?:खोल|बंद|नीचे|ऊपर))") to "आधी", w("(?<=(?:लॉक|खिड़की|दरवाज़ा|दरवाजा|डिक्की|सनरूफ|बूट|बोनट|विंडो) )खेल(?= (?:दो|लो|दीजिए))") to "खोल",
        w("(?:open|ओपन) (?:dickley|dickie|dickey|dicky|dickli|digi|dcky)") to "open dikki", Regex("\\bopen (?:the )?front$", opt) to "open the frunk", Regex("\\bchild (?:look|lok|log|block|clock)\\b(?= (?:work|on|off|go|warm|war|चालू|बंद|ऑन|ऑफ))", opt) to "child lock",
        // climate
        Regex("^ऐसी(?= (?:को |ऑटो|चालू|बंद|ऑन|ऑफ|कूल|कम|तेज|फुल))") to "एसी", w("(?:primit|climit|primate|climet|प्राइमेट|क्लाइमेक्स)(?= (?:को|on|ऑटो|auto))") to "climate", Regex("\\b(?:outside|fresh) ear\\b", opt) to "outside air",
        Regex("(?<=temperature (?:to|at|be) )20([1-9])\\b", opt) to "2$1",
        // sound and songs
        Regex("(?<=(?:आवाज़|आवाज|वॉल्यूम) )(?:दीदी|दी ही|दि ही|टीवी|धनी|दिमी|धिमी|डीबी|थी मी|धीमे)(?= कर)") to "धीमी", Regex("(?<=(?:गाना|गाने|गीत|भजन) )सुना$") to "सुनाओ", Regex("\\bon (?:your day|your tube|you tube|utube|youth)$", opt) to "on YouTube",
        // people and messages
        w("(?:बॉम्ब|मॉब|मोम|मॉप|bomb|mob)(?= को (?:कॉल|फ़ोन|फोन|मैसेज|call|phone|message))") to "मॉम", Regex("(?<=\\S (?:को|ko) )(?:फ़िल्म|फिल्म|फूल|फुल|वोट|लोन|फ़ोर्न|film|vote|loan)(?= (?:लगा|कर|मिला|lag|kar))", opt) to "फ़ोन", w("(?<=(?:को|ko) )(?:कौल|कोल|कॉर्ल|cole|coal)") to "कॉल",
        Regex("(?<=(?:को|ko) )रोक(?= (?:करो|कर दो|लगाओ|लगा दो))") to "फ़ोन", Regex("^(?:nick|nik|lick|lik) ?(?:lo|low|mo)\\b", opt) to "लिख लो", Regex("\\bparkings?,? (?:snot|not|slut|slott|slots?) (?=\\d)", opt) to "parking slot ", Regex("(?<=(?:पिलर|नंबर|स्लॉट|गेट|फ्लोर) )बारा(?=\\s|$)") to "12",
        // places
        w("(?:मस्ती की|मस्दी की|मज़?दीकी|नस्ती की|नज़दी की|नस्दीकी|मजदिकी)(?= (?:पेट्रोल|अस्पताल|हॉस्पिटल|चार्जिंग|charging|एटीएम|ATM|होटल|पंप|रेस्टोरेंट|petrol|hospital))") to "नज़दीकी", Regex("(?<=घर) (?:में|पे|पर|को)(?= (?:चलो|चल$|ले चलो))") to "",
        w("(?:beriani|berani|briyani|biriani|viryani)") to "biryani",
        // how somebody is: what matters most to get right
        Regex("(?:एक|ऐक|इक) ?सी ?डें?ट") to "एक्सीडेंट", Regex("(?<=(?:शराब|दारू|बीयर) )भी(?= (?:रखी|ली|कर))") to "पी", Regex("\\bfeel(?:ing)? (?:car ?set|carsic|car sic|car sick|car seek|carsik)\\b", opt) to "feel carsick",
        Regex("\\bmy back is (?:painting|panting|pinning|winning|penning)\\b", opt) to "my back is paining", Regex("\\bmy (?:teeths?|teens|seats?|deep|tea|tits) (?:is our|are|is|our) (?:chattering|shuttering|shattering)\\b", opt) to "my teeth are chattering",
        Regex("(?<=\\b(?:car|brakes?|gaadi|it) )is in (?=(?:slow|stop|start|work|mov|charg)\\w*ing\\b)", opt) to "isn't ")

    fun right(t0: String): String { var t = t0; for ((r, x) in TABLE) t = r.replace(t, x); return kindly(t) }

    /** "रास्ता बताएं", "खिड़की खोलिए", "मैसेज भेजिएगा": asked for politely, or misheard so, it is the same request. Not when it asks something. */
    private fun kindly(t: String): String {
        if (!Text.hasDevanagari(t) || ASKS.containsMatchIn(t)) return t
        return SHORT.replace(LONG.replace(GIVE.replace(MAKE.replace(t, "करो"), "दो"), "$1ाओ"), "$1ो")
    }
    private val ASKS = Regex("(?<=^|\\s)(?:क्या|कैसे|कब|कहाँ|कहां|कौन|क्यों|हम|मैं|कि|याद|ताकि|अगर|मुझे|मुझको)(?=\\s|$)")
    private val MAKE = Regex("(?<=^|\\s)(?:कीजिए|कीजिये|कीजिएगा|करिए|करिये|करें|कराओ|करा)$"); private val GIVE = Regex("(?<=\\S )(?:दीजिए|दीजिये|दीजिएगा|दें|देंगे)$")
    private val LONG = Regex("(?<=^|\\s)(बत|दिख|लग|चल|बज|सुन|जल|बुझ|हट|बढ़|घट|घुम|जग|मिल)ा(?:इए|इये|इएगा|एं|एँ|ए|एगा|ओगे)$"); private val SHORT = Regex("(?<=^|\\s)(खोल|भेज|रोक|ढूंढ|ढूँढ|लिख|बोल|रख|पढ़|बदल)(?:िए|िये|िएगा|ें|ोगे)$")
}
