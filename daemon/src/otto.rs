//! The commands of Otto, the assistant, at the terminal: `otto send`, `otto inbox`, `otto assistant`,
//! the leases (`otto lease`, `release`, `queue`) and the secret broker (`otto secret`). Each is a client of the
//! daemon; `otto assistant host` is the window the assistant's session runs in.

use crate::protocol::{Attachment, AttachmentKind};
use crate::socket::{Call, Reply, Request};
use anyhow::{Context, Result, bail};
use std::io::Write;
use std::time::Duration;
use tokio::io::{AsyncBufReadExt, AsyncWriteExt, BufReader};

/// An inline attachment's limit; an APK goes through App Distribution instead.
const TEXT_ATTACHMENT: u64 = 64 * 1024;

pub(crate) async fn done(request: Request) -> Result<String> {
    let mut call = Call::start(&request).await?;
    match call.next().await? {
        Some(Reply::Done { message, queued: None }) => Ok(message),
        Some(Reply::Error { message }) => bail!("{message}"),
        reply => bail!("unexpected reply from the daemon: {reply:?}"),
    }
}

/// `otto command`: a session command by its name, with `key=value` arguments, run as the phone's would be.
pub async fn command(name: String, args: Vec<String>) -> Result<()> {
    let mut map = serde_json::Map::new();
    for arg in args {
        let (key, value) = arg.split_once('=').with_context(|| format!("--arg {arg}: expected key=value"))?;
        map.insert(key.to_owned(), serde_json::Value::String(value.to_owned()));
    }
    println!("{}", done(Request::Command { name, args: map }).await?);
    Ok(())
}

/// `otto send`: the owner's words to Otto, from this Mac — with files, and the session it was run in.
pub async fn send(text: String, attach: Vec<std::path::PathBuf>, task: Option<String>) -> Result<()> {
    let mut attachments = Vec::new();
    for path in attach {
        let name = path.file_name().map(|name| name.to_string_lossy().into_owned()).unwrap_or_default();
        if path.extension().is_some_and(|extension| extension == "apk") {
            attachments.push(crate::apk::upload(&path).await?);
            continue;
        }
        let size = std::fs::metadata(&path).with_context(|| format!("{}", path.display()))?.len();
        if size > TEXT_ATTACHMENT {
            bail!("{} is {size} bytes; files up to 64 KB go inline, APKs through App Distribution", path.display());
        }
        let data = std::fs::read_to_string(&path).with_context(|| format!("{} is not text", path.display()))?;
        attachments.push(Attachment { name, kind: AttachmentKind::Text, release: None, package_name: None, data: Some(data), path: None });
    }
    let session_id = std::env::var("CLAUDE_CODE_SESSION_ID").ok().filter(|id| !id.is_empty());
    let source = hostname();
    println!("{}", done(Request::Tell { text, task_id: task, source, session_id, attachments, reply_to: None, profile: None }).await?);
    Ok(())
}

/// `otto status`: how the session this runs in stands, said by its agent.
pub async fn status(word: &str, about: Option<String>) -> Result<()> {
    let Some(status) = crate::protocol::AgentStatus::named(word) else {
        bail!("no status {word}: idle, in-progress, waiting, pending or done");
    };
    let session_id = std::env::var("CLAUDE_CODE_SESSION_ID").ok().filter(|id| !id.is_empty());
    let session_id = session_id.context("no Claude Code session runs this: its agent says its status")?;
    println!("{}", done(Request::Say { session_id, status, about }).await?);
    Ok(())
}

/// `otto attach`: a file handed to the owner, read and checked here, where the terminal may read it.
pub async fn attach(path: std::path::PathBuf, task: Option<String>, title: Option<String>) -> Result<()> {
    let cwd = std::env::current_dir().map(|directory| directory.to_string_lossy().into_owned()).unwrap_or_default();
    let request = crate::daemon::outgoing::request(&path, title, task, &cwd)?;
    println!("{}", done(request).await?);
    Ok(())
}

fn hostname() -> String {
    let named = |program: &str, arguments: &[&str]| {
        let output = std::process::Command::new(program).args(arguments).output().ok().filter(|output| output.status.success())?;
        Some(String::from_utf8_lossy(&output.stdout).trim().to_owned()).filter(|name| !name.is_empty())
    };
    let mac = || named("scutil", &["--get", "ComputerName"]);
    let system = || named("hostname", &[]);
    let name = if cfg!(target_os = "macos") { mac().or_else(system) } else { system() };
    name.unwrap_or_else(|| if cfg!(target_os = "macos") { "a Mac".to_owned() } else { "a computer".to_owned() })
}

/// `otto inbox`: Otto's reports to this Mac, the newest last.
pub fn inbox(all: bool) -> Result<()> {
    let directory = crate::paths::config_dir().join("inbox");
    let mut files: Vec<_> = std::fs::read_dir(&directory).map(|entries| entries.flatten().map(|entry| entry.path()).collect()).unwrap_or_default();
    files.sort();
    if files.is_empty() {
        println!("No reports from Otto.");
        return Ok(());
    }
    let shown = if all { &files[..] } else { &files[files.len().saturating_sub(5)..] };
    for file in shown {
        println!("{}\n", std::fs::read_to_string(file)?.trim_end());
    }
    if !all && files.len() > shown.len() {
        println!("({} older in {}; `otto inbox --all`)", files.len() - shown.len(), directory.display());
    }
    Ok(())
}

/// `otto assistant <action>`; `enable` writes `assistant.json` and restarts the daemon, `mode` changes how Otto runs.
#[allow(clippy::too_many_arguments, reason = "the command's flags, passed on from its single caller")]
pub async fn assistant(
    action: String,
    value: Option<String>,
    alias: String,
    model: String,
    effort: String,
    cwd: String,
    permissions: crate::daemon::assistant::Permissions,
    mode: crate::daemon::assistant::Mode,
    local: bool,
) -> Result<()> {
    match action.as_str() {
        "mode" => {
            use clap::ValueEnum;
            let value = value.context("`otto assistant mode tui` or `otto assistant mode stream`")?;
            let mode = crate::daemon::assistant::Mode::from_str(&value, true).map_err(|_| anyhow::anyhow!("no mode {value}: tui or stream"))?;
            let path = crate::daemon::assistant::config_path();
            let mut config: serde_json::Value = serde_json::from_slice(&std::fs::read(&path).with_context(|| {
                format!("Otto runs on no Mac here ({} is missing): `otto assistant enable` first", path.display())
            })?)?;
            config["mode"] = serde_json::to_value(mode)?;
            crate::paths::write_atomic(&path, (serde_json::to_string_pretty(&config)? + "\n").as_bytes())?;
            println!("{}: mode {value}", path.display());
            restart_daemon()?;
            println!("The daemon restarts; `otto chat` opens Otto's {}.", if value == "tui" { "window" } else { "drawn chat" });
        }
        "enable" => {
            let mut config = serde_json::json!({ "alias": alias, "model": model, "effort": effort, "cwd": cwd, "permissions": permissions, "mode": mode });
            if local {
                config["local"] = true.into();
            }
            let path = crate::daemon::assistant::config_path();
            std::fs::create_dir_all(path.parent().context("no config dir")?)?;
            crate::paths::write_atomic(&path, (serde_json::to_string_pretty(&config)? + "\n").as_bytes())?;
            println!("{}: written", path.display());
            restart_daemon()?;
            if local {
                println!("A local Otto: its chat stays on this Mac (`otto chat`); `otto send` still reaches the home Otto.");
            }
            println!("The daemon restarts with Otto; `otto assistant status` in a moment.");
        }
        "disable" => {
            let path = crate::daemon::assistant::config_path();
            if path.exists() {
                std::fs::remove_file(&path)?;
            }
            restart_daemon()?;
            println!("Otto no longer runs on this Mac.");
        }
        "host" => return host().await,
        action => println!("{}", done(Request::Assistant { action: action.to_owned() }).await?),
    }
    Ok(())
}

fn restart_daemon() -> Result<()> {
    crate::install::restart_daemon()
}

/// `otto assistant host`: runs Claude Code for Otto as the daemon says — in a tmux window, so the session has the
/// terminal's permissions (the vault in `~/Documents`). Under `stream` it carries Claude Code's stdin and stdout over
/// the socket and ends it when the daemon goes; under `tui` Claude Code runs on this window's own terminal
/// (`assistant::window`).
async fn host() -> Result<()> {
    use crate::daemon::assistant::window;
    let request = Request::AssistantHost { running: false, tmux: crate::tmux::Pane::from_env() };
    let (mut from_daemon, mut to_daemon) = Call::start(&request).await?.split();
    let first = from_daemon.next_line().await?.context("the daemon closed the connection")?;
    if let Ok(window::Control::Leave) = serde_json::from_str(&first) {
        println!("Otto runs in no window on this Mac.");
        return Ok(());
    }
    let start: Reply = serde_json::from_str(&first).with_context(|| format!("the daemon did not say what to run: {first}"))?;
    if let Reply::HostStart { window: true, .. } = &start {
        return window::host((from_daemon, to_daemon), start).await;
    }
    let Reply::HostStart { program, mut args, env, cwd, .. } = start else {
        bail!("the daemon did not say what to run: {first}");
    };
    // A new session's: kept for its resumes, whose system prompt stays the one it started with. A resume's came filled.
    if let Some(vault) = crate::daemon::assistant::fill_vault(&mut args, std::path::Path::new(&cwd), true) {
        let path = crate::daemon::assistant::vault_prompt_path();
        if let Err(error) = crate::paths::write_atomic(&path, vault.as_bytes()) {
            eprintln!("{}: {error}", path.display());
        }
    }
    println!("Otto's session — this window carries it; closing it restarts it.\n{program} in {cwd}");
    let mut child = tokio::process::Command::new(&program)
        .args(&args)
        // Not set by `env` for the default account, and this terminal may have one of its own.
        .env_remove("CLAUDE_CONFIG_DIR")
        .envs(env)
        .current_dir(&cwd)
        .stdin(std::process::Stdio::piped())
        .stdout(std::process::Stdio::piped())
        .stderr(std::process::Stdio::inherit())
        .kill_on_drop(true)
        .spawn()
        .with_context(|| format!("starting {program}"))?;
    let mut stdin = child.stdin.take().context("no stdin")?;
    let stdout = child.stdout.take().context("no stdout")?;
    let mut input = tokio::spawn(async move {
        while let Ok(Some(line)) = from_daemon.next_line().await {
            if stdin.write_all(format!("{line}\n").as_bytes()).await.is_err() {
                break;
            }
        }
        // The daemon closed: closing stdin ends the session.
    });
    let mut output = BufReader::new(stdout).lines();
    let carry = async {
        while let Ok(Some(line)) = output.next_line().await {
            if to_daemon.write_all(format!("{line}\n").as_bytes()).await.is_err() {
                break;
            }
        }
    };
    tokio::select! {
        () = carry => input.abort(),
        // The daemon went (it restarted): this session is no longer anyone's, and must not run on beside the next.
        _ = &mut input => {}
    }
    // Ended, else killed as the host goes (`kill_on_drop`).
    let _ = tokio::time::timeout(Duration::from_secs(10), child.wait()).await;
    Ok(())
}

/// `otto lease <kind>`: prints the device's serial, the port or `build`; `--wait` tries until it gets one.
pub async fn lease(kind: String, holder: Option<String>, wait: bool) -> Result<()> {
    let holder = holder.unwrap_or_else(default_holder);
    loop {
        match done(lease_request("acquire", kind.clone(), holder.clone(), None)).await {
            Ok(id) => {
                println!("{id}");
                return Ok(());
            }
            Err(error) if wait && format!("{error:#}").starts_with("busy") => {
                eprintln!("otto: {error:#}; waiting");
                tokio::time::sleep(Duration::from_secs(20)).await;
            }
            Err(error) => return Err(error),
        }
    }
}

/// A lease request with who asks: the task this shell runs for (`OTTO_TASK`), its folder and that folder's project.
fn lease_request(action: &str, kind: String, holder: String, id: Option<String>) -> Request {
    let cwd = std::env::current_dir().ok().map(|directory| directory.to_string_lossy().into_owned());
    Request::Lease {
        action: action.to_owned(),
        kind,
        holder,
        id,
        task: std::env::var("OTTO_TASK").ok().filter(|task| !task.is_empty()),
        project: cwd.as_deref().map(crate::project::name).filter(|project| !project.is_empty()),
        cwd,
    }
}

/// The holder of a lease taken from a shell: the session, else the nearest process above that outlives one command —
/// freed when it ends.
fn default_holder() -> String {
    match std::env::var("CLAUDE_CODE_SESSION_ID").ok().filter(|id| !id.is_empty()) {
        Some(session) => format!("session:{session}"),
        None => format!("pid:{}", long_lived(std::os::unix::process::parent_id(), parent_and_command)),
    }
}

/// From `pid` upwards, past every shell that runs one command (`sh -c …`, a tool call's) and ends with it; `of` names
/// a process's parent and its command line. Never the first process, which holds nothing for good.
fn long_lived(mut pid: u32, of: impl Fn(u32) -> Option<(u32, String)>) -> u32 {
    for _ in 0..16 {
        match of(pid) {
            Some((parent, command)) if parent > 1 && runs_one_command(&command) => pid = parent,
            _ => break,
        }
    }
    pid
}

fn runs_one_command(command: &str) -> bool {
    let mut words = command.split_whitespace();
    let program = words.next().unwrap_or_default().rsplit('/').next().unwrap_or_default().trim_start_matches('-');
    if !["sh", "bash", "zsh", "dash", "ksh", "fish"].contains(&program) {
        return false;
    }
    // Its options, up to the first word that is none: `-c`, alone or among others (`-lc`). `-o` takes a word.
    while let Some(word) = words.next() {
        if word == "-o" {
            words.next();
        } else if word.starts_with('-') && !word.starts_with("--") {
            if word.contains('c') {
                return true;
            }
        } else if !word.starts_with("--") {
            break;
        }
    }
    false
}

/// A process's parent and command line, as `ps` says them.
fn parent_and_command(pid: u32) -> Option<(u32, String)> {
    let output = std::process::Command::new("ps").args(["-o", "ppid=", "-o", "command=", "-p", &pid.to_string()]).output().ok()?;
    let line = String::from_utf8_lossy(&output.stdout);
    let (parent, command) = line.trim().split_once(char::is_whitespace)?;
    Some((parent.parse().ok()?, command.trim().to_owned()))
}

pub async fn release(id: String) -> Result<()> {
    println!("{}", done(lease_request("release", String::new(), String::new(), Some(id))).await?);
    Ok(())
}

pub async fn leases() -> Result<()> {
    println!("{}", done(lease_request("list", String::new(), String::new(), None)).await?);
    Ok(())
}

/// `otto queue -- <command>`: runs the command once the build slot is free, holding it meanwhile.
pub async fn queue(command: Vec<String>) -> Result<std::process::ExitCode> {
    let (program, args) = command.split_first().context("which command")?;
    let holder = format!("pid:{}", std::process::id());
    loop {
        match done(lease_request("acquire", "build".into(), holder.clone(), None)).await {
            Ok(_) => break,
            Err(error) if format!("{error:#}").starts_with("busy") => {
                eprintln!("otto: {error:#}; waiting");
                tokio::time::sleep(Duration::from_secs(std::env::var("OTTO_QUEUE_POLL").ok().and_then(|secs| secs.parse().ok()).unwrap_or(15))).await;
            }
            Err(error) => return Err(error),
        }
    }
    let status = std::process::Command::new(program).args(args).status();
    let _ = done(lease_request("release", String::new(), String::new(), Some("build".into()))).await;
    let status = status.with_context(|| format!("running {program}"))?;
    Ok(std::process::ExitCode::from(status.code().unwrap_or(1).clamp(0, 255) as u8))
}

/// `otto secret <action>`.
pub async fn secret(action: String, names: Vec<String>, command: Vec<String>) -> Result<std::process::ExitCode> {
    match action.as_str() {
        "login" => {
            // The personal vault; `bw` elsewhere on this Mac may be logged in to another server.
            let server = names.first().map_or("https://vault.bitwarden.com", String::as_str);
            let dir = crate::paths::bitwarden_dir();
            std::fs::create_dir_all(&dir)?;
            if !bitwarden(&["config", "server", server])?.success() {
                bail!("bw config server {server} failed");
            }
            eprintln!("Log in to the Bitwarden account on {server} Otto uses; the session key goes to the daemon only.");
            let bw = crate::paths::program("bw").context("the Bitwarden CLI (`bw`) is not installed: brew install bitwarden-cli")?;
            // `--raw`: the session key on stdout, captured here, never printed.
            let output = std::process::Command::new(&bw)
                .env("BITWARDENCLI_APPDATA_DIR", &dir)
                .args(["login", "--raw"])
                .stdin(std::process::Stdio::inherit())
                .stderr(std::process::Stdio::inherit())
                .output()?;
            if !output.status.success() {
                bail!("bw login failed");
            }
            let key = String::from_utf8(output.stdout)?.trim().to_owned();
            println!("{}", done(Request::Secret { action: "session".into(), names: Vec::new(), command: key, holder: String::new() }).await?);
        }
        "unlock" => {
            let bw = crate::paths::program("bw").context("the Bitwarden CLI (`bw`) is not installed: brew install bitwarden-cli")?;
            let status = std::process::Command::new(&bw).env("BITWARDENCLI_APPDATA_DIR", crate::paths::bitwarden_dir()).arg("status").output()?;
            if String::from_utf8_lossy(&status.stdout).contains("\"unauthenticated\"") {
                bail!("Otto's Bitwarden is not logged in: `otto secret login [server]` first (default https://vault.bitwarden.com)");
            }
            let mut unlock = std::process::Command::new(&bw);
            unlock.env("BITWARDENCLI_APPDATA_DIR", crate::paths::bitwarden_dir()).args(["unlock", "--raw"]);
            if std::io::IsTerminal::is_terminal(&std::io::stdin()) {
                eprintln!("Bitwarden master password is asked by `bw`; the session key goes to the daemon only.");
                unlock.stdin(std::process::Stdio::inherit());
            } else {
                // No terminal to type into (`!` in Claude Code, a script): a hidden-answer dialog asks, and the
                // password reaches `bw` through this process's environment only.
                let password = ask_password()?;
                unlock.args(["--passwordenv", "OTTO_BW_PASSWORD"]).env("OTTO_BW_PASSWORD", password).stdin(std::process::Stdio::null());
            }
            let output = unlock.stderr(std::process::Stdio::inherit()).output()?;
            if !output.status.success() {
                bail!("bw unlock failed");
            }
            let key = String::from_utf8(output.stdout)?.trim().to_owned();
            let _ = std::process::Command::new(&bw)
                .env("BITWARDENCLI_APPDATA_DIR", crate::paths::bitwarden_dir())
                .args(["sync", "--session", &key])
                .stdout(std::process::Stdio::null())
                .status();
            println!("{}", done(Request::Secret { action: "session".into(), names: Vec::new(), command: key, holder: String::new() }).await?);
        }
        "lock" | "list" => println!("{}", done(Request::Secret { action, names: Vec::new(), command: String::new(), holder: String::new() }).await?),
        "run" => {
            let (program, args) = command.split_first().context("`otto secret run <name>… -- <command>`")?;
            let request = Request::Secret { action: "run".into(), names, command: command.join(" "), holder: default_holder() };
            let mut call = Call::start(&request).await?;
            let env = match call.next().await? {
                Some(Reply::Secrets { env }) => env,
                Some(Reply::Error { message }) => bail!("{message}"),
                reply => bail!("unexpected reply from the daemon: {reply:?}"),
            };
            let status = std::process::Command::new(program).args(args).envs(env).status().with_context(|| format!("running {program}"))?;
            return Ok(std::process::ExitCode::from(status.code().unwrap_or(1).clamp(0, 255) as u8));
        }
        action => bail!("no action {action}: login, unlock, lock, list, run"),
    }
    let _ = std::io::stdout().flush();
    Ok(std::process::ExitCode::SUCCESS)
}

/// `bw` with Otto's own data directory, at the terminal.
fn bitwarden(args: &[&str]) -> Result<std::process::ExitStatus> {
    let bw = crate::paths::program("bw").context("the Bitwarden CLI (`bw`) is not installed: brew install bitwarden-cli")?;
    Ok(std::process::Command::new(bw).env("BITWARDENCLI_APPDATA_DIR", crate::paths::bitwarden_dir()).args(args).status()?)
}

/// The Bitwarden master password from a dialog with a hidden answer: macOS's, or `zenity`'s or `kdialog`'s on Linux.
fn ask_password() -> Result<String> {
    let script = r#"text returned of (display dialog "Bitwarden master password for Otto" default answer "" with hidden answer with title "Otto" with icon caution)"#;
    let output = if cfg!(target_os = "macos") {
        std::process::Command::new("osascript").args(["-e", script]).output()?
    } else if let Some(zenity) = crate::paths::program("zenity") {
        std::process::Command::new(zenity).args(["--password", "--title=Otto"]).output()?
    } else if let Some(kdialog) = crate::paths::program("kdialog") {
        std::process::Command::new(kdialog).args(["--password", "Bitwarden master password for Otto", "--title", "Otto"]).output()?
    } else {
        bail!("no dialog to ask the password in (install zenity or kdialog), and no terminal: run `otto secret unlock` in a terminal");
    };
    if !output.status.success() {
        bail!("no password given");
    }
    let password = String::from_utf8(output.stdout)?.trim_end_matches('\n').to_owned();
    if password.is_empty() {
        bail!("no password given");
    }
    Ok(password)
}

/// `otto action post <card.json>`: a card as Otto would ask for it, without Otto; `otto action status <actionId>`.
pub async fn action(action: String, target: String) -> Result<()> {
    let (name, args) = match action.as_str() {
        "post" => {
            let text = std::fs::read_to_string(&target).with_context(|| format!("reading {target}"))?;
            ("action_request", serde_json::from_str(&text).with_context(|| format!("{target} is not JSON"))?)
        }
        "status" => ("action_status", serde_json::json!({ "actionId": target })),
        action => bail!("no action {action}: post <card.json>, status <actionId>"),
    };
    println!("{}", done(Request::Tool { name: name.to_owned(), args }).await?);
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_lease_from_a_tool_call_s_shell_is_held_by_what_outlives_it() {
        let processes = |pid: u32| {
            let (parent, command) = match pid {
                40 => (30, "/bin/zsh -c source /tmp/snapshot && eval 'otto lease android'"),
                30 => (20, "bash -o pipefail -lc make lease"),
                20 => (10, "claude --model opus"),
                10 => (1, "-zsh"),
                50 => (10, "bash ./build.sh -c"),
                60 => (1, "sh -c otto lease android"),
                _ => return None,
            };
            Some((parent, command.to_owned()))
        };
        assert_eq!(long_lived(40, processes), 20);
        // A terminal's shell and a script outlive their commands.
        assert_eq!((long_lived(10, processes), long_lived(50, processes)), (10, 50));
        // Never the first process; one that cannot be read stays.
        assert_eq!((long_lived(60, processes), long_lived(99, processes)), (60, 99));
        let own = parent_and_command(std::process::id()).expect("ps names this process");
        assert_eq!(own.0, std::os::unix::process::parent_id());
    }
}
