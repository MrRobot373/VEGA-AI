#!/usr/bin/env bash
# Fetches the offline speech engine and its models into app/ear/ (not in git: the Hindi model is over GitHub's 100 MB limit).
#   sherpa-onnx 2.0.4 (Apache-2.0)                      https://github.com/k2-fsa/sherpa-onnx
#   AI4Bharat IndicConformer Hindi, CTC int8 (MIT)      https://huggingface.co/daxpatel235/sherpa-onnx-indicconformer-hi-ctc-int8
#   Silero VAD (MIT)                                    https://github.com/snakers4/silero-vad
#   OpenAI Whisper tiny.en, int8 (MIT)                  https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny.en
# Each file is checked against its SHA-256 so a changed upstream file is noticed, not shipped.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
lib="$here/ear/libs"; a="$here/ear/assets/ear"; mkdir -p "$lib" "$a/hi" "$a/en"
hf=https://huggingface.co
get() { # url file sha256
  if [ -s "$2" ] && echo "$3  $2" | sha256sum -c --status; then return; fi
  curl -fsSL --retry 3 -o "$2.part" "$1"; mv "$2.part" "$2"
  echo "$3  $2" | sha256sum -c --status || { echo "checksum mismatch: $2" >&2; rm -f "$2"; exit 1; }
}
get https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar "$lib/sherpa-onnx-2.0.4.aar" "1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc"
get "$hf/daxpatel235/sherpa-onnx-indicconformer-hi-ctc-int8/resolve/main/model.int8.onnx" "$a/hi/model.int8.onnx" 00da0b531b40ca5e85047d228be4737d3d2b2a7c3b02cb47b43c74a512a7db3e
get "$hf/daxpatel235/sherpa-onnx-indicconformer-hi-ctc-int8/resolve/main/tokens.txt" "$a/hi/tokens.txt" 152e58dc9469feb8f74fb006245616ad7cd91b3f7a5ace72ec53f970db10c981
get https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx "$a/silero_vad.onnx" "9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6"
get "$hf/csukuangfj/sherpa-onnx-whisper-tiny.en/resolve/main/tiny.en-encoder.int8.onnx" "$a/en/tiny.en-encoder.int8.onnx" "0ce578b827c94a961aacb8fa14b02f096504b337e5c94be37c36238cbe3e8bc6"
get "$hf/csukuangfj/sherpa-onnx-whisper-tiny.en/resolve/main/tiny.en-decoder.int8.onnx" "$a/en/tiny.en-decoder.int8.onnx" "06c0e6ff6348d427e51839219d1c886c18cfdf411e629e33f5e1679bff9c1527"
get "$hf/csukuangfj/sherpa-onnx-whisper-tiny.en/resolve/main/tiny.en-tokens.txt" "$a/en/tiny.en-tokens.txt" "306cd27f03c1a714eca7108e03d66b7dc042abe8c258b44c199a7ed9838dd930"
echo "offline ear ready: $(du -sh "$here/ear" | cut -f1)"
