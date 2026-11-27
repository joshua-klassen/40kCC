package io.github.joshuaklassen.fortykcc.ui.feature.roster

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceDataRepository
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceKind
import io.github.joshuaklassen.fortykcc.data.repository.GameRepository
import io.github.joshuaklassen.fortykcc.data.repository.RosterRepository
import io.github.joshuaklassen.fortykcc.data.repository.TeamInUseException
import io.github.joshuaklassen.fortykcc.data.repository.TournamentRepository
import io.github.joshuaklassen.fortykcc.domain.model.PlayerWithTeams
import io.github.joshuaklassen.fortykcc.domain.model.TeamWithPlayers
import io.github.joshuaklassen.fortykcc.ui.UserMessageBus
import io.github.joshuaklassen.fortykcc.ui.launchReporting
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

enum class RosterTab { PLAYERS, TEAMS }

data class PlayerRecord(val games: Int = 0, val teamPoints: Int = 0)

data class RosterUiState(
    val loading: Boolean = true,
    val tab: RosterTab = RosterTab.PLAYERS,
    val players: List<PlayerWithTeams> = emptyList(),
    val teams: List<TeamWithPlayers> = emptyList(),
    val records: Map<Long, PlayerRecord> = emptyMap(),
    val teamTournaments: Map<Long, List<String>> = emptyMap(),
    val factionNames: Map<String, String> = emptyMap(),
    val factionIcons: Map<String, Int> = emptyMap(),
)

@HiltViewModel
class RosterViewModel @Inject constructor(
    private val roster: RosterRepository,
    tournaments: TournamentRepository,
    games: GameRepository,
    reference: ReferenceDataRepository,
    private val messages: UserMessageBus,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val factions = reference.items(ReferenceKind.FACTION)

    val state: StateFlow<RosterUiState> = combine(
        savedState.getStateFlow(KEY_TAB, RosterTab.PLAYERS),
        roster.observePlayers(),
        roster.observeTeams(),
        tournaments.observeTournaments(),
        games.observeGames(),
    ) { tab, players, teams, tournamentList, gameList ->
        RosterUiState(
            loading = false,
            tab = tab,
            players = players,
            teams = teams,
            records = gameList.filter { it.isComplete }.groupBy { it.player.id }.mapValues { (_, playerGames) ->
                PlayerRecord(games = playerGames.size, teamPoints = playerGames.sumOf { it.outcome!!.playerTeamPoints })
            },
            teamTournaments = tournamentList.groupBy({ it.team.id }, { it.name }),
            factionNames = factions.associate { it.key to it.name },
            factionIcons = factions.mapNotNull { item -> item.iconRes?.let { item.key to it } }.toMap(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RosterUiState())

    fun selectTab(tab: RosterTab) {
        savedState[KEY_TAB] = tab
    }

    fun deletePlayer(id: Long) = viewModelScope.launchReporting(messages, R.string.error_delete_failed) {
        roster.deletePlayer(id)
        messages.post(R.string.message_deleted)
    }

    fun deleteTeam(team: TeamWithPlayers) = viewModelScope.launchReporting(messages, R.string.error_delete_failed) {
        try {
            roster.deleteTeam(team.team.id)
            messages.post(R.string.message_deleted)
        } catch (e: TeamInUseException) {
            messages.post(R.string.error_team_in_use, team.team.name, e.tournamentNames.joinToString())
        }
    }

    private companion object {
        const val KEY_TAB = "tab"
    }
}
