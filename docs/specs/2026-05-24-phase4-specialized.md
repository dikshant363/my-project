# Spec: Phase 4 — Specialized Features

**Date:** 2026-05-24
**Phase:** 4
**PRD ref:** §14 (Phase 4, Week 15–18), §5.2 (nexus_ocr, nexus_vision, nexus_vault, nexus_dedup pass 4–5, nexus_kg), §6.3 (vault UX, KG visualization, compliance)
**Status:** In-flight

---

## What and Why

Phase 3 shipped the autonomous agent and knowledge graph backbone. Phase 4 adds four
specialized subsystems that unlock the "file understood" promise:

1. **OCR** — scan text out of images and PDFs so they become searchable and KG-indexable.
2. **Vision dedup** — visual similarity clustering via MobileCLIP to catch near-duplicate
   photos the hash-based passes miss (different resolutions, HEIC vs JPG, slight crops).
3. **Encrypted vault** — sensitive files that never appear in search, embeddings, or KG;
   protected by AES-256-GCM + Android Keystore + biometric unlock.
4. **Audio fingerprint dedup** — Chromaprint-based dedup for identical music tracks saved
   under different names or codecs.
5. **KG visualization** — interactive force-directed graph (canvas + spring physics) so
   users can see how the agent connected their files.
6. **Background monitoring + Trash management** — meaningful push notifications when the
   agent finds something important; automatic Trash cleanup after 30 days.
7. **Compliance mode** — locked settings, audit export to JSON/CSV/PDF, and a FIPS-
   compatible crypto pathway for enterprise-adjacent users.

**Exit criterion:** OCR extracts text from a noisy receipt image; vault round-trip
survives reboot + reinstall-with-backup; visual dedup groups 3 near-duplicate JPGs;
audio dedup groups 2 copies of the same MP3; KG visualization renders an interactive
graph with tap-to-inspect; compliance mode exports a signed audit log.

---

## Scope

### In scope

**R1 — `crates/nexus_ocr`** (new crate)
- `OcrEngine` trait + `PaddleOcrEngine` impl using PaddleOCR PP-OCRv4-mobile ONNX (~10 MB).
- `TesseractEngine` impl (Tesseract 5 via `leptess` crate) as lazy-loaded fallback for rare
  scripts not covered by PaddleOCR.
- `ocr_file(path) -> Result<String>`: dispatches to PaddleOCR; falls back to Tesseract on
  `OcrError::UnsupportedScript`.
- OCR'd text fed into `nexus_vecdb` (embedding) and `nexus_kg` (entity extraction).
- Triggered: (a) user opens a file detail sheet for image/PDF; (b) IncrementalScanWorker
  during a low-priority background pass.

**R2 — `crates/nexus_vision`** (new crate)
- `VisionModel` trait + `MobileClipEngine` impl using MobileCLIP-S0 ONNX (~50 MB).
- `embed_image(path) -> Result<Vec<f32>>`: 512-dim image embedding.
- Used by nexus_dedup Pass 4 and by semantic search ("find photos of receipts").

**R3 — nexus_dedup: Pass 4 + Pass 5**
- **Pass 4 (Visual similarity):** cosine similarity over MobileCLIP embeddings ≥ 0.92
  → `DuplicateType::VisualSimilar`, confidence 60–80%. Only triggered for image MIME types.
- **Pass 5 (Audio fingerprint):** Chromaprint fingerprint comparison via `chromaprint-sys`
  or pure-Rust `chroma` crate. Bit-error rate ≤ 0.2 → `DuplicateType::AudioFingerprint`,
  confidence 80%. Only triggered for audio MIME types.

**R4 — `crates/nexus_vault`** (new crate)
- `VaultDb`: SQLite table `vault_items(id, original_path, encrypted_blob_path, nonce, salt, created_at, tags)`.
- Encryption: AES-256-GCM per-file, random 96-bit nonce, key = Argon2id(passphrase, salt).
  Rust side uses `aes-gcm` + `argon2` crates. Salt stored per-item.
- `seal(path, passphrase) -> Result<VaultItem>`: reads plaintext file, encrypts, writes
  to `<app_private>/vault/<uuid>.enc`, removes original.
- `unseal(item_id, passphrase) -> Result<PathBuf>`: decrypts to temp file in `<app_private>/vault_tmp/`.
- `list_items() -> Vec<VaultItem>`, `delete_item(id)`.
- Android Keystore bridge: store a 256-bit wrapping key in the AndroidKeystore; derive the
  per-file AES key as HKDF(wrapping_key, item_salt). Biometric unlock = unlock the wrapping
  key from Keystore. Passphrase unlock = Argon2id path (no Keystore required).
- Vault contents excluded from scan, embedding, and KG.

**R5 — nexus_core UDL extensions (Phase 4 additions)**
- New dicts: `OcrResult { text: String, confidence: f32 }`, `VaultItem { id: String, original_path: String, tags: Vec<String> }`.
- New functions: `ocr_file(path)`, `embed_image(path)`, `find_duplicates_visual(file_ids)`,
  `find_duplicates_audio(file_ids)`, `seal_file(path, passphrase)`, `unseal_file(item_id, passphrase)`,
  `list_vault_items()`, `delete_vault_item(item_id)`, `export_audit_log(format, output_path)`.

**A1 — Android: Vault screen + biometric unlock**
- `VaultScreen` (list of blurred thumbnails with lock icons; metadata hidden).
- `VaultViewModel`: `sealFile`, `unsealFile`, `listItems`.
- First-vault-use flow: prompt to set passphrase, offer biometric enrollment.
- `BiometricPromptHelper`: wraps `androidx.biometric.BiometricPrompt`.
- Drag-file-to-vault action from file detail sheet.
- "Self-destruct" setting: wipe vault after N failed unlock attempts.

**A2 — Android: KG force-directed visualization**
- `KnowledgeGraphVisualizationScreen`: Canvas-based spring-physics graph (no third-party graph lib).
  Nodes = entities, edges = relations, tap node → details bottom sheet, pinch-zoom + pan.
- Algorithm: Fruchterman–Reingold spring layout (50 iterations on background thread).
  Max 100 nodes visible at once; overflow collapses to "N more" cluster node.
- "Why are these connected?" tooltip on long-press of an edge (shows source observation).
- Privacy switch in-screen: "Pause KG" / "Wipe KG" / "Export KG JSON".

**A3 — Android: Background monitoring + Trash management**
- `MonitoringWorker`: runs after IncrementalScanWorker; posts a `NotificationCompat` 
  if agent found ≥ 5 new actionable suggestions, or if any file has been in Trash > 30 days.
- Notification rate limit: max 1/day per `NotificationChannel`.
- `TrashScreen` (new screen): list of files pending deletion, "Restore" + "Delete now" actions,
  "Empty Trash" bulk action.
- Auto-purge: files in Trash > 30 days are permanently deleted by `MonitoringWorker`.

**A4 — Android: Compliance mode**
- `ComplianceModeScreen` + toggle in Settings (dangerous zone).
- When enabled: trust level locked to L0 (all actions require approval), KG building paused,
  model temperature = 0 (deterministic), Settings locked behind a PIN.
- `AuditExporter`: `exportJson()`, `exportCsv()`, `exportPdf()` — reads `nexus_history` WAL
  and formats for compliance review.
- Exported audit log signed with device-backed ECDSA key (Android Keystore).

### Out of scope (Phase 5+)
- iOS port
- Desktop port
- LLM-based KG extraction quota increase
- Multi-language OCR beyond English + Latin + Devanagari
- Plugin/extension API

---

## Task List

| ID  | Crate / Layer    | Work                                                          | Owner              | Deps |
|-----|-----------------|---------------------------------------------------------------|--------------------|------|
| R1  | nexus_ocr       | OcrEngine trait, PaddleOcrEngine ONNX, TesseractEngine, unit tests | rust-implementer | —   |
| R2  | nexus_vision    | VisionModel trait, MobileClipEngine ONNX, embed_image, unit tests | rust-implementer | —   |
| R3  | nexus_dedup     | Pass 4 visual (MobileCLIP cosine), Pass 5 audio (Chromaprint), unit tests | rust-implementer | R2 |
| R4  | nexus_vault     | VaultDb, AES-256-GCM seal/unseal, Argon2id, list/delete, unit tests | rust-implementer | —  |
| R5  | nexus_core      | UDL extensions: OcrResult, VaultItem, 9 new functions, integration tests | rust-implementer | R1,R2,R3,R4 |
| A1  | android/vault   | VaultScreen, VaultViewModel, BiometricPromptHelper, passphrase setup | android-implementer | R5 |
| A2  | android/kg      | KG force-directed canvas, Fruchterman-Reingold, tap/zoom/pan, edge tooltip | android-implementer | R5 |
| A3  | android/monitor | MonitoringWorker, TrashScreen, auto-purge 30-day rule       | android-implementer | R5 |
| A4  | android/comply  | ComplianceModeScreen, AuditExporter (JSON/CSV/PDF), ECDSA signing | android-implementer | R5 |

---

## Acceptance Criteria

1. `nexus_ocr::ocr_file("receipt.jpg")` returns non-empty text string (happy path).
2. `nexus_ocr::ocr_file` returns `OcrError::UnsupportedScript` for Arabic-only image (error path).
3. `nexus_vision::embed_image` returns a 512-dim vector for a valid JPEG.
4. `nexus_dedup::find_duplicates` with `VisionModel` mock groups 3 images with cosine > 0.92.
5. `nexus_dedup::find_duplicates` audio pass groups 2 files with fingerprint BER ≤ 0.2.
6. `nexus_vault::seal` → `nexus_vault::unseal` round-trip: decrypted bytes == original.
7. `nexus_vault::unseal` with wrong passphrase returns `VaultError::DecryptionFailed`.
8. Android: VaultScreen shows blurred thumbnail for sealed file; tap prompts biometric.
9. Android: KG canvas renders ≥ 5 nodes with spring layout in < 500ms on emulator.
10. Android: MonitoringWorker posts a notification when ≥ 5 suggestions queued.
11. Android: TrashScreen lists items and "Restore" reinstates to original path.
12. Android: AuditExporter produces valid JSON with all history entries.
13. `cargo test --workspace` passes. Android lint + tests pass.
14. Works in airplane mode end-to-end. Works on 4GB-RAM device without OOM.

---

## Key Design Decisions

- **PaddleOCR as ONNX (not native lib):** Consistent with the existing `ort`/onnxruntime
  stack. Avoids a second native runtime. The ~10MB model fits comfortably alongside the
  existing models.
- **Tesseract via `leptess`:** Lazy-loaded — only pulled in when PaddleOCR returns
  `UnsupportedScript`. Keeps cold-path cost near-zero.
- **Vault key in Android Keystore, not app storage:** Hardware-backed keys survive app
  reinstall (with backup). Keystore is not readable by other apps. Argon2id passphrase
  path is a fallback for devices where Keystore is unavailable.
- **Canvas spring graph (no lib):** Avoids adding a 3rd-party graph dependency (~2MB+).
  Fruchterman–Reingold is 60 lines of Kotlin. Max 100 nodes avoids O(n²) slowdown.
- **Chromaprint via FFI or pure-Rust:** If `chromaprint-sys` proves difficult to cross-
  compile for Android arm64, fall back to `rust-chroma` (pure Rust, smaller feature set).
  Decision deferred to implementation.
- **Compliance mode locks trust to L0:** Enterprise users need predictability. Auto-actions
  under compliance mode would create audit liability. L0 = every action logged + approved.
- **30-day Trash retention:** Minimum per PRD §2.5. Configurable up to "forever" in
  Settings (non-compliance mode only).
