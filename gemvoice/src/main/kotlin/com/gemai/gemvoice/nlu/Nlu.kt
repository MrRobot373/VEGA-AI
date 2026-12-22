package com.gemai.gemvoice.nlu

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.ln
import kotlin.math.sqrt

@Serializable
data class CatEntry(
    val id: String,
    val domain: String,
    val key: String,
    val intent: String,
    val zone: String? = null,
    val clarify: Boolean = false,
    val type: String,
    val pt: List<String> = emptyList(),
    val prio: String? = null,
    val ex: Map<String, List<String>> = emptyMap(),
    val src: String = "workbook",
)

@Serializable
data class CatFile(val schemaVersion: Int, val registrySha256: String? = null, val entries: List<CatEntry>)

enum class SteeringSide { LHD, RHD }

/** One understood command. Free-text slots keep the user's own words. */
data class Parse(
    val intent: String,
    val zone: String? = null,
    val needsZone: Boolean = false,
    val slots: Map<String, String> = emptyMap(),
    val quantities: List<Quantity> = emptyList(),
    val color: String? = null,
    val confidence: Double = 1.0,
    val source: String = "rule",
    val catalogueId: String? = null,
    val lang: Lang = Lang.EN,
    val parts: List<Parse> = emptyList(),
    val text: String = "",
    /** Best guess is a car action but the match is weak or close to another command: ask before acting. */
    val confirm: Boolean = false,
    /** Catalogue id of the runner-up when two different commands scored almost the same. */
    val altId: String? = null,
) {
    val isUnknown get() = intent == UNKNOWN
    val isCompound get() = parts.isNotEmpty()

    companion object { const val UNKNOWN = "unknown" }
}

/** Mentioned zone in semantic terms; resolved per intent and steering side. */
enum class ZoneMention { DRIVER, MY, PASSENGER, FRONT_LEFT, FRONT_RIGHT, REAR_LEFT, REAR_RIGHT, LEFT, RIGHT, REAR, REAR_ALL, ALL }

class Nlu(catalogue: CatFile, var steering: SteeringSide = SteeringSide.RHD, var myMeansDriver: Boolean = true) {

    val entries = catalogue.entries
    init { AsrRepair.learn(entries.flatMap { e -> e.ex.values.flatten() + e.pt }.flatMap { Lexicon.tokenize(Text.fold(it)) }) }
    private val byId = entries.associateBy { it.id }
    val zonesByIntent: Map<String, Set<String>> =
        entries.filter { it.zone != null }.groupBy { it.intent }.mapValues { (_, v) -> v.mapNotNull { it.zone }.toSet() }
            .let { m -> m + ZONE_LIKE.mapNotNull { (alias, of) -> m[of]?.let { alias to it } } }

    // ------------------------------------------------------------------ retrieval index
    private class Doc(val entryId: String, val intent: String, val zoned: Boolean, val vec: Map<String, Double>, val slotted: Boolean = false)
    private val docs = ArrayList<Doc>()
    /** Commands whose slot is a contact name (call, message): only a name may fill it, not other car words. */
    private val contactIntents = entries.filter { e -> e.ex["en"].orEmpty().any { "{contact}" in it } }.map { it.intent }.toSet()
    private val postings = HashMap<String, MutableList<Pair<Int, Double>>>()
    private val idf = HashMap<String, Double>()

    /** Intents produced by dialogue rather than retrieval (they are "intent without zone"). */
    private val dialogFromZone = setOf("dialog.ask_door", "dialog.ask_window", "dialog.ask_seat",
        // multi-command routines are executed by compound splitting, so they never compete with single intents
        "routine.all_windows_ac", "routine.blue_cool")
    /** Optional: exclude specific phrases from the index (used for leave-one-out evaluation). */
    private var excludedPhrase: Pair<String, String>? = null
    private val phraseIndex = ArrayList<Pair<String, Int>>()

    init {
        val raw = ArrayList<Triple<CatEntry, List<String>, String>>()
        for (e in entries) {
            if (e.intent in dialogFromZone) continue
            for ((_, list) in e.ex) for (p in list) {
                val n = Normalizer.normalize(stripPlaceholders(p))
                var toks = n.tokens
                if (e.zone != null) toks = stripZoneTokens(toks, zoneTokensFor(e.zone))
                raw += Triple(e, toks, p)
            }
        }
        val df = HashMap<String, Int>()
        val feats = raw.map { features(it.second).also { f -> f.forEach { k -> df[k] = (df[k] ?: 0) + 1 } } }
        val n = raw.size.toDouble()
        df.forEach { (k, v) -> idf[k] = ln(1.0 + n / v) }
        raw.forEachIndexed { i, (e, _, phrase) ->
            val vec = weigh(feats[i])
            docs += Doc(e.id, e.intent, zonesByIntent.containsKey(e.intent), vec, slotted = '{' in phrase)
            phraseIndex += phrase to i
            vec.forEach { (k, w) -> postings.getOrPut(k) { mutableListOf() }.add(i to w) }
        }
    }

    private fun features(tokens: List<String>): Set<String> {
        val t = tokens.filter { it != "and" }
        val f = LinkedHashSet<String>(t)
        for (i in 0 until t.size - 1) f += t[i] + "_" + t[i + 1]
        return f
    }
    private fun weigh(f: Set<String>): Map<String, Double> {
        val m = f.associateWith { (idf[it] ?: 0.0) * (BOOST[it] ?: if (it in COMPONENTS) 1.4 else 1.0) }.filterValues { it > 0 }
        val norm = sqrt(m.values.sumOf { it * it })
        return if (norm == 0.0) emptyMap() else m.mapValues { it.value / norm }
    }
    /**
     * Cosine score of the query against every phrase. Words Gem has never seen still count in the query's length:
     * dropping them made "who won the cricket match yesterday" look exactly like "who are you" (score 1.0).
     * Returns the share of the query that is known (1.0 = no unknown words), so slot templates ("search for {song}"),
     * where unknown words are the expected song/place/task, can undo the penalty.
     */
    private fun scores(tokens: List<String>, out: DoubleArray): Double {
        val f = features(tokens)
        val known = f.associateWith { (idf[it] ?: 0.0) * (BOOST[it] ?: if (it in COMPONENTS) 1.4 else 1.0) }.filterValues { it > 0 }
        val unknown = tokens.filter { it != "and" && !it.startsWith("#") && idf[it] == null }.distinct().size
        val knownNorm = sqrt(known.values.sumOf { it * it })
        val norm = sqrt(knownNorm * knownNorm + unknown * oovWeight * oovWeight)
        if (norm == 0.0) return 1.0
        for ((k, w) in known) postings[k]?.forEach { (d, dw) -> out[d] += w / norm * dw }
        return if (knownNorm == 0.0) 1.0 else knownNorm / norm
    }

    /** Weight of an unknown word: as informative as a word seen in only a few catalogue phrases. */
    private val oovWeight by lazy { ln(1.0 + docs.size / OOV_DF) }

    // ------------------------------------------------------------------ zones
    fun zoneTokensFor(zone: String): List<String> = when (zone) {
        "driver" -> listOf("driver")
        "front_passenger", "passenger" -> listOf("front", "passenger")
        "rear_left", "rl" -> listOf("rear", "left")
        "rear_right", "rr" -> listOf("rear", "right")
        "fl" -> listOf("front", "left")
        "fr" -> listOf("front", "right")
        "rear_all" -> listOf("rear", "all")
        "all", "both" -> listOf("all")
        "left" -> listOf("left")
        "right" -> listOf("right")
        else -> emptyList()
    }

    private fun stripZoneTokens(tokens: List<String>, z: List<String>): List<String> {
        if (z.isEmpty()) return tokens
        val t = tokens.toMutableList()
        if (z.size == 2) {
            for (i in 0 until t.size - 1) {
                if ((t[i] == z[0] && t[i + 1] == z[1]) || (t[i] == z[1] && t[i + 1] == z[0])) {
                    t.removeAt(i); t.removeAt(i); return t
                }
            }
            // non-adjacent: remove the more specific word only ("passenger", "left", "right", "all")
            t.remove(z[1]); return t
        }
        t.remove(z[0]); return t
    }

    fun mentionOf(tokens: List<String>): ZoneMention? {
        val s = tokens.toSet()
        val front = "front" in s; val rear = "rear" in s; val left = "left" in s; val right = "right" in s
        return when {
            "driver" in s -> ZoneMention.DRIVER
            "passenger" in s && rear && left -> ZoneMention.REAR_LEFT
            "passenger" in s && rear && right -> ZoneMention.REAR_RIGHT
            "passenger" in s -> ZoneMention.PASSENGER
            rear && left -> ZoneMention.REAR_LEFT
            rear && right -> ZoneMention.REAR_RIGHT
            front && left -> ZoneMention.FRONT_LEFT
            front && right -> ZoneMention.FRONT_RIGHT
            rear && "all" in s -> ZoneMention.REAR_ALL
            "all" in s -> ZoneMention.ALL
            "my" in s && myMeansDriver -> ZoneMention.MY
            left -> ZoneMention.LEFT
            right -> ZoneMention.RIGHT
            rear -> ZoneMention.REAR
            else -> null
        }
    }

    private fun mentionTokens(m: ZoneMention): List<String> = when (m) {
        ZoneMention.DRIVER -> listOf("driver")
        ZoneMention.MY -> listOf("my")
        ZoneMention.PASSENGER -> listOf("front", "passenger")
        ZoneMention.FRONT_LEFT -> listOf("front", "left")
        ZoneMention.FRONT_RIGHT -> listOf("front", "right")
        ZoneMention.REAR_LEFT -> listOf("rear", "left")
        ZoneMention.REAR_RIGHT -> listOf("rear", "right")
        ZoneMention.LEFT -> listOf("left")
        ZoneMention.RIGHT -> listOf("right")
        ZoneMention.REAR -> listOf("rear")
        ZoneMention.REAR_ALL -> listOf("rear", "all")
        ZoneMention.ALL -> listOf("all")
    }

    /** Map a semantic mention onto the zone vocabulary an intent accepts. */
    fun resolveZone(intent: String, m: ZoneMention?): String? {
        val allowed = zonesByIntent[intent] ?: return null
        val driverFront = if (steering == SteeringSide.RHD) "fr" else "fl"
        val cands: List<String> = when (m) {
            null -> return defaultZone(intent, allowed)
            ZoneMention.DRIVER, ZoneMention.MY -> listOf("driver", driverFront)
            ZoneMention.PASSENGER -> listOf("front_passenger", "passenger", if (steering == SteeringSide.RHD) "fl" else "fr")
            ZoneMention.FRONT_LEFT -> if (steering == SteeringSide.LHD) listOf("driver", "fl", "left") else listOf("front_passenger", "passenger", "fl", "left")
            ZoneMention.FRONT_RIGHT -> if (steering == SteeringSide.RHD) listOf("driver", "fr", "right") else listOf("front_passenger", "passenger", "fr", "right")
            ZoneMention.REAR_LEFT -> listOf("rear_left", "rl", "left")
            ZoneMention.REAR_RIGHT -> listOf("rear_right", "rr", "right")
            ZoneMention.LEFT -> listOf("left")
            ZoneMention.RIGHT -> listOf("right")
            ZoneMention.REAR, ZoneMention.REAR_ALL -> listOf("rear_all", "rear", "all")
            ZoneMention.ALL -> listOf("all", "both", "rear_all")
        }
        return cands.firstOrNull { it in allowed } ?: defaultZone(intent, allowed)
    }

    private fun defaultZone(intent: String, allowed: Set<String>): String? = when {
        intent.startsWith("body.lock.") && "all" in allowed -> "all"
        intent.startsWith("mirror.") && "both" in allowed -> "both"
        (intent.startsWith("hvac.temp.") || intent.startsWith("hvac.fan.")) && "all" in allowed -> "all"
        intent.startsWith("status.tpms") && "all" in allowed -> "all"
        else -> null
    }

    // ------------------------------------------------------------------ public API
    @Synchronized fun parse(text: String): Parse {
        val n = Normalizer.normalize(text)
        // "No music please", "I don't want the AC", "पंखा नहीं चाहिए": off, never on.
        Rules.unwanted(n)?.let { off -> val p = Normalizer.normalize(off).let { audit(it, off, parseWords(it, off)) }
            if (OFF.containsMatchIn(p.intent) || p.intent == "hvac.fan.set") return p.copy(text = if (p.intent == "hvac.fan.set") off else text, lang = n.lang, confirm = false) }
        return audit(n, text, parseWords(n, text))
    }

    private val OFF = Regex("(?:\\.off|\\.pause|\\.stop|fan_off)$")

    /**
     * Who is right when the word rules and the trained model read a sentence differently? Measured on 9,907 sentences the
     * model had never seen a paraphrase of: from 65% certainty up the model is right over 90% of the time and the rules
     * under 5%. (Below that the rules, written for the everyday phrasings, do better on those.) So the model decides, and the rules keep what only they can do: pull out names, places, songs and
     * numbers, and read the sentences the model isn't sure about. A sentence the model takes for ordinary talk ("my
     * brother's new car has a big sunroof") does nothing, whatever words it contains.
     */
    private fun audit(n: Normalized, text: String, p: Parse): Parse {
        val m = model ?: return p
        if (p.isUnknown || n.tokens.isEmpty() || p.source.startsWith("model") || p.source.startsWith("retrieval") || p.source == "rules" || p.intent.startsWith("note.") || p.intent == "ivi.sos") return p
        // Small talk, "when do we arrive", "read my messages": whole-sentence patterns, right whenever they match.
        if (p.source == "rule" && (p.intent.startsWith("assistant.") || p.intent in WHOLE)) return p
        val g = m.classify(n)
        if (g.label == p.intent || setOf(g.label, p.intent) in SAME_ACTION) return p
        when (g.label) {
            IntentModel.CHATTER -> return if (g.p >= 0.45) aside(g, n, text) else p
            IntentModel.CONTEXT -> return if (g.p >= 0.65 && (p.intent.startsWith("media.content.") || p.intent == "ivi.destination" || p.intent == "ivi.call")) aside(g, n, text) else p
            IntentModel.MANUAL, IntentModel.OUT_OF_SCOPE -> return if (g.p >= 0.6 && !p.isCompound) aside(g, n, text) else p
        }
        if (p.isCompound) return p
        val named = p.slots.any { (k, v) -> k !in setOf("mention", "level") && v.isNotBlank() }
        if (named && (area(g.label) == area(p.intent) || p.intent.startsWith("media.") && g.label.startsWith("media."))) return p
        // "Seat thandi karo" cools the seat; "seat thandi hai" complains that it is cold. The verb decides, not the model.
        if (p.intent == "seat.vent.on" && g.label == "seat.heat.on" && Regex("(?:thand[aie]|cool|ठंड[ाीे]) (?:kar|do\\b|कर|दो)").containsMatchIn(n.light)) return p
        // The sentence names the part the rules act on ("max seat heat"): it is about that part.
        if (NAMED.any { (word, a) -> word in n.tokens && p.intent.startsWith(a) && !g.label.startsWith(a) } && g.p < 0.93) return p
        // A name or a place the rules pulled out is worth something: it takes more to overrule them.
        val need = if (named) 0.85 else OVERRULE
        return if (g.p >= need) take(g, n, text) ?: p else p
    }
    private fun area(i: String) = i.split('.').let { s -> if (s[0] in setOf("body", "media", "ev", "ivi")) s.take(2).joinToString(".") else s[0] }
    private fun aside(g: IntentModel.Guess, n: Normalized, text: String) =
        Parse(Parse.UNKNOWN, confidence = g.p, source = "model", lang = n.lang, text = text, quantities = n.quantities, color = n.color, slots = mapOf("kind" to g.label))
    /** The model's reading as a command; a call, a place or a song without its name is marked "missing" (the brain asks). */
    private fun take(g0: IntentModel.Guess, n: Normalized, text: String): Parse? {
        val g = settle(g0, n)
        return if (g.label in needsSlot) Parse(g.label, confidence = g.p, source = "model", lang = n.lang, text = text, quantities = n.quantities, slots = mapOf("missing" to "true"))
        else fromModel(g, n, text)
    }

    /** What the words themselves settle: a temperature said out loud is set, and a bare "headlights please" means on. */
    private fun settle(g: IntentModel.Guess, n: Normalized): IntentModel.Guess {
        val q = n.quantities.firstOrNull { it.value in 15.0..30.0 } ?: n.quantities.firstOrNull()
        if (g.label in setOf("hvac.relative.cooler", "hvac.relative.warmer", "hvac.ac.on", "comfort.hot", "comfort.cold", "hvac.climate.on") && q != null && q.value in 15.0..30.0 && (q.unit == "degree" || q.unit == null || q.unit == "number"))
            return g.copy(label = "hvac.temp.set", second = null)
        if (g.label == "hvac.fan.set" && q == null && n.tokens.any { it in setOf("max", "full", "high", "fast", "up", "increase", "more") }) return g.copy(label = "hvac.relative.fan_up", second = null)
        val on = g.label.removeSuffix(".off") + ".on"
        if (g.label.endsWith(".off") && g.second == on && g.p2 >= 0.25 * g.p && !OFF_WORDS.containsMatchIn(" " + n.light + " ")) return g.copy(label = on, second = g.label, p = g.p + g.p2, p2 = 0.0)
        return g
    }

    /** The likeliest commands when Gem isn't sure enough to act: up to [k], each a different thing, best first. */
    fun choices(text: String, k: Int = 3): List<Parse> {
        val m = model ?: return emptyList()
        val n = Normalizer.normalize(text)
        if (n.tokens.isEmpty()) return emptyList()
        val out = ArrayList<Parse>()
        for ((label, p) in m.rank(n, 8)) {
            if (p < 0.04 || out.size == k) break
            if (label.startsWith("_") || label.startsWith("dialog.") || label.startsWith("routine.") || label.startsWith("sim.") || label.startsWith("assistant.")) continue
            val x = fromModel(IntentModel.Guess(label, p, null, 0.0), n, text) ?: Parse(label, confidence = p, source = "model", lang = n.lang, text = text, quantities = n.quantities, color = n.color).takeIf { label in MODEL_ONLY } ?: continue
            if (out.none { it.intent == x.intent }) out += x.copy(confirm = false, altId = null)
        }
        return out
    }
    /** What kind of talk the model takes [text] for, when it isn't a command, with its probability. */
    fun kindOf(text: String): Pair<String, Double>? = model?.classify(Normalizer.normalize(text))?.let { g -> (g.label to g.p).takeIf { g.label.startsWith("_") } }

    /** The words alone, without the model's opinion: for fragments whose meaning comes from the conversation. */
    fun literal(text: String): Parse {
        val n = Normalizer.normalize(text)
        if (n.tokens.isEmpty()) return Parse(Parse.UNKNOWN, text = text)
        return grammar(n, text) ?: Rules.match(n)?.copy(lang = n.lang, text = text, quantities = n.quantities) ?: retrieveWords(n, text)
    }

    /** "Turn it off", "band karo": a verb whose object is only in the conversation. */
    fun isBare(text: String) = BARE.matches(Normalizer.normalize(text).light.trim())

    /** How sure the model is of [p]'s own meaning, 0 to 1; 1 when there is no model to ask. */
    fun sure(p: Parse): Double = model?.rank(Normalizer.normalize(p.text), 6)?.let { r -> r.firstOrNull { it.first == p.intent }?.second ?: 0.0 } ?: 1.0

    /** Do the word rules and the model read [p] the same way, or is the model alone very sure? */
    fun agreed(p: Parse): Boolean = model?.classify(Normalizer.normalize(p.text))?.let { g -> (g.label == p.intent || setOf(g.label, p.intent) in SAME_ACTION || area(g.label) == area(p.intent) && g.label.substringAfterLast('.') == p.intent.substringAfterLast('.')) && (g.p >= 0.75 || p.source in setOf("grammar", "rule", "rules", "retrieval+model") && g.p >= 0.3) } ?: true

    /**
     * How much sense [text] makes to Gem, 0 to 1: used to pick between what several recognisers (or one recogniser's
     * several guesses) heard. A sentence Gem can act on or answer beats one it can't place.
     */
    fun sense(text: String): Double {
        val p = parse(text)
        val g = model?.classify(Normalizer.normalize(text))
        return when {
            !p.isUnknown && !p.confirm -> 0.5 + 0.5 * maxOf(p.confidence.coerceAtMost(1.0), g?.p ?: 0.0)
            !p.isUnknown -> 0.45
            p.slots["kind"] != null -> 0.2 + 0.2 * (g?.p ?: 0.0)
            else -> 0.6 * (g?.p ?: 0.0)
        }
    }

    internal fun parseWords(n: Normalized, text: String): Parse {
        if (n.light.isBlank()) return Parse("assistant.greet", lang = n.lang, text = text, slots = mapOf("wakeOnly" to "true"))
        Rules.early(n)?.let { return it.copy(lang = n.lang, text = text, quantities = n.quantities, source = "rules", confidence = 0.9) }
        shared(n, text)?.let { return it }
        if (!looksCompound(n)) grammar(n, text)?.takeIf { g -> !(g.intent.startsWith("media.") && CAR_NOUNS.containsMatchIn(n.light)) }?.let { return arbitrate(it, n, text) }
        return base(n, text)
    }

    /**
     * Several things sharing a verb or a part: "turn on the headlights, wipers and fog lights", "driver window down aur
     * passenger up kar do", "AC aur gaana band karo". Each piece borrows what it left out, and all must make sense.
     */
    private fun shared(n: Normalized, text: String): Parse? {
        val parts = n.raw.split(Regex("\\s*,\\s*(?:and\\s+|aur\\s+|और\\s+)?|\\s+(?:and then|and|aur|और|then|phir|फिर)\\s+", RegexOption.IGNORE_CASE)).map { it.trim() }.filter { it.isNotBlank() }
        if (parts.size !in 2..4 || parts.any { it.split(Regex("\\s+")).size > 6 } || Regex("\\b(?:call|message|text|send|tell|remind|note|play|navigate|bolo|bhejo)\\b|कॉल|मैसेज|भेज", RegexOption.IGNORE_CASE).containsMatchIn(n.raw)) return null
        val norm = parts.map { Normalizer.normalize(it) }
        fun part(x: Normalized) = x.tokens.filter { it in COMPONENTS }.toSet()
        val lead = LEAD_VERB.find(parts.first())?.value?.trim(); val tail = TAIL_VERB.find(parts.last())?.value?.trim()
        fun says(p: String) = SAYS.containsMatchIn(" $p ")
        val own = Regex("\\b(?:washer|spray|camera|radio|video|horn|charger|screen|display|blind|sunshade|roof)\\b|वॉशर|कैमरा|रेडियो|हॉर्न", RegexOption.IGNORE_CASE)   // things that can't be "the same part, other one"
        val firstPart = norm.first().tokens.firstOrNull { it in COMPONENTS && it !in setOf("driver", "passenger", "front", "rear", "left", "right", "all") }
        var borrowed = false
        val full = parts.mapIndexed { i, p ->
            var s = p
            if (part(norm[i]).none { it !in setOf("driver", "passenger", "front", "rear", "left", "right", "all") } && firstPart != null && !own.containsMatchIn(p)) { s = "$s $firstPart"; borrowed = true }
            if (!says(p)) { if (lead != null && i > 0) { s = "$lead $s"; borrowed = true } else if (tail != null && i < parts.lastIndex) { s = "$s $tail"; borrowed = true } }
            s
        }
        if (!borrowed) return null
        val parsed = full.map { parseSingle(Normalizer.normalize(it), it).let { p -> if (p.isUnknown) p else audit(Normalizer.normalize(it), it, p) } }
        if (parsed.any { it.isUnknown || it.needsZone && it.zone == null || it.confidence < THRESHOLD || it.intent.endsWith(".get") || it.intent.startsWith("dialog.") }) return null
        if (parsed.map { it.intent to it.zone }.distinct().size != parsed.size) return null
        return Parse("compound", parts = parsed.map { it.copy(confirm = false) }, confidence = parsed.minOf { it.confidence }, source = "compound", lang = n.lang, text = text)
    }

    /**
     * The grammar knows the everyday way of saying the common commands; the catalogue knows hundreds of finer ones
     * ("rear wiper", "footwell light", "unlock the charging cable"). When the words name something finer than the
     * grammar's frame, the catalogue's reading wins.
     */
    private fun arbitrate(g: Parse, n: Normalized, text: String): Parse {
        // Finer words the grammar's own command never uses ("rear" in "rear wiper", "connector" in "unlock the connector").
        val extra = n.tokens.filter { it !in vocab(g.intent) && it !in Grammar.FILLER }
        val b = base(n, text)
        // a number said with a setter is a setting, not a question about the current value
        if (g.intent.endsWith(".set") && b.intent.endsWith(".get") && n.quantities.isNotEmpty()) return g
        if (b.isUnknown || b.isCompound || b.intent == g.intent || b.confirm || g.intent.startsWith("note.")) return g
        if (ZONE_LIKE[b.intent] == g.intent || setOf(b.intent, g.intent) in SAME_ACTION) return g
        val strong = 0.9
        return if (b.confidence >= strong && extra.any { it in vocab(b.intent) } || extra.any { it in SPECIFIC && it in vocab(b.intent) } && b.confidence >= 0.45) b else g
    }

    private val vocabCache = HashMap<String, Set<String>>()
    /** Every word used in the catalogue's examples of [intent], normalised. */
    private fun vocab(intent: String): Set<String> = vocabCache.getOrPut(intent) {
        entries.filter { it.intent == intent }.flatMap { e -> e.ex.values.flatten() }.flatMap { Normalizer.normalize(it).tokens }.toSet()
    }

    private fun base(n: Normalized, text: String): Parse {
        // "call mom and play music": a title or place swallowed a second command after "and"
        Rules.match(n)?.takeIf { (it.intent.startsWith("media.") || it.intent in setOf("ivi.destination", "ivi.nearby", "ivi.route")) &&
                Regex("\\s(?:and|aur|और|then|and then|phir|फिर)\\s").containsMatchIn(n.light) }?.let {
            val pieces = n.light.split(Regex("\\s+(?:and then|and|aur|और|then|phir|फिर)\\s+")).filter { p -> p.isNotBlank() }
            if (pieces.size == 2) {
                val parsed = pieces.map { p -> parseSingle(Normalizer.normalize(p), p) }
                if (parsed.all { p -> !p.isUnknown && !p.confirm && p.confidence >= THRESHOLD } && parsed[0].intent != parsed[1].intent &&
                    parsed.any { p -> !p.intent.startsWith("media.") || p.intent in setOf("media.play", "media.pause") })
                    return Parse("compound", parts = parsed, confidence = parsed.minOf { p -> p.confidence }, source = "compound", lang = n.lang, text = text)
            }
        }
        Rules.match(n)?.let { rule ->
            // A bare "chalao/start <thing>" without a provider may be a vehicle command ("washer chalao").
            if (rule.intent.startsWith("media.content.") && !rule.slots.containsKey("provider")) {
                val alt = retrieve(n, text)
                if (!alt.isUnknown && !alt.intent.startsWith("media.") && alt.confidence >= 0.55) return alt
            }
            return withOriginalText(rule, text).copy(lang = n.lang, text = text, quantities = n.quantities, color = n.color)
        }

        // "close the windows, AC on, driver 21": commas between whole commands, each naming its own component
        if (',' in n.raw && ':' !in n.raw && '"' !in n.raw) {
            val cp = n.raw.split(Regex("\\s*,\\s*|\\s+(?:and|aur|और)\\s+")).map { it.trim() }.filter { it.isNotBlank() }
            val cc = cp.map { p -> Normalizer.normalize(p).tokens.filter { it in COMPONENTS }.toSet() }
            if (cp.size >= 2 && cp.all { it.split(Regex("\\s+")).size >= 2 } && cc.all { it.isNotEmpty() } && cc.zipWithNext().all { (a, b) -> a != b }) {
                val parsed = cp.map { parseSingle(Normalizer.normalize(it), it) }
                if (parsed.all { !it.isUnknown && !it.confirm && it.confidence >= THRESHOLD })
                    return Parse("compound", parts = parsed, confidence = parsed.minOf { it.confidence }, source = "compound", lang = n.lang, text = text)
            }
        }
        // compound: "close the windows and turn on the AC" (only when each piece names its own component)
        if ("and" in n.tokens) {
            val pieces = n.light.split(Regex("\\s+(?:and|aur|और|then|also)\\s+")).filter { it.isNotBlank() }
            val comps = pieces.map { p -> Normalizer.normalize(p).tokens.filter { it in COMPONENTS }.toSet() }
            val framed = pieces.map { val pn = Normalizer.normalize(it); Grammar.match(pn)?.intent ?: Rules.match(pn)?.intent }
            if (pieces.size >= 2 && (comps.all { it.isNotEmpty() } && comps.zipWithNext().all { (a, b) -> a != b } ||
                    framed.all { it != null } && framed.distinct().size == framed.size)) {
                val parsed = pieces.map { parseSingle(Normalizer.normalize(it), it) }
                if (parsed.all { !it.isUnknown && !it.confirm && it.confidence >= THRESHOLD }) {
                    return Parse("compound", parts = parsed, confidence = parsed.minOf { it.confidence }, source = "compound", lang = n.lang, text = text)
                }
            }
        }
        return retrieve(n, text)
    }

    private fun looksCompound(n: Normalized): Boolean {
        if ("and" !in n.tokens) return false
        // "AC aur fan dono band karo": one request about both, not two.
        if (n.tokens.contains("all") && Regex("\\b(dono|both)\\b|दोनों").containsMatchIn(Text.fold(n.raw))) return false
        val pieces = n.light.split(Regex("\\s+(?:and|aur|और|then|also)\\s+")).filter { it.isNotBlank() }
        return pieces.size >= 2 && pieces.count { p -> val pn = Normalizer.normalize(p); Grammar.match(pn) != null || pn.tokens.any { it in COMPONENTS } || Rules.match(pn) != null } >= 2
    }

    /** The deterministic command frames ([Grammar]), as a parse. */
    private fun grammar(n: Normalized, text: String): Parse? {
        var g = Grammar.match(n) ?: return null
        // Left and right depend on which side the steering wheel is on.
        val side = mentionOf(n.tokens)
        if (g.zone != null && side in setOf(ZoneMention.FRONT_LEFT, ZoneMention.FRONT_RIGHT, ZoneMention.LEFT, ZoneMention.RIGHT))
            resolveZone(g.intent, side!!)?.let { g = g.copy(zone = it) }
        // Seats, doors and fans: the zone named ("rear left seat") is resolved the same way as everywhere else.
        if (side != null && side != ZoneMention.MY && !g.intent.startsWith("window.") && zonesByIntent[g.intent]?.isNotEmpty() == true)
            resolveZone(g.intent, side)?.let { g = g.copy(zone = it) }
        val q = g.slots["level"]?.toDoubleOrNull()?.let { listOf(Quantity(it, "level")) } ?: n.quantities
        return Parse(g.intent, zone = g.zone, needsZone = g.needsZone, slots = g.slots - "level", quantities = q, color = n.color,
            confidence = g.confidence, source = "grammar", catalogueId = entries.firstOrNull { it.intent == g.intent && (g.zone == null || it.zone == g.zone) }?.id
                ?: entries.firstOrNull { it.intent == g.intent }?.id, lang = n.lang, text = text)
    }

    private fun parseSingle(n: Normalized, text: String): Parse {
        // "pichli glass ki fog hata do": "pichli" (previous) about the rear glass is not the previous track.
        grammar(n, text)?.let { g -> if (!(g.intent.startsWith("media.") && CAR_NOUNS.containsMatchIn(n.light))) return g }
        Rules.match(n)?.let { return it.copy(lang = n.lang, text = text, quantities = n.quantities, color = n.color) }
        return retrieve(n, text)
    }

    /** Gem's trained classifier; null when the model file isn't bundled. */
    var model: IntentModel? = bundledModel

    /** Intents that are only usable with a slot the rules pull out (a name, a place, a song, a message). */
    private val needsSlot: Set<String> = entries.groupBy { it.intent }.filter { (_, es) -> es.all { e -> e.ex.values.flatten().all { '{' in it } } }.keys + RULE_SLOTTED + contactIntents

    private fun retrieve(n: Normalized, text: String): Parse = consult(n, text, retrieveWords(n, text))

    /**
     * The word match ([retrieveWords]) finds the nearest catalogue phrase; the trained model reads the sentence. Where
     * they differ the word match is right under 10% of the time, however close the words, so it only firms up what the
     * model says (or stands in when no model is bundled). Below [TRUST] nothing is guessed: the brain offers choices.
     */
    private fun consult(n: Normalized, text: String, r: Parse): Parse {
        val m = model ?: return r
        if (n.tokens.isEmpty() || r.intent == "dialog.ask_seat") return r
        // "Turn it off", "close that": what "it" is comes from the conversation, never from the model.
        if (BARE.matches(n.light.trim())) return unsure(r, n, text)
        val g = settle(m.classify(n), n)
        if (!r.isUnknown && g.label == r.intent) return if (g.p >= TRUST || r.confidence >= SURE) r.copy(confirm = false, altId = null, confidence = maxOf(r.confidence, g.p), source = "retrieval+model") else r
        if (g.label.startsWith("_")) return if (g.p >= 0.45) aside(g, n, text) else unsure(r, n, text)
        if (g.p < TRUST) return if (!r.isUnknown && r.confidence >= SURE) r else unsure(r, n, text)
        return take(g, n, text) ?: r
    }
    private fun unsure(r: Parse, n: Normalized, text: String) =
        if (r.isUnknown) r else Parse(Parse.UNKNOWN, confidence = r.confidence, source = "model", lang = n.lang, text = text, quantities = n.quantities, color = n.color)

    private fun fromModel(g: IntentModel.Guess, n: Normalized, text: String): Parse? {
        val es = entries.filter { it.intent == g.label }
        if (es.isEmpty()) return if (g.label in MODEL_ONLY) Parse(g.label, confidence = g.p, source = "model", lang = n.lang, text = text, quantities = n.quantities, color = n.color) else null
        val mention = mentionOf(n.tokens)
        val zone = resolveZone(g.label, mention) ?: es.firstOrNull { it.zone != null && zonesByIntent[g.label].isNullOrEmpty() }?.zone
        val e = es.firstOrNull { it.zone == zone } ?: es.first()
        val action = e.type == "Control" && !g.label.startsWith("assistant.")
        val alt = g.second?.takeIf { action && g.p2 >= g.p * 0.6 && !it.startsWith("_") }?.let { a -> entries.firstOrNull { it.intent == a } }
        return Parse(g.label, zone = zone ?: e.zone, needsZone = zonesByIntent[g.label]?.isNotEmpty() == true && zone == null && e.zone == null,
            confidence = g.p, source = "model", catalogueId = e.id, lang = n.lang, text = text, quantities = n.quantities, color = n.color,
            slots = if (mention != null) mapOf("mention" to mention.name) else emptyMap(),
            confirm = action && (g.p < 0.5 || alt != null), altId = alt?.id)
    }

    private fun retrieveWords(n: Normalized, text: String): Parse {
        val mention = mentionOf(n.tokens)
        // "adjust my seat" / "driver seat theek karo": target known or defaulted, adjustment unknown -> ask
        if ("seat" in n.tokens && "change" in n.tokens && n.tokens.none { it in SEAT_AXES }) {
            val zone = when (mention) { ZoneMention.PASSENGER -> "passenger"; null, ZoneMention.DRIVER, ZoneMention.MY -> "driver"; else -> null }
            return Parse("dialog.ask_seat", zone = zone, lang = n.lang, text = text, source = "rule",
                slots = mention?.let { mapOf("mention" to it.name) } ?: emptyMap())
        }
        val full = DoubleArray(docs.size)
        val knownShare = scores(n.tokens, full)
        val stripped = DoubleArray(docs.size)
        val knownShareStripped = if (mention != null) scores(stripZoneTokens(n.tokens, mentionTokens(mention)), stripped) else 1.0
        // slot templates: unknown words are the slot value, not a reason to doubt the match
        for (i in docs.indices) if (docs[i].slotted) { full[i] /= knownShare; stripped[i] /= knownShareStripped }
        var best = -1; var bestScore = 0.0
        val ex = excludedPhrase
        for (i in docs.indices) {
            if (ex != null && phraseIndex[i].first == ex.second && docs[i].entryId == ex.first) continue
            val d = docs[i]
            var s = if (d.zoned && mention != null) maxOf(full[i], stripped[i]) else full[i]
            // a mentioned zone favours zone-aware intents, an absent zone favours zone-free ones
            if (d.zoned && mention == null) s *= 0.97
            if (s > bestScore + 1e-9) { bestScore = s; best = i }
        }
        // Several words Gem has never seen and only a middling match: it is not one of our commands.
        val unknownWords = n.tokens.count { it != "and" && !it.startsWith("#") && idf[it] == null }
        if (best < 0 || bestScore < THRESHOLD || (unknownWords >= 2 && !docs[best].slotted && bestScore < UNKNOWN_WORDS_MAX)) {
            return Parse(Parse.UNKNOWN, confidence = bestScore, source = "retrieval", lang = n.lang, text = text,
                quantities = n.quantities, color = n.color,
                catalogueId = if (best >= 0) docs[best].entryId else null)
        }
        val d = docs[best]
        // runner-up among *different* commands
        var second = -1; var secondScore = 0.0
        for (i in docs.indices) {
            if (docs[i].intent == d.intent) continue
            val s = if (docs[i].zoned && mention != null) maxOf(full[i], stripped[i]) else full[i]
            if (s > secondScore) { secondScore = s; second = i }
        }
        val isAction = byId[d.entryId]?.type == "Control" && !d.intent.startsWith("assistant.")
        // "Call {contact}" matched by words alone (no contact found) while the sentence says other things:
        // "my phone battery is low" is not a call.
        // Navigation, calls and messages have rules that pull out the place / name. If only retrieval reached them and
        // the sentence has unknown words, those words were not a place or a name: "mujhe neend aa rahi hai" is not a trip.
        if (d.slotted && d.intent in RULE_SLOTTED && unknownWords > 0) {
            return Parse(Parse.UNKNOWN, confidence = bestScore, source = "retrieval", lang = n.lang, text = text,
                quantities = n.quantities, color = n.color, catalogueId = d.entryId)
        }
        if (d.slotted && d.intent in contactIntents) {
            // known words that the template doesn't use (unknown words are the slot value)
            val extra = n.tokens.filter { idf[it] != null && it !in d.vec && it !in mentionTokens(mention ?: ZoneMention.ALL) && it != "and" }
            if (extra.size >= 2) return Parse(Parse.UNKNOWN, confidence = bestScore, source = "retrieval", lang = n.lang, text = text,
                quantities = n.quantities, color = n.color, catalogueId = d.entryId)
        }
        val close = second >= 0 && bestScore - secondScore < MARGIN && bestScore < SURE
        val zone = resolveZone(d.intent, mention)
        val needsZone = d.zoned && zone == null
        return Parse(
            intent = d.intent, zone = zone, needsZone = needsZone, confidence = bestScore, source = "retrieval",
            catalogueId = d.entryId, lang = n.lang, text = text, quantities = n.quantities, color = n.color,
            slots = if (mention != null) mapOf("mention" to mention.name) else emptyMap(),
            confirm = isAction && (bestScore < ACT || close),
            altId = if (isAction && close) docs[second].entryId else null,
        )
    }

    /**
     * The [k] best-scoring *different* commands for [text], best first (for the on-device model to choose from).
     * Each is a ready parse with zone resolved from the sentence.
     */
    fun candidates(text: String, k: Int = 6): List<Parse> {
        val n = Normalizer.normalize(text)
        val mention = mentionOf(n.tokens)
        val full = DoubleArray(docs.size)
        val share = scores(n.tokens, full)
        for (i in docs.indices) if (docs[i].slotted) full[i] /= share
        val seen = HashSet<String>()
        return docs.indices.sortedByDescending { full[it] }.asSequence()
            .filter { full[it] > 0.15 && seen.add(docs[it].intent) }
            .take(k)
            .map { i -> val d = docs[i]; val zone = resolveZone(d.intent, mention)
                Parse(d.intent, zone = zone, needsZone = d.zoned && zone == null, confidence = full[i], source = "candidate",
                    catalogueId = d.entryId, lang = n.lang, text = text, quantities = n.quantities, color = n.color,
                    slots = if (mention != null) mapOf("mention" to mention.name) else emptyMap()) }
            .toList()
    }

    /** True when the catalogue lists this command as changing the car (as opposed to a query or a UI action). */
    fun isAction(p: Parse) = entry(p.catalogueId)?.type == "Control" && !p.intent.startsWith("assistant.")

    /** Short human description of a command, for "Did you mean …?" (the catalogue's first example, placeholders dropped). */
    fun describe(p: Parse, lang: Lang): String {
        val e = entries.firstOrNull { it.intent == p.intent && it.zone == p.zone } ?: entry(p.catalogueId) ?: return p.intent
        val key = if (lang == Lang.HI) "hi" else "en"
        val ex = e.ex[key]?.firstOrNull() ?: e.ex["en"]?.firstOrNull() ?: return p.intent
        val filled = PLACEHOLDER.replace(ex) { m -> p.slots[m.value.trim('{', '}')] ?: "" }.replace(Regex("\\s+"), " ").trim().trimEnd('?', '.', '!')
        return if (lang == Lang.HI) filled else filled.replaceFirstChar { it.lowercase() }
    }

    /** A parse for a catalogue entry (used when the user picks the runner-up). */
    fun parseFor(entryId: String, like: Parse): Parse? {
        val e = entry(entryId) ?: return null
        val mention = like.slots["mention"]?.let { m -> ZoneMention.entries.firstOrNull { it.name == m } }
        val zone = e.zone ?: resolveZone(e.intent, mention)
        return like.copy(intent = e.intent, zone = zone, needsZone = zonesByIntent.containsKey(e.intent) && zone == null,
            catalogueId = e.id, confirm = false, altId = null)
    }

    private fun withOriginalText(p: Parse, raw: String): Parse {
        val keep = setOf("body", "contact", "place", "query")
        if (p.slots.keys.none { it in keep }) return p
        return p.copy(slots = p.slots.mapValues { (k, v) -> if (k in keep) Text.recover(v, raw) else v })
    }

    /** Evaluation hook: parse while hiding one phrase of one entry from the index. */
    fun parseExcluding(entryId: String, phrase: String, text: String): Parse {
        excludedPhrase = entryId to phrase
        return try { parse(text) } finally { excludedPhrase = null }
    }

    fun entry(id: String?) = id?.let { byId[it] }

    companion object {
        const val THRESHOLD = 0.36
        /** Commands the rules handle that have no catalogue entry but need no slot, so the model may name them directly. */
        private val CAR_NOUNS = Regex("\\b(?:glass|windows?|windshield|windscreen|shisha|sheesha|fog|mist|seat|door|darwaza|ac|temperature|temp|wiper|mirror|boot|trunk|dikki|sunroof|headlights?)\\b|शीशा|शीशे|खिडकी|दरवाजा|सीट|वाइपर")
        /** From this certainty the trained model's reading is taken over the word rules'. */
        const val TRUST = 0.35
        private val LEAD_VERB = Regex("^(?:(?:please|can you|could you|gem) )*(?:turn on|switch on|turn off|switch off|open|close|shut|start|stop|fold|unfold|lock|unlock|enable|disable)(?= )", RegexOption.IGNORE_CASE)
        private val TAIL_VERB = Regex(" (?:(?:on|off|band|bandh|chalu|open|close|lock|unlock) (?:karo|kar do|kardo|kar dena|kijiye)|kholo|khol do|chalu|band|(?:चालू|बंद|ऑन|ऑफ|लॉक) (?:करो|कर दो|कर देना|कीजिए|कर दीजिए)|खोलो|खोल दो)(?: (?:please|na|yaar|ना|यार))*$", RegexOption.IGNORE_CASE)
        private val SAYS = Regex(" (?:on|off|up|down|open|close|shut|closed|turn|switch|start|stop|set|to|fold|unfold|lock|unlock|kholo|khol|band|chalu|karo|kar|high|low|max|full|more|less|neeche|upar|badhao|kam|ऊपर|नीचे|खोलो|खोल|बंद|चालू|ऑन|ऑफ|करो|कर|कम|बढ़ाओ|\\d+) ", RegexOption.IGNORE_CASE)
        /** Whole-sentence rules that read better than the model (they carry a name or a time). */
        private val WHOLE = setOf("ivi.eta", "ivi.read", "ivi.calendar", "ivi.where", "status.speed.get", "ivi.answer", "ivi.hangup", "ivi.recent_calls")
        private val NAMED = listOf("seat" to "seat.", "window" to "window.", "sunroof" to "body.sun", "door" to "body.door", "wiper" to "wiper.", "mirror" to "mirror.", "steering" to "steering.", "trunk" to "body.trunk", "frunk" to "body.frunk", "fan" to "hvac.")
        private val BARE = Regex("(?:(?:please|now|and|then|ab|ok|okay|just|gem|अब|प्लीज) )*(?:turn|switch|put|shut|close|open|stop|start|lock|unlock|keep|leave|play|pause) (?:it|this|that|them|these|those)(?: (?:on|off|up|down|open|closed|back|again|now|please|too|also))*|(?:(?:please|ab|ise|isko|usko|ye|इसे|इसको|अब) )*(?:band|chalu|khol|बंद|चालू|खोल)(?: (?:karo|kar|do|dena|करो|कर|दो|देना))*")
        private val OFF_WORDS = Regex(" (?:off|stop|close|shut|kill|cut|end|disable|remove|no|not|without|less|enough|band|bandh|bujha\\w*|hata\\w*|nahi|nahin|mat|rok\\w*|kam|बंद|बुझा\\S*|हटा\\S*|नहीं|मत|रोक\\S*|कम|ऑफ|ओफ) ")
        /** …and over a command frame of the grammar, which is precise about the phrasings it knows. */
        const val OVERRULE = 0.65
        val MODEL_ONLY = setOf("assistant.weather", "comfort.cold", "comfort.hot", "comfort.tired", "dialog.ask_help", "dialog.ask_off",
            "ivi.call_back", "ivi.recent_calls", "ivi.where", "media.like", "media.now_playing", "app.close", "app.home", "app.settings", "hvac.ac.get")
        val bundledModel: IntentModel? by lazy { Nlu::class.java.getResourceAsStream("/nlu/intent-model.bin")?.use { IntentModel.load(it) } }
        const val OOV_DF = 3.0
        /** Commands catalogued without per-window variants that still act on one window ("which window?"). */
        /** Slot commands that [Rules] extract themselves (place / contact). */
        val RULE_SLOTTED = setOf("ivi.destination", "ivi.call", "ivi.send")
        /** Catalogue commands that do the same thing as the grammar's (the grammar's version is kept). */
        val SAME_ACTION = setOf(setOf("washer.front.spray", "wiper.front.single"), setOf("note.reminder", "ivi.reminder"), setOf("window.lower", "window.open"), setOf("window.raise", "window.close"))
        val ZONE_LIKE = mapOf("window.lower" to "window.open", "window.raise" to "window.close")
        /** Below this, a car action is confirmed first ("Did you mean …?"). */
        const val ACT = 0.55
        /** Two different commands within this score of each other count as a tie … */
        const val MARGIN = 0.05
        /** … unless the winner is this sure. */
        const val SURE = 0.8
        /** With two or more unknown words, a match must be at least this good to count. */
        const val UNKNOWN_WORDS_MAX = 0.65
        /** Action and zone words decide between near-identical templates; template verbs carry little meaning. */
        val BOOST = mapOf(
            "on" to 1.8, "off" to 1.8, "lock" to 1.8, "unlock" to 1.8, "increase" to 1.6, "decrease" to 1.6,
            "up" to 1.6, "down" to 1.6, "front" to 2.0, "rear" to 2.0, "left" to 1.6, "right" to 1.6,
            "next" to 2.0, "previous" to 2.0, "again" to 1.6, "assistant" to 2.0, "tripa" to 2.0, "tripb" to 2.0,
            "set" to 0.5, "change" to 0.5, "show" to 0.9, "tell" to 0.9, "status" to 0.8,
            "reset" to 1.8, "demo" to 1.8, "source" to 1.8, "fill" to 1.4, "cng" to 1.8, "petrol" to 1.8, "diesel" to 1.6,
        )
        val COMPONENTS = setOf("door", "window", "ac", "fan", "seat", "light", "ambient", "temperature", "music", "mirror",
            "trunk", "frunk", "hood", "sunroof", "wiper", "heat", "headlight", "hazard", "steering", "glovebox", "flap",
            "volume", "defrost", "navigate", "call", "message", "massage", "ventilation", "charge", "lock", "unlock")
        val SEAT_AXES = setOf("front", "rear", "up", "down", "backrest", "lumbar", "headrest", "heat", "ventilation",
            "massage", "fold", "unfold", "tilt", "height", "#num", "memory", "cushion", "slide", "upright", "cool", "warm", "easy")
        private val PLACEHOLDER = Regex("\\{[^}]*\\}")
        fun stripPlaceholders(s: String) = if ('{' in s) PLACEHOLDER.replace(s, " ") else s // regex only when needed
        val JSON = Json { ignoreUnknownKeys = true }
        fun load(json: String, steering: SteeringSide = SteeringSide.RHD) = Nlu(JSON.decodeFromString(CatFile.serializer(), json), steering)
    }
}

/** Words that name a finer control than the grammar's frames cover. */
private val SPECIFIC = setOf("rear", "interval", "intermittent", "single", "once", "footwell", "roof", "dash", "dashboard", "puddle", "welcome",
    "drl", "daytime", "auto", "automatic", "automatically", "follow", "show", "sync", "speech", "voice", "connector", "cable", "plug",
    "walkaway", "walk", "approach", "tailgate", "shade", "sunshade", "blind", "cargo", "reading", "read", "percent", "%", "half", "aadha",
    "aadhi", "quarter", "stop", "recline", "fold", "unfold", "slide", "vents", "eco", "keep", "carwash", "wash", "theme", "custom",
    "brightness", "dim", "cost", "eta", "power", "voltage", "current", "kw", "trip", "reset", "mode", "max", "maximum", "seek", "artist",
    "album", "timer", "if", "when", "repeat", "again", "undo", "level", "door", "doors", "hood", "bonnet", "service", "due",
    "brake", "parking", "spray", "fluid", "fresh", "assistant", "gem", "fuel", "cng", "petrol", "diesel", "hybrid", "range", "battery")
