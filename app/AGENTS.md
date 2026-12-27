# Otto's apps — Agent Entry Point

Otto: an Android (later iOS) and a desktop app for a computer's Claude Code sessions — notifications
from every account, answers back (approve, choose, reply by voice), and a bridge of predefined
commands, over Firebase with nothing exposed on the Mac. Compose Multiplatform; one app,
`apps/otto/{android,ios,shared}`. Never published to a store: everyone builds it with their own Firebase project.

## Layout

- `apps/desktop/` — Otto on the Mac's desktop (Compose Desktop, JVM): the column of agents by repo beside Otto's chat, in a window behind a menu-bar icon,
  over the local Otto daemon's socket — the whole chat on Otto's Mac, messages relayed and reports shown on another.
  Self-contained (the features are Android/iOS only); `./gradlew :apps:desktop:run`, `:apps:desktop:packageDmg`. `-Potto.instance=2` makes a second Otto's (`OttoInstance`).
  With no daemon on its computer it reads the database itself (`remote/`): Google sign-in, added from a phone, signed
  commands. Off until `~/.config/otto/desktop-remote.json` names a Firebase project — its public `apiKey` and
  `databaseUrl`, and a Google "Desktop app" OAuth client of it (`oauthClientId`, `oauthClientSecret`).
- `apps/otto/` — the app: `shared` (the Metro graph `OttoGraph`, the root), `android`, `ios`.
- `core/` — kit modules (`presentation`, `event`, `domain`, `navigation`, `storage`, `permissions`,
  `designsystem/overlay`, `firebase` — the Realtime Database included) and the app's own: `platform`,
  `protocol` (the database nodes), `designsystem/{foundation,components}` and
  `console` (the debug console's observers, dev builds only).
- `features/<name>/{api,impl,wiring}` — one capability each: `home` (the first screen: the tabs Otto · Waiting ·
  Projects · Numbers on a bottom bar; Otto, the archive and the settings are drawn by their feature's pane), `otto`
  (Otto's terminal, the files agents hand over), `settings`,
  `auth` (sign-in, pairing, the guard), `asks` (the Mac's permission prompts and Claude's questions, as
  notifications), `sessions` (live sessions: a project's terminals, a new agent, the Load and Archive screens), `commands` (signed commands to a Mac, no
  screen of its own); no `api` until another feature needs one.
- `build-logic/`, `config/`, `scripts/`, `fastlane/`, `Makefile` — build-kit.

## Kits

The modules listed in `kits.lock` are copied from the Thernal kits, renamed to `io.thernal.otto`.
Each kit's skill is in `.claude/skills/`. A kit module is changed with `skillctl.sh kit update <kit>`,
not by hand; local edits survive updates but conflict with upstream changes to the same lines.

- Kotlin and Compose code follows the `conventions` skill.
- A review against those rules is the `code-review` skill.
- A rule is changed in conventions-kit, never in the app's copy.

## Build

- `./gradlew :apps:otto:android:assembleDevDebug` — the development APK (`dev`; `prod` for daily use; `two` for a second Otto on the same computer).
- `./gradlew build` — every module, Android host and iOS simulator tests, build-logic tests.
- New capability: `./gradlew create features/<name> api impl wiring` (build-kit skill).
- Firebase: no project in the code. Android takes it from `google-services.json` per flavor and builds without one
  (`config/firebase/README.md`); Remote Config stays out of the graph (`app.graph.exclude`). iOS has no Firebase SDK yet
  (Android first).
- A screen is checked on screenshots — Compose rendered offscreen on the JVM, as `apps/desktop`'s render tests do — never
  on an emulator.
