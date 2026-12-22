//! The loopback TCP link: the same socket protocol as `daemon.sock`, for the desktop app on Windows, whose daemon runs in
//! WSL2 (open decision 2 of the manager plan) and cannot be reached through a Unix socket. It listens on `127.0.0.1`
//! only — WSL2 forwards its localhost to Windows' — and every connection's first line is `{"token": …}`: the
//! per-user token in `~/.config/otto/link.json` (0600, with the port), which the app reads through `\\wsl$`. A wrong
//! or missing token is answered with `rejected` and the connection ends before any request is read.
//!
//! On when the daemon is in WSL2 (`Computer::Windows`), or `OTTO_LINK_PORT` names a port (`0`: any free one); else
//! off, so a Mac listens on its socket alone.

use super::Daemon;
use super::supervise::supervise;
use crate::log::log;
use crate::protocol::Computer;
use crate::socket::Connection;
use anyhow::{Context, Result};
use base64::Engine;
use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use serde::{Deserialize, Serialize};
use std::net::Ipv4Addr;
use std::path::Path;
use std::sync::Arc;
use tokio::net::TcpListener;

/// The port in WSL2, unless `OTTO_LINK_PORT` says another.
pub const DEFAULT_PORT: u16 = 47821;

#[derive(Serialize, Deserialize)]
struct Kept {
    port: u16,
    token: String,
}

/// The port to listen on, or none when the link is off here.
fn wanted(computer: Computer, env: Option<&str>) -> Option<u16> {
    match env {
        Some(port) => port.trim().parse().ok(),
        None if computer == Computer::Windows => Some(DEFAULT_PORT),
        None => None,
    }
}

/// The token kept in `path`, or a new one: 32 random bytes, base64url.
fn token_in(path: &Path) -> String {
    std::fs::read_to_string(path)
        .ok()
        .and_then(|text| serde_json::from_str::<Kept>(&text).ok())
        .map(|kept| kept.token)
        .filter(|token| token.len() >= 32)
        .unwrap_or_else(|| URL_SAFE_NO_PAD.encode(rand::random::<[u8; 32]>()))
}

/// Writes `{ port, token }` to `path`, readable by this user alone from the moment it exists.
fn keep(path: &Path, port: u16, token: &str) -> Result<()> {
    let text = format!("{}\n", serde_json::to_string_pretty(&Kept { port, token: token.to_owned() })?);
    crate::paths::write_atomic(path, text.as_bytes()).with_context(|| format!("writing {}", path.display()))
}

/// Binds the listener on `127.0.0.1` and keeps its port and token in `path`; the port it got.
async fn bind(path: &Path, port: u16) -> Result<(TcpListener, String)> {
    let listener = TcpListener::bind((Ipv4Addr::LOCALHOST, port)).await.with_context(|| format!("binding 127.0.0.1:{port}"))?;
    let token = token_in(path);
    keep(path, listener.local_addr()?.port(), &token)?;
    Ok((listener, token))
}

/// Starts the link when it is on here. A failure to bind is logged and leaves the socket alone serving.
pub async fn start(daemon: &Arc<Daemon>) {
    let Some(port) = wanted(daemon.mac.platform, std::env::var("OTTO_LINK_PORT").ok().as_deref()) else { return };
    let path = crate::paths::link();
    match bind(&path, port).await {
        Ok((listener, token)) => {
            log!("daemon: the link listens on {} (token in {})", listener.local_addr().map(|a| a.to_string()).unwrap_or_default(), path.display());
            let (daemon, listener, token) = (daemon.clone(), Arc::new(listener), Arc::<str>::from(token));
            supervise("link", move || serve(daemon.clone(), listener.clone(), token.clone()));
        }
        Err(error) => log!("daemon: no link: {error:#}"),
    }
}

async fn serve(daemon: Arc<Daemon>, listener: Arc<TcpListener>, token: Arc<str>) {
    loop {
        let stream = match listener.accept().await {
            Ok((stream, _)) => stream,
            Err(error) => {
                log!("link: accepting: {error}");
                tokio::time::sleep(std::time::Duration::from_secs(1)).await;
                continue;
            }
        };
        let (daemon, token) = (daemon.clone(), token.clone());
        tokio::spawn(async move {
            let mut connection = Connection::new(stream);
            if connection.authenticate(&token).await {
                daemon.handle(connection).await;
            }
        });
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::socket::{Call, Reply, Request};

    fn scratch(name: &str) -> std::path::PathBuf {
        let dir = std::env::temp_dir().join(format!("otto-link-{name}-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn the_link_is_on_in_wsl2_or_when_asked() {
        assert_eq!(wanted(Computer::Macos, None), None);
        assert_eq!(wanted(Computer::Linux, None), None);
        assert_eq!(wanted(Computer::Windows, None), Some(DEFAULT_PORT));
        assert_eq!(wanted(Computer::Macos, Some("0")), Some(0));
        assert_eq!(wanted(Computer::Linux, Some("5000")), Some(5000));
        assert_eq!(wanted(Computer::Windows, Some("nonsense")), None);
    }

    #[cfg(unix)]
    #[tokio::test]
    async fn the_token_file_is_private_and_the_token_stays_across_starts() {
        use std::os::unix::fs::PermissionsExt;
        let dir = scratch("file");
        let path = dir.join("link.json");
        let (first, token) = bind(&path, 0).await.unwrap();
        let port = first.local_addr().unwrap().port();
        assert!(token.len() >= 32);
        assert_eq!(std::fs::metadata(&path).unwrap().permissions().mode() & 0o777, 0o600);
        let kept: Kept = serde_json::from_str(&std::fs::read_to_string(&path).unwrap()).unwrap();
        assert_eq!((kept.port, kept.token.as_str()), (port, token.as_str()));
        drop(first);
        let (_second, again) = bind(&path, 0).await.unwrap();
        assert_eq!(again, token);
        let _ = std::fs::remove_dir_all(&dir);
    }

    #[tokio::test]
    async fn a_wrong_token_is_refused_and_the_right_one_is_served() {
        let dir = scratch("serve");
        let path = dir.join("link.json");
        let (listener, token) = bind(&path, 0).await.unwrap();
        let address = listener.local_addr().unwrap();
        let daemon = Daemon::for_test(crate::firebase::Firebase::unreachable(), "m1");
        tokio::spawn(serve(daemon, Arc::new(listener), token.as_str().into()));

        for wrong in ["", "x", &format!("{token}x"), &token[..token.len() - 1]] {
            let mut call = Call::start_link(address, wrong, &Request::Name).await.unwrap();
            let reply = call.next().await.unwrap();
            assert!(matches!(reply, Some(Reply::Rejected { .. })), "{wrong:?}: {reply:?}");
            assert!(call.next().await.unwrap().is_none(), "the connection ends");
        }
        // No token line at all: the request itself is the first line, and is no token.
        let mut bare = tokio::net::TcpStream::connect(address).await.unwrap();
        tokio::io::AsyncWriteExt::write_all(&mut bare, b"{\"op\":\"name\"}\n").await.unwrap();
        let mut text = String::new();
        tokio::io::AsyncReadExt::read_to_string(&mut bare, &mut text).await.unwrap();
        assert!(text.contains("rejected"), "{text}");

        let mut call = Call::start_link(address, &token, &Request::Name).await.unwrap();
        match call.next().await.unwrap() {
            Some(Reply::Done { message, .. }) => assert_eq!(message, "Test Mac"),
            other => panic!("{other:?}"),
        }
        let _ = std::fs::remove_dir_all(&dir);
    }
}
