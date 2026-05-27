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

## 2026-05-27 — Phase 4a: Vault envelope encryption + separate visual dedup surface
**Context:** (1) Android Keystore keys are non-exportable, making the original spec's "Rust calls HKDF(Keystore key)" approach unimplementable. (2) Visual dedup requires a `VisionModel` dependency that the existing `find_duplicates()` signature didn't support. (3) `VaultSeal` WAL entries needed prune protection.
**Decision:** (1) Envelope encryption: Kotlin wraps a random DEK via the Keystore for biometric path; Rust uses Argon2id to derive the DEK for passphrase path. Both paths co-exist. (2) `find_duplicates_visual(files, &dyn VisionModel)` is a separate function from `find_duplicates()` — model-free separation for testability. (3) `prune_old()` now skips `VaultSeal` entries to prevent orphaned `.enc` blobs. (4) INTERNET permission removed from release manifest; debug overlay adds it back for dev builds.
**Consequences:** Vault passphrase path fully implemented and tested. Biometric path requires Android Keystore wrap/unwrap flow in Kotlin (not yet wired; VaultViewModel holds passphrase in session memory). Visual dedup is independently testable with a mock VisionModel. WAL integrity maintained across 30-day pruning window.
**Revisit when:** Biometric/Keystore DEK wrap is fully implemented in VaultKeyManager; at that point `sessionPassphrase` can be replaced with a Keystore-backed session key handle.

---

## 2026-05-21 — Android app toolchain requires JDK 17 daemon even on JDK 25 host
**Context:** The host machine has JDK 25. AGP 8.7 + Kotlin 2.1.21's bundled IntelliJ platform cannot parse JDK 25 version strings (`JavaVersion.parse` throws `IllegalArgumentException: 25.0.2`), crashing even during `.kts` build script compilation.
**Decision:** Pin `org.gradle.java.home` in `gradle.properties` to the Homebrew JDK 17 installation. Disable KSP K2 mode (`ksp.useKSP2=false`) to avoid a separate `KSTypeArgument.type should not have been null` bug in KSP 2.x + Hilt on Kotlin 2.1.x.
**Consequences:** Developers need JDK 17 installed alongside the host JDK. CI must also install `openjdk@17` before running `./gradlew`. The `org.gradle.java.home` path is Homebrew-specific; CI should use an absolute path or `JAVA_HOME` override.
**Revisit when:** AGP/Kotlin update ships an IntelliJ platform that handles JDK 25+ version strings. Likely AGP 9.x or Kotlin 2.3+.

## 2026-05-21 — HomeViewModel injects a CoroutineDispatcher for testability
**Context:** `viewModelScope` uses `Dispatchers.Main.immediate` which doesn't integrate cleanly with `StandardTestDispatcher` in unit tests running without Robolectric. `Environment.getExternalStorageDirectory()` also throws `RuntimeException: Stub!` in JVM unit tests.
**Decision:** `HomeViewModel` accepts a `@MainDispatcher CoroutineDispatcher` (defaulting to `Dispatchers.Main`) and a `root: String` parameter on `scan()` (defaulting to `Environment.getExternalStorageDirectory().absolutePath`). Tests inject `StandardTestDispatcher(testScheduler)` and pass a fake root path.
**Consequences:** Slightly more constructor parameters; Hilt requires a `@MainDispatcher` qualifier binding. Tests are deterministic without Robolectric or `Dispatchers.setMain`. Scan always routes I/O through the repository (no direct FS access in the ViewModel).
**Revisit when:** Switching to Robolectric for instrumented unit tests or introducing a test rule that handles `Dispatchers.Main` uniformly.

---

## 2026-05-21 — UniFFI 0.28 is MPL-2.0; treat it as a build tool, not a library dep
**Context:** cargo deny check flagged UniFFI (all sub-crates) as MPL-2.0, which conflicts with the MIT-only dependency policy. The PRD says "MIT licensed, open source from day one."
**Decision:** Allow MPL-2.0 in deny.toml specifically for UniFFI. The MPL-2.0 requires sharing modifications to MPL-2.0 source files themselves; it does not infect nexus_core or any of our crates (file-level copyleft). All Nexus Files Rust source remains MIT.
**Consequences:** Cargo deny passes. Anyone forking the project must be aware that uniffi is MPL-2.0 and any modifications to it must be shared. The nexus_core compiled output (the `.so`/`.dylib`) is MIT-licensed code that happens to be linked with MPL-2.0 tooling — legally equivalent to using clang or GCC.
**Revisit when:** UniFFI relicenses to Apache-2.0/MIT (there is an open discussion), or we switch to proc-macro-only UniFFI which eliminates the build-dep entirely.

## 2026-05-21 — `Guard` enum on `FolderPattern` for category-aware pattern gating
**Context:** Naive pattern application (run all patterns against all files) caused category regression: `.mp4` files in a "vacation" folder were reclassified from Videos → Images; `.xlsx` files named "budget" were reclassified from Spreadsheets → Finance.
**Decision:** Added a `Guard` enum (`Always | OnlyIfCategory([...]) | SkipIfCategory([...])`) to each `FolderPattern`. Extension-matched categories (Images, Videos, Audio, Code, etc.) are protected from name-based document semantic overrides unless explicitly gated. Only document-like categories (Documents, Other, Downloads) are eligible for Finance/Career/Legal semantic upgrades.
**Consequences:** Classification accuracy improves significantly. The extension map has higher authority than name patterns, which matches user expectations. The guard system adds ~30 LoC but makes the classifier's behavior predictable and testable.
**Revisit when:** AI-based classification replaces rule-based, making guards irrelevant.

## 2026-05-21 — UniFFI 0.28 `dictionary` structs must be user-defined, not scaffolding-generated
**Context:** UniFFI 0.28's `include_scaffolding!` macro generates `#[::uniffi::udl_derive(Record)] struct ClassifiedFile { ... }` in the OUT_DIR file. The `udl_derive(Record)` attribute macro CONSUMES the struct definition and emits only FFI impls, leaving the struct undefined.
**Decision:** Define `ClassifiedFile` as a plain Rust struct in `nexus_core/src/lib.rs` before the `include_scaffolding!` call. The scaffolding's struct definition is then consumed by the macro as expected, and our definition is visible everywhere.
**Consequences:** Slight boilerplate duplication (struct defined in both UDL and lib.rs), but this is the correct UniFFI 0.28 pattern. Moving to UniFFI proc-macros (`#[derive(uniffi::Record)]`) in a future task would eliminate the UDL entirely.
**Revisit when:** Migrating to UniFFI 0.29+ proc-macro API.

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
