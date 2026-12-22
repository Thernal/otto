//! A command's last result — `/results/{commandId}` for a phone, a `result` relay for a desktop — whose command ran
//! already, so it cannot be asked for again: kept in `~/.config/otto/results-pending.json` until the database takes
//! it, tried again with a growing wait, across restarts too. Each is a write of the same value to the same path, so a
//! try that arrived and was not heard of does no harm.

use super::Daemon;
use crate::log::{log, now_ms};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::collections::BTreeMap;
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::{Mutex, Notify};

/// The first and the longest wait between two rounds of tries.
const FIRST: Duration = Duration::from_secs(1);
const MOST: Duration = Duration::from_secs(60);
/// How long a result is worth writing: the phone's is swept after a day, a relayed one's caller is long gone after an
/// hour.
pub(super) const PHONE_KEPT: i64 = 24 * 60 * 60 * 1000;
pub(super) const RELAY_KEPT: i64 = 60 * 60 * 1000;

#[derive(Clone, Serialize, Deserialize)]
struct Pending {
    value: Value,
    /// Past this it is dropped.
    until: i64,
}

pub struct Outbox {
    /// By the path each is written to.
    pending: Mutex<BTreeMap<String, Pending>>,
    file: PathBuf,
    /// A write that failed waits.
    waits: Notify,
}

impl Default for Outbox {
    fn default() -> Self {
        Self::at(crate::paths::config_dir().join("results-pending.json"))
    }
}

impl Outbox {
    pub(super) fn at(file: PathBuf) -> Self {
        let pending = match std::fs::read(&file) {
            Ok(json) => serde_json::from_slice(&json).unwrap_or_else(|error| {
                log!("results: {} does not parse ({error}), set aside", file.display());
                crate::paths::set_aside(&file);
                BTreeMap::new()
            }),
            Err(_) => BTreeMap::new(),
        };
        Self { pending: Mutex::new(pending), file, waits: Notify::new() }
    }

    fn save(&self, pending: &BTreeMap<String, Pending>) {
        let written = serde_json::to_vec(pending)
            .map_err(anyhow::Error::from)
            .and_then(|json| Ok(crate::paths::write_atomic(&self.file, &json)?));
        if let Err(error) = written {
            log!("results: {}: {error:#}", self.file.display());
        }
    }

    async fn drop_one(&self, path: &str) {
        let mut pending = self.pending.lock().await;
        if pending.remove(path).is_some() {
            self.save(&pending);
        }
    }
}

/// Writes what is left, from the daemon's start on.
pub async fn keep(daemon: Arc<Daemon>) {
    let mut wait = FIRST;
    loop {
        if daemon.flush_results().await {
            wait = FIRST;
            daemon.outbox.waits.notified().await;
        } else {
            tokio::time::sleep(wait).await;
            wait = (wait * 2).min(MOST);
        }
    }
}

impl Daemon {
    /// Writes `value` to `path`, now or — kept for `life` ms — once the database takes it.
    pub(super) async fn write_later(&self, path: String, value: Value, life: i64) {
        {
            let mut pending = self.outbox.pending.lock().await;
            pending.insert(path.clone(), Pending { value: value.clone(), until: now_ms() + life });
            self.outbox.save(&pending);
        }
        match self.firebase.put(&path, &value).await {
            Ok(()) => self.outbox.drop_one(&path).await,
            Err(error) => {
                log!("results: {path} not written, trying again: {error:#}");
                self.outbox.waits.notify_one();
            }
        }
    }

    /// One try at everything that waits; whether nothing is left.
    pub(super) async fn flush_results(&self) -> bool {
        let waiting = self.outbox.pending.lock().await.clone();
        let mut empty = true;
        for (path, one) in waiting {
            if one.until < now_ms() {
                log!("results: {path} given up");
                self.outbox.drop_one(&path).await;
                continue;
            }
            match self.firebase.put(&path, &one.value).await {
                Ok(()) => self.outbox.drop_one(&path).await,
                Err(_) => empty = false,
            }
        }
        empty
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::firebase::testing::Fake;
    use serde_json::json;

    #[tokio::test]
    async fn a_result_not_written_waits_on_disk_and_is_written_after_a_restart() {
        let (firebase, database) = Fake::start(json!({})).await;
        let daemon = Daemon::for_test(firebase.clone(), "m1");
        database.refuse_path("results");
        daemon.write_later("results/c1".to_owned(), json!({ "state": "done" }), PHONE_KEPT).await;
        daemon.write_later("results/old".to_owned(), json!({ "state": "done" }), -1).await;
        assert!(!daemon.flush_results().await);
        assert!(database.at("results").is_null());

        let mut restarted = Daemon::for_test(firebase, "m1");
        Arc::get_mut(&mut restarted).unwrap().outbox = Outbox::at(daemon.outbox.file.clone());
        database.accept_paths();
        assert!(restarted.flush_results().await);
        assert_eq!(database.at("results/c1/state"), "done");
        assert!(database.at("results/old").is_null(), "past its life it is dropped");
        assert!(Outbox::at(daemon.outbox.file.clone()).pending.lock().await.is_empty());
    }
}
