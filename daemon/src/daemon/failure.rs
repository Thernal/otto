//! The `StopFailure` hook (`docs/protocol` → `/inbox`): a turn an API error ended. An error that passes with time — a
//! network drop, an overloaded or failing API — waits for the network and goes on (`outage`); the rest, and those
//! that kept failing with the network up, go to the phone, with a Retry for a session in tmux — for a rate limit,
//! waiting for the reset or another alias. Only a turn Claude did not finish is the session's failure: one reported
//! while the session sits stopped, its last answer given, is left alone.

use super::glance::{self, Glance};
use super::route::Landing;
use super::ask::{Notify, Outcome, Session, TEXT_LENGTH, shortened};
use super::{Daemon, limits, network, outage, transcript};
use crate::log::{log, now_ms};
use crate::protocol::{AskKind, AskOption, Failure, InboxKind, InboxMessage};
use crate::tmux::{Pane, Running};
use anyhow::Result;
use serde_json::Value;
use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::Mutex;

/// Errors a retry can get past, so the phone gets a Retry with them.
const RETRIABLE: [&str; 5] = ["overloaded", "server_error", "unknown", "rate_limit", "max_output_tokens"];
/// Errors the network may explain: their detail says what the Mac sees of it.
const NETWORK: [&str; 2] = ["unknown", "server_error"];
const LIFETIME: Duration = Duration::from_secs(60 * 60);
/// A rate limit is waited out this long past its reset, so the account surely has it back.
const AFTER_RESET: Duration = Duration::from_secs(60);
/// How many other aliases a rate limit offers: with Wait, the three buttons a notification shows.
const SWITCHES: usize = 2;
const RETRY: &str = "retry";
const WAIT: &str = "wait";
const SWITCH: &str = "switch:";
pub(super) const CONTINUE: &str = "continue";

/// The sessions whose failure is being handled since they last finished a turn — whether the daemon resumed them, and
/// how often they failed again then with the network up; their `idle_prompt` notification sends nothing.
#[derive(Default)]
pub struct Retries {
    sessions: Mutex<HashMap<String, Retried>>,
}

#[derive(Default, Clone, Copy)]
struct Retried {
    resumed: bool,
    again: usize,
}

impl Retries {
    pub async fn has(&self, session_id: &str) -> bool {
        self.sessions.lock().await.contains_key(session_id)
    }

    pub async fn clear(&self, session_id: &str) {
        self.sessions.lock().await.remove(session_id);
    }

    /// Its failure is being handled.
    pub(super) async fn hold(&self, session_id: &str) {
        self.sessions.lock().await.entry(session_id.to_owned()).or_default();
    }

    pub(super) async fn resumed(&self, session_id: &str) {
        self.sessions.lock().await.entry(session_id.to_owned()).or_default().resumed = true;
    }

    pub(super) async fn was_resumed(&self, session_id: &str) -> bool {
        self.sessions.lock().await.get(session_id).is_some_and(|retried| retried.resumed)
    }

    /// Counts a turn that failed again with the network up after the daemon resumed it: how many so far.
    pub(super) async fn failed_again(&self, session_id: &str) -> usize {
        let mut sessions = self.sessions.lock().await;
        let retried = sessions.entry(session_id.to_owned()).or_default();
        retried.again += 1;
        retried.again
    }
}

/// A failure as its hook reported it.
pub(super) struct Failed {
    pub session: Session,
    pub error: String,
    /// The session's tmux pane, running Claude Code.
    pub pane: Option<Running>,
    pub transcript: Option<PathBuf>,
    /// The transcript's length at the failure: anything after it is the session going on.
    pub offset: u64,
    /// The task of Otto's that the session works for, if a worker.
    pub task_id: Option<String>,
    /// What the session showed last before the failure.
    pub last_line: Option<String>,
}

impl Daemon {
    /// Handles the failure after the hook is answered: Claude Code reads no output from it.
    #[allow(clippy::too_many_arguments)]
    pub(super) fn on_failure(
        self: &Arc<Self>,
        session: Session,
        input: Value,
        attended: bool,
        pane: Option<Pane>,
        task_id: Option<String>,
        last_line: Option<String>,
    ) {
        // `claude -p` exits with the error: nothing to retry, and nobody waits for it. Otto's own session, which runs on,
        // says so in its stream.
        if !attended {
            log!("failures: {} {} under claude -p; nothing to do", session.id, input["error"].as_str().unwrap_or("unknown"));
            return;
        }
        let transcript = input["transcript_path"].as_str().map(PathBuf::from);
        let offset = transcript.as_ref().and_then(|path| std::fs::metadata(path).ok()).map_or(0, |file| file.len());
        let error = input["error"].as_str().filter(|error| !error.is_empty()).unwrap_or("unknown").to_owned();
        let daemon = self.clone();
        tokio::spawn(async move {
            let pane = match pane {
                Some(pane) => pane.running().await,
                None => None,
            };
            let session_id = session.id.clone();
            let failed = Failed { session, error, pane, transcript, offset, task_id, last_line };
            if let Err(error) = daemon.retry_or_report(failed, input).await {
                log!("failures: {session_id}: {error:#}");
            }
        });
    }

    async fn retry_or_report(self: &Arc<Self>, failed: Failed, input: Value) -> Result<()> {
        if !transcript::turn_failed(failed.transcript.as_deref()).await {
            log!("failures: {} {}, but no turn of it failed", failed.session.id, failed.error);
            return Ok(());
        }
        if outage::TRANSIENT.contains(&failed.error.as_str()) {
            return self.turn_broke(failed, input).await;
        }
        self.report(&failed, &input).await
    }

    /// The failure's inbox message, and with a pane to type into, the Retry ask that comes with it.
    pub(super) async fn report(self: &Arc<Self>, failed: &Failed, input: &Value) -> Result<()> {
        let session = &failed.session;
        let error = failed.error.as_str();
        let mut detail = match &input["error_details"] {
            Value::Null => None,
            Value::String(detail) => Some(detail.clone()),
            detail => Some(detail.to_string()),
        }
        .filter(|detail| !detail.trim().is_empty());
        if NETWORK.contains(&error) {
            let network = format!("network: {}", network::seen().await);
            detail = Some(detail.map_or_else(|| network.clone(), |detail| format!("{detail}\n{network}")));
        }
        let what = if error == "unknown" { "failed".to_owned() } else { error.replace('_', " ") };
        let title = format!("{}: {what}", session.project);
        let text = input["last_assistant_message"].as_str().filter(|text| !text.is_empty()).unwrap_or(&title);
        let text = text.to_owned();
        let pane = failed.pane.as_ref().filter(|_| RETRIABLE.contains(&error));
        let place = self.place_of(&session.id, &session.project).await;
        let status = if error == "unknown" { glance::failed("") } else { glance::failed(error) };
        let message = InboxMessage {
            kind: InboxKind::Failure,
            mac_id: self.mac.id.clone(),
            mac: self.mac.name(),
            session_id: session.id.clone(),
            account_id: session.account_id.clone(),
            alias: session.alias.clone(),
            project: session.project.clone(),
            title: place.clone(),
            text: text.clone(),
            status: Some(status.clone()),
            voice_text: None,
            failure: Some(Failure { error: error.to_owned(), detail }),
            message_id: None,
            role: None,
            task_id: None,
            about_task_id: None,
            action_id: None,
            file: None,
            reply_to: None,
            profile: None,
            say: None,
            quiet: false,
            created_at: now_ms(),
        };
        // With a Retry, the ask is its notification.
        if self.deliver(&message, pane.is_none()).await?.sent == 0 {
            return Ok(());
        }
        let Some(pane) = pane else { return Ok(()) };
        let (options, resets_at) = if error == "rate_limit" {
            self.rate_limit_options(&session.account_id).await
        } else {
            (vec![retry()], None)
        };
        let mut ask = self.new_ask(session, AskKind::Choice, title.clone(), shortened(&text, TEXT_LENGTH), LIFETIME);
        ask.options = Some(options);
        let Some(opened) = self.open_ask(ask, Glance::new(place, status), Notify::Now, Landing::Failure).await? else { return Ok(()) };
        let terminal = async {
            tokio::select! {
                () = transcript::moves_on(failed.transcript.clone(), failed.offset) => Outcome::Terminal,
                () = pane.ends() => Outcome::Terminal,
            }
        };
        let outcome = self.wait(&opened, terminal, std::future::pending()).await;
        let chosen = match &outcome {
            Outcome::Phone(answer) => answer.option_id.clone(),
            _ => None,
        };
        self.close_ask(opened, &outcome).await;
        self.retries.clear(&session.id).await;
        match chosen.as_deref() {
            Some(RETRY) => {
                pane.type_line(CONTINUE).await?;
            }
            Some(WAIT) => {
                if let Some(resets_at) = resets_at {
                    self.wait_for_reset(failed, pane, resets_at).await?;
                }
            }
            Some(chosen) => {
                if let Some(alias) = chosen.strip_prefix(SWITCH) {
                    self.switch_alias(&session.id, alias).await?;
                }
            }
            None => {}
        }
        Ok(())
    }

    /// Wait, when the account's reset time is known (else Retry), and the other aliases with the most left; with
    /// the reset time.
    async fn rate_limit_options(&self, account_id: &str) -> (Vec<AskOption>, Option<i64>) {
        let limits = self.limits().await;
        let resets_at = limits.get(account_id).and_then(limits::resets_at).filter(|at| *at > now_ms());
        let mut options = vec![match resets_at {
            Some(at) => AskOption { id: WAIT.to_owned(), label: format!("Wait till {}", clock(at)) },
            None => retry(),
        }];
        let mut others: Vec<(String, Option<i64>)> = crate::accounts::aliases()
            .into_iter()
            .filter(|(_, account)| account != account_id)
            .map(|(alias, account)| (alias, limits.get(&account).map(limits::left)))
            .filter(|(_, left)| *left != Some(0))
            .collect();
        // The most left first; an account that never reported its limits last.
        others.sort_by_key(|(_, left)| std::cmp::Reverse(left.unwrap_or(-1)));
        options.extend(others.into_iter().take(SWITCHES).map(|(alias, left)| AskOption {
            id: format!("{SWITCH}{alias}"),
            label: left.map_or_else(|| alias.clone(), |left| format!("{alias} · {left}% left")),
        }));
        (options, resets_at)
    }

    /// Types `continue` once the account's limit is back, unless the session went on or ended meanwhile.
    async fn wait_for_reset(&self, failed: &Failed, pane: &Running, resets_at: i64) -> Result<()> {
        let left = Duration::from_millis((resets_at - now_ms()).max(0) as u64) + AFTER_RESET;
        let wait = test_wait().unwrap_or(left);
        log!("failures: {} waits till {}", failed.session.id, clock(resets_at));
        tokio::time::sleep(wait).await;
        if !transcript::moved_on(failed.transcript.as_deref(), failed.offset) {
            pane.type_line(CONTINUE).await?;
        }
        Ok(())
    }
}

fn retry() -> AskOption {
    AskOption { id: RETRY.to_owned(), label: "Retry".to_owned() }
}

/// `16:05` today, `Mon 09:00` another day: local time.
pub(super) fn clock(at: i64) -> String {
    let Some(at) = chrono::DateTime::from_timestamp_millis(at).map(|at| at.with_timezone(&chrono::Local)) else {
        return String::new();
    };
    let format = if at.date_naive() == chrono::Local::now().date_naive() { "%H:%M" } else { "%a %H:%M" };
    at.format(format).to_string()
}

/// `40 s`, `16 min`.
pub(super) fn span(time: Duration) -> String {
    match time.as_secs() {
        seconds if seconds < 60 => format!("{seconds} s"),
        seconds => format!("{} min", (seconds + 30) / 60),
    }
}

pub(super) fn test_wait() -> Option<Duration> {
    std::env::var("OTTO_RETRY_AFTER").ok()?.parse().ok().map(Duration::from_secs)
}
