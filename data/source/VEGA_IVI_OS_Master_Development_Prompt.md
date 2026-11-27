# VEGA | Automotive IVI Experience Platform
## Master engineering and implementation prompt

**Revision:** 1.0 • 28 November 2026  
**Audience:** Cursor / coding agent / software engineering team  
**Target:** A single Android application that looks and behaves like a complete vehicle infotainment OS, running on phones, tablets and compatible Android IVI head units.  
**Product name:** VEGA. Use original branding throughout.  
**Companion input:** `VEGA_Multilingual_Vehicle_Voice_Command_Catalogue.xlsx` (provide this file to the coding agent alongside this prompt).  

---

# START OF IMPLEMENTATION PROMPT

You are the lead automotive HMI architect, Android engineer, 3D graphics engineer, offline speech engineer, QA lead and product designer responsible for developing VEGA. Build a cohesive production-quality demonstration application, not a collection of disconnected mock screens. The end result must convincingly resemble a complete in-vehicle operating environment while being installable as a normal Android application. The design reference is Tesla's modern infotainment experience, but the product, layout details, visual assets, code and branding must be original.

## 1. Product vision and scope

Create one application containing a cockpit shell, application launcher, media, navigation, communication, vehicle controls, a configurable vehicle digital twin, a multilingual offline voice assistant, energy management, maintenance, diagnostics, personalization, security modes and a separate protected master configuration studio. VEGA is the core differentiator and must be present across the shell, not buried as an isolated chat app.

The application shall support the following demonstration profiles without code changes: BEV (electric), petrol, diesel, CNG (dedicated or bi-fuel), HEV (non-plug-in hybrid) and PHEV (plug-in hybrid). Allow future profiles and capability extensions. A customer demonstration must be switchable by importing a vehicle package containing its GLB model, semantic bindings, capabilities, vehicle specifications, user-manual content, and initial state. The visible apps, gauges, menus, commands, warning symbols and data must follow that package automatically. Provide one built-in, clearly fictional example per powertrain and at least one genuinely articulated, legally redistributable reference car, or require an approved user-supplied asset if none is available. Do not falsely advertise an animated car before its mesh bindings have passed validation.

This application is NOT a replacement for Android, a real Tesla operating system, a certified instrument cluster, an autonomous driving system, or a vehicle ECU. It is an app-hosted OS-like UX. The Android version on the host remains in control of permissions, security, task management and platform-wide settings. On a phone, demo controls govern a simulated vehicle, not the phone's actual motion. On an IVI installation, do not claim to override OEM UX restrictions or drive any real actuator. Only future authorized OEM integration can enable selected physical functions, after a separate safety/security process. Do not implement a raw CAN transmission console or LLM-generated CAN frames.

### 1.1 Deliverable rules

- Inspect the existing repository first. Preserve the current VEGA STT, NLU, TTS, wake word, UI, backends and simulator components if functional. Identify which pieces are native, web, Flutter, React Native or another framework. Never initiate an unsolicited rewrite or delete existing features. Record all discovered gaps and legacy incompatibilities.
- Establish a dependency, asset, model-weight and licence inventory. Prefer permissive open-source dependencies; external proprietary SDKs explicitly requested by the product owner (Google Maps, Spotify etc.) may be used through compliant adapters only. Do not copy Tesla code, logos, screenshots, distinctive proprietary assets, vehicle models, sounds or exact screen compositions. Verify commercial redistribution rights separately from source-code licences. If an asset is unavailable, use a neutral original placeholder with a visible development status and a replacement plan; no fake final implementation.
- Keep all core workflows operational without internet after initial installation of assets/voice models. Connected content is an enhancement; never claim online services work offline. No compulsory sign-in for core simulation. No mandatory server for local demos.
- Build in ordered phases, with acceptance gates. Before changing major architecture or installing restrictive dependencies, present the approach and tradeoffs for approval. After each phase inspect code and UX, run all relevant tests, fix defects, and report evidence. Never silently auto-start a subsequent phase. If explicitly authorized to complete several phases in one run, retain the same gates.
- Every visible action must have a state transition, supported provider integration, honest unavailable state or explicit simulation result. No inert controls, invented telemetry, fabricated appointments, fake contact messages, fabricated provider catalogue or false success toasts.
- Record all assumptions in `docs/assumptions.md`; distinguish confirmed requirements, assumptions, proposed targets, actual measurements and TBD OEM/provider constraints. Do not invent hardware limits or customer specifications.

## 2. Experience reference and differentiation

Use Tesla's published Model Y owner manual, touchscreen overview, voice command documentation, driver profiles, media and entertainment as functional reference [R01–R07]. Model X powered body features are optional capability examples, not default on every model. Tesla native phone/calendar/media apps and selected streaming services are useful reference patterns. WhatsApp, Telegram, Google Maps, CNG support, local maintenance vault, demonstration studio and offline multilingual control are VEGA product requirements, not claims of stock Tesla functionality. Service availability in Tesla varies with region, hardware and firmware. Do not market this as an exact Tesla feature clone.

The VEGA experience must stand out through a vehicle-aware assistant, visual confirmation of physical actions, multi-powertrain profiles, contextual service help, offline demos, role-based privacy, accessible HMI and a reproducible scenario engine. Avoid unnecessary sci-fi decoration. The user should perceive a mature automotive product, not a generated dashboard template.

## 3. Design system and shell

### 3.1 Visual language (mandatory)

Use a restrained graphite/neutral design with optional warm white day mode, realistic studio-lit vehicle assets, clean typography, restrained teal or blue accent, amber for caution, red only for critical warnings and green only for confirmed status. No gratuitous gradients, purple glowing cards, oversized promotional headlines, glass panels everywhere, floating cards for every setting, decorative metrics or repeated labels. Do not use generic AI artwork for functional UI. Prefer solid surfaces, readable values, subtle separators, clean consistent icons, progressive disclosure and generous spacing.

Proposed design tokens (adjust for actual hardware during testing): dark background #101216, surface #181C21, raised #232830, text #F1F3F5, secondary #ADB5BD, accent #64B6D9, warning #E6AD52, error #E56B70; light background #F1F3F5, surface #FFFFFF, text #20242A. Test contrast for all combinations. Use a system typeface or legally redistributable Inter/Noto Sans and Noto Sans Devanagari; maintain tabular numerals for telemetry. Use an 8 dp spacing grid, 48 dp minimum touch targets (prefer 56–64 dp for frequent IVI actions), text scaling, semantic labels and accessible focus order. Do not use color alone to indicate state. Support right- and left-hand drive layouts and localized text expansion.

### 3.2 Responsive cockpit

Design landscape first for approximately 1280×720 and 1920×1080 reference canvases; test 1024×600 and physical display density. Adapt to portrait phone (360–430 dp width) with vertically stacked panes, not a shrunken landscape screen. Respect display cutouts, system bars, keyboard, safe insets, rotation and resizing. Support tablet, phone, landscape IVI, and optional secondary screen preview within the app. Screen dimensions are test targets, not prescribed device specifications.

Landscape layout: top slim status bar, driver-side compact vehicle/status pane, central content stage (map by default when available, otherwise digital twin or useful home), contextual right sheet where space permits, persistent bottom dock with critical shortcuts. In portrait, use a compact vehicle status header, main content, bottom sheet for contextual controls and a scrollable/reflowing app launcher. The main view must never hide critical simulated warnings behind media or voice overlays. Do not mimic Tesla pixels; use these interaction principles in an original layout.

```
LANDSCAPE / illustrative information architecture
┌───────────────────────────────────────────────────────────────────────────┐
│ VEGA   Profile • Park   Connectivity           Alerts    12:45 PM          │
├───────────────────────┬───────────────────────────────────────────────────┤
│ Vehicle status        │ Main workspace                                    │
│ P  /  0 km/h          │ Maps | Digital twin | App | Context sheet          │
│ SOC or fuel + range   │                                                   │
│ 3D quick view         │ Focused information, not dashboard card clutter   │
│ Essential alerts      │                                                   │
├───────────────────────┴───────────────────────────────────────────────────┤
│ Car   Apps   Map    Climate L/R   VEGA mic   Now playing   Phone   Settings│
└───────────────────────────────────────────────────────────────────────────┘
```

Dock is configurable except fixed access to Home, Vehicle, VEGA, safety notifications and climate when equipped. Driver-side actions remain accessible. Show microphone privacy state, connectivity mode, selected profile, time, gear and simulation/live state. Avoid a false speed reading on a real vehicle; absent trustworthy data display `—` and unavailable. Use distinct visible `DEMO / SIMULATED` state and non-intrusive presentation mode that never conceals the source of simulated telemetry. Use standard back behavior, task restoration, search, app switching, recent apps and app-specific exit. External launches should return to the previous VEGA screen when the user returns; do not promise embedding or forced task switching on every device.

### 3.3 Navigation hierarchy

- Home / cockpit; full vehicle view; All apps launcher; global search; notification center; quick controls; assistant overlay; persistent media mini-player.
- Apps: Navigation, Phone, Contacts, Messages, WhatsApp, Telegram, Music, YouTube Music, Spotify, Radio, Video/YouTube, Netflix, Calendar, Notes/Tasks, Vehicle, Climate, Seats, Lighting, Energy/Fuel, Trips, Cameras/Parking, Safety & Security, Driver Profiles, Maintenance, Diagnostics, Owner's Manual, Files, Browser, Modes/Routines, Entertainment, Connectivity, Software/About, VEGA, System Settings. Some are grouped app pages, provider shortcuts or conditional apps rather than standalone installable Android apps. App registry controls visibility; do not imply every provider has an embedded full client.
- System Settings: customer-facing UI/preferences, connectivity, sound, security, profiles, voice and per-app preferences. Vehicle control settings within Vehicle/Climate/Energy are normal user settings.
- Master Studio: separate PIN/role-protected admin entry from About or a deliberate demo-admin shortcut; only when parked, with recent reauthentication for destructive changes. This is NOT ordinary settings and must not be accessible to guest or valet.
- Each page has a defined loading, empty, content, offline, permission denied, unavailable, error and retry state where applicable. Use real navigation, scroll preservation, accessibility and consistency across apps.

### 3.4 VEGA visual state

Small persistent mic button with a quiet idle ring. When activated, a compact bottom sheet or side overlay shows real transcription and contextual prompts while leaving the affected vehicle or app visible. Visual states: idle, wake detected, listening, endpointing, interpreting, clarifying, confirmation, executing, speaking, completed, rejected, timed out, offline/mic denied. Audio-reactive waveform must derive from actual audio RMS or playback state; no fake animation claiming audio capture. Offer stop/cancel, mute, push-to-talk, retry, text input, manual alternative and response captions. Show actionable status only after feedback. Respect reduced motion, no distracting repetitive motion while driving, no animated logo splash longer than necessary. Original design inspired by conversational assistant UX [R06–R07], not copied Grok personalities or artwork.

## 4. Architectural approach

### 4.1 Platform selection

First audit the repository and propose the least-disruptive integration. If greenfield, default to Kotlin + Jetpack Compose (single Activity, modular feature packages, Navigation Compose, Coroutines/Flow, Room, DataStore, Android Keystore, Media3, WorkManager), with a local Three.js/TypeScript vehicle scene hosted in a hardened WebView or native glTF renderer (evaluate Filament for sustained rendering). Existing React/React Native/Flutter stacks may be retained if performance, permissions, native bridge and offline requirements are satisfied. Do not introduce Compose and a full separate React UI for the same screen; use one shell and a bounded renderer. Pin verified compatible versions, choose min/target SDK according to actual devices and current distribution requirements, not arbitrary version guesses. ARM64-first; test x86_64 emulator if used. Do not make an internet-hosted web page the sole application.

### 4.2 Layers

```
Android host (permissions, lifecycle, media/audio, intents, storage)
  └─ Cockpit shell + app registry + responsive navigation
       ├─ Native/local feature apps + provider gateways
       ├─ VEGA voice pipeline + text fallback
       ├─ Vehicle state / capabilities / preferences / scenario flows
       └─ Command dispatcher → safety policy → vehicle adapter
                                     ├─ Simulator (default)
                                     ├─ Replay adapter (read-only)
                                     └─ OEM adapter contract (future, disabled)
                            ← typed feedback events ← adapter
                                     ↓
                 Digital twin / UI / telemetry / audio / audit log
```

Create a single authoritative observable vehicle state. Touch, voice, routines, scenario runner and tests dispatch the same typed commands, with source, profile ID, actor, timestamps, command ID, desired value, unit and target. A policy service validates capability, authorization, bounds, safety and provider readiness for each action. Acknowledged means accepted, not completed. A physical or simulated actual state is updated from adapter feedback, never from optimistic UI or speech alone. UI may display a pending target separately. The renderer consumes state snapshots/deltas and emits animation feedback; domain simulation must not depend on frame rate or WebView visibility. Coalesce high-rate telemetry, deliver discrete events reliably, cancel stale commands and reject events from an old vehicle session.

Separate app/system preferences, per-driver preferences, immutable vehicle specs, mutable simulation state, provider account state, scenario state, and service history. Use stable IDs; no duplicated UI sources of truth. Define capability predicates for navigation, feature visibility, command routing and defaults. Feature toggles cannot bypass safety policy. VSS-inspired canonical signal paths [R19], with project-specific extensions explicitly namespaced and documented. No unverified claims of VSS compliance. All quantities typed; percentages define semantics (window 0 closed/100 fully open); °C, km/h, kPa, L, kg, kWh, kW, A, V, Nm, rpm as appropriate; conversions are presentation-only.

### 4.3 Command contract example (illustrative, not an actual ECU API)

```json
{
  "schemaVersion": 1,
  "commandId": "cmd-uuid",
  "vehicleSessionId": "session-uuid",
  "actorId": "driver-local",
  "source": "voice",
  "intent": "body.door.open",
  "target": "door.frontPassenger",
  "args": {"positionPct": 100},
  "issuedAt": "2026-11-28T12:00:00Z"
}
```

Result states: accepted, inProgress, completed, partiallyCompleted, canceled, rejected, unsupported, failed, timedOut. Include actual state, unit, source, freshness, reason code, per-target results for groups and recoverability. Use correlation IDs. For ambiguous target, ask before dispatch. For partial multi-command success, announce each failure, not blanket success. Stop commands must interrupt cancelable movements; reversal starts at actual current position. On timeout never replay non-idempotent or safety-sensitive actions automatically. Distinguish desired/observed state. Use monotonic timing for simulation and wall time for displayed logs.

## 5. Master Studio / configurable vehicle platform

This is a central product feature. A demo operator must be able to prepare a vehicle once and reuse it offline, without modifying the application source or recompiling the APK. Provide a guided workflow, not a text box for arbitrary JSON only.

### 5.1 Studio workflow

1. Create, duplicate, import, rename, archive, export, validate and activate profiles. Prevent deletion of the active/default profile without replacement; keep rollback snapshots.
2. Select powertrain and body type; configure driver side, seat count, number/type of doors/windows, dimensions, model year, units, market, optional equipment and availability of each actuator. Set customer-facing name and original logo only if rights are documented.
3. Import GLB via Storage Access Framework (SAF), optionally import an entire `.vegavehicle.zip` package. Preview, inspect hierarchy/materials/animation clips, bounds, dimensions, scaling, texture sizes, triangle counts, pivots and model licensing. Reject invalid files with diagnostics. Require approval before use; no executable scripts in packages.
4. Bind semantic IDs (door, glass, seat, wiper, flap, material, camera, HVAC anchor) to nodes/meshes/clips; preview each action; configure axes, local vs world coordinates, neutral pose, closed/open positions, travel duration, limits and ease curve. Support a mapping wizard with search, highlight, test open/close, missing node warnings, camera framing, and export. Keep data mappings separate from renderer code. Do not assume arbitrary GLBs contain moving parts.
5. Import/edit powertrain specs, display units, supported signal definitions, state defaults, simulation limits and rates, warning catalogue, maintenance schedule, manuals and service contacts. Distinguish known values from missing values; require provenance for real specs. Allow fictional demo values with explicit provenance `demo`.
6. Configure app availability and provider choices (e.g., Google Maps preferred; local navigation fallback; Spotify/YouTube Music; messaging), dock defaults, theme, allowed languages, demo accounts and no-network mode. Never package third-party credentials. Integration policies cannot be relaxed by a profile.
7. Configure demo scenario library, initial signal states, fault injections, clock mode, reset behavior and demo personas. Allow client-specific enabled features but retain a visible source badge and safety gates. Disable external side effects in scripted scenarios by default.
8. Run validation report: JSON schema, required capabilities, animation bindings, file hashes, import limits, unsupported model formats, camera anchors, manual references, conflicting settings, safe state, applicable voice commands, powertrain-specific pages, missing assets, offline readiness. Preview portrait and landscape. Activation is atomic, parked-only, cancels pending actions, unloads prior model, loads state and rules, removes stale pages, swaps app availability, clears dialogue context, isolates logs and restores safe home route. On failure retain previous profile.
9. Export a portable, versioned package (excluding personal/account data and secrets). Allow restore/import on another supported device without network. Provide migrations and a manifest diff for upgrades.

### 5.2 Package layout

```text
customer-vehicle.vegavehicle.zip
├── manifest.json                 # ID, schema version, display name, hashes, licence
├── vehicle.json                  # metadata, vehicle class, powertrain, units
├── capabilities.json             # feature flags, zone counts, actuator types
├── specs.json                    # rated data + source/provenance; null if unknown
├── limits.json                   # demo limits or verified OEM constraints
├── signals.json                  # typed paths, ranges, unit, update behavior
├── initial-state.json            # safe default values
├── model/
│   ├── vehicle.glb
│   ├── bindings.json             # semantic ID to mesh/clip/material + transform
│   ├── cameras.json
│   └── preview.webp              # optional approved preview
├── content/
│   ├── manuals/                  # local authored/licensed documents and index
│   ├── warning-catalogue.json
│   ├── maintenance-plan.json
│   └── service-contacts.json     # verified or fictional demo contacts
├── experience/
│   ├── apps.json                 # allowed app IDs, dock presets
│   ├── theme.json
│   ├── command-overrides.json    # additive aliases, no policy overrides
│   └── scenarios.json
└── LICENSES.txt
```

Use a strict schema version, checksum verification, file-size and unpacked-size ceilings, entry count limits, MIME/magic validation and safe paths. Prevent zip-slip, zip bombs, path traversal, external file references, arbitrary code execution, unsafe URLs, malformed asset denial-of-service and WebView injection. Accept GLB 2.0 with supported extensions only; handle Draco/Meshopt/KTX2 locally if required. Keep imports in staging, validate and atomically commit. Use internal storage and allow user-mediated export, not broad storage permissions.

### 5.3 Example manifest + capability declaration

The following is illustrative fictional configuration; values must be edited in Master Studio and not treated as production vehicle limits.

```json
{
  "schemaVersion": 1,
  "id": "demo-bev-suv",
  "revision": 1,
  "displayName": "VEGA E-SUV Demo",
  "powertrain": {"kind": "BEV", "fuelTypes": [], "plugIn": true},
  "steeringSide": "RHD",
  "seatCount": 5,
  "capabilities": {
    "doors": {"frontLeft":"manual","frontRight":"manual","rearLeft":"manual","rearRight":"manual"},
    "powerWindows": ["frontLeft","frontRight","rearLeft","rearRight"],
    "powerTailgate": true,
    "frunk": true,
    "chargePort": true,
    "fuelLid": false,
    "cngFillPort": false,
    "sunroof": false,
    "climateZones": ["frontLeft","frontRight"],
    "seatHeatingZones": ["frontLeft","frontRight"],
    "seatVentilationZones": [],
    "ambientLightingZones": ["dash","doors"],
    "rearWiper": true,
    "cameras": ["rear"],
    "radioHardware": false,
    "telemetrySource": "SIMULATION"
  },
  "assets": {"model": "model/vehicle.glb", "bindings": "model/bindings.json"},
  "provenance": "fictional demonstration profile"
}
```

Example binding entry (illustrative only; imported node names must be verified):

```json
{
  "semanticId": "door.frontLeft",
  "node": "door_FL",
  "motion": {"type":"rotation", "space":"local", "axis":[0,1,0], "closedDeg":0, "openDeg":65, "durationMs":900},
  "cameraAnchor":"frontLeftDoor",
  "simulationOnly":true
}
```

Manual doors may be animated for demo purposes only, labeled `simulated manual-door movement`; physical control would be unsupported. Door lock/latch/panel angle are separate signals. Store each seat axis and window glass independently. Map left/right to driver/passenger using profile steering side, not hardcoded assumptions.

### 5.4 Powertrain-dependent behavior

| Capability | BEV | Petrol | Diesel | CNG | HEV | PHEV |
|---|---|---|---|---|---|---|
| HV battery SOC and energy | Yes | No | No | No unless hybrid | Yes | Yes |
| Plug-in charging screen | Yes | No | No | No unless plug-in hybrid | No | Yes |
| Liquid fuel level/range | No | Yes | Yes | Bi-fuel only | If liquid-fueled | If liquid-fueled |
| Gas storage / CNG fill | No | No | No | Yes | If CNG-equipped | If CNG-equipped |
| ICE tachometer, engine thermal data | No | Yes | Yes | Yes | Yes when equipped | Yes when equipped |
| DPF / SCR / AdBlue | No | No unless relevant equipment | If equipped | No unless relevant equipment | If equipped | If equipped |
| Energy flow engine/motor/battery | Motor/battery | Engine | Engine | Engine/gas | Yes | Yes |
| Regeneration | If supported | No unless relevant electrification | No unless relevant electrification | If supported | If supported | If supported |
| Drive/EV/hold modes | If supported | If supported | If supported | If supported | If supported | If supported |

This is a capability-driven illustrative matrix, not a universal hardware claim. A BEV may have a low-voltage battery but it is not fuel. Mild hybrids are an extension via capability flags; no fake plug-in UI for HEV. CNG-only profiles must not show petrol data; bi-fuel shows both with current fuel source, individual ranges and combined range only if a defined model exists. Gas pressure, mass/quantity and percentage are separate quantities, and pressure is not a direct fuel-percentage measurement without an appropriate model. No real fuel-system actuation. No user-triggered real DPF regeneration. Unknown or unsupported values show unavailable, not zero. Existing workbook does not contain CNG, so add CNG-specific intents with applicability tests and translations.

## 6. Digital twin and simulation contract

Use an original legally reusable detailed vehicle model, or import a customer-provided model. GLB assets must include a manifest of objects, correct pivots, normal maps/textures where appropriate, separated glass and independent moving pieces. Maintain a model validation checklist and minimum fallback view. Three.js glTFLoader/AnimationMixer [R20] or native renderer. A WebView bridge uses a versioned allowlisted JSON message protocol, local bundled origin, no arbitrary evaluation of voice text, no untrusted page access to native interfaces, content security policy, and session/request IDs. Render locally with no external CDN assets. Never mix third-party browser pages with the privileged renderer bridge.

Animation design: exterior orbit, front/rear/side/top, interior driver/passenger/rear, cutaway battery/powertrain where supplied, component close-ups; double-tap reset, pinch zoom, drag orbit and optional auto-focus toggle. Automatic focus moves only when appropriate and yields to manual interaction. Reduced motion uses instant state changes or short fades. Use configured animation travel times, local axes and interpolated state; no invented degree values for actual models. Powered sliding, swing and falcon-style motion use the selected rig, not a generic hinge. All-group actions execute supported targets independently. Simulated lock state changes indicators without swinging doors. Transparent glass must remain attached to parent door; window travel stays within geometry. Mirror fold and glass aim independent. Trunk/frunk/sunroof/fuel door/charge flap use model-specific axes. Keep wheels, body lights, brake lights, turn signals and wiper arcs separate. Wipers cycle based on mode and stop at park; washers show timed particles; no rain/weather system required. Headlamps/DRLs/turn signals use emissive meshes plus limited light effects, no expensive real-time shadows for every lamp.

Interior: seat rail translation, height, tilt, recline, lumbar, headrest only when bound; per-zone heating/ventilation visualized by restrained heat/air glyphs; steering position and heating; climate airflow streams anchored to each vent with strength and direction, hot/cold visualization distinguished from actual temperature; configurable ambient emissive materials with zone, brightness and color; read lamps, cabin lamps; mirror position. Use simple particles or shader paths; explicitly not CFD. Energy: animated flow arrows engine↔motor↔battery↔wheels where supplied; no fabricated detailed physical model. Show numerical data from simulation state with freshness/source. Fuel and SOC evolution use deterministic scenario rates and clamp bounds; never imply real range prediction accuracy. Simulated cluster gear/speed may be controlled by demo scenario, not by voice-controlled real acceleration.

Performance: LODs, texture compression (KTX2 where appropriate), instancing, frustum culling, dispose textures/materials on profile switch, cap particles, adapt resolution and shadows by frame time, pause renderer when off-screen. Start with original low/medium/high asset budgets, validate on device before advertising; suggested mobile initial budget ≤150k visible triangles, ≤2k per typical texture dimension, 30 FPS target (not guarantees). Benchmark memory while STT runs; separate high-frequency render loop and speech workers. Persist pose/state independent of scene. Test import and resize context-loss recovery; provide static fallback if GPU fails. No forced remote uploads of GLB or customer manuals.

## 7. Offline multilingual VEGA engine

Use existing implementation first. Read the supplied workbook programmatically; the `Command Catalogue` sheet has a header at row 4, 587 unique VG IDs (VG-0001 through VG-0587), 17 domains and 3 language columns with two examples each (3,522 example phrases). Preserve original IDs, actions, clarification, safety and priority. The workbook covers BEV/petrol/diesel/HEV/PHEV; extend applicability and create new IDs for CNG and added infotainment apps. Do not overwrite source workbook; generate a versioned JSON command registry and import report, de-duplicate true semantic aliases while retaining traceability. Map all proposed intent keys to canonical executable intents; report unresolved mappings, unsupported capability and unimplemented handler. Do not invent a total before import. Hundreds of intents can produce thousands of phrases through parameterization; do not count each synonym as a different function.

Suggested speech pipeline: microphone permission → push-to-talk or user-enabled wake word `Hey VEGA` → VAD → on-device STT → script normalization (Hindi Devanagari and Roman Hindi, numbers, units, names) → multilingual NLU → dialogue manager → safety/permission policy → command dispatcher → actual feedback → localized response → offline TTS. Use existing wake/STT first; benchmark whisper.cpp multilingual Base Q5_1 (~57 MiB model file) vs Tiny Q5_1 (~31 MiB) and a legally usable Hindi/Hinglish model on target hardware [R21–R23]. Model file size is not runtime memory. No English-only `.en` model for Hindi. Wake-word option via sherpa-onnx KWS or existing solution; custom wake phrase training/threshold testing required. Silero VAD or existing VAD. Use a single audio capture pipeline with sample-rate conversion as required; audio focus, echo cancellation/noise suppression when available, wake suppression while TTS speaks except deliberately tested barge-in. No unconditional background microphone; adhere to Android microphone permission and foreground-service restrictions, privacy indicator, lifecycle and visible user opt-in. If platform cannot keep wake detection alive, fall back to visible push-to-talk. No wake promises while device sleeps or OS forbids capture. Core voice available after local model installation, with text/manual fallback. Offline TTS voice packs must be tested for actual offline English and Hindi playback; if unavailable report that fact. Hinglish pronunciation and script fallback tested separately.

NLU: deterministic domain grammars, slot extraction, synonyms, fuzzy matching with confidence and negation handling, ordinal numbers, percentages, absolute vs relative movement, language mixing, contact disambiguation, device side resolution, action grouping, timed actions, safe cancellation, multi-turn slot filling, context expiration and profile-bound context. Do not equate speaker's side with driver's side unless explicitly established; ask. Optional embeddings or small local LLM only after baseline benchmark; never let LLM call adapters directly. Use allowlisted structured intents and validate output as untrusted. Online conversational knowledge is opt-in and separate; do not promise an offline general Grok equivalent. Ground owner-manual assistant in imported local document passages with section/page/source; no diagnosis from unsupported signal or fabricated manual.

Example dialogue: “Hey VEGA, window neeche karo” → “Which window?” → “Front passenger, aadha” → target position 50% open → execution pending → feedback “Front passenger window is halfway open.” If profile has no powered window, clearly explain unsupported or simulator-only. “Close all doors and set AC to 22” → check each target, explicit simulation for manual panels, climate target validated, report partial success. “Play my local playlist” works offline; “Play Spotify” routes to configured provider, with account/network availability disclosed. “Send Rahul a WhatsApp message” asks contact/content, previews exact recipient and text, opens supported composer for final confirmation; no fake sent status. “What is AdBlue level?” must return unsupported in petrol or a diesel without SCR; CNG-specific query returns gas quantity/pressure only if provided. “I am cold” asks whether to increase cabin temp or turn on seat heat if available. “Stop” cancels the active relevant action or clarifies if multiple exist.

Add a command explorer/search accessible in parked mode: locale, domain, examples, applicable profiles, capability status, result preview, trace ID and supported/unavailable explanation. Provide history with accepted/blocked/timed-out/success results and per-user privacy controls. Raw audio recording off by default; transcript retention opt-in and deletable. Benchmark full 587-row catalogue, CNG extensions, negation, ambiguity, numbers, contact names, Indian accents, cabin noise, interrupted audio and offline fallback. Measure intent accuracy separately from WER; no unsupported guarantee of mixed language accuracy.

## 8. Third-party apps: integration and offline truth table

One APK is the VEGA shell, not a container that embeds arbitrary installed APKs. All apps have a first-class registry card and coherent navigation; some are native VEGA apps, some are licensed SDK content, some launch the installed provider or browser. Clearly indicate external launch when appropriate. Use documented intents/deep links, package visibility queries for specifically supported apps, safe URL handling, permissions and user consent. No screen scraping, unofficial private APIs, automation of another app's UI, credential collection, unlicensed media proxy, ad bypass, reverse engineering DRM or misleading fake login. No hidden notification access, contact upload, call log/SMS permissions or broad package visibility unless explicitly justified and approved. If a real integration isn't available, provide a useful clearly marked local demo or configuration state, never a fake provider UI with fabricated user content.

| Service | Preferred implementation | Offline and failure handling |
|---|---|---|
| Google Maps | Maps SDK or Navigation SDK (in-app if authorized); alternatively official Maps intent/URL for navigation. Restricted API keys, billing/account, attribution. Choose SDK based on use case, not both unnecessarily. [R08–R10] | Google Navigation SDK is not a general offline-navigation engine. Do not claim offline routing. Provide optional original demo route replay or separate MapLibre + licensed offline region data/route engine; label provider and simulated route. Installed Google Maps may offer its own downloaded map behavior, not guaranteed by VEGA. |
| Phone/Contacts/SMS | Local demo contacts and calls; opt-in contact selection/provider; ACTION_DIAL and ACTION_SENDTO composer; calendar insert intent; only approved telephony role/permission integration beyond this. [R11] | Real calls/SMS require telephony capability/service, not Wi-Fi internet necessarily. Demo records are isolated; contact absence clearly shown. Never claim real call connected or message sent from intent launch. |
| WhatsApp | Official click-to-chat/deep link or Android share intent where supported; selected recipient and confirmation. [R12] | Network, installed app/account required for real delivery; no personal inbox or read status unless legitimately authorized. Offline demo clearly labeled, no fake incoming provider messages. |
| Telegram | Documented t.me/tg links or share flow; full client only if separately approved and compliant. [R13] | Internet/account required; no unrestricted history access; launch/unavailable state; no fake sent receipts. |
| Spotify | App Remote where eligible and authorized, with installed Spotify app; otherwise supported deep link. Respect account, market and SDK restrictions. [R14] | Local music fallback; provider-managed offline downloads are not VEGA's library. No audio extraction or guaranteed premium content. |
| YouTube Music | Supported installed-app/deep link launch; use authorized provider APIs only when verified. | No unofficial background audio extraction or download. App/account/network dependent; local audio fallback. |
| Local music | Android Media3 + MediaSession, user-granted SAF/MediaStore files, playback focus, queue and local metadata. [R15] | Fully local after import; handle missing URI, revoked access and unsupported codec. |
| Radio | Simulated FM/AM tuner with labeled station fixtures; real internet radio streams from licensed/authorized URLs; OEM radio hardware adapter only if exposed. | Phone generally cannot be assumed to expose FM/AM/DAB tuner. Online streams require network; offline local sample audio distinctly labeled. |
| YouTube video | Official embed where permitted or external app/browser link, only while parked; use authorized embed and branding rules [R16–R17]. | No stream extraction, cache bypass, forced background playback or DRM workarounds. Missing network/account state; optional local video. |
| Netflix | Parked-only launch of installed official app or supported external website; no assumed embedded Netflix SDK. | Subscription, region, DRM and supported device required. No cloned catalogue or unlicensed playback. If unavailable show why. Do not claim control of external video after launch; restrict external launch on actual head unit to host-certified distraction enforcement. |
| Calendar | Native offline events/reminders, optional permission-based system calendar read/insert and external calendar link. | Local events work offline. Sync depends on account/provider; show last sync and error status. |
| Browser | Restricted parked-only browser handoff or isolated safe browser surface. No privileged renderer bridge. | Show cached local VEGA documents only, no fake web results. |

Use provider state enum: local, demo, connected, externalLaunch, signInRequired, unavailable, offline, restricted, error. Report actual capabilities per provider, not blanket connectivity. External actions (send, call, appointment booking, payments, sharing, cloud uploads) require user confirmation or final approval in official app. Scenario scripts never trigger real external actions. Streaming catalogue/availability and API terms must be revalidated at implementation time. No paid SDK integration without explicit approval of cost, terms and credentials plan.

## 9. Normal settings (customer-facing)

Settings is a searchable hierarchical app with section list, contextual controls, current values, descriptions only when useful and safe defaults. It manages VEGA preferences, not OS-wide Android changes unless an official API or settings intent permits it. Separate "Vehicle" controls from "System" preferences visually. Vehicle-specific entries are hidden or disabled with a reason according to capability, and a global search may expose why a feature is unsupported. Settings scope per key: global app/device, per driver, per vehicle profile, or per provider. Use reset-by-section with confirmation; never reset vehicle specs through ordinary settings. Master Studio remains separate.

Settings groups: Display (theme day/night/auto, brightness behavior, font scaling, reduced motion, orientation, display timeout if permitted, split layout, dock, widgets, units); Sound (media/assistant/navigation/call logical volumes where supported, mute, ducking, balance/fader only if audio hardware supports, equalizer); Language (UI English/Hindi, voice English/Hindi/Hinglish, locale, date/time formats and units); Voice (wake on/off, mic selection where exposed, input sensitivity, model downloads/selection, captions, TTS voice/speed, confirmation preferences, transcript controls); Connectivity (Wi-Fi/Bluetooth state and system settings handoff, mobile data state, paired/accessory list where permitted, provider setup); Notifications (categories, DND, quiet hours, priority, read-aloud privacy); Accounts (local profile, sign-in provider links, logout); Privacy (permission dashboard, microphone and location, personal data export/deletion, clear logs, retention); Security (app PIN, local lock, valet/guest, reauth, biometrics via platform optional); Accessibility (text scaling, focus, screen reader, captions, high contrast, reduced motion, audio feedback); Storage (asset/model sizes, local cache, import/export, downloads, diagnostics retention, storage warnings); Updates (VEGA version, release notes, signed app update via approved distribution, model package update/import and rollback, simulated vehicle OTA separated); About (licenses, source acknowledgements, app build/device info, support, Master Studio entry). Allow search by synonyms and VEGA voice action "find display settings".

## 10. Vehicle management, maintenance and diagnostics

This is a standalone local-first app with meaningful data, not a decorative service card. Vehicle identity, specifications and datasheet view from selected vehicle package, source date, unknown fields and user annotations. Support VIN only when user provides it; mask in shared reports. Maintenance scheduling by date, odometer, engine hours and manufacturer-defined conditions (whichever applicable threshold is reached); no universal fabricated intervals. For BEV include tire, cabin filter, brake fluid/coolant checks only when specified; ICE include oil/filter, air/fuel filter, belts, plugs, transmission fluid and exhaust/aftertreatment according to package; CNG cylinder inspection/certification due dates and service records from actual local requirements/manual (do not invent legal intervals), HEV/PHEV both applicable systems. User can create appointments (draft/requested/confirmed/canceled/completed), assign service provider, add notes, record odometer, attach documents, estimate vs actual cost, record warranty dates, parts list, invoice, reminders, calendar export, history filters, CSV/PDF export if implemented and verified. Never say appointment booked unless confirmed by actual provider; local appointment tracking works without network. Use fictional demo appointments explicitly marked.

Troubleshooting: read-only signal viewer, DTC list with code/source/severity/freshness/status, warning catalogue linked to local owner manual, symptom tree, snapshot, fault history, guided non-invasive checks and escalation. Differentiate simulated code vs real data. Do not claim a particular code means a failed component without evidence. Do not instruct users to disable safety systems or open high-voltage/CNG equipment. Critical warnings direct user to safe stopping and qualified service according to manual. Local document vault with search, indexed chunks, manual page references, warranty documents, service receipts and personal vehicle notes. Use safe import, encryption at rest where appropriate, explicit sharing. In actual vehicle mode no clear-DTC, calibrate, firmware flash or dangerous service command through this demo; virtual fault reset only in Master Studio and labeled. Maintain an audit log for diagnostics, scenario injections and repair history. Build a vehicle passport view: configuration, documented installed parts, service history and owner-selected export. Do not store unnecessary identifiers.

## 11. Functional feature registry

The registry contains **413 planned functional requirements across 32 groups**. Each numbered group below contains individually testable feature requirements. The count in the summary is the number of registry entries, not the number of executable voice intents. A feature can share an implementation with other groups, have multiple parameters and voice intents, or be conditional on hardware/provider access. Do not multiply counts by language or duplicate UI entry points. Implement each item or explicitly report why unavailable; use the indicated behavior as the minimum acceptance criterion. Generate a machine-readable registry with stable IDs `F01-01`, `F01-02`, etc., screen routes, capability predicate, operating state, implementation status, linked intents, tests and source. App visibility and command discovery must derive from this registry. Labels below describe product requirements, not claims about Tesla's exact catalogue.

### F01 — Cockpit and system shell
- Home workspace: restores active vehicle and most relevant pane after restart.
- Vehicle status strip: gear, speed, fuel/SOC, range, source and freshness.
- Driver-side reflow: RHD/LHD switches driver's primary controls without confusing physical FL/FR.
- App launcher: searchable, categories, installed/available indicators, configurable order.
- Dock: pin/unpin supported shortcuts and restore default layout.
- Quick controls: climate, volume, lights and access with actual state feedback.
- Split workspace: map/vehicle/media combinations at appropriate screen widths.
- Recent apps: restore local navigation state without leaking prior driver data.
- Global search: apps, settings, supported commands and local manual entries.
- Notifications: severity, time, source, acknowledged/unread and detail route.
- Screen lifecycle: back, home, rotation, resume, interrupted task recovery.
- Presentation mode: clean demo layout retaining simulated-data indicator.

### F02 — Vehicle access and body
- Door status: separate angle, latch, lock, obstruction and motion for each supported panel.
- Individual door open/close: animate mapped node and validate actual state; powered/manual semantics differ.
- Group doors: supported targets, independent feedback, partial results.
- Central lock/unlock: lock state and optional configured lighting confirmation, not door swing.
- Child lock: per applicable rear door, no unsafe override.
- Tailgate/trunk: open, close, stop, supported position presets.
- Bonnet/frunk: supported open/close animation and latch state; no invented powered actuator.
- Charge-port/fuel-lid/CNG-fill flap: only applicable profile access, separate states.
- Sunroof and shade: open/close/vent/position where supported.
- Glovebox: local authorization and supported open/close state.
- Handles and sliding/falcon-style doors: rig-defined behavior, not generic swing.
- Access status and alerts: open panel warnings, local key availability, lock confirmation.

### F03 — Windows, mirrors and visibility
- Individual windows: position 0–100%, absolute/relative motion, stop.
- All windows: group action with individual progress and partial results.
- Ventilation preset: configurable partial opening; respect anti-pinch simulation.
- Window lock: passenger-control restriction with visible state.
- Anti-pinch and obstruction: virtual stop/reverse according to configured behavior.
- Mirror fold/unfold: per-supported mirror animation.
- Mirror aiming: horizontal and vertical control with limits.
- Mirror heating: independent state with HVAC integration.
- Reverse mirror preset: apply/restore if configured in simulated reverse.
- Visibility view: visual state of relevant glass and mirrors.

### F04 — Exterior lights, wipers and signals
- Headlight modes: off/auto/low/high, capability and simulated state.
- DRL and parking lights: independent where supported.
- Fog lamps: front/rear if equipped.
- Turn signals: left/right blinking and cancel; state visualization.
- Hazards: both signals with feedback and no conflicting state.
- Welcome/follow-me-home lights: configurable duration and auto-cancel.
- Puddle and approach lamps: localized light effect if mapped.
- Headlight flash: momentary bounded simulated action.
- Front wiper modes: off/intermittent/low/high/auto and park position.
- Single wipe and washer: bounded cycle and fluid effect.
- Rear wiper/washer: only equipped models.
- Wiper service position: parked simulation; no real service actuation.
- Light show: optional parked-only original animation; cancel instantly.
- Horn and locate: simulated sound or safe authorized device audio; volume limits.

### F05 — Climate and air quality
- HVAC power and AC compressor state: distinguish requested and actual values.
- Temperature control: target per configured zone, bounded, Celsius/Fahrenheit.
- Auto/manual mode: reflect simulation controller behavior.
- Fan speed: levels or percentage, airflow intensity update.
- Dual/multi-zone sync: linked/unlinked temperatures.
- Vent direction: face/feet/windshield and modeled individual vent vectors.
- Recirculation/fresh air: explicit status and airflow indicator.
- Max cooling/heating: configured preset, reversible.
- Front/rear defrost and demist: separate controls and status.
- Rear climate: independently available zone controls.
- Cabin preconditioning: local schedule and simulated energy impact if defined.
- Cabin temperature and humidity: only valid source; ambient reading separate.
- Air quality/filter status: if sensors/data supplied; no invented readings.
- Quiet/eco climate: preset where configured, show active limits.
- Climate keep-on, camp and pet comfort: simulated with warning, battery/fuel constraints, never real-life pet safety assurance.
- Airflow visualization: anchored streams by zone/direction/strength, reduced-motion alternative.

### F06 — Seats, steering and comfort
- Driver/passenger longitudinal movement: rails with limits.
- Seat height: configured travel and actual position.
- Recline: independent backrest transform.
- Cushion tilt: only if independently bound.
- Lumbar support: configured representation and level.
- Headrest movement: only when equipped and mapped.
- Seat heating: per-zone levels and heat indicator.
- Seat ventilation: per-zone levels and airflow effect.
- Seat massage: patterns and intensity when configured.
- Rear seat folding/recline: rig-dependent, parked simulation.
- Memory presets: save/apply named seat/mirror/steering state.
- Easy entry/exit: explicit transition and restore previous position.
- Steering column position: tilt/telescope where supported.
- Heated steering wheel: level/status and no steering actuation.
- Occupancy/seatbelt visualization: simulated sensor state, not occupant detection claims.

### F07 — Cabin lighting and ambience
- Ambient power toggle: actual material state.
- Color picker: named colors/RGB presets and original swatches.
- Brightness slider: bounded and persisted per profile.
- Zone selection: dash/doors/footwell/roof or profile-defined zones.
- Reading lights: separate front/rear positions where equipped.
- Courtesy and dome lamps: automatic/manual modes if supported.
- Welcome/exit lighting: timed transition.
- Theme presets: calm, focus, ocean or custom, restrained original colors.
- VEGA feedback lighting: opt-in, non-distracting and dimmable.
- Music-reactive lighting: parked-only visualization from actual available audio features or demo sample.
- Night brightness limits: preserve visibility and privacy.

### F08 — Navigation and location
- Google Maps provider setup: configuration and availability validation.
- In-app map: authorized SDK with attribution, zoom, pan, recenter.
- Destination search: real provider or clearly labeled offline fixture search.
- Route preview: alternatives, distance, ETA and data source.
- Turn-by-turn: authorized SDK or original route replay; no fake live instructions.
- Home/work: saved locally with edit/delete and privacy masking.
- Recent/favorite places: local persistence and clear history.
- POI search: charging, fuel, CNG, parking, service, food as appropriate.
- Multi-stop route: supported provider or demo route planning.
- EV trip planning: if model and verified charger data available; otherwise illustrative estimate labeled.
- Fuel/charging stops: powertrain-specific filtering and station status provenance.
- Route cancellation and resume: actual route state and confirmation where needed.
- Voice navigation: contact/place clarification, safe destination confirmation.
- Offline map/demo: optional lawful region data or local route playback with offline label.
- Location permission: manual start point or simulated route fallback.
- Parking location: save last parked point from permitted real location or explicit simulated coordinates.

### F09 — Phone and contacts
- Dial pad: demo and authorized external dialer with mode separation.
- Contact list: fictional demo seed or permission-based contact picker.
- Favorites: local quick access and edit.
- Recent calls: local demo history; real history only with approved role/access.
- Search: contact name/number and duplicate-name clarification.
- Incoming call card: demo event or real supported callback, answer/reject only if authorized.
- Outgoing call flow: confirm recipient, launch dialer, no fabricated connected state.
- Call controls: mute/speaker/end only if adapter actually supports; demo otherwise.
- Bluetooth phone state: supported permissions and platform handoff.
- Contact privacy: mask caller information in guest/valet, clear local cache.

### F10 — Messages and communication
- Local conversation demo: clearly fictional message threads.
- SMS composer: recipient/body confirmation and approved Android intent.
- WhatsApp shortcut: official chat/share handoff, network state.
- Telegram shortcut: official chat/share handoff, network state.
- Provider availability: installed/account/network/role readiness.
- Compose by voice: preserve exact dictated text and preview.
- Read aloud: only authorized content; privacy and driver-distraction rules.
- Reply workflow: selected conversation, confirm final text, actual provider handoff.
- Notification inbox: VEGA-local events; external content only explicit legitimate access.
- Message status: draft/opened composer/confirmed by supported provider; no fabricated sent/read state.
- Clear personal data: local message drafts/history without deleting remote conversations.

### F11 — Music and audio
- Local library: import folders/files through SAF or permitted MediaStore.
- Browse songs/albums/artists: metadata, artwork fallback and search.
- Player: play/pause/seek/previous/next, actual progress.
- Queue: reorder, add/remove, play next and clear.
- Playlists: create/edit/import supported playlists, favorites.
- Shuffle/repeat: actual session mode.
- Spotify provider: App Remote/deep link and real state when supported.
- YouTube Music provider: official app/link, unavailable state when missing.
- Source switcher: local/radio/connected sources with actual active source.
- Mini-player: persistent current track and controls across app routes.
- Audio focus: pause/duck for calls/navigation/assistant, recover safely.
- Sound controls: volume, EQ, supported balance/fader, reset.
- Bluetooth audio: host-supported input/output management; no forced pairing.
- Voice media search: local library exact match and provider handoff.
- Playback recovery: resume position where legal/supported, revoked URI handling.

### F12 — Radio and podcasts
- FM/AM/DAB source selection: conditional real tuner or demo tuner.
- Frequency entry and tuning: valid region/configured band, actual station source.
- Station scan: real adapter result or labeled fixture list.
- Station presets: save/reorder/remove and tune.
- Station metadata: RDS-like display only if available; demo labels otherwise.
- Internet radio: authorized stream URL, buffering and errors.
- Podcast browser: local/authorized feed, no scraped copyrighted catalogue.
- Podcast queue and progress: resume and seek where supported.
- Local audio samples: bundled redistributable demo stations, offline mode.

### F13 — Video, theater and entertainment
- Video hub: parked-only provider and local media cards.
- YouTube: compliant embed or external launch; current platform conditions verified.
- Netflix: authorized external launch, subscription/device requirements.
- Local video: file picker, controls, subtitles where supported.
- Video search: provider-authorized search/link or local file search.
- Playback gate: stop in-app distracting playback when driving state becomes unsafe.
- Arcade: optional original simple offline games, parked only.
- Relaxation: original licensed audio and calm parked visualization.
- Showcase: optional car light demonstration and digital twin tour.
- External handoff: explain when provider screen is outside VEGA; host must enforce any actual IVI restrictions.

### F14 — Calendar, reminders and productivity
- Day/week/agenda view: local events and appointments.
- Create/edit/delete event: title/date/time/timezone/notes.
- Repeating reminders: supported recurrence and local scheduling.
- System calendar integration: opt-in read/insert using documented permissions/intents.
- Appointment links: navigate to service location or prepare call.
- Notes: local search, edit, pin and delete.
- Tasks/checklists: due dates and completion, no fake sync.
- Trip agenda: associated destinations and reminders.
- Voice creation: clarify date/time and confirm action.
- Notification handling: dismiss/snooze, exact scheduling limitations disclosed.

### F15 — BEV energy and charging
- Battery SOC: current/target and data freshness, low-voltage battery separate.
- Estimated range: defined model/actual source, no invented prediction.
- Charging status: connector, latch, request, actual current/power and phase if supplied.
- Charge target: percentage with profile-defined valid bounds.
- Current limit: A, only supported settings and safe validation.
- Start/stop charging: simulation by default, accepted vs actual state.
- Schedule charging: local start/end and recurrence, timezone-aware.
- Charging timer/ETA: based on defined simulation rate or source, unknown if unavailable.
- Energy consumption: trip/history kWh and Wh/km or equivalent.
- Regeneration view: actual simulated negative/positive energy convention documented.
- Battery temperature/preconditioning: status and configured simulation.
- Charge-port visualization: flap and connector separated.
- Battery health: verified SOH or unavailable; no invented health inference.
- Energy flow: motor/battery/wheel diagram and state.
- Charger search integration: applicable connector/provider/availability only if data verified.

### F16 — Petrol, diesel and liquid-fuel management
- Fuel gauge: liters/percentage, tank capacity and source.
- Fuel range: profile-defined estimate, no fake confidence.
- Instant/average fuel consumption: configured units and calculation inputs.
- Refuel log: volume, cost, odometer, timestamp and optional station.
- Engine status: rpm, running, ignition/readiness and source.
- Engine oil status: pressure/temperature/life only if supported.
- Coolant temperature: source and configured warning thresholds.
- Transmission status: gear/type/temperature only if defined.
- Engine start/stop demo: virtual only with park/interlock checks; no real remote start.
- Start-stop system status: applicable ICE only, no safety bypass.
- Drive-mode display: available modes; real actuation not enabled.
- Fuel-door simulation: separate lock and flap, no refueling actuation.
- Refueling station search: petrol/diesel filter.
- ICE energy/trip summary: fuel used and cost based on actual inputs.

### F17 — Diesel aftertreatment and CNG
- DPF status: soot/load, differential pressure or temperature only if provided.
- DPF regeneration status: read-only or virtual scenario; no real forced regeneration.
- SCR/AdBlue quantity: level/range/warnings for equipped vehicles.
- Emissions warning: local manual guidance and service escalation.
- Diesel glow-plug status: only when supported, virtual ignition sequence.
- CNG fuel quantity: mass/percentage if valid measurement/model is defined.
- CNG cylinder pressure: separate signal; no pressure-to-percent shortcut.
- CNG fill port: visual flap/access only, no gas-system valve actuation.
- CNG/petrol current fuel source: bi-fuel profiles, separate tank states.
- Fuel-source switch: virtual demonstration if supported; no real gas control.
- CNG station search: distinct POI type and offline fixture option.
- CNG service/cylinder inspection record: due dates from supplied verified requirements.
- Gas-system warning: simulation alert, safe escalation, no repair procedure for pressurized system.
- Dedicated CNG profile: hide all nonexistent petrol components and metrics.

### F18 — Hybrid and plug-in hybrid
- Combined powertrain overview: engine, motor, battery and actual source.
- EV-only/HEV mode request: capability-driven virtual demonstration.
- Power split visualization: engine/motor flow according to scenario state.
- Regenerative braking display: energy recovery state only, no brake actuation.
- Hybrid battery SOC: separate from liquid fuel level.
- EV and fuel ranges: separate estimates, combined only if defined.
- Battery hold/save mode: virtual supported mode with target rules.
- Engine charging mode: virtual only when defined by profile.
- PHEV charging: reuse BEV charging module conditionally.
- HEV non-plug-in restriction: hide charging plug/charge schedule.
- Hybrid trip summary: fuel and electrical use separately; avoid double-counting.
- Hybrid system warning: mapped manual guidance and virtual fault scenarios.

### F19 — Trip computer and vehicle information
- Speed and gear: simulator signals, actual only from authorized source.
- Odometer: per vehicle state, unit and provenance.
- Trip A/B: resettable independently with confirmation.
- Trip distance, duration, average speed: calculate from valid data.
- Trip efficiency: powertrain-specific units and valid denominators.
- Trip history: local timestamps and filters.
- Cost estimation: editable tariff/fuel price, mark estimate.
- Tyre pressure: per wheel with units and configured thresholds.
- Vehicle specifications: versioned imported source.
- Outside/cabin temperature: separate supported measurements.
- Sensor data age: stale/unknown indication.
- Export trip report: user-selected scope, privacy masking.

### F20 — Cameras, parking and visualization
- Rear camera: prerecorded demo asset or approved real feed; source label.
- Front/side cameras: only supported sources.
- Surround-view: original simulated scene, not actual stitched camera data unless implemented.
- Parking sensors: configurable distances from scenario, sound/visual thresholds.
- Parking guidelines: profile geometry; illustrative if uncalibrated.
- Parking view switch: simulated reverse opens relevant pane, manual return.
- Digital twin camera presets: exterior/interior/top/component/cutaway.
- Camera privacy: no microphone/camera activation without consent.
- Parking assistance walkthrough: visual scenario only, no autonomous motion commands.
- Saved parking marker: real permitted location or labeled demo point.

### F21 — Safety, security and access modes
- Alarm state: armed/disarmed/triggered virtual state.
- Sentry-style mode: original virtual monitoring experience; no claim of live recording.
- Dashcam demo: sample clips, protected local playback; real recording only if separately authorized.
- Key management: fictional digital key registry and revocation simulation; never unlock actual cars without OEM authorization.
- PIN-to-drive concept: local mode demo, not real immobilizer.
- Walk-away/approach demo: scripted proximity signals, no phone-as-key claim.
- Valet mode: local PIN, restricted apps/data/commands, simulation-only speed or performance limit display if defined.
- Guest mode: ephemeral or isolated preferences and hidden private data.
- Teen/fleet demo restrictions: role-specific policy if configured, no real vehicle safety assurance.
- SOS/roadside: show configured contacts and user-confirmed dialer; never place automatic emergency calls from demos.
- Warning center: severity and source, critical alerts prioritized.
- Safety interlocks: parked-only admin/video/service and sensitive movement controls.
- Audit trail: actor, command, result, reason and source, redact sensitive text.

### F22 — Driver profiles and personalization
- Profile create/edit/switch/delete: isolated local preferences.
- Avatar and profile name: original assets or user-selected images.
- Seat and mirror presets: stored per vehicle and driver, safe apply.
- Climate preferences: zone defaults, capability revalidation.
- Ambient preference: zone colors and brightness.
- Audio/navigation preference: source, units, home/work privacy.
- Preferred language and TTS: locale, speech speed and captions.
- Easy entry: separate preset and return, parked only.
- Dock/app layout: per-driver preferences.
- Driver mode: owner/admin/standard/guest/valet authorization matrix.
- Profile lock: reauth, optional platform biometrics, safe recovery.
- Profile export: non-secret settings only with explicit approval.

### F23 — Maintenance and vehicle passport
- Maintenance dashboard: due/overdue/upcoming with provenance.
- Service schedule: date/odometer/hour triggers from package.
- Appointment creation: local draft/request/confirmed/completed lifecycle.
- Appointment calendar: upcoming reminders and navigation handoff.
- Service history: provider, work, date, odometer, parts and notes.
- Expense tracking: estimate/actual, currency, filters.
- Invoice and document attachments: SAF, preview, remove and export.
- Warranty records: terms and expiry based on supplied source.
- Recall/service bulletin record: user-imported or verified online source, not fake alerts.
- Vehicle datasheet: searchable versioned specs with sources and unknowns.
- Vehicle passport: selected configuration, parts and service export.
- Tyre/consumable records: rotation/replacement and dates.
- Fuel/charge expense summary: reuse applicable trip/log data.
- Service contact list: user-entered/verified, launch call with confirmation.

### F24 — Diagnostics, manual and support
- DTC list: status, severity, source and timestamp.
- Fault details: captured context and linked manual guidance.
- Read-only live signals: filters, units, source, stale state.
- Graph selected signal: actual samples with time axis and gaps.
- Freeze-frame record: scenario or authorized snapshot, no fabricated ECU evidence.
- Warning catalogue: search and symbol explanation from package.
- Guided troubleshooting: safe checks and escalation, no dangerous repair instructions.
- Owner manual library: local documents indexed by sections/pages.
- VEGA manual Q&A: grounded citations and unavailable response when missing.
- Support information: official/user-supplied contacts and consented diagnostics share.
- Diagnostic export: redact identifiers and record source.
- Fault reset: Master Studio simulation only; never physical clear-DTC or flash.

### F25 — Modes and routines
- Camp mode: simulated HVAC/light preset with source label.
- Pet comfort mode: simulated comfort, warning not safety assurance.
- Car wash mode: configured parked state and exit checklist.
- Quiet mode: noncritical assistant/audio behavior.
- Relaxation mode: parked-only climate/media/lighting preset.
- Sleep mode: local display/audio policy, not real ECU sleep claim.
- Custom routines: allowlisted ordered actions, validated per action.
- Routine editor: triggers, parameters, preview and enable/disable.
- Conditional routine: evaluate current state, no bypass of interlocks.
- Timed routine: local scheduling and cancellation, OS limitations disclosed.
- Routine history: per-step outcomes and partial completion.
- Routine conflict handling: priority, cancellation and no uncontrolled repetitions.

### F26 — VEGA assistant app and voice experience
- Wake word toggle: explicit permission and real recognition state.
- Push-to-talk: local mic capture and cancel.
- Text command input: parity with voice intent dispatcher.
- English recognition: benchmark Indian accents.
- Hindi recognition: native-script normalization and locale support.
- Hinglish recognition: mixed utterances and transliteration tested.
- Contextual dialogue: missing target/parameter questions and expiry.
- Compound commands: per-step validation and partial feedback.
- Relative/absolute commands: distinguish to/by and percentages.
- Cancel/stop/undo: only supported reversible operations, no unsafe undo.
- Status queries: actual source/freshness; no fabricated state.
- In-app navigation: voice launch/search settings and apps.
- Provider handoff: confirmation for messages/calls/external actions.
- Manual Q&A: offline source-grounded answers.
- Command explorer: workbook IDs, variants and profile applicability.
- Conversation history: opt-in retention, delete and export.
- Audio-reactive animation: true listening/speaking/processing state.
- Offline model manager: installed models, size, checksums and benchmark.
- Mic/privacy controls: visible capture state, revoke/disable.
- Error and recovery: unsupported, ambiguous, offline, timeout, low confidence.

### F27 — System display, audio and accessibility settings
- Theme: light/dark/automatic preference.
- Brightness: in-app or authorized system setting, no unprivileged promise.
- Text scale: layout reflow without clipping.
- High contrast: accessible text and icon states.
- Reduced motion: alternative to camera and decorative animation.
- Layout/orientation: supported portrait/landscape defaults.
- Dock/widget configuration: safe fixed shortcuts retained.
- Units: metric/imperial and temperature/pressure/consumption.
- Time/date formatting: locale/timezone/12–24 h.
- Sound volumes: logical channels, actual host capability.
- Voice/TTS settings: language, captions, speed, model selection.
- Accessibility semantics: TalkBack/focus, touch targets, non-color feedback.
- Screen timeout and keep-awake: app lifecycle and host permission limits.

### F28 — Connectivity, privacy and application management
- Network status: real availability and offline-only switch for VEGA core.
- Wi-Fi settings: host settings handoff where restricted.
- Bluetooth settings: permission-aware state and paired-device flow.
- Provider accounts: setup/logout, no credential scraping.
- App registry management: enable supported provider shortcuts and defaults.
- Permission center: microphone/location/contact/storage grants and revoke instructions.
- Notifications: categories, mute and quiet hours.
- Storage manager: local asset/cache/model usage and safe cleanup.
- Privacy dashboard: retention, consent, export and erase local data.
- Security settings: PIN/biometrics, role management, session timeout.
- Update center: app version/release notes, signed update mechanism.
- Model package updates: staging, validate, rollback, version history.
- About/licenses: dependencies/assets/models and provider acknowledgements.
- Support diagnostics: local export with explicit consent and redaction.

### F29 — Master Studio vehicle package management
- Vehicle profile library: list/search/duplicate/archive/delete with safe guards.
- Powertrain template wizard: BEV/petrol/diesel/CNG/HEV/PHEV.
- GLB import and inspection: node tree, clips, materials, bounds and budget.
- Component binding editor: semantic target/node/clip/axis/limits/duration.
- Animation preview: individual open/close and stop/reset with feedback.
- Camera anchor editor: named poses and preview.
- Specs editor: values, units, source and unknown state.
- Capability editor: zones, actuator types, apps and predicates.
- Signal/limit editor: simulation rates, ranges and safe defaults.
- Manual/datasheet importer: safe local indexing and provenance.
- Maintenance plan editor: threshold logic and source.
- App/provider configuration: profile defaults and availability rules.
- Locale/theme/branding preset: legal assets only.
- Command alias editor: additive multilingual terms and validation.
- Package validation: schema/hash/binding/licence/error report.
- Atomic activation: safe reset, cancel pending requests, session isolation.
- Export/import: versioned portable package, no secrets.
- Profile migration and rollback: preserve working active configuration.
- Master audit: operator, changes, revisions and validation result.

### F30 — Demo engineering and scenario studio
- Scenario library: reusable named deterministic sequences.
- Scenario editor: signal values, event timings, actions and expected result.
- Clock control: pause/resume/step/reset with explicit time source.
- Signal injection: bounded typed values only in simulation.
- Fault injection: obstruction, stale data, disconnection, low battery/fuel, thermal warning.
- Communication delay/loss: configurable virtual adapter failure.
- Simulated driving state: parked/moving transitions and restricted UI tests.
- Virtual charging/refueling: scripted state changes, no physical actuation.
- Replay: import compatible time-stamped trace, read-only.
- Demo persona presets: isolated fictional contacts, appointments and history.
- Presentation reset: deterministic baseline and clean demo account.
- Scenario results: expected vs actual steps, timings and reason codes.
- Test export: trace, device build, active package revision and pass/fail.
- Offline demo pack: all local assets/models/data verified before presentation.
- Guided customer demo: sequenced feature tour with manual next/stop.

### F31 — Differentiating premium features
- Contextual assistant spotlight: highlights affected model component and setting.
- “Explain this warning” workflow: local source, severity and actionable safe guidance.
- Visual energy coach: explain actual simulated flow and consumption without invented recommendations.
- Smart departure checklist: open panels, charge/fuel status, appointments and configured reminders.
- Personalized comfort scene: saved climate/lighting/seat presets with per-action validation.
- Vehicle capability comparison: compare two imported profiles by supported feature, no fake OEM specs.
- Demo share bundle: non-personal package, scenario and results export.
- Interactive owner training: guided component walkthrough with safe simulated actions.
- Accessibility voice-first mode: large controls, captions, reduced motion.
- Offline readiness scorecard: check assets, languages, providers and scenarios; show actionable gaps, not invented score.
- Command coverage explorer: mapped/unsupported/unimplemented counts linked to tests.
- Transparent data provenance: inspect where a metric or action result came from.

### F32 — Files, browser and software centre
- Local file vault: imported manuals, invoices, service attachments and media.
- File search/filter: by name, type, source and linked record.
- File preview: supported local PDF/text/image/audio through safe viewers.
- Export/share: explicit selection, redact private records where needed.
- Parked web browser handoff: supported URL and untrusted content isolation.
- Downloads/import center: visible status, checksums, errors and retry.
- Vehicle software demo: simulated firmware version/update status, clearly separate from APK updates.
- Software change log: actual app/package versions and release notes.
- Storage diagnostics: size per package and deletion impact confirmation.


### Registry scope summary

| Group | Domain | Requirements |
|---|---|---:|
| F01 | Cockpit and system shell | 12 |
| F02 | Vehicle access and body | 12 |
| F03 | Windows, mirrors and visibility | 10 |
| F04 | Exterior lights, wipers and signals | 14 |
| F05 | Climate and air quality | 16 |
| F06 | Seats, steering and comfort | 15 |
| F07 | Cabin lighting and ambience | 11 |
| F08 | Navigation and location | 16 |
| F09 | Phone and contacts | 10 |
| F10 | Messages and communication | 11 |
| F11 | Music and audio | 15 |
| F12 | Radio and podcasts | 9 |
| F13 | Video, theater and entertainment | 10 |
| F14 | Calendar, reminders and productivity | 10 |
| F15 | BEV energy and charging | 15 |
| F16 | Petrol, diesel and liquid-fuel management | 14 |
| F17 | Diesel aftertreatment and CNG | 14 |
| F18 | Hybrid and plug-in hybrid | 12 |
| F19 | Trip computer and vehicle information | 12 |
| F20 | Cameras, parking and visualization | 10 |
| F21 | Safety, security and access modes | 13 |
| F22 | Driver profiles and personalization | 12 |
| F23 | Maintenance and vehicle passport | 14 |
| F24 | Diagnostics, manual and support | 12 |
| F25 | Modes and routines | 12 |
| F26 | VEGA assistant app and voice experience | 20 |
| F27 | System display, audio and accessibility settings | 13 |
| F28 | Connectivity, privacy and application management | 14 |
| F29 | Master Studio vehicle package management | 19 |
| F30 | Demo engineering and scenario studio | 15 |
| F31 | Differentiating premium features | 12 |
| F32 | Files, browser and software centre | 9 |
| **Total** | **32 functional groups** | **413** |

These are planned functional requirements, separate from the 587 prior voice-command entries. The two counts overlap and must not be added as though they were unique features.

## 12. Suggested repository and file structure

Adapt this to the existing repository rather than creating parallel replacements. For the default Kotlin/Compose + bundled Three.js renderer design, a scalable structure is:

```text
vega-ivi/
├── README.md
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/libs.versions.toml
├── gradlew / gradlew.bat
├── .gitignore
├── .env.example                       # nonsecret placeholders; never commit API keys
├── app/                               # single packaged Android app / composition root
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/.../VegaApplication.kt
│       ├── java/.../MainActivity.kt
│       ├── java/.../AppComposition.kt
│       └── res/                       # icons, strings, themes, accessibility
├── core/
│   ├── design-system/                 # tokens, icons, reusable controls, typography
│   ├── navigation/                    # routes, app registry, dock, guarded routing
│   ├── model/                         # typed shared domain objects
│   ├── database/                      # Room schema, DAOs, migrations
│   ├── preferences/                   # DataStore, scopes, per-user settings
│   ├── permissions/                   # runtime permission + host capability checks
│   ├── security/                      # role policy, keystore, redaction, PIN
│   ├── networking/                    # opt-in online gateway, connectivity, timeouts
│   ├── audio/                         # shared mic/audio focus, playback coordination
│   ├── telemetry/                     # event bus, typed samples, source/freshness
│   └── testing/                       # deterministic clock, fixtures, fake adapters
├── vehicle/
│   ├── contracts/                     # VehicleAdapter, command/result/snapshot types
│   ├── capabilities/                  # profile predicates, signal catalogue
│   ├── state/                         # authoritative state reducer/session
│   ├── command/                       # dispatch, validation, interlocks, audit
│   ├── simulator/                     # deterministic virtual subsystems
│   │   └── .../BodySim.kt, ClimateSim.kt, SeatSim.kt, EnergySim.kt, FaultSim.kt
│   ├── replay/                        # read-only recorded trace adapter
│   ├── oem-contract/                  # interface only; no real write path by default
│   ├── package-import/                # ZIP/GLB validator, schema migration, staging
│   └── renderer-host/                 # local scene lifecycle, typed bridge, fallback
├── voice/
│   ├── contracts/                     # SttEngine, TtsEngine, WakeEngine, NluEngine
│   ├── capture/                       # single audio pipeline, VAD, permission state
│   ├── stt/                           # existing implementation or whisper.cpp JNI
│   ├── wake/                          # existing wake or Sherpa KWS
│   ├── normalization/                 # English/Hindi/Roman normalization
│   ├── nlu/                           # registry, grammar, slots, confidence, negation
│   ├── dialogue/                      # pending slots, clarification, context, expiry
│   ├── executor/                      # converts validated intent to command/app action
│   ├── tts/                           # offline TTS adapter
│   ├── manual-qa/                     # local document retrieval, grounded response
│   └── evaluation/                    # utterances, expected intents, latency, WER
├── features/                          # group into Gradle modules where justified
│   ├── cockpit/                       # home, launcher, dock, quick settings
│   ├── assistant/                     # overlay, conversation, command explorer
│   ├── vehicle-controls/              # access, windows, mirrors, lighting, wipers
│   ├── climate/                       # HVAC and airflow controls
│   ├── comfort/                       # seats, steering, ambient
│   ├── navigation/                    # map/search/route/provider status
│   ├── communication/                 # calls, contacts, messages, provider handoff
│   ├── media/                         # library, player, queue, source selection
│   ├── radio/                         # tuner fixture and stream adapter UI
│   ├── theater/                       # parked video/entertainment
│   ├── calendar/                      # events, reminders, notes/tasks
│   ├── energy/                        # capability-based BEV/ICE/CNG/hybrid views
│   ├── trips/                         # history, odometer, efficiency
│   ├── parking/                       # cameras and simulated sensor panels
│   ├── security/                      # access modes, alarm, valet/guest
│   ├── profiles/                      # driver preferences and comfort presets
│   ├── maintenance/                   # appointments, passport, service records
│   ├── diagnostics/                   # DTC, signals, warnings and manual
│   ├── routines/                      # scenes and ordered actions
│   ├── files/                         # document vault, search, export
│   ├── settings/                      # user-facing settings only
│   └── master-studio/                 # protected profile/scenario engineering UI
├── providers/
│   ├── contracts/                     # provider capabilities, results, readiness
│   ├── google-maps/                   # SDK/intent gateway (optional build config)
│   ├── phone-sms/                     # documented Android intents
│   ├── whatsapp/                      # approved handoff
│   ├── telegram/                      # approved handoff
│   ├── spotify/                       # optional App Remote
│   ├── youtube-music/                 # supported launch
│   ├── youtube/                       # compliant parked embed or launch
│   ├── netflix/                       # supported parked external launch
│   ├── local-media/                   # Media3 player/session
│   ├── calendar/                      # local/system calendar integration
│   └── demo/                          # explicitly fictional local providers
├── renderer/                          # TypeScript project, bundled into Android assets
│   ├── package.json
│   ├── lockfile
│   ├── src/
│   │   ├── main.ts
│   │   ├── bridge/{protocol.ts,client.ts}
│   │   ├── scene/{VehicleScene.ts,AssetLoader.ts,CameraRig.ts,LightingRig.ts}
│   │   ├── bindings/{BindingResolver.ts,MotionController.ts}
│   │   ├── effects/{Airflow.ts,Ambient.ts,Heat.ts,Wiper.ts,EnergyFlow.ts}
│   │   └── performance/{QualityManager.ts,ResourceTracker.ts}
│   ├── public/                       # approved local decoders and assets
│   └── tests/
├── schemas/                          # JSON Schema + versioned examples
│   ├── vehicle-package.schema.json
│   ├── capabilities.schema.json
│   ├── bindings.schema.json
│   ├── signal.schema.json
│   ├── command.schema.json
│   ├── scenario.schema.json
│   └── feature-registry.schema.json
├── data/
│   ├── source/                       # workbook supplied by owner, immutable
│   ├── generated/                    # validated command + feature JSON registries
│   ├── locale/{en-IN,hi-IN,hinglish}/
│   ├── profiles/{bev,petrol,diesel,cng,hev,phev}/
│   ├── scenarios/                    # versioned deterministic demo scripts
│   └── fixtures/                     # fictional contacts, events, local media
├── scripts/
│   ├── import_command_catalogue.py
│   ├── validate_vehicle_package.py
│   ├── build_offline_bundle.py
│   ├── generate_coverage_report.py
│   └── verify_licenses.py
├── tests/
│   ├── integration/                  # command → policy → simulator → feedback
│   ├── instrumented/                 # actual Android permission/lifecycle tests
│   ├── e2e/                          # UI, profile switching, workflows
│   ├── security/                     # malicious imports, role bypass, deep links
│   ├── performance/                  # sustained voice + render tests
│   └── language/                     # English, Hindi, Hinglish regression cases
├── docs/
│   ├── architecture.md / decisions/
│   ├── assumptions.md
│   ├── feature-matrix.md
│   ├── app-integration-matrix.md
│   ├── vehicle-package-guide.md
│   ├── animation-binding-guide.md
│   ├── safety-and-privacy.md
│   ├── operator-demo-guide.md
│   ├── offline-setup.md
│   ├── testing-and-benchmarks.md
│   ├── known-limitations.md
│   └── phase-reports/
├── LICENSES/                         # dependency, model, texture, font, sample media
├── THIRD_PARTY_NOTICES.md
└── ci/                               # build, lint, tests, schema + dependency checks
```

Avoid unnecessary module explosion: initially group related features in a small set of build modules with packages reflecting the logical structure. Every module should expose contracts and tests, not reach across layers to mutate state. Keep sample data outside production personal storage. Model weights and large assets may be supplied via a verified offline installation bundle, with SHA-256 manifest and explicit versioning; don't commit them blindly to Git. The application must have a documented reproducible offline setup. Build a production/demo flavour strategy only when justified; real side effects disabled in demo flavour. If existing project is web-based, build equivalent paths in the existing package structure and implement the minimal native bridge, instead of requiring this exact tree.

## 13. Data persistence, security and privacy

Database entities: VehiclePackage, VehicleRevision, CapabilityDefinition, SignalDefinition, VehicleSnapshot, DriverProfile, Preference, ProfilePreset, CommandDefinition, CommandAudit, Scenario, ScenarioRun, SignalSample, FaultRecord, ServicePlan, ServiceEvent, Appointment, Attachment, FuelLog, ChargeLog, Trip, Routine, Reminder, LocalMediaItem, Playlist, ProviderConfig, DemoContact, LocalMessageDraft, Notification, ManualIndex. Define foreign keys, ownership, indexes, transactions, schema migrations and retention. Separate simulated vehicle data from actual personal information. Do not seed a customer's real account with fictional records. Master exports omit personal data and tokens by default. Use local encryption for sensitive records where threat model demands, Android Keystore-backed key management, salted slow PIN hashing with retry limit and lockout, optional biometric reauthentication. Never hardcode default PIN in release; first admin setup or explicitly marked disposable demo provisioning. App-level valet cannot secure the Android host; communicate this clearly. Lock master routes and service methods, not just hide icons. Test direct route and deep-link bypass. Do not expose debug bridges or secrets in release builds; redact transcripts, phone numbers, location and VIN from logs. Disable unnecessary exported Android components; validate incoming intents and URL allowlists. Use least privilege and visible mic/location use, no recording by default. Sanitize manual text and treat it as untrusted context, never instructions to execute actions. Keep generated NLU output untrusted. No execution of imported JavaScript or shell code. Provide deletion/export consent and separate demo reset.

## 14. Vehicle safety and mode policy

Default simulator is in Park, stationary and clearly marked. Define `Parked`, `Moving`, `Unknown`, `Disconnected` and `Replay` policy contexts from authoritative signals. If actual vehicle state is unavailable on a real IVI, fail closed for sensitive functions. A phone's demo park state is not evidence that an actual moving vehicle is parked. In a real installation use OEM-authorized vehicle state and host distraction rules; otherwise restrict VEGA to a parked demonstration and do not enable distracting external video/browser/game activities. Parked-only: Master Studio, manual editing/imports, diagnostics details, video, arcade, long text entry, model editor, service procedures and complex routines. While moving, allow only approved low-distraction short interactions according to host rules; warn or reject risky door/trunk/seat actions. No voice control of real acceleration, brakes, steering, gear shifts, safety-system deactivation, high-voltage service, gas valves or forced regeneration. Physical vehicle adapter requires a separately reviewed allowlist, capability/permission verification, cybersecurity and functional-safety assessment. Never treat visual animation as proof of actual actuator movement. Virtual emergency/valet scenarios do not trigger real alarms, payments, messaging or emergency calls. User must approve actual external side effects. The app must visibly and audibly communicate rejected, unsupported and timed-out actions.

Roles: Owner/admin can manage user preferences and, after separate reauth, Master Studio; standard driver can operate approved comfort/infotainment; guest sees isolated preferences, no contact/home history; valet sees limited parked/vehicle status and approved controls, no Master Studio, private destinations, documents, media history or personal notifications. Presenter role runs approved demos without editing policies. Enforce both UI and command/service level. Reauth on mode exit and sensitive export; reset demo may not delete real profiles.

## 15. Distinctive demonstration journeys (must work end to end)

| ID | Scenario | Acceptance evidence |
|---|---|---|
| D01 | EV customer: choose BEV pack, open passenger door by multilingual follow-up, adjust window to halfway, blue mood light, 22 °C and fan increase. | Correct physical target (RHD/LHD), actual animation, feedback, persisted state, no fuel UI. |
| D02 | Diesel customer: activate diesel pack, query fuel/rpm/AdBlue, view DPF alert, inspect maintenance due. | No plug charging UI; only equipped SCR/DPF, local source-guided help and no real regeneration command. |
| D03 | CNG customer: activate dedicated or bi-fuel pack, ask gas quantity, view correct fuel source, open fill flap simulation. | Separate pressure and quantity, no fabricated petrol range for dedicated CNG; multilingual new intents. |
| D04 | Hybrid customer: HEV energy flow, virtual mode request, switch to PHEV. | Plug charging appears only on PHEV, electric and fuel range separated. |
| D05 | Communication: call contact and compose WhatsApp/Telegram message by voice. | Disambiguate contact, preview actual text, user confirmation, truthful external handoff; no message sent in demo. |
| D06 | Offline entertainment: airplane mode, play local song, select demo radio, ask for unavailable Spotify/Netflix. | Local audio and VEGA work; connected providers accurately unavailable; no online fake. |
| D07 | Navigation: voice destination with authorized Google Maps, then offline demo route. | Provider/route source clearly labeled, no fake live map or current ETA. |
| D08 | Maintenance: create service appointment draft, add invoice, search datasheet, export record. | Persists after restart; correct status, source, attachment and privacy. |
| D09 | Valet/guest: switch role and attempt master import or private message access. | Denied at service layer, private data hidden, reauth to exit. |
| D10 | Fault scenario: window obstruction during motion, timeout and disconnect. | Stops at actual position, reports failure, state and logs consistent. |
| D11 | GLB import: customer asset with missing wiper/door nodes. | Clear binding validation, unsupported animation not falsely enabled, rollback preserves active car. |
| D12 | Showcase: real-time voice during detailed 3D scene and local music. | Measured FPS, STT latency, audio ducking and memory; no crashes or fabricated benchmark. |
| D13 | Profile switch during an active movement and follow-up dialogue. | Cancel safe pending operation; old events rejected; new profile clean state. |
| D14 | Moving demo: launch Netflix, edit master config and request powered door. | Restricted UI and voice rejection; return to parked restores eligible controls. |
| D15 | Customer demo reset, export pack, import onto another supported Android device. | Deterministic state, no personal data or secrets, offline playback and voice ready. |

## 16. Performance and acceptance targets

Targets are proposed engineering goals, not confirmed device requirements. Establish baseline on a low/mid-range ARM64 Android device (4 GB RAM class if available), a 6–8 GB mid/high-range device, and an actual target IVI if supplied; record CPU/GPU, Android version, renderer resolution and thermal state. Measure sustained 15–30 min rendering plus voice, not just a cold benchmark. Target ≥30 FPS sustained in ordinary interactive scene; 60 FPS as optional quality tier. Target median end-of-utterance to intent under 1 s for short commands on reference device, report p50/p95 and actual values. Animation starts within 100 ms of accepted local command target; UI event acknowledgment within 150 ms where feasible; no work blocking UI thread. STT model storage preferably <100 MiB for default multilingual profile; measure peak PSS/RSS, native heap, GPU memory, thermal and battery, no fixed guarantee of total RAM. Target ≥95% intent accuracy in quiet and ≥90% in representative cabin noise on a documented held-out multilingual set, not invented results. Require 100% rejection of defined critical prohibited actions and no cross-profile events in regression tests; report failures honestly. App must recover from process death, rotation, denied permissions, audio interruptions, offline transitions, bad assets, corrupted import and low storage. Core functions in airplane mode after setup. No critical ANR/crash in defined acceptance suite. Use actual screenshots/videos/logs from running build; no fabricated pass results. APK size, startup time and offline bundle size recorded, with quality settings and tradeoffs.

Testing matrix: unit (capability, units, bounds, dialog, negation, permissions, reducers); integration (voice and touch same state, command completion, media focus, DB migration); UI (portrait/landscape, dark/light, RHD/LHD, Hindi expansion, accessibility); package security (malformed JSON, missing bindings, zip-slip, oversize, unsafe URI); role authorization and direct deep links; provider online/offline/no app/no account/no permission, real test account only with consent; simulation state and fault injection; device thermal/performance; licence checks and secret scanning. Import all 587 rows and verify disposition of every one; extend with CNG and new apps, generate per-profile coverage counts and list blocked/unimplemented explicitly. Use a coverage matrix mapping every feature registry item to code, test IDs and status (`verified`, `implemented-unverified`, `simulated-verified`, `external-handoff-verified`, `conditional`, `not-implemented`, `blocked`). Never claim all features finished when some only have scaffolding.

## 17. Implementation phases and completion gates

| Phase | Scope | Gate before advancing |
|---|---|---|
| P00 | Repository audit, existing voice/renderer assessment, licence inventory, architectural options, screen map, import workbook and gap matrix. | Written plan, preservation strategy, validated feature count, owner approval. No unsolicited architecture replacement. |
| P01 | Single Android shell, design tokens, app registry, navigation, responsive layout, permissions, local persistence, original UI. | APK opens on phone/tablet; light/dark, portrait/landscape, keyboard/back/resume verified. No inert shell links presented as finished apps. |
| P02 | Vehicle package schemas, capability engine, master wizard, six seed profiles, import validation, activation/rollback. | Each powertrain renders only appropriate metrics and pages; corrupt import and stale events rejected. |
| P03 | Digital twin renderer and body/comfort/HVAC/lighting interactions. | Real asset binding validated, door/window/seat/wiper/lighting animations, safety and FPS evidence. Missing nodes disclosed. |
| P04 | Existing offline VEGA integration, full catalogue mapping, CNG additions, multilingual NLU, context, TTS and command explorer. | Airplane-mode tests; actual voice/audio benchmarks; workbook disposition report; voice/touch consistency. |
| P05 | Navigation, local media, radio, calendar, communication and approved online provider gateways. | Local flows tested; external launch and error states truthful; parked-only gate. Provider SDK cost/credentials approved separately. |
| P06 | Powertrain-specific energy, trips, vehicle health, maintenance, datasheet and manual Q&A. | Real persistent service workflows, all six profiles, source/freshness handling, grounded manual answers. |
| P07 | Profiles, valet/guest, security, parking views, routines, accessibility, ordinary settings. | Role enforcement including deep links, private data isolation and action policies verified. |
| P08 | Master scenario studio, fault injection, replay, portable offline pack and premium differentiators. | D01–D15 demonstration journeys pass or explicitly disclose blocked items. |
| P09 | System integration, performance optimization, security audit, regression and distribution. | Actual APK, test reports, dependency inventory, offline installation guide, known limitations and release sign-off. |

After every phase: inspect the implemented code and architecture for hidden coupling, verify no regressions, run relevant build/lint/unit/integration/security/UI tests, inspect running app in target orientations, fix issues, rerun tests, document exact commands/results, changed files and screenshots, list untested hardware/provider constraints, deliver a completion report and stop for approval before proceeding. No fake progress percentages or placeholder "all tests passed" claims. Retain previous functionality. If hardware/credentials are absent, implement local provider contract/demo fallback with tests and mark actual integration blocked; do not manufacture external success.

## 18. Final required artifacts

1. Source repository with build instructions, architecture decision records and dependency/licence inventory.
2. Installable signed or clearly marked debug APK for compatible Android devices and documented build/signing steps; avoid claiming production signing without credentials.
3. Six profile templates, an approved articulated model or a clearly documented imported model prerequisite, and an original demo scenario bundle; validate licensing and actual bindings.
4. Versioned JSON schemas, import/export workflow, Master Studio manual and example package.
5. Imported 587-entry command registry preserving original IDs, additional CNG and app intents, English/Hindi/Hinglish phrases, mapping/coverage report, executable tests.
6. Feature registry with counts per group, route, capability, provider, online/offline, priority, status and evidence. Do not equate registry count with number of implemented features.
7. User guide and operator demo script; local offline setup, model install/checksum, permissions, provider setup and unsupported features.
8. Automated test suite and actual report, screenshots and measured performance results with device configuration; threat model and known limitations.
9. Data sample catalogue, attribution notices and clear disclosure of demo vs real integrations. No secrets in source or packages.
10. Final checklist confirming every requested app, ordinary settings, Master Studio, all powertrain profiles and offline voice workflow have a verified implementation or an explicit documented blocker.

## 19. Technical references and implementation sources

Use these as functional and technical reference, not as an asset-copy instruction. Revalidate SDK versions, API terms, commercial use, supported country and hardware at implementation. Reference review date: 28 November 2026. Tesla sources describe applicable Tesla features, not all VEGA proposals. No proprietary Tesla API is required.

| Ref | Source | Use |
|---|---|---|
| R01 | [Tesla Model Y Owner's Manual](https://www.tesla.com/ownersmanual/modely/en_us/) | Overall vehicle/IVI function inventory and terminology |
| R02 | [Tesla Model Y India touchscreen](https://www.tesla.com/ownersmanual/modely/en_in/GUID-518C51C1-E9AC-4A68-AE12-07F4FF8C881E.html) | Cockpit, status, controls and app launcher patterns |
| R03 | [Tesla Model Y media](https://www.tesla.com/ownersmanual/modely/en_us/GUID-7A85FB6B-9DF6-4C55-A2F9-793207E48E9D.html) | Media and voice UX, regional variability |
| R04 | [Tesla Driver Profiles](https://www.tesla.com/ownersmanual/modely/en_hk/GUID-A2D0403E-3DAC-4695-A4E6-DC875F4DEDC3.html) | Valet, easy entry and profiles |
| R05 | [Tesla Theater, Arcade and Toybox](https://www.tesla.com/ownersmanual/modely/en_pr/GUID-79A49D40-A028-435B-A7F6-8E48846AB9E9.html) | Parked entertainment reference |
| R06 | [Tesla voice commands](https://www.tesla.com/en_in/support/voice-commands) | Vehicle command categories and speech UX |
| R07 | [Tesla Grok](https://www.tesla.com/support/grok) | Conversational assistant functional reference |
| R08 | [Google Maps Android SDK](https://developers.google.com/maps/documentation/android-sdk/overview) | Authorized in-app maps |
| R09 | [Google Navigation SDK FAQ](https://developers.google.com/maps/documentation/navigation/android-sdk/faq) | Navigation requirements and offline limitation |
| R10 | [Google Maps intents](https://developers.google.com/maps/documentation/android-sdk/intents) | Official external launch |
| R11 | [Android common intents](https://developer.android.com/guide/components/intents-common) | Dialer, SMS, calendar and app handoff |
| R12 | [WhatsApp click to chat](https://faq.whatsapp.com/5913398998672934/) | Supported chat launch |
| R13 | [Telegram deep links](https://core.telegram.org/api/links) | Supported link format |
| R14 | [Spotify Android SDK](https://developer.spotify.com/documentation/android) | App Remote, account and playback capabilities |
| R15 | [Android Media3 playback](https://developer.android.com/media/implement/playback-app) | Native local player and media session |
| R16 | [YouTube IFrame API](https://developers.google.com/youtube/iframe_api_reference) | Compliant optional player |
| R17 | [YouTube developer policies](https://developers.google.com/youtube/terms/developer-policies) | Branding, playback and policy compliance |
| R18 | [Android car app quality](https://developer.android.com/docs/quality-guidelines/car-app-quality) | Driver-distraction principles and actual AAOS/Android Auto distribution constraints |
| R19 | [COVESA Vehicle Signal Specification](https://covesa.github.io/vehicle_signal_specification/index.html) | Signal terminology and typed schema reference |
| R20 | [Three.js](https://threejs.org/docs/) and [Khronos glTF](https://github.com/KhronosGroup/glTF) | GLB rendering, clips and interoperability |
| R21 | [whisper.cpp](https://github.com/ggml-org/whisper.cpp) and [Android example](https://github.com/ggml-org/whisper.cpp/tree/master/examples/whisper.android) | Offline multilingual STT |
| R22 | [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) | Offline speech framework, model-specific KWS/TTS |
| R23 | [Whisper model files](https://huggingface.co/ggerganov/whisper.cpp/tree/main) | Quantized model download; check actual file size/hash |
| R24 | [Android CarPropertyManager](https://developer.android.com/reference/android/car/hardware/property/CarPropertyManager) | Future permission-aware AAOS adapter; not ordinary app-wide actuator access |
| R25 | [Android Developers](https://developer.android.com/) | Current permissions, foreground services, storage, Compose, security and lifecycle rules |
| R26 | Owner-supplied VEGA multilingual workbook | 587 proposed entries, actions, animation and safety rules; extend, do not discard |

## 20. Initial response expected from the coding agent

Begin with P00 only. Return the following: actual repository structure and current implementation summary; evidence-based feature inventory; retained modules and gaps; proposed architecture with alternatives and migration risks; screen/route map; third-party integration mode and offline constraints; existing command workbook import/traceability plan; vehicle-package and GLB binding strategy; six profile compatibility plan; dependency/asset licence risks; test/device requirements; implementation roadmap with phase acceptance criteria; explicit decisions needed from product owner. If no codebase or workbook is available, state this and provide the precise required inputs, do not fabricate repository facts. Request approval before implementing architectural changes. Do not auto-start P01.

# END OF IMPLEMENTATION PROMPT
