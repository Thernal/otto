//! The tmux pane a session runs in, as its hooks see it (`TMUX`, `TMUX_PANE`): the daemon types into it to go on
//! with the session — Claude Code takes no input from a hook once a turn has ended.

use anyhow::{Context, Result, bail};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::os::unix::fs::MetadataExt;
use std::sync::{LazyLock, Mutex, PoisonError};
use std::time::Duration;
use tokio::process::Command;
use tokio::time::Instant;

/// What a pane shows once the session in it has exited.
const SHELLS: [&str; 4] = ["zsh", "bash", "sh", "fish"];
const POLL: Duration = Duration::from_millis(500);
const EXIT_POLL: Duration = Duration::from_secs(5);
/// How long a pane is given to come to its shell before a line is typed there, and how often it is looked at.
const SHELL_WAIT: Duration = Duration::from_secs(5);
const SHELL_POLL: Duration = Duration::from_millis(100);
/// The locale a tmux server gets where nothing names a UTF-8 one (a LaunchAgent has none): without it zsh garbles the
/// letters outside ASCII typed at it, and `pbcopy` in an agent's window the ones it is given.
const UTF8_LOCALE: &str = if cfg!(target_os = "macos") { "en_US.UTF-8" } else { "C.UTF-8" };
/// How long a line the shell reads from a file is kept there.
const TYPED_KEPT: Duration = Duration::from_secs(60);
const TMUX_TIMEOUT: Duration = Duration::from_secs(15);
/// Claude Code reads a burst of keys as a paste, in which Enter is a new line: it comes after a pause.
const PASTE_SETTLE: Duration = Duration::from_millis(300);
/// Keys pressed one by one, so a menu takes each as a key and not a paste.
const KEY_PAUSE: Duration = Duration::from_millis(250);
const PEEK_LINES: &str = "-40";
/// What Claude Code's status line says while a turn runs: `esc to interrupt`, `enter to interrupt and send`.
const TURN_RUNS: &str = "to interrupt";
/// What the list of background agents says in its empty prompt box, and of its keys under it.
const AGENTS_PLACEHOLDER: &str = "describe a task for a new session";
const AGENTS_KEYS: &str = "space to reply";
/// The most lines `clear_prompt` clears, and how long it lets Claude Code redraw after each key.
const CLEAR_LINES: usize = 40;
const CLEAR_SETTLE: Duration = Duration::from_millis(150);
/// How much of a prompt box's text a refusal to clear it shows.
const CLEARED_SHOWN: usize = 200;
/// SGR's faint (dim) intensity: what Claude Code draws its suggestions and placeholders in.
const FAINT: u16 = 2;
/// SGR's normal intensity, neither bold nor faint.
const NORMAL_INTENSITY: u16 = 22;

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Pane {
    /// The tmux server's socket: `TMUX` up to its first comma.
    pub socket: String,
    /// `%12`.
    pub id: String,
}

/// A pane and the program it was seen running: typed into only while it runs that one still — once the session in
/// it ended, keys would reach whatever runs there next.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Running {
    pub pane: Pane,
    /// Claude Code shows as its version (`2.1.312`).
    pub program: String,
}

/// What a pane shows: whether it is alive and the program in front.
enum Shown {
    Gone,
    Shell,
    Program(String),
    /// Its server runs, but the server's socket is gone, or it did not answer in time: nothing says the pane is over.
    Unreachable,
}

/// What became of a tmux server's socket that was looked for.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Socket {
    /// It is there: it was, or its server made it again.
    Here,
    /// Gone, and no server of it runs: whatever ran there is over.
    NoServer,
    /// Gone while its server runs, which did not make it again.
    Lost,
}

/// A pane as `list-panes` shows it, running a program.
#[derive(Debug, Clone, PartialEq)]
pub struct Listed {
    pub running: Running,
    /// The pane's own process: its shell, or the program itself.
    pub pid: u32,
}

/// A pane as a watcher sees it now.
#[derive(Debug, Clone, PartialEq)]
pub struct View {
    /// With its colours, as SGR sequences.
    pub text: String,
    pub cols: u32,
    pub rows: u32,
    /// Its column and row; none while the program hides it, or while looking further up.
    pub cursor: Option<(u32, u32)>,
    /// How many lines further up than the pane itself.
    pub back: u32,
}


/// How long a program may take to draw itself into a taller window, and between two looks at whether it did.
const DRAWS_WITHIN: Duration = Duration::from_millis(1500);
const DRAWN_LOOK: Duration = Duration::from_millis(30);

/// Turns of the wheel go to a program this far apart, also those of two commands: Claude Code moves one line a turn, but
/// takes closer ones, or many in one read, for a quick hand and goes ever further (measured 2026-12-24: 3 turns every
/// 60 ms moved 3 lines at first and 20 after a second; 24 turns one by one, 30 ms apart, moved 24, two by two 27).
const TURNS_APART: Duration = Duration::from_millis(30);
/// With more than this left it is a quick hand: how far it goes matters more than where exactly it stops.
const FAR: i32 = 20;

/// When the wheel last turned in each pane, by its server's socket and its id.
static TURNED: LazyLock<Mutex<HashMap<String, Instant>>> = LazyLock::new(Mutex::default);

/// How many turns go at once of the `left` ones.
fn turns_of(left: i32) -> i32 {
    let most = if left.abs() > FAR { 3 } else { 2 };
    left.clamp(-most, most)
}

/// `steps` turns of the wheel (negative: up) at the middle of a pane, as its program reads them: in SGR's encoding, or
/// in X10's, the button and the place as characters past 32.
fn wheel(steps: i32, sgr: bool, cols: u32, rows: u32) -> String {
    let button = if steps < 0 { 64 } else { 65 };
    let (x, y) = (cols / 2 + 1, rows / 2 + 1);
    let one = if sgr {
        format!("\u{1b}[<{button};{x};{y}M")
    } else {
        let byte = |value: u32| char::from_u32(32 + value.min(95)).unwrap_or(' ');
        format!("\u{1b}[M{}{}{}", byte(button), byte(x), byte(y))
    };
    one.repeat(steps.unsigned_abs() as usize)
}

/// What `capture-pane -e -N` prints, as a watcher reads it: text and its colours alone. The blanks tmux pads a line with
/// go (those on a background stay), so do the links' sequences, and the line-drawing set becomes the characters it draws.
fn tidy(captured: &str) -> String {
    let mut out = String::with_capacity(captured.len());
    // What came since the last thing seen: blanks, and the colours between them.
    let mut held = String::new();
    let (mut filled, mut inverse, mut drawing) = (false, false, false);
    let mut rest = captured;
    while let Some(char) = rest.chars().next() {
        if let Some(sequence) = rest.strip_prefix("\u{1b}[") {
            let Some((codes, after)) = sequence.split_once('m') else { break };
            paint(codes, &mut filled, &mut inverse);
            held.push_str(&rest[..rest.len() - after.len()]);
            rest = after;
            continue;
        }
        if rest.starts_with("\u{1b}]") {
            // A link's: up to its `ESC \\` or its bell.
            let ends = [rest.find("\u{1b}\\").map(|at| at + 2), rest.find('\u{7}').map(|at| at + 1)];
            let Some(end) = ends.into_iter().flatten().min() else { break };
            rest = &rest[end..];
            continue;
        }
        rest = &rest[char.len_utf8()..];
        match char {
            '\u{e}' => drawing = true,
            '\u{f}' => drawing = false,
            ' ' if !filled && !inverse => held.push(' '),
            '\n' => {
                out.extend(held.drain(..).filter(|char| *char != ' '));
                out.push('\n');
            }
            char => {
                out.push_str(&held);
                held.clear();
                out.push(if drawing { drawn(char) } else { char });
            }
        }
    }
    out.truncate(out.trim_end_matches('\n').len());
    out
}

/// Follows one SGR sequence's `codes`: whether what comes next has a background, and whether its colours are swapped.
fn paint(codes: &str, filled: &mut bool, inverse: &mut bool) {
    let mut codes = codes.split(';').map(|code| code.parse::<u32>().unwrap_or(0));
    while let Some(code) = codes.next() {
        match code {
            0 => (*filled, *inverse) = (false, false),
            7 => *inverse = true,
            27 => *inverse = false,
            40..=47 | 100..=107 => *filled = true,
            49 => *filled = false,
            38 | 48 | 58 => {
                let taken = if codes.next() == Some(2) { 3 } else { 1 };
                codes.by_ref().take(taken).for_each(drop);
                *filled |= code == 48;
            }
            _ => {}
        }
    }
}

/// A letter of the line-drawing set (VT100's) as the character it draws.
fn drawn(letter: char) -> char {
    match letter {
        'a' => '▒',
        'j' => '┘',
        'k' => '┐',
        'l' => '┌',
        'm' => '└',
        'n' => '┼',
        'q' => '─',
        't' => '├',
        'u' => '┤',
        'v' => '┴',
        'w' => '┬',
        'x' => '│',
        '~' => '·',
        other => other,
    }
}

/// The keys a terminal sends as a sequence, with tmux's name for each.
const SEQUENCES: [(&str, &str); 10] = [
    ("\u{1b}[A", "Up"),
    ("\u{1b}[B", "Down"),
    ("\u{1b}[C", "Right"),
    ("\u{1b}[D", "Left"),
    ("\u{1b}[H", "Home"),
    ("\u{1b}[F", "End"),
    ("\u{1b}[Z", "BTab"),
    ("\u{1b}[3~", "DC"),
    ("\u{1b}[5~", "PPage"),
    ("\u{1b}[6~", "NPage"),
];

#[derive(Debug, PartialEq)]
enum Part<'a> {
    Text(&'a str),
    Key(&'static str),
}

/// `text` as it is typed: the keys among it apart from the text between them.
fn parts(mut text: &str) -> Vec<Part<'_>> {
    let mut parts = Vec::new();
    while !text.is_empty() {
        let next = SEQUENCES.iter().filter_map(|(sequence, key)| Some((text.find(sequence)?, *sequence, *key))).min();
        let Some((at, sequence, key)) = next else {
            parts.push(Part::Text(text));
            break;
        };
        if at > 0 {
            parts.push(Part::Text(&text[..at]));
        }
        parts.push(Part::Key(key));
        text = &text[at + sequence.len()..];
    }
    parts
}

/// `text` as one argument of a tmux command: tmux ends the command at a `;` its last argument ends with.
fn argument(text: &str) -> String {
    match text.strip_suffix(';') {
        Some(rest) => format!("{rest}\\;"),
        None => text.to_owned(),
    }
}

/// A window's size and layout as they were before a pane of it was narrowed (`screen`), to put back.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Size {
    /// `@3`.
    pub window: String,
    /// The tmux server's process: after it restarts, the same ids name other windows.
    pub server: u32,
    pub columns: u32,
    pub rows: u32,
    pub pane_columns: u32,
    /// None in a file an older daemon kept.
    #[serde(default)]
    pub pane_rows: Option<u32>,
    pub panes: u32,
    pub zoomed: bool,
    pub layout: String,
    /// The window's own `window-size`, when it has one.
    pub sizing: Option<String>,
}

impl Size {
    /// The pane fills its window: the window is resized, else the pane within it.
    fn alone(&self) -> bool {
        self.panes == 1 || self.zoomed
    }
}

/// Every pane of the server at `socket` that runs a program, asked of the tmux at `program`.
pub async fn programs(program: &std::path::Path, socket: &str) -> Result<Vec<Listed>> {
    let format = "#{pane_id} #{pane_pid} #{pane_dead} #{pane_current_command}";
    let shown = run(program, socket, &["list-panes", "-a", "-F", format]).await?;
    Ok(shown
        .lines()
        .filter_map(|line| {
            let mut fields = line.split_whitespace();
            let (id, pid, dead) = (fields.next()?, fields.next()?.parse().ok()?, fields.next()?);
            let command = fields.next()?.trim_start_matches('-');
            (dead == "0" && !SHELLS.contains(&command)).then(|| Listed {
                running: Running { pane: Pane { socket: socket.to_owned(), id: id.to_owned() }, program: command.to_owned() },
                pid,
            })
        })
        .collect())
}

impl Pane {
    /// The same pane, however its server's socket is spelled (`/tmp` is `/private/tmp` on macOS).
    pub fn same(&self, other: &Self) -> bool {
        let real = |socket: &str| std::fs::canonicalize(socket).unwrap_or_else(|_| socket.into());
        self.id == other.id && (self.socket == other.socket || real(&self.socket) == real(&other.socket))
    }

    /// The pane this process runs in; `None` outside tmux.
    pub fn from_env() -> Option<Self> {
        let socket = std::env::var("TMUX").ok()?.split(',').next()?.to_owned();
        let id = std::env::var("TMUX_PANE").ok()?;
        Some(Self { socket, id }).filter(|pane| !pane.socket.is_empty() && !pane.id.is_empty())
    }

    /// The pane with the program it runs now; `None` when it is gone or at its shell.
    pub async fn running(self) -> Option<Running> {
        let Shown::Program(program) = self.shown().await else { return None };
        Some(Running { pane: self, program })
    }

    /// A new window of the tmux server at `socket`, its shell in `cwd`; a new session when the server runs none.
    pub async fn open(socket: &str, cwd: &str) -> Result<Self> {
        Self::open_in(socket, cwd, None).await
    }

    /// A new window in the tmux session `session` — created when missing — or, with `None`, in the current one.
    pub async fn open_in(socket: &str, cwd: &str, session: Option<&str>) -> Result<Self> {
        give_locale(socket).await;
        // Exactly that session: `Otto:` alone would be taken as a prefix of `Otto workers`.
        let target = session.map(|session| format!("={session}:"));
        let mut window = vec!["new-window", "-d", "-c", cwd, "-P", "-F", "#{pane_id}"];
        if let Some(target) = &target {
            window.extend(["-t", target.as_str()]);
        }
        let id = match tmux(socket, &window).await {
            Ok(id) => id,
            Err(_) => {
                let name = session.unwrap_or("otto");
                match tmux(socket, &["new-session", "-d", "-s", name, "-c", cwd, "-P", "-F", "#{pane_id}"]).await {
                    Ok(id) => id,
                    // Another start made the session in between (two workers started at once): a window in it.
                    Err(error) => tmux(socket, &window).await.map_err(|_| error)?,
                }
            }
        };
        let pane = Self { socket: socket.to_owned(), id: id.trim().to_owned() };
        for _ in 0..20 {
            if matches!(pane.shown().await, Shown::Shell) {
                return Ok(pane);
            }
            tokio::time::sleep(POLL).await;
        }
        bail!("the new window's shell did not start")
    }

    /// Types `line` at the pane's shell and runs it; `false`, typing nothing, when the pane does not come to its shell
    /// within `SHELL_WAIT`: a prompt that asks git first shows `git` for a moment, in a large repo for longer.
    pub async fn run_at_shell(&self, line: &str) -> Result<bool> {
        let deadline = tokio::time::Instant::now() + SHELL_WAIT;
        while !matches!(self.shown().await, Shown::Shell) {
            if tokio::time::Instant::now() >= deadline {
                return Ok(false);
            }
            tokio::time::sleep(SHELL_POLL).await;
        }
        if line.is_ascii() {
            self.submit(line).await?;
        } else {
            self.submit(&from_file(line)?).await?;
        }
        Ok(true)
    }

    /// Ends the pane and what runs in it; its window goes with its last pane.
    pub async fn kill(&self) -> Result<()> {
        self.tmux(&["kill-pane", "-t", &self.id]).await?;
        Ok(())
    }

    /// Resolves once the pane runs a program, `false` when it does not within `limit`.
    pub async fn starts_program(&self, limit: Duration) -> bool {
        let deadline = tokio::time::Instant::now() + limit;
        while tokio::time::Instant::now() < deadline {
            if matches!(self.shown().await, Shown::Program(_)) {
                return true;
            }
            tokio::time::sleep(POLL).await;
        }
        false
    }

    /// The program in front; `None` at its shell, or with the pane gone.
    pub async fn program(&self) -> Option<String> {
        match self.shown().await {
            Shown::Program(program) => Some(program),
            Shown::Shell | Shown::Gone | Shown::Unreachable => None,
        }
    }

    /// The pane's last lines, as the terminal shows them.
    pub async fn peek(&self) -> Result<String> {
        let shown = self.tmux(&["capture-pane", "-p", "-t", &self.id, "-S", PEEK_LINES]).await?;
        Ok(shown.trim_end().to_owned())
    }

    /// The pane's last lines as [`peek`](Self::peek) gives them, without what is drawn dimmed ([`typed`]).
    pub async fn peek_typed(&self) -> Result<String> {
        let shown = self.tmux(&["capture-pane", "-p", "-e", "-t", &self.id, "-S", PEEK_LINES]).await?;
        Ok(typed(&shown).trim_end().to_owned())
    }

    /// Its window's size and layout now.
    pub async fn size(&self) -> Result<Size> {
        let format = "#{window_id} #{pid} #{window_width} #{window_height} #{pane_width} #{pane_height} \
                      #{window_panes} #{window_zoomed_flag} #{window_layout}";
        let shown = self.tmux(&["display-message", "-p", "-t", &self.id, format]).await?;
        let mut fields = shown.split_whitespace();
        let mut next = || fields.next().context("tmux did not say the window's size");
        let window = next()?.to_owned();
        let (server, columns, rows) = (next()?.parse()?, next()?.parse()?, next()?.parse()?);
        let (pane_columns, pane_rows, panes) = (next()?.parse()?, Some(next()?.parse()?), next()?.parse()?);
        let (zoomed, layout) = (next()? == "1", next()?.to_owned());
        // Empty unless the window has one of its own.
        let sizing = self.tmux(&["show-options", "-w", "-q", "-v", "-t", &self.id, "window-size"]).await?;
        let sizing = Some(sizing.trim().to_owned()).filter(|sizing| !sizing.is_empty());
        Ok(Size { window, server, columns, rows, pane_columns, pane_rows, panes, zoomed, layout, sizing })
    }

    /// Makes the pane `columns` wide, and `rows` high when given: its window when it fills it, else the pane in its
    /// split.
    pub async fn narrow(&self, size: &Size, columns: u32, rows: Option<u32>) -> Result<()> {
        let command = if size.alone() { "resize-window" } else { "resize-pane" };
        let (columns, rows) = (columns.to_string(), rows.map(|rows| rows.to_string()));
        let mut arguments = vec![command, "-t", &self.id, "-x", &columns];
        if let Some(rows) = &rows {
            arguments.extend(["-y", rows]);
        }
        self.tmux(&arguments).await?;
        Ok(())
    }

    /// Puts the window back as `size` has it; nothing when the pane is no longer in that window of that server.
    pub async fn restore(&self, size: &Size) -> Result<()> {
        let now = self.size().await?;
        if now.window != size.window || now.server != size.server {
            return Ok(());
        }
        if size.alone() {
            let (columns, rows) = (size.columns.to_string(), size.rows.to_string());
            self.tmux(&["resize-window", "-t", &self.id, "-x", &columns, "-y", &rows]).await?;
            // `resize-window` sets the window to `manual`: it follows its clients again as it did.
            match &size.sizing {
                Some(sizing) => self.tmux(&["set-option", "-w", "-t", &self.id, "window-size", sizing]).await?,
                None => self.tmux(&["set-option", "-w", "-u", "-t", &self.id, "window-size"]).await?,
            };
        } else {
            self.tmux(&["select-layout", "-t", &self.id, &size.layout]).await?;
        }
        Ok(())
    }

    /// What the pane shows now, without its history, with its width and height.
    pub async fn visible(&self) -> Result<(String, u32, u32)> {
        let size = self.tmux(&["display-message", "-p", "-t", &self.id, "#{pane_width} #{pane_height}"]).await?;
        let mut fields = size.split_whitespace().map(str::parse::<u32>);
        let (Some(Ok(columns)), Some(Ok(rows))) = (fields.next(), fields.next()) else {
            bail!("tmux did not say the pane's size");
        };
        let shown = self.tmux(&["capture-pane", "-p", "-t", &self.id]).await?;
        Ok((shown.trim_end().to_owned(), columns, rows))
    }

    /// The pane as a watcher sees it: its text with its colours, its size, and where its cursor is. `back`: that many
    /// lines further up, as far as its history goes.
    pub async fn view(&self, back: u32) -> Result<View> {
        let format = "#{pane_width} #{pane_height} #{cursor_x} #{cursor_y} #{cursor_flag} #{history_size}";
        let shown = self.tmux(&["display-message", "-p", "-t", &self.id, format]).await?;
        let mut fields = shown.split_whitespace().map(str::parse::<u32>);
        let mut next = || fields.next().and_then(Result::ok).context("tmux did not say how the pane is");
        let (cols, rows, x, y, cursor, history) = (next()?, next()?, next()?, next()?, next()?, next()?);
        let back = back.min(history);
        let (start, end) = (format!("-{back}"), (i64::from(rows) - 1 - i64::from(back)).to_string());
        let mut arguments = vec!["capture-pane", "-p", "-e", "-N", "-t", &self.id];
        if back > 0 {
            arguments.extend(["-S", &start, "-E", &end]);
        }
        let text = tidy(&self.tmux(&arguments).await?);
        Ok(View { text, cols, rows, cursor: (cursor == 1 && back == 0).then_some((x, y)), back })
    }

    /// Scrolls what the pane shows by `steps` of the wheel (negative: up, to older lines). A program that takes the
    /// mouse gets the wheel itself, one that has the whole screen without it the arrows, as a terminal does. For any
    /// other, how far its history goes is returned: the watcher looks further up by itself.
    pub async fn scroll(&self, steps: i32) -> Result<Option<u32>> {
        let format = "#{mouse_any_flag} #{mouse_button_flag} #{mouse_standard_flag} #{mouse_sgr_flag} #{alternate_on} \
                      #{pane_width} #{pane_height} #{history_size}";
        let shown = self.tmux(&["display-message", "-p", "-t", &self.id, format]).await?;
        let mut fields = shown.split_whitespace().map(str::parse::<u32>);
        let mut next = || fields.next().and_then(Result::ok).context("tmux did not say how the pane is");
        let (any, button, standard, sgr, full) = (next()?, next()?, next()?, next()?, next()?);
        let (cols, rows, history) = (next()?, next()?, next()?);
        if any == 1 || button == 1 || standard == 1 {
            let mut left = steps;
            while left != 0 {
                let turns = turns_of(left);
                tokio::time::sleep_until(self.next_turn()).await;
                self.tmux(&["send-keys", "-t", &self.id, "-l", &wheel(turns, sgr == 1, cols, rows)]).await?;
                left -= turns;
            }
        } else if full == 1 {
            let count = steps.unsigned_abs().to_string();
            let key = if steps < 0 { "Up" } else { "Down" };
            self.tmux(&["send-keys", "-t", &self.id, "-N", &count, key]).await?;
        } else {
            return Ok(Some(history));
        }
        Ok(None)
    }

    /// The last `lines` lines of what the pane's program wrote, its screen among them, with their colours. tmux keeps
    /// those of a plain program. One that holds the whole screen and scrolls by itself keeps them alone (Claude Code): its
    /// window is made that high for a moment, and it draws them all, the end as it was (measured 2026-12-24: 1,000 lines in
    /// 0.6 s). `None` when it cannot be asked: a split, or a program that has nothing more to draw.
    pub async fn past(&self, lines: u32) -> Result<Option<String>> {
        let format = "#{alternate_on} #{mouse_any_flag} #{mouse_button_flag} #{mouse_standard_flag} #{pane_height}";
        let shown = self.tmux(&["display-message", "-p", "-t", &self.id, format]).await?;
        let mut fields = shown.split_whitespace().map(str::parse::<u32>);
        let mut next = || fields.next().and_then(Result::ok).context("tmux did not say how the pane is");
        let (full, any, button, standard, rows) = (next()?, next()?, next()?, next()?, next()?);
        if full == 0 {
            let start = format!("-{}", lines.saturating_sub(rows));
            return Ok(Some(tidy(&self.tmux(&["capture-pane", "-p", "-e", "-N", "-t", &self.id, "-S", &start]).await?)));
        }
        let size = self.size().await?;
        if any + button + standard == 0 || !size.alone() || lines <= size.rows {
            return Ok(None);
        }
        let taller = self.resize(size.columns, lines).await;
        let drawn = match taller {
            Ok(()) => self.drawn_below(rows).await,
            Err(error) => Err(error),
        };
        // Whatever came of it, the window is as it was again.
        if self.resize(size.columns, size.rows).await.is_err() {
            self.resize(size.columns, size.rows).await?;
        }
        drawn
    }

    async fn resize(&self, columns: u32, rows: u32) -> Result<()> {
        self.tmux(&["resize-window", "-t", &self.id, "-x", &columns.to_string(), "-y", &rows.to_string()]).await?;
        Ok(())
    }

    /// The pane's text once its program drew below its first `rows` lines; `None` when it does not.
    async fn drawn_below(&self, rows: u32) -> Result<Option<String>> {
        let start = rows.to_string();
        let until = Instant::now() + DRAWS_WITHIN;
        while Instant::now() < until {
            tokio::time::sleep(DRAWN_LOOK).await;
            if !self.tmux(&["capture-pane", "-p", "-t", &self.id, "-S", &start]).await?.trim().is_empty() {
                // It may be in the middle of it.
                tokio::time::sleep(DRAWN_LOOK * 2).await;
                return Ok(Some(tidy(&self.tmux(&["capture-pane", "-p", "-e", "-N", "-t", &self.id]).await?)));
            }
        }
        Ok(None)
    }

    /// When the wheel may turn here again; that turn is taken.
    fn next_turn(&self) -> Instant {
        let now = Instant::now();
        let mut turned = TURNED.lock().unwrap_or_else(PoisonError::into_inner);
        turned.retain(|_, at| *at + TURNS_APART > now);
        let next = turned.get(&format!("{} {}", self.socket, self.id)).map_or(now, |at| *at + TURNS_APART);
        turned.insert(format!("{} {}", self.socket, self.id), next);
        next
    }

    async fn shown(&self) -> Shown {
        let format = "#{pane_dead} #{pane_current_command}";
        let shown = match self.tmux(&["display-message", "-p", "-t", &self.id, format]).await {
            Ok(shown) => shown,
            // Nor does a tmux that did not answer: under a heavy build one takes longer than `TMUX_TIMEOUT`, and on
            // 2026-12-15 every session looked at then was ended while it ran.
            Err(error) if error.is::<NoAnswer>() => return Shown::Unreachable,
            // A socket deleted under its server (`restore_socket`) says nothing of the panes, which still run.
            Err(_) if !std::path::Path::new(&self.socket).exists() && server_of(&self.socket).await.is_some() => {
                return Shown::Unreachable;
            }
            Err(_) => return Shown::Gone,
        };
        let mut fields = shown.split_whitespace();
        if fields.next() != Some("0") {
            return Shown::Gone;
        }
        match fields.next().unwrap_or_default().trim_start_matches('-') {
            "" => Shown::Gone,
            program if SHELLS.contains(&program) => Shown::Shell,
            program => Shown::Program(program.to_owned()),
        }
    }

    /// Types `text` and submits it: one line as keys, several as a paste, so their line breaks stay in.
    async fn submit(&self, text: &str) -> Result<()> {
        if text.contains('\n') {
            self.tmux(&["set-buffer", "-b", "otto", "--", text]).await?;
            self.tmux(&["paste-buffer", "-p", "-d", "-b", "otto", "-t", &self.id]).await?;
        } else {
            self.tmux(&["send-keys", "-t", &self.id, "-l", &argument(text)]).await?;
        }
        tokio::time::sleep(PASTE_SETTLE).await;
        self.tmux(&["send-keys", "-t", &self.id, "Enter"]).await?;
        Ok(())
    }

    async fn tmux(&self, arguments: &[&str]) -> Result<String> {
        tmux(&self.socket, arguments).await
    }
}

impl Running {
    /// Whether the program still runs in the pane — or may: a pane whose server lost its socket is not taken for gone.
    pub async fn is_running(&self) -> bool {
        match self.pane.shown().await {
            Shown::Program(program) => program == self.program,
            Shown::Unreachable => true,
            Shown::Gone | Shown::Shell => false,
        }
    }

    /// Resolves once the pane no longer runs the program: the session in it ended.
    pub async fn ends(&self) {
        while self.is_running().await {
            tokio::time::sleep(EXIT_POLL).await;
        }
    }

    /// Types `text` into the pane and submits it; `false`, typing nothing, once the program no longer runs there.
    pub async fn type_line(&self, text: &str) -> Result<bool> {
        if !self.is_running().await {
            return Ok(false);
        }
        self.pane.submit(text).await?;
        Ok(true)
    }

    /// Types `text` into the pane, as a paste, without sending it: a draft given back.
    pub async fn type_text(&self, text: &str) -> Result<bool> {
        if !self.is_running().await {
            return Ok(false);
        }
        self.pane.tmux(&["set-buffer", "-b", "otto", "--", text]).await?;
        self.pane.tmux(&["paste-buffer", "-p", "-d", "-b", "otto", "-t", &self.pane.id]).await?;
        Ok(true)
    }

    /// Presses `key` (tmux's name: `Escape`, `C-c`); `false` once the program no longer runs there.
    pub async fn press(&self, key: &str) -> Result<bool> {
        if !self.is_running().await {
            return Ok(false);
        }
        self.pane.tmux(&["send-keys", "-t", &self.pane.id, key]).await?;
        Ok(true)
    }

    /// Empties Claude Code's prompt box, a line at a time (`C-u` clears one, `BSpace` then joins the one above); the
    /// text it held, `None` when it held none. A suggestion of Claude Code's — the next message it guesses, drawn
    /// dimmed in the empty box — is no text: typing replaces it.
    pub async fn clear_prompt(&self) -> Result<Option<String>> {
        let Some(text) = prompt_text(&self.peek_typed().await?) else { return Ok(None) };
        let mut left = text.clone();
        for _ in 0..CLEAR_LINES {
            for key in ["C-u", "BSpace"] {
                if !self.press(key).await? {
                    bail!("its Claude Code no longer runs");
                }
                tokio::time::sleep(CLEAR_SETTLE).await;
                match prompt_text(&self.peek_typed().await?) {
                    None => return Ok(Some(text)),
                    Some(now) => left = now,
                }
            }
        }
        bail!(
            "its prompt box still holds «{}» after {CLEAR_LINES} lines were cleared (it held «{}»); worker_peek shows it",
            short(&left),
            short(&text)
        )
    }

    /// Presses each of `keys` in turn, a pause between them; `false`, at the first one the program no longer runs for.
    pub async fn press_keys(&self, keys: &[String]) -> Result<bool> {
        for (index, key) in keys.iter().enumerate() {
            if index > 0 {
                tokio::time::sleep(KEY_PAUSE).await;
            }
            if !self.press(key).await? {
                return Ok(false);
            }
        }
        Ok(true)
    }

    /// Types `text` as it is and submits nothing; its control characters and the arrows' sequences are the keys a
    /// terminal sends them for. Several lines go as a paste. `false`, typing nothing, once the program no longer runs
    /// there.
    pub async fn input(&self, text: &str) -> Result<bool> {
        if !self.is_running().await {
            return Ok(false);
        }
        let id = &self.pane.id;
        if text.contains('\n') {
            self.pane.tmux(&["set-buffer", "-b", "otto", "--", &argument(text)]).await?;
            self.pane.tmux(&["paste-buffer", "-p", "-d", "-b", "otto", "-t", id]).await?;
            return Ok(true);
        }
        for part in parts(text) {
            match part {
                // By its name: a program may have asked for its arrows in another form, which tmux knows.
                Part::Key(key) => self.pane.tmux(&["send-keys", "-t", id, key]).await?,
                Part::Text(text) => self.pane.tmux(&["send-keys", "-t", id, "-l", "--", &argument(text)]).await?,
            };
        }
        Ok(true)
    }

    /// The pane's last lines, as the terminal shows them.
    pub async fn peek(&self) -> Result<String> {
        self.pane.peek().await
    }

    /// The pane's last lines without what is drawn dimmed.
    pub async fn peek_typed(&self) -> Result<String> {
        self.pane.peek_typed().await
    }

    /// What its screen says of Claude Code's turn now.
    pub async fn turn(&self) -> Turn {
        match self.pane.peek().await {
            Ok(screen) => turn(&screen),
            Err(_) => Turn::Unknown,
        }
    }
}

/// What Claude Code's screen says of its turn.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Turn {
    /// The prompt box, and the status line under it says a turn runs.
    Running,
    /// The prompt box, and nothing runs: it waits for its next message.
    Idle,
    /// No prompt box: a menu, a dialog, a permission prompt, the shell.
    Unknown,
}

/// Claude Code draws its prompt box between two rules, its status line under them: the box shown means no menu or
/// dialog is open, and `to interrupt` in the status line means a turn runs.
pub fn turn(screen: &str) -> Turn {
    let lines = screen_lines(screen);
    let Some((top, bottom)) = prompt_box(&lines) else { return Turn::Unknown };
    if is_agents_list(&lines, top, bottom) {
        return Turn::Unknown;
    }
    let status = lines[bottom + 1..].join("\n").to_lowercase();
    if status.contains(TURN_RUNS) { Turn::Running } else { Turn::Idle }
}

/// Whose conversation a window of Claude Code's shows, as far as its screen says.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Shows {
    /// A conversation at its prompt, with the name on the rule above it: one in the background has its own there.
    Session(Option<String>),
    /// The list of background agents (`claude agents`, `←`): words typed there start a new session.
    Agents,
    /// No prompt box: a menu, a dialog, a permission prompt, the shell.
    Unknown,
}

pub fn shows(screen: &str) -> Shows {
    let lines = screen_lines(screen);
    let Some((top, bottom)) = prompt_box(&lines) else { return Shows::Unknown };
    if is_agents_list(&lines, top, bottom) {
        return Shows::Agents;
    }
    let name = lines[top].trim_matches('─').trim();
    Shows::Session((!name.is_empty()).then(|| name.to_owned()))
}

/// Whether the prompt box is the one under Claude Code's list of background agents.
fn is_agents_list(lines: &[&str], top: usize, bottom: usize) -> bool {
    lines[top + 1].contains(AGENTS_PLACEHOLDER) || lines[bottom + 1..].iter().any(|line| line.contains(AGENTS_KEYS))
}

/// How much of the running turn's answer has streamed in, as the spinner line counts it (`✢ Gallivanting… (5m 46s · ↓
/// 4 tokens)`): `4`. Its time runs on by itself; this moves only with output. The last such line on the screen.
pub fn streamed(screen: &str) -> Option<String> {
    screen.lines().rev().find_map(|line| {
        let (_, after) = line.split_once("↓ ")?;
        let (count, _) = after.split_once(" tokens")?;
        Some(count.trim().to_owned()).filter(|count| !count.is_empty())
    })
}

/// The text in Claude Code's prompt box, not sent: what an Esc before any answer gives back, or a draft. `None` when
/// the box is empty or shows its placeholder — a dimmed suggestion (`Try "…"`) a plain capture cannot tell from text.
pub fn prompt_text(screen: &str) -> Option<String> {
    let lines = screen_lines(screen);
    let (top, bottom) = prompt_box(&lines)?;
    let first = lines[top + 1].trim_start_matches(['❯', '>']).trim_start();
    let text = std::iter::once(first).chain(lines[top + 2..bottom].iter().copied()).collect::<Vec<_>>().join("\n");
    let placeholder = !text.contains('\n') && text.starts_with("Try \"") && text.ends_with('"');
    (!text.is_empty() && !placeholder).then_some(text)
}

/// A screen captured with its escape sequences (`capture-pane -e`) as plain text, without what is drawn faint: Claude
/// Code draws the next message it suggests (`❯ Finish the report…`) and its placeholder dimmed in an empty prompt box,
/// and what was typed in normal intensity — a plain capture cannot tell them apart.
pub fn typed(styled: &str) -> String {
    let mut plain = String::with_capacity(styled.len());
    let mut faint = false;
    let mut chars = styled.chars().peekable();
    while let Some(char) = chars.next() {
        if char != '\u{1b}' {
            if !faint || char == '\n' {
                plain.push(char);
            }
            continue;
        }
        match chars.next() {
            // CSI: parameters up to a final byte; `m` sets the style.
            Some('[') => {
                let mut parameters = String::new();
                let mut last = None;
                for char in chars.by_ref() {
                    if ('\u{40}'..='\u{7e}').contains(&char) {
                        last = Some(char);
                        break;
                    }
                    parameters.push(char);
                }
                if last == Some('m') {
                    faint = faint_after(&parameters, faint);
                }
            }
            // OSC (a hyperlink, a title): up to BEL or ST.
            Some(']') => {
                while let Some(char) = chars.next() {
                    if char == '\u{7}' || (char == '\u{1b}' && chars.next_if_eq(&'\\').is_some()) {
                        break;
                    }
                }
            }
            // A charset (`ESC ( B`) takes one more character; any other escape is two.
            Some('(' | ')') => {
                chars.next();
            }
            _ => {}
        }
    }
    plain
}

/// Whether text is faint after the SGR `parameters` (`2`, `0`, `38;5;246`), from `faint` before them. The colours'
/// own arguments (`38;5;n`, `38;2;r;g;b`) are no attributes: `38;2;…` sets no faint.
fn faint_after(parameters: &str, mut faint: bool) -> bool {
    let mut codes = parameters.split([';', ':']).map(|code| code.parse::<u16>().unwrap_or(0));
    while let Some(code) = codes.next() {
        match code {
            0 | NORMAL_INTENSITY => faint = false,
            FAINT => faint = true,
            38 | 48 | 58 => match codes.next() {
                Some(5) => {
                    codes.next();
                }
                Some(2) => {
                    codes.by_ref().take(3).for_each(drop);
                }
                _ => {}
            },
            _ => {}
        }
    }
    faint
}

/// `text` shortened to [`CLEARED_SHOWN`] characters.
fn short(text: &str) -> String {
    let mut short: String = text.chars().take(CLEARED_SHOWN).collect();
    if short.len() < text.len() {
        short.push('…');
    }
    short
}

fn screen_lines(screen: &str) -> Vec<&str> {
    screen.lines().map(str::trim).filter(|line| !line.is_empty()).collect()
}

/// The rules above and under Claude Code's prompt box, as indexes into the screen's lines: the last two, with the
/// prompt (`❯`) right under the first, which may hold the session's name (`──── Notification taps ─`).
fn prompt_box(lines: &[&str]) -> Option<(usize, usize)> {
    let rule = |line: &&str| line.starts_with("──") && line.chars().filter(|&char| char == '─').count() >= 20;
    let bottom = lines.iter().rposition(rule)?;
    let top = lines[..bottom].iter().rposition(|line| rule(line) || (line.starts_with("──") && line.ends_with('─')))?;
    lines.get(top + 1).is_some_and(|line| line.starts_with('❯') || line.starts_with('>')).then_some((top, bottom))
}

/// The socket of the tmux server a user's `tmux` reaches by default: `$TMUX_TMPDIR` (else `/tmp`), `tmux-<uid>`;
/// `OTTO_TMUX_SOCKET` replaces it, for the tests.
pub fn default_socket() -> String {
    if let Ok(socket) = std::env::var("OTTO_TMUX_SOCKET") {
        return socket;
    }
    // Another Otto's terminals run in a server of their own: neither lists the other's.
    let server = crate::paths::instance().map_or_else(|| "default".to_owned(), |name| crate::paths::named(Some(&name)));
    format!("{}/tmux-{}/{server}", socket_directory(), uid())
}

/// Whether a tmux server listens at `socket`.
pub async fn server_runs(socket: &str) -> bool {
    std::path::Path::new(socket).exists() && tmux(socket, &["list-sessions"]).await.is_ok()
}

/// How long until a socket that its server did not make again is tried again.
const RESTORE_EVERY: Duration = Duration::from_secs(30);
/// How long a server is given to make its socket again.
const RESTORE_WAIT: Duration = Duration::from_secs(2);

/// Has `socket` made again when it is gone while its server runs: tmux makes its socket again on `SIGUSR1`, in a
/// folder that must be there. On 2026-11-27 `/tmp/tmux-501` vanished under the server the workers run in; every pane
/// looked gone, so every session was ended and archived, then found again with nothing it had (its transcript, its
/// task). A socket its server did not make again is tried once in `RESTORE_EVERY`.
pub async fn restore_socket(socket: &str) -> Socket {
    let path = std::path::Path::new(socket);
    if path.exists() {
        return Socket::Here;
    }
    let Some(server) = server_of(socket).await else { return Socket::NoServer };
    static TRIED: std::sync::LazyLock<std::sync::Mutex<std::collections::HashMap<String, std::time::Instant>>> =
        std::sync::LazyLock::new(Default::default);
    {
        let mut tried = TRIED.lock().unwrap_or_else(std::sync::PoisonError::into_inner);
        if tried.get(socket).is_some_and(|at| at.elapsed() < RESTORE_EVERY) {
            return Socket::Lost;
        }
        tried.insert(socket.to_owned(), std::time::Instant::now());
    }
    if let Some(directory) = path.parent()
        && !directory.is_dir()
    {
        use std::os::unix::fs::PermissionsExt;
        let made = std::fs::create_dir_all(directory)
            .and_then(|()| std::fs::set_permissions(directory, std::fs::Permissions::from_mode(0o700)));
        if let Err(error) = made {
            crate::log::log!("tmux: {socket} is gone while its server {server} runs; its folder: {error}");
            return Socket::Lost;
        }
    }
    let signalled = Command::new("kill").args(["-USR1", &server.to_string()]).kill_on_drop(true).status().await;
    let deadline = tokio::time::Instant::now() + RESTORE_WAIT;
    while signalled.as_ref().is_ok_and(std::process::ExitStatus::success) && tokio::time::Instant::now() < deadline {
        if path.exists() {
            crate::log::log!("tmux: {socket} was gone while its server {server} ran; the server made it again");
            return Socket::Here;
        }
        tokio::time::sleep(Duration::from_millis(100)).await;
    }
    crate::log::log!("tmux: {socket} is gone while its server {server} runs, and it did not make it again");
    Socket::Lost
}

/// The tmux server of `socket` that still runs: the owner's tmux process whose parent is `launchd` (a server leaves
/// the client that started it) and whose command line names that socket. Asked of `ps`, as its socket is gone.
async fn server_of(socket: &str) -> Option<u32> {
    let listed = Command::new("ps").args(["-axww", "-o", "pid=,ppid=,uid=,command="]).kill_on_drop(true).output();
    let output = tokio::time::timeout(TMUX_TIMEOUT, listed).await.ok()?.ok()?;
    server_in(&String::from_utf8_lossy(&output.stdout), socket, uid(), &socket_directory())
}

/// The server of `socket` among the processes `ps` listed, for the user `uid`.
fn server_in(listed: &str, socket: &str, uid: u32, directory: &str) -> Option<u32> {
    let wanted = untmp(socket);
    listed.lines().find_map(|line| {
        let mut fields = line.split_whitespace();
        let pid: u32 = fields.next()?.parse().ok()?;
        let parent: u32 = fields.next()?.parse().ok()?;
        let owner: u32 = fields.next()?.parse().ok()?;
        let program = fields.next()?;
        let is_tmux = std::path::Path::new(program).file_name().is_some_and(|name| name == "tmux");
        let arguments: Vec<&str> = fields.collect();
        (is_tmux && parent == 1 && owner == uid && untmp(&served(&arguments, uid, directory)) == wanted).then_some(pid)
    })
}

/// The socket a tmux command line serves: its `-S`, else its `-L` label (or `default`) in the user's tmux folder.
fn served(arguments: &[&str], uid: u32, directory: &str) -> String {
    let mut label = "default";
    let mut arguments = arguments.iter();
    while let Some(argument) = arguments.next() {
        match *argument {
            "-S" => return arguments.next().map_or_else(String::new, |path| (*path).to_owned()),
            "-L" => label = arguments.next().copied().unwrap_or(label),
            "-c" | "-f" | "-T" => {
                arguments.next();
            }
            flag if flag.starts_with("-S") => return flag["-S".len()..].to_owned(),
            flag if flag.starts_with("-L") => label = &flag["-L".len()..],
            flag if flag.starts_with('-') => {}
            // The command and its own flags.
            _ => break,
        }
    }
    format!("{directory}/tmux-{uid}/{label}")
}

/// `/tmp` is `/private/tmp` on macOS: one spelling of both.
fn untmp(socket: &str) -> &str {
    socket.strip_prefix("/private").filter(|rest| rest.starts_with("/tmp/")).unwrap_or(socket)
}

/// The folder of the user's tmux folders: `$TMUX_TMPDIR`, else `/tmp`.
fn socket_directory() -> String {
    std::env::var("TMUX_TMPDIR").unwrap_or_else(|_| "/tmp".to_owned())
}

/// The owner's uid: the owner of the home folder.
fn uid() -> u32 {
    std::fs::metadata(crate::accounts::home()).map(|home| home.uid()).unwrap_or_default()
}

/// Starts a tmux server at `socket`, with the detached session `session` in `cwd`. Its folder may be gone (`/tmp` is
/// emptied at a reboot): it is made, the owner's alone, as tmux makes its own.
pub async fn start_server(socket: &str, session: &str, cwd: &str) -> Result<()> {
    if let Some(directory) = std::path::Path::new(socket).parent()
        && !directory.is_dir()
    {
        use std::os::unix::fs::PermissionsExt;
        std::fs::create_dir_all(directory)?;
        std::fs::set_permissions(directory, std::fs::Permissions::from_mode(0o700))?;
    }
    tmux(socket, &["new-session", "-d", "-s", session, "-c", cwd]).await?;
    Ok(())
}

/// A tmux command that answers in UTF-8 whatever the locale: without `-u` tmux writes `_` for a tab and for each letter
/// outside ASCII. A server it starts, and so each window in it, has a UTF-8 locale.
pub fn command(program: &std::path::Path) -> std::process::Command {
    let mut command = std::process::Command::new(program);
    command.arg("-u");
    if !names_utf8(|name| std::env::var(name).ok()) {
        command.env("LANG", UTF8_LOCALE);
    }
    command
}

/// Whether one of the variables a locale is read from names UTF-8.
fn names_utf8(value: impl Fn(&str) -> Option<String>) -> bool {
    ["LC_ALL", "LC_CTYPE", "LANG"].iter().filter_map(|name| value(name)).any(|value| {
        let value = value.to_ascii_lowercase();
        value.contains("utf-8") || value.contains("utf8")
    })
}

/// Gives the running server of `socket` a UTF-8 locale for its next windows when its own names none. One that names
/// UTF-8, whatever the language, is kept.
async fn give_locale(socket: &str) {
    // No answer is no server: the one started next gets it from `command`.
    let Ok(own) = tmux(socket, &["show-environment", "-g"]).await else { return };
    let value = |name: &str| own.lines().find_map(|line| line.strip_prefix(name)?.strip_prefix('=')).map(str::to_owned);
    if !names_utf8(value)
        && let Err(error) = tmux(socket, &["set-environment", "-g", "LANG", UTF8_LOCALE]).await
    {
        crate::log::log!("tmux: no locale given to {socket}: {error:#}");
    }
}

/// `line` in a file of its own, the owner's alone, and what is typed for the shell to read it from there: a shell with
/// no UTF-8 locale (its own files may set one) loses the letters outside ASCII typed at it, never those it reads.
fn from_file(line: &str) -> Result<String> {
    use std::io::Write;
    use std::os::unix::fs::{DirBuilderExt, OpenOptionsExt};
    let directory = crate::paths::config_dir().join("typed");
    std::fs::DirBuilder::new().recursive(true).mode(0o700).create(&directory)?;
    // What a daemon that ended left behind.
    for old in std::fs::read_dir(&directory)?.flatten() {
        let age = old.metadata().and_then(|meta| meta.modified()).ok().and_then(|at| at.elapsed().ok());
        if age.is_some_and(|age| age > TYPED_KEPT) {
            let _ = std::fs::remove_file(old.path());
        }
    }
    let file = directory.join(format!("{:016x}", rand::random::<u64>()));
    let mut open = std::fs::OpenOptions::new().write(true).create_new(true).mode(0o600).open(&file)?;
    writeln!(open, "{line}").with_context(|| format!("writing {}", file.display()))?;
    let typed = format!(". {}", crate::daemon::quoted(&file.display().to_string()));
    tokio::spawn(async move {
        tokio::time::sleep(TYPED_KEPT).await;
        let _ = tokio::fs::remove_file(&file).await;
    });
    Ok(typed)
}

async fn tmux(socket: &str, arguments: &[&str]) -> Result<String> {
    let tmux = crate::paths::program("tmux").context("tmux is not installed")?;
    run(&tmux, socket, arguments).await
}

/// tmux said nothing, so nothing is known: it took too long, or would not even start.
#[derive(Debug)]
struct NoAnswer(String);

impl std::fmt::Display for NoAnswer {
    fn fmt(&self, formatter: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        formatter.write_str(&self.0)
    }
}

impl std::error::Error for NoAnswer {}

async fn run(program: &std::path::Path, socket: &str, arguments: &[&str]) -> Result<String> {
    run_within(program, socket, arguments, TMUX_TIMEOUT).await
}

async fn run_within(program: &std::path::Path, socket: &str, arguments: &[&str], limit: Duration) -> Result<String> {
    let asked = arguments.first().unwrap_or(&"");
    let mut command = Command::from(command(program));
    command.arg("-S").arg(socket).args(arguments).env_remove("TMUX").kill_on_drop(true);
    let output = tokio::time::timeout(limit, command.output())
        .await
        .map_err(|_| NoAnswer(format!("tmux {asked} did not answer in {} s", limit.as_secs())))?
        .map_err(|error| NoAnswer(format!("tmux {asked} did not start: {error}")))?;
    if !output.status.success() {
        bail!("tmux {}: {}", arguments.first().unwrap_or(&""), String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(String::from_utf8_lossy(&output.stdout).into_owned())
}

#[cfg(test)]
mod tests {
    use super::*;

    const RULE: &str = "──────────────────────────────────────────────────────────────";

    #[test]
    fn a_captured_pane_keeps_its_colours_and_loses_its_padding() {
        assert_eq!(tidy("a\u{1b}[31mb\u{1b}[39m   \n  c  \n   \n\n"), "a\u{1b}[31mb\u{1b}[39m\n  c");
        // A line painted to its end stays painted to its end.
        assert_eq!(tidy("\u{1b}[48;5;236m> hi  \u{1b}[49m  \nx"), "\u{1b}[48;5;236m> hi  \u{1b}[49m\nx");
        assert_eq!(tidy("\u{1b}[38;2;48;7;44mab  \nx"), "\u{1b}[38;2;48;7;44mab\nx");
        assert_eq!(tidy("\u{1b}]8;id=1;https://a.b\u{1b}\\link\u{1b}]8;;\u{1b}\\ end"), "link end");
        assert_eq!(tidy("\u{e}lqk\u{f}l"), "┌─┐l");
    }

    #[test]
    fn typed_text_is_split_at_its_keys() {
        assert_eq!(parts("ls;\r"), [Part::Text("ls;\r")]);
        assert_eq!(parts("\u{1b}[A\u{1b}[Aab\u{1b}[5~\u{1b}"), [
            Part::Key("Up"),
            Part::Key("Up"),
            Part::Text("ab"),
            Part::Key("PPage"),
            Part::Text("\u{1b}"),
        ]);
    }

    #[tokio::test(start_paused = true)]
    async fn the_wheel_never_turns_sooner_than_a_program_takes_line_by_line() {
        let pane = |id: &str| Pane { socket: "/tmp/a-socket".into(), id: id.into() };
        let start = Instant::now();
        // Of one command or of two.
        let turns: Vec<_> = (0..3).map(|_| pane("%7").next_turn() - start).collect();
        assert_eq!(turns, [Duration::ZERO, TURNS_APART, TURNS_APART * 2]);
        assert_eq!(pane("%8").next_turn(), start);
        tokio::time::sleep(TURNS_APART * 4).await;
        assert_eq!(pane("%7").next_turn(), Instant::now());

        assert_eq!([1, -1, 5, -20, 21, -50].map(turns_of), [1, -1, 2, -2, 3, -3]);
    }

    #[test]
    fn the_wheel_is_turned_at_the_panes_middle() {
        assert_eq!(wheel(-2, true, 60, 40), "\u{1b}[<64;31;21M\u{1b}[<64;31;21M");
        assert_eq!(wheel(1, false, 60, 40), "\u{1b}[Ma?5");
    }

    // The screens below are Claude Code 2.1.326's, captured in tmux.
    fn screen(above: &str, input: &str, status: &str) -> String {
        format!("{above}\n{RULE}\n{input}\n{RULE}\n  ⚠ Transcript saving is off\n{status}\n")
    }

    #[test]
    fn a_turn_runs_while_the_status_line_says_esc_to_interrupt() {
        let working = screen("✳ Fermenting… (4s · ↓ 275 tokens · thought for 3s)", "❯ ", "  ⏵⏵ auto mode on (shift+tab to cycle) · esc to interrupt");
        assert_eq!(turn(&working), Turn::Running);
    }

    #[test]
    fn an_interrupted_session_waits_at_its_prompt() {
        let interrupted = screen(
            "❯ Use Bash to run: echo one\n  Ran 1 shell command\n  ⎿  Interrupted · What should Claude do instead?",
            "❯ ",
            "  ⏵⏵ auto mode on (shift+tab to cycle)",
        );
        assert_eq!(turn(&interrupted), Turn::Idle);
        // Esc before any answer gives the message back to the prompt box.
        let given_back = screen("✻ Cogitated for 2s", "❯ Write a 900-word essay about terminal multiplexers", "  ⏵⏵ auto mode on");
        assert_eq!(turn(&given_back), Turn::Idle);
    }

    #[test]
    fn the_spinner_counts_the_tokens_streamed_not_the_time() {
        let status = "  ⏵⏵ bypass permissions on (shift+tab to cycle) · esc to interrupt";
        let early = screen("✢ Gallivanting… (5m 46s · ↓ 4 tokens)\n  ⎿  Tip: Use /btw to ask a side question", "❯ ", status);
        let later = screen("✢ Gallivanting… (8m 7s · ↓ 4 tokens)\n  ⎿  Tip: Use /btw to ask a side question", "❯ ", status);
        assert_eq!(streamed(&early).as_deref(), Some("4"));
        assert_eq!(streamed(&early), streamed(&later));
        assert_eq!(streamed(&screen("✳ Fermenting… (4s · ↓ 1.2k tokens · thought for 3s)", "❯ ", status)).as_deref(), Some("1.2k"));
        assert_eq!(streamed(&screen("✻ Waiting for API response · will retry in 3m 16s · check your network", "❯ ", status)), None);
    }

    #[test]
    fn the_prompt_box_gives_its_text_but_not_its_placeholder() {
        // An essay interrupted before any answer: its message is back in the box.
        let given_back = screen("⏺ ok\n✻ Churned for 8s · done 11:46 PM", "❯ Write a 900-word essay on terminal multiplexers. Use no tools.", "  ⏵⏵ auto mode on");
        assert_eq!(prompt_text(&given_back).as_deref(), Some("Write a 900-word essay on terminal multiplexers. Use no tools."));
        let lines = screen("", "❯ line one\n  line two", "  ⏵⏵ auto mode on");
        assert_eq!(prompt_text(&lines).as_deref(), Some("line one\nline two"));
        let placeholder = screen("", "❯ Try \"create a util logging.py that…\"", "  ⏵⏵ auto mode on (shift+tab to cycle) · ← for agents");
        assert_eq!(prompt_text(&placeholder), None);
        assert_eq!(prompt_text(&screen("", "❯ ", "  ⏵⏵ auto mode on")), None);
        assert_eq!(prompt_text("me@mac ~ % "), None);
    }

    // Claude Code 2.1.330's prompt box as `capture-pane -e` gives it (workers 1333de53 and aac17426, 2026-11-21):
    // its suggestion of the next message, dimmed, which `worker_send` took for a draft it could not clear.
    fn styled(input: &str) -> String {
        let rule = format!("\u{1b}[38;5;244m{}\u{1b}[39m", "─".repeat(80));
        format!(
            "\u{1b}[38;5;246m⏺\u{1b}[39m \u{1b}[38;5;246mCompacted while idle\u{1b}[39m\n\n{rule}\n\u{1b}[39m❯\u{a0}{input}\n{rule}\n\
             \u{1b}[39m  \u{1b}[38;5;246mOpus 5.5 · context 0% · 7d 33%\u{1b}[39m\n  \u{1b}[38;5;220m⏵⏵ auto mode on\u{1b}[38;5;246m · \
             \u{1b}[38;5;44m1 shell\u{1b}[39m\n"
        )
    }

    #[test]
    fn a_suggestion_drawn_dimmed_is_no_text_in_the_prompt_box() {
        let suggested = styled("\u{1b}[2mRapportu bitir, linki göndər\u{1b}[0m");
        assert_eq!(turn(&typed(&suggested)), Turn::Idle);
        assert_eq!(prompt_text(&typed(&suggested)), None, "{:?}", typed(&suggested));
        // The plain capture cannot tell: it took the suggestion for text.
        let plain = suggested.replace("\u{1b}[2m", "").replace("\u{1b}[0m", "");
        assert_eq!(prompt_text(&typed(&plain)).as_deref(), Some("Rapportu bitir, linki göndər"));
        let other = styled("\u{1b}[2m1 və 3 razıdır, daemon-u da et\u{1b}[0m");
        assert_eq!(prompt_text(&typed(&other)), None);
    }

    #[test]
    fn typed_text_stays_and_a_dimmed_rest_after_it_goes() {
        assert_eq!(prompt_text(&typed(&styled("Fix the tests"))).as_deref(), Some("Fix the tests"));
        assert_eq!(prompt_text(&typed(&styled("Fix\u{1b}[2m the tests\u{1b}[22m"))).as_deref(), Some("Fix"));
        // A colour's own arguments set no faint: `38;2;2;2;2` is a colour, `38;5;2` too.
        assert_eq!(prompt_text(&typed(&styled("\u{1b}[38;2;2;2;2mred\u{1b}[39m"))).as_deref(), Some("red"));
        assert_eq!(prompt_text(&typed(&styled("\u{1b}[38;5;2mgreen\u{1b}[0m"))).as_deref(), Some("green"));
        // A hyperlink's sequence is no text.
        let link = "\u{1b}]8;;https://example.com\u{1b}\\see\u{1b}]8;;\u{1b}\\ this";
        assert_eq!(prompt_text(&typed(&styled(link))).as_deref(), Some("see this"));
        // tmux carries a style over to the next line until it changes.
        assert_eq!(typed("\u{1b}[1;2mfaint\u{1b}[0m plain \u{1b}[2mfaint\n\u{1b}(Bstill\u{1b}[22m normal"), " plain \n normal");
    }

    // Claude Code 2.1.347 attached to a session in the background, 100 and 28 columns wide, and its list of agents.
    #[test]
    fn a_window_says_whose_conversation_it_shows() {
        let wide = "⏺ ready\n──────────────────────────────────────────────────────────────────────────────────── otto bg probe ─\n❯ \n\
                    ────────────────────────────────────────────────────────────────────────────────────────────────────\n\
                    \x20 Haiku 5.5 · context 11%\n  ⏵⏵ auto mode on (shift+tab to cycle)\n";
        assert_eq!(shows(wide), Shows::Session(Some("otto bg probe".into())));
        assert_eq!(turn(wide), Turn::Idle);
        let narrow = "  2:30 PM\n──────────── otto bg probe ─\n❯ \n────────────────────────────\n  ⏵⏵ auto mode on · ← for\n";
        assert_eq!(shows(narrow), Shows::Session(Some("otto bg probe".into())));
        assert_eq!(turn(narrow), Turn::Idle, "the name leaves the rule too short for one");
        assert_eq!(shows(&screen("⏺ ok", "❯ ", "  ⏵⏵ auto mode on")), Shows::Session(None));
        let agents = "  Completed\n❯ ✻ otto bg probe     replied with the requested single word: typed     4s\n\
                      ────────────────────────────────────────────────────────────────\n❯ describe a task for a new session\n\
                      ────────────────────────────────────────────────────────────────\n\
                      \x20 enter to return · space to reply · ctrl+x to remove · ? for shortcuts\n";
        assert_eq!(shows(agents), Shows::Agents);
        assert_eq!(turn(agents), Turn::Unknown, "words typed there would start a new session");
        assert_eq!(shows("me@mac ~ % "), Shows::Unknown);
    }

    #[tokio::test]
    async fn a_tmux_that_does_not_answer_says_nothing_of_the_pane() {
        use std::os::unix::fs::PermissionsExt;
        let work = std::env::temp_dir().join(format!("otto-slow-tmux-{}", std::process::id()));
        std::fs::create_dir_all(&work).unwrap();
        let fake = |name: &str, script: &str| {
            let path = work.join(name);
            std::fs::write(&path, format!("#!/bin/sh\n{script}\n")).unwrap();
            std::fs::set_permissions(&path, std::fs::Permissions::from_mode(0o755)).unwrap();
            path
        };
        let asked = async |program: &std::path::Path, limit| run_within(program, "/nowhere", &["display-message"], limit).await.unwrap_err();
        let slow = asked(&fake("slow", "exec sleep 5"), Duration::from_millis(100)).await;
        assert!(slow.is::<NoAnswer>(), "{slow:#}");
        assert!(asked(&work.join("none"), Duration::from_secs(5)).await.is::<NoAnswer>());
        let refused = asked(&fake("refuses", "echo \"can't find pane: %9\" >&2; exit 1"), Duration::from_secs(5)).await;
        assert!(!refused.is::<NoAnswer>(), "tmux itself says the pane is gone");
        let _ = std::fs::remove_dir_all(&work);
    }

    #[tokio::test]
    async fn a_line_waits_for_the_prompt_that_runs_a_program_first() {
        if std::process::Command::new("tmux").arg("-V").output().is_err() {
            return;
        }
        let directory = std::env::temp_dir().join(format!("otto-prompt-{}", std::process::id()));
        std::fs::create_dir_all(&directory).unwrap();
        let socket = directory.join("t.sock").to_string_lossy().into_owned();
        let tmux = |arguments: &[&str]| std::process::Command::new("tmux").arg("-S").arg(&socket).args(arguments).output().unwrap();
        let ran = directory.join("ran");
        // A shell whose prompt is held up by a program, as zsh's is by `git`.
        let id = tmux(&["-f", "/dev/null", "new-session", "-d", "-P", "-F", "#{pane_id}", "/bin/sh -c 'sleep 1; exec /bin/sh'"]);
        let pane = Pane { socket: socket.clone(), id: String::from_utf8_lossy(&id.stdout).trim().to_owned() };
        for _ in 0..50 {
            if pane.program().await.as_deref() == Some("sleep") {
                break;
            }
            tokio::time::sleep(Duration::from_millis(20)).await;
        }
        assert!(pane.run_at_shell(&format!("echo done > '{}'", ran.display())).await.unwrap());
        for _ in 0..50 {
            if ran.exists() {
                break;
            }
            tokio::time::sleep(Duration::from_millis(100)).await;
        }
        let has_run = ran.exists();
        tmux(&["kill-server"]);
        let _ = std::fs::remove_dir_all(&directory);
        assert!(has_run);
    }

    /// A tmux server of a test's own, started with nothing of the environment but `env`; `None` without tmux.
    fn server(name: &str, env: &[(&str, &str)], shell: &str) -> Option<(std::path::PathBuf, String)> {
        let tmux = crate::paths::program("tmux")?;
        let directory = std::env::temp_dir().join(format!("otto-{name}-{}", std::process::id()));
        std::fs::create_dir_all(&directory).unwrap();
        let socket = directory.join("s").display().to_string();
        let mut start = std::process::Command::new(tmux);
        start.env_clear().env("PATH", std::env::var("PATH").unwrap()).env("HOME", &directory).envs(env.iter().copied());
        let output = start.args(["-S", &socket, "-f", "/dev/null", "new-session", "-d", "-s", "work", shell]).output().unwrap();
        assert!(output.status.success(), "{output:?}");
        Some((directory, socket))
    }

    async fn end(directory: &std::path::Path, socket: &str) {
        let _ = tmux(socket, &["kill-server"]).await;
        let _ = std::fs::remove_dir_all(directory);
    }

    #[tokio::test]
    async fn tmux_answers_in_utf_8_and_its_windows_get_the_locale_where_none_is_set() {
        let Some((directory, socket)) = server("locale", &[], "/bin/sh") else { return };
        let program = crate::paths::program("tmux").unwrap();
        let mut asked = command(&program);
        asked.env_remove("LC_ALL").env_remove("LC_CTYPE").env_remove("LANG");
        let said = asked.args(["-S", &socket, "display-message", "-p", "a\tə"]).output().unwrap();
        assert_eq!(String::from_utf8_lossy(&said.stdout), "a\tə\n");
        give_locale(&socket).await;
        let own = tmux(&socket, &["show-environment", "-g", "LANG"]).await.unwrap();
        assert_eq!(own.trim(), format!("LANG={UTF8_LOCALE}"));
        end(&directory, &socket).await;

        let (directory, socket) = server("own-locale", &[("LC_CTYPE", "az_AZ.UTF-8")], "/bin/sh").unwrap();
        give_locale(&socket).await;
        assert!(tmux(&socket, &["show-environment", "-g", "LANG"]).await.is_err(), "the owner's own is kept");
        end(&directory, &socket).await;
    }

    #[tokio::test]
    async fn a_line_reaches_a_shell_with_no_utf_8_locale_whole() {
        for shell in ["zsh -f", "bash --norc --noprofile"] {
            if crate::paths::program(shell.split(' ').next().unwrap()).is_none() {
                continue;
            }
            let Some((directory, socket)) = server(&format!("letters-{}", &shell[..3]), &[("LC_ALL", "C")], shell) else { return };
            let id = tmux(&socket, &["list-panes", "-a", "-F", "#{pane_id}"]).await.unwrap().trim().to_owned();
            let pane = Pane { socket: socket.clone(), id };
            let out = directory.join("out");
            let text = format!("«personal» ə ş ğ ı — it's\nthe second line {}", "ö".repeat(400));
            let line = format!("printf %s {} > {}", crate::daemon::quoted(&text), crate::daemon::quoted(&out.display().to_string()));
            assert!(pane.run_at_shell(&line).await.unwrap());
            for _ in 0..50 {
                if std::fs::metadata(&out).is_ok_and(|out| out.len() > 0) {
                    break;
                }
                tokio::time::sleep(Duration::from_millis(100)).await;
            }
            let read = std::fs::read_to_string(&out).unwrap_or_default();
            end(&directory, &socket).await;
            assert_eq!(read, text, "{shell}");
        }
    }

    #[test]
    fn a_menu_is_no_prompt() {
        let mcp = format!(
            "❯ claude\n{RULE}\n  New MCP server found in this project: dummy\n  MCP servers may execute code.\n    Use this MCP server\n    \
             Use this and all future MCP servers in this project\n  ❯ Continue without using this MCP server\n  Enter to confirm · Esc to cancel\n"
        );
        assert_eq!(turn(&mcp), Turn::Unknown);
        let trust = format!(
            "{RULE}\n Accessing workspace:\n /Users/me/repo\n ❯ No, exit\n   Yes, I trust this folder\n Enter to confirm · Esc to cancel\n"
        );
        assert_eq!(turn(&trust), Turn::Unknown);
        assert_eq!(turn("me@mac ~ % "), Turn::Unknown);
    }

    #[test]
    fn a_rule_in_the_conversation_is_not_the_prompt_box() {
        let permission = format!("{RULE}\n Bash command\n   rm -rf build\n Do you want to proceed?\n ❯ 1. Yes\n   2. No\n{RULE}\n Esc to cancel\n");
        assert_eq!(turn(&permission), Turn::Unknown);
    }

    #[test]
    fn the_server_of_a_socket_is_the_tmux_launchd_holds_that_names_it() {
        let listed = "\
  1086     1   501 /opt/homebrew/bin/tmux -S /tmp/tmux-501/default new-session -d -s Otto workers -c /Users/o/work
  2001  1999   501 tmux -S /tmp/tmux-501/default attach
  2002     1   501 tmux -L work new -s mine
  2003     1   502 tmux new -s theirs
  2004     1   501 tmux -f /dev/null -S /var/run/own.sock new-session -d
  2005     1   501 /bin/zsh -S /tmp/tmux-501/default
";
        let server = |socket: &str| server_in(listed, socket, 501, "/tmp");
        assert_eq!(server("/private/tmp/tmux-501/default"), Some(1086), "however /tmp is spelled");
        assert_eq!(server("/tmp/tmux-501/work"), Some(2002), "a label in the user's folder");
        assert_eq!(server("/var/run/own.sock"), Some(2004), "a socket past a flag's argument");
        assert_eq!(server("/tmp/tmux-502/default"), None, "another user's");
        assert_eq!(server("/tmp/tmux-501/gone"), None);
        assert_eq!(served(&["new", "-s", "x"], 7, "/t"), "/t/tmux-7/default");
        assert_eq!(served(&["-S/a/b", "new"], 7, "/t"), "/a/b");
    }

    /// A tmux server of its own whose socket's folder is deleted under it, as `/tmp/tmux-501` was on 2026-11-27.
    #[tokio::test]
    async fn a_socket_deleted_under_its_server_is_made_again_and_its_panes_never_look_gone() {
        if std::process::Command::new("tmux").arg("-V").output().is_err() {
            return;
        }
        let directory = std::env::temp_dir().join(format!("otto-socket-{}", std::process::id()));
        let folder = directory.join("tmux-folder");
        std::fs::create_dir_all(&folder).unwrap();
        let socket = folder.join("default").to_string_lossy().into_owned();
        let tmux = |arguments: &[&str]| std::process::Command::new("tmux").arg("-S").arg(&socket).args(arguments).output().unwrap();
        let id = tmux(&["-f", "/dev/null", "new-session", "-d", "-P", "-F", "#{pane_id}", "cat"]);
        let pane = Pane { socket: socket.clone(), id: String::from_utf8_lossy(&id.stdout).trim().to_owned() };
        let mut running = None;
        for _ in 0..50 {
            running = pane.clone().running().await;
            if running.is_some() {
                break;
            }
            tokio::time::sleep(Duration::from_millis(100)).await;
        }
        let running = running.expect("cat in its pane");
        std::fs::remove_dir_all(&folder).unwrap();
        assert!(running.is_running().await, "its server still runs: the pane is not over");
        assert_eq!(restore_socket(&socket).await, Socket::Here);
        assert!(std::path::Path::new(&socket).exists());
        assert_eq!(running.pane.program().await.as_deref(), Some("cat"), "reached again");
        tmux(&["kill-server"]);
        for _ in 0..50 {
            if server_of(&socket).await.is_none() {
                break;
            }
            tokio::time::sleep(Duration::from_millis(100)).await;
        }
        std::fs::remove_dir_all(&folder).unwrap();
        assert_eq!(restore_socket(&socket).await, Socket::NoServer, "with the server gone, so are its panes");
        assert!(!running.is_running().await);
        let _ = std::fs::remove_dir_all(&directory);
    }
}
