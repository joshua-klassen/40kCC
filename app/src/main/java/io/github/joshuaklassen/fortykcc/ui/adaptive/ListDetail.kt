package io.github.joshuaklassen.fortykcc.ui.adaptive

import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.SupportingPaneScaffold
import androidx.compose.material3.adaptive.layout.SupportingPaneScaffoldRole
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberSupportingPaneScaffoldNavigator
import androidx.compose.material3.adaptive.navigation.ThreePaneScaffoldNavigator
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Selection and pane state for a list–detail screen. All material3-adaptive usage lives in this
 * file so API changes in that library only touch one place.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Stable
class ListDetailState internal constructor(
    internal val navigator: ThreePaneScaffoldNavigator<Long>,
    private val scope: CoroutineScope,
) {
    val selectedId: Long? get() = navigator.currentDestination?.contentKey

    /** True when list and detail are both visible (medium and expanded windows). */
    val isTwoPane: Boolean
        get() = navigator.scaffoldValue[ListDetailPaneScaffoldRole.List] == PaneAdaptedValue.Expanded &&
            navigator.scaffoldValue[ListDetailPaneScaffoldRole.Detail] == PaneAdaptedValue.Expanded

    fun select(id: Long) {
        scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, id) }
    }

    /** Leaves the detail pane, e.g. after the selected item was deleted. */
    fun clear() {
        scope.launch {
            if (navigator.canNavigateBack()) navigator.navigateBack() else navigator.navigateTo(ListDetailPaneScaffoldRole.List)
        }
    }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun rememberListDetailState(): ListDetailState {
    val navigator = rememberListDetailPaneScaffoldNavigator<Long>()
    val scope = rememberCoroutineScope()
    return remember(navigator, scope) { ListDetailState(navigator, scope) }
}

/**
 * List and detail side by side on wide windows; one at a time on compact windows, where system
 * back (including predictive back) returns from detail to list.
 */
/**
 * Main content with a supporting pane beside it on expanded windows. On narrower windows the
 * supporting pane is hidden and [mainPane] is told to show that content inline instead.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun AdaptiveSupportingPane(
    mainPane: @Composable (showSupportingInline: Boolean) -> Unit,
    supportingPane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val navigator = rememberSupportingPaneScaffoldNavigator()
    val supportingHidden = navigator.scaffoldValue[SupportingPaneScaffoldRole.Supporting] == PaneAdaptedValue.Hidden
    SupportingPaneScaffold(
        directive = navigator.scaffoldDirective,
        value = navigator.scaffoldValue,
        mainPane = { AnimatedPane { mainPane(supportingHidden) } },
        supportingPane = { AnimatedPane { supportingPane() } },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun AdaptiveListDetail(
    state: ListDetailState,
    listPane: @Composable () -> Unit,
    detailPane: @Composable (selectedId: Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigableListDetailPaneScaffold(
        navigator = state.navigator,
        listPane = { AnimatedPane { listPane() } },
        detailPane = { AnimatedPane { detailPane(state.selectedId) } },
        modifier = modifier,
    )
}
