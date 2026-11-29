# Dependency and asset licence inventory

Nothing listed here is installed yet. Versions will be pinned and every licence checked again when each item is added (P01 onward).

## Planned dependencies

| Component | Purpose | Licence | Notes |
|---|---|---|---|
| Kotlin, AndroidX (Compose, Navigation, Room, DataStore, WorkManager, Media3) | App shell, persistence, playback | Apache-2.0 | |
| MapLibre Native Android | In-app map | BSD-2-Clause | |
| OpenFreeMap vector tiles | Live map data | Free service; data © OpenStreetMap contributors (ODbL) | Attribution required on the map |
| Photon / Nominatim | Geocoding | Public services with usage policies | Rate limits; identify the app; not for bulk use |
| OSRM public server | Routing | Demo server, fair use | Label the provider; offline replay fallback |
| Radio Browser API | Internet radio directory | Free community API | Stream rights belong to the stations |
| three.js + meshopt decoder | 3D renderer | MIT | Bundled locally, no CDN |
| whisper.cpp + Whisper weights | Offline STT | MIT (code and weights) | Check the hash of each model file |
| sherpa-onnx | Keyword spotting / TTS options | Apache-2.0 | Each model file has its own licence; check per model |
| Silero VAD | Voice activity detection | MIT | |
| Inter (bundled, `res/font`) | UI typeface | SIL OFL 1.1 (`LICENSES/Inter-OFL.txt`) | Devanagari falls back to the system Noto font |
| Google LiteRT-LM `litertlm-android` 0.16.1 (in use) | On-device LLM runtime | Apache-2.0 | About 21 MB native code per 64-bit ABI; no 32-bit ARM build |
| Qwen3-0.6B, `litert-community/Qwen3-0.6B` (owner installs it; not in the APK) | English chat fallback | Apache-2.0 | 614 MB int8 file, installed with `scripts/install_llm_model.sh` |
| sherpa-onnx + KWS models (evaluation tool only) | Wake-word evaluation | Apache-2.0 | Not in the app |
| Piper test voices (evaluation only) | Synthetic test speech | Varies; L2-ARCTIC and VCTK voices include CC-BY-NC data | Never shipped |

## Assets

| Asset | Status | Licence finding | Action |
|---|---|---|---|
| `tesla-model-y-2026.glb` (owner supplied) | Inspected, **not committed** | Embedded metadata: CC-BY-NC-4.0, author BloxBloger (Sketchfab), re-rigged by a third party; depicts a Tesla Model Y | Non-commercial licence and Tesla design conflict with client demos (master prompt §1.1). Internal binding development only, until decision D1. |
| `2022_volkswagen_tiguan_l_430_phev.zip` (owner supplied, 27 Nov) | Inspected, **not used** | CC-BY-NC-SA-4.0 (Ddiaz Design, Sketchfab). Depicts a Volkswagen. 730k triangles, about 5× the IVI budget. No separate doors or seats. | Not usable for client demos without a commercial licence. VEGA's seat and cabin views use original procedural 3D instead. |
| VEGA seat and cabin scenes (`seat-scene.js`, `cabin-scene.js`) | In use | Original, generated in code | No third-party assets |
| Sample music, radio and video | None yet | — | The owner must supply files with redistribution rights, or the app uses user-imported files only |
| VEGA logo and icons | None yet | — | Original icon set (P01) |

## Provider terms to check again before P05
YouTube API Services Terms and Branding Guidelines, Spotify developer terms and app-handoff behaviour, the WhatsApp click-to-chat FAQ, Telegram deep links, and the Google Maps intents documentation (master prompt R08–R17).
