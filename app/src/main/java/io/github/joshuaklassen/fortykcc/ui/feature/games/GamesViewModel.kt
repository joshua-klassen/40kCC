package io.github.joshuaklassen.fortykcc.ui.feature.games

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceDataRepository
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceKind
import io.github.joshuaklassen.fortykcc.data.repository.GameRepository
import io.github.joshuaklassen.fortykcc.data.repository.RosterRepository
import io.github.joshuaklassen.fortykcc.data.repository.TournamentRepository
import io.github.joshuaklassen.fortykcc.domain.model.Game
import io.github.joshuaklassen.fortykcc.domain.model.Prediction
import io.github.joshuaklassen.fortykcc.domain.model.PredictionChange
import io.github.joshuaklassen.fortykcc.domain.model.Tournament
import io.github.joshuaklassen.fortykcc.ui.UserMessageBus
import io.github.joshuaklassen.fortykcc.ui.launchReporting
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class GamesUiState(
    val loading: Boolean = true,
    val games: List<Game> = emptyList(),
    val tournaments: List<Tournament> = emptyList(),
    val tournamentFilter: Long? = null,
    val predictions: List<Prediction> = emptyList(),
    val selectedTimeline: List<PredictionChange> = emptyList(),
    val canAddGames: Boolean = false,
    val factionNames: Map<String, String> = emptyMap(),
) {
    val visibleGames: List<Game> get() = tournamentFilter?.let { id -> games.filter { it.tournamentId == id } } ?: games
    fun faction(key: String) = factionNames[key] ?: key
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GamesViewModel @Inject constructor(
    private val games: GameRepository,
    tournaments: TournamentRepository,
    roster: RosterRepository,
    reference: ReferenceDataRepository,
    private val messages: UserMessageBus,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val selectedId = MutableStateFlow<Long?>(null)
    private val factionNames = reference.items(ReferenceKind.FACTION).associate { it.key to it.name }

    private val timeline = selectedId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else games.observePredictionChanges(id)
    }

    private val base = combine(
        games.observeGames(),
        tournaments.observeTournaments(),
        roster.observePlayers(),
        games.observePredictions(),
        savedState.getStateFlow<Long?>(KEY_FILTER, null),
    ) { gameList, tournamentList, players, predictions, filter ->
        GamesUiState(
            loading = false,
            games = gameList,
            tournaments = tournamentList,
            tournamentFilter = filter?.takeIf { id -> tournamentList.any { it.id == id } },
            predictions = predictions,
            canAddGames = players.isNotEmpty() && tournamentList.any { it.rounds.isNotEmpty() },
            factionNames = factionNames,
        )
    }

    val state: StateFlow<GamesUiState> = combine(base, timeline) { state, changes ->
        state.copy(selectedTimeline = changes)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GamesUiState())

    fun setFilter(tournamentId: Long?) {
        savedState[KEY_FILTER] = tournamentId
    }

    fun onSelected(gameId: Long?) {
        selectedId.value = gameId
    }

    fun changePrediction(gameId: Long, predictionId: Long) =
        viewModelScope.launchReporting(messages, R.string.error_save_failed) { games.updatePrediction(gameId, predictionId) }

    fun clearOutcome(gameId: Long) =
        viewModelScope.launchReporting(messages, R.string.error_save_failed) { games.clearOutcome(gameId) }

    fun delete(gameId: Long) = viewModelScope.launchReporting(messages, R.string.error_delete_failed) {
        games.deleteGame(gameId)
        messages.post(R.string.message_deleted)
    }

    private companion object {
        const val KEY_FILTER = "tournament_filter"
    }
}
