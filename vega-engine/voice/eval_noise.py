"""Idea 8 evidence: how much cabin-like noise hurts. Adds low-frequency 'road' noise (brown noise) and fan-like
pink noise at a given loudness to the real recordings, then runs IndicConformer -> NLU + sound match (no second ear).
  python voice/eval_noise.py <nlu dir> <sound_pool.tsv> <rec json> <audio dir> <indic dir>"""
import json, sys, wave, random
from pathlib import Path
import numpy as np, onnxruntime as ort, sentencepiece as spm, sherpa_onnx
HERE = Path(__file__).resolve().parent; sys.path.insert(0, str(HERE)); sys.path.insert(0, str(HERE.parent / "nlu"))
from textnorm import normalize
from decoder import SoundIndex, Decoder
nlu_dir, pool_f, rec_f, audio, indic = sys.argv[1:6]
M = Path(nlu_dir); sp = spm.SentencePieceProcessor(model_file=str(M / "vega_nlu.model"))
sess = ort.InferenceSession(str(M / "vega_nlu.int8.onnx")); L = json.loads((M / "labels.json").read_text())
def nlu(t):
    ids = [sp.bos_id()] + sp.encode(normalize(t))[:31]
    lg = sess.run(None, {"input_ids": np.array([ids], np.int64), "attention_mask": np.ones((1, len(ids)), np.int64)})[0][0]
    p = np.exp(lg - lg.max()); p /= p.sum(); return p.tolist()
idx = SoundIndex().build((l.split("\t")[0], l.split("\t")[1].strip(), 1.0) for l in open(pool_f, encoding="utf-8"))
dec = Decoder(L, nlu, idx)
rec = sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=f"{indic}/model.int8.onnx", tokens=f"{indic}/tokens.txt", num_threads=1)
rows = json.load(open(rec_f)); random.seed(5); rows = random.sample(rows, 200)
def colored(n, kind, rng):
    w = rng.normal(0, 1, n)
    if kind == "road": x = np.cumsum(w); x -= np.convolve(x, np.ones(400) / 400, "same")     # brown noise, drift removed
    else:
        f = np.fft.rfft(w); f /= np.sqrt(np.arange(1, len(f) + 1)); x = np.fft.irfft(f, n)       # pink noise
    return x / (np.sqrt((x ** 2).mean()) + 1e-9)
print("| Noise | Loudness vs voice | Top 1 |\n|---|---|---|")
for kind, snr in (("none", None), ("road", 10), ("road", 5), ("road", 0), ("fan", 10), ("fan", 5)):
    ok = 0; rng = np.random.default_rng(9)
    for r in rows:
        with wave.open(f"{audio}/{r['file']}") as w: x = np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(np.float32) / 32768
        if snr is not None:
            x = x + colored(len(x), kind, rng) * np.sqrt((x ** 2).mean() / 10 ** (snr / 10))
        s = rec.create_stream(); s.accept_waveform(16000, x.astype(np.float32)); rec.decode_stream(s)
        ok += dec.decide(s.result.text).actions[0] == r["intent"]
    print(f"| {kind} | {'clean' if snr is None else f'{snr} dB'} | {100*ok/len(rows):.1f}% |", flush=True)
