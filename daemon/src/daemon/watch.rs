//! The desktop app's older feed and its one write. `watch` streams the nodes the phone reads (`macs`, `assistant`,
//! `tasks`, `asks`, `actions`, `live`, `limits`, `resources`) — each as one JSON value, put together from the local
//! store (`state.rs`), so it opens no Firebase listener of its own; a change reaches the watcher 250 ms after it,
//! once for a burst. `answer` is the desktop's one write: an ask's answer, with this Mac's `macId`. Run and decline
//! of cards stay the phone's.

use super::Daemon;
use super::state::{Item, Msg};
use crate::log::{log, now_ms};
use crate::socket::{Connection, Reply};
use crate::protocol::{AskAnswer, Command};
use anyhow::{Context, Result, bail};
use serde_json::{Map, Value, json};
use std::collections::BTreeMap;
use std::time::Duration;
use tokio::time::Instant;

/// The nodes a watcher gets.
pub const NODES: [&str; 8] = ["macs", "assistant", "tasks", "asks", "actions", "live", "limits", "resources"];
const DEBOUNCE: Duration = Duration::from_millis(250);

/// A node as the database holds it, put together from the store's items of its topic; null when there are none.
fn tree_of(node: &str, items: Vec<Item>) -> Value {
    // One node, as these builds know it: the newest of the items given.
    if node == "assistant" {
        return items.into_iter().max_by_key(|item| item.at).map_or(Value::Null, |item| item.value);
    }
    let mut tree = Value::Null;
    for item in items {
        let path = match &item.mac_id {
            Some(mac_id) if node == "live" => format!("{mac_id}/{}", item.key),
            _ => item.key,
        };
        apply(&mut tree, &path, &item.value, false);
    }
    tree
}

/// Applies one of the event stream's `put` (the data replaces what is at `path`) or `patch` (its keys replace the
/// children of `path`) to `tree`. A null removes; the objects that empties go with it, as Firebase holds no empty one.
pub fn apply(tree: &mut Value, path: &str, data: &Value, patch: bool) {
    let segments: Vec<&str> = path.split('/').filter(|segment| !segment.is_empty()).collect();
    match (patch, data.as_object()) {
        (true, Some(children)) => {
            for (key, child) in children {
                let mut below = segments.clone();
                below.push(key);
                set(tree, &below, child);
            }
        }
        _ => set(tree, &segments, data),
    }
}

fn set(node: &mut Value, path: &[&str], data: &Value) {
    let Some((key, rest)) = path.split_first() else {
        *node = clean(data);
        return;
    };
    if !node.is_object() {
        *node = Value::Object(Map::new());
    }
    let Value::Object(children) = node else { return };
    let child = children.entry((*key).to_owned()).or_insert(Value::Null);
    set(child, rest, data);
    if child.is_null() {
        children.remove(*key);
    }
    if children.is_empty() {
        *node = Value::Null;
    }
}

/// `data` without its nulls and the empty objects they leave.
fn clean(data: &Value) -> Value {
    match data {
        Value::Object(children) => {
            let kept: Map<String, Value> =
                children.iter().map(|(key, child)| (key.clone(), clean(child))).filter(|(_, child)| !child.is_null()).collect();
            if kept.is_empty() { Value::Null } else { Value::Object(kept) }
        }
        other => other.clone(),
    }
}

/// How long the desktop's `answer` waits to hear whether Firebase took it; past it, it says `queued`.
const ANSWER_ACK: Duration = Duration::from_secs(5);

/// Why `ask` (the node's value, none when it is gone) takes no answer at `now`.
fn open_check(ask: Option<&Value>, ask_id: &str, now: i64) -> Result<()> {
    let Some(ask) = ask else { bail!("no ask {ask_id}: it is closed or gone") };
    if ask.get("answer").is_some_and(|answer| !answer.is_null()) {
        bail!("ask {ask_id} is answered already");
    }
    if ask.get("expiresAt").and_then(Value::as_i64).is_some_and(|expires| expires <= now) {
        bail!("ask {ask_id} has expired");
    }
    Ok(())
}

/// The answer node for the desktop's `answer`: its `optionId`, `text` or `answers`, this Mac, the time.
fn answer_node(mac_id: &str, answer: &Value, now: i64) -> Result<Value> {
    let mut node = json!({ "macId": mac_id, "answeredAt": now });
    let mut given = false;
    for key in ["optionId", "text", "answers"] {
        if let Some(value) = answer.get(key).filter(|value| !value.is_null()) {
            let fits = match key {
                "answers" => value.as_array().is_some_and(|all| all.iter().all(Value::is_string)),
                _ => value.is_string(),
            };
            if !fits {
                bail!("the answer's {key} is not {}", if key == "answers" { "a list of strings" } else { "a string" });
            }
            node[key] = value.clone();
            given = true;
        }
    }
    if !given {
        bail!("the answer says none of optionId, text, answers");
    }
    Ok(node)
}

impl Daemon {
    /// `{"op":"watch"}`: every node once, then each again when it changes, until the client goes.
    pub(super) async fn watch(&self, connection: &mut Connection) -> Result<()> {
        let topics = NODES.iter().map(|node| (*node).to_owned()).collect();
        // Subscribed before the first read, so no change falls between.
        let (subscription, _) = self.state.subscribe(Some(topics), None);
        let mut sent: BTreeMap<&str, Value> = BTreeMap::new();
        let mut changed: Vec<&str> = NODES.to_vec();
        loop {
            for node in NODES.iter().filter(|node| changed.contains(node)) {
                let mut items = self.state.items(node);
                // These builds know one Otto: this computer's, when it has one.
                let own = |item: &Item| item.mac_id.as_deref() == Some(self.mac.id.as_str());
                if *node == "assistant" && items.iter().any(own) {
                    items.retain(own);
                }
                let value = tree_of(node, items);
                if sent.get(node) != Some(&value) {
                    connection.reply(&Reply::Node { node: (*node).to_owned(), value: value.clone() }).await?;
                    sent.insert(node, value);
                }
            }
            changed.clear();
            let mut message = tokio::select! {
                () = connection.closed() => return Ok(()),
                message = subscription.next() => Some(message),
            };
            let burst = Instant::now() + DEBOUNCE;
            while let Some(next) = message {
                match next {
                    Msg::Change(change) => changed.extend(NODES.iter().find(|node| **node == change.item.topic)),
                    Msg::Snapshot { .. } => changed.extend(NODES),
                }
                message = tokio::time::timeout_at(burst, subscription.next()).await.ok();
            }
        }
    }

    /// `{"op":"answer",…}`: the desktop's answer to an ask. One a hook of this computer waits on is answered in memory
    /// first, so the session goes on whatever the network does; Firebase gets it as the ask closes (`close_ask`), and
    /// `queued` says it has not yet. Another computer's ask is answered there (`askAnswer` by `/relay`), only while it
    /// is open. The first answer wins; a later one is told so.
    pub(super) async fn answer_ask(&self, ask_id: &str, answer: &Value) -> Result<(String, bool)> {
        if ask_id.is_empty() || ask_id.contains(['/', '.', '#', '$', '[', ']']) {
            bail!("{ask_id:?} is no ask id");
        }
        let now = now_ms();
        let node = answer_node(&self.mac.id, answer, now)?;
        if let Some(told) = self.desk.resolve(ask_id, serde_json::from_value(node.clone())?) {
            log!("asks: {ask_id} answered from the desktop app");
            return match tokio::time::timeout(ANSWER_ACK, told).await {
                Ok(Ok(stored)) => Ok((format!("answered {ask_id}"), !stored)),
                Ok(Err(_)) => bail!("ask not found"),
                Err(_) => Ok((format!("answered {ask_id}"), true)),
            };
        }
        let ask: Option<Value> = self.firebase.get(&format!("asks/{ask_id}")).await?;
        open_check(ask.as_ref(), ask_id, now)?;
        let mac_id = ask.as_ref().and_then(|ask| ask.get("macId")).and_then(Value::as_str).unwrap_or_default();
        if mac_id.is_empty() || mac_id == self.mac.id {
            bail!("ask not found");
        }
        let mut args = answer.as_object().cloned().unwrap_or_default();
        args.insert("askId".to_owned(), ask_id.into());
        self.relay_command(mac_id, "askAnswer", args).await?;
        log!("asks: {ask_id} answered from the desktop app, at its computer");
        Ok((format!("answered {ask_id}"), false))
    }

    /// `askAnswer`: a paired phone's or desktop's answer, by its signed command (`from`), or by the desktop of the
    /// trusted computer `desk`. Handed to the hook waiting on the ask, or refused: it was answered, or ended.
    pub(super) fn answer_by_command(&self, ask_id: &str, args: &Map<String, Value>, from: Option<&Command>, desk: Option<&str>) -> Result<()> {
        let node = answer_node(desk.unwrap_or(&self.mac.id), &Value::Object(args.clone()), now_ms())?;
        let mut answer: AskAnswer = serde_json::from_value(node)?;
        if let Some(command) = from {
            answer.device_id = Some(command.device_id.clone());
            answer.mac_id = None;
        }
        self.desk.resolve(ask_id, answer).context("the ask was answered already, or ended")?;
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::super::state::Src;
    use super::*;

    fn applied(tree: Value, path: &str, data: Value, patch: bool) -> Value {
        let mut tree = tree;
        apply(&mut tree, path, &data, patch);
        tree
    }

    #[test]
    fn the_stores_items_make_the_node_the_database_holds() {
        let tree = json!({"m1": {"s1": {"state": "idle"}}, "m2": {"s2": {"state": "working"}}});
        let items = |topic: &str, tree: &Value| -> Vec<Item> {
            super::super::local::items_of(topic, tree)
                .into_iter()
                .enumerate()
                .map(|(at, (mac_id, key, value))| Item { topic: topic.to_owned(), mac_id, key, value, src: Src::Remote, at: at as i64 })
                .collect()
        };
        assert_eq!(tree_of("live", items("live", &tree)), tree);
        let asks = json!({"k1": {"macId": "m1"}, "k2": {"kind": "question"}});
        assert_eq!(tree_of("asks", items("asks", &asks)), asks);
        let assistant = json!({"macId": "m1", "state": "idle"});
        assert_eq!(tree_of("assistant", items("assistant", &assistant)), assistant);
        assert_eq!(tree_of("macs", Vec::new()), Value::Null);
    }

    #[tokio::test]
    async fn watch_serves_the_store_with_no_database() {
        use tokio::io::{AsyncBufReadExt as _, BufReader};
        let daemon = Daemon::for_test(crate::firebase::Firebase::unreachable(), "m1");
        daemon.publish_local("live", Some("m1"), "s1", Some(json!({"state": "idle"})));
        let (daemon_end, client_end) = tokio::net::UnixStream::pair().unwrap();
        let serving = daemon.clone();
        let served = tokio::spawn(async move { serving.watch(&mut Connection::new(daemon_end)).await });
        let (reader, _writer) = client_end.into_split();
        let mut lines = BufReader::new(reader).lines();
        let mut next = async || -> Value {
            let line = tokio::time::timeout(Duration::from_secs(2), lines.next_line()).await.expect("a line").unwrap().unwrap();
            serde_json::from_str(&line).unwrap()
        };
        for node in NODES {
            let line = next().await;
            assert_eq!((line["reply"].as_str(), line["node"].as_str()), (Some("node"), Some(node)));
            assert_eq!(line["value"].is_null(), node != "live", "{line}");
        }
        daemon.publish_local("live", Some("m1"), "s1", None);
        let line = next().await;
        assert_eq!(line["node"], "live");
        assert!(line["value"].is_null(), "{line}");
        assert_eq!(daemon.firebase.open_streams(), 0);
        served.abort();
    }

    #[test]
    fn a_put_at_the_root_replaces_the_node() {
        assert_eq!(applied(json!({"a": 1}), "/", json!({"b": 2}), false), json!({"b": 2}));
        assert_eq!(applied(json!({"a": 1}), "/", Value::Null, false), Value::Null);
        assert_eq!(applied(Value::Null, "/", json!({"x": {"y": 1}}), false), json!({"x": {"y": 1}}));
    }

    #[test]
    fn a_put_below_sets_one_child_and_makes_the_path() {
        assert_eq!(applied(json!({"a": {"b": 1}}), "/a/c", json!(2), false), json!({"a": {"b": 1, "c": 2}}));
        assert_eq!(applied(Value::Null, "/ask1/answer", json!({"x": 1}), false), json!({"ask1": {"answer": {"x": 1}}}));
    }

    #[test]
    fn a_null_removes_and_empties_go_with_it() {
        assert_eq!(applied(json!({"a": {"b": 1}, "c": 3}), "/a/b", Value::Null, false), json!({"c": 3}));
        assert_eq!(applied(json!({"a": {"b": 1}}), "/a", Value::Null, false), Value::Null);
        assert_eq!(applied(json!({"a": 1}), "/", json!({"a": null, "b": {"c": null}}), false), Value::Null);
    }

    #[test]
    fn a_patch_replaces_the_given_children_only() {
        assert_eq!(applied(json!({"a": {"x": 1, "y": 2}}), "/a", json!({"y": 3, "z": 4}), true), json!({"a": {"x": 1, "y": 3, "z": 4}}));
        assert_eq!(applied(json!({"a": 1, "b": 2}), "/", json!({"a": null}), true), json!({"b": 2}));
        assert_eq!(applied(Value::Null, "/", json!({"a": 1}), true), json!({"a": 1}));
    }

    #[test]
    fn a_child_that_is_not_an_object_gives_way_to_the_path() {
        assert_eq!(applied(json!({"a": 5}), "/a/b", json!(1), false), json!({"a": {"b": 1}}));
    }

    #[test]
    fn a_field_the_daemon_does_not_know_is_kept() {
        let tree = applied(Value::Null, "/", json!({"t1": {"title": "T", "newField": [1, 2]}}), false);
        assert_eq!(tree["t1"]["newField"], json!([1, 2]));
    }

    #[test]
    fn an_ask_takes_an_answer_only_while_open() {
        let now = 1_000;
        let open = json!({"kind": "permission", "expiresAt": 2_000});
        assert!(open_check(Some(&open), "a1", now).is_ok());
        let missing = open_check(None, "a1", now).unwrap_err().to_string();
        assert!(missing.contains("no ask a1"), "{missing}");
        let answered = json!({"expiresAt": 2_000, "answer": {"macId": "m", "answeredAt": 1}});
        assert!(open_check(Some(&answered), "a1", now).unwrap_err().to_string().contains("answered already"));
        let expired = json!({"expiresAt": 1_000});
        assert!(open_check(Some(&expired), "a1", now).unwrap_err().to_string().contains("expired"));
    }

    #[test]
    fn the_answer_names_this_mac_and_the_time() {
        let node = answer_node("m1", &json!({"optionId": "allow", "deviceId": "ignored"}), 5).unwrap();
        assert_eq!(node, json!({"macId": "m1", "answeredAt": 5, "optionId": "allow"}));
        let node = answer_node("m1", &json!({"answers": ["a", "b"]}), 5).unwrap();
        assert_eq!(node["answers"], json!(["a", "b"]));
        assert!(answer_node("m1", &json!({}), 5).is_err());
        assert!(answer_node("m1", &json!({"text": 3}), 5).is_err());
        assert!(answer_node("m1", &json!({"answers": [1]}), 5).is_err());
    }
}
