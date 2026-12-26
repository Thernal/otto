//! `otto install` / `uninstall`: the daemon's service — a LaunchAgent on a Mac, a `systemd --user` unit on Linux and in
//! WSL2 (the Windows desktop app reaches that daemon over the loopback link) — and in every Claude Code alias otto's hooks, status
//! line and permission (`~/.claude-<alias>/settings.json`) and its MCP server (the alias's `.claude.json`). Only
//! otto's own entries are added or removed; every other key and hook is kept as it is, in its order, and a status
//! line of the owner's own is left alone. The install also fetches whisper.cpp's model for `transcribe` and
//! MMS-TTS for `tts` once, and brings Otto's skills in every alias forward with the binary (`src/skills.rs`).

use anyhow::{Context, Result, bail};
use serde_json::{Value, json};
use std::path::{Path, PathBuf};
use std::process::Command;
use std::time::Duration;

fn label() -> String {
    label_of(&crate::paths::own_name())
}

fn label_of(name: &str) -> String {
    format!("io.thernal.{name}.daemon")
}
/// The same daemon as a `systemd --user` unit.
fn unit_name() -> String {
    format!("{}-daemon.service", crate::paths::own_name())
}
/// Where whisper.cpp's models are published.
const WHISPER_MODELS: &str = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main";
/// otto's MCP server, as every alias registers it; its tools are `mcp__otto__*`.
const MCP_NAME: &str = "otto";
/// What a session may call without a prompt: the MCP server, whose tools reach only the owner's phone, and the command
/// its agent says its status with.
const PERMISSIONS: [&str; 2] = ["mcp__otto", "Bash(otto status:*)"];

/// The hooks otto answers, with Claude Code's timeout for each in seconds: `PermissionRequest` and `Stop`
/// outlast `otto hook`'s wait for their ask. Grows with the phases; an install drops otto's entries for
/// events no longer here.
const HOOKS: [(&str, u64); 8] = [
    ("Notification", 10),
    ("PermissionRequest", crate::daemon::ASK_WAIT.as_secs() + 30),
    ("Stop", crate::daemon::REPLY_WAIT.as_secs() + 30),
    ("StopFailure", 10),
    ("SessionStart", 10),
    ("UserPromptSubmit", 10),
    ("PreToolUse", 10),
    ("SessionEnd", 10),
];

fn home() -> PathBuf {
    std::env::var_os("HOME").map(PathBuf::from).unwrap_or_default()
}

fn plist_path() -> PathBuf {
    home().join("Library/LaunchAgents").join(format!("{}.plist", label()))
}

/// `$XDG_CONFIG_HOME/systemd/user/otto-daemon.service`, else under `~/.config`.
fn unit_path() -> PathBuf {
    unit_path_in(&home(), std::env::var_os("XDG_CONFIG_HOME").map(PathBuf::from))
}

fn unit_path_in(home: &Path, xdg_config: Option<PathBuf>) -> PathBuf {
    xdg_config.filter(|dir| dir.is_absolute()).unwrap_or_else(|| home.join(".config")).join("systemd/user").join(unit_name())
}

/// The daemon's log: where the platform keeps logs (`paths::log_dir`).
fn log_path() -> PathBuf {
    crate::paths::daemon_log()
}

/// A path as systemd's `ExecStart=` takes it: double-quoted, `\` and `"` escaped, `%` doubled (a specifier).
fn systemd_quote(path: &Path) -> String {
    let text = path.display().to_string().replace('\\', "\\\\").replace('"', "\\\"").replace('%', "%%");
    format!("\"{text}\"")
}

/// The `systemd --user` unit: the same daemon, restarted ten seconds after it stops, its output in `log`.
fn unit(binary: &Path, log: &Path, instance: Option<&str>) -> String {
    let environment = instance.map_or_else(String::new, |name| format!("Environment=OTTO_INSTANCE={name}\n"));
    format!(
        "[Unit]\nDescription=Otto daemon\nAfter=network-online.target\n\n[Service]\n{environment}ExecStart={} daemon\nRestart=always\n\
         RestartSec=10\nStandardOutput=append:{}\nStandardError=append:{}\n\n[Install]\nWantedBy=default.target\n",
        systemd_quote(binary),
        log.display().to_string().replace('%', "%%"),
        log.display().to_string().replace('%', "%%"),
    )
}

fn systemctl(arguments: &[&str]) -> Result<std::process::Output> {
    let output = Command::new("systemctl").arg("--user").args(arguments).output().context(
        "running `systemctl --user`: this needs systemd (in WSL2: `systemd=true` under `[boot]` in /etc/wsl.conf, then `wsl --shutdown`)",
    )?;
    Ok(output)
}

fn systemctl_ok(arguments: &[&str]) -> Result<()> {
    let output = systemctl(arguments)?;
    if !output.status.success() {
        bail!("`systemctl --user {}` failed: {}", arguments.join(" "), String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(())
}

/// Restarts the daemon through the platform's service: `otto assistant enable` and `disable` need it.
pub fn restart_daemon() -> Result<()> {
    if cfg!(target_os = "macos") {
        let uid = Command::new("id").arg("-u").output()?;
        let service = format!("gui/{}/{}", String::from_utf8_lossy(&uid.stdout).trim(), label());
        if !Command::new("launchctl").args(["kickstart", "-k", &service]).status()?.success() {
            bail!("launchctl kickstart {service} failed; is the daemon installed (`otto install`)?");
        }
        Ok(())
    } else {
        systemctl_ok(&["restart", &unit_name()]).context("is the daemon installed (`otto install`)?")
    }
}

/// Every alias's config directory.
fn alias_dirs() -> Result<Vec<PathBuf>> {
    Ok(crate::accounts::config_dirs()?.into_iter().map(|(_, dir)| dir).collect())
}

/// A hook command is otto's when it runs an `otto` binary's `hook` subcommand.
fn is_otto(hook: &Value) -> bool {
    runs(hook, "hook ")
}

/// Whether the entry's command runs a `otto` binary's `subcommand`.
fn runs(entry: &Value, subcommand: &str) -> bool {
    entry.get("command").and_then(Value::as_str).is_some_and(|command| {
        command.contains(&format!("otto' {subcommand}")) || command.contains(&format!("otto {subcommand}"))
    })
}

/// What `settings` lacks of otto's hooks: each event with no hook of otto's, and each program one runs that is not
/// there. Empty when they are installed.
pub fn missing_hooks(settings: &Value) -> Vec<String> {
    let mut missing = Vec::new();
    for (event, _) in HOOKS {
        let groups = settings.pointer(&format!("/hooks/{event}")).and_then(Value::as_array);
        let ours = groups
            .into_iter()
            .flatten()
            .filter_map(|group| group.get("hooks").and_then(Value::as_array))
            .flatten()
            .find(|hook| runs(hook, &format!("hook {event}")));
        let Some(command) = ours.and_then(|hook| hook.get("command")?.as_str()) else {
            missing.push(format!("no {event} hook"));
            continue;
        };
        let program = command.rsplit_once(" hook ").map_or(command, |(program, _)| program);
        let program = program.trim_matches('\'').replace(r"'\''", "'");
        let gone = format!("{program} is not there");
        if Path::new(&program).is_absolute() && !Path::new(&program).is_file() && !missing.contains(&gone) {
            missing.push(gone);
        }
    }
    missing
}

fn quote(path: &Path) -> String {
    format!("'{}'", path.display().to_string().replace('\'', r"'\''"))
}

/// `settings` with otto's hooks set to `HOOKS`, its status line and its permission (`binary` given), or all of
/// them removed (`None`).
fn with_hooks(mut settings: Value, binary: Option<&Path>) -> Result<Value> {
    let Some(root) = settings.as_object_mut() else { bail!("not a JSON object") };
    let hooks = root.entry("hooks").or_insert_with(|| json!({}));
    let Some(hooks) = hooks.as_object_mut() else { bail!("`hooks` is not an object") };
    // Drop otto's entries everywhere, then the groups and events they leave empty.
    for groups in hooks.values_mut() {
        let Some(groups) = groups.as_array_mut() else { continue };
        for group in groups.iter_mut() {
            if let Some(list) = group.get_mut("hooks").and_then(Value::as_array_mut) {
                list.retain(|hook| !is_otto(hook));
            }
        }
        groups.retain(|group| group.get("hooks").and_then(Value::as_array).is_none_or(|list| !list.is_empty()));
    }
    hooks.retain(|_, groups| groups.as_array().is_none_or(|groups| !groups.is_empty()));
    if let Some(binary) = binary {
        for (event, timeout) in HOOKS {
            let command = format!("{} hook {event}", quote(binary));
            let group = json!({ "hooks": [{ "type": "command", "command": command, "timeout": timeout }] });
            let groups = hooks.entry(event).or_insert_with(|| json!([]));
            groups.as_array_mut().context("a hook event is not an array")?.push(group);
        }
    }
    if hooks.is_empty() {
        root.remove("hooks");
    }
    let is_ours = |line: &Value| runs(line, "statusline");
    match binary {
        Some(binary) if root.get("statusLine").is_none_or(is_ours) => {
            let command = format!("{} statusline", quote(binary));
            root.insert("statusLine".to_owned(), json!({ "type": "command", "command": command, "padding": 0 }));
        }
        None if root.get("statusLine").is_some_and(is_ours) => {
            root.remove("statusLine");
        }
        _ => {}
    }
    let permissions = root.entry("permissions").or_insert_with(|| json!({}));
    let Some(permissions) = permissions.as_object_mut() else { bail!("`permissions` is not an object") };
    let allow = permissions.entry("allow").or_insert_with(|| json!([]));
    let Some(allow) = allow.as_array_mut() else { bail!("`permissions.allow` is not an array") };
    allow.retain(|rule| !PERMISSIONS.iter().any(|ours| rule == ours));
    if binary.is_some() {
        allow.extend(PERMISSIONS.map(|ours| json!(ours)));
    }
    if allow.is_empty() {
        permissions.remove("allow");
    }
    if permissions.is_empty() {
        root.remove("permissions");
    }
    Ok(settings)
}

/// otto's MCP server as `claude mcp add-json` takes it.
fn mcp_server(binary: &Path) -> Value {
    json!({ "type": "stdio", "command": binary.display().to_string(), "args": ["mcp"] })
}

/// otto's MCP server in the alias at `dir`, as its `.claude.json` holds it (the user scope).
fn registered_mcp(dir: &Path) -> Option<Value> {
    let config: Value = serde_json::from_slice(&std::fs::read(crate::accounts::claude_json(dir)).ok()?).ok()?;
    config.get("mcpServers")?.get(MCP_NAME).cloned()
}

/// Whether the registered entry runs what `wanted` runs; Claude Code adds keys of its own (`env`).
fn runs_the_same(registered: Option<&Value>, wanted: Option<&Value>) -> bool {
    match (registered, wanted) {
        (None, None) => true,
        (Some(registered), Some(wanted)) => {
            registered["command"] == wanted["command"] && registered["args"] == wanted["args"]
        }
        _ => false,
    }
}

/// Registers otto's MCP server in the alias at `dir` (`binary` given) or removes it, through `claude mcp`:
/// Claude Code rewrites `.claude.json` while it runs, so only its own writer touches the file.
fn update_mcp(dir: &Path, binary: Option<&Path>, dry_run: bool) -> Result<bool> {
    let registered = registered_mcp(dir);
    let wanted = binary.map(mcp_server);
    if runs_the_same(registered.as_ref(), wanted.as_ref()) {
        return Ok(false);
    }
    if dry_run {
        return Ok(true);
    }
    if registered.is_some() {
        claude_mcp(dir, &["remove", "--scope", "user", MCP_NAME])?;
    }
    if let Some(wanted) = wanted {
        claude_mcp(dir, &["add-json", "--scope", "user", MCP_NAME, &wanted.to_string()])?;
    }
    Ok(true)
}

fn claude_mcp(dir: &Path, arguments: &[&str]) -> Result<()> {
    let mut command = Command::new(crate::paths::claude());
    match crate::accounts::config_env(dir) {
        Some(dir) => command.env("CLAUDE_CONFIG_DIR", dir),
        None => command.env_remove("CLAUDE_CONFIG_DIR"),
    };
    let output = command
        .arg("mcp")
        .args(arguments)
        .output()
        .context("running `claude mcp`: is Claude Code on the PATH?")?;
    if !output.status.success() {
        bail!("`claude mcp {}` failed: {}", arguments[0], String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(())
}

/// Updates the alias at `dir`: its settings, then its MCP server — a failure of which is only reported, since the
/// hooks work without it.
fn update_alias(dir: &Path, binary: Option<&Path>, dry_run: bool) -> Result<()> {
    let mode = if dry_run { "would update" } else { "updated" };
    let settings = dir.join("settings.json");
    let changed = update_settings(&settings, binary, dry_run)?;
    let unchanged = if binary.is_some() { "already current" } else { "no otto hooks" };
    println!("{}: {}", settings.display(), if changed { mode } else { unchanged });
    let config = crate::accounts::claude_json(dir);
    match update_mcp(dir, binary, dry_run) {
        Ok(true) => println!("{}: MCP server {MCP_NAME} {mode}", config.display()),
        Ok(false) => {}
        Err(error) => eprintln!("warning: {}: MCP server {MCP_NAME}: {error:#}", config.display()),
    }
    Ok(())
}

/// Rewrites `path` with otto's hooks set or removed; keeps the first original as `settings.json.otto-backup`.
fn update_settings(path: &Path, binary: Option<&Path>, dry_run: bool) -> Result<bool> {
    let (text, is_new) = match std::fs::read_to_string(path) {
        // An account listed in `daemon.json` that Claude Code has kept no settings for yet.
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => ("{}".to_owned(), true),
        read => (read?, false),
    };
    let before: Value = serde_json::from_str(&text).with_context(|| format!("parsing {}", path.display()))?;
    let after = with_hooks(before.clone(), binary)?;
    if after == before {
        return Ok(false);
    }
    if !dry_run {
        let backup = path.with_extension("json.otto-backup");
        if !is_new && !backup.exists() {
            std::fs::copy(path, &backup)?;
        }
        let temporary = path.with_extension("json.otto-tmp");
        std::fs::write(&temporary, serde_json::to_string_pretty(&after)? + "\n")?;
        std::fs::rename(&temporary, path)?;
    }
    Ok(true)
}

/// `instance`: another Otto's name, which its daemon is told in its environment.
fn plist(binary: &Path, log: &Path, instance: Option<&str>) -> String {
    let escape = |path: &Path| path.display().to_string().replace('&', "&amp;").replace('<', "&lt;");
    let (label, environment) = (label_of(&crate::paths::named(instance)), instance.map_or_else(String::new, |name| {
        format!("\n    <key>EnvironmentVariables</key>\n    <dict>\n        <key>OTTO_INSTANCE</key>\n        <string>{name}</string>\n    </dict>")
    }));
    format!(
        r#"<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>Label</key>
    <string>{label}</string>{environment}
    <key>ProgramArguments</key>
    <array>
        <string>{}</string>
        <string>daemon</string>
    </array>
    <key>RunAtLoad</key>
    <true/>
    <key>KeepAlive</key>
    <true/>
    <key>ThrottleInterval</key>
    <integer>10</integer>
    <key>StandardOutPath</key>
    <string>{}</string>
    <key>StandardErrorPath</key>
    <string>{}</string>
</dict>
</plist>
"#,
        escape(binary),
        escape(log),
        escape(log)
    )
}

fn launchctl(arguments: &[&str]) -> Result<bool> {
    Ok(Command::new("launchctl").args(arguments).output()?.status.success())
}

fn domain() -> Result<String> {
    let uid = Command::new("id").arg("-u").output()?;
    Ok(format!("gui/{}", String::from_utf8(uid.stdout)?.trim()))
}

pub fn install(dry_run: bool, no_start: bool) -> Result<()> {
    let binary = std::env::current_exe()?.canonicalize()?;
    let instance = crate::paths::instance();
    if instance.is_some() && crate::daemon::settings().accounts.is_empty() {
        bail!(
            "another Otto works only in the accounts named for it: write {{ \"accounts\": {{ \"<name>\": \"~/.claude-<name>\" }} }} in {}",
            crate::paths::config_dir().join("daemon.json").display()
        );
    }
    if binary.components().any(|part| part.as_os_str() == "target") {
        eprintln!(
            "warning: {} is a build output; `cargo install --path .` and run that binary's install instead, \
             or a `cargo clean` breaks the hooks",
            binary.display()
        );
    }
    // First: the daemon this install starts must already be the signed build, which the Keychain gives its keys.
    crate::signing::for_install(&binary, dry_run)?;
    let mode = if dry_run { "would update" } else { "updated" };
    for dir in alias_dirs()? {
        update_alias(&dir, Some(&binary), dry_run)?;
    }
    // Otto's skills go with the binary: brought forward from this repo by skill-manager in every alias.
    crate::skills::keep_current(&crate::accounts::config_dirs()?, dry_run);
    if let Err(error) = whisper(dry_run) {
        eprintln!("warning: {error:#}; `transcribe` fails until it is there");
    }
    if let Err(error) = mms(dry_run) {
        eprintln!("warning: {error:#}; `tts` needs an Azure key until it is there");
    }

    let log = log_path();
    let (path, content) = if cfg!(target_os = "macos") { (plist_path(), plist(&binary, &log, instance.as_deref())) } else { (unit_path(), unit(&binary, &log, instance.as_deref())) };
    let current = std::fs::read_to_string(&path).unwrap_or_default();
    println!("{}: {}", path.display(), if current == content { "already current" } else { mode });
    if dry_run {
        return Ok(());
    }
    std::fs::create_dir_all(log.parent().unwrap())?;
    std::fs::create_dir_all(path.parent().unwrap())?;
    std::fs::write(&path, content)?;
    if no_start {
        return Ok(());
    }
    if cfg!(target_os = "macos") { start_launchd(&path, &log) } else { start_systemd(&log) }
}

fn start_launchd(plist_path: &Path, log: &Path) -> Result<()> {
    let domain = domain()?;
    let service = format!("{domain}/{}", label());
    let _ = launchctl(&["bootout", &service]);
    // bootout returns before launchd has let the old daemon go, and a bootstrap until then fails: up to 5 s.
    for _ in 0..50 {
        if !launchctl(&["print", &service])? {
            break;
        }
        std::thread::sleep(Duration::from_millis(100));
    }
    if !launchctl(&["bootstrap", &domain, &plist_path.display().to_string()])? {
        bail!("launchctl bootstrap {domain} {} failed", plist_path.display());
    }
    println!("daemon started ({}); log: {}", label(), log.display());
    Ok(())
}

fn start_systemd(log: &Path) -> Result<()> {
    systemctl_ok(&["daemon-reload"])?;
    systemctl_ok(&["enable", &unit_name()])?;
    systemctl_ok(&["restart", &unit_name()])?;
    println!("daemon started ({}); log: {}", unit_name(), log.display());
    println!("It runs while you are logged in; for it to run at boot too: `sudo loginctl enable-linger $USER`.");
    Ok(())
}

/// `transcribe`'s model, fetched once (~570 MB); whisper.cpp itself comes from Homebrew.
fn whisper(dry_run: bool) -> Result<()> {
    if crate::paths::whisper().is_none() {
        eprintln!("warning: whisper.cpp is not installed, so `transcribe` fails: brew install whisper-cpp");
    }
    let model = crate::paths::whisper_model();
    if model.is_file() {
        println!("{}: already there", model.display());
        return Ok(());
    }
    println!("{}: {}", model.display(), if dry_run { "would fetch" } else { "fetching (~570 MB)" });
    if dry_run {
        return Ok(());
    }
    std::fs::create_dir_all(model.parent().context("the model has no folder")?)?;
    let part = model.with_extension("part");
    let url = format!("{WHISPER_MODELS}/{}", crate::paths::WHISPER_MODEL);
    if !Command::new("curl").args(["-fL", "--progress-bar", "-o"]).arg(&part).arg(&url).status()?.success() {
        bail!("fetching {url} failed");
    }
    std::fs::rename(&part, &model)?;
    Ok(())
}

/// `tts`'s offline voice: MMS-TTS's packages and model, fetched once by uv (~1 GB in uv's and Hugging Face's
/// caches); the daemon runs it offline after.
fn mms(dry_run: bool) -> Result<()> {
    let uv = crate::paths::uv().context("uv is not installed: brew install uv")?;
    let script = crate::paths::mms_script();
    println!("{}: {}", script.display(), if dry_run { "would fetch MMS-TTS" } else { "fetching MMS-TTS (~1 GB once)" });
    if dry_run {
        return Ok(());
    }
    let script = crate::daemon::mms_script()?;
    let status = Command::new(uv).args(["run", "--quiet", "--script"]).arg(&script).arg("--fetch").status()?;
    if !status.success() {
        bail!("fetching MMS-TTS failed");
    }
    Ok(())
}

pub fn uninstall(dry_run: bool) -> Result<()> {
    // The hooks run the same `otto` for every Otto: an account both have still needs them for the first.
    let dirs = if crate::paths::instance().is_some() { Vec::new() } else { alias_dirs()? };
    for dir in dirs {
        update_alias(&dir, None, dry_run)?;
    }
    if cfg!(target_os = "macos") {
        let plist_path = plist_path();
        if plist_path.exists() {
            println!("{}: {}", plist_path.display(), if dry_run { "would remove" } else { "removed" });
            if !dry_run {
                let _ = launchctl(&["bootout", &format!("{}/{}", domain()?, label())]);
                std::fs::remove_file(&plist_path)?;
            }
        }
    } else {
        let unit_path = unit_path();
        if unit_path.exists() {
            println!("{}: {}", unit_path.display(), if dry_run { "would remove" } else { "removed" });
            if !dry_run {
                let _ = systemctl(&["disable", "--now", &unit_name()]);
                std::fs::remove_file(&unit_path)?;
                let _ = systemctl(&["daemon-reload"]);
            }
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn ours(settings: &Value) -> Vec<String> {
        let mut found = Vec::new();
        for (event, groups) in settings["hooks"].as_object().into_iter().flatten() {
            for group in groups.as_array().into_iter().flatten() {
                for hook in group["hooks"].as_array().into_iter().flatten() {
                    if is_otto(hook) {
                        found.push(format!("{event}: {}", hook["command"].as_str().unwrap()));
                    }
                }
            }
        }
        found
    }

    #[test]
    fn install_keeps_other_hooks_and_order_and_is_idempotent() {
        let before: Value = serde_json::from_str(
            r#"{"theme":"dark","hooks":{"Stop":[{"hooks":[{"type":"command","command":"curl ntfy"}]}],
                "Notification":[{"hooks":[{"type":"command","command":"say hi"}]}]},"model":"opus"}"#,
        )
        .unwrap();
        let binary = Path::new("/Users/me/.cargo/bin/otto");
        let once = with_hooks(before.clone(), Some(binary)).unwrap();
        assert_eq!(
            ours(&once),
            [
                "Stop: '/Users/me/.cargo/bin/otto' hook Stop",
                "Notification: '/Users/me/.cargo/bin/otto' hook Notification",
                "PermissionRequest: '/Users/me/.cargo/bin/otto' hook PermissionRequest",
                "StopFailure: '/Users/me/.cargo/bin/otto' hook StopFailure",
                "SessionStart: '/Users/me/.cargo/bin/otto' hook SessionStart",
                "UserPromptSubmit: '/Users/me/.cargo/bin/otto' hook UserPromptSubmit",
                "PreToolUse: '/Users/me/.cargo/bin/otto' hook PreToolUse",
                "SessionEnd: '/Users/me/.cargo/bin/otto' hook SessionEnd",
            ]
        );
        assert_eq!(once["hooks"]["Notification"][0]["hooks"][0]["command"], "say hi");
        assert_eq!(once["hooks"]["Stop"][0]["hooks"][0]["command"], "curl ntfy");
        let keys: Vec<_> = once.as_object().unwrap().keys().cloned().collect();
        assert_eq!(keys, ["theme", "hooks", "model", "statusLine", "permissions"]);
        assert_eq!(once["statusLine"]["command"], "'/Users/me/.cargo/bin/otto' statusline");
        assert_eq!(once["permissions"], json!({ "allow": ["mcp__otto", "Bash(otto status:*)"] }));
        assert_eq!(with_hooks(once.clone(), Some(binary)).unwrap(), once);
        assert_eq!(with_hooks(once, None).unwrap(), before);
    }

    #[test]
    fn missing_hooks_are_named() {
        let here = std::env::current_exe().unwrap();
        let there = here.with_file_name("otto");
        let installed = with_hooks(json!({}), Some(&there)).unwrap();
        // The test's own folder holds no `otto`, unless a build put one there.
        let gone = if there.is_file() { vec![] } else { vec![format!("{} is not there", there.display())] };
        assert_eq!(missing_hooks(&installed), gone);
        let mut partial = with_hooks(json!({}), Some(Path::new("otto"))).unwrap();
        assert_eq!(missing_hooks(&partial), Vec::<String>::new());
        partial["hooks"].as_object_mut().unwrap().remove("Stop");
        assert_eq!(missing_hooks(&partial), ["no Stop hook"]);
        assert_eq!(missing_hooks(&json!({})).len(), HOOKS.len());
    }

    #[test]
    fn uninstall_drops_what_it_emptied() {
        let installed = with_hooks(json!({ "theme": "dark" }), Some(Path::new("/bin/otto"))).unwrap();
        assert!(installed["hooks"]["Notification"].is_array());
        assert_eq!(with_hooks(installed, None).unwrap(), json!({ "theme": "dark" }));
    }

    #[test]
    fn a_moved_binary_replaces_the_old_entry() {
        let old = with_hooks(json!({}), Some(Path::new("/old/otto"))).unwrap();
        let new = with_hooks(old, Some(Path::new("/new/otto"))).unwrap();
        assert_eq!(
            ours(&new),
            [
                "Notification: '/new/otto' hook Notification",
                "PermissionRequest: '/new/otto' hook PermissionRequest",
                "Stop: '/new/otto' hook Stop",
                "StopFailure: '/new/otto' hook StopFailure",
                "SessionStart: '/new/otto' hook SessionStart",
                "UserPromptSubmit: '/new/otto' hook UserPromptSubmit",
                "PreToolUse: '/new/otto' hook PreToolUse",
                "SessionEnd: '/new/otto' hook SessionEnd",
            ]
        );
        assert_eq!(new["statusLine"]["command"], "'/new/otto' statusline");
    }

    #[test]
    fn the_owner_s_permissions_stay() {
        let own = json!({ "permissions": { "allow": ["Bash(git status)"], "deny": ["Read(.env)"] } });
        let installed = with_hooks(own.clone(), Some(Path::new("/bin/otto"))).unwrap();
        assert_eq!(installed["permissions"]["allow"], json!(["Bash(git status)", "mcp__otto", "Bash(otto status:*)"]));
        assert_eq!(with_hooks(installed.clone(), Some(Path::new("/bin/otto"))).unwrap(), installed);
        assert_eq!(with_hooks(installed, None).unwrap(), own);
    }

    #[test]
    fn the_mcp_server_is_current_when_it_runs_this_binary() {
        let wanted = mcp_server(Path::new("/bin/otto"));
        let registered = json!({ "type": "stdio", "command": "/bin/otto", "args": ["mcp"], "env": {} });
        assert!(runs_the_same(Some(&registered), Some(&wanted)));
        assert!(!runs_the_same(Some(&registered), Some(&mcp_server(Path::new("/new/otto")))));
        assert!(!runs_the_same(None, Some(&wanted)));
        assert!(!runs_the_same(Some(&registered), None));
        assert!(runs_the_same(None, None));
    }

    #[test]
    fn the_owner_s_own_status_line_stays() {
        let own = json!({ "statusLine": { "type": "command", "command": "~/bin/line.sh" } });
        let installed = with_hooks(own.clone(), Some(Path::new("/bin/otto"))).unwrap();
        assert_eq!(installed["statusLine"], own["statusLine"]);
        assert_eq!(with_hooks(installed, None).unwrap(), own);
    }

    #[test]
    fn the_unit_runs_the_daemon_and_logs_to_the_file() {
        let text = unit(Path::new("/home/o/.cargo/bin/otto"), Path::new("/home/o/.local/state/otto/daemon.log"), None);
        assert!(text.contains("ExecStart=\"/home/o/.cargo/bin/otto\" daemon\n"), "{text}");
        assert!(text.contains("Restart=always\n") && text.contains("WantedBy=default.target\n"), "{text}");
        assert!(text.contains("StandardOutput=append:/home/o/.local/state/otto/daemon.log\n"), "{text}");
        // Spaces, quotes and `%` in a path survive systemd's own parsing.
        let odd = unit(Path::new("/home/o k/100%/\"otto\""), Path::new("/l"), None);
        assert!(odd.contains("ExecStart=\"/home/o k/100%%/\\\"otto\\\"\" daemon"), "{odd}");
    }

    #[test]
    fn the_unit_lives_in_the_xdg_config_dir() {
        let home = Path::new("/home/o");
        assert_eq!(unit_path_in(home, None), PathBuf::from("/home/o/.config/systemd/user/otto-daemon.service"));
        assert_eq!(unit_path_in(home, Some("/cfg".into())), PathBuf::from("/cfg/systemd/user/otto-daemon.service"));
        assert_eq!(unit_path_in(home, Some("relative".into())), PathBuf::from("/home/o/.config/systemd/user/otto-daemon.service"));
    }

    #[test]
    fn the_launch_agent_is_what_it_was() {
        let second = plist(Path::new("/bin/otto"), Path::new("/log/daemon.log"), Some("2"));
        assert!(second.contains("<string>io.thernal.otto-2.daemon</string>"), "{second}");
        assert!(second.contains("<key>OTTO_INSTANCE</key>\n        <string>2</string>"), "{second}");
        let text = plist(Path::new("/bin/otto"), Path::new("/log/daemon.log"), None);
        assert!(!text.contains("OTTO_INSTANCE"), "{text}");
        assert!(text.contains("<key>Label</key>\n    <string>io.thernal.otto.daemon</string>"), "{text}");
        assert!(text.contains("<string>/bin/otto</string>\n        <string>daemon</string>"), "{text}");
        assert!(text.contains("<key>KeepAlive</key>\n    <true/>"), "{text}");
    }
}
