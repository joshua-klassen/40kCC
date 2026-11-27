package io.github.joshuaklassen.fortykcc.ui.feature.reference

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceDataRepository
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceItem
import io.github.joshuaklassen.fortykcc.data.reference.ReferenceKind
import io.github.joshuaklassen.fortykcc.ui.adaptive.AdaptiveListDetail
import io.github.joshuaklassen.fortykcc.ui.adaptive.ListDetailState
import io.github.joshuaklassen.fortykcc.ui.adaptive.rememberListDetailState
import io.github.joshuaklassen.fortykcc.ui.components.AppIcon
import io.github.joshuaklassen.fortykcc.ui.components.EmptyState
import io.github.joshuaklassen.fortykcc.ui.components.FactionIcon
import io.github.joshuaklassen.fortykcc.ui.components.PaneScaffold
import io.github.joshuaklassen.fortykcc.ui.components.SectionHeader
import io.github.joshuaklassen.fortykcc.ui.components.SelectableListItem
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class ReferenceUiState(
    val kind: ReferenceKind = ReferenceKind.FACTION,
    val query: String = "",
    val items: List<ReferenceItem> = emptyList(),
    val allItems: List<ReferenceItem> = emptyList(),
) {
    /** Items are keyed by position in [allItems] so the list–detail navigator can use a Long key. */
    fun idOf(item: ReferenceItem): Long = allItems.indexOf(item).toLong()
    fun itemFor(id: Long?): ReferenceItem? = id?.toInt()?.let { allItems.getOrNull(it) }
}

@HiltViewModel
class ReferenceViewModel @Inject constructor(
    private val repository: ReferenceDataRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val kind = savedState.getStateFlow(KEY_KIND, ReferenceKind.FACTION)
    private val query = savedState.getStateFlow(KEY_QUERY, "")

    val state: StateFlow<ReferenceUiState> = combine(kind, query) { kind, query ->
        val all = repository.items(kind)
        ReferenceUiState(
            kind = kind,
            query = query,
            allItems = all,
            items = if (query.isBlank()) all else all.filter {
                it.name.contains(query, ignoreCase = true) || (it.group?.contains(query, ignoreCase = true) ?: false)
            },
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReferenceUiState())

    fun selectKind(kind: ReferenceKind) {
        savedState[KEY_KIND] = kind
        savedState[KEY_QUERY] = ""
    }

    fun setQuery(query: String) {
        savedState[KEY_QUERY] = query
    }

    private companion object {
        const val KEY_KIND = "kind"
        const val KEY_QUERY = "query"
    }
}

@DrawableRes
fun ReferenceKind.iconRes(): Int = when (this) {
    ReferenceKind.FACTION -> R.drawable.icon_factions
    ReferenceKind.PRIMARY_MISSION -> R.drawable.icon_primary_missions
    ReferenceKind.DEPLOYMENT -> R.drawable.icon_deployments
}

@StringRes
fun ReferenceKind.titleRes(): Int = when (this) {
    ReferenceKind.FACTION -> R.string.reference_factions
    ReferenceKind.PRIMARY_MISSION -> R.string.reference_primary_missions
    ReferenceKind.DEPLOYMENT -> R.string.reference_deployments
}

@Composable
fun ReferenceScreen(viewModel: ReferenceViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listDetail = rememberListDetailState()
    ReferenceContent(
        state = state,
        listDetail = listDetail,
        onKindSelected = { kind ->
            viewModel.selectKind(kind)
            listDetail.clear()
        },
        onQueryChange = viewModel::setQuery,
    )
}

@Composable
fun ReferenceContent(
    state: ReferenceUiState,
    listDetail: ListDetailState,
    onKindSelected: (ReferenceKind) -> Unit,
    onQueryChange: (String) -> Unit,
) {
    AdaptiveListDetail(
        state = listDetail,
        listPane = {
            PaneScaffold(title = stringResource(R.string.nav_reference)) { padding ->
                Column(Modifier.padding(padding)) {
                    PrimaryScrollableTabRow(selectedTabIndex = state.kind.ordinal, edgePadding = FortyKccTheme.spacing.md) {
                        ReferenceKind.entries.forEach { kind ->
                            Tab(
                                selected = kind == state.kind,
                                onClick = { onKindSelected(kind) },
                                text = { Text(stringResource(kind.titleRes())) },
                                icon = { AppIcon(kind.iconRes(), contentDescription = null) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }) {
                                    Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.action_clear))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = FortyKccTheme.spacing.md, vertical = FortyKccTheme.spacing.sm),
                    )
                    if (state.items.isEmpty()) {
                        Text(
                            stringResource(R.string.no_results),
                            modifier = Modifier.padding(FortyKccTheme.spacing.lg),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(state.items, key = { "${it.kind}:${it.key}" }) { item ->
                            val id = state.idOf(item)
                            SelectableListItem(
                                headline = item.name,
                                supporting = item.group,
                                selected = listDetail.isTwoPane && listDetail.selectedId == id,
                                onClick = { listDetail.select(id) },
                                leading = item.iconRes?.let {
                                    { FactionIcon(it, contentDescription = stringResource(R.string.faction_icon_description, item.name)) }
                                },
                            )
                        }
                    }
                }
            }
        },
        detailPane = { id ->
            val item = state.itemFor(id)
            PaneScaffold(
                title = item?.name ?: stringResource(state.kind.titleRes()),
                onBack = if (listDetail.isTwoPane) null else ({ listDetail.clear() }),
            ) { padding ->
                if (item == null) {
                    EmptyState(
                        icon = painterResource(state.kind.iconRes()),
                        title = stringResource(state.kind.titleRes()),
                        message = stringResource(R.string.select_item_hint),
                        modifier = Modifier.padding(padding),
                    )
                } else {
                    ReferenceDetail(item, Modifier.padding(padding))
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReferenceDetail(item: ReferenceItem, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(FortyKccTheme.spacing.md)
            .widthIn(max = 840.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            item.iconRes?.let {
                FactionIcon(it, contentDescription = null, modifier = Modifier.size(64.dp))
            }
            Column(Modifier.padding(start = if (item.iconRes != null) FortyKccTheme.spacing.md else 0.dp)) {
                Text(item.name, style = MaterialTheme.typography.headlineSmall)
                item.group?.let {
                    Text(
                        stringResource(R.string.reference_super_faction) + ": " + it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item.imageRes?.let {
            Image(
                painter = painterResource(it),
                contentDescription = stringResource(R.string.reference_map_description, item.name),
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = FortyKccTheme.spacing.md),
            )
        }
        if (item.detachments.isNotEmpty()) {
            SectionHeader(stringResource(R.string.reference_detachments))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.sm)) {
                item.detachments.forEach { detachment ->
                    // Informational labels, not buttons, so they are not announced as clickable.
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.padding(vertical = FortyKccTheme.spacing.xs),
                    ) {
                        Text(
                            detachment,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = FortyKccTheme.spacing.md, vertical = FortyKccTheme.spacing.sm),
                        )
                    }
                }
            }
        }
        item.details.forEach { detail ->
            SectionHeader(detail.label)
            Text(detail.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
