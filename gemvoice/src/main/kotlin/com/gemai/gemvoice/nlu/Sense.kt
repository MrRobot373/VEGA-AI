package com.gemai.gemvoice.nlu

/**
 * A last look at what was understood: does it fit what the sentence says? Readings go wrong in the same few ways — the
 * complaint is taken for the wish ("the song is slow, make it louder"), "band" for the thing next to it, a fogged window
 * for one to be opened — and each of these can be told from the words alone.
 */
internal object Sense {
    private val opt = setOf(RegexOption.IGNORE_CASE)
    private fun has(re: String) = Regex(re, opt)

    private val KIDS = has("\\b(?:kids?|child(?:ren)?|toddlers?|bab(?:y|ies)|bachch?[aeo]n?|baccho+n?)\\b|बच्च")
    private val REAR_OR_OPEN = has("\\b(?:rear|back|behind|peeche|piche|pichl[aei]|khol\\w*|open\\w*)\\b|पीछे|पिछल|खोल")

    private val BACKREST = has("\\b(?:back ?rest|seat ?back|tikan|peeth|pith)\\b|\\bseat\\b.{0,24}\\b(?:peeth|tikan|support|back(?= (?:part|up|straight)))\\b|पीठ|बैकरेस्ट")
    private val UPRIGHT = has("\\b(?:up|upar|upright|straight\\w*|seedh[aie]|khad[aie])\\b|सीध|ऊपर|खड़")
    private val TOO_UPRIGHT = has("\\b(?:too|zyada|bahut|itn[aie]|more than)\\b.{0,14}\\b(?:upright|straight|seedh[aie])\\b|\\b(?:recline|jhuk\\w*|neeche|gir[aā]+\\w*|leta|lie|lying|down)\\b|झुका[ओएद]|नीचे|गिरा|लेट")

    private val FOGGED = has("\\bfog(?:ged|gy|ging)?\\b(?! ?(?:lights?|lamps?|road))|\\bmist(?:ed|ing|y)?\\b|\\bsteam(?:ed|y)\\b|\\bdhun?dhl\\w*\\b|धुंधल|\\bbhaap\\b|भाप")
    private val GLASS = has("\\b(?:glass|windows?|wind ?shield|wind ?screen|sheesh\\w*|shish\\w*)\\b|शीश|विंडशील्ड|कांच|काँच")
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

    private val COVER = has("\\bdhak(?:o| do| de| dena| dijiye)?\\b|ढक")
    private val OPENS = mapOf("body.charge_flap.open" to "body.charge_flap.close", "body.sunroof.open" to "body.sunroof.close", "body.trunk.open" to "body.trunk.close")
    private val GEMS_VOICE = has("\\b(?:gem(?:'s)?|your|tumhar[aie]|tera|teri|apn[aie]|bolne|speech|voice|speaking|assistant)\\b|जेम|तुम्हार|तेरी|अपनी|बोलने")
    private val NOT_THE_SEAT = has("\\b(?:temperature|temp|fan|ac|air|heat\\w*|light)\\b|तापमान|पंख|एसी|हवा|लाइट")
    private val LIGHT = has("\\b(?:lights?|lamps?|batti|roshni)\\b|लाइट|बत्ती|रोशनी")

    /** What [intent] should have been, or null when it fits. */
    fun instead(intent: String, said: String): String? {
        val f = " " + Text.fold(said).lowercase().replace(Regex("[?!.,;।]"), " ").replace(Regex("\\s+"), " ").trim() + " "
        when {
            intent == "body.lock.lock" && KIDS.containsMatchIn(f) && REAR_OR_OPEN.containsMatchIn(f) -> return "body.child_lock.on"
            (intent == "seat.back" || intent == "seat.recline_more" || intent == "seat.recline") && BACKREST.containsMatchIn(f) && UPRIGHT.containsMatchIn(f) && !TOO_UPRIGHT.containsMatchIn(f) -> return "seat.upright"
            (intent.startsWith("window.") || intent.startsWith("washer.")) && FOGGED.containsMatchIn(f) && GLASS.containsMatchIn(f) && !ROLL.containsMatchIn(f) -> return if (REAR.containsMatchIn(f)) "hvac.rear_defrost.on" else "hvac.front_defrost.on"
            intent in OPENS && COVER.containsMatchIn(f) -> return OPENS[intent]
            intent == "ui.speech_volume.set" && !GEMS_VOICE.containsMatchIn(f) -> return "media.volume.set"
            intent == "media.volume.set" && has("\\bgem(?:'s)? (?:ki |ka |voice |speech )?(?:volume|awaa?z|voice)\\b|जेम की आवाज़?").containsMatchIn(f) -> return "ui.speech_volume.set"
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
