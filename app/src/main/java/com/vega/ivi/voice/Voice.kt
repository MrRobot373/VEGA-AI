package com.vega.ivi.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.vega.ivi.voice.nlu.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class MicState { IDLE, WAKE_LISTENING, LISTENING, PROCESSING, SPEAKING, UNAVAILABLE, NO_PERMISSION }

/**
 * Speech capture through the platform recogniser (Google speech services or the OEM's), in Hindi (hi-IN) or
 * Indian English (en-IN). [level] is the real microphone RMS reported by the recogniser, used for the waveform.
 * A pluggable offline engine (sherpa-onnx / whisper.cpp) can replace this class behind the same callbacks.
 */
class SpeechInput(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
    private val _state = MutableStateFlow(if (SpeechRecognizer.isRecognitionAvailable(context)) MicState.IDLE else MicState.UNAVAILABLE)
    val state: StateFlow<MicState> = _state.asStateFlow()
    private val _partial = MutableStateFlow("")
    val partial: StateFlow<String> = _partial.asStateFlow()
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    var onFinal: (String) -> Unit = {}
    var onWake: (String) -> Unit = {}
    var onError: (String) -> Unit = {}
    private var wakeMode = false
    var languageTag = "hi-IN"
    val available get() = SpeechRecognizer.isRecognitionAvailable(context)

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
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("en-IN", "hi-IN"))
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
    }

    /** Push-to-talk: one command. */
    fun listen() {
        val r = ensure() ?: return
        wakeMode = false
        runCatching { r.cancel() }
        _partial.value = ""
        _state.value = MicState.LISTENING
        runCatching { r.startListening(intent()) }.onFailure { _state.value = MicState.IDLE; onError("Microphone busy") }
    }

    /** Hands-free: listen for "Hey Vega …" in a loop. Restarted after each session by the controller. */
    fun listenForWake() {
        val r = ensure() ?: return
        wakeMode = true
        _partial.value = ""
        _state.value = MicState.WAKE_LISTENING
        runCatching { r.startListening(intent()) }
    }

    fun stop() {
        runCatching { recognizer?.cancel() }
        if (_state.value != MicState.UNAVAILABLE) _state.value = MicState.IDLE
        _level.value = 0f
    }

    fun markSpeaking(on: Boolean) { if (on) { stop(); _state.value = MicState.SPEAKING } else if (_state.value == MicState.SPEAKING) _state.value = MicState.IDLE }
    fun markProcessing() { _state.value = MicState.PROCESSING }
    fun markNoPermission() { _state.value = MicState.NO_PERMISSION }

    fun destroy() { runCatching { recognizer?.destroy() }; recognizer = null }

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
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "network"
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
            _state.value = MicState.PROCESSING
            _partial.value = text
            onFinal(text)
        }
        override fun onPartialResults(partialResults: Bundle?) {
            partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let {
                if (!wakeMode) _partial.value = it
                else if (WAKE.containsMatchIn(it.lowercase())) { _partial.value = it; _state.value = MicState.LISTENING }
            }
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    companion object {
        /** Wake phrase as recognisers tend to transcribe it in either script. */
        val WAKE = Regex("(?:hey|hi|ok|he|हे|हाय|ओके)?\\s*(?:vega|vegas|wega|weega|veega|vaga|वेगा|वीगा|वेगास|विगा)\\b")
    }
}

/** Offline-capable platform TTS (engine voices must be installed on the head unit for hi-IN / en-IN). */
class SpeechOutput(context: Context) {
    private var ready = false
    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()
    var rate = 1.0f
    var onDone: () -> Unit = {}
    var hindiAvailable = false; private set
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        if (ready) hindiAvailable = probe(Locale("hi", "IN"))
    }

    private fun probe(l: Locale) = runCatching { tts.isLanguageAvailable(l) >= TextToSpeech.LANG_AVAILABLE }.getOrDefault(false)

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { _speaking.value = true }
            override fun onDone(utteranceId: String?) { _speaking.value = false; onDone() }
            @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) { _speaking.value = false; onDone() }
        })
    }

    fun speak(text: String, lang: Lang) {
        if (!ready || text.isBlank()) { onDone(); return }
        tts.language = if (lang == Lang.HI && hindiAvailable) Locale("hi", "IN") else Locale("en", "IN")
        tts.setSpeechRate(rate)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "vega-" + System.nanoTime())
    }

    fun stop() { runCatching { tts.stop() }; _speaking.value = false }
    fun shutdown() = runCatching { tts.shutdown() }
}
