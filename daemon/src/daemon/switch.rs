//! Moving the work of a session to another alias (`docs/protocol` → `switchAlias`): a new agent goes on with it there,
//! in a new chat that starts from a handover ([`super::handover`]), and the old one closes into the archive. Nothing of
//! the old conversation is resumed, so the account it moves to pays for a handover, not for the whole chat again.

use super::{Daemon, expand};
use crate::log::log;
use anyhow::{Context, Result, bail};
use serde_json::json;
use std::collections::HashSet;
use std::sync::{Arc, Mutex};

/// The sessions being moved: a second press moves nothing twice.
#[derive(Default)]
pub struct Moving(Mutex<HashSet<String>>);

impl Moving {
    fn start(&self, session_id: &str) -> Result<Move<'_>> {
        let mut moving = self.0.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        if !moving.insert(session_id.to_owned()) {
            bail!("the agent is being moved already");
        }
        Ok(Move(self, session_id.to_owned()))
    }

    pub(super) fn has(&self, session_id: &str) -> bool {
        self.0.lock().unwrap_or_else(|poisoned| poisoned.into_inner()).contains(session_id)
    }
}

struct Move<'a>(&'a Moving, String);

impl Drop for Move<'_> {
    fn drop(&mut self) {
        self.0.0.lock().unwrap_or_else(|poisoned| poisoned.into_inner()).remove(&self.1);
    }
}

impl Daemon {
    /// `switchAlias`: JSON `{ sessionId }`, the agent that goes on. The old one stays as it is while the new one has not
    /// started.
    pub(super) async fn switch_alias(self: &Arc<Self>, session_id: &str, alias: &str) -> Result<String> {
        let known = self.sessions.get(session_id).await.context("the daemon does not know this session")?;
        if known.live.alias == alias {
            bail!("the agent already runs as {alias}");
        }
        // What can refuse the move does so before the old agent is stopped.
        if !self.host.accounts()?.iter().any(|(name, _)| name == alias) {
            bail!("no alias {alias} on this computer");
        }
        if !expand(&known.cwd).is_dir() {
            bail!("no folder {}", known.cwd);
        }
        let _moving = self.moving.start(session_id)?;
        if let Err(error) = self.write_handover(session_id, &known).await {
            log!("switch: {session_id} wrote no handover of its own: {error:#}");
        }
        let known = self.sessions.get(session_id).await.unwrap_or(known);
        let message = self.handover(session_id, &known).await;
        let new = self.replace(session_id, &known, alias, &message).await?;
        let new = new.with_context(|| format!("the agent on {alias} has not started: its window waits at something; this one stays"))?;
        log!("switch: {session_id}'s work moved from {} to {alias}, session {new}", known.live.alias);
        Ok(json!({ "sessionId": new }).to_string())
    }
}

/// `text` as one shell word.
pub fn quoted(text: &str) -> String {
    format!("'{}'", text.replace('\'', r"'\''"))
}
