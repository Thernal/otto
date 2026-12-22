//! Agreements between managers (`docs/protocol` → `/agreements`): the computer phone tests run on, and where heavy
//! builds run — a computer, or each repo's own. Made by telling a manager (Otto's `agreement_set`) or from the app's
//! Load (`agreementSet`); every manager reads them before it picks a computer for a test or a build.

use super::Daemon;
use crate::log::{log, now_ms};
use crate::protocol::Agreement;
use anyhow::{Result, bail};
use serde_json::{Value, json};
use std::collections::BTreeMap;

/// What can be agreed, as `/agreements` keys them.
pub const TOPICS: [&str; 2] = ["phoneTests", "heavyBuilds"];
/// Heavy builds on each repo's own computer.
pub const OWN: &str = "own";

/// How the owner reads a topic.
fn label(topic: &str) -> &'static str {
    if topic == "phoneTests" { "Phone tests run" } else { "Heavy builds run" }
}

impl Daemon {
    /// `topic` agreed to run on `on` — a computer's id or name, or `own` for heavy builds — by this computer's
    /// manager; an empty `on` takes the agreement back. Answers it as the owner reads it.
    pub(super) async fn agree(&self, topic: &str, on: &str) -> Result<String> {
        if !TOPICS.contains(&topic) {
            bail!("`topic` is phoneTests or heavyBuilds, not {topic}");
        }
        let path = format!("agreements/{topic}");
        let on = on.trim();
        if on.is_empty() {
            self.store::<Agreement>("agreements", None, topic, &path, None).await?;
            log!("agreements: {topic} taken back");
            return Ok(format!("{}: nothing agreed", label(topic)));
        }
        let (id, name) = if on == OWN {
            if topic != "heavyBuilds" {
                bail!("phone tests run on one computer, not on each repo's own");
            }
            (OWN.to_owned(), "the repo's own".to_owned())
        } else {
            let (id, mac) = self.mac_named(on).await?;
            (id, mac.name)
        };
        let agreement = Agreement { on: id, by: self.mac.id.clone(), at: now_ms() };
        self.store("agreements", None, topic, &path, Some(&agreement)).await?;
        log!("agreements: {topic} on {name}");
        Ok(format!("{} on {name}", label(topic)))
    }

    /// Every agreement with the computers' names, as Otto's `agreements` tool answers it; nothing agreed, an empty
    /// object.
    pub(super) async fn agreements_told(&self) -> Result<Value> {
        let agreed: BTreeMap<String, Agreement> = self.firebase.get("agreements").await?.unwrap_or_default();
        let macs: BTreeMap<String, crate::protocol::Mac> = self.firebase.get("macs").await?.unwrap_or_default();
        let name = |id: &str| match id {
            OWN => "the repo's own".to_owned(),
            id => macs.get(id).map_or_else(|| format!("{id} (no longer in macs)"), |mac| mac.name.clone()),
        };
        let told = agreed
            .iter()
            .filter(|(topic, _)| TOPICS.contains(&topic.as_str()))
            .map(|(topic, agreement)| {
                let entry = json!({ "on": agreement.on, "onName": name(&agreement.on), "by": name(&agreement.by), "at": agreement.at });
                (topic.clone(), entry)
            })
            .collect::<serde_json::Map<_, _>>();
        Ok(Value::Object(told))
    }
}

#[cfg(test)]
mod tests {
    use crate::daemon::Daemon;
    use crate::firebase::testing::Fake;
    use serde_json::json;

    #[tokio::test]
    async fn an_agreement_names_a_computer_or_the_repos_own_and_empty_takes_it_back() {
        let (firebase, database) = Fake::start(json!({})).await;
        database.set("macs/m2", json!({ "name": "Amber Otter", "aliases": {}, "startedAt": 1, "lastSeenAt": 1 }));
        let daemon = Daemon::for_test(firebase, "m1");
        assert_eq!(daemon.agree("phoneTests", "amber otter").await.unwrap(), "Phone tests run on Amber Otter");
        let stored = database.at("agreements/phoneTests");
        assert_eq!(stored["on"], "m2");
        assert_eq!(stored["by"], "m1");
        assert_eq!(daemon.agree("heavyBuilds", "own").await.unwrap(), "Heavy builds run on the repo's own");
        assert!(daemon.agree("phoneTests", "own").await.is_err());
        assert!(daemon.agree("phoneTests", "no such").await.is_err());
        assert!(daemon.agree("coffee", "m2").await.is_err());
        let told = daemon.agreements_told().await.unwrap();
        assert_eq!(told["phoneTests"]["onName"], "Amber Otter");
        assert_eq!(told["heavyBuilds"]["onName"], "the repo's own");
        daemon.agree("phoneTests", "").await.unwrap();
        assert!(database.at("agreements/phoneTests").is_null());
    }
}
