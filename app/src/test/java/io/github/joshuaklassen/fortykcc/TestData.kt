package io.github.joshuaklassen.fortykcc

import io.github.joshuaklassen.fortykcc.domain.model.Disposition
import io.github.joshuaklassen.fortykcc.domain.model.Game
import io.github.joshuaklassen.fortykcc.domain.model.Outcome
import io.github.joshuaklassen.fortykcc.domain.model.Player
import io.github.joshuaklassen.fortykcc.domain.model.PlayerWithTeams
import io.github.joshuaklassen.fortykcc.domain.model.Prediction
import io.github.joshuaklassen.fortykcc.domain.model.Round
import io.github.joshuaklassen.fortykcc.domain.model.Team
import io.github.joshuaklassen.fortykcc.domain.model.TeamWithPlayers
import io.github.joshuaklassen.fortykcc.domain.model.Tournament
import java.time.LocalDate

/** Small builders for domain objects used across unit, UI and screenshot tests. */
object TestData {
    val guaranteed = Prediction(1, "Guaranteed", 0xFF1E88E5.toInt(), 16, 20)
    val advantage = Prediction(2, "Advantage", 0xFF43A047.toInt(), 12, 15)
    val close = Prediction(3, "Close Game", 0xFFFDD835.toInt(), 9, 11)
    val disadvantage = Prediction(4, "Disadvantage", 0xFFFB8C00.toInt(), 5, 8)
    val volatile = Prediction(5, "Volatile/Unsure", 0xFFE53935.toInt(), 0, 4)
    val predictions = listOf(guaranteed, advantage, close, disadvantage, volatile)

    val team = Team(1, "Rusty Bolters")
    val players = listOf(
        Player(1, "Alex", "Ace", "Necrons"),
        Player(2, "Blair", null, "Orks"),
        Player(3, "Casey", null, "AdeptaSororitas"),
        Player(4, "Devon", "Dev", "TauEmpire"),
        Player(5, "Emery", null, "DeathGuard"),
    )
    val playersWithTeams = players.map { PlayerWithTeams(it, listOf(team)) }
    val teams = listOf(TeamWithPlayers(team, players), TeamWithPlayers(Team(2, "Second String"), emptyList()))

    val round1 = Round(11, 100, 1, "TakeAndHold", "SearchAndDestroy")
    val round2 = Round(12, 100, 2, "ScorchedEarth", "DawnOfWar")
    val tournament = Tournament(100, "Winter Throne GT", LocalDate.of(2026, 1, 17), team, listOf(round1, round2))
    val tournaments = listOf(tournament, Tournament(101, "Spring Open", LocalDate.of(2026, 4, 4), team, listOf(Round(13, 101, 1, null, null))))

    fun game(
        id: Long,
        player: Player = players[((id - 1) % players.size).toInt()],
        prediction: Prediction? = close,
        outcome: Outcome? = null,
        round: Round = round1,
        opponentFaction: String = "Tyranids",
    ) = Game(
        id = id,
        player = player,
        playerFactionKey = player.preferredFactionKey ?: "Necrons",
        playerDetachments = listOf("Awakened Dynasty"),
        playerDisposition = Disposition.TAKE_AND_HOLD,
        opponentName = "Opponent $id",
        opponentFactionKey = opponentFaction,
        opponentDetachments = emptyList(),
        opponentDisposition = null,
        round = round,
        tournamentId = tournament.id,
        tournamentName = tournament.name,
        tournamentDate = tournament.date,
        team = team,
        initialPrediction = prediction,
        currentPrediction = prediction,
        outcome = outcome,
    )

    /** An outcome whose victory points really produce [playerTeamPoints] under WTC scoring. */
    fun outcome(playerTeamPoints: Int): Outcome {
        val swing = playerTeamPoints - 10
        val margin = if (swing == 0) 0 else kotlin.math.abs(swing) * 5 + 1
        val player = if (swing >= 0) 50 + margin else 50
        val opponent = if (swing >= 0) 50 else 50 + margin
        return io.github.joshuaklassen.fortykcc.domain.logic.WtcScoring.outcome(player, opponent).also {
            check(it.playerTeamPoints == playerTeamPoints)
        }
    }

    /** A realistic round: two finished games and three still being played. */
    val liveGames = listOf(
        game(1, prediction = advantage, outcome = outcome(14)),
        game(2, prediction = close, outcome = outcome(9)),
        game(3, prediction = guaranteed),
        game(4, prediction = disadvantage),
        game(5, prediction = volatile),
    )
}
