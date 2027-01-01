package com.gemai.demoui.voice

import com.gemai.demoui.platform.Notifications
import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import com.gemai.demoui.model.Cockpit
import com.gemai.demoui.model.NavigationMode
import com.gemai.demoui.model.PlaceKind
import com.gemai.demoui.model.mapPlaces
import com.gemai.demoui.model.pageNames
import com.gemai.gemcar.GemCar
import com.gemai.demoui.platform.AiSettings
import com.gemai.gemvoice.BrainEnv
import com.gemai.gemvoice.CloudAi
import com.gemai.gemvoice.GemBrain
import com.gemai.gemvoice.ActionThread
import com.gemai.gemvoice.GemAgent
import com.gemai.gemvoice.GemAssistant
import com.gemai.gemvoice.GemMode
import com.gemai.gemvoice.ToolChat
import com.gemai.gemvoice.ManualIndex
import com.gemai.gemvoice.Reply
import com.gemai.gemvoice.nlu.Lang
import com.gemai.gemvoice.nlu.Nlu
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** What the voice overlay shows. */
enum class VoicePhase { IDLE, WAKE, LISTENING, THINKING, SPEAKING }

/**
 * Gem's voice: microphone (Google speech recognition, en-IN / hi-IN with automatic switching) → [GemBrain] →
 * speech (Google text-to-speech). Each reply opens the screen that shows the result, then returns to the previous
 * screen shortly after Gem finishes speaking.
 */
class GemVoice(private val m: Cockpit) {
    private val ctx = m.getApplication<android.app.Application>()
    /** Manual search index for the active car, rebuilt when the car changes. */
    private var manualIndex: Pair<List<com.gemai.gemvoice.ManualTopic>, ManualIndex>? = null

    var phase by mutableStateOf(VoicePhase.IDLE); private set
    /** What Gem heard (live while listening). */
    var heard by mutableStateOf(""); private set
    var reply by mutableStateOf<Reply?>(null); private set
    var level by mutableFloatStateOf(0f); private set
    /** The overlay is shown from the first tap until a few seconds after the last reply. */
    var visible by mutableStateOf(false); private set
    var lastError by mutableStateOf<String?>(null); private set
    /** Experimental: keeps Google's recogniser listening for "Hey Gem" (most devices beep at each restart). */
    var handsFree by mutableStateOf(false); private set
    /** The driver can switch Gem's microphone off (no listening at all) and its voice off (replies on screen only). */
    var micOn by mutableStateOf(true); private set
    var speakerOn by mutableStateOf(true); private set
    /** Bumps each time a spoken word starts; the glow pulses with it. */
    var wordTick by mutableIntStateOf(0); private set
    var wordSize by mutableIntStateOf(0); private set
    private var mutedJob: Job? = null
    /** Cloud AI settings and client. The key comes from the encrypted store at request time. */
    val aiSettings by lazy { AiSettings(ctx) }
    val cloud by lazy { CloudAi(models = { aiSettings.models() }, key = { aiSettings.key() }) }

    private val env = object : BrainEnv {
        override val car: GemCar get() = m.vehicle
        override val vehicleCode: String get() = m.profile.name
        override val powertrain: String get() = m.spec.powertrain.name
        override val tankLitres: Int get() = m.profile.energy.optInt("tank_l")
        override fun has(feature: String): Boolean = m.has(feature)
        override val rightHandDrive: Boolean get() = m.shell?.rightHandDrive == true
        override fun without(option: String): Boolean = m.shell?.lacks(option) == true
        override val routeKm: Int? get() = m.shell?.routeKm
        override fun owns(text: String): Boolean = m.shell?.owns(text) == true
        override fun own(text: String): Reply? = m.shell?.intercept(text) ?: modeCommand(text)
        override fun setting(id: String): Any? = when (id) {
            "profile" -> m.profileName
            "glovebox", "washMode" -> m.flag(id)
            "speechRate" -> speechRate
            else -> m.shell?.setting(id) ?: m.pref(id)
        }
        override fun changeSetting(id: String, value: Any): Boolean {
            if (id == "speechRate" && value is Number) { speechRate = value.toFloat(); return true }
            if (m.shell?.changeSetting(id, value) == true) return true
            when (id) {
                "profile" -> m.switchProfile(value as String)
                "washMode" -> m.saveSettings(mapOf(id to value), null)
                else -> m.changeSetting(id, value)
            }
            return setting(id) == value
        }
        override val manual: ManualIndex get() = manualIndex?.takeIf { it.first === m.manual }?.second
            ?: ManualIndex(m.manual).also { manualIndex = m.manual to it }
        override fun media(action: String, value: Int?, query: String?): Boolean {
            m.shell?.media(action, value, query)?.let { return it }
            when (action) {
                "play" -> m.playMusic(true)
                "pause" -> m.playMusic(false)
                "next" -> { m.skip(1); if (m.ext == null) m.playMusic(true) }
                "previous" -> { m.skip(-1); if (m.ext == null) m.playMusic(true) }
                "volume" -> m.setVol(value ?: m.volume)
                "mute" -> if (m.volume > 0) m.toggleMute()
                "unmute" -> if (m.volume == 0) m.toggleMute()
                "search" -> {
                    val q = query.orEmpty().lowercase().trim()
                    val i = m.library.indexOfFirst { q.isNotEmpty() && (q in it.title.lowercase() || q in it.artist.lowercase() || it.title.lowercase() in q) }
                    when {
                        i >= 0 -> m.selectSong(i)
                        // Not in Gem's library: ask the music app that is open (Spotify, YouTube Music) to find it.
                        q.isNotEmpty() && com.gemai.demoui.platform.MediaHub.ext != null -> com.gemai.demoui.platform.MediaHub.playSearch(q)
                        else -> m.playMusic(true)
                    }
                }
                "seek" -> m.seekTo((value ?: 0).toFloat().coerceIn(0f, m.track.duration))
                "seek_by" -> m.seekTo((m.elapsed + (value ?: 0)).coerceIn(0f, m.track.duration))
                "shuffle", "repeat", "like" -> return if (m.ext != null) com.gemai.demoui.platform.MediaHub.custom(action, (value ?: 1) == 1) else m.playMode(action, (value ?: 1) == 1)
                else -> return false
            }
            return true
        }
        override fun play(query: String?, provider: String?, kind: String): String? {
            m.shell?.play(query, provider, kind)?.let { return it.on }
            val I = com.gemai.demoui.platform.Integrations
            val q = query?.lowercase()?.trim()
            if (provider == null || provider == "radio") {
                val wanted = q?.let { if (provider == "radio") "$it radio" else it }
                // Gem's own library first, then the music app that is already playing, then the driver's music app.
                val i = wanted?.let { w -> m.library.indexOfFirst { w in it.title.lowercase() || w in it.artist.lowercase() || it.title.lowercase() in w } } ?: -1
                return when {
                    wanted == null -> { m.playMusic(true); "" }
                    i >= 0 -> { m.selectSong(i); "" }
                    com.gemai.demoui.platform.MediaHub.ext != null -> { com.gemai.demoui.platform.MediaHub.playSearch(wanted); m.ext?.app ?: "" }
                    else -> I.defaultMusicApp(ctx)?.let { I.play(ctx, it, wanted, kind) } ?: if (kind == "podcast") null else { m.playMusic(true); BrainEnv.OTHER_MUSIC }
                }
            }
            return I.play(ctx, provider, query, kind)
        }
        override fun volume(): Int = m.volume
        override fun nowPlaying(): String? = if (m.shell?.samples == false) m.shell?.nowPlaying() else m.track.let { t -> "${t.title}${if (t.artist.isNotBlank()) " by ${t.artist}" else ""}" + if (t.external) " (${t.source.removePrefix("Playing from ").let { "on $it" }})" else "" }
        override fun navigate(kind: String, query: String?): Boolean {
            m.shell?.navigate(kind, query)?.let { return it }
            if (kind == "stop") return (m.destination != null).also { m.resetNavigation() }
            if (kind == "traffic" || kind == "avoid_tolls") return false
            if (kind == "nearby") return !query.isNullOrBlank() && com.gemai.demoui.platform.Integrations.nearby(ctx, query)
            if (kind == "route") return !query.isNullOrBlank() && (mapPlaces.firstOrNull { query.lowercase() in it.name.lowercase() }?.let { m.goHome(); m.choosePlace(it); true }
                ?: com.gemai.demoui.platform.Integrations.route(ctx, query))
            val place = when (kind) {
                "home" -> mapPlaces.firstOrNull { it.kind == PlaceKind.Home }
                "work" -> mapPlaces.firstOrNull { it.kind == PlaceKind.Work }
                "charge" -> mapPlaces.firstOrNull { it.kind == PlaceKind.Charging }
                else -> query?.lowercase()?.let { q -> mapPlaces.firstOrNull { q in it.name.lowercase() || it.name.lowercase() in q || q in it.detail.lowercase() } }
                    ?: mapPlaces.firstOrNull { p -> kind in p.kind.name.lowercase() }
            } ?: return when {
                query.isNullOrBlank() -> kind in setOf("fuel", "food", "parking") && com.gemai.demoui.platform.Integrations.nearby(ctx, mapOf("fuel" to "petrol pump", "food" to "restaurants", "parking" to "parking").getValue(kind))
                kind == "place" -> m.openInMaps(query)
                else -> false
            }
            m.goHome(); m.choosePlace(place); m.startNavigation()
            return true
        }
        override fun openApp(name: String): Boolean {
            m.shell?.openApp(name)?.let { return it }
            when (name.lowercase()) {
                "notes", "phone", "messages", "manual" -> { m.goHome(); m.builtInApp = name.lowercase(); return true }
                "music" -> { m.goHome(); m.musicOpen = true; return true }
                "home" -> { m.goHome(); return true }
                "settings" -> { m.goHome(); m.settingsOpen = true; return true }
                "maps", "calendar" -> { m.goHome(); return true }
            }
            val n = name.lowercase().replace(" ", "")
            val e = m.appList.firstOrNull { it.id == n && it.installed } ?: m.appList.firstOrNull { it.installed && it.label.lowercase().replace(" ", "").contains(n) }
                ?: m.appList.firstOrNull { it.installed && n.contains(it.label.lowercase().replace(" ", "")) && it.label.length > 2 } ?: return false
            m.openApp(e); return true
        }
        override fun addReminder(text: String, at: java.time.LocalDateTime?): Boolean {
            val due = (at ?: java.time.LocalDateTime.now().plusHours(1)).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            m.addReminder(text, due); m.notesTab = 1; return true
        }
        override fun addNote(text: String): Boolean { m.addNote(text); m.notesTab = 0; return true }
        override fun removeLastNote(): Boolean { val n = m.notes.firstOrNull() ?: return false; m.deleteNote(n.id); return true }
        override fun removeLastReminder(): Boolean { val r = m.reminders.maxByOrNull { it.id } ?: return false; m.deleteReminder(r.id); return true }
        override fun contact(spoken: String): String? = if (m.shell?.hidden == true) null else com.gemai.gemvoice.PeopleNames.find(spoken, m.contacts.map { it.name }) ?: m.findContact(spoken)?.name
        override fun contactLike(spoken: String): String? = if (m.shell?.hidden == true) null else com.gemai.gemvoice.PeopleNames.near(spoken, m.contacts.map { it.name }) ?: m.findContact(spoken)?.name
        override fun call(name: String): Boolean {
            val c = m.findContact(name) ?: return false
            return m.startCall(c.name, c.number)
        }
        override fun callOn(name: String, app: String?, video: Boolean): Boolean =
            com.gemai.demoui.platform.Integrations.call(ctx, m.findContact(name)?.name ?: name, app ?: "whatsapp", video)
        override fun dial(number: String): Boolean = m.startCall(number, number)
        override fun recentCalls(): List<Pair<String, Boolean>> = if (m.shell?.hidden == true) emptyList() else m.shell?.recentCalls() ?: m.recentCalls.map { it.name to it.incoming }
        override fun locationLink(): String? = m.phone.whereAmI()
        override fun eta(): String? = m.etaText()
        override val guiding: Boolean get() = m.shell?.guiding ?: (eta() != null)
        override fun setAlarm(at: java.time.LocalDateTime): Boolean =
            com.gemai.demoui.platform.Integrations.alarm(ctx, at.hour, at.minute, "Wake up") || addReminder("Wake-up alarm", at)
        override fun answerCall(): Boolean = m.answerCall()
        override fun hangUp(): Boolean = m.shell?.hangUp() ?: (m.call != null).also { m.hangUp() }
        override fun sendMessage(name: String, body: String, app: String?): String? =
            m.sendMessage(name, m.findContact(name)?.number, body, app).lowercase().takeIf { it != "demo" || m.shell?.samples != false }?.let {
                val draft = if ("draft" in it) "_draft" else ""
                if (it == "demo" || it == "sms") it else if ("whats" in it) "whatsapp$draft" else if ("telegram" in it) "telegram$draft" else it
            }
        override fun messages(app: String?): List<Pair<String, String>> = (if (m.shell?.hidden == true) emptyList() else Notifications.messagesFrom())
            .filter { app == null || it.app.lowercase().replace(" ", "").contains(app) }
            .map { it.title to it.text }
        override fun agenda(): List<String> = (if (m.shell?.hidden == true) emptyList() else m.events).take(3).map { e ->
            val t = java.time.Instant.ofEpochMilli(e.begin).atZone(java.time.ZoneId.systemDefault())
            val day = when (t.toLocalDate()) { java.time.LocalDate.now() -> ""; java.time.LocalDate.now().plusDays(1) -> " tomorrow"; else -> " on " + t.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH) }
            "${e.title} at ${t.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH))}$day"
        }
        override fun sos(): Boolean { m.startSos(); return true }
        override fun later(delayMs: Long, command: String): Boolean = runLater(delayMs, command)
        override fun cancelLater(): Boolean = laterJobs.any { it.isActive }.also { laterJobs.forEach { j -> j.cancel() }; laterJobs.clear() }
        override fun cancelSos(): Boolean = (m.sosAt != null).also { if (it) m.cancelSos() }
    }

    /** Gem has asked something and waits for the answer. */
    val waiting: Boolean get() = engine.isInitialized() && brain.hasPending
    private val engine = lazy {
        GemBrain(Nlu.load(GemBrain::class.java.getResourceAsStream("/nlu/catalogue.json")!!.bufferedReader().readText()), env)
    }
    private val brain: GemBrain by engine
    /** Loads the command engine ahead of the first command (it takes a moment on a head unit); any thread. */
    fun warmUp() { brain; com.gemai.gemvoice.Exact.read("AC on"); com.gemai.gemvoice.Said.plain("good morning") }
    /** Car and app actions run on the main thread even when the AI model is answering on a worker thread. */
    private val mainThread = object : ActionThread {
        override fun <T> run(block: () -> T): T =
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) block() else kotlinx.coroutines.runBlocking(Dispatchers.Main) { block() }
    }
    private val agent by lazy { GemAgent(brain, env, ToolChat { msgs, tools -> cloud.chat(msgs, tools) }, mainThread) }
    /** Routes each request by the chosen mode (offline engine, hybrid, full AI). */
    private val assistant by lazy { GemAssistant(brain, mainThread) { agent.takeIf { aiSettings.hasKey } } }
    /** Who answered the last request, for the overlay: "engine" or "ai". */
    var answeredBy by mutableStateOf(""); private set
    private val input by lazy { SpeechInput(ctx).also { it.wakeOffline = m.shell?.offlineWake == true; it.earMode = runCatching { EarMode.valueOf(ctx.getSharedPreferences("gem_voice", 0).getString("ear", "AUTO")!!) }.getOrDefault(EarMode.AUTO) } }
    private val output by lazy { SpeechOutput(ctx).also { it.rate = speechRate } }
    /** How fast Gem speaks; 1 is the voice's own speed. */
    private var speechRate: Float
        get() = ctx.getSharedPreferences("gem_voice", 0).getFloat("rate", 1f)
        set(v) { ctx.getSharedPreferences("gem_voice", 0).edit().putFloat("rate", v.coerceIn(.6f, 1.5f)).apply(); output.rate = v.coerceIn(.6f, 1.5f) }
    private var returnJob: Job? = null
    private var hideJob: Job? = null
    private var snapshot: Snapshot? = null
    private var shown: Snapshot? = null

    private fun micAllowed() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun start() {
        input.onFinal = { text -> lastSpoken = text; handle(text) }
        input.onWake = { rest -> if (rest.isBlank()) listen(greet = true) else { lastSpoken = rest; handle(rest) } }
        // Ends listening early once the words already make a complete, confident command.
        input.understood = { t -> brain.confident(t) }
        input.pick = { l -> brain.pick(l) }
        input.sense = { t -> brain.sense(t) }
        input.tooShortToBeSure = { t -> brain.tooShortToBeSure(t) }
        input.expected = { expectedWords() }
        input.onVoice = { t, pcm -> m.shell?.heardVoice(t, pcm) }
        input.preferHere = { m.shell?.needsVoice == true }
        input.onError = { e ->
            when (e) {
                "wake-restart" -> scheduleWake(400)
                "nomatch" -> if (phase == VoicePhase.LISTENING || phase == VoicePhase.THINKING) {
                    heard = ""
                    // Silence after Gem asked something (or after a tap): ask once more and keep listening, then stop quietly.
                    misses++
                    if (misses == 1) say(Reply(if (awaiting) "Sorry, I didn't hear you. Go ahead." else "I didn't catch that. Go ahead.", "सुन नहीं पाई, फिर से बोलिए।"), listenAfter = true)
                    else { misses = 0; awaiting = false; phase = VoicePhase.IDLE; level = 0f; quiet(false); brain.cancelPending(); scheduleHide(1500); scheduleWake(800) }
                }
                "network" -> { lastError = "Speech recognition needs the offline language pack or a connection."; phase = VoicePhase.IDLE; quiet(false); scheduleHide(4000) }
                // Google lost the connection mid-command: the offline ear takes the next turns, starting now.
                "network-offline" -> { lastError = "No connection: listening offline now, please say it again."; phase = VoicePhase.LISTENING; input.listen() }
                "unavailable" -> { lastError = "This unit can't hear commands yet: no speech recognition is installed."; phase = VoicePhase.IDLE; level = 0f; awaiting = false; quiet(false); scheduleHide(4000) }
                else -> { phase = VoicePhase.IDLE; quiet(false); scheduleHide(2500); scheduleWake(1000) }
            }
        }
        output.onWord = { n -> m.viewModelScope.launch { wordSize = n; wordTick++ } }
        output.onDone = { if (output.guard != null) hearsItself = output.gaveSound; m.viewModelScope.launch { afterSpeech() } }
        m.viewModelScope.launch { input.level.collectLatest { level = it } }
        m.viewModelScope.launch { input.partial.collectLatest { if (phase == VoicePhase.LISTENING && it.isNotBlank()) heard = it } }
        scheduleWake(1500)
    }

    /** The mic button: listen now (or stop if already listening or speaking). */
    fun tap() {
        when (phase) {
            VoicePhase.LISTENING, VoicePhase.SPEAKING, VoicePhase.THINKING -> stop()
            else -> { misses = 0; awaiting = false; listen(greet = false) }
        }
    }

    /** Drops the conversation so far (another car is now active). */
    fun forget() {
        if (phase != VoicePhase.IDLE) stop()
        // Still loading after the start: nothing has been said yet, and the screen must not wait for it.
        if (engine.isInitialized()) assistant.reset()
        reply = null; heard = ""
    }

    fun stop() {
        turnId++ // an answer still on its way is dropped
        mutedJob?.cancel()
        input.stop(); output.stop(); phase = VoicePhase.IDLE; level = 0f; quiet(false); scheduleHide(1500); scheduleWake(800)
    }

    private fun listen(greet: Boolean) {
        if (!micOn) { visible = true; hideJob?.cancel(); lastError = "Microphone is off. Tap the mic to turn it on."; scheduleHide(4000); return }
        if (!micAllowed()) { visible = true; lastError = "Allow the microphone to talk to Gem."; m.requestMic(); scheduleHide(4000); return }
        returnJob?.cancel(); hideJob?.cancel()
        lastError = null; heard = ""; if (!greet) reply = null
        visible = true; phase = VoicePhase.LISTENING
        output.stop(); quiet(true); input.listen()
        if (aiSettings.mode != GemMode.OFFLINE && aiSettings.hasKey) m.viewModelScope.launch(Dispatchers.IO) { cloud.warm() }
    }

    /** While the driver talks: other audio is turned down, Gem's own music with it, and a real car may slow its fan. */
    private fun quiet(on: Boolean) {
        if (on) output.audio.begin() else if (phase != VoicePhase.SPEAKING) output.audio.end()
        m.localMusic.duck(on); m.vehicle.hush(on)
    }

    /** What the recogniser should expect to hear: the driver's own contacts and apps, and the car's words. */
    private fun expectedWords(): List<String> = (m.contacts.map { it.name } + m.appList.filter { it.installed }.map { it.label } + mapPlaces.map { it.name } + CAR_WORDS).distinct().take(300)

    /** Text from the microphone, the presenter panel or tests. */
    fun handle(text: String) {
        if (text.isBlank()) { stop(); return }
        if (m.sosAt != null && brain.callsOffSos(text)) {
            m.cancelSos(); brain.cancelPending()
            visible = true; heard = text
            val r = Reply("SOS cancelled.", "SOS रद्द कर दिया।"); reply = r; say(r, listenAfter = false); return
        }
        visible = true; heard = text; phase = VoicePhase.THINKING; hideJob?.cancel(); misses = 0
        m.vehicle.hush(false)          // the music stays down until Gem has answered
        brain.unsureHearing = input.fromOffline && text == lastSpoken
        val h = input.lastHeard?.takeIf { brain.unsureHearing && it.text == text }
        brain.loneHearing = h?.alone == true; brain.loud = h?.noisy == true; brain.alsoHeard = h?.alternatives.orEmpty()
        val began = android.os.SystemClock.elapsedRealtime()
        val id = ++turnId
        speaks = com.gemai.gemvoice.nlu.Normalizer.langOf(com.gemai.gemvoice.nlu.Normalizer.stripWake(text), emptyList()).let { if (text.trim().contains(' ')) it else speaks }
        m.viewModelScope.launch {
            val several = m.shell?.inCall != true && m.sosAt == null && brain.isSeveral(text)
            if (!several) m.shell?.intercept(text)?.let { r -> reply = r; say(r, listenAfter = r.expectReply); return@launch }
            if (!several) (modeCommand(text) ?: if (brain.hasPending) null else com.gemai.gemvoice.Said.plain(text)?.let { modeCommand(it)?.copy(lang = speaks) })?.let { r -> reply = r; say(r, listenAfter = false); return@launch }
            assistant.mode = aiSettings.mode
            // Offline the engine answers in milliseconds on this thread; the AI model's network round trip runs on a worker.
            val r = if (aiSettings.mode == GemMode.OFFLINE || !aiSettings.hasKey) assistant.respond(text)
                // One request at a time: the AI's memory and the car see turns in the order they were spoken.
                else turnLock.withLock { withContext(Dispatchers.IO) { runCatching { assistant.respond(text) }.getOrElse { mainThread.run { brain.handle(text) }.copy(needsAi = false) } } }
            // The driver stopped Gem, or spoke again, while this one was thinking: its actions stand, its words don't.
            if (id != turnId) { m.syncCar(); return@launch }
            answeredBy = assistant.lastSource
            m.syncCar()
            log(text, r, android.os.SystemClock.elapsedRealtime() - began)
            show(r)
            // A question back to the driver keeps the microphone open for the answer.
            say(r, listenAfter = r.expectReply || r.text.trimEnd().endsWith("?"))
        }
    }

    /** "Switch to offline mode", "use full AI", "which mode are you in". */
    private fun modeCommand(text: String): Reply? {
        val t = text.lowercase()
        if (!Regex("\\bmode\\b|मोड").containsMatchIn(t)) return null
        // The car has modes too: "current drive mode", "hybrid eco mode", and all of a hybrid car's.
        if (Regex("\\b(?:drive|driving|eco|sport|comfort|ev|electric|battery|car|gaadi|night|dark|light|valet|guest|camp|pet|wash|parking)\\b|ड्राइव|ईको|इको|स्पोर्ट|इलेक्ट्रिक|बैटरी|गाड़ी|कार|नाइट|डार्क|वैले|कैंप|पार्किंग").containsMatchIn(t)) return null
        if (Regex("hybrid|हाइब्रिड").containsMatchIn(t) && (m.car.let { env.powertrain }.endsWith("HEV") || Regex("select|chuno|चुनो").containsMatchIn(t))) return null
        if (Regex("which|what|kaun|kis\\b|कौन|किस|current").containsMatchIn(t)) {
            val md = aiSettings.mode
            return inTheirWords(text, Reply("I'm in ${md.label} mode. ${md.detail}", "मैं अभी ${MODE_HI.getValue(md)} मोड में हूँ।"))
        }
        if (!Regex("switch|change|use|go|turn|set|enable|chalu|chalao|karo|लगाओ|करो|चालू").containsMatchIn(t)) return null
        val md = when {
            Regex("offline|ऑफलाइन").containsMatchIn(t) -> GemMode.OFFLINE
            Regex("hybrid|हाइब्रिड").containsMatchIn(t) -> GemMode.HYBRID
            Regex("\\b(full ai|ai|online)\\b|एआई").containsMatchIn(t) -> GemMode.AI
            else -> return null
        }
        if (md != GemMode.OFFLINE && !aiSettings.hasKey)
            return inTheirWords(text, Reply("${md.label} mode needs an AI key. Add one in ${if (m.shell?.samples == false) "Settings" else "Management"}, Gem AI. I'll keep using the built-in engine.", "${MODE_HI.getValue(md)} मोड के लिए एपीआई-की चाहिए। ${if (m.shell?.samples == false) "सेटिंग्स में Gem AI" else "मैनेजमेंट"} में जोड़िए।"))
        aiSettings.chooseMode(md)
        return inTheirWords(text, Reply("Switched to ${md.label} mode.", "${MODE_HI.getValue(md)} मोड चालू कर दिया।"))
    }
    private val MODE_HI = mapOf(GemMode.OFFLINE to "ऑफ़लाइन", GemMode.HYBRID to "हाइब्रिड", GemMode.AI to "फ़ुल एआई")
    private fun inTheirWords(said: String, r: Reply) = r.copy(lang = com.gemai.gemvoice.nlu.Normalizer.langOf(said, emptyList()))

    /** A short round trip for the Management screen: (ok, message). */
    suspend fun testAi(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val t = System.currentTimeMillis()
        val a = runCatching { cloud.answer("Reply with one short friendly sentence.", "", emptyList(), "Say hello as Gem, the car's assistant.") }.getOrNull()
        if (a.isNullOrBlank()) false to "Failed: ${cloud.lastError ?: "no answer"}"
        else true to "${System.currentTimeMillis() - t} ms · ${CloudAi.NVIDIA_MODELS.firstOrNull { it.id == cloud.lastModel }?.label ?: cloud.lastModel}: $a"
    }

    /** A tapped "Did you mean…" option: the same as saying "the second one". */
    fun choose(i: Int) {
        val r = reply ?: return
        if (i !in r.choices.indices) return
        input.stop(); output.stop()
        handle(if (r.intent == OFFER) (if (i == 0) "yes" else "no") else if (r.choices.size == 1) "yes" else listOf("first", "second", "third")[i])
    }

    /** Commands to run later ("in five minutes turn off the AC"). */
    private val laterJobs = mutableListOf<Job>()
    private fun runLater(ms: Long, command: String): Boolean {
        laterJobs += m.viewModelScope.launch {
            delay(ms)
            // Not while the driver is mid-conversation with Gem, but not much later than promised either.
            for (i in 1..30) { if (phase == VoicePhase.IDLE || phase == VoicePhase.WAKE) break; delay(1000) }
            brain.unsureHearing = false; brain.loneHearing = false; brain.loud = false; brain.alsoHeard = emptyList()
            val r = brain.handle(command); m.syncCar()
            if (r.kind == com.gemai.gemvoice.Kind.ACTION) announce("As you asked: ${r.en}", "जैसा आपने कहा था: ${r.hi}")
        }
        return true
    }

    /** The last thing that came from a microphone (not typed or tapped). */
    private var lastSpoken: String? = null
    val voiceLog = VoiceLog(ctx)

    /** Times for every spoken command (adb logcat -s GemPerf); words and sound only while the voice log is on. */
    private fun log(text: String, r: Reply, engineMs: Long) {
        if (text != lastSpoken) return
        val h = input.lastHeard?.takeIf { it.text == text }
        val j = org.json.JSONObject().put("ear", input.lastEar).put("speech_ms", h?.speechMs ?: -1).put("wait_ms", h?.waitMs ?: -1).put("read_ms", h?.readMs ?: -1).put("alone", h?.alone == true).put("engine_ms", engineMs).put("early", input.lastWasEarly).put("kind", r.kind.name).put("intent", r.intent)
        voiceLog.add(j, text, input.lastAlternatives, r.text, h?.pcm)
    }

    /** The language Gem uses when it speaks first: the one it was last spoken to in. */
    var speaks: Lang = Lang.EN
    /** Nobody is talking: neither the driver nor Gem. */
    val free: Boolean get() = phase == VoicePhase.IDLE || phase == VoicePhase.WAKE
    private var listenAfterSpeech = false
    /** Bumped for every new request and on stop, so a late answer to an earlier one is not spoken over the next. */
    private var turnId = 0
    private val turnLock = kotlinx.coroutines.sync.Mutex()
    /** Missed answers in a row (silence), and whether Gem is waiting for an answer to its own question. */
    private var misses = 0
    private var awaiting = false

    private fun say(r: Reply, listenAfter: Boolean) {
        reply = r; listenAfterSpeech = listenAfter
        phase = VoicePhase.SPEAKING
        input.markSpeaking(true)
        mutedJob?.cancel()
        // Without an installed Hindi voice, a Hindi reply would be read letter by letter by the English voice: speak the
        // English version instead (the screen still shows the Hindi).
        val hindiOk = r.lang != Lang.HI || output.hindiAvailable || r.en == r.hi || !Regex("[A-Za-z]{2}").containsMatchIn(r.en)
        if (speakerOn) (if (hindiOk) r.lang else Lang.EN).let { l ->
            val over = m.shell?.setting("bargeIn") == true && micOn && micAllowed() && input.offline.ready && !inCall
            output.guard = if (over) guard.also { it.strict = m.shell?.nowPlaying() != null && m.playing || com.gemai.demoui.platform.MediaHub.ext?.playing == true } else null
            output.speak(spoken(if (hindiOk) r.text else r.en, l), l); if (over) listenOver()
        }
        else mutedJob = m.viewModelScope.launch { delay((1200L + r.text.length * 45L).coerceAtMost(7000L)); afterSpeech() }
    }

    /** Knows Gem's own voice in this cabin, so that the driver can talk over it. */
    private val guard = EchoGuard()
    private var guardVolume = -1
    /** The speech engine hands over its own sound, so Gem can tell itself from the driver; null until it has spoken once. */
    var hearsItself: Boolean? = null; private set
    /** A call is on: the other side speaks from the same loudspeaker. */
    private val inCall get() = m.shell?.inCall == true
    /** The driver talks while Gem does: Gem stops, hears them out, and does what they say; when it was nothing, it goes on. */
    private fun listenOver() {
        if (m.volume != guardVolume) { guardVolume = m.volume; guard.louder() }
        val id = turnId; var rest: Pair<String, Lang>? = null; var was: Reply? = null; var after = false
        input.watchFor(guard, spoke = {
            if (phase != VoicePhase.SPEAKING || id != turnId) return@watchFor
            was = reply; after = listenAfterSpeech; rest = output.pause(); phase = VoicePhase.LISTENING; heard = ""
        }) { h ->
            val left = rest ?: return@watchFor; if (phase != VoicePhase.LISTENING || id != turnId) return@watchFor
            val t = h?.text.orEmpty(); val said = was?.let { it.en + " " + it.hi }.orEmpty()
            when {
                EchoGuard.wantsQuiet(t) -> { heard = t; stop() }
                t.isNotBlank() && !EchoGuard.ownWords(t, said) && (brain.confident(t) || brain.sense(t) >= .5 || m.shell?.answers(t) == true) -> { lastSpoken = t; handle(t) }
                left.first.isBlank() -> { reply = was; phase = VoicePhase.SPEAKING; m.viewModelScope.launch { afterSpeech() } }
                // A cough, the radio, the passenger: on with the sentence.
                else -> { reply = was; phase = VoicePhase.SPEAKING; listenAfterSpeech = after; input.markSpeaking(true); output.speak(left.first, left.second); listenOver() }
            }
        }
    }

    /** Voice dictation for a message to [name]: Gem asks what to write, then sends what is said. */
    fun dictate(name: String) {
        visible = true; hideJob?.cancel(); heard = ""
        val r = brain.dictateTo(name); reply = r
        say(r, listenAfter = true)
    }

    /** Reads something out without being asked (an incoming message), unless Gem is busy or muted. */
    /** [soft]: nobody has to answer; silence is not asked about. */
    /** [choices]: what can be answered, also as buttons; the first is a yes, the last a no. False when Gem can't speak now. */
    fun announce(en: String, hi: String, listenAfter: Boolean = false, soft: Boolean = false, choices: List<Reply.Choice> = emptyList()): Boolean {
        if (!speakerOn || !free) return false
        visible = true; hideJob?.cancel(); heard = ""
        val r = Reply(en, hi, lang = speaks, choices = choices, intent = if (choices.isEmpty()) "" else OFFER); reply = r; if (soft) misses = 1
        say(r, listenAfter = listenAfter); return true
    }

    /** Records one sentence for getting to know a voice; null when nothing was heard. */
    suspend fun sample(): FloatArray? {
        input.stop(); output.stop(); phase = VoicePhase.LISTENING; quiet(true)
        val meter = m.viewModelScope.launch { while (true) { level = input.offline.level; delay(50) } }
        return try { withContext(Dispatchers.IO) { input.offline.take(900, 8000)?.pcm } } finally { meter.cancel(); level = 0f }
    }
    /** The same through one particular microphone setting: how much of [line] was heard, and how clearly. Null when nothing was. */
    suspend fun trial(mic: Mic, line: String): MicCheck.Trial? {
        input.stop(); output.stop(); phase = VoicePhase.LISTENING; quiet(true)
        val meter = m.viewModelScope.launch { while (true) { level = input.offline.level; delay(50) } }
        return try { withContext(Dispatchers.IO) { input.offline.take(900, 7000, mic)?.let { t ->
            val said = com.gemai.gemvoice.nlu.AsrRepair.heard(input.offline.words(t.pcm))
            MicCheck.Trial(mic, com.gemai.gemvoice.nlu.Sound.alike(line, said), t.clean?.let { com.gemai.gemvoice.VoiceGate.voiceAboveNoise(t.pcm, it) } ?: 0.0, said) } } } finally { meter.cancel(); level = 0f }
    }
    /** The microphone setting in use. */
    var mic: Mic get() = input.offline.mic; set(v) { input.offline.mic = v }
    /** That was the last one: Gem listens for its name again. */
    fun sampled() { phase = VoicePhase.IDLE; quiet(false); scheduleWake(800) }

    /** Mic switch: off stops any listening and the "Hey Gem" loop until it is turned back on. */
    fun toggleMic() {
        micOn = !micOn; lastError = null; hideJob?.cancel(); visible = true
        if (!micOn) { input.stop(); if (phase == VoicePhase.LISTENING || phase == VoicePhase.WAKE) phase = VoicePhase.IDLE }
        else scheduleWake(300)
        if (phase == VoicePhase.IDLE) scheduleHide(3500)
    }

    /** Speaker switch: off silences Gem at once; replies still show on screen. */
    fun toggleSpeaker() {
        speakerOn = !speakerOn; hideJob?.cancel(); visible = true
        if (!speakerOn && phase == VoicePhase.SPEAKING) { output.stop(); mutedJob = m.viewModelScope.launch { delay(1500); afterSpeech() } }
        if (phase == VoicePhase.IDLE) scheduleHide(3500)
    }

    /** Text for the voice: no table pipes, units read naturally. */
    private fun spoken(t: String, l: Lang) = com.gemai.gemvoice.Aloud.aloud(t, l)

    private suspend fun afterSpeech() {
        input.markSpeaking(false)
        if (listenAfterSpeech) { listenAfterSpeech = false; awaiting = true; delay(250); listen(greet = true); return }
        awaiting = false
        phase = VoicePhase.IDLE
        quiet(false)
        val s = reply?.screen.orEmpty()
        m.shell?.settle(if (s.startsWith("manual:")) 8000 else if (s == "notes" || s.startsWith("messages")) 5000 else 2600)
        scheduleReturn(if (s.startsWith("manual:")) 8000 else if (s == "notes" || s.startsWith("messages")) 3500 else 1500)
        scheduleHide(4500)
        scheduleWake(800)
    }

    private fun scheduleHide(ms: Long) {
        hideJob?.cancel()
        hideJob = m.viewModelScope.launch { delay(ms); if (phase == VoicePhase.IDLE || phase == VoicePhase.WAKE) visible = false }
    }

    private fun scheduleWake(ms: Long) {
        if (!handsFree || !micOn || !micAllowed()) return
        m.viewModelScope.launch {
            delay(ms)
            if (handsFree && micOn && (phase == VoicePhase.IDLE || phase == VoicePhase.WAKE)) { phase = VoicePhase.WAKE; input.listenForWake() }
        }
    }

    /** Which recogniser hears commands (Presenter › Speech); remembered across restarts. */
    var earMode by mutableStateOf(runCatching { EarMode.valueOf(ctx.getSharedPreferences("gem_voice", 0).getString("ear", "AUTO")!!) }.getOrDefault(EarMode.AUTO)); private set
    fun setEar(e: EarMode) { earMode = e; input.earMode = e; ctx.getSharedPreferences("gem_voice", 0).edit().putString("ear", e.name).apply() }
    val earStatus: String get() = when {
        !input.offline.bundled -> "Offline ear not in this build."
        input.offline.failed != null -> "Offline ear failed to load."
        !input.offline.ready -> "Offline ear loading…"
        earMode == EarMode.AUTO -> "Google online, offline ear without a connection. Last: ${input.lastEar}."
        earMode == EarMode.OFFLINE -> input.lastHeard?.let { "Last: ${it.ear}. End of speech ${it.waitMs} ms, recognising ${it.readMs} ms." } ?: "Offline ear (TinyASR, IndicConformer)."
        else -> "Google only."
    }

    fun switchHandsFree(on: Boolean) { handsFree = on; if (on) scheduleWake(200) else if (phase == VoicePhase.WAKE) { input.stop(); phase = VoicePhase.IDLE } }

    // ------------------------------------------------------------------ screens (voice rule: show, act, return)
    private data class Snapshot(val climate: Boolean, val seat: Boolean, val seatView: String, val settings: Boolean, val page: Int,
                                val music: Boolean, val app: String?, val manualQuery: String, val nav: NavigationMode)

    private fun snap() = Snapshot(m.climateOpen, m.seatOpen, m.seatView, m.settingsOpen, m.settingsPage, m.musicOpen, m.builtInApp, m.manualQuery, m.navMode)

    private fun show(r: Reply) {
        if (m.shell?.show(r) == true) return
        val target = r.screen ?: return
        returnJob?.cancel()
        // The app opened, the call screen and the SOS countdown are where the driver wants to be: no return.
        if (target == "stay" || target == "call" || target == "sos") { snapshot = null; shown = null; return }
        if (snapshot == null) snapshot = snap()
        fun page(name: String) { m.goHome(); m.settingsOpen = true; m.settingsPage = pageNames.indexOf(name).coerceAtLeast(0) }
        when {
            target == "climate" -> { m.goHome(); m.climateOpen = true }
            target == "cabin" -> { m.goHome(); m.seatView = "cabin"; m.seatOpen = true }
            target == "seats" -> { m.goHome(); m.seatView = "seats"; m.seatOpen = true }
            target == "lights" -> page("Lights")
            target.startsWith("page:") -> page(target.removePrefix("page:"))
            target == "energy" -> page("Energy")
            target == "settings" -> page("Controls")
            target == "music" -> { m.goHome(); m.musicOpen = true }
            target == "notes" -> { m.goHome(); m.builtInApp = "notes" }
            target == "messages" || target.startsWith("messages:") -> { m.goHome(); m.builtInApp = "messages" }
            target == "map" || target == "car" -> m.goHome()
            target.startsWith("manual:") -> { m.goHome(); m.manualQuery = target.removePrefix("manual:"); m.manualTopic = 0; m.builtInApp = "manual" }
        }
        shown = snap()
    }

    private fun scheduleReturn(ms: Long) {
        val back = snapshot ?: return
        returnJob?.cancel()
        returnJob = m.viewModelScope.launch {
            delay(ms)
            // Only go back if the driver hasn't moved on to another screen meanwhile.
            if (snap() == shown && phase != VoicePhase.LISTENING) {
                m.goHome()
                m.climateOpen = back.climate; m.seatOpen = back.seat; m.seatView = back.seatView
                m.settingsOpen = back.settings; m.settingsPage = back.page; m.musicOpen = back.music
                m.builtInApp = back.app; m.manualQuery = back.manualQuery
            }
            snapshot = null; shown = null
        }
    }

    private companion object {
        /** The intent of an answer that is really a question of Gem's own. */
        const val OFFER = "offer"
        val CAR_WORDS = listOf("Gem", "AC", "defrost", "demist", "sunroof", "boot", "dikki", "frunk", "hazard lights", "fog lights", "headlights", "high beam", "wipers", "seat heating", "seat ventilation", "recirculation",
            "ambient light", "tyre pressure", "charge port", "child lock", "driver window", "passenger window", "rear left window", "rear right window", "steering heat", "volume", "navigation",
            "एसी", "खिड़की", "सनरूफ", "डिक्की", "वाइपर", "हेडलाइट", "डीफ़्रॉस्ट", "तापमान", "सीट हीट", "दरवाज़ा")
    }

    fun destroy() { runCatching { input.destroy(); output.shutdown() } }
}
