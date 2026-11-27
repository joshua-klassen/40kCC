package io.github.joshuaklassen.fortykcc.ui.feature.roster

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceKind
import io.github.joshuaklassen.fortykcc.data.repository.RosterRepository
import io.github.joshuaklassen.fortykcc.domain.logic.Field
import io.github.joshuaklassen.fortykcc.domain.logic.FieldErrors
import io.github.joshuaklassen.fortykcc.domain.logic.PlayerDraft
import io.github.joshuaklassen.fortykcc.domain.logic.TeamDraft
import io.github.joshuaklassen.fortykcc.domain.model.Team
import io.github.joshuaklassen.fortykcc.ui.UserMessageBus
import io.github.joshuaklassen.fortykcc.ui.components.FormScaffold
import io.github.joshuaklassen.fortykcc.ui.components.FormTextField
import io.github.joshuaklassen.fortykcc.ui.components.LoadingState
import io.github.joshuaklassen.fortykcc.ui.components.SearchOption
import io.github.joshuaklassen.fortykcc.ui.components.SearchablePickerField
import io.github.joshuaklassen.fortykcc.ui.components.SectionHeader
import io.github.joshuaklassen.fortykcc.ui.components.fieldErrorText
import io.github.joshuaklassen.fortykcc.ui.feature.common.DraftStore
import io.github.joshuaklassen.fortykcc.ui.feature.common.FormStatus
import io.github.joshuaklassen.fortykcc.ui.feature.common.searchOptions
import io.github.joshuaklassen.fortykcc.ui.launchReporting
import io.github.joshuaklassen.fortykcc.ui.navigation.AppActions
import io.github.joshuaklassen.fortykcc.ui.navigation.PlayerEditRoute
import io.github.joshuaklassen.fortykcc.ui.navigation.TeamEditRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ---------------------------------------------------------------- Player

data class PlayerEditUiState(
    val status: FormStatus = FormStatus.LOADING,
    val isNew: Boolean = true,
    val draft: PlayerDraft = PlayerDraft(),
    val errors: FieldErrors = emptyMap(),
    val teams: List<Team> = emptyList(),
    val factions: List<SearchOption> = emptyList(),
)

@HiltViewModel
class PlayerEditViewModel @Inject constructor(
    private val roster: RosterRepository,
    reference: ReferenceDataRepository,
    private val messages: UserMessageBus,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val playerId = savedState.toRoute<PlayerEditRoute>().playerId
    private val drafts = DraftStore(savedState, PlayerDraft.serializer())
    private val form = MutableStateFlow(FormMeta())
    private val factions = reference.searchOptions(ReferenceKind.FACTION)

    private data class FormMeta(val status: FormStatus = FormStatus.LOADING, val errors: FieldErrors = emptyMap())

    val state: StateFlow<PlayerEditUiState> = combine(
        drafts.draft,
        form,
        roster.observeTeams().map { list -> list.map { it.team } },
    ) { draft, meta, teams ->
        PlayerEditUiState(
            status = if (draft == null) FormStatus.LOADING else meta.status,
            isNew = playerId == 0L,
            draft = draft ?: PlayerDraft(),
            errors = meta.errors,
            teams = teams,
            factions = factions,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerEditUiState())

    init {
        viewModelScope.launch {
            if (!drafts.isInitialized) {
                val existing = if (playerId == 0L) null else roster.getPlayer(playerId)
                drafts.initialize(
                    existing?.let {
                        PlayerDraft(
                            id = it.player.id,
                            name = it.player.name,
                            nickname = it.player.nickname.orEmpty(),
                            preferredFactionKey = it.player.preferredFactionKey,
                            teamIds = it.teams.map { team -> team.id }.toSet(),
                        )
                    } ?: PlayerDraft(),
                )
            }
            form.update { it.copy(status = FormStatus.EDITING) }
        }
    }

    fun update(transform: (PlayerDraft) -> PlayerDraft) {
        drafts.update(transform)
        if (form.value.errors.isNotEmpty()) form.update { it.copy(errors = drafts.draft.value?.validate().orEmpty()) }
    }

    fun toggleTeam(teamId: Long) = update { d ->
        d.copy(teamIds = if (teamId in d.teamIds) d.teamIds - teamId else d.teamIds + teamId)
    }

    fun save() {
        val draft = drafts.draft.value ?: return
        val errors = draft.validate()
        form.update { it.copy(errors = errors) }
        if (errors.isNotEmpty() || form.value.status == FormStatus.SAVING) return
        form.update { it.copy(status = FormStatus.SAVING) }
        viewModelScope.launchReporting(messages, R.string.error_save_failed) {
            try {
                roster.savePlayer(draft)
                form.update { it.copy(status = FormStatus.SAVED) }
            } finally {
                form.update { if (it.status == FormStatus.SAVING) it.copy(status = FormStatus.EDITING) else it }
            }
        }
    }
}

@Composable
fun PlayerEditScreen(actions: AppActions, viewModel: PlayerEditViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.status) { if (state.status == FormStatus.SAVED) actions.back() }
    PlayerEditContent(
        state = state,
        onClose = actions::back,
        onSave = viewModel::save,
        onUpdate = viewModel::update,
        onToggleTeam = viewModel::toggleTeam,
    )
}

@Composable
fun PlayerEditContent(
    state: PlayerEditUiState,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onUpdate: ((PlayerDraft) -> PlayerDraft) -> Unit,
    onToggleTeam: (Long) -> Unit,
) {
    FormScaffold(
        title = stringResource(if (state.isNew) R.string.player_new else R.string.player_edit),
        onClose = onClose,
        onSave = onSave,
        saveEnabled = state.status == FormStatus.EDITING,
    ) {
        if (state.status == FormStatus.LOADING) {
            LoadingState()
            return@FormScaffold
        }
        FormTextField(
            value = state.draft.name,
            onValueChange = { v -> onUpdate { it.copy(name = v) } },
            label = stringResource(R.string.player_name),
            error = fieldErrorText(state.errors[Field.NAME]),
        )
        FormTextField(
            value = state.draft.nickname,
            onValueChange = { v -> onUpdate { it.copy(nickname = v) } },
            label = stringResource(R.string.player_nickname),
            imeAction = ImeAction.Done,
        )
        SearchablePickerField(
            label = stringResource(R.string.player_preferred_faction),
            options = state.factions,
            selectedKey = state.draft.preferredFactionKey,
            onSelect = { key -> onUpdate { it.copy(preferredFactionKey = key) } },
            allowNone = true,
        )
        SectionHeader(stringResource(R.string.player_teams))
        if (state.teams.isEmpty()) {
            Text(stringResource(R.string.teams_empty_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        state.teams.forEach { team ->
            val checked = team.id in state.draft.teamIds
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggleTeam(team.id) }),
            ) {
                Checkbox(checked = checked, onCheckedChange = null)
                Text(team.name, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

// ---------------------------------------------------------------- Team

data class TeamEditUiState(
    val status: FormStatus = FormStatus.LOADING,
    val isNew: Boolean = true,
    val draft: TeamDraft = TeamDraft(),
    val errors: FieldErrors = emptyMap(),
)

@HiltViewModel
class TeamEditViewModel @Inject constructor(
    private val roster: RosterRepository,
    private val messages: UserMessageBus,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val teamId = savedState.toRoute<TeamEditRoute>().teamId
    private val drafts = DraftStore(savedState, TeamDraft.serializer())
    private val form = MutableStateFlow(FormMeta())

    private data class FormMeta(val status: FormStatus = FormStatus.LOADING, val errors: FieldErrors = emptyMap())

    val state: StateFlow<TeamEditUiState> = combine(drafts.draft, form) { draft, meta ->
        TeamEditUiState(
            status = if (draft == null) FormStatus.LOADING else meta.status,
            isNew = teamId == 0L,
            draft = draft ?: TeamDraft(),
            errors = meta.errors,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TeamEditUiState())

    init {
        viewModelScope.launch {
            if (!drafts.isInitialized) {
                val existing = if (teamId == 0L) null else roster.getTeam(teamId)
                drafts.initialize(existing?.let { TeamDraft(id = it.id, name = it.name) } ?: TeamDraft())
            }
            form.update { it.copy(status = FormStatus.EDITING) }
        }
    }

    fun setName(name: String) {
        drafts.update { it.copy(name = name) }
        if (form.value.errors.isNotEmpty()) form.update { it.copy(errors = emptyMap()) }
    }

    fun save() {
        val draft = drafts.draft.value ?: return
        if (form.value.status == FormStatus.SAVING) return
        form.update { it.copy(status = FormStatus.SAVING) }
        viewModelScope.launchReporting(messages, R.string.error_save_failed) {
            try {
                val errors = draft.validate(nameTaken = roster.isTeamNameTaken(draft.name, draft.id))
                form.update { it.copy(errors = errors) }
                if (errors.isEmpty()) {
                    roster.saveTeam(draft)
                    form.update { it.copy(status = FormStatus.SAVED) }
                }
            } finally {
                form.update { if (it.status == FormStatus.SAVING) it.copy(status = FormStatus.EDITING) else it }
            }
        }
    }
}

@Composable
fun TeamEditScreen(actions: AppActions, viewModel: TeamEditViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.status) { if (state.status == FormStatus.SAVED) actions.back() }
    FormScaffold(
        title = stringResource(if (state.isNew) R.string.team_new else R.string.team_edit),
        onClose = actions::back,
        onSave = viewModel::save,
        saveEnabled = state.status == FormStatus.EDITING,
    ) {
        if (state.status == FormStatus.LOADING) {
            LoadingState()
        } else {
            FormTextField(
                value = state.draft.name,
                onValueChange = viewModel::setName,
                label = stringResource(R.string.team_name),
                error = fieldErrorText(state.errors[Field.NAME]),
                imeAction = ImeAction.Done,
                onDone = viewModel::save,
            )
        }
    }
}
