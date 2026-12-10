package com.vega.ivi.assistant

import com.vega.ivi.comms.Contact
import com.vega.ivi.comms.VegaNotification
import com.vega.ivi.core.CalEvent
import com.vega.ivi.core.MessagingApp
import com.vega.ivi.core.UserSettings
import com.vega.ivi.vehicle.Outcome
import com.vega.ivi.vehicle.Powertrain
import com.vega.ivi.vehicle.Status
import com.vega.ivi.vehicle.VehicleCommand
import com.vega.ivi.vehicle.VehicleProfile
import com.vega.ivi.assistant.llm.LlmDecision
import com.vega.ivi.assistant.llm.LlmRouter
import com.vega.ivi.assistant.llm.LocalLlm
import com.vega.ivi.voice.nlu.Lang
import com.vega.ivi.voice.nlu.Normalizer
import com.vega.ivi.voice.nlu.Nlu
import com.vega.ivi.voice.nlu.Parse
import com.vega.ivi.voice.nlu.Quantity
import com.vega.ivi.voice.nlu.Text
import com.vega.ivi.voice.nlu.ZoneMention
import com.vega.engine.CapabilityGate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Side effects the assistant may request. Implemented by the app; faked in tests. */
interface AssistantEnv {
    val settings: UserSettings
    val profile: VehicleProfile
    fun vehicle(cmd: VehicleCommand): Outcome
    fun contacts(spoken: String): List<Contact>
    fun unread(): List<VegaNotification>
    fun markRead(keys: Collection<String>)
    fun notificationAccess(): Boolean
    fun playProvider(provider: String, query: String, artist: Boolean): Boolean
    fun providerInstalled(provider: String): Boolean
    /** Returns number of matching local tracks started (0 = none). */
    fun playLocal(query: String?): Int
    fun media(action: String, value: Int? = null): Boolean
    fun navigate(query: String, kind: String): Boolean
    fun openApp(app: String): Boolean
    fun openRoute(route: String)
    fun focus(target: String)
    fun setTheme(dark: Boolean)
    fun setPrivacy(on: Boolean)
    fun now(): LocalDateTime = LocalDateTime.now()
    fun calendar(): List<CalEvent>
    fun addEvent(title: String, at: LocalDateTime)
    /** What this car has, from the installer setup: null = no opinion, VEGA's own handling decides. */
    fun capabilityCheck(catalogueKey: String?, zone: String?): CapabilityGate.Result? = null
}

/** Something the UI shows and may act on (countdown call, message preview). */
sealed interface Card {
    /** [via] = WhatsApp / Telegram voice call; null = a normal phone call. */
    data class CallCountdown(val contact: Contact, val seconds: Int = 4, val via: MessagingApp? = null) : Card
    data class MessagePreview(val contact: Contact, val body: String, val app: MessagingApp) : Card
    data class ContactChoice(val candidates: List<Contact>) : Card
}

data class Reply(
    val en: String, val hi: String, val status: Status = Status.DONE, val expectReply: Boolean = false,
    val card: Card? = null, val intent: String = "", val lang: Lang = Lang.EN,
) {
    fun text(l: Lang) = if (l == Lang.HI) hi else en
}

private sealed interface Pending {
    val expires: Long
    data class Zone(val p: Parse, override val expires: Long) : Pending
    data class SeatAdjust(val zone: String, override val expires: Long) : Pending
    data class Body(val contact: Contact, val app: MessagingApp, override val expires: Long) : Pending
    data class ConfirmMessage(val contact: Contact, val body: String, val app: MessagingApp, override val expires: Long) : Pending
    data class ChooseContact(val candidates: List<Contact>, val action: String, val body: String?, val app: MessagingApp?, override val expires: Long) : Pending
    data class Value(val p: Parse, val kind: String, override val expires: Long) : Pending
    data class Comfort(val cold: Boolean, override val expires: Long) : Pending
    /** A weak or tied guess at a car action, waiting for "yes" / the other option / "no". */
    data class ConfirmIntent(val p: Parse, val alt: Parse?, override val expires: Long) : Pending
}

/**
 * VEGA dialogue manager: NLU → clarification/confirmation → typed command or provider handoff → bilingual reply.
 * The NLU output is treated as untrusted; every vehicle action goes through the simulator's capability and safety checks.
 */
class Assistant(private val nlu: Nlu, private val env: AssistantEnv, private val clock: () -> Long = System::currentTimeMillis) {
    private var pending: Pending? = null
    private var lastMotion: Parse? = null
    var lastReply: Reply? = null; private set

    private fun ttl() = clock() + 25_000

    /** On-device model for sentences the command engine can't place (null = not installed / not loaded yet). */
    @Volatile var llm: LocalLlm? = null
    private val llmRouter = LlmRouter(nlu)

    /**
     * True when [r] is the "didn't catch that" reply to an English sentence and a model is loaded: then ask it with
     * [askModel]. Hindi/Hinglish never goes to the model: Qwen3 0.6B's Hindi output was unusable (docs/llm/README.md).
     */
    fun wantsModel(r: Reply) = llm != null && r.intent == Parse.UNKNOWN && r.lang == Lang.EN

    /** Slow (about 1–3 s): call off the main thread. The model only talks; it cannot change anything in the car. */
    fun askModel(text: String, fallback: Reply): Reply {
        val m = llm ?: return fallback
        return when (val d = llmRouter.ask(m, text, Lang.EN, weakGuess = false)) {
            is LlmDecision.Answer -> finish(Reply(d.text, d.text, Status.DONE, intent = "assistant.llm"), Lang.EN)
            else -> fallback
        }
    }

    fun cancelPending() { pending = null }

    fun handle(text: String): Reply {
        nlu.myMeansDriver = env.settings.myMeansDriver
        nlu.steering = env.profile.steering
        val n = Normalizer.normalize(text)
        val p0 = pending
        if (p0 != null) {
            pending = null
            if (p0.expires >= clock()) resolvePending(p0, text, n.tokens, n.quantities, n.color)?.let { return finish(it, n.lang) }
        }
        val parse = nlu.parse(text)
        val reply = if (parse.isCompound) {
            val parts = parse.parts.map { execute(it) }
            Reply(parts.joinToString(" ") { it.en }, parts.joinToString(" ") { it.hi }, if (parts.all { it.status == Status.DONE || it.status == Status.STARTED }) Status.DONE else Status.REJECTED, intent = "compound")
        } else if (parse.confirm) askToConfirm(parse) else execute(parse)
        return finish(reply, parse.lang)
    }

    /** Never act on a weak guess: "Did you mean open the rear window?" or "… X or Y?". */
    private fun askToConfirm(p: Parse): Reply {
        val alt = p.altId?.let { nlu.parseFor(it, p) }?.takeIf { it.intent != p.intent }
        pending = Pending.ConfirmIntent(p, alt, ttl())
        val en = nlu.describe(p, Lang.EN); val hi = nlu.describe(p, Lang.HI)
        return if (alt == null) say("Did you mean: $en?", "क्या आपका मतलब है: $hi?", Status.NEEDS_INFO, expect = true, intent = "dialog.confirm_intent")
        else say("Did you mean $en, or ${nlu.describe(alt, Lang.EN)}?", "आपका मतलब $hi है, या ${nlu.describe(alt, Lang.HI)}?",
            Status.NEEDS_INFO, expect = true, intent = "dialog.confirm_intent")
    }

    private fun finish(r: Reply, l: Lang): Reply {
        val lang = when (env.settings.voiceLang) { com.vega.ivi.core.VoiceLang.EN -> Lang.EN; com.vega.ivi.core.VoiceLang.HI -> Lang.HI; else -> l }
        return r.copy(lang = lang).also { if (it.intent != "assistant.repeat") lastReply = it }
    }

    private fun say(en: String, hi: String, status: Status = Status.DONE, expect: Boolean = false, card: Card? = null, intent: String = "") =
        Reply(en, hi, status, expect, card, intent)

    private fun fromOutcome(o: Outcome, intent: String): Reply {
        o.focus?.let { env.focus(it) }
        o.route?.let { env.openRoute(it) }
        return Reply(o.en, o.hi, o.status, o.status == Status.NEEDS_INFO, null, intent)
    }

    // ------------------------------------------------------------------ pending resolution
    private fun isYes(t: List<String>) = "yes" in t || t.any { it in setOf("send", "bhejo", "call", "karo", "go") } && "no" !in t && "cancel" !in t
    private fun isNo(t: List<String>) = "no" in t || "cancel" in t || "stop" in t

    private val FIRST = setOf("first", "pehla", "pahla", "pehle", "पहला", "पहले", "1st", "one")
    private val SECOND = setOf("second", "doosra", "dusra", "doosre", "dusre", "दूसरा", "दूसरे", "2nd", "two", "other")

    private fun resolvePending(p: Pending, text: String, tokens: List<String>, q: List<Quantity>, color: String?): Reply? = when (p) {
        is Pending.ConfirmIntent -> {
            val again = nlu.parse(text)
            val raw = Text.fold(text).split(' ', ',', '.', '?', '!').filter { it.isNotBlank() }
            when {
                p.alt != null && (raw.any { it in SECOND } || (again.intent == p.alt.intent && again.intent != p.p.intent)) -> execute(p.alt)
                raw.any { it in FIRST } || again.intent == p.p.intent -> execute(p.p.copy(confirm = false))
                isNo(tokens) -> say("Okay, I won't do that.", "ठीक है, नहीं करूँगी।", intent = "dialog.confirm_no")
                isYes(tokens) -> execute(p.p.copy(confirm = false))
                else -> null // something else entirely: treat it as a new request
            }
        }
        is Pending.Zone -> {
            val m = nlu.mentionOf(tokens)
            val zone = m?.let { nlu.resolveZone(p.p.intent, it) }
            if (zone != null) {
                var intent = p.p.intent
                val quantities = if (q.isNotEmpty()) q else p.p.quantities
                if (intent.startsWith("window.") && quantities.any { it.unit == "percent" }) intent = "window.set"
                execute(p.p.copy(intent = intent, zone = zone, needsZone = false, quantities = quantities))
            } else if (isNo(tokens)) say("Okay, cancelled.", "ठीक है, रद्द किया।") else null
        }
        is Pending.SeatAdjust -> {
            val intent = when {
                "backrest" in tokens && ("rear" in tokens || "down" in tokens) -> "seat.recline_more"
                "backrest" in tokens || "upright" in tokens || "seedha" in tokens || "sidha" in tokens -> "seat.upright"
                "front" in tokens -> "seat.forward"; "rear" in tokens -> "seat.back"
                "up" in tokens || "increase" in tokens -> "seat.raise"; "down" in tokens || "decrease" in tokens -> "seat.lower"
                "heat" in tokens || "warm" in tokens -> "seat.heat.on"; "ventilation" in tokens || "cool" in tokens -> "seat.vent.on"
                "massage" in tokens -> "seat.massage.on"
                else -> null
            }
            if (intent != null) {
                val r = execute(Parse(intent, zone = p.zone, source = "dialogue"))
                if (r.status == Status.DONE) { pending = Pending.SeatAdjust(p.zone, ttl()); r.copy(expectReply = false) } else r
            } else if (isNo(tokens) || "done" in tokens || "theek" in tokens) say("Okay.", "ठीक है।") else null
        }
        is Pending.Body -> {
            if (isNo(tokens) && tokens.size <= 2) say("Okay, I won't send it.", "ठीक है, नहीं भेजूँगी।")
            else previewMessage(p.contact, Normalizer.stripWake(text), p.app)
        }
        is Pending.ConfirmMessage -> when {
            isNo(tokens) -> say("Okay, message cancelled.", "ठीक है, मैसेज रद्द किया।", intent = "ivi.send")
            isYes(tokens) -> say("Opening ${p.app.label} with your message to ${p.contact.name}. Tap send there.",
                "${p.app.label} में ${p.contact.name} के लिए मैसेज तैयार है। वहाँ भेजें दबाइए।", card = Card.MessagePreview(p.contact, p.body, p.app), intent = "ivi.send.confirmed")
            else -> null
        }
        is Pending.ChooseContact -> {
            val ordinal = when {
                tokens.any { it in setOf("first", "pehla", "pehle", "पहला", "1", "one") } -> 0
                tokens.any { it in setOf("second", "doosra", "dusra", "दूसरा", "2", "two") } -> 1
                tokens.any { it in setOf("third", "teesra", "तीसरा", "3", "three") } -> 2
                else -> -1
            }
            val chosen = p.candidates.getOrNull(ordinal)
                ?: p.candidates.maxByOrNull { Text.nameSimilarity(text, it.name) }?.takeIf { Text.nameSimilarity(text, it.name) > 0.6 }
            when {
                chosen == null -> if (isNo(tokens)) say("Okay, cancelled.", "ठीक है, रद्द किया।") else null
                p.action == "call" -> callContact(chosen, p.app)
                p.body != null -> previewMessage(chosen, p.body, p.app ?: env.settings.messagingApp)
                else -> { pending = Pending.Body(chosen, p.app ?: env.settings.messagingApp, ttl()); say("What should I say to ${chosen.name}?", "${chosen.name} को क्या लिखूँ?", expect = true) }
            }
        }
        is Pending.Value -> {
            if (q.isNotEmpty() && p.kind != "color") execute(p.p.copy(quantities = q))
            else if (color != null) execute(p.p.copy(color = color))
            else if (isNo(tokens)) say("Okay.", "ठीक है।") else null
        }
        is Pending.Comfort -> {
            val seat = "seat" in tokens || "heat" in tokens && "seat" in tokens || "ventilation" in tokens
            val cabin = tokens.any { it in setOf("temperature", "ac", "cabin", "climate", "heat", "warm", "cool") }
            when {
                seat -> execute(Parse(if (p.cold) "seat.heat.on" else "seat.vent.on", zone = "driver"))
                cabin -> execute(Parse(if (p.cold) "hvac.relative.warmer" else "hvac.relative.cooler", quantities = listOf(Quantity(2.0, "degree"))))
                isYes(tokens) -> execute(Parse(if (p.cold) "hvac.relative.warmer" else "hvac.relative.cooler", quantities = listOf(Quantity(2.0, "degree"))))
                isNo(tokens) -> say("Okay.", "ठीक है।")
                else -> null
            }
        }
    }

    // ------------------------------------------------------------------ execution
    private val families = listOf(
        "body.door." to ("Which door: driver, passenger, rear left, rear right or all?" to "कौन सा दरवाज़ा: ड्राइवर, पैसेंजर, पीछे बायाँ, पीछे दायाँ या सभी?"),
        "body.lock." to ("Which door should I lock?" to "कौन सा दरवाज़ा लॉक करूँ?"),
        "window." to ("Which window: driver, passenger, rear or all?" to "कौन सी खिड़की: ड्राइवर, पैसेंजर, पीछे वाली या सभी?"),
        "seat." to ("Which seat: driver or passenger?" to "कौन सी सीट: ड्राइवर या पैसेंजर?"),
        "mirror." to ("Which mirror, left or right?" to "कौन सा मिरर, बायाँ या दायाँ?"),
        "hvac." to ("For which zone: driver, passenger or everyone?" to "किसके लिए: ड्राइवर, पैसेंजर या सभी?"),
    )

    fun execute(p: Parse): Reply {
        val i = p.intent
        if (p.needsZone) {
            pending = Pending.Zone(p, ttl())
            val q = families.firstOrNull { i.startsWith(it.first) }?.second ?: ("Which one?" to "कौन सा?")
            return say(q.first, q.second, Status.NEEDS_INFO, expect = true, intent = i)
        }
        return when {
            i == Parse.UNKNOWN -> say("Sorry, I didn't catch that. You can say things like \"open the boot\", \"call Yash\" or \"play music\".",
                "माफ़ कीजिए, समझ नहीं पाई। आप कह सकते हैं \"डिक्की खोलो\", \"यश को कॉल करो\" या \"गाना चलाओ\"।", Status.REJECTED, intent = i)
            i.startsWith("assistant.") -> assistant(p)
            i.startsWith("dialog.") -> dialog(p)
            i == "ivi.call" -> call(p)
            i == "ivi.send" -> message(p)
            i == "ivi.read" -> readMessages(p)
            i in setOf("ivi.answer", "ivi.reject", "ivi.hangup") -> say("Call controls are on the phone's call screen; I can't answer or end calls from here.",
                "कॉल उठाना या काटना फ़ोन की कॉल स्क्रीन से करें।", Status.UNSUPPORTED, intent = i)
            i.startsWith("ivi.") -> navigation(p)
            i.startsWith("media.") -> media(p)
            i == "app.open" -> openApp(p.slots["app"] ?: "")
            i.startsWith("ui.") || i.startsWith("camera.") -> display(p)
            i == "security.privacy.on" || i == "security.privacy.off" -> {
                val on = i.endsWith(".on"); env.setPrivacy(on)
                env.vehicle(VehicleCommand(i, source = "voice"))
                say(if (on) "Privacy mode on. I'll only tell you who messaged, not what they wrote." else "Privacy mode off. I'll read messages aloud.",
                    if (on) "प्राइवेसी मोड चालू। मैं सिर्फ़ बताऊँगी कि मैसेज किसका है।" else "प्राइवेसी मोड बंद। अब मैं मैसेज पढ़कर सुनाऊँगी।", intent = i)
            }
            i.startsWith("routine.") -> routine(p)
            i == "comfort.cold" || i == "comfort.hot" -> {
                pending = Pending.Comfort(i == "comfort.cold", ttl())
                fromOutcome(env.vehicle(VehicleCommand(i, source = "voice")), i).copy(expectReply = true)
            }
            else -> vehicle(p)
        }
    }

    private fun vehicle(p: Parse): Reply {
        val entry = nlu.entry(p.catalogueId)
        // The car's installer setup comes first: a car without the part never tries the action.
        (env.capabilityCheck(entry?.key, p.zone) as? CapabilityGate.Result.Unsupported)?.let {
            return say(it.reply(com.vega.engine.Lang.EN), it.reply(com.vega.engine.Lang.HI), Status.UNSUPPORTED, intent = p.intent)
        }
        val o = env.vehicle(VehicleCommand(p.intent, p.zone, p.quantities, p.color, entry, "voice"))
        if (o.status == Status.NEEDS_INFO) {
            when {
                p.intent.startsWith("cabin.color") -> pending = Pending.Value(p, "color", ttl())
                p.intent.endsWith(".set") -> pending = Pending.Value(p, "number", ttl())
                p.intent.startsWith("seat.") -> pending = Pending.Zone(p.copy(needsZone = true), ttl())
                p.intent.startsWith("window.") || p.intent.startsWith("body.door") -> pending = Pending.Zone(p.copy(needsZone = true), ttl())
            }
        }
        if (o.status == Status.STARTED && (p.intent.startsWith("window.") || p.intent.startsWith("body."))) lastMotion = p
        if (o.status == Status.NOT_HANDLED) return say("That function isn't available in this vehicle.", "यह फ़ंक्शन इस गाड़ी में उपलब्ध नहीं है।", Status.UNSUPPORTED, intent = p.intent)
        return fromOutcome(o, p.intent)
    }

    private fun assistant(p: Parse): Reply {
        val name = env.settings.driverName.takeIf { it.isNotBlank() && it != "Driver" }
        val hour = env.now().hour
        val greetEn = when (hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; else -> "Good evening" }
        val greetHi = when (hour) { in 5..11 -> "सुप्रभात"; else -> "नमस्ते" }
        return when (p.intent) {
            "assistant.greet" -> if (p.slots["wakeOnly"] == "true") say("Yes?", "जी, बताइए?", expect = true, intent = p.intent)
                else say("$greetEn${name?.let { ", $it" } ?: ""}! How can I help?", "$greetHi${name?.let { " $it" } ?: ""}! बताइए, मैं क्या करूँ?", expect = true, intent = p.intent)
            "assistant.howareyou" -> say("I'm doing great, thanks for asking. The car is ready when you are.", "मैं बढ़िया हूँ, पूछने के लिए शुक्रिया। गाड़ी तैयार है।", intent = p.intent)
            "assistant.identity" -> say("I'm VEGA, your car's assistant. I can control the car, play music, call, message and navigate, in Hindi or English.",
                "मैं वेगा हूँ, आपकी गाड़ी की असिस्टेंट। मैं गाड़ी कंट्रोल, गाने, कॉल, मैसेज और नेविगेशन, हिंदी या अंग्रेज़ी में संभाल सकती हूँ।", intent = p.intent)
            "assistant.thanks" -> say("You're welcome!", "आपका स्वागत है!", intent = p.intent)
            "assistant.bye" -> say("Bye! Drive safe.", "अलविदा! सुरक्षित चलाइए।", intent = p.intent)
            "assistant.time" -> {
                val t = env.now().format(DateTimeFormatter.ofPattern(if (env.settings.use24h) "HH:mm" else "h:mm a", Locale.ENGLISH))
                say("It's $t.", "अभी $t बजे हैं।", intent = p.intent)
            }
            "assistant.date" -> {
                val d = env.now()
                say("Today is ${d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))}.", "आज ${d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale("hi", "IN")))} है।", intent = p.intent)
            }
            "assistant.joke" -> say("Why did the car apply for a job? It wanted to stop being a drive-in and become a drive-on!",
                "गाड़ी ने डॉक्टर से कहा, मुझे थकान रहती है। डॉक्टर बोला, आप बहुत ज़्यादा चल रही हैं, थोड़ा पार्क कीजिए!", intent = p.intent)
            "assistant.help" -> say("Try: \"open the driver door\", \"set AC to 22\", \"play Badshah on Spotify\", \"call Yash\", \"read my messages\" or \"navigate to the railway station\".",
                "बोलिए: \"ड्राइवर का दरवाज़ा खोलो\", \"एसी 22 पर करो\", \"स्पॉटिफाई पर बादशाह चलाओ\", \"यश को कॉल करो\", \"मैसेज पढ़ो\" या \"रेलवे स्टेशन का रास्ता दिखाओ\"।", intent = p.intent)
            "assistant.cancel" -> { pending = null; say("Cancelled.", "रद्द कर दिया।", intent = p.intent) }
            "assistant.stop_speaking" -> say("", "", intent = p.intent)
            "assistant.repeat" -> lastReply?.copy(intent = "assistant.repeat") ?: say("I haven't said anything yet.", "मैंने अभी कुछ नहीं कहा।", intent = p.intent)
            "assistant.history" -> { env.openRoute("assistant"); say("Here's the conversation history.", "यह रही बातचीत की हिस्ट्री।", intent = p.intent) }
            else -> say("Okay.", "ठीक है।", intent = p.intent)
        }
    }

    private fun dialog(p: Parse): Reply = when (p.intent) {
        "dialog.ask_seat" -> {
            val zone = p.zone ?: "driver"
            pending = Pending.SeatAdjust(zone, ttl())
            env.openRoute("vehicle/seats")
            val who = if (zone == "passenger") "passenger" else "driver"; val whoHi = if (zone == "passenger") "पैसेंजर" else "ड्राइवर"
            say("How should I adjust the $who seat? Forward, back, up, down, or recline?", "$whoHi सीट कैसे एडजस्ट करूँ? आगे, पीछे, ऊपर, नीचे या पीठ पीछे?", Status.NEEDS_INFO, expect = true, intent = p.intent)
        }
        "dialog.ask_door", "dialog.ask_window" -> execute(p.copy(intent = if (p.intent == "dialog.ask_door") "body.door.open" else "window.open", needsZone = true))
        "dialog.ask_lighting" -> { pending = Pending.Value(Parse("cabin.color.ambient.set"), "color", ttl()); say("Which colour would you like for the ambient lights?", "एम्बिएंट लाइट का कौन सा रंग चाहिए?", Status.NEEDS_INFO, true, intent = p.intent) }
        "dialog.ask_fan" -> { pending = Pending.Value(Parse("hvac.fan.set"), "number", ttl()); say("Which fan level, 1 to 7?", "पंखा किस लेवल पर, 1 से 7?", Status.NEEDS_INFO, true, intent = p.intent) }
        "dialog.ask_temperature" -> { pending = Pending.Value(Parse("hvac.temp.set", zone = "all"), "number", ttl()); say("What temperature would you like?", "कितना तापमान रखूँ?", Status.NEEDS_INFO, true, intent = p.intent) }
        "dialog.ask_cap" -> {
            val pt = env.profile.powertrain
            when {
                pt == Powertrain.BEV -> vehicle(Parse("body.charge_flap.open"))
                pt == Powertrain.CNG -> { pending = Pending.Zone(Parse("body.fuel_flap.open"), ttl()); say("Petrol lid or CNG flap?", "पेट्रोल का ढक्कन या सीएनजी वाला?", Status.NEEDS_INFO, true, intent = p.intent) }
                pt.plugIn -> say("Fuel lid or charge port?", "फ्यूल ढक्कन या चार्जिंग पोर्ट?", Status.NEEDS_INFO, true, intent = p.intent)
                else -> vehicle(Parse("body.fuel_flap.open"))
            }
        }
        "dialog.confirm_yes", "dialog.confirm_no" -> say("There's nothing waiting for confirmation.", "अभी पुष्टि के लिए कुछ नहीं है।", intent = p.intent)
        else -> say("Okay.", "ठीक है।", intent = p.intent)
    }

    private fun routine(p: Parse): Reply = when (p.intent) {
        "routine.stop" -> lastMotion?.let { vehicle(Parse("window.stop", zone = it.zone)) } ?: say("Nothing is moving.", "अभी कुछ नहीं हिल रहा।")
        "routine.followup" -> lastMotion?.takeIf { it.intent.startsWith("window.") }?.let { vehicle(it.copy(intent = "window.set", quantities = listOf(Quantity(50.0, "percent")))) }
            ?: run { pending = Pending.Zone(Parse("window.set", quantities = listOf(Quantity(50.0, "percent")), needsZone = true), ttl()); say("Which window should be halfway?", "कौन सी खिड़की आधी करूँ?", Status.NEEDS_INFO, true) }
        "routine.relative" -> lastMotion?.takeIf { it.intent.startsWith("window.") }?.let { vehicle(it.copy(intent = "window.relative", quantities = listOf(Quantity(20.0, "percent")))) }
            ?: say("A little more of what?", "किसको थोड़ा और?", Status.NEEDS_INFO, true)
        "routine.night" -> { listOf("cabin.light.ambient.on", "light.auto_headlights.on").forEach { env.vehicle(VehicleCommand(it, source = "routine")) }; env.vehicle(VehicleCommand("cabin.brightness.ambient.set", quantities = listOf(Quantity(25.0, "percent")))); say("Night comfort on: dim ambient lights and auto headlights.", "नाइट कम्फ़र्ट चालू।") }
        "routine.entry" -> { env.vehicle(VehicleCommand("body.lock.unlock", "all")); env.vehicle(VehicleCommand("hvac.climate.on")); say("Car unlocked and climate on.", "गाड़ी अनलॉक और क्लाइमेट चालू।") }
        "routine.exit" -> { env.vehicle(VehicleCommand("window.close", "all")); env.vehicle(VehicleCommand("hvac.climate.off")); say("Closing windows and switching climate off. Lock the car when you're out.", "खिड़कियाँ बंद और क्लाइमेट बंद कर रही हूँ।") }
        else -> say("That routine isn't set up yet.", "यह रूटीन अभी सेट नहीं है।", Status.UNSUPPORTED)
    }

    // ------------------------------------------------------------------ communication
    private fun resolveContact(spoken: String?, action: String, body: String?, app: MessagingApp?): Pair<Contact?, Reply?> {
        if (spoken.isNullOrBlank()) return null to say("Who should I ${if (action == "call") "call" else "message"}?", if (action == "call") "किसे कॉल करूँ?" else "किसे मैसेज भेजूँ?", Status.NEEDS_INFO, true)
        val found = env.contacts(spoken)
        return when {
            found.isEmpty() -> null to say("I couldn't find $spoken in your contacts.", "$spoken आपके कॉन्टैक्ट में नहीं मिला।", Status.REJECTED, intent = "ivi.$action")
            found.size > 1 -> {
                pending = Pending.ChooseContact(found.take(3), action, body, app, ttl())
                null to say("I found ${found.take(3).joinToString(", ") { it.name }}. Which one?", "${found.take(3).joinToString(", ") { it.name }} मिले। कौन से वाले?", Status.NEEDS_INFO, true, Card.ContactChoice(found.take(3)), "ivi.$action")
            }
            else -> found.first() to null
        }
    }

    private fun call(p: Parse): Reply {
        val via = when (p.slots["app"]) { "whatsapp" -> MessagingApp.WHATSAPP; "telegram" -> MessagingApp.TELEGRAM; else -> null }
        val (c, r) = resolveContact(p.slots["contact"], "call", null, via)
        return r ?: callContact(c!!, via)
    }

    private fun callContact(c: Contact, via: MessagingApp? = null): Reply {
        val demo = if (c.demo) " (demo contact)" else ""
        val en = via?.let { " on ${it.label}" } ?: ""; val hi = via?.let { " को ${it.label} पर" } ?: " को"
        return say("Calling ${c.name}$en$demo.", "${c.name}$hi कॉल कर रही हूँ।",
            card = Card.CallCountdown(c, if (env.settings.confirmBeforeCall) 4 else 0, via), intent = "ivi.call")
    }

    private fun appFor(slot: String?): MessagingApp = when (slot) {
        "whatsapp" -> MessagingApp.WHATSAPP; "telegram" -> MessagingApp.TELEGRAM; "sms" -> MessagingApp.SMS
        else -> env.settings.messagingApp
    }

    private fun message(p: Parse): Reply {
        val app = appFor(p.slots["app"])
        val body = p.slots["body"]
        val (c, r) = resolveContact(p.slots["contact"], "message", body, app)
        if (r != null) return r
        if (body.isNullOrBlank()) {
            pending = Pending.Body(c!!, app, ttl())
            return say("What should I say to ${c.name}?", "${c.name} को क्या लिखूँ?", Status.NEEDS_INFO, true, intent = "ivi.send")
        }
        return previewMessage(c!!, body, app)
    }

    private fun previewMessage(c: Contact, body: String, app: MessagingApp): Reply {
        val clean = body.trim().replaceFirstChar { it.uppercase() }
        if (!env.settings.confirmBeforeMessage) return say("Opening ${app.label} with your message to ${c.name}.", "${app.label} में ${c.name} के लिए मैसेज तैयार है।", card = Card.MessagePreview(c, clean, app), intent = "ivi.send.confirmed")
        pending = Pending.ConfirmMessage(c, clean, app, ttl())
        return say("Message to ${c.name} on ${app.label}: \"$clean\". Shall I send it?", "${c.name} को ${app.label} पर: \"$clean\"। भेज दूँ?", Status.NEEDS_INFO, true,
            Card.MessagePreview(c, clean, app), "ivi.send")
    }

    private fun readMessages(p: Parse): Reply {
        val app = p.slots["app"]
        val list = env.unread().filter { app == null || it.app.contains(app) || it.appLabel.lowercase().contains(app) }
        if (list.isEmpty()) {
            return if (!env.notificationAccess()) say("You have no new messages. To read WhatsApp or Telegram messages, allow notification access for VEGA in Settings.",
                "कोई नया मैसेज नहीं है। व्हाट्सएप या टेलीग्राम मैसेज के लिए सेटिंग्स में वेगा को नोटिफिकेशन एक्सेस दीजिए।", intent = "ivi.read")
            else say("You have no new messages.", "कोई नया मैसेज नहीं है।", intent = "ivi.read")
        }
        env.markRead(list.map { it.key })
        val top = list.take(3)
        return if (env.settings.privacyMode) {
            val en = if (list.size == 1) "You have a ${top[0].appLabel} message from ${top[0].sender}." else "You have ${list.size} new messages, from ${top.joinToString(", ") { "${it.sender} on ${it.appLabel}" }}."
            val hi = if (list.size == 1) "${top[0].sender} का ${top[0].appLabel} पर मैसेज आया है।" else "${list.size} नए मैसेज हैं, ${top.joinToString(", ") { "${it.sender} (${it.appLabel})" }} से।"
            say(en, hi, intent = "ivi.read")
        } else {
            say(top.joinToString(" ") { "${it.sender} on ${it.appLabel} says: ${it.text}." } + if (list.size > 3) " And ${list.size - 3} more." else "",
                top.joinToString(" ") { "${it.sender} ने ${it.appLabel} पर लिखा: ${it.text}।" } + if (list.size > 3) " और ${list.size - 3} मैसेज हैं।" else "", intent = "ivi.read")
        }
    }

    // ------------------------------------------------------------------ navigation
    private fun navigation(p: Parse): Reply {
        val pt = env.profile.powertrain
        val (query, kind, en, hi) = when (p.intent) {
            "ivi.destination" -> listOf(p.slots["place"] ?: "", "destination", "Starting navigation to ${p.slots["place"]}.", "${p.slots["place"]} के लिए नेविगेशन शुरू कर रही हूँ।")
            "ivi.home" -> env.settings.homeAddress.takeIf { it.isNotBlank() }?.let { listOf(it, "home", "Taking you home.", "घर का रास्ता दिखा रही हूँ।") }
                ?: return say("Your home address isn't saved yet. Add it in Settings, then say \"take me home\".", "घर का पता सेव नहीं है। सेटिंग्स में जोड़िए।", Status.NEEDS_INFO, intent = p.intent)
            "ivi.work" -> env.settings.workAddress.takeIf { it.isNotBlank() }?.let { listOf(it, "work", "Navigating to work.", "ऑफ़िस का रास्ता दिखा रही हूँ।") }
                ?: return say("Your work address isn't saved yet. Add it in Settings.", "ऑफ़िस का पता सेव नहीं है। सेटिंग्स में जोड़िए।", Status.NEEDS_INFO, intent = p.intent)
            "ivi.fuel" -> if (!pt.liquidFuel) return say("This is an electric vehicle, so it doesn't need fuel stations.", "यह इलेक्ट्रिक गाड़ी है, इसे पेट्रोल पंप की ज़रूरत नहीं।", Status.UNSUPPORTED, intent = p.intent)
                else listOf(if (pt == Powertrain.DIESEL) "diesel petrol pump" else "petrol pump", "poi", "Finding fuel stations nearby.", "पास के पेट्रोल पंप ढूँढ रही हूँ।")
            "ivi.charge" -> if (!pt.plugIn) return say("This vehicle doesn't charge from a plug.", "यह गाड़ी प्लग से चार्ज नहीं होती।", Status.UNSUPPORTED, intent = p.intent)
                else listOf("EV charging station", "poi", "Finding charging stations nearby.", "पास के चार्जिंग स्टेशन ढूँढ रही हूँ।")
            "ivi.cng_station" -> if (!pt.hasCng) return say("This vehicle doesn't use CNG.", "यह गाड़ी सीएनजी पर नहीं चलती।", Status.UNSUPPORTED, intent = p.intent)
                else listOf("CNG station", "poi", "Finding CNG stations nearby.", "पास के सीएनजी स्टेशन ढूँढ रही हूँ।")
            "ivi.parking" -> listOf("parking", "poi", "Finding parking nearby.", "पास में पार्किंग ढूँढ रही हूँ।")
            "ivi.food" -> listOf("restaurant", "poi", "Finding restaurants nearby.", "पास के रेस्टोरेंट ढूँढ रही हूँ।")
            "ivi.service" -> listOf("car service centre", "poi", "Finding a service centre.", "सर्विस सेंटर ढूँढ रही हूँ।")
            "ivi.calendar" -> {
                val ev = env.calendar().filter { it.startTime.toLocalDate() == env.now().toLocalDate() }
                env.openRoute("calendar")
                return if (ev.isEmpty()) say("Nothing on your calendar today.", "आज कैलेंडर में कुछ नहीं है।", intent = p.intent)
                else say("Today: " + ev.joinToString("; ") { "${it.title} at ${it.startTime.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))}" } + ".",
                    "आज: " + ev.joinToString("; ") { "${it.title}, ${it.startTime.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))}" } + "।", intent = p.intent)
            }
            "ivi.reminder" -> {
                val at = env.now().plusHours(1).withMinute(0)
                env.addEvent("Reminder", at)
                return say("Reminder added for ${at.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))}. You can edit it in Calendar.", "रिमाइंडर ${at.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))} के लिए जोड़ दिया।", intent = p.intent)
            }
            "ivi.stop" -> { env.openRoute("home"); return say("Navigation preview cleared. If Google Maps is guiding you, end it there.", "नेविगेशन बंद। गूगल मैप्स में चल रहा हो तो वहाँ बंद करें।", intent = p.intent) }
            else -> { env.openRoute("home"); return say("Showing the map.", "मैप दिखा रही हूँ।", intent = p.intent) }
        }
        if (query.isBlank()) return say("Where would you like to go?", "कहाँ जाना है?", Status.NEEDS_INFO, true, intent = p.intent)
        return if (env.navigate(query, kind)) say(en, hi, intent = p.intent)
        else say("I couldn't start navigation right now. Check the internet connection.", "अभी नेविगेशन शुरू नहीं हो पाया। इंटरनेट जाँचें।", Status.REJECTED, intent = p.intent)
    }

    // ------------------------------------------------------------------ media
    private fun providerLabel(p: String) = when (p) { "youtube" -> "YouTube"; "spotify" -> "Spotify"; "ytmusic" -> "YouTube Music"; else -> p }

    private fun media(p: Parse): Reply {
        val i = p.intent
        val q = p.slots["query"]
        val provider = when {
            p.slots["provider"] != null -> p.slots["provider"]!!
            i.startsWith("media.content.") -> when (env.settings.musicApp) {
                com.vega.ivi.core.MusicApp.SPOTIFY -> "spotify"; com.vega.ivi.core.MusicApp.YT_MUSIC -> "ytmusic"
                com.vega.ivi.core.MusicApp.YOUTUBE -> "youtube"; com.vega.ivi.core.MusicApp.LOCAL -> "local"
            }
            else -> null
        }
        if ((i == "media.provider.play" || i.startsWith("media.content.") || i == "media.local.play") && provider != null) {
            if (provider == "local") {
                val n = env.playLocal(q)
                env.openRoute("music")
                return if (n > 0) say(if (q.isNullOrBlank()) "Playing your downloaded music." else "Playing ${q.titled()} from your library.",
                    if (q.isNullOrBlank()) "आपके डाउनलोड किए गाने चला रही हूँ।" else "आपकी लाइब्रेरी से ${q} चला रही हूँ।", intent = i)
                else say(if (q.isNullOrBlank()) "Your local library is empty. Add songs in Music, then ask again." else "I couldn't find ${q.titled()} in your downloaded music.",
                    if (q.isNullOrBlank()) "लोकल लाइब्रेरी खाली है। म्यूज़िक में गाने जोड़िए।" else "डाउनलोड किए गानों में $q नहीं मिला।", Status.REJECTED, intent = i)
            }
            if (provider == "radio") { env.openRoute("radio"); return say("Opening radio.", "रेडियो खोल रही हूँ।", intent = i) }
            if (!env.providerInstalled(provider)) return say("${providerLabel(provider)} isn't installed on this head unit.", "${providerLabel(provider)} इस डिवाइस पर इंस्टॉल नहीं है।", Status.UNSUPPORTED, intent = i)
            if (q.isNullOrBlank()) { env.openApp(provider); return say("Opening ${providerLabel(provider)}.", "${providerLabel(provider)} खोल रही हूँ।", intent = i) }
            env.playProvider(provider, q, p.slots["kind"] == "artist" || i == "media.content.artist")
            return say("Playing ${q.titled()} on ${providerLabel(provider)}.", "${providerLabel(provider)} पर $q चला रही हूँ।", intent = i)
        }
        val action = i.removePrefix("media.")
        return when (action) {
            "play", "resume" -> { env.media("play"); say("Playing.", "चला रही हूँ।", intent = i) }
            "pause" -> { env.media("pause"); say("Paused.", "रोक दिया।", intent = i) }
            "next" -> { env.media("next"); say("Next track.", "अगला गाना।", intent = i) }
            "previous" -> { env.media("previous"); say("Previous track.", "पिछला गाना।", intent = i) }
            "mute" -> { env.media("mute"); say("Muted.", "आवाज़ बंद।", intent = i) }
            "unmute" -> { env.media("unmute"); say("Unmuted.", "आवाज़ चालू।", intent = i) }
            "volume_up" -> { env.media("volume_up"); say("Volume up.", "आवाज़ बढ़ा दी।", intent = i) }
            "volume_down" -> { env.media("volume_down"); say("Volume down.", "आवाज़ कम कर दी।", intent = i) }
            "volume.set" -> {
                val v = p.quantities.firstOrNull()?.value?.toInt() ?: return run { pending = Pending.Value(p, "number", ttl()); say("What volume, in percent?", "आवाज़ कितने प्रतिशत?", Status.NEEDS_INFO, true) }
                env.media("volume", v.coerceIn(0, 100)); say("Volume ${v.coerceIn(0, 100)} percent.", "आवाज़ ${v.coerceIn(0, 100)} प्रतिशत।", intent = i)
            }
            "source.fm", "source.dab", "radio.set", "source.stream" -> { env.openRoute("radio"); say("Opening radio.", "रेडियो खोल रही हूँ।", intent = i) }
            "source.usb", "source.bluetooth" -> { env.openRoute("music"); say("Opening local music.", "लोकल म्यूज़िक खोल रही हूँ।", intent = i) }
            "app.video" -> openApp("youtube")
            "app.browser" -> openApp("browser")
            "favorite", "remove_favorite" -> say("Favourites are managed in the music app.", "फ़ेवरेट म्यूज़िक ऐप में सेव करें।", intent = i)
            else -> say("That audio setting isn't available on this head unit.", "यह ऑडियो सेटिंग इस डिवाइस पर उपलब्ध नहीं है।", Status.UNSUPPORTED, intent = i)
        }
    }

    private fun openApp(app: String): Reply {
        val internal = mapOf("music" to "music", "radio" to "radio", "calendar" to "calendar", "settings" to "settings", "climate" to "climate",
            "controls" to "vehicle", "apps" to "apps", "energy" to "energy", "phone" to "phone", "messages" to "messages")
        internal[app]?.let { env.openRoute(it); return say("Opening ${app.titled()}.", "${app.titled()} खोल रही हूँ।", intent = "app.open") }
        val label = when (app) { "youtube" -> "YouTube"; "ytmusic" -> "YouTube Music"; "spotify" -> "Spotify"; "maps" -> "Google Maps"; "whatsapp" -> "WhatsApp"; "telegram" -> "Telegram"; "netflix" -> "Netflix"; "browser" -> "the browser"; else -> app }
        if (app == "maps" && !env.providerInstalled("maps")) { env.openRoute("home"); return say("Showing the VEGA map.", "वेगा मैप दिखा रही हूँ।", intent = "app.open") }
        return if (env.openApp(app)) say("Opening $label.", "$label खोल रही हूँ।", intent = "app.open")
        else say("$label isn't installed on this head unit.", "$label इस डिवाइस पर इंस्टॉल नहीं है।", Status.UNSUPPORTED, intent = "app.open")
    }

    private fun display(p: Parse): Reply = when (p.intent) {
        "ui.dark" -> { env.setTheme(true); say("Dark theme on.", "डार्क थीम चालू।", intent = p.intent) }
        "ui.light" -> { env.setTheme(false); say("Light theme on.", "लाइट थीम चालू।", intent = p.intent) }
        "ui.top" -> { env.focus("top"); say("Top view.", "ऊपर से व्यू।", intent = p.intent) }
        "ui.rear" -> { env.focus("rear"); say("Rear view.", "पीछे से व्यू।", intent = p.intent) }
        "ui.exterior", "ui.reset_camera" -> { env.focus("home"); say("Exterior view.", "बाहर का व्यू।", intent = p.intent) }
        "ui.interior", "ui.xray" -> say("This vehicle model has no interior or cut-away view.", "इस मॉडल में अंदर का व्यू उपलब्ध नहीं है।", Status.UNSUPPORTED, intent = p.intent)
        else -> if (p.intent.startsWith("camera.")) { env.openRoute("vehicle/cameras"); say("No camera feed is connected in this demo; showing the parking view.", "इस डेमो में कैमरा फ़ीड नहीं जुड़ी है; पार्किंग व्यू दिखा रही हूँ।", intent = p.intent) }
        else { env.openRoute("settings"); say("Opening display settings.", "डिस्प्ले सेटिंग्स खोल रही हूँ।", intent = p.intent) }
    }

    private fun String.titled() = split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

    companion object {
        /** Convenience for tests: a mention string back to enum. */
        fun mention(s: String) = ZoneMention.valueOf(s)
    }
}
