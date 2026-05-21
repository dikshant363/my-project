use nexus_proto::FileCategory;

/// How the pattern string is matched against the file.
#[derive(Debug, Clone, Copy)]
pub enum MatchOn {
    /// The full path (lowercased) contains this string.
    PathContains,
    /// The filename (lowercased) contains this string.
    NameContains,
    /// The filename (lowercased) starts with this string.
    NameStartsWith,
}

/// Optional guard that restricts when a pattern fires.
#[derive(Debug, Clone, Copy)]
pub enum Guard {
    /// Pattern fires regardless of the current category.
    Always,
    /// Pattern fires only when the current category IS one of these values.
    OnlyIfCategory(&'static [FileCategory]),
    /// Pattern fires only when the current category is NOT one of these values.
    SkipIfCategory(&'static [FileCategory]),
}

impl Guard {
    pub fn allows(&self, current: &FileCategory) -> bool {
        match self {
            Guard::Always => true,
            Guard::OnlyIfCategory(cats) => cats.iter().any(|c| c == current),
            Guard::SkipIfCategory(cats) => !cats.iter().any(|c| c == current),
        }
    }
}

/// The action to take when a pattern matches.
#[derive(Debug, Clone)]
pub enum PatternAction {
    /// Override category, subcategory, suggested_folder, and set confidence.
    Override {
        category: FileCategory,
        subcategory: Option<&'static str>,
        folder: &'static str,
        confidence: f32,
    },
    /// Set category and subcategory but leave folder from extension map; boost confidence by `boost`.
    SetCategory {
        category: FileCategory,
        subcategory: Option<&'static str>,
        folder: Option<&'static str>,
        confidence_override: Option<f32>,
        boost: f32,
    },
    /// Add `boost` to the current confidence without changing category.
    Boost { boost: f32 },
    /// Append a note to the reason without changing classification.
    Annotate { note: &'static str },
}

#[derive(Debug, Clone)]
pub struct FolderPattern {
    pub pattern: &'static str,
    pub match_on: MatchOn,
    pub guard: Guard,
    pub action: PatternAction,
}

// ── Category sets used in guards ─────────────────────────────────────────────

/// Categories that are "strong" media/executable/tabular — name-based document overrides should
/// not override them. Spreadsheets and Presentations are intentionally included: a file that
/// matched as a Spreadsheet should not be reclassified as Finance just because it says "budget".
static NON_DOCUMENT_CATEGORIES: &[FileCategory] = &[
    FileCategory::Images,
    FileCategory::Videos,
    FileCategory::Audio,
    FileCategory::Code,
    FileCategory::Executables,
    FileCategory::Archives,
    FileCategory::Screenshots,
    FileCategory::Spreadsheets,
    FileCategory::Presentations,
];

/// All categories except Other and Downloads — these should not be overridden by the Downloads fallback.
static SPECIFIC_CATEGORIES: &[FileCategory] = &[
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
];

/// All folder/name patterns, evaluated in order.
pub static FOLDER_PATTERNS: &[FolderPattern] = &[
    // ── Screenshots ──────────────────────────────────────────────────────────
    FolderPattern {
        pattern: "dcim/screenshots",
        match_on: MatchOn::PathContains,
        guard: Guard::Always,
        action: PatternAction::Override {
            category: FileCategory::Screenshots,
            subcategory: Some("Screenshot"),
            folder: "Images/Screenshots",
            confidence: 95.0,
        },
    },
    FolderPattern {
        pattern: "screenshot",
        match_on: MatchOn::PathContains,
        guard: Guard::Always,
        action: PatternAction::SetCategory {
            category: FileCategory::Screenshots,
            subcategory: Some("Screenshot"),
            folder: Some("Images/Screenshots"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "screenshot",
        match_on: MatchOn::NameStartsWith,
        guard: Guard::Always,
        action: PatternAction::SetCategory {
            category: FileCategory::Screenshots,
            subcategory: Some("Screenshot"),
            folder: Some("Images/Screenshots"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    // ── Camera ───────────────────────────────────────────────────────────────
    FolderPattern {
        pattern: "dcim/camera",
        match_on: MatchOn::PathContains,
        guard: Guard::Always,
        action: PatternAction::SetCategory {
            category: FileCategory::Images,
            subcategory: Some("Camera"),
            folder: Some("Images/Camera"),
            confidence_override: Some(95.0),
            boost: 0.0,
        },
    },
    // ── WhatsApp ─────────────────────────────────────────────────────────────
    FolderPattern {
        pattern: "whatsapp",
        match_on: MatchOn::PathContains,
        guard: Guard::Always,
        action: PatternAction::Annotate {
            note: "WhatsApp source",
        },
    },
    // ── Telegram ─────────────────────────────────────────────────────────────
    FolderPattern {
        pattern: "telegram",
        match_on: MatchOn::PathContains,
        guard: Guard::Always,
        action: PatternAction::Annotate {
            note: "Telegram source",
        },
    },
    // ── Finance — name-based overrides apply only to document-like categories ─
    FolderPattern {
        pattern: "invoice",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Finance,
            subcategory: Some("Invoice"),
            folder: "Documents/Finance/Invoices",
            confidence: 80.0,
        },
    },
    FolderPattern {
        pattern: "receipt",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Finance,
            subcategory: Some("Receipt"),
            folder: "Documents/Finance/Receipts",
            confidence: 80.0,
        },
    },
    FolderPattern {
        pattern: "statement",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Finance,
            subcategory: Some("Statement"),
            folder: "Documents/Finance/Statements",
            confidence: 75.0,
        },
    },
    FolderPattern {
        pattern: "bank",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Finance,
            subcategory: Some("Banking"),
            folder: "Documents/Finance",
            confidence: 70.0,
        },
    },
    FolderPattern {
        pattern: "tax",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Finance,
            subcategory: Some("Tax"),
            folder: "Documents/Finance/Tax",
            confidence: 75.0,
        },
    },
    FolderPattern {
        pattern: "finance",
        match_on: MatchOn::PathContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Finance,
            subcategory: None,
            folder: Some("Documents/Finance"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "budget",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Finance,
            subcategory: Some("Budget"),
            folder: "Documents/Finance",
            confidence: 75.0,
        },
    },
    FolderPattern {
        pattern: "expense",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Finance,
            subcategory: Some("Expense"),
            folder: "Documents/Finance/Expenses",
            confidence: 75.0,
        },
    },
    FolderPattern {
        pattern: "payslip",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Finance,
            subcategory: Some("Payslip"),
            folder: "Documents/Finance/Payslips",
            confidence: 80.0,
        },
    },
    FolderPattern {
        pattern: "salary",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Finance,
            subcategory: Some("Payslip"),
            folder: "Documents/Finance/Payslips",
            confidence: 75.0,
        },
    },
    // ── Career ───────────────────────────────────────────────────────────────
    FolderPattern {
        pattern: "resume",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Career,
            subcategory: Some("Resume"),
            folder: "Documents/Career",
            confidence: 85.0,
        },
    },
    FolderPattern {
        pattern: " cv ",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Career,
            subcategory: Some("CV"),
            folder: "Documents/Career",
            confidence: 80.0,
        },
    },
    FolderPattern {
        pattern: "_cv_",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Career,
            subcategory: Some("CV"),
            folder: "Documents/Career",
            confidence: 80.0,
        },
    },
    FolderPattern {
        pattern: "cover_letter",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Career,
            subcategory: Some("Cover Letter"),
            folder: "Documents/Career",
            confidence: 85.0,
        },
    },
    FolderPattern {
        pattern: "coverletter",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Career,
            subcategory: Some("Cover Letter"),
            folder: "Documents/Career",
            confidence: 85.0,
        },
    },
    FolderPattern {
        pattern: "portfolio",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Career,
            subcategory: Some("Portfolio"),
            folder: Some("Documents/Career"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    // ── Legal ────────────────────────────────────────────────────────────────
    FolderPattern {
        pattern: "contract",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Legal,
            subcategory: Some("Contract"),
            folder: "Documents/Legal",
            confidence: 80.0,
        },
    },
    FolderPattern {
        pattern: "agreement",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Legal,
            subcategory: Some("Agreement"),
            folder: "Documents/Legal",
            confidence: 75.0,
        },
    },
    FolderPattern {
        pattern: "nda",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Legal,
            subcategory: Some("NDA"),
            folder: "Documents/Legal",
            confidence: 80.0,
        },
    },
    FolderPattern {
        pattern: "deed",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Legal,
            subcategory: Some("Deed"),
            folder: "Documents/Legal",
            confidence: 80.0,
        },
    },
    FolderPattern {
        pattern: "terms",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Legal,
            subcategory: Some("Terms"),
            folder: Some("Documents/Legal"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "policy",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Legal,
            subcategory: Some("Policy"),
            folder: Some("Documents/Legal"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "warranty",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Legal,
            subcategory: Some("Warranty"),
            folder: "Documents/Legal",
            confidence: 75.0,
        },
    },
    // ── Audio specializations ─────────────────────────────────────────────────
    FolderPattern {
        pattern: "recordings",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Audio]),
        action: PatternAction::SetCategory {
            category: FileCategory::Audio,
            subcategory: Some("Recording"),
            folder: Some("Audio/Recordings"),
            confidence_override: Some(90.0),
            boost: 0.0,
        },
    },
    FolderPattern {
        pattern: "ringtones",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Audio]),
        action: PatternAction::SetCategory {
            category: FileCategory::Audio,
            subcategory: Some("Ringtone"),
            folder: Some("Audio/Ringtones"),
            confidence_override: Some(90.0),
            boost: 0.0,
        },
    },
    FolderPattern {
        pattern: "podcasts",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Audio]),
        action: PatternAction::SetCategory {
            category: FileCategory::Audio,
            subcategory: Some("Podcast"),
            folder: Some("Audio/Podcasts"),
            confidence_override: Some(90.0),
            boost: 0.0,
        },
    },
    FolderPattern {
        pattern: "music",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Audio]),
        action: PatternAction::Boost { boost: 5.0 },
    },
    FolderPattern {
        pattern: "audiobooks",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Audio]),
        action: PatternAction::SetCategory {
            category: FileCategory::Audio,
            subcategory: Some("Audiobook"),
            folder: Some("Audio/Audiobooks"),
            confidence_override: Some(90.0),
            boost: 0.0,
        },
    },
    // ── Images specializations ────────────────────────────────────────────────
    FolderPattern {
        pattern: "wallpapers",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Images, FileCategory::Screenshots]),
        action: PatternAction::SetCategory {
            category: FileCategory::Images,
            subcategory: Some("Wallpaper"),
            folder: Some("Images/Wallpapers"),
            confidence_override: Some(90.0),
            boost: 0.0,
        },
    },
    FolderPattern {
        pattern: "avatars",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Images, FileCategory::Screenshots]),
        action: PatternAction::SetCategory {
            category: FileCategory::Images,
            subcategory: Some("Avatar"),
            folder: Some("Images/Avatars"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "photos",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Images, FileCategory::Screenshots]),
        action: PatternAction::Boost { boost: 3.0 },
    },
    // ── Documents specializations ─────────────────────────────────────────────
    FolderPattern {
        pattern: "books",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Documents]),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Book"),
            folder: Some("Documents/Books"),
            confidence_override: Some(90.0),
            boost: 0.0,
        },
    },
    FolderPattern {
        pattern: "documents",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[
            FileCategory::Documents,
            FileCategory::Spreadsheets,
            FileCategory::Presentations,
        ]),
        action: PatternAction::Boost { boost: 3.0 },
    },
    FolderPattern {
        pattern: "notes",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Documents]),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Note"),
            folder: Some("Documents/Notes"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    // ── Archives ─────────────────────────────────────────────────────────────
    FolderPattern {
        pattern: "backup",
        match_on: MatchOn::NameContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Archives]),
        action: PatternAction::SetCategory {
            category: FileCategory::Archives,
            subcategory: Some("Backup"),
            folder: Some("Archives/Backups"),
            confidence_override: Some(75.0),
            boost: 0.0,
        },
    },
    // ── Name quality ─────────────────────────────────────────────────────────
    FolderPattern {
        pattern: "_final",
        match_on: MatchOn::NameContains,
        guard: Guard::Always,
        action: PatternAction::Boost { boost: 2.0 },
    },
    FolderPattern {
        pattern: "- final",
        match_on: MatchOn::NameContains,
        guard: Guard::Always,
        action: PatternAction::Boost { boost: 2.0 },
    },
    // ── Downloads — only applies if no specific category was identified ───────
    FolderPattern {
        pattern: "downloads",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Other]),
        action: PatternAction::SetCategory {
            category: FileCategory::Downloads,
            subcategory: None,
            folder: Some("Downloads"),
            confidence_override: None,
            boost: 0.0,
        },
    },
    // ── Lifestyle / contextual ─────────────────────────────────────────────────
    FolderPattern {
        pattern: "workout",
        match_on: MatchOn::PathContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Workout"),
            folder: Some("Documents/Health/Workouts"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "medical",
        match_on: MatchOn::PathContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Medical"),
            folder: Some("Documents/Health/Medical"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "health",
        match_on: MatchOn::PathContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Health"),
            folder: Some("Documents/Health"),
            confidence_override: None,
            boost: 3.0,
        },
    },
    FolderPattern {
        pattern: "travel",
        match_on: MatchOn::PathContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Travel"),
            folder: Some("Documents/Travel"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "events",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Images, FileCategory::Videos]),
        action: PatternAction::SetCategory {
            category: FileCategory::Images,
            subcategory: Some("Event"),
            folder: Some("Images/Events"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "work",
        match_on: MatchOn::PathContains,
        guard: Guard::Always,
        action: PatternAction::Boost { boost: 2.0 },
    },
    FolderPattern {
        pattern: "school",
        match_on: MatchOn::PathContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("School"),
            folder: Some("Documents/School"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "projects",
        match_on: MatchOn::PathContains,
        guard: Guard::Always,
        action: PatternAction::Boost { boost: 2.0 },
    },
    FolderPattern {
        pattern: "recipes",
        match_on: MatchOn::PathContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Recipe"),
            folder: Some("Documents/Recipes"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "shopping",
        match_on: MatchOn::PathContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Shopping"),
            folder: Some("Documents/Shopping"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "property",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Legal,
            subcategory: Some("Property"),
            folder: Some("Documents/Legal/Property"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "insurance",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Finance,
            subcategory: Some("Insurance"),
            folder: "Documents/Finance/Insurance",
            confidence: 75.0,
        },
    },
    FolderPattern {
        pattern: "mortgage",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Finance,
            subcategory: Some("Mortgage"),
            folder: "Documents/Finance/Mortgage",
            confidence: 80.0,
        },
    },
    FolderPattern {
        pattern: "passport",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Legal,
            subcategory: Some("ID"),
            folder: "Documents/Legal/ID",
            confidence: 80.0,
        },
    },
    FolderPattern {
        pattern: "certificate",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Legal,
            subcategory: Some("Certificate"),
            folder: "Documents/Legal/Certificates",
            confidence: 75.0,
        },
    },
    FolderPattern {
        pattern: "lecture",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Lecture"),
            folder: Some("Documents/School"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "assignment",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Assignment"),
            folder: Some("Documents/School"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "meeting",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Meeting"),
            folder: Some("Documents/Work/Meetings"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "report",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Report"),
            folder: Some("Documents/Work/Reports"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "proposal",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Proposal"),
            folder: Some("Documents/Work"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "presentation",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(&[
            FileCategory::Images,
            FileCategory::Videos,
            FileCategory::Audio,
            FileCategory::Code,
            FileCategory::Executables,
            FileCategory::Archives,
            FileCategory::Screenshots,
        ]),
        action: PatternAction::SetCategory {
            category: FileCategory::Presentations,
            subcategory: Some("Presentation"),
            folder: Some("Documents/Presentations"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "vacation",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Images]),
        action: PatternAction::SetCategory {
            category: FileCategory::Images,
            subcategory: Some("Vacation"),
            folder: Some("Images/Travel"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "vacation",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Videos]),
        action: PatternAction::SetCategory {
            category: FileCategory::Videos,
            subcategory: Some("Vacation"),
            folder: Some("Videos/Travel"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "family",
        match_on: MatchOn::PathContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Images, FileCategory::Videos]),
        action: PatternAction::SetCategory {
            category: FileCategory::Images,
            subcategory: Some("Family"),
            folder: Some("Images/Family"),
            confidence_override: None,
            boost: 3.0,
        },
    },
    FolderPattern {
        pattern: "selfie",
        match_on: MatchOn::NameContains,
        guard: Guard::OnlyIfCategory(&[FileCategory::Images, FileCategory::Screenshots]),
        action: PatternAction::SetCategory {
            category: FileCategory::Images,
            subcategory: Some("Selfie"),
            folder: Some("Images/Photos"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "scan",
        match_on: MatchOn::NameStartsWith,
        guard: Guard::OnlyIfCategory(&[FileCategory::Documents, FileCategory::Images]),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Scan"),
            folder: Some("Documents/Scans"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "ticket",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::SetCategory {
            category: FileCategory::Documents,
            subcategory: Some("Ticket"),
            folder: Some("Documents/Travel/Tickets"),
            confidence_override: None,
            boost: 5.0,
        },
    },
    FolderPattern {
        pattern: "boarding",
        match_on: MatchOn::NameContains,
        guard: Guard::SkipIfCategory(NON_DOCUMENT_CATEGORIES),
        action: PatternAction::Override {
            category: FileCategory::Documents,
            subcategory: Some("Boarding Pass"),
            folder: "Documents/Travel/Tickets",
            confidence: 80.0,
        },
    },
];

// Suppress dead_code warning — `matches` on FolderPattern is intentionally a helper API.
#[allow(dead_code)]
const _SPECIFIC_CATEGORIES_USED: &[FileCategory] = SPECIFIC_CATEGORIES;
