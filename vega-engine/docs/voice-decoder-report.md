# Voice decoder: results for the 8 ideas (15 Dec 2026)

Data: 656 real recordings, 3 speakers. Settings tuned on speaker `yash` (264 lines), results below are on the other two speakers (392 lines) unless marked. Sound pool in **strict** mode: each line's whole batch of ~20 paraphrases is removed, so the matcher cannot find the sentence or its near-twins. Scripts: `voice/eval_policy.py`, `voice/eval_decoder.py`, `voice/eval_ctc.py`, `voice/eval_noise.py`.

## Final setup and number

IndicConformer Hindi → NLU v3-deva + sound match; Whisper small only when unsure; risk-tiered act thresholds (info 0.5 / comfort+media 0.6 / risky 0.8); otherwise top-3 screen; otherwise "say again".

| | Test speakers (392) |
|---|---|
| Right first try (top 1) | 79.6% |
| Right within top 3 | 92.3% |
| **Done right (directly or via top 3)** | **89.0%** |
| Done without the top-3 screen | 46.9% |
| Wrong action | 1.8% (all harmless: wrong info, volume, media) |
| Wrong action on doors / windows / calls / engine / seats | 0.0% |
| Asked to say again | 9.2% |
| Second recogniser needed | ~50% of commands |

## Idea by idea

| # | Idea | Result | Decision |
|---|---|---|---|
| 1 | Match by sound against known sentences | +10 points top 1 (64.5 → 74.8% all lines) | **keep** |
| 2 | Second recogniser (Whisper small) | +10 points; using it only when unsure gives the same accuracy at half the cost | **keep, only when unsure** — if the GT6 is fast enough |
| 3 | Top-3 screen when unsure, risk tiers | 89% done right, 0% wrong on risky actions | **keep** |
| 4 | Owner memory | Built and unit-tested; cannot be measured (no repeated commands in the recordings); does not hurt | **keep**, measure in the car |
| 5 | Context (screen, car state) | +0.4 to +0.6 points in a *simulation* (screen matches 60% of the time) | **keep**, measure in the car |
| 6 | Synthetic speech (Piper Hindi voices, 15,177 sentences) | full weight: −1.0 point; weight 0.3: +0.5 point (= 2 lines, noise) | **drop for now**; computer voices are too unlike real people to help |
| 7 | Direct audio match (CTC likelihood of shortlisted sentences) | alone 63–64% top 1; adds nothing on top of 1–3 (tuning picked weight 0), also with synthetic spellings | **drop for now** |
| 8 | Hardware | AC-blower-like noise costs 15–18 points, road rumble 6–8 (simulated) | push-to-talk, blower down while listening, headliner mic — see `hardware-voice.md` |

## Honest limits

- The NLU was trained on all 656 recorded sentences as text; only the sound pool could be cleaned. Real numbers on unseen sentences will be lower.
- 3 speakers, one home language, quiet room.
- No measurement on the GT6 yet; Whisper small may be too slow there. Without it: 84.8% done right, 30% directly (strict mode, all lines; see eval_decoder).

## What ships

- Python reference: `voice/decoder.py`. Kotlin: `core/src/main/kotlin/com/vega/engine/voice/` (`SoundIndex`, `VoiceDecoder`, `Transliterator`), parity-tested against Python (`VoiceDecoderTest`).
- Data for the app: `models/voice-v1/sound_pool.tsv` (Devanagari sentence → action) and `lexicon.tsv` (English and chat-Hindi words → Devanagari, CMU dictionary).
- Still needed on the device: IndicConformer via sherpa-onnx (Apache-2) Android library, Whisper small (whisper.cpp) if fast enough, and the NLU ONNX model.

## Update: NVIDIA Nemotron 3.5 ASR streaming 0.6B (multilingual, 560 ms chunks)

sherpa-onnx export `sherpa-onnx-nemotron-3.5-asr-streaming-0.6b-560ms-int8-2026-06-11` (680 MB int8, OpenMDW-1.1 licence, 40 languages incl. Hindi, automatic language ID). Writes English in Latin script and Hindi in Devanagari. Streaming: it decodes while the driver speaks. Speed here: 0.30× real time on 4 desktop threads (the GT6 will be slower; the Voice Lab measures it).

Same 656 recordings, same decoder and risk-tiered policy, test speakers (392 lines), strict leave-out:

| First ear + second ear (only when unsure) | Done right | Done directly | Wrong action | Wrong risky | Asked again | Models in memory |
|---|---|---|---|---|---|---|
| IndicConformer alone | 83.7% | 45.4% | 1.5% | 0% | 14.8% | 186 MB |
| Nemotron alone | 83.9% | 45.7% | 1.5% | 0% | 14.5% | 680 MB |
| Nemotron + Whisper small | 86.2% | 48.0% | 1.5% | 0% | 12.2% | 1,055 MB |
| Nemotron + IndicConformer | 88.0% | 46.9% | 1.3% | 0% | 10.7% | 866 MB |
| **IndicConformer + Whisper small** | **89.0%** | 46.9% | 1.8% | 0% | 9.2% | 561 MB |

NLU alone on each transcript (all 656 lines, top 1): Nemotron 70.9% (English 65.8, Hindi 79.5, Hinglish 73.8) vs IndicConformer 64.5% (50.3 / 82.9 / 77.4).

Reading: Nemotron is clearly better at English and a little worse at Hindi/Hinglish than IndicConformer; as one model it ties with IndicConformer, at 3.6× the size. As a pair, IndicConformer + Whisper is still best and smallest. Nemotron + IndicConformer is close (88.0%) and has one advantage on the car: Nemotron streams, so its time is spent while the driver talks, while Whisper only starts after. Which pair wins on the GT6 depends on speed and memory there: Voice Lab 0.2 can run every combination.
