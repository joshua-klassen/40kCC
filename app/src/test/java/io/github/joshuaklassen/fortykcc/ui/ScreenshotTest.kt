package io.github.joshuaklassen.fortykcc.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceKind
import io.github.joshuaklassen.fortykcc.data.reference.ResourceReferenceDataRepository
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.joshuaklassen.fortykcc.TestData
import io.github.joshuaklassen.fortykcc.domain.logic.LiveRoundCalculator
import io.github.joshuaklassen.fortykcc.domain.model.PlayerWithTeams
import io.github.joshuaklassen.fortykcc.ui.adaptive.rememberListDetailState
import io.github.joshuaklassen.fortykcc.ui.feature.events.EventsContent
import io.github.joshuaklassen.fortykcc.ui.feature.events.EventsUiState
import io.github.joshuaklassen.fortykcc.ui.feature.games.GamesContent
import io.github.joshuaklassen.fortykcc.ui.feature.games.GamesUiState
import io.github.joshuaklassen.fortykcc.ui.feature.liveround.LiveRoundContent
import io.github.joshuaklassen.fortykcc.ui.feature.liveround.LiveRoundUiState
import io.github.joshuaklassen.fortykcc.ui.feature.roster.RosterContent
import io.github.joshuaklassen.fortykcc.ui.feature.roster.RosterUiState
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Layout regression tests for the four main screens at compact (phone), medium (small tablet /
 * unfolded foldable) and expanded (tablet landscape) widths.
 *
 * Record baselines:  ./gradlew :app:recordRoborazziDebug
 * Verify in CI:      ./gradlew :app:verifyRoborazziDebug
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    // A small tolerance absorbs anti-aliasing differences between operating systems.
    private val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))

    private fun capture(name: String, content: @Composable () -> Unit) {
        compose.setContent { FortyKccTheme(darkTheme = false) { content() } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options)
    }

    private val reference = ResourceReferenceDataRepository(ApplicationProvider.getApplicationContext())
    private val factionNames = reference.items(ReferenceKind.FACTION).associate { it.key to it.name }
    private val missionNames = listOf(ReferenceKind.PRIMARY_MISSION, ReferenceKind.DEPLOYMENT)
        .flatMap { reference.items(it) }
        .associate { "${it.kind}:${it.key}" to it.name }

    // ------------------------------------------------------------ Live

    private val live = LiveRoundUiState(
        loading = false,
        tournaments = TestData.tournaments,
        tournament = TestData.tournament,
        round = TestData.round1,
        games = TestData.liveGames,
        predictions = TestData.predictions,
        projection = LiveRoundCalculator.project(TestData.liveGames),
        factionNames = factionNames,
    )

    @Composable
    private fun Live() = LiveRoundContent(live, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})

    @Test @Config(sdk = [35], qualifiers = COMPACT) fun liveCompact() = capture("live_compact") { Live() }
    @Test @Config(sdk = [35], qualifiers = MEDIUM) fun liveMedium() = capture("live_medium") { Live() }
    @Test @Config(sdk = [35], qualifiers = EXPANDED) fun liveExpanded() = capture("live_expanded") { Live() }

    @Test @Config(sdk = [35], qualifiers = COMPACT)
    fun liveCompactDark() {
        compose.setContent { FortyKccTheme(darkTheme = true) { Live() } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/live_compact_dark.png", roborazziOptions = options)
    }

    // ------------------------------------------------------------ Games

    private val games = GamesUiState(
        loading = false,
        games = TestData.liveGames,
        tournaments = TestData.tournaments,
        predictions = TestData.predictions,
        canAddGames = true,
        factionNames = factionNames,
    )

    @Composable
    private fun Games(selected: Long? = null) {
        val state = rememberListDetailState()
        LaunchedEffect(selected) { selected?.let(state::select) }
        GamesContent(games, state, {}, {}, {}, {}, { _, _ -> }, {}, {}, {})
    }

    @Test @Config(sdk = [35], qualifiers = COMPACT) fun gamesCompact() = capture("games_compact") { Games() }
    @Test @Config(sdk = [35], qualifiers = MEDIUM) fun gamesMedium() = capture("games_medium") { Games() }
    @Test @Config(sdk = [35], qualifiers = EXPANDED) fun gamesExpanded() = capture("games_expanded") { Games(selected = 3) }

    // ------------------------------------------------------------ Events

    private val events = EventsUiState(
        loading = false,
        tournaments = TestData.tournaments,
        gamesPerRound = mapOf(TestData.round1.id to 5),
        hasTeams = true,
        missionNames = missionNames,
    )

    @Composable
    private fun Events(selected: Long? = null) {
        val state = rememberListDetailState()
        LaunchedEffect(selected) { selected?.let(state::select) }
        EventsContent(events, state, {}, {}, {}, { _, _ -> }, { _, _ -> }, {})
    }

    @Test @Config(sdk = [35], qualifiers = COMPACT) fun eventsCompact() = capture("events_compact") { Events() }
    @Test @Config(sdk = [35], qualifiers = MEDIUM) fun eventsMedium() = capture("events_medium") { Events() }
    @Test @Config(sdk = [35], qualifiers = EXPANDED) fun eventsExpanded() = capture("events_expanded") { Events(selected = TestData.tournament.id) }

    // ------------------------------------------------------------ Roster

    private val roster = RosterUiState(
        loading = false,
        players = TestData.players.map { PlayerWithTeams(it, listOf(TestData.team)) },
        teams = TestData.teams,
        factionNames = factionNames,
    )

    @Composable
    private fun Roster(selected: Long? = null) {
        val state = rememberListDetailState()
        LaunchedEffect(selected) { selected?.let(state::select) }
        RosterContent(roster, state, {}, {}, {}, {}, {}, {})
    }

    @Test @Config(sdk = [35], qualifiers = COMPACT) fun rosterCompact() = capture("roster_compact") { Roster() }
    @Test @Config(sdk = [35], qualifiers = MEDIUM) fun rosterMedium() = capture("roster_medium") { Roster() }
    @Test @Config(sdk = [35], qualifiers = EXPANDED) fun rosterExpanded() = capture("roster_expanded") { Roster(selected = 1) }

    private companion object {
        const val COMPACT = "w411dp-h891dp-port-xxhdpi"
        const val MEDIUM = "w720dp-h1100dp-port-xhdpi"
        const val EXPANDED = "w1280dp-h800dp-land-mdpi"
    }
}
