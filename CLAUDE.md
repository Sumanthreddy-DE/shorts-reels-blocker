# shorts-reels-blocker

Android app for personal use: after 5 minutes of YouTube Shorts it presses Home and keeps Shorts closed for 30 minutes (normal videos stay open); from 23:00 to 10:00 it closes YouTube, Instagram and Brave. Public repo: keep personal data out of tracked files.

**Start here:** `docs/exec-plans/active/2026-12-10-shorts-guard-v1.md` (v1 plan, Task 1 first).

## Navigation

| Resource | Purpose |
|---|---|
| `ARCHITECTURE.md` | Domain model, layers, dependency rules |
| `docs/design-docs/core-beliefs.md` | Non-negotiable operating principles |
| `docs/design-docs/index.md` | All design docs + verification status |
| `docs/exec-plans/active/` | In-progress execution plans |
| `docs/exec-plans/completed/` | Finished plans (historical record) |
| `docs/references/` | External API docs, vendor llms.txt |

## Stack

- **Language**: 
- **Framework**: 
- **Database**: 
- **Package manager**: 

## Dev commands

```bash
# Dev:    
# Test:   
# Lint:   
# Build:  
```

## Rules (project overrides)

- **exec-plans**: Plans save to `docs/exec-plans/active/YYYY-MM-DD-<slug>.md`. This overrides the write-plan skill default (`docs/superpowers/plans/`). Move to `docs/exec-plans/completed/` when task is done.
- **lint**: Before committing, run `bash scripts/lint-arch.sh`. Do not suppress violations without an inline comment explaining why.
- **design-docs/index.md**: Add a row whenever a new design doc is created. Keep Status column current (✓ current / ⚠ needs review / ✗ outdated).
