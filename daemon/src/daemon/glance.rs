//! What a notification says at a glance (`docs/protocol` → Notifications). The app is Otto, so no push says «Otto».
//! Its title is the place — an agent's `Project/part`, a task's title, a computer's name — and its body a short
//! status: `Finished`, `Needs you`, `Asks permission`, `Failed: rate limit`. What the status is about — the agent's
//! last words, the command it asks to run, the error — is the push's `detail`, which the phone shows only when the
//! notification is opened out. A message whose words are the news (Otto's answer, an agent's note) has no status:
//! its words are the body.

use crate::protocol::LiveSession;

pub const FINISHED: &str = "Finished";
pub const NEEDS_YOU: &str = "Needs you";
pub const ASKS_PERMISSION: &str = "Asks permission";
pub const STUCK: &str = "Stuck at a menu";

/// A push's title and status line.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Glance {
    pub title: String,
    pub status: String,
}

impl Glance {
    pub fn new(title: impl Into<String>, status: impl Into<String>) -> Self {
        Self { title: title.into(), status: status.into() }
    }
}

/// `Failed: rate limit` — Claude Code's error, its `_` as spaces.
pub fn failed(error: &str) -> String {
    let error = error.trim().replace('_', " ");
    if error.is_empty() { "Failed".to_owned() } else { format!("Failed: {error}") }
}

/// An agent's place: `Project/part` as its cmux tab is titled, from its session as the daemon knows it — a project
/// that is its own repo once (`matchday`, not `matchday/matchday`); else the project the hook named.
pub fn place(live: Option<&LiveSession>, project: &str) -> String {
    match live {
        Some(live) => {
            let title = crate::cmux::look::title(live);
            match title.split_once('/') {
                Some((project, part)) if project.eq_ignore_ascii_case(part) => project.to_owned(),
                _ => title,
            }
        }
        None if project.trim().is_empty() => "Claude Code".to_owned(),
        None => project.trim().to_owned(),
    }
}

/// The push's body and detail: the status with the words under it, or the words alone when there is no status. A
/// detail that says no more than the status is left out.
pub fn body_and_detail(status: Option<&str>, words: &str) -> (String, Option<String>) {
    let words = super::body::body(words);
    match status.map(str::trim).filter(|status| !status.is_empty()) {
        Some(status) => {
            let detail = Some(words).filter(|words| !words.trim().is_empty() && words.trim() != status);
            (status.to_owned(), detail)
        }
        None => (words, None),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_status_goes_first_and_the_words_under_it() {
        assert_eq!(body_and_detail(Some(FINISHED), "All tests pass."), ("Finished".to_owned(), Some("All tests pass.".to_owned())));
        assert_eq!(body_and_detail(Some(FINISHED), ""), ("Finished".to_owned(), None));
        assert_eq!(body_and_detail(Some(NEEDS_YOU), "Needs you"), ("Needs you".to_owned(), None));
        assert_eq!(body_and_detail(None, "Otto's answer"), ("Otto's answer".to_owned(), None));
        assert_eq!(failed("rate_limit"), "Failed: rate limit");
        assert_eq!(failed(""), "Failed");
    }

    #[test]
    fn an_agent_is_named_by_its_project_and_part() {
        assert_eq!(place(None, " otto "), "otto");
        assert_eq!(place(None, ""), "Claude Code");
        let live = |value: serde_json::Value| -> LiveSession { serde_json::from_value(value).unwrap() };
        let own = live(serde_json::json!({ "accountId": "a", "alias": "p", "project": "matchday", "cwd": "~/p/matchday", "state": "idle", "updatedAt": 1 }));
        assert_eq!(place(Some(&own), "matchday"), "matchday");
        let part = live(serde_json::json!({
            "accountId": "a", "alias": "p", "project": "Otto", "cwd": "~/p/Otto/mac", "state": "idle", "updatedAt": 1,
            "repo": { "hub": "Otto", "name": "Otto · mac", "path": "~/p/Otto/mac" },
        }));
        assert_eq!(place(Some(&part), "Otto"), "Otto/mac");
    }
}
