package io.github.joshuaklassen.fortykcc.data.repository

import io.github.joshuaklassen.fortykcc.data.db.entity.GameWithDetails
import io.github.joshuaklassen.fortykcc.data.db.entity.PlayerEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.PredictionChangeWithPrediction
import io.github.joshuaklassen.fortykcc.data.db.entity.PredictionEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.RoundEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.TeamEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.TournamentWithTeamAndRounds
import io.github.joshuaklassen.fortykcc.domain.model.Disposition
import io.github.joshuaklassen.fortykcc.domain.model.Game
import io.github.joshuaklassen.fortykcc.domain.model.Outcome
import io.github.joshuaklassen.fortykcc.domain.model.Player
import io.github.joshuaklassen.fortykcc.domain.model.Prediction
import io.github.joshuaklassen.fortykcc.domain.model.PredictionChange
import io.github.joshuaklassen.fortykcc.domain.model.Round
import io.github.joshuaklassen.fortykcc.domain.model.Team
import io.github.joshuaklassen.fortykcc.domain.model.Tournament
import io.github.joshuaklassen.fortykcc.data.db.entity.PlayerWithTeams as PlayerWithTeamsEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.TeamWithPlayers as TeamWithPlayersEntity
import io.github.joshuaklassen.fortykcc.domain.model.PlayerWithTeams as PlayerWithTeamsModel
import io.github.joshuaklassen.fortykcc.domain.model.TeamWithPlayers as TeamWithPlayersModel

internal fun TeamEntity.toModel() = Team(id = id, name = name)

internal fun PlayerEntity.toModel() = Player(
    id = id,
    name = name,
    nickname = nickname,
    preferredFactionKey = preferredFactionKey,
)

internal fun PlayerWithTeamsEntity.toModel() = PlayerWithTeamsModel(
    player = player.toModel(),
    teams = teams.map { it.toModel() }.sortedBy { it.name.lowercase() },
)

internal fun TeamWithPlayersEntity.toModel() = TeamWithPlayersModel(
    team = team.toModel(),
    players = players.map { it.toModel() }.sortedBy { it.name.lowercase() },
)

internal fun RoundEntity.toModel() = Round(
    id = id,
    tournamentId = tournamentId,
    number = number,
    primaryMissionKey = primaryMissionKey,
    deploymentKey = deploymentKey,
)

internal fun TournamentWithTeamAndRounds.toModel() = Tournament(
    id = tournament.id,
    name = tournament.name,
    date = tournament.date,
    team = team.toModel(),
    rounds = rounds.map { it.toModel() }.sortedBy { it.number },
)

internal fun PredictionEntity.toModel() = Prediction(
    id = id,
    name = name,
    color = color,
    minPoints = minPoints,
    maxPoints = maxPoints,
)

internal fun GameWithDetails.toModel(): Game {
    val outcome = if (
        game.playerScore != null && game.opponentScore != null &&
        game.playerTeamPoints != null && game.opponentTeamPoints != null
    ) {
        Outcome(game.playerScore, game.opponentScore, game.playerTeamPoints, game.opponentTeamPoints)
    } else {
        null
    }
    return Game(
        id = game.id,
        player = player.toModel(),
        playerFactionKey = game.playerFactionKey,
        playerDetachments = game.playerDetachments,
        playerDisposition = Disposition.fromKey(game.playerDisposition),
        opponentName = game.opponentName,
        opponentFactionKey = game.opponentFactionKey,
        opponentDetachments = game.opponentDetachments,
        opponentDisposition = Disposition.fromKey(game.opponentDisposition),
        round = round.round.toModel(),
        tournamentId = round.tournament.tournament.id,
        tournamentName = round.tournament.tournament.name,
        tournamentDate = round.tournament.tournament.date,
        team = round.tournament.team.toModel(),
        initialPrediction = initialPrediction?.toModel(),
        currentPrediction = currentPrediction?.toModel(),
        outcome = outcome,
    )
}

internal fun PredictionChangeWithPrediction.toModel() = PredictionChange(
    id = change.id,
    gameId = change.gameId,
    prediction = prediction.toModel(),
    changedAt = change.changedAt,
)
