package io.github.joshuaklassen.fortykcc.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.joshuaklassen.fortykcc.data.db.AppDatabase
import io.github.joshuaklassen.fortykcc.data.db.PredictionSeed
import io.github.joshuaklassen.fortykcc.data.repository.RoomGameRepository
import io.github.joshuaklassen.fortykcc.data.repository.RoomRosterRepository
import io.github.joshuaklassen.fortykcc.data.repository.RoomTournamentRepository
import io.github.joshuaklassen.fortykcc.domain.logic.GameDraft
import io.github.joshuaklassen.fortykcc.domain.logic.PlayerDraft
import io.github.joshuaklassen.fortykcc.domain.logic.RoundDraft
import io.github.joshuaklassen.fortykcc.domain.logic.TeamDraft
import io.github.joshuaklassen.fortykcc.domain.logic.TournamentDraft
import io.github.joshuaklassen.fortykcc.domain.model.Disposition
import kotlinx.coroutines.flow.first
import org.junit.rules.ExternalResource
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** A fresh in-memory database (with the seeded predictions) and real repositories per test. */
class DatabaseRule : ExternalResource() {
    lateinit var db: AppDatabase
    lateinit var roster: RoomRosterRepository
    lateinit var tournaments: RoomTournamentRepository
    lateinit var games: RoomGameRepository
    val clock = MutableClock(Instant.parse("2026-01-17T09:00:00Z"))

    override fun before() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .addCallback(PredictionSeed.callback)
            .allowMainThreadQueries()
            .build()
        roster = RoomRosterRepository(db.rosterDao())
        tournaments = RoomTournamentRepository(db.tournamentDao())
        games = RoomGameRepository(db.gameDao(), db.predictionDao(), clock)
    }

    override fun after() {
        db.close()
    }

    /** Team "Alpha" with players Alex and Blair, a 3-round tournament, and its ids. */
    suspend fun seedBasics(): Seed {
        val teamId = roster.saveTeam(TeamDraft(name = "Alpha"))
        val alex = roster.savePlayer(PlayerDraft(name = "Alex", preferredFactionKey = "Necrons", teamIds = setOf(teamId)))
        val blair = roster.savePlayer(PlayerDraft(name = "Blair", teamIds = setOf(teamId)))
        val tournamentId = tournaments.saveTournament(
            TournamentDraft(
                name = "GT",
                date = LocalDate.of(2026, 1, 17),
                teamId = teamId,
                rounds = (1..3).map { RoundDraft(localKey = it.toLong(), primaryMissionKey = "TakeAndHold") },
            ),
        )
        val rounds = tournaments.getTournament(tournamentId)!!.rounds
        val predictions = games.observePredictions().first()
        return Seed(teamId, alex, blair, tournamentId, rounds.map { it.id }, predictions.associate { it.name to it.id })
    }

    suspend fun addGame(seed: Seed, roundIndex: Int = 0, playerId: Long = seed.alex, prediction: String? = "Close Game") =
        games.saveGame(
            GameDraft(
                roundId = seed.roundIds[roundIndex],
                playerId = playerId,
                playerFactionKey = "Necrons",
                playerDetachments = listOf("Awakened Dynasty", "Hypercrypt Legion"),
                playerDisposition = Disposition.PURGE_THE_FOE,
                opponentName = "Riley",
                opponentFactionKey = "Orks",
                opponentDetachments = listOf("Waaagh! Tribe"),
                opponentDisposition = Disposition.RECONNAISSANCE,
                initialPredictionId = prediction?.let { seed.predictions.getValue(it) },
            ),
        )

    data class Seed(
        val teamId: Long,
        val alex: Long,
        val blair: Long,
        val tournamentId: Long,
        val roundIds: List<Long>,
        val predictions: Map<String, Long>,
    )
}

class MutableClock(var now: Instant) : Clock() {
    override fun getZone() = ZoneOffset.UTC
    override fun withZone(zone: java.time.ZoneId?) = this
    override fun instant(): Instant = now
    fun advanceMinutes(minutes: Long) {
        now = now.plusSeconds(minutes * 60)
    }
}
