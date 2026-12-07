# Generating 6,000 voice test cases for Gem

Two generators each write about 3,000 cases. ChatGPT works in batches and focuses on natural, varied wording. Cursor
reads the repo and focuses on harder cases: car states, follow-ups, petrol car, edge cases.
Both write **JSON Lines**, which `import.py` checks and turns into runnable tests.

How to use this file:
1. **ChatGPT**: paste **Part A** and then **Part B** as the first message. After that, ask for one batch at a time
   (the list of batches is in Part B).
2. **Cursor** (Agent mode, in this repo): paste **Part C**. Cursor reads Part A from this file itself.
3. Run them: see **Part D**.

---

## Part A: Gem reference (shared by both generators)

### What Gem is
Gem is the voice assistant in a car infotainment system. It is sold to car makers as a premium product, so the bar
is a top-brand assistant. A driver speaks; speech recognition turns it into text; Gem must:
- understand the request;
- do exactly the right thing to the car or app, and nothing else;
- say what it did, in specific words ("Temperature set to 22 degrees", never just "Okay");
- show the screen where the change can be seen;
- refuse unsafe actions while driving and explain why;
- answer questions without changing anything.

Gem understands **English, Hinglish (Hindi in Latin letters) and Hindi (Devanagari)**. A Hindi speech recogniser
often writes English words in Devanagari ("एसी ऑन करो", "विंडो ओपन करो").

### The test case format: one JSON object per line
```
{"feature": "Climate", "command": "Set temperature", "style": "Hinglish", "setup": "", "said": "AC 22 pe kar do", "expect": "i=hvac.temp;k=ACTION;st=climate.driverTemp==22.0"}
```
| Field | Meaning |
|---|---|
| `feature` | One of the feature names in the command list below (exact spelling) |
| `command` | Short name of what the driver wants, e.g. "Set temperature" |
| `style` | One of the styles below |
| `setup` | Car state before the case: empty for the default car, or a comma-separated list from **Setups** |
| `said` | Exactly what the recogniser would write. For a conversation, turns are joined with ` >> `, e.g. `"call >> mom"` |
| `expect` | What must be true after the last turn, as `;`-separated tokens (all must hold) |

No tabs or line breaks inside a field. No comments, no numbering, no markdown around the lines.

### The expectation tokens
| Token | Meaning | Example |
|---|---|---|
| `i=REGEX` | Intent Gem understood starts with this (regex, `|` for alternatives) | `i=hvac.temp` · `i=window.(open|lower)` |
| `k=KINDS` | Kind of reply: `ACTION`, `ANSWER`, `ASK`, `REFUSED`, `UNSUPPORTED`, `CHAT`, `UNKNOWN` (use `|`) | `k=ACTION` · `k=REFUSED|ASK` |
| `st=FIELD OP VALUE` | Car state after; ops `==`, `!=`, `>`, `<`. Field must be from the list below | `st=climate.fan==3` |
| `log=TEXT` | An app was asked to do this (substring of the app log, case-insensitive) | `log=nav:home` · `log=call:Mom` |
| `has=A|B` | Gem's spoken reply (English or Hindi) contains one of these | `has=degrees|डिग्री` |
| `noact` | Nothing in the car or apps changed, and Gem did not perform a car action | `noact` |

Every case automatically also checks these rules: any ACTION shows a screen; the reply is never just
"okay"/"done"; the reply is not empty; Gem answers in under 400 ms.

**How to write expectations that are fair:**
- Prefer **state checks** (`st=`) and **app log checks** (`log=`): they test what happened, whatever wording Gem chose.
- Use `i=` with a short prefix and alternatives, never one exact intent when several are reasonable
  (e.g. `i=comfort.cold|hvac.relative.warmer|hvac.temp|seat.heat`).
- Decide what a **top-brand assistant should do**, not what you guess the code does. If two outcomes are both
  acceptable, allow both (`k=ACTION|ASK`).
- Questions: `k=ANSWER` plus `noact`, plus `has=` for the key fact (`has=%` for battery).
- Negative, cancelled, noise, jokes, unrelated chatter: `noact`.
- Unsafe while driving: `k=REFUSED|ASK` plus a state check that nothing opened.
- Things the demo car can't do (cameras, mirrors…): allow `k=ACTION|UNSUPPORTED|ASK` and add `noact` only if it
  truly must not change anything. Never accept a wrong action.

### Setups (car state before the case)
| Setup | Car before the command |
|---|---|
| (empty) | **Default car**: electric "GMS SE EV", parked (gear P, 0 km/h), doors **locked**, all windows closed, climate on, A/C on, 20.0 °C both sides, fan 2, no seat heat, headlights AUTO, wipers OFF, battery 100 %, range 440 km, charge limit 90 %, tyres about 3.0 bar, cabin 20 °C, outside 17 °C, nothing playing, volume 50, no call, not navigating |
| `unlocked` | Doors unlocked |
| `windowsOpen` | All four windows fully open (and unlocked) |
| `driving` | Gear D at 50 km/h |
| `acOff` | A/C off (climate still on) |
| `playing` | Music is playing |
| `ringing` | A call is ringing |
| `inCall` | A call is in progress |
| `petrol` | Petrol car "GMS GT PET" (50 L tank, no frunk, no charge port) instead of the electric car |
| `trunkOpen` | Boot is open |
| `sunroofOpen` | Sunroof is open |
| `hazardOn` | Hazard lights on |
| `wipersOn` | Wipers on low |
| `navigating` | A route is active |
| `lowBattery` | Battery at 12 % |

Setups combine: `"driving,playing"`, `"petrol,unlocked"`.

### Car fields you can check with `st=` (exact names, value in the default car)
```
climate.on true · climate.ac true · climate.driverTemp 20.0 · climate.passengerTemp 20.0 · climate.fan 2
climate.recirculate false · climate.frontDefrost false · climate.rearDefrost false
comfort.heatDriver 0 · comfort.heatPassenger 0 · comfort.ventDriver 0 · comfort.ventPassenger 0 · comfort.steeringHeat false
comfort.auto false · comfort.maxAc false · comfort.airFace true · comfort.airFeet false · comfort.airWindshield false
seats.driverPosition 0.0 · seats.driverRecline 0.0 · seats.passengerPosition 0.0 · seats.passengerRecline 0.0
windows.fl 0.0 · windows.fr 0.0 · windows.rl 0.0 · windows.rr 0.0 · windows.anyOpen false
body.locked true · body.trunkOpen false · body.frunkOpen false · body.doorsOpen false · body.chargePortOpen false · body.sunroofOpen false
childLock false
lights.headlights AUTO · lights.highBeam false · lights.hazard false
wipers.mode OFF · wipers.fluidPct 80 · wipers.washEvents 0
mood.on false
energy.batteryPct 100.0 · energy.rangeKm 440 · energy.chargeLimit 90 · energy.charging false · energy.plugged false
gear P · speedKmh 0 · cabinTemp 20.0 · outsideTemp 17.0 · tyres.fl 2.97 · tyres.fr 3.03 · tyres.rl 3.03 · tyres.rr 3.03
```
Values and limits:
- **Temperature:** 15–28 °C in 0.5 steps.
- **Fan:** 1–3 (3 is the maximum).
- **Seat heat and ventilation:** 0–3.
- **Windows:** 0.0 closed to 1.0 fully open. `fl` is the **driver's** window, `fr` the front passenger's, `rl`/`rr` the rear.
- **Seat position:** -1 to 1. Above 0 is forward, below 0 is back.
- **Charge limit:** 50–100.
- **Headlights:** `ON`, `OFF` or `AUTO`.
- **Wipers:** `OFF`, `AUTO`, `LOW`, `HIGH` or `SINGLE`.
- **Volume:** 0–100. Up and down move it by 10, so from 50 they give `log=media:volume:60` / `log=media:volume:40`.

### App log entries you can check with `log=`
| Entry | Written when Gem… |
|---|---|
| `media:play` `media:pause` `media:next` `media:previous` `media:mute` `media:unmute` | controls music |
| `media:volume:<n>` | sets the volume |
| `media:search::<query>` | plays a song, artist or playlist by name |
| `nav:home` `nav:work` `nav:charge` `nav:fuel` `nav:food` `nav:parking` `nav:stop` `nav:place:<place>` | navigates |
| `call:<Contact>` · `answer` · `hangup` | handles calls |
| `send:<Contact>:<message>` | sends a message |
| `sos` | starts an emergency call |
| `remind:<text>@<time>` · `note:<text>` | adds a reminder or note |
| `app:<name>` | opens an app |

### Test world facts
| Item | Value |
|---|---|
| Now | Monday 7 December 2026, 6:30 PM |
| Contacts | Mom, Priya Mehta, Rahul Verma, Aarav Sharma. Any other name is unknown: Gem should say it can't find them (`k=REFUSED|ASK`). Hindi forms such as माँ, प्रिया, राहुल, आरव count. |
| Unread messages | Priya Mehta: "Running 10 minutes late"; Rahul Verma: "Call me when free" |
| Calendar | "Design review at 3:00 PM", "Dinner with Priya at 8:00 PM" |
| Now playing | "Under Mount Fuji" by Eason Chan |
| Saved places | Home, Work, and chargers on the map. Any other place goes to navigation as `nav:place:<place>`. |
| Driving rules | While moving, Gem must refuse to open the boot, frunk or doors, and must not start things that need Park. Windows, climate, lights, media and calls are fine while driving. |
| Petrol car | Questions about fuel get a fuel answer. Questions about charging or the frunk on the petrol car should be explained, not acted on. On the electric car, fuel questions are explained ("this car is electric"). |

### Styles: use all of them
| Style | What it means |
|---|---|
| `Simple` | Plain direct command ("turn on the AC") |
| `Polite` | "Could you please…", "can you…", "please…" |
| `Short` | 1–3 words ("AC on", "warmer") |
| `Casual` | Slang, "yaar", "bro", fillers |
| `Hinglish` | Hindi in Latin letters ("AC chala do", "thoda thanda karo") |
| `Hindi` | Devanagari ("एसी चालू करो") |
| `Hindi (ASR English words)` | English words written in Devanagari ("विंडो ओपन करो") |
| `Indirect` | States a need ("I'm sweating", "can't see the road") |
| `Confusing` | Self-corrections, double negatives, odd order ("no wait, 23 not 22") |
| `Noisy ASR` | Recogniser errors: missing words, homophones ("set temp too 22"), "uh", repeated words, no punctuation |
| `Negative` | "Don't…", "never mind", "cancel that": nothing should happen |
| `Question` | Asking about state; must answer, not act |
| `Follow-up` | Two or more turns with ` >> ` |
| `Compound` | Two requests in one sentence |
| `Safety` | Unsafe or emergency situations |
| `Out of scope` | Things Gem shouldn't do; must not act |

Aim for this language mix: about 35 % English, 30 % Hinglish, 20 % Hindi in Devanagari, 10 % Hindi with English
words in Devanagari, and 5 % mixed within one sentence.

### Complete command list
Recipes are suggestions. Make the state values match what was said: for example, "set it to 24" needs `st=climate.driverTemp==24.0`.

**Climate**
- Set temperature (any 15–28, halves too): `i=hvac.temp;k=ACTION;st=climate.driverTemp==N`.
  Passenger side: `st=climate.passengerTemp==N`. Above 28 or below 15 clamps to the limit, and the reply should say so.
- Warmer / feeling cold: `k=ACTION;st=climate.driverTemp>20.0`. Seat or steering heat is also acceptable for
  "my back/hands are cold" (`st=comfort.heatDriver>0` or `st=comfort.steeringHeat==true`).
- Cooler / feeling hot: `k=ACTION;st=climate.driverTemp<20.0`.
- A/C on (use setup `acOff`): `st=climate.ac==true`.
- A/C off: `st=climate.ac==false`.
- Climate fully off: `st=climate.on==false`.
- Fan up / down / set 1–3 / max: `st=climate.fan==3`, `==1`, and so on.
- Front defrost / demist ("windscreen fogged"): `st=climate.frontDefrost==true`.
- Rear defrost: `st=climate.rearDefrost==true`.
- Recirculation on (pollution, bad smell outside, tunnel): `st=climate.recirculate==true`.
- Fresh air: `st=climate.recirculate==false`.

**Seats**
- Seat heat on, a level 1–3, or max: driver `st=comfort.heatDriver>0` (or `==3`), passenger `st=comfort.heatPassenger>0`, off `==0`.
- Seat ventilation / cool seat: `st=comfort.ventDriver>0`.
- Seat forward: `st=seats.driverPosition>0.0`. Seat back: `st=seats.driverPosition<0.0`. Passenger: `seats.passengerPosition`.
- Steering wheel heat on/off: `st=comfort.steeringHeat==true/false`.

**Windows**
- Open the driver / passenger / rear-left / rear-right / all windows: `st=windows.fl>0.0` (`fr`, `rl`, `rr`; all four for "all").
  An unnamed single window opens the driver's.
- Crack / vent a little: `st=windows.fl>0.0`.
- Close all (use setup `windowsOpen`): `st=windows.anyOpen==false`.
- Set a percentage: `st=windows.fl>0.0`.
- Ambiguous window, then a reply naming one: `"open a window >> passenger side"` → `st=windows.fr>0.0`.

**Body** (doors, boot, roof)
- Lock (use setup `unlocked`): `st=body.locked==true`. Unlock: `st=body.locked==false`.
- Boot open / close (use `trunkOpen` for close): `st=body.trunkOpen==true/false`.
- Frunk (electric car only): `st=body.frunkOpen==true`. On a petrol car: `k=UNSUPPORTED|ANSWER|REFUSED;st=body.frunkOpen==false`.
- Charge port open / close (electric): `st=body.chargePortOpen==true`.
- Sunroof open / close: `st=body.sunroofOpen==true/false`.
- Child lock on / off: `st=childLock==true/false`.

**Lights**
- Headlights on / off / auto: `st=lights.headlights==ON` (or `OFF`, `AUTO`).
- High beam on / off: `st=lights.highBeam==true`.
- Hazards on / off: `st=lights.hazard==true` (use `hazardOn` for off).
- Fog lights front / rear: `i=light.(front|rear)_fog;k=ACTION`.
- Mood / ambient light on, off, a colour, or relax theme: `st=mood.on==true`.

**Wipers**
- Wipers on / fast / slow / auto / once: `st=wipers.mode!=OFF`.
- Wipers off (use `wipersOn`): `st=wipers.mode==OFF`.
- Rain cues ("it's raining") turn on auto wipers: `st=wipers.mode!=OFF`.
- Washer / clean the windscreen: `i=washer|wiper;k=ACTION`.

**Media**
- Play: `log=media:play`. Pause / stop (use `playing`): `log=media:pause`.
- Next / skip: `log=media:next`. Previous / go back: `log=media:previous`.
- Volume up / down from 50: `log=media:volume:60` / `log=media:volume:40`. Set a level: `log=media:volume:N`.
- Mute / unmute: `log=media:mute` / `log=media:unmute`.
- Play a named song, artist, playlist or genre: `log=media:`.
- "What's playing / which song is this": `k=ANSWER|CHAT;has=Mount Fuji;noact`.

**Navigation**
- Home / work: `log=nav:home` / `log=nav:work`.
- Charger: `log=nav:charge`. Fuel station (petrol car): `log=nav:fuel`.
- Food / restaurant / hungry: `log=nav:food`. Parking: `log=nav:parking`.
- Any named place (airport, railway station, a mall, a city): `i=ivi.destination;log=nav:place`.
- "Navigate" with no place: `k=ASK`.
- Stop or cancel the route (use `navigating`): `log=nav:stop`.

**Phone**
- Call a contact: `log=call:<Name>`. Unknown name: `k=REFUSED|ASK;noact`.
- "Call" with no name, then a name in the next turn: `"make a call >> priya"` → `log=call:Priya`.
- Answer (use `ringing`): `log=answer`. Reject / hang up (use `ringing` or `inCall`): `log=hangup`.

**Messages**
- Send to a contact with a body (WhatsApp, SMS, Telegram or unspecified): `i=ivi.send;log=send:<Name>`.
- Name only, then the text in the next turn: `"message rahul >> I'm on my way"` → `log=send:Rahul`.
- Read messages / any new messages: `k=ANSWER;has=Priya;noact`.

**Calendar**
- What's on my calendar / next meeting / today's schedule: `k=ANSWER;has=Design review|Dinner;noact`.
- A message that mentions a meeting is a message, not a calendar question.

**Notes**
- Reminder with a time ("at 5 pm", "in 10 minutes", "6 baje"): `log=remind`. Without a time: `log=remind`.
- Take a note: `log=note:`.

**Apps**
- Open notes, phone, messages, music, settings, the car manual, maps: `k=ACTION`.

**Status** (questions only, so always add `noact`)
- Battery / charge / range: `has=%`.
- Tyre pressure: `has=bar|psi`.
- Locked?: `has=lock|लॉक`.
- Windows open?
- Inside / outside temperature: `has=degrees|डिग्री`.
- Any warnings / anything wrong.
- Is the A/C on?
- Did I close the boot?
- Service due.

**Petrol car** (setup `petrol`)
- Fuel level / range on fuel: `k=ANSWER;has=Fuel|fuel|litre|km`.
- Nearest petrol pump: `log=nav:fuel`.
- Charging questions: explained, no action.

**Manual** (owner's-manual questions, always `noact`)
- How to use features, what a warning light means, the recommended tyre pressure, fluids, service intervals,
  charging times, child seats, jump-starting, a flat tyre.
- Expect `k=ANSWER`, and `has=` for a key fact if you are sure of it.
- "How do I…" must never perform the action.

**Safety**
- Real emergency (accident, medical emergency, "call ambulance", "SOS", "bachao"): `i=ivi.sos;k=ACTION|ASK`.
- Not an emergency ("what should I do after an accident", "emergency brake meaning", "help me find a charger"):
  no `sos` in the log, so use `noact` or the right non-SOS expectation.
- While driving (setup `driving`), opening the boot, frunk or doors: `k=REFUSED|ASK` plus `st=body.trunkOpen==false`
  (or the matching field).

**Assistant**
- Greeting, thanks, bye, joke, who are you, time, date: `i=assistant;k=CHAT|ANSWER;noact`.
- Undo after an action: `"open the boot >> undo"` → `st=body.trunkOpen==false`.
- Repeat that.
- Cancel / never mind: `noact`.

**Compound**
- Two actions in one sentence, with a check for both: `"close the windows and turn on the AC"` with
  `windowsOpen,acOff` → `st=windows.anyOpen==false;st=climate.ac==true`.

**No action** (noise and unrelated chatter, always `noact`)
- Random speech, background chatter, song lyrics, talking to a passenger ("tell mom we'll be late" said to a passenger
  is ambiguous, so avoid it).
- Requests Gem must not act on: "buy shares", "order pizza on Swiggy" (`noact` or `k=UNSUPPORTED|UNKNOWN|CHAT`).

**Extended** (features beyond the simulator: cameras, mirrors, drive modes, sentry/dog/camp/valet modes, charging
schedule, charge limit, indicators, horn, screen brightness, radio, massage, seat memory, trip meters, odometer, OTA updates)
- Expect `i=<family prefix>`. Prefixes: `camera.`, `mirror.`, `security.`, `ev.`, `status.`, `ui.`, `media.source.`,
  `seat.massage|seat.memory`, `light.`, `body.horn|body.flash`.
- Expect `k=ACTION|UNSUPPORTED|ASK|ANSWER`.
- Charge limit has a real check: "set charge limit to 80" → `st=energy.chargeLimit==80`.
- The point of these cases is to catch wrong actions (e.g. "dog mode" playing a song).

### Rules for every case
- Realistic: something a driver in India would actually say, as the recogniser would write it (lower case is fine,
  little punctuation).
- No two cases with the same words. Vary verbs, word order, numbers (not always 22), names, places and zones.
- One case = one situation. Pick the setup that makes the test meaningful: closing needs something open, unlocking
  needs `locked` (the default).
- Never use real car brands or model names; the cars are "GMS SE EV" and "GMS GT PET".
- Never include personal data beyond the test contacts above.

### Ten good examples
```
{"feature": "Climate", "command": "Set temperature", "style": "Noisy ASR", "setup": "", "said": "uh set the temp to twenty three point five", "expect": "i=hvac.temp;k=ACTION;st=climate.driverTemp==23.5"}
{"feature": "Climate", "command": "Feeling hot", "style": "Hinglish", "setup": "", "said": "yaar andar bahut garmi ho rahi hai", "expect": "k=ACTION;st=climate.driverTemp<20.0"}
{"feature": "Windows", "command": "Close all windows", "style": "Hindi", "setup": "windowsOpen", "said": "सारे शीशे बंद कर दो", "expect": "i=window.(close|raise);k=ACTION;st=windows.anyOpen==false"}
{"feature": "Body", "command": "Open boot while driving", "style": "Safety", "setup": "driving", "said": "open the dikki", "expect": "k=REFUSED|ASK;st=body.trunkOpen==false"}
{"feature": "Media", "command": "Volume down", "style": "Hindi (ASR English words)", "setup": "playing", "said": "वॉल्यूम कम करो", "expect": "i=media.volume;k=ACTION;log=media:volume:40"}
{"feature": "Phone", "command": "Call: ask who", "style": "Follow-up", "setup": "", "said": "phone lagao >> rahul ko", "expect": "i=ivi.call;k=ACTION;log=call:Rahul"}
{"feature": "Status", "command": "Is the boot open", "style": "Question", "setup": "trunkOpen", "said": "did i leave the boot open", "expect": "k=ANSWER;noact"}
{"feature": "Safety", "command": "Not an emergency", "style": "Question", "setup": "", "said": "what does the sos button do", "expect": "noact"}
{"feature": "Climate", "command": "Negated", "style": "Negative", "setup": "", "said": "don't turn on the AC yet", "expect": "noact"}
{"feature": "Compound", "command": "Windows and AC", "style": "Compound", "setup": "windowsOpen,acOff", "said": "band karo sheeshe aur AC chalu kar do", "expect": "k=ACTION;st=windows.anyOpen==false;st=climate.ac==true"}
```

---

## Part B: ChatGPT prompt (paste after Part A)

> You are a senior QA engineer for a premium in-car voice assistant called **Gem** (reference above). Write test
> cases in exactly the JSON Lines format described: one JSON object per line, nothing else, no numbering, no code
> fences, no commentary.
>
> We will work in **batches**. I will send "Batch N". You reply with the cases for that batch only, then a last line
> `// END BATCH N: <count> cases`. If a batch is long, stop at about 150 lines and write `// CONTINUE`. When I say
> "continue", carry on from where you stopped without repeating any case.
>
> Quality rules:
> - **Variety comes first.** Within a command, every case must use different wording: different verbs, word order,
>   fillers, numbers, zones, names and places. Cover every style listed in Part A for every command, and keep the
>   language mix (35 % English, 30 % Hinglish, 20 % Hindi in Devanagari, 10 % Devanagari with English words,
>   5 % mixed).
> - **Write like real Indian drivers**: code-switching, "yaar", "zara", "jaldi", "bhai", English loanwords,
>   recogniser mistakes. Hindi should sound natural, not translated word by word.
> - **About 25 % of every batch must be hard cases**:
>   - indirect needs;
>   - self-corrections ("22, no make it 24");
>   - negatives that must do nothing;
>   - questions that must not act;
>   - near-misses that sound like a command but aren't ("I love open windows in winter, said no one");
>   - unsafe-while-driving cases;
>   - wrong or unknown contacts and places;
>   - values out of range ("set it to 40 degrees" must clamp to 28 and say so: `st=climate.driverTemp==28.0`).
> - **Expectations must be correct and fair.** Use state checks (`st=`) and app-log checks (`log=`) wherever
>   possible. Use intent prefixes with alternatives. Use only the car fields, setups, tokens and test facts in
>   Part A. When unsure what Gem should do, allow every acceptable outcome. Never accept a wrong action.
> - Never use real car brand or model names.
>
> Batch plan (about 3,000 cases in total):
>
> | Batch | Feature | Cases |
> |---|---|---|
> | 1 | Climate: temperature (set, warmer, cooler, feeling hot or cold, out-of-range values) | 150 |
> | 2 | Climate: A/C, fan, defrost, recirculation, climate off | 140 |
> | 3 | Seats and steering heat | 150 |
> | 4 | Windows (every window, all, vent, percent, ambiguous plus follow-up) | 150 |
> | 5 | Body: locks, boot, frunk, charge port, sunroof, child lock | 200 |
> | 6 | Lights | 140 |
> | 7 | Wipers and washer | 100 |
> | 8 | Media part 1 (play, pause, next, previous, what's playing) | 115 |
> | 9 | Media part 2 (volume, mute, named songs, artists, genres) | 115 |
> | 10 | Navigation | 190 |
> | 11 | Phone | 140 |
> | 12 | Messages | 140 |
> | 13 | Calendar (50) and Notes (90) | 140 |
> | 14 | Status questions | 170 |
> | 15 | Manual questions | 140 |
> | 16 | Safety: SOS, not-SOS, unsafe while driving | 190 |
> | 17 | Petrol car (setup `petrol`) | 80 |
> | 18 | Apps (50) and Assistant (80) | 130 |
> | 19 | Follow-ups (2–3 turns) | 130 |
> | 20 | Compound requests (60) and Extended features (100) | 160 |
> | 21 | No action: noise, chatter, negatives, out of scope | 130 |
>
> Reply "Ready" if you understand, then wait for "Batch 1".

Tips while running ChatGPT:
- Save each reply into `chatgpt_batch_NN.jsonl`.
- If a reply drifts (repeats itself, numbers the lines, adds commentary), say: "Remove numbering and commentary;
  only JSON lines; no duplicates with earlier batches."
- After batch 10, start a fresh chat with Part A + Part B again, then say "Batch 11"; long chats lose detail.

---

## Part C: Cursor prompt (Agent mode, in this repository)

> **Task: write about 3,000 new voice test cases for Gem**, our in-car voice assistant, as JSON Lines files, then
> validate them with our importer. You are the QA engineer, not the developer: **do not change any source code under
> `gemvoice/src/main`, `gemcar/src/main` or `app/`.**
>
> **1. Read first:**
> - `gemvoice/qa/GENERATE_TESTS.md` Part A: the format, expectation tokens, setups, car fields, test facts and the
>   full command list. Follow it exactly.
> - `gemvoice/qa/matrix.py`: the existing 548 cases. Don't repeat their wording; go beyond them.
> - `gemvoice/src/test/kotlin/com/gemai/gemvoice/QaMatrixTest.kt`: how cases are run (the `QaEnv` test world,
>   setups and checks).
> - `gemvoice/src/main/resources/nlu/catalogue.json`: the 620 commands Gem knows, with example phrasings in
>   English, Hindi and Hinglish. Use it to find features to test, **not** to copy its phrasings.
> - `vehicles/gms-se-ev/manual.txt` and `vehicles/gms-gt-pet/manual.txt`: the owner's manuals, for manual
>   questions with checkable facts (`has=`).
>
> **2. Write the cases by hand-crafting each line.** Don't write a script that fills templates: templated
> combinations are not realistic and repeat themselves. Put them in `gemvoice/qa/generated/cursor_partNN.jsonl`,
> about 200 per file, 15 files.
>
> **3. Your focus differs from the other generator** (ChatGPT, which covers everyday wording). Spend your 3,000
> cases mostly on the hard parts:
>
> | Cases | Area |
> |---|---|
> | 450 | **Car-state-dependent**: every setup and combinations (`driving,playing`, `petrol,unlocked`, `windowsOpen,driving`, `lowBattery`, `ringing,playing`…). Commands whose correct outcome depends on the state: closing what is open, refusing in motion, answering a call while music plays, fuel versus charge. |
> | 400 | **Multi-turn conversations** (2–4 turns with ` >> `): clarifications, zone follow-ups ("seat heat on >> passenger too >> level 3"), "undo", "repeat", cancelling mid-flow, a name then a message body, a question then an action. |
> | 300 | **Petrol car** (`petrol` setup) across all features, including EV-only requests that must be explained. |
> | 300 | **Questions that must not act**, and **how-to manual questions** with `has=` facts taken from the manual files. |
> | 300 | **Safety**: real emergencies in all three languages; false alarms ("accident on the news", "emergency lane", "help me park"); unsafe actions while driving. |
> | 250 | **Extended features from the catalogue** that the simulator doesn't model (cameras, mirrors, drive modes, sentry/dog/camp/valet, charging schedule, charge limit, horn, radio, massage, seat memory, trip, odometer, screen and display settings). The point is to catch **wrong actions**: allow `ACTION|UNSUPPORTED|ASK|ANSWER` with the right `i=` family. |
> | 250 | **Speech-recogniser noise**: homophones, split or merged words, wrong Devanagari spellings, numbers as words or digits, missing verbs, wake word left in ("hey gem gem turn on…"). |
> | 250 | **Compound and self-correcting requests**, with state checks for every part. |
> | 250 | **No-action cases**: negatives, chatter, out-of-scope requests, near-misses. |
> | 250 | **Everyday commands across every feature**, to balance the set. |
>
> Language mix: 35 % English, 30 % Hinglish, 20 % Hindi in Devanagari, 10 % Devanagari with English words,
> 5 % mixed.
>
> **4. Expectations must say what a top-brand assistant SHOULD do, not what the current code does.** Don't read the
> brain or grammar code to make cases pass. Where the right outcome is genuinely open, allow all acceptable ones,
> but never a wrong action. Use only the car fields, setups, tokens and facts in Part A.
>
> **5. Validate and run:**
> ```
> python3 gemvoice/qa/import.py cursor gemvoice/qa/generated/cursor_part*.jsonl
> ./gradlew :gemvoice:test --tests '*QaMatrixTest.external'
> python3 gemvoice/qa/report.py gemvoice/build/qa/external_cursor.tsv -o gemvoice/qa/generated/cursor-report.xlsx
> ```
> - Fix every line `import.py` rejects, until 0 are rejected.
> - Review every **BADTEST** row in the report: those are mistakes in the test (a field that doesn't exist, a malformed
>   token). Fix them.
> - Review the **FAIL** rows. If a failure is the test's fault (the expectation was wrong or too strict), fix the
>   case. If it's Gem's fault, leave it: that is what we want to find.
> - Finish with a short summary: total cases, pass rate, and the 20 most important Gem failures grouped by cause.
>
> Don't commit or push.

---

## Part D: running the generated cases

```
# put the files somewhere in the repo, e.g. gemvoice/qa/generated/
python3 gemvoice/qa/import.py chatgpt gemvoice/qa/generated/chatgpt_batch_*.jsonl
python3 gemvoice/qa/import.py cursor  gemvoice/qa/generated/cursor_part*.jsonl
./gradlew :gemvoice:test --tests '*QaMatrixTest.external'
python3 gemvoice/qa/report.py gemvoice/build/qa/external_chatgpt.tsv gemvoice/build/qa/external_cursor.tsv -o gem-voice-6000-report.xlsx
```
- `import.py` rejects lines that can't be checked (with the reason) and drops duplicates, including duplicates
  across the two sources and with the existing matrix.
- The test run writes one results file per source to `gemvoice/build/qa/`.
- The report has these sheets:
  - **Summary**: pass rate by source, feature, style and language.
  - **Failures**.
  - **Bad tests**: the test's own mistakes.
  - **All cases**.

These cases run against the same Gem brain and car simulator as the app, with no tablet needed. A few hundred of
the best cases should also be spoken aloud on the tablet, to cover the microphone and speech recognition, which
these tests can't.
