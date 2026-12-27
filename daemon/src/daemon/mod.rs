//! `otto daemon`: the only Firebase client on the Mac. Serves the local socket, decides pairings and sweeps
//! what nobody collected.

pub mod assistant;
mod about;
mod adb;
mod agent;
mod agreements;
mod answer;
mod ask;
mod background;
mod body;
mod builds;
mod closed;
mod command;
mod discover;
mod ending;
mod failure;
mod finish;
mod folders;
mod glance;
mod handover;
mod history;
mod hosts;
mod health;
mod hook;
mod limits;
mod live;
mod load;
mod local;
mod local_otto;
mod mac;
mod manager;
mod network;
mod note;
mod numbers;
mod outbox;
mod lease;
mod link;
mod outage;
pub mod outgoing;
mod pairing;
mod people;
mod point;
mod relay;
mod screen;
pub(crate) mod seal;
mod route;
mod secret;
mod servers;
mod settings;
mod spend;
mod silence;
mod slash;
mod state;
mod stop;
mod stuck;
mod supervise;
mod sweep;
mod switch;
mod system;
mod tabs;
mod tasks;
mod todo;
mod transcribe;
mod transcript;
mod trust;
mod tts;
pub mod upload;
mod phone_upload;
mod updates;
mod voice;
mod watch;

pub use about::About;
pub use assistant::{Entry as ChatEntry, Live};
pub use limits::{midnight, today};
pub use settings::{Worktrees, settings};
pub use live::home_relative;
pub use state::{Item, Since, Src};
pub use switch::quoted;
pub use tts::mms_script;
pub use adb::binary as adb_binary;

use ask::Session;
use supervise::supervise;
use crate::firebase::{Firebase, Urgency};
use crate::log::{log, now_ms};
use crate::protocol::{Device, InboxKind, InboxMessage, Push, PushKind};
use crate::socket::{Connection, DeviceEntry, MacEntry, Reply, Request};
use anyhow::{Context, Result, bail};
use serde_json::Value;
use std::collections::BTreeMap;
use std::os::unix::fs::PermissionsExt;
use std::sync::Arc;
use tokio::net::{UnixListener, UnixStream};
use tokio::signal::unix::{SignalKind, signal};

/// How long `otto hook PermissionRequest` waits for the daemon: the longest ask it opens — Claude's question —
/// and a margin for its pushes.
pub const ASK_WAIT: std::time::Duration = ask::QUESTION_LIFETIME.saturating_add(std::time::Duration::from_secs(30));
/// How long `otto hook Stop` waits for the daemon: the reply's ask, and the same margin.
pub const REPLY_WAIT: std::time::Duration = stop::LIFETIME.saturating_add(std::time::Duration::from_secs(30));
/// How many of the last messages `otto chat` gets before the new ones.
const CHAT_BACKLOG: usize = 30;

/// What became of a message sent to every paired device.
#[derive(Debug, Default)]
pub(super) struct Delivered {
    /// The devices whose inbox has it.
    sent: usize,
    /// The inbox writes and the pushes that failed.
    failed: Vec<DeviceFailure>,
}

#[derive(Debug)]
pub(super) struct DeviceFailure {
    device_id: String,
    name: String,
    error: anyhow::Error,
}

impl Delivered {
    fn fail(&mut self, device_id: &str, name: &str, error: anyhow::Error) {
        self.failed.push(DeviceFailure { device_id: device_id.to_owned(), name: name.to_owned(), error });
    }

    fn failures(&self) -> String {
        let line = |failure: &DeviceFailure| format!("{} ({}): {:#}", failure.name, failure.device_id, failure.error);
        self.failed.iter().map(line).collect::<Vec<_>>().join("; ")
    }

    /// The line `otto notify` and `otto note` answer with.
    fn summary(&self) -> String {
        let sent = format!("sent to {} device(s)", self.sent);
        if self.failed.is_empty() { sent } else { format!("{sent}; failed: {}", self.failures()) }
    }
}

pub struct Daemon {
    firebase: Firebase,
    /// What the desktop app reads over `subscribe`: this computer's items from here, the others' from the mirror.
    state: Arc<state::State>,
    pairings: pairing::Pairings,
    mac: mac::ThisMac,
    asks: ask::OpenAsks,
    /// The asks the desktop on this computer answers in memory (`answer`).
    desk: ask::DeskAnswers,
    stopped: stop::Stopped,
    retries: failure::Retries,
    /// Turns a network drop broke, waiting for the network.
    outages: outage::Outages,
    sessions: live::Sessions,
    /// Held while a window is opened on a session in the background.
    attaching: tokio::sync::Mutex<()>,
    limits: limits::Reported,
    taken: command::Taken,
    /// The commands relayed to other computers whose results are awaited.
    relayed: relay::Waiting,
    /// The results of commands the database has not taken yet.
    outbox: outbox::Outbox,
    calls: note::ToolCalls,
    /// The desktop windows open here, which bring tabs to the front and close them.
    windows: tabs::Windows,
    started_at: i64,
    assistant: assistant::Assistant,
    tasks: tasks::Tasks,
    /// Workers launched here whose session has not reported yet.
    launches: assistant::start::Launches,
    /// What the next `otto assistant host` runs.
    host_command: tokio::sync::Mutex<Option<assistant::HostCommand>>,
    leases: lease::Leases,
    secrets: secret::Secrets,
    /// This Mac's keys: they sign its relays, and the phone pins them when it pairs here.
    seal: seal::Seal,
    /// The phones and the computers this one obeys: kept here, not read from the database.
    trust: trust::Trust,
    /// The other people who may ask this computer for work, and the computers of others this one may ask.
    people: people::People,
    hosts: hosts::Hosts,
    /// The phone on USB that adb loses: what the last looks saw, the restarts.
    adb: tokio::sync::Mutex<adb::State>,
    /// What agents are opened and closed with on this computer.
    host: agent::Host,
    /// One agent opens at a time, so two starts see each other; and the folders being cloned.
    opening: tokio::sync::Mutex<()>,
    cloning: std::sync::Mutex<std::collections::HashSet<std::path::PathBuf>>,
    /// The agents whose work is being moved to another alias.
    moving: switch::Moving,
    closed: closed::Closed,
    /// Which of the words an agent gets are the owner's own (`manager`).
    seen: manager::Seen,
    /// The points agents hold, the starts waiting for them, `/load`.
    load: load::Loads,
    /// The agents' panes someone watches.
    screens: screen::Screens,
}

impl Daemon {
    /// A daemon on `firebase` with nothing started and nothing read from the disk.
    #[cfg(test)]
    pub(crate) fn for_test(firebase: Firebase, mac_id: &str) -> Arc<Self> {
        Arc::new(Self {
            firebase,
            state: state::State::new(mac_id),
            pairings: Default::default(),
            mac: mac::ThisMac::for_test(mac_id),
            asks: Default::default(),
            desk: Default::default(),
            stopped: Default::default(),
            retries: Default::default(),
            outages: Default::default(),
            sessions: {
                static RUN: std::sync::atomic::AtomicUsize = std::sync::atomic::AtomicUsize::new(0);
                let run = RUN.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
                live::Sessions::at(crate::paths::config_dir().join(format!("sessions-{run}.json")))
            },
            attaching: Default::default(),
            limits: Default::default(),
            taken: {
                static RUN: std::sync::atomic::AtomicUsize = std::sync::atomic::AtomicUsize::new(0);
                let run = RUN.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
                command::Taken::at(crate::paths::config_dir().join(format!("commands-seen-{run}.json")))
            },
            relayed: Default::default(),
            outbox: {
                static RUN: std::sync::atomic::AtomicUsize = std::sync::atomic::AtomicUsize::new(0);
                let run = RUN.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
                outbox::Outbox::at(crate::paths::config_dir().join(format!("results-pending-{run}.json")))
            },
            calls: Default::default(),
            windows: Default::default(),
            started_at: now_ms(),
            assistant: Default::default(),
            tasks: Default::default(),
            launches: Default::default(),
            host_command: Default::default(),
            leases: Default::default(),
            secrets: Default::default(),
            seal: seal::testing::seal(mac_id),
            trust: {
                static RUN: std::sync::atomic::AtomicUsize = std::sync::atomic::AtomicUsize::new(0);
                let run = RUN.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
                // As an Otto that ran before: it trusts what the test's database holds, from when it first asks.
                trust::Trust::at(crate::paths::config_dir().join(format!("trusted-{run}.json")), true)
            },
            people: people::People::for_test(),
            hosts: hosts::Hosts::for_test(),
            adb: Default::default(),
            host: Default::default(),
            opening: Default::default(),
            cloning: Default::default(),
            moving: Default::default(),
            seen: Default::default(),
            screens: {
                static RUN: std::sync::atomic::AtomicUsize = std::sync::atomic::AtomicUsize::new(0);
                let run = RUN.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
                let kept = crate::paths::config_dir().join(format!("screens-{run}.json"));
                screen::Screens::at(kept, std::time::Duration::from_secs(20), std::time::Duration::from_millis(500))
            },
            load: load::Loads::at({
                static RUN: std::sync::atomic::AtomicUsize = std::sync::atomic::AtomicUsize::new(0);
                let run = RUN.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
                crate::paths::config_dir().join(format!("load-{run}.json"))
            }),
            closed: closed::Closed::at({
                static RUN: std::sync::atomic::AtomicUsize = std::sync::atomic::AtomicUsize::new(0);
                let run = RUN.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
                crate::paths::config_dir().join(format!("archive-{run}"))
            }),
        })
    }
}

/// `~` at the start of `path` as the home directory.
pub fn expand(path: &str) -> std::path::PathBuf {
    match path.strip_prefix('~') {
        Some(rest) => crate::accounts::home().join(rest.trim_start_matches('/')),
        None => std::path::PathBuf::from(path),
    }
}

/// The names in `/macs` and `/devices`, for a default name to differ from; none when they cannot be read.
async fn other_names(firebase: &Firebase) -> Vec<String> {
    let mut names = Vec::new();
    if let Ok(Some(macs)) = firebase.get::<BTreeMap<String, crate::protocol::Mac>>("macs").await {
        names.extend(macs.into_values().map(|mac| mac.name));
    }
    if let Ok(Some(devices)) = firebase.get::<BTreeMap<String, Device>>("devices").await {
        names.extend(devices.into_values().map(|device| device.name));
    }
    names
}

pub async fn run() -> Result<()> {
    crate::log::log_panics();
    // Before the first line, so a log already full starts anew.
    crate::log::rotate_own(&crate::paths::daemon_log());
    let firebase = Firebase::connect().await?;
    let socket = crate::paths::socket();
    if UnixStream::connect(&socket).await.is_ok() {
        bail!("a daemon is already listening on {}", socket.display());
    }
    if let Some(directory) = socket.parent() {
        std::fs::create_dir_all(directory)?;
    }
    let _ = std::fs::remove_file(&socket);
    let listener = UnixListener::bind(&socket).with_context(|| format!("binding {}", socket.display()))?;
    std::fs::set_permissions(&socket, std::fs::Permissions::from_mode(0o600))?;
    log!(
        "daemon: listening on {}{}",
        socket.display(),
        match () {
            () if firebase.is_emulator() => " (database emulator)",
            () if firebase.is_off() => " (no Firebase: this computer alone)",
            () => "",
        }
    );

    // A first start makes a default name no other device of the owner has: read theirs before.
    let taken = if mac::ThisMac::nameless() { other_names(&firebase).await } else { Vec::new() };
    let mac = mac::ThisMac::load(&taken)?;
    let daemon = Arc::new(Daemon {
        firebase,
        state: state::State::new(&mac.id),
        pairings: Default::default(),
        mac,
        asks: Default::default(),
        desk: Default::default(),
        stopped: Default::default(),
        retries: Default::default(),
        outages: Default::default(),
        sessions: Default::default(),
        attaching: Default::default(),
        limits: Default::default(),
        taken: Default::default(),
        relayed: Default::default(),
        outbox: Default::default(),
        calls: Default::default(),
        windows: Default::default(),
        started_at: now_ms(),
        assistant: Default::default(),
        tasks: Default::default(),
        launches: Default::default(),
        host_command: Default::default(),
        leases: Default::default(),
        secrets: Default::default(),
        seal: seal::Seal::new(seal::keychain()),
        trust: Default::default(),
        people: Default::default(),
        hosts: Default::default(),
        adb: Default::default(),
        host: Default::default(),
        opening: Default::default(),
        cloning: Default::default(),
        moving: Default::default(),
        closed: Default::default(),
        seen: Default::default(),
        load: Default::default(),
        screens: Default::default(),
    });
    log!("daemon: this computer is {} ({})", daemon.mac.id, daemon.mac.name());
    // Before `/macs` is written, so it carries the keys from the start.
    let loading = daemon.clone();
    tokio::task::spawn_blocking(move || loading.seal.load(&loading.mac.id)).await?;
    local::start(&daemon);
    let firebase = daemon.firebase.clone();
    supervise("stream count", move || local::count_streams(firebase.clone()));
    let log = crate::paths::daemon_log();
    supervise("log rotation", move || rotate_log(log.clone()));
    daemon.keep_running("registration", mac::keep_registered);
    let adopting = daemon.clone();
    supervise::supervise_until_done("trust", move || trust::adopt(adopting.clone()));
    daemon.keep_running("pairing", pairing::watch);
    daemon.keep_running("invitations", people::watch_invitations);
    daemon.keep_running("requests", people::watch_requests);
    daemon.keep_running("live", live::keep);
    daemon.keep_running("archive", closed::keep);
    // Panes a watch left narrow when the daemon last stopped, before a new watch can come.
    daemon.clear_screens().await;
    daemon.keep_running("commands", command::listen);
    daemon.keep_running("results", outbox::keep);
    let asking = daemon.clone();
    supervise::supervise_until_done("orphaned asks", move || ask::drop_orphans(asking.clone()));
    daemon.keep_running("sweep", sweep::every_hour);
    daemon.keep_running("relay", relay::listen);
    if daemon.assistant.is_local() {
        let daemon = daemon.clone();
        tokio::spawn(async move {
            if let Err(error) = daemon.retire_home_fields().await {
                log!("assistant: /assistant's own fields: {error:#}");
            }
        });
    }
    if daemon.assistant.is_here() {
        daemon.keep_running("assistant", assistant::run);
        daemon.keep_running("assistant clock", assistant::clock);
        daemon.keep_running("assistant events", assistant::pace);
    } else {
        // An Otto this computer ran before and runs no longer is not shown.
        let daemon = daemon.clone();
        tokio::spawn(async move {
            if let Err(error) = daemon.retire_assistant().await {
                log!("assistant: removing this computer's old node: {error:#}");
            }
        });
    }
    daemon.keep_running("leases", lease::keep);
    daemon.keep_running("resources", lease::publish);
    daemon.keep_running("load", load::keep);
    daemon.keep_running("builds", builds::keep);
    daemon.keep_running("silence", silence::watch);
    daemon.keep_running("finish", finish::watch);
    daemon.keep_running("stuck", stuck::watch);
    daemon.keep_running("token expiry", secret::watch_tokens);
    // What is the computer's own is the first Otto's to look after.
    let is_first = crate::paths::instance().is_none();
    if is_first {
        daemon.keep_running("adb", adb::watch);
    }
    link::start(&daemon).await;
    daemon.keep_running("task sweep", tasks::keep_swept);
    daemon.keep_running("health", health::keep);
    if is_first {
        daemon.keep_running("updates", updates::keep);
    }

    let mut terminate = signal(SignalKind::terminate())?;
    loop {
        tokio::select! {
            accepted = listener.accept() => {
                match accepted {
                    Ok((stream, _)) => {
                        let daemon = daemon.clone();
                        tokio::spawn(async move { daemon.handle(Connection::new(stream)).await });
                    }
                    // Too many open files, say: it passes, and the daemon stays. The wait keeps it from spinning.
                    Err(error) => {
                        log!("socket: accepting: {error}");
                        tokio::time::sleep(std::time::Duration::from_secs(1)).await;
                    }
                }
            }
            _ = tokio::signal::ctrl_c() => break,
            _ = terminate.recv() => break,
        }
    }
    let _ = std::fs::remove_file(&socket);
    daemon.stop_screens().await;
    log!("daemon: stopped");
    Ok(())
}

/// How often the log's size is looked at.
const LOG_LOOK: std::time::Duration = std::time::Duration::from_secs(60);

async fn rotate_log(log: std::path::PathBuf) {
    loop {
        tokio::time::sleep(LOG_LOOK).await;
        crate::log::rotate_own(&log);
    }
}

impl Daemon {
    /// Runs `task` on this daemon under a supervisor.
    fn keep_running<T>(self: &Arc<Self>, name: &'static str, task: fn(Arc<Daemon>) -> T)
    where
        T: std::future::Future<Output = ()> + Send + 'static,
    {
        let daemon = self.clone();
        supervise::supervise(name, move || task(daemon.clone()));
    }

    /// One client's connection, from its request to its end: the Unix socket's, or the loopback link's once its token
    /// was checked (`link.rs`).
    pub(crate) async fn handle(self: &Arc<Self>, mut connection: Connection) {
        let request = match connection.request().await {
            Ok(request) => request,
            Err(error) => {
                log!("socket: {error:#}");
                return;
            }
        };
        // The host and the chat stream on the connection; they take it whole.
        if let Request::AssistantHost { running, tmux } = request {
            // A host still running Claude Code is a window's, whichever way Otto runs now: told to leave if not.
            let windowed = self.assistant.config.as_ref().is_some_and(assistant::Config::windowed);
            let served = if windowed || running {
                self.serve_window_host(connection, running, tmux).await
            } else {
                self.serve_host(connection).await
            };
            if let Err(error) = served {
                log!("assistant host: {error:#}");
            }
            return;
        }
        if let Err(error) = self.serve(request, &mut connection).await {
            log!("socket: {error:#}");
            let message = crate::log::redact(&format!("{error:#}")).into_owned();
            let _ = connection.reply(&Reply::Error { message }).await;
        }
    }

    /// The title of the task whose thread a chat entry is in.
    async fn task_title(&self, entry: &ChatEntry) -> Option<String> {
        self.tasks.get(entry.task_id.as_deref()?).await.map(|task| task.title)
    }
}

impl Daemon {
    async fn serve(self: &Arc<Self>, request: Request, connection: &mut Connection) -> Result<()> {
        match request {
            Request::AssistantHost { .. } => bail!("the host is served apart"),
            Request::Tell { text, task_id, source, session_id, attachments, reply_to, profile } => {
                // A local Otto's chat is this Mac's own: `otto chat` and the desktop app write to it, and `otto send`
                // goes on to the home Otto, as from a computer with none.
                let own = self.assistant.is_local() && local_otto::OWN_SOURCES.contains(&source.as_str());
                let manager = if own { relay::Manager::Here } else { self.manager_of(task_id.as_deref()).await? };
                let message = match manager {
                    relay::Manager::Here => {
                        let mut text = text;
                        for attachment in &attachments {
                            text.push_str(&relay::describe(attachment, None));
                        }
                        let reply = reply_to.and_then(|reply| {
                            crate::protocol::ReplyTo::new(&reply.message_id, &reply.text, &reply.author, reply.task_id.as_deref())
                        });
                        let id = self.tell(&text, task_id, &source, session_id.as_deref(), reply, profile.as_deref()).await?;
                        format!("sent to Otto ({id})")
                    }
                    relay::Manager::There { mac_id, mac } => {
                        self.send_to_assistant((mac_id, mac), text, task_id, session_id, attachments).await?
                    }
                    relay::Manager::Nowhere => bail!("Otto runs on no computer yet (`otto assistant enable`)"),
                };
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Join { link, name } => self.join(&link, &name, connection).await,
            Request::Hosts { forget } => {
                let message = self.hosts_list(forget.as_deref())?;
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::AskComputer { computer, command, words, params } => {
                let (id, name) = self.ask_host(&computer, &command, &words, params).await?;
                connection.reply(&Reply::Asked { id, computer: name }).await
            }
            Request::ComputerAnswer { id } => {
                let message = tokio::select! {
                    answer = self.host_answer(&id) => answer?,
                    () = connection.closed() => return Ok(()),
                };
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Upload { name, data } => {
                let date = chrono::Local::now().format("%Y-%m-%d").to_string();
                let path = upload::store(&upload::root(), &date, &name, &data)?;
                let file = path.file_name().map(|file| file.to_string_lossy().into_owned()).unwrap_or_default();
                let path = path.to_string_lossy().into_owned();
                log!("upload: {name} stored as {date}/{file}");
                let attachment = crate::protocol::Attachment {
                    name: file,
                    kind: crate::protocol::AttachmentKind::File,
                    path: Some(path.clone()),
                    release: None,
                    package_name: None,
                    data: None,
                };
                connection.reply(&Reply::Uploaded { path, attachment }).await
            }
            Request::Attach { name, data, title, task_id, source, project, role, session_id } => {
                let attach = outgoing::Attach { name, data, title, task_id, source, project, role, session_id };
                let message = self.attach(attach).await?;
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Chat { live } => {
                use tokio::sync::broadcast::error::RecvError;
                if !self.assistant.is_here() {
                    bail!("Otto does not run on this Mac; `otto send` reaches it");
                }
                let mut added = self.assistant.archive.added.subscribe();
                let mut changes = self.assistant.live.subscribe();
                if live {
                    for live in self.live_snapshot().await {
                        connection.reply(&Reply::Live { live }).await?;
                    }
                }
                let (recent, _) = self.assistant.archive.page(None, Some(CHAT_BACKLOG), None);
                for entry in recent {
                    let task = self.task_title(&entry).await;
                    connection.reply(&Reply::Chat { entry: Box::new(entry), task }).await?;
                }
                loop {
                    tokio::select! {
                        entry = added.recv() => match entry {
                            Ok(entry) => {
                                let task = self.task_title(&entry).await;
                                connection.reply(&Reply::Chat { entry: Box::new(entry), task }).await?;
                            }
                            Err(RecvError::Lagged(_)) => continue,
                            Err(RecvError::Closed) => return Ok(()),
                        },
                        change = changes.recv(), if live => match change {
                            Ok(live) => connection.reply(&Reply::Live { live }).await?,
                            Err(RecvError::Lagged(_)) => continue,
                            Err(RecvError::Closed) => return Ok(()),
                        },
                        () = connection.closed() => return Ok(()),
                    }
                }
            }
            Request::Permission { id, allow } => {
                let message = self.answer_permission(&id, allow).await?;
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Tool { name, args } => {
                let value = self.tool(&name, &args).await?;
                connection.reply(&Reply::Done { message: value.to_string(), queued: None }).await
            }
            Request::Assistant { action } => {
                let message = match action.as_str() {
                    "status" => self.assistant_status().await,
                    "rotate" | "renew" => {
                        self.renew_assistant();
                        "renewing: Otto writes its handoff, then a new session starts".to_owned()
                    }
                    "interrupt" => {
                        self.interrupt_assistant().await?;
                        "interrupted".to_owned()
                    }
                    "restart" => {
                        self.stop_assistant();
                        "restarting the session".to_owned()
                    }
                    action => bail!("no action {action}: status, renew, interrupt, restart"),
                };
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Lease { action, kind, holder, id, task, cwd, project } => {
                let message = self.lease(&action, &kind, &holder, id.as_deref(), lease::Who { task, cwd, project }).await?;
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Watch => self.watch(connection).await,
            Request::Subscribe { topics, since } => self.subscribe(connection, topics, since).await,
            Request::Answer { ask_id, answer } => {
                let (message, queued) = self.answer_ask(&ask_id, &answer).await?;
                connection.reply(&Reply::Done { message, queued: Some(queued) }).await
            }
            Request::Command { name, args } => {
                let output = self.socket_command(&name, args).await?;
                let message = output.filter(|output| !output.is_empty()).unwrap_or_else(|| command::done_line(&name));
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Doctor => {
                let message = self.adb_health().await;
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Resources => {
                let resources = self.resources().await;
                connection.reply(&Reply::Resources { resources }).await
            }
            Request::Panes => {
                let panes = self.sessions.panes().await;
                connection.reply(&Reply::Panes { panes }).await
            }
            Request::Secret { action, names, command, holder } => self.secret(&action, names, &command, &holder, connection).await,
            Request::Pair { new_owner } => self.pair(new_owner, connection).await,
            Request::Devices => {
                let devices = self.devices().await?;
                let devices = devices.into_iter().map(|(id, device)| DeviceEntry { id, device }).collect();
                connection.reply(&Reply::Devices { devices }).await
            }
            Request::Unpair { device_id } => {
                let message = self.unpair_device(&device_id).await?;
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Name => connection.reply(&Reply::Done { message: self.mac.name(), queued: None }).await,
            Request::Rename { name } => {
                let message = self.rename_this(&name).await?;
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Macs => {
                let macs: BTreeMap<String, crate::protocol::Mac> = self.firebase.get("macs").await?.unwrap_or_default();
                let macs = macs
                    .into_iter()
                    .map(|(id, mac)| MacEntry { this: id == self.mac.id, id, mac })
                    .collect();
                connection.reply(&Reply::Macs { macs }).await
            }
            Request::RemoveMac { mac_id } => {
                let message = self.forget_computer(&mac_id).await?;
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Trust { kid } => {
                let message = self.trust_command(kid.trim()).await?;
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Seal { action } => {
                let status = match action.as_str() {
                    "show" => self.seal.status(),
                    "rotate" => {
                        let daemon = self.clone();
                        let rotated = tokio::task::spawn_blocking(move || daemon.seal.rotate(&daemon.mac.id)).await?;
                        if rotated.is_ok() {
                            self.register().await;
                        }
                        rotated
                    }
                    action => bail!("no action {action}: show, rotate"),
                };
                let reply = match status {
                    Ok(keys) => Reply::Keys { keys: Some(keys), reason: None },
                    Err(reason) => Reply::Keys { keys: None, reason: Some(reason) },
                };
                connection.reply(&reply).await
            }
            Request::Notify { session_id, account_id, alias, project, title, text } => {
                let message = InboxMessage {
                    kind: InboxKind::Notification,
                    mac_id: self.mac.id.clone(),
                    mac: self.mac.name(),
                    session_id,
                    account_id,
                    alias,
                    project,
                    title,
                    text,
                    status: None,
                    voice_text: None,
                    failure: None,
                    message_id: None,
                    role: None,
                    task_id: None,
                    about_task_id: None,
                    file: None,
                    reply_to: None,
                    profile: None,
                    say: None,
                    quiet: false,
                    created_at: now_ms(),
                };
                let delivered = self.deliver(&message, true).await?;
                connection.reply(&Reply::Done { message: delivered.summary(), queued: None }).await
            }
            Request::Note { tool_use_id, session_id, alias, account_id, cwd, project, title, text } => {
                let caller = note::Caller { tool_use_id, session_id, alias, account_id, cwd, project };
                let delivered = self.note(caller, title, text).await?;
                connection.reply(&Reply::Done { message: delivered.summary(), queued: None }).await
            }
            Request::Tabs { tool_use_id, session_id, role, call } => {
                let called = self.calls.session_of(tool_use_id.as_deref()).await;
                let asker = tabs::Asker { session_id: called.unwrap_or(session_id), is_otto: role.as_deref() == Some("assistant") };
                let message = self.tabs(asker, call).await?;
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Window => self.window(connection).await,
            Request::TabDone { id, problem } => {
                self.windows.answered(id, problem);
                connection.reply(&Reply::Done { message: "heard".to_owned(), queued: None }).await
            }
            Request::Say { session_id, status, about } => {
                let message = self.say_status(&session_id, status, about.as_deref()).await?;
                connection.reply(&Reply::Done { message, queued: None }).await
            }
            Request::Hook { event, alias, account_id, project, input, attended, tmux, task, role, about } => {
                // Otto's own session: in its window, its hooks are how the daemon hears it (`assistant::window`); under
                // `stream` its permissions come over stdio, and its turns are the chat.
                if role.as_deref() == Some("assistant") {
                    let output = match &self.assistant.config {
                        Some(config) if config.windowed() => self.window_hook(&event, input, connection.closed()).await?,
                        _ => None,
                    };
                    let _ = connection.reply(&Reply::Hook { output }).await;
                    return Ok(());
                }
                let session = Session { about, ..hook::session(alias, account_id, project, &input) };
                let output = self.hook(&event, session, input, attended, tmux, task, connection.closed()).await?;
                // A hook that went away (Esc, out of time) has nobody to read its answer.
                let _ = connection.reply(&Reply::Hook { output }).await;
                Ok(())
            }
            Request::Status { alias, account_id, project, input, tmux, about, role } => {
                let session = Session { about, ..hook::session(alias, account_id, project, &input) };
                // Otto's status line, in its window: Otto's context, never an agent of the owner's.
                if role.as_deref() == Some("assistant") {
                    if self.assistant.config.as_ref().is_some_and(assistant::Config::windowed) {
                        self.window_status_line(&input).await;
                    }
                    self.report_limits(&session.account_id, &input["rate_limits"]);
                    return connection.reply(&Reply::Done { message: String::new(), queued: None }).await;
                }
                self.track_status(&session, &input, tmux).await;
                self.report_limits(&session.account_id, &input["rate_limits"]);
                connection.reply(&Reply::Done { message: String::new(), queued: None }).await
            }
        }
    }

    /// The paired devices this Otto can read: one it cannot — a newer app's — is left out, and said once.
    async fn devices(&self) -> Result<BTreeMap<String, Device>> {
        static UNREAD: std::sync::Mutex<std::collections::BTreeSet<String>> = std::sync::Mutex::new(std::collections::BTreeSet::new());
        let entries: BTreeMap<String, Value> = self.firebase.get("devices").await?.unwrap_or_default();
        let read = entries.into_iter().filter_map(|(id, entry)| match serde_json::from_value::<Device>(entry) {
            Ok(device) => Some((id, device)),
            Err(error) => {
                if UNREAD.lock().unwrap_or_else(std::sync::PoisonError::into_inner).insert(id.clone()) {
                    log!("devices: {id} left out, it does not read: {error}");
                }
                None
            }
        });
        Ok(read.collect())
    }

    /// Writes `message` to every paired device's inbox, and pushes it with `notify`: titled with where it is from,
    /// its status over its words (`glance`). One device's failure does not stop the others: the failures come back
    /// with the count. An error when no device got the message. A local Otto's message, or its worker's, goes to no
    /// inbox: a push with its status alone (`local_otto`).
    async fn deliver(&self, message: &InboxMessage, notify: bool) -> Result<Delivered> {
        if let Some(glance) = self.kept_local(message).await {
            return self.status_push(glance, notify).await;
        }
        let devices = self.devices().await?;
        let otto_session = self.assistant.session_id().await;
        let live = self.sessions.get(&message.session_id).await.map(|known| known.live);
        let landed = route::inbox(message, otto_session.as_deref(), live.as_ref());
        let title = Some(message.title.trim().to_owned()).filter(|title| !title.is_empty());
        let (body, detail) = glance::body_and_detail(message.status.as_deref(), &message.text);
        let mut delivered = Delivered::default();
        for (device_id, device) in &devices {
            let id = match self.firebase.push(&format!("inbox/{device_id}"), message).await {
                Ok(id) => id,
                Err(error) => {
                    log!("inbox of {device_id} ({}): {error:#}", device.name);
                    delivered.fail(device_id, &device.name, error);
                    continue;
                }
            };
            delivered.sent += 1;
            if !notify {
                continue;
            }
            let push = Push {
                kind: PushKind::Inbox,
                id,
                session_id: Some(message.session_id.clone()).filter(|s| !s.is_empty()),
                ask_kind: None,
                options: None,
                title: title.clone(),
                body: Some(body.clone()),
                detail: detail.clone(),
                expires_at: None,
                mac_id: Some(message.mac_id.clone()),
                inbox_kind: Some(message.kind),
                task_id: message.task_id.clone(),
                profile: message.profile.clone(),
                quiet: landed.silence(),
                route: landed.route.clone(),
            };
            if let Err(error) = self.firebase.push_device(device_id, device, &push, Urgency::Normal).await {
                delivered.fail(device_id, &device.name, error);
            }
        }
        if delivered.sent == 0 && !delivered.failed.is_empty() {
            bail!("delivered to no device: {}", delivered.failures());
        }
        Ok(delivered)
    }

    /// An agent's place, `Project/part`, as its tab and its pushes name it.
    pub(super) async fn place_of(&self, session_id: &str, project: &str) -> String {
        let live = self.sessions.held(session_id).await.map(|known| known.live);
        glance::place(live.as_ref(), project)
    }
}
