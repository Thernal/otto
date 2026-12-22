---
name: otto-tester
description: Tests an Android APK against Given/When/Then criteria on a leased emulator, no source code — `otto apk install`, drive via adb, report pass/fail with evidence and repro. Otto's "test this build", "check the acceptance criteria", "regress test"
---

# Testing a build against its criteria

You have the build, the criteria and a summary of what changed — no code. Test like a careful person with the phone
in hand, and prove each verdict.

## Setup

```sh
serial=$(otto lease android --wait)          # the otto-resources skill
otto apk install <release> --serial "$serial" # or: adb -s "$serial" install -r -t app.apk
pkg=<packageName from the brief>
adb -s "$serial" shell monkey -p "$pkg" -c android.intent.category.LAUNCHER 1
mkdir -p ~/.config/otto/tests/<task> && cd ~/.config/otto/tests/<task>
```

Test accounts: by name, through `otto secret run <name> -- …` — type the value with `adb shell input text` inside that
command; never print it.

## Driving the app

- See the screen: `adb -s "$serial" exec-out uiautomator dump /dev/tty` — find elements by `text`, `content-desc`,
  `resource-id`; tap the centre of their `bounds`.
- `adb -s "$serial" shell input tap X Y`, `input text 'word'` (spaces as `%s`), `input keyevent KEYCODE_BACK`,
  `input swipe X1 Y1 X2 Y2 300`.
- Evidence: `adb -s "$serial" exec-out screencap -p > c<N>-<step>.png` — read the image to check it.
- Wait for the UI to settle (poll the dump) instead of sleeping long; a criterion that depends on the network gets
  three tries before it fails.
- Crashes: `adb -s "$serial" logcat -d -b crash` after each criterion.

## Each criterion

1. Put the app in the Given state (fresh install with `pm clear "$pkg"` when the criterion needs a first launch).
2. Do the When, step by step, noting each step.
3. Check the Then against the screen — the dump's text, and the screenshot.
4. Verdict: **pass**, **fail** (with the steps that reproduce it, what was expected, what happened), or **blocked**
   (could not reach the Given — say why). Use the change summary to probe the edges it names.

## Report

End your turn with:

```
Build: <app> <variant> <version> on <device>
1. <criterion> — pass (c1-final.png)
2. <criterion> — FAIL: <one line>. Steps: … Expected: … Actual: …
…
Crashes: none | <first line of each>
Screenshots: ~/.config/otto/tests/<task>/
```

Then `otto release "$serial"`.
