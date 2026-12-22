//! `otto chat` where Otto runs in its window (`assistant.json` → `"mode": "tui"`): Otto's own Claude Code session,
//! the real window. This terminal attaches it through a tmux session of its own, grouped with Otto's
//! (`otto-chat-<pid>`), which goes when the terminal detaches (`Ctrl-b d`) or closes — Otto runs on. Inside tmux, on
//! Otto's server, the client switches to Otto's session instead.
//!
//! It never starts a tmux server: Otto's window is the daemon's to open. In cmux this runs under `otto chat`, which
//! stays as the tmux client's parent: its tab keeps the menus and the agents' tabs (`cmux`) meanwhile.

use crate::daemon::assistant::window::{self, SESSION};
use anyhow::{Context, Result, bail};
use std::io::IsTerminal;
use std::path::Path;
use std::time::Duration;
use tokio::process::Command;

/// How long `otto chat` waits for Otto's window to come up.
const WINDOW_WAIT: Duration = Duration::from_secs(60);

/// Attaches Otto's window: `false` when there is none to attach here — Otto runs headless (`stream`), on another
/// Mac, or this is no terminal — and the drawn chat is the way.
pub async fn attach() -> Result<bool> {
    let windowed = crate::daemon::assistant::config().is_some_and(|config| config.windowed());
    if !windowed || !std::io::stdin().is_terminal() || !std::io::stdout().is_terminal() {
        return Ok(false);
    }
    let tmux = crate::paths::program("tmux").context("tmux is not installed")?;
    let socket = wait_for_window(&tmux).await?;
    if let Some(here) = crate::tmux::Pane::from_env()
        && same_socket(&here.socket, &socket)
    {
        run(&tmux, &socket, &["switch-client", "-t", &format!("={SESSION}")]).await?;
        return Ok(true);
    }
    let own = format!("otto-chat-{}", std::process::id());
    run(&tmux, &socket, &["new-session", "-d", "-t", &format!("={SESSION}"), "-s", &own]).await?;
    // Set once attached: a session never attached would be destroyed at once.
    let target = format!("={own}");
    let status = Command::from(crate::tmux::command(&tmux))
        .arg("-S")
        .arg(&socket)
        .env_remove("TMUX")
        .args(["attach-session", "-t", &target, ";", "set-option", "destroy-unattached", "on", ";"])
        .args(["set-option", "status", "off", ";", "set-option", "mouse", "on"])
        .status()
        .await
        .context("running tmux")?;
    // Gone with the client already, unless the attach failed.
    let _ = run(&tmux, &socket, &["kill-session", "-t", &target]).await;
    if !status.success() {
        bail!("tmux could not attach Otto's window");
    }
    Ok(true)
}

/// The socket of the tmux server Otto's window is in, once its session is there.
async fn wait_for_window(tmux: &Path) -> Result<String> {
    let deadline = tokio::time::Instant::now() + WINDOW_WAIT;
    let mut told = false;
    loop {
        if let Some(place) = window::place()
            && run(tmux, &place.socket, &["has-session", "-t", &format!("={SESSION}")]).await.is_ok()
        {
            return Ok(place.socket);
        }
        if tokio::time::Instant::now() >= deadline {
            bail!("Otto's window did not come up (`otto assistant status`); `otto chat --classic` chats without it");
        }
        if !told {
            println!("Otto's window is starting…");
            told = true;
        }
        tokio::time::sleep(Duration::from_secs(1)).await;
    }
}

fn same_socket(one: &str, other: &str) -> bool {
    let real = |socket: &str| std::fs::canonicalize(socket).unwrap_or_else(|_| socket.into());
    one == other || real(one) == real(other)
}

async fn run(tmux: &Path, socket: &str, args: &[&str]) -> Result<String> {
    let output = Command::from(crate::tmux::command(tmux)).arg("-S").arg(socket).args(args).env_remove("TMUX").kill_on_drop(true).output().await?;
    if !output.status.success() {
        bail!("tmux {}: {}", args.first().unwrap_or(&""), String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(String::from_utf8_lossy(&output.stdout).trim().to_owned())
}
