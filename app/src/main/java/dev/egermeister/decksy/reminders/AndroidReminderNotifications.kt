package dev.egermeister.decksy.reminders

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.egermeister.decksy.MainActivity
import dev.egermeister.decksy.R
import dev.egermeister.decksy.domain.DAILY_REMINDER_CHANNEL
import javax.inject.Inject

open class AndroidReminderNotifications
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        open fun post(message: String) {
            val openHome =
                PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK,
                    ),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            context.getSystemService(NotificationManager::class.java).notify(
                1,
                NotificationCompat
                    .Builder(context, DAILY_REMINDER_CHANNEL)
                    .setSmallIcon(R.drawable.ic_reminder)
                    .setContentTitle(context.getString(R.string.app_name))
                    .setContentText(message)
                    .setContentIntent(openHome)
                    .setAutoCancel(true)
                    .build(),
            )
        }
    }
