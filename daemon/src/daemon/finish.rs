//! A worker's finished turns: Otto hears of every one. Its `Stop` hook decides each as it ends (`hook`, then
//! `assistant::tools`, which logs the decision as a `finish:` line). A turn the daemon never heard a `Stop` for — no
//! hook ran, or `otto hook` could not reach the daemon — is read from the worker's transcript once its screen shows
//! the prompt a minute after the turn ended, and decided the same way, as its `Stop` would have been. A worker whose
//! report said `working` and that has sat at its prompt since, its transcript unchanged for `workerSilentMinutes`, is
//! shown to Otto once: nothing woke it.

use super::{Daemon, settings, transcript};
use crate::log::{log, now_ms};
use crate::protocol::{LiveState, TaskState};
use crate::tmux;
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::path::Path;
use std::sync::Arc;
use std::time::Duration;

/// How often the workers are looked at.
const LOOK: Duration = Duration::from_secs(30);
/// How long after a turn ended its `Stop` is waited for (ms): a hook takes a second or two.
const GRACE: i64 = 60_000;

/// How often the workers are looked at, and how long a `Stop` is waited for (ms); `OTTO_FINISH_AFTER`, in seconds,
/// replaces both, for the tests.
fn timing() -> (Duration, i64) {
    match std::env::var("OTTO_FINISH_AFTER").ok().and_then(|seconds| seconds.parse::<u64>().ok()) {
        Some(seconds) => (Duration::from_secs(seconds.max(1)), seconds as i64 * 1000),
        None => (LOOK, GRACE),
    }
}
const SCREEN_LINES: usize = 15;

/// The last finished turn of a worker's the daemon decided on.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Finished {
    /// When it was decided (ms): every turn that ended before is accounted for.
    pub at: i64,
    /// Its report's state (`done`, `working` …); `None` with no report, for a failure, or from the first look.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub state: Option<String>,
}

impl Finished {
    /// A `Stop` (or `StopFailure`) decided now, its last message `said`.
    pub fn now(said: Option<&str>) -> Self {
        Finished { at: now_ms(), state: said.and_then(state_of) }
    }
}

/// The state word of the report `message` ends with.
fn state_of(message: &str) -> Option<String> {
    super::assistant::report::parse(message).map(|report| report.state.word().to_owned())
}

/// One look at a worker idle at its prompt.
#[derive(Debug, PartialEq)]
enum Verdict {
    Fine,
    /// Its last turn ended a minute ago or more, and no `Stop` came for it.
    Unreported,
    /// It said `working`, and nothing has happened since.
    Quiet,
}

/// At `now`: `finished`, the daemon's last decision; `ended`, when the transcript's last ended turn was written;
/// `written`, when the transcript last changed; `quiet`, how long a `working` worker may sit with nothing new (ms).
fn verdict(finished: &Finished, ended: Option<i64>, written: i64, now: i64, quiet: i64, grace: i64) -> Verdict {
    if let Some(ended) = ended
        && ended > finished.at
    {
        return if now - ended >= grace { Verdict::Unreported } else { Verdict::Fine };
    }
    let since = finished.at.max(written);
    if finished.state.as_deref() == Some("working") && now - since >= quiet { Verdict::Quiet } else { Verdict::Fine }
}

/// What a look last read of a transcript, kept while it does not grow: a 2 MB read every half minute otherwise.
struct Read {
    length: u64,
    turn: Option<transcript::Turn>,
}

pub async fn watch(daemon: Arc<Daemon>) {
    let mut read: HashMap<String, Read> = HashMap::new();
    // The decision (`Finished::at`) a quiet worker was last shown to Otto for: once per `working`.
    let mut told: HashMap<String, i64> = HashMap::new();
    let (look, grace) = timing();
    loop {
        tokio::time::sleep(look).await;
        let quiet = settings::settings().worker_silent().as_millis() as i64;
        let workers: Vec<_> = daemon
            .sessions
            .all()
            .await
            .into_iter()
            .filter(|(_, known)| known.task.is_some() && known.pane.is_some() && known.transcript.is_some())
            .collect();
        read.retain(|id, _| workers.iter().any(|(worker, _)| worker == id));
        told.retain(|id, _| workers.iter().any(|(worker, _)| worker == id));
        for (session_id, known) in workers {
            let (Some(task), Some(pane), Some(path)) = (&known.task, &known.pane, &known.transcript) else { continue };
            let (turn, written) = last_turn(&mut read, &session_id, path);
            let now = now_ms();
            // First seen (a worker new, or from before the daemon kept this): what ended before now is taken as
            // decided by its `Stop`.
            let Some(finished) = known.finished.clone() else {
                daemon.sessions.set_finished(&session_id, Finished { at: now, state: None }).await;
                continue;
            };
            let screen = pane.peek().await.unwrap_or_default();
            if tmux::turn(&screen) != tmux::Turn::Idle || daemon.screens.narrowed(&pane.pane).await {
                continue;
            }
            match verdict(&finished, turn.as_ref().map(|turn| turn.at), written, now, quiet, grace) {
                Verdict::Fine => {}
                Verdict::Unreported => {
                    let Some(turn) = turn else { continue };
                    daemon.unreported(&session_id, task, &known, turn).await;
                }
                Verdict::Quiet if told.get(&session_id) != Some(&finished.at) => {
                    told.insert(session_id.clone(), finished.at);
                    daemon.quiet_worker(&session_id, task, &known, &finished, &screen, now).await;
                }
                Verdict::Quiet => {}
            }
        }
    }
}

/// The transcript's last ended turn and when it was last written (ms), read again only once it grew.
fn last_turn(read: &mut HashMap<String, Read>, session_id: &str, path: &Path) -> (Option<transcript::Turn>, i64) {
    let metadata = std::fs::metadata(path).ok();
    let length = metadata.as_ref().map_or(0, std::fs::Metadata::len);
    let written = metadata
        .and_then(|metadata| metadata.modified().ok())
        .and_then(|time| time.duration_since(std::time::UNIX_EPOCH).ok())
        .map_or(0, |since| since.as_millis() as i64);
    if let Some(known) = read.get(session_id)
        && known.length == length
    {
        return (known.turn.clone(), written);
    }
    let turn = transcript::last_turn(path);
    read.insert(session_id.to_owned(), Read { length, turn: turn.clone() });
    (turn, written)
}

impl Daemon {
    /// A worker's turn that ended with no `Stop` the daemon heard: decided as that `Stop` would have been.
    async fn unreported(&self, session_id: &str, task: &str, known: &super::live::Known, turn: transcript::Turn) {
        let short = &session_id[..session_id.len().min(8)];
        let ended = chrono::DateTime::from_timestamp_millis(turn.at)
            .map(|time| time.with_timezone(&chrono::Local).format("%H:%M:%S").to_string())
            .unwrap_or_default();
        log!("finish: {short} (task {task}) its turn that ended {ended} came with no Stop; deciding it from its transcript");
        self.sessions.set_finished(session_id, Finished { at: now_ms(), state: state_of(&turn.text) }).await;
        if matches!(known.live.state, LiveState::Working | LiveState::Stuck) {
            let (state, line) = super::live::turn_ended(&turn.text);
            self.mark(session_id, state, &line).await;
        }
        let project = self.worker_project(task, session_id, known).await;
        self.worker_event(task, session_id, &project, &known.live.alias, "Stop", turn.text).await;
    }

    /// A worker that said `working` and has sat at its prompt since, nothing new in its transcript. Not for a task
    /// Otto already closed (on its Mac, which keeps the tasks).
    async fn quiet_worker(&self, session_id: &str, task: &str, known: &super::live::Known, finished: &Finished, screen: &str, now: i64) {
        let short = &session_id[..session_id.len().min(8)];
        if self.tasks.get(task).await.is_some_and(|task| matches!(task.state, TaskState::Done | TaskState::Failed)) {
            return log!("finish: {short} (task {task}) said working and sits at its prompt, its task closed; nothing to tell");
        }
        let project = self.worker_project(task, session_id, known).await;
        let quiet = super::failure::span(Duration::from_millis((now - finished.at).max(0) as u64));
        log!("finish: {short} (task {task}) said working {quiet} ago and sits at its prompt since; Otto told now");
        let text = format!(
            "Worker {short} in {project} ({session_id}) said `working` {quiet} ago and has sat at its prompt since, \
             nothing new in its transcript: nothing woke it. Its screen:\n```\n{}\n```\nworker_peek shows more; \
             worker_send gives it its next step.",
            last_lines(screen)
        );
        self.notice(Some(task.to_owned()), text, super::assistant::triage::Kind::Stuck).await;
    }

    /// The project a worker of `task` was started in, as its task says, else as its session last did.
    async fn worker_project(&self, task: &str, session_id: &str, known: &super::live::Known) -> String {
        let started = self.tasks.get(task).await.and_then(|task| task.workers.get(session_id).map(|worker| worker.project.clone()));
        started.filter(|project| !project.is_empty()).unwrap_or_else(|| known.live.project.clone())
    }
}

fn last_lines(screen: &str) -> String {
    let lines: Vec<&str> = screen.lines().map(str::trim_end).filter(|line| !line.trim().is_empty()).collect();
    lines[lines.len().saturating_sub(SCREEN_LINES)..].join("\n")
}

#[cfg(test)]
mod tests {
    use super::*;

    const MINUTE: i64 = 60_000;
    const QUIET: i64 = 15 * MINUTE;
    /// 2026-11-21 09:14:05.202, worker 1333de53's last turn's end.
    const ENDED: i64 = 1_795_238_045_202;

    fn finished(at: i64, state: Option<&str>) -> Finished {
        Finished { at, state: state.map(str::to_owned) }
    }

    #[test]
    fn a_turn_whose_stop_never_came_is_decided_a_minute_after_it_ended() {
        // The last decision is the turn before (09:06:47, `working`); the transcript ends in a turn at 09:14:05.
        let before = finished(ENDED - 7 * MINUTE, Some("working"));
        assert_eq!(verdict(&before, Some(ENDED), ENDED + 1_000, ENDED + 30_000, QUIET, GRACE), Verdict::Fine, "its Stop may still come");
        assert_eq!(verdict(&before, Some(ENDED), ENDED + 1_000, ENDED + GRACE, QUIET, GRACE), Verdict::Unreported);
        // An idle compaction an hour later writes to the transcript: the turn is still the one that ended.
        assert_eq!(verdict(&before, Some(ENDED), ENDED + 53 * MINUTE, ENDED + 54 * MINUTE, QUIET, GRACE), Verdict::Unreported);
    }

    #[test]
    fn a_turn_its_stop_decided_is_not_decided_again() {
        // The Stop came 1.3 s after the message was written.
        let stopped = finished(ENDED + 1_272, Some("done"));
        assert_eq!(verdict(&stopped, Some(ENDED), ENDED + 2_000, ENDED + 60 * MINUTE, QUIET, GRACE), Verdict::Fine);
        // Decided from the transcript: `at` is the look's time, after the turn.
        let decided = finished(ENDED + GRACE, Some("done"));
        assert_eq!(verdict(&decided, Some(ENDED), ENDED + 2_000, ENDED + 3 * GRACE, QUIET, GRACE), Verdict::Fine);
        // No turn ended yet.
        assert_eq!(verdict(&finished(ENDED, None), None, ENDED, ENDED + 60 * MINUTE, QUIET, GRACE), Verdict::Fine);
    }

    #[test]
    fn a_worker_that_said_working_and_sits_unwoken_is_shown() {
        let working = finished(ENDED + 1_000, Some("working"));
        assert_eq!(verdict(&working, Some(ENDED), ENDED + 1_500, ENDED + 14 * MINUTE, QUIET, GRACE), Verdict::Fine);
        assert_eq!(verdict(&working, Some(ENDED), ENDED + 1_500, ENDED + 16 * MINUTE, QUIET, GRACE), Verdict::Quiet);
        // Its transcript moved (a background job's output, a compaction): quiet since then only.
        assert_eq!(verdict(&working, Some(ENDED), ENDED + 10 * MINUTE, ENDED + 16 * MINUTE, QUIET, GRACE), Verdict::Fine);
        // Done, a question, no report: Otto had it; nothing to wake.
        for state in [Some("done"), Some("question"), None] {
            assert_eq!(verdict(&finished(ENDED + 1_000, state), Some(ENDED), ENDED, ENDED + 120 * MINUTE, QUIET, GRACE), Verdict::Fine);
        }
    }

    #[test]
    fn a_stop_s_decision_keeps_its_report_s_state() {
        assert_eq!(Finished::now(Some("All set.\n\nREPORT\nstate: working\nchanged:\n- a walk runs")).state.as_deref(), Some("working"));
        assert_eq!(Finished::now(Some("All set, tests pass.")).state, None);
        assert_eq!(Finished::now(None).state, None);
        let kept: Finished = serde_json::from_str(r#"{"at":5,"state":"done"}"#).unwrap();
        assert_eq!(kept, finished(5, Some("done")));
        assert_eq!(serde_json::to_string(&finished(5, None)).unwrap(), r#"{"at":5}"#);
    }
}
