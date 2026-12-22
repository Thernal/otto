//! A session's own notes to the phone, through `otto mcp` (`docs/protocol` → `/inbox`). The MCP server cannot
//! tell which session called it — one server may outlive a `/clear` — but the call's id can: the session's
//! `PreToolUse` hook reported it a moment before.

use super::Daemon;
use super::ask::Session;
use crate::log::now_ms;
use crate::protocol::{InboxKind, InboxMessage};
use anyhow::Result;
use serde_json::Value;
use std::collections::HashMap;
use std::time::{Duration, Instant};
use tokio::sync::Mutex;

/// The MCP server's tools, as Claude Code names them to the hooks.
const TOOLS: &str = "mcp__otto__";
/// A call's session is kept this long: its tool runs right after its `PreToolUse` hook.
const KEPT: Duration = Duration::from_secs(60);

/// The sessions of the MCP calls about to run, by the tool call's id.
#[derive(Default)]
pub struct ToolCalls {
    calls: Mutex<HashMap<String, (Session, Instant)>>,
}

impl ToolCalls {
    /// Keeps the session of a `PreToolUse` that calls otto's MCP server.
    pub async fn record(&self, session: &Session, input: &Value) {
        let tool = input["tool_name"].as_str().unwrap_or_default();
        let Some(id) = input["tool_use_id"].as_str().filter(|_| tool.starts_with(TOOLS)) else { return };
        let mut calls = self.calls.lock().await;
        calls.retain(|_, (_, at)| at.elapsed() < KEPT);
        calls.insert(id.to_owned(), (session.clone(), Instant::now()));
    }

    /// The session that made the tool call `id`, by its hook.
    pub(super) async fn session_of(&self, id: Option<&str>) -> Option<String> {
        self.take(id?).await.map(|session| session.id).filter(|id| !id.is_empty())
    }

    async fn take(&self, id: &str) -> Option<Session> {
        self.calls.lock().await.remove(id).map(|(session, _)| session)
    }
}

/// The session a note comes from, as the MCP server sees it: its call's id, and what its process was started with.
pub struct Caller {
    pub tool_use_id: Option<String>,
    pub session_id: String,
    pub alias: String,
    pub account_id: String,
    pub cwd: String,
    pub project: String,
}

impl Daemon {
    /// Sends `text` to every paired phone as a notification of the calling session; returns how many got it.
    pub(super) async fn note(&self, caller: Caller, title: Option<String>, text: String) -> Result<super::Delivered> {
        let called = match &caller.tool_use_id {
            Some(id) => self.calls.take(id).await,
            None => None,
        };
        let session = called.unwrap_or_else(|| Session {
            id: caller.session_id,
            account_id: caller.account_id,
            alias: caller.alias,
            project: if caller.project.is_empty() { crate::project::folder(&caller.cwd) } else { caller.project },
            about: Default::default(),
        });
        let title = match title.filter(|title| !title.trim().is_empty()) {
            Some(title) => title,
            None => self.place_of(&session.id, &session.project).await,
        };
        let message = InboxMessage {
            kind: InboxKind::Notification,
            mac_id: self.mac.id.clone(),
            mac: self.mac.name(),
            session_id: session.id,
            account_id: session.account_id,
            alias: session.alias,
            project: session.project,
            title,
            text,
            status: None,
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
        self.deliver(&message, true).await
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    fn session(id: &str) -> Session {
        Session { id: id.to_owned(), account_id: "a".to_owned(), alias: "personal".to_owned(), project: "p".to_owned(), about: Default::default() }
    }

    #[tokio::test]
    async fn only_otto_s_calls_are_kept_and_each_is_taken_once() {
        let calls = ToolCalls::default();
        calls.record(&session("s1"), &json!({ "tool_name": "mcp__otto__notify", "tool_use_id": "t1" })).await;
        calls.record(&session("s2"), &json!({ "tool_name": "Bash", "tool_use_id": "t2" })).await;
        assert_eq!(calls.take("t1").await.map(|session| session.id), Some("s1".to_owned()));
        assert!(calls.take("t1").await.is_none());
        assert!(calls.take("t2").await.is_none());
    }
}
