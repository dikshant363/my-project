# Active Plan

> Phase E2 — Design System Foundation (Layer 1 of Visual Overhaul)
> Spec: `docs/specs/2026-05-30-phase-e2-design-system.md`
> Status: **AWAITING SIGN-OFF** — quick review of the plan, then execute inline

## Status
**Phase E2 — Design system tokens + reusable primitives + haptics + splash** — PLANNED (2026-05-30)

Context: user reviewed Phase E1 result on device and asked for a visual overhaul to match the legacy Filex AI reference. They are sending screenshots; meanwhile Layer 1 (token foundation, screen-independent) starts now. Layer 2 (screen-by-screen pixel-match) is a future phase that depends on the screenshots.

User-confirmed constraints:
- LOCAL ONLY stays — no INTERNET, no Firebase, no Expo Updates
- No accounts — no Google / Apple Sign-In
- No monetization — no BILLING permission
- Visual overhaul first (palette, type, cards, motion)
- I am authorized to suggest additional polish that fits the "perfect app" goal within those limits

## Track plan

### Track 1 — Design tokens (foundational, no UI change visible yet)
| # | Task | Files (new) | Files (modified) |
|---|------|-------------|------------------|
| T1 | Color.kt full palette + dynamicColor flip | — | `ui/theme/Color.kt`, `ui/theme/Theme.kt` |
| T2 | Type.kt with Inter + JetBrains Mono | `res/font/inter_*.ttf` (4), `res/font/jetbrainsmono_*.ttf` (2) | `ui/theme/Type.kt` |
| T3 | Shape.kt + Spacing.kt + Motion.kt + Elevation.kt | `ui/theme/Shape.kt`, `ui/theme/Spacing.kt`, `ui/theme/Motion.kt`, `ui/theme/Elevation.kt` | `ui/theme/Theme.kt` |

### Track 2 — Reusable primitives
| # | Task | Files (new) | Files (modified) |
|---|------|-------------|------------------|
| T4 | NexusCard + SectionHeader + EmptyState | `ui/common/NexusCard.kt`, `ui/common/SectionHeader.kt`, `ui/common/EmptyState.kt`, `res/drawable/illustration_*.xml` (4) | — |

### Track 3 — Haptics + splash (PRD §6.4 obligations)
| # | Task | Files (new) | Files (modified) |
|---|------|-------------|------------------|
| T5 | Haptics utility + Approve/Undo wiring | `ui/common/Haptics.kt` | `ui/suggestions/SuggestionsScreen.kt` |
| T6 | Splash → home crossfade | — | `MainActivity.kt`, `app/build.gradle.kts`, `res/values/themes.xml` |

### Track 4 — Adoption + closeout
| # | Task | Files (modified) |
|---|------|------------------|
| T7 | Adopt NexusCard in 3 screens (Home Hero, Suggestions Default, Settings Compact) | `ui/home/HomeScreen.kt`, `ui/suggestions/SuggestionsScreen.kt`, `ui/settings/SettingsScreen.kt` |
| T8 | CHANGELOG [0.7.0] + ADR + device verification | `CHANGELOG.md`, `.claude/memory/decisions.md` |

## Execution order
T1 → T2 → T3 (tokens first, all under `ui/theme/`)
↓
T4 (primitives depend on tokens)
↓
T5 → T6 (independent, can be parallel)
↓
T7 (adoption depends on T4)
↓
T8 (closeout always last)

## Acceptance criteria summary (full list in spec §Acceptance)
1. All 6 token files exist and wire into `MaterialTheme`
2. Brand color consistent on Android 12+ (dynamic color off by default)
3. Inter visibly loads on Home stat ("3234 files")
4. NexusCard adopted in HomeScreen + SuggestionsScreen + SettingsScreen
5. Haptic fires on Approve + Undo
6. Splash → home crossfade visible on cold start
7. No quality-bar regression vs E1 baseline
8. CHANGELOG + ADR entries added

## What I'd push back on if you wanted
- **Bundling Inter (~800 KB - 1 MB APK growth)**: only way to satisfy PRD §2.1 LOCAL ONLY without Play Services downloadable fonts. Worth it for typography quality.
- **Flipping dynamic color off as the default**: some Android 12+ users prefer wallpaper-tinted apps. Trade-off is brand consistency wins for a file organizer where trust > personalization. ADR captures this choice.

## Out of scope this phase (deferred to Layer 2)
- Pixel-matching against Filex AI screenshots (needs screenshots first)
- Onboarding redesign
- New illustrations beyond 4 placeholders
- Dynamic color preference toggle UI

---

## Archive note
- **Phase E1** (UX shell + persistence + suggestions polish) — archived to `.claude/plans/archive/2026-05-30-e1-ux-polish.md`
