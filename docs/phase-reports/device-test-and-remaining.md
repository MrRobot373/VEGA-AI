# Device test (28 Nov) and what remains

## How it was tested

- **Device:** Android 14 emulator (`vega_tab`, 1920×720 at 160 dpi, Google APIs x86_64).
  - This container has no KVM, so the emulator ran under pure software CPU emulation (TCG) with a software GPU.
  - The emulated CPU lacks SSSE3/SSE4, so ART could not use the image's precompiled code (its log: "Mismatch between dex2oat instruction set features"). Android's own framework therefore ran in the interpreter.
  - Net effect: the NLU index that builds in 40 ms on a desktop JVM took 24 minutes here, and Android's own System UI, Bluetooth and network stack repeatedly stopped responding. **Treat every timing from this emulator as meaningless; only behaviour counts.**
  - The Android Automotive (API 33) image was tried first. It crash-looped under TCG (audio HAL watchdog, system_server restarts), so it could not be used.
- **Driving the app:** `scripts/device_smoke_test.sh` sends each command through the debug-only intent hook. This is the same path as the keyboard; there is no microphone in the emulator. The script:
  - reads the assistant's reply from a debug-only logcat line (tag `VegaAssistant`)
  - screenshots each step
  - fails on any crash, ANR or unhandled WebView renderer crash
  - `uiautomator` could not be used to read the screen: it returns nothing while the 3D scenes animate.

## Bugs the device found (all fixed)

| # | Symptom on device | Cause | Fix |
|---|---|---|---|
| 1 | Black screen, then "VEGA isn't responding" at launch | The NLU index (614 commands) was built inside `MainActivity.onCreate` on the main thread | NLU and assistant are now built on a background thread; voice turns ready when they finish. Commands typed earlier wait for it. |
| 2 | App killed: `Render process … crash wasn't handled by all associated webviews, triggering application crash` | The WebView's GPU process died (software GPU) and VEGA did not handle `onRenderProcessGone`, so Chromium aborts the whole app by design | Each 3D scene recreates its WebView after a renderer crash; after 3 crashes it shows a static "3D view unavailable" panel. Confirmed on the device: renderer died, log `renderer for index.html gone … recreating`, app kept running. |
| 3 | Cockpit never idle: frames every few seconds, assistant reply stuck behind them, ANR | Cabin temperature approached its set point by a fraction each 50 ms tick and never landed exactly, so a new vehicle state went out 20×/s forever. Each one recomposed the cockpit and re-sent JSON to the 3D scenes. | Slow physics (cabin temperature, charging, driving) now steps at 1 Hz and settles exactly on its target, so an idle car publishes nothing. The clock now changes once per minute. New unit test `idleCarStopsPublishingStates`. |

| 4 | Still no idle: the app kept drawing frames with the car parked | All three WebGL scenes ran `requestAnimationFrame` forever and drew every vsync. In a WebView that also forces the host app to redraw the whole cockpit 60×/s. | Scenes render on demand: only while a part moves, the camera animates, the car drives, a blinker flashes, airflow or seat particles are live, or the user touches the view. In headless Chromium: 0 draws in 3 s idle; new state wakes the scene and the door animation completes. |
| 5 | Voice not ready many minutes after launch (thread dump inside `Lexicon.tokenize → Regex.findAll → Matcher.<init>`) | Building the index tokenizes thousands of catalogue phrases. Kotlin's `findAll` creates a new `Matcher` per match, which on Android is a native ICU object. `normalize()` also compiled four patterns per call. | Hand-written tokenizer and cleanup pass, no regex on the startup path. Tests show identical output to the old regex on all 21,760 catalogue strings (`TokenizerTest`, `CleanTest`). Also fixed: "22° pe" used to become "22 degreepe". |
| 6 | Main thread busy while idle (thread dump inside `VehicleSimulator.tick`), plus a binder call on the main thread | The 50 ms simulator tick rebuilt all door/window maps and compared the full state even when nothing moved. The top bar's online check called `ConnectivityManager` on the main thread every 5 s. | The tick returns at once unless something moves or the 1 Hz step is due. The online check runs on `Dispatchers.IO`. |

Bugs 3, 4 and 6 would also have cost battery, heat and smoothness on a real head unit, and bug 5 would have delayed "Hey Vega" readiness after each start. The emulator only made them obvious. Debug builds now log `NLU ready: N commands in X ms`, so the real startup cost can be read on the head unit.

## Results

Final run: the build with all six fixes, one app process for the whole run, NLU already loaded. Commands were sent as text; there is no microphone in the emulator.

| Command | VEGA's reply on the device | Verdict |
|---|---|---|
| hello | Good evening! How can I help? | ✅ |
| open the driver door | Opening the driver door (simulated). | ✅ |
| dikki kholo | डिक्की खोल रही हूँ। | ✅ Hinglish → Hindi reply |
| AC 22 degree pe set karo | तापमान 22 डिग्री कर दिया। | ✅ |
| ambient light blue karo | एम्बिएंट लाइट नीली कर दी। | ✅ |
| adjust my seat | How should I adjust the driver seat? Forward, back, up, down, or recline? | ✅ follow-up question |
| aage karo | कौन सी सीट: ड्राइवर या पैसेंजर? | ⚠️ Arrived 88 s later because the emulator is slow. The follow-up window is 25 s, so VEGA correctly asked which seat. The script counted it as a pass from the intent name. |
| message Yash that I am on my way | Message to Yash on WhatsApp: "I am on my way". Shall I send it? | ✅ |
| no | There's nothing waiting for confirmation. | ❌ Same timing artefact: the confirmation had expired, so nothing was sent (safe). Covered at normal speed by `AssistantDialogueTest`. |
| call Yash | Calling Yash (demo contact). | ✅ |
| what is the notification, read it | You have no new messages. To read WhatsApp or Telegram messages, allow notification access… | ✅ Honest: no access on the emulator |
| play Hanuman Chalisa on YouTube | YouTube isn't installed on this head unit. | ✅ Honest: the emulator has no YouTube |
| play music locally on Mohammed Rafi | I couldn't find Mohammed Rafi in your downloaded music. | ✅ Honest: no songs on the emulator |
| open the maps from my location to railway station | Starting navigation to railway station. | ✅ |
| close all windows and turn on the AC | Closing all windows. AC on. | ✅ Two-part command split |
| तापमान बाईस डिग्री कर दो | तापमान 22 डिग्री कर दिया। | ✅ Hindi number word |
| turn on privacy mode | Privacy mode on. I'll only tell you who messaged, not what they wrote. | ✅ |

- **Score:** 16 of 17 by the script. 15 are clean passes; the other two (`aage karo` and `no`) both hit the 25 s follow-up window. Most replies arrived within 1–2 s once the NLU was loaded.
- **Stability:** 0 VEGA crashes, 0 VEGA ANRs, same process from start to end.
- **3D renderer:** the WebView renderer crashed under the software GPU. VEGA recovered each time and, after the third crash, showed the "3D view unavailable" panel instead of crashing. The 3D views themselves could not be judged on this emulator; they are verified in headless Chromium and need a real GPU.
- **Screens:** Vehicle (Controls, Climate, Seats), Music, Settings and Energy all open and render correctly (`docs/screenshots/device-emulator-run.jpg`). The "Quickstep isn't responding" dialogs in those captures are the emulator's own launcher, not VEGA.
- **Microphone:** the emulator has no speech recogniser, and VEGA says so ("Speech recognition isn't available here. Type instead.").
- **Not testable here:** wake word and real speech, YouTube/Spotify/WhatsApp handoffs (apps not installed), map tiles (no DNS in the emulator), real performance.

## What remains

### Must have before a client demo
1. **Run on the real head unit or tablet.** This emulator cannot judge speed or the 3D frame rate. `scripts/device_smoke_test.sh <apk> <out>` runs the same checks on any adb device. Check:
   - all three WebGL views at once
   - wake-word latency
   - Hindi recognition on the unit's Google speech service: Settings → Troubleshooting → "Hindi recognition" now reports it
   - speech recognition **with the AC and fan on full** and at highway speed: another head-unit project found the unit's built-in noise filter broke recognition (`docs/reference-repos.md`, second batch)
   - WhatsApp calls by name: needs WhatsApp registered on the head unit, not only as a companion device
2. **A licensed 3D car.** The Model Y and Tiguan files are non-commercial and depict real brands, so the demo uses the original placeholder car. A commercial or commissioned GLB with separate doors, boot, bonnet and flaps is needed. Bindings come from `renderer/bindings/reference-suv.json`, and the Master Studio import already works.
3. **Release build.**
   - signing key
   - R8 shrinking
   - baseline profile, which fixes the slow first launch seen on the emulator
   - smaller APK: the 99 MB debug APK is mostly unshrunk code (about 55 MB of dex) plus MapLibre for three CPU types; R8 and one ABI per device (an app bundle) cut most of it
4. **Speech that doesn't depend on Google.** Today the app uses Android's `SpeechRecognizer` and `TextToSpeech`.
   - On AAOS head units without Google Automotive Services there may be no recogniser at all. The app shows "Microphone unavailable" and typing still works.
   - Offline plan, following the reference repos below:
     - wake word: sherpa-onnx keyword spotter, "Hey Vega" with a Hindi variant
     - ASR: sherpa-onnx with a Hindi/English model (Whisper-small int8 or an IndicConformer). Hindi accuracy must be measured on our own recordings before choosing.
     - TTS: Piper or sherpa-onnx VITS, with Hindi and English voices
     - Silero VAD for endpointing

### Should have
5. **On-device LLM as fallback only** (Qwen ≤0.8B via llama.cpp or LiteRT-LM, int4/int8).
   - Use it for small talk and free questions the rules and retrieval do not cover.
   - Car commands stay on the deterministic NLU, which is 98.7% on the workbook catalogue, instant, and can't hallucinate a door opening.
   - Use tool calling with the same intent schema, and only when NLU confidence is low.
6. **Audio focus.** Duck music while VEGA speaks (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`). Add a short silent lead-in so Bluetooth speakers don't clip the first word.
7. **Notification reply.** Reading WhatsApp/Telegram notifications aloud works (privacy mode reads sender only). Replying by voice through the notification's `RemoteInput` action is not built yet.
8. **Default assistant.** Register VEGA as the system voice assistant (`VoiceInteractionService`) so the steering-wheel voice button opens it. Needs system or privileged install on the head unit, or `WRITE_SECURE_SETTINGS` granted once over adb.

### Later phases from the master prompt (P06–P09)
9. Maintenance and service reminders beyond the current static service page.
10. Driver profiles and roles (valet and guest modes with limits).
11. Scenario Studio (scripted drive or charge scenarios for demos).
12. Portrait layout.
13. Room database for history and contacts.
14. Performance budget measured on the target head unit.

### Limits of a normal app on AAOS (not fixable in app code)
- **Real vehicle signals** (doors, HVAC, seats) need the OEM's Vehicle HAL and the `android.car` permissions granted to a system or privileged app. Today every car control runs on the simulator, labelled as a demo.
- **Being the launcher.** VEGA has a HOME intent filter, but AAOS units usually lock the launcher to the OEM's own.
- **Phone calls** need a phone paired over Bluetooth HFP. `ACTION_CALL` on a head unit goes through the car's telecom stack.

## What the five reference repos suggest
- **Ricesuu/COS40005 (MIT):** the closest match. Design to copy:
  - offline wake word (sherpa-onnx KWS) feeding ASR
  - a cheap regex/intent layer first, then an embedding classifier
  - a small LLM with tool calling only as the last tier
  - per-request routing logs
  
  VEGA already has the first two tiers. Its Hindi ASR is unverified, so test before adopting.
- **kangrio/Assistant (MIT):** how to become the system assistant and keep the mic alive:
  - `voice_interaction_service` via `WRITE_SECURE_SETTINGS`
  - a foreground service with `FOREGROUND_SERVICE_MICROPHONE`
  - start on boot

  Useful for item 8.
- **Kolia56/ha-car-spoken-alerts (MIT):** audio ducking and a silent lead-in for Bluetooth (item 6).
- **nguyenhuugiatri/ai-car-voice-assistant (MIT):** a web app (React, WebLLM). Only the endpointing idea transfers.
- **Sunilstar-V/VoxAI:** no code or licence to reuse.
