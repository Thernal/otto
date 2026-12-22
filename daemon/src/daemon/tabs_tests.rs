use super::*;
use crate::daemon::agent::tests::{Rig, repo, rig_with};
use crate::daemon::ask::Session;
use crate::firebase::testing::Fake;
use crate::log::now_ms;
use tokio::io::{AsyncBufReadExt as _, AsyncWriteExt as _};

fn asker(session_id: &str) -> Asker {
    Asker { session_id: session_id.to_owned(), is_otto: false }
}

fn rename(agent: Option<&str>, name: &str) -> TabCall {
    TabCall::Rename { agent: agent.map(str::to_owned), name: name.to_owned() }
}

fn place(agent: &str, to: &str) -> TabCall {
    TabCall::Move { agent: Some(agent.to_owned()), to: to.to_owned() }
}

/// An agent in `folder`, titled by its first prompt.
async fn agent(daemon: &Daemon, id: &str, folder: &std::path::Path, title: &str) {
    let project = crate::project::folder(&folder.to_string_lossy());
    let session = Session { id: id.to_owned(), account_id: "a".to_owned(), alias: "personal".to_owned(), project, about: Default::default() };
    let input = json!({ "cwd": folder.to_string_lossy(), "prompt": title });
    daemon.track("UserPromptSubmit", &session, &input, None).await;
}

/// Two hubs, `Atlas` with two repos and `Recipes` with one, and the folder of each repo.
fn hubs(rig: &Rig) -> [std::path::PathBuf; 3] {
    let folders = ["Atlas/app", "Atlas/server", "Recipes"].map(|folder| rig.directory.join(folder));
    folders.iter().for_each(|folder| repo(folder));
    let hub = |name: &str, root: &std::path::Path, repos: &str| {
        let note = rig.directory.join("vault/02 Projects").join(name);
        std::fs::create_dir_all(&note).unwrap();
        std::fs::write(note.join(format!("{name}.md")), format!("---\nroot: {}\nrepos: [{repos}]\n---\n", root.display())).unwrap();
    };
    hub("Atlas", &rig.directory.join("Atlas"), "app, server");
    hub("Recipes", &folders[2], "");
    folders
}

async fn tab(daemon: &Daemon, id: &str) -> Option<Tab> {
    daemon.sessions.get(id).await.unwrap().live.tab
}

#[tokio::test(flavor = "multi_thread")]
async fn an_agent_renames_and_moves_tabs_and_one_unsure_changes_nothing() {
    let (firebase, _database) = Fake::start(json!({})).await;
    let Some(rig) = rig_with("tabs", firebase) else { return };
    let daemon = &rig.daemon;
    let [app, server, recipes] = hubs(&rig);
    agent(daemon, "s-app-0001", &app, "Fix the crash").await;
    agent(daemon, "s-srv-0001", &server, "Fix the crash").await;
    agent(daemon, "s-rec-0001", &recipes, "Add the oven timer").await;

    // Two fit: refused with both, and neither is renamed.
    let refused = daemon.tabs(asker("s-rec-0001"), rename(Some("fix the crash"), "x")).await.unwrap_err().to_string();
    assert!(refused.contains("s-app-0001") && refused.contains("s-srv-0001"), "{refused}");
    assert_eq!(tab(daemon, "s-srv-0001").await, None);

    // Its own, unnamed; another by its title, its new one too.
    let said = daemon.tabs(asker("s-app-0001"), rename(None, "  Crash\non start ")).await.unwrap();
    assert!(said.contains("«Crash on start»") && said.contains("s-app-0001"), "{said}");
    daemon.tabs(asker("s-app-0001"), rename(Some("oven timer"), "Timer")).await.unwrap();
    daemon.tabs(asker("s-app-0001"), rename(Some("timer"), "Oven")).await.unwrap();
    assert_eq!(tab(daemon, "s-rec-0001").await.unwrap().name.as_deref(), Some("Oven"));

    assert!(daemon.tabs(asker("s-rec-0001"), rename(Some("no such"), "x")).await.is_err());
    assert!(daemon.tabs(asker("gone"), rename(None, "x")).await.is_err(), "no tab of its own");
    // The title shown is the one asked for: a renamed tab's first prompt no longer stands in the way.
    daemon.tabs(asker("s-rec-0001"), rename(Some("fix the crash"), "Server")).await.unwrap();
    assert_eq!(tab(daemon, "s-srv-0001").await.unwrap().name.as_deref(), Some("Server"));

    // To another project's group and back; where it works stays.
    let before = daemon.sessions.get("s-rec-0001").await.unwrap();
    let said = daemon.tabs(asker("s-rec-0001"), place("Oven", "atlas server")).await.unwrap();
    assert!(said.contains("Atlas · server"), "{said}");
    let after = daemon.sessions.get("s-rec-0001").await.unwrap();
    assert_eq!(after.live.tab.as_ref().unwrap().group.as_ref().unwrap().hub, "Atlas");
    assert_eq!((&after.cwd, &after.live.repo), (&before.cwd, &before.live.repo));
    let several = daemon.tabs(asker("s-rec-0001"), place("Oven", "Atlas")).await.unwrap_err().to_string();
    assert!(several.contains("Atlas · app") && several.contains("Atlas · server"), "{several}");
    assert!(daemon.tabs(asker("s-rec-0001"), place("Oven", "Nowhere")).await.is_err());

    let list: Value = serde_json::from_str(&daemon.tabs(asker("s-rec-0001"), TabCall::List).await.unwrap()).unwrap();
    let row = list["agents"].as_array().unwrap().iter().find(|row| row["you"] == true).unwrap();
    assert_eq!((row["title"].as_str(), row["project"].as_str(), row["group"].as_str()), (Some("Oven"), Some("Atlas"), Some("server")));
    assert_eq!(list["agents"].as_array().unwrap().iter().filter(|row| row["you"] == true).count(), 1);

    daemon.tabs(asker("s-rec-0001"), place("Oven", "")).await.unwrap();
    let said = daemon.tabs(asker("s-rec-0001"), rename(None, " ")).await.unwrap();
    assert!(said.contains("its own title back"), "{said}");
    assert_eq!(tab(daemon, "s-rec-0001").await, None, "as it came");
}

#[tokio::test(flavor = "multi_thread")]
async fn no_agent_ends_itself_and_the_tab_alone_needs_a_window() {
    let (firebase, _database) = Fake::start(json!({})).await;
    let daemon = Daemon::for_test(firebase, "m1");
    let folder = std::env::temp_dir();
    agent(&daemon, "s-one-0001", &folder, "One").await;
    agent(&daemon, "s-two-0001", &folder, "Two").await;
    let close = |agent: Option<&str>, end| TabCall::Close { agent: agent.map(str::to_owned), end };

    for own in [None, Some("One"), Some("s-one-0001")] {
        let refused = daemon.tabs(asker("s-one-0001"), close(own, true)).await.unwrap_err();
        assert!(refused.to_string().contains("does not end itself"), "{refused}");
    }
    assert!(daemon.tabs(asker("unknown"), close(Some("One"), true)).await.is_err(), "it may be itself");
    assert!(daemon.sessions.get("s-one-0001").await.is_some());
    let refused = format!("{:#}", daemon.tabs(asker("s-one-0001"), close(None, false)).await.unwrap_err());
    assert!(refused.contains("the agent runs on") && refused.contains("no window"), "{refused}");

    // A window: it is told, and what it answers is what is said.
    let (daemon_end, client_end) = tokio::net::UnixStream::pair().unwrap();
    let serving = daemon.clone();
    let served = tokio::spawn(async move { serving.window(&mut Connection::new(daemon_end)).await });
    while daemon.windows.lock().windows.is_empty() {
        tokio::task::yield_now().await;
    }
    let (reader, mut writer) = client_end.into_split();
    let answering = daemon.clone();
    let window = tokio::spawn(async move {
        let mut lines = tokio::io::BufReader::new(reader).lines();
        let mut heard = Vec::new();
        for problem in [None, Some("it has no tab there".to_owned())] {
            let order: Value = serde_json::from_str(&lines.next_line().await.unwrap().unwrap()).unwrap();
            answering.windows.answered(order["id"].as_u64().unwrap(), problem);
            heard.push((order["reply"].clone(), order["action"].clone(), order["macId"].clone(), order["sessionId"].clone()));
        }
        heard
    });
    let done = daemon.tabs(asker("s-one-0001"), TabCall::Focus { agent: Some("Two".to_owned()) }).await.unwrap();
    assert!(done.contains("in front"), "{done}");
    let refused = format!("{:#}", daemon.tabs(asker("s-one-0001"), close(None, false)).await.unwrap_err());
    assert!(refused.contains("it has no tab there"), "{refused}");
    let heard = window.await.unwrap();
    assert_eq!(heard[0], (json!("tab"), json!("focus"), json!("m1"), json!("s-two-0001")));
    assert_eq!(heard[1], (json!("tab"), json!("close"), json!("m1"), json!("s-one-0001")));
    writer.shutdown().await.unwrap();
    drop(writer);
    let _ = tokio::time::timeout(Duration::from_secs(2), served).await.expect("it ends with its window");
    assert!(daemon.windows.lock().windows.is_empty());
}

#[tokio::test(flavor = "multi_thread")]
async fn another_computers_agent_is_listed_and_refused_when_that_computer_is_away() {
    let live = json!({ "accountId": "a", "alias": "work", "project": "Atlas", "cwd": "~/Atlas", "state": "idle", "title": "Far work", "updatedAt": 1 });
    let mac = |name: &str| json!({ "name": name, "startedAt": 1, "lastSeenAt": now_ms(), "aliases": {} });
    let (firebase, database) = Fake::start(json!({ "macs": { "m2": mac("Work-Mac") }, "live": { "m2": { "far-agent-1": live } } })).await;
    let daemon = Daemon::for_test(firebase, "m1");
    agent(&daemon, "s-one-0001", &std::env::temp_dir(), "One").await;
    let list: Value = serde_json::from_str(&daemon.tabs(asker("s-one-0001"), TabCall::List).await.unwrap()).unwrap();
    let far = list["agents"].as_array().unwrap().iter().find(|row| row["computer"] == "Work-Mac").unwrap_or_else(|| panic!("{list}"));
    assert_eq!((far["title"].as_str(), far["account"].as_str()), (Some("Far work"), Some("work")));
    // Its computer answers nothing here: the reason is said, and nothing here was renamed.
    let mut away = mac("Work-Mac");
    away["lastSeenAt"] = json!(1);
    database.set("macs/m2", away);
    assert!(daemon.tabs(asker("s-one-0001"), rename(Some("Far work"), "x")).await.is_err());
    assert_eq!(tab(&daemon, "s-one-0001").await, None);
}
