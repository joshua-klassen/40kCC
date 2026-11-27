package io.github.joshuaklassen.fortykcc.ui.feature.history

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceDataRepository
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceKind
import io.github.joshuaklassen.fortykcc.data.repository.GameRepository
import io.github.joshuaklassen.fortykcc.domain.model.Game
import io.github.joshuaklassen.fortykcc.domain.model.Player
import io.github.joshuaklassen.fortykcc.domain.model.PredictionChange
import io.github.joshuaklassen.fortykcc.domain.model.Tournament
import io.github.joshuaklassen.fortykcc.ui.adaptive.AdaptiveListDetail
import io.github.joshuaklassen.fortykcc.ui.adaptive.rememberListDetailState
import io.github.joshuaklassen.fortykcc.ui.components.DetailRow
import io.github.joshuaklassen.fortykcc.ui.components.EmptyState
import io.github.joshuaklassen.fortykcc.ui.components.LoadingState
import io.github.joshuaklassen.fortykcc.ui.components.PaneScaffold
import io.github.joshuaklassen.fortykcc.ui.components.PickerField
import io.github.joshuaklassen.fortykcc.ui.components.PredictionLabel
import io.github.joshuaklassen.fortykcc.ui.components.SearchOption
import io.github.joshuaklassen.fortykcc.ui.components.SearchablePickerField
import io.github.joshuaklassen.fortykcc.ui.components.SectionHeader
import io.github.joshuaklassen.fortykcc.ui.components.SelectableListItem
import io.github.joshuaklassen.fortykcc.ui.feature.common.searchOptions
import io.github.joshuaklassen.fortykcc.ui.feature.games.resultText
import io.github.joshuaklassen.fortykcc.ui.feature.games.title
import io.github.joshuaklassen.fortykcc.ui.navigation.AppActions
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class HistoryFilters(val tournamentId: Long? = null, val playerId: Long? = null, val factionKey: String? = null)

data class HistoryUiState(
    val loading: Boolean = true,
    val filters: HistoryFilters = HistoryFilters(),
    val games: List<Game> = emptyList(),
    val tournaments: List<Tournament> = emptyList(),
    val players: List<Player> = emptyList(),
    val factions: List<SearchOption> = emptyList(),
    val timelines: Map<Long, List<PredictionChange>> = emptyMap(),
    /** Finished games that had an initial prediction, and how many landed inside it. */
    val predictedCount: Int = 0,
    val heldCount: Int = 0,
)

/** True when the game finished inside the band of its initial prediction. */
fun Game.initialPredictionHeld(): Boolean? {
    val prediction = initialPrediction ?: return null
    val points = outcome?.playerTeamPoints ?: return null
    return points in prediction.minPoints..prediction.maxPoints
}

@HiltViewModel
class HistoryViewModel @Inject constructor(
    games: GameRepository,
    reference: ReferenceDataRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val factionOptions = reference.searchOptions(ReferenceKind.FACTION)

    private val filters = combine(
        savedState.getStateFlow<Long?>(KEY_TOURNAMENT, null),
        savedState.getStateFlow<Long?>(KEY_PLAYER, null),
        savedState.getStateFlow<String?>(KEY_FACTION, null),
    ) { tournament, player, faction -> HistoryFilters(tournament, player, faction) }

    val state: StateFlow<HistoryUiState> = combine(
        games.observeGames(),
        games.observeAllPredictionChanges(),
        filters,
    ) { all, changes, f ->
        val finished = all.filter { it.isComplete }
        val visible = finished.filter { game ->
            (f.tournamentId == null || game.tournamentId == f.tournamentId) &&
                (f.playerId == null || game.player.id == f.playerId) &&
                (f.factionKey == null || game.playerFactionKey == f.factionKey || game.opponentFactionKey == f.factionKey)
        }
        val judged = visible.mapNotNull { it.initialPredictionHeld() }
        HistoryUiState(
            loading = false,
            filters = f,
            games = visible,
            tournaments = finished.map { Tournament(it.tournamentId, it.tournamentName, it.tournamentDate, it.team, emptyList()) }
                .distinctBy { it.id },
            players = finished.map { it.player }.distinctBy { it.id }.sortedBy { it.name.lowercase() },
            factions = factionOptions,
            timelines = changes.groupBy { it.gameId },
            predictedCount = judged.size,
            heldCount = judged.count { it },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun setTournament(id: Long?) { savedState[KEY_TOURNAMENT] = id }
    fun setPlayer(id: Long?) { savedState[KEY_PLAYER] = id }
    fun setFaction(key: String?) { savedState[KEY_FACTION] = key }

    private companion object {
        const val KEY_TOURNAMENT = "tournament"
        const val KEY_PLAYER = "player"
        const val KEY_FACTION = "faction"
    }
}

private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)

@Composable
fun HistoryScreen(actions: AppActions, viewModel: HistoryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listDetail = rememberListDetailState()
    AdaptiveListDetail(
        state = listDetail,
        listPane = {
            PaneScaffold(title = stringResource(R.string.history_title), onBack = actions::back) { padding ->
                Column(Modifier.padding(padding)) {
                    HistoryFiltersRow(state, viewModel::setTournament, viewModel::setPlayer, viewModel::setFaction)
                    AccuracySummary(state)
                    when {
                        state.loading -> LoadingState()
                        state.games.isEmpty() -> EmptyState(
                            icon = painterResource(R.drawable.icon_outcomes),
                            title = stringResource(R.string.history_empty_title),
                            message = stringResource(R.string.history_empty_text),
                        )
                        else -> LazyColumn(Modifier.fillMaxSize()) {
                            items(state.games, key = { it.id }) { game ->
                                val held = game.initialPredictionHeld()
                                SelectableListItem(
                                    headline = game.title(),
                                    supporting = "${game.tournamentName} · ${stringResource(R.string.round_number, game.round.number)}",
                                    selected = listDetail.isTwoPane && listDetail.selectedId == game.id,
                                    onClick = { listDetail.select(game.id) },
                                    trailing = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(game.outcome?.let { "${it.playerTeamPoints}–${it.opponentTeamPoints}" }.orEmpty())
                                            if (held != null) {
                                                Icon(
                                                    if (held) Icons.Default.CheckCircle else Icons.Default.Cancel,
                                                    contentDescription = stringResource(if (held) R.string.history_hit else R.string.history_miss),
                                                    tint = if (held) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.padding(start = FortyKccTheme.spacing.xs),
                                                )
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        detailPane = { id ->
            val game = state.games.firstOrNull { it.id == id }
            PaneScaffold(
                title = game?.title() ?: stringResource(R.string.history_title),
                onBack = if (listDetail.isTwoPane) null else ({ listDetail.clear() }),
            ) { padding ->
                if (game == null) {
                    EmptyState(painterResource(R.drawable.icon_outcomes), stringResource(R.string.history_title), stringResource(R.string.select_item_hint), Modifier.padding(padding))
                } else {
                    Column(
                        Modifier
                            .padding(padding)
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(FortyKccTheme.spacing.md)
                            .widthIn(max = 840.dp),
                    ) {
                        DetailRow(stringResource(R.string.game_tournament), "${game.tournamentName} · ${stringResource(R.string.round_number, game.round.number)}")
                        DetailRow(stringResource(R.string.game_outcome), game.resultText().orEmpty())
                        DetailRow(stringResource(R.string.game_prediction_initial), game.initialPrediction?.name ?: stringResource(R.string.game_prediction_none))
                        game.initialPredictionHeld()?.let {
                            Text(stringResource(if (it) R.string.history_hit else R.string.history_miss), style = MaterialTheme.typography.titleMedium)
                        }
                        SectionHeader(stringResource(R.string.game_prediction_timeline))
                        state.timelines[game.id].orEmpty().forEach { change ->
                            Row(Modifier.padding(vertical = FortyKccTheme.spacing.xs)) {
                                Text(
                                    change.changedAt.atZone(ZoneId.systemDefault()).format(timeFormatter),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.widthIn(min = 140.dp),
                                )
                                PredictionLabel(change.prediction)
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun HistoryFiltersRow(
    state: HistoryUiState,
    onTournament: (Long?) -> Unit,
    onPlayer: (Long?) -> Unit,
    onFaction: (String?) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.sm),
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = FortyKccTheme.spacing.md),
    ) {
        PickerField(
            label = stringResource(R.string.game_tournament),
            options = state.tournaments,
            selected = state.tournaments.firstOrNull { it.id == state.filters.tournamentId },
            optionLabel = { it.name },
            onSelect = { onTournament(it?.id) },
            allowNone = true,
            modifier = Modifier.widthIn(min = 200.dp, max = 260.dp),
        )
        PickerField(
            label = stringResource(R.string.history_filter_player),
            options = state.players,
            selected = state.players.firstOrNull { it.id == state.filters.playerId },
            optionLabel = { it.displayName },
            onSelect = { onPlayer(it?.id) },
            allowNone = true,
            modifier = Modifier.widthIn(min = 200.dp, max = 260.dp),
        )
        SearchablePickerField(
            label = stringResource(R.string.history_filter_faction),
            options = state.factions,
            selectedKey = state.filters.factionKey,
            onSelect = onFaction,
            allowNone = true,
            modifier = Modifier.widthIn(min = 200.dp, max = 260.dp),
        )
    }
}

@Composable
private fun AccuracySummary(state: HistoryUiState) {
    OutlinedCard(Modifier.padding(FortyKccTheme.spacing.md)) {
        Column(Modifier.padding(FortyKccTheme.spacing.md)) {
            Text(stringResource(R.string.history_accuracy), style = MaterialTheme.typography.titleSmall)
            Text(
                if (state.predictedCount == 0) {
                    stringResource(R.string.history_accuracy_none)
                } else {
                    stringResource(R.string.history_accuracy_value, state.heldCount, state.predictedCount)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
