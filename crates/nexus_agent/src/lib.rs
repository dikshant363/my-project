use nexus_proto::NexusError;
use std::path::Path;

#[derive(Debug, Clone, PartialEq, Eq, serde::Serialize, serde::Deserialize)]
pub enum TrustLevel {
    L0, // Observer — suggestions only
    L1, // Assistant — auto-applies confidence > 0.95
    L2, // Autopilot — auto-applies confidence > 0.85 (user opt-in only)
}

impl std::fmt::Display for TrustLevel {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            TrustLevel::L0 => write!(f, "L0"),
            TrustLevel::L1 => write!(f, "L1"),
            TrustLevel::L2 => write!(f, "L2"),
        }
    }
}

impl std::str::FromStr for TrustLevel {
    type Err = String;
    fn from_str(s: &str) -> Result<Self, Self::Err> {
        match s {
            "L0" => Ok(TrustLevel::L0),
            "L1" => Ok(TrustLevel::L1),
            "L2" => Ok(TrustLevel::L2),
            other => Err(format!("unknown trust level: {other}")),
        }
    }
}

#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct TrustStats {
    pub total_proposals: u32,
    pub approved: u32,
    pub rejected: u32,
    pub approval_rate: f32,
    pub current_level: TrustLevel,
}

impl TrustStats {
    /// Compute the trust level from approval stats.
    /// L1: >= 50 approvals AND approval_rate >= 0.90
    pub fn compute_level(approved: u32, approval_rate: f32) -> TrustLevel {
        if approved >= 50 && approval_rate >= 0.90 {
            TrustLevel::L1
        } else {
            TrustLevel::L0
        }
    }

    /// How many more approvals needed to reach L1. None if already L1+.
    pub fn proposals_to_l1(&self) -> Option<u32> {
        if self.current_level != TrustLevel::L0 {
            return None;
        }
        if self.approved >= 50 {
            return Some(0);
        }
        Some(50 - self.approved)
    }
}

#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct AgentProposal {
    pub proposal_id: String, // UUID v4
    pub file_path: String,
    pub proposed_action: String, // "Move" | "Rename"
    pub suggested_folder: String,
    pub suggested_name: String,
    pub confidence: f32,
    pub reason: String,
    pub reversible: bool, // always true (WAL-backed)
}

pub struct TrustDb {
    conn: rusqlite::Connection,
}

impl TrustDb {
    pub fn open(path: &Path) -> Result<Self, NexusError> {
        let conn = rusqlite::Connection::open(path)
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;
        conn.execute_batch(
            "CREATE TABLE IF NOT EXISTS trust_outcomes (
                action_id TEXT PRIMARY KEY,
                approved  INTEGER NOT NULL,
                ts        INTEGER NOT NULL
            );",
        )
        .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;
        Ok(TrustDb { conn })
    }

    /// Record that action_id was approved (true) or rejected (false).
    pub fn record_outcome(&self, action_id: &str, approved: bool) -> Result<(), NexusError> {
        let approved_int: i64 = if approved { 1 } else { 0 };
        let ts = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_millis() as i64)
            .unwrap_or(0);
        self.conn
            .execute(
                "INSERT OR REPLACE INTO trust_outcomes (action_id, approved, ts) VALUES (?1, ?2, ?3)",
                rusqlite::params![action_id, approved_int, ts],
            )
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;
        Ok(())
    }

    /// Compute TrustStats from all recorded outcomes.
    pub fn get_stats(&self) -> Result<TrustStats, NexusError> {
        let (total, approved): (u32, u32) = self
            .conn
            .query_row(
                "SELECT COUNT(*), SUM(CASE WHEN approved = 1 THEN 1 ELSE 0 END) FROM trust_outcomes",
                [],
                |r| {
                    Ok((
                        r.get(0)?,
                        r.get::<_, Option<i64>>(1)?.unwrap_or(0) as u32,
                    ))
                },
            )
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;
        let rejected = total.saturating_sub(approved);
        let approval_rate = if total > 0 {
            approved as f32 / total as f32
        } else {
            0.0
        };
        let current_level = TrustStats::compute_level(approved, approval_rate);
        Ok(TrustStats {
            total_proposals: total,
            approved,
            rejected,
            approval_rate,
            current_level,
        })
    }

    /// Wipe all outcomes (for testing and "reset trust" feature).
    pub fn clear(&self) -> Result<(), NexusError> {
        self.conn
            .execute("DELETE FROM trust_outcomes", [])
            .map_err(|e| NexusError::HistoryDbError(e.to_string()))?;
        Ok(())
    }
}

/// Derive proposals from classified files. Filters: confidence >= 70.
/// Returns proposals sorted by confidence descending.
pub fn derive_proposals(files: &[nexus_proto::ClassifiedFile]) -> Vec<AgentProposal> {
    let mut proposals: Vec<AgentProposal> = files
        .iter()
        .filter(|f| f.classification.confidence >= 70.0)
        .map(|f| AgentProposal {
            proposal_id: uuid::Uuid::new_v4().to_string(),
            file_path: f.file.path.to_string_lossy().into_owned(),
            proposed_action: "Move".to_string(),
            suggested_folder: f.classification.suggested_folder.clone(),
            suggested_name: f.classification.suggested_name.clone(),
            confidence: f.classification.confidence,
            reason: f.classification.reason.clone(),
            reversible: true,
        })
        .collect();
    proposals.sort_by(|a, b| {
        b.confidence
            .partial_cmp(&a.confidence)
            .unwrap_or(std::cmp::Ordering::Equal)
    });
    proposals
}

/// Gate: should this proposal be auto-applied at the given trust level?
/// L0: never.
/// L1: confidence > 95.0 AND reversible.
/// L2: confidence > 85.0 AND reversible.
pub fn should_auto_apply(proposal: &AgentProposal, trust_level: &TrustLevel) -> bool {
    if !proposal.reversible {
        return false;
    }
    match trust_level {
        TrustLevel::L0 => false,
        TrustLevel::L1 => proposal.confidence > 95.0,
        TrustLevel::L2 => proposal.confidence > 85.0,
    }
}

/// Safety check: is this file path in a protected directory?
pub fn is_protected_path(path: &str, protected: &[&str]) -> bool {
    protected.iter().any(|p| path.contains(p))
}

/// Default protected paths (never allow agent to touch these).
pub const DEFAULT_PROTECTED: &[&str] =
    &["DCIM/Camera", ".thumbnails", "Android/data", "Android/obb"];

#[cfg(test)]
mod tests {
    use super::*;
    use nexus_proto::ClassifiedFile as ProtoClassifiedFile;

    fn make_classified(path: &str, confidence: f32) -> ProtoClassifiedFile {
        ProtoClassifiedFile {
            file: nexus_proto::ScannedFile {
                path: std::path::PathBuf::from(path),
                name: path.rsplit('/').next().unwrap_or("").to_string(),
                extension: Some("jpg".to_string()),
                size_bytes: 1024,
                modified_ms: 0,
            },
            classification: nexus_proto::Classification {
                category: nexus_proto::FileCategory::Images,
                subcategory: None,
                suggested_folder: "Images/Photos".to_string(),
                suggested_name: "photo.jpg".to_string(),
                confidence,
                reason: "test".to_string(),
            },
        }
    }

    #[test]
    fn derive_proposals_filters_low_confidence() {
        let files = vec![
            make_classified("/a.jpg", 95.0),
            make_classified("/b.jpg", 50.0), // below 70 threshold
        ];
        let proposals = derive_proposals(&files);
        assert_eq!(proposals.len(), 1);
        assert_eq!(proposals[0].file_path, "/a.jpg");
    }

    #[test]
    fn should_auto_apply_l0_never() {
        let p = AgentProposal {
            proposal_id: "x".into(),
            file_path: "/a.jpg".into(),
            proposed_action: "Move".into(),
            suggested_folder: "Images".into(),
            suggested_name: "a.jpg".into(),
            confidence: 99.0,
            reason: "".into(),
            reversible: true,
        };
        assert!(!should_auto_apply(&p, &TrustLevel::L0));
    }

    #[test]
    fn should_auto_apply_l1_requires_high_confidence() {
        let mut p = AgentProposal {
            proposal_id: "x".into(),
            file_path: "/a.jpg".into(),
            proposed_action: "Move".into(),
            suggested_folder: "Images".into(),
            suggested_name: "a.jpg".into(),
            confidence: 94.0,
            reason: "".into(),
            reversible: true,
        };
        assert!(!should_auto_apply(&p, &TrustLevel::L1));
        p.confidence = 96.0;
        assert!(should_auto_apply(&p, &TrustLevel::L1));
    }

    #[test]
    fn should_auto_apply_l2_lower_threshold() {
        let p = AgentProposal {
            proposal_id: "x".into(),
            file_path: "/a.jpg".into(),
            proposed_action: "Move".into(),
            suggested_folder: "Images".into(),
            suggested_name: "a.jpg".into(),
            confidence: 86.0,
            reason: "".into(),
            reversible: true,
        };
        assert!(!should_auto_apply(&p, &TrustLevel::L1));
        assert!(should_auto_apply(&p, &TrustLevel::L2));
    }

    #[test]
    fn is_protected_path_blocks_dcim() {
        assert!(is_protected_path(
            "/sdcard/DCIM/Camera/photo.jpg",
            DEFAULT_PROTECTED
        ));
        assert!(!is_protected_path(
            "/sdcard/Documents/file.pdf",
            DEFAULT_PROTECTED
        ));
    }

    #[test]
    fn trust_stats_upgrade_to_l1_at_50_approvals() {
        let level = TrustStats::compute_level(50, 0.95);
        assert_eq!(level, TrustLevel::L1);
    }

    #[test]
    fn trust_stats_stays_l0_below_threshold() {
        assert_eq!(TrustStats::compute_level(49, 0.98), TrustLevel::L0);
        assert_eq!(TrustStats::compute_level(60, 0.89), TrustLevel::L0);
    }

    #[test]
    fn trust_db_record_and_stats_round_trip() {
        let db = TrustDb::open(Path::new(":memory:")).unwrap();
        for i in 0..50 {
            db.record_outcome(&format!("action-{i}"), true).unwrap();
        }
        let stats = db.get_stats().unwrap();
        assert_eq!(stats.approved, 50);
        assert_eq!(stats.current_level, TrustLevel::L1);
    }

    #[test]
    fn proposals_to_l1_counts_down() {
        let stats = TrustStats {
            total_proposals: 30,
            approved: 30,
            rejected: 0,
            approval_rate: 1.0,
            current_level: TrustLevel::L0,
        };
        assert_eq!(stats.proposals_to_l1(), Some(20));
    }

    #[test]
    fn auto_apply_10_proposals_all_reversible() {
        // Derive 10 high-confidence proposals
        let files: Vec<_> = (0..10)
            .map(|i| make_classified(&format!("/sdcard/photo_{i}.jpg"), 97.0))
            .collect();
        let proposals = derive_proposals(&files);
        assert_eq!(proposals.len(), 10);

        // Simulate 50 approved outcomes to earn L1
        let db = TrustDb::open(Path::new(":memory:")).unwrap();
        for i in 0..50 {
            db.record_outcome(&format!("prior-{i}"), true).unwrap();
        }
        let stats = db.get_stats().unwrap();
        assert_eq!(stats.current_level, TrustLevel::L1);

        // All 10 should be auto-appliable at L1
        let applicable: Vec<_> = proposals
            .iter()
            .filter(|p| should_auto_apply(p, &TrustLevel::L1))
            .collect();
        assert_eq!(applicable.len(), 10);

        // All are reversible
        for p in &applicable {
            assert!(p.reversible);
        }
    }

    #[test]
    fn non_reversible_proposal_never_auto_applies() {
        let p = AgentProposal {
            proposal_id: "x".into(),
            file_path: "/a.jpg".into(),
            proposed_action: "Move".into(),
            suggested_folder: "Images".into(),
            suggested_name: "a.jpg".into(),
            confidence: 99.0,
            reason: "".into(),
            reversible: false, // explicitly not reversible
        };
        assert!(!should_auto_apply(&p, &TrustLevel::L2));
    }
}
