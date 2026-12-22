//! Tasks (`docs/protocol` → `/tasks`): the pieces of work Otto runs, each with its workers — Claude Code sessions,
//! on this Mac or another. Kept by the assistant's daemon in `~/.config/otto/tasks.json` and mirrored to `/tasks`,
//! which the phone reads. A worker is linked to its task by `OTTO_TASK` in its environment, which its hooks carry.

use super::Daemon;
use crate::log::{log, now_ms};
use crate::protocol::{LiveState, Task, TaskState, TaskWorker};
use anyhow::{Context, Result};
use serde::{Deserialize, Serialize};
use std::collections::{BTreeMap, HashMap};
use tokio::sync::Mutex;

/// A finished task stays in `/tasks` this long; the phone keeps its own copy.
const KEPT: i64 = 7 * 24 * 60 * 60 * 1000;

#[derive(Default, Serialize, Deserialize)]
struct Stored {
    tasks: BTreeMap<String, Task>,
    /// `{ sessionId: taskId }`.
    sessions: HashMap<String, String>,
    /// `{ taskId: step }`: what Otto does once the task's worker reports done — the daemon wakes it then, instead of
    /// closing the task itself. The daemon's alone, not in `/tasks`.
    #[serde(default, skip_serializing_if = "BTreeMap::is_empty")]
    next: BTreeMap<String, String>,
}

#[derive(Default)]
pub struct Tasks {
    stored: Mutex<Option<Stored>>,
    /// `{ taskId: asks }`: the asks of a task open on this Mac now.
    asks: Mutex<HashMap<String, usize>>,
    /// `{ actionId: taskId }`: the action cards of a task not ended yet, on whichever Mac.
    cards: Mutex<HashMap<String, String>>,
    /// Where it is kept, when not the default (a test's).
    at: Option<std::path::PathBuf>,
}

fn path() -> std::path::PathBuf {
    crate::paths::config_dir().join("tasks.json")
}

/// The stored tasks; a file that does not parse is moved aside, never reset in place.
fn load(path: &std::path::Path) -> Stored {
    let bytes = match std::fs::read(path) {
        Ok(bytes) => bytes,
        Err(error) => {
            if error.kind() != std::io::ErrorKind::NotFound {
                log!("tasks: {} is not read: {error}", path.display());
            }
            return Stored::default();
        }
    };
    match serde_json::from_slice(&bytes) {
        Ok(stored) => stored,
        Err(error) => {
            match crate::paths::set_aside(path) {
                Some(aside) => log!("tasks: {} does not parse ({error}); moved to {}", path.display(), aside.display()),
                None => log!("tasks: {} does not parse ({error}); it could not be moved aside", path.display()),
            }
            Stored::default()
        }
    }
}

impl Tasks {
    fn file(&self) -> std::path::PathBuf {
        self.at.clone().unwrap_or_else(path)
    }

    /// Reads without writing: the file is never touched.
    async fn read<T>(&self, look: impl FnOnce(&Stored) -> T) -> T {
        let mut stored = self.stored.lock().await;
        look(stored.get_or_insert_with(|| load(&self.file())))
    }

    /// Changes the data and writes the file only when the change altered it.
    async fn with<T>(&self, change: impl FnOnce(&mut Stored) -> T) -> T {
        let file = self.file();
        let mut stored = self.stored.lock().await;
        let stored = stored.get_or_insert_with(|| load(&file));
        let before = serde_json::to_vec_pretty(&*stored).ok();
        let result = change(stored);
        if let Ok(json) = serde_json::to_vec_pretty(&*stored)
            && before.as_deref() != Some(json.as_slice())
            && let Err(error) = crate::paths::write_atomic(&file, &json)
        {
            log!("tasks: {} is not written: {error}", file.display());
        }
        result
    }

    pub async fn get(&self, id: &str) -> Option<Task> {
        self.read(|stored| stored.tasks.get(id).cloned()).await
    }

    pub async fn all(&self) -> BTreeMap<String, Task> {
        self.read(|stored| stored.tasks.clone()).await
    }

    /// Sets the step Otto takes once the task's worker reports done; empty clears it.
    pub async fn set_next(&self, task_id: &str, step: &str) {
        let step = step.trim().to_owned();
        self.with(|stored| match step.is_empty() {
            true => stored.next.remove(task_id),
            false => stored.next.insert(task_id.to_owned(), step),
        })
        .await;
    }

    /// The step Otto set for the task's done, if any.
    pub async fn next_of(&self, task_id: &str) -> Option<String> {
        self.read(|stored| stored.next.get(task_id).cloned()).await
    }

    /// The task's workbench directory, if it has one: it is part of a multi-step plan.
    pub async fn workbench_of(&self, task_id: &str) -> Option<String> {
        self.read(|stored| stored.tasks.get(task_id).and_then(|task| task.workbench.clone())).await
    }

    /// Takes that step: it is handed to Otto once.
    pub async fn take_next(&self, task_id: &str) -> Option<String> {
        self.with(|stored| stored.next.remove(task_id)).await
    }

    /// The task a session works for.
    pub async fn of_session(&self, session_id: &str) -> Option<String> {
        self.read(|stored| stored.sessions.get(session_id).cloned()).await
    }

    /// What of the task waits on the owner: its open asks and its cards not ended.
    async fn open_asks(&self, id: &str) -> usize {
        let asks = self.asks.lock().await.get(id).copied().unwrap_or_default();
        asks + self.cards.lock().await.values().filter(|task| task.as_str() == id).count()
    }
}

/// The state a task shows. Otto's own, except that a task it has not queued or closed waits while the owner is
/// needed — its `waitingOn`, a worker waiting, an ask open or an action card not ended — and runs otherwise.
fn derived(task: &Task, open_asks: usize) -> TaskState {
    match task.state {
        TaskState::Running | TaskState::Waiting => {
            let waits = task.waiting_on.is_some()
                || open_asks > 0
                || task.workers.values().any(|worker| worker.state.waits());
            if waits { TaskState::Waiting } else { TaskState::Running }
        }
        state => state,
    }
}

impl Daemon {
    pub(super) async fn create_task(&self, title: String, project: Option<String>, profile: Option<String>, workbench: Option<String>) -> Result<String> {
        let now = now_ms();
        let task = Task {
            mac_id: Some(self.mac.id.clone()),
            title,
            project,
            state: TaskState::Queued,
            summary: None,
            waiting_on: None,
            workers: BTreeMap::new(),
            workbench,
            profile,
            created_at: now,
            updated_at: now,
        };
        let id = super::state::push_id();
        if let Err(error) = self.keep_task(&id, Some(&task)).await {
            self.publish_local("tasks", None, &id, None);
            return Err(error);
        }
        self.tasks.with(|stored| stored.tasks.insert(id.clone(), task)).await;
        log!("tasks: {id} created");
        Ok(id)
    }

    /// Applies `change` to the task, settles its state and writes it; fails on an unknown task.
    pub(super) async fn update_task(&self, id: &str, change: impl FnOnce(&mut Task)) -> Result<Task> {
        let open_asks = self.tasks.open_asks(id).await;
        let mac_id = self.mac.id.clone();
        let task = self
            .tasks
            .with(|stored| {
                let task = stored.tasks.get_mut(id)?;
                change(task);
                task.mac_id = Some(mac_id);
                if matches!(task.state, TaskState::Done | TaskState::Failed) {
                    task.waiting_on = None;
                }
                task.state = derived(task, open_asks);
                task.updated_at = now_ms();
                Some(task.clone())
            })
            .await
            .with_context(|| format!("no task {id}"))?;
        self.keep_task(id, Some(&task)).await?;
        Ok(task)
    }

    /// The task in the store and `/tasks`, or gone from both (`None`). A local Otto's tasks are this Mac's alone: the
    /// store only, which the desktop and `otto dashboard` read here.
    async fn keep_task(&self, id: &str, task: Option<&Task>) -> Result<()> {
        if self.assistant.is_local() {
            self.publish_local("tasks", None, id, task.map(serde_json::to_value).transpose()?);
            return Ok(());
        }
        self.store("tasks", None, id, &format!("tasks/{id}"), task).await
    }

    /// Links the session to the task, as a worker on `mac_id`; a running task's state follows its workers.
    pub(super) async fn link_worker(&self, task_id: &str, session_id: &str, worker: TaskWorker) -> Result<()> {
        self.tasks.with(|stored| stored.sessions.insert(session_id.to_owned(), task_id.to_owned())).await;
        self.update_task(task_id, |task| {
            task.workers.insert(session_id.to_owned(), worker);
            if task.state == TaskState::Queued {
                task.state = TaskState::Running;
            }
        })
        .await?;
        Ok(())
    }

    /// A worker's state changed: the task's follows (`derived`).
    pub(super) async fn worker_state(&self, session_id: &str, state: LiveState, last_line: Option<String>) {
        let Some(task_id) = self.tasks.of_session(session_id).await else { return };
        let result = self
            .update_task(&task_id, |task| {
                if let Some(worker) = task.workers.get_mut(session_id) {
                    worker.state = state;
                    worker.typing = state == LiveState::Working;
                    if last_line.is_some() {
                        worker.last_line = last_line;
                    }
                }
            })
            .await;
        if let Err(error) = result {
            log!("tasks: {task_id}: {error:#}");
        }
    }

    /// Whether a task's worker on this Mac writes its answer now, as its hooks say (`TaskWorker::typing`): its task
    /// is written only when that changed — once at its turn's start; its end goes with `worker_state`.
    pub(super) async fn worker_typing(&self, session_id: &str, typing: bool) {
        let Some(task_id) = self.tasks.of_session(session_id).await else { return };
        let changed = self.tasks.get(&task_id).await.and_then(|task| task.workers.get(session_id).map(|worker| worker.typing != typing));
        if changed != Some(true) {
            return;
        }
        let result = self
            .update_task(&task_id, |task| {
                if let Some(worker) = task.workers.get_mut(session_id) {
                    worker.typing = typing;
                }
            })
            .await;
        if let Err(error) = result {
            log!("tasks: {task_id}: {error:#}");
        }
    }

    /// The task a session works for: the one its hooks named (`OTTO_TASK`), else the one Otto linked it to.
    pub(super) async fn task_of(&self, session_id: &str) -> Option<String> {
        if let Some(task) = self.sessions.get(session_id).await.and_then(|known| known.task) {
            return Some(task);
        }
        if self.assistant.is_here() { self.tasks.of_session(session_id).await } else { None }
    }

    /// An ask of the task opened or closed on this Mac: the task's state follows. Only Otto's Mac keeps tasks; an
    /// ask on another Mac shows through its worker's state.
    pub(super) async fn task_ask(&self, task_id: &str, opened: bool) {
        if !self.assistant.is_here() {
            return;
        }
        {
            let mut asks = self.tasks.asks.lock().await;
            let count = asks.entry(task_id.to_owned()).or_default();
            *count = if opened { *count + 1 } else { count.saturating_sub(1) };
            if *count == 0 {
                asks.remove(task_id);
            }
        }
        if let Err(error) = self.update_task(task_id, |_| {}).await {
            log!("tasks: {task_id}: {error:#}");
        }
    }

    /// An action card of the task made (`opened`), or ended: a card not ended keeps the task waiting. Only a card
    /// counted here is let go, so the end of one made without Otto changes nothing.
    pub(super) async fn task_card(&self, task_id: &str, action_id: &str, opened: bool) {
        if !self.assistant.is_here() {
            return;
        }
        let changed = {
            let mut cards = self.tasks.cards.lock().await;
            if opened { cards.insert(action_id.to_owned(), task_id.to_owned()).is_none() } else { cards.remove(action_id).is_some() }
        };
        if changed && let Err(error) = self.update_task(task_id, |_| {}).await {
            log!("tasks: {task_id}: {error:#}");
        }
    }

    /// Drops the tasks finished more than a week ago from `/tasks` and from the store.
    pub(super) async fn sweep_tasks(&self) {
        let now = now_ms();
        let old: Vec<String> = self
            .tasks
            .with(|stored| {
                let old: Vec<String> = stored
                    .tasks
                    .iter()
                    .filter(|(_, task)| matches!(task.state, TaskState::Done | TaskState::Failed))
                    .filter(|(_, task)| task.updated_at + KEPT < now)
                    .map(|(id, _)| id.clone())
                    .collect();
                for id in &old {
                    stored.tasks.remove(id);
                    stored.next.remove(id);
                }
                stored.sessions.retain(|_, task| !old.contains(task));
                old
            })
            .await;
        for id in old {
            if let Err(error) = self.keep_task(&id, None).await {
                log!("tasks: deleting {id}: {error:#}");
            }
        }
    }
}

/// Sweeps the tasks every hour.
pub async fn keep_swept(daemon: std::sync::Arc<Daemon>) {
    loop {
        daemon.sweep_tasks().await;
        tokio::time::sleep(std::time::Duration::from_secs(60 * 60)).await;
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn task(state: TaskState, waiting_on: Option<&str>, workers: &[LiveState]) -> Task {
        let workers = workers
            .iter()
            .enumerate()
            .map(|(i, state)| {
                let worker = TaskWorker { mac_id: String::new(), alias: String::new(), project: String::new(), state: *state, last_line: None, typing: false };
                (format!("s{i}"), worker)
            })
            .collect();
        Task {
            mac_id: None,
            title: String::new(),
            project: None,
            state,
            summary: None,
            waiting_on: waiting_on.map(str::to_owned),
            workers,
            workbench: None,
            profile: None,
            created_at: 0,
            updated_at: 0,
        }
    }

    #[test]
    fn a_question_to_the_owner_outlives_a_worker_s_change() {
        // Otto asked the owner; its worker went idle meanwhile: still waiting.
        assert_eq!(derived(&task(TaskState::Waiting, Some("which branch"), &[LiveState::Idle]), 0), TaskState::Waiting);
        assert_eq!(derived(&task(TaskState::Running, Some("which branch"), &[LiveState::Working]), 0), TaskState::Waiting);
    }

    #[test]
    fn a_task_waits_while_a_worker_waits_or_an_ask_is_open_and_runs_otherwise() {
        assert_eq!(derived(&task(TaskState::Running, None, &[LiveState::Working, LiveState::Permission]), 0), TaskState::Waiting);
        assert_eq!(derived(&task(TaskState::Running, None, &[LiveState::Idle]), 1), TaskState::Waiting);
        assert_eq!(derived(&task(TaskState::Waiting, None, &[LiveState::Idle]), 0), TaskState::Running);
    }

    #[test]
    fn otto_s_queued_and_closed_states_stand() {
        assert_eq!(derived(&task(TaskState::Queued, None, &[]), 2), TaskState::Queued);
        assert_eq!(derived(&task(TaskState::Done, None, &[LiveState::Permission]), 0), TaskState::Done);
        assert_eq!(derived(&task(TaskState::Failed, None, &[]), 1), TaskState::Failed);
    }

    fn rig(name: &str) -> std::path::PathBuf {
        let directory = std::env::temp_dir().join(format!("otto-tasks-{name}-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&directory);
        std::fs::create_dir_all(&directory).unwrap();
        directory
    }

    #[tokio::test]
    async fn a_truncated_tasks_file_is_moved_aside_not_reset() {
        let directory = rig("truncated");
        let file = directory.join("tasks.json");
        std::fs::write(&file, r#"{"tasks":{"t1":{"title":"x""#).unwrap();
        let tasks = Tasks { at: Some(file.clone()), ..Default::default() };
        assert!(tasks.all().await.is_empty());
        let aside: Vec<_> = std::fs::read_dir(&directory)
            .unwrap()
            .filter_map(|entry| entry.ok()?.file_name().into_string().ok())
            .filter(|name| name.starts_with("tasks.json.corrupt-"))
            .collect();
        assert_eq!(aside.len(), 1, "{aside:?}");
        assert!(!file.exists(), "the broken file stays only under its new name");
        assert_eq!(std::fs::read_to_string(directory.join(&aside[0])).unwrap(), r#"{"tasks":{"t1":{"title":"x""#);
    }

    #[tokio::test]
    async fn get_and_all_do_not_touch_the_file() {
        let directory = rig("mtime");
        let file = directory.join("tasks.json");
        std::fs::write(&file, r#"{"tasks":{},"sessions":{}}"#).unwrap();
        let past = std::time::SystemTime::now() - std::time::Duration::from_secs(3600);
        std::fs::File::options().write(true).open(&file).unwrap().set_modified(past).unwrap();
        let before = std::fs::metadata(&file).unwrap().modified().unwrap();
        let tasks = Tasks { at: Some(file.clone()), ..Default::default() };
        assert!(tasks.get("t1").await.is_none());
        assert!(tasks.all().await.is_empty());
        assert!(tasks.next_of("t1").await.is_none());
        assert_eq!(std::fs::metadata(&file).unwrap().modified().unwrap(), before);
        // A change that changes nothing writes nothing either; one that changes something does.
        tasks.set_next("t1", "").await;
        assert_eq!(std::fs::metadata(&file).unwrap().modified().unwrap(), before);
        tasks.set_next("t1", "close it").await;
        assert_ne!(std::fs::metadata(&file).unwrap().modified().unwrap(), before);
    }

}
