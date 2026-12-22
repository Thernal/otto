//! The local link's two halves around `state.rs`: the writers' one call (`store`: the store first, Firebase after) and
//! the stream (`subscribe`), and the Firebase mirror that feeds the store with the other computers' items.

use super::Daemon;
use super::supervise::supervise;
use super::state::{Item, Msg, Since, Src, Start, State, TOPICS};
use super::watch::apply;
use crate::firebase::{Event, Firebase};
use crate::log::log;
use crate::socket::{Connection, Reply};
use anyhow::{Result, bail};
use serde::Serialize;
use serde_json::Value;
use std::sync::Arc;
use std::time::Duration;

/// The count of open Firebase streams is logged this often: Spark allows 100 connections for all of them.
const COUNT_EVERY: Duration = Duration::from_secs(10 * 60);
/// A `ping` this often, so a silent line is a dead one.
const PING: Duration = Duration::from_secs(5);
/// The mirror folds a burst of events into one pass.
const SETTLE: Duration = Duration::from_millis(50);

impl Daemon {
    /// One call for a change of this computer's: sets (`Some`) or removes (`None`) the item in the store at once — the
    /// desktop sees it before Firebase answers — then writes `path` in Firebase (a put, a delete). A failed Firebase
    /// write is returned and never undoes or holds the store.
    pub(super) async fn store<T: Serialize + ?Sized>(
        &self,
        topic: &str,
        mac_id: Option<&str>,
        key: &str,
        path: &str,
        value: Option<&T>,
    ) -> Result<()> {
        let json = match value {
            Some(value) => Some(serde_json::to_value(value)?),
            None => None,
        };
        self.state.set(topic, mac_id, key, json, Src::Local);
        match value {
            Some(value) => self.firebase.put(path, value).await,
            None => self.firebase.delete(path).await,
        }
    }

    /// A patch of an item's fields in the store, when it is held (else the mirror brings it).
    pub(super) fn merge_local(&self, topic: &str, mac_id: Option<&str>, key: &str, update: &Value) {
        let Some(Value::Object(mut held)) = self.state.get(topic, mac_id, key) else { return };
        if let Value::Object(update) = update {
            held.extend(update.clone());
        }
        self.publish_local(topic, mac_id, key, Some(Value::Object(held)));
    }

    /// Drops a forgotten computer's items from the store.
    pub(super) fn forget_local(&self, mac_id: &str) {
        for topic in super::sweep::COMPUTER_NODES.iter().filter(|node| TOPICS.contains(node)) {
            for item in self.state.items(topic) {
                if item.mac_id.as_deref() == Some(mac_id) {
                    self.publish_local(topic, Some(mac_id), &item.key, None);
                }
            }
        }
    }

    /// The store only, for a change whose Firebase write the caller makes itself.
    pub(super) fn publish_local(&self, topic: &str, mac_id: Option<&str>, key: &str, value: Option<Value>) {
        self.state.set(topic, mac_id, key, value, Src::Local);
    }

    /// `{"op":"subscribe","topics":[…],"since":{…}}`: `hello`, a `snapshot` (or the changes after `since`), then each
    /// `change` at once and a `ping` every 5 s, until the client goes.
    pub(super) async fn subscribe(&self, connection: &mut Connection, topics: Option<Vec<String>>, since: Option<Since>) -> Result<()> {
        if let Some(unknown) = topics.iter().flatten().find(|topic| !TOPICS.contains(&topic.as_str())) {
            bail!("no topic {unknown}: {}", TOPICS.join(", "));
        }
        let (subscription, start) = self.state.subscribe(topics, since);
        connection
            .reply(&Reply::Hello { link: 2, run: self.state.run().to_owned(), mac_id: self.mac.id.clone(), name: self.mac.name() })
            .await?;
        match start {
            Start::Snapshot { rev, items } => connection.reply(&Reply::Snapshot { rev, items }).await?,
            Start::Replay(changes) => {
                for change in changes {
                    connection.reply(&change_reply(change.rev, change.item)).await?;
                }
            }
        }
        let mut ping = tokio::time::interval(PING);
        ping.tick().await;
        loop {
            tokio::select! {
                () = connection.closed() => return Ok(()),
                message = subscription.next() => match message {
                    Msg::Change(change) => connection.reply(&change_reply(change.rev, change.item)).await?,
                    Msg::Snapshot { rev, items } => connection.reply(&Reply::Snapshot { rev, items }).await?,
                },
                _ = ping.tick() => connection.reply(&Reply::Ping { rev: self.state.rev() }).await?,
            }
        }
    }
}

fn change_reply(rev: u64, item: Item) -> Reply {
    Reply::Change { rev, topic: item.topic, mac_id: item.mac_id, key: item.key, value: item.value, src: item.src, at: item.at }
}

/// The database node a topic is mirrored from: its own name. The chat has none (Firebase keeps none of it), and
/// `screens` is not mirrored: one screen is listened to while the desktop watches it (`screen.rs`).
fn node_of(topic: &'static str) -> Option<&'static str> {
    (!matches!(topic, "chat" | "screens")).then_some(topic)
}

/// Whether an event under `path` of `topic`'s node is about this computer's own items alone: its writes coming back.
fn is_own(topic: &str, path: &str, mac_id: &str) -> bool {
    let by_computer = matches!(topic, "live" | "archive" | "resources" | "load" | "macs" | "events");
    by_computer && path.split('/').find(|segment| !segment.is_empty()) == Some(mac_id)
}

/// A tree of `topic`'s node as items. Only an object's own children count; nulls are not there.
pub(super) fn items_of(topic: &str, tree: &Value) -> Vec<(Option<String>, String, Value)> {
    let Some(children) = tree.as_object() else { return Vec::new() };
    let from = |value: &Value| value.get("macId").and_then(Value::as_str).map(str::to_owned);
    let mut items = Vec::new();
    match topic {
        "live" | "archive" | "screens" => {
            for (mac, sessions) in children {
                for (id, value) in sessions.as_object().into_iter().flatten() {
                    items.push((Some(mac.clone()), id.clone(), value.clone()));
                }
            }
        }
        // One item per computer with an Otto, `/assistant/{macId}`; the node's own fields only for a computer with no
        // such child, an older daemon's.
        "assistant" => {
            let computers = children.iter().filter(|(_, value)| value.is_object());
            items.extend(computers.map(|(mac, value)| (Some(mac.clone()), "assistant".to_owned(), value.clone())));
            if let Some(mac_id) = from(tree).filter(|mac_id| !children.contains_key(mac_id)) {
                let own = children.iter().filter(|(_, value)| !value.is_object());
                let own = own.map(|(field, value)| (field.clone(), value.clone())).collect();
                items.push((Some(mac_id), "assistant".to_owned(), Value::Object(own)));
            }
        }
        "limits" | "devices" | "tasks" => {
            items.extend(children.iter().map(|(key, value)| (None, key.clone(), value.clone())));
        }
        "resources" | "load" | "macs" | "events" => {
            items.extend(children.iter().map(|(key, value)| (Some(key.clone()), key.clone(), value.clone())));
        }
        _ => items.extend(children.iter().map(|(key, value)| (from(value), key.clone(), value.clone()))),
    }
    items
}

/// One topic's remote half: keeps its node's tree from the event stream and replaces the store's remote items with it.
async fn mirror_topic(firebase: Firebase, state: Arc<State>, mac_id: String, topic: &'static str, node: &'static str) {
    let mut events = firebase.listen(node);
    let mut tree = Value::Null;
    let mut due: Option<tokio::time::Instant> = None;
    loop {
        let wait = async {
            match due {
                Some(at) => tokio::time::sleep_until(at).await,
                None => std::future::pending().await,
            }
        };
        tokio::select! {
            event = events.recv() => {
                let Some(event) = event else { return };
                if is_own(topic, event.path(), &mac_id) {
                    continue;
                }
                apply(&mut tree, event.path(), event.data(), matches!(event, Event::Patch { .. }));
                due.get_or_insert(tokio::time::Instant::now() + SETTLE);
            }
            _ = wait => {
                due = None;
                state.replace_remote(topic, items_of(topic, &tree));
            }
        }
    }
}

/// Starts the mirror of every topic that has a node, and the chat's feed from the archive.
pub fn start(daemon: &Arc<Daemon>) {
    for topic in TOPICS {
        if let Some(node) = node_of(topic) {
            let (firebase, state) = (daemon.firebase.clone(), daemon.state.clone());
            let mac_id = daemon.mac.id.clone();
            supervise(format!("mirror {topic}"), move || {
                mirror_topic(firebase.clone(), state.clone(), mac_id.clone(), topic, node)
            });
        }
    }
    let daemon = daemon.clone();
    supervise("chat feed", move || feed_chat(daemon.clone()));
}

/// The chat topic's items, from the archive as entries are added.
async fn feed_chat(daemon: Arc<Daemon>) {
    let mut added = daemon.assistant.archive.added.subscribe();
    loop {
        match added.recv().await {
            Ok(entry) => daemon.publish_chat(&entry),
            Err(tokio::sync::broadcast::error::RecvError::Lagged(_)) => log!("chat: the local feed missed some entries"),
            Err(tokio::sync::broadcast::error::RecvError::Closed) => return,
        }
    }
}

/// Logs how many Firebase streams are open, every 10 minutes.
pub async fn count_streams(firebase: Firebase) {
    let mut interval = tokio::time::interval(COUNT_EVERY);
    interval.tick().await;
    loop {
        interval.tick().await;
        log!("firebase: {} streams open", firebase.open_streams());
    }
}

impl Daemon {
    /// Otto's chat entry as an item of the `chat` topic, on this computer.
    pub(super) fn publish_chat(&self, entry: &super::ChatEntry) {
        let Ok(value) = serde_json::to_value(entry) else { return };
        self.publish_local("chat", Some(&self.mac.id), &entry.id, Some(value));
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::firebase::testing::Fake;
    use serde_json::json;
    use tokio::io::AsyncBufReadExt as _;

    async fn line(lines: &mut tokio::io::Lines<tokio::io::BufReader<tokio::net::unix::OwnedReadHalf>>) -> Value {
        let line = tokio::time::timeout(Duration::from_secs(2), lines.next_line()).await.expect("a line").unwrap().expect("not closed");
        serde_json::from_str(&line).unwrap()
    }

    #[tokio::test]
    async fn the_stream_says_hello_then_the_snapshot_then_each_change() {
        use tokio::io::BufReader;
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        daemon.publish_local("live", Some("m1"), "s1", Some(json!({"state": "idle"})));
        let (daemon_end, client_end) = tokio::net::UnixStream::pair().unwrap();
        let serving = daemon.clone();
        let served = tokio::spawn(async move {
            let mut connection = Connection::new(daemon_end);
            serving.subscribe(&mut connection, Some(vec!["live".to_owned()]), None).await
        });
        let (reader, _writer) = client_end.into_split();
        let mut lines = BufReader::new(reader).lines();
        let hello = line(&mut lines).await;
        assert_eq!((hello["reply"].as_str(), hello["link"].as_i64(), hello["macId"].as_str()), (Some("hello"), Some(2), Some("m1")));
        assert_eq!(hello["run"], daemon.state.run());
        let snapshot = line(&mut lines).await;
        assert_eq!((snapshot["reply"].as_str(), snapshot["rev"].as_u64()), (Some("snapshot"), Some(1)));
        assert_eq!(snapshot["items"][0]["key"], "s1");
        assert_eq!(snapshot["items"][0]["src"], "local");
        daemon.publish_local("live", Some("m1"), "s1", None);
        let change = line(&mut lines).await;
        assert_eq!((change["reply"].as_str(), change["rev"].as_u64(), change["src"].as_str()), (Some("change"), Some(2), Some("local")));
        assert!(change["value"].is_null() && change.get("value").is_some(), "{change}");
        served.abort();
    }

    #[tokio::test]
    async fn an_unknown_topic_is_an_error() {
        let daemon = Daemon::for_test(Firebase::unreachable(), "m1");
        let (daemon_end, _client_end) = tokio::net::UnixStream::pair().unwrap();
        let mut connection = Connection::new(daemon_end);
        let error = daemon.subscribe(&mut connection, Some(vec!["nope".to_owned()]), None).await.unwrap_err();
        assert!(error.to_string().contains("no topic nope"), "{error}");
    }

    #[test]
    fn a_live_tree_splits_by_computer_and_session() {
        let tree = json!({"m1": {"s1": {"state": "working"}, "s2": {"state": "idle"}}, "m2": {"s3": {"state": "waiting"}}});
        let mut items = items_of("live", &tree);
        items.sort_by(|a, b| a.1.cmp(&b.1));
        assert_eq!(items.len(), 3);
        assert_eq!((items[0].0.as_deref(), items[0].1.as_str()), (Some("m1"), "s1"));
        assert_eq!((items[2].0.as_deref(), items[2].1.as_str()), (Some("m2"), "s3"));
    }

    #[test]
    fn asks_and_actions_belong_to_the_computer_they_name() {
        let tree = json!({"k1": {"macId": "m1", "kind": "permission"}, "k2": {"kind": "question"}});
        let mut items = items_of("asks", &tree);
        items.sort_by(|a, b| a.1.cmp(&b.1));
        assert_eq!(items[0].0.as_deref(), Some("m1"));
        assert_eq!(items[1].0, None);
    }

    #[test]
    fn accounts_and_devices_have_no_computer_and_the_assistant_is_one_item() {
        assert!(items_of("limits", &json!({"a1": {"fiveHour": 1}})).iter().all(|(mac, _, _)| mac.is_none()));
        assert!(items_of("devices", &json!({"d1": {"name": "x"}})).iter().all(|(mac, _, _)| mac.is_none()));
        let assistant = items_of("assistant", &json!({"macId": "m1", "state": "idle"}));
        assert_eq!(assistant, vec![(Some("m1".to_owned()), "assistant".to_owned(), json!({"macId": "m1", "state": "idle"}))]);
        assert!(items_of("macs", &Value::Null).is_empty());
    }

    #[test]
    fn every_computer_s_assistant_is_one_item_and_the_node_s_own_fields_only_an_older_daemon_s() {
        let one = |mac: &str| json!({"macId": mac, "state": "idle"});
        let key = "assistant".to_owned();
        let tree = json!({"macId": "m1", "state": "idle", "m1": one("m1"), "m2": one("m2")});
        let mut items = items_of("assistant", &tree);
        items.sort_by(|a, b| a.0.cmp(&b.0));
        assert_eq!(items, vec![(Some("m1".to_owned()), key.clone(), one("m1")), (Some("m2".to_owned()), key.clone(), one("m2"))]);
        let older = json!({"macId": "m3", "state": "idle", "m2": one("m2")});
        let items = items_of("assistant", &older);
        assert_eq!(items.len(), 2);
        assert!(items.contains(&(Some("m3".to_owned()), key, one("m3"))), "{items:?}");
    }

    #[test]
    fn every_topic_but_the_chat_and_the_screens_is_mirrored() {
        for topic in TOPICS {
            assert_eq!(node_of(topic).is_some(), !["chat", "screens"].contains(&topic), "{topic}");
        }
    }

    #[test]
    fn this_computers_events_are_skipped_only_where_nodes_are_by_computer() {
        assert!(is_own("live", "/m1/s1", "m1") && is_own("macs", "/m1", "m1"));
        assert!(!is_own("live", "/", "m1") && !is_own("live", "/m2/s1", "m1"));
        assert!(!is_own("devices", "/m1", "m1"));
    }

    #[tokio::test]
    async fn a_daemon_with_two_other_computers_holds_sixteen_streams_and_none_of_screens() {
        let mac = |name: &str| json!({ "name": name, "startedAt": 1, "lastSeenAt": 1 });
        let (firebase, database) = Fake::start(json!({
            "macs": { "m1": mac("this"), "m2": mac("two"), "m3": mac("three") },
            "screens": { "m1": { "s1": { "text": "mine" } }, "m2": { "s2": { "text": "theirs" } } },
        }))
        .await;
        let daemon = Daemon::for_test(firebase, "m1");
        start(&daemon);
        tokio::spawn(crate::daemon::command::listen(daemon.clone()));
        tokio::spawn(crate::daemon::relay::listen(daemon.clone()));
        tokio::spawn(crate::daemon::pairing::watch(daemon.clone()));
        // The desktop's older feed adds none.
        let (daemon_end, client_end) = tokio::net::UnixStream::pair().unwrap();
        let serving = daemon.clone();
        let watching = tokio::spawn(async move { serving.watch(&mut Connection::new(daemon_end)).await });
        let mirrored = TOPICS.iter().filter(|topic| node_of(topic).is_some()).count();
        let deadline = tokio::time::Instant::now() + Duration::from_secs(5);
        while daemon.firebase.open_streams() < mirrored + 3 {
            assert!(tokio::time::Instant::now() < deadline, "{}", daemon.firebase.open_streams());
            tokio::time::sleep(Duration::from_millis(20)).await;
        }
        tokio::time::sleep(Duration::from_millis(200)).await;
        assert_eq!(daemon.firebase.open_streams(), 16);
        assert!(daemon.firebase.open_streams() <= 14 + 3);
        assert!(database.reads().iter().all(|(path, _)| !path.starts_with("screens")), "{:?}", database.reads());
        assert_eq!(database.reads().len(), 16);
        assert!(daemon.state.items("screens").is_empty());
        drop(client_end);
        watching.abort();
    }
}
