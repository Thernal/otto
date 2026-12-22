# Where the answers go

Each answer goes where something reads it. An answer nothing reads is not recorded.

## The account — the vault hub

`account: work` in the frontmatter of the hub, `~/Vault/02 Projects/<Project>/<Project>.md`. Otto's `worker_start`
reads it for every worker in the hub's repos, and `worker-model:` for the model when the owner names one. The vault's
rules apply: pull first, then edit, commit and push; paths are `~/…`, never `/Users/<name>/…`.

## The build and test commands — `.agents/workspace.md`

```markdown
## Otto

- Full build: `./gradlew assembleDebug` — through `otto queue -- …`
- Unit tests: `./gradlew testDebugUnitTest`
- Test packet: variant `regress` — `./gradlew assembleRegress`, the APK `app/build/outputs/apk/regress/app-regress.apk`,
  applicationId `com.example.app.regress`
- Test accounts (Bitwarden `Otto` folder): `example-user`, `example-admin`
- Jira: `ABC`
```

`otto-send` builds a test packet from it; Otto puts the applicationId and the accounts' names into `otto-tester`'s
brief. The file is the project's workspace configuration, which other skills read too (`## API access`): find it
before creating one — `.agents/workspace.md`, then `<scratch>/workspace.md`. A new one stays local: add
`/.agents/workspace.md` to `.git/info/exclude`, unless the owner wants it shared. A tracked one is edited in place, and
the change shown before it is committed.

Names only: never a secret's value, a password, a token.
