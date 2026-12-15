"""Compare NLU models on the same recorded speech (IndicConformer and Whisper transcripts) and on typed text.
  python eval/compare_nlu.py <indic_all.json> <modelA> <modelB> ..."""
import json, sys
from pathlib import Path
import numpy as np, onnxruntime as ort, sentencepiece as spm
HERE = Path(__file__).resolve().parent; sys.path.insert(0, str(HERE.parent))
from textnorm import normalize
rows = json.load(open(sys.argv[1]))
tests = [l.rstrip("\n").split("\t") for l in open(HERE.parent / "data/eval/real_life.tsv", encoding="utf-8") if "\t" in l and not l.startswith("#")]
def load(m):
    M = Path(m); sp = spm.SentencePieceProcessor(model_file=str(M / "vega_nlu.model"))
    s = ort.InferenceSession(str(M / "vega_nlu.int8.onnx")); L = json.loads((M / "labels.json").read_text())
    def f(t):
        ids = [sp.bos_id()] + sp.encode(normalize(t))[:31]
        lg = s.run(None, {"input_ids": np.array([ids], np.int64), "attention_mask": np.ones((1, len(ids)), np.int64)})[0][0]
        p = np.exp(lg - lg.max()); p /= p.sum(); return L[int(p.argmax())], float(p.max())
    return f
pct = lambda a: f"{100*sum(a)/len(a):.1f}%" if a else "-"
print("| Model | Source | Lines | All | English | Hindi | Hinglish | Own-words lines only | Right when ≥0.7 | Acted on |")
print("|---|---|---|---|---|---|---|---|---|---|")
for m in sys.argv[2:]:
    f = load(m)
    for src, key in (("typed", "prompt"), ("Whisper small", "whisper"), ("IndicConformer", "heard")):
        res = [(r, *f(r[key])) for r in rows]
        ok = lambda s: [g == r["intent"] for r, g, c in s]
        sure = [(r, g, c) for r, g, c in res if c >= .7]
        by = lambda l: ok([x for x in res if x[0]["lang"] == l])
        print(f"| {Path(m).name} | {src} | {len(res)} | {pct(ok(res))} | {pct(by('en'))} | {pct(by('hi'))} | {pct(by('hinglish'))} | {pct(ok([x for x in res if x[0]['mode']=='own']))} | {pct(ok(sure))} | {100*len(sure)/len(res):.1f}% |")
    rl = [f(t)[0] in i.split("|") for t, i in ((x[0], x[1]) for x in tests)]
    print(f"| {Path(m).name} | real_life.tsv typed | {len(rl)} | {pct(rl)} | | | | | | |")
