# KOJO Project Plan

## Vision

Build KOJO, an Android voice assistant that understands natural-language requests and helps the user control supported phone functions and apps. Known commands should be reliable and local; more flexible language understanding can be provided through an optional AI service.

## Product direction

| Area | Direction |
|---|---|
| Edition | Advanced initial scope; Full edition deferred |
| Intelligence | Hybrid: local command matching first, AI API fallback |
| Input | Push-to-talk and wake-word modes |
| Output | On-screen feedback and spoken responses |
| Initial control | Android SDK APIs and intents |
| Later control | Opt-in Accessibility Service for cross-app UI interaction |
| Local data | Local storage for preferences and approved command patterns |
| Network | Remote AI requires internet; local commands should work offline |

Wake-word operation in the background is constrained by Android microphone/foreground-service rules, battery policies, and device manufacturers. Validate on target devices; do not promise unrestricted always-on listening.

## Interface and user experience

Use a polished, minimalist interface. Prioritize a quick setup flow, clear permission and listening status, a small number of essential controls, and understandable feedback. The initial home screen contains only the Enable/Disable toggle, KOJO status, and overlay-permission indicator; further controls are deferred. Avoid clutter, unnecessary dashboards, and features that require frequent app interaction; KOJO should be easy to configure and then mostly stay out of the user's way.

## Advanced scope

- Speech input through push-to-talk, with wake-word support investigated within platform constraints.
- Speech-to-text and spoken responses.
- Deterministic local command registry for supported actions.
- Basic phone control through approved Android APIs and intents.
- Hybrid intent understanding: local matching first, AI fallback for unknown, ambiguous, or complex requests.
- A validated action model between interpretation and execution.
- Local storage for command patterns and app preferences.
- Clear permission handling, errors, and user-visible action feedback.

## Deferred Full-edition scope

Rich open-ended conversations, persistent conversational memory, user-authored multi-step routines, advanced task planning, and broad autonomous interaction across arbitrary apps are deferred. Keep the architecture modular so these can be added later.

## Safety boundaries

- Never execute arbitrary shell/code or model-generated instructions.
- Never bypass Android permission prompts or platform security restrictions.
- No hidden or unrestricted surveillance.
- No Accessibility Service in the initial native-control phase.
- Do not assume every app exposes an intent or public API for every action.
- Do not make basic commands depend on a paid AI API.
- Request microphone permission when voice features are first enabled, with a clear explanation. If denied, keep non-voice app functionality available and disable voice features; do not repeatedly prompt or bypass Android permission controls.

A configurable confirmation framework for sensitive actions is deferred, but permission checks, validation, and safe failure handling are required from the beginning.

## Offline speech-model delivery

The initial speech-recognition language scope is English / Indian English only; Hindi and other languages may be considered later if needed. The offline speech model should be downloaded during initial setup rather than bundled in the APK. The exact model, trusted download source, integrity verification, retry/resume behavior, and storage management remain Phase 0 evaluation items.

## Command input

The initial command experience supports both voice and typed input. Both use the same interpretation, validation, and execution path so they behave consistently and typed input cannot bypass safety checks. Typed commands are entered inside KOJO's app initially. After a command is understood, supported, and accepted, the app screen closes automatically while KOJO continues the task and shows progress/results in the Dynamic Island. If the command is unclear, unrecognized, or unsupported, keep the app open so the user can correct it. The typed-input location can be reconsidered later.

## Initial command scope

The agreed initial native command catalog, without Accessibility Service, is: open installed apps; directly call a clearly resolved saved contact or manually supplied ordinary phone number (emergency-service calls excluded); adjust media volume only; turn the flashlight on or off; and set alarms for explicit clock times such as 7 AM or 8 AM. Calls do not require an extra confirmation when the destination is clear; ambiguous contact matches must be clarified before calling. Emergency-service numbers must be rejected by KOJO's call handler; emergency calling remains available through Android's native emergency interface. Contact access is needed only for saved-contact resolution, not manually supplied numbers. Defer ringtone/alarm/notification volume, flashlight toggle, relative-time alarms, system-settings shortcuts, and timers. Request each permission only when first needed, explain why, and manage it individually in the Permissions screen. The exact Android permission/API mapping and platform limitations still need technical validation before implementation. App opening uses the full installed/launcher name with case-insensitive exact matching only. This is an initial native capability and does not require Accessibility Service. Partial-name matching and custom aliases/nicknames are deferred; aliases can be introduced in a later update. If the requested app is not installed, KOJO shows a clear error (for example, “! YouTube isn't installed on this device.”) and does not guess or substitute another app. If the app is installed but Android cannot launch it (for example, it is disabled or has no launchable activity), KOJO shows a distinct failure (for example, “! Couldn't open YouTube. This app can't be launched right now.”) and never reports success unless launch succeeds. Suggestions for alternatives are deferred. Further commands will be agreed separately. If KOJO cannot understand a command, it shows “! Sorry, I couldn't understand that command.” If it understands the requested action but does not support it yet, it shows “! Sorry, I can't perform that action yet.” If the request is unclear, it asks the user to clarify rather than guessing.

Notification permission and notification features are deferred from the initial build and can be reconsidered later.

## Dynamic Island controls

Tapping the Dynamic Island opens a minimal menu containing only **End task** initially. This lets the user cancel an operation that is taking too long or appears stuck, returning KOJO to idle without turning KOJO off. When cancellation succeeds, briefly show “Task cancelled” and then return the Dynamic Island to idle. Cancellation should stop supported ongoing work and must not claim success if the operation cannot be interrupted; show an accurate failure message instead. Other controls can be considered in a later update if needed.

## Quality goals

Reliability, offline resilience, least-privilege security, privacy-conscious data handling, modular maintainability, and a documented Android compatibility baseline.

## Success criteria

The first Advanced release is ready when the agreed command set works on the supported Android baseline, speech input/output is stable, AI fallback is safely validated, permissions and errors are handled, and the documented test checklist passes. Accessibility capabilities are a separate later milestone.

## Phase 3 AI direction

Phase 3 is planned to include both conversational AI and natural-language understanding for supported phone commands. The provider remains open and user-configurable through a Bring Your Own API (BYOK) system. Users can configure their own endpoint, API key, and model, with presets for popular services such as NVIDIA NIM and OpenRouter plus a custom OpenAI-compatible endpoint. KOJO connects directly by default and stores user keys encrypted with Android Keystore-backed protection; an optional trusted proxy may be configured when needed. Provider-specific adapters sit behind a provider-neutral interface. Local commands remain first and offline-capable. AI action proposals must be typed, restricted to the registered command catalog, validated locally, and dispatched through the existing command pipeline. Conversation context is temporary and bounded to an active session; persistent memory remains deferred. See [PHASES.md](PHASES.md) and [ARCHITECTURE.md](ARCHITECTURE.md) for the implementation plan and boundaries.

## Current status

The Android app, native command, voice, overlay, and settings work are present in the current development branches. Integration, CI reliability, and real-device acceptance are still being stabilised. Phase 3 is a planning/specification effort only; no AI provider integration or backend is claimed to exist. The project continues to use GitHub and GitHub Actions for builds and testing.
