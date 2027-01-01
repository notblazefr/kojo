# KOJO Architecture Guide

This guide describes the current architecture and intended boundaries. Some components are implemented while AI interpretation and Accessibility interaction remain future work. Keep voice input, interpretation, validation, and Android execution independently testable.

## Current module boundaries

The project currently uses four modules: `app`, `core`, `platform`, and `voice`. Their responsibilities and dependency rules are documented in [PROJECT_STRUCTURE.md](PROJECT_STRUCTURE.md). Speech output is in `voice`; speech recognition remains in `app` for now and should only move through a separately scoped change.

## High-level flow

```text
Push-to-talk / Wake-word
          |
          v
     Speech Input
          |
          v
    Transcript Text
          |
          v
 Local Intent Matcher ------ known command ------+
          |                                      |
   unknown / ambiguous                           |
          v                                      |
      AI Interpreter (Phase 3)                    |
          |                                      |
   Structured Intent                             |
          v                                      v
      Schema + Policy Validator ---> Command Dispatcher
                                             |
                                             v
                                   Android Action Adapters
                                   (SDK APIs / Intents)
                                             |
                                             v
                                    Action Result + UI/TTS
```

Accessibility interaction is a later adapter in Phase 4, not a shortcut around validation and dispatch.

## UI organization

Compose UI lives in `app`, organized by feature. The main screen stays focused on status and activation; settings live on a separate Settings destination. Shared composables and theme definitions have dedicated folders. See [PROJECT_STRUCTURE.md](PROJECT_STRUCTURE.md). The home screen also shows a compact status indicator for the floating-button/overlay permission. Tapping it opens an in-app Permissions screen with explanations and current status for the relevant permissions; when a permission needs to be granted, that screen guides the user to the appropriate Android system settings rather than navigating there immediately from the home screen. The Permissions screen lists each relevant permission with its current status, a plain-language description of what it does and why KOJO needs it, and its own Enable action. Do not split permissions into Required and Optional groups. The home screen remains minimal: Enable/Disable, KOJO status, and the overlay-permission indicator.

## Suggested components

- **VoiceInput:** microphone lifecycle and transcript production.
- **SpeechOutput:** spoken responses and interruption.
- **CommandCatalog:** supported commands, typed parameters, and metadata.
- **LocalIntentMatcher:** maps known phrases to catalog intents.
- **AIIntentInterpreter:** optional network fallback returning structured proposals only.
- **IntentValidator:** schema, parameter, permission, and allowlist validation.
- **CommandDispatcher:** routes validated intents to registered handlers.
- **AndroidActionAdapters:** supported Android APIs and intents.
- **AccessibilityAdapter:** later, narrowly scoped UI interaction requiring explicit enablement.
- **LocalRepository:** preferences and approved learned phrase patterns.
- **Settings/UI:** listening mode, permissions, status, and action results.

## Dynamic Island controls

Tapping the Dynamic Island opens a minimal control menu with only an **End task** action in the initial release. It requests cancellation of the current operation, stops ongoing processing where the operation supports cancellation, and returns KOJO to idle without disabling KOJO. Cancellation must be propagated through the active operation where possible. When cancellation succeeds, briefly show “Task cancelled”, then return the Dynamic Island to idle. If an operation cannot be interrupted or cancellation fails, show an accurate failure message instead of falsely claiming it was cancelled. Additional controls are deferred until a later update if needed.

## Interface guidance

The UI should remain a lightweight control and status surface, not the center of the product. Keep setup, permission state, listening mode, and essential preferences easy to find; avoid clutter and unnecessary screens. Use Compose to build a consistent, accessible interface.

## Command input

Support both voice and typed command input. Both must feed the same interpretation, validation, dispatch, and result-handling pipeline; typed input must not bypass command safety checks. Initially, typed commands are entered inside KOJO's app. Once a command is understood, supported, and accepted for execution, close the app screen and continue the task through KOJO's background interaction flow, with progress and results shown in the Dynamic Island. Keep the app open for unrecognized, unsupported, or unclear requests so the user can correct them. Closing the screen must not disable KOJO or cancel an accepted task.

## Initial native command catalog

The initial native command catalog, without Accessibility Service, includes: opening installed apps; placing calls directly; adjusting media volume; turning the flashlight on or off; and setting alarms for explicit clock times (for example, 7 AM or 8 AM). System-settings shortcuts, timers, relative-time alarms, non-media volume channels, and flashlight toggle are deferred. Calls may target either a saved contact or a manually supplied ordinary phone number. Place a call immediately when the destination is clear; ask the user to choose if contact resolution is ambiguous. Emergency-service calls are explicitly excluded from KOJO's call command; emergency calling remains available through Android's native emergency interface. Validate destinations against an appropriate emergency-number policy before dispatch and refuse emergency destinations rather than attempting the call. Contact access should be requested only when resolving saved contacts, not for a manually supplied number. The initial volume scope is media only. Alarm requests use an explicit clock time, not a relative duration. Request each permission only when a feature first needs it, explain the purpose, and expose its individual status and Enable action on the Permissions screen. The exact Android permission/API mapping and device/version limitations still require technical validation before implementation. Do not assume every action is exposed by Android or that an intent guarantees completion. For app opening, launch by the full installed/launcher name with case-insensitive exact matching only. Resolve the requested app against launchable installed apps using a case-insensitive exact match on the full installed/launcher name, then use Android's supported launch intent. Do not use partial-name matching in the initial release. Custom aliases remain out of scope initially. If the requested app is not installed, show a clear error such as “! YouTube isn't installed on this device.” Do not substitute another app or attempt an unsafe workaround. If the app is installed but Android cannot launch it (for example, it is disabled or has no launchable activity), show a distinct error such as “! Couldn't open YouTube. This app can't be launched right now.” Never report success unless the launch succeeds. If more than one plausible app matches the requested name, ask the user to choose; never guess or launch an arbitrary match. This initial action must not depend on Accessibility Service.

## Rules

1. AI interprets language; it does not execute actions.
2. Every request passes through the same validator and dispatcher.
3. Distinguish unrecognized commands, recognized-but-unsupported actions, and unclear requests. For an unrecognized command, show “! Sorry, I couldn't understand that command.” For a recognized action that is not supported, show “! Sorry, I can't perform that action yet.” Ask the user to clarify unclear requests instead of guessing. Only explicitly registered handlers may execute.
4. Android permission checks happen at execution time.
5. Basic supported commands must work offline; network/API failure must not disable local command handling.
6. Learned patterns should be local and inspectable, never silently promoted to privileged actions.
7. Provider-specific code stays behind an interface.
8. Do not log raw microphone audio or sensitive transcripts by default.

## AI boundary

The AI adapter receives a bounded request and returns a typed intent proposal. It must not receive Android context or direct device-control tools. The app validates the proposal, checks permissions, and dispatches only catalogued actions. Never embed a long-lived provider secret in a distributed APK; evaluate a backend proxy or other secure credential strategy before provider selection.

## Notifications

Notification permission and notification features are deferred from the initial build. Revisit them later if background-service visibility or important error reporting requires them.

## Provisional stack

Kotlin and Android SDK; Jetpack Compose; Android SpeechRecognizer and/or offline speech engine; Room/SQLite if structured persistence is needed; native intents/APIs initially; Accessibility Service only in Phase 4. Confirm choices in Phase 0.
