//! `otto dashboard` typed in tmux. A tmux pane is the tmux server's child, never cmux's, so cmux refuses what runs in
//! it (its socket's `cmuxOnly` mode), even when the tmux client shows it in a cmux tab — and the pane has cmux's
//! variables still, copied from where the server started. The client itself is cmux's: it was started in that tab.
//! So the client is detached with `otto dashboard` to run in its place (`detach-client -E`), in that tab, with the
//! tab's own environment; its lines go to a file this one prints, and the client attaches again where it was.

use super::dir;
use anyhow::{Context, Result, bail};
use std::path::Path;
use std::time::Duration;
use tokio::process::Command;

/// How long the dashboard may take in the client's place.
const RELAY_WAIT: Duration = Duration::from_secs(90);
/// How far up a client's parents cmux is looked for.
const ANCESTRY: usize = 24;

/// A tmux client showing this pane.
#[derive(Debug, PartialEq)]
struct Client {
    pid: u32,
    name: String,
    session: String,
}

/// `otto dashboard` in a tmux pane: run by the cmux tab's tmux client in its place, its lines printed here.
pub async fn dashboard() -> Result<()> {
    let pane = crate::tmux::Pane::from_env().context("this tmux pane has no name (TMUX_PANE)")?;
    let tmux = crate::paths::program("tmux").context("tmux is not installed")?;
    let client = client_of(&tmux, &pane.socket, &pane.id).await?;
    if !in_cmux(client.pid) {
        bail!(
            "this tmux is not shown in a cmux tab: cmux takes commands only from its own terminals (its socket's mode \
             is cmuxOnly) — run `otto dashboard` in one"
        );
    }
    let otto = std::env::current_exe().context("this otto's path is unknown")?;
    let out = dir().join(format!("dashboard-{}.out", std::process::id()));
    std::fs::create_dir_all(dir())?;
    let _ = std::fs::remove_file(&out);
    let line = relay_line(&otto, &tmux, &pane.socket, &client.session, &out);
    run(&tmux, &pane.socket, &["detach-client", "-t", &client.name, "-E", &line]).await?;
    let deadline = tokio::time::Instant::now() + RELAY_WAIT;
    let said = loop {
        if let Ok(said) = std::fs::read_to_string(&out) {
            break said;
        }
        if tokio::time::Instant::now() >= deadline {
            bail!("the cmux tab did not run `otto dashboard` ({} is not there)", out.display());
        }
        tokio::time::sleep(Duration::from_millis(250)).await;
    };
    let _ = std::fs::remove_file(&out);
    let (lines, code) = outcome(&said);
    print!("{lines}");
    if code != Some(0) {
        bail!("`otto dashboard` failed in the cmux tab");
    }
    Ok(())
}

/// The client whose session holds the pane, the one used last among several.
async fn client_of(tmux: &Path, socket: &str, pane: &str) -> Result<Client> {
    let listed = run(tmux, socket, &["list-clients", "-F", "#{client_activity}\t#{client_pid}\t#{client_name}\t#{session_name}"]).await?;
    let mut best: Option<(u64, Client)> = None;
    for line in listed.lines() {
        let mut fields = line.splitn(4, '\t');
        let (Some(activity), Some(pid), Some(name), Some(session)) = (fields.next(), fields.next(), fields.next(), fields.next()) else {
            continue;
        };
        let (Ok(activity), Ok(pid)) = (activity.parse::<u64>(), pid.parse::<u32>()) else { continue };
        let panes = run(tmux, socket, &["list-panes", "-s", "-t", &format!("={session}"), "-F", "#{pane_id}"]).await.unwrap_or_default();
        if !panes.lines().any(|id| id == pane) || best.as_ref().is_some_and(|(last, _)| *last >= activity) {
            continue;
        }
        best = Some((activity, Client { pid, name: name.to_owned(), session: session.to_owned() }));
    }
    best.map(|(_, client)| client).context("no terminal shows this tmux pane: run `otto dashboard` in a cmux tab")
}

/// Whether `pid` was started in cmux: cmux among its parents.
fn in_cmux(pid: u32) -> bool {
    let mut pid = pid;
    for _ in 0..ANCESTRY {
        let Ok(output) = std::process::Command::new("ps").args(["-o", "ppid=,comm=", "-p", &pid.to_string()]).output() else {
            return false;
        };
        let text = String::from_utf8_lossy(&output.stdout);
        let Some((parent, program)) = text.trim().split_once(char::is_whitespace) else { return false };
        if is_cmux(program.trim()) {
            return true;
        }
        match parent.trim().parse::<u32>() {
            Ok(parent) if parent > 1 => pid = parent,
            _ => return false,
        }
    }
    false
}

fn is_cmux(program: &str) -> bool {
    program.contains("/cmux.app/Contents/")
}

/// The command the client runs in its place: the dashboard, its lines and exit kept in `out` (written whole, at the
/// end), then the client attached again — to its session, else to the last one.
fn relay_line(otto: &Path, tmux: &Path, socket: &str, session: &str, out: &Path) -> String {
    let q = crate::daemon::quoted;
    let (otto, tmux, socket, out) = (q(&otto.display().to_string()), q(&tmux.display().to_string()), q(socket), out.display().to_string());
    let (part, out) = (q(&format!("{out}.part")), q(&out));
    let target = q(&format!("={session}"));
    format!(
        "unset TMUX TMUX_PANE; printf '%s\\n' 'Setting Otto up in cmux…'; {otto} dashboard >{part} 2>&1; \
         echo \"exit $?\" >>{part}; mv {part} {out}; \
         {tmux} -u -S {socket} has-session -t {target} 2>/dev/null && exec {tmux} -u -S {socket} attach-session -t {target}; \
         exec {tmux} -u -S {socket} attach-session"
    )
}

/// The lines the dashboard printed and its exit code, from what the client kept.
fn outcome(said: &str) -> (String, Option<i32>) {
    let trimmed = said.trim_end_matches('\n');
    match trimmed.rsplit_once('\n').map_or(("", trimmed), |(lines, last)| (lines, last)) {
        (lines, last) if last.starts_with("exit ") => {
            let lines = if lines.is_empty() { String::new() } else { format!("{lines}\n") };
            (lines, last["exit ".len()..].trim().parse().ok())
        }
        _ => (said.to_owned(), None),
    }
}

async fn run(tmux: &Path, socket: &str, args: &[&str]) -> Result<String> {
    let output = Command::from(crate::tmux::command(tmux)).arg("-S").arg(socket).args(args).env_remove("TMUX").kill_on_drop(true).output().await?;
    if !output.status.success() {
        bail!("tmux {}: {}", args.first().unwrap_or(&""), String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(String::from_utf8_lossy(&output.stdout).trim().to_owned())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_dashboard_s_lines_and_exit_are_read_back() {
        assert_eq!(outcome("Sidebar: otto\nChat: a new tab\nexit 0\n"), ("Sidebar: otto\nChat: a new tab\n".to_owned(), Some(0)));
        assert_eq!(outcome("exit 1\n"), (String::new(), Some(1)));
        assert_eq!(outcome("cut short"), ("cut short".to_owned(), None));
    }

    #[test]
    fn cmux_is_known_by_its_app() {
        assert!(is_cmux("/Applications/cmux.app/Contents/MacOS/cmux"));
        assert!(!is_cmux("/bin/zsh"));
        assert!(!is_cmux("tmux"));
    }

    #[test]
    fn the_client_s_line_runs_the_dashboard_then_attaches_again() {
        let line = relay_line(Path::new("/x/otto"), Path::new("/y/tmux"), "/tmp/tmux-501/default", "Otto workers", Path::new("/c/d.out"));
        assert!(line.contains("'/x/otto' dashboard >'/c/d.out.part' 2>&1"), "{line}");
        assert!(line.contains("mv '/c/d.out.part' '/c/d.out'"), "{line}");
        assert!(line.contains("exec '/y/tmux' -u -S '/tmp/tmux-501/default' attach-session -t '=Otto workers'"), "{line}");
        assert!(line.ends_with("exec '/y/tmux' -u -S '/tmp/tmux-501/default' attach-session"), "{line}");
    }

    /// The relay end to end on a private tmux server, its client in a terminal of its own (`script`), a stand-in for
    /// otto: the client runs the line in its place, the file comes back whole, and the client is attached again.
    #[tokio::test]
    async fn a_detached_client_runs_the_line_and_comes_back() {
        let Some(tmux) = crate::paths::program("tmux") else { return };
        let dir = std::env::temp_dir().join(format!("otto-relay-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let socket = dir.join("tmux.sock").display().to_string();
        struct Server(std::path::PathBuf, String, std::path::PathBuf);
        impl Drop for Server {
            fn drop(&mut self) {
                let _ = std::process::Command::new(&self.0).args(["-S", &self.1, "kill-server"]).output();
                let _ = std::fs::remove_dir_all(&self.2);
            }
        }
        let _server = Server(tmux.clone(), socket.clone(), dir.clone());
        let fake = dir.join("otto");
        std::fs::write(&fake, "#!/bin/sh\necho \"Sidebar: $1\"\nexit 0\n").unwrap();
        std::fs::set_permissions(&fake, std::os::unix::fs::PermissionsExt::from_mode(0o755)).unwrap();
        let tmux_run = |args: &[&str]| std::process::Command::new(&tmux).arg("-S").arg(&socket).args(args).env_remove("TMUX").output().unwrap();
        assert!(tmux_run(&["-f", "/dev/null", "new-session", "-d", "-s", "work", "sh"]).status.success());
        let mut script = std::process::Command::new("script");
        if cfg!(target_os = "linux") {
            // util-linux takes the command as one line; the BSD one as arguments after the file.
            let q = crate::daemon::quoted;
            let attach = format!("exec {} -S {} attach-session -t '=work'", q(&tmux.display().to_string()), q(&socket));
            script.args(["-q", "-c", &attach, "/dev/null"]);
        } else {
            script.args(["-q", "/dev/null"]).arg(&tmux).args(["-S", &socket, "attach-session", "-t", "=work"]);
        }
        let mut client = script
            .env("TERM", "xterm-256color")
            .env_remove("TMUX")
            .stdin(std::process::Stdio::piped())
            .stdout(std::process::Stdio::null())
            .spawn()
            .unwrap();
        let clients = || String::from_utf8_lossy(&tmux_run(&["list-clients", "-F", "#{client_name} #{session_name}"]).stdout).trim().to_owned();
        let wait = |what: &dyn Fn() -> bool| {
            for _ in 0..100 {
                if what() {
                    return true;
                }
                std::thread::sleep(Duration::from_millis(100));
            }
            false
        };
        assert!(wait(&|| !clients().is_empty()), "the client attached");
        let name = clients().split(' ').next().unwrap().to_owned();
        let pane = String::from_utf8_lossy(&tmux_run(&["list-panes", "-t", "=work", "-F", "#{pane_id}"]).stdout).trim().to_owned();
        let found = client_of(&tmux, &socket, &pane).await.unwrap();
        assert_eq!((found.name.as_str(), found.session.as_str()), (name.as_str(), "work"));
        assert!(client_of(&tmux, &socket, "%999").await.is_err(), "no client shows a pane not there");
        let out = dir.join("d.out");
        let line = relay_line(&fake, &tmux, &socket, "work", &out);
        assert!(tmux_run(&["detach-client", "-t", &name, "-E", &line]).status.success());
        assert!(wait(&|| out.exists()), "the client ran the line");
        assert_eq!(outcome(&std::fs::read_to_string(&out).unwrap()), ("Sidebar: dashboard\n".to_owned(), Some(0)));
        assert!(wait(&|| clients().ends_with(" work")), "attached again: {}", clients());
        let _ = client.kill();
        let _ = client.wait();
    }
}
