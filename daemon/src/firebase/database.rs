//! The Realtime Database over REST, and its event stream (`text/event-stream`) for listening.

use super::{Backend, Firebase};
use crate::log::{log, now_ms};
use anyhow::{Result, bail};
use futures_util::StreamExt;
use reqwest::{Method, RequestBuilder};
use serde::de::DeserializeOwned;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::sync::atomic::{AtomicUsize, Ordering};
use tokio::sync::mpsc;

/// A change under a listened path; `path` is relative to it (`/` for all of it, `/{key}/…` below).
#[derive(Debug)]
pub enum Event {
    Put { path: String, data: Value },
    Patch { path: String, data: Value },
}

impl Event {
    pub fn path(&self) -> &str {
        match self {
            Event::Put { path, .. } | Event::Patch { path, .. } => path,
        }
    }

    pub fn data(&self) -> &Value {
        match self {
            Event::Put { data, .. } | Event::Patch { data, .. } => data,
        }
    }
}

/// What one listener's stream last heard.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Listen {
    pub path: String,
    /// Its stream is open now.
    pub connected: bool,
    /// When Firebase last accepted it or sent it anything, a keep-alive included; ms since the epoch.
    pub last_ok_at: Option<i64>,
    /// Why it was last lost, until it is back.
    pub error: Option<String>,
}

/// An event stream as it comes, cut into its events. In bytes: a letter outside ASCII may come in two chunks.
#[derive(Default)]
struct Blocks(Vec<u8>);

impl Blocks {
    /// The next event that is there whole.
    fn next(&mut self) -> Option<String> {
        let end = self.0.windows(2).position(|two| two == b"\n\n")? + 2;
        Some(String::from_utf8_lossy(&self.0.drain(..end).collect::<Vec<u8>>()).into_owned())
    }
}

/// Asks for the keys alone.
const SHALLOW: (&str, &str) = ("shallow", "true");

/// A listener's entry in `Inner::listens`, there while the listener is.
struct Listening {
    firebase: Firebase,
    key: u64,
}

impl Listening {
    fn new(firebase: Firebase, path: &str) -> Self {
        let key = firebase.inner.listened.fetch_add(1, Ordering::Relaxed);
        let listening = Self { firebase, key };
        listening.entries().insert(key, Listen { path: path.to_owned(), ..Listen::default() });
        listening
    }

    fn entries(&self) -> std::sync::MutexGuard<'_, std::collections::BTreeMap<u64, Listen>> {
        self.firebase.inner.listens.lock().unwrap_or_else(|poisoned| poisoned.into_inner())
    }

    fn update(&self, change: impl FnOnce(&mut Listen)) {
        if let Some(listen) = self.entries().get_mut(&self.key) {
            change(listen);
        }
    }

    fn heard(&self) {
        self.update(|listen| {
            listen.connected = true;
            listen.last_ok_at = Some(now_ms());
            listen.error = None;
        });
    }

    fn lost(&self, error: Option<String>) {
        self.update(|listen| {
            listen.connected = false;
            listen.error = error;
        });
    }
}

impl Drop for Listening {
    fn drop(&mut self) {
        self.entries().remove(&self.key);
    }
}

/// One open event stream, counted while it lives.
struct Open<'a>(&'a AtomicUsize);

impl<'a> Open<'a> {
    fn count(streams: &'a AtomicUsize) -> Self {
        streams.fetch_add(1, Ordering::Relaxed);
        Self(streams)
    }
}

impl Drop for Open<'_> {
    fn drop(&mut self) {
        self.0.fetch_sub(1, Ordering::Relaxed);
    }
}

impl Firebase {
    /// How many event streams are connected now.
    pub fn open_streams(&self) -> usize {
        self.inner.streams.load(Ordering::Relaxed)
    }

    /// Every listener there is now, in the order of their paths.
    pub fn listens(&self) -> Vec<Listen> {
        let mut listens: Vec<Listen> =
            self.inner.listens.lock().unwrap_or_else(|poisoned| poisoned.into_inner()).values().cloned().collect();
        listens.sort_by(|a, b| a.path.cmp(&b.path));
        listens
    }

    /// A request to `path` (no leading slash, `""` for the root), authorized as admin, with the token it used
    /// (`None` against the emulator). The OAuth token goes in the query, not a header: the database may
    /// redirect, and a redirect drops `Authorization`.
    async fn request(&self, method: Method, path: &str) -> Result<(RequestBuilder, Option<String>)> {
        let http = &self.inner.http;
        Ok(match &self.inner.backend {
            Backend::Live { tokens, .. } => {
                let token = tokens.token(http).await?;
                let request =
                    http.request(method, format!("{}/{path}.json", self.inner.database_url)).query(&[("access_token", &token)]);
                (request, Some(token))
            }
            Backend::Emulator { base } => (
                http.request(method, format!("{base}/{path}.json"))
                    .query(&[("ns", super::EMULATOR_NAMESPACE)])
                    .bearer_auth("owner"),
                None,
            ),
            // No token to try again with: what the rules refuse a guest, a new one does not open.
            Backend::Guest { tokens } => {
                let mut request = http.request(method, format!("{}/{path}.json", self.inner.database_url));
                if let Some(tokens) = tokens {
                    request = request.query(&[("auth", &tokens.token(http).await?)]);
                }
                (request, None)
            }
            Backend::Memory { .. } => bail!("no Firebase on this computer"),
        })
    }

    /// Drops the token the server refused, so the next `request` mints a new one.
    fn refused(&self, token: &str) {
        if let Backend::Live { tokens, .. } = &self.inner.backend {
            tokens.invalidate(token);
        }
    }

    /// One REST call; on 401 or 403 the cached token is dropped and the call is made once more with a new one.
    async fn call(&self, method: Method, path: &str, body: Option<Value>, query: Option<(&str, &str)>) -> Result<Value> {
        if let Backend::Memory { database, .. } = &self.inner.backend {
            return database.call(&method, path, body.unwrap_or_default(), query == Some(SHALLOW));
        }
        let mut retried = false;
        loop {
            let (mut request, token) = self.request(method.clone(), path).await?;
            if let Some(query) = query {
                request = request.query(&[query]);
            }
            if let Some(body) = &body {
                request = request.json(body);
            }
            // `without_url`: the URL carries the OAuth token, and errors end up in the log and at the terminal.
            let response = request.timeout(self.inner.timeouts.request).send().await.map_err(reqwest::Error::without_url)?;
            let status = response.status();
            let text = response.text().await.map_err(reqwest::Error::without_url)?;
            if let Some(token) = token.filter(|_| !retried && matches!(status.as_u16(), 401 | 403)) {
                self.refused(&token);
                retried = true;
                continue;
            }
            if !status.is_success() {
                bail!("database: {status} {text}");
            }
            return Ok(if text.is_empty() { Value::Null } else { serde_json::from_str(&text)? });
        }
    }

    /// The node at `path`; `None` when there is none.
    pub async fn get<T: DeserializeOwned>(&self, path: &str) -> Result<Option<T>> {
        let value = self.call(Method::GET, path, None, None).await?;
        Ok(if value.is_null() { None } else { Some(serde_json::from_value(value)?) })
    }

    pub async fn put<T: Serialize + ?Sized>(&self, path: &str, value: &T) -> Result<()> {
        self.call(Method::PUT, path, Some(serde_json::to_value(value)?), None).await.map(drop)
    }

    /// `put`, answered with nothing: the database echoes what it was given otherwise — a file's chunk, here.
    pub async fn put_silent<T: Serialize + ?Sized>(&self, path: &str, value: &T) -> Result<()> {
        self.call(Method::PUT, path, Some(serde_json::to_value(value)?), Some(("print", "silent"))).await.map(drop)
    }

    /// The keys of the children of `path`, without their values (`shallow`).
    pub async fn keys(&self, path: &str) -> Result<Vec<String>> {
        let value = self.call(Method::GET, path, None, Some(SHALLOW)).await?;
        Ok(value.as_object().map(|children| children.keys().cloned().collect()).unwrap_or_default())
    }

    /// Writes the children of `value` into `path`; a child set to `null` is deleted.
    pub async fn patch(&self, path: &str, value: &Value) -> Result<()> {
        self.call(Method::PATCH, path, Some(value.clone()), None).await.map(drop)
    }

    pub async fn delete(&self, path: &str) -> Result<()> {
        self.call(Method::DELETE, path, None, None).await.map(drop)
    }

    /// Adds `value` under a new push id in `path` and returns the id.
    pub async fn push<T: Serialize + ?Sized>(&self, path: &str, value: &T) -> Result<String> {
        let reply = self.call(Method::POST, path, Some(serde_json::to_value(value)?), None).await?;
        match reply.get("name").and_then(Value::as_str) {
            Some(name) => Ok(name.to_owned()),
            None => bail!("database: push to {path} answered {reply}"),
        }
    }

    /// Every change under `path`, starting with the whole of it (`Put` at `/`); reconnects on its own with an
    /// exponential backoff, and each reconnection starts again with the whole node. It ends as soon as the
    /// receiver is dropped.
    pub fn listen(&self, path: &str) -> mpsc::Receiver<Event> {
        let (sender, receiver) = mpsc::channel(64);
        let firebase = self.clone();
        let path = path.to_owned();
        let listening = Listening::new(self.clone(), &path);
        if let Backend::Memory { database, .. } = &self.inner.backend {
            let mut changes = database.listen(&path);
            tokio::spawn(async move {
                listening.heard();
                let _open = Open::count(&firebase.inner.streams);
                loop {
                    let change = tokio::select! {
                        change = changes.recv() => change,
                        () = sender.closed() => None,
                    };
                    let Some(change) = change else { return };
                    if sender.send(change).await.is_err() {
                        return;
                    }
                }
            });
            return receiver;
        }
        tokio::spawn(async move {
            let timeouts = firebase.inner.timeouts;
            let (mut tries, mut lost) = (0u32, false);
            loop {
                let mut connected = false;
                let result = tokio::select! {
                    result = firebase.stream(&path, &sender, &mut connected, &listening) => result,
                    () = sender.closed() => return,
                };
                if sender.is_closed() {
                    return;
                }
                listening.lost(result.as_ref().err().map(|error| crate::log::redact(&format!("{error:#}")).into_owned()));
                if connected {
                    if lost {
                        log!("listen {path} back after {tries} tries");
                        lost = false;
                    }
                    tries = 0;
                }
                if let Err(error) = result
                    && !std::mem::replace(&mut lost, true)
                {
                    log!("listen {path} lost: {error:#}");
                }
                tries += 1;
                let delay = timeouts.backoff_min.saturating_mul(1 << (tries - 1).min(16)).min(timeouts.backoff_max);
                let delay = delay.mul_f64(rand::random_range(0.5..=1.0));
                tokio::select! {
                    () = tokio::time::sleep(delay) => {}
                    () = sender.closed() => return,
                }
            }
        });
        receiver
    }

    /// One connection of the event stream; returns when the server closes it, cancels it or revokes the token,
    /// or the receiver is gone. `connected` is set once the server has accepted the request.
    async fn stream(&self, path: &str, sender: &mpsc::Sender<Event>, connected: &mut bool, listening: &Listening) -> Result<()> {
        let mut retried = false;
        let response = loop {
            let (request, token) = self.request(Method::GET, path).await?;
            let response = request.header("Accept", "text/event-stream").send().await.map_err(reqwest::Error::without_url)?;
            let status = response.status();
            if let Some(token) = token.filter(|_| !retried && matches!(status.as_u16(), 401 | 403)) {
                self.refused(&token);
                retried = true;
                continue;
            }
            if !status.is_success() {
                bail!("{status} {}", response.text().await.unwrap_or_default());
            }
            break response;
        };
        *connected = true;
        listening.heard();
        let _open = Open::count(&self.inner.streams);
        let mut body = response.bytes_stream();
        let mut blocks = Blocks::default();
        let idle = self.inner.timeouts.sse_idle;
        loop {
            // Any event, keep-alives included, restarts the idle clock; a closed receiver ends the loop at once.
            let chunk = tokio::select! {
                () = sender.closed() => return Ok(()),
                chunk = tokio::time::timeout(idle, body.next()) => match chunk {
                    Err(_) => bail!("nothing received for {} s", idle.as_secs_f32()),
                    Ok(None) => break,
                    Ok(Some(chunk)) => chunk,
                },
            };
            let chunk = chunk.map_err(reqwest::Error::without_url)?;
            listening.heard();
            blocks.0.extend_from_slice(&chunk);
            while let Some(block) = blocks.next() {
                let (mut name, mut data) = ("", String::new());
                for line in block.lines() {
                    if let Some(value) = line.strip_prefix("event:") {
                        name = value.trim();
                    } else if let Some(value) = line.strip_prefix("data:") {
                        data.push_str(value.trim());
                    }
                }
                let event = match name {
                    "put" | "patch" => {
                        let message: Value = serde_json::from_str(&data)?;
                        let path = message["path"].as_str().unwrap_or("/").to_owned();
                        let data = message["data"].clone();
                        if name == "put" { Event::Put { path, data } } else { Event::Patch { path, data } }
                    }
                    "keep-alive" => continue,
                    "cancel" => bail!("cancelled by the server: {data}"),
                    "auth_revoked" => return Ok(()),
                    other => bail!("unknown event {other:?}"),
                };
                if sender.send(event).await.is_err() {
                    return Ok(());
                }
            }
        }
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::Blocks;
    use super::super::testing::{Mock, Reply, token_reply};
    use super::super::{Firebase, Timeouts};
    use std::sync::atomic::Ordering;
    use std::time::Duration;

    const PUT: &str = "event: put\ndata: {\"path\":\"/\",\"data\":{\"a\":1}}\n\n";

    fn quick() -> Timeouts {
        Timeouts {
            connect: Duration::from_secs(2),
            request: Duration::from_secs(5),
            sse_idle: Duration::from_millis(300),
            backoff_min: Duration::from_millis(20),
            backoff_max: Duration::from_millis(100),
        }
    }

    async fn next(receiver: &mut tokio::sync::mpsc::Receiver<super::Event>) -> super::Event {
        tokio::time::timeout(Duration::from_secs(5), receiver.recv()).await.expect("an event in time").expect("open")
    }

    #[test]
    fn a_letter_cut_between_two_chunks_stays_whole() {
        let stream = "event: put\ndata: {\"text\":\"şəkil\"}\n\nevent: keep-alive\n\n".as_bytes();
        for cut in 0..stream.len() {
            let mut blocks = Blocks::default();
            let mut heard = Vec::new();
            for chunk in [&stream[..cut], &stream[cut..]] {
                blocks.0.extend_from_slice(chunk);
                heard.extend(std::iter::from_fn(|| blocks.next()));
            }
            assert_eq!(heard, ["event: put\ndata: {\"text\":\"şəkil\"}\n\n", "event: keep-alive\n\n"], "cut at {cut}");
        }
    }

    #[tokio::test]
    async fn a_401_on_a_listen_is_one_remint_and_a_resumed_stream() {
        let mock = Mock::start(|head, n| {
            if head.starts_with("POST /token") {
                token_reply(n)
            } else if head.contains("access_token=t0") {
                Reply::json(401, r#"{"error":"Unauthorized"}"#)
            } else {
                Reply::Stream { first: PUT.to_owned(), every: None }
            }
        })
        .await;
        let firebase = Firebase::against(&mock, quick());
        let mut receiver = firebase.listen("x");
        let event = next(&mut receiver).await;
        assert_eq!(event.data()["a"], 1);
        assert_eq!(mock.count("POST /token"), 2, "one re-mint");
        assert_eq!(mock.count("GET /x.json"), 2);
    }

    #[tokio::test]
    async fn a_stream_silent_past_the_idle_timeout_reconnects() {
        let mock = Mock::start(|head, n| {
            if head.starts_with("POST /token") {
                token_reply(n)
            } else if head.contains("GET /x.json") && n == 1 {
                Reply::Stream { first: String::new(), every: None } // says nothing at all
            } else {
                Reply::Stream { first: PUT.to_owned(), every: None }
            }
        })
        .await;
        let firebase = Firebase::against(&mock, quick());
        let mut receiver = firebase.listen("x");
        assert_eq!(next(&mut receiver).await.data()["a"], 1);
        assert_eq!(mock.count("GET /x.json"), 2, "the silent stream was dropped and reopened");
    }

    #[tokio::test]
    async fn a_listener_says_what_it_last_heard_while_it_lives() {
        let mock = Mock::start(|head, n| {
            if head.starts_with("POST /token") {
                token_reply(n)
            } else if head.contains("GET /x.json") {
                Reply::Stream { first: PUT.to_owned(), every: None }
            } else {
                Reply::json(500, "no")
            }
        })
        .await;
        let firebase = Firebase::against(&mock, quick());
        let mut good = firebase.listen("x");
        let bad = firebase.listen("y");
        next(&mut good).await;
        let started = std::time::Instant::now();
        while firebase.listens().iter().all(|listen| listen.error.is_none()) {
            assert!(started.elapsed() < Duration::from_secs(5), "{:?}", firebase.listens());
            tokio::time::sleep(Duration::from_millis(10)).await;
        }
        let listens = firebase.listens();
        assert!(listens[0].connected && listens[0].last_ok_at.is_some(), "{listens:?}");
        assert!(!listens[1].connected && listens[1].last_ok_at.is_none(), "{listens:?}");
        assert!(firebase.token_expiry().await.unwrap().unwrap() > crate::log::now_ms());
        drop((good, bad));
        while !firebase.listens().is_empty() {
            assert!(started.elapsed() < Duration::from_secs(5), "{:?}", firebase.listens());
            tokio::time::sleep(Duration::from_millis(10)).await;
        }
    }

    #[tokio::test]
    async fn a_dropped_receiver_closes_the_connection_within_a_keep_alive() {
        let keep_alive = Duration::from_millis(100);
        let mock = Mock::start(move |head, n| {
            if head.starts_with("POST /token") {
                token_reply(n)
            } else {
                Reply::Stream { first: PUT.to_owned(), every: Some((keep_alive, "event: keep-alive\ndata: null\n\n".to_owned())) }
            }
        })
        .await;
        let mut timeouts = quick();
        timeouts.sse_idle = Duration::from_secs(5);
        let firebase = Firebase::against(&mock, timeouts);
        let mut receiver = firebase.listen("x");
        next(&mut receiver).await;
        tokio::time::sleep(keep_alive * 2).await; // keep-alives flow
        drop(receiver);
        let started = std::time::Instant::now();
        while mock.disconnects.load(Ordering::SeqCst) == 0 {
            assert!(started.elapsed() < keep_alive * 3, "the connection is still open");
            tokio::time::sleep(Duration::from_millis(10)).await;
        }
        assert_eq!(mock.count("GET /x.json"), 1, "and it did not reconnect");
    }
}
