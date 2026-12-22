//! `otto statusline`: Claude Code's status line in every alias — the model, the context and the account's
//! limits — and the way those reach the daemon (`docs/protocol` → `/live`, `/limits`).

use crate::socket::{Call, Request};
use chrono::TimeZone;
use serde_json::Value;
use std::io::Read;
use std::time::Duration;

/// Claude Code waits for the line: the daemon gets this long, the line is printed first.
const HAND_OVER: Duration = Duration::from_millis(500);

pub async fn run() {
    let mut input = String::new();
    let _ = std::io::stdin().read_to_string(&mut input);
    let input: Value = serde_json::from_str(&input).unwrap_or(Value::Null);
    println!("{}", line(&input));
    let about = crate::daemon::About::here(&input);
    let request = Request::Status {
        alias: crate::client::alias(),
        account_id: crate::client::account_id(),
        project: about.project(),
        input,
        tmux: crate::tmux::Pane::from_env(),
        about,
        role: std::env::var("OTTO_ROLE").ok(),
    };
    let _ = tokio::time::timeout(HAND_OVER, async {
        let mut call = Call::start(&request).await?;
        call.next().await
    })
    .await;
}

/// `Opus 5.5 · context 34% · 5h 72% till 14:20 · 7d 41%`; what is not known yet is left out.
fn line(input: &Value) -> String {
    let mut parts = Vec::new();
    if let Some(model) = input.pointer("/model/display_name").and_then(Value::as_str) {
        parts.push(model.to_owned());
    }
    if let Some(used) = input.pointer("/context_window/used_percentage").and_then(Value::as_f64) {
        parts.push(format!("context {}%", used.round()));
    }
    let limits = &input["rate_limits"];
    if let Some(used) = limits.pointer("/five_hour/used_percentage").and_then(Value::as_f64) {
        let resets = limits.pointer("/five_hour/resets_at").and_then(Value::as_i64).and_then(clock);
        parts.push(format!("5h {}%{}", used.round(), resets.map(|at| format!(" till {at}")).unwrap_or_default()));
    }
    if let Some(used) = limits.pointer("/seven_day/used_percentage").and_then(Value::as_f64) {
        parts.push(format!("7d {}%", used.round()));
    }
    parts.join(" · ")
}

/// `14:20`, local time, for an epoch in seconds.
fn clock(seconds: i64) -> Option<String> {
    Some(chrono::Local.timestamp_opt(seconds, 0).single()?.format("%H:%M").to_string())
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn the_line_shows_what_is_known() {
        assert_eq!(line(&json!({ "model": { "display_name": "Opus 5.5" } })), "Opus 5.5");
        let input = json!({
            "model": { "display_name": "Opus 5.5" },
            "context_window": { "used_percentage": 33.6 },
            "rate_limits": { "five_hour": { "used_percentage": 72.2 }, "seven_day": { "used_percentage": 41 } }
        });
        assert_eq!(line(&input), "Opus 5.5 · context 34% · 5h 72% · 7d 41%");
    }
}
