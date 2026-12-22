//! FCM HTTP v1: data-only messages to one device.

use super::{Backend, Firebase};
use crate::log::log;
use crate::protocol::{AskKind, AskOption, Device, InboxKind, Platform, Push, PushKind};
use anyhow::{Result, bail};
use serde_json::{Value, json};
use std::borrow::Cow;
use std::fmt;
use std::time::Duration;

/// The most a push's data takes, as JSON: FCM refuses a message whose data is over 4 KB.
pub const DATA_LIMIT: usize = 3584;
/// The lengths a choice's labels are cut to, in turn, until the data fits.
const LABEL_LENGTHS: [usize; 3] = [40, 20, 10];

/// How a push is delivered: an ask must reach the phone before the session stops waiting.
pub enum Urgency {
    Normal,
    /// High priority, dropped after the time left.
    High { ttl: Duration },
}

/// FCM no longer knows the token (`UNREGISTERED`, or 404): the app was removed, or has a new one.
#[derive(Debug)]
pub struct Unregistered;

impl fmt::Display for Unregistered {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str("fcm: the token is not registered")
    }
}

impl std::error::Error for Unregistered {}

impl Firebase {
    /// `push` to a paired device; nothing for one with no token (a desktop, or a token found dead). A failure is
    /// logged here; a dead token is cleared, so the phone's next one takes its place.
    pub async fn push_device(&self, device_id: &str, device: &Device, push: &Push, urgency: Urgency) -> Result<()> {
        let Some(token) = device.fcm_token.as_deref().filter(|token| !token.is_empty()) else { return Ok(()) };
        let Err(error) = self.send_push(token, device.platform, push, urgency).await else { return Ok(()) };
        if error.is::<Unregistered>() {
            self.clear_token(device_id, &device.name, token).await;
        } else {
            log!("push to {device_id} ({}): {error:#}", device.name);
        }
        Err(error)
    }

    /// Empties `devices/{id}/fcmToken` — once per token, and only while it still is `token`: a phone may have written
    /// a new one meanwhile, and an unpaired one must not come back. Empty rather than removed: the rules let the
    /// phone replace a token, not add one.
    async fn clear_token(&self, device_id: &str, name: &str, token: &str) {
        let first = self.inner.dead_tokens.lock().is_ok_and(|mut dead| dead.insert(token.to_owned()));
        if !first {
            return;
        }
        let path = format!("devices/{device_id}/fcmToken");
        let cleared = async {
            if self.get::<String>(&path).await?.as_deref() != Some(token) {
                return anyhow::Ok(false);
            }
            self.put(&path, &"").await?;
            Ok(true)
        };
        match cleared.await {
            Ok(true) => log!("push to {device_id} ({name}): its FCM token is dead, cleared until the app writes a new one"),
            Ok(false) => {}
            Err(error) => {
                log!("push to {device_id} ({name}): clearing its dead FCM token: {error:#}");
                if let Ok(mut dead) = self.inner.dead_tokens.lock() {
                    dead.remove(token); // tried again at the next push
                }
            }
        }
    }

    async fn send_push(&self, fcm_token: &str, platform: Platform, push: &Push, urgency: Urgency) -> Result<()> {
        let push = capped(push);
        let Backend::Live { tokens, project_id } = &self.inner.backend else {
            log!("push skipped (emulator): {}", serde_json::to_string(&push)?);
            return Ok(());
        };
        let message = message(fcm_token, platform, &push, urgency);
        let url = format!("{}/v1/projects/{project_id}/messages:send", self.inner.fcm_url);
        for attempt in 0..2 {
            let token = tokens.token(&self.inner.http).await?;
            let response = self
                .inner
                .http
                .post(&url)
                .timeout(self.inner.timeouts.request)
                .bearer_auth(&token)
                .json(&message)
                .send()
                .await?;
            let status = response.status();
            if attempt == 0 && matches!(status.as_u16(), 401 | 403) {
                tokens.invalidate(&token); // revoked or expired early: mint a new one, once
                continue;
            }
            if !status.is_success() {
                let body = response.text().await.unwrap_or_default();
                if status.as_u16() == 404 || is_unregistered(&body) {
                    return Err(Unregistered.into());
                }
                bail!("fcm: {status} {body}");
            }
            break;
        }
        Ok(())
    }
}

/// Whether FCM's error names `UNREGISTERED`: `error.details[].errorCode`.
fn is_unregistered(body: &str) -> bool {
    let body: Value = serde_json::from_str(body).unwrap_or_default();
    body["error"]["details"]
        .as_array()
        .is_some_and(|details| details.iter().any(|detail| detail["errorCode"] == "UNREGISTERED"))
}

/// The request's body. A session's inbox notifications collapse into the latest one while the phone is away; Otto's
/// chat does not — each of its messages is its own.
fn message(token: &str, platform: Platform, push: &Push, urgency: Urgency) -> Value {
    let collapse = push
        .session_id
        .as_deref()
        .filter(|_| push.kind == PushKind::Inbox && push.inbox_kind != Some(InboxKind::Otto));
    let mut android = match urgency {
        Urgency::Normal => json!({ "priority": "NORMAL" }),
        Urgency::High { ttl } => json!({ "priority": "HIGH", "ttl": format!("{}s", ttl.as_secs()) }),
    };
    if let Some(key) = collapse {
        android["collapse_key"] = json!(key);
    }
    let mut message = json!({ "token": token, "data": push, "android": android });
    if platform == Platform::Ios {
        // Wakes the app in the background to draw the data-only message. APNs takes such a push only at priority 5
        // with the background type.
        let mut headers = json!({ "apns-priority": "5", "apns-push-type": "background" });
        if let Some(key) = collapse {
            headers["apns-collapse-id"] = json!(key);
        }
        message["apns"] = json!({ "headers": headers, "payload": { "aps": { "content-available": 1 } } });
    }
    json!({ "message": message })
}

fn size(push: &Push) -> usize {
    serde_json::to_vec(push).map_or(0, |data| data.len())
}

/// `push` with its data within [`DATA_LIMIT`]: the detail goes first (the phone reads it from the ask), then a choice's
/// labels are cut, then the body goes; then the buttons (the tap opens the app) with the body back if it fits, and
/// last the title is cut. An option's id is never cut, nor a
/// question's label: each is the answer the phone sends.
fn capped(push: &Push) -> Cow<'_, Push> {
    if size(push) <= DATA_LIMIT {
        return Cow::Borrowed(push);
    }
    let mut capped = push.clone();
    capped.detail = None;
    if size(&capped) <= DATA_LIMIT {
        return Cow::Owned(capped);
    }
    let options = push.options.as_deref().filter(|_| push.ask_kind == Some(AskKind::Choice));
    if let Some(options) = options.and_then(|json| serde_json::from_str::<Vec<AskOption>>(json).ok()) {
        for length in LABEL_LENGTHS {
            let cut: Vec<AskOption> = options
                .iter()
                .map(|option| AskOption { id: option.id.clone(), label: shortened(&option.label, length) })
                .collect();
            capped.options = serde_json::to_string(&cut).ok();
            if size(&capped) <= DATA_LIMIT {
                return Cow::Owned(capped);
            }
        }
    }
    capped.body = None;
    if size(&capped) > DATA_LIMIT && capped.options.is_some() {
        capped.options = None;
        capped.body = push.body.clone();
        if size(&capped) > DATA_LIMIT {
            capped.body = None;
        }
    }
    if size(&capped) > DATA_LIMIT {
        capped.title = capped.title.map(|title| shortened(&title, 100));
    }
    Cow::Owned(capped)
}

/// `text` in at most `length` characters, the last one `…` when that cut it.
fn shortened(text: &str, length: usize) -> String {
    if text.chars().count() <= length {
        return text.to_owned();
    }
    let cut: String = text.chars().take(length - 1).collect();
    format!("{cut}…")
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::firebase::testing::Fake;

    const GONE: &str = r#"{"error":{"code":404,"status":"NOT_FOUND","details":[{"errorCode":"UNREGISTERED"}]}}"#;

    fn push() -> Push {
        Push {
            kind: PushKind::Inbox,
            id: "-i1".to_owned(),
            session_id: Some("s1".to_owned()),
            ask_kind: None,
            options: None,
            title: Some("Otto CMP".to_owned()),
            body: Some("Done".to_owned()),
            detail: None,
            expires_at: None,
            mac_id: Some("m1".to_owned()),
            inbox_kind: Some(InboxKind::Notification),
            task_id: None,
            profile: None,
            route: None,
            quiet: None,
        }
    }

    fn device(token: &str) -> Device {
        serde_json::from_value(
            json!({ "name": "Pixel", "platform": "android", "fcmToken": token, "publicKey": "k", "pairedAt": 1, "lastSeenAt": 1 }),
        )
        .unwrap()
    }

    fn asking(kind: AskKind, options: &[AskOption]) -> Push {
        Push {
            kind: PushKind::Ask,
            ask_kind: Some(kind),
            options: Some(serde_json::to_string(options).unwrap()),
            body: Some("ə".repeat(200)),
            inbox_kind: None,
            ..push()
        }
    }

    fn options(push: &Push) -> Vec<AskOption> {
        serde_json::from_str(push.options.as_deref().unwrap()).unwrap()
    }

    #[test]
    fn a_session_s_inbox_pushes_collapse_and_an_iphone_is_woken() {
        let android = message("t", Platform::Android, &push(), Urgency::Normal);
        assert_eq!(android["message"]["android"], json!({ "priority": "NORMAL", "collapse_key": "s1" }));
        assert_eq!(android["message"].get("apns"), None);
        let ios = message("t", Platform::Ios, &push(), Urgency::Normal);
        assert_eq!(
            ios["message"]["apns"],
            json!({ "headers": { "apns-priority": "5", "apns-push-type": "background", "apns-collapse-id": "s1" }, "payload": { "aps": { "content-available": 1 } } })
        );
        // Neither an ask, nor a message of Otto's chat, nor a push of no session replaces another.
        let ask = Push { kind: PushKind::Ask, inbox_kind: None, ..push() };
        let otto = Push { inbox_kind: Some(InboxKind::Otto), ..push() };
        let ready = Push { session_id: None, ..push() };
        for other in [ask, otto, ready] {
            let sent = message("t", Platform::Ios, &other, Urgency::High { ttl: Duration::from_secs(60) });
            assert_eq!(sent["message"]["android"], json!({ "priority": "HIGH", "ttl": "60s" }));
            assert_eq!(sent["message"]["apns"]["headers"], json!({ "apns-priority": "5", "apns-push-type": "background" }));
        }
    }

    #[test]
    fn a_push_that_fits_is_left_as_it_is() {
        assert!(matches!(capped(&push()), Cow::Borrowed(_)));
    }

    #[test]
    fn a_choice_s_labels_are_cut_and_its_ids_kept() {
        let all: Vec<AskOption> =
            (0..40).map(|n| AskOption { id: format!("switch:{n}"), label: "Continue on another ".repeat(8) }).collect();
        let push = asking(AskKind::Choice, &all);
        let capped = capped(&push);
        assert!(size(&capped) <= DATA_LIMIT);
        let cut = options(&capped);
        assert_eq!(cut.len(), 40);
        assert!(cut.iter().zip(&all).all(|(cut, was)| cut.id == was.id && cut.label.ends_with('…')));
        assert_eq!(capped.body, push.body, "cutting the labels was enough");
    }

    #[test]
    fn the_body_goes_after_the_labels() {
        let all: Vec<AskOption> = (0..40).map(|n| AskOption { id: format!("o{n:02}"), label: "x".repeat(100) }).collect();
        let mut push = asking(AskKind::Choice, &all);
        push.title = Some("t".repeat(1350));
        let capped = capped(&push);
        assert!(size(&capped) <= DATA_LIMIT);
        assert_eq!(capped.body, None);
        assert_eq!(options(&capped)[0].label.chars().count(), 10);
    }

    #[test]
    fn a_question_s_labels_are_its_answers_so_the_buttons_go_whole() {
        let all: Vec<AskOption> = (0..40)
            .map(|n| format!("Answer number {n} {}", "long ".repeat(20)))
            .map(|label| AskOption { id: label.clone(), label })
            .collect();
        let push = asking(AskKind::Question, &all);
        let capped = capped(&push);
        assert!(size(&capped) <= DATA_LIMIT);
        assert_eq!(capped.options, None);
        assert_eq!(capped.body, push.body);
    }

    #[tokio::test]
    async fn a_dead_token_is_cleared_once() {
        for (status, body) in [(404, GONE), (404, "{}"), (400, GONE)] {
            let (firebase, fake) = Fake::start(json!({ "devices": { "d1": device("old") } })).await;
            fake.refuse_push("old", status, body);
            for _ in 0..2 {
                // The second send still holds the device as it was read.
                let error = firebase.push_device("d1", &device("old"), &push(), Urgency::Normal).await.unwrap_err();
                assert!(error.is::<Unregistered>(), "{error:#}");
            }
            assert_eq!(fake.at("devices/d1/fcmToken"), json!(""));
            assert_eq!(fake.writes(), 1);
            // Cleared: nothing more is sent to it.
            firebase.push_device("d1", &device(""), &push(), Urgency::Normal).await.unwrap();
            assert_eq!(fake.sent().len(), 2);
        }
    }

    #[tokio::test]
    async fn a_new_token_an_unpaired_phone_and_another_failure_are_left() {
        let (firebase, fake) = Fake::start(json!({ "devices": { "d1": device("new") } })).await;
        fake.refuse_push("old", 404, GONE);
        fake.refuse_push("gone", 404, GONE);
        fake.refuse_push("new", 500, r#"{"error":{"status":"INTERNAL"}}"#);
        assert!(firebase.push_device("d1", &device("old"), &push(), Urgency::Normal).await.is_err());
        assert!(firebase.push_device("d2", &device("gone"), &push(), Urgency::Normal).await.is_err());
        let error = firebase.push_device("d1", &device("new"), &push(), Urgency::Normal).await.unwrap_err();
        assert!(!error.is::<Unregistered>());
        assert_eq!(fake.at("devices/d1/fcmToken"), json!("new"));
        assert!(fake.at("devices/d2").is_null());
        assert_eq!(fake.writes(), 0);
    }
}
