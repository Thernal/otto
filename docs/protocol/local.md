# The local link — the desktop and its daemon

Status: written, not built yet (steps L1–L5 of the manager plan build it). The rest of the protocol (`README.md`) is the
phones' side, over Firebase; this file is the desktop app's side: it reads its own computer's daemon, not Firebase.
Firebase stays the phones' mailbox and the daemon still writes everything to it.

## Why, and what it replaces

The desktop app takes its state live from the daemon on its computer, so it is fast and works with the network off. Only the
phone reads Firebase. A desktop with no daemon on its computer is a remote client and reads like a phone (Remote mode).

`watch`, the older socket stream the desktop used, **is going**: it stays for desktop builds from before this link and is removed
once the installed desktop uses `subscribe` (step L5). Nothing new is built on it. It sends its nodes (`macs`, `assistant`,
`tasks`, `asks`, `live`, `limits`, `resources`), each whole, from the daemon's local store — every one at once (`null`
when the store holds nothing of it), then each again 250 ms after it changes — and opens no Firebase stream of its own.
Its `assistant` is one node still: this computer's Otto, else the one changed last.

## The socket

Where the daemon listens: `~/.config/otto/daemon.sock` on macOS and Linux, mode `0600` (the local user, no device, no
signature — as the `command`, `secret` and `tool` ops in `README.md`). On Windows the daemon runs in WSL2, and the native desktop
reaches it over loopback TCP with a per-user token (open decision 2 of the plan). The daemon reads no line over 64 MiB —
over loopback, none over 4 KiB before the token is checked — and ends the connection. A request is one line of JSON with an `op`;
a reply is one line of JSON, or several lines for a stream. Every failure is `{"reply":"error","message":"…"}`.

## `subscribe` — the stream

```json
{"op":"subscribe","topics":["live","asks","macs"],"since":{"run":"7Hq2mXc9Rw1sKfLz","rev":4210}}
```

`topics` is optional (absent: all the topics below). `since` is optional and is `{ run, rev }` as the client last saw them.

The daemon replies, line by line:

**1. `hello`** — first, once.

```json
{"reply":"hello","link":2,"run":"7Hq2mXc9Rw1sKfLz","macId":"q7ZpX2mN4vB8kT1w","name":"MacBook Pro"}
```

`link` is this protocol's version (2; the old `watch` is 1). `run` is new at each daemon start. `macId` and `name` are this
computer's.

**2. `snapshot`** — once after `hello`, unless the client's `since` can be replayed (below).

```json
{"reply":"snapshot","rev":4211,"items":[{"topic":"live","macId":"q7ZpX2mN4vB8kT1w","key":"0b8e7f52-4c1d-4e2a-8f3b-6a9d1c2e4f70","value":{"accountId":"3f2a9c41-7b6e-4d1a-9e8f-2c5b7a0d4e61","alias":"personal","project":"otto","cwd":"~/Desktop/Projects/Otto/mac","state":"working","title":"Deploy the database rules","lastLine":"Running firebase deploy --only database","updatedAt":1793000150000},"src":"local","at":1793000150120},{"topic":"macs","macId":"a1B2c3D4e5F6g7H8","key":"a1B2c3D4e5F6g7H8","value":{"name":"Quiet Heron","named":"default","platform":"linux","startedAt":1793000000000,"lastSeenAt":1793000300000,"aliases":{}},"src":"remote","at":1793000300040}]}
```

An item is `{ topic, macId, key, value, src, at }` (the one-source rule below). `value` is the node as `README.md` defines it, so
the same fixtures decode it. `at` is when the daemon took the change, in ms.

**3. `change`** — for each change after that, sent at once (coalesced at most 50 ms per item).

```json
{"reply":"change","rev":4212,"topic":"live","macId":"q7ZpX2mN4vB8kT1w","key":"0b8e7f52-4c1d-4e2a-8f3b-6a9d1c2e4f70","value":{"accountId":"3f2a9c41-7b6e-4d1a-9e8f-2c5b7a0d4e61","alias":"personal","project":"otto","state":"waiting","updatedAt":1793000160000},"src":"local","at":1793000160020}
```

`value: null` removes the item.

```json
{"reply":"change","rev":4213,"topic":"asks","macId":"q7ZpX2mN4vB8kT1w","key":"-OfQz3Ld9rT2kWm8bX1a","value":null,"src":"local","at":1793000190010}
```

**4. `ping`** — every 5 s, so a silent line is a dead one.

```json
{"reply":"ping","rev":4213}
```

The client treats 15 s without a line as the link lost, closes and reconnects.

### `rev`, `run` and the replay

- `rev` grows by one for each change within a run and restarts at 0 for a new `run`.
- `since: { run, rev }` with the **same `run`**: the daemon replays the changes after `rev` (it keeps the last 10 000) and sends no
  snapshot — `hello`, then the `change` lines, then live. With a different `run` (the daemon restarted), or a `rev` older than the
  ring, a fresh `snapshot` comes instead; the client replaces everything it held for the topics it asked for.
- A client that falls behind — over 1 000 lines queued — is sent a fresh `snapshot` instead of the backlog.
- A `snapshot` is the whole truth for the topics asked: an item the client holds that it does not list is gone.

### One source per item

An item is `(topic, macId, key)`.

- **This computer's items** come only from the daemon's memory: `src: "local"`.
- **Other computers' items** come only from the daemon's Firebase mirror: `src: "remote"`. The mirror drops every item of its own
  `macId`, so Firebase's echo of a local change is never a second copy.
- **Items that belong to the account, not to a computer** (`devices`, `limits`) carry `macId: null`. A change this daemon wrote is
  `local`; one another computer's daemon or a phone wrote is `remote`; the mirror drops an echo of a write the daemon has just
  made (same key, same value).
- The desktop never opens Firebase while its daemon answers.

### The daemon's Firebase streams

Spark allows 100 connections at once, for every computer and phone together. A daemon holds one event stream per mirrored
topic — every topic below but `chat` (not in Firebase) and `screens` — and one each for its `/commands`, its `/relay` and
`/pairing`: 17. The mirror skips events under its own `macId`. On top of those: one per open ask it waits on, and one per
screen of another computer that its desktop watches. `/screens` is never mirrored whole, and a daemon never listens to its
own. One on `/invitations` while an invitation of its own is open, and one on its `/guestRequests` while a person is in
(`README.md` → People). The daemon logs the number of open streams every 10 minutes.

### Topics and each topic's item key

| Topic | `key` | `macId` | `value` is |
|---|---|---|---|
| `live` | `sessionId` | the computer running it | `/live/{macId}/{sessionId}` |
| `asks` | `askId` | the computer the session runs on | `/asks/{askId}` |
| `assistant` | `assistant` (one item per computer with an Otto) | that computer | `/assistant/{macId}`; the desktop shows the item of its own `macId` when there is one |
| `chat` | the message's id (`<ms>-<counter>`) | where Otto runs | one chat entry, as `ottoHistory` returns it: `{ id, role, text, taskId?, aboutTaskId?, profile?, source?, file?, replyTo?, say?, at }` |
| `limits` | `accountId` | `null` | `/limits/{accountId}` |
| `resources` | the `macId` | that computer | `/resources/{macId}` |
| `macs` | the `macId` | that computer | `/macs/{macId}` |
| `devices` | `deviceId` | `null` | `/devices/{deviceId}` |
| `load` | the `macId` | that computer | `/load/{macId}` |
| `archive` | `sessionId` | the computer that ran it | `/archive/{macId}/{sessionId}` |
| `events` | the `macId` | that computer | `/events/{macId}` |
| `screens` | `sessionId` | the computer running it | the value of `/screens/{macId}/{sessionId}`, only while watched |
| `agreements` | the topic (`phoneTests`, `heavyBuilds`) | `null` | `/agreements/{topic}` |
| `people` | `personId` | the computer that invited them | `/people/{personId}` |
| `requests` | `requestId` | the computer that was asked | `/requests/{requestId}` |

`load`, `archive`, `events` and `screens`, and `live`'s registry fields and point, are the manager's (`README.md` → The manager):
each is served once the daemon writes it. `tasks` is served only until the manager's own task state replaces it.

**Screens.** The desktop watches an agent with the socket command `screenWatch` (`sessionId`, `cols`, `via: desktop`, and
`macId` for another computer's agent), repeated every 10 seconds (`README.md` → The screen: rate, size, end).

```json
{"op":"command","name":"screenWatch","args":{"sessionId":"0b8e7f52-4c1d-4e2a-8f3b-6a9d1c2e4f70","cols":"120","via":"desktop"}}
```

- **An agent of this computer:** its frames come as `screens` items (`src: "local"`) and nothing goes to Firebase. An absent
  `via` means `desktop`.
- **An agent of another computer** (`args.macId`, or absent, the computer whose `live` item lists the session): the daemon
  listens to `/screens/{macId}/{sessionId}` until 20 seconds after the last such command and serves it as a `screens` item
  (`src: "remote"`); then the stream closes and the item goes. Each such command is also sent to that computer through the
  command relay (below), which takes it as a watcher that reads Firebase: it makes the pane `cols` wide and writes the frames.
  The reply is that computer's: when it fails (offline, an older Otto, no such session) the reply is an `error`, and the
  listening here goes on all the same.

An unknown topic in a request is an error, not ignored.

A `chat` entry is on Otto's computer; for a desktop on another computer the items arrive from the mirror (`src: "remote"`) with the
same key, so a message is never shown twice.

## Writes through the link

The socket's other ops stay as in `README.md` (`command`, `pair`, `secret`, `tool`). One is added.

**`answer`** — answer an ask from the desktop.

```json
{"op":"answer","askId":"-OfQz3Ld9rT2kWm8bX1a","answer":{"optionId":"prod"}}
```

`answer` holds what a phone's `askAnswer` does besides the `askId` (`optionId`, `text` or `answers`, per the ask's kind). The daemon resolves the waiting hook **in memory first**, so the session goes on at once, then writes
Firebase. The reply carries `message` (`answered <askId>`) and `queued`: `false` when Firebase took the answer (the daemon waits
up to 5 s for it), `true` when it did not in that time — the write is retried, and the phones get `askClosed` when the net is back.

```json
{"reply":"done","message":"answered -OfQz3Ld9rT2kWm8bX1a","queued":false}
```

```json
{"reply":"done","message":"answered -OfQz3Ld9rT2kWm8bX1a","queued":true}
```

Another computer's ask is answered there, by `askAnswer` over the command relay (below), and the reply is its result.
An ask that is not open any more — closed, expired or answered elsewhere — is `{"reply":"error","message":"ask not found"}`.

**`command`** to this computer runs here. A command whose `args.macId` names **another computer** (its id or its name) goes
there through the relay (`screenWatch` for another computer's agent: Screens, above).

```json
{"op":"command","name":"continue","args":{"sessionId":"0b8e7f52-4c1d-4e2a-8f3b-6a9d1c2e4f70"}}
```

```json
{"op":"command","name":"agentKeys","args":{"macId":"q7ZpX2mN4vB8kT1w","sessionId":"0b8e7f52-4c1d-4e2a-8f3b-6a9d1c2e4f70","keys":"Down Enter"}}
```

### Windows

The desktop app's window holds a second connection open while it is there, so an agent can ask for a tab
(`README.md` → Tabs):

```json
{"op":"window"}
```

Each order is a line, `action` `focus` or `close` (the tab alone); `macId` is the agent's computer:

```json
{"reply":"tab","id":7,"action":"focus","macId":"q7ZpX2mN4vB8kT1w","sessionId":"0b8e7f52-4c1d-4e2a-8f3b-6a9d1c2e4f70"}
```

The window answers within 3 seconds, on a connection of its own, with `problem` when it did not do it:

```json
{"op":"tabDone","id":7,"problem":"it has no tab in the window"}
```

With no such connection the agent is told that no window is open. A daemon older than windows answers `window` with an
`error`.

### The command relay

1. The daemon takes `macId` out of the args and pushes a `command` relay to `/relay/{macId}` (`README.md` → `/relay`).
2. The target daemon runs it once, when it trusts this computer (`README.md` → Trust), as a command of its own desktop — no device, so what needs a paired phone
   (`transcribe`, `deviceAdd`, a `tell` with `uploadIds`) is `failed` — and pushes a `result` relay back.
3. The socket reply is that result, as for a local command: `done` with the output or the same line (`sent`, `watching`, …),
   or `error`. It comes within the command's wait: 8 s for `screenWatch`, 150 s for `netbirdLogin`, 210 s for `switchAlias`,
   90 s for `newSession`, `agentClear`, `agentClose`, `tts` and `addTodo`, 30 s for the rest. The desktop waits at least
   that long for the line.

- **Nothing is queued.** A computer that is unknown or offline (unseen for 11 minutes) gets nothing, and without the net the
  reply is an `error` at once or at the end of the wait. A command not answered in time is withdrawn (deleted) and the reply
  says so; the target may have taken it just before, so it may still have run.
- **The target checks** that the relay is signed by another computer trusted there, that the command's life is at most 5 minutes, that it
  has not expired (the wait plus 60 s for the two clocks) and was not sent more than 60 s in the future, and runs its `id`
  once — remembered for 10 minutes, across restarts. A check it cannot make (the database unreachable) is tried again
  while the entry stays; a result it cannot write is written later, and the command is not run again.
- **Trust goes both ways:** the sender takes only a trusted computer's result, so it sends nothing to one it does not
  trust, and says so.
- **Who answered:** an `agentAnswer` sent this way writes the ask's answer with the sending computer's `macId`.
- **Not sent this way:** `deviceForget` (its `macId` is what it forgets, and it runs here) and `agentStart` (relayed as
  `agent`, answered `{}` at once).
- **An older Otto** on the target does not know `command`: it leaves it, the sender withdraws it, and the reply is an `error`.

## Firebase still gets everything

The daemon's writer publishes each change locally and to Firebase **from one call**, so the two never disagree about what
happened. A failed Firebase write is retried and never holds the local stream: the desktop sees the change at once.

### With no Firebase

A computer with no service account's key works alone. Its daemon keeps the database in memory, empty at each start, and
the link is the same in every line: `live`, `asks`, `limits` and the rest are there, commands run, a permission is
answered from the desktop. No phone can be paired, and no other computer is seen. Anywhere, an ask is opened when someone can see it:
a phone is paired, a desktop subscribes to `asks`, or the session's own terminal shows it too.

## Remote mode — no daemon on this computer

A desktop on a computer that has no daemon is a remote client:

- **Sign-in:** Google (OAuth loopback; Firebase Auth REST) as the owner, as the phone does.
- **Reading:** Realtime Database REST streaming of the same topics, all `src: "remote"`, with the same item shapes and keys.
- **Writing:** commands signed with its own key, like a phone's (`commands/` in `README.md`).
- **Added as a device** with `platform: "desktop"`. It has no FCM token and gets no push.

**How it is added:** the desktop shows a `otto://add` QR with its id, public key and name; on the phone, Settings →
Devices → Add a device scans it and the owner approves with biometrics; the phone sends the signed command `deviceAdd`
through an online computer, whose daemon writes `/devices/{deviceId}` (`README.md` → Pairing → A desktop with no daemon).

**When a daemon starts on this computer**, that daemon's items replace the remote ones of its `macId` at the next snapshot. **When
it stops**, the desktop says so, and reads remotely only if it was added as a device.

## Fixtures

The lines above are examples for this file; the node values inside them are the existing fixtures of `README.md`. A `subscribe`
line fixture set under `fixtures/local/` is added with step L1, when the daemon's tests need it.
