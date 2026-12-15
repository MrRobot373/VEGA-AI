"""Export the NLU weights for the pure-Kotlin model (`core/.../nlu/IntentModel.kt`), plus parity fixtures.
  python nlu/export_kotlin.py <vega_nlu.pt> <out_dir> [--fixtures <json>]
Format of vega_nlu.f32.bin: magic 'VNLU', int32 vocab, dim, layers, heads, labels, max_len, then float32 tensors in
the fixed order below (little endian)."""
import argparse, json, struct, sys
from pathlib import Path
import numpy as np, torch
sys.path.insert(0, str(Path(__file__).resolve().parent))
ap = argparse.ArgumentParser(); ap.add_argument("pt"); ap.add_argument("out"); ap.add_argument("--fixtures", default=""); ap.add_argument("--texts", default=""); a = ap.parse_args()
ck = torch.load(a.pt, map_location="cpu", weights_only=False); sd = ck["state"]; args = ck["args"]
from train import IntentModel, MAX_LEN
V, D = sd["tok.weight"].shape; NL = sd["head.weight"].shape[0]; L = sum(1 for k in sd if k.endswith(".qkv.weight"))
H = args["heads"] if isinstance(args, dict) else args.heads
order = ["tok.weight", "pos.weight"]
for i in range(L):
    p = f"blocks.{i}."
    order += [p + n for n in ("ln1.weight", "ln1.bias", "qkv.weight", "qkv.bias", "proj.weight", "proj.bias", "ln2.weight", "ln2.bias",
                              "ff.0.weight", "ff.0.bias", "ff.2.weight", "ff.2.bias")]
order += ["norm.weight", "norm.bias", "head.weight", "head.bias"]
out = Path(a.out); out.mkdir(parents=True, exist_ok=True)
with open(out / "vega_nlu.f32.bin", "wb") as f:
    f.write(b"VNLU" + struct.pack("<6i", V, D, L, H, NL, MAX_LEN))
    for k in order: f.write(sd[k].detach().float().numpy().astype("<f4").tobytes())
print("wrote", out / "vega_nlu.f32.bin", V, D, L, H, NL)
if a.fixtures:
    import sentencepiece as spm
    from textnorm import normalize
    m = IntentModel(V, NL, D, L, H); m.load_state_dict(sd); m.eval()
    sp = spm.SentencePieceProcessor(model_file=str(Path(a.pt).with_name("vega_nlu.model")))
    texts = [l.rstrip("\n") for l in open(a.texts, encoding="utf-8") if l.strip()]
    cases = []
    with torch.no_grad():
        for t in texts:
            ids = [sp.bos_id()] + sp.encode(normalize(t))[:MAX_LEN - 1]
            x = torch.tensor([ids]); p = torch.softmax(m(x, torch.ones_like(x)), -1)[0].numpy()
            top = np.argsort(-p)[:3]
            cases.append([ids, [int(i) for i in top], [float(p[i]) for i in top]])
    Path(a.fixtures).write_text(json.dumps(cases), encoding="utf-8"); print("fixtures", len(cases))
