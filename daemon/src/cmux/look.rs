//! What a tab shows of an agent: its title, `Project/part`, which the sidebar groups by; its state as a colour and a
//! few words; the agent's name after them. The state is the session's status (`/live/…/status`): the agent's own word, or
//! the hooks'. A build of its running says nothing here: the Load screen lists it.

use crate::protocol::{AgentStatus, AssistantState, LiveSession, LiveState};

/// The longest description a tab gets.
const DESCRIPTION_MOST: usize = 90;

/// A state as the owner reads it in cmux.
#[derive(Debug, Clone, Copy, PartialEq, Eq, serde::Serialize, serde::Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Look {
    Working,
    /// It waits on something long that is not the owner.
    Pending,
    NeedsYou,
    Finished,
    Failed,
    Idle,
}

impl Look {
    pub fn of(live: &LiveSession) -> Self {
        match live.status {
            _ if live.state == LiveState::Failed => Self::Failed,
            Some(AgentStatus::Working) => Self::Working,
            Some(AgentStatus::Pending) => Self::Pending,
            Some(AgentStatus::Waiting) => Self::NeedsYou,
            Some(AgentStatus::Done) => Self::Finished,
            Some(AgentStatus::Idle) => Self::Idle,
            None => Self::of_state(live),
        }
    }

    /// One from a daemon older than the statuses.
    fn of_state(live: &LiveSession) -> Self {
        match live.state {
            LiveState::Working => Self::Working,
            LiveState::Asks | LiveState::Permission | LiveState::Stuck => Self::NeedsYou,
            LiveState::Done => Self::Finished,
            LiveState::Failed => Self::Failed,
            // Between turns while a background job or a subagent it started goes on: it works.
            LiveState::Idle if live.background == Some(true) => Self::Working,
            // Its last turn ended by itself and the owner has not looked yet.
            LiveState::Idle if live.finished_at.is_some() => Self::Finished,
            LiveState::Idle => Self::Idle,
        }
    }

    /// Otto's own session.
    pub fn of_assistant(state: AssistantState) -> Self {
        match state {
            AssistantState::Working => Self::Working,
            AssistantState::Waiting => Self::NeedsYou,
            AssistantState::Stopped => Self::Failed,
            AssistantState::Idle | AssistantState::Starting => Self::Idle,
        }
    }

    pub fn words(self) -> &'static str {
        match self {
            Self::Working => "working",
            Self::Pending => "pending",
            Self::NeedsYou => "needs you",
            Self::Finished => "finished",
            Self::Failed => "failed",
            Self::Idle => "idle",
        }
    }

    /// The tab's colour; the sidebar (`otto.swift`) reads the state back from it.
    pub fn colour(self) -> &'static str {
        match self {
            Self::Working => "#4C8DFF",
            Self::Pending => "#BF5AF2",
            Self::NeedsYou => "#FF9F0A",
            Self::Finished => "#30D158",
            Self::Failed => "#FF453A",
            Self::Idle => "#8E8E93",
        }
    }
}

/// `Project/part`: the hub's name and the repo's label below its root (`Otto · app` → `Otto/app`); a project that is
/// its own repo, or a folder no hub holds, is its folder's name for the part. A `/` inside either is shown as ` › `,
/// so the title has one.
pub fn title(live: &LiveSession) -> String {
    let (project, part) = match &live.repo {
        Some(repo) => {
            let part = repo.name.split_once(" · ").map(|(_, label)| label.to_owned()).unwrap_or_else(|| last_folder(&repo.path));
            (repo.hub.clone(), part)
        }
        None => {
            let folder = last_folder(&live.cwd);
            let project = if live.project.trim().is_empty() { folder.clone() } else { live.project.clone() };
            (project, folder)
        }
    };
    format!("{}/{}", clean(&project), clean(&part))
}

/// The state's words — with what it waits on — then the agent's name (or the first thing asked of it), or the
/// owner's own for it (`rename.rs`).
pub fn description(look: Look, live: &LiveSession, own: Option<&str>) -> String {
    let name = own.or(live.shown_name()).or(live.title.as_deref()).map(str::trim).unwrap_or_default();
    let words = match (look, &live.about) {
        (Look::Pending | Look::NeedsYou, Some(about)) => format!("{} ({about})", look.words()),
        (look, _) => look.words().to_owned(),
    };
    shortened(&if name.is_empty() { words } else { format!("{words} · {name}") })
}

/// Otto's tab: its state's words, and while it works what it does.
pub fn assistant_description(look: Look, last_line: Option<&str>) -> String {
    match last_line.map(str::trim).filter(|line| !line.is_empty() && look == Look::Working) {
        Some(line) => shortened(&format!("{} · {line}", look.words())),
        None => look.words().to_owned(),
    }
}

fn shortened(text: &str) -> String {
    let line = text.replace(['\n', '\r'], " ");
    if line.chars().count() <= DESCRIPTION_MOST {
        return line;
    }
    let kept: String = line.chars().take(DESCRIPTION_MOST - 1).collect();
    format!("{}…", kept.trim_end())
}

fn clean(name: &str) -> String {
    let name = name.trim().replace('/', " › ");
    if name.is_empty() { "?".to_owned() } else { name }
}

fn last_folder(path: &str) -> String {
    path.trim_end_matches('/').rsplit('/').next().unwrap_or_default().to_owned()
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::protocol::Repo;
    use serde_json::json;

    fn live(fields: serde_json::Value) -> LiveSession {
        let mut base = json!({
            "accountId": "a1", "alias": "personal", "project": "Otto CLI", "cwd": "~/Desktop/Projects/Otto/mac",
            "state": "working", "updatedAt": 1
        });
        base.as_object_mut().unwrap().extend(fields.as_object().unwrap().clone());
        serde_json::from_value(base).unwrap()
    }

    #[test]
    fn each_state_has_its_look() {
        let look = |fields| Look::of(&live(fields));
        assert_eq!(look(json!({"state": "working"})), Look::Working);
        for waits in ["asks", "permission", "stuck"] {
            assert_eq!(look(json!({"state": waits})), Look::NeedsYou, "{waits}");
        }
        assert_eq!(look(json!({"state": "done"})), Look::Finished);
        assert_eq!(look(json!({"state": "failed"})), Look::Failed);
        assert_eq!(look(json!({"state": "idle"})), Look::Idle);
        assert_eq!(look(json!({"state": "idle", "background": true})), Look::Working);
        assert_eq!(look(json!({"state": "idle", "finishedAt": 5})), Look::Finished);
        for (status, shown) in [
            ("idle", Look::Idle),
            ("working", Look::Working),
            ("waiting", Look::NeedsYou),
            ("pending", Look::Pending),
            ("done", Look::Finished),
        ] {
            assert_eq!(look(json!({"state": "idle", "status": status, "finishedAt": 5})), shown, "{status}");
        }
        assert_eq!(look(json!({"state": "failed", "status": "waiting"})), Look::Failed);
        let gradle = json!({"kind": "Gradle", "since": 1});
        assert_eq!(look(json!({"state": "idle", "status": "done", "build": gradle})), Look::Finished, "a build sets no status");
        assert_eq!(Look::of_assistant(AssistantState::Waiting), Look::NeedsYou);
        assert_eq!(Look::of_assistant(AssistantState::Starting), Look::Idle);
    }

    #[test]
    fn a_tab_is_titled_project_slash_part() {
        let repo = |hub: &str, name: &str, path: &str| live(json!({"repo": Repo { hub: hub.into(), name: name.into(), path: path.into() }}));
        assert_eq!(title(&repo("Otto", "Otto · app", "~/Desktop/Projects/Otto/app/ComposeMultiplatform")), "Otto/app");
        assert_eq!(title(&repo("Atlas", "Atlas · mobiles/android", "~/x")), "Atlas/mobiles › android");
        assert_eq!(title(&repo("Artoo", "Artoo", "~/Desktop/Projects/Artoo")), "Artoo/Artoo");
        assert_eq!(title(&live(json!({"project": "scratch", "cwd": "~/tmp/scratch"}))), "scratch/scratch");
        assert_eq!(title(&live(json!({"project": "", "cwd": "/tmp/play/"}))), "play/play");
    }

    #[test]
    fn a_description_is_the_state_then_the_name() {
        let named = live(json!({"name": "Day limit", "title": "the first prompt"}));
        assert_eq!(description(Look::Working, &named, None), "working · Day limit");
        assert_eq!(description(Look::Working, &named, Some("Mine")), "working · Mine", "the owner's name in its place");
        assert_eq!(description(Look::NeedsYou, &live(json!({"title": "fix\nthe build"})), None), "needs you · fix the build");
        assert_eq!(description(Look::Idle, &live(json!({})), None), "idle");
        let pending = live(json!({"name": "Paging", "status": "pending", "about": "the CI run"}));
        assert_eq!(description(Look::Pending, &pending, None), "pending (the CI run) · Paging");
        assert_eq!(description(Look::NeedsYou, &live(json!({"about": "which branch"})), None), "needs you (which branch)");
        let long = description(Look::Working, &live(json!({"name": "x".repeat(200)})), None);
        assert_eq!(long.chars().count(), DESCRIPTION_MOST);
        assert!(long.ends_with('…'));
        assert_eq!(assistant_description(Look::Working, Some("Bash: cargo test")), "working · Bash: cargo test");
        assert_eq!(assistant_description(Look::Idle, Some("Bash: cargo test")), "idle");
    }
}
