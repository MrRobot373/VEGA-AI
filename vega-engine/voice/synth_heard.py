"""Idea 6: synthetic speech. Speak every training sentence with a Hindi Piper voice (random voice, speed and noise),
run it through IndicConformer, and save what it heard. Audio is not kept, only the heard text.

  python voice/synth_heard.py <train.jsonl> <piper_dir> <indic_dir> <out.jsonl> --shard K/N
"""
import argparse, json, random, re, sys
from pathlib import Path
import numpy as np, sherpa_onnx
from scipy.signal import resample_poly
sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "nlu"))
from translit import to_devanagari
from piper import PiperVoice, SynthesisConfig
ap = argparse.ArgumentParser(); ap.add_argument("train"); ap.add_argument("piper"); ap.add_argument("indic"); ap.add_argument("out")
ap.add_argument("--shard", default="0/1"); a = ap.parse_args(); k, n = map(int, a.shard.split("/"))
rec = sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=f"{a.indic}/model.int8.onnx", tokens=f"{a.indic}/tokens.txt", num_threads=1)
voices = [PiperVoice.load(str(p)) for p in sorted(Path(a.piper).glob("*.onnx"))]
seen, rows = set(), []
for l in open(a.train, encoding="utf-8"):
    r = json.loads(l)
    if "+deva" in r.get("src", "") or r["text"] in seen: continue
    seen.add(r["text"]); rows.append(r)
rows = rows[k::n]; rng = random.Random(100 + k)
with open(a.out, "a", encoding="utf-8") as f:
    for i, r in enumerate(rows):
        v = rng.randrange(len(voices)); text = to_devanagari(r["text"], r.get("lang", "hinglish"))
        cfg = SynthesisConfig(length_scale=rng.uniform(0.85, 1.2), noise_scale=rng.uniform(0.5, 0.9), noise_w_scale=rng.uniform(0.6, 1.0))
        try:
            pcm = np.concatenate([np.frombuffer(c.audio_int16_bytes, np.int16) for c in voices[v].synthesize(text, syn_config=cfg)])
        except Exception:
            continue
        x = resample_poly(pcm.astype(np.float32) / 32768, 16000, voices[v].config.sample_rate).astype(np.float32)
        snr = rng.uniform(12, 35); x = x + np.random.default_rng(i).normal(0, np.sqrt((x ** 2).mean() / 10 ** (snr / 10)), len(x)).astype(np.float32)
        s = rec.create_stream(); s.accept_waveform(16000, x); rec.decode_stream(s)
        f.write(json.dumps({"text": s.result.text, "source": r["text"], "intent": r["intent"], "lang": r.get("lang"), "voice": v, "src": "synth"}, ensure_ascii=False) + "\n")
        if i % 500 == 0: f.flush(); print(k, i, len(rows), flush=True)
