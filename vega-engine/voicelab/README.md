# Vega Voice Lab (head-unit test app)

Shows how the voice stack behaves on the real hardware (GT6: Snapdragon 665, 4 GB, Android 13).

**What it runs:** microphone → IndicConformer Hindi (sherpa-onnx, on the CPU) → NLU v3-deva (ONNX Runtime) → sound match against 29,548 known sentences → decision with risk tiers (`VoiceDecoder` from `vega-engine/core`). Optional models, downloaded in the app on Wi-Fi: **Nemotron 3.5 ASR streaming** (680 MB; usable as first or second ear; decodes while you speak, the app shows the wait after you stop) and **Whisper small** (375 MB). Pick the first and second ear on screen. For Whisper you can also copy `small-encoder.int8.onnx`, `small-decoder.int8.onnx`, `small-tokens.txt` (from huggingface.co/csukuangfj/sherpa-onnx-whisper-small) into `Android/data/com.vega.voicelab/files/whisper/`; for Nemotron, the 4 files from huggingface.co/csukuangfj2/sherpa-onnx-nemotron-3.5-asr-streaming-0.6b-560ms-int8-2026-06-11 into `.../files/nemotron/`.

**Build:** `bash vega-engine/voicelab/fetch_models.sh` then `./gradlew :vega-engine-voicelab:assembleDebug` → `vega-engine/voicelab/build/outputs/apk/debug/vega-engine-voicelab-debug.apk` (~235 MB, arm64 only).

**Screen:**
- *Tap and speak*: records until you stop talking (or tap again). Shows what IndicConformer heard, what Whisper heard (if it was needed), the decision (would do / would show 3 options / would ask again), the top 3 with their risk tier, and the time of each stage.
- Tap the right option (or *Wrong / none of these*): logged, and a confirmed command is remembered (owner memory) for the next time.
- *Screen shown*: pretend a screen is open (media, navigation, climate, phone) to try the context boost.
- *Threads* 1 / 2 / 4: reloads the models with that many CPU threads.
- *Speed test*: 24 bundled synthetic commands (8 Hindi, 8 Hinglish, 8 English); reports time per command, real-time factor, memory.
- *Send log*: shares `voicelab_log.csv` (one line per command: texts, times, decision, memory, your feedback). Every recording is also saved as a WAV in `Android/data/com.vega.voicelab/files/recordings/`.

Nothing is sent anywhere by the app except the optional Whisper download from Hugging Face.
