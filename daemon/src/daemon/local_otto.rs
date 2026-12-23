//! A local Otto (`otto assistant enable --local`, `docs/protocol` → A local Otto): a second Otto, this Mac's alone,
//! beside the owner's home one. Its chat is read and written only here (`otto chat`, the desktop app over the
//! socket); nothing of what it or the workers of its tasks say reaches Firebase or a push:
//!
//! - `/assistant/{macId}` holds its state alone (`state_only`), and `/assistant`'s own fields stay the home Otto's;
//! - its chat's messages go to no inbox: the phone gets a push with a status and no words (`kept_local`,
//!   `status_push`), and its permissions wait at the terminal (`assistant::ask_owner`);
//! - its tasks are kept in the local store only (`tasks.rs`), its workers' sessions too — no `/live`, `/archive` or
//!   asks of theirs (`kept_here`);
//! - the phone's and the other computers' commands that would read or write its chat are refused (`LOCAL_COMMANDS`),
//!   and so are its tools that would send its words off the Mac (`refused_tool`).
//!
//! What concerns no task of its own — an ordinary session's asks and stops, `otto send`, the daemon's notices — goes on
//! as on a Mac with no Otto: to the phone, or to the home Otto (`relay::Daemon::manager_of`).

use super::Daemon;
use super::glance::{self, Glance};
use super::state::push_id;
use crate::firebase::Urgency;
use crate::log::log;
use crate::protocol::{Assistant, InboxKind, InboxMessage, Push, PushKind};
use anyhow::{Result, bail};
use serde_json::{Value, json};

/// The commands that read or write Otto's chat, refused from the phone and from another computer while Otto is local
/// here: they would carry its words through the database.
pub const LOCAL_COMMANDS: [&str; 5] = ["tell", "ottoHistory", "ottoStatus", "ottoInterrupt", "ottoRenew"];

/// Where the owner's words to a local Otto may come from: this Mac's terminal (`otto chat`) and desktop app.
pub const OWN_SOURCES: [&str; 2] = ["terminal", "desktop"];

/// The commands that read a session's words or screen, refused for a session a local Otto keeps here.
pub const SESSION_READS: [&str; 5] = ["history", "tts", "peek", "screenWatch", "gitStatus"];

/// Why a local Otto may not use `tool` with `args`; `None` when it may.
pub fn refused_tool(tool: &str, args: &Value, here: impl Fn(&str) -> bool) -> Option<String> {
    let elsewhere = args.get("mac").and_then(Value::as_str).filter(|mac| !mac.trim().is_empty() && !here(mac));
    let why = match tool {
        // Cards and agreements live in the database, and a report goes to another computer.
        "action_request" => "an action card goes through the database to the phone",
        "agreement_set" => "agreements are kept in the database, between the managers",
        "relay_report" => "a report goes to another computer",
        "worker_start" | "agent_route" | "agent_open" | "agent_move" if elsewhere.is_some() => "another computer is the home Otto's to reach",
        _ => return None,
    };
    Some(format!("{tool}: a local Otto keeps its work on this Mac — {why}; ask the owner in the chat instead"))
}

/// A local Otto's `/assistant/{macId}`: its state, model, context and effort, and when — no session, tokens, line or
/// typing.
pub fn state_only(node: &Assistant) -> Value {
    let mut state = json!({
        "macId": node.mac_id,
        "mac": node.mac,
        "alias": node.alias,
        "state": node.state,
        "local": true,
        "updatedAt": node.updated_at,
    });
    for (key, value) in [("model", json!(node.model)), ("context", json!(node.context)), ("effort", json!(node.effort))] {
        if !value.is_null() {
            state[key] = value;
        }
    }
    state
}

/// The status a push of a local Otto's message says, for no words of it may: its turn ended, it failed, it asks.
fn otto_status(message: &InboxMessage) -> String {
    match (&message.kind, &message.failure) {
        (_, Some(failure)) => glance::failed(&failure.error),
        (InboxKind::Otto, _) if message.file.is_some() => "A file for you".to_owned(),
        (InboxKind::Otto, _) => glance::FINISHED.to_owned(),
        _ => message.status.clone().unwrap_or_else(|| glance::NEEDS_YOU.to_owned()),
    }
}

impl Daemon {
    /// Whether the session is one a local Otto keeps on this Mac: its own, or a worker of one of its tasks.
    pub(super) async fn kept_here(&self, session_id: &str) -> bool {
        if !self.assistant.is_local() || session_id.is_empty() {
            return false;
        }
        if self.assistant.session_id().await.as_deref() == Some(session_id) || self.tasks.of_session(session_id).await.is_some() {
            return true;
        }
        let task = self.sessions.held(session_id).await.and_then(|known| known.task);
        match task {
            Some(task) => self.tasks.get(&task).await.is_some(),
            None => false,
        }
    }

    /// A message the local Otto keeps here, with the push it may have instead: the computer's name over Otto's
    /// status, or the agent's place over its status. `None`: the message goes to the phone as any other.
    pub(super) async fn kept_local(&self, message: &InboxMessage) -> Option<Glance> {
        if !self.assistant.is_local() {
            return None;
        }
        // Every chat message this daemon writes is its own Otto's, and so local.
        let otto = message.kind == InboxKind::Otto
            || (!message.session_id.is_empty() && self.assistant.session_id().await.as_deref() == Some(message.session_id.as_str()));
        if otto {
            return Some(Glance::new(self.mac.name(), otto_status(message)));
        }
        if self.kept_here(&message.session_id).await {
            let status = message.status.clone().unwrap_or_else(|| otto_status(message));
            return Some(Glance::new(message.title.clone(), status));
        }
        None
    }

    /// A push that says `glance` and nothing else: no inbox message, no words — what the phone hears of a local Otto.
    /// Nothing at all unless `notify`.
    pub(super) async fn status_push(&self, glance: Glance, notify: bool) -> Result<super::Delivered> {
        let mut delivered = super::Delivered::default();
        if !notify {
            return Ok(delivered);
        }
        let devices = self.devices().await?;
        let push = Push {
            kind: PushKind::Inbox,
            id: push_id(),
            session_id: None,
            ask_kind: None,
            options: None,
            title: Some(glance.title).filter(|title| !title.trim().is_empty()),
            body: Some(glance.status),
            detail: None,
            expires_at: None,
            mac_id: Some(self.mac.id.clone()),
            inbox_kind: Some(InboxKind::Notification),
            task_id: None,
            profile: None,
            quiet: None,
            route: None,
        };
        for (device_id, device) in &devices {
            match self.firebase.push_device(device_id, device, &push, Urgency::Normal).await {
                Ok(()) => delivered.sent += 1,
                Err(error) => delivered.fail(device_id, &device.name, error),
            }
        }
        Ok(delivered)
    }

    /// A command the phone or another computer sent: refused when it would reach a local Otto's chat or a session it
    /// keeps here.
    pub(super) async fn refuse_local(&self, name: &str, args: &serde_json::Map<String, Value>) -> Result<()> {
        if !self.assistant.is_local() {
            return Ok(());
        }
        if LOCAL_COMMANDS.contains(&name) {
            bail!("Otto on {} is a local one: its chat is only at that Mac (`otto chat`)", self.mac.name());
        }
        let session = args.get("sessionId").and_then(Value::as_str).unwrap_or_default();
        if SESSION_READS.contains(&name) && self.kept_here(session).await {
            log!("local: {name} refused for {session}, a session of the local Otto");
            bail!("that session is the local Otto's on {}: it is read only at that Mac", self.mac.name());
        }
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::daemon::assistant::Assistant as Otto;
    use crate::protocol::AssistantState;
    use std::sync::Arc;

    fn node() -> Assistant {
        Assistant {
            mac_id: "m1".to_owned(),
            mac: "Work".to_owned(),
            alias: "work".to_owned(),
            state: AssistantState::Working,
            session_id: Some("s".to_owned()),
            model: Some("sonnet".to_owned()),
            context: Some(12),
            effort: Some("medium".to_owned()),
            tokens: Some(900),
            last_line: Some("Bash cat secret-plan.md".to_owned()),
            typing: true,
            window: true,
            local: true,
            updated_at: 5,
        }
    }

    #[test]
    fn a_local_otto_s_node_carries_its_state_and_no_words() {
        let state = state_only(&node());
        let mut keys: Vec<&str> = state.as_object().unwrap().keys().map(String::as_str).collect();
        keys.sort_unstable();
        assert_eq!(keys, ["alias", "context", "effort", "local", "mac", "macId", "model", "state", "updatedAt"]);
        assert_eq!(state["state"], "working");
        assert!(!state.to_string().contains("secret-plan"));
    }

    #[test]
    fn a_local_otto_s_tools_stay_on_its_mac() {
        let here = |mac: &str| mac == "Work";
        assert!(refused_tool("action_request", &json!({}), here).is_some());
        assert!(refused_tool("relay_report", &json!({ "mac": "Work" }), here).is_some());
        assert!(refused_tool("agreement_set", &json!({}), here).is_some());
        assert!(refused_tool("worker_start", &json!({ "mac": "Home" }), here).is_some());
        assert!(refused_tool("worker_start", &json!({ "mac": "Work" }), here).is_none());
        assert!(refused_tool("worker_start", &json!({}), here).is_none());
        assert!(refused_tool("agent_route", &json!({ "mac": "Home" }), here).is_some());
        assert!(refused_tool("task_post", &json!({}), here).is_none());
    }

    pub(crate) async fn local(tree: Value, name: &str) -> (Arc<Daemon>, crate::firebase::testing::Fake) {
        let (firebase, database) = crate::firebase::testing::Fake::start(tree).await;
        let mut daemon = Daemon::for_test(firebase, "m1");
        let chat = std::env::temp_dir().join(format!("otto-local-{name}-{}.jsonl", std::process::id()));
        let _ = std::fs::remove_file(&chat);
        Arc::get_mut(&mut daemon).unwrap().assistant = Otto::for_test_local(chat);
        (daemon, database)
    }

    fn phone() -> Value {
        json!({ "d1": { "name": "Phone", "platform": "android", "fcmToken": "token", "publicKey": "k", "pairedAt": 1, "lastSeenAt": 1 } })
    }

    #[tokio::test]
    async fn a_local_otto_s_chat_reaches_no_inbox_and_its_push_has_no_words() {
        let (daemon, database) = local(json!({ "devices": phone() }), "chat").await;
        let entry = daemon.assistant.archive.add_answer("The plan: secret words", None, None, None).await.unwrap();
        let message = daemon.chat_message(&entry, String::new()).await;
        daemon.deliver(&message, true).await.unwrap();
        assert!(database.at("inbox").is_null(), "{}", database.at("inbox"));
        let pushes = database.sent();
        assert_eq!(pushes.len(), 1);
        let push = serde_json::to_string(&pushes[0]).unwrap();
        assert!(!push.contains("secret"), "{push}");
        assert_eq!((pushes[0]["data"]["title"].as_str(), pushes[0]["data"]["body"].as_str()), (Some("Test Mac"), Some("Finished")));

        // Not pushed: nothing at all.
        daemon.deliver(&message, false).await.unwrap();
        assert_eq!(database.sent().len(), 1);
    }

    #[tokio::test]
    async fn a_local_otto_takes_its_own_tasks_and_the_home_otto_the_rest() {
        let tree = json!({
            "tasks": { "home-task": { "macId": "m2" } },
            "macs": { "m2": { "name": "Home" } },
            "assistant": {
                "macId": "m2", "mac": "Home", "updatedAt": 1,
                "m2": { "macId": "m2", "mac": "Home", "updatedAt": 1 },
                "m3": { "macId": "m3", "mac": "Other work", "local": true, "updatedAt": 9 },
            },
        });
        let (daemon, database) = local(tree, "routes").await;
        let home = super::super::relay::Manager::There { mac_id: "m2".to_owned(), mac: "Home".to_owned() };
        // `otto send`, a notice with no task, a home task's worker: the home Otto — never another local one.
        assert_eq!(daemon.manager_of(None).await.unwrap(), home);
        assert_eq!(daemon.manager_of(Some("home-task")).await.unwrap(), home);
        // Its own task: here, and kept off `/tasks`.
        let own = daemon.create_task("The secret plan".to_owned(), None, None, None).await.unwrap();
        assert_eq!(daemon.manager_of(Some(&own)).await.unwrap(), super::super::relay::Manager::Here);
        assert!(database.at(&format!("tasks/{own}")).is_null());
        assert!(daemon.state.get("tasks", None, &own).is_some(), "the desktop's store has it");
        daemon.update_task(&own, |task| task.waiting_on = Some("secret words".to_owned())).await.unwrap();
        assert!(!database.at("tasks").to_string().contains("secret"));
    }

    #[tokio::test]
    async fn a_local_otto_s_worker_asks_nothing_of_the_phone() {
        let (daemon, database) = local(json!({ "devices": phone() }), "asks").await;
        let own = daemon.create_task("The secret plan".to_owned(), None, None, None).await.unwrap();
        let worker = crate::protocol::TaskWorker {
            mac_id: "m1".to_owned(),
            alias: "work".to_owned(),
            project: "otto".to_owned(),
            state: crate::protocol::LiveState::Working,
            last_line: None,
            typing: false,
        };
        daemon.link_worker(&own, "w1", worker).await.unwrap();
        assert!(daemon.kept_here("w1").await);
        assert!(!daemon.kept_here("someone-else").await);
        let session = super::super::ask::Session {
            id: "w1".to_owned(),
            account_id: "a".to_owned(),
            alias: "work".to_owned(),
            project: "otto".to_owned(),
            about: Default::default(),
        };
        let ask = daemon.new_ask(&session, crate::protocol::AskKind::Permission, "Bash".to_owned(), "cat secret.md".to_owned(), std::time::Duration::from_secs(60));
        let glance = Glance::new("otto/mac", glance::ASKS_PERMISSION);
        let opened = daemon.open_ask(ask, glance, super::super::ask::Notify::Now, super::super::route::Landing::Ask).await.unwrap();
        assert!(opened.is_none(), "the terminal answers it");
        assert!(database.at("asks").is_null());
        let pushes = database.sent();
        assert_eq!(pushes.len(), 1);
        assert!(!serde_json::to_string(&pushes[0]).unwrap().contains("secret"));
        assert_eq!(pushes[0]["data"]["body"], "Asks permission");
    }

    #[tokio::test]
    async fn the_phone_reaches_no_local_otto_s_chat() {
        let (daemon, _database) = local(json!({}), "commands").await;
        for name in LOCAL_COMMANDS {
            assert!(daemon.refuse_local(name, &serde_json::Map::new()).await.is_err(), "{name}");
        }
        assert!(daemon.refuse_local("listSessions", &serde_json::Map::new()).await.is_ok());
    }
}
