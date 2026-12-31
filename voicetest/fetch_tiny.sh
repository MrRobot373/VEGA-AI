#!/usr/bin/env bash
# The listening test's own English TinyASR model; the library and the Hindi one come from app/fetch_tiny.sh, which runs first.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; app="$here/../app"; "$app/fetch_tiny.sh"
src="${TINYASR_SRC:-$app/ear/tinyasr/src}"; out="$here/tiny/assets/tiny"; mkdir -p "$out"
for m in hi-mr-ur.tzf en-ru-uk.tzf silero_vad.onnx; do gunzip -c "$src/models/$m.gz" > "$out/$m"; done
cp "$src/LICENSE" "$out/LICENSE"
(cd "$out" && sha256sum -c "$here/tiny.sha256")
