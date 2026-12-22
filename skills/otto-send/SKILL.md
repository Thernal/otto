---
name: otto-send
description: Send work or a question to Otto, the owner's assistant on the home Mac, and build a test packet (APK, Given/When/Then criteria, change summary) — "send it to Otto", "have Otto check this build", "Otto test etsin", "testə göndər", "Otto-ya yaz".
---

# Sending to Otto

Otto runs on the home Mac; every Mac with the Otto daemon reaches it with `otto send`. What is sent arrives in the
owner's chat with Otto as the owner's own words, marked with this Mac's name, and Otto's report comes back:
`otto inbox` shows it, and it is typed into this session when it is idle.

```sh
otto send "<what Otto should do>" [--attach <file>]… [--task <taskId>]
```

- A text file up to 64 KB goes inline; an `.apk` is uploaded to App Distribution and Otto gets its release.
- Write the message for Otto, in English: the goal, what to report back, and anything it cannot know.

## A test packet

When the owner wants a build tested on the home Mac. A project set up with `otto-init` names its test variant, build
command, APK, `applicationId`, test accounts and Jira key in `.agents/workspace.md` under `## Otto`: read it first.

1. **The APK.** Build the variant the owner names (regress, staging…), with the repo's own command — through
   `otto queue -- …` when that is a full build. Note the flavor, the version and the `applicationId`.
2. **Acceptance criteria**, in `ac.md`, one per line as Given / When / Then, from the Jira issue (the `jira` skill)
   and the MR description. Number them. Show them to the owner before sending; they correct, you send.
3. **Change summary**, in `changes.md`: which screens and flows changed and what to look at closely — written from the
   diff, in plain words, no code. This is what lets the tester, who has no code, find the edge cases.
4. **Test accounts** by their names in the owner's Bitwarden `Otto` folder (`otto secret list`), never their values.
5. Send:

```sh
otto send "Test this <app> <variant> build (<applicationId>) against the criteria. Accounts: <names>. Report each criterion pass/fail with a screenshot, and repro steps for each failure." \
  --attach app-<variant>.apk --attach ac.md --attach changes.md
```

6. Tell the owner it is sent and that the report will come back here. When it arrives (`otto inbox`), fix what failed
   if the owner asks, and send again.
