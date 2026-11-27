#!/usr/bin/env python3
"""Generate the machine-readable feature registry from the master prompt.

Reads section 11 of data/source/VEGA_IVI_OS_Master_Development_Prompt.md,
assigns stable IDs (F01-01 ...), cross-checks the per-group counts against
the prompt's own summary table and writes data/generated/feature-registry.v1.json.

Every item starts as status "not-implemented"; route, capability predicate,
linked intents and tests are filled in as phases land.

Usage: python3 -I scripts/build_feature_registry.py
"""
from __future__ import annotations

import datetime as dt
import hashlib
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "data/source/VEGA_IVI_OS_Master_Development_Prompt.md"
OUT = ROOT / "data/generated/feature-registry.v1.json"

GROUP_RE = re.compile(r"^### (F\d{2}) — (.+?)\s*$")
ITEM_RE = re.compile(r"^- (.+?)(?::\s+(.*))?$")
SUMMARY_RE = re.compile(r"^\| (F\d{2}) \| (.+?) \| (\d+) \|$")

# Default implementation phase per group (see docs/phase-reports/P00).
PHASE = {
    "F01": "P01", "F27": "P01", "F28": "P01",
    "F29": "P02",
    "F02": "P03", "F03": "P03", "F04": "P03", "F05": "P03", "F06": "P03", "F07": "P03",
    "F26": "P04",
    "F08": "P05", "F09": "P05", "F10": "P05", "F11": "P05", "F12": "P05", "F13": "P05", "F14": "P05",
    "F15": "P06", "F16": "P06", "F17": "P06", "F18": "P06", "F19": "P06", "F23": "P06", "F24": "P06",
    "F20": "P07", "F21": "P07", "F22": "P07", "F25": "P07",
    "F30": "P08", "F31": "P08", "F32": "P08",
}


def main() -> int:
    text = SRC.read_text(encoding="utf-8")
    start = text.index("## 11. Functional feature registry")
    end = text.index("### Registry scope summary")
    groups: list[dict] = []
    current = None
    for line in text[start:end].splitlines():
        m = GROUP_RE.match(line)
        if m:
            current = {"id": m.group(1), "title": m.group(2), "phase": PHASE.get(m.group(1)), "features": []}
            groups.append(current)
            continue
        m = ITEM_RE.match(line)
        if m and current is not None:
            n = len(current["features"]) + 1
            current["features"].append({
                "id": f"{current['id']}-{n:02d}",
                "title": m.group(1).strip(),
                "acceptance": (m.group(2) or "").strip(),
                "status": "not-implemented",
                "route": None,
                "capability": None,
                "provider": None,
                "online": None,
                "linkedIntents": [],
                "tests": [],
                "evidence": [],
            })

    summary = {}
    for line in text[end:].splitlines():
        m = SUMMARY_RE.match(line)
        if m:
            summary[m.group(1)] = int(m.group(3))
    mismatches = [
        f"{g['id']}: parsed {len(g['features'])}, summary says {summary.get(g['id'])}"
        for g in groups if summary.get(g["id"]) != len(g["features"])
    ]
    total = sum(len(g["features"]) for g in groups)
    doc = {
        "meta": {
            "schemaVersion": 1,
            "source": {"file": SRC.name, "sha256": hashlib.sha256(SRC.read_bytes()).hexdigest(),
                       "section": "11. Functional feature registry"},
            "generatedAt": dt.datetime.now(dt.timezone.utc).replace(microsecond=0).isoformat(),
            "generator": "scripts/build_feature_registry.py",
            "counts": {"groups": len(groups), "features": total,
                       "summaryTableTotal": sum(summary.values())},
            "statusValues": ["verified", "implemented-unverified", "simulated-verified",
                             "external-handoff-verified", "conditional", "not-implemented", "blocked"],
            "countMismatches": mismatches,
        },
        "groups": groups,
    }
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(doc, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(json.dumps(doc["meta"]["counts"]), "mismatches:", mismatches or "none")
    return 1 if mismatches else 0


if __name__ == "__main__":
    sys.exit(main())
