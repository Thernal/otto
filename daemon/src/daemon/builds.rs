//! Builds running on this computer (`docs/protocol` → The manager → Load → Builds), read from its processes every few
//! seconds: a Gradle, Cargo or Xcode build, a Docker, Flutter or Swift one, or one waiting in `otto queue` for the
//! build slot. A build is the agent's whose Claude Code it runs under — found by Claude Code's own session records
//! (`<config dir>/sessions/<pid>.json`) — else no agent's.
//!
//! An agent with a build running is building, whatever its turn does: a turn that ended while its build goes on has not
//! finished (`/live/…/build`), and the build holds a heavy load for it. Every build is in `/load/…/builds`; one no agent
//! started counts in `used` on its own.
//!
//! `daemon.json` → `builds` (`settings.rs`), read at each look: `watch` off reads no processes and clears every build,
//! `countOutside` off leaves the builds no agent started out of `used`, and `commands` names more builds ("make").

use super::Daemon;
use super::load::HEAVY;
use super::settings;
use crate::log::{log, now_ms};
use crate::protocol::{Build, LoadBuild, Millis};
use std::collections::{HashMap, HashSet};
use std::sync::Arc;
use std::time::Duration;

/// How often the processes are read.
const EVERY: Duration = Duration::from_secs(5);
/// How deep a process's parents are followed.
const DEPTH: usize = 64;

/// A process as `ps` lists it.
#[derive(Debug, Clone)]
pub(super) struct Process {
    pub(super) pid: u32,
    pub(super) parent: u32,
    /// How long it has run, in seconds.
    pub(super) ran: i64,
    pub(super) command: String,
}

/// A build: its outermost process, what it builds, and the session it runs under.
#[derive(Debug, Clone, PartialEq)]
struct Found {
    pid: u32,
    /// How long its process has run, in seconds.
    ran: i64,
    kind: String,
    queued: bool,
    session: Option<String>,
}

/// Keeps `/live/…/build` and `/load/…/builds` in step with the builds that run.
pub async fn keep(daemon: Arc<Daemon>) {
    // When each build began — its process's start, read once, so the time does not wobble — and an outside build's
    // folder: kept while its process runs.
    let mut since: HashMap<u32, Millis> = HashMap::new();
    let mut folders: HashMap<u32, String> = HashMap::new();
    let mut failed = false;
    loop {
        let wanted = settings::settings().builds;
        let listed = if wanted.watch { processes().await } else { Ok(Vec::new()) };
        match listed {
            Ok(listed) => {
                failed = false;
                let sessions = if listed.is_empty() { HashMap::new() } else { super::discover::session_pids() };
                let found = found(&listed, &sessions, &wanted.commands);
                let now = now_ms();
                let pids: HashSet<u32> = found.iter().map(|build| build.pid).collect();
                since.retain(|pid, _| pids.contains(pid));
                folders.retain(|pid, _| pids.contains(pid));
                for build in &found {
                    since.entry(build.pid).or_insert(now - build.ran * 1000);
                    if build.session.is_none() && !folders.contains_key(&build.pid) {
                        folders.insert(build.pid, folder_of(build.pid).await.unwrap_or_default());
                    }
                }
                daemon.set_builds(&found, &since, &folders).await;
            }
            Err(error) => {
                if !failed {
                    log!("builds: {error:#}");
                }
                failed = true;
            }
        }
        tokio::time::sleep(EVERY).await;
    }
}

impl Daemon {
    /// Gives each live session the build it runs, or none, and `/load` every build.
    async fn set_builds(&self, found: &[Found], since: &HashMap<u32, Millis>, folders: &HashMap<u32, String>) {
        let build = |found: &Found| Build { kind: found.kind.clone(), since: since.get(&found.pid).copied().unwrap_or(0), queued: found.queued };
        // Of a session's builds, the one building before one queued, the earliest first.
        let mut theirs: HashMap<&str, Build> = HashMap::new();
        for found in found {
            let Some(session) = found.session.as_deref() else { continue };
            let new = build(found);
            let better = |old: &Build| (new.queued, new.since) < (old.queued, old.since);
            if theirs.get(session).is_none_or(better) {
                theirs.insert(session, new);
            }
        }
        let mut builds = Vec::new();
        for (id, known) in self.sessions.all().await {
            let wanted = theirs.get(id.as_str()).cloned();
            if known.live.build != wanted {
                if known.live.build.is_none() || wanted.is_none() {
                    let what = wanted.as_ref().map_or_else(|| "none".to_owned(), |build| build.kind.clone());
                    log!("builds: {} → {what}", known.live.name.as_deref().unwrap_or(&id));
                }
                self.sessions.update(&id, |known| known.live.build = wanted.clone()).await;
            }
            for found in found.iter().filter(|found| found.session.as_deref() == Some(id.as_str())) {
                let label = known.live.repo.as_ref().map_or_else(|| known.live.project.clone(), |repo| repo.name.clone());
                builds.push(LoadBuild { build: build(found), label, session_id: Some(id.clone()) });
            }
        }
        // A build under a session the daemon does not hold as live is no agent's.
        let held: HashSet<String> = builds.iter().filter_map(|build| build.session_id.clone()).collect();
        for found in found.iter().filter(|found| found.session.as_ref().is_none_or(|session| !held.contains(session))) {
            let label = folders.get(&found.pid).filter(|folder| !folder.is_empty()).cloned().unwrap_or_else(|| found.kind.clone());
            builds.push(LoadBuild { build: build(found), label, session_id: None });
        }
        builds.sort_by(|one, other| (one.build.since, &one.label).cmp(&(other.build.since, &other.label)));
        if self.load.set_builds(builds) {
            self.load.changed.notify_one();
        }
    }
}

/// The points the builds no agent started hold: each a heavy one, unless it only waits for the slot; none while they are
/// not `counted` (`builds.countOutside`).
pub(super) fn outside_points(builds: &[LoadBuild], counted: bool) -> u32 {
    if !counted {
        return 0;
    }
    builds.iter().filter(|build| build.session_id.is_none() && !build.build.queued).map(|_| HEAVY).sum()
}

/// Every process, with its parent and command line.
pub(super) async fn processes() -> anyhow::Result<Vec<Process>> {
    let listed = tokio::process::Command::new("ps").args(["-axww", "-o", "pid=,ppid=,etime=,command="]).kill_on_drop(true).output();
    let output = tokio::time::timeout(Duration::from_secs(5), listed).await??;
    if !output.status.success() {
        anyhow::bail!("ps: {}", String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(parse(&String::from_utf8_lossy(&output.stdout)))
}

/// `ps`'s `pid ppid etime command` lines.
fn parse(listed: &str) -> Vec<Process> {
    listed
        .lines()
        .filter_map(|line| {
            let mut rest = line.trim_start();
            let mut field = || {
                let (word, after) = rest.split_once(char::is_whitespace).unwrap_or((rest, ""));
                rest = after.trim_start();
                word
            };
            let (pid, parent, ran) = (field().parse().ok()?, field().parse().ok()?, elapsed(field())?);
            Some(Process { pid, parent, ran, command: rest.trim().to_owned() })
        })
        .collect()
}

/// `ps`'s `etime`, `[[dd-]hh:]mm:ss`, in seconds.
fn elapsed(etime: &str) -> Option<i64> {
    let (days, clock) = etime.split_once('-').map_or(Ok((0, etime)), |(days, clock)| days.parse::<i64>().map(|days| (days, clock))).ok()?;
    let parts: Vec<i64> = clock.split(':').map(str::parse).collect::<Result<_, _>>().ok()?;
    let seconds = match parts[..] {
        [minutes, seconds] => minutes * 60 + seconds,
        [hours, minutes, seconds] => (hours * 60 + minutes) * 60 + seconds,
        _ => return None,
    };
    Some(days * 86_400 + seconds)
}

/// The builds among `processes`, each its outermost process — `otto queue`, then `gradlew`, then Gradle's own java are
/// one build — with the session whose Claude Code (`sessions`, by its pid) it runs under; `commands` the owner's own.
fn found(processes: &[Process], sessions: &HashMap<u32, String>, commands: &[String]) -> Vec<Found> {
    let parents: HashMap<u32, u32> = processes.iter().map(|process| (process.pid, process.parent)).collect();
    let above = |pid: u32| {
        std::iter::successors(parents.get(&pid).copied(), |pid| parents.get(pid).copied()).take_while(|pid| *pid > 1).take(DEPTH)
    };
    let kinds: HashMap<u32, String> =
        processes.iter().filter_map(|process| kind_of(&process.command, commands).map(|kind| (process.pid, kind))).collect();
    let mut found: Vec<Found> = processes
        .iter()
        .filter_map(|process| {
            let kind = kinds.get(&process.pid)?.clone();
            if above(process.pid).any(|pid| kinds.contains_key(&pid)) {
                return None;
            }
            // `otto queue` runs the build as its child once the slot is its: until then it has none.
            let queued = queues(&process.command) && !processes.iter().any(|other| other.parent == process.pid);
            let session = above(process.pid).find_map(|pid| sessions.get(&pid).cloned());
            Some(Found { pid: process.pid, ran: process.ran, kind, queued, session })
        })
        .collect();
    found.sort_by_key(|build| build.pid);
    found
}

fn base(word: &str) -> &str {
    word.rsplit('/').next().unwrap_or(word)
}

/// The command's program and its arguments, past a shell or an interpreter that runs a script (`/bin/sh ./gradlew
/// build`, `node /opt/homebrew/bin/pnpm build`).
fn program(command: &str) -> Option<(&str, Vec<&str>)> {
    let words: Vec<&str> = command.split_whitespace().collect();
    let (first, rest) = words.split_first()?;
    match base(first).trim_start_matches('-') {
        "sh" | "bash" | "zsh" | "dash" | "node" | "bun" | "deno" | "python" | "python3" | "ruby" | "perl" => {
            let (script, rest) = rest.split_first()?;
            (!script.starts_with('-')).then(|| (base(script), rest.to_vec()))
        }
        program => Some((program, rest.to_vec())),
    }
}

/// `otto queue -- …`.
fn queues(command: &str) -> bool {
    program(command).is_some_and(|(program, rest)| program == "otto" && rest.first() == Some(&"queue"))
}

/// What a process builds, by its command line — or the owner's `commands` ("npm run build") — `None` for anything else.
fn kind_of(command: &str, commands: &[String]) -> Option<String> {
    let (program, rest) = program(command)?;
    if program == "otto" {
        if rest.first() != Some(&"queue") {
            return None;
        }
        let after = rest.iter().position(|word| *word == "--").map_or(&rest[1..], |at| &rest[at + 1..]);
        return Some(kind_of(&after.join(" "), commands).unwrap_or_else(|| "build".to_owned()));
    }
    if let Some(kind) = known(program, &rest) {
        return Some(kind.to_owned());
    }
    commands.iter().map(|command| command.trim()).find(|command| owned(command, program, &rest)).map(str::to_owned)
}

/// Whether the owner's `command` ("npm run build") is the program and the arguments' first words.
fn owned(command: &str, program: &str, rest: &[&str]) -> bool {
    let words: Vec<&str> = command.split_whitespace().collect();
    words.split_first().is_some_and(|(first, after)| base(first) == program && rest.starts_with(after))
}

/// The builds Otto knows by itself.
fn known(program: &str, rest: &[&str]) -> Option<&'static str> {
    let has = |names: &[&str]| rest.iter().any(|word| names.contains(word));
    // The first word that is no option: `cargo +nightly --locked build` runs `build`.
    let verb = rest.iter().find(|word| !word.starts_with(['-', '+'])).copied().unwrap_or_default();
    match program {
        "java" if has(&["org.gradle.wrapper.GradleWrapperMain", "org.gradle.launcher.GradleMain"]) => Some("Gradle"),
        "gradlew" | "gradle" if !has(&["--stop", "--status", "--version", "help", "tasks", "projects"]) => Some("Gradle"),
        // An editor's check (rust-analyzer's, with JSON messages) is no build of the owner's.
        "cargo" if rest.iter().any(|word| word.starts_with("--message-format=json")) => None,
        "cargo" if matches!(verb, "build" | "b" | "test" | "t" | "nextest" | "bench" | "install" | "check" | "c" | "clippy") => {
            Some("Cargo")
        }
        "xcodebuild" if !has(&["-list", "-version", "-showsdks", "-showBuildSettings"]) => Some("Xcode"),
        "docker" if verb == "build" || (verb == "buildx" && has(&["build"])) => Some("Docker"),
        "flutter" if verb == "build" => Some("Flutter"),
        "swift" if verb == "build" => Some("Swift"),
        _ => None,
    }
}

/// The folder a process runs in, by its name: what a build no agent started is shown as.
async fn folder_of(pid: u32) -> Option<String> {
    let listed = tokio::process::Command::new("lsof").args(["-a", "-p", &pid.to_string(), "-d", "cwd", "-Fn"]).kill_on_drop(true).output();
    let output = tokio::time::timeout(Duration::from_secs(5), listed).await.ok()?.ok()?;
    let text = String::from_utf8_lossy(&output.stdout);
    let path = text.lines().find_map(|line| line.strip_prefix('n'))?;
    Some(base(path.trim_end_matches('/')).to_owned()).filter(|name| !name.is_empty())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_build_is_told_by_its_command_line() {
        let gradle_java = "/Users/me/.sdkman/candidates/java/current/bin/java -Xmx64m -Xdock:name=Gradle -classpath \
                           /x/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:assembleRelease";
        assert_eq!(kind_of(gradle_java, &[]), Some("Gradle".into()));
        assert_eq!(kind_of("java -Xmx2g org.gradle.launcher.daemon.bootstrap.GradleDaemon 8.14", &[]), None, "Gradle's daemon idles for hours");
        assert_eq!(kind_of("/bin/sh ./gradlew assembleDebug", &[]), Some("Gradle".into()));
        assert_eq!(kind_of("./gradlew --stop", &[]), None);
        assert_eq!(kind_of("otto queue -- ./gradlew :app:assembleRegressionRelease -x installGitHooks", &[]), Some("Gradle".into()));
        assert_eq!(kind_of("otto queue -- make dist", &[]), Some("build".into()));
        assert_eq!(kind_of("otto queue", &[]), Some("build".into()));
        assert_eq!(kind_of("otto send hello", &[]), None);
        assert_eq!(kind_of("/Users/me/.rustup/toolchains/stable/bin/cargo +nightly --locked build --release", &[]), Some("Cargo".into()));
        assert_eq!(kind_of("cargo run --release", &[]), None, "what it runs may go on for hours");
        assert_eq!(kind_of("cargo check --workspace --message-format=json-diagnostic-rendered-ansi", &[]), None);
        assert_eq!(kind_of("xcodebuild -scheme App build", &[]), Some("Xcode".into()));
        assert_eq!(kind_of("xcodebuild -list", &[]), None);
        assert_eq!(kind_of("docker buildx build .", &[]), Some("Docker".into()));
        assert_eq!(kind_of("/bin/zsh -c source snapshot.sh && eval './gradlew build'", &[]), None, "a tool call's shell is no build");
        assert_eq!(kind_of("-zsh", &[]), None);
        assert_eq!(kind_of("node /opt/homebrew/bin/pnpm build", &[]), None, "not one of Otto's own");
        assert_eq!(kind_of("", &[]), None);
    }

    #[test]
    fn the_owner_s_commands_are_builds_too() {
        let commands = ["make".to_owned(), " npm run build ".to_owned(), "pnpm build".to_owned()];
        assert_eq!(kind_of("/usr/bin/make -j8 dist", &commands), Some("make".into()));
        assert_eq!(kind_of("npm run build -- --prod", &commands), Some("npm run build".into()));
        assert_eq!(kind_of("npm run dev", &commands), None);
        assert_eq!(kind_of("node /opt/homebrew/bin/pnpm build", &commands), Some("pnpm build".into()));
        assert_eq!(kind_of("otto queue -- make dist", &commands), Some("make".into()));
        assert_eq!(kind_of("./gradlew build", &commands), Some("Gradle".into()), "Otto's own first");
        assert_eq!(kind_of("makefile-lint", &commands), None);
    }

    fn ps(rows: &[(u32, u32, &str)]) -> Vec<Process> {
        rows.iter().map(|(pid, parent, command)| Process { pid: *pid, parent: *parent, ran: 60, command: (*command).to_owned() }).collect()
    }

    #[test]
    fn a_build_is_its_outermost_process_and_the_agent_s_it_runs_under() {
        let listed = ps(&[
            (84488, 1, "tmux new -s Vault"),
            (30625, 84488, "-zsh"),
            (31179, 30625, "/Users/me/.local/bin/claude --model opus"),
            (57095, 31179, "/bin/zsh -c source snapshot.sh && eval 'otto queue -- ./gradlew build'"),
            (3921, 57095, "otto queue -- ./gradlew build"),
            (3922, 3921, "java -Xmx64m org.gradle.wrapper.GradleWrapperMain build"),
            (5000, 1, "/bin/zsh"),
            (5001, 5000, "cargo build --release"),
            (5002, 5001, "rustc --crate-name otto"),
        ]);
        let sessions = HashMap::from([(31179, "s1".to_owned())]);
        let found = found(&listed, &sessions, &[]);
        assert_eq!(
            found,
            [
                Found { pid: 3921, ran: 60, kind: "Gradle".into(), queued: false, session: Some("s1".into()) },
                Found { pid: 5001, ran: 60, kind: "Cargo".into(), queued: false, session: None },
            ]
        );
    }

    #[test]
    fn otto_queue_with_no_child_waits_for_the_slot() {
        let listed = ps(&[(10, 1, "claude"), (11, 10, "otto queue -- cargo build")]);
        let found = found(&listed, &HashMap::from([(10, "s1".to_owned())]), &[]);
        assert_eq!(found, [Found { pid: 11, ran: 60, kind: "Cargo".into(), queued: true, session: Some("s1".into()) }]);
    }

    #[test]
    fn ps_lines_are_read_with_their_spaces_and_times() {
        let listed = parse("  3921 57095    22:39 otto queue -- ./gradlew  build\n   1     0 3-04:05:06 /sbin/launchd\nnoise\n");
        assert_eq!(listed.len(), 2);
        let first = &listed[0];
        assert_eq!((first.pid, first.parent, first.ran, first.command.as_str()), (3921, 57095, 22 * 60 + 39, "otto queue -- ./gradlew  build"));
        assert_eq!(listed[1].ran, 3 * 86_400 + 4 * 3600 + 5 * 60 + 6);
        assert_eq!((elapsed("00:07"), elapsed("1:02:03"), elapsed("x"), elapsed("1:2:3:4")), (Some(7), Some(3723), None, None));
    }

    #[test]
    fn only_a_build_no_agent_started_counts_on_its_own() {
        let build = |session: Option<&str>, queued: bool| LoadBuild {
            build: Build { kind: "Gradle".into(), since: 1, queued },
            label: "x".into(),
            session_id: session.map(str::to_owned),
        };
        let builds = [build(Some("s1"), false), build(None, false), build(None, true)];
        assert_eq!(outside_points(&builds, true), HEAVY);
        assert_eq!(outside_points(&builds, false), 0, "builds.countOutside off");
    }
}
