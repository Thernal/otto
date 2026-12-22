//! Writes `~/.config/otto/health.json` every minute (`crate::health`), which `otto doctor` reads.

use super::Daemon;
use crate::health::{Health, Token};
use crate::log::{log, now_ms, redact};
use std::sync::Arc;
use std::time::Duration;

/// The first one comes soon after the start, once the streams had the time to open.
const FIRST: Duration = Duration::from_secs(5);

pub async fn keep(daemon: Arc<Daemon>) {
    tokio::time::sleep(FIRST).await;
    loop {
        let health = daemon.health().await;
        let written = serde_json::to_vec_pretty(&health)
            .map_err(std::io::Error::from)
            .and_then(|json| crate::paths::write_atomic(&crate::paths::health(), &json));
        if let Err(error) = written {
            log!("health: not written: {error}");
        }
        tokio::time::sleep(crate::health::EVERY).await;
    }
}

impl Daemon {
    async fn health(&self) -> Health {
        let token = match self.firebase.token_expiry().await {
            Ok(expires_at) => Token { expires_at, error: None },
            Err(error) => Token { expires_at: None, error: Some(redact(&format!("{error:#}")).into_owned()) },
        };
        Health {
            written_at: now_ms(),
            started_at: self.started_at,
            version: env!("CARGO_PKG_VERSION").to_owned(),
            sha: env!("OTTO_GIT_SHA").to_owned(),
            emulator: self.firebase.is_emulator(),
            alone: self.firebase.is_off(),
            token,
            open_streams: self.firebase.open_streams(),
            listens: self.firebase.listens(),
            adb_trouble: self.adb_trouble().await,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::firebase::testing::Fake;
    use serde_json::json;

    #[tokio::test]
    async fn health_names_each_listener_and_counts_the_streams() {
        let (firebase, _database) = Fake::start(json!({})).await;
        let daemon = Daemon::for_test(firebase, "m1");
        let mut events = daemon.firebase.listen("commands/m1");
        events.recv().await.unwrap();
        let health = daemon.health().await;
        assert_eq!((health.open_streams, health.listens.len()), (1, 1));
        assert_eq!(health.listens[0].path, "commands/m1");
        assert!(health.listens[0].connected && health.listens[0].last_ok_at.is_some());
        assert!(health.token.error.is_none(), "{:?}", health.token);
        assert_eq!(health.emulator, health.token == Token::default());
        let json = serde_json::to_value(&health).unwrap();
        assert_eq!(json["openStreams"], 1);
        assert!(json["listens"][0]["lastOkAt"].is_i64() && json["sha"].is_string(), "{json}");
    }
}
