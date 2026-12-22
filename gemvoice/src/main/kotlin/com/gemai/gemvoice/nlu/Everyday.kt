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
        "\\b(?:bum|bun|bottom|butt|seat) warmers?\\b" to "seat heating",
        "\\bparty lights?\\b" to "mood light",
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
        // "No need for the hazards any more", "I don't need the air conditioning any longer"
        "^(?:there'?s |there is )?no (?:more )?need (?:for|of) $THE(.+?)(?: any ?(?:more|longer)| now)?$" to "turn off the $1",
        "^(?:i|we) (?:don'?t|do not|no longer) (?:need|want) $THE(ac|air ?con(?:ditioning|ditioner)?|fan|heat(?:er|ing)?|seat heating|hazards?(?: lights?)?|(?:head|fog|reading|mood)? ?lights?|wipers?|music|defrost(?:er)?)(?: on)?(?: any ?(?:more|longer)| now| running)?$" to "turn off the $1",
        "^(?:please )?(?:remember|memori[sz]e|save|store|keep) (?:how|where|the way) (?:my|the|this) seat (?:is|sits)\\b.*" to "save my seat position",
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
        "^(?:how'?s|how is) (?:life|it going|everything|your day)(?: (?:going|gem|today|with you))*$" to "how are you",
        // "My toddler keeps pulling the rear door handle, stop him from opening it"
        "^(?=.*\\b(?:kids?|child(?:ren)?|toddler|baby|son|daughter|bachch?[ae]|bachch?on)\\b)(?=.*\\b(?:doors?|handles?|darwa+za)\\b)(?=.*\\b(?:stop|keep|prevent|can'?t|cannot|don'?t let|won'?t|not be able)\\b.*\\bopen(?:ing)?\\b).*" to "turn on the child lock",
        "^drop (?:the |my )?(driver|driver'?s|passenger|passenger'?s|rear left|rear right|left|right)(?: side)? (?:glass|window) (?:half ?way|half|a (?:bit|little|crack))$" to "open the $1 window halfway",
    ).map { (r, to) -> Regex(r, opt) to to }

    /** "Headlight aur wiper dono chala do", "AC aur fan dono band karo": one verb for both. */
    private val BOTH = Regex("^(.{2,30}?) (?:aur|and|और) (.{2,30}?) (?:dono|both|दोनों) (?:ko |को )?(.{2,25})$", opt)
    /** Telling Gem off is not telling it to do the thing. */
    private val COMPLAINT = Regex("^(?:please )?(?:stop asking(?: me)?|quit asking(?: me)?|nobody (?:asked|told|wanted) you|no one (?:asked|told|wanted) you|(?:i|we) (?:didn'?t|never|did not) (?:ask|tell) you|who (?:asked|told) you)\\b|^(?:you|gem,? you) (?:sound|look|seem) (?:tired|sleepy|sad|happy|bored|angry|cold|hot)\\b", opt)

    fun tellingOff(t: String): Boolean = COMPLAINT.containsMatchIn(t.trim())

    fun plain(t0: String): String {
        var t = t0
        for ((r, to) in WORDS) t = r.replace(t, to)
        BOTH.find(t.trim())?.let { m -> val (a, b, verb) = m.destructured; t = "$a $verb ${if (Regex("[\\u0900-\\u097f]").containsMatchIn(verb)) "और" else "aur"} $b $verb" }
        val s = t.trim().trimEnd('.', '!', '?')
        for ((r, to) in WHOLE) if (r.containsMatchIn(s)) return r.replace(s, to)
        return t
    }
}
