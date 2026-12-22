//! Starting a worker: a Claude Code session in a tmux window, which the daemon knows of only once its first hook
//! (`SessionStart`) reports it. Before that, Claude Code may hold it at a start-up menu nobody sees. The two known
//! ones are kept from showing — the workspace's trust and the project's own MCP servers; anything else is watched for:
//! a worker that has not reported in `START_WAIT` is shown to Otto with its screen, as an event, and Otto answers it
//! with `worker_keys`. Once it reports, Otto is told its session.
//!
//! The project's MCP servers: Claude Code (2.1.326) asks about each server of a `.mcp.json` nobody has decided on —
//! the decisions are `enabledMcpjsonServers`, `disabledMcpjsonServers` and `enableAllProjectMcpServers`, kept in the
//! project's `.claude/settings.local.json` — before any hook runs; and a new worktree has no such file, it is not in
//! git. A worker gets the decisions as `--settings` instead: the servers the owner approved in the repo or the brief
//! names (`projectMcp`) on, the owner's rejections and every server nobody chose off. So a repo's server never runs
//! in a worker unasked. `--strict-mcp-config` would skip the menu too, but also the owner's own servers (Otto's
//! `notify` among them); `enableAllProjectMcpServers` would run every server a repo declares.

use super::super::Daemon;
use super::super::agent::run_limited;
use super::super::relay::Manager;
use super::super::switch::quoted;
use super::triage::Kind;
use crate::log::{log, now_ms};
use crate::protocol::PermissionMode;
use crate::tmux::Pane;
use anyhow::{Context, Result, bail};
use serde_json::{Value, json};
use std::collections::{BTreeSet, HashMap};
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::{Mutex, oneshot};

/// How long a start waits for the session to report itself before Otto is shown its screen; `OTTO_START_WAIT`, in
/// seconds, replaces it, for the tests.
const START_WAIT: Duration = Duration::from_secs(45);
/// How long `git worktree add` may take: the checkout, its hooks and filters.
const WORKTREE_LIMIT: Duration = Duration::from_secs(60);
/// How long Claude Code may take to show in its window at all.
const PROGRAM_WAIT: Duration = Duration::from_secs(15);
/// A worker still not reported this long after its start: Otto is shown it again.
const REMIND_AFTER: Duration = Duration::from_secs(10 * 60);
/// How long a worker not reported is watched at all.
const WATCH_FOR: Duration = Duration::from_secs(60 * 60);
const WATCH_POLL: Duration = Duration::from_secs(2);
/// Seen at its shell this many looks in a row, its Claude Code has exited: one look may catch it between programs.
const GONE_LOOKS: u32 = 2;
/// The screen's lines an event carries, at most.
const SCREEN_LINES: usize = 25;
/// The tmux session workers' windows open in.
pub const WORKERS_SESSION: &str = "Otto workers";
/// A worker's lead session plans and writes the code; what it hands to subagents (exploring, mechanical edits, test
/// runs) runs on the cheaper model — unless the task's `model` says one model throughout. Forced: without
/// `CLAUDE_CODE_SUBAGENT_MODEL_FORCE` the built-in Explore and Plan agents (`model: inherit`) run on the lead's model,
/// and an Agent call's `model` wins (Claude Code 2.1.329, checked 2026-11-20).
const LEAD_MODEL: &str = "opus";
const SUBAGENT_MODEL: &str = "sonnet";

/// What to start: from Otto's `worker_start`, or a relay from Otto's Mac.
pub struct Start<'a> {
    /// The task of Otto's it works for: its `OTTO_TASK`, and its brief gets the report. `None` for an agent the owner
    /// opens.
    pub task_id: Option<&'a str>,
    pub alias: &'a str,
    pub cwd: &'a str,
    pub prompt: &'a str,
    /// A branch: the worker gets its own worktree of `cwd` on it.
    pub worktree: Option<&'a str>,
    /// The task's project, as Otto is told of the worker.
    pub project: &'a str,
    /// The project's MCP servers the brief asks for.
    pub project_mcp: &'a [String],
    /// One model for the lead and its subagents alike (`worker_start`'s `model`, the hub's `worker-model:`); else
    /// `LEAD_MODEL` leads and `SUBAGENT_MODEL` helps.
    pub model: Option<&'a str>,
    /// The brief asks for workflows (multi-agent orchestration); off otherwise.
    pub workflows: bool,
    /// The `sessionId` of the agent that starts it: the worker's `/live` names it as its parent.
    pub parent: Option<&'a str>,
    /// The model that leads when `model` names none for all of it: `agentStart`'s; else `LEAD_MODEL`.
    pub lead: Option<&'a str>,
    /// The owner's `--permission-mode`, from `agentStart`; `None` passes none: Claude Code's own default. Otto's
    /// `worker_start` has no way to name one.
    pub permission_mode: Option<PermissionMode>,
    /// `/events` says this once its session reports.
    pub ready: Option<String>,
    /// The load's reservation that holds its points: told its pane once that is open.
    pub reservation: Option<u64>,
}

/// The shell line that starts a worker: its task, its alias, its models, workflows off unless asked, the project's
/// MCP servers decided, and the brief — with the report its turns end with (`report::SNIPPET`), unless it has it.
fn worker_line(start: &Start<'_>, claude: &str, config_dir: &Path, settings: Option<&Value>, session: Option<&str>) -> String {
    let (lead, helpers) = match start.model.map(str::trim).filter(|model| !model.is_empty()) {
        Some(model) => (model, model),
        None => {
            let lead = start.lead.unwrap_or(LEAD_MODEL);
            // Subagents never run on a costlier model than the lead.
            (lead, if lead == "haiku" { lead } else { SUBAGENT_MODEL })
        }
    };
    // Whose it is: a worker's task, else an app's; and the agent it works for, only as given. What is set empty is
    // not taken from the tmux server's own environment.
    let whose = match start.task_id {
        Some(task) => format!("OTTO_TASK={}", quoted(task)),
        None => "OTTO_ORIGIN=app OTTO_TASK=".to_owned(),
    };
    let parent = start.parent.map(quoted).unwrap_or_default();
    let (account, claude) = crate::accounts::shell(config_dir, claude);
    let mut line = format!(
        "{whose} OTTO_PARENT={parent} {account}CLAUDE_CODE_SUBAGENT_MODEL={} CLAUDE_CODE_SUBAGENT_MODEL_FORCE=1",
        quoted(helpers)
    );
    if !start.workflows {
        line.push_str(" CLAUDE_CODE_DISABLE_WORKFLOWS=1");
    }
    line.push_str(&format!(" {claude} --model {}", quoted(lead)));
    if let Some(mode) = start.permission_mode {
        line.push_str(&format!(" --permission-mode {}", mode.name()));
    }
    if let Some(session) = session {
        line.push_str(&format!(" --session-id {session}"));
    }
    if let Some(settings) = settings {
        line.push_str(&format!(" --settings {}", quoted(&settings.to_string())));
    }
    let prompt = if start.task_id.is_none() || start.prompt.contains("REPORT\nstate:") {
        start.prompt.to_owned()
    } else {
        format!("{}\n\n{}", start.prompt.trim_end(), super::report::SNIPPET)
    };
    if !prompt.trim().is_empty() {
        // A message that starts with `-` is a message still, not one of Claude Code's options.
        let end = if prompt.starts_with('-') { " --" } else { "" };
        line.push_str(&format!("{end} {}", quoted(&prompt)));
    }
    line
}

/// A worker launched: its pane, its session once that reported, and the project's MCP servers it runs with and
/// without.
pub struct Launched {
    pub pane: String,
    pub session: Option<String>,
    pub mcp: McpChoice,
}

/// A worker just started, its session not heard of yet.
pub(crate) struct Launching {
    pane: String,
    mcp: McpChoice,
    learned: oneshot::Receiver<First>,
}

impl Launching {
    #[cfg(test)]
    pub(crate) fn pane(&self) -> &str {
        &self.pane
    }

    /// Waits until the session reports itself, or `START_WAIT`.
    pub(crate) async fn launched(self) -> Result<Launched> {
        let Launching { pane, mcp, learned } = self;
        match learned.await.context("the start's watch ended")? {
            First::Reported(session) => Ok(Launched { pane, session: Some(session), mcp }),
            First::Stuck => Ok(Launched { pane, session: None, mcp }),
            First::Exited(screen) => bail!("Claude Code exited before its session started; its last screen:\n{screen}"),
        }
    }
}

/// The workers launched on this Mac whose session has not reported yet, by pane: `worker_list` shows them, and
/// `worker_keys` and `worker_peek` reach them by pane.
#[derive(Default)]
pub struct Launches {
    panes: Mutex<HashMap<String, Launch>>,
}

#[derive(Debug, Clone)]
pub struct Launch {
    pub pane: Pane,
    /// The id a task's worker was started with.
    pub session_id: Option<String>,
    pub task_id: Option<String>,
    /// The folder it works in.
    pub folder: PathBuf,
    /// `/events` says this once its session reports.
    pub ready: Option<String>,
    pub project: String,
    pub alias: String,
    pub started_at: i64,
}

impl Launches {
    pub async fn get(&self, pane_id: &str) -> Option<Launch> {
        self.panes.lock().await.get(pane_id).cloned()
    }

    pub async fn all(&self) -> Vec<Launch> {
        let mut all: Vec<Launch> = self.panes.lock().await.values().cloned().collect();
        all.sort_by_key(|launch| launch.started_at);
        all
    }

    async fn add(&self, launch: Launch) {
        self.panes.lock().await.insert(launch.pane.id.clone(), launch);
    }

    async fn remove(&self, pane_id: &str) {
        self.panes.lock().await.remove(pane_id);
    }
}

/// The project's MCP servers a worker runs with (`on`) and without (`off`).
#[derive(Debug, Default, PartialEq, Eq)]
pub struct McpChoice {
    pub on: Vec<String>,
    pub off: Vec<String>,
}

impl McpChoice {
    /// What `--settings` gets; `None` for a project with no servers.
    pub(crate) fn settings(&self) -> Option<Value> {
        let mut settings = serde_json::Map::new();
        if !self.on.is_empty() {
            settings.insert("enabledMcpjsonServers".to_owned(), json!(self.on));
        }
        if !self.off.is_empty() {
            settings.insert("disabledMcpjsonServers".to_owned(), json!(self.off));
        }
        (!settings.is_empty()).then_some(Value::Object(settings))
    }
}

/// Each server is on when the brief asks for it or a settings file approves it — unless one rejects it; every other
/// one is off. A brief that names a server the project has not fails.
fn mcp_choice(servers: &BTreeSet<String>, settings: &[Value], asked: &[String]) -> Result<McpChoice> {
    if let Some(unknown) = asked.iter().find(|name| !servers.contains(*name)) {
        let known: Vec<&str> = servers.iter().map(String::as_str).collect();
        bail!("no MCP server {unknown} in the project's .mcp.json (it has: {})", if known.is_empty() { "none".to_owned() } else { known.join(", ") });
    }
    let listed = |name: &str, key: &str| {
        settings.iter().any(|file| file[key].as_array().is_some_and(|names| names.iter().any(|listed| listed.as_str() == Some(name))))
    };
    let all_approved = settings.iter().any(|file| file["enableAllProjectMcpServers"] == json!(true));
    let mut choice = McpChoice::default();
    for name in servers {
        let approved = asked.contains(name) || all_approved || listed(name, "enabledMcpjsonServers");
        if approved && !listed(name, "disabledMcpjsonServers") {
            choice.on.push(name.clone());
        } else {
            choice.off.push(name.clone());
        }
    }
    Ok(choice)
}

/// For a session the phone starts in `folder` under the alias at `config_dir`: the project's MCP servers the owner
/// approved on, every other off — as a worker's, with no brief to ask for one.
pub(crate) fn mcp_for(config_dir: &Path, folder: &Path) -> McpChoice {
    mcp_choice(&project_servers(folder), &mcp_settings_files(config_dir, &[folder]), &[]).unwrap_or_default()
}

/// The servers of the `.mcp.json` in `folder` and each folder above it.
fn project_servers(folder: &Path) -> BTreeSet<String> {
    folder
        .ancestors()
        .filter_map(|directory| std::fs::read(directory.join(".mcp.json")).ok())
        .filter_map(|bytes| serde_json::from_slice::<Value>(&bytes).ok())
        .flat_map(|config| config["mcpServers"].as_object().map(|servers| servers.keys().cloned().collect::<Vec<_>>()).unwrap_or_default())
        .collect()
}

/// The settings a decision on the project's MCP servers may be kept in: the alias's own, and the project's — in the
/// worker's folder and in the repo a new worktree was made from, whose local settings the worktree lacks.
fn mcp_settings_files(config_dir: &Path, folders: &[&Path]) -> Vec<Value> {
    let mut files = vec![config_dir.join("settings.json")];
    for folder in folders {
        files.push(folder.join(".claude/settings.json"));
        files.push(folder.join(".claude/settings.local.json"));
    }
    files
        .iter()
        .filter_map(|file| std::fs::read(file).ok())
        .filter_map(|bytes| serde_json::from_slice(&bytes).ok())
        .collect()
}

/// One look at a worker not reported yet: what to do now.
#[derive(Debug, PartialEq, Eq)]
enum Step {
    Wait,
    Reported(String),
    /// Not reported in `START_WAIT`: Otto is shown its screen.
    Stuck,
    /// Still not reported after `REMIND_AFTER`: shown again.
    Remind,
    /// Its Claude Code exited before it reported.
    Exited,
    /// Watched long enough.
    GiveUp,
}

/// What Otto was told of the worker so far.
#[derive(Debug, Default)]
struct Told {
    stuck: bool,
    reminded: bool,
}

fn step(elapsed: Duration, session: Option<String>, running: bool, told: &Told, start_wait: Duration) -> Step {
    if let Some(session) = session {
        return Step::Reported(session);
    }
    if !running {
        return Step::Exited;
    }
    if elapsed >= WATCH_FOR {
        return Step::GiveUp;
    }
    if !told.stuck && elapsed >= start_wait {
        return Step::Stuck;
    }
    if told.stuck && !told.reminded && elapsed >= REMIND_AFTER {
        return Step::Remind;
    }
    Step::Wait
}

fn start_wait() -> Duration {
    std::env::var("OTTO_START_WAIT").ok().and_then(|seconds| seconds.parse().ok()).map(Duration::from_secs).unwrap_or(START_WAIT)
}

/// What the start learns first.
pub(crate) enum First {
    Reported(String),
    Stuck,
    Exited(String),
}

impl Daemon {
    /// A Claude Code session for the task, in a new tmux window: under its alias, in `cwd` — or in a new worktree of
    /// it — with the prompt as its first message. Its session is not waited for here: [`Launching::launched`] does,
    /// until it reports itself or `START_WAIT`; a session that did not is watched on, and Otto hears of it as events.
    pub(crate) async fn launch_worker(self: &Arc<Self>, mut start: Start<'_>) -> Result<Launching> {
        let (_, directory) = self.host.accounts()?
            .into_iter()
            .find(|(name, _)| name == start.alias)
            .with_context(|| format!("no alias {} on this Mac", start.alias))?;
        let origin = super::super::expand(start.cwd);
        if !origin.is_dir() {
            bail!("no folder {}", start.cwd);
        }
        // An agent in another repo is never a child: the worker stands alone in its own project.
        if let Some(parent) = start.parent
            && self.sessions.in_other_repo(parent, start.cwd).await
        {
            log!("assistant: {parent} works in another repo than {}: its worker stands alone", start.cwd);
            start.parent = None;
        }
        let folder = match start.worktree {
            Some(branch) => {
                let (git, limit) = self.host.git.clone().unwrap_or_else(|| (PathBuf::from("git"), WORKTREE_LIMIT));
                add_worktree(&git, limit, &origin, branch).await?
            }
            None => origin.clone(),
        };
        let trusted = {
            let (directory, folder) = (directory.clone(), folder.clone());
            tokio::task::spawn_blocking(move || trust(&directory, &folder, &crate::accounts::home())).await?
        };
        if let Err(error) = trusted {
            log!("assistant: trusting {}: {error:#}", folder.display());
        }
        let folders: Vec<&Path> = if folder == origin { vec![&folder] } else { vec![&folder, &origin] };
        let mcp = mcp_choice(&project_servers(&folder), &mcp_settings_files(&directory, &folders), start.project_mcp)?;
        let socket = self.tmux_server().await.context("no tmux server runs, and none would start")?;
        let pane = Pane::open_in(&socket, &folder.display().to_string(), Some(WORKERS_SESSION)).await?;
        if let Some(reservation) = start.reservation {
            self.load.reserved_pane(reservation, &pane.id).await;
        }
        self.sessions.release_pane(&pane).await;
        self.sessions.starting_in(&pane, start.permission_mode).await;
        // A task's worker is given its session's id, so it is the task's before any hook of its own.
        let session = start.task_id.map(|_| new_session_id());
        let line = worker_line(&start, &self.host.claude(), &directory, mcp.settings().as_ref(), session.as_deref());
        if !pane.run_at_shell(&line).await? {
            bail!("the new window is not at its shell");
        }
        log!(
            "assistant: a worker for {} as {} in {}, pane {}{}",
            start.task_id.unwrap_or("the owner"),
            start.alias,
            folder.display(),
            pane.id,
            if mcp.off.is_empty() { String::new() } else { format!(", without the project's MCP servers {}", mcp.off.join(", ")) }
        );
        if !pane.starts_program(PROGRAM_WAIT).await {
            let screen = pane.peek().await.unwrap_or_default();
            bail!("Claude Code did not start in its window {}; its screen:\n{}", pane.id, compact(&screen));
        }
        if let (Some(task), Some(session)) = (start.task_id, &session) {
            self.worker_launched(task, session, start.project, start.alias).await;
        }
        let launch = Launch {
            pane: pane.clone(),
            session_id: session,
            task_id: start.task_id.map(str::to_owned),
            folder,
            ready: start.ready,
            project: start.project.to_owned(),
            alias: start.alias.to_owned(),
            started_at: now_ms(),
        };
        self.launches.add(launch.clone()).await;
        let (first, learned) = oneshot::channel();
        tokio::spawn(self.clone().watch_launch(launch, first));
        Ok(Launching { pane: pane.id, mcp, learned })
    }

    /// Looks at a launched worker until it reports, exits or is watched long enough: its start learns the first of
    /// these, Otto the rest.
    async fn watch_launch(self: Arc<Self>, launch: Launch, first: oneshot::Sender<First>) {
        let started = tokio::time::Instant::now();
        let wait = start_wait();
        let mut first = Some(first);
        let mut told = Told::default();
        let mut gone = 0;
        // Whether the Otto that hears of it runs here, and so reaches the pane.
        let here = matches!(self.manager_of(launch.task_id.as_deref()).await, Ok(Manager::Here));
        let on = if here { String::new() } else { format!(" on {}", self.mac.name()) };
        let kind = if launch.task_id.is_some() { "Worker for" } else { "The agent the owner opened in" };
        let what = format!("{kind} {} (pane {}{on}, as {})", launch.project, launch.pane.id, launch.alias);
        loop {
            let session = self.sessions.in_pane(&launch.pane).await;
            gone = if launch.pane.program().await.is_some() { 0 } else { gone + 1 };
            match step(started.elapsed(), session, gone < GONE_LOOKS, &told, wait) {
                Step::Wait => tokio::time::sleep(WATCH_POLL).await,
                Step::Reported(session) => {
                    self.started_with(&launch.pane.id, &session).await;
                    self.launches.remove(&launch.pane.id).await;
                    if let Some(text) = &launch.ready {
                        self.say_ready(text, &session).await;
                    }
                    match first.take() {
                        Some(first) => {
                            let _ = first.send(First::Reported(session));
                        }
                        None => {
                            let text = format!("{what} has started now: session {session}.");
                            self.notice(launch.task_id.clone(), text, Kind::Started).await;
                        }
                    }
                    return;
                }
                Step::Stuck => {
                    told.stuck = true;
                    let screen = compact(&launch.pane.peek().await.unwrap_or_default());
                    let answer = if here {
                        format!(
                            "Answer it with `worker_keys` (`pane`: \"{}\"; `worker_peek` shows it again). Another event \
                             names the session once it reports.",
                            launch.pane.id
                        )
                    } else {
                        format!("It runs on {}, where your tools do not reach: ask the owner to answer it there.", self.mac.name())
                    };
                    let text = format!(
                        "{what} has not started: its Claude Code sent no SessionStart in {} s — something holds it at \
                         start, likely a menu. Its screen:\n\n```\n{screen}\n```\n\n{answer}",
                        wait.as_secs()
                    );
                    self.notice(launch.task_id.clone(), text, Kind::Stuck).await;
                    if let Some(first) = first.take() {
                        let _ = first.send(First::Stuck);
                    }
                }
                Step::Remind => {
                    told.reminded = true;
                    let screen = compact(&launch.pane.peek().await.unwrap_or_default());
                    let minutes = started.elapsed().as_secs() / 60;
                    let text = format!("{what} has still not started, {minutes} min after its start. Its screen:\n\n```\n{screen}\n```");
                    self.notice(launch.task_id.clone(), text, Kind::Stuck).await;
                }
                Step::Exited => {
                    self.launches.remove(&launch.pane.id).await;
                    if let (Some(task), Some(session)) = (&launch.task_id, &launch.session_id) {
                        self.worker_never_started(task, session, &launch.project, &launch.alias).await;
                    }
                    let screen = compact(&launch.pane.peek().await.unwrap_or_default());
                    match first.take() {
                        Some(first) => {
                            let _ = first.send(First::Exited(screen));
                        }
                        None => {
                            let text = format!("{what} exited before its session started. Its last screen:\n\n```\n{screen}\n```");
                            self.notice(launch.task_id.clone(), text, Kind::Stuck).await;
                        }
                    }
                    return;
                }
                Step::GiveUp => {
                    self.launches.remove(&launch.pane.id).await;
                    log!("assistant: the worker in {} never reported; no longer watched", launch.pane.id);
                    return;
                }
            }
        }
    }
}

/// A screen as an event shows it: no blank lines, its last lines only.
fn compact(screen: &str) -> String {
    let lines: Vec<&str> = screen.lines().map(str::trim_end).filter(|line| !line.trim().is_empty()).collect();
    lines[lines.len().saturating_sub(SCREEN_LINES)..].join("\n")
}

/// A new worktree of the repo at `folder`, beside it in `<repo>.worktrees/<branch>`, on a new branch. `git` may take
/// `limit`; one stopped there leaves nothing behind, so the same start can be asked for again.
pub(crate) async fn add_worktree(git: &Path, limit: Duration, folder: &Path, branch: &str) -> Result<PathBuf> {
    if branch.contains("..") || branch.starts_with('-') {
        bail!("not a branch name: {branch}");
    }
    let name = folder.file_name().context("a folder with no name")?.to_string_lossy().into_owned();
    let target = folder.with_file_name(format!("{name}.worktrees")).join(branch.replace('/', "-"));
    // One start at a time makes a worktree: a second waits, and finds it whole or gone.
    let one = {
        static MAKING: std::sync::LazyLock<std::sync::Mutex<HashMap<PathBuf, Arc<Mutex<()>>>>> = std::sync::LazyLock::new(Default::default);
        MAKING.lock().unwrap_or_else(std::sync::PoisonError::into_inner).entry(target.clone()).or_default().clone()
    };
    let _one = one.lock().await;
    if target.is_dir() {
        return Ok(target);
    }
    let command = |arguments: &[&str]| {
        let mut command = tokio::process::Command::new(git);
        command.arg("-C").arg(folder).args(arguments).env("GIT_TERMINAL_PROMPT", "0");
        command
    };
    // Whether the branch is new: only one this start makes is deleted again.
    let reference = format!("refs/heads/{branch}");
    let found = run_limited(command(&["rev-parse", "--verify", "--quiet", &reference]), limit, "git rev-parse").await?;
    let new_branch = found.status.code() == Some(1);
    let mut add = command(&["worktree", "add", "-b", branch]);
    add.arg(&target);
    let output = match run_limited(add, limit, "git worktree add").await {
        Ok(output) => output,
        Err(error) => {
            // Forced twice: a worktree cut short is still locked as `initializing`.
            let mut remove = command(&["worktree", "remove", "--force", "--force"]);
            remove.arg(&target);
            let _ = run_limited(remove, limit, "git worktree remove").await;
            let _ = tokio::fs::remove_dir_all(&target).await;
            let _ = run_limited(command(&["worktree", "prune"]), limit, "git worktree prune").await;
            if new_branch {
                let _ = run_limited(command(&["branch", "-D", branch]), limit, "git branch -D").await;
            }
            return Err(error);
        }
    };
    if !output.status.success() {
        bail!("git worktree add: {}", String::from_utf8_lossy(&output.stderr).trim());
    }
    give_local_setup(folder, &target, limit).await;
    Ok(target)
}

/// A new worktree gets what the checkout keeps out of git for its agents — instructions, local skills and rules, local
/// settings, the project's own ignored files — and links to the folders the registry names (`worktree.rs`). One that fails or hangs is logged, and the worker starts without it.
async fn give_local_setup(folder: &Path, target: &Path, limit: Duration) {
    let (checkout, tree) = (folder.to_path_buf(), target.to_path_buf());
    let copying = tokio::task::spawn_blocking(move || {
        let top = crate::worktree::Place::of(&checkout).map_or(checkout, |place| place.top);
        let rules = crate::worktree::Rules::of(&top);
        crate::worktree::set_up(&top, &tree, &rules)
    });
    match tokio::time::timeout(limit, copying).await {
        Ok(Ok(Ok(given))) => {
            for (done, paths) in [("linked", &given.linked), ("copied", &given.copied)] {
                if !paths.is_empty() {
                    log!("assistant: {} got the checkout's local setup, {done}: {}", target.display(), paths.join(", "));
                }
            }
            for said in &given.said {
                log!("assistant: the local setup for {}: {said}", target.display());
            }
        }
        Ok(Ok(Err(error))) => log!("assistant: the local setup for {}: {error:#}", target.display()),
        Ok(Err(error)) => log!("assistant: the local setup for {}: {error}", target.display()),
        Err(_) => log!("assistant: the local setup for {} did not finish in {} s", target.display(), limit.as_secs()),
    }
}

/// A session id for Claude Code's `--session-id`: a random (version 4) UUID.
fn new_session_id() -> String {
    let mut bytes: [u8; 16] = rand::random();
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    let hex: String = bytes.iter().map(|byte| format!("{byte:02x}")).collect();
    format!("{}-{}-{}-{}-{}", &hex[..8], &hex[8..12], &hex[12..16], &hex[16..20], &hex[20..])
}

/// Marks `folder` trusted in the alias's `.claude.json`, so a worker Otto starts in a folder Claude Code has not seen
/// (a scratch folder, a new worktree) is not held by the workspace trust prompt — whose default answer exits. Claude
/// Code looks a folder up by its real path (its working directory has no links in it: `~/Vault` is
/// `~/Documents/Obsidian Vault` to it), so that path is marked too.
///
/// The home folder is never marked: a folder's trust holds for every folder under it outside a git repo, so Claude Code
/// keeps the home folder's for one session only — a worker there is held at the prompt, for Otto to answer.
///
/// The file is changed under Claude Code's own lock ([`ConfigLock`]): each of its sessions writes the file back often,
/// re-reading it under that lock first, so a change made outside the lock may be lost to one of them — it was, seen
/// with a few workers started together.
pub(super) fn trust(config_dir: &Path, folder: &Path, home: &Path) -> Result<()> {
    let mut keys = vec![folder.to_path_buf()];
    if let Ok(real) = std::fs::canonicalize(folder) {
        keys.push(real);
    }
    let real_home = std::fs::canonicalize(home).unwrap_or_else(|_| home.to_path_buf());
    if keys.iter().any(|key| key == home || *key == real_home) {
        log!("assistant: {} is the home folder, whose trust Claude Code keeps for one session; not marked", folder.display());
        return Ok(());
    }
    let path = crate::accounts::claude_json(config_dir);
    let keys: Vec<String> = keys.iter().map(|key| key.display().to_string()).collect();
    let mut tries = 0;
    loop {
        tries += 1;
        match trust_once(&path, &keys) {
            Ok(true) => return Ok(()),
            Ok(false) | Err(_) if tries < TRUST_TRIES => std::thread::sleep(TRUST_RECHECK),
            Ok(false) => bail!("a session kept writing {} over", path.display()),
            Err(error) => return Err(error),
        }
    }
}

/// How often trust is written before giving up, and how long after each write it is looked at again.
const TRUST_TRIES: u32 = 4;
const TRUST_RECHECK: Duration = Duration::from_millis(200);

/// One look under the lock: `true` once every key is trusted in the file; else marks them, for the next look to see.
/// A session saving the file outside the lock (Claude Code does when its lock is long taken) may still write it over.
fn trust_once(path: &Path, keys: &[String]) -> Result<bool> {
    let _lock = ConfigLock::take(path)?;
    let text = std::fs::read_to_string(path)?;
    let mut config: Value = serde_json::from_str(&text)?;
    let projects = config
        .as_object_mut()
        .context(".claude.json is not an object")?
        .entry("projects")
        .or_insert_with(|| json!({}))
        .as_object_mut()
        .context("projects is not an object")?;
    let mut changed = false;
    for key in keys {
        let project = projects.entry(key.clone()).or_insert_with(|| json!({}));
        if project["hasTrustDialogAccepted"] != json!(true) {
            project["hasTrustDialogAccepted"] = json!(true);
            changed = true;
        }
    }
    if !changed {
        return Ok(true);
    }
    // A name of its own: another writer of the file (an older daemon among them) must not take this one away.
    let mut name = path.as_os_str().to_owned();
    name.push(format!(".otto-{}-{}", std::process::id(), now_ms()));
    let temporary = PathBuf::from(name);
    std::fs::write(&temporary, serde_json::to_string_pretty(&config)?)?;
    if let Err(error) = std::fs::rename(&temporary, path) {
        let _ = std::fs::remove_file(&temporary);
        return Err(error.into());
    }
    Ok(false)
}

/// Claude Code's lock on its `.claude.json` (2.1.326; `proper-lockfile`'s): the directory `.claude.json.lock`, made to
/// take it and removed to let go. A holder renews its time every few seconds; one older than `LOCK_STALE` was left by a
/// process that died, and is taken over.
struct ConfigLock(PathBuf);

/// A lock not renewed this long is stale (`proper-lockfile`'s default, which Claude Code keeps).
const LOCK_STALE: Duration = Duration::from_secs(10);
/// How long to wait for a lock a live session holds; it holds it for a write.
const LOCK_WAIT: Duration = Duration::from_secs(5);

impl ConfigLock {
    fn take(config: &Path) -> Result<Self> {
        let mut name = config.as_os_str().to_owned();
        name.push(".lock");
        let lock = PathBuf::from(name);
        let waited = std::time::Instant::now();
        loop {
            match std::fs::create_dir(&lock) {
                Ok(()) => return Ok(Self(lock)),
                Err(error) if error.kind() == std::io::ErrorKind::AlreadyExists => {
                    let age = std::fs::metadata(&lock).and_then(|meta| meta.modified()).ok().and_then(|at| at.elapsed().ok());
                    if age.is_some_and(|age| age > LOCK_STALE) {
                        let _ = std::fs::remove_dir(&lock);
                        continue;
                    }
                    if waited.elapsed() > LOCK_WAIT {
                        bail!("{} is held for more than {} s", lock.display(), LOCK_WAIT.as_secs());
                    }
                    std::thread::sleep(Duration::from_millis(25));
                }
                Err(error) => return Err(error).with_context(|| format!("taking {}", lock.display())),
            }
        }
    }
}

impl Drop for ConfigLock {
    fn drop(&mut self) {
        let _ = std::fs::remove_dir(&self.0);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn start<'a>(prompt: &'a str, model: Option<&'a str>, workflows: bool) -> Start<'a> {
        Start { task_id: Some("t1"), alias: "personal", cwd: "~/p", prompt, worktree: None, project: "P", project_mcp: &[], model, workflows, parent: None, lead: None, permission_mode: None, ready: None, reservation: None }
    }

    #[test]
    fn a_permission_mode_is_a_flag_only_when_one_is_named() {
        let own = Start { task_id: None, ..start("Go.", None, false) };
        assert!(!worker_line(&own, "claude", Path::new("/h/c"), None, None).contains("--permission-mode"));
        for mode in PermissionMode::ALL {
            let line = worker_line(&Start { permission_mode: Some(mode), ..start("Go.", None, false) }, "claude", Path::new("/h/c"), None, None);
            assert!(line.contains(&format!(" --model 'opus' --permission-mode {} '", mode.name())), "{line}");
            assert_eq!(serde_json::to_value(mode).unwrap(), json!(mode.name()));
        }
        assert_eq!(PermissionMode::asked(Some("  ")).unwrap(), None);
        assert!(PermissionMode::asked(Some("default")).is_err());
        assert!(PermissionMode::asked(Some("plan; rm -rf ~")).is_err());
        assert_eq!(PermissionMode::reported("default"), Some(PermissionMode::Manual));
    }

    #[test]
    fn a_worker_leads_on_opus_with_sonnet_subagents_and_no_workflows() {
        let line = worker_line(&start("Fix the login.", None, false), "claude", Path::new("/h/.claude-personal"), None, None);
        assert!(line.starts_with("OTTO_TASK='t1' OTTO_PARENT= CLAUDE_CONFIG_DIR='/h/.claude-personal' CLAUDE_CODE_SUBAGENT_MODEL='sonnet' CLAUDE_CODE_SUBAGENT_MODEL_FORCE=1 CLAUDE_CODE_DISABLE_WORKFLOWS=1 "), "{line}");
        assert!(line.contains(" --model 'opus' "), "{line}");
        // The brief ends with the report its turns end with.
        assert!(line.contains("Fix the login.\n\nEnd every turn with this report"), "{line}");
        assert!(line.trim_end_matches('\'').ends_with("`failed`: it did not work."), "{line}");
    }

    #[test]
    fn a_project_of_one_model_and_a_brief_that_asks_for_workflows() {
        let settings = json!({ "disabledMcpjsonServers": ["db"] });
        let brief = "Port it.\n\nREPORT\nstate: done | working | blocked | question | failed";
        let line = worker_line(&start(brief,Some("opus"), true), "claude", Path::new("/h/c"), Some(&settings), None);
        assert!(line.contains("CLAUDE_CODE_SUBAGENT_MODEL='opus' CLAUDE_CODE_SUBAGENT_MODEL_FORCE=1 "), "{line}");
        assert!(!line.contains("DISABLE_WORKFLOWS"), "{line}");
        assert!(line.contains(" --model 'opus' --settings '{\"disabledMcpjsonServers\":[\"db\"]}' "), "{line}");
        // A brief that has the report already gets it once.
        assert_eq!(line.matches("REPORT\nstate:").count(), 1, "{line}");
    }

    #[test]
    fn a_worker_an_agent_started_names_its_parent() {
        let line = worker_line(&Start { parent: Some("s0"), ..start("Go.", None, false) }, "claude", Path::new("/h/c"), None, None);
        assert!(line.contains(" OTTO_PARENT='s0' "), "{line}");
        // None given, none is inherited.
        let alone = worker_line(&start("Go.", None, false), "claude", Path::new("/h/c"), None, None);
        assert!(alone.starts_with("OTTO_TASK='t1' OTTO_PARENT= ") && alone.matches("OTTO_PARENT").count() == 1, "{alone}");
    }

    #[test]
    fn an_owner_s_agent_has_no_task_or_report_and_its_helpers_cost_no_more_than_its_lead() {
        let own = Start { task_id: None, lead: Some("haiku"), ..start("-x is the flag", None, false) };
        let line = worker_line(&own, "claude", Path::new("/h/c"), None, None);
        assert!(line.starts_with("OTTO_ORIGIN=app OTTO_TASK= OTTO_PARENT= CLAUDE_CONFIG_DIR='/h/c' CLAUDE_CODE_SUBAGENT_MODEL='haiku' "), "{line}");
        assert!(line.ends_with(" --model 'haiku' -- '-x is the flag'"), "{line}");
    }

    fn names(names: &[&str]) -> Vec<String> {
        names.iter().map(|name| (*name).to_owned()).collect()
    }

    fn servers(names: &[&str]) -> BTreeSet<String> {
        names.iter().map(|name| (*name).to_owned()).collect()
    }

    #[test]
    fn a_project_server_nobody_chose_is_off() {
        let choice = mcp_choice(&servers(&["firebase"]), &[json!({})], &[]).unwrap();
        assert_eq!(choice, McpChoice { on: vec![], off: names(&["firebase"]) });
        assert_eq!(choice.settings(), Some(json!({ "disabledMcpjsonServers": ["firebase"] })));
    }

    #[test]
    fn the_brief_and_the_owner_s_approval_turn_a_server_on() {
        let local = json!({ "enabledMcpjsonServers": ["figma"] });
        let choice = mcp_choice(&servers(&["figma", "firebase", "sentry"]), &[local], &names(&["firebase"])).unwrap();
        assert_eq!(choice, McpChoice { on: names(&["figma", "firebase"]), off: names(&["sentry"]) });
        assert_eq!(
            choice.settings(),
            Some(json!({ "enabledMcpjsonServers": ["figma", "firebase"], "disabledMcpjsonServers": ["sentry"] }))
        );
    }

    #[test]
    fn the_owner_s_rejection_wins_over_the_brief() {
        let local = json!({ "disabledMcpjsonServers": ["firebase"], "enableAllProjectMcpServers": true });
        let choice = mcp_choice(&servers(&["firebase", "sentry"]), &[local], &names(&["firebase"])).unwrap();
        assert_eq!(choice, McpChoice { on: names(&["sentry"]), off: names(&["firebase"]) });
    }

    #[test]
    fn a_server_the_project_lacks_cannot_be_asked_for() {
        let error = mcp_choice(&servers(&["firebase"]), &[], &names(&["figma"])).unwrap_err();
        assert_eq!(error.to_string(), "no MCP server figma in the project's .mcp.json (it has: firebase)");
    }

    #[test]
    fn a_project_with_no_servers_gets_no_settings() {
        assert_eq!(mcp_choice(&servers(&[]), &[], &[]).unwrap().settings(), None);
    }

    #[test]
    fn the_servers_come_from_every_mcp_json_up_the_tree() {
        let root = std::env::temp_dir().join(format!("otto-start-{}", std::process::id()));
        let repo = root.join("repo");
        std::fs::create_dir_all(repo.join(".claude")).unwrap();
        std::fs::write(root.join(".mcp.json"), r#"{"mcpServers":{"above":{"command":"x"}}}"#).unwrap();
        std::fs::write(repo.join(".mcp.json"), r#"{"mcpServers":{"firebase":{"command":"npx"}}}"#).unwrap();
        std::fs::write(repo.join(".claude/settings.local.json"), r#"{"disabledMcpjsonServers":["firebase"]}"#).unwrap();
        assert_eq!(project_servers(&repo), servers(&["above", "firebase"]));
        let settings = mcp_settings_files(&root.join("no-alias"), &[&repo]);
        assert_eq!(settings, vec![json!({ "disabledMcpjsonServers": ["firebase"] })]);
        std::fs::remove_dir_all(&root).unwrap();
    }

    /// A scratch folder with an alias's `.claude.json` in it, removed when dropped.
    struct Scratch(PathBuf);

    impl Scratch {
        fn new(name: &str) -> Self {
            let root = std::env::temp_dir().join(format!("otto-{name}-{}", std::process::id()));
            let _ = std::fs::remove_dir_all(&root);
            std::fs::create_dir_all(root.join("real")).unwrap();
            std::fs::write(root.join(".claude.json"), r#"{"projects":{"/elsewhere":{"hasTrustDialogAccepted":false}}}"#).unwrap();
            Self(root)
        }

        fn trusted(&self) -> Value {
            let config: Value = serde_json::from_slice(&std::fs::read(self.0.join(".claude.json")).unwrap()).unwrap();
            config["projects"].clone()
        }
    }

    impl Drop for Scratch {
        fn drop(&mut self) {
            let _ = std::fs::remove_dir_all(&self.0);
        }
    }

    #[test]
    fn a_folder_is_trusted_by_its_path_and_its_real_path() {
        let scratch = Scratch::new("trust");
        let root = &scratch.0;
        std::os::unix::fs::symlink(root.join("real"), root.join("link")).unwrap();
        trust(root, &root.join("link"), Path::new("/nowhere")).unwrap();
        let projects = scratch.trusted();
        let real = std::fs::canonicalize(root.join("real")).unwrap().display().to_string();
        assert_eq!(projects[root.join("link").display().to_string()]["hasTrustDialogAccepted"], json!(true));
        assert_eq!(projects[&real]["hasTrustDialogAccepted"], json!(true));
        assert_eq!(projects["/elsewhere"]["hasTrustDialogAccepted"], json!(false));
        assert!(!root.join(".claude.json.lock").exists());
    }

    #[test]
    fn the_home_folder_is_never_trusted() {
        let scratch = Scratch::new("trust-home");
        let root = &scratch.0;
        trust(root, &root.join("real"), &root.join("real")).unwrap();
        assert_eq!(scratch.trusted().as_object().unwrap().len(), 1);
    }

    #[test]
    fn trust_waits_for_claude_code_s_lock_and_takes_over_a_stale_one() {
        let scratch = Scratch::new("trust-lock");
        let root = scratch.0.clone();
        let lock = root.join(".claude.json.lock");
        std::fs::create_dir(&lock).unwrap();
        // A session holds the lock and saves under it: trust waits, and then keeps what the session wrote.
        let session = std::thread::spawn({
            let root = root.clone();
            move || {
                std::thread::sleep(Duration::from_millis(300));
                std::fs::write(root.join(".claude.json"), r#"{"projects":{"/session":{"hasTrustDialogAccepted":true}}}"#).unwrap();
                std::fs::remove_dir(root.join(".claude.json.lock")).unwrap();
            }
        });
        trust(&root, &root.join("real"), Path::new("/nowhere")).unwrap();
        session.join().unwrap();
        let projects = scratch.trusted();
        assert_eq!(projects["/session"]["hasTrustDialogAccepted"], json!(true));
        assert_eq!(projects[root.join("real").display().to_string()]["hasTrustDialogAccepted"], json!(true));
        // A lock left by a process that died is taken over.
        std::fs::create_dir(&lock).unwrap();
        let old = std::time::SystemTime::now() - Duration::from_secs(60);
        std::fs::File::open(&lock).unwrap().set_modified(old).unwrap();
        std::fs::create_dir(root.join("other")).unwrap();
        trust(&root, &root.join("other"), Path::new("/nowhere")).unwrap();
        assert_eq!(scratch.trusted()[root.join("other").display().to_string()]["hasTrustDialogAccepted"], json!(true));
        assert!(!lock.exists());
    }

    #[test]
    fn workers_trusted_at_once_are_all_kept() {
        let scratch = Scratch::new("trust-many");
        let root = scratch.0.clone();
        let folders: Vec<PathBuf> = (0..12).map(|n| root.join(format!("w{n}"))).collect();
        let threads: Vec<_> = folders
            .iter()
            .map(|folder| {
                std::fs::create_dir(folder).unwrap();
                let (root, folder) = (root.clone(), folder.clone());
                std::thread::spawn(move || trust(&root, &folder, Path::new("/nowhere")))
            })
            .collect();
        for thread in threads {
            thread.join().unwrap().unwrap();
        }
        let projects = scratch.trusted();
        for folder in &folders {
            assert_eq!(projects[folder.display().to_string()]["hasTrustDialogAccepted"], json!(true), "{}", folder.display());
        }
    }

    const WAIT: Duration = Duration::from_secs(45);

    #[test]
    fn a_worker_is_waited_for_until_start_wait() {
        let told = Told::default();
        assert_eq!(step(Duration::from_secs(10), None, true, &told, WAIT), Step::Wait);
        assert_eq!(step(Duration::from_secs(10), Some("s1".to_owned()), true, &told, WAIT), Step::Reported("s1".to_owned()));
        assert_eq!(step(WAIT, None, true, &told, WAIT), Step::Stuck);
    }

    #[test]
    fn a_stuck_worker_is_shown_once_then_reminded_once() {
        let mut told = Told { stuck: true, reminded: false };
        assert_eq!(step(Duration::from_secs(60), None, true, &told, WAIT), Step::Wait);
        assert_eq!(step(REMIND_AFTER, None, true, &told, WAIT), Step::Remind);
        told.reminded = true;
        assert_eq!(step(REMIND_AFTER + Duration::from_secs(60), None, true, &told, WAIT), Step::Wait);
        assert_eq!(step(WATCH_FOR, None, true, &told, WAIT), Step::GiveUp);
        assert_eq!(step(WATCH_FOR, Some("late".to_owned()), true, &told, WAIT), Step::Reported("late".to_owned()));
    }

    #[test]
    fn a_worker_whose_claude_code_exited_is_not_waited_for() {
        assert_eq!(step(Duration::from_secs(3), None, false, &Told::default(), WAIT), Step::Exited);
    }

    #[test]
    fn an_event_shows_the_screen_without_its_blank_lines() {
        let screen = format!("top\n\n{}\n  ❯ Continue without using this MCP server\n\n", "x\n".repeat(30));
        let shown = compact(&screen);
        assert_eq!(shown.lines().count(), SCREEN_LINES);
        assert!(shown.ends_with("❯ Continue without using this MCP server"));
        assert!(!shown.contains("top"));
    }

    #[tokio::test]
    async fn a_worktree_add_cut_short_leaves_nothing_behind() {
        use crate::daemon::agent::tests::repo;
        assert_eq!(WORKTREE_LIMIT, Duration::from_secs(60));
        let directory = std::env::temp_dir().join(format!("otto-cut-worktree-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&directory);
        let work = directory.join("work");
        repo(&work);
        let hook = work.join(".git/hooks/post-checkout");
        std::fs::create_dir_all(hook.parent().unwrap()).unwrap();
        std::fs::write(&hook, "#!/bin/sh\nsleep 600\n").unwrap();
        std::fs::set_permissions(&hook, std::os::unix::fs::PermissionsExt::from_mode(0o755)).unwrap();
        let git = Path::new("git");
        let error = add_worktree(git, Duration::from_secs(3), &work, "feat/cut").await.unwrap_err();
        assert!(format!("{error:#}").contains("did not finish in 3 s"), "{error:#}");
        assert!(!directory.join("work.worktrees/feat-cut").exists());
        // Asked again, it is made whole: neither the branch nor the worktree is in the way.
        std::fs::remove_file(&hook).unwrap();
        let made = add_worktree(git, Duration::from_secs(60), &work, "feat/cut").await.unwrap();
        assert!(made.join("readme").is_file());
    }
}
