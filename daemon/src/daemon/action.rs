//! Action cards (`docs/protocol` → `/actions`): what Otto asks the owner to run on a Mac. The Mac's daemon resolves
//! what runs — the program's path, every argument, the folder, a script's text — writes the card with its digest and
//! keeps it in `~/.config/otto/actions/`; the owner's signed `runAction` runs it once, and only with that digest, so
//! what runs is what the owner read. A card for another Mac is made there, through `/relay`; how each card ends comes
//! back to Otto as an event in its task's thread.

use super::assistant::triage::Kind;
use super::{Daemon, body};
use crate::log::{log, now_ms};
use crate::protocol::{
    Action, ActionArg, ActionInput, ActionInputKind, ActionKind, ActionResult, ActionRun, ActionScript, ActionState,
    Push, PushKind, Relay, RelayKind,
};
use crate::firebase::Urgency;
use anyhow::{Context, Result, bail};
use serde::{Deserialize, Serialize};
use serde_json::{Map, Value, json};
use sha2::{Digest, Sha256};
use std::collections::HashMap;
use std::os::unix::fs::PermissionsExt;
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::time::Duration;
use tokio::io::AsyncReadExt;
use tokio::sync::Mutex;

const MAX_OPEN: usize = 5;
const MAX_TITLE: usize = 80;
const MAX_PURPOSE: usize = 1_000;
/// An input's label and placeholder, and a choice's option.
const MAX_LABEL: usize = 80;
const MAX_INPUTS: usize = 5;
const MAX_OPTIONS: usize = 6;
const MAX_ID: usize = 32;
const MAX_ARGS: usize = 64;
const MAX_ARG: usize = 4_000;
/// A text input's value.
const MAX_TEXT: usize = 2_000;
const MAX_SCRIPT: usize = 64 * 1024;
const MAX_OUTPUT: usize = 8 * 1024;
/// How much of the output Otto hears: the end of it.
const TOLD_OUTPUT: usize = 2_000;
const MINUTES: i64 = 30;
const MAX_MINUTES: i64 = 24 * 60;
const MINUTE: i64 = 60 * 1000;
/// A card is forgotten here this long after its `expiresAt`, as the sweep deletes its node.
const KEPT: i64 = 24 * 60 * MINUTE;
/// How often open cards are checked for their time.
const TICK: Duration = Duration::from_secs(2);
const TIMEOUT: Duration = Duration::from_secs(10 * 60);
/// How long the output is read after the program ended: what it left running in the background may hold it open.
const DRAIN: Duration = Duration::from_secs(2);
/// The `PATH` a card's program is found on, and runs with.
pub const PATH: &str = "/usr/bin:/bin:/usr/sbin:/sbin:/opt/homebrew/bin:/usr/local/bin";
/// A text input whose label, id or placeholder holds one of these words is a secret's: refused.
const SECRET_WORDS: [&str; 10] = ["pin", "key", "keys", "otp", "2fa", "mfa", "totp", "pwd", "passwd", "apikey"];
/// … or a word starting with one of these.
const SECRET_STEMS: [&str; 6] = ["password", "passphrase", "passcode", "secret", "token", "credential"];

/// What Otto asks for: `action_request`'s arguments, and a relayed card's `text`.
#[derive(Debug, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Request {
    pub title: String,
    pub purpose: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub mac: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub task_id: Option<String>,
    pub program: String,
    /// Strings, or `{ "input": id }` (`{ "value": … }` too).
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub args: Vec<Value>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub cwd: Option<String>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub inputs: Vec<RequestInput>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub minutes: Option<i64>,
}

/// An input as Otto asks for it; its `kind` read as text, so a `secret` one gets a reason, not a parse error.
#[derive(Debug, Default, Serialize, Deserialize)]
pub struct RequestInput {
    pub id: String,
    pub label: String,
    pub kind: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub placeholder: Option<String>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub options: Vec<String>,
}

/// The cards this Mac made, as in `~/.config/otto/actions/` — loaded at the first use.
#[derive(Default)]
pub struct Actions {
    cards: Mutex<Option<HashMap<String, Action>>>,
    /// The cards a stopped daemon cut off are failed: once a run, however often `keep` starts — a card running since
    /// is not one.
    cut_off: std::sync::atomic::AtomicBool,
}

fn directory() -> PathBuf {
    crate::paths::config_dir().join("actions")
}

fn card_file(id: &str) -> PathBuf {
    directory().join(format!("{id}.json"))
}

/// The copy of a card's script that runs.
fn script_file(id: &str) -> PathBuf {
    directory().join(format!("{id}.script"))
}

fn load() -> HashMap<String, Action> {
    let Ok(entries) = std::fs::read_dir(directory()) else { return HashMap::new() };
    entries
        .flatten()
        .filter_map(|entry| {
            let name = entry.file_name().to_string_lossy().into_owned();
            let id = name.strip_suffix(".json")?.to_owned();
            let action = serde_json::from_slice(&std::fs::read(entry.path()).ok()?).ok()?;
            Some((id, action))
        })
        .collect()
}

fn save(id: &str, action: &Action) {
    let write = || -> Result<()> {
        std::fs::create_dir_all(directory())?;
        crate::paths::write_atomic(&card_file(id), &serde_json::to_vec_pretty(action)?)?;
        Ok(())
    };
    if let Err(error) = write() {
        log!("actions: {id} not kept: {error:#}");
    }
}

impl Actions {
    async fn with<T>(&self, change: impl FnOnce(&mut HashMap<String, Action>) -> T) -> T {
        let mut cards = self.cards.lock().await;
        change(cards.get_or_insert_with(load))
    }
}

/// The card's digest: SHA-256 of `{ kind, macId, run, inputs }` as RFC 8785 JSON, lowercase hex.
pub fn digest(action: &Action) -> String {
    let mut fields = json!({ "kind": action.kind, "macId": action.mac_id, "run": action.run });
    if !action.inputs.is_empty() {
        fields["inputs"] = json!(action.inputs);
    }
    hex(&Sha256::digest(super::command::canonical(&fields).as_bytes()))
}

fn hex(bytes: &[u8]) -> String {
    bytes.iter().map(|byte| format!("{byte:02x}")).collect()
}

/// A new card's push: it opens Otto's chat, where the card is.
fn action_push(id: &str, action: &Action, title: String) -> Push {
    Push {
        kind: PushKind::Action,
        id: id.to_owned(),
        session_id: None,
        ask_kind: None,
        options: None,
        title: Some(title),
        body: Some(super::glance::NEEDS_YOU.to_owned()),
        detail: Some(body::body(&action.purpose)).filter(|purpose| !purpose.trim().is_empty()),
        expires_at: Some(action.expires_at.to_string()),
        mac_id: Some(action.mac_id.clone()),
        inbox_kind: None,
        task_id: action.task_id.clone(),
        profile: None,
        route: Some(super::route::otto(None)),
        quiet: None,
    }
}

/// A push id as Firebase makes them — time-ordered, 20 characters — made here, so Otto's daemon names a card it
/// relays before another Mac writes it.
fn push_id() -> String {
    const CHARS: &[u8] = b"-0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ_abcdefghijklmnopqrstuvwxyz";
    let mut time = now_ms() as u64;
    let mut head = [0u8; 8];
    for slot in head.iter_mut().rev() {
        *slot = CHARS[(time % 64) as usize];
        time /= 64;
    }
    let tail: String = (0..12).map(|_| CHARS[rand::random_range(0..64)] as char).collect();
    format!("{}{tail}", String::from_utf8_lossy(&head))
}

/// The checks that need no Mac: the limits, the inputs, the arguments. Returns the arguments, the inputs and how
/// many minutes the card stays open.
fn shape(request: &Request) -> Result<(Vec<ActionArg>, Vec<ActionInput>, i64)> {
    let title = request.title.trim();
    if title.is_empty() || title.chars().count() > MAX_TITLE {
        bail!("`title`: 1 to {MAX_TITLE} characters");
    }
    let purpose = request.purpose.trim();
    if purpose.is_empty() || purpose.chars().count() > MAX_PURPOSE {
        bail!("`purpose`: 1 to {MAX_PURPOSE} characters — why the owner should run it");
    }
    if request.inputs.len() > MAX_INPUTS {
        bail!("at most {MAX_INPUTS} inputs");
    }
    let mut inputs: Vec<ActionInput> = Vec::new();
    for input in &request.inputs {
        let id = input.id.as_str();
        let valid = id.len() <= MAX_ID
            && id.starts_with(|c: char| c.is_ascii_lowercase())
            && id.chars().all(|c| c.is_ascii_lowercase() || c.is_ascii_digit() || c == '_');
        if !valid {
            bail!("input id {id:?}: a lowercase letter, then lowercase letters, digits or `_`, at most {MAX_ID}");
        }
        if inputs.iter().any(|known| known.id == id) {
            bail!("input id {id} twice");
        }
        let label = input.label.trim();
        if label.is_empty() || label.chars().count() > MAX_LABEL {
            bail!("input {id}: a label of 1 to {MAX_LABEL} characters");
        }
        let placeholder = input.placeholder.as_deref().map(str::trim).filter(|text| !text.is_empty());
        if placeholder.is_some_and(|text| text.chars().count() > MAX_LABEL) {
            bail!("input {id}: a placeholder of at most {MAX_LABEL} characters");
        }
        let (kind, options) = match input.kind.as_str() {
            "text" => {
                if !input.options.is_empty() {
                    bail!("input {id}: a text input has no options");
                }
                if [id, label, placeholder.unwrap_or_default()].iter().any(|text| secret_like(text)) {
                    bail!(
                        "input {id} ({label}) reads like a secret: a password, token or key is never typed into a card — \
                         the sealed input that takes them is not here yet"
                    );
                }
                (ActionInputKind::Text, None)
            }
            "choice" => {
                let options: Vec<String> = input.options.iter().map(|option| option.trim().to_owned()).collect();
                if !(2..=MAX_OPTIONS).contains(&options.len()) {
                    bail!("input {id}: a choice of 2 to {MAX_OPTIONS} options");
                }
                if options.iter().any(|option| option.is_empty() || option.chars().count() > MAX_LABEL) {
                    bail!("input {id}: each option 1 to {MAX_LABEL} characters");
                }
                if options.iter().enumerate().any(|(index, option)| options[..index].contains(option)) {
                    bail!("input {id}: an option twice");
                }
                (ActionInputKind::Choice, Some(options))
            }
            "secret" => bail!("input {id}: a secret input comes with the sealed input, not yet — nothing secret goes on a card"),
            kind => bail!("input {id}: no kind {kind}: text or choice"),
        };
        inputs.push(ActionInput {
            id: id.to_owned(),
            label: label.to_owned(),
            kind,
            placeholder: placeholder.map(str::to_owned),
            options,
        });
    }
    if request.args.len() > MAX_ARGS {
        bail!("at most {MAX_ARGS} arguments");
    }
    let mut args = Vec::new();
    for arg in &request.args {
        let arg = match arg {
            Value::String(value) => ActionArg::Value(value.clone()),
            Value::Object(fields) if fields.len() == 1 => match fields.iter().next() {
                Some((key, Value::String(value))) if key == "value" => ActionArg::Value(value.clone()),
                Some((key, Value::String(input))) if key == "input" => {
                    if !inputs.iter().any(|known| &known.id == input) {
                        bail!("the argument {{\"input\": {input:?}}} names no input");
                    }
                    ActionArg::Input(input.clone())
                }
                _ => bail!("an argument is a string or {{\"input\": id}}: {arg}"),
            },
            _ => bail!("an argument is a string or {{\"input\": id}}: {arg}"),
        };
        if let ActionArg::Value(value) = &arg
            && (value.len() > MAX_ARG || value.contains('\0'))
        {
            bail!("an argument of at most {MAX_ARG} bytes, with no NUL");
        }
        args.push(arg);
    }
    let minutes = request.minutes.unwrap_or(MINUTES);
    if !(1..=MAX_MINUTES).contains(&minutes) {
        bail!("`minutes`: 1 to {MAX_MINUTES}");
    }
    Ok((args, inputs, minutes))
}

/// A minute of a card's life; `OTTO_ACTION_MINUTE`, in milliseconds, replaces it for the tests.
fn life_minute() -> i64 {
    std::env::var("OTTO_ACTION_MINUTE").ok().and_then(|ms| ms.parse().ok()).unwrap_or(MINUTE)
}

/// Whether `text` names a secret: a password, token or key in any of its words.
fn secret_like(text: &str) -> bool {
    text.split(|c: char| !c.is_alphanumeric()).map(str::to_lowercase).any(|word| {
        SECRET_WORDS.contains(&word.as_str()) || SECRET_STEMS.iter().any(|stem| word.starts_with(stem))
    })
}

/// What a card's program and folder are on this Mac.
#[derive(Debug)]
struct Resolved {
    /// As the card shows it: absolute, a path in the home folder with `~`.
    program: String,
    cwd: String,
    script: Option<ActionScript>,
}

/// Finds the program and the folder, and reads a script: the checks that need this Mac.
fn resolve(program: &str, cwd: Option<&str>) -> Result<Resolved> {
    let program = program.trim();
    if program.is_empty() {
        bail!("`program` is required");
    }
    let path = if program.contains('/') || program.starts_with('~') {
        let path = super::expand(program);
        if !path.is_absolute() {
            bail!("the program {program}: a name on the PATH, or a path from `/` or `~`");
        }
        path
    } else {
        PATH.split(':')
            .map(|directory| Path::new(directory).join(program))
            .find(|path| executable(path))
            .with_context(|| format!("no program {program} on {PATH}"))?
    };
    if !executable(&path) {
        bail!("{} is not an executable file", path.display());
    }
    let cwd_path = super::expand(cwd.map(str::trim).filter(|cwd| !cwd.is_empty()).unwrap_or("~"));
    if !cwd_path.is_dir() {
        bail!("no folder {}", cwd_path.display());
    }
    for (what, path) in [("the program", &path), ("the folder", &cwd_path)] {
        if in_documents(path) {
            bail!("{what} is under ~/Documents, which launchd keeps the daemon out of");
        }
    }
    let script = read_script(&path)?;
    Ok(Resolved { program: tilde(&path), cwd: tilde(&cwd_path), script })
}

fn executable(path: &Path) -> bool {
    std::fs::metadata(path).is_ok_and(|meta| meta.is_file() && meta.permissions().mode() & 0o111 != 0)
}

fn in_documents(path: &Path) -> bool {
    let documents = crate::accounts::home().join("Documents");
    let documents = documents.canonicalize().unwrap_or(documents);
    path.canonicalize().unwrap_or_else(|_| path.to_owned()).starts_with(documents)
}

/// The path with the home folder as `~`.
fn tilde(path: &Path) -> String {
    let home = crate::accounts::home();
    match path.strip_prefix(&home) {
        Ok(rest) if rest.as_os_str().is_empty() => "~".to_owned(),
        Ok(rest) => format!("~/{}", rest.display()),
        Err(_) => path.display().to_string(),
    }
}

/// A script's text — a file starting `#!` — or `None` for a program that is not one.
fn read_script(path: &Path) -> Result<Option<ActionScript>> {
    let mut head = [0u8; 2];
    let mut file = std::fs::File::open(path).with_context(|| format!("reading {}", path.display()))?;
    if std::io::Read::read(&mut file, &mut head)? < 2 || &head != b"#!" {
        return Ok(None);
    }
    if std::fs::metadata(path)?.len() > MAX_SCRIPT as u64 {
        bail!("the script {} is over 64 KB: the owner could not read it on the card", path.display());
    }
    let text = String::from_utf8(std::fs::read(path)?)
        .map_err(|_| anyhow::anyhow!("the script {} is not UTF-8 text", path.display()))?;
    Ok(Some(ActionScript { sha256: hex(&Sha256::digest(text.as_bytes())), text }))
}

/// The values the owner gave, checked against the card's inputs.
fn values(action: &Action, given: &Map<String, Value>) -> Result<HashMap<String, String>> {
    let mut values = HashMap::new();
    for (id, value) in given {
        let input = action.inputs.iter().find(|input| &input.id == id).with_context(|| format!("the card has no input {id}"))?;
        let value = value.as_str().with_context(|| format!("{}: a string", input.label))?;
        match input.kind {
            ActionInputKind::Text => {
                if value.chars().count() > MAX_TEXT || value.contains('\0') {
                    bail!("{}: at most {MAX_TEXT} characters", input.label);
                }
            }
            ActionInputKind::Choice => {
                if !input.options.as_ref().is_some_and(|options| options.iter().any(|option| option == value)) {
                    bail!("{}: not one of its options", input.label);
                }
            }
        }
        values.insert(id.clone(), value.to_owned());
    }
    if let Some(input) = action.inputs.iter().find(|input| !values.contains_key(&input.id)) {
        bail!("no value for {}", input.label);
    }
    Ok(values)
}

fn state_name(state: ActionState) -> &'static str {
    match state {
        ActionState::Open => "open",
        ActionState::Running => "running",
        ActionState::Done => "done",
        ActionState::Failed => "failed",
        ActionState::Declined => "declined",
        ActionState::Expired => "expired",
    }
}

/// How the card ended, as Otto hears it.
fn told(id: &str, action: &Action) -> String {
    let card = format!("The card «{}» ({id}) on {}", action.title, action.mac);
    let result = action.result.as_ref();
    let error = result.and_then(|result| result.error.as_deref());
    let mut text = match (action.state, result.and_then(|result| result.exit_code)) {
        (ActionState::Declined, _) => format!("The owner declined the card «{}» ({id}) on {}.", action.title, action.mac),
        (ActionState::Expired, _) => format!("{card} expired: the owner did not run it."),
        (ActionState::Done, _) => format!("{card} ran: done, exit 0."),
        (_, Some(code)) => format!("{card} ran: failed, exit {code}."),
        _ => format!("{card} failed: {}.", error.unwrap_or("no reason")),
    };
    if let Some(output) = result.and_then(|result| result.output.as_deref()).filter(|output| !output.trim().is_empty()) {
        let start = output.char_indices().map(|(index, _)| index).find(|index| output.len() - index <= TOLD_OUTPUT).unwrap_or(0);
        text.push_str(&format!("\nIts output{}:\n```\n{}\n```", if start > 0 { "'s end" } else { "" }, output[start..].trim_end()));
    }
    text
}

impl Daemon {
    /// `action_request`: the card made here, or relayed to its Mac; on Otto's Mac also its message in the chat.
    pub(super) async fn request_action(&self, mut request: Request) -> Result<Value> {
        shape(&request)?;
        let id = push_id();
        let task_id = request.task_id.take().filter(|task| !task.is_empty());
        if let Some(task) = &task_id
            && self.assistant.is_here()
            && self.tasks.get(task).await.is_none()
        {
            bail!("no task {task}");
        }
        let title = request.title.trim().to_owned();
        let (mac, answer) = match request.mac.take().filter(|mac| !self.is_this_mac(mac)) {
            None => {
                let action = self.make_action(&id, request, task_id.clone()).await?;
                (action.mac.clone(), json!({ "actionId": id, "state": "open", "expiresAt": action.expires_at }))
            }
            Some(mac) => {
                let (mac_id, entry) = self.mac_named(&mac).await?;
                self.relay_to(&mac_id, Relay {
                    task_id: task_id.clone(),
                    action_id: Some(id.clone()),
                    ..self.envelope(RelayKind::Action, serde_json::to_string(&request)?)
                })
                .await?;
                let state = format!(
                    "sent to {}: its daemon makes the card when it takes it, or an [otto-event] says why not",
                    entry.name
                );
                (entry.name, json!({ "actionId": id, "state": state }))
            }
        };
        if let Some(task) = &task_id {
            self.task_card(task, &id, true).await;
        }
        self.post_card(&format!("Card: {title} — run on {mac}"), task_id, &id).await;
        Ok(answer)
    }

    /// A card for this Mac — Otto's here, or relayed from Otto's Mac: resolved, kept, written and pushed.
    async fn make_action(&self, id: &str, request: Request, task_id: Option<String>) -> Result<Action> {
        let (args, inputs, minutes) = shape(&request)?;
        let resolved = resolve(&request.program, request.cwd.as_deref())?;
        let now = now_ms();
        let mut action = Action {
            mac_id: self.mac.id.clone(),
            mac: self.mac.name(),
            task_id,
            title: request.title.trim().to_owned(),
            purpose: request.purpose.trim().to_owned(),
            kind: ActionKind::Command,
            run: ActionRun { program: resolved.program, args, cwd: resolved.cwd, script: resolved.script },
            inputs,
            digest: String::new(),
            state: ActionState::Open,
            result: None,
            created_at: now,
            expires_at: now + minutes * life_minute(),
            updated_at: now,
            kid: None,
            signature: None,
        };
        action.digest = digest(&action);
        match self.seal.keys() {
            Some(keys) => keys.sign_card(&mut action),
            None => log!("actions: {id} goes unsigned: this Mac has no keys (`otto seal show`)"),
        }
        self.actions
            .with(|cards| {
                let open = cards.values().filter(|card| card.state == ActionState::Open && card.expires_at > now).count();
                if open >= MAX_OPEN {
                    bail!("{MAX_OPEN} cards are open on {} already: one must end first", self.mac.name());
                }
                if cards.contains_key(id) {
                    bail!("a card {id} exists already");
                }
                if let Some(script) = &action.run.script {
                    std::fs::create_dir_all(directory())?;
                    std::fs::write(script_file(id), &script.text)?;
                    std::fs::set_permissions(script_file(id), std::fs::Permissions::from_mode(0o700))?;
                }
                save(id, &action);
                cards.insert(id.to_owned(), action.clone());
                Ok(())
            })
            .await?;
        self.store("actions", Some(&self.mac.id), id, &format!("actions/{id}"), Some(&action)).await?;
        log!("actions: {id} {} — {}", action.title, action.run.program);
        self.push_action(id, &action).await;
        Ok(action)
    }

    /// A card relayed from Otto's Mac; a refusal goes back to Otto.
    pub(super) async fn make_relayed_action(&self, relay: &Relay) {
        let Some(id) = relay.action_id.clone() else { return log!("actions: a relayed card without its id") };
        let request: Result<Request> = serde_json::from_str(&relay.text).context("the card is not JSON");
        let title = request.as_ref().map(|request| request.title.clone()).unwrap_or_default();
        let made = match request {
            Ok(request) => self.make_action(&id, request, relay.task_id.clone()).await,
            Err(error) => Err(error),
        };
        if let Err(error) = made {
            log!("actions: {id} refused: {error:#}");
            let text = format!("The card «{title}» ({id}) was not made on {}: {error:#}.", self.mac.name());
            self.action_notice(relay.task_id.clone(), &id, text, Kind::Card { failed: true }).await;
        }
    }

    async fn push_action(&self, id: &str, action: &Action) {
        let devices = match self.devices().await {
            Ok(devices) => devices,
            Err(error) => return log!("actions: {id} not pushed: {error:#}"),
        };
        let push = action_push(id, action, action.title.clone());
        let ttl = Duration::from_millis((action.expires_at - now_ms()).max(MINUTE) as u64);
        for (device_id, device) in &devices {
            let _ = self.firebase.push_device(device_id, device, &push, Urgency::High { ttl }).await; // logged there
        }
    }

    /// `runAction`: the card taken — open, not expired, the digest the phone signed, a value for every input — and
    /// run in the background; its end is written to the card.
    pub(super) async fn run_action(self: &Arc<Self>, id: &str, digest: &str, given: &Map<String, Value>) -> Result<()> {
        let now = now_ms();
        let (action, values) = self
            .actions
            .with(|cards| {
                let action = cards.get_mut(id).with_context(|| format!("no card {id} on this Mac"))?;
                if action.state != ActionState::Open {
                    bail!("the card is {}", state_name(action.state));
                }
                if action.expires_at <= now {
                    bail!("the card expired");
                }
                if action.digest != digest {
                    bail!("the card is not the one the phone shows: its digest differs");
                }
                let values = values(action, given)?;
                action.state = ActionState::Running;
                action.updated_at = now;
                save(id, action);
                Ok((action.clone(), values))
            })
            .await?;
        self.store("actions", Some(&self.mac.id), id, &format!("actions/{id}"), Some(&action)).await?;
        log!("actions: {id} runs");
        let daemon = self.clone();
        let id = id.to_owned();
        tokio::spawn(async move {
            let (state, result) = execute(&id, &action, &values).await;
            daemon.end_action(&id, ActionState::Running, state, result).await;
        });
        Ok(())
    }

    /// `declineAction`: an open card closed unrun.
    pub(super) async fn decline_action(&self, id: &str) -> Result<()> {
        let state = self.actions.with(|cards| cards.get(id).map(|action| action.state)).await;
        match state {
            None => bail!("no card {id} on this Mac"),
            Some(ActionState::Open) => {}
            Some(state) => bail!("the card is {}", state_name(state)),
        }
        if !self.end_action(id, ActionState::Open, ActionState::Declined, None).await {
            bail!("the card is no longer open");
        }
        Ok(())
    }

    /// Moves a card from `from` to its end `state`, writes it and tells Otto; `false` when it was not in `from`.
    async fn end_action(&self, id: &str, from: ActionState, state: ActionState, result: Option<ActionResult>) -> bool {
        let ended = self
            .actions
            .with(|cards| {
                let action = cards.get_mut(id).filter(|action| action.state == from)?;
                action.state = state;
                action.result = result;
                action.updated_at = now_ms();
                save(id, action);
                Some(action.clone())
            })
            .await;
        let Some(action) = ended else { return false };
        log!("actions: {id} {}", state_name(state));
        if let Err(error) = self.store("actions", Some(&self.mac.id), id, &format!("actions/{id}"), Some(&action)).await {
            log!("actions: {id} not written: {error:#}");
        }
        let failed = !matches!(action.state, ActionState::Done | ActionState::Declined | ActionState::Expired);
        self.action_notice(action.task_id.clone(), id, told(id, &action), Kind::Card { failed }).await;
        true
    }

    /// The cards kept from before a restart, into the local store: the mirror brings none of this computer's.
    async fn serve_actions(&self) {
        let cards = self.actions.with(|cards| cards.clone()).await;
        for (id, action) in cards {
            self.publish_local("actions", Some(&self.mac.id), &id, serde_json::to_value(&action).ok());
        }
    }

    /// The open cards whose time passed, expired.
    async fn expire_actions(&self) {
        let now = now_ms();
        let passed: Vec<(String, i64)> = self
            .actions
            .with(|cards| {
                cards
                    .iter()
                    .filter(|(_, action)| action.state == ActionState::Open && action.expires_at <= now)
                    .map(|(id, action)| (id.clone(), (action.expires_at - action.created_at) / life_minute()))
                    .collect()
            })
            .await;
        for (id, life) in passed {
            let error = format!("not run within its {life} minute{}", if life == 1 { "" } else { "s" });
            let result = ActionResult { exit_code: None, output: None, error: Some(error), at: now };
            self.end_action(&id, ActionState::Open, ActionState::Expired, Some(result)).await;
        }
    }

    /// At the start: a card that ran when the daemon stopped has failed.
    async fn fail_interrupted_actions(&self) {
        let running: Vec<String> = self
            .actions
            .with(|cards| cards.iter().filter(|(_, action)| action.state == ActionState::Running).map(|(id, _)| id.clone()).collect())
            .await;
        for id in running {
            let error = "the daemon stopped while it ran".to_owned();
            let result = ActionResult { exit_code: None, output: None, error: Some(error), at: now_ms() };
            self.end_action(&id, ActionState::Running, ActionState::Failed, Some(result)).await;
        }
    }

    /// Forgets the cards a day past their `expiresAt` — the sweep deletes their nodes.
    async fn forget_actions(&self) {
        let now = now_ms();
        self.actions
            .with(|cards| {
                cards.retain(|id, action| {
                    let keep = action.state == ActionState::Running || action.expires_at + KEPT > now;
                    if !keep {
                        let _ = std::fs::remove_file(card_file(id));
                        let _ = std::fs::remove_file(script_file(id));
                    }
                    keep
                })
            })
            .await;
    }

    /// `action_status`: the card as its node holds it, from whichever Mac.
    pub(super) async fn action_status(&self, id: &str) -> Result<Value> {
        let action = self
            .firebase
            .get::<Action>(&format!("actions/{id}"))
            .await?
            .with_context(|| format!("no card {id}: none was made, or it is gone a day after it expired"))?;
        Ok(json!({
            "title": action.title,
            "mac": action.mac,
            "taskId": action.task_id,
            "state": action.state,
            "result": action.result,
            "expiresAt": action.expires_at,
        }))
    }
}

/// Runs the card's program — its script's copy for a script — as the daemon's child, with the fixed environment and
/// the inputs; killed with what it started after 10 minutes.
async fn execute(id: &str, action: &Action, values: &HashMap<String, String>) -> (ActionState, Option<ActionResult>) {
    let failed = |error: String| (ActionState::Failed, Some(ActionResult { exit_code: None, output: None, error: Some(error), at: now_ms() }));
    let program = match &action.run.script {
        Some(_) => script_file(id),
        None => super::expand(&action.run.program),
    };
    let args: Vec<String> = action
        .run
        .args
        .iter()
        .map(|arg| match arg {
            ActionArg::Value(value) if value.starts_with("~/") => super::expand(value).display().to_string(),
            ActionArg::Value(value) => value.clone(),
            ActionArg::Input(input) => values.get(input).cloned().unwrap_or_default(),
        })
        .collect();
    let home = crate::accounts::home();
    let user = std::env::var("USER")
        .ok()
        .or_else(|| home.file_name().map(|name| name.to_string_lossy().into_owned()))
        .unwrap_or_default();
    let mut command = tokio::process::Command::new(&program);
    command
        .args(&args)
        .current_dir(super::expand(&action.run.cwd))
        .env_clear()
        .env("HOME", &home)
        .env("USER", &user)
        .env("LOGNAME", &user)
        .env("TMPDIR", std::env::var("TMPDIR").unwrap_or_else(|_| "/tmp".to_owned()))
        .env("LANG", "en_US.UTF-8")
        .env("PATH", PATH)
        .env("OTTO_ACTION", id)
        .stdin(std::process::Stdio::null())
        .stdout(std::process::Stdio::piped())
        .stderr(std::process::Stdio::piped())
        .process_group(0)
        .kill_on_drop(true);
    for input in &action.inputs {
        command.env(format!("OTTO_INPUT_{}", input.id.to_ascii_uppercase()), values.get(&input.id).map(String::as_str).unwrap_or(""));
    }
    let mut child = match command.spawn() {
        Ok(child) => child,
        Err(error) => return failed(format!("it did not start: {error}")),
    };
    let output = Arc::new(std::sync::Mutex::new(Vec::new()));
    let readers = [
        child.stdout.take().map(|pipe| tokio::spawn(read_into(pipe, output.clone()))),
        child.stderr.take().map(|pipe| tokio::spawn(read_into(pipe, output.clone()))),
    ];
    let (exit_code, error) = match tokio::time::timeout(TIMEOUT, child.wait()).await {
        Ok(Ok(status)) => {
            use std::os::unix::process::ExitStatusExt;
            (status.code(), status.signal().map(|signal| format!("ended by signal {signal}")))
        }
        Ok(Err(error)) => (None, Some(format!("{error}"))),
        Err(_) => {
            if let Some(pid) = child.id() {
                let _ = std::process::Command::new("/bin/kill").args(["-KILL", &format!("-{pid}")]).status();
            }
            let _ = child.wait().await;
            (None, Some("killed after 10 minutes".to_owned()))
        }
    };
    for reader in readers.into_iter().flatten() {
        let abort = reader.abort_handle();
        if tokio::time::timeout(DRAIN, reader).await.is_err() {
            abort.abort();
        }
    }
    let output = tail(&output.lock().map(|bytes| bytes.clone()).unwrap_or_default());
    let state = if exit_code == Some(0) && error.is_none() { ActionState::Done } else { ActionState::Failed };
    let output = Some(output).filter(|output| !output.is_empty());
    (state, Some(ActionResult { exit_code, output, error, at: now_ms() }))
}

/// Appends what `pipe` gives to `output`, keeping about its last `MAX_OUTPUT` bytes.
async fn read_into(mut pipe: impl tokio::io::AsyncRead + Unpin, output: Arc<std::sync::Mutex<Vec<u8>>>) {
    let mut buffer = [0u8; 4096];
    while let Ok(read) = pipe.read(&mut buffer).await {
        if read == 0 {
            break;
        }
        let Ok(mut output) = output.lock() else { break };
        output.extend_from_slice(&buffer[..read]);
        if output.len() > 2 * MAX_OUTPUT {
            let cut = output.len() - MAX_OUTPUT;
            output.drain(..cut);
        }
    }
}

/// The last `MAX_OUTPUT` bytes as text, from a whole character.
fn tail(bytes: &[u8]) -> String {
    let bytes = &bytes[bytes.len().saturating_sub(MAX_OUTPUT)..];
    let text = String::from_utf8_lossy(bytes);
    text.trim_start_matches('\u{FFFD}').to_owned()
}

/// Expires the cards whose time passed and forgets the old ones; at the start fails those a stop cut off.
pub async fn keep(daemon: Arc<Daemon>) {
    use std::sync::atomic::Ordering;
    if !daemon.actions.cut_off.load(Ordering::Relaxed) {
        daemon.fail_interrupted_actions().await;
        daemon.actions.cut_off.store(true, Ordering::Relaxed);
    }
    daemon.serve_actions().await;
    let mut interval = tokio::time::interval(TICK);
    loop {
        interval.tick().await;
        daemon.expire_actions().await;
        daemon.forget_actions().await;
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::PathBuf;

    fn fixture(name: &str) -> Action {
        let path = PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("../docs/protocol/fixtures/actions").join(name);
        serde_json::from_slice(&std::fs::read(&path).unwrap()).unwrap()
    }

    fn request(value: Value) -> Request {
        serde_json::from_value(value).unwrap()
    }

    #[test]
    fn the_digest_is_the_fixtures() {
        for name in ["open-command.json", "open-script.json", "done.json", "failed.json"] {
            let action = fixture(name);
            assert_eq!(digest(&action), action.digest, "{name}");
        }
        let mut action = fixture("open-command.json");
        action.run.args.push(ActionArg::Value("--force".to_owned()));
        assert_ne!(digest(&action), action.digest, "an argument added changes it");
        let mut action = fixture("open-script.json");
        action.run.script.as_mut().unwrap().text.push_str("rm -rf ~\n");
        assert_ne!(digest(&action), action.digest, "the script's text is in it");
    }

    #[test]
    fn a_card_takes_text_and_choice_inputs_and_whole_arguments() {
        let (args, inputs, minutes) = shape(&request(json!({
            "title": "Tag", "purpose": "Tags it.", "program": "git",
            "args": ["tag", {"input": "version"}, {"value": "-m"}, {"input": "kind"}],
            "inputs": [
                {"id": "version", "label": "Version", "kind": "text", "placeholder": "2.4.0"},
                {"id": "kind", "label": "Kind", "kind": "choice", "options": ["fix", "feature"]}
            ]
        })))
        .unwrap();
        assert_eq!(args, vec![
            ActionArg::Value("tag".to_owned()),
            ActionArg::Input("version".to_owned()),
            ActionArg::Value("-m".to_owned()),
            ActionArg::Input("kind".to_owned()),
        ]);
        assert_eq!(inputs[1].options.as_deref(), Some(&["fix".to_owned(), "feature".to_owned()][..]));
        assert_eq!(minutes, 30);
    }

    #[test]
    fn a_card_is_refused_past_its_limits() {
        let refused = |value: Value| shape(&request(value)).unwrap_err().to_string();
        let base = |extra: Value| {
            let mut card = json!({ "title": "T", "purpose": "P", "program": "true" });
            card.as_object_mut().unwrap().extend(extra.as_object().unwrap().clone());
            card
        };
        assert!(refused(base(json!({ "title": "x".repeat(81) }))).contains("title"));
        let text = |id: &str, label: &str| json!({ "id": id, "label": label, "kind": "text" });
        for (id, label) in [("password", "Password"), ("value", "API key"), ("gitlab_token", "GitLab"), ("pin", "Code"), ("x", "Your passphrase")] {
            assert!(refused(base(json!({ "inputs": [text(id, label)] }))).contains("reads like a secret"), "{label}");
        }
        assert!(refused(base(json!({ "inputs": [{ "id": "s", "label": "S", "kind": "secret" }] }))).contains("sealed input"));
        assert!(refused(base(json!({ "inputs": (0..6).map(|n| text(&format!("i{n}"), "I")).collect::<Vec<_>>() }))).contains("at most 5"));
        assert!(refused(base(json!({ "inputs": [text("Bad", "B")] }))).contains("lowercase"));
        assert!(refused(base(json!({ "inputs": [text("a", "A"), text("a", "B")] }))).contains("twice"));
        assert!(refused(base(json!({ "inputs": [{ "id": "c", "label": "C", "kind": "choice", "options": ["one"] }] }))).contains("2 to 6"));
        assert!(refused(base(json!({ "args": [{ "input": "nope" }] }))).contains("names no input"));
        assert!(refused(base(json!({ "args": [1] }))).contains("a string or"));
        assert!(refused(base(json!({ "minutes": 1441 }))).contains("minutes"));
        // Words that only contain a secret's are fine.
        assert!(shape(&request(base(json!({ "inputs": [text("keyboard", "Keyboard layout"), text("spinner", "Spinner")] })))).is_ok());
    }

    #[test]
    fn values_must_fill_every_input_within_its_kind() {
        let action = fixture("open-command.json");
        let given = |value: Value| value.as_object().unwrap().clone();
        let ok = values(&action, &given(json!({ "version": "2.4.0", "notes": "Fixes" }))).unwrap();
        assert_eq!(ok["version"], "2.4.0");
        let error = |value: Value| values(&action, &given(value)).unwrap_err().to_string();
        assert!(error(json!({ "version": "2.4.0" })).contains("no value for Release notes"));
        assert!(error(json!({ "version": "2.4.0", "notes": "Other" })).contains("not one of its options"));
        assert!(error(json!({ "version": "2.4.0", "notes": "Fixes", "extra": "x" })).contains("no input extra"));
        assert!(error(json!({ "version": "x".repeat(2001), "notes": "Fixes" })).contains("at most 2000"));
    }

    #[test]
    fn a_program_is_found_on_the_path_and_a_script_is_read() {
        let found = resolve("true", None).unwrap();
        assert!(found.program == "/usr/bin/true" || found.program == "/bin/true", "{}", found.program);
        assert_eq!(found.cwd, "~");
        assert!(found.script.is_none());
        assert!(resolve("no-such-program-here", None).unwrap_err().to_string().contains("no program"));
        assert!(resolve("/etc/hosts", None).unwrap_err().to_string().contains("not an executable"));
        assert!(resolve("true", Some("/no/such/folder")).unwrap_err().to_string().contains("no folder"));
    }

    #[test]
    fn secret_words_are_whole_words_or_their_stems() {
        assert!(secret_like("API key"));
        assert!(secret_like("Access tokens"));
        assert!(secret_like("db_password"));
        assert!(!secret_like("Keyboard"));
        assert!(!secret_like("Version"));
        assert!(!secret_like("Spinning"));
    }

    #[test]
    fn a_card_s_push_opens_otto_s_chat_with_a_sound() {
        let card: Action =
            serde_json::from_str(include_str!("../../../docs/protocol/fixtures/actions/open-command.json")).unwrap();
        let push = action_push("-OfT1", &card, "Otto · Tag".to_owned());
        assert_eq!((push.route.as_deref(), push.quiet), (Some("otto://otto"), None));
        assert_eq!(push.expires_at, Some(card.expires_at.to_string()));
    }

    #[test]
    fn push_ids_are_time_ordered_and_firebase_shaped() {
        let first = push_id();
        std::thread::sleep(std::time::Duration::from_millis(2));
        let second = push_id();
        assert_eq!(first.len(), 20);
        assert!(first[..8] < second[..8]);
    }

    #[test]
    fn otto_hears_the_end_with_the_output_s_end() {
        let mut action = fixture("failed.json");
        let text = told("a1", &action);
        assert!(text.starts_with("The card «Disk report» (a1) on MacBook Pro ran: failed, exit 1."), "{text}");
        assert!(text.contains("Permission denied"));
        action.result.as_mut().unwrap().output = Some("x".repeat(5000));
        assert!(told("a1", &action).contains("Its output's end:"));
        action.state = ActionState::Declined;
        assert_eq!(told("a1", &action).lines().next().unwrap(), "The owner declined the card «Disk report» (a1) on MacBook Pro.");
    }
}
