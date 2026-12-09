"""Train Gem's on-device intent model (gemvoice/src/main/resources/nlu/intent-model.bin).

1. Labelled sentences, one JSON object per line: {"intent": "...", "text": "..."} (generated paraphrases plus the
   catalogue's own examples, which the dump adds automatically).
2. ./gradlew :gemvoice:test --tests '*IntentModelDump*' -Dintent.train=sentences.jsonl -Dintent.out=features.tsv
   (the app's own Kotlin code computes the features, so training sees exactly what the device sees)
3. python3 gemvoice/qa/train_intent.py features.tsv gemvoice/src/main/resources/nlu/intent-model.bin

Needs numpy, scipy and scikit-learn (training only; the app reads the result with plain Kotlin).
"""
import struct, sys, random, collections
import numpy as np
from scipy.sparse import csr_matrix
from sklearn.linear_model import LogisticRegression

DIM = 1 << 17
src, dst = sys.argv[1], sys.argv[2]
C = float(sys.argv[3]) if len(sys.argv) > 3 else 8.0
rows = []
for line in open(src, encoding="utf-8"):
    p = line.rstrip("\n").split("\t")
    if len(p) < 3 or not p[2].strip(): continue
    feats = sorted({int(x) % DIM for x in p[2].split()})
    rows.append((p[0], p[1], feats, p[3] if len(p) > 3 else ""))
classes = sorted({r[0] for r in rows})
ci = {c: i for i, c in enumerate(classes)}
random.seed(7)
gen = [r for r in rows if r[1] != "cat"]
random.shuffle(gen)
val = gen[: len(gen) // 10] if "--final" not in sys.argv else []
valset = set(id(r) for r in val)
train = [r for r in rows if id(r) not in valset]

def mat(rs):
    ind, ptr, dat = [], [0], []
    for r in rs:
        v = 1.0 / np.sqrt(max(1, len(r[2])))
        ind += r[2]; dat += [v] * len(r[2]); ptr.append(len(ind))
    return csr_matrix((np.array(dat, dtype=np.float32), np.array(ind), np.array(ptr)), shape=(len(rs), DIM))

X, y = mat(train), np.array([ci[r[0]] for r in train])
print(f"{len(classes)} classes, {len(train)} train, {len(val)} val", flush=True)
m = LogisticRegression(C=C, max_iter=60, solver="saga", tol=1e-3)
m.fit(X, y)
W = m.coef_.astype(np.float32)          # classes x DIM
b = m.intercept_.astype(np.float32)
if val:
    P = m.predict(mat(val))
    acc = (P == np.array([ci[r[0]] for r in val])).mean()
    print(f"validation accuracy {acc:.3f}")
    errs = collections.Counter((r[0], classes[p]) for r, p in zip(val, P) if classes[p] != r[0])
    for (a, bb), n in errs.most_common(25): print(f"  {n:3d}  {a} -> {bb}")
# prune small weights, quantise to int8
flat = np.abs(W).ravel()
keep = min(len(flat), int(sys.argv[4]) if len(sys.argv) > 4 and sys.argv[4].isdigit() else 2_500_000)
thr = np.partition(flat, len(flat) - keep)[len(flat) - keep] if keep < len(flat) else 0.0
scale = float(np.abs(W).max()) / 127.0
Q = np.where(np.abs(W) >= max(thr, scale * 0.5), np.clip(np.round(W / scale), -127, 127), 0).astype(np.int8)
nnz = int((Q != 0).sum())
print(f"kept {nnz} weights, threshold {thr:.4f}, scale {scale:.5f}")
QT = Q.T  # DIM x classes
counts = (QT != 0).sum(axis=1).astype(">u2")
nzr, nzc = np.nonzero(QT)          # row-major: grouped by feature
with open(dst, "wb") as f:
    f.write(b"GIM2"); f.write(struct.pack(">i", len(classes)))
    for c in classes:
        e = c.encode("utf-8"); f.write(struct.pack(">H", len(e))); f.write(e)
    f.write(struct.pack(">i", DIM)); f.write(struct.pack(">f", scale))
    f.write(np.asarray(b, dtype=">f4").tobytes()); f.write(struct.pack(">i", nnz))
    f.write(counts.tobytes())
    f.write(nzc.astype(">i2").tobytes())
    f.write(QT[nzr, nzc].astype(np.int8).tobytes())
print("wrote", dst)
