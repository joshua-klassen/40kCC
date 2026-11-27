package io.github.joshuaklassen.fortykcc.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.joshuaklassen.fortykcc.R
import kotlinx.serialization.Serializable

// Top-level destinations
@Serializable data object LiveRoute
@Serializable data object GamesRoute
@Serializable data object EventsRoute
@Serializable data object RosterRoute
@Serializable data object ReferenceRoute

// Secondary destinations
@Serializable data object HistoryRoute
@Serializable data object SettingsRoute

// Edit forms (dialog destinations). An id of 0 means "create new".
@Serializable data class PlayerEditRoute(val playerId: Long = 0)
@Serializable data class TeamEditRoute(val teamId: Long = 0)
@Serializable data class TournamentEditRoute(val tournamentId: Long = 0)
@Serializable data class GameEditRoute(val gameId: Long = 0, val tournamentId: Long = 0, val roundId: Long = 0)
@Serializable data class OutcomeEditRoute(val gameId: Long)

enum class TopLevelDestination(
    val route: Any,
    @param:StringRes val label: Int,
    @param:DrawableRes val iconRes: Int,
) {
    LIVE(LiveRoute, R.string.nav_live, R.drawable.icon_live_round),
    GAMES(GamesRoute, R.string.nav_games, R.drawable.icon_games),
    EVENTS(EventsRoute, R.string.nav_events, R.drawable.icon_tournaments),
    ROSTER(RosterRoute, R.string.nav_roster, R.drawable.icon_players),
    REFERENCE(ReferenceRoute, R.string.nav_reference, R.drawable.icon_factions),
}
