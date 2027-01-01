#!/usr/bin/env sh
set -eu

adb wait-for-device
expected_api="${ANDROID_EXPECTED_API:-}"
if [ -z "$expected_api" ]; then
  echo "ANDROID_EXPECTED_API is required" >&2
  exit 2
fi

attempt=1
while [ "$attempt" -le 90 ]; do
  booted="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
  api="$(adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r' || true)"
  if [ "$booted" = "1" ] && [ "$api" = "$expected_api" ]; then
    echo "Emulator ready: API $api"
    adb shell settings put global window_animation_scale 0
    adb shell settings put global transition_animation_scale 0
    adb shell settings put global animator_duration_scale 0
    exit 0
  fi
  if [ "$attempt" -eq 90 ]; then
    echo "::error::Emulator did not finish booting with expected API level"
    adb devices -l || true
    adb shell getprop ro.build.version.sdk || true
    adb logcat -d -t 300 || true
    exit 1
  fi
  attempt=$((attempt + 1))
  sleep 5
done
