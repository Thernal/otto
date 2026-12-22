//! The daemon's own settings, `~/.config/otto/daemon.json`, on any Mac — read each time they are used, so a change
//! needs no restart; a missing file, or a missing field, is the default:
//! `{ "resumeSessions": true, "workerSilentMinutes": 15, "adbHeal": true, "phones": [], "load": { "budget": 8,
//! "fiveHourStops": 70, "weeklyHalves": 85, "weeklyStops": 95, "freeMemory": 25 }, "builds": { "watch": true,
//! "countOutside": true, "commands": [] }, "dashboard": { "hiddenAccounts": [] }, "worktrees": { "link": [], "copy": [],
//! "leave": [], "projects": {} }, "accounts": {}, "updates": true }`.

use crate::log::log;
use serde::Deserialize;
use std::collections::BTreeMap;
use std::time::Duration;

#[derive(Debug, Clone, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct Settings {
    /// After a network drop, sessions that are not Otto's workers are resumed too (Otto's own and its workers
    /// always are).
    pub resume_sessions: bool,
    /// A worker working with no step this long is shown to Otto.
    pub worker_silent_minutes: u64,
    /// A phone on USB that adb lost has its adb server restarted (`adb.rs`).
    pub adb_heal: bool,
    /// Phones known by their USB serial number or product name: on USB even when their USB mode hides adb's
    /// interface.
    pub phones: Vec<String>,
    /// The load budget and the gates on Otto's starts (`load.rs`).
    pub load: Gates,
    /// The builds read from the computer's processes (`builds.rs`).
    pub builds: Builds,
    /// The Load screen in cmux (`cmux/panel.rs`).
    pub dashboard: Dashboard,
    /// What a new worktree shares with its checkout (`worktree.rs`).
    pub worktrees: Worktrees,
    /// The owner's Claude Code accounts, each name with its config folder, `~/.claude` among them if they like; empty,
    /// every `~/.claude-<name>` is one (`crate::accounts`).
    pub accounts: BTreeMap<String, String>,
    /// The repo is looked at once a day for a newer Otto (`update.rs`).
    pub updates: bool,
}

/// The registry of what git ignores in a checkout and a worktree of it is given all the same, or is not. No folder's
/// name is Otto's own: which one holds the notes is each user's habit.
#[derive(Debug, Clone, Default, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct Worktrees {
    #[serde(flatten)]
    pub everywhere: Shared,
    /// The same lists for the checkouts in one folder (`~/Projects/shopfront`), added to the general ones; for the same
    /// path the closest folder's word wins.
    pub projects: BTreeMap<String, Shared>,
}

/// Paths in the checkout, from its top.
#[derive(Debug, Clone, Default, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct Shared {
    /// Folders the worktree gets a link to, so every agent of the repo reads and writes the same one.
    pub link: Vec<String>,
    /// Files and folders copied though git ignores the folder whole.
    pub copy: Vec<String>,
    /// Files and folders never copied.
    pub leave: Vec<String>,
}

#[derive(Debug, Clone, Default, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct Dashboard {
    /// Aliases whose account the Load screen leaves out: one not in use ("client").
    pub hidden_accounts: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct Builds {
    /// The processes are read for builds at all: off, no agent is building and no build is in `/load`.
    pub watch: bool,
    /// A build no agent started (one run in a terminal of the owner's) counts in the computer's load, heavy.
    pub count_outside: bool,
    /// More commands that are builds, past Gradle, Cargo, Xcode, Docker, Flutter and Swift: each a program and its
    /// first words ("make", "npm run build", "bazel build"), which a build of it is shown by.
    pub commands: Vec<String>,
}

impl Default for Builds {
    fn default() -> Self {
        Builds { watch: true, count_outside: true, commands: Vec::new() }
    }
}

#[derive(Debug, Clone, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct Gates {
    /// The points the computer's agents may hold: light 1, normal 2, heavy 3.
    pub budget: u32,
    /// Past this share of an account's 5 hours, nothing new from Otto on it.
    pub five_hour_stops: i64,
    /// Past this share of its week the budget halves.
    pub weekly_halves: i64,
    /// Past this one, nothing new from Otto on it.
    pub weekly_stops: i64,
    /// Under this share of memory free, nothing heavy starts.
    pub free_memory: u32,
}

impl Default for Gates {
    fn default() -> Self {
        Gates { budget: 8, five_hour_stops: 70, weekly_halves: 85, weekly_stops: 95, free_memory: 25 }
    }
}

impl Default for Settings {
    fn default() -> Self {
        Settings {
            resume_sessions: true,
            worker_silent_minutes: 15,
            adb_heal: true,
            phones: Vec::new(),
            load: Gates::default(),
            builds: Builds::default(),
            dashboard: Dashboard::default(),
            worktrees: Worktrees::default(),
            accounts: BTreeMap::new(),
            updates: true,
        }
    }
}

impl Settings {
    /// `workerSilentMinutes`; `OTTO_SILENT_AFTER`, in seconds, replaces it, for the tests.
    pub fn worker_silent(&self) -> Duration {
        match std::env::var("OTTO_SILENT_AFTER").ok().and_then(|seconds| seconds.parse().ok()) {
            Some(seconds) => Duration::from_secs(seconds),
            None => Duration::from_secs(self.worker_silent_minutes.max(1) * 60),
        }
    }
}

pub fn path() -> std::path::PathBuf {
    crate::paths::config_dir().join("daemon.json")
}

pub fn settings() -> Settings {
    let Ok(bytes) = std::fs::read(path()) else { return Settings::default() };
    serde_json::from_slice(&bytes).unwrap_or_else(|error| {
        log!("settings: {} is not read, the defaults hold: {error}", path().display());
        Settings::default()
    })
}

#[cfg(test)]
mod tests {
    use super::Settings;

    #[test]
    fn a_setting_left_out_keeps_its_default() {
        let settings: Settings = serde_json::from_str(r#"{ "resumeSessions": false }"#).unwrap();
        assert_eq!(settings, Settings { resume_sessions: false, ..Settings::default() });
        let settings: Settings = serde_json::from_str(r#"{ "adbHeal": false, "phones": ["SERIAL0123456789"] }"#).unwrap();
        assert!(!settings.adb_heal);
        assert_eq!(settings.phones, ["SERIAL0123456789"]);
        let settings: Settings = serde_json::from_str("{}").unwrap();
        assert_eq!(settings, Settings::default());
        assert!(settings.resume_sessions);
        let settings: Settings = serde_json::from_str(r#"{ "load": { "budget": 12 } }"#).unwrap();
        assert_eq!(settings.load, super::Gates { budget: 12, ..super::Gates::default() });
        let settings: Settings = serde_json::from_str(r#"{ "builds": { "countOutside": false, "commands": ["make"] } }"#).unwrap();
        let builds = super::Builds { watch: true, count_outside: false, commands: vec!["make".into()] };
        assert_eq!(settings.builds, builds);
        let settings: Settings = serde_json::from_str(r#"{ "dashboard": { "hiddenAccounts": ["client"] } }"#).unwrap();
        assert_eq!(settings.dashboard.hidden_accounts, ["client"]);
        let settings: Settings =
            serde_json::from_str(r#"{ "worktrees": { "link": [".notes"], "projects": { "~/shop": { "leave": [".env"] } } } }"#).unwrap();
        assert_eq!(settings.worktrees.everywhere, super::Shared { link: vec![".notes".into()], ..Default::default() });
        assert_eq!(settings.worktrees.projects["~/shop"].leave, [".env"]);
    }
}
