"""Read scope.yaml, check it against the VEGA catalogue, and write the generation plan.

  python scope.py            # check + write SCOPE.md, capabilities.json and ../out/scope/plan.jsonl

Checks: every catalogue pattern compiles and matches something; no catalogue command is claimed by two
actions; every catalogue command is either mapped to an action or listed as unmapped in SCOPE.md.
"""
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

import yaml

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[1]
LANGS = ("en", "hinglish", "hi")
BATCH = 30  # sentences per LLM request: small enough that the model stays careful


class ScopeLoader(yaml.SafeLoader):
    """YAML 1.1 reads on/off/yes/no as booleans; in the scope they are slot values. Only true/false are booleans."""


ScopeLoader.yaml_implicit_resolvers = {
    k: [(tag, rx) for tag, rx in v if tag != "tag:yaml.org,2002:bool"]
    for k, v in yaml.SafeLoader.yaml_implicit_resolvers.items()
}
ScopeLoader.add_implicit_resolver("tag:yaml.org,2002:bool", re.compile(r"^(?:true|false)$"), list("tf"))


def load_scope(path=None):
    return yaml.load(((path or HERE / "scope.yaml")).read_text(encoding="utf-8"), Loader=ScopeLoader)


def actions(scope):
    for f in scope["features"]:
        for a in f["actions"]:
            yield f["feature"], a


def catalogue():
    entries = []
    for f in (REPO / "data/generated/command-registry.v1.json", REPO / "data/nlu/vega-extensions.json"):
        entries += json.loads(f.read_text(encoding="utf-8"))["entries"]
    return entries


def map_catalogue(scope, entries):
    """catalogue intentKey -> (action, slots). Also returns problems found."""
    keys = sorted({e["intentKey"] for e in entries})
    mapping, problems = {}, []
    for feature, a in actions(scope):
        hits = {}
        for key, slots in (a.get("fixed") or {}).items():
            if key not in keys:
                problems.append(f"{a['action']}: fixed name '{key}' is not in the catalogue")
            hits[key] = dict(slots or {})
        if a.get("catalogue"):
            rx = re.compile(a["catalogue"])
            for key in keys:
                m = rx.match(key)
                if m and key not in hits:
                    hits[key] = {k: v for k, v in m.groupdict().items() if v}
            if not any(rx.match(k) for k in keys):
                problems.append(f"{a['action']}: pattern matches no catalogue command")
        for key, slots in hits.items():
            if key in mapping:
                problems.append(f"'{key}' claimed by both {mapping[key][0]} and {a['action']}")
            mapping[key] = (a["action"], _canon(slots))
    return mapping, problems, [k for k in keys if k not in mapping]


def _canon(slots):
    """Catalogue spellings -> scope slot values."""
    fix = {"front_passenger": "passenger", "raise": "up", "lower": "down", "set": None, "trunk": "boot",
           "driver_read": "driver_reading", "pass_read": "passenger_reading", "eco_climate": "eco"}
    out = {}
    for k, v in slots.items():
        v = fix.get(v, v)
        if v is not None:
            out[k] = v
    return out


def check_capabilities(scope):
    """Problems in the capabilities section: unknown actions, slots or values; duplicate ids."""
    acts = {a["action"]: a for _, a in actions(scope)}
    problems, ids = [], set()
    for g in scope.get("capabilities", []):
        for item in g.get("items", []) + g.get("ranges", []):
            if item["id"] in ids:
                problems.append(f"capability {item['id']} listed twice")
            ids.add(item["id"])
            for lang in ("en", "hinglish", "hi"):
                if not item.get("label", {}).get(lang):
                    problems.append(f"capability {item['id']}: no {lang} label")
        for item in g.get("items", []):
            for rule in item.get("blocks", []):
                rule = {"action": rule} if isinstance(rule, str) else rule
                a = acts.get(rule["action"])
                if not a:
                    problems.append(f"capability {item['id']}: unknown action {rule['action']}")
                    continue
                for slot, values in (rule.get("when") or {}).items():
                    spec = (a.get("slots") or {}).get(slot)
                    if not isinstance(spec, list):
                        problems.append(f"capability {item['id']}: {rule['action']} has no listed slot {slot}")
                    else:
                        bad = [v for v in values if v not in spec]
                        if bad:
                            problems.append(f"capability {item['id']}: {rule['action']}.{slot} has no value {bad}")
        for r in g.get("ranges", []):
            spec = (acts.get(r["action"], {}).get("slots") or {}).get(r["slot"])
            if not isinstance(spec, dict) or "range" not in spec:
                problems.append(f"range {r['id']}: {r['action']}.{r['slot']} is not a number slot")
    return problems


def write_capabilities(scope, mapping):
    """capabilities.json: everything the apps need at run time (bundled as an asset; no YAML on the device)."""
    acts = {}
    for feature, a in actions(scope):
        slots = {}
        for k, v in (a.get("slots") or {}).items():
            slots[k] = v if isinstance(v, list) else ({"range": v.get("range"), "words": v.get("words", [])}
                                                       if isinstance(v, dict) else "text")
        acts[a["action"]] = {"feature": feature, "status": a["status"], "gem": a.get("gem"), "slots": slots}
    groups = []
    for g in scope.get("capabilities", []):
        items = []
        for item in g.get("items", []):
            blocks = [{"action": r} if isinstance(r, str) else
                      {"action": r["action"], "when": r.get("when") or {}, "partial": bool(r.get("partial"))}
                      for r in item.get("blocks", [])]
            items.append({"id": item["id"], "label": item["label"], "default": bool(item.get("default")),
                          "vega": item.get("vega"), "blocks": blocks})
        groups.append({"group": g["group"], "items": items, "ranges": g.get("ranges", [])})
    doc = {"version": 1, "generatedBy": "vega-engine/scope/scope.py from scope.yaml; do not edit by hand",
           "actions": acts, "groups": groups,
           "catalogue": {k: {"action": a, "slots": s} for k, (a, s) in sorted(mapping.items())}}
    text = json.dumps(doc, ensure_ascii=False, indent=1)
    target = HERE.parent / "core/src/main/resources/vega/capabilities.json"
    target.write_text(text + "\n", encoding="utf-8")
    return sum(len(g["items"]) for g in groups), sum(len(g["ranges"]) for g in groups)


def styles_for(scope, a):
    seen = []
    for s in list(scope["common_styles"]) + list(a.get("styles") or []):
        if s not in seen:
            seen.append(s)
    return seen


def plan(scope, mapping, entries):
    seeds = defaultdict(list)
    for e in entries:
        hit = mapping.get(e["intentKey"])
        if hit:
            for lang, phrases in e.get("examples", {}).items():
                seeds[hit[0]] += [{"text": p, "lang": lang, "slots": hit[1]} for p in phrases]
    rows = []
    for feature, a in actions(scope):
        total = scope["counts"][a["status"]]
        if not total:
            continue
        per_lang = total // len(LANGS)
        st = styles_for(scope, a)
        for lang in LANGS:
            for part, start in enumerate(range(0, per_lang, BATCH)):
                n = min(BATCH, per_lang - start)
                # rotate styles so each batch leads with different ones and all get covered
                k = part % len(st)
                rows.append({"batch": f"{a['action']}/{lang}/{part + 1}", "feature": feature, "action": a["action"],
                             "lang": lang, "n": n, "styles": st[k:] + st[:k], "slots": a.get("slots") or {},
                             "gem": a.get("gem"), "status": a["status"], "hints": a.get("hints") or [],
                             "seeds": [s for s in seeds[a["action"]]][:12]})
    for f in scope["features"]:
        n = scope["counts"]["hard_negative_per_feature"]
        live = [a["action"] for a in f["actions"] if scope["counts"][a["status"]]]
        if n and live:
            for lang in LANGS:
                rows.append({"batch": f"none/{f['feature']}/{lang}", "feature": f["feature"], "action": "none",
                             "lang": lang, "n": n // len(LANGS), "styles": ["hard_negative"], "slots": {},
                             "about": live, "status": "now"})
    return rows, seeds


def slot_text(slots):
    parts = []
    for k, v in slots.items():
        if isinstance(v, list):
            parts.append(f"{k}: {' / '.join(map(str, v))}")
        elif isinstance(v, dict):
            r = v.get("range")
            s = f"{k}: {r[0]}–{r[1]}" if r else k
            if v.get("unit"):
                s += f" {v['unit']}"
            if v.get("words"):
                s += f" or {', '.join(v['words'])}"
            if v.get("optional"):
                s += " (optional)"
            parts.append(s)
        else:
            parts.append(f"{k}: free {v}")
    return "; ".join(parts) or "—"


def write_summary(scope, rows, seeds, unmapped, problems):
    per_action = Counter()
    for r in rows:
        per_action[r["action"] if r["action"] != "none" else f"none ({r['feature']})"] += r["n"]
    by_status = Counter()
    lines = ["# Vega Engine scope", "",
             "Generated by `scope.py` from `scope.yaml`. Do not edit by hand: change `scope.yaml` and run `python scope.py`.",
             "", "Status: **now** = Gem does it today; **next** = Gem should do it (needs code or the CAN adapter); "
             "**demo** = VEGA cockpit only; **later** = depends on the custom car's powertrain, not generated yet.", ""]
    for f in scope["features"]:
        lines += [f"## {f['feature'].replace('_', ' ').title()}", ""]
        if f.get("note"):
            lines += [f"_{f['note']}_", ""]
        lines += ["| Action | Status | Gem command | Details (slots) | Ways of saying it | Seeds | To generate |",
                  "|---|---|---|---|---|---|---|"]
        for a in f["actions"]:
            n = per_action[a["action"]]
            by_status[a["status"]] += n
            gem = f"`{a['gem']}`" if a.get("gem") else "—"
            st = ", ".join(styles_for(scope, a)) if n else "—"
            lines.append(f"| `{a['action']}` | {a['status']} | {gem} | {slot_text(a.get('slots') or {})} | {st} | "
                         f"{len(seeds[a['action']])} | {n} |")
        neg = per_action[f"none ({f['feature']})"]
        if neg:
            by_status["none"] += neg
            lines.append(f"| _not a command, but about {f['feature']}_ | — | — | — | hard negatives | — | {neg} |")
        lines.append("")
    total = sum(r["n"] for r in rows)
    n_actions = sum(1 for _, a in actions(scope))
    lines += ["## Totals", "",
              f"- Actions: {n_actions} ({', '.join(f'{v} {k}' for k, v in Counter(a['status'] for _, a in actions(scope)).items())})",
              f"- Sentences to generate: **{total}** in {len(rows)} batches of up to {BATCH}, "
              "split equally over English, Hinglish and Hindi",
              "- By status: " + ", ".join(f"{k} {v}" for k, v in by_status.items()), ""]
    lines += ["## Catalogue commands not mapped to any action", "",
              "These keep no training label until an action claims them (mostly simulation test commands, "
              "3D-view controls and routines).", "", ", ".join(f"`{k}`" for k in unmapped) or "None", ""]
    if problems:
        lines += ["## Problems", ""] + [f"- {p}" for p in problems] + [""]
    (HERE / "SCOPE.md").write_text("\n".join(lines), encoding="utf-8")
    return total


def main():
    scope = load_scope()
    entries = catalogue()
    mapping, problems, unmapped = map_catalogue(scope, entries)
    problems += check_capabilities(scope)
    rows, seeds = plan(scope, mapping, entries)
    out = HERE.parent / "out/scope"
    out.mkdir(parents=True, exist_ok=True)
    with open(out / "plan.jsonl", "w", encoding="utf-8") as f:
        for r in rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")
    (out / "catalogue_map.json").write_text(
        json.dumps({k: {"action": a, "slots": s} for k, (a, s) in sorted(mapping.items())}, ensure_ascii=False, indent=1),
        encoding="utf-8")
    total = write_summary(scope, rows, seeds, unmapped, problems)
    n_switches, n_ranges = write_capabilities(scope, mapping)
    n_actions = sum(1 for _ in actions(scope))
    print(f"capabilities.json: {n_switches} switches and {n_ranges} ranges")
    print(f"{n_actions} actions; {len(mapping)} catalogue commands mapped, {len(unmapped)} unmapped; "
          f"{total} sentences planned in {len(rows)} batches")
    for p in problems:
        print("PROBLEM:", p)
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
