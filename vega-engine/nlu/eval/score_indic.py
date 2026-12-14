"""Same real-speech test as score_recordings.py, but with the IndicConformer Hindi CTC int8 model (sherpa-onnx)."""
import csv, json, sys, wave, time
from pathlib import Path
import numpy as np, onnxruntime as ort, sentencepiece as spm, sherpa_onnx
HERE = Path(__file__).resolve().parent; sys.path.insert(0, str(HERE.parent))
from textnorm import normalize
model_dir, rec_json, out = Path(sys.argv[1]), sys.argv[2], sys.argv[3]
rec = sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=str(model_dir / "model.int8.onnx"), tokens=str(model_dir / "tokens.txt"), num_threads=2)
M = HERE.parent.parent / "models/nlu-v2"; sp = spm.SentencePieceProcessor(model_file=str(M / "vega_nlu.model"))
sess = ort.InferenceSession(str(M / "vega_nlu.int8.onnx")); labels = json.loads((M / "labels.json").read_text(encoding="utf-8"))
def nlu(t):
    ids = [sp.bos_id()] + sp.encode(normalize(t))[:31]
    lg = sess.run(None, {"input_ids": np.array([ids], np.int64), "attention_mask": np.ones((1, len(ids)), np.int64)})[0][0]
    p = np.exp(lg - lg.max()); p /= p.sum(); i = int(p.argmax()); return labels[i], float(p[i])
rows = json.load(open(rec_json)); res = []; t0 = time.time(); dur = 0
for r in rows:
    if r["lang"] == "en": continue
    with wave.open(f"/tmp/claude-0/s/426976047440/scratchpad/rec/all/{r['file']}") as w:
        x = np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(np.float32) / 32768; dur += len(x) / 16000
    s = rec.create_stream(); s.accept_waveform(16000, x); rec.decode_stream(s); heard = s.result.text
    ih, ch = nlu(heard); res.append(dict(r, heard_indic=heard, speech_indic=ih, conf_indic=ch))
json.dump(res, open(out, "w", encoding="utf-8"), ensure_ascii=False)
pct = lambda n, d: f"{100*n/d:.1f}%"
for name, key in (("whisper-small", "from_speech"), ("IndicConformer-hi", "speech_indic")):
    for l in ("hi", "hinglish"):
        s = [x for x in res if x["lang"] == l]; print(name, l, len(s), pct(sum(x[key] == x["intent"] for x in s), len(s)))
print("realtime factor", (time.time() - t0) / dur, "on", dur, "s audio")
