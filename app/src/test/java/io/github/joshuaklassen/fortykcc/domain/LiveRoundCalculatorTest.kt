package io.github.joshuaklassen.fortykcc.domain

import io.github.joshuaklassen.fortykcc.TestData
import io.github.joshuaklassen.fortykcc.TestData.game
import io.github.joshuaklassen.fortykcc.TestData.outcome
import io.github.joshuaklassen.fortykcc.domain.logic.LiveRoundCalculator
import io.github.joshuaklassen.fortykcc.domain.logic.ProjectionStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class LiveRoundCalculatorTest {
    @Test
    fun `no games projects zero and is contested`() {
        val p = LiveRoundCalculator.project(emptyList())
        assertEquals(0, p.low)
        assertEquals(0, p.high)
        assertEquals(-6, p.lossThreshold)
        assertEquals(6, p.winThreshold)
        assertEquals(ProjectionStatus.CONTESTED, p.midStatus)
    }

    @Test
    fun `thresholds are half the maximum plus or minus six`() {
        val p = LiveRoundCalculator.project(List(5) { game(it + 1L) })
        assertEquals(44, p.lossThreshold)
        assertEquals(56, p.winThreshold)
        assertEquals(100, p.maxPoints)
    }

    @Test
    fun `unfinished games use their prediction band`() {
        val p = LiveRoundCalculator.project(listOf(game(1, prediction = TestData.advantage), game(2, prediction = TestData.close)))
        assertEquals(12 + 9, p.low)
        assertEquals(15 + 11, p.high)
        assertEquals((21 + 26) / 2, p.mid)
        assertEquals(0, p.completedCount)
    }

    @Test
    fun `a game without a prediction spans the full range`() {
        val p = LiveRoundCalculator.project(listOf(game(1, prediction = null)))
        assertEquals(0, p.low)
        assertEquals(20, p.high)
    }

    @Test
    fun `finished games count their actual team points at both ends`() {
        val p = LiveRoundCalculator.project(listOf(game(1, outcome = outcome(17)), game(2, outcome = outcome(3))))
        assertEquals(20, p.low)
        assertEquals(20, p.high)
        assertEquals(2, p.completedCount)
    }

    @Test
    fun `mixed round from the sample data`() {
        val p = LiveRoundCalculator.project(TestData.liveGames)
        // Finished: 14 + 9. In play: guaranteed 16-20, disadvantage 5-8, volatile 0-4.
        assertEquals(23 + 16 + 5 + 0, p.low)
        assertEquals(23 + 20 + 8 + 4, p.high)
        assertEquals(ProjectionStatus.LOSING, p.lowStatus)
        assertEquals(ProjectionStatus.CONTESTED, p.highStatus)
        assertEquals(56 - 44, p.pointsNeededToWin)
    }

    @Test
    fun `status boundaries are inclusive`() {
        val five = List(5) { game(it + 1L, outcome = outcome(10)) }
        val base = LiveRoundCalculator.project(five)
        assertEquals(ProjectionStatus.LOSING, LiveRoundCalculator.status(44, base))
        assertEquals(ProjectionStatus.CONTESTED, LiveRoundCalculator.status(45, base))
        assertEquals(ProjectionStatus.CONTESTED, LiveRoundCalculator.status(55, base))
        assertEquals(ProjectionStatus.WINNING, LiveRoundCalculator.status(56, base))
    }

    @Test
    fun `points needed is zero once the low end reaches the win threshold`() {
        val p = LiveRoundCalculator.project(List(3) { game(it + 1L, outcome = outcome(20)) })
        assertEquals(0, p.pointsNeededToWin)
        assertEquals(ProjectionStatus.WINNING, p.lowStatus)
    }
}
