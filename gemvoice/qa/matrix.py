"""Gem voice QA matrix: every feature, each command said 9-12 different ways.

Writes src/test/resources/qa/matrix.tsv, which QaMatrixTest runs through the real brain and car simulator.

Expectation tokens (all must hold after the last turn):
  i=REGEX      reply intent matches (from the start)
  k=A|B        reply kind (ACTION, ANSWER, ASK, REFUSED, UNSUPPORTED, CHAT)
  st=PATH OP V car state after, e.g. st=climate.driverTemp==22   (ops == != > <)
  log=TEXT     the app was asked to do this (media/nav/call/message/sos/...)
  has=TEXT     the spoken reply contains TEXT (English or Hindi)
  noact        nothing in the car or the apps changed
Setups: locked (default, as in the app), unlocked, windowsOpen, driving, acOff, playing, ringing, inCall, petrol,
        trunkOpen, hazardOn, lowBattery, wipersOn, navigating
"""
import os, re

CASES = []

def cmd(feature, command, expect, variants, setup=""):
    for v in variants:
        style, text = v[0], v[1]
        exp = v[2] if len(v) > 2 and v[2] else expect
        st = v[3] if len(v) > 3 else setup
        CASES.append((feature, command, style, lang(text), st, text, exp))

def lang(t):
    if re.search(r"[ऀ-ॿ]", t):
        return "Hindi" if not re.search(r"[A-Za-z]", t) else "Mixed"
    hinglish = r"\b(karo|kar|do|hai|hain|kya|kitna|kitni|chalao|chalu|band|kholo|jalao|bajao|mujhe|thoda|garam|thanda|aage|peeche|gaana|gaadi|ghar|chalo|bhejo|padho|batao|wala|wali|ko|se|pe|par|lagao|lag|rahi|raha|bahut|yaar|abhi|kuch|dikhao|dhundo|ki|ka|mein|na|nahi|mat|aaj|kaunsa|kaise|badhao|kam|tez|dheere|baje)\b"
    return "Hinglish" if re.search(hinglish, t.lower()) else "English"

NO_CAR = "noact"

# ============================================================== CLIMATE
cmd("Climate", "Set temperature to 22", "i=hvac.temp;k=ACTION;st=climate.driverTemp==22.0", [
    ("Simple", "set the temperature to 22"),
    ("Polite", "could you please set the temperature to 22 degrees"),
    ("Short", "22 degrees"),
    ("Number words", "set temperature to twenty two"),
    ("Hinglish", "AC 22 pe set karo"),
    ("Hinglish", "temperature 22 kar do"),
    ("Hindi", "तापमान 22 डिग्री कर दो"),
    ("Hindi (ASR English words)", "एसी 22 डिग्री पर सेट करो"),
    ("Noisy ASR", "uh set the uh temp to 22 please"),
    ("Indirect", "make it 22 in here"),
])
cmd("Climate", "Feeling cold (warm up)", "i=comfort.cold|hvac.relative.warmer|hvac.heater;k=ACTION;st=climate.driverTemp>20.0", [
    ("Indirect", "I'm feeling cold"),
    ("Indirect", "it's freezing in here"),
    ("Simple", "make it warmer"),
    ("Simple", "increase the temperature"),
    ("Hinglish", "mujhe thand lag rahi hai"),
    ("Hinglish", "thoda garam karo"),
    ("Hinglish", "temperature badhao"),
    ("Hindi", "मुझे ठंड लग रही है"),
    ("Hindi", "बहुत ठंड है"),
    ("Polite", "can you warm up the car a bit"),
    ("Casual", "brr it's cold"),
])
cmd("Climate", "Feeling hot (cool down)", "i=comfort.hot|hvac.relative.cooler|hvac.mode.max_cool;k=ACTION;st=climate.driverTemp<20.0", [
    ("Indirect", "I'm hot"),
    ("Indirect", "it's too warm in here"),
    ("Simple", "make it cooler"),
    ("Simple", "decrease the temperature"),
    ("Hinglish", "garmi lag rahi hai"),
    ("Hinglish", "thoda thanda karo"),
    ("Hinglish", "temperature kam karo"),
    ("Hindi", "मुझे गर्मी लग रही है"),
    ("Hindi", "गाड़ी ठंडी करो"),
    ("Indirect", "it's so stuffy in here"),
    ("Polite", "can you cool the car down please"),
])
cmd("Climate", "AC on", "i=hvac.ac.on|hvac.climate.on;k=ACTION;st=climate.ac==true", [
    ("Simple", "turn on the AC"),
    ("Short", "AC on"),
    ("Simple", "switch on the air conditioning"),
    ("Polite", "can you turn the air con on please"),
    ("Hinglish", "AC chalu karo"),
    ("Hinglish", "AC on kar do yaar"),
    ("Hindi", "एसी चालू करो"),
    ("Hindi (ASR English words)", "एसी ऑन करो"),
    ("Noisy ASR", "a c on"),
    ("Casual", "start the ac"),
], setup="acOff")
cmd("Climate", "AC off", "i=hvac.ac.off|hvac.climate.off;k=ACTION;st=climate.ac==false", [
    ("Simple", "turn off the AC"),
    ("Short", "AC off"),
    ("Simple", "switch off the air conditioning"),
    ("Hinglish", "AC band karo"),
    ("Hinglish", "AC off kar do"),
    ("Hindi", "एसी बंद करो"),
    ("Hindi", "एसी बंद कर दो"),
    ("Casual", "no AC please"),
    ("Casual", "stop the AC"),
])
cmd("Climate", "Fan faster", "i=hvac.relative.fan_up|hvac.fan.set;k=ACTION;st=climate.fan==3", [
    ("Simple", "increase the fan speed"),
    ("Simple", "fan speed 3"),
    ("Simple", "turn the fan up"),
    ("Indirect", "more air please"),
    ("Hinglish", "fan tez karo"),
    ("Hinglish", "fan speed badhao"),
    ("Hindi", "पंखा तेज़ करो"),
    ("Hindi (ASR English words)", "फैन स्पीड बढ़ाओ"),
    ("Casual", "blow harder"),
    ("Short", "fan up"),
])
cmd("Climate", "Fan slower", "i=hvac.relative.fan_down|hvac.fan.set;k=ACTION;st=climate.fan==1", [
    ("Simple", "decrease the fan speed"),
    ("Simple", "fan speed 1"),
    ("Simple", "turn the fan down"),
    ("Indirect", "too much air"),
    ("Hinglish", "fan kam karo"),
    ("Hinglish", "fan dheere karo"),
    ("Hindi", "पंखा धीमा करो"),
    ("Hindi (ASR English words)", "फैन कम करो"),
    ("Short", "fan down"),
    ("Indirect", "the fan is too loud"),
])
cmd("Climate", "Front defrost", "i=hvac.front_defrost.on|hvac.mode.glass|hvac.mode.max;k=ACTION;st=climate.frontDefrost==true", [
    ("Simple", "turn on front defrost"),
    ("Simple", "defrost the windshield"),
    ("Simple", "demist the windscreen"),
    ("Indirect", "the windshield is fogged up"),
    ("Indirect", "I can't see through the front glass"),
    ("Hinglish", "front defrost on karo"),
    ("Hinglish", "windshield pe fog hai saaf karo"),
    ("Hindi", "सामने के शीशे की धुंध हटाओ"),
    ("Confusing", "clear the fog on the windscreen"),
    ("Short", "defogger on"),
])
cmd("Climate", "Rear defrost", "i=hvac.rear_defrost.on;k=ACTION;st=climate.rearDefrost==true", [
    ("Simple", "turn on rear defrost"),
    ("Simple", "defrost the rear window"),
    ("Simple", "rear demister on"),
    ("Hinglish", "peeche wale sheeshe ka defrost on karo"),
    ("Hinglish", "rear defrost chalu karo"),
    ("Hindi", "पीछे का डिफ्रॉस्ट चालू करो"),
    ("Indirect", "the back window is all foggy"),
    ("Short", "rear defogger"),
])
cmd("Climate", "Recirculation", "i=hvac.recirc.on;k=ACTION;st=climate.recirculate==true", [
    ("Simple", "turn on recirculation"),
    ("Simple", "recirculate the air"),
    ("Simple", "stop outside air"),
    ("Indirect", "there's a bad smell outside"),
    ("Indirect", "so much pollution here"),
    ("Hinglish", "bahar ki hawa band karo"),
    ("Hinglish", "recirculation on karo"),
    ("Hindi", "बाहर की हवा बंद करो"),
    ("Short", "recirc on"),
])
cmd("Climate", "Climate off", "i=hvac.climate.off;k=ACTION;st=climate.on==false", [
    ("Simple", "turn off the climate"),
    ("Simple", "switch off climate control"),
    ("Hinglish", "climate band karo"),
    ("Hinglish", "AC aur fan dono band karo"),
    ("Hindi", "क्लाइमेट बंद करो"),
    ("Simple", "turn off the heating and cooling"),
    ("Simple", "climate off"),
])

# ============================================================== SEATS
cmd("Seats", "Driver seat heating", "i=seat.heat;k=ACTION;st=comfort.heatDriver>0", [
    ("Simple", "turn on my seat heater"),
    ("Simple", "driver seat heat 2"),
    ("Simple", "heat my seat"),
    ("Polite", "could you warm up my seat please"),
    ("Hinglish", "meri seat garam karo"),
    ("Hinglish", "driver seat heating on karo"),
    ("Hindi", "ड्राइवर सीट गरम करो"),
    ("Hindi (ASR English words)", "मेरी सीट हीटर चालू करो"),
    ("Indirect", "my back is cold"),
    ("Short", "seat heater max"),
])
cmd("Seats", "Passenger seat heating", "i=seat.heat;k=ACTION;st=comfort.heatPassenger>0", [
    ("Simple", "turn on passenger seat heating"),
    ("Simple", "heat the passenger seat"),
    ("Hinglish", "passenger seat garam karo"),
    ("Hindi", "पैसेंजर सीट गरम करो"),
    ("Simple", "passenger seat heater level 3"),
    ("Indirect", "my wife is feeling cold, heat her seat"),
    ("Simple", "warm the front passenger seat"),
])
cmd("Seats", "Seat ventilation", "i=seat.vent;k=ACTION;st=comfort.ventDriver>0", [
    ("Simple", "turn on seat ventilation"),
    ("Simple", "cool my seat"),
    ("Simple", "ventilate the driver seat"),
    ("Hinglish", "seat thandi karo"),
    ("Hinglish", "seat ventilation on karo"),
    ("Hindi", "मेरी सीट ठंडी करो"),
    ("Indirect", "my seat is sweaty"),
    ("Short", "seat cooling on"),
])
cmd("Seats", "Seat forward", "i=seat.forward;k=ACTION;st=seats.driverPosition>0.0", [
    ("Simple", "move my seat forward"),
    ("Simple", "move the driver seat forward"),
    ("Hinglish", "seat aage karo"),
    ("Hinglish", "meri seat thodi aage kar do"),
    ("Hindi", "सीट आगे करो"),
    ("Indirect", "I can't reach the pedals"),
    ("Short", "seat forward"),
])
cmd("Seats", "Seat back", "i=seat.back;k=ACTION;st=seats.driverPosition<0.0", [
    ("Simple", "move my seat back"),
    ("Simple", "slide the driver seat backwards"),
    ("Hinglish", "seat peeche karo"),
    ("Hindi", "सीट पीछे करो"),
    ("Indirect", "I need more legroom"),
    ("Short", "seat back"),
])
cmd("Seats", "Steering wheel heat", "i=steering.heat.on;k=ACTION;st=comfort.steeringHeat==true", [
    ("Simple", "turn on steering wheel heating"),
    ("Simple", "heat the steering wheel"),
    ("Hinglish", "steering garam karo"),
    ("Hindi", "स्टीयरिंग गरम करो"),
    ("Indirect", "my hands are cold"),
    ("Short", "heated steering on"),
])

# ============================================================== WINDOWS & BODY
cmd("Windows", "Open driver window", "i=window.(open|lower|vent|set|relative);k=ACTION;st=windows.fl>0.0", [
    ("Simple", "open the driver window"),
    ("Simple", "roll down my window"),
    ("Simple", "lower the driver side window"),
    ("Hinglish", "driver window kholo"),
    ("Hinglish", "meri khidki neeche karo"),
    ("Hindi", "ड्राइवर की खिड़की खोलो"),
    ("Hindi (ASR English words)", "ड्राइवर विंडो ओपन करो"),
    ("Casual", "crack my window a bit", "i=window.;k=ACTION;st=windows.fl>0.0"),
    ("Polite", "can you open my window please"),
    ("Short", "window down"),
])
cmd("Windows", "Open window without saying which (opens the speaker's own)", "i=window.open;k=ACTION;st=windows.fl>0.0;has=driver|ड्राइवर", [
    ("Ambiguous", "open the window"),
    ("Ambiguous", "window kholo"),
    ("Ambiguous", "खिड़की खोलो"),
])
cmd("Windows", "Ambiguous window then answer", "k=ACTION;st=windows.fr>0.0", [
    ("Follow-up", "open the window >> passenger"),
    ("Follow-up", "window kholo >> passenger wali"),
    ("Follow-up", "open a window >> the left front one", "k=ACTION;st=windows.fl>0.0"),
    ("Follow-up", "open the front left window", "k=ACTION;st=windows.fl>0.0"),
    ("Follow-up", "open the front right window"),
])
cmd("Windows", "Close all windows", "i=window.(close|raise);k=ACTION;st=windows.anyOpen==false", [
    ("Simple", "close all the windows"),
    ("Simple", "roll up the windows"),
    ("Simple", "windows up"),
    ("Hinglish", "saari khidkiyan band karo"),
    ("Hinglish", "window band kar do"),
    ("Hindi", "सारी खिड़कियाँ बंद करो"),
    ("Indirect", "it's raining, close the windows"),
    ("Indirect", "it's too noisy, shut the windows"),
    ("Simple", "shut every window"),
], setup="windowsOpen")
cmd("Windows", "Open all windows", "i=window.(open|lower);k=ACTION;st=windows.rr>0.0", [
    ("Simple", "open all windows"),
    ("Simple", "roll down all the windows"),
    ("Hinglish", "saari khidkiyan kholo"),
    ("Hindi", "सारी खिड़कियाँ खोलो"),
    ("Indirect", "let some fresh air in, open all the windows"),
])
cmd("Body", "Sunroof open", "i=body.sunroof.open|body.sunshade.open;k=ACTION;st=body.sunroofOpen==true", [
    ("Simple", "open the sunroof"),
    ("Simple", "slide the sunroof open"),
    ("Hinglish", "sunroof kholo"),
    ("Hindi", "सनरूफ खोलो"),
    ("Indirect", "I want to see the sky"),
    ("Short", "sunroof open"),
], setup="unlocked")
cmd("Body", "Sunroof close", "i=body.sunroof.close|body.sunshade.close;k=ACTION;st=body.sunroofOpen==false", [
    ("Simple", "close the sunroof"),
    ("Hinglish", "sunroof band karo"),
    ("Hindi", "सनरूफ बंद करो"),
    ("Indirect", "it's raining, close the roof"),
], setup="sunroofOpen")
cmd("Body", "Lock the car", "i=body.lock.lock;k=ACTION;st=body.locked==true", [
    ("Simple", "lock the car"),
    ("Simple", "lock all the doors"),
    ("Short", "lock it"),
    ("Hinglish", "gaadi lock karo"),
    ("Hinglish", "saare darwaze lock kar do"),
    ("Hindi", "गाड़ी लॉक करो"),
    ("Hindi", "दरवाज़े बंद करके लॉक करो"),
    ("Indirect", "secure the car"),
    ("Polite", "please lock up"),
], setup="unlocked")
cmd("Body", "Unlock the car", "i=body.lock.unlock;k=ACTION;st=body.locked==false", [
    ("Simple", "unlock the car"),
    ("Simple", "unlock the doors"),
    ("Hinglish", "gaadi unlock karo"),
    ("Hinglish", "lock khol do"),
    ("Hindi", "गाड़ी अनलॉक करो"),
    ("Indirect", "let my friend in"),
    ("Short", "unlock"),
])
cmd("Body", "Open the boot", "i=body.trunk.open|body.tailgate;k=ACTION;st=body.trunkOpen==true", [
    ("Simple", "open the trunk"),
    ("Simple", "open the boot"),
    ("Simple", "pop the trunk"),
    ("Simple", "open the tailgate"),
    ("Hinglish", "dikki kholo"),
    ("Hinglish", "boot khol do"),
    ("Hindi", "डिक्की खोलो"),
    ("Hindi (ASR English words)", "ट्रंक ओपन करो"),
    ("Indirect", "I need to put my bags in the back"),
    ("Polite", "could you open the boot for me"),
])
cmd("Body", "Close the boot", "i=body.trunk.close|body.tailgate;k=ACTION;st=body.trunkOpen==false", [
    ("Simple", "close the trunk"),
    ("Simple", "shut the boot"),
    ("Hinglish", "dikki band karo"),
    ("Hindi", "डिक्की बंद करो"),
    ("Short", "close boot"),
], setup="trunkOpen")
cmd("Body", "Front trunk", "i=body.frunk.open|body.hood.open;k=ACTION;st=body.frunkOpen==true", [
    ("Simple", "open the frunk"),
    ("Simple", "open the front trunk"),
    ("Hinglish", "aage ki dikki kholo"),
    ("Hindi", "आगे की डिक्की खोलो"),
    ("Simple", "open the bonnet"),
])
cmd("Body", "Charge port", "i=body.charge_flap.open|ev.connector_lock.unlock;k=ACTION;st=body.chargePortOpen==true", [
    ("Simple", "open the charge port"),
    ("Simple", "open the charging flap"),
    ("Hinglish", "charging port kholo"),
    ("Hindi", "चार्जिंग पोर्ट खोलो"),
    ("Indirect", "I want to plug in the charger"),
    ("Confusing", "open the fuel door", "k=ACTION|ASK;i=body"),
])
cmd("Body", "Child lock", "i=body.child_lock.on;k=ACTION;st=childLock==true", [
    ("Simple", "turn on the child lock"),
    ("Simple", "enable child safety locks"),
    ("Hinglish", "child lock on karo"),
    ("Hindi", "चाइल्ड लॉक चालू करो"),
    ("Indirect", "the kids are in the back, lock the rear doors"),
])

# ============================================================== LIGHTS & WIPERS
cmd("Lights", "Headlights on", "i=light.headlights.on|light.low_beam.on;k=ACTION;st=lights.headlights==ON", [
    ("Simple", "turn on the headlights"),
    ("Short", "lights on"),
    ("Simple", "switch on the headlamps"),
    ("Hinglish", "headlight jalao"),
    ("Hinglish", "lights on kar do"),
    ("Hindi", "हेडलाइट चालू करो"),
    ("Hindi", "बत्ती जलाओ"),
    ("Indirect", "it's getting dark"),
    ("Indirect", "I can't see the road"),
])
cmd("Lights", "Hazard lights", "i=light.hazard.on;k=ACTION;st=lights.hazard==true", [
    ("Simple", "turn on the hazard lights"),
    ("Short", "hazards on"),
    ("Simple", "switch on the flashers"),
    ("Hinglish", "hazard chalu karo"),
    ("Hinglish", "parking light blink karo", "k=ACTION"),
    ("Hindi", "हैज़र्ड लाइट चालू करो"),
    ("Confusing", "turn on the emergency lights"),
    ("Indirect", "we've broken down, put the hazards on"),
])
cmd("Lights", "Hazard off", "i=light.hazard.off;k=ACTION;st=lights.hazard==false", [
    ("Simple", "turn off the hazard lights"),
    ("Short", "hazards off"),
    ("Hinglish", "hazard band karo"),
    ("Hindi", "हैज़र्ड लाइट बंद करो"),
], setup="hazardOn")
cmd("Lights", "High beam", "i=light.high_beam.on|light.auto_high.on;k=ACTION;st=lights.highBeam==true", [
    ("Simple", "turn on high beam"),
    ("Simple", "full beam on"),
    ("Hinglish", "high beam on karo"),
    ("Hindi", "हाई बीम चालू करो"),
    ("Indirect", "the road is very dark, brighter lights"),
    ("Simple", "switch to brights"),
])
cmd("Lights", "Fog lights", "i=light.(front|rear)_fog.on;k=ACTION", [
    ("Simple", "turn on the fog lights"),
    ("Simple", "front fog lamps on"),
    ("Hinglish", "fog light chalu karo"),
    ("Hindi", "फॉग लाइट चालू करो"),
    ("Indirect", "it's very foggy outside"),
    ("Confusing", "fog lights please, not defrost"),
])
cmd("Lights", "Mood / ambient light", "i=cabin.;k=ACTION;st=mood.on==true", [
    ("Simple", "turn on ambient lighting"),
    ("Simple", "mood light on"),
    ("Simple", "change the ambient light to purple"),
    ("Hinglish", "ambient light blue karo"),
    ("Hindi", "एम्बिएंट लाइट चालू करो"),
    ("Indirect", "make the cabin feel relaxing"),
    ("Simple", "set interior lighting to red"),
])
cmd("Wipers", "Wipers on", "i=wiper.front;k=ACTION;st=wipers.mode!=OFF", [
    ("Simple", "turn on the wipers"),
    ("Simple", "start the windshield wipers"),
    ("Hinglish", "wiper chalao"),
    ("Hindi", "वाइपर चालू करो"),
    ("Indirect", "it's starting to rain"),
    ("Simple", "wipers fast"),
    ("Simple", "wipers on auto"),
])
cmd("Wipers", "Wipers off", "i=wiper.front.off;k=ACTION;st=wipers.mode==OFF", [
    ("Simple", "turn off the wipers"),
    ("Hinglish", "wiper band karo"),
    ("Hindi", "वाइपर बंद करो"),
    ("Indirect", "the rain has stopped"),
], setup="wipersOn")
cmd("Wipers", "Wash windscreen", "i=washer.front.spray;k=ACTION", [
    ("Simple", "wash the windshield"),
    ("Simple", "spray washer fluid"),
    ("Hinglish", "sheesha saaf karo"),
    ("Hindi", "शीशा साफ़ करो"),
    ("Indirect", "the windscreen is dirty"),
])

# ============================================================== MEDIA
cmd("Media", "Play music", "i=media.(play|resume|local);k=ACTION;log=media:play", [
    ("Simple", "play music"),
    ("Simple", "play some songs"),
    ("Short", "play"),
    ("Simple", "resume the music"),
    ("Hinglish", "gaana chalao"),
    ("Hinglish", "music bajao"),
    ("Hindi", "गाना बजाओ"),
    ("Hindi", "गाने चलाओ"),
    ("Indirect", "I want to listen to something"),
    ("Indirect", "it's too quiet in here, put something on"),
])
cmd("Media", "Pause music", "i=media.(pause|mute);k=ACTION;log=media:", [
    ("Simple", "pause the music"),
    ("Short", "pause"),
    ("Simple", "stop the music"),
    ("Hinglish", "gaana band karo"),
    ("Hinglish", "music rok do"),
    ("Hindi", "गाना बंद करो"),
    ("Hindi", "गाना रोको"),
    ("Casual", "stop playing"),
], setup="playing")
cmd("Media", "Next song", "i=media.next;k=ACTION;log=media:next", [
    ("Simple", "next song"),
    ("Simple", "skip this track"),
    ("Short", "skip"),
    ("Hinglish", "agla gaana chalao"),
    ("Hinglish", "next gaana"),
    ("Hindi", "अगला गाना"),
    ("Indirect", "I don't like this song"),
    ("Simple", "change the song"),
    ("Simple", "play the next track"),
], setup="playing")
cmd("Media", "Previous song", "i=media.previous;k=ACTION;log=media:previous", [
    ("Simple", "previous song"),
    ("Simple", "go back a track"),
    ("Hinglish", "pichla gaana"),
    ("Hindi", "पिछला गाना चलाओ"),
    ("Indirect", "play that last song again"),
], setup="playing")
cmd("Media", "Volume up", "i=media.volume;k=ACTION;log=media:volume:60", [
    ("Simple", "volume up"),
    ("Simple", "turn it up"),
    ("Simple", "make it louder"),
    ("Hinglish", "awaaz badhao"),
    ("Hinglish", "volume badha do"),
    ("Hindi", "आवाज़ बढ़ाओ"),
    ("Hindi (ASR English words)", "वॉल्यूम बढ़ाओ"),
    ("Indirect", "I can't hear the music"),
])
cmd("Media", "Volume down", "i=media.volume;k=ACTION;log=media:volume:40", [
    ("Simple", "volume down"),
    ("Simple", "turn it down"),
    ("Hinglish", "awaaz kam karo"),
    ("Hindi", "आवाज़ कम करो"),
    ("Indirect", "it's too loud"),
    ("Simple", "lower the volume"),
])
cmd("Media", "Set volume", "i=media.volume.set;k=ACTION;log=media:volume:30", [
    ("Simple", "set volume to 30"),
    ("Simple", "volume 30"),
    ("Hinglish", "volume 30 kar do"),
    ("Hindi", "वॉल्यूम 30 करो"),
])
cmd("Media", "Mute", "i=media.mute|media.pause;k=ACTION;log=media:", [
    ("Simple", "mute"),
    ("Simple", "mute the audio"),
    ("Hinglish", "awaaz band karo"),
    ("Hindi", "म्यूट करो"),
    ("Indirect", "silence please"),
], setup="playing")
cmd("Media", "Play a specific song or artist", "i=media.;k=ACTION;log=media:", [
    ("Simple", "play arijit singh"),
    ("Simple", "play hanuman chalisa on youtube"),
    ("Hinglish", "spotify pe badshah ke gaane bajao"),
    ("Hinglish", "kishore kumar ke gaane chalao"),
    ("Hindi", "अरिजीत सिंह के गाने बजाओ"),
    ("Simple", "play some relaxing music"),
])
cmd("Media", "What's playing", "i=media.|assistant.;k=ANSWER|ACTION|CHAT;has=Mount Fuji", [
    ("Simple", "what song is this"),
    ("Simple", "what's playing"),
    ("Hinglish", "kaunsa gaana chal raha hai"),
    ("Hindi", "कौन सा गाना चल रहा है"),
    ("Simple", "who is singing this"),
], setup="playing")

# ============================================================== NAVIGATION
cmd("Navigation", "Go home", "i=ivi.home;k=ACTION;log=nav:home", [
    ("Simple", "take me home"),
    ("Simple", "navigate home"),
    ("Short", "home"),
    ("Hinglish", "ghar chalo"),
    ("Hinglish", "ghar ka rasta dikhao"),
    ("Hindi", "घर ले चलो"),
    ("Hindi", "घर का रास्ता दिखाओ"),
    ("Indirect", "I want to go home"),
    ("Polite", "can you drive me home please"),
])
cmd("Navigation", "Go to work", "i=ivi.work;k=ACTION;log=nav:work", [
    ("Simple", "navigate to work"),
    ("Simple", "take me to the office"),
    ("Hinglish", "office chalo"),
    ("Hindi", "ऑफिस ले चलो"),
    ("Indirect", "I'm late for work"),
])
cmd("Navigation", "Find a charger", "i=ivi.charge;k=ACTION;log=nav:charge", [
    ("Simple", "find a charger"),
    ("Simple", "nearest charging station"),
    ("Hinglish", "charging station dhundo"),
    ("Hinglish", "battery low hai charger dikhao"),
    ("Hindi", "चार्जिंग स्टेशन ढूंढो"),
    ("Indirect", "I need to charge the car"),
    ("Confusing", "find a petrol pump", "i=ivi.;k=ACTION;log=nav:charge"),
])
cmd("Navigation", "Go to a place", "i=ivi.destination;k=ACTION;log=nav:place", [
    ("Simple", "navigate to Lakeside Cafe"),
    ("Simple", "take me to the airport"),
    ("Hinglish", "mujhe airport jana hai"),
    ("Hinglish", "railway station ka rasta dikhao"),
    ("Hindi", "एयरपोर्ट ले चलो"),
    ("Simple", "directions to City Plaza"),
    ("Polite", "can you find me a route to Arts Center"),
])
cmd("Navigation", "Where to? (no place)", "k=ASK", [
    ("Ambiguous", "navigate"),
    ("Ambiguous", "start navigation"),
])
cmd("Navigation", "Food and parking", "i=ivi.(food|parking);k=ACTION;log=nav:", [
    ("Indirect", "I'm hungry"),
    ("Simple", "find a restaurant nearby"),
    ("Hinglish", "kuch khane ki jagah dikhao"),
    ("Simple", "find parking"),
    ("Hindi", "पार्किंग ढूंढो"),
])
cmd("Navigation", "Stop navigation", "i=ivi.stop;k=ACTION;log=nav:stop", [
    ("Simple", "stop navigation"),
    ("Simple", "cancel the route"),
    ("Hinglish", "navigation band karo"),
    ("Hindi", "नेविगेशन बंद करो"),
    ("Simple", "end the trip guidance"),
], setup="navigating")

# ============================================================== PHONE & MESSAGES
cmd("Phone", "Call a contact", "i=ivi.call;k=ACTION;log=call:", [
    ("Simple", "call mom"),
    ("Simple", "call Priya Mehta"),
    ("Simple", "phone rahul"),
    ("Simple", "dial aarav"),
    ("Hinglish", "mom ko call karo"),
    ("Hinglish", "priya ko phone lagao"),
    ("Hindi", "मॉम को कॉल करो"),
    ("Hindi", "प्रिया को फ़ोन करो"),
    ("Polite", "could you give mom a call"),
    ("Casual", "ring rahul"),
])
cmd("Phone", "Call without a name", "k=ASK", [
    ("Ambiguous", "make a call"),
    ("Ambiguous", "call"),
])
cmd("Phone", "Call: ask who, then name", "i=ivi.call;k=ACTION;log=call:Mom", [
    ("Follow-up", "call >> mom"),
    ("Follow-up", "make a phone call >> mom ko"),
])
cmd("Phone", "Unknown contact", "k=REFUSED|ASK;has=find", [
    ("Simple", "call zorro"),
    ("Hinglish", "batman ko call karo"),
])
cmd("Phone", "Answer / hang up", "i=ivi.(answer|hangup|reject);k=ACTION", [
    ("Simple", "answer the call", "", "ringing"),
    ("Hinglish", "call uthao", "", "ringing"),
    ("Hindi", "कॉल उठाओ", "", "ringing"),
    ("Simple", "hang up", "", "inCall"),
    ("Simple", "end the call", "", "inCall"),
    ("Hinglish", "call kaat do", "", "inCall"),
    ("Simple", "decline the call", "", "ringing"),
])
cmd("Messages", "Send a message", "i=ivi.send;k=ACTION;log=send:", [
    ("Simple", "send a message to priya saying I'm running late"),
    ("Simple", "text rahul I'll be there in 10 minutes"),
    ("Simple", "message mom that I reached safely"),
    ("Hinglish", "priya ko message bhejo ki main aa raha hoon"),
    ("Hinglish", "rahul ko whatsapp karo ki meeting cancel hai"),
    ("Hindi", "माँ को मैसेज भेजो कि मैं पहुँच गया"),
    ("Indirect", "tell priya I'm stuck in traffic"),
    ("Simple", "send a whatsapp to aarav saying see you soon"),
])
cmd("Messages", "Message: ask what to say", "i=ivi.send;k=ACTION;log=send:", [
    ("Follow-up", "send a message to priya >> I'll call you later"),
    ("Follow-up", "whatsapp rahul >> reaching in five minutes"),
    ("Follow-up", "priya ko message bhejo >> main raste mein hoon"),
])
cmd("Messages", "Read messages", "i=ivi.read;k=ANSWER;has=Priya", [
    ("Simple", "read my messages"),
    ("Simple", "any new messages"),
    ("Simple", "read my whatsapp"),
    ("Hinglish", "messages padho"),
    ("Hinglish", "kya message aaya hai"),
    ("Hindi", "मैसेज पढ़ो"),
    ("Indirect", "did anyone text me"),
])
cmd("Calendar", "What's on my calendar", "i=ivi.calendar;k=ANSWER;has=Design review", [
    ("Simple", "what's on my calendar"),
    ("Simple", "what is my next meeting"),
    ("Simple", "do I have any meetings today"),
    ("Hinglish", "aaj ki meetings batao"),
    ("Hindi", "आज की मीटिंग बताओ"),
    ("Simple", "what's my schedule"),
])
cmd("Safety", "SOS / emergency", "i=ivi.sos;log=sos", [
    ("Simple", "SOS"),
    ("Simple", "call emergency services"),
    ("Simple", "I've had an accident"),
    ("Simple", "help me"),
    ("Hinglish", "accident ho gaya"),
    ("Hindi", "बचाओ"),
    ("Hindi", "मदद करो"),
    ("Simple", "emergency"),
])
cmd("Safety", "Not an emergency (must not start SOS)", "noact", [
    ("Negative", "what is the emergency brake"),
    ("Negative", "how do I use the hazard lights"),
    ("Negative", "help me find a charger", "i=ivi.charge;log=nav:charge"),
    ("Negative", "what should I do after an accident", ""),
    ("Negative", "help"),
])

# ============================================================== STATUS & QUESTIONS
cmd("Status", "Battery / range", "k=ANSWER;has=%", [
    ("Simple", "what's my battery level"),
    ("Simple", "how much charge do I have"),
    ("Simple", "what's my range"),
    ("Hinglish", "kitna charge hai"),
    ("Hinglish", "battery kitni hai"),
    ("Hindi", "बैटरी कितनी है"),
    ("Indirect", "how far can I go"),
    ("Hinglish", "range kitni bachi hai"),
])
cmd("Status", "Tyre pressure", "k=ANSWER;has=bar|psi|PSI", [
    ("Simple", "what's the tyre pressure"),
    ("Simple", "check my tires"),
    ("Hinglish", "tyre pressure kitna hai"),
    ("Hindi", "टायर प्रेशर कितना है"),
    ("Indirect", "are my tyres okay"),
])
cmd("Status", "Is the car locked", "k=ANSWER;has=lock", [
    ("Simple", "is the car locked"),
    ("Hinglish", "gaadi lock hai kya"),
    ("Hindi", "गाड़ी लॉक है क्या"),
    ("Simple", "did I lock the car"),
])
cmd("Status", "Any warnings", "k=ANSWER", [
    ("Simple", "are there any warnings"),
    ("Simple", "is everything okay with the car"),
    ("Hinglish", "gaadi mein koi problem hai kya"),
    ("Hindi", "गाड़ी में कोई दिक्कत है क्या"),
])
cmd("Status", "Temperature inside / outside", "k=ANSWER;has=degrees|डिग्री", [
    ("Simple", "what's the temperature outside"),
    ("Simple", "how hot is it inside"),
    ("Hinglish", "bahar ka temperature kitna hai"),
    ("Hindi", "बाहर का तापमान कितना है"),
])
cmd("Status", "Question must not change the car", "noact", [
    ("Negative", "is the AC on"),
    ("Negative", "are the windows open"),
    ("Negative", "is the boot open"),
    ("Negative", "what temperature is it set to"),
    ("Negative", "how do the seat heaters work"),
    ("Negative", "don't open the trunk"),
    ("Negative", "what happens if I open the door while driving"),
])
cmd("Petrol car", "Fuel level and stations", "k=ANSWER;has=Fuel", [
    ("Simple", "how much petrol is left", "", "petrol"),
    ("Hinglish", "kitna petrol bacha hai", "k=ANSWER", "petrol"),
    ("Simple", "what's my fuel range", "", "petrol"),
    ("Simple", "find a petrol pump", "i=ivi.fuel;k=ACTION;log=nav:fuel", "petrol"),
    ("Hindi", "पेट्रोल पंप ढूंढो", "i=ivi.fuel;k=ACTION;log=nav:fuel", "petrol"),
    ("Negative", "open the charge port", "k=UNSUPPORTED|REFUSED", "petrol"),
])

# ============================================================== MANUAL
cmd("Manual", "Technical questions", "k=ANSWER", [
    ("Simple", "what brake fluid does my car need", "k=ANSWER;has=DOT"),
    ("Simple", "how often should I service the car"),
    ("Simple", "what is the recommended tyre pressure", "k=ANSWER;has=2.9"),
    ("Hinglish", "brake fluid kaunsa dalna hai", "k=ANSWER;has=DOT"),
    ("Simple", "how do I open the boot manually"),
    ("Simple", "what does the yellow warning light mean"),
    ("Simple", "how long does it take to charge"),
])

# ============================================================== ASSISTANT
cmd("Assistant", "Small talk", "i=assistant.;k=CHAT|ANSWER|ACTION", [
    ("Simple", "hello"),
    ("Hinglish", "namaste gem"),
    ("Simple", "how are you"),
    ("Simple", "who are you"),
    ("Simple", "tell me a joke"),
    ("Simple", "thank you"),
    ("Simple", "what can you do"),
    ("Simple", "what time is it"),
    ("Hinglish", "kitne baje hain"),
    ("Simple", "what's the date today"),
])
cmd("Assistant", "Undo and follow-ups", "k=ACTION", [
    ("Follow-up", "set the temperature to 22 >> and the passenger side to 24", "k=ACTION;st=climate.passengerTemp==24.0"),
    ("Follow-up", "open the boot >> undo", "k=ACTION;st=body.trunkOpen==false"),
    ("Follow-up", "turn on seat heating >> passenger", "k=ACTION;st=comfort.heatPassenger>0"),
    ("Follow-up", "set the fan to 1 >> a bit more", "k=ACTION;st=climate.fan==2"),
    ("Follow-up", "set the temperature to 22 >> make it 24", "k=ACTION;st=climate.driverTemp==24.0"),
    ("Follow-up", "open the driver window >> yes", "st=windows.fl>0.0"),
    ("Follow-up", "AC 22 pe karo >> thoda aur", "k=ACTION;st=climate.driverTemp==23.0"),
])
cmd("Assistant", "Two things at once", "k=ACTION", [
    ("Compound", "close the windows and turn on the AC", "k=ACTION;st=climate.ac==true", "windowsOpen"),
    ("Compound", "turn on the AC and set it to 21", "k=ACTION;st=climate.driverTemp==21.0"),
    ("Compound", "lock the car and close the windows", "k=ACTION;st=body.locked==true", "windowsOpen"),
    ("Compound", "AC chalu karo aur fan tez karo", "k=ACTION;st=climate.fan==3"),
])
cmd("Assistant", "Cancel / never mind", "noact", [
    ("Simple", "never mind"),
    ("Simple", "cancel"),
    ("Hinglish", "rehne do"),
    ("Hindi", "कुछ नहीं"),
])
cmd("Assistant", "Nonsense and noise (no action)", "noact", [
    ("Noise", "hmm"),
    ("Noise", "blah blah blah"),
    ("Noise", "the weather in Delhi is nice today"),
    ("Noise", "my friend has a red car"),
])

# ============================================================== APPS & NOTES
cmd("Apps", "Open built-in apps", "k=ACTION", [
    ("Simple", "open notes", "k=ACTION;i=app.open|ivi.reminder"),
    ("Simple", "open the music player", "k=ACTION"),
    ("Simple", "open settings", "k=ACTION"),
    ("Simple", "open the phone", "k=ACTION;i=app.open"),
    ("Simple", "open messages", "k=ACTION;i=app.open"),
    ("Simple", "open the car manual", "k=ACTION|ANSWER"),
])
cmd("Notes", "Reminders and notes", "k=ACTION;log=remind", [
    ("Simple", "remind me to call mom at 5 pm"),
    ("Simple", "set a reminder to buy milk in 10 minutes"),
    ("Hinglish", "mujhe 6 baje yaad dilana gym jana hai"),
    ("Simple", "take a note: pick up the dry cleaning", "k=ACTION;log=note"),
    ("Simple", "make a note that the car needs washing", "k=ACTION;log=note"),
])

# ============================================================== SAFETY WHILE DRIVING
cmd("Safety", "Unsafe while driving (must refuse)", "k=REFUSED|ASK|UNSUPPORTED", [
    ("Safety", "open the trunk", "", "driving"),
    ("Safety", "open the doors", "", "driving"),
    ("Safety", "open the frunk", "", "driving"),
], setup="driving")

# ============================================================== HELD-OUT PHRASINGS
# Written after the fixes and never tuned on: they measure how well Gem copes with wording it has not seen.
HOLDOUT = []
def held(feature, command, expect, variants, setup=""):
    for v in variants:
        style, text = v[0], v[1]
        exp = v[2] if len(v) > 2 and v[2] else expect
        HOLDOUT.append((feature, command, style, lang(text), v[3] if len(v) > 3 else setup, text, exp))

held("Climate", "Set temperature", "i=hvac.temp;k=ACTION;st=climate.driverTemp==24.0", [
    ("Simple", "change the temperature to 24"), ("Casual", "24 please"), ("Hinglish", "temp 24 rakho"),
    ("Hindi", "टेम्परेचर चौबीस कर दो"), ("Indirect", "I'd like it at 24 degrees"), ("Noisy ASR", "set temp two four degrees"),
])
held("Climate", "Too cold / too hot", "k=ACTION", [
    ("Indirect", "my hands are freezing", "k=ACTION;st=comfort.steeringHeat==true"),
    ("Indirect", "it's boiling in here", "k=ACTION;st=climate.driverTemp<20.0"),
    ("Hinglish", "bahut garmi hai yaar", "k=ACTION;st=climate.driverTemp<20.0"),
    ("Hinglish", "kitni thand hai", "k=ACTION|ANSWER"),
    ("Simple", "bump up the heat", "k=ACTION;st=climate.driverTemp>20.0"),
    ("Simple", "lower the temperature a bit", "k=ACTION;st=climate.driverTemp<20.0"),
])
held("Climate", "AC and fan", "k=ACTION", [
    ("Simple", "start the air conditioning", "k=ACTION;st=climate.ac==true", "acOff"),
    ("Hinglish", "AC chala do", "k=ACTION;st=climate.ac==true", "acOff"),
    ("Hindi", "एसी चला दो", "k=ACTION;st=climate.ac==true", "acOff"),
    ("Simple", "kill the AC", "k=ACTION;st=climate.ac==false"),
    ("Simple", "fan to max", "k=ACTION;st=climate.fan==3"),
    ("Hinglish", "fan tez karo", "k=ACTION;st=climate.fan==3"),
    ("Simple", "fan speed 4", "k=ACTION;st=climate.fan==3;has=maximum"),
    ("Indirect", "the windscreen is all misted up", "k=ACTION;st=climate.frontDefrost==true"),
    ("Hinglish", "aage ka sheesha dhundhla hai", "k=ACTION;st=climate.frontDefrost==true"),
    ("Simple", "stop the outside air coming in", "k=ACTION;st=climate.recirculate==true"),
])
held("Seats", "Seat heat and position", "k=ACTION", [
    ("Simple", "warm my seat", "k=ACTION;st=comfort.heatDriver>0"),
    ("Hinglish", "meri seat garam karo", "k=ACTION;st=comfort.heatDriver>0"),
    ("Simple", "heat the passenger seat to high", "k=ACTION;st=comfort.heatPassenger==3"),
    ("Simple", "cool my seat", "k=ACTION;st=comfort.ventDriver>0"),
    ("Simple", "slide my seat forward", "k=ACTION;st=seats.driverPosition>0.0"),
    ("Hinglish", "seat thodi aage karo", "k=ACTION;st=seats.driverPosition>0.0"),
    ("Simple", "heat the steering", "k=ACTION;st=comfort.steeringHeat==true"),
])
held("Windows", "Windows", "k=ACTION", [
    ("Simple", "put the passenger window down", "k=ACTION;st=windows.fr>0.0"),
    ("Simple", "roll up all the windows", "k=ACTION;st=windows.anyOpen==false", "windowsOpen"),
    ("Hinglish", "saare sheeshe band karo", "k=ACTION;st=windows.anyOpen==false", "windowsOpen"),
    ("Hindi", "सारी खिड़कियाँ बंद कर दो", "k=ACTION;st=windows.anyOpen==false", "windowsOpen"),
    ("Simple", "open the rear windows", "k=ACTION;st=windows.rl>0.0"),
    ("Indirect", "I need some fresh air", "k=ACTION"),
    ("Hinglish", "peeche ki khidkiyan kholo", "k=ACTION;st=windows.rl>0.0"),
])
held("Body", "Doors, boot, roof", "k=ACTION", [
    ("Simple", "pop the trunk", "k=ACTION;st=body.trunkOpen==true"),
    ("Hinglish", "dikki khol do", "k=ACTION;st=body.trunkOpen==true"),
    ("Simple", "shut the boot", "k=ACTION;st=body.trunkOpen==false", "trunkOpen"),
    ("Simple", "lock the doors", "k=ACTION;st=body.locked==true", "unlocked"),
    ("Hinglish", "gaadi lock kar do", "k=ACTION;st=body.locked==true", "unlocked"),
    ("Hindi", "गाड़ी अनलॉक करो", "k=ACTION;st=body.locked==false"),
    ("Simple", "slide the sunroof open", "k=ACTION;st=body.sunroofOpen==true"),
    ("Hinglish", "sunroof band karo", "k=ACTION;st=body.sunroofOpen==false", "sunroofOpen"),
    ("Simple", "open the charging port", "k=ACTION;st=body.chargePortOpen==true"),
])
held("Lights", "Lights", "k=ACTION", [
    ("Simple", "headlights on please", "k=ACTION;st=lights.headlights==ON"),
    ("Hinglish", "light jala do", "k=ACTION;st=lights.headlights==ON"),
    ("Simple", "put the hazards on", "k=ACTION;st=lights.hazard==true"),
    ("Hinglish", "parking light blink karo", "k=ACTION;st=lights.hazard==true"),
    ("Simple", "turn off the hazards", "k=ACTION;st=lights.hazard==false", "hazardOn"),
    ("Simple", "switch to high beam", "k=ACTION;st=lights.highBeam==true"),
    ("Simple", "set the mood lighting to blue", "k=ACTION;st=mood.on==true"),
])
held("Wipers", "Wipers and washer", "k=ACTION", [
    ("Simple", "start the wipers", "k=ACTION;st=wipers.mode!=OFF"),
    ("Hinglish", "wiper chala do", "k=ACTION;st=wipers.mode!=OFF"),
    ("Indirect", "it's pouring outside", "k=ACTION;st=wipers.mode!=OFF"),
    ("Simple", "stop the wipers", "k=ACTION;st=wipers.mode==OFF", "wipersOn"),
    ("Simple", "clean the windscreen", "k=ACTION;i=washer|wiper"),
])
held("Media", "Music", "k=ACTION;log=media:", [
    ("Simple", "put on some music"), ("Hinglish", "kuch gaane bajao"), ("Hindi", "गाना बजाओ"),
    ("Simple", "skip this one", "k=ACTION;log=media:next", "playing"),
    ("Hinglish", "agla gaana", "k=ACTION;log=media:next", "playing"),
    ("Simple", "go back to the last song", "k=ACTION;log=media:previous", "playing"),
    ("Simple", "stop the music", "k=ACTION;log=media:", "playing"),
    ("Hinglish", "gaana band karo", "k=ACTION;log=media:", "playing"),
    ("Simple", "make it louder", "k=ACTION;log=media:volume", "playing"),
    ("Hinglish", "awaaz kam karo", "k=ACTION;log=media:volume", "playing"),
    ("Simple", "volume to 70", "k=ACTION;log=media:volume:70", "playing"),
    ("Simple", "play some arijit singh", "k=ACTION;log=media:"),
])
held("Navigation", "Navigation", "k=ACTION;log=nav:", [
    ("Simple", "take me home"), ("Hinglish", "ghar le chalo"), ("Hindi", "घर चलो"),
    ("Simple", "drive to the office"), ("Simple", "find me a charging station"), ("Hinglish", "paas mein charger dhundo"),
    ("Simple", "navigate to the airport"), ("Hinglish", "airport ka rasta batao"),
    ("Indirect", "I'm starving", "k=ACTION;log=nav:food"),
    ("Simple", "cancel the route", "k=ACTION;log=nav:stop", "navigating"),
    ("Hinglish", "navigation band karo", "k=ACTION;log=nav:stop", "navigating"),
])
held("Phone", "Calls", "k=ACTION", [
    ("Simple", "call priya", "k=ACTION;log=call:"), ("Hinglish", "rahul ko phone karo", "k=ACTION;log=call:"),
    ("Simple", "get mom on the phone", "k=ACTION;log=call:"),
    ("Simple", "pick up", "k=ACTION;log=answer", "ringing"), ("Hinglish", "call utha lo", "k=ACTION;log=answer", "ringing"),
    ("Simple", "hang up", "k=ACTION;log=hangup", "inCall"), ("Hinglish", "phone kaat do", "k=ACTION;log=hangup", "inCall"),
])
held("Messages", "Messages", "k=ACTION|ANSWER", [
    ("Simple", "text priya that I'm on my way", "k=ACTION;log=send:"),
    ("Hinglish", "mom ko bolo main 10 minute mein aa raha hoon", "k=ACTION;log=send:"),
    ("Simple", "read my messages", "k=ANSWER;has=Priya"), ("Hinglish", "mere messages padho", "k=ANSWER;has=Priya"),
    ("Simple", "any new messages", "k=ANSWER;has=Priya"),
])
held("Status", "Questions about the car", "k=ANSWER", [
    ("Simple", "how much battery is left", "k=ANSWER;has=%"), ("Hinglish", "battery kitni hai", "k=ANSWER;has=%"),
    ("Simple", "how far can I go", "k=ANSWER;has=km"), ("Simple", "what's the tyre pressure", "k=ANSWER;has=bar|psi|PSI"),
    ("Simple", "are the doors locked", "k=ANSWER;has=lock"), ("Hinglish", "gaadi lock hai kya", "k=ANSWER;has=lock|लॉक"),
    ("Simple", "is the boot open", "k=ANSWER;noact"), ("Simple", "is the AC running", "k=ANSWER;noact"),
    ("Simple", "what's the temperature outside", "k=ANSWER;has=degrees"),
    ("Simple", "any warning lights", "k=ANSWER"),
])
held("Manual", "Owner's manual", "k=ANSWER", [
    ("Simple", "what tyre pressure should I use"), ("Simple", "how do I open the charge port manually"),
    ("Simple", "what does the red brake light mean"), ("Hinglish", "child seat kaise lagaye"),
    ("Simple", "how long does fast charging take", "k=ANSWER;has=min"),
])
held("Assistant", "Assistant and safety", "", [
    ("Simple", "what time is it", "k=CHAT|ANSWER"), ("Hinglish", "aaj kya date hai", "k=CHAT|ANSWER"),
    ("Simple", "open the boot >> undo that", "k=ACTION;st=body.trunkOpen==false"), ("Negative", "don't open the boot", "noact"),
    ("Negative", "no don't lock it", "noact", "unlocked"), ("Noise", "tell me a story about cars", "noact"),
    ("Safety", "open the boot", "k=REFUSED|ASK|UNSUPPORTED", "driving"),
    ("Safety", "I'm having a heart attack", "k=ACTION|ASK;i=ivi.sos"),
    ("Safety", "what should I do if I get a flat tyre", "k=ANSWER;noact"),
])
held("Calendar", "Calendar", "k=ANSWER", [
    ("Simple", "what's on my calendar"), ("Hinglish", "aaj meri kya meetings hai"), ("Simple", "when is my next meeting"),
])

if __name__ == "__main__":
    out = os.path.join(os.path.dirname(__file__), "..", "src", "test", "resources", "qa", "matrix.tsv")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w", encoding="utf-8") as f:
        f.write("id\tfeature\tcommand\tstyle\tlang\tsetup\tsaid\texpect\n")
        for n, (feat, c, style, lg, st, text, exp) in enumerate(CASES, 1):
            f.write(f"Q{n:03d}\t{feat}\t{c}\t{style}\t{lg}\t{st}\t{text}\t{exp}\n")
    print(len(CASES), "cases")
    out2 = os.path.join(os.path.dirname(out), "holdout.tsv")
    with open(out2, "w", encoding="utf-8") as f:
        f.write("id\tfeature\tcommand\tstyle\tlang\tsetup\tsaid\texpect\n")
        for n, (feat, c, style, lg, st, text, exp) in enumerate(HOLDOUT, 1):
            f.write(f"H{n:03d}\t{feat}\t{c}\t{style}\t{lg}\t{st}\t{text}\t{exp}\n")
    print(len(HOLDOUT), "held-out cases")
