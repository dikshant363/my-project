# Security Policy

## Threat Model

Nexus Files is a local-only app. It never sends data to a server. The primary threats are:

| Threat | Mitigation |
|--------|-----------|
| Other apps reading scanned file metadata | All index data (SQLite, embeddings, KG) lives in app-private storage (`getFilesDir()`). |
| Vault contents exposed | AES-256-GCM, per-file nonce, key via Argon2id + Android Keystore-stored salt. |
| Accidental data loss from agent actions | Every mutation goes through `nexus_history` WAL; 30-day undo window. |
| Supply-chain attack via model download | SHA-256 checksum verification on every model file in `models/manifest.json`. |
| Dependency with known CVE | `cargo deny check` in CI rejects any crate with an active security advisory. |
| Memory safety bugs in Rust → exploitable | `cargo clippy -D warnings` + no `unsafe` without `// SAFETY:` justification. |

## What We Don't Protect Against

- Physical access to an unlocked device (use full-disk encryption + screen lock at the OS level).
- A malicious app with `MANAGE_EXTERNAL_STORAGE` permission reading files before Nexus Files moves them to the vault.
- Side-channel attacks on the Argon2id key derivation.

## Reporting a Vulnerability

**Do not open a public GitHub issue for security vulnerabilities.**

Email: security@nexusfiles.app (set up when the project has a domain)

Until then, open a [GitHub Security Advisory](https://docs.github.com/en/code-security/security-advisories/working-with-repository-security-advisories/creating-a-repository-security-advisory) on this repo (private by default).

Include:
1. Description of the vulnerability.
2. Steps to reproduce.
3. Impact assessment (what an attacker could achieve).
4. Suggested fix, if you have one.

We aim to acknowledge within 48 hours and ship a fix within 14 days for critical issues.

## Supported Versions

Only the latest release is supported. We don't backport security fixes to older tags.
