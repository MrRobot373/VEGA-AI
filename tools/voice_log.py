#!/usr/bin/env python3
"""Copies the voice log off a head unit and says how Gem did.

  1. In the app: Presenter > Voice log > On. Drive and talk to Gem.
  2. python3 tools/voice_log.py pull drive1/        (adb; the head unit connected)
  3. Listen to drive1/*.wav and write what was really said into the "said" column of drive1/check.csv,
     and "y" or "n" under "right" for whether Gem did the right thing.
  4. python3 tools/voice_log.py report drive1/
"""
import csv, json, pathlib, statistics as st, subprocess, sys

APP = "com.gemai.demoui"
COLUMNS = ["sound", "ear", "heard", "said", "intent", "reply", "right"]


def rows(d):
    return [json.loads(l) for l in (d / "voice.jsonl").read_text(encoding="utf-8").splitlines() if l.strip()]


def pull(d):
    d.mkdir(parents=True, exist_ok=True)
    subprocess.run(["adb", "pull", f"/sdcard/Android/data/{APP}/files/voice/.", str(d)], check=True)
    sheet = d / "check.csv"
    if sheet.exists():
        print(f"{sheet} already exists, left as it is.")
        return
    with sheet.open("w", newline="", encoding="utf-8-sig") as f:
        w = csv.DictWriter(f, COLUMNS, extrasaction="ignore")
        w.writeheader()
        w.writerows({**r, "said": "", "right": ""} for r in rows(d))
    print(f"{len(rows(d))} commands. Fill in {sheet}, then run: report {d}")


def words_wrong(said, heard):
    a, b = said.lower().split(), heard.lower().split()
    row = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        prev, row[0] = row[0], i
        for j, y in enumerate(b, 1):
            prev, row[j] = row[j], min(row[j] + 1, row[j - 1] + 1, prev + (x != y))
    return row[-1], len(a)


def report(d):
    r = rows(d)
    print(f"{len(r)} commands")
    for ear in sorted({x["ear"] for x in r}):
        e = [x for x in r if x["ear"] == ear]
        wait = [x["wait_ms"] + x.get("read_ms", x.get("hindi_ms", 0) + x.get("others_ms", x.get("english_ms", 0))) + x["engine_ms"] for x in e if x["wait_ms"] >= 0]
        if wait:
            print(f"  {ear}: {len(e)}, silence to answer {st.median(wait):.0f} ms (slowest {max(wait)} ms)")
        else:
            print(f"  {ear}: {len(e)}, engine {st.median(x['engine_ms'] for x in e):.0f} ms")
    unsure = sum(x["kind"] in ("UNKNOWN", "ASK") for x in r)
    print(f"  Gem asked back or didn't know: {unsure} of {len(r)}")
    if (d / "check.csv").exists():
        c = list(csv.DictReader((d / "check.csv").open(encoding="utf-8-sig")))
        done = [x for x in c if x["right"].strip().lower() in ("y", "n")]
        if done:
            print(f"  right: {sum(x['right'].strip().lower() == 'y' for x in done)} of {len(done)} checked")
        pairs = [words_wrong(x["said"], x["heard"]) for x in c if x["said"].strip()]
        if pairs:
            print(f"  words heard wrong: {100 * sum(p[0] for p in pairs) / sum(p[1] for p in pairs):.0f}%")


if __name__ == "__main__":
    if len(sys.argv) != 3 or sys.argv[1] not in ("pull", "report"):
        sys.exit(__doc__)
    {"pull": pull, "report": report}[sys.argv[1]](pathlib.Path(sys.argv[2]))
