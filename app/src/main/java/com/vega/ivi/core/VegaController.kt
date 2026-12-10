package com.vega.ivi.core

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import com.vega.ivi.apps.Providers
import com.vega.ivi.assistant.Assistant
import com.vega.ivi.assistant.AssistantEnv
import com.vega.ivi.assistant.Card
import com.vega.ivi.assistant.Reply
import com.vega.ivi.comms.Contact
import com.vega.ivi.comms.ContactBook
import com.vega.ivi.comms.NotificationHub
import com.vega.ivi.comms.VegaNotification
import com.vega.ivi.media.AudioPlayer
import com.vega.ivi.media.MusicDownloader
import com.vega.ivi.media.MusicLibrary
import com.vega.ivi.media.RadioDirectory
import com.vega.ivi.vehicle.Outcome
import com.vega.ivi.vehicle.SimEvent
import com.vega.ivi.vehicle.Status
import com.vega.ivi.vehicle.VehicleCommand
import com.vega.ivi.vehicle.VehicleProfile
import com.vega.ivi.vehicle.VehicleSimulator
import com.vega.ivi.voice.MicState
import com.vega.ivi.voice.SpeechInput
import com.vega.ivi.voice.VoiceKey
import com.vega.ivi.voice.SpeechOutput
import com.vega.ivi.voice.nlu.Lang
import com.vega.ivi.voice.nlu.Nlu
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.vega.ivi.BuildConfig
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

data class ChatLine(val fromUser: Boolean, val text: String, val status: Status = Status.DONE, val time: Long = System.currentTimeMillis())

/** Small one-shot UI requests from the assistant (open a screen, frame a component). */
data class UiRequest(val route: String? = null, val focus: String? = null, val id: Long = System.nanoTime())

@OptIn(ExperimentalCoroutinesApi::class)
/** Owns every long-lived component. One instance per process (see [VegaApp]). */
class VegaController(val context: Context) : AssistantEnv {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store = SettingsStore(context)
    val providers = Providers(context)
    val contactsBook = ContactBook(context)
    val library = MusicLibrary(context)
    val player = AudioPlayer(context, scope)
    val downloader = MusicDownloader(context, library, scope)
    val radio = RadioDirectory()
    val places = PlaceService(context)
    val calendarStore = CalendarStore(context)
    val sim = VehicleSimulator(scope, store.studio.value.active)
    /** The voice index (~3.7k phrases) is built off the main thread so start-up never blocks on it. */
    private val nluJob = scope.async(Dispatchers.Default) {
        val t0 = SystemClock.elapsedRealtime()
        Nlu.load(context.assets.open("nlu/catalogue.json").bufferedReader().use { it.readText() }, store.studio.value.active.steering)
            .also { android.util.Log.i("VegaAssistant", "NLU ready: ${it.entries.size} commands in ${SystemClock.elapsedRealtime() - t0} ms") }
    }
    private val _voiceReady = MutableStateFlow(false)
    private val assistantJob = scope.async(Dispatchers.Default) {
        Assistant(nluJob.await(), this@VegaController).also { _voiceReady.value = true; loadLocalModel(it) }
    }
    val voiceReady: StateFlow<Boolean> = _voiceReady.asStateFlow()

    private val _llmStatus = MutableStateFlow<LlmStatus>(LlmStatus.NotInstalled)
    /** On-device AI model (Qwen3 0.6B) state, for Settings → Troubleshooting. */
    val llmStatus: StateFlow<LlmStatus> = _llmStatus.asStateFlow()

    /** Loads the installed model (if any) in the background; voice commands work without it. */
    fun loadLocalModel(a: Assistant) {
        val file = LiteRtLlm.find(context) ?: run { _llmStatus.value = LlmStatus.NotInstalled; return }
        scope.launch(Dispatchers.IO) {
            _llmStatus.value = LlmStatus.Loading(file.nameWithoutExtension)
            val t0 = SystemClock.elapsedRealtime()
            runCatching { LiteRtLlm(file, context.cacheDir) }
                .onSuccess { a.llm = it; _llmStatus.value = LlmStatus.Ready(it.name, SystemClock.elapsedRealtime() - t0) }
                .onFailure { _llmStatus.value = LlmStatus.Failed(file.nameWithoutExtension, it.message ?: it.javaClass.simpleName) }
            android.util.Log.i("VegaAssistant", "local model: ${_llmStatus.value}")
        }
    }
    /** Blocks only if used before the index is ready (screens opened in the first moments after launch). */
    val nlu: Nlu get() = if (nluJob.isCompleted) nluJob.getCompleted() else runBlocking { nluJob.await() }
    private val assistant: Assistant get() = if (assistantJob.isCompleted) assistantJob.getCompleted() else runBlocking { assistantJob.await() }
    val speechIn = SpeechInput(context)
    val speechOut = SpeechOutput(context)

    private val _chat = MutableStateFlow<List<ChatLine>>(emptyList())
    val chat: StateFlow<List<ChatLine>> = _chat.asStateFlow()
    private val _sheetOpen = MutableStateFlow(false)
    val sheetOpen: StateFlow<Boolean> = _sheetOpen.asStateFlow()
    private val _card = MutableStateFlow<Card?>(null)
    val card: StateFlow<Card?> = _card.asStateFlow()
    private val _ui = MutableStateFlow<UiRequest?>(null)
    val ui: StateFlow<UiRequest?> = _ui.asStateFlow()
    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()
    /** Last navigation query to show in the map stage (in-app preview). */
    private val _navQuery = MutableStateFlow<String?>(null)
    val navQuery: StateFlow<String?> = _navQuery.asStateFlow()

    /** Per-turn timing (mic/wake → heard → understood → replied → spoken). */
    val trace = VoiceTrace(SystemClock::elapsedRealtime) { if (BuildConfig.DEBUG) android.util.Log.i("VegaTurn", it) }
    private var expectFollowUp = false
    private var lastLang = Lang.EN
    private var countdownJob: Job? = null
    var micPermission = false

    init {
        speechIn.onFinal = { text ->
            trace.mark("heard"); if (speechIn.lastWasEarly) trace.note("ended early by words")
            onUserText(text, viaVoice = true)
        }
        // early end of speech only for commands the engine fully understands with no free-text part (a name, a
        // message, a song or a place could still be growing)
        speechIn.understood = { t ->
            nluJob.isCompleted && nlu.parse(t).let { p -> !p.isUnknown && !p.confirm && !p.needsZone && p.slots.keys.none { it in FREE_TEXT_SLOTS } && !p.intent.startsWith("dialog.") }
        }
        speechIn.onWake = { rest ->
            trace.start("wake"); trace.mark("heard")
            _sheetOpen.value = true
            if (rest.isBlank()) scope.launch { respond(assistantJob.await().handle("hey vega")) } else onUserText(rest, viaVoice = true)
        }
        speechIn.onError = { code ->
            when (code) {
                "wake-restart" -> scheduleWake(400)
                "nomatch" -> { if (_sheetOpen.value) addLine(false, if (lastLang == Lang.HI) "सुन नहीं पाई, फिर से बोलिए।" else "I didn't hear anything.", Status.REJECTED); scheduleWake(800) }
                "network" -> { addLine(false, "Speech recognition needs a connection on this device. You can type instead.", Status.REJECTED); scheduleWake(1500) }
                else -> scheduleWake(1000)
            }
        }
        speechOut.onDone = {
            trace.mark("spoken"); trace.finish()
            scope.launch {
                speechIn.markSpeaking(false)
                if (expectFollowUp) { expectFollowUp = false; delay(250); listen() } else scheduleWake(600)
            }
        }
        scope.launch { sim.events.collect { e -> if (e is SimEvent.MotionDone) addLine(false, if (lastLang == Lang.HI) e.hi else e.en, Status.DONE) } }
        scope.launch { NotificationHub.incoming.collect { n -> if (n != null) announce(n) } }
        scope.launch { store.user.collect { u -> speechIn.languageTag = u.voiceLang.tag; speechIn.allowLanguageSwitch = u.voiceLang == VoiceLang.AUTO; speechOut.rate = u.speechRate } }
        scope.launch { library.scan() }
    }

    // ------------------------------------------------------------------ voice loop
    fun startWakeLoop() = scheduleWake(300)

    private fun scheduleWake(ms: Long) {
        if (!store.user.value.wakeWord || !micPermission) return
        scope.launch {
            delay(ms)
            val st = speechIn.state.value
            if (!speechOut.speaking.value && (st == MicState.IDLE || st == MicState.WAKE_LISTENING)) speechIn.listenForWake()
        }
    }

    fun listen() {
        if (!micPermission) { speechIn.markNoPermission(); _sheetOpen.value = true; return }
        speechOut.stop()
        _sheetOpen.value = true
        trace.start("mic")
        speechIn.listen()
    }

    fun stopVoice() { speechIn.stop(); speechOut.stop(); expectFollowUp = false }

    // ------------------------------------------------------------------ steering-wheel voice button
    private val _learningVoiceKey = MutableStateFlow(false)
    val learningVoiceKey: StateFlow<Boolean> = _learningVoiceKey.asStateFlow()
    @Volatile private var listenWhenVisible = false
    fun learnVoiceKey(on: Boolean) { _learningVoiceKey.value = on }
    fun resetVoiceKey() = store.updateUser { it.copy(voiceKeyCode = 0) }

    /** Called with every key event (from the activity, or the accessibility service when VEGA is not in front). */
    fun onVoiceKey(keyCode: Int, action: Int, repeat: Int, fromBackground: Boolean = false): VoiceKey.Action {
        val a = VoiceKey.decide(keyCode, action, repeat, store.user.value.voiceKeyCode, _learningVoiceKey.value)
        when (a) {
            VoiceKey.Action.LEARNED -> { store.updateUser { it.copy(voiceKeyCode = keyCode) }; _learningVoiceKey.value = false; toast("Voice button set: ${VoiceKey.name(keyCode)}") }
            VoiceKey.Action.TRIGGER -> if (fromBackground) listenWhenVisible = true else listen()
            else -> Unit
        }
        return a
    }

    /** MainActivity.onResume: start listening if the steering-wheel button brought VEGA forward. */
    fun takeListenWhenVisible(): Boolean = listenWhenVisible.also { listenWhenVisible = false }

    fun openSheet(open: Boolean) { _sheetOpen.value = open; if (!open) { stopVoice(); scheduleWake(500) } }

    fun onUserText(text: String, viaVoice: Boolean) {
        if (text.isBlank()) return
        _sheetOpen.value = true
        addLine(true, text)
        speechIn.markProcessing()
        if (!viaVoice) trace.start("typed")
        scope.launch {
            val a = assistantJob.await()
            var r = runCatching { a.handle(text) }.getOrElse { Reply("Something went wrong handling that.", "कुछ गड़बड़ हो गई।", Status.REJECTED) }
            trace.mark("understood"); trace.note(r.intent.ifBlank { "reply" })
            if (a.wantsModel(r)) {
                // nothing matched an English sentence: let the on-device model reply (chat / simple questions)
                val t0 = SystemClock.elapsedRealtime()
                r = withContext(Dispatchers.Default) { runCatching { a.askModel(text, r) }.getOrDefault(r) }
                if (BuildConfig.DEBUG) android.util.Log.i("VegaAssistant", "local model replied in ${SystemClock.elapsedRealtime() - t0} ms")
                trace.mark("model")
            }
            respond(r, speak = viaVoice || store.user.value.speakReplies)
        }
    }

    private fun respond(r: Reply, speak: Boolean = true) {
        lastLang = r.lang
        val text = r.text(r.lang)
        if (com.vega.ivi.BuildConfig.DEBUG) android.util.Log.i("VegaAssistant", "reply intent=${r.intent} status=${r.status} text=${text.replace('\n', ' ')}")
        if (text.isNotBlank()) addLine(false, text, r.status)
        r.card?.let { showCard(it) }
        if (r.intent == "ivi.send.confirmed") (r.card as? Card.MessagePreview)?.let { m -> scope.launch { delay(1800); sendMessage(m.contact, m.body, m.app) } }
        expectFollowUp = r.expectReply
        trace.mark("replied")
        if (r.intent == "assistant.stop_speaking") { speechOut.stop(); trace.finish(); return }
        if (speak && store.user.value.speakReplies && text.isNotBlank()) {
            speechIn.markSpeaking(true)
            speechOut.speak(text, r.lang)
        } else {
            trace.finish()
            speechIn.stop()
            if (expectFollowUp) scope.launch { delay(300); expectFollowUp = false; listen() } else scheduleWake(500)
        }
    }

    private fun addLine(user: Boolean, text: String, status: Status = Status.DONE) = _chat.update { (it + ChatLine(user, text, status)).takeLast(60) }
    fun clearChat() { _chat.value = emptyList(); assistant.cancelPending() }

    // ------------------------------------------------------------------ cards (call countdown, message preview)
    private fun showCard(c: Card) {
        _card.value = c
        countdownJob?.cancel()
        when (c) {
            is Card.CallCountdown -> countdownJob = scope.launch { delay(c.seconds * 1000L); if (_card.value == c) { placeCall(c.contact, c.via); _card.value = null } }
            is Card.MessagePreview -> Unit // waits for "yes" or a tap
            is Card.ContactChoice -> Unit
        }
    }

    fun hideCard() { countdownJob?.cancel(); _card.value = null }

    fun dismissCard() { countdownJob?.cancel(); _card.value = null; assistant.cancelPending() }

    fun placeCall(c: Contact, via: MessagingApp? = null) {
        if (c.demo) { toast("Demo contact: no real call is placed. Add real contacts to call."); return }
        when (via) {
            null, MessagingApp.SMS -> if (!providers.call(c.number, direct = true)) toast("No dialer is available on this device.")
            else -> {
                // WhatsApp / Telegram voice call through the contact row the app adds to Android contacts
                val row = contactsBook.callRow(c, via)
                if (row == null || !providers.openContactRow(row, via)) toast("${c.name} has no ${via.label} calling on this head unit. Open ${via.label} once with this account, or call by phone.")
            }
        }
    }

    fun sendMessage(c: Contact, body: String, app: MessagingApp) {
        _card.value = null
        assistant.cancelPending()
        val ok = when (app) {
            MessagingApp.WHATSAPP -> providers.whatsapp(if (c.demo) null else c.number, body)
            MessagingApp.TELEGRAM -> providers.telegram(body)
            MessagingApp.SMS -> if (c.demo) false else providers.sms(c.number, body)
        }
        if (!ok) toast("${app.label} isn't installed here. The message was not sent.")
        else if (c.demo) toast("Demo contact has no real number: choose the chat in ${app.label}.")
    }

    /** Called when the assistant confirmed a message ("yes"). */
    fun onCardConfirmed() { (_card.value as? Card.MessagePreview)?.let { sendMessage(it.contact, it.body, it.app) } }

    fun toast(msg: String) { _toast.value = msg; scope.launch { delay(3500); if (_toast.value == msg) _toast.value = null } }

    private fun announce(n: VegaNotification) {
        if (!store.user.value.announceMessages) return
        val privacy = store.user.value.privacyMode
        toast("${n.appLabel}: ${n.sender}" + if (privacy) "" else " - ${n.text}")
    }

    fun request(route: String? = null, focus: String? = null) { _ui.value = UiRequest(route, focus) }

    // ------------------------------------------------------------------ profile activation
    fun activateProfile(p: VehicleProfile) {
        if (!sim.state.value.parked) { toast("Park the vehicle before switching profiles."); return }
        assistant.cancelPending()
        store.updateStudio { it.copy(activeId = p.id) }
        sim.activate(p)
        scope.launch { nluJob.await().steering = p.steering }
        toast("Activated ${p.name} (${p.powertrain.label}).")
    }

    // ------------------------------------------------------------------ AssistantEnv
    override val settings get() = store.user.value
    override val profile get() = sim.profile
    override fun vehicle(cmd: VehicleCommand): Outcome = sim.dispatch(cmd)
    override fun capabilityCheck(catalogueKey: String?, zone: String?) = com.vega.ivi.vehicle.CarSetup.check(profile, catalogueKey, zone)
    override fun contacts(spoken: String) = contactsBook.match(spoken, settings.showDemoContacts)
    override fun unread() = NotificationHub.unread()
    override fun markRead(keys: Collection<String>) = NotificationHub.markRead(keys)
    override fun notificationAccess() = NotificationHub.isListenerEnabled(context)
    private fun pkgs(p: String) = when (p) {
        "youtube" -> Providers.Pkg.YOUTUBE; "spotify" -> Providers.Pkg.SPOTIFY; "ytmusic" -> Providers.Pkg.YT_MUSIC
        "maps" -> Providers.Pkg.MAPS; "whatsapp" -> Providers.Pkg.WHATSAPP; "telegram" -> Providers.Pkg.TELEGRAM
        "netflix" -> Providers.Pkg.NETFLIX; "browser" -> Providers.Pkg.BROWSER; else -> emptyList()
    }
    override fun providerInstalled(provider: String) = providers.firstInstalled(pkgs(provider)) != null
    override fun playProvider(provider: String, query: String, artist: Boolean): Boolean {
        if (player.player.isPlaying) player.pause()
        return providers.playFromSearch(pkgs(provider), query, artist)
    }
    override fun playLocal(query: String?): Int {
        val list = if (query.isNullOrBlank()) library.tracks.value else library.search(query)
        if (list.isNotEmpty()) player.playTracks(list)
        return list.size
    }
    override fun media(action: String, value: Int?): Boolean {
        val local = player.hasMedia
        when (action) {
            "play" -> if (local) player.resume() else mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            "pause" -> if (local && player.player.isPlaying) player.pause() else mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
            "next" -> if (local) player.next() else mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            "previous" -> if (local) player.previous() else mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            "volume_up" -> player.adjustVolume(true)
            "volume_down" -> player.adjustVolume(false)
            "mute" -> player.mute(true)
            "unmute" -> player.mute(false)
            "volume" -> player.setVolumePct(value ?: 50)
        }
        return true
    }
    /** Media keys reach whichever app holds the media session (Spotify, YouTube Music, ...). */
    private fun mediaKey(code: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val t = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
    }
    override fun navigate(query: String, kind: String): Boolean {
        val loc = places.lastLocation()
        if (settings.navApp == NavApp.GOOGLE_MAPS && providers.firstInstalled(Providers.Pkg.MAPS) != null) {
            val q = if (kind == "poi") "$query near me" else query
            return providers.navigate(q)
        }
        _navQuery.value = query
        request(route = "home")
        return loc != null || true
    }
    fun clearNav() { _navQuery.value = null }
    override fun openApp(app: String): Boolean = providers.launchFirst(pkgs(app))
    override fun openRoute(route: String) = request(route = route)
    override fun focus(target: String) = request(focus = target)
    override fun setTheme(dark: Boolean) = store.updateUser { it.copy(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) }
    override fun setPrivacy(on: Boolean) = store.updateUser { it.copy(privacyMode = on) }
    override fun now(): LocalDateTime = LocalDateTime.now()
    override fun calendar() = calendarStore.events.value
    override fun addEvent(title: String, at: LocalDateTime) = calendarStore.add(CalEvent(System.currentTimeMillis(), title, at.toString()))

    private companion object {
        /** Slots that hold the driver's own words; a partial transcript may still be growing there. */
        val FREE_TEXT_SLOTS = setOf("contact", "body", "place", "query")
    }
}
