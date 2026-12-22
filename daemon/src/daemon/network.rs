//! What the Mac sees of the network, for a failure it may explain: api.anthropic.com, and the VPNs on the way; and
//! whether the network is there at all, which a turn a network drop broke waits for.

use std::time::Duration;
use tokio::process::Command;

const API: (&str, u16) = ("api.anthropic.com", 443);
const TIMEOUT: Duration = Duration::from_secs(3);
/// Asked whether the network is there: an empty answer, as fast as google.com gives one. `OTTO_NET_CHECK` replaces it,
/// for the tests.
const CHECK: &str = "https://www.google.com/generate_204";
const CHECK_TIMEOUT: Duration = Duration::from_secs(10);

/// Whether the network is there: google.com answers an HTTPS request, with any status.
pub async fn answers() -> bool {
    let url = std::env::var("OTTO_NET_CHECK").unwrap_or_else(|_| CHECK.to_owned());
    let Ok(client) = reqwest::Client::builder().timeout(CHECK_TIMEOUT).build() else { return false };
    client.head(url).send().await.is_ok()
}

/// `api.anthropic.com reachable; NetBird connected; Tailscale not running`; a VPN that is not installed is left
/// out.
pub async fn seen() -> String {
    let (api, netbird, tailscale) = tokio::join!(api(), netbird(), tailscale());
    [Some(api), netbird, tailscale].into_iter().flatten().collect::<Vec<_>>().join("; ")
}

async fn api() -> String {
    let is_reachable = matches!(tokio::time::timeout(TIMEOUT, tokio::net::TcpStream::connect(API)).await, Ok(Ok(_)));
    format!("{} {}", API.0, if is_reachable { "reachable" } else { "unreachable" })
}

async fn netbird() -> Option<String> {
    let status = run("netbird", &["status"]).await?;
    let is_connected = status.lines().any(|line| line.trim() == "Management: Connected");
    Some(format!("NetBird {}", if is_connected { "connected" } else { "not connected" }))
}

async fn tailscale() -> Option<String> {
    let status = run("tailscale", &["status", "--json"]).await?;
    let status: serde_json::Value = serde_json::from_str(&status).unwrap_or_default();
    let is_running = status["BackendState"] == "Running";
    Some(format!("Tailscale {}", if is_running { "running" } else { "not running" }))
}

/// The program's output, empty when it fails or hangs; `None` when it is not installed.
async fn run(program: &str, arguments: &[&str]) -> Option<String> {
    let mut command = Command::new(crate::paths::program(program)?);
    command.args(arguments).kill_on_drop(true);
    let output = tokio::time::timeout(TIMEOUT, command.output()).await.ok().and_then(Result::ok);
    Some(output.map(|output| String::from_utf8_lossy(&output.stdout).into_owned()).unwrap_or_default())
}
