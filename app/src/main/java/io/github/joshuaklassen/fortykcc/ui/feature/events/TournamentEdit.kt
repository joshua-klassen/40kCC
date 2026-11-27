package io.github.joshuaklassen.fortykcc.ui.feature.events

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.input.ImeAction
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceDataRepository
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceItem
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceKind
import io.github.joshuaklassen.fortykcc.data.repository.RosterRepository
import io.github.joshuaklassen.fortykcc.data.repository.TournamentRepository
import io.github.joshuaklassen.fortykcc.domain.logic.Field
import io.github.joshuaklassen.fortykcc.domain.logic.FieldErrors
import io.github.joshuaklassen.fortykcc.domain.logic.RoundDraft
import io.github.joshuaklassen.fortykcc.domain.logic.TournamentDraft
import io.github.joshuaklassen.fortykcc.domain.model.Team
import io.github.joshuaklassen.fortykcc.ui.UserMessageBus
import io.github.joshuaklassen.fortykcc.ui.components.FormScaffold
import io.github.joshuaklassen.fortykcc.ui.components.FormTextField
import io.github.joshuaklassen.fortykcc.ui.components.LoadingState
import io.github.joshuaklassen.fortykcc.ui.components.PickerField
import io.github.joshuaklassen.fortykcc.ui.components.SectionHeader
import io.github.joshuaklassen.fortykcc.ui.components.fieldErrorText
import io.github.joshuaklassen.fortykcc.ui.feature.common.DraftStore
import io.github.joshuaklassen.fortykcc.ui.feature.common.FormStatus
import io.github.joshuaklassen.fortykcc.ui.launchReporting
import io.github.joshuaklassen.fortykcc.ui.navigation.AppActions
import io.github.joshuaklassen.fortykcc.ui.navigation.TournamentEditRoute
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class TournamentEditUiState(
    val status: FormStatus = FormStatus.LOADING,
    val isNew: Boolean = true,
    val draft: TournamentDraft = TournamentDraft(),
    val errors: FieldErrors = emptyMap(),
    val teams: List<Team> = emptyList(),
    val primaryMissions: List<ReferenceItem> = emptyList(),
    val deployments: List<ReferenceItem> = emptyList(),
    /** Saved rounds (by id) that already have games, with the game count. */
    val roundGameCounts: Map<Long, Int> = emptyMap(),
    /** Saved rounds with games that the current draft would delete. */
    val roundsLosingGames: List<Pair<Int, Int>> = emptyList(),
)

@HiltViewModel
class TournamentEditViewModel @Inject constructor(
    private val tournaments: TournamentRepository,
    roster: RosterRepository,
    reference: ReferenceDataRepository,
    private val messages: UserMessageBus,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val tournamentId = savedState.toRoute<TournamentEditRoute>().tournamentId
    private val drafts = DraftStore(savedState, TournamentDraft.serializer())
    private val form = MutableStateFlow(FormMeta())
    private val primary = reference.items(ReferenceKind.PRIMARY_MISSION)
    private val deployments = reference.items(ReferenceKind.DEPLOYMENT)

    /** Original round number by id, so deletion warnings can name the round the user knew. */
    private val originalNumbers = MutableStateFlow<Map<Long, Int>>(emptyMap())

    private data class FormMeta(
        val status: FormStatus = FormStatus.LOADING,
        val errors: FieldErrors = emptyMap(),
        val gameCounts: Map<Long, Int> = emptyMap(),
    )

    val state: StateFlow<TournamentEditUiState> = combine(
        drafts.draft,
        form,
        roster.observeTeams().map { list -> list.map { it.team } },
        originalNumbers,
    ) { draft, meta, teams, numbers ->
        val kept = draft?.rounds?.map { it.id }?.toSet().orEmpty()
        TournamentEditUiState(
            status = if (draft == null) FormStatus.LOADING else meta.status,
            isNew = tournamentId == 0L,
            draft = draft ?: TournamentDraft(),
            errors = meta.errors,
            teams = teams,
            primaryMissions = primary,
            deployments = deployments,
            roundGameCounts = meta.gameCounts,
            roundsLosingGames = meta.gameCounts
                .filter { (id, count) -> id !in kept && count > 0 }
                .map { (id, count) -> (numbers[id] ?: 0) to count }
                .sortedBy { it.first },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TournamentEditUiState())

    private var nextLocalKey = System.nanoTime()

    init {
        viewModelScope.launch {
            val existing = if (tournamentId == 0L) null else tournaments.getTournament(tournamentId)
            if (!drafts.isInitialized) {
                drafts.initialize(
                    existing?.let { t ->
                        TournamentDraft(
                            id = t.id,
                            name = t.name,
                            date = t.date,
                            teamId = t.team.id,
                            rounds = t.rounds.map {
                                RoundDraft(
                                    id = it.id,
                                    localKey = it.id,
                                    primaryMissionKey = it.primaryMissionKey,
                                    deploymentKey = it.deploymentKey,
                                )
                            },
                        )
                    } ?: TournamentDraft(rounds = listOf(RoundDraft(localKey = nextKey()))),
                )
            }
            val counts = existing?.rounds?.associate { it.id to tournaments.countGamesInRound(it.id) }.orEmpty()
            originalNumbers.value = existing?.rounds?.associate { it.id to it.number }.orEmpty()
            form.update { it.copy(status = FormStatus.EDITING, gameCounts = counts) }
        }
    }

    private fun nextKey(): Long = -(++nextLocalKey)

    fun update(transform: (TournamentDraft) -> TournamentDraft) {
        drafts.update(transform)
        if (form.value.errors.isNotEmpty()) form.update { it.copy(errors = drafts.draft.value?.validate().orEmpty()) }
    }

    fun addRound() = update { it.copy(rounds = it.rounds + RoundDraft(localKey = nextKey())) }

    fun removeRound(localKey: Long) = update { d -> d.copy(rounds = d.rounds.filterNot { it.localKey == localKey }) }

    fun moveRound(localKey: Long, delta: Int) = update { d ->
        val index = d.rounds.indexOfFirst { it.localKey == localKey }
        val target = index + delta
        if (index < 0 || target !in d.rounds.indices) d else {
            val list = d.rounds.toMutableList()
            list.add(target, list.removeAt(index))
            d.copy(rounds = list)
        }
    }

    fun updateRound(localKey: Long, transform: (RoundDraft) -> RoundDraft) = update { d ->
        d.copy(rounds = d.rounds.map { if (it.localKey == localKey) transform(it) else it })
    }

    fun save() {
        val draft = drafts.draft.value ?: return
        val errors = draft.validate()
        form.update { it.copy(errors = errors) }
        if (errors.isNotEmpty() || form.value.status == FormStatus.SAVING) return
        form.update { it.copy(status = FormStatus.SAVING) }
        viewModelScope.launchReporting(messages, R.string.error_save_failed) {
            try {
                tournaments.saveTournament(draft)
                form.update { it.copy(status = FormStatus.SAVED) }
            } finally {
                form.update { if (it.status == FormStatus.SAVING) it.copy(status = FormStatus.EDITING) else it }
            }
        }
    }
}

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

@Composable
fun TournamentEditScreen(actions: AppActions, viewModel: TournamentEditViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.status) { if (state.status == FormStatus.SAVED) actions.back() }
    TournamentEditContent(
        state = state,
        onClose = actions::back,
        onSave = viewModel::save,
        onUpdate = viewModel::update,
        onAddRound = viewModel::addRound,
        onRemoveRound = viewModel::removeRound,
        onMoveRound = viewModel::moveRound,
        onUpdateRound = viewModel::updateRound,
        onCreateTeam = { actions.editTeam() },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TournamentEditContent(
    state: TournamentEditUiState,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onUpdate: ((TournamentDraft) -> TournamentDraft) -> Unit,
    onAddRound: () -> Unit,
    onRemoveRound: (Long) -> Unit,
    onMoveRound: (Long, Int) -> Unit,
    onUpdateRound: (Long, (RoundDraft) -> RoundDraft) -> Unit,
    onCreateTeam: () -> Unit,
) {
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    FormScaffold(
        title = stringResource(if (state.isNew) R.string.tournament_new else R.string.tournament_edit),
        onClose = onClose,
        onSave = onSave,
        saveEnabled = state.status == FormStatus.EDITING,
    ) {
        if (state.status == FormStatus.LOADING) {
            LoadingState()
            return@FormScaffold
        }
        val draft = state.draft
        FormTextField(
            value = draft.name,
            onValueChange = { v -> onUpdate { it.copy(name = v) } },
            label = stringResource(R.string.tournament_name),
            error = fieldErrorText(state.errors[Field.NAME]),
            imeAction = ImeAction.Done,
        )
        val dateLabel = stringResource(R.string.tournament_date)
        val dateText = draft.date.format(dateFormatter)
        Box(
            Modifier.clearAndSetSemantics {
                contentDescription = "$dateLabel, $dateText"
                role = Role.Button
                onClick(dateLabel) { showDatePicker = true; true }
            },
        ) {
            OutlinedTextField(
                value = dateText,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.tournament_date)) },
                trailingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .clickable(onClickLabel = stringResource(R.string.tournament_date)) { showDatePicker = true },
            )
        }
        if (state.teams.isEmpty()) {
            Text(stringResource(R.string.tournament_needs_team), color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = onCreateTeam) { Text(stringResource(R.string.team_new)) }
        } else {
            PickerField(
                label = stringResource(R.string.tournament_team),
                options = state.teams,
                selected = state.teams.firstOrNull { it.id == draft.teamId },
                optionLabel = { it.name },
                onSelect = { team -> onUpdate { it.copy(teamId = team?.id) } },
                error = fieldErrorText(state.errors[Field.TEAM]),
            )
        }

        SectionHeader(stringResource(R.string.tournament_rounds))
        fieldErrorText(state.errors[Field.ROUNDS])?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        draft.rounds.forEachIndexed { index, round ->
            androidx.compose.runtime.key(round.localKey) {
                RoundEditor(
                    number = index + 1,
                    round = round,
                    state = state,
                    canMoveUp = index > 0,
                    canMoveDown = index < draft.rounds.lastIndex,
                    onMove = { delta -> onMoveRound(round.localKey, delta) },
                    onRemove = { onRemoveRound(round.localKey) },
                    onUpdate = { transform -> onUpdateRound(round.localKey, transform) },
                )
            }
        }
        state.roundsLosingGames.forEach { (number, count) ->
            Text(
                stringResource(R.string.tournament_round_has_games, number, count),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        OutlinedButton(onClick = onAddRound) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text(stringResource(R.string.tournament_add_round), Modifier.padding(start = FortyKccTheme.spacing.sm))
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.draft.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        onUpdate { it.copy(date = date) }
                    }
                    showDatePicker = false
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun RoundEditor(
    number: Int,
    round: RoundDraft,
    state: TournamentEditUiState,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onUpdate: ((RoundDraft) -> RoundDraft) -> Unit,
) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(FortyKccTheme.spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.round_number, number),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = stringResource(R.string.tournament_move_round_up, number))
                }
                IconButton(onClick = { onMove(1) }, enabled = canMoveDown) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = stringResource(R.string.tournament_move_round_down, number))
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.tournament_remove_round, number))
                }
            }
            if (round.id != 0L && (state.roundGameCounts[round.id] ?: 0) > 0) {
                Text(
                    (state.roundGameCounts[round.id] ?: 0).let { pluralStringResource(R.plurals.game_count, it, it) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PickerField(
                label = stringResource(R.string.round_primary),
                options = state.primaryMissions,
                selected = state.primaryMissions.firstOrNull { it.key == round.primaryMissionKey },
                optionLabel = { it.name },
                onSelect = { item -> onUpdate { it.copy(primaryMissionKey = item?.key) } },
                allowNone = true,
            )
            PickerField(
                label = stringResource(R.string.round_deployment),
                options = state.deployments,
                selected = state.deployments.firstOrNull { it.key == round.deploymentKey },
                optionLabel = { it.name },
                onSelect = { item -> onUpdate { it.copy(deploymentKey = item?.key) } },
                allowNone = true,
            )
        }
    }
}

