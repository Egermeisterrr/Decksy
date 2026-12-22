package dev.egermeister.decksy.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.egermeister.decksy.domain.AppTheme
import dev.egermeister.decksy.domain.SettingsRepository
import dev.egermeister.decksy.domain.SettingsWriteGuard
import dev.egermeister.decksy.domain.StudySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalTime
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import javax.inject.Inject

internal class PreferencesSettingsRepository
    @Inject
    constructor(
        private val store: DataStore<Preferences>,
        private val writeGuard: SettingsWriteGuard = SettingsWriteGuard(),
    ) : SettingsRepository {
        override val settings: Flow<StudySettings> = store.data.map(::readSettings)

        override suspend fun setDailyGoal(goal: Int) {
            require(goal in StudySettings.dailyGoals) { "Unsupported daily goal" }
            edit { it[DAILY_GOAL] = goal }
        }

        override suspend fun setReminderEnabled(enabled: Boolean) {
            edit { it[REMINDER_ENABLED] = enabled }
        }

        override suspend fun setReminderTime(time: LocalTime) {
            val minutes = time.toStoredMinutes()
            edit { it[REMINDER_MINUTES] = minutes }
        }

        override suspend fun setAutoPronunciation(enabled: Boolean) {
            edit { it[AUTO_PRONUNCIATION] = enabled }
        }

        override suspend fun setTheme(theme: AppTheme) {
            edit { it[THEME] = theme.name }
        }

        override suspend fun completeOnboarding(
            dailyGoal: Int,
            reminderEnabled: Boolean,
            reminderTime: LocalTime,
        ) {
            require(dailyGoal in StudySettings.dailyGoals) { "Unsupported daily goal" }
            val minutes = reminderTime.toStoredMinutes()
            edit {
                if (it[ONBOARDING_COMPLETED] != true) {
                    it[DAILY_GOAL] = dailyGoal
                    it[REMINDER_ENABLED] = reminderEnabled
                    it[REMINDER_MINUTES] = minutes
                    it[ONBOARDING_COMPLETED] = true
                }
            }
        }

        private suspend fun edit(update: (MutablePreferences) -> Unit) {
            writeGuard.withLock { store.edit { update(it) } }
        }

        private companion object {
            val DAILY_GOAL = intPreferencesKey("daily_goal")
            val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
            val REMINDER_MINUTES = intPreferencesKey("reminder_minutes")
            val AUTO_PRONUNCIATION = booleanPreferencesKey("auto_pronunciation")
            val THEME = stringPreferencesKey("theme")
            val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
            val DEFAULTS = StudySettings()

            fun readSettings(prefs: Preferences): StudySettings =
                StudySettings(
                    dailyGoal = prefs[DAILY_GOAL]?.takeIf { it in StudySettings.dailyGoals } ?: DEFAULTS.dailyGoal,
                    reminderEnabled = prefs[REMINDER_ENABLED] ?: DEFAULTS.reminderEnabled,
                    reminderTime =
                        prefs[REMINDER_MINUTES]
                            ?.takeIf { ChronoField.MINUTE_OF_DAY.range().isValidIntValue(it.toLong()) }
                            ?.let { LocalTime.MIDNIGHT.plusMinutes(it.toLong()) }
                            ?: DEFAULTS.reminderTime,
                    autoPronunciation = prefs[AUTO_PRONUNCIATION] ?: DEFAULTS.autoPronunciation,
                    theme = AppTheme.entries.firstOrNull { it.name == prefs[THEME] } ?: DEFAULTS.theme,
                    onboardingCompleted = prefs[ONBOARDING_COMPLETED] ?: DEFAULTS.onboardingCompleted,
                )
        }
    }

private fun LocalTime.toStoredMinutes(): Int {
    require(this == truncatedTo(ChronoUnit.MINUTES)) { "Reminder time must use minute precision" }
    return get(ChronoField.MINUTE_OF_DAY)
}
