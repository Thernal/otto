//! A tiny local HTTP server for the tests: one request per connection, replies scripted by a closure — and [`Fake`], a
//! database held in memory behind it.

use super::memory::{find, write};
use super::{Backend, Firebase, Inner, Timeouts, auth::TokenSource};
use serde_json::Value;
use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::{TcpListener, TcpStream};

/// `(head, body, n)`.
type Handler = Arc<dyn Fn(&str, &str, usize) -> Reply + Send + Sync>;

pub enum Reply {
    Json { status: u16, body: String },
    /// Reads the request and never answers.
    Hang,
    /// 200 `text/event-stream`: `first`, then `every.1` each `every.0` (nothing when `None`), until the client leaves.
    Stream { first: String, every: Option<(Duration, String)> },
}

impl Reply {
    pub fn json(status: u16, body: &str) -> Self {
        Reply::Json { status, body: body.to_owned() }
    }
}

pub struct Mock {
    addr: std::net::SocketAddr,
    /// The request head (request line and headers) of every request, in order.
    pub requests: Arc<Mutex<Vec<String>>>,
    /// Streams whose client has gone away.
    pub disconnects: Arc<AtomicUsize>,
}

impl Mock {
    /// `handler(head, n)`: `n` counts the requests so far, from 0.
    pub async fn start(handler: impl Fn(&str, usize) -> Reply + Send + Sync + 'static) -> Self {
        Self::with_body(move |head, _, n| handler(head, n)).await
    }

    /// `start`, for a handler that reads the request's body too.
    async fn with_body(handler: impl Fn(&str, &str, usize) -> Reply + Send + Sync + 'static) -> Self {
        let listener = TcpListener::bind("127.0.0.1:0").await.expect("a port");
        let addr = listener.local_addr().unwrap();
        let (requests, disconnects) = (Arc::new(Mutex::new(Vec::new())), Arc::new(AtomicUsize::new(0)));
        let handler: Handler = Arc::new(handler);
        let (log, gone) = (requests.clone(), disconnects.clone());
        tokio::spawn(async move {
            while let Ok((socket, _)) = listener.accept().await {
                let (handler, log, gone) = (handler.clone(), log.clone(), gone.clone());
                tokio::spawn(async move {
                    let _ = serve(socket, handler, log, gone).await;
                });
            }
        });
        Self { addr, requests, disconnects }
    }

    pub fn url(&self, path: &str) -> String {
        format!("http://{}{path}", self.addr)
    }

    pub fn count(&self, needle: &str) -> usize {
        self.requests.lock().unwrap().iter().filter(|head| head.contains(needle)).count()
    }
}

async fn serve(
    mut socket: TcpStream,
    handler: Handler,
    log: Arc<Mutex<Vec<String>>>,
    gone: Arc<AtomicUsize>,
) -> std::io::Result<()> {
    let mut data = Vec::new();
    let mut chunk = [0u8; 4096];
    let head_end = loop {
        if let Some(at) = data.windows(4).position(|window| window == b"\r\n\r\n") {
            break at + 4;
        }
        let read = socket.read(&mut chunk).await?;
        if read == 0 {
            return Ok(());
        }
        data.extend_from_slice(&chunk[..read]);
    };
    let head = String::from_utf8_lossy(&data[..head_end]).into_owned();
    let length = head
        .lines()
        .find_map(|line| line.to_ascii_lowercase().strip_prefix("content-length:").and_then(|v| v.trim().parse::<usize>().ok()))
        .unwrap_or(0);
    while data.len() < head_end + length {
        let read = socket.read(&mut chunk).await?;
        if read == 0 {
            break;
        }
        data.extend_from_slice(&chunk[..read]);
    }
    let n = {
        let mut log = log.lock().unwrap();
        log.push(head.clone());
        log.len() - 1
    };
    let body = String::from_utf8_lossy(&data[head_end..]).into_owned();
    match handler(&head, &body, n) {
        Reply::Json { status, body } => {
            let response = format!(
                "HTTP/1.1 {status} X\\r\\nContent-Type: application/json\\r\\nContent-Length: {}\\r\\nConnection: close\\r\\n\\r\\n{body}",
                body.len()
            )
            .replace("\\r\\n", "\r\n");
            socket.write_all(response.as_bytes()).await?;
        }
        Reply::Hang => std::future::pending::<()>().await,
        Reply::Stream { first, every } => {
            socket.write_all(b"HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nConnection: close\r\n\r\n").await?;
            socket.write_all(first.as_bytes()).await?;
            let mut ticker = tokio::time::interval(every.as_ref().map_or(Duration::from_secs(3600), |(every, _)| *every));
            ticker.tick().await;
            loop {
                tokio::select! {
                    read = socket.read(&mut chunk) => {
                        if matches!(read, Ok(0) | Err(_)) {
                            gone.fetch_add(1, Ordering::SeqCst);
                            return Ok(());
                        }
                    }
                    _ = ticker.tick() => {
                        if let Some((_, text)) = &every
                            && socket.write_all(text.as_bytes()).await.is_err()
                        {
                            gone.fetch_add(1, Ordering::SeqCst);
                            return Ok(());
                        }
                    }
                }
            }
        }
    }
    Ok(())
}

pub fn account_json(token_uri: &str) -> String {
    serde_json::json!({
        "project_id": "p", "client_email": "a@p.iam", "token_uri": token_uri,
        "private_key": include_str!("test_key.pem"),
    })
    .to_string()
}

pub fn token_reply(n: usize) -> Reply {
    Reply::json(200, &format!(r#"{{"access_token":"t{n}","expires_in":3600}}"#))
}

impl Firebase {
    /// A live-backend client whose token endpoint is `mock/token` and whose database is `mock`.
    pub(super) fn against(mock: &Mock, timeouts: Timeouts) -> Self {
        let tokens = TokenSource::from_json(account_json(&mock.url("/token")).as_bytes(), timeouts.request).unwrap();
        let http = reqwest::Client::builder().connect_timeout(timeouts.connect).build().unwrap();
        Self {
            inner: Arc::new(Inner {
                http,
                backend: Backend::Live { tokens, project_id: "p".to_owned() },
                database_url: mock.url(""),
                fcm_url: mock.url(""),
                timeouts,
                streams: Default::default(),
                listens: Default::default(),
                listened: Default::default(),
                dead_tokens: Default::default(),
            }),
        }
    }
}

/// A database held in memory: GET (`shallow` too), PUT, PATCH (multi-path, `null` deletes), POST (a push) and DELETE
/// as the Realtime Database answers them, and a listen with its first `put` alone. FCM sends go to it too and are
/// accepted, unless [`Fake::refuse_push`] says otherwise.
pub struct Fake {
    tree: Arc<Mutex<Value>>,
    faults: Arc<Mutex<Faults>>,
    mock: Mock,
}

#[derive(Default)]
struct Faults {
    /// The `message` of every FCM send, in order.
    sent: Vec<Value>,
    /// FCM's reply to a token's sends: status and body.
    pushes: std::collections::HashMap<String, (u16, String)>,
    /// Database paths that answer 500, to any method.
    paths: Vec<String>,
}

impl Fake {
    /// A client of the database holding `tree`.
    pub async fn start(tree: Value) -> (Firebase, Self) {
        let tree = Arc::new(Mutex::new(tree));
        let held = tree.clone();
        let faults = Arc::new(Mutex::new(Faults::default()));
        let scripted = faults.clone();
        let mock = Mock::with_body(move |head, body, n| {
            if head.starts_with("POST /token") {
                return token_reply(n);
            }
            if head.contains("messages:send") {
                let message = serde_json::from_str::<Value>(body).unwrap_or_default()["message"].take();
                let mut faults = scripted.lock().unwrap();
                let reply = faults.pushes.get(message["token"].as_str().unwrap_or_default()).cloned();
                faults.sent.push(message);
                let (status, body) = reply.unwrap_or((200, "{}".to_owned()));
                return Reply::Json { status, body };
            }
            let (method, path, shallow) = request_of(head);
            if scripted.lock().unwrap().paths.iter().any(|refused| path.starts_with(refused.as_str())) {
                return Reply::json(500, r#"{"error":"refused"}"#);
            }
            let value: Value = serde_json::from_str(body).unwrap_or_default();
            let mut tree = held.lock().unwrap();
            // A listen gets the node as it stands, then nothing.
            if head.to_ascii_lowercase().contains("accept: text/event-stream") {
                let event = serde_json::json!({ "path": "/", "data": find(&tree, path) });
                return Reply::Stream { first: format!("event: put\ndata: {event}\n\n"), every: None };
            }
            let answer = match method {
                "GET" => match find(&tree, path) {
                    Value::Object(children) if shallow => children.keys().map(|key| (key.clone(), Value::Bool(true))).collect(),
                    found => found.clone(),
                },
                "PUT" => {
                    write(&mut tree, path, value);
                    Value::Null
                }
                "PATCH" => {
                    for (key, value) in value.as_object().cloned().unwrap_or_default() {
                        write(&mut tree, &format!("{path}/{key}"), value);
                    }
                    Value::Null
                }
                "POST" => {
                    let id = format!("-push{n:06}");
                    write(&mut tree, &format!("{path}/{id}"), value);
                    serde_json::json!({ "name": id })
                }
                _ => {
                    write(&mut tree, path, Value::Null);
                    Value::Null
                }
            };
            Reply::json(200, &answer.to_string())
        })
        .await;
        (Firebase::against(&mock, Timeouts::default()), Self { tree, faults, mock })
    }

    /// Every FCM `message` sent so far.
    pub fn sent(&self) -> Vec<Value> {
        self.faults.lock().unwrap().sent.clone()
    }

    /// FCM answers `token`'s sends with `status` and `body`.
    pub fn refuse_push(&self, token: &str, status: u16, body: &str) {
        self.faults.lock().unwrap().pushes.insert(token.to_owned(), (status, body.to_owned()));
    }

    /// Every request for a database path starting with `path` fails.
    pub fn refuse_path(&self, path: &str) {
        self.faults.lock().unwrap().paths.push(path.to_owned());
    }

    /// No request is refused any more.
    pub fn accept_paths(&self) {
        self.faults.lock().unwrap().paths.clear();
    }

    /// The node at `path` now; null when there is none.
    pub fn at(&self, path: &str) -> Value {
        find(&self.tree.lock().unwrap(), path).clone()
    }

    pub fn set(&self, path: &str, value: Value) {
        write(&mut self.tree.lock().unwrap(), path, value);
    }

    /// Each GET so far: its path, and whether it was `shallow`.
    pub fn reads(&self) -> Vec<(String, bool)> {
        let requests = self.mock.requests.lock().unwrap();
        let reads = requests.iter().filter(|head| head.starts_with("GET "));
        reads.map(|head| request_of(head)).map(|(_, path, shallow)| (path.to_owned(), shallow)).collect()
    }

    /// How many requests changed the database.
    pub fn writes(&self) -> usize {
        ["PUT ", "PATCH ", "DELETE "].iter().map(|method| self.mock.requests.lock().unwrap().iter().filter(|head| head.starts_with(method)).count()).sum()
    }
}

/// A request's method, database path and whether it asks for the keys alone.
fn request_of(head: &str) -> (&str, &str, bool) {
    let mut words = head.split(' ');
    let (method, target) = (words.next().unwrap_or_default(), words.next().unwrap_or_default());
    let (path, query) = target.split_once('?').unwrap_or((target, ""));
    let path = path.trim_start_matches('/').trim_end_matches(".json");
    (method, path, query.contains("shallow=true"))
}
