//! The owner's own hand on the agents, from any terminal, without asking Otto.
//!
//! - `otto here`: what runs in the folder the terminal is in — its repo, branch or worktree, what is uncommitted, the
//!   Claude sessions working there and their tabs. `close` closes those sessions (archived first, as Otto's
//!   `agentClose` does); `clean` removes the worktree once nothing is uncommitted — the folders the
//!   registry links (`daemon.json` → `worktrees`) kept in `~/.cache/otto-worktree-misc/<date>/`, its branch deleted
//!   only when merged — or, in a checkout, deletes the rebuildable build output git ignores; `setup` gives a worktree the checkout's local setup (`worktree.rs`);
//!   `title` and `subtitle` name the folder's tab in cmux (`cmux/rename.rs`), and with no text give Otto's back.
//! - `otto sessions`: every Claude session on this Mac and every other tmux pane — the shells a Claude left behind
//!   included — numbered; `close <n>` closes one.

use crate::cmux::look::{self, Look};
use crate::cmux::rename::Names;
use crate::protocol::LiveSession;
use crate::socket::{Call, Reply, Request, SessionPane};
use crate::worktree::{Place, Rules, git};
use anyhow::{Context, Result, bail};
use std::collections::HashSet;
use std::io::Write;
use std::path::{Path, PathBuf};

const RESET: &str = "\x1b[0m";
const BOLD: &str = "\x1b[1m";
const DIM: &str = "\x1b[2m";
/// The uncommitted files named, at most.
const FILES_SHOWN: usize = 10;
/// How deep a checkout is looked into for build output.
const BUILD_DEPTH: usize = 6;
/// Build output by its folder's name, and the files beside it that make it one (as `scripts/disk-clean.sh` has them).
const BUILD_DIRS: &[(&str, &[&str])] = &[
    ("target", &["Cargo.toml"]),
    ("build", &["build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts", "pubspec.yaml"]),
    (".gradle", &["build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts"]),
    ("node_modules", &["package.json"]),
    ("Pods", &["Podfile"]),
    (".build", &["Package.swift"]),
];

/// `otto here [action] [text…]`.
pub async fn here(action: Option<String>, text: Vec<String>, yes: bool) -> Result<()> {
    let cwd = real(&std::env::current_dir().context("this terminal's folder is gone")?);
    let place = Place::of(&cwd);
    let top = place.as_ref().map_or_else(|| cwd.clone(), |place| place.top.clone());
    let text = Some(text.join(" ")).filter(|text| !text.trim().is_empty());
    match action.as_deref() {
        None | Some("show") => show(&top, place.as_ref()).await,
        Some("close") => close_here(&top, place.is_some()).await,
        Some("clean") => match &place {
            Some(Place { checkout: Some(checkout), branch, .. }) => {
                clean_worktree(&top, checkout, branch.as_deref(), &Rules::of(checkout), yes).await
            }
            Some(_) => clean_builds(&top, yes),
            None => bail!("{} is not in git: there is no worktree or build output to clean", shown(&top)),
        },
        Some("setup") => match &place {
            Some(Place { checkout: Some(checkout), .. }) => {
                let given = crate::worktree::set_up(checkout, &top, &Rules::of(checkout))?;
                if given.linked.is_empty() && given.copied.is_empty() {
                    println!("Nothing to copy or link: the worktree has the checkout's local setup already.");
                }
                for (done, paths) in [("Linked to", &given.linked), ("Copied from", &given.copied)] {
                    if !paths.is_empty() {
                        println!("{done} {}:\n  {}", shown(checkout), paths.join("\n  "));
                    }
                }
                for said in &given.said {
                    println!("{said}");
                }
                Ok(())
            }
            _ => bail!("{} is no worktree: a checkout has its own setup", shown(&top)),
        },
        Some(field @ ("title" | "subtitle")) => name(&top, place.is_some(), field == "subtitle", text).await,
        Some(other) => bail!("no action {other}: otto here [close | clean [--yes] | setup | title [text] | subtitle [text]]"),
    }
}

/// `otto sessions [close <n|session id>]`.
pub async fn sessions(action: Option<String>, target: Option<String>, yes: bool) -> Result<()> {
    let open = open_sessions().await?;
    let known: Vec<SessionPane> = open.iter().filter_map(|session| session.pane.clone()).collect();
    let strays = strays(&known);
    match action.as_deref() {
        None | Some("list") => {
            list(&open, &strays);
            Ok(())
        }
        Some("close") => {
            let target = target.context("which one: otto sessions close <n>, the number `otto sessions` gives")?;
            let number = target.parse::<usize>().ok().filter(|number| *number >= 1);
            if let Some(index) = number.map(|number| number - 1) {
                if let Some(session) = open.get(index) {
                    return close_session(session, yes).await;
                }
                if let Some(stray) = strays.get(index - open.len()) {
                    return close_stray(stray, yes);
                }
                bail!("no number {target}: `otto sessions` lists {}", open.len() + strays.len());
            }
            let session = open.iter().find(|session| target.len() >= 6 && session.id.starts_with(&target));
            close_session(session.with_context(|| format!("no session {target}"))?, yes).await
        }
        Some(other) => bail!("no action {other}: otto sessions [close <n>]"),
    }
}

/// A Claude session the daemon knows on this Mac.
struct Open {
    id: String,
    live: LiveSession,
    /// Its tmux pane, when it runs in one.
    pane: Option<SessionPane>,
}

impl Open {
    fn cwd(&self) -> PathBuf {
        real(Path::new(&expand(&self.live.cwd)))
    }

    /// `● finished  Acme/shop-android-app · its name`, as its tab names it.
    fn line(&self, names: &Names) -> String {
        let look = Look::of(&self.live);
        let cwd = self.cwd().display().to_string();
        let own = names.of(&cwd);
        let title = crate::cmux::rename::title(&look::title(&self.live), own.and_then(|name| name.title.as_deref()));
        let description = look::description(look, &self.live, own.and_then(|name| name.subtitle.as_deref()));
        format!("{}●{RESET} {BOLD}{title}{RESET} · {description}", colour(look.colour()))
    }

    /// Its tab in cmux.
    fn tab(&self, tabs: &std::collections::HashMap<String, bool>) -> &'static str {
        match &self.pane {
            None => "not in tmux",
            Some(pane) => match tabs.get(&format!("{} {}", pane.socket, pane.pane)) {
                Some(true) => "tab open",
                Some(false) => "tab closed",
                None => "no tab",
            },
        }
    }
}

/// The folders the Claude sessions of this Mac work in, as the daemon knows them.
pub(crate) async fn working_folders() -> Result<Vec<PathBuf>> {
    Ok(open_sessions().await?.iter().map(Open::cwd).collect())
}

/// The daemon's live sessions of this Mac with their panes, the latest first.
async fn open_sessions() -> Result<Vec<Open>> {
    let mut call = Call::start(&Request::Subscribe { topics: Some(vec!["live".to_owned()]), since: None })
        .await
        .context("Otto's daemon does not answer")?;
    let mut mac = String::new();
    let items = loop {
        match call.next().await? {
            Some(Reply::Hello { mac_id, .. }) => mac = mac_id,
            Some(Reply::Snapshot { items, .. }) => break items,
            Some(Reply::Error { message }) => bail!("{message}"),
            Some(_) => {}
            None => bail!("the daemon closed the link"),
        }
    };
    drop(call);
    let panes = panes().await.unwrap_or_default();
    let mut open: Vec<Open> = items
        .into_iter()
        .filter(|item| item.topic == "live" && item.mac_id.as_deref() == Some(mac.as_str()))
        .filter_map(|item| {
            let live = serde_json::from_value(item.value).ok()?;
            let pane = panes.iter().find(|pane| pane.session_id == item.key).cloned();
            Some(Open { id: item.key, live, pane })
        })
        .collect();
    open.sort_by_key(|session| std::cmp::Reverse(session.live.updated_at));
    Ok(open)
}

async fn panes() -> Result<Vec<SessionPane>> {
    let mut call = Call::start(&Request::Panes).await?;
    match call.next().await? {
        Some(Reply::Panes { panes }) => Ok(panes),
        Some(Reply::Error { message }) => bail!("{message}"),
        _ => bail!("the daemon names no panes"),
    }
}

/// A tmux pane no Claude session of the daemon's runs in: the owner's own shell, or one a Claude left behind.
struct Stray {
    socket: String,
    pane: String,
    session: String,
    window: String,
    command: String,
    path: String,
}

/// How many tmux panes run no Claude session, of those `known` (the daemon's panes) leaves.
pub(crate) fn stray_count(known: &[SessionPane]) -> usize {
    strays(known).len()
}

/// The tmux panes of every server the agents run on (and the default one) that run no known Claude session — not
/// counting Otto's own (`otto-…`) nor the agents' tab views (`cmux-otto-…`), which show the agents' panes.
fn strays(known: &[SessionPane]) -> Vec<Stray> {
    let Some(tmux) = crate::paths::program("tmux") else { return Vec::new() };
    let known: HashSet<(PathBuf, &str)> = known.iter().map(|pane| (real(Path::new(&pane.socket)), pane.pane.as_str())).collect();
    let mut sockets: Vec<Option<String>> = vec![None];
    for (socket, _) in &known {
        let socket = Some(socket.display().to_string());
        if !sockets.contains(&socket) {
            sockets.push(socket);
        }
    }
    let format = "#{socket_path}\t#{session_name}\t#{window_index}\t#{pane_id}\t#{pane_current_command}\t#{pane_current_path}";
    let mut seen = HashSet::new();
    let mut found = Vec::new();
    for socket in sockets {
        let mut command = crate::tmux::command(&tmux);
        if let Some(socket) = &socket {
            command.args(["-S", socket]);
        }
        let Ok(output) = command.args(["list-panes", "-a", "-F", format]).stderr(std::process::Stdio::null()).output() else { continue };
        for line in String::from_utf8_lossy(&output.stdout).lines() {
            let fields: Vec<&str> = line.split('\t').collect();
            let [socket, session, window, pane, command, path] = fields[..] else { continue };
            if session.starts_with("otto-") || session.starts_with("cmux-otto-") {
                continue;
            }
            let socket_path = real(Path::new(socket));
            if known.contains(&(socket_path.clone(), pane)) || !seen.insert((socket_path, pane.to_owned())) {
                continue;
            }
            found.push(Stray {
                socket: socket.to_owned(),
                pane: pane.to_owned(),
                session: session.to_owned(),
                window: window.to_owned(),
                command: command.to_owned(),
                path: path.to_owned(),
            });
        }
    }
    found
}

fn list(open: &[Open], strays: &[Stray]) {
    let (names, tabs) = (Names::load(), crate::cmux::tabs());
    println!("{BOLD}Claude sessions{RESET}{}", if open.is_empty() { format!(" {DIM}none{RESET}") } else { String::new() });
    for (index, session) in open.iter().enumerate() {
        println!("{:>3}  {}", index + 1, session.line(&names));
        println!("     {DIM}{} · {}{RESET}", shown(&session.cwd()), session.tab(&tabs));
    }
    println!("\n{BOLD}tmux panes with no Claude{RESET}{}", if strays.is_empty() { format!(" {DIM}none{RESET}") } else { String::new() });
    for (index, stray) in strays.iter().enumerate() {
        println!("{:>3}  {} {DIM}in {}:{}{RESET}  {}", open.len() + index + 1, stray.command, stray.session, stray.window, shown(Path::new(&stray.path)));
    }
    println!("\n{DIM}otto sessions close <n>: a Claude session is archived and its pane ended; a tmux pane is ended.{RESET}");
}

async fn close_session(session: &Open, yes: bool) -> Result<()> {
    if session.pane.is_none() {
        bail!("{} runs outside tmux: close it at its terminal (/exit)", session.id);
    }
    let names = Names::load();
    println!("{}\n  {DIM}{}{RESET}", session.line(&names), shown(&session.cwd()));
    if !confirm("Close it — archived, then its pane ended?", yes)? {
        return Ok(());
    }
    let args = serde_json::Map::from_iter([("sessionId".to_owned(), serde_json::Value::String(session.id.clone()))]);
    println!("{}", crate::otto::done(Request::Command { name: "agentClose".to_owned(), args }).await?);
    Ok(())
}

fn close_stray(stray: &Stray, yes: bool) -> Result<()> {
    println!("{} in {}:{}  {}", stray.command, stray.session, stray.window, shown(Path::new(&stray.path)));
    if !confirm("End this tmux pane?", yes)? {
        return Ok(());
    }
    let tmux = crate::paths::program("tmux").context("tmux is not installed")?;
    let output = crate::tmux::command(&tmux).args(["-S", &stray.socket, "kill-pane", "-t", &stray.pane]).output()?;
    if !output.status.success() {
        bail!("tmux kill-pane: {}", String::from_utf8_lossy(&output.stderr).trim());
    }
    println!("ended");
    Ok(())
}

/// The sessions working in `top`: anywhere in the repo's folder, or outside git in the folder itself.
fn sessions_here<'a>(open: &'a [Open], top: &Path, in_git: bool) -> Vec<&'a Open> {
    open.iter().filter(|session| if in_git { session.cwd().starts_with(top) } else { session.cwd() == top }).collect()
}

async fn show(top: &Path, place: Option<&Place>) -> Result<()> {
    println!("{BOLD}{}{RESET}", shown(top));
    match place {
        Some(Place { checkout: Some(checkout), branch, .. }) => {
            println!("  a worktree of {}, on {}", shown(checkout), branch.as_deref().unwrap_or("no branch"));
        }
        Some(Place { branch, .. }) => println!("  a checkout, on {}", branch.as_deref().unwrap_or("no branch")),
        None => println!("  not in git"),
    }
    if place.is_some() {
        let files = uncommitted(top)?;
        println!("  {}", if files.is_empty() { "nothing uncommitted".to_owned() } else { format!("{} uncommitted", files.len()) });
    }
    let names = Names::load();
    if let Some(own) = names.get(&top.display().to_string()) {
        let named = [("title", &own.title), ("subtitle", &own.subtitle)]
            .iter()
            .filter_map(|(field, text)| text.as_ref().map(|text| format!("{field} \"{text}\"")))
            .collect::<Vec<_>>();
        println!("  named by you: {}", named.join(", "));
    }
    let open = open_sessions().await.unwrap_or_else(|error| {
        println!("  {DIM}{error:#}{RESET}");
        Vec::new()
    });
    let here = sessions_here(&open, top, place.is_some());
    let tabs = crate::cmux::tabs();
    println!("{BOLD}Claude here{RESET}{}", if here.is_empty() { format!(" {DIM}none{RESET}") } else { String::new() });
    for session in here {
        println!("  {}  {DIM}{}{RESET}", session.line(&names), session.tab(&tabs));
    }
    println!("\n{DIM}otto here close · clean · setup · title <text> · subtitle <text> — otto sessions: everything open{RESET}");
    Ok(())
}

async fn close_here(top: &Path, in_git: bool) -> Result<()> {
    let open = open_sessions().await?;
    let here = sessions_here(&open, top, in_git);
    if here.is_empty() {
        println!("No Claude session works in {}.", shown(top));
        return Ok(());
    }
    for session in here {
        if session.pane.is_none() {
            println!("{} runs outside tmux: close it at its terminal (/exit)", session.id);
            continue;
        }
        let args = serde_json::Map::from_iter([("sessionId".to_owned(), serde_json::Value::String(session.id.clone()))]);
        let said = crate::otto::done(Request::Command { name: "agentClose".to_owned(), args }).await?;
        println!("{} — {said}", session.line(&Names::load()));
    }
    Ok(())
}

/// The files `git status` names, but those in the folders the registry links, which are kept and not committed.
pub(crate) fn uncommitted(top: &Path) -> Result<Vec<String>> {
    let status = git(top, &["status", "--porcelain", "--untracked-files=all"])?;
    let checkout = Place::of(top).and_then(|place| place.checkout);
    let rules = checkout.map(|checkout| Rules::of(&checkout)).unwrap_or_default();
    Ok(status
        .lines()
        .filter_map(|line| line.get(3..))
        .filter(|file| !rules.links().any(|link| Path::new(file).starts_with(link)))
        .map(str::to_owned)
        .collect())
}

async fn clean_worktree(top: &Path, checkout: &Path, branch: Option<&str>, rules: &Rules, yes: bool) -> Result<()> {
    let open = open_sessions().await.unwrap_or_default();
    let here = sessions_here(&open, top, true);
    if !here.is_empty() {
        let names = Names::load();
        let lines: Vec<String> = here.iter().map(|session| format!("  {}", session.line(&names))).collect();
        bail!("a Claude session still works here — `otto here close` first:\n{}", lines.join("\n"));
    }
    let files = uncommitted(top)?;
    if !files.is_empty() {
        let more = files.len().saturating_sub(FILES_SHOWN);
        let mut named: Vec<String> = files.into_iter().take(FILES_SHOWN).map(|file| format!("  {file}")).collect();
        if more > 0 {
            named.push(format!("  and {more} more"));
        }
        bail!("uncommitted here — commit or drop them first:\n{}", named.join("\n"));
    }
    // A branch with commits the checkout's branch lacks stays: nothing of the work is lost.
    let only_here = match branch {
        Some(branch) => commits_lacked(checkout, &format!("refs/heads/{branch}")),
        None => 0,
    };
    // A detached worktree's own commits are on no branch: removed with it, they would be lost.
    if branch.is_none() && let Ok(head) = git(top, &["rev-parse", "HEAD"]) {
        let lacked = commits_lacked(checkout, head.trim());
        if lacked > 0 {
            bail!("its HEAD is on no branch, with {lacked} commit(s) the checkout lacks — `git switch -c <branch>` here first");
        }
    }
    let base = Place::of(checkout).and_then(|place| place.branch).unwrap_or_else(|| "the checkout's HEAD".to_owned());
    // A link to the checkout's own folder is only the link: what is behind it stays where it is.
    let (mut links, mut own) = (Vec::new(), Vec::new());
    for path in rules.links() {
        let folder = top.join(path);
        // Inside one already seen, it goes or stays with it.
        if links.iter().chain(&own).any(|(_, above): &(&Path, PathBuf)| folder.starts_with(above)) {
            continue;
        }
        if folder.is_symlink() {
            links.push((path, folder));
        } else if folder.is_dir() {
            own.push((path, folder));
        }
    }
    let kept = crate::worktree::kept_place(checkout, top);
    println!("{BOLD}{}{RESET}", shown(top));
    println!("  the worktree is removed, its build output with it");
    for (path, _) in &own {
        println!("  its {} goes to {}", path.display(), shown(&kept.join(path)));
    }
    for (path, _) in &links {
        println!("  its {} is the checkout's, behind a link: it stays", path.display());
    }
    match branch {
        Some(branch) if only_here == 0 => println!("  its branch {branch} is deleted: {base} has all of it"),
        Some(branch) => println!("  its branch {branch} stays: {only_here} commit(s) {base} lacks"),
        None => {}
    }
    if !confirm("Go on?", yes)? {
        return Ok(());
    }
    for (path, folder) in &own {
        crate::worktree::keep(folder, &kept.join(path))?;
    }
    for (path, link) in &links {
        // The link alone, never what it points at.
        std::fs::remove_file(link).with_context(|| format!("taking the link {} away", path.display()))?;
    }
    git(checkout, &["worktree", "remove", &top.display().to_string()])?;
    git(checkout, &["worktree", "prune"])?;
    if let Some(branch) = branch.filter(|_| only_here == 0)
        && let Err(error) = git(checkout, &["branch", "-d", branch])
    {
        println!("the branch {branch} stays: {error:#}");
    }
    println!("Removed. This folder is gone: cd {}", crate::daemon::quoted(&shown(checkout)));
    Ok(())
}

/// How many commits `rev` has that the checkout's HEAD lacks; one when git cannot say, so nothing is taken for merged.
pub(crate) fn commits_lacked(checkout: &Path, rev: &str) -> u64 {
    git(checkout, &["rev-list", "--count", &format!("HEAD..{rev}")]).ok().and_then(|count| count.trim().parse().ok()).unwrap_or(1)
}

/// How much build output `top` holds — what `otto here clean` deletes in a checkout — in kilobytes.
pub(crate) fn build_output_kb(top: &Path) -> u64 {
    let mut found = Vec::new();
    find_builds(top, 0, &mut found);
    let Ok(ignored) = ignored(top, &found) else { return 0 };
    found.iter().filter(|dir| ignored.contains(*dir)).map(|dir| size_kb(dir)).sum()
}

/// In a checkout: its build output — the folders [`BUILD_DIRS`] names, beside a file that makes them one, that git
/// ignores — deleted, after the owner sees how much.
fn clean_builds(top: &Path, yes: bool) -> Result<()> {
    let mut found = Vec::new();
    find_builds(top, 0, &mut found);
    let ignored = ignored(top, &found)?;
    let found: Vec<(PathBuf, u64)> = found.into_iter().filter(|dir| ignored.contains(dir)).map(|dir| {
        let size = size_kb(&dir);
        (dir, size)
    }).collect();
    if found.is_empty() {
        println!("No build output in {}.", shown(top));
        return Ok(());
    }
    let total: u64 = found.iter().map(|(_, size)| size).sum();
    println!("{BOLD}Build output in {}{RESET} — {}", shown(top), gigabytes(total));
    for (dir, size) in &found {
        println!("  {:>8}  {}", gigabytes(*size), dir.strip_prefix(top).unwrap_or(dir).display());
    }
    if !confirm("Delete it? It is made again by the next build.", yes)? {
        return Ok(());
    }
    for (dir, _) in &found {
        if let Err(error) = std::fs::remove_dir_all(dir) {
            println!("{}: {error}", dir.display());
        }
    }
    println!("Deleted {}.", gigabytes(total));
    Ok(())
}

fn find_builds(folder: &Path, depth: usize, found: &mut Vec<PathBuf>) {
    let Ok(entries) = std::fs::read_dir(folder) else { return };
    for entry in entries.flatten() {
        let Ok(kind) = entry.file_type() else { continue };
        if !kind.is_dir() {
            continue;
        }
        let name = entry.file_name().to_string_lossy().into_owned();
        let path = entry.path();
        if let Some((_, markers)) = BUILD_DIRS.iter().find(|(dir, _)| *dir == name) {
            if markers.iter().any(|marker| folder.join(marker).is_file()) {
                found.push(path);
            }
            continue;
        }
        if name.starts_with('.') || depth + 1 >= BUILD_DEPTH {
            continue;
        }
        find_builds(&path, depth + 1, found);
    }
}

/// Of `dirs`, those git ignores in `top`.
fn ignored(top: &Path, dirs: &[PathBuf]) -> Result<HashSet<PathBuf>> {
    if dirs.is_empty() {
        return Ok(HashSet::new());
    }
    let mut child = std::process::Command::new("git")
        .arg("-C")
        .arg(top)
        .args(["check-ignore", "--stdin", "-z"])
        .stdin(std::process::Stdio::piped())
        .stdout(std::process::Stdio::piped())
        .spawn()?;
    let mut input = Vec::new();
    for dir in dirs {
        input.extend_from_slice(dir.strip_prefix(top).unwrap_or(dir).as_os_str().as_encoded_bytes());
        input.push(0);
    }
    child.stdin.take().context("git's input")?.write_all(&input)?;
    let output = child.wait_with_output()?;
    Ok(String::from_utf8_lossy(&output.stdout).split('\0').filter(|path| !path.is_empty()).map(|path| top.join(path)).collect())
}

pub(crate) fn size_kb(dir: &Path) -> u64 {
    std::process::Command::new("du")
        .arg("-sk")
        .arg(dir)
        .output()
        .ok()
        .and_then(|output| String::from_utf8_lossy(&output.stdout).split_whitespace().next()?.parse().ok())
        .unwrap_or(0)
}

pub(crate) fn gigabytes(kb: u64) -> String {
    if kb >= 1024 * 1024 { format!("{:.1} GB", kb as f64 / 1_048_576.0) } else { format!("{} MB", kb / 1024) }
}

/// `title` / `subtitle`: kept for the folder, which the agents' tabs there follow; in a cmux terminal of the owner's
/// own, its workspace is renamed at once too.
async fn name(top: &Path, in_git: bool, subtitle: bool, text: Option<String>) -> Result<()> {
    let field = if subtitle { "subtitle" } else { "title" };
    let mut names = Names::load();
    names.set(&top.display().to_string(), subtitle, text.clone());
    names.save()?;
    let open = open_sessions().await.unwrap_or_default();
    let agents = sessions_here(&open, top, in_git).iter().filter(|session| session.pane.is_some()).count();
    match &text {
        Some(text) => println!("The {field} for {} is \"{text}\".", shown(top)),
        None => println!("The {field} for {} is Otto's again.", shown(top)),
    }
    if agents > 0 {
        println!("{DIM}Its tab follows within a few seconds.{RESET}");
    } else if crate::cmux::inside() {
        crate::cmux::rename_own(subtitle, text.as_deref().unwrap_or_default()).await?;
    } else {
        println!("{DIM}No agent works here now: the next one's tab takes it.{RESET}");
    }
    Ok(())
}

/// Asks the owner, unless `yes`; refuses with no terminal to ask at.
fn confirm(question: &str, yes: bool) -> Result<bool> {
    if yes {
        return Ok(true);
    }
    if !std::io::IsTerminal::is_terminal(&std::io::stdin()) {
        bail!("no terminal to ask at: add --yes");
    }
    print!("{question} [y/N] ");
    std::io::stdout().flush()?;
    let mut answer = String::new();
    std::io::stdin().read_line(&mut answer)?;
    let go = matches!(answer.trim(), "y" | "Y" | "yes");
    if !go {
        println!("Nothing done.");
    }
    Ok(go)
}

fn colour(hex: &str) -> String {
    let channel = |at: usize| hex.get(at..at + 2).and_then(|pair| u8::from_str_radix(pair, 16).ok()).unwrap_or(142);
    format!("\x1b[38;2;{};{};{}m", channel(1), channel(3), channel(5))
}

fn real(path: &Path) -> PathBuf {
    std::fs::canonicalize(path).unwrap_or_else(|_| path.to_path_buf())
}

fn expand(path: &str) -> String {
    match path.strip_prefix("~/") {
        Some(rest) => crate::accounts::home().join(rest).display().to_string(),
        None if path == "~" => crate::accounts::home().display().to_string(),
        None => path.to_owned(),
    }
}

/// A path as the owner reads it: `~/…`.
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

    #[test]
    fn a_checkout_s_build_output_is_found_by_its_marker_and_only_where_git_ignores_it() {
        let directory = std::env::temp_dir().join(format!("otto-here-builds-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&directory);
        let work = directory.join("work");
        for folder in ["app/build/x", "lib/build/y", "docs/build", "app/.gradle", "node_modules/z", "tools/target/debug"] {
            std::fs::create_dir_all(work.join(folder)).unwrap();
        }
        std::fs::write(work.join("app/build.gradle.kts"), "").unwrap();
        std::fs::write(work.join("lib/build.gradle"), "").unwrap();
        std::fs::write(work.join("tools/Cargo.toml"), "").unwrap();
        // `lib/build` is tracked (not ignored), `docs/build` has no marker, `node_modules` no package.json.
        std::fs::write(work.join("lib/build/y/kept"), "").unwrap();
        std::fs::write(work.join(".gitignore"), "/app/build/\n/app/.gradle/\n/tools/target/\n/node_modules/\n").unwrap();
        run(&work, &["init", "-q", "-b", "main"]);
        run(&work, &["add", "."]);
        let work = real(&work);
        let mut found = Vec::new();
        find_builds(&work, 0, &mut found);
        found.sort();
        let names: Vec<String> = found.iter().map(|dir| dir.strip_prefix(&work).unwrap().display().to_string()).collect();
        assert_eq!(names, ["app/.gradle", "app/build", "lib/build", "tools/target"]);
        let ignored = ignored(&work, &found).unwrap();
        let mut ignored: Vec<String> = ignored.iter().map(|dir| dir.strip_prefix(&work).unwrap().display().to_string()).collect();
        ignored.sort();
        assert_eq!(ignored, ["app/.gradle", "app/build", "tools/target"]);
        std::fs::remove_dir_all(&directory).unwrap();
    }

    fn commit(folder: &Path, file: &str) {
        std::fs::write(folder.join(file), file).unwrap();
        run(folder, &["add", "."]);
        run(folder, &["-c", "user.name=t", "-c", "user.email=t@t", "commit", "-q", "-m", file]);
    }

    #[tokio::test]
    async fn a_worktree_s_linked_folder_stays_and_a_detached_head_s_own_commits_keep_it() {
        let directory = std::env::temp_dir().join(format!("otto-here-clean-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&directory);
        let work = directory.join("work");
        std::fs::create_dir_all(work.join(".notes")).unwrap();
        run(&work, &["init", "-q", "-b", "main"]);
        std::fs::write(work.join(".gitignore"), ".notes\n").unwrap();
        commit(&work, "one");
        std::fs::write(work.join(".notes/today.md"), "the checkout's notes").unwrap();
        let work = real(&work);
        let rules = Rules::from(&serde_json::from_str(r#"{ "link": [".notes"] }"#).unwrap(), &work);

        let linked = directory.join("work.worktrees/linked");
        run(&work, &["worktree", "add", "-q", "-b", "linked", linked.to_str().unwrap()]);
        std::os::unix::fs::symlink(work.join(".notes"), linked.join(".notes")).unwrap();
        let linked = real(&linked);
        clean_worktree(&linked, &work, Some("linked"), &rules, true).await.unwrap();
        assert!(!linked.exists());
        assert_eq!(std::fs::read_to_string(work.join(".notes/today.md")).unwrap(), "the checkout's notes");
        assert!(git(&work, &["branch", "--list", "linked"]).unwrap().trim().is_empty(), "merged: deleted");

        let loose = directory.join("work.worktrees/loose");
        run(&work, &["worktree", "add", "-q", "--detach", loose.to_str().unwrap()]);
        let loose = real(&loose);
        commit(&loose, "two");
        let refused = clean_worktree(&loose, &work, None, &rules, true).await.unwrap_err().to_string();
        assert!(refused.contains("on no branch, with 1 commit(s)"), "{refused}");
        assert!(loose.exists());
        std::fs::remove_dir_all(&directory).unwrap();
    }
}
