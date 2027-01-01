package com.gemai.gemvoice.nlu

/**
 * Turns of phrase that mean something plain: "bolt the doors", "we're low on juice", "take the chill off". They are put
 * into the plain words before anything else reads the sentence, so the rest of Gem only has to know those.
 */
object Everyday {
    private const val HELP_WORDS = "(?:help|madad|calls?|contacts?|services?|numbers?|room|hai|mein|me|ambulance|police|brake\\w*|sos|मदद|कॉल|है|में|हो|नंबर|ब्रेक)(?!\\S)"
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
        "\\b(?:the )?((?:seats?|windows?|doors?|glass))(?: that'?s| which is)? (?:right |just )?behind (?:me|my seat|mine|the driver(?:'?s)?(?: seat)?|driver)\\b" to "the rear left $1",
        "\\b(?:the )?((?:seats?|windows?|doors?|glass))(?: that'?s| which is)? (?:right |just )?behind (?:the |my )?(?:co-?)?passenger(?:'?s)?(?: seat)?\\b" to "the rear right $1",
        "\\b(?:the )?(seat|door)(?: that'?s| which is)? (?:right )?(?:next to|beside) (?:me|mine|my seat|the driver(?:'?s)?(?: seat)?)\\b" to "the passenger $1",
        "\\b(?:for |on )?(?:the |my |a )?(?:person|one|guy|lady|man|woman|friend|wife|husband|girl|boy|lady|partner|colleague|guest|mom|mum|dad)(?: who'?s| who is| that'?s)?(?: sitting| seated)? (?:next to|beside) me\\b" to "on the passenger side",
        "\\b(?:driver|meri seat|mere|mujhse|meri) (?:ke |ki seat ke |se )?(?:theek )?(?:pee?che|pichh?e) ?(?:wal[aei]|ki|ka|ke) (?=(?:seat|khidki|window|darwaz\\w*|gate|sheesh\\w*|shish\\w*)\\b)" to "rear left ",
        "\\bpassenger (?:ke |ki seat ke |se )?(?:theek )?(?:pee?che|pichh?e) ?(?:wal[aei]|ki|ka|ke) (?=(?:seat|khidki|window|darwaz\\w*|gate|sheesh\\w*|shish\\w*)\\b)" to "rear right ",
        "(?:ड्राइवर|मेरे|मेरी सीट) (?:के |की सीट के |से )?(?:ठीक )?पीछे ?(?:वाली|वाला|वाले|की|का|के) (?=(?:सीट|खिड़की|खिडकी|दरवाज़ा|दरवाजा|गेट|शीशा))" to "पीछे बाईं ",
        "पैसेंजर (?:के |की सीट के |से )?(?:ठीक )?पीछे ?(?:वाली|वाला|वाले|की|का|के) (?=(?:सीट|खिड़की|खिडकी|दरवाज़ा|दरवाजा|गेट|शीशा))" to "पीछे दाईं ",
        "\\b(?:saath|sath|baa?ju|bagal|bagl|side) ?wal[aei] (?=(?:seat|darwaz\\w*|gate)\\b)" to "passenger ",
        "(?:साथ|बगल|बाजू|बाज़ू) ?वाल[ाीे] (?=सीट|दरवाज|दरवाज़|गेट|खिड़की|खिडकी|शीशा)" to "पैसेंजर ",
        "\\bpeeche (?:ka|wala) dhakk?an\\b" to "dikki",
        "\\b(?:sirf |to )?(aadh[aie]|half) (?:pe |par |tak )?(?=(?:kar|rakh|set)\\w*\\b)" to "50 percent ",
        "(?<!\\S)(?:आधा|आधी|आधे) (?:पर |तक )?(?=कर|रख|सेट)" to "50 प्रतिशत ",
        "\\b(brightness|volume|sound) (?:to|at) half\\b" to "$1 to 50 percent",
        "\\bmy (?=(?:co-?)?passenger)" to "the ",
        "\\b(?:saath|sath|bagal|side) (?:mein |me |wali seat pe )?baith\\w* (?:hue |huye )?(?:wal[aei] |insaan |bande )?(?:ki|ka|ke) " to "passenger ki ",
        "\\b(windows?|sunroof|roof|volume|music) back (?=(?:up|down|on|off|open|closed)\\b)" to "$1 ",
        "\\b(?:sirf|bas|keval|kewal) (?:meri|mere|apni) (?:side|taraf|saaid)\\b(?= \\d)" to "driver side temperature", "\\b(?:sirf|bas|keval|kewal) (?:meri|mere|apni) (?:side|taraf|saaid)\\b" to "driver side",
        "\\b(?:automatic|auto) (?:mode )?(?:pe|par|mein) (?:chh?od|rakh|rehne) ?(?:do|dena|de|o)?\\b" to "auto pe kar do",
        "\\b(heating|cooling|heater|fan|pankha|pankhe ki speed|speed|ventilation) (?:ko )?ek (?=(?:pe|par)\\b)" to "$1 1 ",
        "\\b(heating|cooling|heater|fan|pankha|pankhe ki speed|speed|ventilation) (?:ko )?do (?=(?:pe|par) (?:kar|rakh|set|laga))" to "$1 2 ",
        "(हीटिंग|कूलिंग|हीटर|पंखा|फैन|फ़ैन|स्पीड) (?:को )?एक (?=(?:पर|पे)(?: |$))" to "$1 1 ",
        "(हीटिंग|कूलिंग|हीटर|पंखा|फैन|फ़ैन|स्पीड) (?:को )?दो (?=(?:पर|पे)(?: |$))" to "$1 2 ",
        "(?<=\\b(?:band karo|band kar do|roko|rok do|pause karo|pause|stop it|the music|the song))[, ]+(?:bas |just )?(?:do|teen|char|paanch|das|two|three|five|ten|\\d+) (?:minutes?|min|seconds?|sec)(?: ke liye)?$" to "",
        "^((?:please |can you |could you )*)(?:get|put) (?:me )?(?!(?:the|a|an|some|it|this|that|me|on)\\b)((?:my )?\\w+(?: \\w+)?) on (?:the |a )?(?:phone|line|call)(?: please| now)*$" to "$1call $2",
        "\\b(?:interior|inside|inner) lights?\\b(?!.*\\b(?:blue|red|green|purple|pink|orange|white|yellow|colou?r|rang|laal|neel\\w*|har[aei]|peel\\w*|safed|gulabi|mood|ambient|dim|bright\\w*|decorat\\w*|party)\\b)" to "dome light",
        "\\bandar (?:ki|wal[aei]) (?:light|lights|batti)\\b(?!.*\\b(?:blue|red|green|purple|pink|orange|white|yellow|colou?r|rang|laal|neel\\w*|har[aei]|peel\\w*|safed|gulabi|mood|ambient|dim|bright\\w*|decorat\\w*|party)\\b)" to "dome light",
        "अंदर (?:की|वाली) (?:लाइट|लाइट्स|बत्ती|बत्तियाँ)(?! (?:का|की|को|के)?\\s*(?:रंग|लाल|नील|हर|पील|गुलाबी|सफ))" to "dome light",
        "(?<=\\w \\w{2,20})\\s*,?\\s+i (?:drop(?:ped)?|lost|misplaced) (?:my|the|a) \\w+$" to "",
        "(?<=\\w \\w{2,20})\\s*,\\s*(?:because |since |cause |as )?(?:it'?s|it is) (?:pouring|raining|drizzling|bucketing|hailing|snowing|dusty|smelly|noisy|windy)(?: (?:down|hard|heavily|outside|now|like crazy|cats and dogs|in here|here))*$" to "",
        "(?<=\\w \\w{2,20})\\s*,?\\s+i (?:drop(?:ped)?|lost|misplaced) (?:my|the|a) \\w+$" to "",
        "(?<=\\w \\w{2,20})\\s*,\\s*(?:because |since |cause |as )?(?:i (?:dropped|lost|misplaced|can'?t (?:see|find|reach)|need to (?:find|read|look))|(?:i'?m|we'?re) looking for)\\b.*$" to "",
        "\\b(?:phone|mobile) (?:ko )?(?:kaise|kese) (?:connect|pair|jod\\w*|joden?)\\b.*" to "phone kaise pair karein",
        "(?:फ़ोन|फोन|मोबाइल) (?:को )?कैसे (?:कनेक्ट|पेयर|जोड़)\\S*.*" to "phone kaise pair karein",
        "\\bundo (?:the |all the |my )?(?:door )?locks?\\b" to "unlock the doors",
        "\\bdash ?board (?:wal[aei] |ka |ke )?(?:compartment|cubby|drawer|storage|box|dabb[ae]|khan[ae]|daraaz)\\b" to "glovebox",
        "\\b(?:saath|sath|baa?ju|bagal|bagl) ?(?:wal[aei]|ki|ka|ke) (?:seat (?:ki|ka|ke|wal[aei]) )?(?=khidki|window|sheesha|shisha)" to "passenger ",
        "\\bcha+ro+n? (?=sheesh|shish|khidk|window|kaanch)" to "saari ",
        "\\bhal+ki si\\b" to "thodi si",
        "हल्की सी" to "थोड़ी सी",
        "\\b(?:dim|dip|lower|drop|kill|cut) (?:the |my |your |those )?(?:high|full|main) ?beams?\\b" to "turn off the high beam",
        "\\b(?:emergency|parking) (?:blink\\w*|indicators?|flash\\w*)\\b" to "hazard lights",
        "\\bemergency lights?\\b" to "hazard lights",
        // Whatever the ear made of "blinker": something called "emergency" that is switched on or off is a light, not a cry for help.
        "\\b(?:turn|switch|put) (on|off) (?:the |my )?emergency (?!$HELP_WORDS)[a-z]+$" to "turn $1 the hazard lights",
        "(?<!\\S)(?:emergency|इमरजेंसी|इमर्जेंसी|एमरजेंसी) (?!$HELP_WORDS)\\S+(?= (?:chalu|on|start|jala|band|off|चालू|ऑन|जला|बंद|ऑफ)(?!\\S))" to "hazard lights",
        "(?:इमरजेंसी|इमर्जेंसी|पार्किंग) (?:ब्लिंकर|इंडिकेटर|फ्लैशर)" to "हैज़र्ड लाइट",
        "(?:इमरजेंसी|इमर्जेंसी) (?:लाइट|बत्ती)" to "हैज़र्ड लाइट",
        "\\bside ?lights?\\b" to "parking lights",
        "\\bwipe (?:the |my |this )?(?:front )?(?:wind ?screen|wind ?shield|glass)\\b(?! (?:with|clean))" to "turn on the wipers",
        "\\brang ?(?:een|eeni|birang[iae]) (?=light|lite|batti)" to "mood ",
        "रंगीन (?=लाइट|बत्ती)" to "मूड ",
        "\\bneel[aei] rang (?:ki|ka|ke|mein|me)\\b" to "blue",
        "\\blaa?l rang (?:ki|ka|ke|mein|me)\\b" to "red",
        "\\bhar[aei] rang (?:ki|ka|ke|mein|me)\\b" to "green",
        "\\bpeel[aei] rang (?:ki|ka|ke|mein|me)\\b" to "yellow",
        "\\b(?:the )?lights? (?:inside|in here)\\b(?! (?:to|blue|red|green|purple|pink|orange|white|yellow))" to "the dome light",
        "\\bpassenger'?s side\\b" to "passenger side",
        "(?<!\\S)(?:सिर्फ|सिर्फ़|केवल|बस) (?:मेरी (?:तरफ़?|साइड|साईड)|मेरा साइड)" to "ड्राइवर साइड",
        "\\b(?:heat|warm|defog|demist|de-?ice|clear)(?: up)? (?:the |my )?(?:back|rear) (?:window|wind ?screen|wind ?shield|glass)\\b" to "turn on the rear defrost",
        "\\b(?:rear|back) (?:window|wind ?screen|wind ?shield|glass) (?:heating|heater|heat|defogger|demister|defroster)\\b" to "rear defrost",
        "\\b(?:a/?c|air ?con|cooling) (?:ko )?full (?:speed )?(?:pe |par )?(?=kar|chala|do\\b|on\\b)" to "max AC on ",
        "एसी (?:को )?(?:फुल|फ़ुल) (?:स्पीड )?(?:पर )?(?=कर|चला)" to "मैक्स एसी ऑन ",
        "\\bstop charging (?:it )?(?:when|once|at|after)\\D{0,24}(\\d+)(?: ?percent| ?%)?" to "set the charge limit to $1 percent",
        "\\bcharge (?:it|the car|the battery|my car|her|up)? ?(?:all the way )?(?:up )?(?:to|till|until) (?:a )?(?:full|hundred|100)(?: ?percent| ?%)?\\b" to "set the charge limit to 100 percent",
        "\\b(charge limit|charging limit)( to| at)? full\\b" to "$1$2 100 percent",
        "\\bplug (?:in|it in|the car in|her in) (?:somewhere|nearby|around|close by)\\b.*" to "find a charging station nearby",
        "\\b(directions?|navigate|route|way|drive|drive me|take me|take us|get me|get us|go) (?:back )?to (?:my|our) (?:own )?(?:house|home|place|flat|apartment)\\b" to "$1 home",
        "\\bdaftar\\b" to "office",
        "\\bcash (?:machine|point|dispenser)\\b" to "ATM",
        "\\bstart (?:the |some |my |a )?(?:music|songs?)\\b" to "play music",
        "\\b(?:how|what) about (?:a |some |another )(?:song|music|tune|songs|tunes)\\b" to "play music",
        "^((?:please |can you |could you |gem,? )*)put (?!(?:the|my|a|an|some|it|that|this|them|on|all|both|your|our|his|her|more)\\b)(?!(?:\\w+ ){0,2}(?:lights?|lamps?|beams?|heat\\w*|ac|air|fan|wipers?|hazards?|blinkers?|indicators?|defrost\\w*|sentry|mode|radio|music|seat\\w*|belts?|sunroof|cruise|navigation|maps?|screen|bluetooth|wifi|speaker|recirc\\w*|auto|cooling|climate|brakes?|music)\\b)((?:\\w+ ){1,4})on(?: please| for me| now)*$" to "$1play $2",
        "(?<!\\bin)(?<!\\bafter)(?<!\\bwithin)(?<!\\bfor)(?<!\\bjust)(?<=\\S)[, ]+(?:bas |just )?(?:ek|one|a) (?:minute|min|second|sec|moment)(?: ke liye)?$" to "",
        "(?<=\\S)[, ]+(?:बस )?एक (?:मिनट|सेकंड|सेकेंड)(?: के लिए)?$" to "",
        "^((?:please )?)note (?:this|it)(?: down)?\\s*[,:]?\\s+(?=\\w+ \\w+)" to "$1note that ",
        "^(?:ek |mera |mere liye )?(?:ek )?note (?:banao|bana do|bana lo|likho|likh lo|likh do|le lo)\\s+(?=\\S+ \\S+)" to "note karo ",
        "^(?:ये |यह )?लिख (?:लो|लेना|दो) (?=\\S+ \\S+)" to "नोट कर लो ",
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
        // "Can you speak louder?" is meant for Gem, not a question about the music.
        "^(?:(?:can|could|will|would) (?:you|i|u) )?(?:please )?(?:speak|talk)(?: to me)?(?: a (?:bit|little))? (?:up|louder|loudly|more loudly)(?: please)?$" to "increase the volume", "^(?:(?:can|could|will|would) (?:you|i|u) )?(?:please )?(?:speak|talk)(?: to me)?(?: a (?:bit|little))? (?:softer|softly|quieter|quietly|more softly|more quietly|lower)(?: please)?$" to "decrease the volume",
        "^(?:mujhe )?kisi ko (?:ek )?(?:message|msg|text) (?:bhejna|karna|likhna) hai$" to "send a message", "^(?:mujhe )?kisi ko (?:ek )?(?:call|phone) (?:karna|lagana) hai$" to "make a phone call",
        "^(?:and |so |tell me )?(?:how (?:wide|long|tall|high|big|broad) is (?:the|this|my|our) (?:car|vehicle)|what(?:'?s| is| are) (?:the )?(?:width|length|height|size|dimensions?) of (?:the|this|my|our) (?:car|vehicle)|(?:car|vehicle) (?:dimensions?|size|length|width|height))(?: exactly)?$" to "length width height",
        "^(?:is |iss |hamari |meri )?(?:gaadi|gadi|car) (?:ki|ka) (?:lambai|lambaai|chaudai|chaudaai|oonchai|unchai|size|length|width|height)\\b.*$" to "length width height",
        "^(?:इस |हमारी |मेरी )?(?:गाड़ी|कार) (?:की|का) (?:लंबाई|लम्बाई|चौड़ाई|ऊँचाई|ऊंचाई|साइज़|साइज).*$" to "length width height",
        "^(?:it'?s |it is |this is |this car (?:is|feels) |the car (?:is|feels) |feels |it feels )?(?:just )?(?:like )(?:an? |the )?(?:oven|sauna|furnace|desert|tandoor|steam room|hell)(?: in here| inside| here| today)*$" to "it is too hot",
        "^(?:it'?s |this is )(?:an? )?(?:oven|sauna|furnace|tandoor)(?: in here| inside| here)*$" to "it is too hot",
        "^(?:it'?s |it is |this is |this car (?:is|feels) |the car (?:is|feels) |feels |it feels )?(?:just )?(?:like )(?:an? |the )?(?:freezer|fridge|refrigerator|ice ?box|igloo|north pole|antarctica|siberia)(?: in here| inside| here| today)*$" to "it is too cold",
        "^(?:it'?s |this is )(?:an? )?(?:freezer|fridge|igloo)(?: in here| inside| here)*$" to "it is too cold",
        "^(?:i'?m|i am|we'?re|we are) (?:melting|roasting|boiling|baking|burning up|dying of heat|cooking)(?: in here| here| alive)*$" to "it is too hot",
        "^(?:i'?m|i am|we'?re|we are) (?:turning (?:in)?to ice|an ice cube|a popsicle|frozen(?: solid)?|numb with cold)(?: in here| here)*$|^my (?:teeth are chattering|(?:toes|nose|ears) (?:is|are) (?:freezing|frozen|ice|ice cold))$" to "it is too cold",
        "^(?:yahan |yahaan |andar |gaadi |ye |yeh |car |to |toh |bilkul |ekdum )*(?:bhatti|tandoor|oven|aag|registan) (?:jais[iae] |ban |ho |lag |si )*(?:rah[iae]|gay[ia]|hai|raha)(?: hai)?(?: yaar)?$" to "garmi lag rahi hai",
        "^(?:yahan |yahaan |andar |gaadi |ye |yeh |to |toh |main |hum |bilkul |ekdum )*(?:kulfi|baraf|barf|fridge|freezer|kashmir)\\b.*(?:jam|ban|lag|ho|hai)\\w*(?: \\w+)*$" to "mujhe thand lag rahi hai",
        "^(?:and |so )?(?:what(?:'?s| is)|how much is|where is) (?:the |my |our )?(?:charg(?:e|ing) limit|limit for charging)(?: set)?(?: to| at)?(?: right now| now| currently)*$" to "what is the charge limit",
        "^(?:charge|charging)(?: ki)? limit (?:abhi )?kitn[iae](?: set| rakhi| par set| pe set)?(?: hai)?(?: abhi)?$" to "what is the charge limit",
        "^(?:and |so )?(?:is there|do (?:we|i) have|have (?:we|i) got|will there be) enough (?:charge|battery|juice|range|power) (?:for|to|left).*$" to "what is my range",
        "^(?:can|will|could) (?:we|i|it|the car|this car) (?:still )?(?:make|manage|do|reach|cover|get to|go) (?:it )?(?:another |the next |a |about )?(?:\\d+|a hundred|to \\w+).*(?:km|kms|kilomet\\w+|miles|charge|battery)\\b.*$" to "what is my range",
        "^(?:(?:kya )?(?:hum |main |gaadi )?\\d+ (?:km|kms|kilomet\\w+) (?:aur )?(?:tak )?(?:ja|jaa|chal|pahunch)\\w*.*|(?:battery|charge) kab tak .*)$" to "range kitni hai",
        "^(?:please |can you |could you |will you )*let (?:my )?(?!me\\b|us\\b|it\\b|the\\b|him\\b|her\\b|them\\b)(\\w+(?: \\w+)?) know (?:that )?(.+)$" to "send a message to $1 that $2",
        "^(?:please |zara )*(?!mujhe\\b|hume\\b|use\\b|unko\\b)(\\w+(?: ji)?) ko (?:likh|keh|kah|bol|bata|inform kar)(?:o| do| dena| dijiye| dijiyega| dein) (?:ki |ke )?(\\S+ \\S+.*)$" to "$1 ko message karo ki $2",
        "^(?:yaad rakhna|yaad rakho|yaad rakh lena|likh ke rakho|likh ke rakh lo|likh kar rakh lo) (?:ki )?(\\S+ \\S+.*)$" to "note karo ki $1",
        "^(?:याद रखना|याद रखो|लिख के रखो|लिखकर रख लो) (?:कि )?(\\S+ \\S+.*)$" to "नोट करो कि $1",
        "^(?:ज़रा |थोड़ा |मेरी )*सीट की (?:पीठ|बैक) (?:थोड़ी |थोड़ा )?(?:पीछे|नीचे) (?:झुका|कर|ले)\\S*.*$" to "मेरी सीट पीछे झुकाओ",
        "^(?:इस|इतनी|इतने) (?:चार्ज|चार्जिंग|बैटरी|पेट्रोल|टंकी) (?:में|से|पर) (?:हम |मैं |गाड़ी )?कितन\\S+ (?:दूर|किलोमीटर|चल|जा).*$" to "रेंज कितनी है",
        "^(?:abhi )?(?:gaadi (?:mein|me|ki) )?(?:charging|charge|battery) (?:abhi )?kitn[iae] (?:bachi|baaki|bacha|reh gayi|hui)?(?: hai)?(?: abhi| gaadi mein)*$" to "battery kitni hai",
        "^(?:are we|am i|is it|is the car|is my car) (?:still )?(?:plugged|connected|hooked)(?: in| up)?(?: to (?:the |a )?(?:charger|charging station|power))?(?: right now| now)?$" to "is the car charging",
        "^(?:kya )?(?:gaadi (?:mein|me|ko|ka) )?(?:charger|charging cable|cable|plug) (?:abhi )?(?:laga|lagi|connected|juda)(?: hua| hui)? (?:hai)(?: kya| abhi| na)*$" to "is the car charging",
        "^how (?:many|much) (?:kms?|kilomet\\w+|miles) have (?:we|i) (?:done|driven|covered|put)(?: so far)? (?:in|on|with) (?:this|the|my|our) car$" to "show the odometer",
        "^how (?:much|far) has (?:this|the|my|our) car (?:been driven|driven|run|gone|travell?ed)(?: so far| till now)?$" to "show the odometer",
        "^(?:i|we)(?:'m|'re) craving (?:a |an |some )?(?:pizza|burgers?|biryani|dosa|noodles|sandwich(?:es)?|ice ?cream|momos?|paratha|samosas?|sushi|pasta|kebabs?|thali|snacks?)(?: now| right now| so bad(?:ly)?)*$" to "find restaurants nearby",
        "^(?:i|we)(?:'d| would)? (?:want|need|like|love|fancy|could do with|could use)(?: to (?:have|drink|get))? (?:a |an |some |my )?(?:cup of |hot |good |strong |quick )*(?:tea|chai|coffee)(?:,.*| somewhere.*| anywhere.*| nearby.*| now| please)?$" to "find a coffee shop nearby",
        "^(?:zara |thoda |meri )*seat ki (?:peeth|back) (?:thodi |thoda )?(?:peeche|pichhe|neeche) (?:jhuka|kar|le)\\w*.*$" to "recline my seat",
        "^(?:zara |thoda |meri )*seat ki (?:peeth|back) (?:thodi |thoda )?(?:seedhi|sidhi|aage|upar) (?:kar|le|jhuka)\\w*.*$" to "make my seat upright",
        "^(?:kya )?(?:the |meri |mere |gaadi ki )?(head ?lights?|high beam|fog lights?|hazard lights?|parking lights?|wipers?|mood light) (?:abhi )?(?:jal|chal|on|chalu) (?:rah[aei] )?(?:hai|hain)(?: kya| na| kya abhi)?$" to "are the $1 on",
        "^क्या (?:मेरी |गाड़ी की )?(?:हेडलाइट|हैडलाइट)(?:ें)? (?:अभी )?(?:जल रही|चालू|ऑन) (?:है|हैं)$" to "are the headlights on",
        "^(?:मेरी |गाड़ी की )?(?:हेडलाइट|हैडलाइट)(?:ें)? (?:अभी )?(?:जल रही|चालू|ऑन) (?:है|हैं) क्या$" to "are the headlights on",
        "^(?:yahan |yahaan |andar |yaar )*(?:bahut|bohot|kitn[ai]|kaafi|itn[ai]|zyada) (?:zyada )?(?:thand[ai]?|thand|sardi) (?:hai|ho gaya|ho gayi|lag rahi hai|lag raha hai)(?: yahan| yahaan| andar| yaar| yahan pe)*$" to "mujhe thand lag rahi hai",
        "^(?:यहाँ |यहां |अंदर )?(?:बहुत|कितनी|कितना|काफी|काफ़ी|इतनी) (?:ज़्यादा |ज्यादा )?(?:ठंड|ठंडा|ठंडी|सर्दी) (?:है|हो गया|हो गई|लग रही है)(?: यहाँ| यहां| अंदर| यार)*$" to "मुझे ठंड लग रही है",
        "^(?:mujhe |yaar |bahut |kitna )*(?:pas(?:ee|i)na) (?:aa|nikal|chhoot|choot) rah\\w* (?:hai|hoon)?(?: yaar| yahan| bahut)*$" to "garmi lag rahi hai",
        "^(.+?) mat \\w+,? (?:ise |isko )?(band kar\\w*(?: do| dena| dijiye)?)$" to "$1 $2",
        "^(?:please )?(?:just )?(?:let|leave) (?:the car|it|gem|the system)? ?(?:to )?(?:handle|manage|decide|control|look after|take care of)?(?: about| on)? ?(?:the )?(?:temperature|climate|ac|air ?con\\w*|cooling|heating)(?: to)?(?: the car| you| itself| by itself| on its own| automatically| all by itself)?$" to "turn on auto climate",
        "^(?:make it |set it |i want it )?(?:as cold as (?:it (?:goes|gets|can(?: go| get)?)|possible|you can)|the coldest(?: it goes| setting| possible)?|coldest(?: setting)?)(?: please)?$" to "max AC on",
        "^(?:make it |set it |i want it )?(?:as (?:hot|warm) as (?:it (?:goes|gets|can(?: go| get)?)|possible|you can)|the (?:hottest|warmest)(?: it goes| setting| possible)?)(?: please)?$" to "max heat on",
        "^(?:it'?s |it is |i'?m |i am |we'?re )?still (?:too |very |a bit |a little |so |really |quite )?(cold|chilly|freezing)(?: in here| here)?$" to "it is too cold",
        "^(?:it'?s |it is |i'?m |i am |we'?re )?still (?:too |very |a bit |a little |so |really |quite )?(hot|warm|boiling)(?: in here| here)?$" to "it is too hot",
        "^(?:abhi bhi|ab bhi) (?:bahut |thodi |kaafi )?(thand|garmi) (?:hai|lag rahi hai)$" to "mujhe $1 lag rahi hai",
        "^(?:abhi )?(?:gaadi (?:mein|me|ki) )?kitn[iae] (?:charging|charge) (?:hai|bachi hai|baaki hai|bacha hai|bachi|baaki)(?: gaadi (?:mein|me))?(?: abhi)?$" to "battery kitni hai",
        "^(?!.*\\b(?:until|till|to|for|as far as) (?!(?:the )?(?:end|long)\\b))(?:and |so )?will (?:this|the|my|our) (?:charge|battery|car|range) (?:last|do|make|manage|be enough for|take (?:me|us)|get (?:me|us)) .*$" to "what is my range",
        "^(?:is|itni|itne) (?:charge|charging|battery|petrol|tank) (?:mein|me|se|pe) (?:hum |main |gaadi )?kitn\\w+ (?:door|dur|km|kilomet\\w+|chal\\w*|jaa?)\\b.*$" to "range kitni hai",
        "^(?:do|should|will) (?:i|we) (?:need to |have to |be )?(?:charge|charging|recharge|plug in)(?: the car| it| up)?(?: soon| now| today| tonight| yet)*$" to "how much battery is left",
        "^(?:are we|am i|is it|is the car|is my car) (?:still )?(?:plugged|connected)(?: in)?(?: right now| now)?$" to "is the car charging",
        "^(?:kya )?(?:gaadi|car) (?:abhi )?(?:charge|charging|charger) (?:pe|par|mein|me|se) (?:lagi|laga|judi|connected)(?: hui)? (?:hai|he)(?: kya)?$" to "is the car charging",
        "^when(?:'?s| is| was| do (?:i|we) need)?(?: the| my| an?)? (?:next )?oil change(?: due| needed)?$" to "engine oil change interval",
        "^how (?:many|much) (?:kms?|kilomet\\w+|miles) (?:has|have) (?:this|the|my|our) (?:car|vehicle) (?:done|driven|run|gone|travell?ed|covered|clocked)(?: so far| till now)?$" to "show the odometer",
        "^(?:ye |yeh |meri |hamari )?(?:gaadi|gadi|car) (?:ab tak |abhi tak |total )?kitn[aie] (?:km |kms |kilomet\\w+ )?(?:chal|chali|chala)(?: chuki| gayi| hui)?(?: hai)?(?: ab tak)?$" to "show the odometer",
        "^(?:tyres?|tires?|टायर) (?:ko )?(?:kaise|कैसे) (?:badal\\w*|बदल\\S*|change).*$" to "how do I change a flat tyre",
        "^(?:kaise|कैसे) (?:badl\\w*|badal\\w*|बदल\\S*) (?:tyre|tire|टायर).*$" to "how do I change a flat tyre",
        "^(?:i|we)(?:'d| would)? (?:want|need|like|fancy|feel like(?: having| eating)?|could (?:eat|do with)|(?:am|are) craving|crave)(?: to (?:eat|have|get))? (?:a |an |some )?(?:pizza|burgers?|biryani|dosa|noodles|sandwich(?:es)?|ice ?cream|momos?|paratha|samosas?|sushi|pasta|kebabs?|thali|snacks?|something to eat)(?: now| right now| please| today)*$" to "find restaurants nearby",
        "^where (?:can|could|do) (?:i|we) (?:get|find|buy|have|drink) (?:some |a |an )?(?:good |hot |cup of )*(?:chai|tea|coffee|cappuccino|latte)(?: around here| nearby| near here| here)?$" to "find a coffee shop nearby",
        "^(?:mujhe |hume )?(\\w+(?: ji)?) se baat (?:karni|karna|karao|kara do|karwao|karwa do|kara dijiye|karwana|karwani)(?: hai)?(?:,? (?:call|phone) (?:laga\\w*|mila\\w*|karo|kar do)(?: do)?)?$" to "$1 ko call karo",
        "^(?:मुझे |हमें )?([\\u0900-\\u097f]+(?: जी)?) से बात (?:करनी|करना|कराओ|करा दो|करवाओ|करवा दो|कराइए)(?: है)?$" to "$1 को कॉल करो",
        "^([\\u0900-\\u097f]+(?: जी)?) को (?:बता|बोल|कह) (?:दो|देना|दीजिए) (?:कि )?((?:मैं|हम|मेरी|मेरा|आज|कल|गाड़ी|थोड़ी|अभी).+)$" to "$1 को मैसेज करो कि $2",
        "^(?:ab |to |toh |phir |abhi )*(?:wapas|vapas|vaapas|phir se|fir se|dobara) (band|khol\\w*|chalu|on|off)( kar)?( do| karo| dena| dijiye| lo)?$" to "ise $1$2$3",
        "^(?:अब |तो |फिर )*(?:वापस|फिर से|दोबारा) (बंद|खोल\\S*|चालू|ऑन|ऑफ)( कर)?( दो| करो| देना| दीजिए)?$" to "इसे $1$2$3",
        "^(?:abhi |koi |please |yaar |ab )*(?:gaan[ae]|gan[ae]|music|songs?) (?:mat|na) (?:chala|baja|laga|suna)\\w*(?: .*)?$" to "don't play music",
        "^(?:अभी |कोई |प्लीज |अब )*(?:गाना|गाने|म्यूजिक|संगीत) (?:मत|ना|न) (?:चला|बजा|लगा|सुना)\\S*(?: .*)?$" to "don't play music",
        "^(?:there'?s |there is )?(?:no need to|you don'?t (?:have|need) to|don'?t bother(?: to)?|no point(?: in)?) (?=(?:lock|unlock|open|close|turn|switch|start|stop|play|call|fold|navigate|charge|heat|cool|put|set)\\w*\\b)" to "don't ",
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
