# 40kCC Implementation Plan: Foundation and Adaptive UI

_Written 2026-11-26. It builds on [CODE_REVIEW.md](CODE_REVIEW.md), and the § references below point to sections there._

## Goal and constraints

- **Target:** an adaptive Android app for **phones and tablets**, covering compact, medium and expanded widths in portrait and landscape, plus foldables and multi-window. Car screens are out of scope.
- **No users yet:** the schema can change freely. There will be **no migrations before the first real release**; you uninstall the app or clear its data to pick up a schema change.
- **Phase A** (review Phases 0 and 1 merged) builds a stable, testable foundation. **Phase B** (review Phase 2) makes the UI adaptive. Release work (signing, R8, store listing) is out of scope.
- **Ground rule:** every milestone leaves `main` building, CI green, and the app launchable. Work happens on feature branches, one PR per milestone.

## Confirmed decisions

_Confirmed with the project owner on 2026-11-26._

| # | Decision | Choice | Why |
|---|---|---|---|
| D1 | Dependency injection | **Hilt** (with KSP) | Standard for Android. Gives `hiltViewModel()` with `SavedStateHandle` for nav arguments, and makes fakes easy in tests |
| D2 | Package / applicationId | **`io.github.joshuaklassen.fortykcc`**, renamed in A1 | The refactor touches every file anyway, and Play rejects `com.example.*`. Kotlin packages can't start with a digit, hence `fortykcc` |
| D3 | Opponents | **Free text on the game**: optional opponent name, plus faction and detachment. `player_02` is dropped | You track *your* team, and opponents change every event |
| D4 | Which team a game counts for | **One team per tournament**: `Tournament.teamId` is required. A game's team comes from round → tournament | Live Round currently guesses the team from `player.team[0]`, which breaks once a player is on two teams. Your team is fixed for an event |
| D5 | Historical data | **A `prediction_change` event table**, with all other history computed by query | The current table copies everything on every edit and has bugs (§3.3). Prediction changes over time are the only thing that can't be derived from other data |
| D6 | Reference data keys | **Stable keys** (e.g. `faction_necrons`), with display names still translated in resources | Today the database stores localised strings, so switching the phone's language breaks lookups and history |
| D7 | Minimum SDK | **Keep 27** and enable core-library desugaring for `java.time` | No reason to drop devices |
| D8 | Live Round thresholds | **Keep the current rule:** red when the total ≤ games × 10 − 6, green when ≥ games × 10 + 6, yellow in between | Confirmed as intended. It will now be covered by tests |

---

# Phase A: Stabilise and re-architect (review Phases 0 and 1)

### Target architecture

```
app/src/main/java/<pkg>/
  data/
    db/          AppDatabase, entities, DAOs, converters, seed
    reference/   ReferenceDataRepository (factions, missions, deployments from resources)
    repository/  PlayerRepository, TournamentRepository, GameRepository (interfaces + Room impls)
  domain/        pure Kotlin: LiveRoundCalculator, WtcScoring, validators, models
  di/            Hilt modules
  ui/
    navigation/  type-safe routes, AppNavHost
    feature/
      liveround/ LiveRoundScreen, LiveRoundViewModel, LiveRoundUiState
      games/     ...
      tournaments/
      roster/    players + teams
      reference/
      history/
    components/  shared composables (PickerField, ScoreBadge, EmptyState, ...)
    theme/
```

Rules:
- Screens receive a `UiState` and send events up through lambdas. They never touch repositories.
- ViewModels expose `StateFlow<UiState>` built with `stateIn(viewModelScope, WhileSubscribed(5_000), …)`.
- DAOs have **only** `suspend` functions and `Flow` return types, so Room can't be called on the main thread.
- Each multi-table write is **one `@Transaction` DAO method** that uses the IDs returned by `@Insert`.
- Data classes carry no UI strings. The `CoreObject.getCoreColumns()` maps go away, and UI mappers take their place.

### A1. Build and repository hygiene (≈0.5 day)

1. **Fix the failing test:** update `ConstantsTest` to `Int` colours so CI goes green before anything else changes. `COLORS` is deleted later in A2; this just unblocks CI now.
2. **`app/build.gradle.kts`:**
   - replace `tasks.withType<KotlinCompile> { kotlinOptions {…} }` with `kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_21) } }`
   - delete the `composeOptions { … }` block and the `composeCompiler` catalog entry
   - add `isCoreLibraryDesugaringEnabled = true` (D7)
3. **Dependencies:**
   - **Remove:** `constraintlayout`, `recyclerview`, `appcompat`, `material` (Views), `room-guava`, `room-paging`, `accompanist-drawablepainter`, `runtime-livedata`, `lifecycle-livedata-ktx`
   - **Add:** `kotlinx-serialization` plugin and JSON (type-safe navigation), `lifecycle-viewmodel-compose`, `hilt-android`, `hilt-compiler` (ksp), `hilt-navigation-compose`, `desugar_jdk_libs`, `material3-adaptive`, `material3-adaptive-layout`, `material3-adaptive-navigation`, `material3-adaptive-navigation-suite`, `material3-window-size-class`
   - **Tests:** `room-testing`, `kotlinx-coroutines-test`, `turbine`, `robolectric`, `androidx.test:core`
   - Regenerate `app/gradle.lockfile` (`--write-locks`), and remove the meaningless `writeDependencyLocks=false` from `gradle.properties`
4. **Dependency verification:** either regenerate `gradle/verification-metadata.xml` (`--write-verification-metadata sha256`) or drop `--dependency-verification strict` from CI. I recommend regenerating it, since the README already promises it.
5. **Repository files:**
   - `git rm --cached local.properties`
   - add `.kotlin/` to `.gitignore`
   - trim the leading spaces in `libs.versions.toml`
   - lower `-Xmx6g` to `-Xmx3g`
6. **Rewrite the README** for the real toolchain (Gradle 8.13, AGP 8.13.2, Kotlin 2.1.20, JDK 21), and remove the reference to the deleted `tools/dependency-integrity.ps1`.
7. **Package rename (D2):** in Android Studio, use Refactor → Rename package, then update `namespace` and `applicationId`.

**Exit:** `assembleDebug`, `lintDebug` and `testDebugUnitTest` all pass locally and in CI.

### A2. Schema redesign (≈1 day)

Rewrite the entities from scratch at `version = 1`, delete `app/schemas/.../1.json` and let it regenerate, and delete `DatabaseMigrations.kt`.

| Entity | Change | Fixes |
|---|---|---|
| `Player` | `id`, `name`, `nickname?`, `preferredFactionKey?` | D6 |
| `Team` | `id`, `name` (unique index) | |
| `PlayerTeamCrossRef` | keep (roster membership) | |
| `Tournament` | `id`, `name`, `date: LocalDate`, **`teamId` FK (required, `RESTRICT`)**. **Drop `roundCount`** and derive it instead | D4, stale count |
| `Round` | **add `tournamentId` FK (CASCADE)**, `number`, `primaryMissionKey`, `secondaryMissionKey`, `deploymentKey`, unique (`tournamentId`, `number`). **Delete `TournamentRoundCrossRef`** | a round belongs to exactly one tournament; removes orphan rounds (§4.4) |
| `Game` | `id`, `roundId` FK (the team comes from round → tournament, D4), `playerId` FK, `playerFactionKey`, `playerDetachment?`, `opponentName?`, `opponentFactionKey`, `opponentDetachment?`, `initialPredictionId?` FK, `currentPredictionId?` FK, outcome columns (`playerScore?`, `opponentScore?`, `playerTeamPoints?`, `opponentTeamPoints?`) | merges `LiveRound` and `Outcome` into `Game`; fixes §3.2, §3.5, §4.8 |
| `Prediction` | keep; fix the ranges so they don't overlap: Volatile 0–4, Disadvantage 5–8, Close 9–11, Advantage 12–15, Guaranteed 16–20 | §4.7 |
| `PredictionChange` (new) | `id`, `gameId` FK (CASCADE), `predictionId` FK, `changedAt: Instant` | D5, §3.3 |
| **Deleted** | `LiveRound`, `Outcome`, `HistoricalRoundData`, `TournamentRoundCrossRef`, and every `*Expanded` / `*WithX` class that is no longer needed | |

Other A2 tasks:
- Remove the redundant primary-key indices, and keep an index on every FK column.
- **FKs are no longer `deferred = true`.** Validation happens before the write, so failures show up at the call site.
- **Seed predictions** inside `Callback.onCreate` with `db.execSQL(...)` instead of the async `INSTANCE?.let { scope.launch }`. The old approach races and could leave the table empty.
- **Database builder:**
  - remove `fallbackToDestructiveMigration()`
  - in **debug builds only**, use `fallbackToDestructiveMigration(dropAllTables = true)` so schema churn during development doesn't need an uninstall
  - release builds get no fallback (§3.4)
  - the builder moves into a Hilt `@Provides @Singleton` (A5)
- Converters: `LocalDate` ↔ `String` (ISO) and `Instant` ↔ `Long`.

**Exit:** the schema JSON is exported, and a `RoomDatabase` builds in an in-memory test.

### A3. DAOs and repositories (≈1.5 days)

1. **DAOs** (`PlayerDao`, `TeamDao`, `TournamentDao`, `RoundDao`, `GameDao`, `PredictionDao`):
   - reads are `Flow<…>` for observed data and `suspend` for one-shot lookups
   - every list query has `ORDER BY`
   - relation POJOs only where a screen needs them: `PlayerWithTeams`, `TeamWithPlayers`, `TournamentWithRounds`, `GameDetails` (game + player + team + round + tournament + predictions)
   - the live-round query filters **in SQL**: `WHERE roundId = :roundId`, since the team is implied by the round's tournament (replaces the in-memory filter at `LiveRoundScreen.kt:401-421`)
   - deleting a team that is used by a tournament is blocked (`RESTRICT`). The UI explains why and lists the tournaments involved
2. **`@Transaction` write methods:**
   - `createTournament(tournament, rounds): Long`, which inserts the tournament and then its rounds with the new ID (replaces the `.last()` lookups, §4.3)
   - `createGame(game): Long`, which inserts the game and writes the first `PredictionChange` if `initialPredictionId != null`
   - `updatePrediction(gameId, predictionId)`, which updates `currentPredictionId` and inserts a `PredictionChange`
   - `recordOutcome(gameId, scores)`, which writes the outcome columns computed by `WtcScoring` (A4)
   - `setPlayerTeams(playerId, teamIds)`, which replaces the cross-refs
3. **Repositories:** one per aggregate, as interfaces (`PlayerRepository`, `TournamentRepository`, `GameRepository`) with `Room*` implementations. They map entities to domain models. Delete the 16 pass-through repository/ViewModel/factory triples.
4. **`ReferenceDataRepository`:**
   - parse the factions, missions and deployments arrays **once** (Hilt `@Singleton`)
   - return `ReferenceItem(key, nameResId/name, iconResId?, details)`
   - keep the drawable **resource IDs**, not `Drawable` instances (fixes the eager loading in §4.12)
   - add a stable `key` to each XML entry (D6); only the display strings stay translated

**Exit:** DAO tests (A8) cover every transaction method, cascade deletes, ordering and the FK checks.

### A4. Domain logic (≈0.5 day, pure Kotlin, fully unit-tested)

- **`WtcScoring.teamPoints(playerScore, opponentScore)`:** extracted from `OutcomeScreen.calculatePoints()`. Table-driven tests cover differentials 0, 5, 6, 10, 11, 50, 51 and 100, and negative differentials.
- **`LiveRoundCalculator.project(games, predictions)`:** returns `Projection(low, mid, high, lossThreshold, winThreshold, statusLow/Mid/High)`.
  - It replaces the top-level `private var` state in `LiveRoundScreen.kt:58-62` (§4.11).
  - It implements the confirmed threshold rule (D8): loss at ≤ `n × 10 − 6`, win at ≥ `n × 10 + 6`.
  - Tests cover all games complete, all predicted, a mix, zero games, and edge thresholds.
  - Simplify the current loop, which recomputes the mid total and all three colours on every iteration: compute the totals once, then classify each.
- **Validators:**
  - `GameDraft.validate()` checks that player, round and both factions are set (replaces the `0` sentinels, §3.5)
  - `TournamentDraft.validate()` checks for a non-empty name, a team, at least one round, and unique round numbers
  - `PlayerDraft.validate()`
  - each returns a list of field errors for the UI

### A5. Dependency injection (≈0.5 day)

- `@HiltAndroidApp` on the application class, `@AndroidEntryPoint` on `MainActivity`.
- `DatabaseModule`: database, DAOs. `RepositoryModule`: binds the interfaces. `DispatchersModule`: an `@IoDispatcher` for the occasional non-Room work.
- **Delete** `Constants.kt`'s global `lateinit` ViewModels and data objects, the per-entity `ViewModelFactory` classes, and the repository fields on `Application40kCC`.

### A6. Navigation (≈0.5 day)

- **Type-safe routes:** `@Serializable` objects and classes, e.g. `LiveRoute`, `GamesRoute`, `GameDetailRoute(gameId: Long)`, `GameEditRoute(gameId: Long?)`, `TournamentsRoute`, `TournamentEditRoute(id: Long?)`, `RosterRoute`, `PlayerEditRoute(id: Long?)`, `TeamEditRoute(id: Long?)`, `ReferenceRoute(kind)`, `HistoryRoute`.
- Arguments reach ViewModels through `SavedStateHandle.toRoute<…>()`.
- **Back and dismiss** use `popBackStack()` / `navigateUp()`. Top-level switches use `popUpTo(startDestination) { saveState = true }`, `launchSingleTop`, `restoreState` (§4.6).
- The NavHost moves out of the inner `Surface` so `DataObject` construction no longer runs on recomposition (§4.12).

### A7. Feature ViewModels and screens (≈4–5 days)

Port the features **one at a time** in dependency order, so each PR is small and testable. **In Phase A each screen keeps roughly its current look**, because the adaptive layout comes in Phase B. The goal is correct behaviour on top of the new architecture.

Common pattern for every feature:

```kotlin
data class XUiState(val loading: Boolean = true, val items: List<XItem> = emptyList(), val error: UserMessage? = null)
@HiltViewModel class XViewModel @Inject constructor(repo: XRepository, savedState: SavedStateHandle) : ViewModel()
@Composable fun XRoute(vm: XViewModel = hiltViewModel(), ...) { val state by vm.state.collectAsStateWithLifecycle(); XScreen(state, onEvent = vm::onEvent) }
@Composable fun XScreen(state: XUiState, onEvent: (XEvent) -> Unit)   // stateless and previewable
```

- **Edit forms:** the ViewModel holds a `Draft` in `SavedStateHandle`-backed state, initialised **once** from the database. This permanently fixes the dropdowns snapping back (§4.1) and the `remember { null }` outcome bug (§4.2).
- **Errors:** a single app-level `SnackbarHostState`, fed by a `UserMessageBus` (a `Channel<UserMessage>` injected as a singleton) or by each `UiState.error` consumed through `LaunchedEffect`. Delete `ErrorHandling` and its leaked scopes (CODE_REVIEW §5), and use `Log`/Timber instead of `println`.
- **Side effects** such as navigating away when there's nothing to show run only from `LaunchedEffect` or event handlers, never from the composable body (§4.5).
- **Lists** use `LazyColumn(items, key = { it.id })`, so row state is keyed (§4.10).

Order and specifics:

1. **Reference** (factions, missions, deployments): read-only, the simplest start. Proves the pattern.
2. **Teams:** list plus create/edit/delete. Deleting a team used by a tournament is blocked, with an explanation.
3. **Players:** list plus edit, with team multi-select through `setPlayerTeams`. Fixes the crashes in §3.6: no `!!`, no `team[0]`.
4. **Tournaments and rounds:** create a tournament **with its team and rounds in one draft**, saved in one transaction. Cancelling saves nothing (§4.4). Edit adds and removes rounds within the same draft.
5. **Games:**
   - create and edit a game with a pairing (your player, plus the opponent's name, faction and detachment) and an initial prediction
   - the player picker lists the tournament team's members first. Others can still be picked, with a warning
   - edit uses `copy()` semantics through the draft (§3.2)
   - record the outcome with live WTC calculation
   - the game detail shows the prediction timeline from `PredictionChange`
6. **Live Round:**
   - pick tournament and round, with the team shown from the tournament (remembered in `SavedStateHandle`, and the last choice saved in DataStore)
   - the list of games, with the current prediction changeable inline through `updatePrediction`
   - projection totals from `LiveRoundCalculator`
   - empty states ("Create a tournament and a team first") with action buttons, instead of a snackbar and a forced redirect
7. **History:** wire it up properly. Filter by tournament, team, player or faction, and show the prediction-accuracy summary (initial prediction compared with actual team points). Make it reachable from navigation (§4.9).

### A8. Testing (runs alongside A2–A7)

| Layer | Tooling | Scope |
|---|---|---|
| Domain | JUnit 4 | `WtcScoring`, `LiveRoundCalculator`, validators: 100% branch coverage |
| DAO | Robolectric + `Room.inMemoryDatabaseBuilder` + Turbine | every query and transaction, cascade/FK behaviour, ordering, prediction seed |
| ViewModel | `kotlinx-coroutines-test`, fake repositories, Turbine | state transitions, validation errors, save/delete flows, `SavedStateHandle` restore |
| UI | Compose UI tests on Robolectric (`createComposeRule`) | each screen renders loading, empty, content and error states; key interactions (pick a prediction, then the value sticks) |
| Smoke | the existing `MainActivityLaunchTest` (instrumented) plus a navigation test | open every top-level destination without a crash |

CI runs `testDebugUnitTest` (which covers Robolectric) on every push. Instrumented tests run locally or on a nightly emulator job.

### A9. Cleanup and exit criteria for Phase A

Delete or replace: `CoreObject`, `CoreObjectCompose`, `ObjectScreen`, `ErrorHandling`, the `Constants.kt` globals, `DataObject`, `DatabaseMigrations.kt`, and the old `*_compose` helpers. Remove `@file:Suppress("unused")` and keep lint at zero new warnings.

Move every user-visible string into `strings.xml`, and add DE/ES/FR entries (machine-translated placeholders marked `tools:ignore="MissingTranslation"` until they're reviewed).

**Phase A is done when:**
- [ ] every critical and functional item in CODE_REVIEW §3–§4 is closed (see the traceability table below)
- [ ] no DAO method can run on the main thread (no non-suspend, non-Flow reads)
- [ ] no global mutable state remains, and no screen touches a repository
- [ ] all tests are green in CI, and domain and DAO coverage targets are met
- [ ] every screen survives rotation and process death (`adb shell am kill` while backgrounded) without losing a draft

---

# Phase B: Adaptive UI for phones and tablets (review Phase 2)

Starting point: Phase A screens are stateless `XScreen(state, onEvent)` composables. Phase B is mostly **layout work**; ViewModels barely change.

### B1. App shell and window size (≈1 day)

- Compute `currentWindowAdaptiveInfo()` once at the root and pass it down. Never read `Configuration` or the screen size directly.
- **`NavigationSuiteScaffold`** with five top-level destinations, replacing the 9-card Home grid:
  1. **Live** (the start destination, since it's the app's main in-game use)
  2. **Games**
  3. **Events** (tournaments and rounds)
  4. **Roster** (players and teams, with tabs)
  5. **Reference** (factions, missions, deployments, with tabs or a segmented button)

  History is reachable from Games and Events.
  The suite switches automatically: **navigation bar** on compact, **navigation rail** on medium and expanded, and optionally a **drawer** on extra-large widths.
- **Edge-to-edge:** `enableEdgeToEdge()` with correct `WindowInsets` handling. `targetSdk 36` enforces edge-to-edge, and the current nested `Scaffold`s will double-pad. Use **one** `Scaffold` per pane, not one at the root and another per screen.
- Predictive back (`android:enableOnBackInvokedCallback="true"`), checked on each pane transition.

### B2. List–detail screens (≈2–3 days)

Use `NavigableListDetailPaneScaffold` (material3-adaptive) for:

| Feature | List pane | Detail pane | Extra pane |
|---|---|---|---|
| Games | games grouped by event and round, filter chips (team, event) | game detail: pairing, prediction timeline, outcome | edit form (on expanded widths) |
| Events | tournaments with date and round count | rounds of the tournament with missions and deployment | round edit |
| Roster | players / teams (tabs) | player: teams, faction, game record. Team: members, results | |
| Reference | factions / missions / deployments | full entry with icon and rules text | |
| History | filtered results | per-game timeline and accuracy | |

Behaviour:
- **Compact:** one pane at a time, and back returns from detail to the list.
- **Medium / expanded:** list and detail side by side. Selection is highlighted, and the detail shows an empty-state hint when nothing is selected.
- Selection survives rotation and fold/unfold. The scaffold navigator's state is saveable, so tie it to `SavedStateHandle`.

### B3. Forms that adapt (≈1–1.5 days)

Replace today's `Dialog`-in-a-FAB pattern.
- **Compact:** a full-screen edit destination with a top app bar (Close / Save).
- **Medium / expanded:** the form opens in the **detail or extra pane**, or in a dialog capped at about 560 dp wide for quick creates such as a new team.

Form components:
- a shared `PickerField` (a read-only `OutlinedTextField` with an `ExposedDropdownMenuBox`) to replace the custom `DropDownList`
- a searchable faction picker, since there are 131 entries
- number fields with IME `Number`/`Next`/`Done`, and inline validation messages from A4

Two-column form layout when the width is at least 600 dp, for example the player and opponent side by side on the game form.

### B4. Live Round layout (≈1.5 days)

The showcase screen.
- **Compact:** a sticky projection header (Low / Mid / High chips coloured by status), then a `LazyColumn` of game cards. Tap a card to open a bottom sheet for changing the prediction or entering the outcome.
- **Medium / expanded:** `SupportingPaneScaffold`. The main pane is a grid of game cards (`LazyVerticalGrid(GridCells.Adaptive(280.dp))`); the supporting pane holds the projection, thresholds and a "points needed to win" breakdown.
- Status is shown by **colour plus an icon or label** (not colour alone), and the projection must stay readable from arm's length on a tablet lying on the table: large `displaySmall` numerals.
- Replace `ScaledText`'s fixed `width(100.dp)` columns with responsive cards. Delete `ScaledText` unless the card layout still needs it.

### B5. Tables and dense data (≈0.5 day)

On expanded widths, Games and History can switch from cards to a table-like `LazyColumn` with weighted columns (`Modifier.weight`), not fixed dp widths or `horizontalScroll(ScrollState(1))`. Cards remain the compact layout.

### B6. Input, accessibility and theming (≈1 day)

- **Keyboard and mouse on tablets:**
  - logical focus order
  - `Enter` submits forms and `Esc` closes panes and dialogs
  - `Ctrl+N` for a new item on list screens (listed in the keyboard shortcuts helper)
  - hover and right-click context menus on list rows (edit / delete)
- **Accessibility:**
  - touch targets of at least 48 dp
  - `contentDescription` on every icon, including the faction icons
  - TalkBack-friendly merged semantics on cards
  - font scale up to 200% without clipping (test at `fontScale = 2f`)
  - contrast against Material 3 roles. Retire the raw `COLORS` map (pure `0xFF00FF00` green and the like) in favour of theme-aware status colours with light and dark variants.
- **Theme:** keep the existing light and dark schemes, and add Material You dynamic colour on Android 12+ behind a setting. Define spacing tokens (`dimens`), replacing the scattered `margin_small` padding.

### B7. Large-screen behaviour (≈0.5 day)

- No `screenOrientation` lock and resizable activities. Android 16 ignores orientation and resizability restrictions on displays of 600 dp and wider for `targetSdk 36` apps anyway.
- Multi-window and split-screen at any size. Drafts are kept across resizes, which Phase A's `SavedStateHandle` drafts already guarantee.
- Foldables: test table-top and book postures. On hinge-aware layouts, list and detail split at the fold through the adaptive scaffold's default pane expansion.

### B8. Verification for Phase B (runs alongside B1–B7)

- **Previews:** every `XScreen` has `@PreviewScreenSizes` (or phone/foldable/tablet `@Preview`s) plus `@PreviewFontScale` and light/dark variants.
- **Screenshot tests:** **Roborazzi** (runs on Robolectric in CI) at compact, medium and expanded widths for Live, Games, Events and Roster, so a layout regression fails CI.
- **Manual device matrix:**
  - Pixel phone emulator (portrait and landscape)
  - Pixel Fold emulator (folded and unfolded)
  - Pixel Tablet emulator (both orientations)
  - the resizable emulator, swept through every width class
  - split-screen at 50/50 and 30/70
- **Checklist:** Google's *Large screen app quality* guidelines, aiming for **Tier 2 (large-screen optimised)**: layout, multi-window continuity, keyboard/mouse basics.

**Phase B is done when:**
- [ ] the navigation suite shows the correct bar or rail for each width class
- [ ] every list screen shows list and detail side by side at 840 dp and wider, and single-pane with correct back behaviour on compact
- [ ] there are no fixed-width columns or horizontal-scroll tables
- [ ] screenshot tests at three widths are green in CI
- [ ] the device matrix and the large-screen Tier 2 checklist pass

---

## Implementation status (2026-11-27)

**Phases A and B are implemented** in the working tree (not yet committed). The code was written directly in its final adaptive form rather than as 17 separate PRs, because there were no users to protect and porting the old screens first would have meant writing every screen twice.

**Verified:**
- `assembleDebug`, `lintDebug` (0 errors) and `verifyRoborazziDebug` (77 tests: domain, database, ViewModel, Compose UI and 13 screenshots at three widths) pass with `--dependency-verification strict`.
- The instrumented smoke test passes on an Android 16 emulator.
- Walked through by hand on the emulator at phone size (1080×2400) and tablet size (2560×1600): create a team, player, tournament and game, change a prediction, enter a result, view the timeline. Resizing between phone and tablet kept all state, and a form draft survived the process being killed.

**Deviations from the plan, and why:**

| Plan | What was done | Why |
|---|---|---|
| Kotlin 2.1.20 | Kotlin 2.3.21 with KSP 2.3.14 | Current AndroidX and Hilt libraries ship metadata that 2.1 can't read |
| Hilt latest | Hilt 2.57.2 | Hilt 2.59+ requires AGP 9. Upgrading AGP was out of scope |
| D7 core-library desugaring | Not needed | `java.time` is built into API 26+, and minSdk is 27 |
| `PlayerRepository` | `RosterRepository` | It covers players *and* teams, matching the Roster screen |
| B3 forms in the detail/extra pane on tablets | Forms are dialog destinations: full screen on phones, a centred 640 dp sheet on wider windows | One code path, the same back behaviour everywhere, and list–detail selection is never disturbed |
| D6 "add a stable key to each XML entry" | The key is the existing array resource name (e.g. `Necrons`) | Already language-independent, so no XML changes were needed. The duplicate DE/ES/FR copies of the reference data were deleted, since they were identical to English |
| A9 placeholder translations | Real DE/ES/FR translations of all UI strings | |

**Follow-up change (2026-11-27):**
- Rounds no longer have a secondary mission. The field, the Secondary missions reference data and its tab were removed.
- Each side of a game now records several detachments and one Force Disposition.
- Schema version 2 (pre-release reset, no migration).
- The 11 category icons, which were all the same placeholder cog, now hold distinct Material Symbols and are used for navigation, tabs and empty states.

**Known gaps:**
- Lint reports 10 warnings: 7 "should be a plural" suggestions, plus 3 about the old launcher-icon bitmaps and the deployment maps existing only at mdpi.
- uiautomator can't see the label inside Material 3's extended FABs. TalkBack reads them, but automation must tap them by position.
- Not tested on a physical tablet or foldable, with a hardware keyboard, or with TalkBack. The emulator runs used `wm size` to simulate a tablet.
- The `aapt2` checksums for Linux and macOS were added by hand (see the README). CI hasn't run yet, so the first push is the real test of strict verification on Linux.

## Traceability: CODE_REVIEW findings and where they're fixed

| Review item | Fixed in |
|---|---|
| §3.1 main-thread DB reads | A3 (suspend/Flow-only DAOs), A7 |
| §3.2 game edit erases data | A2 (merged Game), A7 drafts |
| §3.3 player-2 team / `get(0)` | A2 (D5 replaces the snapshot table) |
| §3.4 destructive migration | A2 (debug-only fallback) |
| §3.5 `0` sentinel FK failures | A2 (nullable FKs), A4 validators |
| §3.6 `!!` / index crashes | A3 reference repo, A7 Players / Live Round |
| §4.1 dropdowns snap back | A7 drafts in ViewModel |
| §4.2 `remember { null }` outcome | A7 Games |
| §4.3 insert + `.last()` | A3 transactions |
| §4.4 orphan rounds | A2 (Round FK), A7 Tournaments |
| §4.5 side effects in composition | A7 |
| §4.6 back stack growth | A6 |
| §4.7 overlapping predictions | A2 seed |
| §4.8 `"NULL"` detachment | A2 |
| §4.9 Historical screen unreachable | A7 History, B1 nav |
| §4.10 unkeyed list state | A7 `LazyColumn` keys |
| §4.11 global score vars | A4 `LiveRoundCalculator` |
| §4.12 `DataObject` reparsing | A3 `ReferenceDataRepository`, A6 |
| §5 global ViewModels, boilerplate, `ErrorHandling`, hard-coded strings | A3, A5, A7, A9 |
| §6 README, verification, Compose/Kotlin options, unused dependencies, `local.properties`, `.kotlin/`, failing test | A1 |

## Suggested PR sequence and rough effort

These are solo-developer estimates in focused days.

| PR | Contents | Effort |
|---|---|---|
| 1 | A1 hygiene, green CI, package rename | 0.5–1 d |
| 2 | A2 schema, A3 DAOs/repos, DAO tests | 2.5 d |
| 3 | A4 domain and tests, A5 Hilt, A6 navigation skeleton | 1.5 d |
| 4–10 | A7 features in order: Reference, Teams, Players, Events, Games, Live, History (each with ViewModel and UI tests) | 4–5 d |
| 11 | A9 cleanup, strings, Phase A sign-off | 0.5–1 d |
| 12 | B1 shell, edge-to-edge | 1 d |
| 13 | B2 list–detail | 2–3 d |
| 14 | B3 adaptive forms | 1–1.5 d |
| 15 | B4 Live Round layouts | 1.5 d |
| 16 | B5–B7 tables, input, accessibility, theming, large-screen behaviour | 2 d |
| 17 | B8 screenshot tests, device matrix, Phase B sign-off | 1 d |
| | **Total** | **≈ 19–23 focused days** |

## Risks and mitigations

| Risk | Mitigation |
|---|---|
| The big-bang schema change breaks every screen at once | PR 2 keeps a thin compatibility layer: the old screens compile against the new repositories with minimal adapters until each feature is ported in PRs 4–10. If that's too costly, land PRs 2–10 on a long-lived `rework` branch and merge it when Live Round works |
| Material3-adaptive APIs are still changing | Pin through the Compose BOM, and keep scaffold usage in one `ui/adaptive` wrapper so upgrades touch one place |
| Reference data XML needs stable keys across 4 locales | Write a one-off script to add keys from the English names, plus a unit test that every locale has the same key set |
| Robolectric UI tests are flaky or slow | Keep them to state rendering and key interactions, and push layout checks to screenshot tests |
