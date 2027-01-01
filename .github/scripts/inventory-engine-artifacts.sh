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
  echo
  echo "== Piper phonemizer resolved artifact(s) =="
} > "$OUT/inventory.txt"

CACHE="$HOME/.gradle/caches/modules-2/files-2.1"
mapfile -t PIPER_FILES < <(find "$CACHE" -type f -iname '*piper*phonemize*' | grep -Ei '\.(aar|jar)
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
    else
      jar tf "$ARTIFACT" | sort
    fi
  } >> "$OUT/inventory.txt"
  NAME="$(basename "$ARTIFACT")"
  cp "$ARTIFACT" "$OUT/$NAME"
done

{
  echo
  echo "== Sherpa native entries =="
  unzip -Z1 "$SHERPA" | grep -E '^jni/[^/]+/.*\.so$' | sort || true
  echo
  echo "== Piper native entries =="
  for ARTIFACT in "${PIPER_FILES[@]}"; do
    if [[ "$ARTIFACT" == *.aar ]]; then
      echo "-- $(basename "$ARTIFACT")"
      unzip -Z1 "$ARTIFACT" | grep -E '(^jni/[^/]+/.*\.so$|\.so$)' | sort || true
    fi
  done
} >> "$OUT/inventory.txt"

echo "Inventory written to $OUT/inventory.txt"
 | sort)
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
    else
      jar tf "$ARTIFACT" | sort
    fi
  } >> "$OUT/inventory.txt"
  NAME="$(basename "$ARTIFACT")"
  cp "$ARTIFACT" "$OUT/$NAME"
done

{
  echo
  echo "== Sherpa native entries =="
  unzip -Z1 "$SHERPA" | grep -E '^jni/[^/]+/.*\.so$' | sort || true
  echo
  echo "== Piper native entries =="
  for ARTIFACT in "${PIPER_FILES[@]}"; do
    if [[ "$ARTIFACT" == *.aar ]]; then
      echo "-- $(basename "$ARTIFACT")"
      unzip -Z1 "$ARTIFACT" | grep -E '(^jni/[^/]+/.*\.so$|\.so$)' | sort || true
    fi
  done
} >> "$OUT/inventory.txt"

echo "Inventory written to $OUT/inventory.txt"
