# KOJO Development Guide

## Before making changes

1. Read the root README and [documentation hub](README.md).
2. Check current phase and exit criteria in [PHASES.md](PHASES.md).
3. Review [ARCHITECTURE.md](ARCHITECTURE.md) and [DECISIONS.md](DECISIONS.md).
4. Inspect the actual repository state; do not assume planned files or features already exist.

## Build toolchain baseline\n\nThe initial toolchain baseline is Android Gradle Plugin 9.4.0, Gradle 9.6.0, Kotlin 2.5.0, and JDK 17. Keep versions pinned (never use dynamic `+` versions). Validate the complete combination with a clean Gradle sync/build when the Android scaffold is created; update the decision log if compatibility testing requires a change.\n\n## Working principles

- Make small, reviewable changes.
- Separate UI, interpretation, validation, and Android execution.
- Prefer public Android APIs and intents over UI automation.
- Do not add Accessibility Service before Phase 4.
- Keep local commands independent of network and AI availability.
- Use typed models and explicit command registration.
- Add tests alongside meaningful behavior changes.
- Document platform limitations instead of promising unsupported behavior.

## Security and privacy

- Never commit API keys, signing keys, tokens, passwords, or credentials.
- Use local ignored configuration or a secure backend; verify ignore rules.
- Do not place a long-lived provider secret in a distributed APK.
- Request permissions only when needed and explain their purpose. Request microphone permission when voice features are first enabled; if denied, preserve non-voice functionality, disable voice features, and do not repeatedly prompt or bypass Android permission controls.
- Treat transcripts and AI responses as untrusted input.
- Validate AI output against a strict schema and allowlist before dispatch.
- Never execute arbitrary code, shell commands, or model-generated instructions.
- Do not bypass Android permission or consent flows.
- Make microphone and Accessibility operation visible and controllable.

## Testing expectations

- Unit-test phrase matching, parameter validation, and command dispatch.
- Test Android integrations on an emulator and a real device where possible.
- Test permission granted, denied, and revoked states.
- Test no-network and API-failure scenarios.
- Test lifecycle, background restrictions, and battery behavior for listening modes.
- Record device model, Android version, steps, expected result, and actual result for manual tests.
- Mark a feature **Verified** only after acceptance checks pass.

## Documentation update checklist

For significant changes, record what changed and why, current status, test environment/results, known limitations, follow-up work, and any new or superseded decisions.
