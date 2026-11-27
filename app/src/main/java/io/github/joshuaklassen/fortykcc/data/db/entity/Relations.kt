package io.github.joshuaklassen.fortykcc.data.db.entity

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation

data class PlayerWithTeams(
    @Embedded val player: PlayerEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = PlayerTeamCrossRef::class,
            parentColumn = "player_id",
            entityColumn = "team_id",
        ),
    )
    val teams: List<TeamEntity>,
)

data class TeamWithPlayers(
    @Embedded val team: TeamEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = PlayerTeamCrossRef::class,
            parentColumn = "team_id",
            entityColumn = "player_id",
        ),
    )
    val players: List<PlayerEntity>,
)

data class TournamentWithTeam(
    @Embedded val tournament: TournamentEntity,
    @Relation(parentColumn = "team_id", entityColumn = "id")
    val team: TeamEntity,
)

data class TournamentWithTeamAndRounds(
    @Embedded val tournament: TournamentEntity,
    @Relation(parentColumn = "team_id", entityColumn = "id")
    val team: TeamEntity,
    @Relation(parentColumn = "id", entityColumn = "tournament_id")
    val rounds: List<RoundEntity>,
)

data class RoundWithTournament(
    @Embedded val round: RoundEntity,
    @Relation(
        parentColumn = "tournament_id",
        entityColumn = "id",
        entity = TournamentEntity::class,
    )
    val tournament: TournamentWithTeam,
)

data class GameWithDetails(
    @Embedded val game: GameEntity,
    @Relation(parentColumn = "player_id", entityColumn = "id")
    val player: PlayerEntity,
    @Relation(
        parentColumn = "round_id",
        entityColumn = "id",
        entity = RoundEntity::class,
    )
    val round: RoundWithTournament,
    @Relation(parentColumn = "initial_prediction_id", entityColumn = "id")
    val initialPrediction: PredictionEntity?,
    @Relation(parentColumn = "current_prediction_id", entityColumn = "id")
    val currentPrediction: PredictionEntity?,
)

data class PredictionChangeWithPrediction(
    @Embedded val change: PredictionChangeEntity,
    @Relation(parentColumn = "prediction_id", entityColumn = "id")
    val prediction: PredictionEntity,
)
