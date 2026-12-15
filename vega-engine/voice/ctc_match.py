"""Idea 7: match known commands directly against the audio.

The speech model gives, for every 40 ms of audio, a probability for each of its 256 sound pieces. Instead of
taking only the single best transcript, we ask: how likely is this audio if the driver said candidate sentence X?
(the CTC likelihood). Candidates come from the sound-match shortlist, so only ~50 sentences are scored.

Front-end = NeMo's mel features, with the exact settings published with the model (features.npz).
"""
import numpy as np, onnxruntime as ort, torch

class CtcScorer:
    def __init__(self, model_dir, threads=2):
        d = np.load(f"{model_dir}/features.npz")
        self.window, self.fb = d["window"].astype(np.float64), d["fb"].astype(np.float64)
        self.n_fft, self.hop, self.preemph, self.guard, self.floor = int(d["n_fft"]), int(d["hop"]), float(d["preemph"]), float(d["log_guard"]), float(d["std_floor"])
        so = ort.SessionOptions(); so.intra_op_num_threads = threads
        self.sess = ort.InferenceSession(f"{model_dir}/model.int8.onnx", so, providers=["CPUExecutionProvider"])
        self.tokens = [l.rsplit(" ", 1)[0] for l in open(f"{model_dir}/tokens.txt", encoding="utf-8").read().splitlines()]
        self.tid = {t: i for i, t in enumerate(self.tokens) if not t.startswith("<")}
        self.blank = self.tokens.index("<blk>") if "<blk>" in self.tokens else len(self.tokens) - 1   # last row (256)
        self.maxlen = max(len(t) for t in self.tokens)

    def features(self, x):
        x = np.asarray(x, np.float64)
        x = np.concatenate([x[:1], x[1:] - self.preemph * x[:-1]])
        win = np.zeros(self.n_fft); o = (self.n_fft - len(self.window)) // 2; win[o:o + len(self.window)] = self.window
        pad = self.n_fft // 2; xp = np.pad(x, (pad, pad))
        n = 1 + (len(xp) - self.n_fft) // self.hop
        frames = np.stack([xp[i * self.hop:i * self.hop + self.n_fft] * win for i in range(n)])
        p = np.abs(np.fft.rfft(frames, n=self.n_fft)) ** 2
        m = np.log(p @ self.fb.T + self.guard).T            # (80, T)
        T = 1 + len(x) // self.hop; m = m[:, :T]
        mu = m.mean(1, keepdims=True); sd = m.std(1, ddof=1, keepdims=True) + self.floor
        return ((m - mu) / sd).astype(np.float32)

    def logprobs(self, x):
        f = self.features(x)
        return self.sess.run(None, {"audio_signal": f[None], "length": np.array([f.shape[1]], np.int64)})[0][0]   # (T', 257)

    def greedy(self, lp):
        ids = lp.argmax(1); out, prev = [], -1
        for i in ids:
            if i != prev and i != self.blank and not self.tokens[i].startswith("<"): out.append(self.tokens[i])
            prev = i
        return "".join(out).replace("▁", " ").strip()

    def encode(self, text):
        """Greedy longest-match into the model's pieces; None if a character is not covered."""
        ids = []
        for w in text.split():
            w = "▁" + w; i = 0
            while i < len(w):
                for L in range(min(self.maxlen, len(w) - i), 0, -1):
                    if w[i:i + L] in self.tid: ids.append(self.tid[w[i:i + L]]); i += L; break
                else:
                    return None
        return ids or None

    def score(self, lp, texts):
        """CTC log-likelihood of each candidate text given the audio (higher = better). None for uncoverable texts."""
        enc = [self.encode(t) for t in texts]; ok = [i for i, e in enumerate(enc) if e and len(e) <= lp.shape[0]]
        out = [None] * len(texts)
        if not ok: return out
        T = lp.shape[0]; B = len(ok)
        lpt = torch.from_numpy(lp).float().unsqueeze(1).expand(T, B, lp.shape[1])
        tg = [torch.tensor(enc[i]) for i in ok]
        loss = torch.nn.functional.ctc_loss(lpt, torch.cat(tg), torch.full((B,), T, dtype=torch.long),
                                            torch.tensor([len(t) for t in tg]), blank=self.blank, reduction="none", zero_infinity=True)
        for j, i in enumerate(ok): out[i] = -float(loss[j])
        return out
