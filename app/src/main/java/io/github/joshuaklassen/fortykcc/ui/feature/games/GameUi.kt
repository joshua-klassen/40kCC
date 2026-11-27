package io.github.joshuaklassen.fortykcc.ui.feature.games

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import io.github.joshuaklassen.fortykcc.R
import io.github.joshuaklassen.fortykcc.domain.model.Disposition
import io.github.joshuaklassen.fortykcc.domain.model.Game
import io.github.joshuaklassen.fortykcc.domain.model.Prediction
import io.github.joshuaklassen.fortykcc.ui.components.AppIcon
import io.github.joshuaklassen.fortykcc.ui.components.PredictionLabel
import io.github.joshuaklassen.fortykcc.ui.theme.FortyKccTheme

@StringRes
fun Disposition.labelRes(): Int = when (this) {
    Disposition.TAKE_AND_HOLD -> R.string.disposition_take_and_hold
    Disposition.PURGE_THE_FOE -> R.string.disposition_purge_the_foe
    Disposition.DISRUPTION -> R.string.disposition_disruption
    Disposition.RECONNAISSANCE -> R.string.disposition_reconnaissance
    Disposition.PRIORITY_ASSETS -> R.string.disposition_priority_assets
}

/** "Faction · Detachment A, Detachment B · Disposition", skipping whatever is missing. */
@Composable
fun armyLine(faction: String, detachments: List<String>, disposition: Disposition?): String =
    listOfNotNull(
        faction,
        detachments.joinToString().ifEmpty { null },
        disposition?.let { stringResource(it.labelRes()) },
    ).joinToString(" · ")

@Composable
fun Game.opponentLabel(): String = opponentName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.game_unknown_opponent)

@Composable
fun Game.title(): String = stringResource(R.string.game_vs, player.displayName, opponentLabel())

@Composable
fun Game.resultText(): String? = outcome?.let {
    stringResource(R.string.game_score, it.playerScore, it.opponentScore) + " · " +
        stringResource(R.string.game_team_points, it.playerTeamPoints, it.opponentTeamPoints)
}

/** A radio list of prediction bands for changing a game's live prediction. */
@Composable
fun PredictionPickerDialog(
    predictions: List<Prediction>,
    currentId: Long?,
    onSelect: (Prediction) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { AppIcon(R.drawable.icon_predictions, contentDescription = null) },
        title = { Text(stringResource(R.string.game_change_prediction)) },
        text = {
            LazyColumn(Modifier.selectableGroup()) {
                items(predictions, key = { it.id }) { prediction ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = prediction.id == currentId,
                                role = Role.RadioButton,
                                onClick = { onSelect(prediction) },
                            )
                            .padding(vertical = FortyKccTheme.spacing.xs),
                    ) {
                        RadioButton(selected = prediction.id == currentId, onClick = null)
                        PredictionLabel(prediction, Modifier.padding(start = FortyKccTheme.spacing.sm))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun FactionLine(player: String, opponent: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(player, style = MaterialTheme.typography.bodyMedium)
        Text(opponent, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
