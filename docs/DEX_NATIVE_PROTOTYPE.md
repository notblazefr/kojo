# DEX + native-library loader prototype

Status: experimental implementation; not yet proven on a device.

## What exists

The `:engine-loader-prototype` Android library defines a host-owned plugin interface and an experimental loader using Android's `DexClassLoader`.

The loader currently:
- Requires an exact host API version and a supported device ABI.
- Resolves DEX/native payload paths canonically under one package directory.
- Checks the DEX and each declared native library against SHA-256 values supplied by a parsed manifest.
- Supplies the extracted native-library directory as `DexClassLoader.librarySearchPath`.
- Uses the host API class loader as parent so plugin implementations can implement the host-owned interface.
- Instantiates the declared entry point and calls its health check before returning it.

The prototype intentionally does not yet include a package downloader, ZIP extractor, manifest parser, publisher-signature verifier, active-version manager, or UI.

## Critical trust boundary

A SHA-256 value stored in the same untrusted archive does not authenticate that archive. Downloaded executable packages must be authenticated against a trusted publisher signature or pinned release metadata before the loader is called. Imported packages must be labelled untrusted and must not be silently activated.

## Required next experiment

Build a minimal plugin DEX that implements `KojoEnginePlugin` and declares a JNI method backed by a tiny ARM64 shared library. Package the DEX and extracted `.so` into the expected private directory layout, then run an Android instrumentation test that:

1. Loads the DEX through `NativeEnginePluginLoader`.
2. Instantiates the plugin through the parent-visible host interface.
3. Calls a JNI method to prove the native library is found through the class loader's library search path.
4. Exercises a failing health check and verifies the loader refuses activation.
5. Repeats on the minimum supported Android version and a current Android version, on ARM64 hardware.

A JVM unit test or successful Gradle build is not proof that Android's runtime can load the real Sherpa + phonemizer dependencies this way.

## Release gate

Do not remove the existing Sherpa/phonemizer dependencies from `:voice` until a real ARM64 Android test loads the actual Sherpa + Piper phonemizer payload, synthesizes speech from an existing Lessac model, and passes stop/close, upgrade, and rollback tests. No APK-size reduction is claimed at this stage.
