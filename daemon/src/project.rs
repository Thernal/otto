//! A session's project as the owner names it, not as its folder is named: every app's repo sits in a folder called
//! `ComposeMultiplatform`. The vault's project hubs (`02 Projects/<Project>/<Project>.md`) give each project's
//! `root:`; the hub whose root holds the working directory names the project, and the repo below that root adds a
//! label — `~/Desktop/Projects/Otto/app/ComposeMultiplatform` → `Otto CMP`, `…/Otto/mac` → `Otto
//! CLI`, a project that is its own repo → `Otto`. No hub holds it: the folder's name, as before.
//!
//! The clients name it — a hook, the statusline, the MCP server, run by Claude Code — and the daemon only takes the
//! name: macOS keeps a program launchd runs out of `~/Documents`, where the vault lives ("Operation not permitted").

use crate::daemon::home_relative;
use crate::protocol::Repo;
use serde::{Deserialize, Serialize};
use std::path::{Path, PathBuf};
use std::sync::Mutex;
use std::time::{Duration, Instant};

const HUBS: &str = "02 Projects";
const ROOT: &str = "root: ";
/// Hooks name a session on every tool call: the hubs are read again after this long, not each time.
const HUBS_KEPT: Duration = Duration::from_secs(60);

/// A project hub: its name, the folder it roots and the repos its `repos:` lists.
#[derive(Debug, Clone, Default, Serialize, Deserialize)]
struct Hub {
    name: String,
    root: PathBuf,
    #[serde(default)]
    repos: Vec<PathBuf>,
    /// The root's main remote, cloned when the root is missing.
    #[serde(default)]
    remote: Option<String>,
    #[serde(default)]
    account: Option<String>,
    #[serde(default, rename = "workerModel")]
    worker_model: Option<String>,
    /// The note's `aliases:`, the hub's other names.
    #[serde(default)]
    aliases: Vec<String>,
}

/// A repo of the hubs, as `hubsList` offers it and `agentStart` opens it.
#[derive(Debug, Clone, PartialEq)]
pub struct Offered {
    pub hub: String,
    /// "Otto · app".
    pub name: String,
    pub folder: PathBuf,
    pub remote: Option<String>,
    pub account: Option<String>,
    pub worker_model: Option<String>,
    /// The hub's `aliases:`.
    pub aliases: Vec<String>,
}

/// Every repo of the hubs in `vault`, read now, or as `kept` holds them when the vault refuses: each hub's listed
/// repos, and its root when that is a git folder or the hub lists none.
pub fn repos(vault: &Path, kept: &Path) -> Vec<Offered> {
    let mut all = hubs(vault);
    if all.is_empty() {
        all = std::fs::read(kept).ok().and_then(|bytes| serde_json::from_slice(&bytes).ok()).unwrap_or_default();
    }
    all.sort_by(|one, other| one.name.cmp(&other.name));
    let mut offered = Vec::new();
    for hub in &all {
        let root = (hub.repos.is_empty() || hub.root.join(".git").exists() || (!hub.root.is_dir() && hub.remote.is_some()))
            .then(|| (hub.root.clone(), hub.remote.clone()));
        let listed = hub.repos.iter().map(|repo| (hub.root.join(repo), None));
        for (folder, remote) in root.into_iter().chain(listed) {
            let name = match repo_label(&folder, &hub.root) {
                Some(label) => format!("{} · {label}", hub.name),
                None => hub.name.clone(),
            };
            offered.push(Offered {
                hub: hub.name.clone(),
                name,
                folder,
                remote,
                account: hub.account.clone(),
                worker_model: hub.worker_model.clone(),
                aliases: hub.aliases.clone(),
            });
        }
    }
    offered
}

/// The checkout `path` belongs to — of a linked worktree, the repo it was made from — with its links followed; `None`
/// outside git.
pub fn checkout(path: &Path) -> Option<PathBuf> {
    let git = Git::of(path)?;
    let top = git.checkout.or_else(|| path.ancestors().find(|at| at.join(".git").exists()).map(Path::to_path_buf))?;
    Some(real(&top))
}

/// Whether `a` and `b` are in one repo: one checkout, a linked worktree counting as the repo it was made from;
/// outside git, one folder.
pub fn same_repo(a: &Path, b: &Path) -> bool {
    let repo = |path: &Path| checkout(path).unwrap_or_else(|| real(path));
    repo(a) == repo(b)
}

/// Where a session works: its repo by the hubs, and its branch and worktree by git.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct Place {
    #[serde(default)]
    pub repo: Option<Repo>,
    #[serde(default)]
    pub branch: Option<String>,
    #[serde(default)]
    pub worktree: Option<String>,
}

/// The place of `cwd`. The hooks and the statusline read it, which may read the vault where the daemon may not; each
/// read of the hubs is kept in `~/.config/otto/hubs.json`, which the daemon reads when the vault refuses it (for a
/// session it finds by itself).
pub fn place(cwd: &str) -> Place {
    if cwd.is_empty() {
        return Place::default();
    }
    placed(Path::new(cwd), &readable_hubs())
}

/// The vault's hubs, which are kept; else, the vault refusing (the daemon), the ones last kept.
fn readable_hubs() -> Vec<Hub> {
    let kept = crate::paths::config_dir().join("hubs.json");
    let hubs = hubs(&crate::paths::vault());
    if hubs.is_empty() {
        return std::fs::read(&kept).ok().and_then(|bytes| serde_json::from_slice(&bytes).ok()).unwrap_or_default();
    }
    if cfg!(not(test)) {
        // Not from a test, which reads the vault of whoever runs it.
        keep_hubs(&kept, &hubs);
    }
    hubs
}

/// Writes `hubs` to `path` when it holds something else.
fn keep_hubs(path: &Path, hubs: &[Hub]) {
    let Ok(json) = serde_json::to_vec(hubs) else { return };
    if std::fs::read(path).is_ok_and(|held| held == json) {
        return;
    }
    let _ = crate::paths::write_atomic(path, &json);
}

fn placed(cwd: &Path, hubs: &[Hub]) -> Place {
    let git = Git::of(cwd);
    // A worktree sits beside its repo, outside what the hub lists: it is the repo its checkout is.
    let in_checkout = git.as_ref().and_then(|git| {
        let (worktree, checkout) = (git.worktree.as_ref()?, git.checkout.as_ref()?);
        Some(checkout.join(cwd.strip_prefix(worktree).ok()?))
    });
    let repo = in_checkout.and_then(|path| repo_of(&path, hubs)).or_else(|| repo_of(cwd, hubs));
    Place {
        repo,
        branch: git.as_ref().and_then(|git| git.branch.clone()),
        worktree: git.and_then(|git| git.worktree).map(|path| home_relative(&path.to_string_lossy())),
    }
}

/// `path` with its links followed, as far as it exists.
fn real(path: &Path) -> PathBuf {
    std::fs::canonicalize(path).unwrap_or_else(|_| path.to_path_buf())
}

/// The repo holding `path`: of every hub's root and listed repos, the longest that holds it (of two alike, the one of
/// the deeper hub). Held by a root alone, a git folder between them is the repo.
fn repo_of(path: &Path, hubs: &[Hub]) -> Option<Repo> {
    let path = real(path);
    struct Held<'a> {
        depth: (usize, usize),
        hub: &'a Hub,
        folder: PathBuf,
        resolved: PathBuf,
        listed: bool,
    }
    let mut best: Option<Held<'_>> = None;
    for hub in hubs {
        let root_depth = hub.root.components().count();
        let listed = hub.repos.iter().map(|repo| (hub.root.join(repo), true));
        for (folder, listed) in std::iter::once((hub.root.clone(), false)).chain(listed) {
            let resolved = real(&folder);
            let depth = (resolved.components().count(), root_depth);
            if path.starts_with(&resolved) && best.as_ref().is_none_or(|held| depth > held.depth) {
                best = Some(Held { depth, hub, folder, resolved, listed });
            }
        }
    }
    let Held { hub, mut folder, resolved, listed, .. } = best?;
    if !listed
        && let Some(below) = path.ancestors().take_while(|at| *at != resolved).find(|at| at.join(".git").exists())
        && let Ok(rest) = below.strip_prefix(&resolved)
    {
        folder = folder.join(rest);
    }
    let name = match repo_label(&folder, &hub.root) {
        Some(label) => format!("{} · {label}", hub.name),
        None => hub.name.clone(),
    };
    Some(Repo { hub: hub.name.clone(), name, path: home_relative(&folder.to_string_lossy()) })
}

/// A repo's part of its name: its path below the hub's root, without a last folder that only says what it is built
/// with (`app/ComposeMultiplatform` → `app`); `None` for the root itself.
fn repo_label(folder: &Path, root: &Path) -> Option<String> {
    let below = folder.strip_prefix(root).ok().map(Path::to_path_buf).or_else(|| folder.file_name().map(PathBuf::from))?;
    let mut parts: Vec<String> = below.components().map(|part| part.as_os_str().to_string_lossy().into_owned()).collect();
    if parts.len() > 1 && parts.last().is_some_and(|last| label(last) == "CMP") {
        parts.pop();
    }
    (!parts.is_empty()).then(|| parts.join("/"))
}

/// What git says of a folder, read from its files.
struct Git {
    branch: Option<String>,
    /// The linked worktree's folder, and the checkout it belongs to.
    worktree: Option<PathBuf>,
    checkout: Option<PathBuf>,
}

impl Git {
    fn of(cwd: &Path) -> Option<Self> {
        let top = cwd.ancestors().find(|path| path.join(".git").exists())?;
        let dot = top.join(".git");
        // A folder in a checkout; a file naming the git folder in a worktree or a submodule.
        let directory = if dot.is_dir() {
            dot
        } else {
            top.join(std::fs::read_to_string(&dot).ok()?.strip_prefix("gitdir:")?.trim())
        };
        // Only a linked worktree's git folder has `commondir`.
        let common = std::fs::read_to_string(directory.join("commondir")).ok().map(|common| real(&directory.join(common.trim())));
        let branch = std::fs::read_to_string(directory.join("HEAD"))
            .ok()
            .and_then(|head| head.trim().strip_prefix("ref: refs/heads/").map(str::to_owned))
            // A reftable repo's HEAD file names no real branch.
            .filter(|branch| branch != ".invalid");
        Some(Self {
            branch,
            worktree: common.as_ref().map(|_| top.to_path_buf()),
            checkout: common
                .filter(|common| common.file_name().is_some_and(|name| name == ".git"))
                .and_then(|common| common.parent().map(Path::to_path_buf)),
        })
    }
}

static CACHE: Mutex<Option<(Instant, Vec<Hub>)>> = Mutex::new(None);

/// The project `cwd` belongs to, named by the vault's hubs (the kept ones where the vault refuses); else its folder's
/// name.
pub fn name(cwd: &str) -> String {
    let Ok(mut cache) = CACHE.lock() else { return folder(cwd) };
    if cache.as_ref().is_none_or(|(read, _)| read.elapsed() > HUBS_KEPT) {
        *cache = Some((Instant::now(), readable_hubs()));
    }
    let hubs = cache.as_ref().map(|(_, hubs)| hubs.as_slice()).unwrap_or_default();
    named(Path::new(cwd), hubs).unwrap_or_else(|| folder(cwd))
}

/// The alias a worker in `cwd` runs under, by the `account:` of the hub whose root holds it.
pub fn account(cwd: &str) -> Option<String> {
    hub_field(cwd, "account: ")
}

/// The one model a worker in `cwd` runs on throughout, lead and subagents, by the `worker-model:` of the hub whose
/// root holds it — for a project whose code only the stronger model should write.
pub fn worker_model(cwd: &str) -> Option<String> {
    hub_field(cwd, "worker-model: ")
}

/// A frontmatter field (`key` with its `: `) of the deepest hub whose root holds `cwd`, when that hub has it.
fn hub_field(cwd: &str, key: &str) -> Option<String> {
    let vault = crate::paths::vault();
    let home = crate::accounts::home();
    let folders = std::fs::read_dir(vault.join(HUBS)).ok()?;
    let mut best: Option<(usize, String)> = None;
    for folder in folders.flatten() {
        let name = folder.file_name().to_string_lossy().into_owned();
        let Ok(note) = std::fs::read_to_string(folder.path().join(format!("{name}.md"))) else { continue };
        let Some(frontmatter) = note.strip_prefix("---\n").and_then(|rest| rest.split("\n---").next()) else { continue };
        let field = |key: &str| frontmatter.lines().find_map(|line| line.strip_prefix(key)).map(|value| value.trim().trim_matches('"').to_owned());
        let (Some(root), Some(account)) = (field(ROOT), field(key)) else { continue };
        let root = match root.strip_prefix("~/") {
            Some(rest) => home.join(rest),
            None => PathBuf::from(root),
        };
        let depth = root.components().count();
        if Path::new(cwd).starts_with(&root) && best.as_ref().is_none_or(|(best, _)| depth > *best) && !account.is_empty() {
            best = Some((depth, account));
        }
    }
    best.map(|(_, account)| account)
}

/// `cwd`'s last folder: what names a project no hub holds.
pub fn folder(cwd: &str) -> String {
    Path::new(cwd).file_name().map(|name| name.to_string_lossy().into_owned()).unwrap_or_default()
}

/// The hub with the longest root holding `cwd`, and the label of the repo below that root that holds it: the
/// nearest folder with a `.git` below the root, else — the root being no repo itself — the folder right below it.
fn named(cwd: &Path, hubs: &[Hub]) -> Option<String> {
    let hub = hubs.iter().filter(|hub| cwd.starts_with(&hub.root)).max_by_key(|hub| hub.root.components().count())?;
    let below = cwd.strip_prefix(&hub.root).ok()?;
    let repo = cwd.ancestors().take_while(|path| *path != hub.root).find(|path| path.join(".git").exists());
    let folder = match repo {
        Some(repo) => repo.file_name(),
        None if !hub.root.join(".git").exists() => below.components().next().map(|first| first.as_os_str()),
        None => None,
    };
    let label = folder.map(|folder| label(&folder.to_string_lossy())).unwrap_or_default();
    Some(if label.is_empty() { hub.name.clone() } else { format!("{} {label}", hub.name) })
}

/// Every hub in `vault`: a note named after its folder, with a `root:` in its frontmatter.
fn hubs(vault: &Path) -> Vec<Hub> {
    let home = crate::accounts::home();
    let Ok(folders) = std::fs::read_dir(vault.join(HUBS)) else { return Vec::new() };
    folders
        .flatten()
        .filter_map(|folder| {
            let name = folder.file_name().to_string_lossy().into_owned();
            let note = std::fs::read_to_string(folder.path().join(format!("{name}.md"))).ok()?;
            let frontmatter = note.strip_prefix("---\n")?.split("\n---").next()?;
            let root = frontmatter.lines().find_map(|line| line.strip_prefix(ROOT))?;
            let root = root.trim().trim_matches('"');
            let root = match root.strip_prefix("~/") {
                Some(rest) => home.join(rest),
                None => PathBuf::from(root),
            };
            let repos = listed(frontmatter, "repos:")
                .into_iter()
                .map(|repo| match repo.strip_prefix("~/") {
                    Some(rest) => home.join(rest),
                    None => PathBuf::from(repo),
                })
                .collect();
            let field = |key: &str| {
                let value = frontmatter.lines().find_map(|line| line.strip_prefix(key))?.trim().trim_matches('"');
                (!value.is_empty()).then(|| value.to_owned())
            };
            let (remote, account, worker_model) = (field("remote:"), field("account:"), field("worker-model:"));
            let aliases = listed(frontmatter, "aliases:");
            (!root.as_os_str().is_empty()).then_some(Hub { name, root, repos, remote, account, worker_model, aliases })
        })
        .collect()
}

/// The frontmatter's list under `key` (`repos:`), written `[a, b]` or a line each (`  - a`).
fn listed(frontmatter: &str, key: &str) -> Vec<String> {
    let mut lines = frontmatter.lines().skip_while(|line| !line.starts_with(key));
    let Some(first) = lines.next() else { return Vec::new() };
    let inline = first[key.len()..].trim();
    let items: Vec<&str> = if inline.is_empty() {
        lines.map_while(|line| line.trim_start().strip_prefix("- ")).collect()
    } else {
        inline.trim_start_matches('[').trim_end_matches(']').split(',').collect()
    };
    items
        .into_iter()
        .map(|item| item.trim().trim_matches(['"', '\'']).trim_end_matches('/').to_owned())
        .filter(|item| !item.is_empty())
        .collect()
}

/// A repo folder as a word: `ComposeMultiplatform` → `CMP`, `cli` → `CLI`, `design-kit` → `Design Kit`.
fn label(folder: &str) -> String {
    let key: String = folder.chars().filter(|c| c.is_alphanumeric()).collect::<String>().to_lowercase();
    match key.as_str() {
        "composemultiplatform" | "cmp" => return "CMP".to_owned(),
        "cli" => return "CLI".to_owned(),
        "ios" => return "iOS".to_owned(),
        "api" => return "API".to_owned(),
        _ => {}
    }
    let mut words: Vec<String> = Vec::new();
    let mut word = String::new();
    for c in folder.chars() {
        let starts = c.is_uppercase() && word.chars().last().is_some_and(char::is_lowercase);
        if !c.is_alphanumeric() || starts {
            words.extend((!word.is_empty()).then(|| std::mem::take(&mut word)));
        }
        if c.is_alphanumeric() {
            word.push(c);
        }
    }
    words.extend((!word.is_empty()).then_some(word));
    words
        .iter()
        .map(|word| {
            let mut chars = word.chars();
            chars.next().map(|first| first.to_uppercase().chain(chars).collect()).unwrap_or_default()
        })
        .collect::<Vec<String>>()
        .join(" ")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_repo_folder_is_a_word() {
        assert_eq!(label("ComposeMultiplatform"), "CMP");
        assert_eq!(label("compose-multiplatform"), "CMP");
        assert_eq!(label("cli"), "CLI");
        assert_eq!(label("design"), "Design");
        assert_eq!(label("design-kit"), "Design Kit");
        assert_eq!(label("ios"), "iOS");
        assert_eq!(label("Desktop"), "Desktop");
    }

    #[test]
    fn the_hub_names_the_project_and_the_repo_adds_its_label() {
        let work = std::env::temp_dir().join(format!("otto-project-{}", std::process::id()));
        let otto = work.join("Projects/Otto");
        let kits = work.join("Framework/ComposeMultiplatform");
        let nav = kits.join("nav-kit");
        for repo in [otto.join("mobile/ComposeMultiplatform"), otto.join("cli"), nav.clone()] {
            std::fs::create_dir_all(repo.join(".git")).unwrap();
        }
        std::fs::create_dir_all(otto.join("design/screens")).unwrap();
        let hubs = [
            Hub { name: "Otto".to_owned(), root: otto.clone(), repos: Vec::new(), ..Hub::default() },
            Hub { name: "Kits".to_owned(), root: kits.clone(), repos: Vec::new(), ..Hub::default() },
            Hub { name: "nav-kit".to_owned(), root: nav.clone(), repos: Vec::new(), ..Hub::default() },
        ];
        let name = |cwd: PathBuf| named(&cwd, &hubs);
        assert_eq!(name(otto.join("mobile/ComposeMultiplatform")).as_deref(), Some("Otto CMP"));
        assert_eq!(name(otto.join("mobile/ComposeMultiplatform/features/home")).as_deref(), Some("Otto CMP"));
        assert_eq!(name(otto.join("cli")).as_deref(), Some("Otto CLI"));
        assert_eq!(name(otto.join("design/screens")).as_deref(), Some("Otto Design"));
        assert_eq!(name(otto.clone()).as_deref(), Some("Otto"));
        assert_eq!(name(nav.join("src")).as_deref(), Some("nav-kit"));
        assert_eq!(name(kits.join("console")).as_deref(), Some("Kits Console"));
        assert_eq!(name(work.join("Elsewhere")), None);
        std::fs::remove_dir_all(&work).unwrap();
    }

    #[test]
    fn a_hub_is_a_note_named_after_its_folder_with_a_root() {
        let vault = std::env::temp_dir().join(format!("otto-vault-{}", std::process::id()));
        let hub = vault.join(HUBS).join("Jotter");
        std::fs::create_dir_all(&hub).unwrap();
        let note = "---\ntype: project\nroot: ~/Desktop/Projects/Jotter\n---\n# Jotter\n";
        std::fs::write(hub.join("Jotter.md"), note).unwrap();
        std::fs::create_dir_all(vault.join(HUBS).join("Loose")).unwrap();
        let hubs = hubs(&vault);
        assert_eq!(hubs.len(), 1);
        assert_eq!(hubs[0].name, "Jotter");
        assert_eq!(hubs[0].root, crate::accounts::home().join("Desktop/Projects/Jotter"));
        std::fs::remove_dir_all(&vault).unwrap();
    }

    fn git(folder: &Path, arguments: &[&str]) {
        let done = std::process::Command::new("git")
            .arg("-C")
            .arg(folder)
            .args(["-c", "user.name=t", "-c", "user.email=t@t", "-c", "commit.gpgsign=false"])
            .args(arguments)
            .output()
            .expect("git runs");
        assert!(done.status.success(), "git {arguments:?}: {}", String::from_utf8_lossy(&done.stderr));
    }

    #[test]
    fn a_hubs_repos_are_read_inline_or_a_line_each() {
        assert_eq!(listed("root: ~/a\nrepos: [app/ComposeMultiplatform, \"mac\"]\nremote:", "repos:"), ["app/ComposeMultiplatform", "mac"]);
        assert_eq!(listed("repos:\n  - frontends/demo\n  - mobiles/cmp/\nremote:", "repos:"), ["frontends/demo", "mobiles/cmp"]);
        assert!(listed("repos: []\nremote:", "repos:").is_empty());
        assert!(listed("root: ~/a", "repos:").is_empty());
    }

    #[test]
    fn a_folder_is_in_the_longest_repo_that_holds_it() {
        let work = real(&std::env::temp_dir()).join(format!("otto-repo-{}", std::process::id()));
        let otto = work.join("Otto");
        let nested = otto.join("app/kit");
        for repo in [otto.join("app/ComposeMultiplatform"), otto.join("mac"), otto.join("loose/tool"), nested.clone()] {
            std::fs::create_dir_all(repo.join(".git")).unwrap();
        }
        std::fs::create_dir_all(otto.join("mac/src")).unwrap();
        std::fs::create_dir_all(otto.join("notes")).unwrap();
        let hubs = [
            Hub { name: "Otto".into(), root: otto.clone(), repos: vec!["app/ComposeMultiplatform".into(), "mac".into()], ..Hub::default() },
            Hub { name: "Kit".into(), root: nested.clone(), repos: Vec::new(), ..Hub::default() },
        ];
        let at = |cwd: PathBuf| repo_of(&cwd, &hubs).map(|repo| (repo.name, repo.path));
        let named = |name: &str, path: &Path| Some((name.to_owned(), path.to_string_lossy().into_owned()));
        assert_eq!(at(otto.join("app/ComposeMultiplatform/features")), named("Otto · app", &otto.join("app/ComposeMultiplatform")));
        assert_eq!(at(otto.join("mac/src")), named("Otto · mac", &otto.join("mac")));
        // A nested hub is longer than its parent's root.
        assert_eq!(at(nested.join("src")), named("Kit", &nested));
        // A repo the hub does not list, below its root; and a folder that is in none.
        assert_eq!(at(otto.join("loose/tool")), named("Otto · loose/tool", &otto.join("loose/tool")));
        assert_eq!(at(otto.join("notes")), named("Otto", &otto));
        assert_eq!(at(work.join("Elsewhere")), None);
        std::fs::remove_dir_all(&work).unwrap();
    }

    #[test]
    fn git_gives_the_branch_and_a_worktree_is_its_checkouts_repo() {
        let work = real(&std::env::temp_dir()).join(format!("otto-place-{}", std::process::id()));
        let repo = work.join("Otto/mac");
        std::fs::create_dir_all(repo.join("src")).unwrap();
        git(&repo, &["init", "-q", "-b", "main"]);
        std::fs::write(repo.join("src/a"), "a").unwrap();
        git(&repo, &["add", "."]);
        git(&repo, &["commit", "-q", "-m", "a"]);
        // The hub's root is the repo itself, so its worktrees are outside it.
        let hubs = [Hub { name: "Otto".into(), root: repo.clone(), repos: Vec::new(), ..Hub::default() }];
        let place = placed(&repo.join("src"), &hubs);
        assert_eq!((place.branch.as_deref(), place.worktree), (Some("main"), None));
        let tree = work.join("Otto/mac.worktrees/feat-x");
        git(&repo, &["worktree", "add", "-q", "-b", "feat/x", tree.to_str().unwrap()]);
        let place = placed(&tree.join("src"), &hubs);
        assert_eq!(place.branch.as_deref(), Some("feat/x"));
        assert_eq!(place.worktree.as_deref(), tree.to_str());
        assert_eq!(place.repo.map(|found| (found.name, found.path)), Some(("Otto".to_owned(), repo.to_string_lossy().into_owned())));
        git(&repo, &["checkout", "-q", "--detach"]);
        assert_eq!(placed(&repo, &hubs).branch, None);
        assert_eq!(placed(&work, &hubs), Place::default());
        std::fs::remove_dir_all(&work).unwrap();
    }

    #[test]
    fn a_worktree_is_its_repos_and_another_repo_or_a_loose_folder_is_not() {
        let work = real(&std::env::temp_dir()).join(format!("otto-same-repo-{}", std::process::id()));
        let (repo, other, loose) = (work.join("Atlas"), work.join("console"), work.join("loose"));
        for folder in [&repo, &other] {
            std::fs::create_dir_all(folder.join("src")).unwrap();
            git(folder, &["init", "-q", "-b", "main"]);
            std::fs::write(folder.join("src/a"), "a").unwrap();
            git(folder, &["add", "."]);
            git(folder, &["commit", "-q", "-m", "a"]);
        }
        std::fs::create_dir_all(loose.join("in")).unwrap();
        let tree = work.join("Atlas.worktrees/feat-x");
        git(&repo, &["worktree", "add", "-q", "-b", "feat/x", tree.to_str().unwrap()]);
        assert!(same_repo(&repo, &repo.join("src")));
        assert!(same_repo(&repo, &tree) && same_repo(&tree.join("src"), &repo));
        assert!(!same_repo(&repo, &other) && !same_repo(&tree, &other.join("src")));
        assert!(same_repo(&loose, &loose) && !same_repo(&loose, &loose.join("in")) && !same_repo(&loose, &repo));
        std::fs::remove_dir_all(&work).unwrap();
    }
}
