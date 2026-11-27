#!/usr/bin/env python3
"""Import the owner-supplied VEGA voice command workbook into versioned JSON.

The source workbook is never modified. Outputs (all under data/generated/):
  command-registry.v1.json      one entry per workbook row, original IDs preserved
  nlu-rules.v1.json             'NLU and parameters' sheet
  validation-scenarios.v1.json  'Validation scenarios' sheet
  command-import-report.md      counts, applicability, canonical mapping, issues

The canonical intent mapping produced here is a *proposal* (status
"proposed"): it only lifts the zone/target segment out of the workbook's
intent key so that e.g. body.door.driver.open and body.door.rear_left.open
share one executable handler. Handlers do not exist yet (P00).

Usage: python3 -I scripts/import_command_catalogue.py [path/to/workbook.xlsx]
"""
from __future__ import annotations

import collections
import datetime as dt
import hashlib
import json
import pathlib
import re
import sys

import openpyxl

ROOT = pathlib.Path(__file__).resolve().parent.parent
DEFAULT_SRC = ROOT / "data/source/VEGA_Multilingual_Vehicle_Voice_Command_Catalogue.xlsx"
OUT = ROOT / "data/generated"

HEADER_ROW = 4
EXPECTED_COLUMNS = [
    "Command ID", "Domain", "Intent key (proposed)", "Target / component",
    "Command type", "Applicable powertrains", "English (2 examples)",
    "Hindi / हिन्दी (2 examples)", "Hinglish / Roman Hindi (2 examples)",
    "Parameters / slots", "Action / expected state",
    "Animation / simulation details", "Clarification / dialogue rule",
    "Safety / real vehicle restriction", "Priority", "Reference codes",
]
KNOWN_POWERTRAINS = {"BEV", "Petrol", "Diesel", "HEV", "PHEV", "CNG"}
PROFILE_ORDER = ["BEV", "Petrol", "Diesel", "CNG", "HEV", "PHEV"]

# Segments that name a zone/target instance rather than a function. They are
# lifted into a `zone` slot so one handler serves every instance.
ZONE_TOKENS = {
    "driver", "passenger", "front_passenger", "rear_left", "rear_right",
    "rear_all", "all", "left", "right", "both", "fl", "fr", "rl", "rr",
}
# Keys whose left/right/rear segments name a view or channel, not a vehicle zone.
NO_ZONE_PREFIXES = {"camera", "ui", "media", "light"}
# 'generic' marks an utterance whose target must be clarified in dialogue.
UNRESOLVED_TOKEN = "generic"


def sha256(path: pathlib.Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def split_examples(cell: str | None) -> list[str]:
    if not cell:
        return []
    return [p.strip() for p in str(cell).split("|") if p.strip()]


def normalise_phrase(p: str) -> str:
    p = p.lower().strip()
    p = re.sub(r"[?!.,।]+", "", p)
    return re.sub(r"\s+", " ", p)


def canonicalise(intent_key: str) -> tuple[str, str | None, bool]:
    """Return (canonical_intent, zone, needs_target_clarification)."""
    parts = intent_key.split(".")
    if parts[0] in NO_ZONE_PREFIXES:
        return intent_key, None, False
    zone = None
    unresolved = False
    kept = [parts[0]]
    for seg in parts[1:]:
        if zone is None and seg in ZONE_TOKENS:
            zone = seg
            continue
        if seg == UNRESOLVED_TOKEN:
            unresolved = True
            continue
        kept.append(seg)
    return ".".join(kept), zone, unresolved


def read_sheet_rows(ws, header_row: int):
    header = [c.value for c in ws[header_row]]
    for row in ws.iter_rows(min_row=header_row + 1, values_only=True):
        if row is None or all(v is None for v in row):
            continue
        yield dict(zip(header, row))


def main() -> int:
    src = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else DEFAULT_SRC
    wb = openpyxl.load_workbook(src, read_only=True, data_only=False)
    issues: list[str] = []

    ws = wb["Command Catalogue"]
    header = [c.value for c in next(ws.iter_rows(min_row=HEADER_ROW, max_row=HEADER_ROW))]
    if header != EXPECTED_COLUMNS:
        print("Unexpected header row:", header, file=sys.stderr)
        return 2

    entries = []
    seen_ids: set[str] = set()
    for excel_row, row in enumerate(
        ws.iter_rows(min_row=HEADER_ROW + 1, values_only=True), start=HEADER_ROW + 1
    ):
        if not row or row[0] is None:
            continue
        rec = dict(zip(EXPECTED_COLUMNS, row))
        cid = str(rec["Command ID"]).strip()
        if cid in seen_ids:
            issues.append(f"Duplicate command ID {cid} (row {excel_row})")
        seen_ids.add(cid)
        powertrains = [p.strip() for p in str(rec["Applicable powertrains"] or "").split("|") if p.strip()]
        for p in powertrains:
            if p not in KNOWN_POWERTRAINS:
                issues.append(f"{cid}: unknown powertrain token '{p}'")
        ex = {
            "en": split_examples(rec["English (2 examples)"]),
            "hi": split_examples(rec["Hindi / हिन्दी (2 examples)"]),
            "hinglish": split_examples(rec["Hinglish / Roman Hindi (2 examples)"]),
        }
        for lang, items in ex.items():
            if len(items) != 2:
                issues.append(f"{cid}: expected 2 {lang} examples, found {len(items)}")
        canonical, zone, unresolved = canonicalise(str(rec["Intent key (proposed)"]))
        entries.append({
            "id": cid,
            "sourceRow": excel_row,
            "domain": rec["Domain"],
            "intentKey": rec["Intent key (proposed)"],
            "target": rec["Target / component"],
            "commandType": rec["Command type"],
            "powertrains": powertrains,
            "examples": ex,
            "parameters": rec["Parameters / slots"],
            "action": rec["Action / expected state"],
            "animation": rec["Animation / simulation details"],
            "clarification": rec["Clarification / dialogue rule"],
            "safety": rec["Safety / real vehicle restriction"],
            "priority": rec["Priority"],
            "references": [r.strip() for r in str(rec["Reference codes"] or "").split("/") if r.strip()],
            "mapping": {
                "canonicalIntent": canonical,
                "zone": zone,
                "requiresTargetClarification": unresolved,
                "status": "proposed",
                "handler": None,
            },
        })

    # ---- secondary sheets -------------------------------------------------
    nlu = [
        {"slot": r["Slot / rule"], "en": r["English examples"], "hi": r["Hindi examples"],
         "hinglish": r["Hinglish examples"], "implementation": r["Implementation details"]}
        for r in read_sheet_rows(wb["NLU and parameters"], 3)
    ]
    scenarios = [
        {"id": r["Test ID"], "scope": r["Scope"], "preconditions": r["Preconditions"],
         "input": r["Voice input / sequence"], "expected": r["Expected assistant action"],
         "pass": r["Pass criteria"]}
        for r in read_sheet_rows(wb["Validation scenarios"], 3)
    ]
    references = [
        {"code": r["Code"], "reference": r["Reference"], "url": r["Source URL"],
         "relevance": r["Relevance"], "limitations": r["Limitations"]}
        for r in read_sheet_rows(wb["References"], 3)
    ]

    # ---- analysis ---------------------------------------------------------
    by_domain = collections.Counter(e["domain"] for e in entries)
    by_type = collections.Counter(e["commandType"] for e in entries)
    by_prio = collections.Counter(e["priority"] for e in entries)
    by_profile = {p: sum(p in e["powertrains"] for e in entries) for p in PROFILE_ORDER}
    canon = collections.defaultdict(list)
    for e in entries:
        canon[e["mapping"]["canonicalIntent"]].append(e["id"])
    phrase_owner = collections.defaultdict(set)
    for e in entries:
        for items in e["examples"].values():
            for p in items:
                phrase_owner[normalise_phrase(p)].add(e["id"])
    collisions = {p: sorted(ids) for p, ids in phrase_owner.items() if len(ids) > 1}
    n_phrases = sum(len(v) for e in entries for v in e["examples"].values())
    unique_phrases = len(phrase_owner)
    ids_sorted = sorted(seen_ids)
    expected_seq = [f"VG-{i:04d}" for i in range(1, len(ids_sorted) + 1)]
    if ids_sorted != expected_seq:
        issues.append("Command IDs are not a contiguous VG-0001.. sequence")

    meta = {
        "schemaVersion": 1,
        "source": {
            "file": src.name,
            "sha256": sha256(src),
            "sheet": "Command Catalogue",
            "headerRow": HEADER_ROW,
        },
        "generatedAt": dt.datetime.now(dt.timezone.utc).replace(microsecond=0).isoformat(),
        "generator": "scripts/import_command_catalogue.py",
        "counts": {
            "entries": len(entries),
            "uniqueIds": len(seen_ids),
            "examplePhrases": n_phrases,
            "uniqueNormalisedPhrases": unique_phrases,
            "canonicalIntentsProposed": len(canon),
            "domains": len(by_domain),
        },
        "notes": [
            "Intent keys and canonical intents are VEGA proposals, not VSS/VHAL identifiers.",
            "mapping.status=proposed: no executable handler exists yet (phase P00).",
            "CNG is not present in the source workbook; CNG intents must be added with new IDs.",
        ],
    }
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "command-registry.v1.json").write_text(
        json.dumps({"meta": meta, "entries": entries}, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    (OUT / "nlu-rules.v1.json").write_text(
        json.dumps({"source": meta["source"] | {"sheet": "NLU and parameters"}, "rules": nlu},
                   ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    (OUT / "validation-scenarios.v1.json").write_text(
        json.dumps({"source": meta["source"] | {"sheet": "Validation scenarios"}, "scenarios": scenarios,
                    "references": references}, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")

    # ---- report -----------------------------------------------------------
    L = []
    L.append("# Command catalogue import report (P00)\n")
    L.append(f"Generated by `{meta['generator']}` at {meta['generatedAt']}.  ")
    L.append(f"Source: `data/source/{src.name}` (SHA-256 `{meta['source']['sha256']}`), "
             f"sheet `Command Catalogue`, header row {HEADER_ROW}. The source file is not modified.\n")
    L.append("## Totals (measured)\n")
    L.append("| Measure | Value |\n|---|---:|")
    for k, v in meta["counts"].items():
        L.append(f"| {k} | {v} |")
    L.append(f"| Validation scenarios | {len(scenarios)} |")
    L.append(f"| NLU / slot rules | {len(nlu)} |")
    L.append(f"| Import issues | {len(issues)} |\n")
    L.append("## Entries per domain\n")
    L.append("| Domain | Entries |\n|---|---:|")
    for d in sorted(by_domain):
        L.append(f"| {d} | {by_domain[d]} |")
    L.append("\n## Entries per command type and priority\n")
    L.append("| Command type | Entries |\n|---|---:|")
    for t, n in by_type.most_common():
        L.append(f"| {t} | {n} |")
    L.append("\n| Priority | Entries |\n|---|---:|")
    for t in sorted(by_prio):
        L.append(f"| {t} | {by_prio[t]} |")
    L.append("\n## Applicability per powertrain profile\n")
    L.append("Count of workbook entries whose `Applicable powertrains` column lists the profile. "
             "Hardware availability inside a profile (e.g. sunroof, frunk) is decided later by the "
             "vehicle package capabilities, so these are upper bounds.\n")
    L.append("| Profile | Applicable entries |\n|---|---:|")
    for p in PROFILE_ORDER:
        note = " **gap: not in workbook**" if by_profile[p] == 0 else ""
        L.append(f"| {p} | {by_profile[p]}{note} |")
    L.append("\n## Proposed canonical intent mapping\n")
    L.append(f"{len(entries)} workbook entries collapse to **{len(canon)} proposed canonical intents** "
             "once the zone/target segment (driver, passenger, rear_left, all, left, ...) is lifted "
             "into a `zone` slot. Rows keyed `*.generic.*` are flagged `requiresTargetClarification`. "
             "Every row keeps its original VG ID for traceability; no handler exists yet.\n")
    L.append("Largest groups:\n")
    L.append("| Canonical intent | Workbook IDs |\n|---|---|")
    for c, ids in sorted(canon.items(), key=lambda kv: -len(kv[1]))[:20]:
        L.append(f"| `{c}` | {len(ids)}: {', '.join(ids[:6])}{' …' if len(ids) > 6 else ''} |")
    L.append("\n## Example phrase collisions\n")
    L.append(f"{len(collisions)} normalised example phrases are shared by more than one entry. "
             "These need either intentional aliasing or disambiguation in the NLU tests.\n")
    if collisions:
        L.append("| Phrase | IDs |\n|---|---|")
        for p, ids in sorted(collisions.items())[:40]:
            L.append(f"| {p} | {', '.join(ids)} |")
        if len(collisions) > 40:
            L.append(f"\n…and {len(collisions) - 40} more (see `command-registry.v1.json`).")
    L.append("\n## Issues\n")
    L.extend([f"- {i}" for i in issues] or ["- None detected."])
    L.append("\n## Gaps against the master prompt (to be closed in P04)\n")
    L.append("- No CNG entries or applicability: add `cng.*` intents (gas quantity, cylinder pressure, "
             "fill-flap, fuel-source switch for bi-fuel, CNG station search) with new IDs and EN/HI/Hinglish phrases.")
    L.append("- Infotainment app intents requested by the product owner are thin or absent: WhatsApp/Telegram "
             "provider selection, notification read-aloud with privacy mode, provider-specific media "
             "(YouTube, YouTube Music, Spotify, local), smalltalk/greeting, settings navigation, calendar creation.")
    L.append("- Every entry is `mapping.status=proposed`; executable handlers, capability predicates and tests are P04 work.")
    (OUT / "command-import-report.md").write_text("\n".join(L) + "\n", encoding="utf-8")

    print(json.dumps(meta["counts"], indent=1))
    print("profiles", by_profile, "collisions", len(collisions), "issues", len(issues))
    for i in issues[:20]:
        print("ISSUE", i)
    return 0 if not issues else 1


if __name__ == "__main__":
    raise SystemExit(main())
