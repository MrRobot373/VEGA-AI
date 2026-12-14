"""English speech models on the 342 English recorded lines -> NLU. Reports speech-recognition word errors and NLU accuracy.
  python eval/score_english.py <recordings-eval.json> <audio_root> <models_dir> <out.json>"""
import json, sys, time, wave, re
from pathlib import Path
import numpy as np, onnxruntime as ort, sentencepiece as spm, sherpa_onnx, jiwer
HERE = Path(__file__).resolve().parent; sys.path.insert(0, str(HERE.parent))
from textnorm import normalize
rows = [r for r in json.load(open(sys.argv[1])) if r["lang"] == "en"]; root = Path(sys.argv[2]); md = Path(sys.argv[3])
M = HERE.parent.parent / "models/nlu-v2"; sp = spm.SentencePieceProcessor(model_file=str(M / "vega_nlu.model"))
sess = ort.InferenceSession(str(M / "vega_nlu.int8.onnx")); labels = json.loads((M / "labels.json").read_text(encoding="utf-8"))
def nlu(t):
    ids = [sp.bos_id()] + sp.encode(normalize(t))[:31]
    lg = sess.run(None, {"input_ids": np.array([ids], np.int64), "attention_mask": np.ones((1, len(ids)), np.int64)})[0][0]
    p = np.exp(lg - lg.max()); p /= p.sum(); return labels[int(p.argmax())], float(p.max())
def wav(f):
    with wave.open(str(f)) as w: return np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(np.float32) / 32768
audio = {r["file"]: wav(root / r["file"]) for r in rows}; dur = sum(len(x) for x in audio.values()) / 16000
def moon(d):
    p = md / d; return sherpa_onnx.OfflineRecognizer.from_moonshine(preprocessor=str(p/"preprocess.onnx"), encoder=str(p/"encode.int8.onnx"),
        uncached_decoder=str(p/"uncached_decode.int8.onnx"), cached_decoder=str(p/"cached_decode.int8.onnx"), tokens=str(p/"tokens.txt"), num_threads=2)
def parakeet(d):
    p = md / d; return sherpa_onnx.OfflineRecognizer.from_transducer(encoder=str(p/"encoder.int8.onnx"), decoder=str(p/"decoder.int8.onnx"),
        joiner=str(p/"joiner.int8.onnx"), tokens=str(p/"tokens.txt"), num_threads=2, model_type="nemo_transducer")
engines = {"moonshine-tiny": lambda: moon("sherpa-onnx-moonshine-tiny-en-int8"), "moonshine-base": lambda: moon("sherpa-onnx-moonshine-base-en-int8"),
           "parakeet-v2 (600MB)": lambda: parakeet("sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8")}
clean = lambda s: re.sub(r"[^a-z0-9' ]", " ", s.lower()).split()
ref = [" ".join(clean(r["prompt_text"])) for r in rows]
out = {}; print("model | WER | NLU right | right when sure(>=.7) | acted on | realtime factor")
def report(name, heard, secs):
    res = [nlu(h) for h in heard]; ok = [p == r["intent"] for (p, c), r in zip(res, rows)]
    sure = [(o) for o, (p, c) in zip(ok, res) if c >= .7]
    wer = jiwer.wer(ref, [" ".join(clean(h)) for h in heard])
    print(f"{name} | {100*wer:.1f}% | {100*sum(ok)/len(ok):.1f}% | {100*sum(sure)/max(1,len(sure)):.1f}% | {100*len(sure)/len(ok):.1f}% | {secs/dur:.3f}", flush=True)
    out[name] = [dict(file=r["file"], prompt=r["prompt_text"], heard=h, intent=r["intent"], got=p, conf=c) for r, h, (p, c) in zip(rows, heard, res)]
report("typed text (ceiling)", [r["prompt_text"] for r in rows], 0)
report("whisper-small (before)", [r["heard"] for r in rows], 0)
for n, mk in engines.items():
    rec = mk(); t = time.time(); heard = []
    for r in rows:
        s = rec.create_stream(); s.accept_waveform(16000, audio[r["file"]]); rec.decode_stream(s); heard.append(s.result.text)
    report(n, heard, time.time() - t)
json.dump(out, open(sys.argv[4], "w"), ensure_ascii=False)
