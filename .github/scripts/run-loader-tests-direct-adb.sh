#!/usr/bin/env bash
set -euo pipefail

expected_api="${ANDROID_EXPECTED_API:?ANDROID_EXPECTED_API is required}"
adb start-server >/dev/null
adb wait-for-device
actual_api="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
if [[ "$actual_api" != "$expected_api" ]]; then
  echo "::error::Expected Android API $expected_api, connected device reports $actual_api"
  adb devices -l
  exit 1
fi

echo "Connected emulator: API $actual_api"
adb shell getprop ro.product.cpu.abi
adb shell getprop ro.build.version.release

# Build the library's instrumentation APK, including the generated DEX/JNI fixture assets.
./gradlew :engine-loader-prototype:assembleDebugAndroidTest --no-daemon --stacktrace

test_apk="$(find engine-loader-prototype/build/outputs/apk/androidTest -type f -name '*-androidTest.apk' -print -quit)"
if [[ -z "$test_apk" || ! -s "$test_apk" ]]; then
  echo "::error::Instrumentation APK was not produced"
  find engine-loader-prototype/build/outputs -maxdepth 6 -type f -print || true
  exit 1
fi

apkanalyzer="$ANDROID_HOME/cmdline-tools/latest/bin/apkanalyzer"
if [[ ! -x "$apkanalyzer" ]]; then
  apkanalyzer="$(find "$ANDROID_HOME" -type f -name apkanalyzer -perm -u+x -print -quit)"
fi
if [[ -z "$apkanalyzer" || ! -x "$apkanalyzer" ]]; then
  echo "::error::apkanalyzer was not found in Android SDK"
  exit 1
fi

test_package="$("$apkanalyzer" manifest application-id "$test_apk")"
instrumentation="$("$apkanalyzer" manifest instrumentation "$test_apk")"
runner_class="$(printf '%s\n' "$instrumentation" | sed -n "s/.*name='\\([^']*\\)'.*/\\1/p" | head -n1)"
if [[ -z "$test_package" || -z "$runner_class" ]]; then
  echo "::error::Could not read instrumentation package/runner from $test_apk"
  echo "$instrumentation"
  exit 1
fi

echo "Installing instrumentation APK: $test_apk"
adb install -r "$test_apk"
echo "Launching instrumentation directly through ADB: $test_package/$runner_class"
set +e
adb shell am instrument -w -r "$test_package/$runner_class"
status=$?
set -e
if [[ "$status" -ne 0 ]]; then
  echo "::error::Instrumentation runner failed with exit code $status"
  adb logcat -d -t 500 || true
  exit "$status"
fi
