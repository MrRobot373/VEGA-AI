#!/usr/bin/env bash
# Installs the on-device AI model (Qwen3 0.6B, LiteRT-LM format, Apache-2.0) into VEGA on a connected head unit or tablet.
# The model is ~614 MB, so it is not bundled in the APK. Needs a debug build of VEGA (uses `run-as`) and a 64-bit device
# (LiteRT-LM ships arm64-v8a and x86_64 only). VEGA loads it on its next start; Settings → Troubleshooting shows the state.
#
# Usage: scripts/install_llm_model.sh [model.litertlm]
#        (no argument: downloads the int8 file from Hugging Face; the int4 file measured clearly worse, see docs/llm/README.md)
set -euo pipefail
ADB=${ADB:-adb}
PKG=com.vega.ivi
URL=https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm
SRC=${1:-}

if [ -z "$SRC" ]; then
  SRC=${TMPDIR:-/tmp}/Qwen3-0.6B.litertlm
  [ -s "$SRC" ] || { echo "Downloading $URL"; curl -fL --retry 3 -o "$SRC" "$URL"; }
fi
[ -s "$SRC" ] || { echo "No model file at $SRC"; exit 1; }

abi=$($ADB shell getprop ro.product.cpu.abi | tr -d '\r')
case "$abi" in arm64-v8a|x86_64) ;; *) echo "Device ABI is $abi: LiteRT-LM needs arm64-v8a or x86_64."; exit 1;; esac

name=$(basename "$SRC")
echo "Pushing $name ($(du -h "$SRC" | cut -f1)) ..."
$ADB push "$SRC" "/data/local/tmp/$name" >/dev/null
$ADB shell "run-as $PKG sh -c 'mkdir -p files/models/llm && rm -f files/models/llm/*.litertlm && cp /data/local/tmp/$name files/models/llm/'"
$ADB shell rm -f "/data/local/tmp/$name"
$ADB shell am force-stop $PKG
echo "Installed. Start VEGA; Settings → Troubleshooting → 'On-device AI' shows when it is ready."
