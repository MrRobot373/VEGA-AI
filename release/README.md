# VEGA demo APK for a phone

**File:** `VEGA-demo-arm64.apk` (87 MB, 64-bit ARM, so almost any phone from the last ~6 years).

- Built 29 Nov from branch `claude/shared-conversation-link-de7rnb`. All 73 unit tests pass.
- Signed with the Android debug key: fine for testing, not for the Play Store.
- SHA-256: `98996a1226ac4100d35647305932808b39964c4e026dadf97bcd0a1c2984fd0b`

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
- **"Hey VEGA" uses the phone's Google speech recogniser.** Push-to-talk (mic button) is the reliable way.
- **The on-device AI (Qwen) is not included.** The model is 614 MB and is installed separately on a debug build (`scripts/install_llm_model.sh`). Without it, English chat VEGA doesn't understand gets the normal "I didn't catch that".
- **The 3D car is the original placeholder model.** The licensed GLB is not bundled.
- **The map needs internet** for its tiles.
