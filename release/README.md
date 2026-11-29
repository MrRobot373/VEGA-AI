# VEGA demo APK for a phone

**File:** `VEGA-demo-arm64.apk` (87 MB, 64-bit ARM, so almost any phone from the last ~6 years).

- Built 29 Nov (second build) from branch `claude/shared-conversation-link-de7rnb`. All 76 unit tests pass.
- Signed with the Android debug key: fine for testing, not for the Play Store.
- SHA-256: `38214730fb3ee8f76c5d8c6f5ab77ebd135e72a290029bbed92ddabf96772575`

## Fixed after the first phone test

| Problem on the phone | Cause | Fix |
|---|---|---|
| Google kept beeping | "Hey VEGA" was on by default. It works by restarting Google's recogniser in a loop: every few seconds, with a beep each time, and it held the microphone when you pressed the mic button. | Off by default (also switched off once on phones that had the first build). Settings → VEGA assistant still offers it, marked experimental. Use the **mic button**. |
| Plain English understood badly | "Auto" language actually sent Hindi (`hi-IN`) to Google, so English came back as Hindi words or in Devanagari ("ओपन द डोर"), which VEGA mostly didn't understand. | "Auto" now listens in Indian English (which also writes Hinglish in Roman letters), plus Android's official Hindi switch on Android 13+. English written in Devanagari is also understood now. |

Install the new APK over the old one (same signature, settings kept). For mostly pure Hindi, set Settings → VEGA assistant → Language → **Hindi**.

## Install on the phone

1. On the phone, open (logged in to GitHub):
   https://github.com/MrRobot373/VEGA-AI/raw/claude/shared-conversation-link-de7rnb/release/VEGA-demo-arm64.apk
   - If it doesn't download, open https://github.com/MrRobot373/VEGA-AI/blob/claude/shared-conversation-link-de7rnb/release/VEGA-demo-arm64.apk and tap **Download raw file**.
2. Open the downloaded file. Android asks to allow installs from your browser ("Install unknown apps"); allow it, then tap **Install**.
   - Play Protect may warn about an unknown developer: **More details → Install anyway**.
3. Open VEGA and allow the microphone, contacts, phone and location when asked.

The app runs in landscape. On a phone the whole car UI is drawn smaller so it fits; on a head unit or tablet it is full size.

## What to try

| Try | Expect |
|---|---|
| Tap the mic, say "hello" / "namaste" | A greeting in the same language |
| "AC 22 degree pe set karo", "dikki kholo", "ambient light blue karo" | Hindi replies; the simulated car changes |
| "adjust my seat" → "aage karo" (within 25 s) | Asks which way, then moves the seat |
| "mera mood kharab hai" | Asks "Did you mean …?" before doing anything; "nahi" cancels |
| "who won the cricket match yesterday" | Says it didn't understand. It never touches the car |
| "call <a real contact>", "<contact> ko WhatsApp par call karo" | Call card with a 4 s countdown, then a phone or WhatsApp call |
| "message <contact> that I am on my way" | Preview, then "yes" opens WhatsApp |
| "play Arijit Singh on YouTube" / "on Spotify" | Opens that app with the search |
| "open the maps from my location to railway station" | Google Maps navigation (if installed) |
| Settings → Troubleshooting | Whether Hindi recognition is supported on this phone, plus the last voice turn's timings |

## Known on a phone

- **Car controls are a simulation.** Doors, AC and seats move in VEGA's 3D view, not a real car.
- **"Hey VEGA" is off.** Turning it on makes Google's recogniser beep every few seconds; a proper wake word needs a custom-trained model (`tools/kws-eval/README.md`).
- **If an answer is wrong, look at the grey line above it:** that is what Google heard. Wrong words there are a recognition problem, not VEGA's understanding. Settings → Troubleshooting → "Last voice turn" shows where the time went.
- **The on-device AI (Qwen) is not included.** The model is 614 MB and is installed separately on a debug build (`scripts/install_llm_model.sh`). Without it, English chat VEGA doesn't understand gets the normal "I didn't catch that".
- **The 3D car is the original placeholder model.** The licensed GLB is not bundled.
- **The map needs internet** for its tiles.
