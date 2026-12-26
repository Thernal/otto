//! Commands from the phone (`docs/protocol` → `/commands`): the daemon takes its own Mac's, runs each once if its
//! device is paired, its signature verifies and it has not expired, and writes how it went to `/results`, where the
//! phone waits for it — no push: a result is never a notification.

use super::background::Use;
use super::live::Known;
use super::switch::quoted;
use super::{Daemon, history, outbox, system, todo, trust};
use crate::firebase::Event;
use crate::log::{log, now_ms};
use crate::protocol::{Command, CommandResult, Device, LiveState, PermissionMode, ResultState};
use crate::tmux::Pane;
use anyhow::{Context, Result, bail};
use base64::Engine;
use base64::engine::general_purpose::STANDARD;
use p256::ecdsa::signature::Verifier;
use p256::ecdsa::{Signature, VerifyingKey};
use p256::pkcs8::DecodePublicKey;
use serde_json::{Map, Value};
use std::collections::{HashMap, HashSet};
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::{Mutex, oneshot};
use tokio::time::Instant;

/// A command id is remembered this long, so a command written again is not run twice.
const REMEMBERED: i64 = 10 * 60 * 1000;
/// A relay entry's id is remembered longer than the sweep may leave the entry in the database.
const RELAYED_REMEMBERED: i64 = 3 * 60 * 60 * 1000;
/// The start of a relay entry's id among the taken ones.
pub(super) const RELAYED: &str = "relayed:";
/// The start of the id a relay was signed with, remembered past the longest a relay may wait.
pub(super) const SIGNED: &str = "signed:";
/// The longest a command may be valid, from its issue to its expiry: the rules' cap, held here too.
pub(super) const LONGEST: i64 = 5 * 60 * 1000;
/// The first and the longest wait between two tries at a command the database would not take.
const AGAIN: Duration = Duration::from_secs(1);
const AGAIN_MOST: Duration = Duration::from_secs(30);
/// What a watched terminal sends as it is used: run as soon as the command is verified, with its result written once,
/// after. Nothing waits for the database in between.
const AT_ONCE: [&str; 6] = ["agentInput", "agentKeys", "agentScroll", "askAnswer", "screenPast", "screenWatch"];
/// What must reach a session's pane in the order it was written.
const IN_ORDER: [&str; 3] = ["agentInput", "agentKeys", "agentScroll"];
const RUN_TESTS: &str = "Run the project's tests and tell me the result.";

/// The command ids this daemon took: the phone's, and the relayed ones. Those taken for good are kept on disk, so a
/// daemon that restarts does not run one again.
pub struct Taken {
    ids: Mutex<Ids>,
    file: PathBuf,
}

#[derive(Default)]
struct Ids {
    /// Taken, each when: what the file holds.
    done: HashMap<String, i64>,
    /// In hand, not written anywhere yet.
    held: HashSet<String>,
}

#[derive(Debug, PartialEq)]
pub(super) enum Claim {
    New,
    /// Another task of this daemon is at it.
    Held,
    Taken,
}

impl Default for Taken {
    fn default() -> Self {
        Self::at(crate::paths::config_dir().join("commands-seen.json"))
    }
}

impl Taken {
    pub(super) fn at(file: PathBuf) -> Self {
        let done = match std::fs::read(&file) {
            Ok(json) => serde_json::from_slice(&json).unwrap_or_else(|error| {
                log!("commands: {} does not parse ({error}), set aside", file.display());
                crate::paths::set_aside(&file);
                HashMap::new()
            }),
            Err(_) => HashMap::new(),
        };
        Self { ids: Mutex::new(Ids { done, held: HashSet::new() }), file }
    }

    /// Takes `id` in hand, to be [`keep`](Self::keep)t or [`release`](Self::release)d.
    pub(super) async fn claim(&self, id: &str) -> Claim {
        let now = now_ms();
        let mut ids = self.ids.lock().await;
        ids.done.retain(|id, taken_at| {
            let kept = if id.starts_with(RELAYED) {
                RELAYED_REMEMBERED
            } else if id.starts_with(SIGNED) {
                trust::RELAY_LIFE + LONGEST
            } else {
                REMEMBERED
            };
            *taken_at + kept > now
        });
        if ids.done.contains_key(id) {
            Claim::Taken
        } else if ids.held.insert(id.to_owned()) {
            Claim::New
        } else {
            Claim::Held
        }
    }

    /// `id` is taken for good: before what it asks is done.
    pub(super) async fn keep(&self, id: &str) {
        let mut ids = self.ids.lock().await;
        ids.held.remove(id);
        ids.done.insert(id.to_owned(), now_ms());
        let written = serde_json::to_vec(&ids.done)
            .map_err(anyhow::Error::from)
            .and_then(|json| Ok(crate::paths::write_atomic(&self.file, &json)?));
        if let Err(error) = written {
            log!("commands: {}: {error:#}", self.file.display());
        }
    }

    /// Nothing was done for `id`: the next try may take it.
    pub(super) async fn release(&self, id: &str) {
        self.ids.lock().await.held.remove(id);
    }
}

/// Listens to this Mac's `/commands` and takes every command written there.
pub async fn listen(daemon: Arc<Daemon>) {
    let mut events = daemon.firebase.listen(&format!("commands/{}", daemon.mac.id));
    // The last command on its way to each session's pane: its turn ends once it was typed, whatever is left to write.
    let mut last: HashMap<String, oneshot::Receiver<()>> = HashMap::new();
    while let Some(event) = events.recv().await {
        last.retain(|_, turn| matches!(turn.try_recv(), Err(oneshot::error::TryRecvError::Empty)));
        for (id, written) in written_in(&event) {
            let session = written.as_ref().filter(|command| IN_ORDER.contains(&command.name.as_str()));
            let session = session.and_then(|command| Some(command.args.get("sessionId")?.as_str()?.to_owned()));
            let before = session.as_ref().and_then(|session| last.remove(session));
            let daemon = daemon.clone();
            let (turn, ended) = oneshot::channel();
            tokio::spawn(async move {
                if let Some(before) = before {
                    // An error: it ended without being typed, or panicked, which is no reason to hold the next.
                    let _ = before.await;
                }
                daemon.take_until_done(&id, written, Some(turn)).await;
            });
            if let Some(session) = session {
                last.insert(session, ended);
            }
        }
    }
}

/// The commands `event` brings, oldest first (their ids are ordered by time), each as it was written; `None` for one
/// the event holds only a part of.
fn written_in(event: &Event) -> Vec<(String, Option<Command>)> {
    let path = event.path().trim_matches('/');
    let whole = |value: &Value| serde_json::from_value::<Command>(value.clone()).ok();
    if !path.is_empty() {
        // Its own deletes come back as nulls.
        if event.data().is_null() {
            return Vec::new();
        }
        let id = path.split('/').next().unwrap_or(path).to_owned();
        let written = if id == path && matches!(event, Event::Put { .. }) { whole(event.data()) } else { None };
        return vec![(id, written)];
    }
    let mut written: Vec<_> = event
        .data()
        .as_object()
        .into_iter()
        .flatten()
        .filter(|(_, value)| !value.is_null())
        .map(|(key, value)| match key.split_once('/') {
            Some((id, _)) => (id.to_owned(), None),
            None => (key.clone(), whole(value)),
        })
        .collect();
    written.sort_by(|(a, _), (b, _)| a.cmp(b));
    written
}

/// What the local socket answers for a command that printed nothing.
pub(super) fn done_line(name: &str) -> String {
    match name {
        "continue" | "retry" | "send" | "runTests" | "agentKeys" | "agentInput" | "agentAttach" | "agentScroll" | "agentType" => "sent",
        "agentClear" => "cleared",
        "screenWatch" => "watching",
        "agentClose" => "closed",
        "interrupt" | "ottoInterrupt" => "interrupted",
        "ottoRenew" => "renewing",
        "addTodo" => "added",
        _ => "done",
    }
    .to_owned()
}

impl Daemon {
    /// `take_command`, tried again while the database fails: a command stays in `/commands` until its result could be
    /// written. Past its life the next reconnection of the stream brings it back, to be rejected as expired.
    /// `turn` ends when the command ran.
    async fn take_until_done(self: &Arc<Self>, id: &str, mut written: Option<Command>, mut turn: Option<oneshot::Sender<()>>) {
        let (started, mut wait) = (Instant::now(), AGAIN);
        // Tried again, it is read again: the phone may have taken it back.
        while let Err(error) = self.take_command(id, written.take(), &mut turn).await {
            log!("commands: {id}: {error:#}");
            if started.elapsed() > Duration::from_millis(LONGEST as u64) {
                return;
            }
            tokio::time::sleep(wait).await;
            wait = (wait * 2).min(AGAIN_MOST);
        }
    }

    /// `written`: the command as the stream brought it; read from the database when it did not bring the whole.
    /// `turn` ends once it ran; one that is not run ends its turn with the caller.
    async fn take_command(
        self: &Arc<Self>,
        id: &str,
        written: Option<Command>,
        turn: &mut Option<oneshot::Sender<()>>,
    ) -> Result<()> {
        let path = format!("commands/{}/{id}", self.mac.id);
        let command = match written {
            Some(command) => command,
            None => match self.firebase.get::<Command>(&path).await? {
                Some(command) => command,
                None => return Ok(()),
            },
        };
        match self.taken.claim(id).await {
            Claim::New => {}
            Claim::Held => return Ok(()),
            // Left by a delete that failed.
            Claim::Taken => return self.firebase.delete(&path).await,
        }
        // The result first: a command goes only once the phone can read what became of it. One run at once has its
        // only result right after.
        let answered = async {
            let mut refused = self.verify(&command).await?;
            // A local Otto's chat, and the sessions it keeps, are read and written only at its Mac.
            if refused.is_none()
                && let Err(reason) = self.refuse_local(&command.name, &command.args).await
            {
                refused = Some(format!("{reason:#}"));
            }
            match &refused {
                Some(reason) => self.write_result(id, ResultState::Rejected, None, Some(reason.clone())).await?,
                None if AT_ONCE.contains(&command.name.as_str()) => {}
                None => self.write_result(id, ResultState::Running, None, None).await?,
            }
            anyhow::Ok(refused)
        };
        let refused = match answered.await {
            Ok(refused) => refused,
            Err(error) => {
                self.taken.release(id).await;
                return Err(error);
            }
        };
        self.taken.keep(id).await;
        let gone = async {
            if let Err(error) = self.firebase.delete(&path).await {
                log!("commands: {id}: {error:#}");
            }
        };
        if let Some(reason) = refused {
            gone.await;
            log!("commands: {id} {} rejected: {reason}", command.name);
            return Ok(());
        }
        // Remembered as taken, it runs while the database deletes it.
        tokio::join!(gone, self.run_taken(id, &command, turn.take()));
        Ok(())
    }

    /// Runs a command taken for good and writes what became of it.
    async fn run_taken(self: &Arc<Self>, id: &str, command: &Command, turn: Option<oneshot::Sender<()>>) {
        log!("commands: {id} {} from {}", command.name, command.device_id);
        let (state, output, error) = match self.run_command(&command.name, &command.args, Some(command)).await {
            Ok(output) => (ResultState::Done, output, None),
            Err(error) => (ResultState::Failed, None, Some(format!("{error:#}"))),
        };
        drop(turn);
        // The command ran: its result is kept until the database takes it (`outbox`).
        let result = CommandResult { state, output, error, updated_at: now_ms() };
        match serde_json::to_value(result) {
            Ok(result) => self.write_later(format!("results/{id}"), result, outbox::PHONE_KEPT).await,
            Err(error) => log!("commands: {id}: {error:#}"),
        }
    }

    /// Why the daemon may not run `command`; `None` when it may. An error: the database could not say.
    async fn verify(&self, command: &Command) -> Result<Option<String>> {
        let refused = |reason: &str| Ok(Some(reason.to_owned()));
        if command.mac_id != self.mac.id {
            return refused("for another Mac");
        }
        if command.expires_at.saturating_sub(command.issued_at) > LONGEST {
            return refused("it expires more than 5 minutes after it was issued");
        }
        if command.expires_at < now_ms() {
            return refused("expired");
        }
        self.adopt_trust().await?;
        // Removed at another computer, or by a new owner there: gone here too, and back only by pairing here.
        if self.paired(&command.device_id).await?.is_none() {
            self.trust.forget_device(&command.device_id)?;
            return refused("the device is not paired");
        }
        // The key it paired here with, never the one the database holds: anyone who can write there could change it.
        let Some(device) = self.trust.device(&command.device_id) else {
            return refused("the device is not paired at this computer: run `otto pair` on it, and scan the code");
        };
        if !verifies(command, &device.public_key) {
            return refused("the signature does not verify");
        }
        Ok(None)
    }

    /// The paired device `id`. The daemon hears every change of `/devices`, so while that stream is open the one it
    /// holds is the one the database has, and a device removed is gone here too; else, or not held, it is read.
    async fn paired(&self, id: &str) -> Result<Option<Device>> {
        let is_heard = self.firebase.listens().iter().any(|listen| listen.path == "devices" && listen.connected);
        let held = if is_heard { self.state.get("devices", None, id) } else { None };
        match held.and_then(|device| serde_json::from_value(device).ok()) {
            Some(device) => Ok(Some(device)),
            None => self.firebase.get(&format!("devices/{id}")).await,
        }
    }

    async fn write_result(
        &self,
        id: &str,
        state: ResultState,
        output: Option<String>,
        error: Option<String>,
    ) -> Result<()> {
        let result = CommandResult { state, output, error, updated_at: now_ms() };
        self.firebase.put(&format!("results/{id}"), &result).await
    }

    /// What the command printed, if anything. `from` is the phone's signed command; `None` for the local socket's
    /// (`Request::Command`), which has no device — what needs one (`transcribe`) is refused there.
    pub(super) async fn run_command(
        self: &Arc<Self>,
        name: &str,
        args: &Map<String, Value>,
        from: Option<&Command>,
    ) -> Result<Option<String>> {
        let text = |key: &str| args.get(key).and_then(Value::as_str).with_context(|| format!("no {key}"));
        match name {
            "continue" | "retry" => self.type_into(text("sessionId")?, "continue").await,
            "send" => {
                // Photos and files from the phone (`uploadIds`, as `tell` takes them) go as their lines after the words.
                let mut words = args.get("text").and_then(Value::as_str).unwrap_or_default().to_owned();
                if let Some(ids) = args.get("uploadIds").and_then(Value::as_str).filter(|ids| !ids.is_empty()) {
                    let command = from.context("a photo comes from a paired phone")?;
                    words = self.take_uploads(command, ids, words).await?;
                }
                if words.trim().is_empty() {
                    bail!("no text");
                }
                self.type_into(text("sessionId")?, &words).await
            }
            "runTests" => self.type_into(text("sessionId")?, RUN_TESTS).await,
            "interrupt" => {
                self.interrupt_session(text("sessionId")?).await?;
                Ok(None)
            }
            "peek" => Ok(Some(self.pane_for(text("sessionId")?, Use::Screen).await?.peek().await?)),
            "switchAlias" => Ok(Some(self.switch_alias(text("sessionId")?, text("alias")?).await?)),
            "newSession" => {
                let mode = match args.get("permissionMode") {
                    None => None,
                    Some(value) => PermissionMode::asked(Some(value.as_str().context("`permissionMode` is a string")?))?,
                };
                Ok(Some(self.new_session(text("alias")?, text("cwd")?, text("text").ok(), mode).await?))
            }
            "listSessions" => {
                let count = self.check_sessions().await;
                self.rewrite_live().await;
                Ok(Some(format!("{count} session{}", if count == 1 { "" } else { "s" })))
            }
            "history" => {
                let known = self.known(text("sessionId")?).await?;
                let transcript = self.transcript_of(text("sessionId")?, &known).await.context("the session has no transcript")?;
                let anchor = match text("after") {
                    Ok(after) => history::Anchor::After(after),
                    Err(_) => history::Anchor::Before(text("before").ok()),
                };
                Ok(Some(history::chat(&transcript, anchor, page_limit(args)?)?))
            }
            "replies" => {
                let known = self.known(text("sessionId")?).await?;
                let transcript = self.transcript_of(text("sessionId")?, &known).await.context("the session has no transcript")?;
                Ok(Some(history::replies(&transcript, text("after").ok())?))
            }
            "slashCommands" => {
                let known = self.known(text("sessionId")?).await?;
                let alias = known.live.alias.clone();
                let menu = tokio::task::spawn_blocking(move || -> Result<Vec<super::slash::Slash>> {
                    let dirs = crate::accounts::config_dirs()?;
                    let dir = dirs.into_iter().find(|(own, _)| *own == alias).map(|(_, dir)| dir);
                    let dir = dir.with_context(|| format!("the alias {alias} has no folder here"))?;
                    Ok(super::slash::list(&dir, std::path::Path::new(&known.cwd)))
                })
                .await??;
                Ok(Some(serde_json::to_string(&serde_json::json!({ "commands": menu }))?))
            }
            "gitStatus" => Ok(Some(system::git_status(&self.known(text("sessionId")?).await?.cwd).await?)),
            "netbirdLogin" => Ok(Some(system::netbird_login().await?)),
            "macStatus" => Ok(Some(system::mac_status(self.started_at).await)),
            "transcribe" => {
                let command = from.context("transcribe comes from a paired phone")?;
                Ok(Some(self.transcribe(command, text("audioId")?, text("sessionId").ok()).await?))
            }
            "tts" => Ok(Some(self.tts(text("sessionId")?, text("messageId")?).await?)),
            "tell" => {
                let task = text("taskId").ok().map(str::to_owned);
                let reply = text("replyToId").ok().and_then(|id| {
                    let quoted = text("replyToText").unwrap_or_default();
                    crate::protocol::ReplyTo::new(id, quoted, text("replyToAuthor").unwrap_or_default(), text("replyToTaskId").ok())
                });
                // A photo-only message has no `text`; `uploadIds` (comma-separated) names what the phone put in `/uploads`.
                let mut words = args.get("text").and_then(Value::as_str).unwrap_or_default().to_owned();
                if let Some(ids) = args.get("uploadIds").and_then(Value::as_str).filter(|ids| !ids.is_empty()) {
                    let command = from.context("a photo comes from a paired phone")?;
                    words = self.take_uploads(command, ids, words).await?;
                }
                if words.trim().is_empty() {
                    bail!("no text");
                }
                Ok(Some(self.tell(&words, task, "phone", None, reply, text("profile").ok()).await?))
            }
            "ottoHistory" => {
                let (messages, before) =
                    self.assistant.archive.page(text("before").ok(), page_limit(args)?, text("taskId").ok());
                Ok(Some(serde_json::json!({ "messages": messages, "before": before }).to_string()))
            }
            "ottoInterrupt" => {
                self.interrupt_assistant().await?;
                Ok(None)
            }
            "ottoRenew" => {
                self.renew_assistant();
                Ok(None)
            }
            "ottoStatus" => Ok(Some(self.assistant_status().await)),
            // A computer's own name (no `deviceId`), or a phone's.
            "deviceRename" => Ok(Some(match text("deviceId") {
                Ok(device_id) => self.rename_device(device_id, text("name")?).await?,
                Err(_) => self.rename_this(text("name")?).await?,
            })),
            "deviceAdd" => {
                let command = from.context("deviceAdd comes from a paired phone")?;
                Ok(Some(self.add_device(command, text("deviceId")?, text("publicKey")?, text("name")?, text("platform")?).await?))
            }
            "deviceUnpair" => Ok(Some(self.unpair_device(text("deviceId")?).await?)),
            "deviceForget" => Ok(Some(self.forget_computer(text("macId")?).await?)),
            "agentAnswer" => {
                let (choice, own) = (text("choice").ok(), text("text").ok());
                // The relay's own: the computer whose desktop sent it (`run_relayed`).
                let desk = text("fromMacId").ok();
                self.answer_agent_for(text("sessionId")?, choice, own, from, desk).await?;
                Ok(None)
            }
            "askAnswer" => {
                self.answer_by_command(text("askId")?, args, from, text("fromMacId").ok())?;
                Ok(None)
            }
            "agentStart" => Ok(Some(self.agent_start(args).await?)),
            "agentClear" => {
                self.clear_agent(text("sessionId")?).await?;
                Ok(None)
            }
            "agentClose" => {
                let close_children = match text("children") {
                    Err(_) | Ok("keep") => false,
                    Ok("close") => true,
                    Ok(other) => bail!("`children` is keep or close, not {other}"),
                };
                self.close_agent(text("sessionId")?, close_children).await
            }
            "agentRename" => self.rename_tab(text("sessionId")?, text("name")?).await,
            "agentKeys" => {
                self.agent_keys(text("sessionId")?, text("keys")?).await?;
                Ok(None)
            }
            "agentInput" => {
                self.agent_input(text("sessionId")?, text("text")?).await?;
                Ok(None)
            }
            "agentAttach" => {
                let command = from.context("a photo comes from a paired phone")?;
                self.agent_attach(command, text("sessionId")?, text("uploadIds")?).await?;
                Ok(None)
            }
            "agentScroll" => {
                self.agent_scroll(text("sessionId")?, text("steps")?).await?;
                Ok(None)
            }
            "agentType" => {
                self.agent_type(text("sessionId")?, text("text")?).await?;
                Ok(None)
            }
            "screenWatch" => {
                let (session_id, cols, rows) = (text("sessionId")?, text("cols")?, text("rows").ok());
                let via_phone = match args.get("via").and_then(Value::as_str) {
                    None | Some("desktop") => false,
                    Some("phone") => true,
                    Some(other) => bail!("`via` is phone or desktop, not {other}"),
                };
                // The socket's watcher is the desktop here. A signed command's reads Firebase, whatever `via` says.
                if from.is_none()
                    && !via_phone
                    && let Some(mac_id) = self.screen_elsewhere(session_id, text("macId").ok()).await
                {
                    self.watch_screen_elsewhere(&mac_id, session_id).await?;
                    // Its computer writes the frames only when it hears of the watch.
                    let asked = [("sessionId", Some(session_id)), ("cols", Some(cols)), ("rows", rows)];
                    let asked = asked.into_iter().filter_map(|(key, value)| Some((key, value?)));
                    let asked = asked.map(|(key, value)| (key.to_owned(), Value::from(value))).collect();
                    self.relay_command(&mac_id, "screenWatch", asked).await?;
                } else {
                    self.watch_screen(session_id, cols, rows, from.is_some() || via_phone).await?;
                }
                Ok(None)
            }
            "screenPast" => Ok(Some(self.screen_past(text("sessionId")?, text("lines")?).await?)),
            "hubsList" => Ok(Some(self.hubs_list().await?)),
            "foldersList" => Ok(Some(super::folders::list(args.get("path").and_then(Value::as_str)).await?)),
            "archiveSearch" => Ok(Some(self.search_archive(text("q")?).await?)),
            "archiveOpen" => {
                Ok(Some(self.open_archive(text("sessionId")?, text("before").ok(), page_limit(args)?).await?))
            }
            "hostJoin" => {
                from.context("hostJoin comes from a paired phone")?;
                Ok(Some(self.join_from_phone(text("link")?, text("name").unwrap_or_default()).await?))
            }
            "personInvite" => Ok(Some(self.invite_person(text("apiKey")?).await?)),
            "personAdd" => Ok(Some(self.add_person(text("personId")?, text("number")?).await?)),
            "personRemove" => Ok(Some(self.remove_person(text("personId")?).await?)),
            "personStop" => {
                self.stop_always(text("personId")?, text("command")?).await?;
                Ok(None)
            }
            "requestAnswer" => {
                self.answer_request(text("requestId")?, text("digest")?, text("answer")?, text("path").ok()).await?;
                Ok(None)
            }
            "agreementSet" => {
                let on = args.get("on").and_then(Value::as_str).unwrap_or_default();
                Ok(Some(self.agree(text("topic")?, on).await?))
            }
            "addTodo" => {
                todo::add(text("text")?).await?;
                Ok(None)
            }
            name => bail!("no command {name}"),
        }
    }

    async fn known(&self, session_id: &str) -> Result<Known> {
        self.sessions.get(session_id).await.context("the daemon does not know this session")
    }

    /// Types `line` into the session once its turn ended: while it works, or a prompt is open, keys would answer
    /// that prompt instead.
    async fn type_into(&self, session_id: &str, line: &str) -> Result<Option<String>> {
        let known = self.known(session_id).await?;
        let state = self.settled_state(session_id, &known).await;
        if !state.takes_message() {
            bail!("the session is {}: it takes a message once its turn ended", state_name(state));
        }
        if !self.pane_for(session_id, Use::Prompt).await?.type_line(line).await? {
            bail!("the session no longer runs in its pane");
        }
        Ok(None)
    }

    /// A tmux window in `cwd` running Claude Code under `alias`, with `text` as its first message; its pane.
    async fn new_session(&self, alias: &str, cwd: &str, text: Option<&str>, mode: Option<PermissionMode>) -> Result<String> {
        let (_, directory) = crate::accounts::config_dirs()?
            .into_iter()
            .find(|(name, _)| name == alias)
            .with_context(|| format!("no alias {alias} on this Mac"))?;
        let home = crate::accounts::home();
        let folder = match cwd.strip_prefix('~') {
            Some(rest) => format!("{}{rest}", home.display()),
            None => cwd.to_owned(),
        };
        if !std::path::Path::new(&folder).is_dir() {
            bail!("no folder {cwd}");
        }
        let socket = self.tmux_server().await.context("no tmux server runs, and none would start")?;
        let pane = Pane::open(&socket, &folder).await?;
        // The project's MCP servers nobody approved stay off: Claude Code would hold the session at a menu about them,
        // which the phone cannot answer.
        let mcp = super::assistant::start::mcp_for(&directory, std::path::Path::new(&folder));
        let settings = mcp.settings().map(|settings| settings.to_string());
        let line = session_line(&directory, &crate::paths::claude_line(), mode, settings.as_deref(), text);
        self.sessions.starting_in(&pane, mode).await;
        if !pane.run_at_shell(&line).await? {
            bail!("the new window is not at its shell");
        }
        log!(
            "commands: a new session as {alias} in {cwd}, pane {}{}",
            pane.id,
            if mcp.off.is_empty() { String::new() } else { format!(", without the project's MCP servers {}", mcp.off.join(", ")) }
        );
        Ok(pane.id)
    }
}

/// The shell line `newSession` types. The first words go after `--`: ones starting with `-` are no option of Claude's.
fn session_line(directory: &std::path::Path, claude: &str, mode: Option<PermissionMode>, settings: Option<&str>, text: Option<&str>) -> String {
    let (account, claude) = crate::accounts::shell(directory, claude);
    let mut line = format!("OTTO_ORIGIN=app {account}{claude}");
    if let Some(mode) = mode {
        line = format!("{line} --permission-mode {}", mode.name());
    }
    if let Some(settings) = settings {
        line = format!("{line} --settings {}", quoted(settings));
    }
    if let Some(text) = text.filter(|text| !text.trim().is_empty()) {
        line = format!("{line} -- {}", quoted(text));
    }
    line
}

/// A page's `limit`: a number written as a string, as every argument is.
fn page_limit(args: &Map<String, Value>) -> Result<Option<usize>> {
    args.get("limit")
        .map(|value| value.as_str().and_then(|text| text.parse().ok()).context("`limit` is a number, as a string"))
        .transpose()
}

fn state_name(state: LiveState) -> &'static str {
    match state {
        LiveState::Working => "working",
        LiveState::Asks => "waiting on its question",
        LiveState::Permission => "waiting on a permission",
        LiveState::Stuck => "stuck",
        LiveState::Done => "done",
        LiveState::Idle => "idle",
        LiveState::Failed => "failed",
    }
}

/// Whether `key` is a base64 P-256 public key (SPKI DER), as a device's `publicKey` is.
pub(super) fn is_public_key(key: &str) -> bool {
    STANDARD.decode(key).ok().is_some_and(|der| VerifyingKey::from_public_key_der(&der).is_ok())
}

/// Whether `signature` is the device's, over the command's other fields as RFC 8785 JSON.
fn verifies(command: &Command, public_key: &str) -> bool {
    verifies_text(&signed_text(command), &command.signature, public_key)
}

/// Whether `signature` (base64 DER) is that of `text` by `public_key` (base64 SPKI).
pub(super) fn verifies_text(text: &str, signature: &str, public_key: &str) -> bool {
    let check = || -> Option<()> {
        let key = VerifyingKey::from_public_key_der(&STANDARD.decode(public_key).ok()?).ok()?;
        let signature = Signature::from_der(&STANDARD.decode(signature).ok()?).ok()?;
        key.verify(text.as_bytes(), &signature).ok()
    };
    check().is_some()
}

fn signed_text(command: &Command) -> String {
    let mut fields = serde_json::to_value(command).unwrap_or_default();
    if let Some(fields) = fields.as_object_mut() {
        fields.remove("signature");
        // Always in the signed text, `{}` when there are none.
        fields.entry("args").or_insert_with(|| Value::Object(Map::new()));
    }
    canonical(&fields)
}

/// RFC 8785: object keys sorted, no whitespace; strings and integers as `serde_json` writes them, which matches it
/// for the values a command holds.
pub(super) fn canonical(value: &Value) -> String {
    match value {
        Value::Object(fields) => {
            let mut keys: Vec<&String> = fields.keys().collect();
            // RFC 8785 orders by UTF-16 code units; the keys here are ASCII, where that is byte order.
            keys.sort();
            let fields: Vec<String> = keys
                .into_iter()
                .map(|key| format!("{}:{}", Value::String(key.clone()), canonical(&fields[key])))
                .collect();
            format!("{{{}}}", fields.join(","))
        }
        Value::Array(items) => format!("[{}]", items.iter().map(canonical).collect::<Vec<_>>().join(",")),
        other => other.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::firebase::testing::Fake;
    use p256::ecdsa::SigningKey;
    use p256::ecdsa::signature::Signer;
    use p256::pkcs8::EncodePublicKey;

    fn args(pairs: &[(&str, &str)]) -> Map<String, Value> {
        pairs.iter().map(|(key, value)| ((*key).to_owned(), Value::String((*value).to_owned()))).collect()
    }

    #[test]
    fn a_limit_is_a_number_in_a_string() {
        assert_eq!(page_limit(&args(&[])).unwrap(), None);
        assert_eq!(page_limit(&args(&[("limit", "20")])).unwrap(), Some(20));
        assert!(page_limit(&args(&[("limit", "many")])).is_err());
        let number = Map::from_iter([("limit".to_owned(), Value::from(20))]);
        assert!(page_limit(&number).is_err());
    }

    #[test]
    fn a_new_session_s_first_words_are_no_option() {
        let line = session_line(std::path::Path::new("/c"), "claude", None, Some("{}"), Some("--dangerously-skip-permissions"));
        assert!(line.ends_with(" claude --settings '{}' -- '--dangerously-skip-permissions'"), "{line}");
        assert!(session_line(std::path::Path::new("/c"), "claude", None, None, Some(" ")).ends_with(" claude"));
    }

    #[tokio::test]
    async fn a_relay_s_id_is_remembered_past_a_command_s() {
        let file = std::env::temp_dir().join(format!("otto-taken-relayed-{}.json", std::process::id()));
        let old = now_ms() - REMEMBERED - 1;
        std::fs::write(&file, serde_json::json!({ "c": old, "relayed:r": old }).to_string()).unwrap();
        let taken = Taken::at(file.clone());
        assert_eq!(taken.claim("c").await, Claim::New);
        assert_eq!(taken.claim("relayed:r").await, Claim::Taken);
        let _ = std::fs::remove_file(file);
    }

    #[test]
    fn a_command_that_printed_nothing_is_told_in_the_past() {
        assert_eq!(done_line("continue"), "sent");
        assert_eq!(done_line("interrupt"), "interrupted");
        assert_eq!(done_line("somethingElse"), "done");
    }

    #[test]
    fn the_signed_text_is_sorted_and_tight() {
        let command = Command {
            mac_id: "m".to_owned(),
            device_id: "d".to_owned(),
            name: "send".to_owned(),
            args: args(&[("text", "a \"b\"\n"), ("sessionId", "s")]),
            issued_at: 1,
            expires_at: 2,
            signature: "x".to_owned(),
        };
        assert_eq!(
            signed_text(&command),
            r#"{"args":{"sessionId":"s","text":"a \"b\"\n"},"deviceId":"d","expiresAt":2,"issuedAt":1,"macId":"m","name":"send"}"#
        );
    }

    #[test]
    fn a_command_with_no_args_is_signed_with_an_empty_object() {
        let command: Command = serde_json::from_value(serde_json::json!({
            "macId": "m", "deviceId": "d", "name": "hubsList", "issuedAt": 1, "expiresAt": 2, "signature": "s"
        }))
        .unwrap();
        assert_eq!(signed_text(&command), r#"{"args":{},"deviceId":"d","expiresAt":2,"issuedAt":1,"macId":"m","name":"hubsList"}"#);
    }

    #[test]
    fn a_command_verifies_with_its_device_s_key_only() {
        let key = SigningKey::from_slice(&[7; 32]).unwrap();
        let public_key = STANDARD.encode(key.verifying_key().to_public_key_der().unwrap().as_bytes());
        let mut command = Command {
            mac_id: "m".to_owned(),
            device_id: "d".to_owned(),
            name: "continue".to_owned(),
            args: args(&[("sessionId", "s")]),
            issued_at: 1,
            expires_at: 2,
            signature: String::new(),
        };
        let signature: Signature = key.sign(signed_text(&command).as_bytes());
        command.signature = STANDARD.encode(signature.to_der().as_bytes());
        assert!(verifies(&command, &public_key));

        command.name = "interrupt".to_owned();
        assert!(!verifies(&command, &public_key));
    }

    fn phone_key() -> SigningKey {
        SigningKey::from_slice(&[7; 32]).unwrap()
    }

    fn phone() -> Value {
        let public_key = STANDARD.encode(phone_key().verifying_key().to_public_key_der().unwrap().as_bytes());
        serde_json::json!({ "name": "Phone", "platform": "android", "publicKey": public_key, "pairedAt": 1, "lastSeenAt": 1 })
    }

    /// A command the phone signed for `m1`, valid for `life` from now.
    fn signed(name: &str, args: Map<String, Value>, life: i64) -> Command {
        let now = now_ms();
        let mut command = Command {
            mac_id: "m1".to_owned(),
            device_id: "d".to_owned(),
            name: name.to_owned(),
            args,
            issued_at: now,
            expires_at: now + life,
            signature: String::new(),
        };
        let signature: Signature = phone_key().sign(signed_text(&command).as_bytes());
        command.signature = STANDARD.encode(signature.to_der().as_bytes());
        command
    }

    /// A database with a paired phone and one command it signed for `m1`, valid for `life` from now.
    async fn commanded(life: i64) -> (Arc<Daemon>, Fake) {
        let (device, command) = (phone(), signed("bogus", Map::new(), life));
        let tree = serde_json::json!({ "devices": { "d": device }, "commands": { "m1": { "c1": command } } });
        let (firebase, database) = Fake::start(tree).await;
        (Daemon::for_test(firebase, "m1"), database)
    }

    #[tokio::test]
    async fn a_command_stays_until_its_result_could_be_written() {
        let (daemon, database) = commanded(60_000).await;
        database.refuse_path("results");
        assert!(daemon.take_command("c1", None, &mut None).await.is_err());
        assert_eq!(database.at("commands/m1/c1/name"), "bogus");
        database.accept_paths();
        let written = database.at("commands/m1/c1");
        daemon.take_command("c1", None, &mut None).await.unwrap();
        assert!(database.at("commands/m1/c1").is_null());
        assert_eq!(database.at("results/c1/state"), "failed");
        // Written again, it is deleted and not run.
        database.set("commands/m1/c1", written);
        database.set("results", Value::Null);
        daemon.take_command("c1", None, &mut None).await.unwrap();
        assert!(database.at("commands/m1/c1").is_null() && database.at("results").is_null());
    }

    /// `daemon` hears `/devices`, as its mirror does.
    async fn hears_devices(daemon: &Arc<Daemon>) -> tokio::sync::mpsc::Receiver<Event> {
        let mut heard = daemon.firebase.listen("devices");
        heard.recv().await.expect("the devices");
        daemon.publish_local("devices", None, "d", Some(phone()));
        heard
    }

    #[tokio::test]
    async fn a_key_typed_is_sent_without_asking_the_database_anything() {
        let (daemon, database) = commanded(60_000).await;
        let _heard = hears_devices(&daemon).await;
        daemon.adopt_trust().await.unwrap();
        let (reads, writes) = (database.reads().len(), database.writes());
        let key = signed("agentInput", args(&[("sessionId", "s"), ("text", "x")]), 60_000);
        daemon.take_command("k1", Some(key), &mut None).await.unwrap();
        assert_eq!(database.reads().len(), reads);
        assert_eq!(database.writes() - writes, 2, "its result, and its delete");
        // It ran: here there is no such session.
        assert_eq!(database.at("results/k1/state"), "failed");
    }

    #[tokio::test]
    async fn a_key_s_turn_ends_as_it_is_typed_not_once_the_database_knows() {
        let (daemon, database) = commanded(60_000).await;
        let _heard = hears_devices(&daemon).await;
        daemon.adopt_trust().await.unwrap();
        let key = signed("agentInput", args(&[("sessionId", "s"), ("text", "x")]), 60_000);
        let (turn, ended) = oneshot::channel();
        let mut turn = Some(turn);
        {
            let taking = daemon.take_command("k1", Some(key), &mut turn);
            tokio::pin!(taking);
            tokio::select! {
                biased;
                _ = &mut taking => panic!("the next key waited for the database"),
                _ = ended => {}
            }
            taking.await.unwrap();
        }
        assert_eq!(database.at("results/k1/state"), "failed");
    }

    #[tokio::test]
    async fn a_phone_removed_or_not_heard_of_is_looked_up() {
        let (daemon, database) = commanded(60_000).await;
        let key = || Some(signed("agentInput", args(&[("sessionId", "s"), ("text", "x")]), 60_000));
        // Held, but its stream is not open: the database is asked.
        daemon.publish_local("devices", None, "d", Some(phone()));
        daemon.take_command("k1", key(), &mut None).await.unwrap();
        assert!(database.reads().iter().any(|(path, _)| path == "devices/d"));
        let _heard = hears_devices(&daemon).await;
        database.set("devices", Value::Null);
        daemon.publish_local("devices", None, "d", None);
        daemon.take_command("k2", key(), &mut None).await.unwrap();
        assert_eq!(database.at("results/k2/state"), "rejected");
    }

    #[test]
    fn the_stream_s_commands_come_oldest_first_and_whole() {
        let command = |text: &str| serde_json::to_value(signed("agentInput", args(&[("text", text)]), 1)).unwrap();
        let put = |path: &str, data: Value| Event::Put { path: path.to_owned(), data };
        let ids = |event: &Event| written_in(event).into_iter().map(|(id, written)| (id, written.is_some())).collect::<Vec<_>>();
        let all = serde_json::json!({ "-b": command("2"), "-a": command("1"), "-c": { "name": "half" } });
        assert_eq!(ids(&put("/", all)), [("-a".to_owned(), true), ("-b".to_owned(), true), ("-c".to_owned(), false)]);
        assert_eq!(ids(&put("/-d", command("4"))), [("-d".to_owned(), true)]);
        assert_eq!(ids(&put("/-d/name", Value::from("peek"))), [("-d".to_owned(), false)]);
        assert_eq!(ids(&put("/-d", Value::Null)), []);
        assert_eq!(ids(&put("/", Value::Null)), []);
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn keys_written_one_after_another_are_typed_in_that_order() {
        use crate::daemon::agent::tests::{repo, rig_with};
        let Some(rig) = rig_with("keys-in-order", crate::firebase::Firebase::in_memory(None)) else { return };
        let folder = rig.directory.join("repo");
        repo(&folder);
        let (id, known) = rig.agent(&folder).await;
        let keys = rig.directory.join(format!("keys-{}", known.pane.unwrap().pane.id.trim_start_matches('%')));
        rig.daemon.firebase.put("devices/d", &phone()).await.unwrap();
        rig.daemon.trust.trust_device("d", &serde_json::from_value(phone()).unwrap()).unwrap();
        let _heard = hears_devices(&rig.daemon).await;
        let listening = tokio::spawn(listen(rig.daemon.clone()));
        let text: String = ('a'..='z').collect();
        for (index, letter) in text.chars().enumerate() {
            let key = signed("agentInput", args(&[("sessionId", &id), ("text", &letter.to_string())]), 60_000);
            rig.daemon.firebase.put(&format!("commands/m1/-k{index:02}"), &key).await.unwrap();
        }
        for _ in 0..200 {
            if std::fs::read_to_string(&keys).is_ok_and(|typed| typed.len() >= text.len()) {
                break;
            }
            tokio::time::sleep(Duration::from_millis(50)).await;
        }
        listening.abort();
        assert_eq!(std::fs::read_to_string(&keys).unwrap(), text);
    }

    #[tokio::test]
    async fn a_command_valid_for_more_than_five_minutes_is_rejected() {
        let (daemon, database) = commanded(LONGEST + 1).await;
        daemon.take_command("c1", None, &mut None).await.unwrap();
        assert_eq!(database.at("results/c1/state"), "rejected");
        assert!(database.at("results/c1/error").as_str().unwrap().contains("5 minutes"));
        assert!(database.at("commands/m1/c1").is_null());
    }

    #[tokio::test]
    async fn the_taken_ids_survive_a_restart() {
        let file = std::env::temp_dir().join(format!("otto-taken-{}.json", std::process::id()));
        let _ = std::fs::remove_file(&file);
        let taken = Taken::at(file.clone());
        assert_eq!(taken.claim("kept").await, Claim::New);
        assert_eq!(taken.claim("kept").await, Claim::Held);
        taken.keep("kept").await;
        assert_eq!(taken.claim("in hand").await, Claim::New);
        let restarted = Taken::at(file.clone());
        assert_eq!(restarted.claim("kept").await, Claim::Taken);
        assert_eq!(restarted.claim("in hand").await, Claim::New);
        // Past ten minutes it is forgotten.
        std::fs::write(&file, serde_json::json!({ "old": now_ms() - REMEMBERED - 1 }).to_string()).unwrap();
        assert_eq!(Taken::at(file.clone()).claim("old").await, Claim::New);
        let _ = std::fs::remove_file(file);
    }

    #[tokio::test]
    async fn device_add_is_refused_without_a_signed_phone() {
        let daemon = Daemon::for_test(crate::firebase::Firebase::unreachable(), "m1");
        let args = args(&[("deviceId", "d9"), ("publicKey", "k"), ("name", "Desk"), ("platform", "desktop")]);
        let error = daemon.run_command("deviceAdd", &args, None).await.unwrap_err();
        assert!(format!("{error:#}").contains("paired phone"), "{error:#}");
    }

    /// The phone's node, with another key's public half in place of its own.
    fn impostor() -> Value {
        let mut device = phone();
        let key = SigningKey::from_slice(&[9; 32]).unwrap();
        device["publicKey"] = STANDARD.encode(key.verifying_key().to_public_key_der().unwrap().as_bytes()).into();
        device
    }

    #[tokio::test]
    async fn a_device_only_the_database_knows_is_not_obeyed() {
        let (daemon, database) = commanded(60_000).await;
        let command = database.at("commands/m1/c1");
        // This computer's own phone is another one.
        daemon.adopt_trust().await.unwrap();
        daemon.trust.forget_devices().unwrap();
        daemon.take_command("c1", None, &mut None).await.unwrap();
        assert_eq!(database.at("results/c1/state"), "rejected");
        assert!(database.at("results/c1/error").as_str().unwrap().contains("otto pair"));
        // Its key changed in the database: the one it paired with still counts, and no other.
        daemon.trust.trust_device("d", &serde_json::from_value(phone()).unwrap()).unwrap();
        database.set("devices/d", impostor());
        database.set("commands/m1/c2", command.clone());
        daemon.take_command("c2", None, &mut None).await.unwrap();
        assert_eq!(database.at("results/c2/state"), "failed", "it ran");
        daemon.trust.trust_device("d", &serde_json::from_value(impostor()).unwrap()).unwrap();
        database.set("devices/d", phone());
        database.set("commands/m1/c3", command.clone());
        daemon.take_command("c3", None, &mut None).await.unwrap();
        assert!(database.at("results/c3/error").as_str().unwrap().contains("signature"));
        // Unpaired at another computer, it is forgotten here: written back, it is not obeyed.
        daemon.trust.trust_device("d", &serde_json::from_value(phone()).unwrap()).unwrap();
        for (id, there) in [("c4", Value::Null), ("c5", phone())] {
            database.set("devices/d", there);
            database.set(&format!("commands/m1/{id}"), command.clone());
            daemon.take_command(id, None, &mut None).await.unwrap();
            assert_eq!(database.at(&format!("results/{id}/state")), "rejected", "{id}");
        }
    }

    #[test]
    fn a_public_key_is_base64_spki() {
        assert!(!is_public_key("not a key"));
        assert!(!is_public_key(""));
    }
}
