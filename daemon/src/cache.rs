//! `otto cache`: Otto's cache of files on this Mac — what the phone dropped in (`~/.cache/otto-work/attachments/`) and
//! what was handed to the owner (`~/.cache/otto-work/outgoing/`), a folder per day. Nothing else in
//! `~/.cache/otto-work` is touched: briefs, logs and build folders there belong to the work that made them.

use anyhow::{Result, bail};
use std::path::{Path, PathBuf};

/// Each folder of the cache, with what it holds.
fn folders() -> [(&'static str, PathBuf); 2] {
    [
        ("dropped into the app", crate::daemon::upload::root()),
        ("handed to the owner", crate::daemon::outgoing::root()),
    ]
}

pub fn run(action: &str, older_than: Option<u32>, dry_run: bool) -> Result<()> {
    match action {
        "show" => {
            for (what, root) in folders() {
                let days = days(&root);
                let bytes: u64 = days.iter().map(|(_, day)| size(day)).sum();
                println!(
                    "{} — {what}: {} in {} day(s)",
                    tilde(&root),
                    crate::daemon::outgoing::size_label(bytes),
                    days.len()
                );
            }
            println!("`otto cache clean [--older-than DAYS]` deletes them.");
            Ok(())
        }
        "clean" => {
            let today = chrono::Local::now().date_naive();
            let (mut count, mut bytes) = (0, 0);
            for (_, root) in folders() {
                for (date, day) in days(&root) {
                    let old = match (older_than, chrono::NaiveDate::parse_from_str(&date, "%Y-%m-%d")) {
                        (None, _) => true,
                        (Some(limit), Ok(date)) => (today - date).num_days() > i64::from(limit),
                        // A folder not named for a day is no day's: kept unless everything goes.
                        (Some(_), Err(_)) => false,
                    };
                    if !old {
                        continue;
                    }
                    let size = size(&day);
                    if dry_run {
                        println!("would delete {} ({})", tilde(&day), crate::daemon::outgoing::size_label(size));
                    } else {
                        std::fs::remove_dir_all(&day)?;
                    }
                    (count, bytes) = (count + 1, bytes + size);
                }
            }
            let verb = if dry_run { "Would free" } else { "Freed" };
            println!("{verb} {} in {count} day folder(s).", crate::daemon::outgoing::size_label(bytes));
            Ok(())
        }
        action => bail!("no action {action}: show, clean"),
    }
}

/// The day folders under `root`, by name, oldest first.
fn days(root: &Path) -> Vec<(String, PathBuf)> {
    let Ok(entries) = std::fs::read_dir(root) else { return Vec::new() };
    let mut days: Vec<_> = entries
        .flatten()
        .filter(|entry| entry.file_type().is_ok_and(|kind| kind.is_dir()))
        .map(|entry| (entry.file_name().to_string_lossy().into_owned(), entry.path()))
        .collect();
    days.sort();
    days
}

fn size(path: &Path) -> u64 {
    match std::fs::symlink_metadata(path) {
        Ok(metadata) if metadata.is_dir() => {
            std::fs::read_dir(path).map(|entries| entries.flatten().map(|entry| size(&entry.path())).sum()).unwrap_or(0)
        }
        Ok(metadata) => metadata.len(),
        Err(_) => 0,
    }
}

fn tilde(path: &Path) -> String {
    match path.strip_prefix(crate::accounts::home()) {
        Ok(rest) => format!("~/{}", rest.display()),
        Err(_) => path.display().to_string(),
    }
}
