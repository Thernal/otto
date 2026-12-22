//! The daily look for a newer Otto (`crate::update`): the owner is told once for each, and nothing is done about it here.

use super::{Daemon, settings::settings};
use crate::log::{log, now_ms};
use crate::protocol::{InboxKind, InboxMessage};
use crate::update::{self, Newer, Seen};
use std::sync::Arc;
use std::time::Duration;

/// Not at the start, when everything else is.
const FIRST: Duration = Duration::from_secs(5 * 60);
const EVERY: Duration = Duration::from_secs(24 * 60 * 60);

pub async fn keep(daemon: Arc<Daemon>) {
    tokio::time::sleep(FIRST).await;
    loop {
        if settings().updates {
            match update::look_here().await {
                Ok(newer) => daemon.tell_newer(newer).await,
                // Offline, or a remote that asks for a password: tomorrow again.
                Err(error) => log!("update: not looked at: {error:#}"),
            }
        }
        tokio::time::sleep(EVERY).await;
    }
}

impl Daemon {
    /// Keeps what a look found, and tells the owner of it unless they were told of this very one.
    async fn tell_newer(&self, newer: Option<Newer>) {
        let seen = Seen::read();
        let news = newer.as_ref().filter(|newer| seen.told.as_ref() != Some(&newer.tip));
        let told = match news {
            Some(newer) => {
                let text = update::line(newer);
                log!("update: {text}");
                self.tell_of_update("Otto", text).await.then(|| newer.tip.clone()).or(seen.told)
            }
            None => seen.told,
        };
        Seen { newer, told }.write();
    }

    /// A notification on the owner's phones; with none paired, on this computer. Whether anyone was reached.
    async fn tell_of_update(&self, title: &str, text: String) -> bool {
        if self.devices().await.is_ok_and(|devices| !devices.is_empty()) {
            let message = InboxMessage {
                kind: InboxKind::Notification,
                mac_id: self.mac.id.clone(),
                mac: self.mac.name(),
                session_id: String::new(),
                account_id: String::new(),
                alias: String::new(),
                project: "otto".to_owned(),
                title: title.to_owned(),
                text,
                status: None,
                voice_text: None,
                failure: None,
                message_id: None,
                role: None,
                task_id: None,
                about_task_id: None,
                action_id: None,
                file: None,
                reply_to: None,
                profile: None,
                say: None,
                quiet: false,
                created_at: now_ms(),
            };
            return match self.deliver(&message, true).await {
                Ok(_) => true,
                Err(error) => {
                    log!("update: not told: {error:#}");
                    false
                }
            };
        }
        let mut shown = if cfg!(target_os = "macos") {
            let mut script = tokio::process::Command::new("osascript");
            // The words are arguments of the script, never part of it.
            script.args(["-e", "on run {body, head}", "-e", "display notification body with title head", "-e", "end run", &text, title]);
            script
        } else {
            let mut notify = tokio::process::Command::new("notify-send");
            notify.args([title, &text]);
            notify
        };
        shown.kill_on_drop(true);
        let shown = tokio::time::timeout(Duration::from_secs(10), shown.output()).await;
        matches!(shown, Ok(Ok(output)) if output.status.success())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::firebase::testing::Fake;
    use serde_json::json;

    #[tokio::test]
    async fn each_update_is_told_once() {
        let phone = json!({ "name": "Phone", "platform": "android", "fcmToken": "t", "publicKey": "k", "pairedAt": 1, "lastSeenAt": 1 });
        let (firebase, fake) = Fake::start(json!({ "devices": { "d1": phone } })).await;
        let daemon = Daemon::for_test(firebase, "m1");
        let newer = |tip: &str| Some(Newer { tip: tip.to_owned(), count: 2, commits: Vec::new(), is_app: false });
        for (tip, pushes) in [("aaaaaaa", 1), ("aaaaaaa", 1), ("bbbbbbb", 2)] {
            daemon.tell_newer(newer(tip)).await;
            assert_eq!(fake.sent().len(), pushes, "{tip}");
        }
        assert!(fake.sent()[0]["data"]["body"].as_str().unwrap().contains("2 commits"));
        assert_eq!(Seen::read().newer, newer("bbbbbbb"));
        // Updated: nothing to say of it, in the doctor either.
        daemon.tell_newer(None).await;
        assert_eq!((fake.sent().len(), Seen::read().newer), (2, None));
    }
}
