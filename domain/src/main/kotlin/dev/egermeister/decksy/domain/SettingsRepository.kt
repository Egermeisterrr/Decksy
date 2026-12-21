package dev.egermeister.decksy.domain

import kotlinx.coroutines.flow.Flow
import java.time.LocalTime

enum class AppTheme {
    SYSTEM,
    LIGHT,
    DARK,
}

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

interface SettingsRepository {
    val settings: Flow<StudySettings>

    suspend fun setDailyGoal(goal: Int)

    suspend fun setReminderEnabled(enabled: Boolean)

    suspend fun setReminderTime(time: LocalTime)

    suspend fun setAutoPronunciation(enabled: Boolean)

    suspend fun setTheme(theme: AppTheme)

    /** Saves the first-launch selection and completes onboarding in a single update. */
    suspend fun completeOnboarding(
        dailyGoal: Int,
        reminderEnabled: Boolean,
        reminderTime: LocalTime,
    )
}
