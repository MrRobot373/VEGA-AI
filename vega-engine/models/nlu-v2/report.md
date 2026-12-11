# Vega NLU model report

- Parameters: 1.70M; intents: 102; training sentences: 29906
- Files: `vega_nlu.int8.onnx` 1.8 MB, `vega_nlu.model` 0.3 MB
- Best validation accuracy: 94.6%
- int8 ONNX time per sentence on this PC, 1 thread: median 0.27 ms (measure again on the GT6)
- Training settings: `{"data": "/tmp/claude-0/s/426976047440/scratchpad/rt/dsD", "out": "/tmp/claude-0/s/426976047440/scratchpad/rt/mD", "vocab": 1000, "dim": 192, "layers": 4, "heads": 4, "epochs": 30, "batch": 64, "lr": 0.0006, "seed": 7}`

The test sentences are human-written catalogue phrases the model never saw, not augmented copies.
### Test set, int8 ONNX model (what ships)

Accuracy: **93.0%** (529/569)

| Language | Accuracy | Count |
|---|---|---|
| en | 92.8% | 195 |
| hi | 89.5% | 171 |
| hinglish | 96.1% | 203 |

If the app acts only above a confidence and asks "Did you mean…?" below it:

| Confidence ≥ | Acted on | Correct when acted |
|---|---|---|
| 0.3 | 97.7% | 94.6% |
| 0.5 | 94.6% | 96.3% |
| 0.7 | 88.9% | 97.6% |
| 0.9 | 70.5% | 99.3% |

Not-a-command sentences recognised as such: 0/8; commands wrongly called not-a-command: 2

<details><summary>Misses</summary>

| Said | Expected | Model | Conf |
|---|---|---|---|
| नोटिफिकेशन पढ़ कर सुनाओ | msg.read | msg.followup | 0.19 |
| duniya ka sabse bada desh kaunsa hai | none | assistant.smalltalk | 0.25 |
| शीशा एक बार साफ करो | wiper.set | washer.spray | 0.75 |
| turn off daytime running lights | light.exterior | light.extras | 0.47 |
| बास 3 कर दो | media.audio_settings | msg.followup | 0.23 |
| गाड़ी की पहचान संख्या दिखाओ | car.status.more | manual.ask | 0.47 |
| वीगा की आवाज़ वाली लाइट बंद करो | light.extras | light.cabin | 0.88 |
| podcast activate kar do | media.source | media.app | 0.25 |
| चार्जिंग सीमा 80 कर दो | ev.charge_limit | ev.charge | 0.37 |
| ट्रिप ए की दूरी बताओ | car.status | car.status.more | 0.97 |
| activate podcasts | media.source | media.app | 0.43 |
| hmm | none | seat.move | 0.84 |
| आराम वाली थीम चुनो | cabin.theme | display.mode | 0.73 |
| गाड़ी की पहचान संख्या बताओ | car.status.more | manual.ask | 0.61 |
| hybrid mode dikhao | hybrid.status | hybrid.mode | 0.66 |
| mera dost bahut funny hai | none | manual.ask | 0.24 |
| turn on daytime running lights | light.exterior | light.extras | 0.54 |
| डायग्नोस्टिक फॉल्ट कोड दिखाओ | car.status.more | diesel.status | 0.63 |
| bharat ki rajdhani kya hai | none | ev.feature | 0.09 |
| chai kaise banate hain | none | manual.ask | 0.46 |
| what is the meaning of life | none | msg.read | 0.57 |
| अभी कौन सा ईंधन चालू है | cng.status | car.status | 0.74 |
| वीगा की आवाज़ वाली लाइट बंद कर दो | light.extras | light.cabin | 0.87 |
| sneha ko call karo | call.place | call.control | 0.73 |
| डायग्नोस्टिक फॉल्ट कोड बताओ | car.status.more | diesel.status | 0.65 |
| वीगा की आवाज़ 40 कर दो | assistant.settings | volume.set | 0.53 |
| suresh bhai ko whatsapp karo ki late ho jaunga | msg.draft | none | 0.22 |
| navigation cancel karo | nav.stop | app.close | 0.49 |
| office ले चलो | nav.to | nav.saved | 0.98 |
| music ki awaaz badhao | volume.adjust | media.play | 0.93 |
| tell me about active warnings | car.status | car.status.more | 0.31 |
| switch off daytime running lights | light.exterior | engine.auto_stop | 0.42 |
| चाय कैसे बनाते हैं | none | manual.ask | 0.22 |
| open the maps from my location to shivaji nagar | nav.to | none | 0.78 |
| ईंधन टैंक की क्षमता दिखाओ | engine.status | car.status | 0.88 |
| change mood lighting to red | light.ambient.color | light.ambient.power | 0.32 |
| गाने की आवाज़ बढ़ाओ | volume.adjust | media.info | 0.67 |
| tell me about the history of india | none | car.status.more | 0.19 |
| namaste | assistant.smalltalk | light.ambient.brightness | 0.20 |
| hybrid mode batao | hybrid.status | hybrid.mode | 0.40 |

</details>

### Test set, PyTorch model

Accuracy: **93.0%** (529/569)

| Language | Accuracy | Count |
|---|---|---|
| en | 92.8% | 195 |
| hi | 89.5% | 171 |
| hinglish | 96.1% | 203 |

If the app acts only above a confidence and asks "Did you mean…?" below it:

| Confidence ≥ | Acted on | Correct when acted |
|---|---|---|
| 0.3 | 97.5% | 94.8% |
| 0.5 | 94.7% | 96.1% |
| 0.7 | 88.9% | 97.6% |
| 0.9 | 70.3% | 99.2% |

Not-a-command sentences recognised as such: 0/8; commands wrongly called not-a-command: 2

<details><summary>Misses</summary>

| Said | Expected | Model | Conf |
|---|---|---|---|
| नोटिफिकेशन पढ़ कर सुनाओ | msg.read | msg.followup | 0.19 |
| duniya ka sabse bada desh kaunsa hai | none | assistant.smalltalk | 0.25 |
| शीशा एक बार साफ करो | wiper.set | washer.spray | 0.73 |
| turn off daytime running lights | light.exterior | light.extras | 0.47 |
| बास 3 कर दो | media.audio_settings | msg.followup | 0.23 |
| गाड़ी की पहचान संख्या दिखाओ | car.status.more | manual.ask | 0.47 |
| वीगा की आवाज़ वाली लाइट बंद करो | light.extras | light.cabin | 0.88 |
| podcast activate kar do | media.source | media.app | 0.26 |
| चार्जिंग सीमा 80 कर दो | ev.charge_limit | ev.charge | 0.35 |
| ट्रिप ए की दूरी बताओ | car.status | car.status.more | 0.97 |
| activate podcasts | media.source | media.app | 0.44 |
| hmm | none | seat.move | 0.84 |
| आराम वाली थीम चुनो | cabin.theme | display.mode | 0.72 |
| गाड़ी की पहचान संख्या बताओ | car.status.more | manual.ask | 0.60 |
| hybrid mode dikhao | hybrid.status | hybrid.mode | 0.67 |
| mera dost bahut funny hai | none | manual.ask | 0.22 |
| turn on daytime running lights | light.exterior | light.extras | 0.55 |
| डायग्नोस्टिक फॉल्ट कोड दिखाओ | car.status.more | diesel.status | 0.62 |
| bharat ki rajdhani kya hai | none | ev.feature | 0.09 |
| chai kaise banate hain | none | manual.ask | 0.49 |
| what is the meaning of life | none | msg.read | 0.56 |
| अभी कौन सा ईंधन चालू है | cng.status | car.status | 0.74 |
| वीगा की आवाज़ वाली लाइट बंद कर दो | light.extras | light.cabin | 0.87 |
| sneha ko call karo | call.place | call.control | 0.74 |
| डायग्नोस्टिक फॉल्ट कोड बताओ | car.status.more | diesel.status | 0.64 |
| वीगा की आवाज़ 40 कर दो | assistant.settings | volume.set | 0.52 |
| suresh bhai ko whatsapp karo ki late ho jaunga | msg.draft | none | 0.23 |
| navigation cancel karo | nav.stop | app.close | 0.50 |
| office ले चलो | nav.to | nav.saved | 0.98 |
| music ki awaaz badhao | volume.adjust | media.play | 0.93 |
| tell me about active warnings | car.status | car.status.more | 0.30 |
| switch off daytime running lights | light.exterior | engine.auto_stop | 0.43 |
| चाय कैसे बनाते हैं | none | manual.ask | 0.22 |
| open the maps from my location to shivaji nagar | nav.to | none | 0.78 |
| ईंधन टैंक की क्षमता दिखाओ | engine.status | car.status | 0.89 |
| change mood lighting to red | light.ambient.color | light.ambient.power | 0.32 |
| गाने की आवाज़ बढ़ाओ | volume.adjust | media.info | 0.66 |
| tell me about the history of india | none | car.status.more | 0.19 |
| namaste | assistant.smalltalk | light.ambient.brightness | 0.22 |
| hybrid mode batao | hybrid.status | hybrid.mode | 0.40 |

</details>
