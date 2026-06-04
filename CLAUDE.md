# Nexus Files — Claude Code Memory

You are working on **Nexus Files**: a fully offline, AI-native file organizer. Android first → iOS → desktop. Rust shared core + native UIs. MIT licensed, no monetization, no telemetry, no cloud.

## Read These (in order, every session)
- @docs/PRD.md — full product spec, architecture, phases, quality bar
- @.claude/memory/decisions.md — prior architecture decisions (ADRs)
- @.claude/plans/active-plan.md — current in-flight work (if it exists)

## Non-Negotiables (violating any = build-breaking bug)
- **LOCAL ONLY.** Zero network calls after install. No telemetry, ever.
- **No monetization.** No ads, no IAP, no billing permission.
- **Every destructive op is reversible.** WAL-backed undo, 30-day minimum.
- **Offline AI is not optional.** llama.cpp + onnxruntime, on-device.
- **MIT licensed, open source from day one.**
- See PRD §2 for the full list.

## Priority Order (use to break ties)
1. File organization accuracy
2. AI quality
3. UI polish
4. Performance
5. Offline support
6. Reliability
7. Cross-platform
8. Open source health
9. Virality
10. Monetization (never)

## Workflow
1. **Spec first.** For non-trivial work, write `docs/specs/YYYY-MM-DD-<slug>.md` describing what and why.
2. **Plan Mode (Shift+Tab).** Convert spec into ordered tasks with exact file paths and verification commands.
3. **Review the plan.** Last cheap chance to catch issues.
4. **Dispatch subagents.** See `.claude/agents/` — pick the specialist, don't make the main thread do everything.
5. **Verify.** `qa-engineer` subagent runs the quality bar from PRD §15.

## Context Hygiene
- `/clear` between unrelated tasks.
- `/compact` at ~70% context. Compact policy is in PRD §16.7.
- Use `git worktree` for parallel feature branches.

## When to Ask Me (do not auto-decide)
- Breaking public API of `nexus_core`
- Adding a network call or new permission
- New model > 100MB
- Diverging from the approved plan by more than one task
- Anything that would violate the non-negotiables

## Conventions
- Conventional Commits. Branches: `phase-N/feat-thing`.
- No `unsafe` in Rust without a `// SAFETY:` block.
- No `runBlocking` on Android main thread.
- Append architecture decisions to `.claude/memory/decisions.md` (ADR format).

## Toolchain
- `cargo check --workspace` — confirm core builds
- `cargo test --workspace` — Rust tests
- `./gradlew :app:test :app:lint` — Android tests + lint
- `cargo bench` — Criterion benchmarks (no >10% regression)
- `cargo deny check` — license + advisory audit

## Done = Shipped
- Tests cover happy path + one failure mode
- Works in airplane mode end-to-end
- Works on 4GB-RAM device without OOM
- Accessibility scan passes
- Reversible (if mutating)
- CHANGELOG.md updated
- ADR appended if architectural

Everything else: see `docs/PRD.md`.

## graphify

This project has a knowledge graph at graphify-out/ with god nodes, community structure, and cross-file relationships.

Rules:
- For codebase questions, first run `graphify query "<question>"` when graphify-out/graph.json exists. Use `graphify path "<A>" "<B>"` for relationships and `graphify explain "<concept>"` for focused concepts. These return a scoped subgraph, usually much smaller than GRAPH_REPORT.md or raw grep output.
- If graphify-out/wiki/index.md exists, use it for broad navigation instead of raw source browsing.
- Read graphify-out/GRAPH_REPORT.md only for broad architecture review or when query/path/explain do not surface enough context.
- After modifying code, run `graphify update .` to keep the graph current (AST-only, no API cost).
