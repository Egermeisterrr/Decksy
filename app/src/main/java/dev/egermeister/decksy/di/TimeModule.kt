package dev.egermeister.decksy.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.egermeister.decksy.domain.reminder.ReminderScheduler
import dev.egermeister.decksy.domain.time.CurrentZone
import dev.egermeister.decksy.reminders.AndroidReminderNotifications
import dev.egermeister.decksy.reminders.LocalReminderScheduler
import dev.egermeister.decksy.reminders.ReminderNotifications
import java.time.Clock
import java.time.ZoneId
import kotlin.random.Random

@Module
@InstallIn(SingletonComponent::class)
internal object TimeModule {
    @Provides fun reminders(scheduler: LocalReminderScheduler): ReminderScheduler = scheduler

    @Provides fun notificationSink(sink: AndroidReminderNotifications): ReminderNotifications = sink

    @Provides fun random(): Random = Random.Default

    @Provides fun clock(): Clock = Clock.systemUTC()

    @Provides fun zone(): CurrentZone = CurrentZone { ZoneId.systemDefault() }
}
