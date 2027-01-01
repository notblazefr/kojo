# KOJO Team Workflow

This guide applies when more than one developer or AI assistant is contributing to KOJO.

## Shared collaboration model

KOJO is developed collaboratively by the project owner and contributing developers/AI assistants. Work is coordinated by feature and current task, not by permanent ownership of a person or assistant.

1. Either contributor may take the next agreed task. Before editing, inspect the latest repository state, open PRs, and recent commits.
2. The active task owner states the intended behavior, files likely to change, and acceptance checks.
3. Coordinate before editing files that another open PR or active task is also changing, especially shared overlay, navigation, command, manifest, Gradle, and CI files.
4. Prefer one agreed integration baseline and small feature branches. Do not assume an older primary-work or UI branch is the latest base.
5. Keep changes focused and preserve existing working behavior. The other contributor reviews the diff and test evidence before integration.
6. A successful CI build is not proof of device behavior. Keep device-only acceptance checks explicitly pending until tested.

## Branch and pull-request rules

1. Do not work directly on `main` or another contributor's feature branch unless explicitly agreed.
2. Start a descriptive feature or maintenance branch from the latest agreed integration baseline. Confirm the base with the other contributor before branching.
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

> You are contributing to KOJO, an existing Kotlin Android voice-assistant project in the GitHub repository `notblazefr/kojo`. Work through GitHub and GitHub Actions; do not assume Android Studio or a local Android SDK is available. First inspect the current repository branch, open PRs, README, and relevant docs. Treat repository documentation and current code as the source of truth, not guesses or stale chat history. You are the second developer and your assigned ownership is the floating activation/overlay service and UI presentation: `app/.../service/KojoOverlayService.kt`, `app/.../ui/home/`, `app/.../ui/permissions/`, `app/.../ui/components/`, and `app/.../ui/theme/`. Do not independently edit `core/`, `platform/`, `CommandScreen.kt`, `CommandActivity.kt`, `MainActivity.kt`, manifests, Gradle files, or CI workflows without first coordinating with the primary maintainer. Create your own feature branch from the integration base agreed by the project owner; for the current milestone the intended PR target is `phase-1/floating-assistant-experience`. Never work directly on main or another contributor's branch, and never merge your PR. Keep changes focused, preserve existing interfaces, and ask before changing shared contracts. Wake-word activation is explicitly deferred; do not implement it. Do not add Accessibility Service in this phase. Preserve microphone, call/lock-screen, overlay-permission, and emergency-call safety requirements. Before significant work, explain the plan, touched files, and acceptance checks. Run tests/build/lint through GitHub Actions and report exact results; do not claim device behavior is verified unless it was tested on a real Android device. Update relevant docs in your PR and include a clear summary, tests, device checks, and limitations. If a requirement conflicts with current code or documentation, stop and ask the project owner rather than silently changing project scope.
