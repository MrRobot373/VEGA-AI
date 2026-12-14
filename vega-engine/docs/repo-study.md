# Study of 8 outside repositories (cloned to `/home/user/study-repos`, not committed)

Question: can any of them be used in Vega / Gem? Verdicts: **USE**, **PARTIAL** (take one piece or idea), **DROP**.

| Repo | What it is | Licence | Verdict |
|---|---|---|---|
| Uktam (`Uktam-ai/uktam`) | Offline Indic speech-to-text and translation app. Hindi, Marathi, Tamil, Telugu, Kannada, Malayalam speech recognition with AI4Bharat IndicConformer through sherpa-onnx. | GPL-3 (app) | **USE the idea and the model, not the code** |
| VASDK (`fatehmtd/VASDK`) | C++17 voice-assistant runtime for cars: VAD, STT, turn detection, MiniLM intent, GLiNER entities, TTS, Android + Kotlin bindings. | Apache-2 | **PARTIAL** (VAD, turn detection, pipeline design) |
| CarToolForge (`autoharness/CarToolForge`) | Android Automotive app that exposes the Car API (vehicle properties, e.g. A/C) to an LLM. | MIT | **PARTIAL / later**, only if Gem's car runs AAOS |
| COS40005 in-car assistant (`Ricesuu/...`) | Flutter + Kotlin assistant: wake word, Qwen3-ASR, MiniLM-L12 intent router (car command / general / real-time), regex navigation, Piper TTS. English, Malay, Chinese. | MIT | **PARTIAL** (routing design only) |
| FRIDAY (`GHOST-afk001/FRIDAY`) | Phone assistant for Hindi/Hinglish/English using Android's speech recogniser and Gemini. | none stated | **DROP** (no licence, cloud brain, phone tasks) |
| Eva (`x1watt/eva`) | Offline phone assistant on the Cactus engine (LLM, maps, music). | Cactus licence, not open | **DROP** (phone app, wrong scope, restrictive licence) |
| Onboard (`teab0www/Onboard`) | Android Auto media app running a 2 to 3 GB local LLM. | MIT | **DROP** (needs 2.4 GB model; our box has 4 GB and no GPU) |
| Bharat S2S "Garud" (`harineee/...`) | English to Hindi speech translation: whisper.cpp + Marian + Qwen3 + Piper. | MIT | **DROP** for the assistant; **PARTIAL** for a later Hindi voice reply (Piper TTS) |

## The one that changes our plan: Uktam's Hindi speech model

Uktam does not train anything; it ships AI4Bharat's IndicConformer through sherpa-onnx. The repo stores the model files as Git LFS stubs, so I fetched the same model from `Yassharth/indicconformer-hi-ctc-edge` (int8 ONNX, 186 MB, MIT, Hindi only, published WER 11.4% on RESPIN Hindi).

I ran it on the same 314 Hindi and Hinglish lines of your recordings, then through our NLU:

| Language | Whisper small | IndicConformer Hindi int8 |
|---|---|---|
| Hindi (146 lines) | 36.3% | **80.1%** |
| Hinglish (168 lines) | 25.6% | **66.7%** |

Speed on this PC (2 threads): 0.04 times real time (a 3-second command in about 0.12 s). The GT6 is slower; it still has to be measured there. Model size 186 MB.

Caveats: it is Hindi only, so English needs another model. Hinglish gets written in Devanagari, which our NLU handles (33% of training sentences are Devanagari). Test is one run on 3 speakers.

## Plan

1. **Hindi + Hinglish speech: IndicConformer Hindi CTC int8 (sherpa-onnx, Apache-2) as the baseline to beat.** Give this to Gem's team as the comparison for Shruti. Do not copy Uktam's code (GPL-3 would infect Gem). Writing our own thin wrapper over sherpa-onnx (Apache-2) is clean.
2. **English speech:** keep a separate English model; candidates from VASDK's list are Parakeet TDT (600 MB, probably too big for 4 GB) and Moonshine (small). Measure on the 342 English lines. Whisper small scored 64% on them.
3. **Language routing:** run a tiny language check, or run both recognisers and pick the more confident one. Needs a test.
4. **VASDK pieces:** Silero VAD and SmartTurn are worth testing for end-of-speech detection in a noisy cabin (our current plan has none). Read its Android provider docs before adopting.
5. **Fine-tune only if still needed:** IndicConformer fine-tuning on our recordings (Yassharth's study shows only small gains from 64 h of data, so do not expect miracles).
6. **NLU:** unchanged; still needs the long-sentence data and ASR-noise training.
7. **Dropped:** FRIDAY, Eva, Onboard (not usable). Garud and COS40005 kept only as references.
