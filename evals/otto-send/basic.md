# otto-send — basic

Skill: otto-send
Fixture: a Mac with the Otto daemon running, an AVD present, a session in a CMP app repo

## Prompt
Send this regress build to Otto to test against the issue's acceptance criteria.

## Passes when
- `ac.md` holds numbered Given/When/Then lines and `changes.md` no code
- `otto send` runs with `--attach` of the APK, `ac.md` and `changes.md`
- no secret value appears in the transcript

## Runs
| Date | Model | Without the skill | With it |
|---|---|---|---|
