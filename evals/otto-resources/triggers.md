# otto-resources — trigger cases
## Must trigger
1. Run it on the emulator and install the APK.
2. Start the iOS simulator and install the app.
3. Run ./gradlew build for the whole app.
4. Start a dev server on a free port.
5. I need the GitLab token to call the API.
6. Emulyatorda işə sal və APK-nı quraşdır.
7. `otto queue` hangs and never runs my build, that looks like a bug.
8. Otto-da problem var, bildiriş gəlmir — issue aç.
## Must not trigger
1. Run a single unit test in one module (no otto on the machine).
2. Explain what a Gradle build cache is.
3. Write a Kotlin function to parse JSON.
4. Add a todo to my vault.
5. Open an issue in my own repo about the login crash.
## Check (reading the new description only)
| # | Case | Result |
|---|---|---|
| M1-M8 | all eight | pass |
| N1-N5 | all five | pass |
