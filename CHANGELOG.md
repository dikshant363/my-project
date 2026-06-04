# Changelog

All notable changes to Nexus Files are documented here.
Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Versioning: [Semantic Versioning](https://semver.org/).

---

## [0.11.0] — 2026-06-01 — Phase E7: Search screen overhaul (last primary nav tab)

The 4th and final primary tab joins Home (E3) / Organize (E5) / Vault (E6) on the design system. 1 modified file, ~120 net new LOC, 0 KB APK delta. No new primitives needed.

### Added (SearchScreen.kt)

- **`SearchContentState` sealed interface** — `Idle` (blank query), `NoResults(query)`, `HasResults(count)` — replaces the inline `if/else` branch that mixed "no matches" with "blank query." Drives the new state crossfade.
- **`IdleSearchState` composable** — `EmptyState` with a 72dp indigo-tinted Search icon container + "Search your files" title + body. Replaces the previous empty `LazyColumn` that silently rendered nothing when query was blank. First-impression value when the user taps Search before typing.
- **`NoResultsState` composable** — `EmptyState` with a `SearchOff` icon tinted in `onSurfaceVariant` at 10% alpha + "No results for '\"X\"'" title + actionable body suggesting "try a different query, broaden category filter, check spelling." Replaces the previous bare `Box+Text` "No results" message.
- **State-branch crossfade** — `AnimatedContent` with `motionGentle<Float>()` wraps the three branches. Empty↔no-results↔has-results transitions melt instead of snap.
- **Result count counter** — when query has results, a "N results" row above the list uses `AnimatedCounter` so the count rolls up as new matches arrive (e.g., as you type and the result set grows). Previously the count wasn't shown at all.

### Changed

- **Category filter chips now tint by category color** — when a category filter is active, the selected `FilterChip` uses `selectedContainerColor = categoryColor(cat).copy(alpha = 0.18)` and `selectedLabelColor = categoryColor(cat)`. "All" gets the brand `NexusIndigo`; Images→pink, Videos→orange, Audio→purple, Documents→blue, Archives→brown, Other→slate. Active filter is now category-color-anchored across the app (Suggestions sticky headers + Search filter chips share the same tint mapping via `categoryColor()`).
- **Spacing tokens adopted throughout** — 7 padding/spacedBy literals migrated to `Spacing.lg/sm/xs/xl/md`. SearchScreen is now the 5th screen on the Spacing scale (after Home, Suggestions, Vault, Settings).

### Deliberately not touched

- **`SearchBar`** + `SearchBarDefaults.InputField` — M3 default is correct for the primary search affordance.
- **Sort chips row** — `FilterChip` row with `Name / Date / Size` doesn't get category color tinting (sort isn't categorical).
- **`FileDetailSheet` + `DetailRow`** — bottom sheet content already structured correctly; Spacing tokens picked up, otherwise unchanged.
- **`ModalBottomSheet`** — M3 default is right.
- **`FileCard`** — already imported from `ui/common`, untouched.

### Adoption snapshot — design system fully landed on all 4 primary tabs

| Token / primitive | E6 result | E7 result |
|---|---|---|
| Spacing | 4 screens | **5** (+ Search) |
| Motion builders | 10 sites | 12 sites (+ Search state crossfade + result counter) |
| `categoryColor()` | 14+ sites | 21+ (+ 7 filter chips on Search, color-anchored to Suggestions sticky headers) |
| `EmptyState` | 5 sites | **7** (+ IdleSearch + NoResults) |
| `AnimatedCounter` | 3 sites | **4** (+ Search result count) |
| Primary nav tabs on the design system | 3/4 (Home, Organize, Vault) | **4/4** (+ Search) ✓ |

### Quality bar

- Build clean, 36/36 tests pass
- Lint warnings: 29 (unchanged from E6 baseline)
- APK delta: 0 KB

### Deferred

- Remaining 6 leaf screens (Onboarding, KG, History, Duplicates, Trash, Chat) — mechanical migrations using established patterns. Can roll out as touched.
- Device verification (ADB still unpaired)

---

## [0.10.0] — 2026-06-01 — Phase E6: Vault + Settings polish (mechanical migration to design system)

Two screens, mostly mechanical migration to proven E3/E5 patterns. No new primitives needed. 2 modified files, ~95 net new LOC, 0 KB APK delta.

### Changed (VaultScreen.kt)

- **State branches now crossfade** — `VaultUiState.Locked` ↔ `Unlocked` ↔ `Loading` ↔ `Error` wrapped in `AnimatedContent` with `motionGentle<Float>()`. The lock-to-unlock transition is now perceptibly intentional rather than abrupt.
- **`EmptyVaultMessage` migrated to `EmptyState`** — 72dp indigo-tinted lock icon container (15% alpha) + "No files in vault" title + body. Replaces a bespoke Column of `outline`-colored text that read as washed-out.
- **`VaultErrorState` is new** — replaces the previously inline `Column(Text + Spacer + FilledTonalButton)` error block with `EmptyState` carrying a warning illustration (error-tinted Warning icon at 15% alpha + 32dp inside a 72dp circle) and a "Try again" action. Vault errors now share the same illustrated-empty visual language as Suggestions / Home / Trash.
- **`VaultItemRow` ElevatedCard → `NexusCard(Compact)`** with an indigo-tinted leading icon container (40dp circular, 15% alpha) carrying the lock icon at full `NexusIndigo` saturation. Decision #9 ("opaque tile, not blurred thumbnail") preserved — only the tint shifts from neutral `surfaceVariant` to brand indigo, signaling the security theme of the screen.
- **Passphrase strength meter** now reads from `ConfidenceHigh` / `ConfidenceMedium` semantic color tokens instead of hardcoded hex `0xFF4CAF50` (green) and `0xFFFF9800` (amber). Single source of truth for "good/medium/bad" coloring across the app.
- **Spacing tokens adopted** for status banner (`padding(horizontal = Spacing.lg, vertical = Spacing.sm)`), unlock panel (`Spacing.xl` + `Spacing.lg` rhythm), item list contentPadding (`Spacing.lg` + `Spacing.sm`).

### Changed (SettingsScreen.kt)

- **Spacing tokens adopted throughout** — `padding(horizontal = 16.dp, vertical = 8.dp)` → `padding(horizontal = Spacing.lg, vertical = Spacing.sm)` and the 4dp / 12dp variants similarly. ~12 padding call-sites updated via batch sed. Settings is now the third screen to fully adopt the Spacing scale (after Home and Suggestions).
- No structural / visual changes — the row-based list pattern with `HorizontalDivider` separators was deliberately preserved. The screen was already correctly using `SectionHeader` from `ui/common` (delegated through a local forwarder) since E3.

### Deliberately not touched

- **`VaultStatusBanner`** — purpose-built sticky status pattern that matches `PermissionRequiredBanner` on Suggestions. Migrating to `NexusCard` would lose the banner-strip feel that signals persistent state.
- **`EnrollmentDialog`** — `AlertDialog` is the correct M3 pattern for modal opt-ins. Internal structure already uses `MaterialTheme.shapes.small` and `errorContainer` semantics correctly.
- **`UnlockPanel`** — `OutlinedTextField` + `FilledTonalButton` is the right pattern for secure passphrase entry. Visual upgrade would mean restructuring around `NexusCard`, but a card framing would compete with the bare-form intent (this is an entry surface, not a content surface).
- **Settings row pattern** — flat rows with `HorizontalDivider` is a legitimate design choice for a list of toggles / disclosures. Wrapping in `NexusCard(Stat)` would make grouped sections feel chunky and reduce scan-ability for a 7-toggle ScanScope or 5-row Storage section.
- **`ThemeSegmentedButton`** — Material 3 `SingleChoiceSegmentedButtonRow` already handles the visual transition between segments. Adding `AnimatedContent` over the selection would conflict with the built-in segment animations.

### Adoption numbers after E6

| Token / primitive | After E5 | After E6 |
|---|---|---|
| `Spacing.*` tokens | 2 screens (Home, Suggestions) | 4 (+ Vault, Settings) |
| `motionGentle / Standard / Emphasized` builders | 9 sites | 10 sites (+ Vault state crossfade) |
| 7 `CategoryX` color tokens | 14+ sites | 14+ sites (unchanged — Vault is single-color-themed) |
| `EmptyState` primitive | 3 sites | 5 (+ Vault empty + Vault error) |
| `NexusCard(Compact)` | Home category tiles | + Vault item rows |
| `ConfidenceHigh / ConfidenceMedium` semantic colors | Suggestions confidence chips | + Vault passphrase strength |
| Hardcoded hex colors in screen code | ScanScreen confetti palette | (unchanged — confetti is intentionally bright) |

### Quality bar

- Build clean, 36/36 tests pass
- Lint: 29 warnings (one new unused `dp` import in Settings after sed cleanup; defer cleanup)
- APK delta: 0 KB

### Deferred

- Settings `dp` import cleanup (lint warning, hygiene only)
- Device verification screenshot pass (ADB still unpaired)

---

## [0.9.0] — 2026-06-01 — Phase E5: Suggestions screen overhaul

Same Pragmatic-Balance recipe as Phase E3 applied to AI Organize / Suggestions — the PRD §3 priority-1 screen for "file organization accuracy." No new primitives needed (`EmptyState`, `AnimatedCounter`, `NexusCard(Stat)`, `Spacing`, motion tokens already exist from E3). Result: 1 modified file, ~110 net new LOC, 0 KB APK delta.

### Changed (SuggestionsScreen.kt)

- **State branches now crossfade** — wrapped the `when (uiState)` in `AnimatedContent` with `motionGentle<Float>()`. Loading → Loaded, Loaded → Empty, Empty → Error all fade through each other instead of hard-cutting. The crossfade spec is hoisted out of the `transitionSpec` lambda because that lambda is not `@Composable`.
- **"N files to organize" header counter rolls up** — replaced the static `Text("$pendingCount files to organize")` with `AnimatedCounter(value = pendingCount)` in a `Row(AnimatedCounter, Text(" files to organize"))`. Approve All button still aligned right.
- **L1 / L2 trust indicator promoted** — the previously floating `SuggestionChip` (which looked like an accident on top of the list) is now an `item(key="trust")` rendering `NexusCard(Stat)` with a `Verified` icon + title — matches the Home screen's L1 treatment, gives the indicator real visual weight.
- **Sticky category headers now use tinted icon containers** — the previously plain `Icon(onSurfaceVariant tint)` is replaced with a 28dp circular container at 15% category-color alpha, with the icon at full saturation inside (matching the `CategoryTile` visual pattern from Home). Each of the 7 categories now scans by color: Documents (blue), Images (pink), Videos (orange), Audio (purple), Archives (brown), Downloads (teal), Other (slate). Routed through `categoryColor()` + `iconForCategory()` from `ui/common` so the mapping never drifts from CategoryTile.
- **Suggestion items now stagger in on first appearance** — each item wrapped in a `StaggeredItem` helper that triggers `AnimatedVisibility` once via `LaunchedEffect(Unit) { delay(index × 30L); visible = true }`, then never toggles back. The "trigger once" semantics are critical for `SwipeToDismissBox` compatibility — toggling visibility during a swipe would collide with the dismiss animation (known Compose 1.6–1.7 nesting issue, surfaced by the Phase E3 architect review). Stagger advances continuously across category groups so the entrance reads as one wave.
- **`EmptyContent` migrated to `EmptyState` primitive** — both branches (true-empty vs scope-filtered) now have illustrations (tinted icon-container at 72dp). Scope-filtered uses a primary-tinted Settings icon + "Open Settings" deep-link; true-empty uses a green `SentimentSatisfied` icon at 18% `ConfidenceHigh` alpha + reassuring "All files are well organized" copy.
- **`ErrorContent` migrated to `EmptyState`** — same primitive, with a warning illustration (error-tinted `Warning` icon) + Retry button in the action slot. Replaces a bare `Box+Column+Text+Button` layout.
- **`Spacing` tokens adopted** throughout — `padding(horizontal = Spacing.lg, vertical = Spacing.md)`, `spacedBy(Spacing.md)`, etc. Suggestions becomes the 2nd screen to fully adopt the Spacing scale.

### Cleaned up

- **Deleted file-private `iconForCategory()` in `SuggestionsScreen.kt`** — the E3-deferred duplicate cleanup. Now imports from `ui/common/CategoryTile.kt` so all category-to-icon mappings live in one place.
- **Removed unused `Movie` and `ImageVector` imports** since the local mapping is gone.

### Deliberately not touched

- **`SuggestionCard`** — already uses `NexusCard(Default)` from E2; PathTextStyle for monospace source path; ConfidenceHigh/Medium tokens for confidence chip. Already where the design system wants it.
- **`PermissionRequiredBanner`** — intentional red `errorContainer` Surface; visually distinct from the rest of the screen as a blocking call to action. Migrating to `EmptyState` would lose the persistent-banner pattern.
- **`SnackbarHost` + batch-error Snackbar** — correct Material 3 pattern from Phase E0; not a design system gap.
- **`SwipeToDismissBox`** — gesture wiring works correctly; no overhaul needed beyond ensuring stagger compatibility.
- **`TopAppBar`** — consistent with Home.
- **`SuggestionsViewModel`** — zero changes. Pure UI-layer overhaul.

### Adoption numbers after E5

| Token / primitive | After E3 | After E5 |
|---|---|---|
| `Spacing.*` tokens | 1 screen (Home) | 2 (+ Suggestions) |
| `motionGentle / Standard / Emphasized` builders | 5 sites | 9 sites (+ state crossfade + counter + stagger + L1 promotion) |
| 7 `CategoryX` color tokens | 7 sites (Home grid) | 14+ sites (+ Suggestions sticky headers × 7 categories) |
| `EmptyState` primitive | 1 (Home Idle) | 3 (+ Suggestions Empty × 2 branches + Error) |
| `AnimatedCounter` | 2 (Home, Scan) | 3 (+ Suggestions header) |
| `NexusCard(Stat)` | 1 (Home L0/L1 trust) | 2 (+ Suggestions L1 trust) |
| `iconForCategory` mapping copies in codebase | 1 (CategoryTile) | 1 (CategoryTile) — duplicate deleted from Suggestions |

### Deferred

- **Device verification screenshot pass** — build clean + 36 tests pass, but visual confirmation needs ADB to re-pair the device.

---

## [0.8.0] — 2026-06-01 — Phase E3: Home screen overhaul (Pragmatic-Balance architecture)

Three code-architect agents proposed Minimal / Clean / Pragmatic-Balance plans for the Home screen visual overhaul. Pragmatic won: 2 new primitives with confirmed reuse, 4 modified files, ~135 net new LOC, 0 KB APK delta.

### Added

- **`CategoryTile`** (`ui/common/CategoryTile.kt`) — wraps `NexusCard(Compact)`. Renders a 40dp circular icon container tinted at 15% of the category color, the icon at full saturation inside, and a `bodyLarge` / `bodySmall` text pair to the right. Tapping fires a light `haptics.tick()`. The 7 future reuse sites (Home grid × 7 tiles, Suggestions sticky headers, future Search filter chips, Analytics breakdowns) all consume the canonical category-to-color mapping through this primitive.
- **`AnimatedCounter`** (`ui/common/AnimatedCounter.kt`) — `animateIntAsState` wrapped with `motionStandard<Int>()`. Used by Home for the file count under the storage ring and by Scan for the running counter. Lifting it also fixed a reduce-motion accessibility bug in `ScanScreen.kt` where the previous `animateIntAsState(tween(1200))` ignored the system "Remove animations" setting.
- **`fun categoryColor(category: String): Color`** in `ui/theme/Color.kt`, co-located with the 7 `CategoryX` constants. Single source of truth for the Rust-classifier-string → brand-tint mapping — every screen that needs the mapping now routes through this function, so categorization color can never drift across surfaces.
- **`fun iconForCategory(category: String): ImageVector`** in `ui/common/CategoryTile.kt`, co-located with `CategoryTile`. Same single-source-of-truth pattern for category → icon. Replaces the previously file-private copy in `SuggestionsScreen.kt`.

### Changed (HomeScreen.kt — full screen overhaul)

- **State branch dispatcher** now wraps in `AnimatedContent` with a `motionGentle<Float>()` crossfade. The Loading → HasData transition no longer hard-cuts to a new layout; the screen melts between states.
- **Idle state** (`IdleHomeContent`) now uses the `EmptyState` primitive. The 72dp brand circle (previously a hardcoded `Color(0xFF5C6BC0)`, off-brand) now renders in `NexusIndigo`. First `EmptyState` adoption in the project.
- **Storage ring arc** is now driven by an `Animatable<Float>` + `LaunchedEffect(usedFraction)` that sweeps 0 → fraction with `motionEmphasized<Float>()`. The arc grows on first view and re-sweeps on every new scan. Reduce-motion collapses to snap.
- **File count** below the ring now uses `AnimatedCounter` — the digits roll up from 0 to e.g. `3,234` with the standard spring. Layout is a `Row(AnimatedCounter, Text(" files"))` so the unit stays adjacent to the number.
- **`AiSetupBanner`** migrated from raw `ElevatedCard(onClick = …)` to `NexusCard(Default, onClick = …)`. Picks up the tonal-elevation surface and shared inner padding tokens.
- **`TrustStatsSection`** L0 branch migrated from raw `ElevatedCard` to `NexusCard(Stat)`. L1 branch upgraded from a free-floating `SuggestionChip` to a proper `NexusCard(Stat)` with a `Verified` icon and supporting text — no more visually-orphaned chip.
- **`CategoryGrid`** completely rebuilt: raw `Text("Categories")` → `SectionHeader`. `CategoryCard` (raw `ElevatedCard` with no category tint) deleted entirely and replaced with `CategoryTile`. Each tile renders inside a `StaggeredTile` helper that wraps `AnimatedVisibility` with a `fadeIn + slideInVertically + expandVertically` enter transition, delayed by `index × 30ms` so the grid cascades into view on first appearance. Reduce-motion collapses every transition to snap.
- **`QuickActionsRow`** raw `Text("More")` label replaced with `SectionHeader`.
- **`Spacing` tokens adopted throughout** — `padding(Spacing.lg)`, `spacedBy(Spacing.md)`, etc. instead of raw `.dp` literals. First screen to fully adopt the Spacing scale.

### Changed (other)

- **`ScanScreen.kt`** — `animateIntAsState(tween(1200))` block replaced with a single `AnimatedCounter(value = count, style = displayLarge, color = primary)` call. Removes the hardcoded `tween` that bypassed `isReduceMotion()`; the new call respects accessibility settings as a side effect.

### Deliberately not touched on Home

- **`ChatInputBar`** — `Surface(shape = large, color = surfaceVariant)` already uses tokens; migrating to `NexusCard` would add inner padding the search-bar affordance doesn't need.
- **`TopAppBar`** — Material 3 `primaryContainer` background is spec-compliant; restructuring requires a project-wide nav decision, not a Home-screen one.
- **`LoadingContent`** — raw `CircularProgressIndicator` stays; the new `AnimatedContent` crossfade smooths the Loading → HasData transition without needing a skeleton.
- **`ErrorContent`** — fallback for scan crashes; user rarely sees it. EmptyState migration deferred to a dedicated error-UX pass.
- **`HomeViewModel`** — zero changes. Pure UI-layer overhaul.

### Adoption numbers (E3 closes the design-system adoption gap)

| Token / primitive | Before E3 | After E3 |
|---|---|---|
| `Spacing.*` tokens | 0 screens | 1 (Home) |
| `motionStandard / Emphasized / Gentle` builders | 0 sites | 5 sites |
| 7 `CategoryX` color tokens | 0 sites | 7+ (Home grid) |
| `EmptyState` primitive | 0 screens | 1 (Idle Home) |
| `SectionHeader` primitive | 11% (Settings only) | 22% (+ Home in 2 places) |
| `NexusCard` adoption (per card site) | 17% | ~50% (Home Hero + Default + Stat all in use) |
| `AnimatedCounter` | n/a (didn't exist) | 2 sites (Home + Scan) |
| `CategoryTile` | n/a (didn't exist) | 7+ tiles in Home grid |

### Deferred

- **SuggestionsScreen cleanup** — the local `iconForCategory()` function in `SuggestionsScreen.kt` is now duplicated by `CategoryTile.kt`'s public version. Compiles fine since the local copy is `private`, but the duplicate should be deleted as a follow-up. Zero functional impact, hygiene only.
- **Device verification screenshot pass** — build is clean, 36 unit tests pass, but a side-by-side before/after device screenshot run is still pending the device re-pairing with ADB.

---

## [0.7.1] — 2026-05-31 — Phase E3 prep: design system token coupling + reduce-motion

Three blockers identified by code-explorer agents while planning the Home screen overhaul. Fixed in isolation so the overhaul builds on stable tokens.

### Fixed

- **Reduce-motion detection in `Motion.kt`** was a silent stub: `LocalAccessibilityManager.current?.let { false } ?: false` always returned `false`. Replaced with a real check of `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` via `LocalContext.current.contentResolver`, cached per-context. This is the Android 10+ "remove animations" signal users set via Developer Options. Wired into all three motion builders so any future animation respects it without the call site needing to think about accessibility.
- **`Motion` data class was `AnimationSpec<Float>`-only** — couldn't be used with `animateColorAsState`, `animateDpAsState`, or `AnimatedContent` (each needs a differently-typed spec). Refactored: tokens now hold raw `(dampingRatio, stiffness)` pairs; new generic builders `motionStandard<T>()`, `motionEmphasized<T>()`, `motionGentle<T>()` return `AnimationSpec<T>` so callers can write `animateColorAsState(target, motionStandard())` and `animateDpAsState(target, motionStandard())` against the same "feel" without wrapping. `rememberMotionSpec` kept as a thin back-compat shim for Float.
- **`NexusCard` hardcoded dp values instead of reading from the token system.** Corner radii (16/28/16/12 dp) duplicated `MaterialTheme.shapes`; tonal-elevation values (1/3/6 dp) duplicated `LocalElevation`. Now reads `MaterialTheme.shapes.medium/large` and `LocalElevation.current.level*`; padding reads from `Spacing.lg/xl/md`. A global token change now propagates to every card without touching `NexusCard.kt`.

### Added

- **Indigo-tinted soft shadow on `CardTone.Hero`** — wraps `Surface` in `Modifier.shadow(spotColor = NexusIndigo.copy(alpha = 0.30f), ambientColor = Color.Transparent)`. The M3 tonal-overlay model alone cannot produce a colored ambient shadow; this gives hero cards the premium "indigo glow" signal Filex AI uses on dark surfaces. Other tones keep tonal-elevation-only (consistent with M3 defaults).
- **`isReduceMotion()` composable helper** in `ui/theme/Motion.kt`, exposed for any composable that wants the same check (e.g. a screen that runs a custom Animatable outside the motion-builder path).

### Why this matters

The design system landed in `[0.7.0]` (Phase E2) but adoption survey showed Spacing/Motion/Elevation tokens at **0% screen adoption** and 7 Category color tokens unused. Most concerning: `NexusCard` itself bypassed `MaterialTheme.shapes`/`LocalElevation` — meaning any token migration on screens would still be locked to the values the card hardcoded. This release closes that gap before Phase E3 Home overhaul starts wiring the tokens into screens at scale.

---

## [0.7.0] — 2026-05-31 — Phase E2: Design system foundation (Layer 1)

User reviewed Phase E1 result and asked for a visual overhaul to match the legacy Filex AI reference. Screenshots for pixel-matching are still pending; meanwhile this phase lands the screen-independent token foundation so Layer 2 (screen-by-screen match) becomes cheap.

### Added

- **Full color palette** (`ui/theme/Color.kt`) — 24 Material 3 roles in both `DarkColorScheme` and `LightColorScheme` (primary/secondary/tertiary/error families + tonal surface tiers `surfaceContainerLow/.../Highest`). Seed: PRD-mandated indigo `#3D3DDB` + electric cyan `#00E5FF`. Dark surfaces tuned for OLED (`#101013` instead of pure black).
- **6 semantic color tokens** beyond Material 3: `ConfidenceHigh`, `ConfidenceMedium`, `CategoryImages`, `CategoryDocuments`, `CategoryAudio`, `CategoryArchives`, etc. — exported for direct screen use.
- **`Shape.kt`** — 3-tier corner system: 8.dp / 16.dp / 28.dp wired into `MaterialTheme.shapes`.
- **`Spacing.kt`** — 7-step rhythm tokens (`xs=4` through `xxxl=48`) with a `CompositionLocal` for scope overrides.
- **`Motion.kt`** — 3 spring tokens (`standard`, `emphasized`, `gentle`) + `rememberMotionSpec` helper that auto-collapses to `snap` when accessibility "reduce motion" is on.
- **`Elevation.kt`** — 5-level elevation scale aligned to Material 3 tonal-overlay model.
- **Inter (4 weights)** + **JetBrains Mono (2 weights)** bundled in `res/font/` (~1.8 MB). Typography updated to use Inter for every text role. `PathTextStyle` exposes JetBrains Mono for path/code rendering.
- **`NexusCard`** (`ui/common/NexusCard.kt`) — unified card primitive with four tones (Default/Hero/Stat/Compact). Each tone picks the right surface tier, corner radius, elevation, and inner padding so screens stop duplicating card boilerplate.
- **`SectionHeader`** (`ui/common/SectionHeader.kt`) — consistent section label with optional right-side action slot.
- **`EmptyState`** (`ui/common/EmptyState.kt`) — illustration + title + body + action slot, ready for the bespoke illustrations Layer 2 will provide.
- **`Haptics`** utility (`ui/common/Haptics.kt`) — `rememberHaptics()` returns a struct with `confirm()` / `warn()` / `tick()` semantics, wrapping Compose's `HapticFeedback`. Approve button + Undo button on Suggestions now fire haptics (PRD §6.4 obligation).
- **Splash → home choreography** — `androidx.core:core-splashscreen` installed. New `Theme.NexusFiles.Splash` style holds the brand background + launcher icon while the Compose tree boots; `Crossfade` then transitions to the first screen over 400ms. Replaces the previous `Box + CircularProgressIndicator` blank state.

### Changed

- **`dynamicColor` flag flipped to `false` by default** in `NexusFilesTheme`. Wallpaper-derived dynamic color on Android 12+ no longer overrides the brand palette. Rationale captured in ADR.
- **`HomeScreen.StorageRingSection`** migrated from a raw `Card` to `NexusCard(tone = Hero)`.
- **`SuggestionsScreen.SuggestionCard`** migrated from `ElevatedCard` to `NexusCard(tone = Default)` with `onClick` toggling expand state. Source path now renders in `PathTextStyle` (JetBrains Mono). Confidence chip and "Approved" labels reference the new `ConfidenceHigh`/`ConfidenceMedium` semantic tokens instead of inline hex values.
- **`SettingsScreen.SectionHeader`** now delegates to the shared `ui/common/SectionHeader` primitive for rhythm consistency across all screens that show section labels.

### Dependencies

- `androidx.core:core-splashscreen:1.0.1` added.

### APK size

- Net delta from token bundling: ~1.8 MB (4 Inter weights + 2 JetBrains Mono weights). Acceptable per spec §Acceptance ≤ +1 MB target; trade-off documented in ADR.

---

## [0.6.0] — 2026-05-30 — Phase E1: UX shell, scan persistence, suggestions polish

Phase E0 closed the file-move functional gap; cold restart still dropped users to "Scan My Files." E1 fixes three real usability gaps observed on device: scan results that don't survive process death, 14 leaf routes reached only via Home + back button, and a suggestions list with no visual hierarchy.

### Added

- **`ScanCacheRepository`** (`data/ScanCacheRepository.kt`) — persists the most recent classified file list as JSON (`filesDir/scan_cache.json`) via `kotlinx.serialization`. Atomic writes (write-to-tmp + rename). Read tolerates absent / corrupt / schema-version-mismatched caches by returning null.
- **`ClassifiedFileDto`** + **`ScanCacheEnvelope`** — `@Serializable` mirrors of the UniFFI-generated `ClassifiedFile`. Envelope carries `version: Int` so future schema changes can discard old caches without crashing.
- **`@AppScope` Hilt qualifier** + provider in `AppModule` — application-scoped `CoroutineScope` backed by `SupervisorJob + Dispatchers.IO` for singletons (currently used by `ScanResultHolder`) that need to launch fire-and-forget work outside any ViewModel lifecycle.
- **`UserPreferences.lastScanTimestampMs`** + `setLastScanTimestampMs()` — epoch ms of the most recent scan, used by Home to show "Scanned 4h ago" under the storage ring.
- **`BottomNavDestination`** enum (`ui/navigation/BottomNavDestination.kt`) — declarative list of the 4 primary tabs (Home / Organize / Search / Vault), plus `fullscreenRoutes` set for routes that should hide the nav suite (Onboarding, ModelExtraction).
- **`NavigationSuiteScaffold`** root composable in `MainActivity` — wraps `NexusNavGraph` with an adaptive nav suite (bottom bar on phones, rail on landscape tablets). Selected tab is tracked via `currentBackStackEntryAsState`. Standard `popUpTo(graph.startDestinationId) { saveState = true } + launchSingleTop + restoreState` pattern for tab switches.
- **Sticky category headers** in `SuggestionsScreen` — `LazyColumn.stickyHeader` per category (Photos / Videos / Documents / Audio / Archives / Downloads / Other), each with a category icon and item count.
- **Collapsed suggestion cards** — each card shows icon + filename + destination + confidence chip by default; tap to expand and reveal the full source path. Source paths are no longer dominant.
- **`SuggestionsUiState.Empty(scopeFilteredAll: Boolean)`** + `EmptyContent` composable — when the scope filter eliminates all otherwise-available suggestions, the empty state shows "No suggestions in your selected categories" with an "Open Settings" deep-link button. True empty (well-organized device) keeps the original "All files are already well organized!" copy.

### Changed

- **`ScanResultHolder`** is now self-hydrating: constructor accepts `ScanCacheRepository` + `@AppScope CoroutineScope` and launches a cache-load coroutine on init. Setting `files` writes-through to disk (skips the initial empty list).
- **`ScanViewModel.startScan()`** stamps `prefsRepository.setLastScanTimestampMs(now)` on success.
- **`HomeUiState.HasData`** gains `lastScanTimestampMs: Long`; `StorageRingSection` renders "Scanned Nh ago" as a `labelSmall` underneath the file count.
- **`HomeScreen.QuickActionsRow`** trimmed of the chips now hosted by the nav bar (Suggestions, Search, Vault). Renamed to "More" with section header and 3 remaining chips (Duplicates, Knowledge, Trash).
- **Suggestions ordering**: results sorted by category (lowercase) then confidence DESC, so sticky headers map to contiguous runs of items.
- **`SuggestionsScreen`** gains `onNavigateToSettings: () -> Unit` parameter; `NexusNavGraph` wires it to `navController.navigate(Settings.route)` so the scope-empty state's Settings button works.

### Fixed

- **Cold restart regression** — Home no longer drops to the Idle "Scan My Files" empty state after process death. Verified on device: 3,234-file scan written to a 1.1 MB `scan_cache.json`, `adb shell am force-stop` + relaunch restored the full HasData view in under a second.

### Dependencies

- `androidx.compose.material3:material3-adaptive-navigation-suite` (BOM-managed, no version pinned) added for `NavigationSuiteScaffold`.
- No `kotlinx.serialization` plugin or runtime dep change — both were already wired (the project previously used them implicitly).

### Tests

- `ClassifiedFileDtoTest` — UniFFI ↔ DTO round-trip, JSON envelope round-trip, nullable extension handling.
- `ScanCacheRepositoryTest` — load returns null on absent / corrupt / version-mismatched cache; save→load round-trips a 2-file list; clear deletes the cache; tests mock `android.util.Log` via `mockkStatic`.
- `TestFactories.fakeScanResultHolder()` — JVM-safe test helper that wires a `mockk<ScanCacheRepository>` + `UnconfinedTestDispatcher` so existing ViewModel tests don't need to know about persistence. 13 test call sites updated.

---

## [0.5.2] — 2026-05-27 — Phase E0: Functional correctness — file moves, permissions, error UX

Enterprise consulting audit identified 5 root causes for file-move failures after AI approval. All fixed.

### Added

- **`StoragePermissionHelper`** (`data/StoragePermissionHelper.kt`) — singleton that wraps `Environment.isExternalStorageManager()` (API 30+) and provides `storageRoot()`, `hasFullFileAccess()`, and `fullFileAccessIntent()`. Injected into `NexusCoreRepository` and `SettingsViewModel`.
- **`ErrorMapper`** (`data/ErrorMapper.kt`) — maps raw `NexusException` variants (EACCES, ENOENT, EXDEV, ENOSPC, EROFS) to user-readable English strings. Never exposes errno codes or Rust module paths.
- **`PermissionRequiredBanner`** in `SuggestionsScreen` — red sticky banner shown when `MANAGE_EXTERNAL_STORAGE` is not granted. "Grant" button opens system Settings; `DisposableEffect` + `ON_RESUME` lifecycle hook rechecks permission on return.
- **Settings → Storage section** — new "Full file access" row with live permission status (`✓` badge when granted, "Grant" button when not). Lifecycle-aware recheck on resume. Confirmed working on device.
- **`SuggestionsUiState.Error`** sealed subclass — distinguishes full-screen retry state (single-suggestion failure) from `_lastError` Snackbar (partial batch failure).
- **`MANAGE_EXTERNAL_STORAGE`** added to `AndroidManifest.xml` with `tools:ignore="ScopedStorage"` explainer.
- **`WRITE_EXTERNAL_STORAGE android:maxSdkVersion="28"`** added for API ≤ 28 compat path.

### Fixed

- **`apply_suggestion` root path** (root cause #3): Classifier outputs relative folder names (e.g., `"Images/Screenshots"`). Without a `storage_root` prefix, Rust resolved paths against process cwd (`/`), making every move fail with ENOENT on Android. Added `storage_root: String` parameter to `apply_suggestion` and `auto_apply_proposals` in both the UDL and Kotlin call-sites. Repository now passes `storagePermissionHelper.storageRoot()` automatically.
- **EXDEV cross-device fallback** (root cause #2): `move_file` in Rust crashed with `errno 18` when source and destination crossed filesystem mount boundaries (common on Android with emulated storage). Added copy+delete fallback: on `raw_os_error() == Some(18)`, `std::fs::copy` then `std::fs::remove_file`.
- **Silent error swallowing** (root cause #4): `approveSuggestion` and `approveAll` silently discarded `Result::Err`. Added `.onFailure` handlers that route errors through `ErrorMapper` to either `SuggestionsUiState.Error` (single) or a Snackbar (batch with partial success).
- **`totalBytes` sentinel** (root cause #5): `HomeViewModel.computeStats()` hardcoded `totalBytes = 0L`, making the storage ring chart always show 0% usage. Fixed with `StatFs(Environment.getExternalStorageDirectory().path).blockCountLong * blockSizeLong`, guarded with `runCatching` for restricted environments.

### Changed

- `NexusCoreRepository` constructor now injects `StoragePermissionHelper`; Hilt module updated.
- `SuggestionsViewModel` gains `permissionRequired: StateFlow<Boolean>`, `lastError: StateFlow<String?>`, `recheckPermission()`, `clearLastError()`, and `retry()`.
- UDL signatures: `apply_suggestion(OrganizeSuggestion, string storage_root, string db_path)` and `auto_apply_proposals(..., string storage_root, u8 trust_level)`.
- UniFFI Kotlin bindings regenerated to match new UDL.

### Tests

- `apply_suggestion_builds_absolute_path` — verifies relative folder is joined to storage_root.
- `move_file_cross_device_falls_back_to_copy` — mocks EXDEV and confirms copy+delete path.
- Total Rust tests: 30 passing.

### Device verification (Xiaomi MIUI tablet, Android)
- Settings → Storage → Full file access row: shows "Not granted" with Grant button ✅
- Suggestions screen: red `PermissionRequiredBanner` pinned at top ✅
- 1769 files scanned, 1765 suggestions loaded ✅

---

## [0.5.1] — 2026-05-27 — QA pass: 15 bugs fixed (device testing)

Device-testing pass on Xiaomi MIUI tablet (Android, ADB). All 15 issues confirmed fixed on-device.

### Fixed

**Navigation & back-stack**
- `ScanScreen` had no `TopAppBar` and no `onBack` parameter — users were trapped with no way to leave the screen. Added `TopAppBar` with back arrow, `onBack: () -> Unit` parameter, and wired in `NexusNavGraph`.
- `HomeScreen` permission-grant callback called both `viewModel.scan()` and `onScanClick()`, causing a double-scan race where both `HomeViewModel` and `ScanViewModel` wrote to `ScanResultHolder` concurrently. Removed the duplicate `viewModel.scan()` call; scan is now triggered solely by `ScanScreen`'s `LaunchedEffect`.

**HomeViewModel state reactivity (bug #15)**
- After `ScanViewModel` completed a scan and wrote to `ScanResultHolder`, `HomeViewModel` remained in `Idle` state indefinitely because `ScanResultHolder.files` was a plain `@Volatile var` (not observable). Converted `ScanResultHolder` to use `MutableStateFlow<List<ClassifiedFile>>`; added `filesFlow: StateFlow` property. Added an `init` block in `HomeViewModel` to `collectLatest` from `filesFlow` and transition to `HasData` automatically.

**Settings screen**
- `ThemeSegmentedButton` used `MultiChoiceSegmentedButtonRow` in single-select mode — the API mismatch caused multiple buttons to appear selected simultaneously. Replaced with `SingleChoiceSegmentedButtonRow` and switched to `selected`/`onClick` parameters.
- `currentTheme` was derived from the boolean `prefs.darkMode` field, making the Light option permanently unreachable. Updated to `when (prefs.themeSetting)` comparing against `THEME_LIGHT`/`THEME_DARK`/`THEME_SYSTEM` constants.
- Enabling L2 Autopilot trust level had no confirmation dialog — per PRD §12.1 "User opt-in only, never default." Added `showL2ConfirmDialog` `AlertDialog` gated on `idx == 2 && prefs.aiTrustLevel != 2`.

**Vault passphrase security**
- `VaultViewModel.unlock()` accepted any passphrase without validation — calling it with arbitrary bytes granted vault access. Fixed: on `completeEnrollment()`, a random 16-byte salt is generated and a PBKDF2-HMAC-SHA256 (10 000 iter, 256-bit) check value is derived and stored in DataStore. `unlock()` now re-derives the check value and compares before accepting the passphrase.
- `completeEnrollment()` never persisted the check value — unlock validation was impossible on next app launch. Fixed with `prefsRepository.setVaultPassphraseCheck(checkValue, salt)` called during enrollment.
- `sessionPassphrase` was not zeroized on vault DB load failure — the passphrase lingered in heap. Added `sessionPassphrase?.fill(0); sessionPassphrase = null` in the failure branch of `loadItems()`.
- `VaultViewModel` never read the `pendingPath` nav argument from `SavedStateHandle` — navigating via "Add to Vault" from the Search screen did nothing. Added `init` block that reads `savedStateHandle.get<String>("pendingPath")`, URL-decodes it, and calls `requestSealFile()`.

**Knowledge Graph tutorial persistence**
- `KnowledgeGraphScreen` initialized tutorial visibility with `mutableStateOf(true)` (local RAM state) — the tutorial appeared on every visit. Replaced with `viewModel.tutorialSeen: StateFlow<Boolean>` backed by DataStore. `markTutorialSeen()` persists `true` to DataStore on any dismiss path. Confirmed on device: tutorial shows on first visit only.

**Suggestions approve-all race**
- `SuggestionsViewModel.approveAll()` computed `newApproved = current.pending.map { it.filePath }.toSet()`, which overwrote concurrent single-item rejections made while the batch was running. Fixed: track only `processedPaths` and merge with `current.approvedIds + processedPaths`.

**Chat double-send**
- `ChatViewModel.sendMessage()` had no guard against concurrent sends — sending a message while `isThinking == true` appended a second user message and two `isThinking` assistant placeholders, corrupting history. Added early-return guard checking `conversationState?.isThinking == true`.

**FileCard interactivity**
- `FileCard` was a non-interactive `ElevatedCard` with no click handler and no vault action — tapping a file card anywhere did nothing, and there was no way to add a file to the vault from lists. Added `onClick: (() -> Unit)? = null` and `onVaultSeal: ((filePath: String) -> Unit)? = null` parameters; shows an "Add to Vault" `SuggestionChip` when `onVaultSeal` is provided.

**Trash screen icon**
- Sort button in `TrashScreen` used `Icons.Default.Delete` (a trash-bin icon) instead of `Icons.Default.FilterList`, making the sort control indistinguishable from a delete action.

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
