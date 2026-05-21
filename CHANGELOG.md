# Changelog

All notable changes to Nexus Files are documented here.
Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Versioning: [Semantic Versioning](https://semver.org/).

---

## [0.2.0] — 2026-05-21 — Phase 1: Android MVP

### Added

**Rust: `nexus_dedup` crate**
- 3-pass duplicate detection: exact SHA-256 hash (conf 100), sequential-copy name patterns (conf 85), cross-extension same-stem (conf 70).
- 11 unit tests covering all passes, edge cases, and idempotency.

**Rust: `nexus_history` crate**
- SQLite WAL (rusqlite + bundled) for every file mutation: Move, Rename, Trash, Mkdir.
- `HistoryDb`: `open`, `record` (UUID v4 action IDs), `undo` (marks undone, returns entry), `list` (newest-first, limit), `prune_old` (30-day retention).
- 10 unit tests covering full CRUD lifecycle.

**Rust: `nexus_core` UDL extension (10 new functions)**
- File operations: `move_file`, `rename_file`, `trash_file`, `mkdir_p` — all WAL-backed, return action UUID.
- `undo_action` — reverses Move/Rename/Trash, marks undone in WAL.
- `find_duplicates` — delegates to `nexus_dedup`, returns `DuplicateGroup` list.
- `get_history` — queries history DB, returns `HistoryEntry` list.
- `search_files` — case-insensitive in-memory search with optional category filter.
- `get_suggestions` — filters classified files ≥ 70% confidence into `OrganizeSuggestion` list.
- `apply_suggestion` — moves file to suggested folder, records in WAL.
- 9 integration tests covering move+undo, trash, search, dedup, suggestions.

**Android: Navigation + DataStore**
- Navigation Compose with 8 routes: Onboarding, Home, Scan, Suggestions, Search, Duplicates, History, Settings.
- `UserPreferencesRepository` backed by DataStore (onboarding flag, dark mode).
- `MainViewModel` reads preferences to determine start destination.

**Android: Onboarding screen (4 pages)**
- HorizontalPager with custom dot indicator, Skip/Next/Get Started CTAs.
- Writes `onboardingComplete` to DataStore on finish; navigates to Home.

**Android: Home screen redesign**
- Storage ring (Canvas donut chart, amber at 75%, red at 90%).
- 2-column category grid with per-category file counts.
- Quick-action chips (Suggestions, Duplicates, Search).
- Scan FAB navigates to Scan screen.

**Android: Scan screen**
- Indeterminate spinner while scanning, animated count-up on completion.
- Canvas confetti animation + haptic feedback on done.
- Navigates to Suggestions on "Review" tap.

**Android: Suggestions / AI Organize screen**
- `SwipeToDismiss` per item (right=approve, left=reject).
- Confidence badge (green ≥ 90%, amber 70–89%, red < 70%).
- "Approve All" / "Reject All" bulk actions.
- Persistent "Undo Last Batch" bottom bar.

**Android: Search screen**
- Material 3 `SearchBar`, category filter chips, sort (Name/Date/Size).
- `ModalBottomSheet` file detail on tap.

**Android: Duplicates screen**
- `ElevatedCard` per group with `duplicateType` badge.
- "Keep Best" trashes all non-first files; per-file trash buttons.

**Android: History screen**
- Timeline of WAL actions with per-entry Undo button (disabled if already undone).

**Android: Settings screen**
- Light/System/Dark theme toggle (DataStore-backed).
- App version display, "Clear app data" with confirmation dialog.

### Tests
- 48 Rust unit tests (all passing).
- Android: 13 JVM unit tests across 6 ViewModel test classes (all passing).
- Lint: 0 errors.

### Phase 1 exit criterion
✅ User can install, scan, review suggestions, approve/organize files, and undo — entirely offline.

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
