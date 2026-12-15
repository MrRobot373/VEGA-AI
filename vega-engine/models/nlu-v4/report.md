# Vega NLU model report

- Parameters: 1.80M; intents: 102; training sentences: 58897
- Files: `vega_nlu.int8.onnx` 1.9 MB, `vega_nlu.model` 0.3 MB
- Best validation accuracy: 95.8%
- int8 ONNX time per sentence on this PC, 1 thread: median 0.31 ms (measure again on the GT6)
- Training settings: `{"data": "/tmp/claude-0/s/426976047440/scratchpad/v4/ds", "out": "/tmp/claude-0/s/426976047440/scratchpad/v4/m", "vocab": 1500, "dim": 192, "layers": 4, "heads": 4, "epochs": 30, "batch": 64, "lr": 0.0006, "seed": 7}`

The test sentences are human-written catalogue phrases the model never saw, not augmented copies.
### Test set, int8 ONNX model (what ships)

Accuracy: **95.4%** (543/569)

| Language | Accuracy | Count |
|---|---|---|
| en | 94.9% | 195 |
| hi | 91.8% | 171 |
| hinglish | 99.0% | 203 |

If the app acts only above a confidence and asks "Did you mean…?" below it:

| Confidence ≥ | Acted on | Correct when acted |
|---|---|---|
| 0.3 | 98.6% | 96.3% |
| 0.5 | 96.7% | 97.1% |
| 0.7 | 93.8% | 97.9% |
| 0.9 | 81.7% | 99.4% |

Not-a-command sentences recognised as such: 1/8; commands wrongly called not-a-command: 1

<details><summary>Misses</summary>

| Said | Expected | Model | Conf |
|---|---|---|---|
| abhi kaunse fuel pe chal rahi hai | cng.status | engine.status | 0.87 |
| शीशा एक बार साफ करो | wiper.set | washer.spray | 0.85 |
| मोटर का तापमान दिखाओ | ev.status | hybrid.status | 0.76 |
| पहुँचने में कितना समय है ज़रा | nav.info | manual.ask | 0.82 |
| गाड़ी की पहचान संख्या दिखाओ | car.status.more | manual.ask | 0.83 |
| वीगा की आवाज़ वाली लाइट बंद करो | light.extras | light.cabin | 0.24 |
| ट्रिप ए की दूरी बताओ | car.status | car.status.more | 0.91 |
| hmm | none | light.ambient.brightness | 0.26 |
| गाड़ी की पहचान संख्या बताओ | car.status.more | manual.ask | 0.37 |
| mera dost bahut funny hai | none | wiper.set | 0.18 |
| डायग्नोस्टिक फॉल्ट कोड दिखाओ | car.status.more | nav.route | 0.68 |
| show electric driving range | ev.status | hybrid.status | 0.59 |
| bharat ki rajdhani kya hai | none | car.status.more | 0.12 |
| chai kaise banate hain | none | assistant.smalltalk | 0.76 |
| what is the meaning of life | none | msg.read | 0.64 |
| वीगा की आवाज़ वाली लाइट बंद कर दो | light.extras | light.cabin | 0.33 |
| डायग्नोस्टिक फॉल्ट कोड बताओ | car.status.more | nav.route | 0.25 |
| वीगा की आवाज़ 40 कर दो | assistant.settings | volume.set | 0.72 |
| office ले चलो | nav.to | nav.saved | 0.93 |
| tell me about active warnings | car.status | car.status.more | 0.91 |
| चाय कैसे बनाते हैं | none | assistant.smalltalk | 0.66 |
| open the maps from my location to shivaji nagar | nav.to | none | 0.87 |
| tell me about combined driving range | hybrid.status | ev.status | 0.40 |
| नहीं रद्द करो | dialog.answer | msg.followup | 0.42 |
| tell me about the history of india | none | diesel.status | 0.35 |
| namaste | assistant.smalltalk | msg.read | 0.58 |

</details>

### Test set, PyTorch model

Accuracy: **95.4%** (543/569)

| Language | Accuracy | Count |
|---|---|---|
| en | 94.9% | 195 |
| hi | 91.8% | 171 |
| hinglish | 99.0% | 203 |

If the app acts only above a confidence and asks "Did you mean…?" below it:

| Confidence ≥ | Acted on | Correct when acted |
|---|---|---|
| 0.3 | 98.6% | 96.3% |
| 0.5 | 96.7% | 97.1% |
| 0.7 | 93.8% | 98.1% |
| 0.9 | 81.7% | 99.4% |

Not-a-command sentences recognised as such: 1/8; commands wrongly called not-a-command: 1

<details><summary>Misses</summary>

| Said | Expected | Model | Conf |
|---|---|---|---|
| abhi kaunse fuel pe chal rahi hai | cng.status | engine.status | 0.86 |
| शीशा एक बार साफ करो | wiper.set | washer.spray | 0.86 |
| मोटर का तापमान दिखाओ | ev.status | hybrid.status | 0.76 |
| पहुँचने में कितना समय है ज़रा | nav.info | manual.ask | 0.82 |
| गाड़ी की पहचान संख्या दिखाओ | car.status.more | manual.ask | 0.84 |
| वीगा की आवाज़ वाली लाइट बंद करो | light.extras | light.cabin | 0.27 |
| ट्रिप ए की दूरी बताओ | car.status | car.status.more | 0.91 |
| hmm | none | light.ambient.brightness | 0.26 |
| गाड़ी की पहचान संख्या बताओ | car.status.more | manual.ask | 0.38 |
| mera dost bahut funny hai | none | wiper.set | 0.18 |
| डायग्नोस्टिक फॉल्ट कोड दिखाओ | car.status.more | nav.route | 0.67 |
| show electric driving range | ev.status | hybrid.status | 0.59 |
| bharat ki rajdhani kya hai | none | car.status.more | 0.13 |
| chai kaise banate hain | none | assistant.smalltalk | 0.74 |
| what is the meaning of life | none | msg.read | 0.63 |
| वीगा की आवाज़ वाली लाइट बंद कर दो | light.extras | light.cabin | 0.33 |
| डायग्नोस्टिक फॉल्ट कोड बताओ | car.status.more | nav.route | 0.24 |
| वीगा की आवाज़ 40 कर दो | assistant.settings | volume.set | 0.70 |
| office ले चलो | nav.to | nav.saved | 0.93 |
| tell me about active warnings | car.status | car.status.more | 0.91 |
| चाय कैसे बनाते हैं | none | assistant.smalltalk | 0.67 |
| open the maps from my location to shivaji nagar | nav.to | none | 0.87 |
| tell me about combined driving range | hybrid.status | ev.status | 0.40 |
| नहीं रद्द करो | dialog.answer | msg.followup | 0.44 |
| tell me about the history of india | none | diesel.status | 0.38 |
| namaste | assistant.smalltalk | msg.read | 0.57 |

</details>
