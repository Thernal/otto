//! The machine's shared things, leased so workers do not each boot their own: an Android emulator and an iOS
//! simulator (one of each at a time — 16 GB of memory), ports for dev servers, and the heavy build slot. A worker
//! asks with `otto lease <kind>` and gives back with `otto release <id>`; a lease whose holder is gone — its process,
//! or its session — is freed, and a device nobody held for 15 minutes is shut down.

use super::Daemon;
use crate::log::{log, now_ms};
use anyhow::{Context, Result, bail};
use std::collections::{HashMap, HashSet};
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;
use tokio::process::Command;
use crate::protocol::{Holder, Resources, Slot};
use tokio::sync::{Mutex, Notify};

const IDLE_SHUTDOWN: i64 = 15 * 60 * 1000;
const BOOT_WAIT: Duration = Duration::from_secs(240);
const PORTS: std::ops::Range<u16> = 8100..9000;
/// A waiter that has not asked again for this long is gone: `otto queue` asks every 15 s, `otto lease --wait` every 20.
const WAITER_STALE: i64 = 60 * 1000;
/// The slots that are waited for, in the order `/resources` shows them.
const SLOTS: [&str; 3] = ["android", "ios", "build"];

#[derive(Debug, Clone)]
struct Lease {
    kind: String,
    id: String,
    holder: String,
    since: i64,
    /// The task (`OTTO_TASK`) of the session that took it.
    task: Option<String>,
    /// The project it works in, named as an inbox message names it; `terminal` when no folder came.
    label: String,
}

/// Who asks for a lease, as the client said.
#[derive(Debug, Clone, Default)]
pub(super) struct Who {
    pub task: Option<String>,
    pub cwd: Option<String>,
    pub project: Option<String>,
}

impl Who {
    /// The client's own naming of the project — it can read the vault, a launchd daemon cannot — else the folder's
    /// project; `terminal` with neither.
    fn label(&self) -> String {
        let named = self.project.clone().filter(|project| !project.is_empty());
        let from_cwd = || self.cwd.as_deref().filter(|cwd| !cwd.is_empty()).map(crate::project::name).filter(|name| !name.is_empty());
        named.or_else(from_cwd).unwrap_or_else(|| "terminal".to_owned())
    }
}

/// A request for a slot that was refused as busy, and not asked for again since `seen - first`.
#[derive(Debug, Clone, PartialEq)]
struct Waiter {
    kind: String,
    holder: String,
    task: Option<String>,
    label: String,
    first: i64,
    seen: i64,
}

#[derive(Default)]
pub struct Leases {
    held: Mutex<Vec<Lease>>,
    waiters: Mutex<Vec<Waiter>>,
    /// Leases or waiters changed: `/resources` is looked at again.
    changed: Notify,
    /// What `/resources` last held, without its time.
    written: Mutex<Option<Resources>>,
    /// Devices the daemon booted, by id, with when their last lease ended.
    booted: Mutex<HashMap<String, (String, Option<i64>)>>,
}

impl Daemon {
    pub(super) async fn lease(&self, action: &str, kind: &str, holder: &str, id: Option<&str>, who: Who) -> Result<String> {
        match action {
            "acquire" => self.acquire(kind, holder, who).await,
            "release" => {
                let id = id.context("which lease: its id")?;
                let mut held = self.leases.held.lock().await;
                let before = held.len();
                held.retain(|lease| lease.id != id);
                if held.len() == before {
                    bail!("no lease {id}");
                }
                drop(held);
                if let Some((_, freed)) = self.leases.booted.lock().await.get_mut(id) {
                    *freed = Some(now_ms());
                }
                self.leases.changed.notify_one();
                Ok(format!("released {id}"))
            }
            "list" => {
                let held = self.leases.held.lock().await;
                if held.is_empty() {
                    return Ok("nothing leased".to_owned());
                }
                Ok(held
                    .iter()
                    .map(|lease| {
                        let minutes = (now_ms() - lease.since) / 60_000;
                        format!("{} {} — {} for {minutes} min", lease.kind, lease.id, lease.holder)
                    })
                    .collect::<Vec<_>>()
                    .join("\n"))
            }
            action => bail!("no action {action}: acquire, release, list"),
        }
    }

    /// Takes the slot, or is refused as busy — and then is a waiter for it, kept until it takes the slot, its holder is
    /// gone, or it stops asking.
    async fn acquire(&self, kind: &str, holder: &str, who: Who) -> Result<String> {
        {
            let mut waiters = self.leases.waiters.lock().await;
            let live = self.sessions.live_ids().await;
            // Who asks is here, whatever the registry says: it keeps its place.
            if drop_stale(&mut waiters, now_ms(), |other| other == holder || holder_alive(other, &live)) {
                self.leases.changed.notify_one();
            }
        }
        let taken = self.take(kind, holder, &who).await;
        if SLOTS.contains(&kind) {
            let mut waiters = self.leases.waiters.lock().await;
            let changed = match &taken {
                Ok(_) => forget(&mut waiters, kind, holder),
                Err(error) if format!("{error:#}").starts_with("busy") => {
                    wait(&mut waiters, Waiter { kind: kind.to_owned(), holder: holder.to_owned(), task: who.task.clone(), label: who.label(), first: now_ms(), seen: now_ms() })
                }
                Err(_) => false,
            };
            if changed {
                self.leases.changed.notify_one();
            }
        }
        taken
    }

    async fn take(&self, kind: &str, holder: &str, who: &Who) -> Result<String> {
        let id = match kind {
            "android" => self.android().await?,
            "ios" => self.ios().await?,
            "port" => self.port().await?,
            "build" => {
                // First come, first served: the slot is the oldest waiter's, free or not.
                let ahead = ahead(&self.leases.waiters.lock().await, kind, holder);
                if ahead > 0 {
                    bail!("busy: queued, {ahead} ahead");
                }
                if let Some(lease) = self.leases.held.lock().await.iter().find(|lease| lease.kind == "build") {
                    bail!("busy: the build slot is {}'s since {} min", lease.holder, (now_ms() - lease.since) / 60_000);
                }
                "build".to_owned()
            }
            kind => bail!("no kind {kind}: android, ios, port, build"),
        };
        let mut held = self.leases.held.lock().await;
        if let Some(lease) = held.iter().find(|lease| lease.id == id) {
            bail!("busy: {id} is {}'s since {} min", lease.holder, (now_ms() - lease.since) / 60_000);
        }
        held.push(Lease {
            kind: kind.to_owned(),
            id: id.clone(),
            holder: holder.to_owned(),
            since: now_ms(),
            task: who.task.clone().filter(|task| !task.is_empty()),
            label: who.label(),
        });
        drop(held);
        if let Some((_, freed)) = self.leases.booted.lock().await.get_mut(&id) {
            *freed = None;
        }
        self.leases.changed.notify_one();
        log!("lease: {kind} {id} to {holder}");
        Ok(id)
    }

    /// `/resources/{macId}` as it stands now.
    pub(super) async fn resources(&self) -> Resources {
        let held = self.leases.held.lock().await;
        let waiters = self.leases.waiters.lock().await;
        node(&held, &waiters, now_ms())
    }

    /// What `holder` holds: `android emulator-5554`, `build build`.
    pub(super) async fn held_by(&self, holder: &str) -> Vec<String> {
        let held = self.leases.held.lock().await;
        held.iter().filter(|lease| lease.holder == holder).map(|lease| format!("{} {}", lease.kind, lease.id)).collect()
    }

    /// A lease that uses adb now — the build slot (`otto queue`, a build) or an emulator — as `adb.rs` says it.
    pub(super) async fn adb_lease(&self) -> Option<String> {
        let held = self.leases.held.lock().await;
        held.iter().find_map(|lease| match lease.kind.as_str() {
            "build" => Some(format!("the build slot ({})", lease.holder)),
            "android" => Some(format!("the emulator lease {} ({})", lease.id, lease.holder)),
            _ => None,
        })
    }

    /// Gives back what `session:<session_id>` holds and waits for: the session ended, or its pane did.
    pub(super) async fn release_session(&self, session_id: &str) {
        let holder = format!("session:{session_id}");
        let waited = {
            let mut waiters = self.leases.waiters.lock().await;
            let before = waiters.len();
            waiters.retain(|waiter| waiter.holder != holder);
            waiters.len() != before
        };
        if waited {
            self.leases.changed.notify_one();
        }
        self.free_where(|lease| lease.holder == holder).await;
    }

    /// Frees the leases of holders that are gone: a process that ended, a session the registry no longer holds.
    async fn free_gone(&self) {
        // Read under the leases' lock, so a lease taken meanwhile is not judged by an older list.
        let mut held = self.leases.held.lock().await;
        let live = self.sessions.live_ids().await;
        let gone: Vec<String> = held.iter().filter(|lease| !holder_alive(&lease.holder, &live)).map(|lease| lease.holder.clone()).collect();
        self.free_in(&mut held, |lease| gone.contains(&lease.holder)).await;
    }

    async fn free_where(&self, gone: impl Fn(&Lease) -> bool) {
        let mut held = self.leases.held.lock().await;
        self.free_in(&mut held, gone).await;
    }

    async fn free_in(&self, held: &mut Vec<Lease>, gone: impl Fn(&Lease) -> bool) {
        let freed: Vec<String> = held.iter().filter(|lease| gone(lease)).map(|lease| lease.id.clone()).collect();
        if freed.is_empty() {
            return;
        }
        held.retain(|lease| !freed.contains(&lease.id));
        for id in freed {
            log!("lease: {id} freed, its holder is gone");
            if let Some((_, since)) = self.leases.booted.lock().await.get_mut(&id) {
                *since = Some(now_ms());
            }
        }
        self.leases.changed.notify_one();
    }

    async fn is_leased(&self, id: &str) -> bool {
        self.leases.held.lock().await.iter().any(|lease| lease.id == id)
    }

    /// A running emulator nobody holds, else a new one — while none runs: one at a time.
    async fn android(&self) -> Result<String> {
        let adb = sdk_tool("platform-tools/adb").context("adb not found (ANDROID_HOME)")?;
        let running = emulators(&adb).await?;
        for serial in &running {
            if !self.is_leased(serial).await {
                return Ok(serial.clone());
            }
        }
        if let Some(serial) = running.first() {
            bail!("busy: the emulator {serial} is leased; one runs at a time — try again later");
        }
        let emulator = sdk_tool("emulator/emulator").context("the emulator not found (ANDROID_HOME)")?;
        let avds = run(&emulator, &["-list-avds"]).await?;
        let avd = avds.lines().map(str::trim).find(|line| !line.is_empty() && !line.starts_with("INFO")).context("no AVD; create one in Android Studio")?;
        log!("lease: booting the emulator {avd}");
        std::process::Command::new(&emulator)
            .args(["-avd", avd, "-no-snapshot-save", "-no-boot-anim"])
            .stdout(std::process::Stdio::null())
            .stderr(std::process::Stdio::null())
            .spawn()
            .context("starting the emulator")?;
        let deadline = tokio::time::Instant::now() + BOOT_WAIT;
        while tokio::time::Instant::now() < deadline {
            tokio::time::sleep(Duration::from_secs(3)).await;
            for serial in emulators(&adb).await.unwrap_or_default() {
                let booted = run(&adb, &["-s", &serial, "shell", "getprop", "sys.boot_completed"]).await.unwrap_or_default();
                if booted.trim() == "1" {
                    self.leases.booted.lock().await.insert(serial.clone(), ("android".to_owned(), None));
                    return Ok(serial);
                }
            }
        }
        bail!("the emulator did not boot in {} s", BOOT_WAIT.as_secs())
    }

    /// A booted simulator nobody holds, else the first available iPhone, booted.
    async fn ios(&self) -> Result<String> {
        let list = run(std::path::Path::new("/usr/bin/xcrun"), &["simctl", "list", "devices", "available", "-j"]).await?;
        let list: serde_json::Value = serde_json::from_str(&list)?;
        let devices: Vec<(String, String, String)> = list["devices"]
            .as_object()
            .into_iter()
            .flat_map(|runtimes| runtimes.values())
            .flat_map(|devices| devices.as_array().into_iter().flatten())
            .filter_map(|device| {
                Some((device["udid"].as_str()?.to_owned(), device["name"].as_str()?.to_owned(), device["state"].as_str()?.to_owned()))
            })
            .collect();
        let booted: Vec<&(String, String, String)> = devices.iter().filter(|(_, _, state)| state == "Booted").collect();
        for (udid, _, _) in &booted {
            if !self.is_leased(udid).await {
                return Ok(udid.clone());
            }
        }
        if let Some((udid, name, _)) = booted.first() {
            bail!("busy: the simulator {name} ({udid}) is leased; one runs at a time — try again later");
        }
        let (udid, name, _) = devices.iter().find(|(_, name, _)| name.starts_with("iPhone")).context("no iPhone simulator")?;
        log!("lease: booting the simulator {name}");
        run(std::path::Path::new("/usr/bin/xcrun"), &["simctl", "boot", udid]).await?;
        run(std::path::Path::new("/usr/bin/xcrun"), &["simctl", "bootstatus", udid, "-b"]).await?;
        self.leases.booted.lock().await.insert(udid.clone(), ("ios".to_owned(), None));
        Ok(udid.clone())
    }

    async fn port(&self) -> Result<String> {
        for port in PORTS {
            let id = port.to_string();
            if self.is_leased(&id).await {
                continue;
            }
            if std::net::TcpListener::bind(("127.0.0.1", port)).is_ok() {
                return Ok(id);
            }
        }
        bail!("no free port in {}..{}", PORTS.start, PORTS.end)
    }
}

/// Every minute: leases of holders gone are freed, devices idle for 15 minutes are shut down.
pub async fn keep(daemon: Arc<Daemon>) {
    loop {
        tokio::time::sleep(Duration::from_secs(60)).await;
        let live = daemon.sessions.live_ids().await;
        let dropped = drop_stale(&mut *daemon.leases.waiters.lock().await, now_ms(), |holder| holder_alive(holder, &live));
        if dropped {
            daemon.leases.changed.notify_one();
        }
        daemon.free_gone().await;
        let idle: Vec<(String, String)> = daemon
            .leases
            .booted
            .lock()
            .await
            .iter()
            .filter(|(_, (_, freed))| freed.is_some_and(|freed| freed + IDLE_SHUTDOWN < now_ms()))
            .map(|(id, (kind, _))| (id.clone(), kind.clone()))
            .collect();
        for (id, kind) in idle {
            log!("lease: shutting {kind} {id} down, idle");
            let result = if kind == "android" {
                match sdk_tool("platform-tools/adb") {
                    Some(adb) => run(&adb, &["-s", &id, "emu", "kill"]).await,
                    None => Ok(String::new()),
                }
            } else {
                run(std::path::Path::new("/usr/bin/xcrun"), &["simctl", "shutdown", &id]).await
            };
            if let Err(error) = result {
                log!("lease: shutting {id} down: {error:#}");
            }
            daemon.leases.booted.lock().await.remove(&id);
        }
    }
}

/// Writes `/resources/{macId}` when the daemon starts and whenever it differs from what was last written; looks again
/// every 5 minutes, which also retries a write that failed.
pub async fn publish(daemon: Arc<Daemon>) {
    loop {
        let resources = daemon.resources().await;
        let is_same = daemon.leases.written.lock().await.as_ref().is_some_and(|written| same(written, &resources));
        if !is_same {
            *daemon.leases.written.lock().await = Some(resources.clone());
            if let Err(error) = daemon.store("resources", Some(&daemon.mac.id), &daemon.mac.id, &format!("resources/{}", daemon.mac.id), Some(&resources)).await {
                log!("resources: {error:#}");
                *daemon.leases.written.lock().await = None;
            }
        }
        let _ = tokio::time::timeout(Duration::from_secs(300), daemon.leases.changed.notified()).await;
    }
}

fn same(a: &Resources, b: &Resources) -> bool {
    Resources { updated_at: 0, ..a.clone() } == Resources { updated_at: 0, ..b.clone() }
}

/// What a Mac lends, from its leases and its waiters. A slot is left out while it is free and nobody waits.
fn node(held: &[Lease], waiters: &[Waiter], now: i64) -> Resources {
    let slot = |kind: &str| {
        let lease = held.iter().find(|lease| lease.kind == kind);
        let waiting = waiters.iter().filter(|waiter| waiter.kind == kind).count() as u32;
        (lease.is_some() || waiting > 0).then(|| Slot {
            holder: lease.map(|lease| Holder { task_id: lease.task.clone(), label: lease.label.clone() }),
            since: lease.map(|lease| lease.since),
            waiting: (waiting > 0).then_some(waiting),
        })
    };
    Resources { android: slot(SLOTS[0]), ios: slot(SLOTS[1]), build: slot(SLOTS[2]), updated_at: now }
}

/// Drops the waiters whose holder is gone or that have not asked for a minute; whether any went.
fn drop_stale(waiters: &mut Vec<Waiter>, now: i64, alive: impl Fn(&str) -> bool) -> bool {
    let before = waiters.len();
    waiters.retain(|waiter| now - waiter.seen <= WAITER_STALE && alive(&waiter.holder));
    waiters.len() != before
}

/// Records a waiter, or refreshes the one of its kind and holder (keeping when it first asked); whether it is new.
fn wait(waiters: &mut Vec<Waiter>, waiter: Waiter) -> bool {
    match waiters.iter_mut().find(|known| known.kind == waiter.kind && known.holder == waiter.holder) {
        Some(known) => {
            known.seen = waiter.seen;
            known.task = waiter.task;
            known.label = waiter.label;
            false
        }
        None => {
            waiters.push(waiter);
            true
        }
    }
}

/// Removes the waiter of `kind` and `holder`, which took the slot; whether there was one.
fn forget(waiters: &mut Vec<Waiter>, kind: &str, holder: &str) -> bool {
    let before = waiters.len();
    waiters.retain(|waiter| !(waiter.kind == kind && waiter.holder == holder));
    waiters.len() != before
}

/// How many asked for `kind` before `holder` did: all of them when it has not asked yet.
fn ahead(waiters: &[Waiter], kind: &str, holder: &str) -> usize {
    let mine = waiters.iter().find(|waiter| waiter.kind == kind && waiter.holder == holder).map_or(i64::MAX, |waiter| waiter.first);
    waiters.iter().filter(|waiter| waiter.kind == kind && waiter.holder != holder && waiter.first < mine).count()
}

/// A holder is `pid:<n>` — alive while that process runs —, `session:<id>` — alive while the registry holds that
/// session (`live`) — or a name, always alive until released.
fn holder_alive(holder: &str, live: &HashSet<String>) -> bool {
    if let Some(session) = holder.strip_prefix("session:") {
        return live.contains(session);
    }
    match holder.strip_prefix("pid:").and_then(|pid| pid.parse::<i32>().ok()) {
        Some(pid) => std::process::Command::new("kill").args(["-0", &pid.to_string()]).status().is_ok_and(|status| status.success()),
        None => true,
    }
}

pub(super) fn sdk_tool(relative: &str) -> Option<PathBuf> {
    let sdk = crate::paths::android_sdk();
    Some(sdk.join(relative)).filter(|path| path.is_file())
}

async fn emulators(adb: &std::path::Path) -> Result<Vec<String>> {
    let devices = run(adb, &["devices"]).await?;
    Ok(devices
        .lines()
        .filter_map(|line| {
            let mut fields = line.split_whitespace();
            let serial = fields.next()?;
            (serial.starts_with("emulator-") && fields.next() == Some("device")).then(|| serial.to_owned())
        })
        .collect())
}

async fn run(program: &std::path::Path, args: &[&str]) -> Result<String> {
    let output = tokio::time::timeout(BOOT_WAIT, Command::new(program).args(args).kill_on_drop(true).output())
        .await
        .context("timed out")??;
    if !output.status.success() {
        bail!("{} {}: {}", program.display(), args.join(" "), String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(String::from_utf8_lossy(&output.stdout).into_owned())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn lease(kind: &str, task: Option<&str>, label: &str, since: i64) -> Lease {
        Lease { kind: kind.into(), id: kind.into(), holder: "pid:1".into(), since, task: task.map(Into::into), label: label.into() }
    }

    fn waiter(kind: &str, holder: &str, first: i64) -> Waiter {
        Waiter { kind: kind.into(), holder: holder.into(), task: None, label: "terminal".into(), first, seen: first }
    }

    #[test]
    fn the_node_shows_holders_and_waiters_and_leaves_out_a_free_slot() {
        let held = [lease("android", Some("t1"), "Shopfront", 10), lease("build", None, "terminal", 20), lease("port", None, "x", 5)];
        let waiters = [waiter("android", "pid:2", 30), waiter("build", "pid:3", 31), waiter("build", "pid:4", 32), waiter("ios", "pid:5", 33)];
        let json = serde_json::to_value(node(&held, &waiters, 99)).unwrap();
        assert_eq!(
            json,
            serde_json::json!({
                "android": { "holder": { "taskId": "t1", "label": "Shopfront" }, "since": 10, "waiting": 1 },
                "ios": { "waiting": 1 },
                "build": { "holder": { "label": "terminal" }, "since": 20, "waiting": 2 },
                "updatedAt": 99
            })
        );
        assert_eq!(serde_json::to_value(node(&[], &[], 7)).unwrap(), serde_json::json!({ "updatedAt": 7 }));
        assert!(node(&[lease("port", None, "x", 1)], &[], 7).build.is_none(), "a port is never shown");
    }

    #[test]
    fn the_oldest_waiter_goes_first() {
        let mut waiters = Vec::new();
        assert!(wait(&mut waiters, waiter("build", "pid:1", 100)));
        assert!(wait(&mut waiters, waiter("build", "pid:2", 200)));
        assert_eq!(ahead(&waiters, "build", "pid:1"), 0);
        assert_eq!(ahead(&waiters, "build", "pid:2"), 1);
        assert_eq!(ahead(&waiters, "build", "pid:3"), 2, "a newcomer is behind both");
        assert_eq!(ahead(&waiters, "android", "pid:3"), 0, "another slot has its own line");
        // Asking again keeps the place and only refreshes the time.
        assert!(!wait(&mut waiters, Waiter { seen: 500, first: 500, ..waiter("build", "pid:1", 0) }));
        assert_eq!((waiters[0].first, waiters[0].seen), (100, 500));
        assert!(forget(&mut waiters, "build", "pid:1"));
        assert_eq!(ahead(&waiters, "build", "pid:2"), 0);
        assert!(!forget(&mut waiters, "build", "pid:1"));
    }

    #[test]
    fn a_dead_or_silent_waiter_is_dropped() {
        let mut waiters = vec![waiter("build", "pid:1", 0), waiter("build", "pid:2", 0), waiter("build", "pid:3", 0)];
        waiters[1].seen = 70_000;
        waiters[2].seen = 70_000;
        // At 100 s: pid:1 asked last at 0 (stale); pid:3 asked recently but its process is gone.
        assert!(drop_stale(&mut waiters, 100_000, |holder| holder != "pid:3"));
        assert_eq!(waiters.iter().map(|waiter| waiter.holder.as_str()).collect::<Vec<_>>(), ["pid:2"]);
        assert!(!drop_stale(&mut waiters, 100_000, |_| true));
    }

    #[tokio::test]
    async fn a_closed_session_frees_its_emulator_lease() {
        let daemon = Daemon::for_test(crate::firebase::Firebase::unreachable(), "m1");
        let session = |id: &str| crate::daemon::ask::Session {
            id: id.into(),
            account_id: "a".into(),
            alias: "personal".into(),
            project: "P".into(),
            about: Default::default(),
        };
        for id in ["s1", "s2"] {
            daemon.track("SessionStart", &session(id), &serde_json::json!({ "cwd": "/tmp" }), None).await;
        }
        let held = |id: &str, holder: &str| Lease { id: id.into(), holder: holder.into(), ..lease("android", None, "P", 1) };
        daemon.leases.held.lock().await.extend([held("emulator-5554", "session:s1"), held("8100", "session:s2"), held("8101", "session:never")]);
        daemon.leases.booted.lock().await.insert("emulator-5554".into(), ("android".into(), None));

        // The registry holds s1 and s2, not the third.
        daemon.free_gone().await;
        assert_eq!(daemon.held_by("session:never").await, Vec::<String>::new());
        assert_eq!(daemon.held_by("session:s1").await, ["android emulator-5554"]);

        daemon.track("SessionEnd", &session("s1"), &serde_json::json!({}), None).await;
        crate::daemon::live::write(&daemon).await;
        assert_eq!(daemon.held_by("session:s1").await, Vec::<String>::new());
        assert!(daemon.leases.booted.lock().await["emulator-5554"].1.is_some(), "idle from now: shut down in 15 min");
        assert_eq!(daemon.held_by("session:s2").await.len(), 1, "another session keeps its own");
    }

    #[test]
    fn the_label_is_the_project_the_client_named_or_the_folder_names() {
        let who = |project: Option<&str>, cwd: Option<&str>| Who { task: None, cwd: cwd.map(Into::into), project: project.map(Into::into) };
        assert_eq!(who(Some("Shopfront"), Some("/x/y")).label(), "Shopfront");
        assert_eq!(who(None, Some("/no-hub-here/Proj")).label(), "Proj");
        assert_eq!(who(None, None).label(), "terminal");
        assert_eq!(who(Some(""), Some("")).label(), "terminal");
    }
}
