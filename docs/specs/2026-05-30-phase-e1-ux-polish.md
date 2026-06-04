# Phase E1 — UX Shell, Scan Persistence, Suggestions Polish

**Status:** PROPOSED — awaiting plan approval
**Date:** 2026-05-30
**Owner:** main thread (android-implementer subagent for execution)
**Preceded by:** Phase E0 (functional correctness — file moves work end-to-end)

---

## Why now

Phase E0 closed the critical functional gap: `MANAGE_EXTERNAL_STORAGE` is granted,
file moves succeed, suggestions filter by scope. The user can scan, approve,
undo. **But the moment the process dies, all that state evaporates.**

Three real usability gaps observed on device after E0:

1. **Cold start always drops to Idle home.** `ScanResultHolder` is an in-memory
   `MutableStateFlow` (`android/app/.../data/ScanResultHolder.kt:21`). When
   the OS kills the process, the next launch shows the "Scan My Files" empty
   state — even though the user scanned 5 minutes ago and approved nothing.
   This is the single biggest functional regression in the current build.

2. **14 leaf routes, all reached via Home + back-button only.** The user must
   return to Home to switch between AI Organize, Search, Vault, KG, History,
   Trash, Chat. There is no persistent navigation surface
   (`android/app/.../ui/navigation/NexusNavGraph.kt` — 14 `composable()`
   entries, all popped back to Home). For a product the PRD §6.3 describes
   as "13 screens" this is enterprise-grade friction.

3. **AI Organize list is text-dense and unstructured.** Each suggestion shows
   the full source path and destination path inline. With 11 files we already
   saw walls of text (`/tmp/screen3.png`); at 200 files this is unusable.
   No category grouping, no collapsed/expanded affordance, no visual hierarchy.

Per PRD §3 priority order: organize accuracy (P1) and AI quality (P2) are
solid post-E0; the next ceiling is **UI polish (P3)**, then **reliability (P6)**.
Scan persistence sits on the reliability axis and is the highest-impact change.

---

## What we're building

### Track 1 — Scan persistence (reliability)
- Persist the most recent `List<ClassifiedFile>` so cold start restores
  Home's `HasData` state, including storage stats, trust stats, and the
  suggestions feed.
- Persist a "last scan timestamp" so the Home banner can say "Scanned 4h ago"
  and the user knows whether to refresh.
- Storage: write JSON to an app-private file via `Context.filesDir`
  (`scan_cache.json`). Plain `kotlinx.serialization` — no Room migration
  cost, no DataStore Proto schema. The cache is single-writer
  (`ScanResultHolder.set`) and read-once on app start.
- LOCAL ONLY remains intact — nothing leaves the device.

### Track 2 — Persistent navigation shell
- Adopt **Material 3 `NavigationSuiteScaffold`** as the root composable in
  `MainActivity`, wrapping `NexusNavGraph`. Adaptive: bottom bar on phones,
  rail on landscape tablets (this device runs landscape — the rail variant
  is genuinely useful).
- Primary tabs (4): **Home**, **Organize**, **Search**, **Vault**.
- Secondary screens (Settings, History, KG, Trash, Chat, Duplicates, ModelSetup)
  reached via either:
  - the Settings gear in the TopAppBar (Settings + ModelSetup), OR
  - a "More" entry on Home (KG, History, Trash, Chat, Duplicates).
- `QuickActionsRow` on Home becomes redundant for tabs that move to the bar;
  it stays only for the "More"-bucketed actions.
- Back-button semantics: tap a tab → navigate to its root. Within a tab,
  back walks the tab's own stack.

### Track 3 — Suggestions list polish
- Group suggestions by category (Photos / Videos / Documents / Audio /
  Archives / Downloads / Other) using `stickyHeader { }` in `LazyColumn`.
- Card redesign: each suggestion is a collapsed card showing
  **icon + filename + destination folder + confidence chip**. Tap to expand
  the source path. The full source path is currently dominant; it should be
  secondary detail, not headline content.
- Empty state copy when scope filter eliminates all results:
  "No suggestions in your selected categories — visit Settings → What to
  Organize to broaden scope."

---

## Out of scope (defer to E2+)
- Onboarding redesign (still works, low daily traffic)
- New AI features
- Phase 5 iOS or desktop ports
- Knowledge Graph visualization rework
- Settings restructure beyond the minimal Settings-as-overflow change

---

## Acceptance criteria (verifiable on device)

1. **Persistence**: Force-stop the app (`adb shell am force-stop com.nexusfiles.app`),
   relaunch. The home screen shows `HasData` (storage ring, trust stats,
   category grid) with the file count from the previous scan within 200ms
   of `MainActivity.onCreate`.

2. **Navigation shell**: From any non-modal screen, tapping the Organize
   tab navigates to the Suggestions root without going via Home. Tapping
   the active tab pops the stack inside that tab to root.

3. **Suggestions grouping**: With 11+ suggestions across at least 2
   categories, sticky category headers are visible while scrolling.
   Collapsed cards show ≤ 3 lines each (icon + name, destination,
   confidence). Tap expands to show full source path.

4. **No regression** in E0 invariants: Approve / Undo / scope filter / file
   moves continue to work; no new permission requested; release manifest
   still has no `INTERNET`.

5. **Quality bar (PRD §15)**:
   - `cargo check --workspace` clean
   - `./gradlew :app:lintDebug :app:testDebugUnitTest` clean
   - Android lint warning count does not increase
   - APK size delta ≤ +200 KB

6. **CHANGELOG.md** entry `[0.6.0]` describing the three tracks.

7. **ADR** in `.claude/memory/decisions.md` for the persistence choice
   (file-based JSON vs Room vs DataStore Proto).

---

## Risks

| Risk | Mitigation |
|------|-----------|
| `NavigationSuiteScaffold` requires Compose Material3 ≥ 1.3 — current version may need bump | Check `app/build.gradle.kts` first; if a bump is needed, treat as a separate dep-update task with its own clippy/lint pass |
| Persisted JSON schema drift on app upgrade | Add a `version: Int` field; on mismatch, treat cache as cold and re-scan |
| Settings screen (532 lines) is the only top-bar overflow target — restructure could balloon scope | Hold the line: Settings stays mostly as-is. Only the gear button placement may move. |
| Suggestions screen rework risks breaking the Snackbar / batch-error UX from E0 ADR | Keep the existing `SuggestionsUiState` sealed hierarchy and `lastError` `StateFlow` untouched; only change presentation, not state model |

---

## Workflow

Per CLAUDE.md §workflow:
1. ✅ Spec (this file)
2. ⏭ Plan — ordered task list in `.claude/plans/active-plan.md`
3. ⏭ User review of the plan (mandatory before execution)
4. ⏭ Execution via android-implementer subagent
5. ⏭ qa-engineer subagent runs PRD §15 quality bar
6. ⏭ Device verification of all acceptance criteria
