// SPDX-License-Identifier: MIT
//! `nexus_vault` — Encrypted vault for Nexus Files.
//!
//! Provides AES-256-GCM per-file encryption with Argon2id key derivation.
//!
//! ## Key design decisions (Phase 4a autoplan review)
//!
//! * **Envelope encryption** (decision #23): the Android Keystore holds a wrapping
//!   key for biometric unlock; Kotlin passes the plaintext DEK to Rust over FFI.
//!   Rust handles all AES-GCM operations directly. The passphrase path is fully
//!   self-contained in Rust via Argon2id.
//! * **Passphrase is mandatory** (decision #2): hardware Keystore keys are not
//!   backed up on device wipe; the Argon2id passphrase is the only recovery path.
//! * **original_path is encrypted** (decision #28): the path itself can reveal
//!   sensitive metadata; it is AES-GCM encrypted with the same DEK as the content.
//! * **Passphrase bytes are zeroized** (decision #29): passphrase and DEK are
//!   wiped from memory immediately after use.
//! * **VaultSeal entries are not time-pruned** (decision #33): `nexus_history`
//!   excludes `VaultSeal` from the 30-day pruner to prevent orphaned blobs.
//! * **cleanup_vault_tmp** (decision #27): plaintext temp files are swept on startup
//!   and must be excluded from Android backup.

use std::path::{Path, PathBuf};

use aes_gcm::{
    aead::{Aead, AeadCore, KeyInit, OsRng},
    Aes256Gcm, Nonce,
};
use zeroize::Zeroize;

use nexus_proto::NexusError;

// ---------------------------------------------------------------------------
// Public types
// ---------------------------------------------------------------------------

/// Metadata record for a sealed file.
///
/// The `original_path` field is populated on `seal` but left empty in `list`
/// responses to avoid leaking path metadata without authentication.
#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct VaultItem {
    /// Unique vault item identifier (UUID v4).
    pub id: String,
    /// Original file path. Empty string when returned from `list_vault_items`.
    pub original_path: String,
    /// User-assigned tags.
    pub tags: Vec<String>,
    /// Unix epoch milliseconds when the item was sealed.
    pub created_at: i64,
}

// ---------------------------------------------------------------------------
// VaultDb
// ---------------------------------------------------------------------------

/// SQLite-backed index of sealed vault items.
pub struct VaultDb {
    conn: rusqlite::Connection,
}

impl VaultDb {
    /// Open (or create) a vault database at `path`.
    ///
    /// Pass `Path::new(":memory:")` for an in-memory database (useful in tests).
    pub fn open(path: &Path) -> Result<Self, NexusError> {
        let conn = if path.to_str() == Some(":memory:") {
            rusqlite::Connection::open_in_memory()
                .map_err(|e| NexusError::VaultDbError(e.to_string()))?
        } else {
            rusqlite::Connection::open(path).map_err(|e| NexusError::VaultDbError(e.to_string()))?
        };

        conn.execute_batch(
            "CREATE TABLE IF NOT EXISTS vault_items (
                id                 TEXT PRIMARY KEY,
                original_path_enc  BLOB NOT NULL,   -- AES-GCM ciphertext of the original path
                path_nonce         BLOB NOT NULL,   -- 12-byte nonce for path encryption
                blob_path          TEXT NOT NULL,   -- absolute path to the .enc content file
                nonce              BLOB NOT NULL,   -- 12-byte nonce for content encryption
                salt               BLOB NOT NULL,   -- 16-byte Argon2id salt
                created_at         INTEGER NOT NULL,
                tags_json          TEXT NOT NULL DEFAULT '[]'
            );",
        )
        .map_err(|e| NexusError::VaultDbError(e.to_string()))?;

        Ok(Self { conn })
    }
}

// ---------------------------------------------------------------------------
// Crypto helpers
// ---------------------------------------------------------------------------

/// Derive a 32-byte DEK from `passphrase` + `salt` using Argon2id.
///
/// Parameters: 64 MiB memory, 3 iterations, 1 lane — tuned for mobile devices.
fn derive_dek(passphrase: &[u8], salt: &[u8]) -> Result<[u8; 32], NexusError> {
    use argon2::{Algorithm, Argon2, Params, Version};

    let params = Params::new(64 * 1024, 3, 1, Some(32))
        .map_err(|e| NexusError::VaultCryptoFailed(e.to_string()))?;
    let argon2 = Argon2::new(Algorithm::Argon2id, Version::V0x13, params);

    let mut dek = [0u8; 32];
    argon2
        .hash_password_into(passphrase, salt, &mut dek)
        .map_err(|e| NexusError::VaultCryptoFailed(e.to_string()))?;
    Ok(dek)
}

/// Encrypt `plaintext` with AES-256-GCM. Returns `(ciphertext, nonce_bytes)`.
fn aes_encrypt(dek: &[u8; 32], plaintext: &[u8]) -> Result<(Vec<u8>, Vec<u8>), NexusError> {
    let cipher =
        Aes256Gcm::new_from_slice(dek).map_err(|e| NexusError::VaultCryptoFailed(e.to_string()))?;
    let nonce = Aes256Gcm::generate_nonce(&mut OsRng);
    let ciphertext = cipher
        .encrypt(&nonce, plaintext)
        .map_err(|e| NexusError::VaultCryptoFailed(e.to_string()))?;
    Ok((ciphertext, nonce.to_vec()))
}

/// Decrypt `ciphertext` with AES-256-GCM + `nonce_bytes`.
fn aes_decrypt(
    dek: &[u8; 32],
    ciphertext: &[u8],
    nonce_bytes: &[u8],
) -> Result<Vec<u8>, NexusError> {
    let cipher =
        Aes256Gcm::new_from_slice(dek).map_err(|e| NexusError::VaultCryptoFailed(e.to_string()))?;
    let nonce = Nonce::from_slice(nonce_bytes);
    cipher
        .decrypt(nonce, ciphertext)
        .map_err(|_| NexusError::VaultDecryptionFailed)
}

/// Generate `n` random bytes via `OsRng`.
fn random_bytes<const N: usize>() -> [u8; N] {
    use aes_gcm::aead::rand_core::RngCore;
    let mut buf = [0u8; N];
    OsRng.fill_bytes(&mut buf);
    buf
}

/// Current Unix time in milliseconds.
fn now_ms() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

// ---------------------------------------------------------------------------
// Public API
// ---------------------------------------------------------------------------

/// Encrypt a file and move it into the vault.
///
/// 1. Reads the plaintext file at `path`.
/// 2. Derives DEK = Argon2id(`passphrase`, random 16-byte salt).
/// 3. Encrypts content and original path separately with AES-256-GCM.
/// 4. Writes encrypted blob to `vault_dir/<uuid>.enc`.
/// 5. Removes the original plaintext file.
/// 6. Records a `VaultSeal` entry in the history WAL (if `history_db_path` is not
///    `":memory:"`).
///
/// `passphrase` bytes are zeroized on return (decision #29).
pub fn seal_file(
    path: &Path,
    passphrase: &mut Vec<u8>,
    vault_dir: &Path,
    db_path: &Path,
    history_db_path: &Path,
) -> Result<VaultItem, NexusError> {
    // 1. Generate random salt
    let salt = random_bytes::<16>();

    // 2. Derive DEK
    let mut dek = derive_dek(passphrase, &salt)?;
    passphrase.zeroize(); // decision #29

    // 3. Read plaintext file
    let plaintext = std::fs::read(path).map_err(NexusError::Io)?;

    // 4. Encrypt file content
    let (ciphertext, nonce) = aes_encrypt(&dek, &plaintext)?;

    // 5. Encrypt original path (decision #28)
    let path_str = path.to_string_lossy().into_owned();
    let (enc_path, path_nonce) = aes_encrypt(&dek, path_str.as_bytes())?;

    dek.zeroize(); // decision #29

    // 6. Write .enc blob
    let item_id = uuid::Uuid::new_v4().to_string();
    std::fs::create_dir_all(vault_dir).map_err(NexusError::Io)?;
    let blob_path = vault_dir.join(format!("{item_id}.enc"));
    std::fs::write(&blob_path, &ciphertext).map_err(NexusError::Io)?;

    // 7. Insert metadata into VaultDb
    let db = VaultDb::open(db_path)?;
    let ts = now_ms();
    db.conn
        .execute(
            "INSERT INTO vault_items
                (id, original_path_enc, path_nonce, blob_path, nonce, salt, created_at, tags_json)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)",
            rusqlite::params![
                item_id,
                enc_path,
                path_nonce,
                blob_path.to_str().unwrap_or_default(),
                nonce,
                salt.to_vec(),
                ts,
                "[]",
            ],
        )
        .map_err(|e| NexusError::VaultDbError(e.to_string()))?;

    // 8. Remove original file
    std::fs::remove_file(path).map_err(NexusError::Io)?;

    // 9. Record VaultSeal in history WAL (best-effort; skip for in-memory DBs)
    if history_db_path.to_str() != Some(":memory:") {
        if let Ok(hist_db) = nexus_history::HistoryDb::open(history_db_path) {
            let _ = hist_db.record(nexus_history::HistoryEntry {
                action_id: String::new(),
                action_type: nexus_history::ActionType::VaultSeal,
                src_path: path_str.clone(),
                dst_path: Some(blob_path.to_string_lossy().into_owned()),
                timestamp_ms: ts,
                undone: false,
                metadata: Some(item_id.clone()),
            });
        }
    }

    Ok(VaultItem {
        id: item_id,
        original_path: path_str,
        tags: Vec::new(),
        created_at: ts,
    })
}

/// Decrypt a vault item to a temporary file.
///
/// Returns the path to the decrypted temp file.
/// The caller is responsible for deleting the temp file when done.
///
/// `passphrase` bytes are zeroized on return (decision #29).
pub fn unseal_file(
    item_id: &str,
    passphrase: &mut Vec<u8>,
    db_path: &Path,
    tmp_dir: &Path,
) -> Result<String, NexusError> {
    let db = VaultDb::open(db_path)?;

    // Look up item
    let (enc_path_bytes, path_nonce, blob_path, nonce, salt): (
        Vec<u8>,
        Vec<u8>,
        String,
        Vec<u8>,
        Vec<u8>,
    ) = db
        .conn
        .query_row(
            "SELECT original_path_enc, path_nonce, blob_path, nonce, salt
             FROM vault_items WHERE id = ?1",
            rusqlite::params![item_id],
            |row| {
                Ok((
                    row.get(0)?,
                    row.get(1)?,
                    row.get(2)?,
                    row.get(3)?,
                    row.get(4)?,
                ))
            },
        )
        .map_err(|e| match e {
            rusqlite::Error::QueryReturnedNoRows => {
                NexusError::VaultItemNotFound(item_id.to_string())
            }
            other => NexusError::VaultDbError(other.to_string()),
        })?;

    // Derive DEK
    let mut dek = derive_dek(passphrase, &salt)?;
    passphrase.zeroize(); // decision #29

    // Decrypt content
    let ciphertext = std::fs::read(&blob_path).map_err(NexusError::Io)?;
    let plaintext = aes_decrypt(&dek, &ciphertext, &nonce)?;

    // Decrypt original path to get the filename
    let path_bytes = aes_decrypt(&dek, &enc_path_bytes, &path_nonce)?;
    dek.zeroize(); // decision #29

    let original_path = String::from_utf8(path_bytes).map_err(|_| {
        NexusError::VaultCryptoFailed("path decryption produced invalid UTF-8".to_string())
    })?;

    let filename = PathBuf::from(&original_path)
        .file_name()
        .map(|n| n.to_string_lossy().into_owned())
        .unwrap_or_else(|| format!("{item_id}.bin"));

    // Write to tmp dir
    std::fs::create_dir_all(tmp_dir).map_err(NexusError::Io)?;
    let tmp_path = tmp_dir.join(&filename);
    std::fs::write(&tmp_path, &plaintext).map_err(NexusError::Io)?;

    Ok(tmp_path.to_string_lossy().into_owned())
}

/// List all vault items. The `original_path` field is left empty for privacy
/// (path is only returned when unsealing with the correct passphrase).
pub fn list_vault_items(db_path: &Path) -> Result<Vec<VaultItem>, NexusError> {
    // Return empty vec if DB doesn't exist yet (first launch)
    if !db_path.exists() && db_path.to_str() != Some(":memory:") {
        return Ok(Vec::new());
    }

    let db = VaultDb::open(db_path)?;
    let mut stmt = db
        .conn
        .prepare("SELECT id, created_at, tags_json FROM vault_items ORDER BY created_at DESC")
        .map_err(|e| NexusError::VaultDbError(e.to_string()))?;

    let rows = stmt
        .query_map([], |row| {
            Ok((
                row.get::<_, String>(0)?,
                row.get::<_, i64>(1)?,
                row.get::<_, String>(2)?,
            ))
        })
        .map_err(|e| NexusError::VaultDbError(e.to_string()))?;

    let mut items = Vec::new();
    for row in rows {
        let (id, created_at, tags_json) =
            row.map_err(|e| NexusError::VaultDbError(e.to_string()))?;
        let tags: Vec<String> = serde_json::from_str(&tags_json).unwrap_or_default();
        items.push(VaultItem {
            id,
            original_path: String::new(), // hidden until unseal
            tags,
            created_at,
        });
    }

    Ok(items)
}

/// Permanently delete a vault item and its encrypted blob.
pub fn delete_vault_item(item_id: &str, db_path: &Path) -> Result<(), NexusError> {
    let db = VaultDb::open(db_path)?;

    // Get blob path first so we can delete the file
    let blob_path: String = db
        .conn
        .query_row(
            "SELECT blob_path FROM vault_items WHERE id = ?1",
            rusqlite::params![item_id],
            |row| row.get(0),
        )
        .map_err(|e| match e {
            rusqlite::Error::QueryReturnedNoRows => {
                NexusError::VaultItemNotFound(item_id.to_string())
            }
            other => NexusError::VaultDbError(other.to_string()),
        })?;

    // Best-effort: remove the .enc file
    let _ = std::fs::remove_file(&blob_path);

    // Remove DB record
    db.conn
        .execute(
            "DELETE FROM vault_items WHERE id = ?1",
            rusqlite::params![item_id],
        )
        .map_err(|e| NexusError::VaultDbError(e.to_string()))?;

    Ok(())
}

/// Delete all files in the vault temp directory. Best-effort — no errors returned.
///
/// Should be called at app startup to clean up any plaintext temp files that
/// survived a crash (decision #27). Must be excluded from Android backup.
pub fn cleanup_vault_tmp(tmp_dir: &Path) {
    if !tmp_dir.exists() {
        return;
    }
    if let Ok(entries) = std::fs::read_dir(tmp_dir) {
        for entry in entries.flatten() {
            let _ = std::fs::remove_file(entry.path());
        }
    }
}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::Path;

    fn in_memory_history() -> &'static Path {
        Path::new(":memory:")
    }

    // 1. seal + unseal round-trip with correct passphrase
    #[test]
    fn seal_unseal_round_trip() {
        let tmp = tempfile::tempdir().unwrap();
        let file = tmp.path().join("secret.txt");
        std::fs::write(&file, b"my secret data").unwrap();

        let vault_dir = tmp.path().join("vault");
        let db_path = tmp.path().join("vault.db");
        let tmp_dir = tmp.path().join("vault_tmp");

        let mut pass = b"correct-horse-battery-staple".to_vec();
        let item = seal_file(&file, &mut pass, &vault_dir, &db_path, in_memory_history()).unwrap();

        assert!(!file.exists(), "original must be removed after seal");
        assert!(!item.id.is_empty());

        let mut pass2 = b"correct-horse-battery-staple".to_vec();
        let out_path = unseal_file(&item.id, &mut pass2, &db_path, &tmp_dir).unwrap();

        let data = std::fs::read(&out_path).unwrap();
        assert_eq!(data, b"my secret data");
    }

    // 2. unseal with wrong passphrase returns VaultDecryptionFailed
    #[test]
    fn unseal_wrong_passphrase_returns_decryption_failed() {
        let tmp = tempfile::tempdir().unwrap();
        let file = tmp.path().join("secret.txt");
        std::fs::write(&file, b"some content").unwrap();

        let vault_dir = tmp.path().join("vault");
        let db_path = tmp.path().join("vault.db");
        let tmp_dir = tmp.path().join("vault_tmp");

        let mut pass = b"correct-passphrase".to_vec();
        let item = seal_file(&file, &mut pass, &vault_dir, &db_path, in_memory_history()).unwrap();

        let mut wrong = b"wrong-passphrase".to_vec();
        let err = unseal_file(&item.id, &mut wrong, &db_path, &tmp_dir).unwrap_err();
        assert!(
            matches!(err, NexusError::VaultDecryptionFailed),
            "expected VaultDecryptionFailed, got: {err:?}"
        );
    }

    // 3. list_vault_items returns empty vec for nonexistent DB
    #[test]
    fn list_items_nonexistent_db_returns_empty() {
        let tmp = tempfile::tempdir().unwrap();
        let db_path = tmp.path().join("nonexistent.db");
        let items = list_vault_items(&db_path).unwrap();
        assert!(items.is_empty());
    }

    // 4. sealed file is removed from original location
    #[test]
    fn sealed_file_removed_from_original_location() {
        let tmp = tempfile::tempdir().unwrap();
        let file = tmp.path().join("to_seal.txt");
        std::fs::write(&file, b"content").unwrap();

        let vault_dir = tmp.path().join("vault");
        let db_path = tmp.path().join("vault.db");

        let mut pass = b"passphrase".to_vec();
        seal_file(&file, &mut pass, &vault_dir, &db_path, in_memory_history()).unwrap();

        assert!(
            !file.exists(),
            "sealed file must be removed from its original location"
        );
    }

    // 5. delete_vault_item removes item from DB and blob from disk
    #[test]
    fn delete_removes_item_and_blob() {
        let tmp = tempfile::tempdir().unwrap();
        let file = tmp.path().join("to_delete.txt");
        std::fs::write(&file, b"content").unwrap();

        let vault_dir = tmp.path().join("vault");
        let db_path = tmp.path().join("vault.db");

        let mut pass = b"passphrase".to_vec();
        let item = seal_file(&file, &mut pass, &vault_dir, &db_path, in_memory_history()).unwrap();

        let blob_path = vault_dir.join(format!("{}.enc", item.id));
        assert!(blob_path.exists(), "blob must exist after seal");

        delete_vault_item(&item.id, &db_path).unwrap();

        let items = list_vault_items(&db_path).unwrap();
        assert!(items.is_empty(), "item must be gone from DB after delete");
        assert!(!blob_path.exists(), "blob must be removed after delete");
    }

    // 6. Nonce uniqueness: two seals of the same content produce different nonces
    #[test]
    fn two_seals_have_different_nonces() {
        let tmp = tempfile::tempdir().unwrap();

        let f1 = tmp.path().join("a.txt");
        let f2 = tmp.path().join("b.txt");
        std::fs::write(&f1, b"same content").unwrap();
        std::fs::write(&f2, b"same content").unwrap();

        let vault_dir = tmp.path().join("vault");
        let db_path = tmp.path().join("vault.db");

        let mut p1 = b"pass".to_vec();
        seal_file(&f1, &mut p1, &vault_dir, &db_path, in_memory_history()).unwrap();
        let mut p2 = b"pass".to_vec();
        seal_file(&f2, &mut p2, &vault_dir, &db_path, in_memory_history()).unwrap();

        // Query nonces directly from DB
        let db = VaultDb::open(&db_path).unwrap();
        let nonces: Vec<Vec<u8>> = db
            .conn
            .prepare("SELECT nonce FROM vault_items")
            .unwrap()
            .query_map([], |row| row.get(0))
            .unwrap()
            .flatten()
            .collect();

        assert_eq!(nonces.len(), 2, "expected exactly 2 items");
        assert_ne!(nonces[0], nonces[1], "each seal must use a unique nonce");
    }

    // 7. unseal of nonexistent item_id returns VaultItemNotFound
    #[test]
    fn unseal_nonexistent_item_returns_not_found() {
        let tmp = tempfile::tempdir().unwrap();
        let db_path = tmp.path().join("vault.db");
        // Create DB but don't insert anything
        VaultDb::open(&db_path).unwrap();

        let mut pass = b"pass".to_vec();
        let tmp_dir = tmp.path().join("tmp");
        let err = unseal_file("no-such-id", &mut pass, &db_path, &tmp_dir).unwrap_err();
        assert!(
            matches!(err, NexusError::VaultItemNotFound(_)),
            "expected VaultItemNotFound, got: {err:?}"
        );
    }

    // 8. cleanup_vault_tmp removes all temp files
    #[test]
    fn cleanup_removes_temp_files() {
        let tmp = tempfile::tempdir().unwrap();
        let tmp_dir = tmp.path().join("vault_tmp");
        std::fs::create_dir_all(&tmp_dir).unwrap();
        std::fs::write(tmp_dir.join("a.txt"), b"plaintext").unwrap();
        std::fs::write(tmp_dir.join("b.txt"), b"plaintext").unwrap();

        cleanup_vault_tmp(&tmp_dir);

        let remaining: Vec<_> = std::fs::read_dir(&tmp_dir).unwrap().flatten().collect();
        assert!(remaining.is_empty(), "cleanup must remove all temp files");
    }
}
