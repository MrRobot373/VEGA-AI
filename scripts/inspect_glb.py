#!/usr/bin/env python3
"""Read-only GLB 2.0 inspector for vehicle package intake (P00 / F29-03).

Parses the GLB container and JSON chunk only (no rendering, no decoding of
compressed buffers), then reports: asset licence metadata, extensions,
node hierarchy with pivots, mesh/primitive/triangle counts, materials,
textures, animation clips, and which VEGA semantic targets have a candidate
node. Writes Markdown to stdout or to --out.

Usage: python3 -I scripts/inspect_glb.py path/to/model.glb [--out report.md]
"""
from __future__ import annotations

import argparse
import hashlib
import json
import pathlib
import re
import struct
import sys

GLB_MAGIC = 0x46546C67
CHUNK_JSON = 0x4E4F534A
MAX_JSON = 32 * 1024 * 1024

# semanticId -> regex over node names. A match is only a *candidate*; the
# binding editor must still verify axis, pivot and travel by preview.
SEMANTIC_CANDIDATES = {
    "door.frontLeft": r"door.*(lf|fl|front.?left)",
    "door.frontRight": r"door.*(rf|fr|front.?right)",
    "door.rearLeft": r"door.*(lr|rl|rear.?left)",
    "door.rearRight": r"door.*(rr|rear.?right)",
    "hood.frunk": r"(bonnet|hood|frunk)",
    "tailgate": r"(boot|trunk|tailgate|liftgate)",
    "window.frontLeft": r"(window|glass).*(lf|fl|front.?left)",
    "window.frontRight": r"(window|glass).*(rf|fr|front.?right)",
    "window.rearLeft": r"(window|glass).*(lr|rl|rear.?left)",
    "window.rearRight": r"(window|glass).*(rr|rear.?right)",
    "mirror.left": r"mirror.*(l|left)\b",
    "mirror.right": r"mirror.*(r|right)\b",
    "sunroof": r"(sunroof|roof.?glass|moonroof)",
    "chargePort": r"(charge|charging).*(port|flap|door)",
    "fuelLid": r"fuel.*(lid|flap|door|cap)",
    "wiper.front": r"wiper",
    "seat.driver": r"seat",
    "steeringWheel": r"steer",
    "wheels.front": r"wheel",
    "light.headlamp": r"head.?light|headlamp",
    "light.turnSignal": r"signal|indicator|blinker",
    "light.tail": r"tail|rear.?light|light_bar_rear",
    "light.reverse": r"reverse",
    "ambient": r"ambient",
}


def read_glb(path: pathlib.Path) -> dict:
    data = path.read_bytes()
    magic, version, length = struct.unpack_from("<III", data, 0)
    if magic != GLB_MAGIC or version != 2 or length != len(data):
        raise ValueError(f"not a valid GLB 2.0 container (magic={magic:#x}, version={version}, length={length})")
    clen, ctype = struct.unpack_from("<II", data, 12)
    if ctype != CHUNK_JSON or clen > MAX_JSON:
        raise ValueError("first chunk is not a JSON chunk of acceptable size")
    return json.loads(data[20:20 + clen])


def node_world_paths(gltf: dict) -> dict[int, str]:
    nodes = gltf.get("nodes", [])
    paths: dict[int, str] = {}

    def walk(i: int, prefix: str):
        name = nodes[i].get("name", f"node{i}")
        paths[i] = f"{prefix}/{name}" if prefix else name
        for c in nodes[i].get("children", []):
            walk(c, paths[i])

    for scene in gltf.get("scenes", []):
        for r in scene.get("nodes", []):
            walk(r, "")
    return paths


def triangles(gltf: dict, mesh_idx: int) -> int:
    total = 0
    for p in gltf["meshes"][mesh_idx]["primitives"]:
        mode = p.get("mode", 4)
        count = gltf["accessors"][p["indices"]]["count"] if "indices" in p else \
            gltf["accessors"][p["attributes"]["POSITION"]]["count"]
        total += count // 3 if mode == 4 else max(count - 2, 0)
    return total


def fmt(v):
    return "—" if v is None else "[" + ", ".join(f"{x:.3f}" for x in v) + "]"


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("glb", type=pathlib.Path)
    ap.add_argument("--out", type=pathlib.Path)
    a = ap.parse_args()
    g = read_glb(a.glb)
    paths = node_world_paths(g)
    nodes = g.get("nodes", [])
    asset = g.get("asset", {})
    extras = asset.get("extras", {})
    total_tris = sum(triangles(g, i) for i in range(len(g.get("meshes", []))))

    L = [f"# GLB inspection: `{a.glb.name}`\n"]
    L.append(f"- SHA-256: `{hashlib.sha256(a.glb.read_bytes()).hexdigest()}`")
    L.append(f"- File size: {a.glb.stat().st_size:,} bytes")
    L.append(f"- glTF version {asset.get('version')}, generator `{asset.get('generator')}`")
    for k in ("title", "author", "license", "source", "note"):
        if k in extras:
            L.append(f"- Embedded {k}: {extras[k]}")
    L.append(f"- Extensions used: {', '.join(g.get('extensionsUsed', [])) or 'none'}")
    L.append(f"- Extensions required: {', '.join(g.get('extensionsRequired', [])) or 'none'}")
    L.append(f"- Nodes {len(nodes)}, meshes {len(g.get('meshes', []))}, materials {len(g.get('materials', []))}, "
             f"textures {len(g.get('textures', []))}, images {len(g.get('images', []))}, "
             f"animation clips {len(g.get('animations', []))}, skins {len(g.get('skins', []))}")
    L.append(f"- Triangles (all meshes, single instance each): {total_tris:,}\n")

    L.append("## Node hierarchy and pivots\n")
    L.append("Translation/rotation are local to the parent. Empty nodes with children are pivots (hinges/axles).\n")
    L.append("| # | Path | Mesh | Triangles | Translation | Rotation (quat) |\n|---:|---|---|---:|---|---|")
    for i, n in enumerate(nodes):
        m = n.get("mesh")
        L.append(f"| {i} | `{paths.get(i, n.get('name'))}` | {'' if m is None else m} | "
                 f"{'' if m is None else f'{triangles(g, m):,}'} | {fmt(n.get('translation'))} | {fmt(n.get('rotation'))} |")

    L.append("\n## Materials\n")
    L.append(", ".join(f"`{m.get('name', i)}`" for i, m in enumerate(g.get("materials", []))) + "\n")

    L.append("## Semantic binding candidates\n")
    L.append("Name-based candidates only. `missing` means the asset has no separately movable node for "
             "that function, so it must not be advertised as animated (master prompt §1, §6).\n")
    L.append("| Semantic target | Candidate nodes | Status |\n|---|---|---|")
    for sem, rx in SEMANTIC_CANDIDATES.items():
        hits = [nodes[i].get("name") for i in range(len(nodes))
                if re.search(rx, nodes[i].get("name", ""), re.I) and not nodes[i].get("name", "").endswith("_mesh")]
        if not hits:
            hits = [nodes[i].get("name") for i in range(len(nodes)) if re.search(rx, nodes[i].get("name", ""), re.I)]
        L.append(f"| {sem} | {', '.join(f'`{h}`' for h in hits) or '—'} | {'candidate' if hits else 'missing'} |")

    report = "\n".join(L) + "\n"
    if a.out:
        a.out.write_text(report, encoding="utf-8")
    else:
        sys.stdout.write(report)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
