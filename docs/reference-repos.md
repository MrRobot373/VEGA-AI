# Reference repos: what's in them and what VEGA can use

Cloned on 28 Nov into `/home/user/vega-refs/` (outside this repo, not committed) and read file by file. Nothing from them is in VEGA yet. Each item below says what to take, where it would go in VEGA, and what to check first.

| Repo | Licence | What it really is | Verdict |
|---|---|---|---|
| [Ricesuu/COS40005-Voice-Enabled-AI-In-Car-Assistant](https://github.com/Ricesuu/COS40005-Voice-Enabled-AI-In-Car-Assistant) | MIT | Flutter UI + Kotlin voice stack for an Android head unit, fully offline-capable | **Most useful.** Blueprint for VEGA's offline voice pipeline |
| [kangrio/Assistant](https://github.com/kangrio/Assistant) | MIT | Android helper for BYD DiLink head units: always-on wake word, steering-wheel button, default-assistant setup | **Useful.** Wake word and head-unit integration |
| [Kolia56/ha-car-spoken-alerts](https://github.com/Kolia56/ha-car-spoken-alerts) | MIT | Home Assistant + Automate recipe, no app code | **Two small facts**, both worth adopting |
| [nguyenhuugiatri/ai-car-voice-assistant](https://github.com/nguyenhuugiatri/ai-car-voice-assistant) | MIT | Browser car simulator (React, WebLLM, Vietnamese) | **Ideas only:** end-of-speech detection and how to evaluate a small LLM |
| [Sunilstar-V/VoxAI-Your-AI-Car-Assistant](https://github.com/Sunilstar-V/VoxAI-Your-AI-Car-Assistant) | none | A business-pitch README plus a zip holding a 2024 desktop Python script (`speech_recognition`, gTTS, pywhatkit) | **Not usable.** See the warning below |

---

## 1. Ricesuu: the offline voice pipeline to copy

**Pipeline (`android/app/src/main/kotlin/...`):**
```
mic 16 kHz → wake word (sherpa-onnx KWS) → RMS VAD (stop after 1.5 s silence) → ASR (Qwen3-ASR, sherpa-onnx)
  → navigation regex → MiniLM intent classifier → { regex car commands | Qwen3-0.6B on device | Groq online }
  → Piper TTS (Android TTS fallback)
```

**Their own measurements** (`ApplicationTesting/reports`, device not stated, only 3 sessions):

| Stage | Median | Worst |
|---|---|---|
| Speech-to-text (one utterance) | 0.61 s | 1.12 s |
| AI reply | 0.43 s | 2.98 s |
| Piper synthesis | 1.48 s | 2.42 s |

Piper is the slowest stage. Their bundled voice is English (GB) only.

### Take these

1. **Wake word with no training: sherpa-onnx keyword spotting** (`audio/Wakeword.kt`, sherpa-onnx 1.13.1, Apache-2.0).
   - Keywords are written as phonemes in `keywords.txt`, and the model's token list has every phone "Hey Vega" needs. So VEGA adds lines like these and is done:
     ```
     HH EY1 V EY1 G AH0 @HEY_VEGA :2.5 #0.15
     HH EY0 V EY1 G AH0 @HEY_VEGA :2.5 #0.15
     EY1 V EY1 G AH0 @HEY_VEGA :2.0 #0.20
     ```
     Each line is one pronunciation. `:` sets the boost and `#` the threshold. They use 4–8 variants per phrase for accents, which VEGA should do for Indian English.
   - Model: about 5.5 MB (encoder int8 4.6 MB, decoder 0.76 MB, joiner 0.09 MB).
   - **Replaces** `SpeechInput`'s wake loop in `voice/Voice.kt`. That loop keeps Google's recogniser running and matches text against a regex, which is heavier, needs Google services, and beeps on some units.
   - **Check:** false wakes with music playing, and Hindi-accented "Hey Vega", recorded in a real cabin.
2. **Offline ASR through sherpa-onnx** (`audio/STTEngine.kt`).
   - One-shot decode of the buffered utterance through `OfflineRecognizer`.
   - VEGA should use the same engine with a model that is *measured* on Hindi, English and Hinglish. Qwen3-ASR's Hindi quality is unverified here, and its encoder and decoder weights are not in the repo (only the 44 MB front end). Candidates to benchmark on our own recordings: Whisper small/medium int8, an IndicConformer, Qwen3-ASR.
   - Keep Android's recogniser as the fallback where it exists.
3. **On-device LLM with native tool calling: LiteRT-LM** (`inference/offline/ProtonAIEngine.kt`, `OfflineVehicleToolSet.kt`).
   - `com.google.ai.edge.litertlm:litertlm-android:0.10.0`, `Qwen3-0.6B.litertlm` (about 600 MB), CPU backend.
   - Tools are plain Kotlin methods annotated `@Tool` / `@ToolParam`, and the engine calls them itself, so there is no text parsing.
   - For VEGA:
     - one `@Tool` that takes `(intent, zone, value)` and goes through `VehicleSimulator.dispatch()`, so the LLM can never bypass the safety interlocks
     - used **only** when the rules and retrieval NLU is not confident (small talk, free questions)
     - this matches the brief's Qwen ≤0.8B limit
   - **Check:** RAM and first-token time on the target head unit, and Hindi/Hinglish answer quality.
4. **Routing with logged reasons** (`inference/routing/MultiModelInferenceOrchestrator.kt`).
   - Every turn records the route it took and why it fell back, for example `embedded_unmatched_fallback_offline` or `online_wifi_unavailable`.
   - Every event in a turn shares one correlation ID (`telemetry/VoicePerfLog.kt`), and a Python dashboard turns the logs into the latency table above.
   - VEGA has the cheap tier already. Adding the same per-turn log (wake → ASR → NLU → action → TTS, with timings) would show where demo latency goes.
5. **RMS voice-activity detection** (threshold 0.015, 1.5 s silence). Simple and works, but Silero VAD (see kangrio) handles cabin noise better.

### Don't take
- **The UI** (Flutter). VEGA's Compose UI is further along.
- **Groq online tier.** It needs a cloud key, and the brief is on-device.
- **Their regex car commands.** English/Malay only, and VEGA's catalogue NLU covers more at 98.7%.

---

## 2. kangrio/Assistant: wake word and head-unit integration

**The README says Snowboy, but the code uses openWakeWord** (`service/OpenWakeWordDetector.kt` → `androidwakeword/`, a copy of Suxsem/AndroidWakeWord).

### Take these

1. **A second wake-word option: openWakeWord, gated by voice activity** (`androidwakeword/.../WakeWordDetector.kt`).
   - Uses ONNX Runtime, a mel-spectrogram model (1.1 MB), an embedding model (1.3 MB) and one tiny model per phrase (about 200 KB).
   - SpeexDSP noise suppression is applied, and Silero VAD (1.3 MB) runs the wake-word model only while someone is speaking, which saves CPU.
   - A custom "hey_vega.onnx" would be trained with openWakeWord's training notebook from synthetic speech.
   - **Licence check:** openWakeWord's code is Apache-2.0. Its official pre-trained phrase models are non-commercial, and the bundled community models (Alice, hey_billy, ok_jarvis…) have no stated licence. So train our own and use none of theirs.
   - Prefer this only if sherpa-onnx KWS (item 1.1) has too many false wakes.
2. **Steering-wheel voice button** (`service/ButtonTriggerService.kt`).
   - An `AccessibilityService` with `FLAG_REQUEST_FILTER_KEY_EVENTS` sees hardware key events system-wide. A "learn" mode records whichever key the user presses (the OEM's voice key code varies), and later presses start the assistant.
   - Directly applicable to VEGA on aftermarket and Android head units. Needs the user to enable the accessibility service once.
3. **Become the system assistant** (`util/Utils.kt`).
   - Writes `Settings.Secure` keys `assistant` and `voice_interaction_service`, which needs `WRITE_SECURE_SETTINGS`. Grant it once with:
     ```
     adb shell pm grant com.vega.ivi android.permission.WRITE_SECURE_SETTINGS
     ```
   - For VEGA this also requires a `VoiceInteractionService`, so the unit's own long-press or voice button opens VEGA.
4. **Always-on listening that survives**:
   - a foreground service with `foregroundServiceType="microphone"`
   - a `BootReceiver` that restarts it
   - a battery-optimisation exemption

   VEGA currently listens only while its activity is in front.

### Don't take
- The OTA updater from GitHub releases, the self-ADB shell server and `QUERY_ALL_PACKAGES` / `REQUEST_INSTALL_PACKAGES`. They aren't needed and add security risk.

---

## 3. Kolia56/ha-car-spoken-alerts: two audio facts

1. **Duck, don't stop, the music.** Speak with audio focus `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`. The car then lowers the radio or music, plays the voice, and restores it, the way navigation prompts do. Permanent focus replaces the source instead.
   - **VEGA has no audio-focus handling today** (checked `voice/Voice.kt` and `core/VegaController.kt`).
   - Add it in `SpeechOutput`: request transient-duck focus with usage `USAGE_ASSISTANT` before speaking, and abandon it when done.
2. **Lead-in silence for Bluetooth.** Over Bluetooth or Android Auto the first ~500 ms of audio is lost while the link opens, so they prefix 700 ms of silence. In VEGA, `TextToSpeech.playSilentUtterance(700, QUEUE_FLUSH, …)` goes before each reply, but only when the output route is Bluetooth.

---

## 4. nguyenhuugiatri/ai-car-voice-assistant: ideas, not code

1. **Decide end of speech from the words, not only from silence** (`src/voice/endpoint.ts`). Vietnamese commands end in particles ("đi", "nhé"), so the app commits as soon as one is heard instead of waiting 1.3 s.
   - Hindi and Hinglish have the same signal. A command that ends in an imperative is done and can be committed at once:
     - karo / kar do / kijiye
     - kholo / band karo / chalao / lagao / badhao / ghatao
     - please
   - A trailing filler or connector means the speaker isn't finished, so keep listening:
     - aur / matlab / woh / umm / ki
   - This saves most of the silence wait on every command. It fits in VEGA's `voice/nlu/Normalizer` vocabulary as a pure function, with unit tests.
2. **How to evaluate a small LLM before trusting it** (`src/eval/`).
   - Pass thresholds were fixed *before* measuring: correct tool ≥ 90%, correct arguments ≥ 80%.
   - Infrastructure failures (invalid JSON, no tool call) are scored separately from wrong answers.
   - Direction flips (warmer ↔ cooler) get their own count, and there are out-of-scope cases.
   - If VEGA adds Qwen, gate it the same way on the workbook catalogue, like `CatalogueEvalTest` does for the NLU.
3. **Domain rule:** setting a temperature turns the AC on, unless the same utterance turns it off. VEGA already does the first half (`hvac.temp.set` sets `power = true`).

---

## 5. Sunilstar-V/VoxAI: do not use

- No licence, so nothing in it may be copied.
- The zip is a pitch deck, a setup doc and one 1,300-line desktop script built on cloud services (Google speech, gTTS, Wolfram, pywhatkit). It has nothing for Android or an in-car unit.
- **Warning:** the script contains a plain-text email login (lines 168 and 1046 of `projects/assistant_gpt.py`). It is not reproduced here. Don't run the script.

---

## Status (29 Nov)

| # | Work | From | Status |
|---|---|---|---|
| 1 | Audio ducking + Bluetooth lead-in | Kolia56 | **Done.** `AssistantAudio`: transient-may-duck focus with assistant usage; 700 ms lead-in when a Bluetooth output is connected. |
| 2 | Hindi/Hinglish end-of-speech rule | nguyenhuugiatri | **Done.** `Endpoint`: commits after 0.4 s when the words say the command is complete, instead of waiting out 1.2 s of silence. |
| 3 | Per-turn timing log | Ricesuu | **Done.** `VoiceTrace`: mic/wake → heard → understood → (model) → replied → spoken. Logged in debug builds and shown in Settings. |
| 4 | sherpa-onnx KWS "Hey Vega" wake word | Ricesuu | **Tested, not adopted.** Pre-trained models caught 6–17% of synthetic "Hey Vega" clips. Next: real recordings with `tools/kws-eval`, then a custom-trained model. |
| 5 | Steering-wheel button | kangrio | **Done.** Learn any head-unit key; optional accessibility service for when other apps are open. Default-assistant registration not done (needs `WRITE_SECURE_SETTINGS`). |
| 6 | Offline ASR via sherpa-onnx | Ricesuu | **Not started.** Needs Hindi/Hinglish recordings to benchmark models first. |
| 7 | Qwen 0.6B via LiteRT-LM | Ricesuu + nguyenhuugiatri | **Done, for English chat only.** Measured with `tools/llm-eval`: its Hindi was unusable and its command picks unreliable (`docs/llm/README.md`). |
| 8 | Offline TTS (Piper) | Ricesuu | **Not started.** Hindi Piper voices exist (`hi_IN-rohan`, `hi_IN-priyamvada`, `hi_IN-pratham`), but their dataset licences must be checked (some are non-commercial). |

Before anything ships, add each new library and model to `docs/licence-inventory.md`, with its model-file licence checked separately from the code licence.


---

# Second batch (29 Nov): three more references

Cloned or downloaded into `/home/user/vega-refs/` and read.

| Repo | Licence | What it really is | Verdict |
|---|---|---|---|
| [leerikss/voice-commands](https://github.com/leerikss/voice-commands) | **none** (ideas only, no code copied) | Kotlin app for an aftermarket Android head unit (Ainavi H6): Android speech recogniser, then calls, WhatsApp/Telegram, Maps, Spotify | **Two useful ideas, both now in VEGA**, plus one real-world warning |
| [buggandhi/Orqanta-AI](https://huggingface.co/buggandhi/Orqanta-AI) (Hugging Face) | Apache-2.0 template, copyright line left blank | "121M automotive model, sub-50 ms, 100% valid JSON". The Python code is Cactus Compute's *Needle* tool with names changed (`prog="needle"`, downloads `needle3` weights from cactuscompute.com, its speech-to-text is Cactus's *Whistle*), with no credit to Cactus. Prebuilt binaries and a `.cact` model. Created Oct 2026, 0 downloads. | **Do not use** |
| [001kenji/Phone-Assistant](https://github.com/001kenji/Phone-Assistant) | none | README and 4 screenshots; the README says the source is proprietary | **Nothing to use** |

## leerikss/voice-commands: taken into VEGA

1. **WhatsApp and Telegram voice calls to a named contact.**
   - WhatsApp and Telegram add their own rows to Android's contacts (`vnd.com.whatsapp.voip.call`, `vnd.org.telegram.messenger.android.call`). Opening such a row starts a voice call in that app.
   - VEGA understood "Yash ko WhatsApp par call karo" but always used the phone dialer. Now:
     - the call card shows "WhatsApp call" and the call goes through WhatsApp or Telegram
     - if that contact has no WhatsApp/Telegram row on the head unit, VEGA says so instead of falling back silently
   - Code: `ContactBook.callRow`, `Providers.openContactRow`.
2. **Does the head unit's recogniser support Hindi?** Their app lists the recogniser's languages because the stock head-unit assistant lacked Finnish. VEGA depends on Hindi, so Settings → Troubleshooting now shows "Hindi recognition":
   - "Supported · works offline"
   - "Supported · may need internet"
   - "Not offered"

   It uses `checkRecognitionSupport` on Android 13+, and the recogniser's language-details broadcast on older versions.

## leerikss/voice-commands: warnings from their known-issues file

- **AC and fan noise.** On their head unit, turning on the fan or AC, or driving fast, triggered the built-in microphone noise filter, and speech recognition then failed. They found no way to control that filter from an app. **Test VEGA on the real unit with the AC on full**; if it fails the same way, the options are an external microphone or offline ASR tuned on cabin noise (item 6).
- **WhatsApp contacts are missing when WhatsApp runs as a "companion device".** Then the contact rows are not created, and WhatsApp calls by name cannot work. The fix on their unit: register WhatsApp on the head unit itself, then switch back to companion mode if wanted.

## Orqanta-AI: why not

- **Provenance:** the code is someone else's tool (Cactus Compute *Needle*) renamed without credit, and the licence's copyright line is the blank template. Using it carries licence and supply-chain risk; it also ships closed binaries.
- **Claims are unbacked:** the latency, "100% valid JSON" and RAM figures have no benchmark data behind them, and the repo's own dataset cards say no latency or reliability claim is made.
- **Little fit for VEGA:**
  - 8 car tools, English only
  - its 740 dataset rows are synthetic Q&A over telemetry records, not voice commands

  VEGA's command engine already covers 620 commands in English, Hindi and Hinglish.
- **If a tiny function-calling model is ever wanted:** evaluate the original (Cactus Compute) from its own source, with `tools/llm-eval`, on our Hindi/Hinglish phrases.
