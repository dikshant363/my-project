# Spec: Phase 2 — AI Core

**Date:** 2026-05-21
**Phase:** 2
**PRD ref:** §14 (Phase 2 — AI Core, Week 7–10)
**Status:** Approved, in-flight

---

## What and Why

Phase 1 delivered keyword search and rule-based classification. Phase 2 adds the on-device AI
stack that powers semantic understanding, natural-language file search, and conversational
interaction with the file index — all without a network call.

**Exit criterion:** User can chat with their files; semantic search returns relevant results
in < 200ms p95.

---

## Scope

### In scope

- `crates/nexus_embeddings` — `EmbeddingModel` wrapping ort/ONNX Runtime with all-MiniLM-L6-v2
- `crates/nexus_vecdb` — brute-force cosine-similarity vector store (SQLite BLOB, pure Rust)
- `crates/nexus_llm` — `LlamaModelManager` wrapping llama-cpp-2 with Gemma-3 chat template,
  60-second idle unload, `LlamaSampler` API (llama-cpp-2 v0.1.146)
- `nexus_core` UDL extensions: `embed_and_index`, `semantic_search`, `hybrid_search`,
  `chat_with_files`, `get_model_status`; new dictionaries: `ChatMessage`, `ChatResponse`,
  `ModelStatus`
- `models/manifest.json` — model catalogue with URLs, sizes, SHA-256 placeholders
- Android: `ModelRepository`, `ModelSetupScreen`, `ModelSetupViewModel` (A1)
- Android: `ChatScreen`, `ChatViewModel`, semantic search upgrade in `SearchViewModel` (A2)
- GitHub Actions CI: add `cmake` install step for `llama-cpp-2` C++ compilation
- INTERNET permission in `AndroidManifest.xml` for one-time model download

### Out of scope (Phase 3+)

- Knowledge graph entity extraction (Phase 3)
- Autonomous agent / trust levels (Phase 3)
- OCR, vision dedup, audio fingerprint (Phase 4)
- Background WorkManager AI jobs (Phase 3)

---

## Acceptance Criteria

1. `cargo fmt --check`, `cargo clippy --workspace -D warnings`, `cargo test --workspace` — clean
2. `cargo deny check` — no violations
3. Android lint 0 errors, all unit tests green
4. `nexus_embeddings::EmbeddingModel::load` returns `Err` for a missing model file
5. `nexus_vecdb::VecDb::search` returns the nearest vector by cosine similarity
6. `nexus_llm::LlamaSession::load` returns `Err(ModelNotLoaded)` for a missing GGUF
7. `nexus_core::embed_and_index([])` returns `Ok(0)` without touching the filesystem
8. `nexus_core::hybrid_search` falls back to keyword results when no vec DB is present
9. `ChatViewModel` starts in `ModelNotReady` state when LLM is not downloaded
10. `SearchViewModel` calls `hybridSearch` when embeddings are present, keyword fallback otherwise

---

## Key Design Decisions

- **ort ndarray version mismatch:** ort 2.0.0-rc.12 requires ndarray 0.17; workspace dep
  pinned to 0.17 and `nexus_embeddings` explicitly enables `features = ["ndarray"]`.
- **VecDb brute-force instead of sqlite-vec extension:** Loading a native SQLite extension at
  runtime complicates Android JNI deployment. At ≤50k × 384-dim, brute-force cosine
  (`~15ms ARM64`) is well under the 200ms p95 budget. sqlite-vec can be adopted in Phase 3.
- **llama-cpp-2 feature gate:** `nexus_llm/Cargo.toml` gates the C++ build behind
  `features = ["llm"]` (default on). Machines without cmake can build with
  `--no-default-features`. CI installs cmake via apt.
- **Synchronous LLM chat (no streaming):** UniFFI 0.28 async callbacks require a custom
  runtime setup; streaming UX is deferred to Phase 3. Phase 2 returns the full response
  string from `chat_with_files`, blocking on the IO dispatcher.
- **INTERNET permission scope:** Added to `AndroidManifest.xml` solely for the
  `DownloadManager`-backed model download. Commented with a PRD reference. Production
  deployments that sideload models can remove it post-install.
