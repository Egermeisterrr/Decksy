package dev.egermeister.decksy.domain.repository

import dev.egermeister.decksy.domain.model.settings.AppTheme
import dev.egermeister.decksy.domain.model.settings.StudySettings
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<StudySettings>

    suspend fun setDailyGoal(goal: Int)

    suspend fun setReminderEnabled(enabled: Boolean)

    suspend fun setReminderTime(time: LocalTime)

    suspend fun setAutoPronunciation(enabled: Boolean)

    suspend fun setTheme(theme: AppTheme)

    /** Saves the first-launch selection and completes onboarding in a single update. */
    suspend fun completeOnboarding(dailyGoal: Int, reminderEnabled: Boolean, reminderTime: LocalTime)
}
