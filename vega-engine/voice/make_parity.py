"""Fixtures for the Kotlin parity test: the same pool, queries and stub NLU must give the same answers in Python and Kotlin."""
import json, sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent)); sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "nlu"))
from decoder import SoundIndex, Decoder, Context
from translit import to_devanagari
pool_file, rec_file, out = sys.argv[1], sys.argv[2], Path(sys.argv[3])
lines = [l.rstrip("\n").split("\t") for l in open(pool_file, encoding="utf-8")][::10][:3000]
idx = SoundIndex().build((t, a, 1.0) for t, a in lines)
actions = sorted({a for _, a in lines})
def stub(text):            # deterministic fake NLU, mirrored in the Kotlin test
    v = [1.0 + ((i * 31 + len(text)) % 13) for i in range(len(actions))]; t = sum(v); return [x / t for x in v]
dec = Decoder(actions, stub, idx)
rows = json.load(open(rec_file))[::16][:40]
cases = []
for r in rows:
    hits = idx.search(r["heard"], k=5)
    d1 = dec.decide(r["heard"], lambda r=r: to_devanagari(r["whisper"]))
    d2 = dec.decide(r["heard"], None, Context(screen="media", state={"choices.shown": False}))
    cases.append(dict(heard=r["heard"], whisper_dev=to_devanagari(r["whisper"]), hits=[[h[0], h[1], h[2]] for h in hits],
                      plain=[d1.kind, d1.actions, d1.scores, d1.used_second_ear], media=[d2.kind, d2.actions, d2.scores]))
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text(json.dumps({"pool": lines, "actions": actions, "cases": cases}, ensure_ascii=False), encoding="utf-8")
print("cases", len(cases), "pool", len(lines))
