#!/usr/bin/env sh
set -eu

expected_api="${ANDROID_EXPECTED_API:-}"
if [ -z "$expected_api" ]; then
  echo "ANDROID_EXPECTED_API is required" >&2
  exit 2
fi

max_attempts="${ANDROID_WAIT_MAX_ATTEMPTS:-180}"
stable_required=3
stable=0

diagnostics() {
  echo "::group::Emulator diagnostics"
  adb devices -l || true
  timeout 8s adb -s emulator-5554 get-state || true
  timeout 8s adb -s emulator-5554 shell getprop ro.build.version.sdk || true
  timeout 8s adb -s emulator-5554 shell getprop sys.boot_completed || true
  timeout 12s adb -s emulator-5554 logcat -d -t 300 || true
  echo "::endgroup::"
}

adb start-server >/dev/null 2>&1 || true
attempt=1
while [ "$attempt" -le "$max_attempts" ]; do
  state="$(timeout 8s adb -s emulator-5554 get-state 2>/dev/null | tr -d '\r' || true)"

  if [ "$state" = "device" ]; then
    booted="$(timeout 8s adb -s emulator-5554 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
    api="$(timeout 8s adb -s emulator-5554 shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r' || true)"
    if [ "$booted" = "1" ] && [ "$api" = "$expected_api" ]; then
      stable=$((stable + 1))
      if [ "$stable" -ge "$stable_required" ]; then
        echo "Emulator stable and ready: API $api ($stable_required consecutive probes)"
        exit 0
      fi
    else
      stable=0
    fi
  else
    stable=0
  fi

  if [ $((attempt % 5)) -eq 0 ]; then
    adb reconnect offline >/dev/null 2>&1 || true
  fi

  # Recover the host ADB server if an emulator transport remains offline.
  if [ $((attempt % 30)) -eq 0 ]; then
    echo "ADB recovery checkpoint $attempt/$max_attempts (state=${state:-unknown}, stable=$stable)"
    adb devices -l || true
    adb kill-server >/dev/null 2>&1 || true
    sleep 2
    adb start-server >/dev/null 2>&1 || true
    adb reconnect offline >/dev/null 2>&1 || true
  fi

  if [ "$attempt" -eq "$max_attempts" ]; then
    echo "::error::Emulator did not remain stable at expected API $expected_api"
    diagnostics
    exit 1
  fi

  attempt=$((attempt + 1))
  sleep 5
done

echo "::error::Emulator readiness loop exited unexpectedly"
diagnostics
exit 1
