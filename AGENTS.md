# Otto — Agent Entry Point

| Working on | Read first |
|---|---|
| the daemon, hooks, MCP tools, commands (`daemon/`) | `daemon/README.md` |
| the desktop or phone app (`app/`) | `app/AGENTS.md` |
| anything the two sides exchange (`docs/protocol/`) | `docs/README.md`, then the node in `docs/protocol/README.md` |

- The repo is written to be public: no real project, account, person, computer or host name, no key, no Firebase file, in code, tests,
  fixtures, docs or commit messages. Examples use `Shopfront`, `Atlas`, `Recipes`, `Work-Mac`, `example.com`.
  `scripts/leak-check.sh` checks every commit; the private names it looks for are in `~/.config/otto/private-words`,
  outside the repo. Never pass `--no-verify`.
- A change of the protocol comes with its fixture, the daemon's type and the app's, in one commit.
- Commits: Conventional Commits, `type(scope): text`, one per coherent change, on `main`.
- Everything written here is in English.
