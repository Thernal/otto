//! Claude Code's aliases on this Mac and the accounts behind them (`docs/protocol` → Macs and accounts).

use serde_json::Value;
use std::collections::BTreeMap;
use std::path::{Path, PathBuf};

pub fn home() -> PathBuf {
    std::env::var_os("HOME").map(PathBuf::from).unwrap_or_default()
}

/// Every alias with its config directory: those the owner listed (`daemon.json` → `accounts`), whatever their folders
/// are called; with none listed, each `~/.claude-<alias>` that holds a `settings.json`.
pub fn config_dirs() -> std::io::Result<Vec<(String, PathBuf)>> {
    let listed = crate::daemon::settings().accounts;
    if !listed.is_empty() {
        return Ok(registry(&listed, &home()).0);
    }
    let mut found = Vec::new();
    for entry in std::fs::read_dir(home())? {
        let path = entry?.path();
        if let Some(alias) = alias_in_name(&path)
            && path.join("settings.json").is_file()
        {
            found.push((alias, path));
        }
    }
    found.sort();
    Ok(found)
}

/// What of the owner's list cannot be used, and why, for `otto doctor`.
pub fn troubles() -> Vec<String> {
    registry(&crate::daemon::settings().accounts, &home()).1
}

/// The accounts `listed` that can be used, and what is wrong with the others.
fn registry(listed: &BTreeMap<String, String>, home: &Path) -> (Vec<(String, PathBuf)>, Vec<String>) {
    let (mut found, mut wrong) = (Vec::new(), Vec::new());
    for (alias, folder) in listed {
        let dir = match folder.strip_prefix('~') {
            Some(rest) if rest.is_empty() || rest.starts_with('/') => home.join(rest.trim_start_matches('/')),
            _ => PathBuf::from(folder),
        };
        if !is_key(alias) {
            wrong.push(format!("«{alias}» is no name for an account: not empty, and none of . $ # [ ] /"));
        } else if !dir.is_absolute() {
            wrong.push(format!("{alias}: {folder} is not a whole path (`/…` or `~/…`)"));
        } else if !dir.is_dir() {
            wrong.push(format!("{alias}: no folder {folder}"));
        } else if let Some((other, _)) = found.iter().find(|(_, taken)| *taken == dir) {
            wrong.push(format!("{alias}: {folder} is {other}'s already"));
        } else {
            found.push((alias.clone(), dir));
        }
    }
    (found, wrong)
}

/// `~/.claude-personal` → `personal`.
fn alias_in_name(dir: &Path) -> Option<String> {
    dir.file_name()?.to_str()?.strip_prefix(".claude-").map(str::to_owned)
}

/// The alias of a Claude Code run with `CLAUDE_CONFIG_DIR` at `dir`, `None` when it is not set; empty for a folder that
/// is no account of the owner's.
pub fn alias_of(dir: Option<&Path>) -> String {
    let listed = crate::daemon::settings().accounts;
    if listed.is_empty() {
        return dir.and_then(alias_in_name).unwrap_or_default();
    }
    alias_among(&registry(&listed, &home()).0, dir.unwrap_or(&default_dir()))
}

fn alias_among(accounts: &[(String, PathBuf)], dir: &Path) -> String {
    let real = |path: &Path| path.canonicalize().unwrap_or_else(|_| path.to_path_buf());
    let named = accounts.iter().find(|(_, own)| own == dir).or_else(|| accounts.iter().find(|(_, own)| real(own) == real(dir)));
    named.map(|(alias, _)| alias.clone()).unwrap_or_default()
}

/// Claude Code's own folder, where it works with no `CLAUDE_CONFIG_DIR`.
pub fn default_dir() -> PathBuf {
    home().join(".claude")
}

/// What `CLAUDE_CONFIG_DIR` is for the account at `dir`; `None` for the default folder, for which it must not be set at
/// all: set, even to that very folder, Claude Code looks for the sign-in and its `.claude.json` in another place.
pub fn config_env(dir: &Path) -> Option<&Path> {
    (dir != default_dir()).then_some(dir)
}

/// The start of a shell line that runs `claude` with the account at `dir`: the assignment with a space after it, and
/// the command. What the shell has set already is taken away for the default folder.
pub fn shell(dir: &Path, claude: &str) -> (String, String) {
    match config_env(dir) {
        Some(dir) => (format!("CLAUDE_CONFIG_DIR={} ", crate::daemon::quoted(&dir.to_string_lossy())), claude.to_owned()),
        None => (String::new(), format!("env -u CLAUDE_CONFIG_DIR {claude}")),
    }
}

/// Claude Code's `.claude.json` of the account at `dir`: in it, but the default folder's is beside it, in the home folder.
pub fn claude_json(dir: &Path) -> PathBuf {
    match config_env(dir) {
        Some(dir) => dir.join(".claude.json"),
        None => home().join(".claude.json"),
    }
}

/// Whether the database takes `alias` as a key.
fn is_key(alias: &str) -> bool {
    !alias.is_empty() && !alias.contains(['.', '$', '#', '[', ']', '/']) && !alias.contains(char::is_control)
}

/// Claude Code's `.claude.json` at `file`; `None` when there is none. Claude Code writes it anew all the time, and a file read halfway
/// through is no account without a name: it is read again, for a moment.
fn signed_in(file: &Path) -> Option<Value> {
    const TRIES: usize = 10;
    const REST: std::time::Duration = std::time::Duration::from_millis(20);
    for _ in 0..TRIES {
        if let Ok(config) = serde_json::from_slice(&std::fs::read(file).ok()?) {
            return Some(config);
        }
        std::thread::sleep(REST);
    }
    None
}

/// The account signed in under `alias`, whose config directory is `dir`: its `accountUuid` from `.claude.json`,
/// or `alias:<alias>` when it has none — an API key, or not signed in yet.
pub fn account_id(alias: &str, dir: &Path) -> String {
    signed_in(&claude_json(dir))
        .and_then(|config| config.pointer("/oauthAccount/accountUuid")?.as_str().map(str::to_owned))
        .unwrap_or_else(|| format!("alias:{alias}"))
}

/// Every alias on this Mac with its account, for `/macs/{macId}/aliases`. An alias the database cannot take as a
/// key (`.`, `$`, `#`, `[`, `]`, `/`) is left out.
pub fn aliases() -> BTreeMap<String, String> {
    config_dirs()
        .unwrap_or_default()
        .into_iter()
        .filter(|(alias, _)| is_key(alias))
        .map(|(alias, dir)| {
            let account = account_id(&alias, &dir);
            (alias, account)
        })
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_account_is_its_uuid_else_the_alias() {
        let dir = std::env::temp_dir().join(format!("otto-accounts-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        assert_eq!(account_id("work", &dir), "alias:work");
        let config = r#"{"oauthAccount":{"accountUuid":"3f2a","emailAddress":"x"}}"#;
        std::fs::write(dir.join(".claude.json"), config).unwrap();
        assert_eq!(account_id("work", &dir), "3f2a");
        std::fs::remove_dir_all(&dir).unwrap();
    }

    #[test]
    fn a_file_caught_half_written_is_read_again() {
        let dir = std::env::temp_dir().join(format!("otto-half-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let file = dir.join(".claude.json");
        std::fs::write(&file, r#"{"oauthAccount":{"accou"#).unwrap();
        let writer = std::thread::spawn(move || {
            std::thread::sleep(std::time::Duration::from_millis(50));
            std::fs::write(&file, r#"{"oauthAccount":{"accountUuid":"3f2a"}}"#).unwrap();
        });
        assert_eq!(account_id("work", &dir), "3f2a");
        writer.join().unwrap();
        std::fs::remove_dir_all(&dir).unwrap();
    }

    #[test]
    fn the_owners_list_names_any_folder_and_says_what_is_wrong() {
        let home = std::env::temp_dir().join(format!("otto-registry-{}", std::process::id()));
        for folder in [".claude", "work/claude config"] {
            std::fs::create_dir_all(home.join(folder)).unwrap();
        }
        let whole = home.join("work/claude config").display().to_string();
        let listed = [("personal", "~/.claude"), ("job", whole.as_str()), ("again", "~/.claude/"), ("a.b", "~/.claude"), ("gone", "~/gone"), ("near", "work")];
        let listed = listed.map(|(alias, folder)| (alias.to_owned(), folder.to_owned())).into();
        let (found, wrong) = registry(&listed, &home);
        // By name: `again` comes before `personal`, and the same folder is one account.
        assert_eq!(found, [("again".to_owned(), home.join(".claude")), ("job".to_owned(), home.join("work/claude config"))]);
        assert_eq!(wrong.len(), 4, "{wrong:?}");
        assert!(wrong.iter().any(|said| said.contains("personal: ~/.claude is again's already")), "{wrong:?}");
        assert_eq!(alias_among(&found, &home.join("work/claude config")), "job");
        std::os::unix::fs::symlink(home.join("work/claude config"), home.join("link")).unwrap();
        assert_eq!(alias_among(&found, &home.join("link")), "job");
        assert_eq!(alias_among(&found, &home.join("other")), "");
        std::fs::remove_dir_all(&home).unwrap();
    }

    #[test]
    fn the_default_folder_is_run_with_no_variable_and_its_file_is_beside_it() {
        let default = default_dir();
        assert_eq!(shell(&default, "'/bin/claude'"), (String::new(), "env -u CLAUDE_CONFIG_DIR '/bin/claude'".to_owned()));
        assert_eq!((config_env(&default), claude_json(&default)), (None, home().join(".claude.json")));
        let own = Path::new("/h/my claude");
        assert_eq!(shell(own, "claude"), ("CLAUDE_CONFIG_DIR='/h/my claude' ".to_owned(), "claude".to_owned()));
        assert_eq!((config_env(own), claude_json(own)), (Some(own), own.join(".claude.json")));
    }
}
