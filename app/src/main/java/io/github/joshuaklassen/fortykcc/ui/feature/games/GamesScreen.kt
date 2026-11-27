package io.github.joshuaklassen.fortykcc.ui.feature.games

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.domain.model.Game
import io.github.joshuaklassen.fortykcc.ui.adaptive.AdaptiveListDetail
import io.github.joshuaklassen.fortykcc.ui.adaptive.ListDetailState
import io.github.joshuaklassen.fortykcc.ui.adaptive.rememberListDetailState
import io.github.joshuaklassen.fortykcc.ui.components.ConfirmDeleteDialog
import io.github.joshuaklassen.fortykcc.ui.components.DetailRow
import io.github.joshuaklassen.fortykcc.ui.components.AppIcon
import io.github.joshuaklassen.fortykcc.ui.components.EmptyState
import io.github.joshuaklassen.fortykcc.ui.components.LoadingState
import io.github.joshuaklassen.fortykcc.ui.components.PaneScaffold
import io.github.joshuaklassen.fortykcc.ui.components.PredictionLabel
import io.github.joshuaklassen.fortykcc.ui.components.SectionHeader
import io.github.joshuaklassen.fortykcc.ui.components.SelectableListItem
import io.github.joshuaklassen.fortykcc.ui.navigation.AppActions
import io.github.joshuaklassen.fortykcc.ui.navigation.NewItemShortcut
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** List panes at least this wide show games as a table instead of two-line rows. */
private val TableMinWidth = 600.dp

@Composable
fun GamesScreen(actions: AppActions, viewModel: GamesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listDetail = rememberListDetailState()
    LaunchedEffect(listDetail.selectedId) { viewModel.onSelected(listDetail.selectedId) }
    val onNew = { if (state.canAddGames) actions.editGame() }
    NewItemShortcut(onNew)
    GamesContent(
        state = state,
        listDetail = listDetail,
        onNew = onNew,
        onFilter = viewModel::setFilter,
        onEdit = { actions.editGame(gameId = it) },
        onDelete = { id ->
            viewModel.delete(id)
            if (listDetail.selectedId == id) listDetail.clear()
        },
        onChangePrediction = viewModel::changePrediction,
        onEditOutcome = actions::editOutcome,
        onClearOutcome = viewModel::clearOutcome,
        onOpenHistory = actions::openHistory,
    )
}

@Composable
fun GamesContent(
    state: GamesUiState,
    listDetail: ListDetailState,
    onNew: () -> Unit,
    onFilter: (Long?) -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onChangePrediction: (gameId: Long, predictionId: Long) -> Unit,
    onEditOutcome: (Long) -> Unit,
    onClearOutcome: (Long) -> Unit,
    onOpenHistory: () -> Unit,
) {
    var pendingDelete by rememberSaveable { mutableStateOf<Long?>(null) }
    AdaptiveListDetail(
        state = listDetail,
        listPane = {
            PaneScaffold(
                title = stringResource(R.string.nav_games),
                actions = {
                    IconButton(onClick = onOpenHistory) {
                        AppIcon(R.drawable.icon_outcomes, contentDescription = stringResource(R.string.history_title))
                    }
                },
                floatingActionButton = {
                    if (state.canAddGames) {
                        ExtendedFloatingActionButton(
                            onClick = onNew,
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text(stringResource(R.string.game_new)) },
                        )
                    }
                },
            ) { padding ->
                Column(Modifier.padding(padding)) {
                    if (state.tournaments.size > 1) {
                        TournamentFilter(state, onFilter)
                    }
                    when {
                        state.loading -> LoadingState()
                        state.visibleGames.isEmpty() -> EmptyState(
                            icon = painterResource(R.drawable.icon_games),
                            title = stringResource(R.string.games_empty_title),
                            message = stringResource(if (state.canAddGames) R.string.games_empty_text else R.string.games_need_setup),
                            actionLabel = if (state.canAddGames) stringResource(R.string.game_new) else null,
                            onAction = if (state.canAddGames) onNew else null,
                        )
                        else -> GameList(
                            state = state,
                            selectedId = if (listDetail.isTwoPane) listDetail.selectedId else null,
                            onSelect = listDetail::select,
                            onEdit = onEdit,
                            onDelete = { pendingDelete = it },
                        )
                    }
                }
            }
        },
        detailPane = { id ->
            val game = state.games.firstOrNull { it.id == id }
            PaneScaffold(
                title = game?.title() ?: stringResource(R.string.nav_games),
                onBack = if (listDetail.isTwoPane) null else ({ listDetail.clear() }),
                actions = {
                    if (game != null) {
                        IconButton(onClick = { onEdit(game.id) }) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit))
                        }
                        IconButton(onClick = { pendingDelete = game.id }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                        }
                    }
                },
            ) { padding ->
                if (game == null) {
                    EmptyState(
                        painterResource(R.drawable.icon_games),
                        stringResource(R.string.nav_games),
                        stringResource(R.string.select_item_hint),
                        Modifier.padding(padding),
                    )
                } else {
                    GameDetail(
                        game = game,
                        state = state,
                        onChangePrediction = { onChangePrediction(game.id, it) },
                        onEditOutcome = { onEditOutcome(game.id) },
                        onClearOutcome = { onClearOutcome(game.id) },
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        },
    )
    if (pendingDelete != null) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.game_delete_title),
            text = stringResource(R.string.game_delete_text),
            onConfirm = { pendingDelete?.let(onDelete); pendingDelete = null },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun TournamentFilter(state: GamesUiState, onFilter: (Long?) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.sm),
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = FortyKccTheme.spacing.md, vertical = FortyKccTheme.spacing.xs),
    ) {
        FilterChip(
            selected = state.tournamentFilter == null,
            onClick = { onFilter(null) },
            label = { Text(stringResource(R.string.all_option)) },
        )
        state.tournaments.forEach { tournament ->
            FilterChip(
                selected = state.tournamentFilter == tournament.id,
                onClick = { onFilter(tournament.id) },
                label = { Text(tournament.name) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GameList(
    state: GamesUiState,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val groups = state.visibleGames.groupBy { it.round.id }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val table = maxWidth >= TableMinWidth
        LazyColumn(Modifier.fillMaxSize()) {
            if (table) {
                stickyHeader(key = "__table_header") { GameTableHeader() }
            }
            groups.forEach { (roundId, games) ->
                val first = games.first()
                item(key = "round-$roundId") {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${first.tournamentName} · " + stringResource(R.string.round_number, first.round.number),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier
                                .padding(horizontal = FortyKccTheme.spacing.md, vertical = FortyKccTheme.spacing.sm)
                                .semantics { heading() },
                        )
                    }
                }
                items(games, key = { it.id }) { game ->
                    if (table) {
                        GameTableRow(game, state, selected = game.id == selectedId, onClick = { onSelect(game.id) })
                    } else {
                        SelectableListItem(
                            headline = game.title(),
                            supporting = stringResource(R.string.game_vs, state.faction(game.playerFactionKey), state.faction(game.opponentFactionKey)),
                            selected = game.id == selectedId,
                            onClick = { onSelect(game.id) },
                            trailing = {
                                Text(
                                    game.outcome?.let { "${it.playerTeamPoints}–${it.opponentTeamPoints}" }
                                        ?: game.currentPrediction?.let { "${it.minPoints}–${it.maxPoints}" }
                                        ?: "",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            onEdit = { onEdit(game.id) },
                            onDelete = { onDelete(game.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GameTableHeader() {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            Row(Modifier.padding(horizontal = FortyKccTheme.spacing.md, vertical = FortyKccTheme.spacing.sm)) {
                val style = MaterialTheme.typography.labelMedium
                Text(stringResource(R.string.game_player), style = style, modifier = Modifier.weight(1.2f))
                Text(stringResource(R.string.game_opponent), style = style, modifier = Modifier.weight(1.2f))
                Text(stringResource(R.string.game_prediction_current), style = style, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.game_outcome), style = style, modifier = Modifier.weight(0.8f))
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun GameTableRow(game: Game, state: GamesUiState, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = FortyKccTheme.spacing.md, vertical = FortyKccTheme.spacing.sm)) {
            FactionLine(game.player.displayName, state.faction(game.playerFactionKey), Modifier.weight(1.2f))
            FactionLine(game.opponentLabel(), state.faction(game.opponentFactionKey), Modifier.weight(1.2f))
            PredictionLabel(game.currentPrediction, Modifier.weight(1f))
            Text(
                game.outcome?.let { "${it.playerTeamPoints}–${it.opponentTeamPoints}" } ?: "—",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(0.8f),
            )
        }
    }
}

private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)

@Composable
fun GameDetail(
    game: Game,
    state: GamesUiState,
    onChangePrediction: (Long) -> Unit,
    onEditOutcome: () -> Unit,
    onClearOutcome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickPrediction by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(FortyKccTheme.spacing.md)
            .widthIn(max = 840.dp),
    ) {
        SectionHeader(stringResource(R.string.game_pairing))
        DetailRow(stringResource(R.string.game_tournament), "${game.tournamentName} · ${stringResource(R.string.round_number, game.round.number)}")
        DetailRow(
            stringResource(R.string.game_player),
            game.player.displayName + " · " + armyLine(state.faction(game.playerFactionKey), game.playerDetachments, game.playerDisposition),
        )
        DetailRow(
            stringResource(R.string.game_opponent),
            game.opponentLabel() + " · " + armyLine(state.faction(game.opponentFactionKey), game.opponentDetachments, game.opponentDisposition),
        )

        SectionHeader(stringResource(R.string.game_prediction_current))
        PredictionLabel(game.currentPrediction)
        if (!game.isComplete) {
            TextButton(onClick = { pickPrediction = true }) { Text(stringResource(R.string.game_change_prediction)) }
        }
        DetailRow(stringResource(R.string.game_prediction_initial), game.initialPrediction?.name ?: stringResource(R.string.game_prediction_none))

        SectionHeader(stringResource(R.string.game_outcome))
        Text(game.resultText() ?: stringResource(R.string.game_outcome_none), style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.sm)) {
            OutlinedButton(onClick = onEditOutcome) {
                Text(stringResource(if (game.isComplete) R.string.game_edit_outcome else R.string.game_record_outcome))
            }
            if (game.isComplete) {
                TextButton(onClick = onClearOutcome) { Text(stringResource(R.string.game_clear_outcome)) }
            }
        }

        if (state.selectedTimeline.isNotEmpty()) {
            SectionHeader(stringResource(R.string.game_prediction_timeline))
            state.selectedTimeline.forEach { change ->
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
    if (pickPrediction) {
        PredictionPickerDialog(
            predictions = state.predictions,
            currentId = game.currentPrediction?.id,
            onSelect = { onChangePrediction(it.id); pickPrediction = false },
            onDismiss = { pickPrediction = false },
        )
    }
}
