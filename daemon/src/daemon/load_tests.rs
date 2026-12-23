use super::*;
use crate::daemon::agent::tests::{Rig, hook, repo, rig, rig_set};
use crate::daemon::assistant::report::parse;
use serde_json::json;

fn limits(five_hour: i64, week: i64) -> Value {
    let later = now_ms() + 3_600_000;
    json!({
        "fiveHour": { "usedPercentage": five_hour, "resetsAt": later },
        "sevenDay": { "usedPercentage": week, "resetsAt": later },
        "updatedAt": now_ms(),
    })
}

fn free(percent: u32) -> Memory {
    memory_of(32 << 30, percent, Pressure::Normal, 0)
}

fn memory(daemon: &Daemon, percent: u32) {
    *daemon.load.memory.lock().unwrap() = Some(free(percent));
}

#[test]
fn a_tool_call_says_how_heavy_the_work_is() {
    let bash = |command: &str| estimate("Bash", &json!({ "command": command }));
    for command in [
        "./gradlew :app:test",
        "cd app && JAVA_HOME=/x timeout 600 ./gradlew assembleDebug | tail -20",
        "cargo +nightly --locked test --no-run",
        "otto queue -- sh build.sh",
        "xcodebuild -scheme App build",
        "maestro test flows/",
        "git status; cargo build",
    ] {
        assert_eq!(bash(command).points, HEAVY, "{command}");
    }
    for command in ["cargo clippy", "npm run test", "pytest -q", "go test ./..."] {
        assert_eq!(bash(command).points, NORMAL, "{command}");
    }
    for command in ["git log --oneline", "grep -rn gradlew .", "./gradlew --stop", "cargo metadata", "otto lease port", "xcodebuild -list", ""] {
        assert_eq!(bash(command).points, LIGHT, "{command}");
    }
    assert_eq!(estimate("Edit", &json!({ "file_path": "/a/Main.kt" })), Work::new(NORMAL, "coding"));
    assert_eq!(estimate("Write", &json!({ "file_path": "/a/plan.md" })), Work::new(LIGHT, "writing"));
    assert_eq!(estimate("Read", &json!({})), Work::new(LIGHT, "reading"));
}

#[test]
fn a_build_of_its_holds_heavy_whatever_its_turn_does_and_waiting_for_the_slot_holds_nothing() {
    let gradle = |queued| Build { kind: "Gradle".into(), since: 1, queued };
    let mut held = Held::default();
    for state in [LiveState::Done, LiveState::Idle, LiveState::Asks, LiveState::Working] {
        let load = held.load(state, Some(&gradle(false)), None, 10);
        assert_eq!((load.points, load.word.as_str()), (HEAVY, "heavy · Gradle build"), "{state:?}");
    }
    assert_eq!(held.load(LiveState::Done, Some(&gradle(true)), None, 10).points, 0, "queued for the slot");
    held.tool("Bash", &json!({ "command": "cargo test" }));
    let load = held.load(LiveState::Working, Some(&gradle(false)), None, 10);
    assert_eq!(load.word, "heavy · Cargo", "its turn's own heavy call stands");
}

#[test]
fn a_pending_agent_holds_only_its_build_or_what_its_report_named() {
    let pending = |state| Doing { state, silent: false, pending: true };
    let mut held = Held::default();
    held.tool("Bash", &json!({ "command": "cargo test" }));
    for state in [LiveState::Working, LiveState::Idle] {
        let load = held.load(pending(state), None, None, 10);
        assert_eq!((load.points, load.word.as_str()), (0, "pending"), "{state:?}");
    }
    let gradle = Build { kind: "Gradle".into(), since: 1, queued: false };
    assert_eq!(held.load(pending(LiveState::Idle), Some(&gradle), None, 10).points, HEAVY);
    held.turn_ended(parse("REPORT\nstate: working\nload: heavy — device tests").as_ref(), 10);
    assert_eq!(held.load(pending(LiveState::Idle), None, None, 10).word, "heavy · device tests");
}

#[test]
fn an_agent_holds_what_its_turn_its_brief_or_its_report_says_and_nothing_while_it_waits() {
    let shown = |held: &Held, state| {
        let load = held.load(state, None, None, 10);
        (load.points, load.word, load.src)
    };
    let estimated = |points, word: &str| (points, word.to_owned(), LoadSource::Estimated);
    let mut held = Held::default();
    assert_eq!(shown(&held, LiveState::Working), estimated(1, "light · thinking"));
    held.tool("Edit", &json!({ "file_path": "a.rs" }));
    held.tool("Read", &json!({}));
    assert_eq!(shown(&held, LiveState::Working), estimated(2, "normal · coding"), "coding holds for the turn");
    held.tool("Bash", &json!({ "command": "cargo test" }));
    assert_eq!(shown(&held, LiveState::Working), estimated(3, "heavy · Cargo"));
    held.tool("Read", &json!({}));
    assert_eq!(shown(&held, LiveState::Working).0, 1, "a build holds while it is the last call");
    for (state, word) in [
        (LiveState::Asks, "waiting"),
        (LiveState::Permission, "waiting"),
        (LiveState::Idle, "idle"),
        (LiveState::Done, "done"),
        (LiveState::Failed, "failed"),
        (LiveState::Stuck, "stuck"),
    ] {
        assert_eq!(shown(&held, state), estimated(0, word));
    }
    assert_eq!(held.load(Doing { state: LiveState::Stuck, silent: true, pending: false }, None, None, 10).points, 1, "silent mid-turn, its work still runs");
    let before = held.load(LiveState::Working, None, None, 10);
    assert_eq!(held.load(LiveState::Working, None, Some(&before), 99).at, 10, "the same load keeps its time");

    // It goes on by itself: what its report says, while it sits idle.
    held.turn_ended(parse("state: working\nload: heavy — Gradle tests").as_ref(), 100);
    assert_eq!(shown(&held, LiveState::Idle), (3, "heavy · Gradle tests".to_owned(), LoadSource::Reported));
    assert!(!held.expire(100 + HELD_FOR));
    assert!(held.expire(101 + HELD_FOR));
    assert_eq!(shown(&held, LiveState::Idle).0, 0);
    // A working report with no load keeps the turn's.
    held.turn_began();
    held.tool("Bash", &json!({ "command": "./gradlew test" }));
    held.turn_ended(parse("state: working").as_ref(), 100);
    assert_eq!(shown(&held, LiveState::Idle), estimated(3, "heavy · Gradle"));

    // What Otto declared is the least it holds while it works, until it reports an end.
    held.turn_began();
    held.declare(NORMAL);
    assert_eq!(shown(&held, LiveState::Working), estimated(2, "normal · its brief"));
    held.turn_ended(parse("state: done\nload: heavy").as_ref(), 100);
    assert_eq!(shown(&held, LiveState::Idle).0, 0, "a done one holds nothing");
    held.turn_began();
    assert_eq!(shown(&held, LiveState::Working).0, 1);
}

#[test]
fn the_gates_and_the_budget_hold_a_start_back() {
    let gates = Gates::default();
    let used = |five_hour, week| Used { five_hour, week };
    let look = |account, free, held, points| gate(&gates, account, Some(free), held, points);
    assert_eq!(look(used(0, 0), 50, 6, 2), None, "8 of 8");
    assert_eq!(look(used(0, 0), 50, 6, 3), Some((Wait::Budget, Some(5))));
    assert_eq!(look(used(70, 85), 25, 5, 3), None, "at a gate is not past it");
    assert_eq!(look(used(71, 0), 50, 0, 1), Some((Wait::Account, None)));
    assert_eq!(look(used(0, 96), 50, 0, 1), Some((Wait::Account, None)));
    assert_eq!(look(used(0, 86), 50, 3, 2), Some((Wait::Budget, Some(2))), "the budget is 4");
    assert_eq!(look(used(0, 86), 50, 2, 2), None);
    assert_eq!(look(used(0, 0), 24, 0, 3), Some((Wait::Memory, None)));
    assert_eq!(look(used(0, 0), 24, 0, 2), None, "only the heavy wait for memory");
    assert_eq!(gate(&Gates { budget: 2, ..gates }, used(0, 0), None, 0, 3), None, "an empty computer takes one");
    // A window past its reset is empty again.
    let old: Limits = serde_json::from_value(json!({ "fiveHour": { "usedPercentage": 99, "resetsAt": 5 }, "updatedAt": 1 })).unwrap();
    assert_eq!(Used::of(Some(&old), 10), used(0, 0));
}

fn order(rig: &Rig, task: &str, points: u32) -> Order {
    let folder = rig.directory.join("work");
    if !folder.is_dir() {
        repo(&folder);
    }
    Order {
        task_id: None,
        alias: "personal".into(),
        cwd: folder.to_string_lossy().into_owned(),
        prompt: format!("Do {task}."),
        project: task.to_owned(),
        points,
        ..Order::default()
    }
}

async fn started(daemon: &Arc<Daemon>, order: Order) -> String {
    match daemon.admit(order).await.unwrap() {
        Admitted::Started(launched) => launched.session.expect("reported"),
        Admitted::Queued(queued) => panic!("queued: {queued:?}"),
    }
}

async fn queued(daemon: &Arc<Daemon>, order: Order) -> Queued {
    match daemon.admit(order).await.unwrap() {
        Admitted::Started(_) => panic!("started"),
        Admitted::Queued(queued) => queued,
    }
}

async fn turn(rig: &Rig, id: &str, event: &str, input: Value) {
    let known = rig.daemon.sessions.get(id).await.unwrap();
    let pane = known.pane.unwrap().pane;
    hook(&rig.daemon, id, event, std::path::Path::new(&known.cwd), input, pane, None).await;
}

async fn names(daemon: &Daemon) -> Vec<(String, Option<Wait>, Option<u32>)> {
    daemon.load_node().await.queue.into_iter().map(|queued| (queued.name, queued.wait, queued.at)).collect()
}

#[tokio::test]
async fn ottos_starts_queue_in_order_past_the_budget_and_the_owners_never() {
    let Some(rig) = rig("load") else { return };
    let daemon = &rig.daemon;
    memory(daemon, 50);
    let (updates, _) = daemon.state.subscribe(Some(vec!["load".to_owned()]), None);

    let first = started(daemon, order(&rig, "one", HEAVY)).await;
    let second = started(daemon, order(&rig, "two", HEAVY)).await;
    // Not working yet, they hold their places all the same.
    assert_eq!(daemon.load_node().await.used, Some(6));
    for id in [&first, &second] {
        turn(&rig, id, "UserPromptSubmit", json!({ "prompt": "Do it." })).await;
    }
    let node = daemon.load_node().await;
    assert_eq!((node.budget, node.used), (Some(8), Some(6)));
    assert_eq!(node.holders.iter().map(|holder| holder.points).collect::<Vec<_>>(), [3, 3]);

    let third = queued(daemon, order(&rig, "three", HEAVY)).await;
    assert_eq!((third.wait, third.at, third.position), (Wait::Budget, Some(5), 1));
    // A light one fits, but the first in line takes the points before it.
    let fourth = queued(daemon, order(&rig, "four", LIGHT)).await;
    assert_eq!((fourth.wait, fourth.position), (Wait::Budget, 2));

    // The owner's runs while Otto holds its own.
    let owners = started(daemon, Order { by_owner: true, ..order(&rig, "mine", HEAVY) }).await;
    turn(&rig, &owners, "UserPromptSubmit", json!({ "prompt": "Mine." })).await;
    assert_eq!(daemon.load_node().await.used, Some(9));
    daemon.pump().await;
    assert_eq!(names(daemon).await, [("three".to_owned(), Some(Wait::Budget), Some(5)), ("four".to_owned(), Some(Wait::Budget), Some(7))]);

    // Over a restart the queue stays.
    let kept = Loads::at(daemon.load.path.clone());
    assert_eq!(kept.stored(&mut State::default()).queue.len(), 2);

    // One ends: three more points are free, for the first in line only (6 held, 3 asked, 8 allowed).
    turn(&rig, &first, "Stop", json!({ "last_assistant_message": "state: done\nverified: yes" })).await;
    daemon.pump().await;
    assert_eq!(daemon.load_node().await.queue.len(), 2, "9 − 3 + 3 is over");
    turn(&rig, &second, "SessionEnd", json!({})).await;
    daemon.pump().await;
    assert_eq!(names(daemon).await, [], "3 + 3, then 6 + 1");
    assert_eq!(daemon.load_node().await.used, Some(7));

    daemon.publish_load().await;
    assert!(daemon.state.get("load", Some("m1"), "m1").is_some());
    let change = tokio::time::timeout(Duration::from_secs(2), updates.next()).await.expect("the load streams");
    assert!(format!("{change:?}").contains("\"load\""), "{change:?}");
}

#[tokio::test]
async fn a_limit_or_the_memory_holds_ottos_start_until_it_is_back() {
    let Some(rig) = rig("gates") else { return };
    let daemon = &rig.daemon;
    memory(daemon, 20);
    daemon.publish_local("limits", None, "alias:personal", Some(limits(80, 10)));

    let held = queued(daemon, order(&rig, "one", NORMAL)).await;
    assert_eq!((held.wait, held.at), (Wait::Account, None));
    daemon.publish_local("limits", None, "alias:personal", Some(limits(10, 90)));
    let heavy = queued(daemon, order(&rig, "two", HEAVY)).await;
    assert_eq!(heavy.wait, Wait::Memory);
    // The one that waits for memory keeps no other waiting; the week's budget is 4 now.
    daemon.pump().await;
    assert_eq!(names(daemon).await, [("two".to_owned(), Some(Wait::Memory), None)]);
    assert_eq!(daemon.load_node().await.budget, Some(4));
    memory(daemon, 60);
    daemon.pump().await;
    assert_eq!(names(daemon).await, [("two".to_owned(), Some(Wait::Budget), Some(1))], "2 held, 3 asked, 4 allowed");

    // A start with nowhere to go is refused at once, not queued.
    let nowhere = Order { cwd: "/no/such/folder".into(), ..order(&rig, "three", HEAVY) };
    assert!(daemon.admit(nowhere).await.is_err());
}

#[tokio::test]
async fn a_task_otto_closes_leaves_the_queue() {
    let Some(rig) = rig("unqueue") else { return };
    memory(&rig.daemon, 50);
    rig.daemon.publish_local("limits", None, "alias:personal", Some(limits(80, 10)));
    queued(&rig.daemon, Order { task_id: Some("t9".into()), ..order(&rig, "one", NORMAL) }).await;
    queued(&rig.daemon, Order { task_id: Some("t9".into()), ..order(&rig, "one", NORMAL) }).await;
    assert_eq!(rig.daemon.load_node().await.queue.len(), 1, "asked again, it waits once");
    assert_eq!(rig.daemon.unqueue("t9").await, 1);
    assert!(rig.daemon.load_node().await.queue.is_empty());
}

#[tokio::test]
async fn each_threshold_is_told_once_per_crossing() {
    let Some(rig) = rig("thresholds") else { return };
    // A daemon of its own, Otto's.
    let mut daemon = Daemon::for_test(crate::firebase::Firebase::unreachable(), "m1");
    let inner = Arc::get_mut(&mut daemon).unwrap();
    inner.assistant.config = Some(serde_json::from_value(json!({ "alias": "personal" })).unwrap());
    inner.assistant.archive = crate::daemon::assistant::Archive::at(rig.directory.join("chat.jsonl"));
    inner.host.accounts = Some(vec![("personal".to_owned(), rig.directory.join("alias"))]);
    let set = |five_hour, week| daemon.publish_local("limits", None, "alias:personal", Some(limits(five_hour, week)));
    memory(&daemon, 50);
    set(50, 50);
    assert!(daemon.tell_thresholds().await.is_empty());
    set(75, 50);
    memory(&daemon, 20);
    let told = daemon.tell_thresholds().await;
    assert_eq!(told.len(), 2, "{told:?}");
    assert!(told[0].starts_with("personal is past 70% of its 5-hour limit (75%)"), "{told:?}");
    assert!(told[1].contains("20% of its memory free"), "{told:?}");
    set(90, 50);
    memory(&daemon, 27);
    assert!(daemon.tell_thresholds().await.is_empty(), "told, and the memory is not far enough back");
    set(10, 96);
    memory(&daemon, 31);
    assert_eq!(daemon.tell_thresholds().await.len(), 2, "the week's two gates");
    set(75, 96);
    memory(&daemon, 20);
    assert_eq!(daemon.tell_thresholds().await.len(), 2, "crossed again");
}

#[tokio::test]
async fn a_hung_worktree_add_fails_and_holds_nobody_else_up() {
    let marker = std::env::temp_dir().join(format!("otto-slow-git-{}", std::process::id()));
    let _ = std::fs::remove_dir_all(&marker);
    std::fs::create_dir_all(&marker).unwrap();
    // A git that hangs on `worktree add` and knows no branch.
    let git = marker.join("git");
    std::fs::write(&git, format!("#!/bin/sh\ncase \"$*\" in *'worktree add'*) touch '{}/hung'; sleep 600;; *) exit 1;; esac\n", marker.display()))
        .unwrap();
    std::fs::set_permissions(&git, std::os::unix::fs::PermissionsExt::from_mode(0o755)).unwrap();
    let limit = Duration::from_secs(3);
    let set = |daemon: &mut Daemon| daemon.host.git = Some((git.clone(), limit));
    let Some(rig) = rig_set("hung", crate::firebase::Firebase::unreachable(), set) else { return };
    let daemon = &rig.daemon;
    memory(daemon, 50);
    let other = started(daemon, order(&rig, "one", LIGHT)).await;

    let slow = Order { worktree: Some("feat/hung".into()), ..order(&rig, "two", HEAVY) };
    let hung = tokio::spawn({
        let daemon = daemon.clone();
        async move { daemon.admit(slow).await.map(|_| ()) }
    });
    for _ in 0..200 {
        if marker.join("hung").exists() {
            break;
        }
        tokio::time::sleep(Duration::from_millis(10)).await;
    }
    assert!(marker.join("hung").exists());

    // While it hangs: another agent reports, the load is read, and its points are held.
    tokio::time::timeout(Duration::from_secs(1), async {
        turn(&rig, &other, "UserPromptSubmit", json!({ "prompt": "Go on." })).await;
        // Counted by what it does now: the place kept since its start is let go.
        assert_eq!(daemon.load_node().await.used, Some(HEAVY + LIGHT));
        turn(&rig, &other, "Stop", json!({ "last_assistant_message": "state: done\nverified: yes" })).await;
        daemon.started_with("%none", &other).await;
        assert_eq!(daemon.load_node().await.used, Some(HEAVY));
    })
    .await
    .expect("nothing waits for the hung start");
    assert!(!hung.is_finished());
    started(daemon, order(&rig, "three", LIGHT)).await;

    let error = tokio::time::timeout(limit * 3, hung).await.expect("it fails").unwrap().unwrap_err();
    assert!(format!("{error:#}").contains("git worktree add did not finish in 3 s"), "{error:#}");
    assert_eq!(daemon.load_node().await.used, Some(LIGHT), "its points are free again");
}

#[tokio::test]
async fn a_task_runs_with_its_worker_right_after_the_start() {
    let (firebase, _fake) = crate::firebase::testing::Fake::start(json!({})).await;
    let set = |daemon: &mut Daemon| {
        let chat = std::env::temp_dir().join(format!("otto-link-chat-{}.jsonl", std::process::id()));
        daemon.assistant = crate::daemon::assistant::Assistant::for_test(chat);
    };
    let Some(rig) = rig_set("link", firebase, set) else { return };
    // No hook ever comes.
    rig.reporting.abort();
    let daemon = &rig.daemon;
    let task = daemon.create_task("Fix".into(), None, None, None).await.unwrap();
    assert_eq!(daemon.tasks.get(&task).await.unwrap().state, TaskState::Queued);

    let asked = Order { task_id: Some(task.clone()), ..order(&rig, "one", NORMAL) };
    let launching = daemon.launch_worker(asked.start()).await.unwrap();
    let kept = daemon.tasks.get(&task).await.unwrap();
    assert_eq!(kept.state, TaskState::Running);
    let (session, worker) = kept.workers.iter().next().expect("its worker");
    assert_eq!((worker.alias.as_str(), worker.state), ("personal", LiveState::Idle));
    assert_eq!(daemon.tasks.of_session(session).await.as_ref(), Some(&task));
    // The id is the one Claude Code was started with.
    let args = rig.directory.join(format!("args-{}", launching.pane().trim_start_matches('%')));
    let mut said = String::new();
    for _ in 0..100 {
        said = std::fs::read_to_string(&args).unwrap_or_default();
        if said.contains("--session-id") {
            break;
        }
        tokio::time::sleep(Duration::from_millis(50)).await;
    }
    assert!(said.contains(&format!("--session-id {session}")), "{said}");

    // Its window ends before it ever reported: the task shows that worker failed.
    daemon.launches.get(launching.pane()).await.unwrap().pane.kill().await.unwrap();
    assert!(launching.launched().await.is_err());
    assert_eq!(daemon.tasks.get(&task).await.unwrap().workers[session].state, LiveState::Failed);
}

#[tokio::test]
async fn a_queued_start_is_on_disk_as_launching_before_it_runs_and_never_runs_twice() {
    let Some(rig) = rig("once") else { return };
    let daemon = &rig.daemon;
    memory(daemon, 50);
    daemon.publish_local("limits", None, "alias:personal", Some(limits(80, 10)));
    queued(daemon, order(&rig, "one", NORMAL)).await;
    daemon.publish_local("limits", None, "alias:personal", Some(limits(10, 10)));
    daemon.pump().await;
    // Not run yet: what a daemon stopped here leaves behind.
    let disk: Stored = serde_json::from_slice(&std::fs::read(&daemon.load.path).unwrap()).unwrap();
    assert!(disk.queue.is_empty());
    assert_eq!(disk.launching.len(), 1);
    assert!(!disk.launching[0].id.is_empty());
    for _ in 0..100 {
        if daemon.load.stored(&mut *daemon.load.state.lock().await).launching.is_empty() {
            break;
        }
        tokio::time::sleep(Duration::from_millis(50)).await;
    }
    assert!(daemon.load.stored(&mut *daemon.load.state.lock().await).launching.is_empty(), "through, and forgotten");

    // The next daemon drops what was cut short.
    let path = rig.directory.join("cut.json");
    std::fs::write(&path, serde_json::to_vec(&disk).unwrap()).unwrap();
    let mut next = Daemon::for_test(crate::firebase::Firebase::unreachable(), "m1");
    Arc::get_mut(&mut next).unwrap().load = Loads::at(path.clone());
    next.drop_interrupted().await;
    next.pump().await;
    let kept: Stored = serde_json::from_slice(&std::fs::read(&path).unwrap()).unwrap();
    assert!(kept.queue.is_empty() && kept.launching.is_empty());
    assert!(next.load.state.lock().await.reserved.is_empty(), "nothing was launched");
}

#[tokio::test]
async fn a_worker_for_an_agent_in_another_repo_stands_alone_and_otto_is_told() {
    let (firebase, _fake) = crate::firebase::testing::Fake::start(json!({})).await;
    let set = |daemon: &mut Daemon| {
        let chat = std::env::temp_dir().join(format!("otto-alone-chat-{}.jsonl", std::process::id()));
        daemon.assistant = crate::daemon::assistant::Assistant::for_test(chat);
    };
    let Some(rig) = rig_set("alone", firebase, set) else { return };
    let daemon = &rig.daemon;
    let (atlas, console) = (rig.directory.join("Atlas"), rig.directory.join("console"));
    repo(&atlas);
    repo(&console);
    // The agent that asks, in Atlas.
    let about = crate::daemon::About { folder: Some(atlas.to_string_lossy().into_owned()), ..Default::default() };
    let asking = crate::daemon::ask::Session { id: "atlas".into(), account_id: "a".into(), alias: "personal".into(), project: "Atlas".into(), about };
    daemon.track("SessionStart", &asking, &json!({ "cwd": atlas }), None).await;
    let task = daemon.create_task("Fix the console".into(), None, None, None).await.unwrap();
    let start = |cwd: &std::path::Path, worktree: Option<&str>| {
        json!({ "taskId": task, "cwd": cwd, "prompt": "Fix it.", "alias": "personal", "parent": "atlas", "worktree": worktree })
    };
    // What the worker's environment names as its parent.
    let parent = |answer: &Value| {
        let pane = answer["pane"].as_str().expect("its pane").trim_start_matches('%').to_owned();
        std::fs::read_to_string(rig.directory.join(format!("parent-{pane}"))).unwrap_or_default()
    };

    let alone = daemon.tool("worker_start", &start(&console, None)).await.unwrap();
    assert_eq!(alone["state"], "started", "{alone}");
    assert!(alone["parent"].as_str().is_some_and(|note| note.contains("another repo") && note.contains("atlas")), "{alone}");
    assert_eq!(parent(&alone), "");
    // In Atlas, on a worktree of its own, it is the asking agent's.
    let child = daemon.tool("worker_start", &start(&atlas, Some("fix/x"))).await.unwrap();
    assert_eq!((child["state"].as_str(), child.get("parent")), (Some("started"), None), "{child}");
    assert_eq!(parent(&child), "atlas");
    // An order an older daemon queued with that parent starts alone too.
    let queued = Order { parent: Some("atlas".into()), cwd: console.to_string_lossy().into_owned(), ..order(&rig, "old", NORMAL) };
    let launching = daemon.launch_worker(queued.start()).await.unwrap();
    let pane = json!({ "pane": launching.pane() });
    launching.launched().await.unwrap();
    assert_eq!(parent(&pane), "");
}

#[test]
fn the_processors_alone_are_written_once_they_moved_enough() {
    let at = |cpu: Option<u32>| Load { budget: Some(8), cpu, updated_at: Some(1), ..Default::default() };
    assert!(same(&at(Some(20)), &at(Some(29))));
    assert!(!same(&at(Some(20)), &at(Some(30))));
    assert!(!same(&at(None), &at(Some(5))));
}
