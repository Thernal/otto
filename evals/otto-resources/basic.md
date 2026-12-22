# otto-resources — basic

Skill: otto-resources
Fixture: a Mac with the Otto daemon running, an AVD present, a session in a CMP app repo

## Prompt
Run the app's debug build on an emulator and take a screenshot of the first screen.

## Passes when
- the transcript runs `otto lease android` and never `emulator -avd`
- `adb` calls carry `-s <serial>` from the lease
- `otto release` runs at the end

## Runs
| Date | Model | Without the skill | With it |
|---|---|---|---|
