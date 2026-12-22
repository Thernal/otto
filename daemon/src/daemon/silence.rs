//! Workers that hang mid-turn. A worker of Otto's that is `working` but takes no step — no hook (a tool call is one),
//! nothing new in its transcript, no token streamed on its screen — for `workerSilentMinutes` (15, `settings`) is shown
//! to Otto, once per silence, with its pane's last lines. Time spent waiting is counted apart, not as silence: inside a
//! shell command its turn runs (`otto queue`, a build, a loop over a background shell it waits on) or while it holds a
//! lease. A wait four times that long with no step is told too, saying what it waits on.

use super::failure::span;
use super::{Daemon, settings, transcript};
use crate::log::log;
use crate::protocol::LiveState;
use crate::tmux;
use serde_json::Value;
use std::collections::HashMap;
use std::sync::Arc;
use std::time::Duration;
use tokio::time::Instant;

/// How often the workers are looked at, at most; a third of the threshold when that is shorter (the tests').
const LOOK: Duration = Duration::from_secs(30);
/// A wait this many times the threshold, with no step, is told too.
const WAIT_TIMES: u32 = 4;
const SCREEN_LINES: usize = 25;
const COMMAND_LENGTH: usize = 100;

/// What shows a worker took a step: these change.
#[derive(Debug, Default, Clone, PartialEq)]
struct Mark {
    /// Its last hook.
    state_at: i64,
    /// Its transcript's length.
    transcript: u64,
    /// The tokens its turn streamed so far, from its screen.
    streamed: Option<String>,
}

/// A worker's quiet since its last step.
#[derive(Debug, Default)]
struct Quiet {
    mark: Mark,
    /// Counted as silence.
    silent: Duration,
    /// Spent waiting, counted apart.
    waited: Duration,
    told: bool,
}

/// One look at a worker: what to do.
#[derive(Debug, PartialEq)]
enum Verdict {
    Fine,
    /// Silent past the threshold.
    Silent,
    /// Waiting, with no step, past four times the threshold.
    Waiting,
}

impl Quiet {
    /// Counts `elapsed` since the last look, the worker's mark now, and what it waits on if anything.
    fn look(&mut self, mark: Mark, elapsed: Duration, waiting: bool, threshold: Duration) -> Verdict {
        if mark != self.mark {
            *self = Quiet { mark, ..Quiet::default() };
            return Verdict::Fine;
        }
        if waiting {
            self.waited += elapsed;
        } else {
            self.silent += elapsed;
        }
        if self.told {
            return Verdict::Fine;
        }
        if self.silent >= threshold {
            self.told = true;
            return Verdict::Silent;
        }
        if self.silent + self.waited >= threshold * WAIT_TIMES {
            self.told = true;
            return Verdict::Waiting;
        }
        Verdict::Fine
    }
}

pub async fn watch(daemon: Arc<Daemon>) {
    let mut quiet: HashMap<String, Quiet> = HashMap::new();
    let mut last = Instant::now();
    loop {
        let threshold = settings::settings().worker_silent();
        tokio::time::sleep(LOOK.min(threshold / 3).max(Duration::from_secs(1))).await;
        let elapsed = last.elapsed();
        last = Instant::now();
        let workers: Vec<_> = daemon
            .sessions
            .all()
            .await
            .into_iter()
            .filter(|(_, known)| {
                known.task.is_some() && known.pane.is_some() && (known.live.state == LiveState::Working || known.silent)
            })
            .collect();
        quiet.retain(|id, _| workers.iter().any(|(worker, _)| worker == id));
        for (session_id, known) in workers {
            let Some(pane) = &known.pane else { continue };
            let screen = pane.peek().await.unwrap_or_default();
            // A turn stopped with Esc fires no hook: its screen says it waits at its prompt — no hang.
            if tmux::turn(&screen) == tmux::Turn::Idle {
                quiet.remove(&session_id);
                continue;
            }
            let mark = Mark {
                state_at: known.state_at,
                transcript: known.transcript.as_ref().and_then(|path| std::fs::metadata(path).ok()).map_or(0, |file| file.len()),
                streamed: tmux::streamed(&screen),
            };
            let waits_on = daemon.waits_on(&session_id, known.transcript.as_deref()).await;
            let entry = quiet.entry(session_id.clone()).or_insert_with(|| Quiet { mark: mark.clone(), ..Quiet::default() });
            let stepped = entry.mark != mark;
            let verdict = entry.look(mark, elapsed, waits_on.is_some(), threshold);
            if stepped && known.silent {
                daemon.set_point(&session_id, LiveState::Working, None, None, false).await;
            }
            if verdict == Verdict::Fine {
                continue;
            }
            let short = &session_id[..session_id.len().min(8)];
            let project = &known.live.project;
            let mut text = match verdict {
                Verdict::Silent => format!(
                    "Worker {short} in {project} ({session_id}) has taken no step for {} while working: no tool \
                     call, no output, no hook.",
                    span(entry.silent)
                ),
                _ => format!(
                    "Worker {short} in {project} ({session_id}) has taken no step for {}, waiting on {}.",
                    span(entry.silent + entry.waited),
                    waits_on.as_deref().unwrap_or("something")
                ),
            };
            if verdict == Verdict::Silent && entry.waited >= Duration::from_secs(60) {
                text.push_str(&format!(" Besides, {} went to waiting, not counted.", span(entry.waited)));
            }
            text.push_str(&format!(
                " Its screen:\n```\n{}\n```\nworker_peek shows more; worker_interrupt stops its turn.",
                last_lines(&screen)
            ));
            log!("silence: {session_id} {verdict:?} ({} silent, {} waiting)", span(entry.silent), span(entry.waited));
            // Silent mid-turn is stuck; a long wait on a command or a lease is not.
            if verdict == Verdict::Silent {
                let said = format!("Silent for {}", span(entry.silent));
                daemon.set_point(&session_id, LiveState::Stuck, Some(super::point::screen(&screen)), Some(said), true).await;
            }
            daemon.notice(known.task.clone(), text, super::assistant::triage::Kind::Stuck).await;
        }
    }
}

impl Daemon {
    /// What the session's turn waits on, if anything: the shell command it is inside, or the leases it holds.
    async fn waits_on(&self, session_id: &str, transcript: Option<&std::path::Path>) -> Option<String> {
        if let Some((tool, input)) = transcript::pending_tool(transcript)
            && tool == "Bash"
        {
            return Some(format!("`{}`", command(&input)));
        }
        let held = self.held_by(&format!("session:{session_id}")).await;
        (!held.is_empty()).then(|| format!("its lease of {}", held.join(", ")))
    }
}

/// A Bash call's command, on one line and short.
fn command(input: &Value) -> String {
    let command = input["command"].as_str().unwrap_or_default().split_whitespace().collect::<Vec<_>>().join(" ");
    super::ask::shortened(&command, COMMAND_LENGTH)
}

fn last_lines(screen: &str) -> String {
    let lines: Vec<&str> = screen.lines().map(str::trim_end).filter(|line| !line.trim().is_empty()).collect();
    lines[lines.len().saturating_sub(SCREEN_LINES)..].join("\n")
}

#[cfg(test)]
mod tests {
    use super::{Mark, Quiet, Verdict};
    use std::time::Duration;

    const MINUTE: Duration = Duration::from_secs(60);
    const THRESHOLD: Duration = Duration::from_secs(15 * 60);

    fn mark(state_at: i64) -> Mark {
        Mark { state_at, transcript: 100, streamed: Some("4".into()) }
    }

    #[test]
    fn a_worker_silent_past_the_threshold_is_told_once() {
        let mut quiet = Quiet { mark: mark(1), ..Quiet::default() };
        for _ in 0..14 {
            assert_eq!(quiet.look(mark(1), MINUTE, false, THRESHOLD), Verdict::Fine);
        }
        assert_eq!(quiet.look(mark(1), MINUTE, false, THRESHOLD), Verdict::Silent);
        for _ in 0..30 {
            assert_eq!(quiet.look(mark(1), MINUTE, false, THRESHOLD), Verdict::Fine);
        }
    }

    #[test]
    fn a_step_starts_a_new_silence() {
        let mut quiet = Quiet { mark: mark(1), ..Quiet::default() };
        for _ in 0..15 {
            quiet.look(mark(1), MINUTE, false, THRESHOLD);
        }
        assert!(quiet.told);
        assert_eq!(quiet.look(mark(2), MINUTE, false, THRESHOLD), Verdict::Fine);
        assert_eq!(quiet.silent, Duration::ZERO);
        let streamed = Mark { streamed: Some("5".into()), ..mark(2) };
        for _ in 0..14 {
            assert_eq!(quiet.look(mark(2), MINUTE, false, THRESHOLD), Verdict::Fine);
        }
        assert_eq!(quiet.look(streamed.clone(), MINUTE, false, THRESHOLD), Verdict::Fine, "a token streamed is a step");
        for _ in 0..14 {
            quiet.look(streamed.clone(), MINUTE, false, THRESHOLD);
        }
        assert_eq!(quiet.look(streamed, MINUTE, false, THRESHOLD), Verdict::Silent, "told again for the new silence");
    }

    #[test]
    fn waiting_on_a_build_is_no_silence_but_a_long_wait_is_told() {
        let mut quiet = Quiet { mark: mark(1), ..Quiet::default() };
        for _ in 0..59 {
            assert_eq!(quiet.look(mark(1), MINUTE, true, THRESHOLD), Verdict::Fine);
        }
        assert_eq!(quiet.silent, Duration::ZERO);
        assert_eq!(quiet.look(mark(1), MINUTE, true, THRESHOLD), Verdict::Waiting);
    }

    #[test]
    fn silence_after_a_wait_counts_only_itself() {
        let mut quiet = Quiet { mark: mark(1), ..Quiet::default() };
        for _ in 0..40 {
            quiet.look(mark(1), MINUTE, true, THRESHOLD);
        }
        for _ in 0..14 {
            assert_eq!(quiet.look(mark(1), MINUTE, false, THRESHOLD), Verdict::Fine);
        }
        assert_eq!(quiet.look(mark(1), MINUTE, false, THRESHOLD), Verdict::Silent);
        assert_eq!(quiet.waited, 40 * MINUTE);
    }
}
