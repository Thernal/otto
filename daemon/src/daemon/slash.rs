//! `slashCommands`: what the owner may type after `/` in a session's chat — Claude Code's own commands that work
//! typed from the phone, then the skills and commands the session has: its alias's (`~/.claude-<alias>/skills`,
//! `commands`), its project's (`.claude/skills`, `.claude/commands` in its folder and the folders above it up to the
//! repo's top), and those of the plugins its alias enables. A skill marked `user-invocable: false` is left out.

use serde::Serialize;
use serde_json::Value;
use std::collections::BTreeMap;
use std::path::{Path, PathBuf};

/// A description past this is cut: the phone shows a line.
const DESCRIPTION_MOST: usize = 160;
/// Past this many, the rest are left out: a menu, not a catalogue.
const MOST: usize = 300;

/// One entry of the menu.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Slash {
    /// Without the `/`: `compact`, `review-pr`, `android-cli:android-cli`.
    pub name: String,
    pub description: String,
    /// What follows the name, as its own file hints it: `<model>`, `[instructions]`.
    #[serde(skip_serializing_if = "Option::is_none")]
    pub args: Option<String>,
    /// `builtin`, `skill`, `command` or `plugin`.
    pub source: &'static str,
    /// Typed bare, it opens a dialog in the terminal, which keys answer: `args` given, it does not.
    #[serde(skip_serializing_if = "std::ops::Not::not")]
    pub dialog: bool,
}

/// Claude Code's own commands worth typing from the phone: none that ends the session (`/exit`) or belongs to the
/// terminal (`/vim`, `/terminal-setup`, `/login`).
const BUILT_IN: &[(&str, &str, Option<&str>, bool)] = &[
    ("compact", "Compact the conversation, keeping a summary of it", Some("[instructions]"), false),
    ("clear", "Start a new conversation, the context cleared", None, false),
    ("context", "How full the context is, by what fills it", None, false),
    ("cost", "This session's cost and time", None, false),
    ("model", "Switch the model: opus, sonnet, haiku…", Some("<model>"), true),
    ("init", "Write the project's CLAUDE.md from the code", None, false),
    ("review", "Review a pull request", Some("[pr]"), false),
    ("security-review", "Review the branch's changes for security", None, false),
    ("pr-comments", "Bring in a pull request's comments", None, false),
    ("todos", "The session's todo list", None, false),
    ("usage", "The plan's limits and how much is used", None, true),
    ("status", "Version, model, account and connections", None, true),
    ("resume", "Go on with an earlier conversation", None, true),
    ("rewind", "Go back to an earlier point of the conversation", None, true),
    ("memory", "Edit the memory files", None, true),
    ("permissions", "The tools allowed and denied", None, true),
    ("mcp", "The MCP servers and their state", None, true),
    ("agents", "The subagents", None, true),
    ("config", "Claude Code's settings", None, true),
];

/// The menu for a session of `alias_dir` working in `cwd`.
pub fn list(alias_dir: &Path, cwd: &Path) -> Vec<Slash> {
    let mut found: BTreeMap<String, Slash> = BTreeMap::new();
    let mut add = |slash: Slash| {
        // The first of a name wins: the project's over the alias's, as Claude Code has it.
        found.entry(slash.name.clone()).or_insert(slash);
    };
    for folder in project_folders(cwd) {
        skills(&folder.join(".claude/skills"), None, "skill").into_iter().for_each(&mut add);
        commands(&folder.join(".claude/commands"), None, "command").into_iter().for_each(&mut add);
    }
    skills(&alias_dir.join("skills"), None, "skill").into_iter().for_each(&mut add);
    commands(&alias_dir.join("commands"), None, "command").into_iter().for_each(&mut add);
    for (plugin, folder) in plugins(alias_dir, cwd) {
        skills(&folder.join("skills"), Some(&plugin), "plugin").into_iter().for_each(&mut add);
        commands(&folder.join("commands"), Some(&plugin), "plugin").into_iter().for_each(&mut add);
    }
    let built_in = BUILT_IN.iter().map(|(name, description, args, dialog)| Slash {
        name: (*name).to_owned(),
        description: (*description).to_owned(),
        args: args.map(str::to_owned),
        source: "builtin",
        dialog: *dialog,
    });
    let mut all: Vec<Slash> = built_in.collect();
    let taken: std::collections::HashSet<String> = all.iter().map(|slash| slash.name.clone()).collect();
    all.extend(found.into_values().filter(|slash| !taken.contains(&slash.name)));
    all.truncate(MOST);
    all
}

/// `cwd` and the folders above it, up to its repo's top — `cwd` alone outside git.
fn project_folders(cwd: &Path) -> Vec<PathBuf> {
    let top = cwd.ancestors().find(|folder| folder.join(".git").exists());
    match top {
        Some(top) => cwd.ancestors().take_while(|folder| folder.starts_with(top)).map(Path::to_path_buf).collect(),
        None => vec![cwd.to_path_buf()],
    }
}

/// The skills in `folder`: each `<name>/SKILL.md`, its frontmatter's `name` over the folder's.
fn skills(folder: &Path, plugin: Option<&str>, source: &'static str) -> Vec<Slash> {
    let Ok(entries) = std::fs::read_dir(folder) else { return Vec::new() };
    let mut found = Vec::new();
    for entry in entries.flatten() {
        let Ok(text) = std::fs::read_to_string(entry.path().join("SKILL.md")) else { continue };
        if field(&text, "user-invocable").is_some_and(|value| value == "false") {
            continue;
        }
        let own = field(&text, "name").filter(|name| !name.is_empty());
        let name = own.unwrap_or_else(|| entry.file_name().to_string_lossy().into_owned());
        found.push(entry_of(&text, &name, plugin, source));
    }
    found
}

/// The commands in `folder`: each `.md`, a folder's named `folder:name`.
fn commands(folder: &Path, plugin: Option<&str>, source: &'static str) -> Vec<Slash> {
    let mut found = Vec::new();
    let mut pending = vec![(folder.to_path_buf(), String::new())];
    while let Some((at, prefix)) = pending.pop() {
        let Ok(entries) = std::fs::read_dir(&at) else { continue };
        for entry in entries.flatten() {
            let path = entry.path();
            let name = entry.file_name().to_string_lossy().into_owned();
            if path.is_dir() && !name.starts_with('.') && prefix.matches(':').count() < 3 {
                pending.push((path, format!("{prefix}{name}:")));
            } else if let Some(stem) = name.strip_suffix(".md")
                && let Ok(text) = std::fs::read_to_string(&path)
            {
                found.push(entry_of(&text, &format!("{prefix}{stem}"), plugin, source));
            }
        }
    }
    found
}

fn entry_of(text: &str, name: &str, plugin: Option<&str>, source: &'static str) -> Slash {
    let description = field(text, "description").unwrap_or_else(|| first_line(text));
    Slash {
        name: match plugin {
            Some(plugin) => format!("{plugin}:{name}"),
            None => name.to_owned(),
        },
        description: cut(&description),
        args: field(text, "argument-hint").filter(|hint| !hint.is_empty()),
        source,
        dialog: false,
    }
}

/// The plugins the alias enables — its settings' `enabledPlugins`, the project's own settings over them — by name, with
/// the folder each is installed in.
fn plugins(alias_dir: &Path, cwd: &Path) -> Vec<(String, PathBuf)> {
    let read = |path: PathBuf| std::fs::read(path).ok().and_then(|bytes| serde_json::from_slice::<Value>(&bytes).ok());
    let mut enabled: BTreeMap<String, bool> = BTreeMap::new();
    let mut settings = vec![alias_dir.join("settings.json")];
    for folder in project_folders(cwd).into_iter().rev() {
        settings.push(folder.join(".claude/settings.json"));
        settings.push(folder.join(".claude/settings.local.json"));
    }
    for file in settings {
        let Some(json) = read(file) else { continue };
        for (plugin, on) in json["enabledPlugins"].as_object().into_iter().flatten() {
            enabled.insert(plugin.clone(), on.as_bool().unwrap_or(false));
        }
    }
    let Some(installed) = read(alias_dir.join("plugins/installed_plugins.json")) else { return Vec::new() };
    enabled
        .into_iter()
        .filter(|(_, on)| *on)
        .filter_map(|(plugin, _)| {
            let installs = installed["plugins"][&plugin].as_array()?;
            // The user's install, or the one for this project.
            let install = installs.iter().find(|install| {
                install["projectPath"].as_str().is_none_or(|project| cwd.starts_with(project))
            })?;
            let folder = PathBuf::from(install["installPath"].as_str()?);
            let name = plugin.split('@').next().unwrap_or(&plugin).to_owned();
            folder.is_dir().then_some((name, folder))
        })
        .collect()
}

/// A field of the file's YAML frontmatter, as text: plain, quoted, or a block (`>`, `|`) of the lines indented under it.
fn field(text: &str, key: &str) -> Option<String> {
    let frontmatter = text.strip_prefix("---")?.trim_start_matches('\r').strip_prefix('\n')?;
    let frontmatter = &frontmatter[..frontmatter.find("\n---").unwrap_or(frontmatter.len())];
    let mut lines = frontmatter.lines();
    let value = lines.by_ref().find_map(|line| line.strip_prefix(key)?.strip_prefix(':'))?.trim();
    if value.starts_with('>') || value.starts_with('|') {
        let folded = value.starts_with('>');
        let block: Vec<&str> = lines.take_while(|line| line.starts_with([' ', '\t']) || line.trim().is_empty()).map(str::trim).collect();
        return Some(block.join(if folded { " " } else { "\n" }).trim().to_owned());
    }
    let unquoted = value
        .strip_prefix('"')
        .and_then(|rest| rest.strip_suffix('"'))
        .or_else(|| value.strip_prefix('\'').and_then(|rest| rest.strip_suffix('\'')))
        .unwrap_or(value);
    Some(unquoted.replace("\\\"", "\"").replace("''", "'"))
}

/// With no description, the body's first line that says something.
fn first_line(text: &str) -> String {
    let body = match text.strip_prefix("---") {
        Some(rest) => rest.find("\n---").map_or(rest, |at| &rest[at + 4..]),
        None => text,
    };
    body.lines().map(|line| line.trim().trim_start_matches('#').trim()).find(|line| !line.is_empty()).unwrap_or_default().to_owned()
}

fn cut(text: &str) -> String {
    let text = text.split_whitespace().collect::<Vec<_>>().join(" ");
    if text.chars().count() <= DESCRIPTION_MOST {
        return text;
    }
    format!("{}…", text.chars().take(DESCRIPTION_MOST - 1).collect::<String>())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn write(path: &Path, text: &str) {
        std::fs::create_dir_all(path.parent().unwrap()).unwrap();
        std::fs::write(path, text).unwrap();
    }

    #[test]
    fn a_field_is_read_plain_quoted_or_as_a_block() {
        let text = "---\nname: one\ndescription: >-\n  Folded over\n  two lines.\nargument-hint: \"[pr]\"\nother: 'it''s'\n---\n# Body\n";
        assert_eq!(field(text, "name").as_deref(), Some("one"));
        assert_eq!(field(text, "description").as_deref(), Some("Folded over two lines."));
        assert_eq!(field(text, "argument-hint").as_deref(), Some("[pr]"));
        assert_eq!(field(text, "other").as_deref(), Some("it's"));
        assert_eq!(field(text, "missing"), None);
        assert_eq!(field("# no frontmatter\n", "name"), None);
        assert_eq!(first_line(text), "Body");
    }

    #[test]
    fn the_menu_holds_the_built_in_then_the_project_s_the_alias_s_and_the_enabled_plugins() {
        let directory = std::env::temp_dir().join(format!("otto-slash-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&directory);
        let alias = directory.join(".claude-personal");
        let repo = directory.join("repo");
        let cwd = repo.join("app");
        std::fs::create_dir_all(repo.join(".git")).unwrap();
        std::fs::create_dir_all(&cwd).unwrap();
        write(&alias.join("skills/deploy/SKILL.md"), "---\nname: deploy\ndescription: The alias's deploy\n---\n");
        write(&alias.join("skills/hidden/SKILL.md"), "---\nname: hidden\ndescription: x\nuser-invocable: false\n---\n");
        write(&alias.join("commands/git/sync.md"), "---\ndescription: Sync\nargument-hint: <branch>\n---\nbody");
        write(&repo.join(".claude/skills/deploy/SKILL.md"), "---\nname: deploy\ndescription: The project's deploy\n---\n");
        write(&cwd.join(".claude/commands/notes.md"), "Write the notes\n");
        // A skill named like a built-in does not hide it.
        write(&alias.join("skills/compact/SKILL.md"), "---\nname: compact\ndescription: mine\n---\n");
        let plugin = directory.join("cache/tools/1.0");
        write(&plugin.join("skills/lint/SKILL.md"), "---\nname: lint\ndescription: Lint it\n---\n");
        write(&plugin.join("commands/fix.md"), "---\ndescription: Fix it\n---\n");
        let off = directory.join("cache/off/1.0");
        write(&off.join("commands/nope.md"), "---\ndescription: no\n---\n");
        write(&alias.join("settings.json"), r#"{"enabledPlugins": {"tools@market": true, "off@market": true}}"#);
        write(&repo.join(".claude/settings.json"), r#"{"enabledPlugins": {"off@market": false}}"#);
        let installed = serde_json::json!({"version": 2, "plugins": {
            "tools@market": [{"scope": "user", "installPath": plugin}],
            "off@market": [{"scope": "user", "installPath": off}],
        }});
        write(&alias.join("plugins/installed_plugins.json"), &installed.to_string());

        let menu = list(&alias, &cwd);
        let named = |name: &str| menu.iter().find(|slash| slash.name == name);
        assert_eq!(menu[0].name, "compact");
        assert_eq!(menu[0].source, "builtin");
        assert_eq!(menu.iter().filter(|slash| slash.name == "compact").count(), 1);
        assert!(named("model").unwrap().dialog);
        assert!(named("exit").is_none());
        assert_eq!(named("deploy").unwrap().description, "The project's deploy");
        assert!(named("hidden").is_none());
        assert_eq!(named("git:sync").map(|slash| slash.args.as_deref()), Some(Some("<branch>")));
        assert_eq!(named("notes").unwrap().description, "Write the notes");
        assert_eq!(named("tools:lint").unwrap().source, "plugin");
        assert!(named("tools:fix").is_some());
        assert!(named("off:nope").is_none(), "the project turns it off");
        let json = serde_json::to_value(named("deploy").unwrap()).unwrap();
        assert_eq!(json, serde_json::json!({"name": "deploy", "description": "The project's deploy", "source": "skill"}));
        std::fs::remove_dir_all(&directory).unwrap();
    }
}
