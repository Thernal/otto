//! The agents' tabs: one cmux workspace for each agent of this Mac that runs in tmux, kept in step with the daemon's
//! local link (`live`, `assistant`) — opened as an agent appears, wherever it was started, closed as it ends.
//!
//! - Titled `Project/part` (`look.rs`), opened in the agent's folder (cmux shows its path and branch), running
//!   `otto dashboard attach` for its tmux window.
//! - Its state is the workspace's colour, its words and the agent's name the description. «Needs you» also leaves a
//!   cmux notification (no banner: the phone has already pushed).
//! - A tab whose state changes moves to the top, so the sidebar lists what changed last first.
//! - A tab the owner closes stays closed until its agent's state changes.
//! - Otto's chat (the workspace a running `otto chat` registered) is coloured by Otto's own state.
//!
//! What cmux itself holds decides (`Census`), never a tmux read that failed or came back empty: a tab is closed once
//! its workspace is gone from cmux; a workspace showing an agent — its terminal attached to the agent's tmux session —
//! that no tab holds is taken back; a second one showing the same agent is closed, so an agent has one tab. A tab
//! runs `attach` with `exec`, so it closes by itself when its tmux session goes, and leaves no bare shell behind. An
//! agent ends only once it has been gone from the daemon's panes for `GONE_AFTER`: a daemon that has just restarted
//! names none for a moment. Closing never takes the owner's own terminals: a workspace that holds more than the
//! agent's loses only the agent's terminal.
//!
//! One process at a time keeps them (`bridge.lock`): any `otto chat` or Dock panel in cmux can, and the next takes
//! over when it goes. What it opened is kept in `tabs.json`; a new run keeps the tabs that still show their agent and
//! opens the rest again (after cmux restarts, its restored workspaces are bare shells).

use super::attach::session_name;
use super::look::{self, Look};
use super::rename::{self, Names};
use super::{Cmux, dir, expand, hold, log, otto_line};
use crate::protocol::{Assistant, LiveSession};
use crate::socket::{Call, Reply, Request, SessionPane};
use anyhow::{Context, Result, bail};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::collections::{BTreeMap, HashMap, HashSet};
use std::path::PathBuf;
use std::sync::Mutex;
use std::time::{Duration, Instant};

/// How often cmux and the daemon's panes are looked at: the owner may have closed a tab.
const TICK: Duration = Duration::from_secs(5);
/// An agent gone from the daemon's panes this long has ended: a daemon that has just restarted names none at first.
const GONE_AFTER: Duration = Duration::from_secs(15);
/// A burst of changes is one pass.
const SETTLE: Duration = Duration::from_millis(300);
/// The daemon is tried again this long after it went.
const RETRY: Duration = Duration::from_secs(3);
/// Another process keeps the tabs: the lock is tried again this often.
const LOCK_TRY: Duration = Duration::from_secs(10);
/// Otto's tab's description changes at most this often while it works.
const CHAT_DESCRIBED_EVERY: Duration = Duration::from_secs(5);
/// A daemon that refused `panes` (an older one, which logs each refusal) is asked again only after this long.
const PANES_REFUSED_WAIT: Duration = Duration::from_secs(60);

/// What the bridge in this process does, in a few words, for the Load screen.
static STATUS: Mutex<Option<String>> = Mutex::new(None);

pub fn status() -> Option<String> {
    STATUS.lock().ok().and_then(|status| status.clone())
}

fn set_status(text: impl Into<String>) {
    if let Ok(mut status) = STATUS.lock() {
        *status = Some(text.into());
    }
}

fn lock_path() -> PathBuf {
    dir().join("bridge.lock")
}

fn tabs_path() -> PathBuf {
    dir().join("tabs.json")
}

/// Keeps the tabs whenever no other process does: for as long as this process runs.
pub async fn keep() {
    if !super::inside() {
        return;
    }
    let Ok(cmux) = Cmux::find() else { return };
    loop {
        match hold(&lock_path()) {
            Some(lock) => {
                log("bridge: keeps the tabs");
                if let Err(error) = run(&cmux).await {
                    log(&format!("bridge: {error:#}"));
                }
                drop(lock);
            }
            None => set_status("tabs kept by another pane"),
        }
        tokio::time::sleep(LOCK_TRY).await;
    }
}

/// `otto dashboard bridge`: the tabs kept in this terminal, for a look at what it does (`cmux.log`).
pub async fn foreground() -> Result<()> {
    if !super::inside() {
        bail!("run it in a cmux terminal: cmux takes commands only from its own terminals");
    }
    let cmux = Cmux::find()?;
    let Some(_lock) = hold(&lock_path()) else { bail!("another otto keeps the tabs (an `otto chat` or the Dock's panel)") };
    println!("Keeping the agents' tabs; what happens is in {}.", dir().join("cmux.log").display());
    run(&cmux).await
}

/// The bridge, until the lock's holder goes: connects to the daemon again whenever it goes.
async fn run(cmux: &Cmux) -> Result<()> {
    let mut tabs = Tabs::load();
    // The same failure is logged once, not at every pass.
    let mut failed: Option<String> = None;
    loop {
        let mut feed = match Feed::connect().await {
            Ok(feed) => feed,
            Err(error) => {
                set_status("waiting for Otto's daemon");
                let text = format!("{error:#}");
                if failed.as_ref() != Some(&text) {
                    log(&format!("bridge: {text}"));
                }
                failed = Some(text);
                tokio::time::sleep(RETRY).await;
                continue;
            }
        };
        let mut due = Some(tokio::time::Instant::now());
        let mut tick = tokio::time::interval(TICK);
        loop {
            let settle = async {
                match due {
                    Some(at) => tokio::time::sleep_until(at).await,
                    None => std::future::pending().await,
                }
            };
            tokio::select! {
                changed = feed.next() => match changed {
                    Ok(true) => { due.get_or_insert_with(|| tokio::time::Instant::now() + SETTLE); }
                    Ok(false) => {}
                    Err(error) => {
                        log(&format!("bridge: the daemon's link went: {error:#}"));
                        break;
                    }
                },
                _ = tick.tick() => {
                    due.get_or_insert_with(tokio::time::Instant::now);
                }
                () = settle => {
                    due = None;
                    let (sessions, assistant) = (feed.sessions(), feed.assistant());
                    match tabs.sync(cmux, &sessions, assistant.as_ref()).await {
                        Ok(()) => {
                            failed = None;
                            set_status(format!("tabs kept here · {} agent{}", tabs.open(), if tabs.open() == 1 { "" } else { "s" }));
                        }
                        Err(error) => {
                            let text = format!("{error:#}");
                            if failed.as_ref() != Some(&text) {
                                log(&format!("bridge: {text}"));
                            }
                            set_status(format!("tabs: {text}"));
                            failed = Some(text);
                        }
                    }
                    tabs.save();
                }
            }
        }
        tokio::time::sleep(RETRY).await;
    }
}

/// The daemon's `live` and `assistant` items, as its local link has them.
struct Feed {
    call: Call,
    mac_id: String,
    items: HashMap<(String, Option<String>, String), Value>,
}

impl Feed {
    async fn connect() -> Result<Self> {
        let topics = Some(vec!["live".to_owned(), "assistant".to_owned()]);
        let call = Call::start(&Request::Subscribe { topics, since: None }).await?;
        let mut feed = Self { call, mac_id: String::new(), items: HashMap::new() };
        // `hello` first, then the snapshot.
        while !feed.snapshot_seen() {
            feed.next().await?;
        }
        if feed.mac_id.is_empty() {
            bail!("the daemon named no computer");
        }
        Ok(feed)
    }

    fn snapshot_seen(&self) -> bool {
        self.items.contains_key(&(String::new(), None, String::new()))
    }

    /// The next reply: whether it changed an item.
    async fn next(&mut self) -> Result<bool> {
        match self.call.next().await? {
            Some(Reply::Hello { mac_id, .. }) => {
                self.mac_id = mac_id;
                Ok(false)
            }
            Some(Reply::Snapshot { items, .. }) => {
                self.items.clear();
                // A mark that the whole truth came, however empty.
                self.items.insert((String::new(), None, String::new()), Value::Null);
                for item in items {
                    self.items.insert((item.topic, item.mac_id, item.key), item.value);
                }
                Ok(true)
            }
            Some(Reply::Change { topic, mac_id, key, value, .. }) => {
                let at = (topic, mac_id, key);
                if value.is_null() {
                    self.items.remove(&at);
                } else {
                    self.items.insert(at, value);
                }
                Ok(true)
            }
            Some(Reply::Ping { .. }) => Ok(false),
            Some(Reply::Error { message }) => bail!("{message}"),
            Some(_) => Ok(false),
            None => bail!("the daemon closed the link"),
        }
    }

    /// This Mac's live sessions, by id.
    fn sessions(&self) -> HashMap<String, LiveSession> {
        let own = Some(self.mac_id.clone());
        self.items
            .iter()
            .filter(|((topic, mac, _), _)| topic == "live" && *mac == own)
            .filter_map(|((_, _, key), value)| Some((key.clone(), serde_json::from_value(value.clone()).ok()?)))
            .collect()
    }

    /// This Mac's Otto.
    fn assistant(&self) -> Option<Assistant> {
        let value = self.items.get(&("assistant".to_owned(), Some(self.mac_id.clone()), "assistant".to_owned()))?;
        serde_json::from_value(value.clone()).ok()
    }
}

/// Every live session that runs in a tmux pane, by the daemon.
pub(super) async fn panes() -> Result<Vec<SessionPane>> {
    let mut call = Call::start(&Request::Panes).await?;
    match call.next().await? {
        Some(Reply::Panes { panes }) => Ok(panes),
        Some(Reply::Error { message }) => bail!("{message}"),
        // A daemon that cannot read the request closes the connection unanswered.
        None => bail!("the daemon names no panes — it is older than this otto: `otto install` this one, which restarts it"),
        Some(other) => bail!("unexpected reply to panes: {other:?}"),
    }
}

/// What an agent's tab should show.
#[derive(Debug, Clone, PartialEq)]
struct Want {
    socket: String,
    pane: String,
    cwd: String,
    title: String,
    description: String,
    look: Look,
    /// When it entered its state, for the order tabs open in.
    since: i64,
}

/// The tabs an agent each: of the panes the daemon names, those whose session is live on this Mac; of two sessions in
/// one pane, the one updated last. Named as the owner named its folder, if they did (`rename.rs`).
fn wanted(panes: &[SessionPane], sessions: &HashMap<String, LiveSession>, names: &Names) -> BTreeMap<String, Want> {
    let mut wants: BTreeMap<String, (i64, Want)> = BTreeMap::new();
    for pane in panes {
        let Some(live) = sessions.get(&pane.session_id) else { continue };
        let look = Look::of(live);
        let cwd = expand(&live.cwd);
        let own = names.of(&cwd);
        let want = Want {
            socket: pane.socket.clone(),
            pane: pane.pane.clone(),
            title: rename::title(&look::title(live), own.and_then(|name| name.title.as_deref())),
            description: look::description(look, live, own.and_then(|name| name.subtitle.as_deref())),
            cwd,
            look,
            since: live.since.unwrap_or(live.updated_at),
        };
        let key = format!("{} {}", pane.socket, pane.pane);
        if wants.get(&key).is_none_or(|(updated, _)| live.updated_at > *updated) {
            wants.insert(key, (live.updated_at, want));
        }
    }
    wants.into_iter().map(|(key, (_, want))| (key, want)).collect()
}

#[derive(Debug, Clone, Serialize, Deserialize)]
struct Tab {
    socket: String,
    pane: String,
    /// Its workspace; none while the owner has it closed, until the agent's state changes.
    #[serde(default)]
    workspace: Option<String>,
    title: String,
    description: String,
    look: Look,
    /// Since when its agent is gone from the daemon's panes.
    #[serde(skip)]
    gone: Option<Instant>,
}

impl Tab {
    fn of(want: &Want, workspace: Option<String>) -> Self {
        Self {
            socket: want.socket.clone(),
            pane: want.pane.clone(),
            workspace,
            title: want.title.clone(),
            description: want.description.clone(),
            look: want.look,
            gone: None,
        }
    }
}

/// An agent still open in tmux whose tab the owner closed: what its tab showed.
pub struct Untabbed {
    pub title: String,
    pub description: String,
    pub look: Look,
}

/// The agents whose tab the owner closed while they still run — in one of `running`, the daemon's panes as `socket
/// pane` — as `tabs.json` has them: they open again when their state changes, and until then the Load screen lists
/// them.
pub fn untabbed(running: &HashSet<String>) -> Vec<Untabbed> {
    let mut tabs: Vec<Untabbed> = Tabs::load()
        .agents
        .into_iter()
        .filter(|(key, tab)| tab.workspace.is_none() && running.contains(key))
        .map(|(_, tab)| tab)
        .map(|tab| Untabbed { title: tab.title, description: tab.description, look: tab.look })
        .collect();
    tabs.sort_by(|a, b| (&a.title, &a.description).cmp(&(&b.title, &b.description)));
    tabs
}

/// Each agent's tab by its pane (`socket pane`): open, or closed by the owner.
pub fn tabs() -> HashMap<String, bool> {
    Tabs::load().agents.into_iter().map(|(key, tab)| (key, tab.workspace.is_some())).collect()
}

/// Otto's chat tab, as last shown.
#[derive(Default)]
struct Chat {
    workspace: Option<String>,
    look: Option<Look>,
    description: String,
    described: Option<Instant>,
}

#[derive(Default, Serialize, Deserialize)]
struct Tabs {
    #[serde(default)]
    agents: BTreeMap<String, Tab>,
    #[serde(skip)]
    chat: Chat,
    #[serde(skip)]
    saved: Option<Vec<u8>>,
    /// When the daemon last refused `panes`, and why.
    #[serde(skip)]
    refused: Option<(Instant, String)>,
    /// What a run before left was looked over, once cmux first answered.
    #[serde(skip)]
    adopted: bool,
}

impl Tabs {
    fn load() -> Self {
        std::fs::read(tabs_path()).ok().and_then(|bytes| serde_json::from_slice(&bytes).ok()).unwrap_or_default()
    }

    fn save(&mut self) {
        let Ok(json) = serde_json::to_vec_pretty(self) else { return };
        if self.saved.as_ref() != Some(&json) && crate::paths::write_atomic(&tabs_path(), &json).is_ok() {
            self.saved = Some(json);
        }
    }

    fn open(&self) -> usize {
        self.agents.values().filter(|tab| tab.workspace.is_some()).count()
    }

    /// A new run, with what cmux holds: of the tabs a run before opened, one whose workspace shows a bare shell — cmux
    /// restores its workspaces after a restart without their commands — is closed, one whose workspace is gone
    /// forgotten, and both open again; one closed by the owner opens again too.
    async fn adopt(&mut self, cmux: &Cmux, census: &Census) {
        for (key, tab) in std::mem::take(&mut self.agents) {
            let Some(workspace) = tab.workspace.as_deref().and_then(|handle| census.find(handle)) else { continue };
            if census.bare(workspace, &tab.socket, &session_name(&tab.pane)) {
                if workspace.surfaces.len() == 1 {
                    let _ = cmux.close(&workspace.id).await;
                }
                continue;
            }
            self.agents.insert(key, tab);
        }
    }

    async fn sync(&mut self, cmux: &Cmux, sessions: &HashMap<String, LiveSession>, assistant: Option<&Assistant>) -> Result<()> {
        self.sync_chat(cmux, assistant).await;
        if let Some((at, why)) = &self.refused
            && at.elapsed() < PANES_REFUSED_WAIT
        {
            bail!("{why}");
        }
        let panes = panes().await.inspect_err(|error| self.refused = Some((Instant::now(), format!("{error:#}"))))?;
        self.refused = None;
        let wants = wanted(&panes, sessions, &Names::load());
        let sockets = wants.values().map(|want| want.socket.clone()).chain(self.agents.values().map(|tab| tab.socket.clone())).collect();
        // No word from cmux, and nothing is taken for closed.
        let census = Census::take(cmux, sockets).await?;
        if !self.adopted {
            self.adopt(cmux, &census).await;
            self.adopted = true;
        }
        self.forget_closed(&census);
        self.end_gone(cmux, &census, &wants).await;
        // The oldest change first: each one changed goes to the top, so the latest ends there.
        let mut order: Vec<(&String, &Want)> = wants.iter().collect();
        order.sort_by_key(|(_, want)| want.since);
        for (key, want) in order {
            self.show(cmux, &census, key, want).await;
        }
        Ok(())
    }

    /// A tab whose workspace cmux no longer holds was closed: by the owner, or by itself as its tmux session went.
    fn forget_closed(&mut self, census: &Census) {
        for tab in self.agents.values_mut() {
            if tab.workspace.as_deref().is_some_and(|handle| census.find(handle).is_none()) {
                log(&format!("bridge: {} closed in cmux; it opens again when its state changes", tab.title));
                tab.workspace = None;
            }
        }
    }

    /// An agent gone from the daemon's panes for `GONE_AFTER` has ended and takes its tab: its tmux session killed,
    /// which ends the tab's terminal, and whatever showed it closed.
    async fn end_gone(&mut self, cmux: &Cmux, census: &Census, wants: &BTreeMap<String, Want>) {
        for (key, tab) in &mut self.agents {
            if wants.contains_key(key) {
                tab.gone = None;
            } else {
                tab.gone.get_or_insert_with(Instant::now);
            }
        }
        let ended: Vec<String> =
            self.agents.iter().filter(|(_, tab)| tab.gone.is_some_and(|at| at.elapsed() >= GONE_AFTER)).map(|(key, _)| key.clone()).collect();
        for key in ended {
            let Some(tab) = self.agents.remove(&key) else { continue };
            log(&format!("bridge: {} ended", tab.title));
            let session = session_name(&tab.pane);
            kill_session(&tab.socket, &session).await;
            let mut shown = census.showing(&tab.socket, &session);
            if let Some(own) = tab.workspace.as_deref().and_then(|handle| census.find(handle))
                && !shown.iter().any(|workspace| workspace.id == own.id)
            {
                shown.push(own);
            }
            for workspace in shown {
                close_tab(cmux, census, workspace, &tab.socket, &session).await;
            }
        }
    }

    /// Brings the agent's tab to `want`. Of the workspaces that show the agent one is kept — the one in view, else the
    /// tab's own, else the first — and the rest closed; a workspace no tab held is taken back. None shows it, and one
    /// opens, unless the owner closed it and its state has not changed since.
    async fn show(&mut self, cmux: &Cmux, census: &Census, key: &str, want: &Want) {
        let session = session_name(&want.pane);
        let own = self.agents.get(key).and_then(|tab| tab.workspace.as_deref()).and_then(|handle| census.find(handle));
        let mut shown = census.showing(&want.socket, &session);
        if let Some(own) = own
            && !shown.iter().any(|workspace| workspace.id == own.id)
        {
            shown.insert(0, own);
        }
        let kept = shown.iter().find(|workspace| workspace.selected).copied().or(own).or(shown.first().copied());
        for workspace in shown.iter().filter(|workspace| kept.is_some_and(|kept| kept.id != workspace.id)) {
            log(&format!("bridge: {} had a second tab; closed", want.title));
            close_tab(cmux, census, workspace, &want.socket, &session).await;
        }
        let taken = kept.filter(|kept| own.is_none_or(|own| own.id != kept.id)).map(|kept| kept.id.clone());
        match self.agents.get_mut(key) {
            Some(tab) if kept.is_some() => {
                if let Some(workspace) = taken {
                    log(&format!("bridge: {} taken back", want.title));
                    restyle(cmux, &workspace, want).await;
                    tab.workspace = Some(workspace);
                }
                update(cmux, tab, want).await;
            }
            Some(tab) => {
                if tab.look != want.look
                    && let Some(opened) = open(cmux, want).await
                {
                    *tab = opened;
                } else {
                    (tab.title, tab.description) = (want.title.clone(), want.description.clone());
                }
            }
            None => match taken {
                Some(workspace) => {
                    log(&format!("bridge: {} taken back", want.title));
                    restyle(cmux, &workspace, want).await;
                    self.agents.insert(key.to_owned(), Tab::of(want, Some(workspace)));
                }
                None => {
                    if let Some(tab) = open(cmux, want).await {
                        self.agents.insert(key.to_owned(), tab);
                    }
                }
            },
        }
    }

    async fn sync_chat(&mut self, cmux: &Cmux, assistant: Option<&Assistant>) {
        let workspace = super::layout::registered_chat();
        if workspace != self.chat.workspace {
            self.chat = Chat { workspace, ..Chat::default() };
        }
        let (Some(workspace), Some(assistant)) = (self.chat.workspace.clone(), assistant) else { return };
        let look = Look::of_assistant(assistant.state);
        let description = look::assistant_description(look, assistant.last_line.as_deref());
        if self.chat.look != Some(look) {
            if let Err(error) = cmux.action(&workspace, "set-color", Some(("--color", look.colour()))).await {
                log(&format!("bridge: Otto's tab: {error:#}"));
                return;
            }
            self.chat.look = Some(look);
        } else if self.chat.described.is_some_and(|at| at.elapsed() < CHAT_DESCRIBED_EVERY) {
            return;
        }
        if description != self.chat.description
            && cmux.action(&workspace, "set-description", Some(("--description", &description))).await.is_ok()
        {
            self.chat.description = description;
            self.chat.described = Some(Instant::now());
        }
    }
}

/// A new tab for `want`, on top. Its shell is replaced by `attach` (`exec`): the tab closes as its tmux session goes.
async fn open(cmux: &Cmux, want: &Want) -> Option<Tab> {
    let command = match otto_line(&format!(
        "dashboard attach --socket {} --pane {}",
        crate::daemon::quoted(&want.socket),
        crate::daemon::quoted(&want.pane)
    )) {
        Ok(command) => format!("exec {command}"),
        Err(error) => {
            log(&format!("bridge: {error:#}"));
            return None;
        }
    };
    let cwd = if std::path::Path::new(&want.cwd).is_dir() { want.cwd.clone() } else { crate::accounts::home().display().to_string() };
    let workspace = match cmux.new_workspace(&want.title, &want.description, &cwd, &command, false).await {
        Ok(workspace) => workspace,
        Err(error) => {
            log(&format!("bridge: {}: {error:#}", want.title));
            return None;
        }
    };
    log(&format!("bridge: {} opened ({})", want.title, want.look.words()));
    let _ = cmux.action(&workspace, "set-color", Some(("--color", want.look.colour()))).await;
    let _ = cmux.action(&workspace, "move-top", None).await;
    if want.look == Look::NeedsYou {
        notify(cmux, &workspace, want).await;
    }
    Some(Tab::of(want, Some(workspace)))
}

/// A workspace taken back gets the tab's title, description and colour.
async fn restyle(cmux: &Cmux, workspace: &str, want: &Want) {
    let _ = cmux.action(workspace, "rename", Some(("--title", &want.title))).await;
    let _ = cmux.action(workspace, "set-description", Some(("--description", &want.description))).await;
    let _ = cmux.action(workspace, "set-color", Some(("--color", want.look.colour()))).await;
}

/// Closes what `workspace` shows of the agent in `session`: the whole workspace when that is all it holds, else only
/// the terminals attached to the agent — never the owner's other terminals there.
async fn close_tab(cmux: &Cmux, census: &Census, workspace: &Workspace, socket: &str, session: &str) {
    if workspace.surfaces.len() <= 1 {
        let _ = cmux.close(&workspace.id).await;
        return;
    }
    for surface in census.attached(workspace, socket, session) {
        let _ = cmux.run(&["close-surface", "--surface", &surface.id, "--workspace", &workspace.id]).await;
    }
}

/// Brings `tab` to what `want` shows; a state that changed moves it to the top. A workspace that refuses is left to
/// the next pass's census: gone from cmux, it is taken as closed.
async fn update(cmux: &Cmux, tab: &mut Tab, want: &Want) {
    let Some(workspace) = tab.workspace.clone() else { return };
    let mut done = Ok(());
    if tab.title != want.title {
        done = done.and(cmux.action(&workspace, "rename", Some(("--title", &want.title))).await);
    }
    if tab.description != want.description {
        done = done.and(cmux.action(&workspace, "set-description", Some(("--description", &want.description))).await);
    }
    if tab.look != want.look {
        done = done.and(cmux.action(&workspace, "set-color", Some(("--color", want.look.colour()))).await);
        done = done.and(cmux.action(&workspace, "move-top", None).await);
        if want.look == Look::NeedsYou {
            notify(cmux, &workspace, want).await;
        } else if tab.look == Look::NeedsYou {
            let _ = cmux.run(&["notify", "--clear", "--workspace", &workspace]).await;
        }
        log(&format!("bridge: {} {} → {}", want.title, tab.look.words(), want.look.words()));
    }
    if let Err(error) = done {
        log(&format!("bridge: {}: {error:#}", tab.title));
    }
    (tab.title, tab.description, tab.look) = (want.title.clone(), want.description.clone(), want.look);
}

/// A cmux notification for an agent that needs the owner: the unread ring and badge, no banner.
async fn notify(cmux: &Cmux, workspace: &str, want: &Want) {
    let args = ["notify", "--workspace", workspace, "--title", &want.title, "--body", &want.description, "--desktop", "false"];
    if let Err(error) = cmux.run(&args).await {
        log(&format!("bridge: notify {}: {error:#}", want.title));
    }
}

/// What cmux holds now — its workspaces and their terminals — and which tmux session each terminal is attached to.
/// A pass goes by it alone: what cmux did not say is not taken for closed.
struct Census {
    workspaces: Vec<Workspace>,
    /// Each tmux client's terminal (`ttys031`), with its socket and session, on the sockets read.
    clients: HashMap<String, (String, String)>,
    /// The sockets whose clients were read.
    read: HashSet<String>,
}

/// A cmux workspace, without the Dock (cmux lists the global Dock's pane under the selected workspace).
#[derive(Debug)]
struct Workspace {
    id: String,
    reference: String,
    selected: bool,
    surfaces: Vec<Surface>,
}

#[derive(Debug)]
struct Surface {
    id: String,
    /// None until its terminal has started.
    tty: Option<String>,
}

impl Census {
    async fn take(cmux: &Cmux, sockets: HashSet<String>) -> Result<Self> {
        let printed = cmux.run(&["--json", "--id-format", "both", "tree", "--all"]).await?;
        let workspaces = parse_tree(&printed)?;
        let (mut clients, mut read) = (HashMap::new(), HashSet::new());
        for socket in sockets {
            let Ok(listed) = tmux(&socket, &["list-clients", "-F", "#{client_tty}\t#{session_name}"]).await else { continue };
            read.insert(socket.clone());
            for line in listed.lines() {
                if let Some((tty, session)) = line.split_once('\t') {
                    clients.insert(tty.trim_start_matches("/dev/").to_owned(), (socket.clone(), session.to_owned()));
                }
            }
        }
        Ok(Self { workspaces, clients, read })
    }

    /// The workspace a handle — its id or its ref — names.
    fn find(&self, handle: &str) -> Option<&Workspace> {
        self.workspaces.iter().find(|workspace| workspace.id == handle || workspace.reference == handle)
    }

    /// The workspaces with a terminal attached to `session` on `socket`.
    fn showing(&self, socket: &str, session: &str) -> Vec<&Workspace> {
        self.workspaces.iter().filter(|workspace| !self.attached(workspace, socket, session).is_empty()).collect()
    }

    /// The workspace's terminals attached to `session` on `socket`.
    fn attached<'a>(&self, workspace: &'a Workspace, socket: &str, session: &str) -> Vec<&'a Surface> {
        workspace
            .surfaces
            .iter()
            .filter(|surface| {
                surface.tty.as_ref().and_then(|tty| self.clients.get(tty)).is_some_and(|(on, name)| on == socket && name == session)
            })
            .collect()
    }

    /// The workspace shows a bare shell where the agent's session should be: its terminals all started, tmux read, and
    /// none attached to `session`.
    fn bare(&self, workspace: &Workspace, socket: &str, session: &str) -> bool {
        self.read.contains(socket)
            && !workspace.surfaces.is_empty()
            && workspace.surfaces.iter().all(|surface| surface.tty.is_some())
            && self.attached(workspace, socket, session).is_empty()
    }
}

/// `cmux --json --id-format both tree --all`: every window's workspaces with their terminals.
fn parse_tree(printed: &str) -> Result<Vec<Workspace>> {
    let tree: Value = serde_json::from_str(printed).context("cmux tree printed no JSON")?;
    let windows = tree["windows"].as_array().context("cmux tree named no windows")?;
    let text = |value: &Value, key: &str| value[key].as_str().unwrap_or_default().to_owned();
    let list = |value: &Value, key: &str| value[key].as_array().cloned().unwrap_or_default();
    let workspaces = windows.iter().flat_map(|window| list(window, "workspaces")).map(|workspace| Workspace {
        id: text(&workspace, "id"),
        reference: text(&workspace, "ref"),
        selected: workspace["selected"] == true,
        surfaces: list(&workspace, "panes")
            .iter()
            .filter(|pane| pane.get("dock_scope").is_none_or(Value::is_null))
            .flat_map(|pane| list(pane, "surfaces"))
            .map(|surface| Surface {
                id: text(&surface, "id"),
                tty: surface["tty"].as_str().filter(|tty| !tty.is_empty()).map(str::to_owned),
            })
            .collect(),
    });
    Ok(workspaces.filter(|workspace| !workspace.id.is_empty()).collect())
}

async fn kill_session(socket: &str, session: &str) {
    let _ = tmux(socket, &["kill-session", "-t", &format!("={session}")]).await;
}

async fn tmux(socket: &str, args: &[&str]) -> Result<String> {
    let Some(program) = crate::paths::program("tmux") else { bail!("tmux is not installed") };
    let mut command = tokio::process::Command::from(crate::tmux::command(&program));
    command.arg("-S").arg(socket).args(args).env_remove("TMUX").stdin(std::process::Stdio::null()).kill_on_drop(true);
    let output = tokio::time::timeout(Duration::from_secs(10), command.output()).await??;
    if !output.status.success() {
        bail!("tmux {}: {}", args.first().unwrap_or(&""), String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(String::from_utf8_lossy(&output.stdout).into_owned())
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    fn live(state: &str, updated: i64) -> LiveSession {
        serde_json::from_value(json!({
            "accountId": "a1", "alias": "personal", "project": "Otto CLI", "cwd": "~/Desktop/Projects/Otto/mac",
            "state": state, "name": "Child agents", "since": updated - 5, "updatedAt": updated,
            "repo": {"hub": "Otto", "name": "Otto · mac", "path": "~/Desktop/Projects/Otto/mac"}
        }))
        .unwrap()
    }

    fn pane(session: &str, id: &str) -> SessionPane {
        SessionPane { session_id: session.into(), socket: "/tmp/tmux-501/default".into(), pane: id.into() }
    }

    #[test]
    fn each_live_pane_wants_a_tab_and_the_rest_none() {
        let sessions = HashMap::from([("s1".to_owned(), live("asks", 10)), ("s2".to_owned(), live("working", 20))]);
        // s3 has a pane but is not live here (another Mac's, or ended); s2 runs outside tmux.
        let wants = wanted(&[pane("s1", "%9"), pane("s3", "%4")], &sessions, &Names::default());
        assert_eq!(wants.len(), 1);
        let want = &wants["/tmp/tmux-501/default %9"];
        assert_eq!((want.title.as_str(), want.description.as_str(), want.look), ("Otto/mac", "needs you · Child agents", Look::NeedsYou));
        assert!(want.cwd.ends_with("/Desktop/Projects/Otto/mac") && !want.cwd.starts_with('~'));
        assert_eq!(want.since, 5);
        // The owner's names for its folder, in place of Otto's.
        let mut names = Names::default();
        names.set(&want.cwd, false, Some("part".into()));
        names.set(&want.cwd, true, Some("Mine".into()));
        let named = wanted(&[pane("s1", "%9")], &sessions, &names);
        let want = &named["/tmp/tmux-501/default %9"];
        assert_eq!((want.title.as_str(), want.description.as_str()), ("Otto/part", "needs you · Mine"));
    }

    #[test]
    fn of_two_sessions_in_one_pane_the_latest_has_the_tab() {
        // A `/clear` leaves the old session for a moment beside the new one.
        let sessions = HashMap::from([("old".to_owned(), live("idle", 10)), ("new".to_owned(), live("working", 30))]);
        let wants = wanted(&[pane("old", "%9"), pane("new", "%9")], &sessions, &Names::default());
        assert_eq!(wants.len(), 1);
        assert_eq!(wants.values().next().unwrap().look, Look::Working);
    }

    #[test]
    fn the_tabs_file_keeps_what_was_opened_and_not_what_a_run_saw() {
        let tab = Tab {
            socket: "/tmp/s".into(),
            pane: "%9".into(),
            workspace: Some("W".into()),
            title: "Otto/mac".into(),
            description: "working".into(),
            look: Look::Working,
            gone: Some(Instant::now()),
        };
        let tabs = Tabs { agents: BTreeMap::from([("k".to_owned(), tab)]), adopted: true, ..Tabs::default() };
        let back: Tabs = serde_json::from_slice(&serde_json::to_vec(&tabs).unwrap()).unwrap();
        let tab = &back.agents["k"];
        assert_eq!((tab.workspace.as_deref(), tab.look, tab.gone), (Some("W"), Look::Working, None));
        assert!(!back.adopted);
    }

    /// What `cmux --json --id-format both tree --all` prints, cut to what is read: the Dock's pane listed under the
    /// selected workspace, a terminal not started yet.
    fn tree() -> String {
        json!({"windows": [{"workspaces": [
            {"id": "U-OTTO", "ref": "workspace:4", "selected": false, "panes": [{"surfaces": [{"id": "S-CHAT", "tty": "ttys016"}]}]},
            {"id": "U-MAC", "ref": "workspace:25", "selected": true, "panes": [
                {"surfaces": [{"id": "S-AGENT", "tty": "ttys032"}, {"id": "S-OWN", "tty": "ttys012"}]},
                {"dock_scope": "global", "surfaces": [{"id": "S-DOCK", "tty": null}]}
            ]},
            {"id": "U-ART1", "ref": "workspace:22", "selected": false, "panes": [{"surfaces": [{"id": "S-A1", "tty": "ttys029"}]}]},
            {"id": "U-ART2", "ref": "workspace:14", "selected": false, "panes": [{"surfaces": [{"id": "S-A2", "tty": "ttys025"}]}]},
            {"id": "U-NEW", "ref": "workspace:26", "selected": false, "panes": [{"surfaces": [{"id": "S-NEW", "tty": null}]}]}
        ]}]})
        .to_string()
    }

    fn census() -> Census {
        let socket = "/tmp/tmux-502/default";
        let clients = [("ttys032", "cmux-otto-94"), ("ttys029", "cmux-otto-107"), ("ttys016", "otto-chat-9501")]
            .into_iter()
            .map(|(tty, session)| (tty.to_owned(), (socket.to_owned(), session.to_owned())))
            .collect();
        Census { workspaces: parse_tree(&tree()).unwrap(), clients, read: HashSet::from([socket.to_owned()]) }
    }

    #[test]
    fn the_tree_gives_each_workspace_its_terminals_and_not_the_dock() {
        let workspaces = parse_tree(&tree()).unwrap();
        assert_eq!(workspaces.len(), 5);
        let mac = &workspaces[1];
        assert_eq!((mac.id.as_str(), mac.reference.as_str(), mac.selected), ("U-MAC", "workspace:25", true));
        assert_eq!(mac.surfaces.iter().map(|surface| surface.id.as_str()).collect::<Vec<_>>(), ["S-AGENT", "S-OWN"]);
        assert_eq!(workspaces[4].surfaces[0].tty, None);
        assert!(parse_tree("Error: socket").is_err());
    }

    #[test]
    fn a_workspace_is_found_by_its_id_or_its_ref_and_shows_the_agent_its_terminal_is_attached_to() {
        let census = census();
        let socket = "/tmp/tmux-502/default";
        assert_eq!(census.find("workspace:22").map(|workspace| workspace.id.as_str()), Some("U-ART1"));
        assert_eq!(census.find("U-ART1").map(|workspace| workspace.reference.as_str()), Some("workspace:22"));
        assert!(census.find("workspace:99").is_none());
        let ids = |shown: Vec<&Workspace>| shown.iter().map(|workspace| workspace.id.clone()).collect::<Vec<_>>();
        assert_eq!(ids(census.showing(socket, "cmux-otto-107")), ["U-ART1"]);
        assert_eq!(ids(census.showing(socket, "cmux-otto-94")), ["U-MAC"]);
        assert!(census.showing("/tmp/other", "cmux-otto-94").is_empty(), "another tmux server's session of that name");
        let mac = census.find("U-MAC").unwrap();
        let agent: Vec<_> = census.attached(mac, socket, "cmux-otto-94").iter().map(|surface| surface.id.as_str()).collect();
        assert_eq!(agent, ["S-AGENT"], "the owner's own terminal there is not the agent's");
    }

    #[test]
    fn a_bare_shell_is_told_only_when_every_terminal_started_and_tmux_was_read() {
        let census = census();
        let socket = "/tmp/tmux-502/default";
        assert!(census.bare(census.find("U-ART2").unwrap(), socket, "cmux-otto-107"));
        assert!(!census.bare(census.find("U-ART1").unwrap(), socket, "cmux-otto-107"));
        assert!(!census.bare(census.find("U-NEW").unwrap(), socket, "cmux-otto-5"), "not started yet");
        assert!(!census.bare(census.find("U-ART2").unwrap(), "/tmp/unread", "cmux-otto-107"), "tmux not read");
    }
}
