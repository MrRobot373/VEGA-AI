# P00: Repository audit, input inventory and implementation plan

**Status:** complete, waiting for product-owner approval. P01 has **not** been started (master prompt §17, §20).
**Date:** 27 Nov 2026
**Branch:** `claude/shared-conversation-link-de7rnb`

---

## 1. Repository state (evidence)

| Item | Finding |
|---|---|
| Git history | Empty repository. No commits on the branch before this phase. |
| Existing code | None. There is no VEGA STT, NLU, TTS, wake word, UI, backend or simulator to preserve (§1.1). |
| Framework in use | None. The project starts from scratch, so the master prompt's default stack applies (§4.1). |
| Added in P00 | Owner inputs under `data/source/`, three read-only analysis scripts, generated registries and these documents. No application code. |

Files added in this phase:

```text
data/source/VEGA_Multilingual_Vehicle_Voice_Command_Catalogue.xlsx   owner workbook, unchanged (sha256 a63eb14d…)
data/source/VEGA_IVI_OS_Master_Development_Prompt.md                 owner spec, unchanged   (sha256 d2064691…)
scripts/import_command_catalogue.py      workbook → JSON registry + report (read-only on source)
scripts/build_feature_registry.py        master prompt §11 → feature registry, cross-checks counts
scripts/inspect_glb.py                   read-only GLB 2.0 inspector for package intake
data/generated/command-registry.v1.json        587 entries, original IDs kept
data/generated/nlu-rules.v1.json               21 slot/NLU rules
data/generated/validation-scenarios.v1.json    30 test scenarios + 11 references
data/generated/command-import-report.md        measured counts, gaps, collisions
data/generated/feature-registry.v1.json        413 features in 32 groups
docs/glb-inspection-reference-suv.md           node/pivot/binding report for the supplied GLB
docs/assumptions.md                            confirmed vs assumed vs TBD
docs/decisions/ADR-0001-platform.md            platform decision record (proposed)
docs/licence-inventory.md                      planned dependencies and asset licence risks
```

The GLB is **not committed**: its licence forbids commercial use (see §8), and the master prompt (§12) says not to commit large assets without checking them first.

Reproduce:

```bash
python3 -I scripts/import_command_catalogue.py
python3 -I scripts/build_feature_registry.py
python3 -I scripts/inspect_glb.py /path/to/model.glb --out docs/glb-inspection-<name>.md
```

## 2. Inputs received

| Input | Use |
|---|---|
| Master development prompt (rev 1.0) | Governing specification: phases, gates, safety, licensing, 413-item feature registry. |
| Voice command workbook | 587 command entries, 21 NLU rules and 30 validation scenarios, imported in P00. |
| `tesla-model-y-2026.glb` | Inspected only. Licence blocks client use (§8). |
| Chat brief (voice journeys, privacy mode, two kinds of settings) | Mapped to registry items in §6. |
| Earlier answers (screenshot) | Native Android Automotive. Wide 1920×720 screen. Live services where free, everything else on demo data. Use the owner's GLB. |

## 3. Measured results from the P00 imports

**Command workbook** (`data/generated/command-import-report.md`):

| Measure | Value |
|---|---:|
| Entries / unique IDs (VG-0001…VG-0587, contiguous) | 587 / 587 |
| Domains | 17 |
| Example phrases (2 each in EN / HI / Hinglish) | 3,522 |
| Unique phrases after normalisation | 3,518 |
| Proposed canonical intents (zone lifted into a slot) | 504 |
| Entries applicable to BEV / Petrol / Diesel / HEV / PHEV | 518 / 514 / 526 / 546 / 574 |
| Entries applicable to CNG | **0: gap, new IDs needed** |
| Import errors | 0 |

**Ambiguous phrases (4 found):** "single wipe karo", "glass par spray karo", "शीशा एक बार साफ करो" and "शीशा धो दो" each belong to both a front-wiper entry and a rear-wiper entry (VG-0136/0144, VG-0137/0145). VEGA must ask "front or rear?" when one of these is said without a qualifier. These go into the P04 language tests.

**Feature registry** (`data/generated/feature-registry.v1.json`): **413 features in 32 groups.** The count was parsed from §11 and matches the prompt's own summary table group by group, with no mismatches. Every item is `not-implemented`. Each group is assigned to a phase in `scripts/build_feature_registry.py`.

**What is implemented today: nothing.** This is a fresh repository.

## 4. Confirmed requirements and the conflicts to resolve

Confirmed by the owner:
1. Product: one Android app that looks and behaves like a complete vehicle OS. Original VEGA branding; Tesla is a UX reference only.
2. Target: **native Android Automotive (AAOS)**. Primary canvas is **1920×720 landscape**. 1280×720 and 1024×600 are secondary test sizes. Portrait phone layout is in the master prompt but lower priority.
3. Connected services are live **where free**; everything else uses demo data that is visibly labelled as demo.
4. Six powertrain profiles (BEV, petrol, diesel, CNG, HEV, PHEV) and several body types. The Master Studio is protected and separate from normal Settings.
5. Voice journeys from the brief: call a contact, send a message, navigate from the current location to the railway station, read notifications (privacy vs normal mode), play on YouTube / Spotify / local music, adjust the seat, small talk, and Tesla-like car controls.

Where the chat brief and the master prompt pull in different directions, and how I propose to resolve each:

| Topic | Chat brief | Master prompt | Proposal |
|---|---|---|---|
| Scope | "Just a client demo" | 413 requirements, 9 gated phases | Run the phases in order, but build a demo slice first: the D01, D05, D06 and D07 journeys plus the voice examples from your brief. Everything else stays in the registry, tracked as `not-implemented`. |
| WhatsApp / Telegram | Send messages by voice; read incoming ones | Official handoff only; no fake provider messages | Sending: preview the message, then hand off to the official app if it's installed on the head unit. Reading incoming messages needs your **decision D3**. |
| Calling | "Call Yash" | `ACTION_DIAL` handoff, no fake "connected" state | Disambiguate the contact, confirm by voice, then hand off to the system dialer (Bluetooth HFP on AAOS). See **D4**. |
| "Hi / hello" chat | Grok-like conversation | Offline-first; online LLM opt-in only | Offline small-talk grammar by default. An online LLM would cost money, so it's off unless you approve it (**D5**). |
| 3D model | Use the supplied GLB | No Tesla vehicle models; commercial rights required | Use it for internal binding development only, until **D1** is resolved. |

## 5. Architecture proposal (detail in ADR-0001)

**Recommended:** Kotlin + Jetpack Compose as a single-Activity app, built for AAOS and also installable on Android tablets and Android head units. The 3D vehicle runs in a **bundled, local Three.js renderer inside a hardened WebView**, used only for that one panel and connected through a versioned JSON bridge. Everything else is native Compose.

Why this stack:
- The supplied GLB **requires** `EXT_meshopt_compression`, `EXT_texture_webp` and `KHR_mesh_quantization`. Three.js handles all three with a local decoder. With Filament, the asset would have to be re-encoded at import time, and Filament's WebP support isn't confirmed.
- Compose gives native lifecycle, audio focus, Media3, permissions and intents, which the provider handoffs depend on.
- Voice runs on-device: whisper.cpp (multilingual) through JNI, sherpa-onnx for "Hey VEGA" keyword spotting, Silero VAD and Android TTS. The Android `SpeechRecognizer` is an optional online provider.

Alternatives considered:

| Option | Benefit | Risk / cost |
|---|---|---|
| **A. Compose + WebView Three.js (recommended)** | Native shell; renderer supports the GLB as delivered. | WebView version on the head unit must support WebGL2 (TBD); the bridge needs security hardening. |
| B. Compose + Filament (SceneView) | Fully native rendering. | GLB has to be re-encoded first; less flexible effects; bindings tooling built from scratch. Kept as the P03 fallback if WebView frame rate is too low. |
| C. React/Capacitor web shell | Fastest UI iteration. | Prompt §4.1 discourages a web-only shell; native media/voice/intent work becomes plugins anyway. |
| D. Flutter | One UI toolkit | Weaker AAOS story; 3D still needs a WebView or Filament. |

Layers follow §4.2: Android host → cockpit shell + app registry → feature apps / provider gateways / VEGA voice pipeline → **single vehicle state store** → command dispatcher → safety policy → **simulator adapter** (default). Replay and OEM adapters are contract-only. Touch, voice, routines and tests all dispatch the same typed command (§4.3).

### AAOS facts that shape the plan

- On production AAOS cars, Play Store apps are limited to template categories (media, messaging, navigation, POI, parked video/games). A full-screen custom "OS-like" app therefore runs on the **AAOS emulator, a developer head unit, or an aftermarket Android head unit by sideloading**, not through Play Store on a production car. This matches a client demo but should be stated openly to clients.
- Car UX restrictions (distraction optimisation) can block a non-system activity while the vehicle is moving. VEGA's own simulator will be in Park by default; real driving state comes only from an authorised OEM integration.
- Which apps exist depends on the head unit: WhatsApp, Telegram, YouTube and Spotify are often not installed on AAOS. Every provider tile shows its real state: installed, handoff, demo or unavailable.
- FM/AM tuner access on AAOS is a system-only API. The tuner is therefore a labelled demo; internet radio is live.

## 6. Screen and route map (1920×720 landscape)

```text
┌──────────────────────────────────────────────────────────────────────────────────────────────┐
│ status 40dp: VEGA • profile • P/R/N/D • SIM badge • mic state • net • alerts • 12:45      │
├───────────────────────────┬──────────────────────────────────────────────────────────────────┤
│ vehicle pane ~560dp       │ main stage ~1360dp                                               │
│ gear / speed / SOC|fuel   │ map (default) │ app │ digital twin │ right context sheet         │
│ 3D twin quick view        │                                                                  │
│ open-panel + warnings     │ VEGA sheet docks here, never covers critical warnings          │
├───────────────────────────┴──────────────────────────────────────────────────────────────────┤
│ dock 88dp: Vehicle • Apps • Map • [◀ 22.0° ▶] • VEGA mic • now playing • Phone • [◀ 22.0° ▶] • ⚙ │
└──────────────────────────────────────────────────────────────────────────────────────────────┘
```

The vehicle pane switches sides for LHD/RHD; climate L/R follows the configured driver side.

| Route | Contents | Registry |
|---|---|---|
| `home` | Map stage, vehicle pane, mini-player | F01 |
| `vehicle/{tab}` | Quick, Access (doors, locks, glovebox, trunk/frunk, flaps, sunroof), Windows & mirrors, Lights & wipers, Seats & steering, Ambient, Modes, Service | F02–F07, F21, F25 |
| `climate` | Zones, fan, AC, auto, recirculation, defrost, airflow, seat heating/ventilation, steering heat | F05, F06 |
| `energy` | Shown according to profile: BEV charging / fuel / CNG / hybrid flow | F15–F18 |
| `nav`, `nav/route` | Search, POIs, route preview, guidance or demo replay | F08 |
| `phone`, `messages/{provider}` | Contacts, dial pad, recents; demo inbox; WhatsApp/Telegram handoff | F09, F10 |
| `media/{source}` | Local, Spotify, YouTube Music, YouTube, Radio | F11–F13 |
| `calendar`, `notes` | Agenda, events, reminders | F14 |
| `trips`, `maintenance`, `diagnostics`, `manual` | Vehicle info, service, DTC list, owner's manual Q&A | F19, F23, F24 |
| `apps` | Launcher driven by the app registry | F01 |
| `assistant`, `assistant/explorer` | Conversation history, command explorer | F26 |
| `settings/{section}` | Customer settings: display, sound, language, voice, **VEGA preferences** (default music app, messaging app, privacy mode, confirmations), notifications, privacy, accessibility, about | F27, F28 |
| `studio/**` (PIN-protected, parked only) | Vehicle profiles, GLB import and binding, specs, capabilities, apps/providers, scenarios, fault injection, export/import | F29, F30 |

Voice journeys from your brief, mapped to the registry:

| Utterance | Registry | Planned behaviour |
|---|---|---|
| "Hey Vega, call Yash" | F09-05/07, F26-13 | Resolve the contact (ask if two match), confirm, hand off to the dialer. Demo contacts are labelled. |
| "Message Yash that I am on my way" | F10-06/08 | Keep the exact text, preview it, confirm, then hand off to the default messaging app chosen in VEGA preferences. |
| "Open maps from my location to railway station" | F08-03/04/16 | Search for the nearest railway station, show a route preview with its source, start guidance or a demo replay. |
| "What's the notification? Read it." | F10-07, F10-09 | **Privacy mode:** "You have a message from Yash." **Normal mode:** reads the content, if the source is permitted (D3). |
| "Play Hanuman Chalisa on YouTube" | F13-02/05 | YouTube is free to embed; searching needs a free API key (D6). Otherwise hand off to the YouTube app. |
| "Play Badshah song on Spotify" | F11-07/14 | `MEDIA_PLAY_FROM_SEARCH` handoff to the installed Spotify app (needs an account; free tier works). |
| "Play Mohammed Rafi songs locally" | F11-01/14 | Search local Media3 library tags. Fully offline. |
| "Adjust driver seat" | F06-01..06 | Ask which axis, resolve driver side from LHD/RHD, run seat travel in the simulator. The supplied GLB has no seat nodes, so the change is shown on a 2D seat diagram. |
| "Hi / hello" | F26 small talk | Offline grammar (EN/HI/Hinglish). Optional LLM (D5). |

## 7. Third-party integrations under "live where free"

| Service | Live (free) path | Offline / fallback | Needs from you |
|---|---|---|---|
| Map display | MapLibre Native + OpenFreeMap vector tiles (OSM, no key, attribution) | Pre-downloaded offline region pack for the demo city | Demo city / region |
| Search / geocoding | Photon or Nominatim (rate-limited public services) | Bundled list of demo POIs, labelled | — |
| Routing | OSRM public server (fair use; demo use only) | Recorded route replay, labelled | — |
| Google Maps | Not free in-app (API billing). Can hand off to the installed Maps app via intent. | — | D7 |
| Spotify / YouTube Music | `MEDIA_PLAY_FROM_SEARCH` / deep link to the installed app | Local music fallback | App present on head unit |
| YouTube video | IFrame embed (free), parked only | Unavailable state | D6 (free Data API key for search) |
| Internet radio | Radio Browser API (free, community) | Demo FM tuner with labelled sample stations | — |
| Local music | Media3 + Storage Access Framework | Fully offline | Sample tracks you have rights to |
| Phone | System dialer handoff (HFP) | Labelled demo contacts | D4 |
| WhatsApp / Telegram | Official click-to-chat or share intent, if installed | Labelled demo inbox | D3 |
| Calendar | Local events | Fully offline | — |
| Conversational LLM | — (paid) | Offline small talk | D5 |

## 8. 3D model and binding strategy

Findings for the supplied GLB (`docs/glb-inspection-reference-suv.md`):
- 198,906 triangles, 1.58 MB. Uses meshopt compression and WebP textures. No animation clips.
- **Movable nodes with usable pivots:** `door_lf/rf/lr/rr_dummy`, `bonnet_dummy` (front hinge), `boot_dummy` (tailgate), and `wheels` / `wheels.001` (front and rear axles). Light meshes are separate: headlights, front/rear signals, tail LEDs, reverse lamps, front and rear light bars. These can be driven as emissive lamps, turn signals and hazards.
- **Not available as separate parts:** windows, mirrors, seats and interior, steering wheel, wipers, sunroof, charge port, fuel lid, ambient zones. These functions will work in the simulator and appear as 2D indicators. They will **not** be advertised as 3D animation (§1, §6), unless an articulated asset is supplied later.
- Coordinates: the root converts Z-up to Y-up and scales ×100. Doors rotate about the local vertical axis at their dummy pivot; bonnet and boot rotate about the lateral axis. Exact angles and directions are confirmed with the binding preview in P03, not guessed now.

**Licence blocker:** the file's own metadata says *"2026 Tesla Model Y Performance"* by BloxBloger (Sketchfab), **CC-BY-NC-4.0**, re-rigged by a third party. Two problems:
- Non-commercial use only, while a client demo for an automotive development company is commercial use.
- It reproduces Tesla's vehicle design, which §1.1 forbids.

Recommendation: keep it outside git for internal binding development only. Before any client demo, get a commercially licensed, generic, articulated SUV model: separate doors, glass, mirrors, seats, wipers and flaps, with correct pivots. This could be a royalty-free asset purchase or a commissioned model. Neutral placeholder shapes would be used until then.

Package format follows §5.2 (`.vegavehicle.zip`). Bindings are a separate JSON file (§5.3), so a new client's car is a new package, not a code change.

## 9. Six powertrain profiles and body types (planned seed packages, all fictional)

| Profile ID | Powertrain | Body (proposed) | Pages enabled by capability |
|---|---|---|---|
| `demo-bev-suv` | BEV | SUV | Charging, SOC/range, regen, frunk, charge flap |
| `demo-petrol-hatch` | Petrol | Hatchback / compact | Fuel, rpm, engine thermal, fuel lid |
| `demo-diesel-xuv` | Diesel | XUV / compact SUV | Fuel, AdBlue/SCR, DPF status (read-only) |
| `demo-cng-sedan` | CNG bi-fuel (petrol + CNG) | Sedan | CNG quantity and pressure as separate signals, active fuel source, CNG fill flap |
| `demo-hev-sedan` | HEV | Sedan | Hybrid flow, HV SOC, fuel range; **no** plug-in charging |
| `demo-phev-suv` | PHEV | SUV | Hybrid flow plus charging; EV and fuel range shown separately |

Body type, door count, seat count, steering side and optional equipment are package data. All six can use the same placeholder or approved model until each client supplies its own GLB. Every specification value carries `provenance: "demo"`.

## 10. Dependency and licence risks

See `docs/licence-inventory.md`. The main risks are:
- The GLB (above).
- Tesla trade dress in the UI. The plan is an original layout and no Tesla assets.
- OSM / OpenFreeMap attribution and OSRM fair use.
- YouTube and Spotify branding rules.
- Speech-model licences: check each whisper/sherpa model file.
- Hindi offline TTS availability on the head unit.

## 11. Test and device requirements

What this cloud container can do (measured):
- Java 21 and Gradle 8.14 are present.
- The Android SDK is not installed, but `dl.google.com` and Maven are reachable, so in P01 I can install the SDK, build the APK, and run JVM and Robolectric/Roborazzi screenshot tests at 1920×720.
- **No `/dev/kvm`, so no emulator here.** On-device and AAOS-emulator checks must run on your hardware.

What I need from you:
- **Target head unit details:** AAOS version, GMS present or not, SoC, RAM, display density, WebView version, microphone hardware, LHD or RHD.
- An AAOS emulator image (API 33/34) with a 1920×720 AVD, for on-device checks.
- Test speakers for Indian English, Hindi and Hinglish, and cabin-noise recordings, for the voice benchmarks in P04.

## 12. Roadmap and gates

Phases follow §17 exactly, with the demo slice built first inside each phase.

| Phase | Demo-slice focus | Gate |
|---|---|---|
| P01 | Compose shell at 1920×720: status bar, vehicle pane, dock, app registry and launcher, settings skeleton, design tokens, dark/light, LHD/RHD | Debug APK builds. Screenshot tests pass at 1920×720, 1280×720 and 1024×600. No dead links presented as finished apps. |
| P02 | Package schema, capability engine, six seed profiles, Studio profile list and activation | Each profile shows only its own pages. A bad import is rejected and the previous profile kept. |
| P03 | WebView renderer, door/bonnet/boot/lights/wheels bindings, climate/seat/ambient/window simulation and 2D indicators | Bindings validated. Missing parts disclosed. FPS measured on target device. |
| P04 | Voice: text input → NLU → dialogue → dispatcher first, then whisper.cpp / KWS / TTS; workbook mapping and CNG intents | Every workbook row has a disposition. Language tests pass. Offline voice works in airplane mode. |
| P05 | Navigation, local media, radio, YouTube, Spotify, phone, messages, calendar | Provider states are truthful. Your voice journeys (§6) work end to end. |
| P06–P09 | Energy, maintenance, profiles/roles, scenario studio, performance and release | As in §17 |

Each phase ends with a report in `docs/phase-reports/`: commands run, results, screenshots and open items. I then stop for approval.

## 13. Decisions needed from you

- **D1. 3D model licence.** Approve buying or commissioning a commercially licensed, articulated generic model for client demos, and keep the Model Y file for internal development only. Or show written permission from the author covering commercial use.
- **D2. Target hardware.** Exact head unit or emulator details (see §11), and the demo city for maps and offline tiles.
- **D3. Reading incoming WhatsApp/Telegram messages.** Real messages reach the head unit only if the app is installed there. In that case, with your approval, VEGA reads them through Android's notification-listener access, which the user grants explicitly. Otherwise, should VEGA use a demo inbox that is visibly labelled "Demo"? The master prompt forbids presenting simulated messages as real WhatsApp messages.
- **D4. Calls.** Choose one: (a) hand off to the system dialer, where the user taps call, or (b) place the call directly after VEGA's voice confirmation, which needs the `CALL_PHONE` permission.
- **D5. Online conversational AI.** Keep only offline small talk (free, the default)? Or allow an opt-in online LLM for open conversation? The LLM costs money, needs an API key, and never controls the car directly.
- **D6. YouTube search.** A free YouTube Data API key (Google Cloud project, daily quota) enables "play X on YouTube" inside the app. Without it, VEGA hands off to the YouTube app if installed.
- **D7. Google Maps.** It isn't free in-app. Accept MapLibre with OpenFreeMap in-app plus handoff to Google Maps? Or provide a billed Maps key?
- **D8. Phase pacing.** One phase per approval, or authorise P01–P03 in one run with the same gates and reports?
- **D9. Brand.** VEGA name, logo and accent colour. Or use the master prompt's tokens: accent `#64B6D9` on graphite.
