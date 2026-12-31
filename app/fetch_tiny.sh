#!/usr/bin/env bash
# Builds TinyASR (Apache-2.0, https://github.com/dkaraush/tinyasr), the ear that hears commands, for Android and unpacks its
# Hindi and English models into app/ear/ (not in git). Needs git, Rust (rustup) and the Android NDK: ANDROID_NDK=/path/to/ndk.
# One fixed version: the first one under Apache-2.0 whose README we read (29 December 2026).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; out="$here/ear/tinyasr"; at=c2e03f2; src="${TINYASR_SRC:-$out/src}"
[ -d "$src/.git" ] || git clone -q https://github.com/dkaraush/tinyasr "$src"
[ "$(git -C "$src" rev-parse --short=7 HEAD)" = "$at" ] || git -C "$src" checkout -q "$at"
bin="$ANDROID_NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"; target="${CARGO_TARGET_DIR:-$out/target}"
for t in ${ABIS:-aarch64:arm64-v8a}; do
  a="${t%%:*}"; jni="$here/ear/jniLibs${JNI_SUFFIX:-}/${t##*:}"; mkdir -p "$jni"
  if [ ! -s "$target/$a-linux-android/release/libtinyasr.a" ]; then
    rustup target add "$a-linux-android" >/dev/null 2>&1
    (cd "$src" && CARGO_TARGET_DIR="$target" cargo build -q --release --features c-api --target "$a-linux-android")
  fi
  "$bin/$a-linux-android29-clang" -O2 -shared -fPIC -I"$src/include" "$here/native/tiny_jni.c" "$target/$a-linux-android/release/libtinyasr.a" \
    -Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,-z,max-page-size=16384 -s -lm -ldl -o "$jni/libtinyjni.so"
done
m="$here/ear/assets/ear/tiny"; mkdir -p "$m"
gunzip -c "$src/models/hi-mr-ur.tzf.gz" > "$m/hi.tzf"; gunzip -c "$src/models/en-es-it-pt.tzf.gz" > "$m/en.tzf"; gunzip -c "$src/models/silero_vad.bin.gz" > "$m/vad.onnx"
cp "$src/LICENSE" "$m/LICENSE"
(cd "$m" && sha256sum -c "$here/tiny.sha256")
