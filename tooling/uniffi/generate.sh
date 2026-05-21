#!/usr/bin/env bash
# Run after `cargo build -p nexus_core` to generate Kotlin bindings.
# Output goes to android/app/src/main/kotlin/com/nexusfiles/uniffi/
set -euo pipefail
cargo run --bin uniffi-bindgen generate \
  crates/nexus_core/src/nexus.udl \
  --language kotlin \
  --out-dir android/app/src/main/kotlin/com/nexusfiles/uniffi/
