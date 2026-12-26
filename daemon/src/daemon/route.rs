//! Where a push lands (`route`) and whether it makes no sound (`quiet`) — `docs/protocol` → The manager → Routes. The
//! phone draws a push's actions from its ask, else from the point its route names: Open at a stuck screen, Open and
//! Start again at a failure.

use crate::protocol::{InboxKind, InboxMessage, LiveSession, LiveState, Push, PushKind};

/// Otto's chat.
const OTTO_CHAT: &str = "otto://otto";

/// The point of an agent's chat a route opens at; `End` for its end.
#[derive(Debug, Clone, Copy)]
pub(super) enum At<'a> {
    End,
    Ask(&'a str),
    Permission,
    Screen,
    Failure,
    Result,
}

pub(super) fn agent(mac_id: &str, session_id: &str, at: At) -> String {
    let at = match at {
        At::End => String::new(),
        At::Ask(id) => format!("?at=ask:{id}"),
        At::Permission => "?at=permission".to_owned(),
        At::Screen => "?at=screen".to_owned(),
        At::Failure => "?at=failure".to_owned(),
        At::Result => "?at=result".to_owned(),
    };
    format!("otto://agent/{mac_id}/{session_id}{at}")
}

/// Otto's chat, at its message `message_id` when there is one.
pub(super) fn otto(message_id: Option<&str>) -> String {
    match message_id {
        Some(id) => format!("{OTTO_CHAT}?at={id}"),
        None => OTTO_CHAT.to_owned(),
    }
}

/// A person's request, and a person: the phone's own pages.
pub(super) fn request(request_id: &str) -> String {
    format!("otto://request/{request_id}")
}

pub(super) fn person(person_id: &str) -> String {
    format!("otto://person/{person_id}")
}

/// A push's `route` and `quiet`; the default is a push that opens as before, with a sound.
#[derive(Debug, Default, PartialEq)]
pub(super) struct Landed {
    pub route: Option<String>,
    pub quiet: bool,
}

impl Landed {
    pub(super) fn at(route: String) -> Self {
        Self { route: Some(route), quiet: false }
    }

    /// `quiet` as the push carries it.
    pub(super) fn silence(&self) -> Option<String> {
        self.quiet.then(|| "true".to_owned())
    }
}

/// What an ask is about, as its opener knows it.
#[derive(Debug, Clone, Copy)]
pub(super) enum Landing {
    /// A session's permission or question, or its wait for a reply.
    Ask,
    /// The wait for a reply of an agent that reported its work done.
    Done,
    /// A failed turn's Retry.
    Failure,
    /// Otto's own tool call.
    Otto,
    /// The daemon's own: no chat holds it.
    Nowhere,
}

pub(super) fn ask(landing: Landing, mac_id: &str, session_id: &str, ask_id: &str) -> Landed {
    let at = match landing {
        Landing::Otto => return Landed::at(otto(None)),
        Landing::Nowhere => return Landed::default(),
        _ if session_id.is_empty() => return Landed::default(),
        Landing::Ask => At::Ask(ask_id),
        Landing::Done => At::Result,
        Landing::Failure => At::Failure,
    };
    Landed { route: Some(agent(mac_id, session_id, at)), quiet: matches!(landing, Landing::Done) }
}

/// An inbox message's push: Otto's chat at it, else its agent's chat where the agent waits (`live`, its session as it
/// is now). `otto_session` is Otto's own, whose failures are its chat's.
pub(super) fn inbox(message: &InboxMessage, otto_session: Option<&str>, live: Option<&LiveSession>) -> Landed {
    if message.kind == InboxKind::Otto {
        return Landed::at(otto(message.message_id.as_deref()));
    }
    if message.session_id.is_empty() {
        return Landed::default();
    }
    if otto_session == Some(message.session_id.as_str()) {
        return Landed::at(otto(None));
    }
    let state = live.map(|live| live.state);
    let at = match state {
        _ if message.kind == InboxKind::Failure => At::Failure,
        Some(LiveState::Asks) => {
            live.and_then(|live| live.point.as_ref()?.ask_id.as_deref()).map_or(At::End, At::Ask)
        }
        Some(LiveState::Permission) => At::Permission,
        Some(LiveState::Stuck) => At::Screen,
        Some(LiveState::Failed) => At::Failure,
        Some(LiveState::Done) => At::Result,
        _ => At::End,
    };
    Landed { route: Some(agent(&message.mac_id, &message.session_id, at)), quiet: matches!(at, At::Result) }
}

/// Otto finished something in the background (`/events` → `ready`): a quiet push that opens it. It has no inbox
/// message, so `id` is the push's own.
pub(super) fn ready(id: String, title: String, body: String, mac_id: &str, route: String) -> Push {
    let landed = Landed { route: Some(route), quiet: true };
    Push {
        kind: PushKind::Inbox,
        id,
        session_id: None,
        ask_kind: None,
        options: None,
        title: Some(title).filter(|title| !title.trim().is_empty()),
        body: Some(body),
        detail: None,
        expires_at: None,
        mac_id: Some(mac_id.to_owned()),
        inbox_kind: Some(InboxKind::Otto),
        task_id: None,
        profile: None,
        quiet: landed.silence(),
        route: landed.route,
    }
}

#[cfg(test)]
mod tests;
