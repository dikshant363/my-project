# Contributing to Nexus Files

Thank you for contributing. This document is short — most decisions live in `docs/PRD.md`.

## Principles

1. **Offline only.** No network call may be added to any crate without explicit human approval (see CLAUDE.md "When to Ask Me").
2. **Privacy by default.** Never log, store, or transmit file content, embeddings, or LLM outputs outside app-private storage.
3. **Every destructive op is reversible.** Move, rename, delete — all must go through `nexus_history` WAL.

## Branching

```
phase-N/feat-<slug>   — new feature for phase N
phase-N/fix-<slug>    — bug fix for phase N
```

## Commits

[Conventional Commits](https://www.conventionalcommits.org/):

```
feat(scanner): add media-store walker for Android 13+
fix(classifier): handle empty filename without panic
refactor(agent): extract trust-gate into separate module
test(dedup): add proptest for idempotency invariant
docs(readme): add cargo-ndk install step
```

## Workflow

1. Create a spec in `docs/specs/YYYY-MM-DD-<slug>.md` for non-trivial work.
2. Get spec reviewed (open a draft PR or ask in the issue).
3. Implement. Rust changes → dispatch `rust-implementer` subagent. Android → `android-implementer`.
4. Run the full quality bar (see below).
5. Open a PR referencing the spec file and the PRD section.
6. `reviewer` subagent checks the diff against the spec. `qa-engineer` subagent checks the quality bar.

## Quality bar (must be green to merge)

```bash
cargo fmt --check
cargo clippy --workspace -- -D warnings
cargo test --workspace
cargo deny check
cd android && ./gradlew :app:lint :app:test
```

Manual checks:
- Works in airplane mode end-to-end.
- Runs on a 4GB-RAM device/emulator without OOM.
- TalkBack labels present on all actionable elements.
- Dark mode renders correctly.

## Rust conventions

- No `unsafe` without a `// SAFETY:` comment explaining why it's sound.
- No `unwrap()` / `expect()` outside `#[cfg(test)]` blocks.
- Traits live in `nexus_proto`. Implementations stay in their own crate.
- Append architectural decisions to `.claude/memory/decisions.md` (ADR format).

## Android conventions

- No `runBlocking` on the main thread.
- No `!!` force unwraps.
- All file I/O goes through the Rust core via UniFFI — don't bypass it from Kotlin.
- Every touch target ≥ 48dp. Contrast ≥ 4.5:1.
