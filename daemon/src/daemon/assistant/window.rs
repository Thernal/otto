//! Otto as an interactive Claude Code session in a tmux window of its own (`assistant.json` → `"mode": "tui"`): the
//! owner watches it and types in it (`otto chat`), and the daemon talks to it the way it talks to the owner's agents.
//!
//! - **The window.** `otto assistant host` in the tmux session [`SESSION`], targeted exactly — never a prefix of the
//!   workers' `Otto workers`. The host asks the daemon what to run and runs Claude Code on the window's own terminal;
//!   its connection is a control line: the daemon says `end` (a renewal, a stop), the host says when Claude Code
//!   started and when it exited, and waits for the next start. A daemon that restarts finds the host again: it comes
//!   back with Claude Code still running and is adopted, so a restart no longer restarts Otto. A host left from
//!   before (the old `stream` one, which never comes back) is ended.
//! - **Words in: the typist.** What went over stdin under `stream` — the owner's words, events, the renewal — is typed
//!   into the prompt box, one message at a time, only while the box shows idle and empty. Its first line carries a
//!   mark (`#t12`) that `UserPromptSubmit` gives back: the turn is matched to its message, never guessed. A draft left
//!   in the box is never typed over: after [`DRAFT_WAIT`] unchanged it is taken out, the message sent, the draft
//!   typed back. A prompt with no mark is the owner typing in the window: their message from `terminal`.
//! - **Words out: the hooks.** Otto's (`OTTO_ROLE=assistant`) come here instead of the agents' handler: the session's
//!   id, the turn taken, its tool calls, its permissions (the policy, else the phone while the window shows its own
//!   dialog — the first answer decides), its end (every answer, read from the transcript since the turn's prompt)
//!   and its failure. Its status line gives the context share.

use super::{
    Config, HOST_WAIT, Permissions, QUICK_EXIT, RESTART, Turn, VAULT_MARKER, fill_saved, fill_vault, for_new_session,
    policy, session_path, triage, vault_prompt_path,
};
use crate::daemon::Daemon;
use crate::daemon::ask::QUESTION_TOOL;
use crate::log::{log, now_ms};
use crate::protocol::AssistantState;
use crate::socket::{Call, Reader, Reply, Request, Writer};
use crate::tmux::{self, Pane, Running};
use anyhow::{Context, Result, bail};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};
use std::collections::VecDeque;
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::time::{Duration, Instant};
use tokio::io::AsyncWriteExt;
use tokio::sync::{Mutex, Notify as Signal, mpsc, watch};

/// Otto's tmux session: its window alone.
pub const SESSION: &str = "otto-assistant";
/// How long a daemon that finds a host's window waits for that host to come back to it.
const ADOPT_WAIT: Duration = Duration::from_secs(10);
/// How often a host that lost the daemon tries it again.
const RECONNECT: Duration = Duration::from_secs(2);
/// How long Claude Code is given to end once told to, before it is killed.
const END_WAIT: Duration = Duration::from_secs(15);
/// How often the typist looks at the window while a message waits.
const TYPE_POLL: Duration = Duration::from_secs(1);
/// A draft left in the prompt box, unchanged this long, is taken out for a message and typed back after it.
const DRAFT_WAIT: Duration = Duration::from_secs(2 * 60);
/// How long a typed message has to show in `UserPromptSubmit`.
const TAKE_WAIT: Duration = Duration::from_secs(60);
/// How often one message is typed before it is given up.
const TYPE_TRIES: u32 = 2;
/// How much of a message given up the owner is shown.
const GIVEN_UP_SHOWN: usize = 120;
/// How long after it was typed a prompt with no mark may still be the message typed (its paste shown collapsed).
const IN_FLIGHT: Duration = Duration::from_secs(15);

/// The window's terminal and the host's link, as `otto chat` finds them: `~/.config/otto/assistant/window.json`.
pub fn window_path() -> PathBuf {
    crate::paths::config_dir().join("assistant/window.json")
}

/// Where Otto's window is: its tmux server's socket and its pane.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Place {
    pub socket: String,
    pub pane: String,
}

/// The window's place, as the daemon last wrote it.
pub fn place() -> Option<Place> {
    serde_json::from_slice(&std::fs::read(window_path()).ok()?).ok()
}

/// The daemon's word to a host after its start.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "control", rename_all = "camelCase")]
pub enum Control {
    /// End Claude Code, and wait for the next start.
    End,
    /// End Claude Code, and go: another host is Otto's, or Otto no longer runs in a window.
    Leave,
}

/// A host's word to the daemon.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "event", rename_all = "camelCase")]
pub enum HostEvent {
    Started { pid: u32 },
    Exited { code: Option<i32> },
}

/// A message waiting to be typed: its mark, its text and the turn it makes.
struct Typed {
    mark: u64,
    text: String,
    turn: Turn,
}

/// A host that connected: its pane, whether Claude Code already runs in it, and both ways of its line.
pub(super) struct Link {
    pane: Pane,
    running: bool,
    control: mpsc::UnboundedSender<String>,
    events: mpsc::UnboundedReceiver<HostEvent>,
}

impl Link {
    fn send(&self, line: &impl Serialize) {
        if let Ok(line) = serde_json::to_string(line) {
            let _ = self.control.send(line);
        }
    }
}

/// Otto's window, while the daemon runs.
pub(super) struct Window {
    /// The pane Claude Code runs in, while a session does.
    pane: Mutex<Option<Running>>,
    /// The messages not taken up yet, the first typed first; kept across a session's restart.
    queue: Mutex<VecDeque<Typed>>,
    queued: Signal,
    marks: AtomicU64,
    /// The mark of the last message a turn took up.
    taken: watch::Sender<u64>,
    /// Hosts that connected, for the session loop.
    hosts: mpsc::UnboundedSender<Link>,
    waiting: Mutex<mpsc::UnboundedReceiver<Link>>,
    /// The session's transcript, and where in it the running turn began.
    transcript: Mutex<(Option<PathBuf>, Option<u64>)>,
    /// The renewal's own message was taken up: its turn's end ends the session.
    handoff_taken: AtomicBool,
    /// The message typed last, until taken: its mark, its first line and when.
    in_flight: Mutex<Option<(u64, String, Instant)>>,
}

impl Default for Window {
    fn default() -> Self {
        let (hosts, waiting) = mpsc::unbounded_channel();
        Self {
            pane: Mutex::default(),
            queue: Mutex::default(),
            queued: Signal::new(),
            // Marks of an earlier daemon's messages may still be in the transcript: these start past them.
            marks: AtomicU64::new((now_ms() / 1000 % 1_000_000) as u64 * 10),
            taken: watch::channel(0).0,
            hosts,
            waiting: Mutex::new(waiting),
            transcript: Mutex::default(),
            handoff_taken: AtomicBool::new(false),
            in_flight: Mutex::default(),
        }
    }
}

impl Window {
    /// Queues `text` for the window; typed once the box is free.
    pub(super) async fn push(&self, text: String, turn: Turn) {
        let mark = self.marks.fetch_add(1, Ordering::Relaxed) + 1;
        self.queue.lock().await.push_back(Typed { mark, text, turn });
        self.queued.notify_one();
    }

    pub(super) async fn waiting(&self) -> usize {
        self.queue.lock().await.len()
    }

    /// The message whose mark a turn's prompt carries: taken off the queue, its turn handed back.
    async fn take(&self, mark: u64) -> Option<Turn> {
        let mut queue = self.queue.lock().await;
        let at = queue.iter().position(|typed| typed.mark == mark)?;
        let typed = queue.remove(at)?;
        drop(queue);
        if matches!(typed.turn, Turn::Daemon) {
            self.handoff_taken.store(true, Ordering::Relaxed);
        }
        let mut in_flight = self.in_flight.lock().await;
        if in_flight.as_ref().is_some_and(|(typed, ..)| *typed == mark) {
            *in_flight = None;
        }
        drop(in_flight);
        self.taken.send_replace(mark);
        Some(typed.turn)
    }

    /// The message just typed that a prompt with no mark is: one shown collapsed (`[Pasted text #1 +4 lines]`), or
    /// its words without their framing.
    async fn in_flight_of(&self, prompt: &str) -> Option<u64> {
        let in_flight = self.in_flight.lock().await;
        let (mark, first, _) = in_flight.as_ref().filter(|(_, first, at)| !first.is_empty() && at.elapsed() < IN_FLIGHT)?;
        (prompt.contains("[Pasted text") || prompt.contains(first.as_str())).then_some(*mark)
    }

    /// The pane Otto's session runs in now.
    pub(super) async fn running(&self) -> Option<Running> {
        self.pane.lock().await.clone()
    }
}

/// `text` with its mark: in its first line's framing (`[the owner, from phone #t12]`), else on a line before it.
pub fn marked(text: &str, mark: u64) -> String {
    let (first, rest) = text.split_once('\n').map_or((text, None), |(first, rest)| (first, Some(rest)));
    let first = first.trim_end();
    let framed = match first.strip_suffix(']') {
        Some(inside) if first.starts_with('[') => format!("{inside} #t{mark}]"),
        _ => return format!("[#t{mark}]\n{text}"),
    };
    match rest {
        Some(rest) => format!("{framed}\n{rest}"),
        None => framed,
    }
}

/// A prompt as it was typed: Claude Code gives a pasted one to its hooks inside `<pasted_content id="…">` …
/// `</pasted_content>` — every message the daemon types is a paste.
pub fn unwrapped(prompt: &str) -> &str {
    let trimmed = prompt.trim();
    let Some((_, body)) = trimmed.strip_prefix("<pasted_content").and_then(|rest| rest.split_once('>')) else {
        return trimmed;
    };
    body.strip_suffix("</pasted_content>").unwrap_or(body).trim()
}

/// The first line of a message's own words, its framing line (`[the owner, from …]`) passed over.
fn first_words(text: &str) -> String {
    let framing = |line: &str| line.starts_with('[') && line.ends_with(']');
    text.lines().map(str::trim).find(|line| !line.is_empty() && !framing(line)).unwrap_or_default().to_owned()
}

/// The mark a prompt's first line carries, as [`marked`] put it there.
pub fn mark_of(prompt: &str) -> Option<u64> {
    let first = unwrapped(prompt).lines().next()?.trim_end();
    let inside = first.strip_prefix('[')?.strip_suffix(']')?;
    let (_, mark) = inside.rsplit_once("#t")?;
    mark.parse().ok()
}

/// The permission hook's answer.
fn decision(allowed: bool) -> Value {
    let decision = if allowed {
        json!({ "behavior": "allow" })
    } else {
        json!({ "behavior": "deny", "message": "The owner did not allow this. Ask them, or find another way." })
    };
    json!({ "hookSpecificOutput": { "hookEventName": "PermissionRequest", "decision": decision } })
}

/// How the session went.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Ended {
    /// Claude Code exited by itself: a crash, the owner's `/exit`.
    Exited,
    /// Ended for its renewal: the next session starts afresh.
    Renewed,
    Stopped,
    /// The host's line went: its window is gone.
    HostGone,
}

/// Runs Otto in its window while the daemon runs.
pub(super) async fn run(daemon: Arc<Daemon>, config: Config) {
    log!("assistant: in a window of its own (tmux session {SESSION})");
    let mut hosts = daemon.assistant.window.waiting.lock().await;
    let mut link: Option<Link> = None;
    loop {
        daemon.assistant.forget_session(&daemon).await;
        if link.is_none() {
            link = daemon.window_host(&mut hosts, &config).await;
        }
        let Some(current) = link.as_mut() else {
            tokio::time::sleep(RESTART).await;
            continue;
        };
        let started = Instant::now();
        let resumed = std::fs::read_to_string(session_path()).ok().filter(|id| !id.trim().is_empty());
        let session = for_new_session(&config);
        let ended = match daemon.window_session(&session, current, resumed.as_deref(), &mut hosts).await {
            Ok(ended) => ended,
            Err(error) => {
                log!("assistant: {error:#}");
                Ended::Exited
            }
        };
        *daemon.assistant.window.pane.lock().await = None;
        daemon.assistant.forget_session(&daemon).await;
        log!("assistant: the session ended ({ended:?})");
        if ended == Ended::HostGone {
            link = None;
        }
        if ended == Ended::Exited && resumed.is_some() && started.elapsed() < QUICK_EXIT {
            log!("assistant: the session did not resume; starting afresh");
            let _ = std::fs::remove_file(session_path());
            continue;
        }
        tokio::time::sleep(RESTART).await;
    }
}

impl Daemon {
    /// Serves an `otto assistant host` under `tui`: its link handed to the session loop, its words read until it goes.
    pub(in crate::daemon) async fn serve_window_host(
        self: &Arc<Self>,
        connection: crate::socket::Connection,
        running: bool,
        tmux: Option<Pane>,
    ) -> Result<()> {
        let (mut from_host, mut to_host) = connection.split();
        let windowed = self.assistant.config.as_ref().is_some_and(Config::windowed);
        let Some(pane) = tmux.filter(|_| windowed) else {
            // A host of a window Otto no longer runs in (the mode changed), or one outside tmux.
            let line = serde_json::to_string(&Control::Leave)? + "\n";
            to_host.write_all(line.as_bytes()).await?;
            return Ok(());
        };
        let (control, mut controls) = mpsc::unbounded_channel::<String>();
        let (events_to, events) = mpsc::unbounded_channel();
        self.assistant.window.hosts.send(Link { pane, running, control, events }).ok().context("no session loop takes hosts")?;
        let writer = async {
            while let Some(line) = controls.recv().await {
                if to_host.write_all(format!("{line}\n").as_bytes()).await.is_err() {
                    break;
                }
            }
        };
        let reader = async {
            while let Ok(Some(line)) = from_host.next_line().await {
                match serde_json::from_str::<HostEvent>(&line) {
                    Ok(event) => {
                        let _ = events_to.send(event);
                    }
                    Err(error) => log!("assistant host: {error}: {line}"),
                }
            }
        };
        // Either ends the line: the host went, or the session loop let go of it — the host then comes back.
        tokio::select! {
            () = writer => {}
            () = reader => {}
        }
        Ok(())
    }

    /// A host for Otto's window: the one already running (a daemon restart), else one in a new window.
    async fn window_host(&self, hosts: &mut mpsc::UnboundedReceiver<Link>, config: &Config) -> Option<Link> {
        let socket = self.tmux_server().await?;
        // A host connected already, while no session ran.
        if let Ok(link) = hosts.try_recv() {
            self.end_hosts(&socket, Some(&link.pane)).await;
            return Some(self.window_found(&socket, link));
        }
        if !host_panes(&socket).await.is_empty() {
            if let Ok(Some(link)) = tokio::time::timeout(ADOPT_WAIT, hosts.recv()).await {
                self.end_hosts(&socket, Some(&link.pane)).await;
                return Some(self.window_found(&socket, link));
            }
            // Hosts that do not come back are the old kind, each holding a session of its own: ended.
            self.end_hosts(&socket, None).await;
        }
        let cwd = crate::daemon::expand(&config.cwd).display().to_string();
        let pane = match Pane::open_in(&socket, &cwd, Some(SESSION)).await {
            Ok(pane) => pane,
            Err(error) => {
                log!("assistant: opening Otto's window: {error:#}");
                return None;
            }
        };
        let binary = std::env::current_exe().ok()?.display().to_string();
        let line = format!("exec {} assistant host", crate::daemon::switch::quoted(&binary));
        if !pane.run_at_shell(&line).await.unwrap_or(false) {
            log!("assistant: Otto's window is not at its shell");
            return None;
        }
        match tokio::time::timeout(HOST_WAIT, hosts.recv()).await {
            Ok(Some(link)) => Some(self.window_found(&socket, link)),
            _ => {
                log!("assistant: the host in Otto's window did not connect");
                let _ = pane.kill().await;
                None
            }
        }
    }

    /// The host's window written where `otto chat` finds it.
    fn window_found(&self, socket: &str, link: Link) -> Link {
        let place = Place { socket: socket.to_owned(), pane: link.pane.id.clone() };
        let written = serde_json::to_vec(&place).map_err(anyhow::Error::from).and_then(|json| {
            std::fs::create_dir_all(window_path().parent().context("no folder")?)?;
            Ok(crate::paths::write_atomic(&window_path(), &json)?)
        });
        if let Err(error) = written {
            log!("assistant: {}: {error:#}", window_path().display());
        }
        log!("assistant: Otto's window is pane {}{}", link.pane.id, if link.running { ", its session running" } else { "" });
        link
    }

    /// Ends every host's window but `keep`'s: each holds a session of Otto's of its own.
    pub(super) async fn end_hosts(&self, socket: &str, keep: Option<&Pane>) {
        for pane in host_panes(socket).await {
            if keep.is_some_and(|keep| keep.same(&pane)) {
                continue;
            }
            log!("assistant: a host left from before, in pane {}, ended", pane.id);
            if let Err(error) = pane.kill().await {
                log!("assistant: ending pane {}: {error:#}", pane.id);
            }
        }
    }

    /// One session in the window, from its start (or its adoption) to its end.
    async fn window_session(
        self: &Arc<Self>,
        config: &Config,
        link: &mut Link,
        resumed: Option<&str>,
        hosts: &mut mpsc::UnboundedReceiver<Link>,
    ) -> Result<Ended> {
        self.assistant.set_state(self, AssistantState::Starting).await;
        let config = self.pin_session(config, resumed).await?;
        if link.running {
            // Adopted: Claude Code went on while the daemon restarted.
            link.running = false;
            self.assistant.status.lock().await.session_id = resumed.map(|id| id.trim().to_owned());
            log!("assistant: Otto's session went on in its window: {}", resumed.unwrap_or("-"));
        } else {
            let (program, mut args, env, cwd) = self.command(&config, resumed)?;
            if resumed.is_some()
                && let Ok(saved) = std::fs::read_to_string(vault_prompt_path())
            {
                fill_saved(&mut args, &saved);
            }
            link.send(&Reply::HostStart { program, args, env, cwd, window: true });
            match tokio::time::timeout(HOST_WAIT, link.events.recv()).await {
                Ok(Some(HostEvent::Started { pid })) => log!("assistant: session {} in its window (pid {pid})", resumed.map_or("new", str::trim)),
                Ok(Some(HostEvent::Exited { code })) => {
                    log!("assistant: Claude Code exited at its start ({code:?})");
                    return Ok(Ended::Exited);
                }
                Ok(None) => return Ok(Ended::HostGone),
                Err(_) => {
                    log!("assistant: the host did not start Claude Code");
                    return Ok(Ended::HostGone);
                }
            }
        }
        let running = link.pane.clone().running().await.context("Otto's window runs nothing")?;
        *self.assistant.window.pane.lock().await = Some(running.clone());
        self.assistant.set_state(self, AssistantState::Idle).await;
        let typist = tokio::spawn(self.clone().type_messages(running));
        let ended = self.window_turns(link, hosts).await;
        typist.abort();
        Ok(ended)
    }

    /// The session's life, once it runs: until it exits, is renewed or stopped, or its host goes.
    async fn window_turns(self: &Arc<Self>, link: &mut Link, hosts: &mut mpsc::UnboundedReceiver<Link>) -> Ended {
        let window = &self.assistant.window;
        let mut handoff: Option<tokio::time::Instant> = None;
        let mut check = tokio::time::interval(Duration::from_secs(1));
        loop {
            tokio::select! {
                event = link.events.recv() => match event {
                    None => return Ended::HostGone,
                    Some(HostEvent::Exited { code }) => {
                        log!("assistant: Claude Code exited ({code:?})");
                        return Ended::Exited;
                    }
                    Some(HostEvent::Started { .. }) => {}
                },
                Some(other) = hosts.recv() => {
                    log!("assistant: a second host, in pane {}, sent away", other.pane.id);
                    other.send(&Control::Leave);
                }
                () = self.assistant.renew.notified(), if handoff.is_none() => {
                    window.handoff_taken.store(false, Ordering::Relaxed);
                    match self.hand_off().await {
                        Some(()) => handoff = Some(tokio::time::Instant::now() + super::HANDOFF_WAIT),
                        None => return self.end_window(link, Ended::Renewed).await,
                    }
                }
                _ = check.tick(), if handoff.is_some() => {
                    let done = window.handoff_taken.load(Ordering::Relaxed)
                        && self.assistant.turn.lock().await.is_none()
                        && window.waiting().await == 0;
                    if done {
                        return self.end_window(link, Ended::Renewed).await;
                    }
                    if handoff.is_some_and(|deadline| tokio::time::Instant::now() >= deadline) {
                        log!("assistant: no handoff in time; renewing anyway");
                        return self.end_window(link, Ended::Renewed).await;
                    }
                }
                () = self.assistant.stop.notified() => return self.end_window(link, Ended::Stopped).await,
            }
        }
    }

    /// Tells the host to end Claude Code and waits for it: `how`, or `HostGone` when the host went instead.
    async fn end_window(&self, link: &mut Link, how: Ended) -> Ended {
        if how == Ended::Renewed {
            let _ = std::fs::remove_file(session_path());
        }
        link.send(&Control::End);
        let deadline = tokio::time::Instant::now() + END_WAIT + Duration::from_secs(5);
        loop {
            match tokio::time::timeout_at(deadline, link.events.recv()).await {
                Ok(Some(HostEvent::Exited { .. })) => return how,
                Ok(Some(HostEvent::Started { .. })) => {}
                Ok(None) | Err(_) => return Ended::HostGone,
            }
        }
    }

    /// The typist: the queue's first message typed into the window whenever its prompt box is idle and empty.
    async fn type_messages(self: Arc<Self>, running: Running) {
        let window = &self.assistant.window;
        // A draft seen in the box, and since when unchanged; a draft taken out, to type back.
        let mut draft: Option<(String, Instant)> = None;
        let mut given_back: Option<String> = None;
        let mut tries: (u64, u32) = (0, 0);
        loop {
            let next = window.queue.lock().await.front().map(|typed| (typed.mark, typed.text.clone()));
            let Some((mark, text)) = next else {
                if let Some(text) = given_back.take()
                    && let Some(pane) = running.pane.clone().running().await
                {
                    give_back(&pane, &text).await;
                }
                window.queued.notified().await;
                continue;
            };
            tokio::time::sleep(TYPE_POLL).await;
            // What the pane runs, as tmux names it now: the host, or Claude Code when it takes the terminal over.
            let Some(pane) = running.pane.clone().running().await else { continue };
            if !matches!(pane.turn().await, tmux::Turn::Idle) {
                continue;
            }
            if let Some(now) = pane.peek_typed().await.ok().as_deref().and_then(tmux::prompt_text) {
                match &draft {
                    Some((held, since)) if *held == now && since.elapsed() >= DRAFT_WAIT => {}
                    Some((held, _)) if *held == now => continue,
                    _ => {
                        draft = Some((now, Instant::now()));
                        continue;
                    }
                }
                match pane.clear_prompt().await {
                    Ok(cleared) => {
                        log!("assistant: a draft left in Otto's window taken out for a message; it is typed back after");
                        given_back = cleared.or(given_back);
                    }
                    Err(error) => {
                        log!("assistant: Otto's prompt box: {error:#}");
                        draft = None;
                        continue;
                    }
                }
            }
            draft = None;
            if tries.0 != mark {
                tries = (mark, 0);
            }
            if tries.1 >= TYPE_TRIES {
                self.given_up(mark, &text).await;
                continue;
            }
            tries.1 += 1;
            let first = first_words(&text);
            *window.in_flight.lock().await = Some((mark, first, Instant::now()));
            match pane.type_line(&marked(&text, mark)).await {
                Ok(true) => {}
                Ok(false) => continue,
                Err(error) => {
                    log!("assistant: typing into Otto's window: {error:#}");
                    continue;
                }
            }
            if !self.taken(&pane, mark).await {
                continue;
            }
            if let Some(text) = given_back.take() {
                give_back(&pane, &text).await;
            }
        }
    }

    /// Whether the message typed with `mark` was taken up — its prompt hook came, or the screen says so without it.
    async fn taken(&self, pane: &Running, mark: u64) -> bool {
        let window = &self.assistant.window;
        let mut taken = window.taken.subscribe();
        if tokio::time::timeout(TAKE_WAIT, taken.wait_for(|last| *last >= mark)).await.is_ok() {
            return true;
        }
        match pane.turn().await {
            // A turn runs, or a dialog shows: it was taken, and its hook lost.
            tmux::Turn::Running | tmux::Turn::Unknown => {
                log!("assistant: a message was taken up in Otto's window without its prompt hook");
                if let Some(turn) = window.take(mark).await {
                    self.turn_taken(turn).await;
                }
                true
            }
            // Its turn ran and ended, its hook lost: the transcript has the prompt with its mark.
            tmux::Turn::Idle if self.in_transcript(mark).await => {
                log!("assistant: a message was taken up and answered in Otto's window without its prompt hook");
                window.take(mark).await;
                true
            }
            // Still in the box: its Enter was lost.
            tmux::Turn::Idle if pane.peek_typed().await.ok().as_deref().and_then(tmux::prompt_text).is_some() => {
                let _ = pane.press("Enter").await;
                tokio::time::timeout(TAKE_WAIT, taken.wait_for(|last| *last >= mark)).await.is_ok()
            }
            tmux::Turn::Idle => false,
        }
    }

    /// Whether Otto's transcript has the prompt typed with `mark`.
    async fn in_transcript(&self, mark: u64) -> bool {
        let path = self.assistant.window.transcript.lock().await.0.clone();
        path.is_some_and(|path| crate::daemon::transcript::prompted(&path, &format!("#t{mark}]")))
    }

    /// A message typed [`TYPE_TRIES`] times that no turn took up: dropped, and the owner told.
    async fn given_up(&self, mark: u64, text: &str) {
        self.assistant.window.take(mark).await;
        let shown: String = text.chars().take(GIVEN_UP_SHOWN).collect();
        log!("assistant: a message typed into Otto's window twice was not taken up; dropped: {shown}");
        let note = format!("A message to Otto did not reach its window and was dropped: «{shown}…». Send it again.");
        if let Err(error) = self.tell_owner(&note).await {
            log!("assistant: {error:#}");
        }
    }

    /// A turn took up a message: it answers that message now; the one it took over from has said all it says.
    async fn turn_taken(&self, turn: Turn) {
        if let Some(before) = self.assistant.turn.lock().await.replace(turn) {
            self.event_answered(&before).await;
        }
        self.assistant.set_state(self, AssistantState::Working).await;
    }

    /// A hook of Otto's own session in its window.
    pub(in crate::daemon) async fn window_hook(
        self: &Arc<Self>,
        event: &str,
        input: Value,
        closed: impl Future<Output = ()>,
    ) -> Result<Option<Value>> {
        let text = |key: &str| input.get(key).and_then(Value::as_str).unwrap_or_default().to_owned();
        if let Some(path) = input["transcript_path"].as_str().filter(|path| !path.is_empty()) {
            self.assistant.window.transcript.lock().await.0 = Some(PathBuf::from(path));
        }
        match event {
            "SessionStart" => {
                self.window_started(&text("session_id"), &text("source")).await;
                Ok(None)
            }
            "UserPromptSubmit" => self.window_prompt(&text("prompt")).await,
            "PreToolUse" => {
                self.tool_called(&text("tool_name"), &input["tool_input"]).await;
                Ok(None)
            }
            "PermissionRequest" => self.window_permission(&input, closed).await,
            "Stop" | "StopFailure" => {
                self.window_turn_end(event, &input).await;
                Ok(None)
            }
            _ => Ok(None),
        }
    }

    async fn window_started(&self, session_id: &str, source: &str) {
        if session_id.is_empty() {
            return;
        }
        let _ = std::fs::create_dir_all(session_path().parent().unwrap_or(Path::new("")));
        let _ = std::fs::write(session_path(), session_id);
        let status = {
            let mut status = self.assistant.status.lock().await;
            if source == "clear" {
                log!("assistant: Otto's window was cleared: session {session_id} is new");
                status.used = 0;
                status.context = None;
                status.tokens = None;
                *self.assistant.spent.lock().unwrap() = crate::daemon::spend::Spend::default();
            }
            status.session_id = Some(session_id.to_owned());
            if matches!(status.state, None | Some(AssistantState::Starting | AssistantState::Stopped)) {
                status.state = Some(AssistantState::Idle);
            }
            status.clone()
        };
        self.write_assistant(&status).await;
    }

    /// A prompt the session took up: the daemon's message by its mark, or the owner's own words typed in the window —
    /// archived, shown on the phone, and framed for Otto by the hook's context.
    async fn window_prompt(self: &Arc<Self>, prompt: &str) -> Result<Option<Value>> {
        let window = &self.assistant.window;
        {
            let mut transcript = window.transcript.lock().await;
            let offset = transcript.0.as_ref().and_then(|path| std::fs::metadata(path).ok()).map(|file| file.len());
            transcript.1 = offset;
        }
        if let Some(mark) = mark_of(prompt).or(window.in_flight_of(prompt).await) {
            // A mark no message here holds: typed by the daemon before it restarted; answered in the main chat.
            let turn = window.take(mark).await.unwrap_or_default();
            self.turn_taken(turn).await;
            return Ok(None);
        }
        let words = unwrapped(prompt);
        // A command of Claude Code's own, typed by the owner: no message of theirs, and maybe no turn.
        if words.is_empty() || words.starts_with('/') {
            return Ok(None);
        }
        let entry = self.assistant.archive.add_owner(words, None, "terminal", None, None).await?;
        self.assistant.owner_wrote_at.store(entry.at, Ordering::Relaxed);
        let message = self.chat_message(&entry, "You · terminal".to_owned()).await;
        // The phone's copy waits for the database; the hook does not.
        let daemon = self.clone();
        tokio::spawn(async move {
            if let Err(error) = daemon.deliver(&message, false).await {
                log!("assistant: the owner's words in Otto's window not shown on the phone: {error:#}");
            }
        });
        let (waiting, handled) = self.assistant.batch.lock().await.for_owner();
        if let Some(message) = waiting {
            self.send_events(message).await;
        }
        self.turn_taken(Turn::Owner(None, None, None)).await;
        self.assistant.set_typing(self, true).await;
        let context = triage::owner_text("[the owner, from terminal]".to_owned(), &handled);
        Ok(Some(json!({ "hookSpecificOutput": { "hookEventName": "UserPromptSubmit", "additionalContext": context } })))
    }

    /// Otto's tool call that asks: the policy, else the owner — on the phone while the window shows its own dialog.
    async fn window_permission(self: &Arc<Self>, input: &Value, closed: impl Future<Output = ()>) -> Result<Option<Value>> {
        let tool = input["tool_name"].as_str().unwrap_or_default().to_owned();
        let tool_input = &input["tool_input"];
        if tool == QUESTION_TOOL {
            let session = self.otto_session().await;
            return self.ask_permission(&session, input, false, closed).await;
        }
        let vault = self.assistant.config.as_ref().map(|config| crate::daemon::expand(&config.cwd)).unwrap_or_default();
        let own = crate::paths::config_dir().join("assistant");
        if self.assistant.config.as_ref().is_some_and(|config| config.permissions == Permissions::Bypass)
            || matches!(policy::decide(&tool, tool_input, &vault, &own), policy::Decision::Allow)
        {
            return Ok(Some(decision(true)));
        }
        Ok(self.ask_owner(&tool, tool_input, closed).await.map(decision))
    }

    /// A turn's end: its answers, read from the transcript since its prompt, then the turn ended as under `stream`.
    async fn window_turn_end(self: &Arc<Self>, event: &str, input: &Value) {
        let (path, offset) = {
            let mut transcript = self.assistant.window.transcript.lock().await;
            (transcript.0.clone(), transcript.1.take())
        };
        let last = input["last_assistant_message"].as_str().map(str::trim).filter(|text| !text.is_empty()).map(str::to_owned);
        let read = match path.clone() {
            Some(path) => tokio::task::spawn_blocking(move || crate::daemon::transcript::turn_since(&path, offset)).await.unwrap_or_default(),
            None => Vec::new(),
        };
        let error = match event {
            "StopFailure" => {
                let said = input["error_details"].as_str().map(str::to_owned).or_else(|| last.clone()).unwrap_or_default();
                Some((input["error"].as_str().unwrap_or("unknown").to_owned(), said))
            }
            _ => crate::daemon::transcript::api_error(path.as_deref(), last.as_deref()).map(|error| (error, last.clone().unwrap_or_default())),
        };
        let mut answers = Vec::new();
        let mut used = 0;
        for entry in &read {
            if entry["type"] != "assistant" || entry["isApiErrorMessage"] == true {
                continue;
            }
            self.assistant.spent.lock().unwrap().add_entry(entry);
            let usage = &entry["message"]["usage"];
            let tokens: i64 = ["input_tokens", "cache_creation_input_tokens", "cache_read_input_tokens"]
                .iter()
                .filter_map(|key| usage[key].as_i64())
                .sum();
            if tokens > 0 {
                used = tokens;
            }
            for block in entry["message"]["content"].as_array().into_iter().flatten() {
                if block["type"] == "text"
                    && let Some(text) = block["text"].as_str().map(str::trim).filter(|text| !text.is_empty())
                {
                    answers.push(text.to_owned());
                }
            }
        }
        // The transcript may lag the hook: its last words are in the hook's input.
        if error.is_none()
            && let Some(last) = last
            && !answers.join("\n\n").contains(&last)
        {
            answers.push(last);
        }
        for answer in &answers {
            self.otto_says(answer).await;
        }
        {
            let spent = self.assistant.spent.lock().unwrap().total;
            let mut status = self.assistant.status.lock().await;
            if spent > 0 {
                status.tokens = Some(spent);
            }
            if used > 0 {
                status.used = used;
            }
            if let Some(error) = &error {
                status.api_error = Some(error.clone());
            }
        }
        self.on_turn_end(&json!({ "is_error": error.is_some() })).await;
    }

    /// Otto's status line: its model and its context.
    pub(in crate::daemon) async fn window_status_line(&self, input: &Value) {
        let status = {
            let mut status = self.assistant.status.lock().await;
            if let Some(context) = input.pointer("/context_window/used_percentage").and_then(Value::as_f64) {
                status.context = Some(context.round() as i64);
            }
            if let Some(window) = input.pointer("/context_window/context_window_size").and_then(Value::as_i64).filter(|size| *size > 0) {
                status.window = Some(window);
            }
            if let Some(model) = input.pointer("/model/id").and_then(Value::as_str) {
                status.model = Some(model.to_owned());
            }
            status.clone()
        };
        self.write_assistant(&status).await;
    }

    /// Stops Otto's turn in its window, as Esc does.
    pub(super) async fn interrupt_window(&self) -> Result<()> {
        let pane = self.assistant.window.running().await.context("Otto's window runs no session now")?;
        let pane = pane.pane.running().await.context("Otto's window runs nothing")?;
        if !pane.press("Escape").await? {
            bail!("Otto's window no longer runs its session");
        }
        Ok(())
    }

    /// Otto's own window while `session_id` runs in it, for its screen: watched, and typed into, as an agent's. A local
    /// Otto's is this Mac's alone.
    pub(in crate::daemon) async fn otto_window(&self, session_id: &str) -> Option<Running> {
        if self.assistant.is_local() || self.assistant.session_id().await.as_deref() != Some(session_id) {
            return None;
        }
        self.assistant.window.running().await
    }

    /// Otto's session `session_id` in `pane`, as its start leaves them.
    #[cfg(test)]
    pub(in crate::daemon) async fn otto_runs_in(&self, session_id: &str, pane: Running) {
        self.assistant.status.lock().await.session_id = Some(session_id.to_owned());
        *self.assistant.window.pane.lock().await = Some(pane);
    }

    /// Whether a session in `pane` is Otto's, under `tui`: no agent of the owner's.
    pub(in crate::daemon) async fn is_otto(&self, session_id: &str, pane: &Pane) -> bool {
        if self.assistant.session_id().await.as_deref() == Some(session_id) {
            return true;
        }
        let window = self.assistant.window.pane.lock().await;
        window.as_ref().is_some_and(|running| running.pane.same(pane))
            || place().is_some_and(|place| place.pane == pane.id && std::fs::canonicalize(&place.socket).ok() == std::fs::canonicalize(&pane.socket).ok())
    }
}

/// Types a draft back into the box, without sending it, once the box shows.
async fn give_back(pane: &Running, text: &str) {
    for _ in 0..30 {
        if !matches!(pane.turn().await, tmux::Turn::Unknown) {
            if let Err(error) = pane.type_text(text).await {
                log!("assistant: a draft not typed back into Otto's window: {error:#}");
            }
            return;
        }
        tokio::time::sleep(TYPE_POLL).await;
    }
    log!("assistant: a draft not typed back: Otto's window showed no prompt box");
}

/// The panes of `socket`'s server whose process is an `otto assistant host`.
async fn host_panes(socket: &str) -> Vec<Pane> {
    let Some(tmux) = crate::paths::program("tmux") else { return Vec::new() };
    let Ok(output) = tokio::process::Command::from(crate::tmux::command(&tmux))
        .args(["-S", socket, "list-panes", "-a", "-F", "#{pane_id} #{pane_pid}"])
        .env_remove("TMUX")
        .kill_on_drop(true)
        .output()
        .await
    else {
        return Vec::new();
    };
    let panes: Vec<(String, String)> = String::from_utf8_lossy(&output.stdout)
        .lines()
        .filter_map(|line| line.split_once(' ').map(|(pane, pid)| (pane.to_owned(), pid.trim().to_owned())))
        .collect();
    if panes.is_empty() {
        return Vec::new();
    }
    let pids = panes.iter().map(|(_, pid)| pid.as_str()).collect::<Vec<_>>().join(",");
    let Ok(listed) = tokio::process::Command::new("ps").args(["-o", "pid=,command=", "-p", &pids]).kill_on_drop(true).output().await else {
        return Vec::new();
    };
    hosts_among(panes, &String::from_utf8_lossy(&listed.stdout)).into_iter().map(|id| Pane { socket: socket.to_owned(), id }).collect()
}

/// Of `panes` (id, process), those whose process `ps` (`pid command`, a line each) lists as a host.
fn hosts_among(panes: Vec<(String, String)>, ps: &str) -> Vec<String> {
    let hosts: Vec<&str> = ps
        .lines()
        .filter_map(|line| line.trim().split_once(' '))
        .filter(|(_, command)| is_host(command.trim()))
        .map(|(pid, _)| pid)
        .collect();
    panes.into_iter().filter(|(_, pid)| hosts.contains(&pid.as_str())).map(|(id, _)| id).collect()
}

/// Whether a command line is `otto assistant host`'s.
fn is_host(command: &str) -> bool {
    let mut words = command.split_whitespace();
    let program = words.next().unwrap_or_default();
    (program == "otto" || program.ends_with("/otto")) && words.next() == Some("assistant") && words.next() == Some("host")
}

// --- The host: `otto assistant host` in Otto's window -------------------------------------------------------------

/// Under `tui`: runs Claude Code on this window's terminal whenever the daemon says, and comes back to the daemon
/// whenever it goes — Claude Code running on meanwhile.
pub async fn host(first: (Reader, Writer), start: Reply) -> Result<()> {
    // The keys go to Claude Code; a signal from the terminal never ends the host under it.
    let mut interrupts = tokio::signal::unix::signal(tokio::signal::unix::SignalKind::interrupt())?;
    tokio::spawn(async move { while interrupts.recv().await.is_some() {} });
    let tmux = Pane::from_env();
    let mut child: Option<tokio::process::Child> = None;
    let mut line = Some(first);
    let mut pending = Some(start);
    loop {
        let Some((mut from, mut to)) = line.take() else {
            // The daemon went: tried again, Claude Code going on.
            if child.is_none() {
                println!("Waiting for Otto's daemon…");
            }
            loop {
                let exited = tokio::select! {
                    () = tokio::time::sleep(RECONNECT) => None,
                    status = wait(&mut child) => Some(status),
                };
                if let Some(status) = exited {
                    child = None;
                    say_exit(status.ok().and_then(|status| status.code()));
                }
                let request = Request::AssistantHost { running: child.is_some(), tmux: tmux.clone() };
                if let Ok(again) = Call::start(&request).await {
                    line = Some(again.split());
                    break;
                }
            }
            continue;
        };
        if let Some(start) = pending.take() {
            child = start_claude(start, &mut to).await;
        }
        loop {
            enum Next {
                Line(Option<String>),
                Exit(Option<i32>),
            }
            let next = tokio::select! {
                line = from.next_line() => Next::Line(line.ok().flatten()),
                status = wait(&mut child) => Next::Exit(status.ok().and_then(|status| status.code())),
            };
            match next {
                Next::Exit(code) => {
                    child = None;
                    say_exit(code);
                    let line = serde_json::to_string(&HostEvent::Exited { code })? + "\n";
                    if to.write_all(line.as_bytes()).await.is_err() {
                        break;
                    }
                }
                Next::Line(None) => break,
                Next::Line(Some(line)) => {
                    if let Ok(start @ Reply::HostStart { .. }) = serde_json::from_str::<Reply>(&line) {
                        if child.is_none() {
                            child = start_claude(start, &mut to).await;
                        }
                        continue;
                    }
                    match serde_json::from_str::<Control>(&line) {
                        Ok(Control::End) => end_claude(&mut child).await,
                        Ok(Control::Leave) => {
                            end_claude(&mut child).await;
                            println!("This window is no longer Otto's.");
                            return Ok(());
                        }
                        Err(_) => {}
                    }
                }
            }
        }
    }
}

/// Starts Claude Code as the daemon said, on this terminal; tells the daemon it started, or that it could not.
async fn start_claude(start: Reply, to: &mut Writer) -> Option<tokio::process::Child> {
    let Reply::HostStart { program, mut args, env, cwd, .. } = start else { return None };
    // A new session's vault prompt, kept for its resumes; a resume's came filled.
    if let Some(vault) = fill_vault(&mut args, Path::new(&cwd), true) {
        let path = vault_prompt_path();
        if let Err(error) = crate::paths::write_atomic(&path, vault.as_bytes()) {
            eprintln!("{}: {error}", path.display());
        }
    }
    debug_assert!(!args.iter().any(|arg| arg.contains(VAULT_MARKER)));
    // An interactive start asks whether the folder is trusted; this terminal may read the vault to say it is.
    let directory = env.iter().find(|(key, _)| key == "CLAUDE_CONFIG_DIR").map(|(_, directory)| PathBuf::from(directory));
    let directory = directory.unwrap_or_else(crate::accounts::default_dir);
    if let Err(error) = super::start::trust(&directory, Path::new(&cwd), &crate::accounts::home()) {
        eprintln!("trusting {cwd}: {error:#}");
    }
    println!("\n── Otto's session · {} ──\n", chrono::Local::now().format("%Y-%m-%d %H:%M"));
    let spawned = tokio::process::Command::new(&program).args(&args).env_remove("CLAUDE_CONFIG_DIR").envs(env).current_dir(&cwd).kill_on_drop(true).spawn();
    let (event, child) = match spawned {
        Ok(child) => (HostEvent::Started { pid: child.id().unwrap_or_default() }, Some(child)),
        Err(error) => {
            eprintln!("starting {program}: {error}");
            (HostEvent::Exited { code: None }, None)
        }
    };
    if let Ok(line) = serde_json::to_string(&event) {
        let _ = to.write_all(format!("{line}\n").as_bytes()).await;
    }
    child
}

/// Ends Claude Code: asked first, killed after [`END_WAIT`].
async fn end_claude(child: &mut Option<tokio::process::Child>) {
    let Some(running) = child.as_mut() else { return };
    if let Some(pid) = running.id() {
        let _ = tokio::process::Command::new("kill").args(["-TERM", &pid.to_string()]).status().await;
    }
    if tokio::time::timeout(END_WAIT, running.wait()).await.is_err() {
        let _ = running.kill().await;
    }
}

async fn wait(child: &mut Option<tokio::process::Child>) -> std::io::Result<std::process::ExitStatus> {
    match child {
        Some(child) => child.wait().await,
        None => std::future::pending().await,
    }
}

fn say_exit(code: Option<i32>) {
    let how = code.map_or_else(|| "by a signal".to_owned(), |code| format!("with {code}"));
    println!("\n── Otto's session ended {how}; the daemon starts it again ──");
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_message_s_mark_goes_in_its_framing_and_comes_back_from_its_prompt() {
        let framed = marked("[the owner, from phone]\nhello\nthere", 12);
        assert_eq!(framed, "[the owner, from phone #t12]\nhello\nthere");
        assert_eq!(mark_of(&framed), Some(12));
        let event = marked("[otto-event] 2 events\n1. …", 7);
        assert_eq!(event, "[otto-event] 2 events\n1. …".replacen("[otto-event] 2 events", "[#t7]\n[otto-event] 2 events", 1));
        assert_eq!(mark_of(&event), Some(7));
        assert_eq!(marked("[otto-renew] Your session", 3), "[#t3]\n[otto-renew] Your session");
        assert_eq!(mark_of("[the owner, from terminal]\nhi"), None);
        assert_eq!(mark_of("no framing #t5]"), None);
        assert_eq!(mark_of("  [the owner, from Misty Heron #t40]"), Some(40));
    }

    /// As Claude Code gave it to the hook on 2026-11-29: the paste inside `<pasted_content>`.
    #[test]
    fn a_pasted_prompt_s_mark_is_found_inside_its_wrapper() {
        let prompt = "<pasted_content id=\"660b\">\n[the owner, from Mac, in session 43be #t9611661]\nTest: reply ok.\n</pasted_content>";
        assert_eq!(mark_of(prompt), Some(9611661));
        assert_eq!(unwrapped(prompt), "[the owner, from Mac, in session 43be #t9611661]\nTest: reply ok.");
        assert_eq!(unwrapped("  typed by hand  "), "typed by hand");
        assert_eq!(first_words("[the owner, from Mac, in session 43be]\n\nTest: reply ok.\nmore"), "Test: reply ok.");
        assert_eq!(first_words("[otto-event] a worker finished"), "[otto-event] a worker finished");
    }

    #[test]
    fn the_hosts_are_the_panes_whose_process_is_one() {
        let panes = vec![("%1".to_owned(), "11".to_owned()), ("%2".to_owned(), "22".to_owned()), ("%3".to_owned(), "33".to_owned())];
        let ps = "   11 -zsh\n   22 /Users/x/.cargo/bin/otto assistant host\n   33 /Users/x/.local/bin/claude --resume s1\n";
        assert_eq!(hosts_among(panes, ps), ["%2"]);
    }

    /// Otto's window opens in its own session even beside `Otto workers`, which `Otto:` alone would be taken for.
    #[tokio::test]
    async fn otto_s_window_opens_in_its_own_session_not_the_workers() {
        let Some(tmux) = crate::paths::program("tmux") else { return };
        let socket = format!("/tmp/otto-window-{}.sock", std::process::id());
        struct Server(PathBuf, String);
        impl Drop for Server {
            fn drop(&mut self) {
                let _ = std::process::Command::new(&self.0).arg("-S").arg(&self.1).arg("kill-server").output();
                let _ = std::fs::remove_file(&self.1);
            }
        }
        let _server = Server(tmux.clone(), socket.clone());
        let run = |args: &[&str]| {
            let output = std::process::Command::new(&tmux).arg("-S").arg(&socket).args(args).env_remove("TMUX").output().unwrap();
            String::from_utf8_lossy(&output.stdout).trim().to_owned()
        };
        run(&["-f", "/dev/null", "new-session", "-d", "-s", "Otto workers", "cat"]);
        let pane = Pane::open_in(&socket, "/tmp", Some(SESSION)).await.unwrap();
        let session = run(&["display-message", "-p", "-t", &pane.id, "#{session_name}"]);
        assert_eq!(session, SESSION);
        assert_eq!(run(&["list-windows", "-t", "=Otto workers", "-F", "#{window_id}"]).lines().count(), 1, "the workers' untouched");
        // `otto chat`'s own session, grouped with Otto's: Otto's window in it.
        run(&["new-session", "-d", "-t", &format!("={SESSION}"), "-s", "otto-chat-1"]);
        let shown = run(&["list-panes", "-s", "-t", "=otto-chat-1", "-F", "#{pane_id}"]);
        assert_eq!(shown, pane.id);
        let second = Pane::open_in(&socket, "/tmp", Some(SESSION)).await.unwrap();
        let otto = run(&["list-panes", "-s", "-t", &format!("={SESSION}"), "-F", "#{pane_id}"]);
        assert_eq!(otto.lines().collect::<Vec<_>>(), [pane.id.as_str(), second.id.as_str()], "a window in it, once it is there");
        assert_eq!(run(&["list-windows", "-t", "=Otto workers", "-F", "#{window_id}"]).lines().count(), 1);
    }

    /// A stand-in for Claude Code's screen: its prompt box, idle; what is typed and sent, written to a file.
    const FAKE_CLAUDE: &str = r#"
import select, sys
out = sys.argv[1]
def box():
    sys.stdout.write("\x1b[2J\x1b[H" + "\u2500" * 40 + "\n\u276f \n" + "\u2500" * 40 + "\n  ? for shortcuts\n")
    sys.stdout.flush()
box()
lines = []
while True:
    ready, _, _ = select.select([sys.stdin], [], [], 0.8)
    if ready:
        line = sys.stdin.readline()
        if not line:
            break
        lines.append(line.rstrip("\n"))
    elif lines:
        # A pause after the last line: sent, as Enter sends a prompt.
        with open(out, "a") as file:
            file.write("\n".join(lines) + "\n---\n")
        lines = []
        box()
"#;

    /// The typist types the queue's first message into an idle, empty prompt box with its mark, and it is taken once
    /// its prompt hook comes back with that mark.
    #[tokio::test]
    async fn the_typist_types_a_message_with_its_mark_into_an_idle_box() {
        let (Some(tmux), Some(python)) = (crate::paths::program("tmux"), crate::paths::program("python3")) else { return };
        let (daemon, _database, base) = windowed("typist").await;
        let socket = format!("/tmp/otto-typist-{}.sock", std::process::id());
        struct Server(PathBuf, String);
        impl Drop for Server {
            fn drop(&mut self) {
                let _ = std::process::Command::new(&self.0).arg("-S").arg(&self.1).arg("kill-server").output();
                let _ = std::fs::remove_file(&self.1);
            }
        }
        let _server = Server(tmux.clone(), socket.clone());
        let script = base.join("claude.py");
        let received = base.join("received.txt");
        std::fs::write(&script, FAKE_CLAUDE).unwrap();
        let command = format!("{} -u {} {}", python.display(), script.display(), received.display());
        let output = std::process::Command::new(&tmux)
            .arg("-S").arg(&socket)
            .args(["-f", "/dev/null", "new-session", "-d", "-s", SESSION, "-x", "120", "-y", "30", "-P", "-F", "#{pane_id}", &command])
            .env_remove("TMUX")
            .output()
            .unwrap();
        let pane = Pane { socket: socket.clone(), id: String::from_utf8_lossy(&output.stdout).trim().to_owned() };
        let mut running = None;
        for _ in 0..40 {
            running = pane.clone().running().await;
            if running.as_ref().is_some_and(|running| running.program.to_lowercase().starts_with("python")) {
                break;
            }
            tokio::time::sleep(Duration::from_millis(100)).await;
        }
        let running = running.expect("the stand-in runs");
        daemon.to_session("[the owner, from phone]\nfirst line\nsecond line".to_owned(), Turn::Owner(None, None, None)).await.unwrap();
        let mark = daemon.assistant.window.queue.lock().await.front().unwrap().mark;
        let typist = tokio::spawn(daemon.clone().type_messages(running));
        let mut got = String::new();
        for _ in 0..100 {
            got = std::fs::read_to_string(&received).unwrap_or_default();
            if got.contains("---") {
                break;
            }
            tokio::time::sleep(Duration::from_millis(100)).await;
        }
        let prompt = got.split("\n---\n").next().unwrap_or_default().to_owned();
        assert_eq!(prompt, marked("[the owner, from phone]\nfirst line\nsecond line", mark));
        daemon.window_hook("UserPromptSubmit", json!({ "prompt": prompt }), std::future::pending()).await.unwrap();
        assert_eq!(daemon.assistant.window.waiting().await, 0);
        assert!(matches!(*daemon.assistant.turn.lock().await, Some(Turn::Owner(None, None, None))));
        typist.abort();
        let _ = std::fs::remove_dir_all(&base);
    }

    #[test]
    fn only_otto_s_host_is_a_host() {
        assert!(is_host("/Users/x/.cargo/bin/otto assistant host"));
        assert!(is_host("otto assistant host"));
        assert!(!is_host("/Users/x/.cargo/bin/otto assistant status"));
        assert!(!is_host("vim otto assistant host"));
    }

    #[test]
    fn the_host_s_line_reads_both_ways() {
        assert_eq!(serde_json::to_string(&Control::End).unwrap(), r#"{"control":"end"}"#);
        assert_eq!(serde_json::from_str::<HostEvent>(r#"{"event":"exited","code":0}"#).unwrap(), HostEvent::Exited { code: Some(0) });
        assert_eq!(serde_json::to_string(&HostEvent::Started { pid: 4 }).unwrap(), r#"{"event":"started","pid":4}"#);
        let start = Reply::HostStart { program: "claude".into(), args: vec![], env: vec![], cwd: "/".into(), window: true };
        let line = serde_json::to_string(&start).unwrap();
        assert!(matches!(serde_json::from_str::<Reply>(&line).unwrap(), Reply::HostStart { window: true, .. }));
        assert!(serde_json::from_str::<Control>(&line).is_err(), "a start is no control");
    }

    /// A daemon of the computer `m1` with Otto in its window, and a transcript of the test's own.
    async fn windowed(name: &str) -> (Arc<Daemon>, crate::firebase::testing::Fake, PathBuf) {
        let (firebase, database) = crate::firebase::testing::Fake::start(json!({})).await;
        let mut daemon = Daemon::for_test(firebase, "m1");
        let base = std::env::temp_dir().join(format!("otto-window-{name}-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&base);
        std::fs::create_dir_all(&base).unwrap();
        Arc::get_mut(&mut daemon).unwrap().assistant = super::super::Assistant::for_test_window(base.join("chat.jsonl"));
        (daemon, database, base)
    }

    fn append(path: &Path, entries: &[Value]) {
        use std::io::Write;
        let mut file = std::fs::OpenOptions::new().create(true).append(true).open(path).unwrap();
        for entry in entries {
            writeln!(file, "{entry}").unwrap();
        }
    }

    fn said(text: &str, id: &str) -> Value {
        json!({ "type": "assistant", "message": { "id": id, "content": [{ "type": "text", "text": text }],
            "usage": { "input_tokens": 10, "cache_read_input_tokens": 5000 } } })
    }

    /// A message typed with its mark makes the turn that answers it; every answer of that turn, read from the
    /// transcript at its end, lands where the turn answers; the owner's own words in the window are their message
    /// from `terminal`, framed for Otto by the hook; Claude Code's own commands are nobody's message.
    #[tokio::test]
    async fn the_window_s_turns_are_matched_by_mark_and_answered_from_the_transcript() {
        let (daemon, _database, base) = windowed("turns").await;
        let transcript = base.join("session.jsonl");
        append(&transcript, &[json!({ "type": "user", "message": { "role": "user", "content": "earlier" } }), said("Old.", "m0")]);
        let path = transcript.display().to_string();

        daemon.to_session("[the owner, from phone]\nhello".to_owned(), Turn::Owner(None, None, None)).await.unwrap();
        let mark = daemon.assistant.window.queue.lock().await.front().unwrap().mark;
        // As Claude Code gives a paste to its hooks.
        let prompt = format!("<pasted_content id=\"660b\">\n{}\n</pasted_content>", marked("[the owner, from phone]\nhello", mark));
        let hook = |event: &str, input: Value| {
            let daemon = daemon.clone();
            let event = event.to_owned();
            async move { daemon.window_hook(&event, input, std::future::pending()).await.unwrap() }
        };
        assert_eq!(hook("UserPromptSubmit", json!({ "prompt": prompt, "transcript_path": path })).await, None);
        assert_eq!(daemon.assistant.window.waiting().await, 0, "taken off the queue");
        assert!(matches!(*daemon.assistant.turn.lock().await, Some(Turn::Owner(None, None, None))));

        append(&transcript, &[
            json!({ "type": "user", "message": { "role": "user", "content": prompt } }),
            said("Hello there.", "m1"),
            json!({ "type": "assistant", "message": { "id": "m1", "content": [{ "type": "tool_use", "name": "Read", "input": {} }] } }),
            json!({ "type": "user", "message": { "role": "user", "content": [{ "type": "tool_result", "content": "x" }] } }),
            said("Done.", "m2"),
        ]);
        assert_eq!(hook("Stop", json!({ "transcript_path": path, "last_assistant_message": "Done." })).await, None);
        let (chat, _) = daemon.assistant.archive.page(None, None, None);
        let texts: Vec<&str> = chat.iter().map(|entry| entry.text.as_str()).collect();
        assert_eq!(texts, ["Hello there.", "Done."], "the turn's answers, not the earlier one's");
        assert!(daemon.assistant.turn.lock().await.is_none());
        assert_eq!(daemon.assistant.status.lock().await.used, 5010);
        // Its hook lost, the transcript still tells the message was taken up: by its own mark, not one it begins.
        assert!(daemon.in_transcript(mark).await);
        assert!(!daemon.in_transcript(mark / 10).await);

        let typed = hook("UserPromptSubmit", json!({ "prompt": "what's next?", "transcript_path": path })).await.unwrap();
        let context = typed["hookSpecificOutput"]["additionalContext"].as_str().unwrap();
        assert!(context.starts_with("[the owner, from terminal]"), "{context}");
        let (chat, _) = daemon.assistant.archive.page(None, None, None);
        let owner = chat.last().unwrap();
        assert_eq!((owner.role, owner.text.as_str()), (crate::protocol::ChatRole::Owner, "what's next?"));
        assert!(matches!(*daemon.assistant.turn.lock().await, Some(Turn::Owner(None, None, None))));

        hook("Stop", json!({ "transcript_path": path, "last_assistant_message": "Nothing waits." })).await;
        let (chat, _) = daemon.assistant.archive.page(None, None, None);
        assert_eq!(chat.last().unwrap().text, "Nothing waits.", "the hook's words when the transcript has not got them yet");

        let count = daemon.assistant.archive.page(None, None, None).0.len();
        assert_eq!(hook("UserPromptSubmit", json!({ "prompt": "/compact" })).await, None);
        assert_eq!(daemon.assistant.archive.page(None, None, None).0.len(), count, "a command is no message");

        // A message just typed whose prompt comes collapsed, its mark not in it: still that message, not the owner's.
        daemon.to_session("[otto-event] a worker finished\nits report".to_owned(), Turn::Event(None, None)).await.unwrap();
        let mark = daemon.assistant.window.queue.lock().await.front().unwrap().mark;
        *daemon.assistant.window.in_flight.lock().await = Some((mark, "[otto-event] a worker finished".to_owned(), Instant::now()));
        assert_eq!(hook("UserPromptSubmit", json!({ "prompt": "[Pasted text #1 +2 lines]" })).await, None);
        assert_eq!(daemon.assistant.window.waiting().await, 0);
        assert!(matches!(*daemon.assistant.turn.lock().await, Some(Turn::Event(None, None))));
        assert_eq!(daemon.assistant.archive.page(None, None, None).0.len(), count, "no message of the owner's");
        let _ = std::fs::remove_dir_all(&base);
    }

    /// What the policy allows is allowed at once; Otto's session start is its session.
    #[tokio::test]
    async fn the_window_s_permissions_and_start() {
        let (daemon, _database, base) = windowed("permissions").await;
        let read = json!({ "tool_name": "Read", "tool_input": { "file_path": "/tmp/otto-vault/notes.md" } });
        let output = daemon.window_hook("PermissionRequest", read, std::future::pending()).await.unwrap().unwrap();
        assert_eq!(output["hookSpecificOutput"]["decision"]["behavior"], "allow");
        daemon.window_hook("SessionStart", json!({ "session_id": "s-otto", "source": "startup" }), std::future::pending()).await.unwrap();
        assert_eq!(daemon.assistant.session_id().await.as_deref(), Some("s-otto"));
        let pane = Pane { socket: "/tmp/none".into(), id: "%1".into() };
        assert!(daemon.is_otto("s-otto", &pane).await, "no agent of the owner's");
        assert!(!daemon.is_otto("s-agent", &pane).await);
        let _ = std::fs::remove_dir_all(&base);
    }
}
