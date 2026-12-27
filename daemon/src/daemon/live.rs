//! Live sessions (`docs/protocol` → `/live`): what each session does, from its hooks and its statusline. The daemon
//! keeps, for the sessions it heard from, what the commands need too — the folder, the transcript, the tmux pane —
//! in `~/.config/otto/sessions.json`, so a restart forgets none.

use std::sync::atomic::Ordering;
use super::background::{Background, Use};
use super::assistant::report::{self, Report, State};
use super::ending;
use super::load::{Doing, Held};
use super::spend::Spend;
use super::{Daemon, body, point};
use super::ask::{Session, shortened, summary};
use crate::log::{log, now_ms};
use crate::protocol::{AgentStatus, LiveSession, LiveState, Origin, PermissionMode, Point, PointKind, Tab};
use crate::tmux::{self, Pane, Running, Turn};
use anyhow::{Result, bail};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::collections::{HashMap, HashSet};
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::{Mutex, Notify};

const LINE_LENGTH: usize = 120;
const TITLE_LENGTH: usize = 80;
/// How often the daemon looks whether the sessions in tmux still run there.
const CHECK: Duration = Duration::from_secs(60);
/// A session in no pane that said something within this is not looked for among the processes: it may just have started.
const QUIET: Duration = Duration::from_secs(120);
/// What could not be archived, or Firebase did not take, is tried again after this.
const AGAIN: Duration = Duration::from_secs(5);
/// How long an interrupt waits for the session's prompt to come back.
const INTERRUPT_SETTLE: Duration = Duration::from_secs(5);
const INTERRUPT_POLL: Duration = Duration::from_millis(250);
const INTERRUPTED: &str = "Interrupted";
/// A session a hook reported this recently is not set right from its screen: a message just typed may not show its
/// turn there yet.
const SETTLE_AFTER: i64 = 3_000;

/// What an interrupt came to.
pub(super) struct Interrupted {
    /// Back at its prompt, so marked idle.
    pub idle: bool,
    pub screen: String,
    /// The message the Esc gave back to the prompt box, cleared from it.
    pub given_back: Option<String>,
}

pub struct Sessions {
    /// `sessions.json`: what is known, kept over a restart; the desktop reads an agent's pane from it.
    file: PathBuf,
    known: Mutex<HashMap<String, Known>>,
    /// Each session's spent tokens, counted from its transcript; apart from `known`, so reading a file holds no lock
    /// that matters.
    spend: Mutex<HashMap<String, Spend>>,
    changed: Notify,
    /// This computer has the change (`show`): Firebase is next (`upload`).
    shown: Notify,
    /// `sessions.json` is read: once a run, however often `keep` starts — what is held since is newer.
    loaded: std::sync::atomic::AtomicBool,
    /// An agent's load changed: `/load` and the queue look again.
    pub(super) loads: Notify,
    /// Sessions `agentClose` ended: what their hooks still send on the way out is not taken.
    closed: Mutex<HashSet<String>>,
    /// The session a `/clear` ended in each pane, with its permission mode, until the one that follows it starts there.
    cleared: Mutex<HashMap<String, Cleared>>,
    /// The permission mode a pane's Claude Code was just started with, and when, until its session reports.
    starting: Mutex<HashMap<String, (PermissionMode, i64)>>,
    /// What each session's turn said last before it was asked how it stands (`ending::ASK`), until that turn ends.
    asked: Mutex<HashMap<String, String>>,
}

/// How long a start's permission mode waits for its session.
const MODE_WAITS: i64 = 60 * 60 * 1000;

fn pane_key(pane: &Pane) -> String {
    format!("{} {}", pane.socket, pane.id)
}

/// A session the daemon heard from.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Known {
    pub cwd: String,
    pub transcript: Option<PathBuf>,
    pub pane: Option<Running>,
    /// It runs in Claude Code's background: `pane` is a window that shows it, when one is open.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub(super) job: Option<Background>,
    pub live: LiveSession,
    /// The status its agent set, or its turn's end did; none once a turn begins.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub(super) said: Option<Said>,
    /// What `/live` holds of it; `None` until written.
    #[serde(skip)]
    written: Option<LiveSession>,
    /// Gone, and not yet out of `/live`: kept over a restart, so its archive entry is still written.
    #[serde(default, skip_serializing_if = "std::ops::Not::not")]
    pub(super) ended: bool,
    /// Ended, with its archive entry written: gone from this computer's window, and only `/live` still has it.
    #[serde(skip)]
    archived: bool,
    /// When a hook last reported it, or its state was last set (ms); the statusline's updates leave it.
    #[serde(skip)]
    pub state_at: i64,
    /// The task of Otto's it works for, when its hooks carry one: a worker.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub task: Option<String>,
    /// A worker's last finished turn the daemon decided on (`finish`).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub finished: Option<super::finish::Finished>,
    /// Stuck because it went silent mid-turn, its screen still showing one: it works again with its next step.
    #[serde(skip)]
    pub silent: bool,
    /// When the daemon first knew it (ms).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub opened: Option<i64>,
    /// What its turns and reports say it holds (`load`).
    #[serde(default)]
    pub(super) held: Held,
    /// The parent its environment names, and the one it has since that was closed or cleared — none once it is known
    /// to work in another repo.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    moved: Option<(String, Option<String>)>,
    /// Its turn started work elsewhere (`ending::starts_elsewhere`).
    #[serde(skip)]
    elsewhere: bool,
}

/// A session `/clear` ended, whose pane goes on with a new one: what that one takes over.
struct Cleared {
    session_id: String,
    mode: Option<PermissionMode>,
    tab: Option<Tab>,
}

/// A status said for a session.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub(super) struct Said {
    status: AgentStatus,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    about: Option<String>,
    /// Said since the last turn ended: the next end leaves it.
    #[serde(default)]
    fresh: bool,
}

impl Known {
    /// Its status, and what it waits on: what needs the owner first, then what was said, then what its turn does.
    fn status(&self) -> (AgentStatus, Option<String>) {
        match (self.live.state, &self.said) {
            (LiveState::Asks | LiveState::Permission | LiveState::Stuck | LiveState::Failed, _) => (AgentStatus::Waiting, None),
            (_, Some(said)) => (said.status, said.about.clone()),
            (LiveState::Working, None) => (AgentStatus::Working, None),
            (LiveState::Done, None) => (AgentStatus::Done, None),
            (LiveState::Idle, None) => (AgentStatus::Idle, None),
        }
    }

    /// The agent said in this turn how it stands — `idle` and `in progress` aside, which an ended turn is not.
    fn has_said(&self) -> bool {
        self.said.as_ref().is_some_and(|said| said.fresh && !matches!(said.status, AgentStatus::Idle | AgentStatus::Working))
    }

    /// Its turn ended with the hook's `input`. What the agent said in it holds, else what its `report` says, else the
    /// question it ended with, else what of its own it waits on, else it is done.
    fn turn_ended(&mut self, report: Option<&Report>, input: &Value) {
        self.elsewhere = false;
        if self.has_said() {
            self.said.iter_mut().for_each(|said| said.fresh = false);
            return;
        }
        if report.is_none() {
            let asked =
                ending::question(input["last_assistant_message"].as_str().unwrap_or_default()).map(|asked| (AgentStatus::Waiting, asked));
            if let Some((status, about)) = asked.or_else(|| ending::waits_on(input).map(|job| (AgentStatus::Pending, job))) {
                self.said = Some(Said { status, about: Some(line(&about)), fresh: false });
                return;
            }
        }
        let status = match report.map(|report| report.state) {
            None | Some(State::Done) => AgentStatus::Done,
            Some(State::Working) => AgentStatus::Pending,
            Some(State::Question | State::Blocked | State::Failed) => AgentStatus::Waiting,
        };
        let about = report.and_then(|report| report.question.clone()).filter(|_| status == AgentStatus::Waiting);
        self.said = Some(Said { status, about, fresh: false });
    }

    /// A tool runs, or a prompt came: a status said before its last turn ended is over.
    fn goes_on(&mut self) {
        if self.said.as_ref().is_some_and(|said| !said.fresh) {
            self.said = None;
        }
    }
}

impl Default for Sessions {
    fn default() -> Self {
        Self::at(crate::paths::sessions())
    }
}

impl Sessions {
    pub fn at(file: PathBuf) -> Self {
        Self {
            file,
            known: Default::default(),
            spend: Default::default(),
            changed: Default::default(),
            shown: Default::default(),
            loaded: Default::default(),
            loads: Default::default(),
            closed: Default::default(),
            cleared: Default::default(),
            starting: Default::default(),
            asked: Default::default(),
        }
    }

    pub async fn get(&self, session_id: &str) -> Option<Known> {
        self.known.lock().await.get(session_id).filter(|known| !known.ended).cloned()
    }

    /// The session, one that ended and is not yet written included.
    pub(super) async fn held(&self, session_id: &str) -> Option<Known> {
        self.known.lock().await.get(session_id).cloned()
    }

    /// Lets go of the session if it ended: it starts again under its id, whether or not Firebase took its end yet.
    async fn forget_ended(&self, session_id: &str) {
        let mut known = self.known.lock().await;
        if known.get(session_id).is_some_and(|known| known.ended) {
            known.remove(session_id);
        }
    }

    /// The ended session's archive entry is written; `false` when it started again meanwhile.
    async fn set_archived(&self, session_id: &str) -> bool {
        match self.known.lock().await.get_mut(session_id) {
            Some(session) if !session.ended => false,
            Some(session) => {
                session.archived = true;
                true
            }
            None => true,
        }
    }

    /// The sessions `/live` does not hold as they are: changed, or ended and out of this computer's window.
    async fn unwritten(&self) -> Vec<String> {
        let known = self.known.lock().await;
        let is_behind = |known: &Known| if known.ended { known.archived } else { known.written.as_ref() != Some(&known.live) };
        known.iter().filter(|(_, known)| is_behind(known)).map(|(id, _)| id.clone()).collect()
    }

    /// `/live` holds the session as `sent` from now on; whether it is let go of, having ended.
    async fn set_written(&self, session_id: &str, sent: Known) -> bool {
        let mut known = self.known.lock().await;
        match known.get_mut(session_id) {
            Some(session) if !sent.ended => {
                session.written = Some(sent.live);
                false
            }
            Some(session) if session.ended => {
                known.remove(session_id);
                self.spend.lock().await.remove(session_id);
                true
            }
            // It started again while its end was written: it is written anew.
            _ => false,
        }
    }

    /// Every session not ended.
    pub async fn all(&self) -> Vec<(String, Known)> {
        let known = self.known.lock().await;
        known.iter().filter(|(_, known)| !known.ended).map(|(id, known)| (id.clone(), known.clone())).collect()
    }

    /// The ids of the sessions not ended.
    pub(super) async fn live_ids(&self) -> HashSet<String> {
        self.known.lock().await.iter().filter(|(_, known)| !known.ended).map(|(id, _)| id.clone()).collect()
    }

    /// Every session not ended that runs in a tmux pane, with its pane.
    pub async fn panes(&self) -> Vec<crate::socket::SessionPane> {
        let known = self.known.lock().await;
        let mut panes: Vec<_> = known
            .iter()
            .filter(|(_, known)| !known.ended)
            .filter_map(|(id, known)| {
                let running = known.pane.as_ref()?;
                Some(crate::socket::SessionPane { session_id: id.clone(), socket: running.pane.socket.clone(), pane: running.pane.id.clone() })
            })
            .collect();
        panes.sort_by(|one, other| one.session_id.cmp(&other.session_id));
        panes
    }

    /// The session running in the tmux pane `pane`.
    pub async fn in_pane(&self, pane: &Pane) -> Option<String> {
        let known = self.known.lock().await;
        known
            .iter()
            .find(|(_, known)| !known.ended && known.pane.as_ref().is_some_and(|running| running.pane == *pane))
            .map(|(id, _)| id.clone())
    }

    /// Claude Code is about to start in `pane` with `mode`, or with none: its session is remembered with it.
    pub(super) async fn starting_in(&self, pane: &Pane, mode: Option<PermissionMode>) {
        let mut starting = self.starting.lock().await;
        match mode {
            Some(mode) => starting.insert(pane_key(pane), (mode, now_ms())),
            None => starting.remove(&pane_key(pane)),
        };
    }

    /// Lets go of `pane`, a pane tmux has just opened: a session that still claims it ran in an earlier tmux server,
    /// whose pane ids a new server gives out again (after a restart), so it would be taken for the pane's new session.
    /// That session is over.
    pub async fn release_pane(&self, pane: &Pane) {
        let mut known = self.known.lock().await;
        for (id, known) in known.iter_mut() {
            if known.pane.as_ref().is_some_and(|running| running.pane == *pane) {
                log!("live: {id} no longer runs in {}, a pane tmux opened again", pane.id);
                known.pane = None;
                known.ended = known.job.is_none();
                self.changed.notify_one();
            }
        }
    }

    /// The session's transcript is `path`, found for it: kept on disk with the next round of `/live`.
    pub(super) async fn set_transcript(&self, session_id: &str, path: &std::path::Path) {
        if let Some(known) = self.known.lock().await.get_mut(session_id)
            && known.transcript.is_none()
        {
            known.transcript = Some(path.to_owned());
            self.changed.notify_one();
        }
    }

    /// Marks the session a worker of `task`.
    pub async fn set_task(&self, session_id: &str, task: &str) {
        if let Some(known) = self.known.lock().await.get_mut(session_id)
            && known.task.as_deref() != Some(task)
        {
            known.task = Some(task.to_owned());
        }
    }

    /// The session holds at least `points` while it works: what Otto declared when it started it.
    pub(super) async fn declare(&self, session_id: &str, points: u32) {
        self.update(session_id, |known| known.held.declare(points)).await;
    }

    /// Lets go of what idle sessions have held too long on their reports' word.
    pub(super) async fn expire_loads(&self) {
        let now = now_ms();
        let old: Vec<String> = {
            let known = self.known.lock().await;
            known.iter().filter(|(_, known)| known.held.clone().expire(now)).map(|(id, _)| id.clone()).collect()
        };
        for id in old {
            self.update(&id, |known| {
                known.held.expire(now);
            })
            .await;
        }
    }

    /// Names the session `name`, unless it has a name.
    pub async fn name_if_unnamed(&self, session_id: &str, name: &str) {
        self.update(session_id, |known| {
            known.live.name.get_or_insert_with(|| shortened(name.trim(), TITLE_LENGTH));
        })
        .await;
    }

    /// Records the worker's last finished turn the daemon decided on; kept on disk, so a restart takes no turn it
    /// decided for one it never heard of.
    pub async fn set_finished(&self, session_id: &str, finished: super::finish::Finished) {
        if let Some(known) = self.known.lock().await.get_mut(session_id) {
            known.finished = Some(finished);
            // Written to disk with the next round of `/live`, which saves whether or not anything changed there.
            self.changed.notify_one();
        }
    }

    /// The projects of the sessions not ended, the most recent first, each once.
    pub async fn projects(&self) -> Vec<String> {
        let known = self.known.lock().await;
        let mut sessions: Vec<_> = known
            .values()
            .filter(|known| !known.ended)
            .map(|known| (known.live.updated_at, &known.live.project))
            .collect();
        sessions.sort_by_key(|(updated_at, _)| -updated_at);
        let mut projects: Vec<String> = Vec::new();
        for (_, project) in sessions {
            if !project.is_empty() && !projects.contains(project) {
                projects.push(project.clone());
            }
        }
        projects
    }

    /// The sockets of the tmux servers the sessions run in, the most recent first.
    pub async fn sockets(&self) -> Vec<String> {
        let known = self.known.lock().await;
        let mut sessions: Vec<_> =
            known.values().filter_map(|known| Some((known.live.updated_at, known.pane.as_ref()?))).collect();
        sessions.sort_by_key(|(updated_at, _)| -updated_at);
        let mut sockets: Vec<String> = Vec::new();
        for (_, pane) in sessions {
            if !sockets.contains(&pane.pane.socket) {
                sockets.push(pane.pane.socket.clone());
            }
        }
        sockets
    }

    /// Deaf to the session's hooks from now on, which it may send as its pane is ended.
    pub(super) async fn closed_soon(&self, session_id: &str) {
        self.closed.lock().await.insert(session_id.to_owned());
    }

    /// Hears the session again: its pane was not ended after all.
    pub(super) async fn hear(&self, session_id: &str) {
        self.closed.lock().await.remove(session_id);
    }

    /// Ends the session for good: gone from `/live`, and deaf to the hooks it still sends.
    pub(super) async fn close(&self, session_id: &str) {
        self.closed_soon(session_id).await;
        self.update(session_id, |known| known.ended = true).await;
    }

    /// The agents `from` started are `to`'s from now on; with `None`, nobody's: they report to Otto.
    pub(super) async fn reparent(&self, from: &str, to: Option<&str>) {
        let mut known = self.known.lock().await;
        for (id, session) in known.iter_mut() {
            if session.ended || session.live.parent.as_deref() != Some(from) {
                continue;
            }
            let named = match &session.moved {
                Some((named, now)) if now.as_deref() == Some(from) => named.clone(),
                _ => from.to_owned(),
            };
            let to = to.filter(|to| *to != id).map(str::to_owned);
            session.live.parent.clone_from(&to);
            session.moved = Some((named, to));
            session.live.updated_at = now_ms();
            self.changed.notify_one();
        }
    }

    /// Whether `parent`, named for an agent in `folder`, works in another repo: an agent there is never its child, and
    /// stands alone in its own project. `false` for a parent the daemon does not know.
    pub(super) async fn in_other_repo(&self, parent: &str, folder: &str) -> bool {
        self.get(parent).await.is_some_and(|known| other_repo(&known.cwd, folder))
    }

    /// The agents whose parent works in another repo stand alone from now on, the parent their environment names with
    /// them: an older daemon recorded such parents. How many were freed.
    pub(super) async fn free_other_repos(&self) -> usize {
        let mut known = self.known.lock().await;
        let folders: HashMap<String, String> =
            known.iter().filter(|(_, known)| !known.ended).map(|(id, known)| (id.clone(), known.cwd.clone())).collect();
        let mut freed = 0;
        for (id, session) in known.iter_mut() {
            let Some(parent) = session.live.parent.clone().filter(|_| !session.ended) else { continue };
            if !folders.get(&parent).is_some_and(|held| other_repo(held, &session.cwd)) {
                continue;
            }
            let named = match &session.moved {
                Some((named, now)) if now.as_deref() == Some(parent.as_str()) => named.clone(),
                _ => parent.clone(),
            };
            session.live.parent = None;
            session.moved = Some((named, None));
            session.live.updated_at = now_ms();
            log!("live: {id} works in another repo than its parent {parent}: it stands alone");
            freed += 1;
        }
        if freed > 0 {
            self.changed.notify_one();
        }
        freed
    }

    /// Applies `change` to the session's live state, and has it written when that changed it.
    pub(super) async fn update(&self, session_id: &str, change: impl FnOnce(&mut Known)) {
        let mut known = self.known.lock().await;
        let Some(session) = known.get_mut(session_id) else { return };
        let before = session.live.clone();
        let held = session.held.clone();
        change(session);
        // A point belongs to its state: one that no longer matches is gone.
        if session.live.point.as_ref().is_some_and(|point| !fits(point.kind, session.live.state)) {
            session.live.point = None;
        }
        session.silent &= session.live.state == LiveState::Stuck;
        if session.live.state != before.state {
            session.live.since = Some(now_ms());
        }
        session.live.updated_at = before.updated_at;
        let is_pending = session.said.as_ref().is_some_and(|said| said.status == AgentStatus::Pending);
        let load = session.held.load(
            Doing { state: session.live.state, silent: session.silent, pending: is_pending },
            session.live.build.as_ref(),
            before.load.as_ref(),
            now_ms(),
        );
        let points = (before.load.as_ref().map_or(0, |load| load.points), if session.ended { 0 } else { load.points });
        session.live.load = Some(load);
        let (status, about) = session.status();
        session.live.status = Some(status);
        session.live.about = about;
        let rests = matches!(session.live.state, LiveState::Idle | LiveState::Done);
        session.live.background = (rests && status == AgentStatus::Pending).then_some(true);
        if !rests || session.live.background.is_some() {
            session.live.finished_at = None;
        }
        if points.0 != points.1 || (session.ended && points.0 > 0) {
            self.loads.notify_one();
        }
        // What it holds is kept over a restart, with the next round of `/live`.
        if session.held != held {
            self.changed.notify_one();
        }
        if session.live != before || session.ended {
            session.live.updated_at = now_ms();
            self.changed.notify_one();
        }
    }
}

impl Daemon {
    /// What the hook `event` says the session does now.
    pub(super) async fn track(&self, event: &str, session: &Session, input: &Value, pane: Option<Pane>) {
        let text = |key: &str| input.get(key).and_then(Value::as_str).unwrap_or_default().to_owned();
        {
            let mut closed = self.sessions.closed.lock().await;
            // A closed session resumed starts again under its id.
            if event == "SessionStart" {
                closed.remove(&session.id);
                self.sessions.forget_ended(&session.id).await;
            } else if closed.contains(&session.id) {
                return;
            }
        }
        // `/clear` goes on in the same pane under a new id: the agents the old one started are the new one's.
        // The permission mode this session starts with: the cleared one's, or the one its pane was started with.
        let mut mode = None;
        let mut tab = None;
        if let Some(pane) = &pane {
            let key = pane_key(pane);
            if event == "SessionEnd" && text("reason") == "clear" {
                let live = self.sessions.held(&session.id).await.map(|known| known.live);
                let (mode, tab) = live.map(|live| (live.permission_mode, live.tab)).unwrap_or_default();
                let cleared = Cleared { session_id: session.id.clone(), mode, tab };
                self.sessions.cleared.lock().await.insert(key, cleared);
            } else if event == "SessionStart" && text("source") == "clear" {
                let old = self.sessions.cleared.lock().await.remove(&key);
                if let Some(old) = old {
                    mode = old.mode;
                    tab = old.tab;
                    self.sessions.reparent(&old.session_id, Some(&session.id)).await;
                }
            } else if event == "SessionStart" {
                let waiting = self.sessions.starting.lock().await.remove(&key);
                mode = waiting.filter(|(_, at)| now_ms() - at < MODE_WAITS).map(|(mode, _)| mode);
            }
        }
        self.know(session, &text("cwd"), input["transcript_path"].as_str().map(PathBuf::from), pane).await;
        if event == "SessionStart" {
            self.unarchive(&session.id).await;
        }
        let tool = || {
            let tool = text("tool_name");
            line(&format!("{tool} {}", summary(&tool, &input["tool_input"])))
        };
        self.sessions
            .update(&session.id, |known| {
                known.state_at = now_ms();
                let live = &mut known.live;
                live.permission_mode = mode.or(live.permission_mode);
                live.tab = tab.or(live.tab.take());
                // Only a session started with one is followed; a subagent's mode is its own.
                if live.permission_mode.is_some() && input.get("agent_id").is_none() {
                    live.permission_mode = PermissionMode::reported(&text("permission_mode")).or(live.permission_mode);
                }
                match event {
                    "SessionStart" => {
                        live.state = LiveState::Idle;
                        // A compaction goes on with the same work.
                        if text("source") != "compact" {
                            known.said = None;
                        }
                        known.held.turn_began();
                    }
                    "UserPromptSubmit" => {
                        let prompt = text("prompt");
                        live.state = LiveState::Working;
                        known.said = None;
                        known.elsewhere = false;
                        known.held.turn_began();
                        live.title = live.title.take().or_else(|| Some(shortened(prompt.trim(), TITLE_LENGTH)));
                        live.last_line = Some(line(&prompt));
                    }
                    "PreToolUse" => {
                        known.held.tool(&text("tool_name"), &input["tool_input"]);
                        live.state = LiveState::Working;
                        live.last_line = Some(tool());
                        // A subagent's step is not its own: it may still wait on it.
                        if input.get("agent_id").is_none() {
                            known.goes_on();
                        }
                        known.elsewhere |= input["tool_input"]["command"].as_str().is_some_and(ending::starts_elsewhere);
                    }
                    "PermissionRequest" => {
                        let (point, said) = point::requested(&text("tool_name"), &input["tool_input"]);
                        live.state = point::waits_as(&text("tool_name"));
                        live.last_line = Some(said.map_or_else(tool, |said| line(&said)));
                        live.point = Some(point);
                    }
                    // The `PermissionRequest` before the notification said more, so the state it set stays.
                    "Notification" => match text("notification_type").as_str() {
                        "permission_prompt" if !matches!(live.state, LiveState::Asks | LiveState::Permission) => {
                            live.state = LiveState::Permission;
                        }
                        "elicitation_dialog" if !matches!(live.state, LiveState::Asks | LiveState::Permission) => {
                            live.state = LiveState::Asks;
                        }
                        "idle_prompt" if !matches!(live.state, LiveState::Done | LiveState::Failed) => {
                            live.state = LiveState::Idle;
                        }
                        _ => {}
                    },
                    "Stop" => {
                        let message = text("last_assistant_message");
                        let report = report::parse(&message);
                        known.held.turn_ended(report.as_ref(), now_ms());
                        let (state, said) = turn_ended(&message);
                        live.state = state;
                        live.last_line = Some(said).filter(|line| !line.is_empty());
                        live.finished_at = Some(now_ms());
                        known.turn_ended(report.as_ref(), input);
                    }
                    "StopFailure" => {
                        known.held.turn_began();
                        known.said = None;
                        let message = body::plain(&text("last_assistant_message"));
                        live.state = LiveState::Failed;
                        live.last_line = Some(line(&message)).filter(|line| !line.is_empty());
                        let error = text("error");
                        live.point = Some(point::failure(if message.trim().is_empty() { &error } else { &message }));
                    }
                    "SessionEnd" => known.ended = true,
                    _ => {}
                }
            })
            .await;
        // A task's worker writes while its turn runs: the typing dots in the task's thread.
        let known = self.sessions.known.lock().await.get(&session.id).cloned();
        if let Some(known) = known
            && self.assistant.is_here()
        {
            self.worker_typing(&session.id, known.live.state == LiveState::Working && !known.ended).await;
        }
    }

    /// What a statusline says of the session: its model and how full its context is.
    pub(super) async fn track_status(&self, session: &Session, input: &Value, pane: Option<Pane>) {
        let cwd =
            input["cwd"].as_str().or_else(|| input.pointer("/workspace/current_dir")?.as_str()).unwrap_or_default();
        if self.sessions.closed.lock().await.contains(&session.id) {
            return;
        }
        self.know(session, cwd, input["transcript_path"].as_str().map(PathBuf::from), pane).await;
        let model = input.pointer("/model/display_name").and_then(Value::as_str).map(str::to_owned);
        let context =
            input.pointer("/context_window/used_percentage").and_then(Value::as_f64).map(|used| used.round() as i64);
        let status = Status::of(input);
        let tokens = self.spent(&session.id, input["transcript_path"].as_str().map(PathBuf::from)).await;
        let name = input["session_name"].as_str().map(str::trim).filter(|name| !name.is_empty()).map(str::to_owned);
        self.sessions
            .update(&session.id, |known| {
                if let Some(name) = name {
                    known.live.name = Some(shortened(&name, TITLE_LENGTH));
                }
                known.live.model = model.or(known.live.model.take());
                known.live.context = context.or(known.live.context);
                known.live.effort = status.effort.or(known.live.effort.take());
                known.live.tokens = tokens.or(known.live.tokens);
                known.live.cost_usd = status.cost_usd.or(known.live.cost_usd);
            })
            .await;
    }

    /// The tokens the session has spent, read on from its transcript; `None` when there is none to read.
    async fn spent(&self, session_id: &str, path: Option<PathBuf>) -> Option<i64> {
        let path = match path {
            Some(path) => path,
            None => self.sessions.get(session_id).await?.transcript?,
        };
        let mut spend = self.sessions.spend.lock().await.remove(session_id).unwrap_or_default();
        let (spend, total) = tokio::task::spawn_blocking(move || {
            let total = spend.read(&path).ok();
            (spend, total)
        })
        .await
        .ok()?;
        self.sessions.spend.lock().await.insert(session_id.to_owned(), spend);
        total
    }

    /// Adds the session when it is new, and follows a change of alias (a session resumed elsewhere), pane or folder.
    /// The folder is the one it was started in, as its client names it (`About::folder`): a `cd` in the session
    /// moves the input's `cwd`, never its folder, its project or where «Start again» opens. The `cwd` an older
    /// client sends alone only places a session new to the daemon.
    async fn know(&self, session: &Session, cwd: &str, transcript: Option<PathBuf>, pane: Option<Pane>) {
        let folder = session.about.folder.as_deref().filter(|folder| !folder.is_empty());
        let cwd = folder.unwrap_or(cwd);
        let named = session.about.parent.as_deref().filter(|parent| *parent != session.id);
        let (pane_known, parent_folder) = {
            let known = self.sessions.known.lock().await;
            let held = known.get(&session.id);
            let pane = held.and_then(|known| known.pane.as_ref().map(|running| running.pane.clone()));
            // The parent its environment names, unless it was moved or dropped already.
            let moved = |parent: &str| held.and_then(|known| known.moved.as_ref()).is_some_and(|(from, _)| from == parent);
            let parent = named.filter(|parent| !moved(parent)).and_then(|parent| known.get(parent)).filter(|known| !known.ended);
            (pane, parent.map(|known| known.cwd.clone()))
        };
        let alone = parent_folder.is_some_and(|held| other_repo(&held, cwd));
        // Asking tmux what runs there only when the pane is new to the daemon.
        let running = match pane {
            Some(pane) if pane_known.as_ref() != Some(&pane) => pane.running().await,
            _ => None,
        };
        let mut known = self.sessions.known.lock().await;
        let is_new = !known.contains_key(&session.id);
        let entry = known.entry(session.id.clone()).or_insert_with(|| Known {
            cwd: cwd.to_owned(),
            transcript: transcript.clone(),
            pane: None,
            job: None,
            live: LiveSession {
                account_id: session.account_id.clone(),
                alias: session.alias.clone(),
                project: session.project.clone(),
                cwd: home_relative(cwd),
                state: LiveState::Idle,
                status: Some(AgentStatus::Idle),
                about: None,
                tab: None,
                title: None,
                last_line: None,
                model: None,
                context: None,
                effort: None,
                permission_mode: None,
                tokens: None,
                cost_usd: None,
                tmux: None,
                name: None,
                repo: None,
                branch: None,
                worktree: None,
                parent: None,
                origin: Some(Origin::Terminal),
                since: Some(now_ms()),
                point: None,
                load: None,
                background: None,
                finished_at: None,
                build: None,
                updated_at: now_ms(),
            },
            said: None,
            written: None,
            ended: false,
            archived: false,
            state_at: now_ms(),
            task: None,
            finished: None,
            silent: false,
            opened: Some(now_ms()),
            held: Held::default(),
            moved: None,
            elsewhere: false,
        });
        let before = entry.live.clone();
        if folder.is_some_and(|folder| entry.cwd != folder) {
            entry.cwd = cwd.to_owned();
            entry.live.cwd = home_relative(cwd);
            entry.live.project.clone_from(&session.project);
        }
        if transcript.is_some() {
            entry.transcript = transcript;
        }
        entry.live.account_id.clone_from(&session.account_id);
        entry.live.alias.clone_from(&session.alias);
        if let Some(running) = running {
            entry.pane = Some(running);
        }
        entry.live.tmux = entry.is_reachable().then_some(true);
        session.about.apply(&session.id, &mut entry.live);
        if let Some(parent) = named.filter(|_| alone) {
            log!("live: {} works in another repo than its parent {parent}: it stands alone", session.id);
            entry.moved = Some((parent.to_owned(), None));
        }
        if let Some((from, to)) = &entry.moved
            && entry.live.parent.as_ref() == Some(from)
        {
            entry.live.parent.clone_from(to);
        }
        if is_new || entry.live != before {
            entry.live.updated_at = now_ms();
            self.sessions.changed.notify_one();
        }
    }

    /// Stops the session's turn with Esc and waits for its prompt: a turn stopped so fires no `Stop`, so the session is
    /// marked idle here once its screen shows the prompt with nothing running. A message Esc stops before any answer
    /// comes back into the prompt box, unsent; it is cleared from there, so the next message is not typed onto it.
    pub(super) async fn interrupt_session(&self, session_id: &str) -> Result<Interrupted> {
        let pane = self.pane_for(session_id, Use::Screen).await?;
        if !pane.press("Escape").await? {
            bail!("the session no longer runs in its pane");
        }
        let deadline = tokio::time::Instant::now() + INTERRUPT_SETTLE;
        loop {
            tokio::time::sleep(INTERRUPT_POLL).await;
            let screen = pane.peek().await.unwrap_or_default();
            if let Some(state) = after_interrupt(tmux::turn(&screen)) {
                self.mark(session_id, state, INTERRUPTED).await;
                let given_back = pane.clear_prompt().await.unwrap_or_else(|error| {
                    log!("live: {session_id}: clearing its prompt after Esc: {error:#}");
                    None
                });
                let screen = if given_back.is_some() { pane.peek().await.unwrap_or(screen) } else { screen };
                return Ok(Interrupted { idle: true, screen, given_back });
            }
            if tokio::time::Instant::now() >= deadline {
                return Ok(Interrupted { idle: false, screen, given_back: None });
            }
        }
    }

    /// The session's state, set right from its screen when that shows it is no longer working: Claude Code fires no
    /// hook when a turn is stopped with Esc at its terminal.
    pub(super) async fn settled_state(&self, session_id: &str, known: &Known) -> LiveState {
        let Some(pane) = known.pane.as_ref().filter(|_| known.live.state == LiveState::Working) else { return known.live.state };
        if now_ms() - known.state_at < SETTLE_AFTER || self.screens.narrowed(&pane.pane).await {
            return known.live.state;
        }
        match settled(known.live.state, pane.turn().await) {
            Some(state) => {
                log!("live: {session_id} shows its prompt while marked working; idle");
                self.mark(session_id, state, INTERRUPTED).await;
                state
            }
            None => known.live.state,
        }
    }

    /// Sets the session's state, and its task's worker's, by what its screen showed.
    pub(super) async fn mark(&self, session_id: &str, state: LiveState, last_line: &str) {
        self.sessions
            .update(session_id, |known| {
                known.live.state = state;
                // Said in the turn that was cut short; one that ended keeps what it said.
                if state == LiveState::Idle && known.said.as_ref().is_some_and(|said| said.fresh) {
                    known.said = None;
                }
                known.live.last_line = Some(last_line.to_owned());
                known.state_at = now_ms();
            })
            .await;
        self.worker_state(session_id, state, Some(last_line.to_owned())).await;
    }

    /// `otto status`: the session's agent says its `status`, and what it waits on. What holds is answered: a prompt that
    /// waits on the owner shows before it.
    pub(super) async fn say_status(&self, session_id: &str, status: AgentStatus, about: Option<&str>) -> Result<String> {
        if self.sessions.get(session_id).await.is_none() {
            bail!("the daemon knows no session {session_id} here");
        }
        let about = about.map(line).filter(|about| !about.is_empty());
        self.sessions
            .update(session_id, |known| known.said = Some(Said { status, about: about.clone(), fresh: true }))
            .await;
        log!("live: {session_id} says {}{}", status.words(), about.as_ref().map(|about| format!(": {about}")).unwrap_or_default());
        Ok(match about {
            Some(about) => format!("{} — {about}", status.words()),
            None => status.words().to_owned(),
        })
    }

    /// A turn is about to end with `input`, and nothing tells how the session stands: it is asked, once. The answer is the
    /// hook's output, which has the agent go on.
    pub(super) async fn ask_status(&self, session_id: &str, input: &Value) -> Option<Value> {
        let message = input["last_assistant_message"].as_str().unwrap_or_default();
        let known = self.sessions.get(session_id).await?;
        let is_told = known.has_said()
            || report::parse(message).is_some()
            || ending::question(message).is_some();
        if is_told || input["stop_hook_active"] == true {
            return None;
        }
        let ask = if ending::may_ask(message) {
            ending::ASK_OWNER
        } else if known.elsewhere && ending::waits_on(input).is_none() {
            ending::ASK
        } else {
            return None;
        };
        self.sessions.asked.lock().await.insert(session_id.to_owned(), message.to_owned());
        log!("live: {session_id} is asked how it stands");
        Some(serde_json::json!({ "decision": "block", "reason": ask }))
    }

    /// What the session's turn said before it was asked how it stands; none when it was not.
    pub(super) async fn said_before_ask(&self, session_id: &str) -> Option<String> {
        self.sessions.asked.lock().await.remove(session_id)
    }

    /// The session's open ask is `ask_id`: its point names it, so an answer to the point reaches it.
    pub(super) async fn point_ask(&self, session_id: &str, ask_id: &str) {
        self.sessions
            .update(session_id, |known| {
                if let Some(point) = &mut known.live.point
                    && matches!(point.kind, PointKind::Ask | PointKind::Permission)
                {
                    point.ask_id = Some(ask_id.to_owned());
                }
            })
            .await;
    }

    /// The session's ask `ask_id` closed. Answered, its turn goes on; else the prompt stays at the terminal, with no
    /// ask to answer it by.
    pub(super) async fn ask_closed(&self, session_id: &str, ask_id: &str, answered: bool) {
        let mut resumed = false;
        self.sessions
            .update(session_id, |known| {
                let Some(point) = &mut known.live.point else { return };
                if point.ask_id.as_deref() != Some(ask_id) {
                    return;
                }
                if answered {
                    known.live.state = LiveState::Working;
                    known.state_at = now_ms();
                    resumed = true;
                } else {
                    point.ask_id = None;
                }
            })
            .await;
        if resumed {
            self.worker_state(session_id, LiveState::Working, None).await;
        }
    }

    /// Sets what the session's screen, its silence or an answer showed: the state with its point and line. Its
    /// `state_at` stays, so a silence goes on being counted.
    pub(super) async fn set_point(&self, session_id: &str, state: LiveState, point: Option<Point>, last_line: Option<String>, silent: bool) {
        let mut changed = false;
        self.sessions
            .update(session_id, |known| {
                changed = known.live.state != state;
                known.live.state = state;
                known.live.point = point;
                known.live.last_line.clone_from(&last_line);
                known.silent = silent;
            })
            .await;
        if changed {
            self.worker_state(session_id, state, last_line).await;
        }
    }

    /// Looks whether every session in tmux still runs there, ends those that do not; how many are left.
    pub(super) async fn check_sessions(&self) -> usize {
        let panes: Vec<(String, Running)> = {
            let known = self.sessions.known.lock().await;
            known.iter().filter_map(|(id, known)| Some((id.clone(), known.pane.clone()?))).collect()
        };
        // A socket deleted under its server is made again first; while it is not, its panes are not taken for gone.
        let mut sockets: Vec<&str> = Vec::new();
        for (_, pane) in &panes {
            if !sockets.contains(&pane.pane.socket.as_str()) {
                sockets.push(&pane.pane.socket);
            }
        }
        for socket in sockets {
            tmux::restore_socket(socket).await;
        }
        for (session_id, pane) in panes {
            if !pane.is_running().await {
                self.sessions
                    .update(&session_id, |known| {
                        // In the background only the window that showed it is gone.
                        if known.job.is_some() {
                            log!("live: {session_id}'s window {} closed; it goes on in the background", pane.pane.id);
                            known.pane = None;
                        } else {
                            log!("live: {session_id} no longer runs in {}", pane.pane.id);
                            known.ended = true;
                        }
                    })
                    .await;
            }
        }
        // In no pane and no background, at a terminal of its own or left behind there: over with its process.
        let quiet = now_ms() - i64::try_from(QUIET.as_millis()).unwrap_or(i64::MAX);
        let elsewhere = {
            let known = self.sessions.known.lock().await;
            let known = known.iter().filter(|(_, known)| !known.ended && !known.is_reachable() && known.live.updated_at < quiet);
            known.map(|(id, known)| (id.clone(), known.live.account_id.clone())).collect()
        };
        for session_id in super::discover::without_process(elsewhere).await {
            self.sessions
                .update(&session_id, |known| {
                    if !known.is_reachable() {
                        log!("live: {session_id} is over: no process of it runs");
                        known.ended = true;
                    }
                })
                .await;
        }
        let known = self.sessions.known.lock().await;
        known.values().filter(|known| !known.ended).count()
    }

    /// Has every known session written again: `/live` after a restart, or a sweep.
    pub(super) async fn rewrite_live(&self) {
        let mut known = self.sessions.known.lock().await;
        for session in known.values_mut() {
            session.written = None;
        }
        self.sessions.changed.notify_one();
    }
}

impl Sessions {
    #[cfg(test)]
    pub(super) async fn put(&self, session_id: &str, session: Known) {
        self.known.lock().await.insert(session_id.to_owned(), session);
    }

    /// Marks the sessions that run in the background, each with its job's id, and those that no longer do.
    pub(super) async fn in_background(&self, jobs: &HashMap<String, String>) {
        let mut known = self.known.lock().await;
        for (session_id, session) in known.iter_mut().filter(|(_, session)| !session.ended) {
            let id = jobs.get(session_id);
            if session.job.as_ref().map(|job| &job.id) == id {
                continue;
            }
            match id {
                Some(id) => log!("background: {session_id} runs as job {id}"),
                None => log!("background: {session_id} is no job any more"),
            }
            session.job = id.map(|id| Background { id: id.clone(), label: None });
            session.live.tmux = session.is_reachable().then_some(true);
            session.live.updated_at = now_ms();
            self.changed.notify_one();
        }
    }

    /// The session in the background shows in the window `pane` from now on.
    pub(super) async fn attached(&self, session_id: &str, pane: Running, job: Background) {
        if let Some(session) = self.known.lock().await.get_mut(session_id) {
            session.pane = Some(pane);
            session.job = Some(job);
            session.live.tmux = Some(true);
            self.changed.notify_one();
        }
    }

    /// Adds a session no hook announced, unless it is known or its pane is another's; whether it was added.
    pub(super) async fn add_found(&self, session_id: &str, found: Known) -> bool {
        let mut known = self.known.lock().await;
        let Some(running) = &found.pane else { return false };
        let taken = known.values().any(|held| {
            !held.ended && held.pane.as_ref().is_some_and(|held| held.pane.same(&running.pane))
        });
        if taken || known.contains_key(session_id) {
            return false;
        }
        known.insert(session_id.to_owned(), found);
        self.changed.notify_one();
        true
    }
}

impl Known {
    /// Whether the commands that type reach it: in its pane, or in a window opened on it in the background.
    pub(super) fn is_reachable(&self) -> bool {
        self.pane.is_some() || self.job.is_some()
    }

    /// A session found running, that no hook announced.
    pub(super) fn found(cwd: String, transcript: Option<PathBuf>, pane: Running, live: LiveSession) -> Self {
        let mut found = Self {
            cwd,
            transcript,
            pane: Some(pane),
            job: None,
            live,
            said: None,
            written: None,
            ended: false,
            archived: false,
            state_at: now_ms(),
            task: None,
            finished: None,
            silent: false,
            opened: None,
            held: Default::default(),
            moved: None,
            elsewhere: false,
        };
        found.live.status = Some(found.status().0);
        found
    }
}

/// Shows the sessions as they change — this computer's window first, Firebase after — keeps them on disk, and checks the
/// panes every minute.
pub async fn keep(daemon: Arc<Daemon>) {
    if !daemon.sessions.loaded.load(Ordering::Relaxed) {
        load(&daemon).await;
        daemon.return_moved().await;
        daemon.sessions.free_other_repos().await;
        daemon.sessions.loaded.store(true, Ordering::Relaxed);
    }
    daemon.find_background().await;
    daemon.check_sessions().await;
    daemon.discover_sessions().await;
    // A session that runs is no closed agent: an older daemon ended and archived those whose panes only looked gone.
    for session_id in daemon.sessions.live_ids().await {
        daemon.unarchive(&session_id).await;
    }
    daemon.load.restored.send_replace(true);
    daemon.rewrite_live().await;
    // All in this one task, so a panic in any starts them all again and never leaves two of one.
    let checks = async {
        let mut interval = tokio::time::interval(CHECK);
        interval.tick().await;
        loop {
            interval.tick().await;
            daemon.find_background().await;
            daemon.check_sessions().await;
            daemon.discover_sessions().await;
        }
    };
    tokio::join!(checks, follow(&daemon));
}

/// Takes each change to this computer's window at once and to Firebase in its own time: a network that is slow or away
/// holds only the phones and the other computers.
async fn follow(daemon: &Arc<Daemon>) {
    let shows = async {
        loop {
            daemon.sessions.changed.notified().await;
            if show(daemon).await {
                let again = daemon.clone();
                tokio::spawn(async move {
                    tokio::time::sleep(AGAIN).await;
                    again.sessions.changed.notify_one();
                });
            }
            daemon.sessions.shown.notify_one();
        }
    };
    let uploads = async {
        forget_unknown(daemon).await;
        loop {
            daemon.sessions.shown.notified().await;
            if upload(daemon).await {
                let again = daemon.clone();
                tokio::spawn(async move {
                    tokio::time::sleep(AGAIN).await;
                    again.sessions.shown.notify_one();
                });
            }
        }
    };
    tokio::join!(shows, uploads);
}

/// Shows this computer's window the sessions as they are, with no word from Firebase: `sessions.json` first — the window
/// looks up an agent's pane there the moment it hears of it — then the store. One that ended leaves the store once its
/// archive entry is written; `true` when one could not be.
async fn show(daemon: &Daemon) -> bool {
    save(daemon).await;
    let mac_id = Some(daemon.mac.id.as_str());
    let ended: Vec<(String, Known)> = {
        let known = daemon.sessions.known.lock().await;
        for (session_id, session) in known.iter().filter(|(_, session)| !session.ended) {
            match serde_json::to_value(&session.live) {
                Ok(live) => daemon.publish_local("live", mac_id, session_id, Some(live)),
                Err(error) => log!("live: {session_id}: {error}"),
            }
        }
        known.iter().filter(|(_, known)| known.ended && !known.archived).map(|(id, known)| (id.clone(), known.clone())).collect()
    };
    let mut failed = false;
    for (session_id, known) in ended {
        // However it ended — its `SessionEnd`, its pane gone, a close — what it leased is free.
        daemon.release_session(&session_id).await;
        if let Err(error) = daemon.archive_known(&session_id, &known, true).await {
            log!("archive: {session_id}: {error:#}");
            failed = true;
        } else if daemon.sessions.set_archived(&session_id).await {
            daemon.publish_local("live", mac_id, &session_id, None);
        } else {
            daemon.unarchive(&session_id).await;
        }
    }
    failed
}

/// Brings `/live` up to what this computer's window shows; `true` when Firebase refused some of it.
async fn upload(daemon: &Daemon) -> bool {
    let (mut failed, mut let_go) = (false, false);
    for session_id in daemon.sessions.unwritten().await {
        // As it is by now: the writes before it may have taken long.
        let Some(known) = daemon.sessions.held(&session_id).await.filter(|known| !known.ended || known.archived) else { continue };
        if let Err(error) = daemon.upload_session(&session_id, &known).await {
            log!("live: {session_id}: {error:#}");
            failed = true;
            continue;
        }
        let_go |= daemon.sessions.set_written(&session_id, known).await;
    }
    if let_go {
        save(daemon).await;
    }
    failed
}

/// Both halves of a change, one after the other; `true` when some of it is to be tried again.
#[cfg(test)]
pub(super) async fn write(daemon: &Daemon) -> bool {
    let unarchived = show(daemon).await;
    upload(daemon).await || unarchived
}

impl Daemon {
    /// The session in the database: its node as it is, or — ended — its archive entry, then the node gone.
    async fn upload_session(&self, session_id: &str, known: &Known) -> Result<()> {
        // A worker of a local Otto's task is this Mac's alone: the desktop's store, never the database.
        if self.kept_here(session_id).await {
            return Ok(());
        }
        let path = format!("live/{}/{session_id}", self.mac.id);
        if !known.ended {
            return self.firebase.put(&path, &known.live).await;
        }
        if let Some(entry) = self.closed.entry(session_id).await {
            // Refused, it is written again by the archive's own sync.
            if let Err(error) = self.firebase.put(&format!("archive/{}/{session_id}", self.mac.id), &entry).await {
                log!("archive: {session_id}: {error:#}");
            }
        }
        self.firebase.delete(&path).await
    }
}

/// Deletes what `/live` holds of this Mac's sessions that the daemon does not know: ended while it was stopped.
async fn forget_unknown(daemon: &Daemon) {
    let path = format!("live/{}", daemon.mac.id);
    let written = match daemon.firebase.get::<HashMap<String, Value>>(&path).await {
        Ok(written) => written.unwrap_or_default(),
        Err(error) => return log!("live: {error:#}"),
    };
    for session_id in written.keys() {
        // Asked of each in its turn: one may have started again while the others were deleted.
        if daemon.sessions.held(session_id).await.is_some() {
            continue;
        }
        if let Err(error) = daemon.firebase.delete(&format!("{path}/{session_id}")).await {
            log!("live: {session_id}: {error:#}");
        }
    }
}

/// Whether the agent in `folder` works in another repo than its parent in `parent`; `false` while either is unknown.
fn other_repo(parent: &str, folder: &str) -> bool {
    !parent.is_empty()
        && !folder.is_empty()
        && !crate::project::same_repo(&super::expand(parent), &super::expand(folder))
}

async fn load(daemon: &Daemon) {
    let Ok(bytes) = tokio::fs::read(&daemon.sessions.file).await else { return };
    match known_sessions(&bytes) {
        Ok(sessions) => *daemon.sessions.known.lock().await = sessions,
        Err(error) => {
            let path = &daemon.sessions.file;
            let aside = crate::paths::set_aside(path);
            log!("live: {}: {error}; moved aside to {aside:?}", path.display());
        }
    }
}

/// The sessions in `sessions.json`, entry by entry: one a newer or older daemon wrote in a form this one cannot parse is
/// skipped, with a log line, and the others stay. Only a file that is not a map at all is an error.
fn known_sessions(bytes: &[u8]) -> Result<HashMap<String, Known>, serde_json::Error> {
    let entries: HashMap<String, Value> = serde_json::from_slice(bytes)?;
    Ok(entries
        .into_iter()
        .filter_map(|(id, value)| match serde_json::from_value::<Known>(value) {
            Ok(mut known) => {
                // Written by a daemon older than the statuses.
                if known.live.status.is_none() {
                    known.live.status = Some(known.status().0);
                }
                Some((id, known))
            }
            Err(error) => {
                log!("live: session {id} in sessions.json is skipped: {error}");
                None
            }
        })
        .collect())
}

async fn save(daemon: &Daemon) {
    let json = {
        let known = daemon.sessions.known.lock().await;
        serde_json::to_vec(&*known)
    };
    let path = &daemon.sessions.file;
    let saved = json.map_err(anyhow::Error::from).and_then(|json| Ok(crate::paths::write_atomic(path, &json)?));
    if let Err(error) = saved {
        log!("live: saving {}: {error:#}", path.display());
    }
}

/// A session's state after Esc, by its screen: idle once its prompt shows with nothing running — Esc closed whatever
/// was open; `None` while it still works, or shows something else.
fn after_interrupt(turn: Turn) -> Option<LiveState> {
    (turn == Turn::Idle).then_some(LiveState::Idle)
}

/// A session marked working whose screen shows its prompt with nothing running is idle. One marked waiting is left
/// alone: what it waits on is the owner's to answer, and keys typed into a permission prompt would answer it.
fn settled(state: LiveState, turn: Turn) -> Option<LiveState> {
    (state == LiveState::Working && turn == Turn::Idle).then_some(LiveState::Idle)
}

/// Whether a point of `kind` goes with `state`.
fn fits(kind: PointKind, state: LiveState) -> bool {
    matches!(
        (kind, state),
        (PointKind::Ask, LiveState::Asks)
            | (PointKind::Permission, LiveState::Permission)
            | (PointKind::Screen, LiveState::Stuck)
            | (PointKind::Failure, LiveState::Failed)
    )
}

/// The state and last line of a turn that ended saying `message`: `done`, with its result, when its report says so.
pub(super) fn turn_ended(message: &str) -> (LiveState, String) {
    match report::parse(message) {
        Some(report) if report.state == report::State::Done => {
            (LiveState::Done, line(&format!("Done: {}", report.changed.first().map_or("no changes listed", String::as_str))))
        }
        _ => (LiveState::Idle, line(&body::plain(message))),
    }
}

/// The first line of `text`, shortened for a row.
fn line(text: &str) -> String {
    shortened(text.trim().lines().next().unwrap_or_default(), LINE_LENGTH)
}

/// `path` with the home directory as `~`.
pub fn home_relative(path: &str) -> String {
    let home = crate::accounts::home().to_string_lossy().into_owned();
    match path.strip_prefix(&home) {
        Some(rest) if !home.is_empty() && (rest.is_empty() || rest.starts_with('/')) => format!("~{rest}"),
        _ => path.to_owned(),
    }
}

/// What a statusline input says of the session beyond its model and context: its effort and cost.
#[derive(Debug, Default, PartialEq)]
struct Status {
    effort: Option<String>,
    cost_usd: Option<f64>,
}

impl Status {
    fn of(input: &Value) -> Self {
        let effort = input.pointer("/effort/level").and_then(Value::as_str).filter(|level| !level.is_empty());
        Self {
            effort: effort.map(str::to_owned),
            cost_usd: input.pointer("/cost/total_cost_usd").and_then(Value::as_f64),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::daemon::About;
    use crate::daemon::state::{Msg, Start};
    use crate::firebase::Firebase;
    use std::time::{Duration, Instant};

    fn known(state: &str) -> Known {
        serde_json::from_value(serde_json::json!({
            "cwd": "/work/otto", "transcript": null, "pane": null,
            "live": { "accountId": "a1", "alias": "personal", "project": "otto", "cwd": "/work/otto", "state": state, "updatedAt": 1 },
        }))
        .expect("a known session")
    }

    fn hooked() -> Session {
        Session { id: "s1".into(), account_id: "a1".into(), alias: "personal".into(), project: "otto".into(), about: Default::default() }
    }

    /// The session after the hook `event` with `input`.
    async fn after(daemon: &Daemon, event: &str, input: Value) -> LiveSession {
        daemon.track(event, &hooked(), &input, None).await;
        daemon.sessions.get("s1").await.expect("the session").live
    }

    #[tokio::test]
    async fn the_panes_are_those_of_the_live_sessions_in_tmux() {
        let sessions = Sessions::default();
        let in_pane = |id: &str| {
            let mut session = known("working");
            session.pane = Some(Running { pane: Pane { socket: "/tmp/tmux-501/default".into(), id: id.into() }, program: "2.1.332".into() });
            session
        };
        sessions.put("s2", in_pane("%9")).await;
        sessions.put("s1", in_pane("%4")).await;
        sessions.put("outside", known("idle")).await;
        let mut ended = in_pane("%7");
        ended.ended = true;
        sessions.put("ended", ended).await;
        let panes = sessions.panes().await;
        let named: Vec<(&str, &str)> = panes.iter().map(|pane| (pane.session_id.as_str(), pane.pane.as_str())).collect();
        assert_eq!(named, [("s1", "%4"), ("s2", "%9")]);
        assert_eq!(panes[0].socket, "/tmp/tmux-501/default");
    }

    #[tokio::test]
    async fn a_session_keeps_the_folder_it_started_in_whatever_its_cwd() {
        use serde_json::json;
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        let from = |folder: Option<&str>, project: &str| Session {
            project: project.into(),
            about: About { folder: folder.map(str::to_owned), ..Default::default() },
            ..hooked()
        };
        let held = || async { daemon.sessions.get("s1").await.map(|known| (known.cwd, known.live.cwd, known.live.project)) };
        let started = || Some(("/work/dinner".to_owned(), "/work/dinner".to_owned(), "Dinner".to_owned()));
        daemon.track("SessionStart", &from(Some("/work/dinner"), "Dinner"), &json!({ "cwd": "/work/dinner" }), None).await;
        assert_eq!(held().await, started());
        // A `cd` into the vault: the hook's `cwd` and the statusline's `current_dir` say the vault.
        let vault = json!({ "cwd": "/vault" });
        daemon.track("PreToolUse", &from(Some("/work/dinner"), "Dinner"), &vault, None).await;
        let status = json!({ "workspace": { "current_dir": "/vault" } });
        daemon.track_status(&from(Some("/work/dinner"), "Dinner"), &status, None).await;
        assert_eq!(held().await, started());
        // An older client names no folder, and its project by the `cwd`: it never moves a session known.
        daemon.track("Stop", &from(None, "Obsidian Vault"), &vault, None).await;
        assert_eq!(held().await, started());
        // Resumed in another folder: there it works now.
        daemon.track("SessionStart", &from(Some("/work/otto"), "Otto"), &json!({ "cwd": "/work/otto" }), None).await;
        assert_eq!(held().await, Some(("/work/otto".to_owned(), "/work/otto".to_owned(), "Otto".to_owned())));
        // New to the daemon from an older client: its `cwd` places it.
        let other = Session { id: "s2".into(), ..from(None, "otto") };
        daemon.track("SessionStart", &other, &json!({ "cwd": "/work/old" }), None).await;
        assert_eq!(daemon.sessions.get("s2").await.map(|known| known.cwd).as_deref(), Some("/work/old"));
    }

    /// A checkout at `folder` and its linked worktree at `tree`, as git keeps them on disk.
    fn checkout_with_worktree(folder: &std::path::Path, tree: &std::path::Path) {
        let own = folder.join(".git/worktrees/tree");
        std::fs::create_dir_all(&own).unwrap();
        std::fs::write(own.join("commondir"), "../..\n").unwrap();
        std::fs::create_dir_all(tree).unwrap();
        std::fs::write(tree.join(".git"), format!("gitdir: {}\n", own.display())).unwrap();
    }

    async fn parent_of(daemon: &Daemon, id: &str) -> Option<String> {
        daemon.sessions.get(id).await.expect("the session").live.parent
    }

    #[tokio::test]
    async fn an_agent_in_another_repo_is_never_a_child_and_one_in_its_parents_repo_is() {
        use serde_json::json;
        let work = std::fs::canonicalize(std::env::temp_dir()).unwrap().join(format!("otto-other-repo-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&work);
        let (atlas, tree, console) = (work.join("Atlas"), work.join("Atlas.worktrees/fix"), work.join("console"));
        checkout_with_worktree(&atlas, &tree);
        std::fs::create_dir_all(console.join(".git")).unwrap();
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        let agent = |id: &str, folder: &std::path::Path, parent: Option<&str>| Session {
            id: id.into(),
            about: About { folder: Some(folder.to_string_lossy().into_owned()), parent: parent.map(str::to_owned), ..Default::default() },
            ..hooked()
        };
        let hook = |event: &'static str, session: Session| {
            let daemon = &daemon;
            async move { daemon.track(event, &session, &json!({}), None).await }
        };
        // The asking agent works in a worktree of Atlas.
        hook("SessionStart", agent("atlas", &tree, None)).await;

        // Its worker in the console library stands alone, though each of its hooks names the parent again.
        hook("SessionStart", agent("console", &console, Some("atlas"))).await;
        assert_eq!(parent_of(&daemon, "console").await, None);
        hook("PreToolUse", agent("console", &console, Some("atlas"))).await;
        daemon.track_status(&agent("console", &console, Some("atlas")), &json!({}), None).await;
        assert_eq!(parent_of(&daemon, "console").await, None);
        // One in Atlas's checkout is its child: a worktree is its repo's.
        hook("SessionStart", agent("fix", &atlas, Some("atlas"))).await;
        assert_eq!(parent_of(&daemon, "fix").await.as_deref(), Some("atlas"));
        // A parent the daemon does not know is kept, as before.
        hook("SessionStart", agent("far", &console, Some("nobody"))).await;
        assert_eq!(parent_of(&daemon, "far").await.as_deref(), Some("nobody"));
        assert!(daemon.sessions.in_other_repo("atlas", &console.to_string_lossy()).await);
        assert!(!daemon.sessions.in_other_repo("atlas", &atlas.join("src").to_string_lossy()).await);
        assert!(!daemon.sessions.in_other_repo("nobody", &console.to_string_lossy()).await);

        // An older daemon recorded the console agent as Atlas's child: at start it stands alone, for good.
        hook("SessionStart", agent("old", &console, None)).await;
        daemon.sessions.update("old", |known| known.live.parent = Some("atlas".into())).await;
        assert_eq!(daemon.sessions.free_other_repos().await, 1);
        assert_eq!((parent_of(&daemon, "old").await, parent_of(&daemon, "fix").await.as_deref()), (None, Some("atlas")));
        hook("Stop", agent("old", &console, Some("atlas"))).await;
        assert_eq!(parent_of(&daemon, "old").await, None);
        assert_eq!(daemon.sessions.free_other_repos().await, 0);
        std::fs::remove_dir_all(&work).unwrap();
    }

    #[tokio::test]
    async fn each_hook_leaves_its_state_and_point() {
        use serde_json::json;
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        let bash = json!({ "tool_name": "Bash", "tool_input": { "command": "cargo test" } });
        let kind = |live: &LiveSession| live.point.as_ref().map(|point| point.kind);
        let live = after(&daemon, "PermissionRequest", bash.clone()).await;
        assert_eq!((live.state, kind(&live)), (LiveState::Permission, Some(PointKind::Permission)));
        assert_eq!(live.point.as_ref().unwrap().command.as_deref(), Some("cargo test"));
        // The notification that follows keeps it.
        let live = after(&daemon, "Notification", json!({ "notification_type": "permission_prompt" })).await;
        assert_eq!((live.state, kind(&live)), (LiveState::Permission, Some(PointKind::Permission)));
        daemon.point_ask("s1", "ask1").await;
        daemon.ask_closed("s1", "another", true).await;
        assert_eq!(daemon.sessions.get("s1").await.unwrap().live.state, LiveState::Permission);
        daemon.ask_closed("s1", "ask1", false).await;
        let live = daemon.sessions.get("s1").await.unwrap().live;
        assert_eq!((live.state, live.point.unwrap().ask_id), (LiveState::Permission, None));
        daemon.point_ask("s1", "ask2").await;
        daemon.ask_closed("s1", "ask2", true).await;
        let live = daemon.sessions.get("s1").await.unwrap().live;
        assert_eq!((live.state, live.point), (LiveState::Working, None));

        let question = json!({ "tool_name": "AskUserQuestion", "tool_input": { "questions": [{ "question": "Which?", "options": [{ "label": "A" }] }] } });
        let live = after(&daemon, "PermissionRequest", question).await;
        assert_eq!((live.state, kind(&live), live.last_line.as_deref()), (LiveState::Asks, Some(PointKind::Ask), Some("Which?")));
        let live = after(&daemon, "PreToolUse", bash).await;
        assert_eq!((live.state, live.point), (LiveState::Working, None));
        let live = after(&daemon, "Notification", json!({ "notification_type": "elicitation_dialog" })).await;
        assert_eq!(live.state, LiveState::Asks);

        let report = "All set.\n\nREPORT\nstate: done\nchanged:\n- 12 strings in en, az, ru\nverified: lint";
        let live = after(&daemon, "Stop", json!({ "last_assistant_message": report })).await;
        assert_eq!((live.state, live.last_line.as_deref()), (LiveState::Done, Some("Done: 12 strings in en, az, ru")));
        assert_eq!(live.background, None, "a done one goes on with nothing");
        assert!(live.finished_at.is_some(), "a done one is finished");
        let live = after(&daemon, "Notification", json!({ "notification_type": "idle_prompt" })).await;
        assert_eq!(live.state, LiveState::Done);
        assert!(live.finished_at.is_some(), "and stays so while it rests");
        let live = after(&daemon, "UserPromptSubmit", json!({ "prompt": "more" })).await;
        assert_eq!((live.state, live.finished_at), (LiveState::Working, None), "a new turn is not finished");
        let live = after(&daemon, "Stop", json!({ "last_assistant_message": "REPORT\nstate: working" })).await;
        assert_eq!((live.state, live.background), (LiveState::Idle, Some(true)), "idle between turns, its job runs");
        assert_eq!(live.finished_at, None, "one that goes on is not finished");
        let live = after(&daemon, "Notification", json!({ "notification_type": "idle_prompt" })).await;
        assert_eq!((live.state, live.background), (LiveState::Idle, Some(true)), "an idle prompt does not end it");
        let live = after(&daemon, "PreToolUse", json!({ "tool_name": "Read", "tool_input": {} })).await;
        assert_eq!((live.state, live.background), (LiveState::Working, None), "woken, it works again");
        let live = after(&daemon, "Stop", json!({ "last_assistant_message": "The build passed." })).await;
        assert_eq!((live.state, live.background), (LiveState::Idle, None), "a turn with no report stops");
        assert!(live.finished_at.is_some(), "and is finished");
        let failure = json!({ "error": "overloaded", "last_assistant_message": "API Error: 529 overloaded_error" });
        let live = after(&daemon, "StopFailure", failure).await;
        assert_eq!((live.state, kind(&live)), (LiveState::Failed, Some(PointKind::Failure)));
        assert_eq!(live.point.unwrap().excerpt.as_deref(), Some("API Error: 529 overloaded_error"));
        let live = after(&daemon, "SessionStart", json!({})).await;
        assert_eq!((live.state, live.point, live.finished_at), (LiveState::Idle, None, None), "a start finished nothing");
    }

    #[tokio::test]
    async fn the_agent_says_its_status_and_the_hooks_when_it_does_not() {
        use serde_json::json;
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        assert!(daemon.say_status("s1", AgentStatus::Done, None).await.is_err(), "no such session yet");
        let bash = json!({ "tool_name": "Bash", "tool_input": { "command": "otto status pending" } });
        let end = |message: &str| json!({ "last_assistant_message": message });
        let shown = |live: &LiveSession| (live.status.unwrap(), live.about.clone());
        let plain = |status| (status, None);

        assert_eq!(shown(&after(&daemon, "SessionStart", json!({})).await), plain(AgentStatus::Idle));
        assert_eq!(shown(&after(&daemon, "UserPromptSubmit", json!({ "prompt": "ship it" })).await), plain(AgentStatus::Working));
        let live = after(&daemon, "Stop", end("Shipped.")).await;
        assert_eq!((shown(&live), live.background, live.finished_at.is_some()), (plain(AgentStatus::Done), None, true), "nothing said: done");

        after(&daemon, "UserPromptSubmit", json!({ "prompt": "watch the CI" })).await;
        after(&daemon, "PreToolUse", bash.clone()).await;
        let said = daemon.say_status("s1", AgentStatus::Pending, Some("the CI run\nof main")).await.unwrap();
        assert_eq!(said, "pending — the CI run");
        let ci = (AgentStatus::Pending, Some("the CI run".to_owned()));
        let live = daemon.sessions.get("s1").await.unwrap().live;
        assert_eq!((shown(&live), live.load.unwrap().points), (ci.clone(), 0), "at once, and it holds nothing");
        let live = after(&daemon, "Stop", end("Waiting for the CI.")).await;
        assert_eq!((shown(&live), live.background, live.finished_at), (ci.clone(), Some(true), None), "it holds past the turn");
        assert_eq!(shown(&after(&daemon, "Notification", json!({ "notification_type": "idle_prompt" })).await), ci);
        let subagent = json!({ "tool_name": "Read", "tool_input": {}, "agent_id": "a1" });
        assert_eq!(shown(&after(&daemon, "PreToolUse", subagent).await), ci, "a subagent's step is not its own");
        daemon.mark("s1", LiveState::Idle, "").await;
        assert_eq!(shown(&daemon.sessions.get("s1").await.unwrap().live), ci);
        assert_eq!(shown(&after(&daemon, "PreToolUse", bash.clone()).await), plain(AgentStatus::Working), "woken, it works");
        assert_eq!(shown(&after(&daemon, "Stop", end("It passed.")).await), plain(AgentStatus::Done), "an old word does not come back");

        // A permission asked shows before what was said, which comes back once it is answered.
        after(&daemon, "UserPromptSubmit", json!({ "prompt": "again" })).await;
        daemon.say_status("s1", AgentStatus::Pending, None).await.unwrap();
        assert_eq!(shown(&after(&daemon, "PermissionRequest", bash.clone()).await), plain(AgentStatus::Waiting));
        assert_eq!(shown(&after(&daemon, "PreToolUse", bash.clone()).await), plain(AgentStatus::Pending));

        daemon.say_status("s1", AgentStatus::Waiting, Some("which branch")).await.unwrap();
        let live = after(&daemon, "Stop", end("Which branch?")).await;
        assert_eq!((shown(&live), live.state), ((AgentStatus::Waiting, Some("which branch".to_owned())), LiveState::Idle), "it takes a message");
        after(&daemon, "UserPromptSubmit", json!({ "prompt": "main" })).await;
        daemon.say_status("s1", AgentStatus::Working, None).await.unwrap();
        assert_eq!(shown(&after(&daemon, "Stop", end("Done.")).await), plain(AgentStatus::Done), "an ended turn is not in progress");

        after(&daemon, "UserPromptSubmit", json!({ "prompt": "more" })).await;
        daemon.say_status("s1", AgentStatus::Pending, None).await.unwrap();
        daemon.mark("s1", LiveState::Idle, INTERRUPTED).await;
        assert_eq!(shown(&daemon.sessions.get("s1").await.unwrap().live), plain(AgentStatus::Idle), "Esc ends what the turn said");
        let live = after(&daemon, "Stop", end("REPORT\nstate: question\nquestion: Which one?")).await;
        assert_eq!(shown(&live), (AgentStatus::Waiting, Some("Which one?".to_owned())), "a report says it too");
        let live = after(&daemon, "StopFailure", json!({ "error": "overloaded" })).await;
        assert_eq!(shown(&live), plain(AgentStatus::Waiting));
    }

    #[tokio::test]
    async fn a_turn_that_ends_unsaid_waits_on_its_question_or_its_job() {
        use serde_json::json;
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        let job = json!([{ "id": "b1", "type": "shell", "status": "running", "description": "Run the tests", "command": "cargo test" }]);
        let shown = |live: &LiveSession| (live.status.unwrap(), live.about.clone());
        let pending = (AgentStatus::Pending, Some("Run the tests".to_owned()));

        after(&daemon, "UserPromptSubmit", json!({ "prompt": "test it" })).await;
        let live = after(&daemon, "Stop", json!({ "last_assistant_message": "The tests run.", "background_tasks": job })).await;
        assert_eq!((shown(&live), live.background, live.finished_at), (pending, Some(true), None));
        after(&daemon, "PreToolUse", json!({ "tool_name": "Read", "tool_input": {} })).await;
        let live = after(&daemon, "Stop", json!({ "last_assistant_message": "They passed.", "background_tasks": [] })).await;
        assert_eq!(shown(&live), (AgentStatus::Done, None), "the job is over");

        after(&daemon, "UserPromptSubmit", json!({ "prompt": "again" })).await;
        let asks = json!({ "last_assistant_message": "They run.\n\nShall I push it?", "background_tasks": job });
        let live = after(&daemon, "Stop", asks.clone()).await;
        assert_eq!(shown(&live), (AgentStatus::Waiting, Some("Shall I push it?".to_owned())), "the owner before the job");

        after(&daemon, "UserPromptSubmit", json!({ "prompt": "no" })).await;
        daemon.say_status("s1", AgentStatus::Done, None).await.unwrap();
        assert_eq!(shown(&after(&daemon, "Stop", asks).await), (AgentStatus::Done, None), "the agent's own word before both");
        let report = json!({ "last_assistant_message": "REPORT\nstate: done\nverified: yes", "background_tasks": job });
        assert_eq!(shown(&after(&daemon, "Stop", report).await), (AgentStatus::Done, None), "so is its report");
    }

    #[tokio::test]
    async fn a_turn_that_pushed_and_ends_unsaid_is_asked_once_and_keeps_its_message() {
        use serde_json::json;
        let daemon = Arc::new(Daemon::for_test(Firebase::unreachable(), "m1"));
        let push = json!({ "tool_name": "Bash", "tool_input": { "command": "git push origin main" } });
        let end = |message: &str| json!({ "last_assistant_message": message });
        let stop = async |input: Value, attended: bool| {
            daemon.hook("Stop", hooked(), input, attended, None, None, std::future::pending()).await.unwrap()
        };
        let live = async || daemon.sessions.get("s1").await.unwrap().live;

        after(&daemon, "UserPromptSubmit", json!({ "prompt": "push it" })).await;
        after(&daemon, "PreToolUse", push.clone()).await;
        let asked = stop(end("Pushed."), true).await.expect("it is asked");
        assert_eq!(asked["decision"], "block");
        assert_eq!(live().await.state, LiveState::Working, "its turn goes on");
        daemon.say_status("s1", AgentStatus::Pending, Some("the CI run")).await.unwrap();
        assert_eq!(stop(json!({ "last_assistant_message": "Said.", "stop_hook_active": true }), false).await, None);
        let ended = live().await;
        assert_eq!((ended.status, ended.about.as_deref()), (Some(AgentStatus::Pending), Some("the CI run")));
        assert_eq!(ended.last_line.as_deref(), Some("Pushed."));

        // It said it by itself, ends with a question, or nobody comes back to it: not asked.
        for (said, message, attended) in [(true, "Pushed.", false), (false, "Shall I release it?", false), (false, "Pushed.", false)] {
            after(&daemon, "UserPromptSubmit", json!({ "prompt": "push it" })).await;
            after(&daemon, "PreToolUse", push.clone()).await;
            if said {
                daemon.say_status("s1", AgentStatus::Done, None).await.unwrap();
            }
            assert_eq!(daemon.ask_status("s1", &end(message)).await.is_some(), !said && !message.ends_with('?'));
            daemon.said_before_ask("s1").await;
            assert_eq!(stop(end(message), attended).await, None);
        }
        // Its last words ask the owner without a question, beside a job that ends: asked, and what it says stands.
        let tours = "Sixteen are ready.\n\nAnswer each on the board: keep, change or drop. Let me know which.";
        let job = json!([{ "id": "b1", "type": "shell", "status": "running", "description": "Run the tests", "command": "cargo test" }]);
        after(&daemon, "UserPromptSubmit", json!({ "prompt": "show them" })).await;
        let asked = stop(json!({ "last_assistant_message": tours, "background_tasks": job }), true).await.expect("it is asked");
        assert_eq!(asked["reason"], ending::ASK_OWNER);
        daemon.say_status("s1", AgentStatus::Waiting, Some("which to keep")).await.unwrap();
        stop(json!({ "last_assistant_message": "Said.", "background_tasks": job, "stop_hook_active": true }), false).await;
        let ended = live().await;
        assert_eq!((ended.status, ended.about.as_deref()), (Some(AgentStatus::Waiting), Some("which to keep")));
        assert_eq!(ended.last_line.as_deref(), Some("Sixteen are ready."));
        // One that ignores it is not asked again.
        after(&daemon, "PreToolUse", push).await;
        assert!(daemon.ask_status("s1", &json!({ "last_assistant_message": "Pushed.", "stop_hook_active": true })).await.is_none());
    }

    #[tokio::test]
    async fn with_firebase_failing_a_sessions_change_reaches_a_subscriber_at_once() {
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        let (subscription, start) = daemon.state.subscribe(Some(vec!["live".to_owned()]), None);
        assert!(matches!(start, Start::Snapshot { ref items, .. } if items.is_empty()));
        daemon.sessions.known.lock().await.insert("s1".to_owned(), known("working"));
        let begun = Instant::now();
        let failed = write(&daemon).await;
        let Ok(Msg::Change(change)) = tokio::time::timeout(Duration::from_secs(1), async { subscription.next().await }).await else {
            panic!("no change")
        };
        assert!(begun.elapsed() < Duration::from_millis(100), "took {:?}", begun.elapsed());
        assert!(failed, "the unreachable Firebase refused the write");
        assert_eq!((change.item.topic.as_str(), change.item.mac_id.as_deref(), change.item.key.as_str()), ("live", Some("m1"), "s1"));
        assert_eq!(change.item.value["state"], "working");
        // The next try finds it still unwritten, and says nothing new to the subscriber.
        daemon.sessions.known.lock().await.get_mut("s1").unwrap().live.state = crate::protocol::LiveState::Asks;
        write(&daemon).await;
        let Ok(Msg::Change(change)) = tokio::time::timeout(Duration::from_secs(1), async { subscription.next().await }).await else {
            panic!("no second change")
        };
        assert_eq!((change.rev, change.item.value["state"].as_str()), (2, Some("asks")));
    }

    #[tokio::test]
    async fn an_ended_session_is_removed_from_the_store_while_firebase_fails() {
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        daemon.sessions.known.lock().await.insert("s1".to_owned(), known("idle"));
        write(&daemon).await;
        assert!(daemon.state.get("live", Some("m1"), "s1").is_some());
        daemon.sessions.known.lock().await.get_mut("s1").unwrap().ended = true;
        write(&daemon).await;
        assert!(daemon.state.get("live", Some("m1"), "s1").is_none());
    }

    #[tokio::test]
    async fn a_firebase_that_never_answers_holds_neither_the_window_nor_the_file() {
        // Connections are taken and nothing is ever said on them.
        let silent = std::net::TcpListener::bind("127.0.0.1:0").unwrap();
        let firebase = Firebase::at(format!("http://{}", silent.local_addr().unwrap()));
        let daemon = Daemon::for_test(firebase, "m1");
        let (subscription, _) = daemon.state.subscribe(Some(vec!["live".to_owned()]), None);
        let next = async || match tokio::time::timeout(Duration::from_secs(1), subscription.next()).await {
            Ok(Msg::Change(change)) => (change.item.key, change.item.value),
            other => panic!("no change: {other:?}"),
        };
        let following = daemon.clone();
        let following = tokio::spawn(async move { follow(&following).await });

        let pane = Pane { socket: "/tmp/tmux-501/default".into(), id: "%354".into() };
        let running = Known { pane: Some(Running { pane, program: "2.1.332".into() }), ..known("working") };
        daemon.sessions.put("s1", running).await;
        daemon.rewrite_live().await;
        assert_eq!(next().await.0, "s1");
        let file: Value = serde_json::from_slice(&std::fs::read(&daemon.sessions.file).unwrap()).unwrap();
        assert_eq!(file["s1"]["pane"]["pane"]["id"], "%354", "its pane is in the file by the time the window hears of it");

        // Firebase still holds the first write.
        daemon.sessions.put("s2", known("idle")).await;
        daemon.sessions.update("s1", |known| known.live.state = LiveState::Asks).await;
        let (one, other) = (next().await, next().await);
        let said: HashMap<String, Value> = HashMap::from([one, other]);
        assert_eq!((said["s1"]["state"].as_str(), said["s2"]["state"].as_str()), (Some("asks"), Some("idle")));
        daemon.sessions.close("s1").await;
        assert_eq!(next().await, ("s1".to_owned(), Value::Null));
        following.abort();
    }

    #[tokio::test]
    async fn firebase_gets_a_session_as_it_is_by_then_and_lets_go_of_one_that_ended() {
        let stale = serde_json::json!({ "live": { "m1": { "gone": { "state": "idle" } }, "m2": { "theirs": { "state": "idle" } } } });
        let (firebase, fake) = crate::firebase::testing::Fake::start(stale).await;
        let daemon = Daemon::for_test(firebase, "m1");
        daemon.sessions.put("s1", known("working")).await;
        forget_unknown(&daemon).await;
        assert!(fake.at("live/m1/gone").is_null());
        assert_eq!(fake.at("live/m2/theirs/state"), "idle", "another computer's is not this one's to delete");
        assert!(!write(&daemon).await);
        assert_eq!(fake.at("live/m1/s1/state"), "working");

        daemon.sessions.close("s1").await;
        assert!(!write(&daemon).await);
        assert!(fake.at("live/m1/s1").is_null());
        assert!(daemon.sessions.held("s1").await.is_none());
    }

    #[tokio::test]
    async fn a_session_resumed_before_firebase_took_its_end_runs_again() {
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        after(&daemon, "UserPromptSubmit", serde_json::json!({ "prompt": "Fix it" })).await;
        daemon.track("SessionEnd", &hooked(), &serde_json::json!({}), None).await;
        assert!(write(&daemon).await, "its end is still to be written");
        assert!(daemon.state.get("live", Some("m1"), "s1").is_none());
        let moved = Session { account_id: "a2".into(), alias: "work".into(), ..hooked() };
        daemon.track("SessionStart", &moved, &serde_json::json!({ "source": "resume" }), None).await;
        write(&daemon).await;
        assert_eq!(daemon.state.get("live", Some("m1"), "s1").expect("it runs")["alias"], "work");
    }

    #[test]
    fn a_statusline_names_effort_and_cost() {
        let input = serde_json::json!({
            "model": { "display_name": "Opus 5.5" },
            "context_window": { "total_input_tokens": 15500, "total_output_tokens": 1200, "used_percentage": 8 },
            "cost": { "total_cost_usd": 0.01234 },
            "effort": { "level": "high" }
        });
        let status = Status::of(&input);
        assert_eq!(status, Status { effort: Some("high".into()), cost_usd: Some(0.01234) });
    }

    #[test]
    fn a_statusline_without_them_names_none() {
        // A model with no effort parameter has no `effort`; before the first answer there is no cost.
        assert_eq!(Status::of(&serde_json::json!({ "model": { "display_name": "Haiku" } })), Status::default());
    }

    #[test]
    fn an_interrupted_turn_is_idle_once_its_prompt_shows() {
        assert_eq!(after_interrupt(Turn::Running), None);
        assert_eq!(after_interrupt(Turn::Unknown), None);
        assert_eq!(after_interrupt(Turn::Idle), Some(LiveState::Idle));
    }

    #[test]
    fn a_working_session_at_its_prompt_is_set_idle_but_a_waiting_one_is_not() {
        assert_eq!(settled(LiveState::Working, Turn::Idle), Some(LiveState::Idle));
        assert_eq!(settled(LiveState::Working, Turn::Running), None);
        assert_eq!(settled(LiveState::Working, Turn::Unknown), None);
        assert_eq!(settled(LiveState::Permission, Turn::Idle), None);
        assert_eq!(settled(LiveState::Idle, Turn::Running), None);
    }

    #[test]
    fn a_session_with_an_unknown_state_is_skipped_and_the_others_stay() {
        let good = serde_json::to_value(known("idle")).unwrap();
        let strange = serde_json::json!({
            "cwd": "/w", "transcript": null, "pane": null,
            "live": { "accountId": "a1", "alias": "p", "project": "o", "cwd": "/w", "state": "meditating", "updatedAt": 1 },
        });
        let bytes = serde_json::to_vec(&serde_json::json!({ "s1": good, "s2": strange, "s3": good })).unwrap();
        let mut ids: Vec<_> = known_sessions(&bytes).unwrap().into_keys().collect();
        ids.sort();
        assert_eq!(ids, ["s1", "s3"]);
        assert!(known_sessions(b"{\"s1\":").is_err());
    }

}
