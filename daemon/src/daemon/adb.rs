//! The phone on USB that adb loses. An Android phone wired to the Mac drops out of `adb devices` now and then while
//! macOS still has it on USB, and only `adb kill-server; adb start-server` brings it back. Every 30 s the daemon looks:
//! a phone is on USB when an interface of it is adb's (class 255, subclass 66, protocol 1 — any maker's), or when its
//! USB serial or product name is in `phones` of `daemon.json` (a phone whose USB mode hides that interface). One that
//! adb lists as anything but `device` for two looks in a row has its adb server restarted, unless something uses adb
//! then (Maestro, a Gradle build, an adb command, the build slot or an emulator lease): that waits for the next look.
//! Still not seen, it is tried again 5 minutes later, three times an hour at most (`unauthorized` and `offline` once),
//! and then the owner hears of it once; back in adb, a line in the log. `otto doctor` shows it. Nothing here starts an
//! emulator or speaks to the phone itself.

use super::Daemon;
use crate::log::{log, now_ms};
use anyhow::{Context, Result, bail};
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::time::Duration;
use tokio::process::Command;

/// How often it looks.
const TICK: Duration = Duration::from_secs(30);
/// Looks in a row that see a phone missing before the server is restarted.
const CHECKS: u32 = 2;
/// The least time between two restarts.
const GAP: i64 = 5 * 60 * 1000;
const HOUR: i64 = 60 * 60 * 1000;
/// Restarts in an hour, at most.
const PER_HOUR: usize = 3;
/// How long after a restart a look counts as one after it: the server and the phone need a few seconds.
const SETTLE: i64 = 20 * 1000;
/// How long an `adb` or `ioreg` call may take.
const CALL_WAIT: Duration = Duration::from_secs(15);
/// What the owner is told, after the phone's name.
const TOLD: &str = "is on USB but adb does not see it: check the USB mode (File transfer) and the debugging prompt.";

/// How adb lists a phone that is on USB.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Seen {
    Device,
    Missing,
    Unauthorized,
    Offline,
}

/// A phone on USB, and how adb lists it.
#[derive(Debug, Clone, PartialEq)]
pub struct Phone {
    pub name: String,
    pub serial: Option<String>,
    /// Its `locationID`, which `adb devices -l` shows as `usb:<n>X`.
    pub location: Option<u64>,
    pub seen: Seen,
}

/// One look: the phones on USB, what uses adb (looked for only when a phone is not seen), the error of an
/// `adb devices` that failed.
#[derive(Debug, Clone, PartialEq, Default)]
pub struct Look {
    pub at: i64,
    pub phones: Vec<Phone>,
    pub busy: Option<String>,
    pub adb_error: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Problem {
    /// Not listed: the server lost it.
    Missing,
    /// `unauthorized` or `offline`: the phone's side, most likely; one restart.
    Unwell,
}

/// A phone not seen, from the first look that missed it to the one that sees it again.
#[derive(Debug, Clone, PartialEq, Default)]
struct Trouble {
    since: i64,
    restarts: u32,
    last_restart: Option<i64>,
    told_at: Option<i64>,
    /// What used adb when a restart was held back, said once in the log.
    busy: Option<String>,
}

/// The last restart: when, why, and whether the next look saw the phone.
#[derive(Debug, Clone, PartialEq)]
pub struct Heal {
    pub at: i64,
    pub why: String,
    pub helped: Option<bool>,
}

#[derive(Debug, Default)]
pub struct State {
    /// Looks in a row with a phone not seen.
    streak: u32,
    trouble: Option<Trouble>,
    /// The restarts of the last hour.
    restarts: Vec<i64>,
    last_look: Option<Look>,
    last_heal: Option<Heal>,
    /// Why nothing was looked at: the heal is off, no adb, `ioreg` failed.
    idle: Option<String>,
    /// The phone tests run on, as `/macs/{macId}/testPhone` says it ([test_phone]).
    pub test_phone: Option<String>,
}

/// What a look leads to.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Step {
    Nothing,
    /// Not seen, and not yet time to restart or to tell.
    Wait,
    /// Time to restart, but `what` uses adb: at the next look. `new` when the log has not said so yet.
    Busy { what: String, new: bool },
    /// Restart the server: the `nth` restart this hour.
    Restart { nth: usize },
    /// The restarts did not help: tell the owner, once.
    Tell,
    /// Seen again (or gone from USB) after a restart or a word to the owner: a line in the log.
    Back,
}

fn problem(look: &Look) -> Option<Problem> {
    let seen = |seen: Seen| look.phones.iter().any(|phone| phone.seen == seen);
    if seen(Seen::Missing) {
        Some(Problem::Missing)
    } else if seen(Seen::Unauthorized) || seen(Seen::Offline) {
        Some(Problem::Unwell)
    } else {
        None
    }
}

/// What `look` leads to, after what came before it (`state`). Decides only; `record` keeps what it did.
pub fn decide(state: &State, look: &Look) -> Step {
    let Some(problem) = problem(look) else {
        let acted = state.trouble.as_ref().is_some_and(|trouble| trouble.restarts > 0 || trouble.told_at.is_some());
        return if acted { Step::Back } else { Step::Nothing };
    };
    if state.streak + 1 < CHECKS {
        return Step::Wait;
    }
    let trouble = state.trouble.clone().unwrap_or_default();
    if trouble.told_at.is_some() {
        return Step::Nothing;
    }
    let this_hour = state.restarts.iter().filter(|&&at| look.at - at < HOUR).count();
    let spent = this_hour >= PER_HOUR || (problem == Problem::Unwell && trouble.restarts > 0);
    if spent {
        // Told only from a look after the last restart, which had its chance.
        let settled = trouble.last_restart.is_none_or(|at| look.at - at >= SETTLE);
        return if settled { Step::Tell } else { Step::Wait };
    }
    if state.restarts.iter().any(|&at| look.at - at < GAP) {
        return Step::Wait;
    }
    if let Some(what) = &look.busy {
        return Step::Busy { what: what.clone(), new: trouble.busy.as_ref() != Some(what) };
    }
    Step::Restart { nth: this_hour + 1 }
}

/// Keeps `look` and what its `step` did.
fn record(state: &mut State, look: &Look, step: &Step) {
    if let Some(heal) = &mut state.last_heal
        && heal.helped.is_none()
        && look.at - heal.at >= SETTLE
    {
        heal.helped = Some(problem(look).is_none());
    }
    state.restarts.retain(|&at| look.at - at < HOUR);
    if problem(look).is_none() {
        state.streak = 0;
        state.trouble = None;
    } else {
        state.streak += 1;
        let trouble = state.trouble.get_or_insert_with(|| Trouble { since: look.at, ..Trouble::default() });
        match step {
            Step::Restart { .. } => {
                trouble.restarts += 1;
                trouble.last_restart = Some(look.at);
                trouble.busy = None;
                state.restarts.push(look.at);
                state.last_heal = Some(Heal { at: look.at, why: describe(look), helped: None });
            }
            Step::Tell => trouble.told_at = Some(look.at),
            Step::Busy { what, .. } => trouble.busy = Some(what.clone()),
            _ => {}
        }
    }
    state.last_look = Some(look.clone());
    state.idle = None;
}

/// Decides `look` and keeps it.
pub fn tick(state: &mut State, look: &Look) -> Step {
    let step = decide(state, look);
    record(state, look, &step);
    step
}

/// `XYZ-LX1 (SERIAL0123456789)`.
fn named(phone: &Phone) -> String {
    match &phone.serial {
        Some(serial) => format!("{} ({serial})", phone.name),
        None => phone.name.clone(),
    }
}

/// The phones not seen, and how: `XYZ-LX1 (AY3…) on USB, missing from adb`.
fn describe(look: &Look) -> String {
    let mut parts: Vec<String> = look
        .phones
        .iter()
        .filter(|phone| phone.seen != Seen::Device)
        .map(|phone| {
            let how = match phone.seen {
                Seen::Missing => "missing from adb",
                Seen::Unauthorized => "unauthorized in adb",
                Seen::Offline => "offline in adb",
                Seen::Device => "in adb",
            };
            format!("{} on USB, {how}", named(phone))
        })
        .collect();
    if let Some(error) = &look.adb_error {
        parts.push(format!("`adb devices` failed: {error}"));
    }
    parts.join("; ")
}

/// What the owner reads.
fn told(look: &Look) -> String {
    let names: Vec<&str> = look.phones.iter().filter(|phone| phone.seen != Seen::Device).map(|phone| phone.name.as_str()).collect();
    format!("The phone ({}) {TOLD}", names.join(", "))
}

/// The log's line for a phone seen again, or gone from USB.
fn back(look: &Look) -> String {
    if look.phones.is_empty() {
        "the phone is no longer on USB".to_owned()
    } else {
        let names: Vec<String> = look.phones.iter().map(named).collect();
        format!("{} is back in adb", names.join(", "))
    }
}

/// Every 30 s: a look, and what it leads to. Not under the database emulator: the tests' daemon leaves this Mac's adb
/// alone.
pub async fn watch(daemon: Arc<Daemon>) {
    if daemon.firebase.is_emulator() {
        daemon.adb.lock().await.idle = Some("off under the database emulator".to_owned());
        return std::future::pending().await;
    }
    loop {
        tokio::time::sleep(TICK).await;
        // The test phone, whatever the heal does: what adb lists, or none without adb.
        let listed = match binary() {
            Some(adb) => run(&adb, &["devices", "-l"]).await.ok(),
            None => None,
        };
        daemon.keep_test_phone(listed.as_deref().and_then(test_phone)).await;
        let settings = super::settings::settings();
        if !settings.adb_heal {
            daemon.adb.lock().await.idle = Some("off: `adbHeal` is false in daemon.json".to_owned());
            continue;
        }
        let Some(adb) = binary() else {
            daemon.adb.lock().await.idle = Some("no adb (platform-tools) found".to_owned());
            continue;
        };
        let look = match look(&daemon, &adb, &settings.phones).await {
            Ok(look) => look,
            Err(error) => {
                let mut state = daemon.adb.lock().await;
                let error = format!("{error:#}");
                if state.idle.as_ref() != Some(&error) {
                    log!("adb: looking at USB: {error}");
                }
                state.idle = Some(error);
                continue;
            }
        };
        let step = tick(&mut *daemon.adb.lock().await, &look);
        act(&daemon, &adb, &look, &step).await;
    }
}

async fn act(daemon: &Daemon, adb: &Path, look: &Look, step: &Step) {
    match step {
        Step::Nothing | Step::Wait | Step::Busy { new: false, .. } => {}
        Step::Busy { what, new: true } => log!("adb: {}; not restarting adb while {what} uses it, until a later look", describe(look)),
        Step::Restart { nth } => {
            log!("adb: {} for {CHECKS} looks; restarting the adb server ({nth} of {PER_HOUR} this hour)", describe(look));
            match restart(adb).await {
                Ok(()) => log!("adb: the server restarted"),
                Err(error) => log!("adb: restarting the server: {error:#}"),
            }
        }
        Step::Tell => {
            log!("adb: {}; the restarts did not help, telling the owner", describe(look));
            if let Err(error) = daemon.tell_owner(&told(look)).await {
                // Not told: the next look tries again.
                log!("adb: the owner not told: {error:#}");
                if let Some(trouble) = daemon.adb.lock().await.trouble.as_mut() {
                    trouble.told_at = None;
                }
            }
        }
        Step::Back => log!("adb: {}", back(look)),
    }
}

async fn look(daemon: &Daemon, adb: &Path, known: &[String]) -> Result<Look> {
    let at = now_ms();
    let interfaces = run(Path::new("/usr/sbin/ioreg"), &["-l", "-w0", "-r", "-d", "1", "-c", "IOUSBHostInterface"]).await?;
    let devices = if known.is_empty() {
        None
    } else {
        Some(run(Path::new("/usr/sbin/ioreg"), &["-l", "-w0", "-r", "-d", "1", "-c", "IOUSBHostDevice"]).await?)
    };
    let mut phones = on_usb(&interfaces, devices.as_deref(), known);
    if phones.is_empty() {
        return Ok(Look { at, ..Look::default() });
    }
    let (listed, adb_error) = match run(adb, &["devices", "-l"]).await {
        Ok(out) => (listed(&out), None),
        Err(error) => (Vec::new(), Some(format!("{error:#}"))),
    };
    for phone in &mut phones {
        phone.seen = seen_in(&listed, phone);
    }
    let busy = if phones.iter().any(|phone| phone.seen != Seen::Device) { uses_adb(daemon).await } else { None };
    Ok(Look { at, phones, busy, adb_error })
}

/// What uses adb now, if anything: a lease, else a process.
async fn uses_adb(daemon: &Daemon) -> Option<String> {
    if let Some(lease) = daemon.adb_lease().await {
        return Some(lease);
    }
    let processes = run(Path::new("/bin/ps"), &["-axww", "-o", "pid=,command="]).await.ok()?;
    busy_in(&processes)
}

/// `adb kill-server`, then `adb start-server`.
async fn restart(adb: &Path) -> Result<()> {
    // A server already gone makes kill-server fail; start-server is what matters.
    if let Err(error) = run(adb, &["kill-server"]).await {
        log!("adb: kill-server: {error:#}");
    }
    run(adb, &["start-server"]).await.map(|_| ())
}

/// The SDK's adb, else Homebrew's.
pub fn binary() -> Option<PathBuf> {
    super::lease::sdk_tool("platform-tools/adb")
        .or_else(|| ["/opt/homebrew/bin/adb", "/usr/local/bin/adb"].into_iter().map(PathBuf::from).find(|path| path.is_file()))
}

async fn run(program: &Path, args: &[&str]) -> Result<String> {
    let output = tokio::time::timeout(CALL_WAIT, Command::new(program).args(args).kill_on_drop(true).output())
        .await
        .with_context(|| format!("{} {} timed out", program.display(), args.join(" ")))??;
    if !output.status.success() {
        bail!("{} {}: {}", program.display(), args.join(" "), String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(String::from_utf8_lossy(&output.stdout).into_owned())
}

/// The objects of `class` in `ioreg -l` output, each its properties as `key → value`, strings unquoted.
fn objects(ioreg: &str, class: &str) -> Vec<Vec<(String, String)>> {
    let header = format!("<class {class},");
    let mut objects = Vec::new();
    let mut current: Option<Vec<(String, String)>> = None;
    for line in ioreg.lines() {
        if line.contains("+-o ") {
            objects.extend(current.take());
            if line.contains(&header) {
                current = Some(Vec::new());
            }
            continue;
        }
        let Some(properties) = current.as_mut() else { continue };
        let line = line.trim_start_matches([' ', '|']);
        let Some(rest) = line.strip_prefix('"') else { continue };
        let Some((key, value)) = rest.split_once("\" = ") else { continue };
        let value = value.trim();
        let value = value.strip_prefix('"').and_then(|value| value.strip_suffix('"')).unwrap_or(value);
        properties.push((key.to_owned(), value.to_owned()));
    }
    objects.extend(current);
    objects
}

fn property<'a>(properties: &'a [(String, String)], key: &str) -> Option<&'a str> {
    properties.iter().find(|(name, _)| name == key).map(|(_, value)| value.as_str()).filter(|value| !value.is_empty())
}

fn phone_of(properties: &[(String, String)]) -> Phone {
    Phone {
        name: property(properties, "USB Product Name").unwrap_or("an Android phone").trim().to_owned(),
        serial: property(properties, "USB Serial Number").or_else(|| property(properties, "kUSBSerialNumberString")).map(str::to_owned),
        location: property(properties, "locationID").and_then(|location| location.parse().ok()),
        seen: Seen::Device,
    }
}

fn same(a: &Phone, b: &Phone) -> bool {
    (a.location.is_some() && a.location == b.location) || (a.serial.is_some() && a.serial == b.serial)
}

/// The phones on USB: those with an adb interface (`ioreg -r -d 1 -c IOUSBHostInterface`), and the devices
/// (`… IOUSBHostDevice`) whose serial or product name is `known`.
fn on_usb(interfaces: &str, devices: Option<&str>, known: &[String]) -> Vec<Phone> {
    let mut phones: Vec<Phone> = Vec::new();
    let adb_interface = |properties: &Vec<(String, String)>| {
        let number = |key| property(properties, key);
        number("bInterfaceClass") == Some("255") && number("bInterfaceSubClass") == Some("66") && number("bInterfaceProtocol") == Some("1")
    };
    for phone in objects(interfaces, "IOUSBHostInterface").iter().filter(|properties| adb_interface(properties)).map(|properties| phone_of(properties)) {
        if !phones.iter().any(|known| same(known, &phone)) {
            phones.push(phone);
        }
    }
    let is_known = |phone: &Phone| known.iter().any(|entry| phone.serial.as_deref() == Some(entry.as_str()) || phone.name == *entry);
    for phone in devices.map(|devices| objects(devices, "IOUSBHostDevice")).unwrap_or_default().iter().map(|properties| phone_of(properties)) {
        if is_known(&phone) && !phones.iter().any(|known| same(known, &phone)) {
            phones.push(phone);
        }
    }
    phones
}

/// The phone tests run on, from `adb devices -l`: the first listed as `device` that is no emulator, by its model
/// (`model:Pixel_7a` is "Pixel 7a"), else its serial.
pub fn test_phone(out: &str) -> Option<String> {
    out.lines().filter(|line| !line.starts_with("List of devices") && !line.starts_with('*')).find_map(|line| {
        let mut fields = line.split_whitespace();
        let serial = fields.next()?;
        let rest: Vec<&str> = fields.collect();
        let is_emulator = serial.starts_with("emulator-") || rest.iter().any(|field| field.starts_with("product:sdk_"));
        if rest.first() != Some(&"device") || is_emulator {
            return None;
        }
        let model = rest.iter().find_map(|field| field.strip_prefix("model:")).map(|model| model.replace('_', " "));
        Some(model.filter(|model| !model.trim().is_empty()).unwrap_or_else(|| serial.to_owned()))
    })
}

impl Daemon {
    /// `phone` kept as this computer's test phone; a change rewrites its `/macs` entry and says so in the log.
    async fn keep_test_phone(&self, phone: Option<String>) {
        {
            let mut state = self.adb.lock().await;
            if state.test_phone == phone {
                return;
            }
            state.test_phone.clone_from(&phone);
        }
        match &phone {
            Some(name) => log!("adb: the test phone is {name}"),
            None => log!("adb: no test phone"),
        }
        self.register().await;
    }
}

/// `adb devices -l`'s lines: serial, state, the `usb:` location.
fn listed(out: &str) -> Vec<(String, String, Option<u64>)> {
    out.lines()
        .filter(|line| !line.starts_with("List of devices") && !line.starts_with('*'))
        .filter_map(|line| {
            let mut fields = line.split_whitespace();
            let serial = fields.next()?.to_owned();
            let mut state = fields.next()?.to_owned();
            let mut location = None;
            for field in fields {
                if let Some(usb) = field.strip_prefix("usb:") {
                    location = usb.trim_end_matches(|c: char| !c.is_ascii_digit()).parse().ok();
                } else if !field.contains(':') && location.is_none() {
                    // `no permissions (…)`: the state is more than one word.
                    state.push(' ');
                    state.push_str(field);
                }
            }
            Some((serial, state, location))
        })
        .collect()
}

fn seen_in(listed: &[(String, String, Option<u64>)], phone: &Phone) -> Seen {
    let entry = listed.iter().find(|(serial, _, location)| {
        phone.serial.as_deref() == Some(serial.as_str()) || (phone.location.is_some() && *location == phone.location)
    });
    match entry.map(|(_, state, _)| state.as_str()) {
        None => Seen::Missing,
        Some("device" | "recovery" | "rescue" | "sideload") => Seen::Device,
        Some("unauthorized" | "authorizing") => Seen::Unauthorized,
        Some(_) => Seen::Offline,
    }
}

/// What in `ps -axww -o pid=,command=` uses adb: Maestro, a Gradle build (its client — the daemon Gradle keeps
/// for hours does not count), an adb command other than the server.
fn busy_in(processes: &str) -> Option<String> {
    processes.lines().find_map(|line| {
        let (pid, command) = line.trim().split_once(' ')?;
        let command = command.trim();
        let mut words = command.split_whitespace();
        let program = words.next()?.rsplit('/').next()?;
        // Only a JVM's arguments are looked into: a Claude session's command line may quote anything.
        let java = program == "java";
        if program == "maestro" || (java && command.contains("maestro.cli.")) {
            Some(format!("Maestro (pid {pid})"))
        } else if java && (command.contains("org.gradle.wrapper.GradleWrapperMain") || command.contains("org.gradle.launcher.GradleMain")) {
            Some(format!("a Gradle build (pid {pid})"))
        } else if program == "adb" && !command.contains("fork-server") {
            let args: Vec<&str> = words.take(3).collect();
            Some(format!("`adb {}` (pid {pid})", args.join(" ")))
        } else {
            None
        }
    })
}

impl Daemon {
    /// What is wrong with the phone on USB now, if anything is.
    pub(super) async fn adb_trouble(&self) -> Option<String> {
        let state = self.adb.lock().await;
        state.trouble.as_ref()?;
        Some(state.last_look.as_ref().map(describe).unwrap_or_else(|| "a phone on USB is not seen".to_owned()))
    }

    /// `otto doctor`'s adb lines: what the last look saw, the restarts of the hour, the last restart.
    pub(super) async fn adb_health(&self) -> String {
        let state = self.adb.lock().await;
        let now = now_ms();
        let mut lines = Vec::new();
        match (&state.idle, &state.last_look) {
            (Some(idle), _) => lines.push(format!("adb: {idle}")),
            (None, None) => lines.push("adb: not looked at yet (every 30 s)".to_owned()),
            (None, Some(look)) => {
                let ago = format!("looked {} s ago", (now - look.at) / 1000);
                let line = if look.phones.is_empty() {
                    "no Android phone on USB".to_owned()
                } else if problem(look).is_none() {
                    let names: Vec<String> = look.phones.iter().map(named).collect();
                    format!("ok — {} on USB and in adb", names.join(", "))
                } else {
                    describe(look)
                };
                lines.push(format!("adb: {line} ({ago})"));
                if let Some(trouble) = &state.trouble {
                    let mut said = format!("  not seen since {}, {} restart(s)", clock(trouble.since), trouble.restarts);
                    if let Some(at) = trouble.told_at {
                        said.push_str(&format!("; the owner told at {}", clock(at)));
                    }
                    if let Some(busy) = &trouble.busy {
                        said.push_str(&format!("; held back: {busy} uses adb"));
                    }
                    lines.push(said);
                }
            }
        }
        let this_hour = state.restarts.iter().filter(|&&at| now - at < HOUR).count();
        lines.push(format!("  restarts in the last hour: {this_hour} of {PER_HOUR}"));
        lines.push(match &state.last_heal {
            None => "  last heal: none since the daemon started".to_owned(),
            Some(heal) => {
                let outcome = match heal.helped {
                    None => "not looked at since",
                    Some(true) => "the phone came back",
                    Some(false) => "it did not help",
                };
                format!("  last heal: {} — {}; the server restarted, {outcome}", clock(heal.at), heal.why)
            }
        });
        lines.join("\n")
    }
}

/// `14:03`, or `2026-11-21 14:03` on another day.
fn clock(at: i64) -> String {
    let Some(time) = chrono::DateTime::from_timestamp_millis(at) else { return at.to_string() };
    let time = time.with_timezone(&chrono::Local);
    if time.date_naive() == chrono::Local::now().date_naive() { time.format("%H:%M").to_string() } else { time.format("%Y-%m-%d %H:%M").to_string() }
}

#[cfg(test)]
mod tests {
    use super::*;

    const MIN: i64 = 60 * 1000;

    fn phone(seen: Seen) -> Phone {
        Phone { name: "XYZ-LX1".into(), serial: Some("SERIAL0123456789".into()), location: Some(17825792), seen }
    }

    fn look(at: i64, seen: Option<Seen>, busy: Option<&str>) -> Look {
        Look { at, phones: seen.map(phone).into_iter().collect(), busy: busy.map(Into::into), adb_error: None }
    }

    /// Looks every 30 s from `from` for `count` looks, all with the phone `seen`; their steps.
    fn looks(state: &mut State, from: i64, count: usize, seen: Seen) -> Vec<Step> {
        (0..count).map(|n| tick(state, &look(from + n as i64 * 30_000, Some(seen), None))).collect()
    }

    #[test]
    fn a_phone_in_adb_or_none_on_usb_needs_nothing() {
        let mut state = State::default();
        assert_eq!(tick(&mut state, &look(0, Some(Seen::Device), None)), Step::Nothing);
        assert_eq!(tick(&mut state, &look(30_000, None, None)), Step::Nothing);
        assert_eq!(tick(&mut state, &look(60_000, Some(Seen::Device), Some("Maestro (pid 1)"))), Step::Nothing);
        assert!(state.restarts.is_empty());
    }

    #[test]
    fn missing_twice_in_a_row_restarts_once_and_a_good_look_after_is_one_log_line() {
        let mut state = State::default();
        assert_eq!(tick(&mut state, &look(0, Some(Seen::Missing), None)), Step::Wait, "one look is not enough");
        assert_eq!(tick(&mut state, &look(30_000, Some(Seen::Missing), None)), Step::Restart { nth: 1 });
        assert_eq!(state.last_heal.as_ref().map(|heal| heal.helped), Some(None));
        assert_eq!(tick(&mut state, &look(60_000, Some(Seen::Device), None)), Step::Back);
        assert_eq!(state.last_heal.as_ref().and_then(|heal| heal.helped), Some(true));
        assert_eq!(tick(&mut state, &look(90_000, Some(Seen::Device), None)), Step::Nothing, "said once");
    }

    #[test]
    fn a_single_miss_between_good_looks_is_left_alone() {
        let mut state = State::default();
        assert_eq!(tick(&mut state, &look(0, Some(Seen::Missing), None)), Step::Wait);
        assert_eq!(tick(&mut state, &look(30_000, Some(Seen::Device), None)), Step::Nothing, "nothing was done, nothing to say");
        assert_eq!(tick(&mut state, &look(60_000, Some(Seen::Missing), None)), Step::Wait, "the streak starts again");
    }

    #[test]
    fn something_using_adb_holds_the_restart_back_to_a_later_look() {
        let mut state = State::default();
        tick(&mut state, &look(0, Some(Seen::Missing), Some("Maestro (pid 7)")));
        let maestro = Step::Busy { what: "Maestro (pid 7)".into(), new: true };
        assert_eq!(tick(&mut state, &look(30_000, Some(Seen::Missing), Some("Maestro (pid 7)"))), maestro);
        assert_eq!(
            tick(&mut state, &look(60_000, Some(Seen::Missing), Some("Maestro (pid 7)"))),
            Step::Busy { what: "Maestro (pid 7)".into(), new: false },
            "logged once"
        );
        assert_eq!(
            tick(&mut state, &look(90_000, Some(Seen::Missing), Some("the build slot (pid:9)"))),
            Step::Busy { what: "the build slot (pid:9)".into(), new: true }
        );
        assert_eq!(tick(&mut state, &look(120_000, Some(Seen::Missing), None)), Step::Restart { nth: 1 }, "free again");
    }

    #[test]
    fn still_missing_after_a_restart_waits_5_minutes_tries_3_times_then_tells_once() {
        let mut state = State::default();
        let steps = looks(&mut state, 0, 2, Seen::Missing);
        assert_eq!(steps[1], Step::Restart { nth: 1 });
        // Restarted at 30 s: every look for 5 minutes waits.
        let steps = looks(&mut state, 60_000, 9, Seen::Missing);
        assert!(steps.iter().all(|step| *step == Step::Wait), "{steps:?}");
        assert_eq!(tick(&mut state, &look(30_000 + 5 * MIN, Some(Seen::Missing), None)), Step::Restart { nth: 2 });
        assert_eq!(tick(&mut state, &look(30_000 + 10 * MIN, Some(Seen::Missing), None)), Step::Restart { nth: 3 });
        // The third had its look: the owner is told, once, and no fourth restart comes this hour.
        assert_eq!(tick(&mut state, &look(30_000 + 10 * MIN + 10_000, Some(Seen::Missing), None)), Step::Wait, "too soon after it");
        assert_eq!(tick(&mut state, &look(60_000 + 10 * MIN, Some(Seen::Missing), None)), Step::Tell);
        let steps = looks(&mut state, 90_000 + 10 * MIN, 200, Seen::Missing);
        assert!(steps.iter().all(|step| *step == Step::Nothing), "no loop, no second word");
        assert_eq!(state.last_heal.as_ref().and_then(|heal| heal.helped), Some(false));
        // Back: a line, no push.
        assert_eq!(tick(&mut state, &look(2 * HOUR, Some(Seen::Device), None)), Step::Back);
    }

    #[test]
    fn the_hourly_cap_counts_restarts_of_earlier_troubles() {
        let mut state = State::default();
        // Three troubles, each healed by its restart, 10 minutes apart.
        for start in [0, 10 * MIN, 20 * MIN] {
            looks(&mut state, start, 2, Seen::Missing);
            assert_eq!(tick(&mut state, &look(start + 60_000, Some(Seen::Device), None)), Step::Back);
        }
        assert_eq!(state.restarts.len(), 3);
        // A fourth in the same hour is not tried: the owner hears of it.
        assert_eq!(looks(&mut state, 30 * MIN, 2, Seen::Missing), [Step::Wait, Step::Tell]);
        tick(&mut state, &look(31 * MIN, Some(Seen::Device), None));
        // An hour after the first, restarts may come again.
        assert_eq!(looks(&mut state, HOUR + MIN, 2, Seen::Missing)[1], Step::Restart { nth: 3 });
    }

    #[test]
    fn unauthorized_or_offline_restarts_once_then_tells() {
        for seen in [Seen::Unauthorized, Seen::Offline] {
            let mut state = State::default();
            assert_eq!(looks(&mut state, 0, 2, seen), [Step::Wait, Step::Restart { nth: 1 }]);
            assert_eq!(tick(&mut state, &look(60_000, Some(seen), None)), Step::Tell, "{seen:?}: one restart only");
            assert_eq!(looks(&mut state, 90_000, 20, seen).into_iter().filter(|step| *step != Step::Nothing).count(), 0);
        }
        // Missing, restarted, then unauthorized (the phone asks again): the prompt is the owner's, told at once.
        let mut state = State::default();
        looks(&mut state, 0, 2, Seen::Missing);
        assert_eq!(tick(&mut state, &look(60_000, Some(Seen::Unauthorized), None)), Step::Tell);
    }

    #[test]
    fn a_phone_unplugged_in_trouble_ends_it_with_a_line() {
        let mut state = State::default();
        looks(&mut state, 0, 2, Seen::Missing);
        let gone = look(60_000, None, None);
        assert_eq!(tick(&mut state, &gone), Step::Back);
        assert_eq!(back(&gone), "the phone is no longer on USB");
        assert_eq!(state.trouble, None);
    }

    #[test]
    fn the_owner_reads_the_phone_and_what_to_check() {
        let look = look(0, Some(Seen::Missing), None);
        assert_eq!(told(&look), "The phone (XYZ-LX1) is on USB but adb does not see it: check the USB mode (File transfer) and the debugging prompt.");
        assert_eq!(describe(&look), "XYZ-LX1 (SERIAL0123456789) on USB, missing from adb");
    }

    // Trimmed from `ioreg -l -w0 -r -d 1 -c IOUSBHostInterface` with the phone wired.
    const INTERFACES: &str = r#"
+-o MTP@0  <class IOUSBHostInterface, id 0x10007ae46, registered, matched, active, busy 0 (65 ms), retain 5>
    {
      "bInterfaceProtocol" = 0
      "bInterfaceClass" = 255
      "bInterfaceSubClass" = 255
      "USB Product Name" = "XYZ-LX1"
      "locationID" = 17825792
      "USB Serial Number" = "SERIAL0123456789"
    }

+-o ADB Interface@2  <class IOUSBHostInterface, id 0x10007ae48, registered, matched, active, busy 0 (93 ms), retain 11>
    {
      "USBSpeed" = 3
      "bInterfaceProtocol" = 1
      "USB Product Name" = "XYZ-LX1"
      "locationID" = 17825792
      "bInterfaceClass" = 255
      "bInterfaceSubClass" = 66
      "IOCFPlugInTypes" = {"2d9786c6-9ef3-11d4-ad51-000a27052861"="IOUSBHostFamily.kext/Contents/PlugIns/IOUSBLib.bundle"}
      "UsbExclusiveOwner" = "pid 13317, adb"
      "kUSBString" = "ADB Interface"
      "USB Vendor Name" = "HONOR"
      "USB Serial Number" = "SERIAL0123456789"
    }

+-o USB Optical Mouse@00120000  <class IOUSBHostInterface, id 0x10007979f, registered, matched, active, busy 0 (5 ms), retain 6>
    {
      "bInterfaceProtocol" = 2
      "bInterfaceClass" = 3
      "bInterfaceSubClass" = 1
      "USB Product Name" = "USB Optical Mouse"
      "locationID" = 1179648
    }
"#;

    // Trimmed from `ioreg -l -w0 -r -d 1 -c IOUSBHostDevice`.
    const DEVICES: &str = r#"
+-o USB2.0 HUB@00100000  <class IOUSBHostDevice, id 0x10007843f, registered, matched, active, busy 0 (39286 ms), retain 31>
    {
      "USB Product Name" = "USB2.0 HUB"
      "locationID" = 1048576
    }

+-o XYZ-LX1@01100000  <class IOUSBHostDevice, id 0x10007ae3f, registered, matched, active, busy 0 (519 ms), retain 35>
    {
      "idProduct" = 4221
      "USB Product Name" = "XYZ-LX1"
      "kUSBSerialNumberString" = "SERIAL0123456789"
      "locationID" = 17825792
      "USB Vendor Name" = "HONOR"
      "idVendor" = 13211
      "USB Serial Number" = "SERIAL0123456789"
    }
"#;

    #[test]
    fn a_phone_is_on_usb_by_its_adb_interface_or_the_known_list() {
        let found = on_usb(INTERFACES, None, &[]);
        assert_eq!(found, [phone(Seen::Device)], "only the adb interface counts, any maker's");
        // Its USB mode hides the adb interface: only the known list finds it.
        let no_adb = INTERFACES.replace("\"bInterfaceSubClass\" = 66", "\"bInterfaceSubClass\" = 1");
        assert!(on_usb(&no_adb, Some(DEVICES), &[]).is_empty());
        assert_eq!(on_usb(&no_adb, Some(DEVICES), &["SERIAL0123456789".into()]), [phone(Seen::Device)]);
        assert_eq!(on_usb(&no_adb, Some(DEVICES), &["XYZ-LX1".into()]).len(), 1, "by its product name too");
        assert_eq!(on_usb(INTERFACES, Some(DEVICES), &["SERIAL0123456789".into()]).len(), 1, "found both ways, one phone");
        assert!(on_usb("", Some(""), &["SERIAL0123456789".into()]).is_empty());
    }

    #[test]
    fn the_test_phone_is_the_first_device_adb_lists_that_is_no_emulator() {
        let out = "List of devices attached\n\
                   emulator-5554          device product:sdk_gphone64_arm64 model:sdk_gphone64_arm64 transport_id:2\n\
                   R5CT1234567            unauthorized usb:1-1 transport_id:3\n\
                   3A281FDJH00ABC         device usb:2-1 product:lynx model:Pixel_7a device:lynx transport_id:4\n\n";
        assert_eq!(test_phone(out).as_deref(), Some("Pixel 7a"));
        assert_eq!(test_phone("List of devices attached\nR5CT1234567 device usb:1-1\n").as_deref(), Some("R5CT1234567"));
        let none = "List of devices attached\nemulator-5554 device product:sdk_gphone64_arm64 model:sdk_gphone64_arm64\n\
                    localhost:5555 device product:sdk_gphone64_x86_64 model:sdk_gphone64_x86_64\nR5CT1234567 offline\n";
        assert_eq!(test_phone(none), None);
        assert_eq!(test_phone("* daemon not running; starting now at tcp:5037\n* daemon started successfully\nList of devices attached\n\n"), None);
    }

    #[test]
    fn adb_lists_the_phone_by_serial_or_usb_location() {
        let out = "List of devices attached\n\
                   SERIAL0123456789       device usb:17825792X product:XYZ-LX1 model:ABR_LX1 device:HNABR-Q transport_id:1\n\
                   emulator-5554          device product:sdk_gphone64_arm64 model:sdk_gphone64_arm64 transport_id:2\n\n";
        let rows = listed(out);
        assert_eq!(rows[0], ("SERIAL0123456789".into(), "device".into(), Some(17825792)));
        assert_eq!(seen_in(&rows, &phone(Seen::Missing)), Seen::Device);
        let unnamed = Phone { serial: None, ..phone(Seen::Missing) };
        assert_eq!(seen_in(&rows, &unnamed), Seen::Device, "by location when USB gives no serial");
        assert_eq!(seen_in(&listed("List of devices attached\n\n"), &phone(Seen::Device)), Seen::Missing);
        assert_eq!(seen_in(&listed("SERIAL0123456789\tunauthorized usb:17825792X transport_id:3\n"), &phone(Seen::Device)), Seen::Unauthorized);
        assert_eq!(seen_in(&listed("SERIAL0123456789\toffline usb:17825792X\n"), &phone(Seen::Device)), Seen::Offline);
        let no_permissions = listed("SERIAL0123456789\tno permissions (missing udev rules?); see [http://developer.android.com/tools/device.html] usb:17825792X\n");
        assert_eq!(seen_in(&no_permissions, &phone(Seen::Device)), Seen::Offline);
        assert!(listed("* daemon not running; starting now at tcp:5037\n* daemon started successfully\n").is_empty());
    }

    #[tokio::test]
    #[ignore = "looks at this Mac's USB, adb and processes; restarts nothing"]
    async fn the_phones_on_this_mac() {
        let known: Vec<String> = std::env::var("OTTO_PHONES").map(|phones| phones.split(',').map(Into::into).collect()).unwrap_or_default();
        let interfaces = run(Path::new("/usr/sbin/ioreg"), &["-l", "-w0", "-r", "-d", "1", "-c", "IOUSBHostInterface"]).await.unwrap();
        let devices = run(Path::new("/usr/sbin/ioreg"), &["-l", "-w0", "-r", "-d", "1", "-c", "IOUSBHostDevice"]).await.unwrap();
        let mut phones = on_usb(&interfaces, Some(&devices), &known);
        let adb = binary().expect("adb");
        let rows = listed(&run(&adb, &["devices", "-l"]).await.unwrap());
        for phone in &mut phones {
            phone.seen = seen_in(&rows, phone);
        }
        let busy = busy_in(&run(Path::new("/bin/ps"), &["-axww", "-o", "pid=,command="]).await.unwrap());
        eprintln!("adb {}\nlisted {rows:?}\nphones {phones:?}\nbusy {busy:?}", adb.display());
    }

    #[test]
    fn maestro_a_gradle_build_or_an_adb_command_use_adb_the_server_and_an_idle_gradle_daemon_do_not() {
        let quiet = "13317 adb -L tcp:5037 fork-server server --reply-fd 4\n\
                     24143 /Users/x/.gradle/jdks/jdk-21/bin/java --add-opens=java.base/java.lang=ALL-UNNAMED -cp /Users/x/.gradle/wrapper/dists/gradle-8.14-bin/lib/gradle-daemon-main-8.14.jar org.gradle.launcher.daemon.bootstrap.GradleDaemon 8.14\n\
                     14052 /Users/x/.local/bin/claude --model opus Run maestro.cli.AppKt and org.gradle.wrapper.GradleWrapperMain\n";
        assert_eq!(busy_in(quiet), None);
        let maestro = format!("{quiet}13480 /Users/x/.sdkman/candidates/java/current/bin/java -classpath /Users/x/.maestro/lib/* maestro.cli.AppKt --device SERIAL0123456789 test flow.yaml\n");
        assert_eq!(busy_in(&maestro).as_deref(), Some("Maestro (pid 13480)"));
        let gradle = format!("{quiet}  501 /usr/bin/java -Xmx64m -classpath /p/gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain installDebug\n");
        assert_eq!(busy_in(&gradle).as_deref(), Some("a Gradle build (pid 501)"));
        let install = format!("{quiet}777 /opt/homebrew/bin/adb -s SERIAL0123456789 install -r app.apk\n");
        assert_eq!(busy_in(&install).as_deref(), Some("`adb -s SERIAL0123456789 install` (pid 777)"));
    }
}
