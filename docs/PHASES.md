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

1. Inspect repository state and establish the agreed three-module Android structure (`app`, `core`, `platform`), following [PROJECT_STRUCTURE.md](PROJECT_STRUCTURE.md).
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
**Status: Implemented in the current codebase, including speech recognition and speech output; performance and device verification remain.**

1. Implement push-to-talk input.
2. Integrate speech-to-text and show recognized transcripts.
3. Route transcripts into the local command engine.
4. Keep initial responses text-only; defer text-to-speech (TTS) to a later enhancement.
5. Investigate wake-word detection, battery use, and privacy implications.
6. Implement wake-word mode only within Android foreground-service and microphone rules.
7. Test noisy environments, permission denial, app lifecycle, and device-specific behavior.

**Exit criteria:** push-to-talk works end-to-end; supported commands can be spoken and receive spoken feedback; wake-word support is verified on target devices or its limitations are documented.

## Phase 3 — Hybrid intelligence, AI conversations, and natural-language commands
**Status: Planning / specification in progress; no AI integration is implemented by this phase document.**

AI must be optional and user-disableable. When AI is disabled, KOJO must not send requests to the configured provider or optional proxy; the existing local/offline command pipeline remains fully usable. Disabling AI must not disable KOJO itself or its registered local commands.

Phase 3 adds two connected capabilities:
- **Conversational AI:** KOJO can answer general questions and continue a short conversation using temporary session context.
- **Natural-language command understanding:** KOJO can understand flexible phrasing and map it to supported phone actions already registered in its local command catalog.

These capabilities share an AI foundation, but they must remain separate from Android execution. Phase 3 does not grant the model unrestricted control of the phone, and it does not add persistent personal memory or arbitrary cross-app automation.

### 3.1 — Provider-neutral foundation, BYOK, and security
1. Define a provider-independent AI interface and a versioned request/response contract. Use [BYOK_CONFIGURATION_SPEC.md](BYOK_CONFIGURATION_SPEC.md) as the source of truth for the API settings experience and acceptance criteria.
2. Implement user-managed provider settings: add, edit, test, select, and delete API configurations.
3. Provide presets for popular providers (including NVIDIA NIM, OpenRouter, Gemini, Groq, and Mistral where supported) and a custom OpenAI-compatible endpoint option.
4. Each configuration allows endpoint/base URL, API key, and model ID; expose protocol-specific fields only where a provider adapter requires them.
5. Support OpenAI-compatible APIs through a generic adapter and add native adapters for providers whose API format is not compatible. Publish a compatibility list; do not promise literally every API will work.
6. Connect directly to the user-selected provider by default. A KOJO-hosted proxy is optional, not mandatory; evaluate a trusted user-configured relay only where needed.
7. Store user-supplied keys encrypted with Android Keystore-backed protection. Never put keys in source code, APK resources, logs, analytics, crash reports, or ordinary backups. Mask secrets in the UI and allow users to replace/delete them.
8. Warn users that direct BYOK sends prompts/context to the configured provider, that the provider's own data and billing terms apply, and that charges may be incurred on the user's provider account. Never silently switch provider, endpoint, model, or paid route.
9. Disclose that local encrypted storage does not make a key invulnerable on a compromised device; avoid claiming perfect secret protection.

### 3.2 — Request routing and local-first behavior
1. Route known supported commands through deterministic local matching first.
2. Invoke AI only when the request is conversational, unfamiliar, naturally phrased beyond local patterns, or requires interpretation that the local matcher cannot safely resolve.
3. Do not send a request to AI when a known local command can be handled directly.
4. If the network, selected provider, optional proxy, or provider quota is unavailable, preserve local command functionality and explain that AI features are temporarily unavailable.

### 3.3 — Conversational engine
1. Support general questions and natural back-and-forth conversation through both voice and typed text input.
2. Route voice transcripts and typed messages through the same conversation pipeline so they share context, response formatting, and safety rules.
3. Maintain bounded, temporary context within the active conversation session so follow-up questions can refer to recent turns.
4. Provide a clear session reset/new-conversation behavior and limit context length and retention.
5. Do not add persistent conversational memory, long-term personal profiles, or cross-session learning in Phase 3; those require a separate privacy and product decision.
6. Use concise spoken responses by default, while keeping the full answer visible where appropriate. Reuse the existing speech-output controls and user preferences.
7. Keep conversation context on-device only: retain at most the latest 10 turns, expire it after 30 minutes of inactivity, and clear it on New conversation, AI disable, or session/process reset. Do not store chat transcripts in a KOJO-operated service or usage analytics.

### 3.4 — Natural-language command interpretation
1. Convert flexible user phrasing into a versioned, typed action proposal.
2. Restrict proposals to the existing registered command catalog and its supported parameters.
3. Return a clarification response when the destination, time, target, or intent is ambiguous; never guess.
4. Return an unsupported response when the request describes an action KOJO does not implement.
5. Validate every proposal locally, including action allowlist, parameter ranges, permission state, policy, and current device constraints.
6. Dispatch only validated actions through the existing command dispatcher. The AI service must never call Android APIs or execute code directly.

### 3.5 — Multi-part requests and task lifecycle
1. Support simple sequences composed only of already registered actions.
2. Represent each step explicitly, preserve order, and validate the complete sequence before starting it.
3. Ask for clarification before execution if a required step is ambiguous.
4. Show truthful progress and results; propagate the existing End task cancellation behavior where supported.
5. Defer broad autonomous planning, arbitrary app interaction, and user-authored routines.

### 3.6 — Reliability, privacy, and safety
1. Set request timeouts, bounded retries, response-size limits, and configurable app-level request/token limits. Never retry quota/authentication failures in a loop or silently change to a paid route.
2. Do not make unnecessary AI calls for commands already handled locally or for deterministic status confirmations.
3. Handle malformed output, provider errors, rate limits, network loss, and optional proxy failure without crashing or blocking local commands.
4. Minimize data sent to the selected provider; do not send raw microphone audio when a transcript is sufficient.
5. Do not log raw audio, credentials, or sensitive transcripts by default. Define retention and deletion behavior before production use.
6. Test prompt injection, attempts to override system policy, unsupported actions, invalid parameters, ambiguous contacts, emergency-number rejection, and requests involving device unlock credentials.
7. Treat model output and external content as untrusted data. Never let model text redefine the action catalog or safety policy.

### 3.7 — Provider benchmark, integration, and acceptance
1. Build a repeatable evaluation set covering conversation, Indian English phrasing/transcripts, paraphrased commands, ambiguity, multi-step requests, unsupported actions, and adversarial inputs.
2. Compare providers on intent/action accuracy, structured-output validity, clarification quality, conversation quality, latency, reliability, cost, privacy, and operational complexity.
3. Record benchmark results and select a provider only after reviewing the evidence.
4. Integrate the generic OpenAI-compatible adapter and prioritised native adapters behind the provider-neutral interface; test direct BYOK and any optional proxy path.
5. Run automated tests and GitHub Actions builds, then test the resulting APK on the Android 12 device.

**Phase 3 exit criteria:** conversational AI and natural-language command interpretation both work; users can connect their own supported API without KOJO-provided credentials; user credentials are protected using Android Keystore-backed storage; local commands still work offline; AI proposals cannot bypass the local validator/dispatcher; ambiguity and unsupported actions are handled safely; provider failures and local usage guardrails are tested; and device acceptance evidence is recorded.

**Implementation gate:** do not begin provider integration until the current voice/UI baseline is stabilised and the BYOK credential, provider-adapter, and privacy strategy is agreed. Documentation and compatibility research can proceed independently.

## Phase 4 — Accessibility Service
**Status: Deferred / not started.**

1. Identify use cases native APIs/intents cannot support.
2. Design explicit opt-in onboarding and explain the powerful access involved.
3. Implement a narrowly scoped Accessibility Service.
4. Add guarded clicking, scrolling, and typing where allowed.
5. Apply validation and appropriate confirmation safeguards.
6. Provide a clear enable/disable path and graceful behavior when disabled.
7. Test across Android versions and different app UI patterns.

**Exit criteria:** user explicitly enables the service; only documented interactions run; user can disable it; limitations and failures are visible.

## Phase 5 — Advanced release hardening
**Status: In progress.** Current work includes integration cleanup, CI reliability, model integrity, compatibility, performance, privacy, and device acceptance.

1. Review privacy disclosures, permissions, and data retention.
2. Run compatibility, performance, battery, and accessibility checks.
3. Test offline operation and AI outage behavior.
4. Review credential handling and security boundaries.
5. Complete setup/help documentation.
6. Publish a release candidate and resolve critical issues.

**Exit criteria:** release checklist passes on the supported device matrix and known limitations are documented.

## Future — Full edition (deferred)

Potential work: rich AI conversations, persistent conversational memory, user-defined routines, multi-step task planning, and more advanced automation. These need separate product and privacy decisions.


## Current implementation notes

The repository now contains four Gradle modules: `app`, `core`, `platform`, and `voice`. The app includes the floating assistant and Dynamic Island-style UI, command history, configurable themes/orbs, voice settings, and model management. The voice module contains Piper speech-output support. Offline speech recognition and native command handling are also present. These implementation notes do not imply that every feature has passed real-device acceptance; use the current CI run and device test record as evidence.

The offline command guide exists on the `kojo/primary-work` line but is not yet present in the newest UI/voice baseline. Reconcile it as a focused integration change rather than merging old branches wholesale.
