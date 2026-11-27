#!/usr/bin/env python3
"""Compose preview images: Robolectric UI screenshots + the bundled 3D pages rendered in headless Chromium.

The JVM screenshot test cannot run WebGL, so it records where each WebView sits and the exact state it was given
(build/screens/<name>.scenes.json). This script renders those same pages with that state at that size and pastes
them in. Output: build/previews/<name>.png. Previews are composites and are labelled as such in the docs.

Usage: python3 -I scripts/compose_previews.py <app/build/screens> <out_dir> <renderer_dir> <model.glb or ->
"""
import json, os, subprocess, sys, tempfile, pathlib
from PIL import Image

screens, out, renderer, model = map(pathlib.Path, sys.argv[1:5])
node_script = pathlib.Path(__file__).with_name("render_scene.js")
out.mkdir(parents=True, exist_ok=True)
for meta in sorted(screens.glob("*.scenes.json")):
    name = meta.name.replace(".scenes.json", "")
    base = Image.open(screens / f"{name}.png").convert("RGBA")
    for sc in json.loads(meta.read_text()):
        w, h = int(round(sc["w"])), int(round(sc["h"]))
        if w < 50 or h < 50: continue
        tmp = tempfile.mktemp(suffix=".png")
        subprocess.run(["node", str(node_script), str(renderer), sc["page"], tmp, json.dumps(sc["state"]), str(w), str(h), str(model)], check=True,
                       env={**os.environ}, timeout=240)
        layer = Image.open(tmp).convert("RGBA")
        base.alpha_composite(layer, (int(round(sc["x"])), int(round(sc["y"]))))
    base.convert("RGB").save(out / f"{name}.png")
    print("composed", name)
