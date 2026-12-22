---
name: otto-init
description: Initialize a project with Otto — read the repo, propose Otto's skills and the fitting knowledge skills and kits, ask what to take and the config, install. "initialize X with Otto", "layihəni Otto ilə qur". Not for one named skill.
---

# Initializing a project with Otto

The owner says "initialize <project> with Otto". Read the project, propose what fits it, ask, then install and
configure. Nothing is installed or written before the owner answers; whatever touches the build is shown before it
runs.

Everything comes through skill-manager (`skillctl.sh`, in the user scope or the project): it finds each name in its
sources — the knowledge repo and Otto's — and versions what it installs. `skillctl.sh sources` must list
`otto`; when it does not, that skill-manager predates sources: `skillctl.sh update skill-manager --user` first, on the
owner's yes.

## Who does what

- **Otto, the assistant in the vault**: steps 1–3 yourself — they only read and ask — and ask in the chat. Then a
  worker in the project's folder (`task_create`, `worker_start`) does step 4: its brief is that step with the owner's
  answers filled in — the exact commands, the edits, "show the build changes before applying them".
- **A session in the project** (a worker, the owner's own): all four steps; ask with AskUserQuestion.

## 1. Look — read only

- **The hub**: `grep -H '^root: ' ~/Vault/02\ Projects/*/*.md` — the one whose `root` (and `repos:`) covers the
  folder. Read its `account:`, `worker-model:` and notes. No hub → offer to add one first (`vault-project`).
- **The stack**: `settings.gradle*` and `build.gradle*` (Android; KMP with `kotlin("multiplatform")`; Compose),
  `*.xcodeproj` or `Package.swift`, `Cargo.toml`, `package.json`, `pubspec.yaml`; for an app its `applicationId`,
  flavors and build types; the git remote (a Client GitLab one brings the Client tools).
- **What is there**: `skillctl.sh status` and `skillctl.sh kit status` in the project; the account's user scope
  (`CLAUDE_CONFIG_DIR=~/.claude-<account> skillctl.sh status --user`); `.claude/skills/` without `.origin`;
  `kits.lock`; `CLAUDE.md`, `AGENTS.md`, `.agents/`; `.mcp.json`.
- **What exists**: `skillctl.sh list` (every source) and `skillctl.sh kit list` (each kit's `for:` and `not:`).

## 2. Propose

One table: the skill or kit, its source (otto, knowledge, a kit), the scope, and why it fits **this** project, in a
line. A skill the account already has at user scope is covered — say so, do not install it again. Leave out what does
not fit, and say why when the owner might expect it. What to weigh: `references/choosing.md`.

## 3. Ask — once, everything together

- which rows to take;
- the **account** the project's agents run in — personal, work or client (the hub's `account:`);
- the **scope**: the project (the default, kept out of git by `.git/info/exclude`), `--track` for a repo that commits
  its skills, or the account's user scope;
- for each kit: `--package`, `--module`, `--alias`, its features (`--with`), `--target android` for an Android-only
  app, `--place` for its files — skill-manager's reference on kits;
- the **build and test commands**: the full build, the unit tests, the variant a test packet carries, its
  `applicationId`, the test accounts' names in the Bitwarden `Otto` folder;
- the Jira project key, when the project uses Jira.

Each question carries your recommendation, from what step 1 found. In the chat: a numbered list the owner answers in
one message.

## 4. Install and configure

1. **Skills**: `skillctl.sh install <name>…` at the project's root, with `--track` or `--user` as answered — one call;
   each name comes from the source that publishes it.
2. **Kits** touch the build. Show the exact `kit install` line and what it brings — the kit's `code` paths and its
   `requires` (its card, and its `kit.yml` through `knowledge-lookup`) — and run it on a yes. Then show the wiring the
   kit asks for (settings, catalog, plugins) as a diff and apply it on a yes. A full build to check it runs through
   `otto queue -- …`.
3. **Config**, where it is read — `references/config.md`: the account in the hub, the build and test commands in
   `.agents/workspace.md` under `## Otto`.
4. **Check**: `skillctl.sh status` shows each one installed `current`, from its source; `git status` shows only what
   the owner chose to track.

## Report

What was installed (name, source, scope, version), what was configured and where, and what waits on the owner — build
wiring not applied, a commit. Log it in the hub: "set up for Otto".

## Placement

| Kind | Default root | Visibility | Ownership |
|---|---|---|---|
| Skills and kits | skill-manager's placement | as skill-manager's | foreign |
| Otto's project config | `.agents/workspace.md` → `## Otto` | local, unless the file is tracked | own |
| The project's account | the vault hub's `account:` | the vault | own |
