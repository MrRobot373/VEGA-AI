#!/usr/bin/env python3
"""Evaluate VEGA's offline "Hey Vega" wake word (sherpa-onnx keyword spotter) before it goes on a head unit.

Positive clips: wake phrases spoken by synthetic voices (Piper VITS via sherpa-onnx), including Indian-accented English
(L2-ARCTIC Hindi-L1 speakers, VCTK) and Hindi voices saying "हे वेगा". Negatives: near misses ("hey Vegas",
"vegetables", "very good"), ordinary car commands and chat in English/Hinglish/Hindi, plus one long continuous stream to
estimate false alarms per hour. Every clip is tested clean and with car-like noise at 10 dB SNR.

Synthetic voices are a proxy: real cabin recordings must confirm the numbers before a demo.

Usage: python3 -I tools/kws-eval/kws_eval.py MODEL_DIR KEYWORDS_FILE VOICES_DIR [threshold boost]
       VEGA_KWS_REAL=/path/to/wavs  adds real recordings (16 kHz mono 16-bit WAV, each containing the wake phrase)
       as extra positives; record the team in the car with the engine running for honest numbers.
"""
import sys, os, json, random
import numpy as np
import sherpa_onnx

MODEL, KEYWORDS, VOICES = sys.argv[1], sys.argv[2], sys.argv[3]
SR = 16000
rng = np.random.default_rng(7)

POS_EN = ["Hey Vega", "Hey Vega, open the door", "Hi Vega", "OK Vega, play some music", "Hey Vega, what's the time"]
POS_HI = ["हे वेगा", "हे वेगा, दरवाज़ा खोलो", "हाय वेगा"]
NEG_EN = ["hey Vegas", "I love Las Vegas", "buy some vegetables", "that was very good", "hey wait a minute", "hey Siri",
          "okay Google", "open the driver door", "play some music", "what's the weather like today", "call my brother",
          "the veggie burger was great", "navigate to the railway station", "turn on the air conditioning",
          "we are getting late", "very nice, thank you", "heavy rain ahead", "hey there, how are you"]
NEG_HI = ["वेग से चलो", "गाना चलाओ", "दरवाज़ा खोलो", "आज मौसम कैसा है", "यश को कॉल करो", "हे भगवान", "बहुत बढ़िया",
          "एसी चालू करो", "वेज बिरयानी लाओ", "हम लेट हो रहे हैं"]


def tts(voice_dir):
    onnx = [f for f in os.listdir(voice_dir) if f.endswith(".onnx")][0]
    cfg = sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(
        vits=sherpa_onnx.OfflineTtsVitsModelConfig(model=os.path.join(voice_dir, onnx), tokens=os.path.join(voice_dir, "tokens.txt"),
                                                   data_dir=os.path.join(voice_dir, "espeak-ng-data")), num_threads=4))
    return sherpa_onnx.OfflineTts(cfg)


def say(engine, text, sid, speed):
    a = engine.generate(text, sid=sid, speed=speed)
    x = np.asarray(a.samples, dtype=np.float32)
    if a.sample_rate != SR:  # linear resample to 16 kHz
        t = np.linspace(0, len(x) / a.sample_rate, int(len(x) * SR / a.sample_rate), endpoint=False)
        x = np.interp(t, np.arange(len(x)) / a.sample_rate, x).astype(np.float32)
    pad = np.zeros(int(0.4 * SR), dtype=np.float32)
    return np.concatenate([pad, x, pad])


def car_noise(n):
    """Brown noise (engine/road rumble) plus a little white noise (wind/fan)."""
    brown = np.cumsum(rng.standard_normal(n)).astype(np.float32)
    brown -= np.convolve(brown, np.ones(400) / 400, mode="same")  # remove drift
    white = rng.standard_normal(n).astype(np.float32) * 0.15
    x = brown / (np.abs(brown).max() + 1e-9) + white
    return x / (np.sqrt(np.mean(x ** 2)) + 1e-9)


def with_noise(x, snr_db=10.0):
    p = np.sqrt(np.mean(x[np.abs(x) > 1e-4] ** 2)) if np.any(np.abs(x) > 1e-4) else 1.0
    return (x + car_noise(len(x)) * p / (10 ** (snr_db / 20))).astype(np.float32)


def spotter(threshold, boost):
    kw = open(KEYWORDS, encoding="utf-8").read()
    path = "/tmp/vega_kws_keywords.txt"
    open(path, "w", encoding="utf-8").write(kw)
    def f(pat):  # prefer the int8 file, as the app does
        c = sorted((x for x in os.listdir(MODEL) if x.startswith(pat) and x.endswith(".onnx")), key=lambda x: ".int8." not in x)
        return os.path.join(MODEL, c[0])
    return sherpa_onnx.KeywordSpotter(tokens=os.path.join(MODEL, "tokens.txt"), encoder=f("encoder"), decoder=f("decoder"),
                                      joiner=f("joiner"), num_threads=2, keywords_file=path, keywords_score=boost,
                                      keywords_threshold=threshold, max_active_paths=4)


def detections(kws, x):
    # the streaming model needs ~0.7 s of audio after a word to finalise it; in the app the microphone keeps running
    x = np.concatenate([x, np.zeros(int(0.8 * SR), dtype=np.float32)])
    s = kws.create_stream()
    hits = 0
    for i in range(0, len(x), 1600):  # 100 ms chunks, like the app's AudioRecord loop
        s.accept_waveform(SR, x[i:i + 1600])
        while kws.is_ready(s):
            kws.decode_stream(s)
            if kws.get_result(s):
                hits += 1
                kws.reset_stream(s)
    return hits


def main():
    thr = float(sys.argv[4]) if len(sys.argv) > 4 else None
    boost = float(sys.argv[5]) if len(sys.argv) > 5 else 1.0
    voices = {v: tts(os.path.join(VOICES, v)) for v in sorted(os.listdir(VOICES))}
    pos, neg = [], []
    for v, eng in voices.items():
        meta = json.load(open(os.path.join(VOICES, v, [f for f in os.listdir(os.path.join(VOICES, v)) if f.endswith(".onnx.json")][0])))
        sids = meta.get("speaker_id_map", {})
        if "l2arctic" in v: speakers = [sids[k] for k in ("ASI", "RRBI", "SVBI", "TNI", "ZHAA", "BWC")]  # 4 Hindi-L1 + 2 others
        elif "vctk" in v: speakers = [sids[k] for k in ("p376", "p248", "p251", "p239", "p264") if k in sids]
        else: speakers = [0]
        hindi = "hi_IN" in v
        for sid in speakers:
            for speed in (0.9, 1.0, 1.15):
                for t in (POS_HI if hindi else POS_EN): pos.append((f"{v}:{sid}:{speed}", t, say(eng, t, sid, speed)))
            for t in (NEG_HI if hindi else NEG_EN): neg.append((f"{v}:{sid}", t, say(eng, t, sid, 1.0)))
    real = os.environ.get("VEGA_KWS_REAL")
    if real:
        import wave
        for w in sorted(os.listdir(real)):
            if w.endswith(".wav"):
                with wave.open(os.path.join(real, w)) as fh:
                    assert fh.getframerate() == SR and fh.getnchannels() == 1, f"{w}: need 16 kHz mono"
                    pos.append((f"real:{w}", w, np.frombuffer(fh.readframes(fh.getnframes()), dtype=np.int16).astype(np.float32) / 32768))
    stream = np.concatenate([c for _, _, c in neg])
    hours = len(stream) / SR / 3600
    print(f"clips: {len(pos)} wake, {len(neg)} other; continuous non-wake speech {len(stream) / SR / 60:.1f} min")
    for t in ([thr] if thr is not None else [0.10, 0.15, 0.20, 0.25, 0.30]):
        kws = spotter(t, boost)
        for noisy in (False, True):
            f = with_noise if noisy else (lambda x: x)
            hit = [detections(kws, f(x)) > 0 for _, _, x in pos]
            fa = [(n, txt) for n, txt, x in neg if detections(kws, f(x)) > 0]
            fa_stream = detections(kws, f(stream))
            missed = sorted({f"{n.split(':')[0].replace('vits-piper-', '')}/{txt}" for (n, txt, _), h in zip(pos, hit) if not h})
            print(f"threshold {t:.2f} boost {boost} {'car noise 10 dB' if noisy else 'clean'}: wake detected {sum(hit)}/{len(hit)} "
                  f"({100 * sum(hit) / len(hit):.0f}%), false triggers on near-miss clips {len(fa)}/{len(neg)}, "
                  f"continuous stream {fa_stream} ({fa_stream / hours:.0f}/h)")
            if fa: print("   false on:", sorted({t2 for _, t2 in fa}))
            by = {}
            for (n, _, _), h in zip(pos, hit): v = n.split(":")[0].replace("vits-piper-", ""); a, b = by.get(v, (0, 0)); by[v] = (a + h, b + 1)
            print("   by voice:", ", ".join(f"{v} {a}/{b}" for v, (a, b) in sorted(by.items())))
            if missed: print("   missed e.g.:", missed[:6])


if __name__ == "__main__":
    main()
