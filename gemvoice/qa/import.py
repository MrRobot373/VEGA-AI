"""Check and import generated test cases so QaMatrixTest can run them.

    python3 gemvoice/qa/import.py chatgpt cases_chatgpt.jsonl [more.jsonl ...]
    python3 gemvoice/qa/import.py cursor  cases_cursor.jsonl

Each input line is one JSON object (JSON Lines):
    {"feature": "Climate", "command": "Set temperature", "style": "Hinglish", "setup": "",
     "said": "AC 22 pe kar do", "expect": "i=hvac.temp;k=ACTION;st=climate.driverTemp==22.0"}
Optional: "id", "lang". Lines that are not valid are listed with the reason and left out; exact duplicates
(same words and setup, ignoring case and punctuation), including ones already in matrix.tsv / holdout.tsv, are dropped.

Writes gemvoice/src/test/resources/qa/external/<name>.tsv. Then run:
    ./gradlew :gemvoice:test --tests '*QaMatrixTest.external'
and build the Excel report with:
    python3 gemvoice/qa/report.py gemvoice/build/qa/external_<name>.tsv
"""
import json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "test", "resources", "qa")
FIELDS = set(open(os.path.join(HERE, "car_fields.txt"), encoding="utf-8").read().split())
SETUPS = {"locked", "unlocked", "windowsOpen", "driving", "acOff", "playing", "ringing", "inCall", "petrol", "trunkOpen",
          "sunroofOpen", "hazardOn", "wipersOn", "navigating", "lowBattery"}
KINDS = {"ACTION", "ANSWER", "ASK", "REFUSED", "UNSUPPORTED", "CHAT", "UNKNOWN"}

def lang(t):
    if re.search(r"[ऀ-ॿ]", t):
        return "Hindi" if not re.search(r"[A-Za-z]", t) else "Mixed"
    return "Hinglish" if re.search(r"\b(karo|kar|do|hai|kya|kitna|chalao|chalu|band|kholo|mujhe|thoda|ko|se|pe|par|mein|nahi|aaj|dikhao|batao|lagao)\b", t.lower()) else "English"

def key(said, setup):
    return re.sub(r"[^\wऀ-ॿ> ]+", "", said.lower()).strip() + "|" + setup

def check_expect(e):
    errs = []
    if not e.strip(): return ["empty expect"]
    for tok in [t.strip() for t in e.split(";") if t.strip()]:
        if tok == "noact": continue
        k, _, v = tok.partition("=")
        if k == "i":
            try: re.compile(v)
            except re.error as x: errs.append(f"bad regex {v}: {x}")
        elif k == "k":
            bad = [x for x in v.split("|") if x not in KINDS]
            if bad: errs.append(f"unknown kind {bad}")
        elif k == "st":
            m = re.match(r"([\w.]+)\s*(==|!=|>|<)\s*(.+)$", v)
            if not m: errs.append(f"bad st {v}")
            elif m.group(1) not in FIELDS: errs.append(f"unknown car field {m.group(1)}")
        elif k in ("log", "has"):
            if not v: errs.append(f"empty {k}")
        else:
            errs.append(f"unknown token {tok}")
    return errs

def main():
    if len(sys.argv) < 3: print(__doc__); sys.exit(1)
    name, files = re.sub(r"\W+", "_", sys.argv[1]), sys.argv[2:]
    seen = set()
    for f in ("matrix.tsv", "holdout.tsv"):
        p = os.path.join(RES, f)
        if os.path.exists(p):
            for l in open(p, encoding="utf-8").read().splitlines()[1:]:
                c = l.split("\t")
                if len(c) >= 8: seen.add(key(c[6], c[5]))
    rows, rejected, dupes = [], [], 0
    for path in files:
        for n, line in enumerate(open(path, encoding="utf-8"), 1):
            line = line.strip().rstrip(",")
            if not line or line.startswith(("//", "#", "```", "[", "]")): continue
            try: o = json.loads(line)
            except Exception as x: rejected.append((path, n, f"not JSON: {x}", line[:80])); continue
            said = str(o.get("said", "")).strip()
            setup = ",".join(s.strip() for s in str(o.get("setup", "") or "").split(",") if s.strip())
            exp = str(o.get("expect", "")).strip()
            errs = check_expect(exp)
            if not said: errs.append("empty said")
            bad_setup = [s for s in setup.split(",") if s and s not in SETUPS]
            if bad_setup: errs.append(f"unknown setup {bad_setup}")
            if any(c in said + exp for c in "\t\n"): errs.append("tab or newline inside a field")
            if errs: rejected.append((path, n, "; ".join(errs), said[:60])); continue
            k = key(said, setup)
            if k in seen: dupes += 1; continue
            seen.add(k)
            rows.append([o.get("feature", "Other"), o.get("command", ""), o.get("style", ""), o.get("lang") or lang(said), setup, said, exp])
    os.makedirs(os.path.join(RES, "external"), exist_ok=True)
    out = os.path.join(RES, "external", f"{name}.tsv")
    with open(out, "w", encoding="utf-8") as f:
        f.write("id\tfeature\tcommand\tstyle\tlang\tsetup\tsaid\texpect\n")
        for i, r in enumerate(rows, 1):
            f.write(f"{name[:1].upper()}{i:04d}\t" + "\t".join(str(x).replace("\t", " ") for x in r) + "\n")
    print(f"{len(rows)} cases written to {os.path.relpath(out)}; {dupes} duplicates dropped; {len(rejected)} rejected")
    for p, n, why, s in rejected[:60]: print(f"  {os.path.basename(p)}:{n}  {why}  [{s}]")
    if len(rejected) > 60: print(f"  … and {len(rejected) - 60} more")

if __name__ == "__main__":
    main()
