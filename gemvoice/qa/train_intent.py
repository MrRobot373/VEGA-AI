"""Train Gem's on-device intent model (gemvoice/src/main/resources/nlu/intent-model.bin).

1. gemvoice/qa/sentences.jsonl.gz: labelled sentences, {"intent", "text", "origin"} per line. "origin" ends in the group a
   sentence belongs to: paraphrases written together share one, so a group can be held out whole. "+d" marks a copy
   spelled in Hindi letters the way a Hindi speech model would write it.
2. gunzip -k gemvoice/qa/sentences.jsonl.gz
   INTENT_TRAIN=$PWD/gemvoice/qa/sentences.jsonl INTENT_OUT=$PWD/features.tsv \\
     ./gradlew :gemvoice:test --rerun --tests '*IntentModelDump*'
   (the app's own Kotlin code computes the features, so training sees exactly what the device sees)
3. python3 gemvoice/qa/train_intent.py features.tsv gemvoice/src/main/resources/nlu/intent-model.bin
   To measure instead of ship: --hold 0 (or 1, 2) leaves those groups ("lab|0", "say|0") out and scores them.

About a minute. Needs numpy and scipy (training only; the app reads the result with plain Kotlin).
"""
import argparse
import struct
import time

import numpy as np
from scipy.sparse import csr_matrix

DIM = 1 << 17
KEEP = 1_400_000            # weights kept (the rest are too small to matter)
BATCH, SMOOTH, L2 = 256, 0.97, 2e-5

a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
a.add_argument("features"); a.add_argument("model")
a.add_argument("--hold"); a.add_argument("--epochs", type=int, default=5); a.add_argument("--rate", type=float, default=15.0)
args = a.parse_args()

# In the catalogue, but never something a driver asks for: Gem's own questions, simulator controls and fixed routines.
INTERNAL = {"dialog.ask_window", "dialog.ask_door", "dialog.ask_seat", "dialog.ask_fan", "dialog.ask_temperature", "dialog.ask_cap",
            "routine.followup", "routine.relative", "routine.all_windows_ac", "routine.blue_cool"}

train, held = [], []
for line in open(args.features, encoding="utf-8"):
    p = line.rstrip("\n").split("\t")
    if len(p) < 3 or not p[2].strip() or p[0].startswith("sim.") or p[0] in INTERNAL:
        continue
    feats = sorted({int(x) % DIM for x in p[2].split()})
    if args.hold is not None and p[1].split("+")[0].endswith("|" + args.hold):
        held.append((p[0], (p[1].split("|")[0], "+d" in p[1]), feats))
    else:
        train.append((p[0], feats))
classes = sorted({c for c, _ in train})
index = {c: i for i, c in enumerate(classes)}
y = np.array([index[c] for c, _ in train])
used = np.unique(np.concatenate([f for _, f in train]))
column = np.full(DIM, -1); column[used] = np.arange(len(used))
ptr = np.cumsum([0] + [len(f) for _, f in train])
size = np.diff(ptr)
X = csr_matrix((np.repeat(1 / np.sqrt(size), size).astype(np.float32), column[np.concatenate([f for _, f in train])], ptr), shape=(len(train), len(used)))
print(len(classes), "classes,", len(train), "sentences,", len(used), "features", flush=True)

# Sparse softmax with per-weight step sizes; only the features in a batch are touched.
n = len(classes)
W = np.zeros((len(used), n), np.float32); G = np.full((len(used), n), 1e-2, np.float32)
b = np.zeros(n, np.float32); Gb = np.full(n, 1e-2, np.float32)
weight = (1 / np.sqrt(np.maximum(np.bincount(y, minlength=n), 20) / 60.0)).clip(.35, 1.6).astype(np.float32)   # big classes must not swamp small ones
rng = np.random.default_rng(1); start = time.time()
for epoch in range(args.epochs):
    order = rng.permutation(len(train)); loss = right = 0; rate = args.rate * (1 - epoch / args.epochs * .8)
    for k in range(0, len(order), BATCH):
        B = order[k:k + BATCH]; xb = X[B]; f = np.unique(xb.indices); xs = xb[:, f].astype(np.float32); yb = y[B]; row = np.arange(len(B))
        P = xs @ W[f] + b; P -= P.max(1, keepdims=True); P = np.exp(P); P /= P.sum(1, keepdims=True)
        loss -= np.log(P[row, yb] + 1e-9).sum(); right += (P.argmax(1) == yb).sum()
        P *= SMOOTH; P[row, yb] -= SMOOTH; P *= weight[yb][:, None]
        g = xs.T @ P / len(B) * 8 + L2 * W[f]; Gf = G[f] + g * g; G[f] = Gf; W[f] -= rate * g / np.sqrt(Gf)
        q = P.sum(0) / len(B) * 8; Gb += q * q; b -= rate * .3 * q / np.sqrt(Gb)
    print(f"round {epoch + 1}: loss {loss / len(order):.3f}, right on training {right / len(order):.3f}, {time.time() - start:.0f} s", flush=True)

for copy in sorted({d for _, d, _ in held}):
    score = []
    for c, d, feats in held:
        if d != copy or c not in index:
            continue
        z = W[[column[x] for x in feats if column[x] >= 0]].sum(0) / np.sqrt(max(1, len(feats))) + b
        z = np.exp(z - z.max()); z /= z.sum(); score.append((z.max(), z.argmax() == index[c]))
    s = np.array(score, float); sure = s[:, 0] >= .5
    print(f"held out, {copy[0]}, {'Hindi-letter copy' if copy[1] else 'as written'}: {len(s)} sentences, {100 * s[:, 1].mean():.1f}% right; "
          f"sure of {100 * sure.mean():.0f}%, and right on {100 * s[sure, 1].mean():.1f}% of those")

# Keep the largest weights as one byte each (format GIM2, read by IntentModel.kt).
size = np.abs(W).ravel(); least = np.partition(size, len(size) - KEEP)[len(size) - KEEP] if KEEP < len(size) else 0
scale = float(np.percentile(size[size > 0], 99.99)) / 127
full = np.zeros((DIM, n), np.int8)
full[used] = np.where(np.abs(W) >= max(least, scale * .5), np.clip(np.round(W / scale), -127, 127), 0)
row, col = np.nonzero(full)
with open(args.model, "wb") as f:
    f.write(b"GIM2" + struct.pack(">i", n))
    for c in classes:
        e = c.encode(); f.write(struct.pack(">H", len(e)) + e)
    f.write(struct.pack(">if", DIM, scale) + b.astype(">f4").tobytes() + struct.pack(">i", len(row)))
    f.write((full != 0).sum(1).astype(">u2").tobytes() + col.astype(">i2").tobytes() + full[row, col].tobytes())
print("wrote", args.model, len(row), "weights")
