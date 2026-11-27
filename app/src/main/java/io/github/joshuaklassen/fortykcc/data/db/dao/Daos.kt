package io.github.joshuaklassen.fortykcc.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import io.github.joshuaklassen.fortykcc.data.db.entity.GameEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.GameWithDetails
import io.github.joshuaklassen.fortykcc.data.db.entity.PlayerEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.PlayerTeamCrossRef
import io.github.joshuaklassen.fortykcc.data.db.entity.PlayerWithTeams
import io.github.joshuaklassen.fortykcc.data.db.entity.PredictionChangeEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.PredictionChangeWithPrediction
import io.github.joshuaklassen.fortykcc.data.db.entity.PredictionEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.RoundEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.TeamEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.TeamWithPlayers
import io.github.joshuaklassen.fortykcc.data.db.entity.TournamentEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.TournamentWithTeamAndRounds
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
abstract class RosterDao {
    @Transaction
    @Query("SELECT * FROM player ORDER BY name COLLATE NOCASE, id")
    abstract fun observePlayers(): Flow<List<PlayerWithTeams>>

    @Transaction
    @Query("SELECT * FROM player WHERE id = :id")
    abstract fun observePlayer(id: Long): Flow<PlayerWithTeams?>

    @Transaction
    @Query("SELECT * FROM player WHERE id = :id")
    abstract suspend fun getPlayer(id: Long): PlayerWithTeams?

    @Transaction
    @Query("SELECT * FROM team ORDER BY name COLLATE NOCASE, id")
    abstract fun observeTeams(): Flow<List<TeamWithPlayers>>

    @Transaction
    @Query("SELECT * FROM team WHERE id = :id")
    abstract fun observeTeam(id: Long): Flow<TeamWithPlayers?>

    @Query("SELECT * FROM team WHERE id = :id")
    abstract suspend fun getTeam(id: Long): TeamEntity?

    @Query("SELECT COUNT(*) FROM team WHERE name = :name COLLATE NOCASE AND id != :excludeId")
    abstract suspend fun countTeamsNamed(name: String, excludeId: Long): Int

    @Query("SELECT name FROM tournament WHERE team_id = :teamId ORDER BY date DESC")
    abstract suspend fun tournamentNamesForTeam(teamId: Long): List<String>

    @Insert
    protected abstract suspend fun insertPlayer(player: PlayerEntity): Long

    @Update
    protected abstract suspend fun updatePlayer(player: PlayerEntity)

    @Query("DELETE FROM player WHERE id = :id")
    abstract suspend fun deletePlayer(id: Long)

    @Insert
    abstract suspend fun insertTeam(team: TeamEntity): Long

    @Update
    abstract suspend fun updateTeam(team: TeamEntity)

    @Query("DELETE FROM team WHERE id = :id")
    abstract suspend fun deleteTeam(id: Long)

    @Query("DELETE FROM player_team WHERE player_id = :playerId")
    protected abstract suspend fun clearPlayerTeams(playerId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertCrossRefs(refs: List<PlayerTeamCrossRef>)

    /** Inserts or updates the player and replaces their team memberships in one transaction. */
    @Transaction
    open suspend fun savePlayer(player: PlayerEntity, teamIds: Set<Long>): Long {
        val id = if (player.id == 0L) insertPlayer(player) else player.id.also { updatePlayer(player) }
        clearPlayerTeams(id)
        insertCrossRefs(teamIds.map { PlayerTeamCrossRef(playerId = id, teamId = it) })
        return id
    }
}

@Dao
abstract class TournamentDao {
    @Transaction
    @Query("SELECT * FROM tournament ORDER BY date DESC, name COLLATE NOCASE, id")
    abstract fun observeTournaments(): Flow<List<TournamentWithTeamAndRounds>>

    @Transaction
    @Query("SELECT * FROM tournament WHERE id = :id")
    abstract fun observeTournament(id: Long): Flow<TournamentWithTeamAndRounds?>

    @Transaction
    @Query("SELECT * FROM tournament WHERE id = :id")
    abstract suspend fun getTournament(id: Long): TournamentWithTeamAndRounds?

    @Query("SELECT COUNT(*) FROM game WHERE round_id = :roundId")
    abstract suspend fun countGamesInRound(roundId: Long): Int

    @Insert
    protected abstract suspend fun insertTournament(tournament: TournamentEntity): Long

    @Update
    protected abstract suspend fun updateTournament(tournament: TournamentEntity)

    @Query("DELETE FROM tournament WHERE id = :id")
    abstract suspend fun deleteTournament(id: Long)

    @Query("SELECT * FROM round WHERE tournament_id = :tournamentId")
    protected abstract suspend fun roundsFor(tournamentId: Long): List<RoundEntity>

    @Insert
    protected abstract suspend fun insertRound(round: RoundEntity): Long

    @Update
    protected abstract suspend fun updateRound(round: RoundEntity)

    @Delete
    protected abstract suspend fun deleteRound(round: RoundEntity)

    /**
     * Inserts or updates the tournament and makes its rounds match [rounds] exactly, numbering them
     * 1..n in list order. Rounds whose id is not in [rounds] are deleted (and their games with them).
     */
    @Transaction
    open suspend fun saveTournament(tournament: TournamentEntity, rounds: List<RoundEntity>): Long {
        val id = if (tournament.id == 0L) {
            insertTournament(tournament)
        } else {
            updateTournament(tournament)
            tournament.id
        }
        val keptIds = rounds.mapNotNull { it.id.takeIf { roundId -> roundId != 0L } }.toSet()
        val existing = roundsFor(id)
        existing.filter { it.id !in keptIds }.forEach { deleteRound(it) }
        // Move kept rounds out of the way first so renumbering never trips the unique index.
        existing.filter { it.id in keptIds }.forEach { updateRound(it.copy(number = -it.id.toInt())) }
        rounds.forEachIndexed { index, round ->
            val numbered = round.copy(tournamentId = id, number = index + 1)
            if (round.id == 0L) insertRound(numbered) else updateRound(numbered)
        }
        return id
    }
}

@Dao
abstract class GameDao {
    @Transaction
    @Query(
        """
        SELECT game.* FROM game
        JOIN round ON round.id = game.round_id
        JOIN tournament ON tournament.id = round.tournament_id
        ORDER BY tournament.date DESC, tournament.id DESC, round.number DESC, game.id
        """
    )
    abstract fun observeGames(): Flow<List<GameWithDetails>>

    @Transaction
    @Query("SELECT * FROM game WHERE round_id = :roundId ORDER BY id")
    abstract fun observeGamesInRound(roundId: Long): Flow<List<GameWithDetails>>

    @Transaction
    @Query("SELECT * FROM game WHERE id = :id")
    abstract fun observeGame(id: Long): Flow<GameWithDetails?>

    @Query("SELECT * FROM game WHERE id = :id")
    abstract suspend fun getGame(id: Long): GameEntity?

    @Transaction
    @Query("SELECT * FROM prediction_change WHERE game_id = :gameId ORDER BY changed_at, id")
    abstract fun observePredictionChanges(gameId: Long): Flow<List<PredictionChangeWithPrediction>>

    @Transaction
    @Query("SELECT * FROM prediction_change ORDER BY changed_at, id")
    abstract fun observeAllPredictionChanges(): Flow<List<PredictionChangeWithPrediction>>

    @Insert
    protected abstract suspend fun insertGame(game: GameEntity): Long

    @Update
    protected abstract suspend fun updateGame(game: GameEntity)

    @Query("DELETE FROM game WHERE id = :id")
    abstract suspend fun deleteGame(id: Long)

    @Insert
    protected abstract suspend fun insertPredictionChange(change: PredictionChangeEntity): Long

    @Query("UPDATE game SET current_prediction_id = :predictionId WHERE id = :gameId")
    protected abstract suspend fun setCurrentPrediction(gameId: Long, predictionId: Long?)

    @Query(
        """
        UPDATE game SET player_score = :playerScore, opponent_score = :opponentScore,
        player_team_points = :playerTeamPoints, opponent_team_points = :opponentTeamPoints
        WHERE id = :gameId
        """
    )
    abstract suspend fun setOutcome(
        gameId: Long,
        playerScore: Int?,
        opponentScore: Int?,
        playerTeamPoints: Int?,
        opponentTeamPoints: Int?,
    )

    /** Creates a game; its initial prediction becomes the current one and starts the timeline. */
    @Transaction
    open suspend fun createGame(game: GameEntity, now: Instant): Long {
        val id = insertGame(game.copy(id = 0, currentPredictionId = game.initialPredictionId))
        game.initialPredictionId?.let {
            insertPredictionChange(PredictionChangeEntity(gameId = id, predictionId = it, changedAt = now))
        }
        return id
    }

    /**
     * Updates the pairing details of an existing game. Live state (current prediction, outcome) is
     * preserved; changing the initial prediction does not rewrite the timeline.
     */
    @Transaction
    open suspend fun updateGameDetails(game: GameEntity) {
        val existing = getGame(game.id) ?: return
        updateGame(
            game.copy(
                currentPredictionId = existing.currentPredictionId ?: game.initialPredictionId,
                playerScore = existing.playerScore,
                opponentScore = existing.opponentScore,
                playerTeamPoints = existing.playerTeamPoints,
                opponentTeamPoints = existing.opponentTeamPoints,
            )
        )
    }

    /** Sets the live prediction and records the change, unless it is unchanged. */
    @Transaction
    open suspend fun updatePrediction(gameId: Long, predictionId: Long, now: Instant) {
        val existing = getGame(gameId) ?: return
        if (existing.currentPredictionId == predictionId) return
        setCurrentPrediction(gameId, predictionId)
        insertPredictionChange(PredictionChangeEntity(gameId = gameId, predictionId = predictionId, changedAt = now))
    }
}

@Dao
interface PredictionDao {
    @Query("SELECT * FROM prediction ORDER BY min_points DESC, id")
    fun observePredictions(): Flow<List<PredictionEntity>>

    @Query("SELECT * FROM prediction ORDER BY min_points DESC, id")
    suspend fun getPredictions(): List<PredictionEntity>
}
