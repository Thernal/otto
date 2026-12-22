//! A test per kind of push: where it lands, whether it makes a sound.

use super::*;
use crate::protocol::{Point, PointKind};
use serde_json::{Value, json};

const MAC: &str = "q7ZpX2mN4vB8kT1w";
const SESSION: &str = "5f1c2e9a-3b7d-4a10-9c2e-8d4f6a1b2c3d";

fn loud(at: &str) -> Landed {
    Landed::at(format!("otto://agent/{MAC}/{SESSION}{at}"))
}

fn quiet(at: &str) -> Landed {
    Landed { quiet: true, ..loud(at) }
}

fn message(kind: InboxKind, session_id: &str, message_id: Option<&str>) -> InboxMessage {
    serde_json::from_value(json!({
        "kind": kind, "macId": MAC, "mac": "Quiet Heron", "sessionId": session_id, "accountId": "", "alias": "personal",
        "project": "Otto", "title": "t", "text": "x", "messageId": message_id, "createdAt": 1
    }))
    .unwrap()
}

fn live(state: &str, ask_id: Option<&str>) -> LiveSession {
    let point = ask_id.map(|id| Point {
        kind: PointKind::Ask,
        ask_id: Some(id.to_owned()),
        command: None,
        excerpt: None,
        choices: Vec::new(),
        esc_keys: Vec::new(),
    });
    let mut live: LiveSession = serde_json::from_value(json!({
        "accountId": "", "alias": "personal", "project": "Otto", "cwd": "~/p", "state": state, "tmux": true, "updatedAt": 1
    }))
    .unwrap();
    live.point = point;
    live
}

#[test]
fn a_permission_or_a_question_lands_at_its_ask() {
    assert_eq!(ask(Landing::Ask, MAC, SESSION, "-Of1"), loud("?at=ask:-Of1"));
    assert_eq!(ask(Landing::Ask, MAC, "", "-Of1"), Landed::default());
}

#[test]
fn a_done_agent_s_wait_for_a_reply_is_quiet_and_lands_at_the_result() {
    let landed = ask(Landing::Done, MAC, SESSION, "-Of1");
    assert_eq!(landed, quiet("?at=result"));
    assert_eq!(landed.silence().as_deref(), Some("true"));
}

#[test]
fn a_retry_lands_at_the_failure() {
    assert_eq!(ask(Landing::Failure, MAC, SESSION, "-Of1"), loud("?at=failure"));
}

#[test]
fn otto_s_own_ask_opens_its_chat_and_the_daemon_s_own_nothing() {
    assert_eq!(ask(Landing::Otto, MAC, SESSION, "-Of1"), Landed::at("otto://otto".to_owned()));
    assert_eq!(ask(Landing::Nowhere, MAC, "", "-Of1"), Landed::default());
}

#[test]
fn otto_s_message_lands_at_it() {
    let said = message(InboxKind::Otto, SESSION, Some("1793101000000-0002"));
    assert_eq!(inbox(&said, Some(SESSION), None), Landed::at("otto://otto?at=1793101000000-0002".to_owned()));
}

#[test]
fn a_failure_lands_at_the_agent_s_failure_and_otto_s_own_in_its_chat() {
    let failed = message(InboxKind::Failure, SESSION, None);
    assert_eq!(inbox(&failed, Some("otto"), Some(&live("idle", None))), loud("?at=failure"));
    assert_eq!(inbox(&failed, Some(SESSION), None), Landed::at("otto://otto".to_owned()));
}

#[test]
fn a_notification_lands_where_its_agent_waits() {
    let note = message(InboxKind::Notification, SESSION, None);
    let at = |state: &str, ask: Option<&str>| inbox(&note, None, Some(&live(state, ask)));
    assert_eq!(at("asks", Some("-Of1")), loud("?at=ask:-Of1"));
    assert_eq!(at("asks", None), loud(""));
    assert_eq!(at("permission", None), loud("?at=permission"));
    assert_eq!(at("stuck", None), loud("?at=screen"));
    assert_eq!(at("failed", None), loud("?at=failure"));
    assert_eq!(at("done", None), quiet("?at=result"));
    assert_eq!(at("working", None), loud(""));
    assert_eq!(at("idle", None), loud(""));
    assert_eq!(inbox(&note, None, None), loud(""), "a session the daemon does not hold");
    assert_eq!(inbox(&message(InboxKind::Notification, "", None), None, None), Landed::default());
}

#[test]
fn ready_is_a_quiet_push_to_what_is_ready() {
    let route = agent(MAC, "0b8e7f52-4c1d-4e2a-8f3b-6a9d1c2e4f70", At::End);
    let push = ready("-OfR0a1b2c3d4e5f6g7k".to_owned(), "Otto".to_owned(), "Opened an agent in Recipes".to_owned(), MAC, route);
    let fixture: Value = serde_json::from_str(include_str!("../../../../docs/protocol/fixtures/push/inbox-ready.json")).unwrap();
    assert_eq!(serde_json::to_value(push).unwrap(), fixture);
}
