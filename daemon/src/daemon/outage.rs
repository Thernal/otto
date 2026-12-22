//! Turns a network drop or a passing API error broke — `overloaded`, `server_error`, `unknown` ("The response stopped
//! arriving", "Connection lost") — in any session on this Mac, Otto's own too. Each is written to the outage log,
//! `~/.config/otto/outages.jsonl`: the session, its project, when, its last line. The daemon, which runs on while
//! Otto's session is broken too, then asks whether the network is there — an HTTPS request to google.com 10 s after
//! the turn broke, then 30 s, 1 and 2 minutes later, then every 5 minutes for as long as it takes. Once google.com
//! answers, Otto's session goes on first, then every other one: `continue` is typed into its tmux pane — into a
//! session that is not Otto's worker only while `resumeSessions` is on (`settings`). Otto then hears of the whole
//! outage in one event, when the network was down or something could not go on. A turn that fails again with the
//! network up after the daemon resumed it counts: the third is not resumed but told — to Otto, and to the phone with
//! a Retry.

use super::assistant::Turn;
use super::assistant::triage::Kind;
use super::failure::{CONTINUE, Failed, clock, span, test_wait};
use super::{Daemon, network, settings, transcript};
use crate::log::{log, now_ms};
use crate::protocol::{Failure, InboxKind, InboxMessage};
use anyhow::Result;
use serde_json::{Value, json};
use std::io::Write;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::Mutex;

/// Errors that pass with time: the turn goes on once the network answers.
pub const TRANSIENT: [&str; 3] = ["overloaded", "server_error", "unknown"];
/// How many times a turn the daemon resumed may fail again with the network up before it is no longer resumed.
pub const AGAIN: usize = 3;
/// The waits between looks at the network, the last repeating — and before a turn that failed again goes on, by how
/// often it did. `OTTO_RETRY_AFTER`, in seconds, replaces each, for the tests.
const LOOKS: [Duration; 5] =
    [Duration::from_secs(10), Duration::from_secs(30), Duration::from_secs(60), Duration::from_secs(120), Duration::from_secs(300)];
/// The outage log is cut to its newer half past this size.
const LOG_LIMIT: u64 = 1 << 20;
/// The label of Otto's own session in the log and the events.
const OTTO: &str = "Otto";

#[derive(Default)]
pub struct Outages {
    state: Mutex<State>,
}

#[derive(Default)]
struct State {
    /// Turns waiting to go on, in the order they broke; a session's later failure replaces its earlier.
    broken: Vec<Broken>,
    /// Whether a task looks at the network for them.
    watching: bool,
    outage: Outage,
}

/// The outage so far, which Otto hears of once every turn went on or was given up.
#[derive(Debug, Default, Clone, PartialEq)]
struct Outage {
    /// When its first turn broke.
    since: Option<i64>,
    /// When google.com first did not answer.
    down_at: Option<i64>,
    broke: Vec<String>,
    resumed: Vec<String>,
    failing: Vec<String>,
}

/// A broken turn waiting for the network.
pub(super) struct Broken {
    session_id: String,
    /// `{project} {short id}`, or `Otto`.
    label: String,
    error: String,
    at: i64,
    /// Not resumed before: a turn that failed again waits longer each time.
    not_before: i64,
    way: Way,
}

enum Way {
    /// Otto's own session, with its broken turn: resumed, it answers where that one did.
    Otto { turn: Turn },
    /// A session in a tmux pane, and its hook's input for the phone.
    Pane(Box<(Failed, Value)>),
}

/// What resuming one turn came to.
enum Resumed {
    Yes,
    /// It went on by itself — at its terminal, or a later turn finished.
    WentOn,
    Not(String),
}

impl Daemon {
    /// A turn of a session in tmux (or not) that a passing error broke: waits for the network, or goes to the phone
    /// now — not in tmux, `resumeSessions` off for a session not Otto's worker, or failed again too often.
    pub(super) async fn turn_broke(self: &Arc<Self>, failed: Failed, input: Value) -> Result<()> {
        let session = &failed.session;
        let label = label(&session.project, &session.id);
        record(
            "broke",
            json!({ "sessionId": session.id, "project": session.project, "alias": session.alias, "error": failed.error,
                    "message": input["last_assistant_message"], "lastLine": failed.last_line, "taskId": failed.task_id }),
        );
        let left = if failed.pane.is_none() {
            Some("not in tmux")
        } else if failed.task_id.is_none() && !settings::settings().resume_sessions {
            Some("resumeSessions is off")
        } else {
            None
        };
        if let Some(why) = left {
            log!("outage: {} {}: not resumed, {why}; to the phone", session.id, failed.error);
            record("left", json!({ "sessionId": session.id, "why": why }));
            self.outages.failing(format!("{label} ({why}; the phone has it)")).await;
            return self.report(&failed, &input).await;
        }
        let again = self.again(&session.id).await;
        if again >= AGAIN {
            log!("outage: {} failed again {again} times with the network up; not resumed", session.id);
            record("gaveUp", json!({ "sessionId": session.id, "error": failed.error, "times": again }));
            self.outages.failing(format!("{label} (failed {again} times more with the network up)")).await;
            let text = format!(
                "{label} ({}) keeps failing with the network up: {} again after {again} resumes — not resumed any more; \
                 the phone has a Retry. Last: {}",
                session.id,
                failed.error,
                input["last_assistant_message"].as_str().unwrap_or_default()
            );
            self.notice(failed.task_id.clone(), text, Kind::Stuck).await;
            return self.report(&failed, &input).await;
        }
        self.retries.hold(&session.id).await;
        let at = now_ms();
        let broken = Broken {
            session_id: session.id.clone(),
            label,
            error: failed.error.clone(),
            at,
            not_before: at + wait(again).as_millis() as i64,
            way: Way::Pane(Box::new((failed, input))),
        };
        self.add_broken(broken).await;
        Ok(())
    }

    /// A turn of Otto's own session that a passing error broke (its stream's result says so): the events Otto would
    /// hear are held until it goes on, so that none starts a turn that fails too.
    pub(super) async fn otto_broke(self: &Arc<Self>, session_id: &str, error: &str, message: &str, turn: Turn, last_line: Option<String>) {
        record("broke", json!({ "sessionId": session_id, "project": OTTO, "error": error, "message": message, "lastLine": last_line, "taskId": turn.task_id() }));
        let again = self.again(session_id).await;
        if again >= AGAIN {
            log!("outage: Otto's session failed again {again} times with the network up; not resumed");
            record("gaveUp", json!({ "sessionId": session_id, "error": error, "times": again }));
            self.outages.failing(format!("{OTTO} (failed {again} times more with the network up)")).await;
            // The events stay held: sent now, each would start a turn that fails too. They go once a turn of Otto's
            // ends well — the owner's next message, or the phone's.
            self.retries.clear(session_id).await;
            let message = InboxMessage {
                kind: InboxKind::Failure,
                mac_id: self.mac.id.clone(),
                mac: self.mac.name(),
                session_id: session_id.to_owned(),
                account_id: self.otto_account().unwrap_or_default().to_owned(),
                alias: self.assistant.config.as_ref().map(|config| config.alias.clone()).unwrap_or_default(),
                project: OTTO.to_owned(),
                title: String::new(),
                text: format!("Otto's turns keep failing with the network up ({again} resumes): {message}"),
                status: Some(super::glance::failed(error)),
                voice_text: None,
                failure: Some(Failure { error: error.to_owned(), detail: Some(format!("network: {}", network::seen().await)) }),
                message_id: None,
                role: None,
                task_id: turn.thread(),
                about_task_id: None,
                action_id: None,
                file: None,
                reply_to: None,
                profile: None,
                say: None,
                quiet: false,
                created_at: now_ms(),
            };
            if let Err(error) = self.deliver(&message, true).await {
                log!("outage: Otto's failure not delivered: {error:#}");
            }
            return;
        }
        self.retries.hold(session_id).await;
        self.assistant.hold_events().await;
        let at = now_ms();
        let broken = Broken {
            session_id: session_id.to_owned(),
            label: OTTO.to_owned(),
            error: error.to_owned(),
            at,
            not_before: at + wait(again).as_millis() as i64,
            way: Way::Otto { turn },
        };
        self.add_broken(broken).await;
    }

    /// A session that finished a turn: one of its broken, if waiting, went on by itself.
    pub(super) async fn went_on(&self, session_id: &str) {
        let mut state = self.outages.state.lock().await;
        let before = state.broken.len();
        state.broken.retain(|broken| broken.session_id != session_id);
        if state.broken.len() < before {
            log!("outage: {session_id} went on by itself");
            record("wentOn", json!({ "sessionId": session_id }));
        }
    }

    /// The count of failures again with the network up, this one in, for a turn the daemon resumed; 0 for another.
    async fn again(&self, session_id: &str) -> usize {
        if !self.retries.was_resumed(session_id).await {
            return 0;
        }
        if !network::answers().await {
            return 0;
        }
        self.retries.failed_again(session_id).await
    }

    async fn add_broken(self: &Arc<Self>, broken: Broken) {
        log!("outage: {} {}; it goes on once the network answers", broken.session_id, broken.error);
        let mut state = self.outages.state.lock().await;
        state.outage.since.get_or_insert(broken.at);
        let named = format!("{} ({})", broken.label, broken.error);
        if !state.outage.broke.contains(&named) {
            state.outage.broke.push(named);
        }
        state.broken.retain(|earlier| earlier.session_id != broken.session_id);
        state.broken.push(broken);
        if !state.watching {
            state.watching = true;
            let daemon = self.clone();
            super::supervise::supervise_until_done("outage", move || daemon.clone().watch_network());
        }
    }

    /// Looks at the network until every broken turn went on; then Otto hears of the outage.
    async fn watch_network(self: Arc<Self>) {
        let mut look = 0;
        loop {
            tokio::time::sleep(wait(look)).await;
            if self.outages.state.lock().await.broken.is_empty() {
                if self.outage_over().await {
                    return;
                }
                continue;
            }
            if !network::answers().await {
                let mut state = self.outages.state.lock().await;
                if state.outage.down_at.is_none() {
                    state.outage.down_at = Some(now_ms());
                    record("down", json!({ "broken": state.broken.len() }));
                }
                log!("outage: google.com does not answer; looking again in {} s", wait(look + 1).as_secs());
                look += 1;
                continue;
            }
            look = 0;
            self.resume_broken().await;
            if self.outage_over().await {
                return;
            }
        }
    }

    /// Resumes the broken turns whose wait is over — Otto's first.
    async fn resume_broken(self: &Arc<Self>) {
        let now = now_ms();
        let mut ready: Vec<Broken> = {
            let mut state = self.outages.state.lock().await;
            let (ready, later) = std::mem::take(&mut state.broken).into_iter().partition(|broken| broken.not_before <= now);
            state.broken = later;
            ready
        };
        ready.sort_by_key(|broken| !matches!(broken.way, Way::Otto { .. }));
        for broken in ready {
            let resumed = match &broken.way {
                Way::Otto { turn } => self.resume_otto(&broken, turn.clone()).await,
                Way::Pane(pane) => resume_pane(&pane.0).await,
            };
            let mut state = self.outages.state.lock().await;
            match resumed {
                Resumed::Yes => {
                    log!("outage: {} resumed", broken.session_id);
                    record("resumed", json!({ "sessionId": broken.session_id }));
                    state.outage.resumed.push(broken.label.clone());
                    drop(state);
                    self.retries.resumed(&broken.session_id).await;
                }
                Resumed::WentOn => {
                    log!("outage: {} went on before its retry", broken.session_id);
                    record("wentOn", json!({ "sessionId": broken.session_id }));
                    drop(state);
                    self.retries.clear(&broken.session_id).await;
                }
                Resumed::Not(why) => {
                    log!("outage: {} not resumed: {why}", broken.session_id);
                    record("failing", json!({ "sessionId": broken.session_id, "why": why }));
                    state.outage.failing.push(format!("{} ({why})", broken.label));
                    drop(state);
                    if let Way::Pane(pane) = &broken.way
                        && let Err(error) = self.report(&pane.0, &pane.1).await
                    {
                        log!("outage: {}: {error:#}", broken.session_id);
                    }
                }
            }
        }
    }

    async fn resume_otto(&self, broken: &Broken, turn: Turn) -> Resumed {
        if !self.assistant.is_holding().await {
            return Resumed::WentOn;
        }
        let text = format!(
            "[otto-event]\nYour turn was cut off at {} by `{}`, a network or API error; the network answers again. Go on \
             where you stopped.",
            clock(broken.at),
            broken.error
        );
        // The events held meanwhile stay held until this turn ends well (`on_turn_end`): sent behind it, each would
        // be a turn of its own, failing too when it fails.
        match self.to_session(text, turn).await {
            Ok(()) => Resumed::Yes,
            Err(error) => Resumed::Not(format!("{error:#}")),
        }
    }

    /// With no broken turn left: Otto hears of the outage when the network was down or a turn could not go on, and the
    /// watch ends. `false` while turns wait.
    async fn outage_over(&self) -> bool {
        let outage = {
            let mut state = self.outages.state.lock().await;
            if !state.broken.is_empty() {
                return false;
            }
            state.watching = false;
            std::mem::take(&mut state.outage)
        };
        let Some(text) = outage_text(&outage, now_ms(), &self.mac.name()) else { return true };
        record("back", json!({ "text": text }));
        if outage.down_at.is_some() || !outage.failing.is_empty() {
            self.notice(None, text, Kind::Outage { failing: !outage.failing.is_empty() }).await;
        } else {
            log!("outage: over, the network up all along: {}", text.replace('\n', " "));
        }
        true
    }
}

impl Outages {
    /// A turn that will not go on by itself, for the outage's event — if one is open.
    async fn failing(&self, named: String) {
        let mut state = self.state.lock().await;
        if state.outage.since.is_some() || !state.broken.is_empty() {
            state.outage.failing.push(named);
        }
    }
}

async fn resume_pane(failed: &Failed) -> Resumed {
    let Some(pane) = &failed.pane else { return Resumed::Not("not in tmux".to_owned()) };
    if transcript::moved_on(failed.transcript.as_deref(), failed.offset) {
        return Resumed::WentOn;
    }
    match pane.type_line(CONTINUE).await {
        Ok(true) => Resumed::Yes,
        // The pane runs something else now.
        Ok(false) => Resumed::WentOn,
        Err(error) => Resumed::Not(format!("{error:#}")),
    }
}

/// What Otto hears of an outage: when the network came back, what broke, went on, and still fails; `None` for one
/// that broke nothing.
fn outage_text(outage: &Outage, now: i64, mac: &str) -> Option<String> {
    let since = outage.since?;
    let mut text = match outage.down_at {
        Some(_) => format!(
            "The network is back on {mac} after {}: the first turn broke at {}, google.com answered at {}.",
            span(Duration::from_millis((now - since).max(0) as u64)),
            clock(since),
            clock(now)
        ),
        None => format!("Turns on {mac} broke by API errors since {}, the network up.", clock(since)),
    };
    let list = |names: &[String]| if names.is_empty() { "none".to_owned() } else { names.join(", ") };
    text.push_str(&format!("\nBroke: {}.", list(&outage.broke)));
    text.push_str(&format!("\nResumed (`continue`): {}.", list(&outage.resumed)));
    text.push_str(&format!("\nStill failing: {}.", list(&outage.failing)));
    Some(text)
}

/// `otto 3f6c2ff8`: the project and the session's short id.
fn label(project: &str, session_id: &str) -> String {
    format!("{project} {}", &session_id[..session_id.len().min(8)])
}

/// The wait before look `look`, the last repeating.
fn wait(look: usize) -> Duration {
    test_wait().unwrap_or(LOOKS[look.min(LOOKS.len() - 1)])
}

pub fn log_path() -> std::path::PathBuf {
    crate::paths::config_dir().join("outages.jsonl")
}

/// One line of the outage log: the local time, the event, its fields that are set.
fn record(event: &str, fields: Value) {
    let mut line = json!({ "at": chrono::Local::now().to_rfc3339_opts(chrono::SecondsFormat::Secs, false), "event": event });
    if let (Some(line), Value::Object(fields)) = (line.as_object_mut(), fields) {
        line.extend(fields.into_iter().filter(|(_, value)| !value.is_null()));
    }
    let path = log_path();
    if std::fs::metadata(&path).is_ok_and(|file| file.len() > LOG_LIMIT)
        && let Ok(text) = std::fs::read_to_string(&path)
    {
        let half = text.len() / 2;
        let cut = text[half..].find('\n').map_or(text.len(), |at| half + at + 1);
        let _ = std::fs::write(&path, &text[cut..]);
    }
    let written = std::fs::OpenOptions::new()
        .create(true)
        .append(true)
        .open(&path)
        .and_then(|mut file| writeln!(file, "{line}"));
    if let Err(error) = written {
        log!("outage: writing {}: {error}", path.display());
    }
}

#[cfg(test)]
mod tests {
    use super::{LOOKS, Outage, outage_text, wait};

    const MINUTE: i64 = 60_000;

    #[test]
    fn the_network_is_looked_at_ever_less_often_up_to_every_five_minutes() {
        let waits: Vec<u64> = (0..8).map(|look| wait(look).as_secs()).collect();
        if std::env::var("OTTO_RETRY_AFTER").is_err() {
            assert_eq!(waits, [10, 30, 60, 120, 300, 300, 300, 300]);
        }
        assert_eq!(LOOKS.last().unwrap().as_secs(), 300);
    }

    #[test]
    fn an_outage_says_how_long_the_network_was_gone_and_what_went_on() {
        let since = 1_800_000_000_000;
        let outage = Outage {
            since: Some(since),
            down_at: Some(since + 10_000),
            broke: vec!["Otto (server_error)".into(), "app 1a2b3c4d (unknown)".into(), "otto 9f8e7d6c (server_error)".into()],
            resumed: vec!["Otto".into(), "app 1a2b3c4d".into()],
            failing: vec!["otto 9f8e7d6c (not in tmux; the phone has it)".into()],
        };
        let text = outage_text(&outage, since + 12 * MINUTE, "Home").unwrap();
        assert!(text.starts_with("The network is back on Home after 12 min: the first turn broke at "), "{text}");
        assert!(text.contains("\nBroke: Otto (server_error), app 1a2b3c4d (unknown), otto 9f8e7d6c (server_error)."));
        assert!(text.contains("\nResumed (`continue`): Otto, app 1a2b3c4d."));
        assert!(text.ends_with("\nStill failing: otto 9f8e7d6c (not in tmux; the phone has it)."));
        let short = outage_text(&outage, since + 16_000, "Home").unwrap();
        assert!(short.starts_with("The network is back on Home after 16 s: "), "{short}");
    }

    #[test]
    fn api_errors_with_the_network_up_are_no_network_outage() {
        let since = 1_800_000_000_000;
        let outage = Outage { since: Some(since), broke: vec!["app 1a2b3c4d (overloaded)".into()], resumed: vec!["app 1a2b3c4d".into()], ..Default::default() };
        let text = outage_text(&outage, since + 40_000, "Home").unwrap();
        assert!(text.starts_with("Turns on Home broke by API errors since "), "{text}");
        assert!(text.ends_with("\nStill failing: none."));
        assert_eq!(outage_text(&Outage::default(), since, "Home"), None);
    }
}
