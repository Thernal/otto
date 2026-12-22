# Setting Otto up

For an agent to follow with its user, or for a person alone. Tell your Claude Code: «clone Otto and set it up by its
`SETUP.md`». Every step ends with a **check**; go on only when it passes. The reasons and the rarer cases are in
[`daemon/README.md`](daemon/README.md) → Setting up a computer.

**If you are the agent:**

- Ask first (step 0), all of it, in the user's language and a few questions at a time, with your proposal as the first
  answer. Look before you ask: what the computer can tell you (its system, its accounts, its projects) you propose, not ask.
- Then show the answers as one list, and what will be installed, made or changed. Start once the user says yes.
- **Only the user can**: sign in to Google and to Claude, type a password into a dialog, scan the QR, unlock a phone, make a
  certificate in Xcode. Say exactly what to press, and wait.
- Never ask for a key, a token or a password in the chat, and never print one: the user puts it into its file.
- **Otto itself fails you** — a step here is wrong or unclear, a command misbehaves, something is missing: open an issue in
  [Thernal/otto](https://github.com/Thernal/otto/issues), with nothing private in it, and go on. How: `skills/otto-resources/SKILL.md`
  → Something is wrong with Otto.
- Something of theirs is already there (a `daemon.json`, a Firebase project, a hook): show it, change only what was agreed.

## 0. The questions

**What it is for**

| Ask | Look first | Goes to |
|---|---|---|
| This computer alone, or a phone or more computers too? | — | alone: skip steps 4, 8 (the phone) and 9 |
| Which computers, and which is the main one, always on? | `uname -a`; WSL2 says `microsoft` | the steps are done on each; the assistant runs on the main one |
| This computer's name, as the phone shows it? | `scutil --get ComputerName`, `hostname` | `otto name "<name>"` |
| Which phone? | — | Android. The iPhone app is not finished |
| The desktop window too? | — | step 8 |

**Claude accounts**

| Ask | Look first | Goes to |
|---|---|---|
| Which Claude accounts, and a short name for each (`personal`, `work`)? | `ls -d ~/.claude ~/.claude-*` | `accounts`, a folder each (step 3) |
| How does each sign in: a subscription, an API key, a gateway, a cloud? | `/status` in it | the folder's `settings.json` (step 3) |
| Is one of them not in use now? | — | `dashboard.hiddenAccounts` |

**How the agents work**

| Ask | Default | Goes to |
|---|---|---|
| How much may run at once here? A light agent counts 1, a normal one 2, a heavy one 3 | 8; propose fewer under 16 GB of memory | `load.budget` |
| Where should Otto stop starting work on an account, as a share of its limits? | 70 % of the five hours; half speed from 85 % of the week, a stop at 95 % | `load.fiveHourStops`, `weeklyHalves`, `weeklyStops` |
| How much memory must be free for something heavy? | 25 % | `load.freeMemory` |
| Should every session go on by itself after the network was lost? | yes | `resumeSessions` |
| After how many silent minutes is a worker worth a look? | 15 | `workerSilentMinutes` |
| Which commands are your long builds? Gradle, Cargo, Xcode, Docker, Flutter and Swift are known | none | `builds.commands` (`["make", "npm run build"]`) |
| Should builds you run yourself count too? | yes | `builds.countOutside` |

**Projects**

| Ask | Look first | Goes to |
|---|---|---|
| Do you use git worktrees? Is there a folder git ignores that all of them should share, such as notes? | `git status --ignored` in the main projects | `worktrees.link` |
| Ignored files a new worktree needs, or must not get? | the same | `worktrees.copy`, `worktrees.leave`; for one project, `worktrees.projects` |
| Which projects should Otto know first? | the folders with the newest commits | step 11 |

**The assistant**: Otto itself, a Claude session that hands work to the others and reports to you. Optional.

| Ask | Default | Goes to `otto assistant enable` |
|---|---|---|
| Do you want it, and on which account? It spends that account's limits | the main computer's `personal` | `--alias` |
| In which folder does it live? It reads and writes notes there | none: name an existing one | `--cwd` |
| May it act without asking? | `ask` | `--permissions ask` or `bypass` |
| Which model, how much effort? | `sonnet`, `medium` | `--model`, `--effort` |

**The rest**

| Ask | Default | Goes to |
|---|---|---|
| Voice: messages you speak, and answers read aloud? About 1.6 GB is downloaded | no | the tools of step 1 |
| An Android phone by cable, for testing apps? Restart adb when it loses the phone? | yes | `adbHeal`; `phones` for one adb does not see |
| May the agents open an issue in Otto's public repo, from your GitHub account, when Otto misbehaves? Nothing private goes in | yes | no: a line that says so in each account's `CLAUDE.md` |
| Say when there is a newer Otto? It looks at the repo once a day, and installs nothing by itself | yes | `updates` |

## 1. The tools

`git`, Claude Code (`claude`), Rust ([rustup](https://rustup.rs)), `tmux`. For the apps a JDK 21; for the phone's the Android
SDK too. For Firebase the `firebase` and `gcloud` commands. For voice `ffmpeg`, `whisper-cpp` and `uv`. On Linux
`secret-tool` (`libsecret-tools`); on Windows everything happens inside WSL2, with `systemd=true` in `/etc/wsl.conf`.

**Check**: `git --version; claude --version; cargo --version; tmux -V`, and what else the answers need.

## 2. Otto itself

```sh
git clone https://github.com/Thernal/otto.git && cd otto
cargo install --locked --path daemon
```

Keep the folder: updates are built in it.

**Check**: `otto --version`.

## 3. The accounts

An account of Otto's is a name and a Claude Code config folder. Any folder will do, `~/.claude` too, and any way Claude Code
can sign in. The list is in `~/.config/otto/daemon.json` (the other settings join it in step 5):

```json
{ "accounts": { "personal": "~/.claude", "work": "~/.claude-work", "api": "~/claude/api" } }
```

- The **name** is what the phone and the desktop show: anything but `. $ # [ ] /`.
- Only what is listed is Otto's. With no list, every `~/.claude-<name>` that holds a `settings.json` is an account.
- One folder is one sign-in. Two accounts need two folders; a new one is only made: `mkdir -p ~/.claude-work`.

**How each one signs in** is Claude Code's own matter, kept in its folder, and Otto starts it there the same way:

| The account | What to do |
|---|---|
| a Claude subscription (Pro, Max, Team, Enterprise), or a Console login | the user starts it once (below) and signs in with `/login` |
| an API key | `"apiKeyHelper": "<a command that prints the key>"` in the folder's `settings.json`, the key itself in the system's keychain or a `0600` file |
| a gateway or a proxy | `"env": { "ANTHROPIC_BASE_URL": "https://…" }` in the same file, and `apiKeyHelper` for its token |
| Amazon Bedrock, Google Vertex AI, Microsoft Foundry | `"env": { "CLAUDE_CODE_USE_BEDROCK": "1" }` — or `CLAUDE_CODE_USE_VERTEX`, `CLAUDE_CODE_USE_FOUNDRY` — with the region, the project and the models their pages ask for; the cloud's own sign-in does the rest |

Claude Code's pages have the details: [signing in](https://code.claude.com/docs/en/authentication),
[gateways](https://code.claude.com/docs/en/llm-gateway-connect),
[clouds](https://code.claude.com/docs/en/third-party-integrations). An account with no subscription has no 5-hour and weekly
limits to show, so Otto never holds work back on it: agree with the user how much may run (`load.budget`).

Watch for a key exported in the shell's profile, such as `ANTHROPIC_API_KEY`: it is used in place of every account's own
sign-in. Take it out of the profile and give it to the one account it is for.

**To start one by hand**: `claude` for `~/.claude`; for any other folder `CLAUDE_CONFIG_DIR=~/.claude-work claude`, best as an
alias in the shell's profile. Never set `CLAUDE_CONFIG_DIR` to `~/.claude` itself: Claude Code would look for the sign-in in
another place.

**Check**: `/status` in each shows the sign-in that was meant. After step 7 `otto doctor` names every account in its `hooks`
line, and says what is wrong with one it cannot use. An account added later: the list, then `otto install`.

## 4. Firebase — for a phone or a second computer

One project for all of the user's computers, on the free plan. On a second computer only **4d** is done.

**a. The project.** The user signs in: `firebase login`, `gcloud auth login`. Then, with an id nobody has taken:

```sh
P=otto-<something of theirs>
firebase projects:create "$P" --display-name Otto
gcloud services enable firebasedatabase.googleapis.com fcm.googleapis.com iam.googleapis.com --project "$P"
```

**b. The database**, in the region nearest to them (`us-central1`, `europe-west1` or `asia-southeast1`; it cannot be moved
later):

```sh
curl -sS -X POST -H "Authorization: Bearer $(gcloud auth print-access-token)" -H "x-goog-user-project: $P" \
  -H 'Content-Type: application/json' -d '{"type":"DEFAULT_DATABASE"}' \
  "https://firebasedatabase.googleapis.com/v1beta/projects/$P/locations/europe-west1/instances?databaseId=$P-default-rtdb"
```

**c. Its rules and Google sign-in.** `daemon/firebase.local.json`, which git ignores, with the user's own address:

```json
{
  "database": { "rules": "firebase/database.rules.json" },
  "auth": { "providers": { "googleSignIn": { "oAuthBrandDisplayName": "Otto", "supportEmail": "<their address>" } } }
}
```

```sh
(cd daemon && firebase deploy --only database,auth --project "$P" --config firebase.local.json)
```

**d. This computer's key**, one for each computer. The first two commands are for the first computer only:

```sh
gcloud iam service-accounts create otto-daemon --project "$P"
for role in firebasedatabase.admin firebasecloudmessaging.admin; do
  gcloud projects add-iam-policy-binding "$P" --role "roles/$role" \
    --member "serviceAccount:otto-daemon@$P.iam.gserviceaccount.com" >/dev/null
done
mkdir -p ~/.config/otto
gcloud iam service-accounts keys create ~/.config/otto/service-account.json \
  --iam-account "otto-daemon@$P.iam.gserviceaccount.com" --project "$P"
chmod 600 ~/.config/otto/service-account.json
```

**Check**: the deploy says `Deploy complete!`, and `ls -l ~/.config/otto/service-account.json` shows `-rw-------`.

## 5. The settings

`~/.config/otto/daemon.json` with the answers of step 0. Write only what differs from the defaults; it is read whenever it is
used, so a later change needs no restart. All of it, with the defaults:

```json
{
  "resumeSessions": true, "workerSilentMinutes": 15, "adbHeal": true, "phones": [], "updates": true,
  "load": { "budget": 8, "fiveHourStops": 70, "weeklyHalves": 85, "weeklyStops": 95, "freeMemory": 25 },
  "builds": { "watch": true, "countOutside": true, "commands": [] },
  "dashboard": { "hiddenAccounts": [] },
  "worktrees": { "link": [], "copy": [], "leave": [], "projects": {} },
  "accounts": {}
}
```

**Check**: `python3 -m json.tool ~/.config/otto/daemon.json` prints it.

## 6. The signature — a Mac only

So that the Keychain and macOS's permissions still know Otto after an update. The user makes a certificate, free: Xcode →
Settings → Accounts → **+** → Apple ID, then Manage Certificates → **+** → Apple Development. Then:

```sh
otto signing use                                # lists them
otto signing use "Apple Development: …"
otto signing keys                               # the user: the login password, then Always Allow
```

With no Apple ID: `otto signing setup`, and `otto signing keys` again after every update.

**Check**: `otto signing status`.

## 7. The daemon

```sh
otto install --dry-run     # show the user what it changes
otto install
otto name "<the name>"
```

It starts the daemon and adds Otto's hooks to every account's `settings.json`; the first original stays beside it as
`settings.json.otto-backup`. Sessions open now join when they are started again.

**Check**: `otto doctor` — `daemon`, `token`, `listeners`, `hooks` and `tmux` are `ok`.

## 8. The apps

**The desktop window** (a JDK 21): `cd app && ./gradlew :apps:desktop:packageDmg` — `packageDeb` on Linux, `packageMsi` on
Windows itself — then install what is in `app/apps/desktop/build/compose/binaries/`.
**Check**: the window lists a session that is running.

**The phone.** Register the app with the Firebase project, by the signature this computer builds with:

```sh
[ -f ~/.android/debug.keystore ] || keytool -genkeypair -keystore ~/.android/debug.keystore -storepass android \
  -keypass android -alias androiddebugkey -dname "CN=Android Debug" -keyalg RSA -validity 10000
firebase apps:create ANDROID Otto --package-name io.thernal.otto --project "$P"        # prints the App ID
SHA=$(keytool -list -v -keystore ~/.android/debug.keystore -storepass android | sed -n 's/.*SHA1: //p')
firebase apps:android:sha:create "<App ID>" "$SHA" --project "$P"
firebase apps:sdkconfig ANDROID "<App ID>" --project "$P" --out app/apps/otto/android/src/prod/google-services.json
cd app && ./gradlew :apps:otto:android:assembleProdDebug
```

Keep `~/.android/debug.keystore`: a build signed by another one does not install over this one. Install
`app/apps/otto/android/build/outputs/apk/prod/debug/*.apk` with `adb install`, the phone on a cable with USB debugging on, or
send the file to the phone and open it there.

**Check**: `grep -c '"client_type": 3' app/apps/otto/android/src/prod/google-services.json` is not `0` (else Google sign-in,
4c, is not on yet), and the app opens on its sign-in.

## 9. The phone and the other computers

- **The phone**: the user signs in to the app with Google, then scans the code of `otto pair`. **At every computer**, each
  with its own: a computer obeys only the phones paired at it.
- **Another computer**: steps 1–8 there, without 4a–4c. For the two to hand work to each other, `otto seal show` on each,
  and its kid given to the other: `otto trust <kid>`. The user reads it from one screen to the other; not from the database.

**Check**: `otto devices` lists the phone, `otto macs` the computers, `otto trust` says each is trusted, and
`otto notify "It works"` reaches the phone.

## 10. The assistant

```sh
otto assistant enable --alias personal --cwd ~/Notes --permissions ask --model sonnet --effort medium
```

**Check**: `otto assistant status`, and a word to it in `otto chat` or on the phone is answered.

## 11. The projects

Otto's skills teach the agents to use it: to queue long builds, lease a port or a phone, hand work to Otto. Linked, they
are as new as the clone. For each account:

```sh
account=~/.claude            # its folder
mkdir -p "$account/skills"
for skill in otto-resources otto-send otto-tester; do
  [ -e "$account/skills/$skill" ] || ln -s "$PWD/skills/$skill" "$account/skills/"
done
```

(`otto-init`, which sets a project up, works only with skill-manager, a tool not published yet; `otto install` warns that it
has none, and that is all it means.) In each project of the answers look for builds and shared folders of its own that step 0
missed, and add them to `daemon.json`.

**Check**: a new session lists the skills under `/skills`, and its row appears in `otto sessions`.

In the end tell the user what was set up, where each setting is, and what was left out.

## Afterwards

- **Updates**: Otto says when the repo has something newer. `otto update` lists what, asks, then builds and installs it. The
  apps are built again by step 8, and it says so when they changed.
- **Something is wrong**: `otto doctor`, then the log: `~/Library/Logs/otto/daemon.log`, on Linux
  `~/.local/state/otto/daemon.log`. When it is Otto's fault, the agent opens an issue in the repo, cleaned of everything
  private (the skill `otto-resources` says how); a security hole goes the private way of `SECURITY.md`.
- **What it may do, and who can see what**: [`SECURITY.md`](SECURITY.md).
- **Taking it out**: `otto uninstall`, `cargo uninstall otto-daemon`, then `~/.config/otto` and the computer's key in the
  Google Cloud console.
