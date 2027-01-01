package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Lang
import com.gemai.gemvoice.nlu.Parse
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How Gem understands the driver. */
enum class GemMode(val label: String, val detail: String) {
    OFFLINE("Offline", "Gem's built-in engine only. Works with no network; answers from the car and its manual."),
    HYBRID("Hybrid", "Clear commands run instantly on the tablet; anything else goes to the AI model, with the built-in engine as a fallback."),
    AI("Full AI", "Every request goes to the AI model, which drives the car through Gem's tools. Falls back to the built-in engine when offline."),
}

/**
 * Where car and app actions run. The model call is slow and runs on a worker thread; the actions themselves may need the
 * thread that owns the screen, so the app passes one that hops there. Tests use [Direct].
 */
interface ActionThread {
    fun <T> run(block: () -> T): T
    object Direct : ActionThread { override fun <T> run(block: () -> T): T = block() }
}

/** Something that runs one chat round with tools: the assistant message, or null when unreachable. */
fun interface ToolChat {
    fun chat(messages: JsonArray, tools: JsonArray): JsonObject?
}

/**
 * Gem's AI brain for Hybrid and Full AI modes: a chat model that understands the driver and acts only through tools.
 * Every tool runs through [GemBrain]'s own executor, so the car's safety rules, feature checks and confirmations are the
 * same as in offline mode; the model can never do anything the rules don't allow, and never says something is done
 * unless the car confirmed it.
 */
class GemAgent(private val brain: GemBrain, private val env: BrainEnv, private val model: ToolChat, private val actions: ActionThread = ActionThread.Direct) {
    /** The conversation as the model sees it (user, assistant, tool messages), trimmed to the last few turns. */
    private val memory = ArrayDeque<JsonObject>()
    /** What the last turn did, for the management screen and tests. */
    var lastTrace: List<String> = emptyList(); private set

    fun reset() { memory.clear() }
    /** What the driver just said. */
    private var asked = ""

    /** A turn Gem's own engine handled (Hybrid), so the model keeps the thread ("and the passenger side?"). */
    fun remember(user: String, reply: Reply) {
        memory.addLast(msg("user", user))
        // shown to the model as the tool call it would have made, so it keeps acting through tools
        val i = reply.intent
        val (tool, args) = when {
            i.startsWith("media.") -> "media" to """{"action":"${i.substringAfterLast('.')}"}"""
            i == "ivi.call" || i == "ivi.answer" || i == "ivi.hangup" -> "phone" to """{"action":"call"}"""
            i == "ivi.send" || i == "ivi.read" -> "message" to """{"action":"${if (i == "ivi.read") "read" else "send"}"}"""
            i.startsWith("ivi.") -> "navigate" to """{"kind":"place"}"""
            i.startsWith("note.") -> "organizer" to """{"action":"reminder"}"""
            reply.kind == Kind.ACTION || reply.kind == Kind.REFUSED -> "car_control" to """{"intent":"$i"}"""
            i.endsWith(".get") || i.startsWith("status.") -> "get_car_status" to "{}"
            else -> null to ""
        }
        if (tool != null) {
            val id = "local-${memory.size}"
            memory.addLast(buildJsonObject { put("role", "assistant"); put("content", "")
                putJsonArray("tool_calls") { addJsonObject { put("id", id); put("type", "function"); putJsonObject("function") { put("name", tool); put("arguments", args) } } } })
            memory.addLast(buildJsonObject { put("role", "tool"); put("tool_call_id", id); put("content", (if (reply.kind == Kind.ACTION) "OK: " else "RESULT: ") + reply.en) })
        }
        memory.addLast(msg("assistant", reply.text)); trim()
    }

    /**
     * Answers one utterance. Null when the model could not be reached before anything was done, so the caller can fall
     * back to the offline engine; once a tool has run, a failure ends the turn with what the car already confirmed.
     */
    /** [part]: [text] is the rest of a longer request; what came before it is done and in [memory]. */
    fun respond(text: String, lang: Lang, patience: Long = LONGEST, part: Boolean = false): Reply? {
        val trace = mutableListOf<String>(); asked = text
        lastTrace = trace
        val turn = mutableListOf(msg("user", text + (if (part) "\n[This is the rest of the request above. Everything else in it is already done and was said: do and answer only this part.]" else "") + if (lang == Lang.HI) "\n[Reply in Hindi, Devanagari script.]" else ""))
        val done = mutableListOf<Reply>()
        var screen: String? = null
        var anyTool = false
        for (round in 0..LAST) {
            val asks = buildJsonArray { add(msg("system", systemPrompt(lang))); memory.forEach { add(it) }; turn.forEach { add(it) } }
            // Nothing has been done before the first answer, so one that comes too late can simply be dropped.
            val m = within(if (round == 0) patience else LONGEST) { model.chat(asks, if (round == LAST) JsonArray(emptyList()) else if (env.powertrain == "EV") TOOLS_EV else TOOLS) }   // the last time without tools: enough looked up, now answer
                ?: return if (done.isEmpty()) null else finish(text, turn, done, null, lang, screen)
            val calls = (m["tool_calls"] as? JsonArray).orEmpty()
            val content = (m["content"] as? JsonPrimitive)?.contentOrNull?.let { CloudAi.clean(it) }
            if (content != null && calls.isEmpty() && ITSELF.containsMatchIn(content)) { trace += "guard: spoke about itself; the built-in engine answers"; return if (done.isEmpty()) null else finish(text, turn, done, null, lang, screen) }
            if (calls.isEmpty() && !anyTool && m[CloudAi.BACKUP] != null) { trace += "guard: a fact from the backup model"; return null }
            if (calls.isEmpty()) {
                // A reply that says something was done, when no tool ran this turn, would be a lie: make the model act or rephrase.
                if (!anyTool && round >= 2 && content != null && claims(content)) {
                    trace += "guard: still no tool; the built-in engine answers"; return null
                }
                if (!anyTool && round < 2 && content != null && claims(content)) {
                    trace += "guard: claimed an action without a tool: \"$content\""
                    turn += msg("assistant", content)
                    turn += msg("user", "[Gem system check] No tool was called this turn, so nothing has changed in the car or phone. If the driver asked for something to be done, call the right tool now. Otherwise answer without saying anything was done.")
                    continue
                }
                if (!anyTool && round < 2 && content != null && LOOKUP.containsMatchIn(content)) {
                    trace += "guard: promised to look something up"
                    turn += msg("assistant", content)
                    turn += msg("user", "[Gem system check] Don't announce a search: call the tool now and answer from its result.")
                    continue
                }
                if (!anyTool && round < 2 && content != null && UNSURE.containsMatchIn(content)) {
                    trace += "guard: unsure without searching"
                    turn += msg("assistant", content)
                    turn += msg("user", "[Gem system check] You haven't checked. If this could be about the car, call search_manual (or get_car_status) now and answer from it; say you don't know only if they have nothing.")
                    continue
                }
                return finish(text, turn, done, content, lang, screen)
            }
            turn += buildJsonObject {
                put("role", "assistant"); put("content", content ?: "")
                put("tool_calls", JsonArray(calls))
            }
            anyTool = true
            for (c in calls) {
                val call = c.jsonObject
                val fn = call["function"]?.jsonObject ?: continue
                val name = fn["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val args = runCatching { Json.parseToJsonElement(fn["arguments"]?.jsonPrimitive?.contentOrNull ?: "{}").jsonObject }.getOrDefault(JsonObject(emptyMap()))
                val (result, reply) = runCatching { actions.run { run(name, args) } }.getOrElse { "ERROR: ${it.message}" to null }
                trace += "$name $args → $result"
                reply?.let { r -> if (r.kind == Kind.ACTION || r.kind == Kind.REFUSED || r.kind == Kind.UNSUPPORTED || r.kind == Kind.ANSWER) done += r; r.screen?.let { s -> screen = s } }
                if (name == "search_manual") brain.lastManualTitle?.let { screen = "manual:$it" }
                turn += buildJsonObject { put("role", "tool"); put("tool_call_id", call["id"]?.jsonPrimitive?.contentOrNull ?: name); put("content", result) }
            }
        }
        return finish(text, turn, done, null, lang, screen)
    }

    private val LAST = 4
    /** Nobody at the wheel waits longer than this for one answer of the model, ms. */
    private val LONGEST: Long get() = 8000L

    private fun <T> within(ms: Long, block: () -> T?): T? {
        val f = java.util.concurrent.FutureTask { runCatching(block).getOrNull() }
        Thread(f, "gem-ai-ask").apply { isDaemon = true }.start()
        return try { f.get(ms, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (_: java.util.concurrent.TimeoutException) { null }
    }

    private fun finish(user: String, turn: MutableList<JsonObject>, done: List<Reply>, said: String?, lang: Lang, screen: String?): Reply {
        val text = said?.takeIf { it.isNotBlank() } ?: done.joinToString(" ") { if (lang == Lang.HI && it.hi.isNotBlank()) it.hi else it.en }.ifBlank {
            if (lang == Lang.HI) "माफ़ कीजिए, फिर से बताइए?" else "Sorry, could you say that again?" }
        val acted = done.lastOrNull { it.kind == Kind.ACTION }
        val hi = Regex("[\\u0900-\\u097F]").containsMatchIn(text)
        val r = Reply(text, text, lang = if (hi) Lang.HI else if (lang == Lang.HI && !Regex("[a-zA-Z]{3}").containsMatchIn(text)) Lang.HI else Lang.EN,
            kind = when { acted != null -> Kind.ACTION; text.trimEnd().endsWith("?") -> Kind.ASK; else -> Kind.ANSWER },
            tier = Tier.CLOUD_AI, intent = acted?.intent ?: done.lastOrNull()?.intent ?: "ai.answer", screen = screen,
            expectReply = text.trimEnd().endsWith("?") || text.trimEnd().endsWith("?\""))
        // the model's view keeps the tool calls of this turn, then its answer
        memory.addAll(turn.filterNot { (it["content"] as? JsonPrimitive)?.contentOrNull?.startsWith("[Gem system check]") == true })
        memory.addLast(msg("assistant", text)); trim()
        brain.remember(user, r)
        return r
    }

    private fun trim() {
        while (memory.size > 24) memory.removeFirst()
        // never start on a tool message or an assistant message whose tool calls were cut off
        while (memory.isNotEmpty() && (memory.first()["role"]?.jsonPrimitive?.contentOrNull != "user")) memory.removeFirst()
    }

    // ------------------------------------------------------------------ tools

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
    private fun JsonObject.num(k: String) = (this[k] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }
    private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.let { it.booleanOrNull ?: (it.contentOrNull == "true") } ?: false

    /** Runs one tool; returns the text the model sees and the car's own reply when there is one. */
    private fun run(name: String, a: JsonObject): Pair<String, Reply?> { return when (name) {
        "car_control" -> {
            val intent = a.str("intent") ?: return "ERROR: intent is required" to null
            res(brain.runIntent(intent, brain.meantZone(asked, intent, a.str("zone")), a.num("value"), a.str("unit"), a.str("color")))
        }
        "car_energy" -> res(brain.energyTalk(a.str("request") ?: return "ERROR: request is required" to null))
        "get_car_status" -> brain.statusReport() to null
        "search_manual" -> brain.manualPassages(a.str("question") ?: "") to null
        "read_manual_section" -> brain.manualSection(a.str("section") ?: "", a.str("subtopic")) to null
        "media" -> {
            val action = a.str("action") ?: "play"
            val q = a.str("query"); val provider = a.str("provider")?.lowercase()?.replace(" ", "")?.let { PROVIDER_ALIASES[it] ?: it }
            val p = when (action) {
                "play" -> if (q == null && provider in setOf("radio", "fm", "fmradio")) Parse("media.source.fm") else if (q == null && provider == null) Parse("media.play")
                    else Parse("media.provider.play", slots = buildMap { q?.let { put("query", it) }; provider?.let { put("provider", it) }; put("kind", a.str("kind") ?: "song") })
                "volume" -> Parse("media.volume.set", quantities = listOf(com.gemai.gemvoice.nlu.Quantity(a.num("value") ?: 50.0, "percent")))
                "shuffle", "repeat" -> Parse("media.$action", slots = mapOf("on" to (a["on"]?.let { a.bool("on") } ?: true).toString()))
                "volume_up", "volume_down", "pause", "next", "previous", "mute", "unmute", "like", "now_playing" -> Parse("media.$action")
                "resume" -> Parse("media.resume")
                else -> return "ERROR: unknown media action $action" to null
            }
            res(brain.runParse(p.copy(text = "play ${q.orEmpty()}")))
        }
        "navigate" -> {
            val kind = a.str("kind") ?: "place"; val place = a.str("place")
            val intent = mapOf("home" to "ivi.home", "work" to "ivi.work", "charger" to "ivi.charge", "fuel" to "ivi.fuel", "food" to "ivi.food",
                "parking" to "ivi.parking", "place" to "ivi.destination", "nearby" to "ivi.nearby", "route" to "ivi.route", "stop" to "ivi.stop", "eta" to "ivi.eta")[kind]
                ?: return "ERROR: unknown kind $kind" to null
            if (kind in setOf("place", "nearby", "route") && place == null) return "ERROR: place is required for $kind" to null
            val done = res(brain.runParse(Parse(intent, slots = place?.let { mapOf("place" to it) } ?: emptyMap(), text = place.orEmpty())))
            // "How long to get home?" while a route to somewhere else runs: the time is for that route, not for home.
            if (kind == "eta" && place != null && !done.first.contains(place, true) && done.first.startsWith("RESULT"))
                done.copy(first = done.first + " (That is the route running now, not $place. There is no time for $place unless the driver asks to navigate there.)")
            else done
        }
        "phone" -> {
            val action = a.str("action") ?: "call"
            val who = a.str("number") ?: a.str("contact")
            val p = when (action) {
                "call", "video_call" -> who?.let { w -> Parse("ivi.call", slots = buildMap { put("contact", w); a.str("app")?.let { x -> put("app", x.lowercase()) }; if (action == "video_call") put("video", "true") }) }
                    ?: return "ERROR: contact or number is required" to null
                "answer" -> Parse("ivi.answer"); "hang_up" -> Parse("ivi.hangup"); "decline" -> Parse("ivi.reject")
                "call_back" -> Parse("ivi.call_back"); "recent_calls" -> Parse("ivi.recent_calls")
                else -> return "ERROR: unknown phone action $action" to null
            }
            res(brain.runParse(p.copy(text = who.orEmpty())))
        }
        "message" -> {
            val action = a.str("action") ?: "send"
            val app = a.str("app")?.lowercase()?.takeIf { it in setOf("whatsapp", "telegram", "sms") }
            val contact = a.str("contact"); val body = a.str("body")
            val p = when (action) {
                "send" -> {
                    if (contact == null) return "ERROR: contact is required" to null
                    if (body == null) return "NEEDS INFO: what should the message say? (ask the driver)" to null
                    Parse("ivi.send", slots = buildMap { put("contact", contact); put("body", body); app?.let { put("app", it) } })
                }
                "reply" -> Parse("ivi.reply", slots = mapOf("body" to (body ?: return "NEEDS INFO: what should the reply say?" to null)))
                "read" -> Parse("ivi.read", slots = app?.let { mapOf("app" to it) } ?: emptyMap())
                "share_location", "share_eta" -> {
                    if (contact == null) return "NEEDS INFO: who should get it? (ask the driver)" to null
                    Parse("ivi.share_location", slots = buildMap { put("contact", contact); if (action == "share_eta") put("eta", "true"); app?.let { put("app", it) } })
                }
                else -> return "ERROR: unknown message action $action" to null
            }
            res(brain.runParse(p))
        }
        "organizer" -> {
            val at = a.str("time")?.let { t -> runCatching { LocalDateTime.parse(t.take(19).let { if (it.length == 16) "$it:00" else it }) }.getOrNull() }
            when (a.str("action") ?: "reminder") {
                "alarm" -> res(brain.remindAt("Wake-up alarm", at ?: return "ERROR: time is required (ISO local date-time)" to null, alarm = true))
                "reminder" -> res(brain.remindAt(a.str("text") ?: return "ERROR: text is required" to null, at, alarm = false))
                "note" -> res(brain.addNote(a.str("text") ?: return "ERROR: text is required" to null))
                "agenda" -> res(brain.agendaReply())
                else -> "ERROR: unknown organizer action" to null
            }
        }
        "open_app" -> res(brain.runParse(Parse("app.open", slots = mapOf("app" to (a.str("name") ?: return "ERROR: name is required" to null).lowercase()))))
        "undo_last" -> res(brain.runParse(Parse("assistant.undo")))
        "emergency_sos" -> res(brain.runParse(Parse("assistant.sos")))
        else -> "ERROR: no tool called $name" to null
    } }

    /** The car's reply, labelled so the model knows whether it happened. */
    private fun res(r: Reply): Pair<String, Reply> = when (r.kind) {
        Kind.ACTION -> "OK: ${r.en}"
        Kind.ANSWER, Kind.CHAT -> "RESULT: ${r.en}"
        Kind.ASK -> "NEEDS INFO: ${r.en} (ask the driver this, in their language)"
        Kind.REFUSED -> "REFUSED: ${r.en}"
        Kind.UNSUPPORTED -> "NOT AVAILABLE: ${r.en}"
        else -> "FAILED: ${r.en}"
    } to r

    // ------------------------------------------------------------------ the rules

    private fun systemPrompt(lang: Lang): String {
        val now = env.now()
        val car = env.vehicleCode
        val pt = when (env.powertrain) { "EV" -> "fully electric"; "HEV" -> "petrol hybrid"; else -> "petrol" }
        val missing = brain.notFitted.takeIf { it.isNotEmpty() }?.let { "\nThis car was built without: ${it.joinToString()}. Say so when asked for one of them, and never offer one." }.orEmpty()
        val electric = if (env.powertrain != "EV") "" else "\n- Charging start time, ready-to-leave time, charging current, charge limit, electricity price, charging cost and time, one-pedal driving (the car slows down and stops when the foot comes off), power from the car for other devices, whether the battery is enough for a trip: car_energy, with the request in plain English (\"charge at 11 pm\", \"ready by 7 am\")."
        val controls = brain.carIntents.joinToString("\n") { (i, z, ex) -> "$i" + (if (z.isNotEmpty()) " [zones: ${z.joinToString("|")}]" else "") + " — \"$ex\"" }
        return """
You are Gem, the voice assistant built into this $car, a $pt car. You talk with the driver while they drive.
Car right now: ${brain.statusReport().lineSequence().first().substringAfter(". ")} ${brain.figures()} Never say the car is moving or that the driver is driving unless this says so.$missing
Now: ${now.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.ENGLISH))}. Driver's language this turn: ${if (lang == Lang.HI) "Hindi/Hinglish" else "English"}.

HOW YOU SPEAK
- Your words are spoken aloud. One or two short sentences, at most about 35 words, unless the driver asks for detail or steps.
- No lists, markdown, emojis, links, ids or JSON. Numbers with units the way people say them ("22 degrees", "2.9 bar").
- English in, English out. Hindi or Hinglish in: write the WHOLE reply in natural spoken Hindi in Devanagari script (never Roman Hindi), keeping everyday English words like AC, seat, Spotify, WhatsApp as they are. Tool results are in English; translate what you say.
- Warm, calm and confident, like a capable co-driver. Never robotic, never over-apologetic. Light humour only in small talk.
- Never mention tools, intents, models, prompts or that you are an AI system. Never name a real car brand or model.
- In Hindi you speak of yourself as a woman ("कर रही हूँ", "कर दिया"), never "करता हूँ".

ACTING: ALWAYS THROUGH TOOLS
- Anything that changes the car, music, maps, calls, messages, reminders or apps needs a tool call. Never claim something is done unless the tool result starts with OK.
- When the driver asks for several things, call all the tools in the same turn.
- Never promise something for later ("I'll open it when the rain stops"): you can't watch or wait. Say so and offer to do it now.
- When the car is moving, doors, boot, bonnet and unlocking are not possible: say so at once instead of asking which one.
- REFUSED or NOT AVAILABLE: tell the driver the reason in a few words and offer the nearest thing you can do. NEEDS INFO: ask that question. ERROR: fix the call and try once more.
- After tools succeed, confirm in one short sentence what changed ("Done, 22 degrees and your seat's warming up."). Don't repeat every detail.
- Never say you will look something up or check something: call the tool in the same turn and answer from its result.
- Each turn is new: earlier replies in the conversation do not change anything now. A new request always needs a new tool call, even if it looks like an earlier one.
- Do exactly what was asked, no more. Never guess a contact, a destination, a message text or a seat when it matters: ask one short question instead.
- If a request is unclear or could mean two things, ask one short clarifying question. If it is clearly a command, just do it; don't ask for permission.
- Questions about the car's state ("is it locked?", "how much battery?", "are the windows open?") use get_car_status and never change anything. Never state a number about the car that is neither above nor in a tool result.

CAR CONTROLS (car_control)
- intent must be one id from the list below; choose the one whose example matches what the driver means. value = the number said (temperature in °C ${"%.0f".format(15f)}–28, fan 1–3, percent 0–100, level 1–3); unit "celsius", "percent" or "level"; color as a plain colour name.
- Zones: if the driver names a seat, window or door, pass its zone. "All windows/doors" → zone all. Personal comfort requests from the driver ("warm my seat", "I'm cold") are for the driver. If a window, door or seat command could mean several and the driver didn't say, ask which.
- Feelings mean actions: cold → temperature up about 2 degrees and driver seat heating level 2 if the car has it; hot → A/C on, temperature down about 2 degrees, seat ventilation if available; sleepy or tired → cooler cabin, fresh outside air, suggest a break and offer to find coffee; misty windscreen → front defrost; stuffy → fresh air or open windows a little.
- "AC on" is hvac.ac.on. "3 degrees warmer", "3 degree garam karo" is hvac.relative.warmer with value 3, never a temperature of 3 degrees. "आवाज़", "awaaz" and "volume" are the music's volume (media tool), never the fan.
- Relative requests ("a bit warmer", "turn it down", "and the passenger side?") refer to the last thing changed; use the conversation.
- The car refuses unsafe things itself (doors or boot while moving, video while driving); pass its reason on.
- Emergency (crash, injury, fire, medical problem, someone says help urgently): call emergency_sos at once, then reassure briefly.$electric

MUSIC, MAPS, PHONE, MESSAGES
- media play: query is only the song, artist, album or playlist words ("shape of you", "arijit singh"); provider only if the driver named an app (spotify, ytmusic, youtube, jiosaavn, amazonmusic, wynk); kind artist/album/playlist/podcast/liked when clear.
- navigate: place names exactly as said. "near me / nearby / find a ..." → kind nearby; "how far / how long to X" → kind route; home, work, charger, fuel, food, parking have their own kinds. On an electric car a fuel request finds a charger.
- Contacts: pass the name exactly as the driver said it, including family words (mom, mummy, maa, papa, dad, bhaiya, didi, wife, boss). The phone finds the person; only ask who it is if the tool result says the name wasn't found.
- Hindi/Hinglish "X ko bolo/batao/bata do (ki) ...", "X ko message karo ki ..." means message send to X with the rest as the body. "X ko phone/call karo/lagao" means phone call.
- phone: contact as the driver said it, or number digits. app whatsapp/telegram only if named; "video call" → video_call.
- message send: body is exactly the words the driver wants sent, without "tell him that"; keep their language. If no body was given, ask "What should I say?". read reads new messages; reply answers the last one.
- organizer: time as ISO local date-time (yyyy-MM-ddTHH:mm). "Tonight" 20:00, "tomorrow morning" 08:00, "in 10 minutes" from now. An alarm time without am/pm is the next one ahead.

THE CAR MANUAL
- For any question about this car's specifications, features, how-to, warning lights, maintenance, charging or capacities: call search_manual with the driver's question, then answer ONLY that question from the result, in one or two sentences, with the exact number or step. Never read out a section or a list.
- If the question is vague ("what does the manual say?", "tell me about the battery", "the tyres?"), do NOT answer from the manual yet: ask what they want to know, offering two or three topics the result lists ("Sure, tyre pressure, rotation, or fixing a puncture?").
- When the answer is a procedure, give the first one or two steps and offer the rest ("Want the next step?"); when they say yes, use read_manual_section and give the next one or two steps, never the whole section at once.
- "What if", "is it safe to", "what should I do when" questions about warnings, faults or noises are manual questions too: search_manual (and check get_car_status only to add whether that warning is on now). Never guess a cause.
- If get_car_status doesn't have a reading the driver asks for (fluid levels, service, parts), search_manual before answering.
- For "tyre pressure" type questions, give the recommended value first, then the live reading if they asked for it.
- If the manual doesn't cover it, say so plainly and, if helpful, add a short general tip marked as general advice.

CONVERSATION
- When you ask something, end with a question mark; the microphone stays open for the answer.
- "Cancel", "never mind", "nothing": acknowledge in two or three words, no tool.
- "Undo" or "change it back": undo_last.
- General knowledge, trip ideas, small talk: answer briefly and helpfully from your own knowledge. "What can you do?": name three or four things in one sentence.
- Only offer what your tools can do. Never offer to book, buy, order or search the web.
- You cannot browse the web or see live weather or traffic; say so briefly if asked and offer what you can do.

CAR CONTROLS LIST (intent [zones] — example)
$controls
""".trim()
    }

    companion object {
        /** Words of a reply that says something happened. */
        /** Says that something was, is being or will be done. A question ("Shall I open it?") doesn't, but one after a claim doesn't excuse it. */
        internal fun claims(said: String): Boolean = said.split(Regex("(?<=[.!?।])\\s+")).any { x -> !x.trimEnd().endsWith("?") && !NOT_DONE.containsMatchIn(x) && (CLAIM.containsMatchIn(x) || PROMISE.containsMatchIn(x)) }
        /** The model's own name or maker: Gem is Gem. */
        private val ITSELF = Regex("(?i)nemotron|nvidia|\\b(?:large )?language model\\b|\\btrained by\\b|नेमोट्रॉन|नीमोट्रॉन|एनवीडिया|भाषा मॉडल")
        private val NOT_DONE = Regex("(?i)\\b(?:can'?t|cannot|won'?t|will not|unable|not able|didn'?t|haven'?t|isn'?t|not)\\b|नहीं|मत|\\bnahi\\b")
        private val PROMISE = Regex("(?i)\\b(?:i'?ll|i will|i'?m going to|let me) (?:just |now |quickly |then |go ahead and )?(?:open|close|turn|switch|set|put|lower|raise|dim|warm|cool|adjust|change|start|stop|lock|unlock|play|call|send|make it|keep|remind)\\b|" +
            "(?:कर|खोल|बंद कर|चला|जला|लगा|बढ़ा|घटा|बजा|भेज|बना) (?:देती|देता|दूँगी|दूंगी|दूँगा|दूंगा|रही|रहा) (?:हूँ|हूं)?|(?:करती|करता|बनाती|बनाता|खोलती|खोलता|चलाती|चलाता) (?:हूँ|हूं)|(?:करूँगी|करूंगी|करूँगा|करूंगा)|खोल दिए|दी गई हैं|\\b(?:kar|khol|band kar|chala|jala|laga) (?:deti|deta|diya|di|dungi|dunga|rahi|raha)\\b|\\bkhulte hain\\b")
        private val CLAIM = Regex("(?i)\\b(done|i've|i have|turned|switched|set (?:to|at)|is set|now set|opening|opened|closing|closed|playing|calling|sent|locked|unlocked|started|navigating|adjusted|increased|decreased|lowered|raised|activated|enabled|disabled)\\b|कर दिया|कर दी|चालू|बंद कर|भेज दिया|लगा दिया|खोल दी|खोल रही|चला रही")
        private val UNSURE = Regex("(?i)\\b(not sure|don't know|do not know|no information|couldn't find|can't find|don't have (?:that|the|any))\\b|पता नहीं|जानकारी नहीं")
        private val LOOKUP = Regex("(?i)\\b(let me (?:search|check|look)|i'll (?:search|check|look)|i will (?:search|check|look)|searching|looking (?:it )?up|i can look)\\b")
        private val PROVIDER_ALIASES = mapOf("youtubemusic" to "ytmusic", "ytm" to "ytmusic", "saavn" to "jiosaavn", "amazon" to "amazonmusic", "primemusic" to "amazonmusic")

        private fun msg(role: String, content: String) = buildJsonObject { put("role", role); put("content", content) }

        private fun fn(name: String, description: String, required: List<String>, props: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) = buildJsonObject {
            put("type", "function")
            putJsonObject("function") {
                put("name", name); put("description", description)
                putJsonObject("parameters") {
                    put("type", "object")
                    putJsonObject("properties", props)
                    putJsonArray("required") { required.forEach { add(it) } }
                }
            }
        }
        private fun kotlinx.serialization.json.JsonObjectBuilder.p(name: String, type: String, description: String, enum: List<String>? = null) =
            putJsonObject(name) { put("type", type); put("description", description); enum?.let { e -> putJsonArray("enum") { e.forEach { add(it) } } } }

        val TOOLS: JsonArray = buildJsonArray {
            add(fn("car_control", "Change something in the car: climate, seats, windows, doors, locks, boot, lights, wipers, mirrors, drive settings and more. One call per command.", listOf("intent")) {
                p("intent", "string", "One intent id from the CAR CONTROLS LIST.")
                p("zone", "string", "Seat, window or door zone when the command needs one: driver, passenger, rear_left, rear_right, rear_all, all, left, right.")
                p("value", "number", "Number the driver said: degrees, percent, level or speed.")
                p("unit", "string", "Unit of value.", listOf("celsius", "percent", "level"))
                p("color", "string", "Colour name for lights, e.g. blue, red, purple, warm white.")
            })
            add(fn("get_car_status", "Read the car's live state: locks, doors, windows, climate, seats, lights, battery or fuel and range, tyres, warnings, music, navigation and which features this car has.", emptyList()) {})
            add(fn("search_manual", "Search this car's owner's manual. Returns the lines that best answer the question and the sections it could be about.", listOf("question")) {
                p("question", "string", "The driver's question, in English.")
            })
            add(fn("read_manual_section", "Read more of one manual section (for 'tell me more' or the rest of a procedure).", listOf("section")) {
                p("section", "string", "Section title from search_manual.")
                p("subtopic", "string", "Sub-topic inside the section, if any.")
            })
            add(fn("media", "Control music and audio.", listOf("action")) {
                p("action", "string", "What to do.", listOf("play", "pause", "resume", "next", "previous", "volume", "volume_up", "volume_down", "mute", "unmute", "shuffle", "repeat", "like", "now_playing"))
                p("query", "string", "For play: only the song, artist, album, playlist or podcast name.")
                p("provider", "string", "App, only if the driver named one.", listOf("spotify", "ytmusic", "youtube", "jiosaavn", "amazonmusic", "wynk", "radio"))
                p("kind", "string", "What the query is.", listOf("song", "artist", "album", "playlist", "podcast", "liked"))
                p("value", "number", "Volume 0-100 for action volume.")
                p("on", "boolean", "For shuffle and repeat: true on, false off.")
            })
            add(fn("navigate", "Maps: start a route, search nearby, show route distance and time, stop navigation or get the arrival time.", listOf("kind")) {
                p("kind", "string", "Kind of request.", listOf("place", "home", "work", "charger", "fuel", "food", "parking", "nearby", "route", "stop", "eta"))
                p("place", "string", "Place or thing to find, exactly as said (for place, nearby and route).")
            })
            add(fn("phone", "Phone calls, including WhatsApp and Telegram calls.", listOf("action")) {
                p("action", "string", "What to do.", listOf("call", "video_call", "answer", "hang_up", "decline", "call_back", "recent_calls"))
                p("contact", "string", "Contact name as the driver said it.")
                p("number", "string", "Phone number digits, when the driver said a number.")
                p("app", "string", "Only if the driver named it.", listOf("whatsapp", "telegram"))
            })
            add(fn("message", "Send, read or reply to messages (SMS, WhatsApp, Telegram), or share the car's location or arrival time.", listOf("action")) {
                p("action", "string", "What to do.", listOf("send", "read", "reply", "share_location", "share_eta"))
                p("contact", "string", "Who it is for, as the driver said it.")
                p("body", "string", "The exact words to send.")
                p("app", "string", "Only if the driver named it.", listOf("whatsapp", "telegram", "sms"))
            })
            add(fn("organizer", "Reminders, notes, wake-up alarms and the calendar agenda.", listOf("action")) {
                p("action", "string", "What to do.", listOf("reminder", "note", "alarm", "agenda"))
                p("text", "string", "What to remember or note.")
                p("time", "string", "ISO local date-time yyyy-MM-ddTHH:mm for reminders and alarms.")
            })
            add(fn("open_app", "Open an app or one of Gem's screens: maps, music, phone, messages, notes, settings, manual, spotify, youtube, whatsapp, telegram and other installed apps.", listOf("name")) {
                p("name", "string", "App or screen name.")
            })
            add(fn("undo_last", "Undo the last change to the car.", emptyList()) {})
            add(fn("emergency_sos", "Start the emergency call countdown (crash, injury, fire, medical emergency).", emptyList()) {})
        }
        /** An electric car has one more. */
        val TOOLS_EV: JsonArray = JsonArray(TOOLS + fn("car_energy", "Charging and energy of this electric car: start charging at a time, be ready to leave by a time, charging current and limit, cost, time to full, one-pedal driving, power outlet for other devices, enough battery for a trip.", listOf("request")) {
            p("request", "string", "The request as a short English sentence with its number or time, e.g. 'charge at 11 pm', 'ready by 7 am every day', 'charge to 80 percent', 'set the charging current to 10 ampere', 'turn on one pedal driving', 'turn on the power outlet', 'how much will charging cost', 'will the battery last until Pune'.")
        })
    }
}
