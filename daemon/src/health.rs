//! The daemon's health as it writes it to `~/.config/otto/health.json` every minute, and the checks `otto doctor`
//! makes: each is ok or fails with the reason. Doctor only reads — this computer's files, the daemon's socket,
//! `tmux -V`, `adb version` — so it starts nothing and never reaches Firebase.

use crate::firebase::Listen;
use crate::log::now_ms;
use serde::{Deserialize, Serialize};
use std::path::{Path, PathBuf};
use std::time::Duration;

/// How often the daemon writes its health.
pub const EVERY: Duration = Duration::from_secs(60);
/// Health older than this is a daemon that stopped or hangs.
const STALE: i64 = 3 * 60 * 1000;
/// A listener not connected right now is fine when it heard Firebase this lately: it is reconnecting.
const QUIET: i64 = 2 * 60 * 1000;

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Health {
    /// Ms since the epoch, as every time here.
    pub written_at: i64,
    pub started_at: i64,
    pub version: String,
    /// The commit the daemon was built from.
    pub sha: String,
    /// The database is the local emulator, which takes no token.
    pub emulator: bool,
    /// No Firebase: the database is in the daemon's memory.
    #[serde(default)]
    pub alone: bool,
    pub token: Token,
    pub open_streams: usize,
    pub listens: Vec<Listen>,
    /// A phone on USB that adb does not see.
    #[serde(default)]
    pub adb_trouble: Option<String>,
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Token {
    pub expires_at: Option<i64>,
    /// Why none could be had.
    pub error: Option<String>,
}

/// One line of `otto doctor`.
#[derive(Debug, PartialEq)]
pub struct Check {
    pub name: &'static str,
    pub ok: bool,
    pub said: String,
}

impl Check {
    fn new(name: &'static str, outcome: Result<String, String>) -> Self {
        let ok = outcome.is_ok();
        Self { name, ok, said: outcome.unwrap_or_else(|said| said) }
    }

    pub fn line(&self) -> String {
        format!("{:<5} {:<10} {}", if self.ok { "ok" } else { "fail" }, self.name, self.said)
    }
}

fn ago(since: i64, now: i64) -> String {
    match (now - since).max(0) / 1000 {
        seconds if seconds < 120 => format!("{seconds} s ago"),
        seconds if seconds < 7200 => format!("{} min ago", seconds / 60),
        seconds => format!("{} h ago", seconds / 3600),
    }
}

fn clock(at: i64) -> String {
    chrono::DateTime::from_timestamp_millis(at)
        .map(|time| time.with_timezone(&chrono::Local).format("%Y-%m-%d %H:%M").to_string())
        .unwrap_or_else(|| at.to_string())
}

/// The health the daemon wrote, when it is fresh; else why there is nothing to go by.
fn fresh(health: &Result<Health, String>, now: i64) -> Result<&Health, String> {
    let health = health.as_ref().map_err(Clone::clone)?;
    if now - health.written_at > STALE {
        return Err(format!("health.json is stale, written {}", ago(health.written_at, now)));
    }
    Ok(health)
}

/// The daemon answers on its socket (`answers`, else why not) and writes its health.
fn daemon(health: &Result<Health, String>, answers: &Result<(), String>, now: i64) -> Check {
    let outcome = match (answers, fresh(health, now)) {
        (Ok(()), Ok(health)) => Ok(format!(
            "otto {} ({}), up since {}, health written {}",
            health.version,
            health.sha,
            clock(health.started_at),
            ago(health.written_at, now)
        )),
        (Err(error), Ok(_)) => Err(format!("does not answer: {error}")),
        (Err(error), Err(reason)) => Err(format!("does not answer: {error}; {reason}")),
        (Ok(()), Err(reason)) => Err(reason),
    };
    Check::new("daemon", outcome)
}

fn token(health: &Result<Health, String>, now: i64) -> Check {
    let outcome = fresh(health, now).and_then(|health| match (&health.token.error, health.token.expires_at) {
        _ if health.emulator => Ok("the database emulator takes none".to_owned()),
        (Some(error), _) => Err(error.clone()),
        _ if health.alone => Ok("none: no Firebase here, so no phone and no other computer".to_owned()),
        (None, Some(at)) if at > now => Ok(format!("good until {}", clock(at))),
        (None, Some(at)) => Err(format!("expired {}", clock(at))),
        (None, None) => Err("none".to_owned()),
    });
    Check::new("token", outcome)
}

fn listeners(health: &Result<Health, String>, now: i64) -> Check {
    let outcome = fresh(health, now).and_then(|health| {
        // Judged as of the writing: the file may be a minute old.
        let deaf = |listen: &&Listen| {
            !listen.connected && listen.last_ok_at.is_none_or(|at| health.written_at - at > QUIET)
        };
        let lost: Vec<String> = health
            .listens
            .iter()
            .filter(deaf)
            .map(|listen| {
                let heard = listen.last_ok_at.map_or("never heard".to_owned(), |at| format!("last heard {}", ago(at, now)));
                let why = listen.error.as_deref().map(|error| format!(": {error}")).unwrap_or_default();
                format!("{} ({heard}{why})", listen.path)
            })
            .collect();
        let all = health.listens.len();
        let streams = format!("{} stream(s) open", health.open_streams);
        if all == 0 {
            Err(format!("none; {streams}"))
        } else if lost.is_empty() {
            Ok(format!("{all} listening, {streams}"))
        } else {
            Err(format!("{} of {all} lost, {streams}\n        {}", lost.len(), lost.join("\n        ")))
        }
    });
    Check::new("listeners", outcome)
}

/// Every alias's settings run otto's hooks, and every account listed is there.
fn hooks(aliases: std::io::Result<Vec<(String, PathBuf)>>, troubles: &[String]) -> Check {
    let outcome = aliases.map_err(|error| error.to_string()).and_then(|aliases| {
        if !troubles.is_empty() {
            return Err(format!("{} (`accounts` in daemon.json)", troubles.join("; ")));
        }
        if aliases.is_empty() {
            return Err("no account: none in `accounts` of daemon.json, and no ~/.claude-<name>/settings.json".to_owned());
        }
        let mut wrong = Vec::new();
        for (alias, dir) in &aliases {
            let settings = std::fs::read(dir.join("settings.json"))
                .map_err(|error| error.to_string())
                .and_then(|bytes| serde_json::from_slice(&bytes).map_err(|error| error.to_string()));
            let missing = match settings {
                Ok(settings) => crate::install::missing_hooks(&settings),
                Err(error) => vec![format!("settings.json: {error}")],
            };
            if !missing.is_empty() {
                wrong.push(format!("{alias}: {}", missing.join(", ")));
            }
        }
        if wrong.is_empty() {
            let names: Vec<&str> = aliases.iter().map(|(alias, _)| alias.as_str()).collect();
            Ok(format!("installed in {}", names.join(", ")))
        } else {
            Err(format!("{} (`otto install`)", wrong.join("; ")))
        }
    });
    Check::new("hooks", outcome)
}

/// The first line the program at `path` prints for `argument`.
async fn version(path: Option<PathBuf>, argument: &str, absent: &str) -> Result<String, String> {
    let path = path.ok_or_else(|| absent.to_owned())?;
    let mut command = tokio::process::Command::new(&path);
    command.arg(argument).kill_on_drop(true);
    let output = tokio::time::timeout(Duration::from_secs(10), command.output())
        .await
        .map_err(|_| format!("{} hung", path.display()))?
        .map_err(|error| format!("{}: {error}", path.display()))?;
    if !output.status.success() {
        return Err(format!("{}: {}", path.display(), String::from_utf8_lossy(&output.stderr).trim()));
    }
    let said = String::from_utf8_lossy(&output.stdout).lines().next().unwrap_or_default().to_owned();
    Ok(format!("{said} ({})", path.display()))
}

async fn tmux(path: Option<PathBuf>) -> Check {
    Check::new("tmux", version(path, "-V", "not installed").await)
}

/// `adb version` asks the program alone: no adb server is started. The phone is the daemon's look.
async fn adb(path: Option<PathBuf>, health: &Result<Health, String>, now: i64) -> Check {
    let mut outcome = version(path, "version", "no adb (platform-tools) found").await;
    if outcome.is_ok()
        && let Ok(health) = fresh(health, now)
        && let Some(trouble) = &health.adb_trouble
    {
        outcome = Err(trouble.clone());
    }
    Check::new("adb", outcome)
}

/// The health file at `path`.
pub fn read(path: &Path) -> Result<Health, String> {
    let bytes = std::fs::read(path).map_err(|error| match error.kind() {
        std::io::ErrorKind::NotFound => format!("no {}", path.display()),
        _ => format!("{}: {error}", path.display()),
    })?;
    serde_json::from_slice(&bytes).map_err(|error| format!("{}: {error}", path.display()))
}

/// What `otto doctor` looks at.
pub struct Looked {
    pub health: Result<Health, String>,
    /// Whether the daemon answered on its socket.
    pub answers: Result<(), String>,
    pub aliases: std::io::Result<Vec<(String, PathBuf)>>,
    /// The accounts of the owner's list that cannot be used.
    pub troubles: Vec<String>,
    pub tmux: Option<PathBuf>,
    pub adb: Option<PathBuf>,
}

pub async fn checks(looked: Looked) -> Vec<Check> {
    let now = now_ms();
    let Looked { health, answers, aliases, troubles, tmux: tmux_path, adb: adb_path } = looked;
    vec![
        daemon(&health, &answers, now),
        token(&health, now),
        listeners(&health, now),
        hooks(aliases, &troubles),
        tmux(tmux_path).await,
        adb(adb_path, &health, now).await,
        update(crate::update::Seen::read()),
    ]
}

/// A newer Otto is a word, not a failure.
fn update(seen: crate::update::Seen) -> Check {
    let newer = seen.newer.map(|newer| crate::update::line(&newer));
    Check::new("update", Ok(newer.unwrap_or_else(|| "none seen".to_owned())))
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::os::unix::fs::PermissionsExt;

    fn healthy(now: i64) -> Health {
        Health {
            written_at: now - 20_000,
            started_at: now - 3_600_000,
            version: "0.1.0".into(),
            sha: "abc1234".into(),
            emulator: false,
            alone: false,
            token: Token { expires_at: Some(now + 1_800_000), error: None },
            open_streams: 1,
            listens: vec![Listen { path: "commands/m1".into(), connected: true, last_ok_at: Some(now - 25_000), error: None }],
            adb_trouble: None,
        }
    }

    /// A program that prints `said`.
    fn program(folder: &Path, name: &str, said: &str) -> PathBuf {
        let path = folder.join(name);
        std::fs::write(&path, format!("#!/bin/sh\necho '{said}'\n")).unwrap();
        std::fs::set_permissions(&path, std::fs::Permissions::from_mode(0o755)).unwrap();
        path
    }

    fn passed(checks: &[Check]) -> Vec<(&str, bool)> {
        checks.iter().map(|check| (check.name, check.ok)).collect()
    }

    #[tokio::test]
    async fn doctor_says_ok_or_fail_for_each_check() {
        let folder = std::env::temp_dir().join(format!("otto-doctor-{}", std::process::id()));
        let alias = folder.join(".claude-personal");
        std::fs::create_dir_all(&alias).unwrap();
        let hooks: serde_json::Map<String, serde_json::Value> = ["Notification", "PermissionRequest", "Stop", "StopFailure", "SessionStart", "UserPromptSubmit", "PreToolUse", "SessionEnd"]
            .into_iter()
            .map(|event| (event.to_owned(), serde_json::json!([{ "hooks": [{ "command": format!("otto hook {event}") }] }])))
            .collect();
        std::fs::write(alias.join("settings.json"), serde_json::json!({ "hooks": hooks }).to_string()).unwrap();
        let looked = |health, answers, aliases, tool: Option<PathBuf>| Looked { health, answers, aliases, troubles: Vec::new(), tmux: tool.clone(), adb: tool };
        // A fake for both: nothing of this computer's is asked.
        let tool = program(&folder, "tool", "tool 1.0");
        let now = now_ms();
        let aliases = Ok(vec![("personal".to_owned(), alias.clone())]);
        let good = checks(looked(Ok(healthy(now)), Ok(()), aliases, Some(tool.clone()))).await;
        assert_eq!(
            passed(&good),
            [("daemon", true), ("token", true), ("listeners", true), ("hooks", true), ("tmux", true), ("adb", true), ("update", true)],
            "{good:?}"
        );
        assert!(good.iter().all(|check| check.line().starts_with("ok ")));

        let none = checks(looked(Err("no health.json".into()), Err("no socket".into()), Ok(vec![]), None)).await;
        let (update, none) = none.split_last().unwrap();
        assert!(none.iter().all(|check| !check.ok && check.line().starts_with("fail ")), "{none:?}");
        // A newer Otto, or not having looked for one, is no failure.
        assert!(update.name == "update" && update.ok);

        let mut bad = healthy(now);
        bad.token = Token { expires_at: None, error: Some("token request: 400".into()) };
        bad.listens.push(Listen { path: "relay/m1".into(), error: Some("401".into()), ..Listen::default() });
        bad.adb_trouble = Some("ABR is on USB, not in adb".into());
        let aliases = Ok(vec![("bare".to_owned(), folder.join("nowhere"))]);
        let bad = checks(looked(Ok(bad), Ok(()), aliases, Some(tool.clone()))).await;
        assert_eq!(
            passed(&bad),
            [("daemon", true), ("token", false), ("listeners", false), ("hooks", false), ("tmux", true), ("adb", false), ("update", true)],
            "{bad:?}"
        );
        assert!(bad[2].said.contains("1 of 2 lost") && bad[2].said.contains("relay/m1 (never heard: 401)"), "{}", bad[2].said);

        // With no Firebase none is needed; with a key whose database is not found, that is what fails.
        let alone = Health { alone: true, token: Token::default(), ..healthy(now) };
        assert!(token(&Ok(alone.clone()), now).line().starts_with("ok    token      none: no Firebase here"));
        let lost = Health { token: Token { expires_at: None, error: Some("the database of p is not found".into()) }, ..alone };
        assert!(!token(&Ok(lost), now).ok);

        // A stale file says nothing of now, and a listener just reconnecting is fine.
        let stale = Ok(Health { written_at: now - STALE - 1000, ..healthy(now) });
        assert!([daemon(&stale, &Ok(()), now), token(&stale, now), listeners(&stale, now)].iter().all(|check| !check.ok));
        let mut reconnecting = healthy(now);
        reconnecting.listens[0].connected = false;
        assert!(listeners(&Ok(reconnecting), now).ok);
        std::fs::remove_dir_all(&folder).unwrap();
    }
}
