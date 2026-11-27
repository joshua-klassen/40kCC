package io.github.joshuaklassen.fortykcc.ui.feature.roster

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.domain.model.PlayerWithTeams
import io.github.joshuaklassen.fortykcc.domain.model.TeamWithPlayers
import io.github.joshuaklassen.fortykcc.ui.adaptive.AdaptiveListDetail
import io.github.joshuaklassen.fortykcc.ui.adaptive.ListDetailState
import io.github.joshuaklassen.fortykcc.ui.adaptive.rememberListDetailState
import io.github.joshuaklassen.fortykcc.ui.components.ConfirmDeleteDialog
import io.github.joshuaklassen.fortykcc.ui.components.DetailRow
import io.github.joshuaklassen.fortykcc.ui.components.AppIcon
import io.github.joshuaklassen.fortykcc.ui.components.EmptyState
import io.github.joshuaklassen.fortykcc.ui.components.FactionIcon
import io.github.joshuaklassen.fortykcc.ui.components.LoadingState
import io.github.joshuaklassen.fortykcc.ui.components.PaneScaffold
import io.github.joshuaklassen.fortykcc.ui.components.SectionHeader
import io.github.joshuaklassen.fortykcc.ui.components.SelectableListItem
import io.github.joshuaklassen.fortykcc.ui.navigation.AppActions
import io.github.joshuaklassen.fortykcc.ui.navigation.NewItemShortcut
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme

@Composable
fun RosterScreen(actions: AppActions, viewModel: RosterViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listDetail = rememberListDetailState()
    val onNew = { if (state.tab == RosterTab.PLAYERS) actions.editPlayer() else actions.editTeam() }
    NewItemShortcut(onNew)
    RosterContent(
        state = state,
        listDetail = listDetail,
        onTabSelected = { tab ->
            viewModel.selectTab(tab)
            listDetail.clear()
        },
        onNew = onNew,
        onEditPlayer = actions::editPlayer,
        onEditTeam = actions::editTeam,
        onDeletePlayer = { id ->
            viewModel.deletePlayer(id)
            if (listDetail.selectedId == id) listDetail.clear()
        },
        onDeleteTeam = { team ->
            viewModel.deleteTeam(team)
            if (listDetail.selectedId == team.team.id) listDetail.clear()
        },
    )
}

private sealed interface PendingDelete {
    data class Player(val player: PlayerWithTeams) : PendingDelete
    data class Team(val team: TeamWithPlayers) : PendingDelete
}

@Composable
fun RosterContent(
    state: RosterUiState,
    listDetail: ListDetailState,
    onTabSelected: (RosterTab) -> Unit,
    onNew: () -> Unit,
    onEditPlayer: (Long) -> Unit,
    onEditTeam: (Long) -> Unit,
    onDeletePlayer: (Long) -> Unit,
    onDeleteTeam: (TeamWithPlayers) -> Unit,
) {
    var pendingDeleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    val pendingDelete: PendingDelete? = pendingDeleteId?.let { id ->
        if (state.tab == RosterTab.PLAYERS) {
            state.players.firstOrNull { it.player.id == id }?.let { PendingDelete.Player(it) }
        } else {
            state.teams.firstOrNull { it.team.id == id }?.let { PendingDelete.Team(it) }
        }
    }

    AdaptiveListDetail(
        state = listDetail,
        listPane = {
            PaneScaffold(
                title = stringResource(R.string.nav_roster),
                floatingActionButton = {
                    ExtendedFloatingActionButton(
                        onClick = onNew,
                        icon = { Icon(Icons.Default.Add, contentDescription = null) },
                        text = {
                            Text(stringResource(if (state.tab == RosterTab.PLAYERS) R.string.player_new else R.string.team_new))
                        },
                    )
                },
            ) { padding ->
                Column(Modifier.padding(padding)) {
                    PrimaryTabRow(selectedTabIndex = state.tab.ordinal) {
                        Tab(
                            selected = state.tab == RosterTab.PLAYERS,
                            onClick = { onTabSelected(RosterTab.PLAYERS) },
                            text = { Text(stringResource(R.string.roster_players)) },
                            icon = { AppIcon(R.drawable.icon_players, contentDescription = null) },
                        )
                        Tab(
                            selected = state.tab == RosterTab.TEAMS,
                            onClick = { onTabSelected(RosterTab.TEAMS) },
                            text = { Text(stringResource(R.string.roster_teams)) },
                            icon = { AppIcon(R.drawable.icon_teams, contentDescription = null) },
                        )
                    }
                    when {
                        state.loading -> LoadingState()
                        state.tab == RosterTab.PLAYERS && state.players.isEmpty() -> EmptyState(
                            icon = painterResource(R.drawable.icon_players),
                            title = stringResource(R.string.players_empty_title),
                            message = stringResource(R.string.players_empty_text),
                            actionLabel = stringResource(R.string.player_new),
                            onAction = onNew,
                        )
                        state.tab == RosterTab.TEAMS && state.teams.isEmpty() -> EmptyState(
                            icon = painterResource(R.drawable.icon_teams),
                            title = stringResource(R.string.teams_empty_title),
                            message = stringResource(R.string.teams_empty_text),
                            actionLabel = stringResource(R.string.team_new),
                            onAction = onNew,
                        )
                        state.tab == RosterTab.PLAYERS -> LazyColumn(Modifier.fillMaxSize()) {
                            items(state.players, key = { it.player.id }) { entry ->
                                val faction = entry.player.preferredFactionKey
                                SelectableListItem(
                                    headline = entry.player.displayName,
                                    supporting = listOfNotNull(
                                        faction?.let { state.factionNames[it] ?: it },
                                        entry.teams.joinToString { it.name }.ifEmpty { null },
                                    ).joinToString(" · ").ifEmpty { null },
                                    leading = { FactionIcon(faction?.let { state.factionIcons[it] }, contentDescription = null) },
                                    selected = listDetail.isTwoPane && listDetail.selectedId == entry.player.id,
                                    onClick = { listDetail.select(entry.player.id) },
                                    onEdit = { onEditPlayer(entry.player.id) },
                                    onDelete = { pendingDeleteId = entry.player.id },
                                )
                            }
                        }
                        else -> LazyColumn(Modifier.fillMaxSize()) {
                            items(state.teams, key = { it.team.id }) { entry ->
                                SelectableListItem(
                                    headline = entry.team.name,
                                    supporting = pluralStringResource(R.plurals.member_count, entry.players.size, entry.players.size),
                                    leading = { AppIcon(R.drawable.icon_teams, contentDescription = null) },
                                    selected = listDetail.isTwoPane && listDetail.selectedId == entry.team.id,
                                    onClick = { listDetail.select(entry.team.id) },
                                    onEdit = { onEditTeam(entry.team.id) },
                                    onDelete = { pendingDeleteId = entry.team.id },
                                )
                            }
                        }
                    }
                }
            }
        },
        detailPane = { id ->
            val onBack = if (listDetail.isTwoPane) null else ({ listDetail.clear() })
            if (state.tab == RosterTab.PLAYERS) {
                val entry = state.players.firstOrNull { it.player.id == id }
                PaneScaffold(
                    title = entry?.player?.displayName ?: stringResource(R.string.roster_players),
                    onBack = onBack,
                    actions = {
                        if (entry != null) {
                            IconButton(onClick = { onEditPlayer(entry.player.id) }) {
                                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit))
                            }
                            IconButton(onClick = { pendingDeleteId = entry.player.id }) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                            }
                        }
                    },
                ) { padding ->
                    if (entry == null) {
                        EmptyState(painterResource(R.drawable.icon_players), stringResource(R.string.roster_players), stringResource(R.string.select_item_hint), Modifier.padding(padding))
                    } else {
                        PlayerDetail(entry, state, Modifier.padding(padding))
                    }
                }
            } else {
                val entry = state.teams.firstOrNull { it.team.id == id }
                PaneScaffold(
                    title = entry?.team?.name ?: stringResource(R.string.roster_teams),
                    onBack = onBack,
                    actions = {
                        if (entry != null) {
                            IconButton(onClick = { onEditTeam(entry.team.id) }) {
                                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit))
                            }
                            IconButton(onClick = { pendingDeleteId = entry.team.id }) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                            }
                        }
                    },
                ) { padding ->
                    if (entry == null) {
                        EmptyState(painterResource(R.drawable.icon_teams), stringResource(R.string.roster_teams), stringResource(R.string.select_item_hint), Modifier.padding(padding))
                    } else {
                        TeamDetail(entry, state.teamTournaments[entry.team.id].orEmpty(), Modifier.padding(padding))
                    }
                }
            }
        },
    )

    when (val pending = pendingDelete) {
        is PendingDelete.Player -> ConfirmDeleteDialog(
            title = stringResource(R.string.player_delete_title, pending.player.player.name),
            text = stringResource(R.string.player_delete_text),
            onConfirm = { onDeletePlayer(pending.player.player.id); pendingDeleteId = null },
            onDismiss = { pendingDeleteId = null },
        )
        is PendingDelete.Team -> ConfirmDeleteDialog(
            title = stringResource(R.string.team_delete_title, pending.team.team.name),
            text = stringResource(R.string.team_delete_text),
            onConfirm = { onDeleteTeam(pending.team); pendingDeleteId = null },
            onDismiss = { pendingDeleteId = null },
        )
        null -> Unit
    }
}

@Composable
private fun PlayerDetail(entry: PlayerWithTeams, state: RosterUiState, modifier: Modifier = Modifier) {
    val record = state.records[entry.player.id] ?: PlayerRecord()
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(FortyKccTheme.spacing.md)
            .widthIn(max = 720.dp),
    ) {
        DetailRow(stringResource(R.string.player_name), entry.player.name)
        entry.player.nickname?.let { DetailRow(stringResource(R.string.player_nickname), it) }
        DetailRow(
            stringResource(R.string.player_preferred_faction),
            entry.player.preferredFactionKey?.let { state.factionNames[it] ?: it } ?: stringResource(R.string.none_option),
        )
        DetailRow(stringResource(R.string.player_record), stringResource(R.string.player_record_value, record.games, record.teamPoints))
        SectionHeader(stringResource(R.string.player_teams))
        if (entry.teams.isEmpty()) {
            Text(stringResource(R.string.player_no_teams), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            entry.teams.forEach { Text(it.name, style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

@Composable
private fun TeamDetail(entry: TeamWithPlayers, tournaments: List<String>, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(FortyKccTheme.spacing.md)
            .widthIn(max = 720.dp),
    ) {
        SectionHeader(stringResource(R.string.team_members))
        if (entry.players.isEmpty()) {
            Text(stringResource(R.string.team_no_members), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            entry.players.forEach { Text(it.displayName, style = MaterialTheme.typography.bodyLarge) }
        }
        SectionHeader(stringResource(R.string.team_tournaments))
        if (tournaments.isEmpty()) {
            Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            tournaments.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
        }
    }
}
