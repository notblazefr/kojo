# KOJO Documentation Hub

This directory is KOJO's **planning workspace and project handbook**. It is the durable source of truth for scope, architecture, phases, decisions, implementation guidance, and progress. Read this before planning or changing the project.

## Reading order

- [Project plan](PROJECT_PLAN.md) — vision, scope, non-goals, and success criteria.
- [Phases](PHASES.md) — ordered roadmap, dependencies, steps, and exit criteria.
- [Architecture](ARCHITECTURE.md) — intended components and their boundaries.
- [Development guide](DEVELOPMENT.md) — workflow, coding rules, testing, and security.
- [Decision log](DECISIONS.md) — agreed decisions and open technical questions.

## Maintenance rules

1. Plan against the current phase before implementing.
2. Record meaningful decisions in `DECISIONS.md`, including rationale and status.
3. Phase status must reflect code that exists and has been tested, not just planned work.
4. Keep steps small and acceptance criteria verifiable.
5. Update relevant docs alongside significant implementation or scope changes.
6. Mark old decisions as superseded instead of silently erasing project history.
7. Mark uncertain technical choices as proposed/open until confirmed.

## Status vocabulary

- **Not started** — implementation has not begun.
- **In progress** — work is underway.
- **Blocked** — waiting on a dependency or decision.
- **Implemented** — code exists; acceptance checks may remain.
- **Verified** — acceptance checks passed on the stated environment.
- **Deferred** — intentionally postponed.

## Current status

- Current phase: **Phase 0 — Foundation and technical decisions**
- App implementation: **Not started**
- AI API integration: **Planned for Phase 3**
- Accessibility Service: **Deferred to Phase 4**

When resuming after a context reset, read the root README and this hub first, then the project plan, phases, and relevant architecture/decision pages. Repository documentation takes precedence over stale chat context.
