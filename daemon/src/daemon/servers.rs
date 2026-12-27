//! Which of a session's background jobs are servers, told by what their processes do: a script of one's own may serve
//! under any name, which its command does not tell (`ending::waits_on` knows the usual ones by theirs). A job listens on
//! a port when a process of its does; the job of a process is the one whose output file it, or a parent of it, writes to
//! (`…/tasks/<job id>.output`).

use super::builds::{self, Process};
use super::ending;
use crate::log::log;
use serde_json::Value;
use std::collections::{HashMap, HashSet};
use std::time::Duration;

/// How deep a process's parents are followed.
const DEPTH: usize = 64;
const PATIENCE: Duration = Duration::from_secs(3);

/// The `Stop` hook's `input` without the background jobs that serve. When the processes cannot be read, as it is.
pub(super) async fn leave_out(mut input: Value) -> Value {
    let jobs = input["background_tasks"].as_array().map(Vec::as_slice).unwrap_or_default();
    let unsure: HashSet<String> =
        jobs.iter().filter(|job| ending::may_serve(job)).filter_map(|job| job["id"].as_str()).map(str::to_owned).collect();
    if unsure.is_empty() {
        return input;
    }
    let servers = serving(&unsure).await;
    if !servers.is_empty()
        && let Some(jobs) = input.get_mut("background_tasks").and_then(Value::as_array_mut)
    {
        log!("servers: not waited on, they listen on a port: {servers:?}");
        jobs.retain(|job| !job["id"].as_str().is_some_and(|id| servers.contains(id)));
    }
    input
}

/// Those of `jobs` that listen on a port now.
async fn serving(jobs: &HashSet<String>) -> HashSet<String> {
    let listening = async {
        let listed = lsof(&["-nP", "-iTCP", "-sTCP:LISTEN", "-t"]).await?;
        Some(listed.lines().filter_map(|pid| pid.trim().parse().ok()).collect::<Vec<u32>>())
    };
    let (Some(listening), Ok(processes)) = tokio::join!(listening, builds::processes()) else { return HashSet::new() };
    let processes: HashMap<u32, Process> = processes.into_iter().map(|process| (process.pid, process)).collect();
    let pids: HashSet<String> = listening.iter().flat_map(|pid| line_of(*pid, &processes)).map(|pid| pid.to_string()).collect();
    if pids.is_empty() {
        return HashSet::new();
    }
    let pids = pids.into_iter().collect::<Vec<_>>().join(",");
    let Some(files) = lsof(&["-nP", "-a", "-p", &pids, "-d", "1,2", "-Fpn"]).await else { return HashSet::new() };
    let writes = writes(&files);
    listening.iter().filter_map(|pid| job_of(*pid, &processes, &writes, jobs)).collect()
}

/// The process and its parents, itself first.
fn line_of(pid: u32, processes: &HashMap<u32, Process>) -> Vec<u32> {
    std::iter::successors(Some(pid), |pid| processes.get(pid).map(|process| process.parent)).take_while(|pid| *pid > 1).take(DEPTH).collect()
}

/// The one of `jobs` the listening process `pid` serves for; none when it is part of a build or a test run, which ends.
fn job_of(pid: u32, processes: &HashMap<u32, Process>, writes: &HashMap<u32, String>, jobs: &HashSet<String>) -> Option<String> {
    let line = line_of(pid, processes);
    // Above the job's outermost process is Claude Code.
    let outermost = line.iter().rposition(|pid| writes.get(pid).is_some_and(|job| jobs.contains(job)))?;
    let ends = line[..=outermost]
        .iter()
        .filter_map(|pid| processes.get(pid))
        .any(|process| !is_calls_shell(&process.command) && ending::finishes(&process.command));
    (!ends).then(|| writes[&line[outermost]].clone())
}

/// The shell a tool call runs in: its line is the call's whole text, any word in it, and the processes under it tell
/// what runs.
fn is_calls_shell(command: &str) -> bool {
    let mut words = command.split_whitespace();
    words.next().is_some_and(|program| matches!(program.rsplit('/').next(), Some("sh" | "bash" | "zsh"))) && words.next() == Some("-c")
}

/// The job whose output file each process has as its output, from `lsof -Fpn`.
fn writes(listed: &str) -> HashMap<u32, String> {
    let mut writes = HashMap::new();
    let mut pid = 0;
    for line in listed.lines() {
        if let Some(of) = line.strip_prefix('p') {
            pid = of.parse().unwrap_or(0);
        } else if let Some(job) = line.strip_prefix('n').and_then(|path| path.strip_suffix(".output"))
            && let Some((_, job)) = job.rsplit_once("/tasks/")
        {
            writes.insert(pid, job.to_owned());
        }
    }
    writes
}

/// What `lsof` lists; its exit code only says that something asked for was not there.
async fn lsof(args: &[&str]) -> Option<String> {
    let listed = tokio::process::Command::new("lsof").args(args).kill_on_drop(true).output();
    let output = tokio::time::timeout(PATIENCE, listed).await.ok()?.ok()?;
    Some(String::from_utf8_lossy(&output.stdout).into_owned())
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    fn processes(listed: &[(u32, u32, &str)]) -> HashMap<u32, Process> {
        listed.iter().map(|(pid, parent, command)| (*pid, Process { pid: *pid, parent: *parent, ran: 5, command: (*command).to_owned() })).collect()
    }

    #[test]
    fn a_listening_process_serves_for_the_job_it_writes_to() {
        let processes = processes(&[
            (10, 1, "claude --model opus run every test"),
            (20, 10, "node /work/share.mjs"),
            (30, 10, "/bin/zsh -c source snapshot.sh && eval 'cd site; node share.mjs > out.log # test'"),
            (31, 30, "node share.mjs"),
            (40, 10, "/bin/zsh -c source snapshot.sh && eval 'sh all.sh'"),
            (41, 40, "cargo test -p shop"),
            (42, 41, "/work/target/debug/deps/shop-1a2b"),
        ]);
        let listed = "p10\nf1\nn/dev/ttys001\np20\nf1\nn/tmp/s/tasks/b1.output\nf2\nn/tmp/s/tasks/b1.output\n\
                      p30\nf1\nn/tmp/s/tasks/b2.output\np31\nf1\nn/work/site/out.log\np40\nf1\nn/tmp/s/tasks/b3.output\n";
        let writes = writes(listed);
        let jobs: HashSet<String> = ["b1", "b2", "b3"].map(str::to_owned).into();
        let job = |pid| job_of(pid, &processes, &writes, &jobs);
        assert_eq!(job(20).as_deref(), Some("b1"));
        assert_eq!(job(31).as_deref(), Some("b2"), "its own output is elsewhere: its shell's tells");
        assert_eq!(job(42), None, "a test's server goes with the test");
        assert_eq!(job(10), None, "Claude Code itself listens too");
        assert_eq!(job_of(20, &processes, &writes, &HashSet::new()), None, "no job of this session");
    }

    #[tokio::test]
    async fn a_script_that_listens_is_left_out_and_one_that_works_is_not() {
        let folder = std::env::temp_dir().join(format!("otto-servers-{}", std::process::id()));
        std::fs::create_dir_all(folder.join("tasks")).unwrap();
        let run = |id: &str, script: &str| {
            let output = std::fs::File::create(folder.join(format!("tasks/{id}.output"))).unwrap();
            std::process::Command::new("python3").args(["-u", "-c", script]).stdout(output).spawn()
        };
        let share = run("bshare", "import socket,time; s=socket.create_server(('127.0.0.1',0)); print('ready'); time.sleep(60)");
        let work = run("bwork", "import time; print('ready'); time.sleep(60)");
        let (Ok(mut share), Ok(mut work)) = (share, work) else { return };
        let ready = |id: &str| std::fs::read_to_string(folder.join(format!("tasks/{id}.output"))).is_ok_and(|said| said.contains("ready"));
        for _ in 0..200 {
            if ready("bshare") && ready("bwork") {
                break;
            }
            tokio::time::sleep(Duration::from_millis(50)).await;
        }
        let job = |id: &str| json!({ "id": id, "type": "shell", "description": id, "command": format!("exec node {id}.mjs") });
        let has_lsof = lsof(&["-v"]).await.is_some();
        let input = leave_out(json!({ "background_tasks": [job("bshare"), job("bwork")] })).await;
        for child in [&mut share, &mut work] {
            child.kill().unwrap();
            child.wait().unwrap();
        }
        std::fs::remove_dir_all(&folder).unwrap();
        if has_lsof {
            assert_eq!(input, json!({ "background_tasks": [job("bwork")] }));
        }
    }
}
