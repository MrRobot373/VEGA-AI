# English recogniser test (342 English-tagged recorded lines → NLU)

Run with `nlu/eval/score_english.py`. NLU = our nlu-v2 on what each recogniser heard. Speed = seconds of compute per second of audio on this PC, 2 threads (the GT6 will be slower).

| Recogniser | Size | NLU right | Right when confident (≥0.7) | Acted on | Speed |
|---|---|---|---|---|---|
| Typed text (ceiling) | - | 98.0% | 99.7% | 89.2% | - |
| Whisper small (earlier test) | ~460 MB | **64.0%** | 87.6% | 56.7% | slow (not measured, much slower than the others) |
| Parakeet TDT 0.6B v2 int8 | 631 MB | 57.0% | 84.5% | 52.9% | 0.09 |
| Moonshine base int8 | 274 MB | 46.8% | 61.7% | 56.4% | 0.03 |
| Moonshine tiny int8 | 119 MB | 32.2% | 40.9% | 59.4% | 0.014 |

Word error rates are not quoted as a quality measure: they come out at 47–73% for all models because the lines are short and written differently from how the recogniser writes ("make it 4" vs "make it four").

## What this says

- **No small English-only model is good enough.** Moonshine tiny/base are fast and small but lose half the commands. Parakeet is the best of the three and is still behind Whisper small, and at 631 MB it is a heavy fit for 4 GB.
- **The problem is the lines, not only the models.** The English-tagged lines are full of Hindi words and fillers: "whatsapp kya aaya", "mumbai ka mausam aaj", "Zara close the glovebox yaar", "make it four haan", "petrol pe kar do". An English-only model writes those as nonsense ("What's up, Kya?"). That is how people in the car will really talk.
- **Therefore one model that handles Hindi, English and mixing in the same sentence is better than two models and a switch.** That is what Shruti is supposed to be. The measuring stick for Shruti is: English 64% (Whisper small), Hindi 80% / Hinglish 67% (IndicConformer), typed-text ceiling 98%.
- Part of the gap can be closed on the NLU side: it was trained on clean text only. Training it on ASR-style errors ("auto climb it on", "make it for her") and fillers should recover some commands without touching the recogniser.

## Decision

Drop Moonshine. Keep Whisper small as the English reference. Do not adopt Parakeet (size, no gain). Next: run these 656 files through Shruti, and add ASR-noise training to the NLU.

## Whisper alone for all three languages (sample of 60 lines per language)

Whisper small/medium, int8, CPU, with a short Hinglish prompt ("AC on karo. Window neeche karo…"). Speed = compute seconds per audio second on this PC with 4+ threads; the GT6 will be several times slower. `nlu/eval/score_whisper_variants.py`.

| Setup | English | Hindi | Hinglish | Speed |
|---|---|---|---|---|
| small, no prompt (earlier) | 63% | 33% | 33% | ~0.5 |
| small + prompt, language detected | 58% | 33% | 60% | 0.86 |
| small + prompt, Hindi forced for Hindi/Hinglish lines | 60% | 40% | 67% | 0.6 |
| medium + prompt, language detected | 67% | 50% | 72% | 1.74 |
| IndicConformer Hindi (all Hindi lines, not a sample) | – | 80% | 67% | 0.04 |
| Typed text | 98% | 99% | 99% | – |

Whisper alone cannot reach IndicConformer's Hindi score, and the medium size that comes closest runs slower than real time on a desktop CPU, so it would be far too slow on the SD665. Samples are 60 lines, so differences of a few points are noise.
