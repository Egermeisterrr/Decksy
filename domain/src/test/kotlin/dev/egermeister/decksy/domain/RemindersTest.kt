package dev.egermeister.decksy.domain

import dev.egermeister.decksy.domain.model.settings.StudySettings
import dev.egermeister.decksy.domain.model.training.StudyDay
import dev.egermeister.decksy.domain.reminder.nextReminder
import dev.egermeister.decksy.domain.reminder.reminderOccurrence
import dev.egermeister.decksy.domain.reminder.reminderRemaining
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemindersTest {
    private val zone = ZoneId.of("UTC")
    private val date = LocalDate.of(2026, 12, 22)
    private val settings = StudySettings(reminderEnabled = true, onboardingCompleted = true)
    private val due = Instant.parse("2026-12-22T19:00:00Z")

    @Test fun scheduleRequiresOptInAndCompletedOnboarding() {
        assertNull(nextReminder(due, settings.copy(reminderEnabled = false), zone))
        assertNull(nextReminder(due, settings.copy(onboardingCompleted = false), zone))
        assertEquals(due, nextReminder(due.minusSeconds(1), settings, zone))
        assertEquals(due.plusSeconds(86400), nextReminder(due, settings, zone))
        assertEquals(due.plusSeconds(86400), nextReminder(due.plusSeconds(120), settings, zone))
    }

    @Test fun dstUsesFirstValidInstantAndFirstOverlap() {
        val berlin = ZoneId.of("Europe/Berlin")
        val atHalfPastTwo = settings.copy(reminderTime = LocalTime.of(2, 30))
        assertEquals(
            Instant.parse("2026-03-29T01:00:00Z"),
            reminderOccurrence(LocalDate.of(2026, 3, 29), atHalfPastTwo, berlin),
        )
        assertEquals(
            Instant.parse("2026-10-25T00:30:00Z"),
            reminderOccurrence(LocalDate.of(2026, 10, 25), atHalfPastTwo, berlin),
        )
        assertEquals(
            Instant.parse("2026-10-26T01:30:00Z"),
            nextReminder(Instant.parse("2026-10-25T01:00:00Z"), atHalfPastTwo, berlin),
        )
    }

    @Test fun permissionDisabledEmptyStaleAndDuplicateAreSuppressed() {
        assertEquals(20, remaining())
        assertNull(remaining(permission = false))
        assertNull(remaining(hasCards = false))
        assertNull(remaining(preferences = settings.copy(reminderEnabled = false)))
        assertNull(remaining(preferences = settings.copy(onboardingCompleted = false)))
        assertNull(remaining(preferences = settings.copy(reminderTime = LocalTime.NOON)))
        assertNull(remaining(now = due.minusSeconds(1)))
        assertNull(remaining(now = due.plusSeconds(86400)))
        assertNull(remaining(last = date))
        assertNull(reminderRemaining(due, due, settings, ZoneId.of("Asia/Tokyo"), null, true, true, null))
    }

    @Test fun snapshotGoalAndExtraCreditAreRespected() {
        assertEquals(1, remaining(day = StudyDay(date, 10, 9)))
        assertEquals(11, remaining(day = StudyDay(date, null, 9)))
        assertNull(remaining(day = StudyDay(date, 10, 10)))
        assertNull(remaining(day = StudyDay(date, 10, 30)))
    }

    private fun remaining(
        now: Instant = due,
        preferences: StudySettings = settings,
        day: StudyDay? = null,
        permission: Boolean = true,
        hasCards: Boolean = true,
        last: LocalDate? = null,
    ) = reminderRemaining(now, due, preferences, zone, day, permission, hasCards, last)
}
