#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
export PATH="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to Android NDK r27c}/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH"
ROOT="$PWD"
build_native() {
  local arch="$1" abi="$2" location="$ROOT/build/native/$1"
  mkdir -p "$location" "app/src/main/jniLibs/$abi"
  cp -r engine/src/. "$location/"
  (cd "$location" && make -j"${JOBS:-4}" all ARCH="$arch" COMP=ndk EXTRACXXFLAGS=-DNNUE_EMBEDDING_OFF EXTRALDFLAGS="-static -Wl,-z,max-page-size=16384") > "$location/log" 2>&1 || { tail -24 "$location/log"; exit 1; }
  llvm-strip "$location/stockfish" -o "app/src/main/jniLibs/$abi/libstockfish.so"
  echo "Built $abi"
}
build_native armv8 arm64-v8a
build_native x86-64 x86_64
build_native armv7-neon armeabi-v7a
