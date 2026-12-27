//! Claude Code's hooks, as `otto hook <event>` forwards them. An event the daemon does not handle yet
//! answers nothing, which lets the session go on as if there were no hook.

use super::Daemon;
use super::ask::Session;
use crate::log::now_ms;
use crate::protocol::{AgentStatus, InboxKind, InboxMessage};
use crate::tmux::Pane;
use anyhow::Result;
use serde_json::Value;
use std::sync::Arc;

impl Daemon {
    async fn is_pending(&self, session_id: &str) -> bool {
        self.sessions.get(session_id).await.is_some_and(|known| known.live.status == Some(AgentStatus::Pending))
    }

    /// `closed` resolves when the hook goes away, before the daemon answered.
    #[allow(clippy::too_many_arguments, reason = "the fields of one hook request, passed on from its single caller")]
    pub(super) async fn hook(
        self: &Arc<Self>,
        event: &str,
        session: Session,
        input: Value,
        attended: bool,
        tmux: Option<Pane>,
        task: Option<String>,
        closed: impl Future<Output = ()>,
    ) -> Result<Option<Value>> {
        // A turn that ended in an API error is a failure whichever hook says so: older Claude Code ran `Stop` for one.
        let (event, input) = match event {
            "Stop" => match super::transcript::api_error(
                input["transcript_path"].as_str().map(std::path::Path::new),
                input["last_assistant_message"].as_str(),
            ) {
                Some(error) => {
                    let mut input = input;
                    input["error"] = Value::String(error);
                    input["hook_event_name"] = Value::String("StopFailure".to_owned());
                    ("StopFailure", input)
                }
                None => (event, input),
            },
            _ => (event, input),
        };
        let input = if event == "Stop" { super::servers::leave_out(input).await } else { input };
        let (event, input) = match event {
            // Asked how it stands, it ends once more: what it said before that is what the turn said.
            "Stop" => match self.said_before_ask(&session.id).await {
                Some(before) => {
                    let mut input = input;
                    let after = input["last_assistant_message"].as_str().unwrap_or_default();
                    input["last_assistant_message"] = Value::String(super::ending::last_message(before, after));
                    (event, input)
                }
                None => {
                    // Not one nobody comes back to, a task's worker, or one that hands over to another.
                    let is_owners = attended && task.as_ref().is_none_or(String::is_empty) && !self.moving.has(&session.id);
                    if is_owners && let Some(ask) = self.ask_status(&session.id, &input).await {
                        return Ok(Some(ask));
                    }
                    (event, input)
                }
            },
            "UserPromptSubmit" | "StopFailure" | "SessionEnd" => {
                self.said_before_ask(&session.id).await;
                (event, input)
            }
            _ => (event, input),
        };
        let text = |key: &str| input.get(key).and_then(Value::as_str).unwrap_or_default().to_owned();
        // What the session showed before its failure, which its failure's message replaces.
        let last_line = match event {
            "StopFailure" => self.sessions.get(&session.id).await.and_then(|known| known.live.last_line),
            _ => None,
        };
        // Read before the prompt becomes the session's title.
        let first = match event {
            "UserPromptSubmit" => self.sessions.get(&session.id).await.is_none_or(|known| known.live.title.is_none()),
            _ => false,
        };
        if !session.id.is_empty() {
            self.track(event, &session, &input, tmux.clone()).await;
            let said = if event == "Stop" { text("last_assistant_message") } else { text("prompt") };
            self.work_hook(&session.id, event, &said, self.is_pending(&session.id).await).await;
        }
        if event == "UserPromptSubmit" && !session.id.is_empty() && task.as_ref().is_none_or(|task| task.is_empty() || !first) {
            let (daemon, id, prompt) = (self.clone(), session.id.clone(), text("prompt"));
            // The note goes to the database: the session does not wait for it.
            tokio::spawn(async move { daemon.seen_prompt(&id, &prompt, first).await });
        }
        // A worker Otto started: Otto hears its events, and answers its stops itself.
        let task = match task.filter(|task| !task.is_empty()) {
            Some(task) => Some(task),
            None if self.assistant.is_here() => self.tasks.of_session(&session.id).await,
            None => None,
        };
        if let Some(task) = &task
            && !session.id.is_empty()
        {
            self.sessions.set_task(&session.id, task).await;
            if let Some(title) = self.tasks.get(task).await.map(|task| task.title) {
                self.sessions.name_if_unnamed(&session.id, &title).await;
            }
            let detail = match event {
                "Stop" => text("last_assistant_message"),
                "StopFailure" => format!("{} {}", text("error"), text("error_details")).trim().to_owned(),
                "PermissionRequest" => {
                    let tool = text("tool_name");
                    format!("{tool} {}", super::ask::summary(&tool, &input["tool_input"]))
                }
                _ => String::new(),
            };
            // Decided now: the transcript's watch (`finish`) takes up only a turn that ended with no `Stop`.
            if matches!(event, "Stop" | "StopFailure") {
                let said = (event == "Stop").then_some(detail.as_str());
                self.sessions.set_finished(&session.id, super::finish::Finished::now(said)).await;
            }
            self.worker_event(task, &session.id, &session.project, &session.alias, event, detail).await;
            match event {
                "Stop" => {
                    self.retries.clear(&session.id).await;
                    self.went_on(&session.id).await;
                    return Ok(None);
                }
                "Notification" => return Ok(None),
                _ => {}
            }
        }
        if event == "PreToolUse" {
            self.calls.record(&session, &input).await;
        }
        match event {
            "PermissionRequest" => self.ask_permission(&session, &input, attended, closed).await,
            "Stop" => {
                self.retries.clear(&session.id).await;
                self.went_on(&session.id).await;
                self.reply_on_stop(&session, &input, attended, closed).await
            }
            "StopFailure" => {
                self.on_failure(session, input, attended, tmux, task, last_line);
                Ok(None)
            }
            // Waiting for input, or a permission prompt; the phone has that one already as an ask.
            "Notification" if self.asks.has(&session.id).await => Ok(None),
            // Its last message or its failure went to the phone, which says it waits.
            "Notification"
                if text("notification_type") == "idle_prompt"
                    && (self.stopped.has(&session.id).await || self.retries.has(&session.id).await) =>
            {
                Ok(None)
            }
            // It said it waits on something that is not the owner.
            "Notification" if text("notification_type") == "idle_prompt" && self.is_pending(&session.id).await => Ok(None),
            "Notification" => {
                // Claude Code's own title says no more than that it waits: the status does.
                let status = match text("title") {
                    title if title.is_empty() || title == "Claude Code" => super::glance::NEEDS_YOU.to_owned(),
                    title => title,
                };
                let title = self.place_of(&session.id, &session.project).await;
                let message = InboxMessage {
                    kind: InboxKind::Notification,
                    mac_id: self.mac.id.clone(),
                    mac: self.mac.name(),
                    session_id: session.id,
                    account_id: session.account_id,
                    alias: session.alias,
                    project: session.project,
                    title,
                    text: text("message"),
                    status: Some(status),
                    voice_text: None,
                    failure: None,
                    message_id: None,
                    role: None,
                    task_id: None,
                    about_task_id: None,
                    file: None,
                    reply_to: None,
                    profile: None,
                    say: None,
                    quiet: false,
                    created_at: now_ms(),
                };
                self.deliver(&message, true).await?;
                Ok(None)
            }
            _ => Ok(None),
        }
    }
}

/// The session a hook or a statusline speaks for: its id from Claude Code's input, its project as the client named
/// it — else, from an older client, its folder's name.
pub(super) fn session(alias: String, account_id: String, project: String, input: &Value) -> Session {
    let text = |key: &str| input.get(key).and_then(Value::as_str).unwrap_or_default().to_owned();
    let project = if project.is_empty() { crate::project::folder(&text("cwd")) } else { project };
    Session { id: text("session_id"), account_id, alias, project, about: Default::default() }
}
