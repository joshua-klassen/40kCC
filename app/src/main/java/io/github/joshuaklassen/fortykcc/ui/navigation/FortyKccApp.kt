package io.github.joshuaklassen.fortykcc.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.dialog
import androidx.navigation.compose.rememberNavController
import io.github.joshuaklassen.fortykcc.ui.UserMessageBus
import io.github.joshuaklassen.fortykcc.ui.components.AppIcon
import io.github.joshuaklassen.fortykcc.ui.feature.events.EventsScreen
import io.github.joshuaklassen.fortykcc.ui.feature.events.TournamentEditScreen
import io.github.joshuaklassen.fortykcc.ui.feature.games.GameEditScreen
import io.github.joshuaklassen.fortykcc.ui.feature.games.GamesScreen
import io.github.joshuaklassen.fortykcc.ui.feature.games.OutcomeEditScreen
import io.github.joshuaklassen.fortykcc.ui.feature.history.HistoryScreen
import io.github.joshuaklassen.fortykcc.ui.feature.liveround.LiveRoundScreen
import io.github.joshuaklassen.fortykcc.ui.feature.reference.ReferenceScreen
import io.github.joshuaklassen.fortykcc.ui.feature.roster.PlayerEditScreen
import io.github.joshuaklassen.fortykcc.ui.feature.roster.RosterScreen
import io.github.joshuaklassen.fortykcc.ui.feature.roster.TeamEditScreen
import io.github.joshuaklassen.fortykcc.ui.feature.settings.SettingsScreen

/** Navigation actions handed to screens so they never touch the NavController directly. */
class AppActions(private val navController: NavController) {
    fun back() {
        navController.popBackStack()
    }

    fun openTopLevel(destination: TopLevelDestination) = navController.navigateTopLevel(destination)
    fun editPlayer(id: Long = 0) = navController.navigate(PlayerEditRoute(id))
    fun editTeam(id: Long = 0) = navController.navigate(TeamEditRoute(id))
    fun editTournament(id: Long = 0) = navController.navigate(TournamentEditRoute(id))
    fun editGame(gameId: Long = 0, tournamentId: Long = 0, roundId: Long = 0) =
        navController.navigate(GameEditRoute(gameId, tournamentId, roundId))

    fun editOutcome(gameId: Long) = navController.navigate(OutcomeEditRoute(gameId))
    fun openHistory() = navController.navigate(HistoryRoute) { launchSingleTop = true }
    fun openSettings() = navController.navigate(SettingsRoute) { launchSingleTop = true }
}

fun NavController.navigateTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private val formDialogProperties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)

@Composable
fun FortyKccApp(
    messageBus: UserMessageBus,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val actions = remember(navController) { AppActions(navController) }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(messageBus, resources) {
        messageBus.messages.collect { message ->
            snackbarHostState.showSnackbar(resources.getString(message.textRes, *message.args.toTypedArray()))
        }
    }

    NavigationSuiteScaffold(
        modifier = modifier,
        navigationSuiteItems = {
            TopLevelDestination.entries.forEach { destination ->
                val selected = currentDestination?.hierarchy?.any { it.hasRoute(destination.route::class) } == true
                item(
                    selected = selected,
                    onClick = { actions.openTopLevel(destination) },
                    icon = { AppIcon(destination.iconRes, contentDescription = null) },
                    label = { Text(stringResource(destination.label)) },
                )
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            NavHost(navController = navController, startDestination = LiveRoute) {
                composable<LiveRoute> { LiveRoundScreen(actions) }
                composable<GamesRoute> { GamesScreen(actions) }
                composable<EventsRoute> { EventsScreen(actions) }
                composable<RosterRoute> { RosterScreen(actions) }
                composable<ReferenceRoute> { ReferenceScreen() }
                composable<HistoryRoute> { HistoryScreen(actions) }
                composable<SettingsRoute> { SettingsScreen(actions) }

                dialog<PlayerEditRoute>(dialogProperties = formDialogProperties) { PlayerEditScreen(actions) }
                dialog<TeamEditRoute>(dialogProperties = formDialogProperties) { TeamEditScreen(actions) }
                dialog<TournamentEditRoute>(dialogProperties = formDialogProperties) { TournamentEditScreen(actions) }
                dialog<GameEditRoute>(dialogProperties = formDialogProperties) { GameEditScreen(actions) }
                dialog<OutcomeEditRoute>(dialogProperties = formDialogProperties) { OutcomeEditScreen(actions) }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding(),
            )
        }
    }
}
