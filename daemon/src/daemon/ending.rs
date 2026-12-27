//! How an agent stands once its turn ended, when it did not say (`otto status`): what of its own it still waits on, a
//! question it ended with, or — when neither tells — what it answers to one question of Otto's.

use serde_json::Value;

/// What a turn that ends unsaid, after it started work elsewhere, is asked. Asked once: the end after it stands.
pub(super) const ASK: &str = "Otto: this turn started work outside this computer and ends without a status. Say how it stands with one \
     command, and write nothing else: `otto status pending --about \"…\"` while you wait on it, `otto status waiting --about \"…\"` when \
     you need the owner, `otto status done` when nothing is left.";

/// What a turn that ends unsaid is asked when its last words may want something of the owner (`may_ask`).
pub(super) const ASK_OWNER: &str = "Otto: this turn's last words may ask the owner for something, and it ends without a status. Say how it \
     stands with one command, and write nothing else: `otto status waiting --about \"…\"` when you need the owner's answer, \
     `otto status pending --about \"…\"` while you wait on something else, `otto status done` when nothing is left.";

/// What asks the owner for an answer without a question mark, in the languages the owner's agents write.
const REQUESTS: &[&str] = &[
    "let me know", "tell me", "reply with", "please answer", "please confirm", "please choose", "please pick", "please review", "your call",
    "your decision", "your answer", "your answers", "your approval", "cavab ver", "cavab verin", "cavabını gözləyirəm", "seç", "seçin",
    "təsdiqlə", "təsdiqləyin", "təsdiqini gözləyirəm", "qərar ver", "qərar verin", "mənə de", "mənə yaz", "fikrini de", "fikrini yaz",
];

/// An answer to `ASK` up to this long is about the status: what the turn said before it stays its last message.
const REMARK: usize = 200;

/// What an agent waits on at the end of its turn, from the hook's `input`: the first of its background jobs that comes
/// to an end by itself, else its next scheduled wake-up.
pub(super) fn waits_on(input: &Value) -> Option<String> {
    let entries = |key: &str| input[key].as_array().map(Vec::as_slice).unwrap_or_default();
    let text = |entry: &Value, key: &str| entry[key].as_str().map(str::trim).filter(|text| !text.is_empty()).map(str::to_owned);
    let job = entries("background_tasks").iter().find(|job| {
        // A teammate stays until it is dismissed.
        job["type"] != "teammate" && !job["command"].as_str().is_some_and(is_endless)
    });
    if let Some(job) = job {
        return Some(text(job, "description").or_else(|| text(job, "type")).unwrap_or_else(|| "a background job".to_owned()));
    }
    (!entries("session_crons").is_empty()).then(|| "a scheduled wake-up".to_owned())
}

/// The question `message` ends with: its last sentence, when that asks.
pub(super) fn question(message: &str) -> Option<String> {
    let last = message.trim().lines().next_back()?.trim().trim_end_matches(['*', '_', '`', ')', '"', '”']);
    let body = last.strip_suffix('?')?;
    let start = [". ", "! ", "? ", ": "].iter().filter_map(|end| body.rfind(end).map(|at| at + end.len())).max().unwrap_or(0);
    let asked = last[start..].trim_start_matches(['*', '_', '-', '>', '#', ' ']);
    (!asked.trim_end_matches('?').is_empty()).then(|| asked.to_owned())
}

/// Whether the end of `message` may want something of the owner: a question in it that is not its last sentence, or a
/// request in words. Only a hint, for `question` to be sure of: the agent is asked.
pub(super) fn may_ask(message: &str) -> bool {
    let blocks: Vec<&str> = message.trim().split("\n\n").map(str::trim).filter(|block| !block.is_empty()).collect();
    // The choices a question lists come after it.
    let is_list = |block: &str| block.starts_with(['-', '*', '•']) && !block.starts_with("**") || block.starts_with(|c: char| c.is_ascii_digit());
    let from = blocks.iter().rposition(|block| !is_list(block)).unwrap_or(0);
    let end = blocks[from.min(blocks.len())..].join("\n").to_lowercase();
    let asks = end.split_whitespace().any(|word| {
        let word = word.trim_end_matches(['*', '_', '`', ')', '"', '”']);
        word.ends_with('?') && word.contains(char::is_alphabetic) && !word.contains("://")
    });
    let words = format!(" {} ", end.split(|c: char| !c.is_alphanumeric()).filter(|word| !word.is_empty()).collect::<Vec<_>>().join(" "));
    asks || REQUESTS.iter().any(|request| words.contains(&format!(" {request} ")))
}

/// Whether `command` starts work that goes on elsewhere, which no list of this session's jobs has: a push, a CI run.
pub(super) fn starts_elsewhere(command: &str) -> bool {
    command.contains("/dispatches")
        || parts(command).any(|words| match words.split_first() {
            Some((program, rest)) if base(program) == "git" => rest.contains(&"push") && !rest.contains(&"stash"),
            Some((program, rest)) if matches!(base(program), "gh" | "glab") => rest
                .windows(2)
                .any(|pair| matches!(pair, ["workflow" | "ci", "run"] | ["run", "rerun"] | ["pr" | "mr" | "release", "create"])),
            _ => false,
        })
}

/// The last message of a turn that was asked (`ASK`): `before` it, unless what came after says more than the status.
pub(super) fn last_message(before: String, after: &str) -> String {
    if after.chars().count() > REMARK { after.to_owned() } else { before }
}

/// Whether the background `job` may be a server its command does not tell: `servers` looks at its processes.
pub(super) fn may_serve(job: &Value) -> bool {
    job["type"] == "shell" && job["command"].as_str().is_some_and(|command| !is_endless(command) && !finishes(command))
}

/// Whether `command` builds or tests, so it ends, whatever port it listens on meanwhile.
pub(super) fn finishes(command: &str) -> bool {
    let command = without_heredocs(command);
    parts(&command).any(|words| {
        let Some(program) = words.first() else { return false };
        match base(program) {
            "gradle" | "gradlew" | "xcodebuild" => true,
            _ => words.iter().any(|word| {
                base(word).split([':', '-', '_', '.']).any(|word| {
                    matches!(
                        word,
                        "test" | "tests" | "build" | "check" | "e2e" | "lint" | "bench" | "pytest" | "vitest" | "jest" | "playwright" | "cypress"
                    )
                })
            }),
        }
    }) || command.contains("otto queue")
}

/// `command` without the texts it writes to files or hands to a program (`<<'E'` … `E`).
fn without_heredocs(command: &str) -> String {
    let mut kept = Vec::new();
    let mut until: Option<String> = None;
    for line in command.lines() {
        if let Some(end) = &until {
            if line.trim() == end {
                until = None;
            }
            continue;
        }
        kept.push(line);
        until = line.split_once("<<").and_then(|(_, after)| {
            let after = after.trim_start_matches('-').trim_start().trim_start_matches(['\'', '"', '\\']);
            let word: String = after.chars().take_while(|c| c.is_alphanumeric() || *c == '_').collect();
            (!word.is_empty()).then_some(word)
        });
    }
    kept.join("\n")
}

/// Whether `command` runs until it is stopped: a server, a watcher, a followed log.
fn is_endless(command: &str) -> bool {
    parts(command).any(|words| {
        let Some((program, rest)) = words.split_first() else {
            return false;
        };
        let program = base(program);
        let first = rest.iter().find(|word| !word.starts_with('-')).map(|word| base(word)).unwrap_or_default();
        match program {
            "tail" => rest
                .iter()
                .any(|word| *word == "--follow" || (word.starts_with('-') && !word.starts_with("--") && word.contains(['f', 'F']))),
            "grep" | "rg" | "echo" | "printf" | "cat" | "ls" | "pgrep" | "pkill" | "sed" | "awk" | "find" | "cd" | "git" => false,
            "npm" | "pnpm" | "yarn" | "bun" => rest.iter().any(|word| matches!(*word, "dev" | "start" | "serve" | "watch" | "preview")),
            "gradle" | "gradlew" => rest.iter().any(|word| *word == "run" || word.ends_with(":run")),
            _ => serves(program) || serves(first) || rest.contains(&"--watch"),
        }
    })
}

fn serves(name: &str) -> bool {
    let name = [".mjs", ".js", ".ts", ".py", ".sh"].iter().find_map(|end| name.strip_suffix(end)).unwrap_or(name);
    matches!(name, "serve" | "server" | "http.server" | "http-server" | "watch" | "vite" | "logcat" | "nodemon")
        || name.ends_with("-watch")
        || name.ends_with("-server")
}

/// The commands of a line, each as its words: without the variables set before it and what only runs another.
fn parts(command: &str) -> impl Iterator<Item = Vec<&str>> {
    command.split(['\n', ';', '&', '|']).filter_map(|part| {
        let mut words: Vec<&str> = part.split_whitespace().map(|word| word.trim_matches(['(', ')', '"', '\'', '{', '}'])).collect();
        loop {
            let skipped = match words.first()? {
                word if word.contains('=')
                    || matches!(*word, "" | "exec" | "nohup" | "env" | "time" | "sudo" | "do" | "then" | "else" | "--") =>
                {
                    1
                }
                &"timeout" => 2,
                word if base(word) == "otto" && words.get(1) == Some(&"queue") => 2,
                _ => return Some(words),
            };
            words.drain(..skipped.min(words.len()));
        }
    })
}

fn base(word: &str) -> &str {
    word.rsplit('/').next().unwrap_or(word)
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    fn shell(description: &str, command: &str) -> Value {
        json!({ "id": "b1", "type": "shell", "status": "running", "description": description, "command": command })
    }

    #[test]
    fn a_job_that_ends_is_waited_on_and_one_that_does_not_is_not() {
        let waits = |jobs: Vec<Value>, crons: Value| waits_on(&json!({ "background_tasks": jobs, "session_crons": crons }));
        let server = || shell("Serve the board", "cd ~/design && node kit/studio/serve.mjs --port 8780");
        let tests = || shell("Run the tests", "otto queue -- cargo test 2>&1 | tail -5");
        assert_eq!(waits_on(&json!({})), None, "an older Claude Code names none");
        assert_eq!(waits(vec![], json!([])), None);
        assert_eq!(waits(vec![server()], json!([])), None);
        assert_eq!(waits(vec![server(), tests()], json!([])).as_deref(), Some("Run the tests"));
        let subagent = json!({ "type": "subagent", "status": "running", "description": "" });
        assert_eq!(waits(vec![subagent], json!([])).as_deref(), Some("subagent"));
        assert_eq!(waits(vec![json!({ "type": "teammate", "description": "Reviewer" })], json!([])), None);
        let cron = json!([{ "id": "c1", "schedule": "5 9 * * *", "recurring": false, "prompt": "look again" }]);
        assert_eq!(waits(vec![server()], cron.clone()).as_deref(), Some("a scheduled wake-up"));
        assert_eq!(waits(vec![tests()], cron).as_deref(), Some("Run the tests"));
    }

    #[test]
    fn servers_watchers_and_followed_logs_do_not_end() {
        for command in [
            "cd /work/gallery && exec python3 -m http.server 8795 --bind 127.0.0.1",
            "\"/Applications/Artoo.app/Contents/MacOS/Artoo\" agent-watch",
            "tail -n 0 -f build.log",
            "PORT=3000 npm run dev",
            "./gradlew :apps:desktop:run > out.log",
            "npx tsc --watch",
            "adb logcat",
        ] {
            assert!(is_endless(command), "{command}");
        }
        for command in [
            "cargo test -p server 2>&1 | tail -5",
            "for i in $(seq 1 90); do curl -s https://example.com/runs; sleep 30; done",
            "gh run watch 12",
            "grep watch notes.md | tail -20",
            "timeout 3000 otto queue -- ./gradlew :app:assembleRelease",
            "sh wait.sh 12",
            "",
        ] {
            assert!(!is_endless(command), "{command}");
        }
    }

    #[test]
    fn a_message_that_ends_with_a_question_asks_it() {
        assert_eq!(
            question("It is built.\n\nIt restarts Otto. Shall I install it on this computer?").as_deref(),
            Some("Shall I install it on this computer?")
        );
        assert_eq!(question("**Quraşdırım?**").as_deref(), Some("Quraşdırım?"));
        assert_eq!(question("Why did it fail? The port was taken."), None);
        assert_eq!(question("?"), None);
        assert_eq!(question(""), None);
    }

    #[test]
    fn the_end_of_a_message_may_ask_without_a_question_mark_at_it() {
        for message in [
            "All sixteen are ready.\n\nLövhədə hər birinə cavab ver: qalsın, dəyişsin, yoxsa çıxsın. Təklifim dəyişməyib: hamısı.",
            "It is built.\n\nShall I install it? I would.",
            "Which one do you want?\n\n- the small one\n- the big one",
            "Done. Let me know which to keep.",
        ] {
            assert!(may_ask(message), "{message}");
            assert_eq!(question(message), None, "{message}");
        }
        for message in [
            "Shall I? you asked.\n\nI did: the port was free.",
            "Fixed, and the tests pass.",
            "Bunu seçdim: https://example.com/a?b=c",
            "**Done**: `x ? y : z` is gone",
            "",
        ] {
            assert!(!may_ask(message), "{message}");
        }
    }

    #[test]
    fn a_job_its_command_does_not_tell_may_serve() {
        let may = |command: &str| may_serve(&shell("x", command));
        assert!(may("cat > /tmp/share.mjs <<'E'\n// for a test build\nhttp.createServer(f).listen(8782);\nE\nexec node /tmp/share.mjs"));
        assert!(may("ssh -N -L 8080:localhost:80 example.com"));
        assert!(!may("node kit/serve.mjs"), "known as one already");
        for command in
            ["otto queue -- sh all.sh", "npm run test:e2e", "cargo test 2>&1 | tail -5", "./gradlew :app:check", "npx playwright test", "node run-tests.mjs"]
        {
            assert!(!may(command), "{command}");
        }
        assert!(!may_serve(&json!({ "type": "subagent", "description": "Look" })));
    }

    #[test]
    fn a_push_and_a_ci_run_go_on_elsewhere() {
        for command in
            ["git -C app push origin main 2>&1 | tail -3", "cd x && gh workflow run release.yml", "gh pr create --fill", "gh run rerun 12"]
        {
            assert!(starts_elsewhere(command), "{command}");
        }
        for command in ["git status", "git stash push -m x", "gh pr view 12", "gh run list", "echo push"] {
            assert!(!starts_elsewhere(command), "{command}");
        }
    }

    #[test]
    fn an_answer_about_the_status_is_not_the_turn_s_last_message() {
        assert_eq!(last_message("Pushed.".into(), "Status set."), "Pushed.");
        assert_eq!(last_message("Pushed.".into(), ""), "Pushed.");
        let more = "The run failed. ".repeat(20);
        assert_eq!(last_message("Pushed.".into(), &more), more);
    }
}
