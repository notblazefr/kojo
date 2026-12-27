# Building KOJO

## Requirements

- Android Studio with Android SDK Platform 36 installed.
- JDK 17.
- JDK 17 (the Gradle wrapper downloads the pinned Gradle 9.6.0 distribution automatically).
- Android SDK Build Tools installed through SDK Manager.

## Build from Android Studio

1. Open the KOJO repository folder.
2. Allow Gradle sync to complete.
3. Select the `app` run configuration.
4. Build using **Build > Make Project** or **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## Build from a terminal

From the repository root, with Java 17 and Android SDK configured:

```bash
./gradlew :app:assembleDebug
./gradlew :core:test :app:testDebugUnitTest
./gradlew :app:lintDebug
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

## Current foundation-build limitations

- The floating overlay service is not implemented yet.
- The KOJO activation switch is intentionally disabled until the service lifecycle is implemented.
- Voice input, command execution, phone controls, and AI integration are not implemented in this build.
- Overlay permission status is real and refreshes when returning from Android Settings.
- CI currently validates compilation, unit tests, and lint. A successful CI build does not replace testing on the Android 12 device.


The Gradle wrapper scripts and wrapper JAR are committed so the same pinned build can be run locally and in CI.
