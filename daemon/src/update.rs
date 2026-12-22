//! A newer Otto: no builds are published, so the source folder this one was built in is where an update comes from.
//! The daemon looks once a day what its `main` has that this build does not, and tells the owner once for each; nothing
//! is built or changed until they run `otto update` and say yes.

use crate::log::log;
use anyhow::{Context, Result, bail};
use serde::{Deserialize, Serialize};
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};
use std::time::Duration;

const BRANCH: &str = "main";
/// How long the look at the remote may take.
const LOOK: Duration = Duration::from_secs(60);
/// How many commits a list shows.
const SHOWN: usize = 15;

/// What the source's `main` has past this build.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct Newer {
    /// The newest commit, short.
    pub tip: String,
    pub count: usize,
    /// The newest first, at most [`SHOWN`]: `<sha> <subject>`.
    pub commits: Vec<String>,
    /// The apps changed too: they are built apart from `otto`.
    pub is_app: bool,
}

/// `~/.config/otto/update.json`: what the last look found, for `otto doctor`, and the commit the owner was told of.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct Seen {
    pub newer: Option<Newer>,
    pub told: Option<String>,
}

fn file() -> PathBuf {
    crate::paths::config_dir().join("update.json")
}

impl Seen {
    pub fn read() -> Self {
        std::fs::read(file()).ok().and_then(|json| serde_json::from_slice(&json).ok()).unwrap_or_default()
    }

    pub fn write(&self) {
        let written = serde_json::to_vec(self).map_err(std::io::Error::other).and_then(|json| crate::paths::write_atomic(&file(), &json));
        if let Err(error) = written {
            log!("update: {}: {error}", file().display());
        }
    }
}

/// The commit this otto was built from.
pub fn built() -> &'static str {
    env!("OTTO_GIT_SHA")
}

/// The clone this otto was built in, while it is there.
pub fn source() -> Option<PathBuf> {
    let folder = Path::new(env!("CARGO_MANIFEST_DIR")).parent()?;
    folder.join(".git").exists().then(|| folder.to_owned())
}

fn git(source: &Path) -> Command {
    let mut git = Command::new("git");
    // Never a question: a remote that wants a password is one that cannot be looked at.
    git.arg("-C").arg(source).env("GIT_TERMINAL_PROMPT", "0").env("GIT_SSH_COMMAND", "ssh -oBatchMode=yes").stdin(Stdio::null());
    git
}

fn said(command: &mut Command) -> Result<String> {
    let output = command.output().context("git")?;
    if !output.status.success() {
        bail!("{}", String::from_utf8_lossy(&output.stderr).trim().lines().last().unwrap_or("git failed").to_owned());
    }
    Ok(String::from_utf8_lossy(&output.stdout).trim().to_owned())
}

/// What the remote's `main` has past the commit `built`; `None` when nothing. It fetches, and changes no file of the clone.
pub fn look(source: &Path, built: &str) -> Result<Option<Newer>> {
    said(git(source).args(["fetch", "--quiet", "origin", BRANCH]))?;
    let past = format!("{built}..FETCH_HEAD");
    let commits = said(git(source).args(["log", "--format=%h %s", &past]))?;
    if commits.is_empty() {
        return Ok(None);
    }
    let changed = said(git(source).args(["diff", "--name-only", &format!("{built}...FETCH_HEAD")]))?;
    Ok(Some(Newer {
        tip: said(git(source).args(["rev-parse", "--short=7", "FETCH_HEAD"]))?,
        count: commits.lines().count(),
        commits: commits.lines().take(SHOWN).map(str::to_owned).collect(),
        is_app: changed.lines().any(|path| path.starts_with("app/")),
    }))
}

/// [`look`] at this build's own source, in the background and for at most [`LOOK`].
pub async fn look_here() -> Result<Option<Newer>> {
    let source = source().context("the folder this otto was built in is gone")?;
    let looked = tokio::task::spawn_blocking(move || look(&source, built()));
    tokio::time::timeout(LOOK, looked).await.context("the remote did not answer")??
}

/// The notice's words, and the doctor's.
pub fn line(newer: &Newer) -> String {
    let commits = if newer.count == 1 { "1 commit".to_owned() } else { format!("{} commits", newer.count) };
    format!("Otto has an update: {commits}. `otto update` lists them, and asks before it does anything.")
}

fn list(newer: &Newer) -> String {
    let mut lines: Vec<String> = newer.commits.iter().map(|commit| format!("  {commit}")).collect();
    if newer.count > lines.len() {
        lines.push(format!("  … and {} more", newer.count - lines.len()));
    }
    lines.join("\n")
}

/// Why the clone cannot be brought forward as it is.
fn refusal(source: &Path) -> Result<Option<String>> {
    let branch = said(git(source).args(["rev-parse", "--abbrev-ref", "HEAD"]))?;
    let changed = said(git(source).args(["status", "--porcelain", "--untracked-files=no"]))?;
    Ok(if branch != BRANCH {
        Some(format!("{} is on {branch}, not {BRANCH}", source.display()))
    } else if !changed.is_empty() {
        Some(format!("{} has changes not committed", source.display()))
    } else {
        None
    })
}

fn run(command: &mut Command) -> Result<()> {
    let name = format!("{command:?}").replace('"', "");
    println!("$ {name}");
    let status = command.status().with_context(|| name.clone())?;
    if !status.success() {
        bail!("{name} failed: nothing after it was done");
    }
    Ok(())
}

/// Where `cargo install` puts `otto`.
fn installed() -> PathBuf {
    let root = std::env::var_os("CARGO_INSTALL_ROOT").or_else(|| std::env::var_os("CARGO_HOME")).map(PathBuf::from);
    root.unwrap_or_else(|| crate::accounts::home().join(".cargo")).join("bin/otto")
}

/// `otto update`: what is new, a question, then the clone brought forward, `otto` built and installed.
pub async fn update(yes: bool) -> Result<()> {
    use std::io::{IsTerminal, Write};
    let source = source().context("the folder this otto was built in is gone: clone the repo and build it there")?;
    let Some(newer) = look_here().await? else {
        println!("Otto is up to date ({}).", built());
        Seen { newer: None, ..Seen::read() }.write();
        return Ok(());
    };
    println!("New since this build ({}):\n{}", built(), list(&newer));
    if let Some(why) = refusal(&source)? {
        bail!("not updated: {why}");
    }
    if !yes {
        if !std::io::stdin().is_terminal() {
            bail!("nothing changed: run it in a terminal, or with --yes once the owner agreed");
        }
        print!("Build and install it? The daemon restarts; your agents go on. [y/N] ");
        std::io::stdout().flush()?;
        let mut answer = String::new();
        std::io::stdin().read_line(&mut answer)?;
        if !matches!(answer.trim(), "y" | "Y" | "yes") {
            bail!("nothing changed");
        }
    }
    run(Command::new("git").arg("-C").arg(&source).args(["merge", "--ff-only", "--quiet", "FETCH_HEAD"]))?;
    run(Command::new("cargo").args(["install", "--locked", "--quiet", "--path"]).arg(source.join("daemon")))?;
    run(Command::new(installed()).arg("install"))?;
    Seen { newer: None, ..Seen::read() }.write();
    println!("Updated to {}.", newer.tip);
    if newer.is_app {
        println!("The apps changed too: build the desktop and the phone's anew (SETUP.md → The apps).");
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn run_git(folder: &Path, args: &[&str]) {
        let done = Command::new("git").arg("-C").arg(folder).args(["-c", "user.name=t", "-c", "user.email=t@example.com"]).args(args).output().unwrap();
        assert!(done.status.success(), "{args:?}: {}", String::from_utf8_lossy(&done.stderr));
    }

    fn commit(folder: &Path, file: &str, subject: &str) {
        std::fs::create_dir_all(folder.join(file).parent().unwrap()).unwrap();
        std::fs::write(folder.join(file), subject).unwrap();
        run_git(folder, &["add", "."]);
        run_git(folder, &["commit", "-qm", subject]);
    }

    #[test]
    fn what_the_remote_has_past_the_build_is_listed_and_the_clone_is_left_alone() {
        let folder = std::env::temp_dir().join(format!("otto-update-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&folder);
        let (remote, clone) = (folder.join("remote"), folder.join("clone"));
        std::fs::create_dir_all(&remote).unwrap();
        run_git(&remote, &["init", "-q", "-b", BRANCH]);
        commit(&remote, "daemon/a", "feat: one");
        run_git(&folder, &["clone", "-q", remote.to_str().unwrap(), clone.to_str().unwrap()]);
        let built = said(git(&clone).args(["rev-parse", "--short=7", "HEAD"])).unwrap();
        assert_eq!(look(&clone, &built).unwrap(), None);
        commit(&remote, "daemon/a", "fix: two");
        let newer = look(&clone, &built).unwrap().unwrap();
        assert_eq!((newer.count, newer.is_app), (1, false));
        assert!(newer.commits[0].ends_with("fix: two"));
        for n in 0..SHOWN {
            commit(&remote, "app/b", &format!("feat: app {n}"));
        }
        let newer = look(&clone, &built).unwrap().unwrap();
        assert_eq!((newer.count, newer.commits.len(), newer.is_app), (SHOWN + 1, SHOWN, true));
        assert!(list(&newer).ends_with("… and 1 more"));
        assert_eq!(said(git(&clone).args(["rev-parse", "--short=7", "HEAD"])).unwrap(), built);
        // A build ahead of the remote has nothing to update to.
        run_git(&clone, &["merge", "-q", "--ff-only", "FETCH_HEAD"]);
        commit(&clone, "daemon/c", "feat: mine");
        let ahead = said(git(&clone).args(["rev-parse", "--short=7", "HEAD"])).unwrap();
        assert_eq!(look(&clone, &ahead).unwrap(), None);
        assert_eq!(refusal(&clone).unwrap(), None);
        std::fs::write(clone.join("daemon/c"), "changed").unwrap();
        assert!(refusal(&clone).unwrap().unwrap().contains("not committed"));
        run_git(&clone, &["checkout", "-q", "-B", "side"]);
        assert!(refusal(&clone).unwrap().unwrap().contains("is on side"));
        assert!(look(&clone, "0000000").is_err(), "a build whose commit is not in the clone");
        let _ = std::fs::remove_dir_all(folder);
    }
}
