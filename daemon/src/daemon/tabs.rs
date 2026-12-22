//! The tabs agents are shown in, as an agent sees and arranges them (`docs/protocol` → Tabs): `otto mcp`'s `tab_*`
//! tools. A tab's title and the group it was put in are the session's own, in `/live`, so every app shows them and they
//! go on past `/clear`. Bringing a tab to the front and closing it alone are the desktop window's: they are passed to it
//! over the connection it holds open (`Request::Window`), and refused, with the reason, when there is none.

use super::Daemon;
use super::ask::shortened;
use super::manager::{Agent, closest, key, matching, names};
use crate::log::log;
use crate::protocol::{LiveSession, Repo, Tab};
use crate::socket::{Connection, Reply, TabAction, TabCall};
use anyhow::{Context, Result, bail};
use serde_json::{Map, Value, json};
use std::collections::HashMap;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::{mpsc, oneshot};

/// A tab's title, at most.
const NAME_LENGTH: usize = 80;
/// How long a window is given to say what it did.
const WINDOW_WAIT: Duration = Duration::from_secs(3);
/// How many characters of an id name its agent.
const ID_LEAST: usize = 8;

/// What a window is asked: the order's id, and the tab.
struct Order {
    id: u64,
    action: TabAction,
    mac_id: String,
    session_id: String,
}

/// The desktop windows open on this computer.
#[derive(Default)]
pub struct Windows(std::sync::Mutex<Open>);

#[derive(Default)]
struct Open {
    next: u64,
    windows: HashMap<u64, mpsc::UnboundedSender<Arc<Order>>>,
    /// The orders not answered yet; an answer is what kept the window from it, if anything.
    waiting: HashMap<u64, oneshot::Sender<Option<String>>>,
}

impl Windows {
    fn lock(&self) -> std::sync::MutexGuard<'_, Open> {
        self.0.lock().unwrap_or_else(std::sync::PoisonError::into_inner)
    }

    fn join(&self) -> (Joined<'_>, mpsc::UnboundedReceiver<Arc<Order>>) {
        let (sender, orders) = mpsc::unbounded_channel();
        let mut open = self.lock();
        open.next += 1;
        let id = open.next;
        open.windows.insert(id, sender);
        (Joined(self, id), orders)
    }

    /// Asks the open windows for `action`; an error says why it was not done.
    async fn ask(&self, action: TabAction, mac_id: String, session_id: String) -> Result<()> {
        let (id, answer) = {
            let mut open = self.lock();
            open.next += 1;
            let id = open.next;
            let order = Arc::new(Order { id, action, mac_id, session_id });
            open.windows.retain(|_, window| window.send(order.clone()).is_ok());
            if open.windows.is_empty() {
                bail!("no window of Otto's desktop app is open on this computer");
            }
            let (sender, answer) = oneshot::channel();
            open.waiting.insert(id, sender);
            (id, answer)
        };
        let answer = tokio::time::timeout(WINDOW_WAIT, answer).await;
        self.lock().waiting.remove(&id);
        match answer {
            Ok(Ok(None)) => Ok(()),
            Ok(Ok(Some(problem))) => bail!("{problem}"),
            _ => bail!("the window of Otto's desktop app did not answer"),
        }
    }

    /// A window's answer to the order `id`.
    pub(super) fn answered(&self, id: u64, problem: Option<String>) {
        if let Some(waiting) = self.lock().waiting.remove(&id) {
            let _ = waiting.send(problem);
        }
    }
}

/// A window's place among the open ones, given up when its connection ends.
struct Joined<'a>(&'a Windows, u64);

impl Drop for Joined<'_> {
    fn drop(&mut self) {
        self.0.lock().windows.remove(&self.1);
    }
}

/// Who calls a tab tool.
pub struct Asker {
    /// The session, by its tool call or its environment.
    pub session_id: String,
    pub is_otto: bool,
}

/// The group an agent is in by where it works.
fn own_group(live: &LiveSession) -> Repo {
    live.repo.clone().unwrap_or_else(|| Repo { hub: live.project.clone(), name: live.project.clone(), path: live.cwd.clone() })
}

/// The group its tab is shown in.
fn shown_group(live: &LiveSession) -> Repo {
    live.tab.as_ref().and_then(|tab| tab.group.clone()).unwrap_or_else(|| own_group(live))
}

/// A group's own name in its project: "Otto · app" is app, a hub's own folder its last part.
fn group_name(repo: &Repo) -> String {
    match repo.name.split_once(" · ") {
        Some((_, part)) if !part.is_empty() => part.to_owned(),
        _ => last_part(&repo.path).to_owned(),
    }
}

fn last_part(path: &str) -> &str {
    path.trim_end_matches('/').rsplit('/').next().unwrap_or(path)
}

fn said(agent: &Agent) -> String {
    let group = shown_group(&agent.live);
    let place = match &agent.computer {
        Some(computer) => format!("{} on {computer}", group.name),
        None => group.name,
    };
    format!("«{}» ({place}, {})", agent.name(), agent.session_id)
}

/// The one agent `query` names, by its id (or its start) or a title; several are refused, listed.
fn pick<'a>(agents: &'a [Agent], query: &str) -> Result<&'a Agent> {
    let query = query.trim();
    let wanted = key(query);
    let titles = |agent: &Agent| {
        let live = &agent.live;
        let tab = live.tab.as_ref().and_then(|tab| tab.name.clone());
        [tab, live.name.clone(), live.title.clone()].into_iter().flatten().collect::<Vec<_>>()
    };
    let by_id = |agent: &Agent| agent.session_id == query;
    let by_start = |agent: &Agent| query.len() >= ID_LEAST && agent.session_id.starts_with(query);
    let shown = |agent: &Agent| !wanted.is_empty() && key(agent.name()) == wanted;
    let titled = |agent: &Agent| !wanted.is_empty() && titles(agent).iter().any(|title| key(title) == wanted);
    let holds = |agent: &Agent| titles(agent).iter().any(|title| names(title, query));
    let tiers: [&dyn Fn(&Agent) -> bool; 5] = [&by_id, &by_start, &shown, &titled, &holds];
    for tier in tiers {
        let found: Vec<&Agent> = agents.iter().filter(|agent| tier(agent)).collect();
        match found.as_slice() {
            [] => {}
            [one] => return Ok(one),
            several => {
                let list: Vec<String> = several.iter().map(|agent| said(agent)).collect();
                bail!("«{query}» fits {} agents; name one by its id: {}", several.len(), list.join("; "));
            }
        }
    }
    bail!("no open agent «{query}»; tab_list lists them")
}

impl Daemon {
    /// A desktop window, until it closes: what is asked of its tabs goes to it, one line each.
    pub(super) async fn window(&self, connection: &mut Connection) -> Result<()> {
        let (_joined, mut orders) = self.windows.join();
        loop {
            tokio::select! {
                () = connection.closed() => return Ok(()),
                order = orders.recv() => {
                    let Some(order) = order else { return Ok(()) };
                    let reply = Reply::Tab {
                        id: order.id,
                        action: order.action,
                        mac_id: order.mac_id.clone(),
                        session_id: order.session_id.clone(),
                    };
                    connection.reply(&reply).await?;
                }
            }
        }
    }

    /// A `tab_*` tool: what was done, in words (`tab_list`: JSON); an error says why nothing was.
    pub(super) async fn tabs(self: &Arc<Self>, asker: Asker, call: TabCall) -> Result<String> {
        let (agents, missing) = self.open_agents().await;
        let target = |agent: &Option<String>| -> Result<Agent> {
            match agent.as_deref().map(str::trim).filter(|agent| !agent.is_empty()) {
                Some(query) => pick(&agents, query).cloned().map_err(|error| match &missing {
                    Some(missing) => error.context(format!("({missing})")),
                    None => error,
                }),
                None => {
                    let own = agents.iter().find(|agent| agent.session_id == asker.session_id);
                    own.cloned().context("this session has no tab of its own; name the agent, by its id or title")
                }
            }
        };
        match call {
            TabCall::List => Ok(self.tab_list(&agents, missing.as_deref(), &asker).to_string()),
            TabCall::Rename { agent, name } => {
                let agent = target(&agent)?;
                let kept = self.on_its_computer(&agent, "agentRename", &[("name", &name)]).await?;
                Ok(match kept.filter(|_| !name.trim().is_empty()) {
                    Some(kept) => format!("Renamed: {} is now «{kept}», in every app.", said(&agent)),
                    None => format!("Renamed: {} has its own title back.", said(&agent)),
                })
            }
            TabCall::Move { agent, to } => {
                let agent = target(&agent)?;
                let place = self.on_its_computer(&agent, "agentPlace", &[("to", &to)]).await?.unwrap_or_default();
                Ok(format!("Moved: {} is shown in {place}. Its folder and branch are as they were.", said(&agent)))
            }
            TabCall::Focus { agent } => {
                let agent = target(&agent)?;
                self.ask_window(&agent, TabAction::Focus).await.context("not brought to the front")?;
                Ok(format!("{} is in front in the desktop app.", said(&agent)))
            }
            TabCall::Close { agent, end: false } => {
                let agent = target(&agent)?;
                self.ask_window(&agent, TabAction::Close).await.context("the tab was not closed, and the agent runs on")?;
                Ok(format!("The tab of {} is closed in the desktop app; the agent runs on.", said(&agent)))
            }
            TabCall::Close { agent, end: true } => {
                let agent = target(&agent)?;
                let is_known = asker.is_otto || agents.iter().any(|other| other.session_id == asker.session_id);
                if !is_known {
                    bail!("not ended: which agent asks is not known, and an agent does not end itself");
                }
                if agent.session_id == asker.session_id {
                    bail!("not ended: an agent does not end itself. Its tab alone can be closed (without `end`)");
                }
                let left = self.on_its_computer(&agent, "agentClose", &[]).await.context("not ended")?;
                let ended = format!("Ended: {} is in the archive; its worktree and branch stay.", said(&agent));
                Ok(match left {
                    Some(left) => format!("{ended} Left {left}"),
                    None => ended,
                })
            }
        }
    }

    /// The command `name` for `agent`, run here or, for an agent of another computer, there.
    async fn on_its_computer(self: &Arc<Self>, agent: &Agent, name: &str, args: &[(&str, &str)]) -> Result<Option<String>> {
        let mut all: Map<String, Value> = args.iter().map(|(key, value)| ((*key).to_owned(), json!(value))).collect();
        all.insert("sessionId".to_owned(), json!(agent.session_id));
        match &agent.computer {
            Some(computer) => self.relay_command(computer, name, all).await,
            None => self.run_command(name, &all, None).await,
        }
    }

    async fn ask_window(&self, agent: &Agent, action: TabAction) -> Result<()> {
        let mac_id = match &agent.computer {
            Some(computer) => self.mac_named(computer).await?.0,
            None => self.mac.id.clone(),
        };
        self.windows.ask(action, mac_id, agent.session_id.clone()).await
    }

    fn tab_list(&self, agents: &[Agent], missing: Option<&str>, asker: &Asker) -> Value {
        let rows: Vec<Value> = agents
            .iter()
            .map(|agent| {
                let live = &agent.live;
                let group = shown_group(live);
                let mut row = json!({
                    "sessionId": agent.session_id,
                    "title": agent.name(),
                    "project": group.hub,
                    "group": group_name(&group),
                    "state": live.state,
                    "status": live.status,
                    "about": live.about,
                    "account": live.alias,
                    "branch": live.branch,
                    "computer": agent.computer.clone().unwrap_or_else(|| self.mac.name()),
                    "parent": live.parent,
                    "you": (agent.session_id == asker.session_id).then_some(true),
                });
                if let Value::Object(fields) = &mut row {
                    fields.retain(|_, value| !value.is_null());
                }
                row
            })
            .collect();
        let mut answer = json!({ "agents": rows });
        if let Some(missing) = missing {
            answer["note"] = json!(missing);
        }
        answer
    }

    /// `agentRename`: the title of the session's tab, the one kept; an empty one gives its own back (`None`).
    pub(super) async fn rename_tab(&self, session_id: &str, name: &str) -> Result<Option<String>> {
        let name = shortened(&name.split_whitespace().collect::<Vec<_>>().join(" "), NAME_LENGTH);
        let name = Some(name).filter(|name| !name.is_empty());
        self.change_tab(session_id, |tab| tab.name.clone_from(&name)).await?;
        log!("tabs: {session_id} is titled {}", name.as_deref().unwrap_or("as it was"));
        Ok(name)
    }

    /// `agentPlace`: the session's tab goes to the group `to` names — a repo of the hubs or a group an agent of this
    /// computer is in, by its name or folder; an empty one takes it back to its own. The group it is shown in.
    pub(super) async fn place_tab(&self, session_id: &str, to: &str) -> Result<String> {
        let known = self.sessions.get(session_id).await.context("the daemon does not know this session")?;
        let own = own_group(&known.live);
        let to = to.trim();
        let group = if to.is_empty() { own.clone() } else { self.group_named(to).await? };
        let placed = Some(group.clone()).filter(|group| group.path != own.path);
        self.change_tab(session_id, |tab| tab.group.clone_from(&placed)).await?;
        log!("tabs: {session_id} is shown in {}", group.name);
        Ok(match placed {
            Some(group) => format!("{} ({})", group.name, group.path),
            None => format!("{} ({}), its own group", group.name, group.path),
        })
    }

    async fn change_tab(&self, session_id: &str, change: impl FnOnce(&mut Tab)) -> Result<()> {
        if self.sessions.get(session_id).await.is_none() {
            bail!("the daemon does not know this session");
        }
        self.sessions
            .update(session_id, |known| {
                let mut tab = known.live.tab.take().unwrap_or_default();
                change(&mut tab);
                known.live.tab = Some(tab).filter(|tab| *tab != Tab::default());
            })
            .await;
        Ok(())
    }

    async fn group_named(&self, query: &str) -> Result<Repo> {
        let offered = self.host.repos();
        let repo = |repo: &crate::project::Offered| Repo {
            hub: repo.hub.clone(),
            name: repo.name.clone(),
            path: super::home_relative(&repo.folder.to_string_lossy()),
        };
        let mut groups: Vec<Repo> = offered.iter().map(repo).collect();
        for (_, known) in self.sessions.all().await {
            let own = own_group(&known.live);
            if !groups.iter().any(|group| group.path == own.path) {
                groups.push(own);
            }
        }
        let wanted = key(query);
        let folder = super::expand(query);
        let mut found: Vec<Repo> = groups.iter().filter(|group| super::expand(&group.path) == folder).cloned().collect();
        if found.is_empty() {
            found = matching(&offered, query).into_iter().map(repo).collect();
        }
        if found.is_empty() {
            let is_named = |group: &&Repo| [&group.hub, &group.name, last_part(&group.path)].iter().any(|name| key(name) == wanted);
            found = groups.iter().filter(is_named).cloned().collect();
        }
        match found.as_slice() {
            [one] => Ok(one.clone()),
            [] => match closest(&offered, query) {
                near if near.is_empty() => bail!("no group {query}"),
                near => bail!("no group {query}; the closest projects: {}", near.join(", ")),
            },
            several => {
                let list: Vec<String> = several.iter().map(|group| format!("{} ({})", group.name, group.path)).collect();
                bail!("{query} fits {} groups; name one, by its folder if need be: {}", several.len(), list.join("; "))
            }
        }
    }
}

#[cfg(test)]
#[path = "tabs_tests.rs"]
mod tests;
