//! Load and limits (`docs/protocol` → The manager → Load): the points each agent holds, the computer's budget, the
//! gates and the queue for Otto's own starts, `/load/{macId}`, and one event for each threshold crossed.
//!
//! An agent's points are what its report said it holds (`load:`), else an estimate from its tool calls, never under
//! what Otto declared when it started it. A start of Otto's — `worker_start`, an agent's child — is held back by a
//! gate or the budget and started by itself once it fits; **the owner's own start never is**.

use std::sync::atomic::{AtomicBool, Ordering};
use tokio::sync::watch;
use super::assistant::report::Report;
use super::assistant::start::{Launched, Launching, Start};
use super::assistant::triage::Kind;
use super::live::Known;
use super::settings::{self, Gates};
use super::{Daemon, expand, system};
use crate::log::{log, now_ms};
use crate::protocol::{AgentLoad, Build, Limits, Load, LoadBuild, LoadHolder, LoadSource, LiveState, Memory, Millis, Pressure, QueuedStart, TaskState, Wait};
use anyhow::{Result, bail};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::collections::BTreeSet;
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::{Mutex, Notify};

pub const LIGHT: u32 = 1;
pub const NORMAL: u32 = 2;
pub const HEAVY: u32 = 3;
/// What a report said holds an idle agent this long at most: a background job that never woke it is not counted for ever.
const HELD_FOR: i64 = 2 * 60 * 60 * 1000;
/// A start not seen working by then no longer holds its place.
const RESERVED_FOR: i64 = 5 * 60 * 1000;
/// How often the queue, the thresholds and `/load` are looked at when no agent's load changed.
const TICK: Duration = Duration::from_secs(15);
/// Free memory this much over its gate arms the gate's event again.
const MEMORY_BACK: u32 = 5;
/// `/load` is written for the memory alone when its free share moved this much.
const MEMORY_STEP: u32 = 3;
/// `/load` is written for the disk alone when its used gigabytes moved this much.
const DISK_STEP: f64 = 1.0;
/// `/load` is written for the processors alone when their share moved this much.
const CPU_STEP: u32 = 10;
const MODEL: &str = "opus";

/// What an agent holds, and why.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Work {
    pub points: u32,
    /// A few words after the weight: "Gradle build".
    pub why: String,
}

impl Work {
    fn new(points: u32, why: &str) -> Self {
        Self { points, why: why.to_owned() }
    }
}

/// What an agent's turn, or the report that ended it, says it holds.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct Held {
    /// The running turn's estimate.
    turn: Option<Work>,
    /// What it holds while idle: its last turn ended `working`, since when.
    after: Option<(Work, LoadSource, Millis)>,
    /// What Otto declared when it started it: the least it holds while it works.
    declared: Option<u32>,
}

/// What a session does, as its load is read from it.
#[derive(Debug, Clone, Copy)]
pub struct Doing {
    pub state: LiveState,
    /// Stuck only because it went silent, so its work still runs.
    pub silent: bool,
    /// It said it waits on something (`AgentStatus::Pending`): its turn holds nothing, only a build of its or what its
    /// report named.
    pub pending: bool,
}

impl From<LiveState> for Doing {
    fn from(state: LiveState) -> Self {
        Self { state, silent: false, pending: false }
    }
}

impl Held {
    /// A turn begins: what the last one held is over.
    pub fn turn_began(&mut self) {
        self.turn = None;
        self.after = None;
    }

    /// A tool call: a heavy one counts while it is the last, coding holds for the rest of the turn.
    pub fn tool(&mut self, tool: &str, input: &Value) {
        let new = estimate(tool, input);
        self.after = None;
        let keeps = new.points < NORMAL && self.turn.as_ref().is_some_and(|turn| turn.points == NORMAL);
        if !keeps {
            self.turn = Some(new);
        }
    }

    /// A turn ended: one that goes on by itself (`state: working`) keeps what its report says it holds, else what its
    /// turn held; any other holds nothing, and its declared points are spent.
    pub fn turn_ended(&mut self, report: Option<&Report>, now: Millis) {
        let turn = self.turn.take();
        self.after = None;
        let Some(report) = report.filter(|report| report.state == super::assistant::report::State::Working) else {
            if report.is_some() {
                self.declared = None;
            }
            return;
        };
        self.after = match report.load.as_deref().and_then(reported) {
            Some(work) => {
                self.declared = None;
                Some((work, LoadSource::Reported, now))
            }
            // A turn of no tool call holds nothing, yet goes on all the same.
            None => Some((turn.map_or_else(|| Work::new(0, ""), |turn| self.floored(turn)), LoadSource::Estimated, now)),
        };
    }

    pub fn declare(&mut self, points: u32) {
        self.declared = Some(points);
    }

    /// Whether what it holds while idle is past `HELD_FOR`; it is let go then.
    pub fn expire(&mut self, now: Millis) -> bool {
        let old = self.after.as_ref().is_some_and(|(_, _, at)| now - at > HELD_FOR);
        if old {
            self.after = None;
        }
        old
    }

    fn floored(&self, work: Work) -> Work {
        match self.declared {
            Some(declared) if declared > work.points => Work::new(declared, "its brief"),
            _ => work,
        }
    }

    /// `/live/…/load` for a session `doing` that; `build`: a build of its runs (`builds`), heavy whatever its turn does,
    /// unless it only waits for the slot.
    pub fn load(&self, doing: impl Into<Doing>, build: Option<&Build>, before: Option<&AgentLoad>, now: Millis) -> AgentLoad {
        let Doing { state, silent, pending } = doing.into();
        let working = !pending && (state == LiveState::Working || (state == LiveState::Stuck && silent));
        let held = if working {
            Some((self.floored(self.turn.clone().unwrap_or_else(|| Work::new(LIGHT, "thinking"))), LoadSource::Estimated))
        } else if state == LiveState::Idle || pending {
            self.after.as_ref().map(|(work, source, _)| (work.clone(), *source))
        } else {
            None
        };
        let building = build.filter(|build| !build.queued).map(|build| (Work::new(HEAVY, &format!("{} build", build.kind)), LoadSource::Estimated));
        let held = match (held, building) {
            (Some(held), Some(building)) => Some(if building.0.points > held.0.points { building } else { held }),
            (held, building) => held.or(building),
        };
        let (points, word, src) = match held {
            Some((work, source)) => {
                let word = match work.why.is_empty() {
                    true => weight(work.points).to_owned(),
                    false => format!("{} · {}", weight(work.points), work.why),
                };
                (work.points, word, source)
            }
            None => {
                let word = match state {
                    LiveState::Working | LiveState::Idle | LiveState::Done if pending => "pending",
                    LiveState::Asks | LiveState::Permission => "waiting",
                    LiveState::Stuck => "stuck",
                    LiveState::Done => "done",
                    LiveState::Failed => "failed",
                    LiveState::Working | LiveState::Idle => "idle",
                };
                (0, word.to_owned(), LoadSource::Estimated)
            }
        };
        let at = match before {
            Some(before) if before.points == points && before.word == word && before.src == src => before.at,
            _ => now,
        };
        AgentLoad { points, word, src, at }
    }
}

fn weight(points: u32) -> &'static str {
    match points {
        0 => "idle",
        LIGHT => "light",
        NORMAL => "normal",
        _ => "heavy",
    }
}

/// A weight by its word, as a start and a report name it.
pub fn points_of(word: &str) -> Option<u32> {
    match word.to_ascii_lowercase().as_str() {
        "none" => Some(0),
        "light" => Some(LIGHT),
        "normal" => Some(NORMAL),
        "heavy" => Some(HEAVY),
        _ => None,
    }
}

/// A report's `load:`: "heavy — Gradle tests".
fn reported(value: &str) -> Option<Work> {
    let value = value.trim();
    let word: String = value.chars().take_while(char::is_ascii_alphabetic).collect();
    let points = points_of(&word)?;
    let why = value[word.len()..].trim_matches(|c: char| c.is_whitespace() || "—–-·:,;().".contains(c));
    Some(Work::new(points, why))
}

/// What a tool call says the agent is at: a full build or device tests heavy, writing code and tests normal, the rest
/// light.
pub fn estimate(tool: &str, input: &Value) -> Work {
    let text = |key: &str| input.get(key).and_then(Value::as_str).unwrap_or_default();
    match tool {
        "Bash" => command(text("command")),
        "Edit" | "Write" | "MultiEdit" | "NotebookEdit" => {
            let path = text("file_path");
            match [".md", ".mdx", ".txt"].iter().any(|end| path.ends_with(end)) {
                true => Work::new(LIGHT, "writing"),
                false => Work::new(NORMAL, "coding"),
            }
        }
        "Agent" | "Task" => Work::new(NORMAL, "subagents"),
        _ => Work::new(LIGHT, "reading"),
    }
}

/// The heaviest of a command line's parts.
fn command(line: &str) -> Work {
    line.split(['\n', ';', '&', '|'])
        .map(part)
        .max_by_key(|work| work.points)
        .unwrap_or_else(|| Work::new(LIGHT, "a command"))
}

fn part(part: &str) -> Work {
    let mut words = part.split_whitespace().map(|word| word.trim_matches(['(', ')', '"', '\''])).peekable();
    // What only runs another command: `VAR=x`, `time`, `timeout 600`, `env`, `nice`, `caffeinate`.
    while let Some(word) = words.peek() {
        let wrapper = matches!(*word, "time" | "timeout" | "gtimeout" | "env" | "nice" | "nohup" | "caffeinate" | "exec");
        if wrapper || word.contains('=') || word.starts_with('-') || word.parse::<u64>().is_ok() {
            words.next();
        } else {
            break;
        }
    }
    let words: Vec<&str> = words.collect();
    let Some((program, rest)) = words.split_first() else { return Work::new(LIGHT, "a command") };
    let program = program.rsplit('/').next().unwrap_or(program);
    let has = |names: &[&str]| rest.iter().any(|word| names.contains(word));
    // The first word that is no option: `cargo +nightly --locked test` runs `test`.
    let verb = rest.iter().find(|word| !word.starts_with(['-', '+'])).copied().unwrap_or_default();
    let heavy = |why: &str| Work::new(HEAVY, why);
    let normal = |why: &str| Work::new(NORMAL, why);
    match program {
        "otto" if verb == "queue" => heavy("a build"),
        "gradlew" | "gradle" if !has(&["--version", "--stop", "--status", "help", "tasks", "projects"]) => heavy("Gradle"),
        "cargo" if matches!(verb, "build" | "b" | "test" | "t" | "nextest" | "bench" | "run" | "r" | "install") => heavy("Cargo"),
        "cargo" if matches!(verb, "check" | "c" | "clippy") => normal("Cargo check"),
        "xcodebuild" if !has(&["-list", "-version", "-showsdks", "-showBuildSettings"]) => heavy("Xcode"),
        "maestro" if verb == "test" => heavy("device tests"),
        "docker" if verb == "build" => heavy("a Docker build"),
        "swift" | "flutter" if verb == "build" => heavy("a build"),
        "npm" | "pnpm" | "yarn" | "bun" if has(&["test", "build"]) => normal("tests"),
        "pytest" | "jest" | "vitest" => normal("tests"),
        "go" | "swift" | "flutter" | "make" if matches!(verb, "test" | "build") => normal("tests"),
        _ => Work::new(LIGHT, "a command"),
    }
}

/// A worker asked for, as the queue keeps it until it fits.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct Order {
    /// Names a queued start, so it is run once.
    #[serde(skip_serializing_if = "String::is_empty")]
    pub id: String,
    pub task_id: Option<String>,
    pub alias: String,
    pub cwd: String,
    pub prompt: String,
    pub worktree: Option<String>,
    pub project: String,
    pub project_mcp: Vec<String>,
    pub model: Option<String>,
    pub workflows: bool,
    pub parent: Option<String>,
    /// What it will hold: 1, 2 or 3.
    pub points: u32,
    /// The owner asked for it: it starts at once, whatever the gates say.
    pub by_owner: bool,
    pub queued_at: Millis,
}

impl Order {
    fn start(&self) -> Start<'_> {
        Start {
            task_id: self.task_id.as_deref(),
            alias: &self.alias,
            cwd: &self.cwd,
            prompt: &self.prompt,
            worktree: self.worktree.as_deref(),
            project: &self.project,
            project_mcp: &self.project_mcp,
            model: self.model.as_deref(),
            // Only Otto's and the agents' starts queue, and they name none.
            permission_mode: None,
            workflows: self.workflows,
            parent: self.parent.as_deref(),
            lead: None,
            ready: None,
            reservation: None,
        }
    }
}

/// What a start asked for came to.
pub(crate) enum Admitted {
    Started(Launched),
    Queued(Queued),
}

#[derive(Debug, Clone, PartialEq)]
pub(crate) struct Queued {
    pub wait: Wait,
    /// For `budget`: it starts once `used` is at most this.
    pub at: Option<u32>,
    /// 1 is the next to start.
    pub position: usize,
    pub used: u32,
    pub budget: u32,
}

/// How much of an account's two windows is used now; a window past its reset is empty again.
#[derive(Debug, Clone, Copy, Default, PartialEq)]
pub(super) struct Used {
    five_hour: i64,
    week: i64,
}

impl Used {
    fn of(limits: Option<&Limits>, now: Millis) -> Self {
        let of = |window: Option<&crate::protocol::Window>| {
            window.filter(|window| window.resets_at > now).map_or(0, |window| window.used_percentage)
        };
        Self {
            five_hour: of(limits.and_then(|limits| limits.five_hour.as_ref())),
            week: of(limits.and_then(|limits| limits.seven_day.as_ref())),
        }
    }
}

/// The points the computer may hold for a start on an account used so: halved past the weekly gate.
fn budget(gates: &Gates, used: Used) -> u32 {
    match used.week > gates.weekly_halves {
        true => gates.budget / 2,
        false => gates.budget,
    }
}

/// Why a start of `points` is held back now, and for the budget the points `held` must come down to.
fn gate(gates: &Gates, account: Used, free_memory: Option<u32>, held: u32, points: u32) -> Option<(Wait, Option<u32>)> {
    if account.five_hour > gates.five_hour_stops || account.week > gates.weekly_stops {
        return Some((Wait::Account, None));
    }
    if points >= HEAVY && free_memory.is_some_and(|free| free < gates.free_memory) {
        return Some((Wait::Memory, None));
    }
    let budget = budget(gates, account);
    // A computer that holds nothing takes any one start, whatever its budget was set to.
    (held > 0 && held + points > budget).then(|| (Wait::Budget, Some(budget.saturating_sub(points))))
}

impl State {
    /// Holds `points` for a start about to be launched; the reservation's id.
    fn reserve(&mut self, points: u32) -> u64 {
        self.reservations += 1;
        self.reserved.push(Reservation { id: self.reservations, pane: None, points, at: now_ms() });
        self.reservations
    }
}

/// What the queue keeps over a restart.
#[derive(Debug, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", default)]
struct Stored {
    queue: Vec<Order>,
    /// The queued starts taken out to run and not yet through: written before they run, so one a stopped daemon was
    /// launching is never launched again.
    launching: Vec<Order>,
    /// The thresholds told and not yet gone back under.
    told: BTreeSet<String>,
}

/// A start launching, or launched and not yet seen holding points.
#[derive(Debug)]
struct Reservation {
    id: u64,
    /// Its window, once that is open.
    pane: Option<String>,
    points: u32,
    at: Millis,
}

#[derive(Default)]
struct State {
    stored: Option<Stored>,
    reserved: Vec<Reservation>,
    reservations: u64,
    /// Why each queued start waited at the last look, in the queue's order.
    waits: Vec<(Wait, Option<u32>)>,
}

pub struct Loads {
    path: PathBuf,
    /// One decision at a time, so two starts see each other. Never held while a start is launched: git and tmux may
    /// take long, and every report goes through here.
    state: Mutex<State>,
    pub changed: Notify,
    /// The sessions kept over a restart are read: until then nothing is counted, so nothing starts.
    pub restored: watch::Sender<bool>,
    /// The starts a stopped daemon cut short are dealt with: once a run, however often `keep` starts.
    cut_short: AtomicBool,
    written: Mutex<Option<Load>>,
    /// How busy the processors were at the last look, half of it from the looks before: a short burst says little.
    cpu: std::sync::Mutex<Option<u32>>,
    /// The memory a test reads instead of the computer's.
    memory: std::sync::Mutex<Option<Memory>>,
    /// Every build running (`builds`).
    builds: std::sync::Mutex<Vec<LoadBuild>>,
}

impl Default for Loads {
    fn default() -> Self {
        Self::at(crate::paths::config_dir().join("load.json"))
    }
}

impl Loads {
    pub fn at(path: PathBuf) -> Self {
        Self {
            path,
            state: Default::default(),
            changed: Notify::new(),
            restored: watch::Sender::new(false),
            cut_short: Default::default(),
            written: Default::default(),
            memory: Default::default(),
            cpu: Default::default(),
            builds: Default::default(),
        }
    }

    /// The builds running now: whether they changed.
    pub(super) fn set_builds(&self, builds: Vec<LoadBuild>) -> bool {
        let Ok(mut held) = self.builds.lock() else { return false };
        let changed = *held != builds;
        *held = builds;
        changed
    }

    fn builds(&self) -> Vec<LoadBuild> {
        self.builds.lock().map(|builds| builds.clone()).unwrap_or_default()
    }

    fn stored<'a>(&self, state: &'a mut State) -> &'a mut Stored {
        state.stored.get_or_insert_with(|| {
            std::fs::read(&self.path).ok().and_then(|bytes| serde_json::from_slice(&bytes).ok()).unwrap_or_default()
        })
    }

    /// Writes what is kept; whether it is on disk now.
    fn save(&self, state: &mut State) -> bool {
        let Ok(json) = serde_json::to_vec_pretty(self.stored(state)) else { return false };
        // A brief is the owner's: the file is theirs alone (0600).
        if let Err(error) = crate::paths::write_atomic(&self.path, &json) {
            log!("load: {} is not written: {error}", self.path.display());
            return false;
        }
        true
    }

    /// The window a reserved start opened: its time runs from here.
    pub(super) async fn reserved_pane(&self, id: u64, pane: &str) {
        let mut state = self.state.lock().await;
        if let Some(reserved) = state.reserved.iter_mut().find(|reserved| reserved.id == id) {
            reserved.pane = Some(pane.to_owned());
            reserved.at = now_ms();
        }
    }
}

impl Daemon {
    async fn memory(&self) -> Option<Memory> {
        if let Ok(memory) = self.load.memory.lock()
            && let Some(memory) = memory.clone()
        {
            return Some(memory);
        }
        system::memory_now().await
    }

    /// The account `alias` is signed in to.
    fn account_of(&self, alias: &str) -> String {
        let accounts = self.host.accounts().unwrap_or_default();
        match accounts.iter().find(|(name, _)| name == alias) {
            Some((name, directory)) => crate::accounts::account_id(name, directory),
            None => format!("alias:{alias}"),
        }
    }

    fn used_of(&self, account_id: &str) -> Used {
        let limits: Option<Limits> =
            self.state.get("limits", None, account_id).and_then(|value| serde_json::from_value(value).ok());
        Used::of(limits.as_ref(), now_ms())
    }

    /// The account whose week sets the budget `/load` shows: the one Otto's starts run on by default.
    fn usual_alias(&self) -> String {
        self.assistant.config.as_ref().map_or_else(|| "personal".to_owned(), |config| config.alias.clone())
    }

    /// The agents holding points, the earliest first, and the points held with the starts on their way.
    async fn held_now(&self, state: &mut State) -> (Vec<LoadHolder>, u32) {
        let mut sessions: Vec<(String, Known)> = self.sessions.all().await;
        sessions.sort_by(|(a, one), (b, two)| (one.opened, a).cmp(&(two.opened, b)));
        let holders: Vec<LoadHolder> = sessions
            .iter()
            .filter_map(|(id, known)| {
                let points = known.live.load.as_ref()?.points;
                (points > 0).then(|| LoadHolder { session_id: id.clone(), points })
            })
            .collect();
        let now = now_ms();
        state.reserved.retain(|reserved| {
            let counted = sessions.iter().any(|(id, known)| {
                known.pane.as_ref().is_some_and(|running| reserved.pane.as_ref() == Some(&running.pane.id))
                    && holders.iter().any(|holder| holder.session_id == *id)
            });
            !counted && now - reserved.at < RESERVED_FOR
        });
        // A build no agent started loads the computer all the same, unless `builds.countOutside` is off.
        let used = holders.iter().map(|holder| holder.points).sum::<u32>()
            + state.reserved.iter().map(|reserved| reserved.points).sum::<u32>()
            + super::builds::outside_points(&self.load.builds(), settings::settings().builds.count_outside);
        (holders, used)
    }

    /// Launches the order under its reservation, which holds its points until its session does; a launch that fails
    /// gives them back.
    async fn launch_order(self: Arc<Self>, order: Order, reservation: u64) -> Result<Launching> {
        let launched = self.launch_worker(Start { reservation: Some(reservation), ..order.start() }).await;
        if launched.is_err() {
            self.load.state.lock().await.reserved.retain(|reserved| reserved.id != reservation);
            self.load.changed.notify_one();
        }
        launched
    }

    /// The session a launched pane reported: it holds at least what was declared for it.
    pub(super) async fn started_with(&self, pane: &str, session_id: &str) {
        let points = {
            let state = self.load.state.lock().await;
            state.reserved.iter().find(|reserved| reserved.pane.as_deref() == Some(pane)).map(|reserved| reserved.points)
        };
        if let Some(points) = points {
            self.sessions.declare(session_id, points).await;
        }
    }

    /// A start of Otto's or of an agent's: launched when the gates and the budget let it, else queued. The owner's is
    /// launched whatever they say.
    pub(crate) async fn admit(self: &Arc<Self>, mut order: Order) -> Result<Admitted> {
        order.points = order.points.clamp(LIGHT, HEAVY);
        let reservation = {
            let mut state = self.load.state.lock().await;
            // A start asked for again replaces the one still waiting.
            if let Some(task) = order.task_id.clone() {
                let same = |queued: &Order| queued.task_id.as_ref() == Some(&task) && queued.cwd == order.cwd && queued.worktree == order.worktree;
                self.load.stored(&mut state).queue.retain(|queued| !same(queued));
            }
            let held_back = if order.by_owner {
                None
            } else {
                let gates = settings::settings().load;
                let memory = self.memory().await.map(|memory| memory.free_pct);
                let (_, used) = self.held_now(&mut state).await;
                let account = self.used_of(&self.account_of(&order.alias));
                // What waits for points already takes them first.
                let ahead = self.load.stored(&mut state).queue.len();
                let waiting = state.waits.iter().take(ahead).any(|(wait, _)| *wait == Wait::Budget);
                gate(&gates, account, memory, used, order.points)
                    .or_else(|| waiting.then(|| (Wait::Budget, Some(budget(&gates, account).saturating_sub(order.points)))))
                    .map(|(wait, at)| (wait, at, used, budget(&gates, account)))
            };
            match held_back {
                None => {
                    self.load.save(&mut state);
                    state.reserve(order.points)
                }
                Some((wait, at, used, budget)) => {
                    self.check_order(&order)?;
                    order.id = super::state::push_id();
                    order.queued_at = now_ms();
                    self.load.stored(&mut state).queue.push(order.clone());
                    let position = self.load.stored(&mut state).queue.len();
                    state.waits.resize(position - 1, (Wait::Budget, None));
                    state.waits.push((wait, at));
                    self.load.save(&mut state);
                    drop(state);
                    log!("load: a start in {} is queued ({wait:?}): {used} of {budget} points held", order.project);
                    if let Some(task) = &order.task_id
                        && self.tasks.get(task).await.is_some_and(|task| task.state != TaskState::Running)
                        && let Err(error) = self.update_task(task, |task| task.state = TaskState::Queued).await
                    {
                        log!("load: {task}: {error:#}");
                    }
                    self.load.changed.notify_one();
                    return Ok(Admitted::Queued(Queued { wait, at, position, used, budget }));
                }
            }
        };
        self.load.changed.notify_one();
        // A task of its own, so an asker that goes away leaves no half-made start.
        let launching = tokio::spawn(self.clone().launch_order(order, reservation)).await??;
        Ok(Admitted::Started(launching.launched().await?))
    }

    /// What would fail the start later is refused now, while its asker listens.
    fn check_order(&self, order: &Order) -> Result<()> {
        if !self.host.accounts()?.iter().any(|(alias, _)| *alias == order.alias) {
            bail!("no alias {} on this computer", order.alias);
        }
        if !expand(&order.cwd).is_dir() {
            bail!("no folder {}", order.cwd);
        }
        Ok(())
    }

    /// Takes a task's starts out of the queue: Otto closed the task. A task the daemon closed on a worker's report
    /// keeps its queued ones.
    pub(super) async fn unqueue(&self, task_id: &str) -> usize {
        let mut state = self.load.state.lock().await;
        let queue = &mut self.load.stored(&mut state).queue;
        let before = queue.len();
        queue.retain(|order| order.task_id.as_deref() != Some(task_id));
        let dropped = before - queue.len();
        if dropped > 0 {
            state.waits.clear();
            self.load.save(&mut state);
            self.load.changed.notify_one();
        }
        dropped
    }

    /// Starts what the queue holds and now fits, the first first: one waiting for points keeps the later ones waiting,
    /// one waiting for its account or for memory does not.
    pub(super) async fn pump(self: &Arc<Self>) {
        let gates = settings::settings().load;
        let memory = self.memory().await.map(|memory| memory.free_pct);
        let mut state = self.load.state.lock().await;
        let mut waits = Vec::new();
        let mut index = 0;
        let mut points_wanted = false;
        while let Some(order) = self.load.stored(&mut state).queue.get(index).cloned() {
            let (_, used) = self.held_now(&mut state).await;
            let account = self.used_of(&self.account_of(&order.alias));
            let held_back = gate(&gates, account, memory, used, order.points).or_else(|| {
                points_wanted.then(|| (Wait::Budget, Some(budget(&gates, account).saturating_sub(order.points))))
            });
            if let Some(held_back) = held_back {
                points_wanted |= held_back.0 == Wait::Budget;
                waits.push(held_back);
                index += 1;
                continue;
            }
            let mut order = self.load.stored(&mut state).queue.remove(index);
            // One queued by an earlier daemon has no id.
            if order.id.is_empty() {
                order.id = super::state::push_id();
            }
            self.load.stored(&mut state).launching.push(order.clone());
            // On disk as launching before it runs, or it does not run: a restart must not start it a second time.
            if !self.load.save(&mut state) {
                self.load.stored(&mut state).launching.pop();
                self.load.stored(&mut state).queue.insert(index, order);
                waits.extend(state.waits.iter().skip(index).cloned());
                break;
            }
            let reservation = state.reserve(order.points);
            tokio::spawn(self.clone().start_queued(order, reservation));
        }
        state.waits = waits;
    }

    /// Launches a start the queue held, forgets it, and tells Otto what became of it.
    async fn start_queued(self: Arc<Self>, order: Order, reservation: u64) {
        let launched = self.clone().launch_order(order.clone(), reservation).await;
        {
            let mut state = self.load.state.lock().await;
            self.load.stored(&mut state).launching.retain(|launching| launching.id != order.id);
            self.load.save(&mut state);
        }
        self.say_started(order, launched).await;
    }

    /// The queued starts a stopped daemon was launching: not run again — whether their window opened is not known — and
    /// told to Otto.
    pub(super) async fn drop_interrupted(&self) {
        let interrupted = {
            let mut state = self.load.state.lock().await;
            let interrupted = std::mem::take(&mut self.load.stored(&mut state).launching);
            if !interrupted.is_empty() {
                self.load.save(&mut state);
            }
            interrupted
        };
        for order in interrupted {
            log!("load: the start {} in {} was cut short by a restart; not started again", order.id, order.project);
            let text = format!(
                "The queued worker for {} on {} may not have started: the daemon stopped while starting it, and does not \
                 start it again. Look at `worker_list`; if it is not there, start it with `worker_start`.",
                order.project,
                self.mac.name()
            );
            self.notice(order.task_id, text, Kind::Stuck).await;
        }
    }

    /// Tells Otto what became of a start the queue held.
    async fn say_started(self: Arc<Self>, order: Order, launched: Result<Launching>) {
        let what = format!("The queued worker for {} on {}", order.project, self.mac.name());
        if launched.is_ok()
            && let Some(task) = &order.task_id
            && self.tasks.get(task).await.is_some()
            && let Err(error) = self.update_task(task, |task| task.state = TaskState::Running).await
        {
            log!("load: {task}: {error:#}");
        }
        let launched = match launched {
            Ok(launching) => launching.launched().await,
            Err(error) => Err(error),
        };
        let (text, kind) = match launched {
            Ok(launched) => match launched.session {
                Some(session) => (format!("{what} started: session {session}."), Kind::Started),
                // Held at a start-up menu: its watch has told Otto.
                None => return,
            },
            Err(error) => (format!("{what} could not start: {error:#}"), Kind::Stuck),
        };
        self.notice(order.task_id.clone(), text, kind).await;
    }

    /// One event for each threshold crossed since the last look: the accounts' on Otto's computer, which hears of every
    /// account, the memory's on each.
    pub(super) async fn tell_thresholds(&self) -> Vec<String> {
        let gates = settings::settings().load;
        let mut crossed: Vec<(String, String)> = Vec::new();
        let mut back: Vec<String> = Vec::new();
        let mut look = |key: String, over: bool, under: bool, text: String| {
            if over {
                crossed.push((key, text));
            } else if under {
                back.push(key);
            }
        };
        if self.assistant.is_here() {
            let mut seen = BTreeSet::new();
            for (alias, directory) in self.host.accounts().unwrap_or_default() {
                let account = crate::accounts::account_id(&alias, &directory);
                if !seen.insert(account.clone()) {
                    continue;
                }
                let used = self.used_of(&account);
                let gate = |name: &str, used: i64, limit: i64, window: &str, then: String| {
                    (format!("{name}:{account}"), used > limit, used <= limit, format!("{alias} is past {limit}% of its {window} ({used}%): {then}"))
                };
                for (key, over, under, text) in [
                    gate("fiveHour", used.five_hour, gates.five_hour_stops, "5-hour limit", "your starts on it queue until it resets.".to_owned()),
                    gate("week", used.week, gates.weekly_halves, "weekly limit", format!("the budget for it is {} points now.", gates.budget / 2)),
                    gate("weekStop", used.week, gates.weekly_stops, "weekly limit", "only what the owner asks for starts on it.".to_owned()),
                ] {
                    look(key, over, under, text);
                }
            }
        }
        if let Some(memory) = self.memory().await {
            let text = format!(
                "{} has {}% of its memory free, under {}%: heavy starts queue.",
                self.mac.name(),
                memory.free_pct,
                gates.free_memory
            );
            let (over, under) = (memory.free_pct < gates.free_memory, memory.free_pct >= gates.free_memory + MEMORY_BACK);
            look("memory".to_owned(), over, under, text);
        }
        let new: Vec<String> = {
            let mut state = self.load.state.lock().await;
            let told = &mut self.load.stored(&mut state).told;
            let mut changed = false;
            for key in back {
                changed |= told.remove(&key);
            }
            let new: Vec<String> = crossed.into_iter().filter(|(key, _)| told.insert(key.clone())).map(|(_, text)| text).collect();
            if changed || !new.is_empty() {
                self.load.save(&mut state);
            }
            new
        };
        for text in &new {
            self.notice(None, format!("Load: {text}"), Kind::Tell).await;
        }
        new
    }

    /// `/load/{macId}` as it stands now.
    pub(super) async fn load_node(&self) -> Load {
        let gates = settings::settings().load;
        let (memory, disk) = tokio::join!(self.memory(), system::disk_now());
        let slot = self.resources().await.build;
        let usual = self.used_of(&self.account_of(&self.usual_alias()));
        let mut state = self.load.state.lock().await;
        let (holders, used) = self.held_now(&mut state).await;
        let orders = self.load.stored(&mut state).queue.clone();
        let waits = state.waits.clone();
        drop(state);
        let repos = if orders.is_empty() { Vec::new() } else { self.host.repos() };
        let mut queue = Vec::new();
        for (index, order) in orders.iter().enumerate() {
            // A local Otto's task is named by no title off this Mac: its project stands for it.
            let task = match &order.task_id {
                Some(task) if !self.assistant.is_local() => self.tasks.get(task).await,
                _ => None,
            };
            // An order an older daemon queued may name a parent in another repo, which the worker will not have.
            let parent = match &order.parent {
                Some(parent) if !self.sessions.in_other_repo(parent, &order.cwd).await => {
                    self.sessions.get(parent).await.and_then(|known| known.live.shown_name().map(str::to_owned))
                }
                _ => None,
            };
            let repo = repos.iter().filter(|repo| expand(&order.cwd).starts_with(&repo.folder));
            let repo = repo.max_by_key(|repo| repo.folder.components().count()).map(|repo| repo.name.clone());
            let wait = waits.get(index);
            queue.push(QueuedStart {
                name: task.map_or_else(|| order.project.clone(), |task| task.title),
                model: Some(order.model.clone().unwrap_or_else(|| MODEL.to_owned())),
                repo: Some(repo.unwrap_or_else(|| order.project.clone())),
                for_agent: parent,
                wait: wait.map(|(wait, _)| *wait),
                at: wait.and_then(|(_, at)| *at),
            });
        }
        Load {
            budget: Some(budget(&gates, usual)),
            used: Some(used),
            holders,
            queue,
            memory,
            disk,
            cpu: self.load.cpu.lock().ok().and_then(|cpu| *cpu),
            slot,
            builds: self.load.builds(),
            updated_at: Some(now_ms()),
        }
    }

    /// Writes `/load/{macId}` when it differs from what was last written.
    pub(super) async fn publish_load(&self) {
        let node = self.load_node().await;
        let mut written = self.load.written.lock().await;
        if written.as_ref().is_some_and(|written| same(written, &node)) {
            return;
        }
        *written = Some(node.clone());
        if let Err(error) = self.store("load", Some(&self.mac.id), &self.mac.id, &format!("load/{}", self.mac.id), Some(&node)).await {
            log!("load: {error:#}");
            *written = None;
        }
    }

    /// Looks at the processors each tick, away from the queue: a look takes a second.
    async fn look_at_cpu(&self) {
        loop {
            let now = system::cpu_now().await;
            if let Ok(mut cpu) = self.load.cpu.lock() {
                *cpu = now.map(|now| cpu.map_or(now, |before| (before + now).div_ceil(2)));
            }
            tokio::time::sleep(TICK).await;
        }
    }

    async fn keep_load(self: &Arc<Self>) {
        loop {
            self.sessions.expire_loads().await;
            self.pump().await;
            self.tell_thresholds().await;
            self.publish_load().await;
            tokio::select! {
                () = self.load.changed.notified() => {}
                () = self.sessions.loads.notified() => {}
                () = tokio::time::sleep(TICK) => {}
            }
            // A burst of tool calls is one look.
            tokio::time::sleep(Duration::from_millis(200)).await;
        }
    }
}

/// Whether `new` says nothing `written` did not: the time and the small moves of the memory, the disk and the
/// processors aside.
fn same(written: &Load, new: &Load) -> bool {
    let memory = match (&written.memory, &new.memory) {
        (Some(a), Some(b)) => {
            a.pressure == b.pressure && a.free_pct.abs_diff(b.free_pct) < MEMORY_STEP && (a.swap_gb - b.swap_gb).abs() < 0.5
        }
        (a, b) => a == b,
    };
    let disk = match (&written.disk, &new.disk) {
        (Some(a), Some(b)) => (a.used_gb - b.used_gb).abs() < DISK_STEP && a.total_gb == b.total_gb,
        (a, b) => a == b,
    };
    let cpu = match (written.cpu, new.cpu) {
        (Some(a), Some(b)) => a.abs_diff(b) < CPU_STEP,
        (a, b) => a == b,
    };
    let rest = |load: &Load| Load { memory: None, disk: None, cpu: None, updated_at: None, ..load.clone() };
    memory && disk && cpu && rest(written) == rest(new)
}

/// The memory's numbers from bytes: total and the share a program can still get.
pub(super) fn memory_of(total: u64, free_pct: u32, pressure: Pressure, swap: u64) -> Memory {
    let gb = |bytes: f64| (bytes / (1024.0 * 1024.0 * 1024.0) * 10.0).round() / 10.0;
    let free_pct = free_pct.min(100);
    Memory {
        used_gb: gb(total as f64 * f64::from(100 - free_pct) / 100.0),
        total_gb: gb(total as f64),
        free_pct,
        pressure,
        swap_gb: gb(swap as f64),
    }
}

/// Keeps the queue moving, tells the thresholds and writes `/load`: at once when an agent's load changed, else each
/// tick.
pub async fn keep(daemon: Arc<Daemon>) {
    // An error would mean the sender is gone, and the daemon holds it.
    let _ = daemon.load.restored.subscribe().wait_for(|restored| *restored).await;
    // Before the first `pump`, which is the only one that adds to them.
    if !daemon.load.cut_short.load(Ordering::Relaxed) {
        daemon.drop_interrupted().await;
        daemon.load.cut_short.store(true, Ordering::Relaxed);
    }
    tokio::join!(daemon.look_at_cpu(), daemon.keep_load());
}

#[cfg(test)]
#[path = "load_tests.rs"]
mod tests;
