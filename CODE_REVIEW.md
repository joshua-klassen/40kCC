# 40kCC Code Review

_Reviewed 2026-11-26 against `main` @ `9f79e46` ("AI rework"). Read-only review: no code changed._

## 1. What the app is

40kCC is a single-module **Android app (Kotlin, Jetpack Compose, Room)** for running Warhammer 40k **team tournaments**. As team captain you record your players, the rounds and games, a prediction for each game, and the outcome. The "Live Round" screen then projects the team's score for a round.

| Area | What it does |
|---|---|
| Reference data | Read-only browsers for Deployments, Factions, Primary and Secondary Missions, loaded from XML string arrays (`res/values*/`), translated into EN/DE/ES/FR |
| Players / Teams | CRUD for players (name, nickname, preferred faction) and teams (many-to-many through `PlayerTeamCrossRef`) |
| Tournaments / Rounds | Make a tournament, add rounds (mission + deployment), linked through `TournamentRoundCrossRef` |
| Games | Pairing of player 1 and player 2 (factions, detachments) in a round, plus a prediction and later an outcome |
| Predictions | Seeded on first DB creation: Guaranteed 16–20, Advantage 12–15, Close 9–11, Disadvantage 5–9, Volatile 0–4 |
| Live Round | Pick tournament, round and team. Shows each game's expected or actual result and Low/Mid/High totals, coloured red/yellow/green against ±6 of half the maximum |
| Historical data | A flat, denormalised log row written on every game add/edit and every prediction change. A `historical` route exists but nothing navigates to it |

**Size:** about 7,500 lines of Kotlin across 100 files. 11 Room entities, 16 DAOs, 16 repositories, 16 ViewModels, 8 screens and 6 per-entity "compose" helpers.

**Architecture:** Entity → DAO → Repository → ViewModel → Composable. The ViewModels are created in `MainActivity` and stored in **global `lateinit var`s** (`Constants.kt`), and every screen reads them directly. There is no DI framework.

## 2. Status

- **History:** an alpha (the "Final Patches for Alpha v2" commit), then a dependency and toolchain upgrade, then a final "AI rework" commit (May 2026). It has had no activity for about 6 months.
- **Build:** **it compiles** and produces a debug APK, but the **unit-test step fails**, so CI is red (§6).
- **Runtime:** the last commit very likely broke the app at runtime: database reads on the main thread (§3.1).
- **Tests:** one JVM unit test (`ConstantsTest`, currently failing) and one instrumented launch test. The data and UI logic have no tests.
- **CI:** GitHub Actions runs assemble, lint and unit tests with `--dependency-verification strict` (see the issues below).

## 3. Critical issues (crashes or data loss)

### 3.1 The app will crash on most screens: blocking DB reads on the main thread
The "AI rework" commit removed `.allowMainThreadQueries()` from the Room builder (`data/Application40kCCDatabase.kt`). However, most DAO read methods are still **synchronous** (`fun getAll(): List<T>`, `fun getById(...)`), and the UI calls them **directly from composables** on the main thread:

- `MainActivity.kt:278`, `:302`, `:312` (edit game, edit tournament, historical)
- `LiveRoundScreen.kt:85`, `:131-132`, `:308-309`, `:406`, `:529`
- `GameCompose.kt:43-56`, `PlayerCompose.kt:50`, `:183`, `TournamentCompose.kt:40`
- `EditGameScreen.kt:62`, `:80`
- `ObjectScreen` → `objectCompose.canAdd()`, which runs on every recomposition

Room throws `IllegalStateException: Cannot access database on the main thread` for each of these. Opening Games, Players, Live Round, or any edit screen should crash. The `@WorkerThread` annotations on the repositories are not enforced, so the compiler does not catch this.

Calls made inside `provideCoroutineExceptionScope().launch {}` also run on `Dispatchers.Main`, for example `allGames().last()` after an insert. Those fail too, but the exception handler catches them and shows a snackbar instead of crashing.

**Fix:** make the reads `suspend` or `Flow`, collect them in the ViewModel (`viewModelScope` + `StateFlow`), and have screens observe state. As a stop-gap only, restore `allowMainThreadQueries()`.

### 3.2 Editing a game erases Player 2 and the detachments
`EditGameScreen.kt:94-102` builds the updated `Game` without `player02ID`, `player01FactionDetachment` or `player02FactionDetachment`. These fall back to their defaults (`null`, `"NULL"`), so **every save wipes them**. Use `game.game.copy(predictionID = …, outcomeID = …)` instead.

### 3.3 Historical data records the wrong team for player 2
`HistoricalRoundDataViewModel.kt:65` and `:97` set `player02Team = player01?.team…`, which is a copy-paste error. Both overloads also call `team?.get(0)`, which throws `IndexOutOfBounds` for a player with no team (use `firstOrNull()`).

### 3.4 Destructive migration is enabled
`.fallbackToDestructiveMigration()` with an empty `MIGRATIONS` array means **any future schema bump deletes all user data** without warning. Since the app's whole value is the data it keeps, remove this and write real migrations. Room auto-migrations work well with the exported schema in `app/schemas/`.

### 3.5 Foreign-key violations from "0 = none" sentinels
In `GameCompose.AddObject`, `predictionID` and `roundID` default to `0` and are saved as-is. `lastGame.predictionID!!` is then written to `LiveRound.expectedResult`, an FK with `RESTRICT`. If the user doesn't pick a prediction or round, the deferred FK fails at commit time and the user sees a generic error. `EditGameScreen` has the same problem with `predictionID = 0`. Validate the input before saving, or map 0 to `null`.

### 3.6 Other crash paths
- `PlayerCompose.kt:177-179`: `nickname!!`, `factionName!!` and `team[0]` crash when you edit a player who has no nickname, faction or team. All three are nullable or optional in the schema.
- `LiveRoundScreen.kt:334`, `:383`: `tournaments[i].round[roundIndex]` crashes for a tournament with no rounds.
- `DataObject.kt:19`, `:30`: `!!` on resource lookups. A bad translation file crashes the app at startup.

## 4. Functional bugs

1. **Dropdown selections snap back.** Several dialogs reset `remember`ed state from the original object on every recomposition:
   - `EditLiveRound` (`LiveRoundScreen.kt:531-534`)
   - `PreLiveRoundScreen` (`:311-328`, which also forces `roundIndex = 0`)
   - `EditGame` (`EditGameScreen.kt:84-86`)
   - `PlayerCompose.EditObject` (`:185-186`)

   Picking a new value changes state, which triggers recomposition, and the `if` block puts the original value back. As a result, **you can't change a live round's prediction, and you can't switch round or tournament after the first selection.** Set the initial value inside `remember { … }` instead.
2. **`var outcome: Outcome? = remember { null }`** (`EditGameScreen.kt:60`) is not state, so the assignments at `:299` and `:319` have no effect.
3. **Finding a new row with "insert, then `getAll().last()`"**: `GameCompose:86`, `PlayerCompose:64`, `AddTournamentScreen:73`, `:150`, `EditTournamentScreen:152`, `EditGameScreen:297`. A query without `ORDER BY` has no guaranteed order, and this reads the whole table. `@Insert` already returns the new row ID, so use that.
4. **Orphan rounds.** On the Add Tournament screen, rounds are inserted right away. Pressing Cancel leaves them in the DB with no tournament.
5. **Side effects during composition.** `LiveRoundScreen.kt:142-147` shows a snackbar and calls `navigate("home")` straight from the composable body. That can loop or stack navigations. Use `LaunchedEffect`.
6. **The back stack grows forever.** Home, Cancel and dismiss buttons call `navigate("home")`, `navigate("games")` and similar instead of `popBackStack()`, so the system Back button walks through every screen you've visited.
7. **Overlapping prediction ranges.** Disadvantage (5–9) and Close Game (9–11) both contain 9.
8. **`Game` detachment default is the string `"NULL"`** (`Game.kt`), not `null`, so the UI shows the literal text "NULL".
9. **The Historical screen can't be reached.** It renders `HistoricalRoundData` through `TournamentCompose` (the wrong helper), and `getByTeamName("")` uses `LIKE ''`, which matches only empty team names.
10. **List state is tied to position.** `ObjectScreen` and `AddTournamentScreen` call `remember` inside `forEach` without `key(...)`, so deleting a row moves the expanded/edit state onto the next row. `ScrollState(initial = 1)` is also re-created on every recomposition.
11. **Live Round totals are kept in top-level `private var`s** (`lowEndScore`, `lossThreshold`, …) that are changed during composition. Make them local values.
12. **Reference data is re-parsed on every recomposition.** `DataObject` instances, including all faction drawables, are rebuilt inside `setContent`/`Surface` each time it recomposes.

## 5. Code-quality and architecture issues

- **Global mutable ViewModels** (`Constants.kt`). They are tied to one Activity instance, so after a configuration change or process death they can point at a destroyed owner. They also make the screens untestable. Pass ViewModels in, or use `viewModel()` / Hilt.
- **Boilerplate.** 16 near-identical Repository, ViewModel and Factory triples (about 1,700 lines) mostly forward calls. A generic base, or dropping the repositories that do nothing, would cut a lot of code. ViewModels currently hold no UI state at all; they are just DAO proxies.
- **`ErrorHandling`** builds a new unscoped `CoroutineScope(Main + SupervisorJob())` on every call. These scopes are never cancelled and outlive the screen, so DB writes continue after navigation. It logs with `println` instead of `Log`. Move this work into `viewModelScope`.
- **`@Throws(SQLiteException::class)`** on suspend DAO methods does nothing in Kotlin.
- **`@file:Suppress("unused")`** is on every ViewModel, which hides a lot of dead code (`getByNickname`, `getByFactionName` and so on).
- **Redundant indices.** Every entity indexes its own primary key (`Index("gameID")` and so on), which SQLite already does.
- **Dates.** `Converters` uses `java.util.Date`. `java.time.LocalDate` (desugared for minSdk 27) would be cleaner.
- **Hard-coded UI strings** ("Add a new game", "Change Round", snackbar messages) even though the project ships DE/ES/FR translations.
- **Placeholder identity.** `namespace` and `applicationId` are `com.example.a40kcc`, and Google Play rejects `com.example.*`.
- **Release build.** `isMinifyEnabled = false` and there is no signing config.

## 6. Build, tooling and repository issues

**Results from this review** (`gradlew :app:assembleDebug :app:testDebugUnitTest`, local JDK 26 with the daemon on a JBR 21 toolchain):

| Step | Result |
|---|---|
| `assembleDebug` | ✅ Compiles. A 24 MB debug APK is produced. 2 compiler warnings (below) |
| `testDebugUnitTest` | ❌ **1/1 failing**: `ConstantsTest.colorsMapContainsExpectedEntries` (`ConstantsTest.kt:12`). The last commit changed `COLORS` from `Long` to `Int`, but the test still compares against `Long` literals (`0xff0000ff`), so `assertEquals(Object, Object)` fails. **CI on `main` is red.** |
| Instrumented test | Not run (needs an emulator). Because of §3.1, I expect `MainActivityLaunchTest` to pass, since Home makes no DB calls, while real navigation crashes |
| Compiler warnings | (1) `GameDao.getGameByTournamentId` returns unused `tournamentID, roundID` columns (`SELECT *` over a join). (2) `fallbackToDestructiveMigration()` with no arguments is deprecated |

Two smaller notes:
- An offline build fails because the AGP 8.13.2 `aapt2` artifact isn't cached, so the first build needs network access.
- Building creates an untracked `.kotlin/` folder, which should be added to `.gitignore`.

- **The README is stale.** It lists Gradle 8.10.2, AGP 8.6.1, Kotlin 1.9.24 and Java 17 bytecode. The actual setup is Gradle 8.13, AGP 8.13.2, Kotlin 2.1.20 and **Java 21** bytecode. It also tells you to run `tools/dependency-integrity.ps1`, which the last commit **deleted**.
- **Dependency verification was removed, but CI still requests it.** The last commit deleted `gradle/verification-metadata.xml`, yet CI and the README pass `--dependency-verification strict`. With no metadata file, the flag does nothing, so the supply-chain check the README describes is not actually happening. Either regenerate the metadata or drop the flag and the README section.
- **Mixed Compose compiler configuration.** The Kotlin 2.x `kotlin.plugin.compose` plugin is applied, so `composeOptions { kotlinCompilerExtensionVersion = "1.5.15" }` is dead config and the `composeCompiler` catalog entry is leftover.
- **Deprecated Kotlin options.** `kotlinOptions { jvmTarget }` inside `tasks.withType<KotlinCompile>` is deprecated in Kotlin 2.x and becomes an error in 2.2+. Move to `kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_21) } }`.
- **Dependency locking.** `lockAllConfigurations()` is on, but `gradle.properties` contains a stray `writeDependencyLocks=false`, which Gradle doesn't recognise. Check that `app/gradle.lockfile` still matches the upgraded catalog.
- **`libs.versions.toml` has leading spaces** on the `agp`, `kotlin` and `ksp` lines. This is harmless but suggests a hand edit.
- **Unused dependencies:** `constraintlayout`, `recyclerview`, `appcompat`, `material` (Views), `room-guava`, `room-paging` and `accompanist-drawablepainter` (now deprecated) all appear unused in a Compose-only app.
- **`-Xmx6g`** daemon heap is large for a project this size.
- **Repository hygiene:**
  - _Correction (2026-11-26):_ an earlier version of this review said `local.properties` was committed. It is not; `.gitignore` already excludes it, and `git ls-files` doesn't list it.
  - `reference_backup/` keeps PSDs and a zip of design assets in git. Consider Git LFS or moving them out of the repo.
  - `.github/copilot-instructions.md` tells agents to always add tests, yet the last commit itself broke the one unit test.

## 7. Recommendations (in priority order)

1. **Get the app running again.** Move all DB reads off the main thread: `suspend` DAO methods plus `StateFlow` in ViewModels, observed with `collectAsStateWithLifecycle`. Then run the existing `MainActivityLaunchTest` on an emulator and click through every screen.
2. **Fix the data-loss bugs:** the game edit `copy()` (§3.2), the player-2 team (§3.3), and removing `fallbackToDestructiveMigration` (§3.4).
3. **Fix the `remember` initialisation pattern** so dropdowns work (§4.1), and validate the "0 = none" sentinels before inserting (§3.5).
4. **Replace global ViewModels** with injected or `viewModel()`-scoped ones, and move business logic out of composables into ViewModels:
   - insert-and-link transactions as `@Transaction` DAO methods
   - Live Round scoring as a pure function
5. **Add tests where they're cheap and valuable:**
   - Room DAO tests with an in-memory DB, including FK behaviour
   - a pure unit test for the Live Round scoring and threshold logic
   - a `MigrationTestHelper` test once real migrations exist
   - fix `ConstantsTest` for the `Int` colour map
6. **Clean up the build:** update the README, decide on dependency verification, drop the dead Compose compiler config and unused dependencies, and migrate to `compilerOptions`.
7. **Navigation:** use `popBackStack()` and typed routes (Navigation 2.8+ type-safe destinations). Either wire up the Historical screen properly or remove it.
8. **Before any release:** set a real `applicationId`, turn on R8, add signing, and move hard-coded strings into resources.
