//! The secret broker. A secret never reaches a model's context: `otto secret run <name>… -- <command>` asks the
//! daemon, which reads the secret from the owner's Bitwarden — only from its `Otto` folder — once the owner allowed
//! it on the phone, and hands the value to the client, which puts it into the command's environment only.
//!
//! Bitwarden stays locked until the owner unlocks it at the terminal (`otto secret unlock`): the daemon keeps the
//! session key in memory and forgets it on `otto secret lock` or a restart. And once a day the daemon checks the
//! API tokens in `~/.config/tokens/` and `~/.config/github-token` and warns before one expires.

use super::route::Landing;
use super::Daemon;
use super::ask::{Notify, Outcome, Session};
use crate::log::{log, now_ms};
use crate::protocol::{AskKind, AskOption};
use crate::socket::{Connection, Reply};
use anyhow::{Context, Result, bail};
use serde::Deserialize;
use serde_json::Value;
use std::collections::HashMap;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::Mutex;

const FOLDER: &str = "Otto";
const WARN_DAYS: i64 = 7;

/// `~/.config/otto/secrets.json`: `{ "folder"?, "noApproval"?: [names] }`.
#[derive(Default, Deserialize)]
#[serde(rename_all = "camelCase")]
struct Config {
    folder: Option<String>,
    #[serde(default)]
    no_approval: Vec<String>,
}

#[derive(Default)]
pub struct Secrets {
    session: Mutex<Option<String>>,
    /// When each token was last warned about, so a warning comes once a day.
    warned: Mutex<HashMap<String, i64>>,
}

fn config() -> Config {
    std::fs::read(crate::paths::config_dir().join("secrets.json"))
        .ok()
        .and_then(|bytes| serde_json::from_slice(&bytes).ok())
        .unwrap_or_default()
}

impl Daemon {
    pub(super) async fn secret(
        &self,
        action: &str,
        names: Vec<String>,
        command: &str,
        holder: &str,
        connection: &mut Connection,
    ) -> Result<()> {
        let message = match action {
            "session" => {
                if command.trim().is_empty() {
                    bail!("an empty session key");
                }
                let key = command.trim().to_owned();
                let bw = crate::paths::program("bw").context("the Bitwarden CLI (`bw`) is not installed")?;
                let check = tokio::process::Command::new(&bw)
                    .env("BITWARDENCLI_APPDATA_DIR", crate::paths::bitwarden_dir())
                    .args(["unlock", "--check", "--nointeraction", "--session", &key])
                    .stdin(std::process::Stdio::null())
                    .output()
                    .await?;
                if !check.status.success() {
                    let error = String::from_utf8_lossy(&check.stderr);
                    bail!("the daemon's bw does not take this session key: {}", error.trim());
                }
                *self.secrets.session.lock().await = Some(key);
                log!("secret: Bitwarden unlocked for the daemon");
                "Bitwarden unlocked for the daemon until `otto secret lock` or a restart".to_owned()
            }
            "lock" => {
                *self.secrets.session.lock().await = None;
                "locked".to_owned()
            }
            "list" => {
                let items = self.folder_items().await?;
                let mut names: Vec<String> = items.into_iter().map(|(name, _)| name).collect();
                names.sort();
                if names.is_empty() { format!("no secrets in the {FOLDER} folder") } else { names.join("\n") }
            }
            "run" => {
                if names.is_empty() {
                    bail!("which secrets: their names");
                }
                let config = config();
                let asked: Vec<&String> = names.iter().filter(|name| !config.no_approval.contains(name)).collect();
                if !asked.is_empty() {
                    let list = asked.iter().map(|name| name.as_str()).collect::<Vec<_>>().join(", ");
                    let text = format!("{list}\nfor: {command}\nby: {holder}");
                    if !self.approve("Secret", &text).await {
                        bail!("the owner did not allow {list}");
                    }
                }
                let items = self.folder_items().await?;
                let mut env = Vec::new();
                for name in &names {
                    let item = items.iter().find(|(item, _)| item == name).map(|(_, item)| item).with_context(|| format!("no secret {name} in the {FOLDER} folder"))?;
                    env.push((variable(name), value(item).with_context(|| format!("{name} holds no password, note or `value` field"))?));
                }
                log!("secret: {} for {holder}", names.join(", "));
                return connection.reply(&Reply::Secrets { env }).await;
            }
            action => bail!("no action {action}: session, lock, list, run"),
        };
        connection.reply(&Reply::Done { message, queued: None }).await
    }

    /// The items of the Otto folder, by name.
    async fn folder_items(&self) -> Result<Vec<(String, Value)>> {
        let session = self.secrets.session.lock().await.clone().context("Bitwarden is locked for the daemon: `otto secret unlock` at the terminal")?;
        let bw = crate::paths::program("bw").context("the Bitwarden CLI (`bw`) is not installed")?;
        let folder_name = config().folder.unwrap_or_else(|| FOLDER.to_owned());
        let bw_json = |args: Vec<String>| {
            let bw = bw.clone();
            let session = session.clone();
            async move {
                let output = tokio::process::Command::new(&bw).env("BITWARDENCLI_APPDATA_DIR", crate::paths::bitwarden_dir()).args(&args).arg("--session").arg(&session).arg("--nointeraction").stdin(std::process::Stdio::null()).output().await?;
                if !output.status.success() || output.stdout.is_empty() {
                    let error = String::from_utf8_lossy(&output.stderr);
                    let error = error.lines().find(|line| !line.trim().is_empty()).unwrap_or("no answer").trim();
                    bail!("bw {}: {error} — `otto secret unlock` again", args.first().map(String::as_str).unwrap_or(""));
                }
                Ok::<Value, anyhow::Error>(serde_json::from_slice(&output.stdout)?)
            }
        };
        let folders = bw_json(vec!["list".into(), "folders".into()]).await?;
        let folder = folders
            .as_array()
            .into_iter()
            .flatten()
            .find(|folder| folder["name"].as_str() == Some(folder_name.as_str()))
            .and_then(|folder| folder["id"].as_str().map(str::to_owned))
            .with_context(|| format!("no {folder_name} folder in Bitwarden: make it, and put Otto's secrets there"))?;
        let items = bw_json(vec!["list".into(), "items".into(), "--folderid".into(), folder]).await?;
        Ok(items
            .as_array()
            .into_iter()
            .flatten()
            .filter_map(|item| Some((item["name"].as_str()?.to_owned(), item.clone())))
            .collect())
    }

    /// A permission ask on the phone; `true` once the owner allows.
    pub(super) async fn approve(&self, title: &str, text: &str) -> bool {
        let session = Session { id: String::new(), account_id: String::new(), alias: String::new(), project: "Otto".to_owned(), about: Default::default() };
        let mut ask = self.new_ask(&session, AskKind::Permission, title.to_owned(), text.to_owned(), super::ask::LIFETIME);
        ask.options = Some(vec![
            AskOption { id: "allow".to_owned(), label: "Allow".to_owned() },
            AskOption { id: "deny".to_owned(), label: "Deny".to_owned() },
        ]);
        let opened = match self.open_ask(ask, super::glance::Glance::new(title, super::glance::ASKS_PERMISSION), Notify::Now, Landing::Nowhere).await {
            Ok(Some(opened)) => opened,
            _ => return false,
        };
        let outcome = self.wait(&opened, std::future::pending(), std::future::pending()).await;
        let allowed = matches!(&outcome, Outcome::Phone(answer) if answer.option_id.as_deref() == Some("allow"));
        self.close_ask(opened, &outcome).await;
        allowed
    }
}

/// `gitlab-token` → `GITLAB_TOKEN`.
fn variable(name: &str) -> String {
    name.chars().map(|c| if c.is_ascii_alphanumeric() { c.to_ascii_uppercase() } else { '_' }).collect()
}

/// A login's password, a custom field `value`, else a secure note's text.
fn value(item: &Value) -> Option<String> {
    let text = |value: &Value| value.as_str().filter(|text| !text.is_empty()).map(str::to_owned);
    text(&item["login"]["password"])
        .or_else(|| {
            item["fields"].as_array()?.iter().find(|field| field["name"].as_str() == Some("value")).and_then(|field| text(&field["value"]))
        })
        .or_else(|| text(&item["notes"]))
}

/// Once a day: the API tokens that expire within a week.
pub async fn watch_tokens(daemon: Arc<Daemon>) {
    tokio::time::sleep(Duration::from_secs(5 * 60)).await;
    loop {
        for (name, expires_at) in token_expiries().await {
            let days = (expires_at - now_ms()) / (24 * 60 * 60 * 1000);
            if days > WARN_DAYS {
                continue;
            }
            let mut warned = daemon.secrets.warned.lock().await;
            if warned.get(&name).is_some_and(|at| at + 23 * 60 * 60 * 1000 > now_ms()) {
                continue;
            }
            warned.insert(name.clone(), now_ms());
            drop(warned);
            let text = if days < 0 { format!("The API token {name} has expired.") } else { format!("The API token {name} expires in {days} day(s).") };
            log!("secret: {text}");
            if daemon.assistant.is_here() {
                daemon.tell_event(&format!("{text} Tell the owner, and how to renew it."), None, super::assistant::triage::Kind::Tell).await;
            }
        }
        tokio::time::sleep(Duration::from_secs(24 * 60 * 60)).await;
    }
}

/// The tokens whose expiry their API tells: GitHub's (`~/.config/github-token`) and GitLab hosts'
/// (`~/.config/tokens/<host>` with `gitlab` in the name). Unreachable hosts (no VPN) are skipped.
async fn token_expiries() -> Vec<(String, i64)> {
    let mut found = Vec::new();
    let client = reqwest::Client::builder().timeout(Duration::from_secs(15)).build();
    let Ok(client) = client else { return found };
    let home = crate::accounts::home();
    if let Ok(token) = std::fs::read_to_string(home.join(".config/github-token")) {
        let response = client
            .get("https://api.github.com/user")
            .bearer_auth(token.trim())
            .header("User-Agent", "otto")
            .send()
            .await;
        if let Ok(response) = response
            && let Some(expiry) = response.headers().get("github-authentication-token-expiration").and_then(|value| value.to_str().ok())
            && let Ok(time) = chrono::DateTime::parse_from_str(expiry, "%Y-%m-%d %H:%M:%S %z")
        {
            found.push(("github-token".to_owned(), time.timestamp_millis()));
        }
    }
    if let Ok(entries) = std::fs::read_dir(home.join(".config/tokens")) {
        for entry in entries.flatten() {
            let host = entry.file_name().to_string_lossy().into_owned();
            if !host.contains("gitlab") {
                continue;
            }
            let Ok(token) = std::fs::read_to_string(entry.path()) else { continue };
            let url = format!("https://{host}/api/v4/personal_access_tokens/self");
            let Ok(response) = client.get(&url).header("PRIVATE-TOKEN", token.trim()).send().await else { continue };
            let Ok(body) = response.json::<Value>().await else { continue };
            if let Some(date) = body["expires_at"].as_str()
                && let Ok(date) = chrono::NaiveDate::parse_from_str(date, "%Y-%m-%d")
                && let Some(time) = date.and_hms_opt(0, 0, 0)
            {
                found.push((host, time.and_utc().timestamp_millis()));
            }
        }
    }
    found
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn names_become_variables_and_values_come_from_the_item() {
        assert_eq!(variable("gitlab-token"), "GITLAB_TOKEN");
        assert_eq!(value(&json!({ "login": { "password": "p" } })).as_deref(), Some("p"));
        assert_eq!(value(&json!({ "fields": [{ "name": "value", "value": "v" }] })).as_deref(), Some("v"));
        assert_eq!(value(&json!({ "notes": "n" })).as_deref(), Some("n"));
        assert_eq!(value(&json!({ "login": { "password": "" } })), None);
    }
}
