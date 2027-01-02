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
  echo "== Piper phonemizer resolved artifact(s) =="
} > "$OUT/inventory.txt"

CACHE="$HOME/.gradle/caches/modules-2/files-2.1"
mapfile -t PIPER_FILES < <({ find "$CACHE" -type f -iname '*piper*phonemize*.aar'; find "$CACHE" -type f -iname '*piper*phonemize*.jar'; } | sort)
if [ "${#PIPER_FILES[@]}" -eq 0 ]; then
  echo "No resolved Piper phonemizer AAR/JAR found in Gradle cache." >&2
  exit 1
fi

for ARTIFACT in "${PIPER_FILES[@]}"; do
  {
    echo
    echo "-- $ARTIFACT"
    sha256sum "$ARTIFACT"
    if [[ "$ARTIFACT" == *.aar ]]; then
      unzip -Z1 "$ARTIFACT" | sort
      TMP_P="$(mktemp -d)"
      if unzip -Z1 "$ARTIFACT" | grep -Fxq "classes.jar"; then unzip -q "$ARTIFACT" classes.jar -d "$TMP_P"; jar tf "$TMP_P/classes.jar" | sort; fi
      rm -rf "$TMP_P"
    else
      jar tf "$ARTIFACT" | sort
    fi
  } >> "$OUT/inventory.txt"
  cp "$ARTIFACT" "$OUT/$(basename "$ARTIFACT")"
done

{
  echo
  echo "== Sherpa native entries =="
  unzip -Z1 "$SHERPA" | grep -E '^jni/[^/]+/.*[.]so$' | sort || true
  echo
  echo "== Piper native entries =="
  for ARTIFACT in "${PIPER_FILES[@]}"; do
    if [[ "$ARTIFACT" == *.aar ]]; then
      echo "-- $(basename "$ARTIFACT")"
      unzip -Z1 "$ARTIFACT" | grep -E '(^jni/[^/]+/.*[.]so$|[.]so$)' | sort || true
    fi
  done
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
  for ARTIFACT in "$SHERPA" "${PIPER_FILES[@]}"; do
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
