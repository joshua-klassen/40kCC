package io.github.joshuaklassen.fortykcc.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate

@Entity(tableName = "player")
data class PlayerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val nickname: String? = null,
    @ColumnInfo(name = "preferred_faction_key") val preferredFactionKey: String? = null,
)

@Entity(
    tableName = "team",
    indices = [Index(value = ["name"], unique = true)],
)
data class TeamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(
    tableName = "player_team",
    primaryKeys = ["player_id", "team_id"],
    indices = [Index("team_id")],
    foreignKeys = [
        ForeignKey(
            entity = PlayerEntity::class,
            parentColumns = ["id"],
            childColumns = ["player_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TeamEntity::class,
            parentColumns = ["id"],
            childColumns = ["team_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlayerTeamCrossRef(
    @ColumnInfo(name = "player_id") val playerId: Long,
    @ColumnInfo(name = "team_id") val teamId: Long,
)

/** A tournament is always played by exactly one of your teams (decision D4). */
@Entity(
    tableName = "tournament",
    indices = [Index("team_id")],
    foreignKeys = [
        ForeignKey(
            entity = TeamEntity::class,
            parentColumns = ["id"],
            childColumns = ["team_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
)
data class TournamentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val date: LocalDate,
    @ColumnInfo(name = "team_id") val teamId: Long,
)

@Entity(
    tableName = "round",
    indices = [Index(value = ["tournament_id", "number"], unique = true)],
    foreignKeys = [
        ForeignKey(
            entity = TournamentEntity::class,
            parentColumns = ["id"],
            childColumns = ["tournament_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RoundEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "tournament_id") val tournamentId: Long,
    val number: Int,
    @ColumnInfo(name = "primary_mission_key") val primaryMissionKey: String? = null,
    @ColumnInfo(name = "deployment_key") val deploymentKey: String? = null,
)

@Entity(tableName = "prediction")
data class PredictionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Int,
    @ColumnInfo(name = "min_points") val minPoints: Int,
    @ColumnInfo(name = "max_points") val maxPoints: Int,
)

/**
 * One pairing in a round. Live-round state (current prediction) and the outcome live on the
 * game row itself; the team is implied by round -> tournament.
 */
@Entity(
    tableName = "game",
    indices = [
        Index("round_id"),
        Index("player_id"),
        Index("initial_prediction_id"),
        Index("current_prediction_id"),
    ],
    foreignKeys = [
        ForeignKey(
            entity = RoundEntity::class,
            parentColumns = ["id"],
            childColumns = ["round_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = PlayerEntity::class,
            parentColumns = ["id"],
            childColumns = ["player_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = PredictionEntity::class,
            parentColumns = ["id"],
            childColumns = ["initial_prediction_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = PredictionEntity::class,
            parentColumns = ["id"],
            childColumns = ["current_prediction_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
)
data class GameEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "round_id") val roundId: Long,
    @ColumnInfo(name = "player_id") val playerId: Long,
    @ColumnInfo(name = "player_faction_key") val playerFactionKey: String,
    @ColumnInfo(name = "player_detachments") val playerDetachments: List<String> = emptyList(),
    @ColumnInfo(name = "player_disposition") val playerDisposition: String? = null,
    @ColumnInfo(name = "opponent_name") val opponentName: String? = null,
    @ColumnInfo(name = "opponent_faction_key") val opponentFactionKey: String,
    @ColumnInfo(name = "opponent_detachments") val opponentDetachments: List<String> = emptyList(),
    @ColumnInfo(name = "opponent_disposition") val opponentDisposition: String? = null,
    @ColumnInfo(name = "initial_prediction_id") val initialPredictionId: Long? = null,
    @ColumnInfo(name = "current_prediction_id") val currentPredictionId: Long? = null,
    @ColumnInfo(name = "player_score") val playerScore: Int? = null,
    @ColumnInfo(name = "opponent_score") val opponentScore: Int? = null,
    @ColumnInfo(name = "player_team_points") val playerTeamPoints: Int? = null,
    @ColumnInfo(name = "opponent_team_points") val opponentTeamPoints: Int? = null,
)

/** Every time a game's prediction is set or changed (decision D5). */
@Entity(
    tableName = "prediction_change",
    indices = [Index("game_id"), Index("prediction_id")],
    foreignKeys = [
        ForeignKey(
            entity = GameEntity::class,
            parentColumns = ["id"],
            childColumns = ["game_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = PredictionEntity::class,
            parentColumns = ["id"],
            childColumns = ["prediction_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PredictionChangeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "game_id") val gameId: Long,
    @ColumnInfo(name = "prediction_id") val predictionId: Long,
    @ColumnInfo(name = "changed_at") val changedAt: Instant,
)
