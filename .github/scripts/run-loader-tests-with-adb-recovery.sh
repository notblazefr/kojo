#!/usr/bin/env bash
set -euo pipefail

log_file="${RUNNER_TEMP:-/tmp}/kojo-loader-instrumentation-${ANDROID_EXPECTED_API:-unknown}.log"
gradle_status=0

for attempt in 1 2; do
  echo "::group::DEX/JNI instrumentation attempt $attempt"
  set +e
  ./gradlew :engine-loader-prototype:connectedDebugAndroidTest --no-daemon --stacktrace --info 2>&1 | tee "$log_file"
  gradle_status=${PIPESTATUS[0]}
  set -e
  echo "::endgroup::"

  if [ "$gradle_status" -eq 0 ]; then
    exit 0
  fi

  # Retry only known ADB/emulator discovery failures. Assertion and compilation
  # failures must remain failures and must not be hidden by a second run.
  if [ "$attempt" -eq 1 ] && grep -Eq 'No compatible devices connected|ShellCommandUnresponsiveException' "$log_file"; then
    echo "::warning::Instrumentation was blocked by ADB transport/property discovery; restarting ADB and retrying once."
    adb kill-server >/dev/null 2>&1 || true
    sleep 2
    adb start-server >/dev/null 2>&1 || true
    adb reconnect offline >/dev/null 2>&1 || true
    ANDROID_WAIT_MAX_ATTEMPTS=60 bash .github/scripts/wait-for-emulator.sh
    continue
  fi

  echo "::error::Instrumentation failed (exit $gradle_status). Last log lines:"
  tail -n 100 "$log_file" || true
  exit "$gradle_status"
done

exit "$gradle_status"
