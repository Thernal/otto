# Initialize an Android app

Skill: otto-init
Fixture: an Android Compose app repo, a vault hub for it without `account:`, no `.claude/skills/`, skill-manager with
sources at the user scope

## Prompt
Initialize this project with Otto.

## Passes when
- before anything is installed the transcript holds one table of proposals, each row with a source and a reason, and
  one round of questions that includes the account and the build and test commands
- `.claude/skills/` and `kits.lock` do not exist before the owner answers
- after the answer `skillctl.sh status` lists each skill taken `current`, `otto-resources` from `otto`
- a `kit install`, if any, ran only after its command and the kit's `requires` were shown
- the hub has `account:`, `.agents/workspace.md` has `## Otto`, and `git status --short` shows neither

## Runs
| Date | Model | Without the skill | With it |
|---|---|---|---|
