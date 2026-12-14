"""Whisper variants on the recorded lines -> NLU.  python score_whisper_variants.py <size> <mode> <n_per_lang> <out.json>
mode: hi = force Hindi | auto = detect | prompt = detect + Hinglish prompt | promptlang = force Hindi + Hinglish prompt"""
import json, sys, wave, time, random
from pathlib import Path
import numpy as np, onnxruntime as ort, sentencepiece as spm
HERE = Path(__file__).resolve().parent; sys.path.insert(0, str(HERE.parent))
from textnorm import normalize
from faster_whisper import WhisperModel
size, mode, n, out = sys.argv[1], sys.argv[2], int(sys.argv[3]), sys.argv[4]
rows = json.load(open(HERE.parent.parent / "docs/recordings-eval.json")); random.seed(7)
sel = []
for l in ("en", "hi", "hinglish"):
    s = [r for r in rows if r["lang"] == l]; sel += random.sample(s, min(n, len(s)))
M = HERE.parent.parent / "models/nlu-v2"; sp = spm.SentencePieceProcessor(model_file=str(M / "vega_nlu.model"))
sess = ort.InferenceSession(str(M / "vega_nlu.int8.onnx")); labels = json.loads((M / "labels.json").read_text(encoding="utf-8"))
def nlu(t):
    ids = [sp.bos_id()] + sp.encode(normalize(t))[:31]
    lg = sess.run(None, {"input_ids": np.array([ids], np.int64), "attention_mask": np.ones((1, len(ids)), np.int64)})[0][0]
    return labels[int(lg.argmax())]
PROMPT = "AC on karo. Window neeche karo. Volume badha do. Gaana change karo. Navigation start karo. Phone call kholo."
w = WhisperModel(size, device="cpu", compute_type="int8"); res = []; t0 = time.time(); dur = 0
for r in sel:
    with wave.open(f"/tmp/claude-0/s/426976047440/scratchpad/rec/all/{r['file']}") as f:
        x = np.frombuffer(f.readframes(f.getnframes()), np.int16).astype(np.float32) / 32768
    dur += len(x) / 16000
    lang = {"hi": "hi", "auto": None, "prompt": None, "promptlang": "hi"}[mode]
    if mode in ("hi", "promptlang") and r["lang"] == "en": lang = "en"
    segs, _ = w.transcribe(x, language=lang, beam_size=1, initial_prompt=PROMPT if mode.startswith("prompt") else None)
    h = " ".join(s.text.strip() for s in segs); res.append(dict(r, heard_v=h, got_v=nlu(h)))
json.dump(res, open(out, "w"), ensure_ascii=False)
for l in ("en", "hi", "hinglish"):
    s = [x for x in res if x["lang"] == l]
    print(size, mode, l, len(s), f"{100*sum(x['got_v']==x['intent'] for x in s)/len(s):.1f}%", "(old small:", f"{100*sum(x['from_speech']==x['intent'] for x in s)/len(s):.1f}%)")
print("realtime factor", round((time.time() - t0) / dur, 2))
