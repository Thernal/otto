//! The chat with Otto, every message of it, in `~/.config/otto/assistant/chat.jsonl` — the source of truth the phone
//! backfills from (`ottoHistory`) and Otto searches (`history_search`). The database keeps none of it once
//! delivered.

use crate::log::now_ms;
use crate::protocol::{ChatFile, ChatRole, ReplyTo, Say};
use anyhow::Result;
use serde::{Deserialize, Serialize};
use std::io::{BufRead, Write};
use std::path::PathBuf;
use tokio::sync::{Mutex, broadcast};

const PAGE: usize = 50;
const MAX_PAGE: usize = 200;

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Entry {
    /// Time-ordered: the milliseconds, then a counter.
    pub id: String,
    pub role: ChatRole,
    pub text: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub task_id: Option<String>,
    /// The task the entry is about, also when it lives in the main chat.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub about_task_id: Option<String>,
    /// The profile's chat of the main chat the entry belongs to (`work`); absent, `personal`. A task's thread has none.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub profile: Option<String>,
    /// Where an owner's message came from: `phone`, `terminal`, a Mac's name.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub source: Option<String>,
    /// The action card the entry stands for: its place in the thread.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub action_id: Option<String>,
    /// The file the entry hands the owner (`/files`): its card in the chat.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub file: Option<ChatFile>,
    /// Kept from the owner's chat: only its task's thread holds it — a page of that thread, Otto's search. Never
    /// streamed, delivered or pushed, and not in the main chat's pages, which the apps show whole.
    #[serde(default, skip_serializing_if = "std::ops::Not::not")]
    pub quiet: bool,
    /// Otto's message as a title with its description; `text` is the same as markdown.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub say: Option<Say>,
    /// An owner's message: the message it answers.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub reply_to: Option<ReplyTo>,
    pub at: i64,
}

impl Entry {
    fn new(role: ChatRole, text: &str, task_id: Option<String>) -> Self {
        Self {
            id: String::new(),
            role,
            text: text.to_owned(),
            task_id,
            about_task_id: None,
            profile: None,
            source: None,
            action_id: None,
            file: None,
            quiet: false,
            say: None,
            reply_to: None,
            at: 0,
        }
    }
}

pub struct Archive {
    path: PathBuf,
    last: Mutex<String>,
    /// Every new entry, for `otto chat`.
    pub added: broadcast::Sender<Entry>,
}

impl Default for Archive {
    fn default() -> Self {
        Self::at(crate::paths::config_dir().join("assistant/chat.jsonl"))
    }
}

impl Archive {
    pub fn at(path: PathBuf) -> Self {
        Self { path, last: Mutex::new(String::new()), added: broadcast::channel(256).0 }
    }

    pub async fn add(&self, role: ChatRole, text: &str, task_id: Option<String>, source: Option<String>) -> Result<Entry> {
        self.write(Entry { source, ..Entry::new(role, text, task_id) }).await
    }

    /// Otto's answer in the thread of `task_id`, which has no profile, or in the main chat of `profile` (`None`,
    /// personal), about the task `about` when given.
    pub async fn add_answer(&self, text: &str, task_id: Option<String>, about: Option<String>, profile: Option<String>) -> Result<Entry> {
        let profile = profile.filter(|_| task_id.is_none());
        self.write(Entry { about_task_id: about, profile, ..Entry::new(ChatRole::Assistant, text, task_id) }).await
    }

    /// Otto's title with its description, in the thread of `task_id` or the main chat of `profile`.
    pub async fn add_say(&self, say: Say, task_id: Option<String>, profile: Option<String>) -> Result<Entry> {
        let text = match &say.body {
            Some(body) => format!("**{}** — {body}", say.title),
            None => format!("**{}**", say.title),
        };
        let profile = profile.filter(|_| task_id.is_none());
        let about_task_id = task_id.clone();
        self.write(Entry { say: Some(say), profile, about_task_id, ..Entry::new(ChatRole::Assistant, &text, task_id) }).await
    }

    /// The owner's words from `source`, in the thread of `task_id` or the main chat, answering `reply_to` when given.
    pub async fn add_owner(
        &self,
        text: &str,
        task_id: Option<String>,
        source: &str,
        reply_to: Option<ReplyTo>,
        profile: Option<String>,
    ) -> Result<Entry> {
        let profile = profile.filter(|_| task_id.is_none());
        self.write(Entry { source: Some(source.to_owned()), reply_to, profile, ..Entry::new(ChatRole::Owner, text, task_id) }).await
    }

    /// An entry about the task `about`, in its thread (`task_id`) or the main chat.
    pub async fn add_about(&self, role: ChatRole, text: &str, task_id: Option<String>, about: Option<String>) -> Result<Entry> {
        self.write(Entry { about_task_id: about, ..Entry::new(role, text, task_id) }).await
    }

    /// An entry only the thread of `task_id` keeps, kept from the owner's chat (`Entry::quiet`).
    pub async fn add_quiet(&self, role: ChatRole, text: &str, task_id: &str) -> Result<Entry> {
        let task = Some(task_id.to_owned());
        self.write(Entry { about_task_id: task.clone(), quiet: true, ..Entry::new(role, text, task) }).await
    }

    /// An action card's place in the chat: an event that names it, about its task.
    pub async fn add_card(&self, text: &str, task_id: Option<String>, action_id: &str) -> Result<Entry> {
        let entry = Entry { about_task_id: task_id.clone(), action_id: Some(action_id.to_owned()), ..Entry::new(ChatRole::Event, text, task_id) };
        self.write(entry).await
    }

    /// A file handed to the owner: Otto's message with its card, about its task, in its thread or the main chat.
    pub async fn add_file(&self, text: &str, task_id: Option<String>, file: ChatFile) -> Result<Entry> {
        let entry = Entry { about_task_id: task_id.clone(), file: Some(file), ..Entry::new(ChatRole::Assistant, text, task_id) };
        self.write(entry).await
    }

    /// Writes `entry`, timed and given its id now; streamed to `otto chat` unless it is quiet.
    async fn write(&self, mut entry: Entry) -> Result<Entry> {
        let at = now_ms();
        let mut last = self.last.lock().await;
        let mut id = format!("{at:013}-0000");
        if *last >= id {
            let counter = last.rsplit('-').next().and_then(|n| n.parse::<u32>().ok()).unwrap_or(0) + 1;
            id = format!("{}-{counter:04}", &last[..13]);
        }
        *last = id.clone();
        (entry.id, entry.at) = (id, at);
        if let Some(directory) = self.path.parent() {
            std::fs::create_dir_all(directory)?;
        }
        let mut file = std::fs::OpenOptions::new().create(true).append(true).open(&self.path)?;
        writeln!(file, "{}", serde_json::to_string(&entry)?)?;
        if !entry.quiet {
            let _ = self.added.send(entry.clone());
        }
        Ok(entry)
    }

    fn entries(&self) -> Vec<Entry> {
        let Ok(file) = std::fs::File::open(&self.path) else { return Vec::new() };
        std::io::BufReader::new(file)
            .lines()
            .map_while(Result::ok)
            .filter_map(|line| serde_json::from_str(&line).ok())
            .collect()
    }

    /// The entry that hands the owner the file `file_id`.
    pub fn of_file(&self, file_id: &str) -> Option<Entry> {
        self.entries().into_iter().find(|entry| entry.file.as_ref().is_some_and(|file| file.file_id == file_id))
    }

    /// A page of `limit` entries before `before` (the newest when `None`), oldest first, of one task's thread when
    /// `task_id` is given — its quiet entries too — else of the whole chat as the apps show it, without them; and the
    /// first entry's id when older ones are left.
    pub fn page(&self, before: Option<&str>, limit: Option<usize>, task_id: Option<&str>) -> (Vec<Entry>, Option<String>) {
        let limit = limit.unwrap_or(PAGE).clamp(1, MAX_PAGE);
        let entries: Vec<Entry> = self
            .entries()
            .into_iter()
            .filter(|entry| before.is_none_or(|before| entry.id.as_str() < before))
            .filter(|entry| match task_id {
                Some(task) => entry.task_id.as_deref() == Some(task),
                None => !entry.quiet,
            })
            .collect();
        let start = entries.len().saturating_sub(limit);
        let more = (start > 0).then(|| entries[start].id.clone());
        (entries[start..].to_vec(), more)
    }

    /// The entries whose text holds every word of `query`, newest first.
    pub fn search(&self, query: &str, limit: usize) -> Vec<Entry> {
        let words: Vec<String> = query.split_whitespace().map(str::to_lowercase).collect();
        let mut found: Vec<Entry> = self
            .entries()
            .into_iter()
            .filter(|entry| {
                let text = entry.text.to_lowercase();
                !words.is_empty() && words.iter().all(|word| text.contains(word))
            })
            .collect();
        found.reverse();
        found.truncate(limit);
        found
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn an_owner_reply_is_kept_with_its_message_and_an_old_line_reads_without_one() {
        let path = std::env::temp_dir().join(format!("otto-reply-{}.jsonl", std::process::id()));
        let _ = std::fs::remove_file(&path);
        let archive = Archive::at(path.clone());
        let reply = ReplyTo::new("1793100900000-0000", "Lane 2 goes on", "worker", Some("t1"));
        let entry = archive.add_owner("And this one", Some("t1".to_owned()), "phone", reply.clone(), None).await.unwrap();
        assert_eq!(entry.reply_to, reply);
        assert_eq!(entry.source.as_deref(), Some("phone"));
        let line = std::fs::read_to_string(&path).unwrap();
        assert!(line.contains(r#""replyTo":{"messageId":"1793100900000-0000","text":"Lane 2 goes on","author":"worker","taskId":"t1"}"#), "{line}");
        let plain = archive.add_owner("Thanks.", None, "terminal", None, None).await.unwrap();
        assert!(!serde_json::to_string(&plain).unwrap().contains("replyTo"));
        let (page, _) = archive.page(None, None, None);
        assert_eq!(page.iter().map(|entry| entry.reply_to.is_some()).collect::<Vec<_>>(), [true, false]);
        let old: Entry = serde_json::from_str(r#"{"id":"1-0000","role":"owner","text":"hi","at":1}"#).unwrap();
        assert_eq!(old.reply_to, None);
        let _ = std::fs::remove_file(&path);
    }

    #[tokio::test]
    async fn pages_go_back_in_time_and_search_finds_words() {
        let path = std::env::temp_dir().join(format!("otto-archive-{}.jsonl", std::process::id()));
        let _ = std::fs::remove_file(&path);
        let archive = Archive::at(path.clone());
        for n in 0..5 {
            archive.add(ChatRole::Owner, &format!("message {n}"), (n % 2 == 0).then(|| "t".to_owned()), None).await.unwrap();
        }
        archive.add(ChatRole::Assistant, "the keystore is backed up", None, None).await.unwrap();
        let (page, more) = archive.page(None, Some(2), None);
        assert_eq!(page.iter().map(|e| e.text.as_str()).collect::<Vec<_>>(), ["message 4", "the keystore is backed up"]);
        let (older, _) = archive.page(more.as_deref(), Some(10), None);
        assert_eq!(older.len(), 4);
        let (thread, _) = archive.page(None, None, Some("t"));
        assert_eq!(thread.len(), 3);
        assert_eq!(archive.search("KEYSTORE backed", 5).len(), 1);
        assert!(archive.search("", 5).is_empty());
        let ids: Vec<String> = archive.entries().into_iter().map(|e| e.id).collect();
        let mut sorted = ids.clone();
        sorted.sort();
        sorted.dedup();
        assert_eq!(ids, sorted);
        let _ = std::fs::remove_file(&path);
    }

    #[tokio::test]
    async fn an_entry_says_which_task_it_is_about_and_old_lines_still_read() {
        let path = std::env::temp_dir().join(format!("otto-archive-about-{}.jsonl", std::process::id()));
        // A line written before entries said what they are about.
        std::fs::write(&path, concat!(r#"{"id":"1793099999000-0000","role":"event","text":"Worker done.","taskId":"t1","at":1793099999000}"#, "\n")).unwrap();
        let archive = Archive::at(path.clone());
        let t1 = || Some("t1".to_owned());

        // A task's event and card: in its thread, and about it.
        let event = archive.add_about(ChatRole::Event, "Worker asks.", t1(), t1()).await.unwrap();
        let card = archive.add_card("Card: Tag the Shopfront release — run on MacBook Pro", t1(), "a1").await.unwrap();
        // Otto's answer to the event: in the main chat, about t1. The owner's words: their `taskId` alone says where.
        let answer = archive.add_about(ChatRole::Assistant, "The worker is answered.", None, t1()).await.unwrap();
        let owner = archive.add(ChatRole::Owner, "Thanks.", None, Some("phone".to_owned())).await.unwrap();
        let about = |entry: &Entry| (entry.task_id.clone(), entry.about_task_id.clone());
        assert_eq!([&event, &card, &answer, &owner].map(about), [(t1(), t1()), (t1(), t1()), (None, t1()), (None, None)]);
        assert_eq!(archive.add_card("Card: Back up the vault", None, "a2").await.unwrap().about_task_id, None);

        let written = std::fs::read_to_string(&path).unwrap();
        assert!(written.lines().nth(3).unwrap().contains(r#""aboutTaskId":"t1""#));
        assert!(!written.lines().nth(4).unwrap().contains("aboutTaskId"));
        let (all, _) = archive.page(None, None, None);
        assert_eq!(all.len(), 6);
        assert_eq!((all[0].text.as_str(), about(&all[0])), ("Worker done.", (t1(), None)));
        assert_eq!(all[1..5], [event, card, answer, owner]);
        let _ = std::fs::remove_file(&path);
    }

    #[tokio::test]
    async fn a_quiet_entry_stays_in_its_thread_and_out_of_the_chat() {
        let path = std::env::temp_dir().join(format!("otto-archive-quiet-{}.jsonl", std::process::id()));
        let _ = std::fs::remove_file(&path);
        let archive = Archive::at(path.clone());
        let mut added = archive.added.subscribe();
        let quiet = archive.add_quiet(ChatRole::Event, "Worker 222ad208 finished its turn: working", "t1").await.unwrap();
        let shown = archive.add_about(ChatRole::Event, "Worker 222ad208 finished its turn: question", Some("t1".to_owned()), None).await.unwrap();
        // Streamed to `otto chat` and the desktop: the shown one alone.
        assert_eq!(added.try_recv().unwrap(), shown);
        assert!(added.try_recv().is_err());
        // The main chat's pages, which the phone backfills from, leave it out; its task's thread has both.
        assert_eq!(archive.page(None, None, None).0, std::slice::from_ref(&shown));
        assert_eq!(archive.page(None, None, Some("t1")).0, [quiet.clone(), shown]);
        assert_eq!(archive.search("working", 5), [quiet]);
        assert!(std::fs::read_to_string(&path).unwrap().lines().next().unwrap().contains(r#""quiet":true"#));
        let _ = std::fs::remove_file(&path);
    }

    #[tokio::test]
    async fn an_entry_carries_its_profile_when_it_is_not_personal_and_old_lines_read_without_one() {
        let path = std::env::temp_dir().join(format!("otto-archive-profile-{}.jsonl", std::process::id()));
        let _ = std::fs::remove_file(&path);
        std::fs::write(&path, concat!(r#"{"id":"1793099999000-0000","role":"assistant","text":"Morning.","at":1793099999000}"#, "\n")).unwrap();
        let archive = Archive::at(path.clone());
        let work = archive.add_owner("Release notes?", None, "phone", None, Some("work".to_owned())).await.unwrap();
        let answer = archive.add_answer("Drafted.", None, None, Some("work".to_owned())).await.unwrap();
        let thread = archive.add_answer("In the thread.", Some("t1".to_owned()), None, Some("work".to_owned())).await.unwrap();
        let personal = archive.add_answer("Hi.", None, None, None).await.unwrap();
        assert_eq!([&work, &answer, &thread, &personal].map(|entry| entry.profile.as_deref()), [Some("work"), Some("work"), None, None]);
        let written = std::fs::read_to_string(&path).unwrap();
        assert!(written.lines().nth(1).unwrap().contains(r#""profile":"work""#));
        assert!(!written.lines().nth(4).unwrap().contains("profile"));
        let (all, _) = archive.page(None, None, None);
        assert_eq!((all[0].text.as_str(), all[0].profile.as_deref()), ("Morning.", None));
        assert_eq!(all.len(), 5);
        let _ = std::fs::remove_file(&path);
    }
}
