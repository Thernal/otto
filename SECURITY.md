# Security

Otto runs commands on your computer on a word from your phone, so what it trusts, and what it does not, is written down
here. How the parts prove themselves to each other is in [`docs/protocol/README.md`](docs/protocol/README.md) → Trust.

## Reporting a hole

Privately, please: the repository's **Security** tab → **Report a vulnerability**. No public issue, no pull request that
gives it away. Say what someone could do and how to repeat it; the version is `otto --version`. Fixes land on `main`, the
only version there is: `otto update` brings it.

## What is where

There is no server of ours, and nothing is sent to us. A computer alone keeps everything on its own disk. With a phone or a
second computer, what they say to each other goes through **your own Firebase project**, over TLS, and stays there until it
is cleaned up:

- **Readable in the project**: the sessions' names, folders and states, the chats, the last screens, the archive, what
  agents ask, the files and recordings the phone sends. They are not encrypted end to end: whoever can read the project's
  database reads them.
- **Never there**: your code, the service account's key, Claude's own credentials, `otto secret`'s values.

## Who can do what

| Who holds | Can | Cannot |
|---|---|---|
| your phone, unlocked, or its paired app | whatever you can from it, at the computers it paired with | command a computer it never paired with |
| the Google account that owns the project's data | read what the phone app reads | command a computer: a phone is paired with a code shown on the computer's screen |
| a service account's key (each computer has its own), or access to the Firebase project | read everything unsealed; **change what the phone shows**, the words of a permission prompt among it; delete it all | give a computer an order, answer a prompt, add a phone or a computer: each computer obeys only the keys it trusted itself (`~/.config/otto/trusted.json`) |
| a person you added (People) | ask one computer for work you see first; a command you always allow runs with any values they send | read your sessions, chats or files; answer a prompt; reach an agent you did not allow |
| an account on the computer, yours | everything: the daemon runs as you | — |

So a leaked key is not a way into a computer, but it is a way to lie to you: read a prompt that matters on the computer it
came from. Files and recordings the phone sends are named by a signed command but lie in the database unsigned, so the same
holder could swap one on its way.

A command is signed by the phone's key, which stays in the Android Keystore, is good for five minutes at most and is done
once. A relay between computers is signed by the sending computer, names the one it is for, and is done once.

On the computer the daemon listens on a Unix socket only you can open (`0600`). Under WSL2 it also listens on loopback TCP,
where every connection begins with a token from a file only you can read; elsewhere that is off unless `OTTO_LINK_PORT` is set.

## What to do

- One service account key per computer, mode `0600`, never in a repo, a note or a chat.
- Only your own Google account in the Firebase project, with two-step sign-in.
- Keep the assistant's permissions at `ask` unless you know why not: `bypass` runs everything it decides to.
- **A phone is lost**: `otto unpair <id>` at any computer, or the desktop's settings.
- **A key leaked, or a computer is gone**: delete its key (Google Cloud console → IAM → Service accounts → Keys), then
  `otto macs --remove <id>`, and `otto trust` at the others to see who is still trusted.
- **Always allow a person's command** only when you would let them run code here: a build runs the project's own code, so whoever can push to
  a branch it builds runs theirs.
- **You are not sure what a computer trusts**: `otto devices`, `otto trust`.
