//! Asks (`docs/protocol` → `/asks`): a hook waits here for the phone, while the terminal shows the same prompt
//! or takes a message. Whichever answers first decides.

use super::glance::{self, Glance};
use super::route::{self, Landing};
use super::{Daemon, body, mac, transcript};
use crate::firebase::{Unregistered, Urgency};
use crate::log::{log, now_ms};
use crate::protocol::{Ask, AskAnswer, AskKind, AskOption, Device, Push, PushKind, Question};
use anyhow::Result;
use serde_json::{Map, Value, json};
use std::collections::{BTreeMap, HashMap};
use std::path::PathBuf;
use std::sync::Arc;
use std::sync::atomic::{AtomicBool, Ordering};
use std::time::Duration;
use tokio::sync::{Mutex, oneshot};

/// How long a permission ask waits; `otto hook` and the hook's own timeout wait longer (`client.rs`, `install.rs`).
pub const LIFETIME: Duration = Duration::from_secs(10 * 60);
/// How long Claude's question waits for the phone, through the same hook: as long as a stopped session's reply.
pub const QUESTION_LIFETIME: Duration = Duration::from_secs(30 * 60);
/// Claude Code's tool for asking the user; its `PermissionRequest` shows the questions' form at the terminal.
pub(super) const QUESTION_TOOL: &str = "AskUserQuestion";
/// Its input is the plan, in markdown.
const PLAN_TOOL: &str = "ExitPlanMode";
pub(super) const ALLOW: &str = "allow";
pub(super) const DENY: &str = "deny";
pub(super) const TEXT_LENGTH: usize = 1000;
/// The waits before each further try at deleting an ask.
/// How long `close_ask` waits for Firebase to take the desktop's answer before it lets the hook go on.
const DESK_WRITE: Duration = Duration::from_secs(3);
const DELETE_RETRIES: [Duration; 4] =
    [Duration::from_secs(5), Duration::from_secs(30), Duration::from_secs(2 * 60), Duration::from_secs(10 * 60)];

/// The session a hook fired in, as its asks and inbox messages name it.
#[derive(Clone)]
pub(super) struct Session {
    pub id: String,
    pub account_id: String,
    pub alias: String,
    pub project: String,
    /// What its hook or statusline says of where it works and who started it.
    pub about: super::About,
}

/// The sessions with an ask open, so their `permission_prompt` notification sends nothing.
#[derive(Default)]
pub struct OpenAsks {
    sessions: Mutex<HashMap<String, usize>>,
}

impl OpenAsks {
    pub async fn has(&self, session_id: &str) -> bool {
        self.sessions.lock().await.contains_key(session_id)
    }

    async fn open(&self, session_id: &str) {
        *self.sessions.lock().await.entry(session_id.to_owned()).or_default() += 1;
    }

    async fn close(&self, session_id: &str) {
        let mut sessions = self.sessions.lock().await;
        if let Some(count) = sessions.get_mut(session_id) {
            *count -= 1;
            if *count == 0 {
                sessions.remove(session_id);
            }
        }
    }
}

/// What an answer carries into the hook's wait: the answer, and a line back saying whether Firebase took it.
pub(super) type Taken = (AskAnswer, oneshot::Sender<bool>);

/// The asks this daemon's hooks wait on, answered in memory: by the desktop on this computer (`answer`, `local.md`), or
/// by a signed command (`askAnswer`). What the database says of an answer is never read: anyone who can write there
/// could say it. One answer is taken, by whoever is first.
#[derive(Default)]
pub struct DeskAnswers {
    waiting: std::sync::Mutex<HashMap<String, oneshot::Sender<Taken>>>,
}

impl DeskAnswers {
    pub(super) fn register(&self, id: &str) -> oneshot::Receiver<Taken> {
        let (sender, receiver) = oneshot::channel();
        if let Ok(mut waiting) = self.waiting.lock() {
            waiting.insert(id.to_owned(), sender);
        }
        receiver
    }

    fn forget(&self, id: &str) {
        if let Ok(mut waiting) = self.waiting.lock() {
            waiting.remove(id);
        }
    }

    /// Hands `answer` to the hook waiting on `id`; a line back for what Firebase said, or `None` when the ask is not
    /// waiting here, was answered already, or ended meanwhile.
    pub(super) fn resolve(&self, id: &str, answer: AskAnswer) -> Option<oneshot::Receiver<bool>> {
        let sender = self.waiting.lock().ok()?.remove(id)?;
        let (written, told) = oneshot::channel();
        sender.send((answer, written)).ok()?;
        Some(told)
    }
}

pub(super) enum Outcome {
    Phone(AskAnswer),
    Terminal,
    /// The hook went away: stopped with Esc, or out of time.
    Gone,
    /// Someone uses the Mac again.
    Back,
    Expired,
}

/// An ask written and pushed, until it is closed.
pub(super) struct Opened {
    id: String,
    session_id: String,
    task_id: Option<String>,
    devices: BTreeMap<String, Device>,
    expires_at: i64,
    /// The push held back while someone is at the Mac.
    held: Option<Push>,
    /// Whether a phone heard of it: one that did not has no notification to close.
    is_pushed: AtomicBool,
    /// The desktop's answer to this ask, until `wait` takes it.
    desk: std::sync::Mutex<Option<oneshot::Receiver<Taken>>>,
    /// Where `close_ask` says whether it wrote the desktop's answer to Firebase.
    written: std::sync::Mutex<Option<oneshot::Sender<bool>>>,
}

impl Opened {
    pub(super) fn id(&self) -> &str {
        &self.id
    }
}

/// When an ask's push goes out.
pub(super) enum Notify {
    Now,
    /// Once nobody has used the Mac for a minute (`mac::AWAY`): someone at it answers at the terminal, and the phone
    /// stays quiet.
    WhenAway,
}

impl Notify {
    /// A session nobody attends (`claude -p`) has no terminal to answer at.
    fn when(attended: bool) -> Self {
        if attended { Self::WhenAway } else { Self::Now }
    }
}

impl Daemon {
    /// The hook's output: the phone's decision, or none — the terminal's prompt decides.
    pub(super) async fn ask_permission(
        &self,
        session: &Session,
        input: &Value,
        attended: bool,
        closed: impl Future<Output = ()>,
    ) -> Result<Option<Value>> {
        let tool = input["tool_name"].as_str().unwrap_or_default().to_owned();
        if tool == QUESTION_TOOL {
            return self.ask_question(session, input, attended, closed).await;
        }
        let text = summary(&tool, &input["tool_input"]);
        let title = tool_title(&tool);
        let mut ask = self.new_ask(session, AskKind::Permission, title.clone(), text, LIFETIME);
        ask.options = Some(vec![
            AskOption { id: ALLOW.to_owned(), label: "Allow".to_owned() },
            AskOption { id: DENY.to_owned(), label: "Deny".to_owned() },
        ]);
        let glance = Glance::new(self.place_of(&session.id, &session.project).await, glance::ASKS_PERMISSION);
        let Some(opened) = self.open_ask(ask, glance, Notify::when(attended), Landing::Ask).await? else { return Ok(None) };
        self.point_ask(&session.id, opened.id()).await;
        let transcript = input["transcript_path"].as_str().map(PathBuf::from);
        let terminal = async {
            transcript::tool_answered(transcript, &tool, &input["tool_input"]).await;
            Outcome::Terminal
        };
        let outcome = self.wait(&opened, terminal, closed).await;
        let output = match &outcome {
            Outcome::Phone(answer) => Some(decision(answer.option_id.as_deref() == Some(ALLOW))),
            _ => None,
        };
        self.close_ask(opened, &outcome).await;
        Ok(output)
    }

    /// Claude's `AskUserQuestion`: the hook's output answers it with the phone's `answers`, or is none — the
    /// terminal's form stays.
    async fn ask_question(
        &self,
        session: &Session,
        input: &Value,
        attended: bool,
        closed: impl Future<Output = ()>,
    ) -> Result<Option<Value>> {
        let tool_input = &input["tool_input"];
        let questions: Vec<Question> = serde_json::from_value(tool_input["questions"].clone()).unwrap_or_default();
        let Some(first) = questions.first() else { return Ok(None) };
        let title = first.header.clone().filter(|header| !header.is_empty()).unwrap_or_else(|| "Question".to_owned());
        let text = questions.iter().map(|question| question.question.as_str()).collect::<Vec<_>>().join("\n");
        let text = shortened(&text, TEXT_LENGTH);
        let mut ask = self.new_ask(session, AskKind::Question, title.clone(), text, QUESTION_LIFETIME);
        ask.questions = Some(questions.clone());
        let glance = Glance::new(self.place_of(&session.id, &session.project).await, glance::NEEDS_YOU);
        let Some(opened) = self.open_ask(ask, glance, Notify::when(attended), Landing::Ask).await? else { return Ok(None) };
        self.point_ask(&session.id, opened.id()).await;
        let transcript = input["transcript_path"].as_str().map(PathBuf::from);
        let terminal = async {
            transcript::tool_answered(transcript, QUESTION_TOOL, tool_input).await;
            Outcome::Terminal
        };
        let outcome = self.wait(&opened, terminal, closed).await;
        let output = match &outcome {
            Outcome::Phone(answer) => {
                answer.answers.as_deref().and_then(|answers| answered(tool_input, &questions, answers))
            }
            _ => None,
        };
        self.close_ask(opened, &outcome).await;
        Ok(output)
    }

    pub(super) fn new_ask(&self, session: &Session, kind: AskKind, title: String, text: String, lifetime: Duration) -> Ask {
        let created_at = now_ms();
        Ask {
            kind,
            mac_id: self.mac.id.clone(),
            mac: self.mac.name(),
            session_id: session.id.clone(),
            account_id: session.account_id.clone(),
            alias: session.alias.clone(),
            project: session.project.clone(),
            task_id: None,
            title,
            text,
            options: None,
            questions: None,
            created_at,
            expires_at: created_at + lifetime.as_millis() as i64,
            answer: None,
        }
    }

    /// Writes `ask` and pushes it to every paired phone — `glance`'s title and status, the ask's words under them —
    /// now or as `notify` says; `None` when nobody can see it. The ask is in the database at once, so the app shows it
    /// either way. A session a local Otto keeps here asks nothing of the phone: a push says it waits, and `None` leaves
    /// the answer to its terminal.
    pub(super) async fn open_ask(&self, mut ask: Ask, glance: Glance, notify: Notify, landing: Landing) -> Result<Option<Opened>> {
        if self.kept_here(&ask.session_id).await {
            let now = match notify {
                Notify::Now => true,
                Notify::WhenAway => mac::idle().await >= mac::AWAY,
            };
            self.status_push(glance, now).await?;
            return Ok(None);
        }
        let devices = self.devices().await?;
        // Nobody to answer it: no phone, no desktop open, and no terminal that shows it too.
        if devices.is_empty() && matches!(notify, Notify::Now) && !self.state.is_watched("asks") {
            return Ok(None);
        }
        if ask.task_id.is_none() && !ask.session_id.is_empty() {
            ask.task_id = self.task_of(&ask.session_id).await;
        }
        let id = super::state::push_id();
        if let Err(error) = self.store("asks", Some(&self.mac.id), &id, &format!("asks/{id}"), Some(&ask)).await {
            self.publish_local("asks", Some(&self.mac.id), &id, None);
            return Err(error);
        }
        self.asks.open(&ask.session_id).await;
        let desk = self.desk.register(&id);
        if let Some(task) = &ask.task_id {
            self.task_ask(task, true).await;
        }
        let landed = route::ask(landing, &self.mac.id, &ask.session_id, &id);
        let push = Push {
            kind: PushKind::Ask,
            id: id.clone(),
            session_id: Some(ask.session_id.clone()).filter(|id| !id.is_empty()),
            ask_kind: Some(ask.kind),
            options: buttons(&ask).and_then(|options| serde_json::to_string(&options).ok()),
            title: Some(glance.title).filter(|title| !title.trim().is_empty()),
            body: Some(glance.status),
            detail: Some(push_body(&ask)).filter(|detail| !detail.trim().is_empty()),
            expires_at: Some(ask.expires_at.to_string()),
            mac_id: Some(self.mac.id.clone()),
            inbox_kind: None,
            task_id: ask.task_id.clone(),
            profile: None,
            quiet: landed.silence(),
            route: landed.route,
        };
        let is_now = match notify {
            Notify::Now => true,
            Notify::WhenAway => mac::idle().await >= mac::AWAY,
        };
        let held = if is_now {
            self.push_to(&devices, &push, left(ask.expires_at, Duration::ZERO)).await;
            None
        } else {
            Some(push)
        };
        let is_pushed = AtomicBool::new(held.is_none());
        let desk = std::sync::Mutex::new(Some(desk));
        let written = std::sync::Mutex::default();
        Ok(Some(Opened {
            id,
            session_id: ask.session_id,
            task_id: ask.task_id,
            devices,
            expires_at: ask.expires_at,
            held,
            is_pushed,
            desk,
            written,
        }))
    }

    /// Deletes this computer's asks from before this daemon started, and closes their notifications: what waited on
    /// each — a hook's connection, a task of the daemon, Otto's session — ended with the daemon before, so an answer
    /// would go nowhere.
    pub(super) async fn drop_orphaned_asks(&self) -> Result<()> {
        let asks: BTreeMap<String, Value> = self.firebase.get("asks").await?.unwrap_or_default();
        let orphans = asks.into_iter().filter(|(_, ask)| {
            ask["macId"].as_str() == Some(self.mac.id.as_str()) && ask["createdAt"].as_i64().unwrap_or_default() < self.started_at
        });
        for (id, ask) in orphans {
            self.ask_closed(ask["sessionId"].as_str().unwrap_or_default(), &id, false).await;
            self.store::<Value>("asks", Some(&self.mac.id), &id, &format!("asks/{id}"), None).await?;
            if let Some(task) = ask["taskId"].as_str()
                && self.assistant.is_here()
                && let Err(error) = self.update_task(task, |_| {}).await
            {
                log!("tasks: {task}: {error:#}");
            }
            log!("asks: {id} was left by a restart, removed");
            let expires_at = ask["expiresAt"].as_i64().unwrap_or_default();
            if expires_at > now_ms() {
                self.push_closed(self.devices().await?, closed_push(id), expires_at).await;
            }
        }
        Ok(())
    }

    /// The phone's answer, the `terminal`'s, the hook gone (`closed`) or the ask's expiry, whichever comes first. A
    /// held push goes out meanwhile, once nobody is at the Mac.
    pub(super) async fn wait(
        &self,
        opened: &Opened,
        terminal: impl Future<Output = Outcome>,
        closed: impl Future<Output = ()>,
    ) -> Outcome {
        let held = async {
            if let Some(push) = &opened.held {
                mac::away().await;
                self.push_to(&opened.devices, push, left(opened.expires_at, Duration::ZERO)).await;
                opened.is_pushed.store(true, Ordering::Relaxed);
            }
            std::future::pending::<Outcome>().await
        };
        let desk = opened.desk.lock().ok().and_then(|mut desk| desk.take());
        let from_desk = async {
            match desk {
                Some(desk) => match desk.await {
                    Ok((answer, written)) => {
                        if let Ok(mut slot) = opened.written.lock() {
                            *slot = Some(written);
                        }
                        Outcome::Phone(answer)
                    }
                    Err(_) => std::future::pending().await,
                },
                None => std::future::pending().await,
            }
        };
        tokio::select! {
            outcome = from_desk => outcome,
            outcome = terminal => outcome,
            () = closed => Outcome::Gone,
            () = tokio::time::sleep(left(opened.expires_at, Duration::ZERO)) => Outcome::Expired,
            outcome = held => outcome,
        }
    }

    /// Deletes the ask, and tells every phone that heard of it but the one that answered that it is closed.
    pub(super) async fn close_ask(&self, opened: Opened, outcome: &Outcome) {
        self.desk.forget(&opened.id);
        let answered = matches!(outcome, Outcome::Phone(_) | Outcome::Terminal);
        self.ask_closed(&opened.session_id, &opened.id, answered).await;
        self.asks.close(&opened.session_id).await;
        if let Some(task) = &opened.task_id {
            self.task_ask(task, false).await;
        }
        // The desktop's answer reaches Firebase before the ask goes, so the phones read it; offline it is left, and the
        // delete and the `askClosed` below are tried again until the net is back.
        let written = opened.written.lock().ok().and_then(|mut slot| slot.take());
        if let (Some(written), Outcome::Phone(answer)) = (written, outcome) {
            let path = format!("asks/{}/answer", opened.id);
            let stored = matches!(tokio::time::timeout(DESK_WRITE, self.firebase.put(&path, answer)).await, Ok(Ok(())));
            if !stored {
                log!("asks: {} answered at the desktop; Firebase has it when the net is back", opened.id);
            }
            let _ = written.send(stored);
        }
        self.delete_ask(&opened.id).await;
        let answered_by = match outcome {
            Outcome::Phone(answer) => {
                let option = answer.option_id.as_deref().map(|option| format!(" {option}")).unwrap_or_default();
                let from = answer.device_id.as_deref().or(answer.mac_id.as_deref()).unwrap_or("?");
                log!("asks: {} answered{option} from {from}", opened.id);
                answer.device_id.as_deref()
            }
            Outcome::Terminal => {
                log!("asks: {} answered at the terminal", opened.id);
                None
            }
            Outcome::Gone => {
                log!("asks: {} left by its hook", opened.id);
                None
            }
            Outcome::Back => {
                log!("asks: {} closed, the Mac is in use", opened.id);
                None
            }
            Outcome::Expired => {
                log!("asks: {} expired", opened.id);
                None
            }
        };
        if !opened.is_pushed.load(Ordering::Relaxed) {
            return;
        }
        let others: BTreeMap<_, _> =
            opened.devices.into_iter().filter(|(device, _)| Some(device.as_str()) != answered_by).collect();
        let push = closed_push(opened.id);
        self.push_closed(others, push, opened.expires_at).await;
    }

    /// `askClosed` to each phone; one that fails is sent again later (the net back), once it gets it.
    async fn push_closed(&self, devices: BTreeMap<String, Device>, push: Push, expires_at: i64) {
        let ttl = left(expires_at, Duration::from_secs(60));
        let mut failed = BTreeMap::new();
        for (device_id, device) in devices {
            if let Err(error) = self.firebase.push_device(&device_id, &device, &push, Urgency::High { ttl }).await
                && !error.is::<Unregistered>()
            {
                failed.insert(device_id, device);
            }
        }
        if failed.is_empty() {
            return;
        }
        let firebase = self.firebase.clone();
        tokio::spawn(async move {
            for delay in DELETE_RETRIES {
                tokio::time::sleep(delay).await;
                let mut again = BTreeMap::new();
                for (device_id, device) in std::mem::take(&mut failed) {
                    let ttl = left(expires_at, Duration::from_secs(60));
                    if let Err(error) = firebase.push_device(&device_id, &device, &push, Urgency::High { ttl }).await
                        && !error.is::<Unregistered>()
                    {
                        again.insert(device_id, device);
                    }
                }
                failed = again;
                if failed.is_empty() {
                    return;
                }
            }
        });
    }

    /// An ask left in the database looks open to the phone, whose answer nobody would read: a delete that fails —
    /// the Mac offline as the ask expires — is tried again in the background, then left to the sweep.
    async fn delete_ask(&self, id: &str) {
        let path = format!("asks/{id}");
        let Err(error) = self.store::<Value>("asks", Some(&self.mac.id), id, &path, None).await else { return };
        log!("asks: deleting {id}: {error:#}; trying again");
        let firebase = self.firebase.clone();
        tokio::spawn(async move {
            for delay in DELETE_RETRIES {
                tokio::time::sleep(delay).await;
                if firebase.delete(&path).await.is_ok() {
                    return;
                }
            }
            log!("asks: {path} left to the sweep");
        });
    }

    async fn push_to(&self, devices: &BTreeMap<String, Device>, push: &Push, ttl: Duration) {
        for (device_id, device) in devices {
            let _ = self.firebase.push_device(device_id, device, push, Urgency::High { ttl }).await; // logged there
        }
    }
}

/// Once, at the daemon's start: [`Daemon::drop_orphaned_asks`], tried until the database takes it.
pub async fn drop_orphans(daemon: Arc<Daemon>) {
    let mut wait = Duration::from_secs(1);
    while let Err(error) = daemon.drop_orphaned_asks().await {
        log!("asks: removing those a restart left: {error:#}");
        tokio::time::sleep(wait).await;
        wait = (wait * 2).min(Duration::from_secs(60));
    }
}

/// `askClosed`: the phone removes the ask's notification; nothing to tap.
fn closed_push(id: String) -> Push {
    Push {
        kind: PushKind::AskClosed,
        id,
        session_id: None,
        ask_kind: None,
        options: None,
        title: None,
        body: None,
        detail: None,
        expires_at: None,
        mac_id: None,
        inbox_kind: None,
        task_id: None,
        profile: None,
        route: None,
        quiet: None,
    }
}

/// The time until `expires_at`, at least `minimum`.
fn left(expires_at: i64, minimum: Duration) -> Duration {
    Duration::from_millis((expires_at - now_ms()).max(0) as u64).max(minimum)
}

/// The notification's buttons, as the push carries them: a choice's options, or the options of a question asked
/// alone that takes one of them — each one's id its label, which is the answer.
fn buttons(ask: &Ask) -> Option<Vec<AskOption>> {
    match (ask.kind, ask.questions.as_deref()) {
        (AskKind::Choice, _) => ask.options.clone(),
        (AskKind::Question, Some([question])) if !question.multi_select => Some(
            question
                .options
                .iter()
                .map(|option| AskOption { id: option.label.clone(), label: option.label.clone() })
                .collect(),
        ),
        _ => None,
    }
}

/// The hook's output for the phone's `answers` to `questions`: Claude Code's input with the answers keyed by each
/// question's text, as its own form fills them in; `None` when the phone answered none of them.
fn answered(tool_input: &Value, questions: &[Question], answers: &[String]) -> Option<Value> {
    let answers: Map<String, Value> = questions
        .iter()
        .zip(answers)
        .filter(|(_, answer)| !answer.trim().is_empty())
        .map(|(question, answer)| (question.question.clone(), Value::String(answer.trim().to_owned())))
        .collect();
    if answers.is_empty() {
        return None;
    }
    let mut updated = tool_input.clone();
    updated["answers"] = Value::Object(answers);
    let decision = json!({ "behavior": "allow", "updatedInput": updated });
    Some(json!({ "hookSpecificOutput": { "hookEventName": "PermissionRequest", "decision": decision } }))
}

fn decision(allowed: bool) -> Value {
    let decision = if allowed {
        json!({ "behavior": "allow" })
    } else {
        json!({ "behavior": "deny", "message": "Denied from the phone." })
    };
    json!({ "hookSpecificOutput": { "hookEventName": "PermissionRequest", "decision": decision } })
}

/// What the tool is about to do, as the phone shows it: a command, a path, a URL, a pattern, else the input's
/// fields, one `key: value` per line — never JSON.
pub(super) fn summary(tool: &str, input: &Value) -> String {
    let field = |key: &str| input.get(key).and_then(Value::as_str).filter(|value| !value.is_empty());
    let text = match tool {
        "Bash" => field("command").map(str::to_owned),
        "Edit" | "MultiEdit" | "Write" | "Read" => field("file_path").map(str::to_owned),
        "NotebookEdit" => field("notebook_path").map(str::to_owned),
        PLAN_TOOL => field("plan").map(str::to_owned),
        "WebFetch" => field("url").map(str::to_owned),
        "WebSearch" | "ToolSearch" => field("query").map(str::to_owned),
        "Grep" | "Glob" => field("pattern").map(|pattern| match field("path") {
            Some(path) => format!("{pattern} in {path}"),
            None => pattern.to_owned(),
        }),
        "Agent" | "Task" => field("description").map(str::to_owned),
        "Skill" => field("skill").map(str::to_owned),
        _ => None,
    }
    .unwrap_or_else(|| fields(input));
    let home = crate::accounts::home().to_string_lossy().into_owned();
    shortened(&if home.is_empty() { text } else { text.replace(&home, "~") }, TEXT_LENGTH)
}

/// A tool's input with no field of its own: `key: value` per line, a string as it is, anything else as JSON.
fn fields(input: &Value) -> String {
    match input {
        Value::Object(fields) => fields
            .iter()
            .map(|(key, value)| match value {
                Value::String(value) => format!("{key}: {value}"),
                value => format!("{key}: {value}"),
            })
            .collect::<Vec<_>>()
            .join("\n"),
        Value::String(value) => value.clone(),
        value => value.to_string(),
    }
}

/// A permission's title: an MCP tool as `server · tool` (`mcp__otto__notify` → `otto · notify`).
pub(super) fn tool_title(tool: &str) -> String {
    match tool.strip_prefix("mcp__").and_then(|name| name.split_once("__")) {
        Some((server, name)) => format!("{server} · {name}"),
        None => tool.to_owned(),
    }
}

/// The push's body: a permission's command or path as it is — markdown would take its `*` and `_` — anything else,
/// a plan too, made plain.
fn push_body(ask: &Ask) -> String {
    match ask.kind {
        AskKind::Permission if ask.title != PLAN_TOOL => body::cut(&ask.text),
        _ => body::body(&ask.text),
    }
}

/// `text`'s first `length` characters, with `…` when that cut it.
pub(super) fn shortened(text: &str, length: usize) -> String {
    let mut shortened: String = text.chars().take(length).collect();
    if shortened.len() < text.len() {
        shortened.push('…');
    }
    shortened
}

#[cfg(test)]
mod tests {
    use super::*;

    fn phone(name: &str) -> Value {
        json!({ "name": name, "platform": "android", "fcmToken": format!("t-{name}"), "publicKey": "k", "pairedAt": 1, "lastSeenAt": 1 })
    }

    fn session() -> Session {
        Session { id: "s1".to_owned(), account_id: "a".to_owned(), alias: "a".to_owned(), project: "p".to_owned(), about: Default::default() }
    }

    #[tokio::test]
    async fn a_40_option_ask_s_push_stays_within_the_limit() {
        let (firebase, fake) = crate::firebase::testing::Fake::start(json!({ "devices": { "d1": phone("one") } })).await;
        let daemon = Daemon::for_test(firebase, "m1");
        let mut ask = daemon.new_ask(&session(), AskKind::Choice, "Rate limit".to_owned(), "x".repeat(900), Duration::from_secs(60));
        let option = |n| AskOption { id: format!("switch:account-{n}"), label: format!("Continue on account {n}, {}", "free ".repeat(30)) };
        ask.options = Some((0..40).map(option).collect());
        daemon.open_ask(ask, Glance::new("Rate limit", "Failed: rate limit"), Notify::Now, Landing::Failure).await.unwrap().unwrap();
        let sent = fake.sent();
        let data = &sent[0]["data"];
        assert!(serde_json::to_vec(data).unwrap().len() <= crate::firebase::DATA_LIMIT);
        let options: Vec<AskOption> = serde_json::from_str(data["options"].as_str().unwrap()).unwrap();
        assert_eq!((options.len(), options[39].id.as_str()), (40, "switch:account-39"));
        // The database keeps the labels whole.
        let stored = fake.at("asks");
        let stored = stored.as_object().unwrap().values().next().unwrap();
        assert!(stored["options"][0]["label"].as_str().unwrap().len() > 100);
    }

    #[tokio::test]
    async fn a_restart_removes_this_computer_s_asks_from_before_it_alone() {
        let ask = |mac: &str, created: i64| json!({ "macId": mac, "sessionId": "s1", "createdAt": created, "expiresAt": now_ms() + 60_000 });
        let tree = json!({
            "devices": { "d1": phone("one") },
            "asks": { "old": ask("m1", 1), "new": ask("m1", now_ms() + 60_000), "theirs": ask("m2", 1) },
        });
        let (firebase, fake) = crate::firebase::testing::Fake::start(tree).await;
        let daemon = Daemon::for_test(firebase, "m1");
        daemon.drop_orphaned_asks().await.unwrap();
        assert!(fake.at("asks/old").is_null());
        assert!(!fake.at("asks/new").is_null() && !fake.at("asks/theirs").is_null());
        let closed: Vec<Value> = fake.sent().iter().map(|message| message["data"].clone()).collect();
        assert_eq!(closed, [json!({ "kind": "askClosed", "id": "old" })]);
    }

    #[tokio::test]
    async fn a_device_this_otto_cannot_read_does_not_stop_a_delivery() {
        let mut watch = phone("two");
        watch["platform"] = json!("watch");
        let tree = json!({ "devices": { "d1": phone("one"), "d2": watch } });
        let (firebase, fake) = crate::firebase::testing::Fake::start(tree).await;
        let daemon = Daemon::for_test(firebase, "m1");
        let devices = daemon.devices().await.unwrap();
        assert_eq!(devices.keys().collect::<Vec<_>>(), ["d1"]);
        let ask = daemon.new_ask(&session(), AskKind::Choice, "t".to_owned(), "x".to_owned(), Duration::from_secs(60));
        daemon.open_ask(ask, Glance::new("t", "Failed"), Notify::Now, Landing::Failure).await.unwrap().expect("opened");
        assert_eq!(fake.sent().len(), 1);
    }

    #[tokio::test]
    async fn a_failing_second_device_does_not_stop_the_others() {
        let devices = json!({ "d1": phone("one"), "d2": phone("two"), "d3": phone("three"), "d4": phone("four") });
        let (firebase, fake) = crate::firebase::testing::Fake::start(json!({ "devices": devices })).await;
        fake.refuse_path("inbox/d2");
        fake.refuse_push("t-three", 404, r#"{"error":{"details":[{"errorCode":"UNREGISTERED"}]}}"#);
        let daemon = Daemon::for_test(firebase, "m1");
        let message = crate::protocol::InboxMessage {
            kind: crate::protocol::InboxKind::Notification,
            mac_id: "m1".to_owned(),
            mac: "Mac".to_owned(),
            session_id: "s1".to_owned(),
            account_id: "a".to_owned(),
            alias: "a".to_owned(),
            project: "p".to_owned(),
            title: "p: note".to_owned(),
            text: "Done".to_owned(),
            status: None,
            voice_text: None,
            failure: None,
            message_id: None,
            role: None,
            task_id: None,
            about_task_id: None,
            action_id: None,
            file: None,
            reply_to: None,
            profile: None,
            say: None,
            quiet: false,
            created_at: now_ms(),
        };
        let delivered = daemon.deliver(&message, true).await.unwrap();
        assert_eq!(delivered.sent, 3);
        let failed: Vec<&str> = delivered.failed.iter().map(|failure| failure.device_id.as_str()).collect();
        assert_eq!(failed, ["d2", "d3"]);
        // The phone with a dead token still has the message, and the ones after it are pushed.
        assert!(fake.at("inbox/d3").is_object());
        assert_eq!(fake.at("devices/d3/fcmToken"), json!(""));
        let pushed: Vec<Value> = fake.sent().iter().map(|message| message["token"].clone()).collect();
        assert_eq!(pushed, [json!("t-one"), json!("t-three"), json!("t-four")]);
        fake.refuse_path("inbox/");
        assert!(daemon.deliver(&message, false).await.is_err(), "nothing was delivered");
    }

    #[test]
    fn a_closed_ask_s_push_has_nothing_to_tap() {
        let push = serde_json::to_value(closed_push("-OfR0a1b2c3d4e5f6g7h".to_owned())).unwrap();
        assert_eq!(push, json!({ "kind": "askClosed", "id": "-OfR0a1b2c3d4e5f6g7h" }));
    }

    #[test]
    fn a_summary_is_what_the_tool_does() {
        assert_eq!(summary("Bash", &json!({ "command": "rm -rf build", "description": "x" })), "rm -rf build");
        assert_eq!(summary("WebFetch", &json!({ "url": "https://example.com" })), "https://example.com");
        assert_eq!(summary("mcp__x__y", &json!({ "a": 1, "b": "two" })), "a: 1\nb: two");
        assert_eq!(summary("Grep", &json!({ "pattern": "TODO", "path": "src" })), "TODO in src");
        assert_eq!(tool_title("mcp__claude_ai_Figma__get_screenshot"), "claude_ai_Figma · get_screenshot");
        assert_eq!(tool_title("Bash"), "Bash");
        assert_eq!(summary("Bash", &json!({ "command": "x".repeat(1200) })).chars().count(), TEXT_LENGTH + 1);
    }

    fn questions() -> Value {
        json!({ "questions": [
            { "question": "Tag the release?", "header": "Release", "multiSelect": false,
              "options": [{ "label": "Tag it", "description": "and push" }, { "label": "Only the branch" }] },
            { "question": "Which flavors?", "header": "Flavors", "multiSelect": true,
              "options": [{ "label": "dev" }, { "label": "prod" }] },
        ] })
    }

    #[test]
    fn the_phone_s_answers_fill_claude_s_form() {
        let input = questions();
        let parsed: Vec<Question> = serde_json::from_value(input["questions"].clone()).unwrap();
        let answers = ["Only the branch".to_owned(), "dev, prod".to_owned()];
        let output = answered(&input, &parsed, &answers).unwrap();
        let decision = &output["hookSpecificOutput"]["decision"];
        assert_eq!(decision["behavior"], "allow");
        assert_eq!(decision["updatedInput"]["questions"], input["questions"]);
        assert_eq!(
            decision["updatedInput"]["answers"],
            json!({ "Tag the release?": "Only the branch", "Which flavors?": "dev, prod" })
        );
        assert_eq!(answered(&input, &parsed, &["  ".to_owned()]), None);
    }

    #[test]
    fn a_question_asked_alone_rides_on_the_push_as_buttons() {
        let mut questions: Vec<Question> = serde_json::from_value(questions()["questions"].clone()).unwrap();
        let ask = |questions: &[Question]| Ask {
            kind: AskKind::Question,
            mac_id: String::new(),
            mac: String::new(),
            session_id: String::new(),
            account_id: String::new(),
            alias: String::new(),
            project: String::new(),
            task_id: None,
            title: String::new(),
            text: String::new(),
            options: None,
            questions: Some(questions.to_vec()),
            created_at: 0,
            expires_at: 0,
            answer: None,
        };
        assert_eq!(buttons(&ask(&questions)), None);
        questions.truncate(1);
        let labels: Vec<_> =
            buttons(&ask(&questions)).unwrap().into_iter().map(|option| (option.id, option.label)).collect();
        assert_eq!(
            labels,
            [("Tag it".to_owned(), "Tag it".to_owned()), ("Only the branch".to_owned(), "Only the branch".to_owned())]
        );
        questions[0].multi_select = true;
        assert_eq!(buttons(&ask(&questions)), None);
    }

    fn desk_answer(option: &str) -> AskAnswer {
        AskAnswer {
            device_id: None,
            mac_id: Some("m1".to_owned()),
            option_id: Some(option.to_owned()),
            text: None,
            answers: None,
            answered_at: 1,
        }
    }

    /// An ask as `open_ask` leaves it, with no network: the hook's side of the desktop's answer.
    fn held(daemon: &Daemon, id: &str) -> Opened {
        Opened {
            id: id.to_owned(),
            session_id: "s1".to_owned(),
            task_id: None,
            devices: BTreeMap::new(),
            expires_at: now_ms() + 60_000,
            held: None,
            is_pushed: AtomicBool::new(false),
            desk: std::sync::Mutex::new(Some(daemon.desk.register(id))),
            written: Default::default(),
        }
    }

    #[tokio::test]
    async fn a_desktop_answer_reaches_the_hook_with_firebase_failing() {
        let daemon = Daemon::for_test(crate::firebase::Firebase::unreachable(), "m1");
        let opened = held(&daemon, "a1");
        let waiting = {
            let daemon = daemon.clone();
            tokio::spawn(async move {
                let outcome = daemon.wait(&opened, std::future::pending(), std::future::pending()).await;
                daemon.close_ask(opened, &outcome).await;
                outcome
            })
        };
        let told = loop {
            if let Some(told) = daemon.desk.resolve("a1", desk_answer("allow")) {
                break told;
            }
            tokio::task::yield_now().await;
        };
        let started = std::time::Instant::now();
        let Outcome::Phone(answer) = waiting.await.unwrap() else { panic!("the desktop's answer is the outcome") };
        assert_eq!(answer.option_id.as_deref(), Some("allow"));
        assert!(started.elapsed() < Duration::from_secs(2), "the hook goes on at once");
        // Firebase did not take it: the desktop is told it is queued.
        assert!(!told.await.unwrap());
    }

    #[tokio::test]
    async fn the_first_answer_wins_and_the_second_is_told() {
        let daemon = Daemon::for_test(crate::firebase::Firebase::unreachable(), "m1");
        let _kept = daemon.desk.register("a1");
        assert!(daemon.desk.resolve("a1", desk_answer("allow")).is_some());
        assert!(daemon.desk.resolve("a1", desk_answer("deny")).is_none());
        assert!(daemon.desk.resolve("nope", desk_answer("deny")).is_none());
    }

    #[tokio::test]
    async fn an_answer_after_the_ask_ended_is_told_so() {
        let daemon = Daemon::for_test(crate::firebase::Firebase::unreachable(), "m1");
        let opened = held(&daemon, "a1");
        // The phone (or the terminal) was first: the ask closed, and the desktop's answer finds nothing.
        daemon.close_ask(opened, &Outcome::Terminal).await;
        assert!(daemon.desk.resolve("a1", desk_answer("allow")).is_none());
        // The receiver was dropped without taking: a send that got in is not an answer taken.
        let dropped = daemon.desk.register("a2");
        drop(dropped);
        assert!(daemon.desk.resolve("a2", desk_answer("allow")).is_none());
    }
}
