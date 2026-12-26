//! The token a database request carries, cached until a minute before it expires: the service account's OAuth2 access
//! token (JWT bearer grant), or in another person's Firebase the ID token of the guest this computer is there.

use super::Google;
use anyhow::{Context, Result, bail};
use jsonwebtoken::{Algorithm, EncodingKey, Header};
use serde::{Deserialize, Serialize};
use std::path::Path;
use std::sync::Mutex as StdMutex;
use std::time::{Duration, SystemTime};
use tokio::sync::Mutex;

const SCOPES: &str = "https://www.googleapis.com/auth/firebase.database \
    https://www.googleapis.com/auth/userinfo.email \
    https://www.googleapis.com/auth/firebase.messaging \
    https://www.googleapis.com/auth/cloud-platform";

#[derive(Deserialize)]
struct ServiceAccount {
    project_id: String,
    client_email: String,
    private_key: String,
    token_uri: String,
}

#[derive(Serialize)]
struct Claims<'a> {
    iss: &'a str,
    scope: &'a str,
    aud: &'a str,
    iat: i64,
    exp: i64,
}

/// What signs a guest in once, as `uid`.
#[derive(Serialize)]
struct CustomClaims<'a> {
    iss: &'a str,
    sub: &'a str,
    aud: &'a str,
    uid: &'a str,
    iat: i64,
    exp: i64,
}

const CUSTOM_AUDIENCE: &str = "https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit";

#[derive(Deserialize)]
struct TokenResponse {
    access_token: String,
    expires_in: u64,
}

/// A guest's token; its life is a number in a text.
#[derive(Deserialize)]
struct GuestResponse {
    id_token: String,
    expires_in: String,
}

/// What a token is asked with.
enum Grant {
    Account { account: ServiceAccount, key: EncodingKey },
    Guest { url: String, refresh_token: String },
}

pub struct TokenSource {
    grant: Grant,
    /// The token and its wall-clock expiry. `Instant` does not advance while a Mac sleeps, `SystemTime` does.
    /// Never held across an await.
    cached: StdMutex<Option<(String, SystemTime)>>,
    /// Single-flight gate: one token request at a time; the cache itself stays free for readers.
    refresh: Mutex<()>,
    /// The token request's timeout.
    timeout: Duration,
}

impl TokenSource {
    pub fn load(path: &Path, timeout: Duration) -> Result<Self> {
        Self::from_json(&std::fs::read(path)?, timeout)
    }

    pub(super) fn from_json(json: &[u8], timeout: Duration) -> Result<Self> {
        let account: ServiceAccount = serde_json::from_slice(json)?;
        let key = EncodingKey::from_rsa_pem(account.private_key.as_bytes()).context("the private key")?;
        Ok(Self::of(Grant::Account { account, key }, timeout))
    }

    /// A guest's, who signed in once and holds `refresh_token` since.
    pub(super) fn guest(google: Google, api_key: &str, refresh_token: &str, timeout: Duration) -> Result<Self> {
        let url = reqwest::Url::parse_with_params(&format!("{}/v1/token", google.tokens), [("key", api_key)])?;
        Ok(Self::of(Grant::Guest { url: url.into(), refresh_token: refresh_token.to_owned() }, timeout))
    }

    fn of(grant: Grant, timeout: Duration) -> Self {
        Self { grant, cached: StdMutex::new(None), refresh: Mutex::new(()), timeout }
    }

    /// The service account's project; a guest has none.
    pub fn project_id(&self) -> &str {
        match &self.grant {
            Grant::Account { account, .. } => &account.project_id,
            Grant::Guest { .. } => "",
        }
    }

    /// A token that signs its holder in as `uid`, within the hour.
    pub(super) fn custom_token(&self, uid: &str) -> Result<String> {
        let Grant::Account { account, key } = &self.grant else { bail!("a guest invites nobody") };
        let now = chrono::Utc::now().timestamp();
        let claims =
            CustomClaims { iss: &account.client_email, sub: &account.client_email, aud: CUSTOM_AUDIENCE, uid, iat: now, exp: now + 3600 };
        Ok(jsonwebtoken::encode(&Header::new(Algorithm::RS256), &claims, key)?)
    }

    fn fresh(&self) -> Option<String> {
        let cached = self.cached.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        match cached.as_ref() {
            Some((token, expires)) if *expires > SystemTime::now() + Duration::from_secs(60) => Some(token.clone()),
            _ => None,
        }
    }

    /// Drops `stale` from the cache (the server refused it); a newer token another call already minted stays.
    pub fn invalidate(&self, stale: &str) {
        let mut cached = self.cached.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        if cached.as_ref().is_some_and(|(token, _)| token == stale) {
            *cached = None;
        }
    }

    /// When the cached token ends; `None` when there is none.
    pub fn expires_at(&self) -> Option<SystemTime> {
        self.cached.lock().unwrap_or_else(|poisoned| poisoned.into_inner()).as_ref().map(|(_, expires)| *expires)
    }

    pub async fn token(&self, http: &reqwest::Client) -> Result<String> {
        if let Some(token) = self.fresh() {
            return Ok(token);
        }
        let _flight = self.refresh.lock().await;
        if let Some(token) = self.fresh() {
            return Ok(token); // another call minted it while this one waited
        }
        let request = match &self.grant {
            Grant::Account { account, key } => {
                let now = chrono::Utc::now().timestamp();
                let claims = Claims {
                    iss: &account.client_email,
                    scope: SCOPES,
                    aud: &account.token_uri,
                    iat: now,
                    exp: now + 3600,
                };
                let assertion = jsonwebtoken::encode(&Header::new(Algorithm::RS256), &claims, key)?;
                let grant = [("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer"), ("assertion", &assertion)];
                http.post(&account.token_uri).form(&grant)
            }
            Grant::Guest { url, refresh_token } => {
                http.post(url).form(&[("grant_type", "refresh_token"), ("refresh_token", refresh_token)])
            }
        };
        // `without_url`: a guest's carries the project's key.
        let response = request.timeout(self.timeout).send().await.map_err(reqwest::Error::without_url)?;
        if !response.status().is_success() {
            bail!("token request: {} {}", response.status(), response.text().await.unwrap_or_default());
        }
        let (token, life) = match &self.grant {
            Grant::Account { .. } => {
                let body: TokenResponse = response.json().await?;
                (body.access_token, body.expires_in)
            }
            Grant::Guest { .. } => {
                let body: GuestResponse = response.json().await.map_err(reqwest::Error::without_url)?;
                (body.id_token, body.expires_in.parse().context("a token's life")?)
            }
        };
        let expires = SystemTime::now() + Duration::from_secs(life);
        *self.cached.lock().unwrap_or_else(|poisoned| poisoned.into_inner()) = Some((token.clone(), expires));
        Ok(token)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::firebase::testing::{Mock, Reply, account_json, token_reply};

    #[tokio::test]
    async fn an_expired_wall_clock_token_is_minted_again() {
        let mock = Mock::start(|_, n| token_reply(n)).await;
        let source = TokenSource::from_json(account_json(&mock.url("/token")).as_bytes(), Duration::from_secs(5)).unwrap();
        let http = reqwest::Client::new();
        assert_eq!(source.token(&http).await.unwrap(), "t0");
        assert_eq!(source.token(&http).await.unwrap(), "t0", "still valid");
        // The wall clock passes the expiry (a sleep): the monotonic clock would not have moved.
        *source.cached.lock().unwrap() = Some(("t0".into(), SystemTime::now() - Duration::from_secs(1)));
        assert_eq!(source.token(&http).await.unwrap(), "t1");
    }

    #[tokio::test]
    async fn a_hung_token_endpoint_times_out_and_blocks_no_other_call() {
        let mock = Mock::start(|_, _| Reply::Hang).await;
        let source =
            std::sync::Arc::new(TokenSource::from_json(account_json(&mock.url("/token")).as_bytes(), Duration::from_millis(300)).unwrap());
        let http = reqwest::Client::new();
        let stuck = {
            let (source, http) = (source.clone(), http.clone());
            tokio::spawn(async move { source.token(&http).await })
        };
        tokio::time::sleep(Duration::from_millis(100)).await;
        // A call with a valid cached token is not held up by the refresh in flight.
        *source.cached.lock().unwrap() = Some(("ok".into(), SystemTime::now() + Duration::from_secs(3600)));
        let started = std::time::Instant::now();
        assert_eq!(source.token(&http).await.unwrap(), "ok");
        assert!(started.elapsed() < Duration::from_millis(100), "the cache is free while a refresh hangs");
        // The hung request ends in an error at its timeout instead of hanging.
        let result = tokio::time::timeout(Duration::from_secs(3), stuck).await.expect("it timed out by itself").unwrap();
        assert!(result.is_err());
    }
}
