//! The `Stop` hook (`docs/protocol` → `/asks`): a session that stops while nobody is at the Mac sends its last
//! message to the phone and waits for a reply, which continues it — typed at its prompt, so it is the owner's own
//! message there.

use super::glance::{self, Glance};
use super::route::Landing;
use super::ask::{Notify, Outcome, Session, TEXT_LENGTH, shortened};
use super::background::Use;
use super::{Daemon, mac, transcript};
use crate::log::{log, now_ms};
use crate::protocol::{AgentStatus, AskKind, InboxKind, InboxMessage, LiveState};
use crate::tmux::{Running, Turn};
use anyhow::{Result, bail};
use serde_json::{Value, json};
use std::collections::HashSet;
use std::path::PathBuf;
use std::time::Duration;
use tokio::sync::Mutex;

/// How long a stopped session waits for the phone's reply; `otto hook` and the hook's own timeout wait longer.
pub const LIFETIME: Duration = Duration::from_secs(30 * 60);
/// How long Claude Code may take to queue a message typed while its `Stop` hook runs.
const QUEUED: Duration = Duration::from_secs(6);
/// What goes before the phone's reply in the hook's `reason`, for a session with no window to type it into.
pub(super) const REPLY: &str = "The user replied from the phone:\n\n";

/// The sessions whose last stop went to the phone, so their `idle_prompt` notification sends nothing.
#[derive(Default)]
pub struct Stopped {
    sessions: Mutex<HashSet<String>>,
}

impl Stopped {
    pub async fn has(&self, session_id: &str) -> bool {
        self.sessions.lock().await.contains(session_id)
    }

    async fn set(&self, session_id: &str, is_stopped: bool) {
        let mut sessions = self.sessions.lock().await;
        if is_stopped {
            sessions.insert(session_id.to_owned());
        } else {
            sessions.remove(session_id);
        }
    }
}

impl Daemon {
    /// The hook's output: none — the session stops, and goes on with the phone's reply typed at its prompt meanwhile —
    /// or `block` with that reply, for a session that cannot be typed into.
    pub(super) async fn reply_on_stop(
        &self,
        session: &Session,
        input: &Value,
        attended: bool,
        closed: impl Future<Output = ()>,
    ) -> Result<Option<Value>> {
        // `claude -p` never waits: nobody would come back to it.
        let is_away = attended && mac::idle().await >= mac::AWAY;
        self.stopped.set(&session.id, false).await;
        // One being moved answers with its handover, which is for the agent that takes over.
        if !is_away || self.moving.has(&session.id) {
            return Ok(None);
        }
        let said = self.sessions.get(&session.id).await.and_then(|known| known.live.status);
        // It waits on something of its own, which wakes it: there is nothing to answer, and a hook that waited here for
        // a reply would hold that back.
        if said == Some(AgentStatus::Pending) {
            return Ok(None);
        }
        let text = input["last_assistant_message"].as_str().unwrap_or_default().to_owned();
        let title = format!("{}: done", session.project);
        let ended = super::live::turn_ended(&text).0;
        let is_done = said.map_or(ended == LiveState::Done, |said| said == AgentStatus::Done);
        let status = if is_done { glance::FINISHED } else { glance::NEEDS_YOU };
        let place = self.place_of(&session.id, &session.project).await;
        let message = InboxMessage {
            kind: InboxKind::Stop,
            mac_id: self.mac.id.clone(),
            mac: self.mac.name(),
            session_id: session.id.clone(),
            account_id: session.account_id.clone(),
            alias: session.alias.clone(),
            project: session.project.clone(),
            title: place.clone(),
            text: text.clone(),
            status: Some(status.to_owned()),
            voice_text: None,
            failure: None,
            message_id: None,
            role: None,
            task_id: None,
            about_task_id: None,
            action_id: None,
            file: None,
            reply_to: None,
            profile: None,
            say: None,
            quiet: false,
            created_at: now_ms(),
        };
        // Without a push: the ask is its notification.
        if self.deliver(&message, false).await?.sent == 0 {
            return Ok(None);
        }
        self.stopped.set(&session.id, true).await;
        let ask = self.new_ask(session, AskKind::Text, title.clone(), shortened(&text, TEXT_LENGTH), LIFETIME);
        let landing = match ended {
            LiveState::Done => Landing::Done,
            _ => Landing::Ask,
        };
        let Some(opened) = self.open_ask(ask, Glance::new(place, status), Notify::Now, landing).await? else { return Ok(None) };
        let transcript = input["transcript_path"].as_str().map(PathBuf::from);
        let terminal = async {
            tokio::select! {
                () = transcript::message_queued(transcript.clone()) => Outcome::Terminal,
                () = mac::used_again() => Outcome::Back,
            }
        };
        let outcome = self.wait(&opened, terminal, closed).await;
        let reply = match &outcome {
            Outcome::Phone(answer) => answer.text.clone().filter(|reply| !reply.trim().is_empty()),
            _ => None,
        };
        let Some(reply) = reply else {
            self.close_ask(opened, &outcome).await;
            return Ok(None);
        };
        // Together: the phones and the desktop hear that the ask is over without waiting for the typing.
        let ((), is_typed) = tokio::join!(self.close_ask(opened, &outcome), self.type_reply(&session.id, transcript.clone(), &reply));
        if is_typed {
            return Ok(None);
        }
        Ok(Some(json!({ "decision": "block", "reason": format!("{REPLY}{reply}") })))
    }

    /// Types the phone's `reply` at the session's prompt while its `Stop` hook still waits: Claude Code queues it, and
    /// takes it up as the owner's own message once the hook is over. What a hook hands back it marks as not from the
    /// user, so a session would not take that for an approval. `false` when no window of the session's took it.
    async fn type_reply(&self, session_id: &str, transcript: Option<PathBuf>, reply: &str) -> bool {
        let typed = async {
            let pane = self.pane_for(session_id, Use::Prompt).await?;
            if pane.turn().await == Turn::Unknown {
                bail!("its window shows no prompt: a menu or a dialog is open there");
            }
            let draft = pane.clear_prompt().await?;
            let queued = queue(&pane, transcript, reply).await;
            if let Some(draft) = draft
                && let Err(error) = pane.type_text(&draft).await
            {
                log!("stop: the draft in {session_id}'s prompt box was not given back: {error:#}");
            }
            queued
        };
        match typed.await {
            Ok(()) => {
                log!("stop: the reply to {session_id} typed at its prompt");
                true
            }
            Err(error) => {
                log!("stop: the reply to {session_id} goes through its hook: {error:#}");
                false
            }
        }
    }
}

/// Types `reply` in the empty prompt box of `pane` and sees it taken; one the box still holds is cleared from it, so it
/// is not there twice once the hook hands it over.
async fn queue(pane: &Running, transcript: Option<PathBuf>, reply: &str) -> Result<()> {
    let offset = transcript::end(transcript.as_deref());
    let typed = pane.type_line(reply).await;
    if matches!(typed, Ok(false)) {
        bail!("the session no longer runs in its pane");
    }
    if tokio::time::timeout(QUEUED, transcript::queued_after(transcript, offset)).await.is_ok() {
        return Ok(());
    }
    if pane.clear_prompt().await?.is_some() {
        bail!("its prompt box did not send it");
    }
    // Gone from the box and in no queue: the hook was over already, and it was sent at once.
    typed.map(|_| ())
}

#[cfg(test)]
mod tests {
    use super::super::agent::tests::{Rig, rig};
    use super::super::live::Known;
    use super::*;
    use std::io::Write;

    const REPLY_TEXT: &str = "push et və növbəti işə keç";

    /// Claude Code's screen while the hook runs, its prompt box empty.
    fn prompt() -> String {
        let rule = "─".repeat(40);
        format!("{rule}\n❯ \n{rule}\n  running stop hook · esc to interrupt\n")
    }

    /// The session `s1` in a window of its own that shows `shown` and keeps the keys it gets; its transcript.
    async fn session(rig: &Rig, shown: &str) -> (Running, PathBuf) {
        let directory = rig.directory.display();
        std::fs::write(rig.directory.join("shown"), shown).unwrap();
        let script = rig.directory.join("session.sh");
        std::fs::write(&script, format!("cat '{directory}/shown'\nstty raw -echo\nexec cat >> '{directory}/keys'\n")).unwrap();
        let output = std::process::Command::new("tmux")
            .args(["-S", &rig.socket, "new-session", "-d", "-P", "-F", "#{pane_id}", "-x", "120", "-y", "30"])
            .arg(format!("exec sh '{}'", script.display()))
            .output()
            .unwrap();
        let id = String::from_utf8_lossy(&output.stdout).trim().to_owned();
        let pane = crate::tmux::Pane { socket: rig.socket.clone(), id };
        let running = loop {
            match pane.clone().running().await {
                Some(running) if running.program == "cat" => break running,
                _ => tokio::time::sleep(Duration::from_millis(50)).await,
            }
        };
        tokio::time::sleep(Duration::from_millis(300)).await;
        let transcript = rig.directory.join("s1.jsonl");
        std::fs::write(&transcript, "").unwrap();
        let known: Known = serde_json::from_value(json!({
            "cwd": "/work", "transcript": transcript, "pane": running,
            "live": { "accountId": "a", "alias": "personal", "project": "P", "cwd": "/work", "state": "done", "updatedAt": 1 },
        }))
        .unwrap();
        rig.daemon.sessions.put("s1", known).await;
        (running, transcript)
    }

    fn keys(rig: &Rig) -> String {
        std::fs::read_to_string(rig.directory.join("keys")).unwrap_or_default()
    }

    /// Resolves once `text` was typed.
    async fn typed(rig: &Rig, text: &str) {
        while !keys(rig).contains(text) {
            tokio::time::sleep(Duration::from_millis(50)).await;
        }
    }

    #[tokio::test]
    async fn the_phones_reply_is_typed_at_the_prompt_and_queued() {
        let Some(rig) = rig("stop-typed") else { return };
        let (_, transcript) = session(&rig, &prompt()).await;
        let queued = async {
            typed(&rig, &format!("{REPLY_TEXT}\r")).await;
            let entry = json!({ "type": "queue-operation", "operation": "enqueue", "content": REPLY_TEXT });
            let mut file = std::fs::OpenOptions::new().append(true).open(&transcript).unwrap();
            writeln!(file, "{entry}").unwrap();
        };
        let (is_typed, ()) = tokio::join!(rig.daemon.type_reply("s1", Some(transcript.clone()), REPLY_TEXT), queued);
        assert!(is_typed, "nothing is left for the hook to hand back");
        assert_eq!(keys(&rig), format!("{REPLY_TEXT}\r"));
    }

    #[tokio::test]
    async fn a_reply_no_window_takes_is_left_to_the_hook() {
        let Some(rig) = rig("stop-menu") else { return };
        assert!(!rig.daemon.type_reply("unknown", None, REPLY_TEXT).await);
        let (pane, transcript) = session(&rig, "Select a model\n❯ 1. Opus\n  2. Sonnet\n").await;
        assert!(!rig.daemon.type_reply("s1", Some(transcript.clone()), REPLY_TEXT).await, "a menu takes keys, not words");
        assert_eq!(keys(&rig), "");
        pane.pane.kill().await.unwrap();
        assert!(!rig.daemon.type_reply("s1", Some(transcript), REPLY_TEXT).await);
    }
}
