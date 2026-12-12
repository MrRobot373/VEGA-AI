"""Score a Vega NLU model on the Gem external evaluation workbook (text in, predicted action out).

  python eval/score_gem.py <workbook.xlsx> [--model ../models/nlu-v2] [--out ../docs/gem-eval-report.md]
"""
import argparse, collections, json, sys
from pathlib import Path
import numpy as np, onnxruntime as ort, sentencepiece as spm
HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE)); sys.path.insert(0, str(HERE.parent))
from textnorm import normalize
import gem_map

ap = argparse.ArgumentParser()
ap.add_argument("xlsx"); ap.add_argument("--model", default=str(HERE.parent.parent / "models/nlu-v2"))
ap.add_argument("--out", default=str(HERE.parent.parent / "docs/gem-eval-report.md"))
a = ap.parse_args()

import openpyxl
ws = openpyxl.load_workbook(a.xlsx, read_only=True)["Evaluation"]
rows = list(ws.iter_rows(values_only=True)); h = rows[0]
data = [dict(zip(h, r)) for r in rows[1:] if r[0]]

M = Path(a.model)
sp = spm.SentencePieceProcessor(model_file=str(M / "vega_nlu.model"))
so = ort.SessionOptions(); so.intra_op_num_threads = 1
sess = ort.InferenceSession(str(M / "vega_nlu.int8.onnx"), so, providers=["CPUExecutionProvider"])
labels = json.loads((M / "labels.json").read_text(encoding="utf-8"))

def predict(text):
    ids = [sp.bos_id()] + sp.encode(normalize(text))[:31]
    lg = sess.run(None, {"input_ids": np.array([ids], np.int64), "attention_mask": np.ones((1, len(ids)), np.int64)})[0][0]
    p = np.exp(lg - lg.max()); p /= p.sum(); o = np.argsort(-p)[:3]
    return [(labels[i], float(p[i])) for i in o]

res = []
for d in data:
    ok_set, kind = gem_map.acceptable(d["intent"])
    top = predict(d["text"])
    res.append(dict(d, kind=kind, ok=set(ok_set), pred=top[0][0], conf=top[0][1], top3=[t[0] for t in top]))
mapped = [r for r in res if r["kind"] == "mapped"]
hit = lambda r: r["pred"] in r["ok"]
pct = lambda n, d: f"{100 * n / d:.1f}%" if d else "-"

out = []
w = out.append
w("# Vega NLU on the Gem external evaluation (6,000 sentences)\n")
w(f"Model: `{M.name}` (int8 ONNX). Scored at action level: the prediction is right when it is one of the actions "
  "listed for that Gem intent in `nlu/eval/gem_map.py`. None of these sentences was used in training.\n")
w(f"- Sentences with a matching Vega action: **{len(mapped)}** of {len(res)}; the other {len(res) - len(mapped)} are intents "
  "Vega has no action for (Wi-Fi, Bluetooth, shuffle/repeat, calculator, news, dialogue-manager and safety cases).\n")
n = sum(hit(r) for r in mapped)
w(f"## Result on the {len(mapped)} mapped sentences: **{pct(n, len(mapped))}** ({n}/{len(mapped)})\n")
w("| Language | Accuracy | Sentences |\n|---|---|---|")
for lang, name in (("en", "English"), ("hi", "Hindi"), ("hinglish", "Hinglish")):
    s = [r for r in mapped if r["language"] == lang]; w(f"| {name} | {pct(sum(hit(r) for r in s), len(s))} | {len(s)} |")
w("\nIf Gem acts only above a confidence and asks \"Did you mean...?\" below it:\n")
w("| Confidence ≥ | Acted on | Right when acted on |\n|---|---|---|")
for t in (0.3, 0.5, 0.7, 0.9):
    s = [r for r in mapped if r["conf"] >= t]; w(f"| {t} | {pct(len(s), len(mapped))} | {pct(sum(hit(r) for r in s), len(s))} |")
t3 = sum(r["pred"] in r["ok"] or any(x in r["ok"] for x in r["top3"]) for r in mapped)
w(f"\nRight answer within the top 3: {pct(t3, len(mapped))}\n")

w("## By kind of sentence\n")
w("| Style | Accuracy | Sentences |\n|---|---|---|")
bs = collections.defaultdict(list)
for r in mapped: bs[r["utterance_style"]].append(r)
for k, v in sorted(bs.items(), key=lambda kv: sum(map(hit, kv[1])) / len(kv[1])):
    w(f"| {k} | {pct(sum(map(hit, v)), len(v))} | {len(v)} |")

w("\n## By group of commands\n")
w("| Category | Accuracy | Sentences |\n|---|---|---|")
bc = collections.defaultdict(list)
for r in mapped: bc[r["category"]].append(r)
for k, v in sorted(bc.items(), key=lambda kv: sum(map(hit, kv[1])) / len(kv[1])):
    w(f"| {k} | {pct(sum(map(hit, v)), len(v))} | {len(v)} |")

bi = collections.defaultdict(list)
for r in mapped: bi[r["intent"]].append(r)
w("\n## Weakest Gem intents (at least 6 sentences)\n")
w("| Gem intent | Accuracy | Sentences | Most common wrong answer |\n|---|---|---|---|")
weak = sorted(((sum(map(hit, v)) / len(v), k, v) for k, v in bi.items() if len(v) >= 6))[:25]
for acc, k, v in weak:
    wrong = collections.Counter(r["pred"] for r in v if not hit(r)).most_common(2)
    w(f"| {k} | {pct(sum(map(hit, v)), len(v))} | {len(v)} | {', '.join(f'{a_} ({c})' for a_, c in wrong)} |")

w("\n## Most common confusions (what it said instead)\n")
w("| Gem intent → right action | Model said | Count |\n|---|---|---|")
conf = collections.Counter((r["intent"], "/".join(sorted(r["ok"])), r["pred"]) for r in mapped if not hit(r))
for (i, ok, p), c in conf.most_common(25): w(f"| {i} → {ok} | {p} | {c} |")

un = [r for r in res if r["kind"] == "unmapped"]
w(f"\n## The {len(un)} sentences Vega has no action for (information only)\n")
w("What the model answered. For these, the best answers are `none`, or a refusal handled by the dialogue manager.\n")
w("| Gem intent | Sentences | Said `none` | Most common answer |\n|---|---|---|---|")
bu = collections.defaultdict(list)
for r in un: bu[r["intent"]].append(r)
for k, v in sorted(bu.items(), key=lambda kv: -len(kv[1])):
    w(f"| {k} | {len(v)} | {pct(sum(r['pred'] == 'none' for r in v), len(v))} | {collections.Counter(r['pred'] for r in v).most_common(1)[0][0]} |")
conf_un = [r for r in un if r["conf"] >= 0.7 and r["pred"] != "none"]
w(f"\nOf these, {len(conf_un)} ({pct(len(conf_un), len(un))}) got a confident (≥0.7) answer that is a real command, "
  "so Gem would act on something the user did not ask for. Most are near-neighbours of a command Vega does have.\n")

Path(a.out).write_text("\n".join(out) + "\n", encoding="utf-8")
json.dump([{k: (sorted(v) if isinstance(v, set) else v) for k, v in r.items() if k in ("id", "language", "text", "intent", "kind", "ok", "pred", "conf", "top3")} for r in res],
          open(Path(a.out).with_suffix(".json"), "w"), ensure_ascii=False)
print(f"mapped {len(mapped)}  accuracy {pct(n, len(mapped))}   -> {a.out}")
