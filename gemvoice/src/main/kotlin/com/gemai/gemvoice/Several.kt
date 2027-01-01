package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Text

/**
 * One sentence, several wishes: "it's getting dark, turn the headlights on and close the windows, but leave mine open".
 * Cuts it into plain commands that each stand alone. A verb said once serves all its things ("open my window and the sunroof"),
 * "it" becomes what it stands for, a reason is no command, and what is not to be touched is left alone. Nothing is dropped
 * silently: what isn't known for sure comes back as it was said.
 */
object Several {
    /** [does]: each command, and whether it is known for sure. */
    class Plan(val does: List<Pair<String, Boolean>>)
    private fun re(s: String) = Regex(Text.pattern(s), RegexOption.IGNORE_CASE)
    /** An end or a start of a word, also in Hindi letters. */
    private const val A = "(?<![\\p{L}\\p{M}\\p{N}])"; private const val Z = "(?![\\p{L}\\p{M}\\p{N}])"

    private val LEAD = re("^\\s*(?:(?:(?:hey|hi|ok|okay|हे|हाय|ओके)[ ,]+)?(?:gem|jem|जेम)[ ,]+|(?:hey|please|okay|ok|kindly|zara|jara|ज़रा|जरा|प्लीज़|प्लीज)[ ,]+|(?:can|could|would|will) you (?:please )?)+")
    private val NOT = "(?:don'?t|do not|never|not|mat|na|nahi|nahin|मत|ना|नहीं)"
    private val SEP = re("\\s*[,;।]\\s*(?:(?:and then|and also|and|but|so|then|also|aur phir|aur saath mein|aur|phir|lekin|magar|और फिर|और साथ में|और|फिर|लेकिन|मगर)$Z\\s*)?" +
        "|(?<!thoda|thodi|zara|थोडा|थोडी|जरा)\\s+(?:and then|and also|and|but|so(?= (?:shut|close|open|turn|switch|set|put|get|start|stop|heat|cool|lock|fold)$Z)|then|aur phir|aur saath mein|saath mein|saath hi|aur|phir(?! se$Z)|lekin|magar|और फिर|और साथ में|साथ में|साथ ही|और|फिर(?! से$Z)|लेकिन|मगर)\\s+" +
        "|(?<=karo|do|kholo|chalao|jalao|lagao|rakho|करो|दो|खोलो|चलाओ|जलाओ|लगाओ|रखो)\\s+(?:par|पर)\\s+(?=\\S)")
    private val FIX = re("[, ]+(?:no wait|wait no|no no|sorry|oh no|actually no|nahi nahi|nahin nahin|arre nahi|are nahi|नहीं नहीं|अरे नहीं|सॉरी)[, ]+(?=\\S+ \\S)")
    private val ON_CONDITION = re("$A(?<!tell me )(?<!check )(?<!see )(?<!know )(?:if|whenever|unless|agar|jab|अगर|जब)$Z|$A(?<!tell me )(?<!know )(?:when|while|until|till|once|before)$Z(?! (?:is|are|do|does|will|can|should)$Z)")
    private val TOLD = re("$A(?:said|says|told|asked|bola|boli|kaha|kehta|kehti|बोला|कहा|बोली|example|for instance|test)$Z")
    /** What follows is somebody's message, a note, a song's name: not ours to cut. */
    private val BODY = re("$A(?:message|text|msg|sms|whatsapp|note|remind|reminder|yaad dila\\w*|रिमाइंडर|likho|likh|bol do|bolo ki|bata do ki|keh do|मैसेज|नोट|याद दिला\\S*|लिखो|लिख|बोल दो|कह दो|बता दो कि|व्हाट्सऐप|व्हाट्सएप|search|सर्च)$Z")
    private val WHOSE_WORDS = re("$A(?:that|ki|saying|कि)$Z"); private val TO_DO = re("$A(?:message|text|tell|ask) \\S+ to$Z")
    private val LATER = re("$A(?:(?:in|after) )?(?:\\d+|an?|half an|a few|aadhe|ek|do|teen|paanch|das|pandrah|bees|one|two|three|five|ten|fifteen|twenty|आधे|एक|दो|तीन|पाँच|दस|पंद्रह|बीस) (?:seconds?|minutes?|mins?|hours?|ghante|ghanta|सेकंड|मिनट|घंटे|घंटा)(?: (?:ke baad|baad|mein|me|later|from now|के बाद|बाद|में))?$Z")
    private val NOW = re("$A(?:right now|now|abhi|अभी)$Z")

    private val STARTS = "open close shut turn switch set put start stop lock unlock fold unfold roll raise lower make heat cool warm defrost play call navigate take tell show wash spray pop slide run message remind note check find look charge recirculate increase decrease mute dim what's whats what how is keep leave bring drop".split(' ').toSet()
    private val NO_START = setOf("to", "and", "please", "you", "can", "don't", "not", "i", "never", "let", "me", "go", "the", "a", "my", "car", "windscreen", "for", "on", "child", "window", "cable", "walk")
    private val ENDS = ("karo karna kholo kholna chalao jalao lagao batao dikhao bajao badhao ghatao hatao rakho rakhna roko dhoondo bhejo sunao jagao chalo do dena karao band_ " +
        "करो करना खोलो खोलना चलाओ जलाओ लगाओ बताओ दिखाओ बजाओ बढ़ाओ घटाओ हटाओ रखो रखना रोको ढूँढो ढूंढो भेजो सुनाओ जगाओ चलो दो देना").split(' ').map { Text.fold(it) }.toSet()
    private val GIVES = ("kar khol chala laga jala bana bata de rakh dikha baja suna badha ghata hata mod dho rok le bula bhej khaal indicator signal " + "कर खोल चला लगा जला बना बता दे रख दिखा बजा सुना बढ़ा घटा हटा मोड़ धो रोक ले बुला भेज इंडिकेटर सिग्नल").split(' ').map { Text.fold(it) }.toSet()
    private fun words(t: String) = t.split(' ').filter { it.isNotBlank() }
    private fun plain(w: String) = Text.fold(w).trim(',', '.', '!', '?', '।').lowercase()
    private fun ends(w: List<String>, i: Int): Boolean { val x = plain(w[i]); if (x !in ENDS) return false; return if (x == "do" || x == Text.fold("दो")) i > 0 && plain(w[i - 1]) in GIVES else true }
    private val HINDI_NEXT = setOf("karo", "kar", "kardo", "karna", "ho", "hai", "hona", "laga", "lagao", "ki", "ka", "ke", "ko", "mode")
    private val DESCRIBES = setOf("is", "are", "too", "so", "very", "really", "was", "getting")
    private fun starts(w: List<String>, i: Int): Boolean { val x = plain(w[i]); if (i > 0 && (x == "warm" || x == "cool" || x == "open") && plain(w[i - 1]) in DESCRIBES) return false; if (plain(w.getOrElse(i + 1) { "" }) in HINDI_NEXT) return false; return x in STARTS && (i == 0 || plain(w[i - 1]) !in NO_START || x in setOf("open", "close", "turn", "switch", "set", "put", "lock", "unlock", "fold", "start", "stop") && plain(w[i - 1]) in setOf("on", "car", "windscreen", "window").let { s -> if ((x == "lock" || x == "unlock") && plain(w.getOrElse(i + 1) { "" }) !in setOf("the", "my", "all", "both", "it")) s - "window" else s }) && !(x == "is" && plain(w.getOrElse(i + 1) { "" }) !in setOf("the", "my", "it")) }
    private fun hasVerb(t: String) = words(t).let { w -> w.indices.any { ends(w, it) || starts(w, it) } }
    private val QUESTION = re("(?:hai|hain|है|हैं) (?:na|ना)$|$A(?:what|how|kitna|kitni|kitne|kya|kab|कितना|कितनी|कितने|क्या|कब)$Z")
    /** "Fog lights front and rear": both, one after the other. */
    private val BOTH_ENDS = re("^(.*?)\\b(fog (?:light|lamp)s?) front and (?:rear|back)\\b(.*)$")
    /** What follows these is a name, and a name may have an "and" in it. */
    private val NAMED = re("$A(?:play|call|phone|dial|ring|navigate|take me|directions|search|find|look for|message|text|tell|note|remind|write|bajao|sunao|lagao|dhoondo|le chalo|chalo|बजाओ|सुनाओ|लगाओ|ढूँढो|ढूंढो|ले चलो|चलो)$Z")
    /** "The difference between A and B", "the average of 20 and 26", "petrol aur diesel mein fark": the "and" belongs to the two things. */
    private val PAIR = re("$A(?:between|average of|mean of|compare|sum of|middle of) (?:\\S+ ){1,3}?and (?:the |my )?\\S+|$A\\S+ (?:aur|और) \\S+(?: (?:ki|ka|ke|की|का|के) \\S+)?(?: (?:ka|ke|ki|का|के|की|mein|me|में)){1,2} (?:kya )?(?:fark|farak|antar|beech|bich|average|ausat|फर्क|अंतर|बीच|औसत)$Z")
    internal fun asks(t: String) = QUESTION.containsMatchIn(Text.fold(t))
    private val AND = re("$A(?:and|then|aur|phir|और|फिर)$Z")
    private val ALONE = setOf("no", "stop", "wait", "okay", "ok", "nahi", "nahin", "ruko", "नहीं", "रुको").map { Text.fold(it) }.toSet()
    /** "Air on my face and my feet": one setting of the air, not two. */
    private val FACE = "(?:face|chehre?|cheh?ra|munh|muh|चेहरे|चेहरा|मुँह|मुंह|मुह)"; private val FEET = "(?:feet|foot|floor|pairo?n?|paon|पैर|पैरो|पैरों|पाँव|पांव)"
    private val FACE_AND_FEET = re("$A($FACE|$FEET)((?: (?:pe|par|ko|पर|पे|को))?) (and|aur|और) ((?:on |at |the |my |to )*)($FACE|$FEET)$Z")
    private val THIS = re("$A(?:it|them|that|this|their|those|ye|yeh|ise|isko|use|usko|ये|यह|इसे|इसको|उसे|उसको)$Z")
    private val VALUE = re("\\d|$A(?:on|off|low|medium|high|max|full|up|down|ऑन|ऑफ़|ऑफ|लो|मीडियम|हाई|फुल)$Z")

    /** The places where one command can end and the next begin without a word between them. */
    private val NOT_BEFORE = setOf("automatic", "auto", "adaptive", "smart", "the", "my", "music", "media", "call", "voice", "navigation")
    /** "… high beam on", "… volume 40": a command that starts with its thing. */
    private fun named(w: List<String>, i: Int): Boolean = plain(w[i - 1]) !in NOT_BEFORE && plain(w[i]).let { x -> x == "headlights" || x == "volume" || x == "high" && plain(w[i + 1]) == "beam" || (x == "left" || x == "right") && plain(w[i + 1]) == "indicator" }
    private fun cuts(w: List<String>): List<Int> = (2..w.size - 2).filter { i -> named(w, i) || ends(w, i - 1) && !ends(w, i) || starts(w, i) || plain(w[i - 1]).let { it == "on" || it == "off" || it == "low" || it == "high" || it == "medium" || it == "percent" || it == "degrees" || it.toIntOrNull() != null } && !ends(w, i) && !(plain(w[i]) in setOf("percent", "degrees", "degree", "pe", "par", "minutes", "minute", "level", "on", "off", "beam", Text.fold("परसेंट"), Text.fold("प्रतिशत"), Text.fold("डिग्री"), Text.fold("पर"), Text.fold("पे"), Text.fold("मिनट"))) }

    /** The plain commands in [text], or null: one wish only, or nothing that could be cut. [knows]: whether a piece is a command of its own. */
    fun plan(text: String, rhd: Boolean, knows: (String) -> Boolean): Plan? {
        // Hindi is compared without its dots; English names keep their capitals.
        val t = LEAD.replace((if (Text.hasDevanagari(text)) Text.fold(text) else text).trim(), "").let { BOTH_ENDS.replace(it) { m -> "${m.groupValues[1]}front ${m.groupValues[2]} and rear ${m.groupValues[2]}${m.groupValues[3]}" } }.trim().trimEnd('.', '!', '।', ' '); val n = words(t).size
        if (n < 4 || n > 40 || '"' in t) return null
        if (ON_CONDITION.containsMatchIn(Text.fold(t)) || TOLD.containsMatchIn(Text.fold(t))) return null
        FIX.find(t)?.let { m ->
            // "Open my window, sorry, the boot": the last thing before it is taken back.
            val l = Cutter(knows).cut(t.substring(0, m.range.first)) ?: return null; val r = Cutter(knows).cut(t.substring(m.range.last + 1)) ?: return null
            if ((l.does + r.does).any { !it.second } || l.does.isEmpty() || r.does.isEmpty()) return null
            return Plan(l.does.dropLast(1) + r.does)
        }
        val c = Cutter(knows); val p = c.cut(t) ?: return null
        // "My wife's seat is cold, heat it": the one without the other means nothing.
        if (p.does.isEmpty() || c.early && p.does.size == 1 && words(p.does[0].first).size < 3) return null
        if (p.does.any { !it.second && words(it.first).size < 5 && THIS.containsMatchIn(Text.fold(it.first)) }) return null
        // "Play rock and roll": no command by itself, so it belongs to what came before.
        if (p.does.any { !it.second && words(it.first).size < 2 && plain(it.first) !in ALONE }) return null
        // Something unknown after a clear command is said back; before one it is the reason ("accident ahead, …").
        val clear = p.does[0].let { it.second && hasVerb(it.first) && !NAMED.containsMatchIn(Text.fold(it.first)) }
        val sure = p.does.count { it.second }; if (!p.does[0].second && sure < 2 && !AND.containsMatchIn(Text.fold(t))) return null
        if (sure == 0 || p.does.any { !it.second && !hasVerb(it.first) && !'?'.let { q -> q in it.first } && !QUESTION.containsMatchIn(Text.fold(it.first)) } && sure < 2 && !clear) return null
        if (p.does.size == 1 && !c.changed || p.does.size == 1 && p.does[0].first == t) return null
        return p
    }

    private class Cutter(private val knows: (String) -> Boolean) {
        /** Something was left out on purpose or said another way: then even one command is worth the trouble. */
        var changed = false
        private val does = ArrayList<String>(); private val doubt = HashSet<Int>(); private var why: String? = null; private var sharing = false
        private fun add(c: String) { does += c }
        private fun doubt(c: String) { doubt += does.size; does += c }

        fun cut(t: String): Plan? {
            val p = pieces(listOf(FACE_AND_FEET, PAIR).fold(t) { s, x -> x.replace(s) { m -> m.value.replace(' ', '\u0001') } }); var i = 0
            while (i < p.size) {
                // "Driver 21 aur passenger 25", "my window and the passenger's": one wish over several pieces.
                val joined = (minOf(p.size, i + 4) downTo i + 2).firstOrNull { j -> val l = p.subList(i, j); val whole = Exact.whole(l.joinToString(" and "), true) ?: return@firstOrNull false
                    l.any { Exact.whole(it, true) == null && !knows(it) } && p.subList(i + 1, j).none(::sideOnly) }
                if (joined != null) { add(p.subList(i, joined).joinToString(" and ")); i = joined; continue }
                if (PLAYER.matches(Text.fold(p[i])) && i + 1 < p.size) { val both = p[i] + (if (Text.hasDevanagari(p[i])) " और " else " and ") + p[i + 1]; if (i == 0 && p.size == 2) return null; add(both); i += 2; continue }
                // "Open all windows for 5 minutes and then close them".
                FOR.find(p[i])?.let { m -> if (i + 1 < p.size && OFF_IT.matches(Text.fold(p[i + 1]))) { one(p[i].substring(0, m.range.first), emptyList()); undone(p[i + 1])?.let { add("$it in ${m.groupValues[1]}"); changed = true; i += 2 } } }
                if (i >= p.size) break
                if (sharing && THEM.matches(Text.fold(p[i]))) { i++; continue }
                one(p[i], p.drop(i + 1)); i++
            }
            // "I'm cold" alone is a wish; before "turn my seat heating on" it is only why.
            return Plan(does.mapIndexed { k, c -> c to (k !in doubt) })
        }

        /** Cut at commas and "and"; the words of a message stay together, unless plain commands follow it. */
        private fun pieces(t: String): List<String> {
            val out = ArrayList<String>(); var rest = t
            while (rest.isNotBlank()) {
                // "Wiper aur tez karo": more, not and.
                val m = SEP.findAll(rest).firstOrNull { x -> !(AUR.matches(x.value.trim()) && !hasVerb(rest.substring(0, x.range.first)) && rest.substring(x.range.last + 1).let { r -> MORE.containsMatchIn(r) || words(r).all { w -> plain(w) in ENDS || plain(w) in GIVES } }) } ?: run { out += rest.trim(); rest = ""; null } ?: break
                val head = rest.substring(0, m.range.first).trim(); val tail = rest.substring(m.range.last + 1).trim()
                if (head.isBlank()) { rest = tail; continue }
                if (BODY.containsMatchIn(Text.fold(head)) && (TO_DO.containsMatchIn(Text.fold(head)) || SEP.split(tail).any { Exact.whole(it, true) == null && Said.one(it) == null && !(hasVerb(it) && knows(it)) })) { out += rest.trim(); break }
                out += head; rest = tail
            }
            return out.map { it.replace('\u0001', ' ').trim(' ', ',', '.') }.filter { it.isNotBlank() }
        }

        private val FOR = re(" for (\\S+ (?:seconds?|minutes?|mins?|hours?))$"); private val THEM = re("^(?:then )?(turn|switch) (?:them|it)(?: all| both)? (on|off)$")
        private val AUR = re("aur|और"); private val MORE = re("^(?:chaleg[ai]|chal sakt[ai]|चलेग[ाी]|चल सकत[ाी]|tez|zyada|jyada|thand[aie]|garam|dheem[aie]|kam|upar|neeche|badha|bright|loud|तेज|ज्यादा|ठंड[ाीे]|गर्म|धीम[ाीे]|कम|ऊपर|नीचे|बढा)$Z")
        /** "Open YouTube and play …": one wish. */
        private val PLAYER = re("^(?:open|start|launch|turn on|put on|go to) (?:the )?(?:youtube|spotify|music|gaana)(?: app)?$|^(?:youtube|spotify|यूट्यूब|स्पॉटिफाई) (?:app )?(?:kholo|khol do|chalu karo|chalao|on karo|open karo|खोलो|खोल दो|चालू करो|चलाओ|ऑन करो)$")
        private fun one(p0: String, next: List<String>) {
            var p = LEAD.replace(NOW.replace(p0, " ").replace(Regex("\\s+"), " ").trim(), ""); if (p.isBlank()) return
            if (sharing && !knows(p)) AMONG.replace(p, " ").let { if (it != p && knows(it.trim())) p = it.trim() } else if (sharing) p = AMONG.replace(p, " ").trim()
            LOCK_IT.find(p)?.let { add(it.groupValues[1] + " the car"); return }
            if (BODY.containsMatchIn(Text.fold(p))) { if (knows(p)) add(p) else doubt(p); return }
            if (TAKE_BACK.matches(Text.fold(p)) && does.isNotEmpty()) { does.removeAt(does.size - 1); doubt.remove(does.size); changed = true; return }
            if (SAME_WAY.matches(Text.fold(p)) && does.lastOrNull()?.let { WAY.containsMatchIn(Text.fold(it)) } == true) return
            if (LATER.containsMatchIn(Text.fold(p))) { val rest = LATER.replace(p, " ").replace(Regex("\\s+"), " ").trim()
                undone(rest)?.let { changed = true; add("$it in ${LATER.find(p)!!.value.let(::minutes)}"); return }
                if (knows(rest)) add(p) else spread(p) ?: doubt(p)
                return }
            except(p)?.let { changed = true; if ('\n' in it) { does += it.split('\n'); return }; p = it }
            kept(p)?.let { k -> changed = true; if (does.isEmpty() && k.isEmpty()) early = true; if (k.isEmpty()) notVerb = FRONT.find(NOT_LEAD.replace(p, ""))?.groupValues?.get(1); if (k.isNotEmpty()) { does.removeAt(does.size - 1); does += k.split('\n') }; return }
            if (reason(p) && !hasVerb(p) && words(p).let { w -> (2..w.size - 2).none { named(w, it) } } && !GOING.containsMatchIn(Text.fold(p))) { if (why == null) why = p; return }
            carry(p)?.let { changed = true; add(it); return }
            STATE.find(p)?.let { m -> val c = (if (m.groupValues[2] == "open") "open " else "close ") + m.groupValues[1]; if (!hasVerb(p.substringBeforeLast(' ')) && knows(c)) { add(c); return } }
            it(p)?.let { changed = true; add(it); return }
            also(p)?.let { changed = true; add(it); return }
            if (!hasVerb(p) && !(GETS.matches(Text.fold(p)) && knows(p)) && !VALUE.containsMatchIn(Text.fold(p)) && !ASKS.containsMatchIn(Text.fold(p))) { shared(p, next)?.let { changed = true; sharing = true; add(it); return } }
            if (Exact.whole(p, true) != null) { add(p); return }
            ALSO_IN.replace(p, " ").trim().let { if (it != p && (Exact.whole(it, true) != null || knows(it))) { add(it); return } }
            peel(p)?.let { one(it, next); return }
            spread(p)?.let { l -> l.forEach { one(it, next) }; return }
            if (knows(p)) { add(p); return }
            if (reason(p)) return
            if (!ASKS.containsMatchIn(Text.fold(p))) shared(p, next)?.let { changed = true; sharing = true; add(it); return }
            doubt(p)
        }

        // ---- one verb for several things
        private val FRONT = re("^((?:turn|switch) (?:on|off)|open up|open|close|shut|roll (?:down|up)|kill|heat|warm(?: up)?|cool|fold(?: in)?|unlock|lock|start|stop|pop|defrost)$Z")
        private val BACK = re("(?:^|\\s)((?:(?:chalu|chaalu|on|off|band|bandh|garam|thandi|thanda|neeche|upar|lock|unlock|fold|चालू|ऑन|ऑफ़|ऑफ|बंद|गर्म|ठंडी|ठंडा|नीचे|ऊपर|लॉक|अनलॉक|फोल्ड) )?(?:karo|kar do|kar dena|karna|kholo|khol do|kholna|chalao|chala do|jalao|jala do|lagao|laga do|करो|कर दो|कर देना|करना|खोलो|खोल दो|खोलना|चलाओ|चला दो|जलाओ|जला दो|लगाओ|लगा दो))$")
        private val GETS = re("get (?:the |my )?.+ (?:going|running|started|on|off|up|down)")
        private val TOGETHER = re("\\s*$A(?:dono|teeno|sab|sabhi|दोनों|तीनों|सब|सभी|both|all of them)$Z\\s*$")
        private val AMONG = re("\\s+$A(?:dono|teeno|sab|दोनों|तीनों|सब)$Z\\s+"); private val LOCK_IT = re("^(lock|unlock) it$")
        private fun shared(p: String, next: List<String>): String? {
            val thing = ONLY.replace(TOGETHER.replace(p, ""), "").trim(); if (thing.isBlank() || words(thing).size > 6) return null
            val after = next.firstNotNullOfOrNull { BACK.find(it)?.groupValues?.get(1) } ?: does.lastOrNull()?.let { BACK.find(it)?.groupValues?.get(1) }
            val before = does.lastOrNull()?.let { FRONT.find(it)?.groupValues?.get(1) } ?: notVerb
            val them = next.firstNotNullOfOrNull { THEM.find(it) }?.let { "turn ${it.groupValues[2]} $thing" }
            return listOfNotNull(them, before?.let { "$it $thing" }, after?.let { "$thing $it" }).firstOrNull { Exact.whole(it, true) != null || knows(it) }
        }

        /** "Nobody takes the cable out, lock it": something not wanted came first. */
        var early = false; private set
        private var notVerb: String? = null
        private val ONLY = re("^(?:just|only|sirf|bas|keval|सिर्फ|बस|केवल) "); private val NOT_LEAD = re("^(?:please )?(?:don'?t|do not|never) ")
        private val TAKE_BACK = re("(?:(?:nahi|nahin|no|नहीं) )?(?:rehne do|rahne do|leave it|never ?mind|forget it|cancel that|रहने दो)"); private val STATE = re("^(?:the )?(.+) (open|closed|shut)$")
        private val WAY = re("$A(?:jaana|jana|navigate|take me|le chalo|airport|जाना|ले चलो|एयरपोर्ट)$Z"); private val SAME_WAY = re("(?:(?:uska|wahan ka|the) )?(?:raasta|rasta|route|directions|navigation|रास्ता|नेविगेशन) (?:lagao|laga do|dikhao|dikha do|batao|on karo|लगाओ|लगा दो|दिखाओ|दिखा दो|बताओ)")
        /** "Pune jaana hai", "I want …": a wish, though it ends like a reason. */
        private val GOING = re("$A(?:jaana|jana|sunna|chalna|जाना|सुनना|चलना) (?:hai|hain|है|हैं)$|$A(?:chahiye|चाहिए)(?: hai| है)?$")
        private fun minutes(t: String) = t.replace(re("^(?:in|after) | (?:ke baad|baad|mein|me|later|from now|के बाद|बाद|में)$"), "").trim()

        // ---- "and the passenger's all the way", "hers to 25": the thing was named before
        private val HERS = re("$A(?:hers|her side|her|his|his side|unki|unka|uski|उनकी|उनका|उसकी)$Z"); private val MINE = re("$A(?:mine)$Z")
        private val THINGS = setOf("window", "seat", "door", "temp", "ac", "fan", "climate", "mirror", "roof", "boot", "mood", "light", "screen", "glass", "air", "dash", "cabin", "wswitch", "wlock", "deg", "lock", "unlock", "defog", "steam", "fog", "wiper", "belt")
        private fun meant(p: String): Set<String> = Words.read(HERS.replace(p.replace("'s", ""), " passenger "), loose = true)?.map { it.c }?.toSet().orEmpty()
        private fun sideOnly(p: String): Boolean = meant(p).let { w -> w.any { it == "pass" || it == "driver" || it == "me" || it == "rear" } && w.none { it in THINGS } && w.none { it.startsWith("?") && it.drop(1) !in LITTLE } }
        private val LITTLE = setOf("level", "ko", "dena", "par", "one", "ones", "way", "again", "wali", "wala", "wale", "वाली", "वाला", "वाले", "crack")
        private fun carry(p: String): String? {
            val a = does.lastOrNull()?.let { Exact.whole(it, true) }?.lastOrNull() ?: return null; if (!sideOnly(p) || Exact.whole(p, true) != null) return null
            val w = meant(p); val n = Words.read(HERS.replace(re("$A(?:one|ones)$Z").replace(p, " "), " passenger "), loose = true)?.firstOrNull { it.c == "n" }?.n?.let { if (it % 1f == 0f) "${it.toInt()}" else "$it" }
            val side = if ("pass" in w) "passenger" else if ("rear" in w) "rear" else "my"; val the = if (side == "my") "my" else "the $side"; val s = if (side == "rear") "s" else ""
            return when {
                a.intent.startsWith("window.") -> when { n != null -> "set $the window$s to $n percent"; "half" in w -> "open $the window$s halfway"; "little" in w || "?crack" in w -> "open $the window$s a little"; "off" in w || "close" in w || "up" in w && "max" !in w -> "close $the window$s"; "open" in w || "max" in w || "down" in w -> "open $the window$s"
                    else -> (if (a.intent == "window.close" || a.intent == "window.raise") "close " else "open ") + "$the window$s" }
                a.intent.startsWith("seat.heat") || a.intent.startsWith("seat.vent") -> { val cool = if ("cold" in w || "vent" in w) true else if ("hot" in w || "heat" in w) false else a.intent.startsWith("seat.vent"); val k = if (cool) "ventilation" else "heating"
                    if ("off" in w) "turn off $the seat $k" else if (n != null) "set $the seat $k to level $n" else "turn on $the seat $k" }
                "fog" in a.intent && side == "rear" -> "turn ${if (a.intent.endsWith("off")) "off" else "on"} the rear fog light"
                a.intent.startsWith("hvac.relative.") && ("hot" in w) != ("cold" in w) -> "make ${if (side == "my") "my" else "the passenger"} side ${if ("hot" in w) "warmer" else "cooler"}"
                a.intent == "hvac.temp.set" && n != null -> "set the ${if (side == "my") "driver" else side} side to $n degrees"
                else -> null }
        }

        // ---- "and turn it off after 10 minutes", "15 minute baad band kar dena": what was just switched on
        private val OFF_IT = re("(?:then |and |again )?(?:(?:turn|switch) (?:it|them)(?: back)? off(?: again)?|off(?: again)?|(close|shut) (?:it|them)(?: again)?|(?:(?:use|ise|usko|isko|उसे|इसे|उसको|इसको) )?(?:wapas )?(?:band|bandh|off|बंद|ऑफ) (?:kar do|kar dena|karo|karna|कर दो|कर देना|करो|करना))")
        private fun undone(rest: String): String? {
            val m = OFF_IT.matchEntire(Text.fold(rest)) ?: return null; val b = does.lastOrNull() ?: return null; val a = Exact.whole(b, true)?.firstOrNull()
            return when { a != null && a.intent.startsWith("window.") -> "close " + when (a.zone) { "driver" -> "my window"; "front_passenger" -> "the passenger window"; "rear" -> "the rear windows"; "front" -> "the front windows"; else -> "all the windows" }
                a != null && a.intent.startsWith("hvac.ac") -> "turn off the AC"
                m.groupValues[1].isNotBlank() -> "close " + b.replace(FRONT, "").replace(re("^ ?the "), "").trim().let { "the $it" }.takeIf { knows("close $it") }.let { it ?: return null }
                else -> { val thing = BACK.replace(Text.fold(b), "").replace(re("^(?:turn|switch|put) (?:on )?(?:the )?| on$"), "").trim(); "turn off the $thing".takeIf { knows(it) } ?: "$thing band karo".takeIf { knows(it) } } }
        }

        // ---- "it", and "the other one too"
        private val IT = re("^(?:(?:set|make|keep|put|turn|change|leave) (?:it|them)(?: colou?r)?|(?:use|usko|ise|isko|uska|uski|iska|iski|उसे|उसको|इसे|इसको|उसका|उसकी|इसका|इसकी)(?: (?:colou?r|rang|रंग|कलर))?)$Z\\s*(?:to|at|on)?\\s*(.+)$")
        private fun it(p: String): String? {
            val said = IT.find(p)?.groupValues?.get(1); val before = does.lastOrNull() ?: why ?: return null
            val v = ALSO.replace(said ?: p, "").trim(); val c = Words.read(v)?.map { it.c }?.filter { it != "on" }?.takeIf { it.isNotEmpty() } ?: return null
            if (c.all { it in LESS || it in GREATER || it == "little" } && c.any { it != "little" } && (said != null || p != v || "little" in c)) {
                val less = c.any { it in LESS }; val now = Words.read(before, loose = true)?.map { it.c }?.toSet().orEmpty()
                return when { "mood" in now -> if (less) "dim the mood light" else "make the mood light brighter"; VOLUME.containsMatchIn(Text.fold(before)) -> if (less) "turn down the volume" else "turn up the volume"; "fan" in now -> if (less) "decrease the fan speed" else "increase the fan speed"
                    "screen" in now -> if (less) "dim the screen" else "make the screen brighter"; else -> null } }
            if (c.any { it !in LEVELS && !it.startsWith("c:") }) return null
            if (said == null && (c.none { it == "n" || it in LEVELS } || "deg" in c)) return null
            val was = Words.read(before, loose = true)?.map { it.c }?.toSet().orEmpty(); val number = Words.read(v)?.firstOrNull { it.c == "n" }?.n
            val colour = c.any { it.startsWith("c:") }
            val what = when { colour -> if ("mood" in was || "light" in was) "mood light" else return null
                "seat" in was && ("heat" in was || "hot" in was) -> (if ("pass" in was) "passenger" else "my") + " seat heating"; "seat" in was && ("vent" in was || "cold" in was) -> (if ("pass" in was) "passenger" else "my") + " seat ventilation"
                "screen" in was && number != null -> return "set the screen brightness to ${number.toInt()} percent"; "fan" in was -> "fan"; "ac" in was -> "AC"; "temp" in was || "climate" in was -> "temperature"
                VOLUME.containsMatchIn(Text.fold(before)) -> "volume"; "window" in was && "pct" in c -> before.let { w -> if ("pass" in was) "passenger window" else "my window" }
                else -> return null }
            if ("deg" in c && what != "AC" && what != "temperature") return null
            if (said == null && what == "AC" && number != null && number < 10f) return null
            return "$what ${v.trim()}".takeIf { knows(it) }
        }
        private val ALSO_IN = re("(?:\\s|^)(?:bhi|too|as well|also|भी)(?=\\s|$)")
        private val LESS = setOf("low", "down", "dim"); private val GREATER = setOf("up", "bright", "high", "fast"); private val ALSO = re("\\s*$A(?:bhi|too|as well|भी)$Z")
        private val LEVELS = setOf("n", "deg", "pct", "low", "med", "high", "fast", "max", "min", "half")
        private val VOLUME = re("$A(?:volume|awaa?z|वॉल्यूम|आवाज़|आवाज)$Z")
        private val TOO = re("^(?:do the same (?:for|with) (.+)|(.+?) (?:one |wal[aie] |वाल[ाीे] )?(?:too|as well|also|bhi|भी)(?: (?:karo|kar do|kholo|khol do|करो|कर दो|खोलो|खोल दो))?)$")
        private fun also(p: String): String? {
            val who = TOO.find(p)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() } ?: return null
            val a = does.lastOrNull()?.let { Exact.whole(it, true) }?.singleOrNull() ?: return null; val w = Words.read(who, loose = true)?.map { it.c }?.toSet() ?: return null
            val side = if ("pass" in w) "passenger" else if ("driver" in w || "me" in w) "driver" else if ("rear" in w) "rear" + (if ("left" in w) " left" else if ("right" in w) " right" else "") else return null
            val many = if (side == "rear") "s" else ""
            return when { a.intent == "window.open" -> "open the $side window$many"; a.intent == "window.close" -> "close the $side window$many"; a.intent == "body.door.open" -> "open the $side door$many"; a.intent == "body.door.close" -> "close the $side door$many"
                a.intent.startsWith("seat.heat.") -> if (a.intent.endsWith("off")) "turn off the $side seat heating" else "turn on the $side seat heating"; a.intent.startsWith("seat.vent.") -> if (a.intent.endsWith("off")) "turn off the $side seat ventilation" else "turn on the $side seat ventilation"; else -> null }
        }

        // ---- what is to stay as it is
        private val INSIDE_AIR = re("$A(?:andar|अंदर) (?:ki|wali|की|वाली) (?:hawa|हवा)$Z")
        private val NEVER = re("$A$NOT$Z"); private val STAYS = re("^leave$Z|$A(?:leave|keep) .*$A(?:alone|closed|shut|open|running|on|off|as it is|as is|untouched)$|$A(?:rehne|rahne|chalne|chalte|रहने|चलने) (?:do|dena|दो|देना)$|$A(?:chalu|on|band|चालू|ऑन|बंद) (?:rakho|rakhna|रखो|रखना)$")
        /** Null: a wish like any other; "": nothing to do; otherwise what the command before it becomes ("close all the windows except mine"). */
        private fun kept(p: String): String? {
            val no = NEVER.containsMatchIn(Text.fold(p)); if (!no && !STAYS.containsMatchIn(Text.fold(p))) return null
            val w = Words.read(p, loose = true)?.map { it.c }?.toSet().orEmpty(); val before = does.lastOrNull()
            val a = before?.let { Exact.whole(it, true) }?.singleOrNull()
            if (a != null && (a.intent == "window.open" || a.intent == "window.close") && a.zone == "all" && w.any { it == "me" || it == "driver" || it == "pass" } && w.none { it == "seat" || it == "door" || it == "roof" })
                return (if (a.intent == "window.open") "open" else "close") + " all the windows except " + if ("pass" in w) "the passenger window" else "mine"
            if (a != null && (a.intent == "window.open" || a.intent == "window.close") && a.zone == "all" && "rear" in w && w.none { it == "seat" || it == "door" || it == "roof" || it == "defog" })
                return (if (a.intent == "window.open") "open" else "close").let { v -> "$v the front windows" + if ("left" in w) "\n$v the rear right window" else if ("right" in w) "\n$v the rear left window" else "" }
            // "Keep the climate running" and "no AC" are wishes; "don't touch the fan" is none.
            if (!no && (Said.one(p) != null || INSIDE_AIR.containsMatchIn(Text.fold(p)))) return null
            return if (before != null || no) "" else null
        }
        private val EXCEPT = re("^(.+?) (?:chhodkar|chhod kar|chhod ke|chhodke|ke alawa|ke siwa|छोड़कर|छोड़ कर|छोड़ के|के अलावा|के सिवा) (.+)$"); private val BUT = re("^(.+?) (?:except|apart from|other than)(?: for)? (.+)$")
        /** "Sunroof chhodkar saari windows kholo": another thing than the windows is left out, so only the rest counts. */
        private fun except(p: String): String? { if (Exact.whole(p, true) != null) return null
            EXCEPT.find(p)?.let { m -> return m.groupValues[2].takeIf { knows(it) } }; BUT.find(p)?.let { m -> return others(m.groupValues[1], m.groupValues[2]) ?: m.groupValues[1].takeIf { knows(it) } }; return null }
        /** "Every window 25 percent except mine": the other three, one by one. */
        private fun others(all: String, left: String): String? {
            val a = Exact.whole(all, true)?.singleOrNull() ?: return null; if (!a.intent.startsWith("window.") || a.zone != null && a.zone != "all") return null
            val w = Words.read(left, loose = true)?.map { it.c }?.toSet().orEmpty(); val n = a.quantities.firstOrNull()?.value?.toInt()
            val out = when { "pass" in w -> listOf(1); "me" in w || "driver" in w -> listOf(0); "rear" in w -> if ("left" in w) listOf(2) else if ("right" in w) listOf(3) else listOf(2, 3); else -> return null }
            return listOf("my window", "the passenger window", "the rear left window", "the rear right window").filterIndexed { i, _ -> i !in out }.joinToString("\n") { if (n != null) "set $it to $n percent" else if (a.intent == "window.close") "close $it" else "open $it" }
        }

        // ---- reasons
        private val BECAUSE = re("^(?:\\S+ ){1,5}(?:is|are) (?:(?:too|so|very|really|getting|a bit|quite) )?(?:cold|hot|warm|cool|dark|bright|foggy|misty|dirty|wet|loud|stuffy|tired|sleepy)$Z|^i(?:'ll| will| want to| need to| have to) (?:control|do|manage|handle|look|sleep|rest|work|see)$Z|^(?:it'?s|it is|it just|it has|it started|there'?s|there is|there are|i'?m|i am|we'?re|we are|we'?ve|we have|i'?ve|i have|the kids|my \\w+ (?:is|are)|because|since|kyu?nki|क्योंकि|(?:the|this|that|my|his|her) (?:\\S+ ){1,4}(?:is|are|has|was|hurts?)|(?:i|we) can'?t)$Z|(?:t[aie]|ता|ती|ते) (?:ho|हो)$|$A\\S+(?:enge|ega|egi|unga|ungi|एंगे|एगा|एगी|ेंगे|ेगा|ेगी|ूंगा|ूंगी)$|$A(?:hai|hain|hoon|hun|gaye|gaya|gayi|है|हैं|हूँ|हूं|गए|गया|गई)$")
        private val ASKS = re("$A(?:what|how|who|where|why|which|kya|kitna|kitni|kitne|kaun|kahan|kab|kaisa|kaisi|क्या|कितना|कितनी|कितने|कौन|कहाँ|कब|कैसा|कैसी)$Z")
        private fun reason(p: String) = BECAUSE.containsMatchIn(Text.fold(p)) && !ASKS.containsMatchIn(Text.fold(p)) && words(p).size in 2..9
        private val SAYS = re("(?<=\\s)(?:hai|hain|hoon|hun|gaye|gaya|gayi|है|हैं|हूँ|हूं|गए|गया|गई)(?=\\s+\\S+\\s+\\S)")
        /** "It's raining close the windows": the command without its reason. */
        private fun peel(p: String): String? {
            for (m in SAYS.findAll(p)) { val a = p.substring(0, m.range.last + 1).trim(); if (reason(a) && !hasVerb(a)) return p.substring(m.range.last + 1).trim() }
            if (!BECAUSE.containsMatchIn(p) || SAYS.containsMatchIn(p)) return null
            val w = words(p); val i = (2..w.size - 2).firstOrNull { starts(w, it) || named(w, it) } ?: (2..w.size - 2).firstOrNull { w.drop(it).joinToString(" ").let { c -> Exact.whole(c, true) != null || VALUE.containsMatchIn(c) && knows(c) } } ?: return null
            return w.drop(i).joinToString(" ").takeIf { reason(w.take(i).joinToString(" ")) }
        }

        /** Commands one after the other without a word between them, each of them known; null: it isn't that. */
        private fun spread(p: String): List<String>? {
            val w = words(p); if (w.size < 4 || w.size > 30) return null; val at = (listOf(0) + cuts(w) + w.size).distinct(); if (at.size < 3) return null
            val best = arrayOfNulls<List<String>>(at.size); best[at.size - 1] = emptyList()
            for (i in at.size - 2 downTo 0) for (j in i + 1 until at.size) { if (i == 0 && j == at.size - 1) continue; val tail = best[j] ?: continue; val c = w.subList(at[i], at[j]); if (c.size < 2) continue
                if (best[i].let { it == null || it.size < tail.size + 1 } && sure(c.joinToString(" "))) best[i] = listOf(c.joinToString(" ")) + tail }
            return best[0]?.takeIf { it.size >= 2 }
        }
        private val MIDDLE = setOf("low", "high", "medium", "max", "full", "on", "off", "pe", "par", "percent", "degrees", "degree", "for", "to", "in", "at", "with", "from", "of", "by", "than")
        private fun sure(c: String): Boolean { val w = words(c); val first = plain(w[0]); if (first in MIDDLE && !(first == "high" && plain(w[1]) == "beam") || first in ENDS) return false
            return Exact.whole(c, true) != null || (hasVerb(c) || VALUE.containsMatchIn(Text.fold(c))) && knows(c) }
    }
}
