package com.gemai.demoui.voice

import android.content.Context
import android.os.Build
import android.media.AudioManager
import android.media.AudioFocusRequest
import android.media.AudioDeviceInfo
import android.media.AudioAttributes
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.gemai.gemvoice.Endpoint
import com.gemai.gemvoice.nlu.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class MicState { IDLE, WAKE_LISTENING, LISTENING, PROCESSING, SPEAKING, UNAVAILABLE, NO_PERMISSION }

/** Which recogniser hears a command. AUTO: Google while online, the offline ear without a connection. */
enum class EarMode { AUTO, GOOGLE, OFFLINE }

/**
 * Speech capture through the platform recogniser (Google speech services or the OEM's), in Hindi (hi-IN) or
 * Indian English (en-IN). [level] is the real microphone RMS reported by the recogniser, used for the waveform.
 * A pluggable offline engine (sherpa-onnx / whisper.cpp) can replace this class behind the same callbacks.
 */
class SpeechInput(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
    private val _state = MutableStateFlow(MicState.IDLE)
    val state: StateFlow<MicState> = _state.asStateFlow()
    private val _partial = MutableStateFlow("")
    val partial: StateFlow<String> = _partial.asStateFlow()
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    var onFinal: (String) -> Unit = {}
    /** Set by the controller: does the command engine already understand this partial transcript confidently? */
    var understood: (String) -> Boolean = { false }
    /** Set by the controller: which of several transcripts of the same speech makes sense to Gem, and how much. */
    var pick: (List<String>) -> Int = { 0 }
    var sense: (String) -> Double = { 0.0 }
    var tooShortToBeSure: (String) -> Boolean = { false }
    /** Names and car words the recogniser should expect (Android 13+). */
    var expected: () -> List<String> = { emptyList() }
    /** The last command as every recogniser guessed it, and which guess was used (for the voice log). */
    var lastAlternatives: List<String> = emptyList(); private set
    private val judge = object : OfflineEar.Judge {
        override fun understood(text: String) = this@SpeechInput.understood(text)
        override fun sense(text: String) = this@SpeechInput.sense(text)
        override fun pick(heard: List<String>) = this@SpeechInput.pick(heard)
        override fun tooShortToBeSure(text: String) = this@SpeechInput.tooShortToBeSure(text)
    }
    /** True when the last final transcript was committed early by [Endpoint] (for the turn timing log). */
    var lastWasEarly = false; private set
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var partialChangedAt = 0L
    private var committed = false
    private val endpointCheck = Runnable { checkEndpoint() }

    /** Ends listening as soon as the words say the command is complete, instead of waiting out 1.2 s of silence. */
    private fun checkEndpoint() {
        if (wakeMode || committed || _state.value != MicState.LISTENING) return
        val text = _partial.value
        val stable = android.os.SystemClock.elapsedRealtime() - partialChangedAt
        if (Endpoint.evaluate(text, stable, understood) == Endpoint.Decision.COMMIT) {
            committed = true; lastWasEarly = true
            runCatching { recognizer?.cancel() }
            _level.value = 0f
            _state.value = MicState.PROCESSING
            onFinal(text)
        } else if (stable < Endpoint.STABLE_MS) main.postDelayed(endpointCheck, Endpoint.STABLE_MS - stable + 20)
    }
    var onWake: (String) -> Unit = {}
    /** The sound of what this unit heard itself, with its words, on the listening thread. */
    var onVoice: (String, FloatArray) -> Unit = { _, _ -> }
    var preferHere: () -> Boolean = { false }
    var onError: (String) -> Unit = {}
    private var wakeMode = false
    var languageTag = "en-IN"
    /** AUTO mode: also allow Hindi through Android's official language-switch extras (Android 13+). */
    var allowLanguageSwitch = true
    val available get() = SpeechRecognizer.isRecognitionAvailable(context)

    // ---------------------------------------------------------------- offline ear
    val offline = OfflineEar(context).also { ear -> ear.load { ok -> main.post { if (!ok && !available) _state.value = MicState.UNAVAILABLE } } }
    var earMode = EarMode.AUTO
    /** Wait for "Hey Gem" with the offline ear even when Google hears the commands (no beeps, nothing sent anywhere). */
    var wakeOffline = false
    /** Which recogniser heard the last command, and its timings (for the voice log and settings). */
    var lastHeard: OfflineEar.Heard? = null; private set
    var lastEar = "Google"; private set
    private var networkFailedAt = 0L
    private fun online(): Boolean = runCatching {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }.getOrDefault(true)
    /** The offline ear hears this command: chosen in settings, or no connection (or a network failure in the last 2 min). */
    fun offlineNow(): Boolean = offline.ready && preferHere() || offline.ready && when (earMode) {
        EarMode.OFFLINE -> true
        EarMode.GOOGLE -> false
        EarMode.AUTO -> !available || !online() || android.os.SystemClock.elapsedRealtime() - networkFailedAt < 120_000
    }
    private val levelPoll = object : Runnable {
        override fun run() { if (_state.value == MicState.LISTENING) { _level.value = offline.level; main.postDelayed(this, 50) } }
    }

    /** "Hey Gem" without a connection (and without Google's beeps). */
    private fun waitOffline() {
        wakeMode = true
        runCatching { recognizer?.cancel() }
        _state.value = MicState.WAKE_LISTENING
        if (waitingOffline) return
        waitingOffline = true
        Thread({
            val rest = runCatching { offline.waitForName(judge) }.onFailure { android.util.Log.w(OfflineEar.TAG, "waiting for the name failed", it) }.getOrNull()
            rest?.pcm?.let { p -> runCatching { onVoice(rest.text, p) } }
            main.post {
                waitingOffline = false
                if (_state.value != MicState.WAKE_LISTENING) return@post
                if (rest != null) { lastEar = rest.ear; lastHeard = rest; lastAlternatives = rest.alternatives; fromOffline = true; _state.value = MicState.PROCESSING; onWake(rest.text) }
                // The microphone was busy or gone (another app, a call): try again shortly rather than going deaf.
                else main.postDelayed({ if (_state.value == MicState.WAKE_LISTENING) listenForWake() }, 2000)
            }
        }, "gem-ear-wake").start()
    }
    private var waitingOffline = false
    /** Whether the last words came from the offline ear, whose transcripts are rougher. */
    var fromOffline = false; private set

    private fun listenOffline() {
        wakeMode = false; committed = false; lastWasEarly = false
        main.removeCallbacks(endpointCheck)
        runCatching { recognizer?.cancel() }    // one owner of the microphone at a time
        _partial.value = ""
        _state.value = MicState.LISTENING
        main.post(levelPoll)
        Thread({
            val h = runCatching { offline.hear(judge) }.onFailure { android.util.Log.w(OfflineEar.TAG, "listening failed", it) }.getOrNull()
            h?.pcm?.let { p -> if (h.text.isNotBlank()) runCatching { onVoice(h.text, p) } }
            main.post {
                main.removeCallbacks(levelPoll); _level.value = 0f
                if (_state.value != MicState.LISTENING) return@post     // stopped meanwhile
                lastHeard = h; fromOffline = h != null; lastEar = h?.ear ?: "offline"; lastAlternatives = h?.alternatives.orEmpty()
                if (h == null || h.text.isBlank()) { _state.value = MicState.IDLE; onError("nomatch"); return@post }
                _state.value = MicState.PROCESSING
                _partial.value = h.text
                onFinal(h.text)
            }
        }, "gem-ear").start()
    }

    private fun ensure(): SpeechRecognizer? {
        if (!available) { _state.value = MicState.UNAVAILABLE; return null }
        return recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { r ->
            r.setRecognitionListener(listener); recognizer = r
        }
    }

    private fun intent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        if (android.os.Build.VERSION.SDK_INT >= 33 && !wakeMode) {
            putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(expected()))
            putExtra(RecognizerIntent.EXTRA_ENABLE_BIASING_DEVICE_CONTEXT, true)
        }
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        if (allowLanguageSwitch && android.os.Build.VERSION.SDK_INT >= 34) {
            // Official API (replaces an unofficial extra Google ignored): detect / switch between Indian English and Hindi
            val langs = arrayListOf("en-IN", "hi-IN")
            putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
            putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, langs)
            putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
            putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, langs)
        }
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
    }

    /** Push-to-talk: one command. */
    fun listen() {
        if (offlineNow()) { listenOffline(); return }
        lastEar = "Google"; lastHeard = null; fromOffline = false; lastAlternatives = emptyList()
        // No recogniser on this unit: the offline ear is all there is, and right after the start it may still be loading.
        val r = ensure() ?: run { if (earComing) { _state.value = MicState.LISTENING; whenEarReady(MicState.LISTENING) { listenOffline() } } else { _state.value = MicState.IDLE; onError("unavailable") }; return }
        wakeMode = false
        committed = false; lastWasEarly = false
        main.removeCallbacks(endpointCheck)
        runCatching { r.cancel() }
        _partial.value = ""
        _state.value = MicState.LISTENING
        runCatching { r.startListening(intent()) }.onFailure { _state.value = MicState.IDLE; onError("Microphone busy") }
    }

    /** The offline ear is part of this build and still on its way. */
    private val earComing get() = offline.bundled && !offline.ready && offline.failed == null
    /** Runs [then] once the ear is there, as long as nothing else happened meanwhile. */
    private fun whenEarReady(during: MicState, then: () -> Unit) {
        main.postDelayed({ if (_state.value == during) when { offline.ready -> then(); earComing -> whenEarReady(during, then); else -> { _state.value = MicState.IDLE; onError("unavailable") } } }, 400)
    }

    /** Hands-free: listen for "Hey Gem …" in a loop. Restarted after each session by the controller. */
    fun listenForWake() {
        if (offlineNow() || wakeOffline && offline.ready) { waitOffline(); return }
        if (earComing && (wakeOffline || !available)) { wakeMode = true; _state.value = MicState.WAKE_LISTENING; whenEarReady(MicState.WAKE_LISTENING) { waitOffline() }; return }
        val r = ensure() ?: return
        wakeMode = true; fromOffline = false
        _partial.value = ""
        _state.value = MicState.WAKE_LISTENING
        runCatching { r.startListening(intent()) }
    }

    /** What the head unit's recogniser says about Hindi / English (idea from the leerikss voice-commands reference). */
    data class LangSupport(val supported: Set<String>, val onDevice: Set<String>)
    private val _languages = MutableStateFlow<LangSupport?>(null)
    val languages: StateFlow<LangSupport?> = _languages.asStateFlow()

    /** Asks the recogniser which languages it supports (Android 13+: also which are installed for offline use). */
    fun checkLanguages() {
        if (!available) return
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val r = ensure() ?: return
            runCatching {
                r.checkRecognitionSupport(intent(), context.mainExecutor, object : android.speech.RecognitionSupportCallback {
                    override fun onSupportResult(s: android.speech.RecognitionSupport) {
                        _languages.value = LangSupport((s.supportedOnDeviceLanguages + s.installedOnDeviceLanguages + s.onlineLanguages).toSet(),
                            (s.installedOnDeviceLanguages).toSet())
                    }
                    override fun onError(error: Int) { legacyLanguageCheck() }
                })
            }.onFailure { legacyLanguageCheck() }
        } else legacyLanguageCheck()
    }

    private fun legacyLanguageCheck() {
        val details = RecognizerIntent.getVoiceDetailsIntent(context) ?: return
        context.sendOrderedBroadcast(details, null, object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                val langs = getResultExtras(true).getStringArrayList(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES) ?: return
                _languages.value = LangSupport(langs.toSet(), emptySet())
            }
        }, null, android.app.Activity.RESULT_OK, null, null)
    }

    fun stop() {
        main.removeCallbacks(endpointCheck)
        offline.stop()
        runCatching { recognizer?.cancel() }
        if (_state.value != MicState.UNAVAILABLE) _state.value = MicState.IDLE
        _level.value = 0f
    }

    /** While Gem speaks: [spoke] as soon as the driver talks over it, [heard] with what they said (null: nothing one could understand). */
    fun watchFor(guard: EchoGuard, spoke: () -> Unit, heard: (OfflineEar.Heard?) -> Unit) {
        if (!offline.ready || _state.value != MicState.SPEAKING) return
        Thread({
            var talked = false
            val h = runCatching { offline.interruption(guard, judge) { talked = true; main.post { if (_state.value == MicState.SPEAKING) spoke() } } }.onFailure { android.util.Log.w(OfflineEar.TAG, "listening over Gem failed", it) }.getOrNull()
            if (!talked) return@Thread
            h?.pcm?.let { p -> if (h.text.isNotBlank()) runCatching { onVoice(h.text, p) } }
            main.post { if (h != null) { lastHeard = h; fromOffline = true; lastEar = h.ear; lastAlternatives = h.alternatives }; heard(h) }
        }, "gem-ear-over").start()
    }

    fun markSpeaking(on: Boolean) { if (on) { stop(); _state.value = MicState.SPEAKING } else if (_state.value == MicState.SPEAKING) { offline.stop(); _state.value = MicState.IDLE } }
    fun markProcessing() { _state.value = MicState.PROCESSING }
    fun markNoPermission() { _state.value = MicState.NO_PERMISSION }

    fun destroy() { runCatching { recognizer?.destroy() }; recognizer = null; offline.release() }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) { _level.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { if (!wakeMode) _state.value = MicState.PROCESSING; _level.value = 0f }
        override fun onError(error: Int) {
            _level.value = 0f
            val wasWake = wakeMode
            if (_state.value != MicState.SPEAKING) _state.value = MicState.IDLE
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { _state.value = MicState.NO_PERMISSION; return }
            if (!wasWake && error != SpeechRecognizer.ERROR_CLIENT) onError(
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "nomatch"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                        networkFailedAt = android.os.SystemClock.elapsedRealtime()
                        if (offline.ready && earMode == EarMode.AUTO) "network-offline" else "network"
                    }
                    else -> "error$error"
                })
            if (wasWake) onError("wake-restart")
        }
        override fun onResults(results: Bundle?) {
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            _level.value = 0f
            if (wakeMode) {
                val m = WAKE.find(text.lowercase())
                if (m != null) {
                    _state.value = MicState.PROCESSING
                    val rest = text.substring((m.range.last + 1).coerceAtMost(text.length)).trim(' ', ',', '.')
                    onWake(rest)
                } else onError("wake-restart")
                return
            }
            if (committed) return // already handed over by the early end-of-speech check
            main.removeCallbacks(endpointCheck)
            _state.value = MicState.PROCESSING
            // Google's first guess is not always the one that makes sense: "call Aarav" can come second to "call a love".
            val all = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }.distinct()
            lastAlternatives = all; lastHeard = null; fromOffline = false; lastEar = "Google"
            val best = if (all.size > 1) all[runCatching { pick(all) }.getOrDefault(0)] else text
            _partial.value = best
            onFinal(best)
        }
        override fun onPartialResults(partialResults: Bundle?) {
            partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let {
                if (!wakeMode) {
                    if (it != _partial.value) {
                        _partial.value = it
                        partialChangedAt = android.os.SystemClock.elapsedRealtime()
                        main.removeCallbacks(endpointCheck)
                        main.postDelayed(endpointCheck, Endpoint.STABLE_MS + 20)
                    }
                }
                else if (WAKE.containsMatchIn(it.lowercase())) { _partial.value = it; _state.value = MicState.LISTENING }
            }
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    companion object {
        /** Wake phrase as recognisers tend to transcribe it in either script. */
        val WAKE = Regex("(?:(?:hey|hi|ok|okay|a|he|हे|हाय|ओके)\\s+)?(?:gem|jem|gemm|जेम|जैम)\\b|(?:hey|hi|ok|okay|हे|हाय|ओके)\\s+(?:gym|jim|jam|जिम)\\b")
    }
}

/**
 * Audio etiquette for Gem's voice (from the ha-car-spoken-alerts reference): ask for *transient, may duck* focus so the
 * radio or music is lowered and comes back by itself, like a navigation prompt, instead of being replaced; and when the
 * sound goes out over Bluetooth, lead with a short silence because the first ~0.5 s is lost while the link wakes up.
 */
class AssistantAudio(context: Context) {
    private val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val attributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener { }
        .build()
    var holding = false; private set

    /** Call before speaking, and while listening: music under the driver's voice is noise to the recogniser. */
    fun begin() { if (!holding) holding = am.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED }

    /** Call when the reply has finished (or was stopped): the ducked audio returns to full volume. */
    fun end() { if (holding) { am.abandonAudioFocusRequest(request); holding = false } }

    /** True when a Bluetooth output (phone-to-car, headset) is connected: speech then needs a lead-in. */
    fun bluetoothOut(): Boolean = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in BT_OUTPUTS }

    companion object {
        const val LEAD_IN_MS = 700L
        private val BT_OUTPUTS = buildSet {
            add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP); add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
            if (Build.VERSION.SDK_INT >= 31) { add(AudioDeviceInfo.TYPE_BLE_HEADSET); add(AudioDeviceInfo.TYPE_BLE_SPEAKER) }
        }
    }
}

/** Platform text-to-speech (Google voices for en-IN and hi-IN work offline once installed). */
class SpeechOutput(context: Context) {
    private var ready = false
    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()
    var rate = 1.0f
    var onDone: () -> Unit = {}
    /** Called as each word starts playing, with its length in characters (drives the voice glow). */
    var onWord: (Int) -> Unit = {}
    var hindiAvailable = false; private set
    val audio = AssistantAudio(context)
    /** The utterance whose end means "Gem finished talking" (a Bluetooth lead-in is a separate, earlier utterance). */
    @Volatile private var current: String? = null
    /** A reply asked for before the speech engine finished starting (the first reply after launch). */
    private var waiting: Pair<String, Lang>? = null
    private var failed = false
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        failed = !ready
        if (ready) { hindiAvailable = probe(Locale("hi", "IN")); runCatching { tts.setAudioAttributes(audio.attributes) } }
        waiting?.let { (t, l) -> waiting = null; if (ready) speak(t, l) else onDone() }
    }

    private fun probe(l: Locale) = runCatching { tts.isLanguageAvailable(l) >= TextToSpeech.LANG_AVAILABLE }.getOrDefault(false)

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { _speaking.value = true; if (utteranceId == current) { from = android.os.SystemClock.elapsedRealtime(); guard?.begin() } }
            override fun onBeginSynthesis(utteranceId: String?, sampleRateInHz: Int, audioFormat: Int, channelCount: Int) { rateHz = if (audioFormat == android.media.AudioFormat.ENCODING_PCM_16BIT) sampleRateInHz else 0; channels = channelCount.coerceAtLeast(1) }
            override fun onAudioAvailable(utteranceId: String?, audio: ByteArray?) {
                val g = guard ?: return; if (audio == null || rateHz == 0 || utteranceId != current) return
                val s = java.nio.ByteBuffer.wrap(audio).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer(); val a = ShortArray(s.remaining()); s.get(a); made += a.size / channels; g.own(a, a.size, rateHz, channels)
            }
            override fun onDone(utteranceId: String?) { if (utteranceId == current) finished() }
            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) { if (utteranceId == current) { letter = start; onWord(end - start) } }
            @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) { if (utteranceId == current) finished() }
        })
    }

    /** Learns what Gem sounds like from the speech engine's own sound; null when nobody may interrupt. */
    var guard: EchoGuard? = null
    @Volatile private var rateHz = 0; @Volatile private var channels = 1; @Volatile private var made = 0L; @Volatile private var from = 0L; @Volatile private var letter = 0
    val gaveSound get() = made > 0
    private var saying = ""; private var tongue = Lang.EN
    /** Falls silent; gives back what is still unsaid, from the sentence it was in. */
    fun pause(): Pair<String, Lang> {
        // Where Gem has come to: told word by word by some speech engines, else guessed from the time.
        val at = if (letter > 0) letter else if (made > 0 && rateHz > 0) (saying.length * ((android.os.SystemClock.elapsedRealtime() - from) / 1000f * rateHz / made).coerceIn(0f, 1f)).toInt() else 0
        val r = EchoGuard.rest(saying, at) to tongue; current = null; runCatching { tts.stop() }; _speaking.value = false; return r
    }
    private fun finished() { current = null; _speaking.value = false; audio.end(); onDone() }

    fun speak(text: String, lang: Lang) {
        if (text.isBlank() || failed) { onDone(); return }
        if (!ready) { waiting = text to lang; return }
        tts.language = if (lang == Lang.HI && hindiAvailable) Locale("hi", "IN") else Locale("en", "IN")
        tts.setSpeechRate(rate)
        audio.begin()
        val id = "gem-" + System.nanoTime()
        current = id; saying = text; tongue = lang; letter = 0; made = 0; guard?.reset()
        if (audio.bluetoothOut()) {
            tts.playSilentUtterance(AssistantAudio.LEAD_IN_MS, TextToSpeech.QUEUE_FLUSH, "$id-lead")
            tts.speak(text, TextToSpeech.QUEUE_ADD, null, id)
        } else tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    fun stop() { waiting = null; runCatching { tts.stop() }; current = null; _speaking.value = false; audio.end() }
    fun shutdown() = runCatching { tts.shutdown(); audio.end() }
}
