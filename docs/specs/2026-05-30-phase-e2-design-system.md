# Phase E2 — Design System Foundation (Layer 1)

**Status:** PROPOSED — awaiting plan sign-off
**Date:** 2026-05-30
**Owner:** main thread (inline implementation)
**Preceded by:** Phase E1 (UX shell, scan persistence, suggestions polish)

---

## Why now

After Phase E1 the app is functionally correct, persistent, and navigable. The user reviewed the result on device and said the design is below where they want it. The reference target is the legacy **Filex AI** app (Expo + NativeWind + Moti + Reanimated), which the PRD §17 already cites as a UX *floor* reference. We do not have screenshots yet — they are being captured.

The right move while waiting for screenshots is to fix the **design system tokens** that make every screen feel premium or generic. Token-level work is screen-independent: once tokens are right, the screen-by-screen overhaul (Layer 2, a future phase) becomes cheap because most changes are "swap colors / shapes / spacing" instead of rewrites.

Current state (audited in `ui/theme/`):
- `Color.kt` defines only 4 colors. Theme falls back to Material 3 *default* surface/background/error palette, which is bland.
- `Theme.kt` opts into `dynamicColor = true` so on Android 12+ devices the curated palette is *replaced* with a wallpaper-derived one. Net result: no consistent brand color across users.
- `Type.kt` uses `FontFamily.Default` for every text role. PRD §6.4 calls for Inter for body and JetBrains Mono for paths — never implemented.
- No `Shape.kt`, no `Spacing.kt`, no `Motion.kt`, no `Elevation.kt`. Every screen makes its own `.dp` calls.
- Cards are a mix of `ElevatedCard`, `Card`, `Surface` with ad-hoc padding — no consistent card design.

---

## What we're building

### Track 1 — Token foundation
Six theme files under `ui/theme/`:

1. **`Color.kt`** — fully expanded palette
   - Dark + light `ColorScheme` with all 24 Material 3 roles named (primary, onPrimary, primaryContainer, onPrimaryContainer, secondary, onSecondary, …, surface, surfaceVariant, surfaceContainerLow, surfaceContainerHigh, error, etc).
   - Seed: deep indigo `#3D3DDB` (PRD default) with electric cyan `#00E5FF` accent for AI actions, neutral surfaces tuned for low-eye-strain dark mode.
   - **Dynamic color flag flipped to `false` by default** so the brand stays consistent. Optional preference to turn dynamic color back on later (UX-controlled, not the default).
   - Named semantic tokens beyond Material 3: `confidenceHigh`, `confidenceMedium`, `confidenceLow`, `categoryImages`, `categoryDocuments`, etc.

2. **`Type.kt`** — Inter + JetBrains Mono
   - `Inter-Regular/Medium/SemiBold/Bold` packaged in `app/src/main/res/font/`.
   - `JetBrainsMono-Regular/Medium` for monospace path text.
   - Updated `Typography` with explicit `FontFamily(Font(R.font.inter_regular), …)` instead of `FontFamily.Default`.
   - 13-role scale unchanged in semantics — just families and weights tuned.

3. **`Shape.kt`** — three-tier corner system
   - `small = 8.dp` (chips, small buttons)
   - `medium = 16.dp` (cards, sheets-default)
   - `large = 28.dp` (hero cards, FAB, modal-bottom-sheets)
   - Wired into `MaterialTheme.shapes`.

4. **`Spacing.kt`** — rhythm tokens
   - `object Spacing { val xs=4.dp, sm=8.dp, md=12.dp, lg=16.dp, xl=24.dp, xxl=32.dp, xxxl=48.dp }`
   - Composition-local: `LocalSpacing` so screens can write `theme.spacing.md` if we want — but most usage just imports `Spacing.lg` directly.

5. **`Motion.kt`** — animation tokens
   - `springStandard = spring(dampingRatio = 0.85, stiffness = 380)` (~300ms)
   - `springEmphasized = spring(dampingRatio = 0.7, stiffness = 200)` (~400ms, bouncier)
   - `springGentle = spring(dampingRatio = 1.0, stiffness = 200)` (no bounce)
   - `easeOutCustom` for non-spring needs
   - All durations respect `LocalAccessibilityManager.isReduceMotion` (collapses to a snap-instant transition).

6. **`Elevation.kt`** — surface-tone scale
   - Material 3 way: 5 levels where elevation = tonal overlay, not shadow.
   - `Elevation { level0 = 0.dp, level1 = 1.dp, level2 = 3.dp, level3 = 6.dp, level4 = 8.dp, level5 = 12.dp }`
   - Cards default to `level2`, sheets `level3`, FAB `level3`, sticky headers `level1`.

### Track 2 — Reusable primitives
Three components under `ui/common/`:

1. **`NexusCard`** — single card composable with tonal variants
   - `tone: CardTone = Default | Hero | Stat | Compact`
   - Default: surface, level2 elevation, 16dp corner, 16dp padding
   - Hero: surfaceContainerHigh, level3 elevation, 28dp corner, 20dp padding, larger min-height
   - Stat: surfaceContainerLow, level1 elevation, 16dp corner, with optional trailing chip slot
   - Compact: no elevation, surfaceVariant, 12dp corner, 12dp padding
   - All variants accept an `onClick: (() -> Unit)?` — clickable variants get a ripple and `min-height = 48.dp` for touch-target compliance.

2. **`SectionHeader`** — every screen's section label, consistent
   - Composable `(title: String, action: (@Composable () -> Unit)?)` — text on the left, optional action chip on the right.
   - Replaces the half-dozen ad-hoc `Text(title="...", style=titleMedium, padding=8.dp)` blocks scattered across screens.

3. **`EmptyState`** — illustrated empty state primitive
   - `(illustration: @Composable () -> Unit, title: String, body: String, action: (@Composable () -> Unit)?)`
   - Vector illustration slot (we ship 4 placeholder vector illustrations in `assets/illustrations/` — fully replaceable per the user's design feedback later).
   - Used by Idle home, Empty suggestions, Empty search, Empty history, Empty trash.

### Track 3 — Haptics + splash choreography (PRD §6.4 obligations)
1. **`Haptics`** utility — `Haptics.confirm()`, `Haptics.warn()`, `Haptics.tick()` mapped to `HapticFeedbackType` constants. Called from every meaningful action (approve, undo, complete, expand, tab-switch).
2. **`SplashScreen`** with `androidx.core:core-splashscreen` — branded 400ms splash → Compose `Crossfade` into first content. Replaces the current `Box + CircularProgressIndicator` blank state in `MainActivity`.

### Out of scope (deferred to Layer 2, a future phase)
- Screen-by-screen pixel-matching against Filex AI screenshots
- New illustrations beyond the 4 placeholders
- Animated icons / Lottie
- Dynamic color preference toggle (the flag flips to off in this phase; toggle UI is a future polish)
- Onboarding redesign

---

## Acceptance criteria

1. **Tokens defined**: `Color.kt`, `Type.kt`, `Shape.kt`, `Spacing.kt`, `Motion.kt`, `Elevation.kt` all exist, exported, and wired into `MaterialTheme` via `Theme.kt`.
2. **Brand consistency**: On Android 12+ device, default theme uses the curated Nexus palette (not the wallpaper-derived one). Build runs with `dynamicColor = false` as default.
3. **Inter is loaded**: At least one text element on Home (e.g., the "3234 files" stat) renders in Inter, not the system default. Verify via screenshot.
4. **`NexusCard` adopted in 3 screens**: HomeScreen, SuggestionsScreen, SettingsScreen — at least one card per screen migrates from `ElevatedCard`/`Card`/`Surface` to `NexusCard` with appropriate `tone`.
5. **Haptic on Approve / Undo**: Approving a single suggestion and tapping "Undo Last Batch" both trigger a confirm/warn haptic. Verified by feel on device.
6. **Splash → home choreography**: First launch shows a 400ms branded splash (Nexus logo + indigo background), then crossfades to the first screen.
7. **No regression**: All E1 acceptance criteria still pass. Quality bar (cargo + gradle) green. Lint warning count does not increase. APK size delta ≤ +1 MB (for Inter font files only).
8. **CHANGELOG `[0.7.0]`** entry.
9. **ADR** in `.claude/memory/decisions.md` for the dynamic-color flip and the design-token directory layout.

---

## Risks

| Risk | Mitigation |
|---|---|
| Flipping `dynamicColor = false` is a visible regression for users who liked their wallpaper-tinted theme | Make it the default but keep the code path intact. A future settings toggle (Layer 2) restores it. ADR documents the rationale. |
| Bundling Inter (4 weights × 2 fonts = 8 files) bloats APK by 800 KB–1 MB | Acceptable per spec acceptance #7. Could later swap to `androidx.compose.ui.text.googlefonts.GoogleFont` (downloadable fonts) but that needs Play Services — checks against PRD §2.1 LOCAL ONLY. So static bundle wins. |
| `NexusCard` migration ripples through many screens | Limit scope to 3 screens this phase. Other screens migrate incrementally as we touch them. |
| Compose Material 3 1.3.1 may not expose `surfaceContainerLow/High` roles in the lightColorScheme builder | Check at the start of T1.1. If missing, fall back to computing via tonal overlay. |
| Haptic API differs across Android versions | Use `androidx.compose.ui.hapticfeedback.HapticFeedback` (built into Compose) — single API. |

---

## Workflow

Per CLAUDE.md §workflow:
1. ✅ Spec (this file)
2. ⏭ Plan (in `.claude/plans/active-plan.md`)
3. ⏭ User review of plan — quick sign-off
4. ⏭ Execution (inline, main thread)
5. ⏭ Device verification screenshot pass
