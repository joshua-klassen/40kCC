package io.github.joshuaklassen.fortykcc.ui.feature.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.data.prefs.UserPreferencesRepository
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceDataRepository
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceKind
import io.github.joshuaklassen.fortykcc.data.repository.GameRepository
import io.github.joshuaklassen.fortykcc.data.repository.RosterRepository
import io.github.joshuaklassen.fortykcc.data.repository.TournamentRepository
import io.github.joshuaklassen.fortykcc.domain.model.Round
import io.github.joshuaklassen.fortykcc.domain.model.Tournament
import io.github.joshuaklassen.fortykcc.ui.UserMessageBus
import io.github.joshuaklassen.fortykcc.ui.adaptive.AdaptiveListDetail
import io.github.joshuaklassen.fortykcc.ui.adaptive.ListDetailState
import io.github.joshuaklassen.fortykcc.ui.adaptive.rememberListDetailState
import io.github.joshuaklassen.fortykcc.ui.components.ConfirmDeleteDialog
import io.github.joshuaklassen.fortykcc.ui.components.DetailRow
import io.github.joshuaklassen.fortykcc.ui.components.AppIcon
import io.github.joshuaklassen.fortykcc.ui.components.EmptyState
import io.github.joshuaklassen.fortykcc.ui.components.LoadingState
import io.github.joshuaklassen.fortykcc.ui.components.PaneScaffold
import io.github.joshuaklassen.fortykcc.ui.components.SectionHeader
import io.github.joshuaklassen.fortykcc.ui.components.SelectableListItem
import io.github.joshuaklassen.fortykcc.ui.launchReporting
import io.github.joshuaklassen.fortykcc.ui.navigation.AppActions
import io.github.joshuaklassen.fortykcc.ui.navigation.NewItemShortcut
import io.github.joshuaklassen.fortykcc.ui.navigation.TopLevelDestination
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class EventsUiState(
    val loading: Boolean = true,
    val tournaments: List<Tournament> = emptyList(),
    val gamesPerRound: Map<Long, Int> = emptyMap(),
    val hasTeams: Boolean = false,
    val missionNames: Map<String, String> = emptyMap(),
)

@HiltViewModel
class EventsViewModel @Inject constructor(
    private val tournaments: TournamentRepository,
    games: GameRepository,
    roster: RosterRepository,
    reference: ReferenceDataRepository,
    private val preferences: UserPreferencesRepository,
    private val messages: UserMessageBus,
) : ViewModel() {
    private val names = listOf(ReferenceKind.PRIMARY_MISSION, ReferenceKind.DEPLOYMENT)
        .flatMap { reference.items(it) }
        .associate { "${it.kind}:${it.key}" to it.name }

    val state: StateFlow<EventsUiState> = combine(
        tournaments.observeTournaments(),
        games.observeGames(),
        roster.observeTeams(),
    ) { tournamentList, gameList, teams ->
        EventsUiState(
            loading = false,
            tournaments = tournamentList,
            gamesPerRound = gameList.groupingBy { it.round.id }.eachCount(),
            hasTeams = teams.isNotEmpty(),
            missionNames = names,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EventsUiState())

    fun delete(id: Long) = viewModelScope.launchReporting(messages, R.string.error_delete_failed) {
        tournaments.deleteTournament(id)
        messages.post(R.string.message_deleted)
    }

    fun followInLive(tournament: Tournament, round: Round, then: () -> Unit) {
        viewModelScope.launch {
            preferences.setLiveSelection(tournament.id, round.id)
            then()
        }
    }
}

fun EventsUiState.nameOf(kind: ReferenceKind, key: String?): String? = key?.let { missionNames["$kind:$it"] ?: it }

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

@Composable
fun EventsScreen(actions: AppActions, viewModel: EventsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listDetail = rememberListDetailState()
    val onNew = { if (state.hasTeams) actions.editTournament() else actions.editTeam() }
    NewItemShortcut(onNew)
    EventsContent(
        state = state,
        listDetail = listDetail,
        onNew = onNew,
        onEdit = actions::editTournament,
        onDelete = { id ->
            viewModel.delete(id)
            if (listDetail.selectedId == id) listDetail.clear()
        },
        onFollow = { tournament, round ->
            viewModel.followInLive(tournament, round) { actions.openTopLevel(TopLevelDestination.LIVE) }
        },
        onAddGame = { tournament, round -> actions.editGame(tournamentId = tournament.id, roundId = round.id) },
        onOpenHistory = actions::openHistory,
    )
}

@Composable
fun EventsContent(
    state: EventsUiState,
    listDetail: ListDetailState,
    onNew: () -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onFollow: (Tournament, Round) -> Unit,
    onAddGame: (Tournament, Round) -> Unit,
    onOpenHistory: () -> Unit,
) {
    var pendingDelete by rememberSaveable { mutableStateOf<Long?>(null) }
    AdaptiveListDetail(
        state = listDetail,
        listPane = {
            PaneScaffold(
                title = stringResource(R.string.nav_events),
                actions = {
                    IconButton(onClick = onOpenHistory) {
                        AppIcon(R.drawable.icon_outcomes, contentDescription = stringResource(R.string.history_title))
                    }
                },
                floatingActionButton = {
                    ExtendedFloatingActionButton(
                        onClick = onNew,
                        icon = { Icon(Icons.Default.Add, contentDescription = null) },
                        text = { Text(stringResource(if (state.hasTeams) R.string.tournament_new else R.string.team_new)) },
                    )
                },
            ) { padding ->
                when {
                    state.loading -> LoadingState(Modifier.padding(padding))
                    state.tournaments.isEmpty() -> EmptyState(
                        icon = painterResource(R.drawable.icon_tournaments),
                        title = stringResource(R.string.events_empty_title),
                        message = stringResource(if (state.hasTeams) R.string.events_empty_text else R.string.tournament_needs_team),
                        actionLabel = stringResource(if (state.hasTeams) R.string.tournament_new else R.string.team_new),
                        onAction = onNew,
                        modifier = Modifier.padding(padding),
                    )
                    else -> LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                        items(state.tournaments, key = { it.id }) { tournament ->
                            SelectableListItem(
                                headline = tournament.name,
                                supporting = stringResource(
                                    R.string.tournament_summary,
                                    tournament.date.format(dateFormatter),
                                    tournament.team.name,
                                ) + " · " + pluralStringResource(R.plurals.round_count, tournament.rounds.size, tournament.rounds.size),
                                leading = { AppIcon(R.drawable.icon_tournaments, contentDescription = null) },
                                selected = listDetail.isTwoPane && listDetail.selectedId == tournament.id,
                                onClick = { listDetail.select(tournament.id) },
                                onEdit = { onEdit(tournament.id) },
                                onDelete = { pendingDelete = tournament.id },
                            )
                        }
                    }
                }
            }
        },
        detailPane = { id ->
            val tournament = state.tournaments.firstOrNull { it.id == id }
            PaneScaffold(
                title = tournament?.name ?: stringResource(R.string.nav_events),
                onBack = if (listDetail.isTwoPane) null else ({ listDetail.clear() }),
                actions = {
                    if (tournament != null) {
                        IconButton(onClick = { onEdit(tournament.id) }) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit))
                        }
                        IconButton(onClick = { pendingDelete = tournament.id }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                        }
                    }
                },
            ) { padding ->
                if (tournament == null) {
                    EmptyState(
                        painterResource(R.drawable.icon_tournaments),
                        stringResource(R.string.nav_events),
                        stringResource(R.string.select_item_hint),
                        Modifier.padding(padding),
                    )
                } else {
                    TournamentDetail(
                        tournament = tournament,
                        state = state,
                        onFollow = { onFollow(tournament, it) },
                        onAddGame = { onAddGame(tournament, it) },
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        },
    )
    val pending = pendingDelete?.let { id -> state.tournaments.firstOrNull { it.id == id } }
    if (pending != null) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.tournament_delete_title, pending.name),
            text = stringResource(R.string.tournament_delete_text),
            onConfirm = { onDelete(pending.id); pendingDelete = null },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun TournamentDetail(
    tournament: Tournament,
    state: EventsUiState,
    onFollow: (Round) -> Unit,
    onAddGame: (Round) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(FortyKccTheme.spacing.md)
            .widthIn(max = 840.dp),
        verticalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.sm),
    ) {
        DetailRow(stringResource(R.string.tournament_date), tournament.date.format(dateFormatter))
        DetailRow(stringResource(R.string.tournament_team), tournament.team.name)
        SectionHeader(stringResource(R.string.tournament_rounds))
        tournament.rounds.forEach { round ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(FortyKccTheme.spacing.md)) {
                    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        AppIcon(R.drawable.icon_rounds, contentDescription = null)
                        Text(
                            stringResource(R.string.round_number, round.number),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = FortyKccTheme.spacing.sm),
                        )
                    }
                    Text(
                        (state.gamesPerRound[round.id] ?: 0).let { pluralStringResource(R.plurals.game_count, it, it) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    state.nameOf(ReferenceKind.PRIMARY_MISSION, round.primaryMissionKey)?.let {
                        DetailRow(stringResource(R.string.round_primary), it)
                    }
                    state.nameOf(ReferenceKind.DEPLOYMENT, round.deploymentKey)?.let {
                        DetailRow(stringResource(R.string.round_deployment), it)
                    }
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.sm)) {
                        TextButton(onClick = { onFollow(round) }) {
                            AppIcon(R.drawable.icon_live_round, contentDescription = null)
                            Text(stringResource(R.string.open_live_round), Modifier.padding(start = FortyKccTheme.spacing.xs))
                        }
                        TextButton(onClick = { onAddGame(round) }) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Text(stringResource(R.string.live_add_game), Modifier.padding(start = FortyKccTheme.spacing.xs))
                        }
                    }
                }
            }
        }
    }
}
