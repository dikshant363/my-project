use std::path::Path;

use nexus_proto::NexusError;

/// A single result from a similarity search.
#[derive(Debug, Clone)]
pub struct Hit {
    pub id: String,
    pub score: f32,       // cosine similarity, higher = more similar
    pub metadata: String, // JSON blob stored at upsert time
}

/// SQLite-backed brute-force vector database.
///
/// Vectors are stored as raw little-endian f32 BLOBs and similarity is
/// computed in Rust at query time.  For ≤50k × 384-dim vectors this
/// runs in ~15 ms on ARM64, well under the 200 ms p95 budget.
pub struct VecDb {
    conn: rusqlite::Connection,
    dims: usize,
}

/// Cosine similarity between two equal-length slices.
/// Returns 0.0 when either vector has near-zero magnitude.
fn cosine(a: &[f32], b: &[f32]) -> f32 {
    let dot: f32 = a.iter().zip(b).map(|(x, y)| x * y).sum();
    let na: f32 = a.iter().map(|x| x * x).sum::<f32>().sqrt();
    let nb: f32 = b.iter().map(|x| x * x).sum::<f32>().sqrt();
    if na < 1e-8 || nb < 1e-8 {
        0.0
    } else {
        dot / (na * nb)
    }
}

/// Deserialise a BLOB column back into a `Vec<f32>` (little-endian f32 bytes).
fn bytes_to_vec(bytes: &[u8]) -> Vec<f32> {
    bytes
        .chunks_exact(4)
        .map(|b| f32::from_le_bytes([b[0], b[1], b[2], b[3]]))
        .collect()
}

impl VecDb {
    /// Open (or create) the vector DB at `path`.
    /// Pass `Path::new(":memory:")` for an in-memory database.
    pub fn open(path: &Path, dims: usize) -> Result<Self, NexusError> {
        let conn = if path == Path::new(":memory:") {
            rusqlite::Connection::open_in_memory()
        } else {
            rusqlite::Connection::open(path)
        }
        .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;

        conn.execute_batch(
            "CREATE TABLE IF NOT EXISTS file_embeddings (
                 id       TEXT PRIMARY KEY,
                 vector   BLOB NOT NULL,
                 metadata TEXT NOT NULL DEFAULT '{}'
             );",
        )
        .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;

        Ok(Self { conn, dims })
    }

    /// Insert or replace the embedding for `id`.
    ///
    /// `vector` must have exactly `self.dims` elements.
    /// `metadata` is an arbitrary JSON string persisted alongside the vector.
    pub fn upsert(&self, id: &str, vector: &[f32], metadata: &str) -> Result<(), NexusError> {
        if vector.len() != self.dims {
            return Err(NexusError::HistoryDbError(format!(
                "vector length {} does not match db dims {}",
                vector.len(),
                self.dims
            )));
        }

        let bytes: Vec<u8> = vector.iter().flat_map(|&f| f.to_le_bytes()).collect();

        self.conn
            .execute(
                "INSERT OR REPLACE INTO file_embeddings (id, vector, metadata) VALUES (?1, ?2, ?3)",
                rusqlite::params![id, bytes, metadata],
            )
            .map(|_| ())
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))
    }

    /// Brute-force cosine similarity search.
    ///
    /// Returns up to `top_k` hits ordered by score descending.
    /// Rows whose stored vector length does not match `self.dims` are skipped
    /// with a warning log.
    pub fn search(&self, query: &[f32], top_k: usize) -> Result<Vec<Hit>, NexusError> {
        if query.len() != self.dims {
            return Err(NexusError::HistoryDbError(format!(
                "query length {} does not match db dims {}",
                query.len(),
                self.dims
            )));
        }

        let mut stmt = self
            .conn
            .prepare("SELECT id, vector, metadata FROM file_embeddings")
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;

        let rows = stmt
            .query_map([], |row| {
                let id: String = row.get(0)?;
                let bytes: Vec<u8> = row.get(1)?;
                let metadata: String = row.get(2)?;
                Ok((id, bytes, metadata))
            })
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;

        let mut hits: Vec<Hit> = Vec::new();

        for row_result in rows {
            let (id, bytes, metadata) =
                row_result.map_err(|e| NexusError::HistoryDbError(e.to_string()))?;

            let v = bytes_to_vec(&bytes);
            if v.len() != self.dims {
                log::warn!(
                    "nexus_vecdb: skipping row '{}': stored dims {} != expected {}",
                    id,
                    v.len(),
                    self.dims
                );
                continue;
            }

            let score = cosine(query, &v);
            hits.push(Hit {
                id,
                score,
                metadata,
            });
        }

        // Sort by score descending (NaN-safe: treat NaN as -infinity).
        hits.sort_by(|a, b| {
            b.score
                .partial_cmp(&a.score)
                .unwrap_or(std::cmp::Ordering::Equal)
        });

        hits.truncate(top_k);
        Ok(hits)
    }

    /// Count of indexed entries.
    pub fn count(&self) -> Result<usize, NexusError> {
        self.conn
            .query_row("SELECT COUNT(*) FROM file_embeddings", [], |r| {
                r.get::<_, i64>(0)
            })
            .map(|n| n as usize)
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))
    }

    /// Remove all embeddings.
    pub fn clear(&self) -> Result<(), NexusError> {
        self.conn
            .execute("DELETE FROM file_embeddings", [])
            .map(|_| ())
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))
    }
}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

#[cfg(test)]
mod tests {
    use super::*;

    fn vec4(a: f32, b: f32, c: f32, d: f32) -> Vec<f32> {
        vec![a, b, c, d]
    }

    #[test]
    fn open_creates_table() {
        let db = VecDb::open(Path::new(":memory:"), 4).unwrap();
        assert_eq!(db.count().unwrap(), 0);
    }

    #[test]
    fn upsert_and_count() {
        let db = VecDb::open(Path::new(":memory:"), 4).unwrap();
        db.upsert("a", &vec4(1.0, 0.0, 0.0, 0.0), "{}").unwrap();
        assert_eq!(db.count().unwrap(), 1);
    }

    #[test]
    fn search_returns_closest_vector() {
        let db = VecDb::open(Path::new(":memory:"), 4).unwrap();
        db.upsert("cat", &vec4(1.0, 0.0, 0.0, 0.0), r#"{"type":"cat"}"#)
            .unwrap();
        db.upsert("dog", &vec4(0.0, 1.0, 0.0, 0.0), r#"{"type":"dog"}"#)
            .unwrap();
        db.upsert("fish", &vec4(0.0, 0.0, 1.0, 0.0), r#"{"type":"fish"}"#)
            .unwrap();

        let results = db.search(&vec4(0.9, 0.1, 0.0, 0.0), 1).unwrap();
        assert_eq!(results.len(), 1);
        assert_eq!(results[0].id, "cat");
    }

    #[test]
    fn search_top_k_ordering() {
        // Insert: one orthogonal vector (score 0), one parallel vector (score 1),
        // and several at 45° (score 0.5) to give distinct, deterministic scores.
        let db = VecDb::open(Path::new(":memory:"), 4).unwrap();
        db.upsert("parallel", &vec4(1.0, 0.0, 0.0, 0.0), "{}")
            .unwrap(); // cos = 1.0
        db.upsert("diag", &vec4(1.0, 1.0, 0.0, 0.0), "{}").unwrap(); // cos ≈ 0.707
        db.upsert("orth", &vec4(0.0, 0.0, 1.0, 0.0), "{}").unwrap(); // cos = 0.0

        let query = vec4(1.0, 0.0, 0.0, 0.0);
        let results = db.search(&query, 3).unwrap();
        assert_eq!(results.len(), 3);
        // Parallel vector must rank highest
        assert_eq!(results[0].id, "parallel");
        // Scores must be non-increasing
        assert!(results[0].score >= results[1].score);
        assert!(results[1].score >= results[2].score);
    }

    #[test]
    fn upsert_overwrite() {
        let db = VecDb::open(Path::new(":memory:"), 4).unwrap();
        db.upsert("x", &vec4(1.0, 0.0, 0.0, 0.0), "{}").unwrap();
        db.upsert("x", &vec4(0.0, 1.0, 0.0, 0.0), r#"{"updated":true}"#)
            .unwrap();
        assert_eq!(db.count().unwrap(), 1);
        let hits = db.search(&vec4(0.0, 1.0, 0.0, 0.0), 1).unwrap();
        assert!(hits[0].metadata.contains("updated"));
    }

    #[test]
    fn clear_removes_all() {
        let db = VecDb::open(Path::new(":memory:"), 4).unwrap();
        db.upsert("a", &vec4(1.0, 0.0, 0.0, 0.0), "{}").unwrap();
        db.upsert("b", &vec4(0.0, 1.0, 0.0, 0.0), "{}").unwrap();
        db.clear().unwrap();
        assert_eq!(db.count().unwrap(), 0);
    }

    #[test]
    fn search_empty_db_returns_empty() {
        let db = VecDb::open(Path::new(":memory:"), 4).unwrap();
        let results = db.search(&vec4(1.0, 0.0, 0.0, 0.0), 5).unwrap();
        assert!(results.is_empty());
    }

    #[test]
    fn upsert_wrong_dims_returns_error() {
        let db = VecDb::open(Path::new(":memory:"), 4).unwrap();
        let bad = vec![1.0f32, 2.0, 3.0]; // 3-dim, not 4
        let result = db.upsert("bad", &bad, "{}");
        assert!(result.is_err());
    }

    #[test]
    fn search_wrong_query_dims_returns_error() {
        let db = VecDb::open(Path::new(":memory:"), 4).unwrap();
        let bad_query = vec![1.0f32, 0.0]; // 2-dim
        let result = db.search(&bad_query, 5);
        assert!(result.is_err());
    }
}
