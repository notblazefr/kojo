# KOJO

KOJO is an Android voice assistant focused on practical phone control through natural language.

> **Project status:** Planning / foundation. The repository is the source of truth for project decisions and progress.

## Project direction

- **Build level:** Advanced (not the deferred Full edition).
- **Intelligence:** Hybrid: local matching for known commands; AI API fallback for unfamiliar or complex requests.
- **Listening:** Push-to-talk / floating-button activation first; wake-word activation is explicitly deferred.
- **Control:** Start with native Android APIs and intents. Accessibility Service is a later, explicitly permissioned capability.
- **Offline behavior:** Core known commands should work without an internet connection or AI API key.

## Start here

Read [the documentation hub](docs/README.md), then [the project plan](docs/PROJECT_PLAN.md), [phases](docs/PHASES.md), [architecture](docs/ARCHITECTURE.md), [development guide](docs/DEVELOPMENT.md), [project structure](docs/PROJECT_STRUCTURE.md), [team workflow](docs/TEAM_WORKFLOW.md), and [decision log](docs/DECISIONS.md).

## Instructions for contributors and AI assistants

- Treat `docs/` as the canonical planning area and long-term project guide.
- Before significant work, read this README and the relevant documents in `docs/`.
- Keep documentation in sync with implementation and decisions.
- Do not silently change agreed scope or architecture; explain trade-offs and ask before major changes.
- Work in small, testable steps. Never claim a feature works until tested on an appropriate Android device/emulator.
- Never commit API keys, access tokens, signing secrets, or credentials.
- Request only necessary Android permissions and handle denial gracefully.
- Do not use Accessibility Service in the initial native-control phase; it is planned for a later phase and must be opt-in.
- Keep local commands working independently of the AI API.
- AI output must be validated against a defined command schema before any action is executed. Never execute arbitrary model-generated code or instructions.
- When resuming after a context reset, use repository docs as the source of truth rather than relying on chat memory.

## Provisional technology

Kotlin, Android SDK, Jetpack Compose, Android speech APIs and/or an offline speech engine, Room/SQLite for local command patterns, Android intents/APIs, and an AI provider API. Exact libraries and minimum Android version will be confirmed in Phase 0.

## Current milestone

**Phase 1 — Native voice commands and floating assistant experience.** Implementation is in progress; CI and Android-device acceptance checks are required before this milestone is considered complete.
