package dev.egermeister.decksy.domain.model.settings

import java.time.LocalTime

data class StudySettings(
    val dailyGoal: Int = 20,
    val reminderEnabled: Boolean = false,
    val reminderTime: LocalTime = defaultReminderTime,
    val autoPronunciation: Boolean = true,
    val theme: AppTheme = AppTheme.SYSTEM,
    val onboardingCompleted: Boolean = false,
) {
    companion object {
        private val defaultReminderTime = LocalTime.of(19, 0)
        val dailyGoals = setOf(10, 20, 30, 50, 100)
    }
}
