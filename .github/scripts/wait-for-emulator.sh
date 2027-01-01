#!/usr/bin/env sh
set -eu

expected_api="${ANDROID_EXPECTED_API:-}"
if [ -z "$expected_api" ]; then
  echo "ANDROID_EXPECTED_API is required" >&2
  exit 2
fi

diagnostics() {
  echo "::group::Emulator diagnostics"
  adb devices -l || true
  timeout 8s adb shell getprop ro.build.version.sdk || true
  timeout 8s adb shell getprop sys.boot_completed || true
  timeout 12s adb logcat -d -t 300 || true
  echo "::endgroup::"
}

if ! timeout 120s adb wait-for-device; then
  echo "::error::ADB device did not become available within 120 seconds"
  diagnostics
  exit 1
fi

attempt=1
while [ "$attempt" -le 90 ]; do
  booted="$(timeout 8s adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
  api="$(timeout 8s adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r' || true)"
  if [ "$booted" = "1" ] && [ "$api" = "$expected_api" ]; then
    echo "Emulator ready: API $api"
    timeout 10s adb shell settings put global window_animation_scale 0 || true
    timeout 10s adb shell settings put global transition_animation_scale 0 || true
    timeout 10s adb shell settings put global animator_duration_scale 0 || true
    exit 0
  fi
  if [ "$attempt" -eq 90 ]; then
    echo "::error::Emulator did not finish booting with expected API level $expected_api (last observed API: ${api:-unknown}, boot: ${booted:-unknown})"
    diagnostics
    exit 1
  fi
  attempt=$((attempt + 1))
  sleep 5
done

echo "::error::Emulator readiness loop exited unexpectedly"
diagnostics
exit 1
