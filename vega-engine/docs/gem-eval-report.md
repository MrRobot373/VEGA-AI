# Vega NLU on the Gem external evaluation (6,000 sentences)

Model: `nlu-v2` (int8 ONNX). Scored at action level: the prediction is right when it is one of the actions listed for that Gem intent in `nlu/eval/gem_map.py`. None of these sentences was used in training.

- Sentences with a matching Vega action: **5343** of 6000; the other 657 are intents Vega has no action for (Wi-Fi, Bluetooth, shuffle/repeat, calculator, news, dialogue-manager and safety cases).

## Result on the 5343 mapped sentences: **13.4%** (717/5343)

| Language | Accuracy | Sentences |
|---|---|---|
| English | 10.6% | 1781 |
| Hindi | 9.2% | 1781 |
| Hinglish | 20.5% | 1781 |

If Gem acts only above a confidence and asks "Did you mean...?" below it:

| Confidence ≥ | Acted on | Right when acted on |
|---|---|---|
| 0.3 | 87.9% | 12.3% |
| 0.5 | 74.9% | 10.6% |
| 0.7 | 59.6% | 7.7% |
| 0.9 | 32.3% | 3.5% |

Right answer within the top 3: 37.4%

## By kind of sentence

| Style | Accuracy | Sentences |
|---|---|---|
| Owner manual retrieval | 0.0% | 375 |
| Local POI request | 0.0% | 120 |
| New destination entity | 1.0% | 210 |
| New contact entity | 1.0% | 105 |
| Installed app launch | 1.3% | 75 |
| Frequency slot | 1.3% | 75 |
| Message dictation | 1.9% | 105 |
| Live vehicle query | 5.5% | 561 |
| Specific driving scenario | 7.9% | 114 |
| Connectivity boundary | 8.3% | 12 |
| Conversational action | 8.9% | 1398 |
| State query | 13.4% | 516 |
| Situation + request | 14.6% | 378 |
| Named offline track | 15.2% | 165 |
| Contrast / edge case | 16.7% | 78 |
| Natural specific request | 17.6% | 51 |
| Direct / conversational | 34.0% | 633 |
| Numeric slot request | 37.8% | 312 |
| Zone-specific control | 66.7% | 60 |

## By group of commands

| Category | Accuracy | Sentences |
|---|---|---|
| MANUAL_RAG | 0.0% | 375 |
| APPS | 1.3% | 75 |
| NAVIGATION | 2.6% | 384 |
| COMMUNICATION | 3.8% | 339 |
| VEHICLE_INFO | 5.2% | 594 |
| GENERAL | 6.2% | 48 |
| DIALOGUE | 7.1% | 84 |
| MEDIA | 11.6% | 648 |
| EV | 11.9% | 168 |
| IVI | 16.4% | 354 |
| BODY | 19.3% | 1089 |
| HVAC | 24.3% | 897 |
| COMFORT | 25.0% | 288 |

## Weakest Gem intents (at least 6 sentences)

| Gem intent | Accuracy | Sentences | Most common wrong answer |
|---|---|---|---|
| ASSISTANT_HELP | 0.0% | 6 | none (6) |
| ASSISTANT_IDENTITY | 0.0% | 6 | none (5), car.status.more (1) |
| CONFIRM_NO | 0.0% | 6 | none (4), media.control (1) |
| CONFIRM_YES | 0.0% | 9 | none (4), media.control (1) |
| DARK_MODE_STATUS | 0.0% | 33 | none (26), car.status.more (2) |
| DOOR_UNLOCK | 0.0% | 30 | none (27), door.safety (2) |
| FRUNK_CLOSE | 0.0% | 33 | none (27), win.adjust (2) |
| FRUNK_OPEN | 0.0% | 33 | none (31), engine.auto_stop (1) |
| GET_CHARGE_TIME | 0.0% | 33 | none (33) |
| GET_DOOR_STATUS | 0.0% | 6 | none (5), diesel.status (1) |
| GET_ENERGY_CONSUMPTION | 0.0% | 27 | none (27) |
| GET_FUEL_LEVEL | 0.0% | 33 | none (28), engine.status (4) |
| GET_ODOMETER | 0.0% | 33 | none (32), diesel.status (1) |
| GET_RANGE | 0.0% | 33 | none (30), diesel.status (2) |
| GET_TRIP_A | 0.0% | 33 | none (32), diesel.status (1) |
| GET_TRIP_B | 0.0% | 33 | none (31), car.status.more (2) |
| GET_TYRE_PRESSURE | 0.0% | 30 | none (30) |
| GET_WARNINGS | 0.0% | 9 | none (8), engine.status (1) |
| HEADLIGHT_STATUS | 0.0% | 33 | none (28), privacy.set (1) |
| HVAC_FAN_INCREASE | 0.0% | 33 | none (30), hvac.fan.set (2) |
| MEDIA_NEXT | 0.0% | 27 | none (20), media.play (7) |
| NAV_FIND_NEARBY | 0.0% | 120 | none (117), media.play (1) |
| NAV_GET_ETA | 0.0% | 9 | none (9) |
| PHONE_READ_MESSAGES | 0.0% | 27 | none (26), msg.draft (1) |
| PHONE_REJECT_CALL | 0.0% | 30 | none (30) |

## Most common confusions (what it said instead)

| Gem intent → right action | Model said | Count |
|---|---|---|
| VEHICLE_MANUAL_QUERY → manual.ask | none | 369 |
| NAVIGATE_DESTINATION → nav.saved/nav.to | none | 207 |
| MEDIA_PLAY_SONG → media.play | none | 138 |
| NAV_FIND_NEARBY → nav.nearby | none | 117 |
| MESSAGE_COMPOSE → msg.draft | none | 103 |
| PHONE_CALL_CONTACT → call.dial/call.place | none | 97 |
| APP_OPEN → app.open | none | 60 |
| HVAC_SET_TEMPERATURE → hvac.temp.set | none | 52 |
| RADIO_TUNE → media.source | none | 51 |
| VOLUME_SET → volume.set | none | 40 |
| GET_CHARGE_TIME → ev.status | none | 33 |
| REPEAT_RESPONSE → assistant.control | none | 33 |
| GET_ODOMETER → car.status | none | 32 |
| GET_TRIP_A → car.status | none | 32 |
| CHARGE_PORT_OPEN → boot.set | none | 31 |
| TRUNK_OPEN → boot.set | none | 31 |
| FRUNK_OPEN → boot.set | none | 31 |
| GET_FUEL_ECONOMY → engine.status | none | 31 |
| GET_TRIP_B → car.status | none | 31 |
| HVAC_FAN_INCREASE → hvac.fan.adjust | none | 30 |
| HVAC_FAN_DECREASE → hvac.fan.adjust | none | 30 |
| CHARGE_PORT_CLOSE → boot.set | none | 30 |
| GLOVEBOX_OPEN → boot.set | none | 30 |
| PHONE_END_CALL → call.control | none | 30 |
| GET_TYRE_PRESSURE → car.status | none | 30 |

## The 657 sentences Vega has no action for (information only)

What the model answered. For these, the best answers are `none`, or a refusal handled by the dialogue manager.

| Gem intent | Sentences | Said `none` | Most common answer |
|---|---|---|---|
| MULTI_ACTION | 45 | 35.6% | none |
| SHUFFLE_STATUS | 33 | 87.9% | none |
| WIFI_OFF | 33 | 69.7% | none |
| WIFI_STATUS | 33 | 81.8% | none |
| HOTSPOT_STATUS | 33 | 93.9% | none |
| BLUETOOTH_ON | 33 | 51.5% | none |
| SHUFFLE_OFF | 33 | 84.8% | none |
| REPEAT_STATUS | 33 | 87.9% | none |
| SHUFFLE_ON | 33 | 72.7% | none |
| REPEAT_OFF | 33 | 75.8% | none |
| REPEAT_ON | 33 | 72.7% | none |
| APP_BACK | 33 | 93.9% | none |
| HOTSPOT_ON | 33 | 90.9% | none |
| HOTSPOT_OFF | 33 | 84.8% | none |
| BLUETOOTH_OFF | 33 | 57.6% | none |
| WIFI_ON | 30 | 63.3% | none |
| BLUETOOTH_STATUS | 30 | 66.7% | none |
| CLARIFY_REQUIRED | 18 | 44.4% | none |
| URGENT_SAFETY_TRIAGE | 15 | 93.3% | none |
| NEGATED_REQUEST | 15 | 60.0% | none |
| CORRECTION | 15 | 53.3% | none |
| CALCULATE | 9 | 100.0% | none |
| UNSUPPORTED_SAFETY_ACTION | 9 | 100.0% | none |
| ONLINE_SPORTS | 3 | 33.3% | none |
| ONLINE_NEWS | 3 | 100.0% | none |
| GENERAL_KNOWLEDGE | 3 | 100.0% | none |

Of these, 21 (3.2%) got a confident (≥0.7) answer that is a real command, so Gem would act on something the user did not ask for. Most are near-neighbours of a command Vega does have.


## Why the score is low: sentence length

| Tokens in the sentence | Sentences | Accuracy |
|---|---|---|
| up to 10 (short command) | 172 | 75.0% |
| 11–20 | 1868 | 28.0% |
| 21–31 | 2332 | 2.4% |
| 32 or more (cut off by the model) | 971 | 0.9% |

Our training sentences are short commands ("wipers on", "set volume to 23"). The Gem set is mostly long, wordy sentences with a situation or a clarification added ("Relative adjustment nahi, exact 23 percent audio level chahiye"). The model has never seen that style, so it answers `none`. It also has a hard 32-token limit. This is a gap in training data style, not a broken model. Do not train on this workbook; build a new, separate set of long sentences for training and keep this one unseen.
