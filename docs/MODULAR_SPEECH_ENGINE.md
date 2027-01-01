# Modular Speech Engine Architecture

Status: implementation design, not yet runtime-enabled.

## Goals

- Keep the base KOJO APK usable with Android TextToSpeech and without Sherpa-ONNX installed.
- Make the Sherpa-ONNX/Piper runtime an independently installable, removable, and updateable ARM64 package.
- Keep Piper voice models independent of the runtime package. Users can download or import compatible voice packages separately.
- Preserve existing Piper model files and preferences during app upgrades and engine migration.
- Never activate an engine or voice package until its integrity and runtime compatibility have been verified.
- Retain automatic Android TTS fallback when the engine or voice is unavailable or fails.

## Current implementation findings

The current `:voice` module directly imports Sherpa types in `PiperVoiceModels.kt` and `PiperTtsProvider.kt`. The Sherpa Android AAR contributes both Java API classes and ABI-specific native libraries. The Piper phonemizer is a second Android dependency with its own native/runtime requirements. The current app therefore cannot become modular by simply moving `libsherpa-onnx-jni.so` and `libonnxruntime.so` into a downloaded folder.

The current Piper model directory is `filesDir/piper-voices`. Existing model archives contain the ONNX model, `tokens.txt`, and `espeak-ng-data`. Existing installations must retain these paths unless a migration is explicitly validated and reversible.

## Proposed runtime boundary

Define a stable host-owned interface in the `:voice` module. The interface must not expose Sherpa classes, phonemizer classes, or other plugin implementation types. It should expose only KOJO-owned request/result types, for example:

- Engine metadata: engine ID, semantic version, supported ABI, supported voice formats, and API contract version.
- Engine lifecycle: initialize, health check, close.
- Synthesis: accept a validated Piper model directory and text/speed settings; return PCM samples and sample rate.
- A deterministic capability/compatibility check before a model is activated.

The existing bundled implementation should first be moved behind this interface without changing playback behaviour. Only after this parity stage passes tests should the bundled implementation be replaced by an optional package loader.

## Engine package format

Use a versioned ZIP container with a strict manifest. The package must contain the compatible DEX payload, native libraries, and any required phonemizer runtime resources. It must not contain user voice models.

The manifest should include:

- Package format version.
- Engine ID and engine version.
- KOJO engine API compatibility range.
- Sherpa-ONNX and phonemizer upstream versions.
- Supported ABI list (initially only `arm64-v8a`).
- Exact relative paths and SHA-256 hashes for every payload file.
- Entry-point class name.
- License and upstream attribution metadata.

Downloaded packages must be verified against a trusted release manifest/signature before installation. A user-imported package must pass structural and per-file hash validation, but a hash stored only inside the same untrusted ZIP is not proof of publisher authenticity. The UI must distinguish a publisher-authenticated package from an untrusted local package; untrusted executable packages must not be silently loaded.

## Loading model

The package loader must use Android-supported class loading and native library lookup, with an isolated package directory and an explicit parent-visible host API. The plugin entry point is loaded reflectively and checked against the host API contract before use.

Do not use arbitrary `System.load()` calls as a shortcut. Do not load a package until:
1. Archive paths are validated against traversal and symlink attacks.
2. Expanded size, file count, and individual file sizes are within defined limits.
3. Manifest schema and version compatibility are validated.
4. Every listed payload hash matches.
5. ABI and required native-library names are correct.
6. The plugin entry point can be instantiated and passes a health check.

Android class-loader/native-library behaviour and the exact DEX packaging pipeline must be proven with a minimal prototype before committing to the final package format. If the prototype cannot safely load all upstream runtime dependencies, evaluate a signed companion APK/service as the fallback architecture rather than shipping a fragile loader.

## Install, update, rollback, and removal

Use app-private storage, e.g. `filesDir/speech-engines/<engine-id>/<version>`, with separate staging and active-version metadata.

- Download/import into a staging directory.
- Verify the archive and extract safely.
- Run static package checks and a real engine self-test.
- Atomically switch the active engine pointer only after successful validation.
- Keep the previous working version until the new version has passed activation.
- Roll back the active pointer on failure.
- Never delete Piper voice directories as part of engine replacement or removal.
- On engine removal, clear only engine package files and active-engine metadata. Preserve voice models and settings.
- Prevent removal or replacement while synthesis is active; close the provider and native engine cleanly first.

## Voice package compatibility

Piper voices remain separate from the engine. A voice package manifest should describe model identity, language, sample rate, speaker metadata, expected files, and compatible engine/API range. The existing legacy Lessac layout must remain readable during migration.

Voice installation must retain safe extraction, validation, staging, and rollback. Model activation should require an installed compatible engine and a successful synthesis smoke test. If no engine is installed, the voice may be imported into a clearly marked stored-but-not-active state; do not pretend it is ready to speak.

## UI flow

1. **Speech engine**: show installed version/status, download verified ARM64 package, import package, update, and remove.
2. **Piper voices**: show voice packages independently, download or import, validate compatibility, activate, and delete.
3. **Fallback**: clearly show Android TTS is available without the optional engine.
4. **Diagnostics**: show engine version, package trust status, ABI, validation status, and actionable failure messages.

## Migration and compatibility

- Keep the current bundled runtime operational until the optional package path has passed clean-install, upgrade, playback, interruption, and rollback tests.
- Detect the existing bundled Sherpa runtime as a temporary legacy engine provider during migration.
- Do not delete or rewrite `filesDir/piper-voices`.
- Preserve existing selected voice preferences; if the optional engine is not yet installed, keep the selection but report that Piper is temporarily unavailable and use Android TTS.
- Verify app package ID and signing identity remain unchanged so normal in-place updates continue to work.

## Required test gates

### Unit tests
- Manifest parsing and schema/version rejection.
- Path traversal, absolute path, duplicate entry, symlink, zip-bomb and size-limit rejection.
- Hash mismatch and signature/trust-state rejection.
- ABI and host API compatibility checks.
- Atomic activation and rollback.
- Engine removal preserves voice model files and preferences.
- Missing/incompatible engine selects Android TTS fallback.
- Voice import without an engine remains stored but inactive.

### Android/integration tests
- Load a minimal DEX + native-library plugin through the chosen class-loader design.
- Load the real Sherpa + phonemizer package on ARM64.
- Synthesize audio from an existing Lessac model.
- Stop/close during synthesis without native resource leaks or crashes.
- Upgrade engine while retaining voice data.
- Failed update rolls back to the previous engine.
- Clean install with no engine still supports Android TTS.
- Import and download paths behave equivalently.

### Release gates
- Keep the APK ARM64-only.
- Verify base APK no longer packages Sherpa and phonemizer native libraries before claiming the engine is optional.
- Report APK and engine-package sizes separately.
- Do not merge to `main` until CI and actual ARM64 device testing pass.

## Implementation sequence

1. Introduce the host-owned engine API and wrap the existing bundled implementation without changing user-visible behaviour.
2. Build a minimal DEX/native plugin prototype and prove loading on supported Android versions.
3. Build the signed ARM64 engine package and manifest validation pipeline.
4. Implement transactional engine download/import/update/removal.
5. Move Piper synthesis and model validation behind the engine API.
6. Add independent Piper voice import/download compatibility handling.
7. Add settings UI, migration, diagnostics, tests, and release verification.

No APK-size reduction should be claimed until the release APK inspection confirms the Sherpa and phonemizer native libraries are absent from the base APK.
