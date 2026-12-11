"""Build the NLU training, validation and test sets.

Sources (all already in this repo):
  data/generated/command-registry.v1.json   587 catalogue commands, 6 phrases each (en, hi, hinglish)
  data/nlu/vega-extensions.json              VEGA additions (CNG, assistant, media, calls...)
  vega-engine/nlu/data/none_phrases.txt      sentences that are not commands (label "none")
  vega-engine/nlu/data/extra/*.jsonl         optional: paraphrases, real recordings' STT text (train only)

Labels: by default the actions in scope/scope.yaml (what Gem runs, ~90), with catalogue phrases mapped
to them through the scope's patterns; catalogue commands no action claims are left out. --labels catalogue
uses the 613 raw catalogue names instead (the first model was trained that way).

Split rule: for every label, about one sixth of the human-written phrases go to test and one sixth to
validation (at least one each); the rest are for training. Augmented variants are made from training phrases only, so the test set never
contains a sentence (or a variant of one) the model was trained on.

Usage:
  python build_dataset.py            # writes out/dataset/{train,val,test}.jsonl and labels.json
"""
import argparse
import collections
import json
import random
import re
from pathlib import Path

import sys

from textnorm import normalize

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scope"))
import scope as scope_tool  # noqa: E402

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[1]
NONE = "none"

EN_NUM = ["zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
          "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen",
          "nineteen", "twenty"]
EN_TENS = {20: "twenty", 30: "thirty", 40: "forty", 50: "fifty", 60: "sixty", 70: "seventy",
           80: "eighty", 90: "ninety"}
# Hindi number words as Shruti writes them (Devanagari), 0-30 plus round tens.
HI_NUM = {0: "शून्य", 1: "एक", 2: "दो", 3: "तीन", 4: "चार", 5: "पांच", 6: "छह", 7: "सात", 8: "आठ",
          9: "नौ", 10: "दस", 11: "ग्यारह", 12: "बारह", 13: "तेरह", 14: "चौदह", 15: "पंद्रह",
          16: "सोलह", 17: "सत्रह", 18: "अठारह", 19: "उन्नीस", 20: "बीस", 21: "इक्कीस", 22: "बाईस",
          23: "तेईस", 24: "चौबीस", 25: "पच्चीस", 26: "छब्बीस", 27: "सत्ताईस", 28: "अट्ठाईस",
          29: "उनतीस", 30: "तीस", 40: "चालीस", 50: "पचास", 60: "साठ", 70: "सत्तर", 80: "अस्सी",
          90: "नब्बे", 100: "सौ"}

# Polite or casual words drivers add. They must not change the intent.
PREFIX = {
    "en": ["please", "can you", "could you please", "hey", "quickly"],
    "hinglish": ["zara", "please", "jaldi se", "yaar", "suno"],
    "hi": ["ज़रा", "कृपया", "सुनो", "जल्दी से"],
}
SUFFIX = {
    "en": ["please", "now", "for me", "thanks"],
    "hinglish": ["please", "na", "abhi", "yaar"],
    "hi": ["ना", "अभी", "प्लीज़"],
}


def en_words(n: int) -> str:
    if n <= 20:
        return EN_NUM[n]
    if n < 100:
        tens, ones = divmod(n, 10)
        return EN_TENS[tens * 10] + ("" if ones == 0 else " " + EN_NUM[ones])
    return "one hundred" if n == 100 else str(n)


def load_seeds(fill: dict, rng: random.Random, labels: str) -> dict:
    """label -> list of (text, lang) seed phrases, placeholders filled."""
    seeds = collections.defaultdict(list)
    entries = scope_tool.catalogue()
    mapping = {}
    if labels == "scope":
        mapping, problems, unmapped = scope_tool.map_catalogue(scope_tool.load_scope(), entries)
        if problems:
            raise SystemExit("scope.yaml has problems; run scope/scope.py:\n" + "\n".join(problems))
        print(f"scope labels: {len({a for a, _ in mapping.values()})} actions; "
              f"{len(unmapped)} catalogue commands left out (see scope/SCOPE.md)")
    for e in entries:
        label = e["intentKey"] if labels == "catalogue" else mapping.get(e["intentKey"], (None,))[0]
        if not label:
            continue
        for lang, phrases in e.get("examples", {}).items():
            for p in phrases:
                p = re.sub(r"\{(\w+)\}", lambda m: rng.choice(fill[m.group(1)]), p)
                seeds[label].append((p, lang))
    return seeds


def load_none() -> list:
    lines = (HERE / "data/none_phrases.txt").read_text(encoding="utf-8").splitlines()
    out = []
    for line in lines:
        line = line.strip()
        if line and not line.startswith("#"):
            lang = "hi" if re.search(r"[ऀ-ॿ]", line) else "en"
            out.append((line, lang))
    return out


def load_extra() -> list:
    """Optional training-only rows: {"text": ..., "intent": ..., "lang": ...} per line."""
    rows = []
    for f in sorted((HERE / "data/extra").glob("*.jsonl")):
        for line in f.read_text(encoding="utf-8").splitlines():
            if line.strip():
                r = json.loads(line)
                rows.append((r["text"], r.get("lang", "en"), r["intent"]))
    return rows


def renumber(text: str, lang: str, rng: random.Random) -> str:
    """Swap each number for another plausible one, written as digits or as words (as STT may write it)."""
    def swap(m):
        old = int(m.group())
        if 16 <= old <= 32:
            n = rng.randint(16, 30)          # temperatures
        elif old <= 10:
            n = rng.randint(1, 7)            # fan speed, levels
        elif old % 10 == 0 and old <= 100:
            n = rng.choice(range(10, 101, 10))  # percentages
        else:
            n = old
        form = rng.random()
        if form < 0.4:
            return str(n)
        if lang == "hi" and n in HI_NUM:
            return HI_NUM[n]
        return en_words(n)
    return re.sub(r"\d+", swap, text)


def augment(text: str, lang: str, rng: random.Random, k: int) -> list:
    out = set()
    for _ in range(k * 3):
        t = text
        if re.search(r"\d", t):
            t = renumber(t, lang, rng)
        r = rng.random()
        if r < 0.3:
            t = rng.choice(PREFIX[lang]) + " " + t
        elif r < 0.55:
            t = t + " " + rng.choice(SUFFIX[lang])
        t = normalize(t)
        if t and t != normalize(text):
            out.add(t)
        if len(out) >= k:
            break
    return sorted(out)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default=str(HERE.parent / "out/dataset"))
    ap.add_argument("--aug", type=int, default=6, help="augmented variants per training phrase")
    ap.add_argument("--seed", type=int, default=7)
    ap.add_argument("--labels", choices=["scope", "catalogue"], default="scope")
    args = ap.parse_args()
    rng = random.Random(args.seed)
    fill = json.loads((HERE / "data/fill_values.json").read_text(encoding="utf-8"))

    seeds = load_seeds(fill, rng, args.labels)
    seeds[NONE] = load_none()

    split = {"train": [], "val": [], "test": []}
    seen = {}  # normalised text -> intent (first one wins; conflicts reported)
    conflicts = []
    for intent in sorted(seeds):
        phrases = []
        for text, lang in seeds[intent]:
            n = normalize(text)
            if not n:
                continue
            if n in seen:
                if seen[n] != intent:
                    conflicts.append((n, seen[n], intent))
                continue
            seen[n] = intent
            phrases.append((n, lang))
        rng.shuffle(phrases)
        if len(phrases) >= 4:
            k = max(1, len(phrases) // 6)
            held_test, held_val, train = phrases[:k], phrases[k:2 * k], phrases[2 * k:]
        else:
            held_test, held_val, train = [], [], phrases
        for name, rows in (("test", held_test), ("val", held_val)):
            split[name] += [{"text": t, "lang": l, "intent": intent} for t, l in rows]
        for t, l in train:
            split["train"].append({"text": t, "lang": l, "intent": intent, "src": "seed"})
            for a in augment(t, l, rng, args.aug):
                if a not in seen:
                    split["train"].append({"text": a, "lang": l, "intent": intent, "src": "aug"})

    held = {r["text"] for r in split["test"] + split["val"]}
    known = set(seeds)
    if args.labels == "scope":
        # Actions with no catalogue phrase yet (weather, song or route choice, ...) learn from extra rows alone.
        known |= {a["action"] for _, a in scope_tool.actions(scope_tool.load_scope())}
    skipped = collections.Counter()
    for text, lang, intent in load_extra():
        n = normalize(text)
        if args.labels == "scope" and intent not in known:
            skipped[intent] += 1
            continue
        if n and n not in held:
            split["train"].append({"text": n, "lang": lang, "intent": intent, "src": "extra"})

    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    for name, rows in split.items():
        rng.shuffle(rows)
        with open(out / f"{name}.jsonl", "w", encoding="utf-8") as f:
            for r in rows:
                f.write(json.dumps(r, ensure_ascii=False) + "\n")
    labels = sorted({r["intent"] for r in split["train"]})
    (out / "labels.json").write_text(json.dumps(labels, ensure_ascii=False, indent=1), encoding="utf-8")

    print(f"intents: {len(labels)}  train: {len(split['train'])}  val: {len(split['val'])}  "
          f"test: {len(split['test'])}")
    print("train sources:", dict(collections.Counter(r["src"] for r in split["train"])))
    if skipped:
        print("extra rows skipped, label not in scope:", dict(skipped))
    if conflicts:
        print(f"{len(conflicts)} phrases appear under two intents (kept the first):")
        for n, a, b in conflicts[:15]:
            print(f"  '{n}': {a} / {b}")
        (out / "conflicts.txt").write_text(
            "\n".join(f"{n}\t{a}\t{b}" for n, a, b in conflicts), encoding="utf-8")


if __name__ == "__main__":
    main()
