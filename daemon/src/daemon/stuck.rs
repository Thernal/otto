//! Stuck agents (`docs/protocol` → The manager → States): a screen at a menu or prompt no hook explains, unchanged
//! for 2 minutes, is `stuck` and says what can be picked there; one that shows a turn running, or the prompt box,
//! never is. A worker silent mid-turn is stuck too (`silence`). This watch also sets right a session whose menu or
//! prompt was answered at its terminal, which fires no hook.

use super::{Daemon, mac, point};
use crate::log::{log, now_ms};
use crate::protocol::{InboxKind, InboxMessage, LiveSession, LiveState, Point};
use crate::tmux::{self, Turn};
use std::collections::HashMap;
use std::sync::Arc;
use std::time::{Duration, Instant};
use tokio::task::AbortHandle;

const LOOK: Duration = Duration::from_secs(15);
const AFTER: Duration = Duration::from_secs(2 * 60);
/// A session a hook reported this recently may not show on its screen yet what the hook said.
const SETTLE_AFTER: i64 = 3_000;
const LINE_LENGTH: usize = 120;

/// How often the screens are looked at, and how long a menu stays before it counts; `OTTO_STUCK_AFTER`, in seconds,
/// replaces both, for the tests.
fn timing() -> (Duration, Duration) {
    match std::env::var("OTTO_STUCK_AFTER").ok().and_then(|seconds| seconds.parse::<u64>().ok()) {
        Some(seconds) => (Duration::from_secs(1), Duration::from_secs(seconds)),
        None => (LOOK, AFTER),
    }
}

/// What the watch keeps of a session's screen between looks.
#[derive(Default)]
struct Held {
    /// The menu it is at, the cursor aside; empty for none.
    menu: String,
    shown: Duration,
    /// The menu last told of, so each is told once.
    told: Option<String>,
    /// The pane's width changes a watch of its screen made, as of the last look.
    resizes: u64,
}

/// A session as a look takes it.
struct Seen<'a> {
    state: LiveState,
    point: Option<&'a Point>,
    /// Stuck by its silence, its screen still showing a turn.
    silent: bool,
    /// An ask of it is open.
    asking: bool,
    /// Its last hook is old enough for the screen to show what it said.
    settled: bool,
    /// How many times a watch of its screen changed its pane's width.
    resizes: u64,
    /// A watch holds its pane narrower than it was: a status line cut short says nothing of a turn.
    narrowed: bool,
}

/// What a look changes.
#[derive(Debug, PartialEq)]
struct Step {
    state: LiveState,
    point: Option<Point>,
    line: Option<String>,
    /// A menu not told of before.
    event: bool,
}

/// One look at `screen`, `elapsed` after the last one; `after` is how long a menu stays before it counts.
fn step(held: &mut Held, seen: &Seen, screen: &str, elapsed: Duration, after: Duration) -> Option<Step> {
    let mut turn = tmux::turn(screen);
    if turn == Turn::Unknown && screen.to_lowercase().contains("esc to interrupt") {
        turn = Turn::Running;
    }
    // A question or permission with no ask to close it: the screen says when it was answered at the terminal.
    let answered = matches!(seen.state, LiveState::Asks | LiveState::Permission) && !seen.asking && seen.settled;
    let moved = |state| Some(Step { state, point: None, line: None, event: false });
    match turn {
        Turn::Running => {
            *held = Held::default();
            if answered || (seen.state == LiveState::Stuck && !seen.silent) { moved(LiveState::Working) } else { None }
        }
        Turn::Idle if seen.narrowed => None,
        Turn::Idle => {
            *held = Held::default();
            if answered || (seen.state == LiveState::Stuck && seen.settled) { moved(LiveState::Idle) } else { None }
        }
        Turn::Unknown => {
            // Asks, permissions and failures are explained by their hooks.
            if !matches!(seen.state, LiveState::Working | LiveState::Idle | LiveState::Done | LiveState::Stuck) {
                held.menu.clear();
                return None;
            }
            let menu = signature(screen);
            // A new width wraps the same menu into other lines: it is neither new nor to be told of again.
            if held.resizes != seen.resizes && !held.menu.is_empty() {
                if held.told.as_ref() == Some(&held.menu) {
                    held.told = Some(menu.clone());
                }
                held.menu.clone_from(&menu);
            }
            held.resizes = seen.resizes;
            if held.menu == menu {
                held.shown += elapsed;
            } else {
                held.menu.clone_from(&menu);
                held.shown = Duration::ZERO;
            }
            let counts = held.shown >= after;
            let stuck = seen.state == LiveState::Stuck;
            if !stuck && !counts {
                return None;
            }
            let event = counts && held.told.as_ref() != Some(&menu);
            if event {
                held.told = Some(menu);
            }
            // While stuck the point follows the screen at once: stale keys would pick something else.
            let point = point::screen(screen);
            if stuck && !event && seen.point == Some(&point) {
                return None;
            }
            let line = Some(line(&point, screen));
            Some(Step { state: LiveState::Stuck, point: Some(point), line, event })
        }
    }
}

/// What tells one menu from another: its question and options, wherever the cursor is.
fn signature(screen: &str) -> String {
    match point::menu(screen) {
        Some(menu) => menu.header.into_iter().chain(menu.options).collect::<Vec<_>>().join("\n"),
        None => point::last_lines(screen).join("\n"),
    }
}

fn line(point: &Point, screen: &str) -> String {
    let menu = point::menu(screen).and_then(|menu| menu.header.into_iter().next());
    let text = match menu {
        Some(header) => format!("At a menu: {header}"),
        None => {
            let last = point.excerpt.as_deref().and_then(|excerpt| excerpt.lines().last()).unwrap_or_default();
            format!("At a prompt: {}", last.trim())
        }
    };
    super::ask::shortened(&text, LINE_LENGTH)
}

/// Whether the agent is still stuck at `menu`, the cursor aside.
fn still_at(live: &LiveSession, menu: &str) -> bool {
    let now = live.point.as_ref().and_then(|point| point.excerpt.as_deref());
    live.state == LiveState::Stuck && now.is_some_and(|now| signature(now) == signature(menu))
}

fn stuck_message(mac_id: &str, mac: String, session_id: &str, live: &LiveSession, menu: &str) -> InboxMessage {
    InboxMessage {
        kind: InboxKind::Notification,
        mac_id: mac_id.to_owned(),
        mac,
        session_id: session_id.to_owned(),
        account_id: live.account_id.clone(),
        alias: live.alias.clone(),
        project: live.project.clone(),
        title: super::glance::place(Some(live), &live.project),
        text: format!("```\n{menu}\n```"),
        status: Some(super::glance::STUCK.to_owned()),
        voice_text: None,
        failure: None,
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
    }
}

impl Daemon {
    /// Tells the phones of an agent stuck at `menu`, once nobody is at the computer — as a permission's push is held;
    /// nothing when the menu went meanwhile.
    async fn push_stuck(self: Arc<Self>, session_id: String, menu: String) {
        mac::away().await;
        let Some(known) = self.sessions.get(&session_id).await else { return };
        if !still_at(&known.live, &menu) {
            return;
        }
        let message = stuck_message(&self.mac.id, self.mac.name(), &session_id, &known.live, &menu);
        if let Err(error) = self.deliver(&message, true).await {
            log!("stuck: {session_id} not pushed: {error:#}");
        }
    }
}

pub async fn watch(daemon: Arc<Daemon>) {
    let mut held: HashMap<String, Held> = HashMap::new();
    // A menu's push waiting for the owner to leave the computer; the session's next menu takes its place.
    let mut waiting: HashMap<String, AbortHandle> = HashMap::new();
    let mut last = Instant::now();
    let (look, after) = timing();
    loop {
        tokio::time::sleep(look).await;
        let elapsed = last.elapsed();
        last = Instant::now();
        let sessions = daemon.sessions.all().await;
        held.retain(|id, _| sessions.iter().any(|(session, _)| session == id));
        for (session_id, known) in sessions {
            let Some(pane) = &known.pane else { continue };
            // A start held at its menus is its launch's to tell; a pane at its shell shows no session.
            if daemon.launches.get(&pane.pane.id).await.is_some() || !pane.is_running().await {
                continue;
            }
            let Ok(screen) = pane.peek().await else { continue };
            let (resizes, narrowed) = daemon.screens.resized(&pane.pane).await;
            let seen = Seen {
                resizes,
                narrowed,
                state: known.live.state,
                point: known.live.point.as_ref(),
                silent: known.silent,
                asking: daemon.asks.has(&session_id).await,
                settled: now_ms() - known.state_at >= SETTLE_AFTER,
            };
            let Some(step) = step(held.entry(session_id.clone()).or_default(), &seen, &screen, elapsed, after) else { continue };
            // A hook that came while the screen was read says more than it.
            if daemon.sessions.get(&session_id).await.is_none_or(|now| now.state_at != known.state_at) {
                continue;
            }
            if step.state != known.live.state {
                log!("stuck: {session_id} {:?} → {:?}", known.live.state, step.state);
            }
            // A task's worker is Otto's to answer; any other agent's menu is the owner's.
            let menu = step.point.as_ref().filter(|_| step.event && known.task.is_none()).and_then(|point| point.excerpt.clone());
            let text = step.event.then(|| {
                let short = &session_id[..session_id.len().min(8)];
                let project = &known.live.project;
                let excerpt = step.point.as_ref().and_then(|point| point.excerpt.as_deref()).unwrap_or_default();
                format!(
                    "Worker {short} in {project} ({session_id}) is stuck at a menu or prompt:\n```\n{excerpt}\n```\n\
                     worker_peek shows more; worker_keys answers it."
                )
            });
            daemon.set_point(&session_id, step.state, step.point, step.line, false).await;
            if let Some(menu) = menu {
                let push = tokio::spawn(daemon.clone().push_stuck(session_id.clone(), menu));
                if let Some(before) = waiting.insert(session_id.clone(), push.abort_handle()) {
                    before.abort();
                }
            }
            if let (Some(text), Some(task)) = (text, &known.task) {
                daemon.notice(Some(task.clone()), text, super::assistant::triage::Kind::Stuck).await;
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const AFTER: Duration = Duration::from_secs(120);
    const HALF: Duration = Duration::from_secs(60);
    const MENU: &str = "New MCP server found\n\n❯ 1. Use it\n  2. Continue without it\n";
    const RULE: &str = "────────────────────────────────────────";

    fn prompt(status: &str) -> String {
        format!("⏺ Working on it\n{RULE}\n❯ \n{RULE}\n  {status}\n")
    }

    fn seen(state: LiveState) -> Seen<'static> {
        Seen { state, point: None, silent: false, asking: false, settled: true, resizes: 0, narrowed: false }
    }

    #[test]
    fn a_watch_of_the_screen_tells_nothing_again_nor_reads_a_turn_ended() {
        let mut held = Held::default();
        let working = seen(LiveState::Working);
        for _ in 0..3 {
            step(&mut held, &working, MENU, HALF, AFTER);
        }
        // Narrowed, the same menu wraps into other lines.
        let wrapped = "New MCP\nserver found\n\n❯ 1. Use it\n  2. Continue without it\n";
        let narrow = Seen { resizes: 1, narrowed: true, ..seen(LiveState::Stuck) };
        assert!(!step(&mut held, &narrow, wrapped, HALF, AFTER).expect("the point follows").event);
        let idle = format!("{rule}\n❯ \n{rule}\n  auto mode on\n", rule = "─".repeat(40));
        assert_eq!(step(&mut held, &narrow, &idle, HALF, AFTER), None);
    }

    #[test]
    fn a_stuck_agent_s_push_lands_at_its_screen_while_the_menu_is_there() {
        let point = point::screen(MENU);
        let menu = point.excerpt.clone().unwrap();
        let mut live: LiveSession = serde_json::from_value(serde_json::json!({
            "accountId": "a", "alias": "personal", "project": "Artoo", "name": "Review comments", "cwd": "~/p",
            "state": "stuck", "tmux": true, "updatedAt": 1
        }))
        .unwrap();
        live.point = Some(point);
        assert!(still_at(&live, &menu));
        assert!(still_at(&live, &menu.replace("❯ 1.", "  1.").replace("  2.", "❯ 2.")), "the cursor moved");
        assert!(!still_at(&live, "Another menu\n❯ 1. Yes"));
        let message = stuck_message("m", "Quiet Heron".to_owned(), "s", &live, &menu);
        assert_eq!((message.title.as_str(), message.status.as_deref()), ("Artoo/p", Some("Stuck at a menu")));
        let landed = super::super::route::inbox(&message, None, Some(&live));
        assert_eq!((landed.route.as_deref(), landed.quiet), (Some("otto://agent/m/s?at=screen"), false));
        live.state = LiveState::Working;
        assert!(!still_at(&live, &menu));
    }

    #[test]
    fn a_menu_is_stuck_after_two_minutes_and_told_once() {
        let mut held = Held::default();
        let working = seen(LiveState::Working);
        assert_eq!(step(&mut held, &working, MENU, HALF, AFTER), None, "first seen");
        assert_eq!(step(&mut held, &working, MENU, HALF, AFTER), None);
        let stuck = step(&mut held, &working, MENU, HALF, AFTER).expect("two minutes");
        assert_eq!((stuck.state, stuck.event, stuck.line.as_deref()), (LiveState::Stuck, true, Some("At a menu: New MCP server found")));
        let point = stuck.point.expect("a point");
        let now = Seen { point: Some(&point), ..seen(LiveState::Stuck) };
        assert_eq!(step(&mut held, &now, MENU, HALF, AFTER), None, "nothing new");
        let moved = "New MCP server found\n\n  1. Use it\n❯ 2. Continue without it\n";
        let followed = step(&mut held, &now, moved, HALF, AFTER).expect("the cursor moved");
        assert!(!followed.event, "the same menu");
        assert_eq!(followed.point.unwrap().choices[0].keys, ["Up", "Enter"]);
        // A hook marked it working while the menu stayed: stuck again, not told again.
        let again = step(&mut held, &working, MENU, HALF, AFTER).expect("still there");
        assert_eq!((again.state, again.event), (LiveState::Stuck, false));
    }

    #[test]
    fn another_menu_is_another_event() {
        let mut held = Held::default();
        for _ in 0..3 {
            step(&mut held, &seen(LiveState::Idle), MENU, HALF, AFTER);
        }
        let other = "Resume which?\n\n❯ 1. The last\n  2. None\n";
        let stuck = seen(LiveState::Stuck);
        assert!(!step(&mut held, &stuck, other, HALF, AFTER).expect("its point at once").event);
        step(&mut held, &stuck, other, HALF, AFTER);
        assert!(step(&mut held, &stuck, other, HALF, AFTER).expect("two minutes").event);
    }

    #[test]
    fn a_working_pane_is_never_stuck() {
        let mut held = Held::default();
        let screens = [prompt("esc to interrupt"), "✻ Compacting… (esc to interrupt)\n".to_owned()];
        for screen in screens.iter().cycle().take(20) {
            assert_eq!(step(&mut held, &seen(LiveState::Working), screen, HALF, AFTER), None);
        }
        // A screen with no prompt box that keeps changing is working too.
        for second in 0..20 {
            let screen = format!("Downloading {second}%\n");
            assert_eq!(step(&mut held, &seen(LiveState::Working), &screen, HALF, AFTER), None);
        }
    }

    #[test]
    fn a_question_or_a_permission_is_not_stuck() {
        let mut held = Held::default();
        for state in [LiveState::Asks, LiveState::Permission, LiveState::Failed] {
            for _ in 0..5 {
                assert_eq!(step(&mut held, &Seen { asking: true, ..seen(state) }, MENU, HALF, AFTER), None);
            }
        }
    }

    #[test]
    fn an_answer_at_the_terminal_sets_the_state_right() {
        let mut held = Held::default();
        let state_after = |held: &mut Held, seen: &Seen, screen: &str| step(held, seen, screen, HALF, AFTER).map(|step| step.state);
        let (running, idle) = (prompt("esc to interrupt"), prompt("? for shortcuts"));
        assert_eq!(state_after(&mut held, &seen(LiveState::Stuck), &running), Some(LiveState::Working));
        assert_eq!(state_after(&mut held, &seen(LiveState::Stuck), &idle), Some(LiveState::Idle));
        assert_eq!(state_after(&mut held, &seen(LiveState::Permission), &running), Some(LiveState::Working));
        assert_eq!(state_after(&mut held, &Seen { asking: true, ..seen(LiveState::Asks) }, &idle), None);
        assert_eq!(state_after(&mut held, &Seen { silent: true, ..seen(LiveState::Stuck) }, &running), None);
        assert_eq!(state_after(&mut held, &seen(LiveState::Done), &idle), None);
    }
}
