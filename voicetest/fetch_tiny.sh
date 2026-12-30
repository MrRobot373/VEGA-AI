#!/usr/bin/env bash
# Builds TinyASR (Apache-2.0, https://github.com/dkaraush/tinyasr) for Android and fetches its Hindi and English models into
# voicetest/tiny/ (not in git). Needs git, Rust (rustup) and the Android NDK: ANDROID_NDK=/path/to/ndk.
# One fixed version: the first one under Apache-2.0 whose README we read (29 December 2026).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; out="$here/tiny"; at=c2e03f2; src="${TINYASR_SRC:-$out/src}"
[ -d "$src/.git" ] || git clone -q https://github.com/dkaraush/tinyasr "$src"
[ "$(git -C "$src" rev-parse --short=7 HEAD)" = "$at" ] || git -C "$src" checkout -q "$at"
bin="$ANDROID_NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
for t in ${ABIS:-aarch64:arm64-v8a}; do
  a="${t%%:*}"; mkdir -p "$out/jniLibs/${t##*:}"; rustup target add "$a-linux-android" >/dev/null 2>&1
  (cd "$src" && CARGO_TARGET_DIR="$out/target" cargo build -q --release --features c-api --target "$a-linux-android")
  "$bin/$a-linux-android29-clang" -O2 -shared -fPIC -I"$src/include" "$here/native/tiny_jni.c" "$out/target/$a-linux-android/release/libtinyasr.a" \
    -Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,-z,max-page-size=16384 -s -lm -ldl -o "$out/jniLibs/${t##*:}/libtinyjni.so"
done
mkdir -p "$out/assets/tiny"
for m in hi-mr-ur.tzf en-ru-uk.tzf silero_vad.onnx; do gunzip -c "$src/models/$m.gz" > "$out/assets/tiny/$m"; done
cp "$src/LICENSE" "$out/assets/tiny/LICENSE"
(cd "$out/assets/tiny" && sha256sum -c "$here/tiny.sha256")
