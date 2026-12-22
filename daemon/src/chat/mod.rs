//! `otto chat`: the chat with Otto at the terminal, drawn the way Claude Code draws its own. Finished messages go
//! into the terminal's scrollback, their markdown rendered; under them a live area is redrawn in place — what Otto
//! does now, a permission it waits on, the input box and a status line. Not at a terminal (a pipe), it falls back
//! to plain lines.

mod editor;
pub mod window;
mod markdown;
mod text;

use crate::daemon::{ChatEntry, Live};
use crate::protocol::{AssistantState, ChatRole, Limits, Task, TaskState};
use crate::socket::{Call, Reply, Request};
use anyhow::{Context, Result, bail};
use crossterm::cursor::{Hide, MoveTo, MoveToColumn, MoveUp, Show};
use crossterm::event::{
    DisableBracketedPaste, EnableBracketedPaste, Event, EventStream, KeyCode, KeyEvent, KeyEventKind, KeyModifiers,
    KeyboardEnhancementFlags, PopKeyboardEnhancementFlags, PushKeyboardEnhancementFlags,
};
use crossterm::style::{Attribute, Color};
use crossterm::terminal::{self, BeginSynchronizedUpdate, Clear, ClearType, EndSynchronizedUpdate};
use crossterm::{execute, queue};
use editor::Editor;
use futures_util::StreamExt;
use std::collections::BTreeMap;
use std::io::{IsTerminal, Write};
use std::time::{Duration, Instant};
use text::{Line, Span, Style, bold, dim, fg, truncate, width, wrap};
use tokio::sync::mpsc;

/// Otto's colour: its bullet, the spinner, the selection.
const OTTO: Color = Color::DarkYellow;
const SPINNER: [&str; 10] = ["·", "✢", "✳", "✶", "✻", "✽", "✻", "✶", "✳", "✢"];
const COMMANDS: [(&str, &str); 8] = [
    ("/help", "the keys and the commands"),
    ("/status", "Otto's session: its state, model and context"),
    ("/tasks", "the open tasks and where each stands"),
    ("/interrupt", "stops Otto's turn (Esc does too)"),
    ("/renew", "a new session, after Otto writes its handoff"),
    ("/restart", "restarts Otto's session"),
    ("/clear", "clears the screen; the chat stays"),
    ("/exit", "leaves (Ctrl-D, or Ctrl-C twice)"),
];
const PLACEHOLDER: &str = "Write to Otto  ·  / for commands";
const HISTORY_KEPT: usize = 500;
const CONNECT_WAIT: Duration = Duration::from_secs(10);
const RECONNECT_EVERY: Duration = Duration::from_secs(2);
const NOTICE_FOR: Duration = Duration::from_secs(4);
const TWICE_WITHIN: Duration = Duration::from_millis(1500);
const TICK: Duration = Duration::from_millis(100);

pub async fn run() -> Result<()> {
    if !std::io::stdin().is_terminal() || !std::io::stdout().is_terminal() {
        return plain().await;
    }
    // The first answer comes before the screen changes, so a refusal (no Otto on this Mac) reads as a plain error.
    let mut call = Call::start(&Request::Chat { live: true }).await?;
    let first = tokio::time::timeout(CONNECT_WAIT, call.next()).await.context("the daemon did not answer")??;
    let first = match first {
        Some(Reply::Error { message }) => bail!("{message}"),
        Some(reply) => reply,
        None => bail!("the daemon closed the chat"),
    };
    let (sender, mut incoming) = mpsc::unbounded_channel();
    let _ = sender.send(Incoming::Reply(first));
    listen(call, sender.clone());
    let terminal = Terminal::enter()?;
    let mut chat = Chat::new(sender)?;
    let result = chat.run(&mut incoming).await;
    chat.leave();
    drop(terminal);
    result
}

/// What reaches the chat besides the keys. A chat entry is the big one, a few a second at most: not worth a box.
#[allow(clippy::large_enum_variant)]
enum Incoming {
    Reply(Reply),
    /// The connection to the daemon went: why.
    Lost(String),
    Back,
    Answer { action: Action, result: std::result::Result<String, String> },
}

enum Action {
    Tell(String),
    Command(&'static str),
    Tasks,
    Permission,
}

/// Reads the chat's replies, and connects again when the daemon goes away (a restart, an update).
fn listen(call: Call, sender: mpsc::UnboundedSender<Incoming>) {
    tokio::spawn(async move {
        let mut call = call;
        loop {
            let reason = loop {
                match call.next().await {
                    Ok(Some(reply)) => {
                        if sender.send(Incoming::Reply(reply)).is_err() {
                            return;
                        }
                    }
                    Ok(None) => break "the daemon closed the chat".to_owned(),
                    Err(error) => break format!("{error:#}"),
                }
            };
            if sender.send(Incoming::Lost(reason)).is_err() {
                return;
            }
            call = loop {
                tokio::time::sleep(RECONNECT_EVERY).await;
                if sender.is_closed() {
                    return;
                }
                if let Ok(call) = Call::start(&Request::Chat { live: true }).await {
                    break call;
                }
            };
            if sender.send(Incoming::Back).is_err() {
                return;
            }
        }
    });
}

/// The terminal in raw mode, with bracketed paste and, where the terminal has it, keys told apart (Shift-Enter);
/// put back as it was when dropped, or on a panic.
struct Terminal {
    is_enhanced: bool,
}

impl Terminal {
    fn enter() -> Result<Self> {
        terminal::enable_raw_mode()?;
        let is_enhanced = matches!(terminal::supports_keyboard_enhancement(), Ok(true));
        let mut out = std::io::stdout();
        execute!(out, EnableBracketedPaste)?;
        if is_enhanced {
            execute!(out, PushKeyboardEnhancementFlags(KeyboardEnhancementFlags::DISAMBIGUATE_ESCAPE_CODES))?;
        }
        let previous = std::panic::take_hook();
        std::panic::set_hook(Box::new(move |info| {
            restore(is_enhanced);
            previous(info);
        }));
        Ok(Self { is_enhanced })
    }
}

fn restore(is_enhanced: bool) {
    let mut out = std::io::stdout();
    if is_enhanced {
        let _ = execute!(out, PopKeyboardEnhancementFlags);
    }
    let _ = execute!(out, DisableBracketedPaste, Show);
    let _ = terminal::disable_raw_mode();
}

impl Drop for Terminal {
    fn drop(&mut self) {
        restore(self.is_enhanced);
    }
}

struct Permission {
    id: String,
    title: String,
    detail: String,
}

struct Chat {
    sender: mpsc::UnboundedSender<Incoming>,
    editor: Editor,
    width: usize,
    height: usize,
    /// The live area as last drawn: each row's width, the cursor's row and column on it, and the terminal's width
    /// then — after a resize the terminal reflows those rows, and its top is found again from them.
    drawn: Vec<usize>,
    drawn_cursor: (usize, usize),
    drawn_width: usize,
    /// Rows for the scrollback, written above the live area at the next draw.
    pending: Vec<Line>,
    /// Whether the scrollback ends with a blank row.
    ends_blank: bool,
    clear_screen: bool,
    connected: bool,
    state: Option<AssistantState>,
    model: Option<String>,
    context: Option<i64>,
    activity: Option<String>,
    limits: Option<Limits>,
    bypass: bool,
    busy_since: Option<Instant>,
    /// A tool call came since this turn started: the scrollback shows what Otto does.
    saw_tool: bool,
    /// Otto's words while it writes them.
    streaming: String,
    permissions: Vec<Permission>,
    /// The highlighted answer of the permission shown: 0 allow, 1 deny.
    choice: usize,
    suggestion: usize,
    last_id: String,
    last_day: Option<chrono::NaiveDate>,
    notice: Option<(String, Instant, Color)>,
    ctrl_c_at: Option<Instant>,
    esc_at: Option<Instant>,
    frame: usize,
}

impl Chat {
    fn new(sender: mpsc::UnboundedSender<Incoming>) -> Result<Self> {
        let (columns, rows) = terminal::size()?;
        let mut chat = Self {
            sender,
            editor: Editor::with_history(load_history()),
            width: usize::from(columns).max(20),
            height: usize::from(rows).max(8),
            drawn: Vec::new(),
            drawn_cursor: (0, 0),
            drawn_width: 0,
            pending: Vec::new(),
            ends_blank: true,
            clear_screen: false,
            connected: true,
            state: None,
            model: None,
            context: None,
            activity: None,
            limits: None,
            bypass: false,
            busy_since: None,
            saw_tool: false,
            streaming: String::new(),
            permissions: Vec::new(),
            choice: 0,
            suggestion: 0,
            last_id: String::new(),
            last_day: None,
            notice: None,
            ctrl_c_at: None,
            esc_at: None,
            frame: 0,
        };
        chat.block(vec![Line::new(vec![
            Span::new("✻ ", fg(OTTO)),
            Span::new("Otto", bold()),
            Span::new("  your assistant on this Mac · /help for the keys and commands", dim()),
        ])]);
        Ok(chat)
    }

    async fn run(&mut self, incoming: &mut mpsc::UnboundedReceiver<Incoming>) -> Result<()> {
        let mut events = EventStream::new();
        let mut tick = tokio::time::interval(TICK);
        tick.set_missed_tick_behavior(tokio::time::MissedTickBehavior::Skip);
        self.draw()?;
        loop {
            tokio::select! {
                event = events.next() => match event {
                    Some(Ok(event)) => {
                        if self.on_event(event) {
                            return Ok(());
                        }
                        self.draw()?;
                    }
                    Some(Err(error)) => return Err(error.into()),
                    None => return Ok(()),
                },
                Some(message) = incoming.recv() => {
                    self.on_incoming(message);
                    // A burst (the backlog) is drawn once.
                    while let Ok(message) = incoming.try_recv() {
                        self.on_incoming(message);
                    }
                    self.draw()?;
                }
                _ = tick.tick() => {
                    let expired = self.notice.as_ref().is_some_and(|(_, until, _)| Instant::now() >= *until);
                    if expired {
                        self.notice = None;
                    }
                    if self.is_animated() || expired {
                        self.frame += 1;
                        self.draw()?;
                    }
                }
            }
        }
    }

    fn is_animated(&self) -> bool {
        !self.connected || matches!(self.state, Some(AssistantState::Working | AssistantState::Starting))
    }

    // ---- what comes in ----

    fn on_incoming(&mut self, message: Incoming) {
        match message {
            Incoming::Reply(Reply::Chat { entry, task }) => {
                if entry.id <= self.last_id {
                    return;
                }
                self.last_id = entry.id.clone();
                if entry.role == ChatRole::Assistant {
                    self.streaming.clear();
                }
                let lines = self.entry_lines(&entry, task.as_deref());
                self.block(lines);
            }
            Incoming::Reply(Reply::Live { live }) => self.on_live(live),
            Incoming::Reply(Reply::Error { message }) => self.error(&message),
            Incoming::Reply(_) => {}
            Incoming::Lost(reason) => {
                self.connected = false;
                self.permissions.clear();
                self.streaming.clear();
                self.note(vec![Line::new(vec![Span::new("  ⎿ ", dim()), Span::new(format!("Disconnected: {reason}"), fg(Color::Red))])]);
            }
            Incoming::Back => {
                self.connected = true;
                self.notify("Connected again", Color::Green);
            }
            Incoming::Answer { action, result } => self.on_answer(action, result),
        }
    }

    fn on_live(&mut self, live: Live) {
        match live {
            Live::Status { state, model, context, activity, limits, bypass, .. } => {
                self.bypass = bypass;
                let is_busy = matches!(state, AssistantState::Working | AssistantState::Waiting);
                let was_busy = matches!(self.state, Some(AssistantState::Working | AssistantState::Waiting));
                if is_busy && !was_busy {
                    self.busy_since = Some(Instant::now());
                    self.saw_tool = false;
                }
                if !is_busy {
                    self.busy_since = None;
                    self.streaming.clear();
                }
                self.state = Some(state);
                self.model = model.or(self.model.take());
                self.context = context.or(self.context);
                self.activity = activity.filter(|_| is_busy);
                if limits.is_some() {
                    self.limits = limits;
                }
            }
            Live::Tool { name, summary } => {
                self.streaming.clear();
                self.saw_tool = true;
                let line = self.tool_line(&name, &summary);
                self.note(vec![line]);
            }
            Live::Text { delta } => self.streaming.push_str(&delta),
            Live::Permission { id, title, detail } => {
                if !self.permissions.iter().any(|permission| permission.id == id) {
                    if self.permissions.is_empty() {
                        self.choice = 0;
                    }
                    self.permissions.push(Permission { id, title, detail });
                }
            }
            Live::PermissionClosed { id, outcome } => {
                if let Some(at) = self.permissions.iter().position(|permission| permission.id == id) {
                    let permission = self.permissions.remove(at);
                    self.choice = 0;
                    let (word, color) = match outcome.as_str() {
                        "allowed" => ("Allowed", Color::Green),
                        "denied" => ("Denied", Color::Red),
                        _ => ("Closed", Color::DarkGrey),
                    };
                    // The tool call's own line, just above, shows what it runs.
                    self.note(vec![Line::new(vec![
                        Span::new("  ⎿ ", dim()),
                        Span::new(word, fg(color)),
                        Span::new(format!(" · {}", permission.title), dim()),
                    ])]);
                }
            }
        }
    }

    fn on_answer(&mut self, action: Action, result: std::result::Result<String, String>) {
        match (action, result) {
            (Action::Tell(_), Ok(_)) => {}
            (Action::Tell(text), Err(error)) => {
                self.error(&format!("not sent: {error}"));
                if self.editor.is_empty() {
                    self.editor.set(&text);
                }
            }
            (Action::Command("interrupt"), Ok(_)) => self.notify("Interrupted", OTTO),
            (Action::Command(_), Ok(message)) => {
                let lines = self.result_lines(&message);
                self.note(lines);
                self.blank();
            }
            (Action::Tasks, Ok(json)) => {
                let lines = self.task_lines(&json);
                self.note(lines);
                self.blank();
            }
            (Action::Permission, Ok(_)) => {}
            (_, Err(error)) => self.error(&error),
        }
    }

    // ---- keys ----

    /// One terminal event; `true` to leave.
    fn on_event(&mut self, event: Event) -> bool {
        match event {
            Event::Key(key) if key.kind != KeyEventKind::Release => return self.on_key(key),
            Event::Paste(text) => {
                if self.permissions.is_empty() {
                    self.editor.insert(&text.replace("\r\n", "\n").replace('\r', "\n"));
                }
            }
            Event::Resize(columns, rows) => {
                self.width = usize::from(columns).max(20);
                self.height = usize::from(rows).max(8);
            }
            _ => {}
        }
        false
    }

    fn on_key(&mut self, key: KeyEvent) -> bool {
        let ctrl = key.modifiers.contains(KeyModifiers::CONTROL);
        let alt = key.modifiers.contains(KeyModifiers::ALT);
        let shift = key.modifiers.contains(KeyModifiers::SHIFT);
        if ctrl && key.code == KeyCode::Char('c') {
            return self.ctrl_c();
        }
        if !self.permissions.is_empty() {
            self.on_permission_key(key);
            return false;
        }
        if key.code != KeyCode::Esc {
            self.esc_at = None;
        }
        let width = self.input_width();
        match key.code {
            KeyCode::Char('d') if ctrl => {
                if self.editor.is_empty() {
                    return true;
                }
                self.editor.delete();
            }
            KeyCode::Char(c) if ctrl => match c {
                'a' => self.editor.home(),
                'e' => self.editor.end(),
                'b' => self.editor.left(),
                'f' => self.editor.right(),
                'u' => self.editor.kill_before(),
                'k' => self.editor.kill_after(),
                'w' => self.editor.kill_word(),
                'j' => self.editor.insert("\n"),
                'l' => self.clear_screen = true,
                'p' => self.up(width),
                'n' => self.down(width),
                _ => {}
            },
            KeyCode::Char('b') if alt => self.editor.word_left(),
            KeyCode::Char('f') if alt => self.editor.word_right(),
            KeyCode::Char(c) => {
                self.editor.insert(&c.to_string());
                self.suggestion = 0;
            }
            KeyCode::Enter if alt || shift => self.editor.insert("\n"),
            KeyCode::Enter => {
                if self.editor.ends_with_backslash() {
                    self.editor.backspace();
                    self.editor.insert("\n");
                } else {
                    return self.submit();
                }
            }
            KeyCode::Backspace if alt || ctrl => self.editor.kill_word(),
            KeyCode::Backspace => {
                self.editor.backspace();
                self.suggestion = 0;
            }
            KeyCode::Delete => self.editor.delete(),
            KeyCode::Left if alt || ctrl => self.editor.word_left(),
            KeyCode::Right if alt || ctrl => self.editor.word_right(),
            KeyCode::Left => self.editor.left(),
            KeyCode::Right => self.editor.right(),
            KeyCode::Home => self.editor.home(),
            KeyCode::End => self.editor.end(),
            KeyCode::Up => self.up(width),
            KeyCode::Down => self.down(width),
            KeyCode::Tab => {
                if let Some((command, _)) = self.suggestions().get(self.suggestion) {
                    self.editor.set(command);
                }
            }
            KeyCode::Esc => self.esc(),
            _ => {}
        }
        false
    }

    fn up(&mut self, width: usize) {
        let count = self.suggestions().len();
        if count > 0 && !self.editor.is_browsing() {
            self.suggestion = (self.suggestion + count - 1) % count;
        } else if !self.editor.up(width) {
            self.editor.history_back();
        }
    }

    fn down(&mut self, width: usize) {
        let count = self.suggestions().len();
        if count > 0 && !self.editor.is_browsing() {
            self.suggestion = (self.suggestion + 1) % count;
        } else if !self.editor.down(width) {
            self.editor.history_forward();
        }
    }

    fn on_permission_key(&mut self, key: KeyEvent) {
        let answer = match key.code {
            KeyCode::Up | KeyCode::Down | KeyCode::Tab | KeyCode::BackTab => {
                self.choice = 1 - self.choice.min(1);
                None
            }
            KeyCode::Enter => Some(self.choice == 0),
            KeyCode::Char('y' | 'Y' | '1') => Some(true),
            KeyCode::Char('n' | 'N' | '2') | KeyCode::Esc => Some(false),
            _ => None,
        };
        if let Some(allow) = answer
            && let Some(permission) = self.permissions.first()
        {
            let request = Request::Permission { id: permission.id.clone(), allow };
            self.call(Action::Permission, request);
        }
    }

    fn ctrl_c(&mut self) -> bool {
        if !self.editor.is_empty() && self.permissions.is_empty() {
            self.editor.clear();
            self.ctrl_c_at = None;
            return false;
        }
        if self.ctrl_c_at.is_some_and(|at| at.elapsed() < TWICE_WITHIN) {
            return true;
        }
        self.ctrl_c_at = Some(Instant::now());
        self.notice = Some(("Press Ctrl-C again to quit".to_owned(), Instant::now() + TWICE_WITHIN, OTTO));
        false
    }

    fn esc(&mut self) {
        if matches!(self.state, Some(AssistantState::Working | AssistantState::Waiting)) {
            self.call(Action::Command("interrupt"), Request::Assistant { action: "interrupt".into() });
            self.notify("Interrupting Otto…", OTTO);
            return;
        }
        if self.editor.is_empty() {
            return;
        }
        if self.esc_at.is_some_and(|at| at.elapsed() < TWICE_WITHIN) {
            self.editor.clear();
            self.esc_at = None;
            self.notice = None;
        } else {
            self.esc_at = Some(Instant::now());
            self.notice = Some(("Esc again to clear".to_owned(), Instant::now() + TWICE_WITHIN, OTTO));
        }
    }

    /// Enter: a command runs, anything else goes to Otto; `true` to leave.
    fn submit(&mut self) -> bool {
        let suggestions = self.suggestions();
        if let Some((command, _)) = suggestions.get(self.suggestion)
            && !COMMANDS.iter().any(|(name, _)| *name == self.editor.text().trim())
        {
            self.editor.set(command);
        }
        let text = self.editor.take();
        save_history(self.editor.history());
        self.suggestion = 0;
        let line = text.trim();
        if line.is_empty() {
            return false;
        }
        if let Some((command, _)) = COMMANDS.iter().find(|(name, _)| *name == line) {
            return self.command(command);
        }
        let request = Request::Tell { text: text.clone(), task_id: None, source: "terminal".into(), session_id: None, attachments: Vec::new(), reply_to: None, profile: None };
        self.call(Action::Tell(text), request);
        false
    }

    fn command(&mut self, command: &'static str) -> bool {
        if !matches!(command, "/clear" | "/exit" | "/interrupt") {
            self.note(vec![Line::new(vec![Span::new("› ", dim()), Span::new(command, dim())])]);
        }
        match command {
            "/help" => {
                let lines = self.help_lines();
                self.note(lines);
                self.blank();
            }
            "/status" => self.call(Action::Command("status"), Request::Assistant { action: "status".into() }),
            "/tasks" => self.call(Action::Tasks, Request::Tool { name: "task_list".into(), args: serde_json::json!({}) }),
            "/interrupt" => self.esc_interrupt(),
            "/renew" => self.call(Action::Command("renew"), Request::Assistant { action: "renew".into() }),
            "/restart" => self.call(Action::Command("restart"), Request::Assistant { action: "restart".into() }),
            "/clear" => self.clear_screen = true,
            "/exit" => return true,
            _ => {}
        }
        false
    }

    fn esc_interrupt(&mut self) {
        self.call(Action::Command("interrupt"), Request::Assistant { action: "interrupt".into() });
        self.notify("Interrupting Otto…", OTTO);
    }

    /// A request to the daemon off the screen's loop; its answer comes back as `Incoming::Answer`.
    fn call(&self, action: Action, request: Request) {
        let sender = self.sender.clone();
        tokio::spawn(async move {
            let result = crate::otto::done(request).await.map_err(|error| format!("{error:#}"));
            let _ = sender.send(Incoming::Answer { action, result });
        });
    }

    fn suggestions(&self) -> Vec<(&'static str, &'static str)> {
        let text = self.editor.text();
        if !text.starts_with('/') || text.contains(char::is_whitespace) {
            return Vec::new();
        }
        COMMANDS.iter().copied().filter(|(name, _)| name.starts_with(text.as_str())).collect()
    }

    // ---- the scrollback ----

    /// A message: apart from what is around it by blank rows.
    fn block(&mut self, lines: Vec<Line>) {
        if !self.ends_blank {
            self.pending.push(Line::default());
        }
        self.pending.extend(lines);
        self.blank();
    }

    /// Rows that follow what came before: tool calls, a command's output.
    fn note(&mut self, lines: Vec<Line>) {
        self.ends_blank = lines.last().is_some_and(|line| line.text().trim().is_empty()) && self.ends_blank;
        self.pending.extend(lines);
    }

    fn blank(&mut self) {
        self.pending.push(Line::default());
        self.ends_blank = true;
    }

    fn error(&mut self, message: &str) {
        let lines = wrap(&[Span::new(message, fg(Color::Red))], self.width, &[Span::new("  ⎿ ", dim())], &[Span::plain("    ")]);
        self.note(lines);
    }

    fn notify(&mut self, text: &str, color: Color) {
        self.notice = Some((text.to_owned(), Instant::now() + NOTICE_FOR, color));
    }

    fn entry_lines(&mut self, entry: &ChatEntry, task: Option<&str>) -> Vec<Line> {
        let width = self.width;
        let mut lines = Vec::new();
        if let Some(time) = chrono::DateTime::from_timestamp_millis(entry.at) {
            let time = time.with_timezone(&chrono::Local);
            let day = time.date_naive();
            if self.last_day != Some(day) {
                self.last_day = Some(day);
                let today = chrono::Local::now().date_naive();
                let label = if day == today {
                    "Today".to_owned()
                } else if today.pred_opt() == Some(day) {
                    "Yesterday".to_owned()
                } else {
                    time.format("%A, %-d %B").to_string()
                };
                lines.push(Line::styled(format!("── {label} ──"), dim()));
                lines.push(Line::default());
            }
        }
        if let Some(task) = task {
            lines.push(Line::styled(format!("▸ {}", truncate(task, width.saturating_sub(2))), dim()));
        }
        match entry.role {
            ChatRole::Owner => {
                if let Some(reply) = &entry.reply_to {
                    lines.push(Line::styled(format!("  ↱ {}", truncate(&reply_quote(reply), width.saturating_sub(4))), dim()));
                }
                let mut body = wrap(&[Span::plain(entry.text.trim())], width, &[Span::new("› ", dim())], &[Span::plain("  ")]);
                if let Some(source) = entry.source.as_deref().filter(|source| *source != "terminal") {
                    let tag = format!("  · {source}");
                    match body.last_mut() {
                        Some(last) if last.width() + width_of(&tag) <= width => last.spans.push(Span::new(tag, dim())),
                        _ => body.push(Line::styled(format!("  {}", tag.trim_start()), dim())),
                    }
                }
                lines.extend(body);
            }
            ChatRole::Assistant => {
                lines.extend(bulleted(markdown::render(&entry.text, width.saturating_sub(2)), Span::new("● ", fg(OTTO))));
                // A file handed to the owner: where this Mac keeps it.
                if let Some(path) = entry.file.as_ref().and_then(|file| file.path.as_deref()) {
                    lines.push(Line::styled(format!("  {}", truncate(path, width.saturating_sub(2))), dim()));
                }
            }
            ChatRole::Event => {
                let body = markdown::render(&entry.text, width.saturating_sub(2)).into_iter().map(|line| line.restyled(|style| style.attributes.set(Attribute::Dim)));
                lines.extend(bulleted(body.collect(), Span::new("◆ ", dim())));
            }
        }
        lines
    }

    fn tool_line(&self, name: &str, summary: &str) -> Line {
        let name = tool_name(name);
        let summary = summary.lines().next().unwrap_or_default();
        let room = self.width.saturating_sub(6 + width(&name));
        Line::new(vec![
            Span::new("  ⎿ ", dim()),
            Span::new(name, bold()),
            Span::new(format!("  {}", truncate(summary, room)), dim()),
        ])
    }

    fn result_lines(&self, message: &str) -> Vec<Line> {
        let mut lines = Vec::new();
        for (index, row) in message.trim().lines().enumerate() {
            let first = if index == 0 { "  ⎿ " } else { "    " };
            lines.extend(wrap(&[Span::new(row, dim())], self.width, &[Span::new(first, dim())], &[Span::plain("    ")]));
        }
        lines
    }

    fn task_lines(&self, json: &str) -> Vec<Line> {
        let Ok(tasks) = serde_json::from_str::<BTreeMap<String, Task>>(json) else {
            return self.result_lines(json);
        };
        if tasks.is_empty() {
            return self.result_lines("No open tasks.");
        }
        let mut tasks: Vec<Task> = tasks.into_values().collect();
        tasks.sort_by_key(|task| std::cmp::Reverse(task.updated_at));
        let mut lines = Vec::new();
        for task in tasks {
            let (state, color) = match task.state {
                TaskState::Queued => ("queued", Color::DarkGrey),
                TaskState::Running => ("running", OTTO),
                TaskState::Waiting => ("waits for you", Color::Magenta),
                TaskState::Done => ("done", Color::Green),
                TaskState::Failed => ("failed", Color::Red),
            };
            let mut spans = vec![Span::new(task.title.clone(), bold()), Span::new(" — ", dim()), Span::new(state, fg(color))];
            if let Some(project) = &task.project {
                spans.push(Span::new(format!(" · {project}"), dim()));
            }
            lines.extend(wrap(&spans, self.width, &[Span::new("  ● ", fg(color))], &[Span::plain("    ")]));
            if let Some(summary) = task.summary.as_deref().filter(|summary| !summary.is_empty()) {
                lines.extend(wrap(&[Span::new(summary, dim())], self.width, &[Span::plain("    ")], &[Span::plain("    ")]));
            }
        }
        lines
    }

    fn help_lines(&self) -> Vec<Line> {
        let keys = [
            ("Enter", "sends"),
            ("\\ Enter, Alt-Enter, Ctrl-J", "a new line"),
            ("↑ ↓", "the lines sent before"),
            ("Esc", "interrupts Otto; twice, clears what is typed"),
            ("Ctrl-C", "clears what is typed; twice, quits"),
            ("Ctrl-A E U K W", "line start, end, kill back, forward, a word"),
            ("Ctrl-L", "clears the screen"),
            ("y n", "allows or denies a permission Otto waits on"),
        ];
        let mut lines = vec![Line::styled("  Keys", bold())];
        for (key, what) in keys {
            lines.push(Line::new(vec![Span::plain(format!("  {key:<26}")), Span::new(what, dim())]));
        }
        lines.push(Line::default());
        lines.push(Line::styled("  Commands", bold()));
        for (name, what) in COMMANDS {
            lines.push(Line::new(vec![Span::plain(format!("  {name:<26}")), Span::new(what, dim())]));
        }
        lines
    }

    // ---- the live area ----

    fn input_width(&self) -> usize {
        self.width.saturating_sub(2).max(1)
    }

    /// The live area's rows, and where the cursor goes on them when the input has it.
    fn live(&self) -> (Vec<Line>, Option<(usize, usize)>) {
        let mut lines = Vec::new();
        if !self.ends_blank {
            lines.push(Line::default());
        }
        if !self.streaming.trim().is_empty() {
            let body = markdown::render(&self.streaming, self.width.saturating_sub(2));
            let room = (self.height / 3).max(3);
            let skipped = body.len().saturating_sub(room);
            let mut shown = bulleted(body, Span::new("● ", fg(OTTO)));
            if skipped > 0 {
                shown.drain(..skipped);
                shown.insert(0, Line::styled("  …", dim()));
            }
            lines.extend(shown);
            lines.push(Line::default());
        }
        let status = self.status_lines();
        if !status.is_empty() {
            lines.extend(status);
            lines.push(Line::default());
        }
        let mut cursor = None;
        if let Some(permission) = self.permissions.first() {
            lines.extend(self.permission_lines(permission));
        } else {
            let (rows, (row, column)) = self.input_lines();
            cursor = Some((lines.len() + row, column));
            lines.extend(rows);
        }
        lines.extend(self.footer());
        let room = self.height.saturating_sub(1).max(1);
        if lines.len() > room {
            let cut = lines.len() - room;
            lines.drain(..cut);
            cursor = cursor.map(|(row, column)| (row.saturating_sub(cut), column));
        }
        (lines, cursor)
    }

    fn status_lines(&self) -> Vec<Line> {
        if !self.connected {
            return vec![Line::new(vec![
                Span::new("◌ ", fg(Color::Red)),
                Span::plain("Not connected to the daemon"),
                Span::new(" — trying again", dim()),
            ])];
        }
        let spinner = SPINNER[self.frame % SPINNER.len()];
        match self.state {
            Some(AssistantState::Starting) => vec![Line::new(vec![
                Span::new(format!("{spinner} "), fg(OTTO)),
                Span::new("Otto's session is starting…", fg(OTTO)),
            ])],
            Some(AssistantState::Stopped) => vec![Line::new(vec![
                Span::new("■ ", fg(Color::Red)),
                Span::plain("Otto's session stopped"),
                Span::new(" — it starts again in a moment", dim()),
            ])],
            Some(AssistantState::Waiting) if self.permissions.is_empty() => vec![Line::new(vec![
                Span::new("◇ ", fg(Color::Magenta)),
                Span::plain("Waiting for your answer on the phone"),
                Span::new("  esc to interrupt", dim()),
            ])],
            Some(AssistantState::Working) => {
                let verb = if !self.streaming.is_empty() {
                    "Writing"
                } else if self.saw_tool || self.activity.is_some() {
                    "Working"
                } else {
                    "Thinking"
                };
                let elapsed = self.busy_since.map(|since| elapsed(since.elapsed())).unwrap_or_default();
                let mut lines = vec![Line::new(vec![
                    Span::new(format!("{spinner} "), fg(OTTO)),
                    Span::new(format!("{verb}…"), fg(OTTO)),
                    Span::new(format!(" ({elapsed} · esc to interrupt)"), dim()),
                ])];
                if let Some(activity) = self.activity.as_deref().filter(|_| !self.saw_tool && self.streaming.is_empty()) {
                    lines.push(Line::new(vec![
                        Span::new("  ⎿ ", dim()),
                        Span::new(truncate(activity, self.width.saturating_sub(4)), dim()),
                    ]));
                }
                lines
            }
            _ => Vec::new(),
        }
    }

    fn permission_lines(&self, permission: &Permission) -> Vec<Line> {
        let mut lines = vec![Line::styled("─".repeat(self.width), fg(OTTO))];
        lines.extend(wrap(
            &[Span::plain("Otto wants to use "), Span::new(permission.title.clone(), bold())],
            self.width,
            &[Span::plain(" ")],
            &[Span::plain(" ")],
        ));
        let mut detail = Vec::new();
        for row in permission.detail.lines() {
            detail.extend(wrap(&[Span::new(row, fg(markdown::CODE))], self.width, &[Span::plain("   ")], &[Span::plain("   ")]));
        }
        let room = (self.height / 3).max(3);
        if detail.len() > room {
            detail.truncate(room);
            detail.push(Line::styled("   …", dim()));
        }
        lines.extend(detail);
        lines.push(Line::default());
        for (index, label) in ["Allow", "Deny"].into_iter().enumerate() {
            lines.push(if index == self.choice {
                Line::new(vec![Span::new(" ❯ ", fg(OTTO)), Span::new(label, bold())])
            } else {
                Line::new(vec![Span::plain("   "), Span::plain(label)])
            });
        }
        let more = match self.permissions.len() {
            1 => String::new(),
            count => format!(" · {} more after this", count - 1),
        };
        lines.push(Line::styled(truncate(&format!(" y allows · n or esc denies · the phone can answer too{more}"), self.width), dim()));
        lines
    }

    /// The input box's rows, and the cursor's row and column on them.
    fn input_lines(&self) -> (Vec<Line>, (usize, usize)) {
        let rule = Line::styled("─".repeat(self.width), dim());
        let prompt = Span::new("› ", bold());
        let mut lines = vec![rule.clone()];
        if self.editor.is_empty() {
            lines.push(Line::new(vec![prompt, Span::new(truncate(PLACEHOLDER, self.input_width()), dim())]));
            lines.push(rule);
            return (lines, (1, 2));
        }
        let layout = self.editor.layout(self.input_width());
        let room = (self.height / 2).max(3);
        let (row, column) = layout.cursor;
        let first = row.saturating_sub(room - 1);
        for (index, range) in layout.rows.iter().enumerate().skip(first).take(room) {
            let lead = if index == 0 { prompt.clone() } else { Span::plain("  ") };
            lines.push(Line::new(vec![lead, Span::plain(self.editor.row_text(*range))]));
        }
        lines.push(rule);
        (lines, (1 + row - first, 2 + column))
    }

    fn footer(&self) -> Vec<Line> {
        let suggestions = self.suggestions();
        if !suggestions.is_empty() {
            return suggestions
                .iter()
                .enumerate()
                .map(|(index, (name, what))| {
                    let line = if index == self.suggestion {
                        Line::new(vec![Span::new(format!("  {name:<12}"), fg(OTTO)), Span::plain(*what)])
                    } else {
                        Line::new(vec![Span::new(format!("  {name:<12}"), dim()), Span::new(*what, dim())])
                    };
                    clip(line, self.width)
                })
                .collect();
        }
        let mut left = vec![Span::new("  Otto", dim())];
        if self.bypass {
            left.push(Span::new(" · ", dim()));
            left.push(Span::new("⏵⏵ bypass", fg(Color::Red)));
        }
        if let Some(model) = &self.model {
            left.push(Span::new(format!(" · {}", model.trim_start_matches("claude-")), dim()));
        }
        if let Some(context) = self.context {
            left.push(Span::new(" · ", dim()));
            left.push(Span::new(format!("context {context}%"), level(context, 35, 45)));
        }
        if let Some(limits) = &self.limits {
            for (name, window) in [("5h", limits.five_hour), ("7d", limits.seven_day)] {
                if let Some(window) = window {
                    left.push(Span::new(" · ", dim()));
                    left.push(Span::new(format!("{name} {}%", window.used_percentage), level(window.used_percentage, 80, 95)));
                }
            }
        }
        let right = match &self.notice {
            Some((text, _, color)) => Span::new(text.clone(), fg(*color)),
            None if matches!(self.state, Some(AssistantState::Working | AssistantState::Waiting)) => Span::new("esc to interrupt", dim()),
            None => Span::new("/help", dim()),
        };
        let used: usize = left.iter().map(|span| width(&span.text)).sum();
        let right_width = width(&right.text);
        let mut line = Line::new(left);
        if used + right_width + 2 <= self.width {
            line.spans.push(Span::plain(" ".repeat(self.width - used - right_width - 1)));
            line.spans.push(right);
        } else if self.notice.is_some() {
            line = Line::new(vec![Span::plain("  "), right]);
        }
        vec![clip(line, self.width)]
    }

    // ---- drawing ----

    /// Writes the rows waiting for the scrollback, then the live area in place of the one drawn before — in one
    /// write, inside a synchronized update where the terminal has it, so nothing flickers.
    fn draw(&mut self) -> Result<()> {
        let (lines, cursor) = self.live();
        let mut buffer = Vec::new();
        queue!(buffer, BeginSynchronizedUpdate, Hide)?;
        if std::mem::take(&mut self.clear_screen) {
            queue!(buffer, Clear(ClearType::All), MoveTo(0, 0))?;
            self.drawn_cursor = (0, 0);
            self.pending.retain(|line| !line.text().is_empty());
        } else {
            queue!(buffer, MoveToColumn(0))?;
            let up = self.rows_above_cursor();
            if up > 0 {
                queue!(buffer, MoveUp(u16::try_from(up).unwrap_or(u16::MAX)))?;
            }
            queue!(buffer, Clear(ClearType::FromCursorDown))?;
        }
        for line in self.pending.drain(..) {
            buffer.extend_from_slice(line.render().as_bytes());
            buffer.extend_from_slice(b"\r\n");
        }
        for (index, line) in lines.iter().enumerate() {
            if index > 0 {
                buffer.extend_from_slice(b"\r\n");
            }
            buffer.extend_from_slice(line.render().as_bytes());
        }
        let last = lines.len().saturating_sub(1);
        let (row, column) = cursor.unwrap_or((last, lines.last().map_or(0, Line::width)));
        let column = column.min(self.width.saturating_sub(1));
        if last > row {
            queue!(buffer, MoveUp(u16::try_from(last - row).unwrap_or(u16::MAX)))?;
        }
        queue!(buffer, MoveToColumn(u16::try_from(column).unwrap_or(0)))?;
        if cursor.is_some() {
            queue!(buffer, Show)?;
        }
        queue!(buffer, EndSynchronizedUpdate)?;
        self.drawn = lines.iter().map(Line::width).collect();
        self.drawn_cursor = (row, column);
        self.drawn_width = self.width;
        let mut out = std::io::stdout().lock();
        out.write_all(&buffer)?;
        out.flush()?;
        Ok(())
    }

    /// How far above the cursor the live area drawn last starts: its rows as drawn, or as the terminal reflowed them
    /// to a new width — a row wider than the screen now takes more than one.
    fn rows_above_cursor(&self) -> usize {
        let (row, column) = self.drawn_cursor;
        if self.drawn_width == self.width {
            return row;
        }
        let width = self.width.max(1);
        self.drawn.iter().take(row).map(|drawn| drawn.max(&1).div_ceil(width)).sum::<usize>() + column / width
    }

    /// Takes the live area off the screen, leaving the scrollback.
    fn leave(&mut self) {
        let mut buffer = Vec::new();
        let _ = queue!(buffer, MoveToColumn(0));
        let up = self.rows_above_cursor();
        if up > 0 {
            let _ = queue!(buffer, MoveUp(u16::try_from(up).unwrap_or(u16::MAX)));
        }
        let _ = queue!(buffer, Clear(ClearType::FromCursorDown));
        for line in self.pending.drain(..) {
            buffer.extend_from_slice(line.render().as_bytes());
            buffer.extend_from_slice(b"\r\n");
        }
        let _ = queue!(buffer, Show);
        let mut out = std::io::stdout().lock();
        let _ = out.write_all(&buffer);
        let _ = out.flush();
    }
}

/// `lines` with `bullet` before the first and its width of spaces before the rest.
fn bulleted(lines: Vec<Line>, bullet: Span) -> Vec<Line> {
    let indent = " ".repeat(width(&bullet.text));
    let mut out = Vec::new();
    for (index, line) in lines.into_iter().enumerate() {
        let lead = if index == 0 { bullet.clone() } else { Span::plain(indent.clone()) };
        let mut spans = vec![lead];
        spans.extend(line.spans);
        out.push(if line_is_blank(&spans) { Line::default() } else { Line::new(spans) });
    }
    if out.is_empty() {
        out.push(Line::new(vec![bullet]));
    }
    out
}

fn line_is_blank(spans: &[Span]) -> bool {
    spans.iter().all(|span| span.text.trim().is_empty())
}

/// A line cut to `max` columns.
fn clip(line: Line, max: usize) -> Line {
    if line.width() <= max {
        return line;
    }
    let mut out = Vec::new();
    let mut used = 0;
    for span in line.spans {
        let room = max.saturating_sub(used);
        if room == 0 {
            break;
        }
        let text = truncate(&span.text, room);
        used += width(&text);
        out.push(Span::new(text, span.style));
    }
    Line::new(out)
}

fn width_of(text: &str) -> usize {
    width(text)
}

/// Green-free levels: plain dim below `warn`, the warning colour from it, red from `alarm`.
fn level(value: i64, warn: i64, alarm: i64) -> Style {
    if value >= alarm {
        fg(Color::Red)
    } else if value >= warn {
        fg(OTTO)
    } else {
        dim()
    }
}

/// A tool's name as the chat shows it: Otto's own tools by their name, another MCP tool as `server · tool`.
fn tool_name(name: &str) -> String {
    match name.strip_prefix("mcp__").and_then(|name| name.split_once("__")) {
        Some(("otto-assistant", tool)) => tool.to_owned(),
        Some((server, tool)) => format!("{server} · {tool}"),
        None => name.to_owned(),
    }
}

fn elapsed(duration: Duration) -> String {
    let seconds = duration.as_secs();
    if seconds < 60 { format!("{seconds}s") } else { format!("{}m {:02}s", seconds / 60, seconds % 60) }
}

fn history_path() -> std::path::PathBuf {
    crate::paths::config_dir().join("chat-history.json")
}

fn load_history() -> Vec<String> {
    std::fs::read(history_path()).ok().and_then(|bytes| serde_json::from_slice(&bytes).ok()).unwrap_or_default()
}

fn save_history(history: &[String]) {
    let kept = &history[history.len().saturating_sub(HISTORY_KEPT)..];
    if let Ok(json) = serde_json::to_vec(kept) {
        let _ = crate::paths::write_atomic(&history_path(), &json);
    }
}

/// The chat as plain lines, for a pipe: the last messages, then each new one, while lines read go to Otto.
/// The message an owner's message answers, on one line: whose, and the words quoted.
fn reply_quote(reply: &crate::protocol::ReplyTo) -> String {
    let who = match reply.author.as_str() {
        "owner" => "You",
        "otto" => "Otto",
        "worker" => "Worker",
        "event" => "Event",
        _ => "Message",
    };
    format!("{who}: «{}»", reply.text)
}

async fn plain() -> Result<()> {
    use tokio::io::{AsyncBufReadExt, BufReader};
    let mut call = Call::start(&Request::Chat { live: false }).await?;
    let printer = tokio::spawn(async move {
        loop {
            match call.next().await {
                Ok(Some(Reply::Chat { entry, task })) => {
                    let time = chrono::DateTime::from_timestamp_millis(entry.at)
                        .map(|time| time.with_timezone(&chrono::Local).format("%H:%M").to_string())
                        .unwrap_or_default();
                    let who = match entry.role {
                        ChatRole::Assistant => "Otto".to_owned(),
                        ChatRole::Owner => format!("You ({})", entry.source.unwrap_or_default()),
                        ChatRole::Event => "·".to_owned(),
                    };
                    let task = task.map(|task| format!(" [{task}]")).unwrap_or_default();
                    let path = entry.file.and_then(|file| file.path).map(|path| format!("
{path}")).unwrap_or_default();
                    let quote = entry.reply_to.as_ref().map(|reply| format!("↱ {}
", reply_quote(reply))).unwrap_or_default();
                    println!("{time} {who}{task}
{quote}{}{path}
", entry.text);
                }
                Ok(Some(Reply::Error { message })) => {
                    eprintln!("otto: {message}");
                    break;
                }
                Ok(Some(_)) => {}
                Ok(None) | Err(_) => break,
            }
        }
    });
    let mut lines = BufReader::new(tokio::io::stdin()).lines();
    while let Some(line) = lines.next_line().await? {
        let line = line.trim().to_owned();
        if line.is_empty() {
            continue;
        }
        let request = Request::Tell { text: line, task_id: None, source: "terminal".into(), session_id: None, attachments: Vec::new(), reply_to: None, profile: None };
        if let Err(error) = crate::otto::done(request).await {
            eprintln!("otto: {error:#}");
        }
    }
    printer.abort();
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn otto_tools_go_by_their_name() {
        assert_eq!(tool_name("mcp__otto-assistant__task_update"), "task_update");
        assert_eq!(tool_name("mcp__claude_ai_Gmail__search"), "claude_ai_Gmail · search");
        assert_eq!(tool_name("Bash"), "Bash");
    }

    #[test]
    fn a_bullet_hangs_over_the_message() {
        let lines = bulleted(vec![Line::plain("one"), Line::default(), Line::plain("two")], Span::plain("● "));
        let texts: Vec<String> = lines.iter().map(Line::text).collect();
        assert_eq!(texts, ["● one", "", "  two"]);
    }

    #[test]
    fn elapsed_time_reads_short() {
        assert_eq!(elapsed(Duration::from_secs(12)), "12s");
        assert_eq!(elapsed(Duration::from_secs(185)), "3m 05s");
    }
}
