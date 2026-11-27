package io.github.joshuaklassen.fortykcc.data.repository

import io.github.joshuaklassen.fortykcc.data.db.dao.GameDao
import io.github.joshuaklassen.fortykcc.data.db.dao.PredictionDao
import io.github.joshuaklassen.fortykcc.data.db.dao.RosterDao
import io.github.joshuaklassen.fortykcc.data.db.dao.TournamentDao
import io.github.joshuaklassen.fortykcc.data.db.entity.GameEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.PlayerEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.RoundEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.TeamEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.TournamentEntity
import io.github.joshuaklassen.fortykcc.domain.logic.GameDraft
import io.github.joshuaklassen.fortykcc.domain.logic.PlayerDraft
import io.github.joshuaklassen.fortykcc.domain.logic.TeamDraft
import io.github.joshuaklassen.fortykcc.domain.logic.TournamentDraft
import io.github.joshuaklassen.fortykcc.domain.logic.WtcScoring
import io.github.joshuaklassen.fortykcc.domain.model.Game
import io.github.joshuaklassen.fortykcc.domain.model.PlayerWithTeams
import io.github.joshuaklassen.fortykcc.domain.model.Prediction
import io.github.joshuaklassen.fortykcc.domain.model.PredictionChange
import io.github.joshuaklassen.fortykcc.domain.model.Team
import io.github.joshuaklassen.fortykcc.domain.model.TeamWithPlayers
import io.github.joshuaklassen.fortykcc.domain.model.Tournament
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject

/** Trims, drops blanks and duplicates (case-insensitive), keeping the user's order. */
internal fun List<String>.cleaned(): List<String> =
    map(String::trim).filter(String::isNotEmpty).distinctBy { it.lowercase() }

/** Thrown when a team cannot be deleted because tournaments still use it. */
class TeamInUseException(val tournamentNames: List<String>) : IllegalStateException()

interface RosterRepository {
    fun observePlayers(): Flow<List<PlayerWithTeams>>
    fun observePlayer(id: Long): Flow<PlayerWithTeams?>
    suspend fun getPlayer(id: Long): PlayerWithTeams?
    suspend fun savePlayer(draft: PlayerDraft): Long
    suspend fun deletePlayer(id: Long)

    fun observeTeams(): Flow<List<TeamWithPlayers>>
    fun observeTeam(id: Long): Flow<TeamWithPlayers?>
    suspend fun getTeam(id: Long): Team?
    suspend fun isTeamNameTaken(name: String, excludeId: Long): Boolean
    suspend fun saveTeam(draft: TeamDraft): Long

    /** @throws TeamInUseException if a tournament is played by this team. */
    suspend fun deleteTeam(id: Long)
}

interface TournamentRepository {
    fun observeTournaments(): Flow<List<Tournament>>
    fun observeTournament(id: Long): Flow<Tournament?>
    suspend fun getTournament(id: Long): Tournament?
    suspend fun countGamesInRound(roundId: Long): Int
    suspend fun saveTournament(draft: TournamentDraft): Long
    suspend fun deleteTournament(id: Long)
}

interface GameRepository {
    fun observeGames(): Flow<List<Game>>
    fun observeGamesInRound(roundId: Long): Flow<List<Game>>
    fun observeGame(id: Long): Flow<Game?>
    fun observePredictionChanges(gameId: Long): Flow<List<PredictionChange>>
    fun observeAllPredictionChanges(): Flow<List<PredictionChange>>
    fun observePredictions(): Flow<List<Prediction>>
    suspend fun saveGame(draft: GameDraft): Long
    suspend fun updatePrediction(gameId: Long, predictionId: Long)
    suspend fun recordOutcome(gameId: Long, playerScore: Int, opponentScore: Int)
    suspend fun clearOutcome(gameId: Long)
    suspend fun deleteGame(id: Long)
}

class RoomRosterRepository @Inject constructor(private val dao: RosterDao) : RosterRepository {
    override fun observePlayers() = dao.observePlayers().map { list -> list.map { it.toModel() } }
    override fun observePlayer(id: Long) = dao.observePlayer(id).map { it?.toModel() }
    override suspend fun getPlayer(id: Long) = dao.getPlayer(id)?.toModel()

    override suspend fun savePlayer(draft: PlayerDraft): Long = dao.savePlayer(
        PlayerEntity(
            id = draft.id,
            name = draft.name.trim(),
            nickname = draft.nickname.trim().ifEmpty { null },
            preferredFactionKey = draft.preferredFactionKey,
        ),
        draft.teamIds,
    )

    override suspend fun deletePlayer(id: Long) = dao.deletePlayer(id)

    override fun observeTeams() = dao.observeTeams().map { list -> list.map { it.toModel() } }
    override fun observeTeam(id: Long) = dao.observeTeam(id).map { it?.toModel() }
    override suspend fun getTeam(id: Long) = dao.getTeam(id)?.toModel()

    override suspend fun isTeamNameTaken(name: String, excludeId: Long) =
        dao.countTeamsNamed(name.trim(), excludeId) > 0

    override suspend fun saveTeam(draft: TeamDraft): Long {
        val entity = TeamEntity(id = draft.id, name = draft.name.trim())
        return if (draft.id == 0L) dao.insertTeam(entity) else draft.id.also { dao.updateTeam(entity) }
    }

    override suspend fun deleteTeam(id: Long) {
        val tournaments = dao.tournamentNamesForTeam(id)
        if (tournaments.isNotEmpty()) throw TeamInUseException(tournaments)
        dao.deleteTeam(id)
    }
}

class RoomTournamentRepository @Inject constructor(private val dao: TournamentDao) : TournamentRepository {
    override fun observeTournaments() = dao.observeTournaments().map { list -> list.map { it.toModel() } }
    override fun observeTournament(id: Long) = dao.observeTournament(id).map { it?.toModel() }
    override suspend fun getTournament(id: Long) = dao.getTournament(id)?.toModel()
    override suspend fun countGamesInRound(roundId: Long) = dao.countGamesInRound(roundId)

    override suspend fun saveTournament(draft: TournamentDraft): Long {
        val teamId = requireNotNull(draft.teamId) { "A tournament needs a team" }
        return dao.saveTournament(
            TournamentEntity(id = draft.id, name = draft.name.trim(), date = draft.date, teamId = teamId),
            draft.rounds.mapIndexed { index, round ->
                RoundEntity(
                    id = round.id,
                    tournamentId = draft.id,
                    number = index + 1,
                    primaryMissionKey = round.primaryMissionKey,
                    deploymentKey = round.deploymentKey,
                )
            },
        )
    }

    override suspend fun deleteTournament(id: Long) = dao.deleteTournament(id)
}

class RoomGameRepository @Inject constructor(
    private val gameDao: GameDao,
    private val predictionDao: PredictionDao,
    private val clock: Clock,
) : GameRepository {
    override fun observeGames() = gameDao.observeGames().map { list -> list.map { it.toModel() } }
    override fun observeGamesInRound(roundId: Long) =
        gameDao.observeGamesInRound(roundId).map { list -> list.map { it.toModel() } }

    override fun observeGame(id: Long) = gameDao.observeGame(id).map { it?.toModel() }
    override fun observePredictionChanges(gameId: Long) =
        gameDao.observePredictionChanges(gameId).map { list -> list.map { it.toModel() } }

    override fun observeAllPredictionChanges() =
        gameDao.observeAllPredictionChanges().map { list -> list.map { it.toModel() } }

    override fun observePredictions() = predictionDao.observePredictions().map { list -> list.map { it.toModel() } }

    override suspend fun saveGame(draft: GameDraft): Long {
        val entity = GameEntity(
            id = draft.id,
            roundId = requireNotNull(draft.roundId) { "A game needs a round" },
            playerId = requireNotNull(draft.playerId) { "A game needs a player" },
            playerFactionKey = requireNotNull(draft.playerFactionKey) { "A game needs the player's faction" },
            playerDetachments = draft.playerDetachments.cleaned(),
            playerDisposition = draft.playerDisposition?.name,
            opponentName = draft.opponentName.trim().ifEmpty { null },
            opponentFactionKey = requireNotNull(draft.opponentFactionKey) { "A game needs the opponent's faction" },
            opponentDetachments = draft.opponentDetachments.cleaned(),
            opponentDisposition = draft.opponentDisposition?.name,
            initialPredictionId = draft.initialPredictionId,
        )
        return if (draft.id == 0L) {
            gameDao.createGame(entity, clock.instant())
        } else {
            gameDao.updateGameDetails(entity)
            draft.id
        }
    }

    override suspend fun updatePrediction(gameId: Long, predictionId: Long) =
        gameDao.updatePrediction(gameId, predictionId, clock.instant())

    override suspend fun recordOutcome(gameId: Long, playerScore: Int, opponentScore: Int) {
        val outcome = WtcScoring.outcome(playerScore, opponentScore)
        gameDao.setOutcome(
            gameId = gameId,
            playerScore = outcome.playerScore,
            opponentScore = outcome.opponentScore,
            playerTeamPoints = outcome.playerTeamPoints,
            opponentTeamPoints = outcome.opponentTeamPoints,
        )
    }

    override suspend fun clearOutcome(gameId: Long) = gameDao.setOutcome(gameId, null, null, null, null)

    override suspend fun deleteGame(id: Long) = gameDao.deleteGame(id)
}
