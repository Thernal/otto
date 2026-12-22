//! The handover an agent's work is moved with: what the next agent, in a new chat, has to know to go on. The daemon
//! writes it from the transcript and the repo, with no model, as an account out of its limits answers nothing; an agent
//! that still can is asked first to bring its task's notes up to date and to say where the work stands.

use super::background::Use;
use super::live::Known;
use super::{Daemon, expand, history, limits, transcript};
use crate::log::{log, now_ms};
use crate::protocol::{Limits, LiveState};
use anyhow::{Result, bail};
use serde_json::Value;
use std::path::{Path, PathBuf};
use std::time::Duration;

/// How long the old agent may take over its own handover; past it the daemon's goes alone.
const WAIT: Duration = Duration::from_secs(120);
const POLL: Duration = Duration::from_millis(300);
/// How many of the owner's messages go with it, and how long each may be; the old agent's last answer.
const MESSAGES: usize = 3;
const MESSAGE_LENGTH: usize = 1500;
const ANSWER_LENGTH: usize = 6000;
const FILES_SHOWN: usize = 20;
const NOTES: &str = "progress.md";

/// What the old agent is asked for.
const ASK: &str = "The owner is moving this work to another account: a new agent takes it over in a new chat and sees \
nothing of this one. If the work has a task directory (the task-workspace skill), bring its progress.md up to date \
first. Start nothing new and commit nothing. Then answer with the handover alone, at most 40 lines: what was asked, what \
is done and how it was checked, what is left and the next step, what the owner decided, what waits for the owner.";

/// What the transcript says of the work.
#[derive(Debug, Default, PartialEq)]
struct Said {
    /// The owner's last messages, the oldest first.
    asked: Vec<String>,
    answer: Option<String>,
    /// The task's `progress.md` the agent used last.
    notes: Option<PathBuf>,
    /// The transcript's line (from 1) with the last summary Claude Code wrote of the chat when it compacted it.
    summary: Option<usize>,
}

impl Daemon {
    /// Asks the agent for its handover and waits for it; an error says why there is none.
    pub(super) async fn write_handover(&self, session_id: &str, known: &Known) -> Result<()> {
        self.write_handover_within(session_id, known, WAIT).await
    }

    async fn write_handover_within(&self, session_id: &str, known: &Known, wait: Duration) -> Result<()> {
        if let Some(reason) = self.cannot_write(known) {
            bail!("{reason}");
        }
        // A turn that runs, or a question it waits on, ends here: the next agent goes on with it.
        if !matches!(self.settled_state(session_id, known).await, LiveState::Idle | LiveState::Done)
            && !self.interrupt_session(session_id).await?.idle
        {
            bail!("it did not come back to its prompt after Esc");
        }
        let asked = now_ms();
        if !self.pane_for(session_id, Use::Prompt).await?.type_line(ASK).await? {
            bail!("it no longer runs in its pane");
        }
        let deadline = tokio::time::Instant::now() + wait;
        loop {
            tokio::time::sleep(POLL).await;
            let Some(known) = self.sessions.get(session_id).await else { bail!("it ended") };
            if known.live.finished_at.is_some_and(|at| at >= asked) {
                return Ok(());
            }
            let state = known.live.state;
            if known.state_at >= asked && matches!(state, LiveState::Failed | LiveState::Asks | LiveState::Permission) {
                bail!("it is {state:?} instead");
            }
            if tokio::time::Instant::now() >= deadline {
                self.interrupt_session(session_id).await?;
                bail!("it took longer than {} s", wait.as_secs());
            }
        }
    }

    /// Why the agent is not asked for a handover, if it is not.
    fn cannot_write(&self, known: &Known) -> Option<&'static str> {
        let limits = self.state.get("limits", None, &known.live.account_id);
        let limits = limits.and_then(|limits| serde_json::from_value::<Limits>(limits).ok());
        if !known.is_reachable() {
            Some("it is not in tmux")
        } else if known.task.is_some() {
            // Its turns are read as reports to Otto.
            Some("it is a worker: its last report says where it stands")
        } else if matches!(known.live.state, LiveState::Failed | LiveState::Stuck) {
            Some("it is failed or stuck")
        } else if limits.is_some_and(|limits| limits::is_spent(&limits, now_ms())) {
            Some("its account is out of its limits")
        } else {
            None
        }
    }

    /// The next agent's first message.
    pub(super) async fn handover(&self, session_id: &str, known: &Known) -> String {
        let transcript = self.transcript_of(session_id, known).await;
        let folder = expand(&known.cwd);
        let said = match transcript.clone() {
            Some(transcript) => {
                let folder = folder.clone();
                tokio::task::spawn_blocking(move || read(&transcript, &folder)).await.unwrap_or_default()
            }
            None => Said::default(),
        };
        let files = super::agent::uncommitted(&folder).await;
        compose(known, &said, &files, transcript.as_deref())
    }
}

fn read(transcript: &Path, folder: &Path) -> Said {
    let bytes = std::fs::read(transcript).unwrap_or_else(|error| {
        log!("handover: {}: {error}", transcript.display());
        Vec::new()
    });
    let text = String::from_utf8_lossy(&bytes);
    let mut said = Said { answer: transcript::last_said(transcript), ..Default::default() };
    for (number, line) in text.lines().enumerate().collect::<Vec<_>>().into_iter().rev() {
        let names_notes = said.notes.is_none() && line.contains(NOTES) && line.contains("\"tool_use\"");
        let is_wanted = said.asked.len() < MESSAGES || said.summary.is_none();
        // Only what can hold something wanted is parsed: a transcript may be tens of megabytes.
        if !names_notes && !(is_wanted && line.contains("\"user\"") && !line.contains("\"tool_result\"")) {
            continue;
        }
        let Ok(entry) = serde_json::from_str::<Value>(line) else { continue };
        if names_notes {
            said.notes = notes(&entry, folder);
        }
        if entry["isSidechain"] == true {
            continue;
        }
        if entry["isCompactSummary"] == true {
            said.summary.get_or_insert(number + 1);
        } else if said.asked.len() < MESSAGES {
            let words = history::messages_of(entry).into_iter().filter(|message| message.role == "user" && is_the_owners(&message.text));
            said.asked.extend(words.map(|message| message.text));
        }
    }
    said.asked.truncate(MESSAGES);
    said.asked.reverse();
    said
}

/// Neither the daemon's own request nor what Claude Code writes when a turn is stopped.
fn is_the_owners(text: &str) -> bool {
    text != ASK && !text.starts_with("[Request interrupted")
}

/// The `progress.md` a tool call of the entry names, when it is still there.
fn notes(entry: &Value, folder: &Path) -> Option<PathBuf> {
    let blocks = entry.pointer("/message/content")?.as_array()?;
    blocks.iter().rev().filter(|block| block["type"] == "tool_use").find_map(|block| {
        block["input"].as_object()?.values().filter_map(Value::as_str).find_map(|value| named(value, folder))
    })
}

/// The last existing `…/progress.md` in `text`, a path or a shell line.
fn named(text: &str, folder: &Path) -> Option<PathBuf> {
    text.rmatch_indices(NOTES).find_map(|(at, _)| {
        let end = at + NOTES.len();
        // A path field is the path, spaces and all; in a shell line a path ends at a space or a quote.
        let start = if text.len() == end && (text.starts_with('/') || text.starts_with('~')) && !text.contains('\n') {
            0
        } else {
            text[..at].rfind(|c: char| c.is_whitespace() || "\"'`=(<>|;:".contains(c)).map_or(0, |before| before + 1)
        };
        let path = &text[start..end];
        let path = if path.starts_with('~') { expand(path) } else { folder.join(path) };
        (path.parent() != Some(folder) && path.is_file()).then_some(path)
    })
}

fn compose(known: &Known, said: &Said, files: &[String], transcript: Option<&Path>) -> String {
    let live = &known.live;
    let mut text = format!(
        "You take over the work of another agent. It ran on the account «{}»; the owner moved the work to yours. You see \
         nothing of its chat: this is the handover.\n",
        live.alias
    );
    if let Some(title) = live.shown_name().or(live.title.as_deref()) {
        text.push_str(&format!("\nThe work: {title}"));
    }
    text.push_str(&format!("\nFolder: {}", known.cwd));
    if let Some(branch) = &live.branch {
        text.push_str(&format!(", branch {branch}"));
    }
    if files.is_empty() {
        text.push_str("\nNothing is uncommitted there.");
    } else {
        let more = files.len().saturating_sub(FILES_SHOWN);
        text.push_str(&format!("\nUncommitted there ({}; other agents may work in the folder too):\n", files.len()));
        text.push_str(&files[..files.len() - more].join("\n"));
        if more > 0 {
            text.push_str(&format!("\nand {more} more"));
        }
    }
    if let Some(notes) = &said.notes {
        text.push_str(&format!(
            "\n\nThe notes it used last: {} — if they are this work's, read them first, then what they name (the \
             task-workspace skill's format).",
            notes.display()
        ));
    }
    if !said.asked.is_empty() {
        text.push_str("\n\nThe owner's last messages, the newest last:");
        for message in &said.asked {
            text.push_str(&format!("\n\n{}", quote(message, MESSAGE_LENGTH)));
        }
    }
    if let Some(answer) = &said.answer {
        text.push_str(&format!("\n\nThe last the agent said:\n\n{}", quote(answer, ANSWER_LENGTH)));
    }
    if let Some(transcript) = transcript {
        text.push_str(&format!(
            "\n\nIts whole chat, to look one thing up in, not to read through (JSON lines): {}",
            transcript.display()
        ));
        if let Some(line) = said.summary {
            text.push_str(&format!(
                ". Line {line} of it is the summary of its earlier part: read that line alone when the notes and the words above \
                 are not enough."
            ));
        }
    }
    text.push_str(
        "\n\nLook at the state of the work, then go on from where it stopped. What it asked the owner and got no answer \
         to is still the owner's to decide: ask it again.",
    );
    text
}

/// `text` as a markdown quote, its end cut off past `length` characters.
fn quote(text: &str, length: usize) -> String {
    let text = text.trim();
    let cut: String = text.chars().take(length).collect();
    let cut = if cut.len() < text.len() { format!("{}…", cut.trim_end()) } else { cut };
    cut.lines().map(|line| format!("> {line}").trim_end().to_owned()).collect::<Vec<_>>().join("\n")
}

#[cfg(test)]
mod tests {
    use super::super::agent::tests::{hook, repo, rig_set};
    use super::*;
    use crate::firebase::Firebase;
    use serde_json::json;

    fn write(path: &Path, entries: &[Value]) {
        std::fs::write(path, entries.iter().map(|entry| format!("{entry}\n")).collect::<String>()).unwrap();
    }

    fn user(text: &str) -> Value {
        json!({ "type": "user", "uuid": text, "timestamp": "2026-12-20T08:00:00Z", "message": { "role": "user", "content": text } })
    }

    fn assistant(content: Value, stop: &str) -> Value {
        json!({ "type": "assistant", "uuid": "a", "timestamp": "2026-12-20T08:00:01Z", "message": { "id": stop, "content": content, "stop_reason": stop } })
    }

    #[test]
    fn the_transcript_gives_the_owners_last_words_the_last_answer_and_the_notes_used_last() {
        let folder = std::env::temp_dir().join(format!("otto-handover-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&folder);
        for task in ["one", "two words"] {
            std::fs::create_dir_all(folder.join(".misc/tasks").join(task)).unwrap();
            std::fs::write(folder.join(".misc/tasks").join(task).join(NOTES), "where it stands").unwrap();
        }
        let uses = |input: Value| assistant(json!([{ "type": "tool_use", "id": "t", "name": "X", "input": input }]), "tool_use");
        let transcript = folder.join("s.jsonl");
        let spaced = folder.join(".misc/tasks/two words/progress.md");
        let mut entries = vec![
            user("one"),
            user("two"),
            uses(json!({ "command": "cat .misc/tasks/one/progress.md | head -5" })),
            user("three"),
            json!({ "type": "user", "isCompactSummary": true, "message": { "role": "user", "content": "This session is being continued" } }),
            user("four"),
            user("[Request interrupted by user]"),
            assistant(json!([{ "type": "text", "text": "Half of it is done." }]), "end_turn"),
            user("go on"),
            assistant(json!([{ "type": "text", "text": "Now the rest." }]), "tool_use"),
            uses(json!({ "command": "ls .misc/tasks/gone/progress.md" })),
            json!({ "type": "assistant", "isApiErrorMessage": true, "message": { "content": [{ "type": "text", "text": "You've hit your limit" }] } }),
        ];
        write(&transcript, &entries);
        let said = read(&transcript, &folder);
        assert_eq!(said.asked, ["three", "four", "go on"], "neither a summary nor an interruption is the owner's words");
        assert_eq!(said.summary, Some(5));
        assert_eq!(said.answer.as_deref(), Some("Now the rest."), "not the error it stopped at");
        assert_eq!(said.notes, Some(folder.join(".misc/tasks/one/progress.md")), "the one that is gone is passed over");

        // Asked for a handover, that is its answer, and the request is none of the owner's words.
        entries.extend([
            uses(json!({ "file_path": spaced.to_string_lossy(), "old_string": "a" })),
            user(ASK),
            assistant(json!([{ "type": "text", "text": "Asked: X. Left: Y." }]), "end_turn"),
        ]);
        write(&transcript, &entries);
        let said = read(&transcript, &folder);
        assert_eq!((said.asked.last().map(String::as_str), said.answer.as_deref()), (Some("go on"), Some("Asked: X. Left: Y.")));
        assert_eq!(said.notes, Some(spaced));
        std::fs::remove_dir_all(&folder).unwrap();
    }

    #[test]
    fn long_words_are_cut_and_quoted() {
        assert_eq!(quote(" a\n\nb ", 10), "> a\n>\n> b");
        assert_eq!(quote("əəəə", 2), "> əə…");
    }

    fn spent() -> Value {
        json!({ "fiveHour": { "usedPercentage": 100, "resetsAt": now_ms() + 60_000 }, "updatedAt": now_ms() })
    }

    /// A rig with a second alias, `work`, and an agent on `personal` that was asked for something.
    async fn with_an_agent(name: &str) -> Option<(super::super::agent::tests::Rig, String, Known, PathBuf)> {
        let rig = rig_set(name, Firebase::unreachable(), |daemon| {
            let accounts = daemon.host.accounts.as_mut().unwrap();
            let work = accounts[0].1.with_file_name("work-alias");
            std::fs::create_dir_all(&work).unwrap();
            accounts.push(("work".to_owned(), work));
        })?;
        let checkout = rig.directory.join("work");
        repo(&checkout);
        let (old, known) = rig.agent(&checkout).await;
        let transcript = rig.directory.join("old.jsonl");
        write(&transcript, &[user("Fix the login"), assistant(json!([{ "type": "text", "text": "The cause is found." }]), "end_turn")]);
        let pane = known.pane.clone().unwrap().pane;
        let input = json!({ "prompt": "Fix the login", "transcript_path": transcript.to_string_lossy() });
        hook(&rig.daemon, &old, "UserPromptSubmit", &checkout, input, pane, None).await;
        Some((rig, old, known, checkout))
    }

    async fn the_new_one(rig: &super::super::agent::tests::Rig, output: &str, old: &str) -> Known {
        let moved: Value = serde_json::from_str(output).unwrap();
        let id = moved["sessionId"].as_str().expect("the new agent");
        assert!(id != old && rig.daemon.sessions.get(old).await.is_none(), "the old one is closed");
        rig.daemon.sessions.get(id).await.expect("the new agent is known")
    }

    #[tokio::test]
    async fn an_account_out_of_its_limits_is_asked_nothing_and_the_work_goes_on_in_a_new_chat() {
        let Some((rig, old, known, checkout)) = with_an_agent("spent").await else { return };
        let pane = known.pane.clone().unwrap().pane;
        rig.daemon.state.set("limits", None, "a", Some(spent()), super::super::state::Src::Local);
        hook(&rig.daemon, &old, "StopFailure", &checkout, json!({ "error": "rate_limit" }), pane, None).await;
        std::fs::write(checkout.join("login.kt"), "x").unwrap();

        assert!(rig.daemon.switch_alias(&old, "personal").await.is_err(), "it runs there already");
        assert!(rig.daemon.switch_alias(&old, "nobody").await.is_err());
        assert!(rig.daemon.sessions.get(&old).await.is_some(), "a move refused leaves the agent");

        let output = rig.daemon.switch_alias(&old, "work").await.expect("moved");
        let new = the_new_one(&rig, &output, &old).await;
        assert!(rig.file("keys", &known).is_empty(), "nothing was typed into the old one");
        assert_eq!((new.cwd.as_str(), new.live.title.as_deref()), (known.cwd.as_str(), Some("Fix the login")));
        let message = String::from_utf8_lossy(&rig.file("args", &new)).into_owned();
        for said in ["«personal»", "> Fix the login", "> The cause is found.", "?? login.kt", "old.jsonl"] {
            assert!(message.contains(said), "{said} is not in: {message}");
        }
    }

    #[tokio::test]
    async fn an_agent_that_can_still_answer_writes_the_handover_itself() {
        let Some((rig, old, known, checkout)) = with_an_agent("asked").await else { return };
        let pane = known.pane.clone().unwrap().pane;
        hook(&rig.daemon, &old, "Stop", &checkout, json!({ "last_assistant_message": "The cause is found." }), pane.clone(), None).await;
        let daemon = rig.daemon.clone();
        let moving = tokio::spawn({
            let old = old.clone();
            async move { daemon.switch_alias(&old, "work").await }
        });
        let typed = rig.typed(&known, "\r").await;
        assert!(typed.contains("bring its progress.md up to date"), "{typed}");
        assert!(rig.daemon.switch_alias(&old, "work").await.is_err(), "a second press moves nothing twice");
        assert!(!moving.is_finished(), "it waits for the answer");

        let answer = assistant(json!([{ "type": "text", "text": "Left: the test." }]), "end_turn");
        write(&rig.directory.join("old.jsonl"), &[user("Fix the login"), user(ASK), answer]);
        hook(&rig.daemon, &old, "Stop", &checkout, json!({ "last_assistant_message": "Left: the test." }), pane, None).await;
        let output = moving.await.unwrap().expect("moved");
        let new = the_new_one(&rig, &output, &old).await;
        let message = String::from_utf8_lossy(&rig.file("args", &new)).into_owned();
        assert!(message.contains("> Left: the test.") && !message.contains(ASK), "{message}");
    }
}
