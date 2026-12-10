"""Ask a large LLM (on a PC or server, never in the car) for many more ways of saying each command.

The output is training data only: data/extra/paraphrases.jsonl. build_dataset.py picks it up and
never puts it in the test set. Read through a sample of the output before training on it.

Works with any OpenAI-compatible chat endpoint (NVIDIA API, the Vega server, a local Ollama/vLLM).
The catalogue phrases are sent to that endpoint, so use one your organisation is happy to send them to.

Usage:
  export LLM_BASE_URL=https://integrate.api.nvidia.com/v1   # or http://localhost:11434/v1
  export LLM_API_KEY=...                                    # not needed for a local server
  python paraphrase.py --model meta/llama-3.3-70b-instruct --per-lang 8
  python paraphrase.py --only hvac. --limit 20              # a small trial first
"""
import argparse
import json
import os
import re
import time
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[1]

PROMPT = """You write training data for an in-car voice assistant in India.
Command meaning: {meaning}
Example ways drivers say it:
{examples}

Write {n} NEW, different ways an Indian driver would say this, for EACH of these three styles:
- "en": Indian English
- "hinglish": Hindi and English mixed, written in Roman letters (e.g. "AC thoda kam kar do")
- "hi": Hindi in Devanagari, with English car words also in Devanagari as people speak them (e.g. "एसी बंद करो")
Mix short commands, polite requests and indirect ones (a feeling or a problem that means this command).
Keep the exact same meaning: same part of the car, same side, same direction (on/off, open/close, up/down).
Do not add numbers, names or places that are not in the examples.
Answer with JSON only: {{"en": [...], "hinglish": [...], "hi": [...]}}"""


def chat(base, key, model, prompt):
    req = urllib.request.Request(
        base.rstrip("/") + "/chat/completions",
        data=json.dumps({"model": model, "temperature": 0.8, "max_tokens": 1200,
                         "messages": [{"role": "user", "content": prompt}]}).encode(),
        headers={"Content-Type": "application/json", **({"Authorization": f"Bearer {key}"} if key else {})})
    with urllib.request.urlopen(req, timeout=120) as r:
        return json.loads(r.read())["choices"][0]["message"]["content"]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True)
    ap.add_argument("--per-lang", type=int, default=8)
    ap.add_argument("--only", default="", help="only intents starting with this, e.g. hvac.")
    ap.add_argument("--limit", type=int, default=0, help="stop after this many intents (0 = all)")
    ap.add_argument("--out", default=str(HERE / "data/extra/paraphrases.jsonl"))
    args = ap.parse_args()
    base = os.environ.get("LLM_BASE_URL", "http://localhost:11434/v1")
    key = os.environ.get("LLM_API_KEY", "")

    entries = []
    for f in (REPO / "data/generated/command-registry.v1.json", REPO / "data/nlu/vega-extensions.json"):
        entries += json.loads(f.read_text(encoding="utf-8"))["entries"]
    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    done = set()
    if out.exists():
        done = {json.loads(l)["intent"] for l in out.read_text(encoding="utf-8").splitlines() if l.strip()}

    count = 0
    with open(out, "a", encoding="utf-8") as f:
        for e in entries:
            intent = e["intentKey"]
            if intent in done or not intent.startswith(args.only):
                continue
            if any("{" in p for ps in e["examples"].values() for p in ps):
                continue  # phrases with {contact}/{place} slots: keep to the hand-written ones for now
            examples = "\n".join(f"- {p}" for ps in e["examples"].values() for p in ps)
            meaning = e.get("action") or intent
            try:
                text = chat(base, key, args.model, PROMPT.format(meaning=meaning, examples=examples, n=args.per_lang))
                data = json.loads(re.search(r"\{.*\}", text, re.S).group())
            except Exception as ex:  # one bad answer must not stop the run; it is retried next time
                print(f"skip {intent}: {ex}")
                time.sleep(2)
                continue
            for lang in ("en", "hinglish", "hi"):
                for p in data.get(lang, [])[: args.per_lang]:
                    if isinstance(p, str) and p.strip():
                        f.write(json.dumps({"text": p.strip(), "lang": lang, "intent": intent,
                                            "src": "llm"}, ensure_ascii=False) + "\n")
            f.flush()
            done.add(intent)
            count += 1
            print(f"{count:4d} {intent}")
            if args.limit and count >= args.limit:
                break


if __name__ == "__main__":
    main()
