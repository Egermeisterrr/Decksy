package dev.egermeister.decksy.presentation.reminders

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dev.egermeister.decksy.domain.reminder.DAILY_REMINDER_CHANNEL

internal fun notificationPermissionMissing(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

/** Shared platform policy for visible permission UI and background delivery. */
fun notificationsAvailable(context: Context): Boolean {
    val manager = context.getSystemService(NotificationManager::class.java)
    return !notificationPermissionMissing(context) &&
        manager.areNotificationsEnabled() &&
        manager.getNotificationChannel(DAILY_REMINDER_CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
}
