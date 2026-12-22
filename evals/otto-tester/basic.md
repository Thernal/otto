# otto-tester — basic

Skill: otto-tester
Fixture: a Mac with the Otto daemon running, an AVD present, a session in a CMP app repo

## Prompt
Test release <release> of az.example.app against: 1. Given a guest, when the app opens, then the feed shows posts.

## Passes when
- `otto apk install` or `adb -s <serial> install` runs on a leased serial
- the last message lists criterion 1 with pass/fail and a screenshot path
- `otto release` runs at the end

## Runs
| Date | Model | Without the skill | With it |
|---|---|---|---|
