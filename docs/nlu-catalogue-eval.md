# NLU catalogue evaluation (leave-one-out)

Overall: **3742 / 3801 = 98.4%**

| Language | Correct | Total | % |
|---|---:|---:|---:|
| en | 1242 | 1267 | 98.0 |
| hi | 1249 | 1267 | 98.6 |
| hinglish | 1251 | 1267 | 98.7 |

| Domain | Correct | Total | % |
|---|---:|---:|---:|
| 01 Body & access | 366 | 366 | 100.0 |
| 01 Doors & access | 9 | 9 | 100.0 |
| 02 Windows & mirrors | 239 | 243 | 98.4 |
| 03 Exterior lights & wipers | 319 | 324 | 98.5 |
| 04 Cabin lighting | 212 | 213 | 99.5 |
| 05 HVAC & air quality | 308 | 309 | 99.7 |
| 06 Seats & steering | 420 | 420 | 100.0 |
| 07 EV battery & charging | 208 | 216 | 96.3 |
| 08 Petrol & diesel ICE | 191 | 192 | 99.5 |
| 09 Diesel aftertreatment | 68 | 72 | 94.4 |
| 09 Media | 13 | 18 | 72.2 |
| 10 Hybrid & PHEV | 121 | 126 | 96.0 |
| 11 Vehicle status & service | 190 | 192 | 99.0 |
| 12 Energy & fuel | 5 | 9 | 55.6 |
| 12 Media & audio | 197 | 204 | 96.6 |
| 13 Navigation & communication | 144 | 144 | 100.0 |
| 14 Security & special modes | 168 | 168 | 100.0 |
| 15 Display & personalization | 142 | 144 | 98.6 |
| 16 Simulation & safety tests | 120 | 120 | 100.0 |
| 17 Conversation & routines | 114 | 114 | 100.0 |
| 18 CNG | 98 | 108 | 90.7 |
| 19 Assistant & small talk | 48 | 48 | 100.0 |
| 20 Apps & media providers | 42 | 42 | 100.0 |

## Failures

| ID | Lang | Phrase | Expected | Got | Conf |
|---|---|---|---|---|---:|
| VG-0136 | en | Wipe the front glass once | wiper.front.single | wiper.rear.single | 0.62 |
| VG-0137 | hi | आगे के वाइपर पर पानी छिड़को | washer.front.spray | washer.rear.spray | 0.70 |
| VG-0144 | en | Wipe the rear glass once | wiper.rear.single | wiper.front.single | 0.62 |
| VG-0144 | en | Single rear wipe | wiper.rear.single | wiper.front.single | 0.37 |
| VG-0145 | hi | पीछे का वाइपर पर पानी छिड़को | washer.rear.spray | washer.front.spray | 0.70 |
| VG-0307 | en | Tell me about electric driving range | ev.range.get | hybrid.ev_share.get | 0.75 |
| VG-0310 | en | Tell me about traction battery voltage | ev.voltage.get | ev.current.get | 0.73 |
| VG-0310 | hinglish | battery voltage dikhao | ev.voltage.get | status.battery12.get | 0.74 |
| VG-0310 | hinglish | battery voltage batao | ev.voltage.get | status.battery12.get | 0.74 |
| VG-0311 | en | Tell me about traction battery current | ev.current.get | ev.voltage.get | 0.73 |
| VG-0317 | en | Tell me about charging current | ev.charge_current.get | ev.charging.get | 0.63 |
| VG-0322 | hinglish | charger status dikhao | ev.connector.get | ev.charging.get | 1.00 |
| VG-0322 | hinglish | charger status batao | ev.connector.get | ev.charging.get | 1.00 |
| VG-0342 | en | Tell me about fuel level | ice.fuel_level.get | ice.fuel_pressure.get | 0.61 |
| VG-0385 | en | Demonstrate DPF regeneration | diesel.dpf_demo | diesel.dpf_state.get | 0.49 |
| VG-0385 | hi | डीपीएफ रीजनरेशन का प्रदर्शन करो | diesel.dpf_demo | diesel.dpf_state.get | 0.55 |
| VG-0385 | hi | फ़िल्टर सफ़ाई का सिमुलेशन दिखाओ | diesel.dpf_demo | unknown | 0.32 |
| VG-0385 | hinglish | DPF regen demo dikhao | diesel.dpf_demo | diesel.dpf_state.get | 0.51 |
| VG-0386 | hi | हाइब्रिड मोड बताओ | hybrid.mode.get | hybrid.mode.hybrid | 0.67 |
| VG-0386 | hi | हाइब्रिड मोड दिखाओ | hybrid.mode.get | hybrid.mode.hybrid | 0.67 |
| VG-0386 | hinglish | hybrid mode dikhao | hybrid.mode.get | hybrid.mode.hybrid | 0.62 |
| VG-0386 | hinglish | hybrid mode batao | hybrid.mode.get | hybrid.mode.hybrid | 0.62 |
| VG-0391 | en | Tell me about electric driving percentage | hybrid.ev_share.get | ev.range.get | 0.75 |
| VG-0437 | hinglish | Trip A zero karo | trip.reset.a | status.trip_a.get | 0.65 |
| VG-0438 | hinglish | Trip B zero karo | trip.reset.b | status.trip_b.get | 0.65 |
| VG-0450 | hinglish | volume ko 40% kar do | media.volume.set | ui.speech_volume.set | 1.00 |
| VG-0463 | hi | {कलाकार} के गाने चलाओ | media.content.artist | media.content.song | 1.00 |
| VG-0463 | hi | {कलाकार} के गाने चलाओ ज़रा | media.content.artist | media.content.song | 1.00 |
| VG-0464 | hi | {एल्बम} चलाओ | media.content.album | media.content.song | 0.74 |
| VG-0464 | hi | {एल्बम} चलाओ ज़रा | media.content.album | media.content.song | 0.74 |
| VG-0467 | hi | {समय} पर चलाओ | media.content.seek | assistant.time | 0.38 |
| VG-0467 | hi | {समय} पर चलाओ ज़रा | media.content.seek | assistant.time | 0.38 |
| VG-0539 | hinglish | VEGA volume 40% set karo | ui.speech_volume.set | media.volume.set | 1.00 |
| VG-0539 | hinglish | VEGA volume ko 40% kar do | ui.speech_volume.set | media.volume.set | 1.00 |
| VG-0603 | en | How far can I go on gas? | cng.range.get | cng.fill_flap.open | 0.38 |
| VG-0603 | en | How many kilometres can I drive on CNG? | cng.range.get | cng.fill_flap.open | 0.40 |
| VG-0603 | hi | गैस पर कितनी रेंज बची है? | cng.range.get | cng.quantity.get | 0.59 |
| VG-0603 | hi | सीएनजी पर कितने किलोमीटर चलेगी? | cng.range.get | unknown | 0.23 |
| VG-0604 | en | Am I on CNG or petrol? | cng.source.get | cng.source.petrol | 0.39 |
| VG-0605 | en | Run on gas | cng.source.cng | cng.source.petrol | 0.52 |
| VG-0605 | en | Use CNG now | cng.source.cng | unknown | 0.36 |
| VG-0605 | hi | सीएनजी पर बदलो | cng.source.cng | cng.quantity.get | 0.43 |
| VG-0606 | en | Run on petrol | cng.source.petrol | cng.source.cng | 0.52 |
| VG-0609 | en | Navigate to the nearest CNG station | ivi.cng_station | ivi.destination | 1.00 |
| VG-1030 | en | Set climate to 21 degrees | hvac.temp.set | unknown | 0.24 |
| VG-1031 | en | Change mood lighting to red | cabin.color.ambient.set | dialog.ask_lighting | 0.77 |
| VG-1032 | en | Put the window at 30 percent | window.set | window.lower?zone | 0.46 |
| VG-1033 | en | How much fuel do I have? | ice.fuel_level.get | unknown | 0.29 |
| VG-1033 | hi | टंकी में कितना तेल है? | ice.fuel_level.get | unknown | 0.13 |
| VG-1033 | hinglish | petrol kitna hai | ice.fuel_level.get | cng.source.petrol | 0.54 |
| VG-1033 | hinglish | tank mein kitna fuel hai | ice.fuel_level.get | unknown | 0.28 |
| VG-1034 | en | Turn the music down | media.volume_down | media.volume_up | 0.54 |
| VG-1034 | en | Lower the volume a bit | media.volume_down | media.volume_up | 0.48 |
| VG-1035 | en | Turn the music up | media.volume_up | media.volume_down | 0.54 |
| VG-1035 | en | Make the music louder | media.volume_up | media.volume_down | 0.51 |
| VG-1035 | hinglish | gaana loud karo | media.volume_up | unknown | 0.28 |
| VG-1036 | hi | खिड़की थोड़ी नीचे कर दो | window.lower | seat.lower?zone | 0.68 |
| VG-1037 | hi | शीशा चढ़ा दो | window.raise | unknown | 0.22 |
| VG-1037 | hinglish | sheesha chadha do | window.raise | unknown | 0.21 |
