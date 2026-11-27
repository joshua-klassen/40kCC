# 40kCC

An Android app for captaining Warhammer 40k **team tournaments**: keep your roster, set up
tournaments and their rounds, record each pairing with a prediction, and follow a round live
with a projected team score. Built for **phones and tablets**, with layouts that adapt from a
compact phone to a landscape tablet.

## Features

| Area | What it does |
|---|---|
| **Live** | Pick a tournament round and follow it: game cards with the current prediction or result, and Low / Mid / High team-score projections coloured *and labelled* Losing / Contested / Winning (lose at ≤ games×10−6, win at ≥ games×10+6). Change a prediction or enter a result straight from a card. |
| **Games** | Every pairing grouped by tournament and round, filterable by tournament. Each side records faction, any number of detachments and one Force Disposition (Take and Hold, Purge the Foe, Disruption, Reconnaissance, Priority Assets). Detail shows the pairing, current and initial prediction, the full prediction timeline and the result. |
| **Events** | Tournaments with their team, date and rounds (primary mission and deployment per round). Jump from a round into Live or add a game to it. |
| **Roster** | Players (nickname, preferred faction, teams, record) and teams (members, tournaments). |
| **Reference** | Factions (icon, super faction, detachments), primary missions and deployments (maps), with search. |
| **History** | Finished games filtered by tournament, player or faction, with prediction accuracy (how often the result landed inside the initial prediction). |
| **Results** | Enter victory points; team points are computed with WTC scoring (0–5 difference is 10–10, then one point per 5 VP, 51+ is 20–0). |

**Adaptive layout:** bottom navigation bar on phones, navigation rail on tablets; list and detail
side by side from 840 dp; Live shows a supporting projection pane on wide screens; Games switches
to a table on wide panes; forms are full screen on phones and a centred sheet on tablets.
Keyboard: **Ctrl+N** new item, **Ctrl+S** save a form, **Esc** close a form. Right-click (or
long-press) a list row for Edit / Delete. Light and dark themes, optional Material You colours
(Settings, Android 12+). UI strings in English, German, Spanish and French.

## Architecture

Single-module Kotlin app, Jetpack Compose + Material 3, Room, Hilt, DataStore.

```
app/src/main/java/io/github/joshuaklassen/fortykcc/
  data/db/          Room entities, relations, DAOs (suspend/Flow only), AppDatabase + prediction seed
  data/repository/  RosterRepository, TournamentRepository, GameRepository (interfaces + Room impls)
  data/reference/   factions, missions, deployments parsed from res/values (stable keys)
  data/prefs/       DataStore preferences (dynamic colour, followed round)
  domain/           models, WtcScoring, LiveRoundCalculator, form drafts + validation
  di/               Hilt modules
  ui/navigation/    type-safe routes, app shell (NavigationSuiteScaffold), keyboard shortcuts
  ui/adaptive/      list–detail and supporting-pane wrappers (all material3-adaptive use)
  ui/components/    shared composables (forms, pickers, list rows, empty states)
  ui/feature/       one package per feature: ViewModel + UiState + stateless *Content composable
  ui/theme/         colour schemes, status colours, spacing tokens
```

Rules the code follows:

- Screens render a `UiState` and send events up; they never touch repositories.
- DAOs expose only `suspend` functions and `Flow`s, so nothing can query Room on the main thread.
- Every multi-table write is one `@Transaction` DAO method using the ids `@Insert` returns.
- Edit forms keep their draft in the ViewModel, mirrored to `SavedStateHandle` as JSON, so edits
  survive rotation, resizing, folding and process death, and never "snap back".
- Reference data is stored by stable resource key (e.g. `Necrons`), never by translated name.

### Data model

`Player` ⟷ `Team` (many-to-many) · `Tournament` (played by exactly one team) → `Round` →
`Game` (your player and opponent, each with faction, detachments and Force Disposition; initial + current prediction; result) →
`PredictionChange` (timeline). `Prediction` holds the five bands (Guaranteed 16–20, Advantage
12–15, Close 9–11, Disadvantage 5–8, Volatile 0–4), seeded when the database is created.

The app has no released users yet, so schema changes bump the version (currently 2) without a
migration and debug builds reset the local database. Release builds have no destructive fallback: once the app is
released, every schema change needs a real migration.

## Building

Prerequisites: JDK 21 (Android Studio's bundled JBR works) and the Android SDK (compileSdk 36).

```powershell
.\gradlew.bat --dependency-verification strict :app:assembleDebug
.\gradlew.bat --dependency-verification strict :app:lintDebug
.\gradlew.bat --dependency-verification strict :app:testDebugUnitTest
```

Toolchain: Gradle 8.13, AGP 8.13.2, Kotlin 2.3.21 (KSP 2.3.14), Java 21 bytecode, min SDK 27,
target SDK 36. Versions live in `gradle/libs.versions.toml`.

## Tests

| Suite | What it covers |
|---|---|
| `domain/*Test` | WTC scoring, Live Round projection and thresholds, draft validation and JSON round-trip |
| `data/DatabaseTest` | every DAO transaction on an in-memory database: cascades, the team delete guard, round renumbering, prediction timeline, regression for edits wiping game data |
| `data/ReferenceDataTest` | reference data completeness and stable keys across languages |
| `ui/ViewModelTest` | ViewModels against a real in-memory database: selections, validation, drafts that stick, saving |
| `ui/ComposeUiTest` | key screen states and interactions (Robolectric) |
| `ui/ScreenshotTest` | Live, Games, Events and Roster at compact, medium and expanded widths (Roborazzi) |
| `androidTest/MainActivityLaunchTest` | on a device: every top-level destination opens |

Screenshot baselines are in `app/src/test/screenshots`. After an intended UI change:

```powershell
.\gradlew.bat :app:recordRoborazziDebug
```

CI (`.github/workflows/android.yml`) runs assemble, lint, and `verifyRoborazziDebug` (all unit
tests plus screenshot comparison) with strict dependency verification.

## Dependency integrity

Dependency locking is on for every configuration and `gradle/verification-metadata.xml` holds
SHA-256 checksums for all artifacts. After changing a dependency:

```powershell
.\gradlew.bat --write-verification-metadata sha256 --write-locks :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug :app:verifyRoborazziDebug
```

`aapt2` ships one binary per OS; Gradle only records the one for the machine it runs on, so after
an AGP upgrade add the `-linux` (CI) and `-osx` checksums to the `aapt2` component by hand.

## Icons

Faction icons are the app's own artwork. The category icons (`res/drawable/icon_games.xml`,
`icon_live_round`, `icon_tournaments`, `icon_players`, `icon_teams`, `icon_rounds`, `icon_outcomes`,
`icon_predictions`, `icon_factions`, `icon_primary_missions`, `icon_deployments`) are Material Symbols
(Apache 2.0) standing in for custom art: replace a file with your own single-colour vector of the
same name and the navigation, tabs and empty states pick it up.

## Project documents

- [CODE_REVIEW.md](CODE_REVIEW.md): the review of the previous code base that motivated the rework.
- [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md): the plan, its decisions, and implementation status.
