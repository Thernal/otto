//! The manager's routing (`docs/protocol` → The manager): Otto's tools over the agents — `agent_list`, `agent_route`,
//! `agent_open`, `hubs_find`, `say` — and the note it gets of words the owner gave an agent directly.

use super::ask::shortened;
use super::route::{self, At};
use super::{Daemon, expand, home_relative};
use crate::log::{log, now_ms};
use crate::project::{self, Offered};
use crate::protocol::{LiveSession, Mac, Origin, Say, SayLink};
use anyhow::{Context, Result, bail};
use serde_json::{Map, Value, json};
use std::collections::{BTreeMap, HashMap};
use std::path::{Path, PathBuf};
use std::sync::Arc;
use tokio::sync::Mutex;

/// A computer seen this long ago still runs its agents.
const ONLINE_WITHIN: i64 = 11 * 60 * 1000;
/// Hubs offered for a name none has.
const CLOSEST: usize = 3;
/// How long after a note of an agent's direct words the next ones go without one.
const NOTED_FOR: i64 = 30 * 60 * 1000;
/// How long words Otto typed are waited for in the session's prompt.
const TYPED_FOR: i64 = 10 * 60 * 1000;
/// The characters of the owner's words a note keeps.
const NOTE_LENGTH: usize = 300;
/// The commands a key of a said message may send.
const KEY_COMMANDS: [&str; 6] = ["tell", "agentStart", "agentAnswer", "agentClear", "agentClose", "agentKeys"];
/// Branches that name no piece of work.
const TRUNKS: [&str; 4] = ["main", "master", "develop", "dev"];

/// What tells the owner's own words in an agent from the ones Otto typed there.
#[derive(Default)]
pub struct Seen {
    /// Each session's words Otto typed, not met in its prompt yet, and when.
    typed: Mutex<HashMap<String, Vec<(String, i64)>>>,
    /// When each session's direct words were last noted.
    noted: Mutex<HashMap<String, i64>>,
}

impl Seen {
    /// Otto types `words` into the session: they are not the owner's, and its next direct ones are news again.
    pub(super) async fn typed(&self, session_id: &str, words: &str) {
        let mut typed = self.typed.lock().await;
        typed.entry(session_id.to_owned()).or_default().push((squeezed(words), now_ms()));
        self.noted.lock().await.remove(session_id);
    }

    /// Whether `prompt` holds words Otto typed into the session; met once.
    async fn was_typed(&self, session_id: &str, prompt: &str, now: i64) -> bool {
        let mut typed = self.typed.lock().await;
        let Some(waiting) = typed.get_mut(session_id) else { return false };
        waiting.retain(|(_, at)| now - at < TYPED_FOR);
        let prompt = squeezed(prompt);
        let found = waiting.iter().position(|(words, _)| !words.is_empty() && prompt.contains(words.as_str()));
        found.map(|index| waiting.remove(index)).is_some()
    }

    /// Whether a note is due, which this takes.
    async fn due(&self, session_id: &str, now: i64) -> bool {
        let mut noted = self.noted.lock().await;
        if noted.get(session_id).is_some_and(|at| now - at < NOTED_FOR) {
            return false;
        }
        noted.insert(session_id.to_owned(), now);
        true
    }
}

fn squeezed(text: &str) -> String {
    text.split_whitespace().collect::<Vec<_>>().join(" ")
}

/// An agent open on this computer or another.
#[derive(Debug, Clone)]
pub(super) struct Agent {
    pub(super) session_id: String,
    pub(super) live: LiveSession,
    /// This computer's: its folder; another's: `None`.
    folder: Option<PathBuf>,
    /// Another computer's name.
    pub(super) computer: Option<String>,
    task: Option<String>,
}

impl Agent {
    pub(super) fn name(&self) -> &str {
        self.live.shown_name().or(self.live.title.as_deref()).unwrap_or(&self.live.project)
    }

    /// A session just opened has only its first prompt for a title: its project says more.
    fn name_or_project(&self) -> &str {
        let repo = self.live.repo.as_ref().map(|repo| repo.name.as_str());
        self.live.shown_name().or(repo).unwrap_or(&self.live.project)
    }

    /// The repo of `repos` it works in: on this computer by its folder, a worktree's being its checkout's; on
    /// another by the hub and the folder's name `/live` says.
    fn repo<'a>(&self, repos: &'a [Offered]) -> Option<&'a Offered> {
        let Some(folder) = &self.folder else {
            let held = self.live.repo.as_ref()?;
            let last = Path::new(&held.path).file_name();
            return repos.iter().find(|repo| repo.hub == held.hub && repo.folder.file_name() == last);
        };
        let real = |path: &Path| std::fs::canonicalize(path).unwrap_or_else(|_| path.to_owned());
        let folder = real(folder);
        // A linked worktree sits outside its repo: it counts for the checkout it was made from.
        let checkout = project::checkout(&folder).filter(|checkout| !folder.starts_with(checkout));
        let held = |path: &Path| {
            let inside = repos.iter().filter(|repo| path.starts_with(real(&repo.folder)));
            inside.max_by_key(|repo| repo.folder.components().count())
        };
        match checkout {
            Some(checkout) => held(&checkout),
            None => held(&folder),
        }
    }

    fn row(&self, repos: &[Offered]) -> Value {
        let live = &self.live;
        let mut row = json!({
            "sessionId": self.session_id,
            "name": self.name(),
            "repo": self.repo(repos).map(|repo| repo.name.clone()).or_else(|| live.repo.as_ref().map(|repo| repo.name.clone())),
            "cwd": live.cwd,
            "branch": live.branch,
            "worktree": live.worktree,
            "state": live.state,
            "model": live.model,
            "line": live.last_line,
            "task": self.task,
            "parent": live.parent,
            "origin": live.origin,
            "computer": self.computer,
            "tmux": live.tmux,
        });
        if let Value::Object(fields) = &mut row {
            fields.retain(|_, value| !value.is_null());
        }
        row
    }
}

/// A name as it is compared: its letters and digits, lower case.
pub(super) fn key(text: &str) -> String {
    text.chars().filter(|c| c.is_alphanumeric()).flat_map(char::to_lowercase).collect()
}

/// The repos `query` names: a repo by its name ("Otto · app", "otto app"), else a hub by its name or an alias — all
/// its repos —, else an alias with the repo's part ("GitLance design"), else a folder by its name, else every repo
/// whose hub, aliases and name hold each word.
pub(super) fn matching<'a>(repos: &'a [Offered], query: &str) -> Vec<&'a Offered> {
    let wanted = key(query);
    if wanted.is_empty() {
        return Vec::new();
    }
    let pick = |test: &dyn Fn(&Offered) -> bool| repos.iter().filter(|repo| test(repo)).collect::<Vec<_>>();
    let words: Vec<String> = query.split_whitespace().map(key).filter(|word| !word.is_empty()).collect();
    let tiers: [&dyn Fn(&Offered) -> bool; 5] = [
        &|repo| repo.name != repo.hub && key(&repo.name) == wanted,
        &|repo| key(&repo.hub) == wanted || repo.aliases.iter().any(|alias| key(alias) == wanted),
        &|repo| {
            let part = repo.name.strip_prefix(&repo.hub).map(key).unwrap_or_default();
            !part.is_empty() && repo.aliases.iter().any(|alias| format!("{}{part}", key(alias)) == wanted)
        },
        &|repo| repo.folder.file_name().is_some_and(|name| key(&name.to_string_lossy()) == wanted),
        &|repo| {
            let all = key(&format!("{} {} {}", repo.hub, repo.aliases.join(" "), repo.name));
            words.iter().all(|word| all.contains(word.as_str()))
        },
    ];
    tiers.into_iter().map(pick).find(|found| !found.is_empty()).unwrap_or_default()
}

/// The hubs whose name or an alias is nearest `query`, by the pairs of letters they share.
pub(super) fn closest(repos: &[Offered], query: &str) -> Vec<String> {
    let pairs = |text: &str| {
        let letters: Vec<char> = key(text).chars().collect();
        letters.windows(2).map(|pair| (pair[0], pair[1])).collect::<std::collections::HashSet<_>>()
    };
    let wanted = pairs(query);
    let mut scored: BTreeMap<&str, f64> = BTreeMap::new();
    for repo in repos {
        for name in std::iter::once(&repo.hub).chain(&repo.aliases) {
            let held = pairs(name);
            let shared = wanted.intersection(&held).count();
            let score = 2.0 * shared as f64 / (wanted.len() + held.len()).max(1) as f64;
            let best = scored.entry(&repo.hub).or_default();
            *best = best.max(score);
        }
    }
    let mut scored: Vec<(&str, f64)> = scored.into_iter().filter(|(_, score)| *score > 0.2).collect();
    scored.sort_by(|one, other| other.1.total_cmp(&one.1));
    scored.into_iter().take(CLOSEST).map(|(hub, _)| hub.to_owned()).collect()
}

fn offered(repo: &Offered) -> Value {
    let mut value = json!({
        "hub": repo.hub,
        "name": repo.name,
        "path": home_relative(&repo.folder.to_string_lossy()),
        "present": repo.folder.is_dir(),
        "remote": repo.remote,
    });
    if !repo.aliases.is_empty() {
        value["aliases"] = json!(repo.aliases);
    }
    if let Value::Object(fields) = &mut value {
        fields.retain(|_, value| !value.is_null());
    }
    value
}

/// Whether `text` holds the words of `name`, one after another.
pub(super) fn names(text: &str, name: &str) -> bool {
    let words = |text: &str| {
        let words = text.split(|c: char| !c.is_alphanumeric()).filter(|word| !word.is_empty());
        words.map(str::to_lowercase).collect::<Vec<_>>()
    };
    let (text, name) = (words(text), words(name));
    !name.is_empty() && text.windows(name.len()).any(|part| part == name)
}

/// The one agent whose name or branch `text` says; `None` when none or several are said.
fn named<'a>(agents: &[&'a Agent], text: &str) -> Option<&'a Agent> {
    let said: Vec<&Agent> = agents
        .iter()
        .copied()
        .filter(|agent| {
            let branch = agent.live.branch.as_deref().filter(|branch| !TRUNKS.contains(branch));
            let work = branch.map(|branch| branch.rsplit('/').next().unwrap_or(branch));
            [agent.live.shown_name(), agent.live.name.as_deref(), branch, work].into_iter().flatten().any(|name| names(text, name))
        })
        .collect();
    match said.as_slice() {
        [one] => Some(one),
        _ => None,
    }
}

impl Daemon {
    /// The agents open on this computer and, with the database there, on the others that are online. The second
    /// value says why the others are missing.
    pub(super) async fn open_agents(&self) -> (Vec<Agent>, Option<String>) {
        let mut agents: Vec<Agent> = self
            .sessions
            .all()
            .await
            .into_iter()
            .map(|(session_id, known)| Agent {
                session_id,
                folder: Some(expand(&known.cwd)),
                task: known.task,
                live: known.live,
                computer: None,
            })
            .collect();
        agents.sort_by(|one, other| one.session_id.cmp(&other.session_id));
        let others = async {
            let macs: BTreeMap<String, Mac> = self.firebase.get("macs").await?.unwrap_or_default();
            let mut others = Vec::new();
            for (mac_id, mac) in macs {
                if mac_id == self.mac.id || now_ms() - mac.last_seen_at > ONLINE_WITHIN {
                    continue;
                }
                let live: BTreeMap<String, Value> = self.firebase.get(&format!("live/{mac_id}")).await?.unwrap_or_default();
                // A session in a state this daemon does not know is left out.
                others.extend(live.into_iter().filter_map(|(session_id, value)| {
                    let live = serde_json::from_value(value).ok()?;
                    Some(Agent { session_id, live, folder: None, computer: Some(mac.name.clone()), task: None })
                }));
            }
            anyhow::Ok(others)
        };
        match others.await {
            Ok(others) => {
                agents.extend(others);
                (agents, None)
            }
            Err(error) => (agents, Some(format!("the other computers' agents were not read: {error:#}"))),
        }
    }

    /// `agent_list`: the open agents, of the repos `repo` names when given.
    pub(super) async fn agent_list(&self, repo: Option<&str>) -> Result<Value> {
        let repos = self.host.repos();
        let wanted = match repo {
            Some(query) => {
                let found = matching(&repos, query);
                if found.is_empty() {
                    bail!("no repo {query}; the closest hubs: {}", closest(&repos, query).join(", "));
                }
                Some(found)
            }
            None => None,
        };
        let (agents, missing) = self.open_agents().await;
        let rows: Vec<Value> = agents
            .iter()
            .filter(|agent| wanted.as_ref().is_none_or(|wanted| agent.repo(&repos).is_some_and(|held| wanted.contains(&held))))
            .map(|agent| agent.row(&repos))
            .collect();
        let mut answer = json!({ "agents": rows });
        if let Some(missing) = missing {
            answer["note"] = json!(missing);
        }
        Ok(answer)
    }

    /// `hubs_find`: the repos `query` names, else the closest hubs.
    pub(super) fn hubs_find(&self, query: &str) -> Value {
        let repos = self.host.repos();
        let found: Vec<Value> = matching(&repos, query).into_iter().map(offered).collect();
        if found.is_empty() {
            json!({ "repos": [], "closest": closest(&repos, query) })
        } else {
            json!({ "repos": found })
        }
    }

    /// `agent_open`: `agentStart` with the computer by its name, Opus unless a model is named.
    pub(super) async fn agent_open(self: &Arc<Self>, args: &Value) -> Result<Value> {
        let mut args: Map<String, Value> = args.as_object().cloned().unwrap_or_default();
        args.retain(|_, value| value.as_str().is_some_and(|value| !value.trim().is_empty()));
        if args.contains_key("permissionMode") {
            bail!("a permission mode is the owner's to choose, from an app: open the agent without one");
        }
        if let Some(mac) = args.remove("mac").and_then(|mac| mac.as_str().map(str::to_owned))
            && !self.is_this_mac(&mac)
        {
            args.insert("macId".to_owned(), json!(self.mac_named(&mac).await?.0));
        }
        // A repo named by an alias or loosely: the one it is.
        if let Some(query) = args.get("repo").and_then(Value::as_str) {
            let repos = self.host.repos();
            let found = matching(&repos, query);
            let one = match found.as_slice() {
                [one] => Some(*one),
                several => several.iter().copied().find(|repo| repo.name == repo.hub),
            };
            match one {
                Some(repo) => args.insert("repo".to_owned(), json!(repo.name)),
                None if found.is_empty() => bail!("no repo {query}; the closest hubs: {}", closest(&repos, query).join(", ")),
                None => bail!("{query} is several repos: {}", found.iter().map(|repo| repo.name.as_str()).collect::<Vec<_>>().join(", ")),
            };
        }
        let output = self.agent_start(&args).await?;
        let mut answer: Value = serde_json::from_str(&output)?;
        answer["action"] = json!("opened");
        if let Some(repo) = args.get("repo") {
            answer["repo"] = repo.clone();
        }
        Ok(answer)
    }

    /// `agent_route`: the words to the agent open in the repo; an agent opened with them when none is; with several,
    /// to the one whose name or branch they say, else nothing is sent and the candidates are answered.
    pub(super) async fn agent_route(self: &Arc<Self>, args: &Value) -> Result<Value> {
        let text = |key: &str| args.get(key).and_then(Value::as_str).map(str::trim).filter(|value| !value.is_empty());
        let words = text("text").context("`text` is required")?;
        let repos = self.host.repos();
        if let Some(session_id) = text("sessionId") {
            let (agents, _) = self.open_agents().await;
            let agent = agents.iter().find(|agent| agent.session_id == session_id);
            let agent = agent.with_context(|| format!("no open agent {session_id}"))?;
            return self.send_to(agent, words, &repos).await;
        }
        let query = text("repo").context("`repo` or `sessionId` is required")?;
        let found = matching(&repos, query);
        if found.is_empty() {
            return Ok(json!({ "action": "unknown", "sent": false, "closest": closest(&repos, query) }));
        }
        if found.iter().any(|repo| repo.hub != found[0].hub) {
            return Ok(json!({ "action": "ask", "sent": false, "repos": found.into_iter().map(offered).collect::<Vec<_>>() }));
        }
        let computer = match text("mac") {
            Some(mac) if !self.is_this_mac(mac) => Some(self.mac_named(mac).await?.1.name),
            _ => None,
        };
        let (agents, missing) = self.open_agents().await;
        let open: Vec<&Agent> = agents
            .iter()
            // An agent's own agents work for it, not for the owner.
            .filter(|agent| agent.live.parent.is_none())
            .filter(|agent| text("mac").is_none() || agent.computer == computer)
            .filter(|agent| agent.repo(&repos).is_some_and(|held| found.contains(&held)))
            .collect();
        match open.as_slice() {
            [] => {
                // Not knowing the other computers, an agent there may be missed: one opened here is still wanted.
                let one = match found.as_slice() {
                    [one] => Some(*one),
                    several => several.iter().copied().find(|repo| repo.name == repo.hub),
                };
                let Some(repo) = one else {
                    return Ok(json!({ "action": "ask", "sent": false, "repos": found.into_iter().map(offered).collect::<Vec<_>>() }));
                };
                let mut open = args.clone();
                open["repo"] = json!(repo.name);
                open["message"] = json!(words);
                if let Value::Object(fields) = &mut open {
                    fields.remove("text");
                }
                let mut answer = self.agent_open(&open).await?;
                if let Some(missing) = missing {
                    answer["note"] = json!(missing);
                }
                Ok(answer)
            }
            [one] => self.send_to(one, words, &repos).await,
            several => match named(several, words) {
                Some(one) => self.send_to(one, words, &repos).await,
                None => Ok(json!({
                    "action": "ask",
                    "sent": false,
                    "candidates": several.iter().map(|agent| agent.row(&repos)).collect::<Vec<_>>(),
                })),
            },
        }
    }

    /// Types `words` into the agent at its prompt; busy, away or outside tmux, nothing is sent and the answer says so.
    async fn send_to(&self, agent: &Agent, words: &str, repos: &[Offered]) -> Result<Value> {
        let unsent = |action: &str, why: String| {
            Ok(json!({ "action": action, "sent": false, "why": why, "agent": agent.row(repos) }))
        };
        if let Some(computer) = &agent.computer {
            return unsent("unreachable", format!("it runs on {computer}: words do not reach another computer's agent yet"));
        }
        let known = self.sessions.get(&agent.session_id).await.context("the agent closed meanwhile")?;
        if !known.is_reachable() {
            return unsent("unreachable", "it does not run in tmux".to_owned());
        }
        let state = self.settled_state(&agent.session_id, &known).await;
        if !state.takes_message() {
            return unsent("busy", format!("it is {}: it takes a message once its turn ended", json!(state).as_str().unwrap_or("busy")));
        }
        let cleared = self.type_into_worker(&agent.session_id, words).await?;
        let mut answer = json!({ "action": "sent", "sent": true, "agent": agent.row(repos) });
        if let Some(cleared) = cleared {
            answer["cleared"] = json!(cleared);
        }
        Ok(answer)
    }

    /// `say`: a message of Otto's as a title with its description, in the chat it answers, delivered as `task_post`.
    pub(super) async fn say(&self, args: &Value) -> Result<Value> {
        let mut say = args.clone();
        let task_id = say.as_object_mut().and_then(|say| say.remove("taskId")).and_then(|id| id.as_str().map(str::to_owned));
        let notify = say.as_object_mut().and_then(|say| say.remove("notify")).and_then(|notify| notify.as_bool());
        if let Some(keys) = say.get_mut("keys").and_then(Value::as_array_mut) {
            for key in keys {
                let command = key.get_mut("command").and_then(Value::as_object_mut).context("a key has a `command`")?;
                let name = command.get("name").and_then(Value::as_str).unwrap_or_default();
                if !KEY_COMMANDS.contains(&name) {
                    bail!("a key does not send `{name}`: {}", KEY_COMMANDS.join(", "));
                }
                // The owner taps a key without seeing its args.
                if command.get("args").and_then(|args| args.get("permissionMode")).is_some() {
                    bail!("a key sends no `permissionMode`: the owner chooses it in an app");
                }
                if command.get("macId").and_then(Value::as_str).is_none_or(str::is_empty) {
                    command.insert("macId".to_owned(), json!(self.mac.id));
                }
            }
        }
        if let Value::Object(fields) = &mut say {
            fields.retain(|_, value| !value.is_null() && value.as_str() != Some("") && value.as_array().is_none_or(|list| !list.is_empty()));
        }
        let say: Say = serde_json::from_value(say).context("`say`: a `title`, and `body`, `glyph`, `icon`, `open`, `link`, `keys`")?;
        if say.title.trim().is_empty() || say.title.contains('\n') {
            bail!("`title` is one line");
        }
        let turn = self.assistant.turn.lock().await.clone();
        let thread = task_id.or_else(|| turn.as_ref().and_then(|turn| turn.thread()));
        let profile = turn.as_ref().and_then(|turn| turn.profile()).map(str::to_owned);
        let notify = notify.unwrap_or(true) && self.assistant.pushes_now().await;
        let id = self.post_say(say, thread, profile, notify).await?;
        Ok(json!({ "messageId": id }))
    }

    async fn post_say(&self, say: Say, task_id: Option<String>, profile: Option<String>, notify: bool) -> Result<String> {
        let entry = self.assistant.archive.add_say(say, task_id, profile).await?;
        let title = match &entry.task_id {
            Some(id) => self.tasks.get(id).await.map(|task| task.title).unwrap_or_default(),
            None => String::new(),
        };
        let message = self.chat_message(&entry, title).await;
        self.deliver(&message, notify).await?;
        Ok(entry.id)
    }

    /// The owner's `prompt` in an agent Otto did not type it into: noted in the owner's chat in one folded title. Otto
    /// is not told: it reads the agents when the owner asks, and a line with each next message cost its every turn.
    /// `first`: the session's first prompt.
    pub(super) async fn seen_prompt(&self, session_id: &str, prompt: &str, first: bool) {
        if !self.assistant.is_here() {
            return;
        }
        let now = now_ms();
        let prompt = prompt.trim();
        // Commands, what Claude Code and the daemon put there themselves.
        let own = ["/", "<", "[", "Otto reports ("].iter().any(|start| prompt.starts_with(start));
        if self.seen.was_typed(session_id, prompt, now).await || own || prompt.is_empty() || prompt == "continue" {
            return;
        }
        let Some(known) = self.sessions.get(session_id).await else { return };
        let terminal = known.live.origin == Some(Origin::Terminal);
        // The first words of an agent Otto or an app opened are the ones it was opened with; an agent's own agent
        // hears from its parent.
        if (first && !terminal) || known.live.parent.is_some() || !self.seen.due(session_id, now).await {
            return;
        }
        let agent = Agent { session_id: session_id.to_owned(), folder: None, task: known.task, live: known.live, computer: None };
        let title = if first {
            format!("You opened {} in a terminal", agent.name_or_project())
        } else {
            format!("You told {} directly", agent.name())
        };
        let words = shortened(prompt, NOTE_LENGTH);
        let say = Say {
            title: title.clone(),
            body: Some(words.clone()),
            glyph: None,
            icon: Some(if first { "terminal" } else { "message" }.to_owned()),
            open: None,
            link: Some(SayLink { label: "Open".to_owned(), route: route::agent(&self.mac.id, session_id, At::End) }),
            keys: Vec::new(),
        };
        if let Err(error) = self.post_say(say, None, None, false).await {
            log!("manager: the note of {session_id}'s words not delivered: {error:#}");
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::daemon::agent::tests::{Rig, hook, repo, rig};
    use crate::daemon::{About, ask::Session, assistant::Archive};
    use crate::firebase::Firebase;
    use crate::protocol::{LiveState, Repo};

    fn offer(hub: &str, name: &str, folder: &str, aliases: &[&str]) -> Offered {
        Offered {
            hub: hub.to_owned(),
            name: name.to_owned(),
            folder: PathBuf::from(folder),
            remote: None,
            account: None,
            worker_model: None,
            aliases: aliases.iter().map(|alias| (*alias).to_owned()).collect(),
        }
    }

    fn offers() -> Vec<Offered> {
        vec![
            offer("Artoo", "Artoo", "/p/Artoo", &["GitLance"]),
            offer("Artoo", "Artoo · Design", "/p/Artoo/Design", &["GitLance"]),
            offer("Otto", "Otto · app", "/p/Otto/app/ComposeMultiplatform", &[]),
            offer("Otto", "Otto · mac", "/p/Otto/mac", &[]),
        ]
    }

    #[test]
    fn a_hub_is_found_by_repo_name_hub_name_and_alias() {
        let repos = offers();
        let found = |query: &str| matching(&repos, query).iter().map(|repo| repo.name.as_str()).collect::<Vec<_>>();
        assert_eq!(found("Otto · mac"), ["Otto · mac"]);
        assert_eq!(found("otto app"), ["Otto · app"]);
        assert_eq!(found("otto"), ["Otto · app", "Otto · mac"]);
        assert_eq!(found("gitlance"), ["Artoo", "Artoo · Design"]);
        assert_eq!(found("GitLance design"), ["Artoo · Design"]);
        assert_eq!(found("ComposeMultiplatform"), ["Otto · app"]);
        assert_eq!(found("design artoo"), ["Artoo · Design"]);
        assert!(found("recipes").is_empty() && found(" ").is_empty());
        assert_eq!(closest(&repos, "artooo")[0], "Artoo");
        assert_eq!(closest(&repos, "gitlens"), ["Artoo"]);
        assert!(closest(&repos, "zzz").is_empty());
    }

    fn session(id: &str, origin: Option<Origin>, parent: Option<&str>) -> Session {
        let about = About { folder: None, place: None, parent: parent.map(str::to_owned), origin };
        Session { id: id.to_owned(), account_id: "a".into(), alias: "personal".into(), project: "Recipes".into(), about }
    }

    /// A daemon Otto runs on, with a chat of its own.
    fn otto(name: &str) -> (Arc<Daemon>, PathBuf) {
        let path = std::env::temp_dir().join(format!("otto-manager-{name}-{}.jsonl", std::process::id()));
        let _ = std::fs::remove_file(&path);
        let mut daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        let inner = Arc::get_mut(&mut daemon).unwrap();
        inner.assistant.config = Some(serde_json::from_value(json!({ "alias": "personal" })).unwrap());
        inner.assistant.archive = Archive::at(path.clone());
        (daemon, path)
    }

    fn said(daemon: &Daemon) -> Vec<Say> {
        daemon.assistant.archive.page(None, None, None).0.into_iter().filter_map(|entry| entry.say).collect()
    }

    async fn put(daemon: &Daemon, id: &str, origin: Option<Origin>, parent: Option<&str>) {
        let session = session(id, origin, parent);
        daemon.track("SessionStart", &session, &json!({ "cwd": "/tmp" }), None).await;
    }

    #[tokio::test]
    async fn the_owners_own_words_are_noted_once_and_ottos_are_not() {
        let (daemon, path) = otto("seen");
        put(&daemon, "s1", Some(Origin::App), None).await;
        // The words it was opened with, a command, and what Claude Code or the daemon put there.
        daemon.seen_prompt("s1", "Look at the taps", true).await;
        for own in ["/clear", "<task-notification>done</task-notification>", "continue", "Otto reports (also in x):\n\nok"] {
            daemon.seen_prompt("s1", own, false).await;
        }
        daemon.seen.typed("s1", "Run the\ntests").await;
        daemon.seen_prompt("s1", "Run the\ntests", false).await;
        assert!(said(&daemon).is_empty(), "{:?}", said(&daemon));

        daemon.seen_prompt("s1", "Make the tap open the agent", false).await;
        daemon.seen_prompt("s1", "And the badge", false).await;
        let notes = said(&daemon);
        assert_eq!(notes.len(), 1);
        assert_eq!(notes[0].title, "You told Recipes directly");
        assert_eq!(notes[0].body.as_deref(), Some("Make the tap open the agent"));
        assert_eq!(notes[0].link.as_ref().unwrap().route, "otto://agent/m1/s1");

        // Once Otto has typed there again, the owner's next words are news.
        daemon.seen.typed("s1", "Go on").await;
        daemon.seen_prompt("s1", "Go on", false).await;
        daemon.seen_prompt("s1", "Stop there", false).await;
        assert_eq!(said(&daemon).len(), 2);

        put(&daemon, "s2", None, None).await;
        daemon.seen_prompt("s2", "Hello", true).await;
        assert_eq!(said(&daemon)[2].title, "You opened Recipes in a terminal");
        put(&daemon, "s3", None, Some("s1")).await;
        daemon.seen_prompt("s3", "From its parent", false).await;
        assert_eq!(said(&daemon).len(), 3);
        let _ = std::fs::remove_file(path);
    }

    #[tokio::test]
    async fn say_keeps_a_title_and_takes_only_the_commands_a_key_may_send() {
        let (daemon, path) = otto("say");
        let key = |name: &str| json!({ "label": "A new one", "command": { "name": name, "args": { "repo": "Atlas" } } });
        assert!(daemon.say(&json!({ "title": "x", "keys": [key("lock")] })).await.is_err());
        assert!(daemon.say(&json!({ "title": "two\nlines" })).await.is_err());
        assert!(daemon.say(&json!({ "title": "x", "glyph": "happy" })).await.is_err());
        assert!(said(&daemon).is_empty());
        // The database is away: the entry is kept all the same.
        let args = json!({ "title": "Which agent?", "body": "Two work there.", "glyph": "asks", "open": true, "keys": [key("agentStart")] });
        assert!(daemon.say(&args).await.is_err());
        let entry = daemon.assistant.archive.page(None, None, None).0.pop().unwrap();
        assert_eq!(entry.text, "**Which agent?** — Two work there.");
        let say = entry.say.unwrap();
        assert_eq!((say.keys[0].command.mac_id.as_str(), say.keys[0].command.name.as_str()), ("m1", "agentStart"));
        let _ = std::fs::remove_file(path);
    }

    #[test]
    fn another_computers_agent_is_of_the_repo_its_live_names() {
        let repos = offers();
        let mut daemon_side = serde_json::from_value::<LiveSession>(json!({
            "accountId": "a", "alias": "personal", "project": "Otto", "cwd": "~/w/mac", "state": "idle", "updatedAt": 1
        }))
        .unwrap();
        daemon_side.repo = Some(Repo { hub: "Otto".into(), name: "Otto mac".into(), path: "~/elsewhere/Otto/mac".into() });
        let agent = Agent { session_id: "s".into(), live: daemon_side, folder: None, computer: Some("Amber Otter".into()), task: None };
        assert_eq!(agent.repo(&repos).unwrap().name, "Otto · mac");
    }

    /// A vault with one hub, `Recipes` (alias `Reci`), rooted at a git repo.
    fn hub(rig: &Rig) -> PathBuf {
        let root = rig.directory.join("Recipes");
        repo(&root);
        let note = rig.directory.join("vault/02 Projects/Recipes");
        std::fs::create_dir_all(&note).unwrap();
        let text = format!("---\nroot: {}\nrepos: []\naliases: [Reci]\n---\n", root.display());
        std::fs::write(note.join("Recipes.md"), text).unwrap();
        root
    }

    async fn named_agent(rig: &Rig, id: &str, name: &str) {
        let mut known = rig.daemon.sessions.get(id).await.unwrap();
        known.live.name = Some(name.to_owned());
        rig.daemon.sessions.put(id, known).await;
    }

    #[tokio::test]
    async fn words_go_to_the_one_agent_open_one_when_none_is_and_nowhere_when_unsure() {
        let Some(rig) = rig("route") else { return };
        let root = hub(&rig);
        let found = rig.daemon.hubs_find("reci");
        assert_eq!((found["repos"][0]["name"].as_str(), found["repos"][0]["present"].as_bool()), (Some("Recipes"), Some(true)));
        let unknown = rig.daemon.agent_route(&json!({ "repo": "recipez", "text": "hi" })).await.unwrap();
        assert_eq!((unknown["action"].as_str(), unknown["closest"][0].as_str()), (Some("unknown"), Some("Recipes")));

        // None open: one is opened in the checkout, on Opus, with the words as its first message.
        let opened = rig.daemon.agent_route(&json!({ "repo": "Reci", "text": "Fix the crash" })).await.unwrap();
        assert_eq!(opened["action"], "opened");
        let first = opened["sessionId"].as_str().unwrap().to_owned();
        let known = rig.daemon.sessions.get(&first).await.unwrap();
        assert_eq!(expand(&known.cwd), root);
        let started = String::from_utf8_lossy(&rig.file("args", &known)).into_owned();
        assert!(started.contains("--model opus") && started.contains("Fix the crash"), "{started}");

        // One open: the words go to it.
        let sent = rig.daemon.agent_route(&json!({ "repo": "Recipes", "text": "Then the badge" })).await.unwrap();
        assert_eq!((sent["action"].as_str(), sent["agent"]["sessionId"].as_str()), (Some("sent"), Some(first.as_str())));
        assert!(rig.typed(&known, "Then the badge\r").await.contains("Then the badge"));
        assert!(rig.daemon.seen.was_typed(&first, "Then the badge", now_ms()).await);

        // Busy: nothing is typed.
        let folder = expand(&known.cwd);
        let pane = known.pane.clone().unwrap().pane;
        hook(&rig.daemon, &first, "PreToolUse", &folder, json!({}), pane.clone(), None).await;
        let busy = rig.daemon.agent_route(&json!({ "sessionId": first, "text": "Now" })).await.unwrap();
        assert_eq!((busy["action"].as_str(), busy["sent"].as_bool()), (Some("busy"), Some(false)));
        assert!(!String::from_utf8_lossy(&rig.file("keys", &known)).contains("Now"));
        hook(&rig.daemon, &first, "Stop", &folder, json!({}), pane, None).await;

        // Two open: unsaid which, nothing is sent; a name in the words picks one.
        let second = rig.daemon.agent_open(&json!({ "repo": "reci" })).await.unwrap();
        let second = second["sessionId"].as_str().unwrap().to_owned();
        named_agent(&rig, &first, "Crash on start").await;
        named_agent(&rig, &second, "Notification taps").await;
        let other = rig.daemon.sessions.get(&second).await.unwrap();
        assert_ne!(other.cwd, known.cwd, "the second works in a worktree");
        let list = rig.daemon.agent_list(Some("reci")).await.unwrap();
        assert_eq!(list["agents"].as_array().unwrap().len(), 2, "{list}");
        let before = (rig.file("keys", &known), rig.file("keys", &other));
        let asked = rig.daemon.agent_route(&json!({ "repo": "Recipes", "text": "Add a test" })).await.unwrap();
        assert_eq!((asked["action"].as_str(), asked["candidates"].as_array().unwrap().len()), (Some("ask"), 2));
        tokio::time::sleep(std::time::Duration::from_millis(300)).await;
        assert_eq!((rig.file("keys", &known), rig.file("keys", &other)), before);
        let picked = rig.daemon.agent_route(&json!({ "repo": "Recipes", "text": "On notification taps, add a test" })).await.unwrap();
        assert_eq!(picked["agent"]["sessionId"].as_str(), Some(second.as_str()), "{picked}");
        assert!(rig.typed(&other, "add a test\r").await.contains("add a test"));
        assert_eq!(rig.daemon.sessions.get(&second).await.unwrap().live.state, LiveState::Idle);
    }
}
