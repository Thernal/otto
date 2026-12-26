//! Firebase over REST — there is no Admin SDK for Rust. The service account's OAuth2 token authorizes the
//! Realtime Database (REST, and its event stream for listening) and FCM HTTP v1. With
//! `FIREBASE_DATABASE_EMULATOR_HOST` set, the database is the local emulator, as admin, and push is skipped. With no
//! service account's key there is no Firebase: the database is held in memory, and this computer works alone.

mod address;
mod auth;
mod database;
pub use database::{Event, Listen};
mod memory;
mod messaging;
#[cfg(test)]
pub(crate) mod testing;

pub use messaging::Urgency;
pub use messaging::Unregistered;
#[cfg(test)]
pub(crate) use messaging::DATA_LIMIT;

use crate::log::{log, now_ms};
use anyhow::{Context, Result};
use auth::TokenSource;
use memory::Memory;
use std::collections::{BTreeMap, HashSet};
use std::env;
use std::sync::{Arc, Mutex};
use std::sync::atomic::{AtomicU64, AtomicUsize};
use std::time::Duration;

/// The emulator's database: of a `demo-` project, which the Firebase CLI never takes for a real one.
const EMULATOR_NAMESPACE: &str = "demo-otto-default-rtdb";

const FCM_URL: &str = "https://fcm.googleapis.com";

/// Where a guest of another person's Firebase signs in, and gets each new token.
#[derive(Clone, Copy)]
pub struct Google {
    pub sign_in: &'static str,
    pub tokens: &'static str,
}

pub const GOOGLE: Google =
    Google { sign_in: "https://identitytoolkit.googleapis.com", tokens: "https://securetoken.googleapis.com" };

/// Signs in with an invitation's `token`, once: the refresh token, which has no end.
pub async fn sign_in(google: Google, api_key: &str, token: &str) -> Result<String> {
    #[derive(serde::Deserialize)]
    #[serde(rename_all = "camelCase")]
    struct SignedIn {
        refresh_token: String,
    }
    let url = format!("{}/v1/accounts:signInWithCustomToken", google.sign_in);
    let body = serde_json::json!({ "token": token, "returnSecureToken": true });
    let request = reqwest::Client::new().post(url).query(&[("key", api_key)]).json(&body);
    let response = request.timeout(Timeouts::default().request).send().await.map_err(reqwest::Error::without_url)?;
    if !response.status().is_success() {
        anyhow::bail!("signing in: {} {}", response.status(), response.text().await.unwrap_or_default());
    }
    Ok(response.json::<SignedIn>().await.map_err(reqwest::Error::without_url)?.refresh_token)
}

/// How long each kind of call may take; tests use short ones.
#[derive(Clone, Copy)]
struct Timeouts {
    connect: Duration,
    /// A whole REST or token request.
    request: Duration,
    /// An event stream that sends nothing, not even a keep-alive (RTDB sends one about every 30 s).
    sse_idle: Duration,
    /// Reconnecting a listener: exponential from `backoff_min` to `backoff_max`, with jitter.
    backoff_min: Duration,
    backoff_max: Duration,
}

impl Default for Timeouts {
    fn default() -> Self {
        Self {
            connect: Duration::from_secs(10),
            request: Duration::from_secs(30),
            sse_idle: Duration::from_secs(75),
            backoff_min: Duration::from_secs(1),
            backoff_max: Duration::from_secs(60),
        }
    }
}

#[derive(Clone)]
pub struct Firebase {
    inner: Arc<Inner>,
}

struct Inner {
    http: reqwest::Client,
    backend: Backend,
    database_url: String,
    fcm_url: String,
    timeouts: Timeouts,
    /// The event streams connected now.
    streams: AtomicUsize,
    /// Every listener there is, by a number of its own: what its stream last heard.
    listens: Mutex<BTreeMap<u64, Listen>>,
    listened: AtomicU64,
    /// The FCM tokens found dead, so each is cleared and logged once.
    dead_tokens: Mutex<HashSet<String>>,
}

#[allow(clippy::large_enum_variant)] // one instance, behind an Arc
enum Backend {
    Live { tokens: TokenSource, project_id: String },
    Emulator { base: String },
    /// Another person's database, where this computer is a guest; with no tokens, one who only reads what is open.
    Guest { tokens: Option<TokenSource> },
    /// No Firebase; with why, when a key is there and its database is not found.
    Memory { database: Memory, trouble: Option<String> },
}

impl Firebase {
    /// The emulator, the project of the service account's key, or neither.
    pub async fn connect() -> Result<Self> {
        if let Some(host) = env::var("FIREBASE_DATABASE_EMULATOR_HOST").ok().filter(|host| !host.is_empty()) {
            return Self::new(Backend::Emulator { base: format!("http://{host}") }, String::new());
        }
        let path = crate::paths::service_account();
        if !path.exists() {
            return Ok(Self::in_memory(None));
        }
        let timeouts = Timeouts::default();
        let tokens = TokenSource::load(&path, timeouts.request)
            .with_context(|| format!("reading the service account key {}", path.display()))?;
        let project_id = tokens.project_id().to_owned();
        let file = crate::paths::firebase();
        let url = match address::kept(&file, &project_id) {
            Some(url) => url,
            None => match address::look_up(&reqwest::Client::new(), &tokens, address::MANAGEMENT, timeouts.request).await {
                Ok(url) => {
                    log!("firebase: the database of {project_id} is {url}");
                    address::keep(&file, &project_id, &url)?;
                    url
                }
                Err(error) => {
                    let trouble = format!(
                        "the database of {project_id} is not found, so Firebase is off until the daemon starts again: {error:#}. Its \
                         address can be written to {} too: {{ \"databaseUrl\": \"https://…\" }}",
                        file.display()
                    );
                    log!("firebase: {trouble}");
                    return Ok(Self::in_memory(Some(trouble)));
                }
            },
        };
        Self::new(Backend::Live { tokens, project_id }, url)
    }

    fn new(backend: Backend, database_url: String) -> Result<Self> {
        let timeouts = Timeouts::default();
        // No total timeout on the client: an event stream lives for hours. Each call sets its own.
        let http = reqwest::Client::builder().connect_timeout(timeouts.connect).build()?;
        Ok(Self {
            inner: Arc::new(Inner {
                http,
                backend,
                database_url,
                fcm_url: FCM_URL.to_owned(),
                timeouts,
                streams: AtomicUsize::new(0),
                listens: Default::default(),
                listened: AtomicU64::new(0),
                dead_tokens: Default::default(),
            }),
        })
    }

    /// The database at `url` as the guest who holds `refresh_token`.
    pub fn guest(google: Google, url: &str, api_key: &str, refresh_token: &str) -> Result<Self> {
        let tokens = TokenSource::guest(google, api_key, refresh_token, Timeouts::default().request)?;
        Self::new(Backend::Guest { tokens: Some(tokens) }, url.trim_end_matches('/').to_owned())
    }

    /// The database at `url` as nobody: an invitation is read this way.
    pub fn stranger(url: &str) -> Result<Self> {
        Self::new(Backend::Guest { tokens: None }, url.trim_end_matches('/').to_owned())
    }

    /// A token that signs its holder in to this Firebase as `uid`, within the hour.
    pub fn custom_token(&self, uid: &str) -> Result<String> {
        match &self.inner.backend {
            Backend::Live { tokens, .. } => tokens.custom_token(uid),
            _ => anyhow::bail!("an invitation needs a Firebase project, and this computer has none"),
        }
    }

    pub fn database_url(&self) -> &str {
        &self.inner.database_url
    }

    pub fn in_memory(trouble: Option<String>) -> Self {
        Self::new(Backend::Memory { database: Memory::default(), trouble }, String::new()).expect("a client")
    }

    /// The service account's access token and project, for the Google APIs besides the database (App
    /// Distribution); `None` against the emulator and with no Firebase.
    pub async fn google(&self) -> Result<Option<(String, String, reqwest::Client)>> {
        match &self.inner.backend {
            Backend::Live { tokens, project_id } => {
                Ok(Some((tokens.token(&self.inner.http).await?, project_id.clone(), self.inner.http.clone())))
            }
            _ => Ok(None),
        }
    }

    /// A client whose every call fails at once — the network off.
    #[cfg(test)]
    pub fn unreachable() -> Self {
        Self::at("http://127.0.0.1:1".to_owned())
    }

    /// A client of the database at `base`, as of an emulator.
    #[cfg(test)]
    pub fn at(base: String) -> Self {
        Self::new(Backend::Emulator { base }, String::new()).expect("a client")
    }

    /// Makes sure there is a token, minting one when the cached one is over: when it ends, in ms since the epoch;
    /// `None` against the emulator and with no Firebase, which take none.
    pub async fn token_expiry(&self) -> Result<Option<i64>> {
        let tokens = match &self.inner.backend {
            Backend::Live { tokens, .. } => tokens,
            Backend::Memory { trouble: Some(trouble), .. } => anyhow::bail!("{trouble}"),
            _ => return Ok(None),
        };
        tokens.token(&self.inner.http).await?;
        let expires = tokens.expires_at().and_then(|at| at.duration_since(std::time::UNIX_EPOCH).ok());
        Ok(expires.map(|since| since.as_millis() as i64))
    }

    pub fn is_emulator(&self) -> bool {
        matches!(self.inner.backend, Backend::Emulator { .. })
    }

    /// No Firebase: no phone and no other computer is reached.
    pub fn is_off(&self) -> bool {
        matches!(self.inner.backend, Backend::Memory { .. })
    }
}

/// A Firebase push id: 8 characters of the time, then 12 random ones — time-ordered, as Firebase's own, so a node
/// can be named before it is written (offline, the ask is still shown to the desktop).
pub fn push_id() -> String {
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
