package io.github.joshuaklassen.fortykcc.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import io.github.joshuaklassen.fortykcc.data.db.PredictionSeed
import io.github.joshuaklassen.fortykcc.data.repository.TeamInUseException
import io.github.joshuaklassen.fortykcc.domain.logic.GameDraft
import io.github.joshuaklassen.fortykcc.domain.logic.PlayerDraft
import io.github.joshuaklassen.fortykcc.domain.logic.RoundDraft
import io.github.joshuaklassen.fortykcc.domain.logic.TeamDraft
import io.github.joshuaklassen.fortykcc.domain.logic.TournamentDraft
import io.github.joshuaklassen.fortykcc.domain.model.Disposition
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DatabaseTest {
    @get:Rule val database = DatabaseRule()

    private val roster get() = database.roster
    private val tournaments get() = database.tournaments
    private val games get() = database.games

    // ------------------------------------------------------------ predictions

    @Test
    fun predictionsAreSeededInNonOverlappingBands() = runTest {
        val predictions = games.observePredictions().first()
        assertEquals(PredictionSeed.bands.map { it.name }, predictions.map { it.name })
        val ranges = predictions.sortedBy { it.minPoints }
        assertEquals(0, ranges.first().minPoints)
        assertEquals(20, ranges.last().maxPoints)
        ranges.zipWithNext().forEach { (lower, upper) -> assertEquals(lower.maxPoints + 1, upper.minPoints) }
    }

    // ------------------------------------------------------------ roster

    @Test
    fun playerTeamsAreReplacedOnSave() = runTest {
        val a = roster.saveTeam(TeamDraft(name = "A"))
        val b = roster.saveTeam(TeamDraft(name = "B"))
        val id = roster.savePlayer(PlayerDraft(name = " Alex ", nickname = "  ", teamIds = setOf(a, b)))
        roster.savePlayer(PlayerDraft(id = id, name = "Alex", teamIds = setOf(b)))
        val player = roster.getPlayer(id)!!
        assertEquals("Alex", player.player.name)
        assertNull(player.player.nickname)
        assertEquals(listOf("B"), player.teams.map { it.name })
    }

    @Test
    fun teamNamesAreUniqueIgnoringCase() = runTest {
        val id = roster.saveTeam(TeamDraft(name = "Alpha"))
        assertTrue(roster.isTeamNameTaken("alpha", excludeId = 0))
        assertFalse(roster.isTeamNameTaken("ALPHA", excludeId = id))
    }

    @Test
    fun teamUsedByATournamentCannotBeDeleted() = runTest {
        val seed = database.seedBasics()
        val error = assertThrows(TeamInUseException::class.java) {
            kotlinx.coroutines.runBlocking { roster.deleteTeam(seed.teamId) }
        }
        assertEquals(listOf("GT"), error.tournamentNames)
        assertNotNull(roster.getTeam(seed.teamId))
    }

    @Test
    fun unusedTeamCanBeDeletedAndPlayersStay() = runTest {
        val team = roster.saveTeam(TeamDraft(name = "Spare"))
        val player = roster.savePlayer(PlayerDraft(name = "Casey", teamIds = setOf(team)))
        roster.deleteTeam(team)
        assertNull(roster.getTeam(team))
        assertTrue(roster.getPlayer(player)!!.teams.isEmpty())
    }

    @Test
    fun deletingAPlayerDeletesTheirGames() = runTest {
        val seed = database.seedBasics()
        database.addGame(seed, playerId = seed.blair)
        roster.deletePlayer(seed.blair)
        assertTrue(games.observeGames().first().isEmpty())
    }

    // ------------------------------------------------------------ tournaments

    @Test
    fun tournamentIsSavedWithRoundsInOneTransaction() = runTest {
        val seed = database.seedBasics()
        val tournament = tournaments.getTournament(seed.tournamentId)!!
        assertEquals("GT", tournament.name)
        assertEquals("Alpha", tournament.team.name)
        assertEquals(listOf(1, 2, 3), tournament.rounds.map { it.number })
    }

    @Test
    fun editingRoundsRenumbersKeepsIdsAndDeletesRemovedRoundsWithTheirGames() = runTest {
        val seed = database.seedBasics()
        database.addGame(seed, roundIndex = 0)
        database.addGame(seed, roundIndex = 2)
        val t = tournaments.getTournament(seed.tournamentId)!!
        // Remove round 1, move round 3 first, then add a new round.
        tournaments.saveTournament(
            TournamentDraft(
                id = t.id,
                name = "GT Renamed",
                date = t.date,
                teamId = seed.teamId,
                rounds = listOf(
                    RoundDraft(id = t.rounds[2].id, localKey = 3, deploymentKey = "DawnOfWar"),
                    RoundDraft(id = t.rounds[1].id, localKey = 2),
                    RoundDraft(localKey = 99),
                ),
            ),
        )
        val updated = tournaments.getTournament(t.id)!!
        assertEquals("GT Renamed", updated.name)
        assertEquals(listOf(1, 2, 3), updated.rounds.map { it.number })
        assertEquals(t.rounds[2].id, updated.rounds[0].id)
        assertEquals("DawnOfWar", updated.rounds[0].deploymentKey)
        assertEquals(t.rounds[1].id, updated.rounds[1].id)
        val remaining = games.observeGames().first()
        assertEquals(listOf(t.rounds[2].id), remaining.map { it.round.id })
    }

    @Test
    fun deletingATournamentDeletesRoundsAndGames() = runTest {
        val seed = database.seedBasics()
        database.addGame(seed)
        tournaments.deleteTournament(seed.tournamentId)
        assertNull(tournaments.getTournament(seed.tournamentId))
        assertTrue(games.observeGames().first().isEmpty())
    }

    // ------------------------------------------------------------ games

    @Test
    fun creatingAGameStartsItsPredictionTimeline() = runTest {
        val seed = database.seedBasics()
        val id = database.addGame(seed, prediction = "Advantage")
        val game = games.observeGame(id).first()!!
        assertEquals("Advantage", game.initialPrediction?.name)
        assertEquals("Advantage", game.currentPrediction?.name)
        assertEquals("Alpha", game.team.name)
        assertEquals(listOf("Advantage"), games.observePredictionChanges(id).first().map { it.prediction.name })
    }

    @Test
    fun gameWithoutPredictionHasEmptyTimeline() = runTest {
        val seed = database.seedBasics()
        val id = database.addGame(seed, prediction = null)
        assertNull(games.observeGame(id).first()!!.currentPrediction)
        assertTrue(games.observePredictionChanges(id).first().isEmpty())
    }

    @Test
    fun changingPredictionRecordsEachChangeOnce() = runTest {
        val seed = database.seedBasics()
        val id = database.addGame(seed, prediction = "Close Game")
        database.clock.advanceMinutes(30)
        games.updatePrediction(id, seed.predictions.getValue("Disadvantage"))
        games.updatePrediction(id, seed.predictions.getValue("Disadvantage")) // unchanged: ignored
        database.clock.advanceMinutes(30)
        games.updatePrediction(id, seed.predictions.getValue("Guaranteed"))

        val game = games.observeGame(id).first()!!
        assertEquals("Close Game", game.initialPrediction?.name)
        assertEquals("Guaranteed", game.currentPrediction?.name)
        val timeline = games.observePredictionChanges(id).first()
        assertEquals(listOf("Close Game", "Disadvantage", "Guaranteed"), timeline.map { it.prediction.name })
        assertEquals(timeline.sortedBy { it.changedAt }, timeline)
    }

    @Test
    fun detachmentsAndDispositionsAreStoredForBothSides() = runTest {
        val seed = database.seedBasics()
        val game = games.observeGame(database.addGame(seed)).first()!!
        assertEquals(listOf("Awakened Dynasty", "Hypercrypt Legion"), game.playerDetachments)
        assertEquals(Disposition.PURGE_THE_FOE, game.playerDisposition)
        assertEquals(listOf("Waaagh! Tribe"), game.opponentDetachments)
        assertEquals(Disposition.RECONNAISSANCE, game.opponentDisposition)
    }

    @Test
    fun detachmentListsAreTrimmedAndDeduplicated() = runTest {
        val seed = database.seedBasics()
        val id = games.saveGame(
            GameDraft(
                roundId = seed.roundIds[0],
                playerId = seed.alex,
                playerFactionKey = "Necrons",
                playerDetachments = listOf(" Awakened Dynasty ", "awakened dynasty", "", "Canoptek Court"),
                opponentFactionKey = "Orks",
            ),
        )
        val game = games.observeGame(id).first()!!
        assertEquals(listOf("Awakened Dynasty", "Canoptek Court"), game.playerDetachments)
        assertTrue(game.opponentDetachments.isEmpty())
        assertNull(game.opponentDisposition)
    }

    /** Regression for review §3.2: editing a game used to wipe player 2 and both detachments. */
    @Test
    fun editingGameDetailsKeepsOutcomeAndLivePrediction() = runTest {
        val seed = database.seedBasics()
        val id = database.addGame(seed, prediction = "Close Game")
        games.updatePrediction(id, seed.predictions.getValue("Advantage"))
        games.recordOutcome(id, playerScore = 80, opponentScore = 60)

        games.saveGame(
            GameDraft(
                id = id,
                roundId = seed.roundIds[1],
                playerId = seed.alex,
                playerFactionKey = "Necrons",
                playerDetachments = listOf("Hypercrypt Legion"),
                playerDisposition = Disposition.DISRUPTION,
                opponentName = "Riley",
                opponentFactionKey = "Orks",
                opponentDetachments = listOf("Waaagh! Tribe", "Bully Boyz"),
                opponentDisposition = Disposition.PRIORITY_ASSETS,
                initialPredictionId = seed.predictions.getValue("Close Game"),
            ),
        )
        val game = games.observeGame(id).first()!!
        assertEquals(listOf("Hypercrypt Legion"), game.playerDetachments)
        assertEquals(Disposition.DISRUPTION, game.playerDisposition)
        assertEquals(listOf("Waaagh! Tribe", "Bully Boyz"), game.opponentDetachments)
        assertEquals(Disposition.PRIORITY_ASSETS, game.opponentDisposition)
        assertEquals("Riley", game.opponentName)
        assertEquals(2, game.round.number)
        assertEquals("Advantage", game.currentPrediction?.name)
        assertEquals(80, game.outcome?.playerScore)
        assertEquals(13, game.outcome?.playerTeamPoints)
    }

    @Test
    fun recordingAndClearingAnOutcome() = runTest {
        val seed = database.seedBasics()
        val id = database.addGame(seed)
        games.observeGame(id).test {
            assertNull(awaitItem()!!.outcome)
            games.recordOutcome(id, 45, 70)
            // Room may re-emit an unchanged row on invalidation, so wait for the change itself.
            var item = awaitItem()
            while (item?.outcome == null) item = awaitItem()
            val recorded = item.outcome!!
            assertEquals(6 to 14, recorded.playerTeamPoints to recorded.opponentTeamPoints)
            games.clearOutcome(id)
            while (item?.outcome != null) item = awaitItem()
            assertNull(item!!.outcome)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun gamesInRoundAreFilteredInSql() = runTest {
        val seed = database.seedBasics()
        database.addGame(seed, roundIndex = 0)
        database.addGame(seed, roundIndex = 0, playerId = seed.blair)
        database.addGame(seed, roundIndex = 1)
        assertEquals(2, games.observeGamesInRound(seed.roundIds[0]).first().size)
        assertEquals(1, games.observeGamesInRound(seed.roundIds[1]).first().size)
        assertEquals(1, tournaments.countGamesInRound(seed.roundIds[1]))
    }

    @Test
    fun deletingAGameDeletesItsTimeline() = runTest {
        val seed = database.seedBasics()
        val id = database.addGame(seed)
        games.deleteGame(id)
        assertNull(games.observeGame(id).first())
        assertTrue(games.observeAllPredictionChanges().first().isEmpty())
    }
}
