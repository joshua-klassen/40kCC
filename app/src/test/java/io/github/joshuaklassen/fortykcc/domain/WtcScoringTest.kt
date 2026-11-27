package io.github.joshuaklassen.fortykcc.domain

import io.github.joshuaklassen.fortykcc.domain.logic.WtcScoring
import org.junit.Assert.assertEquals
import org.junit.Test

class WtcScoringTest {
    private fun points(player: Int, opponent: Int) = WtcScoring.teamPoints(player, opponent)

    @Test
    fun `a draw or small margin is 10-10`() {
        assertEquals(10 to 10, points(50, 50))
        assertEquals(10 to 10, points(55, 50))
        assertEquals(10 to 10, points(50, 55))
    }

    @Test
    fun `every five points beyond the first five moves one team point`() {
        assertEquals(11 to 9, points(56, 50))
        assertEquals(11 to 9, points(60, 50))
        assertEquals(12 to 8, points(61, 50))
        assertEquals(19 to 1, points(100, 50))
    }

    @Test
    fun `a margin of 51 or more is 20-0`() {
        assertEquals(20 to 0, points(101, 50))
        assertEquals(20 to 0, points(150, 0))
        assertEquals(20 to 0, points(200, 0))
    }

    @Test
    fun `losing mirrors winning`() {
        for (margin in 0..120) {
            val (win, lose) = points(margin, 0)
            assertEquals(lose to win, points(0, margin))
            assertEquals(20, win + lose)
        }
    }

    @Test
    fun `outcome carries scores and team points`() {
        val outcome = WtcScoring.outcome(72, 60)
        assertEquals(72, outcome.playerScore)
        assertEquals(60, outcome.opponentScore)
        assertEquals(12, outcome.playerTeamPoints)
        assertEquals(8, outcome.opponentTeamPoints)
    }
}
