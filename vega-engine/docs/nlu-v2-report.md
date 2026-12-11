# Vega NLU model v2: trained with the 15k generated sentences

Same model as v1 (1.70M parameters, int8 ONNX 1.8 MB, about 0.3 ms per sentence on a PC, 1 thread).
New: 102 labels (101 scope actions + "none"), and 14,915 sentences written by Cursor's agent from the
`generate.py --export` prompts, each checked by `generate.py --import`. A few hundred were removed by hand for
unnatural wording (EV charging, rewritten) or clashes between actions ("awaaz badhao" for Gem's own voice,
"ruk jao" as a "no" answer).

## Results

| Test | v1 (no generated data) | halfway (125 of 240 files) | v2 (all 240) |
|---|---|---|---|
| Catalogue test phrases (569, human-written menu-style) | 92.4% | 93.3% | 93.0% |
| Real-life: climate, windows, doors (40) | 13 | 31 | **35** |
| Real-life: music, navigation (20) | 7 | 16 | **16** |
| Real-life: EV, seats, lights, phone, "not a command" (25) | 16 | 17 | **22** |
| **Real-life total (85)** | **36 (42%)** | **64 (75%)** | **73 (86%)** |
| Real-life, confident (≥0.7): acted / correct | 28 / 24 | 59 / 51 | **66 / 61 (92%)** |

The real-life sentences are in `nlu/data/eval/real_life.tsv`: written by hand, never used for training.

## Still wrong in v2 (targets for small top-ups)

| Sentence | Got | Should be |
|---|---|---|
| pankha thoda tez karo | volume.adjust 69% | hvac.fan.adjust |
| bass thoda badhao | volume.adjust 62% | media.audio_settings |
| kitni range bachi hai | cng.status 70% | ev.status / car.status (the capability gate drops CNG on an EV) |
| navigation band karo | app.close 91% | nav.stop |
| passenger window neeche karo | win.adjust 80% | win.set |
| mujhe thand lag rahi hai | hvac.power 42% | hvac.temp.adjust |
| koi achha sa gaana lagao | win.stop 17% | media.play |
| sheeshe band kar do parking hai | nav.nearby 54% | mirror.fold |
| mere bhai ki gaadi mein sunroof hai / mere dost ki car mein massage seat hai | manual.ask 78% / seat.massage 51% | none |
| pichli baar charging mein bahut time laga | ev.schedule 73% | none |

Most are pairs of actions sharing words (tez/badhao: fan, volume, bass; band karo: navigation, app) and
"none" sentences that name a feature. The next gain comes from real speech through Shruti (README step 3)
plus 30-60 targeted sentences for the rows above, not from more bulk generation.
