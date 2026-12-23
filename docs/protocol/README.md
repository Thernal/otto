# Protocol — the computer and the phone over Firebase

Status: the daemon pairs, notifies and registers its computer; the app pairs and stores the inbox; permission, choice
and question asks and the reply to a stopped session are answered from the phone; the daemon writes failures, live
sessions and limits and runs signed commands, and the app shows and sends them; a session notifies the phone through
`otto mcp` — rules deployed 2026-10-28. The Firebase project is the owner's own, named in no code: the daemon has it
from its service account's key, the app from `google-services.json`, a desktop with no daemon from its settings. Examples
of every node: `fixtures/` (see `../README.md`).

## Principles

- **The database is a mailbox, not a store.** The computer's transcripts are the source of truth; the phone keeps its
  own cache. Everything here is deleted once its reader has it, and the daemon sweeps what is left (Lifetimes).
- **Two writers with different powers.** The daemon writes with the service account `otto-daemon`, which
  rules do not bind. The phone writes as the owner (Firebase Auth, Google) and rules allow it only a few writes:
  claim a pairing, refresh its FCM token, issue a command, delete what it has read.
- **A device is paired at the computer, never registered from the phone.** Only the daemon writes `/owner` and
  `/devices`, and only after a QR shown on the computer's screen is scanned — a Google account alone pairs nothing.
- **Push carries ids, the database carries content.** An FCM message is data-only, at most a short title and
  body plus ids (limit 4 KB); the phone reads the rest from the database.
- **Text the phone never needs is never sent** — the phonetic text for text to speech stays on the computer.
- **The desktop reads its own daemon, not Firebase.** The daemon still writes everything to Firebase for the phones; the desktop
  takes its state live from the daemon on its computer (the socket), so it is fast and works offline. See `local.md`.

## Tree

```
/owner                           the owner's uid                                  daemon
/macs/{macId}                    a computer running the daemon (wire name kept)                        that computer's daemon
/pairing/{code}                  an open pairing, from `otto pair`             daemon; `claim` by the phone
/devices/{deviceId}              a paired phone (wire name `devices` kept)                                  daemon; `fcmToken`, `lastSeenAt` by the phone
/inbox/{deviceId}/{messageId}    computer → phone: done, notification, failure         daemon; deleted by the phone
/live/{macId}/{sessionId}        what a session is doing now, overwritten         daemon
/load/{macId}                    a computer's load budget, queue and memory       that computer's daemon
/archive/{macId}/{sessionId}     a closed agent: its result (the last 100)        that computer's daemon
/screens/{macId}/{sessionId}     an agent's screen, only while watched from afar  that computer's daemon
/events/{macId}                  the latest line to show over the tabs            that computer's daemon
/limits/{accountId}              an account's rate limits, overwritten            daemon
/resources/{macId}               what a computer lends: its devices, its build slot    that computer's daemon
/agreements/{topic}              what the managers agreed: where phone tests and heavy builds run    daemons only
/asks/{askId}                    a question a session waits on                    daemon
/commands/{macId}/{commandId}    phone → a computer: a signed command                  phone; deleted by that computer's daemon, or withdrawn by the phone
/audio/{macId}/{audioId}         phone → a computer: a recording to transcribe         phone; deleted by that computer's daemon, or withdrawn by the phone
/uploads/{macId}/{uploadId}      phone → a computer: a photo or file with a message    phone; deleted by that computer's daemon, or withdrawn by the phone
/results/{commandId}             the command's progress and output                daemon; deleted by the phone
/assistant/{macId}               that computer's Otto: its state                       that computer's daemon
/tasks/{taskId}                  a task an Otto runs, with its workers, overwritten    that Otto's daemon
/actions/{actionId}              a card Otto asks the owner to run on a computer      that computer's daemon
/files/{fileId}                  computer → phone: a file handed to the owner          that computer's daemon; deleted by the phone that took it
/fileData/{fileId}/{index}       that file's bytes, base64, in chunks             that computer's daemon; deleted with its file
/relay/{macId}/{relayId}         one computer's daemon to another's                    daemons only; deleted by the reader
```

Ids are push ids (time-ordered) made by the writer, except `code` and `macId` (below), `sessionId` (Claude
Code's) and a chunk's `index` (`0`, `1`, …).
Times are milliseconds since the epoch; the phone writes `{".sv": "timestamp"}`. Optional fields are left out,
never `null`.

## Computers, phones and accounts

One phone hears every computer of its owner, and one Claude account may be signed in on several computers. The owner has any
number of devices, of two kinds. Docs and screens say "computer", "phone" or the device's name; the wire names
`/macs`, `macId` and `mac` are kept.

- **A computer** runs the daemon; its face is the desktop app. It may run macOS, Linux or Windows (the daemon in WSL2): `platform`.
  It makes its `macId` once — 12 random bytes, base64url — keeps it in `~/.config/otto/mac-id`, writes `/macs/{macId}` when it
  starts and `lastSeenAt` every 5 minutes, with its public keys (A computer's keys). `otto macs` lists the computers;
  `otto macs --remove <macId>` forgets one that is gone.
- **A phone** is `/devices/{deviceId}`, made at its pairing.
- **A name** — each device has its own, never "home" or "work". It is made as a default (Names) the first time the desktop app opens
  on a computer or the phone first pairs, and changed later (Rename), from any phone too. A computer keeps its name in
  `~/.config/otto/device.json` = `{ name, named }`; the OS's own computer name goes to `host`.
- **An account** is its `accountId`: the Claude account's `accountUuid`, from `<config dir>/.claude.json` →
  `oauthAccount`; an alias signed in without a Claude account (an API key) is `alias:<alias>`. The alias — the
  owner's name for a config directory (`daemon.json` → `accounts`; with none listed, `~/.claude-<alias>`) — is only the account's label on one computer: the same account under two
  names is one account, two accounts under one name are two.
- **What a session sends** — an inbox message, an ask, a live session — carries `macId`, `accountId` and
  `alias`; a message and an ask also the computer's `mac` name at that moment, so the phone's copy keeps it. **What the
  phone sends to a computer** goes under that computer's `macId`. A pairing is decided by the computer that opened it.
- **Otto's computers** are the children of `/assistant` — "Otto runs here" in the phone's Devices. A computer has at most
  one Otto (Otto — the assistant → One per computer).

### Names

`named` is `default` while the device's name was made by the protocol's list and `chosen` once the owner set it. A default name is
two words, an adjective and a noun, a space between: "Quiet Heron". It is made once — by the daemon at its first start for a computer
(and kept in `device.json`), by the phone before its pairing claim for a phone — and never again unless the owner asks. The maker
draws both words at random; when the result equals a `name` in `/macs` or `/devices` (compared without case) it draws again. A name,
chosen or default, is a string, trimmed, 1–40 characters, no control characters.

The lists — both sides carry them verbatim, so a default name is the same kind everywhere (65 adjectives, 65 nouns, plain English, no
word twice, none in both):

- adjectives: Quiet, Brave, Calm, Bright, Swift, Gentle, Bold, Clever, Eager, Fierce, Golden, Happy, Jolly, Keen, Lively, Mellow, Noble, Patient, Proud, Rapid, Silent, Steady, Sunny, Tidy, Warm, Wise, Witty, Young, Amber, Azure, Crimson, Dusty, Frosty, Hidden, Humble, Icy, Lucky, Mighty, Misty, Nimble, Plain, Polite, Rustic, Sandy, Shiny, Silver, Smooth, Snowy, Stormy, Sturdy, Tender, Velvet, Vivid, Wandering, Wild, Windy, Zesty, Ancient, Breezy, Cosmic, Daring, Faithful, Graceful, Hasty, Lunar
- nouns: Heron, Falcon, Otter, Badger, Beaver, Bison, Cedar, Comet, Coral, Cricket, Dolphin, Eagle, Ember, Fern, Finch, Fox, Glacier, Harbor, Hawk, Hazel, Island, Jaguar, Kestrel, Lantern, Lark, Lynx, Maple, Meadow, Meteor, Moose, Newt, Orchid, Osprey, Panda, Pebble, Pine, Plover, Quail, Rabbit, Raven, River, Robin, Sparrow, Squirrel, Summit, Swan, Thistle, Tiger, Tulip, Valley, Violet, Walrus, Willow, Wolf, Wren, Yak, Zebra, Acorn, Anchor, Birch, Breeze, Canyon, Dune, Forest, Marmot

### Rename

- **A computer** — the signed command `deviceRename { name }` under `/commands/{macId}` (Commands), or the desktop app's socket op
  `rename { name }` (`name` answers the current name). The daemon writes `device.json` and `/macs/{macId}/name` and `named: chosen` at
  once, and refuses a name that breaks the rules above with a reason.
- **A phone** — the owner writes `/devices/{deviceId}/name` and `named` from any phone (Rules); the desktop app asks its daemon with
  `deviceRename { deviceId, name }`. Push titles keep ` · {name}` (Push), now the chosen name.

### Remove

- `deviceUnpair { deviceId }` — a signed command to any online computer: deletes `/devices/{deviceId}` and its inbox.
- `deviceForget { macId }` (or `otto macs --remove <macId>`) — forgets a computer: deletes everything under its `macId` in one
  write — `macs`, `load`, `archive`, `events`, `resources`, `screens`, `relay`, `live`, `commands`, `audio`, `uploads` and
  `assistant`, with `/assistant`'s own fields while they are that computer's. Refused for the computer that runs the command and
  for one seen in the last 11 minutes. One with no `/macs` entry is forgotten while any of those nodes still holds something of
  it. Its Otto's `/tasks` stay.

## A computer's keys

Each daemon has two P-256 key pairs of its own: **seal**, whose public half the phone seals a secret input to (the
sealed input, to come), and **sign**, which signs every action card the computer makes. The daemon makes them the first
time it starts and keeps their private halves in the login Keychain — one generic-password item, service
`io.thernal.otto.keys`, account the `macId`, holding the two 32-byte scalars — never in a file. The Keychain gives
the item without a dialog only to the build of `otto` that made it, or to one its access and partition lists name:
`otto install` signs `otto` with an Apple Development identity the owner chose (`otto signing use`), by its team, and
`otto signing keys` asks the owner once, in the Keychain's dialog, to let that team have the keys — so every update,
and a build signed after the certificate is renewed, still reads them. (A self-signed identity, `otto signing setup`,
is not enough: the Keychain partitions what such a build made by its code hash.) A daemon the Keychain refuses —
`otto` signed ad hoc by `cargo install` and rebuilt since — never shows a dialog and never makes new keys over the
old: it runs without keys, its cards unsigned, and `otto seal show` says why.

Their public halves, `keys` = `{ kid, seal, sign }`:

- `seal`, `sign` — the public keys as SEC1 uncompressed points (65 bytes), base64url without padding;
- `kid` — the key id: the first 16 bytes of the SHA-256 of `seal`'s 65 bytes, then `sign`'s 65, then the `macId`
  (UTF-8), base64url without padding — 22 characters. A new pair has a new one, and it names one computer's pair only.

The daemon writes them into `/macs/{macId}` and into every pairing it opens. **The phone never trusts them from
Firebase alone**: it pins a computer's keys only when it pairs at that computer, whose screen shows the `kid` in the QR
(Pairing). It keeps one pin per `macId` — the keys and their `kid` — and a new pairing at that computer replaces it.
`/macs` lets the phone see that a computer's keys changed; it never changes a pin.

`otto seal show` prints this computer's `kid` and public keys, to compare with the `kid` the phone shows; `otto seal
rotate` makes a new pair. Then the phones' pins no longer match: the computer's new cards ask for pairing again until
each phone pairs at that computer again. A phone paired before the computer had keys has no pin, and the same holds for it.

The fixtures' keys are test keys, never a computer's: their private scalars are the SHA-256 of `otto test seal key` and
of `otto test sign key` (UTF-8). `macs/home.json` holds their public halves and `kid` for the fixtures' `macId`
`q7ZpX2mN4vB8kT1w`, and the signed cards in `actions/` verify with its `sign` key — RFC 6979 makes each signature
the same every time it is made. The relays in `relay/` verify with it too.

## Trust

**A daemon obeys only whom it trusted itself**, by a key kept on its own disk (`~/.config/otto/trusted.json`), never by
what the database holds: whoever can write there — a service account of another computer, a leaked key of one — can write
a device, a computer, an answer or a command, and none of it is taken.

| Who | Trusted by | Proves itself with |
|---|---|---|
| a phone | pairing at this computer (Pairing) | its key's signature on every command, an ask's answer among them |
| a desktop with no daemon | `deviceAdd` from a phone trusted here | the same |
| another computer | `otto trust <kid>` here, the kid read on that computer's screen (`otto seal show`) | its `sign` key's signature on every relay (`/relay`) |

So a phone pairs at each computer it is to command, and two computers that work together are trusted at each other, once
each way. `otto trust` alone lists the other computers and whether each is trusted. A device gone from `/devices`
(unpaired at any computer, or a new owner) is forgotten at the next command under its id, and written back it stays a
stranger. After `otto seal rotate` a computer is trusted again by its new kid. A daemon from before this file took
commands before: at its first start with it, it takes over the devices and the computers the database holds, once.

What the database holds still reaches the owner's eyes: someone who can write there can change what a phone shows — an
ask's text among it — and read everything but sealed inputs. `SECURITY.md` says what that means.

## Pairing

1. `otto pair` on a computer, or the desktop app's socket op `pair` (below): the daemon makes a code — 16 random bytes, base64url — and the
   terminal shows a QR of `otto://pair?code={code}&kid={kid}` — no `&kid=` from a computer without keys. **The code is
   on the screen alone.** The daemon writes `/pairing/{node}` = `{ macId, createdAt, expiresAt, keys? }` (5 minutes;
   `keys` this computer's public keys), `node` the first 16 bytes of the SHA-256 of the code's text, base64url without padding.
2. The phone, signed in, scans it, writes `/pairing/{node}/claim` and listens to `/pairing/{node}` (readable by
   the claimant only). The claim: `{ uid, deviceId, name, named?, model?, platform, fcmToken, publicKey, claimedAt, proof }` —
   `deviceId` is made once on the phone and kept; `name` is its default name (Names) or the one the owner chose, `named` which, `model` "Pixel 9"; `publicKey` is the device's P-256 key (SPKI, base64) from the
   Keystore / Secure Enclave, which verifies its commands; `proof` shows that the phone read the screen: the HMAC-SHA256, its
   key the code's text, of `{uid}\n{deviceId}\n{publicKey}` (UTF-8), base64url without padding. The rules cap `deviceId`, `name`, `fcmToken` and `publicKey` at 4096 characters each.
3. The daemon whose `macId` it carries reads the claim; the other computers leave it alone. With no owner yet, or the
   claimant being the owner: it writes `/owner` (if unset), `/devices/{deviceId}` and `state: "paired"`.
   Otherwise `state: "rejected"` and a `reason`. A claim whose `proof` is not made with the code — another's, or an older
   app's — is rejected first, and so is one of a pairing opened before the daemon last started. The phone paired is
   trusted at this computer (Trust).
   `otto pair --new-owner` replaces the owner and removes their devices.
4. The daemon deletes the pairing a minute after it is decided, or when it expires.
5. **The pin.** Once its pairing is `paired`, the phone reads `keys` from it, computes their `kid` with the
   pairing's `macId` (A computer's keys) and pins them for that `macId` only when it equals the QR's `kid`. A QR with no
   `kid`, a pairing with no `keys`, or a `kid` that differs pins nothing: the phone is paired all the same, but that
   computer's cards stay unverified and the phone says so. As the `kid` covers the `macId`, a pairing whose keys or
   `macId` were changed in Firebase fails the same check.

The owner's phone pairs at every computer it is to command, and may pair again at any time — that is how it pins a
computer's keys, the first time or after `otto seal rotate`, and how that computer comes to trust it; the daemon writes
the same device again.

`otto devices` lists the paired devices; `otto unpair <deviceId>` removes one.

**From the desktop app.** The app opens a pairing over the daemon's socket — op `pair`, answered as JSON `{ code, kid?, url, expiresAt }`
(`url` the QR's text, `expiresAt` in ms) — and draws the QR itself; the terminal's QR from `otto pair` stays. The phone's
Settings → Devices → Add a device scans it. **A new computer joins the owner's devices** by its first pairing with any of the owner's
phones: the phone scans, claims, and pins the computer's keys. Any number of computers and phones are paired this way.

**A desktop with no daemon** is added as a device by a paired phone (`local.md` → Remote mode). The desktop makes its
id and its key and shows a QR of

```
otto://add?device={deviceId}&key={publicKey}&name={name}&platform=desktop[&exp={ms}]
```

`device`: 1–64 characters, none of `/ . # $ [ ]` or a control character; `key`: its P-256 public key (SPKI, base64);
`name`: as Names; `exp`: epoch milliseconds, after which the phone calls the QR stale. Values are percent-encoded
(`%XX`, UTF-8), a `+` stays a plus, and each name comes once. The phone scans it in Settings → Devices → Add a device,
the owner approves, and the phone sends the signed command `deviceAdd` (`deviceId`, `publicKey`, `name`,
`platform: desktop`) to every computer that is online, each of which then trusts the desktop; one that was off is told
by adding it again. The daemon takes it only from a phone trusted there — not from a desktop,
the local socket or a relay — and writes `/devices/{deviceId}` with `named: chosen` and no `fcmToken`. An id that is a
device already is refused, unless its `publicKey` is the same one: then only the trust is new.

Fixtures: `pairing/` (the node: open, paired, rejected), `pairing-claim/` (the claim the phone writes; each `proof` is
made with the code `k3Jd8sQ1vX0mB7pLw2ZtYg`, whose node is `9O0SGDOFltugERuVsCkRcQ`).

## Nodes

### `/macs/{macId}` — `macs/`

| Field | Type | |
|---|---|---|
| `name` | string | the computer's own name — a default (Names) or the owner's, "Quiet Heron"; kept in `~/.config/otto/device.json` |
| `named` | `default` \| `chosen`? | whether `name` was chosen; absent from a daemon older than names, read as `chosen` |
| `platform` | `macos` \| `linux` \| `windows`? | the OS; `windows` is the daemon in WSL2 |
| `host` | string? | the OS's computer name, "MacBook Pro", shown small |
| `aliases` | object | `{ alias: accountId }`: the Claude Code aliases on this computer |
| `startedAt`, `lastSeenAt` | number | the daemon's start; `lastSeenAt` every 5 minutes while it runs |
| `keys` | object? | `{ kid, seal, sign }`, the computer's public keys (A computer's keys); absent while its daemon has none it can read, and from a daemon older than them |
| `testPhone` | string? | the phone connected to it that tests run on, by its model ("Pixel 7a"): the first `adb devices -l` lists as `device` that is no emulator, else its serial; absent with none, without adb, and from an older daemon. Looked at every 30 s; a change rewrites the entry |

### `/devices/{deviceId}` — `devices/`

| Field | Type | |
|---|---|---|
| `name` | string | the phone's name — a default (Names) or the owner's; the owner changes it, from any phone (Rules) |
| `named` | `default` \| `chosen`? | whether `name` was chosen; from the claim |
| `model` | string? | "Pixel 9", from the claim |
| `platform` | `android` \| `ios` \| `desktop` | `desktop`: added by `deviceAdd` (Pairing → A desktop with no daemon) |
| `fcmToken` | string? | the phone writes it when it changes, and when this field is not the token it holds; at most 4096 characters (Rules). `""`: the daemon found it dead (Push) — no push until the phone writes one. A desktop has none and gets no push |
| `publicKey` | string | from the claim, or the desktop's QR |
| `pairedAt`, `lastSeenAt` | number | the phone updates `lastSeenAt` |

### `/inbox/{deviceId}/{messageId}` — `inbox/`

The daemon writes each message to every paired device's inbox; one device's failed write or push does not stop the others'.

| Field | Type | |
|---|---|---|
| `kind` | `stop` \| `notification` \| `failure` \| `otto` | `otto`: Otto's chat — The chat, below |
| `macId`, `mac` | string | the computer that sent it, and its name then |
| `sessionId`, `accountId`, `alias`, `project` | string | `alias`: the account's label on that computer, `personal`; `project`: the project as the owner's vault names it — the hub whose `root` holds the session's directory, and the repo's label below it (`Otto CMP`, `Jotter Design`) — else the directory's name |
| `title` | string | where it is from, at a glance — an agent's `Project/part`, a task's title, a computer's name; empty for Otto's own chat. The push's title too (Push → At a glance) |
| `text` | string | the full message (markdown) |
| `status` | string? | the short status its push shows over `text` — `Finished`, `Needs you`, `Asks permission`, `Failed: rate limit`, `Stuck at a menu`; absent, the push shows `text` itself (Otto's answer, an agent's note) |
| `voiceText` | string? | what text to speech says, as the phone shows it |
| `failure` | object? | `kind: failure`: `{ error, detail? }` — `error` is Claude Code's (`rate_limit`, `overloaded`, `server_error`, `unknown`, …) |
| `messageId`, `role`, `taskId` | string? | `kind: otto` only — The chat, below |
| `aboutTaskId` | string? | `kind: otto`: the task the message is about, also for one in the main chat — the phone marks such a message with the task; `taskId` stays the thread |
| `actionId` | string? | `kind: otto`: the action card the message stands for — Action cards |
| `file` | object? | `kind: otto`: the file the message hands the owner — `{ fileId, name, mime, size, title?, path? }`, `/files` below |
| `replyTo` | object? | `kind: otto`, `role: owner`: the message it answers — The chat → Replies |
| `say` | object? | `kind: otto`: the message as a title with its description — The manager → What Otto says |
| `profile` | string? | `kind: otto`, a message of the main chat: the profile's chat it belongs to — The chat → Profiles; absent, `personal` |
| `createdAt` | number | |

The phone deletes a message as soon as it has stored it — on delivery, not when it is opened. A `stop` message has
no push of its own: the reply ask that comes with it (below) is the notification.

A session sends a `notification` of its own through `otto mcp`, the MCP server registered in every alias: its
`notify` tool takes `text` and an optional `title` (else the agent's `Project/part`). The daemon names the session by the tool
call's id, which the session's `PreToolUse` hook reported a moment before, else by the server's
`CLAUDE_CODE_SESSION_ID`.

A `failure` message comes from a `StopFailure` hook — a turn ended by an API error (a `Stop` hook counts too when
its transcript ends in one and its `last_assistant_message` is that error). `detail` holds the error's details and,
for `unknown` and `server_error`, what the computer sees of the network: api.anthropic.com, NetBird, Tailscale.
`overloaded`, `server_error` and `unknown` — a network drop ("The response stopped arriving", "Connection lost"), an
overloaded or failing API — wait for the network instead: the daemon writes the turn to its outage log
(`~/.config/otto/outages.jsonl`), asks google.com 10 seconds later, then after 30 seconds, 1 and 2 minutes, then
every 5 minutes for as long as it takes, and once it answers types `continue` into the session's tmux pane — only
while the session has not moved on (nothing new in its transcript since the failure), and for a session that is not
Otto's worker only while the computer's `resumeSessions` setting is on (`~/.config/otto/daemon.json`, the default).
Otto's own session goes on first; Otto hears of the outage in one event. A turn the daemon resumed that fails again
with the network up counts, and the third time the message is sent; it is sent at once for a session not in tmux or
not resumed by the setting, and for any other error. For the errors a retry can get past — those three, `rate_limit`
and `max_output_tokens` — a session in tmux gets a `choice` ask with it, `Retry`, for an hour, which types
`continue` the same way and starts the count over; the message then has no push of its own, and the session going on
at the terminal, or ending, closes the ask. Otherwise the message comes alone. A session under `claude -p` sends
nothing: it exits with the error. Otto's own session runs under `-p` but goes on: its broken turn is resumed by the
daemon as above, and an error that does not pass sends a `failure` message with no title, its status `Failed: …`.

A `rate_limit` failure's ask offers, instead of Retry, `wait` — the daemon types `continue` a minute after the
account's 5-hour window resets (`/limits`), unless the session went on — and `switch:<alias>` for up to two other
aliases on the computer whose accounts have the most left, each labelled with it. A switch moves the work (the command
`switchAlias`, below). Without a known reset time `wait` is left out and Retry stays.

### `/live/{macId}/{sessionId}` — `live/`

| Field | Type | |
|---|---|---|
| `accountId`, `alias`, `project` | string | `project`: named as in an inbox message (`Otto CMP`) |
| `cwd` | string | written with `~` |
| `state` | `working` \| `asks` \| `permission` \| `stuck` \| `idle` \| `done` \| `failed` | The manager → States; `waiting`, from a daemon older than these, is read as `asks` |
| `status` | `idle` \| `working` \| `waiting` \| `pending` \| `done`? | what the owner reads of it — The manager → Status; absent from a daemon older than it |
| `about` | string? | what a `pending` or `waiting` one waits on, in the agent's words ("the CI run") |
| `tab` | `{ name? }`? | its tab, where the owner or an agent changed it: the title shown before `name` — Tabs |
| `title` | string? | the session's first prompt, shortened |
| `lastLine` | string? | what it does now: a tool and its input, the prompt, the last message — shortened |
| `model` | string? | the model's display name, from the statusline |
| `context` | number? | how much of the context window is used, 0–100, from the statusline |
| `effort` | string? | the reasoning effort set for the session (`low`, `medium`, `high`, `xhigh`, `max`), the statusline's `effort.level`; absent for a model without the parameter |
| `permissionMode` | string? | only for a session started with one (Permission mode): the mode it is in, as its hooks' `permission_mode` reports it (`default` written `manual`; a subagent's left aside); absent for every other session |
| `tokens` | number? | tokens the session has spent so far, counted from its transcript: each assistant message's `input_tokens` + `cache_creation_input_tokens` + `output_tokens`, once per message `id` (Claude Code repeats a message's usage on each content block's line). Cache reads are not counted (each turn re-reads the same context), nor are subagents' own transcripts; the main transcript only, read on as it grows |
| `costUsd` | number? | what the session has cost so far in USD at list price, the statusline's `cost.total_cost_usd`; it restarts at 0 with `/clear` |
| `tmux` | bool? | `true` when the commands that type can reach the session: it runs in tmux, or in Claude Code's background (`/bg`, `←`, `claude --bg`) with a conversation, where the daemon opens a tmux window attached to it once one is needed |
| `name` | string? | the agent's name, "Notification taps" |
| `repo` | object? | `{ hub, name, path }`: the vault hub, the repo as a person reads it ("Otto · app") and its checkout, `~` for the home folder; the hub whose `root` or `repos:` holds `cwd`, the longest first; absent when none does |
| `branch` | string? | the git branch of `cwd` |
| `worktree` | string? | the worktree's path when `cwd` is in one; absent in the checkout |
| `parent` | string? | the `sessionId` of the agent that started it |
| `origin` | `otto` \| `app` \| `terminal`? | who started it; `terminal` also for a tmux session found running Claude Code that Otto did not open |
| `since` | number? | when it entered its `state` |
| `point` | object? | what it waits on, in `asks`, `permission`, `stuck` and `failed` — The manager → The point |
| `load` | object? | `{ points, word, src: reported \| estimated, at }` — The manager → Load |
| `background` | bool? | `true` while its turn is over and its `status` is `pending`; for a client older than `status`, which shows it at work. Absent for every other |
| `finishedAt` | number? | when its last turn ended by itself (`Stop`), while it is `idle` or `done` since and nothing goes on (`background` absent); absent for a turn stopped with Esc, a session just started and every other state. A client marks the agent finished until the owner has looked at its chat after this time — what was looked at is the client's own |
| `build` | object? | `{ kind, since, queued? }`: a build it started that runs now — a Gradle, Cargo or Xcode build, a Docker, Flutter or Swift one, or `otto queue` waiting for the build slot (`queued: true`) — read from the computer's processes, whatever its turn does: it holds a heavy load (The manager → Load → Builds) and says nothing of the `status`; `kind` `Gradle` \| `Cargo` \| `Xcode` \| `Docker` \| `Flutter` \| `Swift` \| `build`, or a command the computer's settings name as a build (`npm run build`); absent while none runs |
| `updatedAt` | number | |

`effort` and `costUsd` keep their last value when a statusline lacks them; `tokens` when the transcript cannot be read.

Written from the session's hooks (`SessionStart`, `UserPromptSubmit`, `PreToolUse`, `Notification`, `Stop`,
`StopFailure`) and its statusline, only when something changed; removed by `SessionEnd`, or when its tmux pane no
longer runs it (its archive entry written first — The manager → The archive). A check each minute adds the tmux
sessions running Claude Code that no hook announced.

### `/limits/{accountId}` — `limits/`

`{ fiveHour?, sevenDay?, day?, updatedAt }`, each window `{ usedPercentage, resetsAt }` (a whole 0–100; `resetsAt` in ms). Claude
Code hands them to the statusline — Pro and Max accounts, after a session's first response — and `otto
statusline` to the daemon, which writes when a value changed. An account is one node whatever computer reports it.
A session idle since its last response still hands over what it read then, so a report never undoes a newer one: in
the same window (`resetsAt` within an hour) the fuller `usedPercentage` stays, a report of an earlier window changes
nothing, and a report without a window leaves the written one until it resets. Claude Code hands over no `fiveHour`
while none is open — nothing used in the last five hours; the Load screen shows it as 0%.

`day` is `{ startedAt, weekUsed }`: where the week stood when the day began on the computer that wrote it — at its
local midnight, or at the moment a new week began that day. The day's first write sets it: `weekUsed` is the week's
use at the node's last report (nothing reported came between), or 0 when a new week began since; the day's later
writes keep it. Absent from a daemon older than it, and while no week was reported.

The day's allowance (Otto's rules → Load) is `(100 − weekUsed) ÷ days left`, the days from `startedAt` to
`sevenDay.resetsAt` rounded up and at least 1; `sevenDay.usedPercentage − weekUsed` of it is spent. A `day` that began
before the reader's own midnight means nothing was reported today: the day starts at `sevenDay.usedPercentage`, from
that midnight. A `sevenDay.resetsAt` already past means a new week with nothing of it reported: the day starts at 0,
from that midnight or the moment the new week began, whichever is later, and runs to the first weekly reset still ahead.

### `/resources/{macId}` — `resources/`

What a computer lends to the sessions on it (`otto lease`, `otto queue`): its Android emulator, its iOS simulator and its
build slot — one slot each, as the daemon keeps them.

| Field | Type | |
|---|---|---|
| `android`, `ios`, `build` | slot? | left out while the slot is free and nobody waits for it |
| `updatedAt` | number | |

A slot:

| Field | Type | |
|---|---|---|
| `holder` | object? | who holds it — `{ taskId?, label }`; left out while it is free |
| `holder.taskId` | string? | the task of the session that took it (`OTTO_TASK`); left out when the lease came from outside a task |
| `holder.label` | string | the project the holder works in, named as in an inbox message (`Shopfront`), from its working directory; `terminal` when there is none |
| `since` | number? | when the holder took it |
| `waiting` | number? | how many ask for it now (`otto queue`, `otto lease --wait`); left out at 0 |

The daemon keeps the build slot's waiters in the order they first asked and gives the slot to the oldest; a waiter
whose holder is gone, or that has not asked again for a minute, is dropped. A lease is held until it is given back or
its holder is gone: a process that ended, or a session (`session:<id>`, what `otto lease` in a Claude Code session
takes) that ended or whose pane did — freed at once, and a session the daemon does not know at its next look, each
minute. Outside a Claude Code session the holder is the nearest process above `otto` that is no one-command shell
(`sh -c …`), so the lease outlives the command that took it. A held port is not shown. Written when a lease is taken or given back, or the waiters change, and when the
daemon starts — so a slot a daemon that stopped held stays until that computer's daemon runs again; the phone greys it
with the computer (`lastSeenAt`).

### `/agreements/{topic}` — `agreements/`

What the managers agreed (the design's "Agreed between managers"), one child per topic: `phoneTests` — the computer
whose test phone runs phone tests; `heavyBuilds` — the computer heavy builds and tests run on, or each repo's own. Made
by telling a manager (Otto's tool `agreement_set`) or from the app's Load (`agreementSet`); every Otto reads them
(`agreements`) before it picks a computer for a test or a build. Nothing agreed, no child: the manager asks the owner.

| Field | Type | |
|---|---|---|
| `on` | string | a computer's `macId`; `own` (heavy builds only): each repo's own computer |
| `by` | string | the computer whose manager agreed it |
| `at` | number | when |

Written by daemons only (the rules let the owner read it); an app changes it with the command. An `on` that is no
longer in `/macs` reads as nothing agreed.

### `/asks/{askId}` — `asks/`, the answer `ask-answer/`

| Field | Type | |
|---|---|---|
| `kind` | `permission` \| `choice` \| `text` \| `question` | `permission`: a `PermissionRequest` hook; `question`: the same hook for Claude's `AskUserQuestion`; `text`: a `Stop` hook's reply; `choice`: a failure's Retry |
| `macId`, `mac` | string | the computer whose session asks — the one that reads the answer |
| `sessionId`, `accountId`, `alias`, `project` | string | |
| `taskId` | string? | the task the ask belongs to: a worker's (its session's task), or the task of the turn Otto asks in — the phone shows the ask in that task's thread and its card |
| `title`, `text` | string | for `permission`: the tool (an MCP tool as `server · tool`) and what it is about to do — a command, a path, a URL, a pattern, a plan, else the input's fields, `key: value` per line, never JSON — shortened; for `question`: the first question's header and the questions, one per line |
| `options` | `[{ id, label }]`? | `permission`: `allow`, `deny`; `choice`: a failure's `retry`, or the session's; `text`, `question`: none |
| `questions` | `[{ question, header?, options, multiSelect? }]`? | `question` only: Claude's questions (1–4), each with its options `[{ label, description? }]`; `multiSelect` only when `true` |
| `createdAt`, `expiresAt` | number | `expiresAt`: within the hook's timeout — after it the terminal decides |
| `answer` | `{ deviceId \| macId, optionId?, text?, answers?, answeredAt }`? | written once by the asking computer's daemon as it closes the ask, so the other devices see it answered |

**An ask is answered by a signed command**, `askAnswer` (`/commands`), to the asking computer (`macId`): `askId` and one
of `optionId`, `text`, `answers` (`commands/ask-answer.json`). The daemon takes an answer from nowhere else — what the database says of one it never
reads — and the rules let nobody write one. `done`: the session goes on with it; `failed`: the ask was answered already,
or ended. A computer's desktop app answers over its daemon's socket (`local.md`), another computer's ask by `askAnswer`
through `/relay`. The `answer` node then carries exactly one of `deviceId` (the phone, or the desktop with no daemon,
that signed it) or `macId` (the computer whose desktop app answered — `ask-answer/desktop.json`). An ask a desktop answered is closed on every phone (`askClosed`),
none being the one that answered.

A `permission` ask comes from Claude Code's `PermissionRequest` hook, which runs while the terminal shows the same
prompt: whichever answers first decides. It lives 10 minutes. The daemon waits for the phone's `answer`
(`optionId`: `allow` or `deny`), for the terminal's (the tool call's result in the session's transcript) or for
`expiresAt`. The phone's answer is the hook's decision; otherwise the hook returns none and the terminal's prompt
stays. The ask is written at once, so the app shows it, but in a session someone attends
(`CLAUDE_CODE_SESSION_ATTENDED=1`) its push is held until the computer has had no keyboard or mouse input for a minute:
someone at the computer answers at the terminal, and the phone stays quiet. Under `claude -p`, or with nobody at the computer
already, it goes out at once. Then the daemon deletes the ask and pushes `askClosed` to every phone that had its
push but the one that answered. While a session has an open ask, its `permission_prompt` notification sends no inbox
message.

Claude's own question — the `AskUserQuestion` tool — reaches the same hook while the terminal shows its form, and
becomes a `question` ask instead, for 30 minutes, its push held the same way. The phone answers with `answers`: one
string per question, in their order — an option's `label`, the labels taken joined by `, ` for a `multiSelect`
question, or the phone's own words. The daemon hands them to Claude Code as the hook's `allow` with the questions
and `answers` keyed by each question's text, as the terminal's form would. Answered at the terminal or expired, the
hook returns nothing and the terminal's form stays.

A `Stop` hook asks for a reply only when nobody is at the computer: in a session someone attends
(`CLAUDE_CODE_SESSION_ATTENDED=1`, never under `claude -p`) while the computer has had no keyboard or mouse input for a
minute. The daemon writes the session's last message to the inbox as `stop` and opens a `text` ask, titled
`{project}: done` with that message, for 30 minutes — its push titled with the agent's `Project/part`, its status
`Finished`, or `Needs you` for a turn that ends asking. The phone's reply (`text`) continues the session: the daemon
types it at the session's prompt — in tmux, or its window in Claude Code's background — while the hook still waits, and
the hook returns nothing, so the session has it as the owner's own message. Only a session with no such window, or with
a menu open in it, gets it as the hook's `decision: block` with the reply as its `reason`, which Claude Code marks as
not the user's. Otherwise the session stops as usual once the ask is closed —
by a message typed at the terminal (queued while the hook runs), by Esc (which stops the hook), by someone using
the computer, or at `expiresAt`. Closing it pushes `askClosed` as above; after a `stop` message the session's
`idle_prompt` notification sends no inbox message. Claude Code keeps a reply the hook gave in the transcript as a meta line,
`Stop hook feedback:` and the `reason`; `history` shows it as the user's message.

The daemon deletes an ask as it closes it; a delete that fails — the computer offline as the ask expires — is tried
again for about a quarter of an hour, then left to the sweep. Until then the ask is still in the database, so the
phone shows only the asks whose `expiresAt` has not passed. The phone knows
its answer reached the computer by the command's result.
Nothing that waits on an ask survives its daemon, so a daemon that starts deletes its computer's asks from before it
and pushes `askClosed` for those not yet expired.

A daemon leaves out of its deliveries a `/devices` entry it cannot read (a newer app's), and logs it; the others get
everything.

### `/commands/{macId}/{commandId}` — `commands/`

| Field | Type | |
|---|---|---|
| `macId` | string | the computer it is for — the path's, and signed with the rest |
| `deviceId` | string | |
| `name` | string | one of the registry below; at most 64 characters (Rules) |
| `args` | object? | typed per command; absent when there are none — the database keeps no empty object. The rules cap each string value at 64 KB; a name is 1–32 ASCII letters; a value is a string, number or boolean, except `inputs` and `answers`, a node of such values and nothing deeper. How many there are is not capped |
| `issuedAt`, `expiresAt` | number | `expiresAt` ≤ `issuedAt` + 5 min; `issuedAt` within a minute of the server's clock |
| `signature` | string | ECDSA P-256 (DER, base64) by the device's key over the command's other fields as canonical JSON (RFC 8785); at most 512 characters. The rules take no field but these seven |

A computer's daemon reads only its own `/commands/{macId}` and runs a command only if its device is trusted here (Trust)
and still in `/devices`, the signature verifies with the key it was trusted by, it has not expired, its `expiresAt` is at most 5 minutes after its `issuedAt` and its id was not
run before (ids are remembered for 10 minutes, across restarts). It writes the `running` (or `rejected`) result first
and only then deletes the command: while that write fails, the command stays and is tried again. What a watched
terminal sends as it is used (`agentInput`, `agentKeys`, `agentScroll`, `screenWatch`), and `askAnswer`, get no `running`: they run as soon
as they are verified, and their `done` or `failed` is written right after. The first three run in the order they were written,
one session's one after another. The daemon takes a command from the event stream itself, and hears there which devices
are left; it asks the database only while that stream is down. The signed text is the command without `signature`, as RFC 8785 JSON: keys sorted, no spaces, and
`args` always in it — `{}` when there are none.

The phone listens to `/results/{commandId}` from before it writes the command, and waits 30 s for the daemon to mark it
`running` or end it. One not taken by then — its computer is off — is
withdrawn: the phone deletes it, so a computer that comes back within its 5 minutes does not run a command the phone
already reported as unanswered (and maybe sent again). A daemon that took it as it was withdrawn still marks it
`running` and runs it; the phone waits 5 s more for that before calling it unanswered. A command whose write did
not reach the server in 15 s is withdrawn the same way, the delete queued after the write.

`newSession`, `agentStart` and `netbirdLogin` start something on the computer or sign it in: the phone runs them only after its owner
confirms with biometrics or the screen lock (a phone with neither runs them as before). The daemon cannot tell; it is
the phone's guard against someone else holding it unlocked. `runAction` asks nothing per run — the owner read the card
and pressed Run — but is sent only from a phone with a secure lock screen (the keys a phone keeps in its keystore need
one); on a phone without one the card says so instead of Run.

`args` are strings, except `runAction`'s `inputs`, an object of strings, and `askAnswer`'s `answers`, a list of them; the
signed text holds them nested, keys sorted at every level.

| `name` | `args` | Does | `output` |
|---|---|---|---|
| `continue` | `sessionId` | types `continue` into the session | |
| `retry` | `sessionId` | the same, after a failure | |
| `interrupt` | `sessionId` | Esc: stops the turn, the session stays | |
| `send` | `sessionId`, `text?`, `uploadIds?` | types the message into the session and submits it; `uploadIds`: the photos and files sent with it (`/uploads`, as `tell` takes them), each stored on the computer and added as its `[attached file <name>: <path>]` line, and then `text` may be absent. Over the socket, `attachments` (what `upload` answered) instead | |
| `switchAlias` | `sessionId`, `alias` | moves the agent's work to another alias of its computer: a new agent in its folder goes on from a handover, the old one closes (Moving an agent) | JSON: `{ sessionId }`, the new agent |
| `newSession` | `alias`, `cwd`, `text?`, `permissionMode?` | a tmux window in `cwd` running Claude Code under the alias, in that permission mode (Permission mode); `text` is its first message, also when it starts with `-` | the session's pane |
| `listSessions` | — | checks every known session, rewrites `/live` | how many |
| `peek` | `sessionId` | | the pane's last 40 lines |
| `history` | `sessionId`, `before?` or `after?`, `limit?` | | JSON: `{ messages: [{ id, role, text, at }], before?, after? }` |
| `slashCommands` | `sessionId` | | JSON: `{ commands: [{ name, description, args?, source, dialog? }] }` — what may follow `/` in the session's chat (below) |
| `gitStatus` | `sessionId` | `git status` in its folder | `main · clean · 2 ahead` |
| `runTests` | `sessionId` | asks the session to run the project's tests | |
| `deviceRename` | `name`, or `deviceId`, `name` | a computer's own name (no `deviceId`), or a phone's (Rename); a name that breaks Names is `failed` with the reason | the new name |
| `deviceUnpair` | `deviceId` | removes a phone and its inbox (Remove) | |
| `deviceForget` | `macId` | forgets a computer, all it has in the database (Remove); `failed` for itself, one seen in the last 11 minutes, or one the database has nothing of | |
| `netbirdLogin` | — | connects NetBird, signing in when it must | NetBird's status |
| `macStatus` | — | | CPU, memory, disk, uptime, the daemon |
| `tell` | `text?`, `taskId?`, `profile?`, `replyToId?`, `replyToText?`, `replyToAuthor?`, `replyToTaskId?`, `uploadIds?` | the owner's words to Otto (Otto's computer only), in the chat of `profile` (The chat → Profiles), answering the message `replyToId` when given — The chat → Replies; `uploadIds`: the photos and files sent with them (`/uploads`), and then `text` may be absent | the message's id |
| `ottoHistory` | `before?`, `limit?`, `taskId?` | | JSON: a page of the chat (Otto) |
| `ottoInterrupt` | — | stops Otto's turn | |
| `ottoRenew` | — | renews Otto's session after its handoff | |
| `ottoStatus` | — | | one line on Otto |
| `runAction` | `actionId`, `digest`, `inputs?` | runs an action card (below); `inputs`: `{ inputId: value }` | |
| `declineAction` | `actionId` | closes an action card unrun | |
| `addTodo` | `text` | a todo in the vault's inbox (`00 Inbox/Inbox.md`), committed and pushed | |
| `agreementSet` | `topic`, `on?` | an agreement between managers (`/agreements`): `topic` `phoneTests` or `heavyBuilds`, `on` a computer's id or name, or `own` for heavy builds; absent or empty takes it back. Any computer's daemon writes it | how it reads: "Phone tests run on Amber Otter" |
| `transcribe` | `audioId`, `sessionId?` | the recording (`/audio`) through whisper.cpp in Azerbaijani, its prompt the names of the projects and the trade's English words; the recording deleted | the text |
| `tts` | `sessionId`, `messageId` | reads one of the session's messages aloud, in Azerbaijani — a `history` message's `id` | JSON: `{ mime, durationMs, data }` |
| `deviceAdd` | `deviceId`, `publicKey`, `name`, `platform` | adds a desktop as a device, from its QR (Pairing → A desktop with no daemon) | the name |
| `askAnswer` | `askId`, and `optionId`, `text` or `answers` | answers an open ask of this computer (`/asks`): `optionId` one of its options, `text` the owner's own words, `answers` one string per question | |
| `agentStart`, `agentAnswer`, `agentClear`, `agentClose`, `agentRename`, `agentKeys`, `agentInput`, `agentAttach`, `agentScroll`, `agentType`, `archiveSearch`, `archiveOpen`, `screenWatch`, `hubsList`, `foldersList` | | the manager's commands — The manager → Commands | |

The commands that type need the session in tmux or in Claude Code's background (`/live`'s `tmux`), idle for `send`,
`continue` and `runTests`, and its window showing it; otherwise they are `failed` with the reason. `history` reads the transcript: `role` is `user`, `assistant`, `tool` (a tool call: its
name and input, shortened to 400 characters) or `command` (what a slash command printed, its colours taken out), a
reply from the phone to a `Stop` as `user`, a slash command typed — at the terminal or from the phone — as `user`
with its line (`/compact keep the plan`), any other message shortened to 4,000. A phone that knows no `command`
leaves it out. A page counts the messages read, not the tool calls: it is the `limit` (at most 100, 30 by
default) `user` and `assistant` messages before the message `before`, with the tool calls among them and after them,
the newest last — a turn of a hundred commands is one page, not four. A page holds at most 400 tool calls: past them
it ends there, and the next goes on. `before` in the output is the page's first message when older ones are left.
With `after` instead of `before`, the page is what came after that message — all of it, and the output's `after`
names the message it follows; when more came than a page holds, or the message is not in the transcript, it is the
newest page with no `after`, and the phone replaces what it held with it. `archiveOpen` pages a closed agent's chat
the same way. `limit`, here and in `ottoHistory` and `archiveOpen`, is a number written as a string (`"20"`);
anything else is `failed`.

**Slash commands.** The phone sends one as any message, `send` with `text` `/compact keep the plan`: the session
takes it as typed. `slashCommands` is the menu for the session: `name` without the `/` (`compact`, `git:sync`,
`android-cli:android-cli`), `description` one line, `args` what follows the name as its file hints it (`<model>`,
`[instructions]`), `source` `builtin` (Claude Code's own that work from the phone — none that ends the session or
belongs to the terminal), `skill` or `command` (the `skills` and `commands` of the alias's config directory, and the
project's `.claude/skills` and `.claude/commands` in the session's folder and those above it up to the repo's top, the
project's over the alias's), or `plugin` (the skills and commands of the plugins the alias's settings enable, the
project's settings over them, named `plugin:name`); a skill marked `user-invocable: false` is left out. `dialog`:
typed bare, it opens a dialog in the terminal, which keys answer (`agentKeys`, `screenWatch`) and `interrupt` closes;
with `args` it does not (`/model opus`). The built-in ones come first, then the rest by name; at most 300.

`tts` (phase 7c) speaks the message as the transcript holds it, not as `history` shortened it: its markdown taken
out, code blocks and links left out, numbers in Azerbaijani words, the trade's English words as they are said (a
lexicon on the computer), at most 6,000 characters — about six minutes. The voice is Azure's `az-AZ` with a key on the
computer, else Meta's MMS-TTS offline. The output is AAC in MPEG-4 at 32 kbit/s — what both phones play, as they
record it for `transcribe`; Android plays Ogg Opus only from version 10 and iOS not at all: `mime` `audio/mp4`,
`durationMs` its length, `data` the file as base64 — about 2 MB at most. It travels in the result, which the phone
deletes once read; the phone plays it and keeps nothing.

The same commands run from this computer's local socket (`~/.config/otto/daemon.sock`, mode `0600`: the local user, like the
`secret` and `tool` ops) with no device and no signature — `{"op":"command","name":"continue","args":{"sessionId":"…"}}`,
`args` optional, answered `{"reply":"done","message":"…"}` with the command's `output`, or `sent`, `interrupted`,
`renewing`, `run`, `declined`, `added` or `done` when it prints nothing, else `{"reply":"error","message":"…"}`.
`transcribe`, `deviceAdd` `agentAttach` and a `tell` or `send` with `uploadIds` need a paired phone and are refused there. The
desktop's files go with `send` as `attachments` — what `upload` answered, an array, read on this computer and never
relayed: each becomes its `[attached file <name>: <path>]` line, which names this computer (`, on the Mac <name>`)
when the agent runs on another (`macId`). Only `send` takes them.
`otto command <name> --arg key=value` is its client.

### `/audio/{macId}/{audioId}` — `audio/`

| Field | Type | |
|---|---|---|
| `deviceId` | string | the phone that recorded it — the `transcribe` command's own |
| `mime` | string | `audio/mp4` (AAC, what Android and iOS record) or `audio/ogg` (Opus) |
| `data` | string | the file, base64; at most 4,000,000 characters (about 3 MB) |
| `durationMs` | number | at most 10 min; the phone stops at 5 |
| `createdAt` | number | within a minute of the server's clock |

A long message spoken for the computer to write down (phase 7b): the phone's own recognizer stops at a pause and misses
the projects' names. A recording travels in one node — the Spark plan has no Storage bucket, and AAC at 32 kbit/s is
about 1.2 MB for 5 minutes. The phone writes it, then a `transcribe` command naming it; the daemon reads it once and
deletes it, whatever comes of it, and takes it only from the command's own device. The phone withdraws the recording
with a command no computer took. `sessionId`, when there is one, puts that session's project first in the prompt.

### `/uploads/{macId}/{uploadId}`

A photo or a file the phone sends with a message or into a terminal: it writes the node, then a `tell`, a `send` or an `agentAttach` naming it in `uploadIds` — one
string, the ids separated by commas, at most 4, each of ASCII letters, digits, `-` and `_`. The daemon reads each once
and deletes it, whether it could keep it or not, and takes it only from the command's own device (another's stays, and
the command is `failed`). It stores it on the computer, under `~/.cache/otto-work/attachments/<date>/`, and adds a line
with its name and path to the message, or pastes the path into the terminal. A node with `chunkCount` is a file, any other a photo.

| Field | Type | |
|---|---|---|
| `deviceId` | string | the phone that sends it |
| `name`, `mime` | string | at most 200 and 100 characters |
| `data` | string? | a photo (`image/jpeg`, `png`, `webp` or `heic`): base64, at most 4,000,000 characters |
| `size`, `chunkCount`, `sha256` | ? | a file: at most 20 MB, in `chunkCount` chunks of 256 KiB, its checksum in lowercase hex |
| `chunks/{000…079}` | string? | a file's chunks, base64, written after the node |
| `createdAt` | number | within a minute of the server's clock when the node is made |
| `lastChunkAt` | number? | a file: the phone sets it as it sends chunks, within a minute of the server's clock; what the sweep goes by (Lifetimes) |

### `/results/{commandId}` — `results/`

`{ state: running | done | failed | rejected, output?, error?, updatedAt }`. `rejected`: never run (a device not
paired, a bad signature, expired, run before); `failed`: run, and it did not work. A `done` or `failed` result the
database does not take is kept on the computer and written again with a growing wait, across restarts, for up to a
day; the command is not run again. So it may arrive after the phone stopped waiting. The phone that issued the
command waits for it here; nothing is pushed. The phone keeps every page of `history` it read, per session, and opens a
chat with it at once; it asks `history` with `after` (its last message kept) when the chat opens, when its session
changes, and on a push about the session (an ask, a note, a turn ended) once the notification is up — so a chat opened
from a notification already holds what the agent wrote.

## Otto — the assistant

Otto is one Claude Code session on a computer whose `~/.config/otto/assistant.json` says so (`otto assistant
enable`): `{ "alias", "cwd"?, "model"? }`, by default the vault and Opus. Each computer may have its own (below). Its daemon runs it as `claude -p` in
stream-json mode on the owner's subscription, feeds it the owner's words and the workers' events, and delivers its
answers to the phone as inbox messages of kind `otto`. Its tool calls come to the daemon first
(`--permission-prompt-tool stdio`): reading, searching, Otto's own tools and the vault pass (not what could run later: its
scripts and its git, Claude Code, MCP and Obsidian settings; of `otto`'s commands, only those that show something); the
rest becomes a `permission` ask on the phone, `project: "Otto"`. Otto's own session sends no hooks' messages: its hooks carry
`OTTO_ROLE=assistant` and the daemon answers them with nothing.

macOS keeps a program launchd runs out of `~/Documents`, where the vault lives, so the session runs in a tmux window
— the terminal's permissions — through `otto assistant host`, which carries its stdin and stdout to the daemon over
the socket. With no tmux server, the daemon runs it itself: it then reaches the vault only with Full Disk Access.

The session is renewed at 04:00 daily and when half its context is used: Otto first writes its handoff
(`05 Workbench/assistant/state.md` and the day's journal), and the new session's system prompt carries the vault's
`.agents/otto.md` and that state.

### One per computer

A computer has at most one Otto, and any number of computers may have one — the owner's home Otto, and a local one
on another (A local Otto, below). Each keeps its own chat, tasks and cards;
"Otto's computer" in this document is the computer of the Otto concerned. What a computer sends to an Otto goes:

1. with a task, to the computer that keeps it, `/tasks/{taskId}/macId` — so a worker started on a computer with its own
   Otto still reports (its hooks, notices and files) to the Otto that started it;
2. else to the computer's own Otto;
3. else, on a computer with none — or whose Otto is a local one — to the one that wrote `/assistant` last: the newest
   `updatedAt` among its children and its own fields, a `local` child never.

What the phone sends goes under `/commands/{macId}` of the Otto it means: `tell` in a task's thread, to that task's
`macId`.

### `/assistant/{macId}` — `assistant/`

Written by that computer's daemon. For one release the daemon writes the same fields on `/assistant` itself too, in the
same patch (never a put, which would remove the other computers' children): app builds from before one Otto per computer
read them there, and see whichever Otto wrote last. A reader takes `/assistant/{macId}` first, and `/assistant`'s own
fields only for the computer they name when it has no child (an older daemon, whose put also removes the children until
each is written again). A daemon with no Otto removes what an earlier one of its computer wrote, when it starts;
forgetting the computer removes it (Remove).

| Field | Type | |
|---|---|---|
| `macId`, `mac`, `alias` | string | where it runs, under which account |
| `state` | `starting` \| `idle` \| `working` \| `waiting` \| `stopped` | `waiting`: on a permission the owner is asked for |
| `sessionId`, `model` | string? | |
| `effort` | string? | the effort the session started with (`low` … `max`) |
| `tokens` | number? | tokens the session has spent so far, counted as `/live`'s `tokens`, from its stream; a renewed session starts at 0 |
| `context` | number? | 0–100, of the context window |
| `lastLine` | string? | while `working`: the tool it calls, shortened |
| `typing` | bool? | Otto writes an answer to the owner now (the app's typing dots): from the owner's message on until an answer lands, again while that turn goes on after it, never once the turn ended; a turn on events shows none. Left out when `false` |
| `window` | bool? | it runs in a window of its own (`"mode": "tui"`): `screenWatch`, `agentInput`, `agentKeys` and `agentScroll` take its `sessionId` as an agent's, and `/screens` holds its screen (The screen). A reader that finds it shows that screen for the chat. Left out when `false` |
| `local` | bool? | a local Otto (below): the node holds `macId`, `mac`, `alias`, `state`, `model`, `context`, `effort` and `updatedAt` only, and its daemon never writes `/assistant`'s own fields. Left out when `false` |
| `updatedAt` | number | |

### A local Otto

`otto assistant enable --local` (`"local": true` in `assistant.json`) makes a computer's Otto its own alone — the work
Mac's, beside the owner's home Otto. It runs as any Otto does, in that computer's cmux (`otto dashboard`, `otto chat`),
and nothing of what it or its workers say leaves the computer:

- Its chat goes to no inbox: no `kind: otto` message, no `failure` of its own session. The phone gets a push with a
  status and no words — `title` the computer's name, `body` `Finished`, `Asks permission`, `Failed: …` (Push → A
  status alone). Its words are read and written only on its computer: `otto chat`, and the desktop app over the
  socket (`tell` with `source` `terminal` or `desktop`).
- Its permissions wait at the terminal (`otto chat`, or its window's own dialog), never as an ask; the phone is told it
  waits. A secret's approval (`otto secret run`) still waits for the phone, as on every computer.
- `/assistant/{macId}` holds its state alone (`local: true`); `/assistant`'s own fields stay the home Otto's, and a
  local Otto that starts removes them when its computer wrote them before.
- Its tasks are kept in its daemon's store only — no `/tasks`, so no other computer routes to it. Its workers'
  sessions are not in `/live` or `/archive`, ask nothing of the phone (a status push, and their terminal decides), and
  the phone's or another computer's `history`, `tts`, `peek`, `screenWatch` and `gitStatus` of one are refused. A file
  it or its workers hand the owner stays on the computer: its card in the chat, no `/files`.
- The phone's and other computers' `tell`, `ottoHistory`, `ottoStatus`, `ottoInterrupt` and `ottoRenew` for that
  computer are rejected; so are its own `action_request`, `agreement_set`, `relay_report`, and `worker_start`,
  `agent_route`, `agent_open` and `agent_move` on another computer.

Everything else on that computer goes on as on one with no Otto: an ordinary session's asks, questions and stops go to
the phone, `otto send` and the daemon's notices go to the home Otto (routing 3 above), and the home Otto's tasks on it
report to the home Otto by their `macId`. Words a daemon from before local Ottos relays to it are passed on to the home
Otto. The app shows a local Otto's state among the computers, never as the Otto it chats with.

### The chat

Every message of the chat is kept on Otto's computer, in `~/.config/otto/assistant/chat.jsonl`, with a time-ordered id
(`<ms, 13 digits>-<counter, 4>`); the database only carries it to the phones.

- **The owner to Otto** — from the phone the command `tell` (`text`, `taskId?`), whose output is the message's id;
  from the terminal `otto chat`, from another computer `otto send` (through `/relay`). A message not from the phone is
  also delivered to the phones, `role: "owner"`, titled `You · <place>`.
- **Otto to the owner** — each of its answers is an inbox message, `kind: "otto"`, `role: "assistant"`, with
  `messageId` and the `taskId` of the turn it answers; the turn's last one is pushed when the turn ends, titled
  with its task's title (none in the chat itself), the rest are delivered without a push. A push is for what the owner would not see
  otherwise: a turn that answers the owner's own words (or the daemon's handoff) ending less than 2 minutes after the
  owner's last message, from any place, is not pushed — they are in the chat, reading it as it comes — nor is a
  `task_post` or a file Otto hands meanwhile. A turn with an answer to an event is always pushed. Its answers to an
  event are in the main chat: no `taskId`, and `aboutTaskId` the event's task.
- **Events** — what the daemon tells Otto (a worker finished, asks, failed) is delivered too, `role: "event"`, no
  push: the task's thread shows it. An event of a task carries both `taskId` and `aboutTaskId`.
- **Action cards** — a card Otto put up is an `event` message too, with its `actionId`: the card's place in the
  thread. Its `text` names the card and the computer, for when the node is gone. A card of a task carries both `taskId`
  and `aboutTaskId`.
- **Files** — a file handed to the owner (`/files`, below) is an `assistant` message with its `file`, pushed (one
  Otto hands as it answers the owner in the chat, as its answer: not), titled with its task's title (none in the chat itself); its `text` is one line — `📎 <name> (<size>)`, then ` — <title>` when there is one —
  for a phone that does not know `file`, and the push's body. A file of a task carries both `taskId` and
  `aboutTaskId`.
- **History** — the command `ottoHistory` (`before?`, `limit?` up to 200, `taskId?`) answers
  `{ messages: [{ id, role, text, taskId?, aboutTaskId?, profile?, source?, actionId?, file?, replyTo?, say?, at }], before? }`, oldest first; `before` is the page's first id
  when older ones are left. A phone backfills from it once, and keeps the whole text history itself.
- **Replies** — the owner may answer one message of the chat, Otto's, a worker's, an event or their own, whole or
  the part they selected: `tell` carries it as `replyToId` (the message's id), `replyToText` (the words quoted),
  `replyToAuthor` and, when the message belongs to a task (its `aboutTaskId`, else its `taskId`), `replyToTaskId`.
  The owner's message then carries `replyTo` — `{ messageId, text, author, taskId? }` — in the archive, its inbox
  message, `ottoHistory` and the socket's chat stream; the apps draw the quote above the words and scroll to
  `messageId` when it is tapped. `text` is at most 280 characters (the daemon cuts a longer one, ending it with `…`);
  `author` is `owner`, `otto`, `worker` (a worker's report or last message) or `event` (the daemon's own line), and
  an app shows a value it does not know as a message. Otto reads the reply as a line before the owner's words —
  `[reply to your message <id>, of task <id> «<title>»: «<text>»]` (`your` for Otto's own, else `the owner's own`,
  `a worker's`, `the daemon's`) — and the first `worker_send` of that turn to a worker of the reply's task or of the
  thread it was written in starts with `[the owner replies to «<text>»]`, unless Otto's words already quote it. A `tell` without them, from an older app, is a
  message as before; an older daemon ignores them and Otto gets the words alone.
- **Profiles** — the owner's profiles, `personal` and `work`, are views of one Otto, not a filter: every app shows
  every task, tagged with its profile (`/tasks` → `profile`), and each profile has its own chat with Otto — the main
  chat split by profile, one session behind both. `personal` is the main chat as it was: a message without a
  `profile` belongs to it, old ones included. `tell` carries `profile` for a message written in a profile's chat (no
  `taskId`); the archive, the inbox message, `ottoHistory` and the socket's chat stream carry it when it is not
  `personal`. Otto reads `[the owner, from <place>, in the Work chat]` (nothing more for `personal`), and the
  answers of a turn go to the chat it answers: an owner's turn, the chat they wrote in; an event's, the profile of the
  event's task; anything else, `personal`. A message in a task's thread carries no `profile` — the thread is the
  task's, in every profile. `task_create` takes `profile`; without it, the profile of the chat the turn answers, else
  `personal`.
- `ottoInterrupt` stops Otto's turn; `ottoRenew` renews the session; `ottoStatus` answers one line.

### `/tasks/{taskId}` — `tasks/`

| Field | Type | |
|---|---|---|
| `macId` | string? | the computer whose Otto keeps the task; absent only on one an older daemon wrote and has not rewritten |
| `title` | string | the card's title |
| `project` | string? | as the vault's hub names it |
| `state` | `queued` \| `running` \| `waiting` \| `done` \| `failed` | `waiting` is derived — below |
| `summary` | string? | Otto's one line on where it stands |
| `waitingOn` | string? | Otto's one line on what it needs from the owner ("which branch the release goes from"); set while it waits on the owner |
| `workers` | object? | `{ sessionId: { macId, alias, project, state, lastLine?, typing? } }` — `state` as `/live`'s; `typing: true` while the worker's turn runs (the typing dots in the task's thread), left out otherwise; only for workers on Otto's own computer, as another relays its workers' turn ends, not their starts |
| `workbench` | string? | the vault's task directory, for a task that has one |
| `profile` | string? | the owner's profile the task belongs to — `personal` (also when absent) or `work`; a tag on the task in every app, never a filter (The chat → Profiles) |
| `work` | bool? | written by daemons before profiles: `true` reads as `profile: work`; never written now — a task rewritten carries `profile` |
| `createdAt`, `updatedAt` | number | |

The daemon derives `waiting`: a task Otto has not queued or closed (`running` or `waiting`) is `waiting` while its
`waitingOn` is set, any of its workers waits (`/live`'s `waiting`) or an ask of the task is open, and `running`
otherwise — so a worker's change never hides a question Otto put to the owner. Otto sets `waitingOn` with
`task_update` (`state: waiting` without it sets a default line); an empty `waitingOn`, or `running`, `queued`,
`done` or `failed`, clears it. The owner's message in the thread of a waiting task reaches Otto with the line, so it
clears it once answered.

A worker is a Claude Code session Otto started (`worker_start`) in a tmux window, with `OTTO_TASK=<taskId>` in its
environment, which its hooks carry. The daemon starts it with a session id of its own (`--session-id`) and links it to
the task, which then runs, as soon as its Claude Code runs in the window (`state: idle` until a hook says more; on
another computer by a relayed `event` `SessionStart`) — a worker held at a start-up menu is in `workers` already, and
one whose Claude Code exits before its session starts is left there `failed` (relayed as `event` `NeverStarted`). Its `Stop`, `StopFailure`,
`PermissionRequest` and `SessionEnd` go to Otto as events — on another computer through `/relay` — and its `Stop`
sends no reply ask to the phone and its notifications no inbox message: Otto answers it, or asks the owner. Its
permission prompts still reach the phone as asks. A worker working that takes no step — no hook, nothing new in its
transcript, no token streamed — for the computer's `workerSilentMinutes` (15) is told to Otto once, with its screen;
time inside a shell command its turn waits on, or while it holds a lease, is not counted.

### `/actions/{actionId}` — `actions/`

An action card is something Otto asks the owner to run on a computer: what it is for, exactly what runs, the inputs it
takes and a Run button. The computer's daemon writes the card and runs it; the owner only reads it, and runs or declines it
with a signed command.

| Field | Type | |
|---|---|---|
| `macId`, `mac` | string | the computer it runs on, and its name then |
| `taskId` | string? | the task whose thread shows it |
| `title` | string | at most 80 characters |
| `purpose` | string | Otto's words on what it is for, markdown, at most 1,000 characters |
| `kind` | `command` | `builtin` — the daemon's own code — comes with the sealed input |
| `run` | object | what runs, as the daemon resolved it — below |
| `inputs` | array? | at most 5: `[{ id, label, kind: text \| choice, placeholder?, options? }]` — `options` (2–6) for a `choice`; a label, placeholder or option at most 80 characters |
| `digest` | string | the card's digest, lowercase hex — below |
| `state` | `open` \| `running` \| `done` \| `failed` \| `declined` \| `expired` | |
| `result` | `{ exitCode?, output?, error?, at }`? | once it ran, or why it did not: `output` is the last 8 KB of stdout and stderr together; `error` the daemon's reason (it did not start, it was killed) |
| `createdAt`, `expiresAt`, `updatedAt` | number | `expiresAt`: 30 minutes after `createdAt` unless Otto asked for longer, at most 24 h |
| `kid` | string? | the `kid` of the computer's keys that signed it (A computer's keys) |
| `signature` | string? | the computer's signature — below; with `kid`, absent from a card made by a daemon without keys |

`run` is `{ program, args?, cwd, script? }`:

- `program` — the file that runs, found by the daemon: a bare name on its `PATH` (`/usr/bin`, `/bin`, `/usr/sbin`,
  `/sbin`, `/opt/homebrew/bin`, `/usr/local/bin`), else the path Otto gave. A path in the home folder is written
  with `~`.
- `args` — `[{ value } | { input }]`, at most 64, each one whole argument: a `value` as it stands (at most 4,000
  bytes; a leading `~/` is the home folder), an `input` the value the owner gave it. No shell reads them.
- `cwd` — the folder it runs in, `~` by default.
- `script` — `{ sha256, text }` when the program is a script (a text file starting `#!`, at most 64 KB): its text
  when the card was made. The daemon keeps that copy and runs it, so a change to the file after the card was made
  changes nothing.

Every input also reaches the program as `OTTO_INPUT_<ID>` (the id upper-cased). The rest of its environment is fixed:
`HOME`, `USER`, `LOGNAME`, `TMPDIR`, `LANG=en_US.UTF-8`, the `PATH` above and `OTTO_ACTION` (the card's id). Its
stdin is closed; it runs as the daemon's child, not in tmux, and is killed with what it started after 10 minutes.

**The digest** is the SHA-256 of `{ kind, macId, run, inputs }` — `inputs` left out when there are none — as RFC
8785 JSON, taken from the card as it stands. The phone computes it from the card it shows and signs it into
`runAction`; the daemon runs the card only when it equals its own, so the run is the one the owner read.

**The signature** is ECDSA P-256 with SHA-256 (DER, base64) by the `sign` key of the computer whose card it is, over the
card without `state`, `result`, `updatedAt` and `signature`, as RFC 8785 JSON: what the computer wrote when it made the
card, its `kid` included; what changes as it runs is not signed. The computer that makes the card signs it — a card for
another computer is signed there, not by Otto's. Empty `inputs` and `args` and a missing `taskId` are left out, as for
the `digest`. A field added to cards later is signed too, and a phone that does not know it shows the card as forged:
add one only with the app that knows it, out before the computer that writes it.

**What the phone shows.** It checks each card against its pin for the card's `macId` — never against `/macs`:

- **verified** — the card's `kid` is the pin's and its signature verifies with the pin's `sign` key: the card shows
  its inputs and Run (Run on a phone with a secure lock screen, as below);
- **no pin** — the phone has not paired at that computer since the computer has keys: pair again there to trust its cards;
- **another key** — the card's `kid` is not the pin's: the computer's keys changed (`otto seal rotate`) or the card is not
  the computer's; pair again at that computer;
- **unsigned** — no `kid` or `signature`: the computer had no keys it could read (`otto seal show` there says why);
- **forged** — the `kid` is the pin's, but the signature does not verify: the card did not come from that computer.

Every card but a verified one shows what runs and its purpose, with Decline, but no inputs and no Run — a card
nobody can vouch for asks the owner for nothing. The daemon checks a run as before (Running one): the signature
guards what the phone shows, the digest and the device's signature what the computer runs.

**Making one.** `otto action post <file.json>` at the terminal does: the file holds `action_request`'s arguments (`title`, `purpose`, `mac?` by name or id — Otto's computer by default —,
`taskId?`, `program`, `args?` as strings or `{ input }`, `cwd?`, `inputs?`, `minutes?`). Otto itself has no tool
for it. The daemon refuses a card that breaks a limit above; an
input id that is not `[a-z][a-z0-9_]*` (at most 32) or not unique; an `{ input }` naming no input; a text input whose
label, id or placeholder reads like a secret — a password, passphrase, passcode, PIN, token, key, secret, OTP, 2FA or
credential: a secret is never typed into a card; a program that is not an executable file, or a `cwd` that is not a
folder, or either under `~/Documents` (launchd keeps the daemon out of it); a script over 64 KB or not UTF-8; a sixth
open card on the computer. For another computer, Otto's daemon checks what it can and relays the card (`kind: action`, below);
that computer's daemon checks the rest and writes the node, or tells Otto why not. Either way Otto's daemon puts the card's
message into the chat (The chat) and answers with its `actionId`. The computer whose card it is pushes `action` and keeps
the card in `~/.config/otto/actions/`.

**Running one.** `runAction` (`actionId`, `digest`, `inputs?`) is run like any command — paired device, signature,
not expired, not run before — and then only for an `open` card of this computer before its `expiresAt`, whose digest
equals, with a value for every input and none other: a text up to 2,000 characters, a choice one of its options. The
card goes `running`, then `done` (exit 0) or `failed` (another exit, killed, or not started); a card runs once.
`declineAction` closes an open card as `declined`; one not run by `expiresAt` is `expired`; one running when its
daemon stops is `failed` when it starts again. The command's own result is `done` once the card is taken, `failed`
with the reason otherwise — the run's outcome is on the card. Each end goes to Otto as an event in the card's task's
thread — through `/relay` from another computer (a `Notice` with the `actionId`) — with the exit code and the output's last
lines. A task is `waiting` while a card Otto made for it has not ended, as with an open ask.

### `/files/{fileId}` — `files/`

A file Otto, a worker or any session on a computer hands the owner — a report, a proposal, a spec — to read on the phone
without opening it on the computer. The computer's daemon keeps its own copy in Otto's cache
(`~/.cache/otto-work/outgoing/<date>/`, until the owner cleans it: `otto cache clean`), writes this node and the
file's bytes under `/fileData/{fileId}`, then the chat message that carries it (The chat, Files). The phone that
opens the card reads the node and every chunk, checks the size and `sha256`, saves the file on the device, and only
then deletes both — delivered is removed; its card then opens the device's copy. Nothing else reads them.

| Field | Type | |
|---|---|---|
| `macId`, `mac` | string | the computer it comes from, whose cache keeps it, and its name then |
| `name` | string | the file's name, no folder |
| `mime` | string | from its extension — `text/markdown`, `text/plain`, `application/pdf`, `image/png`, … — `application/octet-stream` when unknown |
| `size` | number | bytes, at most 20 MB (20,971,520) |
| `sha256` | string | of the whole file, lowercase hex |
| `chunks` | number | how many chunks `/fileData/{fileId}` holds: `0` … `chunks - 1` |
| `title` | string? | the sender's line on what it is, at most 200 characters |
| `taskId` | string? | the task whose thread shows it |
| `createdAt`, `expiresAt` | number | `expiresAt` 14 days after `createdAt` |

`/fileData/{fileId}/{index}` is a string: the file's bytes from `index × 524,288` on, at most 524,288 of them, as
standard base64 (at most 699,052 characters). The phone reads each chunk by its own path (`fileData/{fileId}/0`, …) —
the database takes keys `0`, `1`, … for an array.

The chat message's `file` is `{ fileId, name, mime, size, title?, path? }`: what the card shows before the node is
read and after it is gone, and `path` the computer's copy (`~/.cache/otto-work/outgoing/…`, `~` for the home folder) — where the file still is
once the node expired or another phone took it. The same `file` is in the chat's history (`ottoHistory`) and the
desktop app's chat.

A file is refused, and never written, when it is over the size, empty, or named like a secret: `.env` and
`.env.*`, a private key or keystore (`id_rsa`, `*.pem`, `*.key`, `*.p12`, `*.pfx`, `*.jks`, `*.keystore`, `*.p8`,
`*.ppk`, `*.kdbx`), a credentials file (`.netrc`, `.npmrc`, `.pypirc`, `.git-credentials`, `.pgpass`), a name with
the word `secret`, `token`, `credential`, `password`, `apikey`, `api key`, `private key` or `service account` in it,
anything under `~/.ssh`, `~/.gnupg`, `~/.aws`, `~/.docker`, `~/.kube`, `~/.config/otto`, `~/.config/tokens`,
`~/.config/gcloud`, `~/.config/gh`, `~/Library/Keychains`; or holding a PEM private key. A daemon logs a file's name, size and id — never its contents. A file is data for the owner: no
side reads it as instructions.

When the Otto concerned (Otto → One per computer) is not this computer's, its daemon writes the node and the chunks
itself and relays the message to that Otto's computer (`/relay`, `kind: file`), which archives and delivers it.

### `/relay/{macId}/{relayId}` — `relay/`

Written and deleted by daemons only — the service account; the rules give the owner nothing here.

| Field | Type | |
|---|---|---|
| `kind` | `tell` \| `report` \| `start` \| `event` \| `action` \| `file` \| `agent` \| `command` \| `result` | `tell`: the owner's words to Otto; `report`: Otto to a computer; `start`: a worker to start there; `event`: a worker's hook, or the daemon's own notice, to Otto's computer; `action`: an action card to make there; `file`: a file handed to the owner there, written to `/files` already, for Otto's computer to put in the chat; `agent`: an `agentStart` another computer was asked to run for this one (`macId`); `command`: a command a computer's desktop sent for this one; `result`: its answer, to the sender (`local.md` → The command relay) |
| `fromMacId`, `fromMac` | string | |
| `text` | string | the words; for `start` the worker's first message; for `event` the detail (its last message, the error, the permission), or the notice; for `action` the card as Otto asked for it, `action_request`'s arguments as JSON; for `agent` `agentStart`'s args without `macId`, as JSON; for `command` `{ id, name, args?, expiresAt }` as JSON — `id` made by the sender, `args` without `macId`, `expiresAt` at most 5 minutes after `createdAt`; for `result` `{ id, state: done \| failed \| rejected, output?, error? }` as JSON |
| `sessionId` | string? | `tell`: the session `otto send` ran in, which a report comes back to; `report`: that session; `event`: the worker |
| `taskId` | string? | |
| `attachments` | array? | `[{ name, kind: apk \| text, release?, packageName?, data? }]` — an APK as its App Distribution release, a text file up to 64 KB inline |
| `cwd`, `alias`, `worktree` | string? | `start`: the folder, the account, a branch for a worktree of it |
| `load`, `by` | string? | `start`: what the worker will hold (`light` \| `normal` \| `heavy`, absent normal) and `owner` when the owner asked for it (The manager → Load) |
| `event`, `state`, `project` | string? | `event`: the hook, the worker's state after it (`/live`'s), its project — or `Notice`, alone |
| `actionId` | string? | `action`: the card's id, made by Otto's daemon; a `Notice`: the card whose end, or refusal, it tells |
| `file` | object? | `file`: the chat message's `file` (`/files`); `text` is then the message's text, and `project` the session's that sent it |
| `createdAt` | number | |
| `id`, `toMacId` | string | its own id, and the computer it is for: both signed |
| `signature` | string | ECDSA P-256 (DER, base64) by the sender's `sign` key (A computer's keys) over the other fields as RFC 8785 JSON |

**A relay is taken only from a computer trusted here** (Trust), signed with the key it is trusted by, for this computer
(`toMacId`), sent within the last 7 days, and once: its `id` is remembered that long. Any other is deleted and logged,
and nothing of it is done; the sender of a `command` is told so by a `result` (`rejected`). A computer without keys relays nothing.
A daemon sends no `command` to a computer it does not trust, as it could not take the answer.

An `event` whose `event` is `Notice` is a daemon's own word to Otto: its `text` is the event as Otto reads it, and
its `taskId`, when set, the thread it goes to — what became of a worker started there (started, held at a start-up
menu with its screen, or failed; how long a queued start waited), an outage there (how long the network was gone,
what broke, what went on, what still fails), a worker that went silent mid-turn (with its screen), an action card
that ended or was refused there (with its `actionId`). A daemon that
does not know `Notice` takes it for a worker's event with no session, and drops it.

An `agent` relay opens the agent as `agentStart` does on that computer; its asker gets no result, so `/events` says
`ready` once the agent is open, and a start that fails is told to Otto as a `Notice`. A daemon that does not know
`agent` leaves it unread.

A daemon deletes a relay once it has handled it, and handles an entry once (its id is remembered for 3 hours, across
restarts). One that fails stays and is tried again, 8 more times over about 8 minutes, then dropped and logged; a
`tell` waits through those tries for Otto's session to run, and on the last one is kept in its chat all the same.
`start`, `agent`, `action` and `result` are deleted before they are handled, so they happen at most once; a `command`
is deleted once taken and runs at most once, and its `result` is written until the database takes it (for up to an
hour).

A daemon deletes a relay of a kind it does not know, and logs it. An older one leaves it unread until the sweep
(Lifetimes).

A report is kept in `~/.config/otto/inbox/` of its computer (`otto inbox`) and typed into its session when that session
is idle in tmux. An APK goes through Firebase App Distribution of this project: `otto send --attach x.apk` registers
an Android app for its package the first time and uploads a release; `otto apk install <release>` downloads it onto
a leased emulator. The service account needs Firebase App Distribution Admin and Firebase Admin for it.

## The manager

Otto routes the owner's words to **agents**: the Claude Code sessions in tmux on the owner's computers, grouped by repo.
An agent is a `/live` session; its id is Claude Code's `sessionId`. Everything here is optional: a node, field or
command a reader does not know is skipped, and a daemon older than it writes none. One exception: an app from before
the states `asks`, `permission`, `stuck` and `done` cannot read a session in one and leaves it out, so the apps that
read them are installed before the daemon that writes them.

| Part | Daemon step | Read by (app) |
|---|---|---|
| Agents: the registry fields of `/live` | D1 | A3, A5, A5k |
| States, the point, `agentAnswer` | D2 | A3, A6, A6k |
| `agentStart`, `agentClear`, `agentClose`, `agentKeys`, `agentType`, `hubsList`, `foldersList`, `/events` | D3 | A3, A7, A7k |
| What Otto says | D4 | A5, A5k |
| Load: `load`, `/load` | D5 | A3, A8 |
| The archive | D6 | A3, A9 |
| Routes and quiet pushes | D7 | A3, A10 |
| The screen | D8 | A3, A6, A6k |

### States

| `state` | Means | `point.kind` |
|---|---|---|
| `working` | a turn is running | |
| `asks` | it asked a question | `ask` |
| `permission` | it waits for a permission | `permission` |
| `stuck` | its screen is at a menu or prompt no hook explains, for 2 minutes or more, or it went silent mid-turn | `screen` |
| `idle` | its turn ended | |
| `done` | it reported its work finished; `lastLine` is the result | |
| `failed` | its turn or process ended in an error | `failure` |

`asks`, `permission`, `stuck` and `failed` need the owner. A working screen is never `stuck`. A reader shows a state it
does not know as `idle`.

### Status

`status` is what the owner reads of an agent, one of five; `state` says where its turn stands, for what is typed into it.

| `status` | Means |
|---|---|
| `idle` | just opened, or stopped with Esc: it waits for the owner's message |
| `working` | in progress |
| `waiting` | it needs the owner: a question, an approval, a choice, a failure |
| `pending` | it waits on something long that is not the owner: a build, a test run, a CI run, a release, a device |
| `done` | the work is finished |

The agent says it, with `otto status idle | in-progress | waiting | pending | done [--about "…"]` at each change. The
hooks say it when the agent does not: `idle` at a start, `working` when a turn begins — the owner's message, or the first
step of a turn a background task woke — and at its end `done`, or what its report says (`working` is `pending`;
`question`, `blocked` and `failed` are `waiting`). What the agent said in a turn holds past its end, until the next turn
begins or it says another; only `idle` and `working` do not, for a turn that ended is neither. While its `state` is `asks`,
`permission`, `stuck` or `failed` it is `waiting`, whatever was said. `otto queue` and the builds read from the processes
set no status, and a `pending` agent's turn holds no points. An agent that is `pending` at the end of its turn sends no message to
the phone.

A reader that gets no `status` reads it from the `state`: `asks`, `permission`, `stuck` and `failed` are `waiting`; an
`idle` one is `pending` with `background`, `done` with `finishedAt`.

### Tabs

An app shows an agent under the title `tab.name`, else `name`, else `title`, in the project of its `repo`, else of its folder
`cwd`, on the computer it runs on. The title is the session's own, so every app shows the same, and it goes on in the session
that follows it: after `/clear`, `switchAlias` and `Start again`. `agentRename` (Commands) changes it. A `tab.group` an older
daemon wrote is not read.

Every agent has the tools (`otto mcp`), and an answer says what was changed or why nothing was:

| Tool | Arguments | Does |
|---|---|---|
| `tab_list` | — | JSON: `{ agents: [{ sessionId, title, project, group, state, status?, about?, account, branch?, computer, parent?, you? }], note? }`; `you` marks the caller |
| `tab_rename` | `agent?`, `name` | `agentRename` |
| `tab_focus` | `agent?` | brings the tab to the front in the desktop app |
| `tab_close` | `agent?`, `end?` | closes the tab in the desktop app, the agent running on; with `end`, `agentClose` — never of the caller |

`agent` is a session id, its first 8 characters or more, or a title; absent, the caller. A title that fits several agents is
refused with their ids. An agent of another computer is reached through the command relay. Focus and close are the window's
(`local.md` → Windows): with none open on the caller's computer they are refused, and the rest works.

### The point

`/live/…/point`: where the agent waits, and what can be picked there.

| Field | Type | |
|---|---|---|
| `kind` | `ask` \| `permission` \| `screen` \| `failure` | |
| `askId` | string? | the `/asks` entry, when there is one (`ask`, `permission`) |
| `command` | string? | `permission`: what it is about to run or do |
| `excerpt` | string? | `screen`: the menu as the screen shows it; `failure`: the error's lines |
| `choices` | `[{ label, sub?, pick?, keys? }]`? | what can be picked, never numbered; `sub`: a line under it; `pick`: `true` on Otto's pick, at most one; `keys`: what the pick types (`screen`), key names as `agentKeys` takes them |
| `escKeys` | `[string]`? | `screen`: what Esc sends to it |

A stuck menu's choices are read from its `❯ 1.` block: a choice's `keys` are `Down` or `Up` as far as it is from the
cursor, then `Enter` — never digits. A `failure`'s choices are `Start again` (a new agent on the same branch) and
`Close`.

```json
{
  "accountId": "3f2a9c41-7b6e-4d1a-9e8f-2c5b7a0d4e61",
  "alias": "personal",
  "project": "Otto CMP",
  "cwd": "~/Desktop/Projects/Otto/app/ComposeMultiplatform.worktrees/feat-notify-landing",
  "state": "stuck",
  "lastLine": "At a menu: New MCP server found",
  "model": "Opus 5.5",
  "context": 34,
  "tmux": true,
  "name": "Review comments",
  "repo": {
    "hub": "Otto",
    "name": "Otto · app",
    "path": "~/Desktop/Projects/Otto/app/ComposeMultiplatform"
  },
  "branch": "feat/notify-landing",
  "worktree": "~/Desktop/Projects/Otto/app/ComposeMultiplatform.worktrees/feat-notify-landing",
  "origin": "otto",
  "since": 1792999800000,
  "load": {
    "points": 0,
    "word": "stuck",
    "src": "estimated",
    "at": 1792999800000
  },
  "updatedAt": 1793000160000,
  "parent": "5f1c2e9a-3b7d-4a10-9c2e-8d4f6a1b2c3d",
  "point": {
    "kind": "screen",
    "excerpt": "New MCP server found in .mcp.json: artoo\n❯ 1. Use this and all future MCP servers\n  2. Use this MCP server\n  3. Continue without using it",
    "choices": [
      {
        "label": "Use all its servers",
        "keys": [
          "Enter"
        ]
      },
      {
        "label": "Use this server",
        "pick": true,
        "keys": [
          "Down",
          "Enter"
        ]
      },
      {
        "label": "Continue without it",
        "keys": [
          "Down",
          "Down",
          "Enter"
        ]
      }
    ],
    "escKeys": [
      "Escape"
    ]
  }
}
```

### Load — `load/`

An agent holds points: light 1, normal 2, heavy 3, and 0 while it holds nothing (waiting, idle, done). Its `/live`
`load` is `{ points, word, src, at }`: `word` a few words on why ("heavy · Gradle tests"), `src` `reported` when the
agent said it in its report (`load:`), `estimated` when the daemon read it from its tool calls.

- **Estimated:** a full Gradle, Cargo or Xcode build, device tests or `otto queue` is heavy while it is the last call;
  writing code or running tests is normal for the rest of the turn; reading, docs and other commands are light. An agent
  Otto started never holds less than the start declared while it works.
- **Reported:** a REPORT block that says `state: working` may add `load: light | normal | heavy` and a few words: the
  agent holds that while it sits idle, until its next turn, two hours at most. Without it, it holds what its turn did.
- A session stuck only because it went silent mid-turn keeps its points.
- **Builds:** every few seconds the daemon reads its computer's processes for builds — a Gradle client (`gradlew`, its
  java), `cargo build | test | nextest | bench | install | check | clippy` (an editor's, with `--message-format=json…`,
  left aside), `xcodebuild`, `docker build`, `flutter build`, `swift build`, and `otto queue` whatever it waits to run —
  each its outermost process. One that runs under an agent's Claude Code (found by Claude Code's own session records,
  `<config dir>/sessions/<pid>.json`) is that agent's `/live` `build`, and holds heavy for it whatever its turn does — a
  turn that ended while its build goes on, too — its `status` is not touched; one waiting in `otto queue` for the slot holds nothing. One no agent
  started counts heavy in `used` on its own. The computer's `daemon.json` → `builds: { watch, countOutside, commands }`
  turns the reading off, leaves the builds no agent started out of `used`, and names more builds by a program and its
  first words (`"make"`, `"npm run build"`) — such a build's `kind` is that command.

`/load/{macId}`, written by that computer's daemon when it changes:

| Field | Type | |
|---|---|---|
| `budget`, `used` | number? | the points it may hold, and holds |
| `holders` | `[{ sessionId, points }]`? | the agents holding points |
| `queue` | `[{ name, model?, repo?, for?, wait?, at? }]`? | Otto's starts held back, first to start first: `repo` its name, `for` the parent agent's name, `wait` `budget` \| `account` \| `memory`, `at` for `budget`: it starts once `used` is at most this |
| `memory` | object? | `{ usedGb, totalGb, freePct, pressure: normal \| warn \| critical, swapGb }` |
| `disk` | object? | the disk the owner's files are on: `{ usedGb, totalGb, freePct }`, in gigabytes of 10⁹ bytes |
| `cpu` | number? | how busy its processors are, 0–100; written again once it moved 10 |
| `slot` | slot? | the build slot, shaped as in `/resources` |
| `builds` | `[{ kind, since, queued?, label, sessionId? }]`? | every build running on it, the earliest first (Load → Builds): `label` the agent's repo as a person reads it ("Acme · shop-android-app"), else the folder it runs in; `sessionId` absent for one no agent started |
| `updatedAt` | number? | |

The budget (8) and the gates — past 70% of an account's 5 hours or 95% of its week nothing new from Otto on it, past
85% of its week the budget halves, under 25% free memory nothing heavy — are the daemon's, with defaults it reads from
`~/.config/otto/daemon.json` (`load: { budget, fiveHourStops, weeklyHalves, weeklyStops, freeMemory }`). A window past
its reset counts as empty. `budget` in the node is the one for the account Otto runs as (`personal` where Otto does not
run). `used` also counts a start launched and not yet seen working, and the builds no agent started, so it may be more
than the holders' sum.

They hold Otto's and the agents' starts (`worker_start`, here or relayed); **the owner's own start is never queued** —
an app's `agentStart`, `agent_open`, `agent_route`, and `worker_start` with `by: owner`. A start that does not fit is
queued on its computer and started by itself, in order: one waiting for `budget` keeps the later ones waiting, one
waiting for `account` or `memory` does not; Otto closing its task (`task_update` `done` or `failed`) drops it. Each
A queued start is saved as launching before it runs, so a daemon stopped meanwhile does not start it again: it tells
Otto the start may not have happened. A start's `git worktree add` may take 60 s, a `git clone` 5 min, a `tmux` call
15 s; past that it fails, saying which, and a worktree cut short is removed with the branch made for it. Each
threshold crossed is told to Otto once, as an event, until it has gone back under (memory: 5 points over the gate): the
accounts' by Otto's computer, the memory's by each. `/limits/{accountId}` stays as it is.

**There is no `/settings` node.** The theme, colour and sound choices stay on each device; the budget, the gates and the
notification rules are the daemon's defaults.

```json
{
  "budget": 8,
  "used": 6,
  "holders": [
    {
      "sessionId": "5f1c2e9a-3b7d-4a10-9c2e-8d4f6a1b2c3d",
      "points": 3
    },
    {
      "sessionId": "0b8e7f52-4c1d-4e2a-8f3b-6a9d1c2e4f70",
      "points": 3
    }
  ],
  "queue": [
    {
      "name": "Desktop routes",
      "model": "sonnet",
      "repo": "Otto · app",
      "for": "Notification taps",
      "wait": "budget",
      "at": 5
    }
  ],
  "memory": {
    "usedGb": 21.4,
    "totalGb": 32,
    "freePct": 33,
    "pressure": "normal",
    "swapGb": 0
  },
  "disk": {
    "usedGb": 428.1,
    "totalGb": 494.3,
    "freePct": 13
  },
  "cpu": 41,
  "slot": {
    "holder": {
      "label": "Otto CMP"
    },
    "since": 1793000100000,
    "waiting": 1
  },
  "updatedAt": 1793000160000
}
```

### Commands

Commands like any other (`/commands`): signed, `args` strings. `macId` of the command is the computer that runs it.
`output` is a string; where it says JSON, that string holds JSON.

| `name` | `args` | Does | `output` |
|---|---|---|---|
| `agentStart` | `repo` or `path`, `model?`, `permissionMode?`, `message?`, `where?`, `branch?`, `account?`, `macId?`, `create?` | opens an agent: `repo` a `hubsList` name, or `path` a folder; `model` `opus` (default) \| `sonnet` \| `haiku`; `permissionMode` as Permission mode (below); `where` `checkout` \| `worktree` — absent, the checkout for the repo's first agent, a worktree on its own branch for later ones; `account` an alias, absent the hub's; `macId` another computer to open it on, relayed there (`/relay`, `kind: agent`; refused when that computer is offline; the output is then `{}`). With `create` `true` a `path` that does not exist is made first: a new project. A repo whose folder is missing is cloned from the hub's `remote:` first, and `/events` says `ready` when the agent is open | JSON: `{ sessionId? , cloning? }` |
| `agentAnswer` | `sessionId`, `choice` or `text` | answers the point: `choice` a choice's `label` (an ask is answered, a screen takes the choice's `keys`), `text` the owner's own words. `failed` when the point is gone or has no such choice | |
| `agentClear` | `sessionId` | Esc, then `/clear`: the same folder and branch, a fresh conversation | |
| `agentClose` | `sessionId`, `children?` | archives it, then ends its tmux session; `children` `keep` (default: they report to Otto) \| `close`. Its worktree and branch stay | the uncommitted files, if any |
| `agentRename` | `sessionId`, `name` | titles its tab (`tab.name`), at most 80 characters; an empty `name` gives its own title back | the title kept |
| `agentKeys` | `sessionId`, `keys` | sends keys, space-separated, at most 20: `Up` `Down` `Left` `Right` `Enter` `Escape` `Tab` `BTab` `Space` `Backspace` `C-c`; any other is `failed` and none are sent | |
| `agentInput` | `sessionId`, `text` | types the text into its screen as it is and submits nothing; a control character is the key a terminal sends it for (`\r` Enter, `\t` Tab, `\u001b` Escape, `\u007f` Backspace, `\u0001`–`\u001a` Ctrl and a letter), and so is an arrow's or a paging key's sequence (`ESC [` and `A` `B` `C` `D` `H` `F` `Z` `3~` `5~` `6~`); text with a line feed goes as a paste; at most 64 KB | |
| `agentAttach` | `sessionId`, `uploadIds` | the photos and files the phone put in `/uploads`, each stored on the computer and its path pasted into the session's prompt, in their order, submitting nothing: a picture's path alone (Claude Code shows it as `[Image #1]`), any other with a space after it. Only from a paired phone | |
| `agentScroll` | `sessionId`, `steps` | moves its screen by so many lines, -50 to 50 and not 0, negative toward older ones: a program that takes the mouse gets a turn of the wheel for each and scrolls itself, one that holds the whole screen without it gets the arrow keys, any other is shown further up in the frames (`back`) | |
| `agentType` | `sessionId`, `text` | types the text into its screen as it is and submits it, whatever the state (`send` needs it idle) | |
| `archiveSearch` | `q` | searches this computer's archive: names, results and messages | JSON: `{ results: [{ sessionId, hit?, …the archive entry }] }`, newest first |
| `archiveOpen` | `sessionId`, `before?`, `limit?` | a page of a closed agent's chat, as `history` | JSON: `{ messages, before? }` |
| `screenWatch` | `sessionId`, `cols`, `rows?`, `via?` | starts or keeps up its screen, the pane `cols` wide (20 to 300) and, when given, `rows` high (5 to 200); `via` `phone` \| `desktop` says who watches (The screen) | |
| `hubsList` | — | the repos of the vault's project hubs | JSON: `{ repos: [{ hub, name, path, remote?, present?, account? }] }`; `present`: `false` when it must be cloned |
| `foldersList` | `path?` | the folders in a folder of this computer, the home folder when absent, by name; hidden ones and files are left out, and so is what is past 500 (`cut`) | JSON: `{ path, parent?, folders: [{ name, repo? }], cut? }`; `repo`: `true` for a git checkout |

#### Moving an agent

`switchAlias` resumes nothing: the new agent starts a new chat, so its account pays for a handover and not for the whole
conversation again, and the way is the same whatever runs under the other alias.

1. An unknown alias, the alias it runs under already, a missing folder, or a move of the same agent still going on is
   `failed`, and nothing changes.
2. The old agent is stopped (Esc) and asked to bring its task's `progress.md` up to date and to answer with a handover;
   it has 2 minutes. It is not asked when it is not in tmux, has failed or is stuck, works for a task of Otto's (its
   turns are reports), or its account is out of its limits.
3. The daemon writes the new agent's first message: the work's name, folder, branch and uncommitted files, the
   `progress.md` the old one used last, the owner's last three messages, the old one's last answer, and the path of its
   transcript to look things up in, with the line of the last summary Claude Code compacted the chat to.
4. The new agent opens in the same folder with the name, title, model, permission mode, task and children of the old one,
   which closes into the archive once the new one has started. While something holds the new one at its start, the
   command is `failed` and the old one stays.

A client opens the agent `sessionId` names. The result takes up to 3½ minutes.

#### Permission mode

`agentStart` and `newSession` take `permissionMode`, passed to Claude Code as `--permission-mode`: `manual`,
`acceptEdits`, `plan`, `auto`, `dontAsk` or `bypassPermissions` (the choices of Claude Code 2.1.332). Absent or blank
passes nothing: Claude Code's own default, from the alias's settings. Any other value, or one that is not a string, is
`failed` and nothing opens. The app remembers the owner's last choice and sends it with each start.

- The agent keeps it: `/clear` (`agentClear`), `switchAlias` and `Start again` (a new agent with the flag again) use the
  mode it is in then. `/live` and the archive name it as `permissionMode`.
- **Only the owner chooses it.** Otto's tools (`agent_open`, `agent_route`, `worker_start`) have no such argument,
  `agent_open` refuses one, and so does a key of `say` (the owner would sign args the key does not show). Queued starts
  are Otto's and the agents' only, so `/load`'s `queue`, `load.json` and the `start` relay carry none.
- Relayed to another computer (`agent`, `command`), the argument goes along; a daemon that does not know it ignores it
  and starts in its default.
- `bypassPermissions` (and maybe `auto`) makes Claude Code ask to be accepted the first time under an alias, unless its
  settings already record that (`skipDangerousModePermissionPrompt`). The daemon accepts nothing and changes no setting:
  the session waits at that menu until someone answers it on its screen.

```json
{
  "repos": [
    { "hub": "Otto", "name": "Otto · app", "path": "~/Desktop/Projects/Otto/app/ComposeMultiplatform", "present": true, "account": "personal" },
    { "hub": "Recipes", "name": "Recipes", "path": "~/Desktop/Projects/Recipes", "remote": "git@github.com:Thernal/recipes.git", "present": false }
  ]
}
```

```json
{
  "macId": "q7ZpX2mN4vB8kT1w",
  "deviceId": "-OfQz3Ld9rT2kWm8bX1a",
  "name": "agentStart",
  "args": {
    "repo": "Otto · app",
    "model": "opus",
    "permissionMode": "plan",
    "message": "Look at the notification taps.",
    "where": "worktree",
    "branch": "feat/notify-landing",
    "account": "personal"
  },
  "issuedAt": 1793000400000,
  "expiresAt": 1793000700000,
  "signature": "MEUCIQDexample-signature"
}
```

### Routing

Otto reaches the agents through tools of its own session (`otto mcp --assistant`), not through the database; nothing here
is on the wire but what they leave in the chat.

| Tool | Args | Does |
|---|---|---|
| `agent_list` | `repo?` | the open agents of this computer and of the others seen in the last 11 minutes |
| `hubs_find` | `q` | the repos `q` names; none: `closest`, the nearest hubs |
| `agent_route` | `text`, `repo?`, `sessionId?`, `mac?`, `model?`, `where?`, `branch?`, `account?` | the owner's words to an agent; answers `action`: `sent`, `opened`, `ask`, `busy`, `unreachable`, `unknown` |
| `agent_move` | `sessionId`, `account`, `mac?` | `switchAlias`, the computer by its name; answers `action: moved` with the new `sessionId` |
| `agent_open` | `repo` or `path`, `message?`, `model?`, `where?`, `branch?`, `account?`, `mac?` | `agentStart`, the computer by its name |
| `say` | `title`, `body?`, `glyph?`, `icon?`, `open?`, `link?`, `keys?`, `taskId?`, `notify?` | a message as What Otto says, in the chat being answered |
| `worker_start` | …, `load?`, `by?` | a task's worker, gated by the load budget: `state: queued` with `wait`, `position`, `used`, `budget` when it does not fit; `by: owner` is never queued |

- **A repo's name**, compared by letters and digits only: a repo's name (`Otto · mac`), else a hub's name or one of its
  note's `aliases:` (all its repos), else an alias with the repo's part, else a folder's name, else every repo whose hub,
  aliases and name hold each word.
- **Routing**: the agents of the repo that no agent started (`parent` absent), worktrees counting for their checkout. None:
  one is opened with the words as its first message (a hub of several repos and no root repo: `ask`). One: the words are
  typed at its prompt — `busy` while its turn runs or a prompt is open, `unreachable` outside tmux or on another computer;
  nothing is sent then. Several: the one whose name or branch the words hold; else `ask` with the `candidates`, and nothing
  is sent.
- **Words given to an agent directly** — typed at its terminal or sent from an app — are noted in Otto's chat as one said
  message with an `Open` link ("You told Notification taps directly", "You opened Recipes in a terminal"), not pushed, one
  an agent in 30 minutes or until Otto types there again; Otto is not told — it reads the agents when asked. Only on the computer
  Otto runs on. Commands (`/…`), `continue`, an agent's first words when Otto or an app opened it, and what an agent's own
  agents are told are not noted.

### What Otto says

A message of Otto's chat may be a title with its description: `say`, on its inbox message and chat entry
(`ottoHistory`, the socket's chat). A message without `say` is plain text. `text` is always there too — the title and
body as markdown — for a reader that does not know `say`; the inbox message's own `title` stays the push's.

| Field | Type | |
|---|---|---|
| `title` | string | one line |
| `body` | string? | the description, markdown, folded under the title |
| `glyph` | `working` \| `asks` \| `permission` \| `stuck` \| `done` \| `failed`? | the state drawn before the title |
| `icon` | string? | else an icon by name (`arrow-right`, `plus`, `message`, `terminal`, `git`, `cpu`); an unknown one draws the default |
| `open` | bool? | `true`: the description starts unfolded |
| `link` | `{ label, route }`? | a link at the title's end (Routes) |
| `keys` | `[{ label, command, pick? }]`? | plain keys at the end; `command` is `{ name, macId, args? }`, which a tap signs and sends as the device's own command. Only `tell`, `agentStart`, `agentAnswer`, `agentClear`, `agentClose` and `agentKeys` are taken — a key with another name is not drawn; the confirmations of Commands still apply |

```json
{
  "kind": "otto",
  "macId": "q7ZpX2mN4vB8kT1w",
  "mac": "Quiet Heron",
  "sessionId": "0b8e7f52-4c1d-4e2a-8f3b-6a9d1c2e4f70",
  "accountId": "",
  "alias": "personal",
  "project": "Otto",
  "title": "Otto",
  "role": "assistant",
  "text": "**Which Atlas agent should take it?** — Figma fidelity is idle on develop, where the test lives.",
  "messageId": "1793101000000-0002",
  "say": {
    "title": "Which Atlas agent should take it?",
    "body": "Figma fidelity is idle on develop, where the test lives — my pick.",
    "glyph": "asks",
    "open": true,
    "keys": [
      {
        "label": "Figma fidelity",
        "command": {
          "name": "tell",
          "macId": "q7ZpX2mN4vB8kT1w",
          "args": {
            "text": "Figma fidelity"
          }
        },
        "pick": true
      },
      {
        "label": "A new one",
        "command": {
          "name": "agentStart",
          "macId": "q7ZpX2mN4vB8kT1w",
          "args": {
            "repo": "Atlas"
          }
        }
      }
    ]
  },
  "createdAt": 1793000160000
}
```

### The archive — `archive/`

`/archive/{macId}/{sessionId}`: written by that computer's daemon when an agent closes or its pane dies, the last 100
kept (the computer keeps its own copy with the chat, `~/.config/otto/archive/`). All fields optional.

| Field | Type | |
|---|---|---|
| `name` | string? | the agent's name |
| `repo`, `branch`, `model`, `permissionMode` | as `/live` | |
| `opened`, `closed` | number? | |
| `took` | number? | milliseconds from opened to closed |
| `state` | string? | the state it closed in (States) |
| `result` | string? | what came of it |
| `checked` | string? | how the result was verified |

```json
{
  "name": "Push routes",
  "repo": {
    "hub": "Otto",
    "name": "Otto · mac",
    "path": "~/Desktop/Projects/Otto/mac"
  },
  "branch": "feat/push-route",
  "model": "Sonnet 5.5",
  "permissionMode": "plan",
  "opened": 1792997040000,
  "closed": 1793000160000,
  "took": 3120000,
  "state": "done",
  "result": "Every push carries a route to the agent's chat; the old deep link keeps working.",
  "checked": "cargo test — 22 pass"
}
```

### The screen — `screens/`

`/screens/{macId}/{sessionId}`: `{ text, cols, rows, cursor?, back?, at }`, the pane's text, there only while someone who reads Firebase
watches it. A watcher sends `screenWatch` and repeats it every 10 seconds; 20 seconds after the last one the daemon
stops, gives the pane its size back and deletes the node.

- **A frame** is written only when what it shows changed, at most 2 a second — 8 a second for 3 seconds after a key, a
  text or a scroll went to the pane, so what was typed is seen at once. `at` is when it changed.
- **`text`** is the pane's lines from its top, with their colours as SGR sequences (`ESC [ … m`: the sixteen, `38;5;n`,
  `38;2;r;g;b` and their `48` backgrounds, bold, dim, italic, underline, inverse); a sequence holds until the next, over
  line ends too. No other escape is in it. Blanks at a line's end and empty lines at the screen's are left out. At most
  32 KB (32,768 bytes of UTF-8): past it the colours are left out, then the oldest (top) lines; one line longer than
  that keeps its end.
- **`cursor`** is `{ x, y }`, its column and row from the top left, 0 first; absent while the program hides it. **`back`**
  is how many lines further up than the pane itself the frame is, after `agentScroll`; absent at its end. Any key or text
  brings it back to the end.
- **Who gets it.** A signed command (`/commands`: a phone, or a desktop in Remote mode) reads Firebase: its frames are
  written to the node, whatever its `via` says. The desktop on the computer that runs the agent asks over the local
  socket (`local.md`) and gets the frames there alone: **nothing is written to Firebase** for it — absent `via` on the
  socket means `desktop`. `via: phone` on the socket writes the node too, and so does a watch another computer's desktop
  sends through the command relay (`local.md`), whatever its `via` says. Another value of `via` is `failed`.
- **Both at once** share one stream and the last `cols` asked. 20 seconds after the last watcher that reads Firebase the
  node is deleted, though the desktop here may watch on; one that comes later gets the frame as it stands at once.

```json
{
  "text": "New MCP server found in .mcp.json: artoo\n\n❯ 1. Use this and all future MCP servers\n  2. Use this MCP server\n  3. Continue without using it",
  "cols": 48,
  "rows": 30,
  "cursor": { "x": 0, "y": 2 },
  "at": 1793000160000
}
```

### Events — `events/`

`/events/{macId}`: `{ kind: ready, text, route, at }`, the latest thing Otto finished in the background, shown as a
line over the tabs with its link; overwritten by the next. A device remembers the `at` it dismissed. A reader ignores a
`kind` it does not know.

```json
{
  "kind": "ready",
  "text": "Otto opened an agent in Recipes",
  "route": "otto://agent/q7ZpX2mN4vB8kT1w/0b8e7f52-4c1d-4e2a-8f3b-6a9d1c2e4f70",
  "at": 1793000160000
}
```

### Routes

Where a link, a key or a push lands:

```
route   = "otto://agent/" macId "/" sessionId [ "?at=" point ]
        | "otto://otto" [ "?at=" messageId ]
point   = "ask:" askId | "permission" | "screen" | "failure" | "result"
```

`otto://agent/…` opens that agent's chat, at the point when `at` names one; a point that is gone, an unknown `at`, or
none, at the chat's end; an agent that is closed, its archive entry. `otto://otto` opens Otto's chat, at the message
when `at` names one. Ids need no escaping. `otto://task` and `otto://chat` stay for the apps that have them.

## Push — `push/`

FCM data-only; every value is a string: `{ kind: inbox | ask | askClosed | result | action, id, sessionId?, askKind?,
options?, title?, body?, detail?, expiresAt?, macId?, inboxKind?, taskId?, profile?, route?, quiet? }`. `inbox` and `ask` carry the `macId` of the computer
they come from (an app before profiles silenced the computers that are not Otto's own in its personal mode); `inbox` also its message's
`kind` as `inboxKind` — `otto` goes on the phone's channel for Otto's chat — and an `otto` message its `taskId`, by
which the phone groups the notifications, and, for a message of the main chat that is not `personal`, its `profile`
(The chat → Profiles); an `ask` with a task carries its `taskId` too. Without a `route`, a tap on either opens that
task's thread. `action` — `{ kind, id, title, body, expiresAt, macId, taskId?, route }` — is a new action card: `id`
its `actionId`, `title` the card's title, `body` `Needs you` and `detail` its purpose as plain text; never an input. Its `route` is
`otto://otto`: a tap opens Otto's chat, where the card is (an app before routes opens its task's thread, else the
chat). `result` is no longer sent (a daemon before 2026-10-29 sent one when a
command ended; the phone takes it and shows nothing). `inbox` and `ask` carry `title` and `body`; an `ask` also its
`askKind` — the ask's `kind`, so the phone draws buttons or a reply field — and its `expiresAt`, when the phone
removes the notification by itself; a `choice` ask also its `options`, as JSON, which become the notification's
buttons (at most three); a `question` ask with one question that is not `multiSelect` also its `options`, each
option's `id` and `label` being its label — the phone draws them as buttons when they fit, beside a reply field for
its own words when there is room, and otherwise opens the app. `askClosed` — `{ kind, id }` — says the ask was answered elsewhere — at the terminal or on
another phone — or expired: the phone removes its notification. `ask`, `askClosed` and `action` are sent with high
priority and a TTL equal to the ask's or card's remaining time; the rest with normal priority.

**At a glance.** The app is Otto, so no push says «Otto». `title` is where it is from — an agent's `Project/part` (the
hub and the repo's label, as its cmux tab; a project that is its own repo once), a task's title for Otto's message
about one, a card's title, a computer's name for its own word; none for Otto's chat itself. `body` is the short
status — `Finished` (a turn that reports done), `Needs you` (a question, a turn that ends asking, a card), `Asks
permission`, `Failed: rate limit` (Claude Code's error, `_` as spaces; `Failed` alone for `unknown`), `Stuck at a
menu` — or, for a message that has none (Otto's answer, an agent's note, the daemon's word), the message. `detail` is
what the status is about — the agent's last words, the command or path asked, the question, the error's text — plain
as `body` is; the phone shows it only when the notification is opened out (Android: its expanded text), and an app
before it shows `body` alone. A daemon before 2026-11-30 sent `{project}: {status}` as the title and the words as the
body, with ` · {mac}` after the title when there was more than one computer.

**A status alone.** A local Otto's push (A local Otto) is `{ kind: inbox, id, title, body, macId, inboxKind:
notification }`: `title` the computer's name, or a worker's `Project/part`; `body` its status; no `detail`, no
`route`, no `sessionId`, and no inbox message — `id` is the push's own. The phone shows it as a plain notification;
a tap opens the app.

`route` (The manager → Routes) is where a tap lands; a push without it opens as before. `quiet: "true"` — an agent
done, or Otto ready in the background — makes no sound. A push carries no list of actions of its own: the phone draws an
`ask`'s from its `askKind` and `options`, else from the point its `route` names.

| Push | `route` | Actions | `quiet` |
|---|---|---|---|
| `ask`: a permission | `…?at=ask:{id}` | Allow, Deny | |
| `ask`: a question | `…?at=ask:{id}` | its options, a reply field | |
| `ask`: the wait for a reply, the turn reporting `done` | `…?at=result` | a reply field | `true` |
| `ask`: the wait for a reply, any other turn | `…?at=ask:{id}` | a reply field | |
| `ask`: a failed turn's Retry | `…?at=failure` | its options | |
| `inbox`: a failure | `…?at=failure` | Open, Start again (`agentAnswer`) | |
| `inbox`: an agent stuck at a menu | `…?at=screen` | Open | |
| `inbox`: a session's notification or note | by its state then: `ask:{id}`, `permission`, `screen`, `failure`, `result`; no `at` while working or idle | Open | `true` when `done` |
| `inbox`: Otto ready in the background | the agent, no `at` | none | `true` |
| `inbox`: Otto's chat; an `ask` of Otto's own; Otto's failure | `otto://otto?at={messageId}`; without `at` for the last two | an `ask`'s own | |
| `action` | `otto://otto` | none: a tap opens the card | |
| `askClosed`, and an `ask` of the daemon's own (a secret's approval) | none | | |

An agent stuck at a menu, one that is no task's worker, is pushed once per menu, once the computer has had no keyboard
or mouse input for a minute, and not when the menu went meanwhile: an `inbox` message, `kind: notification`, titled
by its `Project/part`, its status `Stuck at a menu`, its text the menu. Otto ready has no inbox message: its `id` is the push's own, and it has
no `sessionId`.

**Size.** `data`, as JSON, is at most 3584 bytes (FCM refuses over 4 KB). A larger one loses, in turn, until it fits:
the `detail`; a `choice` ask's labels, cut to 40, 20, then 10 characters with `…`; the `body`; then `options` whole — the
notification has no buttons, a tap opens the app, and `body` is back if it fits — and last the `title`, cut to 100
characters. An option's `id` is never cut, nor a `question`'s label: each is the answer the phone sends. So a phone
takes an `ask` push with no `detail`, `body` or `options`, and reads the ask itself from the database for its text and
the whole labels.

**Collapse.** An `inbox` push with a `sessionId`, other than Otto's chat (`inboxKind: otto`), has the session's id
as its collapse key (Android `collapse_key`, iOS `apns-collapse-id`): of those waiting for a phone that is away, only
the latest may arrive. A phone therefore reads its whole inbox on a push, not only the push's `id`.

**iOS.** A push to an `ios` device also carries `apns`: headers `apns-priority: 5` and `apns-push-type: background` (APNs refuses a data-only push at 10), payload
`{ aps: { content-available: 1 } }` — it wakes the app in the background, which draws the data itself.

**Dead tokens.** When FCM answers a send with `UNREGISTERED` or 404, the daemon sets that device's `fcmToken` to `""`,
unless it holds another token by then, and logs it once. The device stays paired and its inbox goes on being written.
A daemon pushes nothing to an empty token.

`body` and `detail` are plain text: a message's markdown taken out — a list item as `• `, a table row's cells joined with ` · ` —
a block per line, cut on a word at 200 characters. A permission's command or path is kept as it is. The app draws
the markdown; a notification shows only text. Once a message has a `voiceText` (phase 7), that is its body.

## Lifetimes

The database has no TTL: each daemon sweeps once an hour (and when it starts), so a sweep's age is the least a node lives,
and it goes at the next sweep after. **A computer sweeps only its own `…/{macId}` nodes** — one that is off keeps them
until it is back, or is forgotten. **The shared nodes** (pairing, inbox, ask, result, action, file, device) **are swept by
every computer with an Otto** (a node another deleted first is deleted again, to no effect, and each of them tells of a stale
device once); with no computer running Otto they are not swept. A sweep reads keys (`shallow`), each entry's
time field and a stale device's name — never a recording, a chunk or a file's data. An entry without its time field stays.

| Node | Removed by | When | Swept by |
|---|---|---|---|
| mac | forgetting the computer (Remove) | never swept: a computer that is off keeps its entry | — |
| device | `deviceUnpair` | never swept: 30 days after its `lastSeenAt` the owner is told once (again only if it is seen and goes again) | Otto's computer tells |
| pairing | daemon | a minute after it is decided; the daemon sweeps after `expiresAt` | Otto's computer |
| inbox message | phone | once stored; the daemon sweeps 72 h after `createdAt` | Otto's computer |
| live | daemon | when the session ends; the daemon sweeps 72 h after `updatedAt` | its computer |
| load | forgetting the computer | overwritten by that computer's daemon, never swept | — |
| archive entry | daemon | when more than 100 are newer on its computer (the computer keeps its copy), or the computer is forgotten | — |
| screen | daemon | 20 s after the last `screenWatch` of a watcher that reads Firebase; the daemon sweeps one whose `at` is over 1 min old and that nobody watches | its computer |
| event | — | overwritten; the daemon sweeps 72 h after `at` | its computer |
| limits | — | overwritten, never swept | — |
| resources | forgetting the computer | overwritten by that computer's daemon, never swept | — |
| ask | daemon | answered, on the phone or at the terminal, or expired (`permission` 10 min, `question` and a `Stop`'s reply 30 min, a failure's Retry 1 h); the daemon sweeps after `expiresAt` | Otto's computer |
| command | daemon | run, rejected or expired; the daemon sweeps after `expiresAt` | its computer |
| audio | daemon | once `transcribe` read it; withdrawn by the phone with its command; the daemon sweeps 10 min after `createdAt` | its computer |
| upload | daemon | once its command read it; withdrawn by the phone; the daemon sweeps 10 min after `lastChunkAt` (a photo, or a file with no chunk: `createdAt`). A file with chunks but no `lastChunkAt`, over 10 min old, stays while each sweep counts a different number of chunks than the one before | its computer |
| result | phone | once read; the daemon sweeps 24 h after `updatedAt` | Otto's computer |
| assistant | its daemon, started with no Otto; forgetting the computer | overwritten by that computer's daemon, never swept | — |
| task | the assistant's daemon | a week after it is done or failed; the phone keeps its copy | Otto's computer |
| action | daemon | 24 h after its `expiresAt` — the computer's copy in `~/.config/otto/actions/` too; the phone keeps its copy | Otto's computer |
| file, its data | the phone that opened it | once it saved the file; the daemon sweeps both after `expiresAt` (14 days), and data with no file node at once — the computer's copy stays in its cache until `otto cache clean`, the phone's until it is deleted there | Otto's computer |
| relay | the reading daemon | once read; the daemon sweeps one over 1 h old (`createdAt`) that two sweeps in a row found, so one that waited for a computer to come back is read first | its computer |

## Rules

In `cli`: `firebase/database.rules.json`, deployed with `firebase deploy --only database`. `firebase/test/test-rules.sh [rules]` runs
the cases in `firebase/test/cases.sh` in the emulator (Java 21+); every case passes before a deploy.

Everything is closed by default. Any signed-in user may claim an open, unexpired pairing once, for their own uid,
and read the pairing they claimed. The owner — and only the uid in `/owner`, never just `auth != null`, since anyone
can create a Firebase Auth user with the public API key — reads `macs`, `devices`, the inboxes, `live`, `load`, `archive`, `screens`, `events` (and writes none of those five), `limits`, `resources`, `asks`,
`results`, `assistant`, `tasks`, `actions`, `files`, `fileData`; updates their devices' `fcmToken` and `lastSeenAt`, and a device's `name` and `named` — `name` a string, trimmed, 1–40 characters, no control characters, `named` `default` or `chosen`, and no other field of `/devices`; deletes inbox messages, results, and
a file with its data — in one write, which a node already gone does not fail — and never writes one; writes nothing of
an ask; creates commands for a paired device, under a computer in `/macs`, carrying that computer's `macId`,
and deletes (withdraws) them; never overwrites one. Recordings the same way: created for a paired device under a computer in
`/macs`, within the size and length above, deleted, never overwritten; the owner never reads them back. Uploads likewise; a file upload's `chunks` and its `lastChunkAt` — a number within a minute of the server's clock — are written under the node after it, and neither is written where there is no file upload.
A pairing claim, a command, a recording and an upload hold the fields their tables name and no other
(a claim: `uid`, `deviceId`, `name`, `named`, `model`, `platform`, `fcmToken`, `publicKey`, `claimedAt`, `proof`), so a new
field needs new rules first.
