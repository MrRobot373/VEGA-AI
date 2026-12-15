"""Transcribe the 656 recordings with small English models (candidates for a light second ear).
Writes one recordings JSON per model with the model's text in the 'whisper' field (the second-ear slot of
eval_policy.py), and prints speed on 1 thread (closest to the head unit's per-core work).
  python voice/transcribe_light.py <models dir> <recordings json> <audio dir> <out dir>"""
import json, sys, time, wave
from pathlib import Path
import numpy as np, sherpa_onnx
md, recf, audio, out = map(Path, sys.argv[1:5]); out.mkdir(parents=True, exist_ok=True)
T = 1
def whisper(n):
    d = md / f"sherpa-onnx-whisper-{n}"
    return sherpa_onnx.OfflineRecognizer.from_whisper(encoder=str(d / f"{n}-encoder.int8.onnx"), decoder=str(d / f"{n}-decoder.int8.onnx"),
                                                      tokens=str(d / f"{n}-tokens.txt"), language="en", task="transcribe", num_threads=T)
def moon(n):
    d = md / f"sherpa-onnx-moonshine-{n}-en-int8"
    return sherpa_onnx.OfflineRecognizer.from_moonshine(preprocessor=str(d / "preprocess.onnx"), encoder=str(d / "encode.int8.onnx"),
        uncached_decoder=str(d / "uncached_decode.int8.onnx"), cached_decoder=str(d / "cached_decode.int8.onnx"), tokens=str(d / "tokens.txt"), num_threads=T)
def nemo_small():
    d = md / "sherpa-onnx-nemo-ctc-en-conformer-small"
    return sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=str(d / "model.int8.onnx"), tokens=str(d / "tokens.txt"), num_threads=T)
def zipformer():
    d = md / "sherpa-onnx-zipformer-en-2023-06-26"
    return sherpa_onnx.OfflineRecognizer.from_transducer(encoder=str(d / "encoder-epoch-99-avg-1.int8.onnx"), decoder=str(d / "decoder-epoch-99-avg-1.int8.onnx"),
                                                         joiner=str(d / "joiner-epoch-99-avg-1.int8.onnx"), tokens=str(d / "tokens.txt"), num_threads=T)
models = {"nemo-conformer-small-en (45 MB)": nemo_small, "zipformer-en (68 MB)": zipformer, "moonshine-tiny (119 MB)": lambda: moon("tiny"),
          "whisper-tiny.en (103 MB)": lambda: whisper("tiny.en"), "whisper-base.en (160 MB)": lambda: whisper("base.en")}
rows = json.load(open(recf)); wav = {}
for r in rows:
    with wave.open(str(audio / r["file"])) as w: wav[r["file"]] = np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(np.float32) / 32768
dur = sum(len(x) for x in wav.values()) / 16000
for name, mk in models.items():
    rec = mk(); t0 = time.time(); res = []
    for r in rows:
        s = rec.create_stream(); s.accept_waveform(16000, wav[r["file"]]); rec.decode_stream(s); res.append(dict(r, whisper=s.result.text.strip()))
    rtf = (time.time() - t0) / dur
    slug = name.split(" ")[0]; json.dump(res, open(out / f"{slug}.json", "w"), ensure_ascii=False)
    print(f"{name}: {rtf:.3f}× real time on 1 thread; e.g. {res[3]['prompt']!r} -> {res[3]['whisper']!r}", flush=True)
