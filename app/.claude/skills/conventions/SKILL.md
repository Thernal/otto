---
name: conventions
description: The house rules for Kotlin and Compose Multiplatform code in projects built on the Thernal kits (build-kit, arch-kit, nav-kit and the rest) — package names, one declaration per file, Impl and Module names, presentation structure (view, contract, components, mappers), component state and parameters, previews, data and domain names, navigation graphs and routes, DI modules, strings, Compose performance, comments, tests, api READMEs, kit styling, dependency versions. Use it whenever Kotlin or Compose code is written, moved, renamed or reviewed in such a project — a new feature, screen, component, ViewModel, repository, module or kit change — even when the rules are not mentioned. Not for projects that do not use the kits.
---

# conventions

The rules every kit and every app on the kits follows. Each rule file under `references/` has the
rule, why, an example and how it is checked. Read the ones the task touches before writing code;
most tasks need two or three.

## Always

These hold for every change; the rest is in the references.

- **Package** = the module's namespace (`app.namespace` + module path below `app.modules.root`) + the
  layer (`data` / `domain` / `presentation`) only in an `api`/`impl` module not named after its layer
  + topic packages by role. Nothing repeated. → [package-naming](references/package-naming.md)
- **One top-level declaration per file**, named after it; one non-preview composable per file.
  Exceptions: a sealed hierarchy, a type unusable apart from its parent, a type with its
  `remember…`/`Local…`/factory. → [files-and-names](references/files-and-names.md)
- **Names:** the one implementation is `<Interface>Impl`, never `Default…`; DI containers are
  `…ViewModelsModule` / `…ProvidersModule` / `…BindingsModule` (a ViewModel is never bound in a
  `ProvidersModule`); screens are `…View`, never `…Screen`; a route an `api` publishes is
  `<Feature>SharedRoute`, one inside an `impl` is `<Feature>Route`; a dependency is named after its type in
  full (`authRepository: AuthRepository`), never `repository`.
- **Modules:** `features/shared`, `features/client`, `features/store` when the product has several apps,
  `features/<name>` with no group when it has one; an `impl` may depend on any `api`,
  an `api` never on another feature's `api`; an app holds no screen (a `dashboard` feature per app) and
  where a signed-out user goes is auth's guard. → [modules](references/modules.md)
- **Data:** `data/{model,mapper,source,repository}` and `domain/{model,repository}` (with `mapper`,
  `usecase` when needed) in every feature, nothing straight in `domain/`; storage keys beside the local
  source that reads them, and a repository never holds a store; a remote source is an interface +
  `…Impl`; a repository another feature needs is `<Feature>SharedRepository` in the `api`; **domain
  models are pure** (no Compose, no immutable collections, no defaults, no display logic) and the
  presentation maps them to its own models or to component states. → [data-and-domain](references/data-and-domain.md)
- **Fakes** sit behind the real data layer: `Fake<X>RemoteDataSource` in the feature's `testing` module,
  dev flavor only. Stubs are Mokkery. → [tests](references/tests.md)
- **Keyboard:** each inset once; `imePadding()` then `navigationBarsPadding()`; Android `adjustResize`;
  iOS `OnFocusBehavior.DoNothing`. → [insets](references/insets.md)
- **File-private constants** at the bottom of the file — in a composable file, the component's
  before the component, the preview's between component and preview.
- **No magic values.** **No comment is the default**: one stays only for a number, a constraint, a trap,
  a rule code or a "because". A KDoc on an enum entry, an intent, an effect or a state field, or one that
  says who uses the declaration, is deleted. → [comments](references/comments.md)
- **State is read where it is drawn:** `<Screen>Content` reads none; values that change on one trigger are
  one component; a part that never changes is never inside a component that reads state; no callback is
  wrapped in `remember`. **A component's state holds its own fields, never a model**; a screen's State may hold
  component states, and `model/` is only for data several states hold or the Logic uses.
  → [components](references/components.md), [compose-performance](references/compose-performance.md)
- **Previews take their states from a `PreviewParameterProvider`** in `preview/`; two or more
  callbacks of a component are one `<Component>Callbacks`; a screen's mappers are grouped in
  `<Screen>StateMappers.kt` / `<Screen>CallbacksMappers.kt`. A logic's `<Screen>Action` sits in the
  `contract/` with State, Intent and Effect; "Actions" names nothing in the UI.
  → [previews](references/previews.md), [components](references/components.md),
  [presentation structure](references/presentation-structure.md)
- **Exact catalog versions** — no `+`. → [dependencies](references/dependencies.md)

## Which rule for which task

| Task | Read |
|---|---|
| a new module, package or file; moving code | [package-naming](references/package-naming.md), [files-and-names](references/files-and-names.md) |
| a new feature or app, a dependency between modules, where a rule that spans features lives | [modules](references/modules.md) |
| a screen with a text field, a bottom bar, a sheet over a keyboard; an app's activity or iOS entry point | [insets](references/insets.md) |
| a screen: View, Content, ViewModel, contract, models, mappers | [presentation-structure](references/presentation-structure.md) |
| a function returning `Result`, a sealed outcome or a `Flow`; a dropped value; a `MutableStateFlow` exposed read-only | [kotlin-features](references/kotlin-features.md) |
| a component (state + composable), its parameters and callbacks; a render contract across features | [components](references/components.md) |
| a design-system component, token or modifier (`core/designsystem/`, `Ds…`) | [design-system](references/design-system.md) |
| previews | [previews](references/previews.md) |
| DTOs, domain models, data sources, repositories, use cases | [data-and-domain](references/data-and-domain.md) |
| routes, a feature's graph, sheets and dialogs as destinations | [navigation](references/navigation.md) |
| Metro binding containers | [di-modules](references/di-modules.md) |
| user-facing text | [strings](references/strings.md) |
| collections, stability, animated values, derived state | [compose-performance](references/compose-performance.md) |
| tests, fakes, stubs | [tests](references/tests.md) |
| an `api` module's README; a kit's docs | [documentation](references/documentation.md) |
| a kit that draws UI; an app styling one | [kit-styling](references/kit-styling.md) |
| formatting, the custom Detekt rules | [formatting](references/formatting.md) |
| the version catalog | [dependencies](references/dependencies.md) |

## What checks what

- **Detekt** (build-kit in apps, every kit's own build): formatting, `LayerPackageRequired`,
  `LayerPackageBoundary`, `PreviewMustBePrivate`, `ExpressionBodyNotAllowed`,
  `MultilineConstructorRequired`, `UnsafeCollectionIndexAccess`. A finding fails the build.
- **Everything else is review**: the `code-review` skill checks a diff rule by rule. No other
  rule becomes a Detekt rule — they are instructions, and this skill is where they live.

## Changing a rule

The rules are conventions-kit's. A project that disagrees reports it (skill-manager `report`), and
the rule changes there, with its reason — never in a project's copy of this skill.
