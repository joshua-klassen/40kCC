package io.github.joshuaklassen.fortykcc.ui.feature.liveround

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.data.prefs.UserPreferencesRepository
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceDataRepository
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceKind
import io.github.joshuaklassen.fortykcc.data.repository.GameRepository
import io.github.joshuaklassen.fortykcc.data.repository.TournamentRepository
import io.github.joshuaklassen.fortykcc.domain.logic.LiveRoundCalculator
import io.github.joshuaklassen.fortykcc.domain.logic.Projection
import io.github.joshuaklassen.fortykcc.domain.model.Game
import io.github.joshuaklassen.fortykcc.domain.model.Prediction
import io.github.joshuaklassen.fortykcc.domain.model.Round
import io.github.joshuaklassen.fortykcc.domain.model.Tournament
import io.github.joshuaklassen.fortykcc.ui.UserMessageBus
import io.github.joshuaklassen.fortykcc.ui.launchReporting
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LiveRoundUiState(
    val loading: Boolean = true,
    val tournaments: List<Tournament> = emptyList(),
    val tournament: Tournament? = null,
    val round: Round? = null,
    val games: List<Game> = emptyList(),
    val predictions: List<Prediction> = emptyList(),
    val projection: Projection = LiveRoundCalculator.project(emptyList()),
    val factionNames: Map<String, String> = emptyMap(),
) {
    fun faction(key: String) = factionNames[key] ?: key
}

private data class Selection(val tournament: Tournament?, val round: Round?, val all: List<Tournament>)

/**
 * Follows one round of one tournament. The selection is remembered in DataStore, so the screen
 * reopens on the round you were watching, and falls back to the most recent tournament.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LiveRoundViewModel @Inject constructor(
    private val games: GameRepository,
    tournaments: TournamentRepository,
    reference: ReferenceDataRepository,
    private val preferences: UserPreferencesRepository,
    private val messages: UserMessageBus,
) : ViewModel() {
    private val factionNames = reference.items(ReferenceKind.FACTION).associate { it.key to it.name }

    private val selection = combine(
        tournaments.observeTournaments(),
        preferences.preferences.map { it.liveTournamentId to it.liveRoundId }.distinctUntilChanged(),
    ) { list, (tournamentId, roundId) ->
        val withRounds = list.filter { it.rounds.isNotEmpty() }
        val tournament = withRounds.firstOrNull { it.id == tournamentId } ?: withRounds.firstOrNull()
        val round = tournament?.rounds?.firstOrNull { it.id == roundId } ?: tournament?.rounds?.firstOrNull()
        Selection(tournament, round, withRounds)
    }

    private val roundGames = selection.map { it.round?.id }.distinctUntilChanged().flatMapLatest { roundId ->
        if (roundId == null) flowOf(emptyList()) else games.observeGamesInRound(roundId)
    }

    val state: StateFlow<LiveRoundUiState> = combine(selection, roundGames, games.observePredictions()) { sel, gameList, predictions ->
        // Ignore a stale game list from the previously selected round while the new one loads.
        val current = gameList.filter { it.round.id == sel.round?.id }
        LiveRoundUiState(
            loading = false,
            tournaments = sel.all,
            tournament = sel.tournament,
            round = sel.round,
            games = current,
            predictions = predictions,
            projection = LiveRoundCalculator.project(current),
            factionNames = factionNames,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiveRoundUiState())

    fun select(tournamentId: Long, roundId: Long) {
        viewModelScope.launch { preferences.setLiveSelection(tournamentId, roundId) }
    }

    fun changePrediction(gameId: Long, predictionId: Long) =
        viewModelScope.launchReporting(messages, R.string.error_save_failed) { games.updatePrediction(gameId, predictionId) }
}
