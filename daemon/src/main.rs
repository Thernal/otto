//! `otto` — the Mac side of Otto. One binary, three roles around a single daemon that is the only
//! Firebase client on the Mac; the hook, the MCP server and the commands below reach it over a local Unix socket.

mod accounts;
mod apk;
mod cache;
mod chat;
mod client;
mod cmux;
mod daemon;
mod firebase;
mod health;
mod here;
mod install;
mod log;
mod names;
mod mcp;
mod otto;
mod paths;
mod project;
mod protocol;
mod signing;
mod skills;
mod socket;
mod statusline;
mod tmux;
mod update;
mod worktree;

use clap::{Parser, Subcommand};
use std::process::ExitCode;

#[derive(Parser)]
#[command(name = "otto", version = env!("OTTO_LONG_VERSION"), about)]
struct Cli {
    #[command(subcommand)]
    command: Command,
}

#[derive(Subcommand)]
enum Command {
    /// Runs under launchd: the Firebase connection, commands from the phone, the local socket.
    Daemon,
    /// Called by Claude Code's hooks: reads the hook's JSON on stdin, prints the hook's reply.
    Hook {
        /// The hook event, as Claude Code names it (PermissionRequest, Stop, StopFailure, Notification, …).
        event: String,
    },
    /// Claude Code's status line: reads its JSON on stdin, prints the model, the context and the limits.
    Statusline,
    /// An MCP server on stdio, registered in every Claude Code alias: a session's notes to the phone. With
    /// `--assistant`, Otto's own tools, which only its session registers.
    Mcp {
        #[arg(long)]
        assistant: bool,
    },
    /// The chat with Otto at the terminal: Otto's own window, where Otto runs in one (`assistant.json` `"mode": "tui"`),
    /// else — or with `--classic` — the chat drawn here. In a cmux terminal it also sets Otto's sidebar and right menu
    /// up again and keeps a tab for each agent.
    Chat {
        #[arg(long)]
        classic: bool,
    },
    /// Otto in cmux, run in a cmux terminal: sets the whole layout up — Otto's sidebar (projects, then the selected
    /// project's parts), the right menu (the Dock with Otto's Load screen) and the main chat, pinned on top. `panel` is
    /// the Dock's Load screen; `worktrees` its second tab, the worktrees open and what can be cleaned; `bridge` keeps
    /// the agents' tabs in this terminal; `attach` is what an agent's tab runs.
    Dashboard {
        /// `setup` (the default), `panel`, `worktrees`, `bridge` or `attach`.
        action: Option<String>,
        /// With `attach`: the agent's tmux server's socket.
        #[arg(long)]
        socket: Option<String>,
        /// With `attach`: the agent's tmux pane, `%12`.
        #[arg(long)]
        pane: Option<String>,
    },
    /// Sends the owner's words to Otto from this Mac, with files (`--attach`; an APK goes through App
    /// Distribution); a report comes back to `otto inbox` and the session this ran in.
    Send {
        text: String,
        #[arg(long)]
        attach: Vec<std::path::PathBuf>,
        /// The task's thread it belongs to (a task's id starts with `-`).
        #[arg(long, allow_hyphen_values = true)]
        task: Option<String>,
    },
    /// Hands the owner a file — a report, a proposal, a spec — to read on the phone: a card in Otto's chat (the
    /// task's thread with `--task`, else this session's task), kept in `~/.cache/otto-work/outgoing/` on this Mac. Up to
    /// 20 MB; secrets (.env, keys, tokens) are refused.
    Attach {
        path: std::path::PathBuf,
        /// The task whose thread shows it; default `OTTO_TASK`, else the main chat.
        #[arg(long, allow_hyphen_values = true)]
        task: Option<String>,
        /// One line on what it is, under the file's name on the card.
        #[arg(long)]
        title: Option<String>,
    },
    /// Otto's cache of files on this Mac — what the phone dropped in (`attachments/`) and what was handed to the
    /// owner (`outgoing/`): `otto cache` shows it, `otto cache clean` deletes it.
    Cache {
        /// `show` (the default) or `clean`.
        #[arg(default_value = "show")]
        action: String,
        /// With `clean`: only the days older than this many.
        #[arg(long, value_name = "DAYS")]
        older_than: Option<u32>,
        /// With `clean`: prints what would go and deletes nothing.
        #[arg(long)]
        dry_run: bool,
    },
    /// What runs in this folder, and your own hand on it: `close` closes its Claude sessions (archived first);
    /// `clean` removes the worktree once nothing is uncommitted (the folders `daemon.json` →
    /// `worktrees.link` names kept in ~/.cache/otto-worktree-misc, its branch deleted only when merged), or in a checkout deletes the build output git ignores; `setup` gives a
    /// worktree the checkout's local skills, rules, settings and ignored files, and links to those folders; `title` / `subtitle` name its tab in cmux (no text:
    /// Otto's names again).
    Here {
        /// `show` (the default), `close`, `clean`, `setup`, `title` or `subtitle`.
        action: Option<String>,
        /// The title or subtitle.
        text: Vec<String>,
        /// Does not ask first.
        #[arg(long)]
        yes: bool,
    },
    /// Every Claude session on this Mac and every other tmux pane (the shells a Claude left behind too), numbered;
    /// `close <n>` closes one: a Claude session archived and its pane ended, a tmux pane ended.
    Sessions {
        /// `list` (the default) or `close`.
        action: Option<String>,
        /// With `close`: the number `otto sessions` gives, or a session id.
        target: Option<String>,
        /// Does not ask first.
        #[arg(long)]
        yes: bool,
    },
    /// Otto's reports to this Mac.
    Inbox {
        #[arg(long)]
        all: bool,
    },
    /// Runs a session command the phone can send (`continue`, `send`, `interrupt`, `peek`, …): `otto command continue
    /// --arg sessionId=<id>`.
    #[command(name = "command")]
    Run {
        name: String,
        /// `key=value`, once per argument.
        #[arg(long = "arg")]
        args: Vec<String>,
    },
    /// Otto on this Mac: `enable`, `disable`, `status`, `renew`, `interrupt`, `restart`; `mode tui|stream` switches
    /// how Otto runs (its window or headless) and restarts the daemon.
    Assistant {
        action: String,
        /// With `mode`: `tui` or `stream`.
        value: Option<String>,
        #[arg(long, default_value = "personal")]
        alias: String,
        #[arg(long, default_value = "sonnet")]
        model: String,
        /// With `enable`: Otto's effort — low, medium, high, xhigh, max.
        #[arg(long, default_value = "medium")]
        effort: String,
        #[arg(long, default_value = "~/Vault")]
        cwd: String,
        /// With `enable`: `ask` — what changes things waits for the owner — or `bypass`, everything runs.
        #[arg(long, value_enum, default_value = "ask")]
        permissions: daemon::assistant::Permissions,
        /// With `enable`: `stream` — headless, the chat drawn by `otto chat` — or `tui`, Otto's own window.
        #[arg(long, value_enum, default_value = "stream")]
        mode: daemon::assistant::Mode,
        /// With `enable`: a local Otto, this Mac's alone — its chat never leaves the Mac, the phone gets its state and
        /// status pushes only, and `otto send` still reaches the home Otto.
        #[arg(long)]
        local: bool,
    },
    /// Leases a shared thing — `android`, `ios` (a device: prints its serial or udid), `port`, `build` — so
    /// workers do not each boot their own; freed by `otto release`, or when its holder ends.
    Lease {
        kind: String,
        #[arg(long)]
        holder: Option<String>,
        /// Tries again until one is free.
        #[arg(long)]
        wait: bool,
    },
    /// Gives a lease back.
    Release { id: String },
    /// What is leased, to whom.
    Leases,
    /// Says how this Claude Code session stands, for its agent to run at each change: `idle`, `in-progress`, `waiting`
    /// (for the owner), `pending` (on something long that is not the owner) or `done`.
    Status {
        status: String,
        /// What it waits on, or asks: "the CI run", "which branch".
        #[arg(long)]
        about: Option<String>,
    },
    /// Runs a heavy command (a full build) once the build slot is free.
    Queue {
        #[arg(trailing_var_arg = true, required = true)]
        command: Vec<String>,
    },
    /// The secret broker: `unlock`, `lock`, `list`, `run <name>… -- <command>` — the values reach the command's
    /// environment only, after the owner allows it on the phone.
    Secret {
        action: String,
        names: Vec<String>,
        #[arg(last = true)]
        command: Vec<String>,
    },
    /// APKs from App Distribution: `install <release>` onto a leased emulator (or `--serial`).
    Apk {
        action: String,
        release: String,
        #[arg(long)]
        serial: Option<String>,
    },
    /// Writes and starts the daemon's LaunchAgent and adds otto's hooks to every alias's settings.
    Install {
        /// Prints what would change and changes nothing.
        #[arg(long)]
        dry_run: bool,
        /// Writes the LaunchAgent without starting it.
        #[arg(long)]
        no_start: bool,
    },
    /// Lists what the repo's `main` has past this build and, once you say yes, brings the clone forward, builds and
    /// installs it.
    Update {
        /// Does not ask.
        #[arg(long)]
        yes: bool,
    },
    /// Removes what `install` added: the LaunchAgent and otto's hooks.
    Uninstall {
        #[arg(long)]
        dry_run: bool,
    },
    /// Pairs a phone: shows a QR to scan in the app, valid for 5 minutes.
    Pair {
        /// Lets a different Google account pair, replacing the owner and removing their devices.
        #[arg(long)]
        new_owner: bool,
    },
    /// This computer's name: shows it, or with a new one renames it (the phone and the desktop app follow).
    Name {
        /// The new name; 1–40 characters.
        name: Vec<String>,
    },
    /// Lets this computer ask another person's for work, with the link its owner sent: shows the number to compare, then
    /// waits until they let you in.
    Join {
        link: String,
        /// Your name, as their phone shows it; this computer's when left out.
        #[arg(long, default_value = "")]
        name: String,
    },
    /// The computers of other people that take requests from this one.
    Hosts {
        /// Forgets one, by its name.
        #[arg(long, value_name = "COMPUTER")]
        forget: Option<String>,
    },
    /// Asks another person's computer for work, and waits for its answer. Its owner sees the command, the words and the
    /// values, and may allow the command for good; the values may differ each time.
    Ask {
        /// A short name for the work, the same each time: `build-shopfront`.
        #[arg(required_unless_present = "wait")]
        command: Option<String>,
        /// What the agent there is to do. The same words each time: others ask the owner again.
        #[arg(required_unless_present = "wait")]
        words: Option<String>,
        /// A value, `name=value`; may be given many times.
        #[arg(long = "param", value_name = "NAME=VALUE")]
        params: Vec<String>,
        /// The computer, when more than one takes requests.
        #[arg(long, default_value = "")]
        on: String,
        /// Prints the request's id and does not wait.
        #[arg(long)]
        no_wait: bool,
        /// Waits for the answer of a request sent before.
        #[arg(long, value_name = "ID", conflicts_with_all = ["command", "words", "params", "on", "no_wait"])]
        wait: Option<String>,
    },
    /// Lists the paired devices.
    Devices,
    /// Removes a paired device.
    Unpair { device_id: String },
    /// The owner's other computers and whether this one does what they relay to it; with the kid another prints
    /// (`otto seal show` there), trusts it.
    Trust { kid: Option<String> },
    /// This Mac's keys, which sign its relays and which the phone pins when it pairs here: `show` prints their key id
    /// (kid) and public halves; `rotate` makes new ones, after which every phone must pair here again.
    Seal {
        action: String,
        /// With `rotate`: does not ask first.
        #[arg(long)]
        yes: bool,
    },
    /// The identity `otto install` signs otto with, so the Keychain and macOS privacy keep trusting it across
    /// updates: `use ["<name>"|local]` chooses an Apple-issued one (Apple Development, free from an Apple ID in Xcode),
    /// signed with by its team, and lists them with no name; `keys` lets this otto have this Mac's keys, once, with the
    /// Keychain's dialog; `setup` makes the local, self-signed one instead (it asks for the login keychain's
    /// password); `status` tells how otto is signed; `sign [binary]` signs it as `install` does.
    Signing {
        action: String,
        /// The binary (`setup`, `sign`, `status`; this otto when none), or the identity's name (`use`).
        target: Option<String>,
    },
    /// Lists the Macs whose daemon reaches the phone; `--remove` forgets one that is gone.
    Macs {
        #[arg(long, value_name = "MAC_ID")]
        remove: Option<String>,
    },
    /// Checks the daemon, its Firebase token and listeners (from `health.json`), the hooks, tmux and adb: each ok
    /// or fail; exits 1 when one fails.
    Doctor,
    /// Sends a notification to every paired device.
    Notify {
        text: String,
        #[arg(long, default_value = "Otto")]
        title: String,
    },
}

#[tokio::main]
async fn main() -> ExitCode {
    let result = match Cli::parse().command {
        // A hook always exits 0: one that prints nothing lets Claude Code go on as if there were no hook.
        Command::Hook { event } => {
            client::hook(event).await;
            return ExitCode::SUCCESS;
        }
        // Like a hook, it always exits 0 and never fails the session's footer.
        Command::Statusline => {
            statusline::run().await;
            return ExitCode::SUCCESS;
        }
        Command::Daemon => daemon::run().await,
        Command::Pair { new_owner } => client::pair(new_owner).await,
        Command::Name { name } => client::name(name.join(" ")).await,
        Command::Join { link, name } => client::join(link, name).await,
        Command::Hosts { forget } => client::hosts(forget).await,
        Command::Ask { wait: Some(id), .. } => client::wait_answer(id).await,
        Command::Ask { command, words, params, on, no_wait, wait: None } => {
            client::ask(command.unwrap_or_default(), words.unwrap_or_default(), params, on, no_wait).await
        }
        Command::Devices => client::devices().await,
        Command::Unpair { device_id } => client::unpair(device_id).await,
        Command::Macs { remove } => client::macs(remove).await,
        Command::Seal { action, yes } => client::seal(action, yes).await,
        Command::Trust { kid } => client::trust(kid.unwrap_or_default()).await,
        Command::Signing { action, target } => signing::run(&action, target),
        Command::Notify { text, title } => client::notify(title, text).await,
        Command::Doctor => client::doctor().await,
        Command::Install { dry_run, no_start } => install::install(dry_run, no_start),
        Command::Update { yes } => update::update(yes).await,
        Command::Uninstall { dry_run } => install::uninstall(dry_run),
        Command::Mcp { assistant: false } => mcp::run().await,
        Command::Mcp { assistant: true } => mcp::run_assistant().await,
        Command::Chat { classic } => {
            cmux::chat_starts();
            match if classic { Ok(false) } else { chat::window::attach().await } {
                Ok(true) => Ok(()),
                Ok(false) => chat::run().await,
                Err(error) => Err(error),
            }
        }
        Command::Dashboard { action, socket, pane } => cmux::dashboard(action, socket, pane).await,
        Command::Send { text, attach, task } => otto::send(text, attach, task).await,
        Command::Inbox { all } => otto::inbox(all),
        Command::Here { action, text, yes } => here::here(action, text, yes).await,
        Command::Sessions { action, target, yes } => here::sessions(action, target, yes).await,
        Command::Attach { path, task, title } => otto::attach(path, task, title).await,
        Command::Cache { action, older_than, dry_run } => cache::run(&action, older_than, dry_run),
        Command::Run { name, args } => otto::command(name, args).await,
        Command::Assistant { action, value, alias, model, effort, cwd, permissions, mode, local } => {
            otto::assistant(action, value, alias, model, effort, cwd, permissions, mode, local).await
        }
        Command::Lease { kind, holder, wait } => otto::lease(kind, holder, wait).await,
        Command::Release { id } => otto::release(id).await,
        Command::Leases => otto::leases().await,
        Command::Status { status, about } => otto::status(&status, about).await,
        Command::Queue { command } => match otto::queue(command).await {
            Ok(code) => return code,
            Err(error) => Err(error),
        },
        Command::Secret { action, names, command } => match otto::secret(action, names, command).await {
            Ok(code) => return code,
            Err(error) => Err(error),
        },
        Command::Apk { action, release, serial } => match action.as_str() {
            "install" => apk::install(release, serial).await,
            action => Err(anyhow::anyhow!("no action {action}: install")),
        },
    };
    match result {
        Ok(()) => ExitCode::SUCCESS,
        Err(error) => {
            eprintln!("otto: {error:#}");
            ExitCode::FAILURE
        }
    }
}
