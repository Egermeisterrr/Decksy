package dev.egermeister.decksy.presentation.feature.settings

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.egermeister.decksy.presentation.reminders.notificationPermissionMissing
import dev.egermeister.decksy.presentation.reminders.notificationsAvailable

internal data class ReminderPermission(
    val denied: Boolean,
    val change: (Boolean) -> Unit,
    val openSettings: () -> Unit,
)

@Composable
internal fun rememberReminderPermission(enabled: Boolean, onEnabled: (Boolean) -> Unit): ReminderPermission {
    if (LocalInspectionMode.current) return ReminderPermission(false, onEnabled, {})
    val context = LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        denied = !notificationsAvailable(context) && (denied || enabled)
    }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            denied = !granted || !notificationsAvailable(context)
            onEnabled(granted)
        }
    return ReminderPermission(denied, { selected ->
        when {
            !selected -> onEnabled(false)
            notificationPermissionMissing(context) -> launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> {
                denied = !notificationsAvailable(context)
                onEnabled(true)
            }
        }
    }, {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
    })
}

@Composable
internal fun ReminderRoute(
    enabled: Boolean,
    time: java.time.LocalTime,
    onEnabled: (Boolean) -> Unit,
    onTime: (java.time.LocalTime) -> Unit,
) {
    val platform = rememberReminderPermission(enabled, onEnabled)
    ReminderControls(enabled, time, platform.change, onTime, platform.denied, platform.openSettings)
}
