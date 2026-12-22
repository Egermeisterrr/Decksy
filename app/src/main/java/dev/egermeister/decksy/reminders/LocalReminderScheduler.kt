package dev.egermeister.decksy.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.egermeister.decksy.R
import dev.egermeister.decksy.domain.CurrentZone
import dev.egermeister.decksy.domain.DAILY_REMINDER_CHANNEL
import dev.egermeister.decksy.domain.ReminderScheduler
import dev.egermeister.decksy.domain.SettingsRepository
import dev.egermeister.decksy.domain.SettingsWriteGuard
import dev.egermeister.decksy.domain.TrainingRepository
import dev.egermeister.decksy.domain.nextReminder
import dev.egermeister.decksy.domain.reminderRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** A single persisted occurrence and a local-day claim make alarm replacement and delivery idempotent. */
@Singleton
class LocalReminderScheduler
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val settings: SettingsRepository,
        private val training: TrainingRepository,
        private val clock: Clock,
        private val currentZone: CurrentZone,
        private val writeGuard: SettingsWriteGuard,
        private val notificationSink: AndroidReminderNotifications,
    ) : ReminderScheduler {
        private val mutex = Mutex()
        private val alarms = context.getSystemService(AlarmManager::class.java)
        private val notifications = context.getSystemService(NotificationManager::class.java)
        private val store = context.getSharedPreferences("daily_reminder", Context.MODE_PRIVATE)

        override suspend fun reconcile() =
            withContext(Dispatchers.IO) {
                mutex.withLock { schedule(clock.instant(), currentZone.get()) }
            }

        suspend fun reconcileSafely() = safely { reconcile() }

        suspend fun receive(occurrenceMillis: Long?) =
            safely {
                withContext(Dispatchers.IO) { mutex.withLock { deliver(occurrenceMillis) } }
            }

        private suspend fun deliver(occurrenceMillis: Long?) {
            val now = clock.instant()
            val zone = currentZone.get()
            val expected = store.getLong(OCCURRENCE, -1)
            schedule(now, zone)
            if (occurrenceMillis == null || occurrenceMillis != expected || occurrenceMillis < 0) return
            val progress = training.observeProgress(DECK).first()
            val hasCards = training.preview(DECK).isNotEmpty()
            writeGuard.withLock {
                val preferences = settings.settings.first()
                val date = now.atZone(zone).toLocalDate()
                val day = progress.days.firstOrNull { it.date == date }
                val remaining =
                    reminderRemaining(
                        now,
                        Instant.ofEpochMilli(occurrenceMillis),
                        preferences,
                        zone,
                        day,
                        canNotify(),
                        hasCards,
                        store.getString(LAST_DAY, null)?.let(LocalDate::parse),
                    ) ?: return@withLock
                // Claim before posting so a restart or duplicate broadcast cannot send twice.
                if (!store.edit().putString(LAST_DAY, date.toString()).commit()) {
                    throw IOException("Reminder claim failed")
                }
                val message =
                    if ((day?.count ?: 0) == 0) {
                        context.getString(R.string.reminder_start)
                    } else {
                        context.resources.getQuantityString(R.plurals.reminder_remaining, remaining, remaining)
                    }
                notificationSink.post(message)
            }
        }

        private suspend fun schedule(
            now: Instant,
            zone: ZoneId,
        ) {
            notifications.createNotificationChannel(
                NotificationChannel(
                    DAILY_REMINDER_CHANNEL,
                    context.getString(R.string.reminder_channel),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
            val next = nextReminder(now, settings.settings.first(), zone)
            val intent = Intent(context, ReminderReceiver::class.java).setAction(ACTION_DELIVER)
            if (next != null) intent.putExtra(OCCURRENCE, next.toEpochMilli())
            val pending =
                PendingIntent.getBroadcast(
                    context,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            if (next == null) {
                alarms.cancel(pending)
                if (!store.edit().remove(OCCURRENCE).commit()) throw IOException("Reminder cancel failed")
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), pending)
                if (!store.edit().putLong(OCCURRENCE, next.toEpochMilli()).commit()) {
                    throw IOException("Reminder schedule failed")
                }
            }
            val retry = retryIntent()
            alarms.cancel(retry)
            retry.cancel()
        }

        private fun canNotify(): Boolean {
            val permission =
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            return permission &&
                notifications.areNotificationsEnabled() &&
                notifications.getNotificationChannel(DAILY_REMINDER_CHANNEL)?.importance !=
                NotificationManager.IMPORTANCE_NONE
        }

        // Always finish receiver work, while preserving coroutine cancellation.
        @Suppress("TooGenericExceptionCaught")
        private suspend fun safely(action: suspend () -> Unit) {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("DecksyReminder", "Could not reconcile or deliver reminder", error)
                try {
                    alarms.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        clock.millis() + RETRY_DELAY_MILLIS,
                        retryIntent(),
                    )
                } catch (retryError: RuntimeException) {
                    Log.w("DecksyReminder", "Could not register reminder recovery alarm", retryError)
                }
            }
        }

        private fun retryIntent(): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                1,
                Intent(context, ReminderReceiver::class.java).setAction(ACTION_RETRY),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        companion object {
            const val ACTION_RETRY = "dev.egermeister.decksy.RETRY_REMINDER"
            private const val RETRY_DELAY_MILLIS = 300_000L
            const val ACTION_DELIVER = "dev.egermeister.decksy.DAILY_REMINDER"
            const val OCCURRENCE = "occurrence"
            private const val LAST_DAY = "last_notified_day"
            private const val DECK = "decksy.everyday-english.en-ru"
        }
    }
