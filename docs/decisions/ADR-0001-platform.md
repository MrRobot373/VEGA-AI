# ADR-0001: Application platform and 3D renderer

**Status:** Proposed. Waiting for product-owner approval (P00 gate).
**Date:** 27 Nov 2026

## Context
- The repository is empty; there is no existing stack to preserve.
- The owner chose native Android Automotive with a 1920×720 landscape canvas.
- The master prompt (§4.1) defaults to Kotlin + Jetpack Compose, with a bounded Three.js WebView or a native glTF renderer for the vehicle.
- The supplied GLB requires `EXT_meshopt_compression`, `EXT_texture_webp` and `KHR_mesh_quantization`.
- Voice must work offline (whisper.cpp / sherpa-onnx through JNI).

## Decision (proposed)
1. **Shell and apps:** Kotlin, Jetpack Compose and a single Activity. Navigation Compose, Coroutines/Flow, Room, DataStore, Media3 and WorkManager. Manifest declares `android.hardware.type.automotive` as `required=false`, so the same APK runs on AAOS, Android head units and tablets.
2. **3D vehicle:** a local Three.js + TypeScript renderer bundled into APK assets and served through `WebViewAssetLoader` from an app-local origin. Strict CSP, no network, no remote content. A versioned allowlisted JSON message bridge carries state snapshots in and animation feedback out. The WebView is used only for the vehicle panel and the Studio binding preview.
3. **Fallback:** if the measured frame rate on the target head unit misses T1, evaluate Filament (gltfio) with import-time re-encoding (meshopt → plain, WebP → PNG/KTX2) in P03.
4. **Voice:** native JNI modules for whisper.cpp (multilingual, not `.en`), sherpa-onnx keyword spotting for "Hey VEGA" and Silero VAD. Android `TextToSpeech` must be verified offline for en-IN and hi-IN on the target. Typed input uses the same NLU path.
5. **Vehicle domain:** one authoritative state store and a typed command contract (§4.3). A policy service sits in front of a deterministic simulator adapter. Replay and OEM adapters are interfaces only.

## Consequences
- Two toolchains: Gradle for the app, and npm/Vite for the renderer, whose build output is copied into `app/src/main/assets/renderer/`.
- The renderer's WebGL2 support depends on the head unit's WebView version, which needs checking (B1).
- Builds and JVM/screenshot tests can run in CI and this container. Emulator and device tests need owner hardware (no KVM here).

## Alternatives rejected
- React/Capacitor shell: §4.1 prefers native, and media, voice and intents would need plugins anyway.
- Flutter: weaker AAOS integration, and 3D would still need a WebView or Filament.
- Compose and React UIs for the same screens: explicitly disallowed (§4.1).
