# KOJO Decision Log

This records agreed project direction. Provisional technology choices remain open until explicitly confirmed.

## Agreed decisions

| ID | Decision | Status | Rationale |
|---|---|---|---|
| D-001 | Project name is KOJO. | Accepted | Chosen project identity. |
| D-002 | Start with Advanced scope; defer Full edition capabilities. | Accepted | Build a useful core before richer agent features. |
| D-003 | Hybrid intelligence: local matching first, AI API fallback for unfamiliar/complex requests. | Accepted | Known commands stay fast and offline-capable; flexible language understanding remains possible. |
| D-004 | Support push-to-talk and pursue wake-word mode within Android platform limits. | Accepted | Provides explicit and hands-free interaction without assuming unrestricted background microphone access. |
| D-005 | Start control with native Android APIs/intents; no Accessibility Service initially. | Accepted | Prefer safer, narrower platform integrations first. |
| D-006 | Introduce Accessibility Service later for cross-app UI interaction. | Accepted | Powerful UI automation requires explicit opt-in and a stable foundation. |
| D-007 | Defer rich conversations, persistent conversational memory, custom routines, and advanced task planning to a future Full edition. | Accepted | Keeps initial scope focused. |
| D-008 | Defer configurable sensitive-action confirmations, but retain permission checks, validation, and safe failure handling from day one. | Accepted | Avoids premature settings complexity without removing essential safeguards. |
| D-009 | Add AI API after local command pipeline and basic voice flow are stable, before Accessibility Service. | Accepted | AI gets a defined transcript-to-intent contract and bounded action vocabulary. |
| D-010 | Set Android 10 (API 29) as the minimum supported version; use the user's Android 12 (API 31) phone as an initial test device. | Accepted | Android 10 provides a broad baseline while Android 12 is available for hands-on testing. |
| D-011 | Use Kotlin for the native Android application. | Accepted | Kotlin is the recommended modern language for Android development and works well with Android APIs. |
| D-012 | Use Jetpack Compose for the Android UI, with a polished, minimalist design focused on essential setup and status controls rather than frequent interaction. | Accepted | KOJO is intended to run mainly in the background after setup, so the interface should stay clean, lightweight, and easy to understand. |
| D-013 | Start with English / Indian English command recognition. Prioritize short commands and phrases; defer Hindi and other languages until needed. | Accepted | The initial command vocabulary is compact (for example, open, call, scroll, and type), so multilingual support is not needed for the first release. |
| D-014 | Keep speech recognition modular, evaluating Vosk for offline recognition and Android SpeechRecognizer as an alternative. | Accepted | Supports offline-first command handling while retaining an Android-provided recognition option. Final engine choice and model packaging remain subject to device testing. |
| D-015 | Use a lightweight, offline wake-word detector for the “Hey KOJO” activation phrase, separate from the main speech-recognition engine. | Accepted | Keeps wake-word spotting focused and potentially more battery-efficient than continuously running full speech recognition; feasibility, battery impact, and Android background-microphone constraints must be validated on-device. |
| D-016 | Defer text-to-speech (TTS); initial KOJO responses will be displayed as text only. | Accepted | Keeps the first version simpler; spoken responses can be added in a later phase. |
| D-017 | Use a compact, animated, Dynamic Island-inspired interaction surface to communicate listening, processing, and response states, including response text. | Accepted | Gives KOJO a distinctive, glanceable interface without turning the app into a cluttered dashboard. |
| D-018 | Provide a manual activation button on KOJO's main screen as a push-to-talk fallback alongside “Hey KOJO”. Both activation methods use the same voice-command pipeline. | Accepted | Users can still activate KOJO if wake-word detection fails, is unavailable, or is inconvenient. |
| D-019 | The interaction surface should visibly distinguish idle, listening, processing, and responding states, with response text shown in the responding state. | Accepted | Makes KOJO's current activity clear at a glance. |
| D-020 | Keep a compact floating KOJO activation control visible over other apps whenever KOJO is enabled, subject to the user's explicit Android overlay permission. It should be movable/hideable by the user and use the same voice-command pipeline as other activation methods. | Accepted | Enables Jarvis-style access without leaving the current app; Android requires special user-granted overlay access and some apps/system screens may prevent overlays. |
| D-021 | Automatically stop KOJO microphone capture and voice activation during phone calls, and resume only after the call ends and platform permissions/state allow it. | Accepted | Prevents KOJO from listening during calls. Detection and behavior must be tested across supported Android versions and call types; third-party VoIP calls may not expose reliable call state. |
| D-022 | When the device is locked, KOJO must stop microphone capture and disable wake-word and floating-button activation; the floating control must not be shown on the lock screen. | Accepted | Keeps voice interaction unavailable while the phone is secured. |
| D-023 | KOJO must never request, collect, store, read, infer, or use the device PIN, password, pattern, or biometric credentials, and must never bypass or defeat the device lock screen. | Accepted | Device authentication remains exclusively under Android and the user’s control. |
| D-024 | The persistent floating KOJO control must be draggable so users can position it away from typing areas and game controls to reduce accidental taps. | Accepted | Avoids obstructing common touch targets and lets users choose a convenient screen position. |
| D-025 | The floating KOJO button stays in its normal appearance while idle and glows while KOJO is actively listening. | Superseded by D-027 | Earlier visual-state treatment for the button itself; the Dynamic Island is the activity indicator. |
| D-026 | The floating KOJO button uses a subtle rotating or pulsing animation while a command is processing. | Superseded by D-027 | Earlier visual-state treatment for the button itself; processing feedback belongs in the Dynamic Island. |
| D-027 | Keep the floating KOJO button visually consistent as an indicator/control that KOJO is enabled; do not change its appearance for listening, processing, or responding. Show those activity states in the Dynamic Island interface instead. | Accepted | Separates the button's purpose (KOJO is active and can be activated) from the Dynamic Island's purpose (what KOJO is currently doing), reducing confusion. |
| D-028 | Automatically dismiss the Dynamic Island interaction surface after KOJO has finished responding, rather than requiring the user to close it manually. | Refined by D-030 | Keeps the interaction unobtrusive; follow-up listening now occurs before dismissal. |
| D-029 | Position the Dynamic Island interaction surface near the top of the screen. | Accepted | Gives KOJO a consistent, glanceable location inspired by the familiar Dynamic Island pattern. |
| D-030 | After displaying a response, KOJO should automatically listen for a short follow-up command for approximately 3–5 seconds, without requiring the user to say “Hey KOJO” or press the activation button again. If no follow-up is detected, end the interaction and automatically dismiss the Dynamic Island. | Refined by D-031 | Makes short consecutive commands feel conversational while keeping the listening window bounded. Follow-up listening must still obey microphone permission, call-state, lock-screen, and Android background-execution safeguards. |
| D-031 | Reset the 3–5 second follow-up listening timer after each subsequent command response, allowing a chain of commands without repeated activation. | Accepted | Keeps the conversation open while the user is actively issuing commands, then ends automatically after the user stops. |
| D-032 | Keep the follow-up listening duration fixed at approximately 3–5 seconds in the initial release; defer user-configurable timing until a later customization update. | Accepted | Avoids adding settings complexity before the core interaction is implemented and tested. |
| D-033 | Do not show a countdown or remaining-time indicator during follow-up listening in the initial release. Reconsider it later only if testing shows users need it. | Accepted | Keeps the interaction surface clean and avoids visual clutter until a countdown proves useful. |
| D-034 | When a command cannot be understood or completed, show a brief error state in the Dynamic Island with a small exclamation-mark indicator and concise, context-appropriate text (for example, “Couldn't understand” or “Couldn't fetch”). | Accepted | Gives users clear feedback instead of making KOJO appear to stop responding; the message should describe the actual failure where possible. |
| D-035 | After a command error, keep KOJO in follow-up listening mode for the remaining window so the user can immediately retry without reactivating it. | Accepted | Makes recovery quick and natural; the existing follow-up timer rules still apply. |
| D-036 | Do not add a separate success icon or success animation when a command completes; use the normal response text in the Dynamic Island as confirmation. | Accepted | Keeps successful interactions clean and avoids redundant visual feedback. |
| D-037 | Develop KOJO incrementally, one phase at a time: discuss and agree scope, record decisions, build, test, improve until acceptance criteria pass, then discuss and begin the next phase. | Accepted | Prevents rushing ahead and ensures each foundation is working before later features depend on it. |
| D-038 | Set the Android application ID (package name) to `com.kojo.assistant`. | Accepted | Provides a clear, professional package namespace for the KOJO Android application. |
| D-039 | Start with three Gradle modules: `app`, `core`, and `platform`. Add a dedicated `voice` module when voice-engine implementation begins, and maintain a project structure guide. | Accepted | Keeps the initial project easy to navigate and avoids premature modularization while preserving clear boundaries for UI, shared logic, and Android integrations. |
| D-040 | Use Android Gradle Plugin 9.4.0, Gradle 9.6.0, Kotlin 2.5.0, and JDK 17 as the initial stable build-toolchain baseline, subject to a clean scaffold build and compatibility validation. | Accepted | Chooses the newest documented fully compatible AGP/Kotlin overlap rather than combining individually newer but not fully compatible releases. |
| D-041 | Organize Compose UI by feature inside `app` (`home`, `settings`, `permissions`), with shared `components` and `theme` folders. Keep the main screen focused on essential status/activation and put configuration on a separate Settings screen. | Accepted | Keeps the primary experience uncluttered while giving each UI feature a clear home and shared elements a consistent location. |
| D-042 | Basic supported voice commands must work offline; compare Android SpeechRecognizer and an offline engine such as Vosk before selecting the recognition implementation. | Accepted | Keeps core phone-control commands usable without connectivity while allowing AI fallback for complex requests when online. |
| D-043 | Download the offline speech-recognition model during initial setup instead of bundling a potentially large model in the APK. | Accepted | Keeps the initial APK smaller and lets users download the required language model when setting up offline voice support. Model hosting, integrity checks, download recovery, and storage handling must be evaluated before implementation. |
| D-044 | Initial speech-recognition language scope is English / Indian English only; consider Hindi and other languages later if needed. | Accepted | Keeps initial model selection and recognition-quality testing focused. |
| D-045 | The first supported KOJO command is opening an installed app by its recognized/common app name, using Android's supported launch mechanism; no Accessibility Service is required for this initial action. | Accepted | Delivers a useful, bounded end-to-end command to validate recognition, matching, validation, and native Android execution. |
| D-046 | If app-name resolution produces multiple plausible installed-app matches, KOJO must ask the user to choose instead of guessing or launching one automatically. | Accepted | Prevents unintended app launches and makes ambiguous command handling predictable. |
| D-047 | Defer custom app aliases and nicknames (for example, “YT” or “Insta”) until a later update. Initially, resolve apps using their installed/launcher names and ask the user when multiple plausible matches exist. | Accepted | Keeps the first app-opening implementation simple and testable; alias management can be added after the basic matching flow is reliable. |
| D-048 | App-name matching must be case-insensitive, so capitalization differences do not affect matching (for example, “youtube”, “YouTube”, and “YOUTUBE”). | Accepted | Makes voice and typed commands forgiving and predictable without adding alias complexity. |
| D-049 | Support partial app-name matching against installed/launcher names (for example, “Insta” may match “Instagram”), in addition to case-insensitive matching. If partial matching produces multiple plausible matches, ask the user to choose; do not guess. Custom user-defined aliases remain deferred. | Superseded by D-050 | Partial matching was judged too ambiguous for the initial command set. |

| D-050 | Initially require the full installed/launcher app name for app-opening commands, with case-insensitive matching only. Do not use partial-name matching; defer custom aliases (for example, “YT” or “Insta”) to a later update. | Accepted | Avoids surprising matches such as interpreting “You” as “YouTube”; the initial behavior stays explicit and predictable. |

| D-051 | Evaluate Android SpeechRecognizer and an offline engine such as Vosk with a small prototype on the Android 12 test phone, using the same English / Indian English command set and comparing recognition quality, offline behavior, latency, battery impact, model/app size, compatibility, and maintenance before selecting an engine. | Accepted | A device-based comparison gives evidence from the actual target environment instead of relying on assumptions or advertised capabilities. |

| D-052 | Request microphone permission when the user first enables voice features, explain why it is needed, and keep non-voice app functionality available if permission is denied. Do not repeatedly prompt or bypass Android permission controls. | Accepted | Makes microphone access transparent, user-controlled, and non-blocking for the rest of the app. |

| D-053 | If an app requested by its full installed/launcher name is not installed, show a clear error such as “! YouTube isn't installed on this device.” Do not guess, silently substitute another app, or attempt an unsafe workaround; suggestions can be considered later. | Accepted | Clearly explains why the requested launch cannot happen and avoids unexpected behavior. |

## Provisional technical preferences

| Area | Current preference | Status |
|---|---|---|
| Language | Kotlin | Accepted |
| UI | Jetpack Compose | Accepted |
| Speech input | Vosk plus Android SpeechRecognizer option | Initial direction; validate in prototype |
| Wake-word detection | Lightweight offline detector for “Hey KOJO” | Direction accepted; implementation/library not selected |
| Speech output | Text-only initially; add TTS later | Accepted |
| Interaction UI | Compact Dynamic Island-inspired status/response surface near the top of the screen; distinct listening, processing, responding, and concise error states; auto-dismiss after the fixed 3–5 second follow-up window | Accepted; exact timing and visual design to be tuned |
| Floating activation | Persistent while KOJO is enabled; draggable; consistent active appearance; hidden on lock screen; overlay permission required | Accepted |
| Call/lock safety | Suspend microphone and activation during calls and while device is locked | Accepted; platform behavior and VoIP detection require testing |
| Credential policy | Never handle or bypass device unlock credentials | Strict project rule |
| Local database | Room/SQLite if persistent structured patterns are needed | Proposed |
| AI provider | Not selected | Open |
| Build toolchain | AGP 9.4.0; Gradle 9.6.0; Kotlin 2.5.0; JDK 17 | Initial baseline; verify with clean build |
| Minimum Android version | Android 10 (API 29) | Accepted |
| Application ID | `com.kojo.assistant` | Accepted |
| AI credential protection / backend | Evaluate before integration | Open |
| Speech model | English / Indian English model; evaluate availability, size, license, and recognition quality; download during setup rather than bundling in APK | Open; engine/model not selected |

## Changing a decision

Add a new entry with rationale and mark the old entry superseded. Update the project plan, phases, and architecture as needed. Do not silently rewrite project history.
