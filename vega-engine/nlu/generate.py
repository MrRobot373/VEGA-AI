"""Generate training sentences for every action in scope/scope.yaml, batch by batch, with a large LLM.

Runs on a PC or server, never in the car. Each batch asks for up to 30 sentences of one action in one
language, covering the listed ways of saying it, and returns them with their slot values. Every sentence is
checked (script, slot names, allowed values, numbers in range, free-text slots present in the sentence)
before it is kept. Output: data/extra/generated.jsonl (training only; build_dataset.py never tests on it).

The scope's example phrases and hints go to whichever LLM you use: use one your organisation is happy with.

  python ../scope/scope.py                  # make the plan first
  python generate.py --dry-run              # show batch counts and one full prompt

Without an API (ChatGPT in the browser, or Cursor's agent): prompts go out as files, answers come back as files.
  python generate.py --export ../out/llm --pack 4     # writes prompts/0001.txt ... and HOW_TO.md
  ... paste each prompt into ChatGPT, save its answer as answers/0001.json (Cursor's agent can do this itself)
  python generate.py --import ../out/llm/answers      # checks every sentence, keeps the good ones; safe to rerun
  python generate.py --export ../out/llm --pack 4     # again: only what is still missing

With an OpenAI-compatible API (OpenAI, NVIDIA, the Vega server, a local Ollama):
  export LLM_BASE_URL=https://api.openai.com/v1 LLM_API_KEY=...
  python generate.py --model <model name> --only hvac. --limit 6    # small trial; read the output
  python generate.py --model <model name> --workers 4               # everything; safe to stop and rerun
"""
import argparse
import json
import os
import re
import threading
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import sys

from textnorm import normalize

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scope"))
import scope as scope_tool  # noqa: E402

HERE = Path(__file__).resolve().parent
ENGINE = HERE.parent
DEVANAGARI = re.compile(r"[ऀ-ॿ]")
LANG_NAME = {
    "en": "Indian English, in English letters",
    "hinglish": "Hinglish: Hindi and English mixed the way Indians speak, written ONLY in Roman/English letters",
    "hi": "Hindi in Devanagari script; English car words are written in Devanagari too, as people say them (एसी, विंडो, सीट)",
}
FREE_TEXT = {"query", "contact", "dest", "body", "place", "number"}
# Details that change the car. A question ("AC on hai kya") asks about them, so they stay empty: Gem answers
# with the current state instead of changing it.
SETTERS = {"state", "value", "level", "amount", "direction", "mode", "color"}

PROMPT = """You are writing training data for Gem, the voice assistant inside a car in India. The driver speaks; \
speech-to-text turns it into text; a small model must learn what the driver wants.

ACTION: {action}  (feature: {feature}; Gem runs: {gem})
DETAILS TO FILL (slots):
{slots}

Write exactly {n} different sentences a driver might say for this action, in {lang}.
Cover these ways of saying it, spread fairly evenly:
{styles}
{hints}{seeds}
Rules:
- Every sentence must really mean this action. If a sentence names a detail, the slots must say the same.
- Use only the slot names and values listed. Leave a slot out if the sentence does not say it.
- Numbers must be inside the ranges. Mix digits and number words.
- For free-text slots copy the exact words from the sentence.
- India: the driver sits on the RIGHT, so "left window" or "left seat" means the passenger side.
- Real people: short, casual, sometimes ungrammatical, sometimes with "yaar", "zara", "please", "na".
- A question about the current state ("AC on hai kya", "is the window open") asks, it does not command:
  leave out the slots that would change something (state, value, level, amount, direction, mode, color).
- Do not repeat the example sentences. No two sentences the same.

Answer with JSON only, a list: [{{"text": "...", "style": "...", "slots": {{...}}}}, ...]"""

NEG_PROMPT = """You are writing training data for Gem, the voice assistant inside a car in India.

Write exactly {n} sentences in {lang} that MENTION things from this part of the car: {feature} \
(related actions: {about}) but are NOT a request for the car or Gem to do anything and NOT a question about this car.
Examples of the kind: talking to a passenger about the past, a story, an opinion, someone else's car, shopping, \
a joke, plans for later ("kal AC service karwana hai" is fine only if it is clearly not asking Gem to act).
Mix lengths. Write the way people really talk.

Answer with JSON only, a list: [{{"text": "...", "style": "hard_negative", "slots": {{}}}}, ...]"""


def describe_slots(slots):
    lines = []
    for k, v in slots.items():
        if isinstance(v, list):
            lines.append(f"- {k}: one of {', '.join(map(str, v))}")
        elif isinstance(v, dict):
            r = v.get("range")
            s = f"- {k}: number {r[0]} to {r[1]}" if r else f"- {k}"
            if v.get("unit"):
                s += f" ({v['unit']})"
            if v.get("words"):
                s += f"; or the words {', '.join(v['words'])}"
            if v.get("optional"):
                s += "; optional"
            lines.append(s)
        else:
            lines.append(f"- {k}: free text, copied from the sentence")
    return "\n".join(lines) or "- none"


def make_prompt(b, styles):
    lang = LANG_NAME[b["lang"]]
    if b["action"] == "none":
        return NEG_PROMPT.format(n=b["n"], lang=lang, feature=b["feature"], about=", ".join(b["about"]))
    st = "\n".join(f"- {s}: {styles.get(s, s)}" for s in b["styles"])
    hints = ("Ideas from real drivers (do not copy, vary them):\n" + "\n".join(f"- {h}" for h in b["hints"]) + "\n") \
        if b["hints"] else ""
    seeds = [s for s in b["seeds"] if s["lang"] == b["lang"]] or b["seeds"]
    seeds = ("Existing examples:\n" + "\n".join(f"- {s['text']}  {json.dumps(s['slots'], ensure_ascii=False)}"
                                                for s in seeds[:6]) + "\n") if seeds else ""
    return PROMPT.format(action=b["action"], feature=b["feature"], gem=b.get("gem") or "not built yet",
                         slots=describe_slots(b["slots"]), n=b["n"], lang=lang, styles=st, hints=hints, seeds=seeds)


def valid(row, b):
    """Return the cleaned row, or a reason it is rejected."""
    text = (row.get("text") or "").strip() if isinstance(row, dict) else ""
    if not text or len(text) > 160:
        return None, "empty or too long"
    has_dev = bool(DEVANAGARI.search(text))
    if b["lang"] == "hi" and not has_dev:
        return None, "hindi without Devanagari"
    if b["lang"] != "hi" and has_dev:
        return None, "Devanagari in en/hinglish"
    slots = row.get("slots") or {}
    if not isinstance(slots, dict):
        return None, "bad slots"
    clean = {}
    for k, v in slots.items():
        spec = b["slots"].get(k)
        if spec is None:
            return None, f"unknown slot {k}"
        if isinstance(spec, list):
            if str(v) not in map(str, spec):
                return None, f"{k}={v} not allowed"
        elif isinstance(spec, dict):
            if isinstance(v, str) and v in (spec.get("words") or []):
                pass
            else:
                try:
                    num = float(v)
                except (TypeError, ValueError):
                    return None, f"{k}={v} not a number"
                lo, hi = spec.get("range", [float("-inf"), float("inf")])
                if not lo <= num <= hi:
                    return None, f"{k}={v} out of range"
        elif k in FREE_TEXT or spec == "text":
            if not isinstance(v, str) or normalize(v) not in normalize(text):
                return None, f"{k} not in sentence"
        clean[k] = v
    if row.get("style") == "question" and "what" not in b["slots"]:
        clean = {k: v for k, v in clean.items() if k not in SETTERS}
    return {"text": text, "lang": b["lang"], "intent": b["action"], "slots": clean,
            "style": row.get("style", ""), "batch": b["batch"], "src": "llm"}, None


def accept(rows, b, seen, stats, reasons):
    """Check one batch's answer; return the rows to keep and update the counters."""
    kept = []
    for r in rows if isinstance(rows, list) else []:
        row, why = valid(r, b)
        if not row:
            stats["rejected"] += 1
            reasons[why] = reasons.get(why, 0) + 1
            continue
        n = normalize(row["text"])
        if n in seen:
            stats["duplicate"] += 1
            continue
        seen.add(n)
        kept.append(row)
    stats["kept"] += len(kept)
    return kept


PACK_HEAD = """Below are {k} separate tasks. Do each one fully and separately, following its own rules.

Answer with ONE JSON object and nothing else (no explanation, no code fence). Its keys are the task ids, \
exactly as written; each value is that task's list of sentences:
{{{example}}}

"""


def make_pack(batches, styles):
    parts = []
    for b in batches:
        body = make_prompt(b, styles).rsplit("\n\nAnswer with JSON only", 1)[0]
        parts.append(f"===== TASK {b['batch']} =====\n{body}")
    example = ", ".join(f'"{b["batch"]}": [{{"text": "...", "style": "...", "slots": {{}}}}, ...]' for b in batches[:2])
    if len(batches) > 2:
        example += ", ..."
    return PACK_HEAD.format(k=len(batches), example=example) + "\n\n".join(parts) + "\n"


HOW_TO = """# Vega training sentences: what to do

This folder is all you need; no code or setup. {n_prompts} prompt files in `prompts/`, about {n_sent} sentences.
Each prompt asks for about 120 sentences a driver might say to the car, in English, Hinglish or Hindi.
Every answer is saved as a file in `answers/` with the SAME number as its prompt:
`prompts/0001.txt` -> `answers/0001.json`.

The answer must be the JSON object the prompt asks for, nothing else. Every sentence must be written by the AI
itself, one by one. Never let it write a program or template that produces sentences: those come out repetitive
and are useless for training.

## Option A: Cursor (easiest)
1. Unzip, then in Cursor: File > Open Folder > this folder.
2. Open the agent chat and paste:

   > Read HOW_TO.md. Then for each file in prompts/ that has no answer yet in answers/, follow the prompt
   > exactly and save only the JSON object it asks for as answers/<same number>.json. Write every sentence
   > yourself; do not write or run any script, code or template to make sentences. Do 5 files, then stop.

3. Send the 5 answers for checking first. If they are good, ask for the rest in rounds:
   "continue with the next 20 files, same rules".

## Option B: ChatGPT in the browser
1. New chat. Open `prompts/0001.txt`, copy all of it, paste it, send.
2. Copy the answer (the JSON object) into a new text file `answers/0001.json`.
3. Next prompt. Start a new chat every 10 to 20 prompts so it doesn't start repeating itself.
4. If the answer stops in the middle, type "continue" and paste both parts into the same file.
Do not upload the zip to ChatGPT and ask for a zip back: it then writes a program to make the sentences.

## Sending back
Zip the `answers` folder and send it back (or put the files in vega-engine/out/llm/answers/ in the repository).
They are checked automatically: bad sentences are dropped, and any prompt with too many bad sentences is sent
again in the next round.
"""


def chat(base, key, model, prompt, temperature):
    body = {"model": model, "temperature": temperature, "max_tokens": 4000,
            "messages": [{"role": "user", "content": prompt}]}
    req = urllib.request.Request(base.rstrip("/") + "/chat/completions", data=json.dumps(body).encode(),
                                 headers={"Content-Type": "application/json",
                                          **({"Authorization": f"Bearer {key}"} if key else {})})
    with urllib.request.urlopen(req, timeout=180) as r:
        return json.loads(r.read())["choices"][0]["message"]["content"]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model")
    ap.add_argument("--plan", default=str(ENGINE / "out/scope/plan.jsonl"))
    ap.add_argument("--out", default=str(HERE / "data/extra/generated.jsonl"))
    ap.add_argument("--only", default="", help="only batches whose action starts with this")
    ap.add_argument("--limit", type=int, default=0, help="stop after this many batches")
    ap.add_argument("--workers", type=int, default=2)
    ap.add_argument("--temperature", type=float, default=0.9)
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--export", metavar="DIR", help="write prompt files for ChatGPT / Cursor instead of calling an API")
    ap.add_argument("--pack", type=int, default=4, help="batches per prompt file with --export (4 = about 120 sentences)")
    ap.add_argument("--import", dest="import_", metavar="PATH", help="check and keep answers: a .json file or a folder")
    args = ap.parse_args()

    styles = scope_tool.load_scope()["styles"]
    plan = [json.loads(l) for l in Path(args.plan).read_text(encoding="utf-8").splitlines() if l.strip()]
    out = Path(args.out)
    seen, have = set(), {}
    if out.exists():
        for l in out.read_text(encoding="utf-8").splitlines():
            if l.strip():
                r = json.loads(l)
                have[r["batch"]] = have.get(r["batch"], 0) + 1
                seen.add(normalize(r["text"]))
    # A batch is finished once at least half its sentences passed the checks; weaker answers are asked again.
    done = {b["batch"] for b in plan if have.get(b["batch"], 0) * 2 >= b["n"]}
    todo = [b for b in plan if b["batch"] not in done and b["action"].startswith(args.only)]
    if args.limit:
        todo = todo[: args.limit]
    print(f"{len(plan)} batches in plan, {len(done)} done, {len(todo)} to run, "
          f"{sum(b['n'] for b in todo)} sentences asked for")
    if args.export:
        export(Path(args.export), todo, styles, args.pack)
        return
    if args.import_:
        import_answers(Path(args.import_), {b["batch"]: b for b in plan}, have, seen, out)
        return
    if args.dry_run:
        if todo:
            print("\n--- first prompt ---\n" + make_prompt(todo[0], styles))
        return
    if not args.model:
        ap.error("--model is required (or use --dry-run)")
    base = os.environ.get("LLM_BASE_URL", "http://localhost:11434/v1")
    key = os.environ.get("LLM_API_KEY", "")
    out.parent.mkdir(parents=True, exist_ok=True)
    lock = threading.Lock()
    stats = {"kept": 0, "rejected": 0, "duplicate": 0, "failed": 0}
    reasons = {}

    def run(b):
        for attempt in range(3):
            try:
                text = chat(base, key, args.model, make_prompt(b, styles), args.temperature)
                rows = json.loads(re.search(r"\[.*\]", text, re.S).group())
                break
            except Exception as ex:  # network hiccup or bad JSON: retry, then leave it for the next run
                if attempt == 2:
                    with lock:
                        stats["failed"] += 1
                    print(f"failed {b['batch']}: {ex}")
                    return
                time.sleep(3 * (attempt + 1))
        with lock:
            kept = accept(rows, b, seen, stats, reasons)
            with open(out, "a", encoding="utf-8") as f:
                for row in kept:
                    f.write(json.dumps(row, ensure_ascii=False) + "\n")
            print(f"{b['batch']:40s} kept {len(kept):2d}/{b['n']}")

    with ThreadPoolExecutor(args.workers) as pool:
        list(pool.map(run, todo))
    print("done:", stats)
    if reasons:
        print("rejected because:", dict(sorted(reasons.items(), key=lambda x: -x[1])))


def export(folder, todo, styles, pack):
    prompts, answers = folder / "prompts", folder / "answers"
    prompts.mkdir(parents=True, exist_ok=True)
    answers.mkdir(parents=True, exist_ok=True)
    for old in prompts.glob("*.txt"):
        old.unlink()
    # Keep one action's batches together in a file, so the model sees its own earlier sentences and varies them.
    files, cur = [], []
    for b in todo:
        if cur and (len(cur) == pack or cur[0]["action"] != b["action"]):
            files.append(cur)
            cur = []
        cur.append(b)
    if cur:
        files.append(cur)
    taken = {int(p.stem) for p in answers.glob("*.json") if p.stem.isdigit()}
    num = max(taken, default=0)
    for group in files:
        num += 1
        (prompts / f"{num:04d}.txt").write_text(make_pack(group, styles), encoding="utf-8")
    (folder / "HOW_TO.md").write_text(HOW_TO.format(n_prompts=len(files), n_batches=len(todo),
                                                    n_sent=sum(b["n"] for b in todo)), encoding="utf-8")
    print(f"wrote {len(files)} prompt files to {prompts} (answers go to {answers}); see {folder / 'HOW_TO.md'}")


def parse_answer(text):
    """The JSON object from an answer, tolerating code fences and text around it."""
    text = re.sub(r"```(?:json)?", "", text)
    a, z = text.find("{"), text.rfind("}")
    if a < 0 or z < a:
        raise ValueError("no JSON object")
    return json.loads(text[a: z + 1])


def import_answers(path, by_batch, have, seen, out):
    files = sorted(path.glob("*.json")) if path.is_dir() else [path]
    stats = {"kept": 0, "rejected": 0, "duplicate": 0, "failed": 0}
    reasons, skipped, unknown = {}, 0, []
    out.parent.mkdir(parents=True, exist_ok=True)
    with open(out, "a", encoding="utf-8") as f:
        for p in files:
            try:
                answer = parse_answer(p.read_text(encoding="utf-8"))
            except Exception as ex:
                stats["failed"] += 1
                print(f"{p.name}: could not read the JSON ({ex}); fix the file or ask again")
                continue
            for batch_id, rows in answer.items():
                b = by_batch.get(batch_id)
                if b is None:
                    unknown.append(f"{p.name}:{batch_id}")
                    continue
                if have.get(batch_id, 0) * 2 >= b["n"]:
                    skipped += 1
                    continue
                kept = accept(rows, b, seen, stats, reasons)
                for row in kept:
                    f.write(json.dumps(row, ensure_ascii=False) + "\n")
                have[batch_id] = have.get(batch_id, 0) + len(kept)
                low = "  <- under half, will be asked again" if have[batch_id] * 2 < b["n"] else ""
                print(f"{p.name} {batch_id:40s} kept {len(kept):2d}/{b['n']}{low}")
    print("done:", stats, f"| batches already finished before: {skipped}")
    if unknown:
        print("task ids not in the plan (typo by the model, or an old plan):", ", ".join(unknown[:10]))
    if reasons:
        print("rejected because:", dict(sorted(reasons.items(), key=lambda x: -x[1])))
    finished = sum(1 for k, b in by_batch.items() if have.get(k, 0) * 2 >= b["n"])
    print(f"{finished} of {len(by_batch)} batches finished; run --export again for prompts covering the rest")


if __name__ == "__main__":
    main()
