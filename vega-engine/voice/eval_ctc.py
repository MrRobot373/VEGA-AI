"""Idea 7 test: decoder scores + direct audio match (CTC likelihood of shortlisted sentences).
Settings tuned on speaker 'yash' only, reported on the other speakers. Sound pool in strict leave-out mode.
  python voice/eval_ctc.py --nlu <dir> --train <train.jsonl> --rec <json> --lps <logprobs.pkl> --model <indic dir> [--synth ...]"""
import argparse, collections, json, math, pickle, re, sys
from pathlib import Path
import numpy as np, onnxruntime as ort, sentencepiece as spm
HERE = Path(__file__).resolve().parent; sys.path.insert(0, str(HERE)); sys.path.insert(0, str(HERE.parent / "nlu"))
from textnorm import normalize
from translit import to_devanagari
from decoder import SoundIndex, Decoder, phonetic_key, vote
from ctc_match import CtcScorer
ap = argparse.ArgumentParser()
for k in ("--nlu", "--train", "--rec", "--lps", "--model", "--out"): ap.add_argument(k, default="")
ap.add_argument("--synth", nargs="*", default=[]); a = ap.parse_args()
M = Path(a.nlu); sp = spm.SentencePieceProcessor(model_file=str(M / "vega_nlu.model"))
sess = ort.InferenceSession(str(M / "vega_nlu.int8.onnx")); L = json.loads((M / "labels.json").read_text()); li = {x: i for i, x in enumerate(L)}
def nlu(t):
    ids = [sp.bos_id()] + sp.encode(normalize(t))[:31]
    lg = sess.run(None, {"input_ids": np.array([ids], np.int64), "attention_mask": np.ones((1, len(ids)), np.int64)})[0][0]
    p = np.exp(lg - lg.max()); p /= p.sum(); return p.tolist()
norm = lambda t: " ".join(re.sub(r"\d+", " ", t.lower()).split())
batch_of = {norm(r["text"]): r["batch"] for r in map(json.loads, open(HERE.parent / "nlu/data/extra/generated.jsonl", encoding="utf-8"))}
items, src_of, bat_of, reps = [], collections.defaultdict(set), collections.defaultdict(set), collections.defaultdict(list)
def add(dev, action, source, own_spelling=False):
    k = phonetic_key(dev)
    if not k: return
    items.append((dev, action, 1.0)); src_of[k].add(norm(source)); bat_of[k].add(batch_of.get(norm(source)))
    if own_spelling or not reps[k]: reps[k].insert(0, (dev, action)) if own_spelling else reps[k].append((dev, action))
for l in open(a.train, encoding="utf-8"):
    r = json.loads(l)
    if "+deva" in r.get("src", ""): continue
    t = r["text"]; add(t if re.search(r"[ऀ-ॿ]", t) else to_devanagari(t, r.get("lang", "hinglish")), r["intent"], t)
for f in a.synth:
    for l in open(f, encoding="utf-8"):
        r = json.loads(l); add(r["text"], r["intent"], r["source"], own_spelling=True)
idx = SoundIndex().build(items); dec = Decoder(L, nlu, idx)
ctc = CtcScorer(a.model); lps = pickle.load(open(a.lps, "rb")); rows = json.load(open(a.rec))
print(f"pool {idx.n} keys, synthetic files {len(a.synth)}", flush=True)
cache = []
for r in rows:
    pn, pb = norm(r["prompt"]), batch_of.get(norm(r["prompt"]))
    ex = lambda k: pn in src_of[k] or (pb is not None and pb in bat_of[k])
    s = dec.score_text(r["heard"], ex)
    if max(s) < 0.6: s = [(x + y) / 2 for x, y in zip(s, dec.score_text(r["whisper"], ex))]
    keys = []
    for t in (r["heard"], to_devanagari(r["whisper"])):
        for k, act, sim, w in idx.search(t, k=30, exclude=ex):
            if k not in keys: keys.append(k)
    cand = [reps[k][0] for k in keys[:50]]
    sc = ctc.score(lps[r["file"]].astype(np.float32), [c[0] for c in cand])
    best = {}
    for (txt, act), v in zip(cand, sc):
        if v is not None: best[act] = max(best.get(act, -1e9), v)
    cache.append((r, np.array(s), best, lps[r["file"]].shape[0]))
def combine(s, best, T, w, tau):
    if not best or w == 0: return s
    m = max(best.values()); c = np.zeros(len(L))
    for act, v in best.items(): c[li[act]] = math.exp((v - m) / tau)
    c /= c.sum(); return (1 - w) * s + w * c
def stats(sub, w, tau, act_at=0.8, show_at=0.15):
    t1 = t3 = ok = bad = ask = direct = 0
    for r, s, best, T in sub:
        p = combine(s, best, T, w, tau); o = np.argsort(-p)[:3]; top = [L[i] for i in o]
        t1 += top[0] == r["intent"]; t3 += r["intent"] in top
        if p[o[0]] >= act_at: direct += 1; ok += top[0] == r["intent"]; bad += top[0] != r["intent"]
        elif p[o[0]] >= show_at: ok += r["intent"] in top; ask += r["intent"] not in top
        else: ask += 1
    n = len(sub); return dict(top1=100*t1/n, top3=100*t3/n, done=100*ok/n, wrong=100*bad/n, ask=100*ask/n, direct=100*direct/n)
tune = [x for x in cache if x[0]["speaker"] == "yash"]; test = [x for x in cache if x[0]["speaker"] != "yash"]
grid = [(w, tau) for w in (0, 0.3, 0.5, 0.7) for tau in (2, 5, 10, 20)]
res = sorted(((stats(tune, w, tau)["top1"], w, tau) for w, tau in grid), reverse=True)
_, W, TAU = res[0]
print(f"tuned on yash ({len(tune)} lines): best w={W}, tau={TAU}")
out = []
for name, sub in (("test speakers (not used for tuning)", test), ("all lines", cache)):
    for lab, w in (("decoder (ideas 1-3)", 0), ("+ direct audio match (idea 7)", W)):
        st = stats(sub, w, TAU); line = f"| {name} | {lab} | {len(sub)} | {st['top1']:.1f}% | {st['top3']:.1f}% | {st['done']:.1f}% | {st['direct']:.1f}% | {st['wrong']:.1f}% | {st['ask']:.1f}% |"
        out.append(line); print(line, flush=True)
print("policy sweep (test speakers, with audio match): act_at -> done / direct / wrong")
for at in (0.4, 0.5, 0.6, 0.7, 0.8):
    st = stats(test, W, TAU, act_at=at); line = f"| act at ≥{at} | {st['done']:.1f}% | {st['direct']:.1f}% | {st['wrong']:.1f}% | {st['ask']:.1f}% |"; out.append(line); print(line)
if a.out: Path(a.out).write_text("\n".join(out) + "\n", encoding="utf-8")
for w in (1.0,):
    for tau in (2, 5, 20):
        st = stats(cache, w, tau); print(f"audio match alone tau={tau}: top1 {st['top1']:.1f}% top3 {st['top3']:.1f}%")
# how often is the right action even in the shortlist?
inlist = sum(1 for r, s, best, T in cache if r["intent"] in best); print(f"right action in the 50-sentence shortlist: {100*inlist/len(cache):.1f}%")
