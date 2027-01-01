# KOJO Phases and Implementation Steps

A phase is not complete merely because code has been written. Its acceptance checks must pass and documentation must be updated.

## Required phase workflow

For each phase, follow this loop before moving on:
1. Discuss the phase scope, user experience, technical approach, constraints, and acceptance checks with the user.
2. Record agreed decisions and update the relevant project documentation.
3. Implement the phase in small, reviewable steps.
4. Build and test the implementation, including device testing where appropriate.
5. Fix issues and improve the implementation; repeat build/test until the agreed acceptance checks pass.
6. Summarize what is complete, what was tested, and any known limitations. Only then begin discussion of the next phase.

Do not silently skip a failed check or treat an untested feature as verified.

## Phase 0 — Foundation and technical decisions
**Status: Implemented; documentation and baseline reconciliation remain.**

1. Inspect repository state and maintain the current four-module Android structure (`app`, `core`, `platform`, `voice`), following [PROJECT_STRUCTURE.md](PROJECT_STRUCTURE.md).
2. Confirm supported Android versions and minimum SDK.
3. Apply the agreed initial toolchain baseline (AGP 9.4.0, Gradle 9.6.0, Kotlin 2.5.0, JDK 17) and verify it with a clean build when the scaffold is created.
4. Confirm UI approach (Jetpack Compose is the current preference).
5. Define app modules and package naming.
6. Compare Android SpeechRecognizer with an offline engine such as Vosk on accuracy (for English / Indian English), offline reliability, latency, battery use, model/app size, Android compatibility, licensing, and maintenance. Basic supported commands must work offline; select the engine only after testing.
7. Keep the initial recognition language scope to English / Indian English; treat Hindi and other languages as future additions requiring a separate decision.
8. Plan offline model delivery: download the selected language model during initial setup instead of bundling it in the APK; assess trusted hosting, integrity verification, resumable/retry behavior, storage needs, and setup when no internet is available.
9. Confirmed the initial native command behavior: open installed apps; directly call a clear saved contact or manually supplied number (clarify ambiguous contacts); adjust media volume only; turn flashlight on/off; and set alarms for explicit clock times only. Defer other volume channels, flashlight toggle, relative-time alarms, system-settings shortcuts, and timers. No Accessibility Service is required for this catalog. Still map each command to the exact Android APIs, permissions, restrictions, and failure behavior before implementation.
10. Keep notification permission/features deferred for a later phase.
11. Establish build, lint, unit-test, and device-test workflows. Produce a downloadable debug APK for the user's Android 12 phone; desktop checks and automated tests supplement, but do not replace, real-device testing.
12. Record final technical choices in the decision log.

**Exit criteria:** clean project build; documented Android baseline and dependencies; repeatable test workflow; initial native command behavior agreed and per-command Android API/permission mapping validated; debug APK produced and tested on the Android 12 phone.

## Phase 1 — Native Android control
**Status: Implemented in the current codebase; full device acceptance and regression coverage remain.**

1. Build the app shell and basic settings/status UI.
2. Implement a command model and registry independent of the UI.
3. Add a small set of native actions using Android APIs and intents.
4. Check permissions and handle unavailable actions gracefully.
5. Return structured success/failure results to the UI.
6. Unit-test command matching/dispatch and device-test Android actions.

**Exit criteria:** initial agreed commands work without Accessibility Service; permission denial and unsupported actions fail safely.

## Phase 2 — Voice engine
**Status: Implemented in the current codebase, including Android speech recognition, Vosk offline recognition, Piper/Android TTS, and response controls; concise feedback and device verification remain.**

1. Implement push-to-talk input.
2. Integrate speech-to-text and show recognized transcripts.
3. Route transcripts into the local command engine.
4. Provide optional TTS with independent master and auto-speak controls; keep recognition/status feedback concise and avoid speaking routine status updates.
5. Keep wake-word detection deferred until battery, privacy, and foreground-service behavior are evaluated.
6. Test noisy environments, permission denial, call/lock-screen interruption, app lifecycle, offline recognition, and device-specific behavior.
7. Verify TTS can be disabled immediately and does not speak routine recognition/status messages.

**Exit criteria:** push-to-talk works end-to-end; supported commands work with Android recognition and offline Vosk; TTS can be independently disabled and auto-speak controlled; routine status messages remain concise; wake-word support remains deferred with limitations documented.

## Phase 3 — Hybrid intelligence and AI API
**Status: Planned.**

1. Define a strict, versioned intent/action schema with typed parameters.
2. Run deterministic local matching first for known commands.
3. Define when AI fallback is invoked: unknown, ambiguous, or multi-part requests.
4. Select a provider after comparing privacy, cost, latency, reliability, and data-retention terms.
5. Decide how credentials are protected; do not embed long-lived provider secrets in a distributed APK.
6. Send only the minimum context needed to interpret a request.
7. Parse and validate model output; reject malformed, unsupported, or disallowed actions.
8. Resolve validated intents through the local command registry. AI never directly calls Android APIs.
9. Add timeout, retry, offline, quota, and API-error handling.
10. Test prompt injection, invalid parameters, ambiguity, unsupported actions, and network failures.

**Exit criteria:** local-first behavior is demonstrated; AI returns only validated intents; unsafe outputs cannot reach action execution; local commands still work offline.

**Why here?** The app first needs a stable transcript-to-command pipeline and a defined action vocabulary. AI can then translate unfamiliar phrasing into known intents instead of being wired directly into unfinished device-control code.

## Phase 4 — Accessibility Service
**Status: Deferred / Not started.**

1. Identify use cases native APIs/intents cannot support.
2. Design explicit opt-in onboarding and explain the powerful access involved.
3. Implement a narrowly scoped Accessibility Service.
4. Add guarded clicking, scrolling, and typing where allowed.
5. Apply validation and appropriate confirmation safeguards.
6. Provide a clear enable/disable path and graceful behavior when disabled.
7. Test across Android versions and different app UI patterns.

**Exit criteria:** user explicitly enables the service; only documented interactions run; user can disable it; limitations and failures are visible.

## Phase 5 — Advanced release hardening
**Status: In progress.**

1. Review privacy disclosures, permissions, and data retention.
2. Run compatibility, performance, battery, memory, storage, and accessibility checks.
3. Test offline operation, speech-engine fallback, and AI outage behavior.
4. Verify model download integrity, backup/import size limits, and credential/security boundaries.
5. Complete setup/help documentation and integrate the offline command guide into the current baseline.
6. Publish a release candidate and resolve critical issues.

**Exit criteria:** release checklist passes on the supported device matrix and known limitations are documented.

## Future — Full edition (deferred)

Potential work: rich AI conversations, persistent conversational memory, user-defined routines, multi-step task planning, and more advanced automation. These need separate product and privacy decisions.


## Current implementation notes

The current app includes native Android commands, Android speech recognition, Vosk offline recognition, Piper/Android TTS, the floating assistant and Dynamic Island-style UI, themes/orb customisation, command history, voice settings, and model management. Implementation does not mean every feature has passed real-device acceptance. The offline command guide still needs integration into this latest baseline.

## Near-term reliability backlog

These are hardening tasks, not new product scope: verify microphone shutdown during ordinary cellular calls; add integrity checks for downloaded voice models; enforce total extracted-size limits during model-backup import; measure latency, CPU/RAM, battery, and storage on the target phone; and review APK size/ABI packaging. Keep AI API, wake word, typing, and Accessibility-based automation separate until the current native/voice experience is stable.
