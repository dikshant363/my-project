<!-- /autoplan restore point: /Users/dikshantagarwal/.gstack/projects/dikshant363-nexus-files/main-autoplan-restore-20260524-070446.md -->
# Active Plan

> Overwrite this file with the current in-flight plan when you start a task. When the task is done, archive this file to `.claude/plans/archive/YYYY-MM-DD-<slug>.md`.

## Status
**Phase E0 — Functional Correctness (File Moves + Permissions + Error UX)** — ✅ COMPLETE (2026-05-27)

Triggered by: enterprise consulting audit identifying 5 root causes for file-move failures after AI approval.

## Phase E0 Task Progress

| Task | Status | Notes |
|------|--------|-------|
| E0-R1 — EXDEV cross-device fallback in `move_file` | ✅ Done | copy+delete on errno 18 |
| E0-R2 — `apply_suggestion` + `auto_apply_proposals` storage_root param | ✅ Done | UDL + Rust + bindings regen |
| E0-R3 — `MANAGE_EXTERNAL_STORAGE` permission in manifest | ✅ Done | with `tools:ignore="ScopedStorage"` |
| E0-A1 — `StoragePermissionHelper` singleton | ✅ Done | wraps `isExternalStorageManager()` |
| E0-A2 — `ErrorMapper` user-readable error strings | ✅ Done | EACCES/ENOENT/EXDEV/ENOSPC/EROFS |
| E0-A3 — `NexusCoreRepository` passes storage_root | ✅ Done | injected via `StoragePermissionHelper` |
| E0-A4 — `SuggestionsUiState.Error` + Snackbar for batch | ✅ Done | full-screen retry vs partial-success Snackbar |
| E0-A5 — `SuggestionsScreen` permission banner + error UI | ✅ Done | PermissionRequiredBanner confirmed on device |
| E0-A6 — Settings → Storage full-file-access row | ✅ Done | lifecycle-aware recheck, confirmed on device |
| E0-A7 — `HomeViewModel.computeStats` real `totalBytes` | ✅ Done | `StatFs` replaces hardcoded 0L |

## Device verification
- Settings → Storage → "Full file access: Not granted" + Grant button ✅
- Suggestions screen → red `PermissionRequiredBanner` pinned at top ✅  
- 1769 files scanned, 1765 suggestions visible ✅
- CHANGELOG [0.5.2] + 2 ADRs added ✅

## Next Phase
**Phase E1 — UX Polish (enterprise navigation + visual hierarchy)** — NOT STARTED

Start conditions: user grants `MANAGE_EXTERNAL_STORAGE` on device and confirms a real file move succeeds end-to-end.

---

**Archived: Phase 4a — Specialized Features (Core)** — ✅ COMPLETE (2026-05-27)
*(Phase 4b = audio dedup + compliance → deferred)*

Spec: `docs/specs/2026-05-24-phase4-specialized.md`
Approach: B — Split 4a/4b (user confirmed at premise gate)

## Phase 4a Task Progress

| Task | Owner | Status | Notes |
|------|-------|--------|-------|
| R0 — Fix INTERNET permission in release variant | main thread | ✅ Done | debug overlay added |
| R1 — nexus_ocr | main thread | ✅ Done | PaddleOCR + Tesseract stub, 7 tests |
| R2 — nexus_vision | main thread | ✅ Done | MobileCLIP-S0 NCHW 256×256, 5 tests |
| R3 — nexus_dedup: Pass 4 visual only | main thread | ✅ Done | find_duplicates_visual(), 5 mock tests |
| R4 — nexus_vault | main thread | ✅ Done | Argon2id + AES-256-GCM, 8 tests |
| R5 — nexus_core UDL extensions (4a) | main thread | ✅ Done | 9 new fns, 2 dicts, 11 errors, bindings regen |
| A1 — Vault screen + biometric unlock | main thread | ✅ Done | VaultScreen + enrollment dialog + session lock |
| A2 — KG force-directed canvas | main thread | ✅ Done | FR layout, zoom 0.3×–3.0×, tutorial sheet |
| A3 — Monitoring + Trash (no auto-purge) | main thread | ✅ Done | MonitoringWorker, TrashScreen, notification channels |

## Phase 4b (Deferred)
- Audio fingerprint dedup (Chromaprint) — Chromaprint arm64 cross-compile risk
- KG "insight view" with edge explanations — needs LLM observations first
- Compliance mode full lockdown (PIN, MDM) — no enterprise users yet
- Compliance mode: JSON audit export only, added to A3

## Exit Criterion (Phase 4a)
OCR extracts text from a noisy receipt image; vault round-trip survives reboot with passphrase recovery (hardware Keystore path + passphrase fallback); visual dedup groups 3 near-duplicate JPGs with false-positive rate < 5% on mixed set; KG canvas renders ≥ 5 nodes in < 500ms; monitoring posts notification for ≥ 5 queued suggestions without auto-purging Trash.

## Next Action
Begin R0 (INTERNET permission fix) + R1 (nexus_ocr) + R2 (nexus_vision) in parallel — all three are independent.

## GSTACK REVIEW REPORT

Auto-review completed 2026-05-24 via /autoplan. 3 phases: CEO + Design + Eng.

### Summary
Phase 4a plan reviewed and revised. Original 9-task, 7-system Phase 4 split into Phase 4a (OCR + Vision dedup + Vault + Monitoring) and Phase 4b (Audio dedup + KG insight view + Compliance lockdown). 35 auto-decisions made. 1 User Challenge (vault crypto architecture — feasibility blocker, design corrected). All critical PRD violations fixed.

### Review Scores
- CEO: 6 concerns found, all resolved. Codex: 7 concerns (auto-purge PRD violation, vault backup paradox, compliance theater, Chromaprint risk). Subagent: 6 findings. Consensus: 5/6 confirmed.
- Design: 28 findings. All mechanical. 7/7 dimensions had gaps. Completeness: 4/10 → target 8/10 after fixes. Codex + subagent consensus: 7/7 confirmed.
- Eng: 13 findings. 1 User Challenge (vault Keystore = unimplementable). 12 mechanical fixes. Codex + subagent consensus: 6/6 confirmed.

### Cross-Phase Themes
1. **Vault data safety** — flagged in CEO (backup paradox), Design (enrollment warnings), Eng (crypto arch). High-confidence signal: vault needs a threat model document before implementation.
2. **PRD §2.5 violations** — flagged in CEO (auto-purge), Eng (WAL missing VaultSeal). The reversibility invariant requires more WAL work before Phase 4a ships.
3. **Missing states / incomplete specs** — flagged in Design (all 3 new screens) and Eng (test gaps). The spec is well-engineered on Rust side, under-designed on Android UX side.

## Decision Audit Trail

| # | Phase | Decision | Classification | Principle | Rationale | Rejected |
|---|-------|----------|----------------|-----------|-----------|---------|
| 1 | CEO | Remove auto-purge from MonitoringWorker | Mechanical (PRD violation) | P1 | PRD §2.5 says "Trash, never permadelete... user can empty manually" | Auto-purge at 30 days |
| 2 | CEO | Vault passphrase (Argon2id) is mandatory, not optional | Mechanical (PRD violation) | P5 | Hardware Keystore keys not backed up; passphrase is only recovery path | Keystore-only path |
| 3 | CEO | Defer audio dedup (Chromaprint) to Phase 4b | Mechanical | P3 | Lowest user-impact, highest FFI risk (Chromaprint arm64 cross-compile) | In Phase 4a |
| 4 | CEO | Defer compliance mode lockdown to Phase 4b; keep JSON audit export only | Mechanical | P3 | No enterprise users, no MDM, trivially bypassable PIN | Full compliance mode |
| 5 | CEO | Fix INTERNET permission in release variant (add to Phase 4 scope) | Mechanical | P1 | PRD §2.1 non-negotiable: no INTERNET in release manifest | Leave for later |
| 6 | CEO | Add false-positive acceptance criterion for visual dedup | Mechanical | P1 | 0.92 threshold unvalidated; false positives destroy trust | Test only happy path |
| 7 | CEO | OcrResult.confidence = mean of per-line scores; index regardless of confidence | Mechanical | P5 | Explicit contract prevents caller inconsistency | Undefined aggregation |
| 8 | CEO | KG viz scoped as "structure view" not "insight view" (no edge explanations yet) | Taste | P5 | KG has metadata-only edges; "why connected?" tooltip is misleading until LLM extraction lands | Full insight tooltips |
| 9 | Design | Vault: opaque locked tiles instead of blurred thumbnails | Mechanical | P5 | Blurred thumbnails leak content shape/color; opaque tiles are a proper security signal | Blur TransformationType |
| 10 | Design | VaultScreen: add VaultStatusBanner (locked/session-unlocked) pinned below TopAppBar | Mechanical | P1 | User cannot tell if vault is open or closed without explicit status | No status header |
| 11 | Design | Passphrase: require re-entry confirmation + min 8 chars with strength indicator | Mechanical | P1 | Typo'd passphrase with no re-entry = irrecoverable data loss | Single-field entry |
| 12 | Design | Passphrase: permanent "forgotten passphrase = files lost" warning visible during enrollment | Mechanical | P5 | Users must be informed before sealing, not after | Tooltip-only disclosure |
| 13 | Design | Passphrase: enrollment triggered on first "Seal file" action, not VaultScreen open | Mechanical | P5 | Disambiguates entry point; intent preserved after enrollment | Ambiguous trigger |
| 14 | Design | KG canvas: show cached list while layout computes; crossfade to canvas when ready | Mechanical | P5 | 500ms blank canvas looks like a crash | Spinner only |
| 15 | Design | KG canvas: min node = 48dp with invisible touch-target Box overlays + semantics contentDescription | Mechanical | P1 | Canvas nodes < 48dp fail touch target accessibility (PRD §2.10) | CSS-style sizing |
| 16 | Design | KG canvas: one-time first-visit ModalBottomSheet tutorial | Mechanical | P1 | Force-directed graph is incomprehensible to non-technical users without context | No onboarding |
| 17 | Design | KG canvas: zoom bounds min 0.3x / max 3.0x | Mechanical | P5 | Unbounded zoom = user gets lost | Unlimited |
| 18 | Design | TrashScreen: "Delete now" and "Empty Trash" both require AlertDialog confirmation | Mechanical | P1 | These are the only permanent deletion paths in the app; PRD §2.5 | Inline delete |
| 19 | Design | TrashScreen: sticky header showing count, size, oldest expiry; expiring-within-48h badge | Mechanical | P1 | User has no retention urgency signal; rescue screen must communicate risk | Title bar only |
| 20 | Design | TrashScreen: SearchBar + sort DropdownMenu | Mechanical | P1 | 200-item Trash list after dedup pass is unusable without search | No filter |
| 21 | Design | Swipe right = affirmative, swipe left = destructive across all list screens | Mechanical | P5 | Consistency across Suggestions, Vault, Trash screens | Per-screen invention |
| 22 | Design | Add HapticFeedbackType spec for seal success, unseal success, enrollment complete | Mechanical | P1 | PRD §6.4 requires haptics on meaningful actions | Undocumented |
| 23 | Eng | Vault crypto: envelope encryption (Kotlin wraps DEK via Keystore; Rust uses plaintext DEK) | USER CHALLENGE (feasibility) | P5 | Android Keystore keys are non-exportable; spec's HKDF(wrapping_key) approach is UNIMPLEMENTABLE | Original spec: Rust does HKDF(Keystore key) |
| 24 | Eng | nexus_history: add VaultSeal/VaultUnseal ActionType variants + metadata Option<String> field | Mechanical | P1 | Current WAL cannot represent vault reversibility; undo_action() will panic on VaultSeal | No vault WAL |
| 25 | Eng | nexus_dedup: visual + audio dedup as separate functions (not integrated into find_duplicates signature) | Mechanical | P5 | Pass 4/5 require model injection; current signature is model-free; mock-testable separation required | Add to find_duplicates |
| 26 | Eng | NexusError: add OcrModelLoadFailed, OcrPreprocessFailed, OcrUnsupportedScript, OcrInferenceFailed, VisionModelLoadFailed, VisionInferenceFailed, VaultDbError, VaultItemNotFound, VaultAuthenticationRequired, VaultCryptoFailed, VaultDecryptionFailed | Mechanical | P1 | FFI surface cannot cross boundary with unmodeled errors; Android gets panic instead of handled error | Current 11-variant enum |
| 27 | Eng | vault_tmp: add cleanup_temp() UDL function; startup sweep deletes files > session; exclude from backup | Mechanical | P1 | Plaintext temp files persist on crash; backup would violate LOCAL ONLY non-negotiable | No cleanup |
| 28 | Eng | original_path in vault_items: encrypt before storing; display name = filename only, not full path | Mechanical | P5 | Path itself leaks sensitive metadata; spec says "metadata is hidden" but contradicts DB schema | Plaintext path |
| 29 | Eng | passphrase FFI: use Vec<u8> not String; zeroize crate after key derivation; CharArray on Kotlin side | Mechanical | P5 | JVM String is immutable/interned; passphrase will linger in heap until GC | String FFI param |
| 30 | Eng | MobileCLIP-S0: image_size=256 (not 224); NCHW 1×3×256×256; use Xenova/mobileclip_s0 ONNX; validate license | Mechanical | P1 | Wrong input shape = wrong embeddings; threshold 0.92 calibrated against correct preprocessing | Undocumented shape |
| 31 | Eng | PaddleOCR: document preprocessing pipeline (detect resize by 32-multiples, rec shape 3×48×320, language dicts) | Mechanical | P5 | ONNX model alone is insufficient; OCR pipeline has required pre/post-processing the spec omits | "ONNX model only" |
| 32 | Eng | nexus_dedup Pass 4: gate on extension list (jpg/jpeg/png/webp/heic/heif/gif/bmp/avif), not MIME type | Mechanical | P5 | ScannedFile has no mime_type field; extension gating is what's available in the current type | MIME-type gating |
| 33 | Eng | nexus_history prune_old(): skip VaultSeal entries OR vault maintains own separate reversibility log | Mechanical | P1 | 30-day pruner deletes VaultSeal WAL entries while encrypted blobs still exist = orphaned blobs | Time-based pruning |
| 34 | Eng | Add 14 specific tests: nonce uniqueness, vault_tmp cleanup, sealed file excluded from scan, Pass 4 threshold, mock VisionModel in dedup, VaultSeal WAL round-trip | Mechanical | P1 | Missing tests for the highest-risk code paths | Outcome-only criteria |
| 35 | Eng | FR layout: flat primitive arrays, no Compose state in inner loop, cache positions, background coroutine | Mechanical | P5 | 25M operations in Compose state objects = > 500ms guaranteed | Library-free approach |
