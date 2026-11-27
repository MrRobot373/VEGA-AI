# VEGA: in-vehicle infotainment experience

VEGA is a single Android Automotive app that gives a car head unit a complete, original infotainment experience. It includes a vehicle digital twin, an offline multilingual voice assistant (English, Hindi and Hinglish) and configurable profiles for BEV, petrol, diesel, CNG, HEV and PHEV vehicles. It is a demonstration product: it runs against a simulated vehicle and does not control real actuators.

## Status

**Phase P00 (audit and plan) is complete and waiting for approval.** There is no application code yet.

- Plan and decisions needed: [`docs/phase-reports/P00-audit-and-plan.md`](docs/phase-reports/P00-audit-and-plan.md)
- Assumptions: [`docs/assumptions.md`](docs/assumptions.md)
- Platform decision (proposed): [`docs/decisions/ADR-0001-platform.md`](docs/decisions/ADR-0001-platform.md)
- Licence inventory: [`docs/licence-inventory.md`](docs/licence-inventory.md)
- Command catalogue import: [`data/generated/command-import-report.md`](data/generated/command-import-report.md)

## Layout

```text
data/source/      owner-supplied inputs (never modified)
data/generated/   registries generated from the sources
scripts/          import, registry and GLB inspection tools
docs/             plan, decisions, assumptions, phase reports
```

## Regenerating data

Requires Python 3.10 or later and `openpyxl`.

```bash
python3 -I scripts/import_command_catalogue.py   # workbook  -> data/generated/command-registry.v1.json + report
python3 -I scripts/build_feature_registry.py     # master prompt §11 -> data/generated/feature-registry.v1.json
python3 -I scripts/inspect_glb.py model.glb --out docs/glb-inspection-<name>.md
```
