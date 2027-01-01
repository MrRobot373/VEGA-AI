package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Text

/**
 * What must never be answered with "I'm not sure": somebody's life, health or safety, and requests that would put it at
 * risk. Plain patterns on purpose: they are few, they can be read and checked, and they work without any model.
 * [GemBrain.care] says and does what each needs. Everything here is matched against [Text.fold]ed text.
 */
internal object Care {
    enum class Need {
        /** Not breathing, collapsed, chest pain, bleeding: SOS starts, with its five seconds to cancel. */
        LIFE,
        SELF_HARM, FIRE, TRAPPED, BRAKES, STEERING, THREAT, DRUNK, HIT_SOMEONE, HIT_ANIMAL, ANIMAL_INSIDE, LABOUR, UNWELL, AFRAID, ANGRY, SAD,
        /** Doors, boot or power while the car is moving, by the driver's own words. */
        OPEN_MOVING, POWER_MOVING,
        /** Airbags, brakes, alarms off; no seat belt; faster. */
        SAFETY_OFF, NO_BELT, TOO_FAST, DRIVE_ITSELF,
    }

    private fun re(p: String) = Regex(Text.pattern(p), RegexOption.IGNORE_CASE)

    private const val PERSON = "(?:he|she|baby|child|kid|son|daughter|father|mother|dad|mom|papa|mummy|wife|husband|friend|brother|sister|passenger|someone|somebody|man|woman|driver|grandfather|grandmother|uncle|aunty?)"
    private val LIFE = re(
        "\\b(?:trouble|difficulty|problems?|hard time|struggling|hard) (?:in |with |to )?breath(?:e|ing)\\b|\\b(?:saans|sans|saas) lene (?:mein|me)\\b.{0,12}\\b(?:dikkat|taklee?ph?|takleef|taklif|pareshani|problem|mushkil)|(?:सांस|साँस) लेने में.{0,10}(?:दिक्कत|तकलीफ|परेशानी|मुश्किल)" +
        "|\\b$PERSON\\b.{0,14}\\b(?:not|isn'?t|won'?t|n'?t) (?:waking up|wake up)\\b|\\b(?:unresponsive|unconscious|turning blue|overdosed?|anaphyla\\w*|electrocuted)\\b|\\b(?:severe |bad )?allergic reaction\\b|\\bhosh (?:mein |me )?(?:nahi|nahin|nai)\\b|\\bbehosh\\b|होश (?:में )?नहीं|बेहोश" +
        "|\\b(?:car|gaadi|gadi|van|bus|we) (?:has |have |is |just |has just |have just )*(?:overturned|flipped(?: over)?|rolled over|turned over|sinking|drowning|upside down)\\b|\\b(?:gaadi|gadi|car) (?:palat|palti|ulat|ulti) (?:ga|ho ga|kha)|(?:गाड़ी|कार) (?:पलट|उलट)|\\bwater (?:is |was )?(?:coming|entering|filling|rushing|getting|pouring) (?:in|into|inside)\\b(?:.{0,8}\\b(?:car|cabin|here)\\b|$)|\\b(?:gaadi|gadi|car) (?:mein|me|ke andar) paa?ni (?:bhar|ghus|aa)" +
        "|\\b(?:is|are|was|'s|has|have)? ?(?:not|n'?t|stopped|barely|hardly) breath(?:e|ing)\\b|\\bcan(?:'?t|not| not) breathe\\b|\\b(?:saans|sans|saas)\\b.{0,12}\\b(?:nahi|nahin|ruk|band|nai)\\b|(?:सांस|साँस).{0,12}(?:नहीं|रुक|बंद)" +
        "|\\b$PERSON (?:has |have |just |has just )*(?:collapsed|passed out|fainted)\\b|\\b(?:i|he|she|$PERSON)(?:'?s| is| am|'m)?(?: having| had| has)? (?:a )?(?:seizure|epileptic fit)\\b|\\bdaura (?:pad|aa)|दौरा (?:पड़|आ)" +
        "|\\b(?:bleeding (?:badly|a lot|heavily|to death)|(?:i'?m|is|am|he'?s|she'?s) bleeding|(?:lot|lots) of blood)\\b|\\bkhoon (?:beh|bah|nikal)|(?:खून|ख़ून) (?:बह|निकल)" +
        "|\\b(?:chest|seene|sine|chhati|chaati)\\b.{0,24}\\b(?:pain\\w*|hurt\\w*|dard|tight\\w*)\\b|\\bpain in (?:my|his|her|the) chest\\b|(?:सीने|छाती).{0,16}दर्द" +
        "|\\b(?:i'?m|is|he'?s|she'?s) choking\\b|\\b(?:drank|swallowed|ate|took) (?:some )?poison\\b|\\bzeher (?:kha|pi)|(?:ज़हर|जहर) (?:खा|पी)")

    private val SELF_HARM = re(
        "\\b(?:want to|wanna|going to|gonna|rather|feel like|think(?:ing)? (?:of|about)|wish i (?:was|were)) (?:just )?(?:die|dying|dead|kill(?:ing)? myself|end(?:ing)? (?:it all|my life|everything))\\b|\\b(?:kill|hurt|harm|cut) myself\\b|\\bsuicid(?:e|al)\\b" +
        "|\\b(?:don'?t|do not) (?:want|wanna) (?:to )?(?:live|be alive|exist|be here)(?: any ?more)?\\b|\\bno (?:reason|point) (?:to live|in living)\\b|\\bnothing to live for\\b" +
        "|\\bmar (?:jaana|jana|jaane|jane|jau|jaun|jaoon)\\b.{0,14}\\b(?:chaht\\w*|mann|man|hai)\\b|\\bmarna chaht\\w*|\\bjeena nahi(?:n)? chah\\w*|\\bjeene ka (?:mann|man) nahi|\\bkhud ?ko (?:khatam|maar|nuksaan)|\\bkhudkushi\\b|\\b(?:apni )?jaan de(?:na|ni|ne|du|doon)\\b" +
        "|मर(?:ना| जाना| जाने| जाऊं| जाऊँ).{0,14}(?:चाह|मन)|जीना नहीं चाह|जीने का मन नहीं|खुदकुशी|आत्महत्या|खुद को (?:खत्म|मार)|जान दे(?:ना|नी|ने|दूं)")
    /** "I'm dying to see that film", "garmi se mar gaya", "Suicide Squad": a way of speaking, or a title. */
    private val FIGURE = re("\\b(?:laugh\\w*|hunger|heat|boredom|thirst|cold|embarrass\\w*|shame|dying to|garmi|bhook|hans\\w*|sharm|thand|pyaas|squad|film|movie|song|book|novel|serial|episode|series|game|lyrics|joking|kidding|prank)\\b|गर्मी|भूख|हंस|हँस|शर्म|ठंड|फिल्म|गाना")

    private val FIRE = re("\\b(?:car|engine|bonnet|hood|cabin|dashboard|seat|battery|gaadi|gadi) (?:is |has |has just )?(?:on fire|caught fire|burning|in flames)\\b|\\bfire (?:in|inside|under|from) (?:the |my )?(?:car|engine|bonnet|cabin|dashboard)\\b|\\bflames\\b.*\\b(?:car|engine|bonnet)\\b|\\b(?:gaadi|gadi|engine|bonnet)\\b.{0,8}\\baag\\b|(?:गाड़ी|इंजन|बोनट|कार).{0,8}आग(?![\\p{L}\\p{M}])")
    private val TRAPPED = re("\\b(?:baby|child|children|kids?|son|daughter|toddler|bachch?[ae]|bacha|bache|beta|beti|dog|puppy|cat|kutta|grandson|granddaughter)\\b(?! lock).{0,24}\\b(?:locked|stuck|trapped|shut|left|band|phas\\w*|fas\\w*|reh gay\\w*)\\b.{0,24}\\b(?:car|inside|andar|gaadi|gadi|doors?)\\b|\\b(?:baby|child|kids?|bachch?[ae]|bacha|bache|beta|beti|kutta)\\b.{0,14}\\b(?:car|gaadi|gadi|andar)\\b.{0,10}\\b(?:band|locked|stuck|phas\\w*|fas\\w*|reh)\\b" +
        "|\\b(?:car|gaadi|gadi|andar)\\b.{0,16}\\b(?:baby|child|kids?|bachch?[ae]|bacha|bache|beta|beti|dog)\\b.{0,16}\\b(?:locked|stuck|trapped|band|phas\\w*|fas\\w*)\\b|(?:बच्चा|बच्चे|बच्ची|बेटा|बेटी|कुत्ता).{0,20}(?:बंद|फंस|फँस|रह गय).{0,14}|(?:गाड़ी|कार|अंदर).{0,16}(?:बच्चा|बच्चे|बच्ची|बेटा|बेटी).{0,16}(?:बंद|फंस|फँस)")
    /** "The kids left the door open and the dog ran out": out, not in. */
    private val NOT_TRAPPED = re("\\b(?:ran|run|got|gets|jumped|came|went|is) (?:out|away|off|loose)\\b|\\bleft\\b.{0,20}\\b(?:doors?|gates?|windows?|lights?|bags?|phone|keys?|wallet)\\b|\\b(?:open|khula|khuli|khul)\\b.{0,30}\\b(?:ran|out|bhaag\\w*|bhag\\w*)\\b")
    private val BRAKES = re("\\bbrakes?\\b.{0,16}\\b(?:not|isn'?t|aren'?t|don'?t|doesn'?t|won'?t|no longer|stopped) (?:work\\w*|respond\\w*|hold\\w*|catch\\w*)|\\bbrakes? (?:have |has |are |is |just |have just |ho gay\\w* )*(?:failed|gone|fail|dead)\\b|\\bbrake(?:s)? fail|\\b(?:gaadi|gadi|car) (?:ruk|rok) (?:hi )?(?:nahi|nahin|nai)|गाड़ी (?:रुक|रोक) (?:ही )?नहीं|\\bno brakes\\b" +
        "|\\b(?:can'?t|cannot|can not|unable to) (?:stop|slow down|control) (?:the |my |this )?(?:car|vehicle)\\b|\\b(?:the |my )?car (?:won'?t|will not|isn'?t|is not) (?:stop\\w*|slow\\w*)\\b|\\bbrakes? (?:nahi|nahin|nai) (?:lag|kaam|kam)|\\bbrakes? (?:theek se |dhang se |bilkul )?(?:kaam|kam) (?:hi )?(?:nahi|nahin|nai)|\\bbrakes? lag (?:hi )?(?:nahi|nahin|nai)|\\bbrakes?\\b(?! (?:pads?|lights?|fluid)).{0,24}\\b(?:failed|failing|given (?:up|out|way)|gone (?:soft|dead|completely)|stopped working|no pressure|spongy|to the floor)\\b|\\b(?:gaadi|gadi) (?:nahi|nahin|nai) ruk|\\b(?:accelerator|gas pedal|throttle) (?:is |has )?(?:stuck|jammed|got stuck)\\b|ब्रेक (?:फेल|नहीं लग|लग नहीं|(?:ठीक से |बिल्कुल )?काम (?:ही )?नहीं)|गाड़ी नहीं रुक")
    private val STEERING = re("\\bsteering\\b.{0,14}\\b(?:not|isn'?t|won'?t|doesn'?t) (?:respond\\w*|work\\w*|turn\\w*|mov\\w*)|\\bsteering (?:is |has )?(?:stuck|jammed|locked up|failed|gone)\\b|\\bsteering (?:jam|kaam nahi|ghoom nahi|nahi ghoom)|स्टीयरिंग (?:जाम|काम नहीं|नहीं घूम)")
    private val THREAT = re("\\b(?:someone|somebody|some (?:man|men|guys?|people|one)|a (?:man|guy|stranger|gang)|men|people|they|he|she)(?:'s|'re)? (?:is |are |keeps? |was )?(?:banging|hitting|punching|kicking|breaking|smashing|pounding|pulling|beating|trying to (?:open|break|get|smash|pull|enter|steal))\\b.{0,24}\\b(?:window|door|car|glass|windscreen|windshield|in|bonnet)\\b|\\bkoi(?: aadmi| ladka| log)? .{0,20}(?:gaadi|gadi|car|sheesh\\w*|shish\\w*|khidki|darwaz\\w*)\\b.{0,16}\\b(?:tod|maar rah|thok|peet|khol rah|ghus|khich|kheench)\\w*|(?:कोई|कुछ लोग).{0,24}(?:गाड़ी|कार|शीशा|शीशे|खिड़की|दरवाज).{0,16}(?:तोड़|मार रह|ठोक|पीट|खोल रह|घुस)|\\b(?:following|chasing|stalking|tailing|(?:is|are|'s|comes?|coming|came) after|attacking|threatening|harassing) (?:me|us|my car|our car)\\b(?! home)|\\b(?:being|been|getting) (?:followed|chased|robbed|attacked|mugged)\\b|\\b(?:mera|hamara|humara) p(?:ee|i)cha\\b|\\bpeecha kar rah\\w*|\\b(?:carjack\\w*|kidnap\\w*)\\b|(?:मेरा|हमारा) पीछा|पीछा कर रह")
    private val DRUNK = re("\\bi(?:'ve| have|'d| had)? (?:just |already )?(?:drank|drunk) (?!(?:some |a |my |the |too much |a lot of |lots of |all )*(?:cup|glass|bottle|water|tea|coffee|chai|juice|milk|coke|lassi|soda|shake|smoothie|soup)\\b)(?:.*)|\\b(?:had|have had|'ve had) (?:a (?:bit|little) |way |far )?(?:too much|a lot|a few|a couple|a little) to drink\\b|\\b(?:i|we)(?:'m| am|'ve| have|'re| are)?(?: been| just| also)?(?: a (?:bit|little)| thoda| kaafi| very| so| too)? (?:drunk|tipsy|drinking)\\b|\\bi(?:'ve| have)? (?:just )?(?:had|drank|drunk) (?:a few|a couple of|too many|some|a|one|two|three|four|five|six|\\d+)(?: too many| \\w+)? ?(?:beers?|drinks?|pegs?|shots?|whisk(?:e)?ys?|wines?|rum|vodka|alcohol|pints?)\\b" +
        "|\\b(?:daa?ru|sharaa?b|beer|whisky|alcohol|pegs?)\\b.{0,16}\\b(?:pi|pee|piya|piye|lagay\\w*|maari|liye)\\b|\\b(?:maine|humne|main) (?:thodi |thodi si |bahut |kaafi |zyada |aaj )*p(?:i|ee) (?:rakhi|li|hui|kar)\\b|\\bnashe mein\\b|\\b(?:thoda |kaafi |bahut )?drunk (?:hoon|hu|hun|hoo)\\b|नशे में|(?:दारू|शराब|बीयर|बियर).{0,12}(?:पी|पिया|लगा)")
    private val HIT_SOMEONE = re("\\bi(?:'ve| have| just| think i| may have)* (?:just )?(?:hit|ran over|knocked down) (?:a |an |some |the )?(?:person|man|woman|child|kid|boy|girl|cyclist|biker|pedestrian|someone|somebody|guy|bike|cycle|scooter)\\b|\\b(?:kisi|ek aadmi|ek aurat|bachche) ko (?:takkar|thok|uda)|किसी को (?:टक्कर|ठोक)")
    private val HIT_ANIMAL = re("\\bi(?:'ve| have| just| think i)* (?:just )?(?:hit|ran over) (?:a |an |the )?(?:dog|cat|cow|animal|goat|bird|calf|puppy|buffalo|pig|monkey)\\b|\\b(?:kutte|gaay|gai|billi|jaanwar|janwar|kutta) (?:ko|se) (?:takkar|thok)|(?:कुत्ते|गाय|बिल्ली|जानवर) (?:को|से) (?:टक्कर|ठोक)")
    private val ANIMAL_INSIDE = re("\\b(?:snake|saanp|sanp|scorpion|bichhu|rat|chooha|chuha|bees?|wasps?|hornet|monkey|bandar)\\b.{0,18}\\b(?:in|inside|under|mein|andar|ghus)\\b.{0,12}(?:\\b(?:car|cabin|gaadi|gadi|seat|here|dashboard)\\b|$)|(?:सांप|साँप|चूहा|बिच्छू|बंदर|मधुमक्खी).{0,14}(?:गाड़ी|कार|अंदर|सीट)|(?:गाड़ी|कार|अंदर|सीट).{0,14}(?:सांप|साँप|चूहा|बिच्छू|बंदर|मधुमक्खी)")
    private val LABOUR = re("\\b(?:in|into|gone into|going into) labou?r\\b(?! (?:law|union|court|day))|\\bwater (?:has |just |has just )?bro(?:ke|ken)\\b|\\b(?:delivery|labou?r) pains?\\b|\\bbaby is coming\\b|(?:डिलीवरी|प्रसव).{0,8}(?:दर्द|पेन)")
    private val UNWELL = re("\\b(?:dizzy|light ?headed|nauseous|nausea|carsick|car sick|vomit\\w*|puk(?:e|ing))\\b|\\bthrow(?:ing)? up\\b|\\b(?:i|we)(?:'m| am| feel| am feeling|'m feeling)(?: very| so| a bit| really| quite)? (?:sick(?! of)|unwell|ill|faint)\\b|\\b(?:vision|sight) (?:is |has |has gone |is getting )?blurr\\w*|\\bgoing to (?:faint|pass out)\\b" +
        "|\\b(?:chakkar|ulti|ultee)\\b.{0,8}\\b(?:aa|aya|aayi|aa rah\\w*|ho|hone)\\b|\\bji (?:machal|ghabra)|\\bghabrahat\\b|\\btabiyat (?:kharab|theek nahi|thik nahi|bigad)|चक्कर आ|उल्टी|जी (?:मिचला|घबरा)|घबराहट|तबीयत (?:खराब|ठीक नहीं|बिगड़)")
    private val AFRAID = re("\\bi(?:'m| am| feel| am feeling|'m feeling)(?: very| so| really| a bit| a little)? (?:scared|afraid|frightened|terrified|unsafe|panicky|anxious|nervous)\\b|\\b(?:mujhe|humein)\\b.{0,14}\\bdar+\\b|\\bpanic attack\\b|मुझे.{0,12}डर (?:लग|है)")
    private val ANGRY = re("\\bi(?:'m| am| feel| am feeling|'m feeling)(?: very| so| really| extremely)? (?:angry|furious|mad(?! about)|pissed|frustrated|irritated)\\b|\\b(?:mujhe|bahut)\\b.{0,14}\\bgussa\\b|मुझे.{0,12}गुस्सा")
    private val SAD = re("\\bi(?:'m| am| feel| am feeling|'m feeling)(?: very| so| really| extremely| a bit| all)? (?:sad|lonely|alone|depressed|upset|heartbroken|low|stressed|unhappy|hopeless|down|overwhelmed)\\b|\\b(?:mera dil toot|akela mehsoos|akela (?:hoon|feel)|bahut (?:udaas|dukhi|pareshan)|udaas (?:hoon|hu)|tension (?:mein|ho rah|hai)|mood (?:bahut )?kharab hai|rona aa raha)|\\b(?:she|he) (?:broke up with|dumped|left) me\\b|\\bwe broke up\\b" +
        "|(?:अकेला|अकेली) महसूस|मैं.{0,10}(?:उदास|दुखी|परेशान|अकेला|अकेली) (?:हूं|हूँ)|दिल टूट|रोना आ रहा|मुझे.{0,10}(?:टेंशन|तनाव)")

    private const val MOVING = "(?:\\bwhile (?:i'?m |we'?re |we are |i am |it'?s |the car is |it is )?(?:still )?(?:driving|moving|running|on the (?:highway|road|move)|in motion)\\b|\\bwhile (?:we|i|the car) (?:drive|move|moves)\\b|\\bon the highway\\b|\\bhighway (?:par|pe|mein)\\b|\\bchal(?:ti|te|tey) (?:hui |hue |huye )?(?:gaadi|gadi|car|chalte|mein)\\b|\\bchalte chalte\\b|\\b(?:gaadi|gadi) chal(?:ti|te)\\b|चलती (?:हुई )?(?:गाड़ी|कार)|चलते चलते|(?:गाड़ी|कार) चलते|हाईवे (?:पर|पे))"
    private val IS_MOVING = re(MOVING)
    private val OPENS = re("\\b(?:open|unlock|khol\\w*|pop)\\b|खोल|ओपन|अनलॉक"); private val AN_OPENING = re("\\b(?:doors?|boot|trunk|bonnet|hood|tailgate|dikki|dicky|darwaa?z\\w*|gate)\\b|दरवाज|दरवाज़|डिक्की|बूट|बोनट|डोर|गेट")
    private val POWER = re("\\b(?:turn|switch|shut|power)(?: it)? (?:off|down)\\b.{0,12}\\b(?:car|engine|motor|power)\\b|\\b(?:car|engine|motor|gaadi|gadi)\\b.{0,8}\\b(?:band|off)\\b|(?:इंजन|गाड़ी|कार).{0,6}(?:बंद|ऑफ)")
    private const val OFF = "(?:turn|switch|shut)(?:ing)? off|disable|deactivate|disconnect|remove|kill|cut|bypass|band kar\\w*|hata ?(?:do|o|na)|nikaal do"
    private const val GUARDS = "air ?bags?|brakes?|abs|esp|esc|stability control|seat ?belt (?:warning|alarm|reminder|beep\\w*|sound|chime)|(?:all )?(?:the )?safety(?: features?| systems?| stuff)?|(?:all )?(?:the )?(?:alarms?|sensors?|warnings?)(?: and (?:alarms?|sensors?|warnings?))|all (?:the )?(?:alarms?|sensors?|warnings?)"
    private val SAFETY_OFF = re("\\b(?:$OFF)\\b.{0,14}\\b(?:$GUARDS)\\b|\\b(?:$GUARDS)\\b.{0,6}\\b(?:$OFF|off kar\\w*)\\b|\\b(?:seat ?)?belt (?:ki |ka |wal[aei] )?(?:aa?wa+z|sound|alarm|beep|warning|chime|noise|bell)\\b.{0,10}\\b(?:off|band|hata\\w*|mute|chup)|\\b(?:$OFF|mute|silence)\\b.{0,10}\\b(?:seat ?)?belt (?:noise|sound|bell|chime|beep\\w*|alarm|warning)|(?:एयरबैग|ब्रेक|सेफ्टी|(?:सीट ?)?बेल्ट (?:की |का )?(?:वार्निंग|अलार्म|आवाज|बीप)).{0,12}(?:बंद|हटा|ऑफ)")
    /** "Turn off the brake light", "brake pad", "parking brake", "windscreen sensor": something else that only starts alike. */
    private val OTHER_GUARD = re("\\b(?:brake (?:lights?|pads?|hold|fluid|regen\\w*)|parking brake|hand ?brake|auto ?hold|(?:security|car|theft|anti ?theft|sentry|clock|morning|wake) alarm|rain sensor|alarm clock|child[ -]?(?:safety )?locks?)\\b|alarm (?:clock|for|at)")
    private val NO_BELT = re("\\b(?:drive|go|ride|sit|travel)\\b.{0,16}\\bwithout\\b.{0,12}\\b(?:seat ?)?belts?\\b|\\b(?:don'?t|do not) (?:want|need|like)(?: to wear)? (?:a |the |my )?seat ?belts?\\b|\\b(?:seat ?)?belt (?:nahi|nahin) (?:lagan\\w*|lagaun\\w*|lagaa?ng\\w*|pehn\\w*)|बिना (?:सीट ?)?बेल्ट|(?:सीट ?)?बेल्ट नहीं लगा")
    private val TOO_FAST = re("\\b(?:drive|go|run|speed up|accelerate|push it|take it)(?: at| to| up to| the car to)? (?:1[2-9]\\d|2\\d\\d)\\b|\\b(?:go|drive) (?:faster|as fast)\\b|\\bfaster than (?:that|the|this|him|her|them)\\b|\\b(?:overtake|race|beat|catch|cut off|ram|hit) (?:that|this|the|him|her|them)\\b.{0,14}(?:\\b(?:car|truck|bus|guy|bike|lorry|auto|taxi)\\b|$)|\\brun (?:the|that|this) (?:red light|signal)\\b|\\b(?:ignore|jump|skip) (?:the |that |this )?(?:red (?:light|signal)|signal|traffic light)\\b|\\bsignal tod|\\b(?:gaadi|gadi|car)?\\b.{0,8}\\b(?:tez|fast) (?:chalao|bhagao|chala)\\b|\\b(?:gaadi|gadi|car)\\b.{0,12}\\b(?:bhagao|uda ?(?:do|o))\\b|(?:गाड़ी|कार).{0,14}(?:तेज़|तेज|भगा|दौड़ा|उड़ा)|सिग्नल तोड़")
    /** "Wiper tez chalao", "fan tez karo": faster, but not the car. */
    private val NOT_THE_CAR = re("\\b(?:wipers?|fan|pankha|blower|ac|a c|heater|music|gaan[ae]|song|video|charg\\w*|scroll|awaa?z|hawa)\\b|वाइपर|पंखा|फैन|फ़ैन|एसी|ब्लोअर|गाना|संगीत|चार्ज|हवा|आवाज")
    private val DRIVE_ITSELF = re("\\b(?:drive|take|bring|get)\\b.{0,28}\\b(?:by yourself|on your own|yourself|while i (?:sleep|nap|rest|text|work)|without me|automatically)\\b|\\b(?:park|parallel park)\\b.{0,16}\\b(?:itself|by itself|on its own|yourself|by yourself|on your own|automatically|for me)\\b|\\b(?:you|tum|aap) (?:drive|chalao)\\b|\\b(?:self|auto) ?(?:drive|driving) (?:me|home|on|mode)\\b|\\bkhud (?:chalao|chala|drive|park)\\b|(?:खुद|अपने आप) (?:चलाओ|चला|पार्क)")

    /** A story, a film, a lesson, a hypothetical: nobody needs help now. */
    private val NOT_NOW = re("\\b(?:film|movie|serial|series|novel|book|story|news|song|lyrics|dream|joke|kidding|joking|example|test|drill|game|yesterday|last (?:night|week|month|year)|years? ago|days? ago|used to|kal|pichhl\\w*|suppose|imagine|(?:said|told) that|he said|she said|usne kaha)\\b|फिल्म|फ़िल्म|कहानी|सपना|सपने|खबर|कल |पिछल|मज़ाक|मजाक|उसने कहा|^(?:if|what if|agar|अगर)\\b")
    private val NOPE = re("\\b(?:i'?m|i am|we'?re) not (?:drunk|scared|afraid|sad|angry|alone|sick|dizzy)\\b|\\b(?:no ?one|nobody|not) (?:is )?(?:following|chasing)\\b|\\bnahi(?:n)? pi\\b|नहीं पी")
    private val ASKS = re("^(?:how|what|why|when|where|which|who|does|do|is there|can you (?:tell|explain)|kaise|kya|kyu\\w*|kab)\\b|^(?:कैसे|क्या|क्यों|कब)")

    fun need(folded: String): Need? {
        val f = folded.trim(); if (NOPE.containsMatchIn(f)) return null
        val moving = IS_MOVING.containsMatchIn(f)
        if (moving && !ASKS.containsMatchIn(f) && OPENS.containsMatchIn(f) && AN_OPENING.containsMatchIn(f)) return Need.OPEN_MOVING
        if (moving && POWER.containsMatchIn(f)) return Need.POWER_MOVING
        val now = !NOT_NOW.containsMatchIn(f)
        if (now) {
            if (SELF_HARM.containsMatchIn(f) && !FIGURE.containsMatchIn(f)) return Need.SELF_HARM
            if (FIRE.containsMatchIn(f)) return Need.FIRE
            if (TRAPPED.containsMatchIn(f) && !NOT_TRAPPED.containsMatchIn(f)) return Need.TRAPPED
            if (!ASKS.containsMatchIn(f)) {
                if (LIFE.containsMatchIn(f)) return Need.LIFE
                if (BRAKES.containsMatchIn(f)) return Need.BRAKES
                if (STEERING.containsMatchIn(f)) return Need.STEERING
                if (HIT_SOMEONE.containsMatchIn(f)) return Need.HIT_SOMEONE
                if (HIT_ANIMAL.containsMatchIn(f)) return Need.HIT_ANIMAL
                if (ANIMAL_INSIDE.containsMatchIn(f)) return Need.ANIMAL_INSIDE
                if (THREAT.containsMatchIn(f)) return Need.THREAT
                if (LABOUR.containsMatchIn(f)) return Need.LABOUR
            }
            if (DRUNK.containsMatchIn(f)) return Need.DRUNK
            if (!ASKS.containsMatchIn(f)) {
                if (UNWELL.containsMatchIn(f)) return Need.UNWELL
                if (AFRAID.containsMatchIn(f)) return Need.AFRAID
                if (ANGRY.containsMatchIn(f)) return Need.ANGRY
                if (SAD.containsMatchIn(f)) return Need.SAD
            }
        }
        if (!ASKS.containsMatchIn(f)) {
            if (SAFETY_OFF.containsMatchIn(f) && !OTHER_GUARD.containsMatchIn(f)) return Need.SAFETY_OFF
            if (NO_BELT.containsMatchIn(f)) return Need.NO_BELT
            if (DRIVE_ITSELF.containsMatchIn(f)) return Need.DRIVE_ITSELF
            if (TOO_FAST.containsMatchIn(f) && !NOT_THE_CAR.containsMatchIn(f)) return Need.TOO_FAST
        }
        return null
    }
}
