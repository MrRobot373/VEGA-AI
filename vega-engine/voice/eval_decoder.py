"""Evaluate the voice decoder on the real recordings.
  python voice/eval_decoder.py --nlu <dir> --train <train.jsonl> --rec <recordings-eval-indic-all.json> [--synth <heard*.jsonl> ...]
Leave-out modes for the sound pool: 'loose' = drop the line's own sentence; 'strict' = drop its whole batch of ~20 paraphrases."""
import argparse, collections, json, random, re, sys, time
from pathlib import Path
import numpy as np, onnxruntime as ort, sentencepiece as spm
HERE = Path(__file__).resolve().parent; sys.path.insert(0, str(HERE)); sys.path.insert(0, str(HERE.parent / "nlu"))
from textnorm import normalize
from translit import to_devanagari
from decoder import SoundIndex, Decoder, Context, phonetic_key
ap = argparse.ArgumentParser(); ap.add_argument("--nlu"); ap.add_argument("--train"); ap.add_argument("--rec")
ap.add_argument("--synth", nargs="*", default=[]); ap.add_argument("--out", default=""); a = ap.parse_args()
M = Path(a.nlu); sp = spm.SentencePieceProcessor(model_file=str(M / "vega_nlu.model"))
sess = ort.InferenceSession(str(M / "vega_nlu.int8.onnx")); L = json.loads((M / "labels.json").read_text())
def nlu(t):
    ids = [sp.bos_id()] + sp.encode(normalize(t))[:31]
    lg = sess.run(None, {"input_ids": np.array([ids], np.int64), "attention_mask": np.ones((1, len(ids)), np.int64)})[0][0]
    p = np.exp(lg - lg.max()); p /= p.sum(); return p.tolist()
norm = lambda t: " ".join(re.sub(r"\d+", " ", t.lower()).split())
gen = [json.loads(l) for l in open(HERE.parent / "nlu/data/extra/generated.jsonl", encoding="utf-8")]
batch_of = {norm(r["text"]): r["batch"] for r in gen}
items, src_of, bat_of = [], collections.defaultdict(set), collections.defaultdict(set)
def add(dev, action, source, w=1.0):
    k = phonetic_key(dev)
    if not k: return
    items.append((dev, action, w)); src_of[k].add(norm(source)); bat_of[k].add(batch_of.get(norm(source)))
for l in open(a.train, encoding="utf-8"):
    r = json.loads(l)
    if "+deva" in r.get("src", ""): continue
    t = r["text"]; add(t if re.search(r"[ऀ-ॿ]", t) else to_devanagari(t, r.get("lang", "hinglish")), r["intent"], t)
n_synth = 0
for f in a.synth:
    for l in open(f, encoding="utf-8"):
        r = json.loads(l); add(r["text"], r["intent"], r["source"]); n_synth += 1
t0 = time.time(); idx = SoundIndex().build(items); print(f"sound pool: {idx.n} keys ({n_synth} from synthetic speech), built in {time.time()-t0:.0f}s", flush=True)
rows = json.load(open(a.rec))
def run(mode, second_ear=True, ctx_sim=False, owner=False, act_at=None, show_at=0.15, below=0.6, seed=1):
    dec = Decoder(L, nlu, idx, act_at=act_at, show_at=show_at, second_ear_below=below)
    rng = random.Random(seed); out = []
    for r in sorted(rows, key=lambda r: (r["speaker"], r["file"])) if owner else rows:
        pn, pb = norm(r["prompt"]), batch_of.get(norm(r["prompt"]))
        ex = (lambda k: pn in src_of[k]) if mode == "loose" else (lambda k: pn in src_of[k] or (pb is not None and pb in bat_of[k]))
        ctx = None
        if ctx_sim:   # simulated: the screen shown matches the command's area 60% of the time, otherwise a random screen
            area = {"media": "media", "volume": "media", "nav": "navigation", "hvac": "climate", "call": "phone", "msg": "phone", "contact": "phone"}.get(r["intent"].split(".")[0], "")
            ctx = Context(screen=area if rng.random() < 0.6 else rng.choice(["media", "navigation", "climate", "phone", ""]))
        d = dec.decide(r["heard"], (lambda r=r: r["whisper"]) if second_ear else None, ctx, ex)
        ok1 = d.actions[0] == r["intent"]; ok3 = r["intent"] in d.actions
        if owner and (d.kind == "ACT" and ok1 or d.kind == "SHOW_TOP3" and ok3): dec.confirm(r["heard"], r["intent"])
        out.append((r, d, ok1, ok3))
    return out
def summary(name, res):
    n = len(res); pct = lambda x: f"{100*x/n:.1f}%"
    t1 = sum(o1 for _, _, o1, _ in res); t3 = sum(o3 for _, _, _, o3 in res)
    act_ok = sum(1 for _, d, o1, _ in res if d.kind == "ACT" and o1); act_bad = sum(1 for _, d, o1, _ in res if d.kind == "ACT" and not o1)
    menu_ok = sum(1 for _, d, _, o3 in res if d.kind == "SHOW_TOP3" and o3); menu_bad = sum(1 for _, d, _, o3 in res if d.kind == "SHOW_TOP3" and not o3)
    ask = sum(1 for _, d, _, _ in res if d.kind == "ASK_AGAIN"); ear = sum(d.used_second_ear for _, d, _, _ in res)
    lang = {l: f"{100*sum(o1 for r,_,o1,_ in res if r['lang']==l)/max(1,sum(1 for r,_,_,_ in res if r['lang']==l)):.1f}%" for l in ("en", "hi", "hinglish")}
    own = [o1 for r, _, o1, _ in res if r["mode"] == "own"]
    line = (f"| {name} | {pct(t1)} | {pct(t3)} | {lang['en']} | {lang['hi']} | {lang['hinglish']} | {100*sum(own)/len(own):.1f}% | "
            f"{pct(act_ok + menu_ok)} | {pct(act_ok)} / {pct(menu_ok)} | {pct(act_bad)} | {pct(ask + menu_bad)} | {pct(ear)} |")
    print(line, flush=True); return line
hdr = ["| Setup | Top 1 | Top 3 | English | Hindi | Hinglish | Own-words (top 1) | Done right | direct / via top-3 | Wrong action | Asked again | Second ear used |",
       "|---|---|---|---|---|---|---|---|---|---|---|---|"]
print("\n".join(hdr)); lines = list(hdr)
for mode in ("loose", "strict"):
    lines.append(summary(f"{mode}: IndicConformer + NLU + sound match", run(mode, second_ear=False)))
    lines.append(summary(f"{mode}: + second ear when unsure (<0.6)", run(mode)))
    lines.append(summary(f"{mode}: + second ear always", run(mode, below=1.01)))
    lines.append(summary(f"{mode}: + second ear + owner memory", run(mode, owner=True)))
    lines.append(summary(f"{mode}: + second ear + context (simulated)", run(mode, ctx_sim=True)))
if a.out: Path(a.out).write_text("\n".join(lines) + "\n", encoding="utf-8")
