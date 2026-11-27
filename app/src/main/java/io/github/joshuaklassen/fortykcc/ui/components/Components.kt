package io.github.joshuaklassen.fortykcc.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.domain.logic.FieldError
import io.github.joshuaklassen.fortykcc.domain.model.Prediction
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme

/**
 * One of the app's own category icons (games, tournaments, players...). Those vectors are drawn at
 * 200dp, so they need an explicit size; they are single-colour and tint with the content colour.
 */
@Composable
fun AppIcon(@DrawableRes iconRes: Int, contentDescription: String?, modifier: Modifier = Modifier) {
    Icon(painterResource(iconRes), contentDescription = contentDescription, modifier = modifier.size(24.dp))
}

@Composable
fun EmptyState(
    icon: Painter,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(FortyKccTheme.spacing.lg),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(FortyKccTheme.spacing.md))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(FortyKccTheme.spacing.sm))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 420.dp),
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(FortyKccTheme.spacing.md))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.loading)
    Box(modifier.fillMaxSize().semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** A small coloured dot plus the prediction name. Colour is never the only signal. */
@Composable
fun PredictionLabel(prediction: Prediction?, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(prediction?.let { Color(it.color) } ?: MaterialTheme.colorScheme.outlineVariant),
        )
        Spacer(Modifier.size(FortyKccTheme.spacing.sm))
        Text(
            text = prediction?.let { "${it.name} (${it.minPoints}–${it.maxPoints})" }
                ?: stringResource(R.string.game_prediction_none),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
fun FactionIcon(@DrawableRes iconRes: Int?, contentDescription: String?, modifier: Modifier = Modifier) {
    if (iconRes == null) {
        Spacer(modifier.size(32.dp))
    } else {
        Image(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = modifier.size(32.dp),
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
        )
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = FortyKccTheme.spacing.md, bottom = FortyKccTheme.spacing.xs),
    )
}

@Composable
fun DetailRow(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = FortyKccTheme.spacing.xs)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * A selectable list row with an overflow menu. The same menu opens on long-press and on a
 * secondary (right) mouse click, so tablet users with a mouse get a context menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SelectableListItem(
    headline: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val hasMenu = onEdit != null || onDelete != null
    val selectedDescription = if (selected) stringResource(R.string.state_selected) else null
    Box(modifier) {
        ListItem(
            headlineContent = { Text(headline) },
            supportingContent = supporting?.let { { Text(it) } },
            leadingContent = leading,
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    trailing?.invoke()
                    if (hasMenu) {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.action_more))
                        }
                    }
                }
            },
            colors = if (selected) {
                ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            } else {
                ListItemDefaults.colors()
            },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { selectedDescription?.let { stateDescription = it } }
                .combinedClickable(
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = if (hasMenu) ({ menuOpen = true }) else null,
                )
                .then(
                    if (hasMenu) {
                        Modifier.pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                        event.changes.forEach { it.consume() }
                                        menuOpen = true
                                    }
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, modifier = Modifier.align(Alignment.TopEnd)) {
            onEdit?.let {
                DropdownMenuItem(text = { Text(stringResource(R.string.action_edit)) }, onClick = { menuOpen = false; it() })
            }
            onDelete?.let {
                DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = { menuOpen = false; it() })
            }
        }
    }
}

@Composable
fun fieldErrorText(error: FieldError?): String? = error?.let {
    stringResource(
        when (it) {
            FieldError.NAME_REQUIRED -> R.string.error_name_required
            FieldError.NAME_TAKEN -> R.string.error_name_taken
            FieldError.TEAM_REQUIRED -> R.string.error_team_required
            FieldError.ROUNDS_REQUIRED -> R.string.error_rounds_required
            FieldError.ROUND_REQUIRED -> R.string.error_round_required
            FieldError.PLAYER_REQUIRED -> R.string.error_player_required
            FieldError.PLAYER_FACTION_REQUIRED, FieldError.OPPONENT_FACTION_REQUIRED -> R.string.error_faction_required
            FieldError.SCORE_REQUIRED -> R.string.error_score_required
            FieldError.SCORE_OUT_OF_RANGE -> R.string.error_score_range
        },
    )
}
