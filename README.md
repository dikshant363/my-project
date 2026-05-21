# Nexus Files

> Your files, finally understood.

A fully offline, AI-native file organizer. Android first, then iOS, then desktop. Rust shared core, native UIs. MIT licensed. No cloud, no telemetry, no monetization — ever.

## Status

Phase 0 — Foundation (in progress). See `docs/PRD.md` for the full roadmap.

## Architecture

```
Android (Kotlin + Compose)
       │  UniFFI JNI bridge
       ▼
nexus_core  (Rust, cdylib)
  ├─ nexus_scanner    — filesystem walker
  ├─ nexus_classifier — rule-based + ML file classifier
  ├─ nexus_proto      — shared types & traits
  └─ nexus_core       — UniFFI surface
```

See `docs/PRD.md §4` for the full architecture diagram.

## Prerequisites

| Tool | Version | Install |
|------|---------|---------|
| Rust | stable (≥ 1.78) | `curl https://sh.rustup.rs -sSf \| sh` |
| cargo-ndk | ≥ 3.5 | `cargo install cargo-ndk` |
| cargo-deny | ≥ 0.16 | `cargo install cargo-deny` |
| Android SDK | API 35 | Android Studio or `sdkmanager` |
| JDK | 17 | `brew install openjdk@17` |
| Android NDK | r27 | via Android Studio SDK Manager |

Rust targets needed:
```bash
rustup target add aarch64-linux-android   # real devices
rustup target add x86_64-linux-android    # emulator
```

## Build (5 minutes)

### Rust core only

```bash
# Check everything compiles
cargo check --workspace

# Run all Rust tests
cargo test --workspace

# Smoke-test the classifier from the CLI
cargo run -p nexus_cli -- /path/to/test/folder --format table
```

### Android app

```bash
cd android

# First time: build Rust .so and generate UniFFI Kotlin bindings
../tooling/uniffi/generate.sh   # or let Gradle do it via preBuild

# Build debug APK
./gradlew :app:assembleDebug

# Run unit tests (no device needed)
./gradlew :app:test -x generateUniffiBindings -x cargoNdkBuild

# Lint
./gradlew :app:lint

# Install on connected device
./gradlew :app:installDebug
```

## Quality bar (must pass before any PR merges)

```bash
cargo fmt --check
cargo clippy --workspace -- -D warnings
cargo test --workspace
cargo deny check
./gradlew :app:lint :app:test   # from android/
```

## Conventions

- Branch: `phase-N/feat-thing` or `phase-N/fix-bug`
- Commits: [Conventional Commits](https://www.conventionalcommits.org/)
- No `unsafe` in Rust without `// SAFETY:` justification
- No `runBlocking` on the Android main thread
- No `INTERNET` permission in the release manifest

See `CONTRIBUTING.md` for the full contributor guide.

## License

MIT — see `LICENSE`.
