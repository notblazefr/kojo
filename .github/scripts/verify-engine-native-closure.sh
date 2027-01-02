#!/usr/bin/env bash
set -euo pipefail

APK="${1:?Usage: verify-engine-native-closure.sh <apk> [abi] [min-api]}"
ABI="${2:-arm64-v8a}"
MIN_API="${3:-29}"
test -s "$APK" || { echo "::error::APK not found: $APK" >&2; exit 1; }

NDK_ROOT="${ANDROID_HOME:-$HOME/Android/Sdk}/ndk"
READELF="$(find "$NDK_ROOT" -name llvm-readelf -type f -print 2>/dev/null | sort | tail -n 1)"
test -n "$READELF" && test -x "$READELF" || {
  echo "::error::Android NDK llvm-readelf not found under $NDK_ROOT" >&2
  exit 1
}

HOST_TAG="linux-x86_64"
SYSROOT="$NDK_ROOT/27.2.12479018/toolchains/llvm/prebuilt/$HOST_TAG/sysroot/usr/lib/aarch64-linux-android/$MIN_API"
if [ ! -d "$SYSROOT" ]; then
  NDK_DIR="$(find "$NDK_ROOT" -mindepth 1 -maxdepth 1 -type d | sort | tail -n 1)"
  SYSROOT="$NDK_DIR/toolchains/llvm/prebuilt/$HOST_TAG/sysroot/usr/lib/aarch64-linux-android/$MIN_API"
fi
test -d "$SYSROOT" || {
  echo "::error::Android NDK API $MIN_API sysroot not found: $SYSROOT" >&2
  exit 1
}

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
unzip -q "$APK" "lib/$ABI/*.so" -d "$TMP"
LIB_DIR="$TMP/lib/$ABI"
mapfile -t LIBS < <(find "$LIB_DIR" -maxdepth 1 -type f -name '*.so' -print | sort)
test "${#LIBS[@]}" -gt 0 || { echo "::error::No native libraries found for $ABI in $APK" >&2; exit 1; }

for REQUIRED in libsherpa-onnx-jni.so libsherpa-onnx-c-api.so libsherpa-onnx-cxx-api.so libonnxruntime.so libpiper-phonemize-jni.so; do
  test -s "$LIB_DIR/$REQUIRED" || {
    echo "::error::Required engine native library missing from $APK: $REQUIRED" >&2
    exit 1
  }
done

declare -A PACKAGED_SONAMES=()
for LIB in "${LIBS[@]}"; do
  SONAME="$("$READELF" -d "$LIB" | sed -n 's/.*(SONAME).*Library soname: \[\([^]]*\)\].*/\1/p' | head -n 1)"
  [ -n "$SONAME" ] || SONAME="$(basename "$LIB")"
  if [ -n "${PACKAGED_SONAMES[$SONAME]:-}" ]; then
    echo "::error::Duplicate packaged ELF SONAME $SONAME: ${PACKAGED_SONAMES[$SONAME]} and $(basename "$LIB")" >&2
    exit 1
  fi
  PACKAGED_SONAMES["$SONAME"]="$(basename "$LIB")"
done

CHECKED=0
for LIB in "${LIBS[@]}"; do
  while IFS= read -r NEEDED; do
    [ -n "$NEEDED" ] || continue
    CHECKED=$((CHECKED + 1))
    if [ -n "${PACKAGED_SONAMES[$NEEDED]:-}" ]; then
      continue
    fi
    if find "$SYSROOT" -type f -o -type l | grep -Fq "/$NEEDED"; then
      continue
    fi
    echo "::error::Unresolved DT_NEEDED '$NEEDED' from $(basename "$LIB") for $ABI (not packaged and not in Android API $MIN_API NDK sysroot)" >&2
    exit 1
  done < <("$READELF" -d "$LIB" | sed -n 's/.*Shared library: \[\([^]]*\)\].*/\1/p')
done

echo "$ABI native dependency closure passed: ${#LIBS[@]} packaged libraries, $CHECKED DT_NEEDED edges resolved against APK or Android API $MIN_API system libraries."
