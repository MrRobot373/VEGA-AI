"""Teach Gem's commands to a small multilingual text encoder (gemvoice/src/main/resources/nlu/encoder.bin).

The starting point is multilingual-e5-small (MIT licence): a language model that already knows how English, Hindi and
Hinglish words relate. Only its first layers and the word pieces those languages need are kept, so it stays small enough
to run on the head unit in plain Kotlin (Encoder.kt).

1. pip install torch transformers wordfreq   (training only)
2. fetch config.json, tokenizer.json and model.safetensors of intfloat/multilingual-e5-small into a folder
3. the features file of train_intent.py step 2 (its last column holds the sentences)
4. python3 gemvoice/qa/train_encoder.py features.tsv e5-folder gemvoice/src/main/resources/nlu/encoder.bin
   --hold 0 (or 1, 2) leaves those groups out and scores them instead of using them.

About 15 minutes on four cores.
"""
import argparse
import collections
import json
import math
import os
import re
import struct
import time

import numpy as np
import torch

a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
a.add_argument("features"); a.add_argument("base"); a.add_argument("out")
a.add_argument("--hold"); a.add_argument("--layers", type=int, default=4); a.add_argument("--epochs", type=float, default=4)
a.add_argument("--batch", type=int, default=96); a.add_argument("--probs", help="also write the held-out probabilities here (.npz)")
a.add_argument("--pieces", default="", help="reuse a piece list written by an earlier run")
args = a.parse_args()
torch.manual_seed(1); rng = np.random.default_rng(1)
POSITIONS = 40

INTERNAL = {"dialog.ask_window", "dialog.ask_door", "dialog.ask_seat", "dialog.ask_fan", "dialog.ask_temperature", "dialog.ask_cap",
            "routine.followup", "routine.relative", "routine.all_windows_ac", "routine.blue_cool"}


def clean(t):
    """The same as Encoder.clean."""
    t = t.lower().replace("\u2019", "'").replace("\u2018", "'")
    return re.sub(r"[^a-z0-9'\u0900-\u0963\u0966-\u097f]+", " ", t).strip()


train, held = [], []
for line in open(args.features, encoding="utf-8"):
    p = line.rstrip("\n").split("\t")
    if len(p) < 4 or p[0].startswith("sim.") or p[0] in INTERNAL or not clean(p[3]):
        continue
    (held if args.hold is not None and p[1].split("+")[0].endswith("|" + args.hold) else train).append((p[0], p[1], clean(p[3])))
classes = sorted({c for c, _, _ in train}); index = {c: i for i, c in enumerate(classes)}
held = [r for r in held if r[0] in index]

# ---------------------------------------------------------------- word pieces: what English, Hindi and Hinglish need
vocab = json.load(open(os.path.join(args.base, "tokenizer.json"), encoding="utf-8"))["model"]["vocab"]
usable = re.compile(r"^\u2581?[a-z0-9'\u0900-\u097f]*$")
every = {p: (s, i) for i, (p, s) in enumerate(vocab) if i > 3 and usable.match(p)}
longest = max(map(len, every))


def split(word, pieces):
    """The best-scoring way to write a word with [pieces] (SentencePiece unigram, as in Encoder.split)."""
    x = "\u2581" + word; n = len(x); best = [0.0] + [-1e18] * n; back = [None] * (n + 1)
    for i in range(n):
        if best[i] <= -1e17:
            continue
        for j in range(i + 1, min(n, i + longest) + 1):
            k = pieces.get(x[i:j])
            if k is not None and best[i] + k[0] > best[j]:
                best[j] = best[i] + k[0]; back[j] = (i, x[i:j])
        if best[i] - 100 > best[i + 1]:
            best[i + 1] = best[i] - 100; back[i + 1] = (i, None)
    out = []; j = n
    while j:
        i, p = back[j]
        if p is not None:
            out.append(p)
        j = i
    return out[::-1]


if args.pieces and os.path.exists(args.pieces):
    keep = [l.rstrip("\n") for l in open(args.pieces, encoding="utf-8")]
else:
    from wordfreq import top_n_list
    words = {w for _, _, t in train + held for w in t.split()} | {w for w in top_n_list("en", 60000) + top_n_list("hi", 30000) if clean(w) == w}
    keep = {p for w in words for p in split(w, every)} | {p for p in every if len(p) == 1 or len(p) == 2 and p[0] == "\u2581"}
    keep = sorted(keep, key=lambda p: every[p][1])
    if args.pieces:
        open(args.pieces, "w", encoding="utf-8").write("\n".join(keep) + "\n")
pieces = {p: (every[p][0], n) for n, p in enumerate(keep)}
START, END, PAD = len(keep), len(keep) + 1, len(keep) + 2
memo = {}


def ids(text):
    out = [START]
    for w in text.split():
        if w not in memo:
            memo[w] = [pieces[p][1] for p in split(w, pieces)]
        out += memo[w]
    return out[:POSITIONS - 1] + [END]


A = [ids(t) for _, _, t in train]; B = [ids(t) for _, _, t in held]

# ---------------------------------------------------------------- the network
from transformers import AutoModel  # noqa: E402

m = AutoModel.from_pretrained(args.base, add_pooling_layer=False)
old = [every[p][1] for p in keep] + [0, 2, 1]
m.embeddings.word_embeddings = torch.nn.Embedding.from_pretrained(m.embeddings.word_embeddings.weight.data[old], freeze=False, padding_idx=PAD)
m.encoder.layer = m.encoder.layer[:args.layers]
H = m.config.hidden_size; head = torch.nn.Linear(H, len(classes)); drop = torch.nn.Dropout(.1)
y = np.array([index[c] for c, _, _ in train])
weight = torch.tensor((1 / np.sqrt(np.maximum(np.bincount(y, minlength=len(classes)), 20) / 60.0)).clip(.35, 1.6), dtype=torch.float32)
print(len(train), "sentences,", len(held), "held out,", len(classes), "classes,", len(keep), "pieces", flush=True)


def batches(S, size, mix):
    order = rng.permutation(len(S)) if mix else np.arange(len(S)); out = []
    for k in range(0, len(order), size * 30):
        near = sorted(order[k:k + size * 30], key=lambda i: len(S[i])); out += [near[j:j + size] for j in range(0, len(near), size)]
    return [out[i] for i in rng.permutation(len(out))] if mix else out


def forward(S, b):
    n = max(len(S[i]) for i in b); x = torch.full((len(b), n), PAD); mask = torch.zeros((len(b), n))
    for r, i in enumerate(b):
        x[r, :len(S[i])] = torch.tensor(S[i]); mask[r, :len(S[i])] = 1
    h = m(input_ids=x, attention_mask=mask, position_ids=torch.arange(2, n + 2).expand(len(b), n)).last_hidden_state
    return head(drop((h * mask[..., None]).sum(1) / mask.sum(1, keepdim=True)))


steps = int(args.epochs * math.ceil(len(train) / args.batch))
opt = torch.optim.AdamW([{"params": m.parameters(), "lr": 2e-4}, {"params": head.parameters(), "lr": 3e-3}], weight_decay=.01)
rate = torch.optim.lr_scheduler.LambdaLR(opt, lambda s: min(1, (s + 1) / (.06 * steps)) * max(.02, 1 - s / steps))
loss_of = torch.nn.CrossEntropyLoss(weight=weight, label_smoothing=.05); start = time.time(); s = 0; mean = 0
m.train()
while s < steps:
    for b in batches(A, args.batch, True):
        if s >= steps:
            break
        with torch.autocast("cpu", torch.bfloat16):
            z = forward(A, b)
        loss = loss_of(z.float(), torch.tensor(y[b])); loss.backward()
        torch.nn.utils.clip_grad_norm_(list(m.parameters()) + list(head.parameters()), 1.0)
        opt.step(); rate.step(); opt.zero_grad(); s += 1; mean = loss.item() if s == 1 else .98 * mean + .02 * loss.item()
        if s % 250 == 0:
            print(f"step {s}/{steps}: loss {mean:.3f}, {time.time() - start:.0f} s", flush=True)

# ---------------------------------------------------------------- one byte per weight, one scale per row
m.eval(); head.eval(); parts = []


def small(w):
    s = np.maximum(np.abs(w).max(1), 1e-9) / 127
    return s.astype(np.float32), np.clip(np.round(w / s[:, None]), -127, 127).astype(np.int8)


def matrix(w):
    s, q = small(w); parts.append(s.astype(">f4").tobytes() + q.tobytes()); return q * s[:, None]


with torch.no_grad():
    def dense(l):
        l.weight.copy_(torch.tensor(matrix(l.weight.numpy().T).T)); parts.append(l.bias.numpy().astype(">f4").tobytes())   # one row per input

    def norm(l):
        parts.append(l.weight.numpy().astype(">f4").tobytes() + l.bias.numpy().astype(">f4").tobytes())

    e = m.embeddings; ww = e.word_embeddings.weight; ww[:PAD].copy_(torch.tensor(matrix(ww[:PAD].numpy())))
    place = e.position_embeddings.weight; place[2:POSITIONS + 2].copy_(torch.tensor(matrix((place[2:POSITIONS + 2] + e.token_type_embeddings.weight[0]).numpy()) - e.token_type_embeddings.weight[0].numpy()))
    norm(e.LayerNorm)
    for l in m.encoder.layer:
        for d in (l.attention.self.query, l.attention.self.key, l.attention.self.value, l.attention.output.dense):
            dense(d)
        norm(l.attention.output.LayerNorm); dense(l.intermediate.dense); dense(l.output.dense); norm(l.output.LayerNorm)
    dense(head)
name = lambda t: struct.pack(">H", len(t.encode())) + t.encode()
with open(args.out, "wb") as f:
    f.write(b"GEN1" + struct.pack(">7i", args.layers, H, m.config.num_attention_heads, m.config.intermediate_size, len(keep), POSITIONS, len(classes)))
    f.write(b"".join(map(name, classes)) + b"".join(name(p) + struct.pack(">f", every[p][0]) for p in keep) + b"".join(parts))
print("wrote", args.out, os.path.getsize(args.out), "bytes", flush=True)

if held:   # scored with the stored (one-byte) weights
    P = np.zeros((len(B), len(classes)), np.float32)
    with torch.no_grad(), torch.autocast("cpu", torch.bfloat16):
        for b in batches(B, 256, False):
            P[b] = forward(B, b).float().softmax(-1).numpy()
    top, sure = P.argmax(1), P.max(1) >= .5
    for g in sorted({o for _, o, _ in held}):
        I = [i for i, r in enumerate(held) if r[1] == g]; ok = np.array([classes[top[i]] == held[i][0] for i in I]); u = sure[I]
        print(f"held out {g}: {len(I)} sentences, {100 * ok.mean():.1f}% right; sure of {100 * u.mean():.0f}%, and right on {100 * ok[u].mean():.1f}% of those")
    if args.probs:
        np.savez_compressed(args.probs, p=P.astype(np.float16), classes=np.array(classes), want=np.array([r[0] for r in held]), group=np.array([r[1] for r in held]), text=np.array([r[2] for r in held]))
