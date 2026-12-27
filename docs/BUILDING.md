# Building KOJO

## Requirements

- Android Studio with Android SDK Platform 36 installed.
- JDK 17.
- Gradle 9.6.0 (the CI workflow installs this exact version).
- Android SDK Build Tools installed through SDK Manager.

## Build from Android Studio

1. Open the KOJO repository folder.
2. Allow Gradle sync to complete.
3. Select the `app` run configuration.
4. Build using **Build > Make Project** or **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## Build from a terminal

From the repository root, with Gradle 9.6.0 installed and Android SDK configured:

```bash
gradle :app:assembleDebug
gradle :core:test :app:testDebugUnitTest
gradle :app:lintDebug
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

## Current foundation-build limitations

- The floating overlay service is not implemented yet.
- The KOJO activation switch is intentionally disabled until the service lifecycle is implemented.
- Voice input, command execution, phone controls, and AI integration are not implemented in this build.
- Overlay permission status is real and refreshes when returning from Android Settings.
- CI currently validates compilation, unit tests, and lint. A successful CI build does not replace testing on the Android 12 device.
