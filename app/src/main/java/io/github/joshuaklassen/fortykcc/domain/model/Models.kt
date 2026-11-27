package io.github.joshuaklassen.fortykcc.domain.model

import java.time.Instant
import java.time.LocalDate

/** The Force Disposition each army picks for a game. Stored by enum name (stable across languages). */
enum class Disposition { TAKE_AND_HOLD, PURGE_THE_FOE, DISRUPTION, RECONNAISSANCE, PRIORITY_ASSETS;

    companion object {
        fun fromKey(key: String?): Disposition? = entries.firstOrNull { it.name == key }
    }
}

data class Team(val id: Long, val name: String)

data class Player(
    val id: Long,
    val name: String,
    val nickname: String?,
    val preferredFactionKey: String?,
) {
    val displayName: String get() = if (nickname.isNullOrBlank()) name else "$name \"$nickname\""
}

data class PlayerWithTeams(val player: Player, val teams: List<Team>)

data class TeamWithPlayers(val team: Team, val players: List<Player>)

data class Round(
    val id: Long,
    val tournamentId: Long,
    val number: Int,
    val primaryMissionKey: String?,
    val deploymentKey: String?,
)

data class Tournament(
    val id: Long,
    val name: String,
    val date: LocalDate,
    val team: Team,
    val rounds: List<Round>,
)

data class Prediction(
    val id: Long,
    val name: String,
    val color: Int,
    val minPoints: Int,
    val maxPoints: Int,
)

data class Outcome(
    val playerScore: Int,
    val opponentScore: Int,
    val playerTeamPoints: Int,
    val opponentTeamPoints: Int,
)

/** A game together with everything needed to display it. */
data class Game(
    val id: Long,
    val player: Player,
    val playerFactionKey: String,
    val playerDetachments: List<String>,
    val playerDisposition: Disposition?,
    val opponentName: String?,
    val opponentFactionKey: String,
    val opponentDetachments: List<String>,
    val opponentDisposition: Disposition?,
    val round: Round,
    val tournamentId: Long,
    val tournamentName: String,
    val tournamentDate: LocalDate,
    val team: Team,
    val initialPrediction: Prediction?,
    val currentPrediction: Prediction?,
    val outcome: Outcome?,
) {
    val isComplete: Boolean get() = outcome != null
}

data class PredictionChange(
    val id: Long,
    val gameId: Long,
    val prediction: Prediction,
    val changedAt: Instant,
)
