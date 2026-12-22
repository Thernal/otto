//! The database of a computer with no Firebase: held in memory, empty at each start, answering as the Realtime Database
//! does, so nothing above it asks whether there is one. What has to outlive the daemon is in files of its own.

use super::Event;
use anyhow::{Result, bail};
use reqwest::Method;
use serde_json::{Map, Value, json};
use std::sync::Mutex;
use tokio::sync::mpsc;

#[derive(Default)]
pub(super) struct Memory(Mutex<Held>);

#[derive(Default)]
struct Held {
    tree: Value,
    /// The path each listener is on, and where its changes go.
    listeners: Vec<(String, mpsc::UnboundedSender<Event>)>,
}

impl Memory {
    /// What the REST API answers `method` on `path` with.
    pub(super) fn call(&self, method: &Method, path: &str, body: Value, shallow: bool) -> Result<Value> {
        let path = path.trim_matches('/');
        let mut held = self.0.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        match method.as_str() {
            "GET" => Ok(match find(&held.tree, path) {
                Value::Object(children) if shallow => {
                    children.keys().map(|key| (key.clone(), Value::Bool(true))).collect::<Map<_, _>>().into()
                }
                found => found.clone(),
            }),
            "PUT" => {
                held.set(path, body.clone());
                Ok(body)
            }
            "DELETE" => {
                held.set(path, Value::Null);
                Ok(Value::Null)
            }
            "PATCH" => {
                held.patch(path, &body);
                Ok(body)
            }
            "POST" => {
                let id = super::push_id();
                held.set(&joined(path, &id), body);
                Ok(json!({ "name": id }))
            }
            other => bail!("database: no {other}"),
        }
    }

    /// Every change under `path`, from the whole of it on.
    pub(super) fn listen(&self, path: &str) -> mpsc::UnboundedReceiver<Event> {
        let path = path.trim_matches('/');
        let (sender, receiver) = mpsc::unbounded_channel();
        let mut held = self.0.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        let _ = sender.send(Event::Put { path: "/".to_owned(), data: find(&held.tree, path).clone() });
        held.listeners.push((path.to_owned(), sender));
        receiver
    }
}

impl Held {
    fn set(&mut self, path: &str, value: Value) {
        write(&mut self.tree, path, pruned(value));
        self.tell(path, |tree, below| Event::Put { path: below, data: find(tree, path).clone() });
    }

    fn patch(&mut self, path: &str, value: &Value) {
        for (key, value) in value.as_object().into_iter().flatten() {
            write(&mut self.tree, &joined(path, key), pruned(value.clone()));
        }
        self.tell(path, |_, below| Event::Patch { path: below, data: value.clone() });
    }

    /// Tells the listeners of a change at `path`: one above it or on it hears `event` with the path below its own, one
    /// under it hears its whole node again.
    fn tell(&mut self, path: &str, event: impl Fn(&Value, String) -> Event) {
        let Self { tree, listeners } = self;
        listeners.retain(|(listened, sender)| {
            let sent = if let Some(below) = under(path, listened) {
                sender.send(event(tree, format!("/{below}")))
            } else if under(listened, path).is_some() {
                sender.send(Event::Put { path: "/".to_owned(), data: find(tree, listened).clone() })
            } else {
                return !sender.is_closed();
            };
            sent.is_ok()
        });
    }
}

/// What is left of `path` below `parent`, when it is at or under it.
fn under<'a>(path: &'a str, parent: &str) -> Option<&'a str> {
    if parent.is_empty() {
        return Some(path);
    }
    let rest = path.strip_prefix(parent)?;
    if rest.is_empty() { Some(rest) } else { rest.strip_prefix('/') }
}

fn joined(path: &str, key: &str) -> String {
    format!("{path}/{key}").trim_matches('/').to_owned()
}

/// `value` as the database keeps it: without its nulls and the objects they leave empty.
fn pruned(value: Value) -> Value {
    match value {
        Value::Object(children) => {
            let kept: Map<String, Value> =
                children.into_iter().map(|(key, child)| (key, pruned(child))).filter(|(_, child)| !child.is_null()).collect();
            if kept.is_empty() { Value::Null } else { Value::Object(kept) }
        }
        Value::Array(items) if items.is_empty() => Value::Null,
        other => other,
    }
}

pub(super) fn find<'a>(tree: &'a Value, path: &str) -> &'a Value {
    path.split('/').filter(|part| !part.is_empty()).fold(tree, |node, part| match node {
        Value::Array(items) => part.parse::<usize>().ok().and_then(|at| items.get(at)).unwrap_or(&Value::Null),
        node => &node[part],
    })
}

/// Puts `value` at `path`; null deletes, and a node left with no children goes with it, as in the database.
pub(super) fn write(node: &mut Value, path: &str, value: Value) {
    let path = path.trim_start_matches('/');
    if path.is_empty() {
        *node = value;
        return;
    }
    let (key, rest) = path.split_once('/').unwrap_or((path, ""));
    if let Value::Array(items) = node {
        let items = std::mem::take(items).into_iter().enumerate();
        *node = items.map(|(at, item)| (at.to_string(), item)).collect::<Map<_, _>>().into();
    } else if !node.is_object() {
        if value.is_null() {
            return;
        }
        *node = Value::Object(Default::default());
    }
    let Value::Object(children) = node else { return };
    let child = children.entry(key.to_owned()).or_insert(Value::Null);
    write(child, rest, value);
    if child.is_null() || child.as_object().is_some_and(|child| child.is_empty()) {
        children.remove(key);
    }
}

#[cfg(test)]
mod tests {
    use super::super::Firebase;
    use super::*;

    async fn heard(events: &mut mpsc::Receiver<Event>) -> (bool, String, Value) {
        let event = tokio::time::timeout(std::time::Duration::from_secs(2), events.recv()).await.expect("a change").unwrap();
        (matches!(event, Event::Put { .. }), event.path().to_owned(), event.data().clone())
    }

    #[tokio::test]
    async fn it_keeps_what_the_database_would() {
        let firebase = Firebase::in_memory(None);
        assert_eq!(firebase.get::<Value>("live/m1").await.unwrap(), None);
        firebase.put("live/m1/s1", &json!({ "state": "idle", "point": null, "tags": {} })).await.unwrap();
        firebase.patch("live/m1", &json!({ "s1/state": "done", "s2": { "state": "working" } })).await.unwrap();
        assert_eq!(firebase.get::<Value>("live/m1").await.unwrap(), Some(json!({ "s1": { "state": "done" }, "s2": { "state": "working" } })));
        assert_eq!(firebase.keys("live/m1").await.unwrap(), ["s1", "s2"]);
        let id = firebase.push("inbox/d1", &json!({ "text": "hi" })).await.unwrap();
        assert_eq!(firebase.get::<Value>(&format!("inbox/d1/{id}/text")).await.unwrap(), Some(json!("hi")));
        firebase.delete("live/m1/s1").await.unwrap();
        firebase.patch("live/m1", &json!({ "s2": null })).await.unwrap();
        assert_eq!(firebase.get::<Value>("live").await.unwrap(), None, "a node with no children left is gone");
        firebase.put("asks/a1", &json!({ "options": [{ "id": "yes" }, { "id": "no" }] })).await.unwrap();
        assert_eq!(firebase.get::<Value>("asks/a1/options/1/id").await.unwrap(), Some(json!("no")));
    }

    #[tokio::test]
    async fn a_listener_hears_the_changes_at_above_and_below_its_path() {
        let firebase = Firebase::in_memory(None);
        firebase.put("commands/m1/c0", &json!({ "name": "peek" })).await.unwrap();
        let mut events = firebase.listen("commands/m1");
        assert_eq!(heard(&mut events).await, (true, "/".to_owned(), json!({ "c0": { "name": "peek" } })));
        firebase.put("commands/m10/c9", &json!({ "name": "another computer's" })).await.unwrap();
        firebase.put("commands/m1/c1", &json!({ "name": "send" })).await.unwrap();
        assert_eq!(heard(&mut events).await, (true, "/c1".to_owned(), json!({ "name": "send" })));
        firebase.patch("commands/m1/c1", &json!({ "state": "done" })).await.unwrap();
        assert_eq!(heard(&mut events).await, (false, "/c1".to_owned(), json!({ "state": "done" })));
        firebase.delete("commands/m1/c1").await.unwrap();
        assert_eq!(heard(&mut events).await, (true, "/c1".to_owned(), Value::Null));
        firebase.patch("", &json!({ "commands": null })).await.unwrap();
        assert_eq!(heard(&mut events).await, (true, "/".to_owned(), Value::Null));
        assert_eq!(firebase.open_streams(), 1);
        assert!(firebase.listens()[0].connected);
        drop(events);
        while firebase.open_streams() > 0 {
            tokio::task::yield_now().await;
        }
        assert!(firebase.listens().is_empty());
    }
}
