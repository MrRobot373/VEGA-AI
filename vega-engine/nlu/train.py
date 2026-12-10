"""Train the Vega intent model, export it to ONNX (int8) and test it.

Model: SentencePiece tokenizer + small transformer encoder + mean pooling + intent head.
About 3M parameters; the int8 ONNX file is a few MB and runs in milliseconds on one Cortex-A73 core.

Usage:
  python build_dataset.py
  python train.py                      # writes out/model/
  python train.py --epochs 40 --dim 256 --layers 4
"""
import argparse
import json
import math
import random
import time
from pathlib import Path

import numpy as np
import sentencepiece as spm
import torch
import torch.nn as nn

HERE = Path(__file__).resolve().parent
MAX_LEN = 32  # tokens; driver commands are short. The device must cut at the same length.


def read(path):
    return [json.loads(l) for l in Path(path).read_text(encoding="utf-8").splitlines() if l.strip()]


class Block(nn.Module):
    """Pre-norm transformer block written out by hand: plain MatMul/Softmax ops that export to ONNX
    with any sentence length, and that are easy to re-implement in C++ if ever needed."""

    def __init__(self, dim, heads):
        super().__init__()
        self.heads = heads
        self.ln1 = nn.LayerNorm(dim)
        self.qkv = nn.Linear(dim, dim * 3)
        self.proj = nn.Linear(dim, dim)
        self.ln2 = nn.LayerNorm(dim)
        self.ff = nn.Sequential(nn.Linear(dim, dim * 3), nn.GELU(), nn.Linear(dim * 3, dim))
        self.drop = nn.Dropout(0.1)

    def forward(self, x, bias):
        # x: [B, T, D]; bias: [B, 1, 1, T], 0 for real tokens and -1e4 for padding.
        B, T, D = x.shape
        hd = D // self.heads
        q, k, v = self.qkv(self.ln1(x)).reshape(B, T, 3, self.heads, hd).permute(2, 0, 3, 1, 4)
        att = torch.softmax(q @ k.transpose(-1, -2) / math.sqrt(hd) + bias, dim=-1)
        y = (self.drop(att) @ v).transpose(1, 2).reshape(B, T, D)
        x = x + self.drop(self.proj(y))
        return x + self.drop(self.ff(self.ln2(x)))


class IntentModel(nn.Module):
    def __init__(self, vocab, n_labels, dim, layers, heads):
        super().__init__()
        self.tok = nn.Embedding(vocab, dim, padding_idx=0)
        self.pos = nn.Embedding(MAX_LEN, dim)
        self.blocks = nn.ModuleList(Block(dim, heads) for _ in range(layers))
        self.norm = nn.LayerNorm(dim)
        self.head = nn.Linear(dim, n_labels)

    def forward(self, ids, mask):
        # ids, mask: [batch, T] int64; mask is 1 for real tokens, 0 for padding.
        pos = torch.arange(ids.shape[1], device=ids.device).unsqueeze(0)
        x = self.tok(ids) + self.pos(pos)
        bias = (1.0 - mask.to(x.dtype))[:, None, None, :] * -1e4
        for b in self.blocks:
            x = b(x, bias)
        m = mask.unsqueeze(-1).to(x.dtype)
        x = (self.norm(x) * m).sum(1) / m.sum(1).clamp(min=1.0)
        return self.head(x)


def encode(sp, texts):
    ids = [[sp.bos_id()] + sp.encode(t)[: MAX_LEN - 1] for t in texts]
    T = max(len(i) for i in ids)
    arr = np.zeros((len(ids), T), np.int64)
    mask = np.zeros((len(ids), T), np.int64)
    for k, i in enumerate(ids):
        arr[k, : len(i)] = i
        mask[k, : len(i)] = 1
    return torch.from_numpy(arr), torch.from_numpy(mask)


def evaluate(predict, rows, labels, title):
    """predict(texts) -> probabilities [n, labels]. Returns a markdown report and accuracy."""
    probs = predict([r["text"] for r in rows])
    pred = probs.argmax(1)
    conf = probs.max(1)
    gold = np.array([labels.index(r["intent"]) for r in rows])
    ok = pred == gold
    lines = [f"### {title}", "", f"Accuracy: **{ok.mean():.1%}** ({ok.sum()}/{len(rows)})", ""]
    lines.append("| Language | Accuracy | Count |")
    lines.append("|---|---|---|")
    for lang in sorted({r["lang"] for r in rows}):
        sel = np.array([r["lang"] == lang for r in rows])
        lines.append(f"| {lang} | {ok[sel].mean():.1%} | {sel.sum()} |")
    lines += ["", "If the app acts only above a confidence and asks \"Did you mean…?\" below it:", "",
              "| Confidence ≥ | Acted on | Correct when acted |", "|---|---|---|"]
    for th in (0.3, 0.5, 0.7, 0.9):
        sel = conf >= th
        acc = ok[sel].mean() if sel.any() else float("nan")
        lines.append(f"| {th} | {sel.mean():.1%} | {acc:.1%} |")
    none = labels.index("none") if "none" in labels else -1
    if none >= 0:
        is_none = gold == none
        said_none = pred == none
        lines += ["", f"Not-a-command sentences recognised as such: {(said_none & is_none).sum()}/{is_none.sum()}; "
                      f"commands wrongly called not-a-command: {(said_none & ~is_none).sum()}"]
    misses = [(r["text"], r["intent"], labels[p], c) for r, p, c, o in zip(rows, pred, conf, ok) if not o]
    if misses:
        lines += ["", "<details><summary>Misses</summary>", "", "| Said | Expected | Model | Conf |", "|---|---|---|---|"]
        lines += [f"| {t} | {g} | {p} | {c:.2f} |" for t, g, p, c in misses]
        lines += ["", "</details>"]
    return "\n".join(lines), ok.mean()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--data", default=str(HERE.parent / "out/dataset"))
    ap.add_argument("--out", default=str(HERE.parent / "out/model"))
    ap.add_argument("--vocab", type=int, default=1000, help="upper limit; smaller if the text is small")
    ap.add_argument("--dim", type=int, default=192)
    ap.add_argument("--layers", type=int, default=4)
    ap.add_argument("--heads", type=int, default=4)
    ap.add_argument("--epochs", type=int, default=30)
    ap.add_argument("--batch", type=int, default=64)
    ap.add_argument("--lr", type=float, default=6e-4)
    ap.add_argument("--seed", type=int, default=7)
    args = ap.parse_args()
    random.seed(args.seed)
    np.random.seed(args.seed)
    torch.manual_seed(args.seed)

    data, out = Path(args.data), Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    train, val, test = (read(data / f"{n}.jsonl") for n in ("train", "val", "test"))
    labels = json.loads((data / "labels.json").read_text(encoding="utf-8"))

    # Tokenizer: trained on training text only, covering both scripts fully.
    corpus = out / "spm_corpus.txt"
    corpus.write_text("\n".join(r["text"] for r in train), encoding="utf-8")
    spm.SentencePieceTrainer.train(input=str(corpus), model_prefix=str(out / "vega_nlu"),
                                   vocab_size=args.vocab, model_type="unigram", character_coverage=1.0,
                                   pad_id=0, unk_id=1, bos_id=2, eos_id=-1, hard_vocab_limit=False,
                                   minloglevel=2)
    corpus.unlink()
    sp = spm.SentencePieceProcessor(model_file=str(out / "vega_nlu.model"))

    model = IntentModel(sp.get_piece_size(), len(labels), args.dim, args.layers, args.heads)
    n_params = sum(p.numel() for p in model.parameters())
    print(f"model: {n_params / 1e6:.2f}M parameters, {len(labels)} intents, {len(train)} training sentences")

    opt = torch.optim.AdamW(model.parameters(), lr=args.lr, weight_decay=0.01)
    steps = args.epochs * math.ceil(len(train) / args.batch)
    sched = torch.optim.lr_scheduler.OneCycleLR(opt, max_lr=args.lr, total_steps=steps, pct_start=0.1)
    loss_fn = nn.CrossEntropyLoss(label_smoothing=0.1)
    y_all = torch.tensor([labels.index(r["intent"]) for r in train])

    def torch_predict(texts):
        model.eval()
        with torch.no_grad():
            res = []
            for i in range(0, len(texts), 256):
                ids, mask = encode(sp, texts[i:i + 256])
                res.append(torch.softmax(model(ids, mask), -1).numpy())
        return np.concatenate(res)

    best, best_state = -1.0, None
    for epoch in range(args.epochs):
        model.train()
        order = np.random.permutation(len(train))
        t0, total = time.time(), 0.0
        for i in range(0, len(order), args.batch):
            idx = order[i:i + args.batch]
            ids, mask = encode(sp, [train[j]["text"] for j in idx])
            loss = loss_fn(model(ids, mask), y_all[idx])
            opt.zero_grad()
            loss.backward()
            nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            opt.step()
            sched.step()
            total += loss.item() * len(idx)
        probs = torch_predict([r["text"] for r in val])
        acc = (probs.argmax(1) == np.array([labels.index(r["intent"]) for r in val])).mean()
        print(f"epoch {epoch + 1:2d}  loss {total / len(train):.3f}  val {acc:.1%}  ({time.time() - t0:.0f}s)")
        if acc > best:
            best, best_state = acc, {k: v.clone() for k, v in model.state_dict().items()}
    model.load_state_dict(best_state)
    model.eval()
    torch.save({"state": best_state, "args": vars(args), "labels": labels}, out / "vega_nlu.pt")

    # Export to ONNX: inputs input_ids [1, T] and attention_mask [1, T] (int64), output logits [1, labels].
    fp32 = out / "vega_nlu.fp32.onnx"
    ids, mask = encode(sp, ["ac chalu karo"])
    torch.onnx.export(model, (ids, mask), str(fp32), input_names=["input_ids", "attention_mask"],
                      output_names=["logits"], opset_version=17, dynamo=False,
                      dynamic_axes={"input_ids": {0: "batch", 1: "tokens"},
                                    "attention_mask": {0: "batch", 1: "tokens"}, "logits": {0: "batch"}})
    from onnxruntime.quantization import QuantType, quantize_dynamic
    int8 = out / "vega_nlu.int8.onnx"
    quantize_dynamic(str(fp32), str(int8), weight_type=QuantType.QInt8)
    (out / "labels.json").write_text(json.dumps(labels, ensure_ascii=False, indent=1), encoding="utf-8")

    # Test the exported int8 file, one sentence at a time, the way the device will run it.
    import onnxruntime as ort
    so = ort.SessionOptions()
    so.intra_op_num_threads = 1
    sess = ort.InferenceSession(str(int8), so, providers=["CPUExecutionProvider"])

    times = []

    def onnx_predict(texts):
        res = []
        for t in texts:
            i, m = encode(sp, [t])
            t0 = time.perf_counter()
            logits = sess.run(None, {"input_ids": i.numpy(), "attention_mask": m.numpy()})[0]
            times.append(time.perf_counter() - t0)
            e = np.exp(logits - logits.max(-1, keepdims=True))
            res.append(e / e.sum(-1, keepdims=True))
        return np.concatenate(res)

    report_torch, acc_torch = evaluate(torch_predict, test, labels, "Test set, PyTorch model")
    report_onnx, acc_onnx = evaluate(onnx_predict, test, labels, "Test set, int8 ONNX model (what ships)")
    sizes = {p.name: p.stat().st_size for p in (int8, out / "vega_nlu.model")}
    header = [
        "# Vega NLU model report", "",
        f"- Parameters: {n_params / 1e6:.2f}M; intents: {len(labels)}; training sentences: {len(train)}",
        f"- Files: " + ", ".join(f"`{k}` {v / 1e6:.1f} MB" for k, v in sizes.items()),
        f"- Best validation accuracy: {best:.1%}",
        f"- int8 ONNX time per sentence on this PC, 1 thread: median {np.median(times) * 1000:.2f} ms "
        "(measure again on the GT6)",
        f"- Training settings: `{json.dumps(vars(args))}`", "",
        "The test sentences are human-written catalogue phrases the model never saw, not augmented copies.", "",
    ]
    (out / "report.md").write_text("\n".join(header) + report_onnx + "\n\n" + report_torch + "\n", encoding="utf-8")
    fp32.unlink()
    print(f"test accuracy: PyTorch {acc_torch:.1%}, int8 ONNX {acc_onnx:.1%}; report: {out / 'report.md'}")


if __name__ == "__main__":
    main()
