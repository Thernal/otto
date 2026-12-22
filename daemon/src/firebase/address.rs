//! Where the project's Realtime Database is. Nobody types it: Google names it to the service account, and it is kept in
//! `~/.config/otto/firebase.json` for the starts with no network. One written there by hand is taken as it is.

use super::auth::TokenSource;
use anyhow::{Context, Result, bail};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::path::Path;
use std::time::Duration;

pub(super) const MANAGEMENT: &str = "https://firebasedatabase.googleapis.com";

#[derive(Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct Address {
    /// The project it was looked up for: a key of another project asks again.
    project_id: Option<String>,
    database_url: String,
}

/// The address kept in `file` for `project`.
pub(super) fn kept(file: &Path, project: &str) -> Option<String> {
    let address: Address = serde_json::from_slice(&std::fs::read(file).ok()?).ok()?;
    let url = address.database_url.trim().trim_end_matches('/').to_owned();
    (!url.is_empty() && address.project_id.is_none_or(|of| of == project)).then_some(url)
}

pub(super) fn keep(file: &Path, project: &str, url: &str) -> Result<()> {
    let address = Address { project_id: Some(project.to_owned()), database_url: url.to_owned() };
    Ok(crate::paths::write_atomic(file, &serde_json::to_vec_pretty(&address)?)?)
}

/// Asks Google (at `management`) for the address of the key's project: its default database, else the first it has.
pub(super) async fn look_up(http: &reqwest::Client, tokens: &TokenSource, management: &str, timeout: Duration) -> Result<String> {
    let project = tokens.project_id();
    let token = tokens.token(http).await?;
    let url = format!("{management}/v1beta/projects/{project}/locations/-/instances");
    let response = http.get(url).bearer_auth(token).timeout(timeout).send().await?;
    let status = response.status();
    let reply: Value = response.json().await.unwrap_or_default();
    if !status.is_success() {
        bail!("{status} {}", reply["error"]["message"].as_str().unwrap_or_default());
    }
    let instances = reply["instances"].as_array().map(Vec::as_slice).unwrap_or_default();
    let active = || instances.iter().filter(|instance| instance["state"] == "ACTIVE");
    active()
        .find(|instance| instance["type"] == "DEFAULT_DATABASE")
        .or_else(|| active().next())
        .and_then(|instance| instance["databaseUrl"].as_str())
        .map(str::to_owned)
        .with_context(|| format!("the project {project} has no Realtime Database yet: make one in the Firebase console"))
}

#[cfg(test)]
mod tests {
    use super::super::testing::{Mock, Reply, account_json, token_reply};
    use super::*;

    const WAIT: Duration = Duration::from_secs(2);

    async fn asked(status: u16, reply: &'static str) -> Result<String> {
        let mock = Mock::start(move |head, n| {
            if head.starts_with("POST /token") {
                return token_reply(n);
            }
            assert!(head.starts_with("GET /v1beta/projects/p/locations/-/instances"), "{head}");
            Reply::json(status, reply)
        })
        .await;
        let tokens = TokenSource::from_json(account_json(&mock.url("/token")).as_bytes(), WAIT).unwrap();
        look_up(&reqwest::Client::new(), &tokens, &mock.url(""), WAIT).await
    }

    #[tokio::test]
    async fn google_names_the_project_s_default_database() {
        let reply = r#"{"instances":[
            {"type":"USER_DATABASE","state":"ACTIVE","databaseUrl":"https://other.firebaseio.com"},
            {"type":"DEFAULT_DATABASE","state":"ACTIVE","databaseUrl":"https://p-default-rtdb.europe-west1.firebasedatabase.app"}]}"#;
        assert_eq!(asked(200, reply).await.unwrap(), "https://p-default-rtdb.europe-west1.firebasedatabase.app");
        let off = r#"{"instances":[{"type":"DEFAULT_DATABASE","state":"DISABLED","databaseUrl":"https://off.firebaseio.com"}]}"#;
        for none in ["{}", off] {
            let error = asked(200, none).await.unwrap_err().to_string();
            assert!(error.contains("the project p has no Realtime Database yet"), "{error}");
        }
        let error = asked(403, r#"{"error":{"message":"The API has not been used in project p"}}"#).await.unwrap_err();
        assert!(error.to_string().contains("403") && error.to_string().contains("has not been used"), "{error}");
    }

    #[test]
    fn an_address_is_kept_for_its_project_alone() {
        let file = std::env::temp_dir().join(format!("otto-address-{}.json", std::process::id()));
        assert_eq!(kept(&file, "p"), None);
        keep(&file, "p", "https://p.firebaseio.com").unwrap();
        assert_eq!(kept(&file, "p").as_deref(), Some("https://p.firebaseio.com"));
        assert_eq!(kept(&file, "q"), None, "a key of another project");
        std::fs::write(&file, r#"{ "databaseUrl": "https://by-hand.firebaseio.com/" }"#).unwrap();
        assert_eq!(kept(&file, "q").as_deref(), Some("https://by-hand.firebaseio.com"));
        std::fs::write(&file, r#"{ "databaseUrl": "" }"#).unwrap();
        assert_eq!(kept(&file, "q"), None);
        std::fs::remove_file(&file).unwrap();
    }
}
