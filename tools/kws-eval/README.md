# "Hey Vega" offline wake word: evaluation (29 Nov)

**Question:** can VEGA replace its current wake word with sherpa-onnx keyword spotting (offline, no Google services)? This was idea 1.1 in `docs/reference-repos.md`.

**Answer for now: no.** The pre-trained keyword models miss "Hey Vega" most of the time.

## What was tested

| Model | How "Hey Vega" is written | Licence |
|---|---|---|
| `sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01` (official) | BPE pieces: `▁HE Y ▁ VE G A` (`keywords-bpe-gigaspeech.txt`) | Apache-2.0 |
| `sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20` (official; the model in the COS40005 repo, `tokens.txt` hash matches the release) | ARPAbet phonemes, 10 variants including Indian pronunciations: `HH EY1 V EY1 G AA1`, `… W EY1 …` (`keywords-phone-zh-en.txt`) | Apache-2.0 |

**Clips:** 183 wake clips ("Hey Vega", "Hi Vega", "OK Vega, play some music", "हे वेगा" …) from synthetic voices:
- L2-ARCTIC Hindi-L1 and other speakers
- VCTK, including an Indian-accented speaker
- the Hindi Piper voices rohan and priyamvada

Each was tested at 3 speeds, clean and with car noise at 10 dB.

**Negatives:** 218 near-miss clips ("hey Vegas", "vegetables", "very good", "hey Siri", "veg biryani", ordinary commands), plus a 7-minute continuous stream of non-wake speech.

## Results (best setting found, threshold 0.10, boost 2.0)

| Model | Detected (clean) | Detected (car noise) | False alarms |
|---|---|---|---|
| gigaspeech BPE | 16% | 9% | ~9 per hour, "hey Vegas" |
| zh-en phonemes | 17% | 6% | ~9–43 per hour, "hey Vegas", "okay Google" |

Higher thresholds cut false alarms but detect even less (8–11%).

**Why:**
- Neither model knows "Vega" as a word.
- Run as a plain recogniser, the gigaspeech model wrote "Hey Vega" as "HEAVY GOOD", "HAPPY TO", "GAVE MEGA", a different guess every time.
- Synthetic voices make it harder still: the same model also misheard accented synthetic "open the door".

## Caveat

These are synthetic voices, so real speech may do better. Measure that before deciding.

## What to do next

1. **Real recordings first.**
   - Record 50–100 "Hey Vega" from the team: Hindi and English accents, in the car, with the engine and AC running.
   - Run: `VEGA_KWS_REAL=dir python3 -I tools/kws-eval/kws_eval.py MODEL_DIR KEYWORDS VOICES_DIR 0.10 2.0`
2. **If the pre-trained models still miss, train a model for the phrase.** openWakeWord (as in the kangrio repo) trains a small detector for one exact phrase from thousands of synthetic samples plus real negatives. That is the usual way to get a reliable custom wake word, and it is days of work, not minutes.
3. **Until then,** VEGA keeps its current wake loop (Android speech recogniser + "Hey Vega" text match). Push-to-talk always works.

## Running it

Needs `pip install sherpa-onnx==1.12.26 numpy sentencepiece pypinyin`, the model folders, and Piper voices in sherpa-onnx format. The voices are on Hugging Face under `csukuangfj/vits-piper-*`. Some test voices are non-commercial; they are used for testing only and are never shipped.
