//! The daemon's local socket: one JSON request per connection, then the daemon's replies, one JSON per line,
//! until it closes the connection. Every other `otto` command is a client of it.

use crate::protocol::{Device, Mac};
use crate::tmux::Pane;
use anyhow::{Context, Result};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use tokio::io::{AsyncBufReadExt, AsyncRead, AsyncWrite, AsyncWriteExt, BufReader};
use tokio::net::UnixStream;

/// The most a line the daemon reads may hold. The largest request is an `upload`: a 32 MB file as base64, about
/// 45 MB.
const LINE_MOST: usize = 64 << 20;
/// The most the link's first line may hold, read from whoever connected: the token is 43 characters.
const TOKEN_LINE_MOST: usize = 4096;

/// A connection's two ends: the Unix socket's, or the loopback TCP link's (`daemon/link.rs`).
pub type Writer = Box<dyn AsyncWrite + Send + Unpin>;

/// A connection read line by line, none longer than `most` bytes: a longer one is an error, and the connection is of
/// no further use.
pub struct Reader {
    stream: BufReader<Box<dyn AsyncRead + Send + Unpin>>,
    /// The line read so far: kept across a read that was dropped.
    held: Vec<u8>,
    most: usize,
}

impl Reader {
    /// The next line without its end; `None` once the other side closed.
    pub async fn next_line(&mut self) -> std::io::Result<Option<String>> {
        self.line_within(self.most).await
    }

    async fn line_within(&mut self, most: usize) -> std::io::Result<Option<String>> {
        use std::io::{Error, ErrorKind};
        loop {
            let read = self.stream.fill_buf().await?;
            if read.is_empty() && self.held.is_empty() {
                return Ok(None);
            }
            let end = read.iter().position(|byte| *byte == b'\n');
            let part = end.unwrap_or(read.len());
            if self.held.len().saturating_add(part) > most {
                self.held = Vec::new();
                return Err(Error::new(ErrorKind::InvalidData, format!("a line of more than {most} bytes")));
            }
            let is_last = end.is_some() || read.is_empty();
            self.held.extend_from_slice(&read[..part]);
            self.stream.consume(part + usize::from(end.is_some()));
            if is_last {
                let mut line = std::mem::take(&mut self.held);
                if line.last() == Some(&b'\r') {
                    line.pop();
                }
                return String::from_utf8(line).map(Some).map_err(|error| Error::new(ErrorKind::InvalidData, error));
            }
        }
    }
}

fn halves<S: AsyncRead + AsyncWrite + Send + Unpin + 'static>(stream: S, most: usize) -> (Reader, Writer) {
    let (reader, writer) = tokio::io::split(stream);
    let reader: Box<dyn AsyncRead + Send + Unpin> = Box::new(reader);
    (Reader { stream: BufReader::new(reader), held: Vec::new(), most }, Box::new(writer))
}

#[derive(Debug, Serialize, Deserialize)]
#[serde(tag = "op", rename_all = "camelCase", rename_all_fields = "camelCase")]
pub enum Request {
    /// Opens a pairing and answers when a phone claimed it, or it expired.
    Pair { new_owner: bool },
    Devices,
    /// This computer's current name, answered with `Done`.
    Name,
    /// The owner's new name for this computer: `device.json` and `/macs` at once; answered with `Done` (the name kept).
    Rename { name: String },
    Unpair { device_id: String },
    Macs,
    RemoveMac { mac_id: String },
    /// `otto seal show` / `rotate`: this Mac's keys.
    Seal { action: String },
    /// `otto trust`: the other computers and whether each is trusted; with a `kid`, trusts the one whose keys have it.
    Trust { kid: String },
    /// An inbox message to every paired device, with a push.
    Notify {
        session_id: String,
        #[serde(default)]
        account_id: String,
        alias: String,
        project: String,
        title: String,
        text: String,
    },
    /// A session's note from `otto mcp`: the tool call's id names the session once its `PreToolUse` hook reported
    /// it; else the server's `CLAUDE_CODE_SESSION_ID`, alias, account, folder and project.
    Note {
        #[serde(default)]
        tool_use_id: Option<String>,
        session_id: String,
        alias: String,
        #[serde(default)]
        account_id: String,
        cwd: String,
        #[serde(default)]
        project: String,
        #[serde(default)]
        title: Option<String>,
        text: String,
    },
    /// A Claude Code hook: its event, the alias it fired in, that alias's account, the session's project as the
    /// client named it (`project.rs`), the hook's JSON input, whether someone attends the session
    /// (`CLAUDE_CODE_SESSION_ATTENDED`; not under `claude -p`) and the tmux pane it runs in.
    Hook {
        event: String,
        alias: String,
        #[serde(default)]
        account_id: String,
        #[serde(default)]
        project: String,
        input: Value,
        #[serde(default)]
        attended: bool,
        #[serde(default)]
        tmux: Option<Pane>,
        /// `OTTO_TASK`: the task the session works for, when Otto started it.
        #[serde(default)]
        task: Option<String>,
        /// `OTTO_ROLE`: `assistant` for Otto's own session, whose hooks the daemon leaves alone.
        #[serde(default)]
        role: Option<String>,
        #[serde(default)]
        about: crate::daemon::About,
    },
    /// `otto assistant host`, in a tmux window: it runs Claude Code for the assistant. Under `stream` it carries the
    /// session's stdin and stdout over this connection, as raw lines after the daemon's `HostStart`; under `tui`
    /// (`assistant::window`) Claude Code runs on the window's own terminal and the connection is a control line —
    /// `running` when the host comes back to a new daemon with Claude Code still running in `tmux`, its pane.
    AssistantHost {
        #[serde(default)]
        running: bool,
        #[serde(default)]
        tmux: Option<Pane>,
    },
    /// The owner's words to Otto: from `otto chat` (`terminal`), `otto send` (a Mac's name) or the phone's command.
    Tell {
        text: String,
        #[serde(default)]
        task_id: Option<String>,
        source: String,
        /// The session `otto send` ran in, which a report comes back to.
        #[serde(default)]
        session_id: Option<String>,
        #[serde(default)]
        attachments: Vec<crate::protocol::Attachment>,
        /// The message of the chat it answers (the desktop app's reply).
        #[serde(default, skip_serializing_if = "Option::is_none")]
        reply_to: Option<crate::protocol::ReplyTo>,
        /// The profile's chat the words are written in (`work`); none, personal. Ignored with a `task_id`.
        #[serde(default, skip_serializing_if = "Option::is_none")]
        profile: Option<String>,
    },
    /// `otto chat`: the last messages and every new one, as `Chat` replies, until the client goes; with `live`, first
    /// the session's state and then everything that happens between messages, as `Live` replies.
    Chat {
        #[serde(default)]
        live: bool,
    },
    /// `otto chat`'s answer to a permission Otto waits on: the ask's id, and whether it is allowed.
    Permission { id: String, allow: bool },
    /// A tool of `otto mcp --assistant`, by name, with its JSON arguments; answered with `Done`, its JSON as text.
    Tool { name: String, args: Value },
    /// `otto assistant <action>`: `status`, `rotate`, `interrupt`, `start`, `stop`.
    Assistant { action: String },
    /// `otto lease`, `otto release`, `otto port`, `otto queue`: the machine's shared things.
    Lease {
        action: String,
        kind: String,
        #[serde(default)]
        holder: String,
        #[serde(default)]
        id: Option<String>,
        /// The task (`OTTO_TASK`) and the folder of whoever asks, and the project the client named from it.
        #[serde(default, skip_serializing_if = "Option::is_none")]
        task: Option<String>,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        cwd: Option<String>,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        project: Option<String>,
    },
    /// What this Mac lends and who holds it: answered with `Resources`.
    Resources,
    /// `otto dashboard`'s tabs: the tmux pane each live session runs in, answered with `Panes`. Local only — the phone
    /// never sees panes.
    Panes,
    /// `otto doctor`: the daemon's health checks — the phone on USB and adb — answered with `Done`.
    Doctor,
    /// The desktop app's feed: each node the phone reads (`macs`, `assistant`, `tasks`, `asks`, `live`,
    /// `limits`, `resources`) as a `{"reply":"node","node":…,"value":…}` line from the daemon's local store, then
    /// again at each change.
    Watch,
    /// The desktop app's link (`protocol/local.md`): `hello`, a `snapshot` (or the changes after `since`), then a
    /// `change` for each change and a `ping` every 5 s, until the client goes. `topics`: all when absent.
    Subscribe {
        #[serde(default)]
        topics: Option<Vec<String>>,
        #[serde(default)]
        since: Option<crate::daemon::Since>,
    },
    /// The desktop app's answer to an ask (`optionId`, `text` or `answers`), written with this Mac's `macId`.
    Answer { ask_id: String, answer: Value },
    /// A session command the phone's `/commands` also runs (`continue`, `send`, `interrupt`, `peek`, …), by the
    /// local user: no device, no signature. Answered with `Done`, its output or a line saying what happened.
    Command {
        name: String,
        #[serde(default)]
        args: serde_json::Map<String, Value>,
    },
    /// A `tab_*` tool of `otto mcp`: what the calling session asks of a tab. The call's id names the session, as `Note`'s,
    /// else `session_id` does; `role` as `Hook`'s. Answered with `Done`, what was done in words.
    Tabs {
        #[serde(default)]
        tool_use_id: Option<String>,
        session_id: String,
        #[serde(default)]
        role: Option<String>,
        call: TabCall,
    },
    /// The desktop app's window, open as long as this connection: each order for its tabs comes as a `Tab` reply.
    Window,
    /// The window's answer to the `Tab` order `id`; `problem`: why it was not done.
    TabDone {
        id: u64,
        #[serde(default)]
        problem: Option<String>,
    },
    /// `otto status <status> [--about …]`: a session's agent says how it stands; answered with `Done`, the status kept.
    Say {
        session_id: String,
        status: crate::protocol::AgentStatus,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        about: Option<String>,
    },
    /// `otto secret run`: secrets' values for the client's child process — never printed, never the model's.
    Secret {
        action: String,
        #[serde(default)]
        names: Vec<String>,
        #[serde(default)]
        command: String,
        #[serde(default)]
        holder: String,
    },
    /// `otto attach`, the MCP tool `attach_file`: a file handed to the owner, its bytes as base64, read and checked by
    /// the client (`daemon/outgoing.rs`) — kept in Otto's cache, written to `/files` and put in the chat. Answered with
    /// `Done`, a line on where it went. Never logged: it holds the file.
    Attach {
        name: String,
        data: String,
        #[serde(default)]
        title: Option<String>,
        #[serde(default)]
        task_id: Option<String>,
        /// Where the client read it, for the check of the folders secrets are in.
        #[serde(default)]
        source: Option<String>,
        /// The sending session's project.
        #[serde(default)]
        project: String,
        /// `OTTO_ROLE`: `assistant` when Otto hands it.
        #[serde(default)]
        role: Option<String>,
        /// The session that hands it: one at another person's request hands it to them.
        #[serde(default)]
        session_id: String,
    },
    /// `otto join`: another person's invitation, taken as `name` (this computer's when empty). Answered with `Done`
    /// twice: the number to compare, then that this computer is in.
    Join {
        link: String,
        #[serde(default)]
        name: String,
    },
    /// The computers of others that take requests from this one, or forgets one; answered with `Done`.
    Hosts {
        #[serde(default)]
        forget: Option<String>,
    },
    /// Asks another person's computer for work (the only one when `computer` is empty); answered with `Asked`.
    AskComputer {
        #[serde(default)]
        computer: String,
        command: String,
        words: String,
        #[serde(default)]
        params: std::collections::BTreeMap<String, String>,
    },
    /// Waits for what became of an `AskComputer`, however long; answered with `Done`.
    ComputerAnswer { id: String },
    /// A file dropped into the app, its bytes as base64: stored under `~/.cache/otto-work/attachments/<date>/`,
    /// answered with `Uploaded`. A `Tell` carries the attachment it answers.
    Upload { name: String, data: String },
    /// What a session's statusline got from Claude Code, under an alias and its account, in a tmux pane.
    Status {
        alias: String,
        #[serde(default)]
        account_id: String,
        #[serde(default)]
        project: String,
        input: Value,
        #[serde(default)]
        tmux: Option<Pane>,
        #[serde(default)]
        about: crate::daemon::About,
        /// `OTTO_ROLE`: `assistant` for Otto's own session, whose status line is Otto's, not an agent's.
        #[serde(default)]
        role: Option<String>,
    },
}

/// What a `tab_*` tool asks; `agent`: an id or a title, the caller's own when absent.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "do", rename_all = "camelCase")]
pub enum TabCall {
    List,
    /// An empty `name` gives its own title back.
    Rename { agent: Option<String>, name: String },
    Focus { agent: Option<String> },
    /// The tab alone, or with `end` the agent.
    Close { agent: Option<String>, end: bool },
}

/// What a window does with a tab.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum TabAction {
    Focus,
    Close,
}

#[derive(Debug, Serialize, Deserialize)]
#[serde(tag = "reply", rename_all = "camelCase", rename_all_fields = "camelCase")]
pub enum Reply {
    /// `kid`: the Mac's keys' id, which the QR carries; none when the daemon has no keys.
    PairingOpen {
        /// The code in the QR's `url`.
        #[serde(default)]
        code: String,
        url: String,
        expires_at: i64,
        #[serde(default)]
        kid: Option<String>,
    },
    Paired { device: String, owner_changed: bool },
    Rejected { reason: String },
    Expired,
    Devices { devices: Vec<DeviceEntry> },
    Macs { macs: Vec<MacEntry> },
    /// `queued`: for `Answer` only — whether the Firebase write waits for the network.
    Done {
        message: String,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        queued: Option<bool>,
    },
    /// What `otto hook` prints for Claude Code; nothing lets the session go on as without the hook.
    Hook { output: Option<Value> },
    Error { message: String },
    /// To `otto assistant host`: what to run; raw lines follow both ways — or, with `window`, Claude Code runs on the
    /// window's terminal and control lines follow (`assistant::window`).
    HostStart {
        program: String,
        args: Vec<String>,
        env: Vec<(String, String)>,
        cwd: String,
        #[serde(default, skip_serializing_if = "std::ops::Not::not")]
        window: bool,
    },
    /// To `otto chat`: one message of the chat, with the title of the task whose thread it is in.
    Chat {
        entry: Box<crate::daemon::ChatEntry>,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        task: Option<String>,
    },
    /// To `otto chat` with `live`: what happens between messages.
    Live { live: crate::daemon::Live },
    /// To `otto seal`: this Mac's public keys, or why it has none.
    Keys {
        #[serde(default)]
        keys: Option<crate::protocol::MacKeys>,
        #[serde(default)]
        reason: Option<String>,
    },
    /// To the desktop app's window (`Window`): do this with the tab, and say so with `TabDone`.
    Tab { id: u64, action: TabAction, mac_id: String, session_id: String },
    /// To the desktop app: the `/resources/{macId}` node as it stands now.
    Resources { resources: crate::protocol::Resources },
    /// To `Panes`: every live session that runs in a tmux pane.
    Panes { panes: Vec<SessionPane> },
    /// To the desktop app's `Watch`: a node of the database as the daemon's local store has it, whole; null when it
    /// has nothing.
    Node { node: String, value: Value },
    /// To `Subscribe`, first: the link's version, this daemon's run (new at each start), its computer.
    Hello { link: u32, run: String, mac_id: String, name: String },
    /// To `Subscribe`: the whole truth for the topics asked, at `rev`.
    Snapshot { rev: u64, items: Vec<crate::daemon::Item> },
    /// To `Subscribe`: one change; `value` is null when the item is gone.
    Change {
        rev: u64,
        topic: String,
        mac_id: Option<String>,
        key: String,
        value: Value,
        src: crate::daemon::Src,
        at: i64,
    },
    /// To `Subscribe`, every 5 s: the daemon is there, and this is its `rev`.
    Ping { rev: u64 },
    /// To `otto secret run`: the secrets, as environment variables for the child only.
    Secrets { env: Vec<(String, String)> },
    /// To `Upload`: where the file is now, and the attachment a `Tell` carries for it.
    Uploaded { path: String, attachment: crate::protocol::Attachment },
    /// To `AskComputer`: the request's id, which `ComputerAnswer` waits on, and the computer it went to.
    Asked { id: String, computer: String },
}

/// A live session and the tmux pane it runs in.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SessionPane {
    pub session_id: String,
    /// The tmux server's socket.
    pub socket: String,
    /// `%12`.
    pub pane: String,
}

#[derive(Debug, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DeviceEntry {
    pub id: String,
    pub device: Device,
}

#[derive(Debug, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct MacEntry {
    pub id: String,
    pub mac: Mac,
    /// The Mac whose daemon answered.
    pub this: bool,
}

/// The daemon's end of a connection.
pub struct Connection {
    lines: Reader,
    writer: Writer,
}

impl Connection {
    pub fn new<S: AsyncRead + AsyncWrite + Send + Unpin + 'static>(stream: S) -> Self {
        let (lines, writer) = halves(stream, LINE_MOST);
        Self { lines, writer }
    }

    pub async fn request(&mut self) -> Result<Request> {
        let line = self.lines.next_line().await?.context("the connection closed before a request")?;
        Ok(serde_json::from_str(&line)?)
    }

    /// The loopback link's first line, `{"token": …}`: whether it carries `token`. A wrong or missing one is answered with
    /// `Rejected` and the connection ends; the token is compared in constant time and never logged.
    pub async fn authenticate(&mut self, token: &str) -> bool {
        let line = tokio::time::timeout(std::time::Duration::from_secs(5), self.lines.line_within(TOKEN_LINE_MOST)).await;
        let given = line
            .ok()
            .and_then(Result::ok)
            .flatten()
            .and_then(|line| serde_json::from_str::<Value>(&line).ok())
            .and_then(|first| first.get("token").and_then(Value::as_str).map(str::to_owned))
            .unwrap_or_default();
        let accepted = same(given.as_bytes(), token.as_bytes());
        if !accepted {
            let _ = self.reply(&Reply::Rejected { reason: "the link's token is wrong".to_owned() }).await;
        }
        accepted
    }

    /// Resolves when the client goes away: a hook Claude Code stopped (Esc) or that timed out.
    pub async fn closed(&mut self) {
        while let Ok(Some(_)) = self.lines.next_line().await {}
    }

    /// The connection's halves, for a client that streams both ways (`otto assistant host`).
    pub fn split(self) -> (Reader, Writer) {
        (self.lines, self.writer)
    }

    pub async fn reply(&mut self, reply: &Reply) -> Result<()> {
        let mut line = serde_json::to_vec(reply)?;
        line.push(b'\n');
        self.writer.write_all(&line).await?;
        Ok(())
    }
}

/// Equal bytes, in a time that does not tell how many of them matched.
fn same(a: &[u8], b: &[u8]) -> bool {
    let mut difference = a.len() ^ b.len();
    for (index, byte) in b.iter().enumerate() {
        difference |= usize::from(a.get(index).copied().unwrap_or(0) ^ byte);
    }
    difference == 0
}

/// A client's call: sends `request`, then yields the daemon's replies.
pub struct Call {
    lines: Reader,
    _writer: Writer,
}

impl Call {
    pub async fn start(request: &Request) -> Result<Self> {
        let is_slot = matches!(request, Request::Lease { kind, id, .. } if kind == "build" || id.as_deref() == Some("build"));
        let path = if is_slot { crate::paths::slot_socket() } else { crate::paths::socket() };
        let stream = UnixStream::connect(&path).await.with_context(|| {
            format!("the daemon is not running (no socket at {}); start it with `otto daemon`", path.display())
        })?;
        Self::over(stream, None, request).await
    }

    /// The same over the loopback link at `address`, with its `token` (the Windows app's way into WSL2's daemon).
    /// Only the link's tests call it: the app has its own client.
    #[cfg(test)]
    pub async fn start_link(address: std::net::SocketAddr, token: &str, request: &Request) -> Result<Self> {
        let stream = tokio::net::TcpStream::connect(address)
            .await
            .with_context(|| format!("the daemon's link at {address} does not answer"))?;
        Self::over(stream, Some(token), request).await
    }

    async fn over<S: AsyncRead + AsyncWrite + Send + Unpin + 'static>(stream: S, token: Option<&str>, request: &Request) -> Result<Self> {
        // The daemon's replies are this user's own: no limit.
        let (lines, mut writer) = halves(stream, usize::MAX);
        let mut bytes = Vec::new();
        if let Some(token) = token {
            bytes.extend(serde_json::to_vec(&serde_json::json!({ "token": token }))?);
            bytes.push(b'\n');
        }
        bytes.extend(serde_json::to_vec(request)?);
        bytes.push(b'\n');
        writer.write_all(&bytes).await?;
        Ok(Self { lines, _writer: writer })
    }

    /// The connection's halves, for the host that streams raw lines both ways.
    pub fn split(self) -> (Reader, Writer) {
        (self.lines, self._writer)
    }

    pub async fn next(&mut self) -> Result<Option<Reply>> {
        match self.lines.next_line().await? {
            Some(line) => Ok(Some(serde_json::from_str(&line)?)),
            None => Ok(None),
        }
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn a_command_request_is_tagged_by_op_with_its_args() {
        let request: Request =
            serde_json::from_value(json!({ "op": "command", "name": "continue", "args": { "sessionId": "s1" } })).unwrap();
        let Request::Command { name, args } = &request else { panic!("{request:?}") };
        assert_eq!(name, "continue");
        assert_eq!(args["sessionId"], "s1");
        assert_eq!(serde_json::to_value(&request).unwrap(), json!({ "op": "command", "name": "continue", "args": { "sessionId": "s1" } }));
    }

    #[tokio::test]
    async fn a_line_over_the_limit_is_refused_and_the_largest_upload_fits() {
        let read = |bytes: Vec<u8>, most: usize| {
            let (mut client, daemon) = tokio::io::duplex(8);
            tokio::spawn(async move { client.write_all(&bytes).await });
            halves(daemon, most).0
        };
        let mut lines = read(b"one\r\ntwo\nlast".to_vec(), 4);
        for line in ["one", "two", "last"] {
            assert_eq!(lines.next_line().await.unwrap().as_deref(), Some(line));
        }
        assert_eq!(lines.next_line().await.unwrap(), None);
        assert!(read(b"fiver\n".to_vec(), 4).next_line().await.is_err());
        // No end of line in sight: refused as soon as it is too long.
        assert!(read(vec![b'x'; 100], 16).next_line().await.is_err());
        const { assert!(crate::daemon::upload::MAX_BYTES / 3 * 4 + 4096 < LINE_MOST) };
        let (mut client, daemon) = tokio::io::duplex(1 << 16);
        tokio::spawn(async move { client.write_all(&vec![b'x'; TOKEN_LINE_MOST + 1]).await.map(|()| client) });
        assert!(!Connection::new(daemon).authenticate("token").await);
    }

    #[test]
    fn panes_are_asked_by_op_and_answered_with_each_session_s_pane() {
        assert_eq!(serde_json::to_value(Request::Panes).unwrap(), json!({ "op": "panes" }));
        let pane = SessionPane { session_id: "s1".into(), socket: "/tmp/tmux-501/default".into(), pane: "%9".into() };
        let reply = serde_json::to_value(Reply::Panes { panes: vec![pane.clone()] }).unwrap();
        assert_eq!(reply, json!({ "reply": "panes", "panes": [{ "sessionId": "s1", "socket": "/tmp/tmux-501/default", "pane": "%9" }] }));
        let Reply::Panes { panes } = serde_json::from_value(reply).unwrap() else { panic!() };
        assert_eq!(panes, vec![pane]);
    }

    #[test]
    fn a_command_request_may_leave_its_args_out() {
        let request: Request = serde_json::from_value(json!({ "op": "command", "name": "macStatus" })).unwrap();
        assert!(matches!(request, Request::Command { name, args } if name == "macStatus" && args.is_empty()));
    }
}
