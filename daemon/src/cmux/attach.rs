//! `otto dashboard attach --socket <tmux socket> --pane <%N>`: what an agent's tab runs. The agent's tmux window is
//! linked, alone, into a session of the tab's own (`cmux-otto-<N>`), which the tab then attaches: the tab shows that
//! agent and no other, even as windows come and go in `Otto workers`. The session goes with the tab
//! (`destroy-unattached`) and with the agent's window; the window itself is never touched.
//!
//! It never starts a tmux server: one started from cmux would hand cmux's environment to every agent after it.

use anyhow::{Context, Result, bail};
use std::path::Path;

/// The agent's terminal as cmux's tab bar names it.
const TERMINAL_TITLE: &str = "Claude Code";

/// The tab's own tmux session for the pane `%N`.
pub fn session_name(pane: &str) -> String {
    format!("cmux-otto-{}", pane.trim_start_matches('%'))
}

pub fn run(socket: &str, pane: &str) -> Result<()> {
    let tmux = crate::paths::program("tmux").context("tmux is not installed")?;
    let target = prepare(&tmux, socket, pane).inspect_err(|error| super::log(&format!("attach {pane}: {error:#}")))?;
    // The terminal's title in cmux's tab bar, in place of the command line the shell gave it; tmux leaves it so.
    {
        use std::io::Write as _;
        let mut out = std::io::stdout();
        let _ = write!(out, "\x1b]2;{TERMINAL_TITLE}\x07").and_then(|()| out.flush());
    }
    // Set once a client is attached: a session never attached would be destroyed at once.
    let error = std::os::unix::process::CommandExt::exec(
        crate::tmux::command(&tmux).arg("-S").arg(socket).env_remove("TMUX").args([
            "attach-session",
            "-t",
            &target,
            ";",
            "set-option",
            "destroy-unattached",
            "on",
            ";",
            "set-option",
            "status",
            "off",
            ";",
            "set-option",
            "mouse",
            "on",
        ]),
    );
    super::log(&format!("attach {pane}: {error}"));
    Err(error).context("tmux did not start")
}

/// The pane's window linked, alone, into the tab's session — made when missing, as it is: that session's target.
fn prepare(tmux: &Path, socket: &str, pane: &str) -> Result<String> {
    let run = |args: &[&str]| -> Result<String> {
        let output = crate::tmux::command(tmux).arg("-S").arg(socket).args(args).env_remove("TMUX").output()?;
        if !output.status.success() {
            bail!("tmux {}: {}", args.first().unwrap_or(&""), String::from_utf8_lossy(&output.stderr).trim());
        }
        Ok(String::from_utf8_lossy(&output.stdout).trim().to_owned())
    };
    // tmux (3.7) answers for a pane that is gone with an empty line, not an error.
    let window = run(&["display-message", "-p", "-t", pane, "#{window_id}"])
        .and_then(|window| if window.is_empty() { bail!("no pane {pane}") } else { Ok(window) })
        .map_err(|error| anyhow::anyhow!("this agent's tmux window is gone ({error:#})"))?;
    let session = session_name(pane);
    let target = format!("={session}");
    if run(&["has-session", "-t", &target]).is_err() {
        // A placeholder window first — a session cannot start empty — gone once the agent's is linked in. Another tab
        // making the same session at once is no failure: that one is attached.
        if let Ok(placeholder) = run(&["new-session", "-d", "-s", &session, "-P", "-F", "#{window_id}", "sleep 60"]) {
            if let Err(error) = run(&["link-window", "-s", &window, "-t", &format!("{target}:")]) {
                let _ = run(&["kill-session", "-t", &target]);
                return Err(error);
            }
            let _ = run(&["kill-window", "-t", &placeholder]);
        }
    }
    Ok(target)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::process::Command;
    use std::path::PathBuf;

    #[test]
    fn a_tab_s_session_is_named_after_its_pane() {
        assert_eq!(session_name("%12"), "cmux-otto-12");
    }

    /// A tmux server of the test's own: the agent's window alone in the tab's session, made once, the window left in
    /// its own session; a pane that is gone is said so.
    #[test]
    fn the_agent_s_window_is_linked_alone_into_the_tab_s_session() {
        let Some(tmux) = crate::paths::program("tmux") else { return };
        let socket = format!("/tmp/otto-cmux-{}.sock", std::process::id());
        // The server goes however the test ends.
        struct Server(PathBuf, String);
        impl Drop for Server {
            fn drop(&mut self) {
                let _ = Command::new(&self.0).arg("-S").arg(&self.1).arg("kill-server").output();
                let _ = std::fs::remove_file(&self.1);
            }
        }
        let _server = Server(tmux.clone(), socket.clone());
        let run = |args: &[&str]| {
            let output = Command::new(&tmux).arg("-S").arg(&socket).args(args).env_remove("TMUX").output().unwrap();
            String::from_utf8_lossy(&output.stdout).trim().to_owned()
        };
        run(&["-f", "/dev/null", "new-session", "-d", "-s", "Otto workers", "cat"]);
        let made = run(&["new-window", "-d", "-t", "=Otto workers:", "-P", "-F", "#{window_id} #{pane_id}", "cat"]);
        let (window, pane) = made.split_once(' ').unwrap();
        let target = prepare(&tmux, &socket, pane).unwrap();
        assert_eq!(target, format!("={}", session_name(pane)));
        let windows = || run(&["list-windows", "-t", &target, "-F", "#{window_id}"]);
        assert_eq!(windows(), window);
        assert_eq!(prepare(&tmux, &socket, pane).unwrap(), target, "made once");
        assert_eq!(windows(), window);
        assert_eq!(run(&["list-windows", "-t", "=Otto workers", "-F", "#{window_id}"]).lines().count(), 2, "still the workers'");
        let gone = prepare(&tmux, &socket, "%999").unwrap_err();
        assert!(format!("{gone:#}").contains("window is gone"), "{gone:#}");
    }
}
