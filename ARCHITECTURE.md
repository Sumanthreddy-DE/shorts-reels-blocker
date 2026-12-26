# Architecture: shorts-reels-blocker

## Domain

[What this system does in 2-3 sentences. Business context, not tech.]

## Layer model

Dependency direction flows top → bottom. Upper layers import lower; never reverse.

```
[Domain]
├── types/     — pure types, no logic, no imports from sibling layers
├── config/    — constants, env. Imports: types/
├── repo/      — data access. Imports: types/, config/
├── service/   — business logic. Imports: types/, config/, repo/
├── api/       — HTTP handlers. Imports: service/
└── ui/        — frontend. Imports: types/, api/ (via generated client)
```

Cross-cutting (auth, logging, telemetry) → inject via provider/DI, not direct import.

## Package map

```
src/
├── [domain]/   — [what it owns]
└── shared/     — types and utils shared across domains
```

## Enforced invariants

- No circular imports (enforced by: _add linter_)
- Layer boundaries respected (enforced by: _add linter_)
- Max file size: 800 lines
- No magic strings for domain values (enums/const maps only)

## Decision log

<!-- YYYY-MM-DD — decision — why (one line each) -->

- 2026-12-26 — The 30-minute lock covers Shorts only, not all of YouTube (replaces the v1 constraint) — YouTube reopens on the Shorts player, so a full lock meant normal videos could never be reached.
- 2026-12-26 — Leaving Shorts is a ladder: Back, then the Subscriptions link, then the phone home screen — no single exit is certain on every YouTube version, and the last step keeps the lock closed.
- 2026-12-26 — The night block is a list of blocked apps, not a list of allowed ones — calls, alarms, maps and travel apps can never be blocked by mistake.
- 2026-12-26 — Night settings can change only between the end of the block and 18:00, and test mode ends after 10 minutes — neither can be used as a way out in the evening.
