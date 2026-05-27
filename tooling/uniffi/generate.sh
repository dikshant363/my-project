#!/usr/bin/env bash
# Generate Kotlin bindings from the UDL, then patch two things:
#
# 1. findLibraryName: uniffi-bindgen generates "uniffi_nexus_core" (prepends
#    "uniffi_" to the namespace) but our library is libnexus_core.so, so JNA
#    must load "nexus_core".
#
# 2. All symbol-name prefixes: with [lib] name = "nexus_core" the Rust code
#    exports uniffi_nexus_core_* (single prefix) but uniffi-bindgen generates
#    Kotlin that calls uniffi_uniffi_nexus_core_* (double prefix). Collapse the
#    double prefix to single.
set -euo pipefail

OUT="android/app/src/main/kotlin/com/nexusfiles/uniffi"

cargo run --bin uniffi-bindgen generate \
  crates/nexus_core/src/nexus.udl \
  --language kotlin \
  --out-dir "$OUT"

BINDING="$OUT/uniffi/nexus_core/nexus_core.kt"

# Patch 1: fix library name so JNA loads libnexus_core.so
sed -i '' 's/return "uniffi_nexus_core"/return "nexus_core"/' "$BINDING"

# Patch 2: collapse double-prefix to single-prefix for all FFI symbols
sed -i '' \
  's/uniffi_uniffi_nexus_core_/uniffi_nexus_core_/g' \
  "$BINDING"

echo "Bindings generated and patched: $BINDING"
grep 'return "' "$BINDING" | head -1
grep 'fn_func_apply_suggestion' "$BINDING" | head -1
grep 'checksum_func_apply_suggestion' "$BINDING" | head -1
