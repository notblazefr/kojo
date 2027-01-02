# KOJO Modular Piper Engine Package — Phase 3 Audit

Status: design/audit checkpoint. This document does not claim that a modular runtime package has been built.

## Goal

Move the concrete Sherpa ONNX + Piper implementation out of the base APK while keeping the KOJO-owned voice interfaces and model-management logic in the host. The existing bundled backend remains the fallback until an independently installed package passes real synthesis tests.

## Current dependency coupling

The current `:voice` Android library directly declares:

- Official Sherpa ONNX Android AAR 2.0.4, downloaded and SHA-256 pinned by `voice/build.gradle.kts`.
- `com.github.csukuangfj.piper-phonemize:piper-phonemize:v1.6.1`.
- Apache Commons Compress 1.27.1.

`voice/src/main/java/com/kojo/voice/PiperEngineBackend.kt` directly imports Sherpa ONNX classes (`OfflineTts`, model/config and generation types) and Piper phonemizer functions. Therefore, simply extracting native `.so` files cannot make the engine optional: the concrete implementation and its Java/Kotlin dependency classes must also leave the host's runtime dependency graph.

The host-facing boundary already exists as KOJO-owned types:

- `PiperEngineBackend`
- `PiperEngineSession`
- `PiperEngineAudio`

The experimental DEX plugin API is separate and must be adapted to this voice boundary only after a verified runtime package is loadable.

## Target package contents

A real engine package must contain, for the selected ABI:

1. A DEX payload containing the concrete Piper/Sherpa adapter and any runtime classes that are not supplied by the host API.
2. The Piper phonemizer runtime classes and required resources.
3. The Sherpa ONNX Java/Kotlin runtime classes not supplied by the host.
4. All required native libraries, including the Sherpa ONNX JNI wrapper, ONNX Runtime, Piper phonemizer and any transitive native dependencies required by the selected release.
5. A manifest declaring engine ID/version, host API version, entry point, supported ABIs, DEX path/hash, native directory, and exact native filename/hash map.
6. A detached signature over the canonical manifest, produced by the release publisher. The host must verify it against a public key pinned in the host app, never a key shipped inside the package.

Do not assume the Sherpa AAR's JNI files are the complete native dependency set. Inspect the actual AAR and resolved Piper phonemizer AAR/JAR contents, then inspect the final package and load it on-device.

## Required implementation sequence

### 3.1 Dependency and ABI inventory

- Inspect the pinned Sherpa AAR entries and record all `classes.jar`, resources, and `jni/<abi>/*.so` entries.
- Resolve Piper phonemizer v1.6.1 and inspect its Android artifact, transitive dependencies, Java classes, resources and JNI libraries.
- Record ELF dependencies for every native library with Android NDK tooling.
- Confirm the full native dependency closure for arm64-v8a.
- Identify duplicate classes/native library names and licensing/redistribution requirements.
- Do not alter the existing `:voice` dependencies during this audit.

### 3.2 Package builder

- Add a reproducible Gradle task that assembles the selected runtime artifacts into a deterministic package layout.
- Generate hashes from the final staged bytes, not from source artifacts or expected values.
- Generate the manifest from the actual staged file inventory.
- Fail on missing, duplicate, unexpected or unsupported files.
- Sign only in a controlled release environment; never commit private signing material.

### 3.3 Host integration

- Load the package only through signature verification and payload integrity validation.
- Adapt the verified plugin to `PiperEngineBackend`.
- Register it before constructing `PiperVoiceModelManager`, `PiperTtsProvider`, `KojoVoiceEngine`, or starting `PiperInstaller`, because these objects capture their backend at construction.
- Keep bundled fallback available during migration.

### 3.4 Existing host-side API bridge

The Phase 3 branch already contains `app/src/main/java/com/kojo/assistant/voice/DexPiperEngineBackend.kt`. It adapts the loader-owned `KojoEnginePlugin` / `KojoEngineSession` / `KojoEngineAudio` contract to the existing voice-owned `PiperEngineBackend` / `PiperEngineSession` / `PiperEngineAudio` contract.

This is the correct dependency direction: the optional engine DEX implements only the stable loader API; the host app owns the adapter into the voice subsystem. The adapter validates that synthesis returns a positive sample rate and non-empty audio.

The adapter is currently only a bridge class. It is not evidence that a real Sherpa/Piper plugin exists, that a package can be installed, or that the bridge is registered before voice managers are constructed. Those remain separate implementation and acceptance tasks. The production activation path must verify the signed package, load the plugin, wrap it with this adapter, and install it in `PiperEngineBackendRegistry` before any voice object captures the backend. Failure must leave the bundled backend as the safe fallback.

### 3.5 Acceptance gates

A package is not considered complete until all of these pass:

- Fresh install can import/install the engine without a bundled engine present.
- Lessac can be installed separately and synthesize successfully.
- At least one additional Piper voice can be installed and synthesize successfully.
- Engine install, update, removal, failed install, rollback and recovery are tested.
- API 29 and API 35 instrumentation tests pass on actual emulator jobs.
- ARM64 native dependency closure is verified.
- Base APK size is measured from the actual produced APK and is below 100 MB after modular dependencies are removed.
- Existing upgrade paths and the bundled fallback are regression-tested before any dependency removal.

## Non-goals for this checkpoint

- Do not remove Sherpa/Piper from `:voice` yet.
- Do not register the DEX backend at app startup yet.
- Do not claim an APK size reduction.
- Do not create or invent the production publisher key.
- Do not merge this prototype branch into `main`.

## Immediate next task

Complete the dependency/ABI inventory and build a package-layout proof from the pinned artifacts. Only then implement the package builder. This avoids designing around assumed AAR contents or missing native dependencies.

### 3.6 Host API class-loader boundary

The current API types (KojoEnginePlugin, KojoEngineSession, KojoEngineAudio, and KojoEngineApi) are declared in :engine-loader-prototype, alongside the loader implementation. The fixture currently compiles with compileOnly(project(":engine-loader-prototype")); its D8 task uses the loader's classes JAR as a classpath, while converting only the fixture's own classes JAR into the plugin DEX. This is a useful proof that the plugin DEX can reference host-owned API types without embedding another copy.

Before adding the real runtime module, extract these four API declarations into a small API-only Android library (for example, :engine-api) while preserving the existing package and binary names. Then:

- :engine-loader-prototype depends on :engine-api and owns package verification/loading only.
- The host app receives the API through the loader dependency (or an explicit direct dependency).
- The runtime plugin compiles against :engine-api as compileOnly; its published DEX must contain its implementation and runtime dependencies, but not com.kojo.engineprototype API classes.
- The fixture is updated to compile against :engine-api, and its D8 classpath points at the API classes JAR.
- Add a package validation check that rejects plugin DEX files containing the host API class paths, plus an instrumentation assertion that the loaded plugin's API interface class is the exact same Class object used by the host.

Keep the API package/class names stable during extraction to avoid changing the existing loader contract. This extraction is a boundary-hardening step, not a reason to change API version 2. Do not start the real plugin until the class-loader boundary and fixture proof are updated.


### 3.7 API module extraction status

The API-only Android library `:engine-api` has now been added. Its Android resource namespace is `com.kojo.engineapi`, while the four API declarations retain their original `com.kojo.engineprototype` source package and API version 2. `:engine-loader-prototype` exposes the API dependency, while `:engine-loader-fixture` compiles against `:engine-api` using `compileOnly` and uses the API module's classes JAR as its D8 classpath. The fixture build now rejects a classes JAR containing `com/kojo/engineprototype/` entries, and the successful-load instrumentation test asserts that the plugin implements the exact host `KojoEnginePlugin` class object.

This source-level wiring has not yet been validated by CI because app builds remain paused pending explicit approval. The next validation step is a user-approved build/test run on API 29 and API 35. Only after that passes should the real runtime module be introduced. The real runtime must apply the same compileOnly/no-duplicate-API rule and add an equivalent package-level check.

### 3.8 Resolved artifact inventory and CI checkpoint

The pinned Piper phonemizer v1.6.1 AAR is now resolved by its exact Gradle module-coordinate cache path and verified against SHA-256 `e8cf1b31c85a199f3258144bc5c4c23b1ce942c3e5ed7fea7dd0d4227980e285`. The inventory artifact from CI run #380 contains the resolved AAR and its full entry/class inventory.

The native inventory confirms that the Piper AAR contributes `libpiper-phonemize-jni.so` for the packaged ABIs. Its recorded `DT_NEEDED` entries are Android platform libraries (`libm.so`, `libandroid.so`, `liblog.so`, `libdl.so`, and `libc.so`); it does not introduce another third-party native dependency in this artifact. Sherpa's JNI/C++/C API chain and ONNX Runtime are separate native files and must all remain in the engine package.

CI run #380 passed the API 29 and API 35 DEX/JNI loader instrumentation jobs and the ARM64 build. Its measured APK sizes were:
- ARM64 debug APK: 101,205,128 bytes.
- Signed ARM64 release APK: 91,320,079 bytes; the configured release signing certificate was verified.

The release APK is therefore currently below the 100 MB threshold as a raw APK file, but this is not evidence of modular size reduction: Sherpa and Piper are still bundled in the host APK. The debug APK remains above 100 MB. The final acceptance criterion remains a measured release/base APK below 100 MB after the modular engine has been moved out and existing TTS functionality has passed regression tests.

A new CI check, `.github/scripts/verify-engine-native-closure.sh`, checks that the APK contains the expected Sherpa and Piper ARM64 libraries, rejects duplicate ELF SONAMEs, and resolves every packaged ARM64 library's `DT_NEEDED` entries against either another packaged SONAME or the Android NDK API 29 system-library set. The check is wired into both debug and signed-release verification. CI run #384 passed this check for both the debug and signed-release APKs.


### 3.9 CI run #384 — loader, native closure and release checkpoint

CI run #384 completed successfully on branch `prototype/kojo-real-engine-package-jan1` at commit `5626acb3faf5283b1f01c08e3f78a6cac748eade`.

- API 29 DEX/JNI instrumentation: passed.
- API 35 DEX/JNI instrumentation: passed.
- ARM64 debug build: passed.
- ARM64 native dependency-closure verification in the debug APK: passed.
- Unit tests and Android lint: passed.
- Signed ARM64 release build: passed.
- Release signature and native-library verification: passed.
- Native dependency-closure verification in the signed release APK: passed.

The API 29 and API 35 checks ran on CI emulators, not on the user's physical Redmi 8. This checkpoint validates the loader fixture and native packaging checks; it does not validate a real Sherpa/Piper plugin or actual voice synthesis.

The next implementation step is the real runtime module and deterministic package builder. The runtime must compile against `:engine-api` as `compileOnly`, use the pinned Sherpa ONNX 2.0.4 and Piper phonemizer 1.6.1 artifacts, and expose a concrete `KojoEnginePlugin` implementation. The package builder must assemble only the runtime's own DEX classes plus the required Sherpa/Piper runtime classes/resources and ARM64 native libraries, without embedding host API classes or unrelated host voice code. It must generate the manifest from staged bytes, hash every payload, and leave publisher signing to a controlled release step. Keep the bundled backend and all current `:voice` dependencies until the package is installed and real Lessac plus another voice have passed synthesis and recovery tests.


### 3.10 Actual host voice construction path

A source-tree trace found the production construction site that the earlier limited audit missed: `app/src/main/java/com/kojo/assistant/ui/commands/CommandScreen.kt` creates `KojoVoiceEngine(context)` with Compose `remember(context)`. This screen is used by `CommandActivity`, including the hidden/headless overlay voice-host path. The engine is therefore constructed at the command-screen composition boundary, not by `MainActivity` or `KojoOverlayService`.

The construction chain is:
`CommandScreen` → `KojoVoiceEngine` → `PiperTtsProvider` → `PiperVoiceModelManager` → `PiperEngineBackendRegistry.current(context)`.
The registry selection is captured during construction. A modular backend must be verified and registered before the `remember(context)` factory creates `KojoVoiceEngine`; registering after composition will not retrofit the existing provider/manager.

This gives us a concrete integration boundary. Do not put engine loading in the overlay service. A future bootstrap should be owned by an app-level runtime coordinator and complete before the voice engine is constructed, or use an explicit backend injected into the `KojoVoiceEngine` constructor. Preserve bundled fallback if verification, loading, plugin initialization or health checks fail.

### 3.11 CI run #400 and #401 status

CI #400 at `0bb610eee4826c7c996af2279b07068459007044` completed with failure. The ARM64 build job had succeeded, but the emulator matrix did not provide a green result. The first script revision parsed the instrumentation manifest assuming the `<instrumentation` tag and `android:name` attribute were on the same line.

Commit `70826759d77aac3d9c171f7b11c7239a717c3b32` updates the runner extraction to handle multiline manifest output and starts CI #401. At the latest check, the API 29 and API 35 jobs were both inside the instrumentation step, and the build job was still running. Their logs were not yet available from the Actions logs endpoint while active. Do not mark the matrix green until the run completes and both jobs show successful instrumentation output with an explicit test count.

### 3.12 Next implementation gates

1. Finish CI #401 and inspect the complete emulator output. Fix the runner/target-app setup if instrumentation still fails.
2. Add an app-owned modular-engine bootstrap at the confirmed `CommandScreen` construction boundary. It must authenticate the package against a publisher key pinned in the host, verify payload hashes/ABI/API compatibility, load and health-check the plugin, then register `DexPiperEngineBackend` before creating `KojoVoiceEngine`.
3. Define durable package install/import, update, removal and rollback storage semantics before wiring a production bootstrap. The current branch has the loader and bundle builder, but no complete user-facing install lifecycle or production publisher-key provisioning.
4. Add integration tests proving the selected backend is modular when valid and bundled when absent/invalid, then exercise real Lessac synthesis and a second voice through the adapter.
5. Only after those tests pass may Sherpa/Piper be removed from the host dependency graph and the base APK size be re-measured.

Current scope remains prototype-only. The bundled runtime stays intact; no modular activation, physical-device validation, APK size reduction or merge to `main` is claimed.
