//! The commands that talk to the daemon over its socket.

use crate::socket::{Call, Reply, Request};
use anyhow::{Result, bail};
use qrcode::QrCode;
use qrcode::render::unicode::Dense1x2;
use std::env;
use std::io::Read;
use std::time::Duration;

/// Sends `request` and returns the daemon's first reply, failing on an error reply.
async fn call(request: Request) -> Result<(Call, Reply)> {
    let mut call = Call::start(&request).await?;
    match call.next().await? {
        Some(Reply::Error { message }) => bail!("{message}"),
        Some(reply) => Ok((call, reply)),
        None => bail!("the daemon closed the connection without a reply"),
    }
}

fn unexpected(reply: Reply) -> anyhow::Error {
    anyhow::anyhow!("unexpected reply from the daemon: {reply:?}")
}

pub async fn pair(new_owner: bool) -> Result<()> {
    let (mut call, reply) = call(Request::Pair { new_owner }).await?;
    let Reply::PairingOpen { url, expires_at, kid, .. } = reply else { return Err(unexpected(reply)) };
    let qr = QrCode::new(url.as_bytes())?
        .render::<Dense1x2>()
        .dark_color(Dense1x2::Light)
        .light_color(Dense1x2::Dark)
        .build();
    let until = chrono::DateTime::from_timestamp_millis(expires_at)
        .map(|time| time.with_timezone(&chrono::Local).format("%H:%M").to_string())
        .unwrap_or_default();
    println!("{qr}\nScan with Otto → Pair (valid until {until}).\n{url}");
    match kid {
        Some(kid) => println!("The phone pins this Mac's keys, {kid}, as it pairs."),
        None => println!(
            "This Mac has no keys it can read (`otto seal show` says why): the phone pairs, but pins none."
        ),
    }
    match call.next().await? {
        Some(Reply::Paired { device, owner_changed }) => {
            println!("Paired {device}{}.", if owner_changed { " — the new owner" } else { "" });
            Ok(())
        }
        Some(Reply::Rejected { reason }) => bail!("rejected: {reason}"),
        Some(Reply::Expired) => bail!("the code expired; run `otto pair` again"),
        Some(Reply::Error { message }) => bail!("{message}"),
        Some(reply) => Err(unexpected(reply)),
        None => bail!("the daemon closed the connection"),
    }
}

/// `otto name [new name]`: this computer's name, or renames it.
pub async fn name(new: String) -> Result<()> {
    let request = if new.trim().is_empty() { Request::Name } else { Request::Rename { name: new } };
    let (_, reply) = call(request).await?;
    let Reply::Done { message, queued: None } = reply else { return Err(unexpected(reply)) };
    println!("{message}");
    Ok(())
}

/// `otto join`: the number to compare, then whether the owner let this computer in.
pub async fn join(link: String, name: String) -> Result<()> {
    let (mut call, reply) = call(Request::Join { link, name }).await?;
    let Reply::Done { message, .. } = reply else { return Err(unexpected(reply)) };
    println!("{message}");
    match call.next().await? {
        Some(Reply::Done { message, .. }) => println!("{message}"),
        Some(Reply::Error { message }) => bail!("{message}"),
        Some(reply) => return Err(unexpected(reply)),
        None => bail!("the daemon stopped; once their owner lets you in, `otto ask` works all the same"),
    }
    Ok(())
}

pub async fn hosts(forget: Option<String>) -> Result<()> {
    say(Request::Hosts { forget }).await
}

/// `otto ask`: sends the request and waits for its answer.
pub async fn ask(command: String, words: String, params: Vec<String>, computer: String, no_wait: bool) -> Result<()> {
    let mut values = std::collections::BTreeMap::new();
    for param in params {
        let Some((name, value)) = param.split_once('=') else { bail!("a value is name=value, not {param}") };
        values.insert(name.to_owned(), value.to_owned());
    }
    let (_, reply) = call(Request::AskComputer { computer, command, words, params: values }).await?;
    let Reply::Asked { id, computer } = reply else { return Err(unexpected(reply)) };
    if no_wait {
        println!("{id}");
        return Ok(());
    }
    eprintln!("Asked {computer}. Waiting; `otto ask --wait {id}` waits again.");
    wait_answer(id).await
}

pub async fn wait_answer(id: String) -> Result<()> {
    say(Request::ComputerAnswer { id }).await
}

/// Prints what the daemon says it did.
async fn say(request: Request) -> Result<()> {
    let (_, reply) = call(request).await?;
    let Reply::Done { message, .. } = reply else { return Err(unexpected(reply)) };
    println!("{message}");
    Ok(())
}

pub async fn devices() -> Result<()> {
    let (_, reply) = call(Request::Devices).await?;
    let Reply::Devices { devices } = reply else { return Err(unexpected(reply)) };
    if devices.is_empty() {
        println!("No paired devices; pair one with `otto pair`.");
    }
    for entry in devices {
        let seen = chrono::DateTime::from_timestamp_millis(entry.device.last_seen_at)
            .map(|time| time.with_timezone(&chrono::Local).format("%Y-%m-%d %H:%M").to_string())
            .unwrap_or_default();
        println!("{}  {} ({:?}), last seen {seen}", entry.id, entry.device.name, entry.device.platform);
    }
    Ok(())
}

pub async fn unpair(device_id: String) -> Result<()> {
    done(Request::Unpair { device_id }).await
}

/// How long the daemon has to answer `otto doctor`.
const DOCTOR_WAIT: Duration = Duration::from_secs(10);

/// `otto doctor`: every check as an ok or fail line, then the daemon's own words on the phone on USB; fails when a check
/// does. It works with the daemon down.
pub async fn doctor() -> Result<()> {
    let adb = match tokio::time::timeout(DOCTOR_WAIT, call(Request::Doctor)).await {
        Ok(Ok((_, Reply::Done { message, .. }))) => Ok(message),
        Ok(Ok((_, reply))) => Err(unexpected(reply).to_string()),
        Ok(Err(error)) => Err(format!("{error:#}")),
        Err(_) => Err("no reply in time".to_owned()),
    };
    let checks = crate::health::checks(crate::health::Looked {
        health: crate::health::read(&crate::paths::health()),
        answers: adb.as_ref().map(drop).map_err(Clone::clone),
        aliases: crate::accounts::config_dirs(),
        troubles: crate::accounts::troubles(),
        tmux: crate::paths::program("tmux"),
        adb: crate::daemon::adb_binary(),
    })
    .await;
    for check in &checks {
        println!("{}", check.line());
    }
    if let Ok(adb) = adb {
        println!("\n{adb}");
    }
    match checks.iter().filter(|check| !check.ok).count() {
        0 => Ok(()),
        failed => bail!("{failed} check(s) failed"),
    }
}

pub async fn notify(title: String, text: String) -> Result<()> {
    let project =
        env::current_dir().map(|directory| crate::project::name(&directory.to_string_lossy())).unwrap_or_default();
    done(Request::Notify { session_id: String::new(), account_id: account_id(), alias: alias(), project, title, text })
        .await
}

async fn done(request: Request) -> Result<()> {
    let (_, reply) = call(request).await?;
    let Reply::Done { message, queued: None } = reply else { return Err(unexpected(reply)) };
    println!("{message}");
    Ok(())
}

/// `otto seal show` / `otto seal rotate`: this Mac's keys, as its daemon holds them.
pub async fn seal(action: String, yes: bool) -> Result<()> {
    if action == "rotate" && !yes {
        use std::io::{IsTerminal, Write};
        if !std::io::stdin().is_terminal() {
            bail!("`otto seal rotate` makes every phone pair here again: run it with --yes");
        }
        print!("New keys for this Mac: every phone must pair here again (`otto pair`), and your other computers trust it again. Go on? [y/N] ");
        std::io::stdout().flush()?;
        let mut answer = String::new();
        std::io::stdin().read_line(&mut answer)?;
        if !matches!(answer.trim(), "y" | "Y" | "yes") {
            bail!("nothing changed");
        }
    }
    let (_, reply) = call(Request::Seal { action: action.clone() }).await?;
    let Reply::Keys { keys, reason } = reply else { return Err(unexpected(reply)) };
    let Some(keys) = keys else { bail!("this Mac has no keys: {}", reason.unwrap_or_default()) };
    println!("{}This Mac's keys — kid {}", if action == "rotate" { "New keys. " } else { "" }, keys.kid);
    println!("  seal  {}\n  sign  {}", keys.seal, keys.sign);
    if action == "rotate" {
        println!("Pair every phone here again (`otto pair`): until then they keep this Mac's old keys.");
        println!("Your other computers take nothing from this one until `otto trust {}` is run on each.", keys.kid);
    } else {
        println!("A phone pins them when it pairs here (`otto pair`); your other computers trust them by the kid (`otto trust {}` there).", keys.kid);
    }
    Ok(())
}

/// `otto trust [kid]`: the other computers and whether each is obeyed here, or trusts one.
pub async fn trust(kid: String) -> Result<()> {
    done(Request::Trust { kid }).await
}

pub async fn macs(remove: Option<String>) -> Result<()> {
    if let Some(mac_id) = remove {
        return done(Request::RemoveMac { mac_id }).await;
    }
    let (_, reply) = call(Request::Macs).await?;
    let Reply::Macs { macs } = reply else { return Err(unexpected(reply)) };
    for entry in macs {
        let seen = chrono::DateTime::from_timestamp_millis(entry.mac.last_seen_at)
            .map(|time| time.with_timezone(&chrono::Local).format("%Y-%m-%d %H:%M").to_string())
            .unwrap_or_default();
        let aliases = entry.mac.aliases.keys().cloned().collect::<Vec<_>>().join(", ");
        let this = if entry.this { " — this Mac" } else { "" };
        println!("{}  {}{this}, last seen {seen}; aliases: {aliases}", entry.id, entry.mac.name);
    }
    Ok(())
}

/// The account of the alias this runs under (`docs/protocol` → Macs and accounts); the default
/// `~/.claude` where none is set.
pub fn account_id() -> String {
    crate::accounts::account_id(&alias(), &config_dir().unwrap_or_else(crate::accounts::default_dir))
}

/// The Claude Code alias this runs under; empty outside one.
pub fn alias() -> String {
    crate::accounts::alias_of(config_dir().as_deref())
}

fn config_dir() -> Option<std::path::PathBuf> {
    env::var_os("CLAUDE_CONFIG_DIR").filter(|directory| !directory.is_empty()).map(std::path::PathBuf::from)
}

/// `otto hook <event>`: hands the hook's input to the daemon and prints its answer. Never fails the hook:
/// with the daemon down, slow or erring, it prints nothing and Claude Code goes on as if there were no hook.
pub async fn hook(event: String) {
    let mut input = String::new();
    // Drained in full so Claude Code's write to the pipe always completes.
    let _ = std::io::stdin().read_to_string(&mut input);
    let input = serde_json::from_str(&input).unwrap_or(serde_json::Value::Null);
    // An ask waits for the phone; every other hook only hands its event over.
    let wait = match event.as_str() {
        "PermissionRequest" => crate::daemon::ASK_WAIT,
        "Stop" => crate::daemon::REPLY_WAIT,
        _ => Duration::from_secs(8),
    };
    let attended = env::var("CLAUDE_CODE_SESSION_ATTENDED").is_ok_and(|attended| attended == "1");
    let call = async {
        let tmux = crate::tmux::Pane::from_env();
        let about = crate::daemon::About::here(&input);
        let project = about.project();
        let request =
            Request::Hook {
                event,
                alias: alias(),
                account_id: account_id(),
                project,
                input,
                attended,
                tmux,
                task: env::var("OTTO_TASK").ok(),
                role: env::var("OTTO_ROLE").ok(),
                about,
            };
        let (_, reply) = call(request).await?;
        match reply {
            Reply::Hook { output } => Ok(output),
            reply => Err(unexpected(reply)),
        }
    };
    match tokio::time::timeout(wait, call).await {
        Ok(Ok(Some(output))) => println!("{output}"),
        Ok(Ok(None)) => {}
        Ok(Err(error)) => eprintln!("otto hook: {error:#}"),
        Err(_) => eprintln!("otto hook: the daemon did not answer in time"),
    }
}
