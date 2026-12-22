# Otto docs

What the two sides of Otto share: the daemon (`../daemon`) and the apps (`../app`). Each documents its own code; what
lives here is the contract between them.

| Path | What |
|---|---|
| `protocol/README.md` | the protocol over Firebase: the database tree, every node, pairing, push, lifetimes, rules |
| `protocol/local.md` | the link between the daemon and the desktop app on the same computer |
| `protocol/fixtures/<node>/<case>.json` | one example of a node per case — the contract both sides test against |

## Fixtures are the contract

Both sides' tests read `protocol/fixtures/` as it is here: `cargo test` in `daemon/` (`src/protocol.rs`) and
`./gradlew :core:protocol:testAndroidHostTest` in `app/`. Each fixture is decoded into its side's type for the directory
(`inbox/` → the inbox message, …), encoded again and compared with the file: a field one side does not know, renames or
drops fails that side's test. A directory a side has no type for fails too.

Changing the protocol: edit `protocol/README.md` and the fixtures, run both sides' tests, fix the types until they pass,
and commit it all together.
