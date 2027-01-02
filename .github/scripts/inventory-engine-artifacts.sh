#!/usr/bin/env bash
set -euo pipefail

ROOT="${GITHUB_WORKSPACE:-$(pwd)}"
OUT="$ROOT/build/modular-engine-inventory"
mkdir -p "$OUT"
SHERPA="$ROOT/voice/build/downloads/sherpa-onnx-2.0.4.aar"
test -s "$SHERPA" || { echo "Verified Sherpa AAR missing: $SHERPA" >&2; exit 1; }

{
  echo "KOJO modular engine dependency inventory"
  echo "Generated: $(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo
  echo "== Sherpa ONNX 2.0.4 AAR =="
  sha256sum "$SHERPA"
  unzip -Z1 "$SHERPA" | sort
  echo "classes.jar entries:"
  TMP_S="$(mktemp -d)"
  unzip -q "$SHERPA" classes.jar -d "$TMP_S"
  jar tf "$TMP_S/classes.jar" | sort
  rm -rf "$TMP_S"
  echo
  echo "== Piper phonemizer pinned v1.6.1 AAR =="
} > "$OUT/inventory.txt"

# Resolve only the exact Gradle module coordinates used by voice/build.gradle.kts.
# A broad filename search can silently inventory stale or unrelated artifacts.
PIPER_VERSION_DIR="$HOME/.gradle/caches/modules-2/files-2.1/com.github.csukuangfj.piper-phonemize/piper-phonemize/v1.6.1"
mapfile -t PIPER_FILES < <(find "$PIPER_VERSION_DIR" -type f -name 'piper-phonemize-v1.6.1.aar' -print 2>/dev/null | sort)
if [ "${#PIPER_FILES[@]}" -ne 1 ]; then
  echo "Expected exactly one resolved Piper phonemizer v1.6.1 AAR under $PIPER_VERSION_DIR; found ${#PIPER_FILES[@]}." >&2
  exit 1
fi

PIPER="${PIPER_FILES[0]}"
EXPECTED_PIPER_SHA256="e8cf1b31c85a199f3258144bc5c4c23b1ce942c3e5ed7fea7dd0d4227980e285"
ACTUAL_PIPER_SHA256="$(sha256sum "$PIPER" | awk '{print $1}')"
if [ "$ACTUAL_PIPER_SHA256" != "$EXPECTED_PIPER_SHA256" ]; then
  echo "Piper phonemizer v1.6.1 checksum mismatch: $ACTUAL_PIPER_SHA256" >&2
  exit 1
fi

{
  echo
  echo "-- $PIPER"
  sha256sum "$PIPER"
  unzip -Z1 "$PIPER" | sort
  TMP_P="$(mktemp -d)"
  if unzip -Z1 "$PIPER" | grep -Fxq "classes.jar"; then
    unzip -q "$PIPER" classes.jar -d "$TMP_P"
    jar tf "$TMP_P/classes.jar" | sort
  fi
  rm -rf "$TMP_P"
} >> "$OUT/inventory.txt"
cp "$PIPER" "$OUT/$(basename "$PIPER")"

{
  echo
  echo "== Sherpa native entries =="
  unzip -Z1 "$SHERPA" | grep -E '^jni/[^/]+/.*[.]so$' | sort || true
  echo
  echo "== Piper native entries =="
  unzip -Z1 "$PIPER" | grep -E '(^jni/[^/]+/.*[.]so$|[.]so$)' | sort || true
} >> "$OUT/inventory.txt"

# Inspect ELF DT_NEEDED entries using the Android NDK toolchain.
NDK_ROOT="${ANDROID_HOME:-$HOME/Android/Sdk}/ndk"
# NDK toolchain utilities may be symlinks; do not restrict discovery to regular files.
READELF="$(find "$NDK_ROOT" -name llvm-readelf -print 2>/dev/null | sort | tail -n 1)"
if [ -z "$READELF" ] || [ ! -x "$READELF" ]; then
  echo "Android NDK llvm-readelf was not found or is not executable under $NDK_ROOT." >&2
  echo "Available NDK toolchain candidates:" >&2
  find "$NDK_ROOT" \( -name 'llvm-read*' -o -name 'llvm-readelf*' \) -print 2>/dev/null | head -n 20 >&2 || true
  exit 1
fi
{
  echo
  echo "== ELF dynamic dependencies (DT_NEEDED) =="
  for ARTIFACT in "$SHERPA" "$PIPER"; do
    while IFS= read -r ENTRY; do
      [[ "$ENTRY" == *.so ]] || continue
      TMP_ELF="$(mktemp -d)"
      unzip -q "$ARTIFACT" "$ENTRY" -d "$TMP_ELF"
      ELF="$TMP_ELF/$ENTRY"
      if [ -s "$ELF" ]; then
        echo "-- $(basename "$ARTIFACT"):$ENTRY"
        "$READELF" -d "$ELF" | grep -E 'NEEDED|SONAME' || true
      fi
      rm -rf "$TMP_ELF"
    done < <(unzip -Z1 "$ARTIFACT")
  done
} >> "$OUT/inventory.txt"

echo "Inventory written to $OUT/inventory.txt"
