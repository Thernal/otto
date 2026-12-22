//! Otto in cmux, the owner's terminal on the home Mac. cmux lets only processes started in its own terminals drive it
//! (its socket's `cmuxOnly` mode), so the daemon, under launchd, cannot: these run in cmux terminals instead.
//!
//! - `otto dashboard` sets the whole layout up once: Otto's sidebar (`otto.swift`, two columns — projects, then the
//!   selected project's parts), the right menu (the Dock, seeded from `~/.config/cmux/dock.json` with Otto's Load
//!   screen) and the main chat, a pinned workspace running `otto chat`.
//! - `otto chat` in cmux sets the menus up again each time and keeps the agents' tabs (`bridge.rs`): one workspace per
//!   agent in tmux, titled `Project/part`, coloured by its state, the one whose state changed last on top.
//! - `otto dashboard panel` is the Dock's Load screen (`panel.rs`); it keeps the tabs too while no chat does, and opens
//!   the Dock's second tab, `otto dashboard worktrees` (`worktrees.rs`): the worktrees open and what can be cleaned.
//! - `otto dashboard attach` is what an agent's tab runs: its tmux window, alone in a session of its own.
//! - `otto dashboard` typed in tmux is run by the cmux tab's tmux client in its place (`relay.rs`).

mod attach;
mod bridge;
mod layout;
pub(crate) mod look;
mod panel;
mod relay;
pub(crate) mod rename;
mod worktrees;

use anyhow::{Context, Result, bail};
use std::fs::File;
use std::path::{Path, PathBuf};
use std::time::Duration;

/// How long one cmux command may take.
const CMUX_TIMEOUT: Duration = Duration::from_secs(10);
/// Where cmux's own command line is when it is not on the `PATH`.
const BUNDLED: &str = "/Applications/cmux.app/Contents/Resources/bin/cmux";
/// The log is cut to nothing past this size.
const LOG_MOST: u64 = 1024 * 1024;

/// `otto dashboard [action]`.
pub async fn dashboard(action: Option<String>, socket: Option<String>, pane: Option<String>) -> Result<()> {
    match action.as_deref() {
        None | Some("setup") => layout::dashboard().await,
        Some("panel") => panel::run().await,
        Some("worktrees") => worktrees::run().await,
        Some("bridge") => bridge::foreground().await,
        Some("attach") => {
            let (Some(socket), Some(pane)) = (socket, pane) else { bail!("attach needs --socket and --pane") };
            attach::run(&socket, &pane)
        }
        Some(other) => bail!("no action {other}: setup (the default), panel, worktrees, bridge, attach"),
    }
}

/// `otto chat`, before the chat: in a cmux terminal, the menus set up again and the tabs kept while the chat runs —
/// in the background, never in the chat's way; outside cmux, nothing.
pub fn chat_starts() {
    if !inside() {
        return;
    }
    tokio::spawn(async {
        if let Err(error) = layout::chat().await {
            log(&format!("chat: {error:#}"));
        }
    });
}

/// This process runs in a cmux terminal: cmux sets these in every one. Not in a tmux pane, which has them still when
/// its server started in cmux, but is the server's, and cmux refuses it (`relay.rs`).
pub fn inside() -> bool {
    std::env::var_os("CMUX_WORKSPACE_ID").is_some_and(|id| !id.is_empty()) && std::env::var_os("TMUX").is_none()
}

pub use bridge::tabs;

/// Renames the workspace of this cmux terminal — not of a tmux pane in one, which cmux refuses: its title, or with
/// `subtitle` its description.
pub async fn rename_own(subtitle: bool, text: &str) -> Result<()> {
    let workspace = own_workspace().context("not in a cmux terminal")?;
    let cmux = Cmux::find()?;
    if subtitle {
        cmux.action(&workspace, "set-description", Some(("--description", text))).await
    } else {
        cmux.action(&workspace, "rename", Some(("--title", text))).await
    }
}

/// The workspace this process's terminal is in.
fn own_workspace() -> Option<String> {
    std::env::var("CMUX_WORKSPACE_ID").ok().filter(|id| !id.is_empty())
}

/// Where these keep their state, lock files and log: `~/.config/otto/cmux/`.
fn dir() -> PathBuf {
    crate::paths::config_dir().join("cmux")
}

/// A line in `~/.config/otto/cmux/cmux.log`, the time in front; the log starts again past 1 MB.
pub fn log(text: &str) {
    use std::io::Write as _;
    let path = dir().join("cmux.log");
    let _ = std::fs::create_dir_all(dir());
    if std::fs::metadata(&path).is_ok_and(|file| file.len() > LOG_MOST) {
        let _ = std::fs::remove_file(&path);
    }
    let Ok(mut file) = std::fs::OpenOptions::new().create(true).append(true).open(&path) else { return };
    let time = chrono::Local::now().format("%Y-%m-%d %H:%M:%S");
    let _ = writeln!(file, "{time} [{}] {}", std::process::id(), crate::log::redact(text));
}

/// Takes the lock at `path` for as long as the file returned is kept; `None` when another process holds it.
fn hold(path: &Path) -> Option<File> {
    if let Some(folder) = path.parent() {
        let _ = std::fs::create_dir_all(folder);
    }
    let file = std::fs::OpenOptions::new().create(true).truncate(false).write(true).open(path).ok()?;
    file.try_lock().ok().map(|()| file)
}

/// Whether another process holds the lock at `path`.
fn held(path: &Path) -> bool {
    let Ok(file) = std::fs::OpenOptions::new().write(true).open(path) else { return false };
    matches!(file.try_lock(), Err(std::fs::TryLockError::WouldBlock))
}

/// cmux's command line.
#[derive(Clone)]
struct Cmux {
    program: PathBuf,
}

impl Cmux {
    fn find() -> Result<Self> {
        let program = std::env::var_os("CMUX_BUNDLED_CLI_PATH")
            .map(PathBuf::from)
            .filter(|path| path.is_file())
            .or_else(|| crate::paths::program("cmux"))
            .or_else(|| Some(PathBuf::from(BUNDLED)).filter(|path| path.is_file()))
            .context("cmux is not installed")?;
        Ok(Self { program })
    }

    /// Runs `cmux <args>`: what it printed, or why it failed.
    async fn run(&self, args: &[&str]) -> Result<String> {
        let mut command = tokio::process::Command::new(&self.program);
        command.args(args).env("CMUX_QUIET", "1").stdin(std::process::Stdio::null()).kill_on_drop(true);
        let output = tokio::time::timeout(CMUX_TIMEOUT, command.output())
            .await
            .map_err(|_| anyhow::anyhow!("cmux {} did not answer in {} s", args.first().unwrap_or(&""), CMUX_TIMEOUT.as_secs()))??;
        let printed = String::from_utf8_lossy(&output.stdout).trim().to_owned();
        if !output.status.success() || printed.starts_with("ERROR") {
            let said = String::from_utf8_lossy(&output.stderr).trim().to_owned();
            bail!("cmux {}: {}", args.first().unwrap_or(&""), if said.is_empty() { printed } else { said });
        }
        Ok(printed)
    }

    /// A new workspace, not focused unless `focus`: its handle.
    async fn new_workspace(&self, title: &str, description: &str, cwd: &str, command: &str, focus: bool) -> Result<String> {
        let mut args = vec!["--id-format", "uuids", "new-workspace", "--name", title, "--cwd", cwd, "--command", command];
        if !description.is_empty() {
            args.extend(["--description", description]);
        }
        args.extend(["--focus", if focus { "true" } else { "false" }]);
        let printed = self.run(&args).await?;
        handle(&printed).with_context(|| format!("cmux named no workspace: {printed}"))
    }

    /// A workspace's context-menu action (`set-color`, `move-top`, `pin`, …), with its value.
    async fn action(&self, workspace: &str, action: &str, value: Option<(&str, &str)>) -> Result<()> {
        let mut args = vec!["workspace-action", "--action", action, "--workspace", workspace];
        if let Some((flag, value)) = value {
            args.extend([flag, value]);
        }
        self.run(&args).await.map(drop)
    }

    async fn close(&self, workspace: &str) -> Result<()> {
        self.run(&["close-workspace", "--workspace", workspace]).await.map(drop)
    }
}

/// The workspace a cmux command's output names: its `workspace_id` when it printed JSON, else the first UUID, else the
/// first `workspace:N`.
fn handle(printed: &str) -> Option<String> {
    if let Ok(json) = serde_json::from_str::<serde_json::Value>(printed)
        && let Some(id) = ["workspace_id", "workspace_ref", "id"].iter().find_map(|key| json.get(key).and_then(|id| id.as_str()))
    {
        return Some(id.to_owned());
    }
    let words = || printed.split(|char: char| char.is_whitespace() || "\"',;()[]{}=".contains(char)).filter(|word| !word.is_empty());
    words().find(|word| is_uuid(word)).or_else(|| words().find(|word| is_ref(word))).map(str::to_owned)
}

fn is_uuid(word: &str) -> bool {
    let groups: Vec<&str> = word.split('-').collect();
    groups.len() == 5
        && groups.iter().zip([8, 4, 4, 4, 12]).all(|(group, length)| group.len() == length && group.chars().all(|char| char.is_ascii_hexdigit()))
}

fn is_ref(word: &str) -> bool {
    word.strip_prefix("workspace:").is_some_and(|number| !number.is_empty() && number.chars().all(|char| char.is_ascii_digit()))
}

/// `~/…` as a path.
fn expand(path: &str) -> String {
    match path.strip_prefix("~/") {
        Some(rest) => crate::accounts::home().join(rest).display().to_string(),
        None if path == "~" => crate::accounts::home().display().to_string(),
        None => path.to_owned(),
    }
}

/// The line a cmux terminal types to run this otto with `args`: the path quoted.
fn otto_line(args: &str) -> Result<String> {
    let program = std::env::current_exe().context("this otto's path is unknown")?;
    Ok(format!("{} {args}", crate::daemon::quoted(&program.display().to_string())))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_workspace_is_named_by_its_uuid_its_ref_or_the_json_s_id() {
        assert_eq!(handle("OK workspace:1000000029").as_deref(), Some("workspace:1000000029"));
        let uuid = "83F4E6A4-5246-4DB8-A412-9CE7B059FA6C";
        assert_eq!(handle(&format!("OK {uuid}")).as_deref(), Some(uuid));
        assert_eq!(handle(&format!("OK workspace:3 {uuid}")).as_deref(), Some(uuid));
        let json = format!(r#"{{"workspace_ref":"workspace:3","workspace_id":"{uuid}"}}"#);
        assert_eq!(handle(&json).as_deref(), Some(uuid));
        assert_eq!(handle("OK"), None);
        assert_eq!(handle("OK workspace:"), None);
        assert_eq!(handle("OK 83F4E6A4-5246-4DB8-A412"), None);
    }

    #[test]
    fn a_lock_is_held_by_one_holder_at_a_time() {
        let path = dir().join(format!("test-{}.lock", std::process::id()));
        let first = hold(&path).expect("free");
        assert!(held(&path));
        assert!(hold(&path).is_none());
        drop(first);
        // A process another test forks just then holds the file, and its lock, until its exec closes it: a moment.
        let free = (0..100).any(|_| !held(&path) || {
            std::thread::sleep(std::time::Duration::from_millis(10));
            false
        });
        assert!(free);
        assert!(hold(&path).is_some());
        let _ = std::fs::remove_file(&path);
    }

    #[test]
    fn a_home_path_is_expanded() {
        let home = crate::accounts::home().display().to_string();
        assert_eq!(expand("~/Desktop/x"), format!("{home}/Desktop/x"));
        assert_eq!(expand("~"), home);
        assert_eq!(expand("/tmp/x"), "/tmp/x");
    }
}
