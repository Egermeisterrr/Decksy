package dev.egermeister.decksy.presentation.feature.settings

import android.util.Log
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.egermeister.decksy.domain.AppTheme
import dev.egermeister.decksy.domain.CurrentZone
import dev.egermeister.decksy.domain.SettingsRepository
import dev.egermeister.decksy.domain.StudySettings
import dev.egermeister.decksy.domain.TrainingRepository
import dev.egermeister.decksy.presentation.mvi.BaseViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.LocalTime
import javax.inject.Inject

data class SettingsState(
    val settings: StudySettings? = null,
    val goalFrozen: Boolean = false,
    val readFailed: Boolean = false,
)

sealed interface SettingsIntent {
    data object Refresh : SettingsIntent

    data class Goal(
        val value: Int,
    ) : SettingsIntent

    data class Reminder(
        val enabled: Boolean,
    ) : SettingsIntent

    data class Time(
        val value: LocalTime,
    ) : SettingsIntent

    data class Pronunciation(
        val enabled: Boolean,
    ) : SettingsIntent

    data class Theme(
        val value: AppTheme,
    ) : SettingsIntent

    data class Complete(
        val goal: Int,
        val enabled: Boolean,
        val time: LocalTime,
    ) : SettingsIntent
}

enum class SettingsEffect { SAVE_FAILED }

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val repository: SettingsRepository,
        private val training: TrainingRepository,
        private val clock: Clock,
        private val zone: CurrentZone,
    ) : BaseViewModel<SettingsState, SettingsIntent, SettingsEffect>(SettingsState()) {
        private val intents = Channel<SettingsIntent>(Channel.UNLIMITED)

        // Drain already accepted writes after the navigation entry is removed; close ends the worker.
        private val writes = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var observation: Job? = null

        init {
            observe()
            writes.launch {
                try {
                    for (intent in intents) {
                        try {
                            save(intent)
                        } catch (error: IOException) {
                            Log.w("DecksySettings", "Could not save settings", error)
                            effectChannel.trySend(SettingsEffect.SAVE_FAILED)
                        }
                    }
                } finally {
                    writes.cancel()
                }
            }
        }

        private fun observe() {
            observation?.cancel()
            observation =
                viewModelScope.launch {
                    val progressFlow = training.observeProgress("decksy.everyday-english.en-ru")
                    combine(repository.settings, progressFlow, localDates()) {
                        settings,
                        progress,
                        date,
                        ->
                        val day = progress.days.firstOrNull { it.date == date }
                        SettingsState(settings, day != null && day.count > 0 && day.goal != settings.dailyGoal)
                    }.catch { error ->
                        if (error !is IOException) throw error
                        Log.w("DecksySettings", "Could not read settings", error)
                        mutableState.value = mutableState.value.copy(readFailed = true)
                    }.collect { mutableState.value = it }
                }
        }

        private fun localDates() =
            flow {
                while (true) {
                    val now = clock.instant()
                    val currentZone = zone.get()
                    val date = now.atZone(currentZone).toLocalDate()
                    emit(date)
                    val midnight = date.plusDays(1).atStartOfDay(currentZone).toInstant()
                    delay(Duration.between(now, midnight).toMillis().coerceIn(1, DATE_POLL_MILLIS))
                }
            }

        override fun onCleared() {
            intents.close()
            super.onCleared()
        }

        override fun onIntent(intent: SettingsIntent) {
            if (intent == SettingsIntent.Refresh) observe() else intents.trySend(intent)
        }

        private suspend fun save(intent: SettingsIntent) {
            when (intent) {
                SettingsIntent.Refresh -> Unit
                is SettingsIntent.Goal -> repository.setDailyGoal(intent.value)
                is SettingsIntent.Reminder -> repository.setReminderEnabled(intent.enabled)
                is SettingsIntent.Time -> repository.setReminderTime(intent.value)
                is SettingsIntent.Pronunciation -> repository.setAutoPronunciation(intent.enabled)
                is SettingsIntent.Theme -> repository.setTheme(intent.value)
                is SettingsIntent.Complete -> repository.completeOnboarding(intent.goal, intent.enabled, intent.time)
            }
        }

        private companion object {
            const val DATE_POLL_MILLIS = 60_000L
        }
    }
