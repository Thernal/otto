//! Relays (`docs/protocol` → `/relay`): one Mac's daemon to another's. A computer tells another's Otto what the owner
//! sent from there (`otto send`) and reports its workers' events; that Otto's Mac sends back reports and workers to start. A
//! command the desktop sends for another computer goes there as a `command` and comes back as a `result`.
//!
//! Only daemons (the service account) write `/relay`: the rules give the owner and the phones nothing there. Every relay
//! is signed with its computer's key, and taken only from a computer trusted here (`trust`), once.

use super::Daemon;
use super::assistant::NOTICE_EVENT;
use super::assistant::triage::Kind;
use super::background::Use;
use super::command::{self, Claim};
use super::load::{self, Admitted, Order};
use super::outbox;
use super::state::push_id;
use crate::log::{log, now_ms};
use crate::protocol::{AttachmentKind, LiveState, Relay, RelayKind, RelayedCommand, RelayedResult, ResultState};
use anyhow::{Context, Result, bail};
use serde_json::{Map, Value, json};
use std::collections::HashMap;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::oneshot;
use tokio::time::Instant;

/// Whose Otto something goes to.
#[derive(Debug, PartialEq)]
pub(super) enum Manager {
    /// This computer's.
    Here,
    /// Another computer's, by `/relay`.
    There { mac_id: String, mac: String },
    Nowhere,
}

/// Of `/assistant` as a whole, the computer whose Otto wrote last, `not` aside: its id and name. The node's own fields
/// count as one more entry — all an older daemon writes. A local Otto is no one's but its computer's: never taken.
fn latest_manager(node: &Value, not: &str) -> Option<(String, String)> {
    std::iter::once(node)
        .chain(node.as_object()?.values())
        .filter(|entry| entry.get("local").and_then(Value::as_bool) != Some(true))
        .filter_map(|entry| {
            let mac_id = entry.get("macId")?.as_str().filter(|mac_id| *mac_id != not)?;
            let mac = entry.get("mac").and_then(Value::as_str).unwrap_or(mac_id);
            Some((entry.get("updatedAt").and_then(Value::as_i64).unwrap_or_default(), mac_id, mac))
        })
        .max()
        .map(|(_, mac_id, mac)| (mac_id.to_owned(), mac.to_owned()))
}

/// The waits before each further try at a relay that failed, some 8 minutes in all; then it is dropped.
const AGAIN: [Duration; 8] = {
    const fn s(seconds: u64) -> Duration {
        Duration::from_secs(seconds)
    }
    [s(2), s(4), s(8), s(16), s(32), s(64), s(128), s(256)]
};

/// A start relayed this long ago waited for this Mac.
const QUEUED: i64 = 60 * 1000;
/// A computer unseen for longer is offline: nothing is sent to it.
pub(super) const ONLINE_WITHIN: i64 = 11 * 60 * 1000;
/// How far two computers' clocks may differ: added to a relayed command's life, and how far ahead its `createdAt` may be.
const CLOCKS: i64 = 60 * 1000;
/// The socket commands a `macId` does not send elsewhere by itself: `deviceForget`'s is what it forgets, `agentStart`
/// is relayed as `agent`, and `screenWatch` also listens here (`run_command`).
const NOT_FORWARDED: [&str; 3] = ["deviceForget", "agentStart", "screenWatch"];

/// The relayed commands awaiting their results: by id, the computer asked and where its answer goes.
#[derive(Default)]
pub struct Waiting {
    calls: std::sync::Mutex<HashMap<String, (String, oneshot::Sender<RelayedResult>)>>,
    /// A test's shorter wait.
    most: Option<Duration>,
}

impl Waiting {
    fn calls(&self) -> std::sync::MutexGuard<'_, HashMap<String, (String, oneshot::Sender<RelayedResult>)>> {
        self.calls.lock().unwrap_or_else(std::sync::PoisonError::into_inner)
    }
}

/// Takes its call out of [`Waiting`] when the caller leaves, answered or not.
struct Call<'a>(&'a Waiting, String);

impl Drop for Call<'_> {
    fn drop(&mut self) {
        self.0.calls().remove(&self.1);
    }
}

/// How long a relayed command's result is awaited.
fn patience(name: &str) -> Duration {
    Duration::from_secs(match name {
        // The desktop repeats it every 10 seconds.
        "screenWatch" => 8,
        "netbirdLogin" => 150,
        // The old agent writes its handover first (2 min), then the new one starts.
        "switchAlias" => 210,
        "newSession" | "agentClear" | "agentClose" | "tts" | "runAction" | "addTodo" => 90,
        _ => 30,
    })
}

/// Listens to this Mac's `/relay` and takes every relay written there — at the daemon's start, those written while it
/// was away.
pub async fn listen(daemon: Arc<Daemon>) {
    let mut events = daemon.firebase.listen(&format!("relay/{}", daemon.mac.id));
    while let Some(event) = events.recv().await {
        let ids: Vec<String> = match event.path().trim_start_matches('/').split('/').next() {
            Some("") | None => event.data().as_object().map(|all| all.keys().cloned().collect()).unwrap_or_default(),
            Some(_) if event.data().is_null() => Vec::new(),
            Some(id) => vec![id.to_owned()],
        };
        for id in ids {
            let daemon = daemon.clone();
            tokio::spawn(async move { daemon.take_relay_until_done(&id, &AGAIN).await });
        }
    }
}

impl Daemon {
    /// `take_relay`, tried again after each of `waits` while it fails; after the last try the relay is dropped.
    async fn take_relay_until_done(self: &Arc<Self>, id: &str, waits: &[Duration]) {
        // One run of tries at a time: a reconnected stream brings the relay again.
        let trying = format!("retrying:{id}");
        if self.taken.claim(&trying).await != Claim::New {
            return;
        }
        let mut waits = waits.iter();
        loop {
            let wait = waits.next();
            let Err(error) = self.take_relay(id, wait.is_none()).await else { break };
            log!("relay: {id}: {error:#}");
            let Some(wait) = wait else {
                log!("relay: {id}: given up");
                self.taken.keep(&format!("{}{id}", command::RELAYED)).await;
                if let Err(error) = self.firebase.delete(&format!("relay/{}/{id}", self.mac.id)).await {
                    log!("relay: {id}: {error:#}");
                }
                break;
            };
            tokio::time::sleep(*wait).await;
        }
        self.taken.release(&trying).await;
    }

    /// One try at the relay `id`: it is deleted once handled, and handled once (its id is remembered). One that
    /// fails stays, for the next try; on the `last` one, words for an Otto that is not running are kept in its chat.
    pub(super) async fn take_relay(self: &Arc<Self>, id: &str, last: bool) -> Result<()> {
        let path = format!("relay/{}/{id}", self.mac.id);
        let once = format!("{}{id}", command::RELAYED);
        match self.taken.claim(&once).await {
            Claim::New => {}
            Claim::Held => return Ok(()),
            // Left by a delete that failed.
            Claim::Taken => return self.firebase.delete(&path).await,
        }
        match self.handle_relay(id, &path, &once, last).await {
            Ok(true) => {
                self.taken.keep(&once).await;
                self.firebase.delete(&path).await
            }
            // Nothing there.
            Ok(false) => {
                self.taken.release(&once).await;
                Ok(())
            }
            Err(error) => {
                self.taken.release(&once).await;
                Err(error)
            }
        }
    }

    /// What the relay at `path` asks, done; `false` when there is none.
    async fn handle_relay(self: &Arc<Self>, id: &str, path: &str, once: &str, last: bool) -> Result<bool> {
        let Some(node) = self.firebase.get::<Value>(path).await? else { return Ok(false) };
        // A newer Otto's kind would stay here for ever.
        if let Some(kind) = node.get("kind").filter(|kind| serde_json::from_value::<RelayKind>((*kind).clone()).is_err()) {
            log!("relay: {id}: this Otto knows no kind {kind}, deleted");
            return Ok(true);
        }
        let relay: Relay = serde_json::from_value(node)?;
        if let Some(reason) = self.refuse_relay(&relay).await? {
            log!("relay: {id}: {:?} from {} refused: {reason}", relay.kind, relay.from_mac);
            if relay.kind == RelayKind::Command
                && let Err(error) = self.refuse_relayed(&relay, reason).await
            {
                log!("relay: {id}: its sender is not told: {error:#}");
            }
            return Ok(true);
        }
        // Its own id, which it is signed with: the same relay written again under another key is not taken again. A
        // command and a result have theirs.
        let signed = format!("{}{}:{}", command::SIGNED, relay.from_mac_id, relay.id.as_deref().unwrap_or_default());
        if matches!(relay.kind, RelayKind::Command | RelayKind::Result) {
            return self.do_relay(relay, path, once, None, last).await;
        }
        if self.taken.claim(&signed).await != Claim::New {
            log!("relay: {id}: taken already, deleted");
            return Ok(true);
        }
        let done = self.do_relay(relay, path, once, Some(&signed), last).await;
        match &done {
            Ok(_) => self.taken.keep(&signed).await,
            Err(_) => self.taken.release(&signed).await,
        }
        done
    }

    /// A relay this computer takes, done. `once` and `signed` are what it is remembered by.
    async fn do_relay(self: &Arc<Self>, relay: Relay, path: &str, once: &str, signed: Option<&str>, last: bool) -> Result<bool> {
        // What starts or makes something is never done twice, so it goes before it is done, whatever comes of it; a
        // result's caller waits in memory, and gets it once.
        if matches!(relay.kind, RelayKind::Start | RelayKind::Agent | RelayKind::Action | RelayKind::Result) {
            self.taken.keep(once).await;
            if let Some(signed) = signed {
                self.taken.keep(signed).await;
            }
            self.firebase.delete(path).await?;
        }
        // A watched screen sends a command every 10 seconds.
        if !matches!(relay.kind, RelayKind::Command | RelayKind::Result) {
            log!("relay: {:?} from {}", relay.kind, relay.from_mac);
        }
        match relay.kind {
            RelayKind::Tell => {
                let mut text = relay.text.clone();
                for attachment in &relay.attachments {
                    text.push_str(&describe(attachment, Some(&relay.from_mac)));
                }
                // A local Otto takes no other computer's words: they go on to the home Otto, as from here.
                if self.assistant.is_local() {
                    return self.pass_on_tell(&relay).await.map(|()| true);
                }
                // Tried before the words are put in the chat, so a retry does not put them there twice.
                if !last && self.assistant.is_here() && !self.assistant.accepts().await {
                    bail!("Otto's session is not running yet");
                }
                self.tell(&text, relay.task_id.clone(), &relay.from_mac, relay.session_id.as_deref(), None, None).await?;
            }
            RelayKind::Report => self.receive_report(&relay).await?,
            RelayKind::Start => self.start_relayed(&relay).await?,
            RelayKind::Agent => self.open_relayed(&relay).await,
            RelayKind::Command => self.run_relayed(&relay, Some(path)).await?,
            RelayKind::Result => self.receive_result(&relay)?,
            // Another Mac's daemon to Otto — what became of a start, an outage, a worker gone silent: its text is the event.
            RelayKind::Event if relay.event.as_deref() == Some(NOTICE_EVENT) => {
                if let (Some(task), Some(action)) = (&relay.task_id, &relay.action_id) {
                    self.task_card(task, action, false).await;
                }
                self.tell_event(&relay.text, relay.task_id.clone(), Kind::Unknown).await;
            }
            RelayKind::Action => self.make_relayed_action(&relay).await,
            RelayKind::File => self.take_relayed_file(&relay).await?,
            RelayKind::Event => {
                let (Some(task_id), Some(session_id)) = (&relay.task_id, &relay.session_id) else { return Ok(true) };
                self.on_worker_event(
                    task_id,
                    session_id,
                    &relay.from_mac_id,
                    relay.project.as_deref().unwrap_or_default(),
                    relay.alias.as_deref().unwrap_or_default(),
                    relay.event.as_deref().unwrap_or_default(),
                    relay.state.unwrap_or(LiveState::Idle),
                    relay.text,
                )
                .await;
            }
        }
        Ok(true)
    }

    /// A socket `command`: run here, or on the computer its `macId` names.
    pub(super) async fn socket_command(self: &Arc<Self>, name: &str, mut args: Map<String, Value>) -> Result<Option<String>> {
        let named = args.get("macId").and_then(Value::as_str).filter(|mac| !mac.is_empty() && !self.is_this_mac(mac)).map(str::to_owned);
        let on = named.as_ref().map(|_| self.mac.name());
        attach_to_text(name, &mut args, on.as_deref())?;
        match named {
            Some(mac) if !NOT_FORWARDED.contains(&name) => {
                args.remove("macId");
                self.relay_command(&mac, name, args).await
            }
            _ => self.run_command(name, &args, None).await,
        }
    }

    /// Runs the command on the computer `mac` (its id or name) through `/relay` and waits for its result: what it
    /// printed. Nothing is queued for a computer that is offline, and one that does not answer in time gets the
    /// command withdrawn.
    pub(super) async fn relay_command(&self, mac: &str, name: &str, args: Map<String, Value>) -> Result<Option<String>> {
        let (mac_id, entry) = self.mac_named(mac).await.context("nothing was sent")?;
        if now_ms() - entry.last_seen_at > ONLINE_WITHIN {
            bail!("{} is offline: nothing was sent", entry.name);
        }
        self.adopt_trust().await?;
        if self.trust.computer(&mac_id).is_none() {
            bail!("nothing was sent: this computer does not trust {}, so it would not take its answer (`otto trust`)", entry.name);
        }
        let wait = self.relayed.most.unwrap_or_else(|| patience(name));
        let now = now_ms();
        let id = push_id();
        let life = (patience(name).as_millis() as i64 + CLOCKS).min(command::LONGEST);
        let asked = RelayedCommand { id: id.clone(), name: name.to_owned(), args, expires_at: now + life };
        let relay = Relay { created_at: now, ..self.envelope(RelayKind::Command, serde_json::to_string(&asked)?) };
        let relay = self.signed_relay(&mac_id, relay)?;
        let (sender, answer) = oneshot::channel();
        self.relayed.calls().insert(id.clone(), (mac_id.clone(), sender));
        let _call = Call(&self.relayed, id);
        let deadline = Instant::now() + wait;
        let unsent = "the command needs the network, and was not sent";
        let sent = tokio::time::timeout_at(deadline, self.firebase.push(&format!("relay/{mac_id}"), &relay)).await;
        let key = sent.context(unsent)?.context(unsent)?;
        let Ok(Ok(result)) = tokio::time::timeout_at(deadline, answer).await else {
            if let Err(error) = self.firebase.delete(&format!("relay/{mac_id}/{key}")).await {
                log!("relay: withdrawing {name} from {}: {error:#}", entry.name);
            }
            bail!(
                "{} did not answer {name} in {} s: it may be asleep, still at it, or running an older Otto",
                entry.name,
                wait.as_secs()
            );
        };
        match result.state {
            ResultState::Done => Ok(result.output),
            ResultState::Rejected => bail!("{} refused it: {}", entry.name, result.error.unwrap_or_default()),
            _ => bail!("{}", result.error.unwrap_or_else(|| format!("{name} failed on {}", entry.name))),
        }
    }

    /// A command another computer's desktop sent for this one: run once, as the local socket's, and answered. Its
    /// screen watch is a remote one: the frames go to Firebase. Its `entry` in `/relay` goes once it is taken.
    async fn run_relayed(self: &Arc<Self>, relay: &Relay, entry: Option<&str>) -> Result<()> {
        let asked: RelayedCommand = serde_json::from_str(&relay.text).context("the relayed command")?;
        let from = relay.from_mac_id.as_str();
        // The answer's path is made of it.
        if from == self.mac.id || from.is_empty() || from.contains(['/', '.', '#', '$', '[', ']', '?']) {
            bail!("a command from {from:?}, which is no other computer");
        }
        let once = format!("relay:{from}:{}", asked.id);
        if self.taken.claim(&once).await != Claim::New {
            return Ok(());
        }
        self.taken.keep(&once).await;
        if let Some(entry) = entry
            && let Err(error) = self.firebase.delete(entry).await
        {
            log!("relay: {error:#}");
        }
        let now = now_ms();
        let refused = if asked.expires_at.saturating_sub(relay.created_at) > command::LONGEST {
            Some("it expires more than 5 minutes after it was sent")
        } else if relay.created_at > now + CLOCKS {
            Some("it says it was sent in the future: check the computers' clocks")
        } else if asked.expires_at < now {
            Some("expired")
        } else {
            None
        };
        let (state, output, error) = match refused {
            Some(reason) => (ResultState::Rejected, None, Some(reason.to_owned())),
            None => {
                let mut args = asked.args;
                if asked.name == "screenWatch" {
                    args.insert("via".to_owned(), "phone".into());
                } else {
                    log!("relay: {} from {}", asked.name, relay.from_mac);
                }
                // Whose desktop answers, never what the sender says of itself in the args.
                args.insert("fromMacId".to_owned(), from.into());
                let ran = match self.refuse_local(&asked.name, &args).await {
                    Ok(()) => self.run_command(&asked.name, &args, None).await,
                    Err(error) => Err(error),
                };
                match ran {
                    Ok(output) => (ResultState::Done, output, None),
                    Err(error) => (ResultState::Failed, None, Some(crate::log::redact(&format!("{error:#}")).into_owned())),
                }
            }
        };
        if let Some(reason) = &error {
            log!("relay: {} from {}: {reason}", asked.name, relay.from_mac);
        }
        self.answer_relayed(from, &RelayedResult { id: asked.id, state, output, error }).await
    }

    /// Tells the computer that sent a command why it is not run here, when it is one of the owner's at all.
    async fn refuse_relayed(&self, relay: &Relay, reason: String) -> Result<()> {
        let from = relay.from_mac_id.as_str();
        let is_path = from.is_empty() || from.contains(['/', '.', '#', '$', '[', ']', '?']);
        let Ok(asked) = serde_json::from_str::<RelayedCommand>(&relay.text) else { return Ok(()) };
        if is_path || from == self.mac.id || self.firebase.get::<Value>(&format!("macs/{from}/name")).await?.is_none() {
            return Ok(());
        }
        let result = RelayedResult { id: asked.id, state: ResultState::Rejected, output: None, error: Some(reason) };
        self.answer_relayed(from, &result).await
    }

    async fn answer_relayed(&self, from: &str, result: &RelayedResult) -> Result<()> {
        let answer = self.signed_relay(from, self.envelope(RelayKind::Result, serde_json::to_string(result)?))?;
        // Kept until the database takes it (`outbox`), under one id however often it is tried.
        let path = format!("relay/{from}/{}", push_id());
        self.write_later(path, serde_json::to_value(answer)?, outbox::RELAY_KEPT).await;
        Ok(())
    }

    /// The answer to a command sent from here, to whoever waits for it.
    fn receive_result(&self, relay: &Relay) -> Result<()> {
        let result: RelayedResult = serde_json::from_str(&relay.text).context("the relayed result")?;
        let mut calls = self.relayed.calls();
        if calls.get(&result.id).is_some_and(|(mac_id, _)| *mac_id == relay.from_mac_id)
            && let Some((_, sender)) = calls.remove(&result.id)
        {
            let _ = sender.send(result);
        } else {
            log!("relay: a result from {} nobody waits for", relay.from_mac);
        }
        Ok(())
    }

    /// A relay of `kind` from this computer, saying `text` and nothing else.
    pub(super) fn envelope(&self, kind: RelayKind, text: String) -> Relay {
        Relay {
            kind,
            from_mac_id: self.mac.id.clone(),
            from_mac: self.mac.name(),
            text,
            session_id: None,
            task_id: None,
            attachments: Vec::new(),
            cwd: None,
            alias: None,
            worktree: None,
            event: None,
            state: None,
            project: None,
            action_id: None,
            file: None,
            load: None,
            by: None,
            id: None,
            to_mac_id: None,
            created_at: now_ms(),
            signature: None,
        }
    }

    /// A worker Otto's Mac asked for — maybe while this Mac was off, the relay waiting for its daemon. Otto hears what
    /// became of it: its session, or why it did not start; a start held at its menus tells Otto itself.
    async fn start_relayed(self: &Arc<Self>, relay: &Relay) -> Result<()> {
        let task_id = relay.task_id.as_deref().context("a start with no task")?;
        let cwd = relay.cwd.as_deref().context("a start with no folder")?;
        let project = relay.project.clone().unwrap_or_else(|| crate::project::folder(cwd));
        let order = Order {
            task_id: Some(task_id.to_owned()),
            alias: relay.alias.clone().unwrap_or_else(|| "personal".to_owned()),
            cwd: cwd.to_owned(),
            prompt: relay.text.clone(),
            worktree: relay.worktree.clone(),
            project: project.clone(),
            // The relay carries no model: the defaults.
            points: relay.load.as_deref().and_then(load::points_of).unwrap_or(load::NORMAL),
            by_owner: relay.by.as_deref() == Some("owner"),
            ..Order::default()
        };
        let waited = now_ms() - relay.created_at;
        let queued = if waited > QUEUED { format!(", asked for {} ago while this Mac was away", minutes(waited)) } else { String::new() };
        let (text, kind) = match self.admit(order).await {
            Ok(Admitted::Started(launched)) => match launched.session {
                Some(session) => (format!("Worker for {project} started on {}{queued}: session {session}.", self.mac.name()), Kind::Started),
                None => return Ok(()),
            },
            Ok(Admitted::Queued(held)) => (
                format!(
                    "Worker for {project} is queued on {}{queued}, waiting for its {}: it starts there by itself.",
                    self.mac.name(),
                    json!(held.wait).as_str().unwrap_or("budget")
                ),
                Kind::Started,
            ),
            Err(error) => (format!("Worker for {project} could not start on {}{queued}: {error:#}", self.mac.name()), Kind::Stuck),
        };
        self.notice(Some(task_id.to_owned()), text, kind).await;
        Ok(())
    }

    /// A report from Otto: kept in `~/.config/otto/inbox/` for `otto inbox`, and typed into the session it names
    /// when that session is here, idle, in tmux.
    async fn receive_report(&self, relay: &Relay) -> Result<()> {
        let directory = crate::paths::config_dir().join("inbox");
        std::fs::create_dir_all(&directory)?;
        let stamp = chrono::Local::now().format("%Y-%m-%d-%H%M%S");
        let file = directory.join(format!("{stamp}.md"));
        let mut text = format!("# From Otto ({}, {})\n\n{}\n", relay.from_mac, chrono::Local::now().format("%Y-%m-%d %H:%M"), relay.text);
        for attachment in &relay.attachments {
            text.push_str(&describe(attachment, Some(&relay.from_mac)));
        }
        std::fs::write(&file, &text)?;
        if let Some(session_id) = &relay.session_id
            && let Some(known) = self.sessions.get(session_id).await
            && matches!(self.settled_state(session_id, &known).await, LiveState::Idle | LiveState::Done)
            && let Ok(pane) = self.pane_for(session_id, Use::Prompt).await
        {
            let line = format!("Otto reports (also in {}):\n\n{}", file.display(), relay.text);
            if pane.type_line(&line).await.unwrap_or(false) {
                log!("relay: the report typed into {session_id}");
            }
        }
        Ok(())
    }

    /// Whose Otto what concerns `task_id` goes to: the one that keeps the task (`/tasks/{taskId}/macId`) — a worker
    /// here may be another computer's — else this computer's, else the one that wrote `/assistant` last. A local Otto
    /// here takes only its own tasks: the rest goes on as from a computer with no Otto, to the home one.
    pub(super) async fn manager_of(&self, task_id: Option<&str>) -> Result<Manager> {
        let local = self.assistant.is_local();
        let here = self.assistant.is_here() && !local;
        // The id is made part of a path.
        let task_id = task_id.filter(|id| !id.is_empty() && !id.contains(['/', '.', '#', '$', '[', ']', '?']));
        if let Some(id) = task_id
            && local
            && self.tasks.get(id).await.is_some()
        {
            return Ok(Manager::Here);
        }
        if here {
            match task_id {
                Some(id) if self.tasks.get(id).await.is_none() => {}
                _ => return Ok(Manager::Here),
            }
        }
        if let Some(id) = task_id {
            match self.firebase.get::<String>(&format!("tasks/{id}/macId")).await {
                Ok(Some(mac_id)) if mac_id != self.mac.id => {
                    let name = self.firebase.get::<String>(&format!("macs/{mac_id}/name")).await.ok().flatten();
                    return Ok(Manager::There { mac: name.unwrap_or_else(|| mac_id.clone()), mac_id });
                }
                Ok(_) => {}
                // With an Otto here, a task that cannot be asked about is taken as this one's.
                Err(error) if !here => return Err(error),
                Err(error) => log!("relay: whose task {id} is: {error:#}"),
            }
        }
        if here {
            return Ok(Manager::Here);
        }
        let node = self.firebase.get::<Value>("assistant").await?;
        Ok(match node.and_then(|node| latest_manager(&node, &self.mac.id)) {
            Some((mac_id, mac)) => Manager::There { mac_id, mac },
            None => Manager::Nowhere,
        })
    }

    /// Words another computer relayed to this one's local Otto (a daemon from before local Ottos took it for the
    /// home one): relayed on to the home Otto as they came, the sender's name, session and files kept.
    async fn pass_on_tell(&self, relay: &Relay) -> Result<()> {
        let Manager::There { mac_id, mac } = self.manager_of(None).await? else {
            bail!("no home Otto to pass the words on to");
        };
        log!("relay: words from {} for Otto, passed on to {mac}", relay.from_mac);
        self.relay_to(&mac_id, relay.clone()).await
    }

    /// `otto send` to the Otto of another computer, `mac_id`, named `mac`.
    pub(super) async fn send_to_assistant(
        &self,
        (mac_id, mac): (String, String),
        text: String,
        task_id: Option<String>,
        session_id: Option<String>,
        attachments: Vec<crate::protocol::Attachment>,
    ) -> Result<String> {
        let relay = Relay { session_id, task_id, attachments, ..self.envelope(RelayKind::Tell, text) };
        self.relay_to(&mac_id, relay).await?;
        Ok(format!("sent to Otto on {mac}"))
    }
}

/// The desktop's files for an agent (`send`'s `attachments`, what `upload` answered) put into its `text` as the lines
/// a message carries; `on` names this computer when the agent runs on another, which cannot read them.
fn attach_to_text(name: &str, args: &mut Map<String, Value>, on: Option<&str>) -> Result<()> {
    let Some(files) = args.remove("attachments") else { return Ok(()) };
    if name != "send" {
        bail!("only send takes attachments");
    }
    let files: Vec<crate::protocol::Attachment> = serde_json::from_value(files).context("`attachments`: what `upload` answered")?;
    let mut words = args.get("text").and_then(Value::as_str).unwrap_or_default().to_owned();
    for file in &files {
        words.push_str(&describe(file, on));
    }
    args.insert("text".to_owned(), Value::from(words.trim_start().to_owned()));
    Ok(())
}

/// An attachment, as the text Otto or the inbox reads; a stored file's path with the Mac it is on, when that is
/// another (`on`).
pub(super) fn describe(attachment: &crate::protocol::Attachment, on: Option<&str>) -> String {
    match attachment.kind {
        AttachmentKind::File => {
            let path = attachment.path.as_deref().unwrap_or("?");
            match on {
                Some(mac) => format!("\n\n[attached file {}: {path}, on the Mac {mac}]", attachment.name),
                None => format!("\n\n[attached file {}: {path}]", attachment.name),
            }
        }
        AttachmentKind::Apk => format!(
            "\n\n[attached APK {}: package {}, App Distribution release {} — `otto apk install <release>` puts it on a leased device]",
            attachment.name,
            attachment.package_name.as_deref().unwrap_or("?"),
            attachment.release.as_deref().unwrap_or("?"),
        ),
        AttachmentKind::Text => format!(
            "\n\n[attached {}]\n```\n{}\n```",
            attachment.name,
            attachment.data.as_deref().unwrap_or_default()
        ),
    }
}

/// Milliseconds as minutes, or hours past two of them.
fn minutes(millis: i64) -> String {
    let minutes = millis / 60_000;
    if minutes < 120 { format!("{minutes} min") } else { format!("{} h", minutes / 60) }
}

#[cfg(test)]
pub(in crate::daemon) mod tests {
    use super::*;
    use crate::daemon::agent::tests::{repo, rig_with};
    use crate::firebase::testing::Fake;

    /// `/macs` entries for these computers, seen now.
    pub(in crate::daemon) fn online(database: &Fake, ids: &[&str]) {
        for id in ids {
            let now = now_ms();
            database.set(&format!("macs/{id}"), json!({ "name": format!("Mac {id}"), "aliases": {}, "startedAt": now, "lastSeenAt": now, "keys": crate::daemon::seal::testing::public(id) }));
        }
    }

    /// Hands each daemon what is written to its relay, as its listener would (the fake database streams no changes),
    /// until aborted.
    pub(in crate::daemon) fn carry(database: Arc<Fake>, daemons: Vec<Arc<Daemon>>) -> tokio::task::JoinHandle<()> {
        tokio::spawn(async move {
            loop {
                for daemon in &daemons {
                    let waiting = database.at(&format!("relay/{}", daemon.mac.id));
                    for id in waiting.as_object().into_iter().flatten().map(|(id, _)| id.clone()) {
                        let daemon = daemon.clone();
                        tokio::spawn(async move { daemon.take_relay(&id, false).await });
                    }
                }
                tokio::time::sleep(Duration::from_millis(20)).await;
            }
        })
    }

    fn args(value: Value) -> Map<String, Value> {
        value.as_object().cloned().unwrap_or_default()
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn agent_keys_for_another_computer_are_relayed_and_their_result_returned() {
        let (firebase, database) = Fake::start(json!({})).await;
        let database = Arc::new(database);
        let desk = Daemon::for_test(firebase.clone(), "m2");
        let Some(rig) = rig_with("relay-keys", firebase) else { return };
        online(&database, &["m1", "m2"]);
        let folder = rig.directory.join("repo");
        repo(&folder);
        let (id, _) = rig.agent(&folder).await;
        let carrying = carry(database.clone(), vec![desk.clone(), rig.daemon.clone()]);

        // By the id or the name.
        for mac in ["m1", "Mac m1"] {
            let sent = desk.socket_command("agentKeys", args(json!({ "sessionId": id, "keys": "Down", "macId": mac }))).await;
            assert_eq!(sent.unwrap(), None);
        }
        // What it printed, and why it failed.
        let history = desk.socket_command("macStatus", args(json!({ "macId": "m1" }))).await.unwrap();
        assert!(history.is_some_and(|output| !output.is_empty()));
        let error = desk.socket_command("agentKeys", args(json!({ "sessionId": "nobody", "keys": "Down", "macId": "m1" }))).await;
        assert!(format!("{:#}", error.unwrap_err()).contains("does not know this session"));
        // What needs a phone's signature is still refused there.
        let error = desk.socket_command("deviceAdd", args(json!({ "macId": "m1", "deviceId": "d", "publicKey": "k", "name": "n", "platform": "desktop" }))).await;
        assert!(format!("{:#}", error.unwrap_err()).contains("paired phone"));
        carrying.abort();
        assert!(database.at("relay/m1").is_null() && database.at("relay/m2").is_null());
    }

    #[test]
    fn the_desktops_files_for_an_agent_are_lines_after_the_words_naming_the_computer_when_it_is_another() {
        let file = json!({ "name": "crash.log", "kind": "file", "path": "/Users/me/.cache/otto-work/attachments/2026-11-26/crash.log" });
        let mut sent = args(json!({ "sessionId": "s", "text": "Look at this", "attachments": [file] }));
        attach_to_text("send", &mut sent, None).unwrap();
        assert_eq!(sent["text"], "Look at this\n\n[attached file crash.log: /Users/me/.cache/otto-work/attachments/2026-11-26/crash.log]");
        assert!(!sent.contains_key("attachments"));
        let mut relayed = args(json!({ "sessionId": "s", "attachments": [file] }));
        attach_to_text("send", &mut relayed, Some("Amber Otter")).unwrap();
        assert_eq!(
            relayed["text"],
            "[attached file crash.log: /Users/me/.cache/otto-work/attachments/2026-11-26/crash.log, on the Mac Amber Otter]"
        );
        let mut plain = args(json!({ "sessionId": "s", "text": "hi" }));
        attach_to_text("send", &mut plain, None).unwrap();
        assert_eq!(plain["text"], "hi");
        assert!(attach_to_text("agentType", &mut args(json!({ "attachments": [] })), None).is_err());
        assert!(attach_to_text("send", &mut args(json!({ "attachments": "a.log" })), None).is_err());
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn an_agent_takes_the_desktops_files_with_the_words() {
        let (firebase, _database) = Fake::start(json!({})).await;
        let Some(rig) = rig_with("send-files", firebase) else { return };
        let folder = rig.directory.join("repo");
        repo(&folder);
        let (id, known) = rig.agent(&folder).await;
        let file = json!({ "name": "crash.log", "kind": "file", "path": "/tmp/crash.log" });
        let sent = rig.daemon.socket_command("send", args(json!({ "sessionId": id, "text": "Look at this", "attachments": [file] }))).await;
        assert_eq!(sent.unwrap(), None);
        let typed = rig.typed(&known, "crash.log]\r").await;
        assert!(typed.contains("Look at this") && typed.contains("[attached file crash.log: /tmp/crash.log]"), "{typed:?}");
    }

    #[tokio::test]
    async fn a_relay_of_an_unknown_kind_is_removed() {
        let (firebase, database) = Fake::start(json!({ "relay": { "m1": { "r1": { "kind": "teleport", "createdAt": 1 } } } })).await;
        let daemon = Daemon::for_test(firebase, "m1");
        daemon.take_relay("r1", false).await.unwrap();
        assert!(database.at("relay/m1/r1").is_null());
    }

    #[tokio::test]
    async fn a_relay_that_fails_stays_is_tried_again_and_dropped_after_the_last_try() {
        let (firebase, database) = Fake::start(json!({})).await;
        let daemon = Daemon::for_test(firebase.clone(), "m1");
        let asked = RelayedCommand { id: "c".to_owned(), name: "bogus".to_owned(), args: Map::new(), expires_at: now_ms() + 60_000 };
        let sender = Daemon::for_test(firebase, "m2");
        let relay = sender.envelope(RelayKind::Command, serde_json::to_string(&asked).unwrap());
        let relay = sender.signed_relay("m1", relay).unwrap();
        database.set("relay/m1/r1", serde_json::to_value(&relay).unwrap());
        online(&database, &["m2"]);
        daemon.adopt_trust().await.unwrap();
        // The result cannot be written: the command is taken all the same, and the result waits.
        database.refuse_path("relay/m2");
        daemon.take_relay_until_done("r1", &[Duration::from_millis(10)]).await;
        assert!(database.at("relay/m1/r1").is_null() && database.at("relay/m2").is_null());
        database.accept_paths();
        assert!(daemon.flush_results().await);
        assert_eq!(database.at("relay/m2").as_object().map(Map::len), Some(1));
        // Written again, the same entry or the same command under another one, it does not run again.
        database.set("relay/m2", Value::Null);
        for id in ["r1", "r2"] {
            database.set(&format!("relay/m1/{id}"), serde_json::to_value(&relay).unwrap());
            daemon.take_relay(id, false).await.unwrap();
            assert!(database.at(&format!("relay/m1/{id}")).is_null());
        }
        assert!(database.at("relay/m2").is_null(), "run once");
        // One that never works goes after its last try.
        database.set("relay/m1/r3", json!({ "kind": "command", "createdAt": 1 }));
        daemon.take_relay_until_done("r3", &[Duration::from_millis(10), Duration::from_millis(10)]).await;
        assert!(database.at("relay/m1/r3").is_null());
    }

    #[tokio::test]
    async fn a_relayed_command_is_held_to_a_known_sender_a_short_life_and_one_run() {
        let (firebase, database) = Fake::start(json!({})).await;
        let target = Daemon::for_test(firebase.clone(), "m1");
        online(&database, &["m2"]);
        let relay = |from: &str, id: &str, created_at: i64, expires_at: i64| {
            let asked = RelayedCommand { id: id.to_owned(), name: "bogus".to_owned(), args: Map::new(), expires_at };
            let from = Daemon::for_test(firebase.clone(), from);
            Relay { created_at, ..from.envelope(RelayKind::Command, serde_json::to_string(&asked).unwrap()) }
        };
        let answers = || -> Vec<RelayedResult> {
            let waiting = database.at("relay/m2");
            let answers = waiting.as_object().into_iter().flatten();
            let answers = answers.map(|(_, relay)| serde_json::from_str(relay["text"].as_str().unwrap()).unwrap()).collect();
            database.set("relay/m2", Value::Null);
            answers
        };
        let now = now_ms();
        for (created_at, expires_at, why) in [
            (now - 100_000, now - 1, "expired"),
            (now, now + command::LONGEST + 1, "more than 5 minutes"),
            (now + 2 * CLOCKS, now + 3 * CLOCKS, "in the future"),
        ] {
            target.run_relayed(&relay("m2", why, created_at, expires_at), None).await.unwrap();
            let answer = answers().remove(0);
            assert_eq!(answer.state, ResultState::Rejected);
            assert!(answer.error.unwrap().contains(why), "{why}");
        }
        target.run_relayed(&relay("m2", "once", now, now + 60_000), None).await.unwrap();
        assert_eq!(answers()[0].state, ResultState::Failed);
        target.run_relayed(&relay("m2", "once", now, now + 60_000), None).await.unwrap();
        assert!(answers().is_empty(), "run once");
        for stranger in ["m1", "a/b"] {
            assert!(target.run_relayed(&relay(stranger, "other", now, now + 60_000), None).await.is_err(), "{stranger}");
        }
    }

    #[tokio::test]
    async fn a_relay_is_taken_from_a_trusted_computer_alone_signed_for_this_one_and_once() {
        let (firebase, database) = Fake::start(json!({})).await;
        let target = Daemon::for_test(firebase.clone(), "m1");
        let sender = Daemon::for_test(firebase.clone(), "m2");
        online(&database, &["m1", "m2"]);
        target.adopt_trust().await.unwrap();
        let asking = |from: &Daemon, id: &str| {
            let asked = RelayedCommand { id: id.to_owned(), name: "bogus".to_owned(), args: Map::new(), expires_at: now_ms() + 60_000 };
            from.envelope(RelayKind::Command, serde_json::to_string(&asked).unwrap())
        };
        // What `target` answers to `relay`, written under `key`; none when nothing ran and nobody was told.
        let take = async |key: &str, relay: &Relay, asker: &str| -> Option<RelayedResult> {
            database.set(&format!("relay/m1/{key}"), serde_json::to_value(relay).unwrap());
            target.take_relay(key, false).await.unwrap();
            assert!(database.at(&format!("relay/m1/{key}")).is_null(), "{key}");
            let answers = database.at(&format!("relay/{asker}"));
            database.set(&format!("relay/{asker}"), Value::Null);
            let answer = answers.as_object()?.values().next()?.clone();
            Some(serde_json::from_str(answer["text"].as_str().unwrap()).unwrap())
        };
        let signed = sender.signed_relay("m1", asking(&sender, "c1")).unwrap();
        assert_eq!(take("r1", &signed, "m2").await.unwrap().state, ResultState::Failed, "it ran");
        let refusals = [
            ("unsigned", asking(&sender, "c2")),
            ("for-another", sender.signed_relay("m3", asking(&sender, "c3")).unwrap()),
            ("changed", Relay { text: asking(&sender, "c4").text, ..signed.clone() }),
            ("too-old", sender.signed_relay("m1", Relay { created_at: now_ms() - super::super::trust::RELAY_LIFE - 1, ..asking(&sender, "c5") }).unwrap()),
        ];
        for (why, relay) in refusals {
            assert_eq!(take(why, &relay, "m2").await.unwrap().state, ResultState::Rejected, "{why}");
        }
        // A computer that only the database knows: written there with keys of its own, or in the place of a trusted one.
        let stranger = Daemon::for_test(firebase.clone(), "m9");
        online(&database, &["m9"]);
        let relay = stranger.signed_relay("m1", asking(&stranger, "c6")).unwrap();
        let answer = take("r6", &relay, "m9").await.unwrap();
        assert!(answer.state == ResultState::Rejected && answer.error.unwrap().contains("otto trust"));
        let relay = stranger.signed_relay("m1", Relay { from_mac_id: "m2".to_owned(), ..asking(&stranger, "c7") }).unwrap();
        database.set("macs/m2/keys", serde_json::to_value(crate::daemon::seal::testing::public("m9")).unwrap());
        assert_eq!(take("r7", &relay, "m2").await.unwrap().state, ResultState::Rejected);
        // Trusted by the kid its own screen shows, it is taken.
        let kid = crate::daemon::seal::testing::public("m9").kid;
        assert!(target.trust_command("another kid").await.is_err());
        assert!(target.trust_command("").await.unwrap().contains("Mac m9  not trusted"));
        target.trust_command(&kid).await.unwrap();
        assert!(target.trust_command("").await.unwrap().contains("Mac m9  trusted"));
        let relay = stranger.signed_relay("m1", asking(&stranger, "c8")).unwrap();
        assert_eq!(take("r8", &relay, "m9").await.unwrap().state, ResultState::Failed, "it ran");
        // The same relay under another key is not taken again.
        let relay = sender.signed_relay("m1", sender.envelope(RelayKind::Agent, "{}".to_owned())).unwrap();
        assert!(take("a1", &relay, "m2").await.is_none());
        let signed = format!("{}m2:{}", command::SIGNED, relay.id.as_deref().unwrap());
        assert_eq!(target.taken.claim(&signed).await, Claim::Taken);
        assert!(take("a2", &relay, "m2").await.is_none());
    }

    #[tokio::test]
    async fn a_command_nobody_answers_is_withdrawn_and_an_offline_computer_gets_none() {
        let (firebase, database) = Fake::start(json!({})).await;
        let mut desk = Daemon::for_test(firebase, "m2");
        Arc::get_mut(&mut desk).unwrap().relayed.most = Some(Duration::from_millis(500));
        online(&database, &["m1"]);
        let error = desk.socket_command("peek", args(json!({ "sessionId": "s", "macId": "m1" }))).await.unwrap_err();
        assert!(format!("{error:#}").contains("did not answer"), "{error:#}");
        assert!(database.at("relay/m1").is_null());
        assert!(desk.relayed.calls().is_empty());
        database.set("macs/m1/lastSeenAt", json!(now_ms() - ONLINE_WITHIN - 1000));
        let writes = database.writes();
        let error = desk.socket_command("peek", args(json!({ "sessionId": "s", "macId": "m1" }))).await.unwrap_err();
        assert!(format!("{error:#}").contains("offline"), "{error:#}");
        assert_eq!((database.writes(), database.at("relay/m1")), (writes, Value::Null));
    }
}
