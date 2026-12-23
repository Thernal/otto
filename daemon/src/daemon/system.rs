//! The commands about the Mac rather than a session (`docs/protocol` → `/commands`): its status, a folder's git
//! status, NetBird.

use super::load;
use crate::log::now_ms;
use crate::protocol::{Disk, Memory, Pressure};
use anyhow::{Context, Result, bail};
use std::path::Path;
use std::time::Duration;
use tokio::process::Command;

const TIMEOUT: Duration = Duration::from_secs(10);
const LOGIN_TIMEOUT: Duration = Duration::from_secs(120);
const GB: f64 = 1024.0 * 1024.0 * 1024.0;

/// `CPU 41% · 12 GB free · disk 120 GB free · up 6 days · daemon up 2 h`; what cannot be read is left out.
pub async fn mac_status(daemon_started_at: i64) -> String {
    let (cpu, memory, disk, boot) = tokio::join!(cpu_now(), memory(), disk(), boot_time());
    let cpu = cpu.map(|busy| format!("CPU {busy}%"));
    let mut parts: Vec<String> = [cpu, memory, disk].into_iter().flatten().collect();
    if let Some(boot) = boot {
        parts.push(format!("up {}", since(boot)));
    }
    parts.push(format!("daemon up {}", since(daemon_started_at)));
    parts.push(format!("otto {}", env!("CARGO_PKG_VERSION")));
    parts.join(" · ")
}

/// `main · clean · 2 ahead`, `main · 3 changed · 1 behind`.
pub async fn git_status(cwd: &str) -> Result<String> {
    let status = run("git", &["-C", cwd, "status", "--porcelain=v2", "--branch"], TIMEOUT).await?;
    let mut branch = "detached".to_owned();
    let (mut ahead, mut behind, mut changed) = (0, 0, 0);
    for line in status.lines() {
        if let Some(head) = line.strip_prefix("# branch.head ") {
            branch = head.to_owned();
        } else if let Some(counts) = line.strip_prefix("# branch.ab ") {
            let mut counts =
                counts.split_whitespace().map(|count| count.trim_start_matches(['+', '-']).parse().unwrap_or(0));
            (ahead, behind) = (counts.next().unwrap_or(0), counts.next().unwrap_or(0));
        } else if !line.starts_with('#') && !line.is_empty() {
            changed += 1;
        }
    }
    let mut parts = vec![branch, if changed == 0 { "clean".to_owned() } else { format!("{changed} changed") }];
    if ahead > 0 {
        parts.push(format!("{ahead} ahead"));
    }
    if behind > 0 {
        parts.push(format!("{behind} behind"));
    }
    Ok(parts.join(" · "))
}

/// Connects NetBird with the `netbird-login` skill when it is not connected; NetBird's status after.
pub async fn netbird_login() -> Result<String> {
    if is_netbird_connected().await? {
        return Ok("NetBird connected".to_owned());
    }
    let script = crate::accounts::config_dirs()?
        .into_iter()
        .map(|(_, directory)| directory.join("skills/netbird-login/scripts/netbird_login.py"))
        .find(|script| script.is_file())
        .context("no netbird-login skill on this Mac")?;
    run("python3", &[&script.to_string_lossy()], LOGIN_TIMEOUT).await?;
    if !is_netbird_connected().await? {
        bail!("NetBird is still not connected");
    }
    Ok("NetBird connected".to_owned())
}

async fn is_netbird_connected() -> Result<bool> {
    let status = run("netbird", &["status"], TIMEOUT).await?;
    Ok(status.lines().any(|line| line.trim() == "Management: Connected"))
}

/// How busy the processors are over a second, 0–100.
#[cfg(target_os = "macos")]
pub(super) async fn cpu_now() -> Option<u32> {
    mac_cpu(&run("iostat", &["-C", "-n", "0", "-w", "1", "-c", "2"], TIMEOUT).await.ok()?)
}

/// `iostat`'s last line is the last second (the first one is since the start): `us sy id`, then the load averages.
#[cfg_attr(not(target_os = "macos"), allow(dead_code))]
fn mac_cpu(text: &str) -> Option<u32> {
    let mut looks = text.lines().filter_map(|line| line.split_whitespace().nth(2)?.parse::<u32>().ok());
    let (_, idle) = (looks.next()?, looks.next()?);
    Some(100 - idle.min(100))
}

#[cfg(target_os = "macos")]
async fn memory() -> Option<String> {
    let stat = run("vm_stat", &[], TIMEOUT).await.ok()?;
    let page: f64 = stat.lines().next()?.split("page size of ").nth(1)?.split(' ').next()?.parse().ok()?;
    let pages = |name: &str| -> f64 {
        stat.lines()
            .find_map(|line| line.strip_prefix(name))
            .and_then(|count| count.trim().trim_end_matches('.').parse().ok())
            .unwrap_or(0.0)
    };
    let free = (pages("Pages free:") + pages("Pages inactive:") + pages("Pages speculative:")) * page;
    Some(format!("{} GB free", (free / GB).round()))
}

/// `df -k` of the data volume, the owner's files: its free space is its container's.
#[cfg(target_os = "macos")]
async fn df() -> Option<String> {
    run("df", &["-k", "/System/Volumes/Data"], TIMEOUT).await.ok()
}

/// When the Mac started, in ms: `kern.boottime` is `{ sec = 1793000000, usec = 0 } …`.
#[cfg(target_os = "macos")]
async fn boot_time() -> Option<i64> {
    let boot = run("sysctl", &["-n", "kern.boottime"], TIMEOUT).await.ok()?;
    let seconds: i64 = boot.split("sec = ").nth(1)?.split(',').next()?.trim().parse().ok()?;
    Some(seconds * 1000)
}

/// Linux (and WSL2): two looks at `/proc/stat` a moment apart.
#[cfg(not(target_os = "macos"))]
pub(super) async fn cpu_now() -> Option<u32> {
    let first = tokio::fs::read_to_string("/proc/stat").await.ok()?;
    tokio::time::sleep(Duration::from_millis(250)).await;
    let second = tokio::fs::read_to_string("/proc/stat").await.ok()?;
    cpu_percent(&first, &second)
}

#[cfg(not(target_os = "macos"))]
async fn memory() -> Option<String> {
    memory_line(&tokio::fs::read_to_string("/proc/meminfo").await.ok()?)
}

/// `df -k` of the home folder's disk.
#[cfg(not(target_os = "macos"))]
async fn df() -> Option<String> {
    run("df", &["-k", &crate::accounts::home().to_string_lossy()], TIMEOUT).await.ok()
}

async fn disk() -> Option<String> {
    disk_now().await.map(|disk| format!("disk {} GB free", (disk.total_gb - disk.used_gb).round()))
}

pub(super) async fn disk_now() -> Option<Disk> {
    disk_of(&df().await?)
}

/// When the computer started, in ms: now less `/proc/uptime`'s first number, in seconds.
#[cfg(not(target_os = "macos"))]
async fn boot_time() -> Option<i64> {
    let uptime = tokio::fs::read_to_string("/proc/uptime").await.ok()?;
    Some(now_ms() - uptime_ms(&uptime)?)
}

/// The memory's numbers: total, the share still free, the kernel's pressure level and the swap used.
#[cfg(target_os = "macos")]
pub(super) async fn memory_now() -> Option<Memory> {
    let names = ["-n", "hw.memsize", "kern.memorystatus_level", "kern.memorystatus_vm_pressure_level", "vm.swapusage"];
    mac_memory(&run("sysctl", &names, TIMEOUT).await.ok()?)
}

#[cfg(not(target_os = "macos"))]
pub(super) async fn memory_now() -> Option<Memory> {
    linux_memory(&tokio::fs::read_to_string("/proc/meminfo").await.ok()?)
}

/// `sysctl`'s four lines: bytes, the free percentage, 1 normal · 2 warn · 4 critical, and
/// `total = 2048.00M  used = 512.00M  free = …`.
#[cfg_attr(not(target_os = "macos"), allow(dead_code))]
fn mac_memory(text: &str) -> Option<Memory> {
    let mut lines = text.lines();
    let total: u64 = lines.next()?.trim().parse().ok()?;
    let free: u32 = lines.next()?.trim().parse().ok()?;
    let pressure = match lines.next()?.trim() {
        "4" => Pressure::Critical,
        "2" => Pressure::Warn,
        _ => Pressure::Normal,
    };
    let swap = lines.next().and_then(|line| line.split("used = ").nth(1)?.split('M').next()?.trim().parse::<f64>().ok());
    Some(load::memory_of(total, free, pressure, (swap.unwrap_or(0.0) * 1024.0 * 1024.0) as u64))
}

/// `/proc/meminfo`: free is `MemAvailable`; Linux names no pressure level, so under 10% is critical, under 25% a
/// warning.
#[cfg_attr(target_os = "macos", allow(dead_code))]
fn linux_memory(meminfo: &str) -> Option<Memory> {
    let kilobytes = |name: &str| -> Option<u64> {
        meminfo.lines().find_map(|line| line.strip_prefix(name))?.trim().trim_end_matches("kB").trim().parse().ok()
    };
    let total = kilobytes("MemTotal:").filter(|total| *total > 0)?;
    let free = (kilobytes("MemAvailable:")? * 100 / total) as u32;
    let pressure = match free {
        0..10 => Pressure::Critical,
        10..25 => Pressure::Warn,
        _ => Pressure::Normal,
    };
    let swap = kilobytes("SwapTotal:").unwrap_or(0).saturating_sub(kilobytes("SwapFree:").unwrap_or(0));
    Some(load::memory_of(total * 1024, free, pressure, swap * 1024))
}

/// `df -k`'s second line: the size in kilobytes is its second column, what is still available its fourth. The used is
/// the rest, not the third column: on a Mac the data volume shares its container with the system's volumes, which
/// that column leaves out.
fn disk_of(df: &str) -> Option<Disk> {
    let columns: Vec<&str> = df.lines().nth(1)?.split_whitespace().collect();
    let total = columns.get(1)?.parse::<f64>().ok().filter(|total| *total > 0.0)?;
    let available = columns.get(3)?.parse::<f64>().ok()?.min(total);
    let gb = |kilobytes: f64| (kilobytes * 1024.0 / 1e9 * 10.0).round() / 10.0;
    let free_pct = (available * 100.0 / total).round() as u32;
    Some(Disk { used_gb: gb(total - available), total_gb: gb(total), free_pct })
}

/// `/proc/stat`'s first line is `cpu user nice system idle iowait irq softirq steal …`, in ticks since boot.
#[cfg_attr(target_os = "macos", allow(dead_code))]
fn cpu_percent(before: &str, after: &str) -> Option<u32> {
    let ticks = |text: &str| -> Option<(u64, u64)> {
        let numbers: Vec<u64> = text.lines().next()?.strip_prefix("cpu ")?.split_whitespace().filter_map(|n| n.parse().ok()).collect();
        let idle = numbers.get(3)? + numbers.get(4).copied().unwrap_or(0);
        Some((numbers.iter().take(8).sum(), idle))
    };
    let ((total_before, idle_before), (total_after, idle_after)) = (ticks(before)?, ticks(after)?);
    let total = total_after.checked_sub(total_before).filter(|total| *total > 0)?;
    let idle = idle_after.saturating_sub(idle_before).min(total);
    Some(((total - idle) as f64 * 100.0 / total as f64).round() as u32)
}

/// `/proc/meminfo`'s `MemAvailable` (kB) — what a program can still get, caches given back.
#[cfg_attr(target_os = "macos", allow(dead_code))]
fn memory_line(meminfo: &str) -> Option<String> {
    let kilobytes: f64 = meminfo.lines().find_map(|line| line.strip_prefix("MemAvailable:"))?.trim().trim_end_matches("kB").trim().parse().ok()?;
    Some(format!("{} GB free", (kilobytes * 1024.0 / GB).round()))
}

/// `/proc/uptime` is `seconds-up seconds-idle`: the first, in ms.
#[cfg_attr(target_os = "macos", allow(dead_code))]
fn uptime_ms(uptime: &str) -> Option<i64> {
    let seconds: f64 = uptime.split_whitespace().next()?.parse().ok()?;
    Some((seconds * 1000.0) as i64)
}

/// `6 days`, `2 h`, `5 min`.
fn since(at: i64) -> String {
    let minutes = (now_ms() - at).max(0) / 60_000;
    match minutes {
        minutes if minutes >= 2 * 24 * 60 => format!("{} days", minutes / (24 * 60)),
        minutes if minutes >= 60 => format!("{} h", minutes / 60),
        minutes => format!("{minutes} min"),
    }
}

/// The program's output; fails when it is not installed, fails or hangs.
pub(super) async fn run(program: &str, arguments: &[&str], timeout: Duration) -> Result<String> {
    let path = crate::paths::program(program).with_context(|| format!("{program} is not installed"))?;
    run_at(&path, arguments, timeout).await
}

/// The output of the program at `path`; fails when it fails or hangs.
pub(super) async fn run_at(path: &Path, arguments: &[&str], timeout: Duration) -> Result<String> {
    let program = path.file_name().map(|name| name.to_string_lossy().into_owned()).unwrap_or_default();
    let mut command = Command::new(path);
    command.args(arguments).kill_on_drop(true);
    let output = tokio::time::timeout(timeout, command.output()).await.with_context(|| format!("{program} hung"))??;
    if !output.status.success() {
        bail!("{program}: {}", String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(String::from_utf8_lossy(&output.stdout).into_owned())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn linux_numbers_are_read_from_proc() {
        let before = "cpu  100 0 100 800 0 0 0 0 0 0\ncpu0 1 2 3 4\n";
        let after = "cpu  150 0 150 900 0 0 0 0 0 0\ncpu0 1 2 3 4\n";
        // 200 ticks passed, 100 of them idle.
        assert_eq!(cpu_percent(before, after), Some(50));
        assert_eq!(cpu_percent(before, before), None);
        assert_eq!(cpu_percent("junk", after), None);
        let mac = "      cpu    load average\n us sy id   1m   5m   15m\n 12  6 82  3.60 4.02 4.11\n 30 11 59  3.60 4.02 4.11\n";
        assert_eq!(mac_cpu(mac), Some(41));
        assert_eq!(mac_cpu("      cpu    load average\n us sy id   1m   5m   15m\n 12  6 82  3.60 4.02 4.11\n"), None);
        let meminfo = "MemTotal:       16000000 kB\nMemFree:  100 kB\nMemAvailable:    8388608 kB\n";
        assert_eq!(memory_line(meminfo).as_deref(), Some("8 GB free"));
        assert_eq!(memory_line("MemTotal: 1 kB\n"), None);
        assert_eq!(uptime_ms("3600.52 7000.10\n"), Some(3_600_520));
        assert_eq!(uptime_ms(""), None);
    }

    #[test]
    fn the_disk_is_read_from_df() {
        let df = "Filesystem 1K-blocks Used Available Use% Mounted on\n/dev/sda1 100000000 1000 20000000 5% /\n";
        assert_eq!(disk_of(df), Some(Disk { used_gb: 81.9, total_gb: 102.4, free_pct: 20 }));
        // A Mac's data volume: what its own Used leaves out, the system's volumes, is used all the same.
        let mac = "Filesystem 1024-blocks Used Available Capacity iused ifree %iused Mounted on\n\
                   /dev/disk3s5 482746452 391447840 64708968 86% 5467574 647089680 1% /System/Volumes/Data\n";
        assert_eq!(disk_of(mac), Some(Disk { used_gb: 428.1, total_gb: 494.3, free_pct: 13 }));
        assert_eq!(disk_of("Filesystem\n/dev/sda1 0 0 0 0% /\n"), None);
        assert_eq!(disk_of("junk"), None);
    }

    #[test]
    fn the_memory_is_read_from_sysctl_and_meminfo() {
        let mac = mac_memory("34359738368\n33\n1\ntotal = 2048.00M  used = 512.00M  free = 1536.00M  (encrypted)\n").unwrap();
        assert_eq!(mac, Memory { used_gb: 21.4, total_gb: 32.0, free_pct: 33, pressure: Pressure::Normal, swap_gb: 0.5 });
        assert_eq!(mac_memory("34359738368\n8\n4\n").unwrap().pressure, Pressure::Critical);
        assert_eq!(mac_memory("junk"), None);
        let meminfo = "MemTotal:       16777216 kB\nMemAvailable:    3355443 kB\nSwapTotal: 2097152 kB\nSwapFree: 1048576 kB\n";
        let linux = linux_memory(meminfo).unwrap();
        assert_eq!(linux, Memory { used_gb: 13.0, total_gb: 16.0, free_pct: 19, pressure: Pressure::Warn, swap_gb: 1.0 });
        assert_eq!(linux_memory("MemTotal: 0 kB\n"), None);
    }

    #[tokio::test]
    async fn the_status_always_ends_with_the_daemons_own_numbers() {
        let status = mac_status(now_ms() - 5 * 60_000).await;
        assert!(status.contains("daemon up 5 min") && status.contains("otto "), "{status}");
    }
}
