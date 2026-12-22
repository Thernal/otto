//! The owner's own names for agents' tabs, from `otto here title|subtitle` in a folder: kept in
//! `~/.config/otto/cmux/names.json` by folder, and given to each agent working in that folder or below it, in place of
//! what Otto names it (`look.rs`). A title with no `/` names the part, so the tab stays in its project's row; a
//! subtitle takes the agent's name's place after its state's words.

use anyhow::Result;
use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;
use std::path::{Path, PathBuf};

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct Name {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub title: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub subtitle: Option<String>,
}

/// The names, by folder.
#[derive(Debug, Default, Serialize, Deserialize)]
pub struct Names(BTreeMap<String, Name>);

fn path() -> PathBuf {
    super::dir().join("names.json")
}

impl Names {
    pub fn load() -> Self {
        std::fs::read(path()).ok().and_then(|bytes| serde_json::from_slice(&bytes).ok()).unwrap_or_default()
    }

    pub fn save(&self) -> Result<()> {
        let _ = std::fs::create_dir_all(super::dir());
        crate::paths::write_atomic(&path(), &serde_json::to_vec_pretty(self)?)?;
        Ok(())
    }

    /// The name for an agent in `cwd`: the one given to the deepest folder that holds it.
    pub fn of(&self, cwd: &str) -> Option<&Name> {
        let cwd = Path::new(cwd);
        self.0.iter().filter(|(folder, _)| cwd.starts_with(folder.as_str())).max_by_key(|(folder, _)| folder.len()).map(|(_, name)| name)
    }

    /// The name given to `folder` itself.
    pub fn get(&self, folder: &str) -> Option<&Name> {
        self.0.get(folder)
    }

    /// Gives `folder` a title or a subtitle; `None` takes the owner's away, and Otto's comes back.
    pub fn set(&mut self, folder: &str, subtitle: bool, text: Option<String>) {
        let name = self.0.entry(folder.to_owned()).or_default();
        let field = if subtitle { &mut name.subtitle } else { &mut name.title };
        *field = text.map(|text| text.trim().to_owned()).filter(|text| !text.is_empty());
        if *name == Name::default() {
            self.0.remove(folder);
        }
    }
}

/// The title Otto gives (`Project/part`) with the owner's in its place: a title with a `/` whole, else as the part.
pub fn title(otto: &str, own: Option<&str>) -> String {
    match own.map(str::trim).filter(|own| !own.is_empty()) {
        None => otto.to_owned(),
        Some(own) if own.contains('/') => own.to_owned(),
        Some(own) => match otto.split_once('/') {
            Some((project, _)) => format!("{project}/{own}"),
            None => own.to_owned(),
        },
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_deepest_folder_names_the_agent_and_a_title_keeps_its_project() {
        let mut names = Names::default();
        names.set("/w/shop", false, Some("Main".into()));
        names.set("/w/shop.worktrees/paging", true, Some("Paging v5".into()));
        names.set("/w/shop.worktrees/paging", false, Some("paging".into()));
        assert_eq!(names.of("/w/shop/app").and_then(|name| name.title.as_deref()), Some("Main"));
        let paging = names.of("/w/shop.worktrees/paging").unwrap();
        assert_eq!((paging.title.as_deref(), paging.subtitle.as_deref()), (Some("paging"), Some("Paging v5")));
        assert!(names.of("/w/shopx").is_none(), "a folder is matched whole, not by its name's start");
        names.set("/w/shop", false, None);
        assert!(names.get("/w/shop").is_none(), "nothing left of it");
        assert_eq!(title("Acme/shop-android-app", Some("paging")), "Acme/paging");
        assert_eq!(title("Acme/shop-android-app", Some("Mine/x")), "Mine/x");
        assert_eq!(title("Acme/shop-android-app", Some("  ")), "Acme/shop-android-app");
        assert_eq!(title("Acme/shop-android-app", None), "Acme/shop-android-app");
    }
}
