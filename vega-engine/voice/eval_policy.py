"""Which rule decides 'just do it' vs 'show top 3'? Tuned on speaker yash, reported on the other two. Strict leave-out pool.
  python voice/eval_policy.py --nlu <dir> --pool <sound_pool.tsv> --rec <json> [--synth-sources heard*.jsonl]"""
import argparse, collections, json, re, sys
from pathlib import Path
import numpy as np, onnxruntime as ort, sentencepiece as spm
HERE = Path(__file__).resolve().parent; sys.path.insert(0, str(HERE)); sys.path.insert(0, str(HERE.parent / "nlu"))
from textnorm import normalize
from translit import to_devanagari
from decoder import SoundIndex, Decoder, phonetic_key
ap = argparse.ArgumentParser(); ap.add_argument("--nlu"); ap.add_argument("--train"); ap.add_argument("--rec"); ap.add_argument("--synth", nargs="*", default=[]); ap.add_argument("--synth-weight", type=float, default=1.0); ap.add_argument("--en-keys", default=""); a = ap.parse_args()
M = Path(a.nlu); sp = spm.SentencePieceProcessor(model_file=str(M / "vega_nlu.model"))
sess = ort.InferenceSession(str(M / "vega_nlu.int8.onnx")); L = json.loads((M / "labels.json").read_text())
def nlu(t):
    ids = [sp.bos_id()] + sp.encode(normalize(t))[:31]
    lg = sess.run(None, {"input_ids": np.array([ids], np.int64), "attention_mask": np.ones((1, len(ids)), np.int64)})[0][0]
    p = np.exp(lg - lg.max()); p /= p.sum(); return p.tolist()
norm = lambda t: " ".join(re.sub(r"\d+", " ", t.lower()).split())
batch_of = {norm(r["text"]): r["batch"] for r in map(json.loads, open(HERE.parent / "nlu/data/extra/generated.jsonl", encoding="utf-8"))}
items, src_of, bat_of = [], collections.defaultdict(set), collections.defaultdict(set)
def add(dev, action, source, w=1.0):
    k = phonetic_key(dev)
    if k: items.append((dev, action, w)); src_of[k].add(norm(source)); bat_of[k].add(batch_of.get(norm(source)))
for l in open(a.train, encoding="utf-8"):
    r = json.loads(l)
    if "+deva" not in r.get("src", ""):
        t = r["text"]; add(t if re.search(r"[ऀ-ॿ]", t) else to_devanagari(t, r.get("lang", "hinglish")), r["intent"], t)
for f in a.synth:
    for l in open(f, encoding="utf-8"):
        r = json.loads(l); add(r["text"], r["intent"], r["source"], a.synth_weight)
idx = SoundIndex().build(items); dec = Decoder(L, nlu, idx); rows = json.load(open(a.rec)); C = []
for r in rows:
    pn, pb = norm(r["prompt"]), batch_of.get(norm(r["prompt"]))
    ex = lambda k: pn in src_of[k] or (pb is not None and pb in bat_of[k])
    C.append((r, np.array(dec.score_text(r["heard"], ex)), np.array(dec.score_text(r["whisper"], ex))))
EN = set(open(a.en_keys, encoding="utf-8").read().split()) if a.en_keys else None
def share(t):
    w = phonetic_key(t).split(); return sum(x in EN for x in w) / len(w) if w else 0
GATE = [0.0]
def run(sub, rule):
    ok = bad = ask = direct = 0
    for r, sa, sb in sub:
        both = (sa + sb) / 2; s = both if sa.max() < 0.6 and (EN is None or share(r["heard"]) >= GATE[0]) else sa
        o = np.argsort(-s)[:3]; top = [L[i] for i in o]
        if rule(sa, sb, s): direct += 1; ok += top[0] == r["intent"]; bad += top[0] != r["intent"]
        elif s[o[0]] >= 0.15: ok += r["intent"] in top; ask += r["intent"] not in top
        else: ask += 1
    n = len(sub); return 100 * ok / n, 100 * direct / n, 100 * bad / n, 100 * ask / n
rules = {f"sure ≥{t}": (lambda t: lambda sa, sb, s: s.max() >= t)(t) for t in (0.5, 0.6, 0.7, 0.8)}
for t in (0.3, 0.4, 0.5):
    rules[f"ears agree and ≥{t}, or sure ≥0.8"] = (lambda t: lambda sa, sb, s: s.max() >= 0.8 or (sa.argmax() == sb.argmax() and s.max() >= t))(t)
tune = [c for c in C if c[0]["speaker"] == "yash"]; test = [c for c in C if c[0]["speaker"] != "yash"]
print(f"pool {idx.n} keys | test speakers: {len(test)} lines")
print("| Rule | Done right | Done directly | Wrong action | Asked again | (tuning speaker: done / direct / wrong) |\n|---|---|---|---|---|---|")
for name, rule in rules.items():
    d, di, b, ak = run(test, rule); t = run(tune, rule)
    print(f"| {name} | {d:.1f}% | {di:.1f}% | {b:.1f}% | {ak:.1f}% | {t[0]:.1f} / {t[1]:.1f} / {t[2]:.1f} |", flush=True)
RISKY = set("door.open door.lock door.safety door.extras boot.set win.set win.adjust win.correct win.stop sunroof.set call.dial call.place call.control msg.draft msg.followup engine.control engine.auto_stop ev.charge ev.charge_limit ev.charge_current ev.schedule security.mode privacy.set trip.reset seat.move seat.recline seat.fold seat.fine_adjust seat.memory steering.adjust mirror.fold hybrid.mode cng.source assistant.settings wiper.set washer.spray light.exterior".split())
INFO = set(x for x in L if x.endswith((".status", ".info", ".view", ".status.more")) or x in ("manual.ask", "weather.get", "assistant.smalltalk", "none", "msg.read", "media.info"))
def tiered(info_at, safe_at, risky_at):
    def rule(sa, sb, s):
        a = L[int(s.argmax())]; m = s.max()
        return m >= (risky_at if a in RISKY else info_at if a in INFO else safe_at)
    return rule
print("\nRisk-tiered: info / safe / risky thresholds")
print("| Thresholds (info / comfort+media / risky) | Done right | Done directly | Wrong action | Wrong on a risky action | Asked again |\n|---|---|---|---|---|---|")
def risky_wrong(sub, rule):
    n = 0
    for r, sa, sb in sub:
        both = (sa + sb) / 2; s = both if sa.max() < 0.6 else sa; a = L[int(s.argmax())]
        if rule(sa, sb, s) and a != r["intent"] and a in RISKY: n += 1
    return 100 * n / len(sub)
for th in ((0.4, 0.5, 0.85), (0.4, 0.6, 0.85), (0.3, 0.5, 0.9), (0.5, 0.6, 0.8)):
    rule = tiered(*th); d, di, b, ak = run(test, rule)
    print(f"| {th[0]} / {th[1]} / {th[2]} | {d:.1f}% | {di:.1f}% | {b:.1f}% | {risky_wrong(test, rule):.1f}% | {ak:.1f}% |", flush=True)

if EN is not None:
    print("\nEnglish gate for the second ear (risk tiers 0.5/0.6/0.8), test speakers")
    print("| Gate (share of English words) | Done right | Wrong | Second ear used |\n|---|---|---|---|")
    for g in (0.0, 0.2, 0.3, 0.4, 0.5, 1.01):
        GATE[0] = g; d, di, b, ak = run(test, tiered(0.5, 0.6, 0.8))
        used = sum(1 for r, sa, sb in test if sa.max() < 0.6 and share(r["heard"]) >= g) / len(test)
        print(f"| {'never' if g > 1 else g} | {d:.1f}% | {b:.1f}% | {100*used:.0f}% |", flush=True)
