# build-logic — design

Why each part of build-kit has the shape it has. What it does and how to use it is in the
[README](../README.md).

## Capabilities, not layers

A module applies the capabilities it uses — `kmp.library`, `compose`, `injection` — rather than a
"feature data" or "feature presentation" bundle that also adds dependencies on named project modules.
Bundles like that encode one application's module graph into the build; conventions that only configure
tooling carry across applications unchanged, which is what a kit needs.

Quality is not a capability. Detekt is applied by every module convention and has no plugin id, so no
module can opt out of it by omission.

## One package per capability

`convention` is split by what a part is for, not by kind of class: `libraries` (`kmp.library`,
`kmp.desktop`, `android.library`, `kotlin.library`), `application`, `compose` (with `stability`), `injection`,
`environment`, `flavor`, `quality` (Detekt), `modules` (with `scaffold` and `graph`) and `git`. A plugin,
its task and the pure functions behind them sit together, so a change to one capability stays in one
directory. What every package shares — the catalog, the namespace, the platform, comma-separated
properties — stays in the root package. Build files import the flavor-scoped dependency helpers from
`flavor`.

## Android-only is a platform, not a fork

An Android-only application uses the same conventions under the same ids, so the kit stays one
codebase and an app that later adds iOS changes plugins, not build logic. `android.library` is the one
new convention; `compose` and `environment` read the platform off the module — an Android library or
application already applied, a multiplatform plugin already applied, else `app.platforms` — so the
order in a build file is the switch, and a multiplatform repository can hold an Android-only module.
Android libraries get no product flavors for the same reason multiplatform modules have none: one
flavor per invocation keeps a single model of "which environment is this build", and the flavor-scoped
dependency helpers work on a plain `dependencies {}` block as well as on a source set.

## No `api(...)`

`api` puts a dependency on every consumer's compile classpath. An ABI change there recompiles the whole
downstream graph, and a consumer's build file stops saying what it uses. Declaring a library again in
each module that uses its types costs a line; the other two cost build time and legibility for as long
as the code lives. The check runs at configuration time over every `api` bucket — `api`, `debugApi`,
`commonMainApi`, `iosMainApi` — including the ones conventions could add, so nothing reaches consumers
by accident.

The exception is structural, not a preference: Kotlin/Native `export(...)` accepts only `api`
dependencies, and a module whose types Swift must see has to be exported into the framework. Those are
named one by one in `app.api.allowed`; there is no pattern and no per-module switch.

## The graph takes every wiring module

Metro builds an application's graph from the binding containers on the graph module's classpath, so the
list of `wiring` dependencies is the list of capabilities in the app. Kept by hand in every app it drifts:
a new feature is forgotten, or the app grows `impl` and `api` dependencies its own code never reads
(Metro needs neither — the containers' generated factories live in `wiring`, and Kotlin/Native takes every
transitive klib). `graph` adds every `…:wiring` project outside `apps` instead; a new capability joins
the graph by existing. What must stay out is said once, in `gradle.properties`: `app.graph.exclude` for a
capability not set up yet, `app.graph.<app>.exclude` for another app's features. An exclusion that names
no module fails the build, because a typo would silently keep the capability in.

The list comes from the projects settings included, not from a second walk of the tree, so it can never
name a project Gradle does not have. That walk runs in a `ValueSource`: the configuration cache checks its
value on every build and is recomputed when a module directory appears or goes — without it, a cached
configuration kept the old modules until something else invalidated it.

## One flavor per invocation

The KMP Android library plugin has no product flavors, and iOS has no `BuildConfig`. Shared code is
therefore compiled for one environment per Gradle invocation, and the application modules — which do have
product flavors — must build the matching one. The detection order puts what a person types first
(`-Papp.env`), then what an IDE or CI asks for without typing it (variant task names, Xcode's
`CONFIGURATION`), then standing choices (`local.properties`, the default). Two flavors in one invocation
fail rather than build one of them wrong.

The flavor list is data. Nothing in the conventions names a flavor except by reading
`app.flavors.production`, so an application with two environments and one with five use the same code.
Names starting with `test` are refused because AGP reserves them for its own source sets and tasks.

`Environment` is generated rather than read at run time so that a missing key is a compile error in the
flavor that lacks it — every flavor exposes the union of keys, empty where a file does not set one, with
a build warning. It is a `const val` object in `commonMain` so that iOS and Android read it the same way.

## Signing

The debug keystore is shared and committed (`config/signing/debug/`) because Google sign-in, Firebase
and app links pin the debug signature; per-machine debug keys break them for everyone but the machine
that registered. Non-production release builds use it too, so a beta can be installed beside production
without a store. A flavor with `idSuffix=none` is the exception: it is the production app built for
another environment, installed over the store's, which Android allows only under the same signature, so
its release takes the production key. The production keystore never enters the repository; without it the production
release is built unsigned, unless `-PrequireReleaseSigning=true` says a release is being cut. A repository that ships
several apps keeps each app's key in `config/signing/release/<app>/`, read before the shared `config/signing/release/`:
the store ties every application to its first upload key, so one app's key must never sign another by default.

## Versions: the file for builds, the pipeline for releases

`version.properties` keeps a counter per flavor because each flavor is its own store application and climbs
at its own pace. A flavor on production's id is not: it uploads to production's application, so two counters
would hand out the same number twice — it counts with production's. A store release takes its numbers from the
pipeline instead (`-Papp.versionName`, `-Papp.versionCode`, the same in Xcode's build settings): one build number
above everything either store holds, for both platforms, without a commit racing the release. The file stays
the version of every other build.

iOS reads the file at project generation, not at build time: Xcode resolves build settings before any build
phase runs, so a script cannot set `MARKETING_VERSION`; xcodegen can, from the environment
`scripts/xcode-project.sh` prepares. A project generated without it stops in its framework phase rather than
shipping without a version.

## Detekt: never fail, block at commit

A build that fails on findings is right for a codebase that starts clean and wrong for one that does
not: the first run on real code fails, and the fix is a baseline nobody reads. build-kit never fails on
findings. The pre-commit hook compares a run on the changed files with the persisted report and blocks
only findings that are new to it — having recorded them. The second attempt passes, and each finding
stays marked on its line, where the next person to touch the code sees it. Blocking once is the point:
the author has to look, but is never stuck.

Counting is per `file::rule` and by number, not by line, so reformatting does not turn old findings into
new ones and adding a second instance of a rule to a file still counts as new.

In a multiplatform module each source file is analysed exactly once, preferring a task that resolves
types: the Android compilations cover common and Android code, and source-set tasks cover only what no
Android compilation sees — the iOS source sets. An application module has no task that sees `src/main`
except the plain one, which it uses.

Modules another kit installed are skipped: the kit's own, stricter build checks that code, the
application does not edit it, and a marker written into it is a local edit that turns the next
`kit update` into a conflict. `kits.lock` says which modules those are.

The root tasks and the hook installation live in build-logic rather than in `gradle/*.gradle.kts`
scripts, so they are copied and updated with the kit instead of drifting in each application.

## Reports are generated and merged, not edited

`report/` is derived from the build — the module report from build files, the stability pages from
compiler output — so a merge conflict in it is never a real disagreement. `.gitattributes` gives it a
driver that keeps one side, and the post-merge hook regenerates the module report from the merged build
files and commits it. A report that is only staged waits on someone to commit it and is easily pushed
without; a commit of its own is the one place it can go, since Git fixes the merge commit's tree before
any hook runs, and amending would rewrite a pulled commit after a fast-forward. The hook writes it with
plumbing, because `git commit` refuses while the merge state is still on disk, and Git removes that state
only after the hook returns. Plumbing also keeps the commit hooks out: the commit holds generated
Markdown only, and the pre-commit hook would run Detekt over the developer's unstaged Kotlin drafts.

Stability is reported per module for the same reason: one page per Compose module means a branch that
changes one module changes one page, and each page is a cacheable task over that module's metrics alone.
The index is the only shared file, and it is small. A run without metrics keeps the committed pages —
an empty page would otherwise replace a real one whenever someone forgot the flag.

## Dependency analysis is advice

The analysis is right about unused project modules and often wrong about everything else in a
multiplatform build: Compose Multiplatform artifacts resolve to AndroidX ones on Android and look unused,
Metro binding containers are read off the classpath without a type reference, and "declare this
transitive dependency" asks for artifacts no catalog names. It runs only when the root build declares it,
reports at warning level, and ignores its `api` advice — `api(...)` is not used.

## Rename-safe by construction

An application's copy is renamed textually: the package prefix, `libs.plugins.<alias>.`, module paths.
So everything a rename must reach is written out whole — the Detekt rules' package prefix is a plain
string, not a regex fragment; generated build files use a literal `libs.plugins.otto.` prefix — and
everything that must *not* be renamed avoids those strings: the properties are `app.*`, never
named after the kit.

## The desktop is taken module by module

`kmp.desktop` adds a JVM target to a multiplatform module rather than `app.platforms` adding it to all of
them. Most modules are common code and would compile there as they are, but a module with Android or iOS
code — an SDK of theirs, an `expect` with only their `actual`s — would break `./gradlew build` the moment
the platform list named the desktop. Taken by name, a module gets the target once it can compile there,
and an application with no desktop never builds one. The target is `jvm` (`jvmMain`), the name Compose
Multiplatform's own templates use.
