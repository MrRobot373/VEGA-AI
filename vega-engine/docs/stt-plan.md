# Speech-to-text plan (honest version, 15 Dec 2026)

## What was measured

656 real recordings (3 speakers, ~30 min, Marathi home language): 342 English-tagged, 146 Hindi, 168 Hinglish. Score = the NLU picks the right action from what the recogniser heard.

| Recogniser → NLU | All | English | Hindi | Hinglish | Size | Speed on this PC |
|---|---|---|---|---|---|---|
| Typed text → v2 (ceiling) | 98% | 98% | 99% | 99% | – | – |
| Whisper small → v2 | 48% | 64% | 36% | 26% | ~460 MB | ~0.5× real time |
| Whisper medium + prompt → v2 (60-line sample) | – | 67% | 50% | 72% | ~1.5 GB | 1.74× (too slow) |
| Moonshine base / Parakeet v2 → v2 (English) | – | 47% / 57% | – | – | 274 / 631 MB | fast / medium |
| **IndicConformer Hindi int8 → v2** | 50% | 28% | 80% | 67% | 186 MB | 0.04× |
| **IndicConformer Hindi int8 → v3-deva** | **65%** | 50% | **83%** | **77%** | 186 MB | 0.04× |
| Both recognisers, keep the more confident NLU answer → v3-deva | **77%** | 76% | 79% | 78% | 186 + 460 MB | both |

`nlu-v3-deva` = v2's data plus Devanagari copies of every Roman sentence (`nlu/translit.py`), because IndicConformer writes English as it sounds, in Devanagari ("इज़ द एस सी आर सिस्टम फाइन"). Catalogue test went 93.0% → 95.1%; hand-written real-life typed check 86% → 81% (4 of 85 sentences; watch it).

## Honest caveats

1. **The test is not clean.** All 656 prompts came from our training sentences, so the NLU has seen the typed text. Speech scores are therefore optimistic. The next recordings must use sentences that are *not* in training.
2. 3 speakers, one home language, quiet room. Car noise, other accents and the head-unit microphone are untested.
3. No number here was measured on the GT6 (SD665, 4 GB). Speeds are from a desktop CPU; expect the SD665 to be several times slower. Whisper small will probably be too slow there; IndicConformer probably fits. This must be measured before deciding.
4. Even at its best, about 1 in 6 confident answers is wrong. In a car, that means risky actions (doors, windows, boot while moving) must be confirmed, and the capability gate stays.

## The solution I recommend

**One speech model: AI4Bharat IndicConformer Hindi (CTC, int8, 186 MB, MIT), run with sherpa-onnx (Apache-2) on the CPU. One NLU: ours, trained on text written the way this recogniser writes.**

Why: it is the only model tested that is good at Hindi and Hinglish, it hears English words correctly (only in Devanagari), it is small, and it is ~20× faster than Whisper small. The weak part (English) is mostly an NLU problem we can fix, not a recogniser problem.

### Steps

1. **Measure on the GT6 (first, 1 day).** Run IndicConformer int8 through sherpa-onnx on the head unit: time for a 3 s command, memory, with 2 and 4 threads. Pass mark: under 1 s per command, under 400 MB. If it fails, try the smaller AI4Bharat models before anything else.
2. **Record → transcribe → train loop (main lever, 2–4 weeks).** Every new recording is run through IndicConformer, and its *heard* text is added to NLU training with the line's known action. That teaches the NLU the recogniser's real spelling and real mistakes, which rule-based transliteration only guesses. Target: 10+ speakers, different home languages, some in a moving car, ~3,500 lines. Keep 20% of speakers out as the test set.
3. **Fresh test set.** A new recorder pack with sentences that are not in training, so the numbers become honest.
4. **Better transliteration meanwhile.** Learn a word list from step 2 (English word → how IndicConformer spells it) and use it in `translit.py` instead of dictionary rules.
5. **English fallback only if needed.** If English stays clearly behind after step 2, add a second recogniser for English and pick by NLU confidence (measured +12 points overall here). Only if the GT6 has the time and memory for it (step 1).
6. **Fine-tune the recogniser last.** Fine-tuning IndicConformer on our recordings needs a GPU, NeMo, and 10+ hours of speech. Published work shows small gains from that much data, so it comes after steps 2 and 4. The model's RNNT decoder (better than CTC by ~1.3 WER points and supports keyword biasing for car words) is another option to test then.
7. **Shruti.** If Gem's team can run the same 656 files through Shruti, compare it against row "IndicConformer → v3-deva". Pick whichever wins; the rest of the plan stays the same.

What this plan does not promise: 98% from speech. Realistic target after steps 1–4: 80–85% right on unseen speech, with confirmations for risky actions.

## Update: out-of-the-box test, same 656 recordings (`nlu/eval/ideas_knn_policy.py`)

Idea: car commands are a closed set. Instead of trusting the free transcript, also look up the closest known sentence by sound (Devanagari folded to a rough phonetic key, character n-grams), excluding the line's own training sentence, and mix that vote with the NLU.

| Setup | All, top 1 | All, top 3 | English | Hindi | Hinglish | Own-words lines (English) |
|---|---|---|---|---|---|---|
| IndicConformer → NLU v3-deva | 64.5% | 76.2% | 50.3% | 82.9% | 77.4% | – |
| + phonetic match | 74.8% | 87.8% | 62.9% | 87.0% | 88.7% | 62.3% |
| + Whisper small as a second ear | **84.5%** | **94.7%** | 81.6% | 84.9% | 89.9% | 78.5% (top 3: 91.9%) |

Dialogue policy with IndicConformer + phonetic match only (act if sure, else show the top 3 on screen, else ask again): 86–88% of commands done right, 0–2% wrong actions, 11–12% "please say again".

Same caveats as above: prompts are training sentences (only the exact sentence was excluded from matching), 3 speakers, not measured on the GT6.
