//! Which events wake Otto, and when. Every event used to be a turn of its own — the whole context read again to
//! answer `-`. Now each source says what its event is (`Kind`), and that decides its `Urgency`: what needs a decision
//! wakes Otto at once; what Otto should act on, not at once, waits for a window and goes with the others that came
//! meanwhile, as one message; what the daemon handled itself never wakes Otto — its line goes with the next message
//! that does, and with the handoff.

use super::report::{Report, State};
use std::collections::VecDeque;

/// The handled lines kept for the next message, at most: the newest.
pub const HANDLED_KEPT: usize = 30;
/// A handled line's characters, at most.
const HANDLED_LINE: usize = 240;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Urgency {
    /// A decision: Otto is woken at once.
    Now,
    /// For Otto to act on, not at once: it waits for the window.
    Soon,
    /// The daemon handled it: Otto hears of it with its next message.
    Handled,
}

/// What an event is, as its source knows it.
#[derive(Debug, Clone, PartialEq)]
pub enum Kind {
    /// A worker's turn ended: its report, when its last message held one, and whether Otto set a next step for the
    /// task's done.
    Finished { report: Option<Report>, next: bool },
    /// A worker's turn failed: a passing error, which the daemon resumes, or another.
    Failed { passing: bool },
    /// A worker asks the owner on the phone.
    Asks,
    /// A worker's session ended.
    Ended,
    /// A worker launched late reported itself; a start relayed to another Mac started.
    Started,
    /// A worker held at start (again), gone before it reported, a start that failed, a worker silent, a session that
    /// keeps failing.
    Stuck,
    /// The network is back: everything went on, or something still fails.
    Outage { failing: bool },
    /// An action card ended — done, declined, expired — or failed, or was not made.
    Card { failed: bool },
    /// Something to pass on to the owner, not urgent (a secret's login expiring).
    Tell,
    /// From another Mac, which says no kind: as before, at once.
    Unknown,
}

/// Whether a task is a step of a larger plan, so Otto is woken when it is done: it has a next step set, or a
/// workbench directory. A plain task has neither; the daemon closes it and Otto hears of it later.
pub fn part_of_plan(next: bool, workbench: bool) -> bool {
    next || workbench
}

pub fn urgency(kind: &Kind) -> Urgency {
    match kind {
        Kind::Finished { report: Some(report), next } => match report.state {
            State::Done if report.verified() && !next => Urgency::Handled,
            State::Done => Urgency::Soon,
            State::Working => Urgency::Handled,
            State::Question | State::Blocked | State::Failed => Urgency::Now,
        },
        Kind::Finished { report: None, .. } => Urgency::Soon,
        Kind::Failed { passing: true } | Kind::Ended | Kind::Started | Kind::Outage { failing: false } => Urgency::Handled,
        Kind::Failed { passing: false }
        | Kind::Asks
        | Kind::Stuck
        | Kind::Outage { failing: true }
        | Kind::Card { failed: true }
        | Kind::Unknown => Urgency::Now,
        Kind::Card { failed: false } | Kind::Tell => Urgency::Soon,
    }
}

/// Whether the owner's chat shows the event — in its task's thread, and so in the apps' main chat too, without a push:
/// a task done, a question or a wait, a failure. A turn that ended working or with no report, a start, an end, a
/// passing error, a card's end, a line to pass on: Otto hears of them, the owner hears from Otto; their text stays in
/// the task's thread of the archive, kept from the chat (`Archive::add_quiet`).
pub fn shown(kind: &Kind) -> bool {
    match kind {
        Kind::Finished { report: Some(report), .. } => report.state != State::Working,
        Kind::Finished { report: None, .. } => false,
        Kind::Failed { passing } => !passing,
        Kind::Asks | Kind::Stuck | Kind::Outage { failing: true } | Kind::Card { failed: true } | Kind::Unknown => true,
        Kind::Ended | Kind::Started | Kind::Outage { failing: false } | Kind::Card { failed: false } | Kind::Tell => false,
    }
}

/// Whether the owner's chat shows it, as a finish line in daemon.log says it.
pub fn seen(shown: bool) -> &'static str {
    if shown { "in the owner's chat" } else { "not in the owner's chat" }
}

/// How Otto hears of an event of this urgency, as a finish line in daemon.log says it.
pub fn heard(urgency: Urgency) -> &'static str {
    match urgency {
        Urgency::Now => "Otto told now",
        Urgency::Soon => "Otto told with the window's events",
        Urgency::Handled => "Otto hears of it with its next message",
    }
}

/// The title of the handled lines a message to Otto carries, an event's or the owner's.
pub const HANDLED: &str = "Handled by the daemon meanwhile — nothing to do:";

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Event {
    pub text: String,
    pub task_id: Option<String>,
    pub urgency: Urgency,
    /// A worker's turn end: its session. A later one of the same worker stands for both, so Otto gets one per worker.
    pub worker: Option<String>,
    /// Its line among the handled ones, when the text's first line is not it.
    pub line: Option<String>,
}

impl Event {
    pub fn new(text: &str, task_id: Option<String>, urgency: Urgency) -> Self {
        Self { text: text.to_owned(), task_id, urgency, worker: None, line: None }
    }

    /// Its one line among the handled ones, shortened.
    fn handled_line(&self) -> String {
        let line = self.line.as_deref().unwrap_or_else(|| self.text.lines().next().unwrap_or_default()).trim();
        match line.char_indices().nth(HANDLED_LINE) {
            Some((index, _)) => format!("{}…", &line[..index]),
            None => line.to_owned(),
        }
    }
}

/// What goes to Otto as one message: the events that wait for it, and the lines of those the daemon handled.
#[derive(Debug, Default, PartialEq, Eq)]
pub struct Message {
    pub events: Vec<Event>,
    pub handled: Vec<Event>,
}

impl Message {
    /// The message's text: one event as it always was, several numbered, the handled lines last.
    pub fn text(&self) -> String {
        let mut text = match self.events.as_slice() {
            [event] => format!("[otto-event]\n{}", event.text),
            events => {
                let items: Vec<String> = events.iter().enumerate().map(|(index, event)| format!("{}. {}", index + 1, event.text)).collect();
                format!("[otto-event] {} events\n\n{}", events.len(), items.join("\n\n"))
            }
        };
        if !self.handled.is_empty() {
            text.push_str("\n\n");
            text.push_str(&handled_lines(HANDLED, &self.handled));
        }
        text
    }

    /// The task its answers are about: the one its events share, else none.
    pub fn task_id(&self) -> Option<String> {
        let first = self.events.first()?.task_id.clone()?;
        self.events.iter().all(|event| event.task_id.as_deref() == Some(first.as_str())).then_some(first)
    }
}

/// Handled events as lines under `title`: each one's line, shortened.
pub fn handled_lines(title: &str, handled: &[Event]) -> String {
    let mut text = title.to_owned();
    for event in handled {
        text.push_str(&format!("\n- {}", event.handled_line()));
    }
    text
}

/// The events not sent yet, and when the waiting ones go. Times are milliseconds since the epoch, passed in.
#[derive(Debug, Default)]
pub struct Batch {
    window: i64,
    due: Option<i64>,
    waiting: Vec<Event>,
    handled: VecDeque<Event>,
}

impl Batch {
    pub fn new(window_ms: i64) -> Self {
        Self { window: window_ms.max(0), ..Self::default() }
    }

    pub fn set_window(&mut self, window_ms: i64) {
        self.window = window_ms.max(0);
    }

    /// An event at `now`: what goes to Otto now — for one that cannot wait, everything with it; else nothing yet. A
    /// worker's turn end takes the place of the one before it, waiting or handled; a handled line said already goes.
    pub fn add(&mut self, event: Event, now: i64) -> Option<Message> {
        if let Some(worker) = &event.worker {
            self.waiting.retain(|earlier| earlier.worker.as_ref() != Some(worker));
            self.handled.retain(|earlier| earlier.worker.as_ref() != Some(worker));
            if self.waiting.is_empty() {
                self.due = None;
            }
        }
        if event.urgency == Urgency::Handled {
            let line = event.handled_line();
            self.handled.retain(|earlier| earlier.handled_line() != line);
        }
        match event.urgency {
            Urgency::Now => {
                self.waiting.push(event);
                Some(self.take())
            }
            Urgency::Soon if self.window == 0 => {
                self.waiting.push(event);
                Some(self.take())
            }
            Urgency::Soon => {
                self.waiting.push(event);
                self.due.get_or_insert(now + self.window);
                None
            }
            Urgency::Handled => {
                self.handled.push_back(event);
                while self.handled.len() > HANDLED_KEPT {
                    self.handled.pop_front();
                }
                None
            }
        }
    }

    /// The waiting events, once their window closed at `now`.
    pub fn due(&mut self, now: i64) -> Option<Message> {
        self.due.filter(|due| *due <= now).map(|_| self.take())
    }

    /// When the waiting events go.
    pub fn next_due(&self) -> Option<i64> {
        self.due
    }

    /// What waits, before the owner's message — which usually takes it into the owner's turn. Handled lines alone wait
    /// on: they never cost a turn.
    pub fn flush(&mut self) -> Option<Message> {
        (!self.waiting.is_empty()).then(|| self.take())
    }

    /// What goes with the owner's message: the waiting events as a message of their own before it, the handled lines
    /// in that one — else the handled lines alone, which the owner's message carries. Otto answers the owner knowing
    /// what the daemon did meanwhile: a task it closed, a worker that goes on.
    pub fn for_owner(&mut self) -> (Option<Message>, Vec<Event>) {
        match self.flush() {
            Some(message) => (Some(message), Vec::new()),
            None => (None, self.take_handled()),
        }
    }

    /// Handled lines taken for a message that was not sent: kept for the next, before any that came since.
    pub fn give_back(&mut self, handled: Vec<Event>) {
        for event in handled.into_iter().rev() {
            self.handled.push_front(event);
        }
        while self.handled.len() > HANDLED_KEPT {
            self.handled.pop_front();
        }
    }

    /// The handled lines, for the handoff.
    pub fn take_handled(&mut self) -> Vec<Event> {
        self.handled.drain(..).collect()
    }

    fn take(&mut self) -> Message {
        self.due = None;
        Message { events: std::mem::take(&mut self.waiting), handled: self.handled.drain(..).collect() }
    }
}

/// The owner's framed words, the handled lines after them.
pub fn owner_text(framed: String, handled: &[Event]) -> String {
    if handled.is_empty() {
        return framed;
    }
    format!("{framed}\n\n{}", handled_lines(HANDLED, handled))
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::daemon::assistant::report::parse;

    const MINUTE: i64 = 60_000;

    fn event(text: &str, task: &str, urgency: Urgency) -> Event {
        Event::new(text, Some(task.to_owned()), urgency)
    }

    fn worker_event(text: &str, line: &str, worker: &str, urgency: Urgency) -> Event {
        Event { worker: Some(worker.to_owned()), line: Some(line.to_owned()), ..event(text, "t", urgency) }
    }

    fn finished(message: &str, next: bool) -> Urgency {
        urgency(&Kind::Finished { report: parse(message), next })
    }

    #[test]
    fn a_report_decides_how_soon_otto_hears_of_a_finished_turn() {
        // Done and verified: the daemon closes the task; Otto is not woken — unless it set a next step.
        assert_eq!(finished("state: done\nverified: cargo test, 40 passed", false), Urgency::Handled);
        assert_eq!(finished("state: done\nverified: cargo test, 40 passed", true), Urgency::Soon);
        // Done but not checked: Otto decides, in the window.
        assert_eq!(finished("state: done\nverified: not verified", false), Urgency::Soon);
        assert_eq!(finished("state: done", false), Urgency::Soon);
        // It goes on by itself.
        assert_eq!(finished("state: working\nchanged:\n- two subagents explore", false), Urgency::Handled);
        // A decision: at once.
        assert_eq!(finished("state: question\nquestion: which branch? — recommend: main", false), Urgency::Now);
        assert_eq!(finished("state: blocked\nquestion: no token", false), Urgency::Now);
        assert_eq!(finished("state: failed\nverified: the build fails", false), Urgency::Now);
        // No report: Otto reads the message, in the window.
        assert_eq!(finished("All done, tests pass.", false), Urgency::Soon);
    }

    #[test]
    fn a_done_step_of_a_plan_wakes_otto_and_a_plain_task_does_not() {
        let done = "state: done\nverified: cargo test, 40 passed";
        // (a) a next step set; (b) a workbench only; (c) neither.
        assert_eq!(finished(done, part_of_plan(true, false)), Urgency::Soon);
        assert_eq!(finished(done, part_of_plan(false, true)), Urgency::Soon);
        assert_eq!(finished(done, part_of_plan(false, false)), Urgency::Handled);
        // The event carries the worker's REPORT block, so Otto can start the next step.
        let report = parse(done).unwrap();
        assert!(format!("w finished its turn: {}", report.render()).contains("cargo test, 40 passed"));
    }

    #[test]
    fn failures_questions_and_stuck_workers_wake_otto_at_once_and_routine_does_not() {
        assert_eq!(urgency(&Kind::Failed { passing: false }), Urgency::Now);
        assert_eq!(urgency(&Kind::Failed { passing: true }), Urgency::Handled);
        assert_eq!(urgency(&Kind::Asks), Urgency::Now);
        assert_eq!(urgency(&Kind::Stuck), Urgency::Now);
        assert_eq!(urgency(&Kind::Ended), Urgency::Handled);
        assert_eq!(urgency(&Kind::Started), Urgency::Handled);
        assert_eq!(urgency(&Kind::Outage { failing: false }), Urgency::Handled);
        assert_eq!(urgency(&Kind::Outage { failing: true }), Urgency::Now);
        assert_eq!(urgency(&Kind::Card { failed: false }), Urgency::Soon);
        assert_eq!(urgency(&Kind::Card { failed: true }), Urgency::Now);
        assert_eq!(urgency(&Kind::Tell), Urgency::Soon);
        assert_eq!(urgency(&Kind::Unknown), Urgency::Now);
    }

    #[test]
    fn events_in_one_window_reach_otto_as_one_message() {
        let mut batch = Batch::new(3 * MINUTE);
        assert_eq!(batch.add(event("a finished", "t1", Urgency::Soon), 0), None);
        assert_eq!(batch.next_due(), Some(3 * MINUTE));
        // Later ones join the window the first opened; it does not move.
        assert_eq!(batch.add(event("b finished", "t2", Urgency::Soon), 2 * MINUTE), None);
        assert_eq!(batch.add(event("c started", "t3", Urgency::Handled), 2 * MINUTE), None);
        assert_eq!(batch.next_due(), Some(3 * MINUTE));
        assert_eq!(batch.due(3 * MINUTE - 1), None);
        let message = batch.due(3 * MINUTE).unwrap();
        assert_eq!(message.events.len(), 2);
        assert_eq!(message.handled.len(), 1);
        assert_eq!(message.task_id(), None);
        assert_eq!(
            message.text(),
            "[otto-event] 2 events\n\n1. a finished\n\n2. b finished\n\nHandled by the daemon meanwhile — nothing to do:\n- c started"
        );
        assert_eq!(batch.next_due(), None);
        assert_eq!(batch.due(10 * MINUTE), None);
    }

    #[test]
    fn a_decision_takes_whatever_waits_with_it_at_once() {
        let mut batch = Batch::new(3 * MINUTE);
        batch.add(event("a finished", "t1", Urgency::Soon), 0);
        let message = batch.add(event("a asks", "t1", Urgency::Now), MINUTE).unwrap();
        assert_eq!(message.events.len(), 2);
        assert_eq!(message.task_id().as_deref(), Some("t1"));
        assert_eq!(batch.next_due(), None);
        // One alone keeps the text it always had.
        let message = batch.add(event("Worker 1a2b in Atlas failed: auth", "t1", Urgency::Now), 2 * MINUTE).unwrap();
        assert_eq!(message.text(), "[otto-event]\nWorker 1a2b in Atlas failed: auth");
    }

    #[test]
    fn handled_events_alone_never_wake_otto_and_ride_along_later() {
        let mut batch = Batch::new(3 * MINUTE);
        for n in 0..(HANDLED_KEPT + 5) {
            assert_eq!(batch.add(event(&format!("started {n}\nmore"), "t", Urgency::Handled), 0), None);
        }
        assert_eq!(batch.next_due(), None);
        assert_eq!(batch.due(i64::MAX), None);
        // The owner's message does not carry them: they wait on.
        assert_eq!(batch.flush(), None);
        let message = batch.add(event("x failed", "t", Urgency::Now), 0).unwrap();
        assert_eq!(message.handled.len(), HANDLED_KEPT);
        assert_eq!(message.handled[0].text, "started 5\nmore");
        assert!(message.text().ends_with(&format!("- started {}", HANDLED_KEPT + 4)));
        assert!(!message.text().contains("more"));
    }

    #[test]
    fn what_waits_goes_before_the_owners_message() {
        let mut batch = Batch::new(3 * MINUTE);
        batch.add(event("c started", "t3", Urgency::Handled), 0);
        batch.add(event("a finished", "t1", Urgency::Soon), 0);
        let message = batch.flush().unwrap();
        assert_eq!((message.events.len(), message.handled.len()), (1, 1));
        assert_eq!(batch.next_due(), None);
        assert_eq!(batch.flush(), None);
    }

    #[test]
    fn a_window_of_zero_sends_at_once_and_the_handoff_takes_the_handled() {
        let mut batch = Batch::new(0);
        assert!(batch.add(event("a finished", "t1", Urgency::Soon), 0).is_some());
        batch.add(event("b done", "t2", Urgency::Handled), 0);
        let handled = batch.take_handled();
        assert_eq!(handled.len(), 1);
        assert_eq!(handled_lines("Since your last event:", &handled), "Since your last event:\n- b done");
        assert!(batch.take_handled().is_empty());
    }

    /// What a recorded event was, from its text — the daemon's own words — and, for a finished turn, its report: the
    /// one its message holds, or with `label` (`{ "state", "verified" }`, as a reader judged the message) the one it
    /// would have held.
    fn recorded_kind(text: &str, label: Option<&serde_json::Value>) -> Option<Kind> {
        let first = text.lines().next().unwrap_or_default();
        let has = |words: &str| first.contains(words);
        Some(if has("finished its turn") {
            let message = text.split_once("Its last message:").map_or("", |(_, message)| message);
            let report = match label {
                Some(label) => {
                    let state = match label["state"].as_str().unwrap_or_default() {
                        "progress" => "working",
                        state => state,
                    };
                    let verified = if label["verified"] == true { "checked" } else { "not verified" };
                    parse(&format!("state: {state}\nverified: {verified}"))
                }
                None => parse(message),
            };
            Kind::Finished { report, next: false }
        } else if has("Your turn was cut off") {
            // Sent straight to the session, not an event of triage's: its own turn, as before.
            return None;
        } else if has(" failed: ") {
            let error = first.split(" failed: ").nth(1).unwrap_or_default();
            Kind::Failed { passing: ["overloaded", "server_error", "unknown"].iter().any(|passing| error.starts_with(passing)) }
        } else if has("asks the owner on the phone") {
            Kind::Asks
        } else if first.ends_with(" ended.") {
            Kind::Ended
        } else if has("has started now") || (has(" started on ") && !has("could not")) {
            Kind::Started
        } else if has("has not started") || has("still not started") || has("exited before") || has("could not start") || has("has taken no step") || has("keeps failing") {
            Kind::Stuck
        } else if has("The network is back") {
            Kind::Outage { failing: text.contains("Still failing") }
        } else if has("The card") || has("declined the card") {
            Kind::Card { failed: has(" failed") || has("was not made") }
        } else {
            Kind::Unknown
        })
    }

    /// The dry run: the messages Otto's session was sent, as recorded in its transcripts, against what the daemon
    /// sends now. `OTTO_REPLAY=<recorded.jsonl> [OTTO_LABELS=<labels.jsonl>] [OTTO_REPLAY_WINDOW=<s>] cargo test replay
    /// -- --ignored --nocapture`. Each line `{ "at", "local", "kind": owner | event | renew, "text" }`.
    #[test]
    #[ignore]
    fn replay() {
        use std::collections::BTreeMap;
        let Ok(path) = std::env::var("OTTO_REPLAY") else { return eprintln!("OTTO_REPLAY is not set") };
        let window = std::env::var("OTTO_REPLAY_WINDOW").ok().and_then(|seconds| seconds.parse::<i64>().ok()).unwrap_or(180) * 1000;
        let rows: Vec<serde_json::Value> =
            std::fs::read_to_string(&path).unwrap().lines().filter_map(|line| serde_json::from_str(line).ok()).collect();
        let labels: BTreeMap<i64, serde_json::Value> = std::env::var("OTTO_LABELS")
            .ok()
            .map(|path| std::fs::read_to_string(path).unwrap())
            .unwrap_or_default()
            .lines()
            .filter_map(|line| serde_json::from_str::<serde_json::Value>(line).ok())
            .filter_map(|label| Some((label["at"].as_i64()?, label)))
            .collect();
        // Per local day, and per evening (18:00 → 03:00 the next morning, named by its day): before, after.
        #[derive(Default)]
        struct Count {
            before: usize,
            events_before: usize,
            after: usize,
            events_after: usize,
            handled: usize,
        }
        let mut days: BTreeMap<String, Count> = BTreeMap::new();
        let mut evenings: BTreeMap<String, Count> = BTreeMap::new();
        let evening_of = |local: &str| -> Option<String> {
            let date = chrono::NaiveDateTime::parse_from_str(local, "%Y-%m-%d %H:%M:%S").ok()?;
            use chrono::Timelike;
            match date.hour() {
                18.. => Some(date.date().to_string()),
                ..3 => Some((date.date() - chrono::Days::new(1)).to_string()),
                _ => None,
            }
        };
        let mut batch = Batch::new(window);
        let mut last_local = String::new();
        // A message sent: a turn of Otto's — or taken into the turn of the owner's message that follows at once.
        let sent = |local: &str, events: bool, days: &mut BTreeMap<String, Count>, evenings: &mut BTreeMap<String, Count>| {
            for count in [days.entry(local[..10].to_owned()).or_default()].into_iter().chain(evening_of(local).map(|evening| evenings.entry(evening).or_default())) {
                count.after += 1;
                count.events_after += usize::from(events);
            }
        };
        for row in &rows {
            let (at, local, kind, text) = (row["at"].as_i64().unwrap(), row["local"].as_str().unwrap(), row["kind"].as_str().unwrap(), row["text"].as_str().unwrap());
            if let Some(due) = batch.next_due().filter(|due| *due <= at) {
                batch.due(due).unwrap();
                sent(&last_local, true, &mut days, &mut evenings);
            }
            last_local = local.to_owned();
            for count in [days.entry(local[..10].to_owned()).or_default()].into_iter().chain(evening_of(local).map(|evening| evenings.entry(evening).or_default())) {
                count.before += 1;
                count.events_before += usize::from(kind == "event");
            }
            match kind {
                "event" => match recorded_kind(text, labels.get(&at)) {
                    None => sent(local, true, &mut days, &mut evenings),
                    Some(kind) => {
                        let urgency = urgency(&kind);
                        if urgency == Urgency::Handled {
                            days.entry(local[..10].to_owned()).or_default().handled += 1;
                            if let Some(evening) = evening_of(local) {
                                evenings.entry(evening).or_default().handled += 1;
                            }
                        }
                        if batch.add(Event::new(text, None, urgency), at).is_some() {
                            sent(local, true, &mut days, &mut evenings);
                        }
                    }
                },
                // What waits goes first and is taken into the owner's turn (or the handoff's): one turn.
                _ => {
                    batch.flush();
                    sent(local, false, &mut days, &mut evenings);
                }
            }
        }
        if let Some(due) = batch.next_due() {
            batch.due(due);
            sent(&last_local, true, &mut days, &mut evenings);
        }
        let mode = if labels.is_empty() { "as recorded (no report blocks)" } else { "with the report each finished turn amounts to" };
        println!("\nDry run, window {} s, {mode}", window / 1000);
        println!("{:<22} {:>14} {:>14} {:>16} {:>8}", "", "turns before", "turns after", "events before→after", "handled");
        let total = days.values().fold(Count::default(), |mut total, day| {
            total.before += day.before;
            total.events_before += day.events_before;
            total.after += day.after;
            total.events_after += day.events_after;
            total.handled += day.handled;
            total
        });
        for (name, count) in days.iter().map(|(day, count)| (day.clone(), count)).chain(evenings.iter().map(|(day, count)| (format!("evening of {}", &day[5..]), count))).chain([("all".to_owned(), &total)]) {
            println!(
                "{name:<22} {:>14} {:>14} {:>10} → {:<5} {:>8}",
                count.before, count.after, count.events_before, count.events_after, count.handled
            );
        }
    }

    /// 2026-11-21: worker 1333de53 reported `working` three times, then done and verified at 09:14; the daemon closed
    /// the task and told the owner, and its line waited for Otto's next message. The next was the owner's, three hours
    /// later ("vəziyyət?"), which took only waiting events: Otto answered without the done, and said none came.
    #[test]
    fn the_owner_s_message_carries_what_the_daemon_handled_meanwhile() {
        let mut batch = Batch::new(3 * MINUTE);
        let worker = "Worker 1333de53 in Otto Feat Clickable Prototype (1333de53-…)";
        for minute in [48, 53, 59] {
            let text = format!("{worker} finished its turn: working\n- step {minute}");
            let line = format!("Worker 1333de53 in Otto Feat Clickable Prototype (task t1): working — step {minute}");
            assert_eq!(batch.add(worker_event(&text, &line, "1333de53-…", Urgency::Handled), minute * MINUTE), None);
        }
        let done = "«Otto UI: clickable full-flow prototype» done — One clickable prototype. The daemon closed the task and told the owner.";
        let closed = Event { worker: Some("1333de53-…".to_owned()), ..event(done, "t1", Urgency::Handled) };
        assert_eq!(batch.add(closed, 67 * MINUTE), None);
        assert_eq!(batch.due(250 * MINUTE), None, "handled lines alone never wake Otto");
        let (waiting, handled) = batch.for_owner();
        assert_eq!(waiting, None);
        // The worker's last word stands for its turns before it: one line, the done.
        assert_eq!(handled.len(), 1);
        let text = owner_text("[the owner, from phone]\nvəziyyət?".to_owned(), &handled);
        assert_eq!(text, format!("[the owner, from phone]\nvəziyyət?\n\nHandled by the daemon meanwhile — nothing to do:\n- {done}"));
        // Not sent (Otto's session down): kept for the next message.
        batch.give_back(handled);
        assert_eq!(batch.for_owner().1.len(), 1);
        // Taken once: the next message of the owner's carries none.
        let (_, handled) = batch.for_owner();
        assert!(handled.is_empty());
        assert_eq!(owner_text("[the owner, from phone]\nok".to_owned(), &handled), "[the owner, from phone]\nok");
    }

    #[test]
    fn waiting_events_go_before_the_owner_s_message_with_the_handled_lines() {
        let mut batch = Batch::new(3 * MINUTE);
        batch.add(event("a done, not verified", "t1", Urgency::Soon), 0);
        batch.add(event("b goes on", "t2", Urgency::Handled), MINUTE);
        let (waiting, handled) = batch.for_owner();
        let waiting = waiting.unwrap();
        assert_eq!(waiting.events.len(), 1);
        assert_eq!(waiting.handled.len(), 1);
        assert!(handled.is_empty(), "said once, in the events' message");
    }

    #[test]
    fn a_finish_line_says_how_otto_hears_of_it() {
        assert_eq!(heard(urgency(&Kind::Finished { report: parse("state: done\nverified: cargo test"), next: false })), "Otto hears of it with its next message");
        assert_eq!(heard(urgency(&Kind::Finished { report: None, next: false })), "Otto told with the window's events");
        assert_eq!(heard(urgency(&Kind::Finished { report: parse("state: question\nquestion: which? — recommend: a"), next: false })), "Otto told now");
    }

    #[test]
    fn the_owner_s_chat_shows_a_done_a_question_a_failure_and_no_plain_turn_end() {
        let finished = |message: &str| shown(&Kind::Finished { report: parse(message), next: false });
        // What concerns the owner.
        assert!(finished("state: done\nverified: cargo test"));
        assert!(finished("state: done\nverified: not verified"));
        assert!(finished("state: question\nquestion: which branch? — recommend: main"));
        assert!(finished("state: blocked\nquestion: no token"));
        assert!(finished("state: failed\nverified: the build fails"));
        assert!(shown(&Kind::Asks));
        assert!(shown(&Kind::Failed { passing: false }));
        assert!(shown(&Kind::Stuck));
        assert!(shown(&Kind::Outage { failing: true }));
        assert!(shown(&Kind::Card { failed: true }));
        // A worker's plain turn end, and what the daemon handles: Otto's, not the owner's.
        assert!(!finished("state: working\nchanged:\n- lane 2 goes on"));
        assert!(!finished("All done, the tests pass."));
        assert!(!shown(&Kind::Failed { passing: true }));
        assert!(!shown(&Kind::Started));
        assert!(!shown(&Kind::Ended));
        assert!(!shown(&Kind::Outage { failing: false }));
        assert!(!shown(&Kind::Card { failed: false }));
        assert!(!shown(&Kind::Tell));
    }

    #[test]
    fn otto_gets_one_short_line_per_worker_and_each_line_once() {
        let mut batch = Batch::new(3 * MINUTE);
        let working = |n: usize| format!("Worker 222ad208 in Artoo (222ad208-1da6) finished its turn: working\n- lane {n} goes on");
        for n in 1..=4 {
            let line = format!("Worker 222ad208 in Artoo (task t): working — lane {n} goes on");
            assert_eq!(batch.add(worker_event(&working(n), &line, "222ad208-1da6", Urgency::Handled), n as i64 * MINUTE), None);
        }
        batch.add(worker_event("Worker 1333de53 … working", "Worker 1333de53 in Otto (task t2): working — tests", "1333de53", Urgency::Handled), 0);
        // A daemon's line twice is said once.
        batch.add(event("Worker 9f started on the Mac mini.", "t3", Urgency::Handled), 0);
        batch.add(event("Worker 9f started on the Mac mini.", "t3", Urgency::Handled), MINUTE);
        let (waiting, handled) = batch.for_owner();
        assert_eq!(waiting, None);
        assert_eq!(
            owner_text("[the owner, from desktop]\nvəziyyət?".to_owned(), &handled),
            "[the owner, from desktop]\nvəziyyət?\n\nHandled by the daemon meanwhile — nothing to do:\n\
             - Worker 222ad208 in Artoo (task t): working — lane 4 goes on\n\
             - Worker 1333de53 in Otto (task t2): working — tests\n\
             - Worker 9f started on the Mac mini."
        );
    }

    #[test]
    fn a_worker_s_later_turn_end_takes_the_place_of_one_that_waits() {
        let mut batch = Batch::new(3 * MINUTE);
        let ended = worker_event("Worker 1a in Atlas finished its turn. Its last message:\n\nLooking at the tests.", "", "1a", Urgency::Soon);
        assert_eq!(batch.add(ended, 0), None);
        assert_eq!(batch.next_due(), Some(3 * MINUTE));
        // It went on and said so: the turn that waited says nothing more, and no empty message goes.
        batch.add(worker_event("…working", "Worker 1a in Atlas (task t): working — tests fixed", "1a", Urgency::Handled), MINUTE);
        assert_eq!(batch.next_due(), None);
        assert_eq!(batch.due(10 * MINUTE), None);
        // Its question goes at once, with no line of its own before it.
        let message = batch.add(worker_event("Worker 1a in Atlas finished its turn: question", "", "1a", Urgency::Now), 2 * MINUTE).unwrap();
        assert_eq!((message.events.len(), message.handled.len()), (1, 0));
    }
}
