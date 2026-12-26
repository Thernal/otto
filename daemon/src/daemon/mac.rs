//! This computer in `/macs` (`docs/protocol` → Computers, phones and accounts): its id and its name, each made once and
//! kept, its platform, its aliases.

use super::Daemon;
use super::sweep::COMPUTER_NODES;
use crate::log::{log, now_ms};
use crate::protocol::{Computer, Mac, Named};
use anyhow::{Context, Result};
use base64::Engine;
use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use std::process::Command;
use std::sync::Arc;
use std::time::Duration;

const REFRESH: Duration = Duration::from_secs(5 * 60);
/// A computer not seen for this long is offline, and may be forgotten.
const GONE_AFTER: Duration = Duration::from_secs(11 * 60);
/// No keyboard or mouse input for this long: nobody is at the Mac.
pub const AWAY: Duration = Duration::from_secs(60);
/// Idle time only grows with the clock, so [`away`] could sleep until it is due; a short look keeps the tests quick.
const AWAY_CHECK: Duration = Duration::from_secs(5);

pub struct ThisMac {
    pub id: String,
    pub platform: Computer,
    /// The OS's own computer name, shown small.
    pub host: String,
    name: std::sync::RwLock<(String, Named)>,
}

/// `~/.config/otto/device.json`: this computer's own name.
#[derive(serde::Serialize, serde::Deserialize)]
struct Kept {
    name: String,
    named: Named,
}

impl ThisMac {
    /// The id kept in `~/.config/otto/mac-id` and the name in `device.json`, each made the first time — the name a default
    /// that no name in `taken` (the owner's other devices) equals.
    pub fn load(taken: &[String]) -> Result<Self> {
        let path = crate::paths::mac_id();
        let kept = std::fs::read_to_string(&path).map(|id| id.trim().to_owned()).unwrap_or_default();
        let id = if kept.is_empty() {
            let id = URL_SAFE_NO_PAD.encode(rand::random::<[u8; 12]>());
            crate::paths::write_atomic(&path, format!("{id}\n").as_bytes()).with_context(|| format!("writing {}", path.display()))?;
            id
        } else {
            kept
        };
        let name = match read_name() {
            Some(kept) => (kept.name, kept.named),
            None => {
                let name = crate::names::default_name(taken);
                write_name(&name, Named::Default)?;
                (name, Named::Default)
            }
        };
        Ok(Self { id, platform: Computer::here(), host: computer_name(), name: std::sync::RwLock::new(name) })
    }

    #[cfg(test)]
    pub fn for_test(id: &str) -> Self {
        Self {
            id: id.to_owned(),
            platform: Computer::here(),
            host: "test".to_owned(),
            name: std::sync::RwLock::new(("Test Mac".to_owned(), Named::Default)),
        }
    }

    /// Whether the name is still to be made, which is when the other devices' names are worth reading.
    pub fn nameless() -> bool {
        read_name().is_none()
    }

    pub fn name(&self) -> String {
        self.name.read().map(|name| name.0.clone()).unwrap_or_default()
    }

    pub fn named(&self) -> Named {
        self.name.read().map(|name| name.1).unwrap_or(Named::Chosen)
    }

    /// The owner's new name, kept in `device.json` first.
    pub fn rename(&self, name: &str) -> Result<()> {
        write_name(name, Named::Chosen)?;
        if let Ok(mut current) = self.name.write() {
            *current = (name.to_owned(), Named::Chosen);
        }
        Ok(())
    }
}

fn read_name() -> Option<Kept> {
    let kept: Kept = serde_json::from_str(&std::fs::read_to_string(crate::paths::device()).ok()?).ok()?;
    Some(Kept { name: crate::names::valid(&kept.name).ok()?, named: kept.named })
}

fn write_name(name: &str, named: Named) -> Result<()> {
    let path = crate::paths::device();
    let text = serde_json::to_string_pretty(&Kept { name: name.to_owned(), named })?;
    crate::paths::write_atomic(&path, format!("{text}\n").as_bytes()).with_context(|| format!("writing {}", path.display()))
}

/// The name the OS gives the computer: Finder's and AirDrop's on a Mac, else its host name.
fn computer_name() -> String {
    let named = |program: &str, arguments: &[&str]| {
        let output = Command::new(program).args(arguments).output().ok().filter(|output| output.status.success())?;
        Some(String::from_utf8_lossy(&output.stdout).trim().to_owned()).filter(|name| !name.is_empty())
    };
    let kernel_name = || Some(std::fs::read_to_string("/etc/hostname").ok()?.trim().to_owned()).filter(|name| !name.is_empty());
    let mac = || named("scutil", &["--get", "ComputerName"]);
    let system = || named("hostname", &["-s"]).or_else(|| named("hostname", &[])).or_else(kernel_name);
    if cfg!(target_os = "macos") { mac().or_else(system) } else { system() }.unwrap_or_else(|| "computer".to_owned())
}

/// How long nobody has used the computer's keyboard or mouse; zero when it cannot be read, as if someone were there.
/// `OTTO_IDLE_FILE` holds it in seconds instead, for the tests.
pub async fn idle() -> Duration {
    // Whoever is at the computer is the first Otto's owner: another's is always away, at the phone.
    if crate::paths::instance().is_some() {
        return AWAY;
    }
    tokio::task::spawn_blocking(|| {
        if let Some(path) = std::env::var_os("OTTO_IDLE_FILE") {
            let seconds = std::fs::read_to_string(path).ok().and_then(|seconds| seconds.trim().parse().ok());
            return Duration::from_secs(seconds.unwrap_or_default());
        }
        system_idle()
    })
    .await
    .unwrap_or_default()
}

/// A Mac: IOKit's `HIDIdleTime`, in nanoseconds.
#[cfg(target_os = "macos")]
fn system_idle() -> Duration {
    let output = Command::new("ioreg").args(["-c", "IOHIDSystem", "-d", "4", "-r", "-k", "HIDIdleTime"]).output();
    Duration::from_nanos(output.ok().and_then(|output| hid_idle_time(&String::from_utf8_lossy(&output.stdout))).unwrap_or_default())
}

#[cfg_attr(not(target_os = "macos"), allow(dead_code))]
fn hid_idle_time(ioreg: &str) -> Option<u64> {
    ioreg.lines().find_map(|line| line.split_once("\"HIDIdleTime\" = ")?.1.trim().parse().ok())
}

/// Linux: with no display (`DISPLAY`, `WAYLAND_DISPLAY`) nobody sits at it — away for good; with one, X's `xprintidle`
/// (milliseconds) or GNOME's idle monitor, else unknown, which is as if someone were there. The daemon in WSL2
/// (`Computer::Windows`) cannot see Windows' input at all: unknown.
#[cfg(not(target_os = "macos"))]
fn system_idle() -> Duration {
    let display = ["DISPLAY", "WAYLAND_DISPLAY"].iter().any(|name| std::env::var_os(name).is_some_and(|value| !value.is_empty()));
    let ask = |program: &str, arguments: &[&str]| {
        let output = Command::new(program).args(arguments).output().ok().filter(|output| output.status.success())?;
        Some(String::from_utf8_lossy(&output.stdout).into_owned())
    };
    linux_idle(
        Computer::here(),
        display,
        || ask("xprintidle", &[]),
        || {
            ask(
                "gdbus",
                &[
                    "call", "--session", "--dest", "org.gnome.Mutter.IdleMonitor", "--object-path",
                    "/org/gnome/Mutter/IdleMonitor/Core", "--method", "org.gnome.Mutter.IdleMonitor.GetIdletime",
                ],
            )
        },
    )
}

/// [`system_idle`] on Linux, with what it can ask passed in.
#[cfg_attr(target_os = "macos", allow(dead_code))]
fn linux_idle(
    computer: Computer,
    display: bool,
    xprintidle: impl FnOnce() -> Option<String>,
    mutter: impl FnOnce() -> Option<String>,
) -> Duration {
    if computer == Computer::Windows {
        return Duration::ZERO;
    }
    if !display {
        // Nobody is at a computer with no display: away for as long as it runs.
        return Duration::from_secs(u32::MAX.into());
    }
    let milliseconds = xprintidle().and_then(|text| text.trim().parse::<u64>().ok()).or_else(|| {
        // `(uint64 4321,)`
        let text = mutter()?;
        text.split("uint64 ").nth(1)?.split(|c: char| !c.is_ascii_digit()).next()?.parse().ok()
    });
    Duration::from_millis(milliseconds.unwrap_or_default())
}

/// Resolves once nobody has used the Mac for [`AWAY`].
pub async fn away() {
    loop {
        let idle = idle().await;
        if idle >= AWAY {
            return;
        }
        tokio::time::sleep((AWAY - idle).min(AWAY_CHECK)).await;
    }
}

/// Resolves when someone uses the Mac again: its idle time goes down.
pub async fn used_again() {
    let mut before = idle().await;
    loop {
        tokio::time::sleep(Duration::from_secs(1)).await;
        let now = idle().await;
        if now < before {
            return;
        }
        before = now;
    }
}

/// Writes this Mac into `/macs` now and every 5 minutes: `lastSeenAt` says it runs, `aliases` follow new ones, and
/// `keys` its public keys — read again each time while the Keychain refuses them (it may have been locked).
pub async fn keep_registered(daemon: Arc<Daemon>) {
    let mut interval = tokio::time::interval(REFRESH);
    loop {
        interval.tick().await;
        if daemon.seal.keys().is_none() {
            let loading = daemon.clone();
            let _ = tokio::task::spawn_blocking(move || loading.seal.load(&loading.mac.id)).await;
        }
        daemon.register().await;
    }
}

impl Daemon {
    /// This computer's entry in `/macs`, as it is now.
    pub(super) async fn register(&self) {
        let mac = Mac {
            name: self.mac.name(),
            named: Some(self.mac.named()),
            platform: Some(self.mac.platform),
            host: Some(self.mac.host.clone()),
            aliases: crate::accounts::aliases(),
            started_at: self.started_at,
            last_seen_at: now_ms(),
            keys: self.seal.status().ok(),
            test_phone: self.adb.lock().await.test_phone.clone(),
        };
        if let Err(error) = self.store("macs", Some(&self.mac.id), &self.mac.id, &format!("macs/{}", self.mac.id), Some(&mac)).await {
            log!("macs: {error:#}");
        }
    }
}

impl Daemon {
    /// The computer's own name from now on — `device.json` and `/macs/{macId}` at once (`named: chosen`); a name that
    /// breaks the rules is refused with the reason. Answers the name as kept.
    pub(super) async fn rename_this(&self, name: &str) -> Result<String> {
        let name = crate::names::valid(name).map_err(anyhow::Error::msg)?;
        self.mac.rename(&name)?;
        let update = serde_json::json!({ "name": name, "named": Named::Chosen });
        self.merge_local("macs", Some(&self.mac.id), &self.mac.id, &update);
        self.firebase.patch(&format!("macs/{}", self.mac.id), &update).await?;
        log!("renamed this computer to {name}");
        Ok(name)
    }

    /// A phone's name, written by the owner's desktop app through this daemon.
    pub(super) async fn rename_device(&self, device_id: &str, name: &str) -> Result<String> {
        let name = crate::names::valid(name).map_err(anyhow::Error::msg)?;
        if self.firebase.get::<serde_json::Value>(&format!("devices/{device_id}")).await?.is_none() {
            anyhow::bail!("no paired device {device_id}");
        }
        let update = serde_json::json!({ "name": name, "named": Named::Chosen });
        self.merge_local("devices", None, device_id, &update);
        self.firebase.patch(&format!("devices/{device_id}"), &update).await?;
        log!("renamed {device_id} to {name}");
        Ok(name)
    }

    /// `deviceAdd`: a desktop with no daemon on its computer is added as a device (`platform: desktop`, no `fcmToken`),
    /// by a phone's signed command — the phone has the desktop's public key from its QR. Only a paired phone adds one:
    /// a desktop cannot add another, and an unsigned command has no device.
    pub(super) async fn add_device(
        &self,
        from: &crate::protocol::Command,
        device_id: &str,
        public_key: &str,
        name: &str,
        platform: &str,
    ) -> Result<String> {
        use crate::protocol::{Device, Platform};
        if platform != "desktop" {
            anyhow::bail!("deviceAdd adds a desktop, not {platform:?}");
        }
        let signer = self.trust.device(&from.device_id);
        if signer.is_none_or(|signer| signer.platform == Platform::Desktop) {
            anyhow::bail!("only a paired phone adds a device");
        }
        if device_id.is_empty() || device_id.len() > 64 || device_id.contains(['/', '.', '#', '$', '[', ']']) {
            anyhow::bail!("{device_id:?} is no device id");
        }
        if !super::command::is_public_key(public_key) {
            anyhow::bail!("the public key is not a base64 P-256 key");
        }
        let name = crate::names::valid(name).map_err(anyhow::Error::msg)?;
        let path = format!("devices/{device_id}");
        if let Some(there) = self.firebase.get::<Device>(&path).await? {
            // Added at another computer of the owner's just now: here it is trusted, no more.
            if there.public_key != public_key {
                anyhow::bail!("{device_id} is a device already");
            }
            self.trust.trust_device(device_id, &there)?;
            log!("trust: the desktop {} ({device_id}), from {}", there.name, from.device_id);
            return Ok(there.name);
        }
        let now = now_ms();
        let device = Device {
            name: name.clone(),
            named: Some(Named::Chosen),
            model: None,
            platform: Platform::Desktop,
            fcm_token: None,
            public_key: public_key.to_owned(),
            paired_at: now,
            last_seen_at: now,
        };
        self.trust.trust_device(device_id, &device)?;
        self.store("devices", None, device_id, &path, Some(&device)).await?;
        log!("added the desktop {name} ({device_id}) from {}", from.device_id);
        Ok(name)
    }

    /// Removes a paired phone and its inbox.
    pub(super) async fn unpair_device(&self, device_id: &str) -> Result<String> {
        if self.firebase.get::<crate::protocol::Device>(&format!("devices/{device_id}")).await?.is_none() {
            anyhow::bail!("no paired device {device_id}");
        }
        let removal = serde_json::json!({ format!("devices/{device_id}"): null, format!("inbox/{device_id}"): null });
        self.trust.forget_device(device_id)?;
        self.publish_local("devices", None, device_id, None);
        self.firebase.patch("", &removal).await?;
        log!("unpaired {device_id}");
        Ok(format!("unpaired {device_id}"))
    }

    /// Deletes everything the database holds of a computer, in one write: never this one, whose daemon would write it
    /// again, and never one seen in the last 11 minutes, which is still there.
    pub(super) async fn forget_computer(&self, mac_id: &str) -> Result<String> {
        if mac_id == self.mac.id {
            anyhow::bail!("{mac_id} is this computer: its daemon writes it again; `otto uninstall` stops it first");
        }
        // The id is made part of a path: an empty one would name every computer's nodes.
        if mac_id.is_empty() || mac_id.contains(['/', '.', '#', '$', '[', ']', '?']) {
            anyhow::bail!("no computer {mac_id:?}");
        }
        let name = match self.firebase.get::<serde_json::Value>(&format!("macs/{mac_id}")).await? {
            Some(mac) => {
                let name = mac["name"].as_str().unwrap_or(mac_id).to_owned();
                if now_ms() - mac["lastSeenAt"].as_i64().unwrap_or_default() < GONE_AFTER.as_millis() as i64 {
                    anyhow::bail!("{name} was seen in the last 11 minutes: it is still there");
                }
                name
            }
            // No entry, and still data of it: an older forget, or a relay or command written to it since.
            None => {
                let mut left = false;
                for node in COMPUTER_NODES {
                    if !self.firebase.keys(&format!("{node}/{mac_id}")).await?.is_empty() {
                        left = true;
                        break;
                    }
                }
                if !left {
                    anyhow::bail!("no computer {mac_id}");
                }
                mac_id.to_owned()
            }
        };
        let mut own = self.assistant_fields_of(mac_id).await?;
        own.extend(self.people_nodes_of(mac_id).await?);
        let removal: serde_json::Map<String, serde_json::Value> = COMPUTER_NODES
            .iter()
            .map(|node| format!("{node}/{mac_id}"))
            .chain(own)
            .map(|path| (path, serde_json::Value::Null))
            .collect();
        self.trust.forget_computer(mac_id)?;
        self.forget_local(mac_id);
        self.firebase.patch("", &removal.into()).await?;
        log!("forgot computer {mac_id}");
        Ok(format!("forgot {name}"))
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::firebase::testing::Fake;
    use serde_json::json;

    #[tokio::test]
    async fn forgetting_a_computer_removes_all_of_its_nodes_in_one_write() {
        let mut tree = serde_json::Map::new();
        for node in COMPUTER_NODES {
            tree.insert(node.to_owned(), json!({ "m1": { "x": 1 }, "gone": { "x": 1 } }));
        }
        tree["macs"]["gone"] = json!({ "name": "Old Mac", "startedAt": 1, "lastSeenAt": 1 });
        tree.insert("people".to_owned(), json!({ "p1": { "macId": "gone" }, "p2": { "macId": "m1" } }));
        tree.insert("requests".to_owned(), json!({ "r1": { "macId": "gone" }, "r2": { "macId": "m1" } }));
        // `/assistant`'s own fields, written last by the forgotten one.
        tree["assistant"]["macId"] = json!("gone");
        tree["assistant"]["state"] = json!("idle");
        let (firebase, database) = Fake::start(tree.into()).await;
        let daemon = Daemon::for_test(firebase, "m1");
        daemon.publish_local("live", Some("gone"), "s1", Some(json!({})));
        daemon.publish_local("load", Some("gone"), "gone", Some(json!({})));
        assert_eq!(daemon.forget_computer("gone").await.unwrap(), "forgot Old Mac");
        assert!(database.at("assistant/macId").is_null() && database.at("assistant/state").is_null());
        for node in COMPUTER_NODES {
            assert!(database.at(&format!("{node}/gone")).is_null(), "{node}");
            assert!(!database.at(&format!("{node}/m1")).is_null(), "{node} of this computer");
        }
        assert!(database.at("people/p1").is_null() && database.at("requests/r1").is_null());
        assert!(!database.at("people/p2").is_null() && !database.at("requests/r2").is_null());
        assert_eq!(database.writes(), 1);
        assert!(daemon.state.get("live", Some("gone"), "s1").is_none());
        assert!(daemon.state.get("load", Some("gone"), "gone").is_none());
        assert!(daemon.forget_computer("m1").await.is_err());
    }

    #[tokio::test]
    async fn a_computer_with_no_entry_is_forgotten_while_it_still_has_data() {
        let tree = json!({ "relay": { "gone": { "r1": { "x": 1 } }, "m1": { "r2": { "x": 1 } } } });
        let (firebase, database) = Fake::start(tree).await;
        let daemon = Daemon::for_test(firebase, "m1");
        for none in ["", "never", "relay/gone"] {
            assert!(daemon.forget_computer(none).await.is_err(), "{none:?}");
        }
        assert_eq!(daemon.forget_computer("gone").await.unwrap(), "forgot gone");
        assert!(database.at("relay/gone").is_null() && !database.at("relay/m1").is_null());
        assert!(daemon.forget_computer("gone").await.is_err(), "nothing is left");
        // One seen lately stays, and so does this one.
        database.set("macs/m2", json!({ "name": "Mac 2", "lastSeenAt": now_ms() }));
        assert!(daemon.forget_computer("m2").await.is_err());
        assert!(daemon.forget_computer("m1").await.is_err());
    }

    #[test]
    fn a_macs_idle_time_is_read_from_ioreg() {
        let text = "+-o IOHIDSystem\n    {\n      \"HIDIdleTime\" = 4321000000\n    }\n";
        assert_eq!(hid_idle_time(text), Some(4_321_000_000));
        assert_eq!(hid_idle_time("nothing"), None);
    }

    #[test]
    fn linux_with_no_display_is_away_and_with_one_reads_what_it_can() {
        let nothing = || None;
        assert!(linux_idle(Computer::Linux, false, nothing, nothing) >= AWAY);
        assert_eq!(linux_idle(Computer::Linux, true, || Some("5400\n".to_owned()), nothing), Duration::from_millis(5400));
        let mutter = || Some("(uint64 12345,)\n".to_owned());
        assert_eq!(linux_idle(Computer::Linux, true, nothing, mutter), Duration::from_millis(12345));
        // A display and nothing to ask: unknown, which is as if someone were there.
        assert_eq!(linux_idle(Computer::Linux, true, nothing, nothing), Duration::ZERO);
        assert_eq!(linux_idle(Computer::Linux, true, || Some("junk".to_owned()), nothing), Duration::ZERO);
        // WSL2 cannot see Windows' input, display or not.
        assert_eq!(linux_idle(Computer::Windows, false, nothing, nothing), Duration::ZERO);
    }

    #[test]
    fn this_computer_reports_the_platform_it_runs_on() {
        let mac = ThisMac::for_test("m1");
        let here = if cfg!(target_os = "macos") { Computer::Macos } else { Computer::Linux };
        // WSL2 is Linux that says so in its kernel release: the platform is one of the two there.
        assert!(mac.platform == here || mac.platform == Computer::Windows);
        assert!(!computer_name().is_empty());
    }
}
