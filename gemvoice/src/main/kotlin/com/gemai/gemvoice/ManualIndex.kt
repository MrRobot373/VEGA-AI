package com.gemai.gemvoice

/** One manual topic: "# Title" followed by its body ("## " sub-headings, "- " bullets, "Label | Value" rows). */
data class ManualTopic(val title: String, val body: String)

/** A spoken answer taken from the manual: the exact lines that answer the question, plus the topic to show. */
data class ManualAnswer(val topic: ManualTopic, val lines: List<String>, val score: Int) {
    /** The lines as one sentence-friendly text for speech: table rows become "Label: value". */
    val spoken: String get() = lines.joinToString(" ") { l ->
        val t = l.removePrefix("- ").removePrefix("## ").trim()
        val s = if (" | " in t) t.substringBefore(" | ").trim() + ": " + t.substringAfter(" | ").trim() else t
        if (s.endsWith('.') || s.endsWith(':') || s.endsWith('?') || s.endsWith('!')) s else "$s."
    }
}

/** Offline search over a vehicle manual. Pure Kotlin so the voice brain and the manual screen share it. */
class ManualIndex(val topics: List<ManualTopic>) {
    /** The chapters without the ready-made questions and answers: those are matched as a whole ([Asked]), their words must not pull other questions to them. */
    private val chapters: ManualIndex by lazy { if (topics.none { it.title == Asked.EN || it.title == Asked.HI }) this else ManualIndex(topics.filterNot { it.title == Asked.EN || it.title == Asked.HI }) }

    /** Each topic's title and body as space-separated lowercase words, for whole-word prefix matching. */
    private val titleText = topics.map { " " + flat(it.title) + " " }
    private val bodyText = topics.map { " " + flat(it.body) + " " }
    private val labels = topics.map { t -> t.body.lines().filter { " | " in it }.map { " " + flat(it.substringBefore(" | ")) + " " } }
    private val headText = topics.map { t -> " " + flat(t.body.lines().filter { it.startsWith("## ") || " | " in it }.joinToString(" ") { it.substringBefore(" | ") }) + " " }

    /** Every word of [query] (or its usual alternative) must appear in the topic. Topics are ranked by
     *  matches in the title, then in sub-headings and table labels, then by how often the words occur. */
    fun search(query: String): List<ManualTopic> = ranked(words(query)).map { topics[it.first] }

    /**
     * Chapters most related to [question], for an AI model's facts: ranked by how many of its words they contain
     * (title words count double), so a question that no single chapter answers word for word still finds its pages.
     */
    fun related(question: String, n: Int = 2): List<ManualTopic> {
        val ws = content(question)
        if (ws.isEmpty()) return emptyList()
        return topics.indices.filter { !topics[it].title.startsWith("Voice") }.map { t ->
            t to ws.sumOf { f -> (if (f.any { has(titleText[t], it) }) 2 else 0) + (if (f.any { has(bodyText[t], it) }) 1 else 0) as Int }
        }.filter { it.second >= 2 }.sortedByDescending { it.second }.take(n).map { topics[it.first] }
    }

    /**
     * Lines anywhere in the manual that contain the question's most specific word (the one the manual uses least), with
     * their section: a last resort when no section matches the whole question ("coolant level check" finds the coolant row).
     */
    fun lines(question: String, n: Int = 4): List<Pair<String, String>> {
        if (chapters !== this) return chapters.lines(question, n)
        val ws = content(question).flatten().filter { it.length > 3 }.distinct()
        val counted = ws.map { w -> w to topics.indices.filter { !topics[it].title.startsWith("Voice") }.sumOf { t -> topics[t].body.lines().count { has(" " + flat(it) + " ", w) } } }
            .filter { it.second > 0 }.sortedBy { it.second }
        val w = counted.firstOrNull()?.first ?: return emptyList()
        return topics.filter { !it.title.startsWith("Voice") }.flatMap { t -> t.body.lines().filter { has(" " + flat(it) + " ", w) }.map { t.title to it.removePrefix("- ").replace(" | ", ": ") } }.take(n)
    }

    /** True when some topic contains every content word of [question] and at least one of them is in its title. */
    fun strong(question: String): Boolean {
        if (chapters !== this) return chapters.strong(question)
        val ws = content(question)
        if (ws.isEmpty()) return false
        val r = ranked(ws).firstOrNull() ?: return false
        return ws.any { f -> f.any { has(titleText[r.first], it) } }
    }

    /**
     * Picks the lines that answer [question]: question words are dropped, the best topic is found (falling back to the
     * words the manual knows when not all of them match), then the best row, bullet or paragraph inside it, using what
     * kind of question it is ("which" wants a specification, "how often" an interval, "how much" a capacity).
     * A matching sub-heading brings the lines under it. Null when nothing in the manual is a good match.
     */
    fun answer(question: String): ManualAnswer? {
        if (chapters !== this) return chapters.answer(question)
        var ws = content(question)
        if (ws.isEmpty()) return null
        val optional = cueWords(question)
        var relaxed = false
        var hits = ranked(ws, optional)
        if (hits.isEmpty()) {
            relaxed = true
            val asked = ws.size
            ws = ws.filter { f -> topics.indices.any { t -> f.any { has(titleText[t], it) || has(bodyText[t], it) } } }
            // When most of the question is about things the manual never mentions, it isn't a manual question.
            if (ws.isEmpty() || asked >= 3 && ws.size * 2 < asked) return null
            hits = ranked(ws, optional)
            if (hits.isEmpty()) {
                val best = topics.indices.filter { !topics[it].title.startsWith("Voice") }.map { t -> t to ws.count { f -> f.any { has(titleText[t], it) || has(bodyText[t], it) } } }.maxByOrNull { it.second } ?: return null
                if (best.second * 3 < ws.size * 2 || best.second == 0) return null
                hits = listOf(best)
            }
        }
        val (ti, topicScore) = hits.first()
        val topic = topics[ti]
        val title = titleText[ti]
        // A lone word that is not in the topic title ("life") is too thin to answer from.
        val titleHits = ws.count { f -> f.any { has(title, it) } }
        val qFlat = " " + flat(question) + " "
        val cues = CUES.filter { (k, _) -> k.any { " $it " in qFlat } }.flatMap { it.second }
        // One word that is not in the title only counts with a question cue it answers ("oil capacity": oil + litres).
        if (titleHits == 0 && relaxed) return null
        if (titleHits == 0 && ws.size < 2 && (cues.isEmpty() || topic.body.lines().none { l -> val f = " " + flat(l) + " "; ws.all { w -> w.any { has(f, it) } } && cues.any { has(f, it) } })) return null
        // Words already in the title do not tell lines apart; their other forms and the rest of the words (and the kind
        // of question) do.
        val inner = ws.map { f -> f.filter { !has(title, it) } }.filter { it.isNotEmpty() }
        val lines = topic.body.lines().filter { it.isNotBlank() }
        fun lineScore(l: String): Int {
            val low = " " + flat(l) + " "
            val label = " " + flat(if (" | " in l) l.substringBefore(" | ") else if (l.startsWith("## ")) l else "") + " "
            return inner.sumOf { f -> f.maxOf { w -> (if (has(label, w)) 6 else 0) + (if (has(low, w)) 3 else 0) } } +
                cues.sumOf { c -> (if (has(label, c)) 4 else 0) + (if (has(low, c)) 2 else 0) } +
                ws.count { f -> f.any { has(low, it) } } + (if (" | " in l) 1 else 0) +
                // A sub-heading that names the whole question ("## Tyre pressure") brings the rows under it.
                (if (l.startsWith("## ") && ws.size >= 2 && ws.all { f -> f.any { has(low, it) } }) 3 else 0)
        }
        val scored = lines.mapIndexed { i, l -> Triple(i, l, lineScore(l)) }
        val best = scored.filter { !it.second.startsWith("WARNING") && !it.second.startsWith("CAUTION") || it.third >= 6 }.maxByOrNull { it.third }
        val picked = when {
            // "Charging time": every row that carries the kind of value asked for, when the words only name the section.
            inner.isEmpty() && cues.isNotEmpty() && scored.count { r -> cues.any { has(" " + flat(r.second) + " ", it) } } in 1..4 ->
                scored.filter { r -> !r.second.startsWith("## ") && cues.any { has(" " + flat(r.second) + " ", it) } }.map { it.second }
            // A question about the topic as a whole ("what gearbox does it have") gets the topic's opening line.
            best == null || best.third <= 1 || best.third < 6 && inner.none { f -> f.any { has(" " + flat(best.second) + " ", it) } } -> scored.filter { " | " in it.second || !it.second.startsWith("## ") }.take(2).map { it.second }
            best.second.startsWith("## ") -> lines.drop(best.first + 1).takeWhile { !it.startsWith("## ") }.take(3)
            else -> {
                // Rows that score as well as the best one (for example front and rear disc limits) come along.
                val near = scored.filter { it.third >= best.third && it.first != best.first && !it.second.startsWith("## ") && it.third >= 6 }.take(2)
                (listOf(best) + near).sortedBy { it.first }.map { it.second }
            }
        }
        if (picked.isEmpty()) return null
        return ManualAnswer(topic, picked, topicScore)
    }

    /**
     * A looser [answer] for a sentence already known to be a manual question ("where is the AC cabin filter located",
     * "wiper blade kaise badlein ghar par"): words the manual never uses are dropped first, then the usual answer is
     * tried, then the single line that carries the most of the remaining words (the rarest one included).
     */
    fun loose(question: String): ManualAnswer? {
        if (chapters !== this) return chapters.loose(question)
        val all = content(question)
        val ws = all.filter { f -> topics.indices.any { t -> !topics[t].title.startsWith("Voice") && f.any { has(titleText[t], it) || has(bodyText[t], it) } } }
        // "Where is the fuse box": when the main thing asked about is not in the manual, a side word must not answer.
        if (ws.isEmpty() || ws.size < 2 && all.size >= 2 && ws.none { f -> titleText.indices.any { t -> f.any { has(titleText[t], it) } } } || ws.size * 3 < all.size * 2 && ws.size < 2) return null
        val cue = cueWords(question).joinToString(" ") { it.first() }
        answer(ws.joinToString(" ") { it.first() } + " " + cue)?.let { return it }
        if (ws.size >= 3) ws.indices.mapNotNull { d -> answer(ws.filterIndexed { i, _ -> i != d }.joinToString(" ") { it.first() } + " " + cue) }.maxByOrNull { it.score }?.let { return it }
        val best = topics.indices.filter { !topics[it].title.startsWith("Voice") }.flatMap { t ->
            topics[t].body.lines().filter { it.isNotBlank() && !it.startsWith("## ") }.map { l ->
                val low = " " + flat(l) + " "
                Triple(t, l, ws.count { f -> f.any { has(low, it) } })
            }
        }.maxByOrNull { it.third } ?: return null
        if (best.third < maxOf(2, ws.size - 1)) return null
        return ManualAnswer(topics[best.first], listOf(best.second), 0)
    }

    private fun content(question: String) = words(question).filter { f -> f.none { it in STOP || it in CUE_WORDS } }
    private fun cueWords(question: String) = words(question).filter { f -> f.any { it in CUE_WORDS } && f.none { it in STOP } }

    /** True when one topic contains every content word of [question] (so it answers on its own, without context). */
    fun covers(question: String): Boolean { val ws = content(question); return ws.isNotEmpty() && ranked(ws).isNotEmpty() }

    private fun ranked(words: List<List<String>>, optional: List<List<String>> = emptyList()): List<Pair<Int, Int>> {
        if (words.isEmpty()) return topics.indices.map { it to 0 }
        return topics.indices.mapNotNull { t ->
            if (topics[t].title.startsWith("Voice")) return@mapNotNull null
            if (!words.all { f -> f.any { has(titleText[t], it) || has(bodyText[t], it) } }) return@mapNotNull null
            val score = words.sumOf { f ->
                f.maxOf { w -> (if (has(titleText[t], w)) 100 else 0) + (if (has(headText[t], w)) 20 else 0) + (bodyText[t].split(" $w").size - 1).coerceAtMost(15) }
            } + optional.sumOf { f -> f.maxOf { w -> (if (has(headText[t], w)) 30 else 0) + (if (has(bodyText[t], w)) 5 else 0) } }
            // A table row named exactly by the question ("engine oil" in the fluids table) is the answer's home.
            val rowHit = if (words.size >= 2 && labels[t].any { l -> words.all { f -> f.any { has(l, it) } } }) 150 else 0
            // ...unless a whole topic is named by it ("brake fluid" has its own chapter).
            val titleHit = if (words.size >= 2 && words.all { f -> f.any { has(titleText[t], it) } }) 200 else 0
            t to score + rowHit + titleHit
        }.sortedByDescending { it.second }
    }

    companion object {
        fun parse(text: String): List<ManualTopic> {
            val out = mutableListOf<ManualTopic>()
            var title: String? = null
            val body = StringBuilder()
            fun flush() { title?.let { out.add(ManualTopic(it, body.toString().trim())) }; body.clear() }
            for (line in text.lines()) {
                if (line.startsWith("# ")) { flush(); title = line.removePrefix("# ").trim() } else if (title != null) body.appendLine(line)
            }
            flush()
            return out
        }

        private fun flat(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{M}\\p{N}/.]+"), " ").replace(Regex("(?<![0-9])\\.|\\.(?![0-9])"), " ")
        /** Whole-word prefix match: "brake" finds "brakes" and "braking", "oil" does not find "boiling". */
        private fun has(text: String, w: String) = " $w" in text

        /** Common spellings people type or say that the manual words differently; either form matches. */
        private val ALIASES = mapOf(
            "breaks" to "brake", "break" to "brake", "braking" to "brake", "tire" to "tyre", "tires" to "tyre",
            "trunk" to "boot", "dickey" to "boot", "dikki" to "boot", "hood" to "bonnet", "ac" to "a/c", "aircon" to "climate",
            "gearbox" to "transmission", "petrol" to "fuel", "gas" to "fuel", "lug" to "wheel", "rotor" to "disc",
            "rotors" to "disc", "disk" to "disc", "disks" to "disc", "milage" to "consumption", "mileage" to "consumption",
            "puncture" to "flat", "punctured" to "flat", "headlamp" to "headlight", "aligment" to "alignment",
            "charger" to "charging", "recharge" to "charging", "jumpstart" to "jump", "vin" to "vin", "number" to "vin",
            "chassis" to "vin", "tow" to "tow", "towing" to "tow", "shaking" to "shake", "shakes" to "shake", "vibrating" to "vibration",
            "squeaking" to "squeal", "squeaks" to "squeal", "noise" to "squeal", "tow" to "trailer", "pull" to "trailer",
            "wade" to "wading", "water" to "wading", "flood" to "wading",
        )

        /** Question and filler words that never help find a topic (English, Hinglish and Hindi). */
        val STOP = setOf(
            "hona", "karein", "karen", "kahan", "kahaan", "ghar", "par", "pe", "ho", "jaye", "jaaye", "toh", "to", "badalne", "pehle", "baad",
            "wala", "wali", "matlab", "ismein", "isme", "yourself", "myself", "steps", "step", "located", "inside", "own", "home", "hoga", "hogi",
            "hai?", "karna", "lagaye", "lagaen", "lagayein", "daalein", "dalein", "dala", "dalna", "check", "kab", "tak", "ya", "aur",
            "what", "whats", "which", "who", "where", "when", "why", "how", "is", "are", "was", "the", "a", "an", "of", "my", "car",
            "vehicle", "im", "ive", "id", "dont", "cant", "whats", "its", "thats", "youre", "isnt", "bit", "little", "really", "very", "feel", "feeling", "does", "do", "did", "need", "needs", "i", "to", "should", "can", "could", "you", "tell", "me", "about", "please",
            "gem", "hey", "it", "its", "for", "in", "on", "this", "that", "there", "be", "any", "and", "or", "with", "if", "at", "by",
            "kya", "hai", "hain", "ka", "ki", "ke", "mera", "meri", "mere", "kaise", "kitna", "kitni", "kitne", "batao", "bataiye",
            "bolo", "ko", "me", "mein", "se", "kaun", "kaunsa", "konsa", "kab", "kyon", "kyun", "chahiye", "hota", "hoti", "karna",
            "karu", "karun", "kare", "kar", "gaadi", "gadi", "apni", "apna", "us", "ye", "yeh", "wo", "woh", "sa", "si",
            "क्या", "है", "हैं", "का", "की", "के", "मेरा", "मेरी", "मेरे", "कैसे", "कितना", "कितनी", "कितने", "बताओ", "बताइए",
            "को", "में", "से", "कौन", "कौनसा", "सा", "कब", "क्यों", "चाहिए", "गाड़ी", "गाडी", "यह", "ये", "वो",
            "use", "used", "know", "want", "check", "find", "give", "get", "your", "our", "ok", "okay", "right", "now", "have", "has",
            "will", "would", "am", "go", "goes", "put", "fill", "mean", "means", "meaning", "say", "says", "keep", "doing", "happen", "happens",
            "dalna", "dalu", "daalna", "daalu", "lagta", "lagti", "rakhna", "my", "mine", "also", "kindly",
        )
        /** Words that say what kind of answer is wanted; they pick lines, not topics. */
        private val CUES = listOf(
            listOf("which", "what", "type", "kaunsa", "konsa", "kaun", "कौन", "कौनसा", "grade", "spec", "specification") to listOf("specification", "spec", "type", "fluid", "grade", "oil"),
            listOf("often", "interval", "when", "kab", "कब", "change", "replace", "service") to listOf("interval", "every", "change", "replace", "years"),
            listOf("much", "capacity", "litre", "liter", "kitna", "kitni", "कितना", "कितनी") to listOf("capacity", "litres", "l"),
            listOf("long", "time", "times", "minutes", "hours") to listOf("min ", "hours", "time", "h "),
            listOf("where", "location", "kahan", "kidhar") to listOf("under", "located", "stamped", "inside", "behind"),
            listOf("torque", "tighten", "tightening") to listOf("torque", "nm"),
            listOf("pressure", "inflate") to listOf("normal", "bar", "pressure"),
            listOf("should", "recommended", "correct", "ideal", "use", "sahi") to listOf("normal", "recommended", "specification"),
            listOf("minimum", "limit", "wear") to listOf("minimum", "limit"),
        )
        private val CUE_WORDS = setOf("often", "interval", "much", "capacity", "long", "time", "minutes", "hours", "type", "grade", "spec", "specification", "take", "takes", "many", "location", "kahan", "kidhar")

        fun words(query: String): List<List<String>> =
            query.lowercase().replace(Regex("['’]"), "").split(Regex("[^\\p{L}\\p{M}\\p{N}/]+"))
                // a lone letter ("m" from "I'm") would prefix-match half the manual
                .filter { it.isNotBlank() && (it.length > 1 || it[0].isDigit()) }.map { forms(it) }

        private fun forms(w: String): List<String> {
            val alias = ALIASES[w]
            val stem = when {
                w.length > 6 && w.endsWith("ing") -> w.dropLast(3)
                w.length > 5 && w.endsWith("ed") -> w.dropLast(2)
                w.length > 4 && w.endsWith("s") && !w.endsWith("ss") -> w.dropLast(1)
                else -> w
            }
            return listOfNotNull(stem, alias).distinct()
        }
    }
}
