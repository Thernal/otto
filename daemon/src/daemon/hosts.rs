//! The other side of [`super::people`]: the computers of other people that this one may ask for work. A link lets it in
//! (`otto join`); from then on `otto ask`, or an agent's `ask_computer` tool, writes a signed request there and hears
//! what became of it. Each computer's address, the sign-in it gave and the key it was joined with are in `hosts.json`
//! (0600).

use super::people::{check, node_of, number_of, proof_of, request_text};
use super::{Daemon, seal, state::push_id, upload};
use crate::firebase::{Firebase, GOOGLE, Google};
use crate::log::{log, now_ms};
use crate::protocol::{GuestAnswer, GuestFile, GuestRequest, Invitation, InvitationClaim, InvitationState, WorkState};
use crate::socket::{Connection, Reply};
use anyhow::{Context, Result, bail};
use base64::Engine;
use base64::engine::general_purpose::{STANDARD, URL_SAFE_NO_PAD};
use serde::{Deserialize, Serialize};
use std::collections::{BTreeMap, HashMap};
use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use std::time::Duration;

/// How often a computer not yet let in looks whether it is.
const LOOK: Duration = Duration::from_secs(3);
/// How long an answer's stream is trusted before the answer is read anew: a person removed hears nothing by the stream.
const QUIET: Duration = Duration::from_secs(60);
/// How long a request asked is remembered here.
const REMEMBERED: i64 = 30 * 24 * 60 * 60 * 1000;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub(super) struct Host {
    /// Its name when it was joined.
    name: String,
    person_id: String,
    database_url: String,
    api_key: String,
    refresh_token: String,
    joined_at: i64,
}

/// A request sent from here.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct Asked {
    mac_id: String,
    command: String,
    at: i64,
    /// Its answer, once it was taken.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    answer: Option<String>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
struct Kept {
    #[serde(default)]
    hosts: BTreeMap<String, Host>,
    #[serde(default)]
    asked: BTreeMap<String, Asked>,
}

/// Kept in `hosts.json`, read once.
pub struct Hosts {
    file: PathBuf,
    held: Mutex<Kept>,
    /// The signed-in clients, by computer.
    clients: Mutex<HashMap<String, Firebase>>,
    google: Google,
}

impl Default for Hosts {
    fn default() -> Self {
        Self::at(crate::paths::config_dir().join("hosts.json"), GOOGLE)
    }
}

impl Hosts {
    pub(super) fn at(file: PathBuf, google: Google) -> Self {
        let held = match std::fs::read(&file) {
            Ok(json) => serde_json::from_slice(&json).unwrap_or_else(|error| {
                log!("hosts: {} does not parse ({error}), set aside", file.display());
                crate::paths::set_aside(&file);
                Kept::default()
            }),
            Err(_) => Kept::default(),
        };
        Self { file, held: Mutex::new(held), clients: Default::default(), google }
    }

    #[cfg(test)]
    pub(super) fn for_test() -> Self {
        static RUN: std::sync::atomic::AtomicUsize = std::sync::atomic::AtomicUsize::new(0);
        let run = RUN.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
        Self::at(crate::paths::config_dir().join(format!("hosts-{run}.json")), GOOGLE)
    }

    fn held(&self) -> std::sync::MutexGuard<'_, Kept> {
        self.held.lock().unwrap_or_else(std::sync::PoisonError::into_inner)
    }

    fn change(&self, change: impl FnOnce(&mut Kept)) -> Result<()> {
        let mut held = self.held();
        let mut next = held.clone();
        change(&mut next);
        crate::paths::write_atomic(&self.file, &serde_json::to_vec_pretty(&next)?).with_context(|| self.file.display().to_string())?;
        *held = next;
        Ok(())
    }

    /// Keeps `host` as the computer `mac_id`, or forgets that computer.
    fn put(&self, mac_id: &str, host: Option<Host>) -> Result<()> {
        self.change(|kept| match host {
            Some(host) => drop(kept.hosts.insert(mac_id.to_owned(), host)),
            None => drop(kept.hosts.remove(mac_id)),
        })?;
        self.clients.lock().unwrap_or_else(std::sync::PoisonError::into_inner).remove(mac_id);
        Ok(())
    }

    /// The computer `named`, by its name or id; the only one there is when none is named.
    fn named(&self, named: &str) -> Result<(String, Host)> {
        let held = self.held();
        let fits = |(id, host): &(&String, &Host)| named.is_empty() || *id == named || host.name.eq_ignore_ascii_case(named);
        let found: Vec<_> = held.hosts.iter().filter(fits).collect();
        let names = || held.hosts.values().map(|host| host.name.as_str()).collect::<Vec<_>>().join(", ");
        match found.as_slice() {
            [(id, host)] => Ok(((*id).clone(), (*host).clone())),
            _ if held.hosts.is_empty() => bail!("nobody's computer takes requests from this one: its owner sends a link for `otto join`"),
            [] => bail!("no computer {named} here; there are {}", names()),
            _ => bail!("which computer: {}", names()),
        }
    }

    fn client(&self, mac_id: &str, host: &Host) -> Result<Firebase> {
        let mut clients = self.clients.lock().unwrap_or_else(std::sync::PoisonError::into_inner);
        if let Some(client) = clients.get(mac_id) {
            return Ok(client.clone());
        }
        let client = Firebase::guest(self.google, &host.database_url, &host.api_key, &host.refresh_token)?;
        clients.insert(mac_id.to_owned(), client.clone());
        Ok(client)
    }
}

/// What a link says.
struct Link {
    code: String,
    kid: String,
    database_url: String,
    api_key: String,
}

impl Link {
    fn read(link: &str) -> Result<Self> {
        let url = reqwest::Url::parse(link.trim()).context("that is no link")?;
        if url.scheme() != "otto" || url.host_str() != Some("join") {
            bail!("that is no invitation: its link begins with otto://join");
        }
        let pairs: HashMap<String, String> = url.query_pairs().into_owned().collect();
        let part = |name: &str| pairs.get(name).filter(|value| !value.is_empty()).cloned().context("the link is not whole");
        let link = Self { code: part("code")?, kid: part("kid")?, database_url: part("db")?, api_key: part("key")? };
        // A test's database is on this computer.
        if !link.database_url.starts_with("https://") && !cfg!(test) {
            bail!("the link's database is not an https address");
        }
        Ok(link)
    }
}

impl Daemon {
    /// `otto join`: claims the invitation as `name`, says the number to compare, and waits until the owner answers.
    pub(super) async fn join(&self, link: &str, name: &str, connection: &mut Connection) -> Result<()> {
        let (node, mac_id, host, number) = self.claim(link, name).await?;
        let say = |message: String| Reply::Done { message, queued: None };
        let number = format!("{} {}", &number[..3], &number[3..]);
        connection
            .reply(&say(format!("{} asks its owner now. The same number must be on their phone:\n\n    {number}\n", host.name)))
            .await?;
        tokio::select! {
            joined = self.let_in(&node, &mac_id, host) => connection.reply(&say(joined?)).await,
            () = connection.closed() => Ok(()),
        }
    }

    /// `hostJoin`: the same from the person's own phone, which shows the number: JSON `{ name, number }`. Whether the
    /// owner let this computer in is waited for here, after the answer.
    pub(super) async fn join_from_phone(self: &Arc<Self>, link: &str, name: &str) -> Result<String> {
        let (node, mac_id, host, number) = self.claim(link, name).await?;
        let answer = serde_json::json!({ "name": host.name, "number": number }).to_string();
        let daemon = self.clone();
        tokio::spawn(async move {
            let text = match daemon.let_in(&node, &mac_id, host).await {
                Ok(text) => text,
                Err(error) => format!("{error:#}"),
            };
            if let Err(error) = daemon.tell_owner(&text).await {
                log!("hosts: the owner was not told: {error:#}");
            }
        });
        Ok(answer)
    }

    /// Reads the invitation, checks whose it is, signs in and claims it.
    pub(super) async fn claim(&self, link: &str, name: &str) -> Result<(String, String, Host, String)> {
        let keys = self.seal.status().map_err(|why| anyhow::anyhow!("this computer has no keys to sign with: {why}"))?;
        let link = Link::read(link)?;
        let name = if name.trim().is_empty() { self.mac.name() } else { name.to_owned() };
        let name = crate::names::valid(&name).map_err(anyhow::Error::msg)?;
        let node = node_of(&link.code);
        let stranger = Firebase::stranger(&link.database_url)?;
        let read = stranger.get::<Invitation>(&format!("invitations/{node}")).await;
        let invitation = read.ok().flatten().context("the invitation is over: ask for a new link")?;
        let decode = |key: &str| URL_SAFE_NO_PAD.decode(key).unwrap_or_default();
        if seal::kid(&decode(&invitation.keys.seal), &decode(&invitation.keys.sign), &invitation.mac_id) != link.kid {
            bail!("the invitation is not from the computer that made the link: do not use it");
        }
        if invitation.mac_id == self.mac.id {
            bail!("the link is for someone else's computer, not this one");
        }
        let token = invitation.token.filter(|_| invitation.claim.is_none()).context("the link was used already: ask for a new one")?;
        let refresh_token = crate::firebase::sign_in(self.hosts.google, &link.api_key, &token).await?;
        let host = Host {
            name: invitation.mac,
            person_id: invitation.person_id,
            database_url: link.database_url,
            api_key: link.api_key,
            refresh_token,
            joined_at: now_ms(),
        };
        let claim = InvitationClaim {
            proof: proof_of(&link.code, &host.person_id, &self.mac.id, &keys.sign),
            person_id: host.person_id.clone(),
            name,
            mac_id: self.mac.id.clone(),
            public_key: keys.sign.clone(),
            claimed_at: now_ms(),
        };
        let client = Firebase::guest(self.hosts.google, &host.database_url, &host.api_key, &host.refresh_token)?;
        client.put(&format!("invitations/{node}/claim"), &claim).await.context("the link was used already, or is over")?;
        let number = number_of(&link.code, &invitation.keys.sign, &keys.sign);
        Ok((node, invitation.mac_id, host, number))
    }

    /// Waits until the owner let this computer in. The sign-in is kept from the claim on, which nothing repeats: a
    /// terminal closed meanwhile loses no place there.
    pub(super) async fn let_in(&self, node: &str, mac_id: &str, host: Host) -> Result<String> {
        let client = Firebase::stranger(&host.database_url)?;
        let name = host.name.clone();
        let before = self.hosts.held().hosts.get(mac_id).cloned();
        self.hosts.put(mac_id, Some(host))?;
        let state = format!("invitations/{node}/state");
        let end = now_ms() + 60 * 60 * 1000;
        loop {
            match client.get::<InvitationState>(&state).await {
                Ok(Some(InvitationState::Joined)) => break,
                Ok(Some(InvitationState::Refused)) => {
                    self.hosts.put(mac_id, before)?;
                    bail!("the owner of {name} did not let this computer in");
                }
                _ if now_ms() > end => bail!("the owner of {name} did not answer in an hour: ask for a new link"),
                _ => tokio::time::sleep(LOOK).await,
            }
        }
        log!("hosts: {name} takes requests from here");
        Ok(format!(
            "{name} takes requests from this computer now, until its owner removes you. `otto ask` sends one; your agents have it as a tool."
        ))
    }

    /// `otto hosts`: the computers that take requests from here; `forget` takes one off the list.
    pub(super) fn hosts_list(&self, forget: Option<&str>) -> Result<String> {
        if let Some(named) = forget {
            let (id, host) = self.hosts.named(named)?;
            self.hosts.put(&id, None)?;
            return Ok(format!("{} is forgotten here. Its owner can remove you there too.", host.name));
        }
        let held = self.hosts.held();
        let names: Vec<&str> = held.hosts.values().map(|host| host.name.as_str()).collect();
        Ok(if names.is_empty() { "No computer takes requests from this one.".to_owned() } else { names.join("\n") })
    }

    /// Sends a request to the computer `named`; its id.
    pub(super) async fn ask_host(&self, named: &str, command: &str, words: &str, params: BTreeMap<String, String>) -> Result<(String, String)> {
        check(command, words, &params)?;
        let keys = self.seal.keys().context("this computer has no keys to sign with (`otto seal show`)")?;
        let (mac_id, host) = self.hosts.named(named)?;
        let mut request = GuestRequest {
            id: push_id(),
            person_id: host.person_id.clone(),
            to_mac_id: mac_id.clone(),
            command: command.to_owned(),
            words: words.to_owned(),
            params,
            created_at: now_ms(),
            signature: String::new(),
        };
        request.signature = keys.sign(&request_text(&request));
        let (id, at) = (request.id.clone(), request.created_at);
        // Remembered first: a request sent and not known here could not be waited for.
        self.hosts.change(|kept| {
            kept.asked.retain(|_, asked| asked.at + REMEMBERED > at);
            kept.asked.insert(id.clone(), Asked { mac_id: mac_id.clone(), command: command.to_owned(), at, answer: None });
        })?;
        let client = self.hosts.client(&mac_id, &host)?;
        let sent = client.put(&format!("guestRequests/{mac_id}/{id}"), &request).await;
        if let Err(error) = sent {
            self.hosts.change(|kept| drop(kept.asked.remove(&id)))?;
            return Err(error.context(format!("{} did not take it: its owner may have removed you, or the network is gone", host.name)));
        }
        log!("hosts: asked {} for {command} ({id})", host.name);
        Ok((id, host.name))
    }

    /// Waits for what became of the request `id`: its answer, with where its file was put.
    pub(super) async fn host_answer(&self, id: &str) -> Result<String> {
        let asked = self.hosts.held().asked.get(id).cloned().with_context(|| format!("no request {id} was sent from here"))?;
        if let Some(answer) = asked.answer {
            return Ok(answer);
        }
        let (mac_id, host) = self.hosts.named(&asked.mac_id)?;
        let client = self.hosts.client(&mac_id, &host)?;
        let path = format!("guestAnswers/{}/{id}", host.person_id);
        let mut changes = client.listen(&path);
        let answer = loop {
            let read = client.get::<GuestAnswer>(&path).await;
            match read {
                Ok(Some(answer)) if !matches!(answer.state, WorkState::Asks | WorkState::Running) => break answer,
                Err(error) if is_refused(&error) => bail!("{} no longer takes requests from this computer", host.name),
                _ => {}
            }
            let _ = tokio::time::timeout(QUIET, changes.recv()).await;
        };
        let text = answer.text.unwrap_or_default();
        let mut said = match answer.state {
            WorkState::Refused => format!("The owner of {} said no.", host.name),
            WorkState::Failed => format!("Not done. {text}"),
            _ => text,
        };
        let folder = format!("guestFiles/{}/{id}", host.person_id);
        if let Some(file) = &answer.file {
            let kept = fetch(&client, &folder, file).await?;
            said = format!("{said}\n\nThe file is at {}", kept.display());
        }
        let said = said.trim().to_owned();
        self.hosts.change(|kept| {
            if let Some(asked) = kept.asked.get_mut(id) {
                asked.answer = Some(said.clone());
            }
        })?;
        // Read and kept: nothing of it stays there. What fails, the other computer sweeps.
        for path in [folder, path] {
            let _ = client.delete(&path).await;
        }
        Ok(said)
    }
}

/// The database refused this computer: it is not in any more.
fn is_refused(error: &anyhow::Error) -> bool {
    let error = format!("{error:#}");
    error.contains("database: 401") || error.contains("database: 403")
}

/// The file's bytes, checked against what was said of them, in Otto's cache.
async fn fetch(client: &Firebase, folder: &str, file: &GuestFile) -> Result<PathBuf> {
    let mut bytes = Vec::new();
    for index in 0..file.chunks {
        let chunk = client.get::<String>(&format!("{folder}/{index}")).await?.context("the file is not whole")?;
        bytes.extend(STANDARD.decode(chunk).context("the file does not read")?);
        if bytes.len() > super::outgoing::MAX_BYTES {
            bail!("the file is over its size");
        }
    }
    if bytes.len() as u64 != file.size || super::outgoing::sha256(&bytes) != file.sha256 {
        bail!("the file came broken: `otto ask --wait` reads it again");
    }
    let date = chrono::Local::now().format("%Y-%m-%d").to_string();
    let root = crate::accounts::home().join(".cache/otto-work/incoming");
    upload::store_bytes(&root, &date, &upload::file_name(&file.name), &bytes)
}
