# Data and domain

**Decided:** 2026-10-07 · the `data/` and `domain/` folders 2026-11-29, by the owner

## Rule

1. **Network models** are `<X>RequestDto` / `<X>ResponseDto` in `data/model/`: `@Serializable`, every
   field `@SerialName`. A **response** DTO has every field nullable with a `null` default — a nested DTO and a
   list included, no `= ""`, `= 0` or `= emptyList()` — so a partial payload does not fail; a request DTO holds
   what the app sends, non-null. The mapper turns it into a **non-null domain model** (a fallback where one is
   meaningful, an item dropped or the whole call failed where a field is required, e.g. `orMalformed`), and the
   presentation maps the domain model to the screen's state.
2. **Domain models have plain names** in `domain/model/`: `Post`, not `PostEntity` (`Entity` collides
   with Room's).
3. **Data sources by where the data lives**: `<X>RemoteDataSource` (HTTP), `<X>LocalDataSource`
   (disk, database, preferences), `<X>RuntimeDataSource` (state shared while the app runs — the
   session, a cart). No `…Manager`. **A repository holds no flow**, neither a `StateFlow` nor a `Flow` property
   built in its constructor: it declares `fun conversations(): Flow<…>` that asks the data source, and a source
   that must keep state holds its `MutableStateFlow` privately and exposes functions. A remote data source is an
   interface with `<X>RemoteDataSourceImpl` (the test seam, rule 7); its fake is
   `Fake<X>RemoteDataSource` ([tests](tests.md) rule 5).
4. **Mappers are pure extension functions** `to<Target>()` in `data/mapper/`, one file per source
   type (`LoginRequestMapper.kt`).
5. **A repository is thin**: call the source, unwrap, map. At the edge a call is wrapped in the network kit's
   `networkCall { }` and converted to the app's `Result` by one mapper; no wrapper the project invents beside it.
   What the app owns about the session (the token store, the refresher, the refresh endpoint's DTOs and its
   public routes) belongs to the auth feature, not to an API-glue module.
6. **A use case only when it combines several repositories**; one that forwards a single repository
   call is deleted.
7. **Inject interfaces, not classes** — and an interface only at an ownership or a test seam, never
   to mirror one stateless class.

8. **A repository another feature needs is shared through its `api`.** `api` has
   `<Feature>SharedRepository`; `impl/domain` has `<Feature>Repository : <Feature>SharedRepository` (its own
   methods, if any); `impl/data/repository` has `<Feature>RepositoryImpl : <Feature>Repository`. DI binds
   the shared interface from the same instance ([di-modules](di-modules.md) rule 5). Another feature
   reads the shared interface only.
9. **Domain models are pure Kotlin.** No `@Immutable` or `@Stable`, no Compose, no
   `kotlinx.collections.immutable`, no default values, no display logic (initials, formatted dates and
   ratings, concatenated names), no design-system or platform type (a domain `AppTheme`, never the
   design system's `ThemeMode`). The presentation layer maps them to its own models or straight to
   component states, in the Logic, with mappers in `view/<screen>/mapper/`; a component never takes a domain
   type, nor a presentation model ([components](components.md) rule 10).
10. **`data/` has the same four folders in every feature:** `model/` (`…Dto`), `mapper/`, `source/`,
    `repository/`. A feature with no network has the folders it needs, not a flat `data/`. `source/` holds
    the data sources and what sits at the same edge:
    - a storage-kit key set, beside the `<X>LocalDataSource` that reads it, and `private` in that file
      when no other file uses it;
    - the feature's implementation of a kit's edge interface (`TokenStoreImpl`, `TokenRefresherImpl`, an
      `Interceptor`).

    A repository reaches the store through its local data source, never through `KeyValueStore` itself, as
    it reaches the network through its remote one (rules 3 and 5). Fake data is never an object in `data/`
    read by a Logic or by previews: it is a fake of the data source, behind the real repository
    ([tests](tests.md) rule 5).
11. **`domain/` has named folders too, in `impl` and in `api`:** `model/` and `repository/`
    (`<Feature>Repository`; in the `api`, `<Feature>SharedRepository`), and, when the feature has them,
    `mapper/` (`Failure` to the feature's problem, `toAuthProblem()`) and `usecase/` (rule 6). No file sits
    straight in `domain/`, and no other folder (`extension/`, `util/`) is added. The one exception is
    build-kit's `fixture/features/greeting`, which exercises the module wiring with one interface and its
    implementation.

## Why

- **One shape in every feature.** A file's role names its folder, so a repository, a mapper or a key is in
  the same place in every feature and nothing is placed by taste. With only `data/`'s folders named,
  `domain/` was laid out by taste: repository interfaces straight in it in one feature, in `repository/` in
  the next, the same `Failure` mapper in `extension/` here and in `mapper/` there.
- **Keys with their source.** A key is the name a value is stored under. The source that stores the value
  owns that name, as an endpoint owns its DTO's field names, and reading the store from a repository
  skips the source the way calling `HttpClient` from one would.

## Scenarios considered

| Option | Result | Why it lost or won |
|---|---|---|
| A. Keys in `source/`, beside the local data source that reads them | chosen | The owner of the stored name holds it; no new folder. |
| B. `model/` widened to "the shape at the edge": DTOs and keys | rejected | `model/` would mean two things, and a key names a stored value; it does not model data. |
| C. A `keys/` folder | rejected | A fifth folder for one file per feature. |
| D. A flat `domain/` while it is small | rejected | A domain grows, and moving a file later changes the import in every caller. |

## Checked by

The `conventions` skill and `code-review`, whose greps find a file straight in `domain/`, a key set outside
`source/` and a repository that holds a store.
