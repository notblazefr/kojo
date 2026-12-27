# Building KOJO

## Build environment

- JDK 17.
- Gradle 9.6.0 through the committed Gradle Wrapper.
- Android Gradle Plugin 9.4.1.
- Android SDK Platform 37.1 for compilation.
- Android SDK Build Tools 36.0.0.
- Minimum supported Android version: Android 10 (API 29).
- Current real-device test baseline: Android 12 (API 31).

The compile SDK is intentionally newer than the minimum and target SDK. This gives the project access to the APIs required by current AndroidX/Compose dependencies without raising the minimum Android version or opting into newer target-SDK runtime behavior.

## GitHub Actions build (recommended project workflow)

KOJO's GitHub Actions workflow builds the debug APK, runs unit tests, and runs Android lint. Open the repository's **Actions** tab, select the latest **Android CI** run for the phase-0/android-foundation branch, and download the kojo-debug-apk artifact after the run succeeds. Extract the ZIP and install app-debug.apk on the Android test device.

The repository is private, so sign in to GitHub with an account that has repository access.

## Build from Android Studio

1. Open the KOJO repository folder.
2. Allow Gradle sync to complete.
3. Select the app run configuration.
4. Build using **Build > Make Project** or **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## Build from a terminal

From the repository root, with Java 17 and Android SDK Platform 37.1 configured:

Windows:

```bat
gradlew.bat :app:assembleDebug
gradlew.bat :core:test :app:testDebugUnitTest
gradlew.bat :app:lintDebug
```

Linux/macOS:

```bash
./gradlew :app:assembleDebug
./gradlew :core:test :app:testDebugUnitTest
./gradlew :app:lintDebug
```

The debug APK is produced at app/build/outputs/apk/debug/app-debug.apk.

## Current foundation-build limitations

- The floating overlay service is not implemented yet.
- The KOJO activation switch is intentionally disabled until the service lifecycle is implemented.
- Voice input, command execution, phone controls, and AI integration are not implemented in this build.
- Overlay permission status is real and refreshes when returning from Android Settings.
- CI compilation, unit tests, and lint do not replace testing on the Android 12 device.

The Gradle wrapper scripts and wrapper JAR are committed so the same pinned Gradle build can be run locally and in CI.
