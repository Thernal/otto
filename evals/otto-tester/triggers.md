# otto-tester — trigger cases
## Must trigger
1. Otto's brief: test this build from App Distribution release 1.4.2.
2. Check the acceptance criteria (Given/When/Then) against this APK.
3. Run a regress test of the Android build on the leased emulator, no source code.
4. Install the APK with `otto apk install` and drive it through adb.
5. Report pass/fail per criterion with evidence and repro steps for failures.
6. Bu build-i qəbul meyarlarına qarşı test et (otto-tester).
## Must not trigger
1. Fix the crash in the login screen code.
2. Run the unit tests of this module.
3. Write instrumented tests for the repository.
4. Send this APK to Otto for testing (otto-send).
## Check (reading the new description only)
| # | Case | Result |
|---|---|---|
| 1 | Must trigger 1 | pass |
| 2 | Must trigger 2 | pass |
| 3 | Must trigger 3 | pass |
| 4 | Must trigger 4 | pass |
| 5 | Must trigger 5 | pass |
| 6 | Must trigger 6 | pass |
| 7 | Must not trigger 1 | pass |
| 8 | Must not trigger 2 | pass |
| 9 | Must not trigger 3 | pass |
| 10 | Must not trigger 4 | pass |
