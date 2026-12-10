package com.gemai.gemvoice.nlu

/**
 * Deterministic command frames: *what* (a device), *do what* (on, off, up, down, open, close, a number) and *where* (a zone),
 * read from the canonical tokens the [Normalizer] makes out of English, Hinglish and Hindi (Devanagari) speech, plus the
 * everyday indirect ways people ask ("I'm cold", "it's raining", "I can't reach the pedals").
 *
 * It runs before the phrase matcher and only answers when the sentence clearly names one command; anything else falls
 * through to the catalogue matcher. Questions ("is the AC on?") never become actions here.
 */
internal object Grammar {

    /** Transliterated Devanagari forms the lexicon doesn't map yet → canonical tokens. */
    private val ALIAS = mapOf(
        "klaaimet" to "climate", "klaimet" to "climate", "difrost" to "defrost", "dephrost" to "defrost", "myoot" to "mute",
        "paarking" to "parking", "gaadee" to "car", "gaadi" to "car", "gadi" to "car", "baahar" to "outside", "bahar" to "outside",
        "havaa" to "air", "hawa" to "air", "saamane" to "front", "saamne" to "front", "dhundh" to "fog", "dhund" to "fog",
        "headlamp" to "headlight", "headlamps" to "headlight", "headlights" to "headlight", "lamps" to "light", "lamp" to "light",
        "lights" to "light", "wipers" to "wiper", "वाइप" to "wipe", "पोंछा" to "wiper", "poncha" to "wiper", "धीमी" to "slow", "dheemi" to "slow", "dhimi" to "slow", "windows" to "window", "khidkiyan" to "window", "seats" to "seat",
        "doors" to "door", "hazards" to "hazard", "flashers" to "hazard", "flasher" to "hazard", "tires" to "tyre", "tire" to "tyre",
        "windscreen" to "glass", "windshield" to "glass", "demist" to "defrost", "demister" to "defrost", "defog" to "defrost",
        "defogger" to "defrost", "defroster" to "defrost", "aircon" to "ac", "tez" to "fast", "dheere" to "slow", "dheema" to "slow",
        "dhimaa" to "slow", "dheemaa" to "slow", "garam" to "warm", "thanda" to "cool", "thandi" to "cool", "thande" to "cool",
        "aage" to "front", "peeche" to "rear", "pichhe" to "rear", "neeche" to "down", "upar" to "up", "gaana" to "music",
        "gaane" to "music", "song" to "music", "songs" to "music", "track" to "music", "awaaz" to "volume", "aawaaz" to "volume",
        "aavaaz" to "volume", "sound" to "volume", "boot" to "trunk", "dikki" to "trunk", "tailgate" to "trunk", "hatch" to "trunk",
        "bonnet" to "frunk", "hood" to "frunk", "sunshade" to "sunroof", "roof" to "sunroof", "batti" to "light",
        "ventilate" to "ventilation", "ventilated" to "ventilation", "cooling" to "cool", "heater" to "heat", "heating" to "heat",
        "heated" to "heat", "louder" to "loud", "khana" to "food", "khane" to "food", "restaurant" to "food",
        "restaurants" to "food", "hungry" to "food", "starving" to "food", "bhookh" to "food", "bhook" to "food", "sheeshe" to "window", "shishe" to "window", "sheese" to "window",
        "dhundhla" to "fog", "dhundla" to "fog", "dhundhli" to "fog", "pouring" to "rain", "drizzling" to "rain", "drizzle" to "rain", "baarish" to "rain", "meetings" to "meeting", "office" to "work", "ghar" to "home",
        "recirculate" to "recirculation", "recirc" to "recirculation", "recirculating" to "recirculation",
        "charger" to "charge", "charging" to "charge", "messages" to "message", "texts" to "message", "text" to "message",
        "kids" to "child", "chaaild" to "child", "chaild" to "child", "chailda" to "child", "children" to "child", "bachche" to "child", "steering" to "steering", "ambient" to "ambient",
        "mood" to "ambient", "brights" to "highbeam", "fog" to "fog", "foggy" to "fog", "fogged" to "fog", "misted" to "fog",
        "raining" to "rain", "rainy" to "rain", "barish" to "rain",
    )

    private val QUESTION_START = setOf("is", "are", "does", "do", "did", "was", "were", "what", "what's", "whats", "how", "why",
        "when", "where", "which", "who", "whose", "should", "tell", "kya", "kaun", "kaunsa", "kitna", "kitni", "kaise", "kab", "kyun")
    private val ON = setOf("on", "start", "lift", "restart", "resume", "enable", "activate", "jalao", "chalao", "chalu", "chala")
    private val OFF = setOf("off", "stop", "disable", "deactivate", "band", "bujhao", "rok", "roko", "shut", "kill")
    private val UP = setOf("increase", "up", "more", "higher", "raise", "badhao", "badha", "fast", "faster", "harder", "full", "max", "boost", "loud")
    private val DOWN = setOf("decrease", "down", "less", "lower", "reduce", "kam", "slow", "slower", "softer", "quieter", "min", "minimum")

    data class Hit(val intent: String, val zone: String? = null, val needsZone: Boolean = false, val slots: Map<String, String> = emptyMap(),
                   val confidence: Double = 0.95)

    /** Words that add nothing to which command was meant. */
    val FILLER = setOf("itself", "anyway", "anyhow", "please", "the", "a", "my", "it", "to", "kar", "karo", "do", "de", "dena", "zara", "jara", "thoda", "na", "ji", "now", "abhi", "can", "you", "could", "would", "will", "and", "of", "in", "#num")

    /** "ghar tak route" is Home, "charging tak route" the nearest charger; anything else is a named place. */
    private fun placeHit(p: String): Hit {
        val w = p.trim().removePrefix("the ")
        return when (w) {
            "home", "ghar", "घर", "mere ghar", "apne ghar" -> Hit("ivi.home")
            "office", "work", "daftar", "दफ्तर", "ऑफिस", "ऑफ़िस" -> Hit("ivi.work")
            "charging", "charger", "charging station", "चार्जिंग", "चार्जर" -> Hit("ivi.charge")
            "food", "khana", "खाना", "restaurant", "रेस्टोरेंट" -> Hit("ivi.food")
            "petrol", "fuel", "petrol pump", "पेट्रोल" -> Hit("ivi.fuel")
            "parking", "पार्किंग" -> Hit("ivi.parking")
            else -> Hit("ivi.destination", slots = mapOf("place" to w))
        }
    }

    fun match(n: Normalized): Hit? {
        val light = " " + n.light.lowercase().replace(Regex("[.,!?']"), " ").replace(Regex("\\s+"), " ").trim() + " "
        val raw = " " + Text.fold(n.raw).lowercase().replace(Regex("[.,!?]"), " ").replace(Regex("\\s+"), " ").trim() + " "
        val t = n.tokens.map { ALIAS[it] ?: it }
        val T = t.toSet()
        fun has(vararg w: String) = w.any { it in T }
        fun say(vararg p: String) = p.any { " $it " in light || " $it " in raw || light.contains(" $it") && it.endsWith("*") }
        val first = t.firstOrNull() ?: return null
        val question = first in QUESTION_START || raw.trimEnd().endsWith(" kya") || raw.trimEnd().endsWith(" hai kya") ||
            (first == "can" || first == "could") && say("can i", "could i") || say("kya hai", "क्या है", "kaise", "कैसे")
        val negHead = raw.substringBefore(":").let { " $it " }
        val negated = listOf("don't", "dont", "do not", "never", "mat", "मत").any { " $it " in negHead || ":" !in raw && " $it " in light } && !say("don't like", "i don't like", "dont like")
        val num = n.quantities.firstOrNull()?.value
        val numUnit = n.quantities.firstOrNull()?.unit
        val off = t.any { it in OFF } || say("switch off", "turn off", "band karo", "band kar")
        val on = !off && (t.any { it in ON } || say("switch on", "turn on", "put on", "kholo", "khol do"))
        val up = t.any { it in UP }
        val down = t.any { it in DOWN }

        // ---------------------------------------------------------------- questions: only "what's playing" and inbox
        if (has("date") && (has("today", "aaj") || say("what's the date", "what is the date", "whats the date", "kya date", "aaj kya tarikh", "tareekh", "tarikh"))) return Hit("assistant.date")
        if (question) {
            if (say("what song", "what's playing", "whats playing", "what is playing", "who is singing", "who's singing", "who sings this",
                    "kaunsa gaana", "kaun sa gaana", "konsa gaana", "कौन सा गाना", "कौनसा गाना", "which song", "song name", "gaana kaunsa"))
                return Hit("media.now_playing")
            if (say("did anyone text", "did anyone message", "did someone text", "did i get any message", "any new message", "any messages"))
                return Hit("ivi.read")
            return null
        }
        if (negated) return Hit("dialog.negated")
        if (has("jawab", "answer", "जवाब") && say("dobara", "again", "repeat", "pichhla", "pichla", "previous", "last", "phir se", "दोबारा", "पिछला")) return Hit("assistant.repeat")

        // ---------------------------------------------------------------- reminders and notes
        Regex(" (?:set (?:an |the |my |a )?(?:wake ?up )?alarm|wake me(?: up)?|alarm (?:laga\\w*|set kar\\w*)|अलार्म लगा\\S*)(?: for| at| ko)? (.*\\d.*|.*(?:baje|बजे|morning|subah|सुबह).*) ").find(raw)?.let { m ->
            var t = m.groupValues[1].trim()
            if (Regex("\\d").containsMatchIn(t) && !Regex("\\b(?:am|pm|a m|p m|baje|बजे|evening|night|shaam|raat)\\b").containsMatchIn(t)) t = Regex("(\\d{1,2}(?:[:.]\\d{2})?)").replaceFirst(t, "$1 am")
            if (!t.startsWith("at ") && !t.startsWith("in ") && !t.startsWith("tomorrow")) t = "at $t"
            return Hit("note.reminder", slots = mapOf("body" to "wake-up alarm $t"))
        }
        Regex("(?:remind me (?:to |about )?|set (?:a )?reminder (?:to |for )?|reminder (?:to |for )?)(.+)").find(light)?.let { m ->
            return Hit("note.reminder", slots = mapOf("body" to m.groupValues[1].trim()))
        }
        Regex("^ (?:please )?(?:set|add|create|make)(?: me)? (?:a |an )?(?:new )?reminder $|^ reminder (?:set|laga\\w*|lagao)(?: karo| kar do| do)? $|^ रिमाइंडर (?:सेट|लगा)\\S*(?: करो| कर दो| दो)? $").find(light)?.let { return Hit("note.reminder", slots = mapOf("body" to "")) }
        Regex("(?:yaad (?:dila|kara|karana|karwa)\\w*)|याद (?:दिला|करा)|^ remind (?!me )|रिमाइंडर|^ i (?:need|have|want) to remember |^ don t let me forget ").find(light)?.let { return Hit("note.reminder", slots = mapOf("body" to light.trim())) }
        // "प्लंबर को कॉल करना नोट कर लो", "sim recharge karna note kar lo kal": the note comes before the verb in Hindi.
        Regex("^ (?:ye |yeh |ise |isko |ये |इसे )?(?!(?:ye|yeh|ये) )(.+?) (?:note|नोट) (?:kar lo|karo|kar do|kar lena|कर लो|करो|कर दो|कर लेना)(?: (.+?))? $").find(light)?.let { m ->
            val body = (m.groupValues[1] + " " + m.groupValues[2]).trim()
            if (body.split(' ').size >= 1 && !Regex("^(?:ek|एक|a|this|ye|yeh|ये)$").matches(body)) return Hit("note.add", slots = mapOf("body" to body))
        }
        Regex("^ (.+?) (?:yaad rakhna|yaad rakho|याद रखना|याद रखो)(?: (.+?))? $").find(light)?.let { m -> return Hit("note.add", slots = mapOf("body" to (m.groupValues[1] + " " + m.groupValues[2]).trim())) }
        Regex("^ note (?!down|to |that |it |this |karo|kar )(.{3,}) $").find(light)?.let { m -> return Hit("note.add", slots = mapOf("body" to m.groupValues[1].trim())) }
        Regex("(?:^ note(?= (?:to|that) )|take a note|make a note|note down|add a note|write down|save a note(?: with the words)?|note karo|note kar lo|note mein likho|note me likho|note likho|नोट में लिखो|नोट मे लिखो|नोट करो|नोट लिखो|नोट कर लो)[: ]*(?:that )?(.*)").find(light)?.let { m ->
            val body = m.groupValues[1].replace(Regex("[ .,;।]*(?:do not do the task now|dont do the task now|don't do it now|kaam abhi mat karna|abhi kaam mat karna|अभी काम मत करना|अभी मत करना)[ .]*$"), "").trim()
            return Hit("note.add", slots = mapOf("body" to body))
        }

        // ---------------------------------------------------------------- apps by name
        Regex("^ (ओनर मैनुअल|मैनुअल|कैलेंडर|नोट्स|सेटिंग्स|मैसेज|म्यूजिक|मैप्स?|कार मैनुअल) (?:ऐप|स्क्रीन)(?: पर)?(?: (?:दिखाओ|खोलो|ओपन|करो))* ").find(light + " ")?.let { m ->
            val app = when (m.groupValues[1]) { "ओनर मैनुअल", "मैनुअल", "कार मैनुअल" -> "manual"; "कैलेंडर" -> "calendar"; "नोट्स" -> "notes"; "सेटिंग्स" -> "settings"; "मैसेज" -> "messages"; "म्यूजिक" -> "music"; else -> "maps" }
            return Hit("app.open", slots = mapOf("app" to app))
        }
        Regex("^ (?:the |my )?(notes|reminders|settings|phone|dialer|messages|calendar|manual|car manual|maps?|music|music player) (?:screen|app|page|section)(?: (?:kholo|dikhao|open|show|khol do|dikha do|karo))* $").find(light)?.let { m ->
            val app = when (m.groupValues[1]) { "music player" -> "music"; "dialer" -> "phone"; "car manual" -> "manual"; "reminders" -> "notes"; "map" -> "maps"; else -> m.groupValues[1] }
            return Hit("app.open", slots = mapOf("app" to app))
        }
        Regex("^ (?:please |can you |pls )?(?:open|kholo|kholein|kholiye|show|launch|start) (?:the |my )?(notes|reminders|settings|calendar|manual|maps?|music|phone|messages)(?: app)? $|^ (?:सेटिंग्स|नोट्स|मैप्स|कैलेंडर) (?:खोलो|खोलें|दिखाओ) $").find(light)?.let { m ->
            val a = m.groupValues[1].ifEmpty { when { "सेटिंग्स" in light -> "settings"; "नोट्स" in light -> "notes"; "मैप्स" in light -> "maps"; else -> "calendar" } }
            return Hit("app.open", slots = mapOf("app" to (if (a == "reminders") "notes" else if (a == "map") "maps" else a)))
        }
        Regex("^ (notes|reminders|settings|calendar|manual|maps?) (?:kholo|dikhao|khol do|dikha do) $").find(light)?.let { m ->
            return Hit("app.open", slots = mapOf("app" to (if (m.groupValues[1] == "reminders") "notes" else if (m.groupValues[1] == "map") "maps" else m.groupValues[1])))
        }
        Regex("^ (?:open|show|launch|start|kholo|dikhao) (?:the |my )?(notes|reminders|music player|music|settings|phone|dialer|messages|messaging|car manual|manual|calendar|maps?|navigation app) ").find(light)?.let { m ->
            val app = when (m.groupValues[1]) { "music player" -> "music"; "dialer" -> "phone"; "messaging" -> "messages"; "car manual" -> "manual"; "reminders" -> "notes"; "maps", "navigation app" -> "maps"; else -> m.groupValues[1] }
            return Hit("app.open", slots = mapOf("app" to app))
        }

        // ---------------------------------------------------------------- calls
        if (say("hang up", "end the call", "end call", "cut the call", "call kaat", "call kato", "call band", "disconnect the call", "drop the call", "कॉल काटो", "कॉल काट दो")) return Hit("ivi.hangup")
        if (say("call utha lo", "call utha", "phone utha lo", "phone utha", "utha lo", "उठा लो")) return Hit("ivi.answer")
        Regex(" (?:get|put) (\\w+(?: \\w+)?) on the (?:phone|line) ").find(light)?.let { return Hit("ivi.call", slots = mapOf("contact" to it.groupValues[1])) }
        if (say("decline the call", "decline", "reject the call", "reject call", "ignore the call")) return Hit("ivi.reject")
        if (say("answer the call", "answer", "pick up the call", "pick up", "call uthao", "uthao", "accept the call", "कॉल उठाओ", "फ़ोन उठाओ", "फोन उठाओ")) return Hit("ivi.answer")
        Regex(" (?:give|gimme) (\\w+(?: \\w+)?) a (?:call|ring) ").find(light)?.let { return Hit("ivi.call", slots = mapOf("contact" to it.groupValues[1])) }
        Regex("^ (?:ring|dial|phone) (?!(?:lagao|karo|kar do|please|someone|somebody) ?$)(\\w+(?: \\w+)?) $").find(light)?.let { return Hit("ivi.call", slots = mapOf("contact" to it.groupValues[1])) }
        if (say("make a call", "make a phone call", "phone call karo", "call karna hai", "kisi ko phone karna hai", "kisi ko call karna hai", "i need to phone someone", "i need to call someone", "i want to call someone", "i want to phone someone", "किसी को फ़ोन करना है", "किसी को फोन करना है", "किसी को कॉल करना है")) return Hit("ivi.call")
        Regex("^ (.+?) (?:ko |को )?(?:dial|डायल)(?: karo| kar do| करो)? $").find(light)?.let { return Hit("ivi.call", slots = mapOf("contact" to it.groupValues[1])) }
        // Only when nothing else is said: "phone lagao" asks who, "mom ko phone lagao" names them
        if (light.trim() in setOf("phone lagao", "call lagao", "call karo", "call kar do", "phone karo", "call someone", "call somebody", "kisi ko call karo", "kisi ko phone karo", "dial karo", "place a call", "call please", "please call", "call"))
            return Hit("ivi.call")
        // "call my friend": the contact is named by what they are; the brain says if it can't find them
        Regex("^ (?:call|phone|ring|dial) my (\\w+) $").find(light)?.let { return Hit("ivi.call", slots = mapOf("contact" to it.groupValues[1])) }

        // ---------------------------------------------------------------- navigation
        if (has("navigate") && (off || say("cancel", "end", "exit")) || say("नैविगेशन बंद", "नेविगेशन बंद", "nav band", "navigation band karo")) return Hit("ivi.stop")
        if (say("वर्क", "दफ्तर", "ऑफिस") && say("रूट", "ड्राइव", "चलो", "ले चलो", "रास्ता", "नेविगेट")) return Hit("ivi.work")
        if (say("cancel the route", "cancel route", "end the route", "stop the route", "end the trip guidance", "stop guidance", "stop directions", "navigation band")) return Hit("ivi.stop")
        Regex("^ (.+?) (?:tak|तक|ke liye|के लिए) (?:(?:actual|real|asli) )?(?:navigation|route|rasta|raasta|रास्ता|नेविगेशन|रूट)(?: (?:shuru|start|chalu|lagao|karo|chalao|शुरू|करो|लगाओ|कर दो|kar do))* $").find(light)?.let { return placeHit(it.groupValues[1]) }
        Regex(" route me (?:specifically )?to (.+?) $").find(light)?.let { return placeHit(it.groupValues[1]) }
        Regex(" (?:route|directions|way|rasta|raasta) to (.+?) $").find(light)?.let { return Hit("ivi.destination", slots = mapOf("place" to it.groupValues[1].removePrefix("the "))) }
        if (say("skip navigation", "skip the navigation", "no navigation", "don t need navigation")) return Hit("dialog.confirm_no")
        if (has("home") && !has("screen", "button", "page", "eta") && (t.size <= 2 || has("go", "take", "navigate", "drive", "chalo", "want", "route", "le", "rasta", "back")))
            return Hit("ivi.home")
        if (has("work") && !has("eta") && (has("go", "take", "navigate", "drive", "chalo", "late", "route", "le", "rasta") || say("to the office", "to office")))
            return Hit("ivi.work")
        if (has("food") || say("something to eat", "kuch khana", "place to eat", "where to eat")) return Hit("ivi.food")
        if (has("parking") && (has("find", "show", "need", "where", "nearby", "nearest") || t.size == 1)) return Hit("ivi.parking")
        if (has("charge") && (has("station", "point", "find", "nearest", "nearby", "need", "where", "show") || say("charge the car", "charging station")) &&
            !has("port", "flap", "plug", "limit", "level", "much", "kitna", "left", "status", "time", "current", "voltage", "power", "cost", "speed", "rate", "connector"))
            return Hit("ivi.charge")
        if ((say("petrol pump", "fuel station", "gas station", "petrol station", "पेट्रोल पंप")) || has("fuel", "petrol") && has("find", "nearest", "station", "pump")) return Hit("ivi.fuel")
        if (t == listOf("navigate") || t == listOf("on", "navigate") || say("start navigation", "navigation shuru")) return Hit("ivi.destination")

        // ---------------------------------------------------------------- media
        if (has("mute") || say("silence", "myoot", "awaaz band", "आवाज़ बंद", "sound off")) return Hit(if (say("unmute")) "media.unmute" else "media.mute")
        // "Gem volume" / "voice volume" is the assistant's own voice, not the music.
        if (has("gem", "voice", "speech", "assistant") && has("volume")) return null
        if (has("music", "song", "gaana", "gaane", "sound", "awaaz", "audio") && (up || down) && !has("fan", "temperature", "temp", "next", "previous"))
            return Hit(if (down) "media.volume_down" else "media.volume_up")
        if (say("audio level", "sound level", "music level", "आवाज़ का स्तर", "ऑडियो लेवल")) return Hit(if (num != null) "media.volume.set" else if (down) "media.volume_down" else "media.volume_up")
        if (has("volume") || say("turn it up", "turn it down", "too loud", "can't hear", "cannot hear", "cant hear", "louder", "make it louder", "quieter") && !has("fan")) {
            if (num != null && numUnit != "degree") return Hit("media.volume.set")
            if (down || say("turn it down", "too loud", "quieter")) return Hit("media.volume_down")
            if (up || say("turn it up", "can't hear", "cannot hear", "cant hear", "louder")) return Hit("media.volume_up")
        }
        if (say("go back one song", "one song back", "one track back", "ek song peeche", "ek gaana peeche", "ek track peeche", "ek song back", "ek gana peeche", "एक गीत पीछे", "एक सॉन्ग बैक", "एक गाना पीछे", "एक ट्रैक पीछे") && !say("restart")) return Hit("media.previous")
        if (say("one track forward", "one song forward", "track forward", "ek track aage", "ek song aage", "ek gaana aage", "एक गीत आगे", "एक ट्रैक आगे", "एक गाना आगे")) return Hit("media.next")
        if (say("continue audio", "audio continue", "audio jari rakho", "audio jaari rakho", "gaana jari rakho", "gaana jaari rakho", "resume audio", "continue music", "continue the music", "music continue", "music jari rakho", "ऑडियो जारी रखो", "गाना जारी रखो")) return Hit("media.resume")
        if (say("music hold", "audio hold", "hold the music", "hold music", "gaana hold", "music hold karo")) return Hit("media.pause")
        // "Next" and "previous" are about the music only when said as a short command or next to a music word: "my
        // grandmother is visiting next week" is not a skip.
        val mediaCtx = has("song", "songs", "track", "tracks", "gaana", "gaane", "gana", "music", "tune", "one", "play", "chalao", "bajao", "lagao", "please", "karo", "kar", "do", "gaana", "गाना", "गाने", "ट्रैक")
        val shortCmd = t.size <= 3
        if ((has("next", "agla", "agle") && (mediaCtx || shortCmd) || has("skip") && !has("lunch", "meal", "breakfast", "dinner", "class", "work", "office")) &&
            !has("meeting", "turn", "exit", "week", "month", "year", "time", "day", "weekend", "station", "stop", "left", "right", "signal", "light", "petrol", "pump", "charger") || say("change the song", "change the music", "change music", "don't like this song", "dont like this song", "not this song", "another song"))
            return Hit("media.next")
        if (has("previous", "pichla", "pichhla") && !has("window", "door", "seat", "glass", "wiper", "light", "defrost") && (mediaCtx || shortCmd) || say("go back a track", "last song again", "song again", "back a song", "previous track")) return Hit("media.previous")
        val musicOnly = t.filter { it !in setOf("music", "play", "some", "the", "a", "please", "something", "on", "resume", "start", "chalao", "bajao", "put", "listen", "want", "to", "little", "kuch", "can", "you", "it's", "too", "quiet", "here", "in") }
        if (has("music") && (off || has("pause")) || say("stop playing", "pause the music", "music rok", "gaana rok")) return Hit("media.pause")
        if (first == "pause" && t.size <= 2) return Hit("media.pause")
        if ((has("play", "resume", "bajao") || has("music") && on || say("listen to something", "put something on", "too quiet")) && musicOnly.isEmpty())
            return Hit(if (has("resume")) "media.resume" else "media.play")

        // ---------------------------------------------------------------- body
        if (has("child") && (has("lock", "safety") || say("rear doors")) || say("bacchon ke liye lock", "bachchon ke liye lock", "bachon ke liye lock", "बच्चों के लिए लॉक", "kids lock")) return Hit(if (off || has("unlock")) "body.child_lock.off" else "body.child_lock.on")
        if (say("release central lock", "release the central lock", "central lock hatao", "lock hatao", "ताला हटाओ", "केंद्रीय ताला हटाओ", "सेंट्रल लॉक हटाओ", "release the lock", "release lock")) return Hit("body.lock.unlock", zone = "all")
        if (has("unlock") || has("lock") && (say("khol", "kholo", "open the lock")) || say("let my friend in", "let him in", "let her in", "let them in"))
            return if (has("window")) null else Hit("body.lock.unlock", zone = "all")
        if ((has("lock") && !has("window", "screen", "child", "auto")) || say("secure the car", "lock up")) return Hit("body.lock.lock", zone = "all")
        if ((has("frunk") || has("front") && has("trunk")) && !say("cancel", "steam", "smoke", "smell", "leak", "coming from", "noise", "dhuan", "धुआँ", "भाप")) return Hit(if (off || has("down", "lower")) "body.frunk.close" else "body.frunk.open")
        if (say("cancel") && has("frunk", "trunk", "sunroof")) return null
        if (has("frunk", "bonnet", "hood") && say("steam", "smoke", "smell", "leak", "coming from", "noise", "dhuan", "धुआँ", "भाप")) return null
        if (has("trunk") || say("groceries in the back", "shopping in the back", "put groceries", "bags in the boot", "luggage in the boot", "bags in the back", "luggage in the back", "pop the trunk")) return Hit(if (off || has("down", "lower")) "body.trunk.close" else "body.trunk.open")
        if (has("door") && !has("lock", "unlock", "child", "charge", "window", "mirror", "pocket") && say("lift") && !off) return Hit("body.door.open")
        if (has("charge") && has("port", "flap", "lid", "door") || say("plug in the charger", "plug the charger", "plug in")) return Hit(if (off) "body.charge_flap.close" else "body.charge_flap.open")
        if (has("sunroof") || say("see the sky", "open the roof")) return Hit(if (off) "body.sunroof.close" else "body.sunroof.open")

        // ---------------------------------------------------------------- windows
        val glassIsWindow = has("glass") && say("शीशे", "शीशा", "शीशों", "शीशें") && !has("fog", "wipe", "dirty", "clean", "wash", "defrost", "wiper")
        // "rear right thoda sa kholo": a side and open/close with no other thing named is a window.
        if (!has("window", "door", "seat", "light", "indicator", "camera", "mirror", "trunk", "frunk", "sunroof", "fog", "defrost", "wiper") && has("rear", "front") && has("left", "right") && (on || off || has("down", "up") || say("kholo", "khol", "band", "खोल", "बंद")))
            return Hit(if (off || has("up") || say("band", "बंद")) "window.close" else if (has("thoda", "little", "bit", "crack")) "window.vent" else "window.open", zone = windowZone(T, light, raw) ?: "driver")
        if (has("air") && say("chehre", "chehra", "face", "चेहरे", "मुँह", "munh")) return Hit("hvac.mode.face")
        if (has("air") && say("pair", "pairon", "feet", "legs", "पैरों", "पैर")) return Hit("hvac.mode.feet")
        if (has("window", "glass") && say("pighla", "pighlao", "pighla do", "पिघला", "पिघलाओ", "पिघला दो", "melt")) return Hit(if (has("rear")) "hvac.rear_defrost.on" else "hvac.front_defrost.on")
        if (has("window") && say("too windy", "too much wind", "bahut hawa", "बहुत हवा", "too noisy", "too loud")) return Hit("window.close", zone = "all")
        if ((has("window") || glassIsWindow) && !has("defrost", "lock", "child") && !(has("rear") && has("fog", "defrost"))) {
            val open = on || has("down", "crack", "lower", "vent", "gap", "tiny", "slightly", "chhota") || say("roll down", "let some fresh air", "fresh air")
            val close = off || has("up", "raise") || say("roll up", "shut", "chadha", "chadhao", "chadha do", "चढ़ा", "चढ़ाओ", "चढ़ा दो")
            if (num != null && (numUnit == "percent" || has("percent")) && !close && !say("aur", "more", "और", "further")) return Hit("window.set", zone = windowZone(T, light, raw) ?: "driver")
            if (open != close) {
                val zone = windowZone(T, light, raw)
                val intent = if (close) "window.close" else if (has("crack", "little", "thoda", "bit", "gap", "tiny", "slightly", "chhota") && !has("all")) "window.vent" else "window.open"
                // No window named: closing means all of them; opening means the speaker's own (driver's) window.
                if (zone == null && !close && say("side window", "a window", "any window", "some window", "one window", "one of the windows", "koi side", "koi sheesha", "koi khidki", "koi window", "ek window", "ek khidki", "ek sheesha")) return Hit(intent, needsZone = true)
                return Hit(intent, zone = zone ?: if (close) "all" else "driver")
            }
        }

        // ---------------------------------------------------------------- lights & wipers
        if (say("flash both", "both indicators", "both blinkers", "dono indicator", "dono blinker", "दोनों संकेतक", "चमकती चेतावनी", "चेतावनी बत्तियाँ", "चेतावनी बत्ती")) return Hit(if (off) "light.hazard.off" else "light.hazard.on")
        if (has("hazard") || say("emergency light", "emergency lights", "broken down", "blink karo", "parking light blink"))
            return Hit(if (off) "light.hazard.off" else "light.hazard.on")
        if (has("highbeam") || say("high beam", "full beam", "brighter light", "brighter lights", "main beam")) return Hit(if (off) "light.high_beam.off" else "light.high_beam.on")
        if (has("fog") && has("light")) return Hit(if (has("rear")) (if (off) "light.rear_fog.off" else "light.rear_fog.on") else if (off) "light.front_fog.off" else "light.front_fog.on")
        if (has("fog") && has("outside") && !has("glass", "window")) return Hit("light.front_fog.on")
        val moodTalk = say("mood kharab", "mood kharaab", "bad mood", "mood off", "mood theek nahi", "mood thik nahi", "mood achha nahi", "mood acha nahi", "मूड खराब", "मूड ठीक नहीं")
        if (moodTalk) return null
        if (say("dome light", "reading light", "roof light", "map light", "courtesy light")) return null
        if (has("ambient") || say("interior light", "interior lighting", "cabin light", "cabin lighting") ) {
            if (n.color != null) return Hit("cabin.color.ambient.set")
            return Hit(if (off) "cabin.light.ambient.off" else "cabin.light.ambient.on")
        }
        if (say("relaxing", "relax mode", "calm") && !has("music", "song", "songs", "play", "playlist", "gaana", "gaane")) return Hit("cabin.theme.relax")
        if ((has("headlight") || say("आगे की बत्तियाँ", "आगे की बत्ती", "front lights")) && has("auto") || say("स्वचालित", "khud decide") && (has("headlight") || say("बत्तियाँ", "बत्ती"))) return Hit("light.auto_headlights.on")
        if ((has("headlight") || has("light") && !has("reading", "cabin", "door", "dash", "warning", "check", "brake", "yellow", "red", "parking")) && (on || off))
            return Hit(if (off) "light.headlights.off" else "light.headlights.on")
        if (say("getting dark", "can't see the road", "cant see the road", "too dark", "andhera")) return Hit("light.headlights.on")
        if (has("wiper") && say("paani", "pani", "water", "spray", "chhidko", "छिड़को", "पानी") && !has("rear")) return Hit("washer.front.spray")
        if (has("glass", "window") && has("wipe") && has("once", "single")) return Hit("wiper.front.single")
        if (has("wipe") && has("front") && !has("rear") && (off || has("auto", "slow", "high", "low", "fast", "tez")))
            return Hit(when { off -> "wiper.front.off"; has("auto") -> "wiper.front.auto"; has("high", "fast", "tez") -> "wiper.front.high"; has("slow", "low") -> "wiper.front.low"; else -> "wiper.front.on" })
        if (has("wiper") && !has("fluid")) return Hit(when {
            off -> "wiper.front.off"; has("auto") -> "wiper.front.auto"; up -> "wiper.front.high"; has("slow") -> "wiper.front.low"
            has("once", "single") -> "wiper.front.single"; else -> "wiper.front.on" })
        if (has("rain") && !has("window", "sunroof")) return Hit(if (say("stopped", "rain stop", "baarish ruk", "no more rain")) "wiper.front.off" else "wiper.front.auto")
        if (has("washer") || has("wash") && has("glass", "window") || has("glass", "window") && has("wipe", "dirty", "clean") && !has("fog") || say("spray washer"))
            return Hit("washer.front.spray")

        // ---------------------------------------------------------------- climate
        val defrost = has("defrost") || has("glass", "window") && has("fog") && !has("light") || say("can't see through", "cant see through", "fogged up", "foggy")
        if (defrost) {
            val rear = has("rear") || say("back window", "rear window")
            return Hit(if (rear) (if (off) "hvac.rear_defrost.off" else "hvac.rear_defrost.on") else if (off) "hvac.front_defrost.off" else "hvac.front_defrost.on")
        }
        if (has("recirculation") || has("outside") && has("air") && off || say("bad smell", "pollution", "dust outside", "fumes", "smoke outside", "inside air"))
            return Hit(if (off && has("recirculation")) "hvac.recirc.off" else "hvac.recirc.on")
        if (say("fresh air") && !has("window")) return Hit("hvac.recirc.off")
        val ac = has("ac") || say("air con", "air conditioning", "air conditioner") || " a c " in light
        if (has("climate") || ac && has("fan") || say("heating and cooling", "heat and cool")) {
            if (off) return Hit("hvac.climate.off")
            if (on && !ac && num == null) return Hit("hvac.climate.on")
        }
        // seats and steering before "cold"/"hot" words
        val seat = has("seat")
        val herSeat = say("her seat", "his seat", "wife", "husband", "passenger", "passey", "passe wali", "bagal wali", "bagal ki", "बगल वाली", "बगल की")
        // "seat heat is too much": the heat goes off, not on.
        if (seat && has("heat", "warm") && say("too much", "too hot", "bahut zyada", "zyada garam", "बहुत ज़्यादा", "too warm")) return Hit("seat.heat.off", zone = if (herSeat) "passenger" else "driver")
        if (seat && has("ventilation", "vent", "cool") && say("too much", "too cold", "bahut zyada", "zyada thanda")) return Hit("seat.vent.off", zone = if (herSeat) "passenger" else "driver")
        if (seat && (has("heat", "warm") || say("seat heater")) && !has("ventilation", "cool")) {
            val z = if (herSeat || has("passenger")) "passenger" else if (has("rear") && has("left")) "rear_left" else if (has("rear") && has("right")) "rear_right" else "driver"
            return when {
                off -> Hit("seat.heat.off", zone = z)
                num != null -> Hit("seat.heat.set", zone = z)
                has("max", "full", "high", "highest", "tez") || up -> Hit("seat.heat.set", zone = z, slots = mapOf("level" to "3"))
                else -> Hit("seat.heat.on", zone = z)
            }
        }
        if (say("my back is cold", "my bum is cold", "back is cold", "kamar thandi")) return Hit("seat.heat.on", zone = "driver")
        if (seat && (has("ventilation", "cool", "sweaty", "vent") || say("sweaty", "pasina"))) {
            val z = if (herSeat || has("passenger")) "passenger" else "driver"
            return if (off) Hit("seat.vent.off", zone = z) else if (num != null) Hit("seat.vent.set", zone = z) else Hit("seat.vent.on", zone = z)
        }
        if (seat && !has("belt", "massage", "memory", "fold", "unfold", "recline", "height", "lumbar", "headrest")) {
            val z = if (herSeat || has("passenger")) "passenger" else "driver"
            if (has("front", "forward", "forwards", "closer") && !has("passenger") || has("forward", "forwards")) return Hit("seat.forward", zone = z)
            if (has("rear", "backward", "backwards", "back")) return Hit("seat.back", zone = z)
        }
        if (say("reach the pedals", "reach the wheel", "too far from the")) return Hit("seat.forward", zone = "driver")
        if (say("more legroom", "more leg room", "legroom", "too close to the")) return Hit("seat.back", zone = "driver")
        if (has("steering") && (has("heat", "warm") || on || off) && !has("tilt", "reach", "position", "height")) return Hit(if (off) "steering.heat.off" else "steering.heat.on")
        if (say("hands are cold", "hands are freezing", "haath thande", "हाथ ठंडे")) return Hit("steering.heat.on")

        // AC on / off
        if (!has("seat") && say("restart cooling", "resume cooling", "start cooling", "cooling on", "cooling chalu", "cooling shuru", "शीतलन चालू")) return Hit("hvac.ac.on")
        if (ac && num == null && !off && say("thanda", "ठंडा", "ठंडी", "colder", "more cold", "cooler", "thandi")) return Hit("hvac.relative.cooler")
        if (ac && num == null && !off && say("garam", "गर्म", "गरम", "warmer", "warm")) return Hit("hvac.relative.warmer")
        if (ac && !has("temperature") && num == null && !has("fan")) {
            if (off || say("no ac", "without ac")) return Hit("hvac.ac.off")
            if (on || t.size <= 2) return Hit("hvac.ac.on")
        }
        // fan
        if (has("fan", "blower") || has("air") && (up || down || say("too much air", "more air", "less air"))  || say("blow harder")) {
            if (num != null) return Hit("hvac.fan.set", zone = "all")
            if (off && has("fan") && !up && !down) return Hit("hvac.fan.set", zone = "all", slots = mapOf("level" to "0"))
            if (down || say("too much air", "too loud", "too strong", "too noisy")) return Hit("hvac.relative.fan_down")
            if (up || say("blow harder", "more air")) return Hit("hvac.relative.fan_up")
        }
        // temperature
        if (num != null && num in 16.0..30.0 && t.all { it == "#num" || it in FILLER || it == "degree" }) return Hit("hvac.temp.set", zone = "all")
        if (num != null && num in 15.0..30.0 && t.all { it == "#num" || it in FILLER || it in setOf("set", "meri", "side", "my", "mera", "ok", "okay", "sets", "karna") })
            return Hit("hvac.temp.set", zone = if (has("meri", "my", "mera")) "driver" else "all")
        val tempWords = has("temperature", "temp", "degree") || numUnit == "degree" || ac || has("climate")
        if (num != null && (num < 15.0 || num > 30.0) && num in 1.0..150.0 && (has("temperature", "temp") || numUnit == "degree") && say("set", "make", "put", "keep", "change", "can you", "could you") && !has("volume", "fan", "seat", "window", "level", "percent", "minute", "minutes", "vent", "direction", "steering"))
            return Hit("hvac.temp.set", zone = if (has("passenger")) "passenger" else "all")
        if (num != null && num in 15.0..30.0 && (tempWords || say("make it", "set it", "keep it")) && !has("volume", "fan", "seat", "window", "level", "percent", "minute", "minutes", "vent", "direction")) {
            val z = if (has("passenger")) "passenger" else if (has("driver")) "driver" else "all"
            return Hit("hvac.temp.set", zone = z)
        }
        if (has("temperature", "temp") && down) return Hit("hvac.relative.cooler")
        if (has("temperature", "temp") && (up || has("warm", "heat"))) return Hit("hvac.relative.warmer")
        if (has("temperature", "temp") && (down || has("cool"))) return Hit("hvac.relative.cooler")
        // "Warmer" / "cooler" is a step from where it is now; "I'm cold" is a comfort request.
        if (say("cooler", "zara thanda", "jara thanda", "halka thanda", "a bit cooler", "less warm", "thoda thanda", "thoda aur thanda", "aur thanda", "थोड़ा ठंडा", "थोड़ा और ठंडा", "और ठंडा") && !has("seat"))
            return Hit("hvac.relative.cooler")
        if (say("warmer", "zara garam", "jara garam", "halka garam", "a bit warmer", "thoda garam", "thoda aur garam", "aur garam", "थोड़ा गरम", "थोड़ा और गरम", "और गरम") && !has("seat"))
            return Hit("hvac.relative.warmer")
        if (say("i'm cold", "im cold", "i am cold", "feeling cold", "feel cold", "freezing", "chilly", "it's cold", "its cold", "so cold", "too cold",
                "brr", "thand", "ठंड", "sardi", "सर्दी", "warm up the car", "warm the car", "heat up the car", "heat the car", "warm it up", "garam karo", "car warm"))
            return Hit("comfort.cold")
        if (has("heat") && up && !has("seat", "steering", "wheel")) return Hit("hvac.relative.warmer")
        if (say("stuffy", "humid", "muggy", "suffocating", "ghutan", "घुटन")) return Hit("hvac.mode.fresh")
        if (say("i'm hot", "im hot", "boiling", "roasting", "sauna", "like an oven", "an oven", "furnace", "like a furnace", "burning up", "baking", "sweltering", "melting", "i am hot", "feeling hot", "too hot", "too warm", "so hot", "sweating", "garmi", "गर्मी", "गरमी",
                "cool the car", "cool it down", "cool down", "car cool", "thanda karo", "ठंडी करो", "ठंडा करो"))
            return Hit("comfort.hot")
        return null
    }

    private fun windowZone(T: Set<String>, light: String, raw: String): String? {
        fun s(vararg p: String) = p.any { " $it " in light || " $it " in raw }
        return when {
            "all" in T || s("windows", "every window", "khidkiyan", "खिड़कियाँ", "खिड़कियां", "saari", "sari", "sare", "saare", "dono") -> if ("rear" in T) "rear" else "all"
            "driver" in T || "my" in T || s("meri", "mera", "मेरी") -> "driver"
            "passenger" in T && "rear" !in T -> "front_passenger"
            "rear" in T && "left" in T -> "rear_left"
            "rear" in T && "right" in T -> "rear_right"
            "rear" in T -> "rear"
            "front" in T && "left" in T -> "driver"
            "front" in T && "right" in T -> "front_passenger"
            else -> null
        }
    }
}
