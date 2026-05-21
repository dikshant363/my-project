# Spec: Phase 0 — Foundation

**Date:** 2026-05-21
**Phase:** 0
**PRD ref:** §14 (Phase 0 — Foundation, Week 1–2)
**Status:** Approved, in-flight

---

## What and Why

Nexus Files needs a buildable skeleton before any feature work can begin. Phase 0 establishes:

1. A Rust Cargo workspace with the shared core crates needed by every subsequent phase.
2. A minimal Android shell that proves the Rust ↔ Kotlin bridge works end-to-end.
3. CI so every future PR is automatically checked.

**Exit criterion:** An Android APK can be installed on a real device (API 29+), the user grants storage permission, and the app renders a `LazyColumn` of real device files with their categories — all computed by the Rust core via UniFFI.

---

## Scope

### In scope

- `Cargo.toml` workspace root + `deny.toml`
- `crates/nexus_proto` — shared types, error enum, core traits
- `crates/nexus_scanner` — `WalkDirScanner` implementing `FileScanner`
- `crates/nexus_classifier` — `RuleClassifier` implementing `FileClassifier` (rule-based, no ML)
- `crates/nexus_cli` — CLI binary for local smoke-testing
- `crates/nexus_core` — UniFFI umbrella; exposes `scan_and_classify` to Android
- `android/` — minimal Kotlin + Compose shell (MainActivity, HomeScreen, HomeViewModel)
- `.github/workflows/ci.yml` — Rust + Android CI
- `docs/`, `README.md`, `CHANGELOG.md`, `CONTRIBUTING.md`, `SECURITY.md`, `LICENSE`

### Out of scope (Phase 1+)

- ML classifier (DistilBERT) — Phase 2
- LLM, embeddings, vector DB — Phase 2
- Full Android MVP screens (onboarding, suggestions, duplicates, vault) — Phase 1
- iOS, desktop — Phase 5, 6

---

## Acceptance Criteria

1. `cargo fmt --check` passes with zero diffs.
2. `cargo clippy --workspace -- -D warnings` passes with zero warnings.
3. `cargo test --workspace` — all tests green, including:
   - `nexus_proto`: serde round-trip for `Classification`; all `FileCategory` variants serialize
   - `nexus_scanner`: happy-path scan of a tempdir; error on nonexistent path
   - `nexus_classifier`: 15-file golden test (100% match); name-cleaner; empty-filename fallback
   - `nexus_core`: `scan_and_classify(".")` returns non-empty list
4. `cargo deny check` — no license or advisory violations.
5. `./gradlew :app:lint` — zero new warnings.
6. `./gradlew :app:test` — `HomeViewModelTest` passes.
7. `./gradlew :app:assembleDebug` — APK builds successfully, size < 5MB (no models bundled).
8. Installed on API 29+ device/emulator: app shows classified file list sourced from Rust.
9. No `INTERNET` permission in `AndroidManifest.xml`.
10. `CHANGELOG.md` has a `[0.1.0]` entry dated 2026-05-21.

---

## Non-Negotiable Checks

Per CLAUDE.md and PRD §2:
- Zero network calls in any crate.
- No `unsafe` in Rust without a `// SAFETY:` block.
- No `unwrap()` / `expect()` outside test modules.
- No `INTERNET` permission in the Android manifest.
- MIT license on all new files.

---

## Key Design Decisions

- `nexus_proto` owns all shared traits — `nexus_scanner` and `nexus_classifier` never import each other.
- UniFFI dictionary `ClassifiedFile` uses flat string fields (not Rust enums) to keep the Kotlin surface simple.
- Phase 0 classifier is rule-based only; confidence ≥ 90 for known extension, 95 for extension + folder pattern, 70 for folder pattern alone, 50 for unknown.
- Android shell requests only `READ_MEDIA_*` / `READ_EXTERNAL_STORAGE` — `MANAGE_EXTERNAL_STORAGE` is commented out with an explanatory note.
