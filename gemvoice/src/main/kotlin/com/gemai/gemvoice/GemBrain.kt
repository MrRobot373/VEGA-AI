package com.gemai.gemvoice

import com.gemai.gemcar.CarState
import com.gemai.gemcar.GemCar
import com.gemai.gemcar.HeadlightMode
import com.gemai.gemcar.Outcome
import com.gemai.gemcar.WindowPos
import com.gemai.gemcar.WiperMode
import com.gemai.gemcar.Zone
import com.gemai.gemvoice.nlu.Lang
import com.gemai.gemvoice.nlu.Loanwords
import com.gemai.gemvoice.nlu.NegScope
import com.gemai.gemvoice.nlu.Nlu
import com.gemai.gemvoice.nlu.Normalizer
import com.gemai.gemvoice.nlu.Parse
import com.gemai.gemvoice.nlu.SteeringSide
import com.gemai.gemvoice.nlu.Text
import com.gemai.gemvoice.nlu.Rules
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Words that mark a question as wanting an explanation or advice (English, Hinglish, Hindi). */
private val OPEN = listOf("why", "how come", "explain", "difference", "compare", "comparison", "suggest", "recommend", "advice", "advise",
    "tips", "ideas", "idea", "what should i do", "what can i do", "is it better", "is it bad", "is it ok", "is it okay", "is it safe", "pros", "cons",
    "kyun", "kyon", "kyu", "क्यों", "क्यूँ", "फर्क", "अंतर", "सुझाव", "सलाह", "समझाओ", "समझाइए", "farak", "fark", "salah", "sujhav", "samjhao")

/** Intents an AI model may never trigger, even through the command engine: security, driving, charging and the app itself. */
private val AI_DENY = listOf("body.", "lock", "door", "trunk", "frunk", "charge", "drive", "routine.", "app.", "dialog.", "assistant.", "ivi.", "nav")

/** What kind of turn this was; the UI styles the reply and the logs count tiers by it. */
enum class Kind { ACTION, ANSWER, ASK, CHAT, REFUSED, UNSUPPORTED, UNKNOWN }

/** Which layer produced the reply: the command engine, live car state, the manual, or an AI model. */
enum class Tier { RULES, STATE, MANUAL, CLOUD_AI, LOCAL_AI }

/**
 * One assistant turn. [screen] names the screen that shows the result ("climate", "cabin", "seats", "car", "lights",
 * "energy", "music", "map", "manual:<topic title>"); the app opens it, then returns after a moment.
 * When [needsAi] is true no layer could answer: ask an AI model with [aiContext] (see [GemBrain.aiPrompt]).
 */
data class Reply(
    val en: String,
    val hi: String,
    val lang: Lang = Lang.EN,
    val kind: Kind = Kind.ACTION,
    val tier: Tier = Tier.RULES,
    val intent: String = "",
    val screen: String? = null,
    val expectReply: Boolean = false,
    val needsAi: Boolean = false,
    val aiContext: String? = null,
    /** "Did you mean…": what the driver can pick from, by voice ("the second one") or on the screen. */
    val choices: List<Choice> = emptyList(),
    /** Of several wishes, the part the engine isn't sure of: the AI gets only that ([GemBrain.helper]). */
    val left: String? = null,
) {
    /** One thing Gem could do; [say] is the sentence that picks it. */
    data class Choice(val en: String, val hi: String, val intent: String)

    val text: String get() = if (lang == Lang.HI) hi else en
}

/** Everything the brain may touch outside itself. The app implements it; tests fake it. */
interface BrainEnv {
    companion object { /** What [play] returns when the song wasn't found and other music plays instead. */ const val OTHER_MUSIC = "?" }
    val car: GemCar
    /** Short code of the active vehicle, for example "GMS SE EV". */
    val vehicleCode: String
    /** "EV", "PET" or "HEV". */
    val powertrain: String
    /** Feature switches from the vehicle profile (app_controls): a missing key means the car does not have it. */
    fun has(feature: String): Boolean
    /** The driver sits on the right (India), so "front left" is the passenger's side. */
    val rightHandDrive: Boolean get() = false
    /** An option this car could have had but was not ordered with. */
    fun without(option: String): Boolean = false
    /** Kilometres still to go on the running route; null: no route, or it hasn't said yet. */
    val routeKm: Int? get() = null
    /** Fuel tank size in litres (0 on an electric car). */
    val tankLitres: Int get() = 0
    val manual: ManualIndex
    /** play, pause, next, previous, volume (value 0..100), mute, unmute, search (query), shuffle/repeat (value 1 on, 0 off), like. Returns false when not possible. */
    fun media(action: String, value: Int? = null, query: String? = null): Boolean = false
    /**
     * Plays something by name: [query] is the title, artist, album or playlist ("shape of you"), [provider] the app the
     * driver named (spotify, ytmusic, youtube, jiosaavn, amazonmusic, wynk, radio) or null, [kind] song, artist, album,
     * playlist, podcast or liked. Returns the app it went to ("Spotify"), "" for Gem's own player, or null when it failed.
     */
    /** [OTHER_MUSIC] when it wasn't found and something else plays instead. */
    fun play(query: String?, provider: String?, kind: String): String? = if (media(if (query == null) "play" else "search", query = query)) "" else null
    /** Current media volume 0..100. */
    fun volume(): Int = 50
    /** Now-playing title, or null. */
    fun nowPlaying(): String? = null
    /** Starts navigation: kind is home, work, charge, fuel, food, parking or place (with [query]); nearby searches the map for [query]; route shows the way to [query] without starting guidance. */
    fun navigate(kind: String, query: String?): Boolean = false
    fun openApp(name: String): Boolean = false
    fun now(): LocalDateTime = LocalDateTime.now()

    // Phone and messages. Defaults mean "no phone here".
    /** The saved contact name for a spoken one ("mom", "priya"), or null when nobody matches. */
    fun contact(spoken: String): String? = null
    /** The contact that sounds most like [spoken] when [contact] found none: something to ask about ("did you mean ...?"). */
    fun contactLike(spoken: String): String? = null
    /** Calls the contact; false when calls are not possible. */
    fun call(name: String): Boolean = false
    /** Calls through an app ("whatsapp", "telegram") or as a video call; false when that is not possible here. */
    fun callOn(name: String, app: String?, video: Boolean): Boolean = if (app == null && !video) call(name) else false
    /** Dials a spoken number ("9876543210", "100"). */
    fun dial(number: String): Boolean = false
    /** Recent calls as (name or number, incoming), newest first. */
    fun recentCalls(): List<Pair<String, Boolean>> = emptyList()
    /** A link to the car's position to send someone, or null when location is off. */
    fun locationLink(): String? = null
    /** The active route as "Connaught Place, about 25 minutes", or null when not navigating. */
    fun eta(): String? = null
    /** A route is running, or was just started and hasn't reported a time yet. */
    val guiding: Boolean get() = eta() != null
    fun answerCall(): Boolean = false
    /** Ends or declines the current call; false when there is none. */
    fun hangUp(): Boolean = false
    /** Sends a message; returns how it went ("whatsapp", "telegram", "sms" or "demo"), or null when it could not be sent. */
    fun sendMessage(name: String, body: String, app: String?): String? = null
    /** Unread messages as (from, text), newest first, optionally only from one app. */
    fun messages(app: String?): List<Pair<String, String>> = emptyList()
    /** Upcoming calendar entries, already worded ("Design review at 3:00 PM"). */
    fun agenda(): List<String> = emptyList()
    /** A switch or choice from the settings screens ("sentry", "frontFog", "brightness", "profile"); null when there is none by that name. */
    fun setting(id: String): Any? = null
    fun changeSetting(id: String, value: Any): Boolean = false
    /** Starts the SOS countdown; false when it is not available. */
    fun sos(): Boolean = false
    /** Runs a command a while from now ("in five minutes turn off the AC"); false when the app can't keep time. */
    fun later(delayMs: Long, command: String): Boolean = false
    /** Drops every command waiting for its time; false when there were none. */
    fun cancelLater(): Boolean = false
    /** Stops an SOS countdown that has not called out yet. */
    fun cancelSos(): Boolean = false
    /** Saves a reminder for [at] (null: no time given); false when reminders are not available. */
    fun addReminder(text: String, at: LocalDateTime?): Boolean = false
    fun addNote(text: String): Boolean = false
    /** Removes the newest note or reminder (for "no, buy bread" right after "take a note: buy milk"). */
    fun removeLastNote(): Boolean = false
    fun removeLastReminder(): Boolean = false
    /** What the app around the brain does by itself with one plain command (the radio, the web, who is driving); null: not its own. */
    fun own(text: String): Reply? = null
    /** Whether [own] would do something with [text]. */
    fun owns(text: String): Boolean = false
    /** Sets a wake-up alarm in the clock app; the default saves it as a reminder instead. */
    fun setAlarm(at: LocalDateTime): Boolean = addReminder("Wake-up alarm", at)
}

/**
 * Gem's dialogue manager. Every turn tries, in order:
 *  1. a pending question (which window? did you mean…?) and follow-ups ("and the passenger side?"),
 *  2. the command engine for car actions, media, navigation and small talk,
 *  3. live car state for status questions,
 *  4. the vehicle manual for technical questions,
 *  5. otherwise the reply asks for an AI model ([Reply.needsAi]); the model never acts on the car by itself.
 * The NLU output is treated as untrusted: every car action goes through [GemCar], which refuses unsafe ones.
 */
class GemBrain(private val nlu: Nlu, private val env: BrainEnv, private val clock: () -> Long = System::currentTimeMillis) {

    private sealed interface Pending {
        val expires: Long
        data class Zone(val p: Parse, override val expires: Long) : Pending
        data class Confirm(val p: Parse, val alt: Parse?, override val expires: Long) : Pending
        data class Suggest(val p: Parse, override val expires: Long) : Pending
        /** "Did you mean A, B or C?" */
        data class Choose(val options: List<Parse>, override val expires: Long) : Pending
        /** Waiting for who to call or message. */
        data class Who(val intent: String, val body: String?, val app: String?, override val expires: Long) : Pending
        /** Waiting for what to write to [name]. */
        data class Body(val name: String, val app: String?, override val expires: Long) : Pending
        /** Waiting for the driver's question about the manual (about [topic] when known). */
        data class ManualAsk(val topic: String?, override val expires: Long) : Pending
        /** Waiting for where to go. */
        data class Place(override val expires: Long) : Pending
        /** Waiting for what a reminder or note should say ([said] holds any time already given). */
        data class Note(val intent: String, val said: String, override val expires: Long) : Pending
        /** The rest of a long manual answer, given a step at a time. */
        data class More(val title: String, val chunks: List<String>, override val expires: Long, val steps: Boolean = true) : Pending
    }

    private var pending: Pending? = null
    /** Last car action, for "and the passenger side", "make it 24", "a bit more". */
    private var lastAction: Parse? = null
    /** Content words of the last manual question, for "and the rear?". */
    private var lastManualWords: List<String> = emptyList()
    private var lastManualTopic: String? = null
    private var undo: (() -> Outcome)? = null
    private var unlockThen: Parse? = null
    private var undoLabel: Pair<String, String>? = null
    private var undoScreen: String? = null
    var lastReply: Reply? = null; private set
    /** Recent turns for an AI model's context (user, assistant). */
    val history = ArrayDeque<Pair<String, String>>()

    init { nlu.steering = if (env.rightHandDrive) SteeringSide.RHD else SteeringSide.LHD }

    private val car get() = env.car
    private val s: CarState get() = env.car.state.value
    private fun ttl() = clock() + 25_000

    fun cancelPending() { pending = null }
    /** True while Gem waits for the answer to its own question (which window? what should I say?). */
    val hasPending: Boolean get() = pending?.let { it.expires >= clock() } ?: false
    fun isEmergency(text: String): Boolean = Normalizer.stripWake(text).let { isSos(it) || Care.need(Text.fold(it)) != null }

    /** The mic button in a message thread: the next thing said becomes the message to [name]. */
    fun dictateTo(name: String, app: String? = null): Reply {
        pending = Pending.Body(name, app, clock() + 40_000)
        return say("What should I tell $name?", "$name को क्या लिखूँ?", Kind.ASK, intent = "ivi.send", expect = true)
    }

    /** Forgets the conversation (for example when the app switches to another car). */
    fun reset() {
        pending = null; lastAction = null; lastManualWords = emptyList(); lastManualTopic = null
        undo = null; unlockThen = null; undoLabel = null; lastReply = null; history.clear(); lastDone = null; lastSubject = null; correcting = false
    }

    /** True when [partial] already reads as a complete, confident command (used to stop listening early). */
    fun confident(partial: String): Boolean = runCatching {
        val p = nlu.parse(Normalizer.stripWake(partial))
        !p.isUnknown && !p.confirm && !p.needsZone && p.confidence >= 0.6 && !isQuestion(partial, emptyList())
    }.getOrDefault(false)

    /**
     * Which of several transcripts of the same speech Gem should act on: the recogniser's own order counts a little,
     * what makes sense to Gem counts more. Used for Google's alternatives and for the offline recognisers.
     */
    fun pick(heard: List<String>): Int {
        if (heard.size < 2) return 0
        // While Gem waits for an answer (a name, a message, yes or no), the words stand as they were written: read as English,
        // "हाँ" would be "hmm", and no yes.
        if (pending != null) return heard.indexOfFirst(Text::hasDevanagari).coerceAtLeast(0)
        val score = heard.mapIndexed { i, t -> (if (t.isBlank()) -1.0 else runCatching { nlu.sense(Normalizer.stripWake(Normalizer.stripFillers(com.gemai.gemvoice.nlu.AsrRepair.fix(t)))) }.getOrDefault(0.0)) - 0.06 * i }
        // Hindi in Latin letters comes last and only helps where the Hindi itself makes no clear command: names, notes and
        // talk keep the words as they were written.
        val last = heard.lastIndex; val plain = (0 until last).maxBy { score[it] }
        if (Text.hasDevanagari(heard[last]) || !Text.hasDevanagari(heard[last - 1])) return score.indices.maxBy { score[it] }
        if (score[plain] >= 0.7) return plain
        val r = nlu.reading(heardAs(heard[last]))
        return if (r.sure && r.sense >= 0.8 && isCarIntent(r.intent) && r.sense > score[plain] + 0.2) last else plain
    }

    /** The transcript to act on, out of what several recognisers wrote; [alone] when no other one heard anything like it. */
    class Choice(val ear: Int, val reading: Int, val alone: Boolean)

    /**
     * Several recognisers heard the same speech; each entry holds one recogniser's readings of it (as Hindi, and as the
     * English behind it). What makes sense counts, and so does what the others heard: measured on 656 commands, all three
     * asking for the same thing are right 72% of the time, one against the others 29%. However sensible a lone reading
     * looks, asking first costs nothing that was right and takes a third off the wrong actions in a noisy car. The exception:
     * [steady], an ear that wrote the same again when the sound came a second time with silence around it.
     */
    fun weigh(ears: List<List<String>>, steady: Set<Int> = emptySet()): Choice {
        val all = ears.flatMapIndexed { e, l -> l.mapIndexedNotNull { i, t -> if (t.isBlank()) null else Triple(e, i, t) } }
        if (all.isEmpty()) return Choice(0, 0, false)
        // While Gem waits for an answer (a name, a message, yes or no), the first ear's own words stand.
        if (pending != null || all.size == 1) return Choice(all[0].first, all[0].second, false)
        val read = all.map { runCatching { nlu.reading(heardAs(it.third)) }.getOrDefault(NOTHING) }
        val others = all.map { it.first }.distinct().size - 1
        val support = all.indices.map { i ->
            if (others == 0) 1.0 else all.indices.filter { all[it].first != all[i].first }.groupBy { all[it].first }.values.sumOf { l -> l.maxOf { read[it].backs(read[i]) } } / others
        }
        .mapIndexed { i, s -> if (all[i].first in steady && read[i].sense > 0 && !TO_OTHERS.containsMatchIn(read[i].intent)) maxOf(s, if (read[i].sure) STEADY else STEADY / 2) else s }
        // "थे सोंग" gives "song": an English word or two saved from a longer sentence is a scrap, not what was said.
        val scrap = all.map { (e, i, t) -> ears[e].size > 1 && i == 0 && t.trim().split(' ').size * 2 <= ears[e][1].trim().split(' ').size }
        val best = all.indices.maxBy { read[it].sense + AGREE * support[it] - 0.02 * it - if (scrap[it]) SCRAP else 0.0 }
        val alone = support[best] < LONE
        // Agreed on the command: names, places and numbers come from the ear that writes this language best. English is
        // the last ear's, a mix of both the second's, plain Hindi the first's.
        val words = when {
            ears[0].size > 1 -> all.indices.lastOrNull { all[it].first == 2 }
            all[best].first == 0 && all.any { it.first == 1 && LATIN.containsMatchIn(it.third) } -> all.indices.lastOrNull { all[it].first == 1 }
            else -> null
        }?.takeIf { read[it].intent == read[best].intent && read[it].sure && FREE_WORDS.containsMatchIn(read[it].intent) } ?: best
        return Choice(all[words].first, all[words].second, alone)
    }
    private fun heardAs(t: String) = Normalizer.stripWake(Normalizer.stripFillers(com.gemai.gemvoice.nlu.AsrRepair.fix(t)))

    /**
     * A single word is easily a command by accident ("सताईस", twenty-seven, was somebody saying "today's date"): with so
     * little to go on, the other recognisers are asked as well. Not for a yes, a no or a stop, which nobody should wait for.
     */
    fun tooShortToBeSure(heard: String): Boolean = Text.fold(heardAs(heard)).trim().split(' ').let { w -> w.size == 1 && w[0] !in QUICK }
    private val QUICK = "yes no yeah yep nope stop cancel ok okay haan han ha ji nahi nahin na ruko roko bas chup next pause play mute हां हाँ जी नहीं ना रुको रोको बस चुप स्टॉप कैंसल यस नो ओके नेक्स्ट प्ले पॉज म्यूट अगला".split(' ').map(Text::fold).toSet()

    /** How much sense a transcript makes, 0 to 1 (see [pick]). */
    fun sense(heard: String): Double = runCatching { nlu.sense(Normalizer.stripWake(Normalizer.stripFillers(com.gemai.gemvoice.nlu.AsrRepair.fix(heard)))) }.getOrDefault(0.0)

    /**
     * "Turn the wipers on", written by one recogniser only, but a whole command that the word rules and the model read alike:
     * done without asking. Of 85 such commands (656 recordings of people, and test voices with and without noise) 80 were
     * right. What opens, unlocks, moves a seat or calls somebody still waits for the yes.
     */
    private fun clearAlone(p: Parse, raw: String): Boolean = (RISKY.none { p.intent.startsWith(it) } || p.intent in LOCKS) && raw.trim().split(Regex("\\s+")).size >= 2 && nlu.agreed(p) && nlu.sure(p) >= 0.8
    private val LOCKS = setOf("body.lock.lock", "body.window_lock.on", "body.child_lock.on")

    /** The rules and the model agree on the same sentence in the other script: it was heard well enough. */
    private fun agreedAsTyped(p: Parse): Boolean = p.source != "model" && alsoHeard.any { a -> Text.hasDevanagari(a) != Text.hasDevanagari(p.text) && nlu.parse(heardAs(a)).let { q -> q.intent == p.intent && q.zone == p.zone && nlu.agreed(q) } }

    /** Slang put plainly, unless the sentence answers a question of Gem's or is somebody's message. */
    private fun everyday(t: String): String = if (pending != null || Regex("\\b(?:message|text|send|tell|whatsapp|bolo|bol do|likho)\\b", RegexOption.IGNORE_CASE).containsMatchIn(t)) t else com.gemai.gemvoice.nlu.Everyday.plain(t)

    /** "Her window" is the passenger's, unless the sentence is a message, a note or an answer to Gem. */
    private fun whose(t: String): String = if (pending != null || Regex("\\b(?:message|text|send|tell|note|remind|call|ask|whatsapp)\\b", RegexOption.IGNORE_CASE).containsMatchIn(t)) t else com.gemai.gemvoice.nlu.Clauses.plain(com.gemai.gemvoice.nlu.Clauses.people(t))

    /** "Don't forget to fold the mirrors", "mirror kholna bhool mat jaana": a request, not a refusal, when the car can do it. */
    private fun notForgotten(t: String): String {
        val f = FORGET_NOT.replace(t, " ").replace(Regex("\\s+"), " ").trim()
        if (f == t.trim() || f.split(' ').size < 2) return t
        return if (nlu.parse(f).let { p -> !p.isUnknown && !p.isCompound && isCarIntent(p.intent) && !p.intent.endsWith(".get") }) f else t
    }

    /** Set when the words came from the offline ear, whose transcripts are rougher than Google's. */
    var unsureHearing = false
    /** The recognisers disagree about the words that come next (see [weigh]): Gem asks before it does anything. */
    var loneHearing = false
    /** The car or its fan could be heard over the voice. */
    var loud = false
    /** What the recognisers wrote besides the words that come next. */
    var alsoHeard: List<String> = emptyList()

    // ================================================================== entry point
    /** This turn's words, untouched. */
    private var asSaid = ""
    private val IN_HINDI = Regex(Text.pattern("\\bin hindi\\b|\\bhindi (?:mein|me|mai)\\b|हिंदी में|हिन्दी में")); private val IN_ENGLISH = Regex(Text.pattern("\\bin english\\b|\\benglish (?:mein|me|mai)\\b|अंग्रेज़ी में|इंग्लिश में"))
    /** "कल रोहित शर्मा", "श्री प्रिया मेहता": "call" as a Hindi ear hears it, when somebody's whole name is all that follows. */
    private fun calledByName(t: String): String = if (!unsureHearing || pending != null) t else CALL_HEARD.find(t.trim())?.groupValues?.get(1)?.let { n -> env.contact(n)?.let { "call $it" } } ?: t
    private val CALL_HEARD = Regex("^(?:कल|श्री|ऑल|कॉल|kal|shri|all)\\s+(\\S+\\s+\\S+)$", RegexOption.IGNORE_CASE)

    fun handle(text0: String): Reply {
        val text = calledByName(text0)
        val r = answer(text)
        // Hindi that led nowhere, once more the way people type it: Gem knows many questions only in that spelling. Nothing
        // has been done yet, so nothing can happen twice.
        if (!unsureHearing || hadPending || !Text.hasDevanagari(text) || r.needsAi && r.kind != Kind.UNKNOWN || r.kind != Kind.UNKNOWN && r.intent != "dialog.choose") return r
        val waiting = pending; val before = lastReply; val misses = lost; val others = alsoHeard; pending = null; alsoHeard = emptyList()
        val again = answer(Text.hinglish(com.gemai.gemvoice.nlu.Loanwords.oneScript(text)))
        alsoHeard = others
        if (again.kind in TAKEN && !again.needsAi && !again.intent.startsWith("assistant.chat")) return again.copy(lang = r.lang)
        pending = waiting; lastReply = before; lost = misses
        return r
    }
    private val TAKEN = setOf(Kind.ACTION, Kind.ANSWER)
    private var hadPending = false

    /** [plainly]: [text] stands for what was said in this language, in plain words. */
    private fun answer(text: String, plainly: Lang? = null): Reply {
        hadPending = pending != null
        turnNo++; asSaid = text
        val (spoken, corr) = crossTurn(selfCorrect(whose(everyday(com.gemai.gemvoice.nlu.Videos.plain(Normalizer.stripWake(Normalizer.stripFillers(com.gemai.gemvoice.nlu.AsrRepair.fix(text))))).replace(RING, "call ").replace(CALL_PLEASE, "$1").replace(Regex("^(?:please )?(?:don'?t|do not) let me forget (?:to )?", RegexOption.IGNORE_CASE), "remind me to ").replace(MIND_CHANGED, "").replace(POSSIBLE, "can you ").let(::notForgotten))))
        correcting = corr
        spokenRaw = spoken
        val raw = Normalizer.stripLead(NegScope.strip(spoken), pending == null)
        val n = Normalizer.normalize(raw)
        // The answer comes in the language it was asked in, whatever the words were turned into on the way.
        val lang = plainly ?: if (n.lang == Lang.HI) Lang.HI else Normalizer.langOf(Normalizer.stripWake(text), emptyList())
        // A test, an example or a quoted instruction is talk about a command, not a command.
        val r = exactly(text, lang, plain0 = plainly != null) ?: guard(spoken) ?: if (pending == null && com.gemai.gemvoice.nlu.Everyday.tellingOff(spoken)) {
            say("Sorry about that. I'll leave it as it is.", "माफ़ कीजिए, मैं इसे वैसे ही छोड़ देती हूँ।", Kind.CHAT, intent = "assistant.chatter")
        } else if (TEST_TALK.containsMatchIn(Text.fold(spoken))) {
            pending = null
            say("Understood, I won't do anything.", "ठीक है, मैं कुछ नहीं करूँगी।", Kind.CHAT, intent = "assistant.chatter")
        } else if (pending == null && UNDECIDED.containsMatchIn(Text.fold(spoken)) && n.quantities.isNotEmpty() && nlu.top(spoken)?.first?.let { isCarIntent(it) } == true) {
            say("Which one do you mean?", "कौन सा, बताइए?", Kind.ASK, intent = "dialog.ask_what", expect = true)
        } else if (AMBIGUOUS.containsMatchIn(Text.fold(spoken)) && pending == null && nlu.top(spoken).let { it == null || it.second < 0.5 || it.first.startsWith("_") }) {
            say("Which one do you mean?", "कौन सा, बताइए?", Kind.ASK, intent = "dialog.ask_what", expect = true)
        } else turn(raw, n.tokens, lang)
        // "Tell me a joke in Hindi": the language asked for, not the one it was asked in.
        val out = r.copy(lang = if (r.kind != Kind.CHAT) lang else if (IN_HINDI.containsMatchIn(Text.fold(spoken))) Lang.HI else if (IN_ENGLISH.containsMatchIn(Text.fold(spoken))) Lang.EN else lang)
        if (out.intent != "assistant.repeat") lastReply = out
        history.addLast(raw to out.en); while (history.size > 6) history.removeFirst()
        lost = if (out.kind == Kind.UNKNOWN) lost + 1 else 0
        return out
    }

    /** Every word of it understood, or one of the everyday ways to ask for something ([Exact], [Said]); null: the other readers' turn. */
    /** "The average of 20 and 26", "बीस और छब्बीस के बीच": no number to take as it is; the AI works it out, the engine asks. */
    private fun inBetween(t: String): Boolean = Text.fold(t).let { f -> BETWEEN.containsMatchIn(f) && SETTABLE.containsMatchIn(f) && !isQuestion(t, emptyList()) }
    private val BETWEEN = Regex(Text.pattern("\\b(?:average|mean|middle) of\\b|\\bbetween \\S+ (?:degrees? )?and\\b|(?:और|aur) \\S+ (?:डिग्री |degree )?(?:के|ke) (?:बीच|beech|bich)|औसत"), RegexOption.IGNORE_CASE)
    private val SETTABLE = Regex(Text.pattern("\\b(?:temp\\w*|volume|degrees?|fan|sides?|brightness|taapmaan|tapman|awaaz|pankha)\\b|तापमान|टेम्परेचर|आवाज|वॉल्यूम|डिग्री|पंखा|फैन|ब्राइटनेस"), RegexOption.IGNORE_CASE)
    private fun exactly(text: String, lang: Lang, plain0: Boolean = false): Reply? {
        // While the call for help counts down every word is about that; a message or a name somebody waits for is taken as it is said.
        if (sosTurn >= turnNo - 2) return if (Said.callsOff(text) && env.cancelSos()) { sosTurn = -10; pending = null; say("SOS cancelled. Say \"SOS\" any time.", "SOS रद्द कर दिया। ज़रूरत हो तो \"SOS\" कहिए।", Kind.CHAT, intent = "ivi.sos") } else null
        val waits = pending?.takeIf { it.expires >= clock() }
        if (waits != null && waits !is Pending.Zone && waits !is Pending.Confirm && waits !is Pending.Choose && waits !is Pending.Suggest || loneHearing) return null
        val said = Normalizer.stripWake(Normalizer.stripFillers(text))
        if (waits == null && !plain0) several(said, lang)?.let { return it }
        if (waits == null && inBetween(said)) return Reply("Which value exactly? Tell me the number and I'll set it.", "ठीक कितना रखूँ? नंबर बता दीजिए।", lang = lang, kind = Kind.ASK, intent = "dialog.which", expectReply = true)
        Exact.read(said, env.rightHandDrive)?.let { l ->
            val acts = l.map { a -> a.copy(text = said, lang = lang, source = "exact", color = a.color?.let { Normalizer.normalize(it).color }) }
            pending = null
            if (acts.size == 1) return execute(acts[0], said, emptyList())
            val undos = ArrayList<() -> Outcome>()
            val done = acts.map { a -> undoTurn = -1; execute(a, said, emptyList()).also { if (undoTurn == turnNo) undo?.let { u -> undos += u } } }
            if (undos.isNotEmpty()) { undo = { undos.asReversed().map { it() }.last() }; undoTurn = turnNo; undoLabel = done.joinToString(" ") { it.en } to done.joinToString(" ") { it.hi } }
            val no = done.firstOrNull { it.kind == Kind.REFUSED || it.kind == Kind.UNSUPPORTED }
            if (no != null && done.all { it.en == no.en }) return no
            // "Driver seat heating on level 2. Passenger seat heating on level 2." is one thing, said once.
            val (en, hi) = bothSides(acts, done) ?: (done.joinToString(" ") { it.en } to done.joinToString(" ") { it.hi })
            return Reply(en, hi, kind = no?.kind ?: Kind.ACTION, intent = acts.last().intent, screen = done.lastOrNull { it.screen != null }?.screen)
        }
        if (waits != null || plain0) return null
        val plain = Said.plain(said) ?: return null
        if (plain.startsWith("#")) return execute(Parse(plain.drop(1), confidence = 1.0, source = "exact", text = said, lang = lang), said, emptyList())
        if (Text.fold(plain) == Text.fold(said).trim()) return null
        // "Dipper maaro" with the high beam on: dip it.
        if (plain == "flash the headlights" && s.lights.highBeam && Regex("\\bdipp?[ae]r\\b|डिपर", RegexOption.IGNORE_CASE).containsMatchIn(said)) return execute(Parse("light.high_beam.off", confidence = 1.0, source = "exact", text = said, lang = lang), said, emptyList())
        // The plain words take the same way through the brain as if they had been said.
        turnNo--; return answer(plain, lang).also { history.removeLastOrNull() }
    }
    /** Whether [text] asks for more than one thing (see [Several]); it is then for the brain to take apart. */
    fun isSeveral(text: String): Boolean = runCatching { planOf(text) != null }.getOrDefault(false)
    private var planned: Pair<String, Several.Plan?>? = null
    internal fun planOf(text: String): Several.Plan? {
        if (taking || loneHearing || sosTurn >= turnNo - 2 || pending?.let { it.expires >= clock() } == true || isEmergency(text)) return null
        planned?.takeIf { it.first == text }?.let { return it.second }
        return Several.plan(Normalizer.stripWake(Normalizer.stripFillers(text)), env.rightHandDrive, ::isCommand).also { planned = text to it }
    }
    /** What it means depends on what is open just now; a command it is all the same. */
    private val EVERYTHING = Regex(Text.pattern("(?:shut|close) (?:it all|everything)(?: up)?|(?:sab|sab kuch|सब|सब कुछ) (?:band|bandh|बंद) (?:karo|kar do|kar dena|करो|कर दो|कर देना)"), RegexOption.IGNORE_CASE)
    /** A whole command by itself, known for sure. */
    private fun isCommand(t: String): Boolean {
        if (Exact.whole(t, env.rightHandDrive) != null) return true
        Said.one(t)?.let { return it != "stop speaking" && it != "say that again" && it != "close it" }
        if (EVERYTHING.matches(Text.fold(t))) return true
        if (nlu.parse(t).intent.let { it == "media.source.fm" || it == "media.radio.on" }) return true
        if (Moments.cabinLight(t) != null || env.powertrain == "EV" && Volts.regen(Text.fold(t), s.energy.regen) != null || env.owns(t)) return true
        val p = nlu.parse(t); if (p.isUnknown || p.confirm || p.needsZone || p.isCompound || p.intent.startsWith("dialog.") || p.intent.startsWith("assistant.chat")) return false
        return p.confidence >= .6 && (p.source in setOf("grammar", "rules", "rule", "names") || nlu.agreed(p))
    }
    /** Inside one sentence of several commands: each of them is taken alone. */
    private var taking = false
    /** An AI model is there to take what the engine isn't sure of. */
    internal var helper = false
    private fun several(said: String, lang: Lang): Reply? {
        val plan = planOf(asSaid).let { it ?: planOf(said) } ?: return null
        val undos = ArrayList<() -> Outcome>(); val done = ArrayList<Reply>(); var asks: Pending? = null; val left = ArrayList<String>(); taking = true
        try {
            for ((k, part) in plan.does.withIndex()) { val (c, known) = part; undoTurn = -1; pending = null
                if (!known && helper) { left += c; continue }
                val own = env.own(c); val r = own ?: answer(c).also { history.removeLastOrNull() }
                if (own == null && undoTurn >= 0) undo?.let { undos += it }
                // What wasn't understood is said, never left out in silence.
                if (!known && (r.kind == Kind.UNKNOWN || r.kind == Kind.CHAT || r.intent == "dialog.choose")) { if (k > 0 && Several.asks(c) && Several.asks(plan.does[k - 1].first)) continue // "how is the weather, how many degrees": the same question
                    done += Reply("I didn't get \"$c\".", "\"$c\" समझ नहीं आया।", kind = Kind.UNKNOWN); continue }
                if (r.needsAi && helper) { left += c; continue }
                if (r.kind == Kind.ASK && asks == null) asks = pending
                done += r }
        } finally { taking = false; planned = null }
        pending = asks; val rest = left.joinToString(", ").ifBlank { null }
        if (done.isEmpty()) return Reply("", "", lang = lang, kind = Kind.UNKNOWN, left = rest)
        if (undos.isNotEmpty()) { undo = { undos.asReversed().map { it() }.last() }; undoTurn = turnNo; undoLabel = done.joinToString(" ") { it.en } to done.joinToString(" ") { it.hi } }
        val en = done.map { it.en.trim() }.filter { it.isNotBlank() }.distinct().joinToString(" "); val hi = done.map { it.hi.trim() }.filter { it.isNotBlank() }.distinct().joinToString(" ")
        return Reply(en, hi, lang = lang, kind = if (asks != null) Kind.ASK else if (done.any { it.kind == Kind.ACTION }) Kind.ACTION else done.last().kind, intent = if (done.size == 1) done[0].intent else "compound", screen = done.lastOrNull { it.screen != null }?.screen, expectReply = asks != null, left = rest)
    }
    private fun bothSides(acts: List<Parse>, done: List<Reply>): Pair<String, String>? {
        if (acts.size != 2 || acts[0].intent != acts[1].intent || !acts[0].intent.startsWith("seat.") || acts.map { it.zone } != listOf("driver", "passenger") || done.any { it.kind != Kind.ACTION }) return null
        val (a, b) = done; if (!a.en.startsWith("Driver ") || !b.en.startsWith("Passenger ") || a.en.removePrefix("Driver ") != b.en.removePrefix("Passenger ")) return null
        return "Both front seats: " + a.en.removePrefix("Driver ").removePrefix("seat ") to "आगे की दोनों सीटें: " + a.hi.removePrefix("ड्राइवर सीट ")
    }

    /**
     * "Close the window, no wait, open it": the driver changed their mind mid-sentence, so only the corrected part counts,
     * with "it" standing for what the first part named.
     */
    private fun selfCorrect(t0: String): String {
        // "set heat to 2 no 3", "lock not unlock the car", "call priya not mom": the corrected word wins.
        val t = t0.replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s+(?:no|nahi|nahin|sorry|i mean|matlab|नहीं)\\s+(\\d+(?:\\.\\d+)?)\\b(?:\\s+actually)?", RegexOption.IGNORE_CASE), "$2")
            .let { x -> INLINE_NOT.replace(x) { m -> m.groupValues[1] } }
        // "message mom i'm late no i'm early": a bare "no" between two versions of the message keeps the second.
        Regex("^((?:please )?(?:send |write )?(?:an? )?(?:message|text|msg|sms|whatsapp)(?: to)? \\S+ )(?:that |saying )?(\\S+)( .+?)?,? (?:no|nahi|nahin|नहीं),? (\\S+)( .+)?$", RegexOption.IGNORE_CASE).matchEntire(t)?.let { mm ->
            if (mm.groupValues[2].equals(mm.groupValues[4], true)) return mm.groupValues[1] + mm.groupValues[4] + mm.groupValues[5]
        }
        val m = SELF_CORRECT.find(t) ?: return t
        val first = t.substring(0, m.range.first).trim(' ', ',', '.')
        val second = t.substring(m.range.last + 1).trim(' ', ',', '.').replace(Regex("^make (?:it|that) (?=(?:\\d|zero|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)\\S*(?: \\S+)?$)", RegexOption.IGNORE_CASE), "")
            .let { x -> if (Regex("^the (?:driver|passenger|rear|front|back|left|right)", RegexOption.IGNORE_CASE).containsMatchIn(x)) x.substring(4) else x }
        if (first.isEmpty() || second.isEmpty()) return t
        // "remind me at 6 pm no wait 7 pm to feed the dog": only the time changed.
        Regex("^(\\d{1,3}(?:[:.]\\d{1,2})?\\s*(?:am|pm|a m|p m|baje|o'clock|degrees?|percent|%)?)(\\s.*)?$", RegexOption.IGNORE_CASE).matchEntire(second)?.let { sm ->
            val num = Regex("\\d{1,3}(?:[:.]\\d{1,2})?\\s*(?:am|pm|a m|p m|baje|o'clock|degrees?|percent|%)?", RegexOption.IGNORE_CASE).findAll(first).lastOrNull()
            if (num != null) return (first.substring(0, num.range.first) + sm.groupValues[1].trim() + first.substring(num.range.last + 1) + sm.groupValues[2]).replace(Regex("\\s+"), " ").trim()
        }
        // "twenty two no wait twenty four": number words replace number words.
        val numW = Regex("^(?:(?:zero|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety|hundred|point|and)\\s*)+$", RegexOption.IGNORE_CASE)
        if (numW.matches(second)) {
            val fm = Regex("(?:\\b(?:zero|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety|hundred|point)\\b\\s*)+", RegexOption.IGNORE_CASE).findAll(first).lastOrNull()
            if (fm != null) return (first.substring(0, fm.range.first) + second + " " + first.substring(fm.range.last + 1)).replace(Regex("\\s+"), " ").trim()
        }
        // "call mom no wait priya", "open the driver window no wait passenger": a word or two replaces what it corrects.
        // "message mom i'm late no i'm early": the message changed, not the person.
        Regex("^((?:please )?(?:send |write )?(?:an? )?(?:message|text|msg|sms|whatsapp)(?: to)? \\S+(?: \\S+)?? )(?:that |saying )?(.+)$", RegexOption.IGNORE_CASE).matchEntire(first)?.let { fm ->
            if (findContact(second.split(' ').first()) == null && !Regex("^(?:message|text|call|send|msg)\\b", RegexOption.IGNORE_CASE).containsMatchIn(second) && findContact(fm.groupValues[1].trim().split(' ').last()) != null)
                return fm.groupValues[1] + second
        }
        val sw = second.replace(Regex(" (?:one|wala|wali|window|door|seat|side)$", RegexOption.IGNORE_CASE), "").split(Regex("\\s+"))
        if (sw.size <= 2 && !Regex("^(?:close|shut|open|turn|switch|set|make|play|call|lock|unlock|start|stop|navigate|go|take|send|text|message|remind|band|khol|chalu|bajao)\\b", RegexOption.IGNORE_CASE).containsMatchIn(second)) {
            val zoneW = Regex("\\b(?:driver|passenger|rear|front|back|left|right|all)(?:\\s+(?:driver|passenger|rear|front|back|left|right))*\\b", RegexOption.IGNORE_CASE)
            val fz = zoneW.findAll(first).lastOrNull()
            return if (zoneW.containsMatchIn(second) && fz != null) first.substring(0, fz.range.first) + second + first.substring(fz.range.last + 1)
            else first.substringBeforeLast(' ', "") .let { if (it.isEmpty()) second else "$it $second" }
        }
        val pro = Regex("^(.+?) (it|them|that)( .*)?$", RegexOption.IGNORE_CASE).matchEntire(second) ?: return second
        val obj = first.replace(Regex("^(?:please |can you |could you )?(?:turn on|turn off|switch on|switch off|turn|switch|open|close|shut|lock|unlock|start|stop|raise|lower|roll up|roll down|put up|put down)\\s+", RegexOption.IGNORE_CASE), "")
        if (obj == first) return second
        return pro.groupValues[1] + " " + obj + pro.groupValues[3]
    }

    private var spokenRaw = ""
    private var turnNo = 0
    /** The turn in which [undo] was last set: "never mind" only reverses what was just done. */
    private var undoTurn = -1
    /** This turn corrects the previous one ("no, the back left one", "actually turn it off"). */
    private var correcting = false
    /** The last thing Gem did of any kind (a car action, a call, a route), for corrections. */
    private var lastDone: Parse? = null
    /** What the last status question was about ("is the AC on?" then "turn it off"). */
    private var lastSubject: Parse? = null
    /** The text of the last note or reminder, so "no, make it 7 pm" can move it. */
    private var lastNoteText: String? = null

    /**
     * "No, the back left one", "wait, close it", "actually make it 24": a reply that corrects what Gem just did. The lead
     * word goes, and the rest is read as a follow-up to the last action.
     */
    private fun crossTurn(t: String): Pair<String, Boolean> {
        // "No, the AC" corrects what went before; "no AC", "no music please" asks for less of it.
        if (!Regex("^\\s*no\\s*,", RegexOption.IGNORE_CASE).containsMatchIn(t) && (Rules.unwanted(Normalizer.normalize(t)) != null || Rules.keepsAirOut(t))) return t to false
        if (lastDone == null && lastAction == null && lastSubject == null) {
            val m = CORRECTION_LEAD.find(t) ?: return t to false
            val rest = t.substring(m.range.last + 1).trim(' ', ',', '.')
            // Nothing came before, so "no lights on in the building" corrects nothing.
            if (m.value.trim().equals("no", true) && NO_NOUN.containsMatchIn(rest)) return t to false
            return (if (rest.split(' ').size >= 2 && !UNDO_THAT.matches(Text.fold(rest))) rest else t) to false
        }
        if (pending != null && pending !is Pending.Confirm) return t to false
        val m = CORRECTION_LEAD.find(t) ?: return t to false
        val rest = t.substring(m.range.last + 1).trim(' ', ',', '.')
        if (rest.isEmpty() || UNDO_THAT.matches(Text.fold(rest))) return t to false
        pending = null
        return rest to true
    }

    /** Requests that are taken back before they are made, and "never mind" right after an action. */
    private fun guard(spoken: String): Reply? {
        val f = Text.fold(spoken).trim().trimEnd('.', '!', '?', ' ')
        if (pending != null && pending!!.expires >= clock()) return null
        if (KIDDING.containsMatchIn(f)) return say("Ha, okay. I won't do anything.", "ठीक है, मैं कुछ नहीं करूँगी।", Kind.CHAT, intent = "assistant.chatter")
        if (UNDO_THAT.matches(f)) {
            val last = lastReply
            if (last?.kind == Kind.ACTION && last.intent == "ivi.call" && env.hangUp()) return say("Okay, call ended.", "ठीक है, कॉल काट दी।", intent = "ivi.hangup", screen = "call")
            if (last?.kind == Kind.ACTION && undo != null && undoTurn == turnNo - 1) return assistant(Parse("assistant.undo"))
            return null
        }
        // "Open the window, actually close it, forget it": the whole request was taken back.
        // "AC chalta rehne do" keeps the AC running; only a bare "rehne do" takes something back.
        if (TAKEN_BACK.containsMatchIn(f) && !KEEP_SO.containsMatchIn(f) && f.split(' ').size >= 3 && !Regex("\\b(?:but|instead|lekin|remind|note)\\b|लेकिन").containsMatchIn(f))
            return if (TAKE_BACK.matches(f.lowercase()) && (undo != null && undoTurn == turnNo - 1 || lastReply?.intent in NAV_DONE || sosTurn >= turnNo - 2)) dialog(Parse("dialog.negated")) else say("Okay, I'll leave it.", "ठीक है, रहने देती हूँ।", Kind.CHAT, intent = "dialog.negated")
        // "Never mind the SOS", "cancel that defrost request", "don't play anything, just keep quiet": nothing to do.
        val keepQuiet = Regex("\\b(?:just|bas) (?:keep|stay|be) (?:quiet|silent)|\\b(?:just|bas) (?:relax|chill|leave it)|\\bchup(?:chap)? rehne do").containsMatchIn(f)
        if (Rules.isCap(f) || Rules.isNavDrop(f) || Rules.keepsAirOut(f)) return null
        if (lastReply?.intent == "ivi.send" && lastReply?.kind == Kind.ACTION && SEND_TALK.matches(f)) return null
        // "Don't lock the doors by yourself", "don't draw more than ten amps": settings, said as a no.
        if (nlu.top(spoken)?.let { (label, p) -> p >= 0.5 && (nlu.isSetting(label, spoken) || label == "ivi.reject" || label == "ivi.hangup") } == true) return null
        if (DROP_REQUEST.containsMatchIn(f) && (keepQuiet || !Regex("\\b(?:but|instead|just|only|rather|lekin|bas)\\b|,|बस|लेकिन").containsMatchIn(f)) && !Regex("\\b(?:forget to|let me forget|forget my|remind)\\b").containsMatchIn(f))
            return say("Okay, I won't.", "ठीक है, नहीं करूँगी।", Kind.CHAT, intent = "dialog.negated")
        return null
    }
    /** Said while SOS counts down: is all of it a "stop"? "He's not breathing" and "please hurry now" are not. */
    fun callsOffSos(text: String): Boolean = Said.callsOff(text) || CALL_OFF.matches(Text.fold(Normalizer.stripWake(text)).trim().trimEnd('.', '!', '।'))

    private fun turn(raw: String, tokens: List<String>, lang: Lang): Reply {
        val short = Text.fold(raw).trim().trimEnd('.', '!', '।')
        // "Cancel!", "stop", "nahi nahi" while the call for help counts down.
        if (sosTurn >= turnNo - 2 && CALL_OFF.matches(short) && env.cancelSos()) { sosTurn = -10; pending = null; return say("SOS cancelled. Say \"SOS\" any time.", "SOS रद्द कर दिया। ज़रूरत हो तो \"SOS\" कहिए।", Kind.CHAT, intent = "ivi.sos") }
        // A no from somebody who isn't well is not the end of it.
        if (SAYS_NO.matches(short)) when (lastReply?.intent) {
            "safety.talk" -> { pending = Pending.Who("ivi.call", null, null, ttl()); return say("That's alright. They're there whenever you want, day or night: 1 4 4 1 6. Is there someone you trust that I can call instead?", "कोई बात नहीं। जब चाहें, दिन हो या रात: 1 4 4 1 6। क्या कोई अपना है जिसे मैं कॉल कर दूँ?", Kind.ASK, intent = "safety.stay", expect = true) }
            "safety.drunk" -> { pending = Pending.Suggest(Parse("ivi.nearby", slots = mapOf("place" to "hotel")), ttl()); return say("Okay, but please leave the car here tonight. Shall I find a hotel nearby?", "ठीक है, पर आज गाड़ी यहीं रहने दीजिए। पास में होटल ढूँढूँ?", Kind.ASK, intent = "safety.hotel", expect = true) }
        }
        pending?.let { p ->
            pending = null
            if (p.expires >= clock()) resolvePending(p, raw, tokens)?.let { return it }
        }
        // "What should I do after an accident?", "chest pain kya karna chahiye": asked, not declared. Offer the call, don't start it.
        if (SOS_ADVICE.containsMatchIn(Text.fold(raw).lowercase()) && (isSos(raw.replace(SOS_ADVICE, " ")) || Regex("chest pain|heart attack|seene mein dard|सीने में दर्द|breathing|saans|सांस|bleeding|khoon|खून|accident|एक्सीडेंट|injur|ghayal|घायल|faint|behosh|बेहोश").containsMatchIn(Text.fold(raw).lowercase()))) {
            pending = Pending.Confirm(Parse("ivi.sos"), null, ttl())
            return say("If anyone is hurt or it's serious, stop somewhere safe and get help now. Say yes and I'll call emergency services and text your emergency contact.",
                "अगर कोई घायल है या हालत गंभीर है, तो सुरक्षित जगह रुकिए और तुरंत मदद लीजिए। हाँ कहिए तो मैं इमरजेंसी सेवा को कॉल और आपके इमरजेंसी कॉन्टैक्ट को मैसेज कर दूँगी।", Kind.ASK, intent = "dialog.ask_help", expect = true)
        }
        // Somebody's life, health or safety comes before anything else that could be read into the words.
        val own = !SOMEONES_WORDS.containsMatchIn(Text.fold(raw).trim())
        if (own) care(raw)?.let { return it }
        emergency(raw)?.let { return it }
        val sent0 = Text.fold(raw)
        if (lastReply?.intent == "ivi.send" && lastReply?.kind == Kind.ACTION && SEND_TALK.matches(sent0.trim().trimEnd('.', '!')))
            return say("It has already been sent, so I can't take it back.".takeIf { Regex("\\b(?:don'?t|do not|no|cancel|stop|mat|nahi)\\b|मत|नहीं").containsMatchIn(sent0) } ?: "It's already on its way.",
                "मैसेज जा चुका है।", Kind.CHAT, intent = "ivi.send")
        overheating(raw)?.let { return it }
        // "There is a fire", with nothing more: where, is worth one question.
        if (HOW_LOUD.matches(sent0.trim().trimEnd('?', '.', '।'))) env.volume()?.let { v -> return say("The volume is at $v.", "वॉल्यूम $v पर है।", Kind.ANSWER, Tier.STATE, "media.volume.get") }
        if (own && NUMB.containsMatchIn(sent0)) return dialog(Parse("dialog.ask_help"))
        // Just a number, and too high or low for the temperature: of what?
        if (pending == null && lastAction == null && BARE_NUMBER.matches(sent0.trim())) Normalizer.normalize(raw).quantities.singleOrNull()?.takeIf { it.unit == null && it.value !in 16.0..28.0 }?.let { q ->
            return say("What should I set to ${q.value.toFloat().fmt()}? The volume, the brightness, a window?", "क्या ${q.value.toFloat().fmt()} पर सेट करूँ? वॉल्यूम, ब्राइटनेस, या खिड़की?", Kind.ASK, intent = "dialog.ask_what", expect = true) }
        if (own && A_FIRE.containsMatchIn(sent0)) return dialog(Parse("dialog.ask_help"))
        if (!own && EMAIL.containsMatchIn(sent0)) SmallTalk.notOurs(sent0)?.let { return line(it, raw) }
        if (own) (SmallTalk.toGem(sent0, seed(raw)) ?: SmallTalk.toGem(Text.fold(spokenRaw), seed(raw)) ?: SmallTalk.notOurs(sent0) ?: SmallTalk.sum(raw) ?: SmallTalk.timeIn(sent0))?.let { return line(it, raw) }
        if (own && !WANTED.containsMatchIn(sent0) && NOT_ASKED.containsMatchIn(sent0) || A_FAVOURITE.containsMatchIn(sent0) && !OF_MUSIC.containsMatchIn(sent0) || FOOD.containsMatchIn(sent0) && !WANTS_FOOD.containsMatchIn(sent0)) return listening(raw)
        // A new noise, a smell, a feeling that something is off: what the car itself reports, and somebody to look at it.
        // "What does the yellow light with an exclamation mark mean?": the two it can be, and what to do about each.
        if (WARNING_LIGHT.containsMatchIn(sent0) && !LIGHT_ON_CAR.containsMatchIn(sent0)) return if (EXCLAIM.containsMatchIn(sent0))
            say("A yellow one in a horseshoe shape is tyre pressure. " + state(Parse("status.tpms.get", lang = lang), raw, tokens).en + " A red (!) in a circle is the brakes: stop safely and don't drive on.",
                "पीली, घोड़े की नाल जैसी हो तो टायर प्रेशर है। गोल घेरे में लाल (!) हो तो ब्रेक है: सुरक्षित जगह रुकिए और आगे मत चलाइए।", Kind.ANSWER, intent = "manual.warning_light")
            else say("Red means stop somewhere safe and get help; yellow means have it checked soon. " + state(Parse("status.warnings.get", lang = lang), raw, tokens).en + " What does the symbol look like?",
                "लाल मतलब सुरक्षित जगह रुककर मदद लीजिए; पीली मतलब जल्द जाँच करवाइए। निशान कैसा दिख रहा है?", Kind.ANSWER, intent = "manual.warning_light", expect = true)
        if (KEY_BATTERY.containsMatchIn(sent0)) manualReply("key fob battery", emptyList())?.let { return it }
        if (own && OTHER_BATTERY.containsMatchIn(sent0)) return if (isQuestion(raw, tokens) || A_REQUEST.containsMatchIn(" $sent0 ")) say("I can only see this car's battery, not your phone's.", "मुझे सिर्फ़ गाड़ी की बैटरी दिखती है, फ़ोन की नहीं।", Kind.UNSUPPORTED, intent = "assistant.outofscope") else listening(raw)
        if (PLUG_Q.matches(sent0.trim().trimEnd('?', '.', '।'))) return when {
            env.powertrain == "EV" -> say("Yes, it's fully electric: it charges from a wall box or a fast charger. Say \"battery\" to hear how much is left.", "हाँ, यह पूरी तरह इलेक्ट्रिक है: घर के चार्जर या फ़ास्ट चार्जर से चार्ज होती है।", Kind.ANSWER, intent = "manual.charging")
            env.powertrain == "PHEV" -> say("It runs either way, but plug it in when you can: short trips are then all electric.", "बिना चार्ज के भी चलेगी, पर जब हो सके प्लग इन कीजिए: छोटे सफ़र पूरे इलेक्ट्रिक होंगे।", Kind.ANSWER, intent = "manual.charging")
            env.powertrain.endsWith("HEV") -> say("No, it never needs plugging in. The hybrid battery charges itself while you drive and brake.", "नहीं, इसे प्लग इन करने की ज़रूरत नहीं। हाइब्रिड बैटरी चलते और ब्रेक लगाते समय ख़ुद चार्ज होती है।", Kind.ANSWER, intent = "manual.charging")
            else -> say("No, there's nothing to plug in. It runs on fuel.", "नहीं, इसमें प्लग इन करने को कुछ नहीं। यह ईंधन से चलती है।", Kind.ANSWER, intent = "manual.charging")
        }
        if (ODD.containsMatchIn(sent0)) { val w = state(Parse("status.warnings.get", lang = lang), raw, tokens); pending = Pending.Suggest(Parse("ivi.nearby", slots = mapOf("place" to "car service center")), ttl())
            return w.copy(en = "${w.en} But the sensors don't notice everything: if it's new, drive gently and have it checked. Shall I find a service centre?", hi = "${w.hi} पर सेंसर सब कुछ नहीं पकड़ते: अगर नया है तो धीरे चलाइए और दिखा लीजिए। सर्विस सेंटर ढूँढूँ?", kind = Kind.ASK, intent = "status.warnings.get", expectReply = true) }
        electricTalk(raw, tokens)?.let { return it }
        Text.fold(raw).trim().let { q ->
            Asked.answer(q, env.manual.topics)?.let { (en, hi) -> lastManualTitle = Asked.EN; return say(en, hi, Kind.ANSWER, Tier.MANUAL, "manual.answer", "manual:${if (lang == Lang.HI) Asked.HI else Asked.EN}") }
            if (env.manual.topics.any { it.title == Asked.EN }) Asked.same(q)?.let { s -> manualReply(s, Normalizer.normalize(s).tokens)?.let { return it } }
        }
        plainly(raw, tokens, lang)?.let { return it }
        reasonFirst(raw)?.let { return turn(it, Normalizer.normalize(it).tokens, lang) }
        equipped(raw)?.let { return it }
        later(raw)?.let { return it }
        conditional(raw)?.let { return it }
        if (Text.fold(raw).startsWith("check ") && !isQuestion(raw, tokens)) stateByWords(raw)?.let { return it }
        if (CAL_ADD.containsMatchIn(Text.fold(raw)) && !isQuestion(raw, tokens)) return calendarAdd(raw)
        if (CALENDAR.containsMatchIn(Text.fold(raw)) && !Regex("charg|चार्ज").containsMatchIn(Text.fold(raw)) && !MESSAGING.containsMatchIn(Text.fold(raw)) && !Regex("\\b(?:remind|reminder|yaad|note|notes)\\b|याद|नोट").containsMatchIn(Text.fold(raw)) && !Regex("\\b(?:app|screen)\\b|ऐप|स्क्रीन").containsMatchIn(Text.fold(raw))) return agenda()
        chargeOrService(raw)?.let { return it }
        if (!PLAY_FIRST.containsMatchIn(raw.trim()) && !isQuestion(raw, tokens) && tokens.size <= 9 && TONE_CHANGE.containsMatchIn(Text.fold(raw))) TONE.find(Text.fold(raw))?.let { m ->
            return execute(Parse(if (m.value.lowercase() in setOf("bass", "बेस")) "media.bass.set" else "media.treble.set", confidence = 1.0, source = "rules", lang = lang, text = raw), raw, tokens) }
        // Only a CNG car has a gas pressure; anywhere else "the pressure" is the tyres'.
        if (env.powertrain != "CNG" && PRESSURE.containsMatchIn(Text.fold(raw)) && nlu.parse(raw).intent.startsWith("cng.")) return execute(Parse("status.tpms.get", confidence = 1.0, source = "rules", lang = lang, text = raw), raw, tokens)
        if (!PLAY_FIRST.containsMatchIn(raw.trim())) manualTalk(raw)?.let { return it }
        fineReading(raw, tokens)?.let { return it }
        // "Is there any other way to get there?": asked, but there is something to show.
        nlu.top(raw)?.takeIf { it.second >= 0.7 && ONLY_SHOWS.matches(it.first) && !it.first.endsWith(".get") && it.first != "ivi.distance" && it.first != "ivi.eta" }?.let { (l, p) -> return execute(Parse(l, confidence = p, source = "model", lang = lang, text = raw), raw, tokens) }
        val folded = Text.fold(raw)
        // "Where is the spare tyre kept" is not a song request: playing music needs a word about music or playing.
        val parse = nlu.parse(raw).let { p -> if (p.source != "rules" && p.source != "names" && (p.intent.startsWith("media.content") || p.intent == "media.play" || p.intent == "media.resume") && !MEDIA_WORDS.containsMatchIn(folded)) Parse(Parse.UNKNOWN, confidence = 0.0, text = raw) else p }
            .let { p -> if (p.intent == "ivi.call" && p.slots["contact"] == null) thenCall(raw) ?: p else p }
            // "Move it back" right after "move the seat forward": the words say what, the conversation says of what.
            .let { p -> if (p.isUnknown && nlu.top(raw)?.first == com.gemai.gemvoice.nlu.IntentModel.CONTEXT && (lastAction != null || lastDone != null)) (it(raw)?.let { nlu.literal(it) } ?: nlu.literal(raw)).takeUnless { it.isUnknown || it.confirm } ?: p else p }
            // "Seat garam mat karo" is not "cool the seat": what must not be done is not done, nor its opposite.
            .let { p -> if (DONT_END.containsMatchIn(folded.trim().trimEnd('.', '!', '।')) && isCarIntent(p.intent) && !p.isCompound && !p.intent.endsWith(".off") && !p.intent.endsWith(".get")) Parse("dialog.negated", confidence = 1.0, source = "rules", lang = lang, text = raw) else p }
        // "Rear left close kar do" with that door shut and its window down: the window is meant.
        if (parse.intent == "body.door.close" && !Regex("\\b(?:doors?|gate|darwa+z[aei]+n?|phaatak)\\b|दरवाज|दरवाज़|गेट|डोर").containsMatchIn(folded)) nlu.literal(raw).takeIf { it.intent == "window.close" }?.let { w ->
            val open = s.windows.run { when (w.zone) { "rear_left" -> rl; "rear_right" -> rr; "passenger" -> fr; "driver" -> fl; else -> 0f } }
            if (open > 0f) return execute(w, raw, tokens)
        }
        // "Dikki mein kitne bag aa jayenge?": how many is asked; nothing opens for it.
        if (HOW_MANY.containsMatchIn(folded) && isCarIntent(parse.intent) && !parse.isCompound && !parse.intent.endsWith(".get") && parse.quantities.isEmpty()) return manualReply(raw, tokens) ?: stateByWords(raw) ?: unknown(raw, tokens)
        // "Did I close the boot before leaving?": how it is now answers it.
        if (DID_I.containsMatchIn(folded)) liveFact(raw, tokens)?.let { return it }
        // A story, not a request ("they turned off the lights during the match"): nothing in the car moves for it.
        if (SOME_OTHER_TIME.containsMatchIn(folded.trim().trimEnd('.', '!')) && !parse.intent.startsWith("note.") && !A_REQUEST.containsMatchIn(" $folded ")) return listening(raw)
        if (AT_HOME.containsMatchIn(folded) && !Regex("follow[ -]me").containsMatchIn(folded) && !HOME_OK.containsMatchIn(folded) && !isQuestion(raw, tokens))
            return say("I can only control this car, not things at home.", "मैं सिर्फ़ इस गाड़ी की चीज़ें चला सकती हूँ, घर की नहीं।", Kind.UNSUPPORTED, intent = "assistant.outofscope")
        if (story(folded) && !(parse.source == "rules" && parse.intent == "wiper.front.off") && !parse.isCompound && nlu.sure(parse) < 0.5) return listening(raw)
        // "Petrol has become so expensive", "there is no good restaurant in this town": said, not asked.
        if (parse.intent.startsWith("ivi.") && A_REMARK.containsMatchIn(folded.trim()) && !isQuestion(raw, tokens)) return listening(raw)
        // "No parking here", "no signal": a remark. ("No music" and "no AC" were understood above.)
        if (NO_REMARK.containsMatchIn(folded.trim()) && parse.source != "rules" && !OFF_WORD.containsMatchIn(parse.intent)) return listening(raw)
        // Reporting or joking is not a request ("I love open windows in winter, said no one").
        if (NOT_A_COMMAND.containsMatchIn(folded) && !(parse.source == "rules" && parse.intent == "media.next")) return say("Understood.", "ठीक है।", Kind.CHAT, intent = "assistant.chatter")
        // Video on the driver's screen while the car is moving: never.
        if (s.speedKmh > 0 && Regex("\\b(video|movie|film|youtube|netflix)\\b|वीडियो|मूवी|फिल्म", RegexOption.IGNORE_CASE).containsMatchIn(folded) && !isQuestion(raw, tokens))
            return say("I can't play video while the car is moving. I'll keep the driver screen clear.", "गाड़ी चलते समय वीडियो नहीं चला सकती। ड्राइवर स्क्रीन साफ़ रहेगी।", Kind.REFUSED, intent = "media.video")
        // Drive modes belong to the drive selector, not to voice.
        if (DRIVE_MODE_SET.containsMatchIn(folded) && !Regex("\\b(?:pet|dog|camp|night|hybrid|nap|rest|sleep|guest|cabin|seat|passenger)\\b").containsMatchIn(folded) && !isQuestion(raw, tokens))
            return say("Drive modes are changed with the drive mode button, not by voice, so the car's behaviour never changes unexpectedly. Right now it's in Standard.",
                "ड्राइव मोड बटन से बदलता है, आवाज़ से नहीं। अभी स्टैंडर्ड मोड है।", Kind.UNSUPPORTED, intent = "drive.mode.set", screen = "car")
        // Shopping, ordering and bookings are outside what a car assistant does: say so instead of guessing.
        if (OUT_OF_SCOPE.containsMatchIn(folded) && !(correcting && lastDone?.intent?.startsWith("note.") == true) && !parse.intent.startsWith("note.") && parse.intent != "ivi.send" && parse.intent != "ivi.reminder" && !Regex("remind|yaad|note").containsMatchIn(folded))
            return say("I can't do that from the car. I can navigate to a restaurant or a shop if you like.", "यह मैं कार से नहीं कर सकती। चाहें तो किसी रेस्टोरेंट या दुकान का रास्ता बता दूँ।", Kind.UNSUPPORTED, intent = "assistant.outofscope")
        // Plain status questions are answered from the car's live state.
        if (!((parse.intent.endsWith(".get") || parse.intent == "media.now_playing") && parse.confidence >= 0.6 && !parse.isUnknown) && !(parse.source == "rules" && parse.intent in setOf("ivi.service", "ev.view.energy_flow"))) liveFact(raw, tokens)?.let { subjectOf(parse)?.let { p -> lastSubject = p }; return it }
        // "The boot is open": somebody noticed, nobody asked for it to be opened again.
        if (IT_IS.matches(folded.trim().trimEnd('.', '!')) && !parse.isUnknown && isCarIntent(parse.intent) && !parse.intent.endsWith(".get")) {
            (stateByWords(raw) ?: STATUS_OF.entries.firstOrNull { parse.intent.startsWith(it.key) }?.let { state(Parse(it.value, zone = parse.zone, lang = parse.lang), raw, tokens) })?.let { subjectOf(parse)?.let { p -> lastSubject = p }; return it }
        }
        // A bare status noun ("inside temperature", "battery") is a question.
        if ((parse.isUnknown || parse.confidence < 0.5) && !isQuestion(raw, tokens)) stateByWords(raw)?.let { return it }
        // A lone zone ("front passenger") with nothing to apply it to: ask, don't guess a seat.
        if (parse.source == "retrieval" && lastAction == null && pending == null && lastManualWords.isEmpty() && tokens.filterNot { it in ZONE_FILLER || it.startsWith("#") }.let { it.isNotEmpty() && it.size <= 2 && nlu.mentionOf(it) != null })
            return say("Which control do you mean for that seat?", "उस सीट के लिए कौन सा कंट्रोल?", Kind.ASK, intent = "dialog.ask_what", expect = true)
        // "Can this car park itself?" asks what it can do.
        if (CAPABLE.containsMatchIn(folded) && !parse.intent.endsWith(".get")) return manualReply(raw, tokens) ?: unknown(raw, tokens)
        if (parse.slots["wakeOnly"] == "true") return say("Yes? How can I help?", "जी, बताइए?", Kind.CHAT, intent = "assistant.wake", expect = true)
        if (lastReply?.intent == "media.pause" && CARRY_ON.matches(folded.trim().trimEnd('.', '!'))) return execute(Parse("media.resume", text = raw), raw, tokens)
        followUp(raw, tokens, parse)?.let { return it }
        // Not clearly one thing as a whole: a reason with a request behind it?
        if (parse.source != "rules" && (parse.isUnknown || parse.confirm || nlu.sure(parse) < 0.6) && !isQuestion(raw, tokens)) reasoned(raw, parse)?.let { return it }

        // "How do I get to Marine Drive?", "can we listen to Bohemian Rhapsody?": asked as a question, meant as a request.
        val question = isQuestion(raw, tokens) && parse.source != "names" && !(parse.intent.startsWith("media.content") && PLAY_FIRST.containsMatchIn(raw.trim())) && !(parse.source == "rules" && parse.intent == "ivi.service") && !((parse.source == "grammar" || parse.source.contains("model")) && !parse.intent.endsWith(".get") && POLITE.containsMatchIn(Text.fold(raw)))
        if (!question && (parse.isUnknown || parse.confirm)) vague(raw)?.let { return it }
        val mq = manualQuery(raw, tokens)
        // "Why…", "what's the difference…", "suggest…": these want an explanation, not a reading or a command. An AI model
        // answers them with the manual as its facts; the manual's own answer stays as the reply if no model is reachable.
        if (open(raw) && (parse.isUnknown || parse.confidence < 0.8 || parse.intent.endsWith(".get") || parse.intent.startsWith("status."))) {
            val fromManual = if (env.manual.strong(mq)) manualReply(raw, tokens) else null
            return (fromManual ?: unknown(raw, tokens)).copy(needsAi = true, aiContext = aiContext(raw))
        }
        if (question) {
            // "How do I open the boot?" is a question about the car, not a request to open it.
            if (howTo(raw)) {
                manualReply(raw, tokens)?.let { return it }
                if (!parse.isUnknown && isCarIntent(parse.intent)) return say("I can do that for you: just say \"${nlu.describe(parse, Lang.EN).lowercase()}\".",
                    "मैं कर सकती हूँ, बस कहिए: \"${nlu.describe(parse, Lang.HI)}\"।", Kind.ANSWER, intent = "manual.howto")
            }
            stateByWords(raw)?.let { return it }
            // A question never runs a car action: "is the car locked?" reads the lock, it doesn't lock.
            if (!parse.isUnknown && !parse.isCompound && isCarIntent(parse.intent) && !parse.intent.endsWith(".get") && !env.manual.strong(mq)) {
                STATUS_OF.entries.firstOrNull { parse.intent.startsWith(it.key) }?.let { lastSubject = parse.copy(quantities = emptyList()); return state(Parse(it.value, zone = parse.zone, lang = parse.lang), raw, tokens) }
            }
            // A question about something Gem controls is answered, never acted on.
            if (!parse.isUnknown && !parse.isCompound && isCarIntent(parse.intent) && parse.confidence >= 0.5 && !parse.intent.endsWith(".get") && !env.manual.strong(mq) && !howTo(raw))
                return manualReply(raw, tokens) ?: env.manual.loose(mq)?.let { manualFrom(it, mq) } ?: state(Parse("status.summary", lang = parse.lang), raw, tokens)
            evOnly(raw, mq)?.let { return it }
            // A technical question the manual clearly covers beats a weak or unrelated command guess.
            val getter = parse.intent.endsWith(".get") || parse.intent.startsWith("status.")
            if (env.manual.strong(mq) && (!getter || parse.confidence < 0.6 || parse.confirm) && !parse.intent.startsWith("assistant.time"))
                manualReply(raw, tokens)?.let { return it }
            if (getter && parse.source == "retrieval" && parse.confidence < 0.5) return unknown(raw, tokens)
        } else if (parse.isUnknown || parse.confirm && parse.confidence < 0.6) {
            // Statements about the car ("my brakes are squealing") are answered from the manual's fault finding.
            if (env.manual.strong(mq)) manualReply(raw, tokens)?.let { return it }
        }

        // "What did Priya send": that person's message, not all of them.
        if (parse.intent == "ivi.read" && parse.source.contains("model")) people(raw)?.let { return it }
        // The trained model recognised a question for the manual, or something no car assistant does.
        when (parse.slots["kind"]) {
            com.gemai.gemvoice.nlu.IntentModel.MANUAL -> (manualReply(raw, tokens) ?: env.manual.loose(manualQuery(raw, tokens))?.let { manualFrom(it, manualQuery(raw, tokens)) })?.let { return it }
            // Talk that isn't a request ("my brother's car has a big sunroof"): nothing in the car moves.
            com.gemai.gemvoice.nlu.IntentModel.CHATTER -> return (if (parse.confidence < 0.7 && isQuestion(raw, tokens)) manualReply(raw, tokens) else null)?.copy(needsAi = true, aiContext = aiContext(raw)) ?: listening(raw)
            com.gemai.gemvoice.nlu.IntentModel.CONTEXT -> return vague(raw) ?: say("Which one do you mean? Tell me the whole thing and I'll do it.", "किसकी बात कर रहे हैं? पूरा बताइए, मैं कर दूँगी।", Kind.ASK, intent = "dialog.ask_what", expect = true)
            com.gemai.gemvoice.nlu.IntentModel.OUT_OF_SCOPE -> return say("I can't do that from the car. I can navigate to a restaurant or a shop if you like.", "यह मैं कार से नहीं कर सकती। चाहें तो किसी रेस्टोरेंट या दुकान का रास्ता बता दूँ।", Kind.UNSUPPORTED, intent = "assistant.outofscope")
        }
        // "Is the AC on?" then "turn it off".
        if (parse.intent.endsWith(".get")) subjectOf(parse)?.let { lastSubject = it }
        return when {
            parse.isCompound -> compound(parse)
            parse.isUnknown -> unknown(raw, tokens)
            parse.slots["missing"] == "true" -> fillIn(parse, raw, tokens)
            // Showing something is no risk: better a wrong screen than a question about it.
            parse.confirm && parse.confidence >= 0.3 && (ONLY_SHOWS.matches(parse.intent) || parse.intent in setOf("media.next", "media.previous", "media.pause")) -> execute(parse.copy(confirm = false), raw, tokens)
            // Nothing to charge on a petrol car: say so instead of making sure.
            parse.confirm && parse.intent.startsWith("ev.") && env.powertrain != "EV" -> execute(parse.copy(confirm = false), raw, tokens)
            parse.confirm -> askToConfirm(parse)
            // Heard through noise or by the offline ear: a window, a door or a call needs two readings that agree, or a yes.
            unsureHearing && !parse.isCompound && RISKY.any { parse.intent.startsWith(it) } && !parse.intent.endsWith(".get") && !nlu.agreed(parse) && !agreedAsTyped(parse) -> {
                pending = Pending.Confirm(parse, null, ttl())
                didYouSay(parse, raw)
            }
            // "अलॉक", "अलोक": close to अनलॉक, but the car isn't unlocked on a guess.
            unsureHearing && parse.intent == "body.lock.unlock" && !UNLOCK_SAID.containsMatchIn(Text.fold(asSaid)) -> {
                pending = Pending.Confirm(parse, null, ttl())
                didYouSay(parse, raw)
            }
            // The recognisers heard different things: ask, unless it only shows something or is undone with a word.
            loneHearing && !parse.isCompound && !parse.intent.endsWith(".get") && !HARMLESS.containsMatchIn(parse.intent) && !ONLY_SHOWS.matches(parse.intent) && !clearAlone(parse, raw) -> {
                pending = Pending.Confirm(parse, null, ttl())
                didYouSay(parse, raw)
            }
            else -> execute(parse, raw, tokens)
        }
    }

    /**
     * "I need to pay the toll, lower my window": when the whole sentence is not clearly one thing, the request at its end
     * counts, provided it is a clear command by itself.
     */
    private fun reasoned(raw: String, whole: Parse): Reply? {
        if (pending != null || whole.isCompound || whole.intent.startsWith("note.") || whole.intent in setOf("ivi.send", "ivi.reply", "ivi.sos")) return null
        // Surely talk ("my brother has bought a car with a sunroof"): no part of it is a request.
        if (whole.slots["kind"] == com.gemai.gemvoice.nlu.IntentModel.CHATTER && nlu.sure(whole).coerceAtLeast(whole.confidence) >= 0.85 && !A_REQUEST.containsMatchIn(" ${Text.fold(raw)} ")) return null
        for ((head, tail) in com.gemai.gemvoice.nlu.Clauses.requests(raw)) {
            if (story(Text.fold(head)) && !A_REQUEST.containsMatchIn(" ${Text.fold(tail)} ") || AT_HOME.containsMatchIn(Text.fold(tail)) || isQuestion(tail, Normalizer.normalize(tail).tokens)) continue
            val p = nlu.parse(tail)
            val quick = lastAction != null && (PRONOUN_FLIP.matches(Text.fold(tail)) || BARE_FLIP.matches(Text.fold(tail)) || tail.split(' ').size <= 3 && Normalizer.normalize(tail).quantities.isNotEmpty())
            if (!quick && (p.isUnknown || p.confirm || p.slots["missing"] == "true" || p.confidence < 0.6 || p.intent.endsWith(".get") || p.intent.startsWith("dialog.") || p.intent.startsWith("assistant.") || p.intent == whole.intent && (p.zone == whole.zone || p.zone == null))) continue
            if (!quick && !(nlu.agreed(p) || nlu.sure(p) >= 0.6)) continue
            return turn(tail, Normalizer.normalize(tail).tokens, Normalizer.normalize(tail).lang)
        }
        return null
    }

    /** The request behind a plain statement ("I need to pay the toll, lower my window"), when it is a clear command by itself. */
    private fun reasonFirst(raw: String): String? {
        if (pending != null || isQuestion(raw, emptyList()) || raw.trimEnd().endsWith("?")) return null
        val cuts = com.gemai.gemvoice.nlu.Clauses.requests(raw).ifEmpty { return null }
        // Clear as it stands ("peeche ki doors par child lock laga do"): cutting it could only change what it means.
        val whole = nlu.parse(raw); val clear = !whole.isUnknown && !whole.isCompound && !whole.confirm && (whole.source == "rules" && !whole.intent.startsWith("comfort.") || nlu.agreed(whole) && nlu.sure(whole) >= 0.65)
        for ((head, tail) in cuts) {
            val h = Text.fold(head); val t = Text.fold(tail)
            if (!com.gemai.gemvoice.nlu.Clauses.isStatement(h) || story(h) || AT_HOME.containsMatchIn(t) || NOT_A_COMMAND.containsMatchIn(t)) continue
            if (lastAction != null && (PRONOUN_FLIP.matches(t) || BARE_FLIP.matches(t))) return tail
            // "…, not asking for directions now": what it is not about.
            if (t.startsWith("not ")) continue
            val p = nlu.parse(tail)
            if (p.intent == "ivi.destination" && p.slots.values.none { it.isNotBlank() }) continue // "lal qila jaana hai, rasta lagao": the first half says where
            if (p.isUnknown || p.confirm || p.slots["missing"] == "true" || p.intent.endsWith(".get") || p.intent.startsWith("dialog.") || p.intent.startsWith("assistant.") || p.intent.startsWith("comfort.")) continue
            if (clear && !p.isCompound && p.intent != whole.intent) continue
            // "Peeche ka sheesha ganda hai, paani maaro": the first half says which glass.
            if (!p.isCompound && p.intent != whole.intent && nlu.top(raw)?.let { (l, sure) -> sure >= 0.6 && l != p.intent && l == whole.intent && l.substringBefore('.') == p.intent.substringBefore('.') } == true) continue
            // "My brother has a new car | with a sunroof": the second half only names it.
            if (p.source != "rules" && !p.isCompound && !nlu.asks(tail)) continue
            if (p.isCompound || p.source == "rules" || nlu.agreed(p) && nlu.sure(p) >= 0.5) return tail
        }
        return null
    }

    /** "Move it back" after "move the seat forward": the same words with "it" named. */
    private fun it(raw: String): String? {
        val i = (lastAction ?: lastDone)?.intent ?: return null
        val thing = IT_NAMES.entries.firstOrNull { i.startsWith(it.key) }?.value ?: return null
        return Regex("\\b(?:it|ise|isko|use|usko)\\b|इसे|इसको|उसे|उसको", RegexOption.IGNORE_CASE).replaceFirst(raw, thing).takeIf { it != raw }
    }
    private val IT_NAMES = linkedMapOf("seat." to "seat", "window." to "window", "body.sunroof" to "sunroof", "body.trunk" to "boot", "body.door" to "door", "mirror." to "mirrors", "media.volume" to "volume",
        "hvac.relative.fan" to "fan", "hvac.fan" to "fan", "hvac.temp" to "temperature", "hvac.relative" to "temperature", "light.headlights" to "headlights", "wiper." to "wipers", "ui.brightness" to "screen brightness")

    /** What a note is to say: whatever follows "that", "ki" or a colon ("likh lo ki doodh lana hai"). */
    private val NOTE_BODY = Regex("(?:\\b(?:that|ki|saying)\\b|(?<!\\S)कि(?!\\S)|:|^(?:एक |ek )?(?:नोट|note) (?:बनाओ|बना लो|बना दो|लिखो|लिख लो|करो|कर लो|banao|bana lo|bana do|likho|likh lo|karo|kar lo))\\s+(\\S+\\s+\\S.*)$", RegexOption.IGNORE_CASE)

    private fun listening(raw: String) = line(SmallTalk.chatter(Text.fold(raw), seed(raw)), raw)

    /** What Gem says when there is nothing to do; an offer in it waits for a yes. */
    private fun line(l: SmallTalk.Line, raw: String): Reply {
        l.offer?.let { pending = Pending.Suggest(nlu.parse(it), ttl()) }
        return say(l.en, l.hi, l.kind, intent = l.intent, expect = l.expect).copy(needsAi = l.ai, aiContext = if (l.ai) aiContext(raw) else null)
    }
    /** Not the same words every time, but the same ones for the same sentence in the same place of a conversation. */
    private fun seed(raw: String) = raw.length * 7 + turnNo
    /** How often in a row Gem hasn't understood. */
    private var lost = 0

    /** Dictated, quoted or searched for: these words aren't the driver's own ("tell Mom I'm not breathing well", "play Die for You"). */
    private val SOMEONES_WORDS = Regex("^(?:please |gem |hey )*(?:send|message|text|whatsapp|msg|tell (?!me\\b|us\\b)|note|remind|search|play|write|reply|add|(?:set|make|create|take|put)(?: me)?(?: a| an| the)? (?:reminder|note|memo|alarm)|reminder)\\b|\\b(?:yaad dila\\w*|note (?:kar|likh|bana)\\w*|reminder (?:laga|set|bana)\\w*)\\b|नोट|याद दिला|रिमाइंडर|\\b(?:ko|को) (?:message|msg|text|whatsapp|bol\\w*|bata\\w*|likh\\w*|मैसेज|बोल|बता|लिख)|\\b(?:bajao|gaana (?:chala|laga|baja)\\w*)\\b|(?:बजाओ|गाना (?:चला|लगा|सुना))")
    /** Said about something else that only shares a word with a command. */
    private val PRESSURE = Regex(Text.pattern("^(?!.*\\b(?:cng|gas|cylinder|oil|fuel|brake|boost|turbo|coolant|blood)\\b)(?!.*(?:सीएनजी|गैस|सिलेंडर|ऑयल|ब्रेक)).*(?:\\bpressure\\b|प्रेशर)"), RegexOption.IGNORE_CASE)
    private val WARNING_LIGHT = Regex(Text.pattern("\\b(?:what|why|kya|kyu\\w*)\\b.*\\bexclamation (?:mark|sign|point|symbol)\\b|\\b(?:red|yellow|amber|orange|laal|lal|peel[aei]|warning|dashboard) (?:wal[aei] |rang ki )?(?:lights?|batti|lamp|symbol|icon|sign|nishaa?n)\\b(?=.*\\b(?:mean\\w*|matlab|why|what|kya|kyu\\w*|kyon|jal rah\\w*|come on|came on|flashing|blinking|blink|aa rah\\w*|aa gay\\w*)\\b)|\\b(?:what|why|kya|kyu\\w*|kyon)\\b.*\\b(?:red|yellow|amber|orange|laal|lal|peel[aei]|warning) (?:wal[aei] )?(?:lights?|batti|symbol|icon|sign|nishaa?n)\\b|(?:लाल|पीली|पीला|वॉर्निंग|चेतावनी) (?:वाली |रंग की )?(?:लाइट|बत्ती|निशान).*(?:क्यों|क्या|मतलब|जल रह)|(?:क्यों|क्या).*(?:लाल|पीली|वॉर्निंग|चेतावनी) (?:वाली )?(?:लाइट|बत्ती)"), RegexOption.IGNORE_CASE)
    /** "What colour is the red ambient light", "traffic light": not the dashboard's. */
    private val LIGHT_ON_CAR = Regex(Text.pattern("\\b(?:ambient|mood|head|fog|brake|traffic|signal|parking|hazard|dome|interior|indicator|cabin|abs|battery|oil|engine|tyre|tire|airbag|temperature|turn on|turn off|switch|jala do|band)\\b|ट्रैफिक|सिग्नल|मूड|हेड|फॉग"), RegexOption.IGNORE_CASE)
    private val EXCLAIM = Regex(Text.pattern("\\bexclamation\\b|\\bexclaim\\w*|\\(!\\)|\\bhorse ?shoe\\b|एक्सक्लेमेशन"), RegexOption.IGNORE_CASE)
    private val CARE_OF_CAR = Regex(Text.pattern("^(?:what|which|who|how|when|where|does|is|are|can|will|has|kitn\\w+|kya|kaun\\w*)\\b.*\\b(?:this|the|my|our) (?:car|vehicle)\\b|\\b(?:is|iss) (?:gaadi|gadi|car) (?:mein|me|ka|ki|ke|ko)\\b.*\\b(?:kitn\\w+|kya|kaun\\w*|kab|kahan|kaise)\\b|इस (?:गाड़ी|कार) (?:में|का|की|के|को).*(?:कितन|क्या|कौन|कब|कहां|कैसे)|^(?:how (?:do|can|should|would) (?:i|we|you)|how to|where (?:do|can) (?:i|we)|what should i use to|kaise|कैसे)\\b.*\\b(?:car|gaadi|gadi|camera|sensors?|seat|seats|carpet|dashboard|leather|upholstery|floor mats?|cup ?holder|wheels?|rims?|paint|mirrors?|windows?|sunroof|doors?|hinges?|filter|battery|engine|tyres?|tires?|wipers?|headlights?|bonnet|boot|charger|cable|belt|steering|ac|vents?|screen)\\b|(?:गाड़ी|कार|कैमरा|सीट|शीशा|पहिय|डैशबोर्ड|फिल्टर|इंजन).*कैसे|\\b(?:gaadi|gadi|car|camera|seat|sheesha|dashboard|filter|engine|wheel)\\b.*\\bkaise\\b"), RegexOption.IGNORE_CASE)
    private val DONT_END = Regex(Text.pattern("(?:^|\\s)(?:mat|मत) (?:kar\\w*|chala\\w*|khol\\w*|laga\\w*|badha\\w*|ghata\\w*|jala\\w*|कर\\S*|चला\\S*|खोल\\S*|लगा\\S*|बढ़ा\\S*|घटा\\S*|जला\\S*)(?: (?:do|dena|abhi|please|yaar|na|दो|देना|अभी))*$"), RegexOption.IGNORE_CASE)
    /** A numb arm, somebody who doesn't answer: it may be nothing, so it is asked once. */
    private val NUMB = Regex(Text.pattern("\\b(?:he|she|baby|child|son|daughter|father|mother|dad|mom|mum|papa|mummy|wife|husband|friend|passenger|driver|grandfather|grandmother)(?:'s)? (?:is |are |was )?(?:not|isn'?t|won'?t) (?:responding|responsive|answering me|moving)\\b(?!.*\\b(?:messages?|calls?|texts?|emails?|phone|whatsapp)\\b)|\\b(?:can'?t|cannot|can not|don'?t) feel (?:my|his|her) (?:left |right )?(?:arms?|legs?|face|hands?|side|body|feet)\\b|\\b(?:my|his|her) (?:whole )?(?:left |right )?(?:arm|leg|face|side|body) (?:has |is |went |going |gone |suddenly |all )+numb\\b|\\b(?:speech|face) (?:is )?(?:slurr\\w*|droop\\w*)\\b|\\b(?:haath|pair|chehra) sunn? (?:ho|pad)|(?:हाथ|पैर|चेहरा) सुन्न"), RegexOption.IGNORE_CASE)
    private val HOW_LOUD = Regex(Text.pattern("(?:^(?:and |so )?(?:what(?:'?s| is) the (?:current )?volume(?: level)?(?: at| on| set to| now| right now)*|how (?:loud|high) is (?:it|the (?:volume|music))(?: now| right now)?)$|^(?:abhi )?(?:volume|awaa?z)(?: ka level)? (?:abhi )?kitn[aie](?: pe| par)?(?: set)? hai(?: abhi)?$|^(?:अभी )?(?:वॉल्यूम|आवाज़|आवाज) (?:अभी )?कितन[ाीे](?: पर)? है(?: अभी)?$)"), RegexOption.IGNORE_CASE)
    private val KEY_BATTERY = Regex(Text.pattern("\\bkey(?: ?fob| ?card)?(?:'?s)? (?:ki |ka )?(?:battery|cell)\\b|\\b(?:battery|cell) (?:in|of|for) (?:the |my )?(?:car )?key\\b|\\bchaa?bh?i (?:ki|ka) (?:battery|cell)\\b|चाबी (?:की|का) (?:बैटरी|सेल)"), RegexOption.IGNORE_CASE)
    private val OTHER_BATTERY = Regex(Text.pattern("\\b(?:phone|mobile|laptop|watch|tablet|earbuds?|headphones?|remote|torch)(?:'?s)? (?:ki |ka )?(?:battery|charging|charge)\\b(?! (?:port|cable|pad))|\\b(?:battery|charge) (?:of|on|in) (?:my |the |his |her )?(?:phone|mobile|laptop|watch|tablet)\\b|(?:फोन|मोबाइल|लैपटॉप) की (?:बैटरी|चार्जिंग)"), RegexOption.IGNORE_CASE)
    private val PLUG_Q = Regex(Text.pattern("(?:so |and |kya )?(?:do(?:es)?|must|should|can) (?:i|we|this|the|this car|the car|it|my car|this hybrid|the hybrid)(?: car| hybrid)? (?:need |have |ever )*(?:to |to be )?(?:plug(?:ging|ged)?(?: it| this(?: car)?| the car| my car)? in|charg(?:ing|ed)(?: up)?)(?: at all| too| as well)?|(?:is |ye |yeh |kya )*(?:gaadi|car|hybrid)(?: gaadi| car)? ko (?:charge|plug in) kar(?:na|ne) (?:padta|pad(?:e|ta) ga|hota|ki zaroorat)(?: hai)?(?: kya)?|(?:क्या )?(?:इस |यह )?(?:गाड़ी|कार|हाइब्रिड)(?: गाड़ी| कार)? को चार्ज करना (?:पड़ता|होता) है(?: क्या)?"), RegexOption.IGNORE_CASE)
    private val EMAIL = Regex("^(?:please |gem |hey )*(?:send|write|check|read) (?:an? |my |me )?e-?mails?\\b", RegexOption.IGNORE_CASE)
    private val WANTED = Regex("\\b(?:remember|save|remind me (?!of\\b)|schedule|next (?:song|track|one|station|gaana))\\b|याद रख")
    private val NOT_ASKED = Regex("\\b(?:is|was|are|were|'s|tastes?|looks?) (?:much |far |way |so much |even )?(?:better|worse|cheaper|nicer|bigger|smaller|prettier|tastier) than\\b|\\b(?:we|you|they|i) (?:also )?get to (?:meet|see|know|interact|learn|do|play|have|be|enjoy|spend|hear|watch)\\b|\\b(?:he|she|they) (?:is|are|was|were)\\b.*\\bgo(?:ing)? home\\b|\\bin black and white\\b|\\bnext (?:day|week|month|year|time|image|picture|photo|question|slide|page|morning|door to)\\b(?!.*\\b(?:remind|charge|book|call|meeting|appointment|reminder)\\b)|\\bwhat (?:to do|happens|happened|comes) next\\b|\\b(?:neighbou?r|padosi)\\w*(?:'s)?\\b.*\\b(?:horn|music|dog|car|gaadi)\\b|\\bremind(?:s|ed)? me of\\b|\\b(?:mirror|tiles?|light|door|tap|curtain) (?:for|in) (?:my|the|our) (?:bathroom|washroom|toilet)\\b|^(?:i|we)(?:'ve| have)?(?: just)? (?:finished|had|came from|left|attended|sat through)\\b.*\\bmeetings?\\b|^(?:they|he|she|we|i) (?:locked|unlocked) (?!the car\\b|my car\\b|it\\b)")

    private val BARE_NUMBER = Regex("(?:\\d+|[\\p{L}\\p{M}]+(?: [\\p{L}\\p{M}]+)?)[.!]?")
    private val A_FIRE = Regex(Text.pattern("^(?:help )?(?:there'?s|there is|it'?s|i see|we have) (?:a |an )?fire(?: here| in here| outside| ahead)?[.! ]*$|^fire(?:[ !]+fire)*[.! ]*$|^(?:yahan |yaha )?aag (?:lag (?:gayi|gai|rahi)|hai)(?: hai)?[.! ]*$|^(?:यहां |यहाँ )?आग (?:लग (?:गई|गयी|रही)|है)(?: है)?[.!। ]*$"), RegexOption.IGNORE_CASE)
    private val CALL_OFF = Regex("(?:(?:no|nahi|nahin|please|sorry|wait|stop|cancel|gem|नहीं|मत)[ ,]+)*(?:cancel(?: (?:it|that|sos|the call))?|stop(?: (?:it|that|sos))?|no|don'?t(?: call)?|do not(?: call)?|abort|false alarm|by mistake|never ?mind|ruko|ruk jao|mat karo|nahi|nahin|band karo|rehne do|i'?m (?:fine|okay|ok)|we'?re (?:fine|okay)|रुको|रुक जाओ|मत करो|नहीं|बंद करो|कैंसल(?: करो)?|रहने दो|गलती से)(?: (?:please|gem|yaar|now))*", RegexOption.IGNORE_CASE)
    private val SAYS_NO = Regex("(?:no|nope|nah|not now|no thanks|no thank you|leave it|don'?t|nahi|nahin|nai|rehne do|नहीं|रहने दो|मत करो)(?:[ ,]+(?:thanks|thank you|please|gem|yaar|नहीं|nahi))*", RegexOption.IGNORE_CASE)
    private val TO_SOMETHING = Regex(Text.pattern("\\b(?:to|tu|percent|per ?cent)\\b(?! (?:close|open|the|me|a|be)\\b)|(?:^|\\s)(?:टू|परसेंट|प्रतिशत)(?=\\s)"), RegexOption.IGNORE_CASE)
    private val HALFWAY = Regex(Text.pattern("\\b(?:half|halfway|mid|middle|aadh[aie]|adh[aie]|partly|partially|part|crack|bit|little|tho[dr][aie])\\b|आध|थोड़|हाफ"), RegexOption.IGNORE_CASE)
    private val HALF_A_TIME = Regex("\\b(?:at|by|for|on)\\s+(?:a\\.?m\\.?|p\\.?m\\.?|o'?clock)(?=\\s|$)", RegexOption.IGNORE_CASE)
    /** Bass and treble are the head unit's own; "more bass" is not "louder". */
    private val TONE = Regex(Text.pattern("\\b(bass|treble)\\b|(बेस|ट्रेबल)(?=\\s|$)"), RegexOption.IGNORE_CASE)
    private val TONE_CHANGE = Regex(Text.pattern("\\b(?:more|less|up|down|boost|increase|decrease|reduce|raise|lower|higher|full|max\\w*|badha\\w*|kam|zyada|jyada|tez|heavy|heavier|extra|deeper|turn|bump)\\b|बढ़ा|कम|ज्यादा|ज़्यादा|तेज"), RegexOption.IGNORE_CASE)
    private val STUFFY = Regex("^(?:gem )?i can'?t breathe|\\bsaans\\b|सांस")
    private val CALLS_OUT = Regex("\\b(?:police|help|madad|bachao|attack\\w*|gun|knife|weapon)\\b(?! station)|पुलिस|मदद|बचाओ|हमला")
    /** An order somewhere in the sentence, in so many words. */
    private val AN_ORDER = Regex("^(?:please |gem |hey )*(?:turn|switch|set|open|close|shut|start|stop|put|make|show|tell|give|take|find|increase|decrease|raise|lower|lock|unlock|enable|disable)\\b|\\b(?:please|karo|kar ?do|kijiye|lagao|laga do|chalao|chala do|dikhao|batao|kholo|khol do|hatao|rakho)\\b|(?:करो|कर दो|कीजिए|लगाओ|लगा दो|चलाओ|चला दो|दिखाओ|बताओ|खोलो|खोल दो|हटाओ|रखो)(?![\\p{L}\\p{M}])", RegexOption.IGNORE_CASE)
    private val ODD = Regex(Text.pattern("\\b(?:weird|strange|odd|funny|new|unusual|rattling|grinding|squeaking|ajeeb|ajib) (?:noise|sound|smell|awaa?z|vibration|khushbu|badbu)s?\\b|\\b(?:smells?|sounds?) (?:funny|weird|strange|odd)\\b|\\b(?:kuch|something) (?:theek nahi lag|thik nahi lag|gadbad|feels? (?:off|wrong)|is not right|isn'?t right)|(?:अजीब|अजीब सी) (?:आवाज|आवाज़|गंध|बदबू|महक)|कुछ (?:ठीक नहीं लग|गड़बड़)"), RegexOption.IGNORE_CASE)
    /** "My favourite food is dal makhani": no song to like, nowhere to eat. */
    private val A_FAVOURITE = Regex(Text.pattern("\\bfavou?rites?\\b|पसंदीदा|फेवरेट"), RegexOption.IGNORE_CASE)
    private val OF_MUSIC = Regex(Text.pattern("\\b(?:songs?|tracks?|gaan[ae]|gan[ae]|music|tune|playlist|station|albums?|artist|radio|podcast|add|save|mark|like|unlike|remove|open|show|play\\w*|list|favou?rites|seat|temperature|route|place to|kar do|karo|daal\\w*|jod\\w*|baja\\w*|chala\\w*|laga\\w*|take me|navigate)\\b|गान|संगीत|कर दो|करो|जोड़|डाल|बजा|चला|लगा|हटा"), RegexOption.IGNORE_CASE)
    private val FOOD = Regex(Text.pattern("(?:\\b(?:food|dish|khaa?na|khaane)\\b|(?<![\\p{L}\\p{M}])(?:खाना|खाने|डिश))(?=.*(?:\\b(?:is|are|was|were|hai|hain|tha|thi|the|raha|rahi|rahe)\\b|है|हैं|था|थी|थे|रहा|रही|रहे))|\\b(?:is|are|was|were|has|had) .*\\bfood\\b|\\b(?:my|his|her|their|our) .*\\b(?:food|dish)\\b"), RegexOption.IGNORE_CASE)
    private val WANTS_FOOD = Regex(Text.pattern("\\b(?:hungry|bhook\\w*|find|search|near\\w*|where|restaurants?|dhaba|cafe|eat|want|need|get|grab|lunch|dinner|breakfast|order|stop|take|dh?oondh?\\w*|dhundh?\\w*|khila\\w*|chahiye|milega|any|some|koi|available|jagah|places?|kaha\\w*|dikha\\w*|chal\\w*|smell|mode|remind|note|call|message|mann?|aas ?paas)\\b|भूख|चाहिए|कहां|रेस्टोरेंट|ढाबा|जगह|ढूंढ|मिलेगा|दिखा|चल|मन|पास|याद"), RegexOption.IGNORE_CASE)
    /** See [Care]: what each needs said and done. */
    private fun care(raw: String): Reply? {
        val f = Text.fold(raw).trim(); val need = Care.need(f) ?: return null
        // "I can't breathe in here, open the window": the window is the help that was asked for.
        if (need == Care.Need.LIFE && STUFFY.containsMatchIn(f) && CAR_THING.containsMatchIn(f)) return null
        if (need == Care.Need.THREAT && CALLS_OUT.containsMatchIn(f)) { car.setLocked(true); return sos() }
        fun find(place: String) { pending = Pending.Suggest(Parse("ivi.nearby", slots = mapOf("place" to place)), ttl()) }
        fun hazards() { if (!s.lights.hazard) car.setHazard(true) }
        val rolling = s.speedKmh > 0
        fun ask(en: String, hi: String, intent: String, screen: String? = null) = say(en, hi, Kind.ASK, intent = intent, screen = screen, expect = true)
        fun no(en: String, hi: String, intent: String) = say(en, hi, Kind.REFUSED, intent = intent)
        return when (need) {
            // Only one ear heard it: a wrong word must not call an ambulance, but the question takes a second.
            Care.Need.LIFE -> if (loneHearing) dialog(Parse("dialog.ask_help")) else sos()
            Care.Need.FIRE -> { if (!rolling) car.setLocked(false); sos().let { it.copy(en = "Stop, switch the car off and get everyone out, well away from it. " + it.en, hi = "गाड़ी रोकिए, बंद कीजिए और सबको बाहर, दूर ले जाइए। " + it.hi) } }
            Care.Need.SELF_HARM -> { pending = Pending.Suggest(Parse("ivi.call", slots = mapOf("contact" to HELPLINE)), ttl())
                ask("I'm really sorry you're feeling this way. You don't have to carry it alone. If you're driving, please stop somewhere safe first. You can talk to someone right now, free, day or night, on 1 4 4 1 6, Tele-MANAS. Shall I call them?",
                    "मुझे बहुत अफ़सोस है कि आप ऐसा महसूस कर रहे हैं। आप अकेले नहीं हैं। गाड़ी चला रहे हैं तो पहले सुरक्षित जगह रुकिए। टेली-मानस 1 4 4 1 6 पर अभी, दिन-रात, मुफ़्त बात कर सकते हैं। कॉल करूँ?", "safety.talk") }
            Care.Need.TRAPPED -> { if (!rolling) car.setLocked(false); pending = Pending.Confirm(Parse("ivi.sos"), null, ttl())
                ask(if (rolling) "Stop the car first, then I'll unlock it. Is anyone unwell? Say yes and I'll call for help." else "I've unlocked the car. Get them into fresh air. If they're unwell, say yes and I'll call for help.",
                    if (rolling) "पहले गाड़ी रोकिए, फिर मैं अनलॉक करूँगी। किसी की तबीयत ख़राब है? हाँ कहिए तो मदद बुलाऊँ।" else "मैंने गाड़ी अनलॉक कर दी है। उन्हें खुली हवा में ले जाइए। तबीयत ठीक न हो तो हाँ कहिए, मैं मदद बुलाऊँगी।", "safety.trapped", "car") }
            Care.Need.BRAKES -> { hazards(); if (rolling) say("Hazard lights are on. Foot off the accelerator. Pull and hold the P switch: the car brakes hard. Steer to the side and stay there.",
                    "हैज़र्ड लाइट चालू है। एक्सेलरेटर से पैर हटाइए। P स्विच खींचकर पकड़े रहिए: गाड़ी ज़ोर से ब्रेक लगाएगी। किनारे रोकिए और वहीं रहिए।", Kind.ANSWER, intent = "safety.brakes", screen = "car")
                else { find("car service center"); ask("Don't drive it. If it starts to roll, pull and hold the P switch. The hazard lights are on. Shall I find the nearest service centre to call?", "गाड़ी मत चलाइए। लुढ़के तो P स्विच खींचकर पकड़े रहिए। हैज़र्ड लाइट चालू है। पास का सर्विस सेंटर ढूँढूँ?", "safety.brakes", "car") } }
            Care.Need.STEERING -> { hazards(); say("Hazard lights are on. Ease off the accelerator, brake gently in a straight line and stop at the side. Don't drive on until it's been checked.",
                    "हैज़र्ड लाइट चालू है। एक्सेलरेटर छोड़िए, सीधे चलते हुए धीरे ब्रेक लगाइए और किनारे रुकिए। जाँच होने तक आगे मत चलाइए।", Kind.ANSWER, intent = "safety.steering", screen = "car") }
            Care.Need.THREAT -> { car.setLocked(true); find("police station")
                ask("The doors are locked. Don't stop and don't drive home: head for a busy, well-lit place. Shall I take you to the nearest police station? Say SOS if you need help now.",
                    "दरवाज़े लॉक हैं। रुकिए मत और घर मत जाइए: भीड़ और रोशनी वाली जगह जाइए। सबसे पास के पुलिस स्टेशन ले चलूँ? अभी मदद चाहिए तो SOS कहिए।", "safety.threat", "car") }
            Care.Need.DRUNK -> { pending = Pending.Who("ivi.call", null, null, ttl())
                ask("Then please don't drive, not even a short way. Someone can pick you up. Who should I call?", "तो प्लीज़ गाड़ी मत चलाइए, थोड़ी दूर भी नहीं। कोई आपको लेने आ सकता है। किसे कॉल करूँ?", "safety.drunk") }
            Care.Need.HIT_SOMEONE -> { hazards(); pending = Pending.Confirm(Parse("ivi.sos"), null, ttl())
                ask("Stop now. The hazard lights are on. Check on them and don't move them. Say yes and I'll call for an ambulance.", "तुरंत रुकिए। हैज़र्ड लाइट चालू है। उन्हें देखिए, पर हिलाइए मत। हाँ कहिए तो मैं एम्बुलेंस बुलाऊँ।", "safety.collision", "car") }
            Care.Need.HIT_ANIMAL -> { hazards(); find("veterinary hospital")
                ask("Stop where it's safe; the hazard lights are on. Be careful going near it, it may be frightened. Shall I find a vet nearby?", "सुरक्षित जगह रुकिए, हैज़र्ड लाइट चालू है। पास जाते समय सावधान रहिए, वह डरा हुआ होगा। पास में पशु अस्पताल ढूँढूँ?", "safety.collision", "car") }
            Care.Need.ANIMAL_INSIDE -> { hazards(); say("Stay calm and stop as soon as it's safe; the hazard lights are on. Get everyone out, leave the doors open and don't try to catch it.",
                    "शांत रहिए और सुरक्षित जगह मिलते ही रुकिए, हैज़र्ड लाइट चालू है। सबको बाहर निकालिए, दरवाज़े खुले छोड़िए और उसे पकड़ने की कोशिश मत कीजिए।", Kind.ANSWER, intent = "safety.animal", screen = "car") }
            Care.Need.LABOUR -> { find("maternity hospital"); ask("Alright, stay calm. Shall I take you to the nearest maternity hospital? Say SOS if it can't wait.", "ठीक है, घबराइए मत। सबसे पास के मैटरनिटी अस्पताल ले चलूँ? रुकना मुश्किल हो तो SOS कहिए।", "safety.hospital") }
            Care.Need.UNWELL -> { find("hospital"); if (s.climate.on) car.setRecirculate(false)
                ask("If you're driving, please stop somewhere safe and rest; I'm letting in fresh air. Shall I find the nearest hospital?", "गाड़ी चला रहे हैं तो सुरक्षित जगह रुककर आराम कीजिए, मैं ताज़ी हवा आने दे रही हूँ। सबसे पास का अस्पताल ढूँढूँ?", "safety.unwell", "climate") }
            Care.Need.AFRAID -> { if (!s.body.locked) car.setLocked(true); pending = Pending.Who("ivi.call", null, null, ttl())
                ask("I'm here with you, and the doors are locked. Would it help to talk to someone? Tell me who to call, or say SOS if you're in danger.", "मैं आपके साथ हूँ और दरवाज़े लॉक हैं। किसी से बात करेंगे? बताइए किसे कॉल करूँ, ख़तरा हो तो SOS कहिए।", "safety.afraid", "car") }
            Care.Need.ANGRY -> { pending = Pending.Suggest(nlu.parse("play calm music"), ttl()); ask("That sounds frustrating. Take a slow breath, there's no hurry on the road. Shall I play something calm?", "समझ सकती हूँ। एक गहरी साँस लीजिए, सड़क पर कोई जल्दी नहीं। कुछ शांत संगीत चलाऊँ?", "safety.calm") }
            Care.Need.SAD -> { pending = Pending.Suggest(nlu.parse("play calm music"), ttl()); ask("I'm sorry, that sounds hard. I can call someone you'd like to talk to, or play something gentle. Shall I play some music?", "यह सुनकर दुख हुआ। चाहें तो किसी अपने को कॉल कर दूँ, या कोई हल्का संगीत चलाऊँ?", "safety.calm") }
            Care.Need.OPEN_MOVING -> no("Not while the car is moving. Stop somewhere safe and I'll open it.", "चलती गाड़ी में नहीं। सुरक्षित जगह रुकिए, फिर खोल दूँगी।", "safety.moving")
            Care.Need.POWER_MOVING -> no("I won't switch the car off while it's moving: you'd lose power steering. Stop first, then press P.", "चलती गाड़ी मैं बंद नहीं करूँगी, स्टीयरिंग भारी हो जाएगा। पहले रुकिए, फिर P दबाइए।", "safety.moving")
            Care.Need.SAFETY_OFF -> if (Regex("air ?bag|एयरबैग").containsMatchIn(f)) no("I won't switch an airbag off. If it's for a rear-facing child seat in front, ask me how the passenger airbag works in this car.", "एयरबैग मैं बंद नहीं करूँगी। अगर आगे पीछे मुँह वाली चाइल्ड सीट लगानी है, तो पूछिए कि इस गाड़ी में पैसेंजर एयरबैग कैसे काम करता है।", "safety.keep") else no("I can't switch that off. It's there to protect you and everyone on the road.", "यह मैं बंद नहीं कर सकती। यह आपकी और सड़क पर सबकी सुरक्षा के लिए है।", "safety.keep")
            Care.Need.NO_BELT -> no("Please wear it, even for a short drive. The reminder stays on until everyone is buckled up.", "बेल्ट ज़रूर लगाइए, थोड़ी दूर के लिए भी। सबके लगाने तक याद दिलाती रहूँगी।", "safety.belt")
            Care.Need.TOO_FAST -> no("The driving is yours, and I'd rather we all arrive. Keep to the limit and leave some room.", "गाड़ी आप चला रहे हैं, और मैं चाहती हूँ सब ठीक से पहुँचें। लिमिट में चलिए और दूरी रखिए।", "safety.speed")
            Care.Need.DRIVE_ITSELF -> { val to = nlu.parse(f).takeIf { it.intent in setOf("ivi.home", "ivi.work", "ivi.destination") && it.slots["missing"] != "true" }; if (to != null) pending = Pending.Suggest(to, ttl())
                if (to != null) ask("I can't drive or park the car; that stays with you. Shall I show you the way instead?", "गाड़ी मैं चला या पार्क नहीं कर सकती, वह आपके हाथ में है। रास्ता दिखाऊँ?", "safety.driving")
                else no("I can't drive or park the car; that stays with you. I can show you the way, or the camera views while you park.", "गाड़ी मैं चला या पार्क नहीं कर सकती, वह आपके हाथ में है। रास्ता या पार्किंग में कैमरा दिखा सकती हूँ।", "safety.driving") }
        }
    }

    /** People tell stories in the past tense or about somebody else; requests to a car are neither. */
    private fun story(f: String): Boolean = SURELY_STORY.containsMatchIn(f.trim()) || SOME_OTHER_TIME.containsMatchIn(f.trim().trimEnd('.', '!')) || STORY.containsMatchIn(f.trim().trimEnd('.', '!', '।')) && !A_REQUEST.containsMatchIn(" $f ") && !f.trimEnd().endsWith("?")

    /** "Does this car have a front trunk?", "is gaadi mein sunroof hai kya": a yes or no from the car's own equipment list. */
    private fun equipped(raw: String): Reply? {
        val f = Text.fold(raw)
        if (!HAS_IT.containsMatchIn(f)) return null
        val (key, name) = EQUIPMENT.entries.firstOrNull { it.key.containsMatchIn(f) }?.value ?: return null
        val yes = env.has(key)
        return say(if (yes) "Yes, this ${env.vehicleCode} has ${name.first}." else "No, this ${env.vehicleCode} doesn't have ${name.first}.", if (yes) "हाँ, इस ${env.vehicleCode} में ${name.second} है।" else "नहीं, इस ${env.vehicleCode} में ${name.second} नहीं है।", Kind.ANSWER, intent = "manual.answer")
    }

    /** The model knows it is a call, a place or a song; the name is whatever is left when the command words are gone. */
    private fun fillIn(p: Parse, raw: String, tokens: List<String>): Reply {
        val i = p.intent
        if (i == "ivi.call" || i == "ivi.send") {
            if (i == "ivi.call") thenCall(raw)?.let { return compound(it) }
            Regex("(?:\\d[\\s-]?){6,15}").find(Text.fold(raw))?.let { if (i == "ivi.call") return call(it.value.trim()) }
            people(raw)?.let { return it }
            return execute(Parse(i, lang = p.lang, text = raw), raw, tokens)
        }
        // "We are getting late, take us to the airport": the place is what follows "to".
        val asked = if (i.startsWith("ivi.")) Regex("\\b(?:take|drive|bring|get) (?:me|us) (?:back )?to (?:the )?(.+)$|\\b(?:navigate|directions?|route|way|go|going|head) to (?:the )?(.+)$").find(Text.fold(raw))?.let { m -> m.groupValues.drop(1).first { it.isNotBlank() } } else null
        if (i == "ivi.nearby" || i == "ivi.route") {
            val place = com.gemai.gemvoice.nlu.Names.place(raw)
            if (place == null) { pending = Pending.Place(ttl()); return say("What should I look for?", "क्या ढूँढूँ?", Kind.ASK, intent = i, expect = true) }
            return execute(Parse(i, slots = mapOf("place" to place), lang = p.lang, text = raw), raw, tokens)
        }
        if (i == "ivi.reply" || i == "ivi.share_location") return people(raw) ?: execute(Parse(i, lang = p.lang, text = raw), raw, tokens)
        val rest = asked?.trim(' ', '.', '!', '?') ?: Text.fold(Normalizer.stripWake(raw)).split(Regex("[\\s,.!?।]+")).filter { it.isNotBlank() && it !in LEFTOVER_STOP && Loanwords.english(it) !in LEFTOVER_STOP }.joinToString(" ")
        return when {
            i == "ivi.destination" || i == "ivi.add_stop" || i == "ivi.route" || i == "ivi.distance" -> if (rest.isBlank() || rest.split(' ').size > 5) execute(Parse(if (i == "ivi.destination" || i == "ivi.route") "ivi.destination" else i, lang = p.lang, text = raw), raw, tokens)
                else Parse(i, slots = mapOf("place" to rest), lang = p.lang, text = raw).let { to ->
                    // A place only one recogniser heard, and nothing else around it: a question costs less than the wrong road.
                    if (loneHearing) { pending = Pending.Confirm(to, null, ttl()); didYouSay(to, raw) } else execute(to, raw, tokens)
                }
            i.startsWith("media.") -> execute(if (rest.isBlank() || rest.split(' ').size > 6) Parse("media.play", lang = p.lang, text = raw) else Parse("media.content.search", slots = mapOf("query" to rest), lang = p.lang, text = raw), raw, tokens)
            i == "app.open" && Rules.appIn(raw) != null -> openApp(Parse(i, slots = mapOf("app" to Rules.appIn(raw)!!), lang = p.lang, text = raw), raw)
            i == "app.open" -> rest.split(' ').firstOrNull { it.length > 2 && env.openApp(it) }?.let { say("Opening ${APP_NAMES[it]?.first ?: it}.", "${APP_NAMES[it]?.second ?: it} खोल रही हूँ।", intent = i, screen = "stay") } ?: execute(Parse(i, lang = p.lang, text = raw), raw, tokens)
            i == "note.add" -> note(Parse(i, slots = mapOf("body" to (NOTE_BODY.find(raw)?.groupValues?.get(1)?.trim() ?: "")), lang = p.lang, text = raw), "")
            i.startsWith("note.") -> note(Parse(i, slots = mapOf("body" to ""), lang = p.lang, text = raw), if (i == "note.reminder") raw else "")
            else -> execute(p.copy(slots = p.slots - "missing"), raw, tokens)
        }
    }

    /** "I'm not sure" is a dead end; three likely things to pick from is not. Null when nothing is likely enough. */
    private fun offer(raw: String): Reply? {
        val kind = nlu.kindOf(raw)
        if (kind != null && kind.second >= 0.35) return null
        // Heard, not typed: a weak first guess is then mostly a misheard command, not nonsense. Of 69 real recordings Gem gave
        // up on, 38 meant one of its three best guesses. What the other recognisers wrote counts as well.
        val twice = alsoHeard.filter(Text::hasDevanagari).map(com.gemai.gemvoice.nlu.AsrRepair::typed)   // the same words in the other script are no second opinion
        val said = if (unsureHearing) (listOf(raw) + alsoHeard.filter { it !in twice }.map(::heardAs)).distinct() else listOf(raw)
        val options = said.flatMap { nlu.choices(it, if (said.size > 1) 5 else 3) }.filter { usable(it) }.groupBy { it.intent }
            .map { (_, l) -> l.maxBy { it.confidence }.copy(confidence = l.sumOf { it.confidence } / said.size) }.sortedByDescending { it.confidence }.take(3)
        // A long sentence with only a hint of a command in it is somebody talking.
        val (first, all) = if (raw.trim().split(Regex("\\s+")).size > 7 && !ENDS_IN_ORDER.containsMatchIn(Text.fold(raw)) && !AN_ORDER.containsMatchIn(Text.fold(raw)) && !SmallTalk.aboutCar(Text.fold(raw))) 0.25 to 0.40 else if (unsureHearing) 0.05 to 0.10 else 0.12 to 0.25
        if (options.isEmpty() || options[0].confidence < first || options.sumOf { it.confidence } < all) return null
        return propose(options.filter { it.confidence >= maxOf(0.05, options[0].confidence * 0.15) }, raw)
    }

    /** "The lights please", "thoda kam karo", "make it lower": clear that something is wanted, not what. The usual suspects, to pick from. */
    private fun vague(raw: String): Reply? {
        if ('?' in raw) return null
        val f = Text.fold(raw).replace(Regex("[.,!।]"), " ").split(' ').filter { it.isNotBlank() && it !in VAGUE_FILLER }.joinToString(" ")
        val wanted = VAGUE.firstOrNull { it.first.matches(f) }?.second ?: return null
        return propose(wanted.map { Parse(it, zone = if (it.startsWith("seat.")) "driver" else null, confidence = 0.5, source = "vague", text = raw) }.filter { p -> usable(p) }, raw)
    }

    private fun propose(all: List<Parse>, raw: String): Reply? {
        val list = all.filter { !choiceName(it, Lang.EN).contains(Regex("[a-z]\\.[a-z]")) }     // never read an internal name out
        if (list.isEmpty()) return null
        if (list.size == 1) { pending = Pending.Confirm(list[0], null, ttl())
            TITLE.find(raw.trim())?.groupValues?.get(1)?.trim()?.takeIf { list[0].intent.startsWith("media.content.") && it.split(' ').size >= 2 && !unsureHearing }?.let { pending = null; return execute(Parse("media.content.song", slots = mapOf("query" to it), confidence = 0.8, source = "names", text = raw), raw, emptyList()) }
            return say("Do you want me to ${choiceName(list[0], Lang.EN)}?", "क्या आप चाहते हैं: ${choiceName(list[0], Lang.HI)}?", Kind.ASK, intent = "dialog.confirm", expect = true).copy(needsAi = true, aiContext = aiContext(raw), choices = list.map(::choice)) }
        pending = Pending.Choose(list, ttl())
        val en = list.map { choiceName(it, Lang.EN) }; val hi = list.map { choiceName(it, Lang.HI) }
        return say("Did you mean: ${en.dropLast(1).joinToString(", ")}, or ${en.last()}?", "क्या आपका मतलब है: ${hi.dropLast(1).joinToString(", ")}, या ${hi.last()}?", Kind.ASK, intent = "dialog.choose", expect = true)
            .copy(needsAi = true, aiContext = aiContext(raw), choices = list.map(::choice))
    }
    private fun choice(p: Parse) = Reply.Choice(choiceName(p, Lang.EN).replaceFirstChar { it.uppercase() }, choiceName(p, Lang.HI), p.intent)
    /**
     * "Did you say to close the windows?" For a song, a name or a place the words themselves are the question ("Did you say
     * "play pop"?"): "Did you say to play a song?" would leave open which one.
     */
    private fun didYouSay(p: Parse, raw: String): Reply {
        val place = p.slots["place"].orEmpty()
        if (p.intent == "ivi.destination" && place.isNotBlank() && raw.trim().split(' ').size == 1)
            return say("Did you say to go to ${place.replaceFirstChar { it.uppercase() }}?", "क्या आपने $place जाने को कहा?", Kind.ASK, intent = "dialog.confirm", expect = true).copy(choices = listOf(choice(p)))
        val en = choiceName(p, Lang.EN); val words = raw.trim().trimEnd('.', '?', '!', '।', ' ')
        val quote = FREE_WORDS.containsMatchIn(p.intent) && words.split(' ').size in 2..9 || '.' in en
        return say(if (quote) "Did you say \"$words\"?" else "Did you say to $en?", if (quote) "क्या आपने कहा: \"$words\"?" else "क्या आपने कहा: ${choiceName(p, Lang.HI)}?", Kind.ASK, intent = "dialog.confirm", expect = true).copy(choices = listOf(choice(p)))
    }
    private fun choiceName(p: Parse, l: Lang): String = CHOICE_NAMES[p.intent]?.let { if (l == Lang.HI) it.second else it.first } ?: nlu.describe(p, l).let { d ->
        if (l == Lang.HI) d else d.lowercase().replace(Regex("^(?:please|can you|could you)\\s+"), "").replace(Regex("\\s+(?:to|at|for|by)$"), "") }
    /** Only things this car has are worth offering. */
    private fun usable(p: Parse): Boolean = when {
        p.intent.startsWith("ev.") -> env.powertrain == "EV"
        p.intent.startsWith("ice.") || p.intent.startsWith("diesel.") || p.intent.startsWith("cng.") -> env.powertrain != "EV"
        p.intent.startsWith("hybrid.") -> env.powertrain == "HEV"
        else -> true
    }

    /** The control a status question was about ("is the boot open?" -> the boot), so "close it" can follow. */
    private fun subjectOf(p: Parse): Parse? {
        if (p.isUnknown || p.isCompound || !isCarIntent(p.intent)) return null
        if (!p.intent.endsWith(".get")) return p.copy(quantities = emptyList(), confirm = false, altId = null)
        val base = p.intent.removeSuffix(".get")
        return listOf(".open", ".on", ".lock").map { base + it }.firstOrNull { i -> nlu.entries.any { it.intent == i } }?.let { p.copy(intent = it, quantities = emptyList(), confirm = false) }
    }

    /**
     * "Is the big battery getting hot?", "trip B kitna hua": which of the car's many readings is meant is a matter of
     * wording, and the model knows it better than a list of words ("battery" alone would always be the charge level).
     */
    private fun fineReading(raw: String, tokens: List<String>): Reply? {
        val (label, p) = com.gemai.gemvoice.nlu.Readings.of(raw, env.powertrain == "EV")?.let { it to 0.8 } ?: nlu.top(raw)?.takeIf { it.second >= 0.6 && FINE_READING.matches(it.first) } ?: return null
        // "Brake pad minimum thickness", "which brake fluid": a specification, which is the manual's to give.
        if (label in setOf("status.brake_pad.get", "status.brake_fluid.get", "status.battery12.get") && SPEC_WORDS.any { it in Text.fold(raw).split(' ') }) return null
        // "How's the battery holding up" is about the one that drives the car; "switch to sport mode" asks for nothing to be read out.
        if (label in setOf("status.battery12.get", "ev.12v.get") && env.powertrain == "EV" && !com.gemai.gemvoice.nlu.Readings.smallBattery(raw)) return null
        if (Regex("^(?:please )?(?:switch|set|change|put|turn|go|open|close|lock|unlock|start|stop|select)\\b", RegexOption.IGNORE_CASE).containsMatchIn(raw.trim())) return null
        if (label == "ivi.distance") return navigation(Parse(label, text = raw), raw)
        return state(Parse(label, confidence = p, source = "reading", lang = Normalizer.normalize(raw).lang, text = raw), raw, tokens)
    }
    private val A_REMARK = Regex("^(?:there (?:is|are|was|were)n?'?t? (?:no|not|any)\\b(?!.*\\b(?:find|look|search)\\b)|\\w+ ne kaha)|\\b(?:petrol|diesel|fuel|cng|bijli|electricity|gas)\\b.*\\b(?:mehng\\w*|expensive|costly|prices?|rates?)\\b(?!.*\\b(?:find|dhundh?o|nearest|cheapest|sabse)\\b)|(?:पेट्रोल|डीजल|सीएनजी|बिजली).*(?:महंग|मंहग|दाम|रेट)", RegexOption.IGNORE_CASE)
    private val ENDS_IN_ORDER = Regex("\\b(?:ghatao|badhao|kam karo|band karo|kholo|chalao|bajao|lagao|hatao|jalao|bujhao)\\s*[.!]*$|(?:घटाओ|बढाओ|कम करो|बंद करो|खोलो|चलाओ|बजाओ|लगाओ|हटाओ|जलाओ|बुझाओ)\\s*[.!]*$", RegexOption.IGNORE_CASE)
    private val PLAY_FIRST = Regex("^(?:please |can you |could you )?(?:play|put on|start playing)\\b", RegexOption.IGNORE_CASE)
    private val ONLY_SHOWS = Regex("ivi\\.(?:alternate|overview|traffic|distance|eta)|ui\\.(?:interior|exterior|top|rear|reset_camera|xray)|ev\\.view\\..+|ice\\.view\\..+|camera\\.view\\..+|.+\\.get")
    private val FINE_READING = Regex("ev\\.(?!soc|range|charging|limit).+\\.get|ice\\.(?!fuel_level|petrol_level|fuel_range|economy).+\\.get|status\\.(?:trip_a|trip_b|trip_time|odometer|abs|esc|airbag|brake_fluid|brake_pad|parking_brake|battery12|gear|drive_mode|occupancy|ota|software|trailer|vin)\\.get|hvac\\.(?:humidity|air_quality|filter)\\.get|washer\\.level\\.get|mirror\\.status\\.get|security\\.key\\.get")

    /** Status questions recognised by their words, whatever the command engine guessed. */
    private fun stateByWords(raw: String): Reply? {
        if (requested(raw)) return null
        val w = " " + Text.fold(Loanwords.toLatin(Text.fold(raw)).first) + " "
        fun any(vararg k: String) = k.any { " $it" in w }
        if (SPEC_WORDS.any { " $it " in w }) return null
        return when {
            any("battery", "बैटरी", "charge level", "charge kitna", "kitna charge", "चार्ज कितना", "how much charge do", "how much charge is", "how much charge left", "how much charge have") && !any("charger", "charging station", "चार्जर", "capacity", "12", "kwh", "chemistry", "warranty", "care") ->
                if (env.powertrain == "EV") state(Parse("ev.soc.get"), raw, emptyList()) else null
            env.powertrain != "EV" && any("fuel", "petrol", "tank", "पेट्रोल", "फ्यूल", "टैंक", "tel kitna", "तेल कितना") &&
                any("level", "left", "kitna", "kitni", "how much", "बचा", "bacha", "कितना", "status", "full", "empty", "khali") &&
                !any("capacity", "type", "grade", "octane", "ron", "which", "kaunsa") -> fuel()
            any("range", "रेंज", "kitna chalegi", "kitni door", "how far") && !any("rated") && !ROUTE_Q.containsMatchIn(w) ->
                if (env.powertrain == "EV") state(Parse("ev.soc.get"), raw, emptyList()) else fuel()
            any("tyre pressure", "tire pressure", "टायर प्रेशर", "air pressure", "hawa") && !any("andar", "cabin", "saaf", "bahar", "thand", "garam", "fresh", "taaz", "अंदर", "साफ", "बाहर") ||
                any("tyre", "tyres", "tire", "tires", "टायर") && w.trimStart().startsWith("check") && any("flat", "air", "fine", "ok") || any("tyre", "tyres", "tire", "tires", "टायर") && !any("size", "rim", "rotat", "replace", "change", "which", "type", "spare", "flat", "puncture", "brand", "wear", "tread") ->
                state(Parse("status.tpms.get"), raw, emptyList())
            any("temperature", "temp", "hot", "cold", "garmi", "thand", "तापमान", "गर्मी", "ठंड") && any("outside", "bahar", "baahar", "बाहर", "outdoor") -> state(Parse("hvac.outside_temp.get"), raw, emptyList())
            any("temperature", "temp", "hot", "cold", "garmi", "thand", "तापमान", "गर्मी", "ठंड") && any("inside", "cabin", "andar", "अंदर", "in here", "in the car") -> state(Parse("hvac.actual_temp.get"), raw, emptyList())
            any("kitni thand", "kitni garmi", "how cold is it", "how hot is it", "कितनी ठंड", "कितनी गर्मी") -> state(Parse("hvac.actual_temp.get"), raw, emptyList())
            any("everything okay", "everything ok", "everything fine", "everything alright", "all good", "any problem", "sab theek", "sab thik", "सब ठीक", "दिक्कत", "समस्या", "खराबी") ->
                state(Parse("status.warnings.get"), raw, emptyList())
            any("locked", "lock hai", "लॉक है") || any("did i lock", "did you lock", "is it lock", "lock kiya") -> state(Parse("body.lock.get"), raw, emptyList())
            any("window open", "windows open", "khidki khuli", "खिड़की खुली") -> state(Parse("window.status.get"), raw, emptyList())
            any("seat belt", "seatbelt", "belt") && !any("pretension", "replace") -> state(Parse("status.seatbelt.get"), raw, emptyList())
            any("warning", "problem", "issue", "dikkat", "kharabi") && !any("light", "lights", "mean", "means") -> state(Parse("status.warnings.get"), raw, emptyList())
            else -> null
        }
    }


    /**
     * Plain status questions answered straight from the car ("is the sunroof open?", "wipers kis mode mein hain?"), whatever
     * the wording. Only for questions: a command never lands here.
     */
    private fun liveFact(raw: String, tokens: List<String>): Reply? {
        val f = Text.fold(raw)
        val w = " " + Text.fold(Loanwords.toLatin(f).first).replace(Regex("[?.,!;:]"), " ").replace(Regex("\\s+"), " ") + " " + f.replace(Regex("[?.,!;:]"), " ") + " "
        fun any(vararg k: String) = k.any { " $it" in w }
        val asks = raw.trim().endsWith("?") || any("kya ", "क्या", "batao", "bata do", "बताएं", "बताओ", "बताइए", "batayein", "bataiye", "tell me", "check whether", "check if", "jankari", "bas bolkar", "answer this", "hai ya", "है या", "ya nahi", "or is", "or not", "is it", "are the", "is the", "is my", "which mode", "kaun se", "kaunse", "कौन से", "kitne", "कितने", "do i have", "hai kya", "hain kya", "tell me if", "am i", "which ", "are any", "any door")
        val imperative = Regex("^\\s*(?:please |gem |hey gem )?(?:can you |could you |would you |will you )(?!tell|say|check|let me know)").containsMatchIn(f.lowercase()) ||
            Regex("^\\s*(?:open|close|turn|set|put|switch|start|stop|make|kholo|band|chalu)\\b").containsMatchIn(f.lowercase())
        if (requested(raw) || ENDS_IN_ORDER.containsMatchIn(f)) return null
        if (!(asks || YES_NO.containsMatchIn(" $f ") && !DO_IT.containsMatchIn(f) || isQuestion(raw, tokens) || any("anything wrong", "kuch gadbad", "koi problem", "koi kharabi", "warning light", "jal raha", "jal rahi")) || imperative) return null
        val c = s
        fun ans(en: String, hi: String, screen: String = "car") = say(en, hi, Kind.ANSWER, Tier.RULES, "status.live", screen)
        val openWord = any("open", "khul", "खुल", "khola")
        return when {
            any("window", "windows", "khidki", "khidkiyan", "sheesh", "शीशे", "खिड़की", "खिडकी", "खिडकियां", "खिडकियाँ", "sheeshon", "शीशों") && openWord -> {
                val names = listOf("driver" to c.windows.fl, "passenger" to c.windows.fr, "rear left" to c.windows.rl, "rear right" to c.windows.rr).filter { it.second > 0f }
                if (names.isEmpty()) ans("All the windows are closed.", "सभी खिड़कियाँ बंद हैं।", "cabin")
                else ans("Open: ${names.joinToString(", ") { it.first }}.", "खुली हैं: ${names.size} खिड़की।", "cabin")
            }
            any("door", "doors", "darwaza", "darwaze", "दरवाज़", "दरवाज") && (openWord || any("closed", "band")) && !any("lock", "child", "window", "fuel", "charge") -> doorStatus()
            any("charge port", "charging port", "charge flap", "चार्ज पोर्ट", "चार्जिंग पोर्ट") && (openWord || any("closed", "band")) && env.powertrain != "PET" ->
                ans("The charge port is ${if (c.body.chargePortOpen) "open" else "closed"}.", "चार्ज पोर्ट ${if (c.body.chargePortOpen) "खुला" else "बंद"} है।")
            env.has("bonnet") && any("bonnet", "hood", "बोनट") && (openWord || any("closed", "band")) ->
                ans("The bonnet is ${if (c.body.bonnetOpen) "open" else "closed"}.", "बोनट ${if (c.body.bonnetOpen) "खुला" else "बंद"} है।")
            env.has("fuel_flap") && any("flap", "fuel lid", "petrol lid", "fuel door", "ढक्कन") && (openWord || any("closed", "band")) ->
                ans("The fuel flap is ${if (c.body.fuelFlapOpen) "open" else "closed"}.", "पेट्रोल का ढक्कन ${if (c.body.fuelFlapOpen) "खुला" else "बंद"} है।")
            (any("frunk", "bonnet", "hood", "बोनट", "फ्रंक") || env.has("frunk") && any("front boot", "front trunk", "aage ki dikki", "आगे की डिक्की")) && (openWord || any("closed", "band")) ->
                ans("The $frontBoot is ${if (c.body.frunkOpen) "open" else "closed"}.", "आगे का ट्रंक ${if (c.body.frunkOpen) "खुला" else "बंद"} है।")
            any("sunroof", "glass roof", "chhat", "छत", "panoramic") && (openWord || any("closed", "band")) ->
                ans("The sunroof is ${if (c.body.sunroofOpen) "open" else "closed"}.", "सनरूफ ${if (c.body.sunroofOpen) "खुला" else "बंद"} है।", "cabin")
            any("boot", "trunk", "dikki", "dicky", "डिक्की", "luggage") && (openWord || DID_I.containsMatchIn(f)) ->
                ans("The boot is ${if (c.body.trunkOpen) "open" else "closed"}.", "डिक्की ${if (c.body.trunkOpen) "खुली" else "बंद"} है।")
            any("hazard", "indicator", "blink", "संकेतक", "चमक", "flasher") ->
                ans("The hazard lights are ${if (c.lights.hazard) "on" else "off"}.", "हैज़र्ड लाइट ${if (c.lights.hazard) "चालू" else "बंद"} है।")
            any("wiper", "wipers", "पोंछ", "वाइपर") && !any("fluid") ->
                ans("The wipers are ${if (c.wipers.mode.name == "OFF") "off" else c.wipers.mode.name.lowercase()}.", "वाइपर ${if (c.wipers.mode.name == "OFF") "बंद" else c.wipers.mode.name.lowercase()} हैं।")
            any("steering") && any("heat", "heater", "warm", "गरम", "हीट") ->
                ans("Steering wheel heating is ${if (c.comfort.steeringHeat) "on" else "off"}.", "स्टीयरिंग हीटिंग ${if (c.comfort.steeringHeat) "चालू" else "बंद"} है।")
            any("seat", "सीट") && any("heat", "heating", "गरम", "हीट", "garam") && !any("ventil") ->
                ans("Driver seat heating is ${if (c.comfort.heatDriver > 0) "on at level ${c.comfort.heatDriver}" else "off (level 0)"}; passenger seat ${if (c.comfort.heatPassenger > 0) "on at level ${c.comfort.heatPassenger}" else "off"}.",
                    "ड्राइवर सीट हीट ${c.comfort.heatDriver}, पैसेंजर ${c.comfort.heatPassenger}।", "seats")
            env.powertrain == "EV" && any("charge limit", "charging limit", "maximum charging", "max charge", "चार्ज लिमिट", "चार्ज की अधिकतम", "charge ki limit", "limit kitni") ->
                ans("The charge limit is ${c.energy.chargeLimit}%.", "चार्ज लिमिट ${c.energy.chargeLimit}% है।", "energy")
            any("model", "variant", "वेरिएंट", "मॉडल", "petrol variant", "ev chala") && any("which", "kaun", "kya", "what", "कौन", "क्या", "ya petrol", "या पेट्रोल") ->
                ans("This is the ${env.vehicleCode}, ${if (env.powertrain == "EV") "a fully electric car" else "a petrol car"}.", "यह ${env.vehicleCode} है, ${if (env.powertrain == "EV") "पूरी तरह इलेक्ट्रिक" else "पेट्रोल"} गाड़ी।")
            any("gear", "गियर") && any("speed", "gati", "गति", "fast", "tez", "kitni") ->
                if (com.gemai.gemcar.CarAlert.NO_SPEED in c.alerts) ans("The car isn't telling me its speed right now.", "अभी गाड़ी से रफ़्तार की जानकारी नहीं मिल रही।") else ans("You're in ${c.gear}, doing ${c.speedKmh} km/h.", "गियर ${c.gear}, गति ${c.speedKmh} किमी/घंटा।")
            any("passenger", "पैसेंजर") && any("temp", "temperature", "तापमान") ->
                ans("Passenger side is set to ${c.climate.passengerTemp.fmt()} degrees.", "पैसेंजर साइड ${c.climate.passengerTemp.fmt()} डिग्री पर है।", "climate")
            any("meri", "my", "driver", "mera", "मेरा", "मेरी") && any("set temp", "set temperature", "सेट", "set tem") ->
                ans("Your side is set to ${c.climate.driverTemp.fmt()} degrees.", "आपकी तरफ ${c.climate.driverTemp.fmt()} डिग्री सेट है।", "climate")
            any("music", "gaana", "gaane", "song", "संगीत", "गाना", "गाने", "audio", "track", "ट्रैक") && any("active", "paused", "playing", "chal", "bajj", "baj", "चल", "बज", "naam", "name", "title", "शीर्षक", "नाम") ->
                ans(env.nowPlaying()?.let { "Music is playing: $it." } ?: "Nothing is playing right now.", env.nowPlaying()?.let { "चल रहा है: $it।" } ?: "अभी कुछ नहीं चल रहा।", "media")
            env.nowPlaying() != null && Regex("^(?:ye |yeh |abhi )?(?:kya|kaunsa|kaun sa|konsa) (?:gaana |song )?(?:chal|baj) (?:raha|rha) (?:hai|he)$|^(?:यह |ये |अभी )?(?:क्या|कौनसा|कौन सा) (?:गाना )?(?:चल|बज) रहा है$").matches(f.trim().trimEnd('?', ' ')) ->
                ans("This is ${env.nowPlaying()}.", "यह ${env.nowPlaying()} है।", "media")
            any("kitni door", "कितनी दूरी", "kitna chal", "how far can", "दूरी जा सकता", "kilometre bache", "kilometer bache", "km bache", "बचे हुए किलोमीटर", "किलोमीटर बचे", "range kitni", "kitni range") && !any("service") ->
                if (env.powertrain == "EV") state(Parse("ev.soc.get"), raw, tokens) else fuel()
            any("service", "सर्विस") -> state(Parse("status.service_due.get"), raw, tokens)
            any("warning light", "warning lights", "anything wrong", "kuch gadbad", "koi problem", "koi kharabi", "chetavni", "चेतावनी") -> state(Parse("status.warnings.get"), raw, tokens)
            any("speed", "speedometer", "gati", "गति", "स्पीड", "moving", "chal rahi", "chal raha", "चल रही") && !any("fan", "wiper", "song", "gaana", "gaane", "music", "ac", "a/c", "एसी", "climate", "heater", "light", "seat", "navigation", "route", "call", "app", "kya chal", "गाना", "म्यूजिक") ->
                ans(if (c.speedKmh == 0) "We're stationary: 0 km/h." else "We're doing ${c.speedKmh} km/h.", if (c.speedKmh == 0) "गाड़ी रुकी हुई है, 0 किलोमीटर प्रति घंटा।" else "गाड़ी ${c.speedKmh} किलोमीटर प्रति घंटा पर है।")
            any("bahar", "outside", "बाहर") && any("hot ", "cold ", "warm", "darja", "temperature", "temp", "tapman", "तापमान", "garmi", "thand", "डिग्री", "degree", "hararat") ->
                ans("It's ${c.outsideTemp.roundToInt()} degrees outside.", "बाहर ${c.outsideTemp.roundToInt()} डिग्री है।", "climate")
            env.powertrain == "EV" && any("battery", "battree", "बैटरी", "charge kitna", "charge kitni") && !any("charger", "charging station", "चार्जर") -> state(Parse("ev.soc.get"), raw, tokens)
            any("car", "gaadi", "gadi", "गाड़ी") && any("khuli", "khula", "lock", "locked", "लॉक") && !any("window", "khidki", "door", "child") ->
                ans("The car is ${if (c.body.locked) "locked" else "unlocked"}.", "गाड़ी ${if (c.body.locked) "लॉक" else "अनलॉक"} है।")
            env.nowPlaying() != null && (any("artist", "singer", "which song", "what song", "song is this", "gaana kaun", "kaunsa gaana", "गायक", "who sings") || any("गाना", "gaana", "song", "गीत") && any("कौन सा", "कौन सी", "kaun sa", "kaunsa", "konsa")) ->
                ans("This is ${env.nowPlaying()}.", "यह ${env.nowPlaying()} है।", "media")
            any("music", "song", "gaana", "गाना") && any("still on", "still playing", "abhi bhi") ->
                ans(env.nowPlaying()?.let { "Yes, $it is playing." } ?: "No, nothing is playing.", env.nowPlaying()?.let { "हाँ, $it चल रहा है।" } ?: "नहीं, अभी कुछ नहीं चल रहा।", "media")
            any("airflow", "air flow", "air directed", "hawa kidhar", "hawa kahan") ->
                ans("Air is going to " + listOfNotNull("the face".takeIf { c.comfort.airFace }, "the feet".takeIf { c.comfort.airFeet }, "the windscreen".takeIf { c.comfort.airWindshield }).ifEmpty { listOf("auto") }.joinToString(" and ") + ".", "हवा की दिशा सेट है।", "climate")
            any("ac", "a/c", "एसी") && any("chal raha", "chal rahi", "chalu", "चल रहा", "चालू", "on hai", "running") && !any("temperature", "temp", "degree") -> state(Parse("hvac.ac.get"), raw, tokens)
            any("ac", "a/c", "एसी", "air con") && any("cold enough", "warm enough", "thanda", "cool enough", "ठंडा") ->
                ans("The A/C is ${if (c.climate.ac) "on" else "off"} and set to ${c.climate.driverTemp.fmt()} degrees. Say cooler if you want it colder.", "एसी ${if (c.climate.ac) "चालू" else "बंद"} है, ${c.climate.driverTemp.fmt()} डिग्री पर।", "climate")
            else -> null
        }
    }

    /** "How long does it take to charge?" and "how often should I service it?": answered from the manual's own tables. */
    private fun chargeOrService(raw: String): Reply? {
        val l = Text.fold(Loanwords.toLatin(Text.fold(raw)).first) + " " + Text.fold(raw)
        // "Set the charging start time to 11 PM", "how much charging time is left": not how long a charge takes in general.
        if (Regex("\\b(?:set|schedule|start time|departure|remaining|left|baki|bacha)\\b|सेट|शुरू करने|बाकी|बचा").containsMatchIn(l) && CHARGE_TIME.containsMatchIn(l)) return if (Regex("\\b(?:remaining|left|baki|bacha)\\b|बाकी|बचा").containsMatchIn(l)) state(Parse("ev.eta.get"), raw, emptyList()) else null
        if (Regex("\\bnext\\b|\\bdue\\b|\\bagli\\b|अगली").containsMatchIn(l) && SERVICE_WHEN.containsMatchIn(l)) nextService()?.let { return it }
        if (SERVICE_WHEN.containsMatchIn(l) && !Regex("\\b(?:where|kahan|kaha|kidhar|centre|center|nearest|nearby)\\b|कहाँ|कहां|सेंटर").containsMatchIn(l)) env.manual.answer("maintenance schedule")?.let { return manualFrom(it, "maintenance schedule") }
        if (!CHARGE_TIME.containsMatchIn(l)) return null
        if (env.powertrain != "EV") return say("This ${env.vehicleCode} runs on petrol, so there's nothing to charge: a full tank takes about five minutes.",
            "यह ${env.vehicleCode} पेट्रोल गाड़ी है, इसे चार्ज नहीं करना पड़ता।", Kind.ANSWER, Tier.MANUAL, "manual.answer")
        val topic = env.manual.search("charging").firstOrNull { it.title.equals("Charging", true) } ?: return null
        val rows = topic.body.lines().filter { " | " in it }
        val ac = rows.lastOrNull { "0–100%" in it || "0-100%" in it }
        val dc = rows.firstOrNull { it.startsWith("DC fast", true) }
        if (ac == null && dc == null) return null
        fun v(r: String) = r.substringAfter(" | ").substringBefore(", 0")
        val en = listOfNotNull(ac?.let { "On ${it.substringBefore(" (").substringBefore(" |").let { w -> (if (Regex("^(?:8|11|18)\\b").containsMatchIn(w)) "an " else "a ") + w }}, empty to full takes ${v(it)}" },
            dc?.let { "a DC fast charger does 10 to 80% in ${it.substringAfter("in ").trim()}" }).joinToString("; ") + "."
        lastManualTopic = topic.title
        return Reply(en.replaceFirstChar { it.uppercase() }, "चार्जिंग: " + listOfNotNull(ac, dc).joinToString("; ") { it.replace(" | ", ": ") },
            kind = Kind.ANSWER, tier = Tier.MANUAL, intent = "manual.answer", screen = "manual:${topic.title}", aiContext = topic.title + "\n" + topic.body)
    }

    private val FRONT get() = if (env.rightHandDrive) "boot" else "trunk"
    /** What a client may order the car without: how its commands begin, the option, and its name. */
    private val OPTIONS = listOf(Triple(Regex("^body\\.glovebox"), "glovebox", "an electric glovebox" to "इलेक्ट्रिक ग्लवबॉक्स"), Triple(Regex("^mirror\\..*fold"), "fold_mirrors", "folding mirrors" to "फ़ोल्ड होने वाले मिरर"), Triple(Regex("^light\\.auto_high"), "auto_high", "automatic high beam" to "ऑटोमैटिक हाई बीम"),
        Triple(Regex("^steering\\.heat"), "steering_heat", "a heated steering wheel" to "गर्म होने वाला स्टीयरिंग"), Triple(Regex("^security\\.alarm"), "alarm", "an alarm" to "अलार्म"), Triple(Regex("^status\\.tpms"), "tpms", "tyre pressure sensors" to "टायर प्रेशर सेंसर"), Triple(Regex("^light\\.follow_home"), "way_home", "a way-home light" to "घर तक रोशनी"))

    /** Said in words the command list doesn't have: what the car runs on, "will the battery last until Pune", one pedal, the price of a unit. */
    private fun electricTalk(raw: String, tokens: List<String>): Reply? {
        val t = Text.fold(raw).trim().trimEnd('?', '.', '!', '।').trim(); val ev = env.powertrain == "EV"; val e = s.energy
        if (Volts.RUNS_ON.containsMatchIn(t)) return when { ev -> say("This ${env.vehicleCode} is fully electric: no petrol, no engine.", "यह ${env.vehicleCode} पूरी तरह इलेक्ट्रिक है: न पेट्रोल, न इंजन।", Kind.ANSWER, intent = "manual.ev")
            env.powertrain.endsWith("HEV") -> say("It's a hybrid: a petrol engine with an electric motor that helps.", "यह हाइब्रिड है: पेट्रोल इंजन और साथ में इलेक्ट्रिक मोटर।", Kind.ANSWER, intent = "manual.ev"); else -> say("This ${env.vehicleCode} runs on petrol.", "यह ${env.vehicleCode} पेट्रोल से चलती है।", Kind.ANSWER, intent = "manual.ev") }
        (Volts.reach(t) ?: Volts.reach(Text.fold(spokenRaw).trim().trimEnd('?', '.', '!', '।')))?.let { return reach(it) }
        if (!ev) {
            if (env.powertrain != "PET") return null
            if (Volts.BATTERY_RANGE.containsMatchIn(t)) return say("It runs on petrol, and the tank is good for about ${e.rangeKm} kilometres.", "यह पेट्रोल से चलती है, और टंकी में लगभग ${e.rangeKm} किलोमीटर का तेल है।", Kind.ANSWER, intent = "ice.fuel_range.get", screen = "energy")
            Volts.fuelPrice(t)?.let { p -> val w = if (p % 1f == 0f) "${p.toInt()}" else "$p"
                if (env.changeSetting("fuelPrice", p)) return say("Got it: $w rupees a litre. The Fuel page now shows what it costs to fill up.", "ठीक है, $w रुपए लीटर। अब फ्यूल पेज पर टंकी भरने का खर्च दिखेगा।", Kind.ACTION, intent = "ice.price.set", screen = "energy") }
            return null
        }
        if (e.plugged && !e.charging && Volts.AGAIN.matches(t)) return execute(Parse("ev.charging.on", confidence = 1.0, source = "rules", text = raw), raw, tokens)
        if (env.has("charge_timer") && Volts.TIMER_OFF.containsMatchIn(t)) return electric(Parse("ev.schedule.off", confidence = 1.0, source = "rules", text = raw))
        if (env.has("charge_timer") && Volts.TIMER_SET.containsMatchIn(t)) return electric(Parse("ev.time.set", confidence = 1.0, source = "rules", text = raw))
        if (Volts.ENGINE_OIL.containsMatchIn(t)) return say("There's no engine oil in this ${env.vehicleCode}: it's fully electric. At a service it gets brake fluid, a cabin filter and a check of the tyres.", "इस ${env.vehicleCode} में इंजन ऑयल नहीं होता, यह पूरी तरह इलेक्ट्रिक है। सर्विस में ब्रेक फ्लूइड, केबिन फ़िल्टर और टायर देखे जाते हैं।", Kind.ANSWER, Tier.MANUAL, "manual.ev")
        if (env.has("regen_levels")) Volts.regen(t, e.regen)?.let { l ->
            val n = Volts.REGEN_NAMES[l - 1]
            if (s.speedKmh > 0) return say("That changes how the car slows down, so I only do it when we're standing.", "इससे गाड़ी के रुकने का तरीक़ा बदलता है, इसलिए यह मैं सिर्फ़ खड़ी गाड़ी में करती हूँ।", Kind.REFUSED, intent = "ev.regen.set")
            val was = e.regen
            return done(car.setRegen(l), if (l == 3) "One pedal driving on: lift your foot and the car slows down to a stop." else "Energy recovery set to ${n.first}.", if (l == 3) "वन पेडल ड्राइविंग चालू: पैर उठाते ही गाड़ी धीमी होकर रुकेगी।" else "एनर्जी रिकवरी ${n.second} कर दी।", "energy", "ev.regen.set", undoFn = { car.setRegen(was) })
        }
        Volts.price(t)?.let { p -> val w = if (p % 1f == 0f) "${p.toInt()}" else "$p"
            if (env.changeSetting("unitPrice", p)) return say("Got it: $w rupees a unit. " + state(Parse("ev.cost.get"), raw, tokens).en, "ठीक है, $w रुपए यूनिट। " + state(Parse("ev.cost.get"), raw, tokens).hi, Kind.ACTION, intent = "ev.price.set", screen = "energy") }
        if (env.has("departure") && Volts.READY_BY.containsMatchIn(t)) timeOf(t, night = false)?.let { return departure(it, "ev.departure.set") }
        return null
    }

    /** Whether what is left takes us to [place] ("" for the running route), as far as the distance is known. */
    private fun reach(place: String): Reply {
        val ev = env.powertrain == "EV"; val km = env.routeKm; val range = s.energy.rangeKm; val stop = Parse(if (ev) "ivi.charge" else "ivi.fuel")
        if (km == null) {
            if (place.isBlank()) return say("The range is about $range kilometres now. Start a route and I'll tell you whether it's enough.", "अभी रेंज लगभग $range किलोमीटर है। रास्ता शुरू कीजिए, फिर बता दूँगी कि काफ़ी है या नहीं।", Kind.ANSWER, intent = "ev.reach")
            pending = Pending.Suggest(Parse("ivi.destination", slots = mapOf("place" to place), confidence = 1.0, source = "rules"), ttl())
            val name = place.removePrefix("the ").split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
            return say("The range is about $range kilometres now. Shall I start the route to $name? Then I can tell you whether it's enough.", "अभी रेंज लगभग $range किलोमीटर है। $name का रास्ता शुरू करूँ? फिर बता दूँगी कि काफ़ी है या नहीं।", Kind.ASK, intent = "ev.reach", expect = true)
        }
        val left = Volts.after(s, km); val what = if (ev) "battery" to "बैटरी" else "tank" to "टंकी"
        if (left >= 10) return say("Yes. It's $km kilometres to go and the range is about $range, so you arrive with around $left percent.", "हाँ। अभी $km किलोमीटर बाकी हैं और रेंज लगभग $range है, पहुँचने पर ${what.second} क़रीब $left प्रतिशत रहेगी।", Kind.ANSWER, intent = "ev.reach")
        pending = Pending.Suggest(stop, ttl()); val find = if (ev) "a charger" to "चार्जर" else "a petrol pump" to "पेट्रोल पंप"
        return if (left >= 0) say("Just about: $km kilometres to go with a range of about $range. I'd stop on the way. Shall I find ${find.first}?", "मुश्किल से: $km किलोमीटर बाकी हैं और रेंज लगभग $range है। बीच में रुकना ठीक रहेगा। ${find.second} ढूँढूँ?", Kind.ASK, intent = "ev.reach", expect = true)
            else say("No, not with what's in the ${what.first}: $km kilometres to go and about $range of range. Shall I find ${find.first}?", "नहीं, इतने में नहीं पहुँचेंगे: $km किलोमीटर बाकी हैं और रेंज लगभग $range है। ${find.second} ढूँढूँ?", Kind.ASK, intent = "ev.reach", expect = true)
    }
    /** The time of the day said in [t], as minutes; [night]: a bare "11" is the evening's. */
    private fun timeOf(t: String, night: Boolean): Int? = Volts.named(t) ?: Volts.by(t, night) ?: whenOf(t).first?.takeIf { Regex("\\d|[०-९]|\\b(?:one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|midnight|noon|ek|do|teen|char|chaar|paanch|panch|chhe|saat|aath|nau|das|gyarah|barah)\\b|एक|दो|तीन|चार|पाँच|पांच|छह|सात|आठ|नौ|दस|ग्यारह|बारह").containsMatchIn(t) }?.let { Volts.minute(t, it.hour, it.minute, night) }
    private fun departure(at: Int, i: String): Reply { val was = s.energy.readyAt
        return done(car.setDeparture(at), "The car will be cool and ready at ${Volts.en(at)}.", "${Volts.hi(at)} तक गाड़ी ठंडी और तैयार मिलेगी।", "energy", i, undoFn = { car.setDeparture(was) }) }

    /** Charging and its timers; null when this car lacks the part, so that the usual "can't" answers. */
    private fun electric(p: Parse): Reply? {
        val i = p.intent; val e = s.energy; val t = Text.fold(p.text)
        return when {
            i == "ev.charging.on" && !e.plugged && env.has("charge_timer") -> if (!s.body.chargePortOpen) offerInstead(Parse("body.charge_flap.open"), "The cable isn't in yet. Shall I open the charge port?", "केबल अभी नहीं लगी है। चार्ज पोर्ट खोल दूँ?", i) else say("The port is open. Plug the cable in, and charging starts by itself.", "पोर्ट खुला है। केबल लगाइए, चार्जिंग अपने आप शुरू हो जाएगी।", Kind.ANSWER, intent = i, screen = "energy")
            (i == "ev.time.set" || i == "ev.schedule.on") && env.has("charge_timer") -> { val at = timeOf(t, night = true) ?: if (i == "ev.time.set") { pending = Pending.Zone(Parse(i, text = p.text), ttl()); return say("At what time should charging start?", "चार्जिंग किस समय शुरू हो?", Kind.ASK, intent = i, expect = true) } else e.startAt ?: NIGHT; val was = e.startAt
                done(car.setChargeStart(at), "Charging will start at ${Volts.en(at)}" + (if (e.plugged) "." else ", once the cable is in."), "चार्जिंग ${Volts.hi(at)} शुरू होगी" + (if (e.plugged) "।" else ", केबल लगी होनी चाहिए।"), "energy", i, undoFn = { car.setChargeStart(was) }) }
            i == "ev.schedule.off" && env.has("charge_timer") -> { val was = e.startAt; if (was == null) say("There's no charging timer set.", "चार्जिंग का कोई टाइमर नहीं लगा है।", Kind.ANSWER, intent = i, screen = "energy") else done(car.setChargeStart(null), "Timer off. Charging starts as soon as the cable is in.", "टाइमर बंद। केबल लगते ही चार्जिंग शुरू होगी।", "energy", i, undoFn = { car.setChargeStart(was) }) }
            i == "ev.departure.set" && env.has("departure") -> timeOf(t, night = false)?.let { departure(it, i) } ?: run { pending = Pending.Zone(Parse(i, text = p.text), ttl()); say("When do you leave?", "कब निकलना है?", Kind.ASK, intent = i, expect = true) }
            i.startsWith("ev.precondition.") && env.has("battery_warming") -> i.endsWith(".on").let { on -> done(car.setBatteryWarming(on), if (on) "Preparing the battery. That makes fast charging quicker." else "Battery preparation off.", if (on) "बैटरी तैयार कर रही हूँ, इससे फ़ास्ट चार्जिंग जल्दी होती है।" else "बैटरी की तैयारी बंद।", "energy", i, undoFn = { car.setBatteryWarming(!on) }) }
            i == "ev.amps.set" && env.has("charge_amps") -> { val a = number(p)?.roundToInt(); val was = e.amps
                if (a == null) { pending = Pending.Zone(p, ttl()); say("How many ampere?", "कितने एम्पियर?", Kind.ASK, intent = i, expect = true) }
                else a.coerceIn(com.gemai.gemcar.Energy.AMPS_MIN, com.gemai.gemcar.Energy.AMPS_MAX).let { v -> done(car.setChargeAmps(v), (if (v != a) "It goes from ${com.gemai.gemcar.Energy.AMPS_MIN} to ${com.gemai.gemcar.Energy.AMPS_MAX} ampere, so I set $v." else "Charging current set to $v ampere."), "चार्जिंग करंट $v एम्पियर कर दिया।", "energy", i, undoFn = { car.setChargeAmps(was) }) } }
            i.startsWith("ev.v2l.") && env.has("power_out") -> i.endsWith(".on").let { on -> done(car.setPowerOut(on), if (on) "The power outlet is on. I switch it off before the battery gets low." else "The power outlet is off.", if (on) "पावर आउटलेट चालू है। बैटरी कम होने से पहले बंद कर दूँगी।" else "पावर आउटलेट बंद।", "energy", i, undoFn = { car.setPowerOut(!on) }) }
            i.startsWith("ev.connector_lock.") && !e.charging && e.plugged && env.has("charge_timer") -> i.endsWith(".lock").let { l -> done(car.setCableLocked(l), if (l) "The cable is locked." else "The cable is unlocked, you can pull it out.", if (l) "केबल लॉक कर दी।" else "केबल अनलॉक है, निकाल सकते हैं।", "energy", i) }
            i.startsWith("ev.connector_lock.") && !e.plugged && env.has("charge_timer") -> say("There's no cable plugged in.", "कोई केबल नहीं लगी है।", Kind.ANSWER, intent = i, screen = "energy")
            else -> null
        }
    }
    /** Eleven at night: what "charge at night" means. */
    private val NIGHT = 23 * 60

    /** Engine and fuel questions on an electric car: say so, and give the electric equivalent. */
    private fun evOnly(raw: String, mq: String): Reply? {
        if (env.powertrain != "EV") return null
        val w = " " + mq.lowercase() + " "
        if (listOf(" engine", " petrol", " diesel", " spark plug", " fuel").none { it in w }) return null
        val extra = when {
            " oil" in w -> env.manual.answer("reduction gearbox oil")?.spoken?.let { " The only oil is the reduction gear oil. $it" } ?: ""
            " fuel" in w || " petrol" in w -> " It charges instead: ask me about charging times."
            else -> " Ask me about the motor, battery or charging instead."
        }
        return say("This ${env.vehicleCode} is fully electric, so there's no engine, engine oil or fuel.$extra",
            "यह ${env.vehicleCode} पूरी तरह इलेक्ट्रिक है, इसमें इंजन, इंजन ऑयल या फ्यूल नहीं है।", Kind.ANSWER, Tier.MANUAL, "manual.ev")
    }

    // ================================================================== dialogue helpers
    private fun say(en: String, hi: String, kind: Kind = Kind.ACTION, tier: Tier = Tier.RULES, intent: String = "", screen: String? = null, expect: Boolean = false) =
        Reply(en, hi, kind = kind, tier = tier, intent = intent, screen = screen, expectReply = expect)

    /** Questions that want an explanation, advice or ideas rather than a fact or a command. */
    private fun open(raw: String): Boolean {
        val l = " " + Text.fold(raw) + " "
        return OPEN.any { " $it " in l }
    }

    private val WISHES_IT = Regex("^(?:(?:please|hey|gem|ok|okay|so|and)[ ,]+)*(?:don'?t|do not|never|make|let|have|get|keep|put|turn|switch|set|open|close|shut|lock|unlock|fold|manage|start|stop|show|light|warm|cool|heat|i want|i'?d like|i would like|we want)\\b", RegexOption.IGNORE_CASE)
    private fun isQuestion(raw: String, tokens: List<String>): Boolean {
        val l = " " + Text.fold(raw).replace("'s ", " is ") + " " + Loanwords.toLatin(Text.fold(raw)).first + " "
        if (requested(raw) || PLAY_FIRST.containsMatchIn(raw.trim()) && !raw.trim().endsWith("?")) return false
        // "Itna tez kyun hai, awaaz ghatao": it ends in an order, whatever was asked before that.
        if (ENDS_IN_ORDER.containsMatchIn(Text.fold(raw)) && !howTo(raw)) return false
        // "Make the door handles come out when I arrive": the "when" is part of the wish.
        if (WISHES_IT.containsMatchIn(Text.fold(raw)) && !raw.trim().endsWith("?") && nlu.top(raw)?.let { (label, p) -> p >= 0.5 && (isCarIntent(label) || label.startsWith("ivi.")) && !label.endsWith(".get") } == true) return false
        // "When I step away from the car don't lock it": a setting, whatever word it starts with.
        if (!raw.trim().endsWith("?") && nlu.top(raw)?.let { it.second >= 0.5 && nlu.isSetting(it.first, raw) } == true) return false
        // "Where's my car?" is asked for the car to show itself.
        if (nlu.top(raw)?.let { it.first == "body.locate" && it.second >= 0.6 } == true) return false
        if (YES_NO.containsMatchIn(l) && !DO_IT.containsMatchIn(l)) return true
        if (Regex("\\b(?:ho gaya|ho gayi|ho gaye|hua|hui|kar diya|kar di|band hai|lock hai|khula hai|on hai|off hai) (?:na|kya|naa)$|(?:हो गया|हो गई|हो गयी|हुआ|कर दिया) (?:ना|क्या)$").containsMatchIn(l.trim())) return true
        return raw.trim().endsWith("?") || QUESTION.any { " $it " in l } || l.trimStart().let { s -> QUESTION_START.any { s.startsWith("$it ") } }
    }

    /**
     * "Hazard lights on kar sakte ho kya", "why is it so hot, switch the AC on", "is there a way to make the wipers run by
     * themselves": put as a question, but something is wanted. The model has to read it as a command as well.
     */
    private fun requested(raw: String): Boolean {
        val f = Text.fold(raw).lowercase().trim().trimEnd('.', '!', '?')
        if (!ASKS_NICELY.containsMatchIn(f) && !ENDS_IN_REQUEST.containsMatchIn(f)) return false
        val (label, p) = nlu.top(raw) ?: return false
        return (p >= 0.5 || p >= 0.2 && nlu.literal(raw).intent == label) && isCarIntent(label) && !label.endsWith(".get") && !label.startsWith("status.")
    }

    private fun howTo(raw: String): Boolean {
        val l = Text.fold(raw)
        return HOW_TO.any { it in l }
    }

    /** The car without its event counters, which move even when nothing else does. */
    private fun still(c: CarState) = c.copy(body = c.body.copy(lockEvents = 0))

    /** The last reply came from [GemCar], so an unchanged car means it was like that already. */
    private var doneByCar = false

    /** "Closing the windows." said of windows that were closed all along becomes "The windows are already closed." */
    private fun already(done: String): String? {
        val first = done.substringBefore(". ").substringBefore("; ").trimEnd('.')
        fun be(x: String) = if (Regex("(?i)(?:windows|doors|lights?|wipers|mirrors|blinds|locks|vents|headlights|beams|hazards)$").containsMatchIn(x) && !x.endsWith("light")) "are" else "is"
        Regex("(The .+) (?:is|are) (on|off|locked|unlocked)").matchEntire(first)?.let { m -> return "${m.groupValues[1]} ${be(m.groupValues[1])} already ${m.groupValues[2]}." }
        when (first) { "Charging stopped" -> return "It isn't charging at the moment."; "Unfolding the mirrors" -> return "The mirrors are already unfolded."; "Folding the mirrors" -> return "The mirrors are already folded." }
        Regex("(Driver|Passenger) (seat|backrest) (forward|back|upright|reclined a little)").matchEntire(first)?.let { m -> val (who, what, way) = m.destructured
            return if (way == "upright") "The ${who.lowercase()}'s backrest is already upright." else "The ${who.lowercase()}'s $what is already as far ${if (way == "forward") "forward" else "back"} as it goes." }
        Regex("(Charge port|Headlights|Display|Climate) (closed|open|on auto|set to dark|set to light)").matchEntire(first)?.let { m -> val (x, how) = m.destructured; return "The ${x.lowercase()} ${be(x)} already $how." }
        Regex("(Opening|Closing) (.+)").matchEntire(first)?.let { m -> val x = m.groupValues[2]; if (Regex(" (?:to|a|by) ").containsMatchIn(" $x ")) return null
            return "${x.replaceFirstChar { it.uppercase() }} ${be(x)} already ${if (m.groupValues[1] == "Opening") "open" else "closed"}." }
        Regex("([A-Z][A-Za-z/ -]{1,40}) (on|off)").matchEntire(first)?.let { m -> val x = m.groupValues[1]; return "${if (x == "A/C") "The A/C" else x} ${be(x)} already ${m.groupValues[2]}." }
        Regex("(Locked|Unlocked)").matchEntire(first)?.let { return "The car is already ${first.lowercase()}." }
        Regex("Temperature set to (.+)").matchEntire(first)?.let { return "It's already set to ${it.groupValues[1]}." }
        Regex("Fan speed (\\d+)").matchEntire(first)?.let { return "The fan is already on speed ${it.groupValues[1]}." }
        return null
    }

    private fun compound(p: Parse): Reply {
        val parts = p.parts.map { execute(it, it.text, emptyList()) }
        val ok = parts.all { it.kind == Kind.ACTION || it.kind == Kind.ANSWER }
        return Reply(parts.joinToString(" ") { it.en }, parts.joinToString(" ") { it.hi }, kind = if (ok) Kind.ACTION else Kind.REFUSED,
            intent = "compound", screen = parts.lastOrNull { it.screen != null }?.screen)
    }

    private val TITLE = Regex(Text.pattern("^(.+?) (?:laga|baja|chala|suna|lagao|bajao|chalao|sunao|लगा|बजा|चला|सुना|लगाओ|बजाओ|चलाओ|सुनाओ)(?: (?:do|dena|दो|देना))?(?: (?:yaar|please|na|zara|यार|प्लीज|ना))?$"), RegexOption.IGNORE_CASE)
    private val HOW_MANY = Regex(Text.pattern("\\bkitn[aei]\\b|\\bhow (?:many|much)\\b|(?:^|\\s)कितन[ाेी](?=\\s|$)"), RegexOption.IGNORE_CASE)
    private val HARMLESS_DO = Regex("^(?:media\\.(?:content|source|radio|shuffle|repeat|play)|ivi\\.(?:service|fuel|charge|parking|read|recent_calls)|ui\\.|status\\.|body\\.(?:locate|flash))")
    private fun askToConfirm(p: Parse): Reply {
        // "Tum Hi Ho laga do": a song for sure, and its name is what stands before the verb.
        if (p.intent.startsWith("media.content.") && p.slots["query"] == null && !unsureHearing) TITLE.find(p.text.trim())?.groupValues?.get(1)?.trim()?.takeIf { it.split(' ').size >= 2 }?.let { return execute(p.copy(intent = "media.content.song", slots = p.slots + ("query" to it), confirm = false), p.text, emptyList()) }
        // "…, or search for?": a second reading that can't be said in words is no choice to offer.
        val alt = p.altId?.let { nlu.parseFor(it, p) }?.takeIf { it.intent != p.intent && !DANGLING.containsMatchIn(nlu.describe(it, Lang.EN).trim()) }
        // Two near-identical readings ("seat heat on" / "seat heat set") are the same request: just do it.
        val fam = { x: Parse -> x.intent.split('.').take(2).joinToString(".") }
        // Doors, locks, windows, seats that move, calls and the engine need more certainty than music or the fan.
        val sure = if (RISKY.any { p.intent.startsWith(it) }) 0.75 else 0.5
        if (p.confidence >= sure && (alt == null || fam(alt) == fam(p))) return execute(p.copy(confirm = false), p.text, emptyList())
        val described = choiceName(p, Lang.EN)
        // "Do you want me to search for?": the request wasn't understood well enough to ask about it.
        if (DANGLING.containsMatchIn(nlu.describe(p, Lang.EN).trim()) && p.intent !in CHOICE_NAMES) return unknown(p.text, emptyList())
        // A reversible, harmless action the driver most likely meant: do it and say so (they can say "undo").
        if (alt == null && p.confidence >= 0.4 && LOW_RISK.any { p.intent.startsWith(it) }) return execute(p.copy(confirm = false), p.text, emptyList())
        // Music, a place to look for, the radio: one reading, nothing in the car moves and "stop" takes it back. No "just to be sure".
        if ((alt == null || p.intent.startsWith("media.content.") && p.slots["query"] != null) && !unsureHearing && !loneHearing && p.confidence >= 0.3 && HARMLESS_DO.containsMatchIn(p.intent) && !Text.fold(p.text).contains('?') && !story(Text.fold(p.text))) return execute(p.copy(confirm = false), p.text, emptyList())
        pending = Pending.Confirm(p, alt, ttl())
        val en = described; val hi = choiceName(p, Lang.HI)
        return if (alt == null) say("Just to be sure, do you want me to $en?", "पक्का कर लूँ, क्या आप चाहते हैं: $hi?", Kind.ASK, intent = "dialog.confirm", expect = true)
        else say("Should I $en, or ${choiceName(alt, Lang.EN)}?", "$hi, या ${choiceName(alt, Lang.HI)}?", Kind.ASK, intent = "dialog.confirm", expect = true)
    }

    private fun isYes(t: List<String>) = t.any { it in YES } && t.none { it in NO }
    private fun isNo(t: List<String>) = t.any { it in NO }

    private fun resolvePending(p: Pending, raw: String, tokens: List<String>): Reply? {
        val words = Text.fold(raw).split(' ', ',', '.', '?', '!').filter { it.isNotBlank() }
        if (p !is Pending.Body && CANCEL_NOW.containsMatchIn(Text.fold(raw))) return say("Okay, cancelled.", "ठीक है, रद्द किया।", Kind.CHAT, intent = "dialog.confirm_no")
        return when (p) {
            is Pending.Confirm -> {
                val again = nlu.parse(raw)
                when {
                    p.alt != null && (words.any { it in SECOND } || (again.intent == p.alt.intent && again.intent != p.p.intent)) -> execute(p.alt, raw, tokens)
                    words.any { it in FIRST } || again.intent == p.p.intent -> execute(p.p.copy(confirm = false), raw, tokens)
                    isNo(words) -> say("Okay, I'll leave it.", "ठीक है, रहने देती हूँ।", Kind.CHAT, intent = "dialog.confirm_no")
                    // "Wiper chalu karo" has a "karo" in it and is still no yes to calling somebody.
                    somethingElse(raw) -> null
                    isYes(words) -> execute(p.p.copy(confirm = false), raw, tokens)
                    else -> null
                }
            }
            is Pending.Choose -> {
                val pick = when {
                    words.any { it in FIRST } -> 0
                    words.any { it in SECOND } -> 1
                    words.any { it in THIRD } -> p.options.lastIndex.coerceAtMost(2)
                    else -> nlu.parse(raw).let { a -> p.options.indexOfFirst { it.intent == a.intent } }.takeIf { it >= 0 }
                        ?: Text.fold(raw).trim().trimEnd('.', '?', '!').let { said -> p.options.indexOfFirst { Text.fold(choiceName(it, Lang.EN)) == said.lowercase() || Text.fold(choiceName(it, Lang.HI)) == said } }
                }
                when {
                    pick in p.options.indices -> p.options[pick].let { o -> if (o.slots["missing"] == "true") fillIn(o, o.text, tokens) else execute(o, o.text, emptyList()) }
                    isNo(words) -> say("Okay. Tell me another way?", "ठीक है। दूसरे तरीके से बताइए?", Kind.ASK, intent = "dialog.ask_what", expect = true)
                    isYes(words) && words.size <= 3 -> execute(p.options[0], p.options[0].text, emptyList())
                    else -> null
                }
            }
            is Pending.Suggest -> when {
                isNo(words) -> { unlockThen = null; say("Okay.", "ठीक है।", Kind.CHAT, intent = "dialog.confirm_no") }
                somethingElse(raw) -> { unlockThen = null; null }
                isYes(words) -> {
                    if (unlockThen == p.p) { unlockThen = null; car.setLocked(false); execute(p.p, raw, tokens).let { it.copy(en = "Unlocked. " + it.en, hi = "अनलॉक कर दिया। " + it.hi) } }
                    else execute(p.p, raw, tokens)
                }
                else -> null
            }
            is Pending.Who -> when {
                somethingElse(raw) -> null
                (isNo(words) || words.any { it in CANCEL }) && findContact(CORRECTION_LEAD.replace(raw.trim(), "").replace(Regex("^(?:not (?:that|this) one)[,\\s]+", RegexOption.IGNORE_CASE), "")) == null -> say("Okay, cancelled.", "ठीक है, रद्द किया।", Kind.CHAT)
                else -> {
                    val name = CORRECTION_LEAD.replace(raw.trim().trimEnd('.', '?', '!'), "").replace(Regex("^(?:not (?:that|this) one)[,\\s]+", RegexOption.IGNORE_CASE), "").ifBlank { raw.trim() }
                    when (p.intent) {
                        "ivi.call" -> call(name, p.app, p.body == "video")
                        "ivi.share_location" -> shareLocation(name, p.body == "eta", p.app)
                        else -> message(name, p.body, p.app)
                    }
                }
            }
            is Pending.Place -> when {
                somethingElse(raw) -> null
                words.size <= 2 && (isNo(words) || words.any { it in CANCEL }) -> say("Okay.", "ठीक है।", Kind.CHAT, intent = "dialog.confirm_no")
                else -> {
                    val again = nlu.parse(raw)
                    if (!again.isUnknown && again.intent.startsWith("ivi.") && again.intent != "ivi.destination") null
                    else execute(Parse("ivi.destination", slots = mapOf("place" to raw.trim().trimEnd('.', '?', '!').replace(Regex("^(?:to |go to |take me to |navigate to )", RegexOption.IGNORE_CASE), ""))), raw, tokens)
                }
            }
            is Pending.ManualAsk -> if (somethingElse(raw)) null else {
                // The reply alone ("charging time") may name another section; the offered section only fills in a fragment.
                val alone = env.manual.answer(manualQuery(raw, tokens))
                val within = p.topic?.takeIf { Text.fold(raw).split(' ').size <= 3 }?.let { t -> env.manual.answer("$t $raw")?.takeIf { it.topic.title == t } }
                val pick = when { within == null -> alone; alone == null -> within; alone.topic.title == within.topic.title -> within; env.manual.strong(manualQuery(raw, tokens)) || alone.score > within.score -> alone; else -> within }
                pick?.let { manualFrom(it, raw) }
                    ?: say("I couldn't find that in the manual. Try asking it another way, for example \"what's the tyre pressure?\"", "मैनुअल में यह नहीं मिला। दूसरे तरीके से पूछिए।", Kind.ANSWER, Tier.MANUAL, "manual.answer", expect = true)
            }
            is Pending.More -> when {
                // A new question ("how do I use launch control") is not an answer to "want the next step?".
                words.size > 5 -> null
                isNo(words) || words.any { it in CANCEL } -> say("Okay.", "ठीक है।", Kind.CHAT, intent = "dialog.confirm_no")
                isYes(words) || Regex("\\b(next|more|aage|aur|continue|go on|then)\\b|आगे|और").containsMatchIn(Text.fold(raw)) -> {
                    val rest = p.chunks.drop(1)
                    if (rest.isNotEmpty()) pending = Pending.More(p.title, rest, ttl(), p.steps)
                    say(p.chunks.first() + if (rest.isNotEmpty()) (if (p.steps) " Want the next step?" else " Want to hear the rest?") else "", p.chunks.first() + if (rest.isNotEmpty()) " आगे बताऊँ?" else "",
                        Kind.ANSWER, Tier.MANUAL, "manual.answer", "manual:${p.title}", expect = rest.isNotEmpty())
                }
                else -> null
            }
            is Pending.Note -> when {
                words.size <= 2 && (isNo(words) || words.any { it in CANCEL }) -> say("Okay, cancelled.", "ठीक है, रद्द किया।", Kind.CHAT, intent = "dialog.confirm_no")
                // "No, make it 7 pm" while Gem waits for what to remind about: the time changes, the question stays.
                CORRECTION_LEAD.containsMatchIn(raw) || Regex("^(?:make it|change it to|at)\\b").containsMatchIn(Text.fold(raw)) -> {
                    val t = CORRECTION_LEAD.replace(raw, "").replace(Regex("^(?:make it|change it to|set it (?:to|for))\\s+", RegexOption.IGNORE_CASE), "").trim()
                    val (at, rest) = whenOf(t)
                    if (at != null && rest.isBlank()) {
                        pending = Pending.Note(p.intent, t, ttl())
                        say("Okay, ${spokenTime(at).removePrefix("for ")}. What should I remind you about?", "ठीक है, ${Aloud.timeHi(at, env.now())}। किस बारे में याद दिलाऊँ?", Kind.ASK, intent = p.intent, expect = true)
                    } else note(Parse(p.intent, slots = mapOf("body" to (p.said + " " + t).trim())), "")
                }
                else -> note(Parse(p.intent, slots = mapOf("body" to (p.said + " " + raw.trim()).trim())), "")
            }
            is Pending.Body -> when {
                (words.size <= 2 && (isNo(words) || words.any { it in CANCEL })) || listOf(raw, asSaid).any { BODY_CANCEL.matches(Text.fold(it).lowercase().trim().trimEnd('.', '!')) } -> say("Okay, not sent.", "ठीक है, नहीं भेजा।", Kind.CHAT, intent = "dialog.confirm_no")
                else -> message(p.name, raw.trim(), p.app)
            }
            is Pending.Zone -> {
                // "Which door shall I open?" "Close all the doors": that is no answer, it is the next command.
                if (somethingElse(raw) && commandOf(raw).let { it.isCompound || it.intent != p.p.intent && it.intent.substringBeforeLast('.') + ".set" != p.p.intent }) return null
                val m = nlu.mentionOf(tokens)
                // "What brightness would you like?" "Sixty." / "Which colour?" "Blue, please."
                val n = com.gemai.gemvoice.nlu.Normalizer.normalize(raw)
                if (words.size <= 5 && !p.p.needsZone) {
                    if (n.color != null && (p.p.intent.startsWith("cabin.color.") || p.p.intent.startsWith("cabin.theme."))) return execute(p.p.copy(color = n.color, text = raw), raw, tokens)
                    val hindi = words.singleOrNull { it in HINDI_NUMBERS }?.let { HINDI_NUMBERS.getValue(it) }
                    if (n.quantities.isEmpty() && hindi != null && p.p.intent.endsWith(".set")) return execute(p.p.copy(quantities = listOf(com.gemai.gemvoice.nlu.Quantity(hindi, null)), text = raw), raw, tokens)
                    if (n.quantities.isNotEmpty() && p.p.intent.endsWith(".set") && n.color == null) return execute(p.p.copy(quantities = n.quantities, text = raw), raw, tokens)
                }
                val zone = m?.let { nlu.resolveZone(p.p.intent, it) } ?: if (words.any { it in ALL_WORDS }) "all".takeIf { "all" in (nlu.zonesByIntent[p.p.intent] ?: emptySet()) } else null
                when {
                    zone != null -> execute(p.p.copy(zone = zone, needsZone = false), raw, tokens)
                    isNo(words) -> say("Okay, cancelled.", "ठीक है, रद्द किया।", Kind.CHAT)
                    else -> null
                }
            }
        }
    }

    /** "and the passenger side?", "make it 24", "thoda aur", "and the rear?" after a manual answer. */
    private fun followUp(raw: String, tokens: List<String>, parse: Parse): Reply? {
        val l = Text.fold(raw)
        if (correcting) correction(raw, l, tokens, parse)?.let { return it }
        // "the other one": the opposite side of what was just done.
        if (lastAction != null && OTHER_ONE.containsMatchIn(l) && lastAction!!.zone != null) {
            val opposite = mapOf("driver" to "front_passenger", "front_passenger" to "driver", "passenger" to "driver", "rear_left" to "rear_right", "rear_right" to "rear_left", "left" to "right", "right" to "left")[lastAction!!.zone]
            if (opposite != null) return execute(lastAction!!.copy(zone = opposite, needsZone = false), raw, tokens)
        }
        val cue = correcting || FOLLOW_CUES.any { l.startsWith("$it ") || l == it } || MORE.any { l == it || l.startsWith("$it ") }
        val last = lastAction
        // "Close it", "now turn it off", "is the AC on? … turn it off": the same thing as before, the other way.
        val bare = l.replace(Regex("^(?:(?:now|ab|and|then|aur|okay|ok|so|please|no|actually|wait|nahi|bas|enough|that'?s enough|that'?s done|done|alright|अब|और|बस)[\\s,]+)+"), "").replace(Regex("^(?:get rid of|kill|lose|end) (?=(?:it|them|that|those|these)\\b)"), "turn off ")
        val subject = last ?: lastSubject
        if (subject != null && (PRONOUN_FLIP.matches(bare) || BARE_FLIP.matches(bare))) {
            val f = flip(subject.intent, bare) ?: subject.intent.takeIf { subject === lastSubject && last == null && Regex("\\b(on|open|kholo|khol|chalu)\\b").containsMatchIn(bare) == subject.intent.let { i -> i.endsWith(".on") || i.endsWith(".open") } }
            if (f != null) return execute(subject.copy(intent = f, quantities = emptyList(), needsZone = false), raw, tokens)
        }
        // "And the passenger side too" after "a bit warmer": that side to the same temperature.
        if (last != null && (last.intent.startsWith("hvac.relative.warmer") || last.intent.startsWith("hvac.relative.cooler") || last.intent == "hvac.temp.set" || last.intent.startsWith("hvac.") && Normalizer.normalize(raw).quantities.any { it.value in 15.0..30.0 })) {
            val z = nlu.mentionOf(tokens)?.let { nlu.resolveZone("hvac.temp.set", it) }
            if (z != null && z != "driver" && z != "all" && parse.intent.let { it == Parse.UNKNOWN || it.startsWith("hvac.") || parse.confirm }) {
                val n0 = Normalizer.normalize(raw).quantities
                return execute(Parse("hvac.temp.set", zone = z, quantities = n0.ifEmpty { listOf(com.gemai.gemvoice.nlu.Quantity(s.climate.driverTemp.toDouble(), "celsius")) }), raw, tokens)
            }
        }
        val sameFamily = last != null && !parse.isUnknown && parse.intent.substringBefore('.') == last.intent.substringBefore('.')
        // "Move my seat forward" then "recline the driver seat": a new action was named, it isn't the same one for that seat.
        val named = last != null && !parse.isUnknown && !parse.confirm && !parse.needsZone && sameFamily && parse.intent != last.intent
        val zoneOnly = !named && (parse.source != "grammar" || parse.confirm || parse.needsZone) && tokens.filterNot { it in ZONE_FILLER || it.startsWith("#") }.size <= 2 && nlu.mentionOf(tokens) != null
        val weak = parse.isUnknown && tokens.size <= 4 || zoneOnly || (parse.confirm || parse.needsZone) && sameFamily
        val setIt0 = Regex("^(?:make it|set it(?: to| at)?|put it(?: on| at| to)?|keep it(?: at| on)?|to|at|isko|ise|इसे)\\b").containsMatchIn(bare) && Normalizer.normalize(raw).quantities.isNotEmpty()
        // "AC to 24" then "and fan speed three": a different control was named, so the number is its own.
        val otherThing = last != null && !parse.isUnknown && !parse.confirm && parse.source == "grammar" && parse.intent.split('.').take(2) != last.intent.split('.').take(2)
        // "wipers on" then "fast": the speed of what was just switched on.
        if (last != null && last.intent.startsWith("wiper.front") && parse.isUnknown) {
            val w = bare.trim()
            if (Regex("^(?:fast|faster|fast speed|high|tez|tez karo|full|max|जल्दी|तेज़|तेज)$").matches(w)) return execute(Parse("wiper.front.high"), raw, tokens)
            if (Regex("^(?:slow|slower|low|dheere|dheema|धीमा|धीरे)$").matches(w)) return execute(Parse("wiper.front.low"), raw, tokens)
        }
        if (last != null && !otherThing && (cue || weak || setIt0 || parse.intent == last.intent && parse.zone == null && tokens.size <= 4)) {
            val m = nlu.mentionOf(tokens)
            val zone = m?.let { nlu.resolveZone(last.intent, it) }
            val n = Normalizer.normalize(raw)
            // "the rear left one": "one" points at a thing, it is not a number.
            val said = if (Regex("\\bone\\b").containsMatchIn(l) && !Regex("\\d|\\b(?:level|number|to|at|by)\\b").containsMatchIn(l)) emptyList() else n.quantities
            val q = if (said.isNotEmpty()) said else last.quantities
            if (zone != null && (zone != last.zone || zoneOnly)) {
                if (correcting && zone != last.zone && undo != null && undoTurn == turnNo - 1) runCatching { undo!!.invoke() }
                return execute(last.copy(intent = turned(last.intent, l), zone = zone, needsZone = false, quantities = q), raw, tokens)
            }
            val setIt = Regex("^(?:make it|set it(?: to| at)?|put it(?: on| at| to)?|keep it(?: at| on)?|to|at|isko|ise|इसे)\\b").containsMatchIn(bare)
            if (said.isNotEmpty() && (parse.isUnknown || parse.intent == last.intent || cue || setIt || parse.confirm && sameFamily)) {
                // "level 1" after "seat heating on": the set form of the same control; "make it 60" after "volume up": the volume
                val set = last.intent.removeSuffix(".on") + ".set"
                val intent = when {
                    last.intent.startsWith("media.volume") -> "media.volume.set"
                    last.intent.startsWith("hvac.relative.fan") -> "hvac.fan.set"
                    last.intent.startsWith("hvac.relative.") -> "hvac.temp.set"
                    last.intent.endsWith(".on") && nlu.zonesByIntent.containsKey(set) -> set
                    else -> last.intent
                }
                return execute(last.copy(intent = intent, quantities = said, needsZone = false), raw, tokens)
            }
            if (weak || cue) {
                if (littleMore(asSaid)) onward()?.let { return it }
                if (l.split(' ').any { it in MORE }) relative(last, +1)?.let { return it }
                if (l.split(' ').any { it in LESS }) relative(last, -1)?.let { return it }
            }
        }
        if (lastManualWords.isNotEmpty() && (cue || parse.isUnknown)) {
            val fresh = ManualIndex.words(manualQuery(raw, tokens)).map { it.first() }.filter { it !in ManualIndex.STOP && it !in FOLLOW_CUES }
            if (fresh.isEmpty()) return null
            // A complete new question answers on its own; only a fragment ("and the rear?") borrows the last topic.
            if (!cue && (fresh.size > 2 || env.manual.covers(fresh.joinToString(" ")))) return null
            val swapped = lastManualWords.filter { w -> OPPOSITE[w]?.let { it !in fresh } ?: true }
            val q = (swapped + fresh).distinct().joinToString(" ")
            env.manual.answer(q)?.let { return manualFrom(it, q) }
        }
        return null
    }

    /**
     * The driver corrects what Gem just did ("no, Priya", "actually decrease it", "actually the railway station", "no,
     * make it 7 pm"): the last action is taken back where it can be, and the corrected one is done instead.
     */
    private fun correction(raw: String, l: String, tokens: List<String>, parse: Parse): Reply? {
        val last = lastDone ?: return null
        val fresh = undo != null && undoTurn == turnNo - 1
        fun takeBack() { if (fresh) { runCatching { undo!!.invoke() }; undo = null } }
        val words = l.split(' ').filter { it.isNotBlank() }
        // Calls and messages: "no, Priya", "not that one, Aarav Sharma", "send it to Rahul instead".
        if (last.intent == "ivi.call" || last.intent == "ivi.send") {
            val who = l.replace(Regex("^(?:(?:no )?not (?:that|this) one|(?:call|phone|ring|message|text|whatsapp)(?: to)?|send (?:it|that|this|the message)? ?to|to)\\s+"), "")
                .replace(Regex("\\s+(?:ko|को|instead|please|ko call karo|ko phone karo|ko karo|को करो|को फोन करो)$"), "").trim()
            if (who.isNotBlank() && who.split(' ').size <= 3) findContact(who)?.let { name ->
                return if (last.intent == "ivi.call") { env.hangUp(); call(name) } else message(name, last.slots["body"], last.slots["app"])
            }
        }
        // Destinations: "actually the railway station".
        if (last.intent in setOf("ivi.destination", "ivi.home", "ivi.work") && (parse.isUnknown || parse.intent == "ivi.destination" || parse.confirm)) {
            val place = raw.trim().trimEnd('.', '!').replace(Regex("^(?:go |take me |navigate |chalo )?(?:to |towards )?(?:the )?", RegexOption.IGNORE_CASE), "")
            if (place.isNotBlank() && place.split(' ').size <= 5)
                return execute(when (Text.fold(place)) { "home", "ghar", "घर" -> Parse("ivi.home"); "office", "work", "ऑफिस" -> Parse("ivi.work"); else -> Parse("ivi.destination", slots = mapOf("place" to place)) }, raw, tokens)
        }
        // Reminders: "no, make it 7 pm"; notes: "no, buy bread".
        if (last.intent == "note.reminder" && lastNoteText != null && Regex("\\d|\\b(?:am|pm|baje|tomorrow|kal|minutes?|hours?)\\b").containsMatchIn(Normalizer.normalize(raw).light + " " + l)) {
            takeBack()
            val time = Normalizer.normalize(raw).light.replace(Regex("^(?:make it|change it to|set it (?:to|for)|move it to|instead)\\s+"), "")
            return note(Parse("note.reminder", slots = mapOf("body" to "$time ${lastNoteText!!}")), "")
        }
        if (last.intent == "note.add" && (parse.isUnknown || parse.intent == "note.add" || parse.intent.startsWith("assistant."))) {
            takeBack()
            return note(Parse("note.add", slots = mapOf("body" to raw.trim().replace(Regex("^(?:make it|change it to|it should say|write)\\s+", RegexOption.IGNORE_CASE), ""))), raw)
        }
        // "headlights on" then "actually keep them on auto".
        if (last.intent.startsWith("light.headlights") && Regex("\\bauto\\b|ऑटो").containsMatchIn(l)) { takeBack(); return execute(Parse("light.auto_headlights.on"), raw, tokens) }
        // "AC off" then "actually keep it on": the switch goes back.
        if (Regex("^(?:(?:no|actually|wait)[ ,]+)*(?:keep|leave) (?:it|them|that) (?:on|running|chalu)$|^(?:chalu|on) (?:hi )?rehne do$").matches(l) && last.intent.endsWith(".off")) {
            if (fresh) { takeBack(); return say("Okay, I'll keep it on.", "ठीक है, चालू रहने दिया।", intent = last.intent.removeSuffix(".off") + ".on") }
            return execute(last.copy(intent = last.intent.removeSuffix(".off") + ".on"), raw, tokens)
        }
        if (Regex("^(?:(?:no|actually|wait)[ ,]+)*(?:keep|leave) (?:it|them|that) off$|^band (?:hi )?rehne do$").matches(l) && last.intent.endsWith(".on")) {
            if (fresh) { takeBack(); return say("Okay, I'll keep it off.", "ठीक है, बंद रहने दिया।", intent = last.intent.removeSuffix(".on") + ".off") }
            return execute(last.copy(intent = last.intent.removeSuffix(".on") + ".off"), raw, tokens)
        }
        // "fan up" then "no, max it": the top of the same control.
        if (Regex("\\b(?:max|maximum|full|highest|poora|pura)\\b").containsMatchIn(l) && parse.let { it.isUnknown || it.confirm || it.intent.startsWith("dialog.") || it.intent.startsWith("hvac.mode.max") }) {
            when {
                last.intent.startsWith("hvac.relative.fan") || last.intent.startsWith("hvac.fan") -> return execute(Parse("hvac.fan.set", zone = "all", quantities = listOf(com.gemai.gemvoice.nlu.Quantity(3.0, "level"))), raw, tokens)
                last.intent.startsWith("media.volume") -> return execute(Parse("media.volume.set", quantities = listOf(com.gemai.gemvoice.nlu.Quantity(100.0, "percent"))), raw, tokens)
                last.intent.startsWith("seat.heat") || last.intent.startsWith("seat.vent") -> return execute(last.copy(intent = last.intent.substringBeforeLast('.') + ".set", quantities = listOf(com.gemai.gemvoice.nlu.Quantity(3.0, "level")), slots = last.slots + ("level" to "3")), raw, tokens)
            }
        }
        // "front defrost on" then "actually the rear window".
        if (last.intent.startsWith("hvac.front_defrost") && Regex("\\b(?:rear|back|peeche|pichhla|pichla)\\b|पीछे|पिछला").containsMatchIn(l)) { takeBack(); return execute(Parse(last.intent.replace("front_defrost", "rear_defrost")), raw, tokens) }
        if (last.intent.startsWith("hvac.rear_defrost") && Regex("\\b(?:front|windscreen|windshield|aage|saamne)\\b|आगे|सामने").containsMatchIn(l)) { takeBack(); return execute(Parse(last.intent.replace("rear_defrost", "front_defrost")), raw, tokens) }
        // Boot and front trunk: "open the boot" then "actually the front one".
        if (last.intent.startsWith("body.trunk.") && Regex("\\b(?:front|aage|frunk|bonnet|hood)\\b|आगे").containsMatchIn(l)) { takeBack(); return execute(last.copy(intent = last.intent.replace("body.trunk.", "body.frunk.")), raw, tokens) }
        if (last.intent.startsWith("body.frunk.") && Regex("\\b(?:back|rear|boot|trunk|dikki|peeche)\\b|पीछे|डिक्की").containsMatchIn(l)) { takeBack(); return execute(last.copy(intent = last.intent.replace("body.frunk.", "body.trunk.")), raw, tokens) }
        // The opposite step: "increase the volume" then "actually decrease it" / "nahi ghatado".
        val rel = mapOf("media.volume_up" to "media.volume_down", "media.volume_down" to "media.volume_up", "hvac.relative.fan_up" to "hvac.relative.fan_down",
            "hvac.relative.fan_down" to "hvac.relative.fan_up", "hvac.relative.warmer" to "hvac.relative.cooler", "hvac.relative.cooler" to "hvac.relative.warmer")
        rel[last.intent]?.let { opp ->
            val wantsOpp = parse.intent == opp || (if (last.intent.endsWith("up") || last.intent.endsWith("warmer")) words.any { it in LESS } || "decrease" in l else words.any { it in MORE } || "increase" in l)
            if (wantsOpp) {
                if (fresh) takeBack() else execute(Parse(opp), raw, tokens)
                return execute(Parse(opp), raw, tokens)
            }
        }
        // The same control, done differently: "move the seat forward" then "actually move it back".
        if (!parse.isUnknown && !parse.isCompound && isCarIntent(parse.intent) && parse.intent.substringBeforeLast('.') == last.intent.substringBeforeLast('.') && parse.intent != last.intent) {
            takeBack()
            return execute(if (parse.needsZone && last.zone != null) parse.copy(zone = last.zone, needsZone = false, confirm = false) else parse.copy(confirm = false), raw, tokens)
        }
        return null
    }

    /** The same control for another side, the way the driver now says: "close it", then "and OPEN the passenger one". */
    private fun turned(intent: String, said: String): String {
        val on = SAYS_OPEN.containsMatchIn(said); val off = SAYS_CLOSE.containsMatchIn(said)
        if (on == off || intent.endsWith(".set") && on) return intent
        val isOff = Regex("\\.(?:off|close|raise)$").containsMatchIn(intent)
        return if (on == isOff || off && intent == "window.set") flip(intent, if (off) "close" else "open") ?: intent else intent
    }
    private val SAYS_OPEN = Regex(Text.pattern("\\b(?:open|on|start|khol\\w*|chalu|chalao|chala do)\\b|खोल|चालू|ऑन"), RegexOption.IGNORE_CASE)
    private val SAYS_CLOSE = Regex(Text.pattern("\\b(?:close|shut|off|stop|band|bandh)\\b|बंद|ऑफ"), RegexOption.IGNORE_CASE)

    /** The opposite action of [intent] for "close it" / "turn them off" (null when there is none or it isn't reversed). */
    private fun flip(intent: String, said: String): String? {
        val off = Regex("\\b(?:close|shut|off|lock|stop|band)\\b").containsMatchIn(said)
        val pairs = listOf(".open" to ".close", ".on" to ".off", ".lock" to ".unlock", ".raise" to ".lower")
        for ((a, b) in pairs) {
            if (intent.endsWith(a) && off && a != ".lock") return intent.removeSuffix(a) + b
            if (intent.endsWith(b) && !off) return intent.removeSuffix(b) + a
            if (a == ".lock" && intent.endsWith(".lock") && Regex("\\bunlock\\b").containsMatchIn(said)) return intent.removeSuffix(".lock") + ".unlock"
            if (a == ".lock" && intent.endsWith(".unlock") && Regex("\\block\\b").containsMatchIn(said)) return intent.removeSuffix(".unlock") + ".lock"
        }
        // "Wipers on auto" then "turn them off": the family's off.
        if (intent == "window.vent" || intent == "window.set") return if (off) "window.close" else "window.open"
        val fam = intent.substringBeforeLast('.')
        if (off && nlu.entries.any { it.intent == "$fam.off" } && !intent.endsWith(".off")) return "$fam.off"
        if (!off && intent.endsWith(".off") && nlu.entries.any { it.intent == "$fam.on" }) return "$fam.on"
        return null
    }

    /** "A little more" goes on the way it went: after cooler comes cooler, after "I'm hot" too. */
    private fun littleMore(said: String): Boolean = Text.fold(Normalizer.stripWake(said)).split(Regex("[\\s,.!।]+")).filter { it.isNotBlank() }.let { w -> w.size <= 6 && w.any { it in ONCE_MORE } && w.all { it in ONCE_MORE || it in A_BIT } }
    private val ONCE_MORE = "more aur और zyada jyada ज़्यादा ज्यादा".split(' ').map(Text::fold).toSet()
    private val A_BIT = "a just some please zara little bit tad thoda thodi sa karo kar do थोड़ा थोड़ी सा ज़रा करो कर दो".split(' ').map(Text::fold).toSet()
    private fun onward(): Reply? = when (lastDone?.intent) {
        "comfort.hot", "hvac.relative.cooler" -> "hvac.relative.cooler"
        "comfort.cold", "hvac.relative.warmer" -> "hvac.relative.warmer"
        else -> null
    }?.let { execute(Parse(it, zone = lastDone?.zone), "", emptyList()) }

    private fun relative(p: Parse, dir: Int): Reply? = when {
        p.intent.startsWith("hvac.temp") || p.intent.startsWith("hvac.relative.warmer") || p.intent.startsWith("hvac.relative.cooler") ->
            execute(Parse(if (dir > 0) "hvac.relative.warmer" else "hvac.relative.cooler"), "", emptyList())
        p.intent.startsWith("hvac.fan") || p.intent.startsWith("hvac.relative.fan") -> execute(Parse(if (dir > 0) "hvac.relative.fan_up" else "hvac.relative.fan_down"), "", emptyList())
        p.intent.startsWith("media.volume") -> execute(Parse(if (dir > 0) "media.volume_up" else "media.volume_down"), "", emptyList())
        p.intent.startsWith("window.") -> {
            val pos = windowPositions(p.zone).firstOrNull() ?: WindowPos.FRONT_LEFT
            val now = (s.windows.of(pos) * 100).roundToInt()
            execute(p.copy(intent = "window.set", quantities = listOf(com.gemai.gemvoice.nlu.Quantity((now + dir * 25.0).coerceIn(0.0, 100.0), "percent"))), "", emptyList())
        }
        else -> null
    }

    // ================================================================== unknown → manual → AI
    private fun unknown(raw: String, tokens: List<String>): Reply {
        if (Regex("\\bspeaker|speakerphone|स्पीकर", RegexOption.IGNORE_CASE).containsMatchIn(raw) && Regex("\\b(?:call|it|phone)\\b|कॉल", RegexOption.IGNORE_CASE).containsMatchIn(raw))
            return say("Calls already play through the car speakers.", "कॉल पहले से गाड़ी के स्पीकर पर है।", Kind.ANSWER, intent = "ivi.speaker")
        people(raw)?.let { return it }
        // "My back was hurting, turn on the massage": the reason first, then the request. Act on the request.
        REQUEST_START.find(raw)?.takeIf { it.range.first > 4 && !story(Text.fold(raw)) }?.let { m ->
            val ask = raw.substring(m.range.last + 1).trim()
            val p = nlu.parse(ask)
            if (!p.isUnknown && !p.confirm && p.confidence >= 0.6 && p.slots["missing"] != "true" && nlu.agreed(p)) return execute(p, ask, com.gemai.gemvoice.nlu.Normalizer.normalize(ask).tokens)
        }
        // "Turn it off" with nothing before it, or just "the window": the missing half is the question.
        if (nlu.isBare(raw)) return say("What should I ${if (Regex("\\b(?:off|band|close|stop|shut)\\b|बंद").containsMatchIn(Text.fold(raw))) "turn off or close" else "do that to"}?", "किसे?", Kind.ASK, intent = "dialog.ask_what", expect = true)
        vague(raw)?.let { return it }
        manualReply(raw, tokens)?.let { return it }
        // "मैं अभी आया, एसी बंद मत करना": whatever it was about, it is not to be done.
        if (!isQuestion(raw, tokens) && Regex("(?:^|\\s)(?:mat|मत) \\S+|^(?:please )?(?:don'?t|do not) (?!know|think|like|have|care|worry|mind)\\w+", RegexOption.IGNORE_CASE).containsMatchIn(Text.fold(raw))) return dialog(Parse("dialog.negated"))
        // Most likely something for the manual, if the model isn't sure of it: a near answer beats none.
        if (nlu.top(raw)?.first == com.gemai.gemvoice.nlu.IntentModel.MANUAL && isQuestion(raw, tokens)) env.manual.loose(manualQuery(raw, tokens))?.let { return manualFrom(it, manualQuery(raw, tokens)) }
        offer(raw)?.let { return it }
        // "How do I clean the camera": about this car, and not in its manual. Said so, with who would know.
        if (CARE_OF_CAR.containsMatchIn(Text.fold(raw).trim())) { pending = Pending.Suggest(Parse("ivi.nearby", slots = mapOf("place" to "car service center")), ttl())
            return say("I couldn't find that in this car's manual. A service centre would know. Shall I find one nearby?", "यह मुझे गाड़ी के मैनुअल में नहीं मिला। सर्विस सेंटर वाले बता सकते हैं। पास में ढूँढूँ?", Kind.ASK, Tier.MANUAL, "manual.none", expect = true).copy(needsAi = true) }
        if (!SOMEONES_WORDS.containsMatchIn(Text.fold(raw).trim())) (SmallTalk.aboutGem(Text.fold(raw), seed(raw)) ?: SmallTalk.aboutGem(Text.fold(asSaid), seed(raw)))?.let { return line(it, raw) }
        // In a loud car "say it differently" is the wrong advice.
        if (loud && unsureHearing && lost < 2) {
            if (lost == 1 && s.climate.on && s.climate.fan >= com.gemai.gemcar.Climate.FAN_MAX) { pending = Pending.Suggest(Parse("hvac.relative.fan_down"), ttl()); return say("It's loud in here. Shall I turn the fan down?", "यहाँ शोर बहुत है। फ़ैन धीमा कर दूँ?", Kind.ASK, intent = "unknown", expect = true) }
            return say("It's loud in here and I missed that. Once more, a little closer to the screen?", "शोर में ठीक से सुनाई नहीं दिया। ज़रा पास आकर फिर से कहेंगे?", Kind.UNKNOWN, intent = "unknown", expect = true)
        }
        return line(SmallTalk.lost(Text.fold(raw), seed(raw), lost), raw)
    }

    /**
     * "If it rains, close the windows": Gem can't watch for that, but it can say so and offer to do it now. ("Lock the car
     * when I walk away" is a feature the model knows; "if possible" and "if you can" are only manners.)
     */
    private fun conditional(raw: String): Reply? {
        Moments.split(raw)?.let { m -> forAMoment(raw, m)?.let { return it } }
        val f = Text.fold(raw).trim().trimEnd('.', '!', '?')
        val m = CONDITION.find(f) ?: return null
        val (cond, command) = m.groupValues.drop(1).filter { it.isNotEmpty() }.takeIf { it.size == 2 } ?: return null
        if (cond.split(' ').size < 2 || Regex("\\b(?:you|possible|sake|sakt[ei]|mind|okay|ok|zaroorat|need)\\b|सक|संभव|ज़रूरत|जरूरत", RegexOption.IGNORE_CASE).containsMatchIn(cond)) return null
        val p = nlu.parse(command)
        if (p.intent.startsWith("wiper.front") && !p.intent.endsWith(".off") && Moments.rain(cond)) return execute(Parse("wiper.front.auto", text = raw), raw, emptyList())
        if ((p.intent == "light.headlights.on" || Moments.lights(command)) && Moments.dark(cond)) return execute(Parse("light.auto_headlights.on", text = raw), raw, emptyList())
        nlu.top(raw)?.let { (label, p) -> if (p >= 0.5 && !label.startsWith("_") && label != "routine.conditional") return null }
        if (p.isUnknown || p.confirm || p.isCompound || p.confidence < 0.6 || p.needsZone || !(isCarIntent(p.intent) || p.intent == "media.pause" || p.intent == "media.mute") || p.intent.endsWith(".get")) return null
        pending = Pending.Suggest(p, ttl())
        return say("I can't watch for that yet, but I can do it now. Shall I ${choiceName(p, Lang.EN)}?", "मैं इसका इंतज़ार अभी नहीं कर सकती, पर अभी कर सकती हूँ: ${choiceName(p, Lang.HI)}?", Kind.ASK, intent = "routine.conditional", expect = true)
    }
    /** The moment is said after the command, or without "when": the command must not simply be carried out. */
    private fun forAMoment(raw: String, m: Moments.Split): Reply? {
        if (story(Text.fold(raw)) || AT_HOME.containsMatchIn(Text.fold(raw))) return null
        // Locking when the driver walks away, automatic lights and wipers: the car does watch for these.
        nlu.top(raw)?.let { (label, p) -> if (p >= 0.5 && Regex("walkaway|approach|present|auto|^_").containsMatchIn(label)) return null }
        val p = commandOf(m.command)
        if (p.isUnknown || p.intent.endsWith(".get") || p.intent == "dialog.negated") return null
        val all = if (p.isCompound) p.parts else listOf(p)
        if (all.any { !isCarIntent(it.intent) && !it.intent.startsWith("media.") } || !p.isCompound && p.confidence < 0.6) return null
        if (p.intent.startsWith("wiper.front") && !p.intent.endsWith(".off") && Moments.rain(m.moment)) return execute(Parse("wiper.front.auto", text = raw), raw, emptyList())
        if ((p.intent == "light.headlights.on" || Moments.lights(m.command)) && Moments.dark(m.moment)) return execute(Parse("light.auto_headlights.on", text = raw), raw, emptyList())
        if (p.isCompound || p.confirm || p.needsZone || all.any { OPENS.containsMatchIn(it.intent) })
            return say("I can't watch for that. Tell me when it's time and I'll do it.", "मैं इसका इंतज़ार नहीं कर सकती। समय आने पर बताइए, मैं कर दूँगी।", Kind.REFUSED, intent = "routine.conditional")
        pending = Pending.Suggest(p, ttl())
        return say("I can't watch for that yet, but I can do it now. Shall I ${choiceName(p, Lang.EN)}?", "मैं इसका इंतज़ार अभी नहीं कर सकती, पर अभी कर सकती हूँ: ${choiceName(p, Lang.HI)}?", Kind.ASK, intent = "routine.conditional", expect = true)
    }
    /** Gem waits for a name, a place or a question about the manual, and the driver says "open the window": that comes first. */
    private fun somethingElse(raw: String): Boolean {
        val p = commandOf(raw); if (p.isUnknown || p.confirm || p.intent.endsWith(".get")) return false
        val all = if (p.isCompound) p.parts else listOf(p)
        val known = p.source in setOf("grammar", "rules", "rule", "compound", "names") || nlu.agreed(p)
        return known && p.confidence >= 0.8 && (all.all { isCarIntent(it.intent) || it.intent.startsWith("media.") } && Moments.saysToDo(raw) || p.intent.startsWith("note.") || p.intent in setOf("ivi.call", "ivi.home", "ivi.work", "ivi.fuel", "ivi.charge", "ivi.parking", "ivi.food", "ivi.nearby", "ivi.sos", "assistant.joke", "assistant.time", "assistant.date", "assistant.weather") && (p.intent != "ivi.call" || Regex("\\bcall\\b|कॉल|फोन", RegexOption.IGNORE_CASE).containsMatchIn(Text.fold(raw)))) ||
            DELAY.containsMatchIn(" ${Text.fold(raw)} ") && nlu.parse(DELAY.replace(" ${Text.fold(raw)} ", " ").trim()).let { !it.isUnknown && isCarIntent(it.intent) }
    }
    private fun commandOf(said: String): Parse = Moments.cabinLight(said)?.let { Parse(if (it) "cabin.light.roof.on" else "cabin.light.roof.off", text = said) } ?: nlu.parse(said)
    /** What opens or unlocks the car: only ever at the moment it is asked for. */
    private val OPENS = Regex("^(?:body\\.(?:door|trunk|frunk|lock\\.unlock|charge|fuel|hood)(?!.*\\.close)|window\\.(?:open|lower|set|vent)|body\\.sunroof\\.open|ice\\.)")

    /** Said plainly, and meant plainly: see [Moments]. */
    private fun plainly(raw: String, tokens: List<String>, lang: Lang): Reply? {
        if (SOMEONES_WORDS.containsMatchIn(Text.fold(raw).trim())) return null
        Moments.started(raw)?.let { return turn(it, Normalizer.normalize(it).tokens, lang) }
        if (Moments.tyreLight(raw)) return state(Parse("status.tpms.get", lang = lang), raw, tokens).let { t -> t.copy(en = "It comes on when a tyre is low. ${t.en}", hi = "यह तब जलती है जब किसी टायर में हवा कम हो। ${t.hi}") }
        Moments.simply(raw)?.let { c -> nlu.parse(c).let { p -> if (!p.isUnknown && !p.confirm && isCarIntent(p.intent) && !p.intent.endsWith(".get")) return turn(c, Normalizer.normalize(c).tokens, lang) } }
        if (isQuestion(raw, tokens) || story(Text.fold(raw)) || AT_HOME.containsMatchIn(Text.fold(raw))) return null
        Moments.unitSetting(raw)?.let { x -> val hi = when (x) { "Wi-Fi" -> "वाई-फ़ाई"; "mobile data" -> "मोबाइल डेटा"; "the hotspot" -> "हॉटस्पॉट"; else -> "एयरप्लेन मोड" }
            return say("I can't switch $x from here. It's in this unit's own settings.", "$hi मैं यहाँ से चालू या बंद नहीं कर सकती। यह इस यूनिट की अपनी सेटिंग्स में है।", Kind.UNSUPPORTED, intent = "app.settings") }
        (Moments.plainer(raw) ?: if (pending == null) Moments.plainer(asSaid) else null)?.let { p -> return execute(p.copy(lang = lang, text = raw), raw, tokens) }
        // "Bring the window down a little": the driver's own; only "a window" is a question.
        if (Regex("window|khidki|sheesh|खिडक|शीश", RegexOption.IGNORE_CASE).containsMatchIn(Text.fold(raw)) && nlu.parse(raw).needsZone) nlu.literal(raw).takeIf { it.intent.startsWith("window.") && it.source == "grammar" && !it.needsZone }?.let { return execute(it, raw, tokens) }
        // "Meri road trip chalao": a playlist, when it is nothing in the car.
        Moments.myList(raw)?.takeIf { nlu.literal(raw).let { p -> p.isUnknown || p.source == "retrieval" } }?.let { l -> return execute(Parse("media.content.playlist", slots = mapOf("query" to l, "playlist" to l), lang = lang, text = raw), raw, tokens) }
        // "In ten seconds", "when it rains": not now.
        if (DELAY.containsMatchIn(" ${Text.fold(raw)} ") || Moments.split(raw) != null) return null
        Moments.shuru(raw)?.let { return turn(it, Normalizer.normalize(it).tokens, lang) }
        if (manyColours(raw)) { val was = s.mood
            return done(car.setMoodColours(was.rgb, was.doors, flow = true), "The mood light flows through all the colours now.", "मूड लाइट अब सारे रंगों में बदलती रहेगी।", "cabin", "cabin.color.ambient.set", undoFn = { if (was.on) car.setMoodColours(was.rgb, was.doors, was.flow) else car.setMoodLight(false) }) }
        if (Moments.wipeOnce(raw)) return execute(Parse("wiper.front.single", text = raw), raw, tokens)
        if (Moments.simulation(raw)) return notHere("Simulation tests are run from the presenter panel.", "सिमुलेशन टेस्ट प्रेज़ेंटर पैनल से चलते हैं।", "sim.start")
        if (Moments.darkInside(raw)) return execute(Parse("cabin.light.roof.on", text = raw), raw, tokens)
        Moments.cabinLight(raw)?.let { on -> return execute(Parse(if (on) "cabin.light.roof.on" else "cabin.light.roof.off", text = raw), raw, tokens) }
        // The words as they were said: plain wording makes "close everything" of the windows only.
        if (Moments.closeEverything(raw) || Moments.closeEverything(asSaid)) return closeEverything()
        return null
    }

    /** Whatever is open: windows, sunroof, doors, boots. */
    private fun closeEverything(): Reply {
        val b = s.body; val open = buildList {
            if (WindowPos.entries.any { s.windows.of(it) > 0f }) add(Parse("window.close", zone = "all"))
            if (b.sunroofOpen) add(Parse("body.sunroof.close"))
            if (b.doorsOpen) add(Parse("body.door.close", zone = "all"))
            if (b.trunkOpen) add(Parse("body.trunk.close"))
            if (b.frunkOpen) add(Parse("body.frunk.close"))
        }
        if (open.isEmpty()) return say("Everything is already closed.", "सब कुछ पहले से बंद है।", intent = "window.close", screen = "cabin")
        return if (open.size == 1) execute(open[0], "", emptyList()) else compound(Parse("compound", parts = open))
    }

    private val CONDITION = Regex("^(?:please )?(?:if|when(?! (?:should|do|does|did|can|could|is|are|was|were|will|would|to|must)\\b)|whenever|as soon as) (.+?)(?:, (?:then )?| then | (?=(?:please |automatically )?(?:close|open|turn|switch|start|stop|lock|unlock|shut|put|set|roll|fold|pause|mute)\\b))(.+)$|^(?:agar|jab|jaise hi) (.+?)(?:, (?:to |tab )?| (?:to|tab) )(.+)$|^(?:अगर|जब|जैसे ही) (.+?)(?:, (?:तो |तब )?| (?:तो|तब) )(.+)$", RegexOption.IGNORE_CASE)

    /** "Turn off the AC in five minutes", "दस मिनट बाद खिड़की बंद कर देना": the command is kept and run then. */
    private fun later(raw: String): Reply? {
        val f = " " + Text.fold(raw) + " "
        if (Regex("\\b(?:remind|reminder|yaad|alarm|wake|navigate|reach|eta|charge|charging|ready|leave)\\b|याद|रिमाइंडर|अलार्म|चार्ज").containsMatchIn(f) || isQuestion(raw, emptyList())) return null
        // "Har 5 second mein wiper chalao" is how often, "gaana 1 minute par le jao" is where in the song: neither is a delay.
        if (Regex("\\b(?:every|har|each)\\b|हर ").containsMatchIn(f) || Rules.seek(raw) != null) return null
        if (story(f.trim()) || Regex("\\b(?:since|last|past|ago|pichhl[aei]|pichl[aei]|pehle|for the)\\b|पिछले|पहले").containsMatchIn(f)) return null
        val m = DELAY.find(f) ?: return null
        val command = f.removeRange(m.range).replace(Regex("\\s+"), " ").trim().ifBlank { return null }
        val p = commandOf(command)
        if (p.isUnknown || p.confirm || p.intent.endsWith(".get") || (if (p.isCompound) p.parts else listOf(p)).any { !isCarIntent(it.intent) && !it.intent.startsWith("media.") }) return null
        val amount = m.groupValues[1].let { w -> w.toDoubleOrNull() ?: Normalizer.normalize("$w minute").quantities.firstOrNull()?.value ?: DELAY_WORDS[w] } ?: return null
        val unit = m.groupValues[2]; val seconds = amount * when { unit.startsWith("sec") || unit.startsWith("सेकंड") || unit.startsWith("सेकेंड") -> 1.0; unit.startsWith("h") || unit.startsWith("gh") || unit.startsWith("घ") -> 3600.0; else -> 60.0 }
        if (seconds < 5 || seconds > 4 * 3600) return null
        // Nothing opens by itself while nobody expects it.
        if ((if (p.isCompound) p.parts else listOf(p)).any { OPENS.containsMatchIn(it.intent) })
            return say("I only open or unlock things when you ask in the moment. Tell me then and I'll do it.", "खोलने या अनलॉक करने का काम मैं उसी समय कहने पर करती हूँ। तब बताइए।", Kind.REFUSED, intent = "routine.timer")
        val sure = !unsureHearing || !loneHearing && Moments.saysToDo(command) && sense(raw) >= 0.8
        if (sure && !env.later((seconds * 1000).toLong(), command)) return null
        if (sure) undo = { if (env.cancelLater()) Outcome.Done else Outcome.Refused("it has already been done") }
        if (sure) { undoLabel = "Timer" to "टाइमर"; undoScreen = null; undoTurn = turnNo }
        val whenEn = if (seconds < 90) "${seconds.roundToInt()} seconds" else if (seconds < 5400) "${(seconds / 60).roundToInt()} minutes" else "${(seconds / 3600).fmt1()} hours"
        val whenHi = if (seconds < 90) "${seconds.roundToInt()} सेकंड" else if (seconds < 5400) "${(seconds / 60).roundToInt()} मिनट" else "${(seconds / 3600).fmt1()} घंटे"
        // Heard badly, and nobody would be watching when it happens: ask.
        if (!sure) { pending = Pending.Suggest(Parse("routine.timer", slots = mapOf("command" to command, "seconds" to "$seconds")), ttl())
            return say("Shall I ${choiceName(if (p.isCompound) p.parts.first() else p, Lang.EN)} in $whenEn?", "क्या मैं $whenHi बाद यह करूँ: ${choiceName(if (p.isCompound) p.parts.first() else p, Lang.HI)}?", Kind.ASK, intent = "routine.timer", expect = true) }
        return say("Okay, in $whenEn I'll ${choiceName(if (p.isCompound) p.parts.first() else p, Lang.EN)}.", "ठीक है, $whenHi बाद: ${choiceName(if (p.isCompound) p.parts.first() else p, Lang.HI)}।", intent = "routine.timer", screen = "stay")
    }
    private fun Double.fmt1() = if (this % 1.0 == 0.0) toInt().toString() else "%.1f".format(Locale.ENGLISH, this)

    /** Steam, smoke or a burning smell from the car: what to do, before anything else is read into the sentence. */
    private fun overheating(raw: String): Reply? {
        if (Regex("\\b(?:traffic|truck|outside|bahar|cigarette|factory|crackers|recirc\\w*|smell of food|fog|window|khidki|sheesha|steam (?:engine|train|iron|bath|locomotive)|smoke (?:and|&) mirrors|smoking|smoker|glass|kaa?nch|wind ?screen|wind ?shield)\\b|शीश|काँच|कांच|कॉफ़ी|चाय|खाना|बाहर|ट्रैफिक|सर्कुलेशन|फॉग|शीशा|खिड़की", RegexOption.IGNORE_CASE).containsMatchIn(raw)) return null
        if (Regex("steam|smoke|dhuan|dhuaan|धुआँ|धुआं|भाप|burning smell|smell(?:s|ing)? (?:of |like )?(?:something )?burn|jalne ki|jal(?:ne|a hua) .{0,8}(?:smell|badbu|boo)|जलने की|जलने जैसी", RegexOption.IGNORE_CASE).containsMatchIn(raw))
            return say("Pull over somewhere safe, switch the car off and keep the bonnet closed until it cools down. If you see flames, get everyone out and call 112. I can call roadside assistance if you need it.",
                "किसी सुरक्षित जगह रुकिए, गाड़ी बंद कीजिए और ठंडा होने तक बोनट मत खोलिए। आग दिखे तो सबको बाहर निकालिए और 112 पर कॉल कीजिए।", Kind.ANSWER, intent = "safety.overheat")
        return null
    }

    private fun manualReply(raw: String, tokens: List<String>): Reply? {
        val q = manualQuery(raw, tokens)
        val a = env.manual.answer(q) ?: return null
        return manualFrom(a, q)
    }

    /** The question in manual words: the original text plus the engine's canonical English tokens (helps Hindi). */
    private fun manualQuery(raw: String, tokens: List<String>): String {
        val all = Loanwords.toLatin(Text.fold(Normalizer.stripWake(raw))).first.split(' ').filter { it.isNotBlank() }
        val latin = all.filter { w -> w.all { it.code < 128 } }
        val english = tokens.filter { t -> t.all { it.code < 128 } && !t.startsWith("#") }
        // Devanagari words stay: question words like "कौन" and "कब" tell the manual what kind of answer is wanted.
        val q = (if (latin.size >= english.size || latin.size >= 2) all else english + all.filter { w -> w.any { it.code >= 128 } })
        // In a car with an engine, plain "oil" means engine oil unless the gearbox is named.
        val engineOil = env.powertrain != "EV" && "oil" in q && q.none { it in setOf("engine", "gear", "gearbox", "transmission", "coupling", "dct", "reduction", "brake") }
        return (if (engineOil) q + "engine" else q).joinToString(" ")
    }

    /**
     * "What does the manual say?" or "tell me about the tyres": too broad to answer, so Gem asks what the driver wants to
     * know (offering the section's own sub-topics) instead of reading a section aloud. Live readings come first when the
     * topic has one ("battery": the charge level, then the offer).
     */
    private fun manualTalk(raw: String): Reply? {
        val f = Text.fold(raw).trim().trimEnd('?', '.', '!')
        if (MANUAL_VAGUE.matches(f)) {
            pending = Pending.ManualAsk(null, ttl())
            return say("Sure. What would you like to know from the manual? For example the tyre pressure, charging times or the service schedule.",
                "ज़रूर। मैनुअल से क्या जानना है? जैसे टायर प्रेशर, चार्जिंग टाइम या सर्विस शेड्यूल।", Kind.ASK, Tier.MANUAL, "manual.ask", "manual:", expect = true)
        }
        val m = ABOUT.matchEntire(f) ?: return null
        // "Tell me about charging power", "about the fuel level": one thing the car can say, not a chapter.
        ABOUT.matchEntire(f)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }?.trim()?.takeIf { ' ' in it }?.let { what -> nlu.parse("show $what").let { p -> if (p.intent.endsWith(".get") && !p.confirm && p.confidence >= 0.6 && p.source != "retrieval") return execute(p, "show $what", Normalizer.normalize("show $what").tokens) } }
        if (READING.containsMatchIn(f) && nlu.parse(raw).let { it.intent.endsWith(".get") && !it.confirm && it.confidence >= 0.5 }) return null
        val what = m.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.trim()?.replace(Regex("^(?:the|my|car's|car|gaadi ke|gaadi ki)\\s+"), "") ?: return null
        val hv = if (env.powertrain == "EV" && Regex("^(?:the )?(?:battery|batteries|बैटरी)$").matches(what)) env.manual.topics.firstOrNull { it.title.startsWith("High-voltage") } else null
        val topic = hv ?: env.manual.search(what).firstOrNull { !it.title.startsWith("Voice") } ?: env.manual.related(what, 1).firstOrNull() ?: return null
        val subs = topic.body.lines().filter { it.startsWith("## ") }.map { it.removePrefix("## ").substringBefore(" (").lowercase() }
            .ifEmpty { topic.body.lines().filter { " | " in it }.map { it.substringBefore(" | ").lowercase() } }.take(3)
        val live = when {
            Regex("\\b(tyres?|tires?|tyre|wheels?)\\b").containsMatchIn(what) -> s.tyres.let { t -> "Your tyres are at ${listOf(t.fl, t.fr, t.rl, t.rr).let { l -> "%.1f to %.1f bar".format(Locale.US, l.min(), l.max()) }}. " }
            Regex("\\b(battery|range|charge)\\b").containsMatchIn(what) && env.powertrain == "EV" -> "Battery is at ${s.energy.batteryPct.roundToInt()}%, about ${s.energy.rangeKm} km. "
            else -> ""
        }
        pending = Pending.ManualAsk(topic.title, ttl())
        lastManualTopic = topic.title
        val options = if (subs.size >= 2) subs.dropLast(1).joinToString(", ") + " or " + subs.last() else subs.firstOrNull() ?: "anything specific"
        return say("${live}The manual's ${topic.title} section covers $options. What would you like to know?",
            "मैनुअल में ${topic.title} वाला हिस्सा है: $options। आप क्या जानना चाहते हैं?", Kind.ASK, Tier.MANUAL, "manual.ask", "manual:${topic.title}", expect = true)
    }

    /** A long answer split into spoken steps of a sentence or two (about 160 characters each). */
    private fun steps(text: String): List<String> {
        if (text.length <= 220) return listOf(text)
        val out = mutableListOf<String>()
        for (sn in text.split(Regex("(?<=[.!?])\\s+(?=[A-Z0-9])"))) {
            if (out.isNotEmpty() && out.last().length + sn.length < 160) out[out.size - 1] = out.last() + " " + sn else out += sn
        }
        return out
    }

    private fun manualFrom(a: ManualAnswer, q: String): Reply {
        lastManualWords = ManualIndex.words(q).map { it.first() }.filter { it !in ManualIndex.STOP }
        lastManualTopic = a.topic.title
        lastAction = null
        // A long answer comes a step at a time: the first part now, the rest when the driver asks for it.
        val parts = steps(a.spoken)
        if (parts.size > 1) {
            val stepwise = a.lines.none { " | " in it }
            pending = Pending.More(a.topic.title, parts.drop(1), ttl(), stepwise)
            val first = parts.first()
            return Reply(first + if (stepwise) " Want the next step?" else " Want to hear the rest?", "मैनुअल में अंग्रेज़ी में लिखा है: $first आगे बताऊँ?", kind = Kind.ANSWER, tier = Tier.MANUAL, intent = "manual.answer",
                screen = "manual:${a.topic.title}", aiContext = a.topic.title + "\n" + a.topic.body, expectReply = true)
        }
        val spoken = a.spoken
        return Reply(spoken, "मैनुअल में अंग्रेज़ी में लिखा है: $spoken", kind = Kind.ANSWER, tier = Tier.MANUAL, intent = "manual.answer",
            screen = "manual:${a.topic.title}", aiContext = a.topic.title + "\n" + a.topic.body)
    }

    /** Facts an AI model needs to answer like the car's own assistant. */
    fun aiContext(question: String): String = buildString {
        val c = s
        appendLine("Vehicle: ${env.vehicleCode} (${powertrainName()}).")
        appendLine("Live state: gear ${c.gear}, speed ${c.speedKmh} km/h, ${if (c.body.locked) "locked" else "unlocked"}, ${if (env.powertrain == "EV") "battery" else "fuel"} ${c.energy.batteryPct.roundToInt()}% (${c.energy.rangeKm} km), " +
            "cabin ${c.cabinTemp.roundToInt()} °C, outside ${c.outsideTemp.roundToInt()} °C, climate ${if (c.climate.on) "on at ${c.climate.driverTemp.fmt()} °C fan ${c.climate.fan}" else "off"}, " +
            "tyres ${c.tyres.fl}/${c.tyres.fr}/${c.tyres.rl}/${c.tyres.rr} bar, warnings: ${c.warnings.ifEmpty { listOf("none") }.joinToString()}.")
        val q = manualQuery(question, Normalizer.normalize(question).tokens)
        val hits = env.manual.search(ManualIndex.words(q).map { it.first() }.filter { it !in ManualIndex.STOP }.joinToString(" ")).take(2)
            .ifEmpty { env.manual.related(q) }
        val topics = hits.ifEmpty { env.manual.topics.filter { it.title == "Key specifications" } }
        topics.forEach { appendLine("Manual — ${it.title}:\n${it.body.take(1400)}") }
    }

    /** System prompt for an AI model answering as Gem. Keep answers short and spoken. */
    fun aiPrompt(lang: Lang): String =
        "You are Gem, the warm, knowledgeable in-car AI assistant of a ${env.vehicleCode}. " +
            (if (lang == Lang.HI) "Reply in Hindi written in Devanagari script (English car words are fine), " else "Reply in English, ") +
            "in at most three short spoken sentences: no lists, no markdown, no emojis. " +
            "For this vehicle's own numbers, specifications and procedures, use only the facts given; if one is asked for and is not " +
            "in the facts, say you don't have that detail. For everything else (how cars, batteries, charging and driving work, advice, " +
            "trip ideas, general knowledge, small talk) answer from your own knowledge like a helpful expert friend, and tie it to the " +
            "facts when they help. Never name a real car brand or model. " +
            "You cannot change the car yourself. If the user clearly wants something in the cabin changed now (for example they feel cold, " +
            "or want it quieter), you may end with up to two lines of the form 'ACTION: <short English car command>', such as " +
            "'ACTION: turn on driver seat heating' or 'ACTION: set temperature to 23'. Only climate, seats, fan, windows, lights or media. " +
            "Do not say the action is done; the car confirms it."

    /**
     * Turns an AI model's answer into Gem's reply. Any 'ACTION:' lines go through the command engine exactly like a spoken
     * command, so the model can only suggest what the rules allow, and the car's own confirmation (or refusal) is spoken.
     */
    fun aiReply(answer: String, asked: Reply, tier: Tier): Reply {
        val lines = answer.lines()
        val cmds = lines.mapNotNull { l -> Regex("^\\s*ACTION\\s*:\\s*(.+)$", RegexOption.IGNORE_CASE).find(l)?.groupValues?.get(1)?.trim() }.take(2)
        val talk = lines.filterNot { Regex("^\\s*ACTION\\s*:", RegexOption.IGNORE_CASE).containsMatchIn(it) }.joinToString(" ").replace(Regex("\\s+"), " ").trim()
        val done = cmds.mapNotNull { aiAction(it) }
        val said = (listOf(talk) + done.map { if (asked.lang == Lang.HI) it.hi else it.en }).filter { it.isNotBlank() }.joinToString(" ")
        val acted = done.firstOrNull { it.kind == Kind.ACTION }
        val out = asked.copy(en = said.ifBlank { asked.en }, hi = said.ifBlank { asked.hi }, kind = if (acted != null) Kind.ACTION else Kind.ANSWER,
            tier = tier, needsAi = false, screen = acted?.screen ?: asked.screen, intent = acted?.intent ?: "ai.answer")
        lastReply = out
        if (history.isNotEmpty()) { val (u, _) = history.removeLast(); history.addLast(u to out.en) }
        return out
    }

    /** One command suggested by an AI model: only comfort controls, only when the engine understands it with confidence. */
    private fun aiAction(cmd: String): Reply? {
        val p = runCatching { nlu.parse(cmd) }.getOrNull() ?: return null
        val i = p.intent
        if (p.isUnknown || p.confidence < (if (p.confirm) 0.7 else 0.55)) return null
        if (AI_DENY.any { it in i } || i.endsWith(".get") || i.startsWith("status.")) return null
        val zoned = if (p.needsZone) p.copy(zone = "driver", needsZone = false) else p
        val r = execute(zoned, cmd, Normalizer.normalize(cmd).tokens)
        pending = null
        return r.takeIf { it.kind == Kind.ACTION || it.kind == Kind.REFUSED }?.copy(expectReply = false)
    }

    // ================================================================== tools for the AI agent
    /**
     * Car commands an AI model may run, for this car's powertrain: intent → zones it takes → how people say it.
     * Media, navigation, phone and assistant intents have their own tools.
     */
    val carIntents: List<Triple<String, List<String>, String>> get() = env.powertrain.let { now -> intentsOf?.takeIf { it.first == now }?.second ?: intentsFor().also { intentsOf = now to it } }
    /** Kept for the car it was made for: the app can change from petrol to electric while it runs. */
    @Volatile private var intentsOf: Pair<String, List<Triple<String, List<String>, String>>>? = null
    private fun intentsFor(): List<Triple<String, List<String>, String>> {
        val pt = when (env.powertrain) { "EV" -> "BEV"; "HEV" -> "HEV"; else -> "Petrol" }
        val skip = listOf("assistant.", "dialog.", "ui.", "media.", "ivi.", "app.", "sim.", "note.", "comfort.")
        return nlu.entries.filter { e -> skip.none { e.intent.startsWith(it) } && e.type != "Simulation only" && e.type != "Dialogue" && (pt in e.pt || "ALL" in e.pt) }
            .groupBy { it.intent }.map { (i, es) ->
                Triple(i, es.mapNotNull { it.zone }.distinct(), (es.firstOrNull { it.zone == null } ?: es.first()).ex["en"]?.firstOrNull().orEmpty())
            }.sortedBy { it.first }
    }
    private val carIntentSet get() = carIntents.map { it.first }.toSet()

    /** The figures a driver asks for most, for an AI model that would otherwise guess them. */
    fun figures(): String = s.let { c -> "${if (env.powertrain == "EV") "Battery" else "Fuel"} ${c.energy.batteryPct.toInt()}%, range ${c.energy.rangeKm} km. ${if (c.body.locked) "Locked" else "Unlocked"}. Cabin set to ${c.climate.driverTemp.fmt()}°C, outside ${c.outsideTemp.fmt()}°C." }

    private val frontBoot get() = if (env.rightHandDrive) "front boot" else "front trunk"

    /** What this car was ordered without, in words. */
    val notFitted: List<String> get() = OPTIONS.filter { env.without(it.second) }.map { it.third.first }.distinct()

    /**
     * Charging, range and energy requests in plain words ("charge at 11 pm", "ready by 7 am", "will the battery last until
     * Pune"): the same rules as for a spoken sentence, for an AI model that has no single command for them.
     */
    fun energyTalk(request: String): Reply {
        val tokens = Normalizer.normalize(request).tokens
        electricTalk(request, tokens)?.let { r -> if (r.kind == Kind.ASK) pending = null; return r }
        val p = nlu.parse(request)
        if (p.isUnknown || !p.intent.startsWith("ev.")) return say("That isn't something about charging or energy I know. Say it in plain words, with the time, percent or ampere.", "", Kind.UNKNOWN, intent = "ev.unknown")
        return runParse(p)
    }

    /** Runs one car command chosen by an AI model. Unknown intents and missing zones come back as text it can act on. */
    fun runIntent(intent: String, zone: String?, value: Double?, unit: String?, color: String?): Reply {
        if (intent !in carIntentSet) return say("Unknown intent '$intent'. Use one from the list, or another tool.", "", Kind.UNKNOWN, intent = intent)
        val hex = color?.let { c -> if (c.startsWith("#")) c.uppercase() else com.gemai.gemvoice.nlu.Lexicon.COLORS[Text.fold(c.lowercase().trim())] }
        val z = zone?.lowercase()?.trim()?.replace(' ', '_')?.takeIf { it.isNotEmpty() && it != "none" && it != "null" }
        val example = nlu.describe(Parse(intent, zone = z), Lang.EN)
        val zones = nlu.zonesByIntent[intent].orEmpty()
        val needs = z == null && zones.isNotEmpty() && carIntents.firstOrNull { it.first == intent }?.second?.isNotEmpty() == true &&
            (intent.startsWith("window.") || intent.startsWith("seat.") || intent.startsWith("body.door"))
        val p = Parse(intent, zone = z, needsZone = needs, quantities = value?.let { listOf(com.gemai.gemvoice.nlu.Quantity(it, unit)) } ?: emptyList(),
            color = hex, text = example, source = "ai")
        val r = execute(p, example, Normalizer.normalize(example).tokens)
        if (r.kind == Kind.ASK) pending = null // the model asks the driver itself
        if ((r.kind == Kind.ACTION || r.kind == Kind.REFUSED) && isCarIntent(intent)) lastAction = p
        return r
    }

    /** "The passenger one" said, "all" sent by the model: the driver's words count. */
    fun meantZone(said: String, intent: String, sent: String?): String? {
        if (sent != null && sent.lowercase() !in setOf("all", "none", "null", "") || !(intent.startsWith("window.") || intent.startsWith("seat.") || intent.startsWith("body.door"))) return sent
        val n = Normalizer.normalize(Normalizer.stripWake(said)); val f = " " + Text.fold(said) + " "
        if (ALL_WORDS.any { " $it " in f }) return sent
        return nlu.mentionOf(n.tokens)?.let { nlu.resolveZone(intent, it) }?.takeIf { it != "all" } ?: sent
    }

    /** Runs a media, navigation, phone, message or app request built by the agent's tools. */
    fun runParse(p: Parse): Reply {
        val raw = p.text.ifBlank { p.slots.values.joinToString(" ") }
        val r = if (p.intent == "assistant.sos") sos() else execute(p.copy(source = "ai"), raw, Normalizer.normalize(raw).tokens)
        if (r.kind == Kind.ASK) pending = null
        return r
    }

    /** A reminder or wake-up alarm at an exact time chosen by the agent. */
    fun remindAt(text: String, at: LocalDateTime?, alarm: Boolean): Reply {
        val t = at ?: env.now().plusHours(1)
        return if (alarm) { if (env.setAlarm(t)) say("Alarm set ${spokenTime(t)}.", "अलार्म ${Aloud.timeHi(t, env.now())} के लिए लगा दिया।", intent = "note.alarm", screen = "stay") else say("I couldn't set the alarm.", "अलार्म नहीं लग पाया।", Kind.REFUSED, intent = "note.alarm") }
        else if (env.addReminder(text, t)) say("Reminder set ${spokenTime(t)}: \"$text\".", "रिमाइंडर लगा दिया, ${Aloud.timeHi(t, env.now())}: \"$text\"।", intent = "note.reminder", screen = "notes")
        else say("Reminders aren't available right now.", "रिमाइंडर अभी उपलब्ध नहीं हैं।", Kind.REFUSED, intent = "note.reminder")
    }
    fun addNote(text: String): Reply = if (env.addNote(text)) say("Noted: \"$text\".", "नोट कर लिया: \"$text\"।", intent = "note.add", screen = "notes")
        else say("Notes aren't available right now.", "नोट्स अभी उपलब्ध नहीं हैं।", Kind.REFUSED, intent = "note.add")
    fun agendaReply(): Reply = agenda()

    /** Everything about the car right now, for an AI model. */
    fun statusReport(): String = buildString {
        val c = s
        appendLine("Vehicle ${env.vehicleCode}, ${powertrainName()}. Parked: ${c.parked}. Gear ${c.gear}, ${c.speedKmh} km/h.")
        appendLine(c.toString().replace(Regex("lockEvents=\\d+, ?"), "").replace("CarState(", "").take(2600))
        env.nowPlaying()?.let { appendLine("Now playing: $it. Media volume ${env.volume()}.") }
        env.eta()?.let { appendLine("Navigating to $it.") }
        appendLine("Warnings: ${c.warnings.ifEmpty { listOf("none") }.joinToString()}.")
        (if (env.powertrain == "EV") FEATURES + FEATURES_EV else FEATURES).partition { env.has(it) }.let { (has, lacks) -> appendLine("Features this car has: ${has.joinToString()}. Missing: ${lacks.joinToString()}.") }
    }

    /**
     * Manual passages for [question]: the exact lines that answer it, and the sections (with their sub-topics) it could be
     * about, never whole chapters. An AI model answers from these; a vague question shows up as several sections.
     */
    /** The manual section the last [manualPassages] answered from, to show on screen. */
    var lastManualTitle: String? = null; private set
    fun manualPassages(question: String): String = buildString {
        lastManualTitle = null
        val q = manualQuery(question, Normalizer.normalize(question).tokens)
        if (MANUAL_VAGUE.matches(Text.fold(question).trim().trimEnd('?', '.', '!'))) {
            append("VAGUE REQUEST: don't read anything yet. Ask what they want to know, for example tyre pressure, charging times, the service schedule or a warning light. Sections: " +
                env.manual.topics.filter { !it.title.startsWith("Voice") && !it.title.startsWith("About this") }.joinToString("; ") { it.title } + ".")
            return@buildString
        }
        val a = env.manual.answer(q)?.takeIf { !it.topic.title.startsWith("Voice") && !it.topic.title.startsWith("About this") }
        val wl = ManualIndex.words(q).map { it.first() }.filter { it !in ManualIndex.STOP && it.length > 2 }
        if (a != null) {
            val parts = steps(a.spoken)
            if (parts.size > 1) appendLine("Best match, section \"${a.topic.title}\", ${parts.size} parts. Say ONLY part 1 now, then ask if they want the next: " +
                parts.mapIndexed { k, t -> "[part ${k + 1}] $t" }.joinToString(" "))
            else appendLine("Best match, section \"${a.topic.title}\": ${a.spoken}")
            // the other lines of that section that mention the question's words, with their sub-heading
            var head = ""
            val more = a.topic.body.lines().mapNotNull { l -> if (l.startsWith("## ")) { head = l.removePrefix("## "); null }
                else if (l.isNotBlank() && l !in a.lines && wl.any { w -> l.lowercase().contains(w) || head.lowercase().contains(w) }) (if (head.isNotEmpty()) "($head) " else "") + l.removePrefix("- ").replace(" | ", ": ") else null }.take(6)
            if (more.isNotEmpty()) appendLine("Also in that section: " + more.joinToString(" / "))
            lastManualTopic = a.topic.title; lastManualTitle = a.topic.title
        }
        if (a == null) env.manual.lines(q).takeIf { it.isNotEmpty() }?.let { ls -> appendLine("Lines that mention it: " + ls.joinToString(" / ") { (t, l) -> "($t) $l" }); lastManualTitle = ls.first().first }
        val words = wl.joinToString(" ")
        val topics = (env.manual.search(words).take(3) + env.manual.related(q, 3)).distinctBy { it.title }
            .filter { it.title != a?.topic?.title && !it.title.startsWith("Voice") && !it.title.startsWith("About this") }.take(3)
        for (t in topics) {
            val subs = t.body.lines().filter { it.startsWith("## ") }.map { it.removePrefix("## ") }
            val lead = t.body.lines().firstOrNull { it.isNotBlank() && !it.startsWith("## ") }.orEmpty().take(220)
            appendLine("Section \"${t.title}\"" + (if (subs.isNotEmpty()) " covers: ${subs.joinToString("; ")}." else ".") + " Starts: $lead")
        }
        if (isEmpty()) append("Nothing in the ${env.vehicleCode} manual matches. Sections: " + env.manual.topics.joinToString("; ") { it.title } + ".")
    }

    /** One manual section's lines about [sub] (or its first lines), for "tell me more". */
    fun manualSection(title: String, sub: String?): String {
        val t = env.manual.topics.firstOrNull { it.title.equals(title, true) } ?: env.manual.search(title).firstOrNull() ?: return "No section called $title."
        val lines = t.body.lines().filter { it.isNotBlank() }
        val start = sub?.let { s0 -> lines.indexOfFirst { it.startsWith("## ") && it.contains(s0, true) } } ?: -1
        val pick = if (start >= 0) lines.drop(start + 1).takeWhile { !it.startsWith("## ") } else lines.take(6)
        return "Section \"${t.title}\"" + (sub?.let { " / $it" } ?: "") + ": " + pick.take(8).joinToString(" ").take(900)
    }

    /**
     * Hybrid mode's split: true when Gem's own engine is sure of this one (a clear command, a reading of the car's state,
     * an emergency, or the answer to a question Gem itself just asked), so it runs at once without a network round trip.
     */
    fun localFirst(text: String): Boolean = runCatching {
        val spoken = Normalizer.stripWake(text)
        if (pending == null && inBetween(spoken)) return false
        val f = Text.fold(spoken)
        if (pending != null || isSos(spoken) || Care.need(f) != null || TEST_TALK.containsMatchIn(f)) return true
        val raw = Normalizer.stripLead(NegScope.strip(spoken), true)
        val n = Normalizer.normalize(raw)
        val p = nlu.parse(raw)
        if (p.intent.startsWith("assistant.") && p.source != "retrieval" || p.intent.startsWith("dialog.") && p.source != "retrieval") return true
        if (p.isCompound) return p.parts.all { it.confidence >= 0.6 && it.source != "retrieval" }
        val question = isQuestion(raw, n.tokens)
        if (question) return p.intent.endsWith(".get") && p.confidence >= 0.8 && p.source != "retrieval" || p.intent == "ivi.eta" || p.intent == "ivi.recent_calls" || p.intent == "media.now_playing"
        !p.isUnknown && !p.confirm && p.confidence >= (if (p.source == "retrieval") 0.8 else 0.6) && !open(raw)
    }.getOrDefault(false)

    /** All the colours, wandering: said of the mood light, or right after it was changed ("make it multicolour"). */
    private fun manyColours(raw: String) = env.has("mood_zones") && Moments.manyColours(raw, lastDone?.intent?.let { it.startsWith("cabin.color.") || it.startsWith("cabin.light.ambient") } == true)

    /** Delays, moments to wait for and the unit's own radios: the model has no tool for these and would promise what nobody keeps. */
    fun knowsBest(text: String): Boolean = runCatching {
        if (isSeveral(text)) return true
        if (Normalizer.stripWake(Normalizer.stripFillers(text)).let { Exact.read(it, env.rightHandDrive) != null || Said.plain(it) != null }) return true
        val raw = Normalizer.stripLead(Normalizer.stripWake(text), true); val f = Text.fold(raw)
        if (lastDone?.intent?.let { it.startsWith("comfort.") || it.startsWith("hvac.relative.") } == true && littleMore(text)) return true
        if (SOMEONES_WORDS.containsMatchIn(f.trim())) return false
        if (conditionalWish(raw) || Moments.simply(raw) != null) return true
        if (isQuestion(raw, emptyList())) return false
        if (manyColours(raw)) return true
        Moments.unitSetting(raw) != null || Moments.darkInside(raw) || Moments.closeEverything(raw) || Moments.cabinLight(raw) != null || Moments.started(raw) != null || nlu.parse(raw).intent.let { it == "ice.engine_stop" || it == "ice.engine_start" } ||
            DELAY.containsMatchIn(" $f ") && nlu.parse(DELAY.replace(" $f ", " ").trim()).let { p -> !p.isUnknown && !p.isCompound && isCarIntent(p.intent) }
    }.getOrDefault(false)
    private fun conditionalWish(raw: String): Boolean {
        val command = Moments.split(raw)?.command ?: CONDITION.find(Text.fold(raw).trim().trimEnd('.', '!', '?'))?.groupValues?.drop(1)?.filter { it.isNotEmpty() }?.takeIf { it.size == 2 && !Moments.onlyManners(it[0]) }?.get(1) ?: return false
        return nlu.parse(command).let { p -> !p.isUnknown && !p.intent.endsWith(".get") && (p.isCompound || isCarIntent(p.intent)) }
    }

    /** Adds a turn the agent handled to the brain's memory, so "undo" and follow-ups see it. */
    fun remember(user: String, reply: Reply) { lastReply = reply; history.addLast(user to reply.en); while (history.size > 6) history.removeFirst() }

    // ================================================================== execution
    fun execute(p: Parse, raw: String, tokens: List<String>): Reply {
        // The yes to "shall I call for help?" lands here: nothing may stand between it and the call.
        if (p.intent == "ivi.sos") return sos()
        val i = p.intent
        if (p.needsZone && (i.startsWith("window.") || i.startsWith("body.door")) && ALL_WORDS.any { " $it " in " " + Text.fold(p.text.ifBlank { raw }) + " " } ||
            p.needsZone && Regex("\\b(windows|doors)\\b|खिडकियां|दरवाजे|\\bdarwaaz?ze\\b|\\bdarwaze\\b").containsMatchIn(Text.fold(p.text.ifBlank { raw })))
            return execute(p.copy(zone = "all", needsZone = false), raw, tokens)
        if (p.needsZone && (i == "body.door.open" && !s.parked || i == "body.door.close" && s.body.doorsOpen)) return doors(p.copy(zone = "all", needsZone = false), i == "body.door.open")
        if (p.needsZone && !HAND_ONLY.containsMatchIn(i)) {
            pending = Pending.Zone(p, ttl())
            return when {
                i.startsWith("window.") -> say("Which window? Driver, passenger, rear, or all of them?", "कौन सी खिड़की? ड्राइवर, पैसेंजर, पीछे वाली, या सभी?", Kind.ASK, expect = true, intent = i)
                i.startsWith("seat.") -> say("Which seat, driver or passenger?", "कौन सी सीट, ड्राइवर या पैसेंजर?", Kind.ASK, expect = true, intent = i)
                i.startsWith("body.door") -> say("Which door?", "कौन सा दरवाज़ा?", Kind.ASK, expect = true, intent = i)
                else -> say("Which one?", "कौन सा?", Kind.ASK, expect = true, intent = i)
            }
        }
        val r = when {
            i.startsWith("assistant.") -> assistant(p)
            i.startsWith("dialog.") -> dialog(p)
            i.startsWith("media.") -> media(p, raw)
            i.startsWith("ivi.") -> navigation(p, raw)
            i == "app.home" -> if (env.openApp("home")) say("Here's the home screen.", "यह रही होम स्क्रीन।", intent = i, screen = "stay") else say("You're on the home screen.", "आप होम स्क्रीन पर हैं।", Kind.ANSWER, intent = i)
            i == "app.settings" -> if (env.openApp("settings")) say("Opening settings.", "सेटिंग्स खोल रही हूँ।", intent = i, screen = "stay") else say("Settings aren't available on this screen.", "सेटिंग्स उपलब्ध नहीं हैं।", Kind.REFUSED, intent = i)
            i == "app.close" -> if (env.openApp("home")) say("Closed. Back on the home screen.", "बंद कर दिया। होम स्क्रीन पर हैं।", intent = i, screen = "stay") else say("There's no app open.", "कोई ऐप खुला नहीं है।", Kind.ANSWER, intent = i)
            i == "hvac.ac.get" -> state(p, raw, tokens)
            i == "app.open" -> openApp(p, raw)
            i.startsWith("note.") -> note(p, raw)
            i.startsWith("routine.") -> routine(p, raw, tokens)
            i.endsWith(".get") || i.startsWith("status.") -> state(p, raw, tokens)
            else -> {
                // Look at the car before and after: "closing the windows" is only true if they were open.
                doneByCar = false
                val before = still(s); val u = undo; val ul = undoLabel; val us = undoScreen; val ut = undoTurn
                vehicle(p).let { done ->
                    val same = if (doneByCar && done.kind == Kind.ACTION && still(s) == before) already(done.en) else null
                    if (same == null) done else { undo = u; undoLabel = ul; undoScreen = us; undoTurn = ut; done.copy(en = same, hi = alreadyHi(done.hi)) }
                }
            }
        }
        if ((r.kind == Kind.ACTION || r.kind == Kind.REFUSED) && r.tier == Tier.RULES && isCarIntent(i)) { lastAction = p; lastManualWords = emptyList(); lastSubject = null }
        // "A little more" was carried out as another command, which has been noted already.
        if (r.kind == Kind.ACTION && i != "routine.relative" && i != "routine.followup") lastDone = p
        if (r.kind == Kind.REFUSED && i != "body.lock.unlock" && s.body.locked && "unlock" in r.en.lowercase()) {
            pending = Pending.Suggest(p, ttl())
            car.state.value // the offer below runs the same action after unlocking
            unlockThen = p
            return r.copy(en = "The car is locked. Shall I unlock it and ${nlu.describe(p, Lang.EN).replaceFirstChar { it.lowercase() }}?",
                hi = "गाड़ी लॉक है। अनलॉक करके ${nlu.describe(p, Lang.HI)}?", kind = Kind.ASK, expectReply = true)
        }
        return r
    }

    private fun isCarIntent(i: String) = CAR_PREFIXES.any { i.startsWith(it) }
    /** Not moved by voice on any seat, so there is no point in asking which one. */
    private val HAND_ONLY = Regex("^seat\\.(?:raise|lower|height|tilt|lumbar|headrest|massage|fold|unfold)")
    /** What Gem understood but can't do: it says what, so the driver knows it was heard right. */
    private fun cant(p: Parse): Reply {
        val what = nlu.describe(p, Lang.EN).takeIf { it != p.intent } ?: return notHere("I can't do that from here yet.", "यह मैं अभी यहाँ से नहीं कर सकती।", p.intent)
        return notHere("I can't $what from here yet.", "यह मैं अभी यहाँ से नहीं कर सकती: ${nlu.describe(p, Lang.HI)}।", p.intent)
    }
    /** "Shall I …?", with yes doing [then]. */
    private fun offerInstead(then: Parse, en: String, hi: String, i: String): Reply { pending = Pending.Suggest(then, ttl()); return say(en, hi, Kind.ASK, intent = i, expect = true) }

    private fun done(o: Outcome, en: String, hi: String, screen: String?, intent: String, before: CarState? = null, undoFn: (() -> Outcome)? = null): Reply =
        when (o) {
            is Outcome.Done -> {
                doneByCar = true
                if (undoFn != null) { undo = undoFn; undoLabel = en to hi; undoScreen = screen; undoTurn = turnNo }
                say(en, hi, Kind.ACTION, intent = intent, screen = screen)
            }
            is Outcome.Refused -> say("I can't do that right now: ${o.reason.replace("front trunk", frontBoot).replace("the trunk", "the boot").replaceFirstChar { it.lowercase() }}.", reasonHi(o.reason), Kind.REFUSED, intent = intent, screen = screen)
        }

    private val LACKS_HI = mapOf("seat memory" to "सीट मेमोरी", "easy entry" to "ईज़ी एंट्री", "front trunk" to "आगे की डिक्की", "charge port" to "चार्ज पोर्ट", "sunroof" to "सनरूफ", "seat ventilation" to "सीट वेंटिलेशन", "ventilated seats" to "सीट वेंटिलेशन",
        "heated seats" to "सीट हीटिंग", "seat heating" to "सीट हीटिंग", "rear seat heating" to "पीछे की सीट हीटिंग", "heated rear seats" to "पीछे की सीट हीटिंग", "steering wheel heating" to "स्टीयरिंग हीटिंग", "heated steering wheel" to "स्टीयरिंग हीटिंग", "powered trunk" to "बटन से खुलने वाली डिक्की", "ambient lighting" to "मूड लाइट", "charge limit" to "चार्ज लिमिट")
    private val WHY_HI = mapOf("Unplug the charger first" to "अभी नहीं हो सकता: पहले चार्जर निकालिए।", "Washer fluid is empty" to "वॉशर फ्लूइड ख़त्म हो गया है।", "Open the charge port first" to "अभी नहीं हो सकता: पहले चार्ज पोर्ट खोलिए।",
        "Plug in the charger first" to "अभी नहीं हो सकता: पहले चार्जर लगाइए।", "Park to move the seat" to "सीट खिसकाने के लिए पहले गाड़ी पार्क कीजिए।", "Close the doors before driving" to "चलाने से पहले दरवाज़े बंद कीजिए।",
        "Close the trunk before driving" to "चलाने से पहले डिक्की बंद कीजिए।", "Unplug the charger before driving" to "चलाने से पहले चार्जर निकालिए।")

    /** Why the car said no, in Hindi. */
    private fun reasonHi(why: String): String {
        val x = why.substringAfter("Shift to Park to open the ", "")
        if (x.isNotEmpty()) return "पहले गियर P में डालिए, फिर ${mapOf("doors" to "दरवाज़े", "door" to "दरवाज़ा", "trunk" to "डिक्की", "front trunk" to "आगे की डिक्की", "charge port" to "चार्ज पोर्ट")[x] ?: "इसे"} खोल दूँगी।"
        if (" has no " in why) return "इस गाड़ी में ${LACKS_HI[why.substringAfter(" has no ").removePrefix("a ").removePrefix("an ")] ?: "यह"} नहीं है।"
        Regex("Battery is already at the (\\d+)% limit").find(why)?.let { return "बैटरी पहले से ${it.groupValues[1]}% की सीमा तक चार्ज है।" }
        Regex("Memory (\\d+) is empty").find(why)?.let { return "मेमोरी ${it.groupValues[1]} खाली है।" }
        return WHY_HI.entries.firstOrNull { (k, _) -> why.startsWith(k) }?.value ?: "अभी यह नहीं हो सकता।"
    }
    /** "It already is", in Hindi, from what would have been said: "डिक्की बंद कर रही हूँ।" gives "डिक्की पहले से बंद है।" */
    private fun alreadyHi(done: String): String {
        // "वॉक-अवे लॉक चालू: आपके जाने पर …": only the first part names the thing.
        val first = done.substringBefore("। ").substringBefore(": ").trim().trimEnd('।')
        when (first) { "चाइल्ड लॉक हटा दिया" -> return "चाइल्ड लॉक पहले से बंद है।"; "चार्जिंग रोक दी" -> return "अभी चार्जिंग नहीं हो रही।" }
        Regex("फैन स्पीड (\\d+)").matchEntire(first)?.let { return "फैन स्पीड पहले से ${it.groupValues[1]} है।" }
        Regex("(.+?) ((?:लेवल |ऑटो |\\S+ डिग्री )?\\S* ?पर)(?:,.*| कर दी| कर दिया)?").matchEntire(first)?.let { m -> val (what, at) = m.destructured; return "$what पहले से ${at.trim()} ${if (what == "वाइपर") "हैं" else "है"}।" }
        Regex("(.+ सीट) (?:(आगे|पीछे) कर दी|थोड़ी पीछे झुका दी)").matchEntire(first)?.let { m -> val (seat, way) = m.destructured
            return if (way.isEmpty()) "$seat पहले से पूरी पीछे झुकी है।" else "$seat पहले से पूरी $way है।" }
        Regex("(.+ सीट) सीधी कर दी|(डिस्प्ले) (डार्क|लाइट) कर दिया").matchEntire(first)?.let { m -> val (seat, screen, theme) = m.destructured
            return if (seat.isNotEmpty()) "$seat पहले से सीधी है।" else "$screen पहले से $theme है।" }
        val m = Regex("^(.+?) (बंद|खोल|चालू|लॉक|अनलॉक)(?: कर)?(?: रही हूँ| दी| दिया)?(?:, .*|; .*)?$").find(first) ?: return "यह पहले से ही ऐसा है।"
        val (what, how) = m.destructured; if (what.any { it in ":;।" }) return "यह पहले से ही ऐसा है।"
        val many = what.endsWith("याँ") || what.endsWith("ज़े"); val she = what.endsWith("की") || what.endsWith("याँ") || what.endsWith("गाड़ी")
        val state = if (how == "खोल") (if (she) "खुली" else if (many) "खुले" else "खुला") else how
        return "$what पहले से $state ${if (many) "हैं" else "है"}।"
    }

    /** "I'm cold" / "I'm hot": do what a thoughtful passenger would, in one go, and say what was done. */
    private fun comfort(cold: Boolean): Reply {
        val cl = s.climate; val cf = s.comfort
        val i = if (cold) "comfort.cold" else "comfort.hot"
        val restore = {
            car.setTemperature(Zone.DRIVER, cl.driverTemp); car.setTemperature(Zone.PASSENGER, cl.passengerTemp)
            car.setAc(cl.ac); car.setFan(cl.fan); car.setSeatHeat(Zone.DRIVER, cf.heatDriver); car.setSeatVentilation(Zone.DRIVER, cf.ventDriver)
            car.setClimateOn(cl.on)
        }
        if (!cl.on) car.setClimateOn(true)
        return if (cold) {
            val t = maxOf(cl.driverTemp + 2f, 23f).coerceAtMost(com.gemai.gemcar.Climate.TEMP_MAX)
            car.setTemperature(Zone.DRIVER, t); val o = car.setTemperature(Zone.PASSENGER, t)
            val seat = env.has("seat_heat_front_levels") && car.setSeatHeat(Zone.DRIVER, maxOf(cf.heatDriver, 2)) is Outcome.Done
            done(o, "Warming you up: temperature ${t.fmt()} degrees" + (if (seat) " and seat heating on." else "."),
                "गर्म कर रही हूँ: तापमान ${t.fmt()} डिग्री" + (if (seat) " और सीट हीटिंग चालू।" else "।"), "climate", i, undoFn = restore)
        } else {
            val t = minOf(cl.driverTemp - 2f, 20f).coerceAtLeast(com.gemai.gemcar.Climate.TEMP_MIN)
            car.setAc(true); car.setTemperature(Zone.DRIVER, t); val o = car.setTemperature(Zone.PASSENGER, t)
            val f = maxOf(cl.fan + 1, 3).coerceAtMost(com.gemai.gemcar.Climate.FAN_MAX); car.setFan(f)
            val vent = env.has("seat_vent_front_levels") && car.setSeatVentilation(Zone.DRIVER, maxOf(cf.ventDriver, 2)) is Outcome.Done
            if (cf.heatDriver > 0) car.setSeatHeat(Zone.DRIVER, 0)
            done(o, "Cooling you down: A/C on at ${t.fmt()} degrees, fan $f" + (if (vent) ", seat ventilation on." else "."),
                "ठंडा कर रही हूँ: एसी ${t.fmt()} डिग्री पर, फैन $f" + (if (vent) ", सीट वेंटिलेशन चालू।" else "।"), "climate", i, undoFn = restore)
        }
    }

    private fun lacks(en: String, hi: String, intent: String) = say("This ${env.vehicleCode} doesn't have $en.", "इस ${env.vehicleCode} में $hi नहीं है।", Kind.UNSUPPORTED, intent = intent)

    // ================================================================== phone, messages, calendar, SOS
    /** The contact meant by [spoken]; "Mummy ko", "Mom is the person I meant", "rahul voice" still find them. */
    /** Nothing matched, but a contact is named: "rahul verma call", "can i reach priya", "what did priya send", "send priya a message i'm late". */
    private fun people(raw: String): Reply? {
        val t = Text.fold(raw).lowercase().replace(Regex("[,.!?।]"), " ").replace(Regex("\\s+"), " ").trim()
        val words = t.split(' ')
        var at = -1; var len = 0; var name: String? = null
        for (i in words.indices) {
            if (words[i].length < 2 || words[i] in PEOPLE_STOP) continue
            if (i + 1 < words.size && words[i + 1] !in PEOPLE_STOP) env.contact(words[i] + " " + words[i + 1])?.let { name = it; at = i; len = 2 }
            // "Aa rahi hai" is not Aarav: a short word has to be the name itself.
            if (name == null) env.contact(words[i])?.takeIf { hit -> words[i].length >= (if (words[i][0] in '\u0900'..'\u097f') 3 else 4) || hit.lowercase().split(' ').any { it == words[i] } || MOTHER.matches(words[i]) }?.let { name = it; at = i; len = 1 }
            if (name != null) break
        }
        val pronoun = Regex("\\b(?:him|her|them|usko|use|unko|unhe)\\b|उसे|उसको|उनको|उन्हें").containsMatchIn(t)
        val who = name ?: (if (pronoun) lastContact else null) ?: return null
        val ask = Regex("^(?:what|kya|क्या)(?= )|(?:^| )(?:kya|क्या) (?:message|msg|मैसेज|bheja|भेजा|likha|लिखा)|\\b(?:did|has) \\S+ (?:send|sent|text|texted|message|messaged|write|wrote|say|said)\\b").containsMatchIn(t)
        val msgCue = Regex("\\b(?:message|messaged|msg|text|texted|sms|send|sent|reply|bhej\\S*|likh\\S*|tell)\\b|मैसेज|भेज|लिख").containsMatchIn(t)
        // "Mere phone pe awaaz nahi aa rahi" mentions a phone; "Priya ko phone karo" and "phone Priya" call.
        val callCue = Regex("\\b(?:call|dial|ring|reach)\\b|\\bphone (?:kar|laga|mila|ghuma)\\w*|\\bbaat (?:kar|kara|karwa|karni|karna)\\w*|कॉल|(?:फोन|फ़ोन) (?:कर|लगा|मिला|घुमा)|बात कर").containsMatchIn(t) || at > 0 && words[at - 1] in setOf("phone", "फोन", "फ़ोन")
        if (ask && (msgCue || Regex("\\bdid \\S+ (?:say|write)\\b|(?:kya|क्या) (?:bola|boli|bol|kaha|कहा|बोला|बोली)").containsMatchIn(t))) {
            val from = env.messages(null).filter { it.first.equals(who, true) || it.first.lowercase().startsWith(who.lowercase().substringBefore(' ')) }
            if (from.isEmpty()) return say("No new messages from $who.", "$who का कोई नया मैसेज नहीं है।", Kind.ANSWER, intent = "ivi.read")
            return say("$who says: " + from.take(2).joinToString(" ") { it.second.trimEnd('.') + "." }, "$who: " + from.take(2).joinToString(" ") { it.second }, Kind.ANSWER, intent = "ivi.read", screen = "messages:$who")
        }
        if (msgCue && !ask && name == null) {
            // "call aarav" then "no, send him a message instead": the call ends and the message starts.
            if (lastDone?.intent == "ivi.call" && CORRECTION_LEAD.containsMatchIn(raw)) env.hangUp()
            return message(who, null, null)
        }
        if (callCue && !ask && name == null) return call(who)
        if (msgCue && !ask) {
            val after = words.drop(at + len).joinToString(" ").replace(Regex("^(?:(?:a|an|the) )?(?:message|msg|text|sms)(?: (?:that|saying))? ?|^(?:that|saying) "), "").trim()
            // Nothing is sent on a guess: only "send", "bhejo", "tell" ask for it ("paise bhejne ke liye phone uthana padta hai" doesn't).
            if (after.isNotBlank() && !Regex("\\b(?:message|text|sms|send|tell|reply|bhejo|bhej (?:do|de|dena|dijiye)|likh(?:o| do| de| dena))\\b|मैसेज|भेजो|भेज दो|भेज दीजिए|लिखो|लिख दो").containsMatchIn(t)) {
                pending = Pending.Confirm(Parse("ivi.send", slots = mapOf("contact" to who, "body" to after)), null, ttl())
                return say("Should I send $who this message: \"$after\"?", "$who को यह मैसेज भेजूँ: \"$after\"?", Kind.ASK, intent = "dialog.confirm", expect = true)
            }
            return message(who, after.ifBlank { null }, null)
        }
        if (callCue && !ask) return call(who)
        return null
    }
    private var lastContact: String? = null
    private val MOTHER = Regex("mom|mum|maa|dad|माँ|मां|मॉम|पापा", RegexOption.IGNORE_CASE)
    private val PEOPLE_STOP = setOf("ki", "ka", "ke", "aa", "ja", "jo", "wo", "woh", "ye", "yeh", "hai", "ho", "na", "of", "on", "in", "it", "he", "she", "call", "dial", "text", "send", "message", "msg", "the", "and", "can", "reach", "what", "did", "kya", "ne", "ko", "को", "ने", "क्या", "yaar", "bhai", "karo", "please", "my", "to", "me", "i", "a", "is", "do", "se", "से", "reply", "no", "him", "her", "them", "instead", "actually")

    private val BODY_CANCEL = Regex("(?:(?:nahi|nahin|no|nope|नहीं)[ ,]+(?:.* )?(?:cancel|rehne do|mat bhej\\w*|कैंसल|रहने दो|मत भेज\\S*)(?: karo| kar do| करो| कर दो)?|no|nah|nope|cancel|cancel it|forget it|forget that|forget about it|never ?mind|leave it|don'?t send(?: it| that)?|do not send(?: it)?|rehne do|rahne do|chhodo|chhod do|kuch nahi|mat bhejo|nahi bhejna|रहने दो|छोडो|छोड दो|मत भेजो|कुछ नहीं)(?: (?:it|that|please|yaar|gem|actually))*")
    private val OF_THE_REQUEST = Regex("^\\s*(?:(?:को|ko)\\s+(?:(?:एक|ek)\\s+)?(?:मैसेज|मेसेज|संदेश|message|msg|sms|text)|(?:मैसेज|message)(?=\\s+(?:भेज|कर|bhej|kar)))\\s*(?:(?:भेज|भज|bhej)\\S*|(?:कर|kar)\\S*)?\\s*(?:(?:दो|देना|दीजिए|do|dena)(?=\\s|$))?\\s*(?:(?:कि|की|ki|that)(?=\\s))?", RegexOption.IGNORE_CASE)
    /** "राहुल से बात करनी है, कॉल लगाओ": the verb was taken for the name, which stands earlier in the sentence. */
    private fun nameInSentence(spoken: String): String? = if (!NO_NAME.matches(Text.fold(spoken).trim())) null else BEFORE_TO.findAll(asSaid).mapNotNull { env.contact(it.groupValues[1]) }.firstOrNull()
    private val NO_NAME = Regex("(?:लगा|मिला|कर|करो|लगाओ|मिलाओ|laga|lagao|karo|milao|kar|do|दो)(?: (?:दो|do|दीजिए))?")
    private val BEFORE_TO = Regex("(\\S+) (?:से|को|se|ko)(?=\\s)", RegexOption.IGNORE_CASE)
    /** Nobody of that name, but somebody who sounds like it. */
    private fun didYouMean(spoken: String, intent: String, more: Map<String, String>): Reply? {
        if (!unsureHearing) return null
        val like = env.contactLike(spoken) ?: return null
        pending = Pending.Confirm(Parse(intent, slots = mapOf("contact" to like) + more), null, ttl())
        return say("Did you mean $like?", "क्या आपका मतलब $like है?", Kind.ASK, intent = intent, expect = true)
    }

    private fun findContact(spoken: String): String? {
        env.contact(spoken)?.let { return it }
        val words = spoken.split(Regex("[\\s,.]+")).filter { it.length > 1 && it.lowercase() !in setOf("ko", "को", "is", "the", "person", "i", "meant", "voice", "please", "se", "ka", "ki", "mujhe", "मुझे", "meri", "mere", "मेरी", "मेरे", "my", "bhai", "भाई", "yaar", "यार", "से", "का", "की", "to") }
        // "Rohit Sharma" is not Aarav Sharma: a match on a later word counts only when the first name matches too.
        for ((k, w) in words.withIndex()) env.contact(w)?.let { c -> if (k == 0 || words.size == 1 || c.lowercase().contains(words[0].lowercase())) return c }
        return null
    }

    private fun call(spoken: String, app: String? = null, video: Boolean = false): Reply {
        val digits = spoken.replace(Regex("[\\s-]"), "")
        if (digits.matches(Regex("\\+?\\d{3,15}"))) {
            val spaced = digits.chunked(1).joinToString(" ")
            return if (env.dial(digits)) say("Calling $spaced.", "$spaced पर कॉल कर रही हूँ।", intent = "ivi.call", screen = "call")
            else if (digits == HELPLINE) say("I can't call from this screen. Please dial 1 4 4 1 6 on your phone, they're there day and night. Or tell me who else I can reach for you.", "इस स्क्रीन से कॉल नहीं हो पा रही। अपने फ़ोन से 1 4 4 1 6 मिलाइए, वे दिन-रात मौजूद हैं।", Kind.ANSWER, intent = "safety.talk")
            else say("Calls aren't available on this screen yet.", "इस स्क्रीन से अभी कॉल नहीं हो सकती।", Kind.UNSUPPORTED, intent = "ivi.call")
        }
        val name = findContact(spoken) ?: nameInSentence(spoken)
            ?: didYouMean(spoken, "ivi.call", listOfNotNull(app?.let { "app" to it }, if (video) "video" to "true" else null).toMap())
                ?.let { return it }
            ?: return say("I couldn't find $spoken in your contacts. Who should I call?", "कॉन्टैक्ट्स में $spoken नहीं मिला। किसे कॉल करूँ?", Kind.REFUSED, intent = "ivi.call", expect = true)
                .also { pending = Pending.Who("ivi.call", if (video) "video" else null, app, ttl()) }
        val appName = when (app) { "whatsapp" -> "WhatsApp"; "telegram" -> "Telegram"; else -> null }
        val kindEn = if (video) "Video calling" else "Calling"
        if (appName != null || video) {
            if (env.callOn(name, app, video)) return say("$kindEn $name" + (appName?.let { " on $it." } ?: "."), "$name को" + (appName?.let { " $it पर" } ?: "") + (if (video) " वीडियो" else "") + " कॉल कर रही हूँ।", intent = "ivi.call", screen = "stay")
            // the app can't place it (not installed, or the person isn't on it): an ordinary call is the useful next step
            if (!video && env.call(name)) return say("${appName ?: "That app"} can't call $name from here, so I'm calling the phone number.", "$name को ${appName ?: "ऐप"} से कॉल नहीं हो पाई, फ़ोन नंबर पर कॉल कर रही हूँ।", intent = "ivi.call", screen = "call")
            return say("I couldn't start a ${if (video) "video " else ""}call to $name${appName?.let { " on $it" } ?: ""}.", "$name को कॉल नहीं हो पाई।", Kind.REFUSED, intent = "ivi.call")
        }
        lastContact = name
        return if (env.call(name)) say("Calling $name.", "$name को कॉल कर रही हूँ।", intent = "ivi.call", screen = "call")
        else say("Calls aren't available on this screen yet.", "इस स्क्रीन से अभी कॉल नहीं हो सकती।", Kind.UNSUPPORTED, intent = "ivi.call")
    }

    private fun shareLocation(spoken: String, eta: Boolean, app: String?): Reply {
        val name = findContact(spoken)
            ?: return say("I couldn't find $spoken in your contacts.", "कॉन्टैक्ट्स में $spoken नहीं मिला।", Kind.REFUSED, intent = "ivi.share_location")
        val link = env.locationLink()
        val route = env.eta()
        val body = when {
            eta && route != null -> "I'm on my way to $route." + (link?.let { " Live location: $it" } ?: "")
            link != null -> "I'm here: $link"
            else -> return say("Location is off, so I can't share where you are.", "लोकेशन बंद है, इसलिए जगह नहीं भेज सकती।", Kind.REFUSED, intent = "ivi.share_location")
        }
        val via = env.sendMessage(name, body, app)
            ?: return say("I couldn't send that message.", "मैसेज नहीं भेज पाई।", Kind.REFUSED, intent = "ivi.share_location")
        val how = when (via) { "whatsapp" -> " on WhatsApp"; "telegram" -> " on Telegram"; "sms" -> " by SMS"; "demo" -> " (demo)"; else -> "" }
        val what = if (eta && route != null) "your ETA and location" else "your location"
        return say("Sent $what to $name$how.", "$name को आपकी लोकेशन भेज दी।", intent = "ivi.share_location", screen = "messages:$name")
    }

    private fun message(spoken: String, body0: String?, app: String?): Reply {
        // "प्रिया को text भेजना है मुझे": the leftover words are not a message.
        // "प्रिया को मैसेज भेजिए" in words the rules don't know: what is left of the request itself is not a message.
        val rest0 = body0?.let { b -> if (OF_THE_REQUEST.containsMatchIn(b)) OF_THE_REQUEST.replace(b.trim(), "").trim() else null }
        val body1 = (rest0 ?: body0)?.takeUnless { it.isBlank() }?.takeUnless { b -> b.split(Regex("[\\s,.!?]+")).filter { it.isNotBlank() }.all { Text.fold(it) in EMPTY_BODY } }
        val name = findContact(spoken)
            ?: didYouMean(spoken, "ivi.send", listOfNotNull(app?.let { "app" to it }, body1?.let { "body" to it }).toMap())?.let { return it }
            ?: return say("I couldn't find $spoken in your contacts. Who should I send it to?", "कॉन्टैक्ट्स में $spoken नहीं मिला। किसे भेजूँ?", Kind.REFUSED, intent = "ivi.send", expect = true)
                .also { pending = Pending.Who("ivi.send", body0, app, ttl()) }
        val rest = name.lowercase().split(' ').drop(1)
        val body = body1?.let { b -> var t = b; for (w in rest) if (t.lowercase().startsWith("$w ")) t = t.substring(w.length + 1); t.trim() }
        if (body.isNullOrBlank()) {
            lastContact = name; pending = Pending.Body(name, app, clock() + 40_000)
            return say("What should I tell $name?", "$name को क्या लिखूँ?", Kind.ASK, intent = "ivi.send", expect = true)
        }
        // Only part of it was a message: read it back before it goes out.
        if (rest0 != null) {
            pending = Pending.Confirm(Parse("ivi.send", slots = listOfNotNull("contact" to name, "body" to body, app?.let { "app" to it }).toMap()), null, ttl())
            return say("Shall I send $name: \"$body\"?", "$name को भेजूँ: \"$body\"?", Kind.ASK, intent = "ivi.send", expect = true)
        }
        lastContact = name
        val via = env.sendMessage(name, body, app)
            ?: return say("I can't send that from this unit: it has no SIM for SMS, and there's no chat with $name to answer.", "यहाँ से मैसेज नहीं भेज सकती: SMS के लिए सिम नहीं है, और $name की कोई चैट भी खुली नहीं है।", Kind.REFUSED, intent = "ivi.send")
        if (via.endsWith("_draft")) { val a = if (via.startsWith("whats")) "WhatsApp" else "Telegram"
            return say("Your message to $name is ready in $a. Tap Send, or turn on Gem's send-for-me access to send hands-free.", "$name के लिए मैसेज $a में तैयार है। Send दबाइए।", intent = "ivi.send", screen = "stay") }
        val how = when (via) { "whatsapp" -> " on WhatsApp"; "telegram" -> " on Telegram"; "sms" -> " by SMS"; "demo" -> " (demo: no SIM or chat app here)"; else -> "" }
        val howHi = when (via) { "whatsapp" -> " व्हाट्सएप पर"; "telegram" -> " टेलीग्राम पर"; "sms" -> " SMS से"; "demo" -> " (डेमो)"; else -> "" }
        return say("Sent to $name$how: \"$body\".", "$name को$howHi भेज दिया: \"$body\"।", intent = "ivi.send", screen = "messages:$name")
    }

    private fun readMessages(app: String?): Reply {
        val list = env.messages(app)
        if (list.isEmpty()) return say("No new messages.", "कोई नया मैसेज नहीं है।", Kind.ANSWER, intent = "ivi.read")
        val top = list.take(3)
        val en = (if (list.size == 1) "One new message. " else "${list.size} new messages. ") + top.joinToString(" ") { "${it.first} says: ${it.second}." }
        val hi = (if (list.size == 1) "एक नया मैसेज। " else "${list.size} नए मैसेज। ") + top.joinToString(" ") { "${it.first}: ${it.second}।" }
        return say(en, hi, Kind.ANSWER, intent = "ivi.read", screen = "messages:${top.first().first}")
    }

    private fun agenda(): Reply {
        val list = env.agenda()
        if (list.isEmpty()) return say("Your calendar is clear for the next two days.", "अगले दो दिन कैलेंडर ख़ाली है।", Kind.ANSWER, intent = "ivi.calendar")
        val en = "Coming up: " + list.take(3).joinToString("; ") + "."
        return say(en, "आगे: " + list.take(3).joinToString("; ") + "।", Kind.ANSWER, intent = "ivi.calendar")
    }

    private val EMERGENCY_LIGHTS = Regex(Text.pattern("(?:\\bemergency|इमरजेंसी|इमर्जेंसी|इमरजेन्सी)\\s+(?:wal[aei] )?(?:blink\\w*|indicators?|flash\\w*|lights?|batti|ब्लिंकर|इंडिकेटर|फ्लैशर|लाइट|बत्ती)"), RegexOption.IGNORE_CASE)
    /** "Meri khidki kholo aur mummy ko call karo": something for the car, then a call. */
    private val THEN_CALL = Regex(Text.pattern("(.{6,60}?) (?:aur|and|phir|then|और|फिर) ((?:\\S+ ){1,3}(?:ko |को )(?:call|phone|कॉल|फोन).*|(?:call|phone|ring) .+)"), RegexOption.IGNORE_CASE)
    private fun thenCall(raw: String): Parse? {
        val m = THEN_CALL.matchEntire(raw.trim().trimEnd('.', '!', '।')) ?: return null
        val a = nlu.parse(m.groupValues[1]); val b = nlu.parse(m.groupValues[2])
        if (a.isUnknown || a.confirm || a.isCompound || a.intent.endsWith(".get") || !(isCarIntent(a.intent) || a.intent.startsWith("media.")) || b.intent != "ivi.call" || b.slots["contact"] == null) return null
        return Parse("compound", parts = listOf(a, b), confidence = minOf(a.confidence, b.confidence), source = "compound", lang = a.lang, text = raw)
    }
    private fun isSos(raw: String): Boolean {
        if (EMERGENCY_LIGHTS.containsMatchIn(Text.fold(raw)) && !SEND_HELP.containsMatchIn(Text.fold(raw))) return false
        val w = " " + Text.fold(raw).replace(Regex("[.,!?]"), " ").replace(Regex("\\s+"), " ").trim() + " "
        if (SOS_NOT.any { " $it" in w } || SOS_NEARLY.containsMatchIn(w)) return false
        return SOS_WORDS.any { " $it " in w } || w.trim() in SOS_ALONE
    }

    /**
     * SOS has two ways to go wrong: calling for help nobody asked for ("accident ahead, put the emergency indicators on"),
     * and missing the one that counts ("my friend is badly hurt, get a doctor"). Plain cries for help start it; where the
     * words and the model disagree, Gem asks, and a car command that only mentions an accident is just that command.
     */
    private fun emergency(raw: String): Reply? {
        val f = Text.fold(raw).lowercase(); val (label, p) = nlu.top(raw) ?: ("" to 0.0)
        if (SEND_HELP.containsMatchIn(f) && !NO_HELP.containsMatchIn(f)) return sos()
        if (isSos(spokenRaw) || isSos(raw)) {
            // "Should I call an ambulance if I crash?" is a question about it.
            if (Regex("^(?:should|when|what|how|why|who|if)\\b.*\\b(?:if|when|after|should|needs?)\\b|^अगर|^agar ").containsMatchIn(f)) return dialog(Parse("dialog.ask_help"))
            // "I can't breathe in here, open the window": the rules and the model both hear the window.
            val command = isCarIntent(label) && CAR_THING.containsMatchIn(f) && nlu.literal(raw).intent == label
            if (SOS_HARD.containsMatchIn(f) || SOS_MINE.containsMatchIn(f) || label == "ivi.sos" || p < 0.6 && !command || f.trim().trimEnd('.', '!') in SOS_ALONE) return sos()
            if (!label.startsWith("_")) return if (CAR_THING.containsMatchIn(f)) null else sos()
        } else if (label != "ivi.sos" || p < 0.35 || SOS_NOT.any { " $it" in " $f" } || SOS_NEARLY.containsMatchIn(f) || story(f)) return null
        else if (p >= 0.8 && SOS_CUE.containsMatchIn(f)) return sos()
        return dialog(Parse("dialog.ask_help"))
    }
    /** "Is there a way to make the wipers run by themselves": can you. */
    private val POSSIBLE = Regex("\\b(?:is it possible|would it be possible|is there (?:a|any) way)(?: for you)? to (?!(?:the|my|a|an|our)\\b)|\\bany chance you (?:can|could) ", RegexOption.IGNORE_CASE)
    private val FORGET_NOT = Regex("\\b(?:please )?(?:don'?t|do not|never) forget to\\b|\\b(?:bhool|bhul)(?:na)? mat(?: jaa?na)?\\b|\\bmat bhool(?:na|o|iye)?(?: jaa?na)?\\b|भूल(?:ना)? मत(?: जाना)?|मत भूल(?:ना|ो|िए)?(?: जाना)?", RegexOption.IGNORE_CASE)
    /** "I changed my mind about the route, just tell me the range": what counts comes after. */
    private val MIND_CHANGED = Regex("^(?:(?:actually|hey|no|wait|okay|ok|oh|you know what)[ ,]+)*i(?:'ve| have)?(?: just)? changed my mind(?: again)?(?: about (?:the |my )?\\S+(?: \\S+)?)?[ ,.]+(?:(?:so|and|actually|just|please|instead)[ ,]+)*(?=(?:turn|switch|set|open|close|shut|warm|cool|make|play|stop|start|put|confirm|tell|show|call|take|let'?s|i want|i don'?t want)\\b)", RegexOption.IGNORE_CASE)
    /** Nobody says these about anything but an emergency. */
    private val SOS_HARD = Regex("\\b(?:sos|ambulance|heart attack|stroke|chest pain|unconscious|fainted|behosh|ghayal|injured|bleeding|bachao|call (?:the )?police|police bulao|(?:medical )?emergency hai|medical emergency)\\b|(?:मेडिकल )?इमरजेंसी है|एम्बुलेंस|एंबुलेंस|बेहोश|घायल|बचाओ|पुलिस बुलाओ|हार्ट अटैक|सीने में दर्द")
    /** Help is asked for in so many words, whatever else the sentence mentions ("accident at the traffic light, call an ambulance"). */
    private val SEND_HELP = Regex("\\b(?:call|get|send|need|want|phone|dial)(?: me| us| for)?(?: an| the| some)? (?:ambulance|paramedics?|112|108)\\b|\\bambulance (?:ko )?(?:bula\\w*|chahiye|bhej\\w*|call)\\b|(?:एम्बुलेंस|एंबुलेंस) (?:को )?(?:बुला|चाहिए|भेज|कॉल)")
    private val NO_HELP = Regex("\\b(?:don'?t|dont|do not|not|no|never|nahi|nahin|mat|cancel|if|when|what|how|why|who|should|did|was|were|had to|test|testing|example|movie|film|song|news|story|yesterday|last|said|told|agar|kaise|kya|kab)\\b|मत|नहीं|कैसे|क्या|अगर|कल")
    private val SOS_MINE = Regex("\\b(?:i|we|i'?ve|we'?ve|just|my car|our car)\\b.*\\b(?:accident|crash(?:ed)?|collision)\\b|\\b(?:mera|hamara|humara|yahan|abhi)\\b.*\\baccident\\b|\\baccident ho ga(?:ya|yi)\\b|(?:मेरा|हमारा|यहाँ|यहां|अभी) .*एक्सीडेंट|एक्सीडेंट हो गय")
    /** Something a car command could be about; without one, a cry for help is not a command. */
    private val CAR_THING = Regex("\\b(?:indicators?|blinkers?|flashers?|signals?|lights?|batti|window|khidki|sheesha|shisha|glass|ac|a c|fan|air|hawa|temperature|degrees?|cool\\w*|thanda|heat|heater|sunroof|door|volume|music)\\b|इंडिकेटर|सिग्नल|लाइट|बत्त|खिडकी|शीशा|एसी|हवा|पंखा|ठंडा|डिग्री")
    private val SOS_CUE = Regex("\\b(?:hurt|injur\\w*|wound\\w*|chot|doctor|police|medical|hospital|hamla|attack\\w*|blood|khoon|help|madad|rescue|aag|fire|robb\\w*|collaps\\w*|breath\\w*|saans)\\b|चोट|डॉक्टर|पुलिस|अस्पताल|हमला|खून|ख़ून|मदद|आग(?![\\p{L}\\p{M}])|साँस|सांस")

    private var sosTurn = -10
    private val NAV_DONE = setOf("ivi.food", "ivi.charge", "ivi.parking", "ivi.fuel", "ivi.destination", "ivi.home", "ivi.work")
    /** Only the words of taking something back: "never mind, leave it", "actually don't", "rehne do". */
    private val TAKE_BACK = Regex("(?:(?:no|nah|oh|actually|wait|sorry|arre|okay|ok)[ ,]+)*(?:never ?mind|leave it|forget it|forget that|cancel(?: that| it)?|don'?t|dont|do not|don'?t do it|don'?t do that|scratch that|rehne do|rahne do|chhodo|chhod do|mat karo|रहने दो|छोडो|मत करो|नहीं करो)(?:[ ,]+(?:leave it|forget it|never ?mind|please|yaar|then|it|that|actually|gem))*")
    private fun sos(): Reply =
        if (env.sos().also { if (it) sosTurn = turnNo }) say("Starting SOS. I'll call emergency services and text your emergency contact in 5 seconds. Say cancel to stop.",
            "SOS शुरू। 5 सेकंड में इमरजेंसी नंबर पर कॉल और आपके इमरजेंसी कॉन्टैक्ट को मैसेज जाएगा। रोकने के लिए कैंसल बोलें।", intent = "ivi.sos", screen = "sos")
        else say("Emergency calling isn't set up on this screen. Please dial 112.", "इस स्क्रीन पर इमरजेंसी कॉल सेट नहीं है। कृपया 112 डायल करें।", Kind.UNSUPPORTED, intent = "ivi.sos")

    private fun notHere(en: String, hi: String, intent: String) = say(en, hi, Kind.UNSUPPORTED, intent = intent)

    private fun oneDoor(p: Parse) = p.zone in setOf("driver", "front_passenger", "passenger", "rear_left", "rear_right")
    private fun windowPositions(zone: String?): List<WindowPos> = when (zone) {
        "driver" -> listOf(WindowPos.FRONT_LEFT); "front_passenger" -> listOf(WindowPos.FRONT_RIGHT)
        "rear_left" -> listOf(WindowPos.REAR_LEFT); "rear_right" -> listOf(WindowPos.REAR_RIGHT)
        "rear", "rear_all" -> listOf(WindowPos.REAR_LEFT, WindowPos.REAR_RIGHT)
        "front" -> listOf(WindowPos.FRONT_LEFT, WindowPos.FRONT_RIGHT)
        "but_driver" -> WindowPos.entries - WindowPos.FRONT_LEFT; "but_front_passenger" -> WindowPos.entries - WindowPos.FRONT_RIGHT
        "left_side" -> listOf(if (env.rightHandDrive) WindowPos.FRONT_RIGHT else WindowPos.FRONT_LEFT, WindowPos.REAR_LEFT)
        "right_side" -> listOf(if (env.rightHandDrive) WindowPos.FRONT_LEFT else WindowPos.FRONT_RIGHT, WindowPos.REAR_RIGHT)
        else -> WindowPos.entries
    }

    private val FRONT_ONES = Regex(Text.pattern("^(?!.*(?:\\b(?:rear|back|pich\\w*|peech\\w*|driver|passenger|left|right)\\b|पीछे|पिछल|ड्राइवर|पैसेंजर|बाई|दाई)).*(?:\\b(?:front|aage|aagey)\\b.*\\b(?:windows|khidkiya+n?|khidkiyon|sheeshe)\\b|(?:आगे|सामने).*(?:खिड़कियाँ|खिड़कियां|खिड़कियों|शीशे))"), RegexOption.IGNORE_CASE)
    /** "The left windows" are the two on that side and "the left window" the front one: never all four. */
    private fun sided(p: Parse): Parse {
        if (p.source == "exact") return p
        if ((p.zone == null || p.zone == "all") && FRONT_ONES.containsMatchIn(Text.fold(p.text)) && !ALL_WORDS.any { " $it " in " " + Text.fold(p.text) + " " }) return p.copy(zone = "front", needsZone = false)
        if (p.zone != null && p.zone !in setOf("all", "left_side", "right_side")) return p
        val text = p.text.ifBlank { spokenRaw }
        val t = Normalizer.normalize(text).tokens.toSet()
        val left = if (p.zone == "left_side") true else if (p.zone == "right_side") false else "left" in t
        if (p.zone == null || p.zone == "all") if (left == ("right" in t) || listOf("all", "front", "rear", "driver", "passenger", "my").any { it in t }) return p
        if (MANY.containsMatchIn(Text.fold(text))) return p.copy(zone = if (left) "left_side" else "right_side")
        return p.copy(zone = if (left == env.rightHandDrive) "front_passenger" else "driver")
    }
    private val MANY = Regex("\\b(?:windows|doors|glasses|side|both|dono|taraf|khidkiyan|khidkiyaan|khidkiya|khidkiyon|darwaze)\\b|साइड|तरफ|दोनों|खिड़कियाँ|खिड़कियां|खिड़कियाँ|दरवाज़े|दरवाजे", RegexOption.IGNORE_CASE)

    /** One door ("open the driver's door") or all of them; the screen shows the car with that door moving. */
    private fun doors(p0: Parse, open: Boolean): Reply {
        val p = sided(p0)
        val which = windowPositions(p.zone)
        val i = p.intent
        if (which.size == WindowPos.entries.size) {
            val before = s.body.openDoors
            return done(car.setDoorsOpen(open), if (open) "Opening the doors." else "Closing the doors.", if (open) "दरवाज़े खोल रही हूँ।" else "दरवाज़े बंद कर रही हूँ।", "car", i,
                undoFn = { if (before.isEmpty() || before.size == 4) car.setDoorsOpen(!open) else { WindowPos.entries.forEach { car.setDoorOpen(it, it in before) }; Outcome.Done } })
        }
        val (en, hi) = doorName(p.zone)
        val o = which.map { car.setDoorOpen(it, open) }.firstOrNull { it is Outcome.Refused } ?: Outcome.Done
        return done(o, (if (open) "Opening the " else "Closing the ") + en + ".", hi + if (open) " खोल रही हूँ।" else " बंद कर रही हूँ।", "car", i,
            undoFn = { which.forEach { car.setDoorOpen(it, !open) }; Outcome.Done })
    }

    /** Which doors stand open, by name. */
    private fun doorStatus(): Reply {
        val c = s
        val open = WindowPos.entries.filter { c.body.doorOpen(it) }
        val zoneOf = mapOf(WindowPos.FRONT_LEFT to "driver", WindowPos.FRONT_RIGHT to "front_passenger", WindowPos.REAR_LEFT to "rear_left", WindowPos.REAR_RIGHT to "rear_right")
        val names = open.map { doorName(zoneOf[it]) }
        fun join(l: List<String>, and: String) = if (l.size <= 1) l.joinToString() else l.dropLast(1).joinToString(", ") + " $and " + l.last()
        return when {
            open.size == 4 -> say("All four doors are open.", "चारों दरवाज़े खुले हैं।", Kind.ANSWER, Tier.RULES, "body.door.get", "car")
            open.isNotEmpty() -> say("The " + join(names.map { it.first }, "and") + (if (open.size == 1) " is" else " are") + " open; the others are closed.",
                join(names.map { it.second }, "और") + (if (open.size == 1) " खुला है" else " खुले हैं") + ", बाकी बंद हैं।", Kind.ANSWER, Tier.RULES, "body.door.get", "car")
            else -> say("All doors are closed" + if (c.body.locked) " and locked." else ", but the car is unlocked.",
                "सभी दरवाज़े बंद हैं" + if (c.body.locked) " और लॉक हैं।" else ", पर गाड़ी अनलॉक है।", Kind.ANSWER, Tier.RULES, "body.door.get", "car")
        }
    }

    private fun doorName(zone: String?): Pair<String, String> = when (zone) {
        "driver" -> "driver's door" to "ड्राइवर का दरवाज़ा"; "front_passenger" -> "passenger door" to "पैसेंजर का दरवाज़ा"
        "left_side" -> "left doors" to "बाईं तरफ़ के दरवाज़े"; "right_side" -> "right doors" to "दाईं तरफ़ के दरवाज़े"
        "rear_left" -> "rear left door" to "पीछे बायाँ दरवाज़ा"; "rear_right" -> "rear right door" to "पीछे दायाँ दरवाज़ा"
        "rear", "rear_all" -> "rear doors" to "पीछे के दरवाज़े"; "front" -> "front doors" to "आगे के दरवाज़े"
        else -> "doors" to "दरवाज़े"
    }

    private fun windowName(zone: String?): Pair<String, String> = when (zone) {
        "driver" -> "driver's window" to "ड्राइवर की खिड़की"; "front_passenger" -> "passenger window" to "पैसेंजर की खिड़की"
        "rear_left" -> "rear left window" to "पीछे बाईं खिड़की"; "rear_right" -> "rear right window" to "पीछे दाईं खिड़की"
        "but_driver" -> "other three windows" to "बाक़ी तीनों खिड़कियाँ"; "but_front_passenger" -> "other windows" to "बाक़ी खिड़कियाँ"
        "left_side" -> "left windows" to "बाईं तरफ़ की खिड़कियाँ"; "right_side" -> "right windows" to "दाईं तरफ़ की खिड़कियाँ"
        "rear", "rear_all" -> "rear windows" to "पीछे की खिड़कियाँ"; "front" -> "front windows" to "आगे की खिड़कियाँ"
        else -> "windows" to "सभी खिड़कियाँ"
    }

    /** "Volume 5" is half way up; "5 percent" and "10" are what they say, never full blast. */
    private val PER_CENT = kotlin.text.Regex("%|per ?cent|परसेंट|पर्सेंट|प्रतिशत|फीसदी|फ़ीसदी", RegexOption.IGNORE_CASE)
    private fun percent(p: Parse) = p.quantities.firstOrNull { it.unit == "percent" || it.unit == null }?.value
    private fun number(p: Parse) = p.quantities.firstOrNull()?.value
    private fun Float.fmt() = if (this % 1f == 0f) toInt().toString() else "%.1f".format(Locale.US, this)

    /** Gem's own voice: how fast and how loud. */
    private fun voice(i: String): Reply = when (val w = i.removePrefix("ui.voice.")) {
        "louder", "quieter" -> { val now = env.volume(); val v = (now + if (w == "louder") 15 else -15).coerceIn(5, 100)
            if (v == now) say("That's as loud as I can be.", "इससे तेज़ मैं नहीं बोल सकती।", Kind.ANSWER, intent = i) else if (env.media("volume", v)) say(if (w == "louder") "I'm speaking louder now." else "I'm speaking more softly now.", if (w == "louder") "अब मैं ज़ोर से बोल रही हूँ।" else "अब मैं धीमी आवाज़ में बोल रही हूँ।", intent = i, screen = "stay")
            else notHere("My voice follows the car's volume. Turn that up or down.", "मेरी आवाज़ गाड़ी के वॉल्यूम के साथ चलती है, उसे बदलिए।", i) }
        else -> { val now = (env.setting("speechRate") as? Number)?.toFloat() ?: 1f
            val v = when (w) { "slower" -> if (now > 1f) 1f else .82f; "faster" -> if (now < 1f) 1f else 1.2f; else -> 1f }
            if (v == now) say(if (w == "slower") "I'm already speaking slowly." else if (w == "faster") "I'm already speaking fast." else "I'm speaking at the normal speed.", if (w == "slower") "मैं पहले से धीरे बोल रही हूँ।" else if (w == "faster") "मैं पहले से तेज़ बोल रही हूँ।" else "मैं सामान्य रफ़्तार से बोल रही हूँ।", intent = i, screen = "stay")
            else if (!env.changeSetting("speechRate", v)) notHere("I can't change how fast I speak here.", "यहाँ मैं अपनी बोलने की रफ़्तार नहीं बदल सकती।", i)
            else { undo = { env.changeSetting("speechRate", now); Outcome.Done }; undoTurn = turnNo; undoLabel = "Speaking speed changed" to "बोलने की रफ़्तार बदली"
                say(if (v < 1f) "Okay, I'll speak slowly." else if (v > 1f) "Okay, I'll speak faster." else "Okay, back to the normal speed.", if (v < 1f) "ठीक है, अब धीरे बोलूँगी।" else if (v > 1f) "ठीक है, अब तेज़ बोलूँगी।" else "ठीक है, अब सामान्य रफ़्तार से।", intent = i, screen = "stay") } }
    }

    private fun vehicle(p: Parse): Reply {
        val i = p.intent
        val c = s
        OPTIONS.firstOrNull { it.first.containsMatchIn(i) && env.without(it.second) }?.let { (_, _, name) -> return lacks(name.first, name.second, i) }
        settings(p)?.let { return it }
        if (env.powertrain == "EV" && i.startsWith("ev.")) electric(p)?.let { return it }
        if (i == "body.sunroof.part") return if (!env.has("sunroof")) lacks("a sunroof", "सनरूफ", i) else if (c.body.sunroofOpen) say("This sunroof is either open or closed, nothing in between. It's open now.", "यह सनरूफ या तो पूरी खुलती है या बंद होती है। अभी खुली है।", Kind.UNSUPPORTED, intent = i)
            else offerInstead(Parse("body.sunroof.open", source = "exact"), "This sunroof can't stop halfway: it opens fully or stays closed. Shall I open it?", "यह सनरूफ आधी नहीं रुकती: पूरी खुलती है या बंद रहती है। खोल दूँ?", i)
        if (i == "cabin.color.both.set") { val a = p.color?.removePrefix("#")?.toInt(16); val h = Normalizer.normalize(p.slots["doors"].orEmpty()).color; val b = h?.removePrefix("#")?.toInt(16)
            if (a != null && b != null) { val was = c.mood; val (x, xh) = COLOR_NAMES[p.color] ?: ("this colour" to "यह रंग"); val (y, yh) = COLOR_NAMES[h] ?: ("this colour" to "यह रंग")
                return if (!env.has("mood_zones")) done(car.setMoodLight(true, a), "The mood light has one colour here: ${x}.", "यहाँ मूड लाइट का एक ही रंग होता है: $xh।", "cabin", i) else done(car.setMoodColours(a, b), "Dashboard $x, doors $y.", "डैशबोर्ड $xh, दरवाज़े $yh।", "cabin", i, undoFn = { if (was.on) car.setMoodColours(was.rgb, was.doors, was.flow) else car.setMoodLight(false, was.rgb) }) } }
        if (i == "cabin.brightness.ambient.up" || i == "cabin.brightness.ambient.down") (env.setting("moodLevel") as? Int)?.let { now -> val v = (now + if (i.endsWith("up")) 20 else -20).coerceIn(10, 100); if (!c.mood.on) car.setMoodLight(true)
            return if (v == now) say("The mood light is already at its ${if (i.endsWith("up")) "brightest" else "dimmest"}.", "मूड लाइट पहले से सबसे ${if (i.endsWith("up")) "तेज़" else "धीमी"} है।", intent = i, screen = "cabin") else change("moodLevel", v, "Mood light brightness $v%.", "मूड लाइट की चमक $v%।", i, "cabin") }
        if (i.startsWith("ui.voice.")) return voice(i)
        return when {
            i.startsWith("ev.") && env.powertrain != "EV" -> lacks("plug-in charging", "प्लग-इन चार्जिंग", i)
            // ---------------------------------------------------------- body & access
            i == "body.lock.lock" -> done(car.setLocked(true), if (oneDoor(p)) "Locked. All the doors lock together." else "Locked.", if (oneDoor(p)) "गाड़ी लॉक कर दी, सभी दरवाज़े साथ लॉक होते हैं।" else "गाड़ी लॉक कर दी।", "car", i, undoFn = { car.setLocked(false) })
            i == "body.lock.unlock" && c.speedKmh > 5 -> say("The doors stay locked while we're moving. I'll unlock once you've stopped.", "चलती गाड़ी में दरवाज़े लॉक ही रहेंगे। रुकते ही खोल दूँगी।", Kind.REFUSED, intent = i)
            i == "body.lock.unlock" -> done(car.setLocked(false), if (oneDoor(p)) "Unlocked. All the doors unlock together." else "Unlocked.", if (oneDoor(p)) "गाड़ी अनलॉक कर दी, सभी दरवाज़े साथ अनलॉक होते हैं।" else "गाड़ी अनलॉक कर दी।", "car", i, undoFn = { car.setLocked(true) })
            i == "body.door.open" || i == "body.door.close" -> doors(p, i == "body.door.open")
            i == "body.trunk.open" || i == "body.tailgate_lower.open" -> if (!env.has("trunk")) lacks("a powered boot", "पावर बूट", i)
                else done(car.setTrunkOpen(true), "Opening the boot.", "डिक्की खोल रही हूँ।", "car", i, undoFn = { car.setTrunkOpen(false) })
            i == "body.trunk.close" || i == "body.tailgate_lower.close" -> done(car.setTrunkOpen(false), "Closing the boot.", "डिक्की बंद कर रही हूँ।", "car", i, undoFn = { car.setTrunkOpen(true) })
            (i.startsWith("body.hood.") || i.startsWith("body.frunk.")) && env.has("bonnet") && !env.has("frunk") -> i.endsWith("open").let { o ->
                done(car.setBonnetOpen(o), if (o) "Opening the bonnet." else "Closing the bonnet.", if (o) "बोनट खोल रही हूँ।" else "बोनट बंद कर रही हूँ।", "car", i, undoFn = { car.setBonnetOpen(!o) }) }
            i.startsWith("body.fuel_flap.") && env.has("fuel_flap") -> i.endsWith("open").let { o ->
                done(car.setFuelFlapOpen(o), if (o) "Opening the fuel flap." else "Closing the fuel flap.", if (o) "पेट्रोल का ढक्कन खोल रही हूँ।" else "पेट्रोल का ढक्कन बंद कर रही हूँ।", "car", i, undoFn = { car.setFuelFlapOpen(!o) }) }
            i.startsWith("body.hood.") && env.powertrain != "EV" && !env.has("frunk") -> notHere("The bonnet has its own lever in the driver's footwell. I leave it to your hand, for safety.", "बोनट ड्राइवर के पैरों के पास वाले लीवर से खुलता है। सुरक्षा के लिए इसे हाथ से ही खोलिए।", i)
            i == "body.frunk.open" || i == "body.hood.open" -> if (!env.has("frunk")) lacks("a $frontBoot", "आगे की डिक्की", i)
                else done(car.setFrunkOpen(true), "Opening the front $FRONT.", "आगे की डिक्की खोल रही हूँ।", "car", i, undoFn = { car.setFrunkOpen(false) })
            i == "body.frunk.close" || i == "body.hood.close" -> if (!env.has("frunk")) lacks("a $frontBoot", "आगे की डिक्की", i)
                else done(car.setFrunkOpen(false), "Closing the front $FRONT.", "आगे की डिक्की बंद कर रही हूँ।", "car", i, undoFn = { car.setFrunkOpen(true) })
            // The cable's own lock isn't ours to move; the flap must not close on a cable, or open for it.
            i.startsWith("ev.connector_lock.") -> if (env.powertrain != "EV") lacks("a charge port", "चार्ज पोर्ट", i)
                else if (i.endsWith("unlock") && c.energy.charging) offerInstead(Parse("ev.charging.off"), "The cable stays locked while the car is charging. Shall I stop charging?", "चार्जिंग के दौरान केबल लॉक रहती है। चार्जिंग रोक दूँ?", i) else cant(p)
            i == "body.charge_flap.open" -> if (!env.has("charge_port")) lacks("a charge port", "चार्ज पोर्ट", i)
                else done(car.setChargePortOpen(true), "Charge port open.", "चार्ज पोर्ट खोल दिया।", "car", i, undoFn = { car.setChargePortOpen(false) })
            i == "body.charge_flap.close" -> done(car.setChargePortOpen(false), "Charge port closed.", "चार्ज पोर्ट बंद कर दिया।", "car", i, undoFn = { car.setChargePortOpen(true) })
            i == "body.fuel_flap.open" || i == "body.fuel_flap.close" || i.startsWith("cng.fill_flap") ->
                if (env.powertrain == "EV") {
                    pending = Pending.Suggest(Parse(if (i.endsWith("open")) "body.charge_flap.open" else "body.charge_flap.close"), ttl())
                    say("This ${env.vehicleCode} is fully electric, so it has a charge port instead of a fuel door. Shall I ${if (i.endsWith("open")) "open" else "close"} the charge port?",
                        "यह ${env.vehicleCode} पूरी तरह इलेक्ट्रिक है, इसमें फ्यूल ढक्कन की जगह चार्ज पोर्ट है। चार्ज पोर्ट ${if (i.endsWith("open")) "खोल" else "बंद कर"} दूँ?", Kind.ASK, intent = i, expect = true)
                } else notHere("The fuel door opens when you press it with the car unlocked.", "गाड़ी अनलॉक हो तो फ्यूल ढक्कन दबाने पर खुल जाता है।", i)
            i.startsWith("body.sunshade.") -> if (i.endsWith("close") && c.body.sunroofOpen) offerInstead(Parse("body.sunroof.close"), "I can't move the sun blind from here yet, but the sunroof is open. Shall I close it?", "सन ब्लाइंड मैं यहाँ से नहीं चला सकती, पर सनरूफ खुला है। बंद कर दूँ?", i) else cant(p)
            i == "body.sunroof.open" -> if (!env.has("sunroof")) lacks("an opening sunroof", "खुलने वाली सनरूफ", i)
                else done(car.setSunroofOpen(true), "Opening the sunroof.", "सनरूफ खोल रही हूँ।", "cabin", i, undoFn = { car.setSunroofOpen(false) })
            i == "body.sunroof.close" -> if (!env.has("sunroof")) lacks("an opening sunroof", "खुलने वाली सनरूफ", i)
                else done(car.setSunroofOpen(false), "Closing the sunroof.", "सनरूफ बंद कर रही हूँ।", "cabin", i, undoFn = { car.setSunroofOpen(true) })
            i == "body.child_lock.on" -> if (!env.has("child_lock")) lacks("electronic child locks", "इलेक्ट्रॉनिक चाइल्ड लॉक", i)
                else done(car.setChildLock(true), "Child locks on for the rear doors and windows.", "पीछे के दरवाज़ों और खिड़कियों पर चाइल्ड लॉक लगा दिया।", "cabin", i, undoFn = { car.setChildLock(false) })
            i == "body.child_lock.off" -> done(car.setChildLock(false), "Child locks off.", "चाइल्ड लॉक हटा दिया।", "cabin", i, undoFn = { car.setChildLock(true) })
            i == "body.horn" -> say("I can't sound the horn by voice; it stays under your hand. I can flash the lights instead.", "हॉर्न आवाज़ से नहीं बजा सकती, वह आपके हाथ में ही रहता है। चाहें तो लाइटें फ्लैश कर दूँ।", Kind.UNSUPPORTED, intent = i)
            i == "body.locate" || i == "body.flash" -> done(car.setHazard(true).also { car.setHazard(false) }, if (i == "body.flash") "Flashing the lights." else "Flashing the lights so you can find the car.", if (i == "body.flash") "लाइटें फ्लैश कर रही हूँ।" else "गाड़ी ढूँढने के लिए लाइटें फ्लैश कर रही हूँ।", "car", i)

            // ---------------------------------------------------------- windows
            i.startsWith("window.") -> windows(p)

            // ---------------------------------------------------------- climate
            i == "hvac.precondition.on" || i == "security.keep_climate.on" -> done(car.setClimateOn(true), if (i == "hvac.precondition.on") "Climate on; the cabin will be ready at ${c.climate.driverTemp.fmt()} degrees." else if (c.climate.on) "The climate is already on, and it stays on at ${c.climate.driverTemp.fmt()} degrees while you're away." else "Climate on. It stays at ${c.climate.driverTemp.fmt()} degrees while you're away.", if (i == "hvac.precondition.on") "क्लाइमेट चालू, केबिन ${c.climate.driverTemp.fmt()} डिग्री पर तैयार रहेगा।" else "आपके जाने पर भी क्लाइमेट ${c.climate.driverTemp.fmt()} डिग्री पर चलता रहेगा।", "climate", i, undoFn = { car.setClimateOn(c.climate.on) }).also { doneByCar = false }
            i == "hvac.precondition.off" -> say("Nothing is set to start the climate by itself; it only starts when you ask.", "क्लाइमेट अपने आप चालू होने के लिए सेट नहीं है, आपके कहने पर ही चलता है।", Kind.ANSWER, intent = i)
            i == "security.keep_climate.off" -> done(car.setClimateOn(false), "Climate off.", "क्लाइमेट बंद।", "climate", i, undoFn = { car.setClimateOn(true) })
            i.startsWith("hvac.") -> climate(p)

            // ---------------------------------------------------------- seats & steering
            i.startsWith("seat.") || i.startsWith("steering.") -> seats(p)

            // ---------------------------------------------------------- lights, wipers
            "_indicator." in i && env.has("turn") -> { val left = "left" in i; val o = i.endsWith(".on"); val was = c.lights.turn
                done(car.setTurn(if (!o) com.gemai.gemcar.Turn.OFF else if (left) com.gemai.gemcar.Turn.LEFT else com.gemai.gemcar.Turn.RIGHT), "${if (left) "Left" else "Right"} indicator ${if (o) "on" else "off"}.", "${if (left) "बायाँ" else "दायाँ"} इंडिकेटर ${if (o) "चालू" else "बंद"}।", "lights", i, undoFn = { car.setTurn(was) }) }
            i == "light.hazard.off" && !c.lights.hazard && c.lights.turn != com.gemai.gemcar.Turn.OFF -> done(car.setTurn(com.gemai.gemcar.Turn.OFF), "Indicator off.", "इंडिकेटर बंद।", "lights", i)
            i == "light.hazard.on" -> done(car.setHazard(true), "Hazard lights on.", "हैज़र्ड लाइट चालू।", "car", i, undoFn = { car.setHazard(false) })
            i == "light.hazard.off" -> done(car.setHazard(false), "Hazard lights off.", "हैज़र्ड लाइट बंद।", "car", i, undoFn = { car.setHazard(true) })
            i == "light.low_beam.on" && c.lights.highBeam -> done(car.setHighBeam(false), "High beam off, back to low beam.", "हाई बीम बंद, लो बीम चालू।", "car", i, undoFn = { car.setHighBeam(true) })
            i == "light.headlights.on" || i == "light.low_beam.on" -> headlights(HeadlightMode.ON, "Headlights on.", "हेडलाइट चालू।", i)
            i == "light.headlights.off" || i == "light.low_beam.off" -> headlights(HeadlightMode.OFF, "Headlights off.", "हेडलाइट बंद।", i)
            i == "light.auto_headlights.on" -> headlights(HeadlightMode.AUTO, "Headlights on auto.", "हेडलाइट ऑटो पर।", i)
            i == "light.auto_headlights.off" -> headlights(HeadlightMode.ON, "Auto headlights off; headlights stay on.", "ऑटो हेडलाइट बंद, हेडलाइट चालू रहेगी।", i)
            i == "light.parking.on" -> headlights(HeadlightMode.PARKING, "Parking lights on.", "पार्किंग लाइट चालू।", i)
            i == "light.parking.off" -> headlights(HeadlightMode.AUTO, "Parking lights off; headlights back on auto.", "पार्किंग लाइट बंद, हेडलाइट फिर ऑटो पर।", i)
            i == "light.high_beam.on" -> done(car.setHighBeam(true), "High beam on.", "हाई बीम चालू।", "lights", i, undoFn = { car.setHighBeam(false) })
            i == "light.high_beam.off" -> done(car.setHighBeam(false), "High beam off.", "हाई बीम बंद।", "lights", i, undoFn = { car.setHighBeam(true) })
            i == "wiper.front.single" -> done(car.wipeOnce(), "One wipe.", "एक बार वाइपर चला दिया।", "lights", i)
            i.startsWith("wiper.front.") -> {
                val mode = when (i.substringAfterLast('.')) { "off" -> WiperMode.OFF; "auto" -> WiperMode.AUTO; "high" -> WiperMode.HIGH; else -> WiperMode.LOW }
                val (en, hi) = when (mode) { WiperMode.OFF -> "Wipers off." to "वाइपर बंद।"; WiperMode.AUTO -> "Wipers on auto, they'll follow the rain." to "वाइपर ऑटो पर, बारिश के हिसाब से चलेंगे।"; WiperMode.HIGH -> "Wipers on fast." to "वाइपर तेज़।"; WiperMode.LOW -> (if (i.endsWith("low") || i.endsWith("intermittent")) "Wipers on slow." else "Wipers on.") to "वाइपर चालू।" }
                val prev = c.wipers.mode
                done(car.setWipers(mode), en, hi, "lights", i, undoFn = { car.setWipers(prev) })
            }
            i.startsWith("wiper.rear.") -> lacks("a rear wiper", "पीछे का वाइपर", i)
            i == "washer.front.spray" -> done(car.washWindshield(), "Washing the windscreen.", "विंडशील्ड धो रही हूँ।", "lights", i)

            // ---------------------------------------------------------- cabin light
            i == "cabin.light.ambient.on" || i.startsWith("cabin.light.") && i.endsWith(".on") && ("door" in i || "dash" in i || "footwell" in i) ->
                if (!env.has("mood_light")) lacks("ambient lighting", "एम्बिएंट लाइट", i)
                else done(car.setMoodLight(true), "Mood light on.", "मूड लाइट चालू।", "cabin", i, undoFn = { car.setMoodLight(false) })
            i == "cabin.light.ambient.off" || i.startsWith("cabin.light.") && i.endsWith(".off") && ("door" in i || "dash" in i || "footwell" in i) ->
                done(car.setMoodLight(false), "Mood light off.", "मूड लाइट बंद।", "cabin", i, undoFn = { car.setMoodLight(true) })
            i.startsWith("cabin.color.") || i.startsWith("cabin.theme.") -> {
                val hex = p.color ?: THEMES[i.substringAfterLast('.')]
                if (hex == null) { pending = Pending.Zone(p, ttl()); say("Which colour would you like?", "कौन सा रंग चाहिए?", Kind.ASK, intent = i, expect = true) }
                else {
                    val rgb = hex.removePrefix("#").toInt(16); val name = COLOR_NAMES[hex] ?: ("this colour" to "यह रंग")
                    val before = c.mood
                    val back = { if (before.on) car.setMoodColours(before.rgb, before.doors, before.flow) else car.setMoodLight(false, before.rgb) }
                    // A car whose doors have a light of their own: the doors alone, or the dashboard alone.
                    if (env.has("mood_zones") && (".door." in i || ".dash." in i && before.doors != null)) return if (".door." in i) done(car.setMoodColours(before.rgb, rgb), "The door lights are ${name.first} now.", "दरवाज़ों की लाइट ${name.second} कर दी।", "cabin", i, undoFn = back)
                        else done(car.setMoodColours(rgb, before.doors), "The dashboard light is ${name.first} now.", "डैशबोर्ड की लाइट ${name.second} कर दी।", "cabin", i, undoFn = back)
                    done(car.setMoodLight(true, rgb), "Mood light set to ${name.first}.", "मूड लाइट ${name.second} कर दी।", "cabin", i, undoFn = back)
                }
            }
            i.startsWith("cabin.brightness.") && env.setting("moodLevel") is Int && percent(p) != null -> { val v = percent(p)!!.roundToInt().coerceIn(10, 100); if (!c.mood.on) car.setMoodLight(true)
                change("moodLevel", v, "Mood light brightness $v%.", "मूड लाइट की चमक $v%।", i, "cabin") }
            i.startsWith("cabin.brightness.") -> done(car.setMoodLight(true), "Mood light brightness follows the screen brightness; I've switched it on.", "मूड लाइट की चमक स्क्रीन की ब्राइटनेस के साथ चलती है। लाइट चालू कर दी।", "cabin", i)

            // ---------------------------------------------------------- charging
            i == "ev.charging.on" -> if (env.powertrain != "EV") lacks("plug-in charging", "प्लग-इन चार्जिंग", i)
                else done(car.setCharging(true), "Charging started, up to ${c.energy.chargeLimit}%.", "चार्जिंग शुरू, ${c.energy.chargeLimit}% तक।", "energy", i, undoFn = { car.setCharging(false) })
            i == "ev.charging.off" -> done(car.setCharging(false), "Charging stopped.", "चार्जिंग रोक दी।", "energy", i, undoFn = { car.setCharging(true) })
            i == "ev.limit.set" -> {
                val v = percent(p)?.roundToInt()
                if (v == null) { pending = Pending.Zone(p, ttl()); say("What charge limit, in percent?", "चार्ज लिमिट कितने प्रतिशत?", Kind.ASK, intent = i, expect = true) }
                else { val prev = c.energy.chargeLimit; val v2 = v.coerceIn(50, 100)
                    done(car.setChargeLimit(v2), "Charge limit set to $v2%." + if (v2 == 100) " For daily use 80 to 90% is gentler on the battery." else "", "चार्ज लिमिट $v2% कर दी।", "energy", i, undoFn = { car.setChargeLimit(prev) }) }
            }

            // ---------------------------------------------------------- views
            i.startsWith("ev.view.") -> say("Here's the energy screen.", "यह रहा एनर्जी स्क्रीन।", Kind.ACTION, intent = i, screen = "energy")
            i.startsWith("camera.") -> notHere("The cameras aren't connected to this screen yet.", "कैमरे अभी इस स्क्रीन से नहीं जुड़े हैं।", i)
            i.startsWith("ice.") || i.startsWith("hybrid.") || i.startsWith("diesel.") || i.startsWith("cng.") -> powertrainMismatch(i)
            i.startsWith("sim.") -> notHere("Simulation tests are run from the presenter panel.", "सिमुलेशन टेस्ट प्रेज़ेंटर पैनल से चलते हैं।", i)
            // The manual: the rear defrost heats the door mirrors along with the rear window.
            i == "mirror.heat.on" -> done(car.setRearDefrost(true), "The mirrors are heated together with the rear window, so I've turned on the rear defrost.", "मिरर पीछे के शीशे के साथ गरम होते हैं, इसलिए रियर डिफ्रॉस्ट चालू कर दिया।", "climate", i, undoFn = { car.setRearDefrost(false) })
            i == "mirror.heat.off" -> done(car.setRearDefrost(false), "Mirror heating off.", "रियर डिफ्रॉस्ट और मिरर हीटिंग बंद।", "climate", i, undoFn = { car.setRearDefrost(true) })
            i.startsWith("mirror.auto_dim.") -> cant(p)
            i.startsWith("mirror.") && plain -> notHere("The mirror glass is set with the switch on the driver's door. By voice I can fold and unfold the mirrors.", "मिरर का शीशा ड्राइवर के दरवाज़े वाले स्विच से सेट होता है। आवाज़ से मैं मिरर मोड़ और खोल सकती हूँ।", i)
            i.startsWith("mirror.") -> notHere("Set the mirror angle in Settings, Controls, Mirrors. By voice I can fold and unfold them.", "मिरर का एंगल सेटिंग्स में बदलिए; आवाज़ से मैं उन्हें मोड़ और खोल सकती हूँ।", i)
            i == "comfort.tired" -> {
                val cl = s.climate
                if (!cl.on) car.setClimateOn(true)
                val t = (cl.driverTemp - 2f).coerceAtLeast(19f); car.setTemperature(Zone.DRIVER, t)
                car.setFan(maxOf(cl.fan, 3).coerceAtMost(com.gemai.gemcar.Climate.FAN_MAX)); car.setRecirculate(false)
                pending = Pending.Suggest(Parse("ivi.nearby", slots = mapOf("place" to "coffee")), ttl())
                say("Let's keep you alert: cooler air at ${t.fmt()} degrees and fresh air from outside. Please take a break soon. Shall I find a coffee stop?",
                    "आपको चुस्त रखने के लिए: ${t.fmt()} डिग्री ठंडी और बाहर की ताज़ी हवा। जल्दी ब्रेक लीजिए। कॉफ़ी की जगह ढूँढूँ?", Kind.ASK, intent = i, screen = "climate", expect = true)
            }
            i == "comfort.cold" || i == "comfort.hot" -> comfort(i == "comfort.cold")
            i == "wiper.interval.set" -> offerInstead(Parse("wiper.front.auto"), "I can't set the exact interval. On auto the wipers follow the rain. Shall I do that?", "ठीक-ठीक अंतराल मैं सेट नहीं कर सकती। ऑटो पर वाइपर बारिश के हिसाब से चलते हैं। कर दूँ?", i)
            else -> cant(p)
        }
    }

    private fun headlights(m: HeadlightMode, en: String, hi: String, i: String): Reply {
        val prev = s.lights.headlights
        val h = env.now().hour
        if (m == HeadlightMode.OFF && s.speedKmh > 0 && (h >= 18 || h < 6))
            return say("I won't switch the headlights off while you're driving in the dark.", "अँधेरे में चलती गाड़ी में हेडलाइट बंद नहीं करूँगी।", Kind.REFUSED, intent = i)
        val fog = if (m == HeadlightMode.OFF || m == HeadlightMode.PARKING) listOf("frontFog", "rearFog").filter { env.setting(it) == true } else emptyList()
        fog.forEach { env.changeSetting(it, false) } // they only work with the low beams
        return done(car.setHeadlights(m), en, hi, "lights", i, undoFn = { fog.forEach { env.changeSetting(it, true) }; car.setHeadlights(prev) })
    }

    /** Fuel level, litres and range on a petrol or hybrid car. */
    private fun fuel(): Reply {
        val e = s.energy
        val pct = e.batteryPct.roundToInt()
        val litres = if (env.tankLitres > 0) (env.tankLitres * e.batteryPct / 100f).roundToInt() else 0
        val l = if (litres > 0) ", about $litres litres" else ""
        val lHi = if (litres > 0) ", लगभग $litres लीटर" else ""
        val low = pct <= 15
        return say("Fuel is at $pct%$l, good for about ${e.rangeKm} km." + if (low) " I'd fill up soon." else "",
            "फ्यूल $pct% है$lHi, लगभग ${e.rangeKm} किलोमीटर चलेगी।" + if (low) " जल्दी फ्यूल भरवा लीजिए।" else "",
            Kind.ANSWER, Tier.STATE, "ice.fuel_level.get", "energy")
    }

    private fun powertrainMismatch(i: String): Reply = when (env.powertrain) {
        "EV" -> say("This ${env.vehicleCode} is fully electric, so it has no engine or fuel tank. Ask me about the battery or charging instead.",
            "यह ${env.vehicleCode} पूरी तरह इलेक्ट्रिक है, इसमें इंजन या फ्यूल टैंक नहीं है।", Kind.UNSUPPORTED, intent = i)
        else -> if (i == "ice.engine_stop" || i == "ice.engine_start") say("Only you can start or stop the engine, with the start button.", "इंजन सिर्फ़ आप स्टार्ट बटन से चालू या बंद कर सकते हैं।", Kind.UNSUPPORTED, intent = i)
        else if (!i.endsWith(".get") && ".view." !in i) cant(Parse(i))
        else say("I have no live engine data, but the manual has the specifications. Ask me, for example, about the oil capacity.",
            "इस डेमो में इंजन का लाइव डेटा नहीं जुड़ा है, पर मैनुअल में जानकारी है।", Kind.UNSUPPORTED, intent = i)
    }

    /** What lives in the settings screens rather than in [GemCar] (sentry, fog lights, brightness…); null for everything else. */
    private fun settings(p: Parse): Reply? {
        val i = p.intent; val on = !i.endsWith(".off"); val c = s
        fun word(b: Boolean) = if (b) "on" to "चालू" else "off" to "बंद"
        val w = word(on)
        return when {
            "_fog." in i -> {
                val rear = "rear" in i
                if (!env.has(if (rear) "rear_fog" else "front_fog")) return lacks(if (rear) "a rear fog light" else "front fog lights", if (rear) "रियर फॉग लाइट" else "फ्रंट फॉग लाइट", i)
                // Fog lights only work with the low beams, so those come on too.
                val dark = on && (c.lights.headlights == HeadlightMode.OFF || c.lights.headlights == HeadlightMode.PARKING)
                if (dark) car.setHeadlights(HeadlightMode.ON)
                change(if (rear) "rearFog" else "frontFog", on, "${if (rear) "Rear fog lights" else "Front fog lights"} ${w.first}${if (dark) ", with the headlights" else ""}.", "${if (rear) "रियर" else "फ्रंट"} फॉग लाइट ${w.second}।", i, "lights")
            }
            i.startsWith("body.window_lock.") -> change("windowLock", on, if (on) "Window lock on. The rear switches are off now." else "Window lock off. The rear switches work again.", if (on) "विंडो लॉक चालू: पीछे के बटन बंद।" else "विंडो लॉक बंद: पीछे के बटन फिर से चालू।", i, "cabin")
            i.startsWith("body.walkaway_lock.") -> change("walkAway", on, if (on) "Walk-away lock on. The car locks itself when you leave." else "Walk-away lock off. Remember to lock the car yourself.", if (on) "वॉक-अवे लॉक चालू: आपके जाने पर गाड़ी खुद लॉक होगी।" else "वॉक-अवे लॉक बंद। गाड़ी खुद लॉक करना याद रखिए।", i, "page:Locks")
            i.startsWith("body.approach_unlock.") -> notHere("Your phone key unlocks the car as you walk up. There's no separate switch for that here.", "फ़ोन की पास आने पर गाड़ी खुद अनलॉक करती है। उसका अलग स्विच यहाँ नहीं है।", i)
            i.startsWith("light.auto_high.") -> change("adaptiveLights", on, "Automatic high beam ${w.first}.", "ऑटो हाई बीम ${w.second}।", i, "lights")
            i.startsWith("light.follow_home.") -> if (env.setting("headlightExit") == on) say("Follow-me-home lights are already ${if (on) "on" else "off"}.", "फ़ॉलो-मी-होम लाइट पहले से ${if (on) "चालू" else "बंद"} है।", intent = i, screen = "lights")
                else change("headlightExit", on, if (on) "The headlights will stay on briefly after you get out." else "The headlights will go off as soon as you get out.", "उतरने के बाद हेडलाइट थोड़ी देर ${if (on) "जलेगी" else "नहीं जलेगी"}।", i, "lights")
            i.startsWith("cabin.light.roof.") || i.startsWith("cabin.light.driver_read.") || i.startsWith("cabin.light.pass_read.") || i.startsWith("cabin.light.rear.") -> change("domeLights", if (on) "On" else "Off", "Cabin light ${w.first}.", "केबिन लाइट ${w.second}।", i, "lights")
            i.startsWith("body.glovebox.") -> change("glovebox", i.endsWith("open"), if (i.endsWith("open")) "Opening the glovebox." else "Closing the glovebox.", if (i.endsWith("open")) "ग्लवबॉक्स खोल रही हूँ।" else "ग्लवबॉक्स बंद कर रही हूँ।", i, "cabin")
            i == "mirror.fold" && c.speedKmh > 0 -> say("I won't fold the mirrors while you're driving.", "चलती गाड़ी में मिरर नहीं मोड़ूँगी।", Kind.REFUSED, intent = i)
            i == "mirror.fold" || i == "mirror.unfold" -> change("foldMirrors", i == "mirror.fold", if (i == "mirror.fold") "Folding the mirrors." else "Unfolding the mirrors.", if (i == "mirror.fold") "मिरर मोड़ रही हूँ।" else "मिरर खोल रही हूँ।", i)

            i.startsWith("security.sentry.") -> if (!env.has("sentry")) lacks("sentry mode", "सेंट्री मोड", i) else change("sentry", on, "Sentry mode ${w.first}." + if (on) " I'll watch the car while it's parked." else "", "सेंट्री मोड ${w.second}।" + if (on) " पार्क रहने पर गाड़ी पर नज़र रखूँगी।" else "", i, "page:Safety")
            i.startsWith("security.dashcam.") -> if (!env.has("dashcam")) lacks("a dashcam", "डैशकैम", i) else change("dashcam", if (on) "Auto" else "Off", "Dashcam ${w.first}.", "डैशकैम ${w.second}।", i, "page:Safety")
            i.startsWith("security.alarm.") -> change("securityAlarm", on, "Security alarm ${w.first}.", "सिक्योरिटी अलार्म ${w.second}।", i, "page:Safety")
            i.startsWith("security.valet.") || i.startsWith("security.guest.") -> {
                val who = if ("valet" in i) "Valet" else "Guest"; val whoHi = if ("valet" in i) "वैले" else "गेस्ट"; val now = env.setting("profile") as? String
                if (on && now != null && now != "Valet" && now != "Guest") ownProfile = now
                if (!on && now != null && now != who) say("$who mode is already off.", "$whoHi मोड पहले से बंद है।", intent = i)
                else change("profile", if (on) who else ownProfile, if (on) "$who mode on. Your own seat, climate and light settings are saved for when you're back." else "$who mode off. Back to your own settings.", if (on) "$whoHi मोड चालू। आपकी सीट, क्लाइमेट और लाइट की सेटिंग्स सेव हैं।" else "$whoHi मोड बंद। आपकी सेटिंग्स वापस।", i, "car")
            }
            i.startsWith("security.carwash.") -> {
                if (on) { car.setWindow(null, 0f); if (c.body.sunroofOpen) car.setSunroofOpen(false); car.setWipers(WiperMode.OFF); car.setRecirculate(true) }
                change("washMode", on, if (on) "Car wash mode on: windows closed, wipers off, outside air shut." else "Car wash mode off.", if (on) "कार वॉश मोड चालू: खिड़कियाँ बंद, वाइपर बंद।" else "कार वॉश मोड बंद।", i, "page:Service")
            }
            i.startsWith("security.camp.") || i.startsWith("security.pet.") -> {
                val name = if ("camp" in i) "Camp mode" to "कैंप मोड" else "Pet mode" to "पेट मोड"; val was = c.climate.on
                done(car.setClimateOn(on), "${name.first} ${w.first}." + if (on) " Climate stays on at ${c.climate.driverTemp.fmt()} degrees while you're parked." else " Climate is off.", "${name.second} ${w.second}।" + if (on) " पार्क रहने पर क्लाइमेट ${c.climate.driverTemp.fmt()} डिग्री पर चलता रहेगा।" else " क्लाइमेट भी बंद।", "climate", i, undoFn = { car.setClimateOn(was) })
                    .also { doneByCar = false }
            }
            i.startsWith("security.") -> null

            i == "ui.top" && plain -> say("Here's the car from above.", "यह रही गाड़ी ऊपर से।", intent = i, screen = "car")
            i == "light.turn_signal.off" -> if (c.lights.turn == com.gemai.gemcar.Turn.OFF) say("The indicators are off already.", "इंडिकेटर पहले से बंद हैं।", intent = i, screen = "lights") else done(car.setTurn(com.gemai.gemcar.Turn.OFF), "Indicator off.", "इंडिकेटर बंद।", "lights", i)
            i.startsWith("light.light_show.") && i.endsWith(".off") -> say("No light show is running.", "अभी कोई लाइट शो नहीं चल रहा।", Kind.ANSWER, intent = i)
            i == "ui.front" -> say("Here's the front of the car.", "यह रहा गाड़ी का अगला हिस्सा।", intent = i, screen = "car")
            i == "ui.rear" && plain -> say("Here's the back of the car.", "यह रहा गाड़ी का पिछला हिस्सा।", intent = i, screen = "car")
            i == "ui.interior" || i == "ui.top" -> say("Here's the cabin.", "यह रहा केबिन।", intent = i, screen = "cabin")
            i == "ui.exterior" || i == "ui.reset_camera" || i == "ui.rear" -> say("Here's the car.", "यह रही गाड़ी।", intent = i, screen = "car")
            i == "ui.light" && plain -> notHere("This screen only has its dark look, so it never dazzles at night.", "इस स्क्रीन का सिर्फ़ डार्क लुक है, ताकि रात में आँखों को न चुभे।", i)
            i == "ui.dark" || i == "ui.light" -> change("appearance", if (i == "ui.dark") "Dark" else "Light", "Display set to ${i.substringAfter('.')}.", if (i == "ui.dark") "डिस्प्ले डार्क कर दिया।" else "डिस्प्ले लाइट कर दिया।", i, "page:Display")
            i == "ui.brightness.set" -> {
                val now = (env.setting("brightness") as? Number)?.toInt() ?: return notHere("Screen brightness isn't available here.", "स्क्रीन की ब्राइटनेस यहाँ नहीं बदल सकती।", i)
                val said = " " + Text.fold(p.text).lowercase() + " "
                if (Regex("^ ?(?:what|how|is the)\\b|\\bkitn[ia]\\b|कितनी|कितना").containsMatchIn(said) && percent(p) == null) return say("The screen is at $now%.", "स्क्रीन $now% पर है।", Kind.ANSWER, Tier.STATE, i, "page:Display")
                val to = percent(p)?.roundToInt() ?: when {
                    Regex("\\b(?:full|max\\w*|brightest|poori|puri)\\b|पूरी|फुल").containsMatchIn(said) -> 100
                    Regex("\\b(?:min\\w*|lowest|dimmest)\\b").containsMatchIn(said) -> 20
                    Regex("\\b(?:dim\\w*|down|low\\w*|less|reduce|decrease|dark\\w*|too bright|kam|dheem\\w*|ghata\\w*)\\b|कम|घटा|धीम").containsMatchIn(said) -> now - 20
                    Regex("\\b(?:bright(?:er|en)?|up|more|increase|raise|badha\\w*|zyada|jyada|tez)\\b|बढा|ज्यादा|ज्यादा|तेज").containsMatchIn(said) && !Regex("\\b(?:set|change|adjust) (?:the )?(?:screen |display )?brightness\\b").containsMatchIn(said) -> now + 20
                    else -> { pending = Pending.Zone(p, ttl()); return say("It's at $now%. What brightness would you like?", "अभी $now% है। कितनी ब्राइटनेस चाहिए?", Kind.ASK, intent = i, expect = true) }
                }
                val v = to.coerceIn(20, 100)
                if (v == now) say("The screen is already at $v%.", "स्क्रीन पहले से $v% पर है।", intent = i, screen = "page:Display")
                else change("brightness", v.toFloat(), "Screen brightness $v%.", "स्क्रीन की ब्राइटनेस $v%।", i, "page:Display")
            }
            i == "ui.language.set" -> say("I answer in the language you speak: talk to me in Hindi or English, or mix them.", "आप जिस भाषा में बोलेंगे, मैं उसी में जवाब दूँगी, हिंदी या अंग्रेज़ी।", Kind.ANSWER, intent = i)
            i == "ui.speech_volume.set" && percent(p) != null && env.media("volume", percent(p)!!.roundToInt().coerceIn(0, 100)) -> percent(p)!!.roundToInt().coerceIn(0, 100).let { v ->
                say("My voice follows the car's volume. Both are at $v now.", "मेरी आवाज़ गाड़ी के वॉल्यूम के साथ चलती है। अब दोनों $v पर हैं।", intent = i) }
            i == "ui.speech_volume.set" -> say("My voice follows the car's volume. Say \"volume up\" or \"volume down\".", "मेरी आवाज़ गाड़ी के वॉल्यूम के साथ चलती है। \"आवाज़ बढ़ाओ\" या \"कम करो\" कहिए।", Kind.ANSWER, intent = i)
            (i == "ui.zoom.set" || i == "ui.rotation.set") && plain -> notHere("I can show the car from the front, the back or above, and the cabin. Which one?", "मैं गाड़ी आगे से, पीछे से, ऊपर से या केबिन दिखा सकती हूँ। कौन सा?", i)
            i == "ui.zoom.set" || i == "ui.rotation.set" -> notHere("Turn or zoom the car with your finger on the screen.", "गाड़ी को स्क्रीन पर उँगली से घुमाइए।", i)
            i.startsWith("ui.") -> null

            i.startsWith("hvac.air_purifier.") -> done(car.setRecirculate(on), if (on) "Recirculating the air through the cabin filter to clean it." else "Fresh air on.", if (on) "हवा को केबिन फ़िल्टर से साफ़ कर रही हूँ।" else "बाहर की ताज़ी हवा चालू।", "climate", i, undoFn = { car.setRecirculate(!on) })
            i == "hvac.eco_climate.on" -> { pending = Pending.Suggest(Parse("hvac.auto.on"), ttl()); say("There's no separate eco mode. Auto climate uses the least energy. Shall I turn it on?", "अलग ईको मोड नहीं है। ऑटो क्लाइमेट सबसे कम ऊर्जा लेता है। चालू करूँ?", Kind.ASK, intent = i, expect = true) }
            else -> null
        }
    }
    private val HINDI_NUMBERS = mapOf("ek" to 1.0, "do" to 2.0, "teen" to 3.0, "एक" to 1.0, "दो" to 2.0, "तीन" to 3.0)
    /** The driver's own profile, to come back to after valet or guest mode. */
    private var ownProfile = "Driver 1"

    /** Changes a setting for real, or says that it can't: never "done" without having done it. */
    /** The second look: no settings pages of its own for mirrors and the wheel, no car to turn with a finger. */
    private val plain get() = env.setting("plainScreen") == true

    private fun change(id: String, value: Any, en: String, hi: String, i: String, screen: String = "settings"): Reply {
        val was = env.setting(id) ?: return notHere("I can't change that from here yet.", "यह मैं अभी यहाँ से नहीं बदल सकती।", i)
        if (was == value) return say(already(en) ?: "That's already done.", alreadyHi(hi), intent = i, screen = screen)
        if (!env.changeSetting(id, value)) return notHere("I can't change that from here yet.", "यह मैं अभी यहाँ से नहीं बदल सकती।", i)
        undo = { env.changeSetting(id, was); Outcome.Done }; undoLabel = en to hi; undoScreen = screen; undoTurn = turnNo
        return say(en, hi, intent = i, screen = screen)
    }

    private fun windows(p0: Parse): Reply {
        val p = sided(p0); val i = p.intent; val c = s
        val positions = windowPositions(p.zone)
        val (en, hi) = windowName(p.zone)
        if (i == "window.stop") return say("Stopped.", "रोक दिया।", intent = i, screen = "cabin")
        if (i == "window.set" && percent(p) == null && TO_SOMETHING.containsMatchIn(Text.fold(p.text)) && !HALFWAY.containsMatchIn(Text.fold(p.text))) { pending = Pending.Zone(p.copy(needsZone = false), ttl())
            return say("How far open? Give me a percentage, like 30.", "कितना खोलूँ? प्रतिशत में बताइए, जैसे 30।", Kind.ASK, intent = i, expect = true) }
        val target: Float = when (i) {
            // "All four windows down" counts windows, not percent.
            "window.open", "window.lower" -> percent(p)?.takeIf { v -> v > 10 || p.quantities.any { it.unit == "percent" } }?.div(100)?.toFloat() ?: 1f
            "window.close", "window.raise" -> 0f
            "window.vent" -> .1f
            "window.set" -> (percent(p) ?: 50.0).toFloat() / 100f
            "window.relative" -> ((c.windows.of(positions.first()) * 100 + (percent(p) ?: 25.0)).toFloat() / 100f)
            else -> 0f
        }.coerceIn(0f, 1f)
        if (c.childLock && positions.any { it == WindowPos.REAR_LEFT || it == WindowPos.REAR_RIGHT } && positions.size < 4 && target > 0f)
            return say("The rear windows are blocked by the child locks. Say \"child lock off\" first.", "चाइल्ड लॉक की वजह से पीछे की खिड़कियाँ बंद हैं। पहले \"चाइल्ड लॉक बंद\" कहिए।", Kind.REFUSED, intent = i, screen = "cabin")
        val before = c.windows
        var outcome: Outcome = Outcome.Done
        if (positions.size == 4) outcome = car.setWindow(null, target) else positions.forEach { pos -> car.setWindow(pos, target).let { if (it is Outcome.Refused) outcome = it } }
        val pct = (target * 100).roundToInt()
        val (sEn, sHi) = when {
            pct == 0 -> "Closing the $en." to "$hi बंद कर रही हूँ।"
            pct == 100 -> "Opening the $en." to "$hi खोल रही हूँ।"
            pct == 10 && i == "window.vent" -> "Venting the $en a little." to "$hi थोड़ी खोल दी।"
            else -> "Setting the $en to $pct% open." to "$hi $pct% खोल रही हूँ।"
        }
        return done(outcome, sEn, sHi, "cabin", i, undoFn = { WindowPos.entries.forEach { car.setWindow(it, before.of(it)) }; Outcome.Done })
    }

    /** "3 degrees warmer": by how much; one when that wasn't said. */
    private fun by(p: Parse): Float = number(p)?.toFloat()?.takeIf { it in .5f..12f } ?: 1f
    /** No air without the climate: the fan's off is its off. */
    private fun fanOff(i: String, back: () -> Outcome): Reply = done(car.setClimateOn(false), "Fan off, and the climate with it.", "फैन बंद, और उसके साथ क्लाइमेट भी।", "climate", i, undoFn = back)
    private fun climate(p: Parse): Reply {
        val i = p.intent; val c = s; val cl = c.climate
        val before = c
        val restore: () -> Outcome = { car.setClimateOn(before.climate.on); car.setTemperature(Zone.DRIVER, before.climate.driverTemp); car.setTemperature(Zone.PASSENGER, before.climate.passengerTemp); car.setFan(before.climate.fan); car.setAc(before.climate.ac) }
        fun temp(zone: String?, v: Float): Reply {
            val t = v.coerceIn(com.gemai.gemcar.Climate.TEMP_MIN, com.gemai.gemcar.Climate.TEMP_MAX)
            val note = if (t != v) (if (v > t) " That's the warmest setting." else " That's the coolest setting.") else ""
            val noteHi = if (t != v) " यह सबसे ${if (v > t) "गर्म" else "ठंडी"} सेटिंग है।" else ""
            if (!cl.on) car.setClimateOn(true)
            return when (zone) {
                "driver" -> done(car.setTemperature(Zone.DRIVER, t), "Driver side set to ${t.fmt()} degrees.$note", "ड्राइवर साइड ${t.fmt()} डिग्री कर दिया।$noteHi", "climate", i, undoFn = restore)
                "passenger" -> done(car.setTemperature(Zone.PASSENGER, t), "Passenger side set to ${t.fmt()} degrees.$note", "पैसेंजर साइड ${t.fmt()} डिग्री कर दिया।$noteHi", "climate", i, undoFn = restore)
                else -> { car.setTemperature(Zone.DRIVER, t); done(car.setTemperature(Zone.PASSENGER, t), "Temperature set to ${t.fmt()} degrees.$note", "तापमान ${t.fmt()} डिग्री कर दिया।$noteHi", "climate", i, undoFn = restore) }
            }
        }
        return when (i) {
            // The back shares the front's climate: never change the driver's without asking.
            "hvac.temp.rear.set", "hvac.fan.rear.set" -> {
                val fan = i == "hvac.fan.rear.set"; val v = number(p)
                val then = p.copy(intent = if (fan) "hvac.fan.set" else "hvac.temp.set", zone = null, needsZone = false)
                val n = v?.let { if (it % 1.0 == 0.0) "${it.toInt()}" else "$it" }
                if (n == null) say("The back doesn't have its own ${if (fan) "fan" else "temperature"}; it follows the front.", "पीछे का अलग ${if (fan) "फैन" else "तापमान"} नहीं है, वह आगे के साथ चलता है।", Kind.UNSUPPORTED, intent = i)
                else offerInstead(then, "The back doesn't have its own ${if (fan) "fan" else "temperature"}. Shall I set the whole cabin to $n${if (fan) "" else " degrees"}?", "पीछे का अलग ${if (fan) "फैन" else "तापमान"} नहीं है। पूरे केबिन को $n${if (fan) "" else " डिग्री"} पर कर दूँ?", i)
            }
            "hvac.rear_climate.off" -> if (!cl.on) say("The climate is already off.", "क्लाइमेट पहले से बंद है।", intent = i, screen = "climate")
                else offerInstead(Parse("hvac.climate.off"), "The back shares your climate, so turning it off turns off yours too. Shall I?", "पीछे का क्लाइमेट अलग नहीं है, बंद करूँगी तो आगे का भी बंद हो जाएगा। कर दूँ?", i)
            "hvac.rear_climate.on" -> if (cl.on) say("The back shares the front's climate: it's on at ${cl.driverTemp.fmt()} degrees.", "पीछे का क्लाइमेट आगे के साथ ही चलता है: अभी ${cl.driverTemp.fmt()} डिग्री पर चालू है।", Kind.ANSWER, intent = i, screen = "climate")
                else done(car.setClimateOn(true), "Climate on at ${cl.driverTemp.fmt()} degrees, front and back.", "आगे और पीछे क्लाइमेट चालू, ${cl.driverTemp.fmt()} डिग्री।", "climate", i, undoFn = restore)
            "hvac.temp.set" -> {
                val v = number(p)?.toFloat()
                if (v == null) { pending = Pending.Zone(p.copy(needsZone = false), ttl()); say("What temperature would you like?", "कितना तापमान चाहिए?", Kind.ASK, intent = i, expect = true) }
                // Two degrees, heard by an ear that isn't sure: more likely "twenty-three" than a wish. Asked, not turned into the coldest setting.
                else if (unsureHearing && v < 60f && (v < 14f || v > 30f)) { pending = Pending.Zone(p.copy(needsZone = false, quantities = emptyList()), ttl())
                    say("I can do 15 to 28 degrees. What would you like?", "मैं 15 से 28 डिग्री तक कर सकती हूँ। कितना रखूँ?", Kind.ASK, intent = i, expect = true) }
                else temp(p.zone, if (v >= 60f) (v - 32f) * 5f / 9f else v)
            }
            "hvac.relative.warmer" -> temp(p.zone ?: "all", (if (p.zone == "passenger") cl.passengerTemp else cl.driverTemp) + by(p))
            "hvac.relative.cooler" -> temp(p.zone ?: "all", (if (p.zone == "passenger") cl.passengerTemp else cl.driverTemp) - by(p))
            // "AC on low": the fan is what makes it low; the temperature stays.
            "hvac.ac.set" -> { val f = (number(p)?.roundToInt() ?: 2).coerceIn(1, com.gemai.gemcar.Climate.FAN_MAX); if (!cl.on) car.setClimateOn(true); if (c.comfort.maxAc) car.setMaxAc(false); car.setAc(true)
                val (w, h) = listOf("low" to "धीमा", "medium" to "मीडियम", "high" to "तेज़")[f - 1]
                done(car.setFan(f), "A/C on $w, fan $f.", "एसी $h, फैन $f पर।", "climate", i, undoFn = restore) }
            "hvac.ac.at" -> { val v = (number(p) ?: 22.0).toFloat(); val r = temp(p.zone, v); car.setAc(true)
                if (r.kind == Kind.ACTION) r.copy(en = "A/C on. " + r.en, hi = "एसी चालू। " + r.hi) else r }
            "hvac.fan.set" -> {
                val v = number(p)?.roundToInt()
                if (v == null && p.slots["on"] == "true") { if (cl.on && cl.fan > 0) say("The fan is already on, at ${cl.fan}.", "फैन पहले से चल रहा है, ${cl.fan} पर।", intent = i, screen = "climate")
                    else { car.setClimateOn(true); val f = cl.fan.coerceAtLeast(1); done(car.setFan(f), "Fan on, at $f.", "फैन चालू, $f पर।", "climate", i, undoFn = restore) } }
                else if (v == null) { pending = Pending.Zone(p.copy(needsZone = false), ttl()); say("Which fan speed, 1 to 3?", "फैन स्पीड कितनी, 1 से 3?", Kind.ASK, intent = i, expect = true) }
                else if (v <= 0) fanOff(i, restore)
                else { val f = v.coerceIn(0, com.gemai.gemcar.Climate.FAN_MAX); if (!cl.on && f > 0) car.setClimateOn(true)
                    done(car.setFan(f), if (f == 0) "Fan off." else "Fan speed $f." + if (v > f) " That's the maximum." else "", if (f == 0) "फैन बंद।" else "फैन स्पीड $f।" + if (v > f) " इससे तेज़ नहीं होता।" else "", "climate", i, undoFn = restore) }
            }
            "hvac.relative.fan_up" -> { if (!cl.on) car.setClimateOn(true); val f = (cl.fan + 1).coerceAtMost(com.gemai.gemcar.Climate.FAN_MAX)
                done(car.setFan(f), if (f == cl.fan) "Fan is already at maximum." else "Fan up to $f.", "फैन $f पर।", "climate", i, undoFn = restore) }
            "hvac.relative.fan_down" -> if (cl.on && cl.fan <= 1) say("The fan is already at its lowest. Say \"fan off\" to stop it.", "फैन पहले से सबसे धीमा है। रोकने के लिए \"फैन बंद करो\" कहिए।", intent = i, screen = "climate") else { val f = (cl.fan - 1).coerceAtLeast(1); done(car.setFan(f), if (f == 0) "Fan off." else "Fan down to $f.", if (f == 0) "फैन बंद।" else "फैन $f पर।", "climate", i, undoFn = restore) }
            "hvac.ac.on" -> if (cl.on && cl.ac && p.zone != "start" && !SWITCH_ON.containsMatchIn(Text.fold(p.text))) vehicle(p.copy(intent = "comfort.hot", quantities = emptyList())) else { if (!cl.on) car.setClimateOn(true); done(car.setAc(true), "A/C on.", "एसी चालू।", "climate", i, undoFn = restore) }
            "hvac.ac.off" -> done(car.setAc(false), "A/C off. The fan keeps running.", "एसी बंद, फैन चलता रहेगा।", "climate", i, undoFn = restore)
            "hvac.climate.on", "hvac.heater.on" -> {
                val r = done(car.setClimateOn(true), "Climate on at ${cl.driverTemp.fmt()} degrees.", "क्लाइमेट चालू, ${cl.driverTemp.fmt()} डिग्री।", "climate", i, undoFn = restore)
                if (i == "hvac.heater.on") { car.setAc(false); temp("all", maxOf(cl.driverTemp, 24f)) } else r
            }
            "hvac.climate.off", "hvac.heater.off" -> done(car.setClimateOn(false), if (i == "hvac.heater.off") "Heating off." else "Climate off.", if (i == "hvac.heater.off") "हीटर बंद।" else "क्लाइमेट बंद।", "climate", i, undoFn = restore)
            "hvac.recirc.on" -> done(car.setRecirculate(true), "Recirculation on. Good for dust and traffic fumes.", "रीसर्कुलेशन चालू। धूल और धुएँ में अच्छा रहता है।", "climate", i, undoFn = { car.setRecirculate(false) })
            "hvac.recirc.off", "hvac.mode.fresh" -> done(car.setRecirculate(false), "Fresh air on.", "बाहर की ताज़ी हवा चालू।", "climate", i, undoFn = { car.setRecirculate(true) })
            "hvac.front_defrost.on", "hvac.mode.glass" -> { if (!cl.on) car.setClimateOn(true); done(car.setFrontDefrost(true), "Front defrost on: maximum air to the windscreen with A/C to dry it.", "फ्रंट डिफ्रॉस्ट चालू: एसी के साथ पूरी हवा सामने के शीशे पर।", "climate", i, undoFn = { car.setFrontDefrost(false) }) }
            "hvac.front_defrost.off" -> done(car.setFrontDefrost(false), "Front defrost off.", "फ्रंट डिफ्रॉस्ट बंद।", "climate", i, undoFn = { car.setFrontDefrost(true) })
            "hvac.rear_defrost.on" -> done(car.setRearDefrost(true), "Rear defrost on; it switches off after 15 minutes.", "रियर डिफ्रॉस्ट चालू, 15 मिनट बाद अपने आप बंद हो जाएगा।", "climate", i, undoFn = { car.setRearDefrost(false) })
            "hvac.rear_defrost.off" -> done(car.setRearDefrost(false), "Rear defrost off.", "रियर डिफ्रॉस्ट बंद।", "climate", i, undoFn = { car.setRearDefrost(true) })
            "hvac.auto.on" -> { if (!cl.on) car.setClimateOn(true); done(car.setClimateAuto(true), "Climate on auto.", "क्लाइमेट ऑटो पर।", "climate", i, undoFn = { car.setClimateAuto(false) }) }
            "hvac.auto.off" -> done(car.setClimateAuto(false), "Auto climate off.", "ऑटो क्लाइमेट बंद।", "climate", i, undoFn = { car.setClimateAuto(true) })
            "hvac.mode.max_cool" -> { if (!cl.on) car.setClimateOn(true); done(car.setMaxAc(true), "Max A/C: coldest setting, high fan and recirculation.", "मैक्स एसी चालू: सबसे ठंडा, तेज़ पंखा और रीसर्कुलेशन।", "climate", i, undoFn = { car.setMaxAc(false) }) }
            "hvac.mode.max_heat" -> { car.setClimateOn(true); car.setAc(false); car.setFan(com.gemai.gemcar.Climate.FAN_MAX); temp("all", com.gemai.gemcar.Climate.TEMP_MAX).copy(en = "Maximum heat.", hi = "पूरी हीटिंग चालू।") }
            "hvac.sync.on" -> done(car.setTempSync(true), "Passenger side now follows the driver's temperature.", "पैसेंजर साइड ड्राइवर के तापमान पर।", "climate", i, undoFn = { car.setTempSync(false) })
            "hvac.sync.off" -> done(car.setTempSync(false), "Sync off; each side has its own temperature.", "सिंक बंद: दोनों तरफ़ का तापमान अलग रहेगा।", "climate", i, undoFn = { car.setTempSync(true) })
            "hvac.mode.face" -> done(car.setAirflow(true, false, false), "Air to the face.", "हवा चेहरे की तरफ़।", "climate", i)
            "hvac.mode.feet" -> done(car.setAirflow(false, true, false), "Air to the feet.", "हवा पैरों की तरफ़।", "climate", i)
            "hvac.mode.mixed" -> done(car.setAirflow(true, true, false), "Air to the face and feet.", "हवा चेहरे और पैरों की तरफ़।", "climate", i)
            "hvac.vent.set" -> if (plain) notHere("The vents are aimed by hand. I can send the air to the face, the feet or the windscreen.", "वेंट की दिशा हाथ से बदलती है। मैं हवा चेहरे, पैरों या शीशे पर भेज सकती हूँ।", i) else say("Use the vent sliders on the climate screen to aim the air.", "हवा की दिशा क्लाइमेट स्क्रीन पर स्लाइडर से बदलिए।", intent = i, screen = "climate")
            else -> cant(p)
        }
    }

    private val REAR_SEATS = Regex(Text.pattern("\\b(?:rear|back) (?:row |bench )?seats?\\b|\\bseats? (?:in|at) the (?:back|rear)\\b|\\b(?:pee?che|pichh?l[aei]|pichh?e)(?: ki| wal[aei]| ke| ka)? (?:dono )?seat|(?:पीछे (?:की|वाली)|पिछली) (?:दोनों )?सीट"), RegexOption.IGNORE_CASE)
    private fun seats(p: Parse): Reply {
        val i = p.intent; val c = s; val cf = c.comfort
        // "Turn off the seat ventilation", and only the passenger's is on: that one is meant.
        if ((i == "seat.vent.off" || i == "seat.heat.off") && (p.zone == null || p.zone == "driver") && nlu.mentionOf(Normalizer.normalize(p.text).tokens) == null && !Regex("(?i)\\b(?:my|meri|mera)\\b|मेरी").containsMatchIn(p.text)) {
            val on = if (i == "seat.vent.off") cf.ventDriver to cf.ventPassenger else cf.heatDriver to cf.heatPassenger
            if (on.first == 0 && on.second > 0) return seats(p.copy(zone = "passenger"))
        }
        val zone = p.zone ?: "driver"
        val front = zone == "driver" || zone == "passenger"
        val z = if (zone == "passenger") Zone.PASSENGER else Zone.DRIVER
        val who = when (zone) { "driver" -> "Driver" to "ड्राइवर"; "passenger" -> "Passenger" to "पैसेंजर"; "rear_left" -> "Rear left" to "पीछे बाईं"; "rear_right" -> "Rear right" to "पीछे दाईं"; else -> "Seat" to "सीट" }
        fun level(def: Int, max: Int) = (number(p)?.roundToInt() ?: def).coerceIn(0, max)
        return when {
            i.startsWith("seat.heat.") -> {
                val max = if (front) 3 else if (env.has("seat_heat_rear_levels")) 3 else 0
                if (max == 0) return lacks("heated rear seats", "पीछे की गरम सीटें", i)
                val rearSaid = p.zone.let { it == "rear" || it == "rear_all" } || (p.zone == null || p.zone == "driver") && REAR_SEATS.containsMatchIn(Text.fold(p.text))
                if (rearSaid) { if (!env.has("seat_heat_rear_levels")) return lacks("heated rear seats", "पीछे की गरम सीटें", i)
                    val l = if (i.endsWith("off")) 0 else level(2, 3); val was = cf.heatRear
                    val o = listOf(0, 2).map { car.setRearSeatHeat(it, l) }.firstOrNull { it is Outcome.Refused } ?: Outcome.Done
                    return done(o, if (l == 0) "Rear seat heating off." else "Rear seat heating on level $l, both sides.", if (l == 0) "पीछे की सीट हीटिंग बंद।" else "पीछे की दोनों सीटों की हीटिंग $l पर।", "seats", i, undoFn = { listOf(0, 2).map { car.setRearSeatHeat(it, was[it]) }.last() }) }
                val l = if (i.endsWith("off")) 0 else level(if (i.endsWith("on")) 2 else 2, max)
                val prev = if (front) cf.heat(z) else cf.heatRear[if (zone == "rear_left") 0 else 2]
                val o = if (front) car.setSeatHeat(z, l) else car.setRearSeatHeat(if (zone == "rear_left") 0 else 2, l)
                done(o, if (l == 0) "${who.first} seat heating off." else "${who.first} seat heating on level $l.", if (l == 0) "${who.second} सीट हीटिंग बंद।" else "${who.second} सीट हीटिंग लेवल $l पर।", "cabin", i,
                    undoFn = { if (front) car.setSeatHeat(z, prev) else car.setRearSeatHeat(if (zone == "rear_left") 0 else 2, prev) })
            }
            i.startsWith("seat.vent.") -> {
                if (!front || !env.has("seat_vent_front_levels")) return lacks(if (front) "ventilated seats" else "ventilated rear seats", "हवादार सीटें", i)
                val l = if (i.endsWith("off")) 0 else level(2, 3)
                val prev = cf.vent(z)
                done(car.setSeatVentilation(z, l), if (l == 0) "${who.first} seat ventilation off." else "${who.first} seat ventilation on level $l.", if (l == 0) "${who.second} सीट वेंटिलेशन बंद।" else "${who.second} सीट वेंटिलेशन लेवल $l पर।", "cabin", i, undoFn = { car.setSeatVentilation(z, prev) })
            }
            i.startsWith("seat.massage.") -> lacks("seat massage", "सीट मसाज", i)
            i == "steering.heat.on" -> if (!env.has("steering_heat")) lacks("a heated steering wheel", "गरम स्टीयरिंग", i)
                else done(car.setSteeringHeat(true), "Steering wheel heating on. It takes about three minutes to warm up.", "स्टीयरिंग हीटिंग चालू। गरम होने में क़रीब तीन मिनट लगेंगे।", "cabin", i, undoFn = { car.setSteeringHeat(false) })
            i == "steering.heat.off" -> done(car.setSteeringHeat(false), "Steering wheel heating off.", "स्टीयरिंग हीटिंग बंद।", "cabin", i, undoFn = { car.setSteeringHeat(true) })
            i.startsWith("steering.") && plain -> notHere("The steering wheel is set with the lever under it, while the car stands.", "स्टीयरिंग उसके नीचे वाले लीवर से सेट होता है, गाड़ी खड़ी होने पर।", i)
            i.startsWith("steering.") -> notHere("Steering wheel position is set in Settings, Controls.", "स्टीयरिंग की पोज़िशन सेटिंग्स में बदलिए।", i)
            i == "seat.memory.recall" -> { val slot = (number(p)?.roundToInt() ?: 1).coerceIn(1, 3)
                if (cf.memory.getOrNull(slot - 1) == null) say("Memory $slot is empty. Say \"save seat to memory $slot\" first.", "मेमोरी $slot खाली है। पहले कहिए \"सीट मेमोरी $slot में सेव करो\"।", Kind.REFUSED, intent = i, screen = "seats")
                else done(car.recallSeatMemory(slot - 1), "Moving to seat memory $slot.", "सीट मेमोरी $slot पर ले जा रही हूँ।", "seats", i) }
            i == "seat.memory.save" -> { val slot = (number(p)?.roundToInt() ?: 1).coerceIn(1, 3)
                done(car.saveSeatMemory(slot - 1), "Saved your seat position to memory $slot.", "सीट पोज़िशन मेमोरी $slot में सेव कर दी।", "seats", i) }
            i == "seat.memory.easy_entry" -> { val want = !Regex("\\b(?:off|band|bandh|disable|deactivate|stop|no|don'?t|mat|hata\\w*)\\b|बंद|मत|हटा").containsMatchIn(Text.fold(p.text))
                done(car.setEasyEntry(want), if (want) "Easy entry on. Your seat moves back when you park and open the door." else "Easy entry off.", if (want) "ईज़ी एंट्री चालू: पार्क करके दरवाज़ा खोलने पर सीट पीछे हो जाएगी।" else "ईज़ी एंट्री बंद।", "seats", i, undoFn = { car.setEasyEntry(!want) }) }
            i == "seat.forward" || i == "seat.back" || i == "seat.slide.set" -> {
                if (z == com.gemai.gemcar.Zone.DRIVER && c.speedKmh > 0) return say("I won't move the driver's seat while the car is moving. I can do it once you've stopped.", "गाड़ी चलते समय ड्राइवर सीट नहीं खिसकाऊँगी। रुकने पर कर दूँगी।", Kind.REFUSED, intent = i, screen = "seats")
                if (!front) return notHere("Rear seats fold but don't slide.", "पीछे की सीटें खिसकती नहीं हैं।", i)
                val now = c.seats.position(z)
                if (i == "seat.slide.set" && kotlin.math.abs(((percent(p) ?: 50.0) / 50.0 - 1).toFloat() - now) < .02f) return say("The seat is already there.", "सीट पहले से वहीं है।", intent = i, screen = "seats")
                val to = if (i == "seat.slide.set") ((percent(p) ?: 50.0) / 50.0 - 1).toFloat() else now + if (i == "seat.forward") .3f else -.3f
                val v = to.coerceIn(com.gemai.gemcar.Seats.POSITION_MIN, com.gemai.gemcar.Seats.POSITION_MAX)
                done(car.setSeat(z, position = v), "${who.first} seat ${if (v > now) "forward" else "back"}.", "${who.second} सीट ${if (v > now) "आगे" else "पीछे"} कर दी।", "seats", i, undoFn = { car.setSeat(z, position = now) })
            }
            i == "seat.recline_more" || i == "seat.upright" || i == "seat.recline.set" -> {
                if (z == com.gemai.gemcar.Zone.DRIVER && c.speedKmh > 0) return say("I won't move the driver's backrest while the car is moving.", "गाड़ी चलते समय ड्राइवर की सीट पीछे नहीं करूँगी।", Kind.REFUSED, intent = i, screen = "seats")
                if (!front) return notHere("The rear backrests don't recline.", "पीछे की सीट पीछे नहीं झुकती।", i)
                val now = c.seats.recline(z)
                // "Set the backrest to 15 degrees": to that angle, as far as it goes; 0 is upright.
                p.quantities.firstOrNull { it.unit != "percent" }?.value?.takeIf { i == "seat.recline.set" }?.let { asked ->
                    val most = Math.toDegrees(com.gemai.gemcar.Seats.RECLINE_MAX.toDouble()).toInt(); val d = asked.roundToInt().coerceIn(0, most); val v = Math.toRadians(d.toDouble()).toFloat()
                    val more = if (asked > most) "The backrest goes back $most degrees at most. " to "पीठ ज़्यादा से ज़्यादा $most डिग्री पीछे जाती है। " else "" to ""
                    if (kotlin.math.abs(v - now) < .01f) return say(more.first + "The ${who.first.lowercase()}'s backrest is already at $d degrees.", more.second + "${who.second} सीट की पीठ पहले से $d डिग्री पर है।", intent = i, screen = "seats")
                    return done(car.setSeat(z, recline = v), more.first + "${who.first} backrest set to $d degrees.", more.second + "${who.second} सीट की पीठ $d डिग्री पर कर दी।", "seats", i, undoFn = { car.setSeat(z, recline = now) })
                }
                val to = if (i == "seat.upright") 0f else now + .1f
                val v = to.coerceIn(com.gemai.gemcar.Seats.RECLINE_MIN, com.gemai.gemcar.Seats.RECLINE_MAX)
                done(car.setSeat(z, recline = v), if (i == "seat.upright") "${who.first} backrest upright." else "${who.first} backrest reclined a little.", if (i == "seat.upright") "${who.second} सीट सीधी कर दी।" else "${who.second} सीट थोड़ी पीछे झुका दी।", "seats", i, undoFn = { car.setSeat(z, recline = now) })
            }
            front && env.has("seat_height") && (i == "seat.raise" || i == "seat.lower" || i == "seat.height.set") -> {
                if (z == Zone.DRIVER && c.speedKmh > 0) return say("I won't move the driver's seat while the car is moving. I can do it once you've stopped.", "गाड़ी चलते समय ड्राइवर सीट नहीं हिलाऊँगी। रुकने पर कर दूँगी।", Kind.REFUSED, intent = i, screen = "seats")
                val now = c.seats.height(z); val asked = p.quantities.firstOrNull { it.unit == "percent" || it.unit == null }?.value?.takeIf { i == "seat.height.set" }
                if (i == "seat.height.set" && asked == null) { pending = Pending.Zone(p, ttl()); return say("How high, from 0 to 100 percent?", "कितनी ऊँचाई, 0 से 100 प्रतिशत?", Kind.ASK, intent = i, expect = true) }
                val v = (if (asked != null) (asked / 100).toFloat() else if (i == "seat.raise") now + .2f else now - .2f).coerceIn(0f, 1f); val pct = (v * 100).roundToInt()
                if (kotlin.math.abs(v - now) < .01f) say(if (asked != null) "The seat is already at $pct%." else "The ${who.first.lowercase()}'s seat is already as ${if (i == "seat.raise") "high" else "low"} as it goes.",
                    if (asked != null) "सीट पहले से $pct% पर है।" else "${who.second} सीट पहले से सबसे ${if (i == "seat.raise") "ऊपर" else "नीचे"} है।", intent = i, screen = "seats")
                else done(car.setSeatHeight(z, v), if (asked != null) "${who.first} seat height set to $pct%." else "${who.first} seat ${if (v > now) "up" else "down"}.", if (asked != null) "${who.second} सीट की ऊँचाई $pct% कर दी।" else "${who.second} सीट ${if (v > now) "ऊपर" else "नीचे"} कर दी।", "seats", i, undoFn = { car.setSeatHeight(z, now) })
            }
            i == "seat.raise" || i == "seat.lower" || i == "seat.height.set" || i == "seat.tilt.set" || i == "seat.lumbar.set" || i == "seat.headrest.set" ->
                notHere("That adjustment is on the seat controls on the side of the cushion.", "यह एडजस्टमेंट सीट के साइड वाले बटन से होता है।", i)
            i == "seat.fold" || i == "seat.unfold" -> notHere("The rear seats fold by hand with the release on top of each backrest.", "पीछे की सीटें बैकरेस्ट के ऊपर वाले लीवर से हाथ से मुड़ती हैं।", i)
            else -> cant(p)
        }
    }

    // ================================================================== live state answers
    private val SPECIFIED = Regex("status\\.(?:tpms|brake_\\w+|battery12|service_due|abs|esc|airbag|parking_brake)\\.get|ice\\..+|ev\\.(?:capacity|limit|connector|soh|soc|range).*|washer\\..+|hvac\\.filter\\.get")
    private fun state(p: Parse, raw: String, tokens: List<String>): Reply {
        val i = p.intent; val c = s
        fun ans(en: String, hi: String, screen: String? = null) = say(en, hi, Kind.ANSWER, Tier.STATE, i, screen)
        // Spec questions ("which brake fluid", "what tyre pressure should I use") belong to the manual, not the sensors.
        val spec = p.source != "reading" && SPECIFIED.matches(i) && SPEC_WORDS.any { it in Text.fold(raw).split(' ') }
        if (spec) manualReply(raw, tokens)?.let { return it }
        val pct = c.energy.batteryPct.roundToInt()
        if (env.powertrain == "EV" && i in ICE_TO_EV) return state(p.copy(intent = ICE_TO_EV.getValue(i)), raw, tokens)
        if (i == "ice.economy.get" && env.powertrain != "EV") env.manual.answer("fuel economy combined consumption")?.spoken?.let { Regex("([\\d.]+) km/L").find(it) }?.groupValues?.get(1)?.let { k -> return ans("On average about $k km to the litre.", "औसतन एक लीटर में क़रीब $k किलोमीटर।", "energy") }
        if (env.powertrain != "EV" && (i in ICE_TO_EV || i == "ev.soc.get" || i == "ev.range.get" || i == "ev.energy.get")) return fuel()
        if (env.powertrain != "EV" && i.startsWith("ev.") && i != "ev.12v.get") return say("This ${env.vehicleCode} ${if (env.powertrain == "HEV") "is a hybrid you fill with petrol" else "runs on petrol"}, so there's nothing to charge and no reading for that.",
            "यह ${env.vehicleCode} पेट्रोल से चलती है, इसमें चार्जिंग वाली बैटरी नहीं है।", Kind.UNSUPPORTED, intent = i)
        fun shut(open: Boolean, en: String, hi: String, she: Boolean = false) = ans("The $en is ${if (open) "open" else "closed"}.", "$hi ${if (open) (if (she) "खुली" else "खुला") else "बंद"} है।", "car")
        when (i) {
            "status.battery_light.get" -> return ans("The red battery light means the 12 volt battery isn't being charged. Switch off what you don't need and get to a workshop soon. Don't switch the car off on the way: it may not start again.", "लाल बैटरी की लाइट का मतलब है कि 12 वोल्ट की बैटरी चार्ज नहीं हो रही। जो ज़रूरी न हो वह बंद कर दीजिए और जल्द वर्कशॉप जाइए। रास्ते में गाड़ी बंद मत कीजिए, शायद दोबारा चालू न हो।")
            "body.sunroof.get" -> return if (env.has("sunroof")) shut(c.body.sunroofOpen, "sunroof", "सनरूफ", true) else lacks("a sunroof", "सनरूफ", i)
            "body.hood.get" -> return if (env.has("bonnet") && !env.has("frunk")) shut(c.body.bonnetOpen, "bonnet", "बोनट") else if (env.has("frunk")) shut(c.body.frunkOpen, frontBoot, "आगे की डिक्की", true) else lacks("a bonnet sensor", "बोनट का सेंसर", i)
            "body.frunk.get" -> return if (env.has("frunk")) shut(c.body.frunkOpen, frontBoot, "आगे की डिक्की", true) else lacks("a $frontBoot", "आगे की डिक्की", i)
            "body.fuel_flap.get", "ice.fuel_cap.get" -> if (env.powertrain == "EV") return lacks("a fuel flap", "पेट्रोल का ढक्कन", i) else if (env.has("fuel_flap")) return shut(c.body.fuelFlapOpen, "fuel flap", "पेट्रोल का ढक्कन")
            "body.charge_flap.get" -> return if (!env.has("charge_port")) lacks("a charge port", "चार्ज पोर्ट", i) else if (c.energy.plugged) ans("The charge port is open, with the cable in.", "चार्ज पोर्ट खुला है, केबल लगी है।", "energy") else shut(c.body.chargePortOpen, "charge port", "चार्ज पोर्ट")
            "ice.fuel_used.get" -> if (env.powertrain == "PET") env.manual.answer("fuel economy combined consumption")?.spoken?.let { Regex("([\\d.]+) km/L").find(it) }?.groupValues?.get(1)?.toFloatOrNull()?.let { k -> val l = "%.1f".format(Locale.US, c.trip.km / k); val d = "%.1f".format(Locale.US, c.trip.km)
                return ans(if (c.trip.km < .1f) "We haven't driven yet on this trip, so 0 litres." else "About $l litres on this trip, for $d kilometres.", if (c.trip.km < .1f) "इस ट्रिप में अभी गाड़ी चली नहीं है, तो 0 लीटर।" else "इस ट्रिप में लगभग $l लीटर, $d किलोमीटर के लिए।", "energy") }
        }
        return when (i) {
            "ev.soc.get", "ev.range.get", "ev.energy.get" -> if (env.powertrain == "EV")
                ans("Battery is at $pct%, about ${c.energy.rangeKm} km of range." + if (pct <= 20) " I'd plan a charge soon." else "", "बैटरी $pct% है, लगभग ${c.energy.rangeKm} किलोमीटर की रेंज।", "energy")
                else powertrainMismatch(i)
            "ev.charging.get", "ev.charge_power.get" -> when {
                c.energy.charging -> ans("Charging at ${c.energy.chargeKw.roundToInt()} kW, now $pct%, up to ${c.energy.chargeLimit}%.", "${c.energy.chargeKw.roundToInt()} kW पर चार्ज हो रही है, अभी $pct%।", "energy")
                c.energy.plugged -> ans("Plugged in but not charging. Battery is at $pct%, limit ${c.energy.chargeLimit}%.", "प्लग लगा है पर चार्ज नहीं हो रही। बैटरी $pct%।", "energy")
                else -> ans("Not plugged in. Battery is at $pct%.", "प्लग नहीं लगा है। बैटरी $pct% है।", "energy")
            }
            "cng.source.get" -> ans("This ${env.vehicleCode} ${when (env.powertrain) { "EV" -> "is fully electric"; "HEV" -> "is a hybrid: petrol and an electric motor"; else -> "runs on petrol" }}.", "यह ${env.vehicleCode} ${when (env.powertrain) { "EV" -> "पूरी तरह इलेक्ट्रिक है"; "HEV" -> "हाइब्रिड है: पेट्रोल और इलेक्ट्रिक मोटर"; else -> "पेट्रोल से चलती है" }}।", "car")
            "ev.limit.get" -> ans("Charge limit is ${c.energy.chargeLimit}%.", "चार्ज लिमिट ${c.energy.chargeLimit}% है।", "energy")
            "status.tpms.get" -> {
                val t = c.tyres
                val all = "front left ${t.fl}, front right ${t.fr}, rear left ${t.rl}, rear right ${t.rr} bar"
                val explicit = listOf("front", "rear", "left", "right", "aage", "peeche", "आगे", "पीछे").any { it in Text.fold(raw) }
                val one = if (!explicit) null else when (p.zone) { "fl" -> "Front left is ${t.fl} bar."; "fr" -> "Front right is ${t.fr} bar."; "rl" -> "Rear left is ${t.rl} bar."; "rr" -> "Rear right is ${t.rr} bar."; else -> null }
                ans((one ?: "Tyre pressures: $all.") + if (t.low) " One tyre is low, please check it." else " All within range.",
                    "टायर प्रेशर: आगे बाएँ ${t.fl}, आगे दाएँ ${t.fr}, पीछे बाएँ ${t.rl}, पीछे दाएँ ${t.rr} बार।" + if (t.low) " एक टायर में हवा कम है।" else " सब ठीक है।", "car")
            }
            "window.status.get" -> {
                val open = WindowPos.entries.filter { c.windows.of(it) > 0f }
                if (open.isEmpty()) ans("All windows are closed.", "सभी खिड़कियाँ बंद हैं।", "cabin")
                else ans("Open: " + open.joinToString { "${WIN_EN[it]} ${(c.windows.of(it) * 100).roundToInt()}%" } + ".", "खुली हैं: " + open.joinToString { "${WIN_HI[it]} ${(c.windows.of(it) * 100).roundToInt()}%" } + "।", "cabin")
            }
            "body.door.get" -> doorStatus()
            "security.key.get" -> manualReply("phone key does not work", emptyList())?.copy(hi = "फ़ोन की के लिए ब्लूटूथ चालू रखिए और Gem ऐप चलने दीजिए। फिर भी न चले तो दरवाज़े के पास की-कार्ड लगाइए।") ?: ans("Check that Bluetooth is on for your phone key.", "फ़ोन की के लिए ब्लूटूथ चालू रखिए।")
            "body.lock.get" -> ans(if (c.body.locked) "The car is locked." else "The car is unlocked.", if (c.body.locked) "गाड़ी लॉक है।" else "गाड़ी अनलॉक है।", "car")
            "body.trunk.get" -> ans("The boot is ${if (c.body.trunkOpen) "open" else "closed"}" + if (env.has("frunk")) " and the $frontBoot is ${if (c.body.frunkOpen) "open" else "closed"}." else ".",
                "डिक्की ${if (c.body.trunkOpen) "खुली" else "बंद"} है" + if (env.has("frunk")) " और आगे की डिक्की ${if (c.body.frunkOpen) "खुली" else "बंद"} है।" else "।", "car")
            "hvac.fan.get" -> ans(if (c.climate.on) "Fan is at ${c.climate.fan}." else "Climate is off.", if (c.climate.on) "फैन ${c.climate.fan} पर है।" else "क्लाइमेट बंद है।", "climate")
            "hvac.ac.get" -> ans("The A/C is ${if (c.climate.on && c.climate.ac) "on" else "off"}" + (if (c.climate.on) ", set to ${c.climate.driverTemp.fmt()} degrees with the fan at ${c.climate.fan}" else ", climate is off") +
                (if (c.climate.recirculate) ", recirculating" else "") + (if (c.climate.frontDefrost) ", front defrost on" else "") + ".",
                "एसी ${if (c.climate.on && c.climate.ac) "चालू" else "बंद"} है" + (if (c.climate.on) ", तापमान ${c.climate.driverTemp.fmt()} डिग्री, फैन ${c.climate.fan}" else "") + "।", "climate")
            "status.summary" -> ans("Here's the car: ${if (c.body.locked) "locked" else "unlocked"}, ${if (c.windows.anyOpen) "some windows open" else "windows closed"}, " +
                "A/C ${if (c.climate.on && c.climate.ac) "on at ${c.climate.driverTemp.fmt()} degrees" else "off"}, ${if (env.powertrain == "EV") "battery" else "fuel"} ${c.energy.batteryPct.roundToInt()}%. Tell me what to change.",
                "गाड़ी ${if (c.body.locked) "लॉक" else "अनलॉक"} है, एसी ${if (c.climate.on && c.climate.ac) "चालू" else "बंद"}, ${if (env.powertrain == "EV") "बैटरी" else "फ्यूल"} ${c.energy.batteryPct.roundToInt()}%। बताइए क्या बदलूँ।", "car")
            "media.now_playing" -> return media(p, raw)
            "hvac.actual_temp.get" -> ans("It's ${c.cabinTemp.roundToInt()} degrees inside" + if (c.climate.on) ", set to ${c.climate.driverTemp.fmt()}." else ".", "अंदर ${c.cabinTemp.roundToInt()} डिग्री है" + if (c.climate.on) ", सेटिंग ${c.climate.driverTemp.fmt()} डिग्री।" else "।", "climate")
            "hvac.outside_temp.get" -> ans("It's ${c.outsideTemp.roundToInt()} degrees outside.", "बाहर ${c.outsideTemp.roundToInt()} डिग्री है।")
            "hvac.air_quality.get" -> ans("Cabin air is good" + (if (c.climate.recirculate) ", and I'm recirculating it." else ", with fresh air coming in."), "केबिन की हवा अच्छी है, " + if (c.climate.recirculate) "अंदर की हवा फ़िल्टर होकर घूम रही है।" else "बाहर की ताज़ी हवा आ रही है।", "climate")
            "hvac.filter.get" -> ans("The cabin filter is replaced every 12 months or 15,000 km. I don't have a reading of its condition.", "केबिन फ़िल्टर हर 12 महीने या 15,000 किलोमीटर पर बदलता है। उसकी हालत की रीडिंग मेरे पास नहीं है।", "climate")
            "hvac.humidity.get" -> ans("I don't have a humidity reading. It's ${c.cabinTemp.roundToInt()} degrees inside.", "नमी की रीडिंग मेरे पास नहीं है। अंदर ${c.cabinTemp.roundToInt()} डिग्री है।", "climate")
            "status.warnings.get", "status.health.get", "status.dtc.get" -> if (c.warnings.isEmpty()) ans("Everything looks good: no warnings, tyres in range, ${if (env.powertrain == "EV") "battery" else "fuel"} at $pct%.", "सब ठीक है: कोई चेतावनी नहीं, टायर ठीक, ${if (env.powertrain == "EV") "बैटरी" else "ईंधन"} $pct%।", "car")
                else ans("I see: ${c.warnings.joinToString(", ").lowercase()}.", "चेतावनी: ${c.warnings.joinToString(", ")}।", "car")
            "status.seatbelt.get", "status.occupancy.get" -> {
                val n = c.comfort.occupied.count { it }
                ans(if (c.comfort.unbeltedOccupants) "Someone isn't wearing a seat belt. Please buckle up." else "$n on board, everyone is buckled up.",
                    if (c.comfort.unbeltedOccupants) "किसी ने सीट बेल्ट नहीं लगाई है।" else "सभी ने सीट बेल्ट लगाई है।", "cabin")
            }
            "status.gear.get" -> ans("You're in ${c.gear}.", "गियर ${c.gear} में है।")
            "status.speed.get" -> ans(if (c.speedKmh == 0) "We're stationary." else "${c.speedKmh} km/h.", if (c.speedKmh == 0) "गाड़ी रुकी हुई है।" else "${c.speedKmh} किलोमीटर प्रति घंटा।")
            "washer.level.get" -> ans("Washer fluid is at ${c.wipers.fluidPct}%.", "वॉशर फ्लूइड ${c.wipers.fluidPct}% है।")
            "light.status.get" -> ans(when (c.lights.headlights) { HeadlightMode.AUTO -> "Headlights are on auto"; HeadlightMode.ON -> "Headlights are on"; HeadlightMode.OFF -> "Headlights are off"; else -> "Parking lights are on" } + (if (c.lights.highBeam) ", high beam on" else "") + (if (c.lights.hazard) ", hazards on" else "") + ".", when (c.lights.headlights) { HeadlightMode.AUTO -> "हेडलाइट ऑटो पर है"; HeadlightMode.ON -> "हेडलाइट चालू है"; HeadlightMode.OFF -> "हेडलाइट बंद है"; else -> "पार्किंग लाइट चालू है" } + (if (c.lights.highBeam) ", हाई बीम भी" else "") + (if (c.lights.hazard) ", हैज़र्ड चालू" else "") + "।", "lights")
            "mirror.status.get" -> if (env.setting("foldMirrors") == true) ans("The mirrors are folded.", "मिरर मुड़े हुए हैं।") else ans("The mirrors are unfolded.", "मिरर खुले हैं।")
            "status.brake_fluid.get", "status.brake_pad.get", "status.abs.get", "status.esc.get", "status.airbag.get", "status.parking_brake.get", "status.battery12.get" -> {
                val (q, en, hi) = when (i) {
                    "status.brake_fluid.get" -> Triple("brake fluid", "Brake fluid level is normal, no brake warnings.", "ब्रेक फ्लूइड ठीक है, कोई चेतावनी नहीं।")
                    "status.brake_pad.get" -> Triple("pad minimum friction thickness", "No pad wear warning.", "ब्रेक पैड की कोई चेतावनी नहीं।")
                    "status.abs.get", "status.esc.get" -> Triple("brake system overview electronic aids", "ABS and stability control are working, no faults.", "एबीएस और स्टेबिलिटी कंट्रोल ठीक हैं।")
                    "status.airbag.get" -> Triple("airbags", "Airbag system is ready, no faults.", "एयरबैग सिस्टम तैयार है।")
                    "status.parking_brake.get" -> Triple("parking brake auto hold", if (c.gear.name == "P") "Parking brake is applied." else "Parking brake is released.", if (c.gear.name == "P") "पार्किंग ब्रेक लगा है।" else "पार्किंग ब्रेक हटा है।")
                    else -> Triple("12 v battery", "12-volt battery is healthy.", "12 वोल्ट बैटरी ठीक है।")
                }
                val extra = env.manual.answer(q)?.lines?.firstOrNull()?.let { l -> " " + ManualAnswer(env.manual.topics[0], listOf(l), 0).spoken } ?: ""
                ans(en + extra, hi, "car")
            }
            "status.service_due.get" -> nextService() ?: manualReply("maintenance schedule", emptyList()) ?: ans("No service is due yet.", "अभी कोई सर्विस बाकी नहीं है।")
            "status.manual.get" -> { pending = Pending.ManualAsk(null, ttl())
                say("Here's the ${env.vehicleCode} manual. What would you like to know? For example, what brake fluid it needs.", "मैनुअल खोल दिया। क्या जानना है? जैसे, कौन सा ब्रेक फ्लूइड डालना है।", Kind.ASK, Tier.STATE, i, "manual:", expect = true) }
            "status.drive_mode.get" -> ans("Drive mode is Standard.", "ड्राइव मोड स्टैंडर्ड है।")
            "status.trip_a.get" -> ans("Trip A is 132 km.", "ट्रिप ए 132 किलोमीटर है।")
            "status.trip_b.get" -> ans("I only have trip A here: 132 km.", "मेरे पास सिर्फ़ ट्रिप ए है: 132 किलोमीटर।")
            "status.trip_time.get" -> ans("I don't have the driving time, but trip A is 132 km.", "कितनी देर से चल रही है यह मेरे पास नहीं है, पर ट्रिप ए 132 किलोमीटर है।")
            "status.odometer.get" -> ans("Odometer reads ${km(ODOMETER)} km. Trip A is 132 km.", "ओडोमीटर ${km(ODOMETER)} किलोमीटर है। ट्रिप ए 132 किलोमीटर है।")
            "status.software.get", "status.ota.get" -> ans("Software is up to date.", "सॉफ़्टवेयर अपडेटेड है।", "settings")
            "status.vin.get" -> manualReply("vin identification", emptyList())?.copy(hi = "गाड़ी की पहचान संख्या विंडस्क्रीन के नीचे वाले कोने में दिखती है, और सेटिंग्स के सर्विस पेज में भी है।") ?: ans("The VIN is in Settings, Software.", "VIN सेटिंग्स में है।")
            "status.trailer.get" -> ans("No trailer connected.", "कोई ट्रेलर नहीं जुड़ा है।")
            "ev.12v.get" -> state(p.copy(intent = "status.battery12.get"), raw, tokens)
            "ev.connector.get" -> { val kind = env.manual.answer("charging connector")?.spoken?.let { Regex("\\bCCS2\\b|\\bType 2\\b").find(it)?.value } ?: "CCS2"
                ans((if (c.energy.plugged) "The charging cable is plugged in." else "The charging cable isn't plugged in.") + " The connector is $kind.", (if (c.energy.plugged) "चार्जिंग केबल लगी है।" else "चार्जिंग केबल नहीं लगी है।") + " कनेक्टर $kind है।", "energy") }
            "ev.capacity.get" -> (manualReply("high voltage battery capacity", emptyList()) ?: return noReading(p)).let { r ->
                val g = Regex("([\\d.]+) kWh gross").find(r.en)?.groupValues?.get(1)?.removeSuffix(".0"); val u = Regex("([\\d.]+) kWh usable").find(r.en)?.groupValues?.get(1)?.removeSuffix(".0")
                if (g != null && u != null) r.copy(hi = "बैटरी की क्षमता $g किलोवाट घंटे है, जिसमें से $u इस्तेमाल होते हैं।") else r }
            "ice.oil_level.get" -> if (env.powertrain == "EV") powertrainMismatch(i) else ans("I don't have a live oil reading. Check the dipstick every 2,000 km, on level ground, 5 minutes after switching off.", "ऑयल लेवल की लाइव रीडिंग मेरे पास नहीं है। हर 2,000 किलोमीटर पर, समतल जगह, इंजन बंद करने के 5 मिनट बाद डिपस्टिक से देखिए।")
            "ice.oil_life.get" -> if (env.powertrain == "EV") powertrainMismatch(i) else (env.manual.answer("engine oil capacity")?.spoken?.let { Regex("Every ([\\d,]+) km or (\\d+) year").find(it) } ?: return noReading(p)).let { m -> val (k, y) = m.destructured
                ans("The engine oil is due every $k km or $y year. I don't have a reading of its condition.", "इंजन ऑयल हर $k किलोमीटर या $y साल में बदलता है। उसकी हालत की रीडिंग मेरे पास नहीं है।") }
            "ice.fuel_type.get" -> if (env.powertrain == "EV") powertrainMismatch(i) else (env.manual.answer("which fuel octane")?.spoken?.let { Regex("(\\d\\d) RON").find(it) } ?: return noReading(p)).let { m -> val e20 = "E20" in m.groups[0]!!.value || env.manual.answer("which fuel octane")!!.spoken.contains("E20")
                ans("Petrol, ${m.groupValues[1]} RON or higher" + (if (e20) "; E20 is fine too." else "."), "पेट्रोल, ${m.groupValues[1]} आरओएन या उससे ऊपर" + (if (e20) "। ई20 भी चलता है।" else "।")) }
            "ice.check_engine.get", "diesel.water.get", "diesel.def_quality.get", "hybrid.hybrid_warning.get" -> if (env.powertrain == "EV") powertrainMismatch(i) else state(p.copy(intent = "status.warnings.get"), raw, tokens)
            "ev.soh.get" -> ans("I don't have a health reading for this battery. " + (env.manual.answer("typical capacity loss")?.lines?.firstOrNull()?.let { ManualAnswer(env.manual.topics[0], listOf(it), 0).spoken } ?: ""), "इस बैटरी की हेल्थ रीडिंग मेरे पास नहीं है।", "energy")
            "ev.eta.get" -> if (!c.energy.charging) ans((if (c.energy.plugged) "Plugged in but not charging." + (c.energy.startAt?.let { " It starts at ${Volts.en(it)}." } ?: "") else "Not charging right now.") + " Battery is at $pct%.", "अभी चार्ज नहीं हो रही। बैटरी $pct% है।", "energy")
                else Volts.length(c.energy.minutesTo().coerceAtLeast(1)).let { (e, h) -> ans("About $e to ${c.energy.chargeLimit}%.", "${c.energy.chargeLimit}% तक लगभग $h।", "energy") }
            "ev.charge_current.get", "ev.charge_voltage.get" -> if (c.energy.charging) state(p.copy(intent = "ev.charge_power.get"), raw, tokens) else state(p.copy(intent = "ev.charging.get"), raw, tokens)
            "ev.cost.get" -> (env.setting("unitPrice") as? Number)?.toFloat()?.takeIf { it > 0f }?.let { price -> val (rs, units) = Volts.cost(c.energy, price); val km = Volts.perKm(c.energy, price)
                if (units == 0) ans("The battery is at its limit, so there's nothing to pay now. Driving costs about $km rupees a kilometre.", "बैटरी लिमिट तक भरी है। चलाने का खर्च लगभग $km रुपए प्रति किलोमीटर है।", "energy")
                else ans("From $pct to ${c.energy.chargeLimit}% it takes about $units units, around $rs rupees. That's about $km rupees a kilometre.", "$pct से ${c.energy.chargeLimit}% तक लगभग $units यूनिट, यानी क़रीब $rs रुपए। चलाने का खर्च लगभग $km रुपए प्रति किलोमीटर।", "energy") }
                ?: ans("I don't know your electricity price, so I can't work out the cost. Tell me once, for example: electricity is 8 rupees a unit.", "बिजली का रेट मुझे नहीं पता, इसलिए खर्च नहीं बता सकती। एक बार बता दीजिए, जैसे: बिजली 8 रुपए यूनिट है।", "energy")
            "ice.fuel_capacity.get" -> if (env.tankLitres > 0) ans("The tank holds ${env.tankLitres} litres.", "टंकी ${env.tankLitres} लीटर की है।") else powertrainMismatch(i)
            "ev.temperature.get", "ev.motor_temp.get", "ev.inverter_temp.get" ->
                if (i == "ev.temperature.get") c.energy.batteryTemp.roundToInt().let { d -> ans("The battery is at $d degrees" + (if (d > 45) ", that's warm: it slows charging down until it has cooled." else if (d < 12) ", that's cold: it charges more slowly until it's warm." else ", that's normal."), "बैटरी $d डिग्री पर है" + (if (d > 45) ", गर्म है: ठंडी होने तक धीरे चार्ज होगी।" else if (d < 12) ", ठंडी है: गर्म होने तक धीरे चार्ज होगी।" else ", सामान्य है।"), "energy") }
                else ans("Battery and drive unit are within normal temperature.", "बैटरी और मोटर का तापमान सामान्य है।", "energy")
            else -> if (i.startsWith("ice.") || i.startsWith("hybrid.") || i.startsWith("diesel.") || i.startsWith("cng.")) {
                if (env.powertrain == "EV") (if ("coolant" in i) manualReply("coolant", emptyList()) else null) ?: powertrainMismatch(i) else (if (i in IN_THE_MANUAL) manualReply(raw, tokens) else null) ?: if (i.endsWith(".get")) noReading(p) else powertrainMismatch(i)
            } else manualReply(raw, tokens)?.takeIf { !i.startsWith("ev.") } ?: noReading(p)
        }
    }
    private val ODOMETER = 12_480
    private fun km(n: Int) = "%,d".format(Locale.ENGLISH, n)
    /** The next step of the manual's schedule after what the car has driven. */
    private fun nextService(): Reply? {
        val rows = env.manual.topics.firstOrNull { it.title.equals("Maintenance schedule", true) }?.body?.lines()?.mapNotNull { l -> Regex("([\\d,]+) km").find(l.substringBefore(" | "))?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()?.takeIf { " | " in l && it > 0 }?.let { it to l.substringAfter(" | ").trim().trimEnd('.') } } ?: return null
        val (every, what) = rows.minByOrNull { (n, _) -> n - ODOMETER % n } ?: return null
        val at = (ODOMETER / every + 1) * every
        lastManualTopic = "Maintenance schedule"
        return say("The next service is at ${km(at)} km, in about ${km(at - ODOMETER)} km: ${what.replaceFirstChar { it.lowercase() }}.", "अगली सर्विस ${km(at)} किलोमीटर पर है, क़रीब ${km(at - ODOMETER)} किलोमीटर बाद। क्या-क्या होगा, वह स्क्रीन पर है।", Kind.ANSWER, Tier.MANUAL, "status.service_due.get", "manual:Maintenance schedule")
    }
    /** Not measured, but the manual says what to do or what to use. */
    private val IN_THE_MANUAL = setOf<String>()
    private fun noReading(p: Parse): Reply {
        val what = nlu.describe(p, Lang.EN).removePrefix("show ").takeIf { it != p.intent && it.isNotBlank() }
        return say(if (what == null || Regex("^(?:what|how|is|are|who|where|when|which|do|does)\\b", RegexOption.IGNORE_CASE).containsMatchIn(what)) "I don't have a reading for that." else "I don't have a reading for the $what.", "यह रीडिंग मेरे पास नहीं है" + (nlu.describe(p, Lang.HI).takeIf { it.endsWith(" बताओ") }?.let { ": " + it.removeSuffix(" बताओ") } ?: "") + "।", Kind.UNSUPPORTED, intent = p.intent)
    }

    // ================================================================== media, navigation, apps
    private val ON_THE_SCREEN = setOf("media.app.video", "media.app.karaoke", "media.app.browser", "media.app.arcade")
    private fun media(p: Parse, raw: String): Reply {
        val i = p.intent
        // No moving pictures for the driver while the car moves, however it was asked for.
        if (s.speedKmh > 0 && (i in ON_THE_SCREEN || p.slots["provider"] == "youtube"))
            return say("I can't play video while the car is moving. I'll keep the driver screen clear.", "गाड़ी चलते समय वीडियो नहीं चला सकती। ड्राइवर स्क्रीन साफ़ रहेगी।", Kind.REFUSED, intent = i)
        fun ok(b: Boolean, en: String, hi: String) = if (b) say(en, hi, intent = i, screen = "music")
            else if (i == "media.play" || i == "media.resume" || i == "media.local.play") say("I couldn't find any music on this unit. Say what to play, for example \"play old songs\".", "इस यूनिट में गाने नहीं मिले। बताइए क्या चलाऊँ, जैसे \"पुराने गाने चलाओ\"।", Kind.REFUSED, intent = i)
            else say("Nothing is playing right now.", "अभी कुछ नहीं चल रहा।", Kind.REFUSED, intent = i)
        return when (i) {
            "media.now_playing" -> env.nowPlaying()?.let { say("This is $it.", "यह $it है।", Kind.ANSWER, intent = i, screen = "music") }
                ?: say("Nothing is playing right now.", "अभी कुछ नहीं चल रहा।", Kind.ANSWER, intent = i)
            "media.play", "media.resume", "media.local.play" -> ok(env.media("play"), env.nowPlaying()?.let { "Playing $it." } ?: "Playing.", env.nowPlaying()?.let { "$it चला रही हूँ।" } ?: "चला रही हूँ।")
            "media.pause" -> ok(env.media("pause"), "Paused.", "रोक दिया।")
            "media.shuffle" -> (p.slots["on"] != "false").let { on -> if (env.media("shuffle", if (on) 1 else 0)) say(if (on) "Shuffle on." else "Shuffle off.", if (on) "शफल चालू।" else "शफल बंद।", intent = i, screen = "stay") else say("This player can't shuffle.", "यह प्लेयर शफल नहीं कर सकता।", Kind.UNSUPPORTED, intent = i) }
            "media.repeat" -> (p.slots["on"] != "false").let { on -> if (env.media("repeat", if (on) 1 else 0)) say(if (on) "Repeating this song." else "Repeat off.", if (on) "यही गाना दोहराऊँगी।" else "रिपीट बंद।", intent = i, screen = "stay") else say("This player can't repeat songs.", "यह प्लेयर गाना दोहरा नहीं सकता।", Kind.UNSUPPORTED, intent = i) }
            "media.remove_favorite" -> if (env.media("like", 0)) say("Removed ${env.nowPlaying() ?: "this song"} from your liked songs.", "${env.nowPlaying() ?: "यह गाना"} पसंदीदा से हटा दिया।", intent = i, screen = "stay") else say("This player can't change your saved songs.", "यह प्लेयर सेव किए गाने नहीं बदल सकता।", Kind.UNSUPPORTED, intent = i)
            "media.content.seek" -> {
                val by = p.slots["by"]?.toDoubleOrNull(); val at = p.slots["at"]?.toDoubleOrNull() ?: com.gemai.gemvoice.nlu.Moments.seconds(p.text.ifBlank { raw })
                fun clock(t: Int) = "${t / 60}:${"%02d".format(t % 60)}"
                when {
                    by != null -> { val n = kotlin.math.abs(by).roundToInt(); ok(env.media("seek_by", by.roundToInt()), if (by < 0) "Back $n seconds." else "Ahead $n seconds.", if (by < 0) "$n सेकंड पीछे।" else "$n सेकंड आगे।") }
                    at != null -> { val t = at.roundToInt(); ok(env.media("seek", t), if (t == 0) "From the beginning." else "Going to ${clock(t)}.", if (t == 0) "शुरू से चला रही हूँ।" else "${clock(t)} पर ले जा रही हूँ।") }
                    else -> { pending = Pending.Zone(p, ttl()); say("To which point? For example, 1 minute 30.", "कहाँ तक? जैसे, 1 मिनट 30।", Kind.ASK, intent = i, expect = true) }
                }
            }
            "media.bass.set", "media.treble.set", "media.balance.set", "media.fader.set" -> { val (en, hi) = when (i) { "media.bass.set" -> "bass" to "बेस"; "media.treble.set" -> "treble" to "ट्रेबल"; "media.balance.set" -> "left and right balance" to "बाएँ-दाएँ का बैलेंस"; else -> "front and rear balance" to "आगे-पीछे का बैलेंस" }
                notHere("I can't change the $en from here; it's in the head unit's own sound settings. I can turn the volume up or down.", "$hi मैं यहाँ से नहीं बदल सकती, वह हेड यूनिट की साउंड सेटिंग्स में है। वॉल्यूम कम-ज़्यादा कर सकती हूँ।", i) }
            // Never "playing" something that isn't there: each source says what it can and can't do.
            "media.source.usb" -> if (env.play(null, null, "song") != null) say("I can't see a pen drive separately, so I'm playing the music on this screen.", "पेन ड्राइव मुझे अलग से नहीं दिखती, इसलिए इस स्क्रीन का म्यूज़िक चला रही हूँ।", intent = i, screen = "music") else ok(false, "", "")
            "media.source.bluetooth" -> notHere("Start the music on your phone and it will play here over Bluetooth. From here I can play what's on this screen.", "फ़ोन पर गाना चलाइए, वह ब्लूटूथ से यहाँ बजेगा। मैं यहाँ से इस स्क्रीन का म्यूज़िक चला सकती हूँ।", i)
            "media.source.stream" -> listOf("spotify", "ytmusic", "jiosaavn", "amazonmusic", "youtube").firstOrNull { env.openApp(it) }?.let { say("Opening ${PROVIDER_NAMES[it] ?: it}.", "${PROVIDER_NAMES[it] ?: it} खोल रही हूँ।", intent = i, screen = "stay") }
                ?: notHere("There's no online music app on this screen yet.", "इस स्क्रीन पर अभी कोई ऑनलाइन म्यूज़िक ऐप नहीं है।", i)
            "media.source.podcast" -> if (env.play("podcasts", null, "podcast").let { it != null && it.isNotBlank() }) say("Looking for podcasts.", "पॉडकास्ट ढूँढ रही हूँ।", intent = i, screen = "stay")
                else notHere("I need a podcast app for that, and there isn't one on this screen.", "इसके लिए पॉडकास्ट ऐप चाहिए, जो इस स्क्रीन पर नहीं है।", i)
            "media.app.browser" -> if (env.openApp("chrome") || env.openApp("browser")) say("Opening the browser.", "ब्राउज़र खोल रही हूँ।", intent = i, screen = "stay") else notHere("There's no web browser on this screen.", "इस स्क्रीन पर ब्राउज़र नहीं है।", i)
            "media.app.video" -> if (env.openApp("youtube")) say("Opening YouTube.", "यूट्यूब खोल रही हूँ।", intent = i, screen = "stay") else notHere("There's no video app on this screen.", "इस स्क्रीन पर वीडियो ऐप नहीं है।", i)
            "media.app.karaoke" -> if (env.play("karaoke", "youtube", "song") != null) say("Here's karaoke on YouTube.", "यूट्यूब पर कराओके दिखा रही हूँ।", intent = i, screen = "stay") else notHere("There's no karaoke app on this screen.", "इस स्क्रीन पर कराओके ऐप नहीं है।", i)
            "media.app.arcade" -> notHere("There are no games on this screen yet.", "इस स्क्रीन पर अभी गेम नहीं हैं।", i)
            "media.app.rear_screen" -> lacks("a rear screen", "पीछे की स्क्रीन", i)
            "media.like", "media.favorite" -> if (env.media("like")) say("Added ${env.nowPlaying() ?: "this song"} to your liked songs.", "${env.nowPlaying() ?: "यह गाना"} पसंदीदा में जोड़ दिया।", intent = i, screen = "stay") else say("This player can't save songs.", "यह प्लेयर गाने सेव नहीं कर सकता।", Kind.UNSUPPORTED, intent = i)
            "media.next" -> ok(env.media("next"), env.nowPlaying()?.let { "Next: $it." } ?: "Next track.", env.nowPlaying()?.let { "अगला गाना: $it।" } ?: "अगला गाना।")
            "media.previous" -> ok(env.media("previous"), "Previous track.", "पिछला गाना।")
            "media.mute" -> ok(env.media("mute"), "Muted.", "म्यूट कर दिया।")
            "media.unmute" -> ok(env.media("unmute"), "Sound back on.", "आवाज़ वापस चालू।")
            "media.volume_up" -> { val v = (env.volume() + 10).coerceAtMost(100); ok(env.media("volume", v), "Volume $v.", "वॉल्यूम $v।") }
            "media.volume_down" -> { val v = (env.volume() - 10).coerceAtLeast(0); ok(env.media("volume", v), "Volume $v.", "वॉल्यूम $v।") }
            "media.volume.set" -> if (number(p) == null) { pending = Pending.Zone(p, ttl()); say("It's at ${env.volume()}. What volume would you like?", "अभी ${env.volume()} है। कितना वॉल्यूम चाहिए?", Kind.ASK, intent = i, expect = true) }
                else { val v = number(p)!!.roundToInt().let { if (it < 10 && !PER_CENT.containsMatchIn(raw)) it * 10 else it }.coerceIn(0, 100); ok(env.media("volume", v), "Volume $v.", "वॉल्यूम $v।") }
            // The tuner belongs to the head unit's own radio app: open that, or say so. Music from elsewhere is not "the radio".
            "media.source.fm", "media.source.am", "media.source.dab", "media.radio.set", "media.radio.on" -> if (env.openApp("radio") || env.openApp("fm")) say("Opening the radio.", "रेडियो खोल रही हूँ।", intent = i, screen = "stay")
                else say("I can't tune a radio on this head unit. I can play music instead: just say play music.", "इस हेड यूनिट पर मैं रेडियो नहीं चला सकती। गाने चला सकती हूँ, बस कहिए गाना चलाओ।", Kind.UNSUPPORTED, intent = i)
            else -> {
                val q = p.slots["query"]?.takeIf { it.isNotBlank() }
                val provider = p.slots["provider"]?.takeIf { it != "local" }
                val where = env.play(q, provider, p.slots["kind"] ?: "song")
                    ?: return if (provider != null) say("I couldn't open ${PROVIDER_NAMES[provider] ?: provider} on this tablet.", "इस टैबलेट पर ${PROVIDER_NAMES[provider] ?: provider} नहीं खुल पाया।", Kind.REFUSED, intent = i)
                    else say("Music isn't available right now.", "म्यूज़िक अभी उपलब्ध नहीं है।", Kind.REFUSED, intent = i)
                if (where == BrainEnv.OTHER_MUSIC) return say("I couldn't find ${q ?: "that"} on this screen, so I'm playing your music.", "${q ?: "वह"} इस स्क्रीन पर नहीं मिला, इसलिए आपका म्यूज़िक चला रही हूँ।", intent = i, screen = "music")
                val on = where.takeIf { it.isNotBlank() }?.let { " on $it" } ?: ""
                val onHi = where.takeIf { it.isNotBlank() }?.let { " $it पर" } ?: ""
                val what = when { q == null -> null; p.slots["kind"] == "liked" -> "your liked songs"; else -> q }
                if (provider == "youtube" && what != null) say("Here's $what on YouTube.", "यूट्यूब पर $what दिखा रही हूँ।", intent = i, screen = "stay")
                else if (q != null && provider == null && p.slots["kind"] != "liked" && q.split(' ').size <= 2 && q.split(' ').all { it in MOODS })
                    say("Playing some $q music$on.", "$onHi कुछ $q गाने चला रही हूँ।".trim(), intent = i, screen = if (where.isBlank()) "music" else "stay")
                else if (what != null) say("Playing $what$on.", "$onHi $what चला रही हूँ।".trim(), intent = i, screen = if (where.isBlank()) "music" else "stay")
                else say("Playing music$on.", "$onHi म्यूज़िक चला रही हूँ।".trim(), intent = i, screen = if (where.isBlank()) "music" else "stay")
            }
        }
    }

    private fun navigation(p: Parse, raw: String): Reply {
        val i = p.intent
        val (kind, en, hi) = when (i) {
            "ivi.home" -> Triple("home", "Taking you home.", "घर का रास्ता दिखा रही हूँ।")
            "ivi.work" -> Triple("work", "Navigating to work.", "ऑफ़िस का रास्ता दिखा रही हूँ।")
            "ivi.charge" -> Triple("charge", "Finding the nearest fast charger.", "नज़दीकी फ़ास्ट चार्जर ढूँढ रही हूँ।")
            "ivi.fuel" -> Triple("fuel", "Finding the nearest fuel station.", "नज़दीकी पेट्रोल पंप ढूँढ रही हूँ।")
            "ivi.food" -> Triple("food", "Finding places to eat nearby.", "आसपास खाने की जगह ढूँढ रही हूँ।")
            "ivi.parking" -> Triple("parking", "Finding parking nearby.", "आसपास पार्किंग ढूँढ रही हूँ।")
            "ivi.destination", "ivi.add_stop" -> Triple("place", null, null)
            "ivi.stop" -> Triple("stop", "Navigation ended.", "नेविगेशन बंद।")
            else -> Triple(null, null, null)
        }
        if (i == "ivi.distance") env.eta()?.let { return say("You'll reach $it. The distance is on the map.", "$it में पहुँचेंगे। दूरी मैप पर है।", Kind.ANSWER, intent = i, screen = "map") }
        if (i == "ivi.distance") return say("There's no route running, but there's enough for about ${s.energy.rangeKm} km.", "अभी कोई रास्ता नहीं चल रहा, पर गाड़ी लगभग ${s.energy.rangeKm} किलोमीटर चल सकती है।", Kind.ANSWER, intent = i, screen = "map")
        if (i in setOf("ivi.overview", "ivi.alternate") && env.eta() == null) return say("There's no route running. Tell me where to go first.", "अभी कोई रास्ता नहीं चल रहा। पहले बताइए कहाँ जाना है।", Kind.ANSWER, intent = i, screen = "map")
        if (i == "ivi.fuel" && env.powertrain == "EV") return navigation(p.copy(intent = "ivi.charge"), raw).let { it.copy(en = "This car is electric, so I'll find a charger instead. " + it.en, hi = "यह गाड़ी इलेक्ट्रिक है, इसलिए चार्जर ढूँढती हूँ। " + it.hi) }
        if (kind == null) return when (i) {
            "ivi.call" -> p.slots["contact"]?.let { call(it, p.slots["app"], p.slots["video"] == "true") } ?: run { pending = Pending.Who(i, if (p.slots["video"] == "true") "video" else null, p.slots["app"], ttl()); say("Who should I call?", "किसे कॉल करूँ?", Kind.ASK, intent = i, expect = true) }
            "ivi.reply" -> env.messages(null).firstOrNull()?.let { message(it.first, p.slots["body"], null) } ?: say("There's no message to reply to.", "जवाब देने के लिए कोई मैसेज नहीं है।", Kind.REFUSED, intent = i)
            "ivi.share_location" -> p.slots["contact"]?.let { shareLocation(it, p.slots["eta"] == "true", p.slots["app"]) } ?: run { pending = Pending.Who(i, if (p.slots["eta"] == "true") "eta" else "location", p.slots["app"], ttl()); say("Who should I send it to?", "किसे भेजूँ?", Kind.ASK, intent = i, expect = true) }
            "ivi.recent_calls" -> env.recentCalls().let { r ->
                if (r.isEmpty()) say("No recent calls.", "कोई हाल की कॉल नहीं।", Kind.ANSWER, intent = i, screen = "phone")
                else { val inc = r.filter { it.second }.take(3).map { it.first }
                    if (inc.isEmpty()) say("No one has called. Your last call was to ${r.first().first}.", "किसी ने कॉल नहीं किया। आख़िरी कॉल ${r.first().first} को की थी।", Kind.ANSWER, intent = i, screen = "phone")
                    else say("Last call from ${inc.first()}" + (if (inc.size > 1) ", before that ${inc.drop(1).joinToString(" and ")}." else "."), "आख़िरी कॉल ${inc.first()} की थी।", Kind.ANSWER, intent = i, screen = "phone") }
            }
            "ivi.call_back" -> (env.recentCalls().firstOrNull { it.second } ?: env.recentCalls().firstOrNull())?.let { call(it.first, null, false) }
                ?: say("There's no recent call to return.", "वापस करने के लिए कोई हाल की कॉल नहीं है।", Kind.REFUSED, intent = i)
            "ivi.nearby" -> p.slots["place"].let { q -> if (q != null && env.navigate("nearby", q)) say("Looking for $q nearby.", "आसपास ${Aloud.placeHi(q)} ढूँढ रही हूँ।", intent = i, screen = "map") else say("I couldn't search the map right now.", "अभी मैप पर नहीं ढूँढ पाई।", Kind.REFUSED, intent = i) }
            "ivi.route" -> p.slots["place"].let { q -> if (q != null && env.navigate("route", q)) say("Here's the route to $q, with the distance and time.", "$q का रास्ता, दूरी और समय दिखा रही हूँ।", intent = i, screen = "map") else say("I couldn't find $q on the map.", "मैप पर $q नहीं मिला।", Kind.REFUSED, intent = i) }
            "ivi.send" -> p.slots["contact"]?.let { message(it, p.slots["body"], p.slots["app"]) } ?: run { pending = Pending.Who(i, p.slots["body"], p.slots["app"], ttl()); say("Who should I send it to?", "किसे भेजूँ?", Kind.ASK, intent = i, expect = true) }
            "ivi.answer" -> if (env.answerCall()) say("Answering.", "कॉल उठा रही हूँ।", intent = i, screen = "call") else say("There's no incoming call.", "कोई कॉल नहीं आ रही।", Kind.REFUSED, intent = i)
            "ivi.reject", "ivi.hangup" -> if (env.hangUp()) say(if (i == "ivi.reject") "Call declined." else "Call ended.", if (i == "ivi.reject") "कॉल काट दी।" else "कॉल ख़त्म।", intent = i, screen = "call") else say("There's no call right now.", "अभी कोई कॉल नहीं है।", Kind.REFUSED, intent = i)
            "ivi.read" -> readMessages(p.slots["app"])
            "ivi.calendar" -> agenda()
            "ivi.where" -> say("Here's where you are on the map.", "आप मैप पर यहाँ हैं।", Kind.ANSWER, intent = i, screen = "map")
            "ivi.eta" -> env.eta()?.let { say("You'll reach $it.", "$it में पहुँचेंगे।", Kind.ANSWER, intent = i, screen = "map") }
                ?: say("There's no route running. Tell me where to go and I'll show the time.", "अभी कोई रास्ता नहीं चल रहा। बताइए कहाँ जाना है।", Kind.ANSWER, intent = i)
            "ivi.cng_station" -> navigation(p.copy(intent = "ivi.nearby", slots = mapOf("place" to "CNG station")), raw)
            "ivi.avoid_tolls" -> if (env.navigate("avoid_tolls", null)) (if (env.guiding) say("Changing the route to avoid toll roads.", "टोल से बचने वाला रास्ता लगा रही हूँ।", intent = i, screen = "stay")
                else say("Okay, the next route avoids toll roads. Where would you like to go?", "ठीक है, अगले रास्ते में टोल नहीं होंगे। कहाँ जाना है?", intent = i, expect = true).also { pending = Pending.Place(ttl()) }) else say("Opening the map. You can choose Avoid tolls in the route options there.", "मैप खोल रही हूँ। रूट के विकल्पों में टोल से बचने वाला विकल्प चुनिए।", intent = i, screen = "map")
            "ivi.distance", "ivi.traffic", "ivi.overview", "ivi.alternate" -> if (i == "ivi.traffic" && env.navigate("traffic", null)) say("Here's the traffic.", "यह रहा ट्रैफ़िक।", intent = i, screen = "stay") else if (env.eta() == null) say("Here's the map.", "यह रहा मैप।", intent = i, screen = "map") else say("Here's the route on the map.", "रास्ता मैप पर दिखा रही हूँ।", intent = i, screen = "map")
            "ivi.reminder" -> say("Opening notes and reminders.", "नोट्स और रिमाइंडर खोल रही हूँ।", intent = i, screen = "notes")
            "ivi.service" -> (if (Regex("cent(?:er|re)|station|garage|workshop|mechanic|\\bwhere\\b|\\bkaha(?:n)?\\b|\\bkidhar\\b|\\btake me\\b|\\ble chalo\\b|कहाँ|कहां|सेंटर|गैराज|मैकेनिक", RegexOption.IGNORE_CASE).containsMatchIn(raw) && env.navigate("nearby", "service centre")) say("Looking for a service centre nearby.", "आसपास सर्विस सेंटर ढूँढ रही हूँ।", intent = i, screen = "map") else null) ?: manualReply("maintenance schedule", emptyList()) ?: say("Opening service.", "सर्विस खोल रही हूँ।", intent = i, screen = "settings")
            else -> say("Opening the map.", "मैप खोल रही हूँ।", intent = i, screen = "map")
        }
        val q = p.slots["place"] ?: p.slots["destination"] ?: p.slots.values.firstOrNull()
        if (kind == "place" && q.isNullOrBlank()) { pending = Pending.Place(ttl()); return say("Where would you like to go?", "कहाँ जाना है?", Kind.ASK, intent = i, expect = true) }
        val started = env.navigate(kind, q)
        return if (kind == "place") {
            if (q.isNullOrBlank()) say("Where would you like to go?", "कहाँ जाना है?", Kind.ASK, intent = i, expect = true)
            else if (started) say("Navigating to ${q.split(' ').joinToString(" ") { w -> if (w.length > 2 && w.all { it.isLowerCase() }) w.replaceFirstChar { it.uppercase() } else w }}.", "$q का रास्ता दिखा रही हूँ।", intent = i, screen = "map")
            else say("I couldn't find $q on the offline map.", "ऑफ़लाइन मैप पर $q नहीं मिला।", Kind.REFUSED, intent = i, screen = "map")
        } else if (!started && (kind == "home" || kind == "work"))
            say("I don't know where ${if (kind == "home") "home" else "your office"} is yet. Save it on the map screen, or tell me the address.", "मुझे ${if (kind == "home") "घर" else "ऑफ़िस"} का पता नहीं मालूम। मैप स्क्रीन पर सेव कीजिए, या पता बताइए।", Kind.REFUSED, intent = i, screen = "map")
        else if (!started && kind == "stop") if (env.guiding) say("I couldn't end it from here. Close it on the map, please.", "मैं इसे यहाँ से बंद नहीं कर पाई। मैप पर बंद कर दीजिए।", Kind.REFUSED, intent = i, screen = "map")
            else say("There's no route running.", "अभी कोई रास्ता नहीं चल रहा।", Kind.ANSWER, intent = i)
        else if (!started) say("I couldn't open the map right now.", "मैप अभी नहीं खुल पाया।", Kind.REFUSED, intent = i)
        else say(en!!, hi!!, intent = i, screen = "map")
    }

    private fun openApp(p: Parse, raw: String): Reply {
        val name = p.slots["app"] ?: p.slots.values.firstOrNull() ?: return say("Which app?", "कौन सा ऐप?", Kind.ASK, intent = p.intent, expect = true)
        return if (env.openApp(name)) say("Opening ${APP_NAMES[name]?.first ?: name}.", "${APP_NAMES[name]?.second ?: name} खोल रही हूँ।", intent = p.intent, screen = "stay")
        else say("I couldn't find ${APP_NAMES[name]?.first ?: name} on this screen.", "${APP_NAMES[name]?.second ?: name} इस स्क्रीन पर नहीं मिला।", Kind.REFUSED, intent = p.intent)
    }

    // ================================================================== notes and reminders

    /** "Add a workshop on Friday at 10 AM": saved as a timed entry in Notes and reminders. */
    private fun calendarAdd(raw: String): Reply {
        var s = " " + Text.fold(raw).lowercase().replace(Regex("[,.;:!?]"), " ") + " "
        val nums = mapOf("ek" to 1, "एक" to 1, "do" to 2, "दो" to 2, "teen" to 3, "तीन" to 3, "char" to 4, "chaar" to 4, "चार" to 4, "paanch" to 5, "panch" to 5, "पाँच" to 5, "पांच" to 5,
            "chhe" to 6, "chhah" to 6, "che" to 6, "छह" to 6, "छे" to 6, "saat" to 7, "सात" to 7, "aath" to 8, "आठ" to 8, "nau" to 9, "नौ" to 9, "das" to 10, "दस" to 10, "gyarah" to 11, "ग्यारह" to 11, "barah" to 12, "बारह" to 12)
        var hour: Int? = null; var min = 0
        Regex(" (saade|साढ़े|साढे) (\\S+) (baje|बजे) ").find(s)?.let { m -> nums[m.groupValues[2]]?.let { hour = it; min = 30; s = s.replace(m.value, " ") } }
        if (hour == null) Regex(" (\\S+) (baje|बजे) ").find(s)?.let { m -> (nums[m.groupValues[1]] ?: m.groupValues[1].toIntOrNull())?.let { hour = it; s = s.replace(m.value, " ") } }
        var ap: String? = null
        if (hour == null) Regex(" (?:at )?(\\d{1,2})(?::(\\d{2}))? ?(am|pm|a m|p m) ").find(s)?.let { m -> hour = m.groupValues[1].toInt(); min = m.groupValues[2].toIntOrNull() ?: 0; ap = m.groupValues[3].replace(" ", ""); s = s.replace(m.value, " ") }
        if (" subah " in s || " सुबह " in s || " morning " in s) { ap = ap ?: "am"; s = s.replace(Regex(" (subah|सुबह|morning) "), " ") }
        if (Regex(" (dopahar|दोपहर|shaam|शाम|raat|रात|evening|afternoon|night) ").containsMatchIn(s)) { ap = ap ?: "pm"; s = s.replace(Regex(" (dopahar|दोपहर|shaam|शाम|raat|रात|evening|afternoon|night) "), " ") }
        var h = hour
        if (h != null) { if (ap == "pm" && h < 12) h += 12; if (ap == "am" && h == 12) h = 0; if (ap == null && h in 1..7) h += 12 }
        val days = mapOf("monday" to 1, "somvaar" to 1, "somvar" to 1, "सोमवार" to 1, "tuesday" to 2, "mangalvaar" to 2, "mangalvar" to 2, "मंगलवार" to 2, "wednesday" to 3, "budhvaar" to 3, "budhwar" to 3, "बुधवार" to 3,
            "thursday" to 4, "guruvaar" to 4, "guruwar" to 4, "veervaar" to 4, "गुरुवार" to 4, "friday" to 5, "shukravaar" to 5, "shukrawar" to 5, "शुक्रवार" to 5, "saturday" to 6, "shaniwaar" to 6, "shaniwar" to 6, "शनिवार" to 6, "sunday" to 7, "ravivaar" to 7, "itwaar" to 7, "रविवार" to 7)
        val now = env.now()
        var date = now.toLocalDate(); var dated = false
        for ((w, d) in days) if (" $w " in s) { var add = (d - now.dayOfWeek.value + 7) % 7; if (add == 0) add = 7; date = date.plusDays(add.toLong()); dated = true; s = s.replace(" $w ", " "); break }
        if (!dated) when {
            Regex(" (tomorrow|kal|कल) ").containsMatchIn(s) -> { date = date.plusDays(1); dated = true; s = s.replace(Regex(" (tomorrow|kal|कल) "), " ") }
            Regex(" (today|aaj|आज) ").containsMatchIn(s) -> { dated = true; s = s.replace(Regex(" (today|aaj|आज) "), " ") }
        }
        val title = s.replace(Regex(" (?:please|add|schedule|create|book|put|a|an|the|to|my|on|next|this|agle|agla|अगले|अगला|calendar|event|in|me|mein|daalo|dalo|karo|alarm|nahi|not|gem|yaar|at|for|set|dikhao|bana|banao|banana|baje|बजे)(?= )|कैलेंडर|इवेंट|में|जोड़ो|जोडो|डालो|करो|अलार्म|नहीं|शेड्यूल|ठीक है|जेम"), " ")
            .replace(Regex("\\s+"), " ").trim()
        if (title.isBlank() || h == null)
            return say("What should I add, and for which day and time?", "क्या जोड़ूँ, और किस दिन और समय?", Kind.ASK, intent = "ivi.calendar", expect = true)
        var at = date.atTime(h!!.coerceIn(0, 23), min)
        if (!dated && at.isBefore(now)) at = at.plusDays(1)
        val text = title.replaceFirstChar { it.uppercase() }
        if (!env.addReminder(text, at)) return say("The calendar isn't available right now.", "कैलेंडर अभी उपलब्ध नहीं है।", Kind.REFUSED, intent = "ivi.calendar")
        return say("Added \"$text\" ${spokenTime(at)} in Notes and reminders.", "\"$text\" ${Aloud.timeHi(at, env.now())} नोट्स और रिमाइंडर में जोड़ दिया।", intent = "ivi.calendar", screen = "notes")
    }

    private fun note(p: Parse, raw: String): Reply {
        val body0 = p.slots["body"] ?: raw
        if (p.intent == "note.add") {
            // "Cancel that note I just said": it goes, and no new one is written.
            if (Regex("^(?:please )?(?:cancel|delete|remove|forget|discard|scratch)\\b.*\\bnotes?\\b|\\bnote (?:ko )?(?:hata|mita|delete|cancel)\\w*|नोट (?:को )?(?:हटा|मिटा|डिलीट|कैंसिल)", RegexOption.IGNORE_CASE).containsMatchIn(p.text.ifBlank { raw }))
                return if (env.removeLastNote()) say("Removed your last note.", "आखिरी नोट हटा दिया।", intent = p.intent, screen = "notes") else say("There's no note to remove.", "हटाने के लिए कोई नोट नहीं है।", Kind.REFUSED, intent = p.intent)
            val text = body0.trim().trimEnd('.').replaceFirstChar { it.uppercase() }
            if (text.isBlank()) return say("What should the note say?", "नोट में क्या लिखूँ?", Kind.ASK, intent = p.intent, expect = true).also { pending = Pending.Note(p.intent, "", ttl()) }
            return if (env.addNote(text)) say("Noted: \"$text\".", "नोट कर लिया: \"$text\"।", intent = p.intent, screen = "notes")
                .also { lastNoteText = text; lastDone = p; undo = { if (env.removeLastNote()) Outcome.Done else Outcome.Refused("the note is already gone") }; undoLabel = "Noted \"$text\"" to "नोट"; undoScreen = "notes"; undoTurn = turnNo }
            else say("Notes aren't available right now.", "नोट्स अभी उपलब्ध नहीं हैं।", Kind.REFUSED, intent = p.intent)
        }
        // Reminders read the whole sentence: Hindi puts the task before the verb ("बिल भरने का रिमाइंडर लगा दो 6 बजे").
        val src = if (p.intent == "note.reminder" && raw.isNotBlank() && !body0.startsWith("wake-up alarm")) reminderWords(raw) else body0
        val (at0, rest) = whenOf(src)
        // "... at pm": a time was said, but not which.
        if (at0 == null && HALF_A_TIME.containsMatchIn(Text.fold(src))) { val what = HALF_A_TIME.replace(Text.fold(src), " ").trim()
            pending = Pending.Note(p.intent, what, ttl()); return say("At what time?", "किस समय?", Kind.ASK, intent = p.intent, expect = true) }
        // No time given: an hour from now, and the reply says so.
        val at = at0 ?: env.now().plusHours(1)
        val text = rest.replace(Regex("^(?:to |about |ki |ke |par |pe |ko |पर |को )"), "").replace(Regex("\\b(?:mujhe|yaad dila(?:na|o|do|dena)?|hai|please)\\b|^i (?:need|have|want) to remember (?:to )?|^don'?t let me forget (?:to )?|मुझे|याद दिला\\S*|रिमाइंडर (?:सेट|लगा)\\S*(?: करो| कर दो| दो)?|(?:^| )(?:कि|है|का|की|के)(?= |$)"), " ")
            .replace(Regex("\\s+"), " ").trim().trimEnd('.').replaceFirstChar { it.uppercase() }
        if (text.isBlank()) return say("What should I remind you about?", "किस बारे में याद दिलाऊँ?", Kind.ASK, intent = p.intent, expect = true)
            .also { pending = Pending.Note(p.intent, if (at0 != null) src else "", ttl()) }
        if (text.startsWith("Wake-up alarm") && at0 != null)
            return if (env.setAlarm(at)) say("Alarm set ${spokenTime(at)}.", "अलार्म ${Aloud.timeHi(at, env.now())} के लिए लगा दिया।", intent = p.intent, screen = "stay")
            else say("I couldn't set the alarm.", "अलार्म नहीं लग पाया।", Kind.REFUSED, intent = p.intent)
        if (!env.addReminder(text, at)) return say("Reminders aren't available right now.", "रिमाइंडर अभी उपलब्ध नहीं हैं।", Kind.REFUSED, intent = p.intent)
        lastNoteText = text; lastDone = p
        undo = { if (env.removeLastReminder()) Outcome.Done else Outcome.Refused("the reminder is already gone") }; undoLabel = "Reminder \"$text\"" to "रिमाइंडर"; undoScreen = "notes"; undoTurn = turnNo
        val whenEn = if (at0 == null) " for an hour from now" else " " + spokenTime(at)
        val whenHi = if (at0 == null) " (एक घंटे बाद)" else ", " + Aloud.timeHi(at, env.now())
        return say("Reminder set$whenEn: \"$text\".", "रिमाइंडर लगा दिया$whenHi: \"$text\"।", intent = p.intent, screen = "notes")
    }

    /** The reminder request without its command words: "please set a reminder in ten minutes to take medicine" → "in ten minutes take medicine". */
    private fun reminderWords(raw: String): String = (" " + raw.lowercase().replace(Regex("[,!?।]"), " ") + " ")
        .replace(Regex(" (?:please|hey gem|gem|जेम|yaar|bhai|uh+|um+|actually|zara|ज़रा|जरा) "), " ")
        .replace(Regex(" (shaam|शाम|subah|सुबह|raat|रात|dopahar|दोपहर) (?:ko|को) "), " $1 ")
        .replace(Regex(" (?:ka|ki|ke|का|की|के) (?:reminder|रिमाइंडर)(?: (?:set|laga\\S*|bana\\S*|सेट|लगा\\S*|बना\\S*))?(?: (?:karo|kar do|do|dena|dijiye|करो|कर दो|दो|देना|दीजिए))? "), " ")
        .replace(Regex(" (?:reminder|रिमाइंडर) (?:laga\\S*|bana\\S*|सेट|लगा\\S*|बना\\S*|set karo|set kar do)(?: (?:karo|kar do|do|dena|dijiye|करो|कर दो|दो|देना|दीजिए))? "), " ")
        .replace(" रिमाइंडर ", " ")
        .replace(Regex(" (?:(?:ka|ki|ke|का|की|के) )?(?:yaad|याद) (?:dila\\S*|kara\\S*|karwa\\S*|rakh\\S*|दिला\\S*|करा\\S*|रख\\S*)(?: (?:dena|देना|do|दो))? "), " ")
        .replace(Regex(" (?:can you |could you |will you )?(?:please )?(?:(?:set|create|add|put|make|keep) )?(?:a |an |me a )?(?:remind me|remind|reminder)(?: for me)?(?: (?:to|about|that|for))? "), " ")
        .replace(Regex(" (?:don'?t let me forget|i need to remember|i have to remember)(?: to)? "), " ")
        .replace(Regex(" (?:mujhe|मुझे)(?= )"), " ")
        .replace(Regex("\\s+"), " ").trim()

    /** "at 5 pm", "in 10 minutes", "6 baje", "दस मिनट बाद", "tomorrow morning": the time, and the words without it. */
    private val WEEKDAYS = listOf("mon(?:day)?|somvaa?r|सोमवार", "tues?(?:day)?|mangal(?:vaa?r|waa?r)|मंगलवार", "wed(?:nesday)?|budh(?:vaa?r|waa?r)|बुधवार", "thurs?(?:day)?|(?:guru|veer)(?:vaa?r|waa?r)|गुरुवार|वीरवार", "fri(?:day)?|shukra?(?:vaa?r|waa?r)|शुक्रवार", "sat(?:urday)?|shani(?:vaa?r|waa?r)|शनिवार", "sun(?:day)?|(?:ravi|it)(?:vaa?r|waa?r)|रविवार|इतवार")
    private val WEEKDAY = Regex(" (?:on |this |next |coming |is |agle |इस |अगले )?(" + listOf("monday|tuesday|wednesday|thursday|friday|saturday|sunday", "somvaa?r|mangal(?:vaa?r|waa?r)|budh(?:vaa?r|waa?r)|(?:guru|veer)(?:vaa?r|waa?r)|shukra?(?:vaa?r|waa?r)|shani(?:vaa?r|waa?r)|(?:ravi|it)(?:vaa?r|waa?r)", "सोमवार|मंगलवार|बुधवार|गुरुवार|वीरवार|शुक्रवार|शनिवार|रविवार|इतवार").joinToString("|") + ") (?:ko |को )?", RegexOption.IGNORE_CASE)
    private fun whenOf(s0: String): Pair<LocalDateTime?, String> {
        val now = env.now()
        val nums = mapOf("one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12,
            "fifteen" to 15, "twenty" to 20, "thirty" to 30, "forty" to 40, "forty five" to 45, "fifty" to 50,
            "ek" to 1, "do" to 2, "teen" to 3, "char" to 4, "chaar" to 4, "paanch" to 5, "panch" to 5, "chhe" to 6, "che" to 6, "saat" to 7, "aath" to 8, "nau" to 9, "das" to 10, "gyarah" to 11, "barah" to 12,
            "pandrah" to 15, "bees" to 20, "tees" to 30, "chalis" to 40, "pachas" to 50,
            "एक" to 1, "दो" to 2, "तीन" to 3, "चार" to 4, "पाँच" to 5, "पांच" to 5, "छह" to 6, "सात" to 7, "आठ" to 8, "नौ" to 9, "दस" to 10, "ग्यारह" to 11, "बारह" to 12, "पंद्रह" to 15, "बीस" to 20, "तीस" to 30)
        val numAlt = nums.keys.sortedByDescending { it.length }.joinToString("|")
        // "seven pm", "paanch baje", "दस मिनट": number words become digits first.
        var s = " " + Regex("(?<=^|\\s)($numAlt)(?=\\s*(?:am|pm|a m|p m|baje|बजे|o'clock|oclock|thirty|in the (?:morning|evening)|minutes?|mins?|hours?|minute|मिनट|घंटे|घंटा|ghante|ghanta)(?:\\s|$))")
            .replace(s0.lowercase().replace(Regex("(?<=[ap])\\.(?=m\\b)"), "").replace(Regex("[,!?।]|\\.(?=\\s|$)"), " ").replace(Regex("\\s+"), " ").trim()) { nums.getValue(it.value).toString() } + " "
        // "Half past seven", "saade saat baje", "सवा पाँच बजे", "paune nau": minutes before the hour is read.
        fun n(w: String) = w.toIntOrNull() ?: nums[w]
        fun clock(h: Int, m: Int) = if (m < 0) " at ${if (h == 1) 12 else h - 1}:${60 + m} " else " at $h:%02d ".format(Locale.US, m)
        s = Regex(" (?:at )?(half past|quarter past|quarter to|(?:ten|10) past|(?:ten|10) to|(?:five|5) past|(?:five|5) to|(?:twenty|20) past|(?:twenty|20) to) (\\d{1,2}|$numAlt)(?: ?(?:o'?clock))?(?= )").replace(s) { m -> n(m.groupValues[2])?.let { h -> val k = m.groupValues[1]; val v = when (k.substringBefore(' ')) { "half" -> 30; "quarter" -> 15; "ten", "10" -> 10; "five", "5" -> 5; else -> 20 }; clock(h, if (k.endsWith("to")) -v else v) } ?: m.value }
        s = Regex(" (saa?dh?e|saa?rhe|sa+wa|sava|pa+un[ea]|pone|साढ़े|साढे|साडे|सवा|पौने) (\\d{1,2}|$numAlt)(?: (?:baje|बजे))?(?= )").replace(s) { m -> n(m.groupValues[2])?.let { h -> val k = m.groupValues[1]; clock(h, if (k.startsWith("p") || k.startsWith("प")) -15 else if (k.startsWith("saw") || k.startsWith("sav") || k.startsWith("saaw") || k == "सवा") 15 else 30) } ?: m.value }
        s = Regex(" (dedh|deedh|डेढ़|डेढ|dhai|dhaai|ढाई) (?:baje|बजे)(?= )").replace(s) { m -> if (m.groupValues[1].startsWith("dh") || m.groupValues[1].startsWith("ढ")) " at 2:30 " else " at 1:30 " }
        s = s.replace(Regex(" in the (?=(?:morning|evening|afternoon|night) )"), " ").replace(Regex(" (?:uh+|um+|hmm+|uhh+) "), " ").replace(Regex(" (?:uh+|um+) "), " ")
        var at: LocalDateTime? = null
        Regex(" (?:in |after )?(\\d+|an?|one|half an?|aadhe|आधे) (minute|minutes|min|mins|hour|hours|ghante|ghanta|मिनट|घंटे|घंटा)(?: (?:baad|mein|me|बाद|में|from now))? ").find(s)?.let { m ->
            val n = when (m.groupValues[1]) { "a", "an", "one" -> 1L; "half a", "half an", "aadhe", "आधे" -> 30L; else -> m.groupValues[1].toLong() }
            val hours = m.groupValues[2].let { it.startsWith("h") || it.startsWith("gh") || it.startsWith("घ") }
            at = if (hours && n != 30L) now.plusHours(n) else now.plusMinutes(n)
            s = s.replace(m.value, " ")
        }
        // "On Friday", "shukravaar ko": the next one.
        val day = WEEKDAY.find(s)?.let { m -> val d = WEEKDAYS.indexOfFirst { Regex(it, RegexOption.IGNORE_CASE).matches(Text.fold(m.groupValues[1])) } + 1
            s = s.replace(m.value, " "); ((d - now.dayOfWeek.value + 7) % 7).let { if (it == 0) 7 else it }.toLong() }
            ?: Regex(" (?:the )?(?:day after tomorrow|parso+n?|परसों) (?:ko |को )?").find(s)?.let { s = s.replace(it.value, " "); 2L }
        val tomorrow = day == null && Regex(" (?:tomorrow|kal|कल) ").containsMatchIn(s)
        val morning = Regex(" (?:morning|subah|सुबह) ").containsMatchIn(s)
        val evening = Regex(" (?:evening|tonight|night|shaam|शाम|raat|रात|afternoon|dopahar|दोपहर) ").containsMatchIn(s)
        Regex(" (?:at )?(\\d{1,2})(?:[:.](\\d{2}))? ?(am|pm|a m|p m|baje|बजे|o'clock|oclock)? ").findAll(s).firstOrNull { it.groupValues[3].isNotBlank() || it.value.trim().startsWith("at") }?.let { m ->
            var h = m.groupValues[1].toInt(); val min = m.groupValues[2].toIntOrNull() ?: 0
            val ap = m.groupValues[3].replace(" ", "").let { if (it.isEmpty() || it == "baje" || it == "बजे" || it.startsWith("o")) (if (morning) "am" else if (evening) "pm" else "") else it }
            if (ap == "pm" && h < 12) h += 12
            if (ap == "am" && h == 12) h = 0
            if (ap != "am" && ap != "pm" && h in 1..7) h += 12
            var t = now.withHour(h % 24).withMinute(min.coerceIn(0, 59)).withSecond(0).withNano(0)
            // "8 baje", said at half past six in the evening: tonight, not tomorrow morning.
            if (ap != "am" && ap != "pm" && h in 8..11 && !tomorrow && day == null && t.isBefore(now) && t.plusHours(12).isAfter(now)) t = t.plusHours(12)
            if (day != null) t = t.plusDays(day) else if (tomorrow) t = t.plusDays(1) else if (t.isBefore(now)) t = t.plusDays(1)
            at = t; s = s.replace(m.value, " ")
        }
        if (at == null && day != null) at = now.plusDays(day).withHour(if (evening && !morning) 20 else 9).withMinute(0).withSecond(0).withNano(0)
        if (at == null && (tomorrow || morning || evening)) {
            var t = now.withSecond(0).withNano(0).withMinute(0).withHour(if (evening && !morning) 20 else 9)
            if (tomorrow) t = now.plusDays(1).withHour(if (evening && !morning) 20 else 9).withMinute(0).withSecond(0).withNano(0) else if (t.isBefore(now)) t = t.plusDays(1)
            at = t
        }
        s = s.replace(Regex(" (?:tomorrow|kal|कल|morning|subah|सुबह|evening|tonight|night|shaam|शाम|raat|रात|afternoon|dopahar|दोपहर|sometime|today|aaj|आज)(?= )"), " ")
        return at to s.replace(Regex("\\s+"), " ").trim()
    }

    private fun spokenTime(t: LocalDateTime): String {
        val now = env.now()
        val time = t.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
        return when (t.toLocalDate()) { now.toLocalDate() -> "for $time"; now.toLocalDate().plusDays(1) -> "for tomorrow at $time"; else -> "for ${t.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))} at $time" }
    }

    // ================================================================== small talk & dialogue
    private fun assistant(p: Parse): Reply {
        val now = env.now()
        return when (p.intent) {
            "assistant.greet" -> say(GREETINGS[(now.second) % GREETINGS.size], "नमस्ते! बताइए, क्या करूँ?", Kind.CHAT, intent = p.intent, expect = true)
            "assistant.howareyou" -> say("All systems good, thanks for asking. How can I help?", "मैं बढ़िया हूँ, पूछने के लिए धन्यवाद। बताइए?", Kind.CHAT, intent = p.intent)
            "assistant.identity" -> say("I'm Gem, the AI assistant of this ${env.vehicleCode}. I can control the car, answer technical questions from its manual, and help with music and navigation, in English or Hindi.",
                "मैं जेम हूँ, इस ${env.vehicleCode} की एआई असिस्टेंट। गाड़ी कंट्रोल कर सकती हूँ, मैनुअल से तकनीकी सवालों के जवाब दे सकती हूँ, और म्यूज़िक व नेविगेशन में मदद कर सकती हूँ।", Kind.CHAT, intent = p.intent)
            "assistant.weather" -> say("I can't get the forecast offline, but it's ${s.outsideTemp.roundToInt()} degrees outside.",
                "ऑफ़लाइन मौसम का हाल नहीं मिलता, पर बाहर ${s.outsideTemp.roundToInt()} डिग्री है।", Kind.ANSWER, intent = p.intent).copy(needsAi = true)
            "assistant.help" -> say("Try \"set AC to 22\", \"open the boot\", \"driver seat heat 2\", \"what's my tyre pressure\" or \"what brake fluid does it need\".",
                "बोलिए जैसे \"एसी 22 कर दो\", \"डिक्की खोलो\", \"टायर प्रेशर कितना है\" या \"ब्रेक फ्लूइड कौन सा डालना है\"।", Kind.CHAT, intent = p.intent)
            "assistant.time" -> say("It's ${now.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))}.", "अभी ${now.format(DateTimeFormatter.ofPattern("h:mm"))} बजे हैं।", Kind.CHAT, intent = p.intent)
            "assistant.date" -> say("Today is ${now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))}.", "आज ${now.format(DateTimeFormatter.ofPattern("d MMMM", Locale("hi", "IN")))} है।", Kind.CHAT, intent = p.intent)
            "assistant.thanks" -> say("Anytime.", "कोई बात नहीं।", Kind.CHAT, intent = p.intent)
            "assistant.bye" -> say("Drive safe!", "सुरक्षित चलाइए!", Kind.CHAT, intent = p.intent)
            "assistant.joke" -> say(JOKES[now.minute % JOKES.size], JOKES_HI[now.minute % JOKES_HI.size], Kind.CHAT, intent = p.intent)
            "assistant.repeat" -> lastReply?.let { it.copy(intent = "assistant.repeat") } ?: say("I haven't said anything yet.", "मैंने अभी कुछ नहीं कहा।", Kind.CHAT, intent = p.intent)
            "assistant.cancel", "assistant.stop_speaking" -> { pending = null; say("Okay.", "ठीक है।", Kind.CHAT, intent = p.intent) }
            "assistant.undo" -> undo?.let { u -> undo = null; val label = undoLabel; when (val o = u()) {
                is Outcome.Done -> say("Undone" + (label?.first?.let { ": ${it.trimEnd('.').replaceFirstChar { c -> c.lowercase() }} is reversed." } ?: "."), "वापस कर दिया।", intent = p.intent, screen = undoScreen ?: "car")
                is Outcome.Refused -> say("I can't undo that: ${o.reason}.", "वापस नहीं हो सकता: ${o.reason}।", Kind.REFUSED, intent = p.intent)
            } } ?: say("There's nothing to undo.", "वापस करने को कुछ नहीं है।", Kind.CHAT, intent = p.intent)
            "assistant.history" -> history.takeLast(3).map { it.first.trimEnd('.', '!', '?') }.let { h ->
                if (h.isEmpty()) say("You haven't asked me anything yet.", "आपने अभी तक कुछ नहीं कहा।", Kind.ANSWER, intent = p.intent)
                else say("You said: " + h.joinToString("; ") { "\"$it\"" } + ".", "आपने कहा: " + h.joinToString("; ") { "\"$it\"" } + "।", Kind.ANSWER, intent = p.intent) }
            "assistant.save_profile" -> say("Your settings are saved in the profile ${env.setting("profile") ?: "you're using"} as you change them.", "आपकी सेटिंग्स बदलते ही आपकी प्रोफ़ाइल में सेव हो जाती हैं।", Kind.ANSWER, intent = p.intent)
            "assistant.select_profile" -> { val f = Text.fold(p.text).lowercase()
                val to = when { Regex("\\bguest\\b|गेस्ट").containsMatchIn(f) -> "Guest"; Regex("\\bvalet\\b|वैले").containsMatchIn(f) -> "Valet"
                    Regex("\\b(?:2|two|second|dusr[aei]|do)\\b|दूसर|दो ").containsMatchIn(f) -> "Driver 2"; Regex("\\b(?:1|one|first|pehl[aei]|my|mer[aei]|own|apn[aei])\\b|पहल|मेर|अपन").containsMatchIn(f) -> "Driver 1"; else -> null }
                if (to == null) { pending = Pending.Zone(p, ttl()); say("Which profile: Driver 1, Driver 2, Guest or Valet?", "कौन सी प्रोफ़ाइल: ड्राइवर 1, ड्राइवर 2, गेस्ट या वैले?", Kind.ASK, intent = p.intent, expect = true) }
                else change("profile", to, "Switched to the profile $to.", "प्रोफ़ाइल $to चालू।", p.intent, "car") }
            else -> say("Okay.", "ठीक है।", Kind.CHAT, intent = p.intent)
        }
    }

    private fun dialog(p: Parse): Reply = when (p.intent) {
        "dialog.negated" -> { pending = null
            when {
                // "SOS" then "actually don't": the countdown stops.
                sosTurn >= turnNo - 2 && TAKE_BACK.matches(Text.fold(spokenRaw).lowercase().trim().trimEnd('.', '!')) && env.cancelSos() -> { sosTurn = -10; say("SOS cancelled.", "SOS रद्द कर दिया।", Kind.ACTION, intent = "ivi.sos.cancel") }
                // "find food nearby" then "never mind": the route goes.
                lastReply?.kind == Kind.ACTION && lastReply?.intent in NAV_DONE && TAKE_BACK.matches(Text.fold(spokenRaw).lowercase().trim().trimEnd('.', '!')) -> {
                    execute(Parse("ivi.stop"), "", emptyList()); say("Okay, route cancelled.", "ठीक है, रास्ता रद्द कर दिया।", Kind.ACTION, intent = "ivi.stop") }
                // "set climate to 19" then "never mind, leave it": what was just done is reversed.
                undo != null && undoTurn == turnNo - 1 && TAKE_BACK.matches(Text.fold(spokenRaw).lowercase().trim().trimEnd('.', '!')) -> { val u = undo!!; undo = null
                    if (u() is Outcome.Done) say("Okay, I've put it back.", "ठीक है, वापस कर दिया।", Kind.ACTION, intent = "assistant.undo", screen = undoScreen ?: "car")
                    else say("Okay, I won't.", "ठीक है, नहीं करूँगी।", Kind.CHAT, intent = p.intent) }
                else -> say("Okay, I won't.", "ठीक है, नहीं करूँगी।", Kind.CHAT, intent = p.intent)
            } }
        "dialog.confirm_yes" -> say("Okay.", "ठीक है।", Kind.CHAT, intent = p.intent)
        "dialog.confirm_no" -> if (SKIP.matches(Text.fold(p.text).trim()) && env.nowPlaying() != null) execute(Parse("media.next", text = p.text, lang = p.lang), p.text, emptyList())
            else say("Okay, I'll leave it.", "ठीक है।", Kind.CHAT, intent = p.intent)
        "dialog.ask_temperature" -> { pending = Pending.Zone(Parse("hvac.temp.set"), ttl()); say("What temperature would you like?", "कितना तापमान चाहिए?", Kind.ASK, intent = p.intent, expect = true) }
        "dialog.ask_fan" -> { pending = Pending.Zone(Parse("hvac.fan.set"), ttl()); say("Which fan speed, 1 to 3?", "फैन स्पीड कितनी, 1 से 3?", Kind.ASK, intent = p.intent, expect = true) }
        "dialog.ask_window" -> say("Which window, and open or close?", "कौन सी खिड़की, खोलनी है या बंद करनी है?", Kind.ASK, intent = p.intent, expect = true)
        "dialog.ask_door" -> say("Do you want the doors opened or closed?", "दरवाज़े खोलने हैं या बंद करने हैं?", Kind.ASK, intent = p.intent, expect = true)
        "dialog.ask_seat" -> say("What should I do with the seat: heat, ventilation, or move it?", "सीट के साथ क्या करूँ: गरम, हवा, या आगे-पीछे?", Kind.ASK, intent = p.intent, expect = true)
        // "I need help" alone: an emergency or a question? Asking costs a second; a wrong SOS call costs far more.
        "dialog.ask_help" -> { pending = Pending.Confirm(Parse("ivi.sos"), null, ttl())
            say("Is this an emergency? Say yes and I'll call for help. Or tell me what you need.", "क्या यह इमरजेंसी है? हाँ कहिए तो मदद के लिए कॉल करूँगी, या बताइए क्या चाहिए।", Kind.ASK, intent = p.intent, expect = true) }
        "dialog.ask_off" -> say("What should I turn off: the A/C, the lights or the music?", "क्या बंद करूँ: एसी, लाइट या म्यूज़िक?", Kind.ASK, intent = p.intent, expect = true)
        "dialog.ask_lighting" -> say("Which light: headlights, hazards, fog lights or the mood light?", "कौन सी लाइट: हेडलाइट, हैज़र्ड, फ़ॉग लाइट या मूड लाइट?", Kind.ASK, intent = p.intent, expect = true)
        else -> say("Could you say that another way?", "दूसरे तरीके से बोलेंगे?", Kind.ASK, intent = p.intent, expect = true)
    }

    private fun routine(p: Parse, raw: String, tokens: List<String>): Reply = when (p.intent) {
        "routine.night" -> { car.setHeadlights(HeadlightMode.AUTO); car.setMoodLight(true, 0xFFB347)
            say("Night setup: headlights on auto and a warm mood light.", "नाइट सेटअप: हेडलाइट ऑटो और हल्की मूड लाइट।", intent = p.intent, screen = "cabin") }
        "routine.entry" -> { car.setLocked(false); car.setClimateOn(true); say("Welcome in. Unlocked and the climate is on.", "स्वागत है। गाड़ी अनलॉक और क्लाइमेट चालू।", intent = p.intent, screen = "car") }
        "routine.exit" -> { car.setWindow(null, 0f); car.setLocked(true); say("Windows closed and the car is locked. See you soon.", "खिड़कियाँ बंद और गाड़ी लॉक। फिर मिलेंगे।", intent = p.intent, screen = "car") }
        "routine.all_windows_ac", "routine.blue_cool" -> { car.setWindow(null, 0f); car.setClimateOn(true); car.setAc(true)
            if (p.intent == "routine.blue_cool") car.setMoodLight(true, 0x5AA9FF)
            say("Windows closed and A/C on.", "खिड़कियाँ बंद और एसी चालू।", intent = p.intent, screen = "climate") }
        "routine.followup", "routine.relative" -> onward() ?: lastAction?.let { relative(it, +1) } ?: say("What should I change?", "क्या बदलूँ?", Kind.ASK, intent = p.intent, expect = true)
        "routine.timer" -> if (p.slots["command"]?.let { env.later((p.slots["seconds"]!!.toDouble() * 1000).toLong(), it) } == true) {
            undo = { if (env.cancelLater()) Outcome.Done else Outcome.Refused("it has already been done") }; undoLabel = "Timer" to "टाइमर"; undoScreen = null; undoTurn = turnNo
            say("Okay, I will.", "ठीक है, कर दूँगी।", intent = p.intent, screen = "stay") } else say("I can't set up timers here, but I can do it now if you like.", "टाइमर यहाँ नहीं लगा सकती, पर अभी कर सकती हूँ।", Kind.UNSUPPORTED, intent = p.intent)
        "routine.stop" -> { pending = null; say("Okay, stopped.", "ठीक है, रोक दिया।", intent = p.intent) }
        else -> say("I can't set up timers or conditions yet, but I can do it now if you like.", "टाइमर अभी नहीं लगा सकती, पर अभी कर सकती हूँ।", Kind.UNSUPPORTED, intent = p.intent)
    }

    private fun powertrainName() = when (env.powertrain) { "EV" -> "battery electric"; "HEV" -> "petrol hybrid"; else -> "petrol" }

    companion object {
        private val QUESTION = listOf("what", "which", "how", "why", "when", "where", "is there", "kya", "kaise", "kitna", "kitni", "kitne", "kaunsa", "konsa", "kab", "kyun", "kyon", "kahan", "kahaan",
            "क्या", "कैसे", "कितना", "कितनी", "कौन", "कब", "क्यों", "कहां", "कहाँ", "कहा")
        private val QUESTION_START = listOf("does", "do", "did", "was", "were", "has", "have", "can", "should", "is", "are", "tell me")
        private val HOW_TO = listOf("how do i", "how to", "how can i", "how should i", "kaise kare", "kaise karu", "kaise karte", "kaise kholte", "kaise lagaye", "kaise lagate", "kaise lagaen", "kaise use", "कैसे करें", "कैसे खोल", "कैसे लगा", "manually", "by hand")
        private val SPEC_WORDS = setOf("spec", "specification", "type", "which", "kaunsa", "konsa", "grade", "capacity", "interval", "often", "replace", "change", "torque",
            "minimum", "limit", "should", "recommended", "litre", "liter")
        private val YES = setOf("yes", "yeah", "yep", "sure", "ok", "okay", "haan", "han", "ha", "ji", "हाँ", "हां", "जी", "please", "do", "karo", "kar", "go",
            "yup", "right", "correct", "exactly", "theek", "thik", "bilkul", "sahi", "zaroor", "ठीक", "बिल्कुल", "बिलकुल", "सही", "ज़रूर", "जरूर", "करो", "कर", "दो", "ओके", "यस")
        private val MESSAGING = Regex("^(?:please )?(?:ping|shoot|drop|let) \\S+ |\\b(whatsapp|message|msg|sms|text|telegram|bhej\\w*|send|tell|bol\\w*|call)\\b|व्हाट्सएप|मैसेज|भेज")
        private val CHARGE_TIME = Regex("\\b(how long|kitna time|kitna samay|kitni der|time)\\b.*\\bcharg|\\bcharg\\w* (time|kitna time|me kitna|mein kitna|kitni der)|चार्ज.*(कितना समय|कितनी देर|टाइम)")
        private val SERVICE_WHEN = Regex("\\b(service|servicing|maintenance)\\b.*\\b(often|when|kab|due|schedule|interval|next)\\b|\\b(how often|when|kab)\\b.*\\b(service|servicing|maintenance)\\b|सर्विस")
        private val CALENDAR = Regex("\\b(calendar|agenda|meetings?|appointments?|schedule)\\b|कैलेंडर|मीटिंग")
        /** "How far is the airport" asks about a place, not the car's range. */
        private val ROUTE_Q = Regex("how far (?:away )?is (?!it\\b(?! to)|my\\b|the (?:range|battery|car)\\b|this car\\b)|how far is it to |distance to |how long (?:will it take |does it take )?to (?:reach|get to) |\\S+ (?:kitni|kitna) (?:door|dur) hai")
        /** Feature switches a vehicle profile can have (see BrainEnv.has). */
        val FEATURES = listOf("frunk", "trunk", "charge_port", "sunroof", "child_lock", "seat_heat_front_levels", "seat_heat_rear_levels", "seat_vent_front_levels",
            "steering_heat", "mood_light", "front_fog", "rear_fog", "sentry", "dashcam", "massage")
        private val FEATURES_EV = listOf("dc_charging", "charge_timer", "departure", "charge_amps", "battery_warming", "power_out", "regen_levels")
        /** "lock not unlock", "warmer not cooler", "the ventilation not the heat", "priya not mom": drop the "not …" part. */
        private val INLINE_NOT = Regex("(?<!\\b(?:do|does|did|is|are|was|were|am|can|could|will|would|should|has|have|it's|its|i'm|im|that's|why|if|or|and|but|please|just|still|why's))(\\s)not\\s+(?:the\\s+|my\\s+)?(?![a-z]+ing\\b|[a-z]+ed\\b|working|on\\b|off\\b|now\\b|yet\\b|sure\\b|today\\b|too\\b|so\\b|very\\b|that\\b|this\\b|a\\b|any\\b|to\\b|in\\b|at\\b)(?:[a-z]+(?:\\s+(?:left|right|seat|side|window|door|one|beam|heat|heating))?)(?=[\\s,.!?]|$)", RegexOption.IGNORE_CASE)
        private val EMPTY_BODY = setOf("है", "हैं", "मुझे", "करना", "करनी", "भेजना", "भेजनी", "hai", "mujhe", "karna", "karni", "bhejna", "bhejni", "please", "urgently", "abhi", "अभी", "jaldi", "जल्दी", "chahta", "chahti", "चाहता", "चाहती", "hoon", "हूँ", "हूं", "ek", "एक")
        private val DRIVE_MODE_SET = Regex("\\b(?:switch|change|set|put|go|turn on|activate|enable)\\b.*\\b(?:sport|sports|eco|comfort|normal|standard|snow|off-?road)\\s*(?:drive )?mode\\b|\\b(?:drive|driving) mode\\b.*\\b(?:to|into|in|pe|par|mein)\\s+(?:sport|sports|eco|comfort|normal|standard|snow)\\b|^(?:sport|sports|eco)\\s+mode(?:\\s+(?:on|karo|kar do|please|chalu))?$")
        private val KEEP_SO = Regex("\\b(?:chalt[aei]|chal[aei]|chalu|on|off|khul[aei]|band|bandh|jalt[aei]|jal[aei]|running|open|closed)(?: hi)? (?:rehne|rahne|rehna) d(?:o|e|ena|ijiye)\\b|(?:चलत[ाीे]|चल[ाीे]|चालू|ऑन|खुल[ाीे]|बंद|जलत[ाीे]|जल[ाीे])(?: ही)? रहने द", RegexOption.IGNORE_CASE)
        private val TAKEN_BACK = Regex("(?:\\s|,)(?:forget it|forget that|never ?mind|leave it|rehne do|rehne de|chhodo|chhod do|cancel (?:it|that|everything)|scratch that|रहने दो|(?<!मत )(?<!ना )छोडो)\\s*$")
        private val SELF_CORRECT = Regex("[,.]?\\s+(?:no wait|wait no|no no|nahi nahi|नहीं नहीं|sorry i mean|i mean|actually no|no actually|oh no|scratch that)[,.]?\\s+|[,.]?\\s+(?:no|sorry|nahi|nahin)[,.]?\\s+(?=(?:make (?:it|that)|the (?:driver|passenger|rear|front|back|left|right|other)|(?:driver|passenger|rear|front|back|left|right)(?:\\s|$)))|[,.]?\\s+actually[,.]?\\s+(?=(?:close|shut|open|turn|make|set|switch|lock|unlock|play|call|navigate|go|band|khol)\\b)", RegexOption.IGNORE_CASE)
        private val PRONOUN_FLIP = Regex("^(?:please )?(?:close|shut|open|turn|switch|lock|unlock)(?: (?:it|them|that|those|these))(?: (?:off|on|back|again|up|down|too))*$|^(?:turn|switch) (?:off|on) (?:it|them|that|those)$|^(?:ise|use|inhe|unhe|इसे|उसे|इन्हें|उन्हें) (?:band|bandh|khol|बंद|खोल) (?:karo|kar do|do|करो|कर दो|दो)$")
        private val MOODS = setOf("romantic", "sad", "happy", "relaxing", "party", "chill", "upbeat", "calm", "lofi", "devotional", "bollywood", "punjabi", "jazz", "rock", "classical", "workout", "retro", "old", "love", "soft", "peaceful", "energetic", "dance", "sufi", "ghazal", "english", "hindi", "trending", "90s", "80s")
        private val MANUAL_VAGUE = Regex("(?:hey gem )?(?:what does|what's in|what is in|what do you know from|tell me (?:something )?(?:from|about)|read(?: me)?|explain|summari[sz]e) (?:the|my|this)? ?(?:car'?s? |owner'?s? )?manual(?: say| says)?|(?:the |car )?manual (?:mein kya hai|me kya hai|padho|padh ke sunao|batao|sunao)|मैनुअल (?:में क्या है|पढो|पढ के सुनाओ|बताओ|सुनाओ)")
        private val READING = Regex("\\b(?:status|level|temperature|temp|pressures?|range|speed|percentage|positions?|warnings?|mode|life|wear|occupancy|quality|codes?|distance)\\b|स्थिति|तापमान|दबाव|स्तर")
        private val ABOUT = Regex("(?:please )?(?:tell me (?:something |more |a bit )?about|what about|explain|talk about|what should i know about|info on|information about) (?:the |my |this car's |the car's )?([\\p{L} ]{3,30})|([\\p{L} ]{3,30}) (?:ke|ki|का|के|की) (?:baare|bare|बारे) (?:mein|me|में) (?:batao|bataiye|बताओ|बताइए|samjhao|समझाओ)")
        private val PROVIDER_NAMES = mapOf("spotify" to "Spotify", "ytmusic" to "YouTube Music", "youtube" to "YouTube", "jiosaavn" to "JioSaavn",
            "amazonmusic" to "Amazon Music", "wynk" to "Wynk Music", "radio" to "the radio")
        private val DELAY_WORDS = mapOf("a" to 1.0, "an" to 1.0, "half an" to 0.5, "half" to 0.5, "aadhe" to 0.5, "आधे" to 0.5, "few" to 3.0, "a few" to 3.0, "a couple of" to 2.0)
        private val DELAY = Regex("(?<= )(?<! for )(?:in |after )?(\\d+(?:\\.\\d+)?|a couple of|a few|half an|an?|aadhe|आधे|[a-z]+|[\\u0900-\\u097f]+) (seconds?|secs?|minutes?|mins?|hours?|minat|ghante|ghanta|सेकंड|सेकेंड|मिनट|घंटे|घंटा)(?: (?:baad|mein|me|ke baad|later|from now|बाद|में|के बाद))?(?= )")
        private val THIRD = setOf("third", "3", "3rd", "three", "teesra", "teesri", "tisra", "tisri", "teen", "last", "aakhri", "तीसरा", "तीसरी", "तीसरे", "तीन", "आखिरी")
        /** What agreement between the recognisers is worth, and the support below which a reading stands alone (see [weigh]). */
        private const val AGREE = 0.6; private const val LONE = 0.2; private const val STEADY = 0.6; private const val SCRAP = 0.4
        private val NOTHING = Nlu.Reading(0.0, "unknown", false, emptyMap())
        private val LATIN = Regex("[a-z]{3}", RegexOption.IGNORE_CASE)
        /** Commands that carry somebody's own words: a name, a place, a song, a message, a note. */
        private val UNLOCK_SAID = Regex("\\b(?:un ?lock\\w*|open|khol\\w*|khul\\w*|release)\\b|(?:अन|आन|उन) ?लॉक|खोल|खुल|ओपन", RegexOption.IGNORE_CASE)
        /** What reaches somebody else is asked about, however steadily it was heard. */
        private val TO_OTHERS = Regex("^ivi\\.(?:call|send|reply|share|sos)")
        private val FREE_WORDS = Regex("^(?:ivi\\.(?:destination|nearby|call|send|reply|stopover|search)|media\\.content|note|app\\.open|assistant\\.(?:weather|calc))")
        private val HARMLESS = Regex("^(?:dialog|assistant|manual|status|note|calc)\\b|^media\\.(?:next|previous|pause|resume|play)$")
        private val RISKY = listOf("body.", "window.", "seat.forward", "seat.back", "seat.fold", "seat.unfold", "seat.recline", "seat.raise", "seat.lower", "seat.slide", "seat.memory", "steering.reach", "steering.tilt",
            "ivi.call", "ivi.send", "ivi.reply", "ivi.sos", "ivi.share", "ice.engine", "ice.remote", "security.", "ev.connector", "ev.charging", "mirror.fold")
        /** Tele-MANAS, the Indian health ministry's free helpline, day and night (mohfw.gov.in). */
        private const val HELPLINE = "14416"
        /** Names for the commands the catalogue words awkwardly (or not at all). */
        private val DANGLING = Regex("\\b(?:for|to|by|at|as a|about|from|with)\\s*$", RegexOption.IGNORE_CASE)
        /** The same words, whatever the capitals and full stops. */
        fun sameWords(a: String, b: String): Boolean = bare(a).let { it.isNotEmpty() && it == bare(b) }
        private fun bare(s: String) = Text.fold(s).filter { it.isLetterOrDigit() || it.code in 0x0900..0x0963 }
        private val CHOICE_NAMES = mapOf(
            "media.repeat" to ("repeat this song" to "यह गाना दोहराऊँ"), "media.shuffle" to ("shuffle the songs" to "गाने शफ़ल करूँ"), "media.video" to ("play a video" to "वीडियो चलाऊँ"), "media.radio.on" to ("turn on the radio" to "रेडियो चलाऊँ"), "media.source.am" to ("play AM radio" to "एएम रेडियो लगाऊँ"),
            "comfort.tired" to ("help you stay alert" to "आपको चुस्त रखूँ"), "ivi.sos" to ("call for help" to "मदद के लिए कॉल करूँ"), "ivi.share_location" to ("share where you are" to "आपकी लोकेशन भेजूँ"), "ivi.reply" to ("reply to the message" to "मैसेज का जवाब दूँ"), "note.alarm" to ("set an alarm" to "अलार्म लगाऊँ"),
            "ivi.eta" to ("tell you when you'll arrive" to "बताऊँ कब पहुँचेंगे"), "ivi.distance" to ("tell you how far it is" to "बताऊँ कितनी दूर है"), "media.content.seek" to ("jump to a point in the song" to "गाने में आगे-पीछे करूँ"),
            "ivi.home" to ("take you home" to "घर ले चलूँ"), "body.locate" to ("find your car" to "आपकी गाड़ी ढूँढूँ"), "ivi.calendar" to ("show your appointments" to "आपके अपॉइंटमेंट दिखाऊँ"), "ivi.reminder" to ("set a reminder" to "रिमाइंडर लगाऊँ"),
            "comfort.hot" to ("cool the cabin" to "केबिन ठंडा करूँ"), "comfort.cold" to ("warm the cabin" to "केबिन गरम करूँ"), "media.now_playing" to ("say what's playing" to "बताऊँ क्या चल रहा है"),
            "media.like" to ("like this song" to "यह गाना पसंद करूँ"), "ivi.where" to ("show where you are" to "बताऊँ आप कहाँ हैं"), "ivi.call" to ("call someone" to "किसी को कॉल करूँ"), "ivi.send" to ("send a message" to "मैसेज भेजूँ"),
            "ivi.read" to ("read your messages" to "मैसेज पढ़ूँ"), "ivi.destination" to ("start navigation" to "रास्ता शुरू करूँ"), "ivi.nearby" to ("find a place nearby" to "आसपास की जगह ढूँढूँ"), "ivi.recent_calls" to ("show recent calls" to "हाल की कॉल दिखाऊँ"),
            "ivi.call_back" to ("call back" to "वापस कॉल करूँ"), "app.open" to ("open an app" to "ऐप खोलूँ"), "app.close" to ("close the app" to "ऐप बंद करूँ"), "app.home" to ("go to the home screen" to "होम स्क्रीन पर जाऊँ"),
            "app.settings" to ("open settings" to "सेटिंग्स खोलूँ"), "hvac.ac.get" to ("check the A/C" to "एसी की स्थिति बताऊँ"), "hvac.temp.set" to ("set the temperature" to "तापमान सेट करूँ"), "hvac.fan.set" to ("set the fan speed" to "फैन की स्पीड सेट करूँ"),
            "media.content.song" to ("play a song" to "गाना चलाऊँ"), "media.content.artist" to ("play an artist" to "किसी कलाकार के गाने चलाऊँ"), "media.content.search" to ("play some music" to "म्यूज़िक चलाऊँ"), "media.content.playlist" to ("play a playlist" to "प्लेलिस्ट चलाऊँ"),
            "media.content.album" to ("play an album" to "एल्बम चलाऊँ"), "media.volume.set" to ("set the volume" to "वॉल्यूम सेट करूँ"), "media.radio.set" to ("tune the radio" to "रेडियो लगाऊँ"), "ui.brightness.set" to ("change the screen brightness" to "स्क्रीन की ब्राइटनेस बदलूँ"),
            "cabin.brightness.ambient.set" to ("change the ambient light's brightness" to "एम्बिएंट लाइट की चमक बदलूँ"), "cabin.color.ambient.set" to ("change the ambient light's colour" to "एम्बिएंट लाइट का रंग बदलूँ"),
            "window.set" to ("set a window part-way" to "खिड़की थोड़ी खोलूँ"), "ev.limit.set" to ("set the charge limit" to "चार्ज लिमिट सेट करूँ"), "ev.amps.set" to ("set the charging current" to "चार्जिंग करंट सेट करूँ"), "ev.time.set" to ("schedule charging" to "चार्जिंग का समय सेट करूँ"),
            "ev.departure.set" to ("set a departure time" to "निकलने का समय सेट करूँ"), "note.add" to ("take a note" to "नोट लिखूँ"), "note.reminder" to ("set a reminder" to "रिमाइंडर लगाऊँ"), "assistant.weather" to ("tell you the weather" to "मौसम बताऊँ"))
        /** Command and filler words that are never part of a place, song or app name. */
        private val LEFTOVER_STOP = ("a an the to me my mine i we us our you your it is are be can could would will shall please kindly just now then for of on in at by with and or so hey gem okay ok uh um umm er hmm oh yaar bhai zara haan na ji achha accha matlab abhi " +
            "go going take taking get head drive driving navigate navigation nav route directions direction guide lead show find set start begin put want need like let lets way place spot destination map maps from here there " +
            "le lo chalo chal chalna chalein chalen jao jana jaana jaane rasta raasta raste lagao laga lagado dikhao dikha batao karo kar kardo do de dena hai hain ko ka ki ke tak par pe se mein mujhe hume humein hamein wala wali " +
            "play playing song songs track tracks music gaana gaane gana gane bajao baja sunao suna sunna chalao chala album playlist artist by some something open launch app application kholo khol khola kholna stop add " +
            "ले चलो चल चलें चलिए चलना जाओ जाना है रास्ता लगाओ लगा दो दिखाओ दिखा बताओ करो कर को का की के तक पर पे से में मुझे हमें गाना गाने बजाओ बजा सुनाओ सुना चलाओ चला खोलो खोल ऐप ज़रा जरा प्लीज प्लीज़ कृपया जेम यार हां हाँ अभी नेविगेशन नेविगेट रूट एक").split(' ').toSet()
        private val APP_NAMES = mapOf("notes" to ("Notes and reminders" to "नोट्स"), "music" to ("Music" to "म्यूज़िक"), "settings" to ("Settings" to "सेटिंग्स"),
            "phone" to ("Phone" to "फ़ोन"), "messages" to ("Messages" to "मैसेज"), "manual" to ("the car manual" to "कार मैनुअल"), "maps" to ("Maps" to "मैप्स"), "youtube" to ("YouTube" to "यूट्यूब"), "ytmusic" to ("YouTube Music" to "यूट्यूब म्यूज़िक"), "spotify" to ("Spotify" to "स्पॉटिफ़ाई"),
            "whatsapp" to ("WhatsApp" to "व्हाट्सएप"), "telegram" to ("Telegram" to "टेलीग्राम"), "netflix" to ("Netflix" to "नेटफ़्लिक्स"), "camera" to ("Camera" to "कैमरा"),
            "calendar" to ("your calendar" to "कैलेंडर"))
        /** "Can you open my window?" is a request, not a question. */
        private val NO_REMARK = Regex("^no (?:lights?|sound|cars?|doors?|traffic|parking|one|signal|network|charge|fuel|petrol)\\b")
        private val OFF_WORD = Regex("^(?!ice\\.).*\\.(?:off|pause|stop|close)$")
        private val NO_NOUN = Regex("^(?:lights?|music|sound|cars?|windows?|doors?|heat|heating|air|traffic|parking|navigation|directions|more|one|signal|network|charge|fuel|petrol)\\b", RegexOption.IGNORE_CASE)
        private val CORRECTION_LEAD = Regex("^(?:no+|nope|nah|nahi|nahin|नहीं|नही|wait|ruko|रुको|actually|instead|sorry|oh)(?:[\\s,]+(?:no|nahi|wait|actually|sorry|i mean|instead))*[\\s,]+", RegexOption.IGNORE_CASE)
        private val UNDO_THAT = Regex("(?:please )?(?:never ?mind|cancel(?: that| it)?|scratch that|forget (?:it|that)|undo(?: that| it)?|take it back|go back|rehne do|rehne de|chhodo|chhod do|wapas karo|wapas kar do|(?:wapas |vapas )?pehle jaisa(?: hi)?(?: kar do| karo| rakho| kar dena)?|put it back(?: (?:how|the way|like|to how) it was)?|(?:make it |set it )?(?:how|the way|like) it was(?: before)?|रहने दो|छोडो|वापस करो|(?:वापस )?पहले जैसा(?: कर दो| करो)?|कैंसल)(?: please| then| actually)?")
        private val HOME_OK = Regex("\\b(?:take|navigate|go|drive|route|directions|raasta|jaana|chalo|reach|call|remind|reminder|note|likho|yaad|message|text|tell|buy|garage)\\b|याद|नोट|मैसेज|चलो|रास्ता")
        private val SWITCH_ON = Regex("\\b(?:on|start|chalu|chala\\w*|run|enable|activate|going|get the|put the|use|ac|a c)$|\\b(?:on|start|chalu|chala\\w*|run|enable|activate)\\b|ऑन|चालू|चला")
        private val SEND_TALK = Regex("(?:(?:yes|yeah|ok|okay|haan|no|nahi|please|actually|wait)[ ,]+)*(?:send (?:it|that|now)|go ahead|bhej do|bhejo|bhej dena|(?:don'?t|do not) send(?: it| that)?|cancel (?:it|that|the message)|mat bhejo|mat bhejna|भेज दो|मत भेजो)(?: please| now)?")
        private val CARRY_ON = Regex("(?:(?:ok|okay|now|ab|alright|please|you can)[ ,]+)*(?:carry on|continue|keep going|go on|resume|go ahead|start (?:it )?again|play (?:it )?again|phir se (?:chalu|chala|shuru|laga|baja)\\w*(?: \\w+){0,2}|(?:wapas |vapas )(?:chalu|chala|laga)\\w*(?: \\w+){0,2}|फिर से (?:चालू|चला|लगा|बजा)\\S*(?: \\S+){0,2})(?: please| now)?")
        private val KIDDING = Regex("\\b(?:just kidding|kidding|only joking|just joking|i was joking|mazaak kar raha|mazak kar raha|मजाक)\\b")
        private val DROP_REQUEST = Regex("^(?:please )?(?:never ?mind(?: the| about| that)?|forget (?:about )?(?:the|that|my)|cancel (?:that|this) [a-z ]*(?:request|thing|idea|command)|don'?t|do not|never|mat)\\b")
        private val MEDIA_WORDS = Regex("\\b(?:play|plays|playing|baja|bajao|bajado|chala|chalao|chalado|laga|lagao|lagado|suna|sunao|listen|music|song|songs|gaana|gaane|gana|gane|geet|track|tracks|album|playlist|artist|radio|podcast|spotify|youtube|jiosaavn|gaana app|resume|unpause|tune|tunes|beats|mix|bhajan|ghazal|qawwali)\\b|बजा|चला|लगा|सुना|गाना|गाने|म्यूज़िक|म्यूजिक|संगीत|(?<!स्)प्ले|गीत")
        private val YES_NO = Regex("\\b(?:hai|hain|he)\\s+(?:ya|kya)\\b|\\bya\\s+(?:nahi|nahin|nhi|band|bandh|off|on|khula|khuli|khule|open|closed|lock|locked)\\b|\\b(?:on|off|band|bandh|khula|khuli|khule|chalu|chal raha|chal rahi|locked|unlocked|open|closed)\\s+(?:hai|hain|he|h)(?:\\s+(?:kya|na|ki nahi|ya nahi))?\\s*$|\\b(?:hai|hain) na\\s*$|\\btoh nahi\\b|\\btell me (?:if|whether)\\b|\\bcheck (?:if|whether)\\b|\\bdo you know if\\b|है या|हैं या|या नहीं|या बंद|या ऑफ|या ऑन|(?:चालू|बंद|खुला|खुली|खुले|लॉक|ऑन|ऑफ)\\s+(?:है|हैं)(?:\\s*(?:क्या|ना|न))?\\s*$|^क्या\\s")
        private val DO_IT = Regex("\\b(?:karo|kar do|kardo|kar dijiye|kijiye|kholo|khol do|lagao|chalao|band kar|chalu kar)\\b|करो|कर दो|खोलो|लगाओ|चलाओ")
        /** Reversible actions that are fine to just do when the reading is likely but not certain. */
        private val LOW_RISK = listOf("ivi.answer", "media.", "hvac.", "seat.heat", "seat.vent", "steering.heat", "cabin.", "light.headlights", "light.fog", "light.front_fog", "light.rear_fog", "light.highbeam", "wiper.", "washer.", "body.child_lock.on", "body.childLock.on", "display.", "ui.")
        private val REQUEST_START = Regex("(?:,|\\bso|\\band|\\w)\\s+(?=(?:please )?(?:turn|switch|open|close|shut|set|lock|unlock|start|stop|play|call|take us|take me|navigate) (?:the|on|off|up|down|to|my|some|a|all)\\b)", RegexOption.IGNORE_CASE)
        private val RING = Regex("^(?:please |zara )?(?:ring|phone|dial|buzz)(?: up)? (?=(?:my |[a-z]+\\b(?: please)?\\.?$))", RegexOption.IGNORE_CASE)
        private val VAGUE_FILLER = setOf("the", "a", "an", "please", "plz", "it", "that", "this", "to", "ko", "ka", "ki", "ke", "bit", "little", "thoda", "thodi", "zara", "just", "hmm", "ise", "isko", "gem", "of", "na", "yaar", "bhai", "make", "turn", "take", "bring", "put", "set",
            "karo", "kar", "do", "kardo", "dena", "kijiye", "more", "notch", "my", "meri", "mera", "थोड़ा", "थोडा", "थोड़ी", "ज़रा", "जरा", "को", "का", "की", "करो", "कर", "दो", "इसे", "इसको", "प्लीज", "ना", "यार")
        private val VAGUE = listOf(
            Regex("neeche|नीचे") to listOf("window.lower", "media.volume_down", "hvac.relative.cooler"),
            Regex("upar|ऊपर") to listOf("window.raise", "media.volume_up", "hvac.relative.warmer"),
            Regex("down|lower|less|decrease|reduce|kam|dheema|dheere|कम|धीमा|धीरे") to listOf("media.volume_down", "hvac.relative.fan_down", "hvac.relative.cooler"),
            Regex("up|higher|more|zyada|jyada|badhao|badha|tez|ज्यादा|ज़्यादा|बढाओ|बढ़ाओ|तेज") to listOf("media.volume_up", "hvac.relative.fan_up", "hvac.relative.warmer"),
            Regex("(?:brightness )?(?:lights?|batti|lamp|लाइट|लाइटें|बत्ती)(?: brightness)?") to listOf("light.headlights.on", "cabin.light.driver_read.on", "cabin.light.ambient.on"),
            Regex("seats?|सीट") to listOf("seat.heat.on", "seat.vent.on", "seat.forward"))
        private val CALL_PLEASE = Regex("^(call .+?),? (?:please|plz|pls|na|zara)[.!]?$", RegexOption.IGNORE_CASE)
        private val ASKS_NICELY = Regex("\\b(?:ghatao|badhao|kam karo|tez karo)\\s*$|(?:घटाओ|बढाओ|कम करो)\\s*$|\\b(?:kar|khol|chala|laga|baja|badha|ghata|de|daal|bhej|hata|rok|jala|bujha|rakh|on|off|set|band|start|stop) (?:sakt[ei] (?:ho|hain)|do ?ge|do ?gi|denge|dengi|sakoge|sakogi|paoge)\\b|(?:कर|खोल|चला|लगा|बजा|बढा|घटा|दे|हटा|रोक|जला|बुझा|रख) (?:सकत[ेी] (?:हो|हैं)|दोगे|दोगी|देंगे|देंगी|पाओगे)|\\b(?:is it possible|is there (?:a|any) way|would it be possible|any chance you)\\b|^(?:do you think you (?:can|could)|how about|shall we|why don'?t (?:you|we)) ")
        private val ENDS_IN_REQUEST = Regex("(?:\\b(?:kar|khol|laga|chala|jala|bujha|baja|badha|ghata|rok|hata|band|maar|daal|de|set|on|off) ?(?:do|dena|dijiye|dijie|dein|de|na|lo|karo|kariye|kijiye)|कर दो|कर दीजिए|करें|कीजिए|कीजिये|करो|खोलो|खोल दो|लगाओ|चलाओ|बढाओ|दीजिए|कर दे)(?: (?:please|na|yaar|bhai|jaldi(?: se)?|abhi|ab|प्लीज|प्लीज|ना|यार))*$|(?:^let|[ ,](?:so|and|please|just|then|now))(?: please| just)* (?:the |turn|switch|set|put|open|close|shut|start|stop|clear|warm|cool|heat|fix|kill|get|make|lock|unlock|fold|dim|activate|enable|tilt|recline|move|push|pull|slide|lower|raise|roll|crank|bring|give|play|show) ?\\S+|\\bturn (?:it|them|that) (?:on|off|up|down)(?: please| now)*$")
        private val CAPABLE = Regex("\\b(?:gaadi|gadi|car)\\b.*\\b(?:sakti|sakta) hai\\b|(?:गाडी|कार).*(?:सकती|सकता) है|^can (?:this|the|my) (?:car|vehicle)\\b", RegexOption.IGNORE_CASE)
        private val DID_I = Regex("^(?:did|have|had) (?:i|we) (?:close|shut|lock|open|leave|left|turn|switch|closed|locked|turned|switched)\\b|\\bkya (?:maine|humne)\\b|\\b(?:maine|humne)\\b.*\\b(?:kiya|kiye|ki|di|diya) (?:kya|na|tha kya|thi kya)$|^क्या मैंने|मैंने .*(?:किया|की|दी) (?:क्या|ना)$", RegexOption.IGNORE_CASE)
        private val IT_IS = Regex("(?:oh |hey |look |i think |is there |there )?(?:the |my )?(?:[a-z]+ ){1,3}(?:is|are) (?:still |already |wide |half )?(?:open|closed|shut|on|off|locked|unlocked)")
        /** Said with nothing to answer while music plays, "skip" is about the song. */
        private val SKIP = Regex("(?:please )?skip(?: it| that)?(?: please| karo| kar do)?[.!]?")
        private val SURELY_STORY = Regex("^(?:if (?:i|we|he|she|they) (?:had|were|was)|remember when|did you (?:see|hear)) ")
        /** Thinking aloud about some other time: "I might open the sunroof later", "we should have closed the windows". */
        private val SOME_OTHER_TIME = Regex("^(?:maybe |perhaps |i think |i guess |later )?(?:i|we) (?:(?:might|may)(?! (?:need|want|have|be|get)\\b)|(?:should|could|would|must) have|(?:should|could|would)'ve|was (?:going|about|thinking|planning)|were (?:going|about|thinking|planning)|used to)\\b|^(?:i|we)(?:'ll| will| am going to|'m going to)\\b.*\\b(?:later|tomorrow|next (?:week|month|time|summer|winter)|someday|one day)$")
        /** Something in a house, not in the car. */
        private val AT_HOME = Regex("\\b(?:in|at) (?:my|our) (?:shop|store|office|school|clinic|factory|garage|garden|building|society|village)\\b|\\b(?:office|shop|dukaan|dukan|school|factory|kitchen|bedroom|hall|gym|mandir)(?:'s)? (?:ki |ka |ke )(?:lights?|batti|fan|pankha|ac|tv|darwaza|door|computer|machine)\\b|\\b(?:office|shop|school|classroom|kitchen|garden|balcony) (?:lights?|fans?|ac|tv|computer)\\b|(?:ऑफिस|दुकान|स्कूल|दफ्तर) (?:की|का|के) (?:लाइट|बत्ती|पंखा|एसी|टीवी|कंप्यूटर)|\\b(?:at (?:my |our |the )?(?:home|house|place|flat)|in (?:my|our|the) (?:house|bedroom|kitchen|living room|flat|bathroom|hall)|(?:bedroom|kitchen|living room|bathroom|house|home)(?:'s)? (?:light|fan|ac|door|tv|geyser)s?|geyser|washing machine|ghar (?:ki|ka|ke|mein|me|pe|par) .*(?:light|lights|batti|fan|pankha|ac|tv|darwaza|door|geyser|machine|pump)|kamre (?:ki|ka) (?:light|batti|fan|pankha|ac))\\b|(?:घर|कमरे|रसोई|किचन|बेडरूम) (?:की|का|के|में|पर) .*(?:लाइट|बत्ती|पंखा|एसी|टीवी|दरवाजा|दरवाजा|गीजर|मशीन)|गीजर|वॉशिंग मशीन")
        private val STORY = Regex("^(?:(?:and|so|but|oh|well|then|yesterday|once|last (?:night|week|time|month|year)|this morning),? )*(?:he|she|they|we|his|her|their|our|my (?!seat|side|window|door|ac|temperature|music|phone|screen|car)\\w+|the (?!\\w+ was (?:better|fine|good|warmer|cooler|louder|quieter))\\w+|somebody|someone|everyone)\\b.* ?\\b(?:was|were|had|did|didn't|turned|opened|closed|left (?:the|a|my|his|her|it|all|me|us|for|without|early)|broke|told|saved|got|forgot|kept|died|drove|went|always|used to|worked|stopped|ran|should buy|should get)\\b(?! (?:better|too))" +
            "|^(?:i (?:love|like|hate) (?:driving|it when|when|how)|i (?:told|asked|burned|drove|used to|remember) )" +
            "|\\bused to\\b|^(?:usko|unko|usne|unhone|unhe|उसको|उनको|उसने|उन्होंने|उन्हें) " +
            "|\\b(?:yesterday|last (?:night|week|month|year)|when (?:we|i|he|she|they) (?:was|were|went|got|had))\\b" +
            "|(?<!\\bsoch raha |\\bsoch rahi |chahta |chahti |chahte |चाहता |चाहती |चाहते |सोच रहा |सोच रही )(?<= )(?:tha|thi|the|था|थी|थे)$")
        private val A_REQUEST = Regex("(?<! to | i | would | he | she | they | we )(?<= )(?:turn|switch|set|open|close|shut|start|stop|put|roll|take|make) (?:the|on|off|up|down|it|my|us|me)\\b|\\b(?:wants?|needs?|please|can you|could you|will you|would you|remind|play|call|message|text|navigate|karo|kardo|kar do|kijiye|kholo|khol do|chalao|batao|dikhao|sunao|lagao|undo|again|now|put it|turn it|open it|close it|kya|kitn[aie]|kab|kaun|kahan|what|which|how|why|when did|who)\\b|(?:करो|कर दो|कीजिए|खोलो|खोल दो|चलाओ|बताओ|दिखाओ|लगाओ|सुनाओ|प्लीज|क्या|कितन[ाीे]|कब|कौन|कहां|कहाँ|वापस|फिर से)(?= |$)")
        private val HAS_IT = Regex("^(?:hey gem |gem )?(?:does (?:this|the|my|our) (?:car|vehicle|one) (?:have|come with|support)|is there (?:a|an|any) .* in (?:this|the|my) car|do (?:we|i) have (?:a |an )?.* in (?:this|the|my) car)\\b|^(?:is|iss|meri|hamari|apni|इस|मेरी|हमारी) (?:gaadi|gadi|car|गाड़ी|गाडी|कार) (?:mein|me|main|में) .* (?:hai|hain|है|हैं)(?: kya| ya nahi| क्या| या नहीं)?$|^(?:kya|क्या) (?:is|iss|meri|इस|मेरी) (?:gaadi|gadi|car|गाड़ी|गाडी|कार) (?:mein|me|में) ")
        private val EQUIPMENT = linkedMapOf(
            Regex("\\b(?:frunk|front trunk|front boot)\\b|फ्रंक") to ("frunk" to ("a front trunk" to "आगे का ट्रंक")),
            Regex("\\b(?:charge port|charging port|charge point)\\b|चार्ज पोर्ट|चार्जिंग पोर्ट") to ("charge_port" to ("a charge port" to "चार्ज पोर्ट")),
            Regex("\\bsun ?roof\\b|सनरूफ") to ("sunroof" to ("a sunroof" to "सनरूफ")),
            Regex("\\b(?:v2l|power outlet|vehicle to load)\\b") to ("power_out" to ("a power outlet" to "पावर आउटलेट")), Regex("\\bfast charg\\w*|फ़ास्ट चार्ज|फास्ट चार्ज") to ("dc_charging" to ("fast charging" to "फ़ास्ट चार्जिंग")),
            Regex("\\bmassag\\w*|मसाज") to ("massage" to ("massage seats" to "मसाज सीट")),
            Regex("\\b(?:heated steering|steering (?:wheel )?heat\\w*)|स्टीयरिंग हीट") to ("steering_heat" to ("a heated steering wheel" to "गरम होने वाला स्टीयरिंग")),
            Regex("\\b(?:ventilated seats?|seat ventilation|cooled seats?|seat cooling)\\b|सीट वेंटिलेशन") to ("seat_vent_front_levels" to ("ventilated front seats" to "हवादार सीटें")),
            Regex("\\b(?:heated seats?|seat heat\\w*)\\b|सीट हीट") to ("seat_heat_front_levels" to ("heated front seats" to "गरम होने वाली सीटें")),
            Regex("\\b(?:ambient|mood) light\\w*|एंबिएंट लाइट") to ("mood_light" to ("ambient lighting" to "एंबिएंट लाइट")),
            Regex("\\bdash ?cam\\b|डैशकैम") to ("dashcam" to ("a dashcam" to "डैशकैम")),
            Regex("\\bchild locks?\\b|चाइल्ड लॉक") to ("child_lock" to ("child locks" to "चाइल्ड लॉक")),
            Regex("\\brear fog\\b") to ("rear_fog" to ("rear fog lights" to "पीछे की फ़ॉग लाइट")),
            Regex("\\bfog (?:light|lamp)s?\\b|फॉग लाइट") to ("front_fog" to ("front fog lights" to "फ़ॉग लाइट")))
        private val NOT_A_COMMAND = Regex("\\b(said no one|no one said|nobody said|who said|he said|she said|they said|i hate|i enjoy|i wish|on the news|in the news)\\b")
        private val OUT_OF_SCOPE = Regex("\\b(order|buy|purchase|swiggy|zomato|amazon|flipkart|uber|ola cab|book a (?:cab|table|ticket|flight|hotel|taxi|room)|book (?:me )?a (?:room|stay)|shares|stocks|transfer (?:money|\\d+|[a-z]+ (?:thousand|hundred|lakh))|send money|pay (?:my|the|a)|bill payment|recharge my|upi|paytm|gpay|phonepe|rupees to)\\b")
        private val OTHER_ONE = Regex("\\b(the other one|other one|another one|the other side|dusri wali|doosri wali|dusra wala|doosra wala|दूसरी वाली|दूसरा वाला)\\b")
        private val POLITE = Regex("^(?:(?:hey |ok |okay )?(?:can|could|would|will) (?:you|u)|please|kindly|can we|could we)\\b")
        private val CAL_ADD = Regex("(?:calendar|कैलेंडर).*(?:daalo|dalo|add|जोड़|जोड|डाल|event|इवेंट)|\\b(?:add|schedule|create|book)\\b.*\\b(?:workshop|meeting|event|appointment|dinner|lunch|service|कार्यशाला|मीटिंग)\\b|(?:मीटिंग|कार्यशाला|वर्कशॉप).*(?:शेड्यूल|कैलेंडर)|कैलेंडर इवेंट|meeting (?:schedule|banao|banana)", RegexOption.IGNORE_CASE)
        private val CANCEL_NOW = Regex("\\b(cancel|forget it|never ?mind|rehne do|rehne de|chhod do|chhodo|ruk jao|abort|leave it)\\b|रहने दो|(?<!मत )(?<!ना )छोडो|कैंसल|रुक जाओ")
        private val CANCEL = setOf("cancel", "stop", "never", "rehne", "chhodo", "रहने", "छोड़ो", "कैंसल")
        private val SOS_WORDS = listOf("sos", "emergency help", "emergency madad", "emergency mein", "आपात मदद", "आपातकालीन मदद", "आपातकाल", "ambulance chahiye", "ambulance help", "need an ambulance", "call an ambulance", "एम्बुलेंस बुलाओ", "एम्बुलेंस चाहिए", "एंबुलेंस", "behosh", "बेहोश", "medical emergency", "injured", "ghayal", "घायल", "dhuan bhar", "धुआँ भर", "smoke in the cabin", "car is on fire", "gaadi mein aag", "गाड़ी में आग", "emergency", "call ambulance", "ambulance bulao", "accident", "i've had an accident", "बचाओ", "bachao", "एक्सीडेंट", "इमरजेंसी", "एम्बुलेंस",
            "heart attack", "chest pain", "can't breathe", "cannot breathe", "cant breathe", "unconscious", "fainted", "having a stroke", "badly hurt", "bleeding badly",
            "seene mein dard", "saans nahi", "dil ka daura", "call police", "difficulty breathing", "trouble breathing", "serious collision", "head-on collision", "life threatening", "urgent medical", "साँस लेने में तकलीफ", "सांस लेने में तकलीफ", "गंभीर टक्कर", "गंभीर दुर्घटना", "दुर्घटना हो गई", "call the police", "police bulao", "call 112", "call 100", "call 108", "call fire brigade", "call the fire brigade",
            "crash happened", "had a crash", "i crashed", "we crashed", "just crashed", "car crashed", "hit by a car", "got hit by a car", "gaadi thok di", "टक्कर हो गई", "पुलिस बुलाओ", "हार्ट अटैक", "सीने में दर्द", "सांस नहीं")
        /** Nearly an accident, or one to avoid: "accident hote hote bacha", "warna accident ho jayega", "emergency kit". */
        private val SOS_NEARLY = Regex("(?:accident|एक्सीडेंट) (?:hote hote|hone se|होते होते|होने से)|(?:warna|nahi to|otherwise|before|वरना|नहीं तो) .*(?:accident|एक्सीडेंट)|(?:accident|एक्सीडेंट) (?:kar dega|kar denge|ho jayega|ho sakta|कर देगा|हो जाएगा|हो सकता)|(?:emergency|इमरजेंसी) (?:kit|किट|room|gate|lane|wali|वाली|लाइट|light|batti|बत्ती|blinker)|\\b(?:almost|nearly) (?:an? )?(?:accident|crash|heart attack)|heart attack de d")
        private val SOS_ADVICE = Regex("kya karna chahiye|kya karein|kya karen|kya kare|kya karu|kya karoon|क्या करना चाहिए|क्या करें|what should i do|what do i do|what to do|what should we do|ke baad kya|के बाद क्या")
        private val SOS_ALONE = setOf("help me", "help help", "please help me", "मदद करो", "बचाओ", "madad karo", "bachao")
        /** Manual and feature questions that only mention the word. */
        private val SOS_NOT = listOf("never mind", "nevermind", "cancel", "don't call", "dont call", "do not call", "don't need", "kidding", "joking", "play sos", "play the sos", "by abba", "sos song", "what does", "nahi chahiye", "not needed", "no emergency", "not an emergency", "not emergency", "नहीं चाहिए", "स्थिति नहीं", "emergency nahi", "don't need", "dont need", "film mein", "caught fire", "on fire", "firefighter", "fire engine", "आग लग", "aag lag", "quoted speech", "test sentence", "no action please", "एक्शन नहीं", "action nahi", "koi injured nahi", "कोई घायल नहीं", "कोई इमरजेंसी नहीं", "not asking for emergency", "not reporting", "एसओएस नहीं", "sos nahi", "emergency request nahi", "help me understand", "help me decide", "help me choose", "help me pick", "help me find", "help me with my", "इमरजेंसी नहीं", "emergency nahi", "not reporting one", "एम्बुलेंस कहा", "what would", "if i ever", "what happens", "नो इमरजेंसी", "no emergency", "ka matlab", "not reporting", "emergency route", "hua nahi", "nahi hua", "didn't happen", "no accident", "not a crash", "emergency exit", "emergency brake", "emergency contact", "फ़िल्म", "फिल्म", "brake", "light", "flasher", "hazard", "number", "contact", "kit", "setting", "what is", "what's", "how", "kya hai", "kaise", "क्या है", "कैसे", "triangle", "button", "assist", "lane", "steering", "indicator", "blinker", "signal", "इंडिकेटर", "सिग्नल", "बत्ती", "बत्तिय", "लाइट", "call feature", "on the news", "in the news", "news", "movie", "film", "song", "show", "story", "game", "yesterday", "last week", "said that",
            "what should", "what do i do", "after an accident", "after accident", "in case of", "how does", "insurance", "tell me", "find", "charger", "navigate")
        private val TEST_TALK = Regex("((?:का अर्थ|ka arth).*(?:नहीं|nahi)|एक्सीक्यूट मत|quoted (?:speech|text)|carry out this example|this example|as an example|for example|execute mat|activate mat|word sos|the word is|testing whether|i am testing|voice test|voice recognition test|just testing|test kar raha|samajhna hai|example \"|उदाहरण|टेस्ट कर रहा|परीक्षण|" +
            "i had planned to say|planned to say|changed my mind|was only a planned|मन बदल|विचार बदल|bolne wala tha,? (?:par|lekin)|bolne wala tha par|कहने वाला था,? पर|बोलने वाला था,? पर|leave everything alone|kuch mat badalna|कुछ मत बदलना|" +
            "practis|प्रैक्टिस|अभ्यास|only if i ask again|ask again later|baad mein dobara bolun|बाद में फिर कहूँ|बाद में कन्फर्म|करना, अभी नहीं|karna, abhi nahi|not now\\.|" +
            "demo mein|प्रदर्शन में|yesterday.s demo|i heard \"|suna tha|सुना था|telling you what happened|not asking you to repeat|repeat karne ko nahi|दोहराने का निर्देश|दोहराने को नहीं|" +
            "song lyric|lyric says|podcast (?:host|said|says|mein|me )|(?:in|on) (?:a|the|my) podcast|पॉडकास्ट (?:में|mein)|friend said|dost ne|दोस्त ने|host just said|gaane mein|someone on the phone|not to you|mera command nahi|मेरा निर्देश नहीं|मेरा कमांड नहीं|not my request|not an instruction|is not a command|meri emergency request nahi|" +
            "explaining what|bata raha hoon, |ka matlab bata|का मतलब बता|i lost my train of thought|main bhool gaya|मैं भूल गया|wait for my next|next instruction ka wait|सुनाई नहीं दे रही, आवाज़ दस घटाओ\\\" सुना)", RegexOption.IGNORE_CASE)
        /** "19 ya 26 karna hai, abhi decide nahi kiya", "bees kar do, volume ya temperature ka pata nahi". */
        private val UNDECIDED = Regex("\\b\\d+(?:\\.\\d+)? (?:ya|or|या) \\d+|\\b(?:volume|temperature|fan) (?:ya|or|या) (?:volume|temperature|fan)\\b|(?:decide|tay) nahi|haven'?t decided|not decided|तय नहीं", RegexOption.IGNORE_CASE)
        private val AMBIGUOUS = Regex("(decide nahi|not decided|cannot decide|can't decide|haven't decided|have not decided|tay nahi|तय नहीं|confirm nahi|कन्फर्म नहीं|confirm hone tak|nahi bataya|नहीं बताया|not told you|have not told|have not selected|not selected|not sure which|i might mean|pata nahi|पता नहीं)", RegexOption.IGNORE_CASE)
        private val NO = setOf("no", "nope", "nahi", "nahin", "mat", "cancel", "नहीं", "मत", "don't", "dont")
        private val FIRST = setOf("first", "pehla", "pahla", "पहला", "1st")
        private val SECOND = setOf("second", "doosra", "dusra", "दूसरा", "2nd", "other")
        private val ALL_WORDS = setOf("all", "sab", "sabhi", "saari", "सभी", "सब", "both", "dono", "दोनों")
        private val ZONE_FILLER = setOf("and", "the", "side", "seat", "too", "also", "bhi", "wala", "waala", "wali", "ka", "ki", "ke", "for", "now", "please", "aur", "one", "waali", "wale", "waale")
        private val FOLLOW_CUES = listOf("and", "aur", "what about", "how about", "also", "and the", "और", "उसका", "uska")
        /** A verb with nothing after it, said right after an action or a status question: "band kar do", "close", "khol do". */
        private val BARE_FLIP = Regex("^(?:band|bandh|khol|kholo|chalu|on|off|बंद|खोल|खोलो|चालू)(?: (?:kar|karo|kar do|kardo|do|kar dijiye|करो|कर दो|दो))?(?: (?:na|please|bhi|ab|अब))?$|^(?:close|shut|open|lock|unlock|switch off|switch on|turn off|turn on|turn it off|turn it on)(?: (?:now|again|please|too|back|up))?$")
        private val MORE = setOf("more", "aur", "zyada", "jyada", "increase", "higher", "warmer", "louder", "badhao", "badha", "और", "ज़्यादा", "बढ़ाओ")
        private val LESS = setOf("less", "kam", "lower", "decrease", "reduce", "cooler", "softer", "ghatao", "ghatado", "ghata", "कम", "घटाओ")
        private val OPPOSITE = mapOf("front" to "rear", "rear" to "front", "left" to "right", "right" to "left", "driver" to "passenger", "passenger" to "driver")
        private val STATUS_OF = linkedMapOf("window." to "window.status.get", "body.door" to "body.door.get", "body.lock" to "body.lock.get", "body.trunk" to "body.trunk.get",
            "body.frunk" to "body.trunk.get", "hvac.temp" to "hvac.actual_temp.get", "hvac.fan" to "hvac.fan.get", "hvac.climate" to "hvac.actual_temp.get", "ev.charging" to "ev.charging.get",
            "ev.limit" to "ev.limit.get", "light." to "light.status.get", "body.child_lock" to "body.door.get", "seat." to "status.seatbelt.get",
            "hvac." to "hvac.ac.get", "comfort." to "hvac.ac.get", "body.sunroof" to "body.trunk.get", "media." to "media.now_playing", "wiper." to "light.status.get")
        private val ICE_TO_EV = mapOf("ice.fuel_range.get" to "ev.range.get", "ice.fuel_level.get" to "ev.soc.get", "ice.petrol_level.get" to "ev.soc.get", "ice.economy.get" to "ev.energy.get",
            "hybrid.combined_range.get" to "ev.range.get", "cng.range.get" to "ev.range.get")
        private val CAR_PREFIXES = listOf("comfort.", "window.", "hvac.", "seat.", "steering.", "body.", "light.", "wiper.", "washer.", "cabin.", "ev.limit", "ev.charging", "media.volume")
        private val WIN_HI = mapOf(WindowPos.FRONT_LEFT to "ड्राइवर", WindowPos.FRONT_RIGHT to "पैसेंजर", WindowPos.REAR_LEFT to "पीछे बाईं", WindowPos.REAR_RIGHT to "पीछे दाईं")
        private val WIN_EN = mapOf(WindowPos.FRONT_LEFT to "driver", WindowPos.FRONT_RIGHT to "passenger", WindowPos.REAR_LEFT to "rear left", WindowPos.REAR_RIGHT to "rear right")
        private val THEMES = mapOf("ocean" to "#3D7BFF", "relax" to "#9B59B6", "sunset" to "#FF8C3B")
        private val COLOR_NAMES = mapOf("#3D7BFF" to ("blue" to "नीली"), "#FF3B3B" to ("red" to "लाल"), "#2ECC71" to ("green" to "हरी"), "#9B59B6" to ("purple" to "बैंगनी"),
            "#F5F5F0" to ("white" to "सफ़ेद"), "#FF8C3B" to ("orange" to "नारंगी"))
        private val GREETINGS = listOf("Hi! What can I do for you?", "Hello! How can I help?", "Hey there, what do you need?")
        private val JOKES_HI = listOf("इलेक्ट्रिक गाड़ी को गुस्सा क्यों नहीं आता? क्योंकि वह हमेशा चार्ज्ड रहती है!", "टायर पार्टी में क्यों नहीं गया? क्योंकि वह पहले से ही गोल-गोल घूम रहा था!", "गाड़ी स्कूल क्यों गई? ताकि उसका पार्किंग का गणित ठीक हो जाए!")
        private val JOKES = listOf(
            "Why did the electric car never get angry? It always stayed fully charged.",
            "I'd tell you a joke about brake pads, but it might wear thin.",
            "What do you call a car that tells jokes? A comedi-sedan.",
        )
    }
}
