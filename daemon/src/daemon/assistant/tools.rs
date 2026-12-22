//! The tools of `otto mcp --assistant`, Otto's own: tasks, workers, relays to other Macs, the chat's history and
//! the accounts' limits. Each comes to the daemon as `Request::Tool` and answers with JSON.

use super::super::Daemon;
use super::super::background::Use;
use super::super::load::{self, Admitted, Order};
use super::super::relay::Manager;
use super::triage::{Event, Kind};
use crate::log::{log, now_ms};
use crate::protocol::{LiveState, Relay, RelayKind, TaskState, TaskWorker};
use crate::tmux::{Pane, Running};
use anyhow::{Context, Result, bail};
use serde_json::{Value, json};
use std::collections::BTreeMap;
use std::sync::Arc;
use std::time::Duration;

/// A Mac's daemon writes `/macs` every 5 minutes: one not seen for two of them and a minute is offline.
const ONLINE_WITHIN: i64 = 11 * 60 * 1000;
/// How long `worker_keys` lets the screen settle before showing it.
const KEYS_SETTLE: Duration = Duration::from_secs(1);
const MAX_KEYS: usize = 20;
/// `worker_history`'s messages when Otto asks for no number.
const HISTORY_LIMIT: usize = 5;
/// The end of a worker's last message an event carries when it holds no report, at most (characters).
const LAST_MESSAGE: usize = 2_000;
/// How much of a failure's error its finish line keeps.
const FAILURE_SAID: usize = 200;
/// What a task waits on when Otto says `waiting` without saying for what.
const WAITING_ON: &str = "an answer in the task's thread";
/// The keys `worker_keys` presses by name (tmux's), besides single letters and digits: what a menu or a dialog takes.
const KEYS: [&str; 17] = [
    "Enter", "Escape", "Tab", "BTab", "Space", "Up", "Down", "Left", "Right", "BSpace", "Home", "End", "PageUp",
    "PageDown", "C-c", "C-d", "C-u",
];

/// The profile of a task Otto creates: the `profile` it names (`personal` is none), else the legacy `work: true`,
/// else the profile of the turn it is answering — the chat the owner wrote in, or the event's task's.
fn task_profile(args: &Value, turn: Option<&super::Turn>) -> Result<Option<String>> {
    match args.get("profile").and_then(Value::as_str).filter(|profile| !profile.trim().is_empty()) {
        Some(profile) => crate::protocol::profile_of(Some(profile)),
        None if args.get("work").and_then(Value::as_bool) == Some(true) => Ok(Some("work".to_owned())),
        None => Ok(turn.and_then(|turn| turn.profile()).map(str::to_owned)),
    }
}

impl Daemon {
    pub async fn tool(self: &Arc<Self>, name: &str, args: &Value) -> Result<Value> {
        let text = |key: &str| args.get(key).and_then(Value::as_str).filter(|value| !value.is_empty());
        let needed = |key: &str| text(key).with_context(|| format!("`{key}` is required"));
        if self.assistant.is_local()
            && let Some(why) = crate::daemon::local_otto::refused_tool(name, args, |mac| self.is_this_mac(mac))
        {
            bail!("{why}");
        }
        match name {
            "task_create" => {
                let turn = self.assistant.turn.lock().await.clone();
                let profile = task_profile(args, turn.as_ref())?;
                let id = self.create_task(needed("title")?.to_owned(), text("project").map(str::to_owned), profile, text("workbench").map(str::to_owned)).await?;
                if let Some(step) = text("next") {
                    self.tasks.set_next(&id, step).await;
                }
                Ok(json!({ "taskId": id }))
            }
            "action_request" => {
                let request = serde_json::from_value(args.clone()).context("an action card: `title`, `purpose`, `program`, …")?;
                self.request_action(request).await
            }
            "action_status" => self.action_status(needed("actionId")?).await,
            "task_update" => {
                let state = match text("state") {
                    Some(state) => Some(serde_json::from_value::<TaskState>(json!(state)).context("`state`: queued, running, waiting, done or failed")?),
                    None => None,
                };
                // `""` clears it, so it is read as it is, not through `text`.
                let waiting_on = args.get("waitingOn").and_then(Value::as_str).map(str::trim);
                let moved = text("profile").map(|profile| crate::protocol::profile_of(Some(profile))).transpose()?;
                let task = self
                    .update_task(needed("taskId")?, |task| {
                        if let Some(state) = state {
                            task.state = state;
                            if state != TaskState::Waiting {
                                task.waiting_on = None;
                            } else if task.waiting_on.is_none() && waiting_on.is_none() {
                                task.waiting_on = Some(WAITING_ON.to_owned());
                            }
                        }
                        if let Some(line) = waiting_on {
                            task.waiting_on = (!line.is_empty()).then(|| line.to_owned());
                            if task.waiting_on.is_some() && task.state == TaskState::Queued {
                                task.state = TaskState::Waiting;
                            }
                        }
                        if let Some(summary) = text("summary") {
                            task.summary = Some(summary.to_owned());
                        }
                        if let Some(title) = text("title") {
                            task.title = title.to_owned();
                        }
                        if let Some(workbench) = text("workbench") {
                            task.workbench = Some(workbench.to_owned());
                        }
                        if let Some(profile) = &moved {
                            task.profile = profile.clone();
                        }
                    })
                    .await?;
                // `""` clears it.
                if let Some(step) = args.get("next").and_then(Value::as_str) {
                    self.tasks.set_next(needed("taskId")?, step).await;
                }
                let mut answer = serde_json::to_value(task)?;
                if let Some(step) = self.tasks.next_of(needed("taskId")?).await {
                    answer["next"] = json!(step);
                }
                if matches!(state, Some(TaskState::Done | TaskState::Failed)) {
                    let dropped = self.unqueue(needed("taskId")?).await;
                    if dropped > 0 {
                        answer["unqueued"] = json!(dropped);
                    }
                }
                Ok(answer)
            }
            "task_list" => {
                let all = args.get("all").and_then(Value::as_bool).unwrap_or(false);
                let tasks = self.tasks.all().await;
                if args.get("full").and_then(Value::as_bool).unwrap_or(false) {
                    let tasks: BTreeMap<_, _> =
                        tasks.into_iter().filter(|(_, task)| all || !matches!(task.state, TaskState::Done | TaskState::Failed)).collect();
                    return Ok(serde_json::to_value(tasks)?);
                }
                let number = |key: &str| args.get(key).and_then(Value::as_u64).map(|number| number as usize);
                Ok(super::concise::task_rows(&tasks, all, number("limit"), number("offset"), now_ms()))
            }
            "task_post" => {
                let task_id = text("taskId").map(str::to_owned);
                let entry = self.assistant.archive.add(crate::protocol::ChatRole::Assistant, needed("text")?, task_id, None).await?;
                let title = match &entry.task_id {
                    Some(id) => self.tasks.get(id).await.map(|task| task.title).unwrap_or_default(),
                    None => String::new(),
                };
                let message = self.chat_message(&entry, title).await;
                // Written while it answers the owner, who is in the chat, it is part of the answer: not pushed.
                let push = args.get("notify").and_then(Value::as_bool).unwrap_or(true) && self.assistant.pushes_now().await;
                self.deliver(&message, push).await?;
                Ok(json!({ "messageId": entry.id }))
            }
            "agent_list" => self.agent_list(text("repo")).await,
            "agent_route" => self.agent_route(args).await,
            "agent_open" => self.agent_open(args).await,
            "agent_move" => {
                let (session_id, account) = (needed("sessionId")?, needed("account")?);
                let output = match text("mac").filter(|mac| !self.is_this_mac(mac)) {
                    Some(mac) => {
                        let moved = [("sessionId", session_id), ("alias", account)];
                        let moved = moved.into_iter().map(|(key, value)| (key.to_owned(), json!(value))).collect();
                        self.relay_command(mac, "switchAlias", moved).await?.unwrap_or_default()
                    }
                    None => self.switch_alias(session_id, account).await?,
                };
                // An older Otto there answers with words.
                let mut answer: Value = serde_json::from_str(&output).unwrap_or_else(|_| json!({}));
                answer["action"] = json!("moved");
                Ok(answer)
            }
            "hubs_find" => Ok(self.hubs_find(needed("q")?)),
            "say" => self.say(args).await,
            "worker_start" => {
                let task_id = needed("taskId")?;
                let task = self.tasks.get(task_id).await.with_context(|| format!("no task {task_id}"))?;
                let cwd = needed("cwd")?;
                let prompt = needed("prompt")?;
                let alias = match text("alias") {
                    Some(alias) => alias.to_owned(),
                    None => self.account_for(cwd),
                };
                let project_mcp = strings(args, "projectMcp");
                if let Some(mac) = text("mac").filter(|mac| !self.is_this_mac(mac)) {
                    if !project_mcp.is_empty() {
                        bail!("`projectMcp` does not reach another Mac yet: there the project's MCP servers stay off");
                    }
                    let (mac_id, entry) = self.mac_named(mac).await?;
                    let (online, seen) = presence(entry.last_seen_at, now_ms());
                    let queue = args.get("queue").and_then(Value::as_bool).unwrap_or(false);
                    if !online && !queue {
                        bail!(
                            "{} is offline: its daemon was last seen {seen}. Nothing was sent. With `queue: true` the start \
                             waits for that Mac and runs when its daemon comes back — an [otto-event] then says how it went; \
                             or start the worker on this Mac.",
                            entry.name
                        );
                    }
                    self.relay_to(&mac_id, Relay {
                        task_id: Some(task_id.to_owned()),
                        cwd: Some(cwd.to_owned()),
                        alias: Some(alias.clone()),
                        worktree: text("worktree").map(str::to_owned),
                        project: task.project.clone(),
                        load: text("load").map(str::to_owned),
                        by: text("by").map(str::to_owned),
                        ..self.envelope(RelayKind::Start, prompt.to_owned())
                    })
                    .await?;
                    let (state, next) = if online {
                        ("relayed, not started yet", "Its daemon starts it now; an [otto-event] says whether its session started (with its id), is stuck at start, or failed.")
                    } else {
                        ("queued: that Mac is offline", "It starts when that Mac's daemon comes back; an [otto-event] says how it went then.")
                    };
                    return Ok(json!({ "state": state, "mac": entry.name, "lastSeen": seen, "alias": alias, "next": next }));
                }
                let project = task.project.clone().unwrap_or_else(|| crate::project::folder(cwd));
                let points = match text("load") {
                    Some(word) => load::points_of(word).filter(|points| *points > 0).context("`load`: light, normal or heavy")?,
                    None => load::NORMAL,
                };
                let by_owner = match text("by") {
                    None | Some("otto") => false,
                    Some("owner") => true,
                    Some(other) => bail!("`by` is owner or otto, not {other}"),
                };
                // An agent in another repo is never a child: the worker stands alone in its own project, and Otto
                // tells the asking agent what it finds.
                let (parent, alone) = match text("parent") {
                    Some(parent) if self.sessions.in_other_repo(parent, cwd).await => (None, Some(parent)),
                    parent => (parent.map(str::to_owned), None),
                };
                let alone = alone.map(|parent| {
                    format!(
                        "not recorded: {parent} works in another repo, so this worker stands alone in its own project. Its \
                         report comes to you as the task's: answer the asking agent with it yourself."
                    )
                });
                let order = Order {
                    id: String::new(),
                    task_id: Some(task_id.to_owned()),
                    alias: alias.clone(),
                    cwd: cwd.to_owned(),
                    prompt: prompt.to_owned(),
                    worktree: text("worktree").map(str::to_owned),
                    project,
                    project_mcp,
                    model: text("model").map(str::to_owned),
                    workflows: args.get("workflows").and_then(Value::as_bool).unwrap_or(false),
                    parent,
                    points,
                    by_owner,
                    queued_at: 0,
                };
                let launched = match self.admit(order).await? {
                    Admitted::Started(launched) => launched,
                    Admitted::Queued(queued) => {
                        let mut answer = json!({
                            "state": "queued",
                            "wait": queued.wait,
                            "startsAtUsed": queued.at,
                            "position": queued.position,
                            "points": points,
                            "used": queued.used,
                            "budget": queued.budget,
                            "alias": alias,
                            "next": "The daemon starts it by itself once it fits, and an [otto-event] names its session; do \
                                     not start it again. Drop it with task_update (done or failed). Only when the owner \
                                     asked for it to run now: worker_start with `by: owner`.",
                        });
                        if let Some(alone) = alone {
                            answer["parent"] = json!(alone);
                        }
                        return Ok(answer);
                    }
                };
                let mut answer = match &launched.session {
                    Some(session) => json!({ "state": "started", "sessionId": session, "pane": launched.pane, "alias": alias }),
                    None => json!({
                        "state": "launched, not reported yet",
                        "sessionId": null,
                        "pane": launched.pane,
                        "alias": alias,
                        "next": "Its session has not reported itself: something holds it at start. An [otto-event] carries its \
                                 screen; answer a start-up menu with worker_keys (by pane), never raw tmux. Another event names \
                                 the session once it reports.",
                    }),
                };
                if !launched.mcp.on.is_empty() || !launched.mcp.off.is_empty() {
                    answer["projectMcp"] = json!({ "on": launched.mcp.on, "off": launched.mcp.off });
                }
                if let Some(alone) = alone {
                    answer["parent"] = json!(alone);
                }
                Ok(answer)
            }
            "worker_send" => {
                let session = needed("sessionId")?;
                let reply = match self.task_of(session).await {
                    Some(task) => self.assistant.turn.lock().await.as_ref().and_then(|turn| turn.quote(&task)).cloned(),
                    None => None,
                };
                let words = super::with_quote(needed("text")?, reply.as_ref());
                let cleared = self.type_into_worker(session, &words).await?;
                if reply.is_some()
                    && let Some(turn) = self.assistant.turn.lock().await.as_mut()
                {
                    turn.quoted();
                }
                let mut answer = json!({ "sent": true });
                if reply.is_some() {
                    answer["quoted"] = json!("the message starts with the quote the owner replied to");
                }
                if let Some(text) = cleared {
                    answer["cleared"] = json!(text);
                    answer["note"] = json!("Its prompt held this text, unsent (a message an Esc gave back, or a draft): it was cleared first.");
                }
                Ok(answer)
            }
            "worker_peek" => {
                let pane = self.worker_pane(text("sessionId"), text("pane")).await?;
                let lines = args.get("lines").and_then(Value::as_u64).map(|lines| lines as usize);
                Ok(json!({ "screen": super::concise::screen_tail(&pane.peek().await?, lines) }))
            }
            "worker_keys" => {
                let keys = strings(args, "keys");
                check_keys(&keys)?;
                let pane = self.worker_pane(text("sessionId"), text("pane")).await?;
                if !pane.press_keys(&keys).await? {
                    bail!("its Claude Code no longer runs in pane {}", pane.pane.id);
                }
                tokio::time::sleep(KEYS_SETTLE).await;
                Ok(json!({ "pressed": keys.len(), "screen": pane.peek().await? }))
            }
            "worker_interrupt" => {
                let session = needed("sessionId")?;
                let interrupted = self.interrupt_session(session).await?;
                let state = if interrupted.idle { "idle at its prompt" } else { "pressed Esc; it has not come back to its prompt yet" };
                let mut answer = json!({ "interrupted": true, "state": state, "screen": interrupted.screen });
                if let Some(text) = interrupted.given_back {
                    answer["givenBack"] = json!(text);
                    answer["note"] = json!("Stopped before any answer: that message came back to its prompt, unsent, and was cleared from there.");
                }
                Ok(answer)
            }
            "worker_history" => {
                let known = self.sessions.get(needed("sessionId")?).await.context("no such session here")?;
                let transcript =
                    self.transcript_of(needed("sessionId")?, &known).await.context("the session has no transcript")?;
                let limit = args.get("limit").and_then(Value::as_u64).map(|limit| limit as usize);
                let page = super::super::history::page(&transcript, text("before"), limit.or(Some(HISTORY_LIMIT)))?;
                let full = args.get("full").and_then(Value::as_bool).unwrap_or(false);
                let text_cap = if full { super::concise::HISTORY_FULL_TEXT } else { super::concise::HISTORY_TEXT };
                Ok(super::concise::history_page(serde_json::from_str(&page)?, text_cap, super::concise::HISTORY_CAP))
            }
            "worker_list" => {
                let mut workers = Vec::new();
                for (id, known) in self.sessions.all().await {
                    let state = self.settled_state(&id, &known).await;
                    workers.push(json!({
                        "sessionId": id,
                        "project": known.live.project,
                        "alias": known.live.alias,
                        "state": state,
                        "title": known.live.title,
                        "lastLine": known.live.last_line,
                        "tmux": known.is_reachable(),
                        "taskId": self.tasks.of_session(&id).await,
                    }));
                }
                let mut answer = json!({ "workers": workers });
                let load = self.load_node().await;
                answer["load"] = json!({ "used": load.used, "budget": load.budget });
                if !load.queue.is_empty() {
                    answer["queued"] = json!(load.queue);
                }
                let launched = self.launches.all().await;
                if !launched.is_empty() {
                    let now = now_ms();
                    answer["launchedNotReported"] = launched
                        .into_iter()
                        .map(|launch| {
                            json!({
                                "pane": launch.pane.id,
                                "taskId": launch.task_id,
                                "project": launch.project,
                                "alias": launch.alias,
                                "since": ago(now - launch.started_at),
                            })
                        })
                        .collect();
                }
                Ok(answer)
            }
            "relay_report" => {
                let (mac_id, _) = self.mac_named(needed("mac")?).await?;
                self.relay_to(&mac_id, Relay {
                    session_id: text("sessionId").map(str::to_owned),
                    task_id: text("taskId").map(str::to_owned),
                    ..self.envelope(RelayKind::Report, needed("text")?.to_owned())
                })
                .await?;
                Ok(json!({ "relayed": true }))
            }
            "history_search" => {
                let limit = args.get("limit").and_then(Value::as_u64).unwrap_or(20) as usize;
                Ok(serde_json::to_value(self.assistant.archive.search(needed("query")?, limit))?)
            }
            "limits" => {
                let limits: Value = self.firebase.get("limits").await?.unwrap_or(json!({}));
                let aliases = crate::accounts::aliases();
                let mut out = serde_json::Map::new();
                for (alias, account) in aliases {
                    let mut limit = limits.get(&account).cloned().unwrap_or(Value::Null);
                    local_times(&mut limit);
                    out.insert(alias, limit);
                }
                Ok(Value::Object(out))
            }
            "agreements" => self.agreements_told().await,
            "agreement_set" => {
                let on = args.get("on").and_then(Value::as_str).unwrap_or_default();
                Ok(json!({ "agreed": self.agree(needed("topic")?, on).await? }))
            }
            "macs" => {
                let macs: Value = self.firebase.get("macs").await?.unwrap_or(json!({}));
                Ok(macs)
            }
            name => bail!("no tool {name}"),
        }
    }

    /// The alias of a worker no hub names one for (`otto mcp --assistant` reads the hub's `account:`, since the
    /// daemon may not read the vault): the assistant's own.
    fn account_for(&self, _cwd: &str) -> String {
        self.assistant.config.as_ref().map(|config| config.alias.clone())
            .unwrap_or_else(|| "personal".to_owned())
    }

    pub(crate) fn is_this_mac(&self, mac: &str) -> bool {
        mac == self.mac.id || mac.eq_ignore_ascii_case(&self.mac.name())
    }

    /// A Mac's id and entry in `/macs`, by its id or its name.
    pub(crate) async fn mac_named(&self, mac: &str) -> Result<(String, crate::protocol::Mac)> {
        let macs: BTreeMap<String, crate::protocol::Mac> = self.firebase.get("macs").await?.unwrap_or_default();
        macs.into_iter()
            .find(|(id, entry)| id == mac || entry.name.eq_ignore_ascii_case(mac))
            .with_context(|| format!("no Mac {mac}; `macs` lists them"))
    }

    /// A worker's pane: by its session, or by the pane of a worker launched and not reported yet.
    async fn worker_pane(&self, session_id: Option<&str>, pane_id: Option<&str>) -> Result<Running> {
        if let Some(session_id) = session_id {
            return self.pane_for(session_id, Use::Screen).await;
        }
        let pane_id = pane_id.context("`sessionId` or `pane` is required")?;
        let pane: Pane = match self.launches.get(pane_id).await {
            Some(launch) => launch.pane,
            None => {
                let known = self.sessions.all().await.into_iter().find_map(|(_, known)| known.pane.filter(|running| running.pane.id == pane_id));
                known.context("no worker in that pane: only a worker's pane is reached, by its session or while it starts")?.pane
            }
        };
        pane.clone().running().await.with_context(|| format!("its Claude Code no longer runs in pane {}", pane.id))
    }

    /// Types into a worker once its turn ended, its prompt box emptied first; the text cleared from it, if any.
    pub(in crate::daemon) async fn type_into_worker(&self, session_id: &str, text: &str) -> Result<Option<String>> {
        let known = self.sessions.get(session_id).await.context("no such session here")?;
        let state = self.settled_state(session_id, &known).await;
        if !state.takes_message() {
            bail!("the worker is busy ({state:?}); it takes a message once its turn ended");
        }
        let pane = self.pane_for(session_id, Use::Prompt).await?;
        let cleared = pane.clear_prompt().await?;
        // Before it is typed: the hook that reports it may come at once.
        self.seen.typed(session_id, text).await;
        if !pane.type_line(text).await? {
            bail!("the session no longer runs in its pane");
        }
        Ok(cleared)
    }

    /// A task's worker was just started here: it is the task's at once, and the task runs — though its first hook may
    /// never come. As a `SessionStart` of it, which that hook, when it does come, repeats.
    pub(crate) async fn worker_launched(&self, task_id: &str, session_id: &str, project: &str, alias: &str) {
        // One that has reported already says more than its launch.
        if self.assistant.is_here() && self.tasks.of_session(session_id).await.is_some() {
            return;
        }
        self.worker_event(task_id, session_id, project, alias, "SessionStart", String::new()).await;
    }

    /// A launched worker exited before its session started: its task shows it failed. Otto is told why by its start.
    pub(crate) async fn worker_never_started(&self, task_id: &str, session_id: &str, project: &str, alias: &str) {
        self.worker_event(task_id, session_id, project, alias, NEVER_STARTED, "exited before its session started".to_owned()).await;
    }

    /// A worker of a task reported: on the assistant's Mac it updates the task and tells Otto; elsewhere it is
    /// relayed there.
    pub(crate) async fn worker_event(&self, task_id: &str, session_id: &str, project: &str, alias: &str, event: &str, detail: String) {
        let state = match event {
            "SessionStart" => LiveState::Idle,
            "Stop" => crate::daemon::live::turn_ended(&detail).0,
            "StopFailure" => LiveState::Failed,
            // The detail is the tool and what it is about to do.
            "PermissionRequest" => crate::daemon::point::waits_as(detail.split_whitespace().next().unwrap_or_default()),
            "UserPromptSubmit" => LiveState::Working,
            "SessionEnd" => LiveState::Idle,
            // The daemon's own, not a hook's: it changes the task alone.
            NEVER_STARTED => LiveState::Failed,
            _ => return,
        };
        let manager = self.manager_of(Some(task_id)).await;
        if !matches!(manager, Ok(Manager::Here)) {
            if let Some(said) = finish_said(event, &detail) {
                log!("{}", finish_line(session_id, task_id, event, &said, "relayed to Otto's Mac"));
            }
            let mac_id = match manager {
                Ok(Manager::There { mac_id, .. }) => mac_id,
                Err(error) => return log!("tasks: {event} of {session_id} not relayed: {error:#}"),
                _ => return log!("tasks: {event} of {session_id} not relayed: Otto runs on no Mac"),
            };
            let relay = Relay {
                session_id: Some(session_id.to_owned()),
                task_id: Some(task_id.to_owned()),
                alias: Some(alias.to_owned()),
                event: Some(event.to_owned()),
                state: Some(state),
                project: Some(project.to_owned()),
                ..self.envelope(RelayKind::Event, detail)
            };
            if let Err(error) = self.relay_to(&mac_id, relay).await {
                log!("tasks: relaying {event} of {session_id}: {error:#}");
            }
            return;
        }
        self.on_worker_event(task_id, session_id, &self.mac.id.clone(), project, alias, event, state, detail).await;
    }

    #[allow(clippy::too_many_arguments)]
    pub(crate) async fn on_worker_event(
        &self,
        task_id: &str,
        session_id: &str,
        mac_id: &str,
        project: &str,
        alias: &str,
        event: &str,
        state: LiveState,
        detail: String,
    ) {
        if self.tasks.get(task_id).await.is_none() {
            log!("tasks: {event} from {session_id} for an unknown task {task_id}");
            return;
        }
        if self.tasks.of_session(session_id).await.is_none() {
            let worker = TaskWorker {
                mac_id: mac_id.to_owned(),
                alias: alias.to_owned(),
                project: project.to_owned(),
                state,
                last_line: None,
                typing: false,
            };
            if let Err(error) = self.link_worker(task_id, session_id, worker).await {
                log!("tasks: linking {session_id}: {error:#}");
            }
        }
        self.worker_state(session_id, state, None).await;
        let short = &session_id[..session_id.len().min(8)];
        let worker = format!("Worker {short} in {project} ({session_id})");
        // Its line among the handled ones: short, with the task, which is what Otto acts on.
        let label = format!("Worker {short} in {project} (task {task_id})");
        let (text, line, kind) = match event {
            "Stop" => match super::report::parse(&detail) {
                Some(report) => return self.worker_reported(task_id, session_id, &worker, &label, report).await,
                None => (
                    format!("{worker} finished its turn. Its last message:\n\n{}", last_part(&detail, LAST_MESSAGE)),
                    None,
                    Kind::Finished { report: None, next: false },
                ),
            },
            "StopFailure" if detail.split_whitespace().next().is_some_and(|error| super::super::outage::TRANSIENT.contains(&error)) => (
                format!(
                    "{worker} failed: {detail} — a network drop or a passing API error: the daemon resumes it \
                     (`continue`) once the network answers, and says so; nothing to do meanwhile."
                ),
                Some(format!("{label}: failed ({}); the daemon resumes it", detail.split_whitespace().next().unwrap_or_default())),
                Kind::Failed { passing: true },
            ),
            "StopFailure" => (format!("{worker} failed: {detail}"), None, Kind::Failed { passing: false }),
            "PermissionRequest" => (format!("{worker} asks the owner on the phone: {detail}"), None, Kind::Asks),
            "SessionEnd" => (format!("{worker} ended."), Some(format!("{label}: its session ended")), Kind::Ended),
            _ => return,
        };
        let shown = super::triage::shown(&kind);
        let urgency = super::triage::urgency(&kind);
        if let Some(said) = finish_said(event, &detail) {
            let outcome = format!("{}; {}", super::triage::heard(urgency), super::triage::seen(shown));
            log!("{}", finish_line(session_id, task_id, event, &said, &outcome));
        }
        // A turn's end stands for the one before it, in what waits for Otto.
        let turn_end = matches!(event, "Stop" | "StopFailure");
        let event = Event { worker: turn_end.then(|| session_id.to_owned()), line, ..Event::new(&text, Some(task_id.to_owned()), urgency) };
        self.event_to_otto(event, shown).await;
    }

    /// A worker's turn ended with a report: Otto gets its few lines, not the message. Done and verified, the daemon
    /// closes the task and tells the owner in a line — as Otto's answer would have — unless Otto set a next step for
    /// it; working, nobody is told: the worker goes on by itself, and Otto gets a line with its next message, the
    /// owner's too. The owner's chat shows a done, a question, a failure (`triage::shown`); the rest stays quiet in
    /// the task's thread. Each decision is logged.
    async fn worker_reported(&self, task_id: &str, session_id: &str, worker: &str, label: &str, report: super::report::Report) {
        let next = self.tasks.next_of(task_id).await;
        let planned = super::triage::part_of_plan(next.is_some(), self.tasks.workbench_of(task_id).await.is_some());
        let mut kind = Kind::Finished { report: Some(report.clone()), next: planned };
        let said = report_said(&report);
        let mut shown = super::triage::shown(&kind);
        let mut text = format!("{worker} finished its turn: {}", report.render());
        let mut line = Some(format!("{label}: {} — {}", report.state.word(), report.summary()));
        let mut done = None;
        if report.state == super::report::State::Done && report.verified() && let Some(step) = &next {
            self.tasks.take_next(task_id).await;
            text.push_str(&format!("\nYour next step for this task, as you set it: {step}"));
            done = Some("its next step goes to Otto");
        }
        if super::triage::urgency(&kind) == super::triage::Urgency::Handled && report.state == super::report::State::Done {
            match self.close_task(task_id, &report).await {
                Ok(title) => {
                    let summary = report.summary();
                    let links: String = report.links().iter().filter(|link| !summary.contains(link.as_str())).map(|link| format!(" {link}")).collect();
                    text = format!("«{title}» done — {summary}{links}. The daemon closed the task and told the owner.");
                    line = None;
                    // The owner has its line, pushed: the event stays in the thread.
                    shown = false;
                    done = Some("task closed, the owner told");
                }
                Err(error) => {
                    log!("tasks: closing {task_id}: {error:#}");
                    // Not closed: Otto does it.
                    kind = Kind::Finished { report: Some(report), next: true };
                    done = Some("the task not closed");
                }
            }
        }
        let urgency = super::triage::urgency(&kind);
        let heard = format!("{}; {}", super::triage::heard(urgency), super::triage::seen(shown));
        let outcome = match done {
            Some(done) => format!("{done}; {heard}"),
            None => heard,
        };
        log!("{}", finish_line(session_id, task_id, "Stop", &said, &outcome));
        let event = Event { worker: Some(session_id.to_owned()), line, ..Event::new(&text, Some(task_id.to_owned()), urgency) };
        self.event_to_otto(event, shown).await;
    }

    /// A task whose worker reported done and verified: `done`, with the report's line as its summary, and that line
    /// with the report's links to the owner in the main chat, pushed and titled with the task — what Otto's answer to
    /// it was. Its title.
    async fn close_task(&self, task_id: &str, report: &super::report::Report) -> Result<String> {
        let summary = report.summary();
        let task = self
            .update_task(task_id, |task| {
                task.state = TaskState::Done;
                task.waiting_on = None;
                task.summary = Some(summary.clone());
            })
            .await?;
        let line = report.owner_line(&task.title);
        let entry = self.assistant.archive.add_about(crate::protocol::ChatRole::Assistant, &line, None, Some(task_id.to_owned())).await?;
        let message = self.chat_message(&entry, super::answer_title(Some(&task.title))).await;
        self.deliver(&message, true).await?;
        Ok(task.title)
    }

    pub(crate) async fn relay_to(&self, mac_id: &str, relay: Relay) -> Result<()> {
        let relay = self.signed_relay(mac_id, relay)?;
        self.firebase.push(&format!("relay/{mac_id}"), &relay).await?;
        Ok(())
    }
}

/// The event of a worker whose Claude Code exited before its session started.
const NEVER_STARTED: &str = "NeverStarted";

/// What a worker's finished turn said, for its log line: its REPORT's state, or that it had none; a failure's error;
/// `None` for an event that finishes no turn.
fn finish_said(event: &str, detail: &str) -> Option<String> {
    match event {
        "Stop" => Some(super::report::parse(detail).as_ref().map_or_else(|| "no REPORT found".to_owned(), report_said)),
        "StopFailure" => Some(format!("failed: {}", last_part(detail, FAILURE_SAID))),
        "SessionEnd" => Some("its session ended".to_owned()),
        _ => None,
    }
}

/// `REPORT done, verified`.
fn report_said(report: &super::report::Report) -> String {
    let verified = if report.verified() { "verified" } else { "not verified" };
    format!("REPORT {}, {verified}", report.state.word())
}

/// A finish decision, as daemon.log keeps it: whose turn, what it said, what came of it.
fn finish_line(session_id: &str, task_id: &str, event: &str, said: &str, outcome: &str) -> String {
    let short = &session_id[..session_id.len().min(8)];
    format!("finish: {short} (task {task_id}) {event}: {said} → {outcome}")
}

/// The end of `text`, at most `limit` characters: where a message's conclusion is.
fn last_part(text: &str, limit: usize) -> String {
    let count = text.chars().count();
    if count <= limit {
        return text.to_owned();
    }
    let start = text.char_indices().nth(count - limit).map_or(0, |(index, _)| index);
    format!("…{}", &text[start..])
}

/// Every `…At`/`resets…` time in `value` (seconds or milliseconds since the epoch) also as the Mac's local time, so
/// Otto does not have to convert it.
fn local_times(value: &mut Value) {
    match value {
        Value::Object(map) => {
            let mut added = Vec::new();
            for (key, field) in map.iter_mut() {
                let timed = key.ends_with("At") || key.to_lowercase().contains("reset");
                match field.as_i64() {
                    Some(number) if timed && number > 1_000_000_000 => {
                        let millis = if number < 100_000_000_000 { number * 1000 } else { number };
                        if let Some(time) = chrono::DateTime::from_timestamp_millis(millis) {
                            let local = time.with_timezone(&chrono::Local).format("%a %d %b %H:%M").to_string();
                            added.push((format!("{key}Local"), Value::String(local)));
                        }
                    }
                    _ => local_times(field),
                }
            }
            for (key, local) in added {
                map.insert(key, local);
            }
        }
        Value::Array(items) => items.iter_mut().for_each(local_times),
        _ => {}
    }
}

/// The strings of the array `key` in `args`.
fn strings(args: &Value, key: &str) -> Vec<String> {
    args.get(key).and_then(Value::as_array).into_iter().flatten().filter_map(Value::as_str).map(str::to_owned).collect()
}

/// `worker_keys` presses keys a menu or a dialog takes, not text: that goes with `worker_send`, once the turn ended.
fn check_keys(keys: &[String]) -> Result<()> {
    if keys.is_empty() || keys.len() > MAX_KEYS {
        bail!("`keys`: 1 to {MAX_KEYS} keys");
    }
    let single = |key: &str| key.len() == 1 && key.chars().all(|char| char.is_ascii_alphanumeric());
    if let Some(key) = keys.iter().find(|key| !KEYS.contains(&key.as_str()) && !single(key)) {
        bail!("no key {key}: one of {}, or a single letter or digit", KEYS.join(", "));
    }
    Ok(())
}

/// Whether a Mac last seen at `last_seen_at` is online at `now`, and when it was seen, in words.
fn presence(last_seen_at: i64, now: i64) -> (bool, String) {
    let local = chrono::DateTime::from_timestamp_millis(last_seen_at)
        .map(|time| time.with_timezone(&chrono::Local).format("%a %d %b %H:%M").to_string())
        .unwrap_or_default();
    (now - last_seen_at <= ONLINE_WITHIN, format!("{} ago ({local})", ago(now - last_seen_at)))
}

/// A span of milliseconds, in words: `40 s`, `12 min`, `5 h`, `3 days`.
fn ago(millis: i64) -> String {
    let seconds = millis.max(0) / 1000;
    match seconds {
        ..60 => format!("{seconds} s"),
        60..3_600 => format!("{} min", seconds / 60),
        3_600..86_400 => format!("{} h", seconds / 3_600),
        _ => format!("{} days", seconds / 86_400),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const MINUTE: i64 = 60 * 1000;

    #[test]
    fn a_task_takes_the_profile_of_the_turn_unless_it_names_one() {
        use super::super::Turn;
        let work = || Some("work".to_owned());
        let owner = Turn::Owner(None, None, work());
        let event = Turn::Event(Some("t1".to_owned()), work());
        // Without `profile`: the chat the owner wrote in, or the event's task's; else personal.
        assert_eq!(task_profile(&json!({ "title": "x" }), Some(&owner)).unwrap(), work());
        assert_eq!(task_profile(&json!({}), Some(&event)).unwrap(), work());
        assert_eq!(task_profile(&json!({}), Some(&Turn::Owner(None, None, None))).unwrap(), None);
        assert_eq!(task_profile(&json!({}), Some(&Turn::Daemon)).unwrap(), None);
        assert_eq!(task_profile(&json!({}), None).unwrap(), None);
        // Named: it wins, and `personal` is none; the legacy `work: true` is `work`.
        assert_eq!(task_profile(&json!({ "profile": "personal" }), Some(&owner)).unwrap(), None);
        assert_eq!(task_profile(&json!({ "profile": "Work" }), None).unwrap(), work());
        assert_eq!(task_profile(&json!({ "work": true }), None).unwrap(), work());
        assert_eq!(task_profile(&json!({ "work": false }), Some(&owner)).unwrap(), work());
        assert!(task_profile(&json!({ "profile": "not a slug" }), None).is_err());
    }

    #[test]
    fn a_mac_seen_within_two_refreshes_is_online() {
        let now = 1_800_000_000_000;
        assert!(presence(now - 4 * MINUTE, now).0);
        assert!(presence(now - 11 * MINUTE, now).0);
        let (online, seen) = presence(now - 5 * 60 * MINUTE, now);
        assert!(!online);
        assert!(seen.starts_with("5 h ago ("), "{seen}");
    }

    #[test]
    fn a_span_is_said_in_its_largest_unit() {
        assert_eq!(ago(40_000), "40 s");
        assert_eq!(ago(12 * MINUTE + 5_000), "12 min");
        assert_eq!(ago(5 * 60 * MINUTE + 59 * MINUTE), "5 h");
        assert_eq!(ago(3 * 24 * 60 * MINUTE), "3 days");
        assert_eq!(ago(-5), "0 s");
    }

    #[test]
    fn every_finish_decision_has_its_line_in_the_log() {
        let done = "Finished.\n\nREPORT\nstate: done\nchanged:\n- the prototype\nverified: a scripted walk, 96 steps";
        assert_eq!(finish_said("Stop", done).as_deref(), Some("REPORT done, verified"));
        assert_eq!(finish_said("Stop", "REPORT\nstate: working\nverified: not verified").as_deref(), Some("REPORT working, not verified"));
        assert_eq!(finish_said("Stop", "All done, the tests pass.").as_deref(), Some("no REPORT found"));
        assert_eq!(finish_said("StopFailure", "overloaded Overloaded").as_deref(), Some("failed: overloaded Overloaded"));
        assert_eq!(finish_said("SessionEnd", "").as_deref(), Some("its session ended"));
        // Not a finished turn: no line.
        for event in ["PermissionRequest", "SessionStart", "UserPromptSubmit"] {
            assert_eq!(finish_said(event, "Bash ls"), None);
        }
        assert_eq!(
            finish_line("1333de53-2f7c-423c-8aa5-d467d6a3350e", "-P6wHTBP57rUi4x5foiK", "Stop", "REPORT done, verified", "task closed, the owner told"),
            "finish: 1333de53 (task -P6wHTBP57rUi4x5foiK) Stop: REPORT done, verified → task closed, the owner told"
        );
    }

    #[test]
    fn worker_keys_takes_a_menu_s_keys_and_no_text() {
        let keys = |keys: &[&str]| keys.iter().map(|key| (*key).to_owned()).collect::<Vec<_>>();
        assert!(check_keys(&keys(&["Down", "Enter"])).is_ok());
        assert!(check_keys(&keys(&["Escape"])).is_ok());
        assert!(check_keys(&keys(&["2"])).is_ok());
        assert!(check_keys(&keys(&["C-c"])).is_ok());
        assert!(check_keys(&keys(&[])).is_err());
        assert!(check_keys(&keys(&["rm -rf ~"])).is_err());
        assert!(check_keys(&keys(&["yes"])).is_err());
        assert!(check_keys(&keys(&["C-z"])).is_err());
        assert!(check_keys(&vec!["Down".to_owned(); MAX_KEYS + 1]).is_err());
    }
}
