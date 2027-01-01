# KOJO Project Structure Guide

This guide defines where code belongs and how the repository should stay understandable as KOJO grows. The four-module layout below reflects the current Gradle project; individual feature files may evolve as responsibilities are separated.

## Starting layout

```text
KOJO/
├── app/                         # Android app entry point, UI, and lifecycle
│   └── src/main/
│       ├── java/com/kojo/assistant/
│       │   ├── ui/              # Feature-organized Compose UI
│       │   │   ├── home/        # Main status/control screen
│       │   │   ├── settings/    # App settings
│       │   │   ├── permissions/ # Permission explanation/status UI
│       │   │   ├── components/  # Reusable UI components
│       │   │   └── theme/       # Colors, typography, shapes, theme
│       │   ├── service/         # App-owned Android services
│       │   └── MainActivity.kt
│       └── res/                 # Android resources
│
├── core/                        # Platform-independent models and rules
│   └── src/main/java/com/kojo/core/
│       ├── command/             # Command definitions, catalog, dispatch contracts
│       ├── model/               # Shared data models and result types
│       └── security/             # Validation and policy rules
│
├── voice/                       # Speech output providers and playback controller\n│   └── src/main/java/com/kojo/voice/\n│\n├── platform/                    # Android-specific integrations
│   └── src/main/java/com/kojo/platform/
│       ├── permissions/         # Permission checks and request helpers
│       ├── intents/             # Intent-based app/system actions
│       └── device/              # Supported device/platform operations
│
├── docs/                        # Project plans, decisions, and guides
├── README.md
└── settings.gradle.kts
```

Gradle module inclusion and source sets are established in the current Android project. Keep package paths consistent with the application ID and module namespaces.

## What belongs where

### `app`
- `MainActivity`, Compose UI, navigation, UI state, and app startup.\n- Organize UI by feature: `ui/home/`, `ui/settings/`, and `ui/permissions/`.\n- Put genuinely reusable Compose elements in `ui/components/`; keep design tokens and theme setup in `ui/theme/`.\n- Keep the main screen focused on essential status and activation controls. Put configuration in a separate Settings screen.
- Android lifecycle coordination and app-owned foreground-service entry points.
- Wiring/injection of core and platform implementations.
- No command interpretation rules or direct business logic embedded in Composables.

### `core`
- Command and intent models, typed parameters, result/error types.
- Command catalog, matching/dispatch contracts, and validation rules.
- Rules that can be unit-tested without Android framework dependencies.
- No Activity, Service, Android Context, UI toolkit, or direct device operations.

### `platform`
- Android SDK integrations, permissions, intents, and device capabilities.
- Adapters that implement interfaces defined by core where appropriate.
- No Compose screens and no natural-language/AI decision-making.

### Future modules
The `voice` module owns speech-output providers, playback orchestration, speech text preparation, and voice-output tests. Existing speech recognition remains in `app` for now and must not be coupled to speech synthesis. Move recognition into `voice` only as a separately scoped change. Add other modules only when a real boundary or build/test need justifies them; do not split folders into modules prematurely.

## UI navigation and organization

Use a simple main-screen-first navigation model. The main screen contains essential KOJO status and activation controls; a separate Settings destination contains configuration. Do not turn the main screen into a dashboard or expose every setting there. Add further destinations only when a real user workflow needs them.

Feature folders own their screen-specific composables and UI state. Shared components belong in `ui/components/` only when they are reused or represent a consistent app-wide pattern. Theme definitions belong in `ui/theme/`; avoid scattering colors, typography, and shapes across screens.

## Dependency direction

- `app` may depend on `core` and `platform`.
- `platform` may depend on `core` to implement its contracts.
- `core` must not depend on `app`, `platform`, Android framework APIs, or Compose.
- Avoid circular dependencies. If two modules need a shared type, place the neutral type in `core`.
- Future `voice` should depend on core contracts where needed; core must not depend on voice.

## Placement decision checklist

Before adding a file, ask:
1. Is it UI, navigation, app startup, or Android lifecycle wiring? Put it in `app`.
2. Is it a reusable rule, command model, validation rule, or platform-neutral contract? Put it in `core`.
3. Does it call Android APIs, check Android permissions, or create Android intents? Put it in `platform`.
4. Is it speech capture, transcription, or wake-word detection? Put it in the future `voice` module once that module is introduced.
5. Does it fit nowhere cleanly? Discuss the boundary before creating a new module or dumping it into a miscellaneous folder.

## Organization rules

- One clear owner for each feature; avoid duplicate implementations.
- Prefer descriptive names that explain responsibility. Avoid vague names such as `Utils`, `Misc`, or `Common` unless the contents are genuinely cohesive.
- Keep files focused. Split a file when it has multiple unrelated responsibilities, not just because it reaches an arbitrary line count.
- Group by feature/responsibility; avoid deep folder nesting without a clear benefit.
- Keep UI rendering separate from command execution and platform operations.
- Use interfaces at meaningful boundaries, not for every class.
- Do not introduce a dependency or module without a documented reason.
- Tests should mirror the module and package they cover: unit tests close to the owning module; Android/device tests where platform behavior is required.
- Update this guide whenever the agreed structure changes.

## Example placements

| Item | Location | Reason |
|---|---|---|
| Compose status surface | `app/.../ui/` | UI concern |
| Floating overlay service | `app/.../service/` | App lifecycle and UI surface |
| Command intent data class | `core/.../command/` | Platform-neutral command model |
| Parameter validation rule | `core/.../security/` | Testable safety rule |
| Permission state checker | `platform/.../permissions/` | Android permission integration |
| Open-app intent adapter | `platform/.../intents/` | Android intent operation |
| TTS provider and playback controller | `voice/` module | Speech-output responsibility |

## Change policy

Keep the starting structure small. Propose a new module only when a subsystem has enough independent responsibility, dependencies, or testing needs to justify it. Record significant structural changes in `docs/DECISIONS.md` and update this guide in the same change.
