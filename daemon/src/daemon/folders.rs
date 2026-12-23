//! `foldersList`: the folders of this computer, one level at a time, for an app that chooses where an agent opens.

use super::{expand, home_relative};
use anyhow::{Context, Result, bail};
use serde_json::{Value, json};
use std::path::Path;

/// How many folders one answer holds.
const MOST: usize = 500;

/// The folders in `path` (the home folder when absent), by name; the hidden ones are left out.
pub(super) async fn list(path: Option<&str>) -> Result<String> {
    let folder = expand(path.map(str::trim).filter(|path| !path.is_empty()).unwrap_or("~"));
    if !folder.is_absolute() {
        bail!("`path` is a full path or starts with ~");
    }
    tokio::task::spawn_blocking(move || read(&folder)).await?.map(|answer| answer.to_string())
}

fn read(folder: &Path) -> Result<Value> {
    let shown = |path: &Path| home_relative(&path.to_string_lossy());
    let entries = std::fs::read_dir(folder).with_context(|| format!("{} cannot be read", shown(folder)))?;
    let mut names: Vec<String> = entries
        .filter_map(Result::ok)
        .filter(|entry| entry.path().is_dir())
        .map(|entry| entry.file_name().to_string_lossy().into_owned())
        .filter(|name| !name.starts_with('.'))
        .collect();
    names.sort_by_key(|name| name.to_lowercase());
    let is_cut = names.len() > MOST;
    names.truncate(MOST);
    let folders: Vec<Value> = names
        .into_iter()
        .map(|name| {
            let is_repo = folder.join(&name).join(".git").exists();
            if is_repo { json!({ "name": name, "repo": true }) } else { json!({ "name": name }) }
        })
        .collect();
    let mut answer = json!({ "path": shown(folder), "folders": folders });
    if let Some(parent) = folder.parent() {
        answer["parent"] = json!(shown(parent));
    }
    if is_cut {
        answer["cut"] = json!(true);
    }
    Ok(answer)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn a_level_of_folders_by_name_without_files_and_hidden_ones() {
        let root = std::env::temp_dir().join(format!("otto-folders-{}", std::process::id()));
        for folder in ["beta/.git", "Alpha", ".hidden"] {
            std::fs::create_dir_all(root.join(folder)).unwrap();
        }
        std::fs::write(root.join("file.txt"), "x").unwrap();
        let answer: Value = serde_json::from_str(&list(root.to_str()).await.unwrap()).unwrap();
        assert_eq!(answer["folders"], json!([{ "name": "Alpha" }, { "name": "beta", "repo": true }]));
        assert_eq!(answer["parent"], json!(home_relative(&root.parent().unwrap().to_string_lossy())));
        assert!(list(root.join("gone").to_str()).await.unwrap_err().to_string().contains("cannot be read"));
        assert!(list(Some("beta")).await.is_err(), "a relative path");
        std::fs::remove_dir_all(&root).unwrap();
    }
}
