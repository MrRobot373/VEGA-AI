#!/usr/bin/env bash
# Fetches the offline speech engine and its models into app/ear/ (not in git: the Hindi model is over GitHub's 100 MB limit).
#   sherpa-onnx 2.0.4 (Apache-2.0)                      https://github.com/k2-fsa/sherpa-onnx
#   AI4Bharat IndicConformer Hindi, CTC int8 (MIT)      https://huggingface.co/daxpatel235/sherpa-onnx-indicconformer-hi-ctc-int8
#   Silero VAD (MIT)                                    https://github.com/snakers4/silero-vad
#   GTCRN noise remover (MIT)                           https://github.com/Xiaobin-Rong/gtcrn (k2-fsa's export)
# Shruti and Parakeet are only for the listening test (voicetest), which compares with them; Gem itself listens with TinyASR (fetch_tiny.sh).
#   Udgam Labs Shruti Hindi, int8 (Apache-2.0)          https://huggingface.co/udgamlabs/Shruti-ONNX
#   3D-Speaker CAM++, who is speaking (Apache-2.0)      https://github.com/modelscope/3D-Speaker (k2-fsa's export)
#   NVIDIA Parakeet TDT-CTC 110M, int8 (CC BY 4.0)      https://huggingface.co/nvidia/parakeet-tdt_ctc-110m (k2-fsa's export)
# Each file is checked against its SHA-256 so a changed upstream file is noticed, not shipped.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
lib="$here/ear/libs"; a="$here/ear/assets/ear"; c="$here/ear/compare/ear"; mkdir -p "$lib" "$a/hi" "$c/en" "$c/mix"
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
get https://github.com/k2-fsa/sherpa-onnx/releases/download/speech-enhancement-models/gtcrn_simple.onnx "$a/clean.onnx" e77603ac0c23dac3227dd2d7135b3a585cbee2679048aecfa886657d3ae1b534
get "$hf/udgamlabs/Shruti-ONNX/resolve/main/hi/sherpa-onnx/preprocess.onnx" "$c/mix/preprocess.onnx" 859b1bac985a6c0a9bff5b0ee520779e5ed14adbdcbe9188c664d3e918fb2203
get "$hf/udgamlabs/Shruti-ONNX/resolve/main/hi/sherpa-onnx/encode.onnx" "$c/mix/encode.onnx" 7ea1ff910d43a70463bc1938cc8dc75438df851787de9bd0ada84c9d6e427754
get "$hf/udgamlabs/Shruti-ONNX/resolve/main/hi/sherpa-onnx/uncached_decode.onnx" "$c/mix/uncached_decode.onnx" e28312e760ac79dad7e28046ba4dabfb9b1adb6d8b01bef8059bd9c71b5242be
get "$hf/udgamlabs/Shruti-ONNX/resolve/main/hi/sherpa-onnx/cached_decode.onnx" "$c/mix/cached_decode.onnx" 5bf4a6cd95a15bea7506f1bc6c159a42c4ef9a8ed3fc1239e66ee19de4e1b0b3
get "$hf/udgamlabs/Shruti-ONNX/resolve/main/hi/sherpa-onnx/tokens.txt" "$c/mix/tokens.txt" 7dde32df5c450b1cc7440bd614625d9ba57aaedcb9c6d4dc0e3fedbca2f116c8
# Who is speaking: only for Gem IVI, so in a folder of its own.
mkdir -p "$here/ear/who/ear"
get https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx "$here/ear/who/ear/who.onnx" 98daf9bcf1c8abf3db374fec4c27a5eda7c58705bb3f180d057b085a72a88bb5
# Parakeet comes as one archive; its files are checked one by one, before and after.
en="
0f35509ddeb9b39002fb077d979a9fe74f06eb0bc4dd5c34f512f82e5111d657  encoder.int8.onnx
f7c331c5504c2e593c76ed22b728e3f554af6c4a383dde862e719ced08b1da19  decoder.int8.onnx
bf7dff69e9f2cdbe9943d70da358f38b361c115ba0105bae7e908e0d6ec782f6  joiner.int8.onnx
450e56bd2f036fe5b6aa821865838cc5aa9d8b0106134ce9a9ba0664abe6cd10  tokens.txt"
if ! (cd "$c/en" && echo "$en" | sed 1d | sha256sum -c --status 2>/dev/null); then
  get https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-parakeet_tdt_transducer_110m-en-36000-int8.tar.bz2 "$here/ear/parakeet.tar.bz2" f628312e9fdf8686374cb01a69425c41732529d540860311f16f37cbc32cfe9b
  t="$(mktemp -d)"; tar xjf "$here/ear/parakeet.tar.bz2" -C "$t"
  for f in encoder.int8.onnx decoder.int8.onnx joiner.int8.onnx tokens.txt; do mv "$(find "$t" -name "$f" | head -1)" "$c/en/$f"; done
  rm -rf "$t" "$here/ear/parakeet.tar.bz2"
  (cd "$c/en" && echo "$en" | sed 1d | sha256sum -c --status) || { echo "checksum mismatch: Parakeet" >&2; exit 1; }
fi
rm -f "$c"/en/tiny.en-*          # the English ear of earlier builds
echo "offline ear ready: $(du -sh "$here/ear" | cut -f1)"
