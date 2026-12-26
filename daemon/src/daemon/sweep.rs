//! The database has no TTL: every hour the daemon deletes what its reader never collected (`docs/protocol` →
//! Lifetimes). The daemon's own nodes — asks, commands — are also deleted where they are handled; this only
//! catches what a restart left behind.
//!
//! A computer sweeps its own per-computer nodes (`…/{macId}`) and nobody else's: another's go when its daemon runs,
//! or when it is forgotten. The shared nodes are swept by every computer with an Otto: what another deleted first is
//! deleted again, to no effect. Nothing here downloads a node
//! whole — the keys (`shallow`) and the time field of each entry are all that is read, so never a recording, a chunk
//! or a file's data.

use super::Daemon;
use crate::log::{log, now_ms};
use anyhow::Result;
use serde_json::{Map, Value};
use std::collections::{BTreeMap, HashMap, HashSet};
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;
use tokio::time::MissedTickBehavior;

const MINUTE: i64 = 60 * 1000;
const HOUR: i64 = 60 * MINUTE;
const DAY: i64 = 24 * HOUR;

/// Everything the database holds of one computer, as `{node}/{macId}`: what forgetting it deletes.
pub(super) const COMPUTER_NODES: [&str; 13] = [
    "macs", "load", "archive", "events", "resources", "screens", "relay", "live", "commands", "audio", "uploads", "assistant",
    "guestRequests",
];

/// This computer's nodes of entries: (node, the time field, how long after it an entry goes).
const OWN: [(&str, &str, i64); 3] =
    [("live", "updatedAt", 72 * HOUR), ("commands", "expiresAt", 0), ("audio", "createdAt", 10 * MINUTE)];
const SCREEN_AFTER: i64 = MINUTE;
const EVENT_AFTER: i64 = 72 * HOUR;
const RELAY_AFTER: i64 = HOUR;
const UPLOAD_AFTER: i64 = 10 * MINUTE;

/// The shared nodes of entries, likewise.
const SHARED: [(&str, &str, i64); 3] =
    [("pairing", "expiresAt", 0), ("asks", "expiresAt", 0), ("results", "updatedAt", DAY)];
const INBOX_AFTER: i64 = 72 * HOUR;
/// A paired device unseen for this long is told to the owner; only they unpair it.
const DEVICE_AFTER: i64 = 30 * DAY;

/// What one sweep leaves for the next.
pub(super) struct Memory {
    /// The relays already old at the last sweep: their reader has had an hour to take them.
    relays: HashSet<String>,
    /// The chunk count of each old upload that says no `lastChunkAt`, at the last sweep.
    uploads: HashMap<String, usize>,
    /// The file of the devices the owner was told about: each one's `lastSeenAt` then.
    told: PathBuf,
}

impl Memory {
    pub(super) fn at(told: PathBuf) -> Self {
        Self { relays: HashSet::new(), uploads: HashMap::new(), told }
    }
}

pub async fn every_hour(daemon: Arc<Daemon>) {
    let mut memory = Memory::at(crate::paths::config_dir().join("stale-devices.json"));
    let mut interval = tokio::time::interval(Duration::from_secs(60 * 60));
    // Two sweeps are always an hour apart: what the memory keeps counts on it.
    interval.set_missed_tick_behavior(MissedTickBehavior::Delay);
    loop {
        interval.tick().await;
        if let Err(error) = daemon.sweep(&mut memory).await {
            log!("sweep: {error:#}");
        }
    }
}

/// The paths one sweep deletes.
type Gone = Map<String, Value>;

impl Daemon {
    /// One sweep. A node that cannot be read is logged and left for the next; the others are swept all the same.
    async fn sweep(&self, memory: &mut Memory) -> Result<()> {
        let now = now_ms();
        let mac = &self.mac.id;
        let mut gone = Gone::new();
        for (node, field, after) in OWN {
            noted(node, self.expired(&format!("{node}/{mac}"), field, after, now, &mut gone).await);
        }
        noted("events", self.old_event(now, &mut gone).await);
        noted("screens", self.old_screens(now, &mut gone).await);
        noted("relay", self.old_relays(memory, now, &mut gone).await);
        noted("uploads", self.old_uploads(memory, now, &mut gone).await);
        self.end_lost_works(now).await;
        noted("requests", self.old_works(now, &mut gone));
        noted("invitations", self.old_invitations(now, &mut gone).await);
        // The home Otto's daemon sweeps what all computers share; a local Otto's does not.
        let shared = self.assistant.is_here() && !self.assistant.is_local();
        if shared {
            for (node, field, after) in SHARED {
                noted(node, self.expired(node, field, after, now, &mut gone).await);
            }
            noted("inbox", self.old_inbox(now, &mut gone).await);
            noted("files", self.old_files(now, &mut gone).await);
        }
        if !gone.is_empty() {
            log!("sweep: deleting {} node(s)", gone.len());
            self.firebase.patch("", &Value::Object(gone)).await?;
        }
        if shared {
            noted("devices", self.stale_devices(memory, now).await);
        }
        Ok(())
    }

    /// The time at `path`, read alone.
    async fn time(&self, path: &str) -> Result<Option<i64>> {
        Ok(self.firebase.get::<Value>(path).await?.and_then(|value| value.as_i64()))
    }

    /// The entries of `path` whose `field` is more than `after` ago. One with no such field stays.
    async fn expired(&self, path: &str, field: &str, after: i64, now: i64, gone: &mut Gone) -> Result<()> {
        for key in self.firebase.keys(path).await? {
            if self.time(&format!("{path}/{key}/{field}")).await?.is_some_and(|time| time + after < now) {
                gone.insert(format!("{path}/{key}"), Value::Null);
            }
        }
        Ok(())
    }

    /// The invitations of this computer that are over.
    async fn old_invitations(&self, now: i64, gone: &mut Gone) -> Result<()> {
        for node in self.firebase.keys("invitations").await? {
            let path = format!("invitations/{node}");
            let by: Option<String> = self.firebase.get(&format!("{path}/macId")).await?;
            if by.as_deref() == Some(&self.mac.id) && self.time(&format!("{path}/expiresAt")).await?.is_some_and(|end| end < now) {
                gone.insert(path, Value::Null);
            }
        }
        Ok(())
    }

    async fn old_event(&self, now: i64, gone: &mut Gone) -> Result<()> {
        let path = format!("events/{}", self.mac.id);
        if self.time(&format!("{path}/at")).await?.is_some_and(|at| at + EVENT_AFTER < now) {
            gone.insert(path, Value::Null);
        }
        Ok(())
    }

    /// Screens a stopped stream left. A watched one stays however old: an unchanged pane is not written again.
    async fn old_screens(&self, now: i64, gone: &mut Gone) -> Result<()> {
        let path = format!("screens/{}", self.mac.id);
        let mut old = Gone::new();
        self.expired(&path, "at", SCREEN_AFTER, now, &mut old).await?;
        if old.is_empty() {
            return Ok(());
        }
        // Asked after the reads: a watch that came meanwhile counts.
        let watched = self.screens.watched().await;
        old.retain(|node, _| !watched.iter().any(|id| *node == format!("{path}/{id}")));
        gone.extend(old);
        Ok(())
    }

    /// A relay goes once it is old and the sweep before found it old too. One that waited while this computer was off
    /// or asleep is old at once, and the listener takes it within that hour; what stays is what it cannot read.
    async fn old_relays(&self, memory: &mut Memory, now: i64, gone: &mut Gone) -> Result<()> {
        let path = format!("relay/{}", self.mac.id);
        let mut old = Gone::new();
        self.expired(&path, "createdAt", RELAY_AFTER, now, &mut old).await?;
        let before = std::mem::take(&mut memory.relays);
        for node in old.keys() {
            if before.contains(node) {
                gone.insert(node.clone(), Value::Null);
            } else {
                memory.relays.insert(node.clone());
            }
        }
        Ok(())
    }

    /// An upload goes 10 minutes after its newest sign of life: `lastChunkAt`, which the phone writes as it sends
    /// chunks, else `createdAt`. A phone that writes no `lastChunkAt` has its chunks counted instead (their keys
    /// alone): the upload stays while two sweeps find more of them.
    async fn old_uploads(&self, memory: &mut Memory, now: i64, gone: &mut Gone) -> Result<()> {
        let path = format!("uploads/{}", self.mac.id);
        let before = std::mem::take(&mut memory.uploads);
        for id in self.firebase.keys(&path).await? {
            let node = format!("{path}/{id}");
            let created = self.time(&format!("{node}/createdAt")).await?;
            let chunk = self.time(&format!("{node}/lastChunkAt")).await?;
            let Some(newest) = created.max(chunk) else { continue };
            if newest + UPLOAD_AFTER >= now {
                continue;
            }
            if chunk.is_none() {
                let count = self.firebase.keys(&format!("{node}/chunks")).await?.len();
                if count > 0 && before.get(&id) != Some(&count) {
                    memory.uploads.insert(id, count);
                    continue;
                }
            }
            gone.insert(node, Value::Null);
        }
        Ok(())
    }

    /// Each device's messages, oldest first (their keys are push ids, in the order made), up to the first that stays.
    async fn old_inbox(&self, now: i64, gone: &mut Gone) -> Result<()> {
        for device in self.firebase.keys("inbox").await? {
            let mut messages = self.firebase.keys(&format!("inbox/{device}")).await?;
            messages.sort();
            for id in messages {
                let path = format!("inbox/{device}/{id}");
                match self.time(&format!("{path}/createdAt")).await? {
                    Some(created) if created + INBOX_AFTER < now => gone.insert(path, Value::Null),
                    Some(_) => break,
                    None => None,
                };
            }
        }
        Ok(())
    }

    /// Files: a node goes at its `expiresAt` with its data; data whose node is gone is a leftover. The data's keys are
    /// read before the nodes' — a node is written before its data, so a file being written now has its node already.
    async fn old_files(&self, now: i64, gone: &mut Gone) -> Result<()> {
        let data = self.firebase.keys("fileData").await?;
        let files = self.firebase.keys("files").await?;
        for id in &files {
            if self.time(&format!("files/{id}/expiresAt")).await?.is_some_and(|expires| expires < now) {
                gone.insert(format!("files/{id}"), Value::Null);
                gone.insert(format!("fileData/{id}"), Value::Null);
            }
        }
        for id in data.iter().filter(|id| !files.contains(id)) {
            gone.insert(format!("fileData/{id}"), Value::Null);
        }
        Ok(())
    }

    /// Tells the owner, once, of each paired device unseen for 30 days; it stays paired. One seen again and then
    /// gone again is told again.
    async fn stale_devices(&self, memory: &Memory, now: i64) -> Result<()> {
        let mut told: BTreeMap<String, i64> =
            std::fs::read(&memory.told).ok().and_then(|bytes| serde_json::from_slice(&bytes).ok()).unwrap_or_default();
        for id in self.firebase.keys("devices").await? {
            let Some(seen) = self.time(&format!("devices/{id}/lastSeenAt")).await? else { continue };
            if seen + DEVICE_AFTER >= now || told.get(&id) == Some(&seen) {
                continue;
            }
            let name: Option<String> = self.firebase.get(&format!("devices/{id}/name")).await?;
            let name = name.unwrap_or_else(|| id.clone());
            let days = (now - seen) / DAY;
            log!("sweep: the device {name} ({id}) has not been seen for {days} days");
            // Kept before it is told: a record that cannot be written must not tell it every hour.
            told.insert(id.clone(), seen);
            crate::paths::write_atomic(&memory.told, &serde_json::to_vec(&told)?)?;
            let text = format!(
                "{name} has not been seen for {days} days. It is still paired and still gets every message; \
                 `otto unpair {id}` removes it."
            );
            if let Err(error) = self.tell_owner(&text).await {
                log!("sweep: the owner was not told of {id}: {error:#}");
            }
        }
        Ok(())
    }
}

fn noted(node: &str, swept: Result<()>) {
    if let Err(error) = swept {
        log!("sweep: {node}: {error:#}");
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::firebase::testing::Fake;
    use serde_json::json;

    /// A daemon of the computer `m1` on a database holding `tree`; `otto` runs the assistant there or not.
    async fn rig(tree: Value, otto: bool) -> (Arc<Daemon>, Fake, Memory) {
        static RUN: std::sync::atomic::AtomicUsize = std::sync::atomic::AtomicUsize::new(0);
        let run = RUN.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
        let folder = crate::paths::config_dir().join(format!("sweep-{run}"));
        let (firebase, database) = Fake::start(tree).await;
        let mut daemon = Daemon::for_test(firebase, "m1");
        if otto {
            Arc::get_mut(&mut daemon).unwrap().assistant = super::super::assistant::Assistant::for_test(folder.join("chat.jsonl"));
        }
        (daemon, database, Memory::at(folder.join("stale-devices.json")))
    }

    fn ago(millis: i64) -> i64 {
        now_ms() - millis
    }

    #[tokio::test]
    async fn a_stale_screen_is_swept_and_a_fresh_or_watched_one_stays() {
        let tree = json!({
            "screens": {
                "m1": { "old": { "text": "x", "at": ago(2 * MINUTE) }, "new": { "text": "y", "at": ago(1000) } },
                "m2": { "theirs": { "text": "z", "at": ago(DAY) } },
            },
        });
        let (daemon, database, mut memory) = rig(tree, true).await;
        daemon.sweep(&mut memory).await.unwrap();
        assert!(database.at("screens/m1/old").is_null());
        assert!(!database.at("screens/m1/new").is_null());
        assert!(!database.at("screens/m2/theirs").is_null(), "another computer's is its own to sweep");
    }

    #[tokio::test]
    async fn a_slow_upload_with_a_recent_chunk_is_kept() {
        let tree = json!({ "uploads": { "m1": {
            "slow": { "createdAt": ago(HOUR), "lastChunkAt": ago(MINUTE), "chunkCount": 80, "chunks": { "000": "AA" } },
            "left": { "createdAt": ago(HOUR), "lastChunkAt": ago(11 * MINUTE), "chunkCount": 80, "chunks": { "000": "AA" } },
            "photo": { "createdAt": ago(11 * MINUTE), "data": "AAAA" },
            "new": { "createdAt": ago(MINUTE), "data": "AAAA" },
            "empty": { "createdAt": ago(HOUR), "chunkCount": 2 },
            "growing": { "createdAt": ago(HOUR), "chunkCount": 80, "chunks": { "000": "AA" } },
            "stalled": { "createdAt": ago(HOUR), "chunkCount": 80, "chunks": { "000": "AA" } },
        } } });
        let (daemon, database, mut memory) = rig(tree, false).await;
        daemon.sweep(&mut memory).await.unwrap();
        for (id, stays) in [("slow", true), ("left", false), ("photo", false), ("new", true), ("empty", false), ("growing", true), ("stalled", true)] {
            assert_eq!(!database.at(&format!("uploads/m1/{id}")).is_null(), stays, "{id} at the first sweep");
        }
        database.set("uploads/m1/growing/chunks/001", json!("BB"));
        daemon.sweep(&mut memory).await.unwrap();
        assert!(!database.at("uploads/m1/growing").is_null(), "more chunks since the last sweep");
        assert!(database.at("uploads/m1/stalled").is_null(), "no more chunks since the last sweep");
        daemon.sweep(&mut memory).await.unwrap();
        assert!(database.at("uploads/m1/growing").is_null());
        assert!(!database.at("uploads/m1/slow").is_null());
    }

    #[tokio::test]
    async fn an_old_relay_goes_only_at_the_second_sweep_that_finds_it() {
        let tree = json!({ "relay": { "m1": { "old": { "createdAt": ago(2 * HOUR) }, "new": { "createdAt": ago(MINUTE) } } } });
        let (daemon, database, mut memory) = rig(tree, false).await;
        daemon.sweep(&mut memory).await.unwrap();
        assert!(!database.at("relay/m1/old").is_null(), "its listener has not had its hour");
        daemon.sweep(&mut memory).await.unwrap();
        assert!(database.at("relay/m1/old").is_null());
        assert!(!database.at("relay/m1/new").is_null());
    }

    /// One old and one new entry of everything the sweep looks at.
    fn everything() -> Value {
        let (old, new) = (ago(40 * DAY), now_ms() + HOUR);
        let pair = |field: &str| json!({ "a": { field: old, "data": "A" }, "b": { field: new, "data": "B" } });
        json!({
            "live": { "m1": pair("updatedAt"), "m2": pair("updatedAt") },
            "commands": { "m1": pair("expiresAt"), "m2": pair("expiresAt") },
            "audio": { "m1": pair("createdAt"), "m2": pair("createdAt") },
            "uploads": { "m1": pair("createdAt"), "m2": pair("createdAt") },
            "events": { "m1": { "at": old }, "m2": { "at": old } },
            "pairing": pair("expiresAt"),
            "asks": pair("expiresAt"),
            "results": pair("updatedAt"),
            "inbox": { "d1": pair("createdAt") },
            "files": pair("expiresAt"),
            "fileData": { "a": ["AA"], "b": ["BB"], "left": ["CC"] },
        })
    }

    const SHARED_OLD: [&str; 7] =
        ["pairing/a", "asks/a", "results/a", "inbox/d1/a", "files/a", "fileData/a", "fileData/left"];
    const OWN_OLD: [&str; 5] = ["live/m1/a", "commands/m1/a", "audio/m1/a", "uploads/m1/a", "events/m1"];

    #[tokio::test]
    async fn ottos_computer_sweeps_its_own_nodes_and_the_shared_ones() {
        let (daemon, database, mut memory) = rig(everything(), true).await;
        daemon.sweep(&mut memory).await.unwrap();
        for path in OWN_OLD.iter().chain(&SHARED_OLD) {
            assert!(database.at(path).is_null(), "{path}");
        }
        for path in ["live/m1/b", "asks/b", "inbox/d1/b", "files/b", "fileData/b", "live/m2/a", "events/m2", "uploads/m2/a"] {
            assert!(!database.at(path).is_null(), "{path}");
        }
    }

    #[tokio::test]
    async fn another_computer_leaves_the_shared_nodes() {
        let (daemon, database, mut memory) = rig(everything(), false).await;
        daemon.sweep(&mut memory).await.unwrap();
        for path in OWN_OLD {
            assert!(database.at(path).is_null(), "{path}");
        }
        for path in SHARED_OLD {
            assert!(!database.at(path).is_null(), "{path}");
        }
    }

    #[tokio::test]
    async fn a_sweep_reads_keys_and_times_alone() {
        let mut tree = everything();
        tree["screens"] = json!({ "m1": { "s": { "text": "x", "at": 1 } } });
        tree["relay"] = json!({ "m1": { "r": { "createdAt": 1, "text": "x" } } });
        tree["uploads"]["m1"]["c"] = json!({ "createdAt": 1, "chunks": { "000": "AA" } });
        let (daemon, database, mut memory) = rig(tree, true).await;
        daemon.sweep(&mut memory).await.unwrap();
        let times = ["createdAt", "lastChunkAt", "updatedAt", "expiresAt", "at", "lastSeenAt"];
        let reads = database.reads();
        assert!(!reads.is_empty());
        for (path, shallow) in &reads {
            let last = path.rsplit('/').next().unwrap_or_default();
            assert!(*shallow || times.contains(&last), "{path} was downloaded");
        }
        assert!(reads.contains(&("uploads/m1/c/chunks".to_owned(), true)));
    }

    #[tokio::test]
    async fn a_device_unseen_for_30_days_is_told_once_and_kept() {
        let tree = json!({ "devices": {
            "d1": { "name": "Old Pixel", "platform": "android", "publicKey": "k", "pairedAt": 1, "lastSeenAt": ago(31 * DAY) },
            "d2": { "name": "Pixel", "platform": "android", "publicKey": "k", "pairedAt": 1, "lastSeenAt": ago(29 * DAY) },
        } });
        let (daemon, database, mut memory) = rig(tree, true).await;
        let told = |database: &Fake| database.at("inbox/d2").as_object().map_or(0, |messages| messages.len());
        daemon.sweep(&mut memory).await.unwrap();
        assert_eq!(told(&database), 1);
        let message = database.at("inbox/d2").as_object().unwrap().values().next().unwrap().clone();
        assert!(message["text"].as_str().unwrap().starts_with("Old Pixel has not been seen for 31 days"), "{message}");
        // The next sweep, and a daemon that starts again, say nothing more.
        daemon.sweep(&mut memory).await.unwrap();
        let mut again = Memory::at(memory.told.clone());
        daemon.sweep(&mut again).await.unwrap();
        assert_eq!(told(&database), 1);
        assert!(!database.at("devices/d1").is_null());
    }
}
