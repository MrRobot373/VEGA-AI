# Vega NLU model v0 report (10 Dec 2026, trained on catalogue phrases only)

- Parameters: 1.80M; intents: 613; training sentences: 16987
- Files: `vega_nlu.int8.onnx` 1.9 MB, `vega_nlu.model` 0.3 MB
- Best validation accuracy: 90.8%
- int8 ONNX time per sentence on this PC, 1 thread: median 0.37 ms (measure again on the GT6)
- Training settings: `{"data": "/home/user/VEGA-AI/vega-engine/out/dataset", "out": "/home/user/VEGA-AI/vega-engine/out/model", "vocab": 1000, "dim": 192, "layers": 4, "heads": 4, "epochs": 30, "batch": 64, "lr": 0.0006, "seed": 7}`

The test sentences are human-written catalogue phrases the model never saw, not augmented copies.
### Test set, int8 ONNX model (what ships)

Accuracy: **91.9%** (570/620)

| Language | Accuracy | Count |
|---|---|---|
| en | 96.2% | 209 |
| hi | 83.4% | 229 |
| hinglish | 97.8% | 182 |

If the app acts only above a confidence and asks "Did you mean…?" below it:

| Confidence ≥ | Acted on | Correct when acted |
|---|---|---|
| 0.3 | 87.9% | 99.4% |
| 0.5 | 85.8% | 99.6% |
| 0.7 | 84.0% | 99.8% |
| 0.9 | 74.2% | 100.0% |

Not-a-command sentences recognised as such: 5/8; commands wrongly called not-a-command: 5

<details><summary>Misses</summary>

| Said | Expected | Model | Conf |
|---|---|---|---|
| mujhe kal office jaldi jana hai | none | ivi.destination | 0.27 |
| खिड़की 30 प्रतिशत पर करो | window.set | window.generic.relative | 0.23 |
| umm | none | cabin.light.roof.on | 0.02 |
| पूरा रास्ता दिखाओ | ivi.overview | ivi.home | 0.06 |
| एफएम फ़्रीक्वेंसी 98 3 mhz पर सेट करो | media.radio.set | hvac.temp.set | 0.16 |
| अटके दरवाज़े का सिमुलेशन करो ज़रा | sim.door_block | sim.seat_block | 0.05 |
| tumhara naam kya hai | assistant.identity | none | 0.77 |
| namaste | assistant.greet | assistant.undo | 0.04 |
| मौजूदा कमांड रद्द करो ज़रा | assistant.cancel | status.gear.get | 0.03 |
| ar rahman के गाने ऑफलाइन चलाओ | media.local.play | media.provider.play | 0.08 |
| सिमुलेशन की गति 40 किलोमीटर प्रति घंटा करो ज़रा | sim.speed | sim.clear_faults | 0.06 |
| मेरी पसंद की लाइट थीम चालू करो | cabin.theme.custom | cabin.theme.ocean | 0.04 |
| सॉफ़्टवेयर संस्करण बताओ | status.software.get | status.ota.get | 0.18 |
| how is it going | assistant.howareyou | cng.quantity.get | 0.06 |
| पीछे का वाइपर पर पानी छिड़को | washer.rear.spray | window.lower | 0.27 |
| गाड़ी की निर्देश पुस्तिका दिखाओ | status.manual.get | status.vin.get | 0.04 |
| डैशकैम रिकॉर्डिंग चालू करो | security.dashcam.on | security.dashcam.off | 0.15 |
| कुछ मज़ेदार सुनाओ | assistant.joke | none | 0.08 |
| सीएनजी पर कितनी दूर जा सकते हैं | cng.range.get | none | 0.58 |
| सीएनजी का दबाव कितना है | cng.pressure.get | cng.quantity.get | 0.12 |
| clear trip b counter | trip.reset.b | status.trip_b.get | 0.12 |
| पैरों के पास की लाइट की चमक 50 कर दो | cabin.brightness.footwell.set | cabin.light.footwell.on | 0.29 |
| सीएनजी पर हैं या पेट्रोल पर | cng.source.get | cng.source.petrol | 0.12 |
| शीशे की तरफ़ हवा चालू करो | hvac.mode.glass | hvac.mode.face | 0.22 |
| don t do it | dialog.confirm_no | routine.followup | 0.05 |
| फ़ोन काटो | ivi.hangup | body.rear_shade.open | 0.02 |
| आसान प्रवेश मोड चालू करो ज़रा | seat.memory.easy_entry | security.pet.on | 0.03 |
| शुक्रिया | assistant.thanks | window.all.open | 0.08 |
| ईंधन का दबाव बताओ | ice.fuel_pressure.get | ice.view.fuel_flow | 0.09 |
| एसी 22 डिग्री और मूड लाइट नीली करो ज़रा | routine.blue_cool | none | 0.18 |
| hmm | none | assistant.greet | 0.03 |
| दिन में चलने वाली लाइट चालू करो | light.drl.on | body.approach_unlock.on | 0.09 |
| इंजन ऑटो स्टार्ट स्टॉप बंद कर दो | ice.auto_stop.off | ice.auto_stop.on | 0.17 |
| सुरक्षा अलार्म की निगरानी शुरू कर दो | security.alarm.on | security.alarm.off | 0.14 |
| play lag ja gale | media.content.song | media.local.play | 0.01 |
| लाइट थीम चुनो | ui.light | cabin.theme.relax | 0.05 |
| बाय वेगा | assistant.bye | media.app.browser | 0.11 |
| sheesha chadha do | window.raise | dialog.confirm_yes | 0.10 |
| हाइब्रिड खपत का इतिहास चालू करो | hybrid.view.history | hybrid.engine_state.get | 0.03 |
| बिजली मोड में चली दूरी बताओ | hybrid.ev_distance.get | ev.range.get | 0.48 |
| पैरों के पास की लाइट का रंग blue कर दो | cabin.color.footwell.set | cabin.light.footwell.on | 0.13 |
| एफएम रेडियो चुनो | media.source.fm | media.source.dab | 0.10 |
| clear trip a counter | trip.reset.a | status.trip_a.get | 0.08 |
| मंज़िल कितनी दूर है ज़रा | ivi.distance | cng.quantity.get | 0.28 |
| यूट्यूब पर hanuman chalisa चलाओ | media.provider.play | media.content.seek | 0.03 |
| स्क्रीन की चमक 50 पर सेट करो | ui.brightness.set | cabin.brightness.ambient.set | 0.05 |
| सभी टायरों का दबाव बताओ | status.tpms.all.get | assistant.history | 0.02 |
| please agar windows open hain to band karo | routine.conditional | window.all.close | 0.03 |
| स्थिरता नियंत्रण की स्थिति बताओ | status.esc.get | hvac.climate.on | 0.05 |
| शीशा एक बार साफ करो | wiper.front.single | none | 0.03 |

</details>

### Test set, PyTorch model

Accuracy: **92.1%** (571/620)

| Language | Accuracy | Count |
|---|---|---|
| en | 96.2% | 209 |
| hi | 83.8% | 229 |
| hinglish | 97.8% | 182 |

If the app acts only above a confidence and asks "Did you mean…?" below it:

| Confidence ≥ | Acted on | Correct when acted |
|---|---|---|
| 0.3 | 88.2% | 99.3% |
| 0.5 | 85.8% | 99.6% |
| 0.7 | 84.0% | 99.8% |
| 0.9 | 74.2% | 100.0% |

Not-a-command sentences recognised as such: 5/8; commands wrongly called not-a-command: 4

<details><summary>Misses</summary>

| Said | Expected | Model | Conf |
|---|---|---|---|
| mujhe kal office jaldi jana hai | none | ivi.destination | 0.26 |
| खिड़की 30 प्रतिशत पर करो | window.set | window.generic.relative | 0.23 |
| umm | none | cabin.light.roof.on | 0.02 |
| पूरा रास्ता दिखाओ | ivi.overview | ivi.home | 0.05 |
| एफएम फ़्रीक्वेंसी 98 3 mhz पर सेट करो | media.radio.set | hvac.temp.set | 0.15 |
| अटके दरवाज़े का सिमुलेशन करो ज़रा | sim.door_block | sim.seat_block | 0.05 |
| tumhara naam kya hai | assistant.identity | none | 0.77 |
| namaste | assistant.greet | assistant.undo | 0.04 |
| मौजूदा कमांड रद्द करो ज़रा | assistant.cancel | status.gear.get | 0.03 |
| ar rahman के गाने ऑफलाइन चलाओ | media.local.play | media.provider.play | 0.08 |
| सिमुलेशन की गति 40 किलोमीटर प्रति घंटा करो ज़रा | sim.speed | sim.clear_faults | 0.06 |
| मेरी पसंद की लाइट थीम चालू करो | cabin.theme.custom | cabin.theme.ocean | 0.03 |
| सॉफ़्टवेयर संस्करण बताओ | status.software.get | status.ota.get | 0.18 |
| how is it going | assistant.howareyou | cng.quantity.get | 0.06 |
| पीछे का वाइपर पर पानी छिड़को | washer.rear.spray | window.lower | 0.26 |
| गाड़ी की निर्देश पुस्तिका दिखाओ | status.manual.get | media.volume_up | 0.04 |
| डैशकैम रिकॉर्डिंग चालू करो | security.dashcam.on | security.dashcam.off | 0.16 |
| कुछ मज़ेदार सुनाओ | assistant.joke | none | 0.07 |
| सीएनजी पर कितनी दूर जा सकते हैं | cng.range.get | none | 0.58 |
| clear trip b counter | trip.reset.b | status.trip_b.get | 0.11 |
| पैरों के पास की लाइट की चमक 50 कर दो | cabin.brightness.footwell.set | cabin.light.footwell.on | 0.30 |
| सीएनजी पर हैं या पेट्रोल पर | cng.source.get | cng.source.petrol | 0.12 |
| शीशे की तरफ़ हवा चालू करो | hvac.mode.glass | hvac.mode.face | 0.22 |
| don t do it | dialog.confirm_no | routine.followup | 0.05 |
| फ़ोन काटो | ivi.hangup | body.rear_shade.open | 0.02 |
| आसान प्रवेश मोड चालू करो ज़रा | seat.memory.easy_entry | security.pet.on | 0.03 |
| शुक्रिया | assistant.thanks | window.all.open | 0.08 |
| ईंधन का दबाव बताओ | ice.fuel_pressure.get | ice.view.fuel_flow | 0.09 |
| एसी 22 डिग्री और मूड लाइट नीली करो ज़रा | routine.blue_cool | none | 0.18 |
| hmm | none | assistant.greet | 0.03 |
| दिन में चलने वाली लाइट चालू करो | light.drl.on | body.approach_unlock.on | 0.09 |
| इंजन ऑटो स्टार्ट स्टॉप बंद कर दो | ice.auto_stop.off | ice.auto_stop.on | 0.16 |
| सुरक्षा अलार्म की निगरानी शुरू कर दो | security.alarm.on | security.alarm.off | 0.14 |
| play lag ja gale | media.content.song | media.local.play | 0.01 |
| लाइट थीम चुनो | ui.light | cabin.theme.relax | 0.06 |
| बाय वेगा | assistant.bye | media.app.browser | 0.10 |
| sheesha chadha do | window.raise | dialog.confirm_yes | 0.10 |
| हाइब्रिड खपत का इतिहास चालू करो | hybrid.view.history | hybrid.engine_state.get | 0.03 |
| बिजली मोड में चली दूरी बताओ | hybrid.ev_distance.get | ev.range.get | 0.48 |
| पैरों के पास की लाइट का रंग blue कर दो | cabin.color.footwell.set | cabin.light.footwell.on | 0.13 |
| एफएम रेडियो चुनो | media.source.fm | media.source.dab | 0.09 |
| clear trip a counter | trip.reset.a | status.trip_a.get | 0.07 |
| मंज़िल कितनी दूर है ज़रा | ivi.distance | cng.quantity.get | 0.27 |
| यूट्यूब पर hanuman chalisa चलाओ | media.provider.play | media.content.seek | 0.03 |
| स्क्रीन की चमक 50 पर सेट करो | ui.brightness.set | cabin.brightness.ambient.set | 0.05 |
| सभी टायरों का दबाव बताओ | status.tpms.all.get | assistant.history | 0.02 |
| please agar windows open hain to band karo | routine.conditional | window.all.close | 0.02 |
| स्थिरता नियंत्रण की स्थिति बताओ | status.esc.get | hvac.climate.on | 0.05 |
| शीशा एक बार साफ करो | wiper.front.single | window.raise | 0.03 |

</details>
