@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming convention.

package dev.egermeister.decksy.presentation.feature.settings

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.egermeister.decksy.domain.DAILY_REMINDER_CHANNEL
import dev.egermeister.decksy.domain.StudySettings
import dev.egermeister.decksy.presentation.R
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun GoalChoices(
    goal: Int,
    onGoal: (Int) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StudySettings.dailyGoals.forEach { value ->
            FilterChip(selected = value == goal, onClick = { onGoal(value) }, label = { Text(value.toString()) })
        }
    }
}

@Composable
fun ToggleRow(
    label: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChecked),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
fun ReminderControls(
    enabled: Boolean,
    time: LocalTime,
    onEnabled: (Boolean) -> Unit,
    onTime: (LocalTime) -> Unit,
) {
    val context = LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        denied = !notificationsAvailable(context) && (denied || enabled)
    }
    var showTime by rememberSaveable { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            denied = !granted || !notificationsAvailable(context)
            onEnabled(granted)
        }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ToggleRow(stringResource(R.string.daily_reminder), enabled) { selected ->
                when {
                    !selected -> onEnabled(false)
                    notificationPermissionMissing(context) ->
                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else -> {
                        denied = !notificationsAvailable(context)
                        onEnabled(true)
                    }
                }
            }
            HorizontalDivider()
            TextButton(onClick = { showTime = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.reminder_time), Modifier.weight(1f))
                Text(time.format(DateTimeFormatter.ofPattern("HH:mm")))
            }
            if (denied) {
                Text(stringResource(R.string.notification_denied))
                TextButton(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                }) { Text(stringResource(R.string.notification_settings)) }
            }
        }
    }
    if (showTime) {
        ReminderTimeDialog(time, { showTime = false }) {
            onTime(it)
            showTime = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimeDialog(
    time: LocalTime,
    dismiss: () -> Unit,
    save: (LocalTime) -> Unit,
) {
    val picker = rememberTimePickerState(time.hour, time.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.reminder_time)) },
        text = { TimePicker(picker) },
        confirmButton = {
            TextButton(onClick = { save(LocalTime.of(picker.hour, picker.minute)) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun notificationPermissionMissing(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

internal fun notificationsAvailable(context: Context): Boolean {
    val manager = context.getSystemService(NotificationManager::class.java)
    return !notificationPermissionMissing(context) &&
        manager.areNotificationsEnabled() &&
        manager.getNotificationChannel(DAILY_REMINDER_CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
}
