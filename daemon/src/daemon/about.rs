//! What a hook or a statusline says of its session beyond Claude Code's input: where it works, which the client reads
//! (the daemon may not read the vault), and who started it, from the environment its session was started with.

use crate::protocol::{LiveSession, Origin};
use crate::project::Place;
use serde::{Deserialize, Serialize};
use serde_json::Value;

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct About {
    /// The folder the session was started in: Claude Code's `CLAUDE_PROJECT_DIR`, its project root, which a `cd` in
    /// the session never moves — the input's `cwd` does follow a `cd`. The session's folder and project are this
    /// one's. `None` from a client older than it.
    #[serde(default)]
    pub folder: Option<String>,
    /// Of `folder`. `None` from a client older than it, or an input with no `cwd`.
    #[serde(default)]
    pub place: Option<Place>,
    /// `OTTO_PARENT`.
    #[serde(default)]
    pub parent: Option<String>,
    /// Otto's for a worker (`OTTO_TASK`), else `OTTO_ORIGIN`.
    #[serde(default)]
    pub origin: Option<Origin>,
}

impl About {
    /// Of the session this client runs in, whose hook or statusline input is `input`.
    pub fn here(input: &Value) -> Self {
        let set = |name: &str| std::env::var(name).ok().filter(|value| !value.is_empty());
        let folder = started_in(set("CLAUDE_PROJECT_DIR"), input);
        Self {
            place: folder.as_deref().map(crate::project::place),
            folder,
            parent: set("OTTO_PARENT"),
            origin: origin(set("OTTO_TASK").as_deref(), set("OTTO_ORIGIN").as_deref()),
        }
    }

    /// The session's project, named by its folder; empty with none.
    pub fn project(&self) -> String {
        self.folder.as_deref().map(crate::project::name).unwrap_or_default()
    }

    /// What of it `live` takes: what it says; what it leaves out stays.
    pub(super) fn apply(&self, session_id: &str, live: &mut LiveSession) {
        if let Some(place) = &self.place {
            live.repo.clone_from(&place.repo);
            live.branch.clone_from(&place.branch);
            live.worktree.clone_from(&place.worktree);
        }
        if let Some(parent) = self.parent.as_ref().filter(|parent| *parent != session_id) {
            live.parent = Some(parent.clone());
        }
        live.origin = self.origin.or(live.origin);
    }
}

/// The folder the session was started in: `project_dir` (`CLAUDE_PROJECT_DIR`), which Claude Code sets for its hooks
/// and its statusline; else, from a Claude Code without it, the input's working directory.
fn started_in(project_dir: Option<String>, input: &Value) -> Option<String> {
    let cwd = || input["cwd"].as_str().or_else(|| input.pointer("/workspace/current_dir")?.as_str()).map(str::to_owned);
    project_dir.or_else(cwd).filter(|folder| !folder.is_empty())
}

fn origin(task: Option<&str>, origin: Option<&str>) -> Option<Origin> {
    match (task, origin) {
        (Some(_), _) | (None, Some("otto")) => Some(Origin::Otto),
        (None, Some("app")) => Some(Origin::App),
        _ => None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::protocol::Repo;

    fn live() -> LiveSession {
        serde_json::from_value(serde_json::json!({
            "accountId": "a1", "alias": "personal", "project": "otto", "cwd": "/work", "state": "idle", "updatedAt": 1,
        }))
        .expect("an old /live")
    }

    #[test]
    fn an_old_live_parses_without_the_registrys_fields() {
        let live = live();
        assert_eq!((live.name, live.repo, live.branch, live.parent, live.origin, live.since), (None, None, None, None, None, None));
    }

    #[test]
    fn the_registrys_fields_are_the_protocols() {
        let json = serde_json::json!({
            "accountId": "a1", "alias": "personal", "project": "Otto CMP", "cwd": "~/a", "state": "idle", "updatedAt": 2,
            "name": "Notification taps", "repo": { "hub": "Otto", "name": "Otto · app", "path": "~/a" },
            "branch": "feat/x", "worktree": "~/a.worktrees/feat-x", "parent": "s0", "origin": "otto", "since": 1,
        });
        let live: LiveSession = serde_json::from_value(json.clone()).expect("parses");
        assert_eq!(serde_json::to_value(&live).expect("serializes"), json);
    }

    #[test]
    fn the_folder_is_where_the_session_started_not_where_a_cd_took_it() {
        let hook = serde_json::json!({ "cwd": "/Users/o/Documents/Vault" });
        let started = Some("/Users/o/Projects/Dinner.worktrees/agent-1".to_owned());
        assert_eq!(started_in(started.clone(), &hook), started);
        let status = serde_json::json!({ "workspace": { "current_dir": "/Users/o/Documents/Vault" } });
        assert_eq!(started_in(started.clone(), &status), started);
        // A Claude Code that sets none: the working directory, as before.
        assert_eq!(started_in(None, &hook).as_deref(), Some("/Users/o/Documents/Vault"));
        assert_eq!(started_in(None, &status).as_deref(), Some("/Users/o/Documents/Vault"));
        assert_eq!(started_in(None, &serde_json::json!({ "cwd": "" })), None);
    }

    #[test]
    fn who_started_it_is_the_task_else_the_origin_set() {
        assert_eq!(origin(Some("t1"), Some("app")), Some(Origin::Otto));
        assert_eq!(origin(None, Some("app")), Some(Origin::App));
        assert_eq!(origin(None, None), None);
    }

    #[test]
    fn a_parent_is_kept_and_a_later_hook_without_one_changes_nothing() {
        let mut live = live();
        live.origin = Some(Origin::Terminal);
        let repo = Repo { hub: "Otto".into(), name: "Otto · mac".into(), path: "/work".into() };
        let about = About {
            folder: Some("/work".into()),
            place: Some(Place { repo: Some(repo), branch: Some("main".into()), worktree: None }),
            parent: Some("s0".into()),
            origin: Some(Origin::Otto),
        };
        about.apply("s1", &mut live);
        assert_eq!((live.parent.as_deref(), live.origin, live.branch.as_deref()), (Some("s0"), Some(Origin::Otto), Some("main")));
        About::default().apply("s1", &mut live);
        assert_eq!((live.parent.as_deref(), live.origin, live.branch.as_deref()), (Some("s0"), Some(Origin::Otto), Some("main")));
        // A session is not its own parent: `OTTO_PARENT` inherited.
        let mut own = self::live();
        about.apply("s0", &mut own);
        assert_eq!(own.parent, None);
    }
}
