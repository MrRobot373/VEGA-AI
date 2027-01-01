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
    @Synchronized fun parse(text0: String): Parse {
        val text = if (MESSAGING.containsMatchIn(text0)) text0 else KARKE.replace(text0) { if (it.value.contains("क")) " करो और " else " karo aur " }
        val n = Normalizer.normalize(text)
        // "No music please", "I don't want the AC", "पंखा नहीं चाहिए": off, never on.
        Rules.unwanted(n)?.let { off -> val p = Normalizer.normalize(off).let { audit(it, off, parseWords(it, off)) }
            if (OFF.containsMatchIn(p.intent) || p.intent == "hvac.fan.set") return p.copy(text = if (p.intent == "hvac.fan.set") off else text, lang = n.lang, confirm = false) }
        return sensible(n, text, named(n, text, audit(n, text, parseWords(n, text).let { p -> if (refused(n, p)) Parse("dialog.negated", confidence = 0.95, source = "grammar", lang = n.lang, text = text, quantities = n.quantities) else p })))
    }
    private val MYSELF = Regex("\\bi'?ll (?:\\w+ ){1,5}myself\\b|\\bmain khud\\b|मैं खुद", RegexOption.IGNORE_CASE)
    private fun notWanted(intent: String): String? = when {
        intent.startsWith("wiper.") && !intent.endsWith(".off") && !intent.endsWith(".set") -> intent.substringBeforeLast('.') + ".off"
        intent.endsWith(".on") -> (intent.removeSuffix("on") + "off").takeIf { off -> entries.any { it.intent == off } }
        intent == "media.play" || intent == "media.resume" -> "media.pause"
        else -> null
    }
    /** "Mirror mat modo": a no is a no, also with a verb that no rule knows. ([audit] then sees whether something else is asked for.) */
    private fun refused(n: Normalized, p: Parse): Boolean = !p.isUnknown && !p.isCompound && p.source != "rules" && ACTS.containsMatchIn(p.intent) && DONT.containsMatchIn(" " + Text.fold(n.raw).lowercase().replace('’', '\'') + " ")
    private val DONT = Regex(" (?:don'?t|do not|never) (?!like|know|care|mind|feel|hear|see|understand|want|need|have|think|remember|forget|let|you|we)\\w+| mat (?!le )\\w+| मत \\S+")
    private fun sensible(n: Normalized, text: String, p: Parse): Parse {
        if (p.isUnknown || p.isCompound) return p
        // "It's daytime, no need for headlights", "the rain stopped, no more wipers": never on.
        val alone = MYSELF.containsMatchIn(Text.fold(text)) && Regex("\\.auto\\w*\\.on$").containsMatchIn(p.intent)
        if (alone || NOT_WANTED.containsMatchIn(Text.fold(n.raw))) notWanted(p.intent)?.let { off -> return fromModel(IntentModel.Guess(off, maxOf(p.confidence, 0.8), null, 0.0), n, text)?.copy(confirm = false) ?: p }
        if (p.intent.startsWith("media.content.") && p.slots["kind"].let { it == null || it == "song" } && !Names.title(p.slots["query"], 4)) return p.copy(intent = "media.play", slots = emptyMap(), confidence = 0.8, source = "names")
        if (p.source == "rules" && p.intent != "media.volume.set") return p
        if (Sense.nothingToDoWith(p.intent, text)) return model?.classify(n)?.takeIf { it.label != p.intent && it.p >= TRUST && !it.label.startsWith("_") }?.let { take(it, n, text) } ?: p
        val i = Sense.instead(p.intent, text) ?: return p
        return fromModel(IntentModel.Guess(i, maxOf(p.confidence, 0.8), null, 0.0), n, text)?.copy(confirm = false) ?: p
    }

    /**
     * A song or a place whose name is still missing (or never looked for): [Names] takes it out of the sentence. The
     * model's several readings of the same kind count together: song .24, artist .20 and search .15 are one "play this".
     */
    private fun named(n: Normalized, text: String, p: Parse): Parse {
        val m = model ?: return p
        if (p.isCompound || p.intent.startsWith("dialog.") || "body" in p.slots || "contact" in p.slots || "provider" in p.slots && "query" in p.slots) return p
        val rank = m.rank(n, 12)
        fun sum(of: (String) -> Boolean) = rank.filter { of(it.first) }.sumOf { it.second }
        val here = p.intent.startsWith("media.content.") || p.intent in PLACED
        fun made(intent: String, slots: Map<String, String>) = Parse(intent, confidence = maxOf(p.confidence, 0.8), source = "names", lang = n.lang, text = text, quantities = n.quantities, slots = slots)
        if (p.intent in PLACED && (p.slots["place"]?.let { Names.noPlace(it) } ?: Names.noPlaceIn(text))) return Parse(Parse.UNKNOWN, confidence = 0.0, source = "names", lang = n.lang, text = text)
        // The rules' place, better cut out: "is there a decathlon", "reliance digital kahan hai", any bank instead of HDFC.
        if (p.intent == "ivi.destination" || p.intent == "ivi.route") p.slots["place"]?.let { old ->
            Names.place(text)?.takeIf { it.length >= 4 && it.length < old.length && old.contains(it, ignoreCase = true) && Rules.placeKind(it) == null }?.let { return p.copy(slots = p.slots + ("place" to it)) }
            return p.copy(slots = p.slots + ("place" to Names.tidy(old))) }
        if (p.intent == "ivi.nearby" || p.intent == "ivi.food") {
            val old = p.slots["place"]; val x = Names.place(text) ?: return if (old != null) p.copy(slots = p.slots + ("place" to Names.tidy(old))) else p
            if (Names.CUISINE.matches(x) && Rules.placeKind(x) == null || old != null && x != old && (old.contains(x, ignoreCase = true) && x.length >= 4 || Names.BRANDED.matches(x))) return made("ivi.nearby", mapOf("place" to x))
            if (p.intent == "ivi.food") return p
            if (old != null) return p.copy(slots = p.slots + ("place" to Names.tidy(old)))
        }
        // The model is sure that it is about music, or "play … by …" says so: "play red light by …" is no lamp.
        if (!p.intent.startsWith("media.") && (sum { it.startsWith("media.content.") } >= 0.5 || Regex("^(?:(?:please|can you|could you)\\s+)*play .+ by .+", RegexOption.IGNORE_CASE).containsMatchIn(text)))
            Names.title(text)?.let { return made("media.content.song", mapOf("query" to it, "kind" to "song")) }
        if (!here && !p.isUnknown && !p.confirm && p.confidence >= 0.6) return p
        // The model isn't sure, but the sentence says it outright: "can we listen to …", "raste mein … par rukna hai".
        val (top, sure) = rank.firstOrNull() ?: return p
        if (p.isUnknown && (p.slots["kind"] == null && sure < 0.6 || p.slots["kind"] in setOf(IntentModel.CHATTER, IntentModel.MANUAL) && sure < 0.8 && (Names.takeMe(text) || Names.listening(text) && sum { it.startsWith("media.") } >= 0.05))) {
            if (Names.listening(text) && sum { it.startsWith("media.") } >= 0.1 && (n.tokens.none { it in CAR_WORDS } || " by " in text)) Names.title(text)?.let { return made("media.content.song", mapOf("query" to it, "kind" to "song")) }
            if (Names.going(text) && n.tokens.none { it in CAR_WORDS } && (top in PLACED || top.startsWith("_") || sum { it in PLACED } >= 0.05)) Names.place(text)?.let { x ->
                return Rules.placeKind(x)?.copy(confidence = 0.8, source = "names", lang = n.lang, text = text) ?: made(if (Names.aStop(text)) "ivi.add_stop" else "ivi.destination", mapOf("place" to x)) }
        }
        if (p.intent.startsWith("media.content.") || p.intent !in PLACED && sum { it.startsWith("media.content.") || it == "media.provider.play" } >= 0.35) {
            val q = Names.title(text) ?: return p
            val old = p.slots["query"]
            if (old != null && old.length <= q.length) return p
            val kind = p.slots["kind"] ?: if (rank.firstOrNull { it.first.startsWith("media.content.") }?.first == "media.content.album") "album" else "song"
            return Parse(if (p.intent.startsWith("media.content.")) p.intent else "media.content.song", confidence = maxOf(p.confidence, 0.8), source = "names", lang = n.lang, text = text, quantities = n.quantities,
                slots = p.slots - "missing" + mapOf("query" to q, "kind" to kind))
        }
        if (p.intent in PLACED && "place" !in p.slots || p.intent !in PLACED && sum { it in PLACED } >= 0.5) {
            val where = Names.place(text) ?: return p
            Rules.placeKind(where)?.let { return it.copy(confidence = 0.8, source = "names", lang = n.lang, text = text) }
            val intent = when { Names.aStop(text) -> "ivi.add_stop"; Names.anyOfThem(text) -> "ivi.nearby"; else -> "ivi.destination" }
            return Parse(intent, confidence = maxOf(p.confidence, 0.8), source = "names", lang = n.lang, text = text, quantities = n.quantities, slots = p.slots - "missing" + ("place" to where))
        }
        return p
    }
    private val CAR_WORDS = setOf("ac", "fan", "wiper", "light", "heat", "seat", "door", "window", "headlight", "hazard", "indicator", "defrost", "sunroof", "trunk", "climate", "horn", "engine", "mirror", "volume", "brightness", "temperature", "mode", "screen", "gear")
    private val PLACED = setOf("ivi.destination", "ivi.nearby", "ivi.add_stop", "ivi.route")

    /** Two answers to the same wish: "stuffy in here" is fresh air or a cooler cabin, and either will do. */
    private fun related(a: String, b: String): Boolean = field(a) == field(b)
    private fun field(i: String) = i.substringBefore('.').let { if (it == "comfort") "hvac" else it }
    /** Readings that move or change something. */
    private val ACTS = Regex("^(?:body|window|seat|mirror|light|cabin|hvac|steering|wiper|washer|media\\.(?!now|content)|ev|security)\\.(?!.*\\.get$)")
    private val NOES = Regex("\\.(?:off|close|stop|pause|mute|lock|reject|hangup|volume_down|fan_down|fan_off)$|recirc\\.on$")
    private val TEMPERATURE = Regex("\\b(?:temperature|temp|celsius|degrees?)\\b|तापमान|टेम्परेचर|टेंपरेचर|डिग्री|सेल्सियस", RegexOption.IGNORE_CASE)
    private val MONEY = Regex("\\b(?:rupees?|rs|paise|paisa|money|bucks|phonepe|phone pe|gpay|google pay|paytm|upi)\\b|रुपये|रुपए|पैसे|₹", RegexOption.IGNORE_CASE)
    private val CHARGING = Regex("\\b(?:charg\\w*|battery|percent)\\b|%|चार्ज|बैटरी|प्रतिशत|परसेंट", RegexOption.IGNORE_CASE)
    private val JOINED = Regex("\\b(?:and|aur|then|phir|also|plus|bhi)\\b|[+&]|और|फिर|भी", RegexOption.IGNORE_CASE)
    /** Something that is happening, told as the reason for a request. */
    private val GOING_ON = Regex("\\b(?:is|are|am|'s|'re|raha|rahi|rahe|hai|hain|still)\\b|रहा|रही|रहे|है|हैं", RegexOption.IGNORE_CASE)
    private val LATER_ON = Regex("\\b(?:baad mein|bad mein|kar(?:unga|ungi|enge)|i'?ll|i will|we'?ll|later)\\b|बाद में|कर(?:ूँगा|ूंगा|ूँगी|ूंगी|ेंगे)", RegexOption.IGNORE_CASE)
    private val NO_THING = setOf("set", "make", "at", "on", "degree", "degrees", "number", "level", "no", "not", "rakho", "rakh", "par", "pe", "just")
    private val OPPOSITES = listOf(".on" to ".off", ".open" to ".close", ".lock" to ".unlock", ".fold" to ".unfold", ".raise" to ".lower")
    /** What the car does of its own accord: "don't …" switches it off (or, for the climate while parked, keeps it on). */
    private val BY_ITSELF = Regex("ev\\.(?:amps|limit)\\.set|body\\.(?:auto_lock|approach_unlock|walkaway_lock|handle_present)\\.off|light\\.(?:auto_high|auto_headlights|welcome|follow_home|drl|puddle)\\.off|cabin\\.light\\.(?:music|voice)_sync\\.off|" +
        "hvac\\.(?:precondition|sync|auto|eco_climate)\\.off|mirror\\.auto_dim\\.off|ice\\.auto_stop\\.off|ev\\.(?:schedule|precondition)\\.off|security\\.(?:keep_climate|privacy)\\.(?:on|off)|ivi\\.avoid_tolls")
    private val NEGATED_PART = Regex("\\b(?:please )?(?:don'?t|do not|never|no need to)\\s+\\S+(?:\\s+\\S+){0,5}?(?=\\s*[,.;]|\\s+(?:so|just|but|and|only|instead)\\b|$)|(?:\\S+\\s+)?(?:\\bmat\\b|मत)\\s+\\S+", RegexOption.IGNORE_CASE)
    private val OFF = Regex("(?:\\.off|\\.pause|\\.stop|fan_off)$")

    /**
     * Who is right when the word rules and the trained model read a sentence differently? Measured on 6,000 sentences of
     * a kind the model had never seen: where the two disagree, the model is right far more often than the rules from
     * about 40% certainty up (72% against 9 to 13%). So the model decides, a little later than that where a wrong turn
     * costs more, and the rules keep what only they can do: names, places, songs and numbers, and the sentences the
     * model isn't sure about. A sentence it takes for ordinary talk ("my brother's new car has a big sunroof") does
     * nothing, whatever words it contains.
     */
    private fun audit(n: Normalized, text: String, p: Parse): Parse {
        val m = model ?: return p
        if (p.isUnknown || n.tokens.isEmpty() || p.source.startsWith("model") || p.source.startsWith("retrieval") || p.intent.startsWith("note.") || p.intent == "ivi.sos") return p
        // Small talk, "when do we arrive", "read my messages": whole-sentence patterns, right whenever they match.
        if (p.source == "rule" && (p.intent.startsWith("assistant.") || p.intent in WHOLE)) return p
        // "Whatsapp Rahul call me back": the call is what the message says.
        if (p.intent == "ivi.send" && "body" in p.slots && "contact" in p.slots && Regex("^(?:please )?(?:whatsapp|message|text|msg|sms|tell|send)\\b|\\bko (?:whatsapp|message|text|msg|sms|bol\\w*)\\b|को (?:whatsapp|व्हाट्सएप|मैसेज|message|बोल)", RegexOption.IGNORE_CASE).containsMatchIn(n.raw) && !MONEY.containsMatchIn(n.raw)) return p
        val g = m.classify(n)
        if (g.label == p.intent || setOf(g.label, p.intent) in SAME_ACTION) return if (p.confirm && g.label == p.intent && g.p >= 0.6) p.copy(confirm = false, altId = null, confidence = maxOf(p.confidence, g.p)) else p
        val rank = m.rank(n, 12); val mine = rank.filter { it.first == p.intent || setOf(it.first, p.intent) in SAME_ACTION }.sumOf { it.second }
        if (p.source == "rules") return if (g.p >= SAYS_TALK && mine < 0.1 && !p.isCompound && g.label.startsWith("_")) aside(g, n, text) else p
        // "Mom ko call mat karna": a no is a no. The model may only turn it into something that is itself a no.
        if (p.intent.startsWith("dialog.ask_")) return p // the sentence itself leaves the value open
        // Unless the "no" is about something else ("itna shor mat maar, sound band kar de"): what is left must say it alone.
        if (p.intent == "dialog.negated") {
            // "Don't lock the doors by yourself", "AC band mat karna, main abhi aaya": the no is the setting itself.
            if (g.p >= 0.5 && isSetting(g.label, text)) return take(g, n, text) ?: p
            // "Don't lock the car when I walk away": the model may hear the feature and miss the no.
            if (g.p >= 0.4 && g.label.endsWith(".on") && isSetting(g.label.removeSuffix("on") + "off", text)) return take(g.copy(label = g.label.removeSuffix("on") + "off", second = null), n, text) ?: p
            val rest = NEGATED_PART.replace(text, " ").trim(' ', ',', '.')
            // "It may rain tomorrow, don't run the wipers now": the very thing that is not wanted.
            if (!NOES.containsMatchIn(g.label) && NEGATED_PART.findAll(text).any { m -> Normalizer.normalize(m.value).tokens.any { it in COMPONENTS && it in vocab(g.label) } }) return p
            if (g.p < 0.4 || rest == text.trim() || rest.split(Regex("\\s+")).size < 3) return p
            // Nothing is opened or unlocked on such a reading ("darwaza mat kholo, bachche hain").
            if (!NOES.containsMatchIn(g.label) && (g.p < 0.55 || g.label.startsWith("_") || Regex("^(?:body|window|ivi|ice|ev)\\.").containsMatchIn(g.label))) return p
            return if (m.classify(Normalizer.normalize(rest)).let { it.label == g.label && it.p >= if (NOES.containsMatchIn(g.label)) 0.4 else 0.6 }) take(g, n, text) ?: p else p
        }
        // "The trunk of that tree is huge": a part is named, nothing is asked for, and the model hears talk.
        if (p.source == "grammar" && g.label.startsWith("_") && g.p >= 0.3 && ACTS.containsMatchIn(p.intent) && n.light.trim().split(' ').size >= 5 && !asks(n.light)) return aside(g, n, text)
        when (g.label) {
            IntentModel.CHATTER -> return if (g.p >= 0.45) aside(g, n, text) else p
            IntentModel.CONTEXT -> return if (g.p >= 0.65 && (p.intent.startsWith("media.content.") || p.intent == "ivi.destination" || p.intent == "ivi.call")) aside(g, n, text) else p
            // "Fuel kitne litre bacha hai" is about this tank now, not about fuel in general.
            IntentModel.MANUAL -> if (p.intent.endsWith(".get") && Regex("\\b(?:kitn[aei]|bach[aie]|left|remaining|right now|abhi)\\b|कितन[ाीे]|बच[ाीे]|अभी").containsMatchIn(n.light)) return p
        }
        when (g.label) {
            IntentModel.MANUAL, IntentModel.OUT_OF_SCOPE -> return if (g.p >= 0.6 && !p.isCompound) aside(g, n, text) else p
        }
        if (p.isCompound) {
            // "The boot light is still on, switch it off" is one wish. Two commands that undo each other were never meant,
            // and where the whole sentence is clearly something else, its halves were misread.
            // "Poori heating chala do, bahut thand hai": the cold is the reason.
            p.parts.filterNot { it.intent.startsWith("comfort.") }.let { if (it.size == 1 && it[0].intent.startsWith("hvac.")) return it[0].copy(lang = n.lang, text = text) }
            // "The back glass is dirty, throw some water": the whole names the glass that its second half leaves open.
            if (g.p >= 0.5 && p.parts.any { it.intent != g.label && it.intent.replace("front", "rear") == g.label }) return take(g, n, text) ?: p
            // "Gaana rok do, baad mein resume karunga": what the driver means to do later is not an order.
            p.parts.filterNot { LATER_ON.containsMatchIn(it.text) }.let { if (it.size == 1) return it[0].copy(lang = n.lang, text = text) }
            val parts = p.parts.map { it.intent }
            // No "and" between them, and the model hears only one of the two: the other half was the reason for it.
            if (g.p >= 0.9 && g.label in parts && p.parts.size == 2 && !JOINED.containsMatchIn(text)) return take(g, n, text) ?: p
            if (g.p >= 0.8 && g.label in parts && p.parts.size == 2 && !JOINED.containsMatchIn(text) && p.parts.any { it.intent != g.label && GOING_ON.containsMatchIn(it.text) }) return take(g, n, text) ?: p
            val against = p.parts.any { a -> p.parts.any { b -> a.zone == b.zone && OPPOSITES.any { (x, y) -> a.intent.endsWith(x) && a.intent.removeSuffix(x) + y == b.intent } } }
            return if (!g.label.startsWith("_") && !g.label.startsWith("routine.") && (against && g.p >= 0.35 || g.p >= (if (JOINED.containsMatchIn(text)) 0.85 else 0.55) && g.label !in parts && parts.none { it.startsWith("light.") && g.label.startsWith("light.") && it.substringAfterLast('.') == g.label.substringAfterLast('.') })) take(g, n, text) ?: p else p
        }
        val named = p.slots.any { (k, v) -> k !in setOf("mention", "level") && v.isNotBlank() }
        if (named && (area(g.label) == area(p.intent) || p.intent.startsWith("media.") && g.label.startsWith("media.")) && !(p.intent.startsWith("media.content.") && !g.label.startsWith("media.content.") && g.p >= SONG_IS_COMMAND)) return p
        // "Set to 16": no word says of what, so the number alone decides, as the rules read it.
        if (n.tokens.all { it in Grammar.FILLER || it in NO_THING || it.startsWith("#") || it.first().isDigit() }) return p
        // A limit is the battery's only when charging is talked about.
        if (g.label == "ev.limit.set" && !CHARGING.containsMatchIn(n.light)) return p
        // "Seat thandi karo" cools the seat; "seat thandi hai" complains that it is cold. The verb decides, not the model.
        if (p.intent == "seat.vent.on" && g.label == "seat.heat.on" && Regex("(?:thand[aie]|cool|ठंड[ाीे]) (?:kar|do\\b|कर|दो)").containsMatchIn(n.light)) return p
        // "It's raining outside" is said for the wipers; the forecast is asked for.
        if (p.intent == "wiper.front.auto" && g.label == "assistant.weather" && !Regex("\\b(?:will|weather|forecast|today|tomorrow|kal|aaj|kya|mausam|hogi|hoga)\\b|मौसम|क्या|होगी|कल|आज").containsMatchIn(n.light)) return p
        // The model's command is the finer one, and the sentence says the finer word: "sliding door", "door light", "rear wiper".
        val finer = !named && n.tokens.any { (it in SPECIFIC && it in vocab(g.label) || it in FINER && vocab(g.label).any { v -> v == it || v.length >= 5 && it.length >= 5 && v.take(4) == it.take(4) }) && it !in vocab(p.intent) }
        if (finer && g.p >= OVER_A_COARSER) return take(g, n, text) ?: p
        // The sentence names the part the rules act on ("max seat heat"): it is about that part.
        if (NAMED.any { (word, a) -> word in n.tokens && p.intent.startsWith(a) && !g.label.startsWith(a) } && g.p < 0.93) return p
        // A name or a place the rules pulled out is worth something: it takes more to overrule them.
        // A command that still lacks its name or place ("where to?") is no better than one that is complete.
        if (g.label in needsSlot && p.intent !in needsSlot && g.p < 0.85) return p
        // "How far is the airport": the rules have the place, the model's "distance" would lose it.
        if ("place" in p.slots && g.label.startsWith("ivi.") && g.label !in setOf("ivi.send", "ivi.call", "ivi.sos", "ivi.share_location")) return p
        val need = if (named) OVER_A_NAME else if (mine >= 0.1) OVER_A_SHARED_VIEW else OVER_THE_RULES
        if (g.p >= need) return take(g, n, text) ?: p
        // The model finds the rules' reading next to impossible, without being sure of another: they are right in under a
        // third of such sentences and do something else as often. A question is better than a guess.
        if (mine < 0.05 && !named && p.source in setOf("grammar", "rule") && n.tokens.size >= 4 && !p.confirm && ACTS.containsMatchIn(p.intent) && !related(g.label, p.intent))
            return p.copy(confirm = true, confidence = 0.45, altId = g.label.takeIf { !it.startsWith("_") && g.p >= 0.12 }?.let { l -> entries.firstOrNull { it.intent == l }?.id })
        return p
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
        if (g.label.startsWith("security.keep_climate.") && !Regex("\\b(?:keep|leave|stay|park\\w*|away|rakh\\w*|chhod\\w*|rehne|rahne|jab tak|dog|pet|jaane ke baad|mat|don'?t|don t|back in|ja rah[aei])\\b|रख|पार्क|रहने|जाने के बाद|मत|जा रह").containsMatchIn(n.light)) return g.copy(label = g.label.replace("security.keep_climate", "hvac.climate"), second = null)
        if (g.label == "seat.memory.recall" && !Regex("\\b(?:saved|save (?:ki|kiya|kari|ki hui)|(?:i|we) (?:stored|set))\\b|सेव (?:की|किया|करी)").containsMatchIn(n.light) && Regex("\\b(?:save|store|remember|yaad rakh\\w*)\\b|सेव|याद रख").containsMatchIn(n.light)) return g.copy(label = "seat.memory.save", second = null)
        // Two names for one thing ("fresh air" and "recirculation off"): together they are sure.
        TWINS.firstOrNull { g.second != null && g.label in it && g.second in it }?.let { return settle(g.copy(p = g.p + g.p2, second = null, p2 = 0.0), n) }
        // On or off of the same thing: the words say which, there is nothing to ask.
        if (g.second != null && g.label.substringBeforeLast('.') == g.second.substringBeforeLast('.') && setOf(g.label.substringAfterLast('.'), g.second.substringAfterLast('.')) == setOf("on", "off")) {
            val off = OFF_WORDS.containsMatchIn(" " + n.light + " "); val on = Regex("\\b(?:on|chalu|chaloo|start|activate|enable|laga\\w*|jala\\w*)\\b|चालू|ऑन|लगा|जला", RegexOption.IGNORE_CASE).containsMatchIn(n.light)
            if (off != on) return g.copy(label = g.label.substringBeforeLast('.') + if (off) ".off" else ".on", p = g.p + g.p2, second = null, p2 = 0.0)
        }
        // "Band karo music" stops the music, "awaaz band karo" the sound; there is nothing to ask.
        if (setOf(g.label, g.second) == setOf("media.pause", "media.mute")) return g.copy(label = if (Regex("\\b(?:music|songs?|gaan[aei]|gan[ae]|track|playback)\\b|गान|गाने|म्यूज़?िक|संगीत").containsMatchIn(n.light) && !Regex("\\b(?:mute|sound|awaa?z|volume)\\b|आवाज़?|म्यूट").containsMatchIn(n.light)) "media.pause" else "media.mute", p = g.p + g.p2, second = null)
        // Open a little or open: either lets the air in, and the words for "a little" are read below.
        if (g.label.startsWith("window.") && g.second?.startsWith("window.") == true && !g.label.endsWith("close") && g.second?.endsWith("close") != true) return g.copy(label = if (A_CRACK.containsMatchIn(n.light)) "window.vent" else if (g.label == "window.vent" && !Regex("\\b(?:gap|air|hawa|vent\\w*)\\b|हवा").containsMatchIn(n.light)) g.second!! else g.label, p = g.p + g.p2, second = null)
        // "I don't want the daytime lights on", "no need to warm up the battery any more": off.
        if (g.label.endsWith(".on") && NOT_WANTED.containsMatchIn(Text.fold(n.raw)) && entries.any { it.intent == g.label.removeSuffix("on") + "off" }) return g.copy(label = g.label.removeSuffix("on") + "off", second = null)
        // "It's too warm", "seat heat is too much": a complaint wants the opposite of what it names.
        COMPLAINTS.firstOrNull { (words, wrong) -> g.label in wrong && words.containsMatchIn(n.light) }?.let { return g.copy(label = it.second.getValue(g.label), second = null) }
        val q = n.quantities.firstOrNull { it.value in 15.0..30.0 } ?: n.quantities.firstOrNull()
        if (g.label in setOf("hvac.relative.cooler", "hvac.relative.warmer", "hvac.ac.on", "comfort.hot", "comfort.cold", "hvac.climate.on") && q != null && q.value in 15.0..30.0 && (q.unit == "degree" || q.unit == null || q.unit == "number"))
            return g.copy(label = "hvac.temp.set", second = null)
        // "Driver temperature 100, set it within the limit": a number with it is a setting, and no charge limit.
        if (q != null && (g.label in setOf("hvac.actual_temp.get", "hvac.temp.set") || g.label == "ev.limit.set" && !CHARGING.containsMatchIn(n.light) && TEMPERATURE.containsMatchIn(n.light)) && TEMPERATURE.containsMatchIn(n.light) && n.tokens.none { it in setOf("seat", "mirror", "steering", "cushion", "backrest", "vent", "window") } && !Regex("गद्द|\\bgadd").containsMatchIn(n.light)) return g.copy(label = "hvac.temp.set", p = maxOf(g.p, 0.6), second = null)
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
    /** The model's own first choices with their probabilities, for the evaluation scripts. */
    fun modelTop(text: String, k: Int = 3): String = model?.rank(Normalizer.normalize(text), k)?.joinToString(" ") { "${it.first}=${"%.3f".format(it.second)}" } ?: ""
    /** What the car does of its own accord, or a limit: "don't …" is how these are set. */
    fun isSetting(label: String, text: String): Boolean = BY_ITSELF.matches(label) && when (label) {
        // "Don't turn the AC off, I'll be back" keeps it on; "don't turn on the AC yet" and "don't change the temperature" are plain noes.
        "security.keep_climate.on" -> Regex("\\b(?:off|band|bandh|stop|rok\\w*)\\b|बंद|रोक", RegexOption.IGNORE_CASE).containsMatchIn(text)
        // "Don't lock the car" is just that; "don't lock it by yourself", "… when I walk off" is the setting.
        "body.auto_lock.off", "body.walkaway_lock.off", "body.approach_unlock.off" -> Sense.fromNowOn(text)
        "hvac.sync.off", "hvac.auto.off" -> Regex("\\b(?:sync\\w*|auto\\w*|same|link\\w*|separate|alag|khud|apne aap|itself|yourself)\\b|सिंक|अलग|खुद|अपने आप|ऑटो", RegexOption.IGNORE_CASE).containsMatchIn(text)
        else -> true
    }
    /** Some word in [text] says what to do; a part that is only named ("jisme sunroof hai") asks for nothing. */
    fun asks(text: String): Boolean = SAYS.containsMatchIn(" " + Text.fold(text).lowercase() + " ") || WANTS.containsMatchIn(text)
    /** The model's own reading of [text], a command or a kind of talk, with its probability. */
    fun top(text: String): Pair<String, Double>? = model?.classify(Normalizer.normalize(text))?.let { it.label to it.p }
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
    internal val modelRuns: Int get() = model?.runs ?: 0
    fun sure(p: Parse): Double = model?.rank(Normalizer.normalize(p.text), 6)?.let { r -> r.filter { it.first == p.intent || setOf(it.first, p.intent) in SAME_ACTION }.sumOf { it.second } } ?: 1.0

    /** Do the word rules and the model read [p] the same way, or is the model alone very sure? */
    fun agreed(p: Parse): Boolean = model?.classify(Normalizer.normalize(p.text))?.let { g -> (g.label == p.intent || setOf(g.label, p.intent) in SAME_ACTION || area(g.label) == area(p.intent) && g.label.substringAfterLast('.') == p.intent.substringAfterLast('.')) && (g.p >= 0.75 || p.source in setOf("grammar", "rule", "rules", "retrieval+model") && g.p >= 0.3) } ?: true

    /**
     * How much sense [text] makes to Gem, 0 to 1: used to pick between what several recognisers (or one recogniser's
     * several guesses) heard. A sentence Gem can act on or answer beats one it can't place.
     */
    fun sense(text: String): Double = sense(text, parse(text))
    private fun sense(text: String, p: Parse): Double {
        val g = model?.classify(Normalizer.normalize(text))
        return when {
            !p.isUnknown && !p.confirm -> 0.5 + 0.5 * maxOf(p.confidence.coerceAtMost(1.0), g?.p ?: 0.0)
            !p.isUnknown -> 0.45
            p.slots["kind"] != null -> 0.2 + 0.2 * (g?.p ?: 0.0)
            else -> 0.6 * (g?.p ?: 0.0)
        }
    }

    /** One reading of what was said: how much sense it makes, what it asks for, and what else the model hears in it. */
    class Reading(val sense: Double, val intent: String, val sure: Boolean, private val top: Map<String, Double>) {
        /** How far this reading backs [other]'s: 1 when it asks for the same. */
        fun backs(other: Reading): Double = if (sure && intent == other.intent && intent != Parse.UNKNOWN) 1.0 else top[other.intent] ?: 0.0
    }
    fun reading(text: String): Reading {
        val p = parse(text)
        return Reading(sense(text, p), p.intent, !p.isUnknown && !p.confirm, model?.rank(Normalizer.normalize(text), 6).orEmpty().toMap())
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
        val parts = n.raw.split(Regex("\\s*,\\s*(?:and\\s+|aur\\s+|और\\s+)?|\\s+(?:and then|and|aur|और|then|phir(?! se\\b)|फिर(?! से))\\s+", RegexOption.IGNORE_CASE)).map { it.trim() }.filter { it.isNotBlank() }
        if (Regex("^(?:it'?s|it is|i'?m|i am|we'?re|there'?s|that'?s)\\b", RegexOption.IGNORE_CASE).containsMatchIn(parts.firstOrNull() ?: "")) return null
        if (parts.size !in 2..4 || parts.any { it.split(Regex("\\s+")).size > 6 } || Regex("\\b(?:call|message|text|send|tell|remind|note|play|navigate|bolo|bhejo)\\b|कॉल|मैसेज|भेज", RegexOption.IGNORE_CASE).containsMatchIn(n.raw)) return null
        val norm = parts.map { Normalizer.normalize(it) }
        fun part(x: Normalized) = x.tokens.filter { it in COMPONENTS }.toSet()
        val lead = LEAD_VERB.find(parts.first())?.value?.trim(); val tail = TAIL_VERB.find(parts.last())?.value?.trim()
        fun says(p: String) = SAYS.containsMatchIn(" $p ")
        val own = Regex("\\b(?:washer|spray|camera|radio|video|horn|charger|screen|display|blind|sunshade|roof)\\b|वॉशर|कैमरा|रेडियो|हॉर्न", RegexOption.IGNORE_CASE)   // things that can't be "the same part, other one"
        val firstPart = norm.first().tokens.firstOrNull { it in COMPONENTS && it !in setOf("driver", "passenger", "front", "rear", "left", "right", "all") }
        // "Passenger aur peeche ki windows khol do": the first names no part at all, so it is the last one's.
        val part0 = firstPart ?: norm.last().tokens.firstOrNull { it in COMPONENTS && it !in setOf("driver", "passenger", "front", "rear", "left", "right", "all") }.takeIf { norm.first().tokens.isNotEmpty() && norm.first().tokens.all { it in setOf("driver", "passenger", "front", "rear", "left", "right") || it in Grammar.FILLER } }
        var borrowed = false
        val full = parts.mapIndexed { i, p ->
            var s = p
            if (part(norm[i]).none { it !in setOf("driver", "passenger", "front", "rear", "left", "right", "all") } && part0 != null && !own.containsMatchIn(p)) { s = "$s $part0"; borrowed = true }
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
                Regex("\\s(?:and|aur|और|then|and then|phir(?! se\\b)|फिर(?! से))\\s").containsMatchIn(n.light) }?.let {
            val pieces = n.light.split(Regex("\\s+(?:and then|and|aur|और|then|phir(?! se\\b)|फिर(?! से))\\s+")).filter { p -> p.isNotBlank() }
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

    /** "Mere side ka gate", "mujhe utarna hai", "the driver's side door": the driver is the one talking. */
    private val MY_DOOR = Regex("\\b(?:my|mere|mera|meri|driver'?s?|mujhe (?:utarna|bahar)|i(?: want| need|'d like)? to get out|let me out)\\b|मेरे|मेरा|मेरी|मुझे (?:उतरना|बाहर)|ड्राइवर", RegexOption.IGNORE_CASE)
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
        if (g.zone == null && g.intent.startsWith("body.door.") && MY_DOOR.containsMatchIn(n.light)) g = g.copy(zone = "driver")
        if (g.zone == null && g.intent.startsWith("body.door.") && side != ZoneMention.LEFT && side != ZoneMention.RIGHT) g = g.copy(needsZone = true) // "which door?" is the brain's question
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
    private fun consult(n: Normalized, text: String, r0: Parse): Parse {
        // "Limit tak hi sahi" is no charge limit unless charging is talked about.
        val r = if (r0.intent == "ev.limit.set" && !CHARGING.containsMatchIn(n.light)) Parse(Parse.UNKNOWN, lang = n.lang, text = text, quantities = n.quantities) else r0
        val m = model ?: return r
        if (n.tokens.isEmpty() || r.intent == "dialog.ask_seat") return r
        // "Turn it off", "close that": what "it" is comes from the conversation, never from the model.
        if (BARE.matches(n.light.trim())) return unsure(r, n, text)
        val g = settle(m.classify(n), n)
        if (g.label == "ev.limit.set" && !CHARGING.containsMatchIn(n.light)) return unsure(r, n, text)
        if (!r.isUnknown && g.label == r.intent) return if (g.p >= TRUST || r.confidence >= SURE) r.copy(confirm = false, altId = null, confidence = maxOf(r.confidence, g.p), source = "retrieval+model") else r
        if (g.label.startsWith("_")) return if (g.p >= 0.45) aside(g, n, text) else unsure(r, n, text)
        if (g.p < TRUST) return if (!r.isUnknown && r.confidence >= SURE) r else unsure(r, n, text)
        return take(g, n, text) ?: r
    }
    private fun unsure(r: Parse, n: Normalized, text: String) =
        if (r.isUnknown) r else Parse(Parse.UNKNOWN, confidence = r.confidence, source = "model", lang = n.lang, text = text, quantities = n.quantities, color = n.color)

    private fun fromModel(g: IntentModel.Guess, n: Normalized, text: String): Parse? {
        // Shuffle and repeat are switched, on unless the sentence says off.
        if (g.label == "media.shuffle" || g.label == "media.repeat") return Parse(g.label, confidence = g.p, source = "model", lang = n.lang, text = text, confirm = g.p < 0.5,
            slots = mapOf("on" to (!Regex("\\b(?:off|stop|disable|band|bandh|hatao|mat|no)\\b|बंद|हटा|मत|ऑफ").containsMatchIn(n.light)).toString()))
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
        private const val TOO = "(?:too|way too|so|bahut|bohot|kaafi|zyada|बहुत|काफी|ज़्यादा|ज्यादा)"
        private const val ENDS = "(?! (?:please )?(?:karo|kar|kardo|do|chahiye|करो|कर|दो|चाहिए))"
        /** What people complain about, with the reading that would make it worse and the one that helps. */
        private val A_CRACK = Regex("\\b(?:tiny|small|slight|little) (?:gap|bit|crack|opening)|\\b(?:a crack|ventilat\\w*|vent)\\b|\\bthod[aie] s[aie]\\b|थोड़[ाीे] स[ाीे]", RegexOption.IGNORE_CASE)
        /** Words that name a part or a kind more closely than the common command for its neighbour does (with [SPECIFIC]). */
        private val FINER = setOf("sliding", "slide", "handle", "handles", "cover", "cargo", "panel", "shade", "sunshade", "blind", "lamp", "reading", "daytime", "drl", "indicator", "signal", "washer", "purifier", "eco", "sync", "synced", "schedule", "scheduled", "timer",
            "guest", "valet", "camp", "privacy", "bluetooth", "podcast", "karaoke", "dashcam", "clips", "connector", "cable", "lumbar", "headrest", "cushion", "tilt", "recline", "automatic", "automatically", "auto", "treble", "bass", "balance", "fader", "sensor", "tailgate", "glovebox", "preconditioning", "precondition",
            "वेलकम", "स्लाइडिंग", "हैंडल", "कवर", "रीडिंग", "इंडिकेटर", "वॉशर", "शेड्यूल", "ब्लूटूथ", "पॉडकास्ट", "डैशकैम", "ऑटोमैटिक")
        private val TWINS = listOf(listOf("hvac.mode.fresh", "hvac.recirc.off"), listOf("light.low_beam.on", "light.high_beam.off"), listOf("body.trunk.open", "body.tailgate_lower.open"), listOf("body.trunk.close", "body.tailgate_lower.close"),
            listOf("window.open", "window.lower"), listOf("window.close", "window.raise"), listOf("light.headlights.on", "light.low_beam.on"), listOf("light.headlights.off", "light.low_beam.off"), listOf("hvac.front_defrost.on", "hvac.mode.glass"),
            listOf("media.like", "media.favorite"), listOf("ev.soc.get", "ev.range.get"), listOf("ice.fuel_level.get", "ice.petrol_level.get"), listOf("status.battery12.get", "ev.12v.get"))
        private val NOT_WANTED = Regex("\\b(?:don'?t|do not|no longer) (?:want|need|have to|need to|like) (?:the |my |any |a |to )?(?!.*\\boff\\b)|\\bno (?:more )?need (?:for|to|of)\\b(?!.*\\boff\\b)|\\bno (?:more|automatic|auto)\\b(?! than| than\\b)(?!.*\\b(?:on|start|play)\\b)|\\b(?:ki )?zaroorat nahi|\\bnahi (?:chahiye|chaiye)|ज़रूरत नहीं|नहीं चाहिए|\\brehna band|रहना बंद|रहते रहना बंद", RegexOption.IGNORE_CASE)
        private val COMPLAINTS = listOf(
            Regex("\\b$TOO (?:zyada )?(?:warm|hot|garam|garmi|गर्म|गरम|गर्मी)$ENDS", RegexOption.IGNORE_CASE) to mapOf("hvac.relative.warmer" to "comfort.hot", "comfort.cold" to "comfort.hot", "seat.heat.on" to "seat.heat.off", "seat.heat.up" to "seat.heat.off"),
            Regex("\\b$TOO (?:zyada )?(?:cold|chilly|thand[aie]?|ठंड[ाीे]?)$ENDS", RegexOption.IGNORE_CASE) to mapOf("hvac.relative.cooler" to "comfort.cold", "comfort.hot" to "comfort.cold", "seat.vent.on" to "seat.vent.off"),
            Regex("\\b(?:too|way too|bahut|bohot|बहुत) (?:much|strong|high|zyada|ज़्यादा|ज्यादा)$ENDS", RegexOption.IGNORE_CASE) to mapOf("seat.heat.on" to "seat.heat.off", "seat.vent.on" to "seat.vent.off", "steering.heat.on" to "steering.heat.off",
                "hvac.relative.fan_up" to "hvac.relative.fan_down", "media.volume_up" to "media.volume_down"),
            Regex("\\b$TOO (?:zyada )?(?:loud|noisy|tez|तेज़|तेज)$ENDS", RegexOption.IGNORE_CASE) to mapOf("media.volume_up" to "media.volume_down", "hvac.relative.fan_up" to "hvac.relative.fan_down"),
            Regex("\\b$TOO (?:quiet|soft|low|dheem[aie]|धीम[ाीे])$ENDS", RegexOption.IGNORE_CASE) to mapOf("media.volume_down" to "media.volume_up", "media.play" to "media.volume_up", "hvac.relative.fan_down" to "hvac.relative.fan_up"),
        )
        /** Commands the rules handle that have no catalogue entry but need no slot, so the model may name them directly. */
        private val CAR_NOUNS = Regex("\\b(?:glass|windows?|windshield|windscreen|shisha|sheesha|fog|mist|seat|door|darwaza|ac|temperature|temp|wiper|mirror|boot|trunk|dikki|sunroof|headlights?)\\b|शीशा|शीशे|खिडकी|दरवाजा|सीट|वाइपर")
        /** From this certainty the trained model's reading is taken over the word rules'. */
        const val TRUST = 0.35
        /** "Dikki band karke gaadi lock karo": do one, then the other. */
        private val MESSAGING = Regex("\\b(?:message|text|send|tell|remind|reminder|note|yaad|bolo|bol do|bata do|likho)\\b|मैसेज|याद|नोट|बता दो|बोल दो", RegexOption.IGNORE_CASE)
        private val KARKE = Regex(" (?:karke|kar ke|करके|कर के) (?=\\S+ \\S+)", RegexOption.IGNORE_CASE)
        private val LEAD_VERB = Regex("^(?:(?:please|can you|could you|gem) )*(?:turn on|switch on|turn off|switch off|open|close|shut|start|stop|fold|unfold|lock|unlock|enable|disable)(?= )", RegexOption.IGNORE_CASE)
        private val TAIL_VERB = Regex(" (?:(?:on|off)(?= please| now|$)|(?:on|off|band|bandh|chalu|open|close|lock|unlock) (?:karo|kar do|kardo|kar dena|kijiye)|kholo|khol do|chalu|band|(?:चालू|बंद|ऑन|ऑफ|लॉक) (?:करो|कर दो|कर देना|कीजिए|कर दीजिए)|खोलो|खोल दो)(?: (?:please|na|yaar|ना|यार))*$", RegexOption.IGNORE_CASE)
        private val SAYS = Regex(" (?:on|off|up|down|open|close|shut|closed|turn|switch|start|stop|set|to|fold|unfold|lock|unlock|kholo|khol|band|chalu|karo|kar|high|low|max|full|more|less|neeche|upar|badhao|kam|ऊपर|नीचे|खोलो|खोल|बंद|चालू|ऑन|ऑफ|करो|कर|कम|बढ़ाओ|\\d+) ", RegexOption.IGNORE_CASE)
        private val WANTS = Regex("\\b(?:please|need|want|chahiye|do|de|dena|dijiye|laga\\w*|chala\\w*|jala\\w*|hata\\w*|rok\\w*|give|get|put|let|make|bring|take|raise|lower|roll|wipe|warm|cool|heat|show|too|so hot|so cold|cold|hot|thand\\w*|garam|garmi)\\b|चाहिए|दो|दीजिए|लगा|चला|जला|हटा|रोक|ठंड|गर", RegexOption.IGNORE_CASE)
        /** Whole-sentence rules that read better than the model (they carry a name or a time). */
        private val WHOLE = setOf("ivi.eta", "ivi.read", "ivi.calendar", "ivi.where", "status.speed.get", "ivi.answer", "ivi.hangup", "ivi.recent_calls")
        private val NAMED = listOf("seat" to "seat.", "window" to "window.", "sunroof" to "body.sun", "door" to "body.door", "wiper" to "wiper.", "mirror" to "mirror.", "steering" to "steering.", "trunk" to "body.trunk", "frunk" to "body.frunk", "fan" to "hvac.")
        private val BARE = Regex("(?:(?:please|now|and|then|ab|ok|okay|just|gem|अब|प्लीज) )*(?:turn|switch|put|shut|close|open|stop|start|lock|unlock|keep|leave|play|pause) (?:it|this|that|them|these|those)(?: (?:on|off|up|down|open|closed|back|again|now|please|too|also))*|(?:(?:please|ab|ise|isko|usko|ye|इसे|इसको|अब) )*(?:band|chalu|khol|बंद|चालू|खोल)(?: (?:karo|kar|do|dena|करो|कर|दो|देना))*")
        private val OFF_WORDS = Regex(" (?:off|don'?t|dont|never|stop|close|shut|kill|cut|end|disable|remove|no|not|without|less|enough|band|bandh|bujha\\w*|hata\\w*|nahi|nahin|mat|rok\\w*|kam|बंद|बुझा\\S*|हटा\\S*|नहीं|मत|रोक\\S*|कम|ऑफ|ओफ) ")
        /** Over a reading that leaves out a word the model's command is made of. */
        private const val OVER_A_COARSER = 0.45
        /** …and over a reading of the word rules it disagrees with (see [audit]): on its own, … */
        private const val OVER_THE_RULES = 0.55
        /** … when it finds their reading possible too, … */
        private const val OVER_A_SHARED_VIEW = 0.65
        /** … when they pulled out a name, a place or a number, … */
        private const val OVER_A_NAME = 0.85
        /** … when a song title may really be a command ("play … louder"), … */
        private const val SONG_IS_COMMAND = 0.6
        /** … and when a sentence known by heart would be mere talk. */
        private const val SAYS_TALK = 0.9
        val MODEL_ONLY = setOf("assistant.weather", "comfort.cold", "comfort.hot", "comfort.tired", "dialog.ask_help", "dialog.ask_off",
            "ivi.call_back", "ivi.recent_calls", "ivi.where", "media.like", "media.now_playing", "app.close", "app.home", "app.settings", "hvac.ac.get")
        val bundledModel: IntentModel? by lazy {
            Nlu::class.java.getResourceAsStream("/nlu/intent-model.bin")?.use { IntentModel.load(it) }?.also { m ->
                m.partner = runCatching { Nlu::class.java.getResourceAsStream("/nlu/encoder.bin")?.use { Encoder.load(it) } }.getOrNull()
            }
        }
        const val OOV_DF = 3.0
        /** Commands catalogued without per-window variants that still act on one window ("which window?"). */
        /** Slot commands that [Rules] extract themselves (place / contact). */
        val RULE_SLOTTED = setOf("ivi.destination", "ivi.call", "ivi.send", "ivi.nearby", "ivi.route", "ivi.share_location", "ivi.reply", "note.add")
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
