"""Build the recording page: picks about 650 lines from the generated sentences and puts them into
vega-recorder.html (one file, works offline in Chrome on a laptop).

Each line is one of two kinds:
  read  "Say exactly this": the exact text is known, so Shruti's mistakes can be measured word by word.
  own   "Say this in your own words": an English line gives the meaning; the speaker says it the way they
        really talk (Hindi, Hinglish or English). Only the meaning is known; this is the most realistic speech.

Lines are spread so that every block of the list covers every feature, and blocks can go to different people.

  python recorder/make_prompts.py            # writes recorder/vega-recorder.html
"""
import json
import random
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
ENGINE = HERE.parent
sys.path.insert(0, str(ENGINE / "scope"))
import scope as scope_tool  # noqa: E402

# About 1,750 lines: 5 parts of ~350, one part per person (60 to 90 minutes each).
PER_STATUS = {"now": 22, "next": 13, "demo": 5}
EV_BONUS = 10         # the custom car is electric
NONE_LINES = 100      # not-a-command sentences
OWN_SHARE = 0.35      # share of "own words" lines
# Read lines: 35% Hinglish, 35% Hindi, 30% English.
LANG_CYCLE = ["hinglish", "hi", "en"] * 6 + ["hinglish", "hi"]
SEED = 11


def main():
    rng = random.Random(SEED)
    scope = scope_tool.load_scope()
    actions = {a["action"]: (f, a) for f, a in scope_tool.actions(scope)}
    rows = [json.loads(l) for l in (ENGINE / "nlu/data/extra/generated.jsonl").read_text(encoding="utf-8").splitlines() if l.strip()]
    by = {}
    for r in rows:
        if 2 <= len(r["text"].split()) <= 12:
            by.setdefault(r["intent"], []).append(r)

    lines = []
    for name, (feature, a) in sorted(actions.items()):
        want = PER_STATUS.get(a.get("status"), 0) + (EV_BONUS if name.startswith("ev.") else 0)
        pool = by.get(name, [])
        if not want or not pool:
            continue
        rng.shuffle(pool)
        n_own = round(want * OWN_SHARE)
        own = [r for r in pool if english(r)][:n_own]
        used = {id(r) for r in own}
        read = []
        for i in range(want - len(own)):
            lang = LANG_CYCLE[(i + rng.randrange(20)) % 20]
            pick = next((r for r in pool if r["lang"] == lang and id(r) not in used), None) \
                or next((r for r in pool if id(r) not in used), None)
            if pick is None:
                break
            used.add(id(pick))
            read.append(pick)
        for r in own:
            lines.append(dict(mode="own", feature=feature, **_keep(r)))
        for r in read:
            lines.append(dict(mode="read", feature=feature, **_keep(r)))
    none = by.get("none", [])
    rng.shuffle(none)
    for i, r in enumerate(none[:NONE_LINES]):
        lines.append(dict(mode="own" if i % 2 == 0 and english(r) else "read", feature="none", **_keep(r)))

    # Interleave features so any block of consecutive lines covers everything.
    groups = {}
    for l in lines:
        groups.setdefault(l["feature"], []).append(l)
    for g in groups.values():
        rng.shuffle(g)
    # Each feature's lines get evenly spaced positions across the whole list (with a little jitter).
    keyed = []
    for g in groups.values():
        for k, l in enumerate(g):
            keyed.append(((k + rng.random()) / len(g), l))
    order = [l for _, l in sorted(keyed, key=lambda x: x[0])]
    for i, l in enumerate(order, 1):
        l["id"] = i

    html = (HERE / "template.html").read_text(encoding="utf-8")
    html = html.replace("/*PROMPTS*/[]", json.dumps(order, ensure_ascii=False, separators=(",", ":")))
    out = HERE / "vega-recorder.html"
    out.write_text(html, encoding="utf-8")
    modes = sum(l["mode"] == "own" for l in order)
    print(f"{len(order)} lines ({len(order) - modes} read, {modes} own words) in {out}")
    size = -(-len(order) // 5)
    for b in range(5):
        part = order[b * size:(b + 1) * size]
        c = {k: sum(1 for l in part if l["mode"] == "read" and l["lang"] == k) for k in ("hinglish", "hi", "en")}
        print(f"  part {b + 1}: {len(part)} lines | read: Hinglish {c['hinglish']}, Hindi {c['hi']}, English {c['en']} | "
              f"own words {sum(l['mode'] == 'own' for l in part)} | features {len({l['feature'] for l in part})}")


HINGLISH = {"karo", "kar", "kardo", "do", "hai", "hain", "ka", "ki", "ke", "mein", "aaj", "kal", "wala", "wali", "pe", "se",
            "ko", "na", "yaar", "zara", "bhai", "kya", "kitna", "kitni", "chalao", "lagao", "batao", "dikhao", "band", "chalu"}


def english(r):
    """Own-words lines must show plain English; the generator sometimes labelled Hinglish as English."""
    return r["lang"] == "en" and not (set(r["text"].lower().replace(",", " ").split()) & HINGLISH)


def _keep(r):
    return {"text": r["text"], "lang": r["lang"], "intent": r["intent"], "slots": r.get("slots", {})}


if __name__ == "__main__":
    main()
