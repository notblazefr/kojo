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

# The emulator runner can report emulator-5554 as "offline" while Android is
# still booting. A single wait-for-device is not sufficient in that state:
# explicitly ask ADB to reconnect offline transports throughout the boot wait.
if ! timeout 180s adb wait-for-device; then
  echo "::warning::ADB transport did not become available immediately; entering recovery loop."
fi

attempt=1
max_attempts=180
while [ "$attempt" -le "$max_attempts" ]; do
  if [ $((attempt % 5)) -eq 0 ]; then
    adb reconnect offline >/dev/null 2>&1 || true
  fi

  booted="$(timeout 12s adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
  api="$(timeout 12s adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r' || true)"

  if [ "$booted" = "1" ] && [ "$api" = "$expected_api" ]; then
    echo "Emulator ready: API $api (attempt $attempt)"
    timeout 10s adb shell settings put global window_animation_scale 0 || true
    timeout 10s adb shell settings put global transition_animation_scale 0 || true
    timeout 10s adb shell settings put global animator_duration_scale 0 || true
    exit 0
  fi

  if [ "$attempt" -eq "$max_attempts" ]; then
    echo "::error::Emulator did not finish booting with expected API level $expected_api (last observed API: ${api:-unknown}, boot: ${booted:-unknown})"
    diagnostics
    exit 1
  fi

  if [ $((attempt % 30)) -eq 0 ]; then
    echo "Still waiting for API $expected_api emulator (attempt $attempt/$max_attempts; API=${api:-unknown}; boot=${booted:-unknown})"
    adb devices -l || true
  fi

  attempt=$((attempt + 1))
  sleep 5
done

echo "::error::Emulator readiness loop exited unexpectedly"
diagnostics
exit 1
