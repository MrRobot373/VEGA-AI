# Vega Engine

The offline voice brain for the car: it hears the driver, understands Hindi, English and Hinglish,
and turns what they say into a command the app can run. It is one module that both apps use:

- **Gem** (AUTO_AI_Android): the assistant for our custom car.
- **VEGA** (this repo): the cockpit demo for clients.

Built for the head unit we are keeping: **GT6, Snapdragon 665, 4 GB RAM, Android 13, CPU only.**

## How it works

```
Mic ─► voice-core (C++, always on, 1 little core)
         echo + noise cleanup ─► Silero VAD ─► "Hey Gem" wake word ─► Shruti STT (streaming)
    ─► text cleanup (same rules as nlu/textnorm.py)
    ─► understanding
         1. fixed rules: numbers, on/off, "mat karo"           (already in the apps)
         2. Vega NLU model: which of ~600 commands             (nlu/, this folder)
         3. not sure ─► "Did you mean…?"
         4. not a command ─► car manual offline / chat server online
    ─► safety check ─► action (Kotlin, in each app) ─► voice reply
```

No LLM runs in the car: on this chip a small LLM is too slow, needs too much RAM and is poor at
Hindi (see `docs/llm/README.md`). A large LLM is used only on a PC, to write training data.

| Part | Choice | Size / RAM | Status |
|---|---|---|---|
| Mic, cleanup, VAD, wake word | `voice-core/` C++ (Oboe, WebRTC APM if needed, Silero VAD, Gem's wake word) | ~10 MB | to build (step 4) |
| Speech-to-text | Shruti Hindi on the Cactus engine, streaming | 29.5 MB file, ~65 MB RAM | to test on GT6 (step 1) |
| Command understanding | `nlu/` Vega NLU model, int8 ONNX | a few MB | **first version trained** |
| Voice replies | sherpa-onnx voice or Android Hindi voice | 60–100 MB | to choose (step 1) |

## Folders

```
vega-engine/
  scope/
    scope.yaml              THE list: every action Gem has or wants, its details and ways of saying it
    scope.py                checks scope.yaml against the catalogue, writes SCOPE.md and the batch plan
    SCOPE.md                readable summary (generated; do not edit by hand)
  nlu/                      command-understanding model (Python, runs on a PC)
    textnorm.py             text cleanup; the device must do exactly the same
    build_dataset.py        catalogue + extensions + extra data → train / val / test
    train.py                trains, exports int8 ONNX, tests it, writes out/model/report.md
    predict.py              type a sentence, see the top 3 commands and time taken
    generate.py             asks a big LLM for sentences, batch by batch from the scope plan (training data)
    data/
      none_phrases.txt      sentences that are not commands
      fill_values.json      sample names, places and songs for {placeholders}
      extra/                training-only data: paraphrases, real STT text from recordings
  out/                      built datasets and models (not in git)
  voice-core/               C++ audio engine (step 4)
  android/                  Kotlin library the apps include (step 5)
```

## Step by step

Each step says who does it. "You" means you or your team on the real GT6 or the training laptop;
"Claude" means me, in this repo.

### Step 1. Measure the GT6 (you, 1–2 days)

Everything else depends on these numbers. Run with the head unit on, Maps navigating and music playing:

```bash
adb shell cat /proc/cpuinfo
adb shell getprop ro.build.version.release
adb shell dumpsys meminfo | head -40
adb shell cat /proc/meminfo | head -5
```

Then check, and write the answers into `docs/gt6-measurements.md`:

1. Chip and free RAM, with Maps and music running.
2. Shruti on the **Cactus engine** on the GT6: time per command, RAM, and whether streaming mode works.
   Shruti's repo has the engine instructions: <https://github.com/udgamlabs/shruti> ("The engine route").
3. Echo cancelling: record the mic while the car speakers play music, once with the normal mic and once in
   "voice communication" mode. Is the music gone in the second one?
4. Offline Hindi voices: Settings → Text-to-speech on the GT6. Which engines and Hindi voices are there?
5. Heat: 30 minutes of Maps + music + the wake word running. Does the unit slow down?

### Step 2. Command-understanding model, first version (Claude, done)

```bash
cd vega-engine/nlu
pip install -r requirements.txt
python build_dataset.py
python train.py
python predict.py "ac thoda thanda karo" "mujhe thand lag rahi hai"
```

Results are in `out/model/report.md`. The test sentences are catalogue phrases the model never saw.

### Step 3. Make the model really good (Claude + you, 1–2 weeks)

The first version learned from only 6 phrases per command. It gets much better with more real data:

1. **Agree the scope.** Read `scope/SCOPE.md`; change `scope/scope.yaml` (status, details, hints) and run
   `python scope/scope.py`. Every action is labelled now / next / demo / later.
2. **Generate sentences for the whole scope.** About 15,000 sentences in 729 batches of up to 30 (one action, one
   language per batch), covering every powertrain: EV now, CNG, hybrid, diesel and engine next.
   With ChatGPT or Cursor (no API needed):
   `cd nlu && python generate.py --export ../out/llm --pack 4` writes 240 prompt files and `out/llm/HOW_TO.md`.
   Paste each prompt into ChatGPT, or let Cursor's agent work through them, and save each answer as
   `out/llm/answers/NNNN.json`. Then run `python generate.py --import ../out/llm/answers`. It checks every
   sentence and its details, keeps the good ones and tells you why the others were dropped. Batches with less
   than half kept come back in the next `--export`. Try 5 files first and read the result before doing them all.
   With an API (OpenAI, NVIDIA, the Vega server): `--model` and `LLM_BASE_URL`, see the top of `generate.py`.
   **Read 100 random lines** and delete wrong ones before training.
3. **Real speech.** Record 300–500 commands from 5+ people in the car (quiet, AC on, music on). This is the
   same recording the Shruti report asks for, so it is done once. Run the clips through Shruti and put its
   text, mistakes included, into `nlu/data/extra/stt.jsonl`, one line per clip:
   `{"text": "paas thodi kam karo", "intent": "media.volume_down", "lang": "hinglish"}`.
   The model then learns that "paas thodi kam karo" means volume down.
4. **Real misses from test drives** go into the same files and `none_phrases.txt`.
5. Retrain. Target before moving on: 95% or more on the test set, and the same in every language.

### Step 4. voice-core, the C++ audio engine (Claude writes, you test on the GT6, 2–3 weeks)

One native library (`libvegavoice.so`, arm64-v8a, NDK + CMake) that owns the mic all the time:

- Oboe capture at 16 kHz mono; one ring buffer feeds everything (no mic hand-offs).
- Echo/noise cleanup: the head unit's own if step 1 shows it works, otherwise WebRTC APM.
- Silero VAD; the wake word runs only while someone is speaking (saves CPU and heat).
- Shruti STT on 2 big cores, streaming, with contact names as keywords.
- Gives the app only events: wake, partial text, final text, sound level, errors.
- Models load once when the service starts and stay loaded.

### Step 5. Plug into the apps (Claude for VEGA, your team for Gem, 1 week)

A small Kotlin library (`android/`) with two classes:
- `VegaSpeech`: implements Gem's existing `SpeechToText` interface on top of voice-core.
- `VegaNlu`: runs the ONNX model (through the ONNX Runtime that sherpa-onnx already ships) and returns
  the command, its confidence and the top 3.

The apps keep their own rules, dialogue, safety checks and actions. The engine only hears and understands.

### Step 6. Decide on fine-tuning Shruti (you + Claude)

Only if, after steps 3–5, real commands in the car are still below target. Then follow
`docs/Shruti_Test_and_Training_Report.md` in AUTO_AI_Android; the recordings from step 3 are reused.

### Step 7. Acceptance test in the car (you)

From the Shruti report: 98 of 100 commands right in a quiet car, 95 of 100 with AC, music or road noise,
numbers 99 of 100, no on/off reversed ever, end of speech to action under 1 second, and no slowdown of
Maps or music.

## Normalisation contract

The device must clean text exactly like `nlu/textnorm.py` before the model sees it:

1. Unicode NFC, then lower case.
2. Every punctuation or symbol character (Unicode categories P* and S*, including "।") becomes a space.
   Devanagari vowel signs are kept.
3. Spaces collapsed; a leading wake phrase ("hey gem", "hello vega"…) removed.
4. Tokenise with `vega_nlu.model` (SentencePiece), put token 2 (start) first, cut at 32 tokens.
5. Inputs `input_ids` and `attention_mask` (int64, shape [1, T]); output `logits` [1, labels];
   `labels.json` gives the command name for each position.

## Installer equipment menu (capabilities)

The model is trained on every feature. Each car then says what it actually has, and the engine checks that before any command runs.

- **Where the list lives:** `scope/scope.yaml`, section `capabilities:`. It has 73 on/off switches in 9 groups, plus 4 ranges (temperature, fan, seat heat levels, seat vent levels). `python scope/scope.py` writes it to `core/src/main/resources/vega/capabilities.json`.
- **The check:** `core` (`:vega-engine-core`, plain Kotlin, no Android) contains `CapabilityGate`. For each command it does one of four things:
  - refuses it ("This car doesn't have a sunroof." / "Is gaadi mein sunroof nahi hai." / "इस गाड़ी में सनरूफ़ नहीं है।");
  - fills a missing choice when the car leaves only one (for example "seat heating on" with only the driver seat heated);
  - clamps numbers to the car's range;
  - acts on what the car has and says what it skipped (for example rear windows without power).
  
  `decide()` also drops unsupported guesses when the model is unsure, so the next-best supported command wins.
- **The PIN:** `InstallerPin` stores PBKDF2-SHA256 hashes with a salt. `PinAttempts` locks out after 5 wrong tries (30 s, doubling, at most 15 min).
- **In VEGA:** Settings → Master Studio → PIN → Equipment. Switches are grouped; the powertrain sets its own switches. `vehicle/CarSetup.kt` links the older equipment chips to the matching switches. A switch the installer never touched stays on in VEGA, so the demo profiles behave as before.
- **In Gem:**
  1. Include `vega-engine/core` as a module, the same way as `settings.gradle.kts` here.
  2. Keep a `CarCapabilities` per car. It is serialisable and stores only the switches that were changed.
  3. Show the same grouped list behind `InstallerPin`.
  4. Call `CapabilityGate(catalogue, caps).check(action, slots)` (or `checkCatalogue(intentKey)`) before `CarActions`.
  
  Gem starts from the YAML defaults, which describe a basic car.

## Recording real speech (step 3)

`recorder/vega-recorder.html` is one file that runs in Chrome on a laptop, offline, with no server. It has
1,751 lines from the generated sentences in 5 parts of about 350 (one part per person, 60 to 90 minutes). Every
part covers every feature with the same mix:

- **Say exactly this** (about 225 per part: Hinglish, Hindi and English in roughly equal thirds): the exact
  text is known, so Shruti's mistakes can be counted word by word.
- **Say it in your own words** (about 125 per part): an English line gives the meaning; the speaker asks the
  car their own way, in Hindi, Hinglish or English. This is the most realistic speech.

The page suggests a 2-minute break every 100 lines.

How to use it:
1. Copy the file to a laptop and open it in Chrome. Allow the microphone. If Chrome refuses the microphone
   for a local file, run `python3 -m http.server 8000` in the same folder and open http://localhost:8000/vega-recorder.html.
2. Each person types their name and picks a part (about 350 lines, 60 to 90 minutes). Set "Right now in the
   car" (quiet, AC on, music on, window open, driving) whenever it changes.
3. Space starts and stops a recording, Enter goes to the next line, P plays it back, S skips a line someone
   can't say. Everything is saved in the browser, so it is safe to close the page and come back.
4. At the end press **Download all (zip)**: `audio/<name>_<line>.wav` (16 kHz mono) and `recordings.csv`
   (who, which line, its meaning, the condition).

Best: record in the real car, with the head unit's own microphone if the laptop can use it, or a laptop
placed where the head unit's microphone is. To change the lines, edit `recorder/make_prompts.py` and run it.
