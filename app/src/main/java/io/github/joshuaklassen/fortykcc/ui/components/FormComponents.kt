package io.github.joshuaklassen.fortykcc.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.ui.window.DialogProperties
import androidx.window.core.layout.WindowSizeClass
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme

/** True when the window is at least medium width (≥ 600 dp): tablets, unfolded foldables, landscape phones. */
@Composable
fun isWideWindow(): Boolean =
    currentWindowAdaptiveInfo().windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)

/** True when the window is expanded width (≥ 840 dp). */
@Composable
fun isExpandedWindow(): Boolean =
    currentWindowAdaptiveInfo().windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)

/**
 * Container for every edit form, used inside a dialog navigation destination.
 * Compact windows get a full-screen page; wider windows get a centred sheet capped at 640 dp.
 * Ctrl+S saves and Esc closes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormScaffold(
    title: String,
    onClose: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    saveEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val wide = isWideWindow()
    MatchDialogSystemBars()
    val keyHandler = Modifier.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when {
            event.key == Key.Escape -> { onClose(); true }
            event.isCtrlPressed && event.key == Key.S && saveEnabled -> { onSave(); true }
            else -> false
        }
    }
    val form: @Composable (Modifier) -> Unit = { formModifier ->
        Scaffold(
            modifier = formModifier.then(keyHandler),
            // Inside the tablet sheet: no system-bar insets and no separate bar colour.
            containerColor = if (wide) Color.Transparent else MaterialTheme.colorScheme.background,
            contentWindowInsets = if (wide) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
            topBar = {
                TopAppBar(
                    windowInsets = if (wide) WindowInsets(0) else TopAppBarDefaults.windowInsets,
                    colors = if (wide) {
                        TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                    } else {
                        TopAppBarDefaults.topAppBarColors()
                    },
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    },
                    actions = {
                        TextButton(onClick = onSave, enabled = saveEnabled) { Text(stringResource(R.string.action_save)) }
                    },
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = FortyKccTheme.spacing.md, vertical = FortyKccTheme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.sm),
            ) {
                content()
            }
        }
    }
    if (wide) {
        Box(modifier.fillMaxSize().padding(FortyKccTheme.spacing.lg), contentAlignment = Alignment.Center) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                tonalElevation = 6.dp,
                modifier = Modifier.widthIn(max = 640.dp).heightIn(max = 900.dp),
            ) {
                form(Modifier)
            }
        }
    } else {
        form(modifier.fillMaxSize())
    }
}

/**
 * Forms are dialog destinations drawn edge to edge; their window starts with the platform's
 * default (light) system-bar icons. Match the icons to the app theme so they stay readable.
 */
@Composable
private fun MatchDialogSystemBars() {
    val view = LocalView.current
    val dark = isSystemInDarkTheme()
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

/** A read-only dropdown for picking one option. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> PickerField(
    label: String,
    options: List<T>,
    selected: T?,
    optionLabel: @Composable (T) -> String,
    onSelect: (T?) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    allowNone: Boolean = false,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = selected?.let { optionLabel(it) } ?: if (allowNone) stringResource(R.string.none_option) else "",
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (allowNone) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.none_option)) },
                    onClick = { onSelect(null); expanded = false },
                )
            }
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = { onSelect(option); expanded = false },
                )
            }
        }
    }
}

data class SearchOption(val key: String, val label: String, @param:DrawableRes val iconRes: Int? = null, val group: String? = null)

/** A field that opens a searchable list, for long option lists such as the 40+ factions. */
@Composable
fun SearchablePickerField(
    label: String,
    options: List<SearchOption>,
    selectedKey: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    allowNone: Boolean = false,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val selected = options.firstOrNull { it.key == selectedKey }
    val valueText = selected?.label ?: if (allowNone) stringResource(R.string.none_option) else ""
    // One accessible control (label, value, error, click) instead of a read-only field plus a silent overlay.
    Box(
        modifier.clearAndSetSemantics {
            contentDescription = listOfNotNull(label, valueText.ifEmpty { null }, error).joinToString(", ")
            role = Role.Button
            onClick(label) { open = true; true }
        },
    ) {
        OutlinedTextField(
            value = valueText,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            leadingIcon = selected?.iconRes?.let { { FactionIcon(it, contentDescription = null) } },
            trailingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        // Transparent overlay so the whole field opens the picker (read-only fields swallow clicks).
        Box(
            Modifier
                .matchParentSize()
                .clickable(onClickLabel = label) { open = true },
        )
    }
    if (open) {
        SearchDialog(
            title = label,
            options = options,
            allowNone = allowNone,
            onDismiss = { open = false },
            onSelect = { key -> onSelect(key); open = false },
        )
    }
}

@Composable
private fun SearchDialog(
    title: String,
    options: List<SearchOption>,
    allowNone: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(query, options) {
        options.filter { it.label.contains(query, ignoreCase = true) || (it.group?.contains(query, ignoreCase = true) ?: false) }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier
                .padding(FortyKccTheme.spacing.md)
                .widthIn(max = 560.dp)
                .heightIn(max = 640.dp),
        ) {
            Column(Modifier.padding(vertical = FortyKccTheme.spacing.md)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = FortyKccTheme.spacing.lg),
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { filtered.singleOrNull()?.let { onSelect(it.key) } }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = FortyKccTheme.spacing.md, vertical = FortyKccTheme.spacing.sm),
                )
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    if (allowNone && query.isEmpty()) {
                        item(key = "__none") {
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.none_option)) },
                                modifier = Modifier.clickable { onSelect(null) },
                            )
                        }
                    }
                    items(filtered, key = { it.key }) { option ->
                        ListItem(
                            headlineContent = { Text(option.label) },
                            supportingContent = option.group?.let { { Text(it) } },
                            leadingContent = option.iconRes?.let { { FactionIcon(it, contentDescription = null) } },
                            modifier = Modifier.clickable { onSelect(option.key) },
                        )
                    }
                    if (filtered.isEmpty()) {
                        item(key = "__empty") {
                            Text(
                                stringResource(R.string.no_results),
                                modifier = Modifier.padding(FortyKccTheme.spacing.lg),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(horizontal = FortyKccTheme.spacing.md),
                ) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    }
}

@Composable
fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Lays out two fields side by side on wide windows and stacked on compact ones. */
@Composable
fun AdaptiveFieldRow(
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
) {
    if (isWideWindow()) {
        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(FortyKccTheme.spacing.md)) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    } else {
        first(Modifier)
        second(Modifier)
    }
}
