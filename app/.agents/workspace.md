# Workspace

Choices the skills record for this repository; each skill reads its own row.

| Row | Value |
|---|---|
| Design system mode | `grow` — one developer: `core/designsystem` gains a token or a component in the change of the screen that needs it (`design-system` skill). |
| Commit subject | Conventional Commits, `type(scope): text` — 27 of the first 27 subjects (`git-delivery` skill). |
| Subject enforcement | none: no `commit-msg` hook; `.githooks/pre-commit` runs Detekt on the staged files. |
| Placeholder branch | `draft/<slug>` — local only, never pushed. |
| Placeholder subject | `chore(draft): <description>`. |
| Integration | rebase — linear history, no merge commits; one developer commits on `main`. |
| Delivered shape | preserved commits, one per coherent change. |
| Protected branches | `main` — never rewritten, never force-pushed. |
| Commit attribution | on — the harness's `Co-Authored-By` trailer. |
| Never staged | `CLAUDE.local.md`, `.claude/settings.local.json`, `.misc/`, `local.properties`, `config/signing/release/`. |
