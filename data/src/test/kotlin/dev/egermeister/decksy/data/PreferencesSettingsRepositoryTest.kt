package dev.egermeister.decksy.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.egermeister.decksy.domain.AppTheme
import dev.egermeister.decksy.domain.StudySettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalTime

class PreferencesSettingsRepositoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun providesDocumentedDefaults() =
        runBlocking {
            withStore { store ->
                assertEquals(
                    StudySettings(
                        dailyGoal = 20,
                        reminderEnabled = false,
                        reminderTime = LocalTime.of(19, 0),
                        autoPronunciation = true,
                        theme = AppTheme.SYSTEM,
                        onboardingCompleted = false,
                    ),
                    PreferencesSettingsRepository(store).settings.first(),
                )
            }
        }

    @Test
    fun keepsSettingEditsAndOnboardingAcrossRestart() =
        runBlocking {
            val reminderTime = LocalTime.of(8, 15)
            val expected = StudySettings(30, true, reminderTime, false, AppTheme.DARK, true)
            withStore { store ->
                val repository = PreferencesSettingsRepository(store)
                repository.completeOnboarding(10, false, LocalTime.of(19, 0))
                repository.setDailyGoal(30)
                repository.setReminderEnabled(true)
                repository.setReminderTime(reminderTime)
                repository.setAutoPronunciation(false)
                repository.setTheme(AppTheme.DARK)
                repository.completeOnboarding(50, false, LocalTime.NOON)
                assertEquals(expected, repository.settings.first())
            }
            withStore { store -> assertEquals(expected, PreferencesSettingsRepository(store).settings.first()) }
        }

    @Test
    fun writesOnboardingSelectionTogether() =
        runBlocking {
            withStore { store ->
                val repository = PreferencesSettingsRepository(store)
                repository.completeOnboarding(100, true, LocalTime.MIDNIGHT)
                assertEquals(
                    StudySettings(
                        dailyGoal = 100,
                        reminderEnabled = true,
                        reminderTime = LocalTime.MIDNIGHT,
                        onboardingCompleted = true,
                    ),
                    repository.settings.first(),
                )
            }
        }

    @Test
    fun rejectsInvalidUpdatesAndFallsBackForInvalidStoredValues() =
        runBlocking {
            withStore { store ->
                val repository = PreferencesSettingsRepository(store)
                assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.setDailyGoal(12) } }
                assertThrows(IllegalArgumentException::class.java) {
                    runBlocking { repository.completeOnboarding(12, true, LocalTime.NOON) }
                }
                assertThrows(IllegalArgumentException::class.java) {
                    runBlocking { repository.setReminderTime(LocalTime.NOON.plusSeconds(1)) }
                }
                assertEquals(StudySettings(), repository.settings.first())

                repository.setReminderEnabled(true)
                store.edit {
                    it[intPreferencesKey("daily_goal")] = 12
                    it[intPreferencesKey("reminder_minutes")] = -1
                    it[stringPreferencesKey("theme")] = "UNKNOWN"
                }
                assertEquals(StudySettings(reminderEnabled = true), repository.settings.first())
            }
        }

    private suspend fun withStore(block: suspend (DataStore<Preferences>) -> Unit) {
        val job = SupervisorJob()
        val store =
            PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
                temporaryFolder.root.resolve("settings.preferences_pb")
            }
        try {
            block(store)
        } finally {
            job.cancelAndJoin()
        }
    }
}
