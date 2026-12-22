//! `agentAnswer`: answers the point an agent waits at — its open ask, in memory as the desktop answers one, or the
//! menu its screen shows, by that menu's keys.

use super::ask::{ALLOW, DENY};
use super::background::Use;
use super::{Daemon, point};
use crate::log::{log, now_ms};
use crate::protocol::{AskAnswer, Command, LiveState, Point, PointKind};
use crate::tmux::{self, Turn};
use anyhow::{Context, Result, bail};
use std::sync::Arc;

impl Daemon {
    /// Answers the session's point with `choice`, a choice's label, or `text`, the owner's own words. `from` is the
    /// phone's command; `None` for this computer's socket, or for a command relayed from the computer `desk`, whose id
    /// an ask's answer then names.
    pub(super) async fn answer_agent_for(
        self: &Arc<Self>,
        session_id: &str,
        choice: Option<&str>,
        text: Option<&str>,
        from: Option<&Command>,
        desk: Option<&str>,
    ) -> Result<()> {
        if choice.is_some() == text.is_some() {
            bail!("a choice or a text, one of them");
        }
        let known = self.sessions.get(session_id).await.context("the daemon does not know this session")?;
        let point = known.live.point.clone().context("the agent waits on nothing now")?;
        match point.kind {
            PointKind::Ask | PointKind::Permission => self.answer_open_ask(&point, choice, text, from, desk),
            PointKind::Screen => {
                let pane = self.pane_for(session_id, Use::Screen).await?;
                // The screen as it is now: the menu may be gone, or its cursor moved.
                let screen = pane.peek().await?;
                if tmux::turn(&screen) != Turn::Unknown {
                    bail!("the menu is gone");
                }
                let now = point::screen(&screen);
                let sent = match (choice, text) {
                    (Some(choice), _) => {
                        let found = now.choices.iter().find(|found| found.label == choice);
                        let found = found.with_context(|| format!("the screen has no choice «{choice}»"))?;
                        pane.press_keys(&found.keys).await?
                    }
                    (None, Some(text)) if now.choices.is_empty() => pane.type_line(text).await?,
                    _ => bail!("a menu takes one of its choices"),
                };
                if !sent {
                    bail!("the session no longer runs in its pane");
                }
                log!("agents: {session_id} answered at its screen");
                self.set_point(session_id, LiveState::Working, None, None, false).await;
                Ok(())
            }
            PointKind::Failure => match choice {
                Some(point::START_AGAIN) => self.start_again(session_id, &known).await,
                Some(point::CLOSE) => self.close_agent(session_id, false).await.map(drop),
                _ => bail!("a failed agent takes «{}» or «{}»", point::START_AGAIN, point::CLOSE),
            },
        }
    }

    /// Hands the answer to the hook waiting on the point's ask, which writes it to Firebase and closes the ask.
    fn answer_open_ask(
        &self,
        point: &Point,
        choice: Option<&str>,
        text: Option<&str>,
        from: Option<&Command>,
        desk: Option<&str>,
    ) -> Result<()> {
        let id = point.ask_id.as_deref().context("no ask of it is open: answer at its terminal")?;
        if let Some(choice) = choice
            && !point.choices.iter().any(|found| found.label == choice)
        {
            bail!("it has no choice «{choice}»");
        }
        let mut answer = AskAnswer {
            device_id: from.map(|command| command.device_id.clone()),
            mac_id: from.is_none().then(|| desk.unwrap_or(&self.mac.id).to_owned()),
            option_id: None,
            text: None,
            answers: None,
            answered_at: now_ms(),
        };
        if point.kind == PointKind::Permission {
            let choice = choice.context("a permission takes Yes or No")?;
            answer.option_id = Some(if choice == point::YES { ALLOW } else { DENY }.to_owned());
        } else {
            // Without choices there are several questions, and one answer fills none of their forms.
            if point.choices.is_empty() {
                bail!("it asks several questions: answer its ask");
            }
            answer.answers = choice.or(text).map(|answer| vec![answer.to_owned()]);
        }
        self.desk.resolve(id, answer).context("the ask was answered already, or ended")?;
        Ok(())
    }
}

#[cfg(test)]
impl Daemon {
    /// `answer_agent_for`, from this computer's socket or a phone.
    pub(super) async fn answer_agent(self: &Arc<Self>, session_id: &str, choice: Option<&str>, text: Option<&str>, from: Option<&Command>) -> Result<()> {
        self.answer_agent_for(session_id, choice, text, from, None).await
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::daemon::live::Known;
    use crate::firebase::Firebase;
    use std::sync::Arc;
    use std::time::Duration;

    fn daemon() -> Arc<Daemon> {
        Daemon::for_test(Firebase::unreachable(), "m1")
    }

    #[tokio::test]
    async fn a_relayed_answer_names_the_computer_that_sent_it() {
        let daemon = daemon();
        let permission = serde_json::json!({ "kind": "permission", "askId": "a1", "choices": [{ "label": "Yes" }] });
        add(&daemon, "permission", permission, None).await;
        let hook = daemon.desk.register("a1");
        let args = serde_json::json!({ "sessionId": "s1", "choice": "Yes", "fromMacId": "m2" });
        daemon.run_command("agentAnswer", args.as_object().unwrap(), None).await.expect("answered");
        assert_eq!(hook.await.expect("the hook hears it").0.mac_id.as_deref(), Some("m2"));
    }

    async fn add(daemon: &Daemon, state: &str, point: serde_json::Value, pane: Option<crate::tmux::Running>) {
        let known = serde_json::json!({
            "cwd": "/work/otto", "transcript": null, "pane": pane,
            "live": { "accountId": "a1", "alias": "personal", "project": "otto", "cwd": "/work/otto", "state": state, "updatedAt": 1, "point": point },
        });
        let known: Known = serde_json::from_value(known).expect("a known session");
        daemon.sessions.put("s1", known).await;
    }

    #[tokio::test]
    async fn a_point_that_is_gone_or_has_no_such_choice_fails() {
        let daemon = daemon();
        add(&daemon, "idle", serde_json::Value::Null, None).await;
        let error = daemon.answer_agent("s1", Some("Yes"), None, None).await.unwrap_err();
        assert!(error.to_string().contains("waits on nothing"), "{error}");
        assert!(daemon.answer_agent("s1", None, None, None).await.is_err());
        assert!(daemon.answer_agent("s1", Some("Yes"), Some("yes"), None).await.is_err());
        assert!(daemon.answer_agent("other", Some("Yes"), None, None).await.is_err());
        add(&daemon, "permission", serde_json::json!({ "kind": "permission", "askId": "a", "choices": [{ "label": "Yes" }] }), None).await;
        let error = daemon.answer_agent("s1", Some("Maybe"), None, None).await.unwrap_err();
        assert!(error.to_string().contains("no choice"), "{error}");
        let error = daemon.answer_agent("s1", Some("Yes"), None, None).await.unwrap_err();
        assert!(error.to_string().contains("answered already"), "{error}");
    }

    #[tokio::test]
    async fn a_choice_answers_the_open_ask_in_memory() {
        let daemon = daemon();
        let permission = serde_json::json!({ "kind": "permission", "askId": "a1", "choices": [{ "label": "Yes" }, { "label": "No" }] });
        add(&daemon, "permission", permission, None).await;
        let hook = daemon.desk.register("a1");
        daemon.answer_agent("s1", Some("No"), None, None).await.expect("answered");
        let (answer, _) = hook.await.expect("the hook hears it");
        assert_eq!((answer.option_id.as_deref(), answer.mac_id.as_deref(), answer.device_id), (Some("deny"), Some("m1"), None));
        add(&daemon, "asks", serde_json::json!({ "kind": "ask", "askId": "a2", "choices": [{ "label": "At the card" }] }), None).await;
        let hook = daemon.desk.register("a2");
        daemon.answer_agent("s1", None, Some("Neither"), None).await.expect("answered");
        assert_eq!(hook.await.expect("the hook hears it").0.answers, Some(vec!["Neither".to_owned()]));
    }

    /// A pane of its own tmux server showing a menu, every key it reads written to `keys`.
    #[tokio::test]
    async fn a_choice_sends_its_keys_to_the_menu() {
        if std::process::Command::new("tmux").arg("-V").output().is_err() {
            return;
        }
        let directory = std::env::temp_dir().join(format!("otto-answer-{}", std::process::id()));
        std::fs::create_dir_all(&directory).unwrap();
        let keys = directory.join("keys");
        let script = directory.join("menu.sh");
        std::fs::write(
            &script,
            format!("printf 'Pick one\\n\\n  1. First\\n❯ 2. Second\\n  3. Third\\n'\nstty raw -echo\nexec cat > '{}'\n", keys.display()),
        )
        .unwrap();
        let socket = directory.join("tmux.sock").to_string_lossy().into_owned();
        let tmux = |arguments: &[&str]| std::process::Command::new("tmux").arg("-S").arg(&socket).args(arguments).output().unwrap();
        let command = format!("sh '{}'", script.display());
        let id = tmux(&["-f", "/dev/null", "new-session", "-d", "-x", "80", "-y", "24", "-P", "-F", "#{pane_id}", &command]);
        let pane = crate::tmux::Pane { socket: socket.clone(), id: String::from_utf8_lossy(&id.stdout).trim().to_owned() };
        let mut running = None;
        for _ in 0..50 {
            tokio::time::sleep(Duration::from_millis(100)).await;
            // `cat` in front: the menu is drawn and the terminal raw.
            running = pane.clone().running().await.filter(|running| running.program == "cat");
            if running.is_some() {
                break;
            }
        }
        let running = running.expect("the menu's pane");
        let daemon = daemon();
        let point = point::screen(&running.peek().await.unwrap());
        add(&daemon, "stuck", serde_json::to_value(&point).unwrap(), Some(running)).await;
        assert!(daemon.answer_agent("s1", Some("Fourth"), None, None).await.is_err());
        daemon.answer_agent("s1", Some("Third"), None, None).await.expect("answered");
        tokio::time::sleep(Duration::from_millis(500)).await;
        let sent = std::fs::read(&keys).unwrap_or_default();
        tmux(&["kill-server"]);
        let _ = std::fs::remove_dir_all(&directory);
        assert_eq!(sent, b"\x1b[B\r", "Down, then Enter, and no digit");
        let known = daemon.sessions.get("s1").await.unwrap();
        assert_eq!((known.live.state, known.live.point), (LiveState::Working, None));
    }
}
