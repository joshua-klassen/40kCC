package io.github.joshuaklassen.fortykcc.ui.feature.settings

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.joshuaklassen.fortykcc.BuildConfig
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.data.prefs.UserPreferences
import io.github.joshuaklassen.fortykcc.data.prefs.UserPreferencesRepository
import io.github.joshuaklassen.fortykcc.ui.components.PaneScaffold
import io.github.joshuaklassen.fortykcc.ui.navigation.AppActions
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: UserPreferencesRepository,
) : ViewModel() {
    val state: StateFlow<UserPreferences> =
        preferences.preferences.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferences.setDynamicColor(enabled) }
    }
}

@Composable
fun SettingsScreen(actions: AppActions, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    PaneScaffold(title = stringResource(R.string.settings_title), onBack = actions::back) { padding ->
        Column(
            Modifier
                .padding(padding)
                .widthIn(max = 720.dp),
        ) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_dynamic_color)) },
                supportingContent = {
                    Text(
                        stringResource(
                            if (supported) R.string.settings_dynamic_color_text else R.string.settings_dynamic_color_unavailable,
                        ),
                    )
                },
                trailingContent = { Switch(checked = state.dynamicColor && supported, onCheckedChange = null, enabled = supported) },
                modifier = Modifier.toggleable(
                    value = state.dynamicColor,
                    enabled = supported,
                    role = Role.Switch,
                    onValueChange = viewModel::setDynamicColor,
                ),
            )
            Text(
                stringResource(R.string.settings_about, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(FortyKccTheme.spacing.md),
            )
        }
    }
}
