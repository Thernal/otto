//! The manager's commands on an agent (`docs/protocol` → The manager → Commands): `agentStart`, `agentClear`,
//! `agentClose`, `agentKeys`, `agentInput`, `agentScroll`, `agentType` and `hubsList`, and the `/events` line that says an agent is ready.

use super::relay::ONLINE_WITHIN;
use super::assistant::start::{Launched, Start};
use super::assistant::triage::Kind;
use super::background::Use;
use super::live::Known;
use super::route::{self, At};
use super::state::push_id;
use super::{Daemon, body, expand};
use crate::firebase::Urgency;
use crate::log::{log, now_ms};
use crate::project::{self, Offered};
use crate::protocol::{Event, EventKind, PermissionMode, Relay, RelayKind};
use anyhow::{Context, Result, bail};
use serde::{Deserialize, Serialize};
use serde_json::{Map, Value, json};
use std::collections::HashSet;
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::time::Duration;

const CLONE_LIMIT: Duration = Duration::from_secs(5 * 60);
/// A `ready` line Firebase refused is tried again, this often and this many times.
const READY_AGAIN: Duration = Duration::from_secs(5);
const READY_TRIES: u32 = 12;
const MAX_KEYS: usize = 20;
/// `agentKeys`' names, with tmux's for each.
const KEYS: [(&str, &str); 11] = [
    ("Up", "Up"),
    ("Down", "Down"),
    ("Left", "Left"),
    ("Right", "Right"),
    ("Enter", "Enter"),
    ("Escape", "Escape"),
    ("Tab", "Tab"),
    ("BTab", "BTab"),
    ("Space", "Space"),
    ("Backspace", "BSpace"),
    ("C-c", "C-c"),
];
/// The most `agentInput` types at once, in bytes.
const INPUT_MOST: usize = 64 * 1024;
/// The most `agentScroll` turns the wheel at once.
const SCROLL_MOST: i32 = 50;
const MODELS: [&str; 3] = ["opus", "sonnet", "haiku"];
/// Uncommitted files `agentClose` names, at most.
const FILES_SHOWN: usize = 50;

/// What agents are opened and closed with: this computer's own, unless a test names others.
#[derive(Default)]
pub(super) struct Host {
    pub vault: Option<PathBuf>,
    /// Each alias with its config folder.
    pub accounts: Option<Vec<(String, PathBuf)>>,
    /// The shell words that start Claude Code.
    pub claude: Option<String>,
    /// The tmux server windows open in.
    pub socket: Option<String>,
    /// The git that adds a worktree, and how long it may take.
    pub git: Option<(PathBuf, Duration)>,
}

impl Host {
    pub(super) fn accounts(&self) -> Result<Vec<(String, PathBuf)>> {
        match &self.accounts {
            Some(accounts) => Ok(accounts.clone()),
            None => Ok(crate::accounts::config_dirs()?),
        }
    }

    pub(super) fn claude(&self) -> String {
        self.claude.clone().unwrap_or_else(crate::paths::claude_line)
    }

    pub(super) fn repos(&self) -> Vec<Offered> {
        let vault = self.vault.clone().unwrap_or_else(crate::paths::vault);
        // A test reads its own vault only, never the hubs this computer keeps.
        let kept = match &self.vault {
            Some(vault) => vault.join("hubs.json"),
            None => crate::paths::config_dir().join("hubs.json"),
        };
        project::repos(&vault, &kept)
    }
}

/// `agentStart`'s args.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct Request {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    repo: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    path: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    model: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    permission_mode: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    message: Option<String>,
    #[serde(default, rename = "where", skip_serializing_if = "Option::is_none")]
    place: Option<Where>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    branch: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    account: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    mac_id: Option<String>,
    /// A `path` with no folder there yet is made: a new project.
    #[serde(default, skip_serializing_if = "std::ops::Not::not")]
    create: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
enum Where {
    Checkout,
    Worktree,
}

/// A request resolved on this computer: the folder, the alias and the models it opens with.
struct Opening {
    folder: PathBuf,
    /// The repo's name, or the folder's.
    name: String,
    alias: String,
    request: Request,
    /// The hub's `worker-model:`, one model throughout, when the request names none.
    throughout: Option<String>,
}

impl Request {
    fn of(args: &Map<String, Value>) -> Result<Self> {
        let mut request: Self = serde_json::from_value(Value::Object(args.clone())).context("agentStart's args")?;
        for field in [&mut request.repo, &mut request.path, &mut request.model, &mut request.branch, &mut request.account, &mut request.mac_id] {
            *field = field.take().map(|value| value.trim().to_owned()).filter(|value| !value.is_empty());
        }
        if request.repo.is_some() == request.path.is_some() {
            bail!("a `repo` or a `path`, one of them");
        }
        if let Some(model) = &request.model
            && !MODELS.contains(&model.as_str())
        {
            bail!("no model {model}: {}", MODELS.join(", "));
        }
        request.permission_mode = PermissionMode::asked(request.permission_mode.as_deref())?.map(|mode| mode.name().to_owned());
        if request.place == Some(Where::Checkout) && request.branch.is_some() {
            bail!("a `branch` goes with a worktree");
        }
        Ok(request)
    }
}

impl Daemon {
    /// `agentStart`: JSON `{ sessionId? , cloning? }`.
    pub(super) async fn agent_start(self: &Arc<Self>, args: &Map<String, Value>) -> Result<String> {
        let request = Request::of(args)?;
        if let Some(other) = request.mac_id.clone().filter(|mac| !self.is_this_mac(mac)) {
            self.relay_start(&other, request).await?;
            return Ok(json!({}).to_string());
        }
        self.start_here(request, false).await
    }

    /// Another computer's `agentStart`: `ready` says it opened, as its asker hears no result.
    pub(super) async fn open_relayed(self: &Arc<Self>, relay: &Relay) {
        let opened = async {
            let args: Map<String, Value> = serde_json::from_str(&relay.text).context("the relayed start's args")?;
            self.start_here(Request::of(&args)?, true).await
        };
        if let Err(error) = opened.await {
            let text = format!("An agent {} asked for could not open on {}: {error:#}", relay.from_mac, self.mac.name());
            self.notice(None, text, Kind::Stuck).await;
        }
    }

    async fn relay_start(&self, mac: &str, request: Request) -> Result<()> {
        let (mac_id, entry) = self.mac_named(mac).await?;
        if now_ms() - entry.last_seen_at > ONLINE_WITHIN {
            bail!("{} is offline: nothing was sent", entry.name);
        }
        let request = Request { mac_id: None, ..request };
        self.relay_to(&mac_id, self.envelope(RelayKind::Agent, serde_json::to_string(&request)?))
        .await
    }

    async fn start_here(self: &Arc<Self>, request: Request, relayed: bool) -> Result<String> {
        let repos = self.host.repos();
        let (folder, offered) = match (&request.repo, &request.path) {
            (Some(repo), _) => {
                let found = repos.iter().find(|offered| offered.name.eq_ignore_ascii_case(repo));
                let found = found.with_context(|| format!("no repo {repo}; `hubsList` lists them"))?;
                (found.folder.clone(), Some(found))
            }
            (None, Some(path)) => {
                let folder = expand(path);
                if !folder.is_absolute() {
                    bail!("`path` is a full path or starts with ~");
                }
                let held = repos.iter().filter(|offered| folder.starts_with(&offered.folder));
                let held = held.max_by_key(|offered| offered.folder.components().count());
                (folder, held)
            }
            (None, None) => bail!("a `repo` or a `path`, one of them"),
        };
        let name = match offered.filter(|offered| offered.folder == folder) {
            Some(offered) => offered.name.clone(),
            None => project::folder(&folder.to_string_lossy()),
        };
        let alias = self.alias_for(request.account.as_deref(), offered.and_then(|offered| offered.account.as_deref()))?;
        let throughout = offered.and_then(|offered| offered.worker_model.clone()).filter(|_| request.model.is_none());
        let opening = Opening { folder, name, alias, request, throughout };
        if opening.request.create && opening.request.path.is_some() && !opening.folder.exists() {
            tokio::fs::create_dir_all(&opening.folder)
                .await
                .with_context(|| format!("{} could not be made", opening.folder.display()))?;
        }
        if opening.folder.is_dir() {
            let ready = relayed.then(|| opened_line(&opening.name));
            let launched = self.open_agent(opening, ready).await?;
            return Ok(match launched.session {
                Some(session) => json!({ "sessionId": session }),
                None => json!({}),
            }
            .to_string());
        }
        let remote = offered
            .filter(|offered| offered.folder == opening.folder)
            .and_then(|offered| offered.remote.clone())
            .with_context(|| format!("no folder {}, and no hub has a `remote:` to clone it from", opening.folder.display()))?;
        if !self.cloning.lock().is_ok_and(|mut cloning| cloning.insert(opening.folder.clone())) {
            bail!("{} is being cloned already", opening.name);
        }
        let daemon = self.clone();
        tokio::spawn(async move {
            let (folder, name) = (opening.folder.clone(), opening.name.clone());
            let cloned = clone(&remote, &folder).await;
            let opened = match cloned {
                Ok(()) => daemon.open_agent(opening, Some(opened_line(&name))).await.map(drop),
                Err(error) => Err(error),
            };
            if let Ok(mut cloning) = daemon.cloning.lock() {
                cloning.remove(&folder);
            }
            if let Err(error) = opened {
                let text = format!("The agent in {name} on {} could not open: {error:#}", daemon.mac.name());
                daemon.notice(None, text, Kind::Stuck).await;
            }
        });
        Ok(json!({ "cloning": true }).to_string())
    }

    /// The alias named, else the hub's, else Otto's, else `personal`, else the first there is.
    fn alias_for(&self, named: Option<&str>, hubs: Option<&str>) -> Result<String> {
        let accounts = self.host.accounts()?;
        let has = |alias: &str| accounts.iter().any(|(name, _)| name == alias);
        if let Some(alias) = named {
            if !has(alias) {
                bail!("no alias {alias} on this computer");
            }
            return Ok(alias.to_owned());
        }
        let otto = self.assistant.config.as_ref().map(|config| config.alias.as_str());
        let usual = [hubs, otto, Some("personal")].into_iter().flatten().find(|alias| has(alias));
        usual.map(str::to_owned).or_else(|| accounts.first().map(|(name, _)| name.clone())).context("no alias on this computer")
    }

    /// Opens the agent in the repo's checkout when it is the repo's first, else in a worktree on a branch of its own.
    async fn open_agent(self: &Arc<Self>, opening: Opening, ready: Option<String>) -> Result<Launched> {
        let Opening { folder, name, alias, request, throughout } = opening;
        let launching = {
            let _one = self.opening.lock().await;
            let checkout = project::checkout(&folder);
            let worktree = match (request.place, &request.branch) {
                (Some(Where::Checkout), _) => false,
                (Some(Where::Worktree), _) | (None, Some(_)) => true,
                // Outside git there are no worktrees: every agent works in the folder.
                (None, None) => checkout.is_some() && self.has_agent(&folder, checkout.as_deref()).await,
            };
            let (folder, branch) = match (worktree, checkout) {
                (false, _) => (folder, None),
                (true, None) => bail!("{} is no git repo: it has no worktrees", folder.display()),
                (true, Some(checkout)) => {
                    let branch = match request.branch {
                        Some(branch) => branch,
                        None => free_branch(&checkout).await,
                    };
                    (checkout, Some(branch))
                }
            };
            let cwd = folder.to_string_lossy().into_owned();
            self.launch_worker(Start {
                task_id: None,
                alias: &alias,
                cwd: &cwd,
                prompt: request.message.as_deref().unwrap_or_default(),
                worktree: branch.as_deref(),
                reservation: None,
                project: &name,
                project_mcp: &[],
                model: throughout.as_deref(),
                workflows: false,
                parent: None,
                lead: request.model.as_deref(),
                permission_mode: request.permission_mode.as_deref().and_then(PermissionMode::named),
                ready,
            })
            .await?
        };
        launching.launched().await
    }

    /// Whether an agent works in the repo already, in its checkout or a worktree of it.
    async fn has_agent(&self, folder: &Path, checkout: Option<&Path>) -> bool {
        let mut folders: Vec<PathBuf> = self.sessions.all().await.into_iter().map(|(_, known)| expand(&known.cwd)).collect();
        folders.extend(self.launches.all().await.into_iter().map(|launch| launch.folder));
        folders.iter().any(|other| match checkout {
            Some(checkout) => project::checkout(other).as_deref() == Some(checkout),
            None => other.starts_with(folder),
        })
    }

    /// `/events/{macId}`: an agent the owner asked for is open.
    pub(super) async fn say_ready(self: &Arc<Self>, text: &str, session_id: &str) {
        let event = Event {
            kind: EventKind::Ready,
            text: text.to_owned(),
            route: route::agent(&self.mac.id, session_id, At::End),
            at: now_ms(),
        };
        let (daemon, said, landing) = (self.clone(), event.text.clone(), event.route.clone());
        tokio::spawn(async move { daemon.push_ready(&said, landing).await });
        let path = format!("events/{}", self.mac.id);
        let Err(error) = self.store("events", Some(&self.mac.id), &self.mac.id, &path, Some(&event)).await else { return };
        log!("events: {error:#}");
        let daemon = self.clone();
        tokio::spawn(async move {
            for _ in 0..READY_TRIES {
                tokio::time::sleep(READY_AGAIN).await;
                // A newer line took its place.
                let held = daemon.state.get("events", Some(&daemon.mac.id), &daemon.mac.id);
                if held.and_then(|held| held["at"].as_i64()) != Some(event.at) {
                    return;
                }
                if daemon.firebase.put(&path, &event).await.is_ok() {
                    return;
                }
            }
        });
    }

    /// The same line as a quiet push, for a phone whose app is closed.
    async fn push_ready(&self, text: &str, landing: String) {
        let devices = match self.devices().await {
            Ok(devices) => devices,
            Err(error) => return log!("events: not pushed: {error:#}"),
        };
        let push = route::ready(push_id(), self.mac.name(), body::body(text), &self.mac.id, landing);
        for (device_id, device) in &devices {
            let _ = self.firebase.push_device(device_id, device, &push, Urgency::Normal).await; // logged there
        }
    }

    /// `agentClear`: Esc, then `/clear` — the same folder and branch, a fresh conversation.
    pub(super) async fn clear_agent(&self, session_id: &str) -> Result<()> {
        let interrupted = self.interrupt_session(session_id).await?;
        if !interrupted.idle {
            bail!("it did not come back to its prompt after Esc, so /clear was not typed");
        }
        self.agent_type(session_id, "/clear").await
    }

    /// `agentKeys`: `keys`, space-separated; a name it does not take sends none.
    pub(super) async fn agent_keys(&self, session_id: &str, keys: &str) -> Result<()> {
        let keys = tmux_keys(keys)?;
        let pane = self.pane_for(session_id, Use::Screen).await?;
        if !pane.press_keys(&keys).await? {
            bail!("the session no longer runs in its pane");
        }
        self.screens.touched(session_id).await;
        Ok(())
    }

    /// `agentInput`: the text as it is, submitting nothing; its control characters are the keys a terminal sends them
    /// for.
    pub(super) async fn agent_input(&self, session_id: &str, text: &str) -> Result<()> {
        if text.is_empty() || text.len() > INPUT_MOST {
            bail!("`text`: 1 to {INPUT_MOST} bytes");
        }
        let pane = self.pane_for(session_id, Use::Screen).await?;
        if !pane.input(text).await? {
            bail!("the session no longer runs in its pane");
        }
        self.screens.touched(session_id).await;
        Ok(())
    }

    /// `agentScroll`: turns the wheel over its screen, negative toward older lines.
    pub(super) async fn agent_scroll(&self, session_id: &str, steps: &str) -> Result<()> {
        let turned = |steps: &i32| *steps != 0 && steps.abs() <= SCROLL_MOST;
        let steps: i32 = steps.trim().parse().ok().filter(turned).with_context(|| {
            format!("`steps` is a number from -{SCROLL_MOST} to {SCROLL_MOST} and not 0, not {steps}")
        })?;
        let running = self.pane_for(session_id, Use::Screen).await?;
        if !running.is_running().await {
            bail!("the session no longer runs in its pane");
        }
        let history = running.pane.scroll(steps).await?;
        self.screens.scrolled(session_id, steps, history).await;
        Ok(())
    }

    /// `agentType`: the text as it is, submitted, whatever the state.
    pub(super) async fn agent_type(&self, session_id: &str, text: &str) -> Result<()> {
        if text.trim().is_empty() {
            bail!("no text");
        }
        let pane = self.pane_for(session_id, Use::Text).await?;
        if !pane.type_line(text).await? {
            bail!("the session no longer runs in its pane");
        }
        self.screens.touched(session_id).await;
        Ok(())
    }

    async fn agent(&self, session_id: &str) -> Result<Known> {
        self.sessions.get(session_id).await.context("the daemon does not know this session")
    }

    /// `agentClose`: each agent is archived, then its pane ended; its worktree and branch stay. With `children`, the
    /// agents it started close first, else they stay and report to Otto. The uncommitted files left behind, if any.
    pub(super) async fn close_agent(&self, session_id: &str, children: bool) -> Result<Option<String>> {
        let all = self.sessions.all().await;
        let mut closing = vec![session_id.to_owned()];
        if children {
            let mut seen: HashSet<String> = closing.iter().cloned().collect();
            let mut next = 0;
            while let Some(parent) = closing.get(next).cloned() {
                for (id, known) in &all {
                    if known.live.parent.as_deref() == Some(parent.as_str()) && seen.insert(id.clone()) {
                        closing.push(id.clone());
                    }
                }
                next += 1;
            }
        }
        // All of them can be ended, before any is.
        for id in &closing {
            let known = self.agent(id).await?;
            if !known.is_reachable() {
                bail!("{id} is not in tmux: close it at its terminal; nothing was closed");
            }
        }
        let mut left: Vec<String> = Vec::new();
        // The youngest first: a parent goes once its children have.
        for id in closing.iter().rev() {
            let known = self.agent(id).await?;
            self.archive_session(id)
                .await
                .with_context(|| format!("{id} could not be archived, so it was not closed"))?;
            let files = uncommitted(&expand(&known.cwd)).await;
            // In the background its process is stopped first: a window on it only shows it.
            if known.job.is_some() {
                self.sessions.closed_soon(id).await;
                if let Err(error) = self.stop_background(id, &known).await {
                    self.sessions.hear(id).await;
                    self.unarchive(id).await;
                    return Err(error.context(format!("stopping {id}")));
                }
            }
            // A pane that runs something else by now is not the agent's to end.
            if let Some(pane) = &known.pane
                && pane.is_running().await
            {
                self.sessions.closed_soon(id).await;
                if let Err(error) = pane.pane.kill().await {
                    self.sessions.hear(id).await;
                    self.unarchive(id).await;
                    return Err(error.context(format!("ending {id}'s pane")));
                }
            }
            self.sessions.close(id).await;
            self.sessions.reparent(id, None).await;
            log!("agents: {id} closed");
            left.extend(files.into_iter().filter(|file| !left.contains(file)).collect::<Vec<_>>());
        }
        if left.is_empty() {
            return Ok(None);
        }
        let more = left.len().saturating_sub(FILES_SHOWN);
        left.truncate(FILES_SHOWN);
        if more > 0 {
            left.push(format!("and {more} more"));
        }
        Ok(Some(format!("uncommitted:\n{}", left.join("\n"))))
    }

    /// A failed agent's «Start again»: a new agent in its place, under its alias.
    pub(super) async fn start_again(self: &Arc<Self>, session_id: &str, known: &Known) -> Result<()> {
        let folder = expand(&known.cwd);
        if !folder.is_dir() {
            bail!("no folder {}", known.cwd);
        }
        let alias = self.alias_for(Some(known.live.alias.as_str()).filter(|alias| !alias.is_empty()), None)?;
        let error = known.live.point.as_ref().and_then(|point| point.excerpt.clone()).unwrap_or_default();
        let message = format!(
            "An earlier agent here stopped with an error:\n{error}\n\nIts task: {}\nLook at the state of the work and go on with it.",
            known.live.title.as_deref().unwrap_or("not recorded")
        );
        self.replace(session_id, known, &alias, &message).await.map(drop)
    }

    /// A new agent in an agent's place, under `alias` with `message` first: in its folder, so on its branch, with its
    /// name, model, permission mode, task and children. The old one closes once the new one has started; `None`, and
    /// the old one stays, while something holds the new one at its start.
    pub(super) async fn replace(self: &Arc<Self>, session_id: &str, known: &Known, alias: &str, message: &str) -> Result<Option<String>> {
        let cwd = expand(&known.cwd).to_string_lossy().into_owned();
        let model = known.live.model.as_deref().unwrap_or_default().to_lowercase();
        let lead = MODELS.iter().find(|name| model.contains(*name)).copied();
        let launching = {
            let _one = self.opening.lock().await;
            self.launch_worker(Start {
                task_id: known.task.as_deref(),
                alias,
                cwd: &cwd,
                prompt: message,
                worktree: None,
                project: &known.live.project,
                project_mcp: &[],
                model: None,
                workflows: false,
                parent: known.live.parent.as_deref(),
                lead,
                permission_mode: known.live.permission_mode,
                ready: None,
                reservation: None,
            })
            .await?
        };
        let Some(new) = launching.launched().await?.session else { return Ok(None) };
        let (name, title) = (known.live.name.clone(), known.live.title.clone());
        // Read now: it may have been renamed while the new one started.
        let tab = self.sessions.held(session_id).await.map_or(known.live.tab.clone(), |old| old.live.tab);
        self.sessions
            .update(&new, |new| {
                // Its own title would be the message it starts with.
                new.live.title = title.or(new.live.title.take());
                new.live.name = new.live.name.take().or(name);
                new.live.tab = new.live.tab.take().or(tab);
            })
            .await;
        self.sessions.reparent(session_id, Some(&new)).await;
        if known.is_reachable() {
            self.close_agent(session_id, false).await?;
        }
        Ok(Some(new))
    }

    /// `hubsList`: JSON `{ repos: [{ hub, name, path, remote?, present?, account? }] }`.
    pub(super) async fn hubs_list(self: &Arc<Self>) -> Result<String> {
        let daemon = self.clone();
        let repos = tokio::task::spawn_blocking(move || {
            daemon
                .host
                .repos()
                .into_iter()
                .map(|offered| {
                    let mut repo = json!({
                        "hub": offered.hub,
                        "name": offered.name,
                        "path": super::home_relative(&offered.folder.to_string_lossy()),
                        "present": offered.folder.is_dir(),
                    });
                    if let Some(remote) = offered.remote {
                        repo["remote"] = json!(remote);
                    }
                    if let Some(account) = offered.account {
                        repo["account"] = json!(account);
                    }
                    repo
                })
                .collect::<Vec<_>>()
        })
        .await?;
        Ok(json!({ "repos": repos }).to_string())
    }
}

fn opened_line(name: &str) -> String {
    format!("Otto opened an agent in {name}")
}

/// `agentKeys`' keys as tmux names them.
fn tmux_keys(keys: &str) -> Result<Vec<String>> {
    let keys: Vec<&str> = keys.split_whitespace().collect();
    if keys.is_empty() || keys.len() > MAX_KEYS {
        bail!("`keys`: 1 to {MAX_KEYS} keys");
    }
    keys.into_iter()
        .map(|key| {
            let found = KEYS.iter().find(|(name, _)| *name == key);
            let names = || KEYS.map(|(name, _)| name).join(" ");
            found.map(|(_, tmux)| (*tmux).to_owned()).with_context(|| format!("no key {key}: one of {}", names()))
        })
        .collect()
}

async fn git(folder: &Path, arguments: &[&str]) -> Option<String> {
    let output = tokio::process::Command::new("git").arg("-C").arg(folder).args(arguments).output().await.ok()?;
    output.status.success().then(|| String::from_utf8_lossy(&output.stdout).into_owned())
}

/// A branch `agent/<time>` neither the repo nor its worktrees' folder holds yet.
async fn free_branch(checkout: &Path) -> String {
    let stamp = chrono::Local::now().format("agent/%m%d-%H%M").to_string();
    let name = checkout.file_name().map(|name| name.to_string_lossy().into_owned()).unwrap_or_default();
    let worktrees = checkout.with_file_name(format!("{name}.worktrees"));
    let mut branch = stamp.clone();
    let mut number = 1;
    loop {
        let reference = format!("refs/heads/{branch}");
        let taken = worktrees.join(branch.replace('/', "-")).exists()
            || git(checkout, &["rev-parse", "--verify", "--quiet", &reference]).await.is_some();
        if !taken {
            return branch;
        }
        number += 1;
        branch = format!("{stamp}-{number}");
    }
}

/// The folder's files not committed, as `git status` shows them.
pub(super) async fn uncommitted(folder: &Path) -> Vec<String> {
    let status = git(folder, &["status", "--porcelain"]).await.unwrap_or_default();
    status.lines().map(str::to_owned).collect()
}

/// Runs `command` for at most `limit`, with nothing on its input. Past it, it is killed with all it started (an ssh,
/// a hook) and fails as `what`.
pub(super) async fn run_limited(mut command: tokio::process::Command, limit: Duration, what: &str) -> Result<std::process::Output> {
    command.stdin(std::process::Stdio::null()).stdout(std::process::Stdio::piped()).stderr(std::process::Stdio::piped());
    // A group of its own, so that all of it can be ended.
    command.process_group(0).kill_on_drop(true);
    let child = command.spawn().with_context(|| format!("starting {what}"))?;
    let group = child.id();
    match tokio::time::timeout(limit, child.wait_with_output()).await {
        Ok(output) => Ok(output?),
        Err(_) => {
            if let Some(group) = group {
                let _ = tokio::process::Command::new("/bin/kill").args(["-KILL", "--", &format!("-{group}")]).status().await;
            }
            bail!("{what} did not finish in {} s and was stopped", limit.as_secs())
        }
    }
}

/// Clones `remote` to `folder`: into a folder beside it first, so a clone cut short is not taken for the repo.
async fn clone(remote: &str, folder: &Path) -> Result<()> {
    let name = folder.file_name().context("a folder with no name")?.to_string_lossy().into_owned();
    let parent = folder.parent().context("a folder with no parent")?;
    tokio::fs::create_dir_all(parent).await?;
    let temporary = folder.with_file_name(format!(".{name}.cloning-{}", std::process::id()));
    let _ = tokio::fs::remove_dir_all(&temporary).await;
    let mut command = tokio::process::Command::new("git");
    // Nobody is there to type a password: a remote that asks for one fails.
    command.args(["clone", "--quiet", "--", remote]).arg(&temporary).env("GIT_TERMINAL_PROMPT", "0");
    if std::env::var_os("GIT_SSH_COMMAND").is_none() {
        command.env("GIT_SSH_COMMAND", "ssh -oBatchMode=yes");
    }
    let cloned = async {
        let output = run_limited(command, CLONE_LIMIT, &format!("git clone {remote}")).await?;
        if !output.status.success() {
            bail!("git clone {remote}: {}", String::from_utf8_lossy(&output.stderr).trim());
        }
        tokio::fs::rename(&temporary, folder).await.with_context(|| format!("moving the clone to {}", folder.display()))
    };
    let cloned = cloned.await;
    if cloned.is_err() {
        let _ = tokio::fs::remove_dir_all(&temporary).await;
    }
    cloned
}

#[cfg(test)]
pub(in crate::daemon) mod tests {
    //! Against a tmux server of the test's own, with a script for Claude Code: it keeps its arguments (`args-`) and the
    //! parent its environment names (`parent-`), draws a prompt box, then keeps every byte typed into it.
    use super::*;
    use crate::daemon::{About, ask::Session};
    use crate::firebase::Firebase;
    use crate::daemon::closed::Closed;
    use crate::daemon::screen::Screens;
    use crate::protocol::LiveState;
    use crate::tmux::Pane;

    pub(in crate::daemon) struct Rig {
        pub daemon: Arc<Daemon>,
        pub directory: PathBuf,
        pub socket: String,
        pub reporting: tokio::task::JoinHandle<()>,
    }

    impl Drop for Rig {
        fn drop(&mut self) {
            self.reporting.abort();
            let _ = std::process::Command::new("tmux").arg("-S").arg(&self.socket).arg("kill-server").output();
            let _ = std::fs::remove_dir_all(&self.directory);
        }
    }

    fn run(folder: &Path, arguments: &[&str]) -> String {
        let identity = ["-c", "user.name=t", "-c", "user.email=t@example.com", "-c", "commit.gpgsign=false"];
        let output = std::process::Command::new("git").arg("-C").arg(folder).args(identity).args(arguments).output().unwrap();
        assert!(output.status.success(), "git {arguments:?}: {}", String::from_utf8_lossy(&output.stderr));
        String::from_utf8_lossy(&output.stdout).trim().to_owned()
    }

    pub(in crate::daemon) fn repo(folder: &Path) {
        std::fs::create_dir_all(folder).unwrap();
        run(folder, &["init", "-q", "-b", "main"]);
        std::fs::write(folder.join("readme"), "one\n").unwrap();
        run(folder, &["add", "."]);
        run(folder, &["commit", "-q", "-m", "one"]);
    }

    /// `None` where there is no tmux.
    pub(in crate::daemon) fn rig(name: &str) -> Option<Rig> {
        rig_with(name, Firebase::unreachable())
    }

    /// `rig`, its daemon talking to `firebase`.
    pub(in crate::daemon) fn rig_with(name: &str, firebase: Firebase) -> Option<Rig> {
        rig_set(name, firebase, |_| {})
    }

    /// `rig_with`, its daemon changed by `set` before anything holds it.
    pub(in crate::daemon) fn rig_set(name: &str, firebase: Firebase, set: impl FnOnce(&mut Daemon)) -> Option<Rig> {
        std::process::Command::new("tmux").arg("-V").output().ok()?;
        let directory = std::env::temp_dir().join(format!("otto-agent-{name}-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&directory);
        std::fs::create_dir_all(directory.join("alias")).unwrap();
        let directory = std::fs::canonicalize(directory).unwrap();
        let claude = directory.join("claude.sh");
        let rule = "─".repeat(40);
        std::fs::write(
            &claude,
            format!(
                "pane=${{TMUX_PANE#%}}\nprintf '%s\\n' \"origin=$OTTO_ORIGIN task=$OTTO_TASK sub=$CLAUDE_CODE_SUBAGENT_MODEL $*\" > '{d}/args-'$pane\n\
                 printf '%s' \"$OTTO_PARENT\" > '{d}/parent-'$pane\n\
                 printf '{rule}\\n❯ \\n{rule}\\n  ready\\n'\nstty raw -echo\nexec cat >> '{d}/keys-'$pane\n",
                d = directory.display()
            ),
        )
        .unwrap();
        let socket = directory.join("t.sock").to_string_lossy().into_owned();
        let tmux = |arguments: &[&str]| {
            let output = std::process::Command::new("tmux").arg("-S").arg(&socket).args(arguments).output().unwrap();
            assert!(output.status.success(), "tmux: {}", String::from_utf8_lossy(&output.stderr));
        };
        tmux(&["-f", "/dev/null", "new-session", "-d", "-s", "base", "-x", "100", "-y", "30", "/bin/sh"]);
        tmux(&["set-option", "-g", "default-shell", "/bin/sh"]);
        let mut daemon = Daemon::for_test(firebase, "m1");
        Arc::get_mut(&mut daemon).unwrap().host = Host {
            vault: Some(directory.join("vault")),
            accounts: Some(vec![("personal".to_owned(), directory.join("alias"))]),
            claude: Some(format!("sh '{}'", claude.display())),
            socket: Some(socket.clone()),
            git: None,
        };
        Arc::get_mut(&mut daemon).unwrap().closed = Closed::at(directory.join("archive"));
        // Watches short enough to wait out.
        let kept = directory.join("screens.json");
        Arc::get_mut(&mut daemon).unwrap().screens = Screens::at(kept, Duration::from_millis(1500), Duration::from_millis(100));
        set(Arc::get_mut(&mut daemon).unwrap());
        // What Claude Code's `SessionStart` hook does, for each window the daemon opens.
        let watched = daemon.clone();
        let reporting = tokio::spawn(async move {
            let mut number = 0;
            loop {
                for launch in watched.launches.all().await {
                    if watched.sessions.in_pane(&launch.pane).await.is_none() && launch.pane.program().await.as_deref() == Some("cat") {
                        number += 1;
                        let id = format!("s{number}");
                        hook(&watched, &id, "SessionStart", &launch.folder, json!({}), launch.pane.clone(), None).await;
                    }
                }
                tokio::time::sleep(Duration::from_millis(100)).await;
            }
        });
        Some(Rig { daemon, directory, socket, reporting })
    }

    pub(in crate::daemon) async fn hook(daemon: &Daemon, id: &str, event: &str, folder: &Path, input: Value, pane: Pane, parent: Option<&str>) {
        hook_after_cd(daemon, id, event, folder, folder, input, pane, parent).await;
    }

    /// `hook` from a session started in `folder` that went to `cwd` with a `cd`: Claude Code's input names `cwd`,
    /// its `CLAUDE_PROJECT_DIR` `folder`.
    #[allow(clippy::too_many_arguments)]
    pub(in crate::daemon) async fn hook_after_cd(
        daemon: &Daemon,
        id: &str,
        event: &str,
        folder: &Path,
        cwd: &Path,
        mut input: Value,
        pane: Pane,
        parent: Option<&str>,
    ) {
        let place = crate::project::Place {
            branch: std::process::Command::new("git")
                .arg("-C")
                .arg(folder)
                .args(["branch", "--show-current"])
                .output()
                .ok()
                .map(|output| String::from_utf8_lossy(&output.stdout).trim().to_owned()),
            ..Default::default()
        };
        let started = Some(folder.to_string_lossy().into_owned());
        let about = About { folder: started, place: Some(place), parent: parent.map(str::to_owned), origin: None };
        let session = Session { id: id.to_owned(), account_id: "a".into(), alias: "personal".into(), project: "P".into(), about };
        input["cwd"] = json!(cwd.to_string_lossy());
        daemon.track(event, &session, &input, Some(pane)).await;
    }

    impl Rig {
        pub(in crate::daemon) async fn start(&self, args: Value) -> Value {
            let output = self.daemon.agent_start(args.as_object().unwrap()).await.expect("started");
            serde_json::from_str(&output).unwrap()
        }

        /// A new agent in `folder`, and its pane.
        pub(in crate::daemon) async fn agent(&self, folder: &Path) -> (String, Known) {
            let started = self.start(json!({ "path": folder.to_string_lossy() })).await;
            let id = started["sessionId"].as_str().expect("reported").to_owned();
            let known = self.daemon.sessions.get(&id).await.unwrap();
            (id, known)
        }

        pub(in crate::daemon) fn file(&self, kind: &str, known: &Known) -> Vec<u8> {
            let pane = known.pane.as_ref().unwrap().pane.id.trim_start_matches('%').to_owned();
            std::fs::read(self.directory.join(format!("{kind}-{pane}"))).unwrap_or_default()
        }

        /// What was typed into it, once it ends with `end`.
        pub(in crate::daemon) async fn typed(&self, known: &Known, end: &str) -> String {
            for _ in 0..50 {
                if self.file("keys", known).ends_with(end.as_bytes()) {
                    break;
                }
                tokio::time::sleep(Duration::from_millis(100)).await;
            }
            String::from_utf8_lossy(&self.file("keys", known)).into_owned()
        }
    }

    async fn alive(known: &Known) -> bool {
        known.pane.as_ref().unwrap().is_running().await
    }

    #[tokio::test]
    async fn the_first_agent_takes_the_checkout_and_the_next_a_worktree() {
        let Some(rig) = rig("start") else { return };
        let checkout = rig.directory.join("work");
        repo(&checkout);
        let first = rig.start(json!({ "path": checkout.to_string_lossy(), "message": "Look at the taps." })).await;
        let first = rig.daemon.sessions.get(first["sessionId"].as_str().unwrap()).await.unwrap();
        assert_eq!((Path::new(&first.cwd), first.live.branch.as_deref()), (checkout.as_path(), Some("main")));
        let line = String::from_utf8_lossy(&rig.file("args", &first)).into_owned();
        assert_eq!(line.trim(), "origin=app task= sub=sonnet --model opus Look at the taps.", "Opus unless named, no report");

        let second = rig.start(json!({ "path": checkout.to_string_lossy(), "model": "haiku" })).await;
        let second = rig.daemon.sessions.get(second["sessionId"].as_str().unwrap()).await.unwrap();
        let branch = second.live.branch.clone().unwrap();
        assert!(branch.starts_with("agent/"), "{branch}");
        assert!(second.cwd.contains("work.worktrees/agent-"), "{}", second.cwd);
        let line = String::from_utf8_lossy(&rig.file("args", &second)).into_owned();
        assert_eq!(line.trim(), "origin=app task= sub=haiku --model haiku", "no message, no prompt");

        // A branch named is a worktree on it; the checkout asked for is the checkout.
        let named = rig.start(json!({ "path": checkout.to_string_lossy(), "branch": "feat/x" })).await;
        let named = rig.daemon.sessions.get(named["sessionId"].as_str().unwrap()).await.unwrap();
        assert_eq!(named.live.branch.as_deref(), Some("feat/x"));
        let asked = rig.start(json!({ "path": checkout.to_string_lossy(), "where": "checkout" })).await;
        let asked = rig.daemon.sessions.get(asked["sessionId"].as_str().unwrap()).await.unwrap();
        assert_eq!(Path::new(&asked.cwd), checkout);
    }

    #[tokio::test]
    async fn a_permission_mode_chosen_is_passed_followed_and_kept() {
        use crate::protocol::PermissionMode;
        let Some(rig) = rig("mode") else { return };
        let checkout = rig.directory.join("work");
        repo(&checkout);
        let started = rig.start(json!({ "path": checkout.to_string_lossy(), "permissionMode": "plan" })).await;
        let id = started["sessionId"].as_str().unwrap().to_owned();
        let known = rig.daemon.sessions.get(&id).await.unwrap();
        let line = String::from_utf8_lossy(&rig.file("args", &known)).into_owned();
        assert_eq!(line.trim(), "origin=app task= sub=sonnet --model opus --permission-mode plan");
        let pane = known.pane.clone().unwrap().pane;
        let mode = async |id: &str| rig.daemon.sessions.get(id).await.unwrap().live.permission_mode;
        assert_eq!(mode(&id).await, Some(PermissionMode::Plan));
        // It is followed as its hooks report it, a subagent's left aside.
        hook(&rig.daemon, &id, "Stop", &checkout, json!({ "permission_mode": "default" }), pane.clone(), None).await;
        hook(&rig.daemon, &id, "PreToolUse", &checkout, json!({ "permission_mode": "bypassPermissions", "agent_id": "a" }), pane.clone(), None).await;
        assert_eq!(mode(&id).await, Some(PermissionMode::Manual));
        // `/clear` keeps it under the new id.
        hook(&rig.daemon, &id, "SessionEnd", &checkout, json!({ "reason": "clear" }), pane.clone(), None).await;
        hook(&rig.daemon, "fresh", "SessionStart", &checkout, json!({ "source": "clear" }), pane.clone(), None).await;
        assert_eq!(mode("fresh").await, Some(PermissionMode::Manual));
        // «Start again» opens the next one in it.
        hook(&rig.daemon, "fresh", "StopFailure", &checkout, json!({ "error": "overloaded" }), pane, None).await;
        rig.daemon.answer_agent("fresh", Some("Start again"), None, None).await.expect("started again");
        let all = rig.daemon.sessions.all().await;
        let again = &all.iter().find(|(new, _)| new != "fresh" && *new != id).expect("a new one").1;
        assert!(String::from_utf8_lossy(&rig.file("args", again)).contains("--permission-mode manual"));
    }

    #[tokio::test]
    async fn a_session_with_no_mode_chosen_records_none_and_otto_chooses_none() {
        let Some(rig) = rig("nomode") else { return };
        let checkout = rig.directory.join("work");
        repo(&checkout);
        let (id, known) = rig.agent(&checkout).await;
        let pane = known.pane.clone().unwrap().pane;
        hook(&rig.daemon, &id, "Stop", &checkout, json!({ "permission_mode": "bypassPermissions" }), pane, None).await;
        assert_eq!(rig.daemon.sessions.get(&id).await.unwrap().live.permission_mode, None);
        let path = checkout.to_string_lossy().into_owned();
        let asked = json!({ "path": path, "permissionMode": "bypassPermissions" });
        assert!(rig.daemon.agent_open(&asked).await.is_err());
        let key = json!({ "label": "Open", "command": { "name": "agentStart", "args": asked } });
        let refused = rig.daemon.say(&json!({ "title": "Open one?", "keys": [key] })).await.unwrap_err();
        assert!(refused.to_string().contains("permissionMode"), "{refused}");
        assert!(rig.daemon.launches.all().await.is_empty());
    }

    #[tokio::test]
    async fn two_starts_at_once_do_not_share_the_checkout() {
        let Some(rig) = rig("twice") else { return };
        let checkout = rig.directory.join("work");
        repo(&checkout);
        let args = json!({ "path": checkout.to_string_lossy() });
        let (one, other) = tokio::join!(rig.start(args.clone()), rig.start(args.clone()));
        let mut folders = Vec::new();
        for started in [one, other] {
            folders.push(rig.daemon.sessions.get(started["sessionId"].as_str().unwrap()).await.unwrap().cwd);
        }
        assert_eq!(folders.iter().filter(|folder| Path::new(folder) == checkout).count(), 1, "{folders:?}");
    }

    #[tokio::test]
    async fn a_start_that_cannot_be_opens_nothing() {
        let Some(rig) = rig("refused") else { return };
        let plain = rig.directory.join("plain");
        std::fs::create_dir_all(&plain).unwrap();
        let path = plain.to_string_lossy().into_owned();
        for args in [
            json!({}),
            json!({ "repo": "No such" }),
            json!({ "path": path, "repo": "x" }),
            json!({ "path": path, "model": "gpt" }),
            json!({ "path": path, "permissionMode": "yolo" }),
            json!({ "path": path, "permissionMode": "plan --dangerously-skip-permissions" }),
            json!({ "path": path, "permissionMode": 1 }),
            json!({ "path": path, "where": "worktree" }),
            json!({ "path": path, "account": "nobody" }),
            json!({ "path": path, "where": "checkout", "branch": "b" }),
            json!({ "path": rig.directory.join("gone").to_string_lossy() }),
        ] {
            assert!(rig.daemon.agent_start(args.as_object().unwrap()).await.is_err(), "{args}");
        }
        assert!(rig.daemon.launches.all().await.is_empty());
    }

    #[tokio::test]
    async fn clear_presses_esc_types_clear_and_keeps_the_folder_the_branch_and_the_children() {
        let Some(rig) = rig("clear") else { return };
        let checkout = rig.directory.join("work");
        repo(&checkout);
        let (parent, before) = rig.agent(&checkout).await;
        let (child, known) = rig.agent(&checkout).await;
        let child_pane = known.pane.clone().unwrap().pane;
        let child_folder = PathBuf::from(&known.cwd);
        hook(&rig.daemon, &child, "PreToolUse", &child_folder, json!({}), child_pane.clone(), Some(&parent)).await;

        rig.daemon.rename_tab(&parent, "Login").await.unwrap();
        rig.daemon.clear_agent(&parent).await.expect("cleared");
        assert_eq!(rig.typed(&before, "/clear\r").await, "\x1b/clear\r");

        let pane = before.pane.clone().unwrap().pane;
        hook(&rig.daemon, &parent, "SessionEnd", &checkout, json!({ "reason": "clear" }), pane.clone(), None).await;
        hook(&rig.daemon, "fresh", "SessionStart", &checkout, json!({ "source": "clear" }), pane, None).await;
        let after = rig.daemon.sessions.get("fresh").await.unwrap();
        assert_eq!((&after.cwd, &after.live.branch), (&before.cwd, &before.live.branch));
        assert_eq!(after.live.shown_name(), Some("Login"), "its tab keeps its title");
        assert!(rig.daemon.sessions.get(&parent).await.is_none());
        // The child's environment names the old session still.
        hook(&rig.daemon, &child, "PreToolUse", &child_folder, json!({}), child_pane, Some(&parent)).await;
        assert_eq!(rig.daemon.sessions.get(&child).await.unwrap().live.parent.as_deref(), Some("fresh"));
    }

    #[tokio::test]
    async fn close_archives_before_it_kills_and_the_children_stay() {
        let Some(rig) = rig("close") else { return };
        let checkout = rig.directory.join("work");
        repo(&checkout);
        let (parent, known) = rig.agent(&checkout).await;
        let (child, below) = rig.agent(&checkout).await;
        let child_pane = below.pane.clone().unwrap().pane;
        let child_folder = PathBuf::from(&below.cwd);
        hook(&rig.daemon, &child, "PreToolUse", &child_folder, json!({}), child_pane.clone(), Some(&parent)).await;
        std::fs::write(checkout.join("new"), "x").unwrap();
        // One that never did anything leaves no entry: the parent has been asked for something.
        hook(&rig.daemon, &parent, "UserPromptSubmit", &checkout, json!({ "prompt": "Close me" }), known.pane.clone().unwrap().pane, None).await;

        // The archive cannot be written: the agent is left as it is.
        std::fs::write(rig.directory.join("archive"), "a file in the way").unwrap();
        assert!(rig.daemon.close_agent(&parent, false).await.is_err());
        assert!(alive(&known).await && rig.daemon.sessions.get(&parent).await.is_some());

        std::fs::remove_file(rig.directory.join("archive")).unwrap();
        let left = rig.daemon.close_agent(&parent, false).await.expect("closed");
        assert_eq!(left.as_deref(), Some("uncommitted:\n?? new"));
        let entry: Value = serde_json::from_slice(&std::fs::read(rig.directory.join(format!("archive/{parent}.json"))).unwrap()).unwrap();
        assert_eq!((entry["sessionId"].as_str(), entry["entry"]["branch"].as_str()), (Some(parent.as_str()), Some("main")));
        assert!(entry["entry"]["closed"].as_i64() >= entry["entry"]["opened"].as_i64() && entry["entry"]["opened"].is_i64());
        assert!(!alive(&known).await && rig.daemon.sessions.get(&parent).await.is_none());
        assert!(alive(&below).await);
        // A hook the dying session still sends brings nothing back; the child's old environment neither.
        hook(&rig.daemon, &parent, "Stop", &checkout, json!({}), known.pane.clone().unwrap().pane, None).await;
        assert!(rig.daemon.sessions.get(&parent).await.is_none());
        hook(&rig.daemon, &child, "PreToolUse", &child_folder, json!({}), child_pane, Some(&parent)).await;
        assert_eq!(rig.daemon.sessions.get(&child).await.unwrap().live.parent, None);
    }

    #[tokio::test]
    async fn close_with_children_closes_them_too_and_only_if_all_can_be() {
        let Some(rig) = rig("children") else { return };
        let checkout = rig.directory.join("work");
        repo(&checkout);
        let (parent, known) = rig.agent(&checkout).await;
        let (child, below) = rig.agent(&checkout).await;
        let child_pane = below.pane.clone().unwrap().pane;
        let child_folder = PathBuf::from(&below.cwd);
        hook(&rig.daemon, &child, "PreToolUse", &child_folder, json!({}), child_pane.clone(), Some(&parent)).await;
        for (id, one) in [(&parent, &known), (&child, &below)] {
            let pane = one.pane.clone().unwrap().pane;
            let folder = PathBuf::from(&one.cwd);
            let above = (id == &child).then_some(parent.as_str());
            hook(&rig.daemon, id, "UserPromptSubmit", &folder, json!({ "prompt": "Close me" }), pane, above).await;
        }
        let mut outside = below.clone();
        outside.pane = None;
        outside.live.parent = Some(child.clone());
        rig.daemon.sessions.put("outside", outside).await;
        assert!(rig.daemon.close_agent(&parent, true).await.is_err());
        assert!(alive(&known).await && alive(&below).await);

        rig.daemon.sessions.close("outside").await;
        let args = json!({ "sessionId": parent, "children": "close" });
        rig.daemon.run_command("agentClose", args.as_object().unwrap(), None).await.expect("closed");
        assert!(!alive(&known).await && !alive(&below).await);
        for id in [&parent, &child] {
            assert!(rig.directory.join(format!("archive/{id}.json")).is_file(), "{id}");
        }
    }

    #[tokio::test]
    async fn an_agent_opens_in_a_new_folder_only_when_asked_to_make_it() {
        let Some(rig) = rig("create") else { return };
        let folder = rig.directory.join("new/project");
        let mut args = json!({ "path": folder });
        let refused = rig.daemon.agent_start(args.as_object().unwrap()).await.unwrap_err();
        assert!(refused.to_string().contains("no folder") && !folder.exists(), "{refused}");
        args["create"] = json!(true);
        rig.daemon.agent_start(args.as_object().unwrap()).await.expect("opened");
        assert!(folder.is_dir());
        let all = rig.daemon.sessions.all().await;
        assert!(all.iter().any(|(_, known)| Path::new(&known.cwd).ends_with("new/project")), "{} sessions", all.len());
    }

    #[tokio::test]
    async fn keys_and_text_reach_the_screen_and_a_key_not_taken_sends_none() {
        let Some(rig) = rig("keys") else { return };
        let (id, known) = rig.agent(&rig.directory.clone()).await;
        assert!(rig.daemon.agent_keys(&id, "Down q").await.is_err());
        assert!(rig.daemon.agent_keys(&id, &"Up ".repeat(21)).await.is_err());
        rig.daemon.agent_keys(&id, "Down Backspace Enter").await.expect("sent");
        rig.daemon.set_point(&id, LiveState::Working, None, None, false).await;
        rig.daemon.agent_type(&id, "no, the other one").await.expect("typed, though it works");
        assert_eq!(rig.typed(&known, "one\r").await, "\x1b[B\x7f\rno, the other one\r");
    }

    #[tokio::test]
    async fn what_a_phone_types_reaches_the_screen_unsubmitted_control_characters_as_keys() {
        let Some(rig) = rig("input") else { return };
        let (id, known) = rig.agent(&rig.directory.clone()).await;
        rig.daemon.agent_input(&id, "salam, dünya;").await.expect("typed");
        rig.daemon.agent_input(&id, "-x\u{7f}\u{1}\u{1b}[A\u{1b}[5~y\u{1b}[Z\u{1b}\r").await.expect("typed");
        let typed = "salam, dünya;-x\u{7f}\u{1}\u{1b}[A\u{1b}[5~y\u{1b}[Z\u{1b}\r";
        assert_eq!(rig.typed(&known, "\u{1b}\r").await, typed);
        assert!(rig.daemon.agent_input(&id, "").await.is_err());
        assert!(rig.daemon.agent_input("nobody", "x").await.is_err());
    }

    #[tokio::test]
    async fn a_failed_agent_starts_again_on_its_branch_or_closes() {
        let Some(rig) = rig("failed") else { return };
        let checkout = rig.directory.join("work");
        repo(&checkout);
        let (failed, known) = rig.agent(&checkout).await;
        let pane = known.pane.clone().unwrap().pane;
        hook(&rig.daemon, &failed, "StopFailure", &checkout, json!({ "error": "overloaded" }), pane, None).await;
        rig.daemon.answer_agent(&failed, Some("Start again"), None, None).await.expect("started again");
        assert!(rig.daemon.sessions.get(&failed).await.is_none() && !alive(&known).await);
        let all = rig.daemon.sessions.all().await;
        let [(new, again)] = all.as_slice() else { panic!("{} sessions", all.len()) };
        assert_eq!((&again.cwd, &again.live.branch), (&known.cwd, &known.live.branch));
        assert!(String::from_utf8_lossy(&rig.file("args", again)).contains("overloaded"));

        let pane = again.pane.clone().unwrap().pane;
        hook(&rig.daemon, new, "StopFailure", &checkout, json!({ "error": "overloaded" }), pane, None).await;
        rig.daemon.answer_agent(new, Some("Close"), None, None).await.expect("closed");
        assert!(rig.daemon.sessions.all().await.is_empty() && !alive(again).await);
    }

    #[tokio::test]
    async fn an_agent_that_went_elsewhere_with_cd_starts_again_in_its_own_folder() {
        let Some(rig) = rig("cd") else { return };
        let checkout = rig.directory.join("work");
        repo(&checkout);
        let vault = rig.directory.join("Obsidian Vault");
        std::fs::create_dir_all(&vault).unwrap();
        let (failed, known) = rig.agent(&checkout).await;
        let pane = known.pane.clone().unwrap().pane;
        // Its last turn logged in the vault: `cd` there, then the API failed.
        hook_after_cd(&rig.daemon, &failed, "PreToolUse", &checkout, &vault, json!({}), pane.clone(), None).await;
        let error = json!({ "error": "server_error" });
        hook_after_cd(&rig.daemon, &failed, "StopFailure", &checkout, &vault, error, pane, None).await;
        let listed = rig.daemon.sessions.get(&failed).await.unwrap();
        assert_eq!((&listed.cwd, &listed.live.cwd, &listed.live.project), (&known.cwd, &known.live.cwd, &known.live.project));

        rig.daemon.answer_agent(&failed, Some("Start again"), None, None).await.expect("started again");
        let all = rig.daemon.sessions.all().await;
        let [(_, again)] = all.as_slice() else { panic!("{} sessions", all.len()) };
        assert_eq!(Path::new(&again.cwd), checkout);
    }

    /// A hub whose root is missing, with a bare repo on the disk for its remote.
    fn hub_to_clone(directory: &Path) -> PathBuf {
        let source = directory.join("source");
        repo(&source);
        run(directory, &["clone", "-q", "--bare", "source", "remote.git"]);
        let root = directory.join("code/Recipes");
        let note = directory.join("vault/02 Projects/Recipes");
        std::fs::create_dir_all(&note).unwrap();
        let front = format!("---\nroot: {}\nrepos: []\nremote: {}\n---\n", root.display(), directory.join("remote.git").display());
        std::fs::write(note.join("Recipes.md"), front).unwrap();
        root
    }

    #[tokio::test]
    async fn a_missing_root_is_cloned_and_one_ready_says_the_agent_is_open() {
        let Some(rig) = rig("clone") else { return };
        let root = hub_to_clone(&rig.directory);
        let listed: Value = serde_json::from_str(&rig.daemon.hubs_list().await.unwrap()).unwrap();
        assert_eq!((&listed["repos"][0]["name"], &listed["repos"][0]["present"]), (&json!("Recipes"), &json!(false)));
        let (events, _) = rig.daemon.state.subscribe(Some(vec!["events".to_owned()]), None);
        assert_eq!(rig.start(json!({ "repo": "Recipes" })).await, json!({ "cloning": true }));
        assert!(rig.daemon.agent_start(json!({ "repo": "Recipes" }).as_object().unwrap()).await.is_err(), "cloned once");

        let next = || tokio::time::timeout(Duration::from_secs(30), events.next());
        let crate::daemon::state::Msg::Change(change) = next().await.expect("ready") else { panic!("a change") };
        let event: Event = serde_json::from_value(change.item.value).unwrap();
        assert!(root.join(".git").is_dir() && root.join("readme").is_file());
        assert_eq!((event.kind, event.text.as_str()), (EventKind::Ready, "Otto opened an agent in Recipes"));
        let id = event.route.strip_prefix("otto://agent/m1/").expect("a route").to_owned();
        assert_eq!(rig.daemon.sessions.get(&id).await.unwrap().cwd, root.to_string_lossy());
        assert!(tokio::time::timeout(Duration::from_secs(3), events.next()).await.is_err(), "one ready");
    }

    #[tokio::test]
    async fn a_relayed_start_opens_here_and_says_ready() {
        let Some(rig) = rig("relayed") else { return };
        let folder = rig.directory.clone();
        let relay: Relay = serde_json::from_value(json!({
            "kind": "agent", "fromMacId": "m2", "fromMac": "Other", "createdAt": 1,
            "text": json!({ "path": folder.to_string_lossy() }).to_string(),
        }))
        .unwrap();
        rig.daemon.open_relayed(&relay).await;
        assert_eq!(rig.daemon.sessions.all().await.len(), 1);
        assert!(rig.daemon.state.get("events", Some("m1"), "m1").is_some());
    }
}
