# Changelog

All notable changes to Nexus Files are documented here.
Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Versioning: [Semantic Versioning](https://semver.org/).

---

## [0.1.0] — 2026-05-21 — Phase 0: Foundation

### Added

**Rust workspace (`crates/`)**
- `nexus_proto` — shared types (`FileCategory`, `ScannedFile`, `Classification`, `ClassifiedFile`), `NexusError` enum, and core traits (`FileScanner`, `FileClassifier`, `ProgressSink`).
- `nexus_scanner` — `WalkDirScanner`: recursive filesystem walker with graceful permission-error handling and progress reporting every 100 files.
- `nexus_classifier` — `RuleClassifier`: rule-based file classifier covering 80+ file extensions and 60+ folder patterns (Screenshots, Finance, Career, Legal, Downloads, Camera, Music, etc.). Includes `clean_name` utility for filename normalization.
- `nexus_cli` — CLI binary (`nexus`) for local smoke-testing: scans a path and prints classified results as a table or JSON.
- `nexus_core` — UniFFI umbrella crate exposing `scan_and_classify(root)` and `core_version()` to native Android/iOS via generated JNI bindings.

**Android app (`android/`)**
- Kotlin + Jetpack Compose shell targeting API 29+.
- Material 3 Expressive theming with deep indigo `#3D3DDB` seed and dynamic color on API 31+.
- `HomeScreen` + `HomeViewModel`: permission-request flow → scan → `LazyColumn` of classified files with category chips and confidence badges.
- Hilt DI, `NexusCoreRepository` wrapping the UniFFI call on `Dispatchers.IO`.
- Full TalkBack accessibility: every actionable element has a `contentDescription`.
- **No `INTERNET` permission** in the manifest.

**CI (`.github/workflows/ci.yml`)**
- `rust-check` job: `cargo fmt`, `cargo clippy -D warnings`, `cargo test`, `cargo deny check`.
- `android-check` job: JDK 17 + Android SDK setup, Gradle lint + unit tests.

**Docs**
- `README.md` — prerequisites and 5-minute build guide.
- `CONTRIBUTING.md` — branch naming, commit style, subagent workflow.
- `SECURITY.md` — threat model and responsible disclosure.
- `docs/specs/2026-05-21-phase0-foundation.md` — Phase 0 spec.
- `LICENSE` — MIT.

### Test coverage
- 20 Rust unit tests across `nexus_proto`, `nexus_scanner`, `nexus_classifier`, `nexus_core`.
- 3 Android JVM unit tests in `HomeViewModelTest`.

### Phase 0 exit criterion
✅ Android app builds and, when installed on a real device (API 29+) with storage permission granted, renders a `LazyColumn` of files classified by the Rust core.
