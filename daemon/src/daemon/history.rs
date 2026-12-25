//! A session's history for the phone's chat (`docs/protocol` → `history`): the transcript's messages, a page at a
//! time — what the user typed, what Claude wrote, the tools it ran. A chat's page counts the messages read, the user's
//! and Claude's, not the tool calls between them: a turn of a hundred commands does not fill it. The transcripts read
//! are kept parsed, each read again only past where it was read last.

use super::ask::{shortened, summary};
use super::stop;
use anyhow::Result;
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};
use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::{Arc, LazyLock, Mutex};

const DEFAULT_LIMIT: usize = 30;
const MAX_LIMIT: usize = 50;
/// A chat page's messages read at most (`chat`).
const CHAT_MAX_LIMIT: usize = 100;
/// A chat page's tool calls at most: past them it ends, and the next page goes on from there.
const TOOLS_MOST: usize = 400;
/// A tool call's text on a chat page: the phone shows two lines of it.
const TOOL_LENGTH: usize = 400;
const TEXT_LENGTH: usize = 4000;
/// All that `replies` answers with at most: more than the longest sessions say.
const REPLIES_LENGTH: usize = 1_000_000;
/// How many transcripts are kept parsed.
const KEPT: usize = 24;
/// How Claude Code writes a `Stop` hook's `reason` into the transcript, as a meta line.
const STOP_FEEDBACK: &str = "Stop hook feedback:\n";

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub(super) struct Message {
    pub id: String,
    /// `user`, `assistant` or `tool`.
    pub role: String,
    pub text: String,
    pub at: i64,
}

impl Message {
    fn is_tool(&self) -> bool {
        self.role == "tool"
    }
}

/// Where a chat page is: before a message (`None`: the newest page), or after one — what came since.
pub enum Anchor<'a> {
    Before(Option<&'a str>),
    After(&'a str),
}

/// A chat page of the transcript (`history`), as the command's JSON output.
pub fn chat(transcript: &Path, anchor: Anchor<'_>, limit: Option<usize>) -> Result<String> {
    Ok(chat_paged(&read(transcript)?, anchor, limit))
}

/// `chat`, of messages already read. Before a message: back `limit` messages read, with the tool calls among them.
/// After one: all that came since, `after` in the output saying so — or, when more came than a page holds or the
/// message is not there, the newest page, which replaces what the phone held.
pub(super) fn chat_paged(messages: &[Message], anchor: Anchor<'_>, limit: Option<usize>) -> String {
    let limit = limit.unwrap_or(DEFAULT_LIMIT).clamp(1, CHAT_MAX_LIMIT);
    let position = |id: &str| messages.iter().position(|message| message.id == id);
    let end = match anchor {
        Anchor::After(after) => {
            if let Some(at) = position(after) {
                let since = &messages[at + 1..];
                let tools = since.iter().filter(|message| message.is_tool()).count();
                if since.len() - tools <= limit && tools <= TOOLS_MOST {
                    return json!({ "messages": shown(since, TEXT_LENGTH), "after": after }).to_string();
                }
            }
            messages.len()
        }
        Anchor::Before(before) => before.and_then(position).unwrap_or(messages.len()),
    };
    let (mut start, mut read, mut tools) = (end, 0, 0);
    while start > 0 && read < limit {
        if messages[start - 1].is_tool() {
            if tools == TOOLS_MOST {
                break;
            }
            tools += 1;
        } else {
            read += 1;
        }
        start -= 1;
    }
    output(&shown(&messages[start..end], TEXT_LENGTH), start > 0)
}

/// The `limit` messages, tool calls counted, before the message `before` (else the newest), as the command's JSON
/// output: what Otto reads of a worker (`worker_history`).
pub fn page(transcript: &Path, before: Option<&str>, limit: Option<usize>) -> Result<String> {
    Ok(paged(&read(transcript)?, before, limit))
}

/// `page`, of messages already read.
pub(super) fn paged(messages: &[Message], before: Option<&str>, limit: Option<usize>) -> String {
    let end =
        before.and_then(|before| messages.iter().position(|message| message.id == before)).unwrap_or(messages.len());
    let start = end.saturating_sub(limit.unwrap_or(DEFAULT_LIMIT).clamp(1, MAX_LIMIT));
    let page: Vec<Message> = messages[start..end]
        .iter()
        .map(|message| Message { text: shortened(&message.text, TEXT_LENGTH), ..message.clone() })
        .collect();
    output(&page, start > 0)
}

/// The messages as a page shows them: shortened, a tool call to `TOOL_LENGTH`.
fn shown(messages: &[Message], length: usize) -> Vec<Message> {
    messages
        .iter()
        .map(|message| {
            let length = if message.is_tool() { TOOL_LENGTH.min(length) } else { length };
            Message { text: shortened(&message.text, length), ..message.clone() }
        })
        .collect()
}

/// A page's JSON: its messages, and `before`, its first message's id, when older ones are left.
fn output(page: &[Message], older: bool) -> String {
    let mut output = json!({ "messages": page });
    if older && let Some(first) = page.first() {
        output["before"] = json!(first.id);
    }
    output.to_string()
}

/// The whole text of the message `id` of the page (`tts`), as the transcript holds it; `None` when there is none.
pub fn text(transcript: &Path, id: &str) -> Result<Option<String>> {
    Ok(read(transcript)?.iter().find(|message| message.id == id).map(|message| message.text.clone()))
}

/// What the agent said, whole (`replies`), as the command's JSON output: comments on its lines need every one of them.
/// All of it up to `REPLIES_LENGTH`, the newest kept; only what came after the message `after` when that is still there.
pub fn replies(transcript: &Path, after: Option<&str>) -> Result<String> {
    Ok(json!({ "messages": said(&read(transcript)?, after, REPLIES_LENGTH) }).to_string())
}

fn said<'a>(messages: &'a [Message], after: Option<&str>, length: usize) -> Vec<&'a Message> {
    let start = after.and_then(|after| messages.iter().position(|message| message.id == after)).map_or(0, |at| at + 1);
    let mut left = length;
    let mut said: Vec<&Message> = messages[start..]
        .iter()
        .rev()
        .filter(|message| message.role == "assistant")
        .take_while(|message| {
            let fits = message.text.len() <= left;
            left = left.saturating_sub(message.text.len());
            fits
        })
        .collect();
    said.reverse();
    said
}

pub(super) fn all(transcript: &Path) -> Result<Vec<Message>> {
    Ok(read(transcript)?.as_ref().clone())
}

/// A transcript as far as it was parsed: its file, the bytes read, its messages, and when it was asked for last.
struct Parsed {
    file: u64,
    read: u64,
    messages: Arc<Vec<Message>>,
    used: u64,
}

static PARSED: LazyLock<Mutex<(HashMap<PathBuf, Parsed>, u64)>> = LazyLock::new(Mutex::default);

/// The transcript's messages: those parsed before, and those of the lines written since. Claude Code only appends to
/// a transcript; one shorter than what was read, or another file at its path, is read again from its start.
fn read(transcript: &Path) -> Result<Arc<Vec<Message>>> {
    use std::io::{Read, Seek, SeekFrom};
    use std::os::unix::fs::MetadataExt;
    let mut file = std::fs::File::open(transcript)?;
    let metadata = file.metadata()?;
    let (len, inode) = (metadata.len(), metadata.ino());
    let mut kept = PARSED.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    let (parsed, clock) = &mut *kept;
    *clock += 1;
    let before = parsed.remove(transcript).filter(|before| before.file == inode && before.read <= len);
    let (mut read, mut messages) = before.map_or((0, Arc::default()), |before| (before.read, before.messages));
    if read < len {
        file.seek(SeekFrom::Start(read))?;
        let mut bytes = Vec::new();
        file.take(len - read).read_to_end(&mut bytes)?;
        // Whole lines: one being written is read once its line ends — or now, when it is whole JSON already.
        let mut taken = bytes.iter().rposition(|byte| *byte == b'\n').map_or(0, |at| at + 1);
        let mut added: Vec<Message> = bytes[..taken]
            .split(|byte| *byte == b'\n')
            .filter_map(|line| serde_json::from_slice::<Value>(line).ok())
            .flat_map(messages_of)
            .collect();
        if let Ok(last) = serde_json::from_slice::<Value>(&bytes[taken..]) {
            added.extend(messages_of(last));
            taken = bytes.len();
        }
        read += taken as u64;
        if !added.is_empty() {
            Arc::make_mut(&mut messages).extend(added);
        }
    }
    parsed.insert(transcript.to_owned(), Parsed { file: inode, read, messages: messages.clone(), used: *clock });
    while parsed.len() > KEPT {
        let Some(oldest) = parsed.iter().min_by_key(|(_, kept)| kept.used).map(|(path, _)| path.clone()) else { break };
        parsed.remove(&oldest);
    }
    Ok(messages)
}

/// The messages one transcript entry holds: a prompt, Claude's text, each tool call.
pub(super) fn messages_of(entry: Value) -> Vec<Message> {
    let at = entry["timestamp"]
        .as_str()
        .and_then(|time| chrono::DateTime::parse_from_rfc3339(time).ok())
        .map_or(0, |time| time.timestamp_millis());
    let uuid = entry["uuid"].as_str().unwrap_or_default().to_owned();
    let message = |index: usize, role: &str, text: &str| Message {
        id: if index == 0 { uuid.clone() } else { format!("{uuid}:{index}") },
        role: role.to_owned(),
        text: text.trim().to_owned(),
        at,
    };
    let content = &entry["message"]["content"];
    match entry["type"].as_str() {
        // A reply from the phone is a meta line too, the `Stop` hook's reason.
        Some("user") if entry["isMeta"] == true => {
            content.as_str().and_then(phone_reply).map(|reply| vec![message(0, "user", reply)]).unwrap_or_default()
        }
        // A slash command the owner typed, and what it printed.
        Some("user") if content.as_str().is_some_and(|text| text.trim_start().starts_with("<command-name>")) => {
            content.as_str().and_then(slash_command).map(|typed| vec![message(0, "user", &typed)]).unwrap_or_default()
        }
        Some("system") if entry["subtype"] == "local_command" => {
            let text = entry["content"].as_str().unwrap_or_default();
            match slash_command(text) {
                Some(typed) => vec![message(0, "user", &typed)],
                None => printed(text).map(|out| vec![message(0, "command", &out)]).unwrap_or_default(),
            }
        }
        // Claude Code's own lines (a command's output, a reminder) are meta, or wrapped in tags.
        Some("user") => match content {
            Value::String(text) if !text.trim_start().starts_with('<') => vec![message(0, "user", text)],
            Value::Array(blocks) => blocks
                .iter()
                .filter(|block| block["type"] == "text")
                .filter_map(|block| block["text"].as_str().filter(|text| !text.trim_start().starts_with('<')))
                .enumerate()
                .map(|(index, text)| message(index, "user", text))
                .collect(),
            _ => Vec::new(),
        },
        Some("assistant") => content
            .as_array()
            .into_iter()
            .flatten()
            .filter_map(|block| match block["type"].as_str() {
                Some("text") => Some(("assistant", block["text"].as_str()?.to_owned())),
                Some("tool_use") => {
                    let tool = block["name"].as_str()?;
                    Some(("tool", format!("{tool} {}", summary(tool, &block["input"]))))
                }
                _ => None,
            })
            .filter(|(_, text)| !text.trim().is_empty())
            .enumerate()
            .map(|(index, (role, text))| message(index, role, &text))
            .collect(),
        _ => Vec::new(),
    }
}

/// `/compact keep the plan`, from the line Claude Code writes for a slash command.
fn slash_command(text: &str) -> Option<String> {
    let name = tagged(text, "command-name")?;
    let name = if name.starts_with('/') { name.to_owned() } else { format!("/{name}") };
    let args = tagged(text, "command-args").unwrap_or_default();
    Some(if args.is_empty() { name } else { format!("{name} {args}") })
}

/// What a slash command printed, its colours taken out; `None` when nothing.
fn printed(text: &str) -> Option<String> {
    let out = [tagged(text, "local-command-stdout"), tagged(text, "local-command-stderr")].into_iter().flatten().collect::<Vec<_>>().join("\n");
    let out = strip_ansi(&out);
    (!out.trim().is_empty()).then(|| out.trim().to_owned())
}

fn tagged<'a>(text: &'a str, tag: &str) -> Option<&'a str> {
    let start = text.find(&format!("<{tag}>"))? + tag.len() + 2;
    let end = text[start..].find(&format!("</{tag}>")).map_or(text.len(), |at| start + at);
    Some(text[start..end].trim())
}

fn strip_ansi(text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    let mut chars = text.chars().peekable();
    while let Some(character) = chars.next() {
        if character != '\x1b' {
            out.push(character);
            continue;
        }
        if chars.next_if_eq(&'[').is_some() {
            while chars.next().is_some_and(|code| !code.is_ascii_alphabetic()) {}
        }
    }
    out
}

/// The reply in the meta line Claude Code writes for a `Stop` hook that continued the session with it.
fn phone_reply(text: &str) -> Option<&str> {
    text.strip_prefix(STOP_FEEDBACK)?.strip_prefix(stop::REPLY)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_slash_command_is_the_owner_s_line_and_what_it_printed_follows() {
        let entries = [
            json!({ "type": "user", "uuid": "c1", "message": { "content":
                "<command-name>/compact</command-name>\n  <command-message>compact</command-message>\n  <command-args>keep the plan</command-args>" } }),
            json!({ "type": "system", "subtype": "local_command", "uuid": "o1", "content": "<local-command-stdout></local-command-stdout>" }),
            json!({ "type": "system", "subtype": "local_command", "uuid": "c2", "content":
                "<command-name>/model</command-name>\n  <command-message>model</command-message>\n  <command-args></command-args>" }),
            json!({ "type": "system", "subtype": "local_command", "uuid": "o2", "content":
                "<local-command-stdout>Set model to \u{1b}[1mOpus 5.5\u{1b}[22m</local-command-stdout>" }),
            json!({ "type": "user", "uuid": "x1", "message": { "content": "<local-command-caveat>Caveat</local-command-caveat>" } }),
        ];
        let messages: Vec<Message> = entries.into_iter().flat_map(messages_of).collect();
        let shown: Vec<(&str, &str)> = messages.iter().map(|message| (message.role.as_str(), message.text.as_str())).collect();
        assert_eq!(shown, [("user", "/compact keep the plan"), ("user", "/model"), ("command", "Set model to Opus 5.5")]);
        assert!(!messages[2].is_tool(), "counted as read, not folded with the tool calls");
    }

    #[test]
    fn a_page_is_the_messages_before_and_says_what_is_older() {
        let path = std::env::temp_dir().join(format!("otto-history-{}.jsonl", std::process::id()));
        let entries = [
            json!({ "type": "user", "uuid": "u1", "timestamp": "2026-10-28T10:00:00Z", "message": { "content": "Run the tests." } }),
            json!({ "type": "user", "uuid": "m1", "isMeta": true, "message": { "content": "reminder" } }),
            json!({ "type": "assistant", "uuid": "a1", "timestamp": "2026-10-28T10:00:01Z", "message": { "content": [
                { "type": "thinking", "thinking": "…" },
                { "type": "text", "text": "Running them." },
                { "type": "tool_use", "name": "Bash", "input": { "command": "cargo test" } } ] } }),
            json!({ "type": "user", "uuid": "r1", "message": { "content": [{ "type": "tool_result", "content": "ok" }] } }),
            json!({ "type": "assistant", "uuid": "a2", "timestamp": "2026-10-28T10:00:09Z", "message": { "content": [
                { "type": "text", "text": "All passed." } ] } }),
            json!({ "type": "user", "uuid": "p1", "isMeta": true, "timestamp": "2026-10-28T10:01:00Z", "message": {
                "content": "Stop hook feedback:\nThe user replied from the phone:\n\nTag it." } }),
        ];
        std::fs::write(&path, entries.iter().map(Value::to_string).collect::<Vec<_>>().join("\n")).unwrap();

        let all: Value = serde_json::from_str(&page(&path, None, None).unwrap()).unwrap();
        let texts: Vec<_> = all["messages"].as_array().unwrap().iter().map(|m| m["text"].as_str().unwrap()).collect();
        assert_eq!(texts, ["Run the tests.", "Running them.", "Bash cargo test", "All passed.", "Tag it."]);
        assert_eq!(all["messages"][4]["role"], "user");
        assert_eq!(all["messages"][2]["role"], "tool");
        assert_eq!(all["messages"][2]["id"], "a1:1");
        assert!(all.get("before").is_none());

        let older: Value = serde_json::from_str(&page(&path, Some("a2"), Some(2)).unwrap()).unwrap();
        assert_eq!(older["messages"][0]["id"], "a1");
        assert_eq!(older["before"], "a1");

        assert_eq!(text(&path, "a1").unwrap().as_deref(), Some("Running them."));
        assert_eq!(text(&path, "a3").unwrap(), None);
        std::fs::remove_file(&path).unwrap();
    }

    fn message(id: &str, role: &str) -> Message {
        Message { id: id.to_owned(), role: role.to_owned(), text: format!("{role} {id}"), at: 0 }
    }

    fn ids(page: &str) -> Vec<String> {
        let page: Value = serde_json::from_str(page).unwrap();
        page["messages"].as_array().unwrap().iter().map(|message| message["id"].as_str().unwrap().to_owned()).collect()
    }

    /// A prompt, the words before the work, `tools` tool calls, the answer.
    fn turn(n: usize, tools: usize) -> Vec<Message> {
        let mut turn = vec![message(&format!("u{n}"), "user"), message(&format!("a{n}"), "assistant")];
        turn.extend((0..tools).map(|tool| message(&format!("a{n}:{tool}"), "tool")));
        turn.push(message(&format!("z{n}"), "assistant"));
        turn
    }

    #[test]
    fn the_replies_are_all_the_agent_said_whole() {
        let mut messages: Vec<Message> = (1..=2).flat_map(|n| turn(n, 3)).collect();
        messages[7].text = "line\n".repeat(3000);
        let ids = |said: Vec<&Message>| said.iter().map(|message| message.id.clone()).collect::<Vec<_>>();
        assert_eq!(ids(said(&messages, None, 20_000)), ["a1", "z1", "a2", "z2"]);
        assert_eq!(said(&messages, None, 20_000)[2].text.len(), 15_000, "a page of `history` would have cut it");
        assert_eq!(ids(said(&messages, Some("a2"), 20_000)), ["z2"]);
        assert!(said(&messages, Some("z2"), 20_000).is_empty());
        // A message that is there no more: all of it again. Past the length the newest are kept, none of them cut.
        assert_eq!(ids(said(&messages, Some("gone"), 20_000)).len(), 4);
        assert_eq!(ids(said(&messages, None, 15_015)), ["a2", "z2"]);
    }

    #[test]
    fn a_chat_page_counts_the_messages_read_not_the_tool_calls() {
        let messages: Vec<Message> = (1..=3).flat_map(|n| turn(n, 100)).collect();
        let page: Value = serde_json::from_str(&chat_paged(&messages, Anchor::Before(None), Some(3))).unwrap();
        let shown = ids(&page.to_string());
        // The last turn whole: its prompt, its words, its hundred commands and its answer.
        assert_eq!(shown.len(), 103);
        assert_eq!((shown[0].as_str(), shown[102].as_str()), ("u3", "z3"));
        assert_eq!(page["before"], "u3");
        let older = chat_paged(&messages, Anchor::Before(Some("u3")), Some(3));
        assert_eq!(ids(&older)[0], "u2");
        // The first page of all, with nothing older, says so by having no `before`.
        let first: Value = serde_json::from_str(&chat_paged(&messages, Anchor::Before(Some("u2")), Some(30))).unwrap();
        assert_eq!(first["messages"].as_array().unwrap().len(), 103);
        assert!(first.get("before").is_none());
    }

    #[test]
    fn a_chat_page_ends_past_its_most_tool_calls() {
        let messages = turn(1, TOOLS_MOST + 50);
        let page: Value = serde_json::from_str(&chat_paged(&messages, Anchor::Before(None), Some(30))).unwrap();
        assert_eq!(page["messages"].as_array().unwrap().len(), TOOLS_MOST + 1);
        let before = page["before"].as_str().unwrap();
        assert_eq!(before, format!("a1:{}", 50));
        let older = ids(&chat_paged(&messages, Anchor::Before(Some(before)), Some(30)));
        assert_eq!(older.len(), 52);
        assert_eq!(older[0], "u1");
    }

    #[test]
    fn what_came_after_a_message_follows_it_or_replaces_it_all() {
        let messages: Vec<Message> = (1..=2).flat_map(|n| turn(n, 3)).collect();
        let since: Value = serde_json::from_str(&chat_paged(&messages, Anchor::After("z1"), None)).unwrap();
        assert_eq!(since["after"], "z1");
        assert_eq!(ids(&since.to_string()), ["u2", "a2", "a2:0", "a2:1", "a2:2", "z2"]);
        assert!(since.get("before").is_none());
        // Nothing new: an empty page that follows it.
        let nothing: Value = serde_json::from_str(&chat_paged(&messages, Anchor::After("z2"), None)).unwrap();
        assert_eq!((nothing["after"].as_str(), nothing["messages"].as_array().unwrap().len()), (Some("z2"), 0));
        // More than a page came: the newest page, no `after`.
        let more: Value = serde_json::from_str(&chat_paged(&messages, Anchor::After("u1"), Some(2))).unwrap();
        assert!(more.get("after").is_none());
        assert_eq!(more["before"], "a2");
        // A message not there: the newest page.
        let unknown: Value = serde_json::from_str(&chat_paged(&messages, Anchor::After("gone"), None)).unwrap();
        assert!(unknown.get("after").is_none());
        assert_eq!(unknown["messages"].as_array().unwrap().len(), 12);
    }

    #[test]
    fn a_tool_call_is_shortened_further_than_words() {
        let mut long = message("a1:1", "tool");
        long.text = "x".repeat(TOOL_LENGTH * 3);
        let mut words = message("a1", "assistant");
        words.text = "y".repeat(TOOL_LENGTH * 3);
        let page: Value = serde_json::from_str(&chat_paged(&[words, long], Anchor::Before(None), None)).unwrap();
        assert_eq!(page["messages"][0]["text"].as_str().unwrap().chars().count(), TOOL_LENGTH * 3);
        assert_eq!(page["messages"][1]["text"].as_str().unwrap().chars().count(), TOOL_LENGTH + 1);
    }

    #[test]
    fn a_transcript_is_read_again_only_past_what_was_read() {
        let path = std::env::temp_dir().join(format!("otto-history-grows-{}.jsonl", std::process::id()));
        let line = |uuid: &str, text: &str| {
            json!({ "type": "user", "uuid": uuid, "timestamp": "2026-12-09T10:00:00Z", "message": { "content": text } })
                .to_string()
        };
        std::fs::write(&path, format!("{}\n", line("u1", "one"))).unwrap();
        assert_eq!(read(&path).unwrap().len(), 1);
        // A line being written is not read half; once whole, it is.
        let half = line("u2", "two");
        let mut file = std::fs::OpenOptions::new().append(true).open(&path).unwrap();
        use std::io::Write;
        file.write_all(&half.as_bytes()[..10]).unwrap();
        assert_eq!(read(&path).unwrap().len(), 1);
        file.write_all(format!("{}\n{}\n", &half[10..], line("u3", "three")).as_bytes()).unwrap();
        let texts: Vec<String> = read(&path).unwrap().iter().map(|message| message.text.clone()).collect();
        assert_eq!(texts, ["one", "two", "three"]);
        // Written anew, shorter: read from its start.
        std::fs::write(&path, format!("{}\n", line("v1", "again"))).unwrap();
        assert_eq!(read(&path).unwrap().iter().map(|message| message.id.as_str()).collect::<Vec<_>>(), ["v1"]);
        std::fs::remove_file(&path).unwrap();
    }
}
