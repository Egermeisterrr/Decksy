package dev.egermeister.decksy.presentation.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.domain.model.settings.AppTheme
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.ScreenColumn

@Composable
internal fun SettingsScreen(state: SettingsState, onIntent: (SettingsIntent) -> Unit, back: () -> Unit) {
    val settings = state.settings ?: return
    var goals by rememberSaveable { mutableStateOf(false) }
    var themes by rememberSaveable { mutableStateOf(false) }
    ScreenColumn {
        TextButton(onClick = back, modifier = Modifier.align(Alignment.Start)) { Text(stringResource(R.string.back)) }
        Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineLarge)
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = { goals = true }) {
                    Text(stringResource(R.string.daily_goal_value, settings.dailyGoal))
                }
                if (state.goalFrozen) Text(stringResource(R.string.goal_tomorrow))
                ReminderRoute(
                    settings.reminderEnabled,
                    settings.reminderTime,
                    { onIntent(SettingsIntent.Reminder(it)) },
                ) {
                    onIntent(SettingsIntent.Time(it))
                }
                ToggleRow(stringResource(R.string.auto_pronunciation), settings.autoPronunciation) {
                    onIntent(SettingsIntent.Pronunciation(it))
                }
                TextButton(onClick = { themes = true }) {
                    Text(stringResource(R.string.theme_value, themeLabel(settings.theme)))
                }
            }
        }
    }
    if (goals) {
        AlertDialog(
            onDismissRequest = { goals = false },
            title = { Text(stringResource(R.string.set_daily_goal)) },
            text = {
                GoalChoices(settings.dailyGoal) {
                    onIntent(SettingsIntent.Goal(it))
                    goals = false
                }
            },
            confirmButton = { TextButton(onClick = { goals = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (themes) {
        ThemeDialog(settings.theme, { themes = false }) {
            onIntent(SettingsIntent.Theme(it))
            themes = false
        }
    }
}

@Composable
private fun ThemeDialog(selected: AppTheme, dismiss: () -> Unit, select: (AppTheme) -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.theme)) },
        text = {
            Column {
                AppTheme.entries.forEach { theme ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected == theme, role = Role.RadioButton, onClick = {
                                select(theme)
                            })
                            .padding(12.dp),
                    ) {
                        RadioButton(selected == theme, onClick = null)
                        Text(themeLabel(theme), Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun themeLabel(theme: AppTheme): String = stringResource(
    when (theme) {
        AppTheme.SYSTEM -> R.string.theme_system
        AppTheme.LIGHT -> R.string.theme_light
        AppTheme.DARK -> R.string.theme_dark
    },
)
