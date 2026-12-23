//! The sessions no hook announced: Claude Code running in a tmux pane that Otto did not open, started before the
//! daemon, or without its hooks. Claude Code keeps a record of each running session in
//! `<config dir>/sessions/<pid>.json` — its id, folder and state; a record whose process runs under a pane's is that
//! pane's session. Looked for at the daemon's start and with the minute check (`live`).
//!
//! No hook named such a session's transcript, so it is found by the session's id in its account's `projects`; a
//! session known with none (found by an older daemon) has it filled in the same way.

use super::Daemon;
use super::live::{Known, home_relative};
use crate::log::{log, now_ms};
use crate::protocol::{LiveSession, LiveState, Origin};
use crate::tmux::{self, Listed};
use serde::Deserialize;
use std::collections::HashMap;
use std::path::{Path, PathBuf};

/// A session as Claude Code records it.
#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
struct Record {
    pid: u32,
    session_id: String,
    cwd: String,
    #[serde(default)]
    kind: String,
    /// `cli` at a terminal; `sdk-cli` for a program's session (Otto's own, a `claude -p`).
    #[serde(default)]
    entrypoint: String,
    #[serde(default)]
    status: Option<String>,
    #[serde(default)]
    status_updated_at: Option<i64>,
    #[serde(default)]
    name: Option<String>,
    /// `derived` for a name Claude Code made from the folder, which names nothing.
    #[serde(default)]
    name_source: Option<String>,
}

/// How many entries of a transcript are read for the first `cwd`: its first message's; the entries before it (the
/// mode, the snapshots) have none.
const FIRST_ENTRIES: usize = 50;

/// An alias to look for sessions of.
struct Account {
    alias: String,
    id: String,
    directory: PathBuf,
}

/// Where to look: the tmux program and its servers, the aliases, and each process's parent.
struct Look {
    tmux: PathBuf,
    sockets: Vec<String>,
    accounts: Vec<Account>,
    parents: HashMap<u32, u32>,
}

impl Daemon {
    /// Adds the tmux sessions running Claude Code that the daemon does not know; how many.
    pub(super) async fn discover_sessions(&self) -> usize {
        let Some(tmux) = crate::paths::program("tmux") else { return 0 };
        let mut sockets: Vec<String> = Vec::new();
        for socket in std::iter::once(tmux::default_socket()).chain(self.sessions.sockets().await) {
            let real = std::fs::canonicalize(&socket).map(|path| path.display().to_string());
            // A socket that is gone has no server.
            if let Ok(real) = real
                && !sockets.contains(&real)
            {
                sockets.push(real);
            }
        }
        if sockets.is_empty() {
            return 0;
        }
        self.discover(Look { tmux, sockets, accounts: accounts(), parents: parents().await }).await
    }

    async fn discover(&self, look: Look) -> usize {
        let mut panes = Vec::new();
        for socket in &look.sockets {
            match tmux::programs(&look.tmux, socket).await {
                Ok(listed) => panes.extend(listed),
                // A socket left by a server that ended.
                Err(error) => log!("discover: {socket}: {error:#}"),
            }
        }
        if panes.is_empty() {
            return 0;
        }
        let mut added = 0;
        for account in &look.accounts {
            for record in records(&account.directory) {
                let Some(pane) = pane_of(record.pid, &panes, &look.parents) else { continue };
                // A launch not reported yet is the daemon's own: its first hook names it.
                if self.launches.get(&pane.running.pane.id).await.is_some() {
                    continue;
                }
                // Otto's own session, in its window: no agent of the owner's.
                if self.is_otto(&record.session_id, &pane.running.pane).await {
                    continue;
                }
                if let Some(known) = self.sessions.get(&record.session_id).await {
                    if known.transcript.is_none() {
                        self.find_transcript(&record.session_id, &known, account.directory.clone()).await;
                    }
                    continue;
                }
                let (cwd, directory, id) = (record.cwd.clone(), account.directory.clone(), record.session_id.clone());
                let Ok((project, place, transcript)) = tokio::task::spawn_blocking(move || {
                    (crate::project::name(&cwd), crate::project::place(&cwd), transcript_in(&directory, &cwd, &id))
                })
                .await
                else {
                    continue;
                };
                let live = LiveSession {
                    account_id: account.id.clone(),
                    alias: account.alias.clone(),
                    project,
                    cwd: home_relative(&record.cwd),
                    state: match record.status.as_deref() {
                        Some("busy") => LiveState::Working,
                        Some("waiting") => LiveState::Asks,
                        _ => LiveState::Idle,
                    },
                    status: None,
                    about: None,
                    tab: None,
                    title: None,
                    last_line: None,
                    model: None,
                    context: None,
                    effort: None,
                    permission_mode: None,
                    tokens: None,
                    cost_usd: None,
                    tmux: Some(true),
                    name: record.name.filter(|_| record.name_source.as_deref() != Some("derived")),
                    repo: place.repo,
                    branch: place.branch,
                    worktree: place.worktree,
                    parent: None,
                    origin: Some(Origin::Terminal),
                    since: Some(record.status_updated_at.unwrap_or_else(now_ms)),
                    point: None,
                    load: None,
                    background: None,
                    finished_at: None,
                    build: None,
                    updated_at: now_ms(),
                };
                let found = Known::found(record.cwd, transcript, pane.running.clone(), live);
                if self.sessions.add_found(&record.session_id, found).await {
                    log!("discover: {} runs in {}", record.session_id, pane.running.pane.id);
                    // One ended by mistake (its pane looked gone) and archived runs: it is no closed agent.
                    self.unarchive(&record.session_id).await;
                    added += 1;
                }
            }
        }
        added
    }
}

impl Daemon {
    /// The sessions an older daemon moved to wherever a `cd` in them went — it followed each hook's `cwd`: each is
    /// put back in the folder it was started in, which its transcript names. How many.
    pub(super) async fn return_moved(&self) -> usize {
        let mut returned = 0;
        for (session_id, known) in self.sessions.all().await {
            let Some(transcript) = known.transcript.clone() else { continue };
            let held = known.cwd.clone();
            let found = tokio::task::spawn_blocking(move || {
                let folder = started_in(&transcript).filter(|folder| *folder != held)?;
                Some((crate::project::name(&folder), crate::project::place(&folder), folder))
            });
            let Ok(Some((project, place, folder))) = found.await else { continue };
            log!("live: {session_id} was listed in {}; back in {folder}, where it started", known.cwd);
            self.sessions
                .update(&session_id, |known| {
                    known.live.cwd = home_relative(&folder);
                    known.cwd = folder;
                    known.live.project = project;
                    known.live.repo = place.repo;
                    known.live.branch = place.branch;
                    known.live.worktree = place.worktree;
                })
                .await;
            returned += 1;
        }
        returned
    }

    /// The session's transcript: the one its hooks named, else the one found by its id in its account's folder,
    /// which is kept; `None` when there is none (yet: Claude Code writes it with the first message).
    pub(super) async fn transcript_of(&self, session_id: &str, known: &Known) -> Option<PathBuf> {
        if let Some(transcript) = &known.transcript {
            return Some(transcript.clone());
        }
        let account = accounts().into_iter().find(|account| account.id == known.live.account_id)?;
        self.find_transcript(session_id, known, account.directory).await
    }

    /// Finds the transcript of a session known with none in its account's folder `directory`, and keeps it.
    async fn find_transcript(&self, session_id: &str, known: &Known, directory: PathBuf) -> Option<PathBuf> {
        let (cwd, id) = (known.cwd.clone(), session_id.to_owned());
        let found = tokio::task::spawn_blocking(move || transcript_in(&directory, &cwd, &id)).await.ok()??;
        log!("discover: {session_id}'s transcript is {}", found.display());
        self.sessions.set_transcript(session_id, &found).await;
        Some(found)
    }
}

/// The transcript Claude Code keeps of `session_id` under the config folder `directory`: in the project named after
/// `cwd` (each character but a letter or digit a dash), else in any project (one started elsewhere, a long path
/// shortened).
pub(super) fn transcript_in(directory: &Path, cwd: &str, session_id: &str) -> Option<PathBuf> {
    let file = format!("{session_id}.jsonl");
    let projects = directory.join("projects");
    let named = projects.join(project_folder(cwd)).join(&file);
    if named.is_file() {
        return Some(named);
    }
    std::fs::read_dir(&projects)
        .ok()?
        .flatten()
        .map(|project| project.path().join(&file))
        .find(|path| path.is_file())
}

/// The folder of `projects` Claude Code keeps the transcripts of sessions started in `cwd` in: each character but a
/// letter or digit a dash.
fn project_folder(cwd: &str) -> String {
    cwd.chars().map(|char| if char.is_ascii_alphanumeric() { char } else { '-' }).collect()
}

/// The folder a session was started in: the `cwd` of the first entry of its `transcript` that has one — Claude Code
/// writes each entry's — when the transcript is kept under that folder's project, so it is no folder a `cd` or a
/// resume elsewhere gave.
fn started_in(transcript: &Path) -> Option<String> {
    use std::io::BufRead;
    let file = std::fs::File::open(transcript).ok()?;
    let cwd = std::io::BufReader::new(file).lines().take(FIRST_ENTRIES).map_while(Result::ok).find_map(|line| {
        let entry: serde_json::Value = serde_json::from_str(&line).ok()?;
        entry.get("cwd")?.as_str().filter(|cwd| !cwd.is_empty()).map(str::to_owned)
    })?;
    let kept_under = transcript.parent()?.file_name()?.to_str()?;
    (project_folder(&cwd) == kept_under).then_some(cwd)
}

/// Every alias, and the default `~/.claude`, whose sessions are shown with no account — unless the owner listed theirs.
fn accounts() -> Vec<Account> {
    let is_listed = !super::settings().accounts.is_empty();
    crate::accounts::config_dirs()
        .unwrap_or_default()
        .into_iter()
        .chain((!is_listed).then(|| (String::new(), crate::accounts::default_dir())))
        .map(|(alias, directory)| Account { id: crate::accounts::account_id(&alias, &directory), alias, directory })
        .collect()
}

/// The interactive sessions recorded in `directory`.
fn records(directory: &Path) -> Vec<Record> {
    let Ok(files) = std::fs::read_dir(directory.join("sessions")) else { return Vec::new() };
    files
        .flatten()
        .map(|file| file.path())
        .filter(|path| path.extension().is_some_and(|extension| extension == "json"))
        .filter_map(|path| serde_json::from_slice::<Record>(&std::fs::read(path).ok()?).ok())
        .filter(|record| record.kind == "interactive" && record.entrypoint == "cli")
        .collect()
}

/// Whether a process of the session is recorded in `directory`, in the background or not.
pub(super) fn runs(directory: &Path, session_id: &str) -> bool {
    let Ok(files) = std::fs::read_dir(directory.join("sessions")) else { return false };
    files.flatten().filter_map(|file| serde_json::from_slice::<Record>(&std::fs::read(file.path()).ok()?).ok()).any(|record| record.session_id == session_id)
}

/// Of `sessions`, each with its account's id, those no process runs any more: Claude Code records each running one, at a
/// terminal of its own or in the background. One whose account's records are not to be read is not among them.
pub(super) async fn without_process(sessions: Vec<(String, String)>) -> Vec<String> {
    if sessions.is_empty() {
        return Vec::new();
    }
    let running = parents().await;
    let accounts = accounts();
    let is_gone = |(session_id, account_id): &(String, String)| {
        let account = accounts.iter().find(|account| account.id == *account_id);
        account.is_some_and(|account| is_over(&account.directory, session_id, &running))
    };
    if running.is_empty() {
        return Vec::new();
    }
    sessions.into_iter().filter(is_gone).map(|(session_id, _)| session_id).collect()
}

/// Whether the records in `directory` are there and none is of a process of `session_id` that is `running`.
fn is_over(directory: &Path, session_id: &str, running: &HashMap<u32, u32>) -> bool {
    let Ok(files) = std::fs::read_dir(directory.join("sessions")) else { return false };
    !files
        .flatten()
        .filter_map(|file| serde_json::from_slice::<Record>(&std::fs::read(file.path()).ok()?).ok())
        .any(|record| record.session_id == session_id && running.contains_key(&record.pid))
}

/// Each running session's Claude Code process by its pid, as the accounts' records name them: what a build runs under.
pub(super) fn session_pids() -> HashMap<u32, String> {
    accounts().iter().flat_map(|account| records(&account.directory)).map(|record| (record.pid, record.session_id)).collect()
}

/// The pane whose process is `pid` or one of its parents.
fn pane_of<'a>(pid: u32, panes: &'a [Listed], parents: &HashMap<u32, u32>) -> Option<&'a Listed> {
    // Only a process that runs: a record outlives a session that was killed.
    parents.get(&pid)?;
    std::iter::successors(Some(pid), |pid| parents.get(pid).copied().filter(|parent| *parent > 1))
        .take(32)
        .find_map(|pid| panes.iter().find(|pane| pane.pid == pid))
}

/// Every process with its parent.
async fn parents() -> HashMap<u32, u32> {
    let listed = tokio::process::Command::new("ps").args(["-A", "-o", "pid=", "-o", "ppid="]).kill_on_drop(true).output();
    let Ok(Ok(output)) = tokio::time::timeout(std::time::Duration::from_secs(5), listed).await else { return HashMap::new() };
    String::from_utf8_lossy(&output.stdout)
        .lines()
        .filter_map(|line| {
            let mut fields = line.split_whitespace();
            Some((fields.next()?.parse().ok()?, fields.next()?.parse().ok()?))
        })
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::firebase::Firebase;
    use std::os::unix::fs::PermissionsExt;

    fn record(directory: &Path, pid: u32, session: &str, entrypoint: &str) {
        let json = serde_json::json!({
            "pid": pid, "sessionId": session, "cwd": "/nowhere/tool", "kind": "interactive", "entrypoint": entrypoint,
            "status": "busy", "statusUpdatedAt": 5, "name": "tool-0d", "nameSource": "derived",
        });
        std::fs::write(directory.join("sessions").join(format!("{pid}.json")), json.to_string()).unwrap();
    }

    #[tokio::test]
    async fn a_session_an_older_daemon_moved_with_its_cwd_goes_back_where_it_started() {
        let work = std::env::temp_dir().join(format!("otto-moved-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&work);
        let started = work.join("Dinner.worktrees/agent-1");
        let kept = work.join("projects").join(project_folder(&started.to_string_lossy()));
        std::fs::create_dir_all(&kept).unwrap();
        let entries = [
            serde_json::json!({ "type": "permission-mode" }),
            serde_json::json!({ "type": "user", "cwd": started.to_string_lossy() }),
            serde_json::json!({ "type": "user", "cwd": "/vault" }),
        ];
        let lines: Vec<String> = entries.iter().map(serde_json::Value::to_string).collect();
        std::fs::write(kept.join("moved.jsonl"), lines.join("\n")).unwrap();
        // Resumed from another project's folder: its first `cwd` is no folder its transcript is kept under.
        let elsewhere = work.join("projects/-elsewhere");
        std::fs::create_dir_all(&elsewhere).unwrap();
        std::fs::write(elsewhere.join("resumed.jsonl"), lines.join("\n")).unwrap();
        let moved = |id: &str, transcript: PathBuf| -> (String, Known) {
            let known = serde_json::json!({
                "cwd": "/vault", "transcript": transcript, "pane": null,
                "live": { "accountId": "a1", "alias": "personal", "project": "Obsidian Vault", "cwd": "/vault", "state": "idle", "updatedAt": 1 },
            });
            (id.to_owned(), serde_json::from_value(known).expect("a known session"))
        };
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        for (id, known) in [moved("moved", kept.join("moved.jsonl")), moved("resumed", elsewhere.join("resumed.jsonl"))] {
            daemon.sessions.put(&id, known).await;
        }
        assert_eq!(daemon.return_moved().await, 1);
        let back = daemon.sessions.get("moved").await.unwrap();
        assert_eq!((Path::new(&back.cwd), back.live.project.as_str()), (started.as_path(), "agent-1"));
        assert_eq!(daemon.sessions.get("resumed").await.unwrap().cwd, "/vault");
        assert_eq!(daemon.return_moved().await, 0, "once back, it stays");
        let _ = std::fs::remove_dir_all(&work);
    }

    #[tokio::test]
    async fn claude_code_in_a_pane_no_hook_announced_is_added_once() {
        let work = std::env::temp_dir().join(format!("otto-discover-{}", std::process::id()));
        std::fs::create_dir_all(work.join("alias/sessions")).unwrap();
        // A tmux that lists a shell, a dead pane and two programs.
        let fake = work.join("tmux");
        let panes = "%0 100 0 zsh\\n%1 200 0 2.1.331\\n%2 300 1 2.1.331\\n%3 400 0 vim\\n";
        std::fs::write(&fake, format!("#!/bin/sh\n[ \"$4\" = list-panes ] || exit 1\nprintf '%b' '{panes}'\n")).unwrap();
        std::fs::set_permissions(&fake, std::fs::Permissions::from_mode(0o755)).unwrap();
        let alias = work.join("alias");
        // Its transcript, in the project named after its folder (`/nowhere/tool`).
        std::fs::create_dir_all(alias.join("projects/-nowhere-tool")).unwrap();
        std::fs::write(alias.join("projects/-nowhere-tool/under-a-shell.jsonl"), "{}\n").unwrap();
        record(&alias, 201, "under-a-shell", "cli");
        record(&alias, 301, "in-a-dead-pane", "cli");
        record(&alias, 401, "a-programs", "sdk-cli");
        record(&alias, 500, "outside-tmux", "cli");
        record(&alias, 999, "not-running", "cli");
        let look = || Look {
            tmux: fake.clone(),
            sockets: vec!["/nowhere/socket".to_owned()],
            accounts: vec![Account { alias: "personal".into(), id: "a1".into(), directory: alias.clone() }],
            parents: HashMap::from([(200, 1), (201, 200), (300, 1), (301, 300), (400, 1), (401, 400), (500, 1)]),
        };
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        assert_eq!(daemon.discover(look()).await, 1);
        let found = daemon.sessions.get("under-a-shell").await.expect("found");
        assert_eq!(found.pane.as_ref().map(|running| running.pane.id.as_str()), Some("%1"));
        assert_eq!((found.live.origin, found.live.state, found.live.since), (Some(Origin::Terminal), LiveState::Working, Some(5)));
        assert_eq!((found.live.project.as_str(), found.live.alias.as_str(), found.live.name), ("tool", "personal", None));
        let transcript = alias.join("projects/-nowhere-tool/under-a-shell.jsonl");
        assert_eq!(found.transcript.as_ref(), Some(&transcript), "found by its id");
        assert_eq!(daemon.discover(look()).await, 0, "known already");
        // Known with none — found so by an older daemon: it is filled in.
        let mut known = daemon.sessions.get("under-a-shell").await.unwrap();
        known.transcript = None;
        daemon.sessions.put("under-a-shell", known).await;
        assert_eq!(daemon.discover(look()).await, 0);
        assert_eq!(daemon.sessions.get("under-a-shell").await.unwrap().transcript, Some(transcript));
        // Another record for the same pane: the pane is taken.
        record(&alias, 200, "the-panes-own", "cli");
        assert_eq!(daemon.discover(look()).await, 0);
        std::fs::remove_dir_all(&work).unwrap();
    }

    #[test]
    fn a_session_is_over_once_no_process_of_it_runs() {
        let directory = std::env::temp_dir().join(format!("otto-over-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&directory);
        assert!(!is_over(&directory, "one", &HashMap::new()), "no records to tell it by");
        std::fs::create_dir_all(directory.join("sessions")).unwrap();
        record(&directory, 41, "one", "cli");
        record(&directory, 42, "two", "cli");
        let running = HashMap::from([(41, 1)]);
        assert!(!is_over(&directory, "one", &running));
        assert!(is_over(&directory, "two", &running), "its process was killed");
        assert!(is_over(&directory, "three", &running), "it left no record");
        std::fs::remove_dir_all(&directory).unwrap();
    }

    #[tokio::test]
    async fn a_session_known_with_no_transcript_has_it_found_by_its_id() {
        let work = std::env::temp_dir().join(format!("otto-transcript-{}", std::process::id()));
        let alias = work.join("alias");
        // Started in another folder than the one it is in now.
        std::fs::create_dir_all(alias.join("projects/-work-elsewhere")).unwrap();
        let file = alias.join("projects/-work-elsewhere/s1.jsonl");
        std::fs::write(&file, "{}\n").unwrap();
        assert_eq!(transcript_in(&alias, "/work/here", "s1"), Some(file.clone()), "in any project");
        assert_eq!(transcript_in(&alias, "/work/here", "s2"), None);
        assert_eq!(transcript_in(&work.join("no-alias"), "/work/here", "s1"), None);
        std::fs::remove_dir_all(&work).unwrap();
    }
}
