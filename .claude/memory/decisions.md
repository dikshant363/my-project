# Architecture Decisions

Append-only log. Newest at the top. Format:

```
## YYYY-MM-DD — <Short Title>
**Context:** What forced the decision. What were we choosing between.
**Decision:** What we picked.
**Consequences:** What this enables, what it costs, what it locks us out of.
**Revisit when:** Conditions under which this decision should be reopened.
```

---

## 2026-05-31 — Phase E2: `dynamicColor` flag default flipped to `false`
**Context:** Phase E2 (design system) needed a decision on whether the curated Nexus brand palette wins by default, or whether Android 12+ wallpaper-derived dynamic colors override it. Trade-off: dynamic color is delightful for personalization, but for a file organizer the user trusts with destructive moves and an encrypted vault, brand consistency across sessions (and across devices) is the higher-value signal.
**Decision:** `NexusFilesTheme(dynamicColor = false)` is the default. The `dynamicColor` code path stays intact (the parameter is still wired) so a future Settings toggle can opt back in. The `NexusIndigo` (#3D3DDB) seed and the curated `DarkColorScheme` / `LightColorScheme` are now what every user sees out of the box.
**Consequences:** Every install renders the same brand color regardless of wallpaper. Helps with marketing screenshots being consistent. Costs us the small "this app matches my phone" delight on Android 12+. A future polish phase can add a `Settings → Appearance → Use wallpaper colors` toggle that flips the flag back to true; the underlying code already supports it.
**Revisit when:** User feedback shows wallpaper-tinting is a frequently-requested feature, or when we add the Settings toggle in a later UI phase.

---

## 2026-05-31 — Phase E2: Design tokens live under `ui/theme/`, primitives under `ui/common/`
**Context:** Phase E2 introduced 6 new files for design tokens (Color, Type, Shape, Spacing, Motion, Elevation) and 4 new files for reusable composables (NexusCard, SectionHeader, EmptyState, Haptics). They could all live in one place, or be split. The risk of one big bucket: future contributors don't know where to add new tokens vs new primitives.
**Decision:** `ui/theme/` holds *data* — `val`s, `data class`es, `Typography`, `Shapes`, and the `NexusFilesTheme` wrapper that composes them. `ui/common/` holds *composables* — `NexusCard`, `SectionHeader`, `EmptyState`, `Haptics`. The boundary is "does this file return a `@Composable`?" If yes, common. If no, theme.
**Consequences:** Clear mental model for new contributors: tokens go in `theme/`, components go in `common/`. Theme files compile faster (no Compose runtime cost). Tests can import theme tokens without dragging in the Compose UI graph. Costs us nothing because the two directories already existed.
**Revisit when:** The design system grows past ~15 primitives and we want a third bucket (e.g. `ui/feedback/` for snackbars + dialogs, or `ui/forms/` for inputs).

---

## 2026-05-31 — Phase E2: Inter + JetBrains Mono bundled as static font assets, not Google Fonts Downloadable Fonts API
**Context:** Compose can fetch fonts at runtime via Google Fonts Downloadable Fonts (`GoogleFont` provider). That avoids APK growth but requires Play Services on the device and an INTERNET-permission-equivalent capability at first use. PRD §2.1 says LOCAL ONLY, zero network calls after install.
**Decision:** Bundle Inter (4 weights) + JetBrains Mono (2 weights) as static `.ttf` files under `res/font/`. Total: 1.8 MB on APK. Fetched once from Google Fonts (TTF format via legacy User-Agent trick) and committed to the repo.
**Consequences:** APK grows ~1.8 MB. Fonts are guaranteed available offline including on devices without Google Play Services (F-Droid distribution path, per PRD §17 user story 2). No runtime network call required for typography. License is OFL — compatible with our MIT distribution. Trade-off: if we want to add a third or fourth font family later, each adds ~300 KB per weight. Mitigation: keep the font family list short.
**Revisit when:** APK size budget becomes a blocking issue (e.g. moving to Play Console which favors small initial install), or when we want variable-width font support which would let us ship one file per family instead of 4.

---

## 2026-05-30 — Phase E1: Scan-cache persistence uses plain JSON in `filesDir`, not Room
**Context:** Phase E1 needed scan results to survive process death so cold start restores Home's `HasData` state instead of dropping to Idle. Three candidates: (a) plain JSON via `kotlinx.serialization` to a file in `filesDir`; (b) a Room database with a `ClassifiedFileEntity` table; (c) DataStore Proto with a generated schema. The PRD already mandates LOCAL ONLY and the cache has one writer (`ScanResultHolder.set`) and one reader (`ScanResultHolder.init { load }`). It has no query needs — it is always read whole and replaced whole.
**Decision:** Plain JSON in `filesDir/scan_cache.json` via `kotlinx.serialization`. Versioned envelope (`ScanCacheEnvelope { version: Int, savedAtMs: Long, files: List<ClassifiedFileDto> }`). Atomic writes via write-to-tmp + rename. Reads tolerate absent / corrupt / version-mismatched caches by returning null and deleting the offending file.
**Consequences:** ~120 LoC total across `ClassifiedFileDto.kt` + `ScanCacheRepository.kt` (vs ~300 for Room with DAO + entity + database + type converters for the unsigned ULong). No Room dependency or schema migration apparatus. Reads/writes are async via `Dispatchers.IO`. Schema changes are handled by bumping `SCAN_CACHE_SCHEMA_VERSION` and treating mismatch as cold start (re-scan). Trade-off: we lose the ability to query (e.g. "give me only the Documents files") without loading the whole cache — but the access pattern is always whole-list, so this is acceptable. We also tolerate ~1 MB on disk for a 3000-file scan; tested at 1.1 MB.
**Revisit when:** (a) the scan grows past ~10k files and JSON parse latency becomes user-visible on cold start; (b) we need partial-query semantics (e.g. "load only the unapproved suggestions"); or (c) we add a second reader/writer that would benefit from Room's reactive `Flow<Entity>` query API.

---

## 2026-05-30 — Phase E1: Singletons that launch fire-and-forget work get an `@AppScope CoroutineScope`
**Context:** `ScanResultHolder` is a Hilt `@Singleton` that needs to (a) load the persisted cache on construction and (b) save on every `files = ...` set. The constructor cannot do synchronous file I/O without blocking whatever DI graph build triggers it; using `GlobalScope.launch` from a singleton is a Hilt anti-pattern (untestable, no lifecycle, no structured concurrency). ViewModels have `viewModelScope`, but a singleton outlives every ViewModel.
**Decision:** New `@AppScope` Hilt qualifier in `AppModule` provides a `CoroutineScope(SupervisorJob() + Dispatchers.IO)`. Singletons inject `@AppScope private val appScope: CoroutineScope` and launch fire-and-forget work on it. Tests construct holders with an `UnconfinedTestDispatcher`-backed scope via the `fakeScanResultHolder()` helper.
**Consequences:** Singletons can launch I/O without blocking constructors or leaking into other lifecycles. Scope is shared across all singletons that opt into `@AppScope` — a hung job there does not crash sibling work because of `SupervisorJob`. Adds one DI binding to maintain. Tests stay JVM-only (no Robolectric required) because the holder accepts any `CoroutineScope` and the test helper supplies one.
**Revisit when:** We have more than ~5 singletons taking `@AppScope` and start worrying about scope contention, or we want per-singleton cancellation semantics. At that point, switch each singleton to its own `CloseableCoroutineScope` field with `init`/`close` lifecycle.

---

## 2026-05-27 — Phase E0: `apply_suggestion` requires explicit `storage_root` parameter
**Context:** Android classifier outputs relative folder names (e.g., `"Images/Screenshots"`). The original `apply_suggestion` signature had no `storage_root` argument, causing Rust to resolve the destination path against the process cwd (`/`), which is never writable on Android. Every file move silently produced ENOENT.
**Decision:** Add `storage_root: String` as an explicit parameter to both `apply_suggestion` and `auto_apply_proposals` in the UDL and Rust implementation. The Android repository layer always passes `Environment.getExternalStorageDirectory().absolutePath` via `StoragePermissionHelper.storageRoot()`. Rust builds the final destination as `format!("{}/{}/{}", storage_root, suggested_folder, suggested_name)`.
**Consequences:** No accidental relative-path moves possible — the caller must always provide an absolute root. Tests can inject a temp-dir root for isolation. Any future caller (iOS, desktop) must also pass their equivalent of external storage root — this is intentional (callers know their FS topology).
**Revisit when:** Moving to a multi-root or cloud-backed storage model where a single root path is insufficient.

---

## 2026-05-27 — Phase E0: Snackbar vs full-screen error model for Suggestions
**Context:** When a file move fails, there are two user journeys: (a) single suggestion fail → user wants to retry or understand the problem; (b) batch approve-all with partial success → some files moved, some failed. Showing a full-screen error for case (b) destroys the partial-success state.
**Decision:** Single-suggestion failure → `SuggestionsUiState.Error` (full-screen with Retry). Batch partial failure → `_lastError: MutableStateFlow<String?>` surfaced as a Snackbar while the partial-success `HasData` state remains visible. `ErrorMapper.toUserMessage()` always translates the raw `NexusException` to human-readable English before either path — errno codes and Rust module paths never reach the UI.
**Consequences:** Partial batch successes are preserved and visible. Users can act on remaining suggestions after a Snackbar dismisses. `SuggestionsUiState` now has four sealed subclasses (Idle, Loading, HasData, Error). `SuggestionsScreen` must collect two StateFlows (`uiState` + `lastError`).
**Revisit when:** Adding per-item retry within a batch, or adding a persistent "failed items" list.

---

## 2026-05-27 — Phase 4a: Vault envelope encryption + separate visual dedup surface
**Context:** (1) Android Keystore keys are non-exportable, making the original spec's "Rust calls HKDF(Keystore key)" approach unimplementable. (2) Visual dedup requires a `VisionModel` dependency that the existing `find_duplicates()` signature didn't support. (3) `VaultSeal` WAL entries needed prune protection.
**Decision:** (1) Envelope encryption: Kotlin wraps a random DEK via the Keystore for biometric path; Rust uses Argon2id to derive the DEK for passphrase path. Both paths co-exist. (2) `find_duplicates_visual(files, &dyn VisionModel)` is a separate function from `find_duplicates()` — model-free separation for testability. (3) `prune_old()` now skips `VaultSeal` entries to prevent orphaned `.enc` blobs. (4) INTERNET permission removed from release manifest; debug overlay adds it back for dev builds.
**Consequences:** Vault passphrase path fully implemented and tested. Biometric path requires Android Keystore wrap/unwrap flow in Kotlin (not yet wired; VaultViewModel holds passphrase in session memory). Visual dedup is independently testable with a mock VisionModel. WAL integrity maintained across 30-day pruning window.
**Revisit when:** Biometric/Keystore DEK wrap is fully implemented in VaultKeyManager; at that point `sessionPassphrase` can be replaced with a Keystore-backed session key handle.

---

## 2026-05-21 — Android app toolchain requires JDK 17 daemon even on JDK 25 host
**Context:** The host machine has JDK 25. AGP 8.7 + Kotlin 2.1.21's bundled IntelliJ platform cannot parse JDK 25 version strings (`JavaVersion.parse` throws `IllegalArgumentException: 25.0.2`), crashing even during `.kts` build script compilation.
**Decision:** Pin `org.gradle.java.home` in `gradle.properties` to the Homebrew JDK 17 installation. Disable KSP K2 mode (`ksp.useKSP2=false`) to avoid a separate `KSTypeArgument.type should not have been null` bug in KSP 2.x + Hilt on Kotlin 2.1.x.
**Consequences:** Developers need JDK 17 installed alongside the host JDK. CI must also install `openjdk@17` before running `./gradlew`. The `org.gradle.java.home` path is Homebrew-specific; CI should use an absolute path or `JAVA_HOME` override.
**Revisit when:** AGP/Kotlin update ships an IntelliJ platform that handles JDK 25+ version strings. Likely AGP 9.x or Kotlin 2.3+.

## 2026-05-21 — HomeViewModel injects a CoroutineDispatcher for testability
**Context:** `viewModelScope` uses `Dispatchers.Main.immediate` which doesn't integrate cleanly with `StandardTestDispatcher` in unit tests running without Robolectric. `Environment.getExternalStorageDirectory()` also throws `RuntimeException: Stub!` in JVM unit tests.
**Decision:** `HomeViewModel` accepts a `@MainDispatcher CoroutineDispatcher` (defaulting to `Dispatchers.Main`) and a `root: String` parameter on `scan()` (defaulting to `Environment.getExternalStorageDirectory().absolutePath`). Tests inject `StandardTestDispatcher(testScheduler)` and pass a fake root path.
**Consequences:** Slightly more constructor parameters; Hilt requires a `@MainDispatcher` qualifier binding. Tests are deterministic without Robolectric or `Dispatchers.setMain`. Scan always routes I/O through the repository (no direct FS access in the ViewModel).
**Revisit when:** Switching to Robolectric for instrumented unit tests or introducing a test rule that handles `Dispatchers.Main` uniformly.

---

## 2026-05-21 — UniFFI 0.28 is MPL-2.0; treat it as a build tool, not a library dep
**Context:** cargo deny check flagged UniFFI (all sub-crates) as MPL-2.0, which conflicts with the MIT-only dependency policy. The PRD says "MIT licensed, open source from day one."
**Decision:** Allow MPL-2.0 in deny.toml specifically for UniFFI. The MPL-2.0 requires sharing modifications to MPL-2.0 source files themselves; it does not infect nexus_core or any of our crates (file-level copyleft). All Nexus Files Rust source remains MIT.
**Consequences:** Cargo deny passes. Anyone forking the project must be aware that uniffi is MPL-2.0 and any modifications to it must be shared. The nexus_core compiled output (the `.so`/`.dylib`) is MIT-licensed code that happens to be linked with MPL-2.0 tooling — legally equivalent to using clang or GCC.
**Revisit when:** UniFFI relicenses to Apache-2.0/MIT (there is an open discussion), or we switch to proc-macro-only UniFFI which eliminates the build-dep entirely.

## 2026-05-21 — `Guard` enum on `FolderPattern` for category-aware pattern gating
**Context:** Naive pattern application (run all patterns against all files) caused category regression: `.mp4` files in a "vacation" folder were reclassified from Videos → Images; `.xlsx` files named "budget" were reclassified from Spreadsheets → Finance.
**Decision:** Added a `Guard` enum (`Always | OnlyIfCategory([...]) | SkipIfCategory([...])`) to each `FolderPattern`. Extension-matched categories (Images, Videos, Audio, Code, etc.) are protected from name-based document semantic overrides unless explicitly gated. Only document-like categories (Documents, Other, Downloads) are eligible for Finance/Career/Legal semantic upgrades.
**Consequences:** Classification accuracy improves significantly. The extension map has higher authority than name patterns, which matches user expectations. The guard system adds ~30 LoC but makes the classifier's behavior predictable and testable.
**Revisit when:** AI-based classification replaces rule-based, making guards irrelevant.

## 2026-05-21 — UniFFI 0.28 `dictionary` structs must be user-defined, not scaffolding-generated
**Context:** UniFFI 0.28's `include_scaffolding!` macro generates `#[::uniffi::udl_derive(Record)] struct ClassifiedFile { ... }` in the OUT_DIR file. The `udl_derive(Record)` attribute macro CONSUMES the struct definition and emits only FFI impls, leaving the struct undefined.
**Decision:** Define `ClassifiedFile` as a plain Rust struct in `nexus_core/src/lib.rs` before the `include_scaffolding!` call. The scaffolding's struct definition is then consumed by the macro as expected, and our definition is visible everywhere.
**Consequences:** Slight boilerplate duplication (struct defined in both UDL and lib.rs), but this is the correct UniFFI 0.28 pattern. Moving to UniFFI proc-macros (`#[derive(uniffi::Record)]`) in a future task would eliminate the UDL entirely.
**Revisit when:** Migrating to UniFFI 0.29+ proc-macro API.

---

## 2026-05-20 — Use Rust shared core with UniFFI bindings (not Kotlin Multiplatform)
**Context:** Need to share file scanning, classification, AI inference, knowledge graph, and vault logic across Android, iOS, and desktop. Options: Kotlin Multiplatform Mobile (KMM) or Rust + UniFFI.
**Decision:** Rust core + UniFFI bindings.
**Consequences:** Best-in-class access to `llama.cpp`, `onnxruntime`, `sqlite-vec`, `tantivy` — all of which are Rust-native or have first-class Rust crates. Memory safety. Slightly more friction on the Android side (JNI through generated UniFFI bindings) compared to native Kotlin. Worth it for the iOS and desktop story.
**Revisit when:** Rust + UniFFI tooling regresses, or KMM gains first-class llama.cpp + onnxruntime support.

## 2026-05-20 — Drop cross-device sync
**Context:** "LOCAL ONLY" non-negotiable conflicted with the original "cross-device intelligence" feature.
**Decision:** Single-device only. No sync, no P2P, no LAN.
**Consequences:** Simpler threat model, no key exchange UX, no conflict resolution code. Users with multiple devices must re-organize each one independently. Acceptable trade-off given the privacy stance.
**Revisit when:** User research shows multi-device use is the #1 unmet need.

## 2026-05-20 — Gemma 3 1B (Q4_K_M) as default LLM, 4B as opt-in
**Context:** Need an on-device LLM that runs on 4GB-RAM phones and produces usable agent/chat output.
**Decision:** Default to Gemma 3 1B quantized to Q4_K_M (~800MB). Offer Gemma 3 4B Q4_K_M (~2.5GB) as opt-in for 6GB+ devices. Phi-3.5 mini as alternative for users who prefer it.
**Consequences:** Sub-second first-token latency on Pixel 6a class hardware. Bundled model size large (~800MB minimum after download). User must consent to one-time download with INTERNET permission, which is then never used again.
**Revisit when:** A smaller model with comparable quality exists, or hardware baseline shifts.
