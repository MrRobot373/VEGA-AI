"""Out-of-the-box test: NLU + phonetic nearest-sentence match, two recognisers, and an act / show-top-3 / ask-again policy.
  python eval/ideas_knn_policy.py <nlu model dir> <train.jsonl with Devanagari copies> <recordings-eval-indic-all.json>"""
import json, sys, re, collections
from pathlib import Path
from pathlib import Path
import numpy as np, onnxruntime as ort, sentencepiece as spm
sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
from textnorm import normalize
from translit import to_devanagari
from sklearn.feature_extraction.text import TfidfVectorizer
M = Path(sys.argv[1]); sp = spm.SentencePieceProcessor(model_file=str(M/"vega_nlu.model"))
s = ort.InferenceSession(str(M/"vega_nlu.int8.onnx")); L = json.loads((M/"labels.json").read_text())
def nlu(t):
    ids = [sp.bos_id()] + sp.encode(normalize(t))[:31]
    lg = s.run(None, {"input_ids": np.array([ids], np.int64), "attention_mask": np.ones((1, len(ids)), np.int64)})[0][0]
    p = np.exp(lg - lg.max()); p /= p.sum(); return p
# phonetic key: fold spellings a recogniser varies on
FOLD = [("़", ""), ("ँ", "ं"), ("ी", "ि"), ("ू", "ु"), ("ै", "े"), ("ौ", "ो"), ("ॉ", "ो"), ("्", ""), ("ई", "इ"), ("ऊ", "उ"), ("ढ", "ड"), ("ध", "द"), ("ठ", "ट"), ("थ", "त"), ("भ", "ब"), ("घ", "ग"), ("ख", "क"), ("छ", "च"), ("झ", "ज"), ("फ", "प"), ("व", "ब"), ("श", "स"), ("ष", "स"), ("ण", "न"), ("ं", "न")]
def key(t):
    t = to_devanagari(t) if not re.search(r"[ऀ-ॿ]", t) else t
    for a, b in FOLD: t = t.replace(a, b)
    return re.sub(r"[^ऀ-ॿ ]", "", t)
train = [json.loads(l) for l in open(sys.argv[2], encoding="utf-8")]
cand = {}
for r in train: cand.setdefault(key(r["text"]), collections.Counter())[r["intent"]] += 1
keys = list(cand); labs = [cand[k].most_common(1)[0][0] for k in keys]
vec = TfidfVectorizer(analyzer="char_wb", ngram_range=(2, 4), sublinear_tf=True).fit(keys); X = vec.transform(keys)
rows = json.load(open(sys.argv[3]))
li = {l: i for i, l in enumerate(L)}
res = []
for r in rows:
    q = key(r["heard"]); banned = {key(r["prompt"])}            # leave-one-out: never match the line's own training sentence
    sim = (X @ vec.transform([q]).T).toarray().ravel()
    top = np.argsort(-sim)[:25]; knn = np.zeros(len(L))
    for i in top[:10]:
        if keys[i] in banned: continue
        knn[li[labs[i]]] += sim[i] ** 4
    if knn.sum(): knn /= knn.sum()
    p = nlu(r["heard"]); comb = 0.5 * p + 0.5 * knn if knn.sum() else p
    res.append((r, p, comb))
def score(name, idx):
    for l in ("en", "hi", "hinglish", None):
        S = [x for x in res if l is None or x[0]["lang"] == l]
        top1 = sum(L[int(np.argmax(x[idx]))] == x[0]["intent"] for x in S) / len(S)
        top3 = sum(x[0]["intent"] in [L[i] for i in np.argsort(-x[idx])[:3]] for x in S) / len(S)
        print(f"  {name:14} {l or 'ALL':9} top1 {100*top1:5.1f}%  top3 {100*top3:5.1f}%")
score("NLU only", 1); score("NLU + kNN", 2)
# Dialogue policy: act if confident, else show the top 3 on screen (driver taps or says 1/2/3), else 'say again'
for idx, name in ((1, "NLU only"), (2, "NLU + kNN")):
    for t in (0.6, 0.8, 0.9):
        act_ok = act_bad = menu_ok = fail = 0
        for x in res:
            v = x[idx]; b = int(np.argmax(v)); want = x[0]["intent"]
            if v[b] >= t: act_ok += L[b] == want; act_bad += L[b] != want
            elif want in [L[i] for i in np.argsort(-v)[:3]]: menu_ok += 1
            else: fail += 1
        n = len(res); print(f"  policy {name:10} t={t}: done right {100*(act_ok+menu_ok)/n:.1f}% (direct {100*act_ok/n:.1f}%, via menu {100*menu_ok/n:.1f}%) | wrong action {100*act_bad/n:.1f}% | ask again {100*fail/n:.1f}%")
print("---- both recognisers, and own-words lines")
res2 = []
for (r, p, comb) in res:
    q = key(r["whisper"]); banned = {key(r["prompt"])}
    sim = (X @ vec.transform([q]).T).toarray().ravel(); knn = np.zeros(len(L))
    for i in np.argsort(-sim)[:10]:
        if keys[i] in banned: continue
        knn[li[labs[i]]] += sim[i] ** 4
    if knn.sum(): knn /= knn.sum()
    pw = nlu(r["whisper"]); cw = 0.5 * pw + 0.5 * knn if knn.sum() else pw
    res2.append((r, comb, 0.5 * comb + 0.5 * cw))
for sub, f in (("all lines", lambda r: True), ("own-words", lambda r: r["mode"] == "own"), ("read", lambda r: r["mode"] == "read")):
    for idx, name in ((1, "Indic+kNN"), (2, "Indic+Whisper+kNN")):
        S = [x for x in res2 if f(x[0])]
        for l in ("en", "hi", "hinglish", None):
            T = [x for x in S if l is None or x[0]["lang"] == l]
            if not T: continue
            t1 = sum(L[int(np.argmax(x[idx]))] == x[0]["intent"] for x in T) / len(T)
            t3 = sum(x[0]["intent"] in [L[i] for i in np.argsort(-x[idx])[:3]] for x in T) / len(T)
            print(f"  {sub:10} {name:18} {l or 'ALL':9} n={len(T):3}  top1 {100*t1:5.1f}%  top3 {100*t3:5.1f}%")
