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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class SettingsState(
    val settings: StudySettings? = null,
    val goalFrozen: Boolean = false,
)

sealed interface SettingsIntent {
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
        training: TrainingRepository,
        clock: Clock,
        zone: CurrentZone,
    ) : BaseViewModel<SettingsState, SettingsIntent, SettingsEffect>(SettingsState()) {
        private val intents = Channel<SettingsIntent>(Channel.UNLIMITED)

        init {
            viewModelScope.launch {
                val progressFlow = training.observeProgress("decksy.everyday-english.en-ru")
                combine(repository.settings, progressFlow) { settings, progress ->
                    val day = progress.days.firstOrNull { it.date == LocalDate.now(clock.withZone(zone.get())) }
                    SettingsState(settings, day != null && day.count > 0 && day.goal != settings.dailyGoal)
                }.collect { mutableState.value = it }
            }
            viewModelScope.launch {
                for (intent in intents) {
                    try {
                        save(intent)
                    } catch (error: IOException) {
                        Log.w("DecksySettings", "Could not save settings", error)
                        effectChannel.send(SettingsEffect.SAVE_FAILED)
                    }
                }
            }
        }

        override fun onIntent(intent: SettingsIntent) {
            intents.trySend(intent)
        }

        private suspend fun save(intent: SettingsIntent) {
            when (intent) {
                is SettingsIntent.Goal -> repository.setDailyGoal(intent.value)
                is SettingsIntent.Reminder -> repository.setReminderEnabled(intent.enabled)
                is SettingsIntent.Time -> repository.setReminderTime(intent.value)
                is SettingsIntent.Pronunciation -> repository.setAutoPronunciation(intent.enabled)
                is SettingsIntent.Theme -> repository.setTheme(intent.value)
                is SettingsIntent.Complete -> repository.completeOnboarding(intent.goal, intent.enabled, intent.time)
            }
        }
    }
