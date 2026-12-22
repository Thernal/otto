//! What a new linked worktree is given of its checkout. `git worktree add` checks out the tracked files only, so an
//! agent in a worktree would miss what the checkout keeps out of git: the project's instructions for agents, its local
//! skills, rules and settings, and the files it does not build without (`local.properties`, `.env`).
//!
//! No list can name every project's files, but git's ignore rules tell them apart: a file ignored one by one is local
//! data and is copied; a folder ignored whole is build output, a cache or a tool's state and is left. The user's
//! registry (`daemon.json` → `worktrees`, [`Rules`]) changes either, and names the folders that are linked instead, so
//! that every worktree has the checkout's own.

use crate::daemon::Worktrees;
use anyhow::{Context, Result, bail};
use std::collections::{BTreeMap, HashSet};
use std::io::Write;
use std::path::{Component, Path, PathBuf};
use std::process::{Command, Stdio};

/// The agent's setup a checkout may keep out of git. Of these, the files git ignores are copied, in a folder ignored
/// whole too — never Claude Code's own state under `.claude/` (its sessions' worktrees, checkpoints, schedules).
const LOCAL_SETUP: &[&str] = &[
    "AGENTS.md",
    "CLAUDE.md",
    "CLAUDE.local.md",
    ".mcp.json",
    ".agents",
    ".codex",
    ".claude/skills",
    ".claude/agents",
    ".claude/commands",
    ".claude/rules",
    ".claude/hooks",
    ".claude/settings.json",
    ".claude/settings.local.json",
];
/// Past this many bytes in all, nothing more is copied: a setup is text.
const SETUP_MOST: u64 = 64 * 1024 * 1024;
/// A project's own file past this is no setting: it is left.
const FILE_MOST: u64 = 5 * 1024 * 1024;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Rule {
    Copy,
    Link,
    Leave,
}

/// The registry as it stands for one checkout: what is done with each path it names.
#[derive(Debug, Default)]
pub struct Rules {
    paths: BTreeMap<PathBuf, Rule>,
    /// The entries not followed: an absolute path, or one that leaves the checkout.
    refused: Vec<String>,
}

impl Rules {
    /// The user's registry, for `checkout`.
    pub fn of(checkout: &Path) -> Self {
        Self::from(&crate::daemon::settings().worktrees, checkout)
    }

    pub fn from(registry: &Worktrees, checkout: &Path) -> Self {
        let real = |path: &Path| std::fs::canonicalize(path).unwrap_or_else(|_| path.to_path_buf());
        let checkout = real(checkout);
        let mut projects: Vec<_> = registry
            .projects
            .iter()
            .map(|(folder, shared)| {
                let folder = match folder.strip_prefix("~/") {
                    Some(rest) => crate::accounts::home().join(rest),
                    None => PathBuf::from(folder),
                };
                (real(&folder), shared)
            })
            .filter(|(folder, _)| folder.is_absolute() && checkout.starts_with(folder))
            .collect();
        // The closest folder last: for the same path its word replaces the others'.
        projects.sort_by_key(|(folder, _)| folder.components().count());
        let mut rules = Self::default();
        for shared in std::iter::once(&registry.everywhere).chain(projects.into_iter().map(|(_, shared)| shared)) {
            // Named twice in one place, the more careful word holds.
            for (paths, rule) in [(&shared.copy, Rule::Copy), (&shared.link, Rule::Link), (&shared.leave, Rule::Leave)] {
                for path in paths {
                    match inside(path) {
                        Some(path) => drop(rules.paths.insert(path, rule)),
                        None => rules.refused.push(path.clone()),
                    }
                }
            }
        }
        rules
    }

    /// The folders a worktree has a link to; one that holds another comes first.
    pub fn links(&self) -> impl Iterator<Item = &Path> {
        self.named(Rule::Link)
    }

    fn named(&self, wanted: Rule) -> impl Iterator<Item = &Path> {
        self.paths.iter().filter(move |(_, rule)| **rule == wanted).map(|(path, _)| path.as_path())
    }

    /// What is said of `file`: by its own entry, else by the closest folder's.
    fn on(&self, file: &Path) -> Option<Rule> {
        file.ancestors().find_map(|path| self.paths.get(path)).copied()
    }
}

/// A registry's entry as a path from the checkout's top; `None` when it is not one in there.
fn inside(entry: &str) -> Option<PathBuf> {
    let mut path = PathBuf::new();
    for part in Path::new(entry).components() {
        match part {
            Component::Normal(name) => path.push(name),
            Component::CurDir => {}
            _ => return None,
        }
    }
    (path.components().next().is_some() && !path.starts_with(".git")).then_some(path)
}

/// What [`set_up`] did, by the paths in the repo.
#[derive(Debug, Default, PartialEq, Eq)]
pub struct Given {
    pub linked: Vec<String>,
    pub copied: Vec<String>,
    /// What the owner should hear: a folder moved out of a link's way, an entry not followed and why.
    pub said: Vec<String>,
}

/// Gives `worktree` what `checkout` keeps out of git: links to the folders the registry names, then copies of the
/// agent's setup, of the excludes file the repo's own config names (`core.excludesFile`) when it lies in the checkout —
/// so what is copied stays ignored there too — and of the project's own local files. What the worktree has already is
/// left as it is.
pub fn set_up(checkout: &Path, worktree: &Path, rules: &Rules) -> Result<Given> {
    let mut given = Given::default();
    for entry in &rules.refused {
        given.said.push(format!("{entry} is not a path inside the checkout: not followed"));
    }
    // Before the copies: the repo's excludes file may be in a linked folder.
    for path in rules.links() {
        match link(checkout, worktree, path, &mut given.said) {
            Ok(true) => given.linked.push(path.display().to_string()),
            Ok(false) => {}
            Err(error) => given.said.push(format!("{} is not linked: {error:#}", path.display())),
        }
    }
    copy(checkout, worktree, rules, &mut given)?;
    Ok(given)
}

/// Makes `path` in the worktree a link to the checkout's; false when there is nothing to do.
fn link(checkout: &Path, worktree: &Path, path: &Path, said: &mut Vec<String>) -> Result<bool> {
    let (from, to) = (checkout.join(path), worktree.join(path));
    // Under a folder that is a link itself, `to` is the checkout's own: never touched.
    if !from.is_dir() || to.is_symlink() || behind_a_link(worktree, path) {
        return Ok(false);
    }
    let name = path.to_string_lossy();
    if check_ignored(checkout, std::slice::from_ref(&name.to_string()))?.is_empty() {
        bail!("git does not ignore it in the checkout");
    }
    for top in [checkout, worktree] {
        if !git(top, &["--literal-pathspecs", "ls-files", "--", &name])?.is_empty() {
            bail!("git tracks files in it");
        }
    }
    if to.symlink_metadata().is_ok() {
        let kept = kept_place(checkout, worktree).join(path);
        keep(&to, &kept)?;
        said.push(format!("the worktree's own {name} went to {}", kept.display()));
    }
    if let Some(folder) = to.parent() {
        std::fs::create_dir_all(folder).with_context(|| format!("making {}", folder.display()))?;
    }
    std::os::unix::fs::symlink(&from, &to).with_context(|| format!("linking {}", to.display()))?;
    // A pattern that ends in `/` matches folders only, and a link is none to git.
    if check_ignored(worktree, std::slice::from_ref(&name.to_string()))?.is_empty() {
        exclude(checkout, &name)?;
    }
    Ok(true)
}

/// Whether a folder above `path` in the worktree is a link.
fn behind_a_link(worktree: &Path, path: &Path) -> bool {
    path.ancestors().skip(1).filter(|above| !above.as_os_str().is_empty()).any(|above| worktree.join(above).is_symlink())
}

/// Adds `/path` to the repo's `info/exclude`, which its checkout and worktrees share, once.
fn exclude(checkout: &Path, path: &str) -> Result<()> {
    let common = git(checkout, &["rev-parse", "--path-format=absolute", "--git-common-dir"])?;
    let file = Path::new(common.trim_end_matches('\n')).join("info/exclude");
    let mut line = String::from("/");
    for letter in path.chars() {
        if matches!(letter, '*' | '?' | '[' | '\\' | ' ') {
            line.push('\\');
        }
        line.push(letter);
    }
    let before = match std::fs::read_to_string(&file) {
        Ok(text) => text,
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => String::new(),
        Err(error) => return Err(error).with_context(|| format!("reading {}", file.display())),
    };
    if before.lines().any(|known| known == line) {
        return Ok(());
    }
    if let Some(folder) = file.parent() {
        std::fs::create_dir_all(folder)?;
    }
    let gap = if before.is_empty() || before.ends_with('\n') { "" } else { "\n" };
    let mut open = std::fs::OpenOptions::new().create(true).append(true).open(&file)?;
    open.write_all(format!("{gap}{line}\n").as_bytes()).with_context(|| format!("writing {}", file.display()))
}

/// Moves a worktree's own folder to where it is kept.
pub fn keep(folder: &Path, kept: &Path) -> Result<()> {
    std::fs::create_dir_all(kept.parent().context("no place to keep it")?)?;
    std::fs::rename(folder, kept).with_context(|| format!("moving {} to {}", folder.display(), kept.display()))
}

/// Where a worktree's own folders are kept, each by its path in the repo:
/// `~/.cache/otto-worktree-misc/<date>/<repo>-<worktree>`, a number after it when that is taken.
pub fn kept_place(checkout: &Path, top: &Path) -> PathBuf {
    let name = |path: &Path| path.file_name().map(|name| name.to_string_lossy().into_owned()).unwrap_or_default();
    let day = chrono::Local::now().format("%Y-%m-%d").to_string();
    let base = crate::accounts::home().join(".cache/otto-worktree-misc").join(day).join(format!("{}-{}", name(checkout), name(top)));
    let mut place = base.clone();
    let mut next = 2;
    while place.exists() {
        place = base.with_file_name(format!("{}-{next}", name(&base)));
        next += 1;
    }
    place
}

fn copy(checkout: &Path, worktree: &Path, rules: &Rules, given: &mut Given) -> Result<()> {
    let ignored_under = |paths: &[&str]| -> Result<Vec<String>> {
        let mut args = vec!["--literal-pathspecs", "ls-files", "--others", "--ignored", "--exclude-standard", "-z", "--"];
        args.extend(paths);
        Ok(split(&git(checkout, &args)?))
    };
    let mut bytes = 0;
    // The excludes file first: what the worktree ignores is asked below.
    let mut setup: Vec<String> = own_excludes(checkout).into_iter().collect();
    setup.extend(ignored_under(LOCAL_SETUP)?);
    setup.retain(|file| !matches!(rules.on(Path::new(file)), Some(Rule::Leave | Rule::Link)));
    if !copy_files(checkout, worktree, setup, &mut bytes, given)? {
        return Ok(());
    }

    let mut files = one_by_one(checkout)?;
    files.retain(|file| {
        let path = checkout.join(file);
        let small = path.symlink_metadata().is_ok_and(|meta| meta.len() <= FILE_MOST);
        let log = path.extension().is_some_and(|extension| extension.eq_ignore_ascii_case("log"));
        // A link to a folder is a folder kept elsewhere, not the project's data.
        small && !log && !path.is_dir()
    });
    let named: Vec<&str> = rules.named(Rule::Copy).filter_map(Path::to_str).collect();
    if !named.is_empty() {
        files.extend(ignored_under(&named)?);
    }
    files.retain(|file| matches!(rules.on(Path::new(file)), None | Some(Rule::Copy)));
    // The worktree's branch may not ignore what the checkout's does: a token copied there could be committed.
    let safe = check_ignored(worktree, &files)?;
    files.retain(|file| safe.contains(file));
    copy_files(checkout, worktree, files, &mut bytes, given)?;
    Ok(())
}

/// The files git ignores in `checkout` one by one, not by a folder ignored whole. A folder whose own `.gitignore`
/// ignores everything, itself too (`.venv`, `.pytest_cache`), is ignored whole.
fn one_by_one(checkout: &Path) -> Result<Vec<String>> {
    let status = git(checkout, &["status", "--porcelain", "-z", "--ignored=matching", "--untracked-files=all", "--ignore-submodules=all"])?;
    let files: Vec<String> =
        status.split('\0').filter_map(|line| line.strip_prefix("!! ")).filter(|file| !file.ends_with('/')).map(str::to_owned).collect();
    let whole: HashSet<PathBuf> = files
        .iter()
        .map(Path::new)
        .filter(|file| file.file_name().is_some_and(|name| name == ".gitignore"))
        .filter_map(|file| file.parent())
        .filter(|folder| !folder.as_os_str().is_empty())
        .map(Path::to_path_buf)
        .collect();
    Ok(files.into_iter().filter(|file| !Path::new(file).ancestors().any(|above| whole.contains(above))).collect())
}

/// Copies `files` that the worktree does not have; false once [`SETUP_MOST`] is reached.
fn copy_files(checkout: &Path, worktree: &Path, files: Vec<String>, bytes: &mut u64, given: &mut Given) -> Result<bool> {
    for file in files {
        let (from, to) = (checkout.join(&file), worktree.join(&file));
        if file.ends_with(".DS_Store") || to.symlink_metadata().is_ok() || behind_a_link(worktree, Path::new(&file)) {
            continue;
        }
        let Ok(meta) = from.symlink_metadata() else { continue };
        if !meta.is_symlink() && !meta.is_file() {
            continue;
        }
        if meta.is_file() {
            if *bytes + meta.len() > SETUP_MOST {
                given.said.push(format!("past {} MB nothing more is copied: {file} and what follows it are not", SETUP_MOST >> 20));
                return Ok(false);
            }
            *bytes += meta.len();
        }
        if let Some(folder) = to.parent() {
            std::fs::create_dir_all(folder).with_context(|| format!("making {}", folder.display()))?;
        }
        if meta.is_symlink() {
            let target = std::fs::read_link(&from)?;
            std::os::unix::fs::symlink(&target, &to).with_context(|| format!("linking {}", to.display()))?;
        } else {
            std::fs::copy(&from, &to).with_context(|| format!("copying {}", from.display()))?;
        }
        given.copied.push(file);
    }
    Ok(true)
}

/// Those of `paths` that git ignores in `top`.
fn check_ignored(top: &Path, paths: &[String]) -> Result<HashSet<String>> {
    if paths.is_empty() {
        return Ok(HashSet::new());
    }
    let mut child = Command::new("git")
        .arg("-C")
        .arg(top)
        .args(["check-ignore", "-z", "--stdin"])
        .stdin(Stdio::piped())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped())
        .spawn()
        .context("running git")?;
    let mut input = child.stdin.take().context("git takes no input")?;
    let asked = paths.join("\0") + "\0";
    // Written beside the reading: git answers as it reads, and a full pipe would hold both.
    let output = std::thread::scope(|scope| {
        scope.spawn(move || {
            let _ = input.write_all(asked.as_bytes());
        });
        child.wait_with_output()
    })?;
    // 1: none of them is ignored.
    if !matches!(output.status.code(), Some(0 | 1)) {
        bail!("git check-ignore: {}", String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(split(&String::from_utf8_lossy(&output.stdout)).into_iter().collect())
}

fn split(listed: &str) -> Vec<String> {
    listed.split('\0').filter(|file| !file.is_empty()).map(str::to_owned).collect()
}

/// The repo's own excludes file, by its path in the checkout, when its config names one there (`core.excludesFile`
/// in `.git/config`, not the owner's global one).
fn own_excludes(checkout: &Path) -> Option<String> {
    let named = git(checkout, &["config", "--local", "--get", "core.excludesFile"]).ok()?;
    let named = named.trim();
    let path = match named.strip_prefix("~/") {
        Some(rest) => crate::accounts::home().join(rest),
        None => checkout.join(named),
    };
    let inside = path.strip_prefix(checkout).ok()?;
    path.is_file().then(|| inside.to_string_lossy().into_owned())
}

/// What `git -C folder <args>` printed; an error with what it said when it failed.
pub fn git(folder: &Path, args: &[&str]) -> Result<String> {
    let output = Command::new("git")
        .arg("-C")
        .arg(folder)
        .args(args)
        .env("GIT_TERMINAL_PROMPT", "0")
        .stdin(Stdio::null())
        .output()
        .context("running git")?;
    if !output.status.success() {
        bail!("git {}: {}", args.first().unwrap_or(&""), String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(String::from_utf8_lossy(&output.stdout).into_owned())
}

/// A folder in git: its top, and for a linked worktree the checkout it was made from.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Place {
    pub top: PathBuf,
    /// `None` for a checkout itself.
    pub checkout: Option<PathBuf>,
    pub branch: Option<String>,
}

impl Place {
    /// Where `folder` is in git; `None` outside a repo.
    pub fn of(folder: &Path) -> Option<Self> {
        let printed = git(folder, &["rev-parse", "--path-format=absolute", "--show-toplevel", "--git-common-dir", "--git-dir"]).ok()?;
        let mut lines = printed.lines();
        let (top, common, own) = (lines.next()?, lines.next()?, lines.next()?);
        let top = PathBuf::from(top);
        let checkout = (common != own).then(|| Path::new(common).parent().map(Path::to_path_buf)).flatten();
        let branch = git(folder, &["symbolic-ref", "--quiet", "--short", "HEAD"]).ok().map(|branch| branch.trim().to_owned());
        Some(Self { top, checkout, branch })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn run(folder: &Path, args: &[&str]) {
        let status = Command::new("git").arg("-C").arg(folder).args(args).status().unwrap();
        assert!(status.success(), "git {args:?}");
    }

    #[test]
    fn a_worktree_gets_the_ignored_setup_and_neither_builds_nor_claude_s_state() {
        let directory = std::env::temp_dir().join(format!("otto-setup-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&directory);
        let work = directory.join("work");
        std::fs::create_dir_all(work.join(".claude/skills/shared")).unwrap();
        run(&work, &["init", "-q", "-b", "main"]);
        std::fs::write(work.join(".gitignore"), "build/\n.notes/\n").unwrap();
        std::fs::write(work.join("CLAUDE.md"), "tracked\n").unwrap();
        std::fs::write(work.join(".claude/skills/shared/SKILL.md"), "tracked\n").unwrap();
        run(&work, &["add", "."]);
        run(&work, &["-c", "user.name=t", "-c", "user.email=t@t", "commit", "-q", "-m", "one"]);
        // Ignored by the repo's info/exclude, and by an excludes file the repo's config names inside the checkout.
        std::fs::write(work.join(".git/info/exclude"), "/.claude/skills/local/\n/.claude/worktrees/\n").unwrap();
        std::fs::create_dir_all(work.join(".idea")).unwrap();
        std::fs::write(work.join(".idea/excludes"), "/AGENTS.md\n/CLAUDE.local.md\n/.agents/\n/.idea/\n").unwrap();
        run(&work, &["config", "core.excludesFile", ".idea/excludes"]);
        for (file, text) in [
            ("AGENTS.md", "rules"),
            ("CLAUDE.local.md", "local"),
            (".agents/test-accounts.md", "names"),
            (".claude/skills/local/SKILL.md", "skill"),
            (".claude/skills/local/scripts/run.sh", "#!/bin/sh"),
            (".claude/worktrees/other/x", "state"),
            ("build/out.bin", "build"),
            (".notes/today.md", "notes"),
            ("CLAUDE.md", "changed here"),
        ] {
            std::fs::create_dir_all(work.join(file).parent().unwrap()).unwrap();
            std::fs::write(work.join(file), text).unwrap();
        }
        let tree = directory.join("work.worktrees/feat");
        run(&work, &["worktree", "add", "-q", "-b", "feat", tree.to_str().unwrap()]);

        let given = set_up(&work, &tree, &Rules::default()).unwrap();
        assert!(given.linked.is_empty() && given.said.is_empty(), "no folder is linked unless named: {given:?}");
        let mut copied = given.copied;
        copied.sort();
        let expected = [
            ".agents/test-accounts.md",
            ".claude/skills/local/SKILL.md",
            ".claude/skills/local/scripts/run.sh",
            ".idea/excludes",
            "AGENTS.md",
            "CLAUDE.local.md",
        ];
        assert_eq!(copied, expected);
        assert_eq!(std::fs::read_to_string(tree.join("AGENTS.md")).unwrap(), "rules");
        assert_eq!(std::fs::read_to_string(tree.join("CLAUDE.md")).unwrap(), "tracked\n", "a tracked file stays as checked out");
        for absent in [".claude/worktrees", "build", ".notes"] {
            assert!(!tree.join(absent).exists(), "{absent}");
        }
        // What was copied stays ignored there: the worktree is clean.
        assert_eq!(git(&tree, &["status", "--porcelain"]).unwrap(), "");
        // Asked again, nothing is copied twice.
        assert_eq!(set_up(&work, &tree, &Rules::default()).unwrap(), Given::default());

        let place = Place::of(&tree.join(".claude")).unwrap();
        assert_eq!(place.top, std::fs::canonicalize(&tree).unwrap());
        assert_eq!(place.checkout, Some(std::fs::canonicalize(&work).unwrap()));
        assert_eq!(place.branch.as_deref(), Some("feat"));
        let place = Place::of(&work).unwrap();
        assert_eq!((place.checkout, place.branch.as_deref()), (None, Some("main")));
        std::fs::remove_dir_all(&directory).unwrap();
    }

    /// A repo with one commit of `ignore` as its .gitignore, and a worktree of it on the branch `feat`.
    fn repo(name: &str, ignore: &str) -> (PathBuf, PathBuf, PathBuf) {
        let directory = std::env::temp_dir().join(format!("otto-{name}-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&directory);
        let work = directory.join("work");
        std::fs::create_dir_all(&work).unwrap();
        run(&work, &["init", "-q", "-b", "main"]);
        write(&work, &[(".gitignore", ignore), ("gradle/wrapper.txt", "tracked")]);
        run(&work, &["add", "."]);
        run(&work, &["-c", "user.name=t", "-c", "user.email=t@t", "commit", "-q", "-m", "one"]);
        let tree = directory.join("work.worktrees/feat");
        run(&work, &["worktree", "add", "-q", "-b", "feat", tree.to_str().unwrap()]);
        (directory, work, tree)
    }

    fn write(top: &Path, files: &[(&str, &str)]) {
        for (file, text) in files {
            std::fs::create_dir_all(top.join(file).parent().unwrap()).unwrap();
            std::fs::write(top.join(file), text).unwrap();
        }
    }

    fn rules(registry: &str, checkout: &Path) -> Rules {
        Rules::from(&serde_json::from_str(registry).unwrap(), checkout)
    }

    #[test]
    fn a_project_s_own_ignored_files_come_and_whole_folders_logs_and_big_files_do_not() {
        let (directory, work, tree) = repo("files", "local.properties\n.env\n*.log\n*.bin\n/gradle/jvm.properties\nbuild/\ncerts/\n");
        write(
            &work,
            &[
                ("local.properties", "sdk"),
                (".env", "the checkout's"),
                ("app/.env", "app"),
                ("gradle/jvm.properties", "jvm"),
                ("run.log", "log"),
                ("small.bin", "small"),
                ("build/out.txt", "build"),
                ("certs/dev.pem", "cert"),
                (".venv/.gitignore", "*"),
                (".venv/pyvenv.cfg", "state"),
            ],
        );
        std::fs::File::create(work.join("big.bin")).unwrap().set_len(FILE_MOST + 1).unwrap();
        write(&tree, &[(".env", "the worktree's")]);

        let sorted = |given: Given| {
            let mut copied = given.copied;
            copied.sort();
            copied
        };
        let left = rules(r#"{ "leave": ["app"] }"#, &work);
        assert_eq!(sorted(set_up(&work, &tree, &left).unwrap()), ["gradle/jvm.properties", "local.properties", "small.bin"]);
        let named = rules(r#"{ "copy": ["certs/"] }"#, &work);
        assert_eq!(sorted(set_up(&work, &tree, &named).unwrap()), ["app/.env", "certs/dev.pem"]);
        assert_eq!(std::fs::read_to_string(tree.join(".env")).unwrap(), "the worktree's");
        assert_eq!(git(&tree, &["status", "--porcelain"]).unwrap(), "");
        std::fs::remove_dir_all(&directory).unwrap();
    }

    #[test]
    fn a_file_the_worktree_s_branch_does_not_ignore_is_not_copied() {
        let (directory, work, tree) = repo("unsafe", ".env\ntoken.txt\n");
        write(&work, &[(".env", "secret"), ("token.txt", "secret")]);
        write(&tree, &[(".gitignore", ".env\n")]);
        assert_eq!(set_up(&work, &tree, &Rules::default()).unwrap().copied, [".env"]);
        assert!(!tree.join("token.txt").exists());
        std::fs::remove_dir_all(&directory).unwrap();
    }

    #[test]
    fn a_named_folder_is_a_link_to_the_checkout_s_and_stays_out_of_git() {
        let (directory, work, tree) = repo("links", ".notes/\n.idea/\n");
        write(&work, &[(".notes/today.md", "notes"), (".idea/.scratch/a.md", "scratch"), ("seen/x.md", "not ignored")]);
        let registry = r#"{ "link": [".notes/", ".idea", ".idea/.scratch", "missing", "seen", "../out", "/etc"] }"#;
        let rules = rules(registry, &work);
        let given = set_up(&work, &tree, &rules).unwrap();
        // The folder inside a linked one is there with it, and the checkout's own is not moved away.
        assert_eq!(given.linked, [".idea", ".notes"]);
        assert_eq!(std::fs::read_to_string(work.join(".idea/.scratch/a.md")).unwrap(), "scratch");
        assert_eq!(std::fs::read_link(tree.join(".notes")).unwrap(), work.join(".notes"));
        for (entry, why) in [("../out", "inside the checkout"), ("/etc", "inside the checkout"), ("seen", "does not ignore")] {
            assert!(given.said.iter().any(|said| said.starts_with(entry) && said.contains(why)), "{entry}: {:?}", given.said);
        }
        assert_eq!(given.said.len(), 3, "a folder the checkout lacks is passed over: {:?}", given.said);
        write(&tree, &[(".notes/from-the-worktree.md", "seen by all")]);
        assert!(work.join(".notes/from-the-worktree.md").exists());

        assert_eq!(git(&tree, &["status", "--porcelain"]).unwrap(), "");
        assert!(set_up(&work, &tree, &rules).unwrap().linked.is_empty(), "a link there is kept");
        let excluded = std::fs::read_to_string(work.join(".git/info/exclude")).unwrap();
        assert_eq!(excluded.lines().filter(|line| *line == "/.notes").count(), 1, "{excluded}");
        std::fs::remove_dir_all(&directory).unwrap();
    }

    #[test]
    fn a_project_s_entry_beats_the_general_one_and_the_closest_folder_the_rest() {
        let registry = r#"{ "link": [".notes"], "leave": [".env"], "projects": {
            "/w": { "copy": [".env"], "link": [".scratch"] }, "/w/shop": { "leave": [".scratch"] }, "/w/sho": { "leave": [".notes"] } } }"#;
        let shop = rules(registry, Path::new("/w/shop/app"));
        assert_eq!(shop.links().collect::<Vec<_>>(), [Path::new(".notes")]);
        assert_eq!(shop.on(Path::new(".env")), Some(Rule::Copy));
        assert_eq!(shop.on(Path::new(".scratch/deep/file")), Some(Rule::Leave));
        assert_eq!(rules(registry, Path::new("/elsewhere")).on(Path::new(".env")), Some(Rule::Leave));
        assert_eq!(shop.on(Path::new("other")), None);
    }

    #[test]
    fn a_worktree_s_own_folders_are_kept_in_the_day_s_place_and_never_over_others() {
        let place = kept_place(Path::new("/w/shop-android-app"), Path::new("/w/shop-android-app.worktrees/agent-1"));
        assert!(place.starts_with(crate::accounts::home().join(".cache/otto-worktree-misc")));
        assert!(place.file_name().unwrap().to_string_lossy().starts_with("shop-android-app-agent-1"));
    }
}
