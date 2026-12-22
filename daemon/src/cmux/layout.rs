//! The layout: `otto dashboard` sets all of it up; `otto chat` the menus again, each time it starts in cmux.
//!
//! - The left sidebar: `otto.swift`, written to `~/.config/cmux/sidebars/` and selected.
//! - The right menu: the Dock, `~/.config/cmux/dock.json` seeding each new Dock — every new workspace's, an agent's
//!   tab included — with Otto's Load screen (`otto dashboard panel`); the right sidebar set to show it.
//! - The main chat: a workspace named `Otto` running `otto chat` — Otto's own window where Otto runs in one (`tui`),
//!   pinned on top. A running chat registers its
//!   workspace (`chat.json`, held by `chat.lock`), so a second `otto dashboard` finds it, and the bridge colours it.

use super::{Cmux, dir, hold, held, inside, log, otto_line, own_workspace};
use anyhow::{Context, Result, bail};
use serde_json::{Value, json};
use std::path::PathBuf;
use std::sync::OnceLock;
use std::time::Duration;

/// Otto's sidebar; edits to the copy in `~/.config/cmux/sidebars/` are replaced by the next `otto chat`.
const SIDEBAR: &str = include_str!("otto.swift");
const SIDEBAR_NAME: &str = "otto";
/// The Dock control's id in `dock.json`.
const DOCK_CONTROL: &str = "otto";
/// The chat's tab.
const CHAT_TITLE: &str = "Otto";
/// How long `otto chat` waits for a Dock to start its seeded panel before opening one itself.
const PANEL_WAIT: Duration = Duration::from_secs(5);

/// The lock a running chat holds for as long as it runs.
static CHAT_LOCK: OnceLock<std::fs::File> = OnceLock::new();
/// The lock a running panel holds.
static PANEL_LOCK: OnceLock<std::fs::File> = OnceLock::new();

fn cmux_config() -> PathBuf {
    crate::accounts::home().join(".config/cmux")
}

fn chat_lock() -> PathBuf {
    dir().join("chat.lock")
}

fn chat_file() -> PathBuf {
    dir().join("chat.json")
}

fn panels() -> PathBuf {
    dir().join("panels")
}

/// `otto dashboard`.
pub async fn dashboard() -> Result<()> {
    if std::env::var_os("TMUX").is_some() {
        return super::relay::dashboard().await;
    }
    if !inside() {
        bail!("run `otto dashboard` in a cmux terminal: cmux takes commands only from its own terminals (its socket's mode is cmuxOnly)");
    }
    let cmux = Cmux::find()?;
    println!("{}", sidebar(&cmux).await?);
    println!("{}", dock()?);
    let (line, opened) = chat_tab(&cmux).await?;
    println!("{line}");
    cmux.run(&["right-sidebar", "set", "dock", "--no-focus"]).await?;
    // A new tab's Dock is seeded with the panel; an old one keeps what it held.
    if !opened && !panel_runs() {
        open_panel(&cmux, registered_chat().as_deref()).await?;
        println!("Right menu: Otto's Load screen opened in the chat's Dock, and beside it the Worktrees tab");
    } else {
        // A Load screen that ran before the Worktrees tab was opens none: the chat's Dock gets it here.
        let chat = registered_chat().filter(|_| !opened);
        let added = match chat {
            Some(chat) => worktrees_tab(&cmux, &chat).await?,
            None => false,
        };
        println!("Right menu: the Dock shown, with Otto's Load screen{}", if added { " and the Worktrees tab, opened now" } else { "" });
    }
    println!("Agents: a tab each, kept by `otto chat` (or the Dock's panel); what it does goes to {}", dir().join("cmux.log").display());
    Ok(())
}

/// `otto chat` in cmux: registers its tab as Otto's, sets the menus up again, keeps the agents' tabs.
pub async fn chat() -> Result<()> {
    if let Some(lock) = hold(&chat_lock()) {
        let workspace = own_workspace().unwrap_or_default();
        crate::paths::write_atomic(&chat_file(), &serde_json::to_vec(&json!({ "workspace": workspace }))?)?;
        let _ = CHAT_LOCK.set(lock);
    }
    let cmux = Cmux::find()?;
    for step in [sidebar(&cmux).await, dock()] {
        match step {
            Ok(line) => log(&format!("chat: {line}")),
            Err(error) => log(&format!("chat: {error:#}")),
        }
    }
    if let Err(error) = cmux.run(&["right-sidebar", "set", "dock", "--no-focus"]).await {
        log(&format!("chat: {error:#}"));
    }
    tokio::spawn(super::bridge::keep());
    tokio::time::sleep(PANEL_WAIT).await;
    if !panel_runs() {
        open_panel(&cmux, own_workspace().as_deref()).await?;
        log("chat: Otto's Load screen opened in this tab's Dock");
    }
    Ok(())
}

/// The workspace of the chat that runs now, if one does.
pub fn registered_chat() -> Option<String> {
    if !held(&chat_lock()) {
        return None;
    }
    last_chat()
}

/// The workspace the last chat registered, running or not.
fn last_chat() -> Option<String> {
    let json: Value = serde_json::from_slice(&std::fs::read(chat_file()).ok()?).ok()?;
    json["workspace"].as_str().filter(|workspace| !workspace.is_empty()).map(str::to_owned)
}

/// `otto dashboard panel` holds this while it runs.
pub fn register_panel() {
    if let Some(lock) = hold(&panels().join(format!("{}.lock", std::process::id()))) {
        let _ = PANEL_LOCK.set(lock);
    }
}

/// Whether a panel runs anywhere; the files of those that ended are removed.
fn panel_runs() -> bool {
    let Ok(entries) = std::fs::read_dir(panels()) else { return false };
    let mut runs = false;
    for path in entries.flatten().map(|entry| entry.path()) {
        if held(&path) {
            runs = true;
        } else {
            let _ = std::fs::remove_file(&path);
        }
    }
    runs
}

/// The Worktrees tab beside the Load screen in `workspace`'s Dock, unless one runs there. Whether it was opened.
pub(super) async fn worktrees_tab(cmux: &Cmux, workspace: &str) -> Result<bool> {
    if held(&super::worktrees::lock_of(workspace)) {
        return Ok(false);
    }
    let command = otto_line("dashboard worktrees")?;
    let args = ["new-surface", "--placement", "dock", "--type", "terminal", "--command", &command, "--focus", "false", "--workspace", workspace];
    cmux.run(&args).await?;
    Ok(true)
}

async fn open_panel(cmux: &Cmux, workspace: Option<&str>) -> Result<()> {
    let command = otto_line("dashboard panel")?;
    let mut args = vec!["new-pane", "--placement", "dock", "--type", "terminal", "--command", &command, "--focus", "false"];
    if let Some(workspace) = workspace {
        args.extend(["--workspace", workspace]);
    }
    cmux.run(&args).await.map(drop)
}

/// The sidebar written (when it changed), checked and selected.
async fn sidebar(cmux: &Cmux) -> Result<String> {
    let path = cmux_config().join("sidebars").join(format!("{SIDEBAR_NAME}.swift"));
    if std::fs::read_to_string(&path).ok().as_deref() != Some(SIDEBAR) {
        std::fs::create_dir_all(path.parent().context("no folder")?)?;
        std::fs::write(&path, SIDEBAR).with_context(|| format!("writing {}", path.display()))?;
    }
    let checked = cmux.run(&["sidebar", "validate", SIDEBAR_NAME]).await?;
    if checked.lines().any(|line| line.contains(" invalid") && !line.contains(" 0 invalid")) {
        bail!("cmux finds Otto's sidebar invalid: {checked}");
    }
    cmux.run(&["sidebar", "select", SIDEBAR_NAME]).await?;
    Ok(format!("Sidebar: {SIDEBAR_NAME}, selected ({})", crate::daemon::home_relative(&path.display().to_string())))
}

/// Otto's control in `dock.json`, the rest of the file as it was; a copy of a file it changes is kept first, once a
/// day.
fn dock() -> Result<String> {
    let path = cmux_config().join("dock.json");
    let existing = std::fs::read_to_string(&path).ok();
    let shown = crate::daemon::home_relative(&path.display().to_string());
    let Some(config) = dock_config(existing.as_deref(), &otto_line("dashboard panel")?).with_context(|| format!("{shown} is left as it is"))? else {
        return Ok(format!("Right menu: Otto's Load screen seeds each new Dock ({shown} as it was)"));
    };
    if existing.is_some() {
        let backup = path.with_file_name(format!("dock.json.{}.bak", chrono::Local::now().format("%Y-%m-%d")));
        if !backup.exists() {
            std::fs::copy(&path, &backup).with_context(|| format!("keeping a copy of {shown}"))?;
        }
    }
    crate::paths::write_atomic(&path, config.as_bytes()).with_context(|| format!("writing {shown}"))?;
    Ok(format!("Right menu: Otto's Load screen seeds each new Dock ({shown})"))
}

/// `dock.json` with Otto's control first (or in its place): `None` when it already is.
fn dock_config(existing: Option<&str>, command: &str) -> Result<Option<String>> {
    let mut config = match existing.map(str::trim).filter(|text| !text.is_empty()) {
        Some(text) => serde_json::from_str::<Value>(text).context("it does not parse")?,
        None => json!({}),
    };
    let object = config.as_object_mut().context("it is not an object")?;
    let controls = object.entry("controls").or_insert_with(|| json!([])).as_array_mut().context("its `controls` is not a list")?;
    let control = json!({ "id": DOCK_CONTROL, "title": "Otto", "command": command });
    match controls.iter().position(|held| held.get("id").and_then(Value::as_str) == Some(DOCK_CONTROL)) {
        Some(at) if controls[at] == control => return Ok(None),
        Some(at) => controls[at] = control,
        None => controls.insert(0, control),
    }
    Ok(Some(serde_json::to_string_pretty(&config)? + "\n"))
}

/// Otto's chat tab: the running chat's, pinned and selected; else a new one. Whether it is new.
async fn chat_tab(cmux: &Cmux) -> Result<(String, bool)> {
    if let Some(workspace) = registered_chat() {
        cmux.action(&workspace, "pin", None).await?;
        cmux.run(&["select-workspace", "--workspace", &workspace]).await?;
        return Ok(("Chat: Otto's tab, already open, pinned and selected".to_owned(), false));
    }
    // The tab of a chat that ended — after cmux restarted, a bare shell — goes, unless it is the one this runs in.
    if let Some(old) = last_chat().filter(|old| Some(old) != own_workspace().as_ref()) {
        let _ = cmux.close(&old).await;
    }
    let vault = crate::paths::vault().display().to_string();
    let workspace = cmux.new_workspace(CHAT_TITLE, "", &vault, &otto_line("chat")?, true).await?;
    cmux.action(&workspace, "pin", None).await?;
    cmux.action(&workspace, "move-top", None).await?;
    Ok((format!("Chat: a new tab, {CHAT_TITLE}, pinned on top, running `otto chat`"), true))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn otto_s_control_is_added_first_and_the_owner_s_kept() {
        let added = dock_config(None, "otto dashboard panel").unwrap().unwrap();
        let added: Value = serde_json::from_str(&added).unwrap();
        assert_eq!(added, json!({"controls": [{"id": "otto", "title": "Otto", "command": "otto dashboard panel"}]}));

        let own = r#"{"controls": [{"id": "git", "title": "Git", "command": "lazygit"}], "x": 1}"#;
        let merged: Value = serde_json::from_str(&dock_config(Some(own), "otto dashboard panel").unwrap().unwrap()).unwrap();
        assert_eq!(merged["controls"][0]["id"], "otto");
        assert_eq!(merged["controls"][1]["id"], "git");
        assert_eq!(merged["x"], 1);

        let text = serde_json::to_string(&merged).unwrap();
        assert_eq!(dock_config(Some(&text), "otto dashboard panel").unwrap(), None, "unchanged");
        let moved: Value = serde_json::from_str(&dock_config(Some(&text), "/new/otto dashboard panel").unwrap().unwrap()).unwrap();
        assert_eq!(moved["controls"][0]["command"], "/new/otto dashboard panel");
        assert_eq!(moved["controls"].as_array().unwrap().len(), 2);
    }

    #[test]
    fn a_dock_json_that_is_not_one_is_left_alone() {
        assert!(dock_config(Some("{ not json"), "otto").is_err());
        assert!(dock_config(Some("[1]"), "otto").is_err());
        assert!(dock_config(Some(r#"{"controls": 3}"#), "otto").is_err());
        assert!(dock_config(Some("  "), "otto").unwrap().is_some());
    }
}
