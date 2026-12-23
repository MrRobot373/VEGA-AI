package com.gemai.gemvoice.nlu

/**
 * Turns of phrase that mean something plain: "bolt the doors", "we're low on juice", "take the chill off". They are put
 * into the plain words before anything else reads the sentence, so the rest of Gem only has to know those.
 */
object Everyday {
    private val opt = setOf(RegexOption.IGNORE_CASE)
    private const val THE = "(?:the |my |our |this |that |these |those )?"
    /** Anywhere in the sentence: only these words change. */
    private val WORDS: List<Pair<Regex, String>> = listOf(
        "\\bbolt $THE(doors?|car)\\b" to "lock the $1",
        // "Bijli bachao" saves electricity; "bachao" on its own is a cry for help.
        "\\b(bijli|battery|charge|petrol|diesel|fuel|gas|energy|power|pa+ni|paisa|paise|kharcha|time|bill?) (?:ko |ka |ki |ke |bhi |tho[dr][aie] )*bacha(?:o|na|iye| lo| do)\\b" to "$1 kam kharch karo", "(बिजली|बैटरी|पेट्रोल|डीज़ल|ईंधन|पैसा|पैसे|खर्चा|पानी|समय) (?:को |भी |थोड़[ाीे] )*बचा(?:ओ|ना|इए| लो| दो)" to "$1 कम खर्च करो",
        "\\bsteer(?:ing)? ring\\b" to "steering", ",? ?(?:but |and |par |lekin )?leave (?:the |my )?(?!it\\b)(?:\\w+ ){1,2}alone\\b" to "",
        "\\bback (?=wipers?\\b|wind ?(?:screen|shield)\\b)" to "rear ", "\\b(?:pee?che|pichh?e) (?:ka|ke|ki|wala|wale|wali) (?=wiper)" to "rear ", "पीछे (?:का|के|की|वाला|वाले) (?=वाइपर)" to "रियर ",
        // "Main door jaaun to": when I go far, not a main door.
        "\\b(main|mai|mein|hum) door (?=ja)" to "$1 dur ",
        "\\b(?:condensation|moisture|mist) (?=(?:on|off|from)\\b)" to "fog ", "\\bmy (?:toes|soles|ankles)\\b" to "my feet",
        "\\b(?:bum|bun|bottom|butt|seat) warmers?\\b" to "seat heating",
        "\\bparty lights?\\b" to "mood light",
        // "Put on some Arijit Singh": a name or a kind of music, unless it is something the car itself puts on.
        "^((?:please |can you |could you |gem,? )*)(?:put|throw|stick) on (?:some |a bit of |a little |a few )(?!(?:\\w+ )?(?:lights?|lighting|lamps?|heat\\w*|warmth|air|ac|a/c|cool\\w*|fan|speed|weight|wipers?|weather|clothes|make ?up|shoes|coffee|tea|brakes?|glass\\w*|music|songs?|tunes?|gaan[ae]|sunscreen|volume)\\b)(?=\\S)" to "$1play some ",
        // Heard so by the offline ears: "passenger side", "in dus minute".
        "\\b(?:sonsor|sunser|sanser|sanjar|pasinjar) (?=(?:side|site|seat|window|khidki|wal[aei])\\b)" to "passenger ", "\\b(?:dust|thus|dus|das) (?=minutes?\\b)" to "10 ",
        "\\btake the (?:chill|cold|edge) off(?: (?:a (?:bit|little)|in here))*" to "make it a bit warmer",
        "\\bthe other front seat\\b" to "the passenger seat",
        "\\b(?:bagal|bagl|side) ?wal[aei] (?=khidki|window|seat|sheesha|shisha)" to "passenger ", "बगल वाल[ाीे] (?=खिड़की|खिडकी|सीट|शीशा|शीशे)" to "पैसेंजर ",
        "\\bcha+ro+n? (?:indicators?|blinkers?)\\b" to "hazard light", "चारो[ंँ]? इंडिकेटर" to "हैज़र्ड लाइट",
        "\\b(?:all |completely |totally )?(?:steamed|misted) (?:up|over)\\b" to "fogged up",
        "\\b(?:owner'?s |user |car'?s |car )?(?:hand|instruction |user |owner'?s )book\\b" to "car manual",
        "\\bnudge me\\b" to "remind me", "\\bget (?:hold of|a hold of|in touch with) (?=\\S)" to "call ", "\\bring up (?=\\S+$)" to "call ",
        "\\bmy (?:workplace|work place|place of work)\\b" to "work", "\\b(?:head|go|get|drive|take (?:me|us)) back to (?:the|my|our) (?:house|place|flat|apartment)\\b" to "go home",
        "\\b(?:write|make|take|jot) (?:down )?(?:a |me a )?note (?:that|of|to say)\\b" to "note that",
        "\\bma+[iy] free\\b" to "am i free", "\\bdo one thing\\s*,?\\s*(?=\\S)" to "", "\\bek kaa?m kar(?:o|na|iye|do)?\\s*,?\\s*(?=\\S)" to "", "एक काम करो\\s*,?\\s*(?=\\S)" to "",
        "\\bba+[iy]+s(?= (?:pe|par|degree|kar|rakh|set|pr))" to "22", "\\btei?s(?= (?:pe|par|degree|kar|rakh|set|pr))" to "23", "\\bchaubis(?= (?:pe|par|degree|kar|rakh|set|pr))" to "24",
    ).map { (r, to) -> Regex(r, opt) to to }

    /** The whole sentence says it, in whatever words come around it. */
    private val WHOLE: List<Pair<Regex, String>> = listOf(
        // Children and the rear windows or doors: to stop them is to lock, to let them is to unlock.
        "^(?:please )?(?:stop|prevent|block|keep|don'?t let|do not let|never let|don'?t allow|make sure) (?:my |the |our |mere |meri |hamare )?(?:kids?|child|children|baby|babies|toddlers?|son|daughter|little ones?|bachch?(?:on|o|e|a|i)|bacho+n?|bacche|baccho+n?) (?:can'?t |cannot |don'?t |do not )?(?:from )?(?:\\w+ ){0,6}?(?:windows?|khidk\\w+)\\b.*$" to "turn on the window lock",
        "^(?:please )?(?:stop|prevent|block|keep|don'?t let|do not let|never let|don'?t allow|make sure) (?:my |the |our |mere |meri |hamare )?(?:kids?|child|children|baby|babies|toddlers?|son|daughter|little ones?|bachch?(?:on|o|e|a|i)|bacho+n?|bacche|baccho+n?) (?:can'?t |cannot |don'?t |do not )?(?:from )?(?:\\w+ ){0,6}?(?:doors?|darwa+z\\w*)\\b.*$" to "turn on the child lock",
        "^(?:please )?(?:let|allow) (?:my |the |our |mere |meri |hamare )?(?:kids?|child|children|baby|babies|toddlers?|son|daughter|little ones?|bachch?(?:on|o|e|a|i)|bacho+n?|bacche|baccho+n?) (?:to )?(?:use|open|close|operate|control|play with|work) (?:\\w+ ){0,4}?windows?\\b(?: (?:buttons?|switch(?:es)?|controls?|too|again|now|themselves))*$" to "turn off the window lock",
        "^(?:my |the |our |mere |meri |hamare )?(?:kids?|child|children|baby|babies|toddlers?|son|daughter|little ones?|bachch?(?:on|o|e|a|i)|bacho+n?|bacche|baccho+n?) ko (?:peeche (?:ki|wali) )?khidk\\w+ (?:ke button )?\\w+ (?:mat|na) d(?:o|ena|ijiye|ijiyega)$" to "turn on the window lock", "^(?:मेरे |हमारे )?बच्च\\S+ को (?:पीछे की )?खिड\\S+ \\S+ (?:मत|ना|न) द(?:ो|ेना|ीजिए)$" to "विंडो लॉक चालू करो",
        "^(?:my |the |our |mere |meri |hamare )?(?:kids?|child|children|baby|babies|toddlers?|son|daughter|little ones?|bachch?(?:on|o|e|a|i)|bacho+n?|bacche|baccho+n?) ko darwa+z\\w* \\w+ (?:mat|na) d(?:o|ena|ijiye|ijiyega)$" to "turn on the child lock", "^(?:मेरे |हमारे )?बच्च\\S+ को दरवाज\\S+ \\S+ (?:मत|ना|न) द(?:ो|ेना|ीजिए)$" to "चाइल्ड लॉक चालू करो",
        // "No need for the hazards any more", "I don't need the air conditioning any longer"
        "^(?:there'?s |there is )?no (?:more )?need (?:for|of) $THE(.+?)(?: any ?(?:more|longer)| now)?$" to "turn off the $1",
        "^(?:i|we) (?:don'?t|do not|no longer) (?:need|want) $THE(ac|air ?con(?:ditioning|ditioner)?|fan|heat(?:er|ing)?|seat heating|hazards?(?: lights?)?|(?:head|fog|reading|mood)? ?lights?|wipers?|music|defrost(?:er)?)(?: on)?(?: any ?(?:more|longer)| now| running)?$" to "turn off the $1",
        "^(?:please )?(?:remember|memori[sz]e|save|store|keep) (?:how|where|the way) (?:my|the|this) seat (?:is|sits)\\b.*" to "save my seat position",
        "^(?:it'?s|it is|it feels|it'?s getting) (?:a (?:bit|little) |so |very |too |really |quite )*(?:stuffy|stale)(?: in here| inside)?$" to "turn on fresh air mode",
        "^(?:the |this )?(?:music|song|volume|sound|audio|radio|gaana|gana) (?:is |hai )?(?:too|way too|so|very|bahut|bohot|kaafi) (?:quiet|soft|low|faint|dheem[aie]|kam|halk[ai])(?: hai)?$" to "increase the volume",
        "^(?:the |this )?(?:music|song|volume|sound|audio|radio|gaana|gana) (?:is |hai )?(?:too|way too|so|very|bahut|bohot|kaafi) (?:loud|noisy|high|tez|zyada)(?: hai)?$" to "decrease the volume",
        "^(?:so |and |ok |okay )?how (?:do|can|should|would) (?:i|we) (?:get|go|drive) (?:back )?(home|to (?:the )?(?!settings|menu|manual|next|home screen|camera|page|screen|bottom|top|main)\\S.*?)(?: from here)?(?:,? (?:please )?(?:start|show|give)?(?: me)?(?: the)? (?:directions|navigation|route|way))?$" to "take me $1",
        "^(?=.*\\b(?:tunnel|dark|andhera|gufa)\\b).*\\b(?:head ?lamps?|head ?lights?|lights)\\b(?!.*\\b(?:off|band|dim|in here|inside|andar)\\b).*$" to "turn on the headlights",
        "^(?:no,? |please )*(?:close|shut) (?:everything|it all|all of (?:it|them))(?: up| please)*$" to "close all windows",
        // "I'll dip the beams myself, no automatic high beam": the automatic goes, the lights stay.
        "^.*\\bno auto(?:matic)? (high beams?|headlights?|wipers?|climate|locking|dimming)\\b.*$" to "turn off automatic $1", "^.*\\bautomatic (high beam|headlights?|wipers?|climate|locking) nahi(?:n)? chahiye\\b.*$" to "turn off automatic $1",
        // "If the windows are open, close them": closing them is all it takes.
        "^(?:if|in case) (?:the |my |any |all |any of the )?(windows?|doors?|sunroof|boot|trunk|bonnet|charge port) (?:is|are) (?:still )?(?:open|down|unlocked)[ ,]+(?:then )?(?:please )?(?:close|shut|lock|roll).*" to "close the $1",
        "^(?:if|in case) (?:the |my |any )?(a/?c|air conditioning|climate|fan|heater|(?:head|fog|cabin|mood|hazard)? ?lights?|headlights?|wipers?|music|seat heating) (?:is|are) (?:still )?on[ ,]+(?:then )?(?:please )?(?:turn|switch|shut|put|stop).*" to "turn off the $1",
        "^agar (\\S+(?: \\S+)?) (?:khul[aei]|on|chalu|chal rah[aei]|jal rah[aei]) (?:hui? |hue )?(?:ho|hai|hain)[ ,]+(?:to |toh )?.*\\b(?:band|bandh|off)\\b.*" to "$1 band karo", "^अगर (\\S+(?: \\S+)?) (?:खुल[ाीे]|ऑन|चालू|चल रह[ाीे]|जल रह[ाीे]) (?:हुई |हुए )?(?:हो|है|हैं|हों)[ ,]+(?:तो )?.*(?:बंद|ऑफ).*" to "$1 बंद करो",
        "^(?:please )?(?:stop|kill|cut|end) (?:this|that|the|all this|all that) (?:noise|racket|sound|din)(?: please| now)?$" to "mute the music",
        "^(?:please )?(?:aawaa?z|awaa?z|sound) (?:band|bandh) (?:karo|kar do|kardo|kar dena)\\b.*" to "mute the music", "^आवाज़? बंद (?:करो|कर दो)(?: .*)?" to "म्यूट करो",
        "^(?:i'?m |i am )?(?:bored|tired|sick) of (?:this|that)(?: one| song| track| music)?\\b.*" to "next song", "^(?:please |can you |could you )?play something (?:else|different)(?: please| now)?$" to "next song",
        "^(?:i )?(?:feel like|fancy|am in the mood for|'?m in the mood for|want to|wanna) (?:listen(?:ing)? to )?(?:something|some music|some tunes|music|a tune)$" to "play some music",
        "^(?:what|which)(?:'s| is)? (?:(?:am i|are we) (?:listening to|hearing)|(?:this|that) (?:song|tune|track)(?: called)?)(?: (?:right )?now)?$" to "what song is this",
        "^(?:i )?(?:love|like) (?:this|that)(?: one| song| track)?,? (?:save|keep|add|remember) (?:it|this|that)\\b.*" to "like this song",
        "^(?:(?:hey|so|ok|okay|help|oh no)[ ,]+)*(?:i'?m|i am|we'?re|we are|the car(?:'s| is)?|running|nearly|almost|going to|about to|gonna)\\b.*\\b(?:low on (?:juice|charge|battery|power)|(?:run|running|ran) (?:low|out)(?: of| on)? (?:battery|juice|charge|power))\\b.*" to "find a charging station",
        "^(?:so )?where can (?:i|we) (?:plug in|charge|top up the battery)\\b.*" to "find a charging station",
        "^(?:i|we)(?:'?ve got to|'?ve to| have to| need to| must| should| want to| gotta) (?:fill (?:up|her up|the tank)|tank up|refuel|get (?:some )?(?:petrol|fuel|gas))\\b.*" to "find a petrol pump",
        "^(?:i|we) (?:could (?:really )?(?:do with|use)|need|fancy|want|feel like|would (?:love|like)|am craving|'?m craving) (?:a |some |an? (?:good|nice|strong) )?(?:cup of )?(?:coffee|cappuccino|latte|espresso)(?: (?:now|please|right now|break))?$" to "i need coffee",
        "^(?:so )?where (?:can|could|do|should) (?:i|we) (?:leave|put|park|stop) (?:the |my |our )?(?:car|vehicle)?(?: (?:around|near|close to) here| nearby| here)?$" to "find parking nearby",
        "^(?:please )?(?:take|bring|show|get) me (?:to )?the maps?$" to "open maps",
        "^(?:i(?:'d like| want| need| would like) to |let me |can i |could i )?(?:look at|see|read|check|open|browse) (?:the |my )?car manual$" to "open the car manual",
        "^(?:are|is) (?:the|my|our|all)(?: the)? (?:wheels?|tyres?|tires?) (?:properly |fully |correctly |well )?(?:inflated|pumped(?: up)?|filled|flat)(?: (?:properly|enough|okay|ok))?$" to "check the tyre pressure",
        "^(?:what'?s|what is|tell me) (?:my|our) (?:pace|velocity)(?: (?:right )?now)?$" to "what's my speed",
        "^(?:am i|are we) (?:free|busy|booked|available)\\b.*" to "what's on my calendar",
        "^(?:how (?:far|long|much (?:further|farther|longer|time))|kitni door|kitna door|kitna time)(?: is it| more| left)? (?:to|till|until|from) $THE(?:destination|end)(?: from here)?$" to "when will we arrive",
        "^(?:(?:meri|hamari|humari) )?(?:manzil|destination) (?:abhi |aur )?(?:kitn[aei] (?:door|dur)).*" to "when will we arrive", "^(?:मेरी |हमारी )?(?:मंज़िल|मंजिल|डेस्टिनेशन) (?:अभी |और )?कितन[ाीे] दूर.*" to "कितनी देर में पहुँचेंगे",
        "^(?:how'?s|how is) (?:life|it going|everything|your day)(?: (?:going|gem|today|with you))*$" to "how are you",
        // "My toddler keeps pulling the rear door handle, stop him from opening it"
        "^(?=.*\\b(?:kids?|child(?:ren)?|toddler|baby|son|daughter|bachch?[ae]|bachch?on)\\b)(?=.*\\b(?:doors?|handles?|darwa+za)\\b)(?=.*\\b(?:stop|keep|prevent|can'?t|cannot|don'?t let|won'?t|not be able)\\b.*\\bopen(?:ing)?\\b).*" to "turn on the child lock",
        "^drop (?:the |my )?(driver|driver'?s|passenger|passenger'?s|rear left|rear right|left|right)(?: side)? (?:glass|window) (?:half ?way|half|a (?:bit|little|crack))$" to "open the $1 window halfway",
    ).map { (r, to) -> Regex(r, opt) to to }

    /** "Headlight aur wiper dono chala do", "AC aur fan dono band karo": one verb for both. */
    private val BOTH = Regex("^(.{2,30}?) (?:aur|and|और) (.{2,30}?) (?:dono|both|दोनों) (?:ko |को )?(.{2,25})$", opt)
    /** Telling Gem off is not telling it to do the thing. */
    private val COMPLAINT = Regex("^(?:please )?(?:stop asking(?: me)?|quit asking(?: me)?|nobody (?:asked|told|wanted) you|no one (?:asked|told|wanted) you|(?:i|we) (?:didn'?t|never|did not) (?:ask|tell) you|who (?:asked|told) you)\\b|^(?:you|gem,? you) (?:sound|look|seem) (?:tired|sleepy|sad|happy|bored|angry|cold|hot)\\b", opt)

    private val LEAD_IN = Regex("^(?:(?:please|zara|bhai|arre|are|suno|yaar|acha|achha|hey|ok|okay|so|umm?|प्लीज़|ज़रा|सुनो|अरे|भाई|यार|अच्छा)[ ,]+)+", opt)

    fun tellingOff(t: String): Boolean = COMPLAINT.containsMatchIn(t.trim())

    /** "Can you open the sunroof?" is a request, question mark or not; "can you tell me …?", "can you drive by yourself?" ask. */
    private val POLITE_QUESTION = Regex("^((?:(?:hey|hi|please|okay|ok|so|gem|yaar|bhai)[ ,]+)*(?:can|could|will|would|can'?t|won'?t) (?:you|u|we) (?:please |kindly |just |possibly |maybe )*(?!(?:tell|say|explain|describe|hear|understand|see|drive|park|remember|speak|talk|do|be|help|help me|feel|think|know|recommend|suggest|swim|fly|tow)\\b)[a-z]+\\b.*?)\\s*\\?+$", opt)

    /** "Select ocean theme?": a recogniser's question mark after a command. */
    private val COMMAND_WITH_MARK = Regex("^((?:please )?(?:select|move|find|show|mute|turn|switch|set|activate|enable|disable|open|close|play|start|stop|increase|decrease|raise|lower|fold|unfold|lock|unlock|vent|put|make|call|navigate|take)\\b(?!.*\\b(?:or|right|correct|okay|ok|na|kya)\\s*\\?).*?)\\s*\\?+$", opt)
    private const val VERB = "kar|khol|chala|laga|baja|badha|ghata|hata|rok|dikha|bata|suna|bhej|rakh|jala|bujha"
    /** "AC on kar sakte ho kya?", "khidki khol doge?": asked for, however politely ("khud" asks about the car). */
    private val KAR_SAKTE_HO = Regex("(?<!khud )(?<!madad )(?<!help )(?<!\\S)($VERB) (?:sakt[ei] (?:ho|hain)|do ?g[ei]|denge|dengi|paoge|sakog[ei])(?: kya| na| please| yaar)*\\s*\\??$", opt)
    private val KAR_SAKTE_HO_HI = Regex("(?<!ख़ुद )(?<!खुद )(?<!मदद )(?<!हेल्प )(?<!\\S)(कर|खोल|चला|लगा|बजा|बढ़ा|घटा|हटा|रोक|दिखा|बता|सुना|भेज|रख|जला|बुझा) (?:सकत[ेी] (?:हो|हैं)|दोग[ेी]|देंग[ेी]|पाओग[ेी])(?: क्या| ना| प्लीज़)*\\s*\\??$")

    fun plain(t0: String): String {
        var t = POLITE_QUESTION.replace(t0.trim(), "$1")
        t = COMMAND_WITH_MARK.replace(t, "$1")
        t = KAR_SAKTE_HO.replace(t) { m -> "${m.groupValues[1]} do" }; t = KAR_SAKTE_HO_HI.replace(t) { m -> "${m.groupValues[1]} दो" }
        for ((r, to) in WORDS) t = r.replace(t, to)
        BOTH.find(t.trim())?.let { m -> val (a, b, verb) = m.destructured; t = "$a $verb ${if (Regex("[\\u0900-\\u097f]").containsMatchIn(verb)) "और" else "aur"} $b $verb" }
        val s = LEAD_IN.replace(t.trim().trimEnd('.', '!', '?', '।', ' '), "")
        for ((r, to) in WHOLE) if (r.containsMatchIn(s)) return r.replace(s, to)
        return t
    }
}
