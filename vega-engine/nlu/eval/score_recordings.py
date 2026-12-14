"""Real-speech test: recordings -> ASR (stand-in for Shruti) -> NLU -> compare with the intended action.

  python eval/score_recordings.py <recordings.csv> <audio_root> --out ../docs/recordings-eval.md [--asr small]
"""
import argparse, csv, json, sys, collections
from pathlib import Path
import numpy as np, onnxruntime as ort, sentencepiece as spm
HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from textnorm import normalize
ap = argparse.ArgumentParser(); ap.add_argument("csv"); ap.add_argument("root")
ap.add_argument("--asr", default="small"); ap.add_argument("--out", default="recordings-eval.md")
ap.add_argument("--model", default=str(HERE.parent.parent / "models/nlu-v2")); a = ap.parse_args()
from faster_whisper import WhisperModel
asr = WhisperModel(a.asr, device="cpu", compute_type="int8")
M = Path(a.model); sp = spm.SentencePieceProcessor(model_file=str(M / "vega_nlu.model"))
sess = ort.InferenceSession(str(M / "vega_nlu.int8.onnx")); labels = json.loads((M / "labels.json").read_text(encoding="utf-8"))
def nlu(t):
    ids = [sp.bos_id()] + sp.encode(normalize(t))[:31]
    lg = sess.run(None, {"input_ids": np.array([ids], np.int64), "attention_mask": np.ones((1, len(ids)), np.int64)})[0][0]
    p = np.exp(lg - lg.max()); p /= p.sum(); i = int(p.argmax()); return labels[i], float(p[i])
import wave
def load(f):
    with wave.open(str(f)) as w: x = np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(np.float32) / 32768
    return x
rows = [r for r in csv.DictReader(open(a.csv, encoding="utf-8-sig")) if not r["skipped"]]
out = []
for k, r in enumerate(rows):
    lang = "en" if r["lang"] == "en" else "hi"
    segs, _ = asr.transcribe(load(Path(a.root) / r["file"]), language=lang, beam_size=1, vad_filter=False)
    heard = " ".join(s.text.strip() for s in segs)
    ip, cp = nlu(r["prompt_text"]); ih, ch = nlu(heard)
    out.append(dict(r, heard=heard, from_text=ip, from_speech=ih, conf=ch))
    if k % 50 == 0: print(k, len(rows), flush=True)
json.dump(out, open(a.out.replace(".md", ".json"), "w", encoding="utf-8"), ensure_ascii=False, indent=0)
pct = lambda n, d: f"{100*n/d:.1f}%" if d else "-"
w = []; P = w.append
P(f"# Real recordings through ASR (`{a.asr}`, stand-in for Shruti) and the NLU\n")
P(f"{len(out)} recorded lines. 'Typed text' = the NLU on the prompt as written; 'Speech' = the NLU on what the ASR heard.\n")
P("| Group | Lines | Typed text right | Speech right | Speech right when confident (≥0.7) | Acted on |\n|---|---|---|---|---|---|")
def row(name, s):
    t = sum(x["from_text"] == x["intent"] for x in s); h = sum(x["from_speech"] == x["intent"] for x in s)
    c = [x for x in s if x["conf"] >= .7]; P(f"| {name} | {len(s)} | {pct(t,len(s))} | {pct(h,len(s))} | {pct(sum(x['from_speech']==x['intent'] for x in c),len(c))} | {pct(len(c),len(s))} |")
row("All", out)
for l, n in (("en", "English"), ("hi", "Hindi"), ("hinglish", "Hinglish")): row(n, [x for x in out if x["lang"] == l])
for s in sorted(set(x["speaker"] for x in out)): row("speaker " + s, [x for x in out if x["speaker"] == s])
row("read lines", [x for x in out if x["mode"] == "read"]); row("own-words lines", [x for x in out if x["mode"] == "own"])
bad = [x for x in out if x["from_speech"] != x["intent"] and x["from_text"] == x["intent"]]
P(f"\n## Lines the NLU gets right as text but wrong from speech: {len(bad)}\n\n| Said | Heard | Wanted | Got |\n|---|---|---|---|")
for x in bad[:60]: P(f"| {x['prompt_text']} | {x['heard']} | {x['intent']} | {x['from_speech']} |")
Path(a.out).write_text("\n".join(w) + "\n", encoding="utf-8"); print("\n".join(w[:16]))
