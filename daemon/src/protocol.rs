//! The nodes of the Realtime Database and the push payload, as `~/Desktop/Projects/Otto/docs/protocol`
//! defines them. Its fixtures are the contract with the phone: the test below reads every one of them.

// Live sessions, asks and commands are written from phase 3 on; until then only the test uses them.
#![allow(dead_code)]

use serde::{Deserialize, Serialize};
use serde_json::{Map, Value};
use std::collections::BTreeMap;

/// Milliseconds since the epoch.
pub type Millis = i64;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Platform {
    Android,
    Ios,
    /// A desktop app added as a device (`deviceAdd`): no push token.
    Desktop,
}

/// Whether a device's `name` was made from the protocol's lists or chosen by the owner.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Named {
    Default,
    Chosen,
}

/// The OS a computer runs; `windows` is the daemon in WSL2.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Computer {
    Macos,
    Linux,
    Windows,
}

impl Computer {
    /// The OS this daemon runs on; WSL2 is Linux that says so in its kernel release.
    pub fn here() -> Self {
        if cfg!(target_os = "macos") {
            Self::Macos
        } else if std::fs::read_to_string("/proc/sys/kernel/osrelease").is_ok_and(|release| release.to_lowercase().contains("microsoft")) {
            Self::Windows
        } else {
            Self::Linux
        }
    }
}

/// `/macs/{macId}`: a computer running the daemon (wire name kept).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Mac {
    /// The computer's own name — a default or the owner's.
    pub name: String,
    /// From a daemon older than names: none, read as chosen.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub named: Option<Named>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub platform: Option<Computer>,
    /// The OS's own computer name, shown small.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub host: Option<String>,
    /// Each Claude Code alias on this Mac and its account's `accountId`; none is no field at all (the database keeps
    /// no empty map), which must not make the whole of `/macs` unreadable.
    #[serde(default)]
    pub aliases: BTreeMap<String, String>,
    pub started_at: Millis,
    pub last_seen_at: Millis,
    /// Its public keys; none while its daemon has none it can read.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub keys: Option<MacKeys>,
    /// The phone connected to it that tests run on, by its model ("Pixel 7a"): one adb lists as a device, no
    /// emulator. None, no field.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub test_phone: Option<String>,
}

/// A Mac's public keys (`docs/protocol` → A Mac's keys): SEC1 uncompressed points, base64url; `kid` names the pair.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct MacKeys {
    pub kid: String,
    pub seal: String,
    pub sign: String,
}

/// `/agreements/{topic}`: what the managers agreed — `phoneTests` (the computer whose phone tests run on) or
/// `heavyBuilds` (the computer heavy builds run on, or `own`: each repo's own).
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Agreement {
    /// A computer's id, or `own`.
    pub on: String,
    /// The computer whose manager agreed it.
    pub by: String,
    pub at: Millis,
}

/// `/pairing/{code}`: an open pairing, then the phone's claim and the decision of the Mac that opened it.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Pairing {
    pub mac_id: String,
    pub created_at: Millis,
    pub expires_at: Millis,
    /// The Mac's public keys, which the phone pins when the QR's `kid` is theirs.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub keys: Option<MacKeys>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub claim: Option<PairingClaim>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub state: Option<PairingState>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub reason: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum PairingState {
    Paired,
    Rejected,
}

/// `/pairing/{code}/claim`, written by the phone: its name (a default or the owner's) and its model.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PairingClaim {
    pub uid: String,
    pub device_id: String,
    pub name: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub named: Option<Named>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub model: Option<String>,
    pub platform: Platform,
    pub fcm_token: String,
    pub public_key: String,
    pub claimed_at: Millis,
    /// Shows that the phone read the code on the computer's screen, which the database never holds.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub proof: Option<String>,
}

/// `/invitations/{node}`: another person asked to this computer. Read by whoever holds the link, whose code names the node.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Invitation {
    pub mac_id: String,
    pub mac: String,
    /// The uid the person signs in as, made for them.
    pub person_id: String,
    pub created_at: Millis,
    pub expires_at: Millis,
    pub keys: MacKeys,
    /// Signs them in once as `person_id`; gone once the invitation is claimed.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub token: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub claim: Option<InvitationClaim>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub state: Option<InvitationState>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum InvitationState {
    /// The claim is good; the owner compares the number.
    Asks,
    Joined,
    Refused,
}

/// `/invitations/{node}/claim`, written by the invited person's computer.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct InvitationClaim {
    pub person_id: String,
    pub name: String,
    pub mac_id: String,
    /// Its `sign` key, as in `/macs/{macId}/keys`: every request is verified with it.
    pub public_key: String,
    pub claimed_at: Millis,
    pub proof: String,
}

/// `/people/{personId}`: a person who may ask this computer for work.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Person {
    /// The computer that invited them, the only one they ask.
    pub mac_id: String,
    pub name: String,
    pub state: PersonState,
    /// Shown on both screens while `state` is `asks`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub number: Option<String>,
    pub asked_at: Millis,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub joined_at: Option<Millis>,
    /// The commands always allowed, by name.
    #[serde(default, skip_serializing_if = "BTreeMap::is_empty")]
    pub always: BTreeMap<String, Allowed>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum PersonState {
    Asks,
    In,
}

/// A command a person may always have run: with these words, in this folder, whatever its values.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Allowed {
    pub words: String,
    pub path: String,
    pub at: Millis,
}

/// `/guestRequests/{macId}/{requestId}`: what a person's agent asks, written and signed by their computer.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GuestRequest {
    pub id: String,
    pub person_id: String,
    pub to_mac_id: String,
    pub command: String,
    pub words: String,
    #[serde(default, skip_serializing_if = "BTreeMap::is_empty")]
    pub params: BTreeMap<String, String>,
    pub created_at: Millis,
    /// By the person's computer, over the rest.
    pub signature: String,
}

/// `/requests/{requestId}`: a request this computer verified, as the owner sees it.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AskedWork {
    pub mac_id: String,
    pub mac: String,
    pub person_id: String,
    pub person: String,
    pub command: String,
    pub words: String,
    #[serde(default, skip_serializing_if = "BTreeMap::is_empty")]
    pub params: BTreeMap<String, String>,
    pub state: WorkState,
    /// Run without asking the owner.
    #[serde(default, skip_serializing_if = "std::ops::Not::not")]
    pub always: bool,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub path: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub session_id: Option<String>,
    /// Why it failed.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub error: Option<String>,
    pub created_at: Millis,
    pub updated_at: Millis,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum WorkState {
    Asks,
    Running,
    Done,
    Failed,
    Refused,
}

/// `/guestAnswers/{personId}/{requestId}`: what became of a request, for the person who asked.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GuestAnswer {
    pub state: WorkState,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub text: Option<String>,
    /// Its bytes are in `/guestFiles/{personId}/{requestId}`, in chunks.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub file: Option<GuestFile>,
    pub updated_at: Millis,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GuestFile {
    pub name: String,
    pub mime: String,
    pub size: u64,
    pub sha256: String,
    pub chunks: usize,
}

/// `/devices/{deviceId}`.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Device {
    pub name: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub named: Option<Named>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub model: Option<String>,
    pub platform: Platform,
    /// None for a desktop: it gets no push.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub fcm_token: Option<String>,
    pub public_key: String,
    pub paired_at: Millis,
    pub last_seen_at: Millis,
}

/// `/inbox/{deviceId}/{messageId}`.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct InboxMessage {
    pub kind: InboxKind,
    pub mac_id: String,
    /// The Mac's name when it sent the message.
    pub mac: String,
    pub session_id: String,
    pub account_id: String,
    pub alias: String,
    pub project: String,
    /// Where it is from at a glance: an agent's `Project/part`, a task's title, a computer's name; empty, Otto's chat.
    pub title: String,
    pub text: String,
    /// The short status its push shows over `text` (`Finished`, `Needs you`, `Failed: rate limit`); absent, the push
    /// shows `text` itself — Otto's answer, an agent's note.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub status: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub voice_text: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub failure: Option<Failure>,
    /// `kind: otto`: the message's id in the assistant's archive — the same on every device and in `ottoHistory`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub message_id: Option<String>,
    /// `kind: otto`: who speaks — the assistant, the owner (from another place: the terminal, a Mac), or an event.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub role: Option<ChatRole>,
    /// The task the message belongs to: its thread in the app.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub task_id: Option<String>,
    /// `kind: otto`: the task the message is about, also when it is in the main chat — the phone marks it with the task.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub about_task_id: Option<String>,
    /// `kind: otto`: the file the message hands the owner, its bytes in `/files` until a phone takes them.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub file: Option<ChatFile>,
    /// `kind: otto`, the owner's: the message it answers.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub reply_to: Option<ReplyTo>,
    /// `kind: otto`, a message of the main chat: the profile's chat it belongs to; absent, `personal`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub profile: Option<String>,
    /// `kind: otto`: the message as a title with its description (The manager → What Otto says).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub say: Option<Say>,
    /// `kind: otto`: a line of a task's thread the owner's main chat does not carry (a worker's plain turn end): shown
    /// in that thread, never pushed. An app that does not know it shows the message as any other of the task.
    #[serde(default, skip_serializing_if = "std::ops::Not::not")]
    pub quiet: bool,
    pub created_at: Millis,
}

/// A message of Otto's as a title with its description, drawn folded under it; `text` holds the same as markdown.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Say {
    pub title: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub body: Option<String>,
    /// The state drawn before the title.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub glyph: Option<Glyph>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub icon: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub open: Option<bool>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub link: Option<SayLink>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub keys: Vec<SayKey>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Glyph {
    Working,
    Asks,
    Permission,
    Stuck,
    Done,
    Failed,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SayLink {
    pub label: String,
    /// `otto://agent/…` or `otto://otto` (Routes).
    pub route: String,
}

/// A plain key at a said message's end: a tap signs `command` and sends it as the device's own.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SayKey {
    pub label: String,
    pub command: SayCommand,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub pick: Option<bool>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SayCommand {
    pub name: String,
    pub mac_id: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub args: Option<std::collections::BTreeMap<String, String>>,
}

/// A file a chat message hands the owner: what its card shows before `/files/{fileId}` is read and after it is gone.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ChatFile {
    pub file_id: String,
    pub name: String,
    pub mime: String,
    pub size: u64,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub title: Option<String>,
    /// The Mac's copy in Otto's cache, `~` for the home folder: where the file still is once the node is gone.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub path: Option<String>,
}

/// `/files/{fileId}`: a file handed to the owner, written by the daemon of the Mac it comes from; its bytes are in
/// `/fileData/{fileId}/{index}`, `chunks` base64 strings. The phone that opens it saves it and deletes both.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OutgoingFile {
    pub mac_id: String,
    pub mac: String,
    pub name: String,
    pub mime: String,
    pub size: u64,
    /// Of the whole file, lowercase hex.
    pub sha256: String,
    pub chunks: usize,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub title: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub task_id: Option<String>,
    pub created_at: Millis,
    pub expires_at: Millis,
}

/// The message of the chat an owner's message answers, whole or the part the owner selected (`docs/protocol` → The
/// chat → Replies).
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ReplyTo {
    /// The answered message's id in the archive.
    pub message_id: String,
    /// The words quoted: at most `ReplyTo::MAX_TEXT` characters.
    pub text: String,
    /// `owner`, `otto`, `worker` or `event` — kept a string: an app may send one this daemon does not know.
    pub author: String,
    /// The answered message's task.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub task_id: Option<String>,
}

impl ReplyTo {
    /// The longest quote, in characters.
    pub const MAX_TEXT: usize = 280;

    /// A reply as an app sent it, made safe to keep: the quote on one line, cut to `MAX_TEXT` characters with `…`;
    /// `None` without an id.
    pub fn new(message_id: &str, text: &str, author: &str, task_id: Option<&str>) -> Option<Self> {
        let message_id = message_id.trim();
        if message_id.is_empty() {
            return None;
        }
        let words = text.split_whitespace().collect::<Vec<_>>().join(" ");
        let text = if words.chars().count() > Self::MAX_TEXT {
            let kept: String = words.chars().take(Self::MAX_TEXT - 1).collect();
            format!("{}…", kept.trim_end())
        } else {
            words
        };
        let author = match author.trim() {
            "" => "message".to_owned(),
            author => author.to_owned(),
        };
        let task_id = task_id.map(str::trim).filter(|task| !task.is_empty()).map(str::to_owned);
        Some(Self { message_id: message_id.to_owned(), text, author, task_id })
    }

    /// Who wrote the answered message, as Otto reads it.
    pub fn whose(&self) -> &str {
        match self.author.as_str() {
            "owner" => "the owner's own",
            "otto" => "your",
            "worker" => "a worker's",
            "event" => "the daemon's",
            _ => "a",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum InboxKind {
    Stop,
    Notification,
    Failure,
    /// A message of the chat with Otto.
    Otto,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Failure {
    /// `rate_limit`, `overloaded`, … — as Claude Code's StopFailure names it, so kept a string.
    pub error: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub detail: Option<String>,
}

/// `/live/{macId}/{sessionId}`.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LiveSession {
    pub account_id: String,
    pub alias: String,
    pub project: String,
    pub cwd: String,
    pub state: LiveState,
    /// What the owner reads of it, one of five: the agent's own word, or the hooks' while it says none. `state` says
    /// where its turn stands, for what is typed into it. Absent from a daemon older than it.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub status: Option<AgentStatus>,
    /// What a `pending` or `waiting` one waits on, in the agent's words.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub about: Option<String>,
    /// What the owner or an agent made of its tab, in every app; absent while it is as it came.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tab: Option<Tab>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub title: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub last_line: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub model: Option<String>,
    /// How much of the context window is used, 0–100.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub context: Option<i64>,
    /// The reasoning effort set for the session: `low`, `medium`, `high`, `xhigh` or `max`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub effort: Option<String>,
    /// For a session started with a permission mode: the one it is in, as its hooks report it. Absent for every other.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub permission_mode: Option<PermissionMode>,
    /// Tokens the session has spent so far, from its transcript: input, cache writes and output of each assistant
    /// message, counted once; cache reads and subagents' own transcripts are not counted.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tokens: Option<i64>,
    /// What the session has cost so far, in USD, at list price.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub cost_usd: Option<f64>,
    /// The session runs in tmux: the commands that type into it reach it.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tmux: Option<bool>,
    /// The agent's name, "Notification taps".
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub name: Option<String>,
    /// The repo `cwd` is in, by the vault's project hubs.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub repo: Option<Repo>,
    /// The git branch of `cwd`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub branch: Option<String>,
    /// The worktree's path when `cwd` is in one, `~` for the home folder.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub worktree: Option<String>,
    /// The `sessionId` of the agent that started it.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub parent: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub origin: Option<Origin>,
    /// When it entered its `state`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub since: Option<Millis>,
    /// What it waits on, in `asks`, `permission`, `stuck` and `failed`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub point: Option<Point>,
    /// What it takes of the computer's budget.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub load: Option<AgentLoad>,
    /// `true` while its turn is over and its `status` is `pending`: what a client older than `status` shows at work.
    /// Absent for every other.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub background: Option<bool>,
    /// When its last turn ended by itself (`Stop`), while it is `idle` or `done` since and nothing goes on: what a
    /// client marks as finished until the owner has looked. Absent for every other — a turn stopped with Esc too.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub finished_at: Option<Millis>,
    /// A build it started that runs now, whatever its turn does: it holds a heavy load. It says nothing of `status`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub build: Option<Build>,
    pub updated_at: Millis,
}

/// A build running on a computer: a Gradle, Cargo or Xcode build, a Docker, Flutter or Swift one, read from its
/// processes (`/live/…/build`, `/load/…/builds`).
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Build {
    /// What builds: `Gradle`, `Cargo`, `Xcode`, `Docker`, `Flutter`, `Swift`.
    pub kind: String,
    pub since: Millis,
    /// Waiting in `otto queue` for the build slot, not building yet.
    #[serde(default, skip_serializing_if = "std::ops::Not::not")]
    pub queued: bool,
}

/// `/archive/{macId}/{sessionId}`: a closed agent.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ArchiveEntry {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub name: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub repo: Option<Repo>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub branch: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub model: Option<String>,
    /// As `/live`'s.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub permission_mode: Option<PermissionMode>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub opened: Option<Millis>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub closed: Option<Millis>,
    /// Milliseconds from opened to closed.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub took: Option<Millis>,
    /// The state it closed in.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub state: Option<LiveState>,
    /// What came of it.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub result: Option<String>,
    /// How the result was verified.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub checked: Option<String>,
}

/// An agent's tab where it differs from what the session itself says: its title.
#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct Tab {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub name: Option<String>,
}

impl LiveSession {
    /// The name it is shown by: its tab's, else its own.
    pub fn shown_name(&self) -> Option<&str> {
        self.tab.as_ref().and_then(|tab| tab.name.as_deref()).or(self.name.as_deref())
    }
}

/// A repo as `/live` names it: the vault hub, the repo as a person reads it ("Otto · app") and its checkout.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct Repo {
    pub hub: String,
    pub name: String,
    pub path: String,
}

/// Claude Code's `--permission-mode`, by its own names (`claude --help`, 2.1.332): the only values the daemon takes and
/// the only ones it puts on a shell line. `agentStart` and `newSession` take one; `/live` and the archive name it.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum PermissionMode {
    AcceptEdits,
    Auto,
    BypassPermissions,
    Manual,
    DontAsk,
    Plan,
}

impl PermissionMode {
    pub const ALL: [Self; 6] =
        [Self::AcceptEdits, Self::Auto, Self::BypassPermissions, Self::Manual, Self::DontAsk, Self::Plan];

    pub fn name(self) -> &'static str {
        match self {
            Self::AcceptEdits => "acceptEdits",
            Self::Auto => "auto",
            Self::BypassPermissions => "bypassPermissions",
            Self::Manual => "manual",
            Self::DontAsk => "dontAsk",
            Self::Plan => "plan",
        }
    }

    pub fn named(name: &str) -> Option<Self> {
        Self::ALL.into_iter().find(|mode| mode.name() == name)
    }

    /// A hook's `permission_mode`, which calls `manual` `default`.
    pub fn reported(name: &str) -> Option<Self> {
        if name == "default" { Some(Self::Manual) } else { Self::named(name) }
    }

    /// A command's `permissionMode`: absent or blank is none; anything but one of the names is refused.
    pub fn asked(value: Option<&str>) -> anyhow::Result<Option<Self>> {
        let Some(name) = value.map(str::trim).filter(|name| !name.is_empty()) else { return Ok(None) };
        match Self::named(name) {
            Some(mode) => Ok(Some(mode)),
            None => anyhow::bail!("no permission mode {name}: {}", Self::ALL.map(Self::name).join(", ")),
        }
    }
}

/// Who started a session; `terminal` also for a tmux session found running Claude Code that Otto did not open.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Origin {
    Otto,
    App,
    Terminal,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum LiveState {
    Working,
    /// It asked a question; `waiting`, from a daemon older than these states, is read as this.
    #[serde(alias = "waiting")]
    Asks,
    /// It waits for a permission.
    Permission,
    /// Its screen is at a menu or prompt no hook explains, or it went silent mid-turn.
    Stuck,
    Idle,
    /// It reported its work finished.
    Done,
    Failed,
}

/// A session's status, as the owner reads it.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum AgentStatus {
    /// Just opened, or stopped with Esc: it waits for the owner's message.
    Idle,
    /// In progress.
    Working,
    /// It needs the owner: a question, an approval, a choice, a failure.
    Waiting,
    /// It waits on something long that is not the owner: a build, a CI run, a release.
    Pending,
    /// The work is finished.
    Done,
}

impl AgentStatus {
    /// A status by its word, as `otto status` takes it.
    pub fn named(word: &str) -> Option<Self> {
        match word.trim().to_ascii_lowercase().replace(['_', ' '], "-").as_str() {
            "idle" => Some(Self::Idle),
            "in-progress" | "working" => Some(Self::Working),
            "waiting" | "waiting-for-you" => Some(Self::Waiting),
            "pending" => Some(Self::Pending),
            "done" => Some(Self::Done),
            _ => None,
        }
    }

    pub fn words(self) -> &'static str {
        match self {
            Self::Idle => "idle",
            Self::Working => "in progress",
            Self::Waiting => "waiting for you",
            Self::Pending => "pending",
            Self::Done => "done",
        }
    }
}

impl LiveState {
    /// A question or a prompt waits for an answer.
    pub fn waits(self) -> bool {
        matches!(self, Self::Asks | Self::Permission | Self::Stuck)
    }

    /// Its turn ended: a message typed into it starts the next one.
    pub fn takes_message(self) -> bool {
        matches!(self, Self::Idle | Self::Done | Self::Failed)
    }
}

/// `/live/…/point`: where an agent waits, and what can be picked there.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Point {
    pub kind: PointKind,
    /// The `/asks` entry, when there is one (`ask`, `permission`).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub ask_id: Option<String>,
    /// `permission`: what it is about to run or do.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub command: Option<String>,
    /// `screen`: the menu as the screen shows it; `failure`: the error's lines.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub excerpt: Option<String>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub choices: Vec<Choice>,
    /// `screen`: what Esc sends to it.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub esc_keys: Vec<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum PointKind {
    Ask,
    Permission,
    Screen,
    Failure,
}

/// One thing that can be picked at a point.
#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct Choice {
    pub label: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub sub: Option<String>,
    /// Otto's pick, at most one.
    #[serde(default, skip_serializing_if = "std::ops::Not::not")]
    pub pick: bool,
    /// What the pick types (`screen`), by tmux's key names.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub keys: Vec<String>,
}

/// `/live/…/load`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct AgentLoad {
    pub points: u32,
    pub word: String,
    pub src: LoadSource,
    pub at: Millis,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum LoadSource {
    Reported,
    Estimated,
}

/// `/load/{macId}`: a computer's load budget, who holds it, what waits for it, and its memory, disk and processors.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Load {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub budget: Option<u32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub used: Option<u32>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub holders: Vec<LoadHolder>,
    /// Otto's starts held back, the first to start first.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub queue: Vec<QueuedStart>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub memory: Option<Memory>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub disk: Option<Disk>,
    /// How busy its processors are, 0–100.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub cpu: Option<u32>,
    /// The build slot, as in `/resources`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub slot: Option<Slot>,
    /// Every build running on it, the earliest first: an agent's, and one no agent started.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub builds: Vec<LoadBuild>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub updated_at: Option<Millis>,
}

/// A build in `/load/…/builds`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LoadBuild {
    #[serde(flatten)]
    pub build: Build,
    /// What it builds, as a person reads it: the agent's repo ("Acme · shop-android-app"), else its folder's name.
    pub label: String,
    /// The agent that started it; absent for one no agent started, which `used` counts on its own.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub session_id: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LoadHolder {
    pub session_id: String,
    pub points: u32,
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct QueuedStart {
    pub name: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub model: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub repo: Option<String>,
    /// The name of the agent it is started for.
    #[serde(default, rename = "for", skip_serializing_if = "Option::is_none")]
    pub for_agent: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub wait: Option<Wait>,
    /// For `budget`: it starts once `used` is at most this.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub at: Option<u32>,
}

/// What a queued start waits for.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Wait {
    Budget,
    Account,
    Memory,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Memory {
    #[serde(serialize_with = "gigabytes")]
    pub used_gb: f64,
    #[serde(serialize_with = "gigabytes")]
    pub total_gb: f64,
    /// 0–100.
    pub free_pct: u32,
    pub pressure: Pressure,
    #[serde(serialize_with = "gigabytes")]
    pub swap_gb: f64,
}

/// The disk the owner's files are on, in gigabytes as the system's Storage settings count them (10⁹ bytes).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Disk {
    #[serde(serialize_with = "gigabytes")]
    pub used_gb: f64,
    #[serde(serialize_with = "gigabytes")]
    pub total_gb: f64,
    /// 0–100.
    pub free_pct: u32,
}

/// A whole number of gigabytes is written as one: `32`, not `32.0`.
fn gigabytes<S: serde::Serializer>(value: &f64, serializer: S) -> Result<S::Ok, S::Error> {
    match value.fract() == 0.0 {
        true => serializer.serialize_i64(*value as i64),
        false => serializer.serialize_f64(*value),
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Pressure {
    Normal,
    Warn,
    Critical,
}

/// `/limits/{accountId}`: an account's rate limits, as a statusline last reported them.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Limits {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub five_hour: Option<Window>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub seven_day: Option<Window>,
    /// Where the week stood when the day began: the day's allowance is counted from it.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub day: Option<Day>,
    pub updated_at: Millis,
}

/// The start of a day on the computer that wrote it — its local midnight, or the moment a new week began that day —
/// and the week's use then, 0–100.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Day {
    pub started_at: Millis,
    pub week_used: i64,
}

/// `/resources/{macId}`: what a Mac lends — its devices and its build slot — and who holds or waits for each.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Resources {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub android: Option<Slot>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub ios: Option<Slot>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub build: Option<Slot>,
    pub updated_at: Millis,
}

/// One lendable thing: who holds it and how many ask for it.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Slot {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub holder: Option<Holder>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub since: Option<Millis>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub waiting: Option<u32>,
}

/// Who holds a slot: its task, when the lease came from one, and the project it works in.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Holder {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub task_id: Option<String>,
    pub label: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Window {
    /// 0–100, whole.
    pub used_percentage: i64,
    pub resets_at: Millis,
}

/// `/asks/{askId}`.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Ask {
    pub kind: AskKind,
    pub mac_id: String,
    pub mac: String,
    pub session_id: String,
    pub account_id: String,
    pub alias: String,
    pub project: String,
    /// The task the ask belongs to: a worker's, or the task of the turn Otto asks in.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub task_id: Option<String>,
    pub title: String,
    pub text: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub options: Option<Vec<AskOption>>,
    /// A `question` ask's questions: Claude's `AskUserQuestion`, as its input has them.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub questions: Option<Vec<Question>>,
    pub created_at: Millis,
    pub expires_at: Millis,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub answer: Option<AskAnswer>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum AskKind {
    Permission,
    Choice,
    Text,
    Question,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct AskOption {
    pub id: String,
    pub label: String,
}

/// One of Claude's questions; the field names are `AskUserQuestion`'s, so its input reads straight into it.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Question {
    pub question: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub header: Option<String>,
    pub options: Vec<QuestionOption>,
    #[serde(default, skip_serializing_if = "std::ops::Not::not")]
    pub multi_select: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct QuestionOption {
    pub label: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub description: Option<String>,
}

/// `/asks/{askId}/answer`, written by the phone, or by this Mac's daemon for its desktop app.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AskAnswer {
    /// The paired phone that answered; none when the Mac's desktop app did, through its daemon (`mac_id`).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub device_id: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub mac_id: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub option_id: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub text: Option<String>,
    /// A `question` ask's answer: one per question, in their order.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub answers: Option<Vec<String>>,
    pub answered_at: Millis,
}

/// `/commands/{macId}/{commandId}`, written by the phone; `mac_id` is the path's, signed with the rest.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Command {
    pub mac_id: String,
    pub device_id: String,
    pub name: String,
    /// Typed per command once the daemon parses `name`; absent when empty, which the database drops.
    #[serde(default, skip_serializing_if = "Map::is_empty")]
    pub args: Map<String, Value>,
    pub issued_at: Millis,
    pub expires_at: Millis,
    pub signature: String,
}

/// `/audio/{macId}/{audioId}`: a recording the phone sends for `transcribe`, read once and deleted.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Audio {
    /// The phone that recorded it: the `transcribe` command's own.
    pub device_id: String,
    /// `audio/mp4` (AAC) or `audio/ogg` (Opus).
    pub mime: String,
    /// The file, base64.
    pub data: String,
    pub duration_ms: Millis,
    pub created_at: Millis,
}

/// `/uploads/{macId}/{uploadId}`: a photo (base64 in the node) or a file (in `chunks/NNN`, base64, 256 KiB of the file
/// each) the phone sends with a `tell` (`uploadIds`), read once and deleted. This is the node without its chunks.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Upload {
    pub device_id: String,
    /// The file's name as the phone knew it.
    pub name: String,
    /// A photo: `image/jpeg`, `image/png`, `image/webp` or `image/heic`; a file: anything.
    pub mime: String,
    /// A photo: the file, base64. A file has none — it is in its chunks.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub data: Option<String>,
    /// A file: its size in bytes, at most 20 MB.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub size: Option<u64>,
    /// A file: how many chunks it comes in — its size over 256 KiB, rounded up.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub chunk_count: Option<u64>,
    /// A file: the SHA-256 of all of it, lowercase hex.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub sha256: Option<String>,
    pub created_at: Millis,
}

/// `/results/{commandId}`.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CommandResult {
    pub state: ResultState,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub output: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub error: Option<String>,
    pub updated_at: Millis,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum ResultState {
    Running,
    Done,
    Failed,
    Rejected,
}

/// Who speaks in the chat with Otto.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum ChatRole {
    /// Otto.
    Assistant,
    /// The owner — from the phone, the terminal (`otto chat`) or another Mac (`otto send`).
    Owner,
    /// What the daemon told Otto: a worker finished, asked, failed.
    Event,
}

/// The fields of an `Assistant`, as `/assistant` itself repeats them for the apps that read no `/assistant/{macId}`.
pub const ASSISTANT_FIELDS: [&str; 14] = [
    "macId", "mac", "alias", "state", "sessionId", "model", "context", "effort", "tokens", "lastLine", "typing", "window",
    "local", "updatedAt",
];

/// `/assistant/{macId}`: that computer's assistant, written by its daemon. `/assistant`'s own fields repeat the one
/// written last, for one release.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Assistant {
    pub mac_id: String,
    pub mac: String,
    pub alias: String,
    pub state: AssistantState,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub session_id: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub model: Option<String>,
    /// How much of the context window the session uses, 0–100.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub context: Option<i64>,
    /// The effort the session started with.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub effort: Option<String>,
    /// Tokens the session has spent so far, counted as `/live`'s `tokens`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tokens: Option<i64>,
    /// What it does now, while `working`: a tool and its input, shortened.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub last_line: Option<String>,
    /// Otto writes an answer to the owner now — the app's typing dots: from the owner's message on, until an answer
    /// lands; again while that turn goes on after it; never once the turn ended. A turn on events, which may answer
    /// nothing (`-`), shows none.
    #[serde(default, skip_serializing_if = "std::ops::Not::not")]
    pub typing: bool,
    /// It runs in a window of its own (`"mode": "tui"`): its session's screen is watched and typed into as an agent's.
    #[serde(default, skip_serializing_if = "std::ops::Not::not")]
    pub window: bool,
    /// A local Otto (`otto assistant enable --local`): that computer's alone. Its node holds its state only — no
    /// session, tokens, line or typing — and it never writes `/assistant`'s own fields; no daemon sends it the owner's
    /// words or another computer's events, and the app does not chat with it.
    #[serde(default, skip_serializing_if = "std::ops::Not::not")]
    pub local: bool,
    pub updated_at: Millis,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum AssistantState {
    Starting,
    Idle,
    Working,
    /// On a permission the owner is asked for.
    Waiting,
    Stopped,
}

/// `/tasks/{taskId}`: a piece of work an Otto runs, overwritten by that assistant's daemon.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", from = "TaskWire")]
pub struct Task {
    /// The computer whose Otto keeps the task: what concerns it goes there. `None` from an older daemon.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub mac_id: Option<String>,
    pub title: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub project: Option<String>,
    pub state: TaskState,
    /// One line on where it stands, Otto's.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub summary: Option<String>,
    /// Otto's line on what it needs from the owner, while it waits on them.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub waiting_on: Option<String>,
    /// `{ sessionId: worker }`.
    #[serde(default, skip_serializing_if = "BTreeMap::is_empty")]
    pub workers: BTreeMap<String, TaskWorker>,
    /// The vault's task directory, for a task big enough to have one (`05 Workbench/tasks/<dir>`).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub workbench: Option<String>,
    /// The owner's profile the task belongs to, e.g. `work`: a tag every app shows, never a filter. `None` is
    /// `personal`, which is never stored.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub profile: Option<String>,
    pub created_at: Millis,
    pub updated_at: Millis,
}

/// A task as it is read: with the `work` flag daemons wrote before profiles, which reads as `profile: work`.
#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct TaskWire {
    #[serde(default)]
    mac_id: Option<String>,
    title: String,
    #[serde(default)]
    project: Option<String>,
    state: TaskState,
    #[serde(default)]
    summary: Option<String>,
    #[serde(default)]
    waiting_on: Option<String>,
    #[serde(default)]
    workers: BTreeMap<String, TaskWorker>,
    #[serde(default)]
    workbench: Option<String>,
    #[serde(default)]
    profile: Option<String>,
    #[serde(default)]
    work: bool,
    created_at: Millis,
    updated_at: Millis,
}

impl From<TaskWire> for Task {
    fn from(wire: TaskWire) -> Self {
        let profile = wire.profile.or_else(|| wire.work.then(|| "work".to_owned()));
        Self {
            mac_id: wire.mac_id,
            title: wire.title,
            project: wire.project,
            state: wire.state,
            summary: wire.summary,
            waiting_on: wire.waiting_on,
            workers: wire.workers,
            workbench: wire.workbench,
            profile: profile.filter(|profile| profile != PERSONAL),
            created_at: wire.created_at,
            updated_at: wire.updated_at,
        }
    }
}

/// The owner's default profile: never stored, never sent.
pub const PERSONAL: &str = "personal";

/// An owner's profile as written by an app or a tool: a slug of `[a-z0-9-]{1,24}`; `personal` and nothing are `None`.
pub fn profile_of(raw: Option<&str>) -> anyhow::Result<Option<String>> {
    let Some(raw) = raw.map(str::trim).filter(|raw| !raw.is_empty()) else { return Ok(None) };
    let slug = raw.to_ascii_lowercase();
    let valid = slug.len() <= 24 && slug.bytes().all(|byte| byte.is_ascii_lowercase() || byte.is_ascii_digit() || byte == b'-');
    anyhow::ensure!(valid, "a profile is a slug of a-z, 0-9 and `-`, up to 24 characters");
    Ok((slug != PERSONAL).then_some(slug))
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum TaskState {
    Queued,
    Running,
    /// Waits for the owner: a question, an approval.
    Waiting,
    Done,
    Failed,
}

/// A worker of a task: a Claude Code session, on some Mac.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TaskWorker {
    pub mac_id: String,
    pub alias: String,
    pub project: String,
    pub state: LiveState,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub last_line: Option<String>,
    /// The worker's turn runs and its report is not out yet — the app's typing dots in the task's thread. Workers on
    /// this Mac only: another Mac relays its workers' turn ends, not their starts.
    #[serde(default, skip_serializing_if = "std::ops::Not::not")]
    pub typing: bool,
}

/// `/relay/{macId}/{relayId}`: from one Mac's daemon to another's — written and deleted by daemons only.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Relay {
    pub kind: RelayKind,
    pub from_mac_id: String,
    pub from_mac: String,
    pub text: String,
    /// `tell`: the session it was sent from, which a report comes back to; `report`: the session it goes to.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub session_id: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub task_id: Option<String>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub attachments: Vec<Attachment>,
    /// `start`: the worker's folder, alias and, for a worktree of it, the branch.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub cwd: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub alias: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub worktree: Option<String>,
    /// `event`: the hook that fired, the worker's state after it and its project.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub event: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub state: Option<LiveState>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub project: Option<String>,
    /// `file`: the chat message's file, written to `/files` already.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub file: Option<ChatFile>,
    /// `start`: what the worker will hold (`light`, `normal`, `heavy`), and whether the owner asked for it.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub load: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub by: Option<String>,
    /// Its own id and its reader, both signed, so it is taken once and by that computer alone.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub id: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub to_mac_id: Option<String>,
    pub created_at: Millis,
    /// By the sender's `sign` key, over the rest; one without it is not taken.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub signature: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum RelayKind {
    /// To the assistant: the owner's words from another Mac (`otto send`).
    Tell,
    /// From the assistant to a Mac: a report, into `otto inbox` and the session it names.
    Report,
    /// From the assistant to a Mac: start a worker there (`text` is its first message).
    Start,
    /// From a Mac to the assistant's: a worker of a task reported (`text` is the detail).
    Event,
    /// From a Mac to the assistant's: a file handed to the owner there, for the chat (`text` is the message's).
    File,
    /// From one computer to another: an `agentStart` for it (`text` is the command's args, as JSON).
    Agent,
    /// From one computer to another: a command its desktop sent for it (`text` is a [`RelayedCommand`], as JSON).
    Command,
    /// The answer to a `command`, to the computer that sent it (`text` is a [`RelayedResult`], as JSON).
    Result,
}

/// The `text` of a `command` relay.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RelayedCommand {
    /// Made by the sender: the target runs it once, and the result names it.
    pub id: String,
    pub name: String,
    #[serde(default, skip_serializing_if = "Map::is_empty")]
    pub args: Map<String, Value>,
    /// Not started after this; at most 5 minutes after the relay's `createdAt`.
    pub expires_at: Millis,
}

/// The `text` of a `result` relay.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct RelayedResult {
    pub id: String,
    /// `done`, `failed` or `rejected`.
    pub state: ResultState,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub output: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub error: Option<String>,
}

/// `/screens/{macId}/{sessionId}`: an agent's pane, only while someone who reads Firebase watches it (`screenWatch`);
/// the desktop on its computer gets the same value over the socket alone.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct Screen {
    pub text: String,
    pub cols: u32,
    pub rows: u32,
    /// Where the pane's cursor is, when it shows one.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub cursor: Option<ScreenCursor>,
    /// How many lines further up than the pane itself this is, after `agentScroll`.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub back: Option<u32>,
    pub at: Millis,
}

/// A cell of the screen, from its top left.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct ScreenCursor {
    pub x: u32,
    pub y: u32,
}

/// `screenPast`'s output: the last lines a watched session's program wrote, its screen among them, as a frame's `text`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ScreenPast {
    pub text: String,
    pub cols: u32,
}

/// `/events/{macId}`: the latest thing done in the background, which the apps show as a line with its link.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct Event {
    pub kind: EventKind,
    pub text: String,
    /// `otto://agent/…` or `otto://otto` (Routes).
    pub route: String,
    pub at: Millis,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum EventKind {
    Ready,
}

/// A file sent with a relay: an APK goes through App Distribution, a small text file inline.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Attachment {
    pub name: String,
    pub kind: AttachmentKind,
    /// `file`: where the daemon stored it (`upload`), on the Mac that took it.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub path: Option<String>,
    /// `apk`: the release in App Distribution (`projects/…/apps/…/releases/…`).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub release: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub package_name: Option<String>,
    /// `text`: the file itself, at most 64 KB.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub data: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum AttachmentKind {
    Apk,
    Text,
    /// A file dropped into the app, stored by the daemon: the message carries its path.
    File,
}

/// The data of an FCM message; FCM takes only string values.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Push {
    pub kind: PushKind,
    pub id: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub session_id: Option<String>,
    /// An ask's `kind`: the phone draws buttons for it, or a reply field.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub ask_kind: Option<AskKind>,
    /// A `choice` ask's options, or a single question's, as JSON: the notification's buttons.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub options: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub title: Option<String>,
    /// The status at a glance (`Finished`, `Asks permission`), or the message itself when it has none.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub body: Option<String>,
    /// What the status is about — the agent's last words, the command asked — shown when the notification is opened
    /// out; the first thing cut to keep within FCM's size.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub detail: Option<String>,
    /// An ask's `expiresAt`, as a string like every FCM data value.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub expires_at: Option<String>,
    /// The Mac an `inbox` or `ask` push comes from (apps before profiles silenced the Macs that are not Otto's own).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub mac_id: Option<String>,
    /// An `inbox` push's message `kind`: `otto` goes on the phone's channel for Otto's chat.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub inbox_kind: Option<InboxKind>,
    /// An `otto` message's task: the phone groups its notifications per task.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub task_id: Option<String>,
    /// An `inbox` `otto` message of the main chat: its profile when it is not `personal`; a tap opens that chat.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub profile: Option<String>,
    /// Where a tap lands: `otto://agent/{macId}/{sessionId}?at=…` or `otto://otto?at=…`; without it, as before.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub route: Option<String>,
    /// `"true"`: no sound — an agent done, or Otto ready in the background.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub quiet: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum PushKind {
    Inbox,
    Ask,
    /// The ask was answered elsewhere, or expired: the phone removes its notification.
    AskClosed,
    Result,
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde::de::DeserializeOwned;
    use std::fs;
    use std::path::{Path, PathBuf};

    #[test]
    fn a_thread_only_line_says_so_on_the_wire_and_a_plain_one_does_not() {
        let line = |quiet: bool| InboxMessage {
            kind: InboxKind::Otto,
            mac_id: "m".into(),
            mac: "Mac".into(),
            session_id: String::new(),
            account_id: String::new(),
            alias: String::new(),
            project: "Otto".into(),
            title: "Otto".into(),
            text: "Worker 78b3fda6 finished its turn: working".into(),
            status: None,
            voice_text: None,
            failure: None,
            message_id: Some("1".into()),
            role: Some(ChatRole::Event),
            task_id: Some("t1".into()),
            about_task_id: Some("t1".into()),
            file: None,
            reply_to: None,
            profile: None,
            say: None,
            quiet,
            created_at: 1,
        };
        assert_eq!(serde_json::to_value(line(true)).unwrap()["quiet"], true);
        assert!(serde_json::to_value(line(false)).unwrap().get("quiet").is_none());
        let old: InboxMessage = serde_json::from_value(serde_json::to_value(line(false)).unwrap()).unwrap();
        assert!(!old.quiet);
    }

    #[test]
    fn the_relayed_command_and_result_fixtures_read() {
        let text = |name: &str| {
            let json = fs::read_to_string(fixtures().join(format!("relay/{name}.json"))).unwrap();
            serde_json::from_str::<Relay>(&json).unwrap().text
        };
        let command: RelayedCommand = serde_json::from_str(&text("command")).unwrap();
        assert_eq!(serde_json::to_value(&command).unwrap(), serde_json::from_str::<Value>(&text("command")).unwrap());
        let result: RelayedResult = serde_json::from_str(&text("result")).unwrap();
        assert_eq!(serde_json::to_value(&result).unwrap(), serde_json::from_str::<Value>(&text("result")).unwrap());
    }

    /// The contract both sides are tested against: `docs/protocol/fixtures`.
    fn fixtures() -> PathBuf {
        Path::new(env!("CARGO_MANIFEST_DIR")).join("../docs/protocol/fixtures")
    }

    /// `live/waiting.json` is an older daemon's: its `waiting` reads as `asks`, and is never written back.
    fn live(file: &Path) -> Result<(), String> {
        if file.file_name().is_none_or(|name| name != "waiting.json") {
            return round_trip::<LiveSession>(file);
        }
        let text = fs::read_to_string(file).map_err(|e| e.to_string())?;
        let session: LiveSession = serde_json::from_str(&text).map_err(|e| e.to_string())?;
        let written = serde_json::to_value(&session).map_err(|e| e.to_string())?;
        if session.state == LiveState::Asks && written["state"] == "asks" { Ok(()) } else { Err(format!("read as {:?}", session.state)) }
    }

    /// Decodes the file into `T`, encodes it again and compares: a field `T` lacks, renames or drops fails.
    fn round_trip<T: Serialize + DeserializeOwned>(file: &Path) -> Result<(), String> {
        let text = fs::read_to_string(file).map_err(|e| e.to_string())?;
        let expected: Value = serde_json::from_str(&text).map_err(|e| e.to_string())?;
        let decoded: T = serde_json::from_value(expected.clone()).map_err(|e| e.to_string())?;
        let actual = serde_json::to_value(decoded).map_err(|e| e.to_string())?;
        if actual == expected { Ok(()) } else { Err(format!("encoded back as {actual}")) }
    }

    #[test]
    fn a_reply_keeps_its_quote_on_one_line_and_short() {
        let reply = ReplyTo::new(" m1 ", "  two\n\nlines\tof  text ", "otto", Some(" ")).unwrap();
        assert_eq!(reply, ReplyTo { message_id: "m1".into(), text: "two lines of text".into(), author: "otto".into(), task_id: None });
        let long = "word ".repeat(100);
        let cut = ReplyTo::new("m2", &long, "", Some("t1")).unwrap();
        assert_eq!(cut.text.chars().count(), ReplyTo::MAX_TEXT);
        assert!(cut.text.ends_with("word…"), "{}", cut.text);
        assert_eq!(cut.author, "message");
        assert_eq!(cut.task_id.as_deref(), Some("t1"));
        let exact = "a".repeat(ReplyTo::MAX_TEXT);
        assert_eq!(ReplyTo::new("m3", &exact, "owner", None).unwrap().text, exact);
        assert_eq!(ReplyTo::new("  ", "text", "otto", None), None);
    }

    #[test]
    fn every_fixture_round_trips() {
        let fixtures = fixtures();
        let mut failures = Vec::new();
        let mut count = 0;
        let mut directories: Vec<_> = fs::read_dir(&fixtures).unwrap().map(|e| e.unwrap().path()).collect();
        directories.sort();
        for directory in directories.into_iter().filter(|p| p.is_dir()) {
            let node = directory.file_name().unwrap().to_string_lossy().into_owned();
            let check: fn(&Path) -> Result<(), String> = match node.as_str() {
                "macs" => round_trip::<Mac>,
                "pairing" => round_trip::<Pairing>,
                "pairing-claim" => round_trip::<PairingClaim>,
                "devices" => round_trip::<Device>,
                "inbox" => round_trip::<InboxMessage>,
                "live" => live,
                "limits" => round_trip::<Limits>,
                "resources" => round_trip::<Resources>,
                "load" => round_trip::<Load>,
                "asks" => round_trip::<Ask>,
                "ask-answer" => round_trip::<AskAnswer>,
                "commands" => round_trip::<Command>,
                "audio" => round_trip::<Audio>,
                "results" => round_trip::<CommandResult>,
                "push" => round_trip::<Push>,
                "assistant" => round_trip::<Assistant>,
                "tasks" => round_trip::<Task>,
                "relay" => round_trip::<Relay>,
                "files" => round_trip::<OutgoingFile>,
                "events" => round_trip::<Event>,
                "screens" => round_trip::<Screen>,
                "archive" => round_trip::<ArchiveEntry>,
                "agreements" => round_trip::<Agreement>,
                "invitations" => round_trip::<Invitation>,
                "people" => round_trip::<Person>,
                "guest-requests" => round_trip::<GuestRequest>,
                "requests" => round_trip::<AskedWork>,
                "guest-answers" => round_trip::<GuestAnswer>,
                _ => {
                    failures.push(format!("{node}/: no type for this node"));
                    continue;
                }
            };
            for file in fs::read_dir(&directory).unwrap().map(|e| e.unwrap().path()) {
                count += 1;
                if let Err(error) = check(&file) {
                    failures.push(format!("{node}/{}: {error}", file.file_name().unwrap().to_string_lossy()));
                }
            }
        }
        assert!(count > 0, "no fixtures in {}", fixtures.display());
        assert!(failures.is_empty(), "fixtures that do not round-trip:\n{}", failures.join("\n"));
    }

    #[test]
    fn a_mac_with_no_aliases_has_no_field_for_them() {
        let mac: Mac = serde_json::from_str(r#"{"name":"New Mac","startedAt":1,"lastSeenAt":2}"#).unwrap();
        assert!(mac.aliases.is_empty());
    }

    #[test]
    fn a_task_of_the_legacy_work_flag_reads_as_the_work_profile() {
        let legacy = r#"{"title":"Release","state":"running","work":true,"createdAt":1,"updatedAt":2}"#;
        let task: Task = serde_json::from_str(legacy).unwrap();
        assert_eq!(task.profile.as_deref(), Some("work"));
        let written = serde_json::to_value(&task).unwrap();
        assert_eq!(written["profile"], "work");
        assert!(written.get("work").is_none(), "{written}");
        // A profile wins over the flag, `personal` is never kept, and a task with neither has none.
        let both: Task = serde_json::from_str(r#"{"title":"x","state":"queued","work":true,"profile":"side","createdAt":1,"updatedAt":2}"#).unwrap();
        assert_eq!(both.profile.as_deref(), Some("side"));
        let personal: Task = serde_json::from_str(r#"{"title":"x","state":"queued","profile":"personal","createdAt":1,"updatedAt":2}"#).unwrap();
        assert_eq!(personal.profile, None);
        let plain: Task = serde_json::from_str(r#"{"title":"x","state":"queued","work":false,"createdAt":1,"updatedAt":2}"#).unwrap();
        assert!(serde_json::to_string(&plain).unwrap().find("profile").is_none());
    }

    #[test]
    fn a_profile_is_a_slug_and_personal_is_none() {
        assert_eq!(profile_of(None).unwrap(), None);
        assert_eq!(profile_of(Some(" ")).unwrap(), None);
        assert_eq!(profile_of(Some("personal")).unwrap(), None);
        assert_eq!(profile_of(Some("Work")).unwrap().as_deref(), Some("work"));
        assert_eq!(profile_of(Some("side-2")).unwrap().as_deref(), Some("side-2"));
        assert!(profile_of(Some("a b")).is_err());
        assert!(profile_of(Some(&"x".repeat(25))).is_err());
    }
}
