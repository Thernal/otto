//! The daemon's local store: what the desktop app reads over `subscribe` (`protocol/local.md`), not Firebase.
//!
//! An item is (topic, macId, key). This computer's items come only from here (`src: local`) — every writer of the
//! daemon publishes through `Daemon::store`, which sets the item here first and writes Firebase after, so a failing
//! network never holds the stream; the sessions (`live.rs`) go to Firebase in a round of their own, as one change there
//! would hold the next. Other computers' items come only from the Firebase mirror (`mirror.rs`,
//! `src: remote`), which drops every item of this `macId`: the echo of a local change is never a second copy.
//!
//! `rev` grows by one per change within a `run` (new at each daemon start). A ring keeps the last `RING` changes for
//! a client that comes back with `since`; each subscriber has a bounded queue, and one that falls behind gets a fresh
//! snapshot instead of the backlog, so memory stays bounded.

pub use crate::firebase::push_id;
use crate::log::now_ms;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::collections::{BTreeMap, HashSet, VecDeque};
use std::sync::{Arc, Mutex};
use tokio::sync::Notify;

/// The topics a client may ask for. `tasks` is served only until the manager's own task state replaces it.
pub const TOPICS: [&str; 16] = [
    "live", "asks", "assistant", "chat", "limits", "resources", "load", "macs", "devices", "events", "archive", "screens", "tasks",
    "agreements", "people", "requests",
];
/// Changes kept for a replay.
pub const RING: usize = 10_000;
/// Changes queued for one client before it gets a snapshot instead.
pub const BACKLOG: usize = 1_000;
/// Chat items held (the oldest go with a removal change): the chat's whole history lives in its file.
pub const CHAT_KEPT: usize = 200;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Src {
    Local,
    Remote,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Item {
    pub topic: String,
    pub mac_id: Option<String>,
    pub key: String,
    pub value: Value,
    pub src: Src,
    pub at: i64,
}

/// One change: `item.value` is null when the item is gone.
#[derive(Debug, Clone, PartialEq)]
pub struct Change {
    pub rev: u64,
    pub item: Item,
}

/// What a client sends to pick up after a break.
#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct Since {
    pub run: String,
    pub rev: u64,
}

/// What a subscriber gets first.
#[derive(Debug)]
pub enum Start {
    Replay(Vec<Change>),
    Snapshot { rev: u64, items: Vec<Item> },
}

#[derive(Debug)]
pub enum Msg {
    Change(Change),
    Snapshot { rev: u64, items: Vec<Item> },
}

type Id = (String, Option<String>, String);

struct Slot {
    topics: Option<HashSet<String>>,
    /// Queued changes, oldest first; a newer change of an item still queued replaces the older one.
    queue: VecDeque<Change>,
    resync: bool,
    wake: Arc<Notify>,
}

impl Slot {
    fn wants(&self, topic: &str) -> bool {
        self.topics.as_ref().is_none_or(|topics| topics.contains(topic))
    }
}

struct Inner {
    rev: u64,
    items: BTreeMap<Id, Item>,
    ring: VecDeque<Change>,
    slots: BTreeMap<u64, Slot>,
    next_slot: u64,
}

pub struct State {
    run: String,
    /// This computer: the mirror's items of it are dropped.
    mac_id: String,
    inner: Mutex<Inner>,
}

fn id_of(item: &Item) -> Id {
    (item.topic.clone(), item.mac_id.clone(), item.key.clone())
}

impl State {
    pub fn new(mac_id: &str) -> Arc<Self> {
        const CHARS: &[u8] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
        let run = (0..16).map(|_| CHARS[rand::random_range(0..CHARS.len())] as char).collect();
        Arc::new(Self {
            run,
            mac_id: mac_id.to_owned(),
            inner: Mutex::new(Inner {
                rev: 0,
                items: BTreeMap::new(),
                ring: VecDeque::new(),
                slots: BTreeMap::new(),
                next_slot: 0,
            }),
        })
    }

    pub fn run(&self) -> &str {
        &self.run
    }

    fn lock(&self) -> std::sync::MutexGuard<'_, Inner> {
        self.inner.lock().unwrap_or_else(|poisoned| poisoned.into_inner())
    }

    /// The current `rev`.
    pub fn rev(&self) -> u64 {
        self.lock().rev
    }

    /// An item's value now.
    pub fn get(&self, topic: &str, mac_id: Option<&str>, key: &str) -> Option<Value> {
        let id = (topic.to_owned(), mac_id.map(str::to_owned), key.to_owned());
        self.lock().items.get(&id).map(|item| item.value.clone())
    }

    /// Every item of `topic`.
    pub fn items(&self, topic: &str) -> Vec<Item> {
        self.lock().items.values().filter(|item| item.topic == topic).cloned().collect()
    }

    /// Sets (`Some`) or removes (`None`) an item. A remote item of this computer is dropped; one whose value is already
    /// what it is changes nothing. `true` when a change was made.
    pub fn set(&self, topic: &str, mac_id: Option<&str>, key: &str, value: Option<Value>, src: Src) -> bool {
        if src == Src::Remote && mac_id == Some(self.mac_id.as_str()) {
            return false;
        }
        let value = value.filter(|value| !value.is_null());
        let id: Id = (topic.to_owned(), mac_id.map(str::to_owned), key.to_owned());
        let mut inner = self.lock();
        let held = inner.items.get(&id).map(|item| &item.value);
        if held == value.as_ref() {
            return false;
        }
        let at = now_ms();
        let item = Item {
            topic: topic.to_owned(),
            mac_id: mac_id.map(str::to_owned),
            key: key.to_owned(),
            value: value.clone().unwrap_or(Value::Null),
            src,
            at,
        };
        match value {
            Some(_) => inner.items.insert(id, item.clone()),
            None => inner.items.remove(&id),
        };
        Self::record(&mut inner, item);
        if topic == "chat" {
            Self::trim_chat(&mut inner, at);
        }
        true
    }

    /// Replaces everything one source holds of `topic`'s items under `mac_id` filter `keep` with `now`: items it no
    /// longer lists go. Used by the mirror, whose events are whole nodes.
    pub fn replace_remote(&self, topic: &str, now: Vec<(Option<String>, String, Value)>) {
        let listed: HashSet<(Option<String>, String)> = now.iter().map(|(mac, key, _)| (mac.clone(), key.clone())).collect();
        let gone: Vec<(Option<String>, String)> = self
            .lock()
            .items
            .values()
            .filter(|item| item.topic == topic && item.src == Src::Remote && !listed.contains(&(item.mac_id.clone(), item.key.clone())))
            .map(|item| (item.mac_id.clone(), item.key.clone()))
            .collect();
        for (mac, key, value) in now {
            self.set(topic, mac.as_deref(), &key, Some(value), Src::Remote);
        }
        for (mac, key) in gone {
            self.set(topic, mac.as_deref(), &key, None, Src::Remote);
        }
    }

    fn record(inner: &mut Inner, item: Item) {
        inner.rev += 1;
        let change = Change { rev: inner.rev, item };
        inner.ring.push_back(change.clone());
        if inner.ring.len() > RING {
            inner.ring.pop_front();
        }
        for slot in inner.slots.values_mut() {
            if !slot.wants(&change.item.topic) || slot.resync {
                continue;
            }
            let id = id_of(&change.item);
            slot.queue.retain(|queued| id_of(&queued.item) != id);
            slot.queue.push_back(change.clone());
            if slot.queue.len() > BACKLOG {
                slot.queue.clear();
                slot.resync = true;
            }
            slot.wake.notify_one();
        }
    }

    fn trim_chat(inner: &mut Inner, at: i64) {
        let chat: Vec<Id> = inner.items.keys().filter(|(topic, _, _)| topic == "chat").cloned().collect();
        if chat.len() <= CHAT_KEPT {
            return;
        }
        // Keys are time-ordered (`<ms>-<counter>`) and the map sorts by them within a computer.
        let mut by_key: Vec<&Id> = chat.iter().collect();
        by_key.sort_by(|a, b| a.2.cmp(&b.2));
        let drop: Vec<Id> = by_key[..chat.len() - CHAT_KEPT].iter().map(|id| (*id).clone()).collect();
        for id in drop {
            if let Some(mut item) = inner.items.remove(&id) {
                item.value = Value::Null;
                item.at = at;
                Self::record(inner, item);
            }
        }
    }

    /// Whether a desktop is open now that shows `topic`.
    pub fn is_watched(&self, topic: &str) -> bool {
        self.lock().slots.values().any(|slot| slot.wants(topic))
    }

    /// Registers a subscriber for `topics` (all when none) and says how it starts: with the changes after `since` when
    /// it is of this run and the ring still holds them, else with a snapshot. Atomic with the registration, so it
    /// misses nothing and repeats nothing.
    pub fn subscribe(self: &Arc<Self>, topics: Option<Vec<String>>, since: Option<Since>) -> (Subscription, Start) {
        let topics: Option<HashSet<String>> = topics.map(|topics| topics.into_iter().collect());
        let mut inner = self.lock();
        let wake = Arc::new(Notify::new());
        let slot = Slot { topics, queue: VecDeque::new(), resync: false, wake: wake.clone() };
        let replay = since.filter(|since| since.run == self.run && since.rev <= inner.rev).and_then(|since| {
            let oldest = inner.ring.front().map_or(inner.rev + 1, |change| change.rev);
            (since.rev + 1 >= oldest).then(|| {
                inner
                    .ring
                    .iter()
                    .filter(|change| change.rev > since.rev && slot.wants(&change.item.topic))
                    .cloned()
                    .collect::<Vec<_>>()
            })
        });
        let start = match replay {
            Some(changes) => Start::Replay(changes),
            None => Start::Snapshot { rev: inner.rev, items: Self::snapshot_of(&inner, &slot) },
        };
        let id = inner.next_slot;
        inner.next_slot += 1;
        inner.slots.insert(id, slot);
        drop(inner);
        (Subscription { state: self.clone(), id, wake }, start)
    }

    fn snapshot_of(inner: &Inner, slot: &Slot) -> Vec<Item> {
        inner.items.values().filter(|item| slot.wants(&item.topic)).cloned().collect()
    }
}

pub struct Subscription {
    state: Arc<State>,
    id: u64,
    wake: Arc<Notify>,
}

impl Subscription {
    /// The next thing to send: a change, or a fresh snapshot when the client fell behind.
    pub async fn next(&self) -> Msg {
        loop {
            {
                let mut inner = self.state.lock();
                let rev = inner.rev;
                let Inner { items, slots, .. } = &mut *inner;
                if let Some(slot) = slots.get_mut(&self.id) {
                    if slot.resync {
                        slot.resync = false;
                        slot.queue.clear();
                        let items = items.values().filter(|item| slot.wants(&item.topic)).cloned().collect();
                        return Msg::Snapshot { rev, items };
                    }
                    if let Some(change) = slot.queue.pop_front() {
                        return Msg::Change(change);
                    }
                }
            }
            self.wake.notified().await;
        }
    }
}

impl Drop for Subscription {
    fn drop(&mut self) {
        self.state.lock().slots.remove(&self.id);
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;
    use std::time::Duration;

    const ME: &str = "mac-me";

    fn local(state: &State, topic: &str, key: &str, value: Value) -> bool {
        state.set(topic, Some(ME), key, Some(value), Src::Local)
    }

    async fn next(subscription: &Subscription) -> Msg {
        tokio::time::timeout(Duration::from_secs(2), subscription.next()).await.expect("a message")
    }

    #[tokio::test]
    async fn a_change_reaches_a_subscriber_at_once() {
        let state = State::new(ME);
        let (subscription, start) = state.subscribe(None, None);
        assert!(matches!(start, Start::Snapshot { rev: 0, ref items } if items.is_empty()));
        let begun = std::time::Instant::now();
        local(&state, "live", "s1", json!({"state": "working"}));
        let Msg::Change(change) = next(&subscription).await else { panic!("not a change") };
        assert!(begun.elapsed() < Duration::from_millis(100));
        assert_eq!((change.rev, change.item.key.as_str(), change.item.src), (1, "s1", Src::Local));
        assert_eq!(change.item.value, json!({"state": "working"}));
    }

    #[tokio::test]
    async fn the_snapshot_holds_what_is_there_for_the_topics_asked() {
        let state = State::new(ME);
        local(&state, "live", "s1", json!({"a": 1}));
        local(&state, "asks", "k1", json!({"b": 2}));
        let (_s, start) = state.subscribe(Some(vec!["live".to_owned()]), None);
        let Start::Snapshot { rev, items } = start else { panic!("no snapshot") };
        assert_eq!(rev, 2);
        assert_eq!(items.len(), 1);
        assert_eq!(items[0].topic, "live");
    }

    #[tokio::test]
    async fn since_replays_the_changes_after_it_with_no_gap() {
        let state = State::new(ME);
        for n in 0..5 {
            local(&state, "live", &format!("s{n}"), json!({ "n": n }));
        }
        let since = Since { run: state.run().to_owned(), rev: 2 };
        let (_s, start) = state.subscribe(None, Some(since));
        let Start::Replay(changes) = start else { panic!("no replay") };
        assert_eq!(changes.iter().map(|change| change.rev).collect::<Vec<_>>(), vec![3, 4, 5]);
        state.set("live", Some(ME), "s0", None, Src::Local);
        let since = Since { run: state.run().to_owned(), rev: 6 };
        let (s, start) = state.subscribe(None, Some(since));
        assert!(matches!(start, Start::Replay(ref changes) if changes.is_empty()));
        state.set("live", Some(ME), "s1", None, Src::Local);
        let Msg::Change(change) = next(&s).await else { panic!("not a change") };
        assert_eq!(change.rev, 7, "replay and live do not overlap");
    }

    #[test]
    fn a_new_run_or_an_old_rev_gets_a_snapshot() {
        let state = State::new(ME);
        local(&state, "live", "s1", json!(1));
        let (_a, start) = state.subscribe(None, Some(Since { run: "another run".to_owned(), rev: 1 }));
        assert!(matches!(start, Start::Snapshot { .. }));
        let (_b, start) = state.subscribe(None, Some(Since { run: state.run().to_owned(), rev: 99 }));
        assert!(matches!(start, Start::Snapshot { .. }), "a rev from the future is another run's");
        for n in 0..(RING + 5) {
            local(&state, "live", "s", json!(n));
        }
        let (_c, start) = state.subscribe(None, Some(Since { run: state.run().to_owned(), rev: 1 }));
        assert!(matches!(start, Start::Snapshot { .. }), "the ring no longer holds rev 2");
        assert!(state.lock().ring.len() <= RING);
    }

    #[tokio::test]
    async fn a_slow_client_gets_a_snapshot_and_memory_stays_bounded() {
        let state = State::new(ME);
        let (subscription, _) = state.subscribe(None, None);
        for n in 0..(BACKLOG + 50) {
            local(&state, "live", &format!("s{n}"), json!(n));
        }
        {
            let inner = state.lock();
            assert!(inner.slots.values().all(|slot| slot.queue.len() <= BACKLOG));
        }
        let Msg::Snapshot { rev, items } = next(&subscription).await else { panic!("no snapshot") };
        assert_eq!(rev as usize, BACKLOG + 50);
        assert_eq!(items.len(), BACKLOG + 50);
        local(&state, "live", "after", json!(1));
        let Msg::Change(change) = next(&subscription).await else { panic!("not a change") };
        assert_eq!(change.item.key, "after");
    }

    #[tokio::test]
    async fn changes_to_one_item_still_queued_are_coalesced() {
        let state = State::new(ME);
        let (subscription, _) = state.subscribe(None, None);
        for n in 0..10 {
            local(&state, "live", "s1", json!({ "n": n }));
        }
        let Msg::Change(change) = next(&subscription).await else { panic!("not a change") };
        assert_eq!((change.rev, change.item.value), (10, json!({"n": 9})));
    }

    #[test]
    fn no_item_of_this_computer_comes_from_the_mirror() {
        let state = State::new(ME);
        assert!(!state.set("live", Some(ME), "s1", Some(json!(1)), Src::Remote));
        assert!(state.get("live", Some(ME), "s1").is_none());
        assert!(state.set("live", Some("mac-other"), "s1", Some(json!(1)), Src::Remote));
        assert_eq!(state.items("live")[0].src, Src::Remote);
        assert!(local(&state, "live", "s1", json!(2)));
        assert_eq!(state.rev(), 2);
    }

    #[test]
    fn an_echo_changes_nothing() {
        let state = State::new(ME);
        assert!(state.set("limits", None, "acc", Some(json!({"x": 1})), Src::Local));
        assert!(!state.set("limits", None, "acc", Some(json!({"x": 1})), Src::Remote));
        assert_eq!(state.rev(), 1);
        assert!(state.set("limits", None, "acc", None, Src::Remote), "another writer's removal is taken");
        assert!(!state.set("limits", None, "acc", None, Src::Remote));
    }

    #[test]
    fn a_remote_replace_drops_what_it_no_longer_lists() {
        let state = State::new(ME);
        state.set("macs", Some("a"), "a", Some(json!(1)), Src::Remote);
        state.set("macs", Some("b"), "b", Some(json!(2)), Src::Remote);
        local(&state, "macs", ME, json!(3));
        state.replace_remote("macs", vec![(Some("a".to_owned()), "a".to_owned(), json!(1))]);
        let mut keys: Vec<String> = state.items("macs").into_iter().map(|item| item.key).collect();
        keys.sort();
        assert_eq!(keys, vec!["a".to_owned(), ME.to_owned()], "b is gone, the local one stays");
    }

    #[test]
    fn the_chat_keeps_the_last_entries_only() {
        let state = State::new(ME);
        for n in 0..(CHAT_KEPT + 3) {
            state.set("chat", Some(ME), &format!("{n:013}-0000"), Some(json!({ "n": n })), Src::Local);
        }
        let items = state.items("chat");
        assert_eq!(items.len(), CHAT_KEPT);
        assert!(items.iter().all(|item| item.key.as_str() >= "0000000000003-0000"));
    }

    #[test]
    fn a_push_id_is_twenty_characters_and_time_ordered() {
        let first = push_id();
        assert_eq!(first.len(), 20);
        std::thread::sleep(Duration::from_millis(5));
        assert!(push_id()[..8] > first[..8]);
    }
}
