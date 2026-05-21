// SPDX-License-Identifier: MIT
//! `nexus_kg` — SQLite-backed knowledge graph for Nexus Files.
//!
//! Entities, directed edges, and free-text observations are stored locally.
//! No network I/O is performed. The `extract_from_files` function derives
//! graph data from already-classified files using deterministic rules only
//! (no LLM required).

use nexus_proto::NexusError;
use rusqlite::params;
use std::path::Path;

// ---------------------------------------------------------------------------
// Types
// ---------------------------------------------------------------------------

/// A node in the knowledge graph.
#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct KgEntity {
    /// UUID v4 identifier (or a stable deterministic key like `"file::/path"`).
    pub id: String,
    /// Entity kind: `"file"` | `"folder"` | `"topic"` | `"date"` | `"device"` |
    /// `"person"` | `"project"` | `"place"` | `"app"`.
    pub type_: String,
    /// Human-readable label.
    pub name: String,
    /// Creation timestamp in Unix epoch milliseconds.
    pub ts: i64,
}

/// A directed, weighted relationship between two [`KgEntity`] nodes.
#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct KgEdge {
    pub src_id: String,
    pub dst_id: String,
    /// Relation kind: `"belongs_to"` | `"co_occurs_with"` | `"references"` |
    /// `"accessed_with"` | `"mentions"` | `"derived_from"`.
    pub relation: String,
    /// Confidence / strength in `[0.0, 1.0]`.
    pub weight: f64,
    /// Unix epoch milliseconds.
    pub created_at: i64,
}

/// A free-text observation attached to an entity, sourced from a specific file.
#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct KgObservation {
    pub id: String,
    pub entity_id: String,
    pub text: String,
    /// Path of the file that produced this observation.
    pub source_file_id: String,
    /// Unix epoch milliseconds.
    pub ts: i64,
}

// ---------------------------------------------------------------------------
// KgDb
// ---------------------------------------------------------------------------

/// SQLite-backed knowledge-graph database.
pub struct KgDb {
    conn: rusqlite::Connection,
}

/// DDL executed on every `open` call (idempotent via `IF NOT EXISTS`).
const SCHEMA: &str = "
CREATE TABLE IF NOT EXISTS kg_entities (
    id    TEXT PRIMARY KEY,
    type_ TEXT NOT NULL,
    name  TEXT NOT NULL,
    ts    INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS kg_edges (
    src_id     TEXT NOT NULL,
    dst_id     TEXT NOT NULL,
    relation   TEXT NOT NULL,
    weight     REAL NOT NULL DEFAULT 1.0,
    created_at INTEGER NOT NULL,
    PRIMARY KEY (src_id, dst_id, relation)
);
CREATE TABLE IF NOT EXISTS kg_observations (
    id             TEXT PRIMARY KEY,
    entity_id      TEXT NOT NULL,
    text_          TEXT NOT NULL,
    source_file_id TEXT NOT NULL,
    ts             INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_entities_name ON kg_entities(name);
CREATE INDEX IF NOT EXISTS idx_edges_src     ON kg_edges(src_id);
CREATE INDEX IF NOT EXISTS idx_obs_entity    ON kg_observations(entity_id);
";

impl KgDb {
    /// Open (or create) a knowledge-graph database.
    ///
    /// Pass `Path::new(":memory:")` for a transient in-memory database —
    /// useful for tests and ephemeral sessions.
    pub fn open(path: &Path) -> Result<Self, NexusError> {
        let conn = if path.to_str() == Some(":memory:") {
            rusqlite::Connection::open_in_memory()
                .map_err(|e| NexusError::ScanFailed(e.to_string()))?
        } else {
            rusqlite::Connection::open(path).map_err(|e| NexusError::ScanFailed(e.to_string()))?
        };

        conn.execute_batch(SCHEMA)
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;

        Ok(Self { conn })
    }

    /// Insert or replace an entity (upsert by primary key `id`).
    pub fn upsert_entity(&self, entity: &KgEntity) -> Result<(), NexusError> {
        self.conn
            .execute(
                "INSERT OR REPLACE INTO kg_entities (id, type_, name, ts)
                 VALUES (?1, ?2, ?3, ?4)",
                params![entity.id, entity.type_, entity.name, entity.ts],
            )
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;
        Ok(())
    }

    /// Insert or replace an edge (upsert by composite PK `(src_id, dst_id, relation)`).
    pub fn upsert_edge(&self, edge: &KgEdge) -> Result<(), NexusError> {
        self.conn
            .execute(
                "INSERT OR REPLACE INTO kg_edges
                    (src_id, dst_id, relation, weight, created_at)
                 VALUES (?1, ?2, ?3, ?4, ?5)",
                params![
                    edge.src_id,
                    edge.dst_id,
                    edge.relation,
                    edge.weight,
                    edge.created_at,
                ],
            )
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;
        Ok(())
    }

    /// Insert or replace a free-text observation.
    pub fn add_observation(&self, obs: &KgObservation) -> Result<(), NexusError> {
        self.conn
            .execute(
                "INSERT OR REPLACE INTO kg_observations
                    (id, entity_id, text_, source_file_id, ts)
                 VALUES (?1, ?2, ?3, ?4, ?5)",
                params![obs.id, obs.entity_id, obs.text, obs.source_file_id, obs.ts],
            )
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;
        Ok(())
    }

    /// List all entities, optionally filtered by `type_`.
    /// Results are ordered by `name` ascending.
    pub fn list_entities(&self, type_filter: Option<&str>) -> Result<Vec<KgEntity>, NexusError> {
        let entities = match type_filter {
            Some(t) => {
                let mut stmt = self
                    .conn
                    .prepare(
                        "SELECT id, type_, name, ts
                         FROM kg_entities
                         WHERE type_ = ?1
                         ORDER BY name",
                    )
                    .map_err(|e| NexusError::ScanFailed(e.to_string()))?;

                let rows = stmt
                    .query_map(params![t], row_to_entity)
                    .map_err(|e| NexusError::ScanFailed(e.to_string()))?;

                collect_rows(rows)?
            }
            None => {
                let mut stmt = self
                    .conn
                    .prepare(
                        "SELECT id, type_, name, ts
                         FROM kg_entities
                         ORDER BY name",
                    )
                    .map_err(|e| NexusError::ScanFailed(e.to_string()))?;

                let rows = stmt
                    .query_map([], row_to_entity)
                    .map_err(|e| NexusError::ScanFailed(e.to_string()))?;

                collect_rows(rows)?
            }
        };
        Ok(entities)
    }

    /// Return all edges where `entity_id` appears as either source or destination.
    pub fn edges_for_entity(&self, entity_id: &str) -> Result<Vec<KgEdge>, NexusError> {
        let mut stmt = self
            .conn
            .prepare(
                "SELECT src_id, dst_id, relation, weight, created_at
                 FROM kg_edges
                 WHERE src_id = ?1 OR dst_id = ?1",
            )
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;

        let rows = stmt
            .query_map(params![entity_id], row_to_edge)
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;

        collect_rows(rows)
    }

    /// Return the distinct `source_file_id` values for all observations tied to `entity_id`.
    pub fn files_for_entity(&self, entity_id: &str) -> Result<Vec<String>, NexusError> {
        let mut stmt = self
            .conn
            .prepare(
                "SELECT DISTINCT source_file_id
                 FROM kg_observations
                 WHERE entity_id = ?1",
            )
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;

        let rows = stmt
            .query_map(params![entity_id], |row| row.get::<_, String>(0))
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;

        collect_rows(rows)
    }

    /// Return the total number of entities stored.
    pub fn entity_count(&self) -> Result<usize, NexusError> {
        let count: i64 = self
            .conn
            .query_row("SELECT COUNT(*) FROM kg_entities", [], |row| row.get(0))
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;
        Ok(count as usize)
    }

    /// Return all edges in the graph, ordered by `(src_id, dst_id, relation)`.
    pub fn list_edges(&self) -> Result<Vec<KgEdge>, NexusError> {
        let mut stmt = self
            .conn
            .prepare(
                "SELECT src_id, dst_id, relation, weight, created_at
                 FROM kg_edges
                 ORDER BY src_id, dst_id, relation",
            )
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;

        let rows = stmt
            .query_map([], row_to_edge)
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;

        collect_rows(rows)
    }

    /// Delete all observations, edges, and entities (truncate the graph).
    pub fn wipe(&self) -> Result<(), NexusError> {
        self.conn
            .execute_batch(
                "DELETE FROM kg_observations;
                 DELETE FROM kg_edges;
                 DELETE FROM kg_entities;",
            )
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;
        Ok(())
    }

    /// Serialize all entities and edges to a pretty-printed JSON string.
    pub fn export_json(&self) -> Result<String, NexusError> {
        let entities = self.list_entities(None)?;

        let mut stmt = self
            .conn
            .prepare(
                "SELECT src_id, dst_id, relation, weight, created_at
                 FROM kg_edges",
            )
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;

        let rows = stmt
            .query_map([], row_to_edge)
            .map_err(|e| NexusError::ScanFailed(e.to_string()))?;

        let edges: Vec<KgEdge> = collect_rows(rows)?;

        let export = serde_json::json!({ "entities": entities, "edges": edges });
        serde_json::to_string_pretty(&export).map_err(|e| NexusError::ScanFailed(e.to_string()))
    }
}

// ---------------------------------------------------------------------------
// Free functions
// ---------------------------------------------------------------------------

/// Extract KG entities and edges from a batch of classified files.
///
/// Uses deterministic patterns only (no LLM). Returns the number of
/// entities created or updated during this call.
pub fn extract_from_files(
    files: &[(&nexus_proto::ScannedFile, &nexus_proto::Classification)],
    db: &KgDb,
) -> Result<u32, NexusError> {
    let now = now_ms();
    let mut count = 0u32;

    for (file, classification) in files {
        let file_id = format!("file::{}", file.path.to_string_lossy());

        // 1. File entity --------------------------------------------------
        db.upsert_entity(&KgEntity {
            id: file_id.clone(),
            type_: "file".to_string(),
            name: file.name.clone(),
            ts: now,
        })?;
        count += 1;

        // 2. Parent folder entity + belongs_to edge -----------------------
        if let Some(parent) = file.path.parent() {
            let folder_name = parent
                .file_name()
                .map(|n| n.to_string_lossy().into_owned())
                .unwrap_or_default();
            if !folder_name.is_empty() {
                let folder_id = format!("folder::{}", parent.to_string_lossy());
                db.upsert_entity(&KgEntity {
                    id: folder_id.clone(),
                    type_: "folder".to_string(),
                    name: folder_name,
                    ts: now,
                })?;
                db.upsert_edge(&KgEdge {
                    src_id: file_id.clone(),
                    dst_id: folder_id,
                    relation: "belongs_to".to_string(),
                    weight: 1.0,
                    created_at: now,
                })?;
                count += 1;
            }
        }

        // 3. Category/topic entity + co_occurs_with edge ------------------
        let category = format!("{:?}", classification.category);
        let topic_id = format!("topic::{}", category.to_lowercase());
        db.upsert_entity(&KgEntity {
            id: topic_id.clone(),
            type_: "topic".to_string(),
            name: category.clone(),
            ts: now,
        })?;
        db.upsert_edge(&KgEdge {
            src_id: file_id.clone(),
            dst_id: topic_id,
            relation: "co_occurs_with".to_string(),
            weight: classification.confidence as f64 / 100.0,
            created_at: now,
        })?;

        // 4. Year detection -----------------------------------------------
        if let Some(year) = extract_year(&file.name) {
            let date_id = format!("date::{year}");
            db.upsert_entity(&KgEntity {
                id: date_id.clone(),
                type_: "date".to_string(),
                name: year.to_string(),
                ts: now,
            })?;
            db.upsert_edge(&KgEdge {
                src_id: file_id.clone(),
                dst_id: date_id,
                relation: "references".to_string(),
                weight: 0.8,
                created_at: now,
            })?;
        }

        // 5. DCIM → Camera device entity ----------------------------------
        let path_str = file.path.to_string_lossy();
        if path_str.contains("DCIM") {
            let device_id = "device::camera".to_string();
            db.upsert_entity(&KgEntity {
                id: device_id.clone(),
                type_: "device".to_string(),
                name: "Camera".to_string(),
                ts: now,
            })?;
            db.upsert_edge(&KgEdge {
                src_id: file_id,
                dst_id: device_id,
                relation: "accessed_with".to_string(),
                weight: 1.0,
                created_at: now,
            })?;
        }
    }

    Ok(count)
}

/// Find a 4-digit year (1900–2099) in a filename, scanning left-to-right.
fn extract_year(name: &str) -> Option<u32> {
    let bytes = name.as_bytes();
    for i in 0..bytes.len().saturating_sub(3) {
        if bytes[i..i + 4].iter().all(|b| b.is_ascii_digit()) {
            let s = std::str::from_utf8(&bytes[i..i + 4]).ok()?;
            let y: u32 = s.parse().ok()?;
            if (1900..=2099).contains(&y) {
                return Some(y);
            }
        }
    }
    None
}

/// Current Unix time in milliseconds (0 on clock failure).
fn now_ms() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

// ---------------------------------------------------------------------------
// Row mappers
// ---------------------------------------------------------------------------

fn row_to_entity(row: &rusqlite::Row<'_>) -> rusqlite::Result<KgEntity> {
    Ok(KgEntity {
        id: row.get(0)?,
        type_: row.get(1)?,
        name: row.get(2)?,
        ts: row.get(3)?,
    })
}

fn row_to_edge(row: &rusqlite::Row<'_>) -> rusqlite::Result<KgEdge> {
    Ok(KgEdge {
        src_id: row.get(0)?,
        dst_id: row.get(1)?,
        relation: row.get(2)?,
        weight: row.get(3)?,
        created_at: row.get(4)?,
    })
}

/// Drain a `MappedRows` iterator into a `Vec`, mapping errors to `NexusError`.
fn collect_rows<T>(
    rows: rusqlite::MappedRows<'_, impl FnMut(&rusqlite::Row<'_>) -> rusqlite::Result<T>>,
) -> Result<Vec<T>, NexusError> {
    let mut out = Vec::new();
    for row in rows {
        out.push(row.map_err(|e| NexusError::ScanFailed(e.to_string()))?);
    }
    Ok(out)
}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

#[cfg(test)]
mod tests {
    use super::*;
    use nexus_proto::{Classification, FileCategory, ScannedFile};
    use std::path::{Path, PathBuf};

    fn make_db() -> KgDb {
        KgDb::open(Path::new(":memory:")).expect("in-memory KgDb must open")
    }

    fn sample_entity(id: &str, type_: &str, name: &str) -> KgEntity {
        KgEntity {
            id: id.to_string(),
            type_: type_.to_string(),
            name: name.to_string(),
            ts: 0,
        }
    }

    fn sample_edge(src: &str, dst: &str, relation: &str) -> KgEdge {
        KgEdge {
            src_id: src.to_string(),
            dst_id: dst.to_string(),
            relation: relation.to_string(),
            weight: 1.0,
            created_at: 0,
        }
    }

    // 1 -----------------------------------------------------------------------
    #[test]
    fn open_creates_tables() {
        let db = make_db();
        assert_eq!(db.entity_count().unwrap(), 0);
    }

    // 2 -----------------------------------------------------------------------
    #[test]
    fn upsert_entity_and_list() {
        let db = make_db();
        db.upsert_entity(&sample_entity("e1", "topic", "Photos"))
            .unwrap();
        let list = db.list_entities(None).unwrap();
        assert_eq!(list.len(), 1);
        assert_eq!(list[0].name, "Photos");
    }

    // 3 -----------------------------------------------------------------------
    #[test]
    fn upsert_edge_deduplicates() {
        let db = make_db();
        db.upsert_entity(&sample_entity("a", "file", "a")).unwrap();
        db.upsert_entity(&sample_entity("b", "folder", "b"))
            .unwrap();
        db.upsert_edge(&KgEdge {
            weight: 1.0,
            ..sample_edge("a", "b", "belongs_to")
        })
        .unwrap();
        db.upsert_edge(&KgEdge {
            weight: 2.0,
            ..sample_edge("a", "b", "belongs_to")
        })
        .unwrap();
        let edges = db.edges_for_entity("a").unwrap();
        assert_eq!(edges.len(), 1, "deduped by composite PK");
        // The second upsert should win (weight = 2.0)
        assert!((edges[0].weight - 2.0).abs() < f64::EPSILON);
    }

    // 4 -----------------------------------------------------------------------
    #[test]
    fn add_observation_and_files_for_entity() {
        let db = make_db();
        db.upsert_entity(&sample_entity("e1", "topic", "Topic"))
            .unwrap();
        db.add_observation(&KgObservation {
            id: "o1".to_string(),
            entity_id: "e1".to_string(),
            text: "test observation".to_string(),
            source_file_id: "/sdcard/a.jpg".to_string(),
            ts: 0,
        })
        .unwrap();
        let files = db.files_for_entity("e1").unwrap();
        assert_eq!(files, vec!["/sdcard/a.jpg"]);
    }

    // 5 -----------------------------------------------------------------------
    #[test]
    fn wipe_clears_all() {
        let db = make_db();
        db.upsert_entity(&sample_entity("e1", "topic", "T"))
            .unwrap();
        db.wipe().unwrap();
        assert_eq!(db.entity_count().unwrap(), 0);
    }

    // 6 -----------------------------------------------------------------------
    #[test]
    fn entity_count_increments() {
        let db = make_db();
        for i in 0..5 {
            db.upsert_entity(&sample_entity(&format!("e{i}"), "topic", &format!("T{i}")))
                .unwrap();
        }
        assert_eq!(db.entity_count().unwrap(), 5);
    }

    // 7 -----------------------------------------------------------------------
    #[test]
    fn extract_year_finds_year() {
        assert_eq!(extract_year("photo_2024_01.jpg"), Some(2024));
        assert_eq!(extract_year("IMG_20230415.jpg"), Some(2023));
        assert_eq!(extract_year("nodates.txt"), None);
        // Edge: year 1899 is below range
        assert_eq!(extract_year("old_1899_scan.tif"), None);
        // Edge: year 2100 is above range
        assert_eq!(extract_year("future_2100_file.doc"), None);
    }

    // 8 -----------------------------------------------------------------------
    #[test]
    fn export_json_is_valid() {
        let db = make_db();
        db.upsert_entity(&sample_entity("e1", "topic", "T"))
            .unwrap();
        let json = db.export_json().unwrap();
        let v: serde_json::Value = serde_json::from_str(&json).unwrap();
        assert!(v["entities"].is_array());
        assert!(v["edges"].is_array());
        assert_eq!(v["entities"].as_array().unwrap().len(), 1);
    }

    // 9 -----------------------------------------------------------------------
    #[test]
    fn list_entities_with_type_filter() {
        let db = make_db();
        db.upsert_entity(&sample_entity("t1", "topic", "A"))
            .unwrap();
        db.upsert_entity(&sample_entity("f1", "folder", "B"))
            .unwrap();
        let topics = db.list_entities(Some("topic")).unwrap();
        assert_eq!(topics.len(), 1);
        assert_eq!(topics[0].id, "t1");

        let all = db.list_entities(None).unwrap();
        assert_eq!(all.len(), 2);
    }

    // 10 ----------------------------------------------------------------------
    #[test]
    fn extract_from_files_creates_entities_and_edges() {
        let db = make_db();

        let file = ScannedFile {
            path: PathBuf::from("/sdcard/DCIM/Camera/IMG_20240101.jpg"),
            name: "IMG_20240101.jpg".to_string(),
            extension: Some("jpg".to_string()),
            size_bytes: 1024,
            modified_ms: 0,
        };
        let classification = Classification {
            category: FileCategory::Images,
            subcategory: None,
            suggested_folder: "Photos".to_string(),
            suggested_name: "IMG_20240101.jpg".to_string(),
            confidence: 95.0,
            reason: "image extension".to_string(),
        };

        let count = extract_from_files(&[(&file, &classification)], &db).unwrap();
        // Expect: file entity + folder entity
        assert!(count >= 2, "should create at least file + folder entities");

        // The file entity must be present
        let file_id = "file::/sdcard/DCIM/Camera/IMG_20240101.jpg";
        let entities = db.list_entities(None).unwrap();
        let ids: Vec<&str> = entities.iter().map(|e| e.id.as_str()).collect();
        assert!(ids.contains(&file_id), "file entity must exist");

        // Camera device entity must be created (DCIM path)
        assert!(
            ids.contains(&"device::camera"),
            "camera device entity must exist for DCIM path"
        );

        // A date entity for 2024 must be present
        assert!(
            ids.contains(&"date::2024"),
            "date entity for 2024 must exist"
        );

        // Edges for the file must exist
        let edges = db.edges_for_entity(file_id).unwrap();
        assert!(!edges.is_empty(), "file must have at least one edge");
    }
}
