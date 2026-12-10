"""Try the exported model by typing sentences, exactly as the device will run it (int8 ONNX, 1 thread).

Usage:
  python predict.py "ac thoda thanda karo" "मुझे ठंड लग रही है"
  python predict.py              # interactive: type a sentence, empty line to quit
"""
import json
import sys
import time
from pathlib import Path

import numpy as np
import onnxruntime as ort
import sentencepiece as spm

from textnorm import normalize

MODEL = Path(__file__).resolve().parent.parent / "out/model"
MAX_LEN = 32


def load():
    sp = spm.SentencePieceProcessor(model_file=str(MODEL / "vega_nlu.model"))
    so = ort.SessionOptions()
    so.intra_op_num_threads = 1
    sess = ort.InferenceSession(str(MODEL / "vega_nlu.int8.onnx"), so, providers=["CPUExecutionProvider"])
    labels = json.loads((MODEL / "labels.json").read_text(encoding="utf-8"))
    return sp, sess, labels


def classify(sp, sess, labels, text, top=3):
    ids = [sp.bos_id()] + sp.encode(normalize(text))[: MAX_LEN - 1]
    feed = {"input_ids": np.array([ids], np.int64), "attention_mask": np.ones((1, len(ids)), np.int64)}
    t0 = time.perf_counter()
    logits = sess.run(None, feed)[0][0]
    ms = (time.perf_counter() - t0) * 1000
    p = np.exp(logits - logits.max())
    p /= p.sum()
    best = np.argsort(-p)[:top]
    return [(labels[i], float(p[i])) for i in best], ms


def main():
    sp, sess, labels = load()
    texts = sys.argv[1:]
    interactive = not texts
    while True:
        if interactive:
            try:
                line = input("> ").strip()
            except EOFError:
                break
            if not line:
                break
            texts = [line]
        for t in texts:
            res, ms = classify(sp, sess, labels, t)
            print(f"{t}  ({ms:.1f} ms)")
            for name, prob in res:
                print(f"   {prob:5.1%}  {name}")
        if not interactive:
            break


if __name__ == "__main__":
    main()
