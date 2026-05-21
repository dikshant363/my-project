# Nexus Files — Product Requirements & Build Spec

> **This is the full product spec, imported by the root `CLAUDE.md` for Claude Code sessions.** It is the single source of truth for what Nexus Files is, how it must be built, and the operating manual for any agent working on this repo. Update this file as the design evolves; the lean `CLAUDE.md` stays small and points here.

---

## 0. AGENT BRIEF (TL;DR)

You are building **Nexus Files**: a fully offline, AI-native file organizer for Android (then iOS, then desktop). It scans the device, understands files semantically with on-device LLMs and embeddings, builds a personal knowledge graph, organizes files autonomously with reversible operations, and lets the user "chat with their files" — all without a single network request after first install.

**North star:** A user opens Nexus Files for the first time, grants storage access, and 90 seconds later their phone is organized, deduplicated, searchable in natural language, and the app has started learning their habits. No accounts. No cloud. No ads. No data ever leaves the device.

**Mission of every agent run:** Increase file-organization accuracy, AI quality, and UI polish — in that order — without breaking the non-negotiables in §2.

---

## 1. PROJECT IDENTITY

| Field | Value |
|---|---|
| **Name** | Nexus Files |
| **Tagline** | Your files, finally understood. |
| **Package (Android)** | `com.nexusfiles.app` |
| **Bundle ID (iOS)** | `com.nexusfiles.ios` |
| **License** | MIT |
| **Monetization** | None, ever. No ads, no IAP, no analytics, no telemetry. |
| **Primary user** | Anyone with a cluttered phone. No technical knowledge required. |
| **Secondary user** | Privacy-conscious power users, journalists, lawyers, developers, enterprise compliance-bound users. |
| **First platform** | Android 10+ (API 29+) |
| **Then** | iOS 16+, then desktop (macOS, Windows, Linux) |

**Heritage:** This project replaces the legacy "Filex AI" Next.js + Capacitor prototype. **Do not reuse its code.** Reuse only its lessons (rule-based classifier extension lists, 60+ folder patterns, 4-pass dedup algorithm, screen layouts as UX reference). Everything else is a clean-room rewrite in native code.

---

## 2. NON-NEGOTIABLE CONSTRAINTS

Every PR, every agent action, every design decision must respect these. Violating any of them is a build-breaking bug.

1. **LOCAL ONLY.** Zero network calls after install. No cloud sync, no telemetry, no crash reporting, no ad SDKs, no analytics, no remote config. The only exception is **optional, user-initiated, one-time model downloads** from Hugging Face (with checksum verification). After download, `INTERNET` permission is unused.
2. **NO TELEMETRY EVER.** Not even anonymous. Not even opt-in. If you need to debug, write to a local log file the user controls.
3. **NO MONETIZATION.** No billing permission, no IAP entitlements, no "Pro" tier code paths.
4. **PRIVACY BY DESIGN.** All file content, embeddings, LLM outputs, and the knowledge graph live in app-private storage. Encrypted vault uses hardware-backed keystore. Nothing readable by other apps.
5. **EVERY DESTRUCTIVE OPERATION IS REVERSIBLE.** Move, rename, delete, dedupe — all go through a write-ahead log with a minimum 30-day undo window. Trash, never permadelete (user can empty trash manually).
6. **NO AUTONOMOUS ACTION WITHOUT EARNED TRUST.** New users see suggestions only. The agent earns "auto-organize" rights by demonstrating accuracy over time (see §12).
7. **OPEN SOURCE FROM DAY ONE.** MIT license. Every commit pushed to a public repo. No proprietary forks, no closed components.
8. **OFFLINE AI IS NOT OPTIONAL.** The core classifier, embedding model, and at least one LLM ship in or download to the app and run on-device via `llama.cpp` (LLM) and `onnxruntime` (embeddings, OCR, vision). No "cloud fallback" anywhere in the code.
9. **NATIVE PERFORMANCE.** Cold-start to home < 1s on a 2020 mid-range device. Full scan of 50k files < 30s. Semantic search latency < 200ms p95.
10. **ACCESSIBILITY IS A FEATURE, NOT A POLISH ITEM.** TalkBack/VoiceOver complete from Phase 1. 4.5:1 contrast minimum. Dynamic type. Reduced-motion respected.

---

## 3. PRIORITY ORDER (use to break ties)

When two features conflict, when a refactor has trade-offs, when an agent isn't sure which path to take — fall back to this order. Higher items win.

1. **File organization accuracy** (correctness of suggestions and moves)
2. **AI quality** (LLM output usefulness, embedding relevance, OCR fidelity)
3. **UI polish** (animation, density, micro-interactions, Material 3 Expressive feel)
4. **Performance** (latency, RAM, battery, APK size)
5. **Offline support** (graceful degradation if models missing)
6. **Enterprise-grade reliability** (crash-free rate, data integrity, audit logs)
7. **Cross-platform** (don't block Android shipping for iOS parity)
8. **Open source health** (docs, contributor experience, CI)
9. **Virality** (share sheets, export reports, screenshots)
10. **Monetization** (explicitly last — never)

---

## 4. ARCHITECTURE

### 4.1 High-Level Picture

```
┌───────────────────────────────────────────────────────────────────┐
│                          NATIVE UI LAYER                          │
│   Android (Kotlin + Compose)  │  iOS (Swift + SwiftUI)            │
│           Desktop (Tauri shell + Compose Multiplatform OR egui)   │
└───────────────────────────────────────────────────────────────────┘
                                  │
                                  │  UniFFI / JNI / Swift bridges
                                  ▼
┌───────────────────────────────────────────────────────────────────┐
│              RUST SHARED CORE  (crate: nexus_core)                │
│  ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌─────────────────────┐   │
│  │ scanner  │ │classifier│ │  llm     │ │ embeddings + vec DB │   │
│  └──────────┘ └──────────┘ └──────────┘ └─────────────────────┘   │
│  ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌─────────────────────┐   │
│  │ dedup    │ │  ocr     │ │ vision   │ │ knowledge_graph     │   │
│  └──────────┘ └──────────┘ └──────────┘ └─────────────────────┘   │
│  ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌─────────────────────┐   │
│  │ vault    │ │ agent    │ │ history  │ │  scheduler          │   │
│  └──────────┘ └──────────┘ └──────────┘ └─────────────────────┘   │
└───────────────────────────────────────────────────────────────────┘
                                  │
                                  ▼
┌───────────────────────────────────────────────────────────────────┐
│           STORAGE   (all app-private, all encrypted at rest)      │
│   SQLite + sqlite-vec   │   Encrypted blob store   │  File system │
└───────────────────────────────────────────────────────────────────┘
```

### 4.2 Layered Boundaries (strict)

- **UI layer** is dumb: it renders state and dispatches user intents. **No business logic.**
- **Bridge layer** (UniFFI / JNI for Android, Swift FFI for iOS) is generated, not hand-written. Treated as compiler output.
- **Rust core** owns all logic, all state, all I/O. Pure functions where possible, side effects through clearly named services.
- **Storage layer** is encapsulated behind a `Repository` trait per concern. No raw SQL outside repositories.

### 4.3 Why This Stack

| Choice | Why |
|---|---|
| **Rust core** | Memory safety, single source of truth across platforms, lets us use `llama.cpp`, `onnxruntime`, `tantivy` natively. Long-term engineering quality. |
| **Kotlin + Compose** for Android | Industry default, best Material 3 support, instant interop with Rust via JNI/UniFFI. |
| **SwiftUI** for iOS | Same logic — best iOS-native feel. |
| **Tauri** for desktop | Reuses Rust core directly, tiny binary, native menus. Compose Multiplatform Desktop is the fallback if Tauri proves limiting. |
| **SQLite + sqlite-vec** | Embedded, zero-ops, supports vector similarity search. No separate vector DB needed. |
| **llama.cpp** via `llama-cpp-2` Rust crate | Best-in-class quantized LLM inference. Supports Gemma 3, Phi-3.5, Qwen 2.5, Llama 3.2. |
| **onnxruntime** | Embedding models, OCR, vision dedup model all run as ONNX. One runtime, four jobs. |
| **UniFFI** | Mozilla's IDL-based binding generator. Removes hand-written JNI/Swift glue. |

---

## 5. RUST CORE — `nexus_core` crate

This is the heart. Build it first, test it standalone, then attach UIs.

### 5.1 Workspace Layout

```
nexus-files/
├── Cargo.toml                    # workspace
├── crates/
│   ├── nexus_core/               # umbrella crate, exposes UniFFI surface
│   ├── nexus_scanner/            # filesystem + MediaStore (Android) walking
│   ├── nexus_classifier/         # rule-based + ML classifier
│   ├── nexus_llm/                # llama.cpp wrapper, model lifecycle
│   ├── nexus_embeddings/         # sentence-transformer ONNX runner
│   ├── nexus_vecdb/              # sqlite-vec adapter, ANN search
│   ├── nexus_dedup/              # 4-pass dedup + CLIP visual similarity
│   ├── nexus_ocr/                # Tesseract bindings + PaddleOCR ONNX
│   ├── nexus_vision/             # MobileCLIP for image semantics
│   ├── nexus_kg/                 # knowledge graph (entities, edges, queries)
│   ├── nexus_vault/              # AES-256-GCM encrypted store
│   ├── nexus_agent/              # autonomous decision engine
│   ├── nexus_history/            # WAL, undo, audit log
│   ├── nexus_scheduler/          # background job orchestration
│   └── nexus_proto/              # shared types, error enum, traits
├── android/                      # Kotlin app (see §6)
├── ios/                          # Swift app (see §7, later)
├── desktop/                      # Tauri app (see §8, later)
├── models/                       # checked-in tiny model + downloader manifests
└── tooling/
    ├── uniffi/                   # binding generation scripts
    ├── benches/                  # criterion benchmarks
    └── fixtures/                 # golden test files (synthetic, no real PII)
```

### 5.2 Module Contracts

Each module exposes a trait + a default implementation. Agents may swap implementations but must not change traits without a migration.

**`nexus_scanner`**
- `trait FileScanner { fn scan(&self, root: &Path, progress: ProgressSink) -> Result<Vec<ScannedFile>>; }`
- Android impl: walks MediaStore for media + `WalkDir` for documents/archives.
- Reports progress every 100 files or 50ms, whichever first.
- Handles symlinks (skip), permission errors (log + continue), broken paths (log + skip).
- Target: 50k files in under 30s on Pixel 6a class hardware.

**`nexus_classifier`**
- Two-stage: rule-based fast path → ML upgrade for low-confidence.
- Rules: extension map + folder-pattern map (port from Filex AI's lists in `/mnt/user-data/uploads/prompt.txt` §7, expand by 25%).
- ML upgrade: when rule confidence < 80% OR category == `Other`, run filename + first 4KB of file through a small classifier (DistilBERT-tiny ONNX, ~25MB).
- Output: `category`, `subcategory`, `suggested_folder`, `suggested_name`, `confidence`, `reason`.

**`nexus_llm`**
- Wraps `llama-cpp-2`. Loads quantized GGUF models.
- Default model: **Gemma 3 1B (Q4_K_M)** — ~800MB, runs on 4GB-RAM phones.
- Optional larger: **Gemma 3 4B (Q4_K_M)** — ~2.5GB, for high-end devices, plus **Phi-3.5 mini** as an alternative.
- API: `generate(prompt, max_tokens, stop) -> Stream<Token>`. `chat(messages, tools) -> Stream<Token>` with function-calling support.
- Memory pressure: unload model after 60s of inactivity. Reload on demand. Show "Warming up…" if cold.

**`nexus_embeddings`**
- ONNX-quantized sentence-transformer. Default: **all-MiniLM-L6-v2** (90MB, 384-dim).
- Upgrade option: **bge-m3** (multilingual including Hindi/Gujarati, 600MB) for users in linguistically diverse markets.
- API: `embed(text) -> Vec<f32>`, `embed_batch(&[&str]) -> Vec<Vec<f32>>`.

**`nexus_vecdb`**
- Thin wrapper over `sqlite-vec`. Stores embeddings for filenames, file content excerpts, and OCR'd text.
- API: `upsert(id, vector, metadata)`, `search(query_vec, top_k, filter) -> Vec<Hit>`.

**`nexus_dedup`**
- Pass 1: exact (hash + size) — 100% confidence.
- Pass 2: sequential copies (`(1)`, `- Copy`, `_v2`) — 85%.
- Pass 3: cross-extension same-name — 70%.
- Pass 4: perceptual similarity for images via **MobileCLIP** embeddings + cosine ≥ 0.92 — 60–80%.
- Pass 5 (new): audio fingerprint via Chromaprint for duplicate music tracks — 80%.

**`nexus_ocr`**
- **PaddleOCR PP-OCRv4 mobile** as ONNX — ~10MB, handles English + Latin + Devanagari.
- Tesseract as fallback for rare scripts (lazy-loaded).
- Triggered when a user opens an image/PDF, or when the agent decides to index it for search.
- OCR'd text feeds into both vec DB and knowledge graph.

**`nexus_vision`**
- **MobileCLIP-S0** (~50MB) for image semantic embedding.
- Used by dedup (visual similarity), search (text-to-image), and the agent (e.g., "all screenshots of receipts").

**`nexus_kg`** — Knowledge Graph
- Schema (SQLite tables):
  - `entities(id, type, name, embedding)` — types: `person`, `project`, `topic`, `date`, `place`, `file`, `folder`, `device`, `app`.
  - `edges(src_id, dst_id, relation, weight, created_at)` — relations: `mentions`, `belongs_to`, `derived_from`, `accessed_with`, `co_occurs_with`, `references`.
  - `observations(id, entity_id, text, source_file_id, ts)` — raw facts the agent extracts.
- Population: as files are classified/OCR'd, an LLM extraction pass pulls named entities, dates, projects, people. Quotas: max 100 LLM calls/day for graph building; rest by deterministic patterns.
- Queries: shortest-path, neighborhood, "what does the user care about lately" (recency-weighted PageRank).

**`nexus_vault`**
- Files the user explicitly marks "sensitive."
- Encryption: **AES-256-GCM**, per-file random nonce, key derived via **Argon2id** from user passphrase + hardware keystore-stored salt.
- Vault contents are excluded from indexing unless user unlocks for the session.

**`nexus_agent`** — Autonomous Engine
- Loop: `observe → propose → (gate) → act → log → learn`.
- Decision policy: `Plan { actions: Vec<Action>, justification: String, confidence: f32, reversible: bool }`.
- Gates:
  - **Trust level 0 (default):** Surface proposal as suggestion. No autonomous action.
  - **Trust level 1:** Auto-apply only `confidence > 0.95` AND `reversible == true` AND user has approved ≥ 50 similar actions.
  - **Trust level 2:** Auto-apply any reversible plan with `confidence > 0.85`. User opted in via Settings.
- Every action goes through `nexus_history` WAL.

**`nexus_history`**
- Write-ahead log of every mutation (move, rename, delete-to-trash, vault encrypt, KG insert).
- Append-only SQLite table + on-disk JSONL for auditability.
- 30-day retention minimum, configurable up to "forever."

**`nexus_scheduler`**
- Schedules background jobs: incremental rescan, embedding catch-up, KG rebuilds, model warm-up.
- On Android: bridges to WorkManager. On iOS: BGTaskScheduler. On desktop: tokio cron.

### 5.3 Error Handling

- One top-level `NexusError` enum in `nexus_proto`.
- `thiserror` for definition, `anyhow` only at binary boundaries.
- UniFFI surface returns `Result<T, NexusError>` — no panics across FFI.

### 5.4 Testing Strategy

- **Unit tests** in every crate, > 80% coverage on `classifier`, `dedup`, `vault`, `agent`.
- **Golden tests** in `tooling/fixtures/`: synthetic file trees, expected classifications.
- **Property tests** with `proptest` for `dedup` and `kg` (e.g., dedup is idempotent; KG is acyclic for `derived_from`).
- **Benchmarks** with `criterion` for scan, classify, embed, search. Regress > 10% → CI fails.
- **No real PII in fixtures.** Ever.

---

## 6. ANDROID APP — `android/`

### 6.1 Stack

- **Kotlin 2.x** + **Jetpack Compose** + **Material 3 Expressive**
- **Hilt** for DI
- **Coil 3** for image loading
- **kotlinx.coroutines** + **Flow** for async
- **DataStore (Proto)** for user preferences
- **WorkManager** for background jobs
- **Min SDK 29 (Android 10)** — gives us scoped storage + granular media perms without legacy paths
- **Target SDK** = latest stable

### 6.2 Permissions

- `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO` (Android 13+)
- `READ_EXTERNAL_STORAGE` (Android 10–12 compat)
- `MANAGE_EXTERNAL_STORAGE` — requested **only** when user wants full document organization (clear in-app explainer first; many users will be fine with media-only)
- `POST_NOTIFICATIONS` for background-job updates
- **Never** `INTERNET` in the release manifest. (Models are downloaded by a separate, optional installer flow that briefly enables it via a manifest merge for the "model-fetcher" flavor — or, simpler, models are sideloaded once and the app stays internet-free.)

### 6.3 UI Surface (port and improve from Filex AI v3)

Screens to ship in Phase 1 (Android MVP):
1. **Onboarding** — 4 swipeable cards: privacy promise, scan demo, agent trust explainer, model picker.
2. **Permissions** — incremental: media first, full storage on user pull.
3. **Home** — storage ring, "ask anything" chat input pinned at top, agent suggestions, recent activity, categories.
4. **Scan** — animated, per-category progress, confetti on done.
5. **Suggestions / AI Organize** — review-and-approve with confidence badges, bulk actions, "Undo last batch" always one tap away.
6. **Chat with Files** — full-screen LLM chat, tool calls visible, citations link to files.
7. **Search** — hybrid (keyword + semantic), filters, sort, file detail bottom sheet.
8. **Duplicates** — groups with visual previews for images, keep-best heuristics.
9. **Vault** — list of encrypted items, unlock with biometric or passphrase.
10. **Knowledge Graph** — interactive force-directed view; tap node to see related files.
11. **History** — every action, every undo, export as JSON/CSV/PDF.
12. **Settings** — model picker, trust level slider, theme, accessibility, danger zone.
13. **Analytics** — size distribution, growth trends, top-N largest, "what's hoarding space."

### 6.4 Design Language

- **Material 3 Expressive** — embrace large rounded shapes, varied corner radii, springy motion.
- **Dynamic color** on Android 12+ — wallpaper-derived seed.
- **Default seed:** deep indigo `#3D3DDB` (knowledge graph vibe), with **electric cyan** `#00E5FF` accent for AI actions. Override with dynamic color when available.
- **Type:** Inter for body, JetBrains Mono for paths.
- **Motion:** spring-based; 250ms standard, 400ms emphasized. Respect `prefers-reduced-motion`.
- **Haptics** on every meaningful action (approve, undo, complete).
- **Empty states** are illustrated, not stock-photo'd. Use the same illustration system across screens.

---

## 7. iOS APP — `ios/` (Phase 5)

- **SwiftUI** + **Swift Concurrency**
- Reuse `nexus_core` via UniFFI Swift bindings.
- Equivalent screens to Android, adapted to iOS HIG.
- Photos framework + `UIDocumentPickerViewController` instead of MediaStore.
- Models: same GGUF / ONNX, run via the same `llama.cpp` / `onnxruntime` (both have iOS support).

---

## 8. DESKTOP — `desktop/` (Phase 6)

- **Tauri 2.x** shell + a Compose Multiplatform Desktop OR Svelte frontend (decide at Phase 6 kickoff based on Phase 5 learnings).
- Targets: macOS 13+, Windows 11, Ubuntu 22.04+.
- Full filesystem access (with user consent dialogs).
- "Watch folder" mode: Nexus runs as a tray app and auto-organizes Downloads.

---

## 9. AI SUBSYSTEM DEEP DIVE

### 9.1 Model Inventory

| Slot | Default | Alt | Size | Purpose |
|---|---|---|---|---|
| Classifier (small) | DistilBERT-tiny ONNX | — | 25MB | Low-confidence file routing |
| Embeddings | all-MiniLM-L6-v2 | bge-m3 | 90MB / 600MB | Semantic search, KG |
| LLM (default) | Gemma 3 1B Q4_K_M | Phi-3.5 mini Q4 | ~800MB | Chat, agent, KG extraction |
| LLM (premium) | Gemma 3 4B Q4_K_M | Qwen 2.5 3B | ~2.5GB | Better quality on 6GB+ devices |
| Vision | MobileCLIP-S0 ONNX | OpenCLIP ViT-B/32 | 50MB | Image semantics, dedup |
| OCR | PaddleOCR PP-OCRv4 mobile | Tesseract 5 | 10MB | Text from images/PDFs |

Models live in `models/` with a `manifest.json` listing URL, SHA-256, size, and license. App fetches on first run (one-time, user-initiated). After fetch, models are stored in app-private storage; `INTERNET` is not used again.

### 9.2 AI Memory / Context System

- **Short-term memory:** last 20 user messages + agent actions in a rolling buffer (in-process).
- **Long-term memory:** facts the user explicitly teaches ("I file invoices under Finance/2025") + facts the agent learns from approved actions, stored in `nexus_kg` as `observation` rows.
- **Retrieval:** before every chat turn or agent decision, retrieve top-K relevant observations via embedding similarity + KG neighborhood.
- **Forgetting:** observations decay in weight if contradicted or unused for 90 days. User can wipe memory in Settings.

### 9.3 "Chat with Files"

- LLM with tool calls. Tools available:
  - `search_files(query, filters)` → top-N files
  - `read_file(file_id, max_chars)` → text content
  - `list_folder(path)` → entries
  - `get_file_metadata(file_id)` → size, date, EXIF
  - `propose_action(action)` → queues an action for user approval
- All tool calls are visible in the chat UI ("Searching for invoices…") so the model never feels like a black box.
- Cite every claim: every assertion in the answer links to the file IDs it came from.

---

## 10. KNOWLEDGE GRAPH UX

- Default view: a list of "topics the app has noticed about you" (extracted entities).
- Tap a topic → see the subgraph + all files touching it.
- "Why are these connected?" tooltip on every edge — must show the source observation.
- Privacy switch: pause KG building entirely. Wipe KG. Export KG as JSON.

---

## 11. ENCRYPTED VAULT UX

- Drag any file → "Move to Vault" action.
- First time: prompt to set a passphrase. Store derived key in Android Keystore / iOS Keychain.
- Unlock: biometric (preferred) or passphrase.
- Locked items appear as blurred thumbnails with a lock icon; metadata is hidden too (no filename leak).
- Self-destruct: optional "wipe vault after N failed attempts" setting.

---

## 12. AUTONOMOUS AGENT — TRUST MODEL

This is the killer feature. Get it right or users won't trust the app.

### 12.1 The Three Trust Levels

| Level | Default? | Behavior |
|---|---|---|
| **L0 — Observer** | Yes (first 14 days) | Only suggests. User approves every action. |
| **L1 — Assistant** | Earned after 50 approvals with ≥ 90% approval rate | Auto-applies actions with confidence > 0.95 AND reversible. Notifies user with one-tap undo. |
| **L2 — Autopilot** | User opt-in only, never default | Auto-applies any reversible action > 0.85. Daily digest of what was done. |

### 12.2 Safety Invariants

- The agent **never deletes data.** "Delete" means "move to Trash" (separate folder, 30-day retention).
- The agent **never touches files in protected paths** (DCIM/Camera by default, plus user blocklist).
- The agent **never acts on vault contents.**
- The agent **never acts during a low-battery state** (< 20%) or while the device is in active use (foreground app != Nexus and user hasn't been idle 60s).
- Every action is logged with `justification`, `confidence`, `model_version`, `timestamp`.

### 12.3 Background Monitoring

- WorkManager job every 6 hours: incremental scan of changes, embedding catch-up, KG updates.
- Push a notification only when the agent finds something meaningful (e.g., "47 new screenshots ready to file — review or auto-apply?").
- Never notify more than once per day unless user grants "active" notification permission.

---

## 13. FEATURE LIST (Complete — all must ship)

Group A — Foundations (Phase 1)
- Native file scanning (MediaStore + filesystem)
- Rule-based + ML classification (40+ extensions, 80+ folder patterns)
- File move, rename, mkdir with WAL-backed undo
- 4-pass duplicate detection (+ visual + audio passes)
- Search with filters, sort, batch actions
- Theme + accessibility complete
- Onboarding, permissions, settings

Group B — AI Core (Phase 2)
- On-device LLM (Gemma 3 1B/4B + Phi-3.5 alternate)
- On-device embeddings (MiniLM + optional bge-m3)
- Semantic search (hybrid keyword + vector)
- Chat with files (tool-using LLM)
- AI memory / context system

Group C — Intelligence (Phase 3)
- Knowledge graph (entities, edges, observations)
- Autonomous agent (trust levels, suggestions, auto-apply)
- Predictive organization (learns user habits)
- Scheduled actions (cron-like rules)
- Recommendation engine ("you might want to file these together")

Group D — Specialized (Phase 4)
- OCR (PaddleOCR + Tesseract fallback)
- Vision-based dedup (MobileCLIP)
- Audio fingerprint dedup (Chromaprint)
- Encrypted vault (AES-256-GCM)
- Knowledge graph visualization
- Background monitoring
- Automated cleanup (Trash management, old downloads)
- Enterprise compliance mode (locked-down settings, audit export, FIPS-compatible crypto path)

Group E — Future / Don't ship until requested
- iOS port (Phase 5)
- Desktop port (Phase 6)
- Multi-language UI (Hindi, Gujarati, Spanish, Mandarin first)
- Plugin/extension API for power users

---

## 14. PHASES & MILESTONES

Each phase ends with a demo-able build and a tagged release.

### Phase 0 — Foundation (Week 1–2)
- Workspace + CI (lint, test, build for Android arm64).
- `nexus_proto` types, `NexusError`, common traits.
- `nexus_scanner` + `nexus_classifier` (rule-based only), CLI test harness.
- UniFFI scaffolding, "hello from Rust" call from Android.
- **Exit criteria:** Android app shows a list of real device files classified by the Rust core.

### Phase 1 — Android MVP (Week 3–6)
- All Group A features.
- Onboarding, permissions, home, scan, suggestions, search, duplicates, history, settings.
- Material 3 Expressive theming.
- Accessibility audit pass.
- **Exit criteria:** A user can install, scan, review, approve, organize, and undo — entirely offline. APK < 30MB without models.

### Phase 2 — AI Core (Week 7–10)
- `nexus_llm`, `nexus_embeddings`, `nexus_vecdb`.
- Model downloader + manifest.
- Chat with Files UI.
- Semantic search.
- AI memory storage.
- **Exit criteria:** User can chat with their files; semantic search returns relevant results in < 200ms p95.

### Phase 3 — Intelligence (Week 11–14)
- `nexus_kg`, `nexus_agent`, `nexus_scheduler`.
- Knowledge graph UI.
- Trust-level slider + auto-apply for L1.
- Background WorkManager jobs.
- **Exit criteria:** Agent earns L1 trust on a test device, performs 10 auto-organizations with 100% reversibility.

### Phase 4 — Specialized (Week 15–18)
- `nexus_ocr`, `nexus_vision`, `nexus_vault`.
- Audio dedup.
- Vault UI + biometric unlock.
- Compliance mode.
- **Exit criteria:** OCR works on a noisy receipt; vault round-trip survives reboot + uninstall+reinstall (with backup).

### Phase 5 — iOS Port (Week 19–24)
- SwiftUI app, UniFFI Swift bindings.
- Feature parity with Android Phase 1 + 2 minimum.

### Phase 6 — Desktop (Week 25–30)
- Tauri shell, Compose Multiplatform OR Svelte UI.
- Tray app + watch-folder mode.

### Ongoing
- Bug fixes, perf, accessibility, docs.
- Localization once user base demands it.

---

## 15. QUALITY BAR

Every PR must pass:
1. `cargo fmt --check`, `cargo clippy -- -D warnings`
2. `cargo test --workspace`
3. `cargo bench` — no regression > 10% on tracked benches
4. Android: `./gradlew lint test`, no new warnings
5. APK size check (size budget per phase, breaking budget = blocker)
6. Manual smoke test on a real device (or emulator with > 4GB RAM allocated)
7. Accessibility scan (TalkBack on, large font, dark mode)
8. License + dependency audit (`cargo deny check`)

### Documentation
- Every public function in `nexus_core` has a doc comment.
- `README.md` at repo root: 5-minute build instructions.
- `ARCHITECTURE.md`: this document, kept in sync.
- `CONTRIBUTING.md`: contributor flow, code style.
- `SECURITY.md`: threat model, responsible disclosure.

---

## 16. CLAUDE CODE AGENT INSTRUCTIONS

These tell Claude Code how to work on this codebase. The lean root `CLAUDE.md` imports this section; treat it as the agent operating manual.

### 16.1 First-Run Setup
When Claude Code starts a session on this repo, in order:
1. Read root `CLAUDE.md` (loaded automatically).
2. Read this PRD via the @import in `CLAUDE.md` — but only the sections relevant to the task at hand. Don't burn context on the whole thing every turn.
3. Read `.claude/memory/decisions.md` for prior architecture decisions (ADRs).
4. Read `.claude/plans/active-plan.md` if one exists — that's the current in-flight work.
5. Read `CHANGELOG.md` for what shipped last.
6. Run `cargo check --workspace` to confirm the toolchain works.

### 16.2 The Spec → Plan → Execute Workflow
Use Plan Mode (Shift+Tab in Claude Code) for any non-trivial change. The flow:
1. **Spec.** Write `docs/specs/YYYY-MM-DD-<slug>.md` describing what we're building and why. Cheap to change; changing code later is not.
2. **Review.** Stop. Read the spec. Challenge assumptions. Ask "what about X?".
3. **Plan.** Convert spec to an ordered list of tasks. Each task names exact file paths, the functions/types being added or changed, and the verification command.
4. **Review the plan.** Last cheap chance to catch ordering bugs, missed cases, unnecessary steps.
5. **Execute.** Dispatch fresh subagents per task (see §16.4). Each implements, tests, commits.
6. **Verify.** A reviewer subagent checks each task against the spec.

For trivial changes (one file, < 50 lines, obvious), skip the spec — but still produce a plan inline before editing.

### 16.3 Context Hygiene
- **`/clear` between unrelated tasks.** Don't bleed scanner work into vault work.
- **`/compact` at ~70% context usage.** The compact policy lives in this file (§16.7).
- **Delegate to subagents for research.** Use a researcher subagent to explore the codebase; the main thread gets the summary, not the noise.
- **Worktrees for parallel work.** Use `git worktree add` for independent feature branches so multiple Claude Code sessions don't collide.

### 16.4 Subagent Roster
Defined in `.claude/agents/`. Pick the right one — don't make the main thread do specialist work.
- **`rust-implementer`** — Rust core crates (`nexus_*`). Owns implementation + unit tests. Uses Opus 4.7.
- **`android-implementer`** — Kotlin + Compose UI. Owns Android shell + UniFFI consumer code. Uses Opus 4.7.
- **`qa-engineer`** — Reviews diffs, runs the quality bar (§15), reports green/red. Uses Sonnet.
- **`researcher`** — Read-only exploration of unfamiliar code, libraries, error messages. Returns summary, not edits. Uses Sonnet.
- **`reviewer`** — Reads the diff against the original spec and flags drift, missing tests, or invariant violations. Uses Opus 4.7.

### 16.5 When to Ask the Human (don't auto-decide these)
- The change requires breaking a public API of `nexus_core`.
- The change would violate any non-negotiable in §2.
- You'd need to add a network call.
- You'd need a new permission.
- You'd need a new model (size > 100MB).
- You're about to write more than ~500 lines without a green test.
- Execution has diverged from the approved plan by more than one task.

### 16.6 Conventions
- Branch names: `phase-N/feat-thing` or `phase-N/fix-bug`. Use `git worktree` for parallel work.
- Commits: Conventional Commits (`feat(scanner): …`, `fix(agent): …`).
- PRs reference the phase + section of this doc + the spec file.
- No `unsafe` in Rust unless wrapped in a documented `// SAFETY:` block with justification.
- No `runBlocking` on the Android main thread.
- No force-unwraps in Swift.
- Append every architecture decision to `.claude/memory/decisions.md` (ADR-style: date, context, decision, consequences).

### 16.7 /compact Policy
When `/compact` runs, the summary must preserve:
- All API changes and their rationale
- Error messages encountered and their solutions
- The list of modified files this session
- The current spec slug and which tasks are done vs in-flight
Brief everything else.

### 16.8 What Done Looks Like
A feature is done when:
- Tests pass and cover the happy path + at least one failure mode.
- It works offline (airplane mode for the whole test).
- It works on a 4GB-RAM device without OOM.
- The UI passes accessibility scan.
- The action is reversible (if it mutates anything).
- An entry was added to `CHANGELOG.md`.
- The decision (if any architectural) was appended to `.claude/memory/decisions.md`.

---

## 17. APPENDIX — LESSONS PORTED FROM FILEX AI v3

Use these as proven references, then improve:

- **Extension → category map**: the lists in the legacy `ai-classifier.ts` are solid; port and expand.
- **Folder-pattern map**: 60+ patterns (Receipts, Career, Legal, …) — port directly.
- **Name cleaning rules**: camelCase split, version-suffix strip, smart capitalize — keep.
- **4-pass dedup**: exact → sequential → cross-ext → similar — keep, add visual + audio passes.
- **Confidence-band UI**: green ≥ 90, amber 70–89, red < 70 — keep.
- **Storage ring chart**: SVG donut with dynamic color (amber at 75%, red at 90%) — port.
- **Confetti on scan completion**: keep, make it haptic too.

What to drop:
- Next.js / Capacitor / Zustand / localStorage — all gone.
- Browser demo mode — replace with a "sample library" toggle that loads synthetic files into a test scope.
- WebAssembly LLM — replace with native `llama.cpp`.

---

## 18. NORTH STAR USER STORIES

Use these to sanity-check every decision.

**Story 1 — Priya, college student, Pixel 6a, 128GB full.**
She opens Nexus Files. After onboarding (60s), she taps Scan. 50,000 files in 28s. Suggestions screen: "Move 1,247 screenshots to Images/Screenshots, 89 receipts to Documents/Finance, found 4.2GB of duplicates." She approves all. Undo button stays visible for 24h. Three weeks later, the app silently files her new screenshots without asking — because she granted L1 trust after 50 perfect suggestions.

**Story 2 — Arun, freelance lawyer, privacy-paranoid.**
He installs from F-Droid, denies INTERNET via the OS firewall, sideloads the Gemma model. He moves all client contracts into the Vault. He types "show me everything from the Mehta case" — Nexus surfaces 23 files across PDFs, scans (OCR'd), and audio recordings (transcribed). No data ever touched a server. He exports a JSON audit log for compliance.

**Story 3 — Sara, photographer, 256GB of RAWs.**
She asks: "Find duplicates of my Goa trip photos." The vision dedup finds 312 near-duplicates across formats. She keeps the highest-resolution one in each group. 8GB freed. The Knowledge Graph shows her a "Goa trip" cluster with all related files — RAWs, edits, an Apple Notes export, a flight PDF.

---

## 19. WHAT THIS DOCUMENT IS NOT

- **Not a contract.** Improve it as you learn. PR changes back here.
- **Not a feature wish list.** Everything in §13 must ship. Anything else needs human approval.
- **Not a UI spec.** Build the screens described in §6.3, but make them better than the legacy app. The references are floor, not ceiling.

---

**End of build prompt. Now go build Nexus Files.**
