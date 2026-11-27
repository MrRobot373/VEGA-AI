# Assumptions register

Each entry is labelled as one of: **Confirmed** (the product owner said so), **Assumption** (my working default, which can be changed), **Proposed target** (an engineering goal, not yet measured), **Measured** (from a real run, with the command used), or **TBD** (waiting on OEM, provider or owner input). Last updated in P00 on 27 Nov 2026.

## Confirmed
- C1. Product name VEGA, original branding. Tesla is a functional and UX reference only.
- C2. Build target: native Android Automotive app (one APK). It must also install on Android tablets and head units.
- C3. Primary layout canvas: 1920×720 landscape.
- C4. Connected services are live where free; the rest uses labelled demo data.
- C5. The owner supplied a GLB for the demo car (`tesla-model-y-2026.glb`).
- C6. Six powertrain profiles: BEV, petrol, diesel, CNG, HEV, PHEV. Plus multiple body types (hatchback/compact, sedan, SUV, XUV, future/concept).
- C7. Two kinds of settings: customer Settings, and a protected Master Studio for vehicle and client configuration.
- C8. Assistant privacy mode reads only the sender's name ("message from Yash"); normal mode reads the content.
- C9. Voice languages: English, Hindi, Hinglish (from the workbook and the brief).
- C10. The master prompt's phase gates apply: P00 first, then stop for approval. (Superseded on 27 Nov by C15: the owner asked for the demo to be built.)
- C11. YouTube, Spotify, YouTube Music, Google Maps, WhatsApp and Telegram are the apps installed on the IVI. VEGA launches them and hands off to them; no SDK code for these services.
- C12. A music downloader feeds the local player. Implemented sources: the user's own links, Wi-Fi transfer and USB/storage import.
- C13. The demo runs on an IVI or a tablet, not a phone.
- C14. The voice bot is the priority: Hindi, English and Hinglish. STT/TTS models and an on-device LLM up to about Qwen 0.8B are allowed.
- C15. Build the client demo now (owner, 27 Nov).

## Assumptions
- A1. Greenfield stack: Kotlin + Jetpack Compose, with a bundled Three.js renderer in a WebView for the 3D panel only (ADR-0001, proposed).
- A2. Distribution for demos is by sideloading to the AAOS emulator, a developer head unit or an aftermarket Android head unit, not Play Store on a production AAOS car.
- A3. The simulator starts in Park; no real vehicle signals are read or written.
- A4. Default units are metric / °C / km/h / kPa, with en-IN locale and INR for cost estimates.
- A5. Demo contacts, events and messages are fictional and marked as demo.
- A6. The first demo slice prioritises journeys D01, D05, D06 and D07 plus the owner's chat utterances.

## Proposed targets (not measured)
- T1. 30 FPS or better sustained in the 3D panel on the target head unit.
- T2. Under 1 s median from end of utterance to intent for short commands.
- T3. Intent accuracy of 95% or better in quiet conditions and 90% or better with cabin noise, on a held-out multilingual set.

## Measured (P00)
- M1. Workbook: 587 entries, 3,522 phrases, 504 proposed canonical intents, 0 CNG entries, 4 phrase collisions (`python3 -I scripts/import_command_catalogue.py`).
- M2. Feature registry: 413 items in 32 groups, matching the master prompt summary (`python3 -I scripts/build_feature_registry.py`).
- M3. Supplied GLB: 198,906 triangles; doors, bonnet, boot and axle pivots present; no windows, mirrors, seats, wipers or flaps; licence CC-BY-NC-4.0 (`scripts/inspect_glb.py`).
- M4. Build host: Java 21 and Gradle 8.14 present; Android SDK absent but downloadable; no KVM, so no emulator in this container.

## TBD
- B1. Head unit model, AAOS version, GMS, SoC/RAM, density, WebView version, microphone (D2).
- B2. A commercially licensed articulated vehicle model (D1).
- B3. Messaging read-aloud source (D3), call behaviour (D4), online LLM (D5), YouTube key (D6), Google Maps (D7).
- B4. Demo city for map tiles, POIs and the offline region.
- B5. Real vehicle specifications for any client profile. Until supplied, every value is `provenance: demo`.
