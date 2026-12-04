#!/usr/bin/env bash
# Still images of the generated models, shown when a head unit cannot run the 3D renderer (and in screenshot tests).
# Same camera presets as three/Models.kt (Poses). Needs Node 22 + Playwright and Python Pillow.
set -euo pipefail
cd "$(dirname "$0")"
M=../../app/src/main/assets/models
R=../../app/src/main/res/drawable-nodpi
T=$(mktemp -d)
mkdir -p "$R"
eye() { python3 -c "import math,sys;y,p,d,tx,ty,tz=map(float,sys.argv[1:]);print(f'{tx+d*math.cos(p)*math.cos(y):.3f},{ty+d*math.sin(p):.3f},{tz+d*math.cos(p)*math.sin(y):.3f}')" "$@"; }
shot() { # name model yaw pitch dist tx ty tz fov w h
  node preview/shoot.cjs "$M" "$T/$1.png" "model=$2&pos=$(eye "$3" "$4" "$5" "$6" "$7" "$8")&target=$6,$7,$8&fov=$9&bg=none" "${10}" "${11}"
  python3 -c "from PIL import Image;import sys;Image.open(sys.argv[1]).save(sys.argv[2],'WEBP',quality=88,method=6)" "$T/$1.png" "$R/$1.webp"
}
shot fallback_car   car.glb   0.62 0.30 7.4 0 0.15 0 28 1168 784
shot fallback_cabin cabin.glb 1.6308 0.95 4.5 0 0.3 -0.05 38 1200 620
shot fallback_seat  seat.glb  2.5916 0.2 2.9 0 0.48 0 30 600 620
rm -rf "$T"
ls -la "$R"
