# Active Plan

> Overwrite this file with the current in-flight plan when you start a task. When the task is done, archive this file to `.claude/plans/archive/YYYY-MM-DD-<slug>.md`.

## Status
**Phase 0 — Foundation** — COMPLETE (2026-05-21)

Spec: `docs/specs/2026-05-21-phase0-foundation.md`

## Task Progress

| Task | Owner | Status |
|------|-------|--------|
| T0 — Scaffold repo structure | main thread | ✅ Done |
| T1 — Cargo workspace + nexus_proto | rust-implementer | ✅ Done |
| T2 — nexus_scanner | rust-implementer | ✅ Done |
| T3 — nexus_classifier | rust-implementer | ✅ Done |
| T4 — nexus_cli harness | rust-implementer | ✅ Done |
| T5 — nexus_core + UniFFI | rust-implementer | ✅ Done |
| T6 — Android shell | android-implementer | ✅ Done |
| T7 — GitHub Actions CI | main thread | ✅ Done |
| T8 — Docs + bookkeeping | main thread | ✅ Done |
| T9 — QA + Review | qa-engineer / reviewer | ✅ Done |

## Exit Criterion
✅ Android app shows a list of real device files classified by the Rust core.

## Next Action
Start Phase 1 — Android MVP. See PRD §14 (Phase 1, Week 3–6).
Tasks: Group A features, onboarding, permissions, home, scan, suggestions, search, duplicates, history, settings. Material 3 Expressive theming. Accessibility audit pass.
