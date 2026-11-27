# UI v2: design pass, 3D seat and climate simulation

**Owner feedback (27 Nov):** the first UI "feels AI generated". The owner wants it smooth, minimal and usable, with a 3D seat and a Tesla-style HVAC simulation.

## What changed

- **Design system.**
  - Inter typeface (OFL), bundled.
  - Graphite surfaces separated by tone, not borders. One accent colour, used only for on-states and selection.
  - Sentence-case section labels replace uppercase badges.
  - Segmented controls (with an animated thumb), round icon toggles and list rows with dividers replace the earlier pill chips and bordered tiles.
  - A custom slim slider and an animated switch.
  - Every touch target scales slightly when pressed instead of showing a ripple.
- **Cockpit.**
  - The vehicle pane carries labels on the 3D car itself: Open Frunk/Bonnet, Open Trunk, Charge port / Fuel lid / CNG flap, and a lock icon. Tapping a label runs the command.
  - A battery or fuel glyph with range replaces the old progress bar. The extra button row and badges are removed.
- **Bottom bar.** Slimmer (80 dp). Active app is marked with a dot, unread messages with a badge. A dedicated mic button scales with the real microphone level.
- **App sheet.** Apps slide up on a spring with a soft shadow, and content cross-fades between apps.
- **Assistant.** A compact floating bar at the bottom of the map: listening orb, live transcript, type and history buttons. The last exchange sits in a card above it, and the full history opens in the VEGA app.
- **Seats.** An original procedural 3D seat (`seat-scene.js`) with quilted, perforated upholstery, bolsters, a lumbar pad and a headrest on posts. Slide, height, cushion tilt, backrest, lumbar and headrest all ease smoothly to the simulator's values. Heating shows a warm glow with rising shimmer; ventilation shows cool air drawn into the perforations; massage pulses the lumbar pad.
- **Climate.** An original open-top cabin (`cabin-scene.js`) with live airflow particles from the dash, foot, screen and rear vents. Particle density follows fan speed. Colour follows set point versus cabin temperature (blue when cooling, amber when heating). Paths follow the airflow mode, and windscreen and rear-glass defrost are visualised. Tap a seat to cycle its heater; drag across the cabin to aim the vents. Driver side follows the LHD/RHD setting.
- **Settings and Master Studio.** Icon rail, segmented controls and list rows in the same visual language.

## Owner-supplied Tiguan model

Inspected and **not used**:
- **Licence:** CC-BY-NC-SA-4.0 (non-commercial, share-alike) and a Volkswagen design, so it isn't usable for client demos.
- **Weight:** 730k triangles, about 5× a head-unit budget.
- **No moving parts:** the doors and seats are not separate parts, so nothing could animate.

The seat and climate views therefore use original procedural 3D, which is light and has no licence risk.

## Evidence

- `./gradlew :app:testDebugUnitTest`: 44 tests, 0 failures (NLU 98.7% unchanged).
- `docs/screenshots/`: Robolectric captures of the Compose UI at 1920×720 dp, dark and light. The 3D views are blank there because WebGL cannot run in the JVM.
- `docs/previews/`: **composites.** Each one is the Robolectric UI plus the same bundled 3D pages rendered in headless Chromium, with the exact state the app passed to them, pasted at the WebView's bounds (`scripts/compose_previews.py`). They show the intended on-device result; they are not device captures.
- Not yet measured: frame rate of three concurrent WebGL views on the target head unit. The scenes pause rendering when hidden.
