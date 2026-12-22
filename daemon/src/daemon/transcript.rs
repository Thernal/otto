//! A session's transcript, read as Claude Code appends to it: how the daemon hears that the terminal answered
//! what a hook is waiting on, since Claude Code goes on without stopping the hook.

use serde_json::Value;
use std::io::{Read, Seek, SeekFrom};
use std::path::{Path, PathBuf};
use std::time::Duration;

const POLL: Duration = Duration::from_secs(1);
/// How long Claude Code may take to write a failed turn's API error once its hook runs.
const WRITTEN: Duration = Duration::from_secs(5);
/// The end of a transcript read for its last message: an API error is a short one.
const TAIL: u64 = 256 * 1024;
/// The end of a transcript read for its last finished turn: an idle compaction writes its summary and the files it
/// read again after it (220 KB for worker 1333de53).
const TURN_TAIL: u64 = 2 * 1024 * 1024;

/// Resolves once the transcript holds the result of the tool call a permission ask is about: the terminal
/// answered it. The call is the last one with this tool and input that has no result yet; never resolves without
/// a transcript.
pub async fn tool_answered(transcript: Option<PathBuf>, tool: &str, tool_input: &Value) {
    let Some(transcript) = transcript else { return std::future::pending().await };
    let mut offset = 0;
    let mut call: Option<String> = None;
    let mut is_first_read = true;
    loop {
        for entry in new_entries(&transcript, &mut offset) {
            let Some(items) = entry.pointer("/message/content").and_then(Value::as_array) else { continue };
            for item in items {
                match item["type"].as_str() {
                    Some("tool_use") if item["name"] == tool && &item["input"] == tool_input => {
                        call = item["id"].as_str().map(str::to_owned);
                    }
                    Some("tool_result")
                        if entry["type"] == "user"
                            && call.is_some()
                            && item["tool_use_id"].as_str() == call.as_deref() =>
                    {
                        // A result read with the history is an earlier, identical call's.
                        if !is_first_read {
                            return;
                        }
                        call = None;
                    }
                    _ => {}
                }
            }
        }
        is_first_read = false;
        tokio::time::sleep(POLL).await;
    }
}

/// Resolves once a message is typed at the terminal from now on: while a `Stop` hook runs, Claude Code queues it
/// (`queue-operation` `enqueue`) and sends it when the hook ends. Never resolves without a transcript.
pub async fn message_queued(transcript: Option<PathBuf>) {
    let offset = end(transcript.as_deref());
    queued_after(transcript, offset).await;
}

/// Where the transcript ends now; 0 without one.
pub fn end(transcript: Option<&Path>) -> u64 {
    transcript.and_then(|path| std::fs::metadata(path).ok()).map(|metadata| metadata.len()).unwrap_or_default()
}

/// Resolves once a message is queued after `offset`, as [`message_queued`] hears it; never without a transcript.
pub async fn queued_after(transcript: Option<PathBuf>, mut offset: u64) {
    let Some(transcript) = transcript else { return std::future::pending().await };
    loop {
        tokio::time::sleep(POLL).await;
        let queued = new_entries(&transcript, &mut offset)
            .iter()
            .any(|entry| entry["type"] == "queue-operation" && entry["operation"] == "enqueue");
        if queued {
            return;
        }
    }
}

/// Whether the session went on after `offset`: a message sent, or an answer that is no API error.
pub fn moved_on(transcript: Option<&Path>, mut offset: u64) -> bool {
    transcript.is_some_and(|transcript| new_entries(transcript, &mut offset).iter().any(goes_on))
}

/// Resolves once the session goes on after `offset`, as [`moved_on`] reads it; never without a transcript.
pub async fn moves_on(transcript: Option<PathBuf>, mut offset: u64) {
    let Some(transcript) = transcript else { return std::future::pending().await };
    while !new_entries(&transcript, &mut offset).iter().any(goes_on) {
        tokio::time::sleep(POLL).await;
    }
}

/// Resolves to whether the session's last message is an API error: a turn ended before Claude finished it, which a
/// `StopFailure` hook is about. Claude Code also runs the hook while a session sits stopped, its last answer given;
/// that has nothing to go on with. Waits a few seconds for the error to be written; `false` without a transcript.
pub async fn turn_failed(transcript: Option<&Path>) -> bool {
    let Some(transcript) = transcript else { return false };
    let deadline = tokio::time::Instant::now() + WRITTEN;
    while !ends_in_error(transcript) {
        if tokio::time::Instant::now() >= deadline {
            return false;
        }
        tokio::time::sleep(POLL).await;
    }
    true
}

/// The error of the session's last message when that is an API error — a turn that broke — read at once.
///
/// `said` is what the hook says the turn ended with (`last_assistant_message`): the hook can run before the turn's
/// last message is written, the transcript still ending in an earlier turn's error — so an error is the turn's only
/// when the hook says it too.
pub fn api_error(transcript: Option<&Path>, said: Option<&str>) -> Option<String> {
    let entry = last_message(transcript?)?;
    if entry["isApiErrorMessage"] != true {
        return None;
    }
    if let Some(said) = said.map(str::trim)
        && !said.starts_with("API Error")
        && said != text_of(&entry).trim()
    {
        return None;
    }
    Some(entry["error"].as_str().unwrap_or("unknown").to_owned())
}

/// A message's text: its content, a string or text blocks.
fn text_of(entry: &Value) -> String {
    match &entry["message"]["content"] {
        Value::String(text) => text.clone(),
        Value::Array(blocks) => blocks.iter().filter_map(|block| block["text"].as_str()).collect::<Vec<_>>().join("\n"),
        _ => String::new(),
    }
}

fn ends_in_error(path: &Path) -> bool {
    last_message(path).is_some_and(|entry| entry["isApiErrorMessage"] == true)
}

/// The tool call the session's turn is inside — the last one with no result yet, read from the transcript's last
/// [`TAIL`] bytes: its tool and input.
pub fn pending_tool(transcript: Option<&Path>) -> Option<(String, Value)> {
    let mut calls: Vec<(String, String, Value)> = Vec::new();
    for entry in tail_entries(transcript?)? {
        if entry["isSidechain"] == true {
            continue;
        }
        for item in entry.pointer("/message/content").and_then(Value::as_array).into_iter().flatten() {
            match (entry["type"].as_str(), item["type"].as_str()) {
                (Some("assistant"), Some("tool_use")) => calls.push((
                    item["id"].as_str().unwrap_or_default().to_owned(),
                    item["name"].as_str().unwrap_or_default().to_owned(),
                    item["input"].clone(),
                )),
                (Some("user"), Some("tool_result")) => calls.retain(|(id, ..)| item["tool_use_id"].as_str() != Some(id)),
                _ => {}
            }
        }
    }
    calls.pop().map(|(_, tool, input)| (tool, input))
}

/// A turn of the main conversation that ended: its last message's text and when it was written (ms).
#[derive(Debug, Clone, PartialEq)]
pub struct Turn {
    pub text: String,
    pub at: i64,
}

/// The session's last turn that ended (`end_turn`) with nothing sent after it, read from the transcript's last
/// [`TURN_TAIL`] bytes. What Claude Code writes while it sits at its prompt — an idle compaction's summary, the files
/// it reads again, its notices — starts no turn; a message sent does, and so does a turn that broke on an API error.
pub fn last_turn(transcript: &Path) -> Option<Turn> {
    ended_turn(&tail_of(transcript, TURN_TAIL)?)
}

/// The last the session said: its last turn's whole answer, else — stopped or broken off — its last text.
pub fn last_said(transcript: &Path) -> Option<String> {
    let entries = tail_of(transcript, TURN_TAIL)?;
    let said = |entry: &&Value| entry["type"] == "assistant" && entry["isSidechain"] != true && entry["isApiErrorMessage"] != true;
    let last = || entries.iter().rev().filter(said).map(text_of).find(|text| !text.trim().is_empty());
    ended_turn(&entries).map(|turn| turn.text).or_else(last)
}

fn ended_turn(entries: &[Value]) -> Option<Turn> {
    let mut last: Option<(String, Turn)> = None;
    for entry in entries.iter().filter(|entry| entry["isSidechain"] != true) {
        match entry["type"].as_str() {
            Some("assistant") if entry["isApiErrorMessage"] == true => last = None,
            Some("assistant") if entry.pointer("/message/stop_reason").and_then(Value::as_str) == Some("end_turn") => {
                let text = text_of(entry);
                if text.trim().is_empty() {
                    continue;
                }
                let id = entry.pointer("/message/id").and_then(Value::as_str).unwrap_or_default().to_owned();
                let at = entry["timestamp"].as_str().and_then(|time| chrono::DateTime::parse_from_rfc3339(time).ok());
                let Some(at) = at.map(|time| time.timestamp_millis()) else { continue };
                // One message's text blocks come as entries of their own.
                last = match last {
                    Some((known, mut turn)) if !id.is_empty() && known == id => {
                        turn.text = format!("{}\n\n{text}", turn.text);
                        turn.at = at;
                        Some((known, turn))
                    }
                    _ => Some((id, Turn { text, at })),
                };
            }
            Some("assistant") => last = None,
            Some("user") if starts_turn(entry) => last = None,
            _ => {}
        }
    }
    last.map(|(_, turn)| turn)
}

/// Whether a user entry is a message sent — the owner's, Otto's, a background job's notification — and not a tool's
/// result, Claude Code's own note, or a compaction's summary.
fn starts_turn(entry: &Value) -> bool {
    if entry["isMeta"] == true || entry["isCompactSummary"] == true || entry["isVisibleInTranscriptOnly"] == true {
        return false;
    }
    match &entry["message"]["content"] {
        Value::String(text) => !text.trim().is_empty(),
        Value::Array(blocks) => blocks.iter().any(|block| block["type"] != "tool_result"),
        _ => false,
    }
}

/// The main conversation's entries of the turn that runs or just ended: those written since `offset`, where its prompt
/// began — or, with none known, those after the last message sent in the transcript's last [`TAIL`] bytes.
pub fn turn_since(transcript: &Path, offset: Option<u64>) -> Vec<Value> {
    let entries = match offset {
        Some(mut offset) => new_entries(transcript, &mut offset),
        None => {
            let entries = tail_of(transcript, TAIL).unwrap_or_default();
            let main = |entry: &Value| entry["type"] == "user" && entry["isSidechain"] != true && starts_turn(entry);
            let start = entries.iter().rposition(main).map_or(0, |at| at + 1);
            entries[start..].to_vec()
        }
    };
    entries.into_iter().filter(|entry| entry["isSidechain"] != true).collect()
}

/// Whether a prompt of the main conversation in the transcript's last [`TAIL`] bytes holds `words`.
pub fn prompted(transcript: &Path, words: &str) -> bool {
    tail_entries(transcript).unwrap_or_default().iter().any(|entry| {
        entry["type"] == "user" && entry["isSidechain"] != true && entry["message"]["content"].to_string().contains(words)
    })
}

/// The entries of the transcript's last [`TAIL`] bytes, oldest first.
fn tail_entries(path: &Path) -> Option<Vec<Value>> {
    tail_of(path, TAIL)
}

/// The entries of the transcript's last `size` bytes, oldest first.
fn tail_of(path: &Path, size: u64) -> Option<Vec<Value>> {
    let mut file = std::fs::File::open(path).ok()?;
    let start = file.metadata().ok()?.len().saturating_sub(size);
    file.seek(SeekFrom::Start(start)).ok()?;
    let mut bytes = Vec::new();
    file.read_to_end(&mut bytes).ok()?;
    let text = String::from_utf8_lossy(&bytes);
    // Read from inside the file, the first line is a cut one.
    let lines: &str = if start > 0 { text.split_once('\n').map_or("", |(_, rest)| rest) } else { &text };
    Some(lines.lines().filter_map(|line| serde_json::from_str::<Value>(line).ok()).collect())
}

/// The main conversation's last message, when it ends in the transcript's last [`TAIL`] bytes.
fn last_message(path: &Path) -> Option<Value> {
    tail_entries(path)?
        .into_iter()
        .rev()
        .find(|entry| matches!(entry["type"].as_str(), Some("user" | "assistant")) && entry["isSidechain"] != true)
}

fn goes_on(entry: &Value) -> bool {
    match entry["type"].as_str() {
        Some("user" | "queue-operation") => true,
        Some("assistant") => entry["isApiErrorMessage"] != true,
        _ => false,
    }
}

/// The complete entries appended to `path` since `offset`, which moves past them.
fn new_entries(path: &Path, offset: &mut u64) -> Vec<Value> {
    let mut read = || -> std::io::Result<Vec<Value>> {
        let mut file = std::fs::File::open(path)?;
        file.seek(SeekFrom::Start(*offset))?;
        let mut bytes = Vec::new();
        file.read_to_end(&mut bytes)?;
        let Some(end) = bytes.iter().rposition(|byte| *byte == b'\n') else { return Ok(Vec::new()) };
        *offset += end as u64 + 1;
        Ok(String::from_utf8_lossy(&bytes[..end]).lines().filter_map(|line| serde_json::from_str(line).ok()).collect())
    };
    read().unwrap_or_default()
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    fn append(path: &Path, entry: Value) {
        let mut file = std::fs::OpenOptions::new().create(true).append(true).open(path).unwrap();
        std::io::Write::write_all(&mut file, format!("{entry}\n").as_bytes()).unwrap();
    }

    #[tokio::test]
    async fn the_terminal_answer_is_the_call_s_result() {
        let path = std::env::temp_dir().join(format!("otto-transcript-{}.jsonl", std::process::id()));
        let input = json!({ "command": "mkdir x" });
        let call = |id: &str| json!({ "type": "assistant", "message": { "content": [
            { "type": "tool_use", "id": id, "name": "Bash", "input": input } ] } });
        let result = |id: &str| json!({ "type": "user", "message": { "content": [
            { "type": "tool_result", "tool_use_id": id } ] } });
        // An earlier, identical call already answered, then the one being asked about.
        let _ = std::fs::remove_file(&path);
        for entry in [call("t1"), result("t1"), call("t2")] {
            append(&path, entry);
        }
        let waiting = tool_answered(Some(path.clone()), "Bash", &input);
        tokio::pin!(waiting);
        assert!(tokio::time::timeout(Duration::from_millis(1500), &mut waiting).await.is_err());

        append(&path, result("t2"));
        assert!(tokio::time::timeout(Duration::from_secs(3), waiting).await.is_ok());
        std::fs::remove_file(&path).unwrap();
    }

    #[test]
    fn a_failure_s_own_entries_are_not_the_session_going_on() {
        let path = std::env::temp_dir().join(format!("otto-failure-{}.jsonl", std::process::id()));
        let _ = std::fs::remove_file(&path);
        append(&path, json!({ "type": "user", "message": { "content": "go" } }));
        let offset = std::fs::metadata(&path).unwrap().len();
        append(&path, json!({ "type": "assistant", "isApiErrorMessage": true, "message": { "content": [] } }));
        append(&path, json!({ "type": "system", "subtype": "turn_duration" }));
        assert!(!moved_on(Some(&path), offset));

        append(&path, json!({ "type": "user", "message": { "content": "continue" } }));
        assert!(moved_on(Some(&path), offset));
        std::fs::remove_file(&path).unwrap();
    }

    #[test]
    fn a_broken_turn_says_its_error_at_once() {
        let path = std::env::temp_dir().join(format!("otto-api-error-{}.jsonl", std::process::id()));
        let _ = std::fs::remove_file(&path);
        append(&path, json!({ "type": "user", "message": { "content": "go" } }));
        assert_eq!(api_error(Some(&path), None), None);
        // As Claude Code 2.1.326 writes a stream cut: "API Error: The response stopped arriving. …"
        append(&path, json!({ "type": "assistant", "isApiErrorMessage": true, "error": "server_error", "apiError": "stream_idle_timeout", "message": { "content": [{ "type": "text", "text": "Request timed out" }] } }));
        append(&path, json!({ "type": "system", "subtype": "turn_duration" }));
        assert_eq!(api_error(Some(&path), None).as_deref(), Some("server_error"));
        assert_eq!(api_error(Some(&path), Some("API Error: The response stopped arriving")).as_deref(), Some("server_error"));
        assert_eq!(api_error(Some(&path), Some("Request timed out")).as_deref(), Some("server_error"));
        // The next turn's hook, run before its answer is written: the error is the turn before's.
        assert_eq!(api_error(Some(&path), Some("ok")), None);
        assert_eq!(api_error(None, None), None);
        std::fs::remove_file(&path).unwrap();
    }

    #[test]
    fn the_turn_is_inside_the_last_call_with_no_result() {
        let path = std::env::temp_dir().join(format!("otto-pending-{}.jsonl", std::process::id()));
        let _ = std::fs::remove_file(&path);
        let call = |id: &str, name: &str, command: &str| json!({ "type": "assistant", "message": { "content": [
            { "type": "tool_use", "id": id, "name": name, "input": { "command": command } } ] } });
        let result = |id: &str| json!({ "type": "user", "message": { "content": [{ "type": "tool_result", "tool_use_id": id }] } });
        append(&path, call("t1", "Bash", "ls"));
        append(&path, result("t1"));
        assert_eq!(pending_tool(Some(&path)), None);
        append(&path, call("t2", "Bash", "otto queue -- ./gradlew assembleDebug"));
        let (tool, input) = pending_tool(Some(&path)).unwrap();
        assert_eq!((tool.as_str(), input["command"].as_str()), ("Bash", Some("otto queue -- ./gradlew assembleDebug")));
        // A subagent's calls are its own transcript's business.
        append(&path, json!({ "type": "assistant", "isSidechain": true, "message": { "content": [
            { "type": "tool_use", "id": "s1", "name": "Read", "input": {} } ] } }));
        assert_eq!(pending_tool(Some(&path)).unwrap().0, "Bash");
        append(&path, result("t2"));
        append(&path, call("t3", "mcp__x__slow", ""));
        assert_eq!(pending_tool(Some(&path)).unwrap().0, "mcp__x__slow");
        std::fs::remove_file(&path).unwrap();
    }

    #[test]
    fn only_a_turn_ended_by_an_api_error_failed() {
        let path = std::env::temp_dir().join(format!("otto-failed-{}.jsonl", std::process::id()));
        let _ = std::fs::remove_file(&path);
        append(&path, json!({ "type": "user", "message": { "content": "go" } }));
        append(&path, json!({ "type": "assistant", "isApiErrorMessage": true, "message": { "content": [] } }));
        append(&path, json!({ "type": "system", "subtype": "turn_duration" }));
        assert!(ends_in_error(&path));

        // Claude's answer given, the session waits for the next task: a failure after it is no turn's.
        append(&path, json!({ "type": "user", "message": { "content": "continue" } }));
        append(&path, json!({ "type": "assistant", "message": { "content": [{ "type": "text", "text": "Done." }] } }));
        append(&path, json!({ "type": "system", "subtype": "stop_hook_summary" }));
        assert!(!ends_in_error(&path));

        // A subagent's error is not the session's.
        append(&path, json!({ "type": "assistant", "isSidechain": true, "isApiErrorMessage": true }));
        assert!(!ends_in_error(&path));
        std::fs::remove_file(&path).unwrap();
    }

    #[test]
    fn the_last_message_is_read_from_the_transcript_s_end() {
        let path = std::env::temp_dir().join(format!("otto-tail-{}.jsonl", std::process::id()));
        let _ = std::fs::remove_file(&path);
        let long = "x".repeat(TAIL as usize);
        append(&path, json!({ "type": "user", "message": { "content": long } }));
        append(&path, json!({ "type": "assistant", "isApiErrorMessage": true, "message": { "content": [] } }));
        assert!(ends_in_error(&path));

        // A message longer than the end read is no API error.
        append(&path, json!({ "type": "user", "message": { "content": long } }));
        assert!(!ends_in_error(&path));
        std::fs::remove_file(&path).unwrap();
    }

    #[tokio::test]
    async fn a_message_typed_after_the_stop_is_the_terminal_s_answer() {
        let path = std::env::temp_dir().join(format!("otto-queue-{}.jsonl", std::process::id()));
        let enqueue = json!({ "type": "queue-operation", "operation": "enqueue", "content": "go on" });
        // One queued before the hook began is not this hook's.
        let _ = std::fs::remove_file(&path);
        append(&path, enqueue.clone());
        let waiting = message_queued(Some(path.clone()));
        tokio::pin!(waiting);
        assert!(tokio::time::timeout(Duration::from_millis(1500), &mut waiting).await.is_err());

        append(&path, enqueue);
        assert!(tokio::time::timeout(Duration::from_secs(3), waiting).await.is_ok());
        std::fs::remove_file(&path).unwrap();
    }

    fn said(id: &str, at: &str, stop: &str, content: Value) -> Value {
        json!({ "type": "assistant", "isSidechain": false, "timestamp": at, "message": { "id": id, "stop_reason": stop, "content": content } })
    }

    /// Worker 1333de53's transcript after its last turn (2026-11-21), its shape kept: the turn ends at 05:14:05Z, its
    /// Stop hook runs, and 53 minutes later an idle compaction writes a summary (dated earlier), files read again and
    /// a notice — no message sent.
    fn clickable_prototype() -> Vec<Value> {
        vec![
            json!({ "type": "queue-operation", "operation": "enqueue", "content": "<task-notification>…" }),
            json!({ "type": "user", "timestamp": "2026-11-21T05:11:41.092Z", "message": { "content": "<task-notification> walk done </task-notification>" } }),
            said("m1", "2026-11-21T05:13:46.180Z", "tool_use", json!([{ "type": "tool_use", "id": "t1", "name": "Bash", "input": {} }])),
            json!({ "type": "user", "timestamp": "2026-11-21T05:13:49.165Z", "message": { "content": [{ "type": "tool_result", "tool_use_id": "t1" }] } }),
            said("m2", "2026-11-21T05:13:59.511Z", "end_turn", json!([{ "type": "thinking", "thinking": "…" }])),
            said("m2", "2026-11-21T05:14:05.202Z", "end_turn", json!([{ "type": "text", "text": "The new design round is finished.\n\nREPORT\nstate: done" }])),
            json!({ "type": "system", "subtype": "stop_hook_summary", "timestamp": "2026-11-21T05:14:06.474Z" }),
            json!({ "type": "system", "subtype": "turn_duration", "timestamp": "2026-11-21T05:14:06.482Z" }),
            json!({ "type": "last-prompt", "lastPrompt": "Read ~/.cache/otto-work/otto-ui-feedback.md and do it" }),
            json!({ "type": "system", "subtype": "compact_boundary", "timestamp": "2026-11-21T06:07:49.250Z" }),
            json!({ "type": "user", "isCompactSummary": true, "isVisibleInTranscriptOnly": true, "timestamp": "2026-11-21T05:07:04.726Z",
                    "message": { "content": "This session is being continued from a previous conversation…" } }),
            json!({ "type": "attachment", "timestamp": "2026-11-21T06:07:49.646Z", "attachment": { "type": "file" } }),
            json!({ "type": "system", "subtype": "informational", "timestamp": "2026-11-21T06:07:50.060Z", "content": "Compacted while idle" }),
        ]
    }

    #[test]
    fn the_last_turn_that_ended_is_found_past_an_idle_compaction() {
        let turn = ended_turn(&clickable_prototype()).unwrap();
        assert_eq!(turn.text, "The new design round is finished.\n\nREPORT\nstate: done");
        assert_eq!(turn.at, chrono::DateTime::parse_from_rfc3339("2026-11-21T05:14:05.202Z").unwrap().timestamp_millis());
    }

    #[test]
    fn a_message_sent_or_a_broken_turn_after_it_leaves_no_ended_turn() {
        let mut entries = clickable_prototype();
        entries.push(json!({ "type": "user", "timestamp": "2026-11-21T08:00:00Z", "message": { "content": "go on" } }));
        assert_eq!(ended_turn(&entries), None, "a turn runs");
        entries.push(said("m3", "2026-11-21T08:00:09Z", "tool_use", json!([{ "type": "text", "text": "Looking." }])));
        assert_eq!(ended_turn(&entries), None);
        entries.push(said("m3", "2026-11-21T08:01:00Z", "end_turn", json!([{ "type": "text", "text": "Done again." }])));
        assert_eq!(ended_turn(&entries).unwrap().text, "Done again.");
        entries.push(json!({ "type": "assistant", "isApiErrorMessage": true, "message": { "content": [{ "type": "text", "text": "API Error: 529" }] } }));
        assert_eq!(ended_turn(&entries), None, "an API error is a failure, which StopFailure tells");
    }

    #[test]
    fn a_subagent_s_end_and_claude_code_s_own_notes_are_no_turn() {
        let mut entries = clickable_prototype();
        let mut subagent = said("s1", "2026-11-21T06:10:00Z", "end_turn", json!([{ "type": "text", "text": "subagent result" }]));
        subagent["isSidechain"] = json!(true);
        entries.push(subagent);
        entries.push(json!({ "type": "user", "isMeta": true, "timestamp": "2026-11-21T06:11:00Z", "message": { "content": "<local-command-caveat>" } }));
        assert_eq!(ended_turn(&entries).unwrap().text, "The new design round is finished.\n\nREPORT\nstate: done");
    }

    #[test]
    #[ignore = "reads a real transcript: OTTO_TRANSCRIPT"]
    fn a_real_transcript_s_last_turn() {
        let Ok(path) = std::env::var("OTTO_TRANSCRIPT") else { return eprintln!("OTTO_TRANSCRIPT is not set") };
        let turn = last_turn(Path::new(&path)).expect("no ended turn");
        let at = chrono::DateTime::from_timestamp_millis(turn.at).unwrap().with_timezone(&chrono::Local);
        eprintln!("ended {at}:\n…{}", turn.text.chars().rev().take(400).collect::<Vec<_>>().into_iter().rev().collect::<String>());
    }
}
