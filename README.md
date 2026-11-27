# VEGA: in-vehicle infotainment demo

VEGA is a single Android app that turns an Android head unit or tablet into a complete, original, Tesla-style cockpit. It includes:
- a 3D vehicle
- a live map
- vehicle controls
- media, calls, messages, radio and calendar
- a voice assistant that understands **English, हिंदी and Hinglish**

Everything vehicle-related runs on a built-in simulator; no real car is controlled.

![Cockpit](docs/screenshots/02-assistant.png)

## Try these

| Say | What happens |
|---|---|
| "Hey VEGA, call Yash" / "यश को कॉल करो" | Finds the contact, 4-second cancellable countdown, places the call |
| "Message Yash that I am on my way" | Shows a preview; say "yes" and WhatsApp opens with the text ready to send |
| "What is the notification? Read it" | Reads new WhatsApp/Telegram/SMS messages; privacy mode reads only the sender |
| "Open the maps from my location to railway station" | Starts Google Maps navigation from the current location |
| "Play Hanuman Chalisa on YouTube" / "spotify pe Badshah ke gaane bajao" | Plays in the installed YouTube / Spotify app |
| "Play Mohammed Rafi songs locally" | Plays matching songs from the local library |
| "Adjust my seat" → "aage karo" | Asks how, then moves the driver seat forward |
| "Open the door" → "passenger" | Asks which door, then opens the front passenger door on the 3D car |
| "AC 22 degree pe set karo", "dikki kholo", "ambient light blue karo" | Climate, boot, ambient lighting |
| "Close all windows and turn on the AC" | Two commands, each with its own result |
| "Hi", "kaise ho", "tum kaun ho" | Small talk |

## Build

The build needs JDK 17 or later and the Android SDK (platform 35).

```bash
# Optional: bundle a vehicle model (not in git; licence-checked separately)
cp /path/to/vehicle.glb app/src/main/assets/models/vehicle.glb

./gradlew :app:assembleRelease          # app/build/outputs/apk/release/app-release.apk (debug-key signed demo)
./gradlew :app:testDebugUnitTest        # NLU, dialogue, simulator and screenshot tests
./gradlew :app:recordRoborazziDebug     # regenerate docs-style screenshots into app/build/screens
```

Install with `adb install -r app-release.apk`, then grant the permissions VEGA asks for. Enable **Notification access** in Settings → Permissions for message read-aloud. A model can also be imported on the device: Settings → About → Master Studio → 3D model → Import GLB.

## Structure

```text
app/src/main/java/com/vega/ivi/
  voice/nlu/      Normalizer, Lexicon, Rules, Nlu (multilingual understanding, offline)
  voice/          SpeechInput / SpeechOutput (platform STT/TTS)
  assistant/      Dialogue manager: clarification, confirmation, bilingual replies
  vehicle/        Profiles (6 powertrains), VehicleState, VehicleSimulator (safety rules)
  apps/ comms/ media/ core/   App handoffs, contacts + notifications, player/radio/downloader, settings/maps/calendar
  ui/             Compose cockpit (1920×720), screens, 3D WebView host, map stage
app/src/main/assets/renderer/   three.js vehicle renderer + GLB bindings
app/src/main/assets/nlu/        catalogue.json (built from the workbook)
data/source/      owner workbook + master prompt (unchanged)
data/generated/   imported registries; data/nlu/vega-extensions.json adds CNG/provider intents
scripts/          import_command_catalogue.py, build_nlu_assets.py, build_feature_registry.py, inspect_glb.py
docs/             phase reports, assumptions, licence inventory, NLU evaluation, screenshots
```

## Status and limits

See [`docs/phase-reports/P01-P05-demo-build.md`](docs/phase-reports/P01-P05-demo-build.md) for what is verified, what is only implemented, and what is not done yet. The main open items:
- offline speech models
- an on-device LLM
- device-measured performance
- the master prompt's later phases (P06–P09)

The supplied reference GLB is licensed CC-BY-NC-4.0 and depicts a Tesla Model Y, so it is kept out of git and is for internal use only (see `docs/licence-inventory.md`).
