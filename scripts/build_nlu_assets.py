#!/usr/bin/env python3
"""Build the app's runtime NLU catalogue from the generated registry plus VEGA extensions.

Inputs : data/generated/command-registry.v1.json, data/nlu/vega-extensions.json
Output : app/src/main/assets/nlu/catalogue.json (compact; loaded on device and by JVM tests)

Usage: python3 -I scripts/build_nlu_assets.py
"""
import json, pathlib, hashlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
reg = json.loads((ROOT / "data/generated/command-registry.v1.json").read_text(encoding="utf-8"))
ext = json.loads((ROOT / "data/nlu/vega-extensions.json").read_text(encoding="utf-8"))

out = []
for e in reg["entries"]:
    out.append({
        "id": e["id"], "domain": e["domain"], "key": e["intentKey"],
        "intent": e["mapping"]["canonicalIntent"], "zone": e["mapping"]["zone"],
        "clarify": e["mapping"]["requiresTargetClarification"],
        "type": e["commandType"], "pt": e["powertrains"], "prio": e["priority"],
        "ex": e["examples"], "src": "workbook",
    })
ids = {o["id"] for o in out}
for e in ext["entries"]:
    assert e["id"] not in ids, e["id"]
    out.append({
        "id": e["id"], "domain": e["domain"], "key": e["intentKey"], "intent": e["intentKey"], "zone": None,
        "clarify": False, "type": e["commandType"], "pt": e["powertrains"], "prio": "P1",
        "ex": e["examples"], "src": "vega-extension",
    })
dst = ROOT / "app/src/main/assets/nlu/catalogue.json"
dst.parent.mkdir(parents=True, exist_ok=True)
payload = {"schemaVersion": 1, "registrySha256": reg["meta"]["source"]["sha256"], "entries": out}
dst.write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
print(f"{len(out)} entries ({len(reg['entries'])} workbook + {len(ext['entries'])} extensions) -> {dst.relative_to(ROOT)} "
      f"{dst.stat().st_size:,} bytes")
