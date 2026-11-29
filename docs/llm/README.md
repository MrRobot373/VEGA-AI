# On-device AI model (Qwen3 0.6B) — what it does in VEGA and how it measured

**Model:** Qwen3-0.6B, LiteRT-LM format (`litert-community/Qwen3-0.6B` on Hugging Face, Apache-2.0).
**Runtime:** Google LiteRT-LM 0.16.1, the same engine on Android (`litertlm-android`) and on a desktop JVM (`litertlm-jvm`).
**Tool:** `tools/llm-eval` runs VEGA's own command engine and prompt code with the real model file:

```
./gradlew -p tools/llm-eval run --args="/path/Qwen3-0.6B.litertlm"
```

All timings below are on a 4-core desktop CPU, not a head unit.

## What we found

1. **LiteRT-LM 0.16's Conversation API does not work with this model file.**
   - Every reply was the same canned apology, whatever was asked (even "What is the capital of France?").
   - Driving a raw `Session` with Qwen's chat template written out (`QwenChat.format`) fixes it: "The capital of France is **Paris**."
2. **Its Hindi is unusable.**
   - **Devanagari:** "भारत की राजधानी क्या है?" → "भारत की राजधानी राजस्त्री है।" (nonsense). "ek joke sunao" looped on one word for 300 s before a limit was added.
   - **Hinglish:** asked to reply in Roman letters, it repeated the example sentence from the instruction for every input.
   - **English, for Hindi input:** it mostly echoed the Hindi back.
3. **Its English chat is acceptable for small talk and simple facts, with mistakes.**
   - Correct: "capital of France → Paris"; "who won the cricket match yesterday → I am not sure…" (honest).
   - Wrong: "Delhi is … the world's largest city".
4. **Picking a car command from a lettered list is unreliable.**
   - Good picks: "mera mood kharab hai → turn on ambient lighting", "windscreen is foggy → wipe once".
   - Bad picks: "baahar bahut dhool hai → show outside temperature"; for plain questions it picked "who are you" / "today's date".
   - Asking for "letter or answer" in one prompt was worse still: it picked unrelated commands for questions.
5. **int4 vs int8.**
   - The int4 file (343 MB) answered worse: it was "not sure" of France's capital and called a foggy windscreen "a good sign".
   - The int8 file (614 MB) is the one to use.
6. **Speed on the desktop CPU.** About 1–3 s per English answer with the int8 file; the model loads in about 1 s. Head-unit timing is still to be measured.

## How VEGA uses it (because of the above)

| The command engine… | What happens |
|---|---|
| is confident | The command runs. The model is not involved. |
| has a weak or tied guess | VEGA asks "Did you mean …?". The model is not involved; its command picks were no better than the engine's own guess. |
| found nothing, and you spoke **English** | The model replies in one or two sentences (chat, simple questions). It cannot change anything in the car. Output is capped at about 360 characters / 6 s, and repetition loops are stopped. |
| found nothing, and you spoke **Hindi/Hinglish** | A fixed, honest Hindi reply listing what VEGA can do. The model is not used. |
| found nothing, and no model is installed | The same honest "I didn't catch that" reply as before. |

The "pick a command" prompt (`LlmRouter.choosePrompt`) stays in the code and in the eval tool for future models, but is switched off in the app.

## If Hindi chat matters

A 0.6B model will not do it. Candidates to evaluate with the same tool:
- a larger multilingual model (Gemma 3 1B class)
- an Indic-focused model (Sarvam-class)

Both are above the 0.8B limit in the brief, so this is the owner's call.
