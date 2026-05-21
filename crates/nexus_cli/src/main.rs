use clap::{Parser, ValueEnum};
use nexus_classifier::RuleClassifier;
use nexus_proto::{ClassifiedFile, FileClassifier, FileScanner, NexusError, ProgressSink};
use nexus_scanner::WalkDirScanner;
use std::path::PathBuf;
use std::process;

/// Nexus Files — scan and classify files in a directory.
#[derive(Parser, Debug)]
#[command(name = "nexus", version, about)]
struct Args {
    /// Directory to scan.
    path: PathBuf,

    /// Output format.
    #[arg(long, default_value = "table")]
    format: Format,
}

#[derive(Clone, Debug, ValueEnum)]
enum Format {
    Table,
    Json,
}

struct NoopProgress;

impl ProgressSink for NoopProgress {
    fn on_progress(&self, _scanned: usize, _total_estimate: usize) {}
}

fn run(args: Args) -> Result<(), NexusError> {
    let scanner = WalkDirScanner;
    let classifier = RuleClassifier::new();

    let scanned = scanner.scan(&args.path, &NoopProgress)?;
    let classified: Vec<ClassifiedFile> = scanned
        .into_iter()
        .map(|f| {
            let c = classifier.classify(&f);
            ClassifiedFile {
                file: f,
                classification: c,
            }
        })
        .collect();

    match args.format {
        Format::Json => {
            let json = serde_json::to_string_pretty(&classified)
                .map_err(|e| NexusError::ClassifyFailed(e.to_string()))?;
            println!("{}", json);
        }
        Format::Table => {
            println!(
                "{:<60} {:<15} {:<10} Suggested Folder",
                "Path", "Category", "Conf"
            );
            println!("{}", "-".repeat(110));
            for cf in &classified {
                let rel_path = cf
                    .file
                    .path
                    .strip_prefix(&args.path)
                    .map(|p| p.to_string_lossy().into_owned())
                    .unwrap_or_else(|_| cf.file.path.to_string_lossy().into_owned());

                let category = format!("{:?}", cf.classification.category);
                let conf = format!("{:.0}%", cf.classification.confidence);
                println!(
                    "{:<60} {:<15} {:<10} {}",
                    rel_path, category, conf, cf.classification.suggested_folder
                );
            }
            println!("\nTotal: {} files", classified.len());
        }
    }

    Ok(())
}

fn main() {
    env_logger::init();
    let args = Args::parse();
    if let Err(e) = run(args) {
        eprintln!("error: {}", e);
        process::exit(1);
    }
}
