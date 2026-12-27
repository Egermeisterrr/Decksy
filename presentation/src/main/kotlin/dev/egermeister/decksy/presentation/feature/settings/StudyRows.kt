package dev.egermeister.decksy.presentation.feature.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.domain.model.settings.StudySettings
import dev.egermeister.decksy.presentation.R
import java.time.format.DateTimeFormatter

private const val DISABLED_ALPHA = 0.55f

private val settingAccent: Color
    @Composable get() = with(MaterialTheme.colorScheme) {
        if (surface.luminance() < onSurface.luminance()) Color(0xFF95BDFF) else primary
    }

@Composable
internal fun StudyRows(
    settings: StudySettings,
    goalFrozen: Boolean,
    onIntent: (SettingsIntent) -> Unit,
    editGoal: () -> Unit,
) {
    var showTime by rememberSaveable { mutableStateOf(false) }
    val permission = rememberReminderPermission(settings.reminderEnabled) { onIntent(SettingsIntent.Reminder(it)) }
    ValueRow(
        R.drawable.ic_goal,
        stringResource(R.string.daily_goal),
        stringResource(R.string.daily_goal_value, settings.dailyGoal),
        onClick = editGoal,
    )
    if (goalFrozen) Text(stringResource(R.string.goal_tomorrow), Modifier.padding(horizontal = 16.dp))
    StudyDivider()
    SwitchRow(R.drawable.ic_bell, stringResource(R.string.daily_reminder), settings.reminderEnabled, permission.change)
    StudyDivider()
    ValueRow(
        R.drawable.ic_clock,
        stringResource(R.string.reminder_time),
        settings.reminderTime.format(DateTimeFormatter.ofPattern("HH:mm")),
        settings.reminderEnabled,
    ) { showTime = true }
    if (permission.denied) {
        Text(stringResource(R.string.notification_denied), Modifier.padding(horizontal = 16.dp))
        TextButton(permission.openSettings) { Text(stringResource(R.string.notification_settings)) }
    }
    StudyDivider()
    SwitchRow(R.drawable.ic_speaker, stringResource(R.string.auto_pronunciation), settings.autoPronunciation) {
        onIntent(SettingsIntent.Pronunciation(it))
    }
    if (showTime) {
        ReminderTimeDialog(settings.reminderTime, { showTime = false }) {
            onIntent(SettingsIntent.Time(it))
            showTime = false
        }
    }
}

@Composable
private fun StudyDivider() {
    HorizontalDivider(
        Modifier.padding(start = 52.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f),
    )
}

@Composable
private fun SwitchRow(@DrawableRes icon: Int, label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.toggleable(checked, role = Role.Switch, onValueChange = change).rowPadding(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingLabel(icon, label, Modifier.weight(1f))
        Switch(
            checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                uncheckedTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                uncheckedBorderColor = Color.Transparent,
                uncheckedThumbColor = Color.White,
            ),
        )
    }
}

@Composable
private fun ValueRow(
    @DrawableRes icon: Int,
    label: String,
    value: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .rowPadding()
            .alpha(if (enabled) 1f else DISABLED_ALPHA),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingLabel(icon, label, Modifier.weight(1f))
        Text(value, color = if (enabled) settingAccent else MaterialTheme.colorScheme.onSurface)
        Icon(painterResource(R.drawable.ic_chevron), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun Modifier.rowPadding() = fillMaxWidth().heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 6.dp)

@Composable
internal fun SettingLabel(@DrawableRes icon: Int, label: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = settingAccent)
        Text(label, Modifier.padding(start = 14.dp, end = 4.dp), style = MaterialTheme.typography.titleMedium)
    }
}
