# Gem Voice Test

People read sentences aloud on the head unit. Two setups of offline recognisers write down what they hear, and for each it is
checked what Gem would do with it: the same as with the sentence typed in, ask back, do something else, or nothing.

- **Gem now**: the listening code the apps ship (`OfflineEar`), unchanged.
- **TinyASR**: [TinyASR](https://github.com/dkaraush/tinyasr) (Apache-2.0) for Hindi and for English, with Shruti for both in one sentence.

Three readers, 560 sentences each: 140 at 30 cm and at 60 cm, in quiet and in noise. 160 are the same for all three, each time
in another situation. Eight of every 140 begin with "Hey Gem". "Save files" writes a table for Excel and the recordings (FLAC)
to Download/GemVoiceTest.

Build: `app/fetch_ear.sh`, then `ANDROID_NDK=... voicetest/fetch_tiny.sh`, then `gradle :voicetest:assembleDebug`.
The sentences come from the typed tests: run the `gemvoice` tests, then `pick_sentences.py gemvoice/build/qa src/main/assets/sentences.json`.
`CheckerTest` makes sure that every one of them is right when it is heard perfectly.
