package io.github.joshuaklassen.fortykcc.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.testing.invoke
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.data.DatabaseRule
import io.github.joshuaklassen.fortykcc.data.prefs.UserPreferences
import io.github.joshuaklassen.fortykcc.data.reference.ResourceReferenceDataRepository
import io.github.joshuaklassen.fortykcc.domain.logic.Field
import io.github.joshuaklassen.fortykcc.domain.logic.FieldError
import io.github.joshuaklassen.fortykcc.domain.logic.TeamDraft
import io.github.joshuaklassen.fortykcc.domain.model.Disposition
import io.github.joshuaklassen.fortykcc.ui.feature.common.FormStatus
import io.github.joshuaklassen.fortykcc.ui.feature.events.TournamentEditViewModel
import io.github.joshuaklassen.fortykcc.ui.feature.games.GameEditViewModel
import io.github.joshuaklassen.fortykcc.ui.feature.games.OutcomeEditViewModel
import io.github.joshuaklassen.fortykcc.ui.feature.liveround.LiveRoundViewModel
import io.github.joshuaklassen.fortykcc.ui.feature.roster.PlayerEditViewModel
import io.github.joshuaklassen.fortykcc.ui.feature.roster.RosterViewModel
import io.github.joshuaklassen.fortykcc.ui.feature.roster.TeamEditViewModel
import io.github.joshuaklassen.fortykcc.ui.navigation.GameEditRoute
import io.github.joshuaklassen.fortykcc.ui.navigation.OutcomeEditRoute
import io.github.joshuaklassen.fortykcc.ui.navigation.PlayerEditRoute
import io.github.joshuaklassen.fortykcc.ui.navigation.TeamEditRoute
import io.github.joshuaklassen.fortykcc.ui.navigation.TournamentEditRoute
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val database = DatabaseRule()

    private val reference = ResourceReferenceDataRepository(ApplicationProvider.getApplicationContext())
    private val messages = UserMessageBus()
    private val store = ViewModelStore()

    /** Creates the ViewModel in a store that is cleared after each test, so no coroutines leak between tests. */
    private inline fun <reified T : ViewModel> track(crossinline create: () -> T): T =
        ViewModelProvider.create(store, viewModelFactory { initializer { create() } })[T::class]

    @After
    fun clearViewModels() = store.clear()

    // ------------------------------------------------------------ Live round

    @Test
    fun liveRoundFallsBackToTheFirstTournamentAndProjectsItsGames() = runBlocking {
        val seed = database.seedBasics()
        database.addGame(seed, prediction = "Advantage")
        database.addGame(seed, playerId = seed.blair, prediction = "Close Game")
        val vm = track { LiveRoundViewModel(database.games, database.tournaments, reference, FakeUserPreferencesRepository(), messages) }

        val state = vm.state.awaitMatching { it.games.size == 2 }
        assertEquals(seed.tournamentId, state.tournament?.id)
        assertEquals(1, state.round?.number)
        assertEquals(12 + 9, state.projection.low)
        assertEquals(15 + 11, state.projection.high)
    }

    @Test
    fun liveRoundFollowsTheRememberedSelection() = runBlocking {
        val seed = database.seedBasics()
        database.addGame(seed, roundIndex = 1)
        val prefs = FakeUserPreferencesRepository(UserPreferences(liveTournamentId = seed.tournamentId, liveRoundId = seed.roundIds[1]))
        val vm = track { LiveRoundViewModel(database.games, database.tournaments, reference, prefs, messages) }
        assertEquals(2, vm.state.awaitMatching { it.games.isNotEmpty() }.round?.number)

        vm.select(seed.tournamentId, seed.roundIds[2])
        val switched = vm.state.awaitMatching { it.round?.id == seed.roundIds[2] }
        assertTrue(switched.games.isEmpty())
        assertEquals(seed.roundIds[2], prefs.preferences.first().liveRoundId)
    }

    @Test
    fun changingAPredictionUpdatesTheProjection() = runBlocking {
        val seed = database.seedBasics()
        val game = database.addGame(seed, prediction = "Close Game")
        val vm = track { LiveRoundViewModel(database.games, database.tournaments, reference, FakeUserPreferencesRepository(), messages) }
        vm.state.awaitMatching { it.games.size == 1 }

        vm.changePrediction(game, seed.predictions.getValue("Guaranteed"))
        val state = vm.state.awaitMatching { it.projection.low == 16 }
        assertEquals("Guaranteed", state.games.single().currentPrediction?.name)
    }

    // ------------------------------------------------------------ Game form

    @Test
    fun newGameIsPrefilledFromTheRouteAndPlayerFillsFaction() = runBlocking {
        val seed = database.seedBasics()
        val vm = track { GameEditViewModel(
            database.games, database.tournaments, database.roster, reference, messages,
            SavedStateHandle(GameEditRoute(tournamentId = seed.tournamentId, roundId = seed.roundIds[1])),
        ) }
        val loaded = vm.state.awaitMatching { it.status == FormStatus.EDITING && it.players.size == 2 }
        assertEquals(seed.roundIds[1], loaded.draft.roundId)

        vm.selectPlayer(loaded.players.first { it.player.id == seed.alex })
        val withPlayer = vm.state.awaitMatching { it.draft.playerId == seed.alex }
        assertEquals("Necrons", withPlayer.draft.playerFactionKey)
        assertNull(withPlayer.notOnTeamWarning)
    }

    /** Regression for review §4.1: a picked value must stick instead of snapping back. */
    @Test
    fun pickedValuesStickAcrossStateUpdates() = runBlocking {
        val seed = database.seedBasics()
        val vm = track { GameEditViewModel(
            database.games, database.tournaments, database.roster, reference, messages,
            SavedStateHandle(GameEditRoute(tournamentId = seed.tournamentId)),
        ) }
        vm.state.awaitMatching { it.status == FormStatus.EDITING }
        vm.update { it.copy(initialPredictionId = seed.predictions.getValue("Advantage")) }
        // An unrelated database change re-emits state; the draft must not reset.
        database.roster.saveTeam(TeamDraft(name = "Another team"))
        val state = vm.state.awaitMatching { s -> s.draft.initialPredictionId != null }
        assertEquals(seed.predictions.getValue("Advantage"), state.draft.initialPredictionId)
    }

    @Test
    fun changingFactionClearsDetachmentsButKeepsDisposition() = runBlocking {
        val seed = database.seedBasics()
        val id = database.addGame(seed)
        val vm = track {
            GameEditViewModel(
                database.games, database.tournaments, database.roster, reference, messages,
                SavedStateHandle(GameEditRoute(gameId = id)),
            )
        }
        vm.state.awaitMatching { it.status == FormStatus.EDITING }
        vm.selectPlayerFaction("Orks")
        val state = vm.state.awaitMatching { it.draft.playerFactionKey == "Orks" }
        assertTrue(state.draft.playerDetachments.isEmpty())
        assertEquals(Disposition.PURGE_THE_FOE, state.draft.playerDisposition)
    }

    @Test
    fun savingAnIncompleteGameShowsErrorsAndSavesNothing() = runBlocking {
        val seed = database.seedBasics()
        val vm = track { GameEditViewModel(
            database.games, database.tournaments, database.roster, reference, messages,
            SavedStateHandle(GameEditRoute(tournamentId = seed.tournamentId)),
        ) }
        vm.state.awaitMatching { it.status == FormStatus.EDITING }
        vm.save()
        val state = vm.state.awaitMatching { it.errors.isNotEmpty() }
        assertEquals(setOf(Field.PLAYER, Field.PLAYER_FACTION, Field.OPPONENT_FACTION), state.errors.keys)
        assertTrue(database.games.observeGames().first().isEmpty())
    }

    @Test
    fun savingACompleteGameCreatesIt() = runBlocking {
        val seed = database.seedBasics()
        val vm = track { GameEditViewModel(
            database.games, database.tournaments, database.roster, reference, messages,
            SavedStateHandle(GameEditRoute(tournamentId = seed.tournamentId)),
        ) }
        val loaded = vm.state.awaitMatching { it.status == FormStatus.EDITING && it.players.isNotEmpty() }
        vm.selectPlayer(loaded.players.first())
        vm.selectOpponentFaction("Orks")
        vm.save()
        vm.state.awaitMatching { it.status == FormStatus.SAVED }
        assertEquals("Orks", database.games.observeGames().first().single().opponentFactionKey)
    }

    @Test
    fun editingAGameStartsFromItsSavedValues() = runBlocking {
        val seed = database.seedBasics()
        val id = database.addGame(seed, roundIndex = 2)
        val vm = track { GameEditViewModel(
            database.games, database.tournaments, database.roster, reference, messages,
            SavedStateHandle(GameEditRoute(gameId = id)),
        ) }
        val state = vm.state.awaitMatching { it.status == FormStatus.EDITING }
        assertEquals(seed.roundIds[2], state.draft.roundId)
        assertEquals(listOf("Waaagh! Tribe"), state.draft.opponentDetachments)
        assertEquals(Disposition.RECONNAISSANCE, state.draft.opponentDisposition)
        assertEquals("Riley", state.draft.opponentName)
    }

    // ------------------------------------------------------------ Result form

    @Test
    fun resultFormPreviewsTeamPointsAndSaves() = runBlocking {
        val seed = database.seedBasics()
        val id = database.addGame(seed)
        val vm = track { OutcomeEditViewModel(database.games, messages, SavedStateHandle(OutcomeEditRoute(id))) }
        vm.state.awaitMatching { it.status == FormStatus.EDITING && it.game != null }
        vm.setPlayerScore("8a1")
        vm.setOpponentScore("60")
        val state = vm.state.awaitMatching { it.draft.opponentScore == "60" }
        assertEquals("81", state.draft.playerScore)
        assertEquals(14 to 6, state.draft.teamPoints())
        vm.save()
        vm.state.awaitMatching { it.status == FormStatus.SAVED }
        assertEquals(14, database.games.observeGame(id).first()!!.outcome?.playerTeamPoints)
    }

    // ------------------------------------------------------------ Tournament form

    @Test
    fun cancellingANewTournamentSavesNothing() = runBlocking {
        database.roster.saveTeam(TeamDraft(name = "Alpha"))
        val vm = track { TournamentEditViewModel(database.tournaments, database.roster, reference, messages, SavedStateHandle(TournamentEditRoute())) }
        vm.state.awaitMatching { it.status == FormStatus.EDITING }
        vm.update { it.copy(name = "Draft only") }
        vm.addRound()
        vm.addRound()
        // The user closes the form without saving: nothing (not even rounds) reaches the database.
        assertTrue(database.tournaments.observeTournaments().first().isEmpty())
    }

    @Test
    fun newTournamentNeedsATeamAndSavesWithRounds() = runBlocking {
        val teamId = database.roster.saveTeam(TeamDraft(name = "Alpha"))
        val vm = track { TournamentEditViewModel(database.tournaments, database.roster, reference, messages, SavedStateHandle(TournamentEditRoute())) }
        vm.state.awaitMatching { it.status == FormStatus.EDITING }
        vm.update { it.copy(name = "GT") }
        vm.save()
        assertEquals(FieldError.TEAM_REQUIRED, vm.state.awaitMatching { it.errors.isNotEmpty() }.errors[Field.TEAM])

        vm.update { it.copy(teamId = teamId) }
        vm.addRound()
        vm.save()
        vm.state.awaitMatching { it.status == FormStatus.SAVED }
        val saved = database.tournaments.observeTournaments().first().single()
        assertEquals(2, saved.rounds.size)
        assertEquals("Alpha", saved.team.name)
    }

    @Test
    fun removingARoundWithGamesWarnsBeforeSaving() = runBlocking {
        val seed = database.seedBasics()
        database.addGame(seed, roundIndex = 1)
        val vm = track { TournamentEditViewModel(
            database.tournaments, database.roster, reference, messages, SavedStateHandle(TournamentEditRoute(seed.tournamentId)),
        ) }
        val loaded = vm.state.awaitMatching { it.status == FormStatus.EDITING && it.roundGameCounts.isNotEmpty() }
        assertTrue(loaded.roundsLosingGames.isEmpty())
        vm.removeRound(loaded.draft.rounds[1].localKey)
        val warned = vm.state.awaitMatching { it.roundsLosingGames.isNotEmpty() }
        assertEquals(listOf(2 to 1), warned.roundsLosingGames)
    }

    @Test
    fun movingRoundsReordersThem() = runBlocking {
        val seed = database.seedBasics()
        val vm = track { TournamentEditViewModel(
            database.tournaments, database.roster, reference, messages, SavedStateHandle(TournamentEditRoute(seed.tournamentId)),
        ) }
        val loaded = vm.state.awaitMatching { it.status == FormStatus.EDITING }
        val ids = loaded.draft.rounds.map { it.id }
        vm.moveRound(loaded.draft.rounds[2].localKey, -2)
        val moved = vm.state.awaitMatching { it.draft.rounds.first().id == ids[2] }
        assertEquals(listOf(ids[2], ids[0], ids[1]), moved.draft.rounds.map { it.id })
    }

    // ------------------------------------------------------------ Roster

    @Test
    fun playerFormValidatesAndSavesTeams() = runBlocking {
        val teamId = database.roster.saveTeam(TeamDraft(name = "Alpha"))
        val vm = track { PlayerEditViewModel(database.roster, reference, messages, SavedStateHandle(PlayerEditRoute())) }
        vm.state.awaitMatching { it.status == FormStatus.EDITING && it.teams.isNotEmpty() }
        vm.save()
        assertEquals(FieldError.NAME_REQUIRED, vm.state.awaitMatching { it.errors.isNotEmpty() }.errors[Field.NAME])
        vm.update { it.copy(name = "Casey") }
        vm.toggleTeam(teamId)
        vm.save()
        vm.state.awaitMatching { it.status == FormStatus.SAVED }
        val player = database.roster.observePlayers().first().single()
        assertEquals("Casey", player.player.name)
        assertEquals(listOf(teamId), player.teams.map { it.id })
    }

    @Test
    fun teamFormRejectsDuplicateNames() = runBlocking {
        database.roster.saveTeam(TeamDraft(name = "Alpha"))
        val vm = track { TeamEditViewModel(database.roster, messages, SavedStateHandle(TeamEditRoute())) }
        vm.state.awaitMatching { it.status == FormStatus.EDITING }
        vm.setName("alpha")
        vm.save()
        assertEquals(FieldError.NAME_TAKEN, vm.state.awaitMatching { it.errors.isNotEmpty() }.errors[Field.NAME])
    }

    @Test
    fun deletingATeamInUseReportsWhy() = runBlocking {
        val seed = database.seedBasics()
        val vm = track { RosterViewModel(
            database.roster, database.tournaments, database.games, reference, messages, SavedStateHandle(),
        ) }
        val team = vm.state.awaitMatching { it.teams.isNotEmpty() }.teams.first { it.team.id == seed.teamId }
        val message = async { withTimeout(5_000) { messages.messages.first() } }
        vm.deleteTeam(team)
        assertEquals(R.string.error_team_in_use, message.await().textRes)
        assertEquals(1, database.roster.observeTeams().first().size)
    }

    @Test
    fun rosterComputesPlayerRecords() = runBlocking {
        val seed = database.seedBasics()
        val a = database.addGame(seed)
        val b = database.addGame(seed, roundIndex = 1)
        database.games.recordOutcome(a, 80, 50) // 15 team points
        database.games.recordOutcome(b, 50, 50) // 10 team points
        val vm = track { RosterViewModel(database.roster, database.tournaments, database.games, reference, messages, SavedStateHandle()) }
        val record = vm.state.awaitMatching { it.records.isNotEmpty() }.records.getValue(seed.alex)
        assertEquals(2, record.games)
        assertEquals(25, record.teamPoints)
    }
}

