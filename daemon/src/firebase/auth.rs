//! The service account's OAuth2 access token (JWT bearer grant), cached until a minute before it expires.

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

#[derive(Deserialize)]
struct TokenResponse {
    access_token: String,
    expires_in: u64,
}

pub struct TokenSource {
    account: ServiceAccount,
    key: EncodingKey,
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
        Ok(Self { account, key, cached: StdMutex::new(None), refresh: Mutex::new(()), timeout })
    }

    pub fn project_id(&self) -> &str {
        &self.account.project_id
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
        let now = chrono::Utc::now().timestamp();
        let claims = Claims {
            iss: &self.account.client_email,
            scope: SCOPES,
            aud: &self.account.token_uri,
            iat: now,
            exp: now + 3600,
        };
        let assertion = jsonwebtoken::encode(&Header::new(Algorithm::RS256), &claims, &self.key)?;
        let response = http
            .post(&self.account.token_uri)
            .timeout(self.timeout)
            .form(&[("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer"), ("assertion", &assertion)])
            .send()
            .await?;
        if !response.status().is_success() {
            bail!("token request: {} {}", response.status(), response.text().await.unwrap_or_default());
        }
        let body: TokenResponse = response.json().await?;
        let expires = SystemTime::now() + Duration::from_secs(body.expires_in);
        *self.cached.lock().unwrap_or_else(|poisoned| poisoned.into_inner()) = Some((body.access_token.clone(), expires));
        Ok(body.access_token)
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
