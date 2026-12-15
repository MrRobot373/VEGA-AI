"""Write the files the Kotlin VoiceDecoder loads:
  sound_pool.tsv  devanagari<TAB>action   (training sentences in Devanagari + synthetic-speech heard text)
  lexicon.tsv     roman_word<TAB>devanagari   (every Roman word in the training sentences, via translit.py)
  python voice/export_pool.py <train.jsonl> <out_dir> [--synth heard*.jsonl]"""
import argparse, json, re, sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "nlu"))
from translit import to_devanagari, word
ap = argparse.ArgumentParser(); ap.add_argument("train"); ap.add_argument("out"); ap.add_argument("--synth", nargs="*", default=[]); ap.add_argument("--all-english", action="store_true", help="also every word of the CMU dictionary (~3 MB)"); a = ap.parse_args()
out = Path(a.out); out.mkdir(parents=True, exist_ok=True)
pool, words = {}, {}
for l in open(a.train, encoding="utf-8"):
    r = json.loads(l)
    if "+deva" in r.get("src", ""): continue
    t = r["text"]
    if not re.search(r"[ऀ-ॿ]", t):
        for w in re.findall(r"[A-Za-z']+", t): words.setdefault(w.lower(), r.get("lang") != "en")
        t = to_devanagari(t, r.get("lang", "hinglish"))
    pool[(t, r["intent"])] = 1
for f in a.synth:
    for l in open(f, encoding="utf-8"):
        r = json.loads(l)
        if r["text"].strip(): pool[(r["text"].strip(), r["intent"])] = 1
(out / "sound_pool.tsv").write_text("".join(f"{t}\t{i}\n" for t, i in pool), encoding="utf-8")
if a.all_english:
    import cmudict
    for w in cmudict.dict():
        if re.fullmatch(r"[a-z']+", w): words.setdefault(w, False)
# English reading for words seen in English sentences, Hindi reading for chat-Hindi words
# third column: "hi" for a chat-Hindi word, "en" for an English word (the app uses the English ones to tell
# whether a command sounds English, to decide if the English second ear is worth running)
(out / "lexicon.tsv").write_text("".join(f"{w}\t{word(w, hin)}\t{'hi' if hin else 'en'}\n" for w, hin in sorted(words.items())), encoding="utf-8")
print(f"sound_pool.tsv: {len(pool)} lines; lexicon.tsv: {len(words)} words")
