# KOJO Team Workflow

This guide applies when more than one developer or AI assistant is contributing to KOJO.

## Current collaboration split

The split is by feature ownership to reduce overlapping edits. It is a working assignment, not a permanent restriction; coordinate before changing ownership.

### Primary KOJO maintainer (current ChatGPT/GitHub workflow)

Owns:
- Platform-independent command parsing, command models, validation, and core tests in `core/`.
- Android command execution and device integrations in `platform/`.
- Command pipeline integration, speech-to-command behavior, and shared app lifecycle wiring in `app/ui/commands/`, `CommandActivity.kt`, and `MainActivity.kt`.
- Safety rules, command catalog, architecture decisions, CI/build integration, and AI/API integration planning and implementation.
- Reviewing integration PRs and keeping the decision log and architecture docs accurate.

### Second developer

Owns:
- Floating activation button and overlay presentation in `app/.../service/KojoOverlayService.kt`.
- Visual/UI work in `app/.../ui/home/`, `app/.../ui/permissions/`, `app/.../ui/components/`, and `app/.../ui/theme/`.
- UI polish, accessibility of the interface, overlay layout/drag behavior, and UI-focused device test notes.
- Proposing improvements to the Dynamic Island-style status presentation. Coordinate changes to the status/command contract before editing command-flow code.

The second developer should not independently change `core/`, `platform/`, `CommandScreen.kt`, `CommandActivity.kt`, `MainActivity.kt`, manifests, Gradle files, or GitHub Actions unless the maintainers agree first. The primary maintainer should not make UI/overlay changes in the second developer's owned files without coordinating.

## Branch and pull-request rules

1. Never work directly on `main` or another person's feature branch.
2. Start a personal feature branch from the agreed integration base. For the current floating-assistant milestone, coordinate the base with the maintainers; the intended integration target is `phase-1/floating-assistant-experience`.
3. Use a descriptive branch name, for example `feature/ui-overlay-polish` or `feature/permissions-screen`.
4. Open a pull request into the agreed integration branch. Keep it draft until the work builds and the author has checked the diff.
5. Do not merge a PR without explicit agreement from the project owner.
6. Before editing a file, check whether another open PR or contributor is changing it. If ownership overlaps, discuss first.
7. Keep PRs focused. Avoid unrelated formatting or refactoring in another contributor's files.
8. Rebase/update from the agreed base before requesting review. Resolve conflicts with the file owner; do not blindly choose one side.

## Shared contracts

- The command parser and executor remain the single source of truth for both voice and typed commands.
- UI code should call the existing command flow rather than implement a second parser or executor.
- The overlay service should communicate with the command experience through the agreed intents/actions/status contract. Do not invent new action strings or duplicate service instances.
- Keep wake-word activation deferred. Do not add it without a new explicit project decision.
- Keep the initial native command scope and safety requirements in `DECISIONS.md` and `COMMANDS.md`.
- Do not add Accessibility Service in this phase.
- Do not weaken call, lock-screen, permission, or emergency-call safety rules to make a demo work.

## Required workflow for every contribution

1. Read `README.md`, `docs/README.md`, `docs/DECISIONS.md`, `docs/ARCHITECTURE.md`, `docs/PHASES.md`, `docs/PROJECT_STRUCTURE.md`, and the relevant feature documentation.
2. State the intended change, files likely to change, assumptions, and acceptance checks before significant implementation.
3. Make small, reviewable commits on your own branch.
4. Run the available relevant unit tests, Android build, and lint through the repository's GitHub Actions workflow. Do not claim a check passed until its result is visible.
5. Include in the PR description: purpose, changed behavior, files/areas touched, tests run, device/Android version tested, known limitations, and screenshots or recordings for UI changes when useful.
6. Update documentation in the same PR whenever behavior, architecture, commands, permissions, or decisions change.
7. Treat a successful CI build as a compile/test signal, not proof of Android runtime behavior. Mark device-only checks as pending until actually tested on a device.
8. The project owner reviews and coordinates integration. A feature is complete only after required checks and real-device acceptance tests pass.

## GitHub and security rules

- All source changes and builds use the GitHub repository and GitHub Actions workflow unless the project owner explicitly changes this workflow.
- Never commit API keys, personal access tokens, signing keys, passwords, or other credentials. Use GitHub Actions secrets only when explicitly approved and documented.
- Never request broad permissions for convenience. Follow the permission decisions in `DECISIONS.md`.
- Never claim a feature is implemented, built, tested, or working unless the corresponding evidence exists.
- Do not merge, close, retarget, or rewrite another contributor's PR without agreement.
- If uncertain about an architectural boundary or an existing decision, ask before changing it.

## AI assistant handoff prompt

When a contributor uses a separate AI assistant, give it the prompt below and ask it to follow this guide:

> You are contributing to KOJO, an existing Kotlin Android voice-assistant project in the private GitHub repository `notblazefr/kojo`. Work through GitHub and GitHub Actions; do not assume Android Studio or a local Android SDK is available. First inspect the current repository branch, open PRs, README, and relevant docs. Treat repository documentation and current code as the source of truth, not guesses or stale chat history. You are the second developer and your assigned ownership is the floating activation/overlay service and UI presentation: `app/.../service/KojoOverlayService.kt`, `app/.../ui/home/`, `app/.../ui/permissions/`, `app/.../ui/components/`, and `app/.../ui/theme/`. Do not independently edit `core/`, `platform/`, `CommandScreen.kt`, `CommandActivity.kt`, `MainActivity.kt`, manifests, Gradle files, or CI workflows without first coordinating with the primary maintainer. Create your own feature branch from the integration base agreed by the project owner; for the current milestone the intended PR target is `phase-1/floating-assistant-experience`. Never work directly on main or another contributor's branch, and never merge your PR. Keep changes focused, preserve existing interfaces, and ask before changing shared contracts. Wake-word activation is explicitly deferred; do not implement it. Do not add Accessibility Service in this phase. Preserve microphone, call/lock-screen, overlay-permission, and emergency-call safety requirements. Before significant work, explain the plan, touched files, and acceptance checks. Run tests/build/lint through GitHub Actions and report exact results; do not claim device behavior is verified unless it was tested on a real Android device. Update relevant docs in your PR and include a clear summary, tests, device checks, and limitations. If a requirement conflicts with current code or documentation, stop and ask the project owner rather than silently changing project scope.
