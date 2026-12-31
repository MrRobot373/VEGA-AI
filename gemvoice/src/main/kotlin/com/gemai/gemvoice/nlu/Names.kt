package com.gemai.gemvoice.nlu

/**
 * The name inside a request: which song, which place. [Rules] knows the usual phrasings by heart; the trained model
 * recognises many more ("I'd love to hear perfect by ed sheeran", "raste mein dominos par rukna hai") but only says
 * *what kind* of request it is. This takes the wording around the name off, from the outside in, and leaves the name
 * alone: "play dark side of the moon" keeps its "of the".
 */
internal object Names {
    private val opt = RegexOption.IGNORE_CASE
    private const val END = "(?=\\s|$)"
    private fun head(words: String) = Regex("^(?:$words)$END\\s*", opt)
    private fun tail(words: String) = Regex("(?:^|\\s+)(?:$words)$", opt)
    private fun strip(s0: String, vararg edges: Regex): String {
        var s = s0.trim()
        while (true) { val t = edges.fold(s) { x, e -> e.replace(x, "").trim() }; if (t == s) return s; s = t }
    }
    private fun words(text: String) = text.replace(Regex("[?!,।]|\\.(?=\\s|$)"), " ").replace(Regex("\\s+"), " ").trim()

    // ---------------------------------------------------------------- polite words, both languages
    private const val POLITE = "please|pls|plz|kindly|now|right now|asap|quickly|for me|for us|would you|will you|can you|thanks|thank you|yaar|yar|bhai|na|naa|ji|jaldi|jaldi se|abhi|ab|gem|" +
        "प्लीज|प्लीज़|यार|भाई|ना|जी|जल्दी|जल्दी से|अभी|अब"
    private const val ME = "mujhe|mujhko|hume|humein|hamein|hum|main|mere liye|zara|jara|aaj|chalo|chal|arre|arey|haan|acha|accha|okay|ok|hey|bas|" +
        "मुझे|मुझको|हमें|हम|मैं|मेरे लिए|ज़रा|जरा|आज|चलो|चल|अरे|हाँ|हां|अच्छा|बस"
    private const val SONG = "songs?|hits?|tracks?|music|tunes?|numbers?|gaan[aeo]|gan[ae]|gaano|gaanon|sangeet|गाना|गाने|गानों|संगीत|म्यूजिक|म्यूज़िक|सॉन्ग"

    // ---------------------------------------------------------------- songs
    private val PROVIDER = Regex("\\b(?:on|from|in|using|via)?\\s*(?:youtube music|youtube|you tube|spotify|gaana app|jiosaavn|saavn)\\b(?:\\s+(?:par|pe|se|mein|app)\\b)?|(?:यूट्यूब|स्पॉटिफाई)(?:\\s+(?:पर|पे|से|में)$END)?", opt)
    /** English puts the verb first; everything before it is politeness or a reason. */
    private val PLAY_EN = Regex("^.{0,60}?\\b(?:play(?:ing)?|put on|putting on|throw on|stick on|pop on|chuck on|whack on|queue(?: up)?|hear(?:ing)?|listen(?:ing)? to|blast|in the mood for|(?:bring up|have|get|got|give (?:me|us))(?= (?:some|a bit of|a little)\\b)|search(?: for)?|look up)\\b\\s+(.+)$", opt)
    /** Hindi puts it last. */
    private val PLAY_HI = Regex("^(.+?)\\s+(?:(?:play|start|on|search|baja|chala|laga|suna)\\s+(?:karo|kar do|kar de|kijiye|kardo|do|de|dijiye|na)|(?:baja|chala|laga|suna)(?:o|na|iye|iyega)|sunn[aei](?:\\s+(?:hai|hain|chahta|chahti|chahte).*)?|" +
        "(?:बजा|चला|लगा|सुना)\\s*(?:ओ|दो|दे|इए|दीजिए)|बजाओ|चलाओ|लगाओ|सुनाओ|बजाइए|चलाइए|लगाइए|सुनाइए|सुनन[ाीे](?:\\s+(?:है|हैं|चाहता|चाहती|चाहते).*)?|(?:प्ले|स्टार्ट)\\s+(?:करो|कर दो))(?:\\s+(.*))?$", opt)
    private val SONG_HEAD = head("$POLITE|$ME|me|us|some|something|anything|any|that|this|(?:the )?(?:$SONG|album|playlist|record)(?: (?:called|named|titled))?|(?:the|a|an) (?=(?:$SONG|album|playlist|latest|new|old)\\b)|called|named|titled|by|of|to|" +
        "wo|woh|vo|voh|koi|kuch|kuchh|ek|thoda|thode|thodi|kisi|a bit of|a little|one(?= (?:by|called)\\b)|loud|podcast (?:about|on)|वो|वह|कोई|कुछ|एक|थोड़ा|थोड़े|किसी")
    private val SONG_TAIL = tail("$POLITE|(?:wal[aei] )?(?:$SONG|album|एल्बम)|wal[aei]|वाल[ाेी]|k[aei]|क[ाेी]|thoda|thodi|sa|si|थोड़ा|सा|on|in the car|while (?:i|we) drive|for (?:a )?(?:while|bit)|(?:bachon|bacchon|bachcho|kids|sab) ke liye|for (?:the )?(?:kids|children|everyone)|बच्चों के लिए|" +
        "volume|loud|loudly|full volume|by|from|se|से")
    /** The song, artist or album asked for, or null when there is none ("play some music"). */
    fun title(text: String): String? {
        val s = PROVIDER.replace(words(text), " ").replace(Regex("\\s+"), " ").trim()
        val hindi = PLAY_HI.find(s)
        val inner = hindi?.takeIf { PLAY_EN.find(s) == null || Regex("\\b(?:play|start|search|on)\\s+(?:karo|kar|do)", opt).containsMatchIn(s) }?.groupValues?.get(1) ?: PLAY_EN.find(s)?.groupValues?.get(1) ?: hindi?.groupValues?.get(1) ?: return null
        val name = strip(inner, SONG_HEAD, SONG_TAIL).replace(Regex("\\b(?:ke|ki|ka)\\s+(?:$SONG)$", opt), "").trim()
        return name.takeIf { it.length > 1 && it.split(' ').size <= 9 && !NOT_A_NAME.matches(it) }
    }
    /** Half a sentence is no title: "yaar bhookh se pareshaan hoon galti se music bol diya koi". */
    private val TALK = Regex("(?<!\\S)(?:raha|rahi|rahe|hai|hain|hoon|nahi|nahin|mujhe|diya|kyunki|isliye|please|because|है|हैं|हूँ|रहा|रही|रहे|नहीं|मुझे|इसलिए)(?!\\S)", opt)
    fun title(q: String?, words: Int = 4) = q == null || !(q.split(' ').size > words && TALK.containsMatchIn(q) || GENERIC.matches(q) || NICE.matches(q))
    /** "Koi accha sa gaana": any good one, not a song of that name. */
    private val NICE = Regex("(?:(?:koi|kuch|wahi|vahi|ek|some|any) )?(?:ac+h+[ai]|achchha|badhiya|mast|pyar[ai]|nice|good) ?(?:sa|si|wala|wali)?|(?:(?:कोई|कुछ|वही|एक) )?(?:अच्छा|अच्छी|अच्छे|बढ़िया|बढिया|मस्त|प्यारा)(?: सा| सी| से| वाला)?", opt)
    private val GENERIC = Regex("(?:(?:de|kar|laga|baja) )?(?:wapas|dobara|phir se)|from (?:anywhere|the start|the beginning)|dhun|धुन|geet|गीत|at all|you like|be a dear.*", opt)
    private val NOT_A_NAME = Regex("(?:$SONG|it|that|this|them|one|there|here|more|again|else|radio|fm|video|videos|movie|news|" +
        "(?:something|anything|whatever)(?: (?:else|new|nice|good|at all|you like|you want))?|at all|(?:(?:koi|kuch|wahi|vahi|ek) )?(?:ac+h+a|achchha|badhiya|mast|pyar[ai]) ?(?:sa|si|wala)?|(?:(?:कोई|कुछ|वही|एक) )?(?:अच्छा|अच्छी|बढ़िया|बढिया|मस्त|प्यारा)(?: सा| सी| वाला)?|kuch(?: bhi)?|yeh|ye|isko|usko|wahi|wohi|achha|accha|naya|यह|ये|वही|अच्छा|नया|दोबारा|phir se)", opt)

    // ---------------------------------------------------------------- places
    private val GO_EN = Regex("^.{0,70}?\\b(?:(?:take|drive|guide|get|bring|drop|lead|direct|send) (?:me|us)(?: (?:off|over|back|straight))? (?:to|at)|(?:head|go|drive|get|going|heading|headed|driving|travel|return)(?: (?:over|on|out|down|back|up|straight))? (?:to|for)|navigate(?: me| us)? to|" +
        "(?:be|arrive|stop|stopping|halt|stopover)(?: (?:off|over))? at|stop by|swing by|pit stop at|directions? (?:to|for)|route (?:to|for)|way to|course (?:to|for)|destination (?:to|as|is)|(?<!can i |could i |how do i )reach)\\b\\s+(.+)$", opt)
    /** Looking for one, not on the way to it. */
    private val SEEK_EN = Regex("^.{0,40}?\\b(?:find(?: me| us)?|looking for|look for|search for|locate|any|is there(?: an?| any)?|are there(?: any)?|where(?:'s| is)(?: the)?)\\b\\s+(.+)$", opt)
    private const val PLACE_VERB = "ja+na (?:hai|hain|tha|chahta.*)|le (?:chalo|chaliye|chal|jao)|chalo|chaliye|chalte hai[n]?|chalna hai|pahunch\\w* .*|(?:ruk|rok)(?:na|te|o|enge|iye)?(?: lena| do| dena)?(?: (?:hai|hain))?|chal(?:o|enge|en|ein)|navigate (?:karo|kar do)|(?:dhoondh?|dhundh?|dhoond|dhund)(?:o|na|iye| do| lo)?|khojo|kahan hai|kahaan hai|kidhar hai|kaise ja\\w+|dikhao|dikhana|batao|batana|" +
        "जाना (?:है|हैं)|ले (?:चलो|चलिए|चल|जाओ)|चलो|चलिए|चलते हैं|चलना है|पहुंच.*|पहुँच.*|रुकना है|रुकते हैं|रुको|नेविगेट (?:करो|कर दो)|ढूंढो|ढूँढो|ढूंढ (?:दो|लो)|खोजो|कहाँ है|कहां है|किधर है|दिखाओ|बताओ"
    private val GO_HI = Regex("^(.+?)\\s+(?:$PLACE_VERB)(?:\\s+.*)?$", opt)
    private val PLACE_HEAD = head("$POLITE|jaldi se|se|let'?s (?:grab|get|have|find|eat)|$ME|me|us|the (?=(?:nearest|closest|next)\\b)|(?:a|an) (?=(?:good|nice|nearby)\\b)|good|nice|decent|some|any|an?|(?:the )?(?:nearest|closest|next)|" +
        "raste (?:mein|me|main)|sabse paas wal[aei]|paas wal[aei]|kind of|type of|paas (?:mein|me|ke|ka|ki)|aas ?paas(?: (?:mein|me|ke|ka|ki))?|koi|kisi|ek|achha|accha|achhe|nazdeeki|nazdeek(?: ka| ki| ke)?|seedha|to|at|" +
        "रास्ते में|पास (?:में|के|का|की)|आसपास(?: (?:में|के|का|की))?|कोई|किसी|एक|अच्छा|अच्छे|नज़दीकी|नजदीकी|सबसे|सीधा")
    private val PLACE_TAIL = tail("$POLITE|from here|from my location|on (?:the|my|our) way|on the route|near ?by|near (?:me|us|here)|close ?by|(?:close )?to (?:me|us|here)|around(?: (?:here|me|us))?|in the area|(?:take|get|drive) (?:me|us) there|if possible|today|tonight|" +
        "(?:by|before|at) (?:\\d{1,2}(?::\\d\\d)?(?: ?[ap]m)?|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|noon|midnight)(?: (?:o'?clock|[ap]m))?|" +
        "(?:home|there)|par|pe|tak|ko|k[aei] (?:rasta|raasta|route|taraf|paas)|(?:rasta|raasta|route)|पर|पे|तक|को|क[ाेी] (?:रास्ता|रूट|तरफ|पास)|रास्ता|रूट|hai|है")
    fun place(text: String): String? {
        val s = words(text)
        val hindi = GO_HI.find(s)?.groupValues?.get(1)
        val english = (GO_EN.find(s) ?: SEEK_EN.find(s))?.groupValues?.get(1)
        val name = strip(english ?: hindi ?: return null, PLACE_HEAD, PLACE_TAIL)
        return name.takeIf { it.length > 1 && it.split(' ').size <= 9 && !NOWHERE.matches(it) && !NOT_A_PLACE.matches(it) && !ASKS_WHERE.containsMatchIn(it) }
    }
    /** The sentence says outright that they want to go there or stop there, now. */
    fun going(text: String): Boolean = words(text).let { s -> (GO_EN.containsMatchIn(s) || GOING_HI.containsMatchIn(s)) && !ELSEWHEN.containsMatchIn(s) }
    private val GOING_HI = Regex("\\b(?:ja+na hai|le (?:chalo|chaliye)|chalte hain|chalna hai|pahunch(?:na hai|a do|ao)|rukna hai|(?:ruk|rok)(?:te|enge|o|na| lena| do)|kaise ja\\w+|ka (?:rasta|raasta) bata\\w*)\\b|जाना है|ले (?:चलो|चलिए)|चलते हैं|चलना है|पहुँचना है|पहुंचना है|रुकना है", opt)
    /** Said outright that they want to hear it. */
    fun listening(text: String): Boolean = words(text).let { s -> LISTEN.containsMatchIn(s) && !ELSEWHEN.containsMatchIn(s) }
    private val LISTEN = Regex("\\b(?:play|listen(?:ing)? to|(?:to|me|us) hear|queue(?: up)?|in the mood for|suna(?:o|na)|baja(?:o|na)|suna do|sunn[aei] (?:hai|hain)|baja do)\\b|सुनाओ|सुना दो|सुनन[ाीे] है|बजाओ|बजा दो", opt)
    private val ELSEWHEN = Regex("\\b(?:went|had to|used to|was|were|did|yesterday|last (?:week|month|year|night|time)|he|she|they|if|when|because|don'?t|do not|never|not|gay[aei]|thi|tha|kal|nahi|nahin|mat|settings?|messages?|news|bed|sleep|bathroom)\\b|नहीं|मत|कल|मैसेज|खबर|गया|गई|था|थी", opt)
    /** "Go to bed", "get to know", "stop at once", "to the point": no place at all. */
    private val NOT_A_PLACE = Regex("(?:bed|sleep|know|see|do|be|have|get|once|least|all|last|first|hell|jail|work on|church|the (?:point|bottom|best)|best of|point|bottom of|(?:the |my |your |our )?(?:settings?|menu|next|previous|car|cabin|features?|limit|end|meeting|doctor'?s? appointment))\\b.*", opt)
    /** A place as the rules cut it out ("the taj lake palace", "starbucks to me"), without what doesn't belong to it. */
    fun tidy(p: String) = strip(p, PLACE_HEAD, PLACE_TAIL).replace(Regex("^the ", opt), "").takeIf { it.length >= 3 && !NOWHERE.matches(it) } ?: p
    fun noPlace(p: String) = NOT_A_PLACE.matches(p)
    fun noPlaceIn(text: String) = GO_EN.find(words(text))?.let { noPlace(it.groupValues[1]) } == true
    private val ASKS_WHERE = Regex("(?:^| )(?:kahan|kahaan|kidhar|kaun|kaunsi|kab|kyun|कहाँ|कहां|किधर|कौन|कब|क्यों)(?= |$)", opt)
    private val NOWHERE = Regex("(?:it|the (?:destination|route)|destination|manzil|मंज़िल|मंजिल|there|here|that|this|somewhere|anywhere|where|place|places|one|home|work|office|ghar|kahin|kahan|wahan|yahan|aage|peeche|घर|ऑफिस|कहीं|कहाँ|कहां|वहाँ|वहां|यहाँ|यहां|आगे|पीछे)(?: place)?", opt)

    /** "… close by", "koi … dhoondo", "is there a …": which one doesn't matter, so the map searches around the car. */
    private val AROUND = Regex("\\b(?:near(?:by|est)?|closest|close ?by|(?:close )?to (?:me|us|here)|around(?: here)?|in the area|any|is there|are there|find|looking for|look for|locate|aas ?paas|paas (?:mein|me|ka|ki)|nazdeek\\w*|dhoond\\w*|dhund\\w*|koi)\\b|पास में|आसपास|नज़दीक|नजदीक|ढूंढ|ढूँढ|कोई", opt)
    fun anyOfThem(text: String) = AROUND.containsMatchIn(text)
    /** "Chinese restaurant", "punjabi dhaba": the kitchen matters, a search for just any food would lose it. */
    val CUISINE = Regex("(?:(?:pure |good )?(?:veg|vegetarian|non-?veg|vegan|jain|halal|(?:south|north) indian|punjabi|gujarati|rajasthani|bengali|mughlai|hyderabadi|kerala|andhra|udupi|goan|kashmiri|chinese|italian|mexican|thai|japanese|korean|continental|lebanese|arabic|american|seafood|fast food|street food|pizza|biryani|burger|kebab|dosa|idli|chaat|momos?|sushi|noodles?|pasta|sandwich|thali|ice ?cream|dessert|bakery|coffee|chai)" +
        "(?: (?:restaurants?|dhabas?|place|joint|shop|cafe|corner|food|stall|house|parlou?r))?|\\S+ (?:restaurants?|dhabas?))", opt)
    /** A bank is any bank; an HDFC bank is one in particular. */
    val BRANDED = Regex("(?:(?!any|some|the|good|nice|big|other|another|which|all|kind|type|of|a|an|my|koi|achha)\\S+ ){1,2}(?:banks?|atms?|hospitals?|hotels?|malls?|stores?|clinics?|pharmacy|showroom|garage|service cent(?:er|re)|temple|mandir|cafe|gym|school)", opt)
    /** "On the way", "raste mein": a stop, not a new destination. */
    private val STOP = Regex("\\b(?:stop|halt|stopover|pit stop|swing by|on (?:the|my|our) way|raste (?:mein|me|main)|ruk\\w*)\\b|रास्ते में|रुक", opt)
    /** Not a remark that they are on their way, but the wish to be taken there. */
    private val TAKE_ME = Regex("^(?:(?:please|ok|okay|so|now|can you|could you|gem|chalo)\\s+)*(?:let'?s (?:go|head|drive)|which way|(?:quickest|fastest|best|shortest) way|directions|(?:take|drop|get|bring|drive) (?:me|us)|head)\\b|\\bkaise ja(?:un|oon|ye|yen|en|na|ein)\\b|कैसे जा(?:ऊँ|ऊं|एँ|एं|ना|ए)", opt)
    fun takeMe(text: String) = TAKE_ME.containsMatchIn(words(text))
    fun aStop(text: String) = STOP.containsMatchIn(text)
}
