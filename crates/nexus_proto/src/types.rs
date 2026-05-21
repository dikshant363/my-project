use serde::{Deserialize, Serialize};
use std::path::PathBuf;

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum FileCategory {
    Images,
    Videos,
    Audio,
    Documents,
    Spreadsheets,
    Presentations,
    Archives,
    Code,
    Executables,
    Screenshots,
    Finance,
    Career,
    Legal,
    Downloads,
    Other,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ScannedFile {
    pub path: PathBuf,
    pub name: String,
    pub extension: Option<String>,
    pub size_bytes: u64,
    pub modified_ms: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Classification {
    pub category: FileCategory,
    pub subcategory: Option<String>,
    pub suggested_folder: String,
    pub suggested_name: String,
    pub confidence: f32,
    pub reason: String,
}

impl PartialEq for Classification {
    fn eq(&self, other: &Self) -> bool {
        self.category == other.category
            && self.subcategory == other.subcategory
            && self.suggested_folder == other.suggested_folder
            && self.suggested_name == other.suggested_name
            && (self.confidence - other.confidence).abs() < f32::EPSILON
            && self.reason == other.reason
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ClassifiedFile {
    pub file: ScannedFile,
    pub classification: Classification,
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn classification_serde_round_trip() {
        let original = Classification {
            category: FileCategory::Finance,
            subcategory: Some("Invoice".to_string()),
            suggested_folder: "Documents/Finance/Invoices".to_string(),
            suggested_name: "Invoice Jan 2024".to_string(),
            confidence: 80.0,
            reason: "name contains 'invoice'".to_string(),
        };
        let json = serde_json::to_string(&original).expect("serialize should not fail");
        let deserialized: Classification =
            serde_json::from_str(&json).expect("deserialize should not fail");
        assert_eq!(original, deserialized);
    }

    #[test]
    fn all_file_category_variants_serialize() {
        let variants = [
            FileCategory::Images,
            FileCategory::Videos,
            FileCategory::Audio,
            FileCategory::Documents,
            FileCategory::Spreadsheets,
            FileCategory::Presentations,
            FileCategory::Archives,
            FileCategory::Code,
            FileCategory::Executables,
            FileCategory::Screenshots,
            FileCategory::Finance,
            FileCategory::Career,
            FileCategory::Legal,
            FileCategory::Downloads,
            FileCategory::Other,
        ];
        for variant in &variants {
            let json = serde_json::to_string(variant).expect("serialize should not fail");
            assert!(!json.is_empty(), "serialized JSON should not be empty");
        }
    }
}
