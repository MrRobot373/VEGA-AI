"""Generate training sentences for every action in scope/scope.yaml, batch by batch, with a large LLM.

Runs on a PC or server, never in the car. Each batch asks for up to 30 sentences of one action in one
language, covering the listed ways of saying it, and returns them with their slot values. Every sentence is
checked (script, slot names, allowed values, numbers in range, free-text slots present in the sentence)
before it is kept. Output: data/extra/generated.jsonl (training only; build_dataset.py never tests on it).

The scope's example phrases and hints are sent to the LLM endpoint you choose: use one your organisation
is happy to send them to.

  python ../scope/scope.py                                  # make the plan first
  python generate.py --dry-run                              # show batch counts and one full prompt
  export LLM_BASE_URL=https://integrate.api.nvidia.com/v1   # or the Vega server, or http://localhost:11434/v1
  export LLM_API_KEY=...                                    # not needed for a local server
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
    return {"text": text, "lang": b["lang"], "intent": b["action"], "slots": clean,
            "style": row.get("style", ""), "batch": b["batch"], "src": "llm"}, None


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
    args = ap.parse_args()

    styles = scope_tool.load_scope()["styles"]
    plan = [json.loads(l) for l in Path(args.plan).read_text(encoding="utf-8").splitlines() if l.strip()]
    out = Path(args.out)
    done, seen = set(), set()
    if out.exists():
        for l in out.read_text(encoding="utf-8").splitlines():
            if l.strip():
                r = json.loads(l)
                done.add(r["batch"])
                seen.add(normalize(r["text"]))
    todo = [b for b in plan if b["batch"] not in done and b["action"].startswith(args.only)]
    if args.limit:
        todo = todo[: args.limit]
    print(f"{len(plan)} batches in plan, {len(done)} done, {len(todo)} to run, "
          f"{sum(b['n'] for b in todo)} sentences asked for")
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
        kept = []
        with lock:
            for r in rows:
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
            with open(out, "a", encoding="utf-8") as f:
                for row in kept:
                    f.write(json.dumps(row, ensure_ascii=False) + "\n")
            stats["kept"] += len(kept)
            print(f"{b['batch']:40s} kept {len(kept):2d}/{b['n']}")

    with ThreadPoolExecutor(args.workers) as pool:
        list(pool.map(run, todo))
    print("done:", stats)
    if reasons:
        print("rejected because:", dict(sorted(reasons.items(), key=lambda x: -x[1])))


if __name__ == "__main__":
    main()
