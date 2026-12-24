package dev.egermeister.decksy.domain.reminder

import dev.egermeister.decksy.domain.model.settings.StudySettings
import dev.egermeister.decksy.domain.model.training.StudyDay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

const val DAILY_REMINDER_CHANNEL = "daily_study"

fun interface ReminderScheduler {
    suspend fun reconcile()
}

/** atZone chooses the first overlap and moves a gap to its first valid instant. */
fun reminderOccurrence(date: LocalDate, settings: StudySettings, zone: ZoneId): Instant {
    val local = date.atTime(settings.reminderTime)
    val transition = zone.rules.getTransition(local)
    return if (transition?.isGap == true) transition.instant else local.atZone(zone).toInstant()
}

fun nextReminder(now: Instant, settings: StudySettings, zone: ZoneId): Instant? {
    if (!settings.onboardingCompleted || !settings.reminderEnabled) return null
    val today = now.atZone(zone).toLocalDate()
    val candidate = reminderOccurrence(today, settings, zone)
    return if (candidate > now) candidate else reminderOccurrence(today.plusDays(1), settings, zone)
}

/** Returns remaining cards only for a valid, due occurrence with usable study content. */
fun reminderRemaining(
    now: Instant,
    occurrence: Instant,
    settings: StudySettings,
    zone: ZoneId,
    day: StudyDay?,
    canNotify: Boolean,
    hasCards: Boolean,
    lastNotified: LocalDate?,
): Int? {
    val date = now.atZone(zone).toLocalDate()
    val optedIn = settings.onboardingCompleted && settings.reminderEnabled
    val enabled = canNotify && hasCards && optedIn
    val dueToday = occurrence <= now && occurrence.atZone(zone).toLocalDate() == date
    val current = lastNotified != date && occurrence == reminderOccurrence(date, settings, zone)
    val remaining = (day?.goal ?: settings.dailyGoal) - (day?.count ?: 0)
    return if (enabled && dueToday && current) remaining.takeIf { it > 0 } else null
}
