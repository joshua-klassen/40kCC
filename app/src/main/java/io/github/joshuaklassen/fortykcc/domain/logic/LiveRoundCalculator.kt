package io.github.joshuaklassen.fortykcc.domain.logic

import io.github.joshuaklassen.fortykcc.domain.model.Game

enum class ProjectionStatus { LOSING, CONTESTED, WINNING }

data class Projection(
    val gameCount: Int,
    val completedCount: Int,
    val low: Int,
    val mid: Int,
    val high: Int,
    val lossThreshold: Int,
    val winThreshold: Int,
) {
    val lowStatus: ProjectionStatus get() = LiveRoundCalculator.status(low, this)
    val midStatus: ProjectionStatus get() = LiveRoundCalculator.status(mid, this)
    val highStatus: ProjectionStatus get() = LiveRoundCalculator.status(high, this)
    val maxPoints: Int get() = gameCount * WtcScoring.MAX_TEAM_POINTS

    /** Team points still needed (at the low end) to reach the win threshold; 0 if already there. */
    val pointsNeededToWin: Int get() = (winThreshold - low).coerceAtLeast(0)
}

/**
 * Projects a round's team total from each game's outcome (if complete) or its current
 * prediction band (if not). Thresholds follow decision D8: losing at or below
 * `games × 10 − 6`, winning at or above `games × 10 + 6`.
 */
object LiveRoundCalculator {
    const val THRESHOLD_MARGIN = 6

    fun project(games: List<Game>): Projection {
        var low = 0
        var high = 0
        games.forEach { game ->
            val outcome = game.outcome
            if (outcome != null) {
                low += outcome.playerTeamPoints
                high += outcome.playerTeamPoints
            } else {
                low += game.currentPrediction?.minPoints ?: 0
                high += game.currentPrediction?.maxPoints ?: WtcScoring.MAX_TEAM_POINTS
            }
        }
        val half = games.size * WtcScoring.DRAW_TEAM_POINTS
        return Projection(
            gameCount = games.size,
            completedCount = games.count { it.isComplete },
            low = low,
            mid = (low + high) / 2,
            high = high,
            lossThreshold = half - THRESHOLD_MARGIN,
            winThreshold = half + THRESHOLD_MARGIN,
        )
    }

    fun status(total: Int, projection: Projection): ProjectionStatus = when {
        projection.gameCount == 0 -> ProjectionStatus.CONTESTED
        total <= projection.lossThreshold -> ProjectionStatus.LOSING
        total >= projection.winThreshold -> ProjectionStatus.WINNING
        else -> ProjectionStatus.CONTESTED
    }
}
