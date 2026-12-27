package dev.egermeister.decksy.presentation.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.domain.model.training.PracticeMode
import dev.egermeister.decksy.presentation.R

@Composable
internal fun PracticeSelector(state: HomeState, onIntent: (HomeIntent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().selectableGroup().background(colors.surfaceVariant, shape)) {
        PracticeMode.entries.forEach { mode ->
            val selected = state.mode == mode
            val label = when (mode) {
                PracticeMode.EN_TO_RU -> R.string.forward_mode
                PracticeMode.RU_TO_EN -> R.string.reverse_mode
                PracticeMode.MIXED -> R.string.mixed_mode
            }
            Text(
                stringResource(label),
                Modifier.weight(1f).clip(shape).background(if (selected) colors.primary else Color.Transparent)
                    .selectable(selected, enabled = !state.starting, role = Role.RadioButton) {
                        onIntent(HomeIntent.Select(mode))
                    }.heightIn(min = 48.dp).padding(vertical = 14.dp),
                color = if (selected) colors.onPrimary else colors.onSurface,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
    }
    if (state.pendingMode != null) {
        val cancel = { onIntent(HomeIntent.CancelSwitch) }
        AlertDialog(
            onDismissRequest = cancel,
            title = { Text(stringResource(R.string.switch_mode_title)) },
            text = { Text(stringResource(R.string.switch_mode_message)) },
            confirmButton = {
                TextButton(onClick = {
                    onIntent(HomeIntent.ConfirmSwitch)
                }) { Text(stringResource(R.string.switch_mode)) }
            },
            dismissButton = { TextButton(onClick = cancel) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
