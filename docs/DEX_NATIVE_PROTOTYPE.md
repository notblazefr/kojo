# DEX + native-library loader prototype

Status: experimental implementation with an Android runtime fixture. Real Sherpa/Piper payload loading is still unproven.

## What exists

The `:engine-loader-prototype` Android library defines a host-owned plugin interface and an experimental loader using Android's `DexClassLoader`.

The loader currently:
- Requires an exact host API version and a supported device ABI.
- Resolves DEX/native payload paths canonically under one package directory.
- Checks the DEX and each declared native library against SHA-256 values supplied by a parsed manifest.
- Supplies the extracted native-library directory as `DexClassLoader.librarySearchPath`.
- Uses the host API class loader as parent so plugin implementations can implement the host-owned interface.
- Instantiates the declared entry point and calls its health check before returning it.

## Android DEX/JNI fixture

The separate `:engine-loader-fixture` module compiles two small plugin classes and a tiny JNI shared library. A Gradle task extracts the fixture classes and native libraries from its AAR, runs D8 to produce a standalone DEX, and exposes those files as instrumentation-test assets.

The instrumentation tests install the DEX and one ABI-matched `.so` into the app's private test directory, calculate their hashes, then:
1. Load the separate DEX through `NativeEnginePluginLoader`.
2. Instantiate the plugin through the host-owned interface.
3. Call a native method that returns 42, proving that the JNI library is resolved through the DexClassLoader search path.
4. Load a deliberately unhealthy plugin and verify activation is rejected and `close()` is attempted.

CI runs this instrumentation test on x86_64 Android emulators at API 29 and API 35. This is runtime evidence for the loader mechanism and fixture, not yet evidence for ARM64 hardware or Sherpa/Piper.

## Critical trust boundary

A SHA-256 value stored in the same untrusted archive does not authenticate that archive. Downloaded executable packages must be authenticated against a trusted publisher signature or pinned release metadata before the loader is called. Imported packages must be labelled untrusted and must not be silently activated.

## Remaining validation

The fixture is intentionally small and does not include a package downloader, ZIP extractor, manifest parser, publisher-signature verifier, active-version manager, or UI.

A successful fixture test does not prove that the actual Sherpa ONNX and Piper phonemizer dependencies can be packaged and loaded this way. The next real-engine experiment must build an ARM64 payload containing the actual dependency classes and native libraries, then run on ARM64 hardware.

## Release gate

Do not remove the existing Sherpa/phonemizer dependencies from `:voice` until a real ARM64 Android test loads the actual Sherpa + Piper phonemizer payload, synthesizes speech from an existing Lessac model, and passes stop/close, upgrade, and rollback tests. No APK-size reduction is claimed at this stage.
