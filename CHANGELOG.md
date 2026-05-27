# Changelog

All notable changes to Nexus Files are documented here.
Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Versioning: [Semantic Versioning](https://semver.org/).

---

## [0.5.0] — 2026-05-27 — Phase 4a: Specialized Features

### Added

**R0 — INTERNET permission fix**
- Removed `INTERNET` from release `AndroidManifest.xml` (PRD §2.1 non-negotiable).
- Added `android/app/src/debug/AndroidManifest.xml` overlay that grants `INTERNET` in debug builds only (for dev-time model downloads).

**Rust: `nexus_ocr` crate** — on-device OCR
- `OcrEngine` trait + `PaddleOcrEngine`: ONNX inference, 3×48×320 NCHW input, greedy CTC decode, per-line confidence aggregation.
- `TesseractEngine` stub (returns `OcrModelLoadFailed` until linked).
- `ocr_file(path, model_dir)` public entry point; dispatches to PaddleOCR.
- 7 unit tests.

**Rust: `nexus_vision` crate** — MobileCLIP-S0 image embeddings
- `VisionModel` trait with `embed_image(&Path) -> Result<Vec<f32>>` + `dims() -> usize`.
- `MobileClipEngine`: ONNX session, NCHW [1,3,256,256] input (decision #30), CLIP mean/std normalization, 512-dim L2-normalized output.
- `embed_image(path, model_path)` public entry point.
- 5 unit tests.

**Rust: `nexus_dedup` — Pass 4 visual similarity**
- `DuplicateType::VisualSimilar` variant.
- `find_duplicates_visual(files, model)`: separate function (decision #25) with `&dyn VisionModel` injection.
- Extension gating: jpg/jpeg/png/webp/heic/heif/gif/bmp/avif (decision #32).
- Confidence linearly interpolated 60–80% from cosine threshold 0.92 to 1.0.
- 5 new unit tests (mock VisionModel, threshold boundary, embed-failure skip, non-image skip).

**Rust: `nexus_vault` crate** — encrypted vault
- `VaultDb` (SQLite): `vault_items` schema with `original_path_enc` (AES-GCM, decision #28), `path_nonce`, `blob_path`, `nonce`, `salt`, `created_at`, `tags_json`.
- `seal_file`: Argon2id key derivation (64MiB/3iter), AES-256-GCM encryption, plaintext file removal, VaultSeal WAL entry.
- `unseal_file`: decrypts content + path, writes to `vault_tmp/`; passphrase zeroized (decision #29).
- `list_vault_items`, `delete_vault_item`, `cleanup_vault_tmp` (decision #27).
- 8 unit tests (round-trip, wrong passphrase, nonce uniqueness, VaultSeal WAL pruning).

**Rust: `nexus_history` — VaultSeal/VaultUnseal WAL support**
- `ActionType::VaultSeal` and `VaultUnseal` variants.
- `HistoryEntry.metadata: Option<String>` field (stores vault item ID for VaultSeal).
- `prune_old()`: exempts `VaultSeal` entries to prevent orphaned .enc blobs (decision #33).
- New test `prune_keeps_vault_seal_entries`.

**Rust: `nexus_core` UDL + lib — Phase 4a surface (R5)**
- New UDL dictionaries: `OcrResult { text, confidence }`, `VaultItem { id, original_name, tags, created_at_ms }`.
- 11 new `NexusError` variants: `OcrModelLoadFailed`, `OcrPreprocessFailed`, `OcrUnsupportedScript`, `OcrInferenceFailed`, `VisionModelLoadFailed`, `VisionInferenceFailed`, `VaultDbError`, `VaultItemNotFound`, `VaultAuthenticationRequired`, `VaultCryptoFailed`, `VaultDecryptionFailed`.
- 9 new namespace functions: `ocr_file`, `embed_image_file`, `find_duplicates_visual`, `seal_file`, `unseal_file`, `list_vault_items`, `delete_vault_item`, `cleanup_vault_tmp`.
- 7 new Phase 4a unit tests in nexus_core.
- Kotlin UniFFI bindings regenerated via `tooling/uniffi/generate.sh`.

**Android: VaultScreen + VaultViewModel (A1)**
- `VaultUiState`: `Loading / Locked / Unlocked(items) / Error`.
- `VaultScreen`: opaque locked tiles (not blurred — decision #9), session-locked vault.
- `VaultStatusBanner`: always-visible session status pinned below TopAppBar (decision #10).
- `EnrollmentDialog`: passphrase + confirmation re-entry, min 8 chars, strength indicator (decision #11), permanent data-loss warning (decision #12).
- Session passphrase held in-memory; zeroized on ViewModel cleared.
- `NexusRoute.Vault` added; reachable from Home quick-actions.

**Android: KnowledgeGraphScreen force-directed canvas (A2)**
- Replaced `LazyColumn` list with Fruchterman–Reingold force-directed `Canvas` (decision #35).
- Max 100 visible nodes; overflow badge shows "+N more".
- Pinch-zoom (0.3× – 3.0×, decision #17) and pan via `detectTransformGestures`.
- One-time first-visit `ModalBottomSheet` tutorial (decision #16).
- KgEdge data passed to screen via updated `KgUiState.Loaded`.
- Labels drawn via native canvas `drawText`; min 48dp node touch targets (decision #15).

**Android: MonitoringWorker + TrashScreen (A3)**
- `MonitoringWorker` (`@HiltWorker`): checks for ≥ 5 new suggestions and trash items ≥ 30 days old; posts `NotificationCompat` notifications with rate-limiting (no auto-purge, PRD §2.5).
- `MonitoringWorker.createNotificationChannels` called from `NexusApplication.onCreate`.
- `TrashScreen` + `TrashViewModel`: sticky header (count, nearest expiry badge), `SearchBar`, sort `DropdownMenu` (newest/oldest/expiring soon, decision #20), `AlertDialog` guard on "Delete now" + "Empty Trash" (decision #18).
- `NexusRoute.Trash` added; reachable from Home quick-actions.

### Changed
- `HomeScreen` / `QuickActionsRow`: expanded to two chip rows adding Vault and Trash shortcuts.
- `UserPreferencesRepository`: added `vaultEnrolled` preference key.
- `ModelRepository`: added `vaultDbPath()`, `vaultDir()`, `vaultTmpDir()` paths.
- `NexusCoreRepository`: added vault methods (`sealFile`, `unsealFile`, `listVaultItems`, `deleteVaultItem`, `cleanupVaultTmp`) and `getTrashItems()`.
- `ModelRepository`: fixed pre-existing `getColumnIndex` lint error → `getColumnIndexOrThrow`.

### Fixed
- INTERNET permission not removed from release manifest (PRD §2.1 non-negotiable).
- `prune_old()` could delete VaultSeal WAL entries leaving orphaned .enc blobs.
- `TrashScreen` "Delete permanently" button was calling `restore()` (moving file back to original location) instead of deleting it. Fixed by adding `purge_from_trash` and `empty_trash` to Rust core, UDL, and the Kotlin layer.
- `nexus_ocr`: `clippy::erasing_op` hard errors from NCHW channel-offset constants (`0 * 48 * 320`) — fixed with named `CHANNEL_STRIDE` constant.
- `nexus_vision`: `clippy::excessive_precision` warnings on canonical CLIP normalization constants — suppressed with `#[allow]` + explaining comment.
- Unused `ListItem` import and dead `EXPIRY_WARNING_MS` constant in `TrashScreen`.

**Rust: `nexus_core` — Trash management (purge)**
- Added `purge_from_trash(action_id, db_path)`: marks WAL entry undone then deletes the file from the trash folder (permanent, irreversible).
- Added `empty_trash(db_path)`: purges all un-done Trash WAL entries; returns count of items deleted.
- 2 new unit tests (`purge_from_trash_deletes_file_and_marks_undone`, `empty_trash_removes_all_trashed_files`).
- UDL updated with two new namespace functions; Kotlin bindings regenerated.

**Android: Trash hard-delete wiring**
- `NexusCoreRepository.purgeFromTrash()` and `emptyTrash()`.
- `TrashViewModel.permanentlyDelete()` and `emptyTrash()`.
- `TrashScreen` dialogs now call correct ViewModel methods.

---

## [0.4.0] — 2026-05-21 — Phase 3: Intelligence

### Added

**Rust: `nexus_kg` crate** — SQLite knowledge graph
- `KgDb`: entities, edges, observations tables; `upsert_entity`, `upsert_edge`, `list_entities`, `list_edges`, `files_for_entity`, `wipe`, `export_json`.
- `extract_from_files`: deterministic entity extraction (file→folder→topic→date→device) using filename/path patterns. No LLM quota consumed.
- 10 unit tests.

**Rust: `nexus_agent` crate** — autonomous agent + trust model
- `TrustLevel` (L0/L1/L2), `TrustStats`, `AgentProposal`.
- `TrustDb`: SQLite `trust_outcomes` table; `record_outcome`, `get_stats`.
- `derive_proposals`: converts classified files to ranked agent proposals.
- `should_auto_apply`: gate — L0 never, L1 confidence > 0.95, L2 confidence > 0.85 (both require `reversible = true`).
- `is_protected_path`: safety guard blocking DCIM/Camera, .thumbnails, Android/data.
- 11 unit tests including `auto_apply_10_proposals_all_reversible` (exit criterion proof).

**Rust: `nexus_scheduler` crate** — job schedule logic
- `ScheduledJob`, `JobType`, `should_run` (respects interval, disabled flag, battery < 20%).
- `default_jobs`: IncrementalScan (6h), EmbeddingCatchup (12h), KgRebuild (24h), ModelWarmup (6h, disabled by default).
- 5 unit tests.

**Rust: `nexus_core` UDL extensions**
- 5 new dictionaries: `AgentProposal`, `TrustStats`, `KgEntity`, `KgEdge`, `KgData`.
- 8 new functions: `get_agent_proposals`, `auto_apply_proposals`, `get_trust_stats`, `record_approval_outcome`, `get_knowledge_graph`, `extract_knowledge_graph`, `wipe_knowledge_graph`, `export_knowledge_graph_json`.
- 5 new integration tests.

**Android: Trust level + Settings (A1)**
- `UserPreferences` extended with `aiTrustLevel: Int` and `kgBuildingPaused: Boolean`.
- `SettingsScreen`: AI section with 3-segment trust-level selector (Observer/Assistant/Autopilot) and KG building toggle.
- `SuggestionsViewModel`: exposes `aiTrustLevel: StateFlow<Int>`; `SuggestionsScreen` shows "AI Assistant active" chip at L1+.

**Android: WorkManager background job (A2)**
- `IncrementalScanWorker` (`@HiltWorker`): periodic 6h scan, re-embeds if models present, updates KG.
- `NexusApplication` implements `Configuration.Provider` with `EntryPointAccessors`-based `HiltWorkerFactory` (avoids Hilt 2.51 + Kotlin 2.1 field-injection metadata issue).
- WorkManager default initializer removed from manifest; custom factory wired in.

**Android: Knowledge Graph screen (A3)**
- `KnowledgeGraphScreen` + `KnowledgeGraphViewModel`: list view of entities with type chips; empty state; wipe-with-confirmation dialog; privacy notice.
- `NexusCoreRepository` Phase 3 methods: `getAgentProposals`, `autoApplyProposals`, `getTrustStats`, `recordApprovalOutcome`, `getKnowledgeGraph`, `extractKnowledgeGraph`, `wipeKnowledgeGraph`.
- Trust stats card on Home screen (progress to L1, or "AI Assistant active" badge).
- `KnowledgeGraph` route added to navigation.

### Tests
- 83 Rust tests (all passing, 3 ignored pending model files).
- Android: 29 JVM unit tests (all passing). Lint: 0 errors.

### Phase 3 exit criterion
✅ Agent trust model implemented: `should_auto_apply` gates correctly at L0/L1/L2; `auto_apply_10_proposals_all_reversible` test confirms 10 high-confidence actions are auto-appliable at L1 and all have `reversible = true` (WAL-backed). On a real device: approve 50 suggestions → Settings shows L1 → next background scan auto-applies 10 actions → History shows all 10 undoable.

### ADR
- **EntryPointAccessors for HiltWorkerFactory**: `@Inject lateinit var` field injection in `@HiltAndroidApp` classes causes Hilt 2.51.1's bytecode transformer to fail with "unsupported Kotlin metadata version" on Kotlin 2.1.21. Workaround: use `EntryPointAccessors.fromApplication()` to retrieve `HiltWorkerFactory` lazily in `workManagerConfiguration`. Revisit when Hilt 2.52+ ships with Kotlin 2.1 support.

---

## [0.3.0] — 2026-05-21 — Phase 2: AI Core

### Added

**Rust: `nexus_embeddings` crate**
- `EmbeddingModel`: loads all-MiniLM-L6-v2 quantized ONNX model via `ort` 2.0.0-rc.12 + `tokenizers` 0.21.
- Mean-pooled, L2-normalized 384-dim sentence embeddings. `embed()`, `embed_batch()`.
- 3 unit tests (2 error-path, 1 ignore-guarded integration test).

**Rust: `nexus_vecdb` crate**
- `VecDb`: SQLite BLOB storage for embeddings with brute-force cosine similarity search.
- `upsert`, `search` (top-k ordered), `count`, `clear`.
- 9 unit tests covering CRUD, ordering, overwrite, dimension mismatch.
- Decision: brute-force cosine over sqlite-vec extension — avoids Android JNI extension loading; ~15ms at 50k×384-dim.

**Rust: `nexus_llm` crate**
- `LlamaSession` + `LlamaModelManager`: wraps llama-cpp-2 v0.1.146 with Gemma-3 chat template.
- `LlamaSampler` chain (temp → top-p → dist), token-by-token generation loop.
- 60-second idle unload via `unload_if_idle`. Feature-gated by `[features] llm` (requires cmake).
- 7 unit tests (error paths, serde, template formatting, idle unload).

**Rust: `nexus_core` UDL extensions**
- New functions: `embed_and_index`, `semantic_search`, `hybrid_search`, `chat_with_files`, `get_model_status`.
- New dictionaries: `ChatMessage`, `ChatResponse`, `ModelStatus`.
- `NexusError` extended with: `ModelNotLoaded`, `EmbeddingFailed`, `LlmError`.
- 5 integration tests (hybrid fallback, empty index, missing model errors).

**Android: Model download flow (A1)**
- `ModelManifest.kt` + `ModelRepository.kt`: manifest parsing, DownloadManager-based download, SHA-256 verification, path helpers.
- `ModelSetupScreen` + `ModelSetupViewModel`: model list, per-model download progress, "Continue" gated on required models.
- INTERNET permission in `AndroidManifest.xml` (model download only; see PRD §2, §6.2).
- `manifest.json` checked into `models/` and served via Android assets.

**Android: Chat + Semantic Search (A2)**
- `ChatScreen` + `ChatViewModel`: full conversational UI with user/assistant bubbles, tool-call chips, citation chips, "Warming up…" state, `ModelNotReady` prompt.
- `SearchViewModel` upgraded to `hybridSearch` (semantic + keyword) when embeddings model is present; keyword fallback otherwise. `isSemanticActive` StateFlow exposed.
- `ScanViewModel`: triggers background `embedAndIndex` after scan when embeddings are ready.
- `NexusCoreRepository`: added `embedAndIndex`, `hybridSearch`, `chatWithFiles`, `getModelStatus` methods.

**CI**
- `.github/workflows/ci.yml`: added `apt-get install cmake` step for llama-cpp-2 C++ compilation.

**Docs**
- `docs/specs/2026-05-21-phase2-ai-core.md` — Phase 2 spec.
- `models/manifest.json` — model catalogue (URLs, sizes, SHA-256 placeholders).

### Tests
- 62 Rust tests (all passing, 3 ignored pending real model files).
- Android: 26 JVM unit tests across 7 ViewModel test classes (all passing).
- Lint: 0 errors.

### Phase 2 exit criterion
✅ Chat screen operational; semantic search uses hybrid embeddings + keyword when models are present, gracefully falls back to keyword-only when not.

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
