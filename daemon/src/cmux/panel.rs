//! `otto dashboard panel`: Otto's Load screen, for the cmux Dock — each computer's load, memory and storage, how many
//! agents work there, the builds that run there (an agent's or not; they count in its load) and the starts queued,
//! then each account's limits, the one used last first (`dashboard.hiddenAccounts` in `daemon.json` leaves an alias
//! out), a line between each two; last the agents still open whose tab the owner closed, and how many tmux panes run no
//! Claude (`otto sessions` lists both). The agents themselves are in
//! the sidebar: one line counts them, so the screen does not grow and shrink as they start and stop. Drawn from the
//! daemon's local link (`macs`, `limits`, `load`) as it changes, and again every few seconds for the times in it. While
//! no `otto chat` keeps the agents' tabs, it keeps them (`bridge.rs`).

use crate::protocol::Limits;
use crate::socket::{Call, Reply, Request};
use anyhow::{Result, bail};
use serde_json::Value;
use std::collections::HashMap;
use std::io::Write;
use std::time::Duration;

const RESET: &str = "\x1b[0m";
const BOLD: &str = "\x1b[1m";
const DIM: &str = "\x1b[2m";
const ORANGE: &str = "\x1b[38;2;255;159;10m";
const RED: &str = "\x1b[38;2;255;69;58m";
const BLUE: &str = "\x1b[38;2;76;141;255m";
const GREEN: &str = "\x1b[38;2;48;209;88m";
const GREY: &str = "\x1b[38;2;142;142;147m";
const PURPLE: &str = "\x1b[38;2;191;90;242m";

/// Drawn again this often with nothing new: the times and who is online change by the clock.
const REDRAW: Duration = Duration::from_secs(10);
/// A burst of changes is one frame.
const SETTLE: Duration = Duration::from_millis(300);
const RETRY: Duration = Duration::from_secs(3);
/// A computer not heard from this long is offline.
const ONLINE_WITHIN: i64 = 5 * 60 * 1000;
/// An account's limits read this long ago say when.
const STALE_AFTER: i64 = 60 * 60 * 1000;
/// Accounts used within one such stretch of each other keep their order: two in use together do not swap places.
const USED_TOGETHER: i64 = 10 * 60 * 1000;
/// How long the Load screen gives a Worktrees tab restored with its Dock to start before it opens one.
const WORKTREES_WAIT: Duration = Duration::from_secs(5);
/// The agents with no tab the screen names, at most.
const UNTABBED_SHOWN: usize = 6;

type Items = HashMap<(String, Option<String>, String), Value>;

pub async fn run() -> Result<()> {
    super::layout::register_panel();
    tokio::spawn(super::bridge::keep());
    tokio::spawn(worktrees_beside());
    let mut out = std::io::stdout();
    let _ = write!(out, "\x1b[?25l");
    let mut resized = tokio::signal::unix::signal(tokio::signal::unix::SignalKind::window_change())?;
    let result = tokio::select! {
        result = draw_loop(&mut resized) => result,
        _ = tokio::signal::ctrl_c() => Ok(()),
    };
    let _ = write!(out, "\x1b[?25h");
    let _ = out.flush();
    result
}

/// The Worktrees tab beside this screen in its Dock, once a restored one has had the time to start.
async fn worktrees_beside() {
    let Some(workspace) = super::own_workspace() else { return };
    tokio::time::sleep(WORKTREES_WAIT).await;
    let opened = match super::Cmux::find() {
        Ok(cmux) => super::layout::worktrees_tab(&cmux, &workspace).await,
        Err(error) => Err(error),
    };
    match opened {
        Ok(true) => super::log("panel: the Worktrees tab opened beside the Load screen"),
        Ok(false) => {}
        Err(error) => super::log(&format!("panel: no Worktrees tab: {error:#}")),
    }
}

async fn draw_loop(resized: &mut tokio::signal::unix::Signal) -> Result<()> {
    loop {
        let error = match follow(resized).await {
            Ok(()) => "the daemon closed the link".to_owned(),
            Err(error) => format!("{error:#}"),
        };
        show(&format!("{BOLD}Otto{RESET}\n\nOtto's daemon does not answer: {error}\nTrying again…"));
        tokio::time::sleep(RETRY).await;
    }
}

/// One link to the daemon, drawn from until it goes.
async fn follow(resized: &mut tokio::signal::unix::Signal) -> Result<()> {
    let topics = ["macs", "limits", "load"].map(str::to_owned).to_vec();
    let mut call = Call::start(&Request::Subscribe { topics: Some(topics), since: None }).await?;
    let mut items = Items::new();
    let mut due = Some(tokio::time::Instant::now() + SETTLE);
    let mut redraw = tokio::time::interval(REDRAW);
    loop {
        let settle = async {
            match due {
                Some(at) => tokio::time::sleep_until(at).await,
                None => std::future::pending().await,
            }
        };
        tokio::select! {
            reply = call.next() => {
                match reply? {
                    Some(Reply::Snapshot { items: all, .. }) => {
                        items = all.into_iter().map(|item| ((item.topic, item.mac_id, item.key), item.value)).collect();
                    }
                    Some(Reply::Change { topic, mac_id, key, value, .. }) => {
                        if value.is_null() {
                            items.remove(&(topic, mac_id, key));
                        } else {
                            items.insert((topic, mac_id, key), value);
                        }
                    }
                    Some(Reply::Error { message }) => bail!("{message}"),
                    Some(_) => continue,
                    None => return Ok(()),
                }
                due.get_or_insert_with(|| tokio::time::Instant::now() + SETTLE);
            }
            _ = redraw.tick() => { due.get_or_insert_with(tokio::time::Instant::now); }
            _ = resized.recv() => { due.get_or_insert_with(tokio::time::Instant::now); }
            () = settle => {
                due = None;
                let width = crossterm::terminal::size().map(|(columns, _)| usize::from(columns)).unwrap_or(44);
                let extra = Extra::read().await;
                show(&frame(&items, &extra, width, crate::log::now_ms()));
            }
        }
    }
}

fn show(text: &str) {
    let mut out = std::io::stdout();
    let _ = writeln!(out, "\x1b[H\x1b[2J{text}");
    let _ = out.flush();
}

/// The items of `topic`, by `(computer, key)`.
fn of<'a>(items: &'a Items, topic: &'a str) -> impl Iterator<Item = (Option<&'a str>, &'a str, &'a Value)> {
    items.iter().filter(move |((held, _, _), _)| held == topic).map(|((_, mac, key), value)| (mac.as_deref(), key.as_str(), value))
}

/// What the screen shows past the daemon's items.
#[derive(Default)]
struct Extra {
    /// The aliases left out of the accounts.
    hidden: Vec<String>,
    untabbed: Vec<super::bridge::Untabbed>,
    /// The tmux panes that run no Claude session: the owner's shells, and those a Claude left behind.
    strays: usize,
}

impl Extra {
    /// Read now: the settings, the daemon's panes (none known, and neither list is shown), the tabs and tmux.
    async fn read() -> Self {
        let hidden = crate::daemon::settings().dashboard.hidden_accounts;
        let Ok(known) = super::bridge::panes().await else { return Self { hidden, ..Self::default() } };
        let running = known.iter().map(|pane| format!("{} {}", pane.socket, pane.pane)).collect();
        let strays = tokio::task::spawn_blocking(move || crate::here::stray_count(&known)).await.unwrap_or(0);
        Self { hidden, untabbed: super::bridge::untabbed(&running), strays }
    }
}

fn frame(items: &Items, extra: &Extra, width: usize, now: i64) -> String {
    let size = width.saturating_sub(24).clamp(8, 30);
    let rule = format!("{GREY}{}{RESET}", "─".repeat(width.saturating_sub(1).clamp(8, 80)));
    let mut out = vec![format!("{BOLD}Computers{RESET}")];
    let mut macs: Vec<(&str, &Value)> = of(items, "macs").map(|(_, key, value)| (key, value)).collect();
    macs.sort_by_key(|(id, mac)| (mac["name"].as_str().unwrap_or(id).to_lowercase(), id.to_owned()));
    for (index, (mac_id, mac)) in macs.iter().enumerate() {
        if index > 0 {
            out.push(rule.clone());
        }
        let online = now - mac["lastSeenAt"].as_i64().unwrap_or(0) < ONLINE_WITHIN;
        let dot = format!("{}●{RESET}", if online { GREEN } else { GREY });
        out.push(format!("{dot} {BOLD}{}{RESET}", mac["name"].as_str().unwrap_or(mac_id)));
        // Offline, or with nothing reported, its rows stay, empty and dim: the screen keeps its shape.
        let load = of(items, "load").find(|(_, key, _)| key == mac_id).map(|(_, _, value)| value).filter(|_| online);
        let part = |name: &str| load.and_then(|load| load.get(name)).filter(|part| part.is_object());
        let budget = load.map_or(0.0, |load| load["budget"].as_f64().unwrap_or(0.0));
        let used = load.map(|load| load["used"].as_f64().unwrap_or(0.0)).filter(|_| budget > 0.0);
        let used = used.map(|used| (used * 100.0 / budget, format!("{}/{}", number(used), number(budget))));
        out.push(gauge("Load", used, size));
        let memory = part("memory").map(|memory| {
            let (used, total) = (memory["usedGb"].as_f64().unwrap_or(0.0), memory["totalGb"].as_f64().unwrap_or(0.0));
            (100.0 - memory["freePct"].as_f64().unwrap_or(100.0), format!("{}/{} GB", number(used), number(total)))
        });
        out.push(gauge("Memory", memory, size));
        // Whole gigabytes: a disk's are hundreds.
        let disk = part("disk").map(|disk| {
            let (used, total) = (disk["usedGb"].as_f64().unwrap_or(0.0), disk["totalGb"].as_f64().unwrap_or(0.0));
            let numbers = format!("{}/{} GB", number(used.round()), number(total.round()));
            (100.0 - disk["freePct"].as_f64().unwrap_or(100.0), numbers)
        });
        out.push(gauge("Storage", disk, size));
        let builds: Vec<&Value> = load.and_then(|load| load["builds"].as_array()).into_iter().flatten().collect();
        // An agent with a build running is counted on the builds' line, not here.
        let building = |session: &Value| builds.iter().any(|build| build["sessionId"] == *session);
        let holders = load.and_then(|load| load["holders"].as_array()).into_iter().flatten();
        let working = holders.filter(|holder| !building(&holder["sessionId"])).count();
        out.push(match working {
            0 => format!("  {DIM}Nothing working{RESET}"),
            working => format!("  {BLUE}●{RESET} {working} working"),
        });
        out.push(match builds.len() {
            0 => format!("  {DIM}Nothing building{RESET}"),
            count => {
                let each: Vec<String> = builds.iter().map(|build| built(build, now)).collect();
                let line = format!("{count} building · {}", each.join(", "));
                format!("  {PURPLE}●{RESET} {}", cut(&line, width.saturating_sub(5)))
            }
        });
        for start in load.and_then(|load| load["queue"].as_array()).into_iter().flatten() {
            let name = cut(start["name"].as_str().unwrap_or_default(), width.saturating_sub(22));
            out.push(format!("  {ORANGE}◌ queued: {name} ({}){RESET}", start["wait"].as_str().unwrap_or("?")));
        }
    }
    out.extend([String::new(), format!("{BOLD}Accounts{RESET}")]);
    // Each account by the alias a computer knows it as; the personal one first.
    let mut aliases: HashMap<&str, &str> = HashMap::new();
    for (_, mac) in &macs {
        for (alias, account) in mac["aliases"].as_object().into_iter().flatten() {
            if let Some(account) = account.as_str() {
                aliases.insert(account, alias);
            }
        }
    }
    // An account with no limits is left out, and so is one hidden; the one used last first, the personal one first
    // of those used together.
    let mut accounts: Vec<(&str, &Value, i64)> = aliases
        .into_iter()
        .filter(|(_, alias)| !extra.hidden.iter().any(|hidden| hidden == alias))
        .filter_map(|(account, alias)| {
            let limits = of(items, "limits").find(|(_, key, _)| *key == account).map(|(_, _, value)| value)?;
            Some((alias, limits, limits["updatedAt"].as_i64().unwrap_or(0)))
        })
        .collect();
    accounts.sort_by_key(|(alias, _, updated)| (std::cmp::Reverse(updated / USED_TOGETHER), *alias != "personal", alias.to_owned()));
    for (index, (alias, limits, updated)) in accounts.into_iter().enumerate() {
        if index > 0 {
            out.push(rule.clone());
        }
        let stale = if now - updated < STALE_AFTER { String::new() } else { format!("{DIM}  as of {}{RESET}", when(updated, now)) };
        out.push(format!("{BOLD}{alias}{RESET}{stale}"));
        for (key, label) in [("fiveHour", "5 hours"), ("sevenDay", "Week   ")] {
            let window = &limits[key];
            // Claude reports no 5-hour window while none is open: nothing used in the last five hours.
            if !window.is_object() {
                if key == "fiveHour" {
                    out.push(format!("  {label} {} 0%", bar(0.0, size)));
                    out.push(format!("          {DIM}none open: the next message starts it{RESET}"));
                }
                continue;
            }
            let resets = window["resetsAt"].as_i64().unwrap_or(0);
            if resets < now {
                out.push(format!("  {label} {DIM}reset since the last report{RESET}"));
                continue;
            }
            let percent = window["usedPercentage"].as_f64().unwrap_or(0.0);
            out.push(format!("  {label} {} {}%", bar(percent, size), number(percent)));
            out.push(format!("          {DIM}resets {}{RESET}", when(resets, now)));
        }
        // The day's share of the week, Otto's rules → Load: past 70% nothing new of the lowest priority, past 100% only
        // the top priority goes on.
        let parsed = serde_json::from_value::<Limits>(limits.clone()).ok();
        if let Some(today) = parsed.and_then(|limits| crate::daemon::today(&limits, now, crate::daemon::midnight(now))) {
            let used = today.used.round();
            let days = if today.days_left == 1 { "1 day left".to_owned() } else { format!("{} days left", today.days_left) };
            out.push(format!("  Today   {} {}%", bar(used, size), number(used)));
            out.push(format!("          {DIM}of {}% of the week · {days}{RESET}", number(today.allowance.round())));
        }
    }
    if !extra.untabbed.is_empty() || extra.strays > 0 {
        out.extend([String::new(), format!("{BOLD}Open, no tab{RESET}")]);
        for agent in extra.untabbed.iter().take(UNTABBED_SHOWN) {
            let line = format!("{} · {}", agent.title, agent.description);
            out.push(format!("{}●{RESET} {}", colour(agent.look.colour()), cut(&line, width.saturating_sub(3))));
        }
        if extra.untabbed.len() > UNTABBED_SHOWN {
            out.push(format!("{DIM}and {} more{RESET}", extra.untabbed.len() - UNTABBED_SHOWN));
        }
        match extra.strays {
            0 => {}
            1 => out.push(format!("{GREY}◌{RESET} 1 tmux pane with no Claude")),
            strays => out.push(format!("{GREY}◌{RESET} {strays} tmux panes with no Claude")),
        }
        out.push(format!("{DIM}otto sessions: each, and closing one{RESET}"));
    }
    let time = chrono::DateTime::from_timestamp_millis(now).map(|at| at.with_timezone(&chrono::Local).format("%H:%M:%S").to_string());
    out.extend([String::new(), format!("{DIM}updated {}{RESET}", time.unwrap_or_default())]);
    if let Some(status) = super::bridge::status() {
        out.push(format!("{DIM}{}{RESET}", cut(&status, width.saturating_sub(1))));
    }
    out.join("\n")
}

/// A build as one line names it: its repo's part ("shop-android-app"), what builds, and for how long, or that it waits
/// for the build slot.
fn built(build: &Value, now: i64) -> String {
    let label = build["label"].as_str().unwrap_or_default();
    let label = label.rsplit_once(" · ").map_or(label, |(_, part)| part);
    let kind = build["kind"].as_str().unwrap_or("build");
    if build["queued"] == true {
        return format!("{label} {kind} queued");
    }
    let minutes = (now - build["since"].as_i64().unwrap_or(now)).max(0) / 60_000;
    let time = match minutes {
        0 => "<1m".to_owned(),
        1..60 => format!("{minutes}m"),
        _ => format!("{}h{:02}m", minutes / 60, minutes % 60),
    };
    format!("{label} {kind} {time}")
}

/// A `#RRGGBB` colour as the terminal's.
fn colour(hex: &str) -> String {
    let channel = |at: usize| hex.get(at..at + 2).and_then(|pair| u8::from_str_radix(pair, 16).ok()).unwrap_or(142);
    format!("\x1b[38;2;{};{};{}m", channel(1), channel(3), channel(5))
}

/// A row of a computer: its bar and numbers, or an empty bar, dim, when it has none.
fn gauge(label: &str, reading: Option<(f64, String)>, size: usize) -> String {
    match reading {
        Some((percent, numbers)) => format!("  {label:<7} {} {numbers}", bar(percent, size)),
        None => format!("  {DIM}{label:<7} {GREY}{}{RESET}", "░".repeat(size)),
    }
}

fn bar(percent: f64, width: usize) -> String {
    let filled = ((percent * width as f64 / 100.0).round().max(0.0) as usize).min(width);
    let colour = if percent >= 90.0 {
        RED
    } else if percent >= 70.0 {
        ORANGE
    } else {
        GREEN
    };
    format!("{colour}{}{GREY}{}{RESET}", "█".repeat(filled), "░".repeat(width - filled))
}

/// A number as few digits show it: `3`, `2.5`.
fn number(value: f64) -> String {
    let rounded = (value * 10.0).round() / 10.0;
    if rounded.fract() == 0.0 { format!("{rounded:.0}") } else { format!("{rounded:.1}") }
}

fn cut(text: &str, most: usize) -> String {
    text.chars().take(most.max(1)).collect()
}

/// A time as the screen says it: `14:05` today, `Mon 14:05` this week, `02 Dec` further.
fn when(millis: i64, now: i64) -> String {
    let local = |at: i64| chrono::DateTime::from_timestamp_millis(at).map(|at| at.with_timezone(&chrono::Local));
    let (Some(at), Some(today)) = (local(millis), local(now)) else { return String::new() };
    let format = if at.date_naive() == today.date_naive() {
        "%H:%M"
    } else if (millis - now).abs() > 6 * 24 * 60 * 60 * 1000 {
        "%d %b"
    } else {
        "%a %H:%M"
    };
    at.format(format).to_string()
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    fn plain(text: &str) -> String {
        let mut out = String::new();
        let mut chars = text.chars();
        while let Some(char) = chars.next() {
            if char == '\x1b' {
                for inner in chars.by_ref() {
                    if inner.is_ascii_alphabetic() {
                        break;
                    }
                }
            } else {
                out.push(char);
            }
        }
        out
    }

    #[test]
    fn the_screen_shows_each_computer_s_load_and_each_account_s_limits() {
        let now = 1_800_000_000_000;
        let mut items = Items::new();
        let mut put = |topic: &str, mac: Option<&str>, key: &str, value: Value| {
            items.insert((topic.to_owned(), mac.map(str::to_owned), key.to_owned()), value);
        };
        put("macs", Some("m1"), "m1", json!({"name": "Home", "lastSeenAt": now - 1000, "aliases": {"personal": "acc1", "work": "acc2"}}));
        put("macs", Some("m2"), "m2", json!({"name": "Work", "lastSeenAt": now - ONLINE_WITHIN - 1}));
        put(
            "load",
            Some("m1"),
            "m1",
            json!({"budget": 10, "used": 4, "memory": {"freePct": 25, "usedGb": 24, "totalGb": 32},
                   "disk": {"freePct": 13, "usedGb": 428.1, "totalGb": 494.3},
                   "holders": [{"sessionId": "s1", "points": 3}, {"sessionId": "s2", "points": 3}],
                   "builds": [{"kind": "Gradle", "since": now - 4 * 60_000, "label": "Acme · shop-android-app", "sessionId": "s2"},
                              {"kind": "Cargo", "since": now, "label": "Desktop", "queued": true}],
                   "queue": [{"name": "Build", "wait": "2 min"}]}),
        );
        put(
            "limits",
            None,
            "acc1",
            json!({"updatedAt": now - 1000, "fiveHour": {"usedPercentage": 42, "resetsAt": now + 3_600_000},
                   "sevenDay": {"usedPercentage": 95, "resetsAt": now - 1}}),
        );
        let shown = plain(&frame(&items, &Extra::default(), 44, now));
        let lines: Vec<&str> = shown.lines().collect();
        assert_eq!(lines[0], "Computers");
        assert_eq!(lines[1], "● Home");
        assert!(lines[2].starts_with("  Load    ") && lines[2].ends_with(" 4/10"), "{}", lines[2]);
        assert!(lines[3].starts_with("  Memory  ") && lines[3].ends_with(" 24/32 GB"), "{}", lines[3]);
        assert!(lines[4].starts_with("  Storage ") && lines[4].ends_with(" 428/494 GB"), "{}", lines[4]);
        assert_eq!(lines[5], "  ● 1 working", "the agent building is counted on the next line");
        assert!(lines[6].starts_with("  ● 2 building · shop-android-app Gradle 4m"), "{}", lines[6]);
        assert_eq!(lines[7], "  ◌ queued: Build (2 min)");
        // A line between computers; offline, the same rows, empty.
        assert_eq!(lines[8], "─".repeat(43));
        assert_eq!(lines[9], "● Work");
        let empty = "░".repeat(20);
        let rows = ["Load    ", "Memory  ", "Storage "].map(|label| format!("  {label}{empty}"));
        assert_eq!(lines[10..13], rows);
        assert_eq!(lines[13..15], ["  Nothing working", "  Nothing building"]);
        assert!(shown.contains("personal\n  5 hours "), "{shown}");
        assert!(shown.contains(" 42%\n          resets "), "{shown}");
        assert!(shown.contains("  Week    reset since the last report"), "{shown}");
        let week_only = json!({"updatedAt": now, "sevenDay": {"usedPercentage": 21, "resetsAt": now + 3_600_000}});
        let mut quiet = items.clone();
        quiet.insert(("limits".to_owned(), None, "acc1".to_owned()), week_only);
        let quiet = plain(&frame(&quiet, &Extra::default(), 44, now));
        assert!(quiet.contains(" 0%\n          none open: the next message starts it"), "no 5-hour window is none open: {quiet}");
        // The week reset since: a new one, with nothing of it reported and its seven days ahead.
        assert!(shown.contains("  Today   ") && shown.contains(" 0%\n          of 14% of the week · 7 days left"), "{shown}");
        assert!(!shown.contains("work\n"), "an account with no limits is left out: {shown}");
    }

    #[test]
    fn the_account_used_last_comes_first_a_hidden_one_not_at_all_and_closed_tabs_are_listed() {
        let now = 1_800_000_000_000;
        let mut items = Items::new();
        let mut put = |topic: &str, mac: Option<&str>, key: &str, value: Value| {
            items.insert((topic.to_owned(), mac.map(str::to_owned), key.to_owned()), value);
        };
        let aliases = json!({"personal": "a1", "work": "a2", "client": "a3"});
        put("macs", Some("m1"), "m1", json!({"name": "Home", "lastSeenAt": now, "aliases": aliases}));
        let window = json!({"usedPercentage": 10, "resetsAt": now + 3_600_000});
        put("limits", None, "a1", json!({"updatedAt": now - 3 * USED_TOGETHER, "fiveHour": window}));
        put("limits", None, "a2", json!({"updatedAt": now - 1000, "fiveHour": window}));
        put("limits", None, "a3", json!({"updatedAt": now, "fiveHour": window}));
        let untabbed = vec![super::super::bridge::Untabbed {
            title: "Acme/shop-android-app".into(),
            description: "finished · Paging".into(),
            look: super::super::look::Look::Finished,
        }];
        let extra = Extra { hidden: vec!["client".into()], untabbed, strays: 3 };
        let shown = plain(&frame(&items, &extra, 44, now));
        let accounts = shown.split("Accounts\n").nth(1).unwrap();
        let names: Vec<&str> = accounts.lines().filter(|line| ["personal", "work", "client"].contains(line)).collect();
        assert_eq!(names, ["work", "personal"], "{shown}");
        assert!(accounts.contains(&format!("\n{}\npersonal", "─".repeat(43))), "{shown}");
        assert!(shown.contains("Open, no tab\n● Acme/shop-android-app · finished · Paging\n◌ 3 tmux panes with no Claude\n"), "{shown}");
        assert!(frame(&items, &extra, 44, now).contains(&format!("{}●", colour("#30D158"))));
        assert_eq!(colour("#4C8DFF"), BLUE);
    }

    #[test]
    fn a_bar_fills_to_its_share_and_reddens_near_the_top() {
        assert_eq!(plain(&bar(50.0, 10)), "█████░░░░░");
        assert_eq!(plain(&bar(150.0, 4)), "████");
        assert_eq!(plain(&bar(-5.0, 4)), "░░░░");
        assert!(bar(95.0, 4).starts_with(RED) && bar(75.0, 4).starts_with(ORANGE) && bar(10.0, 4).starts_with(GREEN));
        assert_eq!((number(3.0), number(2.46), number(0.04)), ("3".to_owned(), "2.5".to_owned(), "0".to_owned()));
    }
}
