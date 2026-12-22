---
name: otto-resources
description: With the Otto daemon (`otto` on PATH) — say your session's status (`otto status`); lease a device, port or secret; run full builds and test suites through `otto queue`. Also when Otto itself fails or misbehaves — open an issue in its repo.
---

# Otto's shared resources

The home Mac has 16 GB of memory. Two emulators, or an emulator beside two full Gradle builds, put it into swap and
every build slows to a crawl. The Otto daemon keeps one Android emulator and one iOS simulator at a time and lends
them out; every Claude session on this Mac uses its lease instead of starting its own.

Check first: `command -v otto`. Without it, this skill does not apply.

## Devices

```sh
serial=$(otto lease android --wait)   # a running emulator nobody holds, else one booted (up to 4 min)
adb -s "$serial" install -r app.apk
…
otto release "$serial"                # when done — the daemon shuts it down after 15 idle minutes
```

- `otto lease ios --wait` gives a simulator's udid: `xcrun simctl install "$udid" App.app`.
- Always pass the serial or udid explicitly (`adb -s`, `simctl … "$udid"`): another session may use the other device.
- Never run `emulator -avd …` or `xcrun simctl boot` yourself.
- A lease is freed when the shell that took it ends; release it as soon as you are done anyway.

## Your session's status

The owner reads how each session stands in Otto's apps. Say it yourself, unasked, at each change:

```sh
otto status in-progress                                   # working
otto status pending --about "the CI run of main"          # waiting on something long that is not the owner
otto status waiting --about "which branch to release"     # it needs the owner: a question, an approval, a choice
otto status done                                          # the work is finished
```

- **Before a turn ends while something still runs** — a CI run, a release's assets, a build or test run in the
  background, a Monitor, a device — say `pending`. Without it the session shows as done.
- **Before a turn ends with a question to the owner**, say `waiting`.
- The hooks fill in the rest: a turn that begins is in progress, one that ends with nothing said is done, a permission
  prompt is waiting. So `in-progress` is needed only after a `pending` of the same turn, once the wait is over.
- `--about`: a few words on what it waits on, shown beside the status. Nothing private: it reaches the phone.
- Only the session itself says it, never a subagent.

## The build slot

```sh
otto queue -- ./gradlew build
otto queue -- cargo test --workspace
```

`otto queue -- <command>` runs a heavy command once no other session's build runs: full Gradle, Cargo and Xcode builds,
whole test suites, device tests, screenshot renders. Each step is its own call, never a whole chain in one. It sets no
status, and it is for heavy work alone: a wait (a loop on a CI run, a `sleep`) would hold the slot for nothing — that is
`otto status pending`. A quick one-module check, a formatter or a single unit test go without it.

## Ports

`port=$(otto lease port)` → a free port in 8100–8999 for a dev server; `otto release "$port"` after.

## Secrets

```sh
otto secret run gitlab-token -- sh -c 'curl -H "PRIVATE-TOKEN: $GITLAB_TOKEN" …'
```

- The name's value lands in the command's environment as the name in upper case (`gitlab-token` → `GITLAB_TOKEN`).
- The owner allows each use on the phone; wait for it. A refusal is final — do not look for the secret elsewhere.
- Never echo, log or write a secret's value; never ask the owner to paste one.
- `otto secret list` names what exists. "Bitwarden is locked" → tell the owner to run `otto secret unlock`.

`otto leases` shows what is held, by whom.

## Something is wrong with Otto

A bug, a crash, a wrong or missing answer, a command or a page that says one thing and does another, something it should
do and does not: open an issue in [Thernal/otto](https://github.com/Thernal/otto/issues) yourself, unasked, unless the
user has said not to. Then go on with your work, and tell the user in one line, with the link.

1. **Make sure it is Otto's**: `otto doctor`, and the command once more. A setting of this computer's is told to the user
   instead.
2. **Look for it first**, closed ones too: `gh issue list --repo Thernal/otto --state all --search "<words>"`. It is there →
   add a comment only when you know something new.
3. **Write it** in English, one problem an issue: what you did, what you expected, what happened, how to repeat it,
   `otto --version`, the system. For something missing: what it is needed for.
4. **Take out everything private. The repo is public, and an issue is read by anyone at once.** None of: names of people,
   companies, projects, repos, branches, computers or accounts; paths (`~/project` in their place); e-mail and other
   addresses, hosts, ids of a Firebase project, a session, a device or a key; tokens, keys, passwords; what was said in a
   chat, code or file contents of the user's. No screenshot and no whole log or `otto doctor` output: only the lines that
   matter, cleaned the same way. Read the text once more as a stranger would. What cannot be told without it stays out;
   when nothing is left to tell, ask the user.
5. **Open it**: `gh issue create --repo Thernal/otto --title "…" --body-file <file>`. With no `gh` signed in, use the way to
   GitHub's API that the user's own instructions name; with none, give the user the text and
   `https://github.com/Thernal/otto/issues/new`. Never ask for a token.

**A security hole is never an issue**: tell the user, and report it privately, as
[`SECURITY.md`](https://github.com/Thernal/otto/blob/main/SECURITY.md) says.
