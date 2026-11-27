package io.github.joshuaklassen.fortykcc.domain.logic

import io.github.joshuaklassen.fortykcc.domain.model.Outcome
import kotlin.math.abs

/**
 * World Team Championship style conversion of a game's victory points into team points.
 * Every full 5 VP of difference beyond the first 5 moves one team point from the loser to the
 * winner: a difference of 0–5 is 10–10, 6–10 is 11–9, ... and 51 or more is 20–0.
 */
object WtcScoring {
    const val MAX_TEAM_POINTS = 20
    const val DRAW_TEAM_POINTS = 10

    fun teamPoints(playerScore: Int, opponentScore: Int): Pair<Int, Int> {
        val difference = playerScore - opponentScore
        val swing = if (difference == 0) 0 else ((abs(difference) - 1) / 5).coerceAtMost(DRAW_TEAM_POINTS)
        val winner = DRAW_TEAM_POINTS + swing
        val loser = DRAW_TEAM_POINTS - swing
        return if (difference >= 0) winner to loser else loser to winner
    }

    fun outcome(playerScore: Int, opponentScore: Int): Outcome {
        val (player, opponent) = teamPoints(playerScore, opponentScore)
        return Outcome(
            playerScore = playerScore,
            opponentScore = opponentScore,
            playerTeamPoints = player,
            opponentTeamPoints = opponent,
        )
    }
}
