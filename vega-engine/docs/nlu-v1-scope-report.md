# Vega NLU model v1 report (scope actions, catalogue phrases only, before LLM generation)

- Parameters: 1.70M; intents: 80; training sentences: 15026
- Files: `vega_nlu.int8.onnx` 1.8 MB, `vega_nlu.model` 0.3 MB
- Best validation accuracy: 93.3%
- int8 ONNX time per sentence on this PC, 1 thread: median 0.29 ms (measure again on the GT6)
- Training settings: `{"data": "/home/user/VEGA-AI/vega-engine/out/dataset", "out": "/home/user/VEGA-AI/vega-engine/out/model", "vocab": 1000, "dim": 192, "layers": 4, "heads": 4, "epochs": 30, "batch": 64, "lr": 0.0006, "seed": 7}`

The test sentences are human-written catalogue phrases the model never saw, not augmented copies.
### Test set, int8 ONNX model (what ships)

Accuracy: **92.8%** (529/570)

| Language | Accuracy | Count |
|---|---|---|
| en | 95.1% | 204 |
| hi | 87.9% | 198 |
| hinglish | 95.8% | 168 |

If the app acts only above a confidence and asks "Did you mean…?" below it:

| Confidence ≥ | Acted on | Correct when acted |
|---|---|---|
| 0.3 | 94.9% | 96.3% |
| 0.5 | 92.1% | 97.3% |
| 0.7 | 90.0% | 98.2% |
| 0.9 | 78.6% | 99.8% |

Not-a-command sentences recognised as such: 1/8; commands wrongly called not-a-command: 3

<details><summary>Misses</summary>

| Said | Expected | Model | Conf |
|---|---|---|---|
| mera dost bahut funny hai | none | assistant.smalltalk | 0.64 |
| गाना खोजो | media.play | media.control | 0.21 |
| भारत की राजधानी क्या है | none | assistant.smalltalk | 0.24 |
| डीपीएफ में कालिख का स्तर बताओ | diesel | car.status | 0.60 |
| don t do it | dialog.answer | assistant.smalltalk | 0.14 |
| डार्क थीम चालू करो | display.mode | cabin.theme | 0.25 |
| अलविदा | assistant.smalltalk | door.extras | 0.14 |
| v2l off karo | ev | hvac.extras | 0.34 |
| please guest profile select karo | assistant.settings | media.app | 0.19 |
| स्थान तक रास्ता दिखाओ | nav.to | nav.route | 0.50 |
| बैटरी होल्ड मोड चालू करो | hybrid | security.mode | 0.41 |
| ऑनलाइन संगीत चुनो | media.source | light.exterior | 0.42 |
| hmm | none | assistant.smalltalk | 0.30 |
| यूट्यूब खोलो | app.open | ev | 0.07 |
| अंदर की लाइट हरी करो | light.ambient.color | ev | 0.38 |
| आराम वाली थीम चुनो | cabin.theme | display.mode | 0.76 |
| सर्विस सेंटर खोजो | nav.nearby | door.lock | 0.04 |
| take me to hinjewadi | nav.to | none | 0.54 |
| गाना खोजो ज़रा | media.play | media.control | 0.16 |
| लाइट थीम चालू करो | display.mode | cabin.theme | 0.21 |
| namaste | assistant.smalltalk | assistant.control | 0.27 |
| activate regeneration view | ev | display.mode | 0.89 |
| रोहन को टेलीग्राम पर लिखो कि मैं पहुँच गया | msg.draft | none | 0.12 |
| यात्रा का समय दिखाओ | car.status.more | car.status | 0.65 |
| petrol mode on karo | fuel.cng | security.mode | 0.90 |
| टोल वाले रास्ते से बचो ज़रा | nav.route | light.extras | 0.20 |
| आज का मैच कौन जीता | none | fuel.cng | 0.66 |
| show fuel level | car.status | engine.details | 0.76 |
| yeh movie bahut acchi thi | none | hvac.temp.set | 0.10 |
| vin dikhao | car.status.more | car.status | 0.90 |
| डायग्नोस्टिक फॉल्ट कोड दिखाओ | car.status.more | car.status | 0.16 |
| tell me about fuel level | car.status | engine.details | 0.88 |
| downloaded songs chalao | media.play | media.favorite | 0.25 |
| वेब ब्राउज़र चुनो | media.app | display.mode | 0.14 |
| write a poem about rain | none | car.status | 0.78 |
| वेब ब्राउज़र चालू करो | media.app | dialog.answer | 0.04 |
| cricket ke rules samjhao | none | hvac.temp.set | 0.18 |
| गाना चलाओ | media.play | media.control | 0.71 |
| ऑनलाइन संगीत चालू करो | media.source | light.exterior | 0.38 |
| नमस्ते वेगा | assistant.smalltalk | none | 0.25 |
| vin batao | car.status.more | car.status | 0.90 |

</details>

### Test set, PyTorch model

Accuracy: **92.8%** (529/570)

| Language | Accuracy | Count |
|---|---|---|
| en | 95.1% | 204 |
| hi | 87.9% | 198 |
| hinglish | 95.8% | 168 |

If the app acts only above a confidence and asks "Did you mean…?" below it:

| Confidence ≥ | Acted on | Correct when acted |
|---|---|---|
| 0.3 | 94.9% | 96.3% |
| 0.5 | 92.1% | 97.3% |
| 0.7 | 90.0% | 98.2% |
| 0.9 | 78.8% | 99.8% |

Not-a-command sentences recognised as such: 1/8; commands wrongly called not-a-command: 3

<details><summary>Misses</summary>

| Said | Expected | Model | Conf |
|---|---|---|---|
| mera dost bahut funny hai | none | assistant.smalltalk | 0.64 |
| गाना खोजो | media.play | media.control | 0.21 |
| भारत की राजधानी क्या है | none | assistant.smalltalk | 0.24 |
| डीपीएफ में कालिख का स्तर बताओ | diesel | car.status | 0.59 |
| don t do it | dialog.answer | assistant.smalltalk | 0.14 |
| डार्क थीम चालू करो | display.mode | cabin.theme | 0.25 |
| अलविदा | assistant.smalltalk | door.extras | 0.14 |
| v2l off karo | ev | hvac.extras | 0.34 |
| please guest profile select karo | assistant.settings | media.app | 0.20 |
| स्थान तक रास्ता दिखाओ | nav.to | nav.route | 0.50 |
| बैटरी होल्ड मोड चालू करो | hybrid | security.mode | 0.41 |
| ऑनलाइन संगीत चुनो | media.source | light.exterior | 0.43 |
| hmm | none | assistant.smalltalk | 0.29 |
| यूट्यूब खोलो | app.open | ev | 0.07 |
| अंदर की लाइट हरी करो | light.ambient.color | ev | 0.39 |
| आराम वाली थीम चुनो | cabin.theme | display.mode | 0.76 |
| सर्विस सेंटर खोजो | nav.nearby | hvac.temp.adjust | 0.03 |
| take me to hinjewadi | nav.to | none | 0.53 |
| गाना खोजो ज़रा | media.play | media.control | 0.16 |
| लाइट थीम चालू करो | display.mode | cabin.theme | 0.21 |
| namaste | assistant.smalltalk | assistant.control | 0.25 |
| activate regeneration view | ev | display.mode | 0.89 |
| रोहन को टेलीग्राम पर लिखो कि मैं पहुँच गया | msg.draft | none | 0.11 |
| यात्रा का समय दिखाओ | car.status.more | car.status | 0.66 |
| petrol mode on karo | fuel.cng | security.mode | 0.90 |
| टोल वाले रास्ते से बचो ज़रा | nav.route | light.extras | 0.21 |
| आज का मैच कौन जीता | none | fuel.cng | 0.65 |
| show fuel level | car.status | engine.details | 0.75 |
| yeh movie bahut acchi thi | none | hvac.temp.set | 0.10 |
| vin dikhao | car.status.more | car.status | 0.90 |
| डायग्नोस्टिक फॉल्ट कोड दिखाओ | car.status.more | car.status | 0.17 |
| tell me about fuel level | car.status | engine.details | 0.88 |
| downloaded songs chalao | media.play | media.favorite | 0.25 |
| वेब ब्राउज़र चुनो | media.app | display.mode | 0.15 |
| write a poem about rain | none | car.status | 0.79 |
| वेब ब्राउज़र चालू करो | media.app | hvac.power | 0.04 |
| cricket ke rules samjhao | none | hvac.temp.set | 0.18 |
| गाना चलाओ | media.play | media.control | 0.70 |
| ऑनलाइन संगीत चालू करो | media.source | light.exterior | 0.39 |
| नमस्ते वेगा | assistant.smalltalk | none | 0.25 |
| vin batao | car.status.more | car.status | 0.90 |

</details>
