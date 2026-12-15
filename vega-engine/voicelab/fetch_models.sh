#!/usr/bin/env bash
# Puts everything the Voice Lab APK needs into assets-gen/ and libs/. Run from the repository root:
#   bash vega-engine/voicelab/fetch_models.sh
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; eng="$here/.."
a="$here/assets-gen"; rm -f "$a/nlu/vega_nlu.int8.onnx"; mkdir -p "$a/indic" "$a/nlu" "$a/voice" "$here/libs"
hf=https://huggingface.co
[ -s "$a/indic/model.int8.onnx" ] || curl -fL -o "$a/indic/model.int8.onnx" "$hf/Yassharth/indicconformer-hi-ctc-edge/resolve/main/model.int8.onnx"
[ -s "$a/indic/tokens.txt" ] || curl -fL -o "$a/indic/tokens.txt" "$hf/Yassharth/indicconformer-hi-ctc-edge/resolve/main/tokens.txt"
[ -s "$here/libs/sherpa-onnx-2.0.4.aar" ] || curl -fL -o "$here/libs/sherpa-onnx-2.0.4.aar" https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar
cp "$eng/models/nlu-v4/vega_nlu.f32.bin" "$eng/models/nlu-v4/vocab.tsv" "$eng/models/nlu-v4/labels.json" "$a/nlu/"
cp "$eng/models/voice-v1/sound_pool.tsv" "$eng/models/voice-v1/lexicon.tsv" "$eng/models/voice-v1/english_keys.txt" "$a/voice/"
mkdir -p "$a/whisper"
for f in tiny.en-encoder.int8.onnx tiny.en-decoder.int8.onnx tiny.en-tokens.txt; do
  [ -s "$a/whisper/$f" ] || curl -fL -o "$a/whisper/$f" "$hf/csukuangfj/sherpa-onnx-whisper-tiny.en/resolve/main/$f"
done
[ -d "$eng/voicelab/bench" ] && rm -rf "$a/bench" && cp -r "$eng/voicelab/bench" "$a/bench"
echo "assets ready: $(du -sh "$a" | cut -f1)"
