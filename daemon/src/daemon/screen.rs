//! The live screen (`docs/protocol` → The screen): while someone watches an agent (`screenWatch`, repeated every
//! 10 seconds), its pane is made as wide as the watcher's screen (and as high, when it says) and the local store carries
//! what it shows, at most twice a second — eight times while it is typed at or scrolled from afar — only when it
//! changed, at most 32 KB. A watcher that reads Firebase (a phone, a remote desktop)
//! gets the same frames in `/screens/{macId}/{session}`; the desktop on this computer reads the socket alone, and
//! its watch writes nothing there. 20 seconds after the last one the stream ends, the pane gets its size back and
//! the node goes. No watcher, no stream.
//!
//! A screen of another computer is listened to only while the desktop here watches it; each such watch is also
//! relayed to that computer, which takes it as a reader of Firebase and writes the frames (`relay.rs`).
//!
//! One task per watched session, and it stays until the pane is back and the node deleted, so a watch that comes while
//! one ends starts again after it, never across it. The sizes to put back are also kept on disk: a daemon that stopped
//! mid-watch puts them back when it starts.

use super::Daemon;
use super::background::Use;
use super::state::Src;
use super::watch::apply;
use crate::log::{log, now_ms};
use crate::protocol::{Screen, ScreenCursor, ScreenPast};
use crate::tmux::{Pane, Size, View};
use anyhow::{Context, Result, bail};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::collections::HashMap;
use std::ops::RangeInclusive;
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::{Mutex, Notify, watch};
use tokio::time::Instant;

/// How long a watch lasts after its last `screenWatch`.
const LASTS: Duration = Duration::from_secs(20);
/// Between two looks at a watched pane, so between two writes.
const LOOK: Duration = Duration::from_millis(500);
/// How long after a key or a scroll the pane is looked at `QUICKER` times as often: what it did shows at once.
const TOUCHED: Duration = Duration::from_secs(3);
const QUICKER: u32 = 4;
/// What a program takes to redraw after a key, about.
const ANSWERS: Duration = Duration::from_millis(40);
/// The widths a pane is made.
const COLUMNS: RangeInclusive<u32> = 20..=300;
/// The heights a pane is made.
const ROWS: RangeInclusive<u32> = 5..=200;
/// A screen redraws this long after a new width.
const REDRAW: Duration = Duration::from_millis(500);
/// The most a frame's `text` holds, in bytes.
const TEXT_MOST: usize = 32 * 1024;
/// How many lines `screenPast` gives, and the most its `text` holds, in bytes.
const PAST: RangeInclusive<u32> = 50..=2000;
const PAST_MOST: usize = 512 * 1024;

pub struct Screens {
    held: Mutex<Held>,
    lasts: Duration,
    look: Duration,
    /// Where the sizes to put back are kept.
    file: PathBuf,
    /// A key or a scroll just went to a watched pane.
    touch: Notify,
}

#[derive(Default)]
struct Held {
    watches: HashMap<String, Watch>,
    /// How often each pane's width changed here, and when last.
    resized: HashMap<String, (u64, Instant)>,
    /// The other computers' screens the desktop here watches, `(macId, sessionId)`, each until when.
    elsewhere: HashMap<(String, String), Instant>,
}

impl Held {
    /// `pane`'s width changed.
    fn count(&mut self, pane: &Pane) {
        let resized = self.resized.entry(pane.id.clone()).or_insert((0, Instant::now()));
        *resized = (resized.0 + 1, Instant::now());
    }
}

struct Watch {
    pane: Pane,
    columns: u32,
    /// None: as high as it is.
    rows: Option<u32>,
    /// How many lines further up it is looked at.
    back: u32,
    /// When a key or a scroll last went to it.
    touched: Option<Instant>,
    until: Instant,
    /// Until when a watcher reads the frames from Firebase; none while only the desktop here watches.
    database_until: Option<Instant>,
    /// How its window was before; none while the pane is as it was.
    before: Option<Size>,
}

/// A narrowed pane as the file keeps it.
#[derive(Serialize, Deserialize)]
struct Kept {
    pane: Pane,
    before: Size,
}

impl Default for Screens {
    fn default() -> Self {
        Self::at(crate::paths::config_dir().join("screens.json"), LASTS, LOOK)
    }
}

impl Screens {
    pub(super) fn at(file: PathBuf, lasts: Duration, look: Duration) -> Self {
        Self { held: Default::default(), lasts, look, file, touch: Notify::new() }
    }

    /// A key went to the session's pane: it is looked at now, at its end.
    pub(super) async fn touched(&self, session_id: &str) {
        if let Some(watch) = self.held.lock().await.watches.get_mut(session_id) {
            (watch.touched, watch.back) = (Some(Instant::now()), 0);
        }
        self.touch.notify_waiters();
    }

    /// The session's pane was scrolled by `steps` lines; `history`: how far up it may be looked at, when it does not scroll by
    /// itself.
    pub(super) async fn scrolled(&self, session_id: &str, steps: i32, history: Option<u32>) {
        if let Some(watch) = self.held.lock().await.watches.get_mut(session_id) {
            watch.touched = Some(Instant::now());
            if let Some(history) = history {
                let lines = steps.unsigned_abs();
                let back = if steps < 0 { watch.back + lines } else { watch.back.saturating_sub(lines) };
                watch.back = back.min(history);
            }
        }
        self.touch.notify_waiters();
    }

    /// Between two looks at the session's pane now.
    async fn pace(&self, session_id: &str) -> Duration {
        let held = self.held.lock().await;
        let touched = held.watches.get(session_id).and_then(|watch| watch.touched);
        if touched.is_some_and(|at| at.elapsed() < TOUCHED) { self.look / QUICKER } else { self.look }
    }

    /// Waits for the next look at the session's pane: a key or a scroll brings it forward.
    async fn rest(&self, session_id: &str) {
        tokio::select! {
            () = tokio::time::sleep(self.pace(session_id).await) => {}
            () = self.touch.notified() => tokio::time::sleep(ANSWERS).await,
        }
    }

    /// The sessions whose screen is watched now.
    pub(super) async fn watched(&self) -> Vec<String> {
        self.held.lock().await.watches.keys().cloned().collect()
    }

    /// Whether a watch holds `pane` narrower than it was.
    pub(super) async fn narrowed(&self, pane: &Pane) -> bool {
        let held = self.held.lock().await;
        held.watches.values().any(|watch| {
            watch.pane == *pane && watch.before.as_ref().is_some_and(|before| watch.columns < before.pane_columns)
        })
    }

    /// How often `pane`'s width changed (a change still being redrawn counts again at the next look), and whether a
    /// watch holds it narrower.
    pub(super) async fn resized(&self, pane: &Pane) -> (u64, bool) {
        let count = match self.held.lock().await.resized.get(&pane.id) {
            Some((count, at)) if at.elapsed() < REDRAW => count * 2 - 1,
            Some((count, _)) => count * 2,
            None => 0,
        };
        (count, self.narrowed(pane).await)
    }

    fn keep(&self, held: &Held) {
        let kept: Vec<Kept> = held
            .watches
            .values()
            .filter_map(|watch| Some(Kept { pane: watch.pane.clone(), before: watch.before.clone()? }))
            .collect();
        let written = if kept.is_empty() {
            match std::fs::remove_file(&self.file) {
                Err(error) if error.kind() != std::io::ErrorKind::NotFound => Err(error.into()),
                _ => Ok(()),
            }
        } else {
            serde_json::to_vec(&kept).map_err(anyhow::Error::from).and_then(|json| Ok(crate::paths::write_atomic(&self.file, &json)?))
        };
        if let Err(error) = written {
            log!("screens: {}: {error:#}", self.file.display());
        }
    }

    /// Makes the watched pane as wide and as high as asked, remembering how its window was.
    async fn fit(&self, held: &mut Held, session_id: &str) -> Result<()> {
        let Some(watch) = held.watches.get(session_id) else { return Ok(()) };
        let (pane, columns, rows) = (watch.pane.clone(), watch.columns, watch.rows);
        // Another watch of a pane in the same window knows how it was before either.
        let window = pane.size().await?;
        let before = watch.before.clone().or_else(|| {
            held.watches.values().find_map(|other| {
                other.before.clone().filter(|before| before.window == window.window && other.pane.socket == pane.socket)
            })
        });
        if let Some(watch) = held.watches.get_mut(session_id) {
            watch.before = Some(before.unwrap_or_else(|| window.clone()));
        }
        // Kept before the pane changes: a daemon stopped in between still puts it back.
        self.keep(held);
        if window.pane_columns != columns || rows.is_some() && window.pane_rows != rows {
            pane.narrow(&window, columns, rows).await?;
            held.count(&pane);
        }
        Ok(())
    }

    /// Gives the watched pane its window's size back, unless another watch holds a pane of that window.
    async fn give_back(&self, held: &mut Held, session_id: &str) {
        let Some(watch) = held.watches.get_mut(session_id) else { return };
        let Some(before) = watch.before.take() else { return };
        let pane = watch.pane.clone();
        let shared = held.watches.values().any(|other| {
            other.pane.socket == pane.socket && other.before.as_ref().is_some_and(|other| other.window == before.window)
        });
        if !shared {
            // A pane that is gone (closed, its server ended) has nothing to get back.
            match pane.restore(&before).await {
                Ok(()) => held.count(&pane),
                Err(error) => log!("screens: {session_id}: its size: {error:#}"),
            }
        }
        self.keep(held);
    }
}

/// Between two tries at a database write that failed.
const AGAIN: Duration = Duration::from_secs(2);
const DELETE_TRIES: usize = 3;
/// A node a stopped daemon left is tried for this often until deleted.
const LEFT_AGAIN: Duration = Duration::from_secs(30);
/// How long a daemon starting or stopping waits for the database.
const NODE_TIMEOUT: Duration = Duration::from_secs(3);

impl Daemon {
    /// `screenWatch`: starts the stream of the session's screen at `columns` wide (and `rows` high, when given), or
    /// keeps it up. `database`: the watcher reads Firebase, so the frames are written there too.
    pub(super) async fn watch_screen(
        self: &Arc<Self>,
        session_id: &str,
        columns: &str,
        rows: Option<&str>,
        database: bool,
    ) -> Result<()> {
        let columns = within("cols", columns, &COLUMNS)?;
        let rows = rows.map(|rows| within("rows", rows, &ROWS)).transpose()?;
        let running = self.pane_for(session_id, Use::Screen).await?;
        if !running.is_running().await {
            bail!("the session no longer runs in its pane");
        }
        let mut held = self.screens.held.lock().await;
        let until = Instant::now() + self.screens.lasts;
        if let Some(watch) = held.watches.get_mut(session_id) {
            // Moved to another pane: the stream ends there and starts again here.
            (watch.columns, watch.rows, watch.until) = (columns, rows, until);
            if database {
                watch.database_until = Some(until);
            }
            if watch.pane != running.pane {
                self.screens.give_back(&mut held, session_id).await;
                if let Some(watch) = held.watches.get_mut(session_id) {
                    watch.pane = running.pane;
                }
            }
            return Ok(());
        }
        log!("screens: {session_id} is watched, {columns} wide");
        let database_until = database.then_some(until);
        let (pane, back, touched, before) = (running.pane, 0, None, None);
        let watch = Watch { pane, columns, rows, back, touched, until, database_until, before };
        held.watches.insert(session_id.to_owned(), watch);
        tokio::spawn(stream(self.clone(), session_id.to_owned()));
        Ok(())
    }

    /// `screenPast`: the last `lines` lines a watched session's program wrote, for its watcher to scroll by itself. No look
    /// falls into the moment its window may be higher.
    pub(super) async fn screen_past(&self, session_id: &str, lines: &str) -> Result<String> {
        let lines = within("lines", lines, &PAST)?;
        let mut held = self.screens.held.lock().await;
        // Its size is kept first: a daemon stopped in between puts it back.
        self.screens.fit(&mut held, session_id).await?;
        let pane = held.watches.get(session_id).context("nobody watches this session's screen")?.pane.clone();
        let cols = pane.size().await?.pane_columns;
        let text = pane.past(lines).await;
        held.count(&pane);
        let text = clip(text?.context("its program does not give what it wrote before")?, PAST_MOST);
        Ok(serde_json::to_string(&ScreenPast { text, cols })?)
    }

    /// The computer `session_id` runs on when it is not this one: the one the desktop names (`macId`), else the one
    /// whose `/live` lists it.
    pub(super) async fn screen_elsewhere(&self, session_id: &str, named: Option<&str>) -> Option<String> {
        if self.sessions.get(session_id).await.is_some() || self.otto_window(session_id).await.is_some() {
            return None;
        }
        let listed = || self.state.items("live").into_iter().find(|item| item.key == session_id)?.mac_id;
        named.map(str::to_owned).or_else(listed).filter(|mac_id| *mac_id != self.mac.id)
    }

    /// The desktop here watches another computer's agent: its screen node is listened to, and served on the socket,
    /// until 20 seconds after the last such `screenWatch`.
    pub(super) async fn watch_screen_elsewhere(self: &Arc<Self>, mac_id: &str, session_id: &str) -> Result<()> {
        for id in [mac_id, session_id] {
            if id.is_empty() || id.contains(['/', '.', '#', '$', '[', ']', '?']) {
                bail!("{id:?} is no id");
            }
        }
        let watched = (mac_id.to_owned(), session_id.to_owned());
        let mut held = self.screens.held.lock().await;
        if held.elsewhere.insert(watched.clone(), Instant::now() + self.screens.lasts).is_none() {
            log!("screens: {session_id} on {mac_id} is watched from here");
            tokio::spawn(follow(self.clone(), watched));
        }
        Ok(())
    }

    /// One look at a watched session: its screen, its pane first made the size asked, and whether Firebase gets it.
    /// `None` once the watch ran out (with its end) or the session left the pane.
    async fn look(&self, session_id: &str, fitted: &mut Option<Fitted>) -> Option<(View, bool)> {
        let running = match self.otto_window(session_id).await {
            Some(window) => window,
            None => self.sessions.get(session_id).await?.pane?,
        };
        if !running.is_running().await {
            return None;
        }
        let mut held = self.screens.held.lock().await;
        let watch = held.watches.get(session_id)?;
        if watch.until <= Instant::now() || watch.pane != running.pane {
            return None;
        }
        let (asked, back) = ((watch.pane.clone(), watch.columns, watch.rows), watch.back);
        let database = watch.database_until.is_some_and(|until| until > Instant::now());
        if fitted.as_ref() != Some(&asked) {
            if let Err(error) = self.screens.fit(&mut held, session_id).await {
                log!("screens: {session_id}: its size: {error:#}");
            }
            *fitted = Some(asked.clone());
        }
        // Still held: `screenPast` makes the window higher for a moment, and that is no frame.
        let view = asked.0.view(back).await;
        drop(held);
        let mut view = view.ok()?;
        view.text = clip(view.text, TEXT_MOST);
        Some((view, database))
    }

    /// Before a new watch can come: panes a daemon stopped mid-watch left narrow get their size back, and the
    /// `/screens` it left go.
    pub(super) async fn clear_screens(self: &Arc<Self>) {
        let kept: Vec<Kept> = std::fs::read(&self.screens.file)
            .ok()
            .and_then(|json| serde_json::from_slice(&json).ok())
            .unwrap_or_default();
        for Kept { pane, before } in kept {
            if let Err(error) = pane.restore(&before).await {
                log!("screens: pane {}: its size: {error:#}", pane.id);
            }
        }
        let _ = std::fs::remove_file(&self.screens.file);
        let daemon = self.clone();
        tokio::spawn(async move {
            loop {
                {
                    // Held, so no watch starts while its node could still be deleted.
                    let held = daemon.screens.held.lock().await;
                    if !held.watches.is_empty() || daemon.delete_screens().await {
                        return;
                    }
                }
                tokio::time::sleep(LEFT_AGAIN).await;
            }
        });
    }

    /// The daemon stops: every watched pane gets its size back and `/screens`, if it was written, goes.
    pub(super) async fn stop_screens(&self) {
        let mut held = self.screens.held.lock().await;
        let ids: Vec<String> = held.watches.keys().cloned().collect();
        if ids.is_empty() {
            return;
        }
        let written = held.watches.values().any(|watch| watch.database_until.is_some());
        for id in ids {
            self.screens.give_back(&mut held, &id).await;
            held.watches.remove(&id);
        }
        if written {
            self.delete_screens().await;
        }
    }

    async fn delete_screens(&self) -> bool {
        let path = format!("screens/{}", self.mac.id);
        matches!(tokio::time::timeout(NODE_TIMEOUT, self.firebase.delete(&path)).await, Ok(Ok(())))
    }
}

/// The pane a watch made its size, and that size.
type Fitted = (Pane, u32, Option<u32>);

fn within(name: &str, size: &str, sizes: &RangeInclusive<u32>) -> Result<u32> {
    size.trim().parse().ok().filter(|size| sizes.contains(size)).with_context(|| {
        format!("`{name}` is a size from {} to {}, not {size}", sizes.start(), sizes.end())
    })
}

/// `text` cut to `most` bytes: its colours go first, then the oldest (top) lines; a last line longer than that
/// keeps its end.
fn clip(mut text: String, most: usize) -> String {
    if text.len() <= most {
        return text;
    }
    text = plain(&text);
    if text.len() <= most {
        return text;
    }
    let mut from = text.len() - most;
    while !text.is_char_boundary(from) {
        from += 1;
    }
    // A cut inside a line drops the rest of that line, unless nothing but it is left.
    if text.as_bytes()[from - 1] != b'\n'
        && let Some(end) = text[from..].find('\n')
        && from + end + 1 < text.len()
    {
        from += end + 1;
    }
    text.split_off(from)
}

/// `text` without its colours: the SGR sequences tmux writes.
fn plain(text: &str) -> String {
    let mut parts = text.split("\u{1b}[");
    let mut plain = parts.next().unwrap_or_default().to_owned();
    for part in parts {
        plain.push_str(part.split_once('m').map_or(part, |(_, rest)| rest));
    }
    plain
}

/// The task of one other computer's screen the desktop here watches: its node, into the store, while the watch lasts.
async fn follow(daemon: Arc<Daemon>, watched: (String, String)) {
    let (mac_id, session_id) = (&watched.0, &watched.1);
    let mut events = daemon.firebase.listen(&format!("screens/{mac_id}/{session_id}"));
    let mut tree = Value::Null;
    loop {
        let until = {
            let mut held = daemon.screens.held.lock().await;
            match held.elsewhere.get(&watched) {
                Some(until) if *until > Instant::now() => *until,
                // Removed under the lock, so a watch that comes now starts after this one's item is gone.
                _ => {
                    held.elsewhere.remove(&watched);
                    daemon.state.set("screens", Some(mac_id), session_id, None, Src::Remote);
                    return;
                }
            }
        };
        tokio::select! {
            event = events.recv() => {
                let Some(event) = event else { return };
                apply(&mut tree, event.path(), event.data(), matches!(event, crate::firebase::Event::Patch { .. }));
                daemon.state.set("screens", Some(mac_id), session_id, Some(tree.clone()), Src::Remote);
            }
            () = tokio::time::sleep_until(until) => {}
        }
    }
}

/// The task of one watched session: streams while the watch lasts, then gives the pane back and deletes the node —
/// and starts again when a watch came meanwhile.
async fn stream(daemon: Arc<Daemon>, session_id: String) {
    let mac_id = daemon.mac.id.clone();
    loop {
        let (screens, latest) = watch::channel(None);
        let writer = tokio::spawn(write(daemon.clone(), session_id.clone(), latest));
        let mut fitted = None;
        let mut shown: Option<Screen> = None;
        while let Some((View { text, cols, rows, cursor, back }, database)) = daemon.look(&session_id, &mut fitted).await {
            let cursor = cursor.map(|(x, y)| ScreenCursor { x, y });
            let screen = Screen { text, cols, rows, cursor, back: (back > 0).then_some(back), at: now_ms() };
            if shown.as_ref().is_none_or(|shown| *shown != Screen { at: shown.at, ..screen.clone() }) {
                let value: Option<Value> = serde_json::to_value(&screen).ok();
                daemon.publish_local("screens", Some(&mac_id), &session_id, value);
                shown = Some(screen);
            }
            // A reader of Firebase that just came gets the frame as it stands; once the last one left, the node goes.
            let wanted = shown.as_ref().filter(|_| database);
            screens.send_if_modified(|sent| {
                let changed = sent.as_ref() != wanted;
                if changed {
                    *sent = wanted.cloned();
                }
                changed
            });
            daemon.screens.rest(&session_id).await;
        }
        let ended = {
            let mut held = daemon.screens.held.lock().await;
            let Some(until) = held.watches.get(&session_id).map(|watch| watch.until) else { return };
            daemon.screens.give_back(&mut held, &session_id).await;
            until
        };
        daemon.publish_local("screens", Some(&mac_id), &session_id, None);
        drop(screens);
        if let Err(error) = writer.await {
            log!("screens: {session_id}: {error}");
        }
        let mut held = daemon.screens.held.lock().await;
        // A `screenWatch` since it ended moved its end.
        if held.watches.get(&session_id).is_none_or(|watch| watch.until == ended) {
            held.watches.remove(&session_id);
            log!("screens: {session_id} is no longer watched");
            return;
        }
    }
}

/// One stream's database half: puts the latest screen, never two within a look, so a slow network holds nothing and
/// skips what is stale; deletes the node it wrote once nobody reads it from Firebase, or the stream ends. A stream
/// that never had such a reader writes nothing.
async fn write(daemon: Arc<Daemon>, session_id: String, mut latest: watch::Receiver<Option<Screen>>) {
    let path = format!("screens/{}/{session_id}", daemon.mac.id);
    let mut written = false;
    while latest.changed().await.is_ok() {
        let screen = latest.borrow_and_update().clone();
        let next = Instant::now() + daemon.screens.pace(&session_id).await;
        let done = match &screen {
            Some(screen) => {
                // A put that failed may still have arrived.
                written = true;
                daemon.firebase.put(&path, screen).await
            }
            None if written => daemon.firebase.delete(&path).await.map(|()| written = false),
            None => continue,
        };
        if let Err(error) = done {
            log!("screens: {error:#}");
            tokio::time::sleep(AGAIN).await;
            latest.mark_changed();
        }
        tokio::time::sleep_until(next).await;
    }
    if !written {
        return;
    }
    for attempt in 1..=DELETE_TRIES {
        match daemon.firebase.delete(&path).await {
            Ok(()) => return,
            Err(error) => log!("screens: {error:#}"),
        }
        if attempt < DELETE_TRIES {
            tokio::time::sleep(AGAIN).await;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::daemon::agent::tests::{Rig, hook, repo, rig, rig_set, rig_with};
    use crate::daemon::assistant::Assistant;
    use crate::daemon::relay::tests::{carry, online};
    use crate::daemon::state::{Msg, Subscription};
    use crate::firebase::Firebase;
    use crate::firebase::testing::Fake;
    use serde_json::json;

    fn tmux(pane: &Pane, arguments: &[&str]) -> String {
        let output = std::process::Command::new("tmux").arg("-S").arg(&pane.socket).args(arguments).output().unwrap();
        assert!(output.status.success(), "tmux: {}", String::from_utf8_lossy(&output.stderr));
        String::from_utf8_lossy(&output.stdout).trim().to_owned()
    }

    /// The pane's width and height, its window's, and the window's own `window-size`.
    fn sizes(pane: &Pane) -> String {
        let format = "#{pane_width}x#{pane_height} #{window_width}x#{window_height}";
        let sizes = tmux(pane, &["display-message", "-p", "-t", &pane.id, format]);
        format!("{sizes} {}", tmux(pane, &["show-options", "-w", "-q", "-v", "-t", &pane.id, "window-size"]))
    }

    async fn until(what: &str, mut done: impl FnMut() -> bool) {
        for _ in 0..200 {
            if done() {
                return;
            }
            tokio::time::sleep(Duration::from_millis(50)).await;
        }
        panic!("never: {what}");
    }

    async fn watch(rig: &Rig, id: &str, cols: &str) {
        let args = json!({ "sessionId": id, "cols": cols });
        rig.daemon.run_command("screenWatch", args.as_object().unwrap(), None).await.expect("watched");
    }

    fn held(rig: &Rig, id: &str) -> Option<Value> {
        rig.daemon.state.get("screens", Some("m1"), id)
    }

    /// The changes of the topic that came within `wait`.
    async fn changes(subscription: &Subscription, wait: Duration) -> Vec<Value> {
        let deadline = Instant::now() + wait;
        let mut changes = Vec::new();
        while let Ok(message) = tokio::time::timeout_at(deadline, subscription.next()).await {
            if let Msg::Change(change) = message {
                changes.push(change.item.value);
            }
        }
        changes
    }

    /// Otto's window is no agent's session, and its screen is watched and typed into as one's — but a message, which
    /// goes through its chat, and a local Otto's, which stays on its Mac.
    #[tokio::test(flavor = "multi_thread")]
    async fn ottos_own_window_is_watched_and_typed_into() {
        for is_local in [false, true] {
            let set = |daemon: &mut Daemon| {
                let chat = std::env::temp_dir().join(format!("otto-screen-window-{}.jsonl", std::process::id()));
                daemon.assistant = if is_local { Assistant::for_test_local(chat) } else { Assistant::for_test_window(chat) };
            };
            let Some(rig) = rig_set("screen-otto", Firebase::unreachable(), set) else { return };
            let folder = rig.directory.join("repo");
            repo(&folder);
            let (_, known) = rig.agent(&folder).await;
            rig.daemon.otto_runs_in("s-otto", known.pane.clone().unwrap()).await;

            let args = json!({ "sessionId": "s-otto", "cols": "48" });
            let watched = rig.daemon.run_command("screenWatch", args.as_object().unwrap(), None).await;
            let args = json!({ "sessionId": "s-otto", "text": "hi" });
            let typed = rig.daemon.run_command("agentInput", args.as_object().unwrap(), None).await;
            if is_local {
                assert!(watched.is_err() && typed.is_err());
                continue;
            }
            typed.unwrap();
            assert_eq!(rig.typed(&known, "hi").await, "hi");
            until("the screen", || held(&rig, "s-otto").is_some_and(|screen| screen["cols"] == 48)).await;
            let args = json!({ "sessionId": "s-otto", "text": "a message" });
            assert!(rig.daemon.run_command("agentType", args.as_object().unwrap(), None).await.is_err());
        }
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn no_viewer_no_stream() {
        let Some(rig) = rig("screen-watch") else { return };
        let folder = rig.directory.join("repo");
        repo(&folder);
        let (id, known) = rig.agent(&folder).await;
        let pane = known.pane.unwrap().pane;
        let before = sizes(&pane);
        let height = tmux(&pane, &["display-message", "-p", "-t", &pane.id, "#{pane_height}"]);
        let (screens, _) = rig.daemon.state.subscribe(Some(vec!["screens".to_owned()]), None);
        assert!(changes(&screens, Duration::from_millis(400)).await.is_empty());
        assert_eq!(held(&rig, &id), None);

        watch(&rig, &id, "48").await;
        until("the screen", || held(&rig, &id).is_some_and(|screen| screen["cols"] == 48)).await;
        let screen: Screen = serde_json::from_value(held(&rig, &id).unwrap()).unwrap();
        assert!(screen.text.contains("ready"), "{}", screen.text);
        assert_eq!(screen.rows.to_string(), height);
        let narrow = format!("48x{height} 48x{height} ");
        assert!(sizes(&pane).starts_with(&narrow), "{}", sizes(&pane));
        assert!(rig.daemon.screens.narrowed(&pane).await);
        // Another width, as the watcher's screen turns.
        watch(&rig, &id, "60").await;
        until("the new width", || held(&rig, &id).is_some_and(|screen| screen["cols"] == 60)).await;
        // Repeated, it lasts past the length of one watch.
        for _ in 0..5 {
            tokio::time::sleep(Duration::from_millis(500)).await;
            watch(&rig, &id, "60").await;
        }
        assert!(held(&rig, &id).is_some());

        until("the end", || held(&rig, &id).is_none() && sizes(&pane) == before).await;
        assert!(!rig.daemon.screens.narrowed(&pane).await);
        assert!(!rig.directory.join("screens.json").exists());
        assert_eq!(changes(&screens, Duration::from_millis(100)).await.last(), Some(&Value::Null));
        tmux(&pane, &["resize-window", "-t", &pane.id, "-x", "90"]);
        assert!(changes(&screens, Duration::from_millis(500)).await.is_empty());
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn a_busy_screen_is_written_once_a_look() {
        let Some(rig) = rig("screen-rate") else { return };
        let first = &rig.daemon.host.socket.clone().unwrap();
        let socket = Pane { socket: first.clone(), id: String::new() };
        let id = tmux(&socket, &["new-window", "-d", "-P", "-F", "#{pane_id}", "exec ping -i 0.02 127.0.0.1"]);
        let pane = Pane { id, ..socket };
        until("ping", || tmux(&pane, &["capture-pane", "-p", "-t", &pane.id]).contains("bytes from")).await;
        hook(&rig.daemon, "busy", "SessionStart", &rig.directory, json!({}), pane, None).await;
        let (screens, _) = rig.daemon.state.subscribe(Some(vec!["screens".to_owned()]), None);
        watch(&rig, "busy", "80").await;
        // A look each 100 ms here (500 ms outside the tests).
        let seen = changes(&screens, Duration::from_millis(1000)).await;
        assert!((3..=11).contains(&seen.len()), "{}", seen.len());
        assert_eq!(LOOK, Duration::from_millis(500));
    }

    /// A window of the rig's server that runs `command`, as the session `id`.
    async fn window(rig: &Rig, id: &str, command: &str) -> Pane {
        let socket = Pane { socket: rig.daemon.host.socket.clone().unwrap(), id: String::new() };
        let pane = Pane { id: tmux(&socket, &["new-window", "-d", "-P", "-F", "#{pane_id}", command]), ..socket };
        until("its program", || !tmux(&pane, &["capture-pane", "-p", "-t", &pane.id]).is_empty()).await;
        hook(&rig.daemon, id, "SessionStart", &rig.directory, json!({}), pane.clone(), None).await;
        pane
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn a_phones_screen_has_its_height_the_colours_and_the_cursor() {
        let Some(rig) = rig("screen-look") else { return };
        let pane = window(&rig, "shown", r"printf 'plain \033[31mred\033[0m\nsecond'; exec sleep 60").await;
        let before = sizes(&pane);
        let args = json!({ "sessionId": "shown", "cols": "50", "rows": "20", "via": "phone" });
        rig.daemon.run_command("screenWatch", args.as_object().unwrap(), None).await.expect("watched");
        until("its size", || sizes(&pane).starts_with("50x20 50x20 ")).await;
        until("the frame", || held(&rig, "shown").is_some_and(|screen| screen["rows"] == 20)).await;
        let screen = held(&rig, "shown").unwrap();
        assert_eq!(screen["text"], "plain \u{1b}[31mred\u{1b}[39m\nsecond");
        assert_eq!((&screen["cursor"], screen.get("back")), (&json!({ "x": 6, "y": 1 }), None));
        until("its size back", || sizes(&pane) == before).await;
        for rows in ["4", "201", "high"] {
            assert!(rig.daemon.watch_screen("shown", "50", Some(rows), false).await.is_err(), "{rows}");
        }
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn a_scroll_looks_further_up_and_a_key_comes_back_down() {
        let Some(rig) = rig("screen-scroll") else { return };
        window(&rig, "long", "seq 1 200; exec cat").await;
        let shows = |line: &str| held(&rig, "long").is_some_and(|screen| screen["text"].as_str().unwrap().lines().any(|l| l == line));
        watch(&rig, "long", "50").await;
        until("its end", || shows("200")).await;
        rig.daemon.agent_scroll("long", "-50").await.unwrap();
        until("further up", || shows("130") && !shows("200")).await;
        assert_eq!((&held(&rig, "long").unwrap()["back"], held(&rig, "long").unwrap().get("cursor")), (&json!(50), None));
        for _ in 0..4 {
            rig.daemon.agent_scroll("long", "-50").await.unwrap();
        }
        until("the first line, and no further", || shows("1")).await;
        rig.daemon.agent_input("long", "x").await.unwrap();
        until("its end again", || shows("200") && shows("x")).await;
        for steps in ["0", "51", "up"] {
            assert!(rig.daemon.agent_scroll("long", steps).await.is_err(), "{steps}");
        }
    }

    async fn past(rig: &Rig, id: &str, lines: &str) -> Result<Value> {
        let args = json!({ "sessionId": id, "lines": lines });
        let past = rig.daemon.run_command("screenPast", args.as_object().unwrap(), None).await?;
        Ok(serde_json::from_str(&past.unwrap())?)
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn what_a_plain_program_wrote_before_is_tmuxs() {
        let Some(rig) = rig("screen-past") else { return };
        window(&rig, "long", "seq 1 200; exec cat").await;
        assert!(past(&rig, "long", "100").await.is_err(), "nobody watches it");
        watch(&rig, "long", "50").await;
        let long = past(&rig, "long", "100").await.unwrap();
        let lines: Vec<_> = long["text"].as_str().unwrap().lines().map(str::to_owned).collect();
        assert_eq!((&long["cols"], lines.last().map(String::as_str)), (&json!(50), Some("200")));
        assert!((90..=100).contains(&lines.len()), "{}", lines.len());
        for lines in ["49", "2001", "all"] {
            assert!(past(&rig, "long", lines).await.is_err(), "{lines}");
        }
    }

    /// As Claude Code: the whole screen, the end of its text on it, drawn anew at each size.
    #[tokio::test(flavor = "multi_thread")]
    async fn a_program_that_scrolls_by_itself_draws_its_past_and_no_frame_shows_that() {
        let Some(rig) = rig("screen-tall") else { return };
        let draws = r#"exec perl -e '$| = 1; print "\e[?1049h\e[?1000h\e[?1006h";
            sub draw { my ($n) = split / /, `stty size`; print "\e[H\e[2J", join("\n", 1001 - $n .. 999, "end") }
            $SIG{WINCH} = \&draw; draw(); sleep 1 while 1'"#;
        let pane = window(&rig, "tall", draws).await;
        let args = json!({ "sessionId": "tall", "cols": "50", "rows": "20" });
        rig.daemon.run_command("screenWatch", args.as_object().unwrap(), None).await.expect("watched");
        until("the frame", || held(&rig, "tall").is_some_and(|screen| screen["rows"] == 20)).await;
        let (screens, _) = rig.daemon.state.subscribe(Some(vec!["screens".to_owned()]), None);

        let tall = past(&rig, "tall", "600").await.unwrap();
        let lines: Vec<_> = tall["text"].as_str().unwrap().lines().map(str::to_owned).collect();
        assert_eq!((lines.len(), lines[0].as_str(), lines[599].as_str()), (600, "401", "end"));
        assert!(sizes(&pane).starts_with("50x20 50x20 "), "{}", sizes(&pane));
        let seen = changes(&screens, Duration::from_millis(500)).await;
        assert!(seen.iter().all(|screen| screen["rows"] == 20), "{seen:?}");
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn a_program_with_nothing_more_to_draw_says_so() {
        let Some(rig) = rig("screen-still") else { return };
        let pane = window(&rig, "still", r"printf '\033[?1049h\033[?1000hready'; exec sleep 60").await;
        watch(&rig, "still", "50").await;
        until("its size", || sizes(&pane).starts_with("50x")).await;
        let before = sizes(&pane);
        assert!(past(&rig, "still", "600").await.is_err());
        assert_eq!(sizes(&pane), before);
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn a_program_that_takes_the_mouse_gets_the_wheel() {
        let Some(rig) = rig("screen-wheel") else { return };
        let pane = window(&rig, "full", r"stty raw -echo; printf '\033[?1000h\033[?1006hready'; exec cat -v").await;
        rig.daemon.agent_scroll("full", "-7").await.unwrap();
        until("seven turns up", || {
            tmux(&pane, &["capture-pane", "-p", "-J", "-t", &pane.id]).matches("^[[<64;").count() == 7
        })
        .await;
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn a_split_gets_its_layout_back() {
        let Some(rig) = rig("screen-split") else { return };
        let folder = rig.directory.join("repo");
        repo(&folder);
        let (id, known) = rig.agent(&folder).await;
        let pane = known.pane.unwrap().pane;
        tmux(&pane, &["split-window", "-d", "-h", "-t", &pane.id]);
        let layout = || tmux(&pane, &["display-message", "-p", "-t", &pane.id, "#{window_layout}"]);
        let before = (layout(), sizes(&pane));
        watch(&rig, &id, "30").await;
        let width = before.1.split(['x', ' ']).nth(2).unwrap().to_owned();
        until("narrow", || sizes(&pane).starts_with("30x") && sizes(&pane).contains(&format!(" {width}x"))).await;
        until("back", || (layout(), sizes(&pane)) == before).await;
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn a_daemon_that_stops_or_starts_gives_the_sizes_back() {
        let Some(rig) = rig("screen-stop") else { return };
        let folder = rig.directory.join("repo");
        repo(&folder);
        let (id, known) = rig.agent(&folder).await;
        let pane = known.pane.unwrap().pane;
        let before = sizes(&pane);
        watch(&rig, &id, "40").await;
        until("narrow", || sizes(&pane).starts_with("40x")).await;
        rig.daemon.stop_screens().await;
        assert_eq!(sizes(&pane), before);

        // One that ended with no chance to: what it kept is read at the next start.
        let size = pane.size().await.unwrap();
        pane.narrow(&size, 40, None).await.unwrap();
        let kept = vec![Kept { pane: pane.clone(), before: size }];
        std::fs::write(rig.directory.join("screens.json"), serde_json::to_vec(&kept).unwrap()).unwrap();
        rig.daemon.clear_screens().await;
        assert_eq!(sizes(&pane), before);
        assert!(!rig.directory.join("screens.json").exists());
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn a_closed_agent_ends_its_stream_and_what_cannot_be_watched_is_refused() {
        let Some(rig) = rig("screen-closed") else { return };
        let folder = rig.directory.join("repo");
        repo(&folder);
        let (id, _) = rig.agent(&folder).await;
        for (session, cols) in [("nobody", "48"), (id.as_str(), "5"), (id.as_str(), "wide")] {
            assert!(rig.daemon.watch_screen(session, cols, None, false).await.is_err(), "{session} {cols}");
        }
        watch(&rig, &id, "48").await;
        until("the screen", || held(&rig, &id).is_some()).await;
        rig.daemon.close_agent(&id, false).await.unwrap();
        until("gone", || held(&rig, &id).is_none()).await;
        assert!(rig.daemon.watch_screen(&id, "48", None, false).await.is_err());
    }

    /// A rig whose database is a fake that remembers what was written.
    async fn fake_rig(name: &str) -> Option<(Rig, Fake)> {
        let (firebase, database) = Fake::start(json!({})).await;
        Some((rig_with(name, firebase)?, database))
    }

    /// An agent whose screen stands still.
    async fn still(rig: &Rig) -> String {
        let socket = Pane { socket: rig.daemon.host.socket.clone().unwrap(), id: String::new() };
        let id = tmux(&socket, &["new-window", "-d", "-P", "-F", "#{pane_id}", "printf 'still\\n'; exec sleep 600"]);
        let pane = Pane { id, ..socket };
        until("still", || tmux(&pane, &["capture-pane", "-p", "-t", &pane.id]).contains("still")).await;
        hook(&rig.daemon, "still", "SessionStart", &rig.directory, json!({}), pane, None).await;
        "still".to_owned()
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn an_unchanged_frame_writes_nothing() {
        let Some((rig, database)) = fake_rig("screen-unchanged").await else { return };
        let id = still(&rig).await;
        let (screens, _) = rig.daemon.state.subscribe(Some(vec!["screens".to_owned()]), None);
        // A phone's watch: `via` says so on the socket, as a signed command does by itself.
        let args = json!({ "sessionId": id, "cols": "80", "via": "phone" });
        rig.daemon.run_command("screenWatch", args.as_object().unwrap(), None).await.unwrap();
        until("written", || !database.at(&format!("screens/m1/{id}")).is_null()).await;
        // Past the redraw after the new width.
        tokio::time::sleep(Duration::from_millis(600)).await;
        changes(&screens, Duration::from_millis(10)).await;
        let writes = database.writes();
        // Several looks (100 ms each here) at the same screen.
        assert!(changes(&screens, Duration::from_millis(600)).await.is_empty());
        assert_eq!(database.writes(), writes);
        until("the node goes", || database.at(&format!("screens/m1/{id}")).is_null() && held(&rig, &id).is_none()).await;
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn a_desktop_only_watch_writes_nothing_to_firebase() {
        let Some((rig, database)) = fake_rig("screen-desktop").await else { return };
        let id = still(&rig).await;
        // An app that sends no `via` on the socket, and one that does.
        watch(&rig, &id, "48").await;
        until("the screen", || held(&rig, &id).is_some()).await;
        let args = json!({ "sessionId": id, "cols": "50", "via": "desktop" });
        rig.daemon.run_command("screenWatch", args.as_object().unwrap(), None).await.unwrap();
        until("the new width", || held(&rig, &id).is_some_and(|screen| screen["cols"] == 50)).await;
        until("the end", || held(&rig, &id).is_none()).await;
        // Nor does a daemon that stops mid-watch.
        watch(&rig, &id, "48").await;
        rig.daemon.stop_screens().await;
        tokio::time::sleep(Duration::from_millis(300)).await;
        assert_eq!(database.writes(), 0);
        let wrong = json!({ "sessionId": id, "cols": "50", "via": "tablet" });
        assert!(rig.daemon.run_command("screenWatch", wrong.as_object().unwrap(), None).await.is_err());
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn a_phone_that_leaves_takes_the_node_while_the_desktop_watches_on() {
        let Some((rig, database)) = fake_rig("screen-leaves").await else { return };
        let id = still(&rig).await;
        let node = format!("screens/m1/{id}");
        watch(&rig, &id, "80").await;
        until("the screen", || held(&rig, &id).is_some()).await;
        rig.daemon.watch_screen(&id, "80", None, true).await.unwrap();
        // The frame as it stands, though it did not change.
        until("written", || database.at(&node)["text"] == held(&rig, &id).unwrap()["text"]).await;
        for _ in 0..5 {
            tokio::time::sleep(Duration::from_millis(500)).await;
            watch(&rig, &id, "80").await;
        }
        until("the node goes", || database.at(&node).is_null()).await;
        assert!(held(&rig, &id).is_some());
    }

    #[tokio::test]
    async fn another_computers_screen_is_listened_to_only_while_watched_here() {
        let frame = json!({ "text": "theirs", "cols": 48, "rows": 30, "at": 1 });
        let (firebase, database) = Fake::start(json!({ "screens": { "m2": { "s2": frame } } })).await;
        let mut daemon = Daemon::for_test(firebase, "m1");
        let kept = std::env::temp_dir().join(format!("otto-screens-elsewhere-{}.json", std::process::id()));
        Arc::get_mut(&mut daemon).unwrap().screens = Screens::at(kept, Duration::from_millis(500), Duration::from_millis(100));
        online(&database, &["m1", "m2"]);
        let database = Arc::new(database);
        // `m2` takes the relayed watches: it knows no such session, which the desktop is told.
        let theirs = Daemon::for_test(daemon.firebase.clone(), "m2");
        let carrying = carry(database.clone(), vec![daemon.clone(), theirs]);
        daemon.state.set("live", Some("m2"), "s2", Some(json!({"state": "idle"})), Src::Remote);
        assert_eq!(daemon.firebase.open_streams(), 0);
        // No `macId`: the live item says whose it is.
        let args = json!({ "sessionId": "s2", "cols": "48" });
        for _ in 0..2 {
            let error = daemon.run_command("screenWatch", args.as_object().unwrap(), None).await.unwrap_err();
            assert!(format!("{error:#}").contains("does not know this session"), "{error:#}");
        }
        carrying.abort();
        until("theirs", || daemon.state.get("screens", Some("m2"), "s2").is_some_and(|screen| screen["text"] == "theirs")).await;
        assert_eq!(daemon.firebase.open_streams(), 1);
        until("let go", || daemon.state.get("screens", Some("m2"), "s2").is_none() && daemon.firebase.open_streams() == 0).await;
        assert!(database.at("screens/m2/s2/text") == "theirs");
        assert!(daemon.watch_screen_elsewhere("m2", "a/b").await.is_err());
    }

    /// The desktop on `m2` watches an agent of `m1`: the relayed watch makes `m1` write the frames, which `m2` listens to.
    #[tokio::test(flavor = "multi_thread")]
    async fn a_relayed_watch_writes_the_frames_to_firebase() {
        let (firebase, database) = Fake::start(json!({})).await;
        let database = Arc::new(database);
        let desk = Daemon::for_test(firebase.clone(), "m2");
        let Some(rig) = rig_with("screen-relayed", firebase) else { return };
        online(&database, &["m1", "m2"]);
        let id = still(&rig).await;
        let node = format!("screens/m1/{id}");
        let carrying = carry(database.clone(), vec![desk.clone(), rig.daemon.clone()]);
        let args = json!({ "sessionId": id, "cols": "60", "via": "desktop", "macId": "m1" });
        let sent = desk.socket_command("screenWatch", args.as_object().unwrap().clone()).await;
        assert_eq!(sent.unwrap(), None);
        until("written", || database.at(&node)["cols"] == 60).await;
        assert!(desk.screens.held.lock().await.elsewhere.contains_key(&("m1".to_owned(), id.clone())));
        carrying.abort();
        until("the node goes", || database.at(&node).is_null() && held(&rig, &id).is_none()).await;
    }

    #[test]
    fn a_frame_keeps_its_newest_16_kb() {
        assert_eq!(clip("a\nb".to_owned(), TEXT_MOST), "a\nb");
        let lines: Vec<String> = (0..1000).map(|number| format!("{number:04} {}", "é".repeat(20))).collect();
        let cut = clip(lines.join("\n"), TEXT_MOST);
        assert!(cut.len() <= TEXT_MOST && cut.len() > TEXT_MOST - 100, "{}", cut.len());
        assert!(cut.starts_with(|first: char| first.is_ascii_digit()) && cut.ends_with(&lines[999]), "whole lines, the newest");
        assert!(lines.join("\n").ends_with(&cut));
        let coloured = clip(format!("{}\nlast", "\u{1b}[38;5;208mx".repeat(TEXT_MOST / 10)), TEXT_MOST);
        assert_eq!(coloured, format!("{}\nlast", "x".repeat(TEXT_MOST / 10)));
        let long = clip(format!("top\n{}", "é".repeat(TEXT_MOST)), TEXT_MOST);
        assert!(long.len() <= TEXT_MOST && long.chars().all(|char| char == 'é'));
    }
}
