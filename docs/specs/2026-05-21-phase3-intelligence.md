# Spec: Phase 3 — Intelligence

**Date:** 2026-05-21
**Phase:** 3
**PRD ref:** §14 (Phase 3 — Intelligence, Week 11–14)
**Status:** Approved, in-flight

---

## What and Why

Phase 2 added on-device AI inference. Phase 3 activates the intelligence layer: a knowledge
graph that learns from file metadata, an autonomous agent with a three-level trust model, and
background WorkManager jobs that keep the index current.

**Exit criterion:** Agent earns L1 trust on a test device, performs 10 auto-organizations
with 100% reversibility.

---

## Scope

### In scope

- `crates/nexus_kg` — SQLite-backed knowledge graph (entities, edges, observations); deterministic entity extraction from file metadata
- `crates/nexus_agent` — trust model (L0/L1/L2), `TrustDb`, `derive_proposals`, `should_auto_apply`, safety gates
- `crates/nexus_scheduler` — schedule logic (`should_run`, battery check, `default_jobs`)
- `nexus_core` UDL extensions: `get_agent_proposals`, `auto_apply_proposals`, `get_trust_stats`, `record_approval_outcome`, `get_knowledge_graph`, `extract_knowledge_graph`, `wipe_knowledge_graph`, `export_knowledge_graph_json`; new dicts: `AgentProposal`, `TrustStats`, `KgData`, `KgEntity`, `KgEdge`
- Android: `UserPreferences` extended with `aiTrustLevel` + `kgBuildingPaused`; Settings AI section with trust-level selector and KG toggle
- Android: `SuggestionsViewModel` trust-level awareness
- Android: `IncrementalScanWorker` (HiltWorker, periodic 6h, battery-not-low constraint)
- Android: `KnowledgeGraphScreen` (list view, not force-directed)
- Android: Trust stats card on Home screen

### Out of scope (Phase 4+)

- LLM-based KG entity extraction (quota: max 100 calls/day — deferred to Phase 4)
- Force-directed KG visualization (Phase 4)
- OCR, vision dedup, audio fingerprint (Phase 4)
- Vault (Phase 4)

---

## Acceptance Criteria

1. `nexus_agent::TrustStats::compute_level(50, 0.95)` returns `L1`
2. `nexus_agent::should_auto_apply` returns `false` for L0, `true` for L1 at confidence > 0.95
3. `nexus_scheduler::should_run` respects interval, disabled flag, and battery < 20%
4. `nexus_kg::extract_from_files` creates folder + topic entities with edges
5. `nexus_core::auto_apply_proposals` returns empty for L0 trust
6. `nexus_core::get_trust_stats` returns L1 after 50 recorded approvals at ≥ 90% rate
7. Android: trust level saved to DataStore and reflected in Settings UI
8. Android: IncrementalScanWorker returns `Result.success()` in unit test
9. Android: KnowledgeGraphScreen shows entities from an empty graph as empty state
10. `cargo test --workspace` passes; Android lint + tests pass

---

## Key Design Decisions

- **Deterministic KG extraction (no LLM):** Phase 3 uses filename/path patterns only for entity extraction. LLM extraction deferred to Phase 4 to stay within the 100 calls/day quota.
- **KG list view (not force-directed):** A full graph visualization with physics is deferred to Phase 4. Phase 3 ships a simple `LazyColumn` list of entities, which satisfies the exit criteria.
- **TrustDb is a separate SQLite DB** from the history WAL to avoid schema coupling. Both live in app-private storage.
- **L2 trust is user opt-in only** — the Settings slider allows selecting L2, but the app never defaults to it and always requires explicit user action.
- **Agent safety gate always applied**, even at L2: never touches `DCIM/Camera`, `.thumbnails`, `Android/data`, `Android/obb`.
