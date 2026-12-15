"""Make the training set look like what the head unit's recogniser really writes (learned from the first device log).

Adds to a built train.jsonl:
  1. Devanagari copies of every Roman sentence (as before, translit.py), with random spelling variants the
     recogniser uses: ॉ/ो, final ज़/स ("डोर्स"), nukta dropped, ी/ि, ू/ु.
  2. Conversational openers in front of commands ("मैं ये कह रहा था कि…", "suno…", "I was saying…", "can you…"),
     because a filler at the start made the model answer "none".
  3. Numbers as spoken English words in Devanagari ("नाइन सिक्स फाइव") and digit-by-digit phone numbers.
  python augment_deva.py <train.jsonl in> <train.jsonl out>
"""
import json, random, re, sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from translit import to_devanagari
src, dst = sys.argv[1], sys.argv[2]; rng = random.Random(42)
rows = [json.loads(l) for l in open(src, encoding="utf-8")]
rows = [r for r in rows if "+deva" not in r.get("src", "")]
DIG_EN = "ज़ीरो वन टू थ्री फोर फाइव सिक्स सेवन एट नाइन".split()
WORDS_EN = {10: "टेन", 11: "इलेवन", 12: "ट्वेल्व", 15: "फिफ्टीन", 16: "सिक्सटीन", 17: "सेवनटीन", 18: "एटीन", 19: "नाइनटीन", 20: "ट्वेंटी",
            21: "ट्वेंटी वन", 22: "ट्वेंटी टू", 23: "ट्वेंटी थ्री", 24: "ट्वेंटी फोर", 25: "ट्वेंटी फाइव", 26: "ट्वेंटी सिक्स", 27: "ट्वेंटी सेवन",
            28: "ट्वेंटी एट", 30: "थर्टी", 40: "फोर्टी", 50: "फिफ्टी", 60: "सिक्स्टी", 70: "सेवेंटी", 80: "एटी", 90: "नाइंटी", 100: "हंड्रेड"}
def spoken_numbers(t):
    def rep(m):
        s = m.group()
        if len(s) >= 5: return " ".join(DIG_EN[int(c)] for c in s)          # phone numbers: digit by digit
        n = int(s)
        if n < 10: return DIG_EN[n]
        return WORDS_EN.get(n, " ".join(DIG_EN[int(c)] for c in s))
    return re.sub(r"\d+", rep, t)
def variants(d):
    if rng.random() < 0.5: d = d.replace("ॉ", "ो")
    if rng.random() < 0.6: d = re.sub(r"ज़(?=\s|$)", "स", d)
    if rng.random() < 0.3: d = d.replace("़", "")
    if rng.random() < 0.2: d = d.replace("ी", "ि")
    if rng.random() < 0.2: d = d.replace("ू", "ु")
    return d
OPEN_HI = ["मैं ये कह रहा था कि", "मैं यह कह रहा था", "मैं ये कह रही थी कि", "सुनो", "अच्छा सुनो", "एक काम करो", "ज़रा", "प्लीज़", "ओके", "हाँ तो",
           "मैं सोच रहा था कि", "क्या तुम", "क्या आप", "यार", "अरे"]
OPEN_RO = ["main ye keh raha tha ki", "suno", "acha suno", "ek kaam karo", "zara", "please", "ok", "haan to", "yaar", "are", "kya tum", "kya aap"]
OPEN_EN = ["I was saying", "I was saying that", "listen", "hey", "okay so", "can you", "could you", "would you please", "so", "um", "please"]
out = list(rows); added = {"deva": 0, "opener": 0, "numbers": 0}
for r in rows:
    t = r["text"]; is_dev = bool(re.search(r"[ऀ-ॿ]", t)); cmd = r["intent"] != "none"
    if not is_dev:
        d = variants(to_devanagari(t, r.get("lang", "hinglish")))
        if d and d != t: out.append(dict(r, text=d, src=r.get("src", "") + "+deva")); added["deva"] += 1
    if cmd and rng.random() < 0.25:
        if is_dev: o = rng.choice(OPEN_HI); base = t
        elif r.get("lang") == "en": o = rng.choice(OPEN_EN); base = t
        else: o = rng.choice(OPEN_RO); base = t
        nt = f"{o} {base}"
        if rng.random() < 0.5 and not is_dev: nt = variants(to_devanagari(nt, r.get("lang", "hinglish")))
        out.append(dict(r, text=nt, src=r.get("src", "") + "+opener")); added["opener"] += 1
    if re.search(r"\d", t):
        dt = t if is_dev else to_devanagari(t, r.get("lang", "hinglish"))
        out.append(dict(r, text=spoken_numbers(dt), src=r.get("src", "") + "+numwords")); added["numbers"] += 1
with open(dst, "w", encoding="utf-8") as f:
    for r in out: f.write(json.dumps(r, ensure_ascii=False) + "\n")
print("in", len(rows), "out", len(out), added)
