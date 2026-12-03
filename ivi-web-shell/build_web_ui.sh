#!/usr/bin/env bash
# Builds RyanZeeee/Tesla-UI-prototype (a pinned commit) for the IVI shell app and copies it into the APK's assets.
#
# The prototype's code has NO open-source licence (its README says so), and it contains a Tesla Model 3 model:
# use the resulting APK only for private evaluation. Nothing from that repository is committed here; this script
# fetches it at build time. Ask the author (https://github.com/RyanZeeee) before showing it to clients.
#
# Kiosk patch for a head unit: no bezel frame, no GitHub button, no page margins, so the 1920x1200 screen design is
# drawn as large as the display allows.
# Usage: ivi-web-shell/build_web_ui.sh   (needs git, Node.js 20.19+/22.12+, npm)
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
REPO=https://github.com/RyanZeeee/Tesla-UI-prototype.git
COMMIT=10c3bbdbb8a74e2e4431a3de611ec89178349702
SRC="$HERE/.web-src"
OUT="$HERE/app/src/main/assets/web"

if [ ! -d "$SRC/.git" ]; then git clone -q "$REPO" "$SRC"; fi
git -C "$SRC" fetch -q origin "$COMMIT" 2>/dev/null || true
git -C "$SRC" checkout -q --force "$COMMIT"

patch_line() { # file, exact old text, new text
  grep -qF -- "$2" "$SRC/$1" || { echo "kiosk patch no longer matches $1: '$2'"; exit 1; }
  python3 - "$SRC/$1" "$2" "$3" <<'PY'
import sys; p, old, new = sys.argv[1:]; s = open(p, encoding="utf-8").read(); open(p, "w", encoding="utf-8").write(s.replace(old, new, 1))
PY
}
patch_line src/App.tsx "const FRAME_PADDING = 32" "const FRAME_PADDING = 0"
patch_line src/App.tsx "const FRAME_HEADER_H = 100" "const FRAME_HEADER_H = 0"
patch_line src/App.tsx "const gap = 40" "const gap = 0"
patch_line src/App.tsx 'className="p-4"' 'className=""'
# Older head-unit WebViews: lower JS syntax and CSS for Chrome 70-era engines (the original targets Chrome 111+)
patch_line vite.config.ts "plugins: [react(), tailwindcss()]," "plugins: [react(), tailwindcss()],
  build: { target: ['es2017', 'chrome70'], cssTarget: ['chrome70'] },"
grep -qF "ivi-kiosk" "$SRC/src/index.css" || printf '\n/* ivi-kiosk */\n.github-link { display: none !important; }\nbody { background: #000; }\n' >> "$SRC/src/index.css"

(cd "$SRC" && npm ci --no-audit --no-fund && npx vite build --base ./ --outDir "$OUT" --emptyOutDir)
python3 -I "$HERE/compat/unwrap_layers.py" "$OUT"/assets/*.css
cp "$HERE/compat/polyfills.js" "$OUT/polyfills.js"
python3 - "$OUT/index.html" <<'PY'
import sys; p = sys.argv[1]; s = open(p, encoding="utf-8").read()
if "polyfills.js" not in s: s = s.replace("<head>", '<head>\n    <script src="./polyfills.js"></script>', 1)
open(p, "w", encoding="utf-8").write(s)
PY
echo "Web UI built into $OUT ($(du -sh "$OUT" | cut -f1))"
