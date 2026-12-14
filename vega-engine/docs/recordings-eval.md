# Real recordings through ASR (`small`, stand-in for Shruti) and the NLU

656 recorded lines. 'Typed text' = the NLU on the prompt as written; 'Speech' = the NLU on what the ASR heard.

| Group | Lines | Typed text right | Speech right | Speech right when confident (≥0.7) | Acted on |
|---|---|---|---|---|---|
| All | 656 | 98.3% | 48.0% | 82.7% | 41.3% |
| English | 342 | 98.0% | 64.0% | 87.6% | 56.7% |
| Hindi | 146 | 98.6% | 36.3% | 70.0% | 27.4% |
| Hinglish | 168 | 98.8% | 25.6% | 70.3% | 22.0% |
| speaker niharika_rindhe | 260 | 98.8% | 46.2% | 77.6% | 37.7% |
| speaker yash | 264 | 97.7% | 55.3% | 88.4% | 48.9% |
| speaker yash_shelke | 132 | 98.5% | 37.1% | 77.3% | 33.3% |
| read lines | 409 | 98.8% | 40.6% | 80.0% | 34.2% |
| own-words lines | 247 | 97.6% | 60.3% | 85.5% | 53.0% |

## Lines the NLU gets right as text but wrong from speech: 330

| Said | Heard | Wanted | Got |
|---|---|---|---|
| right side aur chadhhao | रव च़़ रव च़़ रव | win.adjust | media.play |
| क्लाइमेट ऑटो को दे दो प्लीज़ | अगर अदो को देदो प्लीज | hvac.auto | msg.draft |
| hmm wipe the route | Hmm, wipe that out. | nav.stop | dialog.answer |
| dheema uh light | दीमा लाईट | light.ambient.brightness | app.open |
| theek lag raha | तीक लग रहा | dialog.answer | screen.brightness |
| hmm abhi kaam chalein | अब आभी काम चले | nav.saved | hvac.status |
| धूप आंख में है फिर | दूप आख में है फिर | screen.brightness | msg.followup |
| ग्लो आठ पर | ब्लोग आद पर | light.ambient.brightness | hvac.fan.set |
| Kal service das baje book hai | ख़न सर्विस दस बजे बुक है | none | manual.ask |
| बायाँ दरवाज़ा बंद करो | बाया दर्वाजा बंद करो | door.open | msg.followup |
| exhaust ki screen kholo | अग्जास्ट की स्क्रिन खोलो | powertrain.view | media.play |
| काँच की छत बंद मत करो | काज की च़त बन द मत करो. | sunroof.set | ev.feature |
| अभी का समय बताओ | अविका समय बताओ | assistant.smalltalk | nav.info |
| auto climate on umm | or to climb it on. | hvac.auto | media.control |
| make it four haan | Make it 4. | volume.set | screen.brightness |
| कृपया किलोमीटर बता दो | खरुप्या किलो मिटर बतादो | nav.info | none |
| Please lift mine a bit higher | Please lift me a bit higher. | win.adjust | volume.adjust |
| whatsapp kya aaya | What's up, what's up? | msg.read | media.info |
| स्पेयर लगाना सिखाओ | श्प्यर लगाना सिखाओ | manual.ask | msg.followup |
| screen chaalees pe | श्करीँ चालिँ स्पें | screen.brightness | media.play |
| mumbai ka mausam aaj | Mumbai come awesome edge | weather.get | none |
| peeth pasine se geeli hai | पिट पिस पसीने से गीली है | seat.heat | nav.saved |
| please auto lock hata do | प्लीस अटो लोक ठटा दो | door.safety | media.select |
| abhi speed kya hai batao | अबी स्विड क्या है बताओ | car.status | camera.view |
| aaj raat ki charging hatao | आज राद की चारजिंग हदाओ | ev.schedule | app.open |
| teesra wala chalega | तीस्रा वाला चलेगा | nav.select | media.app |
| zara peeche left khadi kar do na | जरा पीछे लेफ्ट कर दोना | seat.fold | msg.followup |
| mysore forecast chahiye | मैंसुर फर्कास्ट चाहीए | weather.get | none |
| पीछे दाईं शीशा | भी चे दाए शिशा | win.correct | nav.info |
| जेम सिर्फ 80 तक चार्ज करना | जीम सर्फ वस्थी तक चारज करना | ev.charge_limit | media.play |
| Gem thoda zoom in kar doge | जेम तोडा जुम एं कर दोगे | display.view | media.play |
| ज़रा रेडियो 94 दशमलव 3 ना | ज़र अ रेडियो नाइंटी फुर दशमल तीमना | media.source | none |
| जेम हाँ कर दो | जेम राग करदो | dialog.answer | light.ambient.brightness |
| passenger seat upar | पैसिंचर सीट उपर | seat.move | volume.set |
| air conditioning band mat karo | एर कुँद बन मत करो | hvac.power | nav.stop |
| petrol pe kar do uh | petrol pick or do. | cng.source | hybrid.mode |
| Zara close the glovebox yaar | close the glove box | boot.set | light.cabin |
| Zara stop the rear right heater yaar | Zara stop the rare right heater yaar | seat.heat | hvac.defrost |
| shaam wala | शामवाला | cabin.theme | light.ambient.color |
| यह बात खत्म कर दोगे | यह वाद कद्म कर दोगे | call.control | settings.open |
| Gem bahar wala view kholo | जेम बहर वाला व्यु खुलो | display.mode | assistant.smalltalk |
| Please fold both mirrors | Don't know she's an undercuter of Lilo | mirror.fold | none |
| hmm apni baat dohrao | What did you say? Say it again. | assistant.control | assistant.smalltalk |
| handle bahar nikaal | अंडल बहार निकाल | door.extras | weather.get |
| seat vent three haan | seat went 3 | seat.vent | seat.heat |
| प्लीज़ नंबर छह चलाओ | प्लीज नमबर चेहे चलाउ | media.select | media.play |
| yeh request kaat do | येरेक्वेस्ट कान्दू | assistant.control | nav.nearby |
| welcome light chalu | वल्क्म लट चालूँ | light.extras | media.play |
| sau tak charge matlab | तो तक चारज मतलग | ev.charge_limit | media.control |
| blower paanch kar | बलोर पाचकर | hvac.fan.set | screen.brightness |
| hmm brake mein khatkhat hai | Yeah, it's a bit of a break. | manual.ask | seat.recline |
| darwaza band | दर्वाजा पन्त। | door.open | light.ambient.color |
| passenger ko seedha bitha | पेसेंजर को सीदा बिटा | seat.recline | cng.source |
| Set it to twenty two | Set it to 222. | hvac.temp.set | volume.set |
| What about the weather | What is the solution to this? | weather.get | manual.ask |
| आज इलेक्ट्रिक का हिस्सा बताओ | आज एल्क्त्रिक का हिस्सा बताओ. | hybrid.status | car.status.more |
| प्लीज़ पीछे दायाँ लॉक कर दो | प्लीस पीचे डाया लोक कर दो | door.lock | light.extras |
| ज़रा पैरों की लाइट जला दीजिए | जर पेरो की लईट जला दीजीए | light.cabin | none |
| सारी बंद करो अच्छा यार | सारी बन्द करो अच्छा यार | win.set | boot.set |
| thoda dheere bolo | Speak slowly | assistant.settings | light.ambient.color |
