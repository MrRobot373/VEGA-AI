package com.gemai.gemvoice.nlu

/**
 * People give the reason first and the request after it: "I need to pay the toll, lower my window", "bahut garmi hai
 * khidki khol do". This finds the request, and says which seat a person means ("my wife's window").
 */
object Clauses {
    private val opt = RegexOption.IGNORE_CASE

    private const val PERSON = "(?:wife|husband|hubby|partner|girlfriend|boyfriend|friend|mother|mom|mum|mummy|father|dad|papa|sister|brother|boss|colleague|guest|co-?driver|co-?passenger|biwi|patni|pati|dost|behen|didi)"
    private const val PART = "(?:front )?(?:seat|window|side|door|sheesha|shisha|khidki|glass|darwaza|gate)"
    private val THEIRS = Regex("\\b(?:my |mere |meri |the )?$PERSON(?:'s|s| s| ki| ke| ka) (?:side (?:ki |ka |ke |wali |wala )?|taraf (?:ki |ka )|wali |wala )?($PART)\\b", opt)
    private val HERS = Regex("\\b(?:her|his) ($PART)\\b", opt)
    private val FOR_THEM = Regex("\\b(?:open|get|unlock|pop) (?:the|a|up the) door (?:for|and let)(?: my| the)? $PERSON(?: in| out)?\\b", opt)
    private val BACK_PEOPLE = Regex("\\b(?:the |my )?(?:kids?|children|people|passengers?|folks|guys|ones|everyone) (?:in|at|on) the back(?: seat)?(?:'s|s)? ($PART)s?\\b", opt)
    private val THEIRS_HI = Regex("(?:मेरी |मेरे )?(?:पत्नी|बीवी|पति|दोस्त|मम्मी|माँ|मां|पापा|भाई|बहन|दीदी) (?:की|के|का) (?:तरफ (?:की|का|वाली|वाला) |साइड (?:की|का|वाली|वाला) )?(सीट|खिड़की|शीशा|शीशे|साइड|दरवाज़ा|दरवाजा)")

    /** "Her window", "my wife's seat", "मम्मी की सीट": the seat beside the driver. */
    fun people(s: String): String {
        var t = THEIRS_HI.replace(s) { "पैसेंजर ${it.groupValues[1]}" }
        if (!Regex("\\b(?:wife|husband|partner|friend|her|his|mother|mom|mum|mummy|father|dad|papa|sister|brother|boss|colleague|guest|driver|passenger|biwi|patni|pati|dost|behen|didi|back)\\b", opt).containsMatchIn(t)) return t
        t = FOR_THEM.replace(t, "open the passenger door")
        t = BACK_PEOPLE.replace(t) { "rear ${it.groupValues[1]}" }
        return HERS.replace(THEIRS.replace(t) { "passenger ${it.groupValues[1]}" }) { "passenger ${it.groupValues[1]}" }
    }

    private const val STATE = "opened|open|closed|shut|locked|unlocked|(?:turned|switched) (?:on|off)|on|off|lowered|raised|folded"
    private val DESIRED = Regex("^(?:(?:please|can you|could you|can we|could we|would you|will you|kindly|just) )*(?:i'?d (?:like|love)|i would (?:like|love)|i want|i need|we want|we need|we'?d like|(?:could|can) (?:we|i) have|make sure|see to it|see|ensure|get|have|keep|leave|let)(?: that)? " +
        "((?:the |my |all |both |a |our |every |all the |all my |it )(?!.*\\b(?:to|when|if|because|and)\\b.*\\b(?:is|are)\\b)(?:\\S+ ){0,5}?\\S+?) (?:to be |is |are |be |stays? )?($STATE)(?: up)?(?: if (?:that'?s|it'?s|its|thats) (?:ok|okay|alright|fine|possible|all right))?(?: please| for me| now| too| then| thanks)*$", opt)
    private val LET_IT = Regex("^((?:the |my )?(?:\\S+ ){0,3}(?:door|window|boot|trunk|sunroof|seat|lights?|ac|fan|wipers?)),? (?:let it|get it|i want it|have it|make it|keep it)(?: be)? ($STATE)(?: please)?$", opt)

    /** "I'd like the passenger door opened if that's okay", "make sure all the windows are shut": the plain command. */
    fun plain(s: String): String {
        val t = s.trim().trimEnd('.', '!')
        if (Regex("^(?:message|text|send|tell|note|remind|call|ask)\\b", opt).containsMatchIn(t)) return s
        val m = DESIRED.matchEntire(t) ?: LET_IT.matchEntire(t) ?: return GATE.replace(s, "darwaza ")
        val thing = m.groupValues[1].trim().replace(Regex("^it "), ""); val state = m.groupValues[2].lowercase()
        return when (state) {
            "open", "opened" -> "open $thing"; "closed", "shut" -> "close $thing"; "locked" -> "lock $thing"; "unlocked" -> "unlock $thing"
            "lowered" -> "lower $thing"; "raised" -> "raise $thing"; "folded" -> "fold $thing"
            else -> "turn ${if (state.endsWith("off")) "off" else "on"} $thing"
        }
    }
    /** "Mere side ka gate kholo": a car door is often called a gate. */
    private val GATE = Regex("\\bgate (?=(?:zara |thoda |please )*(?:khol|band|bandh|lock|unlock|open|close))", opt)

    /** Where an English request begins, when the words before it are not part of it ("I want to open…", "he opened…"). */
    private const val VERB = "(?:turn|switch|open|close|shut|lower|raise|roll|wind|set|lock|unlock|start|stop|play|call|ring|phone|take (?:me|us)|get (?:me|us|the|my|all|rid|her|his|them|it)|find|show|bring|push|pull|move|slide|put|pop|heat|" +
        "warm|cool|kill|crank|drop|send|clean|clear|wipe|wash|skip|pause|mute|give (?:me|us|the|my)|make (?:it|the|my)|let (?:me|us|some|the|in)|fold|hang|pick|reject|answer|read|dim|dip|flash|keep|navigate|head|crack|bump|increase|decrease|reduce|text|remind|blow|use|do something|level (?:one|two|three|\\d))"
    private val START = Regex("(?:(?<=[\\s,;.!])(?:so |then |and |just |please |kindly |can you |could you |would you |will you |now |quickly )*(?=$VERB\\b))", opt)
    private val NOT_BEFORE = Regex("(?:\\b(?:to|i|we|you|he|she|they|it|would|can|could|will|should|must|may|might|not|don'?t|didn'?t|doesn'?t|never|or|the|a|an|my|your|his|her|their|our|this|that|i'?ll|we'?ll|let|help|for|of|in|on|with|and|please|just|then|so|too|very|really|quite|bahut|bohot|zyada|kindly))$", opt)
    private val HINDI_END = Regex("(?<=\\s)(?:hai|hain|hoon|hun|raha|rahi|rahe|gaya|gayi|gaye|है|हैं|हूँ|हूं|रहा|रही|रहे|गया|गई|गयी|गए)(?:\\s+(?:hai|hain|hoon|hun|है|हैं|हूँ|हूं))?(?:\\s+(?:toh|to|isliye|तो|इसलिए|zara|ज़रा))?\\s+(?=\\S+\\s+\\S+)", opt)
    /** The words before are somebody's reported words, a condition or a story: what follows is not a request to the car. */
    private val REPORT = Regex("\\b(?:said|says|told|asked|asks|telling|if|unless|whenever|when|because|before|after|while|until|nobody|never|bola|boli|bole|kaha|kehta|kehti|agar|jab|kyunki|don'?t|do not|remind|message|text|note|tell|write|send)\\b|अगर|जब|बोला|बोली|कहा|क्योंकि|मत|मैसेज|याद|नोट", opt)
    private val LATER = Regex("\\b(?:later|tomorrow|yesterday|someday|next (?:week|time|month)|last (?:week|night|time|month))\\b", opt)

    /** The head only describes something ("I need to pay the toll", "bahut garmi hai"); it doesn't ask for anything. */
    fun isStatement(head: String): Boolean = (STATEMENT.containsMatchIn(head) || HINDI_TAIL.containsMatchIn(head)) && !Regex("\\b(?:karo|kar do|kardo|kijiye|please|can you|could you|will you|would you)\\b|करो|कर दो|कीजिए", opt).containsMatchIn(head) &&
        !THING_ONLY.matches(head.trim())
    /** "My seat", "the back window": a thing, about which nothing has been said yet ("my seat heat two"). */
    private val THING_ONLY = Regex("(?:(?:the|my|our|this|that|mera|meri|mere)\\s)?(?:\\S+\\s){0,2}(?:seats?|windows?|doors?|lights?|mirrors?|wipers?|fan|ac|volume|temperature|boot|trunk|sunroof|steering(?: wheel)?)", opt)
    private val STATEMENT = Regex("^(?:i|i'?m|i'?ve|we|we'?re|we'?ve|it|it'?s|my|the|there|there'?s|this|that|that'?s|too|so|what a|looks?|some|someone|somebody|everyone|entering|going|coming|getting|raining|stopping|leaving|approaching|passenger(?=\\s(?:is|feels|wants|looks|says))|bahut|mujhe|hum|main|mai|bahar|andar|mere|meri|hamare|aage|peeche|barish|baarish)\\b", opt)
    private val HINDI_TAIL = Regex("(?:\\b(?:hai|hain|hoon|hun|raha|rahi|rahe|gaya|gayi|gaye)|है|हैं|हूँ|हूं|रहा|रही|रहे|गया|गई|गयी|गए)$", opt)

    /** Every way to cut [text] into a reason and a request, the longest request first. */
    /** "Main door jaaun to gaadi khud | lock ho jaye": the first half is no reason, it is when. */
    private val BY_ITSELF = Regex("\\b(?:khud|khudse|apne aap|automatically|by (?:your|it)self)\\s*$|(?:खुद|ख़ुद|अपने आप)\\s*$", opt)
    fun requests(text: String): List<Pair<String, String>> {
        val s = text.trim()
        val at = sortedSetOf<Int>()
        for (m in Regex("[,;.!?—–-]+\\s+").findAll(s)) at += m.range.last + 1
        for (m in START.findAll(s)) if (m.range.first > 0 && !NOT_BEFORE.containsMatchIn(s.substring(0, m.range.first).trimEnd())) at += m.range.first
        for (m in HINDI_END.findAll(s)) at += m.range.last + 1
        return at.mapNotNull { i ->
            val head = s.substring(0, i).trim(' ', ',', ';', '.', '!', '-', '–', '—'); val tail = s.substring(i).trim(' ', ',', ';', '.', '!', '-', '–', '—')
            if (head.split(' ').size < 2 && head.length < 6 || tail.length < 4 || tail.split(' ').size < 2 || REPORT.containsMatchIn(head) || LATER.containsMatchIn(tail) || BY_ITSELF.containsMatchIn(head)) null else head to fill(head, tail)
        }
    }

    private val NOUN = Regex("\\b(?:(?:my|the|driver|driver'?s|passenger|rear|front|back|left|right|co-?driver)\\s+)*(?:seat|window|windows|door|boot|trunk|sunroof|windscreen|windshield|wipers?|headlights?|lights?|music|song|volume|ac|fan|steering wheel|steering)\\b", opt)
    private val OUT = Regex("\\b(?:get out|step out|getting out|utarna|bahar (?:jana|nikalna|aana))\\b|उतरना|बाहर (?:जाना|निकलना)", opt)
    private val A_DOOR = Regex("(?<!\\S)(?:the |my |mera |mere |meri )?(?:door|gate|darwaza|darwaaza|दरवाज़ा|दरवाजा|गेट)(?!\\S)", opt)
    private val RID = Regex("(?:please )?(?:get rid of|kill|lose|ditch|end) (?:it|them|that|those|these)(?: please| now)?", opt)
    private val AIR = Regex("\\b(?:cool|warm|heat|chill)\\b", opt)
    private val IT = Regex("\\b(?:it|them|that)\\b", opt)
    /** "The passenger seat is cold, heat it": "it" is the seat. */
    private val REARWARD = Regex("\\b(?:out (?:of )?the (?:back|rear)|behind(?: me| us)?|rear|back (?:glass|window|screen|windscreen)|pee?che|pichh?l[aei])\\b|पीछे|पिछल", opt)
    private val WIPING = Regex("\\b(?:wipers?|glass|windscreen|windshield)\\b|वाइपर", opt)
    private fun fill(head: String, tail0: String): String {
        // "I can't see out the back, run that wiper": the one at the back.
        val tail = if (REARWARD.containsMatchIn(head) && !REARWARD.containsMatchIn(tail0)) WIPING.find(tail0)?.let { m -> tail0.replaceRange(m.range, (if (m.value.first() > '\u0900') "रियर " else "rear ") + m.value) } ?: tail0 else tail0
        // "Too distracting, get rid of them": them is whatever was switched on just now.
        RID.matchEntire(tail)?.let { return "turn it off" }
        // "I want to get out, open the door": whoever is talking means their own door.
        if (OUT.containsMatchIn(head)) A_DOOR.find(tail)?.let { return tail.replaceRange(it.range, "driver door") }
        if (!IT.containsMatchIn(tail) || NOUN.containsMatchIn(tail)) return tail
        val noun = NOUN.findAll(head).lastOrNull()?.value ?: return tail
        // "The windows are fogging up, cool it down": the cabin is cooled, not the windows.
        if (AIR.containsMatchIn(tail) && !Regex("seat|steering", opt).containsMatchIn(noun)) return tail
        return IT.replaceFirst(tail, Regex.escapeReplacement(noun))
    }
}
