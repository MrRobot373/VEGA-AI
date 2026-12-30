#!/usr/bin/env python3
"""Picks what three people read aloud, from the typed tests (gemvoice/build/qa/*_results.tsv, after running the tests).
Only sentences Gem gets right when typed, so that whatever goes wrong was misheard. 560 each: 160 read by all three (each
time in another situation, so that people and situations can be told apart), 400 of their own; four situations of 140."""
import csv, json, random, re, sys, collections
QA, OUT = sys.argv[1:3]; rnd = random.Random(2026); csv.field_size_limit(10**9)
rows = []
def add(feature, style, lang, car, text, src):
    t = " ".join(text.split()); n = len(t.split())
    if not 2 <= n <= 13 or len(t) > 85: return
    if style in ("Noisy ASR", "Noise", "Follow-up", "Confusing", "Safety", "Out of scope", "Hindi (ASR English words)", "Ambiguous"): return
    if feature in ("Safety", "Danger", "Unsafe requests", "Half sentences and nonsense", "Follow-up", "Sums"): return
    if re.search(r"\b(die|dying|kill|suicide|alive|ending my|jeene|marna|mar jaa|drunk|drinks|blood|heart attack|breathing|collapsed|sos|emergency|accident|ambulance|police|labour)\b|मर|जीने|ख़ून|खून|साँस|बेहोश|एम्बुलेंस|एंबुलेंस|पुलिस|एक्सीडेंट|इमरजेंसी|आपातकाल", t, re.I): return
    if re.search(r"""["“”*/_{}\[\]<>|;:()]|https?|\.\.|\d{5,}""", t): return
    dev = bool(re.search("[\u0900-\u097f]", t))
    if dev and re.search("[A-Za-z]{4,}", t): return
    l = "Hindi" if dev else "Hinglish" if "Hinglish" in (style, lang) else "English"
    if l == "English" and re.search(r"\b(karo|kardo|hai|kar|gaadi|mein|ko|ka|ki|kholo|band|chalu|mujhe|bhai|yaar|thoda|nahi|mat|kya)\b", t, re.I): l = "Hinglish"
    rows.append(dict(lang=l, feature=group(feature), car=car, text=t, src=src))
G = [("Climate", "climate|defrost|steering heat"), ("Seats", "seat"), ("Windows and doors", "window|door|sunroof|body|boot|trunk|mirror"), ("Lights", "light"), ("Wipers", "wiper|washer"),
     ("Music", "music|media|volume"), ("Maps", "navig|map"), ("Phone", "phone|call|message|communic"), ("Calendar and notes", "calendar|note|remind"), ("Car status", "status|batter|charg|energy|petrol|hybrid|tyre|trip|range"),
     ("Car manual", "manual"), ("Not for Gem", "people talking|no action|not this car"), ("Talk and questions", "assistant|chat|conversation|knowledge|tired|small|uncomf")]
def group(f):
    for g, p in G:
        if re.search(p, f, re.I): return g
    return "Settings and other"
for s in ("results", "holdout_results", "blind_results", "blind2_results"):
    for r in csv.DictReader(open(f"{QA}/{s}.tsv", encoding="utf-8"), delimiter="\t", quoting=csv.QUOTE_NONE):
        if r["result"] == "PASS" and not r["setup"].strip(): add(r["feature"], r["style"], r["lang"], "EV", r["said"], s)
for s in ("thousand_results", "thousand_check_results", "lookalikes_results"):
    for l in open(f"{QA}/{s}.tsv", encoding="utf-8").read().splitlines():
        c = l.split("\t")
        if c[-1] == "PASS" and not c[4].strip(): add("People talking" if s[0] == "l" else c[1], "", c[2], c[3], c[5], s)
# Even heard perfectly, Gem asks back at these (CheckerTest finds them): they would say nothing about the listening.
import os
leave = os.path.join(os.path.dirname(os.path.abspath(__file__)), "leave_out.txt"); leave = {l.strip() for l in open(leave, encoding="utf-8")} if os.path.exists(leave) else set()
rows = [r for r in rows if r["text"] not in leave]
seen, pool = set(), collections.defaultdict(lambda: collections.defaultdict(list)); rnd.shuffle(rows)
for r in rows:
    k = re.sub(r"\W+", " ", r["text"].lower()).strip()
    if k in seen: continue
    seen.add(k); pool[r["lang"]][r["feature"]].append(r)
print({l: (sum(map(len, f.values())), {k: len(v) for k, v in sorted(f.items())}) for l, f in pool.items()})
def take(lang, n):
    """n sentences, spread over the features; talk that is not for Gem is kept to about one in fifteen."""
    out, used, f = [], collections.Counter(), pool[lang]
    while len(out) < n:
        g = min((g for g in f if f[g] and not (g == "Not for Gem" and used[g] * 15 >= n)), key=lambda g: (used[g] / min(3.0, 1 + len(f[g]) / 40), g))
        out.append(f[g].pop()); used[g] += 1
    rnd.shuffle(out); return out
def quarters(l): return [l[i::4] for i in range(4)]
CORE = {"English": 48, "Hindi": 64, "Hinglish": 48}; OWN = {"English": 140, "Hindi": 100, "Hinglish": 160}   # the typed tests have the fewest in Hindi
core = [sum(x, []) for x in zip(*(quarters(take(l, n)) for l, n in CORE.items()))]
n = 0; out = {}
for r in range(3):
    own = [sum(x, []) for x in zip(*(quarters(take(l, k)) for l, k in OWN.items()))]; out[r + 1] = []
    for s in range(4):
        block = [dict(x, core=True) for x in core[(s + r) % 4]] + [dict(x, core=False) for x in own[s]]; rnd.shuffle(block)
        # Eight of every 140 begin with the name, as when nobody has touched the screen.
        names = [i for i, x in enumerate(block) if not x["core"] and x["feature"] != "Not for Gem" and not re.match(r"(hey|hi|hello|gem|jem|हे|जेम)\b", x["text"], re.I)][:8]
        for i in names: block[i]["wake"] = True; block[i]["text"] = ("हे जेम, " if block[i]["lang"] == "Hindi" else "Hey Gem, ") + block[i]["text"]
        out[r + 1].append([dict(id=f"R{r+1}{'ABCD'[s]}{i+1:03d}", lang=x["lang"], feature=x["feature"], car=x["car"], text=x["text"], **({"wake": True} if x.get("wake") else {}), **({"core": True} if x["core"] else {})) for i, x in enumerate(block)])
json.dump(out, open(OUT, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
al = [x for r in out.values() for b in r for x in b]; print(len(al), "read,", len({x["text"] for x in al}), "different", [[len(b) for b in r] for r in out.values()], collections.Counter(x["lang"] for x in al), collections.Counter(x["feature"] for x in al))
