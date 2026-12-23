//! Sessions that run in Claude Code's background: moved there with `/bg` or `←`, or started with `claude --bg`. No tmux
//! pane holds one — Claude Code's own supervisor does — so the commands that type reach it through a window of Otto's
//! that shows it: `claude attach <job>`, opened the first time one is needed, beside whatever else is attached. Each is
//! a job in `<config dir>/jobs/<id>/state.json`; one whose process was put to rest starts again as it is attached.
//!
//! `←` in such a window leaves it at Claude Code's list of agents, where words typed start a new session, and from there
//! it may show another one: what the window shows is looked at before anything is typed, and a window that shows
//! something else is left alone, a new one opened.

use super::live::Known;
use super::{Daemon, quoted};
use crate::log::log;
use crate::tmux::{self, Pane, Running, Shows};
use anyhow::{Context, Result, bail};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::time::Duration;
use tokio::time::Instant;

/// How long a window is given to show its session: a process put to rest reads its conversation again first.
const ATTACH: Duration = Duration::from_secs(30);
/// How long the window may be at its shell before the attach is taken for ended.
const AT_SHELL: Duration = Duration::from_secs(5);
/// How long a prompt with no name on it is looked at again: the name may be drawn after it.
const NAME_WAIT: Duration = Duration::from_secs(2);
const POLL: Duration = Duration::from_millis(250);
/// How long `claude stop` may take.
const STOP: Duration = Duration::from_secs(30);

/// What a session in the background is known by.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Background {
    /// Its job's id: what `claude attach` and `claude stop` take.
    pub id: String,
    /// The name on its prompt as its window last opened showed it.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub label: Option<String>,
}

/// What a command does with a session's window.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(super) enum Use {
    /// Reads it, or presses keys at what it shows.
    Screen,
    /// Types at whatever is open, a menu too.
    Text,
    /// Types a message at its prompt.
    Prompt,
}

/// A job as Claude Code keeps it.
#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
struct State {
    session_id: String,
    #[serde(default)]
    name: Option<String>,
}

struct Job {
    id: String,
    session_id: String,
    name: Option<String>,
    /// The account's folder it is kept in.
    directory: PathBuf,
}

/// The jobs of the account at `directory`.
fn jobs(directory: &Path) -> Vec<Job> {
    let Ok(entries) = std::fs::read_dir(directory.join("jobs")) else { return Vec::new() };
    entries
        .flatten()
        .filter_map(|entry| {
            let state: State = serde_json::from_slice(&std::fs::read(entry.path().join("state.json")).ok()?).ok()?;
            let id = entry.file_name().into_string().ok()?;
            let name = state.name.filter(|name| !name.trim().is_empty());
            Some(Job { id, session_id: state.session_id, name, directory: directory.to_owned() })
        })
        .collect()
}

/// Whether the name `label` on a prompt is `name`, which a narrow window cuts short.
fn named(label: &str, name: &str) -> bool {
    match label.strip_suffix('…') {
        Some(start) => name.starts_with(start.trim_end()),
        None => label == name.trim(),
    }
}

impl Daemon {
    /// Finds which of the known sessions run in the background, so the phone may type into them. One with no
    /// conversation yet has nothing to attach to.
    pub(super) async fn find_background(&self) {
        let accounts = self.host.accounts().unwrap_or_default();
        let folders: HashMap<String, String> =
            self.sessions.all().await.into_iter().map(|(id, known)| (id, known.cwd)).collect();
        let found = tokio::task::spawn_blocking(move || {
            accounts
                .iter()
                .flat_map(|(_, directory)| jobs(directory))
                .filter(|job| {
                    let cwd = folders.get(&job.session_id);
                    cwd.is_some_and(|cwd| super::discover::transcript_in(&job.directory, cwd, &job.session_id).is_some())
                })
                .map(|job| (job.session_id, job.id))
                .collect::<HashMap<String, String>>()
        });
        if let Ok(found) = found.await {
            self.sessions.in_background(&found).await;
        }
    }

    /// The session's job, as Claude Code keeps it now.
    fn job_of(&self, session_id: &str, known: &Known) -> Option<Job> {
        let (_, directory) = self.host.accounts().ok()?.into_iter().find(|(alias, _)| *alias == known.live.alias)?;
        let job = jobs(&directory).into_iter().find(|job| job.session_id == session_id)?;
        super::discover::transcript_in(&directory, &known.cwd, session_id).map(|_| job)
    }

    /// The pane that shows the session, for `what` a command does there: its own, or for one in the background a
    /// window attached to it, opened when none is.
    /// Otto's own window for its screen only: words to it go through its chat.
    pub(super) async fn pane_for(&self, session_id: &str, what: Use) -> Result<Running> {
        if what == Use::Screen
            && let Some(window) = self.otto_window(session_id).await
        {
            return Ok(window);
        }
        let get = async || self.sessions.get(session_id).await.context("the daemon does not know this session");
        let known = get().await?;
        let Some(job) = self.job_of(session_id, &known) else {
            let pane = known.pane.clone().context("the session is not in tmux")?;
            if what != Use::Screen {
                self.shows_itself(session_id, &known, &pane).await?;
            }
            return Ok(pane);
        };
        // One window at a time: two commands that come together share it.
        let _opening = self.attaching.lock().await;
        let known = get().await?;
        if let Some(pane) = &known.pane
            && pane.is_running().await
        {
            let label = known.job.as_ref().and_then(|job| job.label.as_deref());
            let is_its = |shown: &str| [job.name.as_deref(), label].into_iter().flatten().any(|name| named(shown, name));
            match showing(&pane.pane).await? {
                Shows::Session(None) => return Ok(pane.clone()),
                Shows::Session(Some(shown)) if is_its(&shown) => return Ok(pane.clone()),
                Shows::Unknown if what != Use::Prompt => return Ok(pane.clone()),
                Shows::Unknown => bail!("its window shows no prompt now: a menu or a dialog is open there"),
                shown => log!("background: {session_id}'s window {} shows {shown:?} now; a new one opens", pane.pane.id),
            }
        }
        self.open_window(session_id, &known, &job, what).await
    }

    /// Fails when the pane of a session of its own shows something else: `←` there opens the list of agents, and from
    /// it one in the background. Words typed then would start a new session, or reach that one.
    async fn shows_itself(&self, session_id: &str, known: &Known, pane: &Running) -> Result<()> {
        let Ok(shown) = showing(&pane.pane).await else { return Ok(()) };
        match shown {
            Shows::Agents => bail!("its window shows the list of background agents now, not this session"),
            Shows::Session(Some(shown)) if !known.live.name.as_deref().is_some_and(|name| named(&shown, name)) => {
                let accounts = self.host.accounts().unwrap_or_default();
                let others = accounts.iter().filter(|(alias, _)| *alias == known.live.alias).flat_map(|(_, directory)| jobs(directory));
                let is_anothers = others
                    .filter(|job| job.session_id != session_id)
                    .any(|job| job.name.is_some_and(|name| named(&shown, &name)));
                if is_anothers {
                    bail!("its window shows «{shown}» now, not this session: write to that one");
                }
                Ok(())
            }
            _ => Ok(()),
        }
    }

    /// Opens a window that shows the session, and keeps it as its pane.
    async fn open_window(&self, session_id: &str, known: &Known, job: &Job, what: Use) -> Result<Running> {
        let socket = self.tmux_server().await.context("no tmux server runs, and none would start")?;
        let folder = Some(super::expand(&known.cwd)).filter(|folder| folder.is_dir()).unwrap_or_else(crate::accounts::home);
        let pane = Pane::open_in(&socket, &folder.display().to_string(), Some(super::assistant::start::WORKERS_SESSION)).await?;
        self.sessions.release_pane(&pane).await;
        let (account, claude) = crate::accounts::shell(&job.directory, &self.host.claude());
        let line = format!("{account}{claude} attach {}", quoted(&job.id));
        match attached(&pane, &line, what).await {
            Ok((running, label)) => {
                log!("background: {session_id} shows in {}, attached to job {}", pane.id, job.id);
                let job = Background { id: job.id.clone(), label };
                self.sessions.attached(session_id, running.clone(), job).await;
                Ok(running)
            }
            Err(error) => {
                let _ = pane.kill().await;
                Err(error.context("the session runs in Claude Code's background, and no window would show it"))
            }
        }
    }

    /// Stops the session's process in the background; its conversation is kept. `false` for one that is in none.
    pub(super) async fn stop_background(&self, session_id: &str, known: &Known) -> Result<bool> {
        let Some(job) = self.job_of(session_id, known) else { return Ok(false) };
        let (account, claude) = crate::accounts::shell(&job.directory, &self.host.claude());
        let line = format!("{account}{claude} stop {}", quoted(&job.id));
        let mut command = tokio::process::Command::new("/bin/sh");
        command.args(["-c", &line]).stdin(std::process::Stdio::null()).kill_on_drop(true);
        let output = tokio::time::timeout(STOP, command.output())
            .await
            .map_err(|_| anyhow::anyhow!("`claude stop {}` did not answer in {} s", job.id, STOP.as_secs()))??;
        // One at rest has no process to stop.
        if !output.status.success() && super::discover::runs(&job.directory, session_id) {
            bail!("`claude stop {}`: {}", job.id, String::from_utf8_lossy(&output.stderr).trim());
        }
        Ok(true)
    }
}

/// What the pane shows now: its history would still hold a prompt a menu has since replaced.
async fn showing(pane: &Pane) -> Result<Shows> {
    Ok(tmux::shows(&pane.visible().await?.0))
}

/// Runs `line` in the new window `pane` until it shows a session; the name on its prompt, when it has one. A menu or a
/// dialog of the session's is as good where `what` needs no prompt.
async fn attached(pane: &Pane, line: &str, what: Use) -> Result<(Running, Option<String>)> {
    if !pane.run_at_shell(line).await? {
        bail!("the new window is not at its shell");
    }
    let deadline = Instant::now() + ATTACH;
    let mut ran = Instant::now();
    let mut prompted: Option<Instant> = None;
    loop {
        tokio::time::sleep(POLL).await;
        let late = Instant::now() >= deadline;
        let Some(running) = pane.clone().running().await else {
            if late || ran.elapsed() >= AT_SHELL {
                let screen = pane.peek().await.unwrap_or_default();
                let said = screen.lines().map(str::trim).rev().find(|line| !line.is_empty() && !line.contains(" attach ")).unwrap_or_default();
                bail!("`claude attach` ended: {said}");
            }
            continue;
        };
        ran = Instant::now();
        match showing(pane).await? {
            Shows::Session(Some(label)) => return Ok((running, Some(label))),
            Shows::Session(None) if prompted.get_or_insert_with(Instant::now).elapsed() >= NAME_WAIT => return Ok((running, None)),
            Shows::Unknown if late && what != Use::Prompt => return Ok((running, None)),
            Shows::Unknown if late => bail!("it shows no prompt: a menu or a dialog is open there"),
            _ if late => bail!("it did not show the session in {} s", ATTACH.as_secs()),
            _ => {}
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use super::super::agent::tests::{Rig, rig};
    use serde_json::json;

    const NAME: &str = "Linear checklist";

    /// A `claude` whose `attach <job>` draws a prompt with the session's name on its rule and keeps what is typed, and
    /// whose `stop <job>` leaves a file; with the session `s-bg`, a job of the account's with a conversation.
    async fn background(name: &str) -> Option<Rig> {
        let rig = rig(name)?;
        let directory = rig.directory.display().to_string();
        let rule = "─".repeat(40);
        let script = format!(
            "pane=${{TMUX_PANE#%}}\nif [ \"$1\" = stop ]; then echo \"$2 $CLAUDE_CONFIG_DIR\" > '{directory}/stopped'; exit 0; fi\n\
             echo \"$* $CLAUDE_CONFIG_DIR\" >> '{directory}/attached'\n\
             printf '{rule} {NAME} ─\\n❯ \\n{rule}\\n  ready\\n'\nstty raw -echo\nexec cat >> '{directory}/keys-'$pane\n"
        );
        std::fs::write(rig.directory.join("claude.sh"), script).unwrap();
        let alias = rig.directory.join("alias");
        for (id, session, name) in [("1a2b", "s-bg", NAME), ("3c4d", "s-blank", "Blank")] {
            std::fs::create_dir_all(alias.join("jobs").join(id)).unwrap();
            let state = json!({ "sessionId": session, "name": name, "state": "done", "backend": "daemon" });
            std::fs::write(alias.join("jobs").join(id).join("state.json"), state.to_string()).unwrap();
        }
        std::fs::create_dir_all(alias.join("projects/-work")).unwrap();
        std::fs::write(alias.join("projects/-work/s-bg.jsonl"), "{}\n").unwrap();
        for session in ["s-bg", "s-blank"] {
            rig.daemon.sessions.put(session, known(None, None)).await;
        }
        Some(rig)
    }

    fn known(pane: Option<&Running>, name: Option<&str>) -> Known {
        serde_json::from_value(json!({
            "cwd": "/work", "transcript": null, "pane": pane,
            "live": { "accountId": "a", "alias": "personal", "project": "P", "cwd": "/work", "state": "idle", "name": name, "updatedAt": 1 },
        }))
        .expect("a known session")
    }

    async fn pane(rig: &Rig, session_id: &str) -> Option<Running> {
        rig.daemon.sessions.get(session_id).await.and_then(|known| known.pane)
    }

    async fn send(rig: &Rig, session_id: &str, text: &str) -> Result<Option<String>> {
        let args = json!({ "sessionId": session_id, "text": text });
        rig.daemon.run_command("send", args.as_object().unwrap(), None).await
    }

    fn typed(rig: &Rig, pane: &Running) -> String {
        let keys = rig.directory.join(format!("keys-{}", pane.pane.id.trim_start_matches('%')));
        std::fs::read_to_string(keys).unwrap_or_default()
    }

    async fn types(rig: &Rig, pane: &Running, text: &str) -> bool {
        for _ in 0..50 {
            if typed(rig, pane).contains(text) {
                return true;
            }
            tokio::time::sleep(Duration::from_millis(100)).await;
        }
        false
    }

    /// Draws `screen` in the pane, as Claude Code would.
    async fn draw(pane: &Running, screen: &str) {
        let tmux = std::process::Command::new("tmux")
            .args(["-S", &pane.pane.socket, "display-message", "-p", "-t", &pane.pane.id, "#{pane_tty}"])
            .output()
            .unwrap();
        let tty = String::from_utf8_lossy(&tmux.stdout).trim().to_owned();
        std::fs::write(tty, format!("\u{1b}[2J\u{1b}[H{}", screen.replace('\n', "\r\n"))).unwrap();
        tokio::time::sleep(Duration::from_millis(300)).await;
    }

    fn agents() -> String {
        let rule = "─".repeat(60);
        format!("  Completed\n❯ ✻ One\n{rule}\n❯ describe a task for a new session\n{rule}\n  enter to return · space to reply\n")
    }

    #[tokio::test]
    async fn a_message_reaches_a_session_in_the_background_through_a_window_of_its_own() {
        let Some(rig) = background("background").await else { return };
        rig.daemon.find_background().await;
        let live = async |id: &str| rig.daemon.sessions.get(id).await.unwrap().live.tmux;
        assert_eq!(live("s-bg").await, Some(true), "the phone may type into it before any window is open");
        assert_eq!(live("s-blank").await, None, "with no conversation there is nothing to attach to");
        assert!(send(&rig, "s-blank", "hello").await.unwrap_err().to_string().contains("not in tmux"));
        assert!(pane(&rig, "s-bg").await.is_none());

        // Two commands that come together share one window.
        let (sent, peeked) = tokio::join!(send(&rig, "s-bg", "first words"), rig.daemon.pane_for("s-bg", Use::Screen));
        sent.unwrap();
        let first = pane(&rig, "s-bg").await.expect("a window");
        assert_eq!(peeked.unwrap(), first);
        assert!(types(&rig, &first, "first words").await, "{:?}", typed(&rig, &first));
        let attached = std::fs::read_to_string(rig.directory.join("attached")).unwrap();
        assert_eq!(attached, format!("attach 1a2b {}\n", rig.directory.join("alias").display()));

        // `←` there: the next words go to a new window, never to the list, where they would start a session.
        draw(&first, &agents()).await;
        send(&rig, "s-bg", "second words").await.unwrap();
        let second = pane(&rig, "s-bg").await.expect("a window");
        assert_ne!(second.pane, first.pane);
        assert!(types(&rig, &second, "second words").await);
        assert!(!typed(&rig, &first).contains("second words"));

        // A menu open there takes keys, and no message.
        draw(&second, "Do you want to proceed?\n❯ 1. Yes\n  2. No\n").await;
        assert_eq!(rig.daemon.pane_for("s-bg", Use::Screen).await.unwrap(), second);
        assert!(send(&rig, "s-bg", "third words").await.unwrap_err().to_string().contains("no prompt"));

        // The window closed: the session goes on, and is reached again.
        second.pane.kill().await.unwrap();
        rig.daemon.check_sessions().await;
        assert!(pane(&rig, "s-bg").await.is_none());
        assert_eq!(live("s-bg").await, Some(true));
        send(&rig, "s-bg", "fourth words").await.unwrap();
        let third = pane(&rig, "s-bg").await.expect("a window");
        assert!(types(&rig, &third, "fourth words").await);
    }

    #[tokio::test]
    async fn words_for_a_session_do_not_reach_the_one_its_window_shows() {
        let Some(rig) = background("elsewhere").await else { return };
        // A session of its own in a pane, which went to the one in the background from the list of agents.
        let shown = rig.daemon.pane_for("s-bg", Use::Prompt).await.unwrap();
        rig.daemon.sessions.put("s-own", known(Some(&shown), Some("Its own"))).await;
        let refused = send(&rig, "s-own", "lost words").await.unwrap_err().to_string();
        assert!(refused.contains(NAME), "{refused}");
        draw(&shown, &agents()).await;
        let refused = send(&rig, "s-own", "lost words").await.unwrap_err().to_string();
        assert!(refused.contains("list of background agents"), "{refused}");
        assert!(!typed(&rig, &shown).contains("lost words"));
        // Named the same, it is its own.
        rig.daemon.sessions.put("s-own", known(Some(&shown), Some(NAME))).await;
        draw(&shown, &format!("{r} {NAME} ─\n❯ \n{r}\n  ready\n", r = "─".repeat(40))).await;
        send(&rig, "s-own", "its words").await.unwrap();
        assert!(types(&rig, &shown, "its words").await);
    }

    #[tokio::test]
    async fn closing_a_session_in_the_background_stops_its_process() {
        let Some(rig) = background("stopped").await else { return };
        rig.daemon.find_background().await;
        rig.daemon.close_agent("s-bg", false).await.unwrap();
        let stopped = std::fs::read_to_string(rig.directory.join("stopped")).unwrap();
        assert_eq!(stopped, format!("1a2b {}\n", rig.directory.join("alias").display()));
        assert!(rig.daemon.sessions.get("s-bg").await.is_none());
    }

    #[test]
    fn a_name_cut_short_on_the_prompt_is_still_the_sessions() {
        assert!(named("Linear checklist", "Linear checklist"));
        assert!(named("Linear ch…", "Linear checklist"));
        assert!(!named("Linear", "Linear checklist"));
        assert!(!named("Other", "Linear checklist"));
    }
}
