# Vega NLU model report

- Parameters: 1.80M; intents: 102; training sentences: 49906
- Files: `vega_nlu.int8.onnx` 1.9 MB, `vega_nlu.model` 0.3 MB
- Best validation accuracy: 96.1%
- int8 ONNX time per sentence on this PC, 1 thread: median 0.28 ms (measure again on the GT6)
- Training settings: `{"data": "/tmp/claude-0/s/426976047440/scratchpad/v3/ds", "out": "/tmp/claude-0/s/426976047440/scratchpad/v3/m", "vocab": 1500, "dim": 192, "layers": 4, "heads": 4, "epochs": 30, "batch": 64, "lr": 0.0006, "seed": 7}`

The test sentences are human-written catalogue phrases the model never saw, not augmented copies.
### Test set, int8 ONNX model (what ships)

Accuracy: **95.1%** (541/569)

| Language | Accuracy | Count |
|---|---|---|
| en | 93.8% | 195 |
| hi | 91.8% | 171 |
| hinglish | 99.0% | 203 |

If the app acts only above a confidence and asks "Did you mean…?" below it:

| Confidence ≥ | Acted on | Correct when acted |
|---|---|---|
| 0.3 | 98.4% | 96.1% |
| 0.5 | 96.1% | 97.6% |
| 0.7 | 93.7% | 99.1% |
| 0.9 | 84.2% | 99.8% |

Not-a-command sentences recognised as such: 1/8; commands wrongly called not-a-command: 1

<details><summary>Misses</summary>

| Said | Expected | Model | Conf |
|---|---|---|---|
| नोटिफिकेशन पढ़ कर सुनाओ | msg.read | msg.followup | 0.42 |
| fan speed kam karo | hvac.fan.adjust | hvac.status | 0.45 |
| शीशा एक बार साफ करो | wiper.set | hvac.defrost | 0.67 |
| turn off daytime running lights | light.exterior | light.cabin | 0.60 |
| गाड़ी की पहचान संख्या दिखाओ | car.status.more | settings.open | 0.29 |
| वीगा की आवाज़ वाली लाइट बंद करो | light.extras | light.cabin | 0.43 |
| hmm | none | msg.followup | 0.38 |
| गाड़ी की पहचान संख्या बताओ | car.status.more | engine.status | 0.38 |
| mera dost bahut funny hai | none | assistant.smalltalk | 0.13 |
| turn on daytime running lights | light.exterior | light.cabin | 0.71 |
| show electric driving range | ev.status | hybrid.status | 0.87 |
| bharat ki rajdhani kya hai | none | nav.to | 0.58 |
| chai kaise banate hain | none | assistant.smalltalk | 0.65 |
| what is the meaning of life | none | engine.status | 0.25 |
| अभी कौन सा ईंधन चालू है | cng.status | car.status | 0.44 |
| वीगा की आवाज़ वाली लाइट बंद कर दो | light.extras | light.cabin | 0.76 |
| टंकी में कितना तेल है | car.status | nav.info | 0.81 |
| डायग्नोस्टिक फॉल्ट कोड बताओ | car.status.more | msg.draft | 0.29 |
| वीगा की आवाज़ 40 कर दो | assistant.settings | privacy.set | 0.37 |
| office ले चलो | nav.to | nav.saved | 0.94 |
| switch off daytime running lights | light.exterior | light.cabin | 0.64 |
| नमस्ते वेगा | assistant.smalltalk | msg.read | 0.37 |
| tell me about trip b distance | car.status.more | car.status | 0.55 |
| चाय कैसे बनाते हैं | none | assistant.smalltalk | 0.59 |
| open the maps from my location to shivaji nagar | nav.to | none | 0.65 |
| ईंधन टैंक की क्षमता दिखाओ | engine.status | car.status | 0.23 |
| tell me about the history of india | none | car.status.more | 0.45 |
| namaste | assistant.smalltalk | seat.memory | 0.20 |

</details>

### Test set, PyTorch model

Accuracy: **94.9%** (540/569)

| Language | Accuracy | Count |
|---|---|---|
| en | 93.3% | 195 |
| hi | 91.8% | 171 |
| hinglish | 99.0% | 203 |

If the app acts only above a confidence and asks "Did you mean…?" below it:

| Confidence ≥ | Acted on | Correct when acted |
|---|---|---|
| 0.3 | 98.6% | 95.9% |
| 0.5 | 96.1% | 97.6% |
| 0.7 | 93.5% | 99.1% |
| 0.9 | 84.7% | 99.8% |

Not-a-command sentences recognised as such: 1/8; commands wrongly called not-a-command: 1

<details><summary>Misses</summary>

| Said | Expected | Model | Conf |
|---|---|---|---|
| नोटिफिकेशन पढ़ कर सुनाओ | msg.read | msg.followup | 0.44 |
| fan speed kam karo | hvac.fan.adjust | hvac.status | 0.47 |
| शीशा एक बार साफ करो | wiper.set | hvac.defrost | 0.68 |
| turn off daytime running lights | light.exterior | light.cabin | 0.59 |
| गाड़ी की पहचान संख्या दिखाओ | car.status.more | settings.open | 0.26 |
| वीगा की आवाज़ वाली लाइट बंद करो | light.extras | light.cabin | 0.46 |
| hmm | none | msg.followup | 0.38 |
| गाड़ी की पहचान संख्या बताओ | car.status.more | engine.status | 0.37 |
| mera dost bahut funny hai | none | assistant.smalltalk | 0.11 |
| turn on daytime running lights | light.exterior | light.cabin | 0.72 |
| show electric driving range | ev.status | hybrid.status | 0.86 |
| bharat ki rajdhani kya hai | none | nav.to | 0.54 |
| chai kaise banate hain | none | assistant.smalltalk | 0.65 |
| what is the meaning of life | none | engine.status | 0.26 |
| अभी कौन सा ईंधन चालू है | cng.status | car.status | 0.47 |
| वीगा की आवाज़ वाली लाइट बंद कर दो | light.extras | light.cabin | 0.77 |
| टंकी में कितना तेल है | car.status | nav.info | 0.82 |
| डायग्नोस्टिक फॉल्ट कोड बताओ | car.status.more | msg.draft | 0.30 |
| tell me about 12 volt battery voltage | car.status | ev.status | 0.38 |
| वीगा की आवाज़ 40 कर दो | assistant.settings | privacy.set | 0.33 |
| office ले चलो | nav.to | nav.saved | 0.93 |
| switch off daytime running lights | light.exterior | light.cabin | 0.65 |
| नमस्ते वेगा | assistant.smalltalk | msg.read | 0.37 |
| tell me about trip b distance | car.status.more | car.status | 0.60 |
| चाय कैसे बनाते हैं | none | assistant.smalltalk | 0.56 |
| open the maps from my location to shivaji nagar | nav.to | none | 0.62 |
| ईंधन टैंक की क्षमता दिखाओ | engine.status | car.status | 0.23 |
| tell me about the history of india | none | car.status.more | 0.41 |
| namaste | assistant.smalltalk | seat.memory | 0.23 |

</details>
