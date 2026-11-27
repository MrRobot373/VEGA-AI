# Demo build report: P01 to P05 (shell, profiles, 3D, voice, apps)

**Date:** 27 Nov 2026 · **App version:** 0.5.0-demo · **Branch:** `claude/shared-conversation-link-de7rnb`

The owner asked to go ahead and build the client demo. These requirements came from the owner's messages:
- **Apps:** use the apps already installed on the IVI (YouTube, Spotify, YouTube Music, Google Maps, WhatsApp, Telegram), opened from VEGA. No SDK code for those services.
- **Music downloader:** a downloader feeding a local player.
- **Hardware:** the demo runs on an IVI or a tablet.
- **Voice:** the voice bot is the main focus, and must work in Hindi, English and Hinglish.
- **Models:** STT/TTS models and an on-device model up to Qwen 0.8B are allowed.

The master prompt's phase gates were compressed into a single demo build. Everything below states plainly what is verified, what is only implemented, and what is not done.

## What runs

| Area | Behaviour | Status |
|---|---|---|
| Cockpit shell (1920×720) | Gear, speed, energy and 3D car on the left. Live map on the right with apps opening over it. Dock with climate, apps and mic. Dark and light themes. Can be set as the head unit's home app. | Implemented. Layout verified by screenshots. |
| 3D car | Bundled three.js in a WebView. Owner GLB bindings: 4 doors, bonnet/frunk, tailgate, wheels, headlights, indicators, hazards, tail and reverse lamps. Camera moves to the part a command affects. | Verified in headless Chromium against the GLB. On-device frame rate not measured. |
| Vehicle simulator | Doors, locks, child lock, boot, frunk/bonnet, fuel lid, charge port, CNG flap, glovebox, sunroof and shade, windows (0–100%), mirrors, lights, wipers and washer, climate (cabin temperature converges over time), seats (6 axes plus heat/vent/massage), steering heat, ambient colour, brightness and themes, modes, energy and charging, trips, tyres, faults. Safety rules: doors and boot refused while moving; lock refused with a door open; out-of-range values refused; functions missing on a powertrain report unsupported. | 13 simulator tests, mapped to workbook scenarios T01–T30. |
| Six powertrain profiles plus Master Studio | BEV SUV, petrol hatch, diesel XUV (AdBlue/DPF), CNG bi-fuel compact, HEV sedan, PHEV SUV. The PIN-protected Studio covers: create, duplicate and delete profiles; powertrain; body type (hatchback / compact / sedan / SUV / XUV / MPV / concept); LHD or RHD; doors and seats; equipment; specs; paint; GLB import with a magic-byte check; export/import of the configuration; demo tools (fault injection, labelled demo messages). | Implemented. Studio screen captured in screenshots. |
| Voice understanding (offline) | Kotlin NLU covering Hindi (Devanagari), Hinglish and English. It normalises and transliterates text and maps Hindi number words. Free-text grammars handle calls, messages, navigation, media, apps and small talk. A TF-IDF matcher covers all 587 workbook entries plus 27 VEGA extensions (CNG, providers, read-aloud, aliases). It handles zones and LHD/RHD, clarification follow-ups ("which door?" then "passenger"), compound commands and confirmations. | **98.7%** leave-one-out accuracy on 3,747 catalogue phrases (EN 98.4 / HI 98.8 / Hinglish 99.0, see `docs/nlu-catalogue-eval.md`). All 47 owner demo sentences pass. |
| Speech in and out | Platform `SpeechRecognizer` (hi-IN + en-IN) for push-to-talk and the "Hey VEGA" wake loop. The waveform follows the recogniser's real RMS level. `TextToSpeech` replies in the language the user spoke. A text box handles typed input. | Implemented, not device-tested. The recogniser and Hindi voice depend on the head unit (see limits). |
| Calls | Contacts resolved across scripts (यश = Yash). Duplicate names trigger a question. A 4-second cancellable countdown, then `ACTION_CALL` (falls back to the dialer). Demo contacts never dial. | Dialogue tests pass. Real calling needs a SIM or a paired phone on the device. |
| Messages | Preview card. On voice "yes" or a tap, WhatsApp click-to-chat opens with the text prefilled (Telegram uses its share flow, SMS uses the composer). The user taps send in the official app; VEGA never claims "sent". | Dialogue tests pass. Device handoff untested. |
| Read notifications, privacy mode | Notification access (user-granted) captures WhatsApp, Telegram and SMS notifications. Privacy mode reads only the sender ("message from Yash"); normal mode reads the content. Toggled by voice or in Settings. | Tests pass for both modes. |
| Media | "Play X on YouTube / Spotify / YouTube Music" uses Android's play-from-search intent on the installed app. "Play X locally" searches the local library and plays it (ExoPlayer). Pause, next and volume use media keys, so they control whichever app is playing. | Intent routing tested. Provider auto-play behaviour depends on each app's version. |
| Music downloader | (1) Download from an http(s) link to an audio file. (2) Wi-Fi transfer: a browser on a phone or laptop opens `http://<ivi-ip>:8686` and uploads songs. (3) Import from USB or storage. It will not download from YouTube or Spotify. | Implemented, not device-tested. |
| Navigation | Live OpenStreetMap vector map (OpenFreeMap), Photon place search, OSRM route preview with distance and ETA. "Navigate to …" opens the installed Google Maps app straight into turn-by-turn from the current location. | Implemented. Needs internet. Not device-tested. |
| Radio | Live Indian internet radio from the Radio Browser directory (no key needed), played in the app. | Implemented. Needs internet. |
| Calendar | Local agenda; add or delete events; "show my appointments" by voice; demo events labelled. | Implemented. |
| Settings | Display, VEGA assistant (language, wake word, speech speed, privacy, confirmations, "my seat = driver"), app preferences (default music, messaging and navigation apps), places, permissions, troubleshooting (voice tests and diagnostics), about. | Implemented. |

## Test evidence

```
./gradlew :app:testDebugUnitTest      # 43 tests, 0 failures
  CatalogueEvalTest      1  (asserts ≥ 97% leave-one-out; measured 98.7%)
  DemoUtteranceTest      3  (47 owner sentences + compound + Hindi numbers)
  AssistantDialogueTest 16  (call, disambiguation, message preview/confirm, privacy read-aloud,
                             door clarification T01, window follow-up, seat dialogue, providers,
                             navigation, small talk, compound T18, language equivalence T26)
  SimulatorTest         13  (T01 T02 T03 T05 T06 T09 T10 T16 T23 T30, D02, D03, lock interlock)
  ScreenshotTest        10  (Robolectric at 1920×720 dp, dark + light; images in docs/screenshots/)
./gradlew :app:assembleDebug :app:assembleRelease   # both build
```

In the JVM screenshots, the live map and the WebGL car are replaced by stand-ins. The 3D bindings were checked separately by rendering the owner's GLB in headless Chromium with all doors, bonnet and tailgate opened.

## Not done yet (no claims made)

- **Offline speech-to-text and wake word.** Speech uses the head unit's recogniser. Google's recogniser needs a network unless its offline Hindi/English packs are installed. The replaceable engine for sherpa-onnx or whisper.cpp is designed but not added. The wake word is a recogniser loop, not a dedicated keyword spotter.
- **On-device LLM (Qwen ≤ 0.8B).** Not integrated. Small talk is rule-based. An LLM would only reword unknown requests into the same validated command format.
- **Notification "reply" action** via the app's reply button: not implemented. Replies go through the WhatsApp/Telegram handoff.
- **Release build is signed with the debug key.** No R8 shrinking (a deliberate choice, because shrinking can break things in ways only visible on a device).
- **Not yet built:** portrait phone layout, Room database, roles (valet/guest enforcement), maintenance passport, owner-manual Q&A, scenario studio and replay (master prompt P06–P09).
- **3D model gaps.** Windows, mirrors, seats, wipers, sunroof and flaps have no movable nodes in the supplied GLB; they appear as status badges and 2D views instead.

## Device checklist for the first install

1. `adb install -r VEGA-0.5.0-demo.apk`, then grant microphone, contacts, phone, location and music permissions when asked.
2. Settings → Permissions → **Notification access** → enable "VEGA message read-aloud".
3. Optional: set VEGA as the home app (Android asks after pressing Home).
4. Settings → Troubleshooting: "Test Hindi voice" and "Test microphone". If Hindi TTS is missing, install the Hindi voice in the system TTS settings.
5. Music → Add music → start Wi-Fi transfer and send a few songs (needed for "play … locally").
