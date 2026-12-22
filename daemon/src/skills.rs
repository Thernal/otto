//! Otto's skills: the repo's `skills/`, published as skill-manager's version refs (`refs/skills/<name>`) and
//! installed and versioned by skill-manager (`skillctl.sh`), exactly as the knowledge repo's are. `otto install` keeps
//! them with the binary: in every alias and the default profile, the Otto skills there are brought forward from this
//! repo — one still recorded against a repo that published them before is moved onto it, its local edits kept — and the alias Otto runs in gets `otto-init`, the skill it initializes a project with. Nothing here
//! edits a skill itself: every step is skill-manager's, so `skillctl.sh status` and its session check go on telling
//! the truth.

use std::collections::BTreeMap;
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};

/// Where Otto's skills are published: this repo.
pub const SOURCE: &str = "git@github.com:Thernal/otto.git";
/// The skills under `skills/` when this binary was built (`build.rs`).
const NAMES: &str = env!("OTTO_SKILLS");
/// Where Otto's skills were published before they moved here, normalized.
const FORMER: &str = "github.com/thernal/knowledge";
/// The skill Otto's own session initializes a project with.
pub const ASSISTANT_SKILL: &str = "otto-init";

fn names() -> impl Iterator<Item = &'static str> {
    NAMES.split_whitespace()
}

/// One spelling per repo, so `git@github.com:Thernal/otto.git` and `https://github.com/Thernal/otto` compare
/// equal — skill-manager's `repo_norm`.
fn normalized(url: &str) -> String {
    let url = url.trim().trim_end_matches('/');
    let url = url.strip_suffix(".git").unwrap_or(url);
    let url = url.split_once("://").map_or(url, |(_, rest)| rest);
    let url = match url.split_once('@') {
        Some((user, rest)) if !user.contains('/') => rest,
        _ => url,
    };
    let url = match url.split_once(':') {
        Some((host, path)) if !host.contains('/') => format!("{host}/{path}"),
        _ => url.to_owned(),
    };
    url.to_lowercase()
}

/// An installed copy's `.origin`, skill-manager's `key=value` lines; none for a copy written in place.
fn origin(dir: &Path) -> Option<BTreeMap<String, String>> {
    let text = std::fs::read_to_string(dir.join(".origin")).ok()?;
    Some(text.lines().filter_map(|line| line.split_once('=')).map(|(key, value)| (key.to_owned(), value.to_owned())).collect())
}

/// The skills in `skills` (an alias's `skills/`) that are Otto's to bring forward: installed from this repo, or one of
/// Otto's names still recorded against a former one. A copy with no `.origin`, or a kit's, is left alone.
pub fn ours(skills: &Path) -> Vec<String> {
    let Ok(entries) = std::fs::read_dir(skills) else { return Vec::new() };
    let source = normalized(SOURCE);
    let mut found: Vec<String> = entries
        .flatten()
        .filter_map(|entry| {
            let name = entry.file_name().into_string().ok()?;
            let origin = origin(&entry.path())?;
            if origin.get("kind").is_some_and(|kind| kind != "skill") {
                return None;
            }
            let repo = normalized(origin.get("repo").map_or("", String::as_str));
            (repo == source || (repo == FORMER && names().any(|ours| ours == name))).then_some(name)
        })
        .collect();
    found.sort();
    found
}

/// A skill-manager that knows sources — its `sources` answers: the alias's own, else another alias's or the default
/// profile's. Any copy installs into the alias it is pointed at (`CLAUDE_CONFIG_DIR`).
fn skillctl(own: &Path, others: &[PathBuf]) -> Option<PathBuf> {
    std::iter::once(own.to_path_buf())
        .chain(others.iter().cloned())
        .chain([crate::accounts::home().join(".claude")])
        .map(|dir| dir.join("skills/skill-manager/skillctl.sh"))
        .find(|script| {
            script.is_file()
                && Command::new("sh")
                    .arg(script)
                    .arg("sources")
                    .stdout(Stdio::null())
                    .stderr(Stdio::null())
                    .status()
                    .is_ok_and(|status| status.success())
        })
}

/// The alias Otto's own session runs in, on the Mac it runs on.
fn assistant_alias() -> Option<String> {
    let bytes = std::fs::read(crate::daemon::assistant::config_path()).ok()?;
    let config: serde_json::Value = serde_json::from_slice(&bytes).ok()?;
    config.get("alias")?.as_str().map(str::to_owned)
}

/// What `otto install` runs for one alias: the skills to bring forward, and `otto-init` when the alias is Otto's own
/// and lacks it.
fn plan(skills: &Path, is_assistant: bool) -> (Vec<String>, Vec<String>) {
    let update = ours(skills);
    let wanted = is_assistant && !skills.join(ASSISTANT_SKILL).exists() && names().any(|name| name == ASSISTANT_SKILL);
    let install = if wanted { vec![ASSISTANT_SKILL.to_owned()] } else { Vec::new() };
    (update, install)
}

/// The aliases' config folders, then the default profile's (`~/.claude`, where a Mac may keep skills every alias
/// shares), each skills folder once: an alias whose `skills` is a link to another's is not run twice.
fn profiles(aliases: &[(String, PathBuf)], default: PathBuf) -> Vec<(String, PathBuf)> {
    let mut seen = Vec::new();
    aliases
        .iter()
        .cloned()
        .chain([(String::new(), default)])
        .filter(|(_, dir)| {
            let real = dir.join("skills").canonicalize().unwrap_or_else(|_| dir.join("skills"));
            let new = !seen.contains(&real);
            seen.push(real);
            new
        })
        .collect()
}

/// Keeps Otto's skills with the binary in every alias and the default profile. Never fails the install: an offline
/// Mac or a missing skill-manager is a warning, and the skills stay as they were.
pub fn keep_current(aliases: &[(String, PathBuf)], dry_run: bool) {
    let assistant = assistant_alias();
    let dirs = profiles(aliases, crate::accounts::home().join(".claude"));
    for (alias, dir) in &dirs {
        let skills = dir.join("skills");
        let (update, install) = plan(&skills, assistant.as_deref() == Some(alias.as_str()));
        if update.is_empty() && install.is_empty() {
            continue;
        }
        let others: Vec<PathBuf> = dirs.iter().map(|(_, other)| other.clone()).filter(|other| other != dir).collect();
        let Some(script) = skillctl(dir, &others) else {
            eprintln!(
                "warning: {}: Otto's skills stay as they are — no skill-manager here knows sources yet; \
                 `CLAUDE_CONFIG_DIR={} sh {}/skills/skill-manager/skillctl.sh update skill-manager --user` first",
                skills.display(),
                dir.display(),
                dir.display()
            );
            continue;
        };
        for (command, names) in [("update", &update), ("install", &install)] {
            if !names.is_empty() {
                run(&script, dir, command, names, dry_run);
            }
        }
    }
}

/// `skillctl.sh <command> <names> --user --repo <this repo>` for the alias at `dir`: `--repo` names where every one
/// of them comes from, which moves a copy still recorded against the knowledge repo.
fn run(script: &Path, dir: &Path, command: &str, names: &[String], dry_run: bool) {
    let skills = dir.join("skills");
    let arguments: Vec<&str> =
        std::iter::once(command).chain(names.iter().map(String::as_str)).chain(["--user", "--repo", SOURCE]).collect();
    if dry_run {
        println!(
            "{}: would run CLAUDE_CONFIG_DIR={} sh {} {}",
            skills.display(),
            dir.display(),
            script.display(),
            arguments.join(" ")
        );
        return;
    }
    match Command::new("sh").arg(script).args(&arguments).env("CLAUDE_CONFIG_DIR", dir).output() {
        Ok(output) => {
            let text = String::from_utf8_lossy(&output.stdout).into_owned() + &String::from_utf8_lossy(&output.stderr);
            for line in text.lines().filter(|line| !line.trim().is_empty()) {
                println!("{}: {line}", skills.display());
            }
            if !output.status.success() {
                eprintln!("warning: {}: skill-manager's {command} failed; Otto's skills there stay as they were", skills.display());
            }
        }
        Err(error) => eprintln!("warning: {}: running skill-manager: {error}", skills.display()),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn skill(root: &Path, name: &str, origin: Option<&str>) {
        let dir = root.join(name);
        std::fs::create_dir_all(&dir).unwrap();
        std::fs::write(dir.join("SKILL.md"), "---\nname: x\n---\n").unwrap();
        if let Some(origin) = origin {
            std::fs::write(dir.join(".origin"), origin).unwrap();
        }
    }

    fn root(name: &str) -> PathBuf {
        let root = std::env::temp_dir().join(format!("otto-skills-{name}-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&root);
        std::fs::create_dir_all(&root).unwrap();
        root
    }

    #[test]
    fn one_repo_spelled_several_ways_is_one() {
        let ours = normalized(SOURCE);
        assert_eq!(ours, "github.com/thernal/otto");
        for url in ["https://github.com/Thernal/otto", "https://github.com/Thernal/otto.git/", "ssh://git@github.com/Thernal/otto.git"] {
            assert_eq!(normalized(url), ours, "{url}");
        }
        assert_eq!(normalized("git@github.com:Thernal/knowledge.git"), FORMER);
        assert_eq!(normalized("/tmp/x/otto.git"), "/tmp/x/otto");
    }

    #[test]
    fn otto_s_skills_are_those_from_here_and_its_names_still_recorded_against_a_former_repo() {
        let skills = root("ours");
        skill(&skills, "otto-send", Some("repo=git@github.com:Thernal/knowledge.git\nkind=skill\ntree=a\n"));
        skill(&skills, "otto-resources", Some("repo=git@github.com:Thernal/otto.git\nkind=skill\ntree=b\n"));
        // From here, though no longer one of Otto's names: skill-manager says it is gone.
        skill(&skills, "otto-old", Some("repo=https://github.com/Thernal/otto\nkind=skill\n"));
        // The knowledge repo's own, a copy written in place, a kit's skill.
        skill(&skills, "vault-todo", Some("repo=git@github.com:Thernal/knowledge.git\nkind=skill\n"));
        skill(&skills, "otto-tester", None);
        skill(&skills, "nav-kit", Some("repo=git@github.com:Thernal/otto.git\nkind=kit-skill\n"));
        assert_eq!(ours(&skills), ["otto-old", "otto-resources", "otto-send"]);
        assert!(ours(&skills.join("missing")).is_empty());
        let _ = std::fs::remove_dir_all(&skills);
    }

    #[test]
    fn otto_s_own_alias_gets_otto_init_once() {
        let skills = root("plan");
        skill(&skills, "otto-send", Some("repo=git@github.com:Thernal/otto.git\nkind=skill\n"));
        let (update, install) = plan(&skills, true);
        assert_eq!(update, ["otto-send"]);
        assert_eq!(install, [ASSISTANT_SKILL]);
        // Another alias is never given it, and Otto's own already has it once installed.
        assert!(plan(&skills, false).1.is_empty());
        skill(&skills, ASSISTANT_SKILL, Some("repo=git@github.com:Thernal/otto.git\nkind=skill\n"));
        let (update, install) = plan(&skills, true);
        assert!(install.is_empty());
        assert_eq!(update.len(), 2);
        let _ = std::fs::remove_dir_all(&skills);
    }

    #[cfg(unix)]
    #[test]
    fn the_default_profile_counts_and_a_shared_skills_folder_runs_once() {
        let home = root("profiles");
        for name in [".claude", ".claude-personal", ".claude-work"] {
            std::fs::create_dir_all(home.join(name)).unwrap();
        }
        std::fs::create_dir_all(home.join(".claude/skills")).unwrap();
        std::fs::create_dir_all(home.join(".claude-personal/skills")).unwrap();
        // work's skills are the default profile's.
        std::os::unix::fs::symlink(home.join(".claude/skills"), home.join(".claude-work/skills")).unwrap();
        let aliases = vec![("personal".to_owned(), home.join(".claude-personal")), ("work".to_owned(), home.join(".claude-work"))];
        let names: Vec<String> = profiles(&aliases, home.join(".claude")).into_iter().map(|(alias, _)| alias).collect();
        assert_eq!(names, ["personal", "work"]);
        // Without the link, the default profile is a profile of its own.
        std::fs::remove_file(home.join(".claude-work/skills")).unwrap();
        let names: Vec<String> = profiles(&aliases, home.join(".claude")).into_iter().map(|(alias, _)| alias).collect();
        assert_eq!(names, ["personal", "work", ""]);
        let _ = std::fs::remove_dir_all(&home);
    }

    #[test]
    fn the_binary_knows_its_skills() {
        let all: Vec<&str> = names().collect();
        for name in ["otto-init", "otto-resources", "otto-send", "otto-tester"] {
            assert!(all.contains(&name), "{name} is not in {all:?}");
        }
    }
}
