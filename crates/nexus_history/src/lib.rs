// SPDX-License-Identifier: MIT
//! `nexus_history` — WAL-backed action history and undo for Nexus Files.
//!
//! All state is stored in an SQLite database (file or in-memory).
//! No network I/O is performed. All destructive operations are reversible
//! for at least 30 days via [`HistoryDb::prune_old`].

use nexus_proto::NexusError;
use rusqlite::params;

// ---------------------------------------------------------------------------
// Types
// ---------------------------------------------------------------------------

/// The kind of file-system action that was performed.
#[derive(Debug, Clone, PartialEq, Eq, serde::Serialize, serde::Deserialize)]
pub enum ActionType {
    Move,
    Rename,
    Trash,
    Mkdir,
    /// File moved into the encrypted vault. `metadata` field holds the vault item ID.
    VaultSeal,
    /// File unsealed from vault to a temp location for viewing.
    VaultUnseal,
}

impl std::fmt::Display for ActionType {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            ActionType::Move => write!(f, "Move"),
            ActionType::Rename => write!(f, "Rename"),
            ActionType::Trash => write!(f, "Trash"),
            ActionType::Mkdir => write!(f, "Mkdir"),
            ActionType::VaultSeal => write!(f, "VaultSeal"),
            ActionType::VaultUnseal => write!(f, "VaultUnseal"),
        }
    }
}

impl std::str::FromStr for ActionType {
    type Err = String;

    fn from_str(s: &str) -> Result<Self, Self::Err> {
        match s {
            "Move" => Ok(ActionType::Move),
            "Rename" => Ok(ActionType::Rename),
            "Trash" => Ok(ActionType::Trash),
            "Mkdir" => Ok(ActionType::Mkdir),
            "VaultSeal" => Ok(ActionType::VaultSeal),
            "VaultUnseal" => Ok(ActionType::VaultUnseal),
            other => Err(format!("unknown action type: {other}")),
        }
    }
}

/// A single recorded file-system action.
#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct HistoryEntry {
    /// UUID v4 identifier for this action.
    pub action_id: String,
    pub action_type: ActionType,
    pub src_path: String,
    pub dst_path: Option<String>,
    /// Unix epoch milliseconds.
    pub timestamp_ms: i64,
    /// Whether this action has been undone.
    pub undone: bool,
    /// Optional metadata — stores vault item ID for VaultSeal/VaultUnseal entries.
    pub metadata: Option<String>,
}

// ---------------------------------------------------------------------------
// HistoryDb
// ---------------------------------------------------------------------------

/// SQLite-backed store for action history.
pub struct HistoryDb {
    conn: rusqlite::Connection,
}

impl HistoryDb {
    /// Open (or create) a history database.
    ///
    /// Pass `Path::new(":memory:")` to use a transient in-memory database —
    /// useful for tests and ephemeral sessions.
    pub fn open(path: &std::path::Path) -> Result<Self, NexusError> {
        let conn = if path.to_str() == Some(":memory:") {
            rusqlite::Connection::open_in_memory()
                .map_err(|e| NexusError::HistoryDbError(e.to_string()))?
        } else {
            rusqlite::Connection::open(path)
                .map_err(|e| NexusError::HistoryDbError(e.to_string()))?
        };

        conn.execute_batch(
            "CREATE TABLE IF NOT EXISTS history (
                action_id    TEXT PRIMARY KEY,
                action_type  TEXT NOT NULL,
                src_path     TEXT NOT NULL,
                dst_path     TEXT,
                timestamp_ms INTEGER NOT NULL,
                undone       INTEGER NOT NULL DEFAULT 0,
                metadata     TEXT
            );
            CREATE INDEX IF NOT EXISTS idx_timestamp ON history(timestamp_ms);",
        )
        .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;

        Ok(Self { conn })
    }

    /// Record a file-system action.
    ///
    /// If `entry.action_id` is empty a fresh UUID v4 is generated.
    /// Returns the `action_id` used for the insertion.
    pub fn record(&self, mut entry: HistoryEntry) -> Result<String, NexusError> {
        if entry.action_id.is_empty() {
            entry.action_id = uuid::Uuid::new_v4().to_string();
        }

        self.conn
            .execute(
                "INSERT INTO history
                    (action_id, action_type, src_path, dst_path, timestamp_ms, undone, metadata)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)",
                params![
                    entry.action_id,
                    entry.action_type.to_string(),
                    entry.src_path,
                    entry.dst_path,
                    entry.timestamp_ms,
                    entry.undone as i64,
                    entry.metadata,
                ],
            )
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;

        Ok(entry.action_id)
    }

    /// Mark an action as undone and return it.
    ///
    /// Returns [`NexusError::ActionNotFound`] if `action_id` does not exist,
    /// and [`NexusError::UndoFailed`] if the action was already undone.
    pub fn undo(&self, action_id: &str) -> Result<HistoryEntry, NexusError> {
        let entry: HistoryEntry = self
            .conn
            .query_row(
                "SELECT action_id, action_type, src_path, dst_path, timestamp_ms, undone, metadata
                 FROM history WHERE action_id = ?1",
                params![action_id],
                row_to_entry,
            )
            .map_err(|e| match e {
                rusqlite::Error::QueryReturnedNoRows => {
                    NexusError::ActionNotFound(action_id.to_string())
                }
                other => NexusError::HistoryDbError(other.to_string()),
            })?;

        if entry.undone {
            return Err(NexusError::UndoFailed("already undone".to_string()));
        }

        self.conn
            .execute(
                "UPDATE history SET undone = 1 WHERE action_id = ?1",
                params![action_id],
            )
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;

        Ok(HistoryEntry {
            undone: true,
            ..entry
        })
    }

    /// List history entries with `timestamp_ms >= since_ms`, newest first,
    /// up to `limit` entries.
    pub fn list(&self, since_ms: i64, limit: usize) -> Result<Vec<HistoryEntry>, NexusError> {
        let mut stmt = self
            .conn
            .prepare(
                "SELECT action_id, action_type, src_path, dst_path, timestamp_ms, undone, metadata
                 FROM history
                 WHERE timestamp_ms >= ?1
                 ORDER BY timestamp_ms DESC
                 LIMIT ?2",
            )
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;

        let rows = stmt
            .query_map(params![since_ms, limit as i64], row_to_entry)
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;

        let mut entries = Vec::new();
        for row in rows {
            entries.push(row.map_err(|e| NexusError::HistoryDbError(e.to_string()))?);
        }
        Ok(entries)
    }

    /// Delete history entries older than 30 days.
    ///
    /// `VaultSeal` entries are intentionally excluded from pruning: deleting them
    /// would orphan the encrypted blobs they reference (decision #33).
    ///
    /// Returns the number of rows deleted.
    pub fn prune_old(&self) -> Result<usize, NexusError> {
        let cutoff_ms = now_ms() - 30 * 24 * 60 * 60 * 1000_i64;
        let deleted = self
            .conn
            .execute(
                "DELETE FROM history WHERE timestamp_ms < ?1 AND action_type != 'VaultSeal'",
                params![cutoff_ms],
            )
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;
        Ok(deleted)
    }
}

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------

/// Current Unix time in milliseconds (non-negative, 0 on clock failure).
fn now_ms() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

/// Map a rusqlite row to a [`HistoryEntry`].
fn row_to_entry(row: &rusqlite::Row<'_>) -> rusqlite::Result<HistoryEntry> {
    let action_type_str: String = row.get(1)?;
    let action_type = action_type_str.parse::<ActionType>().map_err(|e| {
        rusqlite::Error::FromSqlConversionFailure(
            1,
            rusqlite::types::Type::Text,
            Box::new(ParseActionTypeError(e)),
        )
    })?;

    Ok(HistoryEntry {
        action_id: row.get(0)?,
        action_type,
        src_path: row.get(2)?,
        dst_path: row.get(3)?,
        timestamp_ms: row.get(4)?,
        undone: row.get::<_, i64>(5)? != 0,
        metadata: row.get(6)?,
    })
}

/// Wrapper so `String` can satisfy `std::error::Error` for rusqlite's
/// `FromSqlConversionFailure`.
#[derive(Debug)]
struct ParseActionTypeError(String);

impl std::fmt::Display for ParseActionTypeError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        write!(f, "{}", self.0)
    }
}

impl std::error::Error for ParseActionTypeError {}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::Path;

    fn in_memory_db() -> HistoryDb {
        HistoryDb::open(Path::new(":memory:")).expect("in-memory db must open")
    }

    fn make_entry(action_type: ActionType, src: &str, dst: Option<&str>) -> HistoryEntry {
        HistoryEntry {
            action_id: String::new(),
            action_type,
            src_path: src.to_string(),
            dst_path: dst.map(str::to_string),
            timestamp_ms: now_ms(),
            undone: false,
            metadata: None,
        }
    }

    // 1 -----------------------------------------------------------------------
    #[test]
    fn open_in_memory_succeeds() {
        assert!(HistoryDb::open(Path::new(":memory:")).is_ok());
    }

    // 2 -----------------------------------------------------------------------
    #[test]
    fn record_and_list_returns_entry() {
        let db = in_memory_db();
        let entry = make_entry(ActionType::Move, "/src/a.txt", Some("/dst/a.txt"));
        let id = db.record(entry.clone()).unwrap();

        let list = db.list(0, 10).unwrap();
        assert_eq!(list.len(), 1);
        let got = &list[0];
        assert_eq!(got.action_id, id);
        assert_eq!(got.action_type, ActionType::Move);
        assert_eq!(got.src_path, "/src/a.txt");
        assert_eq!(got.dst_path.as_deref(), Some("/dst/a.txt"));
        assert!(!got.undone);
    }

    // 3 -----------------------------------------------------------------------
    #[test]
    fn record_and_undo_marks_undone() {
        let db = in_memory_db();
        let id = db
            .record(make_entry(ActionType::Rename, "/a.txt", Some("/b.txt")))
            .unwrap();

        let undone_entry = db.undo(&id).unwrap();
        assert!(
            undone_entry.undone,
            "returned entry should be marked undone"
        );

        let list = db.list(0, 10).unwrap();
        assert_eq!(list.len(), 1);
        assert!(list[0].undone, "listed entry should be marked undone");
    }

    // 4 -----------------------------------------------------------------------
    #[test]
    fn undo_nonexistent_returns_error() {
        let db = in_memory_db();
        let err = db.undo("does-not-exist").unwrap_err();
        assert!(
            matches!(err, NexusError::ActionNotFound(_)),
            "expected ActionNotFound, got {err:?}"
        );
    }

    // 5 -----------------------------------------------------------------------
    #[test]
    fn undo_already_undone_returns_error() {
        let db = in_memory_db();
        let id = db
            .record(make_entry(ActionType::Trash, "/x.txt", None))
            .unwrap();
        db.undo(&id).unwrap();
        let err = db.undo(&id).unwrap_err();
        assert!(
            matches!(err, NexusError::UndoFailed(_)),
            "expected UndoFailed, got {err:?}"
        );
    }

    // 6 -----------------------------------------------------------------------
    #[test]
    fn prune_removes_old_entry() {
        let db = in_memory_db();
        // 31 days ago in milliseconds
        let old_ts = now_ms() - 31 * 24 * 60 * 60 * 1000_i64;
        let mut entry = make_entry(ActionType::Move, "/old.txt", None);
        entry.timestamp_ms = old_ts;
        db.record(entry).unwrap();

        let pruned = db.prune_old().unwrap();
        assert_eq!(pruned, 1, "one old entry should be pruned");

        let list = db.list(0, 10).unwrap();
        assert!(list.is_empty(), "list should be empty after pruning");
    }

    // 7 -----------------------------------------------------------------------
    #[test]
    fn prune_keeps_recent_entry() {
        let db = in_memory_db();
        db.record(make_entry(ActionType::Mkdir, "/newdir", None))
            .unwrap();

        let pruned = db.prune_old().unwrap();
        assert_eq!(pruned, 0, "no recent entries should be pruned");

        let list = db.list(0, 10).unwrap();
        assert_eq!(list.len(), 1, "recent entry must survive pruning");
    }

    // 8 -----------------------------------------------------------------------
    #[test]
    fn list_with_limit() {
        let db = in_memory_db();
        // Insert 5 entries with distinct, ascending timestamps so order is deterministic
        let base = now_ms();
        for i in 0..5_i64 {
            let mut e = make_entry(ActionType::Move, "/file.txt", None);
            e.timestamp_ms = base + i * 1000;
            db.record(e).unwrap();
        }

        let list = db.list(0, 3).unwrap();
        assert_eq!(list.len(), 3, "limit=3 must return exactly 3 entries");
        // ORDER BY timestamp_ms DESC: first element should be the most recent
        assert!(
            list[0].timestamp_ms >= list[1].timestamp_ms,
            "entries should be newest-first"
        );
    }

    // 9 -----------------------------------------------------------------------
    #[test]
    fn serde_round_trip() {
        let entry = HistoryEntry {
            action_id: "test-uuid".to_string(),
            action_type: ActionType::Trash,
            src_path: "/trash/me.txt".to_string(),
            dst_path: None,
            timestamp_ms: 1_700_000_000_000,
            undone: false,
            metadata: None,
        };

        let json = serde_json::to_string(&entry).unwrap();
        let decoded: HistoryEntry = serde_json::from_str(&json).unwrap();

        assert_eq!(decoded.action_id, entry.action_id);
        assert_eq!(decoded.action_type, entry.action_type);
        assert_eq!(decoded.src_path, entry.src_path);
        assert_eq!(decoded.dst_path, entry.dst_path);
        assert_eq!(decoded.timestamp_ms, entry.timestamp_ms);
        assert_eq!(decoded.undone, entry.undone);
    }

    // 10 — VaultSeal entries survive prune_old() ---------------------------------
    #[test]
    fn prune_keeps_vault_seal_entries() {
        let db = in_memory_db();
        // Old VaultSeal entry (31 days ago) — should NOT be pruned
        let old_ts = now_ms() - 31 * 24 * 60 * 60 * 1000_i64;
        let mut vault_entry = make_entry(ActionType::VaultSeal, "/secret.pdf", None);
        vault_entry.timestamp_ms = old_ts;
        vault_entry.metadata = Some("vault-item-uuid-123".to_string());
        db.record(vault_entry).unwrap();

        // Old regular entry (31 days ago) — should be pruned
        let mut old_move = make_entry(ActionType::Move, "/old.txt", Some("/new.txt"));
        old_move.timestamp_ms = old_ts;
        db.record(old_move).unwrap();

        let pruned = db.prune_old().unwrap();
        assert_eq!(pruned, 1, "only the Move entry should be pruned");

        let remaining = db.list(0, 10).unwrap();
        assert_eq!(remaining.len(), 1);
        assert_eq!(remaining[0].action_type, ActionType::VaultSeal);
        assert_eq!(
            remaining[0].metadata.as_deref(),
            Some("vault-item-uuid-123")
        );
    }

    // 11 (bonus) --------------------------------------------------------------
    #[test]
    fn action_ids_are_unique_uuids() {
        let db = in_memory_db();
        let id1 = db.record(make_entry(ActionType::Move, "/a", None)).unwrap();
        let id2 = db.record(make_entry(ActionType::Move, "/b", None)).unwrap();

        assert!(!id1.is_empty(), "action_id must not be empty");
        assert!(!id2.is_empty(), "action_id must not be empty");
        assert_ne!(id1, id2, "two records must have distinct action IDs");

        // Must be parseable as UUID v4
        uuid::Uuid::parse_str(&id1).expect("id1 must be a valid UUID");
        uuid::Uuid::parse_str(&id2).expect("id2 must be a valid UUID");
    }
}
