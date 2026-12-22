# Otto

Your Claude Code sessions, on your desktop and on your phone: see every agent on the computer, answer its questions and
permission prompts, start, move and close agents, and talk to Otto, an assistant that runs them for you.

| Folder | What |
|---|---|
| `daemon/` | `otto`, one Rust binary: the daemon on the computer, Claude Code's hooks, the MCP server, the commands |
| `app/` | the apps, Compose Multiplatform: the desktop window and the phone (Android; iOS is built, not finished) |
| `docs/` | the protocol between them, and its fixtures, which both sides' tests read |
| `skills/`, `evals/` | the skills an agent uses with Otto, and their cases |

A computer works alone, with no account anywhere: the daemon and the desktop app speak over a local socket. A phone, or a
second computer, goes through a Firebase project of your own; none is built in, and there is no server of ours.

No builds are published: you build it yourself, or your agent does. Tell your Claude Code to set Otto up by
[`SETUP.md`](SETUP.md): it asks what you want, then goes step by step, and checks each. `otto update` brings what is new,
once you say yes.

Who can read what, whom a computer obeys, and how to report a hole: [`SECURITY.md`](SECURITY.md). The licence is
[MIT](LICENSE).
