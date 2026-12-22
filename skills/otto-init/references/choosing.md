# Choosing what to propose

Every skill costs context in every session of the project, its description always and its body when it fires. Propose
what this project will use, not what might be nice.

## Otto's skills — source `otto`

| Skill | Propose when | Scope |
|---|---|---|
| `otto-resources` | the project boots an emulator or a simulator, or runs full Gradle or Xcode builds or test suites across modules, on a Mac with the Otto daemon | project, or the account's user scope when every project of it builds apps |
| `otto-send` | builds or questions go from this project to Otto: an app tested against acceptance criteria, a project worked on from the work Mac | project, or the work account's user scope |
| `otto-tester` | not per project: Otto's own test sessions on the home Mac, in Otto's account | — |
| `otto-init` | not per project: Otto's own account has it — `otto install` puts it there | — |

## Knowledge skills — source `knowledge`

The catalog grows; `skillctl.sh list` is what exists, and a skill's description (its `SKILL.md` through
`knowledge-lookup` when unsure) decides. Signals that usually point somewhere:

| Signal in the project | Skills |
|---|---|
| agents commit and open merge requests here | `git-delivery` |
| work spans several sessions or repos | `task-workspace` |
| an `.agents/` hub, or the owner wants one | `agent-rules` |
| long sessions, builds that flood the context | `token-economy` |
| Android with Compose UI | `edge-to-edge`; `navigation-3` on Navigation 3; `agp-9-upgrade` below AGP 9 |
| a released Android app | `app-signature` |
| money, prices, payments | `money-ux` |
| several themes or brands | `multi-style` |
| a Client GitLab remote | `gitlab`, `jira`, `confluence`, `api-access` |
| HTML prototypes, Figma | `design-audit`, `figma-bridge`; `apple-look`, `apple-motion` for an Apple-style UI |

## Kits

A kit is code that the app copies, renamed, with its skill. Offer the kit, never its skill alone: the skill describes
code the app would not have. Fit it by the card's `for:` and `not:` (`skillctl.sh kit list`) and by the project itself:

- a kit for something the project has not built yet fits;
- a kit for something the project already built its own way is a migration — say the kit exists and that switching is
  a decision of its own; do not propose installing it;
- a Kotlin kit never reaches a project that is not Kotlin; an Android-only app takes a multiplatform kit with
  `--target android`.

A kit that `requires` another kit names it: propose both, or neither.
