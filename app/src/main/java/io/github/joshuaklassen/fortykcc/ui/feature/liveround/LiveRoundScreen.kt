package io.github.joshuaklassen.fortykcc.ui.feature.liveround

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.domain.logic.Projection
import io.github.joshuaklassen.fortykcc.domain.logic.ProjectionStatus
import io.github.joshuaklassen.fortykcc.domain.model.Game
import io.github.joshuaklassen.fortykcc.domain.model.Tournament
import io.github.joshuaklassen.fortykcc.ui.adaptive.AdaptiveSupportingPane
import io.github.joshuaklassen.fortykcc.ui.components.EmptyState
import io.github.joshuaklassen.fortykcc.ui.components.LoadingState
import io.github.joshuaklassen.fortykcc.ui.components.PaneScaffold
import io.github.joshuaklassen.fortykcc.ui.components.PickerField
import io.github.joshuaklassen.fortykcc.ui.components.PredictionLabel
import io.github.joshuaklassen.fortykcc.ui.feature.games.PredictionPickerDialog
import io.github.joshuaklassen.fortykcc.ui.feature.games.resultText
import io.github.joshuaklassen.fortykcc.ui.feature.games.title
import io.github.joshuaklassen.fortykcc.ui.navigation.AppActions
import io.github.joshuaklassen.fortykcc.ui.navigation.NewItemShortcut
import io.github.joshuaklassen.fortykcc.ui.navigation.TopLevelDestination
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme

@Composable
fun LiveRoundScreen(actions: AppActions, viewModel: LiveRoundViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val addGame = {
        val tournament = state.tournament
        val round = state.round
        if (tournament != null && round != null) actions.editGame(tournamentId = tournament.id, roundId = round.id)
    }
    NewItemShortcut(addGame)
    LiveRoundContent(
        state = state,
        onSelect = viewModel::select,
        onChangePrediction = viewModel::changePrediction,
        onEnterResult = actions::editOutcome,
        onAddGame = addGame,
        onOpenEvents = { actions.openTopLevel(TopLevelDestination.EVENTS) },
        onOpenSettings = actions::openSettings,
    )
}

@Composable
fun LiveRoundContent(
    state: LiveRoundUiState,
    onSelect: (tournamentId: Long, roundId: Long) -> Unit,
    onChangePrediction: (gameId: Long, predictionId: Long) -> Unit,
    onEnterResult: (gameId: Long) -> Unit,
    onAddGame: () -> Unit,
    onOpenEvents: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var choosingRound by rememberSaveable { mutableStateOf(false) }
    var predictionFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val tournament = state.tournament
    val round = state.round
    val title = if (tournament != null && round != null) {
        "${tournament.name} · ${stringResource(R.string.round_number, round.number)}"
    } else {
        stringResource(R.string.live_title)
    }

    AdaptiveSupportingPane(
        mainPane = { showProjectionInline ->
            PaneScaffold(
                title = title,
                actions = {
                    if (state.tournaments.isNotEmpty()) {
                        IconButton(onClick = { choosingRound = true }) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = stringResource(R.string.live_select_round))
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings_title))
                    }
                },
                floatingActionButton = {
                    if (round != null) {
                        ExtendedFloatingActionButton(
                            onClick = onAddGame,
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text(stringResource(R.string.live_add_game)) },
                        )
                    }
                },
            ) { padding ->
                when {
                    state.loading -> LoadingState(Modifier.padding(padding))
                    tournament == null || round == null -> EmptyState(
                        icon = painterResource(R.drawable.icon_tournaments),
                        title = stringResource(R.string.live_no_events_title),
                        message = stringResource(R.string.live_no_events_text),
                        actionLabel = stringResource(R.string.go_to_events),
                        onAction = onOpenEvents,
                        modifier = Modifier.padding(padding),
                    )
                    else -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 300.dp),
                        modifier = Modifier
                            .padding(padding)
                            .fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            start = FortyKccTheme.spacing.md,
                            end = FortyKccTheme.spacing.md,
                            bottom = 96.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.md),
                        verticalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.md),
                    ) {
                        item(key = "__team", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                stringResource(R.string.live_team, tournament.team.name),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (showProjectionInline && state.games.isNotEmpty()) {
                            item(key = "__projection", span = { GridItemSpan(maxLineSpan) }) {
                                ProjectionCard(state.projection, compact = true)
                            }
                        }
                        if (state.games.isEmpty()) {
                            item(key = "__empty", span = { GridItemSpan(maxLineSpan) }) {
                                EmptyState(
                                    icon = painterResource(R.drawable.icon_live_round),
                                    title = stringResource(R.string.live_no_games_title),
                                    message = stringResource(R.string.live_no_games_text),
                                    actionLabel = stringResource(R.string.live_add_game),
                                    onAction = onAddGame,
                                )
                            }
                        }
                        items(state.games, key = { it.id }) { game ->
                            LiveGameCard(
                                game = game,
                                state = state,
                                onChangePrediction = { predictionFor = game.id },
                                onEnterResult = { onEnterResult(game.id) },
                            )
                        }
                    }
                }
            }
        },
        supportingPane = {
            PaneScaffold(title = stringResource(R.string.live_projection)) { padding ->
                Column(
                    Modifier
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(FortyKccTheme.spacing.md),
                ) {
                    if (state.games.isEmpty()) {
                        Text(
                            stringResource(R.string.live_no_games_text),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        ProjectionCard(state.projection, compact = false)
                    }
                }
            }
        },
    )

    if (choosingRound) {
        RoundChooserDialog(
            tournaments = state.tournaments,
            initialTournament = tournament,
            initialRoundId = round?.id,
            onConfirm = { t, r -> onSelect(t, r); choosingRound = false },
            onDismiss = { choosingRound = false },
        )
    }
    val game = predictionFor?.let { id -> state.games.firstOrNull { it.id == id } }
    if (game != null) {
        PredictionPickerDialog(
            predictions = state.predictions,
            currentId = game.currentPrediction?.id,
            onSelect = { onChangePrediction(game.id, it.id); predictionFor = null },
            onDismiss = { predictionFor = null },
        )
    }
}

@Composable
private fun statusLabel(status: ProjectionStatus): String = stringResource(
    when (status) {
        ProjectionStatus.WINNING -> R.string.live_status_winning
        ProjectionStatus.CONTESTED -> R.string.live_status_contested
        ProjectionStatus.LOSING -> R.string.live_status_losing
    },
)

private fun statusIcon(status: ProjectionStatus) = when (status) {
    ProjectionStatus.WINNING -> Icons.Default.CheckCircle
    ProjectionStatus.CONTESTED -> Icons.AutoMirrored.Filled.TrendingFlat
    ProjectionStatus.LOSING -> Icons.Default.RemoveCircle
}

/** Low / Mid / High totals. Each shows its status as colour, icon and text, so colour is never the only cue. */
@Composable
fun ProjectionCard(projection: Projection, compact: Boolean, modifier: Modifier = Modifier) {
    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(FortyKccTheme.spacing.md), verticalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.sm)) {
            val totals = listOf(
                Triple(R.string.live_low, projection.low, projection.lowStatus),
                Triple(R.string.live_mid, projection.mid, projection.midStatus),
                Triple(R.string.live_high, projection.high, projection.highStatus),
            )
            if (compact) {
                Row(horizontalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.sm)) {
                    totals.forEach { (label, value, status) -> TotalTile(stringResource(label), value, status, Modifier.weight(1f)) }
                }
            } else {
                totals.forEach { (label, value, status) -> TotalTile(stringResource(label), value, status, Modifier.fillMaxWidth()) }
            }
            Text(
                stringResource(R.string.live_thresholds, projection.lossThreshold, projection.winThreshold, projection.maxPoints),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                stringResource(R.string.live_completed, projection.completedCount, projection.gameCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (projection.gameCount > 0) {
                Text(
                    if (projection.pointsNeededToWin > 0) {
                        stringResource(R.string.live_points_needed, projection.pointsNeededToWin)
                    } else {
                        stringResource(R.string.live_points_secured)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun TotalTile(label: String, value: Int, status: ProjectionStatus, modifier: Modifier = Modifier) {
    val colors = FortyKccTheme.status
    val statusText = statusLabel(status)
    Surface(
        color = colors.container(status),
        contentColor = colors.content(status),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = "$label $value, $statusText" },
    ) {
        Column(Modifier.padding(FortyKccTheme.spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(value.toString(), style = MaterialTheme.typography.displaySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(statusIcon(status), contentDescription = null, modifier = Modifier.padding(end = FortyKccTheme.spacing.xs))
                Text(statusText, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun LiveGameCard(
    game: Game,
    state: LiveRoundUiState,
    onChangePrediction: () -> Unit,
    onEnterResult: () -> Unit,
) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(FortyKccTheme.spacing.md), verticalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.xs)) {
            Text(game.title(), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.game_vs, state.faction(game.playerFactionKey), state.faction(game.opponentFactionKey)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val result = game.resultText()
            if (result != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(result, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = FortyKccTheme.spacing.xs))
                }
            } else {
                PredictionLabel(game.currentPrediction)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.xs)) {
                if (!game.isComplete) {
                    TextButton(onClick = onChangePrediction) { Text(stringResource(R.string.game_change_prediction)) }
                }
                TextButton(onClick = onEnterResult) {
                    Text(stringResource(if (game.isComplete) R.string.game_edit_outcome else R.string.game_record_outcome))
                }
            }
        }
    }
}

@Composable
private fun RoundChooserDialog(
    tournaments: List<Tournament>,
    initialTournament: Tournament?,
    initialRoundId: Long?,
    onConfirm: (tournamentId: Long, roundId: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var tournamentId by rememberSaveable { mutableStateOf(initialTournament?.id ?: tournaments.firstOrNull()?.id) }
    var roundId by rememberSaveable { mutableStateOf(initialRoundId) }
    val tournament = tournaments.firstOrNull { it.id == tournamentId }
    val rounds = tournament?.rounds.orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.live_select_round)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.sm)) {
                PickerField(
                    label = stringResource(R.string.live_choose_tournament),
                    options = tournaments,
                    selected = tournament,
                    optionLabel = { it.name },
                    onSelect = { t ->
                        tournamentId = t?.id
                        roundId = t?.rounds?.firstOrNull()?.id
                    },
                )
                PickerField(
                    label = stringResource(R.string.live_choose_round),
                    options = rounds,
                    selected = rounds.firstOrNull { it.id == roundId },
                    optionLabel = { stringResource(R.string.round_number, it.number) },
                    onSelect = { roundId = it?.id },
                    enabled = rounds.isNotEmpty(),
                )
            }
        },
        confirmButton = {
            val t = tournamentId
            val r = roundId
            TextButton(onClick = { if (t != null && r != null) onConfirm(t, r) }, enabled = t != null && r != null) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

