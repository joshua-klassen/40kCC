package io.github.joshuaklassen.fortykcc.ui.feature.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.joshuaklassen.fortykcc.domain.model.Disposition
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import io.github.joshuaklassen.fortykcc.data.repository.GameRepository
import io.github.joshuaklassen.fortykcc.data.repository.RosterRepository
import io.github.joshuaklassen.fortykcc.data.repository.TournamentRepository
import io.github.joshuaklassen.fortykcc.domain.logic.Field
import io.github.joshuaklassen.fortykcc.domain.logic.FieldErrors
import io.github.joshuaklassen.fortykcc.domain.logic.GameDraft
import io.github.joshuaklassen.fortykcc.domain.logic.OutcomeDraft
import io.github.joshuaklassen.fortykcc.domain.model.Game
import io.github.joshuaklassen.fortykcc.domain.model.PlayerWithTeams
import io.github.joshuaklassen.fortykcc.domain.model.Prediction
import io.github.joshuaklassen.fortykcc.domain.model.Tournament
import io.github.joshuaklassen.fortykcc.ui.UserMessageBus
import io.github.joshuaklassen.fortykcc.ui.components.AdaptiveFieldRow
import io.github.joshuaklassen.fortykcc.ui.components.FormScaffold
import io.github.joshuaklassen.fortykcc.ui.components.FormTextField
import io.github.joshuaklassen.fortykcc.ui.components.LoadingState
import io.github.joshuaklassen.fortykcc.ui.components.PickerField
import io.github.joshuaklassen.fortykcc.ui.components.SearchOption
import io.github.joshuaklassen.fortykcc.ui.components.SearchablePickerField
import io.github.joshuaklassen.fortykcc.ui.components.SectionHeader
import io.github.joshuaklassen.fortykcc.ui.components.fieldErrorText
import io.github.joshuaklassen.fortykcc.ui.feature.common.DraftStore
import io.github.joshuaklassen.fortykcc.ui.feature.common.FormStatus
import io.github.joshuaklassen.fortykcc.ui.feature.common.searchOptions
import io.github.joshuaklassen.fortykcc.ui.launchReporting
import io.github.joshuaklassen.fortykcc.ui.navigation.AppActions
import io.github.joshuaklassen.fortykcc.ui.navigation.GameEditRoute
import io.github.joshuaklassen.fortykcc.ui.navigation.OutcomeEditRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ---------------------------------------------------------------- Game form

data class GameEditUiState(
    val status: FormStatus = FormStatus.LOADING,
    val isNew: Boolean = true,
    val draft: GameDraft = GameDraft(),
    val errors: FieldErrors = emptyMap(),
    val tournaments: List<Tournament> = emptyList(),
    val players: List<PlayerWithTeams> = emptyList(),
    val predictions: List<Prediction> = emptyList(),
    val factions: List<SearchOption> = emptyList(),
    val detachmentsByFaction: Map<String, List<String>> = emptyMap(),
) {
    val tournament: Tournament? get() = tournaments.firstOrNull { it.id == draft.tournamentId }

    /** The tournament team's members first, then everyone else, so the likely pick is at the top. */
    val orderedPlayers: List<PlayerWithTeams>
        get() {
            val teamId = tournament?.team?.id ?: return players
            val (onTeam, others) = players.partition { p -> p.teams.any { it.id == teamId } }
            return onTeam + others
        }

    val selectedPlayer: PlayerWithTeams? get() = players.firstOrNull { it.player.id == draft.playerId }

    /** Non-null when the chosen player isn't on the tournament's team (allowed, but flagged). */
    val notOnTeamWarning: Pair<String, String>?
        get() {
            val player = selectedPlayer ?: return null
            val team = tournament?.team ?: return null
            return if (player.teams.none { it.id == team.id }) player.player.name to team.name else null
        }
}

@HiltViewModel
class GameEditViewModel @Inject constructor(
    private val games: GameRepository,
    tournaments: TournamentRepository,
    roster: RosterRepository,
    reference: ReferenceDataRepository,
    private val messages: UserMessageBus,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val route = savedState.toRoute<GameEditRoute>()
    private val drafts = DraftStore(savedState, GameDraft.serializer())
    private val form = MutableStateFlow(FormMeta())
    private val factionItems = reference.items(ReferenceKind.FACTION)
    private val factionOptions = reference.searchOptions(ReferenceKind.FACTION)

    private data class FormMeta(val status: FormStatus = FormStatus.LOADING, val errors: FieldErrors = emptyMap())

    val state: StateFlow<GameEditUiState> = combine(
        drafts.draft,
        form,
        tournaments.observeTournaments(),
        roster.observePlayers(),
        games.observePredictions(),
    ) { draft, meta, tournamentList, players, predictions ->
        GameEditUiState(
            status = if (draft == null) FormStatus.LOADING else meta.status,
            isNew = route.gameId == 0L,
            draft = draft ?: GameDraft(),
            errors = meta.errors,
            tournaments = tournamentList.filter { it.rounds.isNotEmpty() },
            players = players,
            predictions = predictions,
            factions = factionOptions,
            detachmentsByFaction = factionItems.associate { it.key to it.detachments },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GameEditUiState())

    init {
        viewModelScope.launch {
            if (!drafts.isInitialized) {
                val existing = if (route.gameId == 0L) null else games.observeGame(route.gameId).first()
                drafts.initialize(existing?.toDraft() ?: newDraft(tournaments))
            }
            form.update { it.copy(status = FormStatus.EDITING) }
        }
    }

    private suspend fun newDraft(tournaments: TournamentRepository): GameDraft {
        val tournament = if (route.tournamentId != 0L) tournaments.getTournament(route.tournamentId) else null
        return GameDraft(
            tournamentId = tournament?.id,
            roundId = tournament?.rounds?.firstOrNull { it.id == route.roundId }?.id
                ?: tournament?.rounds?.firstOrNull()?.id,
        )
    }

    private fun Game.toDraft() = GameDraft(
        id = id,
        tournamentId = tournamentId,
        roundId = round.id,
        playerId = player.id,
        playerFactionKey = playerFactionKey,
        playerDetachments = playerDetachments,
        playerDisposition = playerDisposition,
        opponentName = opponentName.orEmpty(),
        opponentFactionKey = opponentFactionKey,
        opponentDetachments = opponentDetachments,
        opponentDisposition = opponentDisposition,
        initialPredictionId = initialPrediction?.id,
    )

    fun update(transform: (GameDraft) -> GameDraft) {
        drafts.update(transform)
        if (form.value.errors.isNotEmpty()) form.update { it.copy(errors = drafts.draft.value?.validate().orEmpty()) }
    }

    fun selectTournament(tournament: Tournament?) = update {
        it.copy(tournamentId = tournament?.id, roundId = tournament?.rounds?.firstOrNull()?.id)
    }

    /** Picking a player fills in their preferred faction if no faction has been chosen yet. */
    fun selectPlayer(player: PlayerWithTeams?) = update {
        it.copy(
            playerId = player?.player?.id,
            playerFactionKey = it.playerFactionKey ?: player?.player?.preferredFactionKey,
        )
    }

    fun selectPlayerFaction(key: String?) = update {
        it.copy(playerFactionKey = key, playerDetachments = if (key != it.playerFactionKey) emptyList() else it.playerDetachments)
    }

    fun selectOpponentFaction(key: String?) = update {
        it.copy(opponentFactionKey = key, opponentDetachments = if (key != it.opponentFactionKey) emptyList() else it.opponentDetachments)
    }

    fun save() {
        val draft = drafts.draft.value ?: return
        val errors = draft.validate()
        form.update { it.copy(errors = errors) }
        if (errors.isNotEmpty() || form.value.status == FormStatus.SAVING) return
        form.update { it.copy(status = FormStatus.SAVING) }
        viewModelScope.launchReporting(messages, R.string.error_save_failed) {
            try {
                games.saveGame(draft)
                form.update { it.copy(status = FormStatus.SAVED) }
            } finally {
                form.update { if (it.status == FormStatus.SAVING) it.copy(status = FormStatus.EDITING) else it }
            }
        }
    }
}

@Composable
fun GameEditScreen(actions: AppActions, viewModel: GameEditViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.status) { if (state.status == FormStatus.SAVED) actions.back() }
    GameEditContent(
        state = state,
        onClose = actions::back,
        onSave = viewModel::save,
        onUpdate = viewModel::update,
        onSelectTournament = viewModel::selectTournament,
        onSelectPlayer = viewModel::selectPlayer,
        onSelectPlayerFaction = viewModel::selectPlayerFaction,
        onSelectOpponentFaction = viewModel::selectOpponentFaction,
    )
}

@Composable
fun GameEditContent(
    state: GameEditUiState,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onUpdate: ((GameDraft) -> GameDraft) -> Unit,
    onSelectTournament: (Tournament?) -> Unit,
    onSelectPlayer: (PlayerWithTeams?) -> Unit,
    onSelectPlayerFaction: (String?) -> Unit,
    onSelectOpponentFaction: (String?) -> Unit,
) {
    FormScaffold(
        title = stringResource(if (state.isNew) R.string.game_new else R.string.game_edit),
        onClose = onClose,
        onSave = onSave,
        saveEnabled = state.status == FormStatus.EDITING,
    ) {
        if (state.status == FormStatus.LOADING) {
            LoadingState()
            return@FormScaffold
        }
        val draft = state.draft
        AdaptiveFieldRow(
            first = { modifier ->
                PickerField(
                    label = stringResource(R.string.game_tournament),
                    options = state.tournaments,
                    selected = state.tournament,
                    optionLabel = { it.name },
                    onSelect = onSelectTournament,
                    modifier = modifier,
                )
            },
            second = { modifier ->
                val rounds = state.tournament?.rounds.orEmpty()
                PickerField(
                    label = stringResource(R.string.game_round),
                    options = rounds,
                    selected = rounds.firstOrNull { it.id == draft.roundId },
                    optionLabel = { stringResource(R.string.round_number, it.number) },
                    onSelect = { round -> onUpdate { it.copy(roundId = round?.id) } },
                    error = fieldErrorText(state.errors[Field.ROUND]),
                    enabled = rounds.isNotEmpty(),
                    modifier = modifier,
                )
            },
        )

        AdaptiveFieldRow(
            first = { modifier ->
                Column(modifier) {
                    SectionHeader(stringResource(R.string.game_player))
                    PickerField(
                        label = stringResource(R.string.game_player),
                        options = state.orderedPlayers,
                        selected = state.selectedPlayer,
                        optionLabel = { it.player.displayName },
                        onSelect = onSelectPlayer,
                        error = fieldErrorText(state.errors[Field.PLAYER]),
                    )
                    state.notOnTeamWarning?.let { (player, team) ->
                        Text(
                            stringResource(R.string.game_not_on_team_warning, player, team),
                            color = MaterialTheme.colorScheme.tertiary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    SearchablePickerField(
                        label = stringResource(R.string.game_player_faction),
                        options = state.factions,
                        selectedKey = draft.playerFactionKey,
                        onSelect = onSelectPlayerFaction,
                        error = fieldErrorText(state.errors[Field.PLAYER_FACTION]),
                    )
                    DetachmentsField(
                        known = state.detachmentsByFaction[draft.playerFactionKey].orEmpty(),
                        selected = draft.playerDetachments,
                        onChange = { list -> onUpdate { it.copy(playerDetachments = list) } },
                    )
                    DispositionField(draft.playerDisposition) { d -> onUpdate { it.copy(playerDisposition = d) } }
                }
            },
            second = { modifier ->
                Column(modifier) {
                    SectionHeader(stringResource(R.string.game_opponent))
                    FormTextField(
                        value = draft.opponentName,
                        onValueChange = { v -> onUpdate { it.copy(opponentName = v) } },
                        label = stringResource(R.string.game_opponent_name),
                    )
                    SearchablePickerField(
                        label = stringResource(R.string.game_opponent_faction),
                        options = state.factions,
                        selectedKey = draft.opponentFactionKey,
                        onSelect = onSelectOpponentFaction,
                        error = fieldErrorText(state.errors[Field.OPPONENT_FACTION]),
                    )
                    DetachmentsField(
                        known = state.detachmentsByFaction[draft.opponentFactionKey].orEmpty(),
                        selected = draft.opponentDetachments,
                        onChange = { list -> onUpdate { it.copy(opponentDetachments = list) } },
                    )
                    DispositionField(draft.opponentDisposition) { d -> onUpdate { it.copy(opponentDisposition = d) } }
                }
            },
        )

        SectionHeader(stringResource(R.string.game_initial_prediction))
        PickerField(
            label = stringResource(R.string.game_initial_prediction),
            options = state.predictions,
            selected = state.predictions.firstOrNull { it.id == draft.initialPredictionId },
            optionLabel = { "${it.name} (${it.minPoints}–${it.maxPoints})" },
            onSelect = { p -> onUpdate { it.copy(initialPredictionId = p?.id) } },
            allowNone = true,
        )
    }
}

/**
 * Several detachments per army: the faction's known detachments as toggle chips, plus a text
 * field for anything not in the reference list (new or homebrew detachments).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetachmentsField(known: List<String>, selected: List<String>, onChange: (List<String>) -> Unit) {
    var other by rememberSaveable { mutableStateOf("") }
    val addOther = {
        val value = other.trim()
        if (value.isNotEmpty() && selected.none { it.equals(value, ignoreCase = true) }) onChange(selected + value)
        other = ""
    }
    Column(Modifier.padding(vertical = FortyKccTheme.spacing.xs)) {
        Text(stringResource(R.string.game_detachments), style = MaterialTheme.typography.labelLarge)
        val chips = known + selected.filter { s -> known.none { it.equals(s, ignoreCase = true) } }
        if (chips.isEmpty()) {
            Text(
                stringResource(R.string.game_detachments_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.sm)) {
            chips.forEach { detachment ->
                val isSelected = detachment in selected
                FilterChip(
                    selected = isSelected,
                    onClick = { onChange(if (isSelected) selected - detachment else selected + detachment) },
                    label = { Text(detachment) },
                    leadingIcon = if (isSelected) ({ Icon(Icons.Default.Check, contentDescription = null) }) else null,
                )
            }
        }
        OutlinedTextField(
            value = other,
            onValueChange = { other = it },
            label = { Text(stringResource(R.string.game_detachment_other)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { addOther() }),
            trailingIcon = {
                IconButton(onClick = addOther, enabled = other.isNotBlank()) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.game_detachment_add))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DispositionField(selected: Disposition?, onSelect: (Disposition?) -> Unit) {
    PickerField(
        label = stringResource(R.string.game_disposition),
        options = Disposition.entries,
        selected = selected,
        optionLabel = { stringResource(it.labelRes()) },
        onSelect = onSelect,
        allowNone = true,
    )
}

// ---------------------------------------------------------------- Result form

data class OutcomeEditUiState(
    val status: FormStatus = FormStatus.LOADING,
    val game: Game? = null,
    val draft: OutcomeDraft = OutcomeDraft(),
    val errors: FieldErrors = emptyMap(),
)

@HiltViewModel
class OutcomeEditViewModel @Inject constructor(
    private val games: GameRepository,
    private val messages: UserMessageBus,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val gameId = savedState.toRoute<OutcomeEditRoute>().gameId
    private val drafts = DraftStore(savedState, OutcomeDraft.serializer())
    private val form = MutableStateFlow(FormMeta())

    private data class FormMeta(val status: FormStatus = FormStatus.LOADING, val errors: FieldErrors = emptyMap())

    val state: StateFlow<OutcomeEditUiState> = combine(drafts.draft, form, games.observeGame(gameId)) { draft, meta, game ->
        OutcomeEditUiState(
            status = if (draft == null) FormStatus.LOADING else meta.status,
            game = game,
            draft = draft ?: OutcomeDraft(),
            errors = meta.errors,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OutcomeEditUiState())

    init {
        viewModelScope.launch {
            if (!drafts.isInitialized) {
                val outcome = games.observeGame(gameId).filterNotNull().first().outcome
                drafts.initialize(
                    OutcomeDraft(
                        playerScore = outcome?.playerScore?.toString().orEmpty(),
                        opponentScore = outcome?.opponentScore?.toString().orEmpty(),
                    ),
                )
            }
            form.update { it.copy(status = FormStatus.EDITING) }
        }
    }

    fun setPlayerScore(value: String) = update { it.copy(playerScore = value.filter(Char::isDigit).take(3)) }
    fun setOpponentScore(value: String) = update { it.copy(opponentScore = value.filter(Char::isDigit).take(3)) }

    private fun update(transform: (OutcomeDraft) -> OutcomeDraft) {
        drafts.update(transform)
        if (form.value.errors.isNotEmpty()) form.update { it.copy(errors = drafts.draft.value?.validate().orEmpty()) }
    }

    fun save() {
        val draft = drafts.draft.value ?: return
        val errors = draft.validate()
        form.update { it.copy(errors = errors) }
        if (errors.isNotEmpty() || form.value.status == FormStatus.SAVING) return
        form.update { it.copy(status = FormStatus.SAVING) }
        viewModelScope.launchReporting(messages, R.string.error_save_failed) {
            try {
                games.recordOutcome(gameId, draft.playerScore.trim().toInt(), draft.opponentScore.trim().toInt())
                form.update { it.copy(status = FormStatus.SAVED) }
            } finally {
                form.update { if (it.status == FormStatus.SAVING) it.copy(status = FormStatus.EDITING) else it }
            }
        }
    }
}

@Composable
fun OutcomeEditScreen(actions: AppActions, viewModel: OutcomeEditViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.status) { if (state.status == FormStatus.SAVED) actions.back() }
    OutcomeEditContent(
        state = state,
        onClose = actions::back,
        onSave = viewModel::save,
        onPlayerScore = viewModel::setPlayerScore,
        onOpponentScore = viewModel::setOpponentScore,
    )
}

@Composable
fun OutcomeEditContent(
    state: OutcomeEditUiState,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onPlayerScore: (String) -> Unit,
    onOpponentScore: (String) -> Unit,
) {
    FormScaffold(
        title = state.game?.title() ?: stringResource(R.string.outcome_title),
        onClose = onClose,
        onSave = onSave,
        saveEnabled = state.status == FormStatus.EDITING,
    ) {
        val game = state.game
        if (state.status == FormStatus.LOADING || game == null) {
            LoadingState()
            return@FormScaffold
        }
        AdaptiveFieldRow(
            first = { modifier ->
                FormTextField(
                    value = state.draft.playerScore,
                    onValueChange = onPlayerScore,
                    label = stringResource(R.string.outcome_player_score, game.player.name),
                    error = fieldErrorText(state.errors[Field.PLAYER_SCORE]),
                    keyboardType = KeyboardType.Number,
                    modifier = modifier,
                )
            },
            second = { modifier ->
                FormTextField(
                    value = state.draft.opponentScore,
                    onValueChange = onOpponentScore,
                    label = stringResource(R.string.outcome_opponent_score, game.opponentLabel()),
                    error = fieldErrorText(state.errors[Field.OPPONENT_SCORE]),
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                    onDone = onSave,
                    modifier = modifier,
                )
            },
        )
        val points = state.draft.teamPoints()
        Text(
            text = points?.let { stringResource(R.string.outcome_preview, it.first, it.second) }
                ?: stringResource(R.string.outcome_preview_pending),
            style = if (points != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyMedium,
            modifier = Modifier,
        )
    }
}
