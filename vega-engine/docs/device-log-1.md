# First device log (Voice Lab 0.3, 15 Dec 2026)

51 spoken commands (one speaker), 47 with 1 thread, 4 with 2. Device: not stated in the log (screenshot looked like a phone).

## Speed and memory (measured on the device)

| | Median | Max |
|---|---|---|
| IndicConformer, per command | 324 ms (0.10 × real time, 1 thread) | 537 ms |
| Whisper small, per command when used | 1,679 ms (0.61 × real time) | 3,295 ms |
| Wait after speech, IndicConformer only | 366 ms | |
| Wait after speech, with Whisper | 2,165 ms | 4,075 ms |
| App memory | 427 MB without Whisper, ~1,200 MB with | |
| Device free memory | ~1.3 GB (lowest 939 MB) | |

Bench (24 synthetic commands, 2 threads): IndicConformer 150 ms per command (0.06× real time), 23/24 right first try.

## Accuracy (feedback given on 43 commands)

- Right first try 23, right within the top 3 27, none of the 3 right 16. Many of the 16 are outside what Vega can do (check notifications, remind me at home, "how much will AI cost", noise, fragments) — for those, the right answer is "can't do that".
- Shown as "would do it" (ACT) and judged: 13, of which 12 right; the one wrong answer was "none" (not a risky action).
- Owner memory worked: "पिछले सीट पर का एसी ऑन करो" was shown as top-3 the first time, confirmed, and acted on directly the second time.

## Problems found and fixed in 0.4

1. **Whisper's automatic language** produced Chinese, Urdu, Tamil, Telugu and Tibetan text, and cut Hindi short. Fix: Whisper is now English-only, and by default runs only when the command sounds English (≥30% English words) — on the 656 recordings that keeps 88.8% done right while running Whisper on 15% of commands instead of 48%.
2. **Conversational openers** ("मैं ये कह रहा था कि…") made the NLU answer "none" with 92% confidence. **Spelling**: the recogniser writes "डोर्स", our training had "डॉर्ज़". **Spoken English numbers** ("नाइन सिक्स फाइव") were never in training. Fix: NLU v4 (`nlu/augment_deva.py`): 20,000 Devanagari copies with the recogniser's spelling variants, 7,429 sentences with openers, 1,562 with spoken numbers.
   - Device-log commands (27 in scope, NLU alone): v3 9/27 → **v4 15/27**.
   - Held-out test set 95.1% → 95.4%; 656 recordings, done right 89.0% → 89.8%; hand-written real-life check 81.2% → 78.8% (2 of 85).

## Still wrong (next work)

"ए सी ऑन", "आवाज बंद करो", "टर्न ऑफ द वॉल्यूम", "ओपन द ग्लास", "सीट फॉरवर्ड एंड एसी" (two commands in one), "क्या आसपास कोई सुपरमार्केट है", "डायल करो …" with spoken digits, "मैसेज रोहन दट …". Most are short Devanagari-English commands: the fix is real device transcripts in training (the recorder loop), not more rules.

## Light second ear (after "two models is very slow")

656 recordings, NLU v4, IndicConformer first, risk tiers, test speakers. Speed measured here on 1 thread; "on the GT6" is scaled from the device log (IndicConformer 0.096× and Whisper small 0.61× real time there).

| Second ear | Size | Done right (whenever unsure) | Done right (English-sounding only) | Time per 3 s command, PC 1 thread | Estimated on the GT6 |
|---|---|---|---|---|---|
| none | – | 86.7% | 86.7% | – | – |
| NeMo conformer small (CTC) | 45 MB | 86.2% | 87.2% | 0.06 s | ~0.15 s |
| Zipformer en | 68 MB | 83.9% | 86.5% | 0.06 s | ~0.15 s |
| Moonshine tiny | 119 MB | 85.2% | 87.2% | 0.05 s | ~0.1 s |
| **Whisper tiny.en** | **103 MB** | **88.0%** | **88.0%** | 0.28 s | **~0.5 s** |
| Whisper base.en | 160 MB | 88.5% | 88.0% | 0.46 s | ~0.9 s |
| Whisper small | 375 MB | 89.8% | 88.8% | 1.23 s | ~1.8 s (measured) |

With NLU v4, IndicConformer alone is already 86.7%. The tiny non-Whisper models add nothing (they write Hinglish as English nonsense). Whisper tiny.en keeps most of Whisper small's gain (88.0 vs 88.8–89.8%) at a quarter of the size and about a third of the time. Voice Lab 0.5 uses it by default and keeps only one Whisper in memory.
