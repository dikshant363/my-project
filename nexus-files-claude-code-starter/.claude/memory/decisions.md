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
