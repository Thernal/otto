# The daemon

The computer's side of Otto, the owner's personal assistant: one Claude Code session always running on the home Mac
that answers anything and starts and manages Claude workers in the projects — and every Claude Code session on the
phone, over Firebase, with nothing exposed on the Mac. The apps are in `../app`; the protocol between them is in
`../docs/protocol`.

One binary, `otto`:

| Command | Role |
|---|---|
| `otto daemon` | Under launchd. The only Firebase client on the Mac (Realtime Database, FCM); runs the phone's commands in tmux; text to speech and whisper; sweeps undelivered messages. Listens on a local Unix socket. |
| `otto hook <event>` | What Claude Code's hooks call, in every alias. A client of the daemon: the hook's JSON in on stdin, the hook's reply out. `PermissionRequest` waits up to 10 minutes for the phone's Allow / Deny while the terminal shows the same prompt; whichever answers first decides. Claude's own question (`AskUserQuestion`) comes through it too and waits up to 30 minutes for the phone's answers, which fill the terminal's form. `Stop`, while nobody is at the Mac (no input for a minute), sends the last message and waits up to 30 minutes for the phone's reply, which is typed at the session's prompt in tmux (or its window in Claude Code's background) while the hook still waits, so the session has it as the owner's own message — Claude Code marks what a hook hands back as not the user's, and a session takes no approval from it; only a session with no such window, or with a menu open in it, gets the reply as the hook's `reason`; typing at the terminal, Esc or using the Mac lets it stop. Never waits under `claude -p`. `StopFailure` answers at once and counts only for a turn Claude did not finish — one reported while the session sits stopped, its last answer given, is left alone; an `overloaded`, `server_error` or `unknown` error is retried by typing `continue` into the session's tmux pane (after 30 s, 2 min, 5 min), the rest go to the phone, with a Retry for a session in tmux — for a rate limit, Wait (until the reset) or another alias. `SessionStart`, `UserPromptSubmit`, `PreToolUse` and `SessionEnd` only say what the session does (`/live`). |
| `otto statusline` | Claude Code's status line in every alias: model · context · 5h · 7d. Hands the model, the context and the account's limits to the daemon (`/live`, `/limits`). The hooks and the status line also say where the session works — its repo by the vault's project hubs (`root:`, `repos:`), its git branch and worktree — and who started it (`OTTO_TASK`, `OTTO_ORIGIN`, `OTTO_PARENT`); each minute the daemon adds the Claude Code sessions in tmux that no hook announced, each with its transcript found by its id in its account's `projects`. A tmux socket deleted under its running server (`/tmp/tmux-<uid>` vanished on 2026-11-27) is made again by the daemon (`SIGUSR1` to the server), and until it is, the panes behind it are not taken for gone. |
| `otto mcp` | An MCP server on stdio, registered in every alias: `notify` sends the phone a note from the session that calls it, `attach_file` hands the owner a file as `otto attach` does, `tab_list`, `tab_rename`, `tab_focus` and `tab_close` see and arrange the tabs agents are shown in (`docs/protocol` → Tabs) (`speak` comes with voice). Questions need no tool: Claude's `AskUserQuestion` reaches the phone through `PermissionRequest`. A client of the daemon. |
| `otto install [--dry-run]` | Writes and starts the daemon's LaunchAgent (`io.thernal.otto.daemon`, log `~/Library/Logs/otto/daemon.log`) and adds otto's hooks, status line and permission for its MCP tools (`mcp__otto`) to every account's `settings.json` — other keys and hooks untouched, a status line of your own kept, the first original kept as `settings.json.otto-backup` — and registers `otto mcp` in every alias with `claude mcp add-json --scope user`; Otto's skills in every alias come forward with the binary, through skill-manager (Otto's skills, below). First it signs the installed `otto` with this Mac's local code-signing identity (`otto signing`), so the Keychain and macOS privacy keep trusting every build; without one it warns and leaves `otto` signed ad hoc. Run again after every update; `otto uninstall` takes it all out. |
| `otto signing use ["<name>"\|local]\|keys\|setup\|status\|sign [binary]` | The identity `otto install` signs `otto` with, so every build has one designated requirement instead of `cargo install`'s ad-hoc one, new each build: the Keychain gives this Mac's keys to the next build with no dialog, and macOS's Desktop and Documents grants keep matching it. `use "<name>"` chooses an Apple-issued identity — Apple Development, free from an Apple ID in Xcode — kept in `~/.config/otto/signing.json` with its team, and signs this `otto` with `identifier "io.thernal.otto" and anchor apple generic and … certificate leaf[subject.OU] = <team>`: the Keychain files the keys under the team, so a rebuild, and a build signed after the certificate is renewed, reads them. `use` alone lists the identities; `use local` goes back to the local one. `keys` reads this Mac's keys once with the Keychain's dialog allowed: Always Allow there lets every `otto` signed so have them. `setup` makes «Otto local code signing» instead, a self-signed certificate and its key in the login keychain (it asks for the login keychain's password, typed to `security`, never to otto) — but the Keychain files keys a self-signed build made under that build's code hash, so a rebuild is refused them. `status` shows how `otto` is signed; `sign` signs it as `install` does. |
| `otto seal show\|rotate [--yes]` | This Mac's keys (`docs/protocol` → A Mac's keys): a seal and a sign P-256 key pair, made by the daemon at its first start, their private halves in the login Keychain (`io.thernal.otto.keys`, account the Mac's id; never a file), their public halves and `kid` in `/macs` and every pairing. They sign every relay this Mac sends to your other computers. `show` prints the `kid` and the public keys, or why the daemon has none — the Keychain refuses keys to an `otto` not signed like the one that made them, and the daemon then runs without them rather than make new ones over the old; `rotate` makes new ones, after which every phone must pair here again. |
| `otto pair [--new-owner]` | Shows a QR the app scans to pair a phone (the desktop app opens the same pairing over the socket's op `pair`, answered as JSON `{ code, kid?, url, expiresAt }`, and draws the QR itself); the first phone's Google account becomes the owner. The QR carries this Mac's `kid`, so the phone pins its keys from what this screen shows; a phone paired already pairs again to pin them. |
| `otto update [--yes]` | Lists the commits the clone's `main` has past this build and, once you say yes, brings the clone forward, builds and installs it (Update, below). It refuses a clone on another branch or with changes not committed. |
| `otto join <link> [--name …]`, `otto hosts [--forget <computer>]` | Lets this computer ask another person's for work, with the link their phone made (`docs/protocol` → People): prints the number to compare and waits until they let you in. `hosts` lists those computers. What signs in there is in `~/.config/otto/hosts.json` (0600). |
| `otto ask <command> <words> [--param name=value]… [--on <computer>] [--no-wait]`, `otto ask --wait <id>` | Asks that computer for work and waits for the answer; a file that came with it is under `~/.cache/otto-work/incoming/<date>/`. The same command and words may be allowed for good there; the values may differ. Agents have it as `ask_computer` and `computer_answer` in `otto mcp`. |
| `otto devices`, `otto unpair <id>` | The paired devices. |
| `otto trust [<kid>]` | The other computers, and whether this one does what they relay to it; with the kid another shows (`otto seal show` there), trusts it. |
| `otto macs [--remove <id>]` | The computers whose daemon reaches the phone (`/macs`), this one marked; `--remove` forgets a computer that is gone, deleting everything the database holds of it — never this one, whose daemon would register it again, and never one seen in the last 11 minutes. |
| `otto name [new name]` | This computer's own name: shows it, or renames it (1–40 characters, no control characters) — `~/.config/otto/device.json` `{ name, named }` and `/macs/{macId}` at once, `named: chosen`. A first start makes a default of two words ("Quiet Heron") that no other device of the owner has. The phone's name is renamed from the desktop app or any phone; `otto run deviceRename name=… [deviceId=…]` does it from a terminal too. |
| `otto assistant enable [--alias personal] [--model sonnet] [--effort medium] [--cwd ~/Vault] [--permissions ask\|bypass] [--mode stream\|tui] [--local]` | Makes this Mac Otto's (`~/.config/otto/assistant.json`) and restarts the daemon, which runs Otto's session — in a tmux window through `otto assistant host`, in a tmux session of its own (`otto-assistant`), so it reaches the vault in `~/Documents`; with no tmux server running (after a reboot), the daemon starts one. A host left by an earlier daemon is ended before a new one opens: each held a session of Otto's of its own. `status`, `renew` (handoff, then a new session), `interrupt`, `restart`, `disable`; `mode tui\|stream` switches how Otto runs and restarts the daemon. `stream`, the default: a headless `claude -p` whose input and output the daemon carries, the chat drawn by `otto chat`. `tui`: Otto is an interactive Claude Code session in that window, its real window (`src/daemon/assistant/window.rs`). The host runs Claude Code on the window's terminal and survives a daemon restart, which then adopts it — Otto goes on. The daemon types its messages into the prompt box, one at a time and only while the box is idle and empty, each with a mark (`#t12`) in its first line that the `UserPromptSubmit` hook gives back, so a turn is matched to its message; a draft left in the box waits 2 minutes, then is taken out and typed back after the message; one never taken up is typed again once, then the owner is told. Otto's hooks come to the daemon instead of being dropped: its session id, its tool calls, its permissions (the policy, else the phone while the window shows its own dialog — the first answer decides), its turn's end (every answer, read from its transcript since the turn's prompt, delivered as under `stream`) and its failures; its status line gives its context. Words the owner types straight into the window are their message from `terminal`, shown on the phone and framed for Otto by the hook's context. Renewal and resume are as under `stream`: the host ends Claude Code and starts the next session in the same window. With `--permissions bypass` its tool calls run without asking (`bypassPermissions`); `ask`, the default, lets the policy (`src/daemon/assistant/policy.rs`) allow what only reads and Otto's own work and sends the rest to the owner. In the shell that is a list of looking commands without their writing or running options; `otto` only to show something (`--version`, `--help`, `doctor`, `macs`, `devices`, `leases`, `name`, `inbox [--all]`, `cache [show]`, `assistant status`, `signing status`, `seal show`, `action status <id>` — `queue`, `secret` and any `--` line are asked); a few git commands on the vault's root; and the `.sh` scripts under its `.claude/` and `.agents/`. Writes in the vault pass except to `.git`, `.claude`, `.obsidian`, `.mcp.json`, `home-skills`, `_repo` and `.sh` files. Secrets wait for the phone either way. With `--local` it is a local Otto, this Mac's alone, beside the home one (below, A local Otto). |
| `otto chat [--classic]` | Where Otto runs in its window (`otto assistant mode tui`): Otto's own window, attached through a tmux session of this terminal's own grouped with Otto's (`otto-chat-<pid>`), which goes when the terminal detaches (`Ctrl-b d`) or closes, Otto running on; inside tmux, the client switches to Otto's session. Else, and with `--classic` (kept one release): the chat with Otto at the terminal, drawn as Claude Code draws its own: the messages go into the scrollback with their markdown rendered (lists, code, tables, quotes, links), Otto's tool calls under them; below, redrawn in place, what Otto does now (its words as it writes them, a spinner with the time, Esc interrupts), a permission it waits on (y / n here, or the phone), the input box (multi-line with `\` Enter, Alt-Enter or Ctrl-J; Up for the lines sent before, kept in `~/.config/otto/chat-history.json`) and a status line (model, context, the account's limits). `/help`, `/status`, `/tasks`, `/interrupt`, `/renew`, `/restart`, `/clear`, `/exit`; Tab completes a command. Connects again when the daemon restarts; into a pipe, plain lines. In a cmux terminal it also sets Otto's sidebar and right menu up again and keeps the agents' tabs, as `otto dashboard` does (below). |
| `otto dashboard` | Otto in cmux, the home Mac's terminal — run in a cmux terminal, since cmux takes commands only from its own (its socket's `cmuxOnly` mode; the daemon, under launchd, cannot drive it). Typed in tmux shown in a cmux tab, it works too: a tmux pane is the tmux server's and cmux refuses it, so the tab's tmux client runs `otto dashboard` in its place (`detach-client -E`, `src/cmux/relay.rs`), the pane prints its lines, and the client attaches again. Sets the whole layout up: the left sidebar, Otto's (`src/cmux/otto.swift`, written to `~/.config/cmux/sidebars/otto.swift` and selected) — the pinned chat and a row per project, then, past a line halfway between the two columns, the selected project's parts with their state, agent, folder and branch; the right menu, the Dock, whose `~/.config/cmux/dock.json` gets Otto's control (`otto dashboard panel`, the Load screen: each computer's load, memory and storage, how many agents work there, the builds running there (an agent's or not, counted in its load) and the starts queued — an offline one's rows empty and dim, so the screen keeps its shape — each account's limits and the day's share of its week, the one used last first, an alias in `dashboard.hiddenAccounts` of `daemon.json` left out, a line between each two computers and each two accounts; then the agents still open whose tab was closed by hand, and how many tmux panes run no Claude — `otto sessions` lists them; beside it, a second tab the Load screen opens in its Dock once, `otto dashboard worktrees`: each linked worktree of the hubs' repos with its state — can go (merged, or its branch kept with the commits the checkout lacks), uncommitted files, an agent at work in it, locked, or its folder gone — its branch, last commit and size, then each checkout's build output, the next build's to make again; ↑ ↓ choose, `c` cleans the row as `otto here clean` does in its folder (it says what goes and asks), `r` reads all again; every Dock's tab shares one reading, `~/.config/otto/cmux/worktrees.json`, git read each minute and the sizes each ten) — the file's other controls kept, a copy kept once a day — so every new Dock, an agent's tab's included, starts with it; and the main chat, a workspace `Otto` running `otto chat` — Otto's own window under `tui` — pinned on top (the running chat's, when one runs). While an `otto chat` or a Load screen runs in cmux, one of them keeps a tab for each agent of this Mac in tmux, wherever it was started: titled `Project/part` (the hub and the repo's label), opened in its folder, attached to its tmux window alone (`otto dashboard attach`, a session `cmux-otto-<pane>` linking only that window, gone with the tab or the window), named by the owner where they named its folder (`otto here title|subtitle`, `~/.config/otto/cmux/names.json`), coloured by its state — blue working, purple building (a build it started runs — Gradle, Cargo, Xcode…, read from the processes — so a turn that ended while its build goes on is not finished), orange needs you (also a cmux notification, no banner), green finished, red failed, grey idle — and the agent's name in its description; a tab whose state changes moves to the top, so the sidebar lists what changed last first; a tab closed by hand opens again when its state next changes; an agent that ends takes its tab with it (once it has been gone 15 s: a daemon that has just restarted names no agent for a moment). An agent has one tab: what cmux itself holds decides — a tab is closed only once its workspace is gone from cmux, a workspace showing an agent that no tab holds is taken back, a second one closed (only the agent's terminal when the workspace holds the owner's own too) — and a tab runs `attach` with `exec`, so it closes by itself, leaving no bare shell, when its tmux session goes. The sidebar's second column shows each part's state and agent, and its folder from `Projects` on with its branch. The chat's tab is coloured by Otto's own state. `otto dashboard bridge` keeps the tabs in the terminal it runs in. What they do goes to `~/.config/otto/cmux/cmux.log`. |
| `otto send <text> [--attach file]… [--task id]` | The owner's words to Otto from this Mac — the work Mac's way in, through `/relay`; a text file up to 64 KB goes inline, an APK through App Distribution, distributed to the `developers` tester group so App Tester shows it (when that fails, a warning; the release still goes). Otto's report comes back to `otto inbox` and into the session it was sent from. |
| `otto inbox [--all]` | Otto's reports to this Mac. |
| `otto here [close \| clean \| setup \| title [text] \| subtitle [text]] [--yes]` | The owner's own hand on the folder their terminal is in, without asking Otto (`src/here.rs`). Alone: its repo, its branch or that it is a worktree and of which checkout, how much is uncommitted, the Claude sessions working there and their tabs. `close` closes those sessions as `agentClose` does (archived, then their pane ended). `clean`, in a worktree, removes it once no Claude works there and nothing is uncommitted: a folder `worktrees.link` names (below) goes to `~/.cache/otto-worktree-misc/<date>/<repo>-<worktree>/`, by its path in the repo — one that is a link to the checkout's own loses only the link — its branch is deleted only when the checkout's branch has all of it, else it stays; a worktree on no branch with commits the checkout lacks stays, until they are on a branch; in a checkout, it deletes the build output git ignores (`build`, `.gradle`, `target`, `node_modules`, `Pods`, `.build`, each beside the file that makes it one). Both say what goes and ask first (`--yes` does not). `setup` gives a worktree made before the checkout's local setup (below). `title` and `subtitle` name the tabs of the agents working in the folder — a title with no `/` is the part, so the tab stays in its project's row; a subtitle takes the agent's name's place — and with no text give Otto's back; in a cmux terminal of the owner's own (not tmux), its workspace is renamed at once. |
| `otto sessions [close <n \| session id>] [--yes]` | Every Claude session the daemon knows on this Mac, the latest first, with its folder and its tab (open, closed, none, not in tmux); then every tmux pane that runs none — the owner's shells, and those a Claude left behind — of the default tmux server and the agents' (Otto's own `otto-…` and the tabs' `cmux-otto-…` views left out). Numbered: `close <n>` archives and ends a Claude session (`agentClose`), or ends a tmux pane, after asking. |
| `otto attach <path> [--task id] [--title …]` | Hands the owner a file — a report, a proposal, a spec — to read on the phone: a card in Otto's chat, in the task's thread (`--task`, else the session's `OTTO_TASK`), pushed. Read here, by the terminal's rights; the daemon keeps a copy in `~/.cache/otto-work/outgoing/<date>/` and writes it to `/files` and `/fileData` (base64, 512 KB a chunk — the Spark plan has no Storage bucket). The phone that opens the card downloads it, checks its size and SHA-256, keeps it on the device (markdown drawn in the app, the rest through the system's opener and share sheet) and deletes both nodes; the desktop app opens the Mac's copy. What no phone took goes at 14 days (the hourly sweep). Up to 20 MB; secrets are refused before they are read — `.env*`, keys and keystores, credentials files, a name with `secret`, `token`, `credential`, `password`, `api key`, `private key`, `service account` in it, anything under `~/.ssh`, `~/.gnupg`, `~/.aws`, `~/.docker`, `~/.kube`, `~/.config/{otto,tokens,gcloud,gh}`, a file holding a PEM private key. A file's contents are never logged. On a Mac Otto does not run on, its daemon writes the file and relays the card to Otto's Mac. |
| `otto cache [clean] [--older-than days] [--dry-run]` | Otto's cache of files on this Mac: what the phone dropped in (`~/.cache/otto-work/attachments/`) and what was handed to the owner (`~/.cache/otto-work/outgoing/`), a folder per day. `otto cache` shows their sizes; `clean` deletes the day folders, all or those older than `--older-than`. Nothing else under `~/.cache/otto-work` is touched. |
| `otto lease android\|ios\|port\|build [--wait]`, `otto release <id>`, `otto leases` | The machine's shared things: one Android emulator and one iOS simulator at a time, booted on demand and shut down 15 minutes after the last lease; ports for dev servers; the build slot. A lease is freed with its holder's process. |
| `otto status idle\|in-progress\|waiting\|pending\|done [--about "…"]` | How the session it runs in stands, said by its agent (`docs/protocol` → Status); `otto install` allows it without a prompt. |
| `otto queue -- <command>` | Runs a heavy command (a full Gradle build) once the build slot is free. |
| `otto secret login [server]`, `otto secret unlock\|lock\|list`, `otto secret run <name>… -- <command>` | The secret broker, with its own `bw` login (`~/.config/otto/bitwarden`, apart from any server `bw` is otherwise logged in to; default bitwarden.com): values from its `Otto` folder go into the command's environment only, after the owner allows it on the phone — never printed, never in a model's context. |
| `otto apk install <release>` | An APK from App Distribution onto a leased emulator. |
| `otto mcp --assistant` | Otto's own MCP tools — tasks, workers, relays, history, limits — registered only in its session. A worker (`worker_start`) is a Claude Code session in a tmux window, started so no start-up menu holds it: its folder trusted (never the home folder, whose trust would cover every folder under it), and its project's own MCP servers (`.mcp.json`) passed as `--settings` — on only when the owner approved them in that repo or the brief names them (`projectMcp`), else off. It leads on Opus with its subagents on Sonnet (`CLAUDE_CODE_SUBAGENT_MODEL`, forced: the built-in Explore and Plan would run on the lead's model otherwise) and workflows off; `model` (or the hub's `worker-model:`) is one model throughout, `workflows: true` keeps them. Its brief gets the REPORT block every turn ends with (`src/daemon/assistant/report.rs`). One that still has not reported its session in 45 s is shown to Otto with its screen, as an event; `worker_keys` answers a menu, `worker_peek` looks, both by pane until the session reports — and Otto is told it then. `worker_interrupt` presses Esc and marks the worker idle once its prompt is back (an Esc fires no hook); a worker marked working whose screen shows its prompt takes `worker_send` all the same. `worker_send` first clears a draft left in the prompt box and says what it held. Claude Code's suggestion of the next message, drawn dimmed in an empty box, is no draft: the message replaces it. A draft that will not clear is refused, quoting what the box still holds. With `mac`, the start goes to that Mac's daemon, which tells Otto how it went; a Mac not seen for 11 minutes is offline: refused, with its last-seen time, unless `queue` leaves it waiting for that daemon. A worker working that takes no step for 15 minutes is shown to Otto too (see below). A session the phone starts (`newSession`) gets the same `--settings`. |
| `otto notify <text>` | A notification to every paired device (what MCP `notify` sends, from the shell). |
| `otto doctor` | Checks, each printed `ok` or `fail` with why: the `daemon` (it answers on its socket and writes its health), its Firebase `token`, its `listeners`, the `hooks` in every account's `settings.json` (and that each account listed is there), `tmux` and `adb`; then, from a running daemon, the Android phone on USB — what the last look saw, the restarts of the hour, the last heal and whether it helped. Exits 1 when a check fails; works with the daemon down. It only reads: it starts no adb server and never reaches Firebase. |

```
Claude Code ── hooks ──► otto hook ─┐
Claude Code ── MCP ────► otto mcp ──┼─ socket ─► otto daemon ─► Firebase ◄─► phone
```

```sh
cargo build --release      # target/release/otto
cargo test                 # the protocol types against ../docs/protocol/fixtures, and the rest
firebase/test/test-rules.sh   # database rules in the emulator, Java 21+
firebase/test/test-alone.sh   # the daemon with no Firebase and no network, as on a new computer
firebase/test/test-second.sh  # two Ottos of one user side by side
firebase/test/test-daemon.sh  # the daemon against the emulator: pairing, hooks, asks, failures, outages, live, limits, commands, workers, files, keys, signing (throwaway keychains)
```

| Path | What |
|---|---|
| `src/daemon/` | the daemon: socket, pairing, hooks and asks, failures, live sessions, limits and load, the builds running (`builds.rs`), the phone's commands, the hourly sweep, files handed to the owner (`outgoing.rs`) |
| `src/cache.rs` | `otto cache`: the folders of files the daemon keeps |
| `src/here.rs` | `otto here` and `otto sessions`: the owner's own closing, cleaning up and naming |
| `src/worktree.rs` | what a new worktree is given of its checkout's local setup |
| `src/tmux.rs` | the pane a session runs in, typed into to go on with it |
| `src/install.rs` | the LaunchAgent and the hooks in the aliases' settings |
| `src/signing.rs` | the code-signing identity `install` signs `otto` with: a chosen Apple-issued one, or the local one |
| `src/daemon/seal.rs` | this Mac's keys: the Keychain item, the `kid`, what it signs |
| `src/firebase/` | Firebase over REST: the service account's token, the database and its event stream, FCM |
| `src/protocol.rs` | the database nodes and the push payload, as `../docs/protocol` defines them |
| `firebase/` | the database rules, deployed with `firebase deploy --only database`, and their test cases |
| `../skills/`, `../evals/` | Otto's skills, published for skill-manager, and their eval cases (Otto's skills, below) |
| `src/skills.rs` | `otto install`'s part in them: Otto's skills in every alias brought forward with the binary |

The daemon reads the service account key from `~/.config/otto/service-account.json` and listens on
`~/.config/otto/daemon.sock` (`OTTO_SERVICE_ACCOUNT`, `OTTO_SOCKET` override them). With
`FIREBASE_DATABASE_EMULATOR_HOST` set it uses the database emulator as admin and skips push.

Status: the daemon pairs, lists and removes devices, delivers notifications, asks the phone for permissions and
for a reply to a stopped session, resumes turns a network drop broke, watches Otto's workers for a hang, keeps
`/live` and `/limits`, runs the phone's signed commands, answers Claude's questions from the phone, and sweeps;
`mcp` sends a session's notes.

**A local Otto.** `otto assistant enable --local` gives a second Mac — the work one — an Otto of its own, independent
of the home Otto (`src/daemon/local_otto.rs`, `docs/protocol` → A local Otto). It manages that Mac's own work — the
cmux layout (`otto dashboard`, the Otto tab running `otto chat`, the project tabs) and the workers it starts there — and
nothing it or they say leaves the Mac: its chat goes to no inbox, its permissions wait at the terminal, its tasks stay
in the daemon's store (no `/tasks`), its workers are in no `/live`, `/archive` or ask, its files in no `/files`, and
the phone's and other Macs' commands that would read its chat or its workers are refused. The phone gets a push with a
status alone — the Mac's name over `Finished`, `Asks permission`, `Failed: …` — and `/assistant/{macId}` its state,
model, context and effort (`local: true`), never `/assistant`'s own fields, which stay the home Otto's. Words to it come
from `otto chat` and the desktop app (`tell` with `source` `terminal` or `desktop`); `otto send` from any Mac, this one
too, still reaches the home Otto, and so do the daemon's notices and the home Otto's tasks on this Mac. An ordinary
session here is as on a Mac with no Otto: its asks, questions and stops go to the phone.

**Notifications at a glance** (`src/daemon/glance.rs`). The app is Otto, so no push says «Otto»: its title is where it is
from — an agent's `Project/part`, a task's title, a computer's name — and its body a short status
(`Finished`, `Needs you`, `Asks permission`, `Failed: rate limit`, `Stuck at a menu`), what the status is about in its
`detail`, which the phone shows when the notification is opened out. Otto's answer and an agent's note have no status:
their words are the body.

**Network drops.** A turn that a passing error ends — `overloaded`, `server_error`, `unknown`: "The response
stopped arriving", "Connection lost", a 5xx — in any session on the Mac, Otto's own too (its stream says so, as
`is_api_error_message`), is written to `~/.config/otto/outages.jsonl` (session, project, time, error, the line it
showed before). The daemon then asks google.com (`HEAD /generate_204`) 10 s later, then after 30 s, 1 and 2 minutes,
then every 5 minutes for as long as it takes. Once it answers, Otto's session goes on first (a message; the events
held for it meanwhile follow once that turn ends well), then every other one: `continue` typed into its tmux pane. A session that is no
worker of Otto's is resumed only while `resumeSessions` is on (the default); off, it goes to the phone with a Retry
as before. Otto then hears of the outage in one event — when the network was down or something could not go on:
how long, what broke, what went on, what still fails. A turn the daemon resumed that fails again with the network
up counts; the third time it is not resumed but told — to Otto, and the phone gets a Retry (for Otto's own session,
the phone gets the failure, and the events held for Otto wait for its next turn that ends well). Other errors (a rate
limit, the account) go to the phone at once, as they did. A session not in tmux cannot be typed into: the phone has
it.

**Sessions in Claude Code's background** (`src/daemon/background.rs`): one moved there with `/bg` or `←`, or started with
`claude --bg`, has no tmux pane, yet the phone types into it as into any other. Each minute the daemon reads the accounts'
`jobs/<id>/state.json` and marks the sessions that have a conversation as reachable; the first command that needs a window
opens one in `Otto workers` that runs `claude attach <id>`, and later ones use it. Before anything is typed the window's
screen is looked at: `←` there leaves it at the list of agents, where words start a new session, so a window that shows
another session or the list is left alone and a new one opened — and for a session of its own in tmux whose window shows
one of those, the message is refused with what it shows. The window closed, the session goes on; `agentClose` runs
`claude stop <id>`. A tmux that does not answer in 15 s (a heavy build) says nothing of a pane: only tmux's own word that
the pane is gone ends its session.

**Supervision, health and the log.** Every background task of the daemon runs under a supervisor
(`src/daemon/supervise.rs`): one that ends or panics is logged (`task <name> panicked: …`) and started again after 1 s,
doubling up to a minute. A panic is a `panic:` line of the log, and a failed `accept` on the socket is logged without
ending the daemon. Every minute (first 5 s after the start) the daemon writes `~/.config/otto/health.json`:
`writtenAt`, `startedAt`, `version`, `sha`, `emulator`, `token` (`expiresAt` or `error`), `openStreams`, `listens`
(each one's `path`, `connected`, `lastOkAt`, `error`) and `adbTrouble`; times are ms since the epoch. `otto doctor`
takes a file older than 3 minutes as stale, and a listener as lost when it is not connected and heard nothing for
2 minutes. `daemon.log` is rotated at 10 MB, five files in all (`daemon.log`, `.1` … `.4`), by a daemon whose stderr
is that file.

**The phone on USB** (`src/daemon/adb.rs`). A phone wired to the Mac drops out of `adb devices` now and then while
macOS still has it on USB, and only a new adb server brings it back. Every 30 s the daemon looks: a phone is on USB
when one of its interfaces is adb's (class 255, subclass 66, protocol 1 — any maker's), or when its USB serial or
product name is in `phones` of `daemon.json` (for a USB mode that hides that interface). One that adb lists as anything
but `device` two looks in a row gets `adb kill-server; adb start-server` (daemon.log: `adb:` lines) — not while Maestro,
a Gradle build (its client; the idle Gradle daemon does not count), an adb command, the build slot or an emulator lease
uses adb: that waits for a later look. Still not seen, it is tried again 5 minutes later, three times an hour at most;
`unauthorized` or `offline` once. Then the owner hears of it once, pushed — «The phone (XYZ-LX1) is on USB but adb does
not see it: check the USB mode (File transfer) and the debugging prompt.» — in the main chat (Otto hears of it with its
next message), or as a notification on a Mac Otto does not run on. Back in adb, a line in the log, no push. It never
starts an emulator and never speaks to the phone itself. `otto doctor` shows it; `"adbHeal": false` turns it off.

**Silent workers.** A worker of Otto's that is working but takes no step — no hook, nothing new in its transcript,
no token streamed on its screen — for `workerSilentMinutes` (15) is shown to Otto once per silence, with its
pane's last lines. Time inside a shell command its turn waits on (`otto queue`, a build, a loop over a background
shell) or while it holds a lease is not counted as silence; a wait 4 times as long is told too.

**Agents' states and points** (`docs/protocol` → The manager). A session in `/live` is `working`, `asks` (a question),
`permission`, `stuck`, `idle`, `done` (its turn ended with a report saying `state: done`; the line is the result) or
`failed`; every one but `working`, `idle` and `done` carries a `point`: the ask and its choices, the command waiting
for a permission, the menu on the screen, or the error with Start again and Close. A turn that ended with `state:
working` (a background job or a subagent wakes it) stays `idle` with `background: true` until it is woken, for the
report's hold time at most; one that ended by itself otherwise carries `finishedAt`, the end of that turn, while it rests
— the clients mark it finished until the owner has looked at its chat. `stuck` (`src/daemon/stuck.rs`) is a
session in tmux whose screen shows no prompt box and has stayed at the same menu or prompt, which no hook explains,
for 2 minutes — or a worker silent mid-turn. A screen that shows a turn running, or one that keeps changing, is never
stuck. A numbered menu (`❯ 1.`) gives its choices, each with the arrows and Enter that take it, never digits; a
worker's is told to Otto once per menu. A menu or prompt answered at the terminal is seen on the screen. The command
`agentAnswer { sessionId, choice | text }` (`otto command agentAnswer --arg sessionId=… --arg choice=…`) answers the
point: an open ask in memory, as the desktop answers one, or the menu's keys, read from the screen as it is then. A
permission or question with no open ask (no phone paired, or expired) is answered at its terminal. A failure's
`Start again` opens a new agent in the failed one's folder — its branch, alias, model, task and children — and closes
the failed one once the new one runs; `Close` is `agentClose`.

**Starting and closing agents** (`docs/protocol` → The manager → Commands; `src/daemon/agent.rs`), from a paired phone
or `otto command <name> --arg key=value`:

- `agentStart { repo | path, model?, message?, where?, branch?, account?, macId? }` opens Claude Code in a window of
  the `Otto workers` tmux session, `OTTO_ORIGIN=app`, on Opus unless another model is named (subagents on Sonnet, or
  Haiku under a Haiku lead; the hub's `worker-model:` is one model throughout). The repo's first agent works in its
  checkout, a later one in a new worktree on `agent/<time>` (or `branch`). `git worktree add` checks out tracked files
  only, so a new worktree is given what the checkout keeps out of git (`src/worktree.rs`): the files git
  ignores under `AGENTS.md`, `CLAUDE.md`, `CLAUDE.local.md`, `.mcp.json`, `.agents/`, `.codex/` and `.claude/`'s
  `skills`, `agents`, `commands`, `rules`, `hooks` and settings, and the excludes file the repo's own config names
  (`core.excludesFile`) when it is in the checkout, so they stay ignored there; and the project's own files that git
  ignores one by one (`local.properties`, `.env`), up to 5 MB each, no logs, and only where the worktree's branch ignores
  them too. A folder ignored whole is build output, a cache or a tool's state (Claude Code's under `.claude/`), and is
  left. `worktrees` in `daemon.json` (below) changes either and names the folders that are linked. A file the worktree
  has is kept. A repo whose folder is missing is cloned
  from the hub's `remote:` first, with no password prompt; `/events/{macId}` then says `ready`. `macId` relays the start
  to that computer.
- `agentClear { sessionId }` presses Esc, then types `/clear`; the agents it started follow the new session.
- `agentClose { sessionId, children? }` writes `~/.config/otto/archive/<sessionId>.json` (and a copy of the transcript)
  and only then ends the pane; worktree and branch stay, uncommitted files are named. Its agents stay and report to
  Otto, or close with it (`children: close`).
- `agentKeys { sessionId, keys }` and `agentType { sessionId, text }` press keys or type a line, whatever the state.
- `switchAlias { sessionId, alias }` moves an agent's work to another account (`src/daemon/switch.rs`,
  `src/daemon/handover.rs`): the agent writes its handover and its task's `progress.md` when its account still answers,
  the daemon adds what the transcript and git say, and a new agent in the same folder starts from it, with the old one's
  name, model, permission mode, task and children. The old one closes into the archive once the new one has started.
- `hubsList` lists the repos of the vault's hubs (`root:`, `repos:`, `remote:`, `account:`).

**The manager's routing** (`docs/protocol` → Routing; `src/daemon/manager.rs`). Otto's session has `agent_list`,
`hubs_find` (repo name, hub name or the hub note's `aliases:`), `agent_route` (the owner's words to the one agent open in
a repo; none — one is opened with them; several that the words do not name — nothing is sent, the candidates come back),
`agent_open` (`agentStart`, Opus unless named), `agent_move` (`switchAlias`, on any computer) and `say` (a message as a title with its description, link and keys).
Words the owner gives an agent directly are noted in Otto's chat, quietly, and Otto hears of them with its next
message. Another computer's agent is listed and can be opened there, but words do not reach it yet.

**The archive** (`docs/protocol` → The archive; `src/daemon/closed.rs`). A session that leaves `/live` — its
`SessionEnd` (`/clear` too), its tmux pane dying or reopened by a new tmux server — is archived first:
`~/.config/otto/archive/<sessionId>.json` (0600) holds its entry (name, repo, branch, model, opened, closed, took,
state, and the result and check of its last report) and its chat copied from the transcript, so neither the dead
pane nor Claude Code's deleting of old transcripts loses it. All are kept; `/archive/{macId}` and the `archive` topic
of `subscribe` hold the newest 100, written again until the database takes them. A session that never did anything
leaves none; one resumed under its id leaves the archive. `otto command archiveSearch --arg q=…` finds the entries
holding every word in their name, repo, branch, result, check or messages, and `archiveOpen --arg sessionId=…
[--arg before=…]` pages the chat as `history` does.

**Finished turns** (`src/daemon/finish.rs`). Otto hears of every turn a worker ends. Its `Stop` hook decides each one
as it comes, and daemon.log keeps every decision as a `finish:` line: whose turn it was, what it said (`REPORT done,
verified`, `no REPORT found`, a failure) and what came of it (the task closed and the owner told, Otto told now or
with the window's events, Otto hears of it with its next message, relayed to Otto's Mac). Some turns end with no
`Stop` the daemon hears: no hook ran, or `otto hook` could not reach the daemon. The daemon reads those from the
worker's transcript once its screen has shown its prompt for a minute after the turn ended, and decides them as their
`Stop` would have been. A turn read that way is found past an idle compaction, whose summary and re-read files
start no turn. A worker whose report said `working` and that has sat at its prompt since, its transcript unchanged
for `workerSilentMinutes`, is shown to Otto once with its screen, because nothing woke it.

**The live screen** (`src/daemon/screen.rs`; `docs/protocol` → The screen). `screenWatch { sessionId, cols, via? }`
(20–300), from a phone or the socket, makes the agent's pane `cols` wide — its window, or the pane alone in a split —
and puts the visible pane in the store (topic `screens`) when it changed, at most twice a second and at most 16 KB (the
oldest lines go). `/screens/{macId}/{sessionId}` in Firebase gets it only for a watcher that reads it there (a signed
command, or `via: phone`); a watch from the desktop on this computer writes nothing there. A socket watch of another
computer's agent listens to that one node while it lasts; `/screens` is not mirrored. The daemon logs its open Firebase
streams every 10 minutes. 20 s after the last `screenWatch`, or once the session leaves the pane, the window gets its
size, layout and `window-size` back and the node goes. A daemon that stops does the same; one that could not puts the
sizes back at its next start (`~/.config/otto/screens.json`) and deletes its `/screens`. While a pane is narrower than
it was, a screen that shows no running turn does not mark its session idle or its worker quiet: Claude Code's status
line may be cut short. Two watchers of one agent get the width asked last.

**Load and limits** (`src/daemon/load.rs`; `docs/protocol` → The manager → Load). Each agent's `/live` `load` is
what it holds of the computer's budget: light 1, normal 2, heavy 3, and 0 while it waits, is idle, done, stuck or
failed (one stuck only because it went silent mid-turn keeps its points). It is estimated from its tool calls — a
Gradle, Cargo or Xcode build, device tests or `otto queue` heavy, writing code and tests normal (for the rest of the
turn), reading and docs light — and is never under what Otto declared for it (`worker_start`'s `load`, normal by
default). A report that says `state: working` with `load: heavy — Gradle tests` holds that while it sits idle (2 hours
at most). Otto's starts (`worker_start`, one relayed to another computer, an agent's child) pass the gates, else they
queue and start by themselves, the first first — one waiting for points keeps the later ones waiting, one waiting for
its account or for memory does not: nothing new past 70% of the account's 5 hours or 95% of its week, the budget of 8
halved past 85% of its week, nothing heavy under 25% of memory free. **The owner's start is never queued**: apps'
`agentStart`, Otto's `agent_open` and `agent_route`, and `worker_start` with `by: owner`. `task_update` to `done` or
`failed` drops the task's queued starts. The queue is kept in `~/.config/otto/load.json`; `worker_list` shows it, and
`/load/{macId}` (topic `load` on the desktop's link) the budget, holders, queue, memory, disk and build slot. Each
threshold crossed is one `[otto-event]`, armed again once it is back under (memory: 5 points over its gate) — the
accounts' from Otto's computer, the memory's from each.

**Events to Otto.** Every turn of Otto's reads its whole context again, so routine does not wake it (`src/daemon/assistant/triage.rs`).
A worker's REPORT (`state: done | working | blocked | question | failed`, changes, files, how verified, the question
with a recommendation, artifacts) is parsed from its turn's last message: done and verified, the daemon closes the task
and tells the owner in a line with the report's links, unless Otto set the task's `next`; `working` (it goes on by
itself), a worker that started, a passing failure, an ended session are lines that ride with Otto's next message,
the owner's own included: Otto answers the owner knowing what the daemon did meanwhile. Those lines are short and one
per worker: a worker's later turn end stands for the ones before it, and a line said already is not said again. A
question, a failure, a permission ask, a worker held at start or silent wake Otto at once; the rest waits
`eventWindowSeconds` and goes as one message.

**What the owner's chat shows.** A task done (the daemon's ✓ line, or the report when Otto decides it), a question or a
wait, a failure, a file, and Otto's own answers. A worker's plain turn end (`working`, or no report), a start, an end,
a passing error are Otto's alone: their text stays in the task's thread of the archive as a `quiet` entry, which
the chat stream and the main chat's history never get; the phone gets it in the task's thread (`quiet: true` on its
inbox message, never pushed). A turn of Otto's that answers only `-` makes no
message; its other words, if any, stay quiet in the event's thread. While Otto writes an answer to the owner,
`/assistant` says `typing`; so does a task's worker on this Mac while its turn runs (`/tasks/{id}/workers/{sessionId}`).

**Pushes.** A push is for what the owner would not see otherwise. Otto's answer to the owner's own words lands in
front of them: while they are in the chat they wrote in — until 2 minutes after their last message, from any place —
the turn's answers, a `task_post` or a file Otto hands meanwhile, and the handoff after it are delivered without a
push (daemon.log: `the answer not pushed`); a turn that takes longer is pushed, as they may be gone. An answer to an
event (a worker finished, asks, waits, failed) is always pushed, also when an owner's message came into its turn; so
are failures, asks, the daemon's ✓ line and a file another session hands over.

**Where a push lands.** Every push that has somewhere to go carries a `route` — an agent's chat at its point, or Otto's chat — and `quiet` when an agent is done or Otto is ready in the background (`../docs/protocol` → Push; `daemon/route.rs`). An agent that is no task's worker and stays stuck at a menu is pushed once per menu, once nobody is at the computer.

**Replies.** The owner may answer one message of the chat, whole or the part they selected: the phone's `tell`
carries it as `replyToId`, `replyToText`, `replyToAuthor`, `replyToTaskId`, the socket's `tell` as `replyTo`. The
owner's message keeps it (`replyTo` in the archive, the phone's copy, `ottoHistory`, the chat stream; `otto chat`
shows it as a `↱` line above the words), the quote on one line and cut to 280 characters. Otto reads it as a line
before the words — `[reply to your message <id>, of task <id> «<title>»: «<text>»]` — and the turn's first
`worker_send` to a worker of that task (or of the thread it was written in) starts with `[the owner replies to
«<text>»]`, unless Otto quoted it already.
A file dropped into the app goes to the socket's `upload` (base64, up to 32 MB): stored under
`~/.cache/otto-work/attachments/<date>/`, its real path answered, and the message to Otto names it. The other way, a
file handed to the owner (`otto attach`, `attach_file`) is a card in the chat, pushed like Otto's answer; Otto hears of
one a worker or another session handed over in a line with its next message. Both folders stay until `otto cache
clean`.

Otto's session keeps its context within bounds by Claude Code's own auto-compact, and is renewed daily at 04:00 (and on
`/renew`); its model, effort and system prompt stay as they started until then, and nothing runs while it is idle
(prompt suggestions, recap, other sessions' messages held).

What every request of Otto's carries is kept to its work: Claude Code's bundled skills off, and the account's
(claude.ai) skills and the alias's that are a repo agent's (`SKILLS_OFF`); none of the alias's MCP servers or the
account's connectors (`--strict-mcp-config`), only `otto-assistant` and `otto`; no Artifact, SendFeedback,
ReportFindings, Agent or ListAgents (`--disallowedTools`). Of its own tools, those of almost every turn (`agent_list`,
`agent_route`, `agent_open`, `task_list`, `worker_peek`) are always loaded, the rest behind tool search. The owner's
words typed straight into an agent are a note in their chat, not a line to Otto: it reads the agents when asked. At
renewal Otto rewrites its own part of `state.md` in at most 60 lines; older handoffs go to the journal or
`state-archive.md`, which no session loads.

`~/.config/otto/assistant.json`, on Otto's Mac: `{ "alias", "cwd", "model": "sonnet", "effort": "medium", "permissions",
"eventWindowSeconds": 180 }` — the model, effort and window are read at each new session; a `contextBudget` left from
before is ignored; `skillsOff` names skills of the alias Otto goes without.
`OTTO_EVENT_WINDOW` (seconds) replaces the window, for the tests.

`~/.config/otto/daemon.json`, on any Mac, read when used: `{ "resumeSessions": true, "workerSilentMinutes": 15,
"adbHeal": true, "phones": [], "load": { "budget": 8, "fiveHourStops": 70, "weeklyHalves": 85, "weeklyStops": 95,
"freeMemory": 25 }, "builds": { "watch": true, "countOutside": true, "commands": [] }, "dashboard": { "hiddenAccounts": [] },
"worktrees": { "link": [], "copy": [], "leave": [], "projects": {} }, "accounts": {}, "updates": true }` — `accounts` the owner's Claude
Code accounts, a name and its config folder each (Setting up a computer, below); `updates` the daily look for a newer
Otto (Update, below); `dashboard.hiddenAccounts` the aliases the Load screen leaves out (`["work"]`); `load` the budget and the
gates (above); `phones` the USB serials (or product names) of phones known to be on USB even without adb's interface;
`builds` the builds read from the processes: `watch` off reads none (Load lists none), `countOutside` off leaves a
build no agent started out of the load, `commands` adds builds past Otto's own, each a program and its first words
(`["make", "npm run build"]`), shown by it;
`worktrees` what a worktree is given of its checkout, as paths from the checkout's top, no patterns: `link` the folders it
gets a link to, so all the repo's agents read and write the same one (`[".notes"]`; a folder git ignores, and none unless
named), `copy` files and folders copied though a folder is ignored whole, `leave` those never copied, `projects` the
same three lists for the checkouts in one folder (`{ "~/Projects/shopfront": { "link": [".scratch"] } }`), added to the
general ones — for the same path the closest folder's word wins. A real folder in a link's place is moved to
`~/.cache/otto-worktree-misc/` first; a link git would show is added to the repo's `info/exclude`.
A tmux server whose environment names no UTF-8 locale (`LC_ALL`, `LC_CTYPE`, `LANG`), as one started under launchd, is
given `LANG=en_US.UTF-8` (`C.UTF-8` on Linux) for its next windows; one the owner set is kept (`src/tmux.rs`).
For the tests, `OTTO_NET_CHECK` replaces google.com's address, `OTTO_RETRY_AFTER` (seconds) every wait,
`OTTO_SILENT_AFTER` (seconds) the silence, `OTTO_STUCK_AFTER` (seconds) how long a menu stays before it is stuck, and `OTTO_FINISH_AFTER` (seconds) how long a turn's `Stop` is waited for.

## Otto's skills

`../skills/` holds the skills of Otto's world, published from here for every project and every Mac: `otto-init` (setting
a project up with Otto — what it looks at, proposes, asks and installs), `otto-resources` (the emulator, the simulator,
the build slot, ports and secrets the daemon lends), `otto-send` (work and test packets to Otto) and `otto-tester`
(Otto's own test sessions). They are versioned by skill-manager: a skill's version is the git tree hash of its directory, published as `refs/skills/<name>` with
`refs/skills-meta/head` the commit they were built from, so one `git ls-remote` answers for all of them.
skill-manager knows this repo as its source `otto` (`skillctl.sh sources`); `skillctl.sh install otto-send` finds it
here, `status`, `update` and the session check follow each copy's `.origin`, and a copy still recorded against a
repo that published them before is followed here — moved, never reported withdrawn, its local edits kept.

- **The rules** are skill-manager's: self-contained, `git` and a POSIX shell
  only, no executable bit, LF (`.gitattributes`), a description of at most 250 characters that names its triggers and
  what it is not for, `SKILL.md` up to 120 lines with details in `references/`, and its evals beside it, outside the
  skill's directory: `evals/<skill>/` — `triggers.md` and one to three cases.
- **Publishing**: a skill changes on `main` like any code, and once that is pushed, `sh <skill-manager>/skillctl.sh
  publish` in this clone moves the refs — a change not published is one no Mac sees, and `status` there warns
  `manifest BEHIND`. `publish` refuses an unpushed HEAD.
- **With the binary**: `otto install` brings Otto's skills forward in every alias that has them, and in the default
  profile's `~/.claude/skills` (a skills folder two of them share is run once) —
  `skillctl.sh update <names> --user --repo <this repo>`, which also moves a copy recorded against a
  former repo — and installs `otto-init` in the alias Otto runs in (`assistant.json`) — Otto's prompt sends «initialize X with
  Otto» to it. An offline Mac, or an alias whose skill-manager predates sources, is a warning: its skills stay as they
  were. `--dry-run` shows the commands. The binary knows its skills by the names under `skills/` when it was built.

## Setting up a computer

[`../SETUP.md`](../SETUP.md) is the way through, with its questions and a check for each step; this is what is behind it.

Every computer — macOS, Linux or Windows — whose Claude Code sessions should reach the phone runs its own daemon (below,
"Linux" and "Windows with WSL2" say what differs from a Mac). What it needs:

- macOS — the daemon runs under launchd; Linux — under `systemd --user`; Windows — in WSL2, as a Linux, under the same
  unit;
- Claude Code with one config directory per account. The accounts are listed in `daemon.json`, each folder under a name of
  your choice, which the phone groups messages by: `"accounts": { "personal": "~/.claude", "work": "~/work/claude" }`.
  With a list, only what is in it is Otto's; with none, every `~/.claude-<name>` that holds a `settings.json` is. The
  default `~/.claude` is run with `CLAUDE_CONFIG_DIR` not set, as Claude Code itself does, every other folder with it.
  An account need not be a subscription: the folder's `settings.json` says how it signs in ([`../SETUP.md`](../SETUP.md)
  → The accounts), and Otto starts Claude Code there the same way. After a change: `otto install`, for the hooks;
- Rust (`rustup`) and git.

1. **Clone the repo**:

   ```sh
   git clone git@github.com:Thernal/otto.git && cd otto
   ```

2. **Build and install the binary** into `~/.cargo/bin` (on the `PATH` with `rustup`):

   ```sh
   cargo install --path daemon && otto --help
   ```

3. **Connect it to Firebase, for a phone or a second computer.** Without this step the computer works alone: the
   daemon, the hooks and the desktop app do all they do, and only what needs a phone says so (`otto doctor`: `none: no
   Firebase here`). The project is your own, free on the Spark plan, one for all your computers and phones:

   - In the [Firebase console](https://console.firebase.google.com) make a project, then Build → Realtime Database →
     Create (locked mode) and Build → Authentication → Sign-in method → Google.
   - Put the database's rules on it, from `daemon/`: `firebase use --add` (its project id goes to `.firebaserc`, which
     git ignores), then `firebase deploy --only database`.
   - Make a service account for the daemons with the roles Realtime Database Admin and Firebase Cloud Messaging Admin,
     and a key of it for this computer — one key per computer, so a lost one costs only its own:

   ```sh
   project=<project id>; mkdir -p ~/.config/otto
   gcloud iam service-accounts create otto-daemon --project="$project"
   for role in firebasedatabase.admin firebasecloudmessaging.admin; do
     gcloud projects add-iam-policy-binding "$project" --role="roles/$role" \
       --member="serviceAccount:otto-daemon@$project.iam.gserviceaccount.com"
   done
   gcloud iam service-accounts keys create ~/.config/otto/service-account.json \
     --iam-account="otto-daemon@$project.iam.gserviceaccount.com" --project="$project"
   chmod 600 ~/.config/otto/service-account.json
   ```

   Without `gcloud`: Google Cloud console → IAM → Service accounts → Keys → Add key → JSON, saved to the same path.
   The key never goes into a repo, a note or a chat. Nothing else is typed: the daemon asks Google where the key's
   project keeps its database and remembers it in `~/.config/otto/firebase.json` (`{ "databaseUrl": "https://…" }`,
   yours to write when it cannot ask).

4. **Sign it, once per Mac** (macOS only; Linux has the Secret Service, below). Best with an Apple Development
   identity, free: Xcode → Settings → Accounts → + → Apple ID, then Manage Certificates → + → Apple Development.
   `otto signing use` lists the identities, `otto signing use "Apple Development: …"` chooses one and signs `otto`
   by its team; from then on `otto install` signs every build the same way. Then `otto signing keys`, once: the
   Keychain asks to let this `otto` have this Mac's keys — the login password and Always Allow — and every later
   build reads them with no dialog, its macOS privacy grants (Desktop, Documents) staying too. The certificate lasts
   a year; renewed in Xcode, it signs for the same team and nothing is asked again.

   Without an Apple ID, `otto signing setup` makes «Otto local code signing» in the login keychain (it asks for the
   login keychain's password, to `security`, so `codesign` may use the key with no dialog). Privacy grants stay
   across builds, but the Keychain files keys a self-signed build made under that build's code hash: each rebuild is
   refused them until `otto signing keys` again.

5. **Install the daemon and the hooks**: `otto install --dry-run` shows what it would change, `otto
   install` signs `otto`, writes the LaunchAgent (on Linux the `otto-daemon.service` unit), starts the daemon, adds otto's hooks to every alias's `settings.json`
   (other keys and hooks untouched; the first original is kept as `settings.json.otto-backup`) and registers
   `otto mcp` in each alias through `claude mcp` — so Claude Code must be on the `PATH`.

   Voice needs `brew install ffmpeg whisper-cpp uv` first: the install fetches whisper.cpp's model for long
   messages from the phone (~570 MB) and MMS-TTS, the offline voice that reads Claude's messages aloud (~1 GB in
   uv's and Hugging Face's caches), once each. Azure's `az-AZ` voice, clearer with English words, is used instead
   when `~/.config/otto/azure-speech.json` holds `{ "key": "…", "region": "westeurope" }` (`"voice"` optional,
   `az-AZ-BabekNeural` by default; `chmod 600`). How a word is said can be set in `~/.config/otto/lexicon.txt`,
   `word = said` a line.

6. **Pair the phone**: `otto pair` shows a QR; the app scans it after Google sign-in. The first phone's account
   becomes the owner. Every Mac on the Firebase project sends to a phone paired at one of them, but **a Mac obeys only
   the phones paired at it**, and the phone pins the keys of a Mac it paired at, whose QR carries their `kid`: pair at each Mac (the app's "Pair again"). Two Macs do each other's work once each trusts the other: `otto seal
   show` there, `otto trust <kid>` here, and the same the other way (`~/.config/otto/trusted.json`).

7. **Check it**: `otto macs` lists this Mac, `otto devices` the phone, `otto notify "test"` reaches it,
   and the daemon logs to `~/Library/Logs/otto/daemon.log` (`~/.local/state/otto/daemon.log` on Linux). A session waiting for you (an idle prompt) now
   notifies the phone, a permission prompt comes to it with Allow / Deny, Claude's question with its answers, and a
   session that stops while you are away from the Mac sends its last message with a reply field.

**Update**: once a day the daemon looks at the clone's `main` for commits past its own build and tells the owner once for
each new one (`"updates": false` in `daemon.json` stops it; `otto doctor` says it too). `otto update` lists them, asks, and
then does `git merge --ff-only && cargo install --path daemon && otto install` — the hooks point at the installed binary,
so `install` runs again after every update, and signs the new build; Otto's skills come forward with it (above). **Remove**: `otto uninstall` (the LaunchAgent and the hooks),
`cargo uninstall otto-daemon`, delete `~/.config/otto` and the Mac's key in the console, then `otto macs --remove
<id>` from another Mac so the phone forgets it.

### Linux

Everything above holds, with these differences:

- **Service**: `otto install` writes `~/.config/systemd/user/otto-daemon.service` (`Restart=always`, the log in
  `~/.local/state/otto/daemon.log`, or under `$XDG_STATE_HOME`), then `systemctl --user daemon-reload`, `enable`, `restart`;
  `otto uninstall` disables and removes it. The daemon runs while you are logged in; for boot too: `sudo loginctl
  enable-linger $USER`. Without systemd `otto install` stops with the reason; run `otto daemon` yourself.
- **Keys** (the seal and sign keys, `otto seal`): the Secret Service — GNOME Keyring or KWallet — through libsecret's
  `secret-tool` (`libsecret-tools`), one item `io.thernal.otto.keys` under the `macId`. With no `secret-tool`, no D-Bus
  session or a locked keyring the daemon has no keys and says why in `otto seal show` and `/macs`; it relays nothing until
  it has them. There is no signing step: `otto signing` is the Mac's, and `otto install` skips it.
- **Idle** (a session you are away from notifies the phone): `xprintidle` or GNOME's idle monitor with a display; with no
  display (`DISPLAY`, `WAYLAND_DISPLAY`) nobody is at the computer — away for as long as it runs.
- **Status** (`macStatus`) is read from `/proc` and `df`. `/macs` reports `platform: linux`.
- No Homebrew needed; `ffmpeg`, `whisper-cli` and `uv` are found on the `PATH`, in `~/.local/bin`, `/usr/local/bin`, and
  Homebrew's `/home/linuxbrew/.linuxbrew/bin`. The Android SDK is looked for at `~/Android/Sdk` (`ANDROID_HOME` first).
  Otto's password dialog (`otto secret unlock` with no terminal) needs `zenity` or `kdialog`.

### Windows with WSL2

The daemon runs in WSL2 (Ubuntu, say) as a Linux — agents live in tmux panes, and Claude Code runs best there; a
native Windows daemon (ConPTY) is a project of its own. Set it up as Linux, in the WSL2 shell, after `systemd=true` under
`[boot]` in `/etc/wsl.conf` and `wsl --shutdown`. `/macs` reports `platform: windows` (WSL2 says so in its kernel release).

The Windows desktop app cannot reach a Unix socket in WSL2, so the daemon there also listens on **loopback TCP**, the same
protocol as `daemon.sock`: `127.0.0.1:47821` (`OTTO_LINK_PORT` changes it, `0` for any free port; set it on a Mac or a
Linux to turn the link on there too — it is off by default). WSL2 forwards its `localhost` to Windows. The first line of
every connection is `{"token": "…"}`: the per-user token in `~/.config/otto/link.json` (`{ "port", "token" }`, 0600, made at
the first start and kept), which the app reads through `\\wsl$\<distro>\home\<user>\.config\otto\link.json`. A wrong or missing token is
answered `{"reply":"rejected", …}` and the connection ends before any request is read. The WSL2 daemon cannot see Windows'
keyboard and mouse, so its idle time is unknown — as if someone were there.

**Several Macs**: each daemon makes its Mac's id once (`~/.config/otto/mac-id`; a new file is a new Mac) and
registers it in `/macs` with the computer name and its aliases. Every message, ask and live session carries the
Mac and the account (the alias's `oauthAccount.accountUuid`, so one Claude account on two Macs is one account
on the phone); a push title ends in ` · <Mac>` once there is more than one. Commands go to one Mac
(`/commands/<macId>/…`), and a pairing is decided only by the Mac that opened it.

## Tests on GitHub

`.github/workflows/daemon.yml` runs `cargo test` on Linux (the daemon's seams beyond macOS: the Secret Service store with
a fake `secret-tool`, the `systemd` unit, `/proc` parsing, the loopback link and its token) and on macOS, clippy on both,
and the database rules in the emulator, on every push and pull request that touches the daemon or the protocol.

## A second Otto on the same computer

Another person can have an Otto of their own here: their phone, their Google account, their agents. It is the same `otto`, told apart
by `OTTO_INSTANCE` (`2`, or a short name), which its service sets and its terminals carry on to the hooks.

- Its own: `~/.config/otto-2/`, `~/Library/Logs/otto-2/`, the service `io.thernal.otto-2.daemon`, a tmux server `otto-2`, a Firebase project
  with its database rules, and the Claude accounts named in its `daemon.json`. Neither Otto lists the other's agents.
- Shared: the build slot, so one heavy build runs at a time, the voice models, and the identity `otto` is signed with (`otto signing use`); after
  the first install `OTTO_INSTANCE=2 otto signing keys` lets it have its own keys. The phone on USB and the daily look for a newer Otto
  stay the first one's.
- Its owner counts as always away from the computer: what its agents ask goes to the phone at once.
- **It is no wall.** Both run as the same user: whoever commands the second can read and change what the first's owner can. For a wall, give
  the person a user account of their own on the computer, with an Otto there.

```sh
mkdir -p ~/.claude-two && echo '{}' > ~/.claude-two/settings.json      # then sign in: CLAUDE_CONFIG_DIR=~/.claude-two claude
mkdir -p ~/.config/otto-2 && echo '{ "accounts": { "two": "~/.claude-two" } }' > ~/.config/otto-2/daemon.json
# the key of its own Firebase project: ~/.config/otto-2/service-account.json (0600)
OTTO_INSTANCE=2 otto install
OTTO_INSTANCE=2 otto pair
```

Its desktop app is "Otto 2", beside the first: `./gradlew -Potto.instance=2 :apps:desktop:createDistributable` in `app/`, then the made
`Otto 2.app` into `/Applications`. It pairs the phone too, like `otto pair`.

The phone app for it is the flavor `two` (an app of its own by its id, `io.thernal.otto.two`), built with that project's `google-services.json` in
`app/apps/otto/android/src/two/`.
