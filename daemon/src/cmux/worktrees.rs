//! `otto dashboard worktrees`: the Dock's second tab, beside the Load screen — what can be cleaned on this Mac. Each
//! linked worktree of the hubs' repos (Claude Code's own under `.claude/worktrees` too): its state, branch, last commit
//! and size; then the checkouts' build output, which the next build makes again. A worktree with nothing uncommitted
//! and no agent in it can go — its branch deleted when merged, kept otherwise — and one whose folder is gone is pruned.
//! ↑ ↓ choose a row, `c` cleans it as `otto here clean` does (what it does shown first, and asked), `r` reads all
//! again, sizes too.
//!
//! The Load screen opens it in its Dock once (`layout.rs`). Every workspace's Dock may hold one; they share one
//! reading, `~/.config/otto/cmux/worktrees.json`: whichever holds its lock reads git again each minute, and the sizes
//! (`du`) each ten.

use super::{dir, hold, log};
use anyhow::Result;
use crossterm::event::{Event, EventStream, KeyCode, KeyEvent, KeyEventKind, KeyModifiers};
use futures_util::StreamExt;
use serde::{Deserialize, Serialize};
use std::collections::HashSet;
use std::io::Write;
use std::path::{Path, PathBuf};
use std::time::Duration;

const RESET: &str = "\x1b[0m";
const BOLD: &str = "\x1b[1m";
const DIM: &str = "\x1b[2m";
const REVERSE: &str = "\x1b[7m";
const ORANGE: &str = "\x1b[38;2;255;159;10m";
const BLUE: &str = "\x1b[38;2;76;141;255m";
const GREEN: &str = "\x1b[38;2;48;209;88m";
const GREY: &str = "\x1b[38;2;142;142;147m";

/// git is read again this often.
const READ_EVERY: i64 = 60 * 1000;
/// The sizes — `du` over every worktree and build folder — this often.
const SIZE_EVERY: i64 = 10 * 60 * 1000;
/// The screen looks at the shared reading, and redraws for the clock, this often.
const TICK: Duration = Duration::from_secs(2);
/// A checkout's build output under this is not worth a line.
const BUILD_LEAST_KB: u64 = 100 * 1024;
/// The tab's title.
pub(super) const TITLE: &str = "Worktrees";

/// What was read, shared by every Worktrees tab.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct Reading {
    read_at: i64,
    sized_at: i64,
    /// The daemon answered: the agents in each worktree are counted.
    agents_known: bool,
    trees: Vec<Tree>,
    builds: Vec<Build>,
}

/// A linked worktree.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct Tree {
    /// The hub's name for its repo: `Otto · mac`.
    repo: String,
    checkout: PathBuf,
    path: PathBuf,
    branch: Option<String>,
    /// Its folder is gone: git keeps a record of it that `git worktree prune` takes away.
    gone: bool,
    /// `git worktree lock`ed: git refuses to remove it.
    locked: bool,
    uncommitted: usize,
    /// Commits it has that the checkout's branch lacks.
    ahead: u64,
    /// The Claude sessions working in it.
    agents: usize,
    /// Its last commit, in ms.
    committed_at: Option<i64>,
    size_kb: Option<u64>,
}

/// A checkout's build output.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct Build {
    repo: String,
    checkout: PathBuf,
    size_kb: u64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum State {
    /// Its folder is gone.
    Gone,
    /// Merged, nothing uncommitted, no agent: removed, its branch with it.
    Merged,
    /// Nothing uncommitted, no agent, commits the checkout lacks: removed, its branch kept.
    Unmerged,
    Locked,
    Agent,
    Uncommitted,
}

impl Tree {
    fn state(&self) -> State {
        if self.gone {
            State::Gone
        } else if self.agents > 0 {
            State::Agent
        } else if self.locked {
            State::Locked
        } else if self.uncommitted > 0 {
            State::Uncommitted
        } else if self.ahead > 0 {
            State::Unmerged
        } else {
            State::Merged
        }
    }

    fn can_go(&self) -> bool {
        matches!(self.state(), State::Gone | State::Merged | State::Unmerged)
    }

    fn name(&self) -> String {
        self.path.file_name().map_or_else(|| self.path.display().to_string(), |name| name.to_string_lossy().into_owned())
    }
}

/// A row the owner can choose: a worktree or a checkout's build output, by its folder.
#[derive(Debug, Clone, PartialEq, Eq)]
enum Row {
    Tree(PathBuf),
    Build(PathBuf),
}

fn rows(reading: &Reading) -> Vec<Row> {
    let trees = sorted(reading).into_iter().map(|tree| Row::Tree(tree.path.clone()));
    trees.chain(reading.builds.iter().map(|build| Row::Build(build.checkout.clone()))).collect()
}

/// The worktrees as the screen lists them: by repo, then by folder.
fn sorted(reading: &Reading) -> Vec<&Tree> {
    let mut trees: Vec<&Tree> = reading.trees.iter().collect();
    trees.sort_by(|one, other| (one.repo.to_lowercase(), &one.path).cmp(&(other.repo.to_lowercase(), &other.path)));
    trees
}

fn reading_file() -> PathBuf {
    dir().join("worktrees.json")
}

/// The lock a Worktrees tab holds while it runs, by its workspace: the Load screen opens one where none runs.
pub(super) fn lock_of(workspace: &str) -> PathBuf {
    dir().join("worktrees").join(format!("{workspace}.lock"))
}

fn load() -> Reading {
    std::fs::read(reading_file()).ok().and_then(|bytes| serde_json::from_slice(&bytes).ok()).unwrap_or_default()
}

pub async fn run() -> Result<()> {
    let _held = super::own_workspace().and_then(|workspace| hold(&lock_of(&workspace)));
    let mut out = std::io::stdout();
    let _ = write!(out, "\x1b]2;{TITLE}\x07\x1b[?25l");
    let _ = out.flush();
    crossterm::terminal::enable_raw_mode()?;
    let result = screen().await;
    let _ = crossterm::terminal::disable_raw_mode();
    let _ = write!(out, "\x1b[?25h");
    let _ = out.flush();
    result
}

async fn screen() -> Result<()> {
    let mut reading = load();
    let mut chosen: Option<Row> = None;
    let mut events = EventStream::new();
    let mut tick = tokio::time::interval(TICK);
    let mut scan: Option<tokio::task::JoinHandle<()>> = None;
    let mut force = false;
    loop {
        tokio::select! {
            _ = tick.tick() => {}
            event = events.next() => {
                let Some(Ok(event)) = event else { return Ok(()) };
                let Event::Key(KeyEvent { code, modifiers, kind: KeyEventKind::Press, .. }) = event else {
                    draw(&reading, chosen.as_ref(), scan.is_some());
                    continue;
                };
                let all = rows(&reading);
                let at = chosen.as_ref().and_then(|row| all.iter().position(|held| held == row)).unwrap_or(0);
                match code {
                    KeyCode::Char('c') if modifiers.contains(KeyModifiers::CONTROL) => return Ok(()),
                    KeyCode::Char('q') => return Ok(()),
                    KeyCode::Up | KeyCode::Char('k') => chosen = all.get(at.saturating_sub(1)).cloned(),
                    KeyCode::Down | KeyCode::Char('j') => chosen = all.get((at + 1).min(all.len().saturating_sub(1))).cloned(),
                    KeyCode::Char('r') => force = true,
                    KeyCode::Char('c') | KeyCode::Enter => {
                        if let Some(row) = all.get(at) {
                            // Its own reader would take the owner's answer to the question: it goes for the while.
                            drop(events);
                            tokio::time::sleep(Duration::from_millis(50)).await;
                            clean(row, &reading).await;
                            events = EventStream::new();
                            force = true;
                        }
                    }
                    _ => {}
                }
            }
        }
        if scan.as_ref().is_some_and(tokio::task::JoinHandle::is_finished) {
            scan = None;
        }
        let shared = load();
        if shared != reading {
            reading = shared;
        }
        let now = crate::log::now_ms();
        if scan.is_none() && (force || now - reading.read_at >= READ_EVERY) {
            scan = Some(tokio::spawn(read_again(force)));
            force = false;
        }
        draw(&reading, chosen.as_ref(), scan.is_some());
    }
}

/// Reads git again — the sizes too when `sizing` or due — unless another tab does now; the reading kept for all.
async fn read_again(sizing: bool) {
    let Some(_reading) = hold(&dir().join("worktrees.scan.lock")) else { return };
    let previous = load();
    let now = crate::log::now_ms();
    if !sizing && now - previous.read_at < READ_EVERY {
        return;
    }
    let working = crate::here::working_folders().await;
    let agents_known = working.is_ok();
    let working: Vec<PathBuf> = working.unwrap_or_default().iter().map(|folder| real(folder)).collect();
    let checkouts = checkouts();
    // git first, which is quick, and the sizes after it: `du` over every build may take a minute.
    let sizing = sizing || now - previous.sized_at >= SIZE_EVERY;
    let mut steps = vec![false];
    if sizing {
        steps.push(true);
    }
    let mut last = previous;
    for sized in steps {
        let (checkouts, working, previous) = (checkouts.clone(), working.clone(), last.clone());
        let scanned = tokio::task::spawn_blocking(move || scan(&checkouts, &working, agents_known, &previous, sized, crate::log::now_ms())).await;
        match scanned {
            Ok(reading) => {
                let bytes = serde_json::to_vec(&reading).unwrap_or_default();
                if let Err(error) = crate::paths::write_atomic(&reading_file(), &bytes) {
                    log(&format!("worktrees: {error}"));
                }
                last = reading;
            }
            Err(error) => return log(&format!("worktrees: reading them failed: {error}")),
        }
    }
}

/// The hubs' checkouts, by the hub's name for each: every repo a hub offers, or the repos right under a hub's folder
/// that is none.
fn checkouts() -> Vec<(String, PathBuf)> {
    let kept = crate::paths::config_dir().join("hubs.json");
    let mut seen = HashSet::new();
    let mut found = Vec::new();
    for offered in crate::project::repos(&crate::paths::vault(), &kept) {
        let folders: Vec<(String, PathBuf)> = if offered.folder.join(".git").is_dir() {
            vec![(offered.name.clone(), offered.folder.clone())]
        } else {
            let mut below: Vec<PathBuf> = std::fs::read_dir(&offered.folder)
                .into_iter()
                .flatten()
                .flatten()
                .map(|entry| entry.path())
                .filter(|folder| folder.join(".git").is_dir())
                .collect();
            below.sort();
            below.into_iter().map(|folder| (format!("{} · {}", offered.name, file_name(&folder)), folder)).collect()
        };
        for (name, folder) in folders {
            let folder = real(&folder);
            if seen.insert(folder.clone()) {
                found.push((name, folder));
            }
        }
    }
    found
}

/// Every linked worktree of `checkouts`, and with `sizing` their build output; sizes not read now are `previous`'s.
fn scan(checkouts: &[(String, PathBuf)], working: &[PathBuf], agents_known: bool, previous: &Reading, sizing: bool, now: i64) -> Reading {
    let mut trees = Vec::new();
    for (repo, checkout) in checkouts {
        let Ok(porcelain) = crate::worktree::git(checkout, &["worktree", "list", "--porcelain"]) else { continue };
        for listed in linked(&porcelain) {
            let path = real(&listed.path);
            let gone = listed.prunable || !path.is_dir();
            let ahead = match (&listed.branch, &listed.head) {
                _ if gone => 0,
                (Some(branch), _) => crate::here::commits_lacked(checkout, &format!("refs/heads/{branch}")),
                (None, Some(head)) => crate::here::commits_lacked(checkout, head),
                (None, None) => 0,
            };
            let committed_at = (!gone)
                .then(|| crate::worktree::git(&path, &["log", "-1", "--format=%ct"]).ok())
                .flatten()
                .and_then(|seconds| seconds.trim().parse::<i64>().ok())
                .map(|seconds| seconds * 1000);
            let size_kb = if gone {
                None
            } else if sizing {
                Some(crate::here::size_kb(&path))
            } else {
                previous.trees.iter().find(|tree| tree.path == path).and_then(|tree| tree.size_kb)
            };
            trees.push(Tree {
                repo: repo.clone(),
                checkout: checkout.clone(),
                uncommitted: if gone { 0 } else { crate::here::uncommitted(&path).map_or(0, |files| files.len()) },
                agents: working.iter().filter(|folder| folder.starts_with(&path)).count(),
                branch: listed.branch,
                gone,
                locked: listed.locked,
                ahead,
                committed_at,
                size_kb,
                path,
            });
        }
    }
    let builds = if sizing {
        checkouts
            .iter()
            .map(|(repo, checkout)| Build { repo: repo.clone(), checkout: checkout.clone(), size_kb: crate::here::build_output_kb(checkout) })
            .filter(|build| build.size_kb >= BUILD_LEAST_KB)
            .collect()
    } else {
        previous.builds.clone()
    };
    Reading { read_at: now, sized_at: if sizing { now } else { previous.sized_at }, agents_known, trees, builds }
}

/// A worktree as `git worktree list --porcelain` names it.
#[derive(Debug, Default, PartialEq)]
struct Listed {
    path: PathBuf,
    head: Option<String>,
    branch: Option<String>,
    locked: bool,
    prunable: bool,
}

/// The linked worktrees `git worktree list --porcelain` printed: all but the first, the checkout itself.
fn linked(porcelain: &str) -> Vec<Listed> {
    let mut all = Vec::new();
    for block in porcelain.split("\n\n").filter(|block| !block.trim().is_empty()) {
        let mut listed = Listed::default();
        let mut bare = false;
        for line in block.lines() {
            let (field, value) = line.split_once(' ').unwrap_or((line, ""));
            match field {
                "worktree" => listed.path = PathBuf::from(value),
                "HEAD" => listed.head = Some(value.to_owned()),
                "branch" => listed.branch = Some(value.strip_prefix("refs/heads/").unwrap_or(value).to_owned()),
                "locked" => listed.locked = true,
                "prunable" => listed.prunable = true,
                "bare" => bare = true,
                _ => {}
            }
        }
        if !bare {
            all.push(listed);
        }
    }
    all.into_iter().skip(1).collect()
}

/// Cleans `row` in this terminal, as `otto here clean` does there; back to the screen on Enter.
async fn clean(row: &Row, reading: &Reading) {
    let _ = crossterm::terminal::disable_raw_mode();
    print!("\x1b[H\x1b[2J\x1b[?25h");
    let _ = std::io::stdout().flush();
    let gone = reading.trees.iter().find(|tree| Row::Tree(tree.path.clone()) == *row && tree.gone);
    let done = match (row, gone) {
        (_, Some(tree)) => {
            println!("{BOLD}{}{RESET}\n  its folder is gone: git forgets it (`git worktree prune`)", shown(&tree.path));
            crate::worktree::git(&tree.checkout, &["worktree", "prune"]).map(|_| println!("Pruned."))
        }
        (Row::Tree(folder) | Row::Build(folder), None) => match std::env::current_exe() {
            Ok(otto) => {
                let folder = folder.clone();
                tokio::task::spawn_blocking(move || std::process::Command::new(otto).args(["here", "clean"]).current_dir(folder).status())
                    .await
                    .map_or(Ok(()), |status| status.map(drop).map_err(anyhow::Error::from))
            }
            Err(error) => Err(error.into()),
        },
    };
    if let Err(error) = done {
        println!("{error:#}");
    }
    print!("\n{DIM}Enter: back to the worktrees{RESET}");
    let _ = std::io::stdout().flush();
    let _ = tokio::task::spawn_blocking(|| std::io::stdin().read_line(&mut String::new())).await;
    print!("\x1b[?25l");
    let _ = crossterm::terminal::enable_raw_mode();
}

fn draw(reading: &Reading, chosen: Option<&Row>, reading_now: bool) {
    let (width, height) = crossterm::terminal::size().map_or((44, 40), |(columns, lines)| (usize::from(columns), usize::from(lines)));
    let (lines, at) = frame(reading, chosen, reading_now, width, crate::log::now_ms());
    // What does not fit scrolls, the chosen row kept in sight.
    let start = at.map_or(0, |at| (at + 3).saturating_sub(height.saturating_sub(1)));
    let shown: Vec<&str> = lines.iter().skip(start).take(height.saturating_sub(1)).map(String::as_str).collect();
    let mut out = std::io::stdout();
    let _ = write!(out, "\x1b[H\x1b[2J{}", shown.join("\r\n"));
    let _ = out.flush();
}

/// The screen's lines, and the line of the chosen row.
fn frame(reading: &Reading, chosen: Option<&Row>, reading_now: bool, width: usize, now: i64) -> (Vec<String>, Option<usize>) {
    let all = rows(reading);
    let chosen = chosen.and_then(|row| all.iter().position(|held| held == row)).unwrap_or(0);
    let mut out = Vec::new();
    let mut at = None;
    let read = if reading_now {
        "reading…".to_owned()
    } else if reading.read_at == 0 {
        String::new()
    } else {
        format!("read {}", when(reading.read_at, now))
    };
    out.push(format!("{BOLD}{TITLE}{RESET}  {DIM}{read}{RESET}"));
    let free: Vec<&Tree> = reading.trees.iter().filter(|tree| tree.can_go()).collect();
    let builds: u64 = reading.builds.iter().map(|build| build.size_kb).sum();
    out.push(match (reading.trees.len(), free.len()) {
        (0, _) if reading.read_at == 0 => format!("{DIM}Reading the hubs' repos…{RESET}"),
        (0, _) => format!("{DIM}No worktree open{RESET}"),
        (count, 0) => format!("{count} open, none can go"),
        (count, can) => {
            let size: u64 = free.iter().filter_map(|tree| tree.size_kb).sum();
            let size = if size > 0 { format!(" · {}", crate::here::gigabytes(size)) } else { String::new() };
            format!("{count} open · {GREEN}{can} can go{RESET}{size}")
        }
    });
    if !reading.agents_known && reading.read_at > 0 {
        out.push(format!("{ORANGE}The daemon does not answer: agents not counted{RESET}"));
    }
    let mut index = 0;
    let mut repo = None;
    for tree in sorted(reading) {
        if repo != Some(&tree.repo) {
            out.push(String::new());
            out.push(format!("{BOLD}{}{RESET}", cut(&tree.repo, width)));
            repo = Some(&tree.repo);
        }
        if index == chosen {
            at = Some(out.len());
        }
        out.push(row_line(&tree.name(), tree.size_kb, index == chosen, width));
        let (dot, state) = match tree.state() {
            State::Gone => (GREY, "folder gone: prune".to_owned()),
            State::Merged => (GREEN, "can go: merged".to_owned()),
            State::Unmerged => (GREEN, format!("can go · branch kept ({} unmerged)", tree.ahead)),
            State::Locked => (GREY, "locked".to_owned()),
            State::Agent if tree.agents == 1 => (BLUE, "an agent works here".to_owned()),
            State::Agent => (BLUE, format!("{} agents work here", tree.agents)),
            State::Uncommitted => (ORANGE, format!("{} uncommitted", tree.uncommitted)),
        };
        let mut parts = vec![state];
        if let Some(branch) = tree.branch.as_ref().filter(|branch| branch.replace('/', "-") != tree.name()) {
            parts.push(branch.clone());
        } else if tree.branch.is_none() && !tree.gone {
            parts.push("no branch".to_owned());
        }
        if let Some(committed_at) = tree.committed_at {
            parts.push(when(committed_at, now));
        }
        out.push(format!("  {dot}●{RESET} {DIM}{}{RESET}", cut(&parts.join(" · "), width.saturating_sub(5))));
        index += 1;
    }
    if !reading.builds.is_empty() {
        out.push(String::new());
        out.push(format!("{BOLD}Build output{RESET} {DIM}{}, made again by a build{RESET}", crate::here::gigabytes(builds)));
        for build in &reading.builds {
            if index == chosen {
                at = Some(out.len());
            }
            out.push(row_line(&build.repo, Some(build.size_kb), index == chosen, width));
            index += 1;
        }
    }
    out.push(String::new());
    let keys = if all.is_empty() { "r read again" } else { "↑↓ choose · c clean · r read again" };
    out.push(format!("{DIM}{keys}{RESET}"));
    (out, at)
}

/// `› name        1.2 GB`, the chosen one marked.
fn row_line(name: &str, size_kb: Option<u64>, chosen: bool, width: usize) -> String {
    let size = size_kb.map(crate::here::gigabytes).unwrap_or_default();
    let room = width.saturating_sub(size.chars().count() + 4).max(4);
    let name = cut(name, room);
    let gap = " ".repeat(room.saturating_sub(name.chars().count()) + 1);
    if chosen { format!("{REVERSE}› {name}{gap}{size} {RESET}") } else { format!("  {name}{gap}{size}") }
}

fn cut(text: &str, most: usize) -> String {
    let most = most.max(2);
    if text.chars().count() <= most { text.to_owned() } else { format!("{}…", text.chars().take(most - 1).collect::<String>()) }
}

/// A time as the screen says it: `14:05` today, `Mon` this week, `02 Dec` further.
fn when(millis: i64, now: i64) -> String {
    let local = |at: i64| chrono::DateTime::from_timestamp_millis(at).map(|at| at.with_timezone(&chrono::Local));
    let (Some(at), Some(today)) = (local(millis), local(now)) else { return String::new() };
    let format = if at.date_naive() == today.date_naive() {
        "%H:%M"
    } else if (now - millis).abs() > 6 * 24 * 60 * 60 * 1000 {
        "%d %b"
    } else {
        "%a %H:%M"
    };
    at.format(format).to_string()
}

fn file_name(path: &Path) -> String {
    path.file_name().map(|name| name.to_string_lossy().into_owned()).unwrap_or_default()
}

fn real(path: &Path) -> PathBuf {
    std::fs::canonicalize(path).unwrap_or_else(|_| path.to_path_buf())
}

fn shown(path: &Path) -> String {
    crate::daemon::home_relative(&path.display().to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn run(folder: &Path, args: &[&str]) {
        let status = std::process::Command::new("git").arg("-C").arg(folder).args(args).status().unwrap();
        assert!(status.success(), "git {args:?}");
    }

    fn commit(folder: &Path, file: &str) {
        std::fs::write(folder.join(file), file).unwrap();
        run(folder, &["add", "."]);
        run(folder, &["-c", "user.name=t", "-c", "user.email=t@t", "commit", "-q", "-m", file]);
    }

    #[test]
    fn the_checkout_itself_and_a_bare_repo_are_not_listed() {
        let porcelain = "worktree /w/app\nHEAD aaa\nbranch refs/heads/main\n\n\
                         worktree /w/app.worktrees/feat\nHEAD bbb\nbranch refs/heads/feat/x\nlocked agent at work\n\n\
                         worktree /w/app.worktrees/old\nHEAD ccc\ndetached\nprunable gitdir file points to non-existent location\n\n";
        let listed = linked(porcelain);
        assert_eq!(listed.len(), 2);
        assert_eq!(listed[0], Listed {
            path: "/w/app.worktrees/feat".into(),
            head: Some("bbb".into()),
            branch: Some("feat/x".into()),
            locked: true,
            prunable: false
        });
        assert_eq!((listed[1].branch.as_ref(), listed[1].prunable), (None, true));
        assert!(linked("worktree /w/bare.git\nbare\n\n").is_empty());
    }

    #[test]
    fn a_worktree_can_go_with_nothing_uncommitted_and_no_agent_in_it() {
        let tree = Tree { path: "/w/a".into(), ..Tree::default() };
        assert_eq!(tree.state(), State::Merged);
        assert_eq!(Tree { ahead: 2, ..tree.clone() }.state(), State::Unmerged);
        assert!(Tree { ahead: 2, ..tree.clone() }.can_go(), "its branch stays: nothing is lost");
        assert_eq!(Tree { uncommitted: 1, ahead: 2, ..tree.clone() }.state(), State::Uncommitted);
        assert_eq!(Tree { agents: 1, uncommitted: 1, ..tree.clone() }.state(), State::Agent);
        assert_eq!(Tree { locked: true, ..tree.clone() }.state(), State::Locked);
        assert_eq!(Tree { gone: true, agents: 1, ..tree.clone() }.state(), State::Gone);
        for held in [State::Uncommitted, State::Agent, State::Locked] {
            let tree = match held {
                State::Uncommitted => Tree { uncommitted: 1, ..tree.clone() },
                State::Agent => Tree { agents: 1, ..tree.clone() },
                _ => Tree { locked: true, ..tree.clone() },
            };
            assert!(!tree.can_go(), "{held:?}");
        }
    }

    #[test]
    fn each_worktree_is_read_with_its_state_and_the_sizes_only_when_asked() {
        let directory = std::env::temp_dir().join(format!("otto-worktrees-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&directory);
        let work = directory.join("work");
        std::fs::create_dir_all(&work).unwrap();
        run(&work, &["init", "-q", "-b", "main"]);
        commit(&work, "one");
        let trees = directory.join("work.worktrees");
        for (name, args) in [("merged", vec!["-b", "merged"]), ("ahead", vec!["-b", "ahead"]), ("dirty", vec!["-b", "dirty"]), ("loose", vec!["--detach"]), ("gone", vec!["-b", "gone"])] {
            let path = trees.join(name);
            let mut all = vec!["worktree", "add", "-q"];
            all.extend(args);
            all.push(path.to_str().unwrap());
            run(&work, &all);
        }
        commit(&trees.join("ahead"), "two");
        commit(&trees.join("loose"), "three");
        std::fs::write(trees.join("dirty/new"), "x").unwrap();
        std::fs::remove_dir_all(trees.join("gone")).unwrap();
        let work = real(&work);
        let checkouts = vec![("Work".to_owned(), work.clone())];
        let working = vec![real(&trees.join("merged")).join("src")];

        let reading = scan(&checkouts, &working, true, &Reading::default(), false, 1000);
        let state = |name: &str| reading.trees.iter().find(|tree| tree.name() == name).unwrap();
        assert_eq!(reading.trees.len(), 5);
        assert_eq!(state("merged").state(), State::Agent, "an agent works below it");
        assert_eq!((state("ahead").state(), state("ahead").ahead), (State::Unmerged, 1));
        assert_eq!((state("dirty").state(), state("dirty").uncommitted), (State::Uncommitted, 1));
        assert_eq!((state("loose").branch.as_deref(), state("loose").ahead), (None, 1), "a detached HEAD's own commits");
        assert_eq!(state("gone").state(), State::Gone);
        assert!(state("ahead").committed_at.is_some());
        assert!(reading.trees.iter().all(|tree| tree.size_kb.is_none()) && reading.builds.is_empty(), "not sized");
        assert_eq!((reading.read_at, reading.sized_at), (1000, 0));

        let sized = scan(&checkouts, &[], true, &reading, true, 2000);
        assert!(sized.trees.iter().filter(|tree| !tree.gone).all(|tree| tree.size_kb.is_some()));
        assert_eq!(sized.trees.iter().find(|tree| tree.name() == "merged").unwrap().state(), State::Merged);
        let again = scan(&checkouts, &[], true, &sized, false, 3000);
        assert_eq!(again.sized_at, 2000, "the sizes are the last sizing's");
        assert_eq!(again.trees.iter().map(|tree| tree.size_kb).collect::<Vec<_>>(), sized.trees.iter().map(|tree| tree.size_kb).collect::<Vec<_>>());
        std::fs::remove_dir_all(&directory).unwrap();
    }

    #[test]
    fn the_screen_says_what_can_go_and_marks_the_chosen_row() {
        let tree = |name: &str, ahead: u64, uncommitted: usize| Tree {
            repo: "Otto · mac".into(),
            checkout: "/w/mac".into(),
            path: PathBuf::from("/w/mac.worktrees").join(name),
            branch: Some(name.into()),
            uncommitted,
            ahead,
            size_kb: Some(2 * 1024 * 1024),
            ..Tree::default()
        };
        let reading = Reading {
            read_at: 1,
            agents_known: true,
            trees: vec![tree("b-work", 0, 3), tree("a-done", 0, 0), tree("c-kept", 2, 0)],
            builds: vec![Build { repo: "Otto · app".into(), checkout: "/w/app".into(), size_kb: 8 * 1024 * 1024 }],
            ..Reading::default()
        };
        let chosen = Row::Tree("/w/mac.worktrees/c-kept".into());
        let (lines, at) = frame(&reading, Some(&chosen), false, 44, 1);
        let text = lines.join("\n");
        assert!(text.contains("3 open · \x1b[38;2;48;209;88m2 can go\x1b[0m · 4.0 GB"), "{text}");
        assert!(text.contains("can go: merged") && text.contains("3 uncommitted") && text.contains("branch kept (2 unmerged)"));
        assert!(text.contains("8.0 GB, made again by a build"));
        let at = at.unwrap();
        assert!(lines[at].contains("› c-kept"), "{}", lines[at]);
        // By folder: a-done, b-work, c-kept.
        let order: Vec<usize> = ["a-done", "b-work", "c-kept"].iter().map(|name| text.find(name).unwrap()).collect();
        assert!(order.windows(2).all(|pair| pair[0] < pair[1]));
        assert!(lines.iter().all(|line| strip(line).chars().count() <= 44), "{text}");
        assert_eq!(rows(&reading).last(), Some(&Row::Build("/w/app".into())));
    }

    fn strip(line: &str) -> String {
        let mut out = String::new();
        let mut escape = false;
        for character in line.chars() {
            match (escape, character) {
                (false, '\x1b') => escape = true,
                (true, 'm') => escape = false,
                (true, _) => {}
                (false, character) => out.push(character),
            }
        }
        out
    }
}
