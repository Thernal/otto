//! The archive of closed agents (`docs/protocol` → The archive): one file a session, `~/.config/otto/archive/
//! <sessionId>.json` — the entry `/archive` holds and the agent's chat, copied from its transcript, which Claude Code
//! deletes in time. All are kept here; `/archive/{macId}` and the store's `archive` topic hold the newest `KEPT`.
//!
//! An entry is written before a session leaves `/live`, whatever ended it: its `SessionEnd`, its pane dying, or a
//! close (`Daemon::archive_session`, before the pane is killed). It is built from what the daemon knows and the
//! transcript, never from the pane, so nothing is lost when that dies first. A session that never did anything leaves
//! no entry. One that starts again (`--resume`) is no longer closed, and its entry goes.

use super::history::{self, Message};
use super::live::Known;
use super::{Daemon, body, transcript};
use super::ask::shortened;
use super::assistant::report;
use crate::log::{log, now_ms};
use crate::protocol::{ArchiveEntry, LiveState};
use anyhow::{Context, Result, bail};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};
use std::collections::{HashMap, HashSet};
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::{Mutex, Notify};

/// How many entries the database and the desktop hold.
const KEPT: usize = 100;
/// How many results a search answers, at most.
const RESULTS: usize = 50;
/// A result's and a check's characters, at most.
const RESULT_LENGTH: usize = 300;
/// A search hit's characters before and after the word found.
const BEFORE_HIT: usize = 40;
const AFTER_HIT: usize = 80;
/// How long until a database that did not take the entries is tried again.
const RETRY: Duration = Duration::from_secs(30);

/// A session's file in the archive.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct Record {
    session_id: String,
    entry: ArchiveEntry,
    messages: Vec<Message>,
}

impl Record {
    fn closed(&self) -> i64 {
        self.entry.closed.unwrap_or_default()
    }
}

pub struct Closed {
    directory: PathBuf,
    /// Held while a file is read to be written again.
    writing: Mutex<()>,
    /// The database may no longer hold the newest entries.
    stale: Notify,
}

impl Default for Closed {
    fn default() -> Self {
        Self::at(crate::paths::config_dir().join("archive"))
    }
}

impl Closed {
    pub fn at(directory: PathBuf) -> Self {
        Self { directory, writing: Mutex::new(()), stale: Notify::new() }
    }

    /// The file of `session_id`; an id that is no plain name is refused, as it names a file and a database key.
    fn file(&self, session_id: &str) -> Result<PathBuf> {
        let plain = |c: char| c.is_ascii_alphanumeric() || c == '-' || c == '_';
        if session_id.is_empty() || !session_id.chars().all(plain) {
            bail!("no closed agent {session_id}");
        }
        Ok(self.directory.join(format!("{session_id}.json")))
    }

    async fn read(&self, session_id: &str) -> Option<Record> {
        let bytes = tokio::fs::read(self.file(session_id).ok()?).await.ok()?;
        serde_json::from_slice(&bytes).ok()
    }

    /// The entry of `session_id`, as the database holds it.
    pub(super) async fn entry(&self, session_id: &str) -> Option<ArchiveEntry> {
        self.read(session_id).await.map(|record| record.entry)
    }

    /// Every entry kept on this computer, the last closed first. A file that does not read is left out and logged.
    async fn all(&self) -> Result<Vec<Record>> {
        let directory = self.directory.clone();
        tokio::task::spawn_blocking(move || {
            let files = match std::fs::read_dir(&directory) {
                Ok(files) => files,
                Err(error) if error.kind() == std::io::ErrorKind::NotFound => return Ok(Vec::new()),
                Err(error) => return Err(error).with_context(|| format!("reading {}", directory.display())),
            };
            let mut records = Vec::new();
            for file in files {
                let path = file?.path();
                if path.extension().is_none_or(|extension| extension != "json") {
                    continue;
                }
                let read = std::fs::read(&path).map_err(anyhow::Error::from);
                match read.and_then(|bytes| Ok(serde_json::from_slice::<Record>(&bytes)?)) {
                    Ok(record) => records.push(record),
                    Err(error) => log!("archive: {}: {error:#}", path.display()),
                }
            }
            records.sort_by(|a, b| b.closed().cmp(&a.closed()).then_with(|| b.session_id.cmp(&a.session_id)));
            Ok(records)
        })
        .await?
    }

    async fn save(&self, record: &Record) -> Result<()> {
        let path = self.file(&record.session_id)?;
        crate::paths::write_atomic(&path, &serde_json::to_vec(record)?).with_context(|| format!("writing {}", path.display()))
    }
}

impl Daemon {
    /// Archives the session as it is now — what a close does **before** it ends the pane. `Ok` once the entry and the
    /// chat are on this computer's disk (and in the desktop's store); the database follows without being waited for.
    pub(super) async fn archive_session(&self, session_id: &str) -> Result<()> {
        let known = self.sessions.held(session_id).await.context("the daemon does not know this session")?;
        self.archive_known(session_id, &known, false).await?;
        Ok(())
    }

    /// Writes the entry of `known`; `None` when it never did anything. `ended`: the session is gone, so an entry
    /// written since it last changed keeps its closing time (a write tried again).
    pub(super) async fn archive_known(&self, session_id: &str, known: &Known, ended: bool) -> Result<Option<ArchiveEntry>> {
        let _writing = self.closed.writing.lock().await;
        let before = self.closed.read(session_id).await;
        let closed = before
            .as_ref()
            .and_then(|record| record.entry.closed)
            .filter(|closed| ended && *closed >= known.live.updated_at)
            .unwrap_or_else(now_ms);
        let (session_id, known) = (session_id.to_owned(), known.clone());
        let record = tokio::task::spawn_blocking(move || record(session_id, &known, before, closed)).await?;
        let Some(record) = record else { return Ok(None) };
        self.closed.save(&record).await?;
        self.publish_local("archive", Some(&self.mac.id), &record.session_id, Some(serde_json::to_value(&record.entry)?));
        self.closed.stale.notify_one();
        Ok(Some(record.entry))
    }

    /// The session runs again: it is no closed agent.
    pub(super) async fn unarchive(&self, session_id: &str) {
        let Ok(file) = self.closed.file(session_id) else { return };
        let _writing = self.closed.writing.lock().await;
        match tokio::fs::remove_file(&file).await {
            Ok(()) => {
                log!("archive: {session_id} runs again");
                self.publish_local("archive", Some(&self.mac.id), session_id, None);
                self.closed.stale.notify_one();
            }
            Err(error) if error.kind() == std::io::ErrorKind::NotFound => {}
            Err(error) => log!("archive: {}: {error}", file.display()),
        }
    }

    /// `archiveSearch`: the entries holding every word of `query` — in their name, repo, branch, result, check or
    /// messages — the last closed first, each with a `hit` from the chat when its own fields do not hold them all.
    pub(super) async fn search_archive(&self, query: &str) -> Result<String> {
        let words: Vec<String> = query.split_whitespace().map(str::to_lowercase).collect();
        if words.is_empty() {
            bail!("no q");
        }
        let results: Vec<Value> = self
            .closed
            .all()
            .await?
            .iter()
            .filter_map(|record| found(record, &words))
            .take(RESULTS)
            .collect();
        Ok(json!({ "results": results }).to_string())
    }

    /// `archiveOpen`: a page of a closed agent's chat, as `history`.
    pub(super) async fn open_archive(&self, session_id: &str, before: Option<&str>, limit: Option<usize>) -> Result<String> {
        let record = self.closed.read(session_id).await.with_context(|| format!("no closed agent {session_id}"))?;
        Ok(history::chat_paged(&record.messages, history::Anchor::Before(before), limit))
    }

    /// Puts the store and `/archive/{macId}` right: the newest `KEPT` entries there, no others.
    async fn sync_archive(&self) -> Result<()> {
        let mut newest = self.closed.all().await?;
        let older: Vec<Record> = newest.split_off(newest.len().min(KEPT));
        for record in &older {
            self.publish_local("archive", Some(&self.mac.id), &record.session_id, None);
        }
        let mut wanted = HashMap::new();
        let mut kept = std::collections::HashSet::new();
        for record in &newest {
            let value = serde_json::to_value(&record.entry)?;
            self.publish_local("archive", Some(&self.mac.id), &record.session_id, Some(value.clone()));
            // A local Otto's worker is archived on this Mac alone.
            if self.kept_here(&record.session_id).await {
                kept.insert(record.session_id.clone());
            } else {
                wanted.insert(record.session_id.clone(), value);
            }
        }
        let path = format!("archive/{}", self.mac.id);
        let held = self.firebase.get::<HashMap<String, Value>>(&path).await?.unwrap_or_default();
        let (put, delete) = changes(&wanted, &held);
        for session_id in put {
            self.firebase.put(&format!("{path}/{session_id}"), &wanted[&session_id]).await?;
        }
        for session_id in delete {
            if !kept.contains(&session_id) {
                self.publish_local("archive", Some(&self.mac.id), &session_id, None);
            }
            self.firebase.delete(&format!("{path}/{session_id}")).await?;
        }
        Ok(())
    }
}

/// Keeps the store and the database at the archive's newest entries: at start, after each change, and again until the
/// database takes it.
pub async fn keep(daemon: Arc<Daemon>) {
    loop {
        match daemon.sync_archive().await {
            Ok(()) => daemon.closed.stale.notified().await,
            Err(error) => {
                log!("archive: {error:#}");
                tokio::time::sleep(RETRY).await;
            }
        }
    }
}

/// What to write and what to remove so that the database's `held` entries are the `wanted` ones.
fn changes(wanted: &HashMap<String, Value>, held: &HashMap<String, Value>) -> (Vec<String>, Vec<String>) {
    let mut put: Vec<String> =
        wanted.iter().filter(|(id, value)| held.get(*id) != Some(value)).map(|(id, _)| id.clone()).collect();
    let kept: HashSet<&String> = wanted.keys().collect();
    let mut delete: Vec<String> = held.keys().filter(|id| !kept.contains(id)).cloned().collect();
    put.sort();
    delete.sort();
    (put, delete)
}

/// The file of a session closed at `closed`, keeping from `before` what can no longer be read; `None` for a session
/// with no message, name or task, and no entry before.
fn record(session_id: String, known: &Known, before: Option<Record>, closed: i64) -> Option<Record> {
    let live = &known.live;
    let mut messages = known.transcript.as_deref().and_then(|path| history::all(path).ok()).unwrap_or_default();
    let (earlier, held) = before.map(|record| (Some(record.entry), record.messages)).unwrap_or_default();
    if messages.is_empty() {
        messages = held;
    }
    let name = live.shown_name().or(live.title.as_deref()).map(str::to_owned);
    if messages.is_empty() && name.is_none() && known.task.is_none() && earlier.is_none() {
        return None;
    }
    let earlier = earlier.unwrap_or_default();
    let opened = messages.iter().map(|message| message.at).find(|at| *at > 0).or(earlier.opened).or(known.opened);
    // The last ended turn's text, else the last thing Claude wrote.
    let said = known.transcript.as_deref().and_then(transcript::last_turn).map(|turn| turn.text).or_else(|| {
        messages.iter().rev().find(|message| message.role == "assistant").map(|message| message.text.clone())
    });
    let (result, checked) = said.as_deref().map(outcome).unwrap_or_default();
    // A failure is what it broke on, which its line says.
    let result = match live.state {
        LiveState::Failed => live.last_line.clone().or(result),
        _ => result.or_else(|| live.last_line.clone()),
    };
    let entry = ArchiveEntry {
        name: name.or(earlier.name),
        repo: live.repo.clone().or(earlier.repo),
        branch: live.branch.clone().or(earlier.branch),
        model: live.model.clone().or(earlier.model),
        permission_mode: live.permission_mode.or(earlier.permission_mode),
        opened,
        closed: Some(closed),
        took: opened.map(|opened| (closed - opened).max(0)),
        state: Some(live.state),
        result: result.or(earlier.result),
        checked: checked.or(earlier.checked),
    };
    Some(Record { session_id, entry, messages })
}

/// What came of a turn that ended saying `message`, and how that was checked: its report's, else its first paragraph.
fn outcome(message: &str) -> (Option<String>, Option<String>) {
    let short = |text: &str| Some(shortened(text.trim(), RESULT_LENGTH)).filter(|text| !text.is_empty());
    match report::parse(message) {
        Some(report) => {
            let changed = report.changed.join("; ");
            let result = short(&changed).or_else(|| report.question.as_deref().and_then(short));
            (result, report.verified.as_deref().and_then(short))
        }
        None => {
            let plain = body::plain(message);
            (plain.split("\n\n").find_map(short), None)
        }
    }
}

/// The search result for `record`, when it holds every one of `words`.
fn found(record: &Record, words: &[String]) -> Option<Value> {
    let entry = &record.entry;
    let repo = entry.repo.as_ref().map(|repo| format!("{} {}", repo.hub, repo.name));
    let own = [&entry.name, &repo, &entry.branch, &entry.result, &entry.checked]
        .into_iter()
        .flatten()
        .map(|text| text.to_lowercase())
        .collect::<Vec<_>>()
        .join("\n");
    let elsewhere: Vec<&String> = words.iter().filter(|word| !own.contains(word.as_str())).collect();
    let mut hit = None;
    for word in &elsewhere {
        // Every word the entry's fields lack must be in some message.
        let excerpt = record.messages.iter().find_map(|message| excerpt(&message.text, word))?;
        hit.get_or_insert(excerpt);
    }
    let mut result = serde_json::to_value(entry).ok()?;
    result["sessionId"] = json!(record.session_id);
    if let Some(hit) = hit {
        result["hit"] = json!(hit);
    }
    Some(result)
}

/// The words around `word` (lower case) in `text`, on one line; `None` when it is not there.
fn excerpt(text: &str, word: &str) -> Option<String> {
    let line = text.split_whitespace().collect::<Vec<_>>().join(" ");
    // Lowered a character for a character, so a place found in one is the same place in the other.
    let lower: String = line.chars().map(|c| c.to_lowercase().next().unwrap_or(c)).collect();
    let word: String = word.chars().map(|c| c.to_lowercase().next().unwrap_or(c)).collect();
    let at = lower[..lower.find(&word)?].chars().count();
    let start = at.saturating_sub(BEFORE_HIT);
    let end = at + word.chars().count() + AFTER_HIT;
    let mut excerpt: String = line.chars().skip(start).take(end - start).collect();
    if start > 0 {
        excerpt.insert(0, '…');
    }
    if end < line.chars().count() {
        excerpt.push('…');
    }
    Some(excerpt)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::daemon::ask::Session;
    use crate::firebase::Firebase;
    use crate::tmux::{Pane, Running};

    /// A transcript of a prompt, a tool call and a last message ending with a report.
    fn transcript(name: &str) -> PathBuf {
        let path = std::env::temp_dir().join(format!("otto-closed-{name}-{}.jsonl", std::process::id()));
        let entries = [
            json!({ "type": "user", "uuid": "u1", "timestamp": "2026-01-25T10:00:00Z",
                "message": { "content": "Make the notification taps open the agent." } }),
            json!({ "type": "assistant", "uuid": "a1", "timestamp": "2026-01-25T10:00:05Z", "message": { "id": "m1", "content": [
                { "type": "tool_use", "name": "Bash", "input": { "command": "cargo test" } } ] } }),
            json!({ "type": "assistant", "uuid": "a2", "timestamp": "2026-01-25T10:09:00Z", "message": { "id": "m2",
                "stop_reason": "end_turn", "content": [{ "type": "text",
                "text": "The Kotlin side is untouched.\n\nREPORT\nstate: done\nchanged:\n- every push carries a route\nverified: cargo test, 22 pass" }] } }),
        ];
        std::fs::write(&path, entries.iter().map(|entry| format!("{entry}\n")).collect::<String>()).unwrap();
        path
    }

    fn session(id: &str) -> Session {
        Session { id: id.to_owned(), account_id: "a".into(), alias: "personal".into(), project: "Otto".into(), about: Default::default() }
    }

    async fn hook(daemon: &Daemon, id: &str, event: &str, transcript: &std::path::Path) {
        let input = json!({ "cwd": "/tmp", "transcript_path": transcript, "prompt": "Push routes" });
        daemon.track(event, &session(id), &input, None).await;
    }

    async fn results(daemon: &Daemon, query: &str) -> Vec<Value> {
        let output: Value = serde_json::from_str(&daemon.search_archive(query).await.unwrap()).unwrap();
        output["results"].as_array().unwrap().clone()
    }

    #[tokio::test]
    async fn a_closed_session_has_one_entry_a_search_finds_and_open_pages() {
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        let path = transcript("entry");
        hook(&daemon, "s1", "SessionStart", &path).await;
        hook(&daemon, "s1", "UserPromptSubmit", &path).await;
        daemon.archive_session("s1").await.unwrap();
        let first = daemon.closed.read("s1").await.unwrap().entry;
        assert_eq!(first.name.as_deref(), Some("Push routes"));
        assert_eq!(first.result.as_deref(), Some("every push carries a route"));
        assert_eq!(first.checked.as_deref(), Some("cargo test, 22 pass"));
        assert_eq!(first.opened, Some(chrono::DateTime::parse_from_rfc3339("2026-01-25T10:00:00Z").unwrap().timestamp_millis()));
        assert_eq!(first.took, Some(first.closed.unwrap() - first.opened.unwrap()));
        assert_eq!(daemon.state.get("archive", Some("m1"), "s1").unwrap()["result"], "every push carries a route");

        // A word of the result, then one only a message holds.
        let by_result = results(&daemon, "ROUTE").await;
        assert_eq!((by_result.len(), by_result[0]["sessionId"].as_str()), (1, Some("s1")));
        assert!(by_result[0].get("hit").is_none(), "{}", by_result[0]);
        let by_message = results(&daemon, "kotlin route").await;
        assert_eq!(by_message.len(), 1);
        assert!(by_message[0]["hit"].as_str().unwrap().contains("Kotlin side"), "{}", by_message[0]);
        assert!(results(&daemon, "route gradle").await.is_empty());
        assert!(daemon.search_archive(" ").await.is_err());

        // A page counts the messages read: the tool call goes with the older one.
        let page: Value = serde_json::from_str(&daemon.open_archive("s1", None, Some(1)).await.unwrap()).unwrap();
        assert_eq!((page["messages"][0]["id"].as_str(), page["messages"].as_array().unwrap().len()), (Some("a2"), 1));
        assert_eq!(page["before"], "a2");
        let whole: Value = serde_json::from_str(&daemon.open_archive("s1", None, Some(2)).await.unwrap()).unwrap();
        assert_eq!(whole["messages"].as_array().unwrap().len(), 3);
        assert!(whole.get("before").is_none());
        assert!(daemon.open_archive("s2", None, None).await.is_err());
        assert!(daemon.open_archive("../s1", None, None).await.is_err());
        std::fs::remove_file(path).unwrap();
    }

    #[tokio::test]
    async fn a_pane_that_died_first_loses_nothing_though_the_database_is_away() {
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        let path = transcript("pane");
        hook(&daemon, "s1", "UserPromptSubmit", &path).await;
        let pane = Pane { socket: "/nonexistent/otto".into(), id: "%9".into() };
        let mut known = daemon.sessions.get("s1").await.unwrap();
        known.pane = Some(Running { pane, program: "2.1.0".into() });
        daemon.sessions.put("s1", known).await;
        daemon.check_sessions().await;
        assert!(daemon.sessions.get("s1").await.is_none());
        super::super::live::write(&daemon).await;
        let record = daemon.closed.read("s1").await.expect("archived");
        assert_eq!(record.messages.len(), 3);
        assert_eq!(record.entry.state, Some(LiveState::Working));
        assert!(daemon.state.get("archive", Some("m1"), "s1").is_some());

        // Written again, the transcript gone by now: the chat and the closing time stay.
        std::fs::remove_file(path).unwrap();
        super::super::live::write(&daemon).await;
        let again = daemon.closed.read("s1").await.unwrap();
        assert_eq!((again.messages.len(), again.entry.closed, again.entry.opened), (3, record.entry.closed, record.entry.opened));
    }

    #[tokio::test]
    async fn an_ended_session_is_archived_a_resumed_one_is_not_closed_and_an_empty_one_leaves_nothing() {
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        let path = transcript("ended");
        hook(&daemon, "s1", "UserPromptSubmit", &path).await;
        hook(&daemon, "s1", "SessionEnd", &path).await;
        super::super::live::write(&daemon).await;
        assert!(daemon.closed.read("s1").await.is_some());
        hook(&daemon, "s1", "SessionStart", &path).await;
        assert!(daemon.closed.read("s1").await.is_none());
        assert!(daemon.state.get("archive", Some("m1"), "s1").is_none());

        let none = std::path::Path::new("/nonexistent/otto.jsonl");
        hook(&daemon, "s2", "SessionStart", none).await;
        hook(&daemon, "s2", "SessionEnd", none).await;
        super::super::live::write(&daemon).await;
        assert!(daemon.closed.read("s2").await.is_none());
        std::fs::remove_file(path).unwrap();
    }

    #[tokio::test]
    async fn the_store_holds_the_newest_hundred_and_the_computer_keeps_all() {
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        for n in 0..=KEPT as i64 {
            let entry = ArchiveEntry { name: Some(format!("agent {n}")), closed: Some(n + 1), ..Default::default() };
            let record = Record { session_id: format!("s{n}"), entry, messages: Vec::new() };
            daemon.closed.save(&record).await.unwrap();
            daemon.publish_local("archive", Some("m1"), &record.session_id, Some(json!({})));
        }
        assert!(daemon.sync_archive().await.is_err(), "the database is away");
        assert!(daemon.state.get("archive", Some("m1"), "s0").is_none());
        assert_eq!(daemon.state.get("archive", Some("m1"), "s100").unwrap()["name"], "agent 100");
        assert_eq!(daemon.closed.all().await.unwrap().len(), KEPT + 1);
    }

    #[test]
    fn the_database_is_given_what_differs_and_loses_what_is_not_wanted() {
        let map = |entries: &[(&str, i64)]| entries.iter().map(|(id, at)| ((*id).to_owned(), json!({ "closed": at }))).collect();
        let (put, delete) = changes(&map(&[("a", 1), ("b", 2), ("c", 3)]), &map(&[("a", 1), ("b", 1), ("old", 0)]));
        assert_eq!((put, delete), (vec!["b".to_owned(), "c".to_owned()], vec!["old".to_owned()]));
    }
}
