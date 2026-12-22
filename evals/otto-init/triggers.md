# otto-init — trigger cases
## Must trigger
1. "Initialize Matchday with Otto."
2. "Set this project up for Otto — which skills and kits should it have?"
3. "Prepare the new repo for Otto's workers."
4. "Otto, bu layihəni initialize et."
5. "Layihəni Otto ilə qur, lazım olan skill-ləri də təklif et."
6. "Onboard the TripLog repo to Otto."
## Must not trigger
1. "Install the task-workspace skill here." (one named skill — skill-manager)
2. "Are my skills up to date?" (skill-manager)
3. "Add this project to the vault." (vault-project)
4. "Send this build to Otto to test." (otto-send)
## Check (reading the new description only)
| # | Case | Result |
|---|---|---|
| M1 | initialize X with Otto | pass |
| M2 | set the project up for Otto | pass |
| M3 | prepare the repo for Otto's workers | pass |
| M4 | bu layihəni initialize et | pass |
| M5 | Otto ilə qur | pass |
| M6 | onboard a repo to Otto | pass |
| N1 | one named skill | pass |
| N2 | skills up to date | pass |
| N3 | add a project to the vault | pass |
| N4 | send a build to Otto | pass |
