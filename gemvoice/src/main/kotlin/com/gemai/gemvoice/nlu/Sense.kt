package com.gemai.gemvoice.nlu

/**
 * A last look at what was understood: does it fit what the sentence says? Readings go wrong in the same few ways — the
 * complaint is taken for the wish ("the song is slow, make it louder"), "band" for the thing next to it, a fogged window
 * for one to be opened — and each of these can be told from the words alone.
 */
internal object Sense {
    private val opt = setOf(RegexOption.IGNORE_CASE)
    private fun has(re: String) = Regex(Text.pattern(re), opt)

    private val KIDS = has("\\b(?:kids?|child(?:ren)?|toddlers?|bab(?:y|ies)|bachch?[aeo]n?|baccho+n?)\\b|बच्च")
    private val REAR_OR_OPEN = has("\\b(?:rear|back|behind|peeche|piche|pichl[aei]|khol\\w*|open\\w*)\\b|पीछे|पिछल|खोल")

    private val BACKREST = has("\\b(?:back ?rest|seat ?back|tikan|peeth|pith)\\b|\\bseat\\b.{0,24}\\b(?:peeth|tikan|support|back(?= (?:part|up|straight)))\\b|पीठ|बैकरेस्ट")
    private val UPRIGHT = has("\\b(?:up|upar|upright|straight\\w*|seedh[aie]|khad[aie])\\b|सीध|ऊपर|खड़")
    private val TOO_UPRIGHT = has("\\b(?:too|zyada|bahut|itn[aie]|more than)\\b.{0,14}\\b(?:upright|straight|seedh[aie])\\b|\\b(?:recline|jhuk\\w*|neeche|gir[aā]+\\w*|leta|lie|lying|down)\\b|झुका[ओएद]|नीचे|गिरा|लेट")

    private val FOGGED = has("\\bfog(?:ged|gy|ging)?\\b(?! ?(?:lights?|lamps?|road))|\\bmist(?:ed|ing|y)?\\b|\\bsteam(?:ed|y)\\b|\\bdhun?dhl\\w*\\b|धुंधल|\\bbhaap\\b|भाप")
    private val GLASS = has("\\b(?:glass|windows?|wind ?shield|wind ?screen|sheesh\\w*|shish\\w*)\\b|शीश|विंडशील्ड|कांच|काँच")
    private val MIRROR = has("\\b(?:side |door |wing )?mirrors?\\b|मिरर")
    private val WARMING = has("\\b(?:warm|heat|defog|garam)\\b|गरम|गर्म")
    private val ROLL = has("\\b(?:roll|open|close|shut|lower|raise|band|bandh|khol\\w*|neeche|upar)\\b|बंद|खोल|नीचे|ऊपर")
    private val REAR = has("\\b(?:rear|back|peeche|piche|pichl[aei])\\b|पीछे|पिछल")

    private val MORE = "badha\\w*|tez|zyada|jyada|loud(?:er)?|up|increase|raise|crank|higher|faster|बढ़ा\\S*|बढा\\S*|तेज़?|ज़्यादा|ज्यादा|ऊँच\\S*"
    private val LESS = "kam|ghata\\w*|dheem[aei]|dheere|halk[aie]|dheel[aie]|low(?:er)?|down|reduce|decrease|quiet(?:er)?|soft(?:er)?|slow(?:er)?|less|कम|घटा\\S*|धीम\\S*|धीरे|मंद|हल्क\\S*"
    private val DO = "kar\\w*|do|de|dijiye|kijiye|dena|kariye|कर\\S*|दो|दे|दीजिए|कीजिए|कीजिये|देना"
    /** "… tez karo", "बढ़ा दो", "make it louder", "turn the fan down": the direction that is asked for. */
    private val ASKED = has("(?<!\\S)(?:thod[aie] (?:sa |si )?|zara |थोड़[ाीे] |ज़रा )?($MORE|$LESS)(?: (?:sa|si|se))? (?:$DO)(?!\\S)|\\b(?:make|turn|bring|put|get|crank|need|want)\\b(?: \\S+){0,4}? ($MORE|$LESS)\\b|^(?:please )?(increase|raise|crank|reduce|decrease|lower)\\b|(?<!\\S)(badhao|ghatao|बढ़ाओ|बढाओ|घटाओ)(?!\\S)")
    private val MORE_ONLY = Regex("(?:$MORE)", opt)
    private val PAIRS = mapOf("media.volume_up" to "media.volume_down", "hvac.relative.fan_up" to "hvac.relative.fan_down")
    private val BACK = PAIRS.entries.associate { (a, b) -> b to a }

    private val HOT = has("\\b(?:garmi|pasina|sweat\\w*|burning up|boiling|roasting|(?:too|so|very|bahut|bohot|zyada) (?:hot|warm|garam))\\b|गर्मी|पसीन|(?:बहुत|इतनी|ज़्यादा) गर")
    private val COLD = has("\\b(?:thand (?:lag|hai|bahut|ho)|bahut thand|sardi|freezing|shivering|chilly|(?:too|so|very|bahut|bohot|zyada) (?:cold|thand[aie]?))\\b|ठंड लग|सर्दी|(?:बहुत|इतनी|ज़्यादा) ठंड")
    private val WARM_ASKED = has("\\b(?:temperature|temp|heater|heating|warm(?:er)? (?:it|up|the)|garam kar\\w*)\\b|तापमान|हीटर|गर[्]?म कर")
    private val COOL_ASKED = has("\\b(?:temperature|temp|cool\\w*|thand[aie] kar\\w*|ac|a c)\\b|तापमान|ठंड[ाीे] कर|कूल|एसी")

    private val COVER = has("\\bdhak(?:o| do| de| dena| dijiye)?\\b|ढक(?!्कन)")
    private val OPENS = mapOf("body.charge_flap.open" to "body.charge_flap.close", "body.sunroof.open" to "body.sunroof.close", "body.trunk.open" to "body.trunk.close")
    private val GEMS_VOICE = has("\\b(?:gem(?:'s)?|your|tumhar[aie]|tera|teri|apn[aie]|bolne|speech|voice|speaking|assistant)\\b|जेम|तुम्हार|तेरी|अपनी|बोलने")
    private val NOT_THE_SEAT = has("\\b(?:temperature|temp|fan|ac|air|heat\\w*|light)\\b|तापमान|पंख|एसी|हवा|लाइट")
    private val LIGHT = has("\\b(?:lights?|lamps?|batti|roshni)\\b|लाइट|बत्ती|रोशनी")

    /** "My friend has gone, leave guest mode", "kutta utar gaya, pet mode hatao". */
    private val MODE = Regex("security\\.(?:guest|valet|pet|camp|carwash|privacy|sentry)\\.on")
    private val OUT_OF_IT = has("\\b(?:end|exit|quit|stop|disable|deactivate|remove|cancel|(?:get|come) (?:me |us )?out of|take (?:me |us |it )?out of|no (?:more|longer)|hata\\w*|nikal\\w*|nikl\\w*|khatam|khatm|band|bandh|off|(?:done|finished) with|back to normal|normal mode)\\b|\\bleave\\b(?!.*\\bon\\b)|\\bback from (?:the )?valet\\b|हटा|बंद|खत्म|ख़त्म|निकल|निकाल")
    private val INTO_IT = has("\\b(?:turn|switch|put|keep) (?:\\S+ ){0,3}on\\b|\\bon (?:kar\\w*|rakh\\w*)\\b|\\b(?:chalu|chaloo|shuru|laga (?:do|de|dijiye)|lagao|activate|enable|start)\\b|चालू|शुरू|लगा|ऑन कर|\\b(?:don'?t|do not|never|mat)\\b|मत")

    private val HANDLE = has("\\bhandles?\\b|हैंडल")
    private val COMES_OUT = has("\\b(?:out|bahar|baahar|nikal\\w*|pop\\w*|present\\w*|come|flush|tuck\\w*)\\b|बाहर|निकल")
    private val STOPS = has("\\b(?:stop|don'?t|do not|never|quit|disable|off|band|mat|nahi)\\b|बंद|मत|नहीं")
    private val BLIND = has("\\b(?:cover|parda|purdah|shade|sun ?shade|blinds?|curtain)\\b|कवर|पर्दा|परदा|शेड|सनशेड")
    private val TAKES_AWAY = has("\\b(?:hata\\w*|khol\\w*|open|remove|pull(?:ed)? back|roll(?:ed)? back|slide (?:\\S+ ){0,3}back|take (?:\\S+ ){0,3}off|nikal\\w*)\\b|हटा|खोल|निकाल")
    private val ROOF = has("\\b(?:sun ?roof|roof|chhat|chhatt?|glass roof)\\b|सनरूफ|छत")
    private val BUTTONS = has("\\b(?:buttons?|switch(?:es)?|controls?)\\b(?! on\\b| off\\b)|बटन|स्विच")
    private val WINDOW = has("\\b(?:windows?|khidki\\w*|sheesh\\w*|glass)\\b|खिड़क|शीश|विंडो")
    private val BEHIND = has("\\b(?:rear|back|peeche|piche|pichh?l[aei]) (?:ka |ke |ki |wal[aei] |glass |sheesh\\w* |windscreen )*(?:wipers?|wipe)\\b|\\bwipers?\\b.{0,12}\\b(?:rear|at the back|behind|peeche)\\b|\\b(?:out|see) (?:of )?(?:the )?(?:back|rear)\\b|\\bsee behind\\b|(?:पीछे|पिछल\\S*) (?:का |के |की |वाल\\S* |शीशे )*वाइपर|रियर वाइपर")
    private val WIPE = has("\\b(?:wash\\w*|clean|spray|pa+ni|dho\\w*)\\b|पानी|धो|साफ")
    private val SHOWS = has("\\b(?:show|see|watch|view|recorded|clips?|footage|dikha\\w*|dekh\\w*)\\b|दिखा|देख")
    private val UNFOLDS = has("\\b(?:seats? (?:\\S+ ){0,2}(?:up again|back up|unfold\\w*)|wapas khol\\w*|(?:seat|seats) (?:wapas )?khol\\w*|unfold\\w*|baithega|baithenge|baithna hai)\\b|वापस खोल|सीट खोल|बैठेगा|बैठेंगे")
    private val DEGREES = has("\\b(?:degrees?|digree)\\b|डिग्री")
    private val UP_DOWN = has("\\b(?:up|down|upar|neeche|niche|vertical\\w*|tilt\\w*|jhuka\\w*)\\b|ऊपर|नीचे|झुका")
    private val ENGINE = has("\\bengine\\b|इंजन")
    private val AT_SIGNALS = has("\\b(?:red ?lights?|traffic lights?|signals?|lal batti|when (?:i|we) stop)\\b|सिग्नल|लाल बत्ती|रेड लाइट")

    /**
     * A car has a dozen lights, and "light" alone means the headlights. Which other one is meant is said next to it: what it
     * is for (reading), where it is (over my head, at our feet, in the boot) or when it shines (after I park).
     */
    private val HERS = has("\\b(?:her|his|she|he|wife|husband|passenger|bagal|unke|unki|unko|uske|uski)\\b|पैसेंजर|यात्री|बगल|उनक|उसक|पत्नी")
    /** [f] speaks of someone else's side: "her light", "unki light". */
    fun theirs(f: String): Boolean = HERS.containsMatchIn(f)
    fun behind(said: String): Boolean = Text.fold(said).lowercase().let { REAR.containsMatchIn(it) || BEHIND.containsMatchIn(it) }
    private val DECIDES = has("\\b(?:(?:car|it|gaadi) (?:decides?|choose)|hisa+b se|jala bujha|on (?:its|your) own|when it(?:'?s| is) needed)\\b|हिसाब से|जला.?बुझा")
    private val BEAM = has("\\b(?:beam|dipper|high|headlight\\w*|main beam)\\b|बीम|डिपर|हेडलाइट")
    private val OVERHEAD = has("\\b(?:upar|above|over|overhead|head)\\b|ऊपर|सिर")
    private val LIGHTS = listOf(
        has("\\blight show\\b|लाइट शो") to "light.light_show", has("\\b(?:welcome|greet\\w*|swagat)\\b|वेलकम|स्वागत") to "light.welcome",
        has("\\b(?:day ?time|day ?lights|din (?:wali|mein|me|ki)|drl)\\b|दिन (?:वाली|में|की)") to "light.drl",
        has("\\b(?:music|songs?|gaan[aei]|gan[ae]|beat|dhun)\\b.{0,20}\\b(?:saath|sath|with|sync|dance|naach\\w*|naachna)\\b|\\b(?:danc\\w*|sync\\w*|move|along|with) (?:\\w+ ){0,3}(?:music|songs?|beat)\\b|गान\\S* (?:की धुन )?के साथ") to "cabin.light.music_sync",
        has("\\b(?:read|reading|padhn\\w*|padh\\w*|book|paper)\\b|पढ़") to "READ",
        has("\\b(?:(?:above|over) (?:my|her|his|the|our) heads?|(?:above|over) (?:me|her|him|us)|(?:mere|meri|uske|unke|sar|sir) (?:ke )?upar)\\b|(?:मेरे|सिर के|उनके) ऊपर") to "READ",
        has("\\b(?:ceiling|roof|chhat|chat|upar wali)\\b|छत|ऊपर वाली") to "cabin.light.roof",
        has("\\b(?:ground|zameen|zamin|floor outside|under the doors?|step out|utarte|utarne)\\b|ज़मीन|उतरते|उतरने") to "light.puddle",
        has("\\b(?:feet|foot|footwell|pair|pairon|paon|paanv|legs)\\b|पैर|पाँव|पांव") to "cabin.light.footwell",
        has("\\b(?:boot|trunk|dikki|dicky|luggage)\\b|डिक्की|बूट") to "cabin.light.cargo",
        has("\\b(?:back ?seats?|in the back|people behind|peeche (?:baith\\w*|wal\\w*|ki seat)|rear (?:seats?|passengers))\\b|पीछे (?:बैठ|वाल|की सीट)") to "cabin.light.rear",
        has("\\b(?:doors?|darwa+z\\w*)\\b|दरवाज़") to "cabin.light.door", has("\\b(?:dash ?board|dash)\\b|डैशबोर्ड") to "cabin.light.dash")
    private val BY_ITSELF = has("\\b(?:khud|khudse|apne aap|automatic\\w*|(?:by|for) (?:your|it)sel(?:f|ves)|(?:your|its)(?:elf| own)|always|har baar|hamesha)\\b|खुद|अपने आप|ऑटोमैटिक|हमेशा")
    /** Not a thing to do now but how the car should behave: by itself, every time, when I leave. */
    fun fromNowOn(said: String): Boolean { val f = " " + Text.fold(said).lowercase() + " "; return listOf(BY_ITSELF, EACH_TIME, DRIVING, LEAVING).any { it.containsMatchIn(f) } }
    private val EACH_TIME = has("\\b(?:when|whenever|every time|each time|after|auto|while|once|jab|jaise)\\b|ऑटो|जब|जैसे")
    private val LOCKS = has("\\b(?:lock|tala|taala)\\b|ताला|लॉक")
    private val DRIVING = has("\\b(?:driv\\w*|mov\\w*|chalte|chalne|chale|chal pade|chalu hote)\\b|चलते|चलने|चले|चल पड़े")
    private val LEAVING = has("\\b(?:leave|leaving|walk\\w*|step away|go away|gone|away|get out|dur|door ja\\w*|jaa?(?:un|oon|te|ne|ta|ti)\\w*|chala ja\\w*|utar\\w*)\\b|दूर|जाऊ|जाते|जाने|उतर")
    private val AFTER = has("\\b(?:after|once|ke baad|for a (?:bit|while|minute|moment|few)|thodi der|kuch der)\\b|के बाद|थोड़ी देर|कुछ देर")
    private val PARKED = has("\\b(?:park\\w*|get out|getting out|leave|i'?m out|walk\\w*|reach my|my door|utar\\w*|jaane|jaun\\w*|(?:gaadi|car|engine) (?:band|off))\\b|पार्क|उतर|(?:गाड़ी|इंजन) बंद")
    private val STAYS_ON = has("\\b(?:rahe|rahein|rehne d\\w*|(?:leave|keep) (?:\\S+ ){0,4}on|stay\\w* on)\\b|(?:जलती|जलता|चालू) (?:रहे|रहने)")
    private fun light(intent: String, f: String): String? {
        if (AFTER.containsMatchIn(f) && PARKED.containsMatchIn(f)) return "light.follow_home." + if (STAYS_ON.containsMatchIn(f) && !STOPS_IT.containsMatchIn(f) || intent.endsWith("on")) "on" else "off"
        val to = LIGHTS.firstOrNull { it.first.containsMatchIn(f) }?.second ?: return null
        return (if (to == "READ") if (HERS.containsMatchIn(f)) "cabin.light.pass_read" else "cabin.light.driver_read" else to) + "." + intent.substringAfterLast('.')
    }
    private val STOPS_IT = has("\\b(?:don'?t|do not|stop|quit|never|mat|rehna band|(?:jalti|jalta) rehna band)\\b|मत|रहना बंद")
    private val HAPPENING = has("\\b(?:hona|ho jaana|karna) (?:band|rok)\\w*|\\bkeeps? \\w+ing\\b|(?:होना|करना) (?:बंद|रोक)")
    private val HEADLIGHT = has("\\b(?:head ?lights?|head ?lamps?|low beams?|high beams?)\\b|हेडलाइट")

    /** What [intent] should have been, or null when it fits. */
    fun instead(intent: String, said: String): String? {
        val f = " " + Text.fold(said).lowercase().replace(Regex("[?!.,;।]"), " ").replace(Regex("\\s+"), " ").trim() + " "
        when {
            intent == "body.lock.lock" && KIDS.containsMatchIn(f) && REAR_OR_OPEN.containsMatchIn(f) -> return "body.child_lock.on"
            (intent == "seat.back" || intent == "seat.recline_more" || intent == "seat.recline") && BACKREST.containsMatchIn(f) && UPRIGHT.containsMatchIn(f) && !TOO_UPRIGHT.containsMatchIn(f) -> return "seat.upright"
            (intent.startsWith("window.") || intent.startsWith("washer.")) && FOGGED.containsMatchIn(f) && GLASS.containsMatchIn(f) && !ROLL.containsMatchIn(f) -> return if (REAR.containsMatchIn(f)) "hvac.rear_defrost.on" else "hvac.front_defrost.on"
            MODE.matches(intent) && OUT_OF_IT.containsMatchIn(f) && !INTO_IT.containsMatchIn(f) -> return intent.removeSuffix("on") + "off"
            MIRROR.containsMatchIn(f) && (FOGGED.containsMatchIn(f) || WARMING.containsMatchIn(f)) && (intent.startsWith("hvac.") && !intent.endsWith(".off") || intent.startsWith("window.") || intent == "mirror.unfold") -> return "mirror.heat.on"
            intent.startsWith("light.") && ENGINE.containsMatchIn(f) && AT_SIGNALS.containsMatchIn(f) -> return if (STOPS_IT.containsMatchIn(f) || HAPPENING.containsMatchIn(f)) "ice.auto_stop.off" else "ice.auto_stop.on"
            // "Gaadi chalte hi khud lock ho jaye": not now, but from now on.
            (intent == "body.lock.lock" || intent == "body.lock.unlock") && (BY_ITSELF.containsMatchIn(f) || EACH_TIME.containsMatchIn(f) && (LEAVING.containsMatchIn(f) || DRIVING.containsMatchIn(f))) -> { val to = if (STOPS.containsMatchIn(f) || STOPS_IT.containsMatchIn(f)) "off" else "on"
                return if (intent.endsWith("unlock")) "body.approach_unlock.$to" else if (LEAVING.containsMatchIn(f) && !DRIVING.containsMatchIn(f)) "body.walkaway_lock.$to" else "body.auto_lock.$to" }
            // "Take the locks off", "gaadi ka lock hata do": now, unless it says "by itself" or "every time".
            intent.startsWith("body.auto_lock.") && !fromNowOn(said) && !STOPS_IT.containsMatchIn(f) -> return if (intent.endsWith("off")) "body.lock.unlock" else "body.lock.lock"
            intent == "cng.source.petrol" && LOCKS.containsMatchIn(f) -> return "body.lock.lock"
            // "Headlight apne hisaab se jala bujha liya karo": the car is to decide.
            (intent == "light.headlights.on" || intent == "light.headlights.off") && (DECIDES.containsMatchIn(f) || BY_ITSELF.containsMatchIn(f)) && !AFTER.containsMatchIn(f) -> return if (STOPS_IT.containsMatchIn(f)) "light.auto_headlights.off" else "light.auto_headlights.on"
            // "Mere upar wali light" is over my head, not the high beam.
            intent.startsWith("light.high_beam.") && !BEAM.containsMatchIn(f) && OVERHEAD.containsMatchIn(f) -> return light(intent, f)
            (intent == "light.headlights.on" || intent == "light.headlights.off" || intent.startsWith("light.low_beam.")) && LIGHT.containsMatchIn(f) || (intent == "light.headlights.on" || intent == "light.headlights.off") && HEADLIGHT.containsMatchIn(f) ->
                return if (HEADLIGHT.containsMatchIn(f)) (if (AFTER.containsMatchIn(f) && PARKED.containsMatchIn(f)) light(intent, f) else null) else light(intent, f)
            // The part that is named, not the one next to it.
            intent.startsWith("body.door.") && LIGHT.containsMatchIn(f) -> return if (intent.endsWith("open")) "cabin.light.door.on" else if (intent.endsWith("close")) "cabin.light.door.off" else null
            intent.startsWith("body.door.") && HANDLE.containsMatchIn(f) && COMES_OUT.containsMatchIn(f) -> return if (intent.endsWith("close") || STOPS.containsMatchIn(f)) "body.handle_present.off" else "body.handle_present.on"
            (intent == "body.trunk.open" || intent == "body.trunk.close" || intent.startsWith("body.cargo_cover.")) && BLIND.containsMatchIn(f) -> return if (TAKES_AWAY.containsMatchIn(f)) "body.cargo_cover.open" else "body.cargo_cover.close"
            (intent.startsWith("body.sunroof.") || intent.startsWith("body.sunshade.")) && ROOF.containsMatchIn(f) && BLIND.containsMatchIn(f) -> return if (TAKES_AWAY.containsMatchIn(f)) "body.sunshade.open" else "body.sunshade.close"
            (intent == "window.open" || intent == "window.close" || intent == "body.lock.lock" || intent == "body.lock.unlock") && BUTTONS.containsMatchIn(f) && WINDOW.containsMatchIn(f) -> return if (intent == "window.open" || intent == "body.lock.unlock") "body.window_lock.off" else "body.window_lock.on"
            intent.startsWith("wiper.front.") && BEHIND.containsMatchIn(f) -> return intent.replace("front", "rear")
            intent == "washer.front.spray" && (REAR.containsMatchIn(f) && (GLASS.containsMatchIn(f) || WIPE.containsMatchIn(f))) -> return "washer.rear.spray"
            intent == "security.dashcam.on" && SHOWS.containsMatchIn(f) -> return "camera.view.dashcam_clip"
            intent == "seat.back" && UNFOLDS.containsMatchIn(f) -> return "seat.unfold"
            intent.startsWith("mirror.") && intent != "mirror.horizontal.set" && intent != "mirror.vertical.set" && DEGREES.containsMatchIn(f) -> return if (UP_DOWN.containsMatchIn(f)) "mirror.vertical.set" else "mirror.horizontal.set"
            intent == "mirror.horizontal.set" && UP_DOWN.containsMatchIn(f) -> return "mirror.vertical.set"
            intent in OPENS && COVER.containsMatchIn(f) -> return OPENS[intent]
            intent == "ui.speech_volume.set" && !GEMS_VOICE.containsMatchIn(f) -> return "media.volume.set"
            intent == "media.volume.set" && has("\\bgem(?:'s)? (?:ki |ka |voice |speech )?(?:volume|awaa?z|voice)\\b|\\b(?:apni|tumhari|teri|your)(?: own| wali)? (?:volume|awaa?z|voice)\\b|(?:जेम की|अपनी|तुम्हारी|तेरी) आवाज़?").containsMatchIn(f) -> return "ui.speech_volume.set"
            (intent == "body.trunk.open" || intent == "body.trunk.close") && LIGHT.containsMatchIn(f) -> return if (intent.endsWith("open")) "cabin.light.cargo.on" else "cabin.light.cargo.off"
            intent == "hvac.relative.warmer" && HOT.containsMatchIn(f) && !WARM_ASKED.containsMatchIn(f) -> return "comfort.hot"
            intent == "hvac.relative.cooler" && COLD.containsMatchIn(f) && !COOL_ASKED.containsMatchIn(f) -> return "comfort.cold"
        }
        val other = PAIRS[intent] ?: BACK[intent] ?: return null
        // Only a sentence that asks for exactly one direction can overrule.
        val asked = ASKED.findAll(f).map { m -> MORE_ONLY.matches(m.groupValues.drop(1).first { it.isNotEmpty() }) }.toSet()
        val up = asked.singleOrNull() ?: return null
        return other.takeIf { up != (intent in PAIRS) }
    }

    /** "Peeche ki seat ka temperature 22" moves no seat. */
    fun nothingToDoWith(intent: String, said: String): Boolean = intent == "seat.back" && NOT_THE_SEAT.containsMatchIn(Text.fold(said)) && Regex("\\d").containsMatchIn(said)
}
