#[derive(Debug, Clone, PartialEq, Eq, serde::Serialize, serde::Deserialize)]
pub enum JobType {
    IncrementalScan,
    EmbeddingCatchup,
    KgRebuild,
    ModelWarmup,
}

#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct ScheduledJob {
    pub job_type: JobType,
    pub interval_hours: u32,
    pub last_run_ms: i64,
    pub enabled: bool,
}

/// Returns true if the job is due and battery is not critically low.
pub fn should_run(job: &ScheduledJob, now_ms: i64, battery_pct: Option<u8>) -> bool {
    if !job.enabled {
        return false;
    }
    if battery_pct.is_some_and(|b| b < 20) {
        return false;
    }
    let interval_ms = job.interval_hours as i64 * 3_600_000;
    now_ms - job.last_run_ms >= interval_ms
}

/// Default job schedule shipped with the app.
pub fn default_jobs() -> Vec<ScheduledJob> {
    vec![
        ScheduledJob {
            job_type: JobType::IncrementalScan,
            interval_hours: 6,
            last_run_ms: 0,
            enabled: true,
        },
        ScheduledJob {
            job_type: JobType::EmbeddingCatchup,
            interval_hours: 12,
            last_run_ms: 0,
            enabled: true,
        },
        ScheduledJob {
            job_type: JobType::KgRebuild,
            interval_hours: 24,
            last_run_ms: 0,
            enabled: true,
        },
        ScheduledJob {
            job_type: JobType::ModelWarmup,
            interval_hours: 6,
            last_run_ms: 0,
            enabled: false,
        },
    ]
}

#[cfg(test)]
mod tests {
    use super::*;

    fn make_job(enabled: bool, interval_hours: u32, last_run_ms: i64) -> ScheduledJob {
        ScheduledJob {
            job_type: JobType::IncrementalScan,
            interval_hours,
            last_run_ms,
            enabled,
        }
    }

    #[test]
    fn should_run_respects_interval() {
        let job = make_job(true, 6, 0);
        let six_hours_ms = 6 * 3_600_000;
        assert!(!should_run(&job, six_hours_ms - 1, None));
        assert!(should_run(&job, six_hours_ms, None));
    }

    #[test]
    fn should_run_skips_disabled() {
        let job = make_job(false, 1, 0);
        assert!(!should_run(&job, 99_999_999, None));
    }

    #[test]
    fn should_run_skips_low_battery() {
        let job = make_job(true, 1, 0);
        assert!(!should_run(&job, 99_999_999, Some(15)));
        assert!(should_run(&job, 99_999_999, Some(20)));
    }

    #[test]
    fn default_jobs_has_four_entries() {
        assert_eq!(default_jobs().len(), 4);
    }

    #[test]
    fn should_run_overdue_by_much() {
        let job = make_job(true, 6, 0);
        assert!(should_run(&job, 999_999_999_999, None));
    }
}
